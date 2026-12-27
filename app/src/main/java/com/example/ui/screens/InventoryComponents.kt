package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.DeepForestHeroEnd
import com.example.ui.theme.DeepForestHeroStart
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import kotlin.math.ceil
import kotlin.math.max

data class LowStockReorderSuggestion(
    val product: ProductEntity,
    val effectiveThreshold: Double,
    val suggestedOrderQty: Double,
    val isOutOfStock: Boolean
)

internal fun suggestedReorderQuantityFor(
    currentQuantity: Double,
    effectiveThreshold: Double
): Double {
    val safeThreshold = effectiveThreshold.coerceAtLeast(1.0)
    val raw = max(safeThreshold * 2.0 - currentQuantity.coerceAtLeast(0.0), safeThreshold)
    return ceil(raw)
}

internal fun computeLowStockReorderSuggestions(
    products: List<ProductEntity>,
    prefs: AppPreferences
): List<LowStockReorderSuggestion> {
    return products.mapNotNull { prod ->
        val threshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else prod.minAlertQuantity
        if (prod.quantity <= threshold) {
            LowStockReorderSuggestion(
                product = prod,
                effectiveThreshold = threshold,
                suggestedOrderQty = suggestedReorderQuantityFor(prod.quantity, threshold),
                isOutOfStock = prod.quantity <= 0.0
            )
        } else {
            null
        }
    }.sortedWith(
        compareByDescending<LowStockReorderSuggestion> { it.isOutOfStock }
            .thenBy { it.product.quantity }
    )
}

internal fun buildSupplierReorderOrderText(
    suggestions: List<LowStockReorderSuggestion>,
    prefs: AppPreferences
): String {
    val storeName = prefs.storeName.ifBlank { "خردوات المامو" }
    val dateText = NumberFormatter.todayDateKey(System.currentTimeMillis())
    return buildString {
        append("طلب توريد نواقص المخزون - $storeName\n")
        append("التاريخ: $dateText\n")
        append("عدد الأصناف المطلوبة: ${suggestions.size}\n")
        append("----------------------------\n")
        suggestions.forEachIndexed { idx, s ->
            val status = if (s.isOutOfStock) "نفد" else "منخفض"
            val currentTxt = NumberFormatter.formatNumber(s.product.quantity, 0, prefs.digitStyle)
            val suggestedTxt = NumberFormatter.formatNumber(s.suggestedOrderQty, 0, prefs.digitStyle)
            append("${idx + 1}. ${s.product.name} ($status)\n")
            append("   المتوفر: $currentTxt | المقترح طلبه: $suggestedTxt ${s.product.retailUnit}\n")
        }
        if (prefs.storePhone.isNotBlank()) {
            append("----------------------------\n")
            append("هاتف المتجر: ${prefs.storePhone}")
        }
    }
}

internal fun shareSupplierReorderOrder(
    context: Context,
    suggestions: List<LowStockReorderSuggestion>,
    prefs: AppPreferences
) {
    if (suggestions.isEmpty()) return
    val text = buildSupplierReorderOrderText(suggestions, prefs)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "طلب توريد نواقص المخزون")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, "مشاركة طلب إعادة التوريد").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

