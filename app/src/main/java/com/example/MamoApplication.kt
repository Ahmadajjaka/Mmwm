package com.example

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.core.notifications.LocalAlertNotifier
import com.example.data.backup.BackupManager
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.LicenseRepository
import com.example.workers.WorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MamoApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var backupManager: BackupManager

    @Inject
    lateinit var licenseRepository: LicenseRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        runCatching { LocalAlertNotifier.ensureChannels(this) }
        WorkScheduler.scheduleBroadcastPolling(this)
        WorkScheduler.triggerImmediateBroadcastPoll(this)
        appScope.launch {
            if (!licenseRepository.verifyLocalLicense()) {
                return@launch
            }
            runCatching { backupManager.ensureLegacyLocalDataVerified() }
            runCatching { backupManager.pruneOldBackups() }
            val prefs = runCatching { preferencesRepository.preferences.first() }.getOrNull()
            WorkScheduler.schedulePeriodicJobs(
                context = this@MamoApplication,
                autoBackupEnabled = prefs?.autoBackupEnabled ?: true,
                intervalHours = prefs?.autoBackupIntervalHours ?: 24
            )
        }
    }

    fun triggerSafeCloseBackup() {
        appScope.launch {
            if (!licenseRepository.verifyLocalLicense()) return@launch
            val prefs = runCatching { preferencesRepository.preferences.first() }.getOrNull() ?: return@launch
            if (prefs.autoBackupEnabled && prefs.backupOnAppCloseEnabled) {
                backupManager.createLocalBackup(
                    backupType = "AUTO_LOCAL",
                    createdBy = "APP_CLOSE"
                )
            }
        }
    }
}
