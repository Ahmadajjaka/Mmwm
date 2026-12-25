package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.ui.theme.LocalMamoColors

data class ProductMonthlyMetric(
    val productId: String,
    val productName: String,
    val quantitySold: Double,
    val revenueUsd: Double,
    val profitUsd: Double
) {
    val marginPercent: Double
        get() = if (revenueUsd > 0.005) (profitUsd / revenueUsd) * 100.0 else 0.0
}

data class MonthlyProductInsights(
    val monthKey: String,
    val topSelling: List<ProductMonthlyMetric>,
    val lowestProfit: List<ProductMonthlyMetric>
)

fun computeMonthlyProductInsights(
    salesInvoices: List<SalesInvoiceEntity>,
    salesItems: List<SalesInvoiceItemEntity>,
    products: List<ProductEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    limit: Int = 5
): MonthlyProductInsights {
    val monthKey = NumberFormatter.todayDateKey(nowMillis).take(7)
    val monthInvoiceIds = salesInvoices
        .asSequence()
        .filter { !it.isCancelled && !it.isDeleted && NumberFormatter.todayDateKey(it.createdAt).startsWith(monthKey) }
        .map { it.id }
        .toSet()

    val productNames = products.associateBy({ it.id }, { it.name })
    val grouped = salesItems
        .filter { !it.isDeleted && it.invoiceId in monthInvoiceIds }
        .groupBy { it.productId }
        .map { (productId, lines) ->
            ProductMonthlyMetric(
                productId = productId,
                productName = productNames[productId] ?: lines.firstOrNull()?.productName.orEmpty(),
                quantitySold = lines.sumOf { it.quantity },
                revenueUsd = lines.sumOf { it.lineTotalUsd },
                profitUsd = lines.sumOf { it.lineProfitUsd }
            )
        }

    val topSelling = grouped
        .sortedWith(compareByDescending<ProductMonthlyMetric> { it.quantitySold }.thenByDescending { it.revenueUsd })
        .take(limit)

    val lowestProfit = grouped
        .filter { it.revenueUsd > 0.005 }
        .sortedWith(compareBy<ProductMonthlyMetric> { it.profitUsd }.thenBy { it.marginPercent })
        .take(limit)

    return MonthlyProductInsights(
        monthKey = monthKey,
        topSelling = topSelling,
        lowestProfit = lowestProfit
    )
}

@Composable
fun DashboardQuickActionsRow(
    onQuickExpense: () -> Unit,
    onDailyClosing: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onQuickExpense,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("dashboard_quick_expense_btn")
        ) {
            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("مصروف سريع", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
            onClick = onDailyClosing,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("dashboard_daily_closing_btn")
        ) {
            Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("إقفال اليوم", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun MonthlyProductInsightsCard(
    insights: MonthlyProductInsights,
    prefs: AppPreferences,
    canSeeProfit: Boolean,
    modifier: Modifier = Modifier
) {
    if (insights.topSelling.isEmpty() && insights.lowestProfit.isEmpty()) return
    val ext = LocalMamoColors.current
    var tab by remember { mutableIntStateOf(0) }
    val showLowProfit = canSeeProfit && tab == 1
    val displayed = if (showLowProfit) insights.lowestProfit else insights.topSelling

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("monthly_product_insights_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أداء أصناف الشهر (${insights.monthKey})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            if (canSeeProfit) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        leadingIcon = {
                            Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("الأكثر مبيعاً") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("insights_tab_top_selling")
                    )
                    FilterChip(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        leadingIcon = {
                            Icon(Icons.Filled.TrendingDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("الأقل ربحاً") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("insights_tab_lowest_profit")
                    )
                }
            }

            displayed.forEachIndexed { idx, metric ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (showLowProfit) ext.warningContainer else ext.profitContainer
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (showLowProfit) ext.warning else ext.profit,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = metric.productName.ifBlank { "صنف" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (showLowProfit) {
                            "${NumberFormatter.formatCurrency(metric.profitUsd, CurrencyCode.USD, prefs.digitStyle)} (${metric.marginPercent.toInt()}%)"
                        } else {
                            "× ${NumberFormatter.formatNumber(metric.quantitySold, 0, prefs.digitStyle)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (showLowProfit) ext.warning else ext.profit
                    )
                }
                if (idx < displayed.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}
