package com.example.workers

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.data.backup.BackupManager
import com.example.data.backup.DriveAuthState
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.NotificationEntity
import com.example.data.preferences.PreferencesRepository
import com.example.domain.engine.NumberFormatter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val backupManager: BackupManager,
    private val preferencesRepository: PreferencesRepository,
    private val systemDao: SystemDao
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = preferencesRepository.preferences.first()
        val cloudSyncOnly = inputData.getBoolean(KEY_CLOUD_SYNC_ONLY, false)
        if (!cloudSyncOnly && !prefs.autoBackupEnabled) return Result.success()

        val localResult = if (!cloudSyncOnly) {
            backupManager.createLocalBackup(
                backupType = "AUTO_LOCAL",
                createdBy = "WORK_MANAGER"
            )
        } else {
            null
        }

        val hasDriveAccount = prefs.driveAccountEmail.isNotBlank() || backupManager.isFirebaseAccountLinked()
        val hasPassphrase = prefs.cloudBackupPassphrase.trim().length >= BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH
        var driveConsentNeeded = false
        var drivePassphraseMissing = false

        val driveSynced = if (
            prefs.firebaseCloudEnabled &&
            hasDriveAccount &&
            backupManager.isInternetAvailable()
        ) {
            if (!hasPassphrase) {
                drivePassphraseMissing = true
                preferencesRepository.recordCloudError(
                    "النسخ التلقائي على Google Drive بانتظار تعيين كلمة سر التشفير."
                )
                false
            } else {
                when (val authState = backupManager.requestGoogleDriveAuth(accountEmail = prefs.driveAccountEmail).getOrNull()) {
                    is DriveAuthState.Authorized -> {
                        backupManager.uploadEncryptedBackupToGoogleDrive(
                            accessToken = authState.accessToken,
                            backupType = if (cloudSyncOnly) "SYNC_AFTER_IMPORT" else "AUTO_DRIVE",
                            createdBy = "WORK_MANAGER"
                        ).isSuccess
                    }
                    is DriveAuthState.NeedsConsent -> {
                        driveConsentNeeded = true
                        preferencesRepository.recordCloudError(
                            "يرجى فتح إعدادات النسخ الاحتياطي والضغط على «ربط Drive» لتجديد موافقة الحساب (${prefs.driveAccountEmail})."
                        )
                        false
                    }
                    null -> false
                }
            }
        } else {
            false
        }

        if (cloudSyncOnly) {
            if (driveSynced) {
                systemDao.insertNotification(
                    NotificationEntity(
                        title = "مزامنة سحابية بعد الاستيراد",
                        message = "تم رفع النسخة المشفرة المحدثة إلى Google Drive بنجاح.",
                        type = "BACKUP"
                    )
                )
            }
            return Result.success()
        }

        if (localResult?.isSuccess == true) {
            val msg = when {
                driveSynced ->
                    "تم حفظ نسخة محلية ونسخة مشفرة على Google Drive (${prefs.driveAccountEmail.ifBlank { "الحساب المربوط" }}) بنجاح."
                driveConsentNeeded ->
                    "تم حفظ نسخة محلية بنجاح، لكن Google Drive (${prefs.driveAccountEmail}) يحتاج تجديد الموافقة من إعدادات النسخ."
                drivePassphraseMissing ->
                    "تم حفظ نسخة محلية بنجاح. يرجى تعيين كلمة سر التشفير لتفعيل الرفع التلقائي إلى Google Drive."
                else -> "تم حفظ نسخة احتياطية محلية بنجاح."
            }
            systemDao.insertNotification(
                NotificationEntity(
                    title = "نسخ احتياطي تلقائي",
                    message = msg,
                    type = "BACKUP"
                )
            )
            return Result.success()
        }
        return Result.retry()
    }

    companion object {
        const val KEY_CLOUD_SYNC_ONLY = "CLOUD_SYNC_ONLY"
    }
}

@HiltWorker
class DailyCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val exchangeRateDao: ExchangeRateDao,
    private val inventoryDao: InventoryDao,
    private val systemDao: SystemDao
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val today = NumberFormatter.todayDateKey()
        val todayRate = exchangeRateDao.getRateForDate(today)
        if (todayRate == null) {
            val msg = "لم يتم تحديد سعر صرف الدولار اليوم ($today). يرجى تحديثه من الشاشة الرئيسية."
            systemDao.insertNotification(
                NotificationEntity(
                    title = "تنبيه سعر الصرف اليومي",
                    message = msg,
                    type = "EXCHANGE_RATE"
                )
            )
            postSystemNotification(applicationContext, 1001, "تنبيه سعر الصرف اليومي", msg)
        }

        val lowProducts = inventoryDao.getProductsOnce().filter { it.quantity <= it.minAlertQuantity }
        if (lowProducts.isNotEmpty()) {
            val msg = "يوجد ${lowProducts.size} أصناف وصلت لحد التنبيه أو نفدت من المخزون."
            systemDao.insertNotification(
                NotificationEntity(
                    title = "تنبيه المخزون المنخفض",
                    message = msg,
                    type = "LOW_STOCK"
                )
            )
            postSystemNotification(applicationContext, 1002, "تنبيه المخزون المنخفض", msg)
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "mamo_alerts_channel"

        fun postSystemNotification(context: Context, id: Int, title: String, message: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "تنبيهات متجر خردوات المامو",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                context.getSystemService(NotificationManager::class.java)
                    ?.createNotificationChannel(channel)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(id, notif)
        }
    }
}

object WorkScheduler {
    private const val AUTO_BACKUP_WORK = "mamo_auto_backup"
    private const val DAILY_CHECKS_WORK = "mamo_daily_checks"
    private const val IMMEDIATE_CLOUD_SYNC_WORK = "mamo_immediate_cloud_sync"

    fun schedulePeriodicJobs(
        context: Context,
        autoBackupEnabled: Boolean = true,
        intervalHours: Int = 24
    ) {
        val wm = WorkManager.getInstance(context)
        scheduleAutoBackup(context, autoBackupEnabled, intervalHours, replace = false)

        val dailyCheckRequest = PeriodicWorkRequestBuilder<DailyCheckWorker>(12, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            DAILY_CHECKS_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            dailyCheckRequest
        )
    }

    fun scheduleAutoBackup(
        context: Context,
        enabled: Boolean,
        intervalHours: Int,
        replace: Boolean = true
    ) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(AUTO_BACKUP_WORK)
            return
        }
        val safeHours = intervalHours.coerceIn(1, 720).toLong()
        val backupRequest = PeriodicWorkRequestBuilder<AutoBackupWorker>(safeHours, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            AUTO_BACKUP_WORK,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            backupRequest
        )
    }

    fun triggerImmediateCloudBackup(context: Context) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(AutoBackupWorker.KEY_CLOUD_SYNC_ONLY to true))
                .build()
            wm.enqueueUniqueWork(
                IMMEDIATE_CLOUD_SYNC_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
