package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DashboardProfitPeriodPreset
import com.example.domain.model.ProfitAnalyticsRow
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.UserRole
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PeriodProfitReportDialog
import com.example.ui.components.SkeletonLoadingCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WeeklyMonthlyProfitCalculatorCard
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.DailyChartPoint
import com.example.ui.viewmodel.DashboardUiState
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsOverviewScreen(
    uiState: DashboardUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    isBusy: Boolean,
    pdfGenerator: PdfInvoiceGenerator,
    onBack: () -> Unit,
    onRefreshSqlite: () -> Unit = {},
    onLocalBackup: () -> Unit = {},
    onOpenRestoreScreen: () -> Unit = {},
    onExportCsv: (android.net.Uri, List<ProfitAnalyticsRow>) -> Unit = { _, _ -> },
    onSelectProfitPeriod: (DashboardProfitPeriodPreset, String?, String?) -> Unit = { _, _, _ -> },
    onOpenComprehensiveReports: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) {
        onRefreshSqlite()
    }

    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canSeeProfits = session.role == UserRole.ADMIN || session.permissions.canViewProfits
    val canSeeReports = session.role == UserRole.ADMIN || session.permissions.canViewReports

    var periodDialogPreset by remember { mutableStateOf<DashboardProfitPeriodPreset?>(null) }
    var chartMode by remember { mutableIntStateOf(0) }
    var reportTab by remember { mutableIntStateOf(0) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportCsv(uri, uiState.productProfitReport)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ملخص الأداء والمؤشرات") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("analytics_back_btn")) {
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
                .navigationBarsPadding()
                .testTag("analytics_overview_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (canSeeReports || canSeeProfits) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ExecutiveCharcoal,
                        border = BorderStroke(1.2.dp, ExecutiveGold.copy(alpha = 0.7f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenComprehensiveReports)
                            .testTag("analytics_comprehensive_reports_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ExecutiveGold.copy(alpha = 0.18f),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Analytics, contentDescription = null, tint = ExecutiveGold, modifier = Modifier.size(24.dp))
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "التقارير المالية الشاملة والتحليل الشهري",
                                        color = ExecutiveGoldSoft,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = "14 مؤشر تفاعلي • الجرد الفعلي • التدفق النقدي • PDF و Excel",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "فتح", tint = ExecutiveGold)
                        }
                    }
                }
            }

            if (uiState.isLoading) {
                item { SkeletonLoadingCard() }
                item { SkeletonLoadingCard() }
            } else {
                item {
                    val rate = uiState.currentExchangeRate
                    val digits = prefs.digitStyle
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiMetricCard(
                                title = "مبيعات اليوم",
                                primaryValue = NumberFormatter.formatCurrency(uiState.todaySalesUsd, CurrencyCode.USD, digits),
                                secondaryValue = NumberFormatter.formatCurrency(uiState.todaySalesSyp, CurrencyCode.SYP, digits),
                                modifier = Modifier.weight(1f)
                            )
                            if (canSeeProfits) {
                                KpiMetricCard(
                                    title = "الربح النقدي المحقق اليوم",
                                    primaryValue = NumberFormatter.formatCurrency(uiState.todayProfitUsd, CurrencyCode.USD, digits),
                                    secondaryValue = NumberFormatter.formatCurrency(uiState.todayProfitSyp, CurrencyCode.SYP, digits),
                                    trendDeltaUsd = uiState.todayProfitDeltaVsYesterday,
                                    percentBadge = NumberFormatter.formatPercent(uiState.todayProfitPercent, digits),
                                    accentColor = ext.profit,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (canSeeProfits) {
                                KpiMetricCard(
                                    title = "صافي الربح النقدي للشهر",
                                    primaryValue = NumberFormatter.formatCurrency(uiState.monthNetProfitUsd, CurrencyCode.USD, digits),
                                    secondaryValue = NumberFormatter.formatCurrency(uiState.monthNetProfitSyp, CurrencyCode.SYP, digits),
                                    trendDeltaUsd = uiState.monthProfitDeltaVsLastMonth,
                                    percentBadge = NumberFormatter.formatPercent(uiState.monthProfitPercent, digits),
                                    accentColor = if (uiState.monthNetProfitUsd >= 0) ext.profit else ext.loss,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            KpiMetricCard(
                                title = "مصاريف الشهر",
                                primaryValue = NumberFormatter.formatCurrency(uiState.monthExpensesUsd + uiState.monthLossesUsd, CurrencyCode.USD, digits),
                                secondaryValue = "سحوبات: ${NumberFormatter.formatCurrency(uiState.monthWithdrawalsUsd, CurrencyCode.USD, digits)}",
                                accentColor = ext.warning,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiMetricCard(
                                title = "ديون الزبائن لي",
                                primaryValue = NumberFormatter.formatCurrency(uiState.totalReceivablesUsd, CurrencyCode.USD, digits),
                                secondaryValue = NumberFormatter.formatCurrency(
                                    CurrencyConverter.fromUsd(uiState.totalReceivablesUsd, CurrencyCode.SYP, rate),
                                    CurrencyCode.SYP,
                                    digits
                                ),
                                accentColor = ext.warning,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                title = "ديوني للموردين",
                                primaryValue = NumberFormatter.formatCurrency(uiState.totalPayablesUsd, CurrencyCode.USD, digits),
                                secondaryValue = NumberFormatter.formatCurrency(
                                    CurrencyConverter.fromUsd(uiState.totalPayablesUsd, CurrencyCode.SYP, rate),
                                    CurrencyCode.SYP,
                                    digits
                                ),
                                accentColor = ext.loss,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_cash_basis_summary_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "فصل المبيعات النقدية والديون عن الربح المحقق",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "اليوم: نقدي ${NumberFormatter.formatCurrency(uiState.todayCashSalesUsd, CurrencyCode.USD, digits)} • آجل ${NumberFormatter.formatCurrency(uiState.todayCreditSalesUsd, CurrencyCode.USD, digits)} • تحصيل ديون ${NumberFormatter.formatCurrency(uiState.todayDebtCollectionsUsd, CurrencyCode.USD, digits)} • محصّل ${NumberFormatter.formatCurrency(uiState.todayCollectedCashUsd, CurrencyCode.USD, digits)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "الشهر: نقدي ${NumberFormatter.formatCurrency(uiState.monthCashSalesUsd, CurrencyCode.USD, digits)} • آجل ${NumberFormatter.formatCurrency(uiState.monthCreditSalesUsd, CurrencyCode.USD, digits)} • تحصيل ديون ${NumberFormatter.formatCurrency(uiState.monthDebtCollectionsUsd, CurrencyCode.USD, digits)} • محصّل ${NumberFormatter.formatCurrency(uiState.monthCollectedCashUsd, CurrencyCode.USD, digits)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (canSeeProfits) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "ربح متوقع (ديون اليوم): ${NumberFormatter.formatCurrency(uiState.todayExpectedProfitUsd, CurrencyCode.USD, digits)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ext.warning
                                        )
                                        Text(
                                            text = "متوقع إجمالي الديون: ${NumberFormatter.formatCurrency(uiState.totalExpectedCreditProfitUsd, CurrencyCode.USD, digits)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.warning
                                        )
                                    }
                                }
                                Text(
                                    text = "الديون غير المحصلة لا تدخل الصندوق ولا تُحسب ربحاً حقيقياً إلا عند التحصيل.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (canSeeProfits) {
                    item {
                        WeeklyMonthlyProfitCalculatorCard(
                            weeklySummary = uiState.weeklyProfitSummary,
                            monthlySummary = uiState.monthlyProfitSummary,
                            prefs = prefs,
                            onOpenWeeklyReport = { periodDialogPreset = DashboardProfitPeriodPreset.SEVEN_DAYS },
                            onOpenMonthlyReport = { periodDialogPreset = DashboardProfitPeriodPreset.THIS_MONTH },
                            selectedPreset = uiState.selectedProfitPreset,
                            selectedSummary = uiState.selectedPeriodSummary,
                            customStartKey = uiState.customProfitStartKey,
                            customEndKey = uiState.customProfitEndKey,
                            onSelectPreset = { preset -> onSelectProfitPeriod(preset, null, null) },
                            onSelectCustomRange = { start, end ->
                                onSelectProfitPeriod(DashboardProfitPeriodPreset.CUSTOM, start, end)
                            },
                            onOpenCustomReport = { periodDialogPreset = DashboardProfitPeriodPreset.CUSTOM }
                        )
                    }
                }

                item {
                    val points = if (chartMode == 0) uiState.chart7Days else uiState.chartWeekly8Weeks
                    SalesProfitChartCard(
                        points = points,
                        isWeeklyMode = chartMode == 1,
                        displayCurrency = prefs.displayCurrency,
                        exchangeRate = uiState.currentExchangeRate,
                        digitStyle = prefs.digitStyle,
                        canSeeProfits = canSeeProfits,
                        onSelectMode = { chartMode = it }
                    )
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ماذا أبيع وماذا أربح وماذا أخسر",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val file = pdfGenerator.generateProfitReportPdf(
                                                "تقرير الأرباح والمبيعات",
                                                uiState.productProfitReport,
                                                uiState.currentExchangeRate,
                                                prefs
                                            )
                                            context.startActivity(Intent.createChooser(pdfGenerator.buildSharePdfIntent(file), "مشاركة التقرير PDF"))
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("export_report_pdf_btn")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = { csvExportLauncher.launch("mamo_report_${NumberFormatter.todayDateKey()}.csv") },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("export_report_csv_btn")
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = "Excel", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Excel", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            val tabs = listOf("الأكثر مبيعاً", "الأكثر ربحاً", "التصنيفات", "قارب على النفاد", "الراكد", "أرباح البائعين")
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.testTag("dashboard_report_tabs_row")
                            ) {
                                items(tabs.indices.toList()) { idx ->
                                    FilterChip(
                                        selected = reportTab == idx,
                                        onClick = { reportTab = idx },
                                        label = { Text(tabs[idx]) },
                                        modifier = if (idx == 5) Modifier.testTag("seller_profit_tab") else Modifier
                                    )
                                }
                            }

                            HorizontalDivider()

                            when (reportTab) {
                                0 -> AnalyticsList(uiState.bestSelling, prefs)
                                1 -> AnalyticsList(uiState.mostProfitable, prefs)
                                2 -> AnalyticsList(uiState.categoryProfitReport, prefs)
                                3 -> {
                                    if (uiState.lowStockProducts.isEmpty()) {
                                        Text("جميع الأصناف فوق حد التنبيه الأدنى ✓", style = MaterialTheme.typography.bodyMedium)
                                    } else {
                                        uiState.lowStockProducts.take(10).forEach { p ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(p.name, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    "${NumberFormatter.formatNumber(p.quantity, 1, prefs.digitStyle)} ${p.retailUnit}",
                                                    color = ext.loss,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                4 -> {
                                    if (uiState.stagnantProducts.isEmpty()) {
                                        Text("لا توجد أصناف راكدة لأكثر من 30 يوماً.", style = MaterialTheme.typography.bodyMedium)
                                    } else {
                                        uiState.stagnantProducts.take(10).forEach { p ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(p.name, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    "الكمية: ${NumberFormatter.formatNumber(p.quantity, 1, prefs.digitStyle)}",
                                                    color = ext.warning
                                                )
                                            }
                                        }
                                    }
                                }
                                5 -> {
                                    if (uiState.workerPerformance.isEmpty()) {
                                        Text("لا توجد مبيعات مسجلة بعد.", style = MaterialTheme.typography.bodyMedium)
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            uiState.workerPerformance.forEach { w ->
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("seller_profit_row_${w.userId}")
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    "${w.userName} (${w.invoiceCount} فاتورة)",
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                                Text(
                                                                    "كمية: ${NumberFormatter.formatNumber(w.soldQuantity, 1, prefs.digitStyle)} • مبيعات: ${NumberFormatter.formatCurrency(w.totalSalesUsd, CurrencyCode.USD, prefs.digitStyle)} • محصّل: ${NumberFormatter.formatCurrency(w.cashCollectedUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                                if (w.creditSalesUsd > 0.005 || w.expectedProfitUsd > 0.005) {
                                                                    Text(
                                                                        "آجل: ${NumberFormatter.formatCurrency(w.creditSalesUsd, CurrencyCode.USD, prefs.digitStyle)} • ربح متوقع من الدين: ${NumberFormatter.formatCurrency(w.expectedProfitUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = ext.warning
                                                                    )
                                                                }
                                                            }
                                                            Column(horizontalAlignment = Alignment.End) {
                                                                Text(
                                                                    "محقق: ${NumberFormatter.formatCurrency(w.totalProfitUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = if (w.totalProfitUsd >= 0) ext.profit else ext.loss
                                                                )
                                                                Text(
                                                                    NumberFormatter.formatCurrency(w.totalProfitSyp, CurrencyCode.SYP, prefs.digitStyle),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (w.totalProfitUsd >= 0) ext.profit else ext.loss
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (session.role == UserRole.ADMIN) {
                    item {
                        SqliteHealthCard(
                            report = uiState.sqliteHealth,
                            prefs = prefs,
                            isBusy = isBusy,
                            onCheckNow = onRefreshSqlite,
                            onLocalBackup = onLocalBackup,
                            onRestore = onOpenRestoreScreen
                        )
                    }
                }
            }
        }
    }

    periodDialogPreset?.let { preset ->
        PeriodProfitReportDialog(
            initialIsMonthly = preset == DashboardProfitPeriodPreset.THIS_MONTH,
            weeklySummary = uiState.weeklyProfitSummary,
            monthlySummary = uiState.monthlyProfitSummary,
            prefs = prefs,
            onDismiss = { periodDialogPreset = null },
            initialPreset = preset,
            customSummary = if (uiState.selectedProfitPreset == DashboardProfitPeriodPreset.CUSTOM) {
                uiState.selectedPeriodSummary
            } else null
        )
    }
}

@Composable
private fun SalesProfitChartCard(
    points: List<DailyChartPoint>,
    isWeeklyMode: Boolean,
    displayCurrency: CurrencyCode,
    exchangeRate: Double,
    digitStyle: com.example.domain.model.DigitStyle,
    canSeeProfits: Boolean,
    onSelectMode: (Int) -> Unit
) {
    val ext = LocalMamoColors.current
    val modelProducer = remember { CartesianChartModelProducer() }
    val salesDisplay = remember(points, displayCurrency, exchangeRate) {
        points.map { CurrencyConverter.fromUsd(it.salesUsd, displayCurrency, exchangeRate).toFloat().coerceAtLeast(0f) }
    }
    val profitsDisplay = remember(points, displayCurrency, exchangeRate) {
        points.map { CurrencyConverter.fromUsd(it.profitUsd, displayCurrency, exchangeRate).toFloat().coerceAtLeast(0f) }
    }

    LaunchedEffect(salesDisplay, profitsDisplay, canSeeProfits) {
        val safeSales = salesDisplay.ifEmpty { listOf(0f) }
        val safeProfits = profitsDisplay.ifEmpty { listOf(0f) }
        modelProducer.runTransaction {
            columnSeries {
                series(safeSales)
                if (canSeeProfits) {
                    series(safeProfits)
                }
            }
        }
    }

    val totalSalesPeriodUsd = remember(points) { points.sumOf { it.salesUsd } }
    val totalProfitPeriodUsd = remember(points) { points.sumOf { it.profitUsd } }
    val avgSalesPeriodUsd = remember(points, totalSalesPeriodUsd) {
        if (points.isEmpty()) 0.0 else totalSalesPeriodUsd / points.size
    }
    val peakPoint = remember(points) { points.maxByOrNull { it.salesUsd } }

    val xAxisFormatter = remember(points) {
        CartesianValueFormatter { _, value, _ ->
            points.getOrNull(value.toInt())?.label?.ifBlank { " " } ?: " "
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.65f)),
        modifier = Modifier.testTag("vico_sales_performance_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(
                    text = if (isWeeklyMode) "إجمالي المبيعات الأسبوعية (${displayCurrency.symbolAr})"
                    else "إجمالي المبيعات اليومية (${displayCurrency.symbolAr})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isWeeklyMode) "مقارنة آخر 8 أسابيع للوصول السريع للأداء المالي"
                    else "مقارنة آخر 7 أيام للمبيعات والربح النقدي المحقق",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isWeeklyMode,
                    onClick = { onSelectMode(0) },
                    label = { Text("يومي (7 أيام)") },
                    modifier = Modifier.testTag("vico_chart_daily_chip")
                )
                FilterChip(
                    selected = isWeeklyMode,
                    onClick = { onSelectMode(1) },
                    label = { Text("أسبوعي (8 أسابيع)") },
                    modifier = Modifier.testTag("vico_chart_weekly_chip")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("إجمالي الفترة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            NumberFormatter.formatCurrency(
                                CurrencyConverter.fromUsd(totalSalesPeriodUsd, displayCurrency, exchangeRate),
                                displayCurrency,
                                digitStyle
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(if (isWeeklyMode) "متوسط الأسبوع" else "متوسط اليوم", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            NumberFormatter.formatCurrency(
                                CurrencyConverter.fromUsd(avgSalesPeriodUsd, displayCurrency, exchangeRate),
                                displayCurrency,
                                digitStyle
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (canSeeProfits) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.profitContainer.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text("الربح المحقق", style = MaterialTheme.typography.labelSmall, color = ext.profit)
                            Text(
                                NumberFormatter.formatCurrency(
                                    CurrencyConverter.fromUsd(totalProfitPeriodUsd, displayCurrency, exchangeRate),
                                    displayCurrency,
                                    digitStyle
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = ext.profit
                            )
                        }
                    }
                }
            }

            if (points.all { it.salesUsd <= 0.0001 && it.profitUsd <= 0.0001 }) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لا توجد مبيعات مسجلة خلال هذه الفترة بعد — سيظهر الرسم البياني فور تسجيل أول فاتورة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                ProvideVicoTheme(rememberM3VicoTheme()) {
                    CartesianChartHost(
                        chart = rememberCartesianChart(
                            rememberColumnCartesianLayer(),
                            startAxis = VerticalAxis.rememberStart(),
                            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = xAxisFormatter)
                        ),
                        modelProducer = modelProducer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                }
            }

            if (peakPoint != null && peakPoint.salesUsd > 0.0) {
                Text(
                    text = "أعلى أداء (${peakPoint.label}): ${NumberFormatter.formatCurrency(CurrencyConverter.fromUsd(peakPoint.salesUsd, displayCurrency, exchangeRate), displayCurrency, digitStyle)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AnalyticsList(
    rows: List<ProfitAnalyticsRow>,
    prefs: AppPreferences
) {
    val ext = LocalMamoColors.current
    if (rows.isEmpty()) {
        Text(
            "لا توجد بيانات مبيعات كافية لعرض التقرير بعد.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.take(10).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${row.subtitle} • كمية: ${NumberFormatter.formatNumber(row.soldQty, 1, prefs.digitStyle)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        NumberFormatter.formatCurrency(row.profitUsd, CurrencyCode.USD, prefs.digitStyle),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (row.profitUsd >= 0) ext.profit else ext.loss
                    )
                    Text(
                        NumberFormatter.formatPercent(row.marginPercent, prefs.digitStyle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun SqliteHealthCard(
    report: SqliteHealthReport?,
    prefs: AppPreferences,
    isBusy: Boolean,
    onCheckNow: () -> Unit,
    onLocalBackup: () -> Unit,
    onRestore: () -> Unit
) {
    val ext = LocalMamoColors.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, if (report?.isHealthy == true) ext.profit.copy(alpha = 0.45f) else ext.loss.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Storage, contentDescription = "SQLite", tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("حالة قاعدة البيانات المحلية (SQLite)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (report != null) {
                    StatusPill(
                        label = if (report.isHealthy) "متصل وسليم 100%" else "مشكلة",
                        containerColor = if (report.isHealthy) ext.profitContainer else ext.lossContainer,
                        contentColor = if (report.isHealthy) ext.profit else ext.loss
                    )
                }
            }

            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (report == null) {
                Text("جاري فحص SQLite...", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    "نتيجة الفحص الفعلي: ${report.integrityMessage} | فحص قراءة/كتابة: ${if (report.readWriteProbePassed) "ناجح" else "فشل"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "حجم القاعدة: ${NumberFormatter.formatNumber(report.dbSizeMb, 2, prefs.digitStyle)} MB  •  المساحة المتاحة: ${NumberFormatter.formatNumber(report.freeStorageMb, 0, prefs.digitStyle)} MB  •  إجمالي السجلات: ${NumberFormatter.formatNumber(report.totalRecords.toDouble(), 0, prefs.digitStyle)}",
                    style = MaterialTheme.typography.labelLarge
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.tableCounts.chunked(3).forEach { chunk ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            chunk.forEach { item ->
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(item.arabicLabel, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            NumberFormatter.formatNumber(item.rowCount.toDouble(), 0, prefs.digitStyle),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                val localText = if (report.lastLocalBackupAt != null) {
                    "${NumberFormatter.formatDateTime(report.lastLocalBackupAt, prefs.digitStyle)} (${(report.lastLocalBackupSizeBytes ?: 0L) / 1024} KB)"
                } else "لم يُنشأ بعد"
                val cloudModeLabel = when {
                    !prefs.firebaseCloudEnabled -> "متوقف (العمل المحلي 100%)"
                    prefs.driveAccountEmail.isNotBlank() -> "مفعّل — Google Drive (${prefs.driveAccountEmail})"
                    else -> "مفعّل — Google Drive (اختياري)"
                }

                Text("آخر نسخة محلية: $localText", style = MaterialTheme.typography.bodySmall)
                Text("حالة الاتصال السحابي: $cloudModeLabel", style = MaterialTheme.typography.bodySmall)

                if (report.backupOverdueWarning) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.warningContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.warning, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "تنبيه: مضت مدة طويلة دون نسخة احتياطية حديثة.",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.warning
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onCheckNow,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("sqlite_check_now_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("فحص الآن", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = onLocalBackup,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("sqlite_local_backup_btn")
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("نسخ محلي", style = MaterialTheme.typography.labelMedium)
                    }
                }
                OutlinedButton(
                    onClick = onRestore,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("sqlite_restore_btn")
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إعدادات النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
