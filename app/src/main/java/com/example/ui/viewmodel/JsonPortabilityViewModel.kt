package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.AppSigningFingerprints
import com.example.core.security.AppSigningInfoHelper
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.backup.JsonRestoreMode
import com.example.data.repository.AuthRepository
import com.example.domain.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Lightweight ViewModel exclusively for JSON database export/import and signing info
 * in BackupAndRestoreScreen so ComprehensiveReportsViewModel isn't instantiated on app start.
 */
@HiltViewModel
class JsonPortabilityViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jsonPortabilityManager: JsonDatabasePortabilityManager,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _shareableFile = MutableStateFlow<ShareableExportFile?>(null)
    val shareableFile: StateFlow<ShareableExportFile?> = _shareableFile.asStateFlow()

    private val _inspectedJsonBundle = MutableStateFlow<JsonPortableDatabaseBundle?>(null)
    val inspectedJsonBundle: StateFlow<JsonPortableDatabaseBundle?> = _inspectedJsonBundle.asStateFlow()

    val appSigningFingerprints: AppSigningFingerprints by lazy {
        AppSigningInfoHelper.readCurrentAppSigningFingerprints(context)
    }

    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearShareableFile() { _shareableFile.value = null }
    fun clearInspectedJsonBundle() { _inspectedJsonBundle.value = null }

    private fun requireAdminSession(actionLabel: String): Boolean {
        val session = authRepository.activeSession.value
        if (session == null || session.role != UserRole.ADMIN) {
            _statusMessage.value = "هذه العملية محصورة بحساب المدير فقط ($actionLabel)"
            return false
        }
        return true
    }

    fun exportDatabaseJsonToSaf(uri: Uri) {
        if (!requireAdminSession("تصدير JSON")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.writeFullJsonToSafUri(uri)
                .onSuccess { bytes ->
                    _statusMessage.value = "تم تصدير قاعدة البيانات بصيغة JSON بنجاح (${bytes / 1024} KB) ✓"
                }
                .onFailure {
                    _statusMessage.value = "فشل تصدير JSON: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun shareDatabaseJson(compressed: Boolean = true) {
        if (!requireAdminSession("مشاركة JSON")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.writeFullJsonToCacheFile(compressed = compressed)
                .onSuccess { file ->
                    val mime = if (file.name.endsWith(".gz", ignoreCase = true)) {
                        "application/gzip"
                    } else {
                        "application/json"
                    }
                    _shareableFile.value = ShareableExportFile(file, mime)
                }
                .onFailure {
                    _statusMessage.value = "فشل تجهيز ملف JSON: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun inspectJsonFile(uri: Uri) {
        if (!requireAdminSession("فحص ملف JSON")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.inspectJsonUri(uri)
                .onSuccess { bundle -> _inspectedJsonBundle.value = bundle }
                .onFailure { _statusMessage.value = "ملف JSON غير صالح: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun confirmJsonImport(mode: JsonRestoreMode) {
        if (!requireAdminSession("استيراد JSON")) return
        val bundle = _inspectedJsonBundle.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.importDatabaseJson(bundle, mode)
                .onSuccess { summary ->
                    _inspectedJsonBundle.value = null
                    _statusMessage.value = "تم استيراد ${summary.totalRecordsImported} سجل بنجاح (${mode.labelAr}) مع حفظ نسخة أمان: ${summary.safetyBackupFileName}"
                }
                .onFailure {
                    _statusMessage.value = "فشل استيراد JSON: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }
}
