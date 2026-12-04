package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PublishedWithChanges
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.AnalyzedImportRow
import com.example.domain.model.BulkImportField
import com.example.domain.model.BulkImportMode
import com.example.domain.model.BulkImportPreviewFilter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DuplicateHandlingAction
import com.example.domain.model.ImportRowStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.BulkImportUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkImportScreen(
    uiState: BulkImportUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onPickSpreadsheetUri: (Uri) -> Unit,
    onExportTemplate: (Uri, Boolean) -> Unit,
    onExportErrors: (Uri, Boolean) -> Unit,
    onUpdateColumnMapping: (BulkImportField, Int?) -> Unit,
    onSelectImportMode: (BulkImportMode) -> Unit,
    onSelectDefaultDuplicateAction: (DuplicateHandlingAction) -> Unit,
    onSetRowDuplicateAction: (Int, DuplicateHandlingAction) -> Unit,
    onToggleApproveQtyUpdate: (Boolean) -> Unit,
    onSelectDefaultCurrency: (CurrencyCode) -> Unit,
    onSelectFilter: (BulkImportPreviewFilter) -> Unit,
    onExecuteImport: () -> Unit,
    onReset: () -> Unit
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current

    var showColumnMapper by remember { mutableStateOf(false) }
    var showFullReplaceConfirm by remember { mutableStateOf(false) }

    val openSpreadsheetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickSpreadsheetUri(uri)
    }

    val saveXlsxTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) onExportTemplate(uri, true)
    }

    val saveCsvTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportTemplate(uri, false)
    }

    val saveErrorsXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) onExportErrors(uri, true)
    }

    val saveErrorsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportErrors(uri, false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الاستيراد الجماعي للأصناف") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("bulk_import_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("bulk_import_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.isLoadingFile || uiState.isImporting) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val progressFraction = if (uiState.isImporting && uiState.progressTotal > 0) {
                            (uiState.progressProcessed.toFloat() / uiState.progressTotal.toFloat()).coerceIn(0f, 1f)
                        } else null
                        if (progressFraction != null) {
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier.fillMaxWidth().testTag("bulk_import_progress")
                            )
                            Text(
                                "جاري الحفظ داخل SQLite بأمان: ${uiState.progressProcessed} / ${uiState.progressTotal} صنف...",
                                style = MaterialTheme.typography.labelMedium
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("bulk_import_progress"))
                            Text("جاري قراءة وتحليل الملف...", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // 1. Official Templates & File Selection Card
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("القوالب الرسمية واختيار الملف (XLSX / CSV UTF-8)", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "التصنيفات المدعومة: ELE (كهربائية)، SAN (صحية)، BLD (بناء)، GEN (عامة). الوحدات: قطعة، كرتون، سطل، غالون، برميل، شوال، دستة، متر، كيلو، لتر، طقم، علبة أو أي وحدة مخصصة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { saveXlsxTemplateLauncher.launch("MAMO_Products_Template.xlsx") },
                                enabled = !uiState.isImporting,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("bulk_template_xlsx_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("قالب Excel الرسمي", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { saveCsvTemplateLauncher.launch("MAMO_Products_Template.csv") },
                                enabled = !uiState.isImporting,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("bulk_template_csv_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("قالب CSV الرسمي", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Button(
                            onClick = {
                                openSpreadsheetLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/csv",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !uiState.isImporting && !uiState.isLoadingFile,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("bulk_pick_file_btn")
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                uiState.rawTable?.let { "تغيير الملف (${it.fileName})" }
                                    ?: "اختيار ملف Excel (.xlsx) أو CSV (UTF-8)"
                            )
                        }
                    }
                }
            }

            // 2. Post-Import Report Card
            uiState.report?.let { report ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("bulk_import_report_card"),
                        border = BorderStroke(1.5.dp, ext.profit),
                        colors = CardDefaults.cardColors(containerColor = ext.profitContainer.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ext.profit)
                                Spacer(Modifier.width(8.dp))
                                Text("تقرير نتيجة الاستيراد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                StatMiniPill("المضافة: ${report.addedCount}", ext.profitContainer, ext.profit, Modifier.weight(1f))
                                StatMiniPill("المحدثة: ${report.updatedCount}", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                StatMiniPill("المتجاوزة: ${report.skippedCount}", ext.warningContainer, ext.warning, Modifier.weight(1f))
                                StatMiniPill("الفاشلة: ${report.failedCount}", ext.lossContainer, ext.loss, Modifier.weight(1f))
                            }
                            if (report.archivedOldCount > 0 || report.autoCreatedSuppliersCount > 0) {
                                Text(
                                    buildString {
                                        if (report.archivedOldCount > 0) append("تمت أرشفة ${report.archivedOldCount} صنف سابق حفاظاً على الفواتير. ")
                                        if (report.autoCreatedSuppliersCount > 0) append("تم إنشاء ${report.autoCreatedSuppliersCount} مورد جديد وربطه تلقائياً.")
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                "نسخة الأمان التلقائية قبل الاستيراد: ${report.safetyBackupName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (report.cloudSyncQueued) {
                                    "تم الحفظ محلياً وجُدولت المزامنة السحابية الاختيارية عند توفر الإنترنت."
                                } else {
                                    "تم الحفظ محلياً في SQLite بنسبة 100% دون الحاجة للإنترنت."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.profit
                            )

                            if (report.failedRows.isNotEmpty()) {
                                HorizontalDivider()
                                Text(
                                    "تصدير السجلات الفاشلة مع عمود سبب الخطأ:",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { saveErrorsXlsxLauncher.launch("MAMO_Import_Errors.xlsx") },
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                                        modifier = Modifier.weight(1f).testTag("bulk_export_errors_xlsx_btn")
                                    ) {
                                        Text("تصدير الأخطاء Excel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { saveErrorsCsvLauncher.launch("MAMO_Import_Errors.csv") },
                                        modifier = Modifier.weight(1f).testTag("bulk_export_errors_csv_btn")
                                    ) {
                                        Text("تصدير الأخطاء CSV", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            TextButton(
                                onClick = onReset,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("استيراد ملف جديد")
                            }
                        }
                    }
                }
            }

            // 3. Smart & Manual Column Mapping + Import Options (when table is loaded)
            if (uiState.rawTable != null) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("مطابقة الأعمدة الذكية (${uiState.rawTable.headers.size} عمود)", fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = { showColumnMapper = !showColumnMapper },
                                    modifier = Modifier.testTag("bulk_mapping_toggle_btn")
                                ) {
                                    Text(if (showColumnMapper) "إخفاء" else "تعديل يدوي")
                                    Icon(
                                        if (showColumnMapper) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = null
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showColumnMapper) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BulkImportField.entries.forEach { field ->
                                        ColumnMappingDropdown(
                                            field = field,
                                            headers = uiState.rawTable.headers,
                                            selectedIndex = uiState.columnMapping[field],
                                            onSelect = { onUpdateColumnMapping(field, it) }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider()

                            Text("وضع الاستيراد:", fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(BulkImportMode.entries) { mode ->
                                    FilterChip(
                                        selected = uiState.importMode == mode,
                                        onClick = { onSelectImportMode(mode) },
                                        label = { Text(mode.labelAr) },
                                        modifier = Modifier.testTag("bulk_mode_${mode.name}")
                                    )
                                }
                            }
                            Text(
                                uiState.importMode.descriptionAr,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.importMode == BulkImportMode.FULL_REPLACE) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (uiState.importMode != BulkImportMode.FULL_REPLACE) {
                                Text("معالجة الأصناف المكررة افتراضياً:", fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(DuplicateHandlingAction.entries) { action ->
                                        FilterChip(
                                            selected = uiState.defaultDuplicateAction == action,
                                            onClick = { onSelectDefaultDuplicateAction(action) },
                                            label = { Text(action.labelAr) },
                                            modifier = Modifier.testTag("bulk_dup_${action.name}")
                                        )
                                    }
                                }
                                Text(
                                    when (uiState.defaultDuplicateAction) {
                                        DuplicateHandlingAction.SKIP -> "التجاوز: إبقاء الصنف القديم كما هو دون تغيير."
                                        DuplicateHandlingAction.UPDATE -> "التحديث: تحديث الأسعار والبيانات مع حماية الكمية الحالية (إلا إذا وافقت أدناه)."
                                        DuplicateHandlingAction.MERGE -> "الدمج: استبدال الكمية والأسعار بقيم الملف الجديدة."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("عملة الأسعار الافتراضية:", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = uiState.defaultCurrency == CurrencyCode.USD,
                                        onClick = { onSelectDefaultCurrency(CurrencyCode.USD) },
                                        label = { Text("دولار ($)") },
                                        modifier = Modifier.testTag("bulk_curr_USD")
                                    )
                                    FilterChip(
                                        selected = uiState.defaultCurrency == CurrencyCode.SYP,
                                        onClick = { onSelectDefaultCurrency(CurrencyCode.SYP) },
                                        label = { Text("ليرة (ل.س)") },
                                        modifier = Modifier.testTag("bulk_curr_SYP")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("السماح بتعديل الكميات عند تحديث الأسعار", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "معطّل افتراضياً لحماية جرد المخزون الحالي عند تحديث أسعار الأصناف المكررة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = uiState.approveQuantityUpdateOnPriceUpdate,
                                    onCheckedChange = onToggleApproveQtyUpdate,
                                    modifier = Modifier.testTag("bulk_approve_qty_switch")
                                )
                            }
                        }
                    }
                }

                // 4. Preview Summary Counts & Filter Tabs + Execute Button
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "معاينة قبل الحفظ (${uiState.totalCount} سجل)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                StatMiniPill(
                                    text = "الصحيحة: ${uiState.validCount}",
                                    container = ext.profitContainer,
                                    content = ext.profit,
                                    modifier = Modifier.weight(1f).testTag("bulk_stat_valid")
                                )
                                StatMiniPill(
                                    text = "المكررة: ${uiState.duplicateCount}",
                                    container = ext.warningContainer,
                                    content = ext.warning,
                                    modifier = Modifier.weight(1f).testTag("bulk_stat_duplicate")
                                )
                                StatMiniPill(
                                    text = "الخاطئة: ${uiState.errorCount}",
                                    container = ext.lossContainer,
                                    content = ext.loss,
                                    modifier = Modifier.weight(1f).testTag("bulk_stat_error")
                                )
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(BulkImportPreviewFilter.entries) { f ->
                                    val count = when (f) {
                                        BulkImportPreviewFilter.ALL -> uiState.totalCount
                                        BulkImportPreviewFilter.VALID -> uiState.validCount
                                        BulkImportPreviewFilter.DUPLICATE -> uiState.duplicateCount
                                        BulkImportPreviewFilter.ERROR -> uiState.errorCount
                                    }
                                    FilterChip(
                                        selected = uiState.selectedFilter == f,
                                        onClick = { onSelectFilter(f) },
                                        label = { Text("${f.labelAr} ($count)") },
                                        modifier = Modifier.testTag("bulk_filter_${f.name}")
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (uiState.importMode == BulkImportMode.FULL_REPLACE) {
                                        showFullReplaceConfirm = true
                                    } else {
                                        onExecuteImport()
                                    }
                                },
                                enabled = !uiState.isImporting && !uiState.isLoadingFile && uiState.analyzedRows.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (uiState.importMode == BulkImportMode.FULL_REPLACE) ext.loss
                                    else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("bulk_execute_import_btn")
                            ) {
                                Icon(Icons.Filled.PublishedWithChanges, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (uiState.importMode == BulkImportMode.FULL_REPLACE) {
                                        "نسخ احتياطي + استبدال كامل في SQLite"
                                    } else {
                                        "حفظ نسخة أمان وتنفيذ الاستيراد في SQLite"
                                    }
                                )
                            }

                            if (uiState.errorCount > 0) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { saveErrorsXlsxLauncher.launch("MAMO_Preview_Errors.xlsx") },
                                        modifier = Modifier.weight(1f).testTag("bulk_preview_export_errors_xlsx_btn")
                                    ) {
                                        Text("تصدير الأخطاء Excel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { saveErrorsCsvLauncher.launch("MAMO_Preview_Errors.csv") },
                                        modifier = Modifier.weight(1f).testTag("bulk_preview_export_errors_csv_btn")
                                    ) {
                                        Text("تصدير الأخطاء CSV", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Preview Items List (Virtualized by LazyColumn for 5,000+ rows)
                items(
                    items = uiState.filteredRows,
                    key = { "${it.rowNumber}_${it.sku}" }
                ) { row ->
                    AnalyzedImportRowCard(
                        row = row,
                        defaultDuplicateAction = uiState.defaultDuplicateAction,
                        prefs = prefs,
                        showDuplicateControls = uiState.importMode != BulkImportMode.FULL_REPLACE,
                        onSelectDuplicateAction = { act -> onSetRowDuplicateAction(row.rowNumber, act) }
                    )
                }
            }
        }
    }

    if (showFullReplaceConfirm) {
        AlertDialog(
            onDismissRequest = { showFullReplaceConfirm = false },
            modifier = Modifier.testTag("bulk_full_replace_confirm_dialog"),
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.loss) },
            title = { Text("تأكيد وضع الاستبدال الكامل") },
            text = {
                Text("سيتم أولاً حفظ نسخة احتياطية كاملة في SQLite، ثم أرشفة الأصناف القديمة حفاظاً على فواتير المبيعات والمشتريات السابقة، واستبدالها بأصناف الملف الجديدة. هل تريد المتابعة؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFullReplaceConfirm = false
                        onExecuteImport()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("bulk_full_replace_confirm_btn")
                ) {
                    Text("نسخ احتياطي وتنفيذ الاستبدال")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFullReplaceConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnMappingDropdown(
    field: BulkImportField,
    headers: List<String>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = selectedIndex?.let { idx ->
        headers.getOrNull(idx)?.let { "${idx + 1}. $it" }
    } ?: "غير مطابق (تجاهل)"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(if (field.isRequired) "${field.labelAr} *" else field.labelAr) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("غير مطابق (تجاهل)") },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            headers.forEachIndexed { idx, header ->
                DropdownMenuItem(
                    text = { Text("${idx + 1}. $header") },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun AnalyzedImportRowCard(
    row: AnalyzedImportRow,
    defaultDuplicateAction: DuplicateHandlingAction,
    prefs: AppPreferences,
    showDuplicateControls: Boolean,
    onSelectDuplicateAction: (DuplicateHandlingAction) -> Unit
) {
    val ext = LocalMamoColors.current
    val (container, content, label) = when (row.status) {
        ImportRowStatus.VALID -> Triple(ext.profitContainer, ext.profit, "صالح")
        ImportRowStatus.DUPLICATE -> Triple(ext.warningContainer, ext.warning, "مكرر")
        ImportRowStatus.ERROR -> Triple(ext.lossContainer, ext.loss, "خطأ")
    }
    val curr = row.rowCurrency ?: CurrencyCode.USD

    Card(
        modifier = Modifier.fillMaxWidth().testTag("bulk_row_card_${row.rowNumber}"),
        border = BorderStroke(1.dp, content.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "#${row.rowNumber} • ${row.name.ifBlank { "(بدون اسم)" }}",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusPill(label = label, containerColor = container, contentColor = content)
            }

            Text(
                "الرمز: ${row.sku.ifBlank { "تلقائي" }} • التصنيف: ${row.categoryNameDisplay} • الوحدة: ${row.unit} • الكمية: ${NumberFormatter.formatNumber(row.quantity, 0, prefs.digitStyle)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                "شراء: ${NumberFormatter.formatCurrency(row.purchasePrice, curr, prefs.digitStyle)} | مفرق: ${NumberFormatter.formatCurrency(row.retailPrice, curr, prefs.digitStyle)} | جملة: ${NumberFormatter.formatCurrency(row.wholesalePrice, curr, prefs.digitStyle)}",
                style = MaterialTheme.typography.labelMedium
            )

            if (!row.supplierName.isNullOrBlank()) {
                Text(
                    "المورد: ${row.supplierName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (row.status == ImportRowStatus.DUPLICATE) {
                Text(
                    "سبب التكرار: ${row.duplicateReason.labelAr}${row.matchedProductName?.let { " («$it»)" }.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.warning
                )
                if (showDuplicateControls) {
                    val activeAction = row.duplicateActionOverride ?: defaultDuplicateAction
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DuplicateHandlingAction.entries.forEach { act ->
                            FilterChip(
                                selected = activeAction == act,
                                onClick = { onSelectDuplicateAction(act) },
                                label = { Text(act.labelAr) },
                                modifier = Modifier.testTag("row_${row.rowNumber}_dup_${act.name}")
                            )
                        }
                    }
                }
            }

            if (row.status == ImportRowStatus.ERROR && row.errorReasons.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ext.loss, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        row.errorReasons.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.loss
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniPill(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = container,
        modifier = modifier
    ) {
        Text(
            text = text,
            color = content,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
