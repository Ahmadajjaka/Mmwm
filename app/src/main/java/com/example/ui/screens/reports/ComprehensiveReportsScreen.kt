package com.example.ui.screens.reports

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.KpiDrillDownDetail
import com.example.domain.model.ReportPeriodMode
import com.example.ui.components.FormattedSalesInvoiceDialog
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.ComprehensiveReportsViewModel
import com.example.ui.viewmodel.PurchaseInvoiceModalData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComprehensiveReportsScreen(
    viewModel: ComprehensiveReportsViewModel,
    onNavigateBack: () -> Unit,
    onOpenAiAdvisor: () -> Unit = {}
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drillDown by viewModel.drillDownDetail.collectAsStateWithLifecycle()
    val saleModal by viewModel.saleModalData.collectAsStateWithLifecycle()
    val purchaseModal by viewModel.purchaseModalData.collectAsStateWithLifecycle()
    val sessionDetails by viewModel.selectedSessionItems.collectAsStateWithLifecycle()
    val archiveModal by viewModel.selectedArchiveReport.collectAsStateWithLifecycle()
    val advisorMessages by viewModel.advisorMessages.collectAsStateWithLifecycle()
    val isAdvisorThinking by viewModel.isAdvisorThinking.collectAsStateWithLifecycle()
    val advisorRuntime by viewModel.advisorRuntimeState.collectAsStateWithLifecycle()
    val advisorDownloadedCount by viewModel.advisorDownloadedModelsCount.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val shareableFile by viewModel.shareableFile.collectAsStateWithLifecycle()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showCustomRangePicker by remember { mutableStateOf(false) }
    var showStocktakeConfirmModal by remember { mutableStateOf(false) }
    var advisorInput by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    val excelSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) viewModel.exportCurrentReportExcelToUri(uri)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(shareableFile) {
        val share = shareableFile ?: return@LaunchedEffect
        val launched = runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", share.file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = share.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "مشاركة الملف"))
            true
        }.getOrDefault(false)
        if (!launched) {
            snackbarHostState.showSnackbar("تعذر فتح نافذة مشاركة الملف")
        }
        viewModel.clearShareableFile()
    }

    val tabs = listOf(
        "ملخص المبيعات (14)",
        "المبيعات",
        "المشتريات",
        "الأرباح الحقيقية",
        "أين ذهبت الأموال؟",
        "التدفق النقدي",
        "الجرد الشامل",
        "رأس المال والميزانية",
        "الرسوم البيانية (8)",
        "المستشار الذكي",
        "الأرشيف الشهري",
        "أداء الموظفين"
    )

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = ext.darkCanvasStart,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "ملخص المبيعات والتقارير",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                        Text(
                            "نظرة شاملة على الأداء المالي والمبيعات",
                            fontSize = 10.5.sp,
                            color = Color(0xFFB3C0EB)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("comprehensive_reports_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.exportCurrentReportPdf(context, printDirect = false) },
                        modifier = Modifier.testTag("reports_export_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "تصدير PDF", tint = Color.White)
                    }
                    IconButton(
                        onClick = { viewModel.exportCurrentReportPdf(context, printDirect = true) },
                        modifier = Modifier.testTag("reports_print_a4_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "طباعة A4", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            excelSaveLauncher.launch("MAMO_Financial_Report_${System.currentTimeMillis()}.xlsx")
                        },
                        modifier = Modifier.testTag("reports_export_excel_btn")
                    ) {
                        Icon(Icons.Filled.TableView, contentDescription = "تصدير Excel", tint = VibrantEmerald)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ext.darkCanvasStart)
            )
        }
    ) { padding ->
        if (!state.canViewReports && !state.canViewProfits && !state.isAdmin) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                ReportSummaryCard(title = "صلاحية غير متوفرة") {
                    Text("عرض التقارير المالية الشاملة متاح للمدير أو العمال المخوّلين فقط.")
                }
            }
            return@Scaffold
        }

        val report = state.report
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
                .padding(padding)
        ) {
            // Period Switcher Bar (Dark Petrol Pill Card)
            Surface(
                color = ext.darkElevated,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ext.darkBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReportPeriodMode.entries.forEach { mode ->
                            val selected = state.periodMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (mode == ReportPeriodMode.CUSTOM) showCustomRangePicker = true
                                    else viewModel.setPeriodMode(mode)
                                },
                                label = {
                                    Text(
                                        mode.labelAr,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ext.darkCanvasStart,
                                    labelColor = Color(0xFFB7E4D3),
                                    selectedContainerColor = DeepEmeraldAction,
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ext.darkBorder,
                                    selectedBorderColor = VibrantEmerald
                                ),
                                modifier = Modifier.testTag("period_mode_${mode.name}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.periodMode == ReportPeriodMode.MONTHLY) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.shiftMonth(-1) },
                                    modifier = Modifier.testTag("prev_month_btn")
                                ) {
                                    Icon(Icons.Filled.ChevronRight, contentDescription = "الشهر السابق", tint = Color.White)
                                }
                                Text(
                                    text = "${ComprehensiveFinancialEngine.arabicMonthName(state.selectedMonthZeroBased)} ${state.selectedYear}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    color = Color.White
                                )
                                IconButton(
                                    onClick = { viewModel.shiftMonth(1) },
                                    modifier = Modifier.testTag("next_month_btn")
                                ) {
                                    Icon(Icons.Filled.ChevronLeft, contentDescription = "الشهر التالي", tint = Color.White)
                                }
                            }
                        } else if (state.periodMode == ReportPeriodMode.YEARLY) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.shiftYear(-1) },
                                    modifier = Modifier.testTag("prev_year_btn")
                                ) {
                                    Icon(Icons.Filled.ChevronRight, contentDescription = "السنة السابقة", tint = Color.White)
                                }
                                Text(
                                    text = NumberFormatter.formatNumber(state.selectedYear.toDouble(), 0, state.preferences.digitStyle),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                                IconButton(
                                    onClick = { viewModel.shiftYear(1) },
                                    modifier = Modifier.testTag("next_year_btn")
                                ) {
                                    Icon(Icons.Filled.ChevronLeft, contentDescription = "السنة التالية", tint = Color.White)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { showCustomRangePicker = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, ext.darkBorder)
                            ) {
                                Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp), tint = VibrantEmerald)
                                Spacer(Modifier.width(4.dp))
                                Text(report?.dateRangeLabel ?: "تحديد الفترة", fontSize = 11.5.sp, color = Color.White)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { viewModel.shareCurrentReportExcel() },
                                modifier = Modifier.testTag("reports_share_excel_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "مشاركة Excel", tint = Color(0xFFB7E4D3))
                            }
                            IconButton(
                                onClick = { viewModel.saveCurrentReportToArchive() },
                                modifier = Modifier.testTag("reports_quick_archive_btn")
                            ) {
                                Icon(Icons.Filled.Archive, contentDescription = "أرشفة التقرير", tint = VibrantEmerald)
                            }
                        }
                    }
                }
            }

            // 12 Tabs Selector
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 10.dp,
                containerColor = Color.Transparent,
                contentColor = Color.White,
                indicator = { tabPositions ->
                    if (selectedTabIndex in tabPositions.indices) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                            height = 3.dp,
                            color = VibrantEmerald
                        )
                    }
                },
                divider = { HorizontalDivider(color = ext.darkBorder.copy(alpha = 0.6f)) }
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = selectedTabIndex == idx
                    Tab(
                        selected = selected,
                        onClick = { selectedTabIndex = idx },
                        text = {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) Color.White else Color(0xFFB3C0EB)
                            )
                        },
                        modifier = Modifier.testTag("reports_tab_$idx")
                    )
                }
            }

            if (report == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = VibrantEmerald)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedTabIndex) {
                        6 -> warehouseStocktakeItems(
                            report = report,
                            rows = state.stocktakeRows,
                            filteredCount = state.filteredStocktakeCount,
                            hasMoreRows = state.hasMoreStocktakeRows,
                            sessions = state.stocktakeSessions,
                            activeFilter = state.stocktakeFilter,
                            query = state.stocktakeQuery,
                            digitStyle = state.preferences.digitStyle,
                            canViewCostPrice = state.canViewCostPrice || state.isAdmin,
                            onFilterChange = { viewModel.setStocktakeFilter(it) },
                            onQueryChange = { viewModel.setStocktakeQuery(it) },
                            onCountChange = { id, txt -> viewModel.updateStocktakeCount(id, txt) },
                            onUnitChange = { id, u -> viewModel.updateStocktakeUnit(id, u) },
                            onResetInputs = { viewModel.resetStocktakeInputs() },
                            onRequestFinishStocktake = { showStocktakeConfirmModal = true },
                            onLoadMoreRows = { viewModel.loadMoreStocktakeRows() },
                            onOpenSessionDetails = { viewModel.openStocktakeSessionDetails(it) }
                        )
                        9 -> localSmartAdvisorItems(
                            report = report,
                            messages = advisorMessages,
                            isAdvisorThinking = isAdvisorThinking,
                            input = advisorInput,
                            onInputChange = { advisorInput = it },
                            onSendQuestion = { viewModel.sendAdvisorQuestion(it) },
                            activeModelName = advisorRuntime.activeModelName,
                            downloadedModelsCount = advisorDownloadedCount,
                            streamingText = advisorRuntime.streamingText,
                            isGeneratingLlm = advisorRuntime.isGenerating,
                            onStopGeneration = { viewModel.stopAdvisorGeneration() },
                            onOpenModelManager = onOpenAiAdvisor
                        )
                        else -> item(key = "tab_content_$selectedTabIndex") {
                            when (selectedTabIndex) {
                                0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    ExecutiveKpiDashboardSection(
                                        report = report,
                                        digitStyle = state.preferences.digitStyle,
                                        canViewProfits = state.canViewProfits || state.isAdmin,
                                        canViewCostPrice = state.canViewCostPrice || state.isAdmin,
                                        onKpiClick = { viewModel.openKpiDrillDown(it) },
                                        salesInvoices = state.periodSalesInvoices,
                                        onOpenSaleInvoice = { viewModel.openSaleInvoiceDetails(it) },
                                        onOpenSalesTab = { selectedTabIndex = 1 }
                                    )
                                    state.monthOverMonth?.let { mom ->
                                        MonthOverMonthComparisonCard(
                                            comparison = mom,
                                            digitStyle = state.preferences.digitStyle,
                                            canViewProfits = state.canViewProfits || state.isAdmin
                                        )
                                    }
                                    DebtAgingReportCard(
                                        summary = state.debtAging,
                                        digitStyle = state.preferences.digitStyle,
                                        storeName = state.preferences.storeName,
                                        storePhone = state.preferences.storePhone
                                    )
                                    TopSuppliersSummaryCard(
                                        suppliers = state.topSuppliers,
                                        digitStyle = state.preferences.digitStyle
                                    )
                                }
                                1 -> SalesReportSection(
                                    report = report,
                                    salesInvoices = state.periodSalesInvoices,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewProfits = state.canViewProfits || state.isAdmin,
                                    onOpenSaleInvoice = { viewModel.openSaleInvoiceDetails(it) }
                                )
                                2 -> PurchasesReportSection(
                                    report = report,
                                    purchaseInvoices = state.periodPurchaseInvoices,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewCostPrice = state.canViewCostPrice || state.isAdmin,
                                    onOpenPurchaseInvoice = { viewModel.openPurchaseInvoiceDetails(it) }
                                )
                                3 -> TrueProfitAccountingSection(
                                    report = report,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewProfits = state.canViewProfits || state.isAdmin,
                                    canViewCostPrice = state.canViewCostPrice || state.isAdmin
                                )
                                4 -> WhereMoneyWentSection(
                                    report = report,
                                    digitStyle = state.preferences.digitStyle
                                )
                                5 -> CashFlowStatementSection(
                                    report = report,
                                    digitStyle = state.preferences.digitStyle
                                )
                                7 -> CapitalAndBalanceSheetSection(
                                    report = report,
                                    otherAssets = state.otherAssets,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewCostPrice = state.canViewCostPrice || state.isAdmin,
                                    isAdmin = state.isAdmin,
                                    onAddOtherAsset = { name, type, amt, cur, note -> viewModel.addOtherAsset(name, type, amt, cur, note) },
                                    onDeleteOtherAsset = { viewModel.deleteOtherAsset(it) }
                                )
                                8 -> ComprehensiveChartsSection(
                                    report = report,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewProfits = state.canViewProfits || state.isAdmin,
                                    canViewCostPrice = state.canViewCostPrice || state.isAdmin
                                )
                                10 -> MonthlyArchivesSection(
                                    archives = state.archives,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewProfits = state.canViewProfits || state.isAdmin,
                                    isAdmin = state.isAdmin,
                                    onSaveArchive = { viewModel.saveCurrentReportToArchive() },
                                    onOpenArchive = { viewModel.openArchivedReport(it) },
                                    onDeleteArchive = { viewModel.deleteArchive(it) }
                                )
                                11 -> EmployeePerformanceReportSection(
                                    report = report,
                                    digitStyle = state.preferences.digitStyle,
                                    canViewProfits = state.canViewProfits || state.isAdmin
                                )
                            }
                        }
                    }
                    item(key = "reports_bottom_spacer") {
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showStocktakeConfirmModal && state.report != null) {
        StocktakeConfirmDialog(
            report = state.report!!,
            rows = state.stocktakeRows,
            digitStyle = state.preferences.digitStyle,
            isAdmin = state.isAdmin,
            onConfirmSave = { title, reconcile, note ->
                viewModel.saveStocktakeSession(title, reconcile, note)
            },
            onDismiss = { showStocktakeConfirmModal = false }
        )
    }

    // Custom Date Range Picker Dialog
    if (showCustomRangePicker) {
        val pickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCustomRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = pickerState.selectedStartDateMillis
                        val e = pickerState.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            viewModel.setCustomDateRange(s, e)
                        }
                        showCustomRangePicker = false
                    }
                ) { Text("تطبيق الفترة") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangePicker = false }) { Text("إلغاء") }
            }
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.weight(1f))
        }
    }

    // KPI Drill-Down Dialog (with invoice click-through)
    drillDown?.let { detail ->
        KpiDrillDownDialog(
            detail = detail,
            digitStyle = state.preferences.digitStyle,
            onRowClick = { row ->
                when (row.targetType) {
                    "SALE_INVOICE", "RETURN" -> if (row.targetId.isNotBlank()) viewModel.openSaleInvoiceDetails(row.targetId)
                    "PURCHASE_INVOICE" -> if (row.targetId.isNotBlank()) viewModel.openPurchaseInvoiceDetails(row.targetId)
                }
            },
            onDismiss = { viewModel.clearDrillDown() }
        )
    }

    // Official Sales Invoice Viewer Dialog
    saleModal?.let { modal ->
        FormattedSalesInvoiceDialog(
            invoice = modal.invoice,
            items = modal.items,
            prefs = state.preferences,
            customerPhone = modal.customerPhone,
            customerAddress = modal.customerAddress,
            onPrintThermal = {},
            onPrintA4 = { viewModel.printSaleA4(context, modal) },
            onSharePdf = { viewModel.shareSalePdf(modal) },
            onDismiss = { viewModel.clearSaleModal() }
        )
    }

    // Purchase Invoice Detail Dialog
    purchaseModal?.let { modal ->
        PurchaseInvoiceDetailDialog(
            modal = modal,
            digitStyle = state.preferences.digitStyle,
            onSharePdf = { viewModel.sharePurchasePdf(modal) },
            onDismiss = { viewModel.clearPurchaseModal() }
        )
    }

    // Past Stocktake Session Dialog
    sessionDetails?.let { (sess, items) ->
        StocktakeSessionDetailDialog(
            session = sess,
            items = items,
            digitStyle = state.preferences.digitStyle,
            onDismiss = { viewModel.clearSessionDetails() }
        )
    }

    // Official Invoice-Styled Archive Viewer Dialog
    archiveModal?.let { (arch, parsed) ->
        OfficialArchivedReportViewerDialog(
            archive = arch,
            parsedReport = parsed,
            prefs = state.preferences,
            canViewProfits = state.canViewProfits || state.isAdmin,
            canViewCostPrice = state.canViewCostPrice || state.isAdmin,
            onExportPdf = { viewModel.exportOrPrintArchivedReport(context, arch, printDirect = false) },
            onPrintA4 = { viewModel.exportOrPrintArchivedReport(context, arch, printDirect = true) },
            onDismiss = { viewModel.clearArchiveModal() }
        )
    }
}

