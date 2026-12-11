package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.SpreadsheetEngine
import com.example.data.backup.BackupManager
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.domain.model.AnalyzedImportRow
import com.example.domain.model.BulkImportExecutionReport
import com.example.domain.model.BulkImportField
import com.example.domain.model.BulkImportMode
import com.example.domain.model.BulkImportPreviewFilter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DuplicateHandlingAction
import com.example.domain.model.ImportRowStatus
import com.example.domain.model.RawSpreadsheetTable
import com.example.domain.model.UserRole
import com.example.workers.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BulkImportUiState(
    val isLoadingFile: Boolean = false,
    val isImporting: Boolean = false,
    val progressProcessed: Int = 0,
    val progressTotal: Int = 0,
    val rawTable: RawSpreadsheetTable? = null,
    val columnMapping: Map<BulkImportField, Int?> = emptyMap(),
    val analyzedRows: List<AnalyzedImportRow> = emptyList(),
    val importMode: BulkImportMode = BulkImportMode.ADD_NEW,
    val defaultDuplicateAction: DuplicateHandlingAction = DuplicateHandlingAction.SKIP,
    val approveQuantityUpdateOnPriceUpdate: Boolean = false,
    val defaultCurrency: CurrencyCode = CurrencyCode.USD,
    val selectedFilter: BulkImportPreviewFilter = BulkImportPreviewFilter.ALL,
    val report: BulkImportExecutionReport? = null,
    val statusMessage: String? = null
) {
    val totalCount: Int get() = analyzedRows.size
    val validCount: Int get() = analyzedRows.count { it.status == ImportRowStatus.VALID }
    val duplicateCount: Int get() = analyzedRows.count { it.status == ImportRowStatus.DUPLICATE }
    val errorCount: Int get() = analyzedRows.count { it.status == ImportRowStatus.ERROR }

    val filteredRows: List<AnalyzedImportRow>
        get() = when (selectedFilter) {
            BulkImportPreviewFilter.ALL -> analyzedRows
            BulkImportPreviewFilter.VALID -> analyzedRows.filter { it.status == ImportRowStatus.VALID }
            BulkImportPreviewFilter.DUPLICATE -> analyzedRows.filter { it.status == ImportRowStatus.DUPLICATE }
            BulkImportPreviewFilter.ERROR -> analyzedRows.filter { it.status == ImportRowStatus.ERROR }
        }
}

