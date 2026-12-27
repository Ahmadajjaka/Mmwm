package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.RepricePreviewItem
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.StockStatus
import com.example.domain.model.UserRole
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QrLabelPrintDialog
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.InventoryUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@Composable
fun InventoryScreen(
    uiState: InventoryUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    repricePreview: List<RepricePreviewItem>,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectStatus: (StockStatus?) -> Unit,
    onSaveProduct: (ProductEntity, Boolean) -> Unit,
    onSaveMultiProducts: (List<ProductEntity>) -> Unit,
    onImportCsv: (android.net.Uri) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onAddCategory: (String) -> Unit,
    onPreviewReprice: (String?, Double) -> Unit,
    onApplyReprice: (String?, Double) -> Unit,
    onRecordStocktake: (String, Double, String?) -> Unit,
    observeMovements: (String) -> Flow<List<StockMovementEntity>>,
    onOpenBulkImport: (() -> Unit)? = null,
    onLoadMoreProducts: () -> Unit = {},
    onMergeProducts: ((String, String, Double?, CurrencyCode?, Double?, CurrencyCode?) -> Unit)? = null,
    onUpdateLowStockThreshold: (Double, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null,
    onPrintQrLabelsPdf: (List<QrLabelPrintItem>) -> Unit = {},
    onPrintQrLabelsThermal: (List<QrLabelPrintItem>) -> Unit = {},
    onOpenStockMovements: (() -> Unit)? = null,
    onPrintPriceLabel: ((ProductEntity) -> Unit)? = null,
    onCategorySearchChange: (String) -> Unit = {},
    onLoadMoreCategories: () -> Unit = {},
    suppliers: List<SupplierEntity> = emptyList()
) {
    val canSeeCost = session.role == UserRole.ADMIN || session.permissions.canViewCostPrice
    val canEditPrices = session.role == UserRole.ADMIN || session.permissions.canEditPrices

    var showScanner by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showAddProduct by remember { mutableStateOf(false) }
    var showMultiAdd by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showRepriceDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var stocktakeProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var movementsProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var deletingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var qrPrintItems by remember { mutableStateOf<List<QrLabelPrintItem>?>(null) }
    var showPurchaseOrderDialog by remember { mutableStateOf(false) }
    var clearanceTargetProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var pendingAdminAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCsv(uri)
    }

    val context = LocalContext.current
    val ext = LocalMamoColors.current
    var showCategoryGrid by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val categoryChipsState = rememberLazyListState()

    LaunchedEffect(uiState.selectedCategoryId, uiState.categories) {
        val targetIdx = if (uiState.selectedCategoryId == null) 0
        else uiState.categories.indexOfFirst { it.id == uiState.selectedCategoryId }.let { if (it >= 0) it + 1 else 0 }
        if (targetIdx in 0..uiState.categories.size) {
            categoryChipsState.animateScrollToItem(targetIdx)
        }
    }

    val totalAllCount = if (uiState.totalProductsCount > 0 || uiState.products.isEmpty()) {
        uiState.totalProductsCount
    } else {
        uiState.products.size
    }
    val categoryNameById = remember(uiState.categories) {
        uiState.categories.associate { it.id to it.name }
    }
    val lowStockSuggestions by remember(
        uiState.products,
        prefs.applyGlobalLowStockThreshold,
        prefs.lowStockThreshold
    ) {
        derivedStateOf { computeLowStockReorderSuggestions(uiState.products, prefs) }
    }

    @Composable
    fun InventoryTopChrome(
        showFiltersAndActions: Boolean
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dark Header Row ("إدارة المخزون")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VibrantEmerald.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Inventory2, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(19.dp))
                        }
                    }
                    Column {
                        Text(
                            text = "إدارة المخزون",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "تابع كميات المنتجات ومخزونك بسهولة",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9AAAD8)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { showScanner = true },
                        modifier = Modifier.testTag("inventory_scan_barcode_btn")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.darkElevated,
                            border = BorderStroke(1.dp, ext.darkBorder),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود", tint = VibrantEmerald, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    IconButton(
                        onClick = { showCategoryGrid = !showCategoryGrid },
                        modifier = Modifier.testTag("inventory_toggle_categories_grid_btn")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (showCategoryGrid) VibrantEmerald else ext.darkElevated,
                            border = BorderStroke(1.dp, if (showCategoryGrid) VibrantEmerald else ext.darkBorder),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (showCategoryGrid) Icons.Filled.Inventory2 else Icons.Filled.GridView,
                                    contentDescription = if (showCategoryGrid) "عرض المنتجات" else "عرض شبكة الأقسام",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Side-by-side Orange "+ إضافة صنف" pill + White pill Search Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canEditPrices) {
                    Button(
                        onClick = {
                            editingProduct = null
                            showAddProduct = true
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroOrangeCta,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("inventory_add_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إضافة صنف", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = {
                        showCategoryGrid = false
                        onSearchChange(it)
                    },
                    placeholder = { Text("بحث بالاسم أو الباركود...", color = Color(0xFF64748B), fontSize = 12.5.sp) },
                    leadingIcon = {
                        Surface(
                            shape = CircleShape,
                            color = DeepEmeraldAction,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Search, contentDescription = "بحث", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "مسح", tint = Color(0xFF475569))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = VibrantEmerald,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = Color(0xFF12183A),
                        unfocusedTextColor = Color(0xFF12183A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inventory_search_input")
                )
            }

            if (showFiltersAndActions) {
                // Dark Status Filter Pill Strip (الكل / متوفر / قارب على النفاد / نفد)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF092831),
                    border = BorderStroke(1.dp, ext.darkBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            InventoryStatusFilterPill(
                                label = "الكل",
                                selected = uiState.statusFilter == null,
                                dotColor = VibrantEmerald,
                                icon = Icons.Filled.GridView,
                                onClick = { onSelectStatus(null) }
                            )
                        }
                        item {
                            InventoryStatusFilterPill(
                                label = "متوفر",
                                selected = uiState.statusFilter == StockStatus.AVAILABLE,
                                dotColor = DeepEmeraldAction,
                                icon = Icons.Filled.CheckCircle,
                                onClick = { onSelectStatus(StockStatus.AVAILABLE) }
                            )
                        }
                        item {
                            InventoryStatusFilterPill(
                                label = "قارب على النفاد",
                                selected = uiState.statusFilter == StockStatus.LOW,
                                dotColor = HeroOrangeCta,
                                icon = Icons.Filled.ErrorOutline,
                                onClick = { onSelectStatus(StockStatus.LOW) }
                            )
                        }
                        item {
                            InventoryStatusFilterPill(
                                label = "نفد",
                                selected = uiState.statusFilter == StockStatus.OUT_OF_STOCK,
                                dotColor = Color(0xFFDC2626),
                                icon = Icons.Filled.Close,
                                onClick = { onSelectStatus(StockStatus.OUT_OF_STOCK) }
                            )
                        }
                    }
                }

                if (lowStockSuggestions.isNotEmpty() && uiState.statusFilter == null) {
                    LowStockReorderSummaryBanner(
                        suggestions = lowStockSuggestions,
                        prefs = prefs,
                        onFilterLowStock = { onSelectStatus(StockStatus.LOW) },
                        onShareOrder = { showPurchaseOrderDialog = true }
                    )
                }

                // Quick Actions Row (Stock Movements + Admin Tools)
                if (canEditPrices || onOpenStockMovements != null) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("inventory_actions_row")
                    ) {
                        if (onOpenStockMovements != null) {
                            item {
                                OutlinedButton(
                                    onClick = onOpenStockMovements,
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = ext.darkElevated,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_stock_movements_btn")
                                ) {
                                    Icon(Icons.Filled.SwapVert, contentDescription = "حركة المخزون", tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("حركة المخزون", fontSize = 12.sp)
                                }
                            }
                        }
                        if (canEditPrices) {
                            item {
                                OutlinedButton(
                                    onClick = { showMultiAdd = true },
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_multi_add_btn")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إضافة متعددة", fontSize = 12.sp)
                                }
                            }
                            item {
                                OutlinedButton(
                                    onClick = {
                                        if (onOpenBulkImport != null) {
                                            onOpenBulkImport()
                                        } else {
                                            csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*"))
                                        }
                                    },
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_import_csv_btn")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("استيراد Excel/CSV", fontSize = 12.sp)
                                }
                            }
                            item {
                                OutlinedButton(
                                    onClick = { showRepriceDialog = true },
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_reprice_btn")
                                ) {
                                    Icon(Icons.Filled.PriceChange, contentDescription = null, tint = HeroOrangeCta, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إعادة تسعير", fontSize = 12.sp)
                                }
                            }
                            item {
                                OutlinedButton(
                                    onClick = { showCategoryDialog = true },
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_add_category_btn")
                                ) {
                                    Icon(Icons.Filled.Category, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تصنيف جديد", fontSize = 12.sp)
                                }
                            }
                            if (onMergeProducts != null) {
                                item {
                                    OutlinedButton(
                                        onClick = { showMergeDialog = true },
                                        border = BorderStroke(1.dp, ext.darkBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("inventory_merge_products_btn")
                                    ) {
                                        Icon(Icons.Filled.MergeType, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("دمج صنفين", fontSize = 12.sp)
                                    }
                                }
                            }
                            item {
                                OutlinedButton(
                                    onClick = { showThresholdDialog = true },
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_low_stock_settings_btn")
                                ) {
                                    Icon(Icons.Filled.Tune, contentDescription = null, tint = HeroOrangeCta, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (prefs.applyGlobalLowStockThreshold) {
                                            "حد النقص (${NumberFormatter.formatNumber(prefs.lowStockThreshold, 0, prefs.digitStyle)})"
                                        } else {
                                            "حد النقص"
                                        },
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            item {
                                OutlinedButton(
                                    onClick = {
                                        val candidates = uiState.filteredProducts
                                            .filter { it.internalCode.isNotBlank() }
                                            .map { QrLabelPrintItem(productId = it.id, productName = it.name, internalCode = it.internalCode, copies = 1) }
                                        if (candidates.isNotEmpty()) qrPrintItems = candidates
                                    },
                                    enabled = uiState.filteredProducts.any { it.internalCode.isNotBlank() },
                                    border = BorderStroke(1.dp, ext.darkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = ext.darkElevated, contentColor = Color.White),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("inventory_batch_qr_btn")
                                ) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ملصقات QR", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // بحث سريع للتصنيفات عند وجود عدد كبير (5000+ تصنيف)
                if (uiState.totalCategoriesCount > 12 || uiState.categorySearchQuery.isNotBlank()) {
                    OutlinedTextField(
                        value = uiState.categorySearchQuery,
                        onValueChange = onCategorySearchChange,
                        placeholder = {
                            Text(
                                "ابحث في التصنيفات (${uiState.totalCategoriesCount})...",
                                fontSize = 12.sp,
                                color = Color(0xFF9AAAD8)
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "بحث التصنيفات", tint = VibrantEmerald, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (uiState.categorySearchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onCategorySearchChange("") },
                                    modifier = Modifier.testTag("inventory_category_search_clear_btn")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح بحث التصنيفات", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ext.darkElevated,
                            unfocusedContainerColor = ext.darkElevated,
                            focusedBorderColor = VibrantEmerald,
                            unfocusedBorderColor = ext.darkBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inventory_category_search_input")
                    )
                }

                // Category Chips محمّلة بالصفحات من SQLite بدون تمرير ثقيل
                LazyRow(
                    state = categoryChipsState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("inventory_category_chips_row")
                ) {
                    item {
                        val allSel = uiState.selectedCategoryId == null
                        FilterChip(
                            selected = allSel,
                            onClick = { onSelectCategory(null) },
                            label = { Text("الكل ($totalAllCount)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepEmeraldAction,
                                selectedLabelColor = Color.White,
                                containerColor = ext.darkElevated,
                                labelColor = Color(0xFFCBD5E1)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = allSel,
                                borderColor = ext.darkBorder
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inventory_category_chip_all")
                        )
                    }
                    items(uiState.categories.size, key = { idx -> uiState.categories[idx].id }) { idx ->
                        val cat = uiState.categories[idx]
                        val catCount = uiState.categoryCounts[cat.id]
                        val sel = uiState.selectedCategoryId == cat.id
                        FilterChip(
                            selected = sel,
                            onClick = { onSelectCategory(cat.id) },
                            label = {
                                Text(
                                    text = if (catCount != null) "${cat.name} ($catCount)" else cat.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepEmeraldAction,
                                selectedLabelColor = Color.White,
                                containerColor = ext.darkElevated,
                                labelColor = Color(0xFFCBD5E1)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = sel,
                                borderColor = ext.darkBorder
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inventory_category_chip_${cat.id}")
                        )
                    }
                    if (uiState.hasMoreCategories) {
                        item(key = "inventory_category_load_more") {
                            OutlinedButton(
                                onClick = onLoadMoreCategories,
                                border = BorderStroke(1.dp, VibrantEmerald),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("inventory_load_more_categories_btn")
                            ) {
                                Text(
                                    text = "المزيد (${uiState.categories.size}/${uiState.filteredCategoriesCount})",
                                    color = VibrantEmerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
    ) {
        if (showCategoryGrid) {
            // شبكة الأقسام بملء الشاشة مع تمرير الرأس العلوي بسلاسة
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("inventory_categories_grid")
            ) {
                item(span = { GridItemSpan(2) }) {
                    InventoryTopChrome(showFiltersAndActions = false)
                }
                item {
                    CategoryVisualTileCard(
                        title = "كل الأقسام",
                        count = totalAllCount,
                        isSelected = uiState.selectedCategoryId == null,
                        accent = VibrantEmerald,
                        onClick = {
                            onSelectCategory(null)
                            showCategoryGrid = false
                        }
                    )
                }
                items(count = uiState.categories.size, key = { idx -> uiState.categories[idx].id }) { idx ->
                    val cat = uiState.categories[idx]
                    val catCount = uiState.categoryCounts[cat.id] ?: 0
                    CategoryVisualTileCard(
                        title = cat.name,
                        count = catCount,
                        isSelected = uiState.selectedCategoryId == cat.id,
                        accent = VibrantEmerald,
                        onClick = {
                            onSelectCategory(cat.id)
                            showCategoryGrid = false
                        }
                    )
                }
                if (uiState.hasMoreCategories) {
                    item(span = { GridItemSpan(2) }, key = "inventory_grid_load_more_cats") {
                        OutlinedButton(
                            onClick = onLoadMoreCategories,
                            border = BorderStroke(1.dp, VibrantEmerald),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("inventory_grid_load_more_categories_btn")
                        ) {
                            Text(
                                text = "عرض المزيد من التصنيفات (${uiState.categories.size} من ${uiState.filteredCategoriesCount})",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else {
            // قائمة SQLite واحدة سريعة بالصفحات (إلغاء HorizontalPager الثقيل لدعم 5,000+ تصنيف)
            val pageCatId = uiState.selectedCategoryId
            val pageCatTitle = if (pageCatId == null) "كل الأصناف" else categoryNameById[pageCatId] ?: "تصنيف"
            val pageProducts = uiState.filteredProducts
            val listState = rememberLazyListState()
            val shouldLoadMore by remember(pageProducts.size, uiState.hasMoreProducts) {
                derivedStateOf {
                    if (!uiState.hasMoreProducts) false
                    else {
                        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        lastVisible >= (pageProducts.size - 5).coerceAtLeast(0)
                    }
                }
            }
            LaunchedEffect(listState, uiState.hasMoreProducts, pageProducts.size) {
                snapshotFlow { shouldLoadMore }
                    .distinctUntilChanged()
                    .filter { it }
                    .collect { onLoadMoreProducts() }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("inventory_products_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 32.dp)
            ) {
                item(key = "inventory_chrome_main") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        InventoryTopChrome(showFiltersAndActions = true)

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.darkElevated.copy(alpha = 0.86f),
                            border = BorderStroke(1.dp, ext.darkBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(VibrantEmerald)
                                    )
                                    Text(
                                        text = pageCatTitle,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "• ${uiState.filteredTotalCount} صنف",
                                        color = Color(0xFFDCE5FF),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (uiState.totalCategoriesCount > 0) {
                                    Text(
                                        text = "${uiState.totalCategoriesCount} تصنيف",
                                        color = Color(0xFFAABCF8),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                if (pageProducts.isEmpty()) {
                    item(key = "inventory_empty_main") {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        ) {
                            EmptyStateView(
                                icon = Icons.Filled.Inventory2,
                                title = if (pageCatId == null) "المخزون فارغ حالياً" else "لا توجد أصناف في ($pageCatTitle)",
                                subtitle = if (pageCatId == null) {
                                    "ابدأ بإضافة أصناف المتجر يدوياً أو عبر الإضافة المتعددة أو استيراد CSV."
                                } else {
                                    "اختر تصنيفاً آخر من الشريط العلوي أو أضف صنفاً جديداً."
                                },
                                actionLabel = if (canEditPrices) "إضافة صنف جديد" else null,
                                onAction = if (canEditPrices) {
                                    { editingProduct = null; showAddProduct = true }
                                } else null
                            )
                        }
                    }
                } else {
                    items(pageProducts, key = { it.id }) { prod ->
                        ProductInventoryCard(
                            product = prod,
                            categoryName = categoryNameById[prod.categoryId] ?: "عام",
                            rate = uiState.currentExchangeRate,
                            prefs = prefs,
                            canSeeCost = canSeeCost,
                            canEdit = canEditPrices,
                            onEdit = { editingProduct = prod; showAddProduct = true },
                            onDelete = { deletingProduct = prod },
                            onStocktake = { stocktakeProduct = prod },
                            onShowMovements = { movementsProduct = prod },
                            onPrintQr = {
                                if (prod.internalCode.isNotBlank()) {
                                    qrPrintItems = listOf(
                                        QrLabelPrintItem(
                                            productId = prod.id,
                                            productName = prod.name,
                                            internalCode = prod.internalCode,
                                            copies = 1
                                        )
                                    )
                                }
                            },
                            onSuggestClearance = if (canEditPrices && prod.quantity > 0.0) {
                                { clearanceTargetProduct = prod }
                            } else null
                        )
                    }
                    if (uiState.filteredTotalCount > 0) {
                        item(key = "inventory_pagination_footer") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "عرض ${uiState.filteredProducts.size} من أصل ${uiState.filteredTotalCount} صنف",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFDCE5FF)
                                )
                                if (uiState.hasMoreProducts) {
                                    OutlinedButton(
                                        onClick = onLoadMoreProducts,
                                        border = BorderStroke(1.dp, VibrantEmerald),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("inventory_load_more_btn")
                                    ) {
                                        Text("عرض المزيد (+50)", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                onSearchChange(QrCodeGenerator.extractLookupCode(code))
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    qrPrintItems?.let { itemsToPrint ->
        QrLabelPrintDialog(
            initialItems = itemsToPrint,
            storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" },
            onPrintThermal = onPrintQrLabelsThermal,
            onExportA4Pdf = onPrintQrLabelsPdf,
            onDismiss = { qrPrintItems = null }
        )
    }

    if (showPurchaseOrderDialog) {
        LowStockPurchaseOrderDialog(
            suggestions = lowStockSuggestions,
            suppliers = suppliers,
            exchangeRate = uiState.currentExchangeRate,
            prefs = prefs,
            onDismiss = { showPurchaseOrderDialog = false }
        )
    }

    clearanceTargetProduct?.let { prod ->
        ClearanceDiscountDialog(
            product = prod,
            exchangeRate = uiState.currentExchangeRate,
            prefs = prefs,
            onApplyRetailPrice = { updated ->
                onSaveProduct(updated, false)
            },
            onDismiss = { clearanceTargetProduct = null }
        )
    }

    if (showAddProduct) {
        ProductEditorDialog(
            initial = editingProduct,
            categories = uiState.categories,
            rate = uiState.currentExchangeRate,
            prefs = prefs,
            onSave = { prod, isNew ->
                onSaveProduct(prod, isNew)
                showAddProduct = false
            },
            onDismiss = { showAddProduct = false },
            onPrintPriceLabel = onPrintPriceLabel,
            referenceProducts = uiState.products
        )
    }

    if (showMultiAdd) {
        MultiAddProductsDialog(
            categories = uiState.categories,
            onSaveAll = { list ->
                onSaveMultiProducts(list)
                showMultiAdd = false
            },
            onDismiss = { showMultiAdd = false }
        )
    }

    if (showCategoryDialog) {
        var catName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("إضافة تصنيف جديد") },
            text = {
                OutlinedTextField(
                    value = catName,
                    onValueChange = { catName = it },
                    label = { Text("اسم التصنيف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (catName.isNotBlank()) {
                        onAddCategory(catName)
                        showCategoryDialog = false
                    }
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showRepriceDialog) {
        BatchRepriceDialog(
            categories = uiState.categories,
            preview = repricePreview,
            onPreview = onPreviewReprice,
            onApply = { catId, pct ->
                onApplyReprice(catId, pct)
                showRepriceDialog = false
            },
            onDismiss = { showRepriceDialog = false }
        )
    }

    if (showThresholdDialog) {
        LowStockThresholdDialog(
            prefs = prefs,
            onSave = { threshold, applyGlobally, applyToAll ->
                onUpdateLowStockThreshold(threshold, applyGlobally, applyToAll)
                showThresholdDialog = false
            },
            onDismiss = { showThresholdDialog = false }
        )
    }

    if (showMergeDialog && onMergeProducts != null) {
        val mergeCandidates = uiState.filteredProducts.ifEmpty { uiState.products }
        MergeProductsDialog(
            products = mergeCandidates,
            exchangeRate = uiState.currentExchangeRate,
            onConfirmMerge = { primaryId, secondaryId, rPrice, rCurr, wPrice, wCurr ->
                onMergeProducts(primaryId, secondaryId, rPrice, rCurr, wPrice, wCurr)
                showMergeDialog = false
            },
            onDismiss = { showMergeDialog = false }
        )
    }

    stocktakeProduct?.let { prod ->
        StocktakeDialog(
            product = prod,
            onConfirm = { actualQty, note ->
                if (onVerifyAdminPin != null && kotlin.math.abs(actualQty - prod.quantity) > 0.0001) {
                    pendingAdminAction = Triple(
                        "اعتماد جرد وتعديل كمية",
                        "تعديل كمية (${prod.name}) من ${prod.quantity} إلى $actualQty يتطلب رمز PIN المدير."
                    ) {
                        onRecordStocktake(prod.id, actualQty, note)
                    }
                } else {
                    onRecordStocktake(prod.id, actualQty, note)
                }
                stocktakeProduct = null
            },
            onDismiss = { stocktakeProduct = null }
        )
    }

    deletingProduct?.let { prod ->
        com.example.ui.components.SensitiveDoubleConfirmDialog(
            title = "تأكيد حذف الصنف",
            message = "هل تريد حذف الصنف (${prod.name}) من قائمة المخزون؟",
            confirmLabel = "متابعة الحذف",
            onConfirm = {
                val targetId = prod.id
                val targetName = prod.name
                deletingProduct = null
                if (onVerifyAdminPin != null) {
                    pendingAdminAction = Triple(
                        "حذف صنف من المخزون",
                        "حذف الصنف ($targetName) عملية حساسة تتطلب رمز PIN المدير."
                    ) {
                        onDeleteProduct(targetId)
                    }
                } else {
                    onDeleteProduct(targetId)
                }
            },
            onDismiss = { deletingProduct = null }
        )
    }

    pendingAdminAction?.let { (title, desc, action) ->
        if (onVerifyAdminPin != null) {
            com.example.ui.components.AdminPinVerificationDialog(
                title = title,
                actionDescription = desc,
                onVerifyPin = { pin -> onVerifyAdminPin(pin, title) },
                onVerified = {
                    pendingAdminAction = null
                    action()
                },
                onDismiss = { pendingAdminAction = null }
            )
        }
    }

    movementsProduct?.let { prod ->
        val movements by observeMovements(prod.id).collectAsStateWithLifecycle(initialValue = emptyList())
        AlertDialog(
            onDismissRequest = { movementsProduct = null },
            title = { Text("سجل حركة: ${prod.name}") },
            text = {
                if (movements.isEmpty()) {
                    Text("لا توجد حركات مسجلة لهذا الصنف.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(movements) { mv ->
                            Column {
                                Text(
                                    "${mv.movementType} (${if (mv.quantityDelta >= 0) "+" else ""}${NumberFormatter.formatNumber(mv.quantityDelta, 1, prefs.digitStyle)})",
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "من ${mv.quantityBefore} إلى ${mv.quantityAfter} • ${mv.userName} • ${NumberFormatter.formatDateTime(mv.createdAt, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                mv.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movementsProduct = null }) { Text("إغلاق") } }
        )
    }
}
