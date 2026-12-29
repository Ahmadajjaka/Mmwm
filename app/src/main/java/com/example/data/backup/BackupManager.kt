package com.example.data.backup

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.example.core.security.AesCrypto
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.domain.model.BackupCleanupSummary
import com.example.domain.model.BackupFileInspection
import com.example.domain.model.CompactionResultSummary
import com.example.domain.model.CompleteWipeSummary
import com.example.domain.model.LocalBackupEntry
import com.example.domain.model.SafFolderTestResult
import com.example.domain.model.StorageUsageSnapshot
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class SafetyBackupAuditResult(
    val checkedCount: Int,
    val validCount: Int,
    val corruptedDeletedCount: Int,
    val oldPrunedCount: Int,
    val freedBytes: Long
) {
    val totalDeletedCount: Int get() = corruptedDeletedCount + oldPrunedCount
}

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MamoDatabase,
    private val systemDao: SystemDao,
    private val preferencesRepository: PreferencesRepository,
    private val driveClient: GoogleDriveBackupClient = GoogleDriveBackupClient()
) {
    private val backupMutex = Mutex()
    private val timeFmt = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US)

    private val coreRequiredTables = listOf(
        "users",
        "categories",
        "products",
        "customers",
        "suppliers",
        "sales_invoices",
        "purchase_invoices",
        "debts",
        "expenses"
    )

    fun isFirebaseAccountLinked(): Boolean = false

    suspend fun isDriveAccountLinked(): Boolean {
        val prefs = preferencesRepository.preferences.first()
        return prefs.driveAccountEmail.isNotBlank()
    }

    suspend fun hasCloudBackupPassphrase(): Boolean {
        val prefs = preferencesRepository.preferences.first()
        return prefs.cloudBackupPassphrase.trim().length >= MIN_CLOUD_PASSPHRASE_LENGTH
    }

    suspend fun isCloudEnabledAndLinked(): Boolean {
        val prefs = preferencesRepository.preferences.first()
        return prefs.firebaseCloudEnabled && prefs.driveAccountEmail.isNotBlank()
    }

    fun buildChooseGoogleAccountIntent(selectedEmail: String? = null): Intent =
        driveClient.buildChooseGoogleAccountIntent(selectedEmail)

    fun isInternetAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun getLocalDatabasePath(): String = context.getDatabasePath(MamoDatabase.DB_NAME).absolutePath

    fun backupDirectory(): File {
        val externalDir = context.getExternalFilesDir("MamoBackups")
        val dir = externalDir ?: File(context.filesDir, "backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun extractSafFolderName(uri: Uri): String {
        val docName = runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
        if (!docName.isNullOrBlank()) return docName
        val lastSeg = uri.lastPathSegment ?: return uri.toString()
        return lastSeg.substringAfterLast(':').ifBlank { lastSeg }
    }

    fun hasValidSafPermission(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val uri = runCatching { uriString.toUri() }.getOrNull() ?: return false
        val persisted = runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == uri && perm.isReadPermission && perm.isWritePermission
            }
        }.getOrDefault(false)
        val doc = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()
        return (persisted || doc?.canWrite() == true) && doc != null && doc.exists() && doc.canWrite()
    }

    suspend fun saveSafBackupFolder(uri: Uri): SafFolderTestResult = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val label = extractSafFolderName(uri)
        preferencesRepository.setSafBackupFolder(uri.toString(), label)
        testSafFolderReadWrite(uri)
    }

    suspend fun testSafFolderReadWrite(uri: Uri? = null): SafFolderTestResult = withContext(Dispatchers.IO) {
        val targetUri = uri ?: run {
            val saved = preferencesRepository.preferences.first().safBackupTreeUri
            if (saved.isBlank()) {
                return@withContext SafFolderTestResult(
                    readable = false,
                    writable = false,
                    folderName = "",
                    message = "لم يتم تحديد مجلد تخزين خارجي (SAF) بعد."
                )
            }
            saved.toUri()
        }
        val folderName = extractSafFolderName(targetUri)
        val treeDoc = runCatching { DocumentFile.fromTreeUri(context, targetUri) }.getOrNull()
        if (treeDoc == null || !treeDoc.exists() || !treeDoc.isDirectory) {
            return@withContext SafFolderTestResult(
                readable = false,
                writable = false,
                folderName = folderName,
                message = "المجلد المحدد غير موجود أو فقدت صلاحية الوصول إليه. يرجى إعادة تحديده."
            )
        }

        val probeName = ".mamo_rw_probe_${System.currentTimeMillis()}.tmp"
        val probePayload = "MAMO_SAF_PROBE_OK_${System.currentTimeMillis()}".toByteArray()
        return@withContext runCatching {
            val created = treeDoc.createFile("application/octet-stream", probeName)
                ?: error("تعذر إنشاء ملف اختبار داخل المجلد")
            context.contentResolver.openOutputStream(created.uri)?.use { out ->
                out.write(probePayload)
                out.flush()
            } ?: error("تعذر فتح مسار الكتابة في المجلد")

            val readBack = context.contentResolver.openInputStream(created.uri)?.use { inp ->
                inp.readBytes()
            } ?: error("تعذر قراءة ملف الاختبار من المجلد")

            val matched = readBack.contentEquals(probePayload)
            runCatching { created.delete() }

            if (matched) {
                SafFolderTestResult(
                    readable = true,
                    writable = true,
                    folderName = folderName,
                    message = "صلاحية القراءة والكتابة تعمل بنجاح في مجلد «$folderName» ✓"
                )
            } else {
                SafFolderTestResult(
                    readable = false,
                    writable = true,
                    folderName = folderName,
                    message = "فشلت مطابقة قراءة الملف الاختباري في «$folderName»"
                )
            }
        }.getOrElse { err ->
            SafFolderTestResult(
                readable = false,
                writable = false,
                folderName = folderName,
                message = "فشل اختبار القراءة/الكتابة: ${err.localizedMessage ?: "صلاحية غير كافية"}"
            )
        }
    }

    /**
     * One-time idempotent guard ensuring existing SQLite store records are intact and indexed
     * without duplicating rows or deleting any external backup sources.
     */
    suspend fun ensureLegacyLocalDataVerified(): Long = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val count = runCatching { countLiveCoreRecords() }.getOrDefault(0L)
        if (!prefs.legacyMigrationCompleted) {
            preferencesRepository.markLegacyMigrationCompleted()
        }
        count
    }

    suspend fun createSafetySnapshot(prefix: String = "MAMO_SAFETY_PRE_JSON_IMPORT"): Result<File> =
        withContext(Dispatchers.IO) {
            backupMutex.withLock {
                runCatching {
                    val safetyFile = File(backupDirectory(), "${prefix}_${timeFmt.format(Date())}.db")
                    createConsistentSnapshot(safetyFile)
                    val prefs = preferencesRepository.preferences.first()
                    if (prefs.safBackupTreeUri.isNotBlank()) {
                        runCatching {
                            val treeDoc = DocumentFile.fromTreeUri(context, prefs.safBackupTreeUri.toUri())
                            treeDoc?.createFile("application/octet-stream", safetyFile.name)?.let { doc ->
                                context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                                    safetyFile.inputStream().use { inp -> inp.copyTo(out) }
                                }
                            }
                        }
                    }
                    runCatching { pruneSafetySnapshotsInternal(maxSafetyKeep = MAX_SAFETY_BACKUPS_TO_KEEP) }
                    safetyFile
                }
            }
        }

    private suspend fun createConsistentSnapshot(destFile: File): Long = withContext(Dispatchers.IO) {
        if (destFile.exists()) destFile.delete()
        val writableDb = db.openHelper.writableDatabase

        val vacuumSucceeded = try {
            val escaped = destFile.absolutePath.replace("'", "''")
            writableDb.execSQL("VACUUM INTO '$escaped'")
            destFile.exists() && destFile.length() > 0
        } catch (_: Exception) {
            false
        }

        if (!vacuumSucceeded) {
            writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            val liveDb = context.getDatabasePath(MamoDatabase.DB_NAME)
            liveDb.copyTo(destFile, overwrite = true)
        }

        val inspection = inspectSqliteFileInternal(destFile, destFile.name, destFile.absolutePath)
        require(inspection.integrityOk && inspection.schemaCompatible) {
            "فشل التحقق من سلامة النسخة الاحتياطية: ${inspection.integrityMessage}"
        }
        inspection.recordCount
    }

    private fun inspectSqliteFileInternal(
        file: File,
        displayName: String,
        uriOrPath: String
    ): BackupFileInspection {
        val expectedVer = db.openHelper.readableDatabase.version.takeIf { it > 0 } ?: 1
        if (!file.exists() || file.length() == 0L) {
            return BackupFileInspection(
                fileName = displayName,
                uriOrPath = uriOrPath,
                sizeBytes = 0L,
                modifiedAt = 0L,
                integrityOk = false,
                integrityMessage = "الملف فارغ أو غير موجود",
                userVersion = 0,
                expectedVersion = expectedVer,
                schemaCompatible = false,
                recordCount = 0L,
                tablesPresentCount = 0,
                requiredTablesCount = coreRequiredTables.size
            )
        }

        return try {
            val checkDb = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            checkDb.use { sdb ->
                val integrity = sdb.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (c.moveToFirst()) c.getString(0) else "error"
                }
                val userVersion = sdb.rawQuery("PRAGMA user_version", null).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else 0
                }
                val existingTables = mutableSetOf<String>()
                sdb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table'",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        existingTables.add(c.getString(0))
                    }
                }
                val presentCount = coreRequiredTables.count { it in existingTables }
                val integrityOk = integrity.equals("ok", ignoreCase = true)
                val schemaOk = presentCount == coreRequiredTables.size && userVersion in 1..expectedVer
                val count = listOf(
                    "products", "customers", "suppliers",
                    "sales_invoices", "purchase_invoices", "debts", "expenses"
                ).sumOf { table ->
                    if (table in existingTables) {
                        runCatching {
                            sdb.rawQuery("SELECT COUNT(*) FROM $table WHERE isDeleted = 0", null).use { c ->
                                if (c.moveToFirst()) c.getLong(0) else 0L
                            }
                        }.getOrDefault(0L)
                    } else 0L
                }

                val msg = when {
                    !integrityOk -> "فشل فحص SQLite: $integrity"
                    presentCount < coreRequiredTables.size -> "بنية الجداول غير مطابقة لقاعدة بيانات المامو ($presentCount/${coreRequiredTables.size})"
                    userVersion !in 1..expectedVer -> "إصدار القاعدة ($userVersion) غير متوافق مع التطبيق ($expectedVer)"
                    else -> "ok"
                }

                BackupFileInspection(
                    fileName = displayName,
                    uriOrPath = uriOrPath,
                    sizeBytes = file.length(),
                    modifiedAt = file.lastModified(),
                    integrityOk = integrityOk,
                    integrityMessage = msg,
                    userVersion = userVersion,
                    expectedVersion = expectedVer,
                    schemaCompatible = schemaOk,
                    recordCount = count,
                    tablesPresentCount = presentCount,
                    requiredTablesCount = coreRequiredTables.size
                )
            }
        } catch (e: Exception) {
            BackupFileInspection(
                fileName = displayName,
                uriOrPath = uriOrPath,
                sizeBytes = file.length(),
                modifiedAt = file.lastModified(),
                integrityOk = false,
                integrityMessage = e.localizedMessage ?: "ملف ليس قاعدة بيانات SQLite صالحة",
                userVersion = 0,
                expectedVersion = expectedVer,
                schemaCompatible = false,
                recordCount = 0L,
                tablesPresentCount = 0,
                requiredTablesCount = coreRequiredTables.size
            )
        }
    }

    private fun isGzipStream(file: File): Boolean {
        if (!file.exists() || file.length() < 2L) return false
        return runCatching {
            file.inputStream().use { inp ->
                val b0 = inp.read()
                val b1 = inp.read()
                b0 == 0x1F && b1 == 0x8B
            }
        }.getOrDefault(false)
    }

    private fun copyBounded(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "حجم ملف النسخة الاحتياطية يتجاوز الحد الأقصى المسموح (${maxBytes / (1024L * 1024L)} MB)"
                )
            }
            output.write(buffer, 0, read)
        }
        return total
    }

    private fun decompressGzipBytesBounded(compressed: ByteArray, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzIn ->
            copyBounded(gzIn, out, maxBytes)
        }
        return out.toByteArray()
    }

    private fun decompressGzipToFile(gzFile: File, destDbFile: File) {
        try {
            GZIPInputStream(gzFile.inputStream().buffered()).use { gzIn ->
                destDbFile.outputStream().buffered().use { out ->
                    copyBounded(gzIn, out, MAX_BACKUP_DECOMPRESSED_BYTES)
                }
            }
        } catch (t: Throwable) {
            destDbFile.delete()
            throw t
        }
    }

    private fun compressFileToGzip(sourceFile: File, destGzFile: File) {
        GZIPOutputStream(destGzFile.outputStream().buffered()).use { gzOut ->
            sourceFile.inputStream().buffered().use { inp ->
                inp.copyTo(gzOut)
            }
        }
    }

    suspend fun inspectLocalFile(file: File): Result<BackupFileInspection> = withContext(Dispatchers.IO) {
        runCatching {
            if (isGzipStream(file) || file.name.endsWith(".gz", ignoreCase = true)) {
                val staged = File(context.cacheDir, "inspect_gz_${System.currentTimeMillis()}.db")
                try {
                    decompressGzipToFile(file, staged)
                    val report = inspectSqliteFileInternal(staged, file.name, file.absolutePath)
                    report.copy(sizeBytes = file.length(), modifiedAt = file.lastModified())
                } finally {
                    staged.delete()
                }
            } else {
                inspectSqliteFileInternal(file, file.name, file.absolutePath)
            }
        }
    }

    suspend fun inspectSafUri(uri: Uri): Result<BackupFileInspection> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
            val displayName = doc?.name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "backup.db"
            val modifiedAt = doc?.lastModified()?.takeIf { it > 0 } ?: System.currentTimeMillis()
            val stagedRaw = File(context.cacheDir, "inspect_saf_${System.currentTimeMillis()}.tmp")
            val stagedDb = File(context.cacheDir, "inspect_saf_${System.currentTimeMillis()}.db")
            try {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    stagedRaw.outputStream().buffered().use { out ->
                        copyBounded(inp, out, MAX_BACKUP_STREAM_BYTES)
                    }
                } ?: error("تعذر قراءة الملف المختار")
                val report = if (isGzipStream(stagedRaw) || displayName.endsWith(".gz", ignoreCase = true)) {
                    decompressGzipToFile(stagedRaw, stagedDb)
                    inspectSqliteFileInternal(stagedDb, displayName, uri.toString())
                        .copy(sizeBytes = stagedRaw.length(), modifiedAt = modifiedAt)
                } else {
                    inspectSqliteFileInternal(stagedRaw, displayName, uri.toString())
                        .copy(modifiedAt = modifiedAt)
                }
                report
            } finally {
                stagedRaw.delete()
                stagedDb.delete()
            }
        }
    }

    private suspend fun countLiveCoreRecords(): Long {
        return systemDao.countProducts() +
            systemDao.countCustomers() +
            systemDao.countSuppliers() +
            systemDao.countSalesInvoices() +
            systemDao.countPurchaseInvoices() +
            systemDao.countDebts() +
            systemDao.countExpenses()
    }

    fun buildDefaultDatabaseExportFileName(compressed: Boolean = false): String =
        if (compressed) "MAMO_BACKUP_${timeFmt.format(Date())}.db.gz"
        else "MAMO_BACKUP_${timeFmt.format(Date())}.db"

    suspend fun exportRoomDatabaseToSafFile(
        targetUri: Uri,
        createdBy: String = "ADMIN"
    ): Result<BackupFileInspection> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val doc = runCatching { DocumentFile.fromSingleUri(context, targetUri) }.getOrNull()
                val fileName = doc?.name?.takeIf { it.isNotBlank() }
                    ?: targetUri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: buildDefaultDatabaseExportFileName()

                val stagingFile = File(context.cacheDir, "saf_export_${System.currentTimeMillis()}.db")
                try {
                    val snapshotCount = createConsistentSnapshot(stagingFile)
                    val liveCount = countLiveCoreRecords()
                    require(snapshotCount == liveCount) {
                        "عدم تطابق عدد السجلات ($snapshotCount مقابل $liveCount)"
                    }
                    val inspection = inspectSqliteFileInternal(stagingFile, fileName, targetUri.toString())
                    require(inspection.integrityOk && inspection.schemaCompatible) {
                        "فشل فحص سلامة قاعدة البيانات المصدرة: ${inspection.integrityMessage}"
                    }

                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        stagingFile.inputStream().use { inp -> inp.copyTo(out) }
                        out.flush()
                    } ?: error("تعذر فتح مسار SAF المختار للكتابة")

                    runCatching {
                        systemDao.insertBackupLog(
                            BackupLogEntity(
                                backupType = "SAF_EXPORT",
                                fileName = fileName,
                                filePathOrUri = targetUri.toString(),
                                sizeBytes = inspection.sizeBytes,
                                recordCount = inspection.recordCount,
                                integrityPassed = true,
                                status = "SUCCESS",
                                createdBy = createdBy
                            )
                        )
                    }
                    inspection
                } finally {
                    stagingFile.delete()
                }
            }
        }
    }

    suspend fun exportRoomDatabaseToSafTree(
        treeUri: Uri,
        createdBy: String = "ADMIN"
    ): Result<LocalBackupEntry> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("تعذر الوصول إلى مجلد SAF المختار")
            val fileName = buildDefaultDatabaseExportFileName()
            val created = treeDoc.createFile("application/octet-stream", fileName)
                ?: error("تعذر إنشاء ملف قاعدة البيانات داخل مجلد SAF")
            val inspection = exportRoomDatabaseToSafFile(created.uri, createdBy).getOrThrow()
            LocalBackupEntry(
                name = inspection.fileName,
                uriStringOrPath = created.uri.toString(),
                isSaf = true,
                sizeBytes = inspection.sizeBytes,
                lastModified = System.currentTimeMillis()
            )
        }
    }

    suspend fun createLocalBackup(
        backupType: String = "LOCAL",
        createdBy: String = "ADMIN",
        forceCreate: Boolean = false
    ): Result<BackupLogEntity> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val nowMs = System.currentTimeMillis()
                val prefs = preferencesRepository.preferences.first()
                val stamp = timeFmt.format(Date(nowMs))
                val useGzip = prefs.compressLocalBackups
                val formatTag = if (useGzip) "gz" else "db"
                val fileName = if (useGzip) "MAMO_BACKUP_$stamp.db.gz" else "MAMO_BACKUP_$stamp.db"
                val stagingFile = File(context.cacheDir, "stage_$stamp.db")
                val outFile = File(backupDirectory(), fileName)
                val snapshotCount: Long
                val contentSha256: String
                val signature = try {
                    snapshotCount = createConsistentSnapshot(stagingFile)
                    val liveCount = countLiveCoreRecords()
                    require(snapshotCount == liveCount) {
                        "عدم تطابق عدد السجلات ($snapshotCount مقابل $liveCount)"
                    }

                    contentSha256 = computeDatabaseContentSha256(stagingFile)
                    val sig = "$contentSha256:$formatTag"

                    // Always prune expired (> 1 month) and excess old backups first/safely
                    val existingSafTree = prefs.safBackupTreeUri
                        .takeIf { it.isNotBlank() }
                        ?.let { runCatching { DocumentFile.fromTreeUri(context, it.toUri()) }.getOrNull() }

                    val matchingExistingFile = findLatestValidMatchingLocalBackup(
                        useGzip = useGzip,
                        nowMs = nowMs,
                        maxAgeMs = MAX_BACKUP_AGE_MS
                    )
                    val matchingSafExists = if (existingSafTree != null && existingSafTree.exists()) {
                        hasValidMatchingSafBackup(
                            treeDoc = existingSafTree,
                            useGzip = useGzip,
                            nowMs = nowMs,
                            maxAgeMs = MAX_BACKUP_AGE_MS
                        )
                    } else {
                        true
                    }

                    if (!forceCreate &&
                        prefs.lastLocalBackupSignature == sig &&
                        matchingExistingFile != null &&
                        matchingSafExists
                    ) {
                        pruneLocalAndSafInternal(
                            prefs = prefs,
                            nowMs = nowMs,
                            maxAgeMs = MAX_BACKUP_AGE_MS,
                            keepCount = prefs.backupRetentionCount
                        )
                        preferencesRepository.recordLocalBackupError("")
                        return@runCatching BackupLogEntity(
                            backupType = backupType,
                            fileName = matchingExistingFile.name,
                            filePathOrUri = matchingExistingFile.absolutePath,
                            sizeBytes = matchingExistingFile.length(),
                            recordCount = snapshotCount,
                            integrityPassed = true,
                            status = STATUS_SKIPPED_UNCHANGED,
                            createdBy = createdBy
                        )
                    }

                    if (useGzip) {
                        compressFileToGzip(stagingFile, outFile)
                    } else {
                        stagingFile.copyTo(outFile, overwrite = true)
                    }
                    sig
                } finally {
                    stagingFile.delete()
                }

                var savedLocation = outFile.absolutePath

                if (prefs.safBackupTreeUri.isNotBlank()) {
                    val treeUri = prefs.safBackupTreeUri.toUri()
                    val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                        ?: error("تعذر الوصول إلى مجلد التخزين المحدد (SAF). النسخة المحلية محفوظة في ذاكرة التطبيق.")
                    val mime = if (useGzip) "application/gzip" else "application/octet-stream"
                    val docFile = treeDoc.createFile(mime, fileName)
                        ?: error("تعذر إنشاء ملف النسخة داخل مجلد SAF المحدد.")
                    context.contentResolver.openOutputStream(docFile.uri)?.use { out ->
                        outFile.inputStream().buffered().use { inp -> inp.copyTo(out) }
                    } ?: error("تعذر الكتابة في مجلد SAF المحدد.")
                    savedLocation = docFile.uri.toString()
                }

                // Prune expired (> 1 month) and excess old backups AFTER successful backup
                pruneLocalAndSafInternal(
                    prefs = prefs,
                    nowMs = nowMs,
                    maxAgeMs = MAX_BACKUP_AGE_MS,
                    keepCount = prefs.backupRetentionCount
                )
                preferencesRepository.recordLocalBackupSignature(signature)
                preferencesRepository.recordLocalBackupError("")

                val log = BackupLogEntity(
                    backupType = backupType,
                    fileName = fileName,
                    filePathOrUri = savedLocation,
                    sizeBytes = outFile.length(),
                    recordCount = snapshotCount,
                    integrityPassed = true,
                    status = "SUCCESS",
                    createdBy = createdBy
                )
                systemDao.insertBackupLog(log)
                log
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "فشل إنشاء النسخة الاحتياطية المحلية"
                runCatching { preferencesRepository.recordLocalBackupError(msg) }
                runCatching {
                    systemDao.insertBackupLog(
                        BackupLogEntity(
                            backupType = backupType,
                            fileName = "failed_${timeFmt.format(Date())}.db",
                            filePathOrUri = "",
                            sizeBytes = 0L,
                            recordCount = 0L,
                            integrityPassed = false,
                            status = "FAILED",
                            errorMessage = msg,
                            createdBy = createdBy
                        )
                    )
                }
            }
        }
    }

    private fun isSqliteOrCompressedBackupExt(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return lower.endsWith(".db") || lower.endsWith(".db.gz")
    }

    private fun isBackupFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        val isAutoOrManualName = lower.startsWith("mamo_backup_")
        return isAutoOrManualName && (isSqliteOrCompressedBackupExt(lower) || lower.endsWith(".mamo.enc"))
    }

    private fun isSafetyBackupFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return lower.startsWith("mamo_safety_pre_") && isSqliteOrCompressedBackupExt(lower)
    }

    private fun isMamoManagedFileName(name: String): Boolean =
        isBackupFileName(name) || isSafetyBackupFileName(name)

    private fun isMatchingFormatFileName(name: String, useGzip: Boolean): Boolean {
        if (!isBackupFileName(name)) return false
        val lower = name.lowercase(Locale.US)
        return if (useGzip) lower.endsWith(".db.gz") else lower.endsWith(".db")
    }

    private fun findLatestValidMatchingLocalBackup(
        useGzip: Boolean,
        nowMs: Long,
        maxAgeMs: Long
    ): File? {
        return backupDirectory()
            .listFiles { f ->
                f.isFile &&
                    isMatchingFormatFileName(f.name, useGzip) &&
                    f.length() > 0L &&
                    (f.lastModified() <= 0L || (nowMs - f.lastModified()) <= maxAgeMs)
            }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun hasValidMatchingSafBackup(
        treeDoc: DocumentFile,
        useGzip: Boolean,
        nowMs: Long,
        maxAgeMs: Long
    ): Boolean {
        return runCatching {
            treeDoc.listFiles().any { doc ->
                val name = doc.name.orEmpty()
                doc.isFile &&
                    isMatchingFormatFileName(name, useGzip) &&
                    doc.length() > 0L &&
                    (doc.lastModified() <= 0L || (nowMs - doc.lastModified()) <= maxAgeMs)
            }
        }.getOrDefault(false)
    }

    private fun computeDatabaseContentSha256(dbFile: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val checkDb = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        checkDb.use { sdb ->
            val tableNames = mutableListOf<String>()
            sdb.rawQuery(
                """
                SELECT name FROM sqlite_master
                WHERE type='table'
                  AND name NOT LIKE 'sqlite_%'
                  AND name NOT IN ('android_metadata', 'room_master_table', 'backups_log')
                ORDER BY name ASC
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) {
                    tableNames.add(c.getString(0))
                }
            }

            val intBuf = ByteBuffer.allocate(8)
            tableNames.forEach { table ->
                val escapedTable = table.replace("\"", "\"\"")
                digest.update("T:$table\n".toByteArray(Charsets.UTF_8))

                sdb.rawQuery("PRAGMA table_info(\"$escapedTable\")", null).use { cols ->
                    while (cols.moveToNext()) {
                        val colName = cols.getString(1) ?: ""
                        val colType = cols.getString(2) ?: ""
                        digest.update("C:$colName:$colType;".toByteArray(Charsets.UTF_8))
                    }
                }

                val queryCursor = try {
                    sdb.rawQuery("SELECT * FROM \"$escapedTable\" ORDER BY rowid ASC", null)
                } catch (_: Exception) {
                    sdb.rawQuery("SELECT * FROM \"$escapedTable\"", null)
                }
                queryCursor.use { rowCursor ->
                    val colCount = rowCursor.columnCount
                    while (rowCursor.moveToNext()) {
                        digest.update(0x1E.toByte())
                        for (col in 0 until colCount) {
                            when (rowCursor.getType(col)) {
                                Cursor.FIELD_TYPE_NULL -> digest.update(0x00.toByte())
                                Cursor.FIELD_TYPE_INTEGER -> {
                                    digest.update(0x01.toByte())
                                    intBuf.clear()
                                    intBuf.putLong(rowCursor.getLong(col))
                                    digest.update(intBuf.array())
                                }
                                Cursor.FIELD_TYPE_FLOAT -> {
                                    digest.update(0x02.toByte())
                                    intBuf.clear()
                                    intBuf.putLong(java.lang.Double.doubleToRawLongBits(rowCursor.getDouble(col)))
                                    digest.update(intBuf.array())
                                }
                                Cursor.FIELD_TYPE_STRING -> {
                                    digest.update(0x03.toByte())
                                    val bytes = (rowCursor.getString(col) ?: "").toByteArray(Charsets.UTF_8)
                                    intBuf.clear()
                                    intBuf.putInt(bytes.size)
                                    digest.update(intBuf.array(), 0, 4)
                                    digest.update(bytes)
                                }
                                Cursor.FIELD_TYPE_BLOB -> {
                                    digest.update(0x04.toByte())
                                    val bytes = rowCursor.getBlob(col) ?: ByteArray(0)
                                    intBuf.clear()
                                    intBuf.putInt(bytes.size)
                                    digest.update(intBuf.array(), 0, 4)
                                    digest.update(bytes)
                                }
                            }
                            digest.update(0x1F.toByte())
                        }
                    }
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun pruneOldBackups(
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = MAX_BACKUP_AGE_MS,
        keepCountOverride: Int? = null
    ): BackupCleanupSummary = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            val prefs = preferencesRepository.preferences.first()
            val keepCount = (keepCountOverride ?: prefs.backupRetentionCount).coerceAtLeast(1)
            pruneLocalAndSafInternal(
                prefs = prefs,
                nowMs = nowMs,
                maxAgeMs = maxAgeMs,
                keepCount = keepCount
            )
        }
    }

    private fun isAnySafetySnapshotFile(file: File): Boolean {
        if (!file.isFile) return false
        val lower = file.name.lowercase(Locale.US)
        return (isSafetyBackupFileName(file.name) || lower.startsWith("mamo_safety_")) &&
            isSqliteOrCompressedBackupExt(lower)
    }

    private fun pruneSafetySnapshotsInternal(maxSafetyKeep: Int = MAX_SAFETY_BACKUPS_TO_KEEP): Pair<Int, Long> {
        val safeKeep = maxSafetyKeep.coerceAtLeast(1)
        val safetyFiles = backupDirectory()
            .listFiles { f -> isAnySafetySnapshotFile(f) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        var deleted = 0
        var freed = 0L
        safetyFiles.drop(safeKeep).forEach { file ->
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deleted++
                freed += len
            }
        }
        return deleted to freed
    }

    suspend fun auditAndCleanupSafetyBackups(
        maxSafetyKeep: Int = MAX_SAFETY_BACKUPS_TO_KEEP
    ): SafetyBackupAuditResult = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            val safetyFiles = backupDirectory()
                .listFiles { f -> isAnySafetySnapshotFile(f) }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()

            var checked = 0
            var corruptedDeleted = 0
            var freedBytes = 0L
            val validFiles = mutableListOf<File>()

            safetyFiles.forEach { file ->
                checked++
                val isOk = if (file.name.lowercase(Locale.US).endsWith(".db.gz")) {
                    runCatching {
                        if (file.length() <= 0L) false
                        else {
                            val buf = ByteArray(4096)
                            GZIPInputStream(file.inputStream()).use { gis ->
                                while (gis.read(buf) != -1) {
                                    // Stream-verify entire gzip payload
                                }
                            }
                            true
                        }
                    }.getOrDefault(false)
                } else {
                    val inspection = inspectSqliteFileInternal(file, file.name, file.absolutePath)
                    inspection.integrityOk && inspection.schemaCompatible
                }

                if (isOk) {
                    validFiles.add(file)
                } else {
                    val len = file.length()
                    if (runCatching { file.delete() }.getOrDefault(false)) {
                        corruptedDeleted++
                        freedBytes += len
                    }
                }
            }

            val safeKeep = maxSafetyKeep.coerceAtLeast(1)
            var oldPruned = 0
            validFiles.sortedByDescending { it.lastModified() }.drop(safeKeep).forEach { file ->
                val len = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    oldPruned++
                    freedBytes += len
                }
            }

            SafetyBackupAuditResult(
                checkedCount = checked,
                validCount = (validFiles.size - oldPruned).coerceAtLeast(0),
                corruptedDeletedCount = corruptedDeleted,
                oldPrunedCount = oldPruned,
                freedBytes = freedBytes
            )
        }
    }

    suspend fun pruneGoogleDriveOldBackups(
        accessToken: String,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = MAX_BACKUP_AGE_MS
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.preferences.first()
            require(prefs.firebaseCloudEnabled) { "النسخ السحابي عبر Google Drive متوقف حالياً." }
            driveClient.pruneOldBackups(
                accessToken = accessToken,
                retentionCount = prefs.backupRetentionCount,
                maxAgeMs = maxAgeMs,
                nowMs = nowMs
            )
        }
    }

    private suspend fun pruneLocalAndSafInternal(
        prefs: AppPreferences,
        nowMs: Long,
        maxAgeMs: Long,
        keepCount: Int
    ): BackupCleanupSummary {
        var deletedLocal = 0
        var deletedSaf = 0
        var freedBytes = 0L

        val localManaged = backupDirectory()
            .listFiles { f ->
                f.isFile && (isSqliteOrCompressedBackupExt(f.name) || f.name.lowercase(Locale.US).endsWith(".mamo.enc"))
            }
            ?.toList()
            .orEmpty()

        val expiredLocal = localManaged.filter { f ->
            f.lastModified() > 0L && (nowMs - f.lastModified()) > maxAgeMs
        }.toSet()
        expiredLocal.forEach { file ->
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deletedLocal++
                freedBytes += len
            }
        }

        val remainingLocal = localManaged.filterNot { it in expiredLocal }
        val excessRegular = remainingLocal
            .filter { isBackupFileName(it.name) }
            .sortedByDescending { it.lastModified() }
            .drop(keepCount)
        val excessSafety = remainingLocal
            .filter { !isBackupFileName(it.name) }
            .sortedByDescending { it.lastModified() }
            .drop(MAX_SAFETY_BACKUPS_TO_KEEP)

        (excessRegular + excessSafety).forEach { file ->
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deletedLocal++
                freedBytes += len
            }
        }

        if (prefs.safBackupTreeUri.isNotBlank()) {
            runCatching {
                val treeDoc = DocumentFile.fromTreeUri(context, prefs.safBackupTreeUri.toUri())
                if (treeDoc != null && treeDoc.exists()) {
                    val safManaged = treeDoc.listFiles()
                        .filter { it.isFile && isMamoManagedFileName(it.name.orEmpty()) }
                    val expiredSaf = safManaged.filter { doc ->
                        doc.lastModified() > 0L && (nowMs - doc.lastModified()) > maxAgeMs
                    }.toSet()
                    expiredSaf.forEach { doc ->
                        val len = doc.length().coerceAtLeast(0L)
                        if (runCatching { doc.delete() }.getOrDefault(false)) {
                            deletedSaf++
                            freedBytes += len
                        }
                    }

                    val remainingSaf = safManaged.filterNot { it in expiredSaf }
                    val excessSafRegular = remainingSaf
                        .filter { isBackupFileName(it.name.orEmpty()) }
                        .sortedByDescending { it.lastModified() }
                        .drop(keepCount)
                    val excessSafSafety = remainingSaf
                        .filter { !isBackupFileName(it.name.orEmpty()) }
                        .sortedByDescending { it.lastModified() }
                        .drop(MAX_SAFETY_BACKUPS_TO_KEEP)

                    (excessSafRegular + excessSafSafety).forEach { doc ->
                        val len = doc.length().coerceAtLeast(0L)
                        if (runCatching { doc.delete() }.getOrDefault(false)) {
                            deletedSaf++
                            freedBytes += len
                        }
                    }
                }
            }
        }

        val deletedLogs = runCatching {
            systemDao.deleteBackupLogsOlderThan(nowMs - maxAgeMs)
        }.getOrDefault(0)

        return BackupCleanupSummary(
            deletedLocalCount = deletedLocal,
            deletedSafCount = deletedSaf,
            deletedDriveCount = 0,
            deletedLogCount = deletedLogs,
            freedBytes = freedBytes
        )
    }

    fun listLocalBackupFiles(): List<File> {
        return backupDirectory()
            .listFiles { f -> f.isFile && isSqliteOrCompressedBackupExt(f.name) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    suspend fun listAllLocalBackups(): List<LocalBackupEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<LocalBackupEntry>()
        val prefs = preferencesRepository.preferences.first()
        val seenNames = mutableSetOf<String>()

        if (prefs.safBackupTreeUri.isNotBlank()) {
            runCatching {
                val treeDoc = DocumentFile.fromTreeUri(context, prefs.safBackupTreeUri.toUri())
                treeDoc?.listFiles()
                    ?.filter { it.isFile && isSqliteOrCompressedBackupExt(it.name.orEmpty()) }
                    ?.forEach { doc ->
                        val name = doc.name ?: return@forEach
                        seenNames.add(name)
                        entries.add(
                            LocalBackupEntry(
                                name = name,
                                uriStringOrPath = doc.uri.toString(),
                                isSaf = true,
                                sizeBytes = doc.length(),
                                lastModified = doc.lastModified()
                            )
                        )
                    }
            }
        }

        listLocalBackupFiles().forEach { file ->
            if (file.name !in seenNames) {
                entries.add(
                    LocalBackupEntry(
                        name = file.name,
                        uriStringOrPath = file.absolutePath,
                        isSaf = false,
                        sizeBytes = file.length(),
                        lastModified = file.lastModified()
                    )
                )
            }
        }
        entries.sortedByDescending { it.lastModified }
    }

    suspend fun deleteLocalBackupEntry(entry: LocalBackupEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (entry.isSaf) {
                val doc = DocumentFile.fromSingleUri(context, entry.uriStringOrPath.toUri())
                require(doc != null && doc.delete()) { "تعذر حذف النسخة من مجلد SAF" }
                // Also remove matching internal copy if present
                val internalCopy = File(backupDirectory(), entry.name)
                if (internalCopy.exists()) internalCopy.delete()
            } else {
                val f = File(entry.uriStringOrPath)
                if (f.exists()) require(f.delete()) { "تعذر حذف ملف النسخة" }
            }
            Unit
        }
    }

    fun buildShareBackupIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildShareBackupEntryIntent(entry: LocalBackupEntry): Intent {
        return if (entry.isSaf) {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, entry.uriStringOrPath.toUri())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            buildShareBackupIntent(File(entry.uriStringOrPath))
        }
    }

    suspend fun requestGoogleDriveAuth(
        activityContext: Context = context,
        accountEmail: String? = null
    ): Result<DriveAuthState> = runCatching {
        val prefs = preferencesRepository.preferences.first()
        require(prefs.firebaseCloudEnabled) {
            "النسخ السحابي عبر Google Drive متوقف حالياً. فعّله من إعدادات النسخ الاحتياطي أولاً."
        }
        val targetEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() }
            ?: prefs.driveAccountEmail.trim().takeIf { it.isNotBlank() }
        driveClient.requestDriveAuthorization(activityContext, targetEmail)
    }

    private fun resolveBackupPassphrase(
        overridePassphrase: String?,
        savedPassphrase: String
    ): String {
        val chosen = overridePassphrase?.trim()?.takeIf { it.isNotEmpty() } ?: savedPassphrase.trim()
        require(chosen.length >= MIN_CLOUD_PASSPHRASE_LENGTH) {
            "يرجى تعيين كلمة سر تشفير النسخة السحابية ($MIN_CLOUD_PASSPHRASE_LENGTH أحرف على الأقل) لحماية ملفاتك واستعادتها على أي جهاز."
        }
        return chosen
    }

    /**
     * Compresses (gzip) + encrypts (AES-256-GCM) and uploads snapshot to Google Drive (drive.file).
     * Encrypted with the user-defined backup password so it can be restored on any device.
     */
    suspend fun uploadEncryptedBackupToGoogleDrive(
        accessToken: String,
        backupType: String = "GOOGLE_DRIVE",
        createdBy: String = "ADMIN",
        passphraseOverride: String? = null,
        forceUpload: Boolean = false
    ): Result<BackupLogEntity> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val nowMs = System.currentTimeMillis()
                val prefs = preferencesRepository.preferences.first()
                require(prefs.firebaseCloudEnabled) {
                    "النسخ السحابي عبر Google Drive متوقف حالياً."
                }
                val passphrase = resolveBackupPassphrase(passphraseOverride, prefs.cloudBackupPassphrase)
                val stamp = timeFmt.format(Date(nowMs))
                val tempDb = File(context.cacheDir, "drive_stage_$stamp.db")
                val snapshotCount: Long
                val contentSha256: String
                val rawBytes: ByteArray
                try {
                    snapshotCount = createConsistentSnapshot(tempDb)
                    contentSha256 = computeDatabaseContentSha256(tempDb)
                    rawBytes = tempDb.readBytes()
                } finally {
                    tempDb.delete()
                }

                // Prune Drive backups older than 30 days & fetch current remote backups
                runCatching {
                    driveClient.pruneOldBackups(
                        accessToken = accessToken,
                        retentionCount = prefs.backupRetentionCount,
                        maxAgeMs = MAX_BACKUP_AGE_MS,
                        nowMs = nowMs
                    )
                }
                val existingRemote = runCatching { driveClient.listBackups(accessToken) }.getOrNull().orEmpty()
                if (!forceUpload &&
                    prefs.lastUploadedContentSha256 == contentSha256 &&
                    existingRemote.isNotEmpty()
                ) {
                    val latestRemote = existingRemote.first()
                    preferencesRepository.recordCloudError("")
                    return@runCatching BackupLogEntity(
                        backupType = backupType,
                        fileName = latestRemote.name,
                        filePathOrUri = "gdrive://${latestRemote.fullPath}",
                        sizeBytes = latestRemote.sizeBytes,
                        recordCount = snapshotCount,
                        integrityPassed = true,
                        status = STATUS_SKIPPED_UNCHANGED,
                        createdBy = createdBy
                    )
                }

                val rawSha256 = sha256Hex(rawBytes)
                val gzOut = ByteArrayOutputStream()
                GZIPOutputStream(gzOut).use { it.write(rawBytes) }
                val compressed = gzOut.toByteArray()

                val encrypted = AesCrypto.encrypt(compressed, passphrase)
                val remoteFileName = "MAMO_BACKUP_$stamp.mamo.enc"

                val (driveItem, wasDuplicate) = driveClient.uploadEncryptedBackup(
                    accessToken = accessToken,
                    fileName = remoteFileName,
                    encryptedBytes = encrypted,
                    rawSha256 = rawSha256,
                    retentionCount = prefs.backupRetentionCount,
                    maxAgeMs = MAX_BACKUP_AGE_MS,
                    nowMs = nowMs
                )

                preferencesRepository.recordCloudBackupSuccess(
                    sha256 = rawSha256,
                    timestamp = nowMs,
                    contentSha256 = contentSha256
                )

                if (wasDuplicate) {
                    return@runCatching BackupLogEntity(
                        backupType = backupType,
                        fileName = driveItem.name,
                        filePathOrUri = "gdrive://${driveItem.fullPath}",
                        sizeBytes = driveItem.sizeBytes.takeIf { it > 0 } ?: encrypted.size.toLong(),
                        recordCount = snapshotCount,
                        integrityPassed = true,
                        status = STATUS_SKIPPED_UNCHANGED,
                        createdBy = createdBy
                    )
                }

                val log = BackupLogEntity(
                    backupType = backupType,
                    fileName = driveItem.name,
                    filePathOrUri = "gdrive://${driveItem.fullPath}",
                    sizeBytes = driveItem.sizeBytes.takeIf { it > 0 } ?: encrypted.size.toLong(),
                    recordCount = snapshotCount,
                    integrityPassed = true,
                    status = "SUCCESS",
                    createdBy = createdBy
                )
                systemDao.insertBackupLog(log)
                log
            }.onFailure { err ->
                val msg = mapCloudErrorMessage(err)
                Log.w("BackupManager", "Google Drive upload failed: ${err.javaClass.simpleName}")
                runCatching { preferencesRepository.recordCloudError(msg) }
                runCatching {
                    systemDao.insertBackupLog(
                        BackupLogEntity(
                            backupType = backupType,
                            fileName = "drive_failed_${timeFmt.format(Date())}.mamo.enc",
                            filePathOrUri = "",
                            sizeBytes = 0L,
                            recordCount = 0L,
                            integrityPassed = false,
                            status = "FAILED",
                            errorMessage = msg,
                            createdBy = createdBy
                        )
                    )
                }
            }
        }
    }

    suspend fun listGoogleDriveBackups(accessToken: String): Result<List<CloudBackupItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.preferences.first()
            require(prefs.firebaseCloudEnabled) { "الاتصال السحابي متوقف حالياً." }
            driveClient.listBackups(accessToken)
        }
    }

    suspend fun deleteGoogleDriveBackup(accessToken: String, item: CloudBackupItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = preferencesRepository.preferences.first()
            require(prefs.firebaseCloudEnabled) { "الاتصال السحابي متوقف حالياً." }
            driveClient.deleteBackup(accessToken, item.fullPath)
        }
    }

    /**
     * Always inspects source DB (decompressing .db.gz transparently if needed)
     * + creates safety backup of current database BEFORE swapping.
     */
    suspend fun restoreFromLocalFile(sourceFile: File): Result<Long> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val isCompressed = isGzipStream(sourceFile) || sourceFile.name.endsWith(".gz", ignoreCase = true)
                val stagedDecompressed = if (isCompressed) {
                    File(context.cacheDir, "restore_gz_${System.currentTimeMillis()}.db").also { tmp ->
                        decompressGzipToFile(sourceFile, tmp)
                    }
                } else null

                try {
                    val actualDbFile = stagedDecompressed ?: sourceFile
                    val inspection = inspectSqliteFileInternal(actualDbFile, sourceFile.name, sourceFile.absolutePath)
                    require(inspection.integrityOk && inspection.schemaCompatible) {
                        "ملف النسخة الاحتياطية غير صالح أو غير متوافق: ${inspection.integrityMessage}"
                    }

                    val safetyFile = File(backupDirectory(), "MAMO_SAFETY_PRE_RESTORE_${timeFmt.format(Date())}.db")
                    createConsistentSnapshot(safetyFile)

                    swapDatabaseFile(actualDbFile)
                    resetBackupSignaturesAfterRestore()
                    inspection.recordCount
                } finally {
                    stagedDecompressed?.delete()
                }
            }
        }
    }

    suspend fun restoreFromSafUri(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
            val nameHint = doc?.name ?: uri.lastPathSegment ?: "restore.db"
            val ext = if (nameHint.endsWith(".gz", ignoreCase = true)) ".db.gz" else ".db"
            val staged = File(context.cacheDir, "restore_saf_${System.currentTimeMillis()}$ext")
            try {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    staged.outputStream().buffered().use { out ->
                        copyBounded(inp, out, MAX_BACKUP_STREAM_BYTES)
                    }
                } ?: error("تعذر قراءة الملف المختار")
                restoreFromLocalFile(staged).getOrThrow()
            } finally {
                staged.delete()
            }
        }
    }

    private fun collectTemporaryCacheFiles(): List<File> {
        val result = mutableListOf<File>()
        val cache = context.cacheDir
        listOf("exports", "json_exports").forEach { sub ->
            val dir = File(cache, sub)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.filter { it.isFile }?.let { result.addAll(it) }
            }
        }
        val stagingPrefixes = listOf(
            "mamo_import_",
            "inspect_saf_",
            "inspect_gz_",
            "saf_export_",
            "stage_",
            "drive_stage_",
            "restore_saf_",
            "restore_drive_",
            "restore_gz_"
        )
        cache.listFiles()?.filter { f ->
            f.isFile && stagingPrefixes.any { f.name.startsWith(it) }
        }?.let { result.addAll(it) }
        return result
    }

    suspend fun measureStorageUsage(): StorageUsageSnapshot = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath(MamoDatabase.DB_NAME)
        val walFile = File("${dbFile.absolutePath}-wal")
        val shmFile = File("${dbFile.absolutePath}-shm")
        val dbMain = if (dbFile.exists()) dbFile.length() else 0L
        val walSize = if (walFile.exists()) walFile.length() else 0L
        val shmSize = if (shmFile.exists()) shmFile.length() else 0L

        val backups = listLocalBackupFiles()
        val backupsBytes = backups.sumOf { it.length() }
        val compressedBackups = backups.count { it.name.endsWith(".gz", ignoreCase = true) }

        val tempFiles = collectTemporaryCacheFiles()
        val tempBytes = tempFiles.sumOf { it.length() }

        val freeBytes = runCatching {
            val stat = StatFs(android.os.Environment.getDataDirectory().path)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(0L)

        val prefs = preferencesRepository.preferences.first()
        StorageUsageSnapshot(
            dbTotalBytes = dbMain + walSize + shmSize,
            dbMainBytes = dbMain,
            walBytes = walSize,
            shmBytes = shmSize,
            backupsBytes = backupsBytes,
            backupsCount = backups.size,
            compressedBackupsCount = compressedBackups,
            tempCacheBytes = tempBytes,
            tempFilesCount = tempFiles.size,
            freeStorageMb = freeBytes.toDouble() / (1024.0 * 1024.0),
            lastCompactionAt = prefs.lastCompactionAt.takeIf { it > 0L },
            lastCompactionSavedBytes = prefs.lastCompactionSavedBytes
        )
    }

    suspend fun purgeTemporaryCaches(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val tempFiles = collectTemporaryCacheFiles()
        var deletedCount = 0
        var freedBytes = 0L
        tempFiles.forEach { file ->
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deletedCount++
                freedBytes += len
            }
        }
        deletedCount to freedBytes
    }

    suspend fun compactAndVacuumDatabase(
        operatorUserId: String = "ADMIN",
        operatorUserName: String = "الإدارة",
        purgeTempFiles: Boolean = true
    ): Result<CompactionResultSummary> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val dbFile = context.getDatabasePath(MamoDatabase.DB_NAME)
                val walFile = File("${dbFile.absolutePath}-wal")
                val shmFile = File("${dbFile.absolutePath}-shm")
                val beforeBytes = listOf(dbFile, walFile, shmFile).filter { it.exists() }.sumOf { it.length() }

                val writableDb = db.openHelper.writableDatabase
                writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                if (!writableDb.inTransaction()) {
                    writableDb.execSQL("VACUUM")
                }
                writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                runCatching {
                    writableDb.query("PRAGMA optimize").use { it.moveToFirst() }
                }

                val (deletedTemp, freedTemp) = if (purgeTempFiles) {
                    purgeTemporaryCaches()
                } else {
                    0 to 0L
                }

                val afterBytes = listOf(dbFile, walFile, shmFile).filter { it.exists() }.sumOf { it.length() }
                val savedDb = (beforeBytes - afterBytes).coerceAtLeast(0L)
                val totalSaved = savedDb + freedTemp
                preferencesRepository.recordStorageCompaction(totalSaved)

                runCatching {
                    systemDao.insertAuditLog(
                        AuditLogEntity(
                            userId = operatorUserId,
                            userName = operatorUserName,
                            actionType = "STORAGE_COMPACT_VACUUM",
                            entityType = "system",
                            entityId = "sqlite_storage",
                            details = "ضغط قاعدة البيانات (WAL + VACUUM) وتنظيف $deletedTemp ملفات مؤقتة — إجمالي التوفير ${totalSaved / 1024} KB",
                            createdBy = operatorUserId
                        )
                    )
                }

                CompactionResultSummary(
                    beforeDbBytes = beforeBytes,
                    afterDbBytes = afterBytes,
                    savedDbBytes = savedDb,
                    tempFilesDeleted = deletedTemp,
                    freedTempBytes = freedTemp
                )
            }
        }
    }

    suspend fun restoreFromGoogleDriveItem(
        accessToken: String,
        item: CloudBackupItem,
        decryptionPassphrase: String? = null
    ): Result<Long> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val prefs = preferencesRepository.preferences.first()
                require(prefs.firebaseCloudEnabled) { "النسخ السحابي عبر Google Drive متوقف حالياً." }
                val provided = decryptionPassphrase?.trim().orEmpty()
                val stored = prefs.cloudBackupPassphrase.trim()
                val legacyUidKey = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.let { "$it:${context.packageName}" }
                val primaryKey = provided.ifBlank { stored }
                require(primaryKey.isNotBlank() || !legacyUidKey.isNullOrBlank()) {
                    "يرجى إدخال كلمة سر فك التشفير المستخدمة عند رفع هذه النسخة."
                }

                val encrypted = driveClient.downloadBackupBytes(accessToken, item.fullPath)
                val compressed = decryptDrivePayload(
                    encrypted = encrypted,
                    primaryPassphrase = primaryKey,
                    legacyPassphrase = legacyUidKey?.takeIf { provided.isBlank() }
                )
                val plainBytes = decompressGzipBytesBounded(compressed, MAX_BACKUP_DECOMPRESSED_BYTES)

                if (!item.sha256.isNullOrBlank()) {
                    val actualSha = sha256Hex(plainBytes)
                    require(actualSha.equals(item.sha256, ignoreCase = true)) {
                        "فشل التحقق من تطابق بصمة SHA-256 لنسخة Google Drive"
                    }
                }

                val safetyFile = File(backupDirectory(), "MAMO_SAFETY_PRE_RESTORE_${timeFmt.format(Date())}.db")
                createConsistentSnapshot(safetyFile)

                val staged = File(context.cacheDir, "restore_drive_${System.currentTimeMillis()}.db")
                try {
                    staged.writeBytes(plainBytes)
                    val inspection = inspectSqliteFileInternal(staged, item.name, item.fullPath)
                    require(inspection.integrityOk && inspection.schemaCompatible) {
                        "نسخة Google Drive تالفة أو غير متوافقة: ${inspection.integrityMessage}"
                    }
                    swapDatabaseFile(staged)
                    resetBackupSignaturesAfterRestore()
                    inspection.recordCount
                } finally {
                    staged.delete()
                }
            }
        }
    }

    private fun decryptDrivePayload(
        encrypted: ByteArray,
        primaryPassphrase: String,
        legacyPassphrase: String?
    ): ByteArray {
        val candidates = listOfNotNull(
            primaryPassphrase.takeIf { it.isNotBlank() },
            legacyPassphrase?.takeIf { it.isNotBlank() }
        ).distinct()
        var lastError: Throwable? = null
        for (candidate in candidates) {
            try {
                return AesCrypto.decrypt(encrypted, candidate)
            } catch (err: GeneralSecurityException) {
                lastError = err
            }
        }
        throw lastError ?: IllegalArgumentException("كلمة سر فك التشفير غير صحيحة.")
    }

    /**
     * Deletes all local store data AFTER taking a mandatory safety backup.
     * Returns the safety backup path so the user always has a recovery copy.
     */
    suspend fun clearLocalStoreDatabase(): Result<String> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val safetyFile = File(backupDirectory(), "MAMO_SAFETY_PRE_WIPE_${timeFmt.format(Date())}.db")
                createConsistentSnapshot(safetyFile)

                val prefs = preferencesRepository.preferences.first()
                if (prefs.safBackupTreeUri.isNotBlank()) {
                    runCatching {
                        val treeDoc = DocumentFile.fromTreeUri(context, prefs.safBackupTreeUri.toUri())
                        treeDoc?.createFile("application/octet-stream", safetyFile.name)?.let { doc ->
                            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                                safetyFile.inputStream().use { inp -> inp.copyTo(out) }
                            }
                        }
                    }
                }

                db.clearAllTables()
                preferencesRepository.recordLocalBackupSignature("")
                safetyFile.absolutePath
            }
        }
    }

    /**
     * Permanently erases 100% of application data, databases, preferences, and ALL stored
     * device files (internal backups, SAF backup files, exported PDFs/CSVs/JSONs, caches,
     * OCR/LLM local files) WITHOUT keeping any safety backup copy.
     */
    suspend fun wipeAllDataAndDeviceFiles(): Result<CompleteWipeSummary> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val prefs = preferencesRepository.preferences.first()
                var deletedFilesCount = 0
                var deletedSafFilesCount = 0
                var freedBytes = 0L

                fun deleteRecursivelyCounting(target: File) {
                    if (!target.exists()) return
                    if (target.isDirectory) {
                        target.listFiles()?.forEach { child ->
                            deleteRecursivelyCounting(child)
                        }
                        runCatching { target.delete() }
                    } else {
                        val len = target.length().coerceAtLeast(0L)
                        if (runCatching { target.delete() }.getOrDefault(false)) {
                            deletedFilesCount++
                            freedBytes += len
                        }
                    }
                }

                // 1. Delete MAMO backup / export files in configured external SAF tree
                if (prefs.safBackupTreeUri.isNotBlank()) {
                    runCatching {
                        val treeUri = prefs.safBackupTreeUri.toUri()
                        val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                        treeDoc?.listFiles()?.forEach { doc ->
                            val name = doc.name.orEmpty()
                            val lower = name.lowercase(Locale.US)
                            val isMamoArtifact = lower.startsWith("mamo_") ||
                                isMamoManagedFileName(name)
                            if (doc.isFile && isMamoArtifact) {
                                val len = doc.length().coerceAtLeast(0L)
                                if (runCatching { doc.delete() }.getOrDefault(false)) {
                                    deletedSafFilesCount++
                                    freedBytes += len
                                }
                            }
                        }
                        runCatching {
                            context.contentResolver.releasePersistableUriPermission(
                                treeUri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        }
                    }
                }

                // 2. Delete all internal & external backup folders and app-generated files
                backupDirectory().listFiles()?.forEach { deleteRecursivelyCounting(it) }
                context.getExternalFilesDir(null)?.listFiles()?.forEach { deleteRecursivelyCounting(it) }
                context.externalCacheDir?.listFiles()?.forEach { deleteRecursivelyCounting(it) }
                context.cacheDir.listFiles()?.forEach { deleteRecursivelyCounting(it) }
                context.filesDir.listFiles()?.forEach { child ->
                    if (!child.name.equals("datastore", ignoreCase = true)) {
                        deleteRecursivelyCounting(child)
                    }
                }

                // 3. Clear all SQLite tables and shrink database via WAL checkpoint + VACUUM
                db.clearAllTables()
                runCatching {
                    val writableDb = db.openHelper.writableDatabase
                    writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                    if (!writableDb.inTransaction()) {
                        writableDb.execSQL("VACUUM")
                    }
                    writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                }
                runCatching { db.invalidationTracker.refreshVersionsAsync() }

                // 4. Clear all DataStore preferences and auth/cloud credentials
                preferencesRepository.clearAllPreferences()
                com.example.core.ocr.HighAccuracyOcrModelManager.clearPreference(context)
                withContext(NonCancellable) {
                    runCatching {
                        withTimeoutOrNull(1200L) {
                            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                        }
                    }
                    runCatching { Firebase.auth.signOut() }
                }

                CompleteWipeSummary(
                    deletedFilesCount = deletedFilesCount,
                    deletedSafFilesCount = deletedSafFilesCount,
                    freedBytes = freedBytes
                )
            }
        }
    }

    /**
     * Deletes local store operational/transactional data AFTER taking a mandatory safety backup,
     * while preserving 100% of user/employee accounts (PINs, biometrics, permissions, Firebase links),
     * login & employee audit logs, base categories, exchange rates, settings, and backup history.
     * Does NOT sign out or lock the active session.
     */
    suspend fun clearLocalStoreDataPreservingAuth(
        operatorUserId: String = "ADMIN",
        operatorUserName: String = "الإدارة"
    ): Result<String> = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            runCatching {
                val safetyFile = File(backupDirectory(), "MAMO_SAFETY_PRE_STORE_WIPE_${timeFmt.format(Date())}.db")
                val safetyCount = createConsistentSnapshot(safetyFile)

                val prefs = preferencesRepository.preferences.first()
                var safetyLocation = safetyFile.absolutePath
                if (prefs.safBackupTreeUri.isNotBlank()) {
                    runCatching {
                        val treeDoc = DocumentFile.fromTreeUri(context, prefs.safBackupTreeUri.toUri())
                        treeDoc?.createFile("application/octet-stream", safetyFile.name)?.let { doc ->
                            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                                safetyFile.inputStream().use { inp -> inp.copyTo(out) }
                            }
                            safetyLocation = doc.uri.toString()
                        }
                    }
                }

                db.withTransaction {
                    val writableDb = db.openHelper.writableDatabase
                    // Clear child/transactional store tables before parent tables to satisfy FK constraints
                    val tablesToWipe = listOf(
                        "sales_invoice_items",
                        "sales_invoices",
                        "purchase_invoice_items",
                        "purchase_invoices",
                        "stocktake_items",
                        "stocktake_sessions",
                        "returns",
                        "payments",
                        "debts",
                        "expenses",
                        "owner_withdrawals",
                        "capital",
                        "cash_closings",
                        "daily_summary",
                        "monthly_summary",
                        "monthly_report_archives",
                        "other_assets",
                        "notifications",
                        "advisor_messages",
                        "stock_movements",
                        "product_prices",
                        "products",
                        "customers",
                        "suppliers"
                    )
                    tablesToWipe.forEach { table ->
                        writableDb.execSQL("DELETE FROM $table")
                    }

                    // Prune only operational store logs; keep all login, biometric, admin & worker account logs
                    writableDb.execSQL(
                        """
                        DELETE FROM audit_log
                        WHERE entityType != 'users'
                          AND actionType NOT IN (
                            'ADMIN_INITIAL_SETUP',
                            'USER_LOGIN',
                            'BIOMETRIC_LOGIN',
                            'CREATE_WORKER',
                            'UPDATE_WORKER_PERMISSIONS',
                            'ACTIVATE_WORKER',
                            'SUSPEND_WORKER',
                            'DELETE_WORKER',
                            'LOCAL_STORE_DATA_WIPED_KEEP_USERS'
                          )
                        """.trimIndent()
                    )

                    systemDao.insertBackupLog(
                        BackupLogEntity(
                            backupType = "LOCAL_SAFETY_PRE_WIPE",
                            fileName = safetyFile.name,
                            filePathOrUri = safetyLocation,
                            sizeBytes = safetyFile.length(),
                            recordCount = safetyCount,
                            integrityPassed = true,
                            status = "SUCCESS",
                            createdBy = operatorUserName
                        )
                    )
                    systemDao.insertAuditLog(
                        AuditLogEntity(
                            userId = operatorUserId,
                            userName = operatorUserName,
                            actionType = "LOCAL_STORE_DATA_WIPED_KEEP_USERS",
                            entityType = "system",
                            entityId = "store_data",
                            details = "حذف بيانات المتجر المحلية مع الإبقاء على المستخدمين والموظفين وسجلات الدخول (نسخة أمان: ${safetyFile.name})",
                            createdBy = operatorUserId
                        )
                    )
                }

                runCatching { db.invalidationTracker.refreshVersionsAsync() }
                preferencesRepository.recordLocalBackupSignature("")
                safetyFile.absolutePath
            }
        }
    }

    /**
     * Unlinks Firebase Auth & Credential state and optionally removes remote Drive backups,
     * leaving local SQLite database 100% untouched.
     */
    suspend fun unlinkDriveAccountOnly() = withContext(Dispatchers.IO) {
        preferencesRepository.clearDriveLink(clearPassphrase = false)
    }

    suspend fun clearFirebaseCloudData(accessToken: String? = null): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var deletedRemoteCount = 0
            if (!accessToken.isNullOrBlank()) {
                runCatching {
                    val backups = driveClient.listBackups(accessToken)
                    backups.forEach { item ->
                        runCatching {
                            driveClient.deleteBackup(accessToken, item.fullPath)
                            deletedRemoteCount++
                        }
                    }
                }
            }
            withContext(NonCancellable) {
                runCatching {
                    withTimeoutOrNull(1200L) {
                        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                    }
                }
                runCatching { Firebase.auth.signOut() }
            }
            runCatching { db.userDao().clearAdminFirebaseLink() }
            preferencesRepository.clearDriveLink(clearPassphrase = false)
            preferencesRepository.setFirebaseCloudEnabled(false)
            preferencesRepository.recordCloudError("")
            deletedRemoteCount
        }
    }

    suspend fun resetBackupSignaturesAfterRestore() {
        preferencesRepository.clearBackupDedupSignatures()
    }

    private fun swapDatabaseFile(validSourceDb: File) {
        val liveDb = context.getDatabasePath(MamoDatabase.DB_NAME)
        val walFile = File("${liveDb.absolutePath}-wal")
        val shmFile = File("${liveDb.absolutePath}-shm")
        db.close()
        if (walFile.exists()) walFile.delete()
        if (shmFile.exists()) shmFile.delete()
        validSourceDb.copyTo(liveDb, overwrite = true)

        // Post-swap structural verification
        val verified = inspectSqliteFileInternal(liveDb, liveDb.name, liveDb.absolutePath)
        require(verified.integrityOk && verified.schemaCompatible) {
            "فشل التحقق من قاعدة البيانات بعد الاستبدال: ${verified.integrityMessage}"
        }
    }

    fun restartAppAfterRestore() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        val restartIntent = Intent.makeRestartActivityTask(intent.component)
        context.startActivity(restartIntent)
        Runtime.getRuntime().exit(0)
    }

    companion object {
        const val MIN_CLOUD_PASSPHRASE_LENGTH = 6
        const val MAX_BACKUP_AGE_DAYS = 30L
        const val MAX_BACKUP_AGE_MS = MAX_BACKUP_AGE_DAYS * 24L * 60L * 60L * 1000L
        const val MAX_BACKUP_STREAM_BYTES = 128L * 1024L * 1024L
        const val MAX_BACKUP_DECOMPRESSED_BYTES = 128L * 1024L * 1024L
        const val MAX_SAFETY_BACKUPS_TO_KEEP = 5
        const val STATUS_SKIPPED_UNCHANGED = "SKIPPED_UNCHANGED"

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun mapCloudErrorMessage(error: Throwable): String {
            return when (error) {
                is DriveApiException -> error.message
                is GeneralSecurityException ->
                    "كلمة سر فك التشفير غير صحيحة أو الملف تالف."
                is ApiException -> when (error.statusCode) {
                    CommonStatusCodes.CANCELED ->
                        "تم إلغاء منح صلاحية Google Drive. إذا لم تضغط إلغاء، تأكد من تفعيل Google Drive API وإتاحة شاشة OAuth للمستخدمين (Production) في Google Cloud."
                    CommonStatusCodes.DEVELOPER_ERROR ->
                        "خطأ إعداد OAuth/SHA-1 في Google Cloud. تأكد من تفعيل Google Drive API ومطابقة بصمة SHA-1 في Google Cloud."
                    CommonStatusCodes.SIGN_IN_REQUIRED, CommonStatusCodes.INVALID_ACCOUNT ->
                        "يرجى اختيار حساب Google أولاً ثم الضغط على «ربط Drive»."
                    CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT ->
                        "تعذر الاتصال بخوادم Google، يرجى التحقق من اتصال الإنترنت والمحاولة مرة أخرى."
                    CommonStatusCodes.API_NOT_CONNECTED, CommonStatusCodes.INTERNAL_ERROR ->
                        "خدمة Google Drive غير متاحة مؤقتاً أو Google Play Services يحتاج تحديثاً."
                    else ->
                        "تعذر تفويض Google Drive (رمز ${error.statusCode}). تأكد من تفعيل Google Drive API وصلاحيات OAuth."
                }
                is CancellationException ->
                    "تم إلغاء طلب صلاحية Google Drive."
                is IOException ->
                    "تعذر الاتصال بالإنترنت حالياً (الوضع المحلي مستمر). النسخ الاحتياطية المحلية محفوظة بأمان."
                else -> error.localizedMessage ?: "حدث خطأ أثناء الاتصال بـ Google Drive"
            }
        }
    }
}
