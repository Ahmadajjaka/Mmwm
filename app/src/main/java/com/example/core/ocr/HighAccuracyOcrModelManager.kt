package com.example.core.ocr

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class HighAccuracyOcrState(
    val isDownloaded: Boolean = false,
    val isEnabled: Boolean = false,
    val installedSizeBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val progressFraction: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = DEFAULT_ESTIMATED_TOTAL_BYTES,
    val currentStepLabelAr: String = "",
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val isActive: Boolean
        get() = isDownloaded && isEnabled

    companion object {
        const val DEFAULT_ESTIMATED_TOTAL_BYTES: Long = 30L * 1024L * 1024L
    }
}

class HighAccuracyOcrModelManager(
    context: Context,
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val modelUrls: Map<String, String> = DEFAULT_BEST_MODEL_URLS,
    private val minValidBytesPerModel: Long = DEFAULT_MIN_VALID_MODEL_BYTES,
    private val requiredFreeSpaceBytes: Long = DEFAULT_REQUIRED_FREE_BYTES
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeCall: Call? = null

    private val _state = MutableStateFlow(readDiskAndPrefsState())
    val state: StateFlow<HighAccuracyOcrState> = _state.asStateFlow()

    fun refreshState() {
        val current = _state.value
        val diskState = readDiskAndPrefsState()
        _state.value = if (current.isDownloading) {
            current.copy(
                isDownloaded = diskState.isDownloaded,
                installedSizeBytes = diskState.installedSizeBytes
            )
        } else {
            diskState.copy(
                errorMessage = current.errorMessage,
                statusMessage = current.statusMessage
            )
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun startDownload(): Job {
        val existing = activeJob
        if (existing != null && existing.isActive) return existing

        val job = scope.launch {
            runDownloadInternal()
        }
        activeJob = job
        return job
    }

    internal suspend fun runDownloadInternal() {
        val bestTessDir = tessBestDataDir(appContext).apply { mkdirs() }
        val orderedLangs = listOf("ara.traineddata", "eng.traineddata")
        val partFiles = mutableListOf<File>()

        try {
            val available = readAvailableBytes(bestTessDir)
            if (available in 1 until requiredFreeSpaceBytes) {
                val msg = "المساحة الحرة غير كافية لتحميل حزمة OCR عالية الدقة (المطلوب ~${formatSizeMb(requiredFreeSpaceBytes)})"
                _state.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = msg,
                        statusMessage = null
                    )
                }
                return
            }

            _state.update {
                it.copy(
                    isDownloading = true,
                    progressFraction = 0f,
                    downloadedBytes = 0L,
                    totalBytes = HighAccuracyOcrState.DEFAULT_ESTIMATED_TOTAL_BYTES,
                    currentStepLabelAr = "جارٍ بدء التحميل...",
                    errorMessage = null,
                    statusMessage = null
                )
            }

            val langTotals = mutableMapOf(
                "ara.traineddata" to 14_700_000L,
                "eng.traineddata" to 15_400_000L
            )
            var completedSoFar = 0L

            for ((index, fileName) in orderedLangs.withIndex()) {
                coroutineContext.ensureActive()
                val url = modelUrls[fileName]
                    ?: throw IllegalStateException("رابط تحميل النموذج غير متوفر: $fileName")
                val langLabel = if (fileName.startsWith("ara")) "اللغة العربية (ara)" else "اللغة الإنجليزية (eng)"
                val partFile = File(bestTessDir, "$fileName.part")
                partFiles += partFile
                if (partFile.exists()) partFile.delete()

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "MamoAccounting-Android/1.0")
                    .build()

                val call = httpClient.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("فشل تحميل $langLabel (HTTP ${response.code})")
                    }
                    val body = response.body ?: throw IllegalStateException("استجابة التحميل فارغة لـ $langLabel")
                    val contentLength = body.contentLength().takeIf { it > 0L }
                    if (contentLength != null) {
                        langTotals[fileName] = contentLength
                    }
                    val estimatedGrandTotal = orderedLangs.sumOf { langTotals[it] ?: 15_000_000L }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var fileBytes = 0L
                            var lastTick = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                fileBytes += read

                                val now = System.currentTimeMillis()
                                if (now - lastTick >= 100L || read == 0) {
                                    lastTick = now
                                    val cumulative = completedSoFar + fileBytes
                                    val frac = (cumulative.toFloat() / estimatedGrandTotal.toFloat().coerceAtLeast(1f))
                                        .coerceIn(0f, 0.99f)
                                    _state.update {
                                        it.copy(
                                            isDownloading = true,
                                            progressFraction = frac,
                                            downloadedBytes = cumulative,
                                            totalBytes = estimatedGrandTotal,
                                            currentStepLabelAr = "جارٍ تحميل $langLabel (${index + 1}/${orderedLangs.size})..."
                                        )
                                    }
                                }
                            }
                            output.flush()
                            completedSoFar += fileBytes
                        }
                    }
                }

                if (!isValidTrainedDataFile(partFile, minValidBytesPerModel)) {
                    partFile.delete()
                    throw IllegalStateException("الملف المحمّل ($fileName) غير صالح أو ناقص. تحقق من الاتصال وأعد المحاولة.")
                }
            }

            // Atomically promote both validated .part files into .traineddata
            for (fileName in orderedLangs) {
                val partFile = File(bestTessDir, "$fileName.part")
                val targetFile = File(bestTessDir, fileName)
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
            }

            prefs.edit().putBoolean(KEY_USE_HIGH_ACCURACY, true).apply()
            val installedBytes = orderedLangs.sumOf { File(bestTessDir, it).length() }
            _state.value = HighAccuracyOcrState(
                isDownloaded = true,
                isEnabled = true,
                installedSizeBytes = installedBytes,
                isDownloading = false,
                progressFraction = 1f,
                downloadedBytes = installedBytes,
                totalBytes = installedBytes,
                currentStepLabelAr = "",
                errorMessage = null,
                statusMessage = "تم تحميل وتفعيل حزمة OCR عالية الدقة بنجاح ✓"
            )
        } catch (ce: CancellationException) {
            partFiles.forEach { runCatching { it.delete() } }
            val base = readDiskAndPrefsState()
            _state.value = base.copy(statusMessage = "تم إلغاء تحميل حزمة الدقة العالية")
            throw ce
        } catch (t: Throwable) {
            partFiles.forEach { runCatching { it.delete() } }
            val base = readDiskAndPrefsState()
            _state.value = base.copy(
                errorMessage = t.localizedMessage ?: "تعذر تحميل حزمة OCR عالية الدقة",
                statusMessage = null
            )
        } finally {
            activeCall = null
            activeJob = null
        }
    }

    fun cancelDownload() {
        runCatching { activeCall?.cancel() }
        activeJob?.cancel()
        tessBestDataDir(appContext).listFiles()?.forEach { f ->
            if (f.name.endsWith(".part")) runCatching { f.delete() }
        }
        val base = readDiskAndPrefsState()
        _state.value = base.copy(statusMessage = "تم إلغاء التحميل")
    }

    fun setEnabled(enabled: Boolean) {
        val downloaded = areBestModelsInstalled(appContext, minValidBytesPerModel)
        val actualEnabled = enabled && downloaded
        prefs.edit().putBoolean(KEY_USE_HIGH_ACCURACY, actualEnabled).apply()
        val disk = readDiskAndPrefsState()
        _state.value = disk.copy(
            isEnabled = actualEnabled,
            statusMessage = when {
                enabled && !downloaded -> "يرجى تحميل حزمة الدقة العالية أولاً"
                actualEnabled -> "تم تفعيل محرك OCR عالي الدقة (LSTM Best) ✓"
                else -> "تم التبديل إلى محرك OCR القياسي السريع"
            },
            errorMessage = null
        )
    }

    fun deleteDownloadedModels() {
        cancelDownload()
        val root = tessBestRootDir(appContext)
        runCatching { root.deleteRecursively() }
        prefs.edit().putBoolean(KEY_USE_HIGH_ACCURACY, false).apply()
        _state.value = HighAccuracyOcrState(
            isDownloaded = false,
            isEnabled = false,
            installedSizeBytes = 0L,
            statusMessage = "تم حذف حزمة OCR عالية الدقة وتوفير المساحة ✓"
        )
    }

    private fun readDiskAndPrefsState(): HighAccuracyOcrState {
        val dir = tessBestDataDir(appContext)
        val downloaded = areBestModelsInstalled(appContext, minValidBytesPerModel)
        val prefEnabled = prefs.getBoolean(KEY_USE_HIGH_ACCURACY, false)
        val actualEnabled = downloaded && prefEnabled
        if (prefEnabled && !downloaded) {
            prefs.edit().putBoolean(KEY_USE_HIGH_ACCURACY, false).apply()
        }
        val sizeBytes = if (downloaded) {
            File(dir, "ara.traineddata").length() + File(dir, "eng.traineddata").length()
        } else {
            0L
        }
        return HighAccuracyOcrState(
            isDownloaded = downloaded,
            isEnabled = actualEnabled,
            installedSizeBytes = sizeBytes
        )
    }

    private fun readAvailableBytes(dir: File): Long {
        return runCatching {
            val target = if (dir.exists()) dir else appContext.filesDir
            val stat = StatFs(target.absolutePath)
            stat.availableBytes
        }.getOrDefault(-1L)
    }

    companion object {
        private const val PREFS_NAME = "mamo_ocr_model_prefs"
        private const val KEY_USE_HIGH_ACCURACY = "use_high_accuracy_ocr"
        private const val BEST_ROOT_FOLDER = "tesseract_best"
        const val DEFAULT_MIN_VALID_MODEL_BYTES: Long = 2_000_000L
        private const val DEFAULT_REQUIRED_FREE_BYTES: Long = 45L * 1024L * 1024L

        val DEFAULT_BEST_MODEL_URLS: Map<String, String> = mapOf(
            "ara.traineddata" to "https://github.com/tesseract-ocr/tessdata_best/raw/main/ara.traineddata",
            "eng.traineddata" to "https://github.com/tesseract-ocr/tessdata_best/raw/main/eng.traineddata"
        )

        @Volatile
        private var sharedInstance: HighAccuracyOcrModelManager? = null

        fun shared(context: Context): HighAccuracyOcrModelManager {
            val existing = sharedInstance
            if (existing != null) return existing
            return synchronized(this) {
                sharedInstance ?: HighAccuracyOcrModelManager(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        internal fun resetSharedForTest() {
            synchronized(this) {
                sharedInstance = null
            }
        }

        fun tessBestRootDir(context: Context): File =
            File(context.applicationContext.filesDir, BEST_ROOT_FOLDER)

        fun tessBestDataDir(context: Context): File =
            File(tessBestRootDir(context), "tessdata")

        fun clearPreference(context: Context) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            sharedInstance?.refreshState()
        }

        fun areBestModelsInstalled(
            context: Context,
            minValidBytes: Long = DEFAULT_MIN_VALID_MODEL_BYTES
        ): Boolean {
            val dir = tessBestDataDir(context)
            val ara = File(dir, "ara.traineddata")
            val eng = File(dir, "eng.traineddata")
            return isValidTrainedDataFile(ara, minValidBytes) &&
                isValidTrainedDataFile(eng, minValidBytes)
        }

        fun isHighAccuracyActive(
            context: Context,
            minValidBytes: Long = DEFAULT_MIN_VALID_MODEL_BYTES
        ): Boolean {
            val appCtx = context.applicationContext
            val enabled = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_USE_HIGH_ACCURACY, false)
            return enabled && areBestModelsInstalled(appCtx, minValidBytes)
        }

        fun isValidTrainedDataFile(file: File, minValidBytes: Long = DEFAULT_MIN_VALID_MODEL_BYTES): Boolean {
            if (!file.exists() || file.length() < minValidBytes) return false
            return runCatching {
                val head = ByteArray(32)
                val read = file.inputStream().use { it.read(head) }
                if (read <= 0) return false
                val asciiHead = String(head, 0, read, Charsets.US_ASCII).trimStart().lowercase(Locale.US)
                !asciiHead.startsWith("<!doc") &&
                    !asciiHead.startsWith("<html") &&
                    !asciiHead.startsWith("<?xml") &&
                    !asciiHead.startsWith("{")
            }.getOrDefault(false)
        }

        fun formatSizeMb(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f MB", mb)
        }

        private fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }
    }
}
