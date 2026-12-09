package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CategoryProfitMetric
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PeriodComparisonMetric
import com.example.domain.model.PeriodComparisonSummary
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.LocalMamoColors
import kotlin.math.abs

@Composable
fun PeriodComparisonCard(
    title: String,
    comparison: PeriodComparisonSummary,
    digitStyle: DigitStyle,
    canViewProfits: Boolean
) {
    val metrics = listOfNotNull(
        comparison.salesComparison,
        comparison.purchasesComparison,
        if (canViewProfits) comparison.grossProfitComparison else null,
        if (canViewProfits) comparison.netProfitComparison else null,
        comparison.collectedCashComparison,
        comparison.expensesComparison
    )
    if (metrics.isEmpty()) return

    ReportSummaryCard(title = title) {
        Text(
            text = "مقارنة مع: ${comparison.previousPeriodLabel}",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        metrics.forEach { m ->
            ComparisonMetricRow(m, digitStyle)
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        }
    }
}

@Composable
private fun ComparisonMetricRow(
    metric: PeriodComparisonMetric,
    digitStyle: DigitStyle
) {
    val colors = LocalMamoColors.current
    val isExpense = metric.label.contains("المصاريف")
    val positiveGood = if (isExpense) metric.deltaUsd <= 0.0 else metric.deltaUsd >= 0.0
    val deltaColor = if (abs(metric.deltaUsd) < 0.01) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else if (positiveGood) {
        colors.profit
    } else {
        colors.loss
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(metric.label, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text(
                "السابق: ${NumberFormatter.formatCurrency(metric.previousUsd, CurrencyCode.USD, digitStyle)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                NumberFormatter.formatCurrency(metric.currentUsd, CurrencyCode.USD, digitStyle),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
            val pct = metric.deltaPercent
            val up = metric.deltaUsd >= 0.0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(
                    if (up) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = null,
                    tint = deltaColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = buildString {
                        append(if (up) "+" else "-")
                        append(NumberFormatter.formatCurrency(abs(metric.deltaUsd), CurrencyCode.USD, digitStyle))
                        if (pct != null) {
                            append(" (${if (pct >= 0) "+" else "-"}${NumberFormatter.formatPercent(abs(pct), digitStyle)})")
                        }
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = deltaColor
                )
            }
        }
    }
}

@Composable
fun CategoryProfitsCard(
    categories: List<CategoryProfitMetric>,
    digitStyle: DigitStyle,
    canViewProfits: Boolean
) {
    if (categories.isEmpty()) return
    val colors = LocalMamoColors.current
    ReportSummaryCard(title = "الأرباح والمبيعات حسب الفئة (${categories.size})") {
        categories.forEach { cat ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cat.categoryName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            "الكمية: ${NumberFormatter.formatNumber(cat.soldQuantity, 1, digitStyle)} • حصة ${NumberFormatter.formatPercent(cat.sharePercent, digitStyle)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            NumberFormatter.formatCurrency(cat.revenueUsd, CurrencyCode.USD, digitStyle),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                        if (canViewProfits) {
                            Text(
                                "ربح: ${NumberFormatter.formatCurrency(cat.realizedProfitUsd, CurrencyCode.USD, digitStyle)} (${NumberFormatter.formatPercent(cat.marginPercent, digitStyle)})",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (cat.realizedProfitUsd >= 0) colors.profit else colors.loss
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { (cat.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = ExecutiveGold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            }
        }
    }
}

@Composable
fun EmployeePerformanceReportSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle,
    canViewProfits: Boolean
) {
    val colors = LocalMamoColors.current
    val items = report.employeePerformances
    Column(
        modifier = Modifier.testTag("employee_performance_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ReportSummaryCard(title = "تقارير أداء العمال والرقابة (${items.size})") {
            Text(
                text = "تحليل حقيقي لمبيعات وتحصيل ومرتجعات وخصومات كل موظف مقترناً بمؤشرات الرقابة وسجل التدقيق خلال الفترة.",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (items.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "لا توجد عمليات مسجلة للموظفين خلال هذه الفترة.",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items.forEach { emp ->
            val hasWarnings = emp.unusualAuditCount > 0 || emp.sensitiveAuditCount >= 3
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (emp.unusualAuditCount > 0) colors.loss.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("employee_perf_card_${emp.userId}")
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(emp.userName, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                                Text(
                                    if (emp.role == "ADMIN") "المدير الإداري" else "موظف / بائع",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            color = if (hasWarnings) colors.loss.copy(alpha = 0.14f) else colors.profitContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (emp.unusualAuditCount > 0) {
                                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = colors.loss, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    text = "${emp.invoiceCount} فاتورة • ${emp.unusualAuditCount} تنبيه",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasWarnings) colors.loss else colors.profit
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    SummaryKeyValueRow("صافي المبيعات", NumberFormatter.formatCurrency(emp.salesUsd, CurrencyCode.USD, digitStyle), MaterialTheme.colorScheme.primary)
                    SummaryKeyValueRow("التحصيل النقدي الفعلي", NumberFormatter.formatCurrency(emp.cashCollectedUsd, CurrencyCode.USD, digitStyle), colors.profit)
                    SummaryKeyValueRow("المبيعات الآجلة", NumberFormatter.formatCurrency(emp.creditSalesUsd, CurrencyCode.USD, digitStyle), colors.warning)
                    if (canViewProfits) {
                        SummaryKeyValueRow("الربح النقدي المحقق", NumberFormatter.formatCurrency(emp.realizedProfitUsd, CurrencyCode.USD, digitStyle), colors.profit)
                    }
                    SummaryKeyValueRow(
                        "المرتجعات (${emp.returnsCount}) / الخصومات",
                        "${NumberFormatter.formatCurrency(emp.returnsUsd, CurrencyCode.USD, digitStyle)} / ${NumberFormatter.formatCurrency(emp.discountGivenUsd, CurrencyCode.USD, digitStyle)}",
                        if (emp.returnsUsd > 0.0 || emp.discountGivenUsd > 0.0) colors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SummaryKeyValueRow(
                        "الرقابة والتدقيق (حساسة / غير اعتيادية)",
                        "${emp.sensitiveAuditCount} حساسة • ${emp.unusualAuditCount} غير اعتيادية",
                        if (emp.unusualAuditCount > 0) colors.loss else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "التقييم: ${emp.evaluationSummary}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (emp.unusualAuditCount > 0) colors.loss else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
