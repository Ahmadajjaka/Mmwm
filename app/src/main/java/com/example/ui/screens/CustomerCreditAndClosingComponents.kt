package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SaleCartItem
import com.example.ui.theme.LocalMamoColors

enum class CreditLimitLevel {
    NONE,
    OK,
    NEAR_LIMIT,
    EXCEEDED
}

data class CreditLimitEvaluation(
    val level: CreditLimitLevel,
    val currentBalanceUsd: Double,
    val newDebtAddedUsd: Double,
    val projectedBalanceUsd: Double,
    val creditLimitUsd: Double?,
    val usageRatio: Float
)

fun evaluateCreditLimitStatus(
    customer: CustomerEntity?,
    projectedDebtAddedUsd: Double
): CreditLimitEvaluation {
    if (customer == null) {
        return CreditLimitEvaluation(
            level = CreditLimitLevel.NONE,
            currentBalanceUsd = 0.0,
            newDebtAddedUsd = projectedDebtAddedUsd.coerceAtLeast(0.0),
            projectedBalanceUsd = 0.0,
            creditLimitUsd = null,
            usageRatio = 0f
        )
    }
    val current = customer.currentBalanceUsd.coerceAtLeast(0.0)
    val added = projectedDebtAddedUsd.coerceAtLeast(0.0)
    val projected = current + added
    val limit = customer.creditLimitUsd?.takeIf { it > 0.0 }
        ?: return CreditLimitEvaluation(
            level = CreditLimitLevel.NONE,
            currentBalanceUsd = current,
            newDebtAddedUsd = added,
            projectedBalanceUsd = projected,
            creditLimitUsd = null,
            usageRatio = 0f
        )

    val ratio = (projected / limit).toFloat().coerceAtLeast(0f)
    val level = when {
        projected > limit + 0.005 -> CreditLimitLevel.EXCEEDED
        ratio >= 0.80f -> CreditLimitLevel.NEAR_LIMIT
        else -> CreditLimitLevel.OK
    }
    return CreditLimitEvaluation(
        level = level,
        currentBalanceUsd = current,
        newDebtAddedUsd = added,
        projectedBalanceUsd = projected,
        creditLimitUsd = limit,
        usageRatio = ratio.coerceIn(0f, 1f)
    )
}

