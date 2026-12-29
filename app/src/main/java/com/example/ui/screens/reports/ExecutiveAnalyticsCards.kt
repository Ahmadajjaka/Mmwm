package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.export.WhatsAppShareHelper
import com.example.core.export.WhatsAppShareRequest
import com.example.data.local.dao.SupplierPurchaseSummaryRow
import com.example.domain.engine.DebtAgingBucketKey
import com.example.domain.engine.DebtAgingSummary
import com.example.domain.engine.MonthOverMonthComparison
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.OverdueDebtorRow
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import kotlin.math.abs

@Composable
fun MonthOverMonthComparisonCard(
    comparison: MonthOverMonthComparison,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    Surface(
        color = ext.darkElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ext.darkBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mom_comparison_card")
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VibrantEmerald.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.CompareArrows,
                                contentDescription = null,
                                tint = VibrantEmerald,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "مقارنة الشهر بالشهر السابق",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "${comparison.currentMonthLabel} مقابل ${comparison.previousMonthLabel}",
                            color = Color(0xFFB7E4D3),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MomMetricTile(
                    title = "المبيعات",
                    currentText = NumberFormatter.formatCurrency(comparison.currentSalesUsd, CurrencyCode.USD, digitStyle),
                    previousText = NumberFormatter.formatCurrency(comparison.previousSalesUsd, CurrencyCode.USD, digitStyle),
                    deltaPercent = comparison.salesDeltaPercent,
                    isPositiveOrFlat = comparison.salesDeltaUsd >= 0.0,
                    digitStyle = digitStyle,
                    modifier = Modifier.weight(1f)
                )
                if (canViewProfits) {
                    MomMetricTile(
                        title = "الأرباح",
                        currentText = NumberFormatter.formatCurrency(comparison.currentProfitUsd, CurrencyCode.USD, digitStyle),
                        previousText = NumberFormatter.formatCurrency(comparison.previousProfitUsd, CurrencyCode.USD, digitStyle),
                        deltaPercent = comparison.profitDeltaPercent,
                        isPositiveOrFlat = comparison.profitDeltaUsd >= 0.0,
                        digitStyle = digitStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
                MomMetricTile(
                    title = "الفواتير",
                    currentText = NumberFormatter.formatNumber(comparison.currentInvoiceCount.toDouble(), 0, digitStyle),
                    previousText = NumberFormatter.formatNumber(comparison.previousInvoiceCount.toDouble(), 0, digitStyle),
                    deltaPercent = comparison.invoiceDeltaPercent,
                    isPositiveOrFlat = comparison.invoiceDeltaCount >= 0,
                    digitStyle = digitStyle,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MomMetricTile(
    title: String,
    currentText: String,
    previousText: String,
    deltaPercent: Double?,
    isPositiveOrFlat: Boolean,
    digitStyle: DigitStyle,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    val accent = if (isPositiveOrFlat) VibrantEmerald else Color(0xFFFF6B6B)
    val badgeText = when {
        deltaPercent == null -> "جديد"
        abs(deltaPercent) < 0.05 -> "0%"
        else -> {
            val sign = if (deltaPercent > 0) "+" else "-"
            "$sign${NumberFormatter.formatNumber(abs(deltaPercent), 1, digitStyle)}%"
        }
    }

    Surface(
        color = ext.darkCanvasStart,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.8.dp, ext.darkBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, color = Color(0xFFB7E4D3), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                currentText,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "السابق: $previousText",
                color = Color(0xFF9EB3C8),
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (isPositiveOrFlat) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(badgeText, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DebtAgingReportCard(
    summary: DebtAgingSummary,
    digitStyle: DigitStyle,
    storeName: String = "خردوات المامو",
    storePhone: String = "",
    onRemindDebtor: ((OverdueDebtorRow) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val hasAlert = summary.overdueOver30Count > 0

    Surface(
        color = ext.darkElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (hasAlert) 1.4.dp else 1.dp,
            color = if (hasAlert) Color(0xFFFF6B6B).copy(alpha = 0.65f) else ext.darkBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("debt_aging_report_card")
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (hasAlert) Color(0xFFFF6B6B).copy(alpha = 0.18f) else HeroOrangeCta.copy(alpha = 0.18f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = if (hasAlert) Color(0xFFFF6B6B) else HeroOrangeCta,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "تقرير أعمار الديون",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "إجمالي الذمم المفتوحة: ${NumberFormatter.formatCurrency(summary.totalOpenUsd, CurrencyCode.USD, digitStyle)} (${NumberFormatter.formatNumber(summary.totalOpenCount.toDouble(), 0, digitStyle)})",
                            color = Color(0xFFB7E4D3),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (hasAlert) {
                Surface(
                    color = Color(0xFFFF6B6B).copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.9.dp, Color(0xFFFF6B6B).copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_aging_overdue_alert")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = "تنبيه ديون متأخرة",
                            tint = Color(0xFFFF8585),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "تنبيه: ${NumberFormatter.formatNumber(summary.overdueOver30Count.toDouble(), 0, digitStyle)} ذمة متأخرة أكثر من 30 يوماً بإجمالي ${NumberFormatter.formatCurrency(summary.overdueOver30Usd, CurrencyCode.USD, digitStyle)}",
                            color = Color(0xFFFFD6D6),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            if (summary.totalOpenCount == 0) {
                Text(
                    text = "لا توجد ذمم عملاء مفتوحة حالياً.",
                    color = Color(0xFFB7E4D3),
                    fontSize = 12.sp
                )
            } else {
                summary.buckets.forEach { bucket ->
                    val barColor = when (bucket.key) {
                        DebtAgingBucketKey.DAYS_0_7 -> VibrantEmerald
                        DebtAgingBucketKey.DAYS_8_30 -> ExecutiveGold
                        DebtAgingBucketKey.DAYS_31_60 -> HeroOrangeCta
                        DebtAgingBucketKey.DAYS_60_PLUS -> Color(0xFFFF6B6B)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${bucket.key.labelAr} (${NumberFormatter.formatNumber(bucket.count.toDouble(), 0, digitStyle)})",
                                color = if (bucket.key.isOverdueAlert && bucket.count > 0) Color(0xFFFFC1C1) else Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = NumberFormatter.formatCurrency(bucket.totalUsd, CurrencyCode.USD, digitStyle),
                                color = barColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (bucket.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = barColor,
                            trackColor = ext.darkCanvasStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }

                if (summary.overdueDebtors.isNotEmpty()) {
                    HorizontalDivider(color = ext.darkBorder.copy(alpha = 0.7f))
                    Text(
                        text = "أبرز المتأخرين (+30 يوم)",
                        color = Color(0xFFFFC1C1),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    summary.overdueDebtors.take(4).forEach { debtor ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    debtor.partyName,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "تأخير ${NumberFormatter.formatNumber(debtor.oldestDays.toDouble(), 0, digitStyle)} يوم • ${NumberFormatter.formatNumber(debtor.openCount.toDouble(), 0, digitStyle)} دفعة",
                                    color = Color(0xFFB7E4D3),
                                    fontSize = 10.sp
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    NumberFormatter.formatCurrency(debtor.totalOverdueUsd, CurrencyCode.USD, digitStyle),
                                    color = Color(0xFFFF8585),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        if (onRemindDebtor != null) {
                                            onRemindDebtor(debtor)
                                        } else {
                                            val msg = WhatsAppShareHelper.buildOverdueDebtReminderText(
                                                debtorName = debtor.partyName,
                                                overdueAmountUsd = debtor.totalOverdueUsd,
                                                oldestDays = debtor.oldestDays,
                                                openCount = debtor.openCount,
                                                storeName = storeName,
                                                storePhone = storePhone,
                                                digitStyle = digitStyle
                                            )
                                            WhatsAppShareHelper.shareToWhatsApp(
                                                context,
                                                WhatsAppShareRequest(
                                                    pdfFile = null,
                                                    messageText = msg,
                                                    chooserTitle = "إرسال تذكير سداد عبر واتساب"
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("debt_remind_whatsapp_${debtor.partyId.ifBlank { debtor.partyName }}")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = VibrantEmerald.copy(alpha = 0.2f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Chat,
                                                contentDescription = "تذكير واتساب لـ ${debtor.partyName}",
                                                tint = VibrantEmerald,
                                                modifier = Modifier.size(18.dp)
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

@Composable
fun TopSuppliersSummaryCard(
    suppliers: List<SupplierPurchaseSummaryRow>,
    digitStyle: DigitStyle,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    Surface(
        color = ext.darkElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ext.darkBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_suppliers_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ExecutiveGold.copy(alpha = 0.16f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.LocalShipping,
                            contentDescription = null,
                            tint = ExecutiveGold,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "الموردون الأكثر تعاملاً والذمم",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "مجمّع مباشرة من فواتير الشراء النشطة",
                        color = Color(0xFFB7E4D3),
                        fontSize = 11.sp
                    )
                }
            }

            if (suppliers.isEmpty()) {
                Text(
                    text = "لا توجد فواتير شراء مسجلة بعد لعرض ملخص الموردين.",
                    color = Color(0xFFB7E4D3),
                    fontSize = 12.sp
                )
            } else {
                val maxTotal = suppliers.maxOfOrNull { it.totalPurchasedUsd }?.takeIf { it > 0.0 } ?: 1.0
                suppliers.forEachIndexed { idx, row ->
                    val hasPayable = row.totalRemainingUsd > 0.01
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .background(ExecutiveGold.copy(alpha = 0.18f), CircleShape)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        color = ExecutiveGold,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        row.supplierName,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${NumberFormatter.formatNumber(row.invoiceCount.toDouble(), 0, digitStyle)} فاتورة",
                                        color = Color(0xFF9EB3C8),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    NumberFormatter.formatCurrency(row.totalPurchasedUsd, CurrencyCode.USD, digitStyle),
                                    color = VibrantEmerald,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    if (hasPayable) {
                                        "متبقي: ${NumberFormatter.formatCurrency(row.totalRemainingUsd, CurrencyCode.USD, digitStyle)}"
                                    } else {
                                        "مسدد بالكامل"
                                    },
                                    color = if (hasPayable) HeroOrangeCta else Color(0xFFB7E4D3),
                                    fontSize = 10.sp,
                                    fontWeight = if (hasPayable) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (row.totalPurchasedUsd / maxTotal).toFloat().coerceIn(0f, 1f) },
                            color = ExecutiveGold,
                            trackColor = ext.darkCanvasStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                    if (idx < suppliers.lastIndex) {
                        HorizontalDivider(color = ext.darkBorder.copy(alpha = 0.4f))
                    }
                }
            }
        }
    }
}
