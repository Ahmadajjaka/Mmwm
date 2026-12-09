package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.UserRole
import com.example.ui.components.DailyRatesAndPricesDialog
import com.example.ui.components.ExchangeRateBanner
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.HomeSummaryUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: HomeSummaryUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    onUpdateRate: (Double, String?) -> Unit,
    onUpdateRateForDate: (String, Double, String?) -> Unit = { _, _, _ -> },
    onLoadDailyPriceSnapshots: () -> Unit = {},
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit = {},
    onNavigateToInvoices: () -> Unit = {},
    onToggleDisplayCurrency: () -> Unit = {}
) {
    val ext = LocalMamoColors.current
    val canSeeReports = session.role == UserRole.ADMIN || session.permissions.canViewReports
    val canSeeProfits = session.role == UserRole.ADMIN || session.permissions.canViewProfits

    var showRateDialog by remember { mutableStateOf(false) }
    var showDailyRatesDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showDailyRatesDialog) {
        if (showDailyRatesDialog) {
            onLoadDailyPriceSnapshots()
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
        // 1) ملخص اليوم + التاريخ + تبديل العملة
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
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleDisplayCurrency)
                        .testTag("dashboard_currency_toggle")
                ) {
                    Text(
                        text = if (prefs.displayCurrency == CurrencyCode.USD) "العملة (${prefs.usdCurrencySymbol})" else prefs.localCurrencySymbol,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 2) البطاقة الرئيسية لصافي المبيعات
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B344D)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_hero_sales_card")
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_quick_actions_row"),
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

        // 4) شريط سعر الصرف اليومي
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

        // بطاقة البيع المباشر المخصصة للعامل المقيد الصلاحيات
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
