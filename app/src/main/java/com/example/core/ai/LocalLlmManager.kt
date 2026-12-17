package com.example.core.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.entity.AdvisorMessageEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.domain.engine.DatabaseGroundingContext
import com.example.workers.ModelDownloadWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.nehuatl.llamacpp.LlamaAndroid
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

sealed interface ModelDownloadOutcome {
    data object Success : ModelDownloadOutcome
    data class RetryableFailure(val message: String, val bytesDownloadedSoFar: Long) : ModelDownloadOutcome
    data class FatalFailure(val message: String) : ModelDownloadOutcome
    data object Cancelled : ModelDownloadOutcome
}

private class UserCancelledDownloadException : CancellationException("Download cancelled by user")

@Singleton
class LocalLlmManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: PreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val modelsDir: File by lazy {
        File(context.filesDir, "llm_models").apply { mkdirs() }
    }
    private val customCatalogFile: File by lazy { File(modelsDir, "custom_catalog.json") }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    internal var httpClientOverride: OkHttpClient? = null

    private val downloadJobs = ConcurrentHashMap<String, Job>()
    private val downloadCalls = ConcurrentHashMap<String, Call>()
    private val cancelledModels = ConcurrentHashMap.newKeySet<String>()
    private val activeWorkerModels = ConcurrentHashMap.newKeySet<String>()
    private val downloadOverrides = MutableStateFlow<Map<String, ModelInstallState>>(emptyMap())
    private val customEntries = MutableStateFlow<List<CustomLlmEntry>>(emptyList())

    private val _modelsState = MutableStateFlow<List<ManagedLlmModelItem>>(emptyList())
    val modelsState: StateFlow<List<ManagedLlmModelItem>> = _modelsState.asStateFlow()

    private val _runtimeState = MutableStateFlow(
        LocalLlmRuntimeState(
            is64BitSupported = is64BitDevice(),
            deviceTotalRamGb = readDeviceRamGb(),
            freeStorageGb = readFreeStorageGb()
        )
    )
    val runtimeState: StateFlow<LocalLlmRuntimeState> = _runtimeState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val engineMutex = Mutex()
    private val tokenLock = Any()
    private val tokenBuffer = StringBuilder()

    @Volatile
    private var llamaAndroid: LlamaAndroid? = null

    @Volatile
    private var loadedContextId: Int? = null

    @Volatile
    private var loadedModelId: String? = null

    @Volatile
    private var loadedThreads: Int = 4

    @Volatile
    private var loadedContextSize: Int = 0

    @Volatile
    private var loadedBatchSize: Int = 0

    @Volatile
    private var cachedSelectedModelId: String = ""

    @Volatile
    private var cachedThreads: Int = 4

    @Volatile
    private var cachedGenerationConfig: LocalAiGenerationConfig = LocalAiGenerationConfig()

    init {
        customEntries.value = readCustomEntriesFromDisk()
        refreshCatalogState()
        scope.launch {
            preferencesRepository.preferences.collect { prefs ->
                cachedSelectedModelId = prefs.activeLocalLlmModelId
                val cfg = buildGenerationConfig(prefs)
                cachedGenerationConfig = cfg
                cachedThreads = cfg.threads
                _runtimeState.update { it.copy(threads = cachedThreads) }
                refreshCatalogState(selectedIdOverride = cachedSelectedModelId)
            }
        }
        observeBackgroundDownloads()
    }

    private fun observeBackgroundDownloads() {
        scope.launch {
            runCatching {
                WorkManager.getInstance(context)
                    .getWorkInfosByTagFlow(TAG_LLM_DOWNLOAD)
                    .collect { infos ->
                        infos.forEach { info ->
                            val modelId = extractModelIdFromTags(info.tags) ?: return@forEach
                            val spec = findModelSpec(modelId) ?: return@forEach
                            val partFile = File(modelsDir, "${spec.fileName}.part")
                            when (info.state) {
                                WorkInfo.State.ENQUEUED,
                                WorkInfo.State.BLOCKED,
                                WorkInfo.State.RUNNING -> {
                                    if (!activeWorkerModels.contains(modelId)) {
                                        val progBytes = info.progress.getLong(ModelDownloadWorker.KEY_BYTES_READ, -1L)
                                        val bytesRead = if (progBytes >= 0L) progBytes else if (partFile.exists()) partFile.length() else 0L
                                        val progTotal = info.progress.getLong(ModelDownloadWorker.KEY_TOTAL_BYTES, -1L)
                                        val totalBytes = if (progTotal > 0L) progTotal else spec.expectedSizeBytes
                                        val speed = if (info.state == WorkInfo.State.RUNNING) {
                                            info.progress.getLong(ModelDownloadWorker.KEY_SPEED_BPS, 0L)
                                        } else {
                                            0L
                                        }
                                        setInstallOverride(
                                            modelId,
                                            ModelInstallState.Downloading(bytesRead, totalBytes, speed)
                                        )
                                    }
                                }
                                WorkInfo.State.CANCELLED -> {
                                    if (partFile.exists()) partFile.delete()
                                    clearInstallOverride(modelId)
                                    refreshCatalogState()
                                }
                                WorkInfo.State.SUCCEEDED -> {
                                    clearInstallOverride(modelId)
                                    refreshCatalogState()
                                }
                                WorkInfo.State.FAILED -> {
                                    val targetFile = File(modelsDir, spec.fileName)
                                    if (!targetFile.exists()) {
                                        val errMsg = info.outputData.getString(ModelDownloadWorker.KEY_ERROR)
                                            ?: "تعذر إكمال التحميل"
                                        setInstallOverride(modelId, ModelInstallState.Error(errMsg))
                                    } else {
                                        clearInstallOverride(modelId)
                                        refreshCatalogState()
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun getModelsDirectory(): File = modelsDir

    fun findModelSpec(modelId: String): LocalLlmModelSpec? {
        return _modelsState.value.firstOrNull { it.spec.id == modelId }?.spec
            ?: LocalLlmCatalog.builtInModels.firstOrNull { it.id == modelId }
    }

    fun refreshCatalogState(selectedIdOverride: String? = null) {
        val selectedId = selectedIdOverride ?: cachedSelectedModelId
        val overrides = downloadOverrides.value
        val customs = customEntries.value.map { entry ->
            LocalLlmModelSpec(
                id = entry.id,
                name = entry.name,
                subtitleAr = "نموذج محلي مستورد بصيغة GGUF",
                tier = ModelTier.CUSTOM,
                fileName = entry.fileName,
                downloadUrl = null,
                expectedSizeBytes = entry.sizeBytes,
                minRamGb = if (entry.sizeBytes > 1_600_000_000L) 6 else 4,
                capabilitiesAr = "ملف محلي مخصص مستورد من جهازك (${LocalLlmCatalog.formatBytes(entry.sizeBytes)})",
                isCustom = true
            )
        }
        val allSpecs = LocalLlmCatalog.builtInModels + customs
        val currentLoadedId = loadedModelId
        val mapped = allSpecs.map { spec ->
            val file = File(modelsDir, spec.fileName)
            val override = overrides[spec.id]
            val installState = when {
                override is ModelInstallState.Downloading -> override
                file.exists() && file.length() > 1024L -> ModelInstallState.Downloaded(file.length())
                override is ModelInstallState.Error -> override
                else -> ModelInstallState.NotDownloaded
            }
            ManagedLlmModelItem(
                spec = spec,
                installState = installState,
                isSelected = spec.id == selectedId,
                isLoadedInMemory = spec.id == currentLoadedId && loadedContextId != null
            )
        }
        _modelsState.value = mapped
        _runtimeState.update {
            it.copy(
                activeModelId = currentLoadedId ?: selectedId.takeIf { s -> s.isNotBlank() },
                activeModelName = allSpecs.firstOrNull { s -> s.id == (currentLoadedId ?: selectedId) }?.name,
                freeStorageGb = readFreeStorageGb()
            )
        }
    }

    fun hasReadyDownloadedActiveModel(): Boolean {
        val selectedId = cachedSelectedModelId
        val target = _modelsState.value.firstOrNull { it.spec.id == selectedId }
            ?: _modelsState.value.firstOrNull { it.installState is ModelInstallState.Downloaded }
        return target?.installState is ModelInstallState.Downloaded
    }

    fun getPreferredDownloadedSpec(): LocalLlmModelSpec? {
        val items = _modelsState.value
        val selectedId = cachedSelectedModelId
        val selected = items.firstOrNull { it.spec.id == selectedId && it.installState is ModelInstallState.Downloaded }
        if (selected != null) return selected.spec
        return items.firstOrNull { it.installState is ModelInstallState.Downloaded }?.spec
    }

    fun downloadModel(modelId: String) {
        val spec = findModelSpec(modelId) ?: return
        if (spec.downloadUrl == null) return
        val targetFile = File(modelsDir, spec.fileName)
        if (targetFile.exists() && isValidGgufFile(targetFile)) {
            clearInstallOverride(modelId)
            refreshCatalogState()
            return
        }

        val partFile = File(modelsDir, "${spec.fileName}.part")
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val availableBytes = readAvailableStorageBytes()
        val remainingNeeded = (spec.expectedSizeBytes - existingBytes).coerceAtLeast(0L) + 120L * 1024L * 1024L
        if (availableBytes in 1 until remainingNeeded) {
            val msg = "المساحة الحرة غير كافية (المطلوب ~${LocalLlmCatalog.formatBytes(remainingNeeded)})"
            setInstallOverride(modelId, ModelInstallState.Error(msg))
            _statusMessage.value = msg
            return
        }

        cancelledModels.remove(modelId)
        setInstallOverride(
            modelId,
            ModelInstallState.Downloading(existingBytes, spec.expectedSizeBytes, 0L)
        )

        val enqueuedViaWorkManager = runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setConstraints(constraints)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to modelId))
                .addTag(TAG_LLM_DOWNLOAD)
                .addTag(downloadTagForModel(modelId))
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(modelId),
                ExistingWorkPolicy.REPLACE,
                req
            )
            true
        }.getOrDefault(false)

        if (enqueuedViaWorkManager) {
            _statusMessage.value = "بدأ التحميل في الخلفية لـ ${spec.name} (يستمر عند إغلاق التطبيق)"
            return
        }

        if (downloadJobs[modelId]?.isActive == true) return
        val job = scope.launch {
            try {
                downloadModelResumable(modelId)
            } finally {
                downloadJobs.remove(modelId)
            }
        }
        downloadJobs[modelId] = job
    }

    internal suspend fun downloadModelResumable(
        modelId: String,
        downloadUrlOverride: String? = null,
        clientOverride: OkHttpClient? = null,
        onProgress: (suspend (ModelInstallState.Downloading) -> Unit)? = null
    ): ModelDownloadOutcome = withContext(Dispatchers.IO) {
        val spec = findModelSpec(modelId)
            ?: return@withContext ModelDownloadOutcome.FatalFailure("النموذج غير موجود في الكتالوج")
        val url = downloadUrlOverride ?: spec.downloadUrl
            ?: return@withContext ModelDownloadOutcome.FatalFailure("لا يوجد رابط تنزيل لهذا النموذج")

        val targetFile = File(modelsDir, spec.fileName)
        val partFile = File(modelsDir, "${spec.fileName}.part")

        if (targetFile.exists() && isValidGgufFile(targetFile)) {
            clearInstallOverride(modelId)
            refreshCatalogState()
            return@withContext ModelDownloadOutcome.Success
        }

        activeWorkerModels.add(modelId)
        try {
            if (cancelledModels.contains(modelId)) {
                partFile.delete()
                clearInstallOverride(modelId)
                refreshCatalogState()
                return@withContext ModelDownloadOutcome.Cancelled
            }

            if (partFile.exists() && partFile.length() >= 4L && !isValidGgufPrefix(partFile)) {
                partFile.delete()
            }

            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val availableBytes = readAvailableStorageBytes()
            val requiredBytes = (spec.expectedSizeBytes - existingBytes).coerceAtLeast(0L) + 120L * 1024L * 1024L
            if (availableBytes in 1 until requiredBytes) {
                val msg = "المساحة الحرة غير كافية (المطلوب ~${LocalLlmCatalog.formatBytes(requiredBytes)})"
                setInstallOverride(modelId, ModelInstallState.Error(msg))
                _statusMessage.value = msg
                return@withContext ModelDownloadOutcome.FatalFailure(msg)
            }

            val initialState = ModelInstallState.Downloading(existingBytes, spec.expectedSizeBytes, 0L)
            setInstallOverride(modelId, initialState)
            onProgress?.invoke(initialState)

            val client = clientOverride ?: httpClientOverride ?: httpClient
            val outcome = executeResumableTransfer(
                modelId = modelId,
                spec = spec,
                url = url,
                client = client,
                targetFile = targetFile,
                partFile = partFile,
                existingBytes = existingBytes,
                allowRestartOn416 = true,
                onProgress = onProgress
            )
            outcome
        } catch (_: UserCancelledDownloadException) {
            partFile.delete()
            clearInstallOverride(modelId)
            refreshCatalogState()
            ModelDownloadOutcome.Cancelled
        } catch (ce: CancellationException) {
            if (cancelledModels.contains(modelId)) {
                partFile.delete()
                clearInstallOverride(modelId)
            } else {
                // Worker stopped temporarily (e.g. network drop or OS constraint): keep .part for resume
                val savedBytes = if (partFile.exists()) partFile.length() else 0L
                setInstallOverride(
                    modelId,
                    ModelInstallState.Downloading(savedBytes, spec.expectedSizeBytes, 0L)
                )
            }
            refreshCatalogState()
            throw ce
        } catch (ioe: IOException) {
            // Preserve .part on network error for WorkManager automatic resume
            val savedBytes = if (partFile.exists()) partFile.length() else 0L
            val msg = ioe.localizedMessage ?: "انقطع الاتصال — سيتم الاستئناف تلقائياً"
            setInstallOverride(
                modelId,
                ModelInstallState.Downloading(savedBytes, spec.expectedSizeBytes, 0L)
            )
            ModelDownloadOutcome.RetryableFailure(msg, savedBytes)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "تعذر تحميل النموذج"
            setInstallOverride(modelId, ModelInstallState.Error(msg))
            _statusMessage.value = msg
            ModelDownloadOutcome.FatalFailure(msg)
        } finally {
            downloadCalls.remove(modelId)
            activeWorkerModels.remove(modelId)
            refreshCatalogState()
        }
    }

    private suspend fun executeResumableTransfer(
        modelId: String,
        spec: LocalLlmModelSpec,
        url: String,
        client: OkHttpClient,
        targetFile: File,
        partFile: File,
        existingBytes: Long,
        allowRestartOn416: Boolean,
        onProgress: (suspend (ModelInstallState.Downloading) -> Unit)?
    ): ModelDownloadOutcome {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "MamoAccounting-Android/1.0")
            .header("Accept-Encoding", "identity")

        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = client.newCall(reqBuilder.build())
        downloadCalls[modelId] = call

        call.execute().use { response ->
            if (response.code == 416) {
                if (isValidGgufFile(partFile) && partFile.length() >= 1024L) {
                    promotePartToTarget(partFile, targetFile)
                    onModelDownloadCompleted(modelId, spec)
                    return ModelDownloadOutcome.Success
                }
                partFile.delete()
                if (allowRestartOn416) {
                    return executeResumableTransfer(
                        modelId = modelId,
                        spec = spec,
                        url = url,
                        client = client,
                        targetFile = targetFile,
                        partFile = partFile,
                        existingBytes = 0L,
                        allowRestartOn416 = false,
                        onProgress = onProgress
                    )
                }
                val errMsg = "فشل استئناف التحميل (HTTP 416)"
                setInstallOverride(modelId, ModelInstallState.Error(errMsg))
                return ModelDownloadOutcome.FatalFailure(errMsg)
            }

            if (!response.isSuccessful) {
                if (response.code in 500..599 || response.code == 429 || response.code == 408) {
                    val saved = if (partFile.exists()) partFile.length() else 0L
                    return ModelDownloadOutcome.RetryableFailure("خطأ مؤقت في الخادم (HTTP ${response.code})", saved)
                }
                val errMsg = "فشل التحميل (HTTP ${response.code})"
                setInstallOverride(modelId, ModelInstallState.Error(errMsg))
                _statusMessage.value = errMsg
                return ModelDownloadOutcome.FatalFailure(errMsg)
            }

            val body = response.body ?: return ModelDownloadOutcome.RetryableFailure(
                "استجابة التحميل فارغة",
                if (partFile.exists()) partFile.length() else 0L
            )

            val appendMode = response.code == 206 && existingBytes > 0L
            val contentLength = body.contentLength()
            val total = if (appendMode) {
                parseContentRangeTotal(
                    contentRangeHeader = response.header("Content-Range"),
                    resumeOffset = existingBytes,
                    bodyLength = contentLength,
                    fallbackTotal = spec.expectedSizeBytes
                )
            } else {
                contentLength.takeIf { it > 0L } ?: spec.expectedSizeBytes
            }

            body.byteStream().use { input ->
                FileOutputStream(partFile, appendMode).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var bytesReadTotal = if (appendMode) existingBytes else 0L
                    var lastUiTick = System.currentTimeMillis()
                    var bytesAtLastTick = bytesReadTotal

                    val startProgress = ModelInstallState.Downloading(bytesReadTotal, total, 0L)
                    setInstallOverride(modelId, startProgress)
                    onProgress?.invoke(startProgress)

                    while (true) {
                        coroutineContext.ensureActive()
                        if (cancelledModels.contains(modelId)) {
                            throw UserCancelledDownloadException()
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        bytesReadTotal += read

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - lastUiTick
                        if (elapsedMs >= 200L || (total > 0L && bytesReadTotal >= total)) {
                            val speed = if (elapsedMs > 0L) {
                                ((bytesReadTotal - bytesAtLastTick) * 1000L) / elapsedMs
                            } else {
                                0L
                            }
                            val prog = ModelInstallState.Downloading(
                                bytesRead = bytesReadTotal,
                                totalBytes = total.coerceAtLeast(bytesReadTotal),
                                speedBytesPerSec = speed.coerceAtLeast(0L)
                            )
                            setInstallOverride(modelId, prog)
                            onProgress?.invoke(prog)
                            lastUiTick = now
                            bytesAtLastTick = bytesReadTotal
                        }
                    }
                    output.flush()
                }
            }
        }

        if (cancelledModels.contains(modelId)) {
            throw UserCancelledDownloadException()
        }

        if (!isValidGgufFile(partFile)) {
            partFile.delete()
            val errMsg = "الملف المحمّل لا يطابق صيغة GGUF الصالحة."
            setInstallOverride(modelId, ModelInstallState.Error(errMsg))
            _statusMessage.value = errMsg
            return ModelDownloadOutcome.FatalFailure(errMsg)
        }

        promotePartToTarget(partFile, targetFile)
        onModelDownloadCompleted(modelId, spec)
        return ModelDownloadOutcome.Success
    }

    private suspend fun onModelDownloadCompleted(modelId: String, spec: LocalLlmModelSpec) {
        clearInstallOverride(modelId)
        if (cachedSelectedModelId.isBlank()) {
            cachedSelectedModelId = modelId
            preferencesRepository.setActiveLocalLlmModelId(modelId)
        }
        refreshCatalogState()
        _statusMessage.value = "تم تحميل نموذج ${spec.name} بنجاح ✓"
    }

    private fun promotePartToTarget(partFile: File, targetFile: File) {
        if (targetFile.exists()) targetFile.delete()
        if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
        }
    }

    fun cancelDownload(modelId: String) {
        cancelledModels.add(modelId)
        downloadCalls.remove(modelId)?.cancel()
        downloadJobs.remove(modelId)?.cancel()
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(modelId))
        }
        val spec = findModelSpec(modelId)
        if (spec != null) {
            File(modelsDir, "${spec.fileName}.part").delete()
        }
        clearInstallOverride(modelId)
        refreshCatalogState()
        _statusMessage.value = "تم إلغاء التحميل"
    }

    suspend fun importCustomGguf(uri: Uri, preferredName: String? = null): Result<LocalLlmModelSpec> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val resolvedDisplayName = preferredName?.takeIf { it.isNotBlank() }
                ?: queryDisplayName(uri)
                ?: "model_${System.currentTimeMillis()}.gguf"
            val sanitizedName = resolvedDisplayName
                .replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_")
                .trim()
                .ifBlank { "custom_model.gguf" }
            val finalFileName = "custom_${System.currentTimeMillis()}_" +
                (if (sanitizedName.endsWith(".gguf", ignoreCase = true)) sanitizedName else "$sanitizedName.gguf")
                    .replace(" ", "_")

            val partFile = File(modelsDir, "$finalFileName.part")
            val targetFile = File(modelsDir, finalFileName)
            try {
                resolver.openInputStream(uri)?.use { input ->
                    validateAndCopyGgufStream(input, partFile)
                } ?: throw IllegalStateException("تعذر فتح الملف المختار من الجهاز")

                if (!isValidGgufFile(partFile)) {
                    throw IllegalStateException("الملف المختار ليس ملف نموذج GGUF صالحاً")
                }
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
            } finally {
                if (partFile.exists()) partFile.delete()
            }

            val id = "custom_${System.currentTimeMillis()}"
            val entry = CustomLlmEntry(
                id = id,
                name = resolvedDisplayName.removeSuffix(".gguf").ifBlank { "نموذج GGUF مخصص" },
                fileName = finalFileName,
                sizeBytes = targetFile.length(),
                addedAt = System.currentTimeMillis()
            )
            val updated = customEntries.value + entry
            customEntries.value = updated
            writeCustomEntriesToDisk(updated)
            preferencesRepository.setActiveLocalLlmModelId(id)
            refreshCatalogState(selectedIdOverride = id)
            _statusMessage.value = "تم استيراد النموذج ${entry.name} بنجاح ✓"

            LocalLlmModelSpec(
                id = entry.id,
                name = entry.name,
                subtitleAr = "نموذج محلي مستورد بصيغة GGUF",
                tier = ModelTier.CUSTOM,
                fileName = entry.fileName,
                downloadUrl = null,
                expectedSizeBytes = entry.sizeBytes,
                minRamGb = if (entry.sizeBytes > 1_600_000_000L) 6 else 4,
                capabilitiesAr = "ملف محلي مخصص (${LocalLlmCatalog.formatBytes(entry.sizeBytes)})",
                isCustom = true
            )
        }.onFailure {
            _statusMessage.value = it.localizedMessage ?: "فشل استيراد ملف GGUF"
        }
    }

    suspend fun activateModel(modelId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val spec = _modelsState.value.firstOrNull { it.spec.id == modelId }?.spec
            ?: return@withContext Result.failure(IllegalArgumentException("النموذج غير موجود"))
        val file = File(modelsDir, spec.fileName)
        if (!file.exists() || file.length() <= 1024L) {
            val err = IllegalStateException("النموذج غير محمّل بعد على الجهاز")
            _statusMessage.value = err.message
            return@withContext Result.failure(err)
        }
        preferencesRepository.setActiveLocalLlmModelId(modelId)
        val loadRes = ensureModelLoaded(modelId)
        refreshCatalogState(selectedIdOverride = modelId)
        loadRes.onSuccess {
            _statusMessage.value = "تم تفعيل النموذج المحلي: ${spec.name} ✓"
        }.onFailure {
            _statusMessage.value = "تم اختيار ${spec.name} — تعذر التشغيل في الذاكرة: ${it.localizedMessage}"
        }
        loadRes
    }

    suspend fun unloadModel() {
        engineMutex.withLock {
            releaseLoadedContextInternal()
            refreshCatalogState()
        }
    }

    suspend fun deleteModel(modelId: String): Result<Unit> = withContext(Dispatchers.IO) {
        cancelDownload(modelId)
        val item = _modelsState.value.firstOrNull { it.spec.id == modelId }
            ?: return@withContext Result.success(Unit)
        if (loadedModelId == modelId) {
            unloadModel()
        }
        val file = File(modelsDir, item.spec.fileName)
        val partFile = File(modelsDir, "${item.spec.fileName}.part")
        if (file.exists()) file.delete()
        if (partFile.exists()) partFile.delete()

        if (item.spec.isCustom) {
            val remaining = customEntries.value.filterNot { it.id == modelId }
            customEntries.value = remaining
            writeCustomEntriesToDisk(remaining)
        }
        clearInstallOverride(modelId)

        if (cachedSelectedModelId == modelId) {
            cachedSelectedModelId = ""
            preferencesRepository.setActiveLocalLlmModelId("")
        }
        refreshCatalogState()
        _statusMessage.value = "تم حذف النموذج وتحرير المساحة بنجاح"
        Result.success(Unit)
    }

    suspend fun setThreads(threads: Int) {
        val clamped = threads.coerceIn(1, 8)
        cachedThreads = clamped
        preferencesRepository.setLocalLlmThreads(clamped)
        _runtimeState.update { it.copy(threads = clamped) }
    }

    suspend fun ensureModelLoaded(modelId: String): Result<Unit> = engineMutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = preferencesRepository.preferences.first()
            val config = buildGenerationConfig(prefs)
            cachedGenerationConfig = config
            cachedThreads = config.threads

            val desiredCtx = config.contextSize.coerceIn(1024, 8192)
            val desiredBatch = config.batchSize.coerceIn(64, desiredCtx.coerceAtMost(512))

            if (loadedContextId != null &&
                loadedModelId == modelId &&
                loadedThreads == config.threads &&
                loadedContextSize == desiredCtx &&
                loadedBatchSize == desiredBatch
            ) {
                return@withContext Result.success(Unit)
            }
            if (!is64BitDevice()) {
                val err = UnsupportedOperationException("التشغيل المحلي المباشر للنماذج يتطلب معمارية 64-بت.")
                _runtimeState.update { it.copy(is64BitSupported = false, lastError = err.message) }
                return@withContext Result.failure(err)
            }

            val spec = _modelsState.value.firstOrNull { it.spec.id == modelId }?.spec
                ?: return@withContext Result.failure(IllegalStateException("النموذج المحدد غير متوفر"))
            val file = File(modelsDir, spec.fileName)
            if (!file.exists() || !isValidGgufFile(file)) {
                val err = IllegalStateException("ملف النموذج مفقود أو لا يطابق صيغة GGUF الصالحة")
                _runtimeState.update { it.copy(lastError = err.message) }
                return@withContext Result.failure(err)
            }

            _runtimeState.update {
                it.copy(isLoadingModel = true, lastError = null, activeModelId = modelId, activeModelName = spec.name)
            }

            return@withContext try {
                releaseLoadedContextInternal()
                val llama = getOrCreateLlamaAndroid()
                val uri = Uri.fromFile(file)

                val candidateProfiles = buildList {
                    add(desiredCtx to desiredBatch)
                    if (desiredCtx > 2048 || desiredBatch > 256) {
                        add(2048 to desiredBatch.coerceAtMost(256))
                    }
                    if (desiredCtx > 1024) {
                        add(1024 to 128)
                    }
                }.distinct()

                var startedCtxId: Int? = null
                var actualCtx = desiredCtx
                var actualBatch = desiredBatch

                for ((tryCtx, tryBatch) in candidateProfiles) {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw IllegalStateException("تعذر فتح ملف النموذج للقراءة")
                    val fd = pfd.detachFd()
                    val params = buildEngineInitParams(
                        modelUri = uri.toString(),
                        fd = fd,
                        contextSize = tryCtx,
                        batchSize = tryBatch,
                        threads = config.threads
                    )
                    val result = runCatching {
                        llama.startEngine(params) { tokenChunk ->
                            val currentLen: Int
                            val snapshot: String
                            synchronized(tokenLock) {
                                tokenBuffer.append(tokenChunk)
                                snapshot = tokenBuffer.toString()
                                currentLen = (_runtimeState.value.generatedTokensCount + 1)
                            }
                            _runtimeState.update {
                                it.copy(
                                    streamingText = sanitizeLlmOutput(snapshot),
                                    generatedTokensCount = currentLen
                                )
                            }
                        }
                    }.getOrNull()
                    val candidateId = (result?.get("contextId") as? Number)?.toInt()
                    if (candidateId != null) {
                        startedCtxId = candidateId
                        actualCtx = tryCtx
                        actualBatch = tryBatch
                        break
                    }
                }

                val ctxId = startedCtxId ?: throw IllegalStateException(
                    "تعذر تهيئة سياق النموذج في الذاكرة (الرام المتاح ${String.format(java.util.Locale.US, "%.1f", readDeviceRamGb())} GB قد لا يكفي لهذا الحجم — جرّب النموذج الخفيف أو خفّض Context)"
                )

                loadedContextId = ctxId
                loadedModelId = modelId
                loadedThreads = config.threads
                loadedContextSize = actualCtx
                loadedBatchSize = actualBatch

                if (actualCtx < desiredCtx) {
                    _statusMessage.value = "تم تشغيل النموذج بسياق آمن ($actualCtx رمز) لتوافق ذاكرة الجهاز"
                }

                _runtimeState.update {
                    it.copy(
                        isLoadingModel = false,
                        activeModelId = modelId,
                        activeModelName = spec.name,
                        loadedContextSize = actualCtx,
                        loadedBatchSize = actualBatch,
                        lastError = null
                    )
                }
                refreshCatalogState()
                Result.success(Unit)
            } catch (t: Throwable) {
                releaseLoadedContextInternal()
                val errMsg = t.localizedMessage ?: "تعذر تحميل النموذج في الذاكرة"
                _runtimeState.update { it.copy(isLoadingModel = false, lastError = errMsg) }
                refreshCatalogState()
                Result.failure(t)
            }
        }
    }

    suspend fun generateGroundedReply(
        question: String,
        grounding: DatabaseGroundingContext,
        recentHistory: List<AdvisorMessageEntity>,
        canViewProfits: Boolean,
        canViewCostPrice: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val targetSpec = getPreferredDownloadedSpec()
            ?: return@withContext Result.failure(IllegalStateException("لا يوجد نموذج ذكاء اصطناعي محمّل حالياً"))

        val loadRes = ensureModelLoaded(targetSpec.id)
        if (loadRes.isFailure) {
            return@withContext Result.failure(loadRes.exceptionOrNull() ?: IllegalStateException("فشل تهيئة النموذج"))
        }

        val ctxId = loadedContextId
            ?: return@withContext Result.failure(IllegalStateException("السياق غير نشط"))
        val llama = llamaAndroid
            ?: return@withContext Result.failure(IllegalStateException("محرك Llama غير مهيأ"))

        engineMutex.withLock {
            val genStartMs = System.currentTimeMillis()
            try {
                synchronized(tokenLock) {
                    tokenBuffer.setLength(0)
                }
                val prefs = preferencesRepository.preferences.first()
                val config = buildGenerationConfig(prefs)
                cachedGenerationConfig = config

                val effectiveCtx = loadedContextSize.takeIf { it > 0 } ?: config.contextSize
                val effectiveMaxTokens = config.maxTokens.coerceIn(96, (effectiveCtx / 2).coerceAtLeast(128))
                val maxPromptTokens = (effectiveCtx - effectiveMaxTokens - 48).coerceAtLeast(256)

                _runtimeState.update {
                    it.copy(
                        isGenerating = true,
                        streamingText = "",
                        generatedTokensCount = 0,
                        lastError = null
                    )
                }

                // Budget Arabic text safely under the active context window and verify via tokenize()
                var contextCharCap = computePromptCharBudget(
                    maxPromptTokens = maxPromptTokens,
                    groundingDepth = config.groundingDepth
                )
                var historyLimit = config.groundingDepth.maxHistoryTurns
                val usableHistory = recentHistory.filter { it.messageText.isNotBlank() && it.id != "welcome" }

                var formattedPrompt = ""
                var measuredPromptTokens = 0

                for (attempt in 0 until 5) {
                    val systemPrompt = buildSystemPromptText(
                        config = config,
                        groundingContext = grounding.structuredPromptContext,
                        canViewProfits = canViewProfits,
                        canViewCostPrice = canViewCostPrice,
                        maxContextChars = contextCharCap
                    )
                    val trimmedHistory = if (historyLimit > 0) usableHistory.takeLast(historyLimit) else emptyList()
                    val perMsgCap = if (contextCharCap < 1000) 220 else 360
                    val chatMessages = buildList {
                        add(mapOf("role" to "system", "content" to systemPrompt))
                        trimmedHistory.forEach { msg ->
                            add(
                                mapOf(
                                    "role" to if (msg.isUser) "user" else "assistant",
                                    "content" to msg.messageText.take(perMsgCap)
                                )
                            )
                        }
                        add(mapOf("role" to "user", "content" to question.take(900)))
                    }

                    formattedPrompt = runCatching {
                        llama.getFormattedChat(ctxId, chatMessages, "").firstOrNull().orEmpty()
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: buildFallbackChatMlPrompt(chatMessages)

                    measuredPromptTokens = runCatching {
                        val tokMap = llama.tokenize(ctxId, formattedPrompt).firstOrNull()
                        (tokMap?.get("tokens") as? List<*>)?.size ?: estimateTokenCount(formattedPrompt)
                    }.getOrElse {
                        estimateTokenCount(formattedPrompt)
                    }

                    if (measuredPromptTokens <= maxPromptTokens) {
                        break
                    }
                    // Shrink context & history proportionally to fit inside n_ctx without overflow
                    val overflowRatio = maxPromptTokens.toDouble() / measuredPromptTokens.coerceAtLeast(1).toDouble()
                    contextCharCap = (contextCharCap * overflowRatio * 0.78).toInt().coerceAtLeast(240)
                    historyLimit = (historyLimit - 1).coerceAtLeast(0)
                }

                _runtimeState.update { it.copy(lastPromptTokens = measuredPromptTokens) }

                val completionParams = buildCompletionParams(
                    prompt = formattedPrompt,
                    maxTokens = effectiveMaxTokens,
                    config = config.copy(threads = loadedThreads.coerceIn(1, 8))
                )
                val completionResult = llama.launchCompletion(ctxId, completionParams)

                val streamedText = synchronized(tokenLock) { tokenBuffer.toString() }
                val rawResultText = (completionResult?.get("text") as? String).orEmpty()
                val chosen = sanitizeLlmOutput(if (streamedText.isNotBlank()) streamedText else rawResultText)

                if (chosen.isBlank()) {
                    val diagnosticDetail = when {
                        completionResult == null ->
                            "فشل التوليد في المحرك الأصلي (السياق $effectiveCtx رمز / البرومبت $measuredPromptTokens رمز) — جرّب رفع Context أو خفض عمق البيانات"
                        else ->
                            "لم يصدر النموذج نصاً مكتوباً (تمت قراءة $measuredPromptTokens رمزاً من أصل $effectiveCtx)"
                    }
                    throw IllegalStateException(diagnosticDetail)
                }
                val duration = (System.currentTimeMillis() - genStartMs).coerceAtLeast(0L)
                _runtimeState.update { it.copy(lastDurationMs = duration, lastError = null) }
                Result.success(chosen)
            } catch (ce: CancellationException) {
                runCatching { llama.stopCompletion(ctxId) }
                throw ce
            } catch (t: Throwable) {
                val errMsg = t.localizedMessage ?: "تعذر إتمام التوليد المحلي"
                _runtimeState.update {
                    it.copy(
                        lastError = errMsg,
                        lastDurationMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(0L)
                    )
                }
                Result.failure(t)
            } finally {
                _runtimeState.update {
                    it.copy(isGenerating = false, streamingText = "")
                }
            }
        }
    }

    fun stopGeneration() {
        val ctxId = loadedContextId ?: return
        val llama = llamaAndroid ?: return
        scope.launch {
            runCatching { llama.stopCompletion(ctxId) }
            _runtimeState.update { it.copy(isGenerating = false) }
        }
    }

    private fun releaseLoadedContextInternal() {
        val ctxId = loadedContextId
        if (ctxId != null) {
            runCatching { llamaAndroid?.releaseContext(ctxId) }
        }
        loadedContextId = null
        loadedModelId = null
        loadedContextSize = 0
        loadedBatchSize = 0
        _runtimeState.update {
            it.copy(
                isLoadingModel = false,
                isGenerating = false,
                streamingText = "",
                loadedContextSize = 0,
                loadedBatchSize = 0
            )
        }
    }

    private fun getOrCreateLlamaAndroid(): LlamaAndroid {
        return llamaAndroid ?: LlamaAndroid(context.contentResolver).also { llamaAndroid = it }
    }

    private fun setInstallOverride(id: String, state: ModelInstallState) {
        downloadOverrides.update { it + (id to state) }
        refreshCatalogState()
    }

    private fun clearInstallOverride(id: String) {
        downloadOverrides.update { it - id }
    }

    private fun validateAndCopyGgufStream(input: InputStream, destination: File) {
        val header = ByteArray(4)
        var readHeader = 0
        while (readHeader < 4) {
            val n = input.read(header, readHeader, 4 - readHeader)
            if (n == -1) break
            readHeader += n
        }
        if (readHeader < 4 || !isGgufHeader(header)) {
            throw IllegalArgumentException("الملف المختار لا يحتوي على ترويسة GGUF الصالحة.")
        }
        FileOutputStream(destination).use { out ->
            out.write(header, 0, readHeader)
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                out.write(buffer, 0, read)
            }
            out.flush()
        }
    }

    internal fun isValidGgufFile(file: File): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        return isValidGgufPrefix(file)
    }

    private fun isValidGgufPrefix(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(4)
                val n = stream.read(header)
                n == 4 && isGgufHeader(header)
            }
        }.getOrDefault(false)
    }

    private fun isGgufHeader(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'G'.code.toByte() &&
            bytes[2] == 'U'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun readCustomEntriesFromDisk(): List<CustomLlmEntry> {
        if (!customCatalogFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CustomLlmEntry>>(customCatalogFile.readText())
                .filter { File(modelsDir, it.fileName).exists() }
        }.getOrDefault(emptyList())
    }

    private fun writeCustomEntriesToDisk(entries: List<CustomLlmEntry>) {
        runCatching {
            customCatalogFile.writeText(json.encodeToString(entries))
        }
    }

    private fun is64BitDevice(): Boolean {
        return runCatching {
            val abis = Build.SUPPORTED_64_BIT_ABIS
            abis != null && abis.isNotEmpty()
        }.getOrDefault(true)
    }

    private fun readDeviceRamGb(): Double {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                info.totalMem / (1024.0 * 1024.0 * 1024.0)
            } else 0.0
        }.getOrDefault(0.0)
    }

    private fun readAvailableStorageBytes(): Long {
        return runCatching {
            val stat = StatFs(modelsDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    private fun readFreeStorageGb(): Double {
        return readAvailableStorageBytes() / (1024.0 * 1024.0 * 1024.0)
    }

    private fun buildFallbackChatMlPrompt(messages: List<Map<String, Any>>): String = buildString {
        messages.forEach { msg ->
            append("<|im_start|>").append(msg["role"]).append('\n')
            append(msg["content"]).append("<|im_end|>\n")
        }
        append("<|im_start|>assistant\n")
    }

    internal fun sanitizeLlmOutput(raw: String): String {
        return raw
            .replace("<|im_end|>", "")
            .replace("<|endoftext|>", "")
            .replace("<|eot_id|>", "")
            .trim()
    }

    companion object {
        const val TAG_LLM_DOWNLOAD = "mamo_llm_download"
        private const val MODEL_TAG_PREFIX = "mamo_llm_download_"

        val DEFAULT_STOP_WORDS = listOf(
            "<|im_end|>",
            "<|endoftext|>",
            "<|eot_id|>",
            "</s>",
            "<|end|>",
            "<|user|>"
        )

        fun buildGenerationConfig(prefs: AppPreferences): LocalAiGenerationConfig {
            val ctx = prefs.localLlmContextSize.coerceIn(1024, 8192)
            return LocalAiGenerationConfig(
                taskPreset = AiTaskPreset.fromId(prefs.aiTaskPresetId),
                customSystemPrompt = prefs.aiCustomSystemPrompt.trim(),
                maxTokens = prefs.localLlmMaxTokens.coerceIn(128, 2048),
                contextSize = ctx,
                batchSize = prefs.localLlmBatchSize.coerceIn(64, ctx.coerceAtMost(512)),
                temperature = prefs.localLlmTemperature.coerceIn(0.0, 1.5),
                topP = prefs.localLlmTopP.coerceIn(0.1, 1.0),
                topK = prefs.localLlmTopK.coerceIn(1, 100),
                minP = prefs.localLlmMinP.coerceIn(0.0, 0.5),
                repeatPenalty = prefs.localLlmRepeatPenalty.coerceIn(1.0, 1.5),
                threads = prefs.localLlmThreads.coerceIn(1, 8),
                groundingDepth = AiGroundingDepth.fromId(prefs.localLlmGroundingDepthId)
            )
        }

        internal fun buildEngineInitParams(
            modelUri: String,
            fd: Int,
            contextSize: Int,
            batchSize: Int,
            threads: Int
        ): Map<String, Any> = mapOf(
            "model" to modelUri,
            "model_fd" to fd,
            "use_mmap" to true,
            "use_mlock" to false,
            "n_ctx" to contextSize.coerceIn(1024, 8192),
            "n_batch" to batchSize.coerceIn(64, contextSize.coerceAtMost(512)),
            "n_threads" to threads.coerceIn(1, 8),
            "n_gpu_layers" to 0,
            "embedding" to false,
            "vocab_only" to false,
            "lora" to "",
            "lora_scaled" to 1.0,
            "rope_freq_base" to 0.0,
            "rope_freq_scale" to 0.0
        )

        internal fun buildCompletionParams(
            prompt: String,
            maxTokens: Int,
            config: LocalAiGenerationConfig
        ): Map<String, Any> = mapOf(
            "prompt" to prompt,
            "emit_partial_completion" to true,
            "n_predict" to maxTokens.coerceIn(64, 2048),
            "n_threads" to config.threads.coerceIn(1, 8),
            "temperature" to config.temperature.coerceIn(0.0, 1.5),
            "top_p" to config.topP.coerceIn(0.1, 1.0),
            "top_k" to config.topK.coerceIn(1, 100),
            "min_p" to config.minP.coerceIn(0.0, 0.5),
            "penalty_repeat" to config.repeatPenalty.coerceIn(1.0, 1.5),
            "seed" to -1,
            "stop" to DEFAULT_STOP_WORDS
        )

        internal fun computePromptCharBudget(
            maxPromptTokens: Int,
            groundingDepth: AiGroundingDepth
        ): Int {
            // Arabic + Markdown tokenizes densely (~1.1-1.6 tokens/char in Qwen2.5 BPE).
            // Keeping context budget proportional prevents exceeding n_ctx before tokenize().
            val safeChars = (maxPromptTokens * 0.72 * groundingDepth.promptBudgetShare).toInt()
            return safeChars.coerceIn(280, 4600)
        }

        internal fun estimateTokenCount(text: String): Int {
            if (text.isBlank()) return 0
            var estimated = 0.0
            for (ch in text) {
                estimated += if (ch.code in 0x0600..0x06FF) 1.35 else 0.45
            }
            return estimated.toInt().coerceAtLeast(1)
        }

        internal fun buildSystemPromptText(
            config: LocalAiGenerationConfig,
            groundingContext: String,
            canViewProfits: Boolean,
            canViewCostPrice: Boolean,
            maxContextChars: Int
        ): String {
            val permissionPolicy = if (canViewProfits && canViewCostPrice) {
                "المستخدم يملك صلاحية المدير للاطلاع على التكاليف والأرباح."
            } else {
                "تنبيه أمني صارم: المستخدم لا يملك صلاحية رؤية أسعار الشراء أو التكلفة أو صافي الربح؛ امتنع عن ذكر أي تكلفة أو هامش ربح."
            }
            val header = buildString {
                appendLine(config.taskPreset.systemInstructionAr)
                if (config.customSystemPrompt.isNotBlank()) {
                    appendLine("تعليمات المالك المخصصة: ${config.customSystemPrompt.take(700)}")
                }
                appendLine(permissionPolicy)
            }.trim()

            val boundedContext = groundingContext.take(maxContextChars.coerceAtLeast(200))
            return "$header\n\n$boundedContext"
        }

        fun downloadTagForModel(modelId: String): String = "$MODEL_TAG_PREFIX$modelId"

        fun uniqueWorkName(modelId: String): String = "llm_model_download_$modelId"

        fun extractModelIdFromTags(tags: Set<String>): String? {
            return tags.firstOrNull { it.startsWith(MODEL_TAG_PREFIX) }
                ?.removePrefix(MODEL_TAG_PREFIX)
                ?.takeIf { it.isNotBlank() }
        }

        internal fun parseContentRangeTotal(
            contentRangeHeader: String?,
            resumeOffset: Long,
            bodyLength: Long,
            fallbackTotal: Long
        ): Long {
            val slashPart = contentRangeHeader
                ?.substringAfter('/', "")
                ?.trim()
                ?.takeIf { it != "*" }
                ?.toLongOrNull()
            if (slashPart != null && slashPart > 0L) {
                return slashPart
            }
            if (bodyLength > 0L) {
                return resumeOffset + bodyLength
            }
            return fallbackTotal.coerceAtLeast(resumeOffset)
        }
    }
}
