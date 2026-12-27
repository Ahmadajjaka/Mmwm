package com.example.ui.screens

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.LocalPriceSuggestionEngine
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors

internal fun buildDetailedPurchaseOrderText(
    items: List<Pair<LowStockReorderSuggestion, Double>>,
    supplierName: String?,
    exchangeRate: Double,
    prefs: AppPreferences
): String {
    val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
    val storeName = prefs.storeName.ifBlank { "خردوات المامو" }
    val dateText = NumberFormatter.todayDateKey(System.currentTimeMillis())
    val activeItems = items.filter { it.second > 0.0 }
    var totalEstimatedUsd = 0.0
    return buildString {
        append("طلب شراء تلقائي للمورد - $storeName\n")
        if (!supplierName.isNullOrBlank()) {
            append("المورد: $supplierName\n")
        }
        append("التاريخ: $dateText\n")
        append("عدد الأصناف المطلوبة: ${activeItems.size}\n")
        append("----------------------------\n")
        activeItems.forEachIndexed { idx, (suggestion, qty) ->
            val p = suggestion.product
            val unitCostUsd = CurrencyConverter.toUsd(
                p.purchasePrice,
                CurrencyCode.fromCode(p.purchaseCurrency),
                safeRate
            )
            val lineCostUsd = unitCostUsd * qty
            totalEstimatedUsd += lineCostUsd
            val status = if (suggestion.isOutOfStock) "نفد" else "منخفض"
            val qtyText = NumberFormatter.formatNumber(qty, 0, prefs.digitStyle)
            val costText = if (unitCostUsd > 0.0) {
                " • تقديري: ${NumberFormatter.formatCurrency(lineCostUsd, CurrencyCode.USD, prefs.digitStyle)}"
            } else {
                ""
            }
            append("${idx + 1}. ${p.name} ($status)\n")
            append("   الكمية المطلوبة: $qtyText ${p.retailUnit}$costText\n")
        }
        if (totalEstimatedUsd > 0.0) {
            append("----------------------------\n")
            append(
                "الإجمالي التقديري: ${
                    NumberFormatter.formatDualCurrency(totalEstimatedUsd, safeRate, prefs.digitStyle)
                }\n"
            )
        }
        if (prefs.storePhone.isNotBlank()) {
            append("هاتف المتجر: ${prefs.storePhone}")
        }
    }.trimEnd()
}

internal fun shareDetailedPurchaseOrder(
    context: Context,
    items: List<Pair<LowStockReorderSuggestion, Double>>,
    supplierName: String?,
    exchangeRate: Double,
    prefs: AppPreferences
) {
    val activeItems = items.filter { it.second > 0.0 }
    if (activeItems.isEmpty()) return
    val text = buildDetailedPurchaseOrderText(activeItems, supplierName, exchangeRate, prefs)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "طلب شراء نواقص المخزون")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, "مشاركة طلب الشراء للمورد").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

