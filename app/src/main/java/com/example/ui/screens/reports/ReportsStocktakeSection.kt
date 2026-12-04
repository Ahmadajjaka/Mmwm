package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.StocktakeDraftRow
import com.example.domain.model.SupportedStocktakeUnit
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.StocktakeFilter
import kotlin.math.abs

private val DEFAULT_STOCKTAKE_UNITS = listOf(
    "قطعة", "كرتون", "دستة", "سطل", "غالون", "برميل", "شوال", "متر"
)

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.warehouseStocktakeItems(
    report: ComprehensiveFinancialReport,
    rows: List<StocktakeDraftRow>,
    filteredCount: Int,
    hasMoreRows: Boolean,
    sessions: List<StocktakeSessionEntity>,
    activeFilter: StocktakeFilter,
    query: String,
    digitStyle: DigitStyle,
    canViewCostPrice: Boolean,
    onFilterChange: (StocktakeFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onCountChange: (String, String) -> Unit,
    onUnitChange: (String, String) -> Unit,
    onResetInputs: () -> Unit,
    onRequestFinishStocktake: () -> Unit,
    onLoadMoreRows: () -> Unit,
    onOpenSessionDetails: (StocktakeSessionEntity) -> Unit
) {
    item(key = "stocktake_header_summary") {
        val colors = LocalMamoColors.current
        val varianceRows = remember(rows) { rows.filter { abs(it.differenceQty) > 0.0001 } }
        val totalShortageUsd = remember(varianceRows) {
            varianceRows.filter { it.differenceValueUsd < 0 }.sumOf { abs(it.differenceValueUsd) }
        }
        val totalSurplusUsd = remember(varianceRows) {
            varianceRows.filter { it.differenceValueUsd > 0 }.sumOf { it.differenceValueUsd }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ReportSummaryCard(title = "الجرد الشامل للمستودع وتقييم المخزون") {
                SummaryKeyValueRow("إجمالي الأصناف النشطة", "${report.totalProductsCount} صنف")
                SummaryKeyValueRow("أصناف نافدة (الكمية ≤ 0)", "${report.lowStockProductsCount} صنف", if (report.lowStockProductsCount > 0) colors.loss else colors.profit)
                SummaryKeyValueRow("أصناف وصلت لحد الطلب", "${report.reorderAlertProductsCount} صنف", if (report.reorderAlertProductsCount > 0) colors.warning else colors.profit)
                SummaryKeyValueRow("أصناف راكدة (+30 يوم دون بيع)", "${report.stagnantProductsCount} صنف")
                if (canViewCostPrice) {
                    SummaryKeyValueRow("قيمة المخزون بالتكلفة", NumberFormatter.formatDualCurrency(report.capitalSheet.inventoryCostValueUsd, report.exchangeRateUsed, digitStyle), ExecutiveGold)
                }
                SummaryKeyValueRow("فروقات الجرد الحالية (${varianceRows.size} صنف)", "عجز: ${NumberFormatter.formatCurrency(totalShortageUsd, CurrencyCode.USD, digitStyle)} | زيادة: ${NumberFormatter.formatCurrency(totalSurplusUsd, CurrencyCode.USD, digitStyle)}")

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onRequestFinishStocktake,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stocktake_finish_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إنهاء وحفظ الجرد")
                    }
                    OutlinedButton(
                        onClick = onResetInputs,
                        modifier = Modifier.testTag("stocktake_reset_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "إعادة ضبط الجرد")
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("ابحث بالاسم، رمز الصنف SKU، أو الباركود") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stocktake_search_input")
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StocktakeFilter.entries.forEach { f ->
                    FilterChip(
                        selected = activeFilter == f,
                        onClick = { onFilterChange(f) },
                        label = { Text(f.labelAr, fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("stocktake_filter_${f.name}")
                    )
                }
            }

            Text(
                text = "المعروض: ${rows.size} من أصل $filteredCount صنف",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (rows.isEmpty()) {
        item(key = "stocktake_empty") {
            ReportSummaryCard(title = "نتائج الجرد") {
                Text("لا توجد أصناف مطابقة للفلتر أو البحث المحدد.", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        items(items = rows, key = { it.productId }) { row ->
            StocktakeDraftRowCard(
                row = row,
                digitStyle = digitStyle,
                canViewCostPrice = canViewCostPrice,
                onCountChange = onCountChange,
                onUnitChange = onUnitChange
            )
        }
        if (hasMoreRows) {
            item(key = "stocktake_load_more") {
                OutlinedButton(
                    onClick = onLoadMoreRows,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stocktake_load_more_btn")
                ) {
                    Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("عرض المزيد (+50 صنفاً) — المتبقي ${(filteredCount - rows.size).coerceAtLeast(0)}")
                }
            }
        }
    }

    if (sessions.isNotEmpty()) {
        item(key = "stocktake_sessions_history") {
            val colors = LocalMamoColors.current
            ReportSummaryCard(title = "سجل جلسات الجرد السابقة (${sessions.size})") {
                sessions.take(20).forEach { sess ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSessionDetails(sess) }
                            .padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sess.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${NumberFormatter.formatDateTime(sess.createdAt, digitStyle)} • ${sess.performedByUserName} • ${sess.varianceItemsCount} فارق",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (sess.statusMode == "RECONCILED") colors.profitContainer else colors.warningContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (sess.statusMode == "RECONCILED") "معتمد ومسوّى" else "معاينة محفوظة",
                                color = if (sess.statusMode == "RECONCILED") colors.profit else colors.warning,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StocktakeDraftRowCard(
    row: StocktakeDraftRow,
    digitStyle: DigitStyle,
    canViewCostPrice: Boolean,
    onCountChange: (String, String) -> Unit,
    onUnitChange: (String, String) -> Unit
) {
    val colors = LocalMamoColors.current
    val diffColor = when {
        row.differenceQty < -0.0001 -> colors.loss
        row.differenceQty > 0.0001 -> colors.profit
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val diffLabel = when {
        row.differenceQty < -0.0001 -> "عجز ${NumberFormatter.formatNumber(abs(row.differenceQty), 2, digitStyle)} ${row.baseUnit}"
        row.differenceQty > 0.0001 -> "زيادة +${NumberFormatter.formatNumber(row.differenceQty, 2, digitStyle)} ${row.baseUnit}"
        else -> "مطابق ✓"
    }
    val availableUnits = remember(row.baseUnit, row.wholesaleUnit) {
        (listOf(row.baseUnit, row.wholesaleUnit) + DEFAULT_STOCKTAKE_UNITS)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                abs(row.differenceQty) > 0.0001 -> diffColor.copy(alpha = 0.5f)
                row.isOutOfStock -> colors.loss.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stocktake_row_${row.sku}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(row.productName, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Text(
                        "SKU: ${row.sku} • ${row.categoryName} • المتاح دفترياً: ${NumberFormatter.formatNumber(row.systemQty, 2, digitStyle)} ${row.baseUnit}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(color = diffColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = diffLabel,
                        color = diffColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = row.countedQtyInputText,
                    onValueChange = { onCountChange(row.productId, it) },
                    label = { Text("العدد الفعلي (${row.selectedUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stocktake_qty_input_${row.sku}")
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "بالوحدة الأساسية: ${NumberFormatter.formatNumber(row.countedBaseQty, 2, digitStyle)} ${row.baseUnit}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (canViewCostPrice) {
                        Text(
                            "تكلفة: ${NumberFormatter.formatCurrency(row.unitCostUsd, CurrencyCode.USD, digitStyle)} | مفرق: ${NumberFormatter.formatCurrency(row.retailPriceUsd, CurrencyCode.USD, digitStyle)}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                availableUnits.forEach { unitLabel ->
                    FilterChip(
                        selected = row.selectedUnit == unitLabel,
                        onClick = { onUnitChange(row.productId, unitLabel) },
                        label = { Text(unitLabel, fontSize = 10.5.sp) }
                    )
                }
            }
        }
    }
}

@Composable
fun StocktakeConfirmDialog(
    report: ComprehensiveFinancialReport,
    rows: List<StocktakeDraftRow>,
    digitStyle: DigitStyle,
    isAdmin: Boolean,
    onConfirmSave: (title: String, applyReconciliation: Boolean, note: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMamoColors.current
    val varianceRows = remember(rows) { rows.filter { abs(it.differenceQty) > 0.0001 } }
    val totalShortageUsd = remember(varianceRows) {
        varianceRows.filter { it.differenceValueUsd < 0 }.sumOf { abs(it.differenceValueUsd) }
    }
    val totalSurplusUsd = remember(varianceRows) {
        varianceRows.filter { it.differenceValueUsd > 0 }.sumOf { it.differenceValueUsd }
    }
    var sessionTitle by remember { mutableStateOf("جرد المستودع - ${report.periodTitle}") }
    var sessionNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اعتماد وحفظ نتيجة الجرد الفعلي", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "عدد الأصناف التي بها فروقات: ${varianceRows.size} صنف",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    "العجز المالي: ${NumberFormatter.formatCurrency(totalShortageUsd, CurrencyCode.USD, digitStyle)} • الزيادة المالية: ${NumberFormatter.formatCurrency(totalSurplusUsd, CurrencyCode.USD, digitStyle)}",
                    fontSize = 12.sp,
                    color = if (totalShortageUsd > 0) colors.loss else colors.profit
                )
                OutlinedTextField(
                    value = sessionTitle,
                    onValueChange = { sessionTitle = it },
                    label = { Text("عنوان جلسة الجرد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sessionNote,
                    onValueChange = { sessionNote = it },
                    label = { Text("ملاحظات الجرد (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "اختر بين حفظ معاينة الجرد فقط للمراجعة، أو اعتماد التسوية لتعديل كميات المخزون الفعلية وتسجيل حركات المخزن.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                if (isAdmin) {
                    Button(
                        onClick = {
                            onConfirmSave(sessionTitle, true, sessionNote.ifBlank { null })
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.profit),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stocktake_reconcile_btn")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اعتماد وتسوية المخزون وتسجيل الفروقات")
                    }
                }
                OutlinedButton(
                    onClick = {
                        onConfirmSave(sessionTitle, false, sessionNote.ifBlank { null })
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stocktake_preview_save_btn")
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("معاينة وحفظ الجرد فقط (دون تعديل المخزون)")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) { Text("إلغاء") }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarehouseStocktakeSection(
    report: ComprehensiveFinancialReport,
    rows: List<StocktakeDraftRow>,
    sessions: List<StocktakeSessionEntity>,
    activeFilter: StocktakeFilter,
    query: String,
    digitStyle: DigitStyle,
    canViewCostPrice: Boolean,
    isAdmin: Boolean,
    onFilterChange: (StocktakeFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onCountChange: (String, String) -> Unit,
    onUnitChange: (String, String) -> Unit,
    onResetInputs: () -> Unit,
    onSaveSession: (title: String, applyReconciliation: Boolean, note: String?) -> Unit,
    onOpenSessionDetails: (StocktakeSessionEntity) -> Unit,
    filteredCount: Int = rows.size,
    hasMoreRows: Boolean = false,
    onLoadMoreRows: () -> Unit = {}
) {
    var showConfirmModal by remember { mutableStateOf(false) }
    val varianceRows = remember(rows) { rows.filter { abs(it.differenceQty) > 0.0001 } }
    val colors = LocalMamoColors.current
    val totalShortageUsd = remember(varianceRows) { varianceRows.filter { it.differenceValueUsd < 0 }.sumOf { abs(it.differenceValueUsd) } }
    val totalSurplusUsd = remember(varianceRows) { varianceRows.filter { it.differenceValueUsd > 0 }.sumOf { it.differenceValueUsd } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "الجرد الشامل للمستودع وتقييم المخزون") {
            SummaryKeyValueRow("إجمالي الأصناف النشطة", "${report.totalProductsCount} صنف")
            SummaryKeyValueRow("أصناف نافدة (الكمية ≤ 0)", "${report.lowStockProductsCount} صنف", if (report.lowStockProductsCount > 0) colors.loss else colors.profit)
            SummaryKeyValueRow("أصناف وصلت لحد الطلب", "${report.reorderAlertProductsCount} صنف", if (report.reorderAlertProductsCount > 0) colors.warning else colors.profit)
            SummaryKeyValueRow("أصناف راكدة (+30 يوم دون بيع)", "${report.stagnantProductsCount} صنف")
            if (canViewCostPrice) {
                SummaryKeyValueRow("قيمة المخزون بالتكلفة", NumberFormatter.formatDualCurrency(report.capitalSheet.inventoryCostValueUsd, report.exchangeRateUsed, digitStyle), ExecutiveGold)
            }
            SummaryKeyValueRow("فروقات الجرد الحالية (${varianceRows.size} صنف)", "عجز: ${NumberFormatter.formatCurrency(totalShortageUsd, CurrencyCode.USD, digitStyle)} | زيادة: ${NumberFormatter.formatCurrency(totalSurplusUsd, CurrencyCode.USD, digitStyle)}")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { showConfirmModal = true },
                    modifier = Modifier.weight(1f).testTag("stocktake_finish_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إنهاء وحفظ الجرد")
                }
                OutlinedButton(
                    onClick = onResetInputs,
                    modifier = Modifier.testTag("stocktake_reset_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "إعادة ضبط الجرد")
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("ابحث بالاسم، رمز الصنف SKU، أو الباركود") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("stocktake_search_input")
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StocktakeFilter.entries.forEach { f ->
                FilterChip(
                    selected = activeFilter == f,
                    onClick = { onFilterChange(f) },
                    label = { Text(f.labelAr, fontSize = 11.5.sp) },
                    modifier = Modifier.testTag("stocktake_filter_${f.name}")
                )
            }
        }

        rows.take(150).forEach { row ->
            StocktakeDraftRowCard(
                row = row,
                digitStyle = digitStyle,
                canViewCostPrice = canViewCostPrice,
                onCountChange = onCountChange,
                onUnitChange = onUnitChange
            )
        }
        if (hasMoreRows) {
            OutlinedButton(
                onClick = onLoadMoreRows,
                modifier = Modifier.fillMaxWidth().testTag("stocktake_load_more_btn")
            ) {
                Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("عرض المزيد (+50 صنفاً) — المتبقي ${(filteredCount - rows.size).coerceAtLeast(0)}")
            }
        }
    }

    if (showConfirmModal) {
        StocktakeConfirmDialog(
            report = report,
            rows = rows,
            digitStyle = digitStyle,
            isAdmin = isAdmin,
            onConfirmSave = onSaveSession,
            onDismiss = { showConfirmModal = false }
        )
    }
}

@Composable
fun StocktakeSessionDetailDialog(
    session: StocktakeSessionEntity,
    items: List<StocktakeItemEntity>,
    digitStyle: DigitStyle,
    onDismiss: () -> Unit
) {
    val colors = LocalMamoColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(session.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "الحالة: ${if (session.statusMode == "RECONCILED") "معتمد ومسوّى" else "معاينة فقط"} • الفروقات: ${session.varianceItemsCount}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()
                items.filter { abs(it.differenceQty) > 0.0001 }.ifEmpty { items.take(30) }.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.productName, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            Text(
                                "دفتري: ${NumberFormatter.formatNumber(item.systemQty, 1, digitStyle)} | فعلي: ${NumberFormatter.formatNumber(item.countedQtyInBaseUnit, 1, digitStyle)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            NumberFormatter.formatCurrency(item.differenceValueUsd, CurrencyCode.USD, digitStyle),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (item.differenceQty < 0) colors.loss else colors.profit
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