@Composable
internal fun LowStockReorderSummaryBanner(
    suggestions: List<LowStockReorderSuggestion>,
    prefs: AppPreferences,
    onFilterLowStock: () -> Unit,
    onShareOrder: () -> Unit
) {
    if (suggestions.isEmpty()) return
    val outCount = suggestions.count { it.isOutOfStock }
    val lowCount = suggestions.size - outCount
    val totalUnits = suggestions.sumOf { it.suggestedOrderQty }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFF7ED),
        border = BorderStroke(1.dp, HeroOrangeCta.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inventory_reorder_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = HeroOrangeCta.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "تنبيه نواقص المخزون",
                            tint = HeroOrangeCta,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تنبيه نواقص المخزون (${suggestions.size} صنف)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF7C2D12)
                    )
                    Text(
                        text = buildString {
                            if (outCount > 0) append("نفد: $outCount")
                            if (outCount > 0 && lowCount > 0) append(" • ")
                            if (lowCount > 0) append("منخفض: $lowCount")
                            append(" • مقترح طلب: ${NumberFormatter.formatNumber(totalUnits, 0, prefs.digitStyle)} وحدة")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9A3412)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onShareOrder,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeroOrangeCta,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("inventory_share_reorder_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("مشاركة طلب توريد", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onFilterLowStock,
                    border = BorderStroke(1.dp, HeroOrangeCta),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF9A3412)),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("inventory_filter_low_btn")
                ) {
                    Text("عرض النواقص", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun InventoryStatusFilterPill(
    label: String,
    selected: Boolean,
    dotColor: Color,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) DeepEmeraldAction else Color.Transparent,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) Color.White.copy(alpha = 0.24f) else dotColor,
                modifier = Modifier.size(18.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                }
            }
            Text(
                text = label,
                color = Color.White,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                fontSize = 11.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun ProductInventoryCard(
    product: ProductEntity,
    categoryName: String,
    rate: Double,
    prefs: AppPreferences,
    canSeeCost: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStocktake: () -> Unit,
    onShowMovements: () -> Unit,
    onPrintQr: () -> Unit = {},
    onSuggestClearance: (() -> Unit)? = null
) {
    val ext = LocalMamoColors.current
    val effectiveThreshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else product.minAlertQuantity
    val isLowOrOut = product.quantity <= effectiveThreshold
    val suggestedOrderQty = if (isLowOrOut) suggestedReorderQuantityFor(product.quantity, effectiveThreshold) else 0.0
    val (statusLabel, bg, fg) = when {
        product.quantity <= 0.0 -> Triple("نفد", Color(0xFFDC2626), Color.White)
        product.quantity <= effectiveThreshold -> Triple("قارب على النفاد", HeroOrangeCta, Color.White)
        else -> Triple("متوفر", DeepEmeraldAction, Color.White)
    }

    val retailCurr = CurrencyCode.fromCode(product.retailCurrency)
    val retailUsd = CurrencyConverter.toUsd(product.retailPrice, retailCurr, rate)
    val costUsd = CurrencyConverter.toUsd(product.purchasePrice, CurrencyCode.fromCode(product.purchaseCurrency), rate)
    val pct = ProfitEngine.calculateProfitPercent(costUsd, retailUsd, prefs.profitFormulaMode)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (isLowOrOut) HeroOrangeCta.copy(alpha = 0.45f) else Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE4ECE8)),
                    modifier = Modifier.size(72.dp)
                ) {
                    if (!product.imageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = product.imageUri,
                            contentDescription = product.name,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(5.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = product.name,
                                tint = ext.forestGreen.copy(alpha = 0.42f),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF12183A),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append(categoryName)
                            if (product.internalCode.isNotBlank()) append(" • كود: ${product.internalCode}")
                            product.barcode?.takeIf { it.isNotBlank() }?.let { append(" • باركود: $it") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = NumberFormatter.formatCurrency(product.retailPrice, retailCurr, prefs.digitStyle),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = DeepEmeraldAction
                        )
                        if (canSeeCost) {
                            Text(
                                text = "ربح ${NumberFormatter.formatPercent(pct, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                    if (isLowOrOut) {
                        Text(
                            text = "مقترح إعادة الطلب: ${NumberFormatter.formatNumber(suggestedOrderQty, 0, prefs.digitStyle)} ${product.retailUnit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9A3412),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("product_reorder_hint_${product.id}")
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = NumberFormatter.formatNumber(product.quantity, 0, prefs.digitStyle),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (product.quantity <= 0.0) Color(0xFFDC2626) else Color(0xFF12183A)
                    )
                    Text(
                        text = product.retailUnit,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    StatusPill(label = statusLabel, containerColor = bg, contentColor = fg)
                    if (canEdit) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "تعديل",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFF1F5F9))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onShowMovements,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.History, contentDescription = "الحركة", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الحركة", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                if (canEdit) {
                    OutlinedButton(
                        onClick = onStocktake,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Rule, contentDescription = "جرد", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("جرد", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (canEdit && product.quantity > 0.0 && onSuggestClearance != null) {
                    IconButton(
                        onClick = onSuggestClearance,
                        modifier = Modifier.testTag("product_clearance_btn_${product.id}")
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = "تخفيض ذكي للبضاعة الراكدة",
                            tint = HeroOrangeCta,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (product.internalCode.isNotBlank()) {
                    IconButton(
                        onClick = onPrintQr,
                        modifier = Modifier.testTag("product_qr_btn_${product.id}")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = "طباعة ملصق QR", tint = Color(0xFF12183A), modifier = Modifier.size(20.dp))
                    }
                }
                if (canEdit) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = DeepEmeraldAction, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun CategoryVisualTileCard(
    title: String,
    count: Int,
    isSelected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DeepForestHeroStart,
        border = if (isSelected) BorderStroke(2.dp, accent) else BorderStroke(1.dp, Color(0xFF1A4B3E)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepForestHeroStart, DeepForestHeroEnd)))
                .padding(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Category,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.align(Alignment.BottomStart),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count صنف",
                    color = Color(0xFF86EFAC),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnitSelectorField(
    label: String,
    value: String,
    presetUnits: List<String>,
    secondaryPresetUnits: List<String>,
    testTagPrefix: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val allOrdered = remember(presetUnits, secondaryPresetUnits) {
        (presetUnits + secondaryPresetUnits).distinct()
    }
    val filteredUnits = remember(value, allOrdered) {
        val q = value.trim()
        if (q.isEmpty() || q in allOrdered) allOrdered
        else allOrdered.filter { it.contains(q, ignoreCase = true) }.ifEmpty { allOrdered }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { typed ->
                if (typed.length <= 32) {
                    onValueChange(typed)
                }
            },
            label = { Text(label) },
            placeholder = { Text("اختر أو اكتب وحدة") },
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable)
                .fillMaxWidth()
                .testTag("${testTagPrefix}_input")
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("اختر وحدة جاهزة أو اكتب أي وحدة مخصصة", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                onClick = { expanded = false }
            )
            HorizontalDivider()
            filteredUnits.forEach { unit ->
                DropdownMenuItem(
                    text = { Text(unit) },
                    onClick = {
                        onValueChange(unit)
                        expanded = false
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_option_$unit")
                )
            }
        }
    }
}
