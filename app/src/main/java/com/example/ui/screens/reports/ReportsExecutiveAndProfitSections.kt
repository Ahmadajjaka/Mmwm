package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.KpiCardMetric
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.ProductPerformanceMetric
import com.example.ui.theme.DarkPetrolBorder
import com.example.ui.theme.DarkPetrolCanvas
import com.example.ui.theme.DarkPetrolElevated
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveCharcoalElevated
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExecutiveKpiDashboardSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    canViewCostPrice: Boolean,
    onKpiClick: (String) -> Unit,
    salesInvoices: List<SalesInvoiceEntity> = emptyList(),
    onOpenSaleInvoice: (String) -> Unit = {},
    onOpenSalesTab: () -> Unit = {}
) {
    val ext = LocalMamoColors.current
    val ss = report.salesSummary
    val avgInvoiceUsd = if (ss.invoiceCount > 0) ss.netSalesUsd / ss.invoiceCount else 0.0
    val totalSoldUnits = ss.topSellingProducts.sumOf { it.quantityMoved }
    val salesDelta = report.kpis.firstOrNull { it.keyName == "TOTAL_SALES" }?.deltaPercent
    val netProfitDelta = report.kpis.firstOrNull { it.keyName == "NET_PROFIT" }?.deltaPercent

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 4 Crisp White Highlight Cards matching Sales Analytics reference
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sales_summary_top_kpis_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SalesTopHighlightCard(
                title = "إجمالي المبيعات",
                value = NumberFormatter.formatCurrency(ss.netSalesUsd, CurrencyCode.USD, digitStyle),
                unitOrSub = "صافي الفترة",
                deltaPercent = salesDelta,
                icon = Icons.Filled.AttachMoney,
                iconBg = DeepEmeraldAction,
                valueColor = DeepEmeraldAction,
                modifier = Modifier.weight(1f),
                onClick = { onKpiClick("TOTAL_SALES") }
            )
            SalesTopHighlightCard(
                title = "عدد الفواتير",
                value = NumberFormatter.formatNumber(ss.invoiceCount.toDouble(), 0, digitStyle),
                unitOrSub = "فاتورة",
                deltaPercent = null,
                icon = Icons.Filled.Receipt,
                iconBg = Color(0xFF1D6CE0),
                valueColor = Color(0xFF12183A),
                modifier = Modifier.weight(1f),
                onClick = onOpenSalesTab
            )
            SalesTopHighlightCard(
                title = "متوسط الطلب",
                value = NumberFormatter.formatCurrency(avgInvoiceUsd, CurrencyCode.USD, digitStyle),
                unitOrSub = "لكل فاتورة",
                deltaPercent = null,
                icon = Icons.Filled.ShoppingCart,
                iconBg = HeroOrangeCta,
                valueColor = HeroOrangeCta,
                modifier = Modifier.weight(1f),
                onClick = onOpenSalesTab
            )
            SalesTopHighlightCard(
                title = if (canViewProfits) "صافي الربح" else "الأصناف المباعة",
                value = if (canViewProfits) {
                    NumberFormatter.formatCurrency(report.profitBreakdown.realizedNetProfitUsd, CurrencyCode.USD, digitStyle)
                } else {
                    NumberFormatter.formatNumber(totalSoldUnits, 0, digitStyle)
                },
                unitOrSub = if (canViewProfits) "محقق نقداً" else "وحدة",
                deltaPercent = if (canViewProfits) netProfitDelta else null,
                icon = Icons.Filled.Inventory2,
                iconBg = DarkPetrolCanvas,
                valueColor = Color(0xFF12183A),
                modifier = Modifier.weight(1f),
                onClick = { onKpiClick(if (canViewProfits) "NET_PROFIT" else "TOTAL_SALES") }
            )
        }

        // Dark Petrol-Teal Sales Chart Card (Green gradient rounded bars + Orange trend line)
        val chartPoints: List<Pair<String, Double>> = when {
            ss.bestDays.isNotEmpty() -> ss.bestDays
                .sortedBy { it.dateKey }
                .takeLast(12)
                .map { day ->
                    val shortLabel = day.dateKey.takeLast(5)
                    shortLabel to day.totalSalesUsd
                }
            report.charts.salesVsPurchases.isNotEmpty() -> report.charts.salesVsPurchases
                .take(10)
                .map { it.label.take(8) to it.primaryValue }
            else -> listOf(
                "1" to ss.netSalesUsd * 0.45,
                "2" to ss.netSalesUsd * 0.65,
                "3" to ss.netSalesUsd * 0.55,
                "4" to ss.netSalesUsd * 0.85,
                "5" to ss.netSalesUsd.coerceAtLeast(1.0)
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ext.darkElevated,
            border = BorderStroke(1.dp, ext.darkBorder),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sales_summary_chart_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(DeepEmeraldAction.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ShowChart,
                                contentDescription = null,
                                tint = VibrantEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "مخطط المبيعات",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp
                        )
                    }
                    Surface(
                        color = DarkPetrolCanvas.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.8.dp, ext.darkBorder)
                    ) {
                        Text(
                            text = "المبيعات ($)",
                            color = Color(0xFFB7E4D3),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                val maxVal = (chartPoints.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val topPad = 14f
                    val bottomPad = 8f
                    val plotH = (h - topPad - bottomPad).coerceAtLeast(20f)

                    // Horizontal grid lines
                    for (step in 0..3) {
                        val y = topPad + (plotH * step / 3f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.09f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.5f
                        )
                    }

                    val count = chartPoints.size.coerceAtLeast(1)
                    val slotW = w / count
                    val barW = (slotW * 0.52f).coerceIn(10f, 36f)
                    val lineOffsets = mutableListOf<Offset>()

                    chartPoints.forEachIndexed { idx, (_, value) ->
                        val ratio = (value / maxVal).toFloat().coerceIn(0.06f, 1f)
                        val barH = plotH * ratio * 0.85f
                        val cx = slotW * idx + slotW / 2f
                        val topY = h - bottomPad - barH

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFF4ADE80), Color(0xFF16A34A))
                            ),
                            topLeft = Offset(cx - barW / 2f, topY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(10f, 10f)
                        )

                        // Hovering orange trend line point slightly above bar top
                        val lineY = (topY - 12f).coerceAtLeast(topPad)
                        lineOffsets.add(Offset(cx, lineY))
                    }

                    if (lineOffsets.size >= 2) {
                        val path = Path().apply {
                            moveTo(lineOffsets.first().x, lineOffsets.first().y)
                            for (i in 1 until lineOffsets.size) {
                                lineTo(lineOffsets[i].x, lineOffsets[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = HeroOrangeCta,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    lineOffsets.forEach { pt ->
                        drawCircle(
                            color = HeroOrangeCta.copy(alpha = 0.3f),
                            radius = 9f,
                            center = pt
                        )
                        drawCircle(
                            color = HeroOrangeCta,
                            radius = 5.5f,
                            center = pt
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.2f,
                            center = pt
                        )
                    }
                }

                if (chartPoints.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val step = (chartPoints.size / 4).coerceAtLeast(1)
                        chartPoints.filterIndexed { idx, _ -> idx % step == 0 || idx == chartPoints.lastIndex }
                            .forEach { (label, _) ->
                                Text(
                                    text = label,
                                    color = Color(0xFFB3C0EB),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                    }
                }
            }
        }

        // Crisp Pure White Latest Invoices Card (matching Screenshot #3 lower card)
        if (salesInvoices.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sales_summary_recent_orders_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFFDCFCE7)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = DeepEmeraldAction,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "أحدث الطلبات والفواتير",
                                color = Color(0xFF12183A),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenSalesTab,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, Color(0xFFD3E2DC))
                        ) {
                            Text(
                                text = "عرض الكل ←",
                                color = Color(0xFF12183A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    salesInvoices.take(4).forEachIndexed { idx, inv ->
                        val isPaid = inv.remainingUsd <= 0.01
                        val isPartial = inv.paymentMethod == PaymentMethodType.PARTIAL.name
                        val statusBg = when {
                            isPaid -> DeepEmeraldAction
                            isPartial -> Color(0xFF7C3AED)
                            else -> HeroOrangeCta
                        }
                        val statusLabel = when {
                            isPaid -> "مكتملة"
                            isPartial -> "تقسيط"
                            else -> "قيد التحصيل"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenSaleInvoice(inv.id) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFFCFCFD)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.PointOfSale,
                                        contentDescription = null,
                                        tint = DeepEmeraldAction,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "#${inv.invoiceNumber} • ${inv.customerName}",
                                        color = Color(0xFF12183A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = NumberFormatter.formatDateTime(inv.createdAt, digitStyle),
                                        color = Color(0xFF525B7A),
                                        fontSize = 10.5.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = NumberFormatter.formatCurrency(inv.totalUsd, CurrencyCode.USD, digitStyle),
                                    color = Color(0xFF12183A),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                )
                                if (!isPaid) {
                                    Text(
                                        text = "متبقي ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, digitStyle)}",
                                        color = Color(0xFF64748B),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Surface(
                                color = statusBg,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = statusLabel,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (idx < salesInvoices.take(4).lastIndex) {
                            HorizontalDivider(color = Color(0xFFD5DDF5))
                        }
                    }
                }
            }
        }

        // Executive Period Summary Strip
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ext.darkElevated,
            border = BorderStroke(1.dp, ext.darkBorder),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = report.periodTitle,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.5.sp
                    )
                    Surface(
                        color = DeepEmeraldAction.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.8.dp, VibrantEmerald.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "اضغط على أي مؤشر للتفاصيل",
                            color = Color(0xFF86EFAC),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "${report.dateRangeLabel}  •  سعر الصرف المعتمد: ${NumberFormatter.formatNumber(report.exchangeRateUsed, 0, digitStyle)} ل.س",
                    color = Color(0xFFB7E4D3),
                    fontSize = 11.5.sp
                )
            }
        }

        // 14 Clickable KPI Cards (2 columns)
        val rows = report.kpis.chunked(2)
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { kpi ->
                    val hiddenProfit = (kpi.keyName == "GROSS_PROFIT" || kpi.keyName == "NET_PROFIT") && !canViewProfits
                    val hiddenCost = kpi.keyName == "INVENTORY_VALUE" && !canViewCostPrice
                    LuxuryKpiCard(
                        kpi = kpi,
                        digitStyle = digitStyle,
                        redacted = hiddenProfit || hiddenCost,
                        modifier = Modifier.weight(1f),
                        onClick = { onKpiClick(kpi.keyName) }
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SalesTopHighlightCard(
    title: String,
    value: String,
    unitOrSub: String,
    deltaPercent: Double?,
    icon: ImageVector,
    iconBg: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(15.dp))
            }
            Text(
                text = title,
                color = Color(0xFF525B7A),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = value,
                color = valueColor,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (deltaPercent != null) {
                val up = deltaPercent >= 0
                Text(
                    text = "${if (up) "▲ +" else "▼ -"}${NumberFormatter.formatPercent(abs(deltaPercent), DigitStyle.ENGLISH)}",
                    color = if (up) DeepEmeraldAction else Color(0xFFDC2626),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            } else {
                Text(
                    text = unitOrSub,
                    color = Color(0xFF64748B),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LuxuryKpiCard(
    kpi: KpiCardMetric,
    digitStyle: DigitStyle,
    redacted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalMamoColors.current
    val icon = kpiIconFor(kpi.keyName)
    val isNegative = kpi.valueUsd < -0.005
    val valueColor = when {
        redacted -> Color(0xFF94A3B8)
        isNegative -> Color(0xFFF87171)
        kpi.keyName in setOf("NET_PROFIT", "GROSS_PROFIT", "CASH_RECEIVED", "CASH_BALANCE") -> Color(0xFF4ADE80)
        else -> ExecutiveGoldSoft
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.darkElevated,
        border = BorderStroke(1.dp, ext.darkBorder),
        shadowElevation = 4.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("kpi_card_${kpi.keyName}")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(ext.darkElevated, ext.darkCanvasStart)
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(DeepEmeraldAction.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = kpi.titleAr, tint = VibrantEmerald, modifier = Modifier.size(18.dp))
                }
                Icon(Icons.Filled.TouchApp, contentDescription = null, tint = Color(0xFFB3C0EB), modifier = Modifier.size(14.dp))
            }

            Text(
                text = kpi.titleAr,
                color = Color(0xFFE2E8F0),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (redacted) "***" else NumberFormatter.formatCurrency(kpi.valueUsd, CurrencyCode.USD, digitStyle),
                color = valueColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (redacted) "مخفي بالصلاحيات" else NumberFormatter.formatCurrency(kpi.valueSyp, CurrencyCode.SYP, digitStyle),
                color = Color(0xFFB3C0EB),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val delta = kpi.deltaPercent
            if (delta != null && !redacted) {
                val up = delta >= 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(
                        if (up) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                        contentDescription = null,
                        tint = if (up) Color(0xFF4ADE80) else Color(0xFFF87171),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${if (up) "+" else "-"}${NumberFormatter.formatPercent(abs(delta), digitStyle)} عن السابق",
                        color = if (up) Color(0xFF4ADE80) else Color(0xFFF87171),
                        fontSize = 9.8.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (kpi.subtitle.isNotBlank()) {
                Text(
                    text = kpi.subtitle,
                    color = Color(0xFFB3C0EB),
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SalesReportSection(
    report: ComprehensiveFinancialReport,
    salesInvoices: List<SalesInvoiceEntity>,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    onOpenSaleInvoice: (String) -> Unit
) {
    val ss = report.salesSummary
    val colors = LocalMamoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "ملخص المبيعات والتحصيل للفترة (${ss.invoiceCount} فاتورة)") {
            SummaryKeyValueRow("إجمالي المبيعات قبل الخصم", NumberFormatter.formatDualCurrency(ss.grossSalesUsd, report.exchangeRateUsed, digitStyle))
            SummaryKeyValueRow("الخصومات والمرتجعات", "خصم ${NumberFormatter.formatCurrency(ss.discountsUsd, CurrencyCode.USD, digitStyle)} | مرتجع ${NumberFormatter.formatCurrency(ss.returnsUsd, CurrencyCode.USD, digitStyle)}")
            SummaryKeyValueRow("إجمالي المبيعات (الصافي)", NumberFormatter.formatDualCurrency(ss.netSalesUsd, report.exchangeRateUsed, digitStyle), highlightColor = MaterialTheme.colorScheme.primary)
            SummaryKeyValueRow("المبيعات النقدية", NumberFormatter.formatCurrency(ss.cashSalesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("المبيعات الآجلة (الديون)", NumberFormatter.formatCurrency(ss.creditSalesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.warning)
            SummaryKeyValueRow("تحصيل ديون العملاء في الفترة", NumberFormatter.formatCurrency(ss.debtCollectionsInPeriodUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("إجمالي المبالغ المحصلة فعلياً", NumberFormatter.formatCurrency(ss.collectedFromCustomersUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            if (canViewProfits) {
                SummaryKeyValueRow("الربح النقدي المحقق فعلياً", NumberFormatter.formatDualCurrency(ss.grossProfitUsd, report.exchangeRateUsed, digitStyle), highlightColor = colors.profit)
                if (ss.realizedProfitFromDebtCollectionsUsd > 0.005) {
                    SummaryKeyValueRow(
                        "• منه ربح تحقق عند تحصيل الديون",
                        NumberFormatter.formatCurrency(ss.realizedProfitFromDebtCollectionsUsd, CurrencyCode.USD, digitStyle),
                        highlightColor = colors.profit
                    )
                }
                SummaryKeyValueRow("الربح المتوقع من المبيعات غير المحصلة", NumberFormatter.formatDualCurrency(ss.expectedProfitFromCreditUsd, report.exchangeRateUsed, digitStyle), highlightColor = colors.warning)
            }
        }

        if (ss.topSellingProducts.isNotEmpty()) {
            ReportSummaryCard(title = "الأصناف الأكثر مبيعاً وربحيتها") {
                ss.topSellingProducts.take(10).forEach { prod ->
                    ProductPerfRow(prod, digitStyle, canViewProfits, isSale = true)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }

        if (ss.leastSellingProducts.isNotEmpty()) {
            ReportSummaryCard(title = "الأصناف الأقل مبيعاً") {
                ss.leastSellingProducts.take(8).forEach { prod ->
                    ProductPerfRow(prod, digitStyle, canViewProfits, isSale = true)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }

        if (report.categoryProfits.isNotEmpty()) {
            CategoryProfitsCard(
                categories = report.categoryProfits,
                digitStyle = digitStyle,
                canViewProfits = canViewProfits
            )
        }

        if (ss.bestDays.isNotEmpty()) {
            ReportSummaryCard(title = "أفضل أيام البيع") {
                ss.bestDays.forEach { day ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(day.dateKey, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${day.invoiceCount} فاتورة", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(NumberFormatter.formatCurrency(day.totalSalesUsd, CurrencyCode.USD, digitStyle), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            if (canViewProfits) {
                                Text("ربح: ${NumberFormatter.formatCurrency(day.totalProfitUsd, CurrencyCode.USD, digitStyle)}", fontSize = 11.sp, color = colors.profit)
                            }
                        }
                    }
                }
            }
        }

        ReportSummaryCard(title = "فواتير المبيعات (${salesInvoices.size}) — اضغط للعرض") {
            if (salesInvoices.isEmpty()) {
                Text("لا توجد فواتير مبيع خلال الفترة المحددة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
            } else {
                salesInvoices.take(60).forEach { inv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenSaleInvoice(inv.id) }
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                            .testTag("sales_report_invoice_${inv.invoiceNumber}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("فاتورة #${inv.invoiceNumber} — ${inv.customerName}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${NumberFormatter.formatDateTime(inv.createdAt, digitStyle)} • ${inv.userName}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(NumberFormatter.formatCurrency(inv.totalUsd, CurrencyCode.USD, digitStyle), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text(
                                if (inv.remainingUsd > 0.01) "متبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, digitStyle)}" else "مدفوعة بالكامل",
                                fontSize = 10.5.sp,
                                color = if (inv.remainingUsd > 0.01) colors.warning else colors.profit
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
    }
}

@Composable
fun PurchasesReportSection(
    report: ComprehensiveFinancialReport,
    purchaseInvoices: List<PurchaseInvoiceEntity>,
    digitStyle: DigitStyle,
    canViewCostPrice: Boolean,
    onOpenPurchaseInvoice: (String) -> Unit
) {
    val ps = report.purchaseSummary
    val colors = LocalMamoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "ملخص المشتريات (${ps.invoiceCount} فاتورة)") {
            SummaryKeyValueRow("إجمالي المشتريات", if (canViewCostPrice) NumberFormatter.formatDualCurrency(ps.totalPurchasesUsd, report.exchangeRateUsed, digitStyle) else "***")
            SummaryKeyValueRow("المشتريات النقدية", NumberFormatter.formatCurrency(ps.cashPurchasesUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("المشتريات الآجلة", NumberFormatter.formatCurrency(ps.creditPurchasesUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("المدفوع للموردين", NumberFormatter.formatCurrency(ps.paidToSuppliersUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("المتبقي للموردين", NumberFormatter.formatCurrency(ps.remainingToSuppliersUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.loss)
            SummaryKeyValueRow("المرتجعات للموردين", NumberFormatter.formatCurrency(ps.supplierReturnsUsd, CurrencyCode.USD, digitStyle))
        }

        if (ps.topSuppliers.isNotEmpty()) {
            ReportSummaryCard(title = "الموردون خلال الفترة") {
                ps.topSuppliers.forEach { sup ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(sup.supplierName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${sup.invoiceCount} فاتورة شراء", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(NumberFormatter.formatCurrency(sup.totalPurchasedUsd, CurrencyCode.USD, digitStyle), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("متبقي: ${NumberFormatter.formatCurrency(sup.remainingUsd, CurrencyCode.USD, digitStyle)}", fontSize = 11.sp, color = if (sup.remainingUsd > 0) colors.loss else colors.profit)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }

        if (ps.topPurchasedProducts.isNotEmpty()) {
            ReportSummaryCard(title = "أكثر المنتجات شراءً وتكلفتها") {
                ps.topPurchasedProducts.take(10).forEach { prod ->
                    ProductPerfRow(prod, digitStyle, canViewCostPrice, isSale = false)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }

        ReportSummaryCard(title = "فواتير الشراء (${purchaseInvoices.size}) — اضغط لفتح الفاتورة") {
            if (purchaseInvoices.isEmpty()) {
                Text("لا توجد فواتير شراء في الفترة المحددة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
            } else {
                purchaseInvoices.take(60).forEach { inv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenPurchaseInvoice(inv.id) }
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                            .testTag("purchase_report_invoice_${inv.invoiceNumber}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("شراء #${inv.invoiceNumber} — ${inv.supplierName}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(NumberFormatter.formatDateTime(inv.createdAt, digitStyle), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(NumberFormatter.formatCurrency(inv.totalUsd, CurrencyCode.USD, digitStyle), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text(
                                "متبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, digitStyle)}",
                                fontSize = 10.5.sp,
                                color = if (inv.remainingUsd > 0.01) colors.loss else colors.profit
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
    }
}

@Composable
fun TrueProfitAccountingSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    canViewCostPrice: Boolean
) {
    if (!canViewProfits || !canViewCostPrice) {
        ReportSummaryCard(title = "الأرباح الحقيقية وتكلفة البضاعة") {
            Text(
                "هذا القسم متاح للمدير أو المستخدمين المخوّلين بعرض الأرباح وأسعار التكلفة فقط.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
        return
    }
    val pb = report.profitBreakdown
    val colors = LocalMamoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "قائمة الدخل والأرباح النقدية الحقيقية (الربح المحقق عند التحصيل)") {
            SummaryKeyValueRow("إجمالي المبيعات قبل الخصم", NumberFormatter.formatCurrency(pb.grossSalesUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("(-) الخصومات الممنوحة", NumberFormatter.formatCurrency(pb.discountsUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.warning)
            SummaryKeyValueRow("(-) مرتجعات المبيعات", NumberFormatter.formatCurrency(pb.salesReturnsUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.loss)
            SummaryKeyValueRow("(=) إجمالي المبيعات (الصافي)", NumberFormatter.formatDualCurrency(pb.netSalesUsd, report.exchangeRateUsed, digitStyle), highlightColor = MaterialTheme.colorScheme.primary)
            SummaryKeyValueRow("• المبيعات النقدية", NumberFormatter.formatCurrency(pb.cashSalesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("• المبيعات الآجلة (الديون)", NumberFormatter.formatCurrency(pb.creditSalesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.warning)
            SummaryKeyValueRow("• تحصيل ديون عملاء", NumberFormatter.formatCurrency(pb.debtCollectionsUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("(=) إجمالي المبالغ المحصلة فعلياً", NumberFormatter.formatCurrency(pb.totalCollectedCashUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("• إجمالي ديون العملاء المفتوحة", NumberFormatter.formatCurrency(pb.customerReceivablesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.warning)
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            SummaryKeyValueRow("(-) تكلفة البضاعة المحققة فعلياً (COGS)", NumberFormatter.formatDualCurrency(pb.movingWacCogsUsd, report.exchangeRateUsed, digitStyle), highlightColor = colors.warning)
            SummaryKeyValueRow(
                "(=) الربح النقدي المحقق فعلياً (هامش ${NumberFormatter.formatPercent(pb.grossMarginPercent, digitStyle)})",
                NumberFormatter.formatDualCurrency(pb.realizedGrossProfitUsd, report.exchangeRateUsed, digitStyle),
                highlightColor = if (pb.realizedGrossProfitUsd >= 0) colors.profit else colors.loss
            )
            SummaryKeyValueRow(
                "• تفصيل المحقق: مبيعات نقدية ${NumberFormatter.formatCurrency(pb.realizedProfitFromCashSalesUsd, CurrencyCode.USD, digitStyle)} | تحصيل ديون",
                NumberFormatter.formatCurrency(pb.realizedProfitFromDebtCollectionsUsd, CurrencyCode.USD, digitStyle),
                highlightColor = colors.profit
            )
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            SummaryKeyValueRow("(-) المصاريف التشغيلية الفعلية", NumberFormatter.formatCurrency(pb.operatingExpensesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.loss)
            SummaryKeyValueRow("(-) التالف والخسائر", NumberFormatter.formatCurrency(pb.operatingLossesUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.loss)
            SummaryKeyValueRow(
                "(=) صافي الربح النقدي بعد المصاريف (هامش ${NumberFormatter.formatPercent(pb.netMarginPercent, digitStyle)})",
                NumberFormatter.formatDualCurrency(pb.realizedNetProfitUsd, report.exchangeRateUsed, digitStyle),
                highlightColor = if (pb.realizedNetProfitUsd >= 0) colors.profit else colors.loss
            )
        }

        ReportSummaryCard(title = "فصل الربح النقدي المحقق عن المتوقع من الديون والأصول") {
            SummaryKeyValueRow("الربح النقدي المحقق فعلياً (بعد المصاريف)", NumberFormatter.formatCurrency(pb.realizedNetProfitUsd, CurrencyCode.USD, digitStyle), highlightColor = colors.profit)
            SummaryKeyValueRow("الربح المتوقع من المبيعات غير المحصلة (الديون)", NumberFormatter.formatDualCurrency(pb.expectedProfitFromUncollectedUsd, report.exchangeRateUsed, digitStyle), highlightColor = colors.warning)
            SummaryKeyValueRow("الربح المحاسبي الدفتري للفواتير (قبل التحصيل)", NumberFormatter.formatCurrency(pb.totalAccountingGrossProfitUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("قيمة المخزون بسعر التكلفة (أصل غير مصروف)", NumberFormatter.formatCurrency(report.capitalSheet.inventoryCostValueUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("قيمة المخزون بسعر البيع المتوقع", NumberFormatter.formatCurrency(pb.unrealizedInventoryRetailValueUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("الربح الكامن غير المحقق في المستودع", NumberFormatter.formatDualCurrency(pb.unrealizedInventoryPotentialProfitUsd, report.exchangeRateUsed, digitStyle), highlightColor = ExecutiveGold)
            Text(
                text = "ملاحظة محاسبية: الديون والمبيعات الآجلة غير المحصلة لا تدخل الصندوق ولا تُحسب كربح نقدي حقيقي؛ وعند السداد الجزئي أو الكامل يُحتسب الربح المحقق نسبياً في تاريخ التحصيل دون تكرار أي ربح مرتين. كما أن البضاعة المشتراة غير المباعة تبقى أصلاً في المخزون، والسحوبات الشخصية مفصولة عن المصاريف.",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (report.categoryProfits.isNotEmpty()) {
            CategoryProfitsCard(
                categories = report.categoryProfits,
                digitStyle = digitStyle,
                canViewProfits = canViewProfits
            )
        }

        report.momComparison?.let { mom ->
            PeriodComparisonCard(
                title = "مقارنة بالفترة / الشهر السابق (MoM)",
                comparison = mom,
                digitStyle = digitStyle,
                canViewProfits = canViewProfits
            )
        }

        report.yoyComparison?.let { yoy ->
            PeriodComparisonCard(
                title = "مقارنة مع نفس الفترة العام الماضي (YoY)",
                comparison = yoy,
                digitStyle = digitStyle,
                canViewProfits = canViewProfits
            )
        }
    }
}

@Composable
fun ReportSummaryCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.5.sp,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
fun SummaryKeyValueRow(
    label: String,
    value: String,
    highlightColor: Color? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = highlightColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ProductPerfRow(
    prod: ProductPerformanceMetric,
    digitStyle: DigitStyle,
    showMoney: Boolean,
    isSale: Boolean
) {
    val colors = LocalMamoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(prod.productName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(
                "${prod.categoryName} • الكمية: ${NumberFormatter.formatNumber(prod.quantityMoved, 1, digitStyle)} ${prod.unitName}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (showMoney) NumberFormatter.formatCurrency(prod.revenueOrCostUsd, CurrencyCode.USD, digitStyle) else "***",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
            if (isSale && showMoney) {
                Text(
                    "ربح: ${NumberFormatter.formatCurrency(prod.profitUsd, CurrencyCode.USD, digitStyle)} (${NumberFormatter.formatPercent(prod.marginPercent, digitStyle)})",
                    fontSize = 10.5.sp,
                    color = if (prod.profitUsd >= 0) colors.profit else colors.loss
                )
            }
        }
    }
}

private fun kpiIconFor(keyName: String): ImageVector = when (keyName) {
    "TOTAL_SALES" -> Icons.Filled.PointOfSale
    "TOTAL_PURCHASES" -> Icons.Filled.ShoppingBag
    "GROSS_PROFIT" -> Icons.AutoMirrored.Filled.ShowChart
    "NET_PROFIT" -> Icons.Filled.Star
    "OPERATING_EXPENSES" -> Icons.AutoMirrored.Filled.ReceiptLong
    "OWNER_WITHDRAWALS" -> Icons.Filled.Payments
    "CASH_RECEIVED" -> Icons.Filled.ArrowDownward
    "CASH_PAID" -> Icons.Filled.ArrowUpward
    "CUSTOMER_RECEIVABLES" -> Icons.Filled.CreditCard
    "SUPPLIER_PAYABLES" -> Icons.Filled.LocalShipping
    "CASH_BALANCE" -> Icons.Filled.AccountBalanceWallet
    "INVENTORY_VALUE" -> Icons.Filled.Inventory2
    "TOTAL_CAPITAL" -> Icons.Filled.AccountBalance
    "RETURNS_AND_DISCOUNTS" -> Icons.AutoMirrored.Filled.AssignmentReturn
    else -> Icons.Filled.AttachMoney
}
