package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.AppSigningFingerprints
import com.example.core.security.AppSigningInfoHelper
import com.example.data.backup.InvoicesOnlyImportMode
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonExportScope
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
 * in BackupAndRestoreScreen & InvoicesScreen so ComprehensiveReportsViewModel isn't instantiated on app start.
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

    private val _inspectedInvoicesBundle = MutableStateFlow<JsonPortableDatabaseBundle?>(null)
    val inspectedInvoicesBundle: StateFlow<JsonPortableDatabaseBundle?> = _inspectedInvoicesBundle.asStateFlow()

    val appSigningFingerprints: AppSigningFingerprints by lazy {
        AppSigningInfoHelper.readCurrentAppSigningFingerprints(context)
    }

    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearShareableFile() { _shareableFile.value = null }
    fun clearInspectedJsonBundle() { _inspectedJsonBundle.value = null }
    fun clearInspectedInvoicesBundle() { _inspectedInvoicesBundle.value = null }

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

    fun exportInvoicesOnlyJsonToSaf(uri: Uri) {
        if (!requireAdminSession("تصدير الفواتير فقط")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.writeInvoicesOnlyJsonToSafUri(uri)
                .onSuccess { bytes ->
                    _statusMessage.value = "تم تصدير الفواتير بشكل شامل بنجاح (${(bytes / 1024).coerceAtLeast(1)} KB) ✓"
                }
                .onFailure {
                    _statusMessage.value = "فشل تصدير الفواتير: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun shareInvoicesOnlyJson(compressed: Boolean = false) {
        if (!requireAdminSession("مشاركة الفواتير فقط")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.writeInvoicesOnlyJsonToCacheFile(compressed = compressed)
                .onSuccess { file ->
                    val mime = if (file.name.endsWith(".gz", ignoreCase = true)) {
                        "application/gzip"
                    } else {
                        "application/json"
                    }
                    _shareableFile.value = ShareableExportFile(file, mime)
                }
                .onFailure {
                    _statusMessage.value = "فشل تجهيز ملف الفواتير: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun exportCatalogOnlyJsonToSaf(uri: Uri) {
        if (!requireAdminSession("تصدير التصنيفات والأصناف")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.writeCatalogOnlyJsonToSafUri(uri)
                .onSuccess { bytes ->
                    _statusMessage.value = "تم تصدير التصنيفات والأصناف فقط بنجاح (${(bytes / 1024).coerceAtLeast(1)} KB) ✓"
                }
                .onFailure {
                    _statusMessage.value = "فشل تصدير التصنيفات والأصناف: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun shareCatalogOnlyJson(compressed: Boolean = false) {
        if (!requireAdminSession("مشاركة التصنيفات والأصناف")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.writeCatalogOnlyJsonToCacheFile(compressed = compressed)
                .onSuccess { file ->
                    val mime = if (file.name.endsWith(".gz", ignoreCase = true)) {
                        "application/gzip"
                    } else {
                        "application/json"
                    }
                    _shareableFile.value = ShareableExportFile(file, mime)
                }
                .onFailure {
                    _statusMessage.value = "فشل تجهيز ملف التصنيفات والأصناف: ${it.localizedMessage}"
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

    fun inspectInvoicesOnlyFile(uri: Uri) {
        if (!requireAdminSession("استيراد فواتير فقط")) return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.inspectJsonUri(uri)
                .onSuccess { bundle ->
                    when {
                        bundle.resolvedScope() == JsonExportScope.CATEGORIES_AND_PRODUCTS -> {
                            _statusMessage.value = "هذا الملف مخصص للتصنيفات والأصناف فقط ولا يحتوي على فواتير"
                        }
                        bundle.salesInvoices.isEmpty() && bundle.purchaseInvoices.isEmpty() && bundle.returns.isEmpty() -> {
                            _statusMessage.value = "ملف الفواتير المختار فارغ ولا يحتوي على أي فواتير"
                        }
                        else -> {
                            _inspectedInvoicesBundle.value = bundle
                        }
                    }
                }
                .onFailure { _statusMessage.value = "ملف الفواتير غير صالح: ${it.localizedMessage}" }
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

    fun confirmInvoicesOnlyImport(mode: InvoicesOnlyImportMode) {
        if (!requireAdminSession("استيراد فواتير فقط")) return
        val bundle = _inspectedInvoicesBundle.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            jsonPortabilityManager.importInvoicesOnlyJson(bundle, mode)
                .onSuccess { summary ->
                    _inspectedInvoicesBundle.value = null
                    val skippedNote = if (summary.skippedDuplicatesCount > 0) " • تم تخطي ${summary.skippedDuplicatesCount} مكررة" else ""
                    _statusMessage.value =
                        "تم استيراد ${summary.totalImportedInvoices} فاتورة (${summary.importedItemsCount} بند، ${summary.importedDebtsCount} دين، ${summary.importedPaymentsCount} دفعة)$skippedNote ✓"
                }
                .onFailure {
                    _statusMessage.value = "فشل استيراد الفواتير: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }
}