@Composable
fun CreditLimitWarningBanner(
    customerName: String,
    evaluation: CreditLimitEvaluation,
    prefs: AppPreferences,
    modifier: Modifier = Modifier
) {
    val limit = evaluation.creditLimitUsd ?: return
    if (evaluation.level != CreditLimitLevel.NEAR_LIMIT && evaluation.level != CreditLimitLevel.EXCEEDED) {
        return
    }
    val ext = LocalMamoColors.current
    val isExceeded = evaluation.level == CreditLimitLevel.EXCEEDED
    val accent = if (isExceeded) ext.loss else ext.warning
    val container = if (isExceeded) ext.lossContainer else ext.warningContainer
    val title = if (isExceeded) {
        "تحذير: تجاوز سقف الدين للزبون $customerName"
    } else {
        "تنبيه: اقتراب من سقف الدين للزبون $customerName"
    }
    val details = "الحالي: ${NumberFormatter.formatCurrency(evaluation.currentBalanceUsd, CurrencyCode.USD, prefs.digitStyle)}" +
        " • المتوقع: ${NumberFormatter.formatCurrency(evaluation.projectedBalanceUsd, CurrencyCode.USD, prefs.digitStyle)}" +
        " • السقف: ${NumberFormatter.formatCurrency(limit, CurrencyCode.USD, prefs.digitStyle)}"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isExceeded) "credit_limit_exceeded_banner" else "credit_limit_near_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun CustomerCreditProgressBar(
    customer: CustomerEntity,
    prefs: AppPreferences,
    modifier: Modifier = Modifier
) {
    val eval = evaluateCreditLimitStatus(customer, 0.0)
    val limit = eval.creditLimitUsd ?: return
    val ext = LocalMamoColors.current
    val accent = when (eval.level) {
        CreditLimitLevel.EXCEEDED -> ext.loss
        CreditLimitLevel.NEAR_LIMIT -> ext.warning
        else -> ext.profit
    }
    val pct = ((eval.currentBalanceUsd / limit) * 100.0).toInt().coerceAtLeast(0)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "سقف الدين: ${NumberFormatter.formatCurrency(limit, CurrencyCode.USD, prefs.digitStyle)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$pct% مستخدم",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        LinearProgressIndicator(
            progress = { eval.usageRatio },
            color = accent,
            trackColor = accent.copy(alpha = 0.16f),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}

data class DailyClosingSummary(
    val dateKey: String,
    val salesCount: Int,
    val totalSalesUsd: Double,
    val totalCollectedUsd: Double,
    val totalCreditAddedUsd: Double,
    val totalExpensesUsd: Double,
    val totalWithdrawalsUsd: Double,
    val totalProfitUsd: Double,
    val netCashInDrawerUsd: Double,
    val exchangeRate: Double
)

fun computeDailyClosingSummary(
    dateKey: String,
    salesInvoices: List<SalesInvoiceEntity>,
    expenses: List<ExpenseEntity>,
    withdrawals: List<OwnerWithdrawalEntity>,
    exchangeRate: Double
): DailyClosingSummary {
    val daySales = salesInvoices.filter {
        !it.isCancelled && !it.isDeleted && NumberFormatter.todayDateKey(it.createdAt) == dateKey
    }
    val dayExpenses = expenses.filter {
        !it.isDeleted && NumberFormatter.todayDateKey(it.expenseDateAt) == dateKey
    }
    val dayWithdrawals = withdrawals.filter {
        !it.isDeleted && NumberFormatter.todayDateKey(it.withdrawalDateAt) == dateKey
    }
    val totalSalesUsd = daySales.sumOf { it.totalUsd }
    val totalCollectedUsd = daySales.sumOf { it.paidUsd }
    val totalCreditAddedUsd = daySales.sumOf { it.remainingUsd.coerceAtLeast(0.0) }
    val totalExpensesUsd = dayExpenses.sumOf { it.amountUsd }
    val totalWithdrawalsUsd = dayWithdrawals.sumOf { it.amountUsd }
    val totalProfitUsd = daySales.sumOf { it.totalProfitUsd }
    val netCashUsd = totalCollectedUsd - totalExpensesUsd - totalWithdrawalsUsd

    return DailyClosingSummary(
        dateKey = dateKey,
        salesCount = daySales.size,
        totalSalesUsd = totalSalesUsd,
        totalCollectedUsd = totalCollectedUsd,
        totalCreditAddedUsd = totalCreditAddedUsd,
        totalExpensesUsd = totalExpensesUsd,
        totalWithdrawalsUsd = totalWithdrawalsUsd,
        totalProfitUsd = totalProfitUsd,
        netCashInDrawerUsd = netCashUsd,
        exchangeRate = exchangeRate
    )
}

@Composable
fun DailyClosingReportDialog(
    summary: DailyClosingSummary,
    prefs: AppPreferences,
    canSeeProfit: Boolean,
    onPrintThermal: () -> Unit,
    onSharePdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("daily_closing_report_dialog"),
        title = {
            Text("ملخص إقفال الصندوق (${summary.dateKey})", fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClosingMetricRow("عدد فواتير البيع", "${summary.salesCount}", MaterialTheme.colorScheme.onSurface)
                ClosingMetricRow(
                    "إجمالي المبيعات",
                    NumberFormatter.formatDualCurrency(summary.totalSalesUsd, summary.exchangeRate, prefs.digitStyle),
                    MaterialTheme.colorScheme.primary
                )
                ClosingMetricRow(
                    "المحصّل نقداً",
                    NumberFormatter.formatCurrency(summary.totalCollectedUsd, CurrencyCode.USD, prefs.digitStyle),
                    ext.profit
                )
                ClosingMetricRow(
                    "مبيعات آجلة (ديون جديدة)",
                    NumberFormatter.formatCurrency(summary.totalCreditAddedUsd, CurrencyCode.USD, prefs.digitStyle),
                    ext.warning
                )
                ClosingMetricRow(
                    "المصاريف اليومية",
                    "-${NumberFormatter.formatCurrency(summary.totalExpensesUsd, CurrencyCode.USD, prefs.digitStyle)}",
                    ext.loss
                )
                ClosingMetricRow(
                    "السحوبات الشخصية",
                    "-${NumberFormatter.formatCurrency(summary.totalWithdrawalsUsd, CurrencyCode.USD, prefs.digitStyle)}",
                    ext.loss
                )
                HorizontalDivider()
                ClosingMetricRow(
                    "صافي النقد في الصندوق",
                    NumberFormatter.formatDualCurrency(summary.netCashInDrawerUsd, summary.exchangeRate, prefs.digitStyle),
                    if (summary.netCashInDrawerUsd >= 0) ext.profit else ext.loss,
                    emphasized = true
                )
                if (canSeeProfit) {
                    ClosingMetricRow(
                        "إجمالي ربح الفواتير اليوم",
                        NumberFormatter.formatCurrency(summary.totalProfitUsd, CurrencyCode.USD, prefs.digitStyle),
                        ext.profit
                    )
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onPrintThermal,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("daily_closing_print_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("طباعة حرارية", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSharePdf,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("daily_closing_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة PDF", maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 48.dp)
                ) {
                    Text("إغلاق")
                }
            }
        }
    )
}

@Composable
private fun ClosingMetricRow(
    label: String,
    value: String,
    valueColor: Color,
    emphasized: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (emphasized) 4.dp else 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (emphasized) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasized) FontWeight.ExtraBold else FontWeight.Medium
        )
        Text(
            text = value,
            style = if (emphasized) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

data class BelowCostLineItem(
    val productId: String,
    val productName: String,
    val unitSellUsd: Double,
    val unitCostUsd: Double,
    val lineLossUsd: Double
)

data class BelowCostEvaluation(
    val items: List<BelowCostLineItem>,
    val totalLossUsd: Double
) {
    val hasBelowCostItems: Boolean get() = items.isNotEmpty()
}

fun evaluateBelowCostCartItems(
    cart: List<SaleCartItem>,
    exchangeRate: Double
): BelowCostEvaluation {
    val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
    val flagged = mutableListOf<BelowCostLineItem>()
    for (item in cart) {
        if (item.costPriceInUsd <= 0.0001 || item.quantity <= 0.0) continue
        val effectiveUnitSell = if (item.discountAmount > 0.0) {
            (item.unitPrice - item.discountAmount / item.quantity).coerceAtLeast(0.0)
        } else {
            item.unitPrice
        }
        val unitSellUsd = CurrencyConverter.toUsd(effectiveUnitSell, item.priceCurrency, safeRate)
        if (unitSellUsd < item.costPriceInUsd - 0.005) {
            val lossUsd = (item.costPriceInUsd - unitSellUsd) * item.quantity
            flagged += BelowCostLineItem(
                productId = item.productId,
                productName = item.productName,
                unitSellUsd = unitSellUsd,
                unitCostUsd = item.costPriceInUsd,
                lineLossUsd = lossUsd
            )
        }
    }
    return BelowCostEvaluation(
        items = flagged,
        totalLossUsd = flagged.sumOf { it.lineLossUsd }
    )
}

@Composable
fun BelowCostWarningBanner(
    evaluation: BelowCostEvaluation,
    prefs: AppPreferences,
    modifier: Modifier = Modifier,
    testTag: String = "pos_below_cost_warning_banner"
) {
    if (!evaluation.hasBelowCostItems) return
    val ext = LocalMamoColors.current
    val namesText = evaluation.items.joinToString("، ") { it.productName }
    val lossText = NumberFormatter.formatCurrency(evaluation.totalLossUsd, CurrencyCode.USD, prefs.digitStyle)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ext.lossContainer,
        border = BorderStroke(1.dp, ext.loss.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "تحذير البيع بأقل من سعر الشراء",
                tint = ext.loss,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "تنبيه فوري: بيع بأقل من سعر الشراء (خسارة تقديرية $lossText)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = ext.loss
                )
                Text(
                    text = "الأصناف: $namesText",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.loss.copy(alpha = 0.9f)
                )
            }
        }
    }
}

