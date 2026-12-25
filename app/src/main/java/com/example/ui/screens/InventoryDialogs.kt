package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.RepricePreviewItem
import com.example.domain.model.SupportedProductUnits
import java.util.Locale

@Composable
internal fun MultiAddProductsDialog(
    categories: List<CategoryEntity>,
    onSaveAll: (List<ProductEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultCatId = categories.firstOrNull()?.id.orEmpty()
    val rows = remember { mutableStateListOf(Triple("", "1.0", "1.5")) }
    var defaultRetailUnit by remember { mutableStateOf("قطعة") }
    var defaultWholesaleUnit by remember { mutableStateOf("كرتون") }
    var defaultUnitsPerWholesale by remember { mutableStateOf("12") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة متعددة سريعة (بالدولار)") },
        text = {
            Column(
                modifier = Modifier.height(380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("الوحدات الافتراضية للدفعة (أو اكتب وحدة مخصصة):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UnitSelectorField(
                        label = "مفرق",
                        value = defaultRetailUnit,
                        presetUnits = SupportedProductUnits.RETAIL_UNITS,
                        secondaryPresetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                        testTagPrefix = "multi_retail_unit",
                        onValueChange = { defaultRetailUnit = it },
                        modifier = Modifier.weight(1f)
                    )
                    UnitSelectorField(
                        label = "جملة",
                        value = defaultWholesaleUnit,
                        presetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                        secondaryPresetUnits = SupportedProductUnits.RETAIL_UNITS,
                        testTagPrefix = "multi_wholesale_unit",
                        onValueChange = { defaultWholesaleUnit = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = defaultUnitsPerWholesale,
                    onValueChange = { defaultUnitsPerWholesale = it },
                    label = { Text("عدد المفرق في وحدة الجملة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                rows.forEachIndexed { idx, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = row.first,
                            onValueChange = { rows[idx] = row.copy(first = it) },
                            label = { Text("الاسم") },
                            modifier = Modifier.weight(1.5f)
                        )
                        OutlinedTextField(
                            value = row.second,
                            onValueChange = { rows[idx] = row.copy(second = it) },
                            label = { Text("شراء$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = row.third,
                            onValueChange = { rows[idx] = row.copy(third = it) },
                            label = { Text("بيع$") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
                OutlinedButton(
                    onClick = { rows.add(Triple("", "1.0", "1.5")) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("+ سطر جديد")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val rUnit = defaultRetailUnit.trim().ifBlank { "قطعة" }
                val wUnit = defaultWholesaleUnit.trim().ifBlank { "كرتون" }
                val upw = defaultUnitsPerWholesale.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
                val list = rows.filter { it.first.isNotBlank() }.mapIndexed { i, r ->
                    val cost = r.second.toDoubleOrNull() ?: 0.0
                    val sell = r.third.toDoubleOrNull() ?: cost
                    ProductEntity(
                        name = r.first.trim(),
                        sku = "BULK-${System.currentTimeMillis()}-$i",
                        categoryId = defaultCatId,
                        retailUnit = rUnit,
                        wholesaleUnit = wUnit,
                        unitsPerWholesale = upw,
                        purchasePrice = cost,
                        wholesalePrice = sell,
                        retailPrice = sell,
                        quantity = 10.0,
                        createdBy = "ADMIN"
                    )
                }
                if (list.isNotEmpty()) onSaveAll(list)
            }) { Text("حفظ الكل") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BatchRepriceDialog(
    categories: List<CategoryEntity>,
    preview: List<RepricePreviewItem>,
    onPreview: (String?, Double) -> Unit,
    onApply: (String?, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCatId by remember { mutableStateOf<String?>(null) }
    var catExpanded by remember { mutableStateOf(false) }
    var pctText by remember { mutableStateOf("10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إعادة تسعير جماعية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    val label = if (selectedCatId == null) "كل المخزون"
                    else categories.firstOrNull { it.id == selectedCatId }?.name ?: "كل المخزون"
                    OutlinedTextField(
                        value = label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("النطاق") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        DropdownMenuItem(text = { Text("كل المخزون") }, onClick = { selectedCatId = null; catExpanded = false })
                        categories.forEach { c ->
                            DropdownMenuItem(text = { Text(c.name) }, onClick = { selectedCatId = c.id; catExpanded = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = pctText,
                    onValueChange = { pctText = it },
                    label = { Text("نسبة التعديل % (موجب للزيادة أو سالب للتخفيض)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onPreview(selectedCatId, pctText.toDoubleOrNull() ?: 0.0) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("معاينة قبل التأكيد") }

                if (preview.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.height(160.dp)) {
                        items(preview.take(25)) { item ->
                            Text(
                                "${item.name}: ${String.format(Locale.US, "%.2f", item.oldRetailPrice)} ← ${String.format(Locale.US, "%.2f", item.newRetailPrice)} ${item.retailCurrency}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(selectedCatId, pctText.toDoubleOrNull() ?: 0.0) }) {
                Text("تطبيق التعديل")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
internal fun StocktakeDialog(
    product: ProductEntity,
    onConfirm: (Double, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var actualQty by remember { mutableStateOf(product.quantity.toString()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جرد المخزون: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الكمية الدفترية الحالية: ${product.quantity} ${product.retailUnit}")
                OutlinedTextField(
                    value = actualQty,
                    onValueChange = { actualQty = it },
                    label = { Text("الكمية الفعلية المعدودة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ملاحظة الجرد (اختياري)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { actualQty.toDoubleOrNull()?.let { onConfirm(it, note) } },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) { Text("تثبيت الجرد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
internal fun LowStockThresholdDialog(
    prefs: AppPreferences,
    onSave: (Double, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var thresholdText by remember {
        mutableStateOf(
            if (prefs.lowStockThreshold % 1.0 == 0.0) prefs.lowStockThreshold.toInt().toString()
            else prefs.lowStockThreshold.toString()
        )
    }
    var applyGlobally by remember { mutableStateOf(prefs.applyGlobalLowStockThreshold) }
    var applyToAllProducts by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ضبط حد النقص (إعادة الطلب)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "حدّد حد الكمية الذي ينبّهك في لوحة التحكم عند انخفاض المخزون.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text("الحد الأدنى للكمية") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inventory_threshold_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تطبيق موحد على لوحة التحكم والتنبيهات", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = applyGlobally,
                        onCheckedChange = { applyGlobally = it },
                        modifier = Modifier.testTag("inventory_threshold_global_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تحديث الحد في كل الأصناف الحالية", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = applyToAllProducts,
                        onCheckedChange = { applyToAllProducts = it },
                        modifier = Modifier.testTag("inventory_threshold_apply_all_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = thresholdText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0)
                        ?: prefs.lowStockThreshold
                    onSave(value, applyGlobally, applyToAllProducts)
                },
                modifier = Modifier.testTag("inventory_threshold_save_btn")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