@Composable
private fun KpiDrillDownDialog(
    detail: KpiDrillDownDetail,
    digitStyle: DigitStyle,
    onRowClick: (com.example.domain.model.KpiDrillDownRow) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMamoColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(detail.titleAr, fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                Text(
                    NumberFormatter.formatDualCurrencyExact(detail.summaryUsd, detail.summarySyp, digitStyle),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = ExecutiveGold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Text(detail.formulaNote, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
                }
                if (detail.rows.isEmpty()) {
                    Text("لا توجد عمليات مسجلة ضمن هذا المؤشر خلال الفترة.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    detail.rows.forEach { row ->
                        val clickable = row.targetId.isNotBlank() && row.targetType in setOf("SALE_INVOICE", "PURCHASE_INVOICE", "RETURN")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .then(if (clickable) Modifier.clickable { onRowClick(row) } else Modifier)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    if (row.subtitle.isNotBlank()) {
                                        Text(row.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        "${row.dateLabel}${if (clickable) " • اضغط لفتح الفاتورة" else ""}",
                                        fontSize = 10.sp,
                                        color = if (clickable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    NumberFormatter.formatCurrency(row.amountUsd, CurrencyCode.USD, digitStyle),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp,
                                    color = if (row.amountUsd < 0) colors.loss else colors.profit
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
private fun PurchaseInvoiceDetailDialog(
    modal: PurchaseInvoiceModalData,
    digitStyle: DigitStyle,
    onSharePdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val inv = modal.invoice
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فاتورة شراء #${inv.invoiceNumber} — ${inv.supplierName}", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("التاريخ: ${NumberFormatter.formatDateTime(inv.createdAt, digitStyle)}", fontSize = 12.sp)
                Text("الإجمالي: ${NumberFormatter.formatDualCurrency(inv.totalUsd, inv.exchangeRateAtCreation, digitStyle)}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text("المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD, digitStyle)} | المتبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, digitStyle)}", fontSize = 12.sp)
                HorizontalDivider()
                modal.items.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.productName, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            Text("${NumberFormatter.formatNumber(item.quantity, 2, digitStyle)} ${item.unitName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(NumberFormatter.formatCurrency(item.lineTotalUsd, CurrencyCode.USD, digitStyle), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        },
        confirmButton = {
            Button(onClick = onSharePdf) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("تصدير PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
