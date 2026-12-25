
package com.example.workers

import android.Manifest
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
import com.example.core.notifications.AlertCheckRunner
import com.example.core.notifications.LocalAlertNotifier
import com.example.data.backup.BackupManager
import com.example.data.backup.DriveAuthState
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.NotificationEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.BroadcastRepository
import com.example.data.repository.LicenseRepository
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
    private val systemDao: SystemDao,
    private val licenseRepository: LicenseRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!licenseRepository.verifyLocalLicense()) {
            return Result.success()
        }
        val prefs = preferencesRepository.preferences.first()
        val cloudSyncOnly = inputData.getBoolean(KEY_CLOUD_SYNC_ONLY, false)

        // Always prune expired (> 1 month) and excess old local/SAF backups periodically
        runCatching { backupManager.pruneOldBackups() }

        if (!cloudSyncOnly && !prefs.autoBackupEnabled) {
            return Result.success()
        }

        val localResult = if (!cloudSyncOnly) {
            backupManager.createLocalBackup(
                backupType = "AUTO_LOCAL",
                createdBy = "WORK_MANAGER"
            )
        } else {
            null
        }

        val hasDriveAccount = prefs.driveAccountEmail.isNotBlank()

        val hasPassphrase =
            prefs.cloudBackupPassphrase.trim().length >=
                BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH

        var driveConsentNeeded = false
        var drivePassphraseMissing = false
        var driveNewBackupUploaded = false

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
                when (
                    val authState = backupManager
                        .requestGoogleDriveAuth(
                            accountEmail = prefs.driveAccountEmail
                        )
                        .getOrNull()
                ) {
                    is DriveAuthState.Authorized -> {
                        val driveRes = backupManager.uploadEncryptedBackupToGoogleDrive(
                            accessToken = authState.accessToken,
                            backupType = if (cloudSyncOnly) {
                                "SYNC_AFTER_IMPORT"
                            } else {
                                "AUTO_DRIVE"
                            },
                            createdBy = "WORK_MANAGER"
                        )
                        driveNewBackupUploaded =
                            driveRes.getOrNull()?.status == "SUCCESS"
                        driveRes.isSuccess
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
            if (driveNewBackupUploaded) {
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

        val localLog = localResult?.getOrNull()
        if (localLog != null) {
            val createdNewLocal = localLog.status == "SUCCESS"
            if (createdNewLocal || driveNewBackupUploaded || driveConsentNeeded || drivePassphraseMissing) {
                val msg = when {
                    createdNewLocal && driveNewBackupUploaded ->
                        "تم حفظ نسخة محلية ونسخة مشفرة على Google Drive (${prefs.driveAccountEmail.ifBlank { "الحساب المربوط" }}) بنجاح."

                    driveNewBackupUploaded ->
                        "تم رفع نسخة محلية محدثة ومشفرة إلى Google Drive بنجاح."

                    driveConsentNeeded ->
                        "تم حفظ النسخة المحلية، لكن Google Drive (${prefs.driveAccountEmail}) يحتاج تجديد الموافقة من إعدادات النسخ."

                    drivePassphraseMissing ->
                        "يرجى تعيين كلمة سر التشفير لتفعيل الرفع التلقائي إلى Google Drive."

                    else ->
                        "تم حفظ نسخة احتياطية محلية بنجاح."
                }

                systemDao.insertNotification(
                    NotificationEntity(
                        title = "نسخ احتياطي تلقائي",
                        message = msg,
                        type = "BACKUP"
                    )
                )
            }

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
    private val alertCheckRunner: AlertCheckRunner,
    private val licenseRepository: LicenseRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!licenseRepository.verifyLocalLicense()) {
            return Result.success()
        }
        alertCheckRunner.runScheduledChecks(
            postSystemNotifications = true
        )

        return Result.success()
    }

    companion object {

        fun postSystemNotification(
            context: Context,
            id: Int,
            title: String,
            message: String
        ) {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            LocalAlertNotifier.ensureChannels(context)

            try {
                val notif = NotificationCompat.Builder(
                    context,
                    LocalAlertNotifier.CHANNEL_SYSTEM_ALERTS
                )
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(
                        NotificationCompat.BigTextStyle().bigText(message)
                    )
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()

                NotificationManagerCompat
                    .from(context)
                    .notify(id, notif)

            } catch (e: SecurityException) {
                return
            }
        }
    }
}

@HiltWorker
class BroadcastPollWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val broadcastRepository: BroadcastRepository,
    private val localAlertNotifier: LocalAlertNotifier
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Deliberately not gated behind license verification so every installed app
        // receives owner announcements even outside the app or before activation.
        runCatching {
            val latest = broadcastRepository.fetchLatestBroadcastsOnce(limit = 10L)
            if (latest.isNotEmpty()) {
                broadcastRepository.processAndNotifyNewBroadcasts(localAlertNotifier, latest)
            }
        }
        return Result.success()
    }
}

object WorkScheduler {

    private const val AUTO_BACKUP_WORK = "mamo_auto_backup"
    private const val DAILY_CHECKS_WORK = "mamo_daily_checks"
    private const val IMMEDIATE_CLOUD_SYNC_WORK = "mamo_immediate_cloud_sync"
    private const val BROADCAST_POLL_WORK = "mamo_broadcast_poll"
    private const val IMMEDIATE_BROADCAST_POLL_WORK = "mamo_immediate_broadcast_poll"

    fun schedulePeriodicJobs(
        context: Context,
        autoBackupEnabled: Boolean = true,
        intervalHours: Int = 24
    ) {
        val wm = WorkManager.getInstance(context)

        scheduleAutoBackup(
            context = context,
            enabled = autoBackupEnabled,
            intervalHours = intervalHours,
            replace = false
        )

        val dailyCheckRequest =
            PeriodicWorkRequestBuilder<DailyCheckWorker>(
                12,
                TimeUnit.HOURS
            ).build()

        wm.enqueueUniquePeriodicWork(
            DAILY_CHECKS_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            dailyCheckRequest
        )

        scheduleBroadcastPolling(context)
    }

    fun scheduleBroadcastPolling(context: Context) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val pollRequest = PeriodicWorkRequestBuilder<BroadcastPollWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                BROADCAST_POLL_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                pollRequest
            )
        }
    }

    fun triggerImmediateBroadcastPoll(context: Context) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<BroadcastPollWorker>()
                .setConstraints(constraints)
                .build()
            wm.enqueueUniqueWork(
                IMMEDIATE_BROADCAST_POLL_WORK,
                ExistingWorkPolicy.KEEP,
                req
            )
        }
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

        val backupRequest =
            PeriodicWorkRequestBuilder<AutoBackupWorker>(
                safeHours,
                TimeUnit.HOURS
            ).build()

        wm.enqueueUniquePeriodicWork(
            AUTO_BACKUP_WORK,
            if (replace) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            },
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
                .setInputData(
                    workDataOf(
                        AutoBackupWorker.KEY_CLOUD_SYNC_ONLY to true
                    )
                )
                .build()

            wm.enqueueUniqueWork(
                IMMEDIATE_CLOUD_SYNC_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
