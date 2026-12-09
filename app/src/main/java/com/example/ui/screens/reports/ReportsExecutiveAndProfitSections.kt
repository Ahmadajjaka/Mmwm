package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.domain.model.ProductPerformanceMetric
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveCharcoalElevated
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.theme.LocalMamoColors
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExecutiveKpiDashboardSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    canViewCostPrice: Boolean,
    onKpiClick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Luxury Charcoal + Gold Executive Banner
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ExecutiveCharcoal,
            border = BorderStroke(1.2.dp, ExecutiveGold.copy(alpha = 0.6f)),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.horizontalGradient(
                            listOf(ExecutiveCharcoal, ExecutiveCharcoalElevated, Color(0xFF1E222E))
                        )
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = report.periodTitle,
                        color = ExecutiveGoldSoft,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Surface(
                        color = ExecutiveGold.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.8.dp, ExecutiveGold.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "اضغط على أي مؤشر للتفاصيل",
                            color = ExecutiveGoldSoft,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "${report.dateRangeLabel}  •  سعر الصرف المعتمد: ${NumberFormatter.formatNumber(report.exchangeRateUsed, 0, digitStyle)} ل.س",
                    color = Color(0xFFCBD5E1),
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
private fun LuxuryKpiCard(
    kpi: KpiCardMetric,
    digitStyle: DigitStyle,
    redacted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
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
        color = ExecutiveCharcoalElevated,
        border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.38f)),
        shadowElevation = 5.dp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("kpi_card_${kpi.keyName}")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF191E29), ExecutiveCharcoal)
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
                        .background(ExecutiveGold.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = kpi.titleAr, tint = ExecutiveGold, modifier = Modifier.size(18.dp))
                }
                Icon(Icons.Filled.TouchApp, contentDescription = null, tint = ExecutiveGold.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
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
                color = Color(0xFF94A3B8),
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
                    color = Color(0xFF94A3B8),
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
