package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta

@Composable
internal fun InvoiceTotalsSummaryCard(
    title: String,
    totalCount: Int,
    loadedCount: Int,
    totalUsd: Double,
    totalSyp: Double,
    paidUsd: Double,
    remainingUsd: Double,
    profitUsd: Double? = null,
    profitSyp: Double? = null,
    prefs: AppPreferences,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$title: ${String.format(java.util.Locale.US, "%,d", totalCount)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
                if (totalCount > loadedCount) {
                    Text(
                        text = "معروض $loadedCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InvoiceSummaryMetricTile(
                    label = "الإجمالي",
                    value = NumberFormatter.formatDualCurrencyExact(totalUsd, totalSyp, prefs.digitStyle),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.3f)
                )
                InvoiceSummaryMetricTile(
                    label = "المحصل",
                    value = NumberFormatter.formatCurrency(paidUsd, CurrencyCode.USD, prefs.digitStyle),
                    color = DeepEmeraldAction,
                    modifier = Modifier.weight(0.9f)
                )
                InvoiceSummaryMetricTile(
                    label = "المتبقي",
                    value = NumberFormatter.formatCurrency(remainingUsd, CurrencyCode.USD, prefs.digitStyle),
                    color = if (remainingUsd > 0.01) HeroOrangeCta else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.9f)
                )
            }
            if (profitUsd != null && profitSyp != null && totalCount > 0) {
                Text(
                    text = "ربح الفواتير (إجمالي الفلتر): ${NumberFormatter.formatDualCurrencyExact(profitUsd, profitSyp, prefs.digitStyle)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = DeepEmeraldAction
                )
            }
        }
    }
}

@Composable
private fun InvoiceSummaryMetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        }
    }
}

@Composable
internal fun InvoiceReturnDialog(
    invoice: SalesInvoiceEntity,
    selectedSaleItems: List<SalesInvoiceItemEntity>,
    returns: List<ReturnEntity>,
    prefs: AppPreferences,
    onConfirm: (productId: String, qty: Double, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    if (selectedSaleItems.isEmpty()) return
    var selectedItemId by remember(invoice.id, selectedSaleItems) {
        mutableStateOf(selectedSaleItems.first().id)
    }
    val targetItem = selectedSaleItems.firstOrNull { it.id == selectedItemId } ?: selectedSaleItems.first()
    val alreadyReturned = remember(returns, invoice.id, targetItem.productId) {
        returns
            .filter { !it.isDeleted && it.returnType == "SALE_RETURN" && it.originalInvoiceId == invoice.id && it.productId == targetItem.productId }
            .sumOf { it.quantity }
    }
    val remainingReturnable = (targetItem.quantity - alreadyReturned).coerceAtLeast(0.0)
    var qtyText by remember(targetItem.id, remainingReturnable) {
        mutableStateOf(if (remainingReturnable >= 1.0) "1" else remainingReturnable.toString())
    }
    var reasonText by remember { mutableStateOf("") }
    val parsedQty = qtyText.toDoubleOrNull() ?: 0.0
    val qtyValid = parsedQty > 0.0 && parsedQty <= remainingReturnable + 0.0001

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مرتجع من فاتورة #${invoice.invoiceNumber}", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selectedSaleItems.size > 1) {
                    Text("اختر الصنف المراد إرجاعه:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(selectedSaleItems, key = { it.id }) { line ->
                            FilterChip(
                                selected = line.id == targetItem.id,
                                onClick = { selectedItemId = line.id },
                                label = { Text(line.productName) },
                                modifier = Modifier.testTag("return_item_${line.productId}")
                            )
                        }
                    }
                }
                Text(
                    "الصنف: ${targetItem.productName} • المباع: ${NumberFormatter.formatNumber(targetItem.quantity, 1, prefs.digitStyle)}" +
                        if (alreadyReturned > 0.0) " • المرتجع سابقاً: ${NumberFormatter.formatNumber(alreadyReturned, 1, prefs.digitStyle)}" else ""
                )
                Text(
                    "المتاح للإرجاع: ${NumberFormatter.formatNumber(remainingReturnable, 1, prefs.digitStyle)} ${targetItem.unitName} (تُخصم قيمته وربحه بالكامل)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("الكمية المرتجعة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = qtyText.isNotBlank() && !qtyValid,
                    modifier = Modifier.fillMaxWidth().testTag("return_qty_input")
                )
                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("سبب الإرجاع") },
                    modifier = Modifier.fillMaxWidth().testTag("return_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (qtyValid) onConfirm(targetItem.productId, parsedQty, reasonText) },
                enabled = qtyValid,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("return_confirm_btn")
            ) { Text("تثبيت المرتجع") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إلغاء") }
        }
    )
}

@Composable
internal fun InvoiceStatusCountChip(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    countTag: String,
    chipTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else accent.copy(alpha = 0.42f)
        ),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .widthIn(min = 72.dp)
            .heightIn(min = 48.dp)
            .testTag(chipTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Black,
                color = if (selected) Color.White else accent,
                maxLines = 1,
                modifier = Modifier.testTag(countTag)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                lineHeight = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) Color.White.copy(alpha = 0.95f) else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
