package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.printing.QrCodeGenerator
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import java.util.Locale

internal fun formatMovementTypeLabel(movementType: String): String = when {
    movementType.equals("SALE", ignoreCase = true) -> "بيع"
    movementType.equals("PURCHASE", ignoreCase = true) -> "شراء"
    movementType.equals("INITIAL", ignoreCase = true) -> "رصيد افتتاحي"
    movementType.contains("STOCKTAKE", ignoreCase = true) -> "جرد"
    movementType.contains("ADJUST", ignoreCase = true) -> "تعديل رصيد"
    movementType.contains("MANUAL", ignoreCase = true) -> "تعديل يدوي"
    movementType.contains("RETURN", ignoreCase = true) -> "مرتجع"
    movementType.contains("CANCEL", ignoreCase = true) -> "إلغاء فاتورة"
    movementType.contains("MERGE", ignoreCase = true) -> "دمج صنف"
    else -> "تعديل رصيد"
}

@Composable
internal fun StockProductActionDialog(
    product: ProductEntity,
    categoryName: String,
    prefs: AppPreferences,
    onDismiss: () -> Unit,
    onStartStocktake: () -> Unit,
    onFilterMovementsForProduct: () -> Unit,
    onPrintQrLabel: () -> Unit,
    onOpenInInventory: () -> Unit
) {
    val ext = LocalMamoColors.current
    val threshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else product.minAlertQuantity
    val isOut = product.quantity <= 0.0
    val isLow = product.quantity > 0.0 && product.quantity <= threshold

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("stock_product_action_dialog"),
        title = {
            Text(
                text = product.name,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "التصنيف: $categoryName  •  الكود: ${product.internalCode.ifBlank { product.sku }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "الرصيد الحالي: ${NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle)} ${product.retailUnit}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isOut || isLow) ext.loss else MaterialTheme.colorScheme.onSurface
                            )
                            StatusPill(
                                label = when {
                                    isOut -> "نافد"
                                    isLow -> "منخفض"
                                    else -> "متوفر"
                                },
                                containerColor = if (isOut || isLow) ext.lossContainer else ext.profitContainer,
                                contentColor = if (isOut || isLow) ext.loss else ext.profit
                            )
                        }
                        Text(
                            text = "حد التنبيه: ${NumberFormatter.formatNumber(threshold, 1, prefs.digitStyle)} ${product.retailUnit}  •  سعر المبيع: ${
                                NumberFormatter.formatCurrency(
                                    product.retailPrice,
                                    CurrencyCode.fromCode(product.retailCurrency),
                                    prefs.digitStyle,
                                    prefs.usdCurrencySymbol,
                                    prefs.localCurrencySymbol
                                )
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val lastSoldLabel = product.lastSoldAt?.let {
                            "آخر حركة بيع: ${NumberFormatter.formatDateTime(it, prefs.digitStyle)}"
                        } ?: "لم تُسجل حركة بيع لهذا الصنف بعد"
                        Text(
                            text = lastSoldLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onStartStocktake,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("product_action_stocktake_btn")
                ) {
                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("جرد وتعديل الكمية")
                }

                OutlinedButton(
                    onClick = onFilterMovementsForProduct,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("product_action_filter_movements_btn")
                ) {
                    Icon(Icons.Filled.FilterAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("عرض حركات هذا الصنف")
                }

                if (product.internalCode.isNotBlank()) {
                    OutlinedButton(
                        onClick = onPrintQrLabel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("product_action_print_qr_btn")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("طباعة ملصق QR (بدون سعر)")
                    }
                }

                OutlinedButton(
                    onClick = onOpenInInventory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("product_action_open_inventory_btn")
                ) {
                    Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("فتح في إدارة الأصناف")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
internal fun StockMovementDetailsDialog(
    movement: StockMovementEntity,
    linkedProduct: ProductEntity?,
    prefs: AppPreferences,
    onDismiss: () -> Unit,
    onFilterMovementsForProduct: () -> Unit,
    onStartStocktake: (() -> Unit)?,
    onOpenInInventory: () -> Unit
) {
    val ext = LocalMamoColors.current
    val isPositive = movement.quantityDelta >= 0
    val sign = if (isPositive) "+" else ""
    val typeLabel = formatMovementTypeLabel(movement.movementType)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("stock_movement_details_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = movement.productName,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = typeLabel,
                    containerColor = if (isPositive) ext.profitContainer else ext.warningContainer,
                    contentColor = if (isPositive) ext.profit else ext.warning
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "التغيير: $sign${NumberFormatter.formatNumber(movement.quantityDelta, 1, prefs.digitStyle)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isPositive) ext.profit else ext.loss
                        )
                        Text(
                            text = "الرصيد قبل الحركة: ${NumberFormatter.formatNumber(movement.quantityBefore, 1, prefs.digitStyle)}  •  بعد الحركة: ${NumberFormatter.formatNumber(movement.quantityAfter, 1, prefs.digitStyle)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "بواسطة: ${movement.userName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "الوقت: ${NumberFormatter.formatDateTime(movement.createdAt, prefs.digitStyle)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!movement.referenceInvoiceId.isNullOrBlank()) {
                            Text(
                                text = "مرجع العملية: ${movement.referenceInvoiceId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!movement.note.isNullOrBlank()) {
                            Text(
                                text = "ملاحظة: ${movement.note}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (linkedProduct != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "الرصيد الفعلي الحالي في المخزون: ${NumberFormatter.formatNumber(linkedProduct.quantity, 1, prefs.digitStyle)} ${linkedProduct.retailUnit}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onFilterMovementsForProduct,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("movement_detail_filter_product_btn")
                ) {
                    Icon(Icons.Filled.FilterAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تصفية حركات هذا الصنف")
                }

                if (onStartStocktake != null) {
                    Button(
                        onClick = onStartStocktake,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("movement_detail_stocktake_btn")
                    ) {
                        Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("جرد وتعديل رصيد الصنف")
                    }
                }

                OutlinedButton(
                    onClick = onOpenInInventory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("movement_detail_open_inventory_btn")
                ) {
                    Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("فتح في إدارة الأصناف")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
internal fun StockMovementsStocktakeDialog(
    product: ProductEntity,
    prefs: AppPreferences,
    onConfirm: (Double, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val initialText = if (product.quantity % 1.0 == 0.0) {
        product.quantity.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", product.quantity).trimEnd('0').trimEnd('.')
    }
    var actualQtyText by remember(product.id) { mutableStateOf(initialText) }
    var note by remember(product.id) { mutableStateOf("") }
    val parsedQty = actualQtyText.toDoubleOrNull()
    val validQty = parsedQty != null && parsedQty >= 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("stock_movements_stocktake_dialog"),
        title = { Text("جرد وتعديل الرصيد: ${product.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "الكمية الدفترية الحالية: ${NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle)} ${product.retailUnit}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = {
                            val next = ((parsedQty ?: product.quantity) - 1.0).coerceAtLeast(0.0)
                            actualQtyText = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stocktake_dec_btn")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص الكمية")
                    }
                    OutlinedTextField(
                        value = actualQtyText,
                        onValueChange = { actualQtyText = it },
                        label = { Text("الكمية الفعلية المعدودة") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stocktake_qty_input")
                    )
                    IconButton(
                        onClick = {
                            val next = ((parsedQty ?: product.quantity) + 1.0).coerceAtLeast(0.0)
                            actualQtyText = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stocktake_inc_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "زيادة الكمية")
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ملاحظة الجرد (اختياري)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stocktake_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = validQty,
                onClick = {
                    val qty = actualQtyText.toDoubleOrNull() ?: return@Button
                    if (qty >= 0.0) {
                        onConfirm(qty, note.trim().takeIf { it.isNotEmpty() })
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stocktake_confirm_btn")
            ) {
                Text("تثبيت الجرد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
internal fun QuickStocktakePickerDialog(
    products: List<ProductEntity>,
    categoryNameById: Map<String, String>,
    prefs: AppPreferences,
    onSelectProduct: (ProductEntity) -> Unit,
    onOpenScanner: () -> Unit,
    onDismiss: () -> Unit
) {
    var pickerQuery by remember { mutableStateOf("") }
    val cleanQuery = remember(pickerQuery) {
        QrCodeGenerator.extractLookupCode(pickerQuery).trim().lowercase()
    }
    val filteredProducts = remember(products, cleanQuery) {
        if (cleanQuery.isEmpty()) products.take(40)
        else products.filter { p ->
            p.name.lowercase().contains(cleanQuery) ||
                p.internalCode.lowercase().contains(cleanQuery) ||
                p.sku.lowercase().contains(cleanQuery) ||
                (p.barcode?.lowercase()?.contains(cleanQuery) == true)
        }.take(40)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("quick_stocktake_picker_dialog"),
        title = { Text("اختر صنفاً للجرد السريع", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pickerQuery,
                    onValueChange = { pickerQuery = it },
                    placeholder = { Text("ابحث بالاسم أو الكود أو الباركود...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pickerQuery.isNotEmpty()) {
                                IconButton(onClick = { pickerQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح")
                                }
                            }
                            IconButton(
                                onClick = onOpenScanner,
                                modifier = Modifier.testTag("quick_stocktake_scan_btn")
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_stocktake_search_input")
                )

                if (filteredProducts.isEmpty()) {
                    Text(
                        text = "لا توجد أصناف مطابقة للبحث.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredProducts, key = { it.id }) { p ->
                            val catName = categoryNameById[p.categoryId] ?: "خردوات"
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectProduct(p) }
                                    .testTag("quick_stocktake_product_${p.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$catName • ${p.internalCode.ifBlank { p.sku }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${NumberFormatter.formatNumber(p.quantity, 1, prefs.digitStyle)} ${p.retailUnit}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
