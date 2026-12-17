package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.ocr.OcrScanTarget
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.DebtDueDateQuickRow
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.PosCompletionAction
import com.example.ui.viewmodel.PosUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * واجهة المبيع المباشر بملء الشاشة الكاملة:
 * - تخطيط مريح وواسع يمنع تكسر النصوص العربية.
 * - النقر على أي تصنيف (مثل: بناء) يفتح شاشة كاملة لأصناف ذلك التصنيف مع زر عودة للسلة.
 * - البحث بالاسم والباركود + كاميرا مسح، دون أي ذكر لـ SKU.
 */
@Composable
fun QuickSaleDialog(
    uiState: PosUiState,
    prefs: AppPreferences,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onOpenFullPos: () -> Unit,
    onQuickSaleCategoryChange: (String?) -> Unit = {},
    onQuickSaleSearchChange: (String) -> Unit = {},
    onLoadMoreQuickSaleTools: () -> Unit = {},
    onRepriceQuickCart: ((List<SaleCartItem>, SalePriceMode, CurrencyCode, (List<SaleCartItem>) -> Unit) -> Unit)? = null,
    onDebtDueDateChange: (Long?) -> Unit = {},
    onLookupBarcodeForQuickSale: ((String, (ProductEntity) -> Unit, (String) -> Unit) -> Unit)? = null,
    onSubmitCartSale: (
        cartItems: List<SaleCartItem>,
        saleMode: SalePriceMode,
        currency: CurrencyCode,
        customerId: String?,
        customerName: String,
        customerPhone: String?,
        customerAddress: String?,
        paymentMethod: PaymentMethodType,
        paidAmountInCurrency: Double,
        discountInCurrency: Double,
        notes: String,
        action: PosCompletionAction,
        contextForPrint: Context?
    ) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    var showNotesOcr by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var localDebtDueDateAt by remember { mutableStateOf(uiState.debtDueDateAt) }
    var fullScreenCategoryId by remember { mutableStateOf<String?>(null) }

    val inMemoryFallbackMode = uiState.products.isNotEmpty() && uiState.quickSaleTools.isEmpty() && uiState.inStockTotalCount == 0
    val availableProductsFallback = remember(uiState.products, inMemoryFallbackMode) {
        if (inMemoryFallbackMode) uiState.products.filter { it.quantity > 0.0 } else emptyList()
    }
    val effectiveInStockCount = if (inMemoryFallbackMode) availableProductsFallback.size else uiState.inStockTotalCount
    val effectiveCategoryCounts = remember(inMemoryFallbackMode, availableProductsFallback, uiState.inStockCategoryCounts) {
        if (inMemoryFallbackMode) {
            availableProductsFallback.groupingBy { it.categoryId }.eachCount()
        } else {
            uiState.inStockCategoryCounts
        }
    }

    var categoryQuery by remember { mutableStateOf("") }
    var productQueryLocal by remember(uiState.quickSaleProductQuery) { mutableStateOf(uiState.quickSaleProductQuery) }
    val matchingCategories = remember(uiState.categories, categoryQuery) {
        if (categoryQuery.isBlank()) uiState.categories
        else uiState.categories.filter { it.name.contains(categoryQuery.trim(), ignoreCase = true) }
    }

    var selectedCategoryId by remember {
        mutableStateOf(
            if (inMemoryFallbackMode) {
                uiState.categories.firstOrNull { cat ->
                    availableProductsFallback.any { it.categoryId == cat.id }
                }?.id ?: uiState.categories.firstOrNull()?.id
            } else {
                uiState.quickSaleCategoryId
            }
        )
    }

    val activeCategoryId = if (fullScreenCategoryId != null) {
        fullScreenCategoryId
    } else if (categoryQuery.isNotBlank()) {
        if (matchingCategories.any { it.id == selectedCategoryId }) selectedCategoryId
        else matchingCategories.firstOrNull()?.id
    } else {
        selectedCategoryId
    }

    LaunchedEffect(activeCategoryId, inMemoryFallbackMode) {
        if (!inMemoryFallbackMode && activeCategoryId != uiState.quickSaleCategoryId) {
            onQuickSaleCategoryChange(activeCategoryId)
        }
    }

    val categoryTools = remember(
        inMemoryFallbackMode,
        availableProductsFallback,
        uiState.quickSaleTools,
        activeCategoryId,
        categoryQuery,
        matchingCategories,
        productQueryLocal,
        fullScreenCategoryId
    ) {
        if (inMemoryFallbackMode) {
            val q = productQueryLocal.trim()
            val byCat = when {
                fullScreenCategoryId == null && categoryQuery.isNotBlank() && matchingCategories.isEmpty() -> emptyList()
                activeCategoryId != null -> availableProductsFallback.filter { it.categoryId == activeCategoryId }
                else -> availableProductsFallback
            }
            if (q.isBlank()) byCat
            else byCat.filter {
                it.name.contains(q, ignoreCase = true) ||
                    (it.barcode?.contains(q, ignoreCase = true) == true)
            }
        } else {
            if (fullScreenCategoryId == null && categoryQuery.isNotBlank() && matchingCategories.isEmpty()) emptyList()
            else uiState.quickSaleTools
        }
    }
    val categoryToolsTotal = if (inMemoryFallbackMode) categoryTools.size else uiState.quickSaleToolsTotalCount
    val hasMoreTools = !inMemoryFallbackMode && uiState.hasMoreQuickSaleTools && !(fullScreenCategoryId == null && categoryQuery.isNotBlank() && matchingCategories.isEmpty())
    val hasAnyStock = effectiveInStockCount > 0 || categoryTools.isNotEmpty()

    val activeCategoryName = remember(uiState.categories, activeCategoryId, categoryQuery, matchingCategories, fullScreenCategoryId) {
        when {
            fullScreenCategoryId != null -> uiState.categories.firstOrNull { it.id == fullScreenCategoryId }?.name ?: "التصنيف"
            categoryQuery.isNotBlank() && matchingCategories.isEmpty() -> "لا يوجد تصنيف مطابق"
            activeCategoryId == null -> "جميع التصنيفات"
            else -> uiState.categories.firstOrNull { it.id == activeCategoryId }?.name ?: "التصنيف"
        }
    }

    var saleMode by remember { mutableStateOf(SalePriceMode.RETAIL) }
    var currency by remember { mutableStateOf(prefs.displayCurrency) }
    val cartItems = remember { mutableStateListOf<SaleCartItem>() }
    var editingCartItem by remember { mutableStateOf<SaleCartItem?>(null) }

    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    var customerNameInput by remember { mutableStateOf("") }
    var customerPhoneInput by remember { mutableStateOf("") }
    var customerAddressInput by remember { mutableStateOf("") }
    var showBuyerDetails by remember { mutableStateOf(false) }

    var paymentMethod by remember { mutableStateOf(PaymentMethodType.CASH) }
    var paidAmountText by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun priceInCurrency(p: ProductEntity, mode: SalePriceMode, targetCurr: CurrencyCode): Double {
        val raw = if (mode == SalePriceMode.WHOLESALE) p.wholesalePrice else p.retailPrice
        val srcCurr = CurrencyCode.fromCode(if (mode == SalePriceMode.WHOLESALE) p.wholesaleCurrency else p.retailCurrency)
        return CurrencyConverter.convert(raw, srcCurr, targetCurr, uiState.currentExchangeRate)
    }

    fun addOrIncrementTool(prod: ProductEntity) {
        validationError = null
        val existingIdx = cartItems.indexOfFirst { it.productId == prod.id }
        if (existingIdx >= 0) {
            val current = cartItems[existingIdx]
            if (current.quantity + 1.0 > prod.quantity) {
                validationError = "الحد الأقصى المتوفر من ${prod.name} هو ${NumberFormatter.formatNumber(prod.quantity, 0, prefs.digitStyle)}"
                return
            }
            cartItems[existingIdx] = current.copy(quantity = current.quantity + 1.0)
        } else {
            val isWholesale = saleMode == SalePriceMode.WHOLESALE
            val unitPrice = priceInCurrency(prod, saleMode, currency)
            val costUsd = CurrencyConverter.toUsd(
                prod.purchasePrice,
                CurrencyCode.fromCode(prod.purchaseCurrency),
                uiState.currentExchangeRate
            )
            cartItems += SaleCartItem(
                productId = prod.id,
                productName = prod.name,
                sku = prod.sku,
                unitName = if (isWholesale) prod.wholesaleUnit else prod.retailUnit,
                quantity = 1.0,
                availableQuantity = prod.quantity,
                unitPrice = unitPrice,
                priceCurrency = currency,
                costPriceInUsd = costUsd,
                costPriceOriginal = prod.purchasePrice,
                costCurrency = CurrencyCode.fromCode(prod.purchaseCurrency),
                isWholesale = isWholesale
            )
        }
    }

    fun decrementOrRemoveTool(prodId: String) {
        val existingIdx = cartItems.indexOfFirst { it.productId == prodId }
        if (existingIdx >= 0) {
            val current = cartItems[existingIdx]
            if (current.quantity <= 1.0) {
                cartItems.removeAt(existingIdx)
            } else {
                cartItems[existingIdx] = current.copy(quantity = current.quantity - 1.0)
            }
        }
    }

    fun updateSaleModeAndReprice(newMode: SalePriceMode) {
        saleMode = newMode
        if (cartItems.isEmpty()) return
        if (onRepriceQuickCart != null) {
            onRepriceQuickCart(cartItems.toList(), newMode, currency) { repriced ->
                cartItems.clear()
                cartItems.addAll(repriced)
            }
        } else {
            val prodById = (uiState.products + categoryTools).associateBy { it.id }
            for (i in cartItems.indices) {
                val item = cartItems[i]
                val p = prodById[item.productId] ?: continue
                val isWholesale = newMode == SalePriceMode.WHOLESALE
                cartItems[i] = item.copy(
                    unitPrice = priceInCurrency(p, newMode, currency),
                    priceCurrency = currency,
                    unitName = if (isWholesale) p.wholesaleUnit else p.retailUnit,
                    isWholesale = isWholesale
                )
            }
        }
    }

    fun updateCurrencyAndConvert(newCurr: CurrencyCode) {
        if (newCurr == currency) return
        val oldCurr = currency
        currency = newCurr
        for (i in cartItems.indices) {
            val item = cartItems[i]
            val newUnitPrice = CurrencyConverter.convert(item.unitPrice, oldCurr, newCurr, uiState.currentExchangeRate)
            val newDisc = CurrencyConverter.convert(item.discountAmount, oldCurr, newCurr, uiState.currentExchangeRate)
            cartItems[i] = item.copy(
                unitPrice = newUnitPrice,
                discountAmount = newDisc,
                priceCurrency = newCurr
            )
        }
    }

    val subtotalVal = cartItems.sumOf { item ->
        val lineOrig = (item.unitPrice * item.quantity - item.discountAmount).coerceAtLeast(0.0)
        CurrencyConverter.convert(lineOrig, item.priceCurrency, currency, uiState.currentExchangeRate)
    }
    val discountVal = (discountText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val totalAmount = (subtotalVal - discountVal).coerceAtLeast(0.0)

    Dialog(
        onDismissRequest = {
            if (fullScreenCategoryId != null) {
                fullScreenCategoryId = null
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = fullScreenCategoryId != null) {
            fullScreenCategoryId = null
        }

        Surface(
            shape = RoundedCornerShape(0.dp),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("quick_sale_dialog")
        ) {
            AnimatedContent(
                targetState = fullScreenCategoryId,
                label = "quick_sale_fullscreen_mode"
            ) { fsCategoryId ->
                if (fsCategoryId != null) {
                    // Dedicated Full-Screen Category Products View
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("quick_sale_category_fullscreen_view")
                    ) {
                        // Top Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primary)
                                .statusBarsPadding()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { fullScreenCategoryId = null },
                                    modifier = Modifier.testTag("quick_sale_category_back_btn")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "العودة للسلة",
                                        tint = Color.White
                                    )
                                }
                                Column {
                                    Text(
                                        text = "أصناف تصنيف: $activeCategoryName",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$categoryToolsTotal صنف متوفر",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                            }
                        }

                        // Spacious Search + Mode Strip
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = productQueryLocal,
                                    onValueChange = { q ->
                                        productQueryLocal = q
                                        onQuickSaleSearchChange(q)
                                    },
                                    label = { Text("بحث بالاسم أو الباركود...") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (productQueryLocal.isNotEmpty()) {
                                            IconButton(onClick = {
                                                productQueryLocal = ""
                                                onQuickSaleSearchChange("")
                                            }) {
                                                Icon(Icons.Filled.Close, contentDescription = "مسح")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_sale_fs_search_input")
                                )
                                FilledTonalIconButton(
                                    onClick = { showBarcodeScanner = true },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("quick_sale_fs_barcode_btn")
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود الصنف")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = saleMode == SalePriceMode.RETAIL,
                                        onClick = { updateSaleModeAndReprice(SalePriceMode.RETAIL) },
                                        label = { Text("مفرق") }
                                    )
                                    FilterChip(
                                        selected = saleMode == SalePriceMode.WHOLESALE,
                                        onClick = { updateSaleModeAndReprice(SalePriceMode.WHOLESALE) },
                                        label = { Text("جملة") }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = currency == CurrencyCode.USD,
                                        onClick = { updateCurrencyAndConvert(CurrencyCode.USD) },
                                        label = { Text("$") }
                                    )
                                    FilterChip(
                                        selected = currency == CurrencyCode.SYP,
                                        onClick = { updateCurrencyAndConvert(CurrencyCode.SYP) },
                                        label = { Text("ل.س") }
                                    )
                                }
                            }
                        }
                        HorizontalDivider()

                        if (validationError != null) {
                            Surface(color = ext.lossContainer, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = validationError.orEmpty(),
                                    color = ext.loss,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Full-screen Products List
                        val fsListState = rememberLazyListState()
                        val shouldLoadMoreFs by remember(categoryTools.size, hasMoreTools) {
                            derivedStateOf {
                                if (!hasMoreTools) false
                                else {
                                    val lastVisible = fsListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                    lastVisible >= (categoryTools.size - 6).coerceAtLeast(0)
                                }
                            }
                        }
                        LaunchedEffect(fsListState, hasMoreTools, categoryTools.size) {
                            snapshotFlow { shouldLoadMoreFs }
                                .distinctUntilChanged()
                                .filter { it }
                                .collect { onLoadMoreQuickSaleTools() }
                        }

                        LazyColumn(
                            state = fsListState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (categoryTools.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "لا توجد أصناف متوفرة ضمن هذا التصنيف.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                items(categoryTools, key = { it.id }) { prod ->
                                    val inCartQty = cartItems.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0
                                    QuickSaleFullScreenProductCard(
                                        prod = prod,
                                        inCartQty = inCartQty,
                                        dispPrice = priceInCurrency(prod, saleMode, currency),
                                        saleMode = saleMode,
                                        currency = currency,
                                        prefs = prefs,
                                        ext = ext,
                                        onAdd = { addOrIncrementTool(prod) },
                                        onDecrement = { decrementOrRemoveTool(prod.id) }
                                    )
                                }
                                if (hasMoreTools) {
                                    item(key = "fs_load_more") {
                                        OutlinedButton(
                                            onClick = onLoadMoreQuickSaleTools,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                        ) {
                                            Text("عرض المزيد (${categoryTools.size} من $categoryToolsTotal)")
                                        }
                                    }
                                }
                            }
                        }

                        // Sticky Return-to-Cart Footer
                        Surface(
                            tonalElevation = 8.dp,
                            shadowElevation = 8.dp,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .imePadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "المدرج في السلة: ${cartItems.size} صنف",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = NumberFormatter.formatCurrency(totalAmount, currency, prefs.digitStyle),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Button(
                                    onClick = { fullScreenCategoryId = null },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("quick_sale_return_to_cart_btn")
                                ) {
                                    Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "العودة للسلة وإتمام الفاتورة",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Main Full-Screen Direct Sale & Cart View
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primary)
                                .statusBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PointOfSale, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "تسجيل مبيع مباشر",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenFullPos()
                                    },
                                    modifier = Modifier.testTag("quick_sale_open_full_pos_btn")
                                ) {
                                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("السلة الكاملة", color = Color.White, fontSize = 12.sp)
                                }
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                                }
                            }
                        }

                        // Scrollable Body with Responsive Center Constraint for Tablets
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 760.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (!hasAnyStock) {
                                    Text(
                                        "لا توجد أدوات أو أصناف متوفرة في المخزون حالياً. أضف أصنافاً من تبويب المخزون أولاً.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    // 1. Category Input + Barcode/Name Search (Dedicated Full-Width Rows -> ZERO vertical label wrapping!)
                                    Text(
                                        "١) اختر أو اكتب اسم التصنيف أو ابحث عن الصنف",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    OutlinedTextField(
                                        value = categoryQuery,
                                        onValueChange = { q ->
                                            categoryQuery = q
                                            if (q.isNotBlank()) {
                                                val firstMatch = uiState.categories.firstOrNull {
                                                    it.name.contains(q.trim(), ignoreCase = true)
                                                }
                                                if (firstMatch != null) {
                                                    selectedCategoryId = firstMatch.id
                                                    onQuickSaleCategoryChange(firstMatch.id)
                                                }
                                            }
                                        },
                                        label = { Text("اسم التصنيف (مثال: بناء، عدد يدوية...)") },
                                        placeholder = { Text("اكتب للبحث عن التصنيف") },
                                        leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                                        trailingIcon = {
                                            if (categoryQuery.isNotEmpty()) {
                                                IconButton(onClick = { categoryQuery = "" }) {
                                                    Icon(Icons.Filled.Close, contentDescription = "مسح")
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("quick_sale_category_input")
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = productQueryLocal,
                                            onValueChange = { q ->
                                                productQueryLocal = q
                                                onQuickSaleSearchChange(q)
                                            },
                                            label = { Text("بحث بالاسم أو الباركود...") },
                                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                            trailingIcon = {
                                                if (productQueryLocal.isNotEmpty()) {
                                                    IconButton(onClick = {
                                                        productQueryLocal = ""
                                                        onQuickSaleSearchChange("")
                                                    }) {
                                                        Icon(Icons.Filled.Close, contentDescription = "مسح")
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("quick_sale_product_search_input")
                                        )

                                        FilledTonalIconButton(
                                            onClick = { showBarcodeScanner = true },
                                            modifier = Modifier
                                                .size(52.dp)
                                                .testTag("quick_sale_barcode_btn")
                                        ) {
                                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود الصنف")
                                        }
                                    }

                                    // Category Chips: tapping a specific category opens it full-screen!
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (categoryQuery.isBlank()) {
                                            item {
                                                FilterChip(
                                                    selected = activeCategoryId == null,
                                                    onClick = {
                                                        selectedCategoryId = null
                                                        onQuickSaleCategoryChange(null)
                                                    },
                                                    label = { Text("الكل ($effectiveInStockCount)") },
                                                    modifier = Modifier.testTag("quick_sale_category_all")
                                                )
                                            }
                                        }
                                        items(matchingCategories, key = { it.id }) { cat ->
                                            val countInCat = effectiveCategoryCounts[cat.id] ?: 0
                                            FilterChip(
                                                selected = activeCategoryId == cat.id,
                                                onClick = {
                                                    selectedCategoryId = cat.id
                                                    onQuickSaleCategoryChange(cat.id)
                                                    fullScreenCategoryId = cat.id
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.Fullscreen,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text("${cat.name} ($countInCat)") },
                                                modifier = Modifier.testTag("quick_sale_category_${cat.id}")
                                            )
                                        }
                                    }

                                    // 2. Tools in Selected Category (with Fullscreen Expand button)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "٢) أدوات تصنيف: $activeCategoryName",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        "$categoryToolsTotal متوفر",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (activeCategoryId != null) {
                                                    OutlinedButton(
                                                        onClick = { fullScreenCategoryId = activeCategoryId },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("quick_sale_expand_category_btn")
                                                    ) {
                                                        Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("ملء الشاشة", fontSize = 12.sp)
                                                    }
                                                }
                                            }

                                            if (categoryTools.isEmpty()) {
                                                Text(
                                                    "لا توجد أدوات متوفرة ضمن هذا التصنيف.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else if (categoryTools.size <= 12 && !hasMoreTools) {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    categoryTools.forEach { prod ->
                                                        QuickSaleToolItemCard(
                                                            prod = prod,
                                                            inCartQty = cartItems.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0,
                                                            dispPrice = priceInCurrency(prod, saleMode, currency),
                                                            saleMode = saleMode,
                                                            currency = currency,
                                                            prefs = prefs,
                                                            ext = ext,
                                                            onClick = { addOrIncrementTool(prod) }
                                                        )
                                                    }
                                                }
                                            } else {
                                                val toolsListState = rememberLazyListState()
                                                val shouldLoadMoreTools by remember(categoryTools.size, hasMoreTools) {
                                                    derivedStateOf {
                                                        if (!hasMoreTools) false
                                                        else {
                                                            val lastVisible = toolsListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                                            lastVisible >= (categoryTools.size - 5).coerceAtLeast(0)
                                                        }
                                                    }
                                                }
                                                LaunchedEffect(toolsListState, hasMoreTools, categoryTools.size) {
                                                    snapshotFlow { shouldLoadMoreTools }
                                                        .distinctUntilChanged()
                                                        .filter { it }
                                                        .collect { onLoadMoreQuickSaleTools() }
                                                }

                                                LazyColumn(
                                                    state = toolsListState,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 320.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    items(categoryTools, key = { it.id }) { prod ->
                                                        QuickSaleToolItemCard(
                                                            prod = prod,
                                                            inCartQty = cartItems.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0,
                                                            dispPrice = priceInCurrency(prod, saleMode, currency),
                                                            saleMode = saleMode,
                                                            currency = currency,
                                                            prefs = prefs,
                                                            ext = ext,
                                                            onClick = { addOrIncrementTool(prod) }
                                                        )
                                                    }
                                                    if (hasMoreTools) {
                                                        item(key = "quick_sale_load_more") {
                                                            OutlinedButton(
                                                                onClick = onLoadMoreQuickSaleTools,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .testTag("quick_sale_load_more_btn")
                                                            ) {
                                                                Text("عرض المزيد (${categoryTools.size} من $categoryToolsTotal)")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 3. Added Invoice Items (from one or multiple categories)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                "٣) الأدوات المدرجة في الفاتورة (${cartItems.size})",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (cartItems.isEmpty()) {
                                                Text(
                                                    "اضغط على أي أداة أعلاه لإدراجها، أو اضغط على اسم التصنيف لاستعراض أصنافه بملء الشاشة.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else {
                                                cartItems.forEachIndexed { idx, item ->
                                                    val lineOrig = (item.unitPrice * item.quantity - item.discountAmount).coerceAtLeast(0.0)
                                                    val lineDisp = CurrencyConverter.convert(lineOrig, item.priceCurrency, currency, uiState.currentExchangeRate)
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    "${idx + 1}. ${item.productName} (${item.unitName})",
                                                                    fontWeight = FontWeight.Bold,
                                                                    style = MaterialTheme.typography.bodySmall
                                                                )
                                                                Text(
                                                                    "${NumberFormatter.formatCurrency(item.unitPrice, item.priceCurrency, prefs.digitStyle)}" +
                                                                        (if (item.discountAmount > 0) " • خصم ${NumberFormatter.formatCurrency(item.discountAmount, item.priceCurrency, prefs.digitStyle)}" else "") +
                                                                        " = ${NumberFormatter.formatCurrency(lineDisp, currency, prefs.digitStyle)}",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.primary
                                                                )
                                                            }
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                IconButton(
                                                                    onClick = { editingCartItem = item },
                                                                    modifier = Modifier.size(36.dp).testTag("quick_sale_item_edit_${item.productId}")
                                                                ) {
                                                                    Icon(Icons.Filled.Edit, contentDescription = "تعديل السعر", modifier = Modifier.size(16.dp))
                                                                }
                                                                IconButton(
                                                                    onClick = {
                                                                        if (item.quantity <= 1.0) {
                                                                            cartItems.removeAt(idx)
                                                                        } else {
                                                                            cartItems[idx] = item.copy(quantity = item.quantity - 1.0)
                                                                        }
                                                                    },
                                                                    modifier = Modifier.size(36.dp).testTag("quick_sale_item_dec_${item.productId}")
                                                                ) {
                                                                    Icon(Icons.Filled.Remove, contentDescription = "إنقاص", modifier = Modifier.size(16.dp))
                                                                }
                                                                Text(
                                                                    NumberFormatter.formatNumber(item.quantity, 0, prefs.digitStyle),
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                                )
                                                                IconButton(
                                                                    onClick = {
                                                                        if (item.quantity + 1.0 <= item.availableQuantity) {
                                                                            cartItems[idx] = item.copy(quantity = item.quantity + 1.0)
                                                                        } else {
                                                                            validationError = "الحد الأقصى المتوفر من ${item.productName} هو ${item.availableQuantity}"
                                                                        }
                                                                    },
                                                                    modifier = Modifier.size(36.dp).testTag("quick_sale_item_inc_${item.productId}")
                                                                ) {
                                                                    Icon(Icons.Filled.Add, contentDescription = "زيادة", modifier = Modifier.size(16.dp))
                                                                }
                                                                IconButton(
                                                                    onClick = { cartItems.removeAt(idx) },
                                                                    modifier = Modifier.size(36.dp).testTag("quick_sale_item_remove_${item.productId}")
                                                                ) {
                                                                    Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                                }
                                                            }
                                                        }
                                                        if (idx < cartItems.lastIndex) {
                                                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 4. Optional Customer Name + Saved Customers + Phone/Address
                                    Text(
                                        "٤) بيانات المشتري (اختياري)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    OutlinedTextField(
                                        value = customerNameInput,
                                        onValueChange = { typed ->
                                            customerNameInput = typed
                                            if (selectedCustomerId != null) {
                                                val saved = uiState.customers.firstOrNull { it.id == selectedCustomerId }
                                                if (saved?.name != typed) {
                                                    selectedCustomerId = null
                                                }
                                            }
                                        },
                                        label = { Text("اسم الزبون / المشتري (اختياري)") },
                                        placeholder = { Text("اتركه فارغاً لـ زبون نقدي") },
                                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("quick_sale_customer_name_input")
                                    )

                                    if (uiState.customers.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            item {
                                                FilterChip(
                                                    selected = selectedCustomerId == null && customerNameInput.isBlank(),
                                                    onClick = {
                                                        selectedCustomerId = null
                                                        customerNameInput = ""
                                                        customerPhoneInput = ""
                                                        customerAddressInput = ""
                                                    },
                                                    label = { Text("زبون نقدي") }
                                                )
                                            }
                                            items(uiState.customers, key = { it.id }) { cust ->
                                                FilterChip(
                                                    selected = selectedCustomerId == cust.id,
                                                    onClick = {
                                                        selectedCustomerId = cust.id
                                                        customerNameInput = cust.name
                                                        customerPhoneInput = cust.phone.orEmpty()
                                                        customerAddressInput = cust.address.orEmpty()
                                                        validationError = null
                                                    },
                                                    label = { Text(cust.name) },
                                                    modifier = Modifier.testTag("quick_sale_customer_${cust.id}")
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showBuyerDetails = !showBuyerDetails }
                                            .padding(vertical = 4.dp)
                                            .testTag("quick_sale_toggle_buyer_details"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (showBuyerDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "إضافة هاتف وعنوان المشتري على الفاتورة (اختياري)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    AnimatedVisibility(visible = showBuyerDetails) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedTextField(
                                                value = customerPhoneInput,
                                                onValueChange = { customerPhoneInput = it },
                                                label = { Text("رقم الهاتف") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("quick_sale_customer_phone_input")
                                            )
                                            OutlinedTextField(
                                                value = customerAddressInput,
                                                onValueChange = { customerAddressInput = it },
                                                label = { Text("العنوان") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth().testTag("quick_sale_customer_address_input")
                                            )
                                        }
                                    }

                                    // 5. Mode, Currency, Payment Method, Discount, Notes
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilterChip(
                                            selected = saleMode == SalePriceMode.RETAIL,
                                            onClick = { updateSaleModeAndReprice(SalePriceMode.RETAIL) },
                                            label = { Text("مفرق") },
                                            modifier = Modifier.testTag("quick_sale_retail_chip")
                                        )
                                        FilterChip(
                                            selected = saleMode == SalePriceMode.WHOLESALE,
                                            onClick = { updateSaleModeAndReprice(SalePriceMode.WHOLESALE) },
                                            label = { Text("جملة") },
                                            modifier = Modifier.testTag("quick_sale_wholesale_chip")
                                        )
                                    }

                                    CurrencySwitchRow(selected = currency, onSelect = { updateCurrencyAndConvert(it) })

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = paymentMethod == PaymentMethodType.CASH,
                                            onClick = { paymentMethod = PaymentMethodType.CASH },
                                            label = { Text("نقدية") },
                                            modifier = Modifier.testTag("quick_sale_pay_cash")
                                        )
                                        FilterChip(
                                            selected = paymentMethod == PaymentMethodType.CREDIT,
                                            onClick = { paymentMethod = PaymentMethodType.CREDIT },
                                            label = { Text("آجلة (دين)") },
                                            modifier = Modifier.testTag("quick_sale_pay_credit")
                                        )
                                        FilterChip(
                                            selected = paymentMethod == PaymentMethodType.PARTIAL,
                                            onClick = { paymentMethod = PaymentMethodType.PARTIAL },
                                            label = { Text("تقسيط / جزئية") },
                                            modifier = Modifier.testTag("quick_sale_pay_partial")
                                        )
                                    }

                                    if (paymentMethod != PaymentMethodType.CASH) {
                                        DebtDueDateQuickRow(
                                            selectedDueDateAt = localDebtDueDateAt,
                                            onSelectDueDateAt = { due ->
                                                localDebtDueDateAt = due
                                                onDebtDueDateChange(due)
                                            },
                                            testTagPrefix = "quick_sale_debt_due"
                                        )
                                    }

                                    if (paymentMethod == PaymentMethodType.PARTIAL) {
                                        OutlinedTextField(
                                            value = paidAmountText,
                                            onValueChange = { paidAmountText = it },
                                            label = { Text("المبلغ المدفوع (${currency.symbolAr})") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    OutlinedTextField(
                                        value = discountText,
                                        onValueChange = { discountText = it },
                                        label = { Text("خصم إجمالي (${currency.symbolAr})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = noteText,
                                        onValueChange = { noteText = it },
                                        label = { Text("ملاحظات إضافية") },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { showNotesOcr = true },
                                                modifier = Modifier.testTag("quick_sale_notes_ocr_btn")
                                            ) {
                                                Icon(Icons.Filled.DocumentScanner, contentDescription = "قراءة ملاحظة بالكاميرا (OCR محلي)")
                                            }
                                        },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("المجموع النهائي (${cartItems.size} بند):", style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                text = NumberFormatter.formatCurrency(totalAmount, currency, prefs.digitStyle),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    if (validationError != null) {
                                        Text(
                                            text = validationError.orEmpty(),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        // Sticky Safe Bottom Action Bar
                        if (hasAnyStock) {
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
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) { Text("إلغاء", maxLines = 1) }
                                        OutlinedButton(
                                            enabled = !isSubmitting,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            onClick = {
                                                if (cartItems.isEmpty()) {
                                                    validationError = "أدرج أداة واحدة على الأقل من التصنيفات"
                                                    return@OutlinedButton
                                                }
                                                if (paymentMethod != PaymentMethodType.CASH && selectedCustomerId == null) {
                                                    validationError = "اختر زبوناً مسجلاً للدفع الآجل أو الجزئي"
                                                    return@OutlinedButton
                                                }
                                                onSubmitCartSale(
                                                    cartItems.toList(),
                                                    saleMode,
                                                    currency,
                                                    selectedCustomerId,
                                                    customerNameInput.trim().ifBlank { "زبون نقدي" },
                                                    customerPhoneInput.trim().takeIf { it.isNotBlank() },
                                                    customerAddressInput.trim().takeIf { it.isNotBlank() },
                                                    paymentMethod,
                                                    paidAmountText.toDoubleOrNull() ?: 0.0,
                                                    discountVal,
                                                    noteText,
                                                    PosCompletionAction.SAVE_AND_PRINT,
                                                    context
                                                )
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("quick_sale_thermal_print_btn")
                                        ) {
                                            Icon(Icons.Filled.Print, contentDescription = "طباعة حرارية", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("حراري", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            enabled = !isSubmitting,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            onClick = {
                                                if (cartItems.isEmpty()) {
                                                    validationError = "أدرج أداة واحدة على الأقل من التصنيفات"
                                                    return@OutlinedButton
                                                }
                                                if (paymentMethod != PaymentMethodType.CASH && selectedCustomerId == null) {
                                                    validationError = "اختر زبوناً مسجلاً للدفع الآجل أو الجزئي"
                                                    return@OutlinedButton
                                                }
                                                onSubmitCartSale(
                                                    cartItems.toList(),
                                                    saleMode,
                                                    currency,
                                                    selectedCustomerId,
                                                    customerNameInput.trim().ifBlank { "زبون نقدي" },
                                                    customerPhoneInput.trim().takeIf { it.isNotBlank() },
                                                    customerAddressInput.trim().takeIf { it.isNotBlank() },
                                                    paymentMethod,
                                                    paidAmountText.toDoubleOrNull() ?: 0.0,
                                                    discountVal,
                                                    noteText,
                                                    PosCompletionAction.SAVE_AND_PDF,
                                                    context
                                                )
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("quick_sale_pdf_btn")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("PDF", maxLines = 1)
                                        }
                                        Button(
                                            enabled = !isSubmitting,
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            onClick = {
                                                if (cartItems.isEmpty()) {
                                                    validationError = "أدرج أداة واحدة على الأقل من التصنيفات"
                                                    return@Button
                                                }
                                                if (paymentMethod != PaymentMethodType.CASH && selectedCustomerId == null) {
                                                    validationError = "اختر زبوناً مسجلاً للدفع الآجل أو الجزئي"
                                                    return@Button
                                                }
                                                onSubmitCartSale(
                                                    cartItems.toList(),
                                                    saleMode,
                                                    currency,
                                                    selectedCustomerId,
                                                    customerNameInput.trim().ifBlank { "زبون نقدي" },
                                                    customerPhoneInput.trim().takeIf { it.isNotBlank() },
                                                    customerAddressInput.trim().takeIf { it.isNotBlank() },
                                                    paymentMethod,
                                                    paidAmountText.toDoubleOrNull() ?: 0.0,
                                                    discountVal,
                                                    noteText,
                                                    PosCompletionAction.SAVE_ONLY,
                                                    context
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("quick_sale_confirm_btn")
                                        ) {
                                            Text("إتمام الفاتورة", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onDismiss) { Text("إغلاق") }
                            }
                        }
                    }
                }
            }
        }
    }

    editingCartItem?.let { item ->
        var priceText by remember(item) { mutableStateOf(item.unitPrice.toString()) }
        var itemDiscText by remember(item) { mutableStateOf(item.discountAmount.toString()) }
        AlertDialog(
            onDismissRequest = { editingCartItem = null },
            title = { Text("تعديل سعر وخصم: ${item.productName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("سعر الوحدة (${item.priceCurrency.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = itemDiscText,
                        onValueChange = { itemDiscText = it },
                        label = { Text("خصم البند (${item.priceCurrency.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val idx = cartItems.indexOfFirst { it.productId == item.productId }
                    if (idx >= 0) {
                        cartItems[idx] = cartItems[idx].copy(
                            unitPrice = (priceText.toDoubleOrNull() ?: item.unitPrice).coerceAtLeast(0.0),
                            discountAmount = (itemDiscText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        )
                    }
                    editingCartItem = null
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { editingCartItem = null }) { Text("إلغاء") }
            }
        )
    }

    if (showNotesOcr) {
        OfflineOcrScannerDialog(
            target = OcrScanTarget.NOTES,
            onApplyResult = { parsed, _ ->
                val textToAdd = parsed.normalizedText.ifBlank { parsed.suggestedNotes }
                noteText = if (noteText.isBlank()) textToAdd else "$noteText | $textToAdd"
                showNotesOcr = false
            },
            onDismiss = { showNotesOcr = false }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                showBarcodeScanner = false
                val normalizedCode = com.example.core.printing.QrCodeGenerator.extractLookupCode(code)
                if (onLookupBarcodeForQuickSale != null) {
                    onLookupBarcodeForQuickSale(
                        normalizedCode,
                        { found ->
                            if (found.quantity <= 0.0) {
                                validationError = "الصنف ${found.name} غير متوفر حالياً (نفد من المخزون)"
                            } else {
                                addOrIncrementTool(found)
                            }
                        },
                        { missedCode ->
                            productQueryLocal = missedCode
                            onQuickSaleSearchChange(missedCode)
                            validationError = "لم يتم العثور على صنف بالكود أو الباركود: $missedCode"
                        }
                    )
                } else {
                    val localMatch = (uiState.products + categoryTools).firstOrNull {
                        it.internalCode.equals(normalizedCode, ignoreCase = true) ||
                            it.barcode?.equals(normalizedCode, ignoreCase = true) == true
                    }
                    if (localMatch != null && localMatch.quantity > 0.0) {
                        addOrIncrementTool(localMatch)
                    } else {
                        productQueryLocal = normalizedCode
                        onQuickSaleSearchChange(normalizedCode)
                    }
                }
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }
}

@Composable
private fun QuickSaleToolItemCard(
    prod: ProductEntity,
    inCartQty: Double,
    dispPrice: Double,
    saleMode: SalePriceMode,
    currency: CurrencyCode,
    prefs: AppPreferences,
    ext: com.example.ui.theme.MamoExtendedColors,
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
private fun QuickSaleFullScreenProductCard(
    prod: ProductEntity,
    inCartQty: Double,
    dispPrice: Double,
    saleMode: SalePriceMode,
    currency: CurrencyCode,
    prefs: AppPreferences,
    ext: com.example.ui.theme.MamoExtendedColors,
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(36.dp)
                    ) {
                        IconButton(onClick = onDecrement) {
                            Icon(Icons.Filled.Remove, contentDescription = "إنقاص", modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        NumberFormatter.formatNumber(inCartQty, 0, prefs.digitStyle),
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = CircleShape,
                        color = ext.profit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        IconButton(onClick = onAdd) {
                            Icon(Icons.Filled.Add, contentDescription = "زيادة", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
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
private fun QuickSaleWhiteBgThumb(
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
                    modifier = Modifier.fillMaxSize().padding(3.dp)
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
