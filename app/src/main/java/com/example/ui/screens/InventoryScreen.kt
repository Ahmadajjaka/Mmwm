package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.automirrored.filled.Rule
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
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
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.InventoryUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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

    Scaffold(
        floatingActionButton = {
            if (canEditPrices) {
                FloatingActionButton(
                    onClick = {
                        editingProduct = null
                        showAddProduct = true
                    },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("inventory_add_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة صنف")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Search + Barcode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("بحث بالاسم أو الباركود...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inventory_search_input")
                )
                IconButton(
                    onClick = { showScanner = true },
                    modifier = Modifier.testTag("inventory_scan_barcode_btn")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود")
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
                                modifier = Modifier.testTag("inventory_stock_movements_btn")
                            ) {
                                Icon(Icons.Filled.SwapVert, contentDescription = "حركة المخزون", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حركة المخزون")
                            }
                        }
                    }
                    if (canEditPrices) {
                        item {
                            OutlinedButton(onClick = { showMultiAdd = true }, modifier = Modifier.testTag("inventory_multi_add_btn")) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إضافة متعددة")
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
                            modifier = Modifier.testTag("inventory_import_csv_btn")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("استيراد Excel/CSV")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { showRepriceDialog = true }, modifier = Modifier.testTag("inventory_reprice_btn")) {
                            Icon(Icons.Filled.PriceChange, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة تسعير")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { showCategoryDialog = true }, modifier = Modifier.testTag("inventory_add_category_btn")) {
                            Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تصنيف جديد")
                        }
                    }
                    if (onMergeProducts != null) {
                        item {
                            OutlinedButton(
                                onClick = { showMergeDialog = true },
                                modifier = Modifier.testTag("inventory_merge_products_btn")
                            ) {
                                Icon(Icons.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("دمج صنفين")
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { showThresholdDialog = true },
                            modifier = Modifier.testTag("inventory_low_stock_settings_btn")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (prefs.applyGlobalLowStockThreshold) {
                                    "حد النقص (${NumberFormatter.formatNumber(prefs.lowStockThreshold, 0, prefs.digitStyle)})"
                                } else {
                                    "حد النقص"
                                }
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
                            modifier = Modifier.testTag("inventory_batch_qr_btn")
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ملصقات QR")
                        }
                    }
                    }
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

            // Category Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = uiState.selectedCategoryId == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("الكل ($totalAllCount)") }
                    )
                }
                items(uiState.categories, key = { it.id }) { cat ->
                    val catCount = uiState.categoryCounts[cat.id]
                    FilterChip(
                        selected = uiState.selectedCategoryId == cat.id,
                        onClick = { onSelectCategory(cat.id) },
                        label = {
                            Text(if (catCount != null) "${cat.name} ($catCount)" else cat.name)
                        }
                    )
                }
            }

            // Stock Status Filter
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = uiState.statusFilter == null,
                        onClick = { onSelectStatus(null) },
                        label = { Text("كل الحالات") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.statusFilter == StockStatus.AVAILABLE,
                        onClick = { onSelectStatus(StockStatus.AVAILABLE) },
                        label = { Text("متوفر") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.statusFilter == StockStatus.LOW,
                        onClick = { onSelectStatus(StockStatus.LOW) },
                        label = { Text("قارب على النفاد") }
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.statusFilter == StockStatus.OUT_OF_STOCK,
                        onClick = { onSelectStatus(StockStatus.OUT_OF_STOCK) },
                        label = { Text("نفد") }
                    )
                }
            }

            // Product List
            if (uiState.filteredProducts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Filled.Inventory2,
                        title = "المخزون فارغ حالياً",
                        subtitle = "ابدأ بإضافة أصناف المتجر يدوياً أو عبر الإضافة المتعددة أو استيراد CSV.",
                        actionLabel = if (canEditPrices) "إضافة أول صنف" else null,
                        onAction = if (canEditPrices) {
                            { editingProduct = null; showAddProduct = true }
                        } else null
                    )
                }
            } else {
                val listState = rememberLazyListState()
                val shouldLoadMore by remember(uiState.filteredProducts.size, uiState.hasMoreProducts) {
                    derivedStateOf {
                        if (!uiState.hasMoreProducts) false
                        else {
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            lastVisible >= (uiState.filteredProducts.size - 6).coerceAtLeast(0)
                        }
                    }
                }
                LaunchedEffect(listState, uiState.hasMoreProducts, uiState.filteredProducts.size) {
                    snapshotFlow { shouldLoadMore }
                        .distinctUntilChanged()
                        .filter { it }
                        .collect { onLoadMoreProducts() }
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(uiState.filteredProducts, key = { it.id }) { prod ->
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
                    if (uiState.filteredTotalCount > 0) {
                        item(key = "inventory_pagination_footer") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "عرض ${uiState.filteredProducts.size} من أصل ${uiState.filteredTotalCount} صنف",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (uiState.hasMoreProducts) {
                                    OutlinedButton(
                                        onClick = onLoadMoreProducts,
                                        modifier = Modifier.testTag("inventory_load_more_btn")
                                    ) {
                                        Text("عرض المزيد (+50)")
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
        product.quantity <= 0.0 -> Triple("نفد", ext.lossContainer, ext.loss)
        product.quantity <= effectiveThreshold -> Triple("قارب على النفاد", ext.warningContainer, ext.warning)
        else -> Triple("متوفر", ext.profitContainer, ext.profit)
    }

    val retailCurr = CurrencyCode.fromCode(product.retailCurrency)
    val retailUsd = CurrencyConverter.toUsd(product.retailPrice, retailCurr, rate)
    val costUsd = CurrencyConverter.toUsd(product.purchasePrice, CurrencyCode.fromCode(product.purchaseCurrency), rate)
    val pct = ProfitEngine.calculateProfitPercent(costUsd, retailUsd, prefs.profitFormulaMode)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!product.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUri,
                        contentDescription = product.name,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        buildString {
                            append(categoryName)
                            if (product.internalCode.isNotBlank()) append(" • كود: ${product.internalCode}")
                            product.barcode?.takeIf { it.isNotBlank() }?.let { append(" • باركود: $it") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = statusLabel, containerColor = bg, contentColor = fg)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        "مفرق: ${NumberFormatter.formatCurrency(product.retailPrice, retailCurr, prefs.digitStyle)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        NumberFormatter.formatDualCurrency(retailUsd, rate, prefs.digitStyle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "الكمية: ${NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle)} ${product.retailUnit}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (canSeeCost) {
                        Text(
                            "شراء: ${NumberFormatter.formatCurrency(product.purchasePrice, CurrencyCode.fromCode(product.purchaseCurrency), prefs.digitStyle)} (${NumberFormatter.formatPercent(pct, prefs.digitStyle)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.profit
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onShowMovements, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Icon(Icons.Filled.History, contentDescription = "الحركة", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الحركة", style = MaterialTheme.typography.labelMedium)
                }
                if (product.internalCode.isNotBlank()) {
                    IconButton(
                        onClick = onPrintQr,
                        modifier = Modifier.size(48.dp).testTag("product_qr_btn_${product.id}")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = "طباعة ملصق QR")
                    }
                }
                if (canEdit) {
                    OutlinedButton(onClick = onStocktake, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Rule, contentDescription = "جرد", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("جرد", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductEditorDialog(
    initial: ProductEntity?,
    categories: List<CategoryEntity>,
    rate: Double,
    prefs: AppPreferences,
    onSave: (ProductEntity, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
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
    var showScanner by remember { mutableStateOf(false) }
    var showOcrScanner by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) imageUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "إضافة صنف جديد" else "تعديل الصنف") },
        text = {
            Column(
                modifier = Modifier
                    .height(440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showOcrScanner = true },
                    modifier = Modifier.fillMaxWidth().testTag("product_ocr_scan_btn")
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("قراءة ملصق أو فاتورة الصنف بالكاميرا (OCR محلي)")
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الصنف *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
                if (!isNew && !initial?.internalCode.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "الكود الداخلي الثابت (QR): ${initial?.internalCode}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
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

                ExposedDropdownMenuBox(
                    expanded = catExpanded,
                    onExpandedChange = { catExpanded = it }
                ) {
                    val catName = categories.firstOrNull { it.id == selectedCatId }?.name ?: "اختر التصنيف"
                    OutlinedTextField(
                        value = catName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("التصنيف") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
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

                Text("سعر الشراء وعملته:", style = MaterialTheme.typography.labelLarge)
                CurrencySwitchRow(selected = purchaseCurrency, onSelect = { purchaseCurrency = it })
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
                    modifier = Modifier.fillMaxWidth().testTag("product_purchase_price_input")
                )

                Text("سعر المفرق وعملته (ترابط عكسي مع نسبة الربح %):", style = MaterialTheme.typography.labelLarge)
                CurrencySwitchRow(selected = retailCurrency, onSelect = { retailCurrency = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        label = { Text("سعر المفرق") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.2f).testTag("product_retail_price_input")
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

                Text("سعر الجملة وعملته:", style = MaterialTheme.typography.labelLarge)
                CurrencySwitchRow(selected = wholesaleCurrency, onSelect = { wholesaleCurrency = it })
                OutlinedTextField(
                    value = wholesalePrice,
                    onValueChange = { wholesalePrice = it },
                    label = { Text("سعر الجملة") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it },
                        label = { Text("الكمية الحالية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_qty_input")
                    )
                    OutlinedTextField(
                        value = minAlert,
                        onValueChange = { minAlert = it },
                        label = { Text("حد التنبيه") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (imageUri == null) "إضافة صورة اختيارية (Photo Picker)" else "تم اختيار صورة ✓")
                }
            }
        },
        confirmButton = {
            Button(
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
                modifier = Modifier.testTag("product_save_btn")
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )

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
                    imageUri = sourceUri.toString()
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
