package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.ui.theme.MamoExtendedColors

@Composable
internal fun QuickSaleCartItemRow(
    index: Int,
    item: SaleCartItem,
    displayCurrency: CurrencyCode,
    exchangeRate: Double,
    prefs: AppPreferences,
    onEdit: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onRemove: () -> Unit
) {
    val lineOrig = (item.unitPrice * item.quantity - item.discountAmount).coerceAtLeast(0.0)
    val lineDisp = CurrencyConverter.convert(lineOrig, item.priceCurrency, displayCurrency, exchangeRate)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${index + 1}. ${item.productName} (${item.unitName})",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "${NumberFormatter.formatCurrency(item.unitPrice, item.priceCurrency, prefs.digitStyle)}" +
                        (if (item.discountAmount > 0) " • خصم ${NumberFormatter.formatCurrency(item.discountAmount, item.priceCurrency, prefs.digitStyle)}" else "") +
                        " = ${NumberFormatter.formatCurrency(lineDisp, displayCurrency, prefs.digitStyle)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("quick_sale_item_edit_${item.productId}")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = "تعديل السعر", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = onDecrement,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("quick_sale_item_dec_${item.productId}")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(
                NumberFormatter.formatNumber(item.quantity, 0, prefs.digitStyle),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            IconButton(
                onClick = onIncrement,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("quick_sale_item_inc_${item.productId}")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = "زيادة", modifier = Modifier.size(18.dp))
                    }
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("quick_sale_item_remove_${item.productId}")
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "حذف",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun QuickSaleCartItemEditDialog(
    item: SaleCartItem,
    onSave: (newPrice: Double, newDiscount: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var priceText by remember(item) { mutableStateOf(item.unitPrice.toString()) }
    var itemDiscText by remember(item) { mutableStateOf(item.discountAmount.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل سعر وخصم: ${item.productName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("سعر الوحدة (${item.priceCurrency.symbolAr})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = itemDiscText,
                    onValueChange = { itemDiscText = it },
                    label = { Text("خصم البند (${item.priceCurrency.symbolAr})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val newPrice = (priceText.toDoubleOrNull() ?: item.unitPrice).coerceAtLeast(0.0)
                    val newDisc = (itemDiscText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    onSave(newPrice, newDisc)
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("إلغاء") }
        }
    )
}

@Composable
internal fun QuickSaleToolItemCard(
    prod: ProductEntity,
    inCartQty: Double,
    dispPrice: Double,
    saleMode: SalePriceMode,
    currency: CurrencyCode,
    prefs: AppPreferences,
    ext: MamoExtendedColors,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (inCartQty > 0.0) ext.profitContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (inCartQty > 0.0) ext.profit else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("quick_sale_tool_${prod.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickSaleWhiteBgThumb(imageUri = prod.imageUri, name = prod.name, sizeDp = 48)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    prod.name,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val barcodePart = prod.barcode?.takeIf { it.isNotBlank() }?.let { " • باركود: $it" }.orEmpty()
                Text(
                    "المتوفر: ${NumberFormatter.formatNumber(prod.quantity, 0, prefs.digitStyle)} ${if (saleMode == SalePriceMode.WHOLESALE) prod.wholesaleUnit else prod.retailUnit} • ${NumberFormatter.formatCurrency(dispPrice, currency, prefs.digitStyle)}$barcodePart",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (inCartQty > 0.0) {
                Surface(shape = RoundedCornerShape(50), color = ext.profit) {
                    Text(
                        "مدرج × ${NumberFormatter.formatNumber(inCartQty, 0, prefs.digitStyle)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.AddCircle,
                        contentDescription = "إدراج",
                        tint = ext.profit,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "إدراج",
                        color = ext.profit,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickSaleFullScreenProductCard(
    prod: ProductEntity,
    inCartQty: Double,
    dispPrice: Double,
    saleMode: SalePriceMode,
    currency: CurrencyCode,
    prefs: AppPreferences,
    ext: MamoExtendedColors,
    onAdd: () -> Unit,
    onDecrement: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (inCartQty > 0.0) ext.profitContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.2.dp,
            if (inCartQty > 0.0) ext.profit else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAdd)
            .testTag("quick_sale_fs_tool_${prod.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickSaleWhiteBgThumb(imageUri = prod.imageUri, name = prod.name, sizeDp = 54)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    prod.name,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                val unitLabel = if (saleMode == SalePriceMode.WHOLESALE) prod.wholesaleUnit else prod.retailUnit
                Text(
                    "المتوفر: ${NumberFormatter.formatNumber(prod.quantity, 1, prefs.digitStyle)} $unitLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!prod.barcode.isNullOrBlank()) {
                    Text(
                        "باركود: ${prod.barcode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    NumberFormatter.formatCurrency(dispPrice, currency, prefs.digitStyle),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (inCartQty > 0.0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onDecrement,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("quick_sale_fs_dec_${prod.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Remove, contentDescription = "إنقاص", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Text(
                        NumberFormatter.formatNumber(inCartQty, 0, prefs.digitStyle),
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onAdd,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("quick_sale_fs_inc_${prod.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.profit,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, contentDescription = "زيادة", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            } else {
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun QuickSaleWhiteBgThumb(
    imageUri: String?,
    name: String,
    sizeDp: Int = 50
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE3EAE6)),
        modifier = Modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (!imageUri.isNullOrBlank()) {
                AsyncImage(
                    model = imageUri,
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Build,
                    contentDescription = null,
                    tint = Color(0xFF0A35E8).copy(alpha = 0.45f),
                    modifier = Modifier.size((sizeDp * 0.44f).dp)
                )
            }
        }
    }
}

@Composable
internal fun QuickSaleBottomActionBar(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onThermalPrint: () -> Unit,
    onSharePdf: () -> Unit,
    onConfirmSale: () -> Unit
) {
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                ) { Text("إلغاء", maxLines = 1) }

                OutlinedButton(
                    enabled = !isSubmitting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    onClick = onThermalPrint,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("quick_sale_thermal_print_btn")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = "طباعة حرارية", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("حراري", maxLines = 1)
                }

                OutlinedButton(
                    enabled = !isSubmitting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    onClick = onSharePdf,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("quick_sale_pdf_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF", maxLines = 1)
                }

                Button(
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    onClick = onConfirmSale,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("quick_sale_confirm_btn")
                ) {
                    Text(
                        "إتمام الفاتورة",
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

