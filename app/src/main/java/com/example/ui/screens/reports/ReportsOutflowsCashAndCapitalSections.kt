package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.OtherAssetEntity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.LocalMamoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhereMoneyWentSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle
) {
    val colors = LocalMamoColors.current
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    val filteredMovements = remember(report.moneyMovements, selectedCategory) {
        if (selectedCategory == null) report.moneyMovements
        else report.moneyMovements.filter { it.category == selectedCategory }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "أين ذهبت الأموال؟ (9 بنود صرف معتمدة)") {
            Text(
                text = "تصنيف كامل للمصاريف التشغيلية وسحوبات المالك الشخصية (مفصولة عن أرباح المتجر).",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            report.outflowCategories.forEach { cat ->
                val active = selectedCategory == cat.category
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(
                        1.dp,
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    onClick = { selectedCategory = if (active) null else cat.category },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("outflow_category_${cat.category}")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(cat.category, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                if (cat.isWithdrawal) {
                                    Surface(color = colors.warningContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            "خارج المصاريف",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.warning,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                "${NumberFormatter.formatCurrency(cat.totalUsd, CurrencyCode.USD, digitStyle)} (${NumberFormatter.formatPercent(cat.sharePercent, digitStyle)})",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp,
                                color = if (cat.totalUsd > 0) colors.loss else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (cat.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = if (cat.isWithdrawal) colors.warning else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                        )
                        Text(
                            "${cat.count} حركة مسجلة • يعادل ${NumberFormatter.formatCurrency(cat.totalSyp, CurrencyCode.SYP, digitStyle)}",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        ReportSummaryCard(
            title = if (selectedCategory == null) {
                "سجل الحركات المفصل (${filteredMovements.size})"
            } else {
                "حركات بند: $selectedCategory (${filteredMovements.size})"
            }
        ) {
            if (selectedCategory != null) {
                TextButton(onClick = { selectedCategory = null }) {
                    Text("إظهار جميع الفئات (9)")
                }
            }
            if (filteredMovements.isEmpty()) {
                Text("لا توجد حركات صرف مسجلة في هذا التصنيف خلال الفترة.", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                filteredMovements.forEach { m ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(m.category, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                NumberFormatter.formatDualCurrencyExact(m.amountUsd, m.amountSyp, digitStyle),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.5.sp,
                                color = if (m.type == "WITHDRAWAL") colors.warning else colors.loss
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(NumberFormatter.formatDateTime(m.timestamp, digitStyle), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(m.recordedByName, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                if (m.paymentMethod == "CASH") "نقدي" else m.paymentMethod,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (!m.attachmentName.isNullOrBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(12.dp))
                                    Text(m.attachmentName, fontSize = 10.sp)
                                }
                            }
                        }
                        if (!m.note.isNullOrBlank()) {
                            Text("البيان: ${m.note}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                }
            }
        }
    }
}

@Composable
fun CashFlowStatementSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle
) {
    val cf = report.cashFlow
    val colors = LocalMamoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "قائمة التدفقات النقدية الحقيقية (الكاش الفعلي)") {
            Text(
                text = "تستثني المبيعات والمشتريات الآجلة غير المدفوعة حتى يتم تحصيلها أو سدادها نقداً، مع منع الازدواج.",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            cf.lines.forEach { line ->
                val color = if (line.isInflow) colors.profit else colors.loss
                val sign = if (line.isInflow) "+" else "-"
                SummaryKeyValueRow(
                    label = line.label,
                    value = "$sign ${NumberFormatter.formatDualCurrencyExact(line.amountUsd, line.amountSyp, digitStyle)}",
                    highlightColor = color
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            SummaryKeyValueRow("إجمالي التدفقات الداخلة", NumberFormatter.formatCurrency(cf.totalInflowsUsd, CurrencyCode.USD, digitStyle), colors.profit)
            SummaryKeyValueRow("إجمالي التدفقات الخارجة", NumberFormatter.formatCurrency(cf.totalOutflowsUsd, CurrencyCode.USD, digitStyle), colors.loss)
            SummaryKeyValueRow(
                "صافي التدفق النقدي للفترة",
                NumberFormatter.formatDualCurrency(cf.netPeriodCashFlowUsd, report.exchangeRateUsed, digitStyle),
                if (cf.netPeriodCashFlowUsd >= 0) colors.profit else colors.loss
            )
            SummaryKeyValueRow(
                "الرصيد الختامي الفعلي في الصندوق",
                NumberFormatter.formatDualCurrency(cf.closingCashUsd, report.exchangeRateUsed, digitStyle),
                ExecutiveGold
            )
        }

        if (cf.latestClosingActualUsd != null) {
            ReportSummaryCard(title = "آخر إغلاق وجرد صندوق مسجّل") {
                SummaryKeyValueRow("المعدود الفعلي عند الإغلاق", NumberFormatter.formatCurrency(cf.latestClosingActualUsd, CurrencyCode.USD, digitStyle))
                cf.latestClosingVarianceUsd?.let { v ->
                    SummaryKeyValueRow(
                        "فارق إغلاق الصندوق",
                        NumberFormatter.formatCurrency(v, CurrencyCode.USD, digitStyle),
                        if (kotlin.math.abs(v) < 0.01) colors.profit else colors.warning
                    )
                }
            }
        }

        if (report.cashClosingsInPeriod.isNotEmpty()) {
            ReportSummaryCard(title = "سجل الإغلاقات اليومية خلال الفترة (${report.cashClosingsInPeriod.size})") {
                report.cashClosingsInPeriod.forEach { cc ->
                    val diffColor = when {
                        kotlin.math.abs(cc.varianceUsd) < 0.01 -> colors.profit
                        cc.varianceUsd < 0 -> colors.loss
                        else -> colors.warning
                    }
                    SummaryKeyValueRow(
                        label = "${cc.closingDateKey} • ${cc.closedByUserName} (متوقع ${NumberFormatter.formatCurrency(cc.expectedCashUsd, CurrencyCode.USD, digitStyle)})",
                        value = "فعلي ${NumberFormatter.formatCurrency(cc.actualCountedUsd, CurrencyCode.USD, digitStyle)} | فارق ${NumberFormatter.formatCurrency(cc.varianceUsd, CurrencyCode.USD, digitStyle)}",
                        highlightColor = diffColor
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CapitalAndBalanceSheetSection(
    report: ComprehensiveFinancialReport,
    otherAssets: List<OtherAssetEntity>,
    digitStyle: DigitStyle,
    canViewCostPrice: Boolean,
    isAdmin: Boolean,
    onAddOtherAsset: (String, String, Double, CurrencyCode, String?) -> Unit,
    onDeleteOtherAsset: (String) -> Unit
) {
    val bs = report.capitalSheet
    val colors = LocalMamoColors.current
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "الميزانية العمومية ورأس المال") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    if (bs.equationBalanced) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = if (bs.equationBalanced) colors.profit else colors.warning,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (bs.equationBalanced) "المعادلة المحاسبية متوازنة: الأصول = الالتزامات + الملكية ✓" else "المعادلة قيد المراجعة",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (bs.equationBalanced) colors.profit else colors.warning
                )
            }
            Spacer(Modifier.height(6.dp))
            Text("أولاً: الأصول", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            SummaryKeyValueRow("رصيد الصندوق النقدي", NumberFormatter.formatCurrency(bs.cashBalanceUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("قيمة المخزون بالتكلفة", if (canViewCostPrice) NumberFormatter.formatCurrency(bs.inventoryCostValueUsd, CurrencyCode.USD, digitStyle) else "***")
            SummaryKeyValueRow("ذمم الزبائن المدينة (لنا)", NumberFormatter.formatCurrency(bs.customerReceivablesUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("الأصول والمعدات الأخرى", NumberFormatter.formatCurrency(bs.otherAssetsUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("إجمالي الأصول", NumberFormatter.formatDualCurrency(bs.totalAssetsUsd, report.exchangeRateUsed, digitStyle), colors.profit)

            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text("ثانياً: الالتزامات وحقوق الملكية", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            SummaryKeyValueRow("ديون الموردين علينا (التزامات)", NumberFormatter.formatCurrency(bs.supplierPayablesUsd, CurrencyCode.USD, digitStyle), colors.loss)
            SummaryKeyValueRow("رأس المال المدفوع الصافي", NumberFormatter.formatCurrency(bs.paidInCapitalUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("الأرباح المتراكمة", NumberFormatter.formatCurrency(bs.accumulatedNetProfitUsd, CurrencyCode.USD, digitStyle))
            SummaryKeyValueRow("(-) السحوبات الشخصية التراكمية", NumberFormatter.formatCurrency(bs.cumulativeWithdrawalsUsd, CurrencyCode.USD, digitStyle), colors.warning)
            SummaryKeyValueRow("صافي رأس المال وحقوق الملكية الحالي", NumberFormatter.formatDualCurrency(bs.netCapitalEquityUsd, report.exchangeRateUsed, digitStyle), ExecutiveGold)
        }

        ReportSummaryCard(title = "الأصول الأخرى والمعدات (${otherAssets.size})") {
            if (isAdmin) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_other_asset_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("إضافة أصل أو معدات للميزانية")
                }
            }
            if (otherAssets.isEmpty()) {
                Text("لا توجد أصول إضافية مسجلة (معدات، ديكور، تأمين محل...).", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                otherAssets.forEach { asset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(asset.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${asset.assetType} • ${asset.note ?: "أصل متجر"}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(NumberFormatter.formatCurrency(asset.amountUsd, CurrencyCode.USD, digitStyle), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            if (isAdmin) {
                                IconButton(
                                    onClick = { onDeleteOtherAsset(asset.id) },
                                    modifier = Modifier.testTag("delete_other_asset_${asset.id}")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف الأصل", tint = colors.loss)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var assetType by remember { mutableStateOf("معدات") }
        var currency by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        val types = listOf("معدات", "أثاث وديكور", "آليات", "ودائع وتأمين", "أخرى")

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("إضافة أصل للمركز المالي", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الأصل (مثلاً: ميزان إلكتروني / رفوف)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { t ->
                            FilterChip(
                                selected = assetType == t,
                                onClick = { assetType = t },
                                label = { Text(t, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("القيمة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(selected = currency == CurrencyCode.USD, onClick = { currency = CurrencyCode.USD }, label = { Text("USD") })
                        FilterChip(selected = currency == CurrencyCode.SYP, onClick = { currency = CurrencyCode.SYP }, label = { Text("SYP") })
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظة (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (name.isNotBlank() && amt > 0.0) {
                            onAddOtherAsset(name, assetType, amt, currency, note.ifBlank { null })
                            showAddDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_other_asset_btn")
                ) {
                    Text("حفظ الأصل")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
