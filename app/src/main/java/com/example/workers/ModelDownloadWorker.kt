package com.example.workers

import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.core.ai.LocalLlmCatalog
import com.example.core.ai.LocalLlmManager
import com.example.core.ai.ModelDownloadOutcome
import com.example.core.notifications.LocalAlertNotifier
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.Locale
import kotlin.math.abs

@HiltWorker
class ModelDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val localLlmManager: LocalLlmManager
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val modelId = inputData.getString(KEY_MODEL_ID).orEmpty()
        val spec = localLlmManager.findModelSpec(modelId)
        val modelName = spec?.name ?: "نموذج الذكاء الاصطناعي"
        val expected = spec?.expectedSizeBytes ?: 0L
        return buildForegroundInfo(
            modelId = modelId,
            modelName = modelName,
            bytesRead = 0L,
            totalBytes = expected,
            speedBps = 0L
        )
    }

    override suspend fun doWork(): Result {
        val modelId = inputData.getString(KEY_MODEL_ID)
            ?: return Result.failure(workDataOf(KEY_ERROR to "معرّف النموذج مفقود"))
        val spec = localLlmManager.findModelSpec(modelId)
            ?: return Result.failure(workDataOf(KEY_ERROR to "النموذج غير موجود"))

        LocalAlertNotifier.ensureChannels(applicationContext)
        runCatching {
            setForeground(
                buildForegroundInfo(
                    modelId = modelId,
                    modelName = spec.name,
                    bytesRead = 0L,
                    totalBytes = spec.expectedSizeBytes,
                    speedBps = 0L
                )
            )
        }

        var lastNotificationTick = 0L
        val outcome = localLlmManager.downloadModelResumable(
            modelId = modelId,
            onProgress = { progress ->
                val now = System.currentTimeMillis()
                val completedChunk = progress.totalBytes > 0L && progress.bytesRead >= progress.totalBytes
                if (now - lastNotificationTick >= 450L || completedChunk) {
                    lastNotificationTick = now
                    setProgressAsync(
                        workDataOf(
                            KEY_MODEL_ID to modelId,
                            KEY_BYTES_READ to progress.bytesRead,
                            KEY_TOTAL_BYTES to progress.totalBytes,
                            KEY_SPEED_BPS to progress.speedBytesPerSec
                        )
                    )
                    runCatching {
                        setForegroundAsync(
                            buildForegroundInfo(
                                modelId = modelId,
                                modelName = spec.name,
                                bytesRead = progress.bytesRead,
                                totalBytes = progress.totalBytes,
                                speedBps = progress.speedBytesPerSec
                            )
                        )
                    }
                }
            }
        )

        return when (outcome) {
            ModelDownloadOutcome.Success -> {
                postCompletionNotification(modelId, spec.name)
                Result.success(workDataOf(KEY_MODEL_ID to modelId))
            }
            is ModelDownloadOutcome.RetryableFailure -> {
                setProgressAsync(
                    workDataOf(
                        KEY_MODEL_ID to modelId,
                        KEY_BYTES_READ to outcome.bytesDownloadedSoFar,
                        KEY_TOTAL_BYTES to spec.expectedSizeBytes,
                        KEY_SPEED_BPS to 0L
                    )
                )
                Result.retry()
            }
            ModelDownloadOutcome.Cancelled -> {
                Result.failure(workDataOf(KEY_ERROR to "تم إلغاء التحميل"))
            }
            is ModelDownloadOutcome.FatalFailure -> {
                Result.failure(workDataOf(KEY_ERROR to outcome.message))
            }
        }
    }

    private fun buildForegroundInfo(
        modelId: String,
        modelName: String,
        bytesRead: Long,
        totalBytes: Long,
        speedBps: Long
    ): ForegroundInfo {
        LocalAlertNotifier.ensureChannels(applicationContext)
        val notifId = NOTIFICATION_ID_BASE + abs(modelId.hashCode() % 400)
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)

        val openAppIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.let { intent ->
                PendingIntent.getActivity(
                    applicationContext,
                    notifId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

        val percent = if (totalBytes > 0L) {
            ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val speedSuffix = if (speedBps > 0L) {
            val mbPerSec = speedBps / (1024.0 * 1024.0)
            " • ${String.format(Locale.US, "%.1f", mbPerSec)} MB/s"
        } else if (bytesRead > 0L) {
            " • جاري التحميل"
        } else {
            " • جاري التجهيز..."
        }

        val contentText = if (totalBytes > 0L) {
            "$percent% (${LocalLlmCatalog.formatBytes(bytesRead)} / ${LocalLlmCatalog.formatBytes(totalBytes)})$speedSuffix"
        } else {
            "جاري التحميل في الخلفية..."
        }

        val builder = NotificationCompat.Builder(applicationContext, LocalAlertNotifier.CHANNEL_AI_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تحميل نموذج: $modelName")
            .setContentText(contentText)
            .setProgress(100, percent, totalBytes <= 0L)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إلغاء", cancelIntent)

        if (openAppIntent != null) {
            builder.setContentIntent(openAppIntent)
        }

        val notification = builder.build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notifId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private fun postCompletionNotification(modelId: String, modelName: String) {
        if (!LocalAlertNotifier.hasPostNotificationPermission(applicationContext)) return
        val notifId = COMPLETION_ID_BASE + abs(modelId.hashCode() % 400)
        val openAppIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.let { intent ->
                PendingIntent.getActivity(
                    applicationContext,
                    notifId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

        val notif = NotificationCompat.Builder(applicationContext, LocalAlertNotifier.CHANNEL_SYSTEM_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("اكتمل تحميل نموذج الذكاء الاصطناعي")
            .setContentText("$modelName جاهز الآن للعمل بدون إنترنت ✓")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply {
                if (openAppIntent != null) setContentIntent(openAppIntent)
            }
            .build()

        try {
            NotificationManagerCompat.from(applicationContext).notify(notifId, notif)
        } catch (_: SecurityException) {
            // Notification permission can be revoked while the worker is running.
        }
    }

    companion object {
        const val KEY_MODEL_ID = "MODEL_ID"
        const val KEY_BYTES_READ = "BYTES_READ"
        const val KEY_TOTAL_BYTES = "TOTAL_BYTES"
        const val KEY_SPEED_BPS = "SPEED_BPS"
        const val KEY_ERROR = "ERROR"
        private const val NOTIFICATION_ID_BASE = 4100
        private const val COMPLETION_ID_BASE = 4600
    }
}
