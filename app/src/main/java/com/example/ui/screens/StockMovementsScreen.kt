package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.StockMovementFilter
import com.example.ui.viewmodel.StockMovementsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockMovementsScreen(
    uiState: StockMovementsUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (StockMovementFilter) -> Unit,
    onOpenInventory: () -> Unit
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    val alertLowTotal = uiState.lowStockTotalCount + uiState.outOfStockTotalCount
    val alertLowCount = if (alertLowTotal > 0) alertLowTotal else uiState.lowStockProducts.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("حركة المخزون والتنبيهات") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("stock_movements_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    OutlinedButton(
                        onClick = onOpenInventory,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("stock_movements_open_inventory_btn")
                    ) {
                        Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إدارة الأصناف", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("stock_movements_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1) Compact KPI Overview Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StockSummaryChip(
                        label = "الأصناف",
                        count = uiState.totalProductsCount,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        digits = prefs.digitStyle,
                        modifier = Modifier.weight(1f)
                    )
                    StockSummaryChip(
                        label = "منخفض",
                        count = uiState.lowStockTotalCount,
                        containerColor = ext.warningContainer,
                        contentColor = ext.warning,
                        digits = prefs.digitStyle,
                        modifier = Modifier.weight(1f)
                    )
                    StockSummaryChip(
                        label = "نافد",
                        count = uiState.outOfStockTotalCount,
                        containerColor = ext.lossContainer,
                        contentColor = ext.loss,
                        digits = prefs.digitStyle,
                        modifier = Modifier.weight(1f)
                    )
                    StockSummaryChip(
                        label = "راكد",
                        count = uiState.stagnantTotalCount,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        digits = prefs.digitStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2) Low Stock Alert Banner (moved off Home screen)
            if (alertLowCount > 0) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ext.mintBanner,
                        border = BorderStroke(1.dp, ext.profit.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectFilter(StockMovementFilter.LOW_STOCK) }
                            .testTag("stock_movements_low_stock_alert_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ext.profit,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Campaign, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            val thresholdHint = if (prefs.applyGlobalLowStockThreshold) {
                                " (الحد الموحد: ${NumberFormatter.formatNumber(prefs.lowStockThreshold, 0, prefs.digitStyle)})"
                            } else ""
                            Text(
                                text = "لديك ${NumberFormatter.formatNumber(alertLowCount.toDouble(), 0, prefs.digitStyle)} أصناف منخفضة المخزون يجب إعادة طلبها$thresholdHint",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.forestGreen,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = ext.forestGreen)
                        }
                    }
                }
            }

            // 3) Search & Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("بحث باسم الصنف أو الموظف أو الملاحظة...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_movements_search_input")
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("stock_movements_filter_row")
                    ) {
                        items(StockMovementFilter.entries) { filter ->
                            FilterChip(
                                selected = uiState.filter == filter,
                                onClick = { onSelectFilter(filter) },
                                label = { Text(filter.labelAr) },
                                modifier = Modifier.testTag("stock_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 4) Flagged Low Stock Products Section (shown in LOW_STOCK or ALL when present)
            if ((uiState.filter == StockMovementFilter.ALL || uiState.filter == StockMovementFilter.LOW_STOCK) &&
                uiState.lowStockProducts.isNotEmpty()
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "أصناف تحتاج إعادة طلب (${uiState.lowStockProducts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "عرض في المخزون ‹",
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.profit,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable(onClick = onOpenInventory)
                                .padding(4.dp)
                                .testTag("stock_movements_view_all_inventory_btn")
                        )
                    }
                }

                item {
                    val previewList = if (uiState.filter == StockMovementFilter.LOW_STOCK) {
                        uiState.lowStockProducts
                    } else {
                        uiState.lowStockProducts.take(6)
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            previewList.forEachIndexed { idx, product ->
                                LowStockProductRow(
                                    product = product,
                                    categoryName = uiState.categoryNameById[product.categoryId] ?: "خردوات وأدوات",
                                    prefs = prefs,
                                    onClick = onOpenInventory
                                )
                                if (idx < previewList.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        color = ext.cardBorder.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5) Chronological Stock Movements Stream
            if (uiState.filter != StockMovementFilter.LOW_STOCK) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "سجل حركات المخزون (${uiState.movements.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                if (uiState.movements.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Filled.SwapVert,
                            title = "لا توجد حركات مطابقة",
                            subtitle = "ستظهر هنا كل عمليات البيع والشراء والجرد والمرتجعات تلقائياً."
                        )
                    }
                } else {
                    items(uiState.movements, key = { it.id }) { movement ->
                        StockMovementItemCard(movement = movement, prefs = prefs)
                    }
                }
            }
        }
    }
}

@Composable
private fun StockSummaryChip(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    digits: com.example.domain.model.DigitStyle,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = contentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun LowStockProductRow(
    product: ProductEntity,
    categoryName: String,
    prefs: AppPreferences,
    onClick: () -> Unit
) {
    val ext = LocalMamoColors.current
    val threshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else product.minAlertQuantity
    val isLow = product.quantity <= threshold

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("low_stock_row_${product.id}"),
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
                    Icon(Icons.Filled.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$categoryName • ${product.internalCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isLow) {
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
                    Text("مخزون منخفض", style = MaterialTheme.typography.labelSmall, color = ext.loss, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isLow) ext.loss else MaterialTheme.colorScheme.onSurface
            )
            Text(product.retailUnit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StockMovementItemCard(
    movement: StockMovementEntity,
    prefs: AppPreferences
) {
    val ext = LocalMamoColors.current
    val isPositive = movement.quantityDelta >= 0
    val typeLabel = when {
        movement.movementType.equals("SALE", ignoreCase = true) -> "بيع"
        movement.movementType.equals("PURCHASE", ignoreCase = true) -> "شراء"
        movement.movementType.contains("STOCKTAKE", ignoreCase = true) -> "جرد"
        movement.movementType.contains("RETURN", ignoreCase = true) -> "مرتجع"
        movement.movementType.contains("CANCEL", ignoreCase = true) -> "إلغاء فاتورة"
        movement.movementType.contains("MERGE", ignoreCase = true) -> "دمج صنف"
        else -> "تعديل رصيد"
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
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
                StatusPill(
                    label = typeLabel,
                    containerColor = if (isPositive) ext.profitContainer else ext.warningContainer,
                    contentColor = if (isPositive) ext.profit else ext.warning
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val sign = if (isPositive) "+" else ""
                Text(
                    text = "التغيير: $sign${NumberFormatter.formatNumber(movement.quantityDelta, 1, prefs.digitStyle)}  •  من ${NumberFormatter.formatNumber(movement.quantityBefore, 1, prefs.digitStyle)} إلى ${NumberFormatter.formatNumber(movement.quantityAfter, 1, prefs.digitStyle)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPositive) ext.profit else ext.loss
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "الموظف: ${movement.userName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
