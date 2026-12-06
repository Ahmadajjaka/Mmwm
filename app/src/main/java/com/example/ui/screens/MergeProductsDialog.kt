package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.data.local.entity.ProductEntity
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeProductsDialog(
    products: List<ProductEntity>,
    exchangeRate: Double,
    onConfirmMerge: (
        primaryId: String,
        secondaryId: String,
        updatedRetailPrice: Double?,
        updatedRetailCurrency: CurrencyCode?,
        updatedWholesalePrice: Double?,
        updatedWholesaleCurrency: CurrencyCode?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var primaryId by remember { mutableStateOf(products.firstOrNull()?.id.orEmpty()) }
    var secondaryId by remember { mutableStateOf(products.getOrNull(1)?.id.orEmpty()) }
    var primaryExpanded by remember { mutableStateOf(false) }
    var secondaryExpanded by remember { mutableStateOf(false) }

    val primary = products.firstOrNull { it.id == primaryId }
    val secondary = products.firstOrNull { it.id == secondaryId }

    var overrideSellPrices by remember { mutableStateOf(false) }
    var retailPriceText by remember(primaryId) { mutableStateOf(primary?.retailPrice?.toString().orEmpty()) }
    var wholesalePriceText by remember(primaryId) { mutableStateOf(primary?.wholesalePrice?.toString().orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MergeType, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("دمج صنفين واحتساب متوسط السعر")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "عند شراء نفس المادة بسعر مختلف وإدراجها كصنفين، يمكنك دمجهما في صنف واحد بجمع الكميتين وحساب متوسط سعر الشراء المرجّح.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (products.size < 2) {
                    Text(
                        "يجب توفر صنفين على الأقل في القائمة الحالية لإجراء الدمج.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    ExposedDropdownMenuBox(expanded = primaryExpanded, onExpandedChange = { primaryExpanded = it }) {
                        OutlinedTextField(
                            value = primary?.name ?: "اختر الصنف الأساسي",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("الصنف الأساسي (يبقى بعد الدمج)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = primaryExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = primaryExpanded, onDismissRequest = { primaryExpanded = false }) {
                            products.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (${NumberFormatter.formatNumber(p.quantity, 1)} • ${NumberFormatter.formatCurrency(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency))})") },
                                    onClick = { primaryId = p.id; primaryExpanded = false }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(expanded = secondaryExpanded, onExpandedChange = { secondaryExpanded = it }) {
                        OutlinedTextField(
                            value = secondary?.name ?: "اختر الصنف الثاني المراد دمجه",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("الصنف الثاني (تُدمج كميته ويُؤرشف)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = secondaryExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = secondaryExpanded, onDismissRequest = { secondaryExpanded = false }) {
                            products.filter { it.id != primaryId }.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (${NumberFormatter.formatNumber(p.quantity, 1)} • ${NumberFormatter.formatCurrency(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency))})") },
                                    onClick = { secondaryId = p.id; secondaryExpanded = false }
                                )
                            }
                        }
                    }

                    if (primary != null && secondary != null && primary.id != secondary.id) {
                        val pCurr = CurrencyCode.fromCode(primary.purchaseCurrency)
                        val pCostUsd = CurrencyConverter.toUsd(primary.purchasePrice, pCurr, exchangeRate)
                        val sCostUsd = CurrencyConverter.toUsd(secondary.purchasePrice, CurrencyCode.fromCode(secondary.purchaseCurrency), exchangeRate)
                        val newWacUsd = ProfitEngine.calculateWeightedAverageCostUsd(
                            currentQty = primary.quantity,
                            currentUnitCostUsd = pCostUsd,
                            addedQty = secondary.quantity,
                            addedUnitCostUsd = sCostUsd
                        )
                        val newWacOrig = CurrencyConverter.fromUsd(newWacUsd, pCurr, exchangeRate)
                        val mergedQty = primary.quantity + secondary.quantity

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth().testTag("merge_products_preview_card")
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("معاينة نتيجة الدمج:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                Text("الكمية المدمجة: ${NumberFormatter.formatNumber(mergedQty, 1)} ${primary.retailUnit}")
                                Text(
                                    "متوسط سعر الشراء الجديد: ${NumberFormatter.formatCurrency(newWacOrig, pCurr)}",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تعديل سعر البيع يدوياً (اختياري)", style = MaterialTheme.typography.labelMedium)
                            Switch(checked = overrideSellPrices, onCheckedChange = { overrideSellPrices = it })
                        }

                        if (overrideSellPrices) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = retailPriceText,
                                    onValueChange = { retailPriceText = it },
                                    label = { Text("مفرق (${CurrencyCode.fromCode(primary.retailCurrency).symbolAr})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = wholesalePriceText,
                                    onValueChange = { wholesalePriceText = it },
                                    label = { Text("جملة (${CurrencyCode.fromCode(primary.wholesaleCurrency).symbolAr})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (primary != null && secondary != null && primary.id != secondary.id) {
                        onConfirmMerge(
                            primary.id,
                            secondary.id,
                            if (overrideSellPrices) retailPriceText.toDoubleOrNull() else null,
                            if (overrideSellPrices) CurrencyCode.fromCode(primary.retailCurrency) else null,
                            if (overrideSellPrices) wholesalePriceText.toDoubleOrNull() else null,
                            if (overrideSellPrices) CurrencyCode.fromCode(primary.wholesaleCurrency) else null
                        )
                    }
                },
                enabled = primary != null && secondary != null && primary.id != secondary.id,
                modifier = Modifier.testTag("confirm_merge_products_btn")
            ) {
                Icon(Icons.Filled.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("تأكيد الدمج")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
