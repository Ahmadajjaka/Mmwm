package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ProductionQuantityLimits
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.ui.components.AdminPinVerificationDialog
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QrLabelPrintDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.StockMovementFilter
import com.example.ui.viewmodel.StockMovementsUiState
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockMovementsScreen(
    uiState: StockMovementsUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (StockMovementFilter) -> Unit,
    onOpenInventory: () -> Unit,
    onOpenLowStockInInventory: () -> Unit = onOpenInventory,
    onOpenOutOfStockInInventory: () -> Unit = onOpenInventory,
    onOpenProductInInventory: (ProductEntity) -> Unit = { onOpenInventory() },
    onOpenProductNameInInventory: (String) -> Unit = { onOpenInventory() },
    onRecordStocktake: (productId: String, actualQty: Double, note: String?) -> Unit = { _, _, _ -> },
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null,
    onPrintQrLabelsPdf: (List<QrLabelPrintItem>) -> Unit = {},
    onPrintQrLabelsThermal: (List<QrLabelPrintItem>) -> Unit = {},
    onExportMovementsCsv: ((Uri, List<StockMovementEntity>) -> Unit)? = null,
    onExportMovementsPdf: ((List<StockMovementEntity>, String) -> Unit)? = null
) {
    val ext = LocalMamoColors.current
    val alertLowTotal = uiState.lowStockTotalCount + uiState.outOfStockTotalCount
    val alertLowCount = if (alertLowTotal > 0) alertLowTotal else uiState.lowStockProducts.size

    var selectedProductForAction by remember { mutableStateOf<ProductEntity?>(null) }
    var selectedMovementForDetail by remember { mutableStateOf<StockMovementEntity?>(null) }
    var stocktakeProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showQuickStocktakePicker by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var scannerTargetForStocktake by remember { mutableStateOf(false) }
    var qrPrintItems by remember { mutableStateOf<List<QrLabelPrintItem>?>(null) }
    var pendingAdminGate by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    val availableProducts = remember(
        uiState.allProductsForPicker,
        uiState.lowStockProducts,
        uiState.outOfStockProducts,
        uiState.stagnantProducts
    ) {
        if (uiState.allProductsForPicker.isNotEmpty()) {
            uiState.allProductsForPicker
        } else {
            (uiState.lowStockProducts + uiState.outOfStockProducts + uiState.stagnantProducts)
                .distinctBy { it.id }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportMovementsCsv?.invoke(uri, uiState.movements)
        }
    }

    fun triggerStocktake(product: ProductEntity, actualQty: Double, note: String?) {
        if (onVerifyAdminPin != null && abs(actualQty - product.quantity) > 0.0001) {
            pendingAdminGate = Triple(
                "اعتماد جرد وتعديل كمية",
                "تعديل كمية (${product.name}) من ${NumberFormatter.formatNumber(product.quantity, 1, prefs.digitStyle)} إلى ${NumberFormatter.formatNumber(actualQty, 1, prefs.digitStyle)} يتطلب رمز PIN المدير."
            ) {
                onRecordStocktake(product.id, actualQty, note)
            }
        } else {
            onRecordStocktake(product.id, actualQty, note)
        }
    }

    BackHandler {
        when {
            pendingAdminGate != null -> pendingAdminGate = null
            qrPrintItems != null -> qrPrintItems = null
            stocktakeProduct != null -> stocktakeProduct = null
            showScannerDialog -> showScannerDialog = false
            showQuickStocktakePicker -> showQuickStocktakePicker = false
            selectedProductForAction != null -> selectedProductForAction = null
            selectedMovementForDetail != null -> selectedMovementForDetail = null
            else -> onBack()
        }
    }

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
            // 1) Interactive KPI Overview Row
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
                        selected = uiState.filter == StockMovementFilter.ALL,
                        onClick = { onSelectFilter(StockMovementFilter.ALL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_kpi_all")
                    )
                    StockSummaryChip(
                        label = "منخفض",
                        count = uiState.lowStockTotalCount,
                        containerColor = ext.warningContainer,
                        contentColor = ext.warning,
                        digits = prefs.digitStyle,
                        selected = uiState.filter == StockMovementFilter.LOW_STOCK,
                        onClick = {
                            onSelectFilter(
                                if (uiState.filter == StockMovementFilter.LOW_STOCK) StockMovementFilter.ALL
                                else StockMovementFilter.LOW_STOCK
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_kpi_low")
                    )
                    StockSummaryChip(
                        label = "نافد",
                        count = uiState.outOfStockTotalCount,
                        containerColor = ext.lossContainer,
                        contentColor = ext.loss,
                        digits = prefs.digitStyle,
                        selected = uiState.filter == StockMovementFilter.OUT_OF_STOCK,
                        onClick = {
                            onSelectFilter(
                                if (uiState.filter == StockMovementFilter.OUT_OF_STOCK) StockMovementFilter.ALL
                                else StockMovementFilter.OUT_OF_STOCK
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_kpi_out")
                    )
                    StockSummaryChip(
                        label = "راكد",
                        count = uiState.stagnantTotalCount,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        digits = prefs.digitStyle,
                        selected = uiState.filter == StockMovementFilter.STAGNANT,
                        onClick = {
                            onSelectFilter(
                                if (uiState.filter == StockMovementFilter.STAGNANT) StockMovementFilter.ALL
                                else StockMovementFilter.STAGNANT
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_kpi_stagnant")
                    )
                }
            }

            // 2) Low Stock Alert Banner
            if (alertLowCount > 0) {
                item {
                    val bannerSelected = uiState.filter == StockMovementFilter.LOW_STOCK
                    Surface(
                        onClick = {
                            onSelectFilter(
                                if (bannerSelected) StockMovementFilter.ALL
                                else StockMovementFilter.LOW_STOCK
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = ext.mintBanner,
                        border = BorderStroke(
                            width = if (bannerSelected) 1.8.dp else 1.dp,
                            color = ext.profit.copy(alpha = if (bannerSelected) 0.7f else 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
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

            // 3) Search, Clear, Scan, Actions & Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("بحث باسم الصنف أو الكود أو الموظف أو الملاحظة...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchChange("") },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("stock_movements_clear_search_btn")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        scannerTargetForStocktake = false
                                        showScannerDialog = true
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("stock_movements_scan_btn")
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود أو QR")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_movements_search_input")
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("stock_movements_actions_row")
                    ) {
                        item {
                            FilledTonalButton(
                                onClick = { showQuickStocktakePicker = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stock_movements_quick_stocktake_btn")
                            ) {
                                Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("جرد سريع")
                            }
                        }
                        if (onExportMovementsCsv != null) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        csvExportLauncher.launch("stock_movements_${NumberFormatter.todayDateKey()}.csv")
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("stock_movements_export_csv_btn")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير CSV")
                                }
                            }
                        }
                        if (onExportMovementsPdf != null) {
                            item {
                                OutlinedButton(
                                    onClick = { onExportMovementsPdf(uiState.movements, uiState.filter.labelAr) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("stock_movements_export_pdf_btn")
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير PDF")
                                }
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("stock_movements_filter_row")
                    ) {
                        items(StockMovementFilter.entries) { filter ->
                            FilterChip(
                                selected = uiState.filter == filter,
                                onClick = { onSelectFilter(filter) },
                                label = { Text(filter.labelAr) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stock_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 4) Flagged Product Sections based on selected Filter
            when (uiState.filter) {
                StockMovementFilter.ALL,
                StockMovementFilter.LOW_STOCK -> {
                    if (uiState.lowStockProducts.isNotEmpty()) {
                        item {
                            ProductSectionHeader(
                                title = "أصناف تحتاج إعادة طلب (${uiState.lowStockProducts.size})",
                                actionLabel = "عرض في المخزون ‹",
                                actionTag = "stock_movements_view_all_inventory_btn",
                                accentColor = ext.profit,
                                onActionClick = onOpenLowStockInInventory
                            )
                        }
                        item {
                            val previewList = if (uiState.filter == StockMovementFilter.LOW_STOCK) {
                                uiState.lowStockProducts
                            } else {
                                uiState.lowStockProducts.take(6)
                            }
                            ProductGroupCard(
                                products = previewList,
                                categoryNameById = uiState.categoryNameById,
                                prefs = prefs,
                                rowTagPrefix = "low_stock_row",
                                badgeMode = ProductBadgeMode.LOW_OR_OUT,
                                onProductClick = { selectedProductForAction = it }
                            )
                        }
                    } else if (uiState.filter == StockMovementFilter.LOW_STOCK) {
                        item {
                            EmptyStateView(
                                icon = Icons.Filled.Inventory2,
                                title = "لا توجد أصناف منخفضة المخزون",
                                subtitle = "جميع الأصناف ضمن الحدود الآمنة حالياً.",
                                actionLabel = "عرض جميع الحركات",
                                onAction = { onSelectFilter(StockMovementFilter.ALL) },
                                modifier = Modifier.testTag("stock_movements_empty_low_stock")
                            )
                        }
                    }
                }

                StockMovementFilter.OUT_OF_STOCK -> {
                    if (uiState.outOfStockProducts.isNotEmpty()) {
                        item {
                            ProductSectionHeader(
                                title = "الأصناف النافدة من المخزون (${uiState.outOfStockProducts.size})",
                                actionLabel = "عرض في المخزون ‹",
                                actionTag = "stock_movements_view_out_inventory_btn",
                                accentColor = ext.loss,
                                onActionClick = onOpenOutOfStockInInventory
                            )
                        }
                        item {
                            ProductGroupCard(
                                products = uiState.outOfStockProducts,
                                categoryNameById = uiState.categoryNameById,
                                prefs = prefs,
                                rowTagPrefix = "out_stock_row",
                                badgeMode = ProductBadgeMode.OUT_ONLY,
                                onProductClick = { selectedProductForAction = it }
                            )
                        }
                    } else {
                        item {
                            EmptyStateView(
                                icon = Icons.Filled.ProductionQuantityLimits,
                                title = "لا توجد أصناف نافدة",
                                subtitle = "كل الأصناف متوفرة في المستودع حالياً.",
                                actionLabel = "عرض جميع الحركات",
                                onAction = { onSelectFilter(StockMovementFilter.ALL) },
                                modifier = Modifier.testTag("stock_movements_empty_out_stock")
                            )
                        }
                    }
                }

                StockMovementFilter.STAGNANT -> {
                    if (uiState.stagnantProducts.isNotEmpty()) {
                        item {
                            ProductSectionHeader(
                                title = "الأصناف الراكدة (+30 يوم بلا بيع) (${uiState.stagnantProducts.size})",
                                actionLabel = "عرض في المخزون ‹",
                                actionTag = "stock_movements_view_stagnant_inventory_btn",
                                accentColor = MaterialTheme.colorScheme.primary,
                                onActionClick = onOpenInventory
                            )
                        }
                        item {
                            ProductGroupCard(
                                products = uiState.stagnantProducts,
                                categoryNameById = uiState.categoryNameById,
                                prefs = prefs,
                                rowTagPrefix = "stagnant_stock_row",
                                badgeMode = ProductBadgeMode.STAGNANT,
                                onProductClick = { selectedProductForAction = it }
                            )
                        }
                    } else {
                        item {
                            EmptyStateView(
                                icon = Icons.Filled.HourglassBottom,
                                title = "لا توجد أصناف راكدة",
                                subtitle = "كل الأصناف المتوفرة شهدت حركة بيع حديثة.",
                                actionLabel = "عرض جميع الحركات",
                                onAction = { onSelectFilter(StockMovementFilter.ALL) },
                                modifier = Modifier.testTag("stock_movements_empty_stagnant")
                            )
                        }
                    }
                }

                else -> Unit
            }

            // 5) Chronological Stock Movements Stream
            val showMovementsSection = uiState.filter != StockMovementFilter.LOW_STOCK &&
                uiState.filter != StockMovementFilter.OUT_OF_STOCK &&
                uiState.filter != StockMovementFilter.STAGNANT

            if (showMovementsSection) {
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
                            subtitle = "ستظهر هنا كل عمليات البيع والشراء والجرد والمرتجعات تلقائياً.",
                            actionLabel = if (uiState.searchQuery.isNotEmpty() || uiState.filter != StockMovementFilter.ALL) "إعادة ضبط الفلتر" else null,
                            onAction = if (uiState.searchQuery.isNotEmpty() || uiState.filter != StockMovementFilter.ALL) {
                                {
                                    onSearchChange("")
                                    onSelectFilter(StockMovementFilter.ALL)
                                }
                            } else null,
                            modifier = Modifier.testTag("stock_movements_empty_movements")
                        )
                    }
                } else {
                    items(uiState.movements, key = { it.id }) { movement ->
                        StockMovementItemCard(
                            movement = movement,
                            prefs = prefs,
                            onClick = { selectedMovementForDetail = movement }
                        )
                    }
                }
            }
        }
    }

    selectedProductForAction?.let { product ->
        val catName = uiState.categoryNameById[product.categoryId] ?: "خردوات وأدوات"
        StockProductActionDialog(
            product = product,
            categoryName = catName,
            prefs = prefs,
            onDismiss = { selectedProductForAction = null },
            onStartStocktake = {
                selectedProductForAction = null
                stocktakeProduct = product
            },
            onFilterMovementsForProduct = {
                selectedProductForAction = null
                onSelectFilter(StockMovementFilter.ALL)
                onSearchChange(product.name)
            },
            onPrintQrLabel = {
                selectedProductForAction = null
                qrPrintItems = listOf(
                    QrLabelPrintItem(
                        productId = product.id,
                        productName = product.name,
                        internalCode = product.internalCode,
                        copies = 1
                    )
                )
            },
            onOpenInInventory = {
                selectedProductForAction = null
                onOpenProductInInventory(product)
            }
        )
    }

    selectedMovementForDetail?.let { movement ->
        val linkedProduct = uiState.productsById[movement.productId]
            ?: (uiState.lowStockProducts + uiState.outOfStockProducts + uiState.stagnantProducts)
                .firstOrNull { it.id == movement.productId }
        StockMovementDetailsDialog(
            movement = movement,
            linkedProduct = linkedProduct,
            prefs = prefs,
            onDismiss = { selectedMovementForDetail = null },
            onFilterMovementsForProduct = {
                selectedMovementForDetail = null
                onSelectFilter(StockMovementFilter.ALL)
                onSearchChange(movement.productName)
            },
            onStartStocktake = linkedProduct?.let { prod ->
                {
                    selectedMovementForDetail = null
                    stocktakeProduct = prod
                }
            },
            onOpenInInventory = {
                selectedMovementForDetail = null
                if (linkedProduct != null) {
                    onOpenProductInInventory(linkedProduct)
                } else {
                    onOpenProductNameInInventory(movement.productName)
                }
            }
        )
    }

    if (showQuickStocktakePicker) {
        QuickStocktakePickerDialog(
            products = availableProducts,
            categoryNameById = uiState.categoryNameById,
            prefs = prefs,
            onSelectProduct = { prod ->
                showQuickStocktakePicker = false
                stocktakeProduct = prod
            },
            onOpenScanner = {
                scannerTargetForStocktake = true
                showScannerDialog = true
            },
            onDismiss = { showQuickStocktakePicker = false }
        )
    }

    if (showScannerDialog) {
        BarcodeScannerDialog(
            onBarcodeScanned = { rawCode ->
                val lookup = QrCodeGenerator.extractLookupCode(rawCode).trim()
                showScannerDialog = false
                if (scannerTargetForStocktake) {
                    val matched = availableProducts.firstOrNull { p ->
                        p.internalCode.equals(lookup, ignoreCase = true) ||
                            p.sku.equals(lookup, ignoreCase = true) ||
                            p.barcode.equals(lookup, ignoreCase = true) ||
                            p.name.contains(lookup, ignoreCase = true)
                    }
                    if (matched != null) {
                        showQuickStocktakePicker = false
                        stocktakeProduct = matched
                    } else {
                        showQuickStocktakePicker = false
                        onSearchChange(lookup)
                    }
                } else {
                    onSearchChange(lookup)
                }
            },
            onDismiss = { showScannerDialog = false }
        )
    }

    stocktakeProduct?.let { prod ->
        StockMovementsStocktakeDialog(
            product = prod,
            prefs = prefs,
            onConfirm = { actualQty, note ->
                stocktakeProduct = null
                triggerStocktake(prod, actualQty, note)
            },
            onDismiss = { stocktakeProduct = null }
        )
    }

    qrPrintItems?.let { items ->
        QrLabelPrintDialog(
            initialItems = items,
            storeName = prefs.storeName,
            onPrintThermal = onPrintQrLabelsThermal,
            onExportA4Pdf = onPrintQrLabelsPdf,
            onDismiss = { qrPrintItems = null }
        )
    }

    pendingAdminGate?.let { (title, desc, action) ->
        if (onVerifyAdminPin != null) {
            AdminPinVerificationDialog(
                title = title,
                actionDescription = desc,
                onVerifyPin = { pin -> onVerifyAdminPin(pin, title) },
                onVerified = {
                    pendingAdminGate = null
                    action()
                },
                onDismiss = { pendingAdminGate = null }
            )
        }
    }
}

private enum class ProductBadgeMode { LOW_OR_OUT, OUT_ONLY, STAGNANT }

@Composable
private fun ProductSectionHeader(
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
private fun ProductGroupCard(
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
private fun StockSummaryChip(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    digits: com.example.domain.model.DigitStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = if (selected) BorderStroke(1.8.dp, contentColor) else null,
        modifier = modifier.minimumInteractiveComponentSize()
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
                    Icon(Icons.Filled.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun StockMovementItemCard(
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
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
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