enum class InvoiceMarginGuardLevel {
    SAFE,
    LOW_MARGIN,
    LOSS
}

data class InvoiceMarginGuardEvaluation(
    val level: InvoiceMarginGuardLevel,
    val netTotalUsd: Double,
    val totalCostUsd: Double,
    val discountUsd: Double,
    val estimatedProfitUsd: Double,
    val marginPercent: Double
) {
    val shouldWarn: Boolean get() = level != InvoiceMarginGuardLevel.SAFE
}

fun evaluateInvoiceMarginGuard(
    cart: List<SaleCartItem>,
    invoiceDiscountInCurrency: Double,
    displayCurrency: CurrencyCode,
    exchangeRate: Double,
    warningMarginPercent: Double = 5.0
): InvoiceMarginGuardEvaluation {
    val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
    val safeDiscount = invoiceDiscountInCurrency.coerceAtLeast(0.0)
    if (cart.isEmpty() || safeDiscount <= 0.0001) {
        return InvoiceMarginGuardEvaluation(
            level = InvoiceMarginGuardLevel.SAFE,
            netTotalUsd = 0.0,
            totalCostUsd = 0.0,
            discountUsd = 0.0,
            estimatedProfitUsd = 0.0,
            marginPercent = 0.0
        )
    }

    val subtotalUsd = cart.sumOf { item ->
        val lineOrig = (item.unitPrice * item.quantity - item.discountAmount).coerceAtLeast(0.0)
        CurrencyConverter.toUsd(lineOrig, item.priceCurrency, safeRate)
    }
    val totalCostUsd = cart.sumOf { item ->
        if (item.costPriceInUsd > 0.0 && item.quantity > 0.0) item.costPriceInUsd * item.quantity else 0.0
    }
    if (totalCostUsd <= 0.0001) {
        return InvoiceMarginGuardEvaluation(
            level = InvoiceMarginGuardLevel.SAFE,
            netTotalUsd = subtotalUsd,
            totalCostUsd = 0.0,
            discountUsd = CurrencyConverter.toUsd(safeDiscount, displayCurrency, safeRate),
            estimatedProfitUsd = 0.0,
            marginPercent = 0.0
        )
    }

    val discountUsd = CurrencyConverter.toUsd(safeDiscount, displayCurrency, safeRate)
    val netTotalUsd = (subtotalUsd - discountUsd).coerceAtLeast(0.0)
    val estimatedProfitUsd = netTotalUsd - totalCostUsd
    val marginPercent = if (netTotalUsd > 0.0001) (estimatedProfitUsd / netTotalUsd) * 100.0 else -100.0
    val level = when {
        estimatedProfitUsd < -0.005 -> InvoiceMarginGuardLevel.LOSS
        marginPercent < warningMarginPercent -> InvoiceMarginGuardLevel.LOW_MARGIN
        else -> InvoiceMarginGuardLevel.SAFE
    }
    return InvoiceMarginGuardEvaluation(
        level = level,
        netTotalUsd = netTotalUsd,
        totalCostUsd = totalCostUsd,
        discountUsd = discountUsd,
        estimatedProfitUsd = estimatedProfitUsd,
        marginPercent = marginPercent
    )
}