@HiltViewModel
class BulkImportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val inventoryRepository: InventoryRepository,
    private val authRepository: AuthRepository,
    private val backupManager: BackupManager,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BulkImportUiState())
    val uiState: StateFlow<BulkImportUiState> = _uiState.asStateFlow()

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun resetWizard() {
        _uiState.value = BulkImportUiState()
    }

    private fun requireBulkImportSession(): com.example.data.repository.ActiveSession? {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canEditPrices)) {
            _uiState.update {
                it.copy(statusMessage = "استيراد وتعديل الأصناف محصور بالمدير أو المخوّلين فقط")
            }
            return null
        }
        return session
    }

    fun loadSpreadsheetUri(uri: Uri) {
        if (requireBulkImportSession() == null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingFile = true,
                    report = null,
                    statusMessage = null
                )
            }
            runCatching {
                val table = withContext(Dispatchers.IO) {
                    SpreadsheetEngine.readSpreadsheet(context, uri)
                }
                val autoMapping = SpreadsheetEngine.autoDetectColumnMapping(table.headers)
                val analyzed = inventoryRepository.analyzeBulkImportTable(
                    table = table,
                    columnMapping = autoMapping,
                    defaultCurrency = _uiState.value.defaultCurrency
                )
                Triple(table, autoMapping, analyzed)
            }.onSuccess { (table, autoMapping, analyzed) ->
                _uiState.update {
                    it.copy(
                        isLoadingFile = false,
                        rawTable = table,
                        columnMapping = autoMapping,
                        analyzedRows = analyzed,
                        selectedFilter = BulkImportPreviewFilter.ALL,
                        statusMessage = "تمت قراءة ${table.rows.size} صفاً من «${table.fileName}» (${table.format})"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingFile = false,
                        statusMessage = "تعذر قراءة الملف: ${err.localizedMessage ?: "صيغة غير مدعومة"}"
                    )
                }
            }
        }
    }

    fun loadSpreadsheetTableForPreview(table: RawSpreadsheetTable) {
        if (requireBulkImportSession() == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFile = true, report = null) }
            val autoMapping = SpreadsheetEngine.autoDetectColumnMapping(table.headers)
            val analyzed = inventoryRepository.analyzeBulkImportTable(
                table = table,
                columnMapping = autoMapping,
                defaultCurrency = _uiState.value.defaultCurrency
            )
            _uiState.update {
                it.copy(
                    isLoadingFile = false,
                    rawTable = table,
                    columnMapping = autoMapping,
                    analyzedRows = analyzed
                )
            }
        }
    }

    fun updateColumnMapping(field: BulkImportField, columnIndex: Int?) {
        if (requireBulkImportSession() == null) return
        val current = _uiState.value
        val table = current.rawTable ?: return
        val updatedMapping = current.columnMapping.toMutableMap().apply {
            this[field] = columnIndex
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFile = true, columnMapping = updatedMapping) }
            val reanalyzed = inventoryRepository.analyzeBulkImportTable(
                table = table,
                columnMapping = updatedMapping,
                defaultCurrency = _uiState.value.defaultCurrency
            )
            _uiState.update {
                it.copy(
                    isLoadingFile = false,
                    analyzedRows = reanalyzed
                )
            }
        }
    }

    fun setImportMode(mode: BulkImportMode) {
        val recommendedDupAction = when (mode) {
            BulkImportMode.UPDATE_EXISTING -> DuplicateHandlingAction.UPDATE
            BulkImportMode.ADD_NEW, BulkImportMode.FULL_REPLACE -> DuplicateHandlingAction.SKIP
        }
        _uiState.update {
            it.copy(
                importMode = mode,
                defaultDuplicateAction = recommendedDupAction
            )
        }
    }

    fun setDefaultDuplicateAction(action: DuplicateHandlingAction) {
        _uiState.update { it.copy(defaultDuplicateAction = action) }
    }

    fun setRowDuplicateAction(rowNumber: Int, action: DuplicateHandlingAction) {
        _uiState.update { state ->
            state.copy(
                analyzedRows = state.analyzedRows.map { row ->
                    if (row.rowNumber == rowNumber) row.copy(duplicateActionOverride = action) else row
                }
            )
        }
    }

    fun setApproveQuantityUpdate(approved: Boolean) {
        _uiState.update { it.copy(approveQuantityUpdateOnPriceUpdate = approved) }
    }

    fun setDefaultCurrency(currency: CurrencyCode) {
        val current = _uiState.value
        val table = current.rawTable
        if (table == null) {
            _uiState.update { it.copy(defaultCurrency = currency) }
            return
        }
        viewModelScope.launch {
            val reanalyzed = inventoryRepository.analyzeBulkImportTable(
                table = table,
                columnMapping = current.columnMapping,
                defaultCurrency = currency
            )
            _uiState.update {
                it.copy(
                    defaultCurrency = currency,
                    analyzedRows = reanalyzed
                )
            }
        }
    }

    fun setFilter(filter: BulkImportPreviewFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun executeImport() {
        val session = requireBulkImportSession() ?: return
        val state = _uiState.value
        if (state.isImporting || state.analyzedRows.isEmpty()) return

        viewModelScope.launch {
            val user = session.user
            val userId = user.id
            val userName = user.name

            _uiState.update {
                it.copy(
                    isImporting = true,
                    progressProcessed = 0,
                    progressTotal = state.analyzedRows.size,
                    statusMessage = null
                )
            }

            val prefsSnapshot = preferencesRepository.preferences.first()
            val shouldSyncCloud = prefsSnapshot.firebaseCloudEnabled && backupManager.isCloudEnabledAndLinked()
            var cloudQueued = false
            val result = inventoryRepository.executeBulkImport(
                analyzedRows = state.analyzedRows,
                importMode = state.importMode,
                defaultDuplicateAction = state.defaultDuplicateAction,
                approveQuantityUpdateOnPriceUpdate = state.approveQuantityUpdateOnPriceUpdate,
                defaultCurrency = state.defaultCurrency,
                userId = userId,
                userName = userName,
                preImportSafetyBackup = {
                    backupManager.createLocalBackup(
                        backupType = "PRE_IMPORT",
                        createdBy = userName
                    )
                },
                onProgress = { processed, total ->
                    _uiState.update {
                        it.copy(progressProcessed = processed, progressTotal = total)
                    }
                },
                onAfterCommitCloudSync = {
                    if (shouldSyncCloud) {
                        WorkScheduler.triggerImmediateCloudBackup(context)
                        cloudQueued = true
                    }
                }
            )

            result.onSuccess { report ->
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        progressProcessed = report.totalProcessed,
                        progressTotal = report.totalProcessed,
                        report = report.copy(cloudSyncQueued = cloudQueued),
                        statusMessage = "اكتمل الاستيراد بنجاح: أضيف ${report.addedCount}، حُدث ${report.updatedCount}، تُجاوز ${report.skippedCount}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        statusMessage = "تم التراجع عن الاستيراد بأمان: ${err.localizedMessage ?: "خطأ غير متوقع"}"
                    )
                }
            }
        }
    }

    fun exportOfficialTemplate(uri: Uri, isXlsx: Boolean) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        if (isXlsx) SpreadsheetEngine.writeOfficialTemplateXlsx(out)
                        else SpreadsheetEngine.writeOfficialTemplateCsv(out)
                    } ?: error("تعذر الكتابة إلى المسار المختار")
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(statusMessage = "تم حفظ قالب ${if (isXlsx) "Excel (.xlsx)" else "CSV"} الرسمي بنجاح ✓")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = "تعذر حفظ القالب: ${err.localizedMessage}")
                }
            }
        }
    }

    fun exportErrorsReport(uri: Uri, isXlsx: Boolean) {
        val failed = _uiState.value.report?.failedRows
            ?: _uiState.value.analyzedRows.filter { it.status == ImportRowStatus.ERROR }
        if (failed.isEmpty()) return

        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        if (isXlsx) SpreadsheetEngine.writeErrorsReportXlsx(out, failed)
                        else SpreadsheetEngine.writeErrorsReportCsv(out, failed)
                    } ?: error("تعذر الكتابة إلى ملف الأخطاء")
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(statusMessage = "تم تصدير ملف الأخطاء (${failed.size} سجل) بصيغة ${if (isXlsx) "Excel" else "CSV"} بنجاح ✓")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = "تعذر تصدير الأخطاء: ${err.localizedMessage}")
                }
            }
        }
    }
}
