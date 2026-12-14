package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.images.OptimizedImageResult
import com.example.core.images.ProductImageOptimizer
import com.example.core.images.WhiteBgStrength
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.RepricePreviewItem
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.StockStatus
import com.example.domain.model.SupportedProductUnits
import com.example.domain.model.UserRole
import com.example.core.ocr.OcrScanTarget
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.components.QrLabelPrintDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.DeepForestHeroEnd
import com.example.ui.theme.DeepForestHeroStart
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.InventoryUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.UUID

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
    onOpenStockMovements: (() -> Unit)? = null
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
    var pendingAdminAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCsv(uri)
    }

    val ext = LocalMamoColors.current
    var showCategoryGrid by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val pagerCategoryIds = remember(uiState.categories) {
        listOf<String?>(null) + uiState.categories.map { it.id }
    }
    val initialCategoryPage = remember(pagerCategoryIds, uiState.selectedCategoryId) {
        pagerCategoryIds.indexOf(uiState.selectedCategoryId).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialCategoryPage,
        pageCount = { pagerCategoryIds.size }
    )
    val categoryChipsState = rememberLazyListState()

    LaunchedEffect(uiState.selectedCategoryId, pagerCategoryIds) {
        val targetIdx = pagerCategoryIds.indexOf(uiState.selectedCategoryId).coerceAtLeast(0)
        if (pagerState.currentPage != targetIdx) {
            pagerState.animateScrollToPage(targetIdx)
        }
        categoryChipsState.animateScrollToItem(targetIdx)
    }

    LaunchedEffect(pagerState, pagerCategoryIds) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val pageCatId = pagerCategoryIds.getOrNull(page)
                if (pageCatId != uiState.selectedCategoryId) {
                    onSelectCategory(pageCatId)
                }
                categoryChipsState.animateScrollToItem(page)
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
                            color = Color(0xFF9FB9B0)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = ext.darkElevated,
                        border = BorderStroke(1.dp, ext.darkBorder),
                        modifier = Modifier.size(40.dp)
                    ) {
                        IconButton(
                            onClick = { showScanner = true },
                            modifier = Modifier.testTag("inventory_scan_barcode_btn")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود", tint = VibrantEmerald, modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (showCategoryGrid) VibrantEmerald else ext.darkElevated,
                        border = BorderStroke(1.dp, if (showCategoryGrid) VibrantEmerald else ext.darkBorder),
                        modifier = Modifier.size(40.dp)
                    ) {
                        IconButton(
                            onClick = { showCategoryGrid = !showCategoryGrid },
                            modifier = Modifier.testTag("inventory_toggle_categories_grid_btn")
                        ) {
                            Icon(
                                imageVector = if (showCategoryGrid) Icons.Filled.Inventory2 else Icons.Filled.GridView,
                                contentDescription = if (showCategoryGrid) "عرض المنتجات" else "عرض شبكة الأقسام",
                                tint = if (showCategoryGrid) Color(0xFF042013) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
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
                        focusedTextColor = Color(0xFF0B2228),
                        unfocusedTextColor = Color(0xFF0B2228)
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

                // Category Chips متزامنة مع السحب الأفقي
                LazyRow(
                    state = categoryChipsState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("inventory_category_chips_row")
                ) {
                    item {
                        val allSel = uiState.selectedCategoryId == null
                        FilterChip(
                            selected = allSel,
                            onClick = {
                                onSelectCategory(null)
                                coroutineScope.launch { pagerState.animateScrollToPage(0) }
                            },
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
                            modifier = Modifier.testTag("inventory_category_chip_all")
                        )
                    }
                    items(uiState.categories.size, key = { idx -> uiState.categories[idx].id }) { idx ->
                        val cat = uiState.categories[idx]
                        val catCount = uiState.categoryCounts[cat.id]
                        val sel = uiState.selectedCategoryId == cat.id
                        FilterChip(
                            selected = sel,
                            onClick = {
                                onSelectCategory(cat.id)
                                coroutineScope.launch { pagerState.animateScrollToPage(idx + 1) }
                            },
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
                            modifier = Modifier.testTag("inventory_category_chip_${cat.id}")
                        )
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
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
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
                            coroutineScope.launch { pagerState.animateScrollToPage(idx + 1) }
                        }
                    )
                }
            }
        } else {
            // واجهة المخزون الكاملة مع سحب أفقي بين التصنيفات وتمرير عمودي بملء الشاشة
            HorizontalPager(
                state = pagerState,
                key = { page -> pagerCategoryIds.getOrNull(page) ?: "__ALL__" },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("inventory_category_pager")
            ) { page ->
                val pageCatId = pagerCategoryIds.getOrNull(page)
                val pageCatTitle = if (pageCatId == null) "كل الأصناف" else categoryNameById[pageCatId] ?: "تصنيف"
                val pageProducts = remember(
                    pageCatId,
                    uiState.selectedCategoryId,
                    uiState.filteredProducts,
                    uiState.products,
                    uiState.searchQuery,
                    uiState.statusFilter,
                    prefs.applyGlobalLowStockThreshold,
                    prefs.lowStockThreshold
                ) {
                    if (pageCatId == uiState.selectedCategoryId) {
                        uiState.filteredProducts
                    } else {
                        val normQuery = NumberFormatter.normalizeArabicForSearch(uiState.searchQuery)
                        uiState.products.filter { prod ->
                            val matchCat = pageCatId == null || prod.categoryId == pageCatId
                            val matchQuery = normQuery.isBlank() ||
                                NumberFormatter.normalizeArabicForSearch(prod.name).contains(normQuery) ||
                                prod.internalCode.contains(normQuery, ignoreCase = true) ||
                                (prod.barcode?.contains(normQuery, ignoreCase = true) == true)
                            val threshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else prod.minAlertQuantity
                            val matchStatus = when (uiState.statusFilter) {
                                null -> true
                                StockStatus.AVAILABLE -> prod.quantity > threshold
                                StockStatus.LOW -> prod.quantity > 0.0 && prod.quantity <= threshold
                                StockStatus.OUT_OF_STOCK -> prod.quantity <= 0.0
                            }
                            matchCat && matchQuery && matchStatus
                        }
                    }
                }

                val listState = rememberLazyListState()
                val shouldLoadMore by remember(pageCatId, uiState.selectedCategoryId, pageProducts.size, uiState.hasMoreProducts) {
                    derivedStateOf {
                        if (pageCatId != uiState.selectedCategoryId || !uiState.hasMoreProducts) false
                        else {
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            lastVisible >= (pageProducts.size - 5).coerceAtLeast(0)
                        }
                    }
                }
                LaunchedEffect(listState, pageCatId, uiState.selectedCategoryId, uiState.hasMoreProducts, pageProducts.size) {
                    snapshotFlow { shouldLoadMore }
                        .distinctUntilChanged()
                        .filter { it }
                        .collect { onLoadMoreProducts() }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(if (page == pagerState.currentPage) "inventory_products_list" else "inventory_products_page_$page"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 32.dp)
                ) {
                    item(key = "inventory_chrome_$page") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            InventoryTopChrome(showFiltersAndActions = true)

                            // شريط إرشادي يوضح القسم الحالي وامكانية السحب الأفقي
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
                                            text = "• ${pageProducts.size} صنف",
                                            color = Color(0xFF86EFAC),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (pagerCategoryIds.size > 1) {
                                        Text(
                                            text = "اسحب للتقليب (${page + 1}/${pagerCategoryIds.size})",
                                            color = Color(0xFFA7F3D0),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (pageProducts.isEmpty()) {
                        item(key = "inventory_empty_$page") {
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
                                        "اسحب يميناً أو يساراً لاستعراض التصنيفات الأخرى أو أضف صنفاً جديداً."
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
                                }
                            )
                        }
                        if (pageCatId == uiState.selectedCategoryId && uiState.filteredTotalCount > 0) {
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
                                        color = Color(0xFFA7F3D0)
                                    )
                                    if (uiState.hasMoreProducts) {
                                        OutlinedButton(
                                            onClick = onLoadMoreProducts,
                                            border = BorderStroke(1.dp, VibrantEmerald),
                                            modifier = Modifier.testTag("inventory_load_more_btn")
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
            onDismiss = { showAddProduct = false }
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

@Composable
private fun InventoryStatusFilterPill(
    label: String,
    selected: Boolean,
    dotColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) DeepEmeraldAction else Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
private fun ProductInventoryCard(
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
    onPrintQr: () -> Unit = {}
) {
    val ext = LocalMamoColors.current
    val effectiveThreshold = if (prefs.applyGlobalLowStockThreshold) prefs.lowStockThreshold else product.minAlertQuantity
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
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Crisp Larger Studio Product Image Thumbnail
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE4ECE8)),
                    modifier = Modifier.size(76.dp)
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
                        color = Color(0xFF0B2228),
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
                }

                // Central Bold Quantity + Unit matching Screenshot #5
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = NumberFormatter.formatNumber(product.quantity, 0, prefs.digitStyle),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (product.quantity <= 0.0) Color(0xFFDC2626) else Color(0xFF0B2228)
                    )
                    Text(
                        text = product.retailUnit,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B)
                    )
                }

                // Colored Status Pill + Chevron
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    StatusPill(label = statusLabel, containerColor = bg, contentColor = fg)
                    if (canEdit) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "تعديل",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(18.dp).clickable { onEdit() }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFF1F5F9))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onShowMovements,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Filled.History, contentDescription = "الحركة", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الحركة", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                if (product.internalCode.isNotBlank()) {
                    IconButton(
                        onClick = onPrintQr,
                        modifier = Modifier.size(36.dp).testTag("product_qr_btn_${product.id}")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = "طباعة ملصق QR", tint = Color(0xFF0B2228), modifier = Modifier.size(19.dp))
                    }
                }
                if (canEdit) {
                    OutlinedButton(
                        onClick = onStocktake,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Rule, contentDescription = "جرد", modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("جرد", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = DeepEmeraldAction, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryVisualTileCard(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProductEditorDialog(
    initial: ProductEntity?,
    categories: List<CategoryEntity>,
    rate: Double,
    prefs: AppPreferences,
    onSave: (ProductEntity, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalMamoColors.current
    val isNew = initial == null
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val existingSku = remember(initial?.id) { initial?.sku ?: "" }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var selectedCatId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id.orEmpty()) }
    var catExpanded by remember { mutableStateOf(false) }
    var retailUnit by remember { mutableStateOf(initial?.retailUnit ?: "قطعة") }
    var wholesaleUnit by remember { mutableStateOf(initial?.wholesaleUnit ?: "كرتونة") }
    var unitsPerWholesale by remember { mutableStateOf((initial?.unitsPerWholesale ?: 1.0).toString()) }
    var purchasePrice by remember { mutableStateOf((initial?.purchasePrice ?: 0.0).toString()) }
    var purchaseCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.purchaseCurrency ?: "USD")) }
    var retailPrice by remember { mutableStateOf((initial?.retailPrice ?: 0.0).toString()) }
    var retailCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.retailCurrency ?: "USD")) }
    var wholesalePrice by remember { mutableStateOf((initial?.wholesalePrice ?: 0.0).toString()) }
    var wholesaleCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.wholesaleCurrency ?: "USD")) }
    var profitPctText by remember {
        val costUsd = CurrencyConverter.toUsd(initial?.purchasePrice ?: 0.0, purchaseCurrency, rate)
        val sellUsd = CurrencyConverter.toUsd(initial?.retailPrice ?: 0.0, retailCurrency, rate)
        val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
        mutableStateOf(if (costUsd > 0) String.format(Locale.US, "%.1f", pct) else "25")
    }
    var qty by remember { mutableStateOf((initial?.quantity ?: 0.0).toString()) }
    var minAlert by remember { mutableStateOf((initial?.minAlertQuantity ?: prefs.lowStockThreshold).toString()) }
    var imageUri by remember { mutableStateOf(initial?.imageUri) }
    var rawImageSourceUri by remember { mutableStateOf(initial?.imageUri) }
    var enableWhiteBg by remember { mutableStateOf(true) }
    var whiteBgStrength by remember { mutableStateOf(WhiteBgStrength.BALANCED) }
    var isOptimizingImage by remember { mutableStateOf(false) }
    var optimizedStats by remember { mutableStateOf<OptimizedImageResult?>(null) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    var showOcrScanner by remember { mutableStateOf(false) }

    fun runImageOptimization(
        source: Uri,
        applyWybg: Boolean = enableWhiteBg,
        strength: WhiteBgStrength = whiteBgStrength
    ) {
        scope.launch {
            isOptimizingImage = true
            imageError = null
            ProductImageOptimizer.optimizeFromUri(
                context = context,
                sourceUri = source,
                applyWhiteBg = applyWybg,
                strength = strength
            ).onSuccess { res ->
                imageUri = res.fileUri
                optimizedStats = res
            }.onFailure { err ->
                imageError = err.localizedMessage ?: "تعذر معالجة الصورة"
            }
            isOptimizingImage = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            rawImageSourceUri = uri.toString()
            runImageOptimization(uri, enableWhiteBg, whiteBgStrength)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ext.darkCanvasStart
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
            ) {
                // Dark Petrol-Teal Top Header matching Screenshot #7
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "إغلاق",
                                tint = Color.White
                            )
                        }
                        Text(
                            text = if (isNew) "إضافة منتج" else "تعديل الصنف",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VibrantEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, VibrantEmerald.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = prefs.storeName.ifBlank { "خردوات المامو" },
                            color = Color(0xFFA7F3D0),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Scrollable Full-Screen Form Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top 2-Box Photo Uploader matching Screenshot #7
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Preview Square Card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, VibrantEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(132.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    when {
                                        isOptimizingImage -> CircularProgressIndicator(
                                            color = DeepEmeraldAction,
                                            modifier = Modifier.size(32.dp),
                                            strokeWidth = 3.dp
                                        )
                                        !imageUri.isNullOrBlank() -> AsyncImage(
                                            model = imageUri,
                                            contentDescription = "معاينة صورة الصنف",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize().padding(8.dp)
                                        )
                                        else -> Icon(
                                            imageVector = Icons.Filled.Build,
                                            contentDescription = null,
                                            tint = Color(0xFF0A2922).copy(alpha = 0.35f),
                                            modifier = Modifier.size(46.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = DeepEmeraldAction,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (imageUri != null) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFDC2626),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                imageUri = null
                                                rawImageSourceUri = null
                                                optimizedStats = null
                                            }
                                    ) {
                                        Text("إزالة", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                            }
                        }

                        // Right Dashed/Elevated Image Pick Card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ext.darkElevated,
                            border = BorderStroke(1.5.dp, VibrantEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(132.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = !isOptimizingImage) {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("product_pick_image_btn")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = null,
                                    tint = VibrantEmerald,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (imageUri == null) "اضغط لإضافة صورة" else "تغيير الصورة",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "أو اختر من معرض الصور",
                                    color = Color(0xFF9FB9B0),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // WhiteBG (wybg) + WebP Compression Strip
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ext.darkElevated,
                        border = BorderStroke(1.dp, ext.darkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        tint = VibrantEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            "خلفية بيضاء نقية (WhiteBG)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            "إزالة الخلفية وضغط WebP تلقائياً",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF9FB9B0)
                                        )
                                    }
                                }
                                Switch(
                                    checked = enableWhiteBg,
                                    onCheckedChange = { checked ->
                                        enableWhiteBg = checked
                                        rawImageSourceUri?.let { srcStr ->
                                            runImageOptimization(Uri.parse(srcStr), checked, whiteBgStrength)
                                        }
                                    },
                                    modifier = Modifier.testTag("product_wybg_switch")
                                )
                            }

                            if (enableWhiteBg) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WhiteBgStrength.entries.forEach { st ->
                                        val selected = whiteBgStrength == st
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                whiteBgStrength = st
                                                rawImageSourceUri?.let { srcStr ->
                                                    runImageOptimization(Uri.parse(srcStr), enableWhiteBg, st)
                                                }
                                            },
                                            label = { Text(st.labelAr, style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = DeepEmeraldAction,
                                                selectedLabelColor = Color.White,
                                                containerColor = ext.darkCanvasStart,
                                                labelColor = Color(0xFFCBD5E1)
                                            )
                                        )
                                    }
                                }
                            }

                            optimizedStats?.let { stats ->
                                val origKb = (stats.originalBytes / 1024.0).coerceAtLeast(1.0)
                                val compKb = (stats.compressedBytes / 1024.0).coerceAtLeast(1.0)
                                StatusPill(
                                    label = "WebP مضغوطة: ${String.format(Locale.US, "%.0f", origKb)} → ${String.format(Locale.US, "%.0f", compKb)} KB (-${stats.savedPercent}%)",
                                    containerColor = DeepEmeraldAction,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("product_webp_stats_pill")
                                )
                            }
                            imageError?.let { err ->
                                Text(err, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // Pure White Card 1: Product Name (Screenshot #7)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = DeepEmeraldAction, modifier = Modifier.size(18.dp))
                                Text("اسم المنتج *", fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B2228), style = MaterialTheme.typography.titleSmall)
                            }
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = { Text("مثال: دريل 12 فولت") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                            )
                        }
                    }

                    // Pure White Card 2: Category Picker (Screenshot #7)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.GridView, contentDescription = null, tint = DeepEmeraldAction, modifier = Modifier.size(18.dp))
                                Text("القسم", fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B2228), style = MaterialTheme.typography.titleSmall)
                            }
                            ExposedDropdownMenuBox(
                                expanded = catExpanded,
                                onExpandedChange = { catExpanded = it }
                            ) {
                                val catName = categories.firstOrNull { it.id == selectedCatId }?.name ?: "اختر القسم"
                                OutlinedTextField(
                                    value = catName,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                                )
                                ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                                    categories.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(cat.name) },
                                            onClick = { selectedCatId = cat.id; catExpanded = false }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Pure White Card 3: Retail Price & Quantity Side-by-Side (Screenshot #7)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CurrencySwitchRow(selected = retailCurrency, onSelect = { retailCurrency = it })
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = retailPrice,
                                    onValueChange = {
                                        retailPrice = it
                                        val sell = it.toDoubleOrNull() ?: 0.0
                                        val costUsd = CurrencyConverter.toUsd(purchasePrice.toDoubleOrNull() ?: 0.0, purchaseCurrency, rate)
                                        val sellUsd = CurrencyConverter.toUsd(sell, retailCurrency, rate)
                                        val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
                                        profitPctText = String.format(Locale.US, "%.1f", pct)
                                    },
                                    label = { Text("السعر (${retailCurrency.symbolAr})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_retail_price_input")
                                )
                                OutlinedTextField(
                                    value = qty,
                                    onValueChange = { qty = it },
                                    label = { Text("الكمية ($retailUnit)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_qty_input")
                                )
                            }
                        }
                    }

                    // Pure White Card 4: Full Pricing, Profit %, Units & Barcode Details
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { showOcrScanner = true },
                                modifier = Modifier.fillMaxWidth().testTag("product_ocr_scan_btn")
                            ) {
                                Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("قراءة ملصق أو فاتورة الصنف بالكاميرا (OCR محلي)")
                            }

                            if (!isNew && !initial?.internalCode.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFECFDF5),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "الكود الداخلي الثابت (QR): ${initial?.internalCode}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepEmeraldAction,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = barcode,
                                onValueChange = { barcode = it },
                                label = { Text("الباركود (اختياري)") },
                                trailingIcon = {
                                    IconButton(onClick = { showScanner = true }) {
                                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح")
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("product_barcode_input")
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UnitSelectorField(
                                    label = "وحدة المفرق",
                                    value = retailUnit,
                                    presetUnits = SupportedProductUnits.RETAIL_UNITS,
                                    secondaryPresetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                                    testTagPrefix = "product_retail_unit",
                                    onValueChange = { retailUnit = it },
                                    modifier = Modifier.weight(1f)
                                )
                                UnitSelectorField(
                                    label = "وحدة الجملة",
                                    value = wholesaleUnit,
                                    presetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                                    secondaryPresetUnits = SupportedProductUnits.RETAIL_UNITS,
                                    testTagPrefix = "product_wholesale_unit",
                                    onValueChange = { wholesaleUnit = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = unitsPerWholesale,
                                onValueChange = { unitsPerWholesale = it },
                                label = { Text("عدد ($retailUnit) في ($wholesaleUnit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text("سعر الشراء وعملته:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            CurrencySwitchRow(selected = purchaseCurrency, onSelect = { purchaseCurrency = it })
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = purchasePrice,
                                    onValueChange = {
                                        purchasePrice = it
                                        val cost = it.toDoubleOrNull() ?: 0.0
                                        val pct = profitPctText.toDoubleOrNull() ?: 0.0
                                        val costInRetail = CurrencyConverter.convert(cost, purchaseCurrency, retailCurrency, rate)
                                        val calcSell = ProfitEngine.calculateSellFromPercent(costInRetail, pct, prefs.profitFormulaMode)
                                        retailPrice = String.format(Locale.US, "%.2f", calcSell)
                                    },
                                    label = { Text("سعر الشراء") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1.2f).testTag("product_purchase_price_input")
                                )
                                OutlinedTextField(
                                    value = profitPctText,
                                    onValueChange = {
                                        profitPctText = it
                                        val pct = it.toDoubleOrNull() ?: 0.0
                                        val costInRetail = CurrencyConverter.convert(
                                            purchasePrice.toDoubleOrNull() ?: 0.0,
                                            purchaseCurrency,
                                            retailCurrency,
                                            rate
                                        )
                                        val calcSell = ProfitEngine.calculateSellFromPercent(costInRetail, pct, prefs.profitFormulaMode)
                                        retailPrice = String.format(Locale.US, "%.2f", calcSell)
                                    },
                                    label = { Text("نسبة الربح %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f).testTag("product_profit_pct_input")
                                )
                            }

                            Text("سعر الجملة وعملته:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            CurrencySwitchRow(selected = wholesaleCurrency, onSelect = { wholesaleCurrency = it })
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = wholesalePrice,
                                    onValueChange = { wholesalePrice = it },
                                    label = { Text("سعر الجملة") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1.2f)
                                )
                                OutlinedTextField(
                                    value = minAlert,
                                    onValueChange = { minAlert = it },
                                    label = { Text("حد التنبيه") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                // Bottom Orange Save CTA + Store Branding Strip matching Screenshot #7
                Surface(
                    color = ext.darkCanvasStart,
                    border = BorderStroke(1.dp, ext.darkBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isOptimizingImage,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeroOrangeCta,
                                contentColor = Color.White
                            ),
                            onClick = {
                                val entity = ProductEntity(
                                    id = initial?.id ?: UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    sku = existingSku.trim().ifBlank { "PRD-${System.currentTimeMillis()}" },
                                    barcode = barcode.trim().takeIf { it.isNotBlank() },
                                    categoryId = selectedCatId,
                                    imageUri = imageUri,
                                    retailUnit = retailUnit.ifBlank { "قطعة" },
                                    wholesaleUnit = wholesaleUnit.ifBlank { "كرتونة" },
                                    unitsPerWholesale = unitsPerWholesale.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0,
                                    purchasePrice = purchasePrice.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    purchaseCurrency = purchaseCurrency.code,
                                    wholesalePrice = wholesalePrice.toDoubleOrNull()?.coerceAtLeast(0.0)
                                        ?: (retailPrice.toDoubleOrNull() ?: 0.0),
                                    wholesaleCurrency = wholesaleCurrency.code,
                                    retailPrice = retailPrice.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    retailCurrency = retailCurrency.code,
                                    quantity = qty.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    minAlertQuantity = minAlert.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0,
                                    createdBy = initial?.createdBy ?: "ADMIN"
                                )
                                onSave(entity, isNew)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("product_save_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("حفظ المنتج", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }

                        Text(
                            text = "${prefs.storeName.ifBlank { "خردوات المامو" }} • كل ما تحتاجه لأعمالك",
                            color = Color(0xFF9FB9B0),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = {
                barcode = QrCodeGenerator.extractLookupCode(it)
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showOcrScanner) {
        OfflineOcrScannerDialog(
            target = OcrScanTarget.PRODUCT,
            onApplyResult = { parsed, sourceUri ->
                parsed.suggestedTitle?.takeIf { it.isNotBlank() }?.let { name = it }
                parsed.suggestedBarcode?.takeIf { it.isNotBlank() }?.let { barcode = it }
                parsed.suggestedQuantity?.let { qty = it.toString() }
                parsed.suggestedCurrency?.let { detectedCurr ->
                    purchaseCurrency = detectedCurr
                    retailCurrency = detectedCurr
                    wholesaleCurrency = detectedCurr
                }
                parsed.suggestedUnit?.let { unit ->
                    if (unit in SupportedProductUnits.WHOLESALE_UNITS) {
                        wholesaleUnit = unit
                    } else {
                        retailUnit = unit
                    }
                }
                parsed.suggestedPurchasePrice?.let { costVal ->
                    purchasePrice = costVal.toString()
                }
                parsed.suggestedRetailPrice?.let { sellVal ->
                    retailPrice = sellVal.toString()
                    if (wholesalePrice.toDoubleOrNull() == 0.0) {
                        wholesalePrice = sellVal.toString()
                    }
                    val costUsd = CurrencyConverter.toUsd(purchasePrice.toDoubleOrNull() ?: 0.0, purchaseCurrency, rate)
                    val sellUsd = CurrencyConverter.toUsd(sellVal, retailCurrency, rate)
                    if (costUsd > 0.0) {
                        val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
                        profitPctText = String.format(Locale.US, "%.1f", pct)
                    }
                }
                if (imageUri == null && sourceUri != null) {
                    rawImageSourceUri = sourceUri.toString()
                    runImageOptimization(sourceUri, enableWhiteBg, whiteBgStrength)
                }
                showOcrScanner = false
            },
            onDismiss = { showOcrScanner = false }
        )
    }
}

@Composable
private fun MultiAddProductsDialog(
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
                OutlinedButton(onClick = { rows.add(Triple("", "1.0", "1.5")) }, modifier = Modifier.fillMaxWidth()) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchRepriceDialog(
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
                    modifier = Modifier.fillMaxWidth()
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
private fun StocktakeDialog(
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
private fun LowStockThresholdDialog(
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