@Composable
fun InvoiceProfitGuardBanner(
    evaluation: InvoiceMarginGuardEvaluation,
    prefs: AppPreferences,
    modifier: Modifier = Modifier,
    testTag: String = "invoice_profit_guard_banner"
) {
    if (!evaluation.shouldWarn) return
    val ext = LocalMamoColors.current
    val isLoss = evaluation.level == InvoiceMarginGuardLevel.LOSS
    val containerColor = if (isLoss) ext.lossContainer else ext.warningContainer
    val contentColor = if (isLoss) ext.loss else ext.warning
    val profitText = NumberFormatter.formatCurrency(
        kotlin.math.abs(evaluation.estimatedProfitUsd),
        CurrencyCode.USD,
        prefs.digitStyle
    )
    val marginText = NumberFormatter.formatNumber(evaluation.marginPercent, 1, prefs.digitStyle)
    val discText = NumberFormatter.formatCurrency(evaluation.discountUsd, CurrencyCode.USD, prefs.digitStyle)
    val headline = if (isLoss) {
        "حماية الربح: الخصم ($discText) يسبب خسارة صافية تقديرية $profitText"
    } else {
        "حماية الربح: الخصم ($discText) خفّض هامش الفاتورة إلى $marginText%"
    }
    val subline = "صافي البيع: ${NumberFormatter.formatCurrency(evaluation.netTotalUsd, CurrencyCode.USD, prefs.digitStyle)} • التكلفة: ${NumberFormatter.formatCurrency(evaluation.totalCostUsd, CurrencyCode.USD, prefs.digitStyle)}"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "تنبيه حماية الربح",
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = contentColor
                )
                Text(
                    text = subline,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.9f)
                )
            }
        }
    }
}


