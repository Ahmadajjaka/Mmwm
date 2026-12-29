package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors

internal enum class ProductBadgeMode { LOW_OR_OUT, OUT_ONLY, STAGNANT }

@Composable
internal fun ProductSectionHeader(
    title: String,
    actionLabel: String,
    actionTag: String,
    accentColor: Color,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelLarge,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(onClick = onActionClick)
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .testTag(actionTag)
        )
    }
}

@Composable
internal fun ProductGroupCard(
    products: List<ProductEntity>,
    categoryNameById: Map<String, String>,
    prefs: AppPreferences,
    rowTagPrefix: String,
    badgeMode: ProductBadgeMode,
    onProductClick: (ProductEntity) -> Unit
) {
    val ext = LocalMamoColors.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            products.forEachIndexed { idx, product ->
                LowStockProductRow(
                    product = product,
                    categoryName = categoryNameById[product.categoryId] ?: "خردوات وأدوات",
                    prefs = prefs,
                    rowTag = "${rowTagPrefix}_${product.id}",
                    badgeMode = badgeMode,
                    onClick = { onProductClick(product) }
                )
                if (idx < products.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = ext.cardBorder.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun StockSummaryChip(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    digits: DigitStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = if (selected) BorderStroke(1.8.dp, contentColor) else null,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                NumberFormatter.formatNumber(count.toDouble(), 0, digits),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor
            )
        }
    }
}

@Composable
internal fun LowStockProductRow(
    product: ProductEntity,
    categoryName: String,
    prefs: AppPreferences,
    rowTag: String,
    badgeMode: ProductBadgeMode,
    onClick: () -> Unit
) {
    val ext = LocalMamoColors.current
    val threshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else product.minAlertQuantity
    val isOut = product.quantity <= 0.0
    val isLow = product.quantity <= threshold

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val extraInfo = if (badgeMode == ProductBadgeMode.STAGNANT) {
                    product.lastSoldAt?.let { "آخر بيع: ${NumberFormatter.todayDateKey(it)}" } ?: "لم يُبع بعد"
                } else {
                    product.internalCode
                }
                Text(
                    "$categoryName • $extraInfo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            badgeMode == ProductBadgeMode.STAGNANT -> {
                StatusPill(
                    label = "راكد",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            isLow -> {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ext.lossContainer,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .testTag("low_stock_badge_${product.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.loss, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isOut && badgeMode == ProductBadgeMode.OUT_ONLY) "نافد" else "مخزون منخفض",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.loss,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isLow && badgeMode != ProductBadgeMode.STAGNANT) ext.loss else MaterialTheme.colorScheme.onSurface
            )
            Text(product.retailUnit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun StockMovementItemCard(
    movement: StockMovementEntity,
    prefs: AppPreferences,
    onClick: () -> Unit
) {
    val ext = LocalMamoColors.current
    val isPositive = movement.quantityDelta >= 0
    val typeLabel = formatMovementTypeLabel(movement.movementType)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag("stock_movement_item_${movement.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = movement.productName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = typeLabel,
                    containerColor = if (isPositive) ext.profitContainer else ext.warningContainer,
                    contentColor = if (isPositive) ext.profit else ext.warning
                )
            }
            val sign = if (isPositive) "+" else ""
            Text(
                text = "التغيير: $sign${NumberFormatter.formatNumber(movement.quantityDelta, 1, prefs.digitStyle)}  •  من ${NumberFormatter.formatNumber(movement.quantityBefore, 1, prefs.digitStyle)} إلى ${NumberFormatter.formatNumber(movement.quantityAfter, 1, prefs.digitStyle)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isPositive) ext.profit else ext.loss
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "الموظف: ${movement.userName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = NumberFormatter.formatDateTime(movement.createdAt, prefs.digitStyle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!movement.note.isNullOrBlank()) {
                Text(
                    text = movement.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun StockMovementLoadMoreFooter(
    loadedCount: Int,
    totalCount: Int,
    pageSize: Int,
    digits: DigitStyle,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val remaining = (totalCount - loadedCount).coerceAtLeast(0)
    val nextBatch = minOf(pageSize, remaining)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "معروض ${NumberFormatter.formatNumber(loadedCount.toDouble(), 0, digits)} من ${NumberFormatter.formatNumber(totalCount.toDouble(), 0, digits)} حركة",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onLoadMore,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("stock_movements_load_more_btn")
        ) {
            Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "تحميل ${NumberFormatter.formatNumber(nextBatch.toDouble(), 0, digits)} حركة إضافية",
                fontWeight = FontWeight.Bold
            )
        }
    }
}