@Composable
internal fun LowStockPurchaseOrderDialog(
    suggestions: List<LowStockReorderSuggestion>,
    suppliers: List<SupplierEntity>,
    exchangeRate: Double,
    prefs: AppPreferences,
    onDismiss: () -> Unit,
    onShareOverride: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
    var selectedSupplierId by remember { mutableStateOf<String?>(null) }
    val qtyOverrides = remember(suggestions) {
        mutableStateMapOf<String, Double>().apply {
            suggestions.forEach { put(it.product.id, it.suggestedOrderQty) }
        }
    }
    val selectedSupplier = suppliers.firstOrNull { it.id == selectedSupplierId }
    val activePairs = suggestions.map { s -> s to (qtyOverrides[s.product.id] ?: s.suggestedOrderQty) }
    val totalUnits = activePairs.sumOf { it.second }
    val totalEstimatedUsd = activePairs.sumOf { (s, qty) ->
        val unitUsd = CurrencyConverter.toUsd(
            s.product.purchasePrice,
            CurrencyCode.fromCode(s.product.purchaseCurrency),
            safeRate
        )
        unitUsd * qty
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("purchase_order_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ShoppingCartCheckout,
                    contentDescription = null,
                    tint = HeroOrangeCta,
                    modifier = Modifier.size(22.dp)
                )
                Text("طلب شراء تلقائي للمورد", fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (suppliers.isNotEmpty()) {
                    Text(
                        text = "اختر المورد (اختياري):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedSupplierId == null,
                                onClick = { selectedSupplierId = null },
                                label = { Text("مورد عام") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("po_supplier_all")
                            )
                        }
                        items(suppliers.take(12), key = { it.id }) { sup ->
                            FilterChip(
                                selected = selectedSupplierId == sup.id,
                                onClick = { selectedSupplierId = sup.id },
                                label = { Text(sup.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("po_supplier_${sup.id}")
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HeroOrangeCta.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, HeroOrangeCta.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "الأصناف: ${activePairs.count { it.second > 0 }} • إجمالي الوحدات: ${
                                NumberFormatter.formatNumber(totalUnits, 0, prefs.digitStyle)
                            }",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF9A3412)
                        )
                        if (totalEstimatedUsd > 0.0) {
                            Text(
                                text = "التكلفة التقديرية: ${
                                    NumberFormatter.formatDualCurrency(totalEstimatedUsd, safeRate, prefs.digitStyle)
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepEmeraldAction
                            )
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(suggestions, key = { it.product.id }) { s ->
                        val p = s.product
                        val qty = qtyOverrides[p.id] ?: s.suggestedOrderQty
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "المتوفر: ${NumberFormatter.formatNumber(p.quantity, 0, prefs.digitStyle)} ${p.retailUnit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (s.isOutOfStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { qtyOverrides[p.id] = (qty - 1.0).coerceAtLeast(0.0) },
                                        modifier = Modifier.testTag("po_dec_${p.id}")
                                    ) {
                                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص الكمية", modifier = Modifier.size(18.dp))
                                    }
                                    Text(
                                        text = NumberFormatter.formatNumber(qty, 0, prefs.digitStyle),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    IconButton(
                                        onClick = { qtyOverrides[p.id] = qty + 1.0 },
                                        modifier = Modifier.testTag("po_inc_${p.id}")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "زيادة الكمية", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val orderText = buildDetailedPurchaseOrderText(
                        items = activePairs,
                        supplierName = selectedSupplier?.name,
                        exchangeRate = safeRate,
                        prefs = prefs
                    )
                    if (onShareOverride != null) {
                        onShareOverride(orderText)
                    } else {
                        shareDetailedPurchaseOrder(context, activePairs, selectedSupplier?.name, safeRate, prefs)
                    }
                    onDismiss()
                },
                enabled = activePairs.any { it.second > 0.0 },
                colors = ButtonDefaults.buttonColors(containerColor = HeroOrangeCta, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("purchase_order_share_btn")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("مشاركة الطلب", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إغلاق") }
        }
    )
}

@Composable
internal fun ClearanceDiscountDialog(
    product: ProductEntity,
    exchangeRate: Double,
    prefs: AppPreferences,
    onApplyRetailPrice: (ProductEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
    val retailCurr = CurrencyCode.fromCode(product.retailCurrency)
    val suggestion = remember(product, safeRate, prefs.profitFormulaMode) {
        LocalPriceSuggestionEngine.suggestClearanceDiscount(
            product = product,
            exchangeRate = safeRate,
            profitFormulaMode = prefs.profitFormulaMode
        )
    }

    if (suggestion == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("اقتراح تخفيض ذكي") },
            text = { Text("لا يمكن حساب تخفيض لهذا الصنف لعدم توفر كمية أو سعر مبيع صالح.") },
            confirmButton = {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("حسناً") }
            }
        )
        return
    }

    var selectedTierId by remember(suggestion) { mutableStateOf(suggestion.recommendedTierId) }
    val selectedTier = suggestion.tiers.firstOrNull { it.id == selectedTierId } ?: suggestion.recommended

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("clearance_discount_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = DeepEmeraldAction,
                    modifier = Modifier.size(22.dp)
                )
                Text("تخفيض ذكي محلي للبضاعة الراكدة", fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.warningContainer,
                    border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${suggestion.urgencyLabelAr} • بدون بيع منذ ${suggestion.daysIdle} يوم",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = ext.warning
                        )
                        Text(
                            text = "رأس المال المجمّد: ${NumberFormatter.formatCurrency(suggestion.tiedUpCapitalUsd, CurrencyCode.USD, prefs.digitStyle)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(suggestion.tiers, key = { it.id }) { tier ->
                        FilterChip(
                            selected = selectedTierId == tier.id,
                            onClick = { selectedTierId = tier.id },
                            label = {
                                Text(
                                    text = "${tier.labelAr} (-${NumberFormatter.formatNumber(tier.discountPercent, 0, prefs.digitStyle)}%)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clearance_tier_${tier.id}")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DeepEmeraldAction.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, DeepEmeraldAction.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "السعر الحالي: ${NumberFormatter.formatCurrency(product.retailPrice, retailCurr, prefs.digitStyle)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "السعر المقترح: ${NumberFormatter.formatCurrency(selectedTier.suggestedRetailPrice, retailCurr, prefs.digitStyle)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = DeepEmeraldAction
                        )
                        Text(
                            text = "السيولة المتوقعة: ${NumberFormatter.formatCurrency(selectedTier.expectedCashRecoveryUsd, CurrencyCode.USD, prefs.digitStyle)}" +
                                " • صافي الربح: ${NumberFormatter.formatCurrency(selectedTier.expectedProfitUsd, CurrencyCode.USD, prefs.digitStyle)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedTier.expectedProfitUsd >= 0.0) DeepEmeraldAction else ext.loss
                        )
                    }
                }

                Text(
                    text = suggestion.reasonAr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = product.copy(
                        retailPrice = selectedTier.suggestedRetailPrice,
                        updatedAt = System.currentTimeMillis()
                    )
                    onApplyRetailPrice(updated)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepEmeraldAction, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("clearance_apply_btn")
            ) {
                Text("تطبيق السعر الجديد", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("إلغاء") }
        }
    )
}
