package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DashboardProfitPeriodPreset
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.UserRole
import com.example.ui.components.DailyRatesAndPricesDialog
import com.example.ui.components.ExchangeRateBanner
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PeriodProfitReportDialog
import com.example.ui.components.SkeletonLoadingCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WeeklyMonthlyProfitCalculatorCard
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

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    isBusy: Boolean,
    pdfGenerator: PdfInvoiceGenerator,
    onUpdateRate: (Double, String?) -> Unit,
    onUpdateRateForDate: (String, Double, String?) -> Unit = { _, _, _ -> },
    onRefreshSqlite: () -> Unit,
    onLocalBackup: () -> Unit,
    onCloudBackup: () -> Unit = {},
    onOpenRestoreScreen: () -> Unit,
    onNavigateToPos: () -> Unit,
    onExportCsv: (android.net.Uri, List<com.example.domain.model.ProfitAnalyticsRow>) -> Unit,
    onNavigateToInventory: () -> Unit = {},
    onNavigateToInvoices: () -> Unit = {},
    onToggleDisplayCurrency: () -> Unit = {},
    onSelectProfitPeriod: (DashboardProfitPeriodPreset, String?, String?) -> Unit = { _, _, _ -> },
    onOpenComprehensiveReports: () -> Unit = {},
    activeAiModelName: String? = null,
    downloadedAiModelsCount: Int = 0,
    onOpenAiAdvisor: () -> Unit = {},
    onOpenAiModelManager: () -> Unit = {}
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canSeeProfits = session.role == UserRole.ADMIN || session.permissions.canViewProfits
    val canSeeReports = session.role == UserRole.ADMIN || session.permissions.canViewReports

    var showRateDialog by remember { mutableStateOf(false) }
    var showDailyRatesDialog by remember { mutableStateOf(false) }
    var periodDialogPreset by remember { mutableStateOf<DashboardProfitPeriodPreset?>(null) }
    var chartMode by remember { mutableIntStateOf(0) } // 0 = يومي (7 أيام), 1 = أسبوعي (8 أسابيع)
    var reportTab by remember { mutableIntStateOf(0) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportCsv(uri, uiState.productProfitReport)
        }
    }

    val todayFormatted = remember {
        SimpleDateFormat("EEEE، d MMMM yyyy", Locale.forLanguageTag("ar")).format(Date())
    }
    val heroSalesDisplay = remember(uiState.todaySalesUsd, uiState.todaySalesSyp, prefs.displayCurrency) {
        if (prefs.displayCurrency == CurrencyCode.USD) uiState.todaySalesUsd else uiState.todaySalesSyp
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1) ملخص اليوم + التاريخ + العملة
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = null,
                            tint = ext.profit,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ملخص اليوم",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "$todayFormatted  ‹",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier
                        .clickable(onClick = onToggleDisplayCurrency)
                        .testTag("dashboard_currency_toggle")
                ) {
                    Text(
                        text = if (prefs.displayCurrency == CurrencyCode.USD) "دولار ($)" else "ل.س",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 2) البطاقة الرئيسية لصافي المبيعات بالتصميم الكحلي والرسم التصاعدي الأخضر
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B344D)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ext.limeGreen.copy(alpha = 0.22f),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Storefront,
                                        contentDescription = null,
                                        tint = ext.limeGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "صافي المبيعات",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White.copy(alpha = 0.90f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(
                            text = NumberFormatter.formatCurrency(heroSalesDisplay, prefs.displayCurrency, prefs.digitStyle),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "▲ ${NumberFormatter.formatNumber(uiState.todayInvoicesCount.toDouble(), 0, prefs.digitStyle)} فواتير اليوم",
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.limeGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.width(12.dp))
                    HeroRisingBarsIllustration(
                        barColor = ext.limeGreen,
                        modifier = Modifier.size(width = 112.dp, height = 78.dp)
                    )
                }
            }
        }

        // 3) صف الإجراءات السريعة الملون (بيع جديد / شراء / إضافة صنف / جرد رصيد)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(
                    label = "بيع جديد ‹",
                    icon = Icons.Filled.Receipt,
                    containerColor = ext.limeGreen,
                    onClick = onNavigateToPos,
                    modifier = Modifier.weight(1f).testTag("dashboard_quick_sale_btn")
                )
                QuickActionTile(
                    label = "شراء ‹",
                    icon = Icons.Filled.ShoppingBag,
                    containerColor = ext.amberTile,
                    onClick = onNavigateToInvoices,
                    modifier = Modifier.weight(1f).testTag("dashboard_purchase_btn")
                )
                QuickActionTile(
                    label = "إضافة صنف ‹",
                    icon = Icons.Filled.AddCircle,
                    containerColor = Color(0xFF1B344D),
                    onClick = onNavigateToInventory,
                    modifier = Modifier.weight(1f).testTag("dashboard_add_product_btn")
                )
                QuickActionTile(
                    label = "جرد رصيد ‹",
                    icon = Icons.Filled.Inventory,
                    containerColor = ext.forestGreen,
                    onClick = onNavigateToInventory,
                    modifier = Modifier.weight(1f).testTag("dashboard_stocktake_btn")
                )
            }
        }

        if (canSeeReports || canSeeProfits) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = com.example.ui.theme.ExecutiveCharcoal,
                    border = BorderStroke(1.2.dp, com.example.ui.theme.ExecutiveGold.copy(alpha = 0.7f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenComprehensiveReports)
                        .testTag("dashboard_comprehensive_reports_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = com.example.ui.theme.ExecutiveGold.copy(alpha = 0.18f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Analytics,
                                        contentDescription = null,
                                        tint = com.example.ui.theme.ExecutiveGold,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "التقارير المالية الشاملة والتحليل الشهري الذكي",
                                    color = com.example.ui.theme.ExecutiveGoldSoft,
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
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "فتح التقارير الشاملة",
                            tint = com.example.ui.theme.ExecutiveGold
                        )
                    }
                }
            }
        }

        // 3.5) اختصار سريع للمستشار الذكي المحلي وإدارة النماذج (بدون إنترنت)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, com.example.ui.theme.ExecutiveGold.copy(alpha = 0.75f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAiAdvisor)
                    .testTag("dashboard_ai_advisor_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = com.example.ui.theme.ExecutiveCharcoal,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = null,
                                tint = com.example.ui.theme.ExecutiveGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "المستشار الذكي المحلي (بدون إنترنت)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                !activeAiModelName.isNullOrBlank() -> "نشط: $activeAiModelName • قراءة حية لقاعدة البيانات"
                                downloadedAiModelsCount > 0 -> "لديك $downloadedAiModelsCount نماذج محمّلة • اضغط للمحادثة"
                                else -> "محادثة فورية مع قاعدة بياناتك • حمّل نماذج 0.5B–3B أو استورد GGUF"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenAiModelManager,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("dashboard_ai_models_btn")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("النماذج", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4) حركة المخزون + عرض الكل
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Inventory,
                            contentDescription = null,
                            tint = ext.profit,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "حركة المخزون",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = "عرض الكل  ‹",
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.profit,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable(onClick = onNavigateToInventory)
                            .padding(vertical = 4.dp)
                            .testTag("dashboard_view_all_stock_btn")
                    )
                }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.stockPreviewProducts.isEmpty()) {
                        Text(
                            text = "لا توجد أصناف مسجلة بعد. اضغط «إضافة صنف» لبدء إدخال بضاعتك.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            uiState.stockPreviewProducts.forEachIndexed { index, product ->
                                val isLow = product.quantity <= product.minAlertQuantity
                                val catName = uiState.categoryNameById[product.categoryId] ?: "خردوات وأدوات"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onNavigateToInventory)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Build,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = product.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = catName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (isLow) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = ext.lossContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Warning,
                                                    contentDescription = null,
                                                    tint = ext.loss,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "مخزون منخفض",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.loss,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "الكمية المتوفرة",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = NumberFormatter.formatNumber(product.quantity, 0, prefs.digitStyle),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isLow) ext.loss else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = product.retailUnit,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (index < uiState.stockPreviewProducts.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        color = ext.cardBorder.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5) شريط تنبيه الأصناف منخفضة المخزون
        val alertLowTotal = uiState.lowStockTotalCount + uiState.outOfStockTotalCount
        val alertLowCount = if (alertLowTotal > 0) alertLowTotal else uiState.lowStockProducts.size
        if (alertLowCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ext.mintBanner,
                    border = BorderStroke(1.dp, ext.profit.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateToInventory)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.profit,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Campaign,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "لديك ${NumberFormatter.formatNumber(alertLowCount.toDouble(), 0, prefs.digitStyle)} أصناف منخفضة المخزون يجب إعادة طلبها",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = ext.forestGreen,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = ext.forestGreen
                        )
                    }
                }
            }
        }

        // 6) سعر الصرف اليومي
        item {
            ExchangeRateBanner(
                currentRate = uiState.currentExchangeRate,
                isTodayMissing = uiState.isTodayRateMissing,
                digitStyle = prefs.digitStyle,
                onEditRateClick = {
                    if (session.role == UserRole.ADMIN || session.permissions.canEditPrices) {
                        showRateDialog = true
                    }
                },
                onOpenDailyRatesClick = { showDailyRatesDialog = true }
            )
        }

        if (!canSeeReports && !canSeeProfits) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "مرحباً ${session.user.name}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "صلاحياتك الحالية مخصصة للمبيع المباشر السريع. اضغط أدناه لتسجيل فاتورة جديدة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNavigateToPos,
                            colors = ButtonDefaults.buttonColors(containerColor = ext.limeGreen, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("worker_quick_pos_btn")
                        ) {
                            Icon(Icons.Filled.PointOfSale, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("إضافة مبيع مباشر")
                        }
                    }
                }
            }
            return@LazyColumn
        }

        if (uiState.isLoading) {
            item { SkeletonLoadingCard() }
            item { SkeletonLoadingCard() }
        } else {
            // Top KPI Cards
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

                    // Cash vs Credit Sales & Realized vs Expected Profit Strip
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
                        onSelectPreset = { preset ->
                            onSelectProfitPeriod(preset, null, null)
                        },
                        onSelectCustomRange = { start, end ->
                            onSelectProfitPeriod(DashboardProfitPeriodPreset.CUSTOM, start, end)
                        },
                        onOpenCustomReport = { periodDialogPreset = DashboardProfitPeriodPreset.CUSTOM }
                    )
                }
            }

            // Vico Daily & Weekly Sales & Profit Chart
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

            // Reports: What I sell, what I earn, what I lose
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

            // SQLite Health Card (Admin only or reports-enabled)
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

    if (showRateDialog) {
        ExchangeRateEditDialog(
            currentRate = uiState.currentExchangeRate,
            onConfirm = { newRate, note ->
                onUpdateRate(newRate, note)
                showRateDialog = false
            },
            onDismiss = { showRateDialog = false }
        )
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

    if (showDailyRatesDialog) {
        DailyRatesAndPricesDialog(
            currentRate = uiState.currentExchangeRate,
            rateHistory = uiState.rateHistory,
            priceSnapshotsByDate = uiState.dailyPriceSnapshotsByDate,
            digits = prefs.digitStyle,
            canEditRates = session.role == UserRole.ADMIN || session.permissions.canEditPrices,
            onSaveRateForDate = { dk, rate, note -> onUpdateRateForDate(dk, rate, note) },
            onDismiss = { showDailyRatesDialog = false }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                            bottomAxis = HorizontalAxis.rememberBottom(
                                valueFormatter = xAxisFormatter
                            )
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
    rows: List<com.example.domain.model.ProfitAnalyticsRow>,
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

@Composable
fun ExchangeRateEditDialog(
    currentRate: Double,
    onConfirm: (Double, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var rateText by remember { mutableStateOf(currentRate.toInt().toString()) }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تحديث سعر الصرف اليومي") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("1 دولار = ؟ ليرة سورية") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_exchange_rate_input")
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("ملاحظة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = rateText.toDoubleOrNull()
                    if (v != null && v > 0) onConfirm(v, noteText)
                },
                modifier = Modifier.testTag("dialog_exchange_rate_save")
            ) { Text("حفظ السعر") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        shadowElevation = 2.dp,
        modifier = modifier
            .height(90.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.22f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun HeroRisingBarsIllustration(
    barColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barHeights = listOf(0.28f, 0.48f, 0.68f, 0.90f)
        val count = barHeights.size
        val gap = size.width * 0.06f
        val barW = (size.width - gap * (count - 1)) / count
        val bottomY = size.height * 0.95f

        barHeights.forEachIndexed { i, hRatio ->
            val h = size.height * 0.72f * hRatio
            val left = i * (barW + gap)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, bottomY - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }

        // سهم صاعد أخضر فوق الأعمدة
        val arrowPath = Path().apply {
            moveTo(size.width * 0.10f, size.height * 0.56f)
            lineTo(size.width * 0.88f, size.height * 0.12f)
        }
        drawPath(
            path = arrowPath,
            color = barColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val tipX = size.width * 0.90f
        val tipY = size.height * 0.11f
        val head = Path().apply {
            moveTo(tipX, tipY)
            lineTo(tipX - 11.dp.toPx(), tipY + 1.dp.toPx())
            moveTo(tipX, tipY)
            lineTo(tipX - 3.dp.toPx(), tipY + 11.dp.toPx())
        }
        drawPath(
            path = head,
            color = barColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
