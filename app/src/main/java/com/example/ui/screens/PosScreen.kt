package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.UserRole
import com.example.core.ocr.OcrScanTarget
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.DebtDueDateQuickRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.PosCompletionAction
import com.example.ui.viewmodel.PosUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    uiState: PosUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    isSubmitting: Boolean,
    onSelectCategory: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onSaleModeChange: (SalePriceMode) -> Unit,
    onDisplayCurrencyChange: (CurrencyCode) -> Unit,
    onAddProduct: (ProductEntity) -> Unit,
    onUpdateQty: (String, Double) -> Unit,
    onUpdatePriceAndDiscount: (String, Double, Double) -> Unit,
    onSelectCustomer: (String?, String) -> Unit,
    onQuickAddCustomer: (String, String?) -> Unit,
    onPaymentMethodChange: (PaymentMethodType) -> Unit,
    onPaidAmountChange: (String) -> Unit,
    onDiscountChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onCompleteSale: (PosCompletionAction, android.content.Context) -> Unit,
    onLoadMoreProducts: () -> Unit = {},
    onDebtDueDateChange: (Long?) -> Unit = {},
    onClearCart: () -> Unit = {},
    onParkCart: () -> Unit = {},
    onResumeParkedCart: (String) -> Unit = {},
    onRemoveParkedCart: (String) -> Unit = {},
    onOpenCategories: () -> Unit = {}
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canEditPrice = session.role == UserRole.ADMIN || session.permissions.canEditPrices

    var showScanner by remember { mutableStateOf(false) }
    var showNotesOcr by remember { mutableStateOf(false) }
    var showCartSheet by remember { mutableStateOf(false) }
    var showParkedCartsDialog by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showQuickAddCustomer by remember { mutableStateOf(false) }
    var editingCartItem by remember { mutableStateOf<SaleCartItem?>(null) }
    var categoryQuery by remember { mutableStateOf("") }
    var customCustomerName by remember(uiState.selectedCustomerId, uiState.selectedCustomerName) {
        mutableStateOf(
            if (uiState.selectedCustomerId != null || uiState.selectedCustomerName != "زبون نقدي") {
                uiState.selectedCustomerName
            } else {
                ""
            }
        )
    }

    var fullScreenCategoryId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = fullScreenCategoryId != null) {
        fullScreenCategoryId = null
    }

    val cartQtyByProductId = remember(uiState.cart) {
        uiState.cart.associate { it.productId to it.quantity }
    }
    val productImageById = remember(uiState.products, uiState.filteredProducts) {
        buildMap {
            uiState.filteredProducts.forEach { if (!it.imageUri.isNullOrBlank()) put(it.id, it.imageUri) }
            uiState.products.forEach { if (!it.imageUri.isNullOrBlank()) put(it.id, it.imageUri) }
        }
    }

    val matchingCategories = remember(uiState.categories, categoryQuery) {
        if (categoryQuery.isBlank()) uiState.categories
        else uiState.categories.filter { it.name.contains(categoryQuery.trim(), ignoreCase = true) }
    }

    val displayedProducts = remember(uiState.filteredProducts, matchingCategories, categoryQuery, uiState.selectedCategoryId) {
        if (categoryQuery.isBlank()) {
            uiState.filteredProducts
        } else {
            val matchingIds = matchingCategories.map { it.id }.toSet()
            if (matchingIds.isEmpty()) emptyList()
            else uiState.filteredProducts.filter { p ->
                val catOk = if (uiState.selectedCategoryId != null && uiState.selectedCategoryId in matchingIds) {
                    p.categoryId == uiState.selectedCategoryId
                } else {
                    p.categoryId in matchingIds
                }
                catOk
            }
        }
    }

    if (fullScreenCategoryId != null) {
        val catName = uiState.categories.firstOrNull { it.id == fullScreenCategoryId }?.name ?: "التصنيف"
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("pos_category_fullscreen_view")
        ) {
            Surface(color = MaterialTheme.colorScheme.primary) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = { fullScreenCategoryId = null },
                            modifier = Modifier.testTag("pos_category_back_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "العودة للسلة",
                                tint = Color.White
                            )
                        }
                        Column {
                            Text(
                                text = "أصناف تصنيف: $catName",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${uiState.filteredProductsTotalCount} صنف متاح",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                    TextButton(onClick = { fullScreenCategoryId = null }) {
                        Text("السلة (${uiState.cart.size})", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_fs_product_search_input")
                    )
                    FilledTonalIconButton(
                        onClick = { showScanner = true },
                        modifier = Modifier.size(52.dp).testTag("pos_fs_barcode_btn")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود")
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (displayedProducts.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Filled.ShoppingCart,
                            title = "لا توجد أدوات ضمن هذا التصنيف",
                            subtitle = "جرّب البحث بالاسم أو مسح الباركود أو اختر تصنيفاً آخر."
                        )
                    }
                } else {
                    items(displayedProducts, key = { it.id }) { prod ->
                        val outOfStock = prod.quantity <= 0.0
                        val inCartQty = cartQtyByProductId[prod.id] ?: 0.0
                        val isWholesale = uiState.salePriceMode == SalePriceMode.WHOLESALE
                        val price = if (isWholesale) prod.wholesalePrice else prod.retailPrice
                        val priceCurr = CurrencyCode.fromCode(if (isWholesale) prod.wholesaleCurrency else prod.retailCurrency)
                        val dispPrice = CurrencyConverter.convert(price, priceCurr, uiState.displayCurrency, uiState.currentExchangeRate)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (outOfStock) 0.45f else 1f)
                                .clickable(enabled = !outOfStock) { onAddProduct(prod) }
                                .testTag("pos_fs_product_${prod.id}"),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                if (inCartQty > 0.0) 2.dp else 1.dp,
                                if (inCartQty > 0.0) ext.profit else ext.cardBorder
                            ),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PosProductWhiteBgThumb(imageUri = prod.imageUri, name = prod.name, sizeDp = 56)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val barcodePart = prod.barcode?.takeIf { it.isNotBlank() }?.let { " • باركود: $it" }.orEmpty()
                                    Text(
                                        text = if (outOfStock) "نفد من المخزون" else "المتوفر: ${NumberFormatter.formatNumber(prod.quantity, 1, prefs.digitStyle)} ${prod.retailUnit}$barcodePart",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (outOfStock) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        NumberFormatter.formatCurrency(dispPrice, uiState.displayCurrency, prefs.digitStyle),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (inCartQty > 0.0) {
                                        Text(
                                            "في السلة: ${NumberFormatter.formatNumber(inCartQty, 1, prefs.digitStyle)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.profit,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (uiState.hasMorePosProducts) {
                        item(key = "pos_fs_load_more") {
                            OutlinedButton(
                                onClick = onLoadMoreProducts,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("عرض المزيد (${displayedProducts.size} من ${uiState.filteredProductsTotalCount})")
                            }
                        }
                    }
                }
            }

            Surface(tonalElevation = 6.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("السلة (${uiState.cart.size} أصناف)", fontWeight = FontWeight.Bold)
                        Text(
                            NumberFormatter.formatCurrency(uiState.totalInDisplayCurrency, uiState.displayCurrency, prefs.digitStyle),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = { fullScreenCategoryId = null },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pos_return_to_cart_btn")
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("العودة للسلة وإتمام الفاتورة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
    ) {
        // Dark Petrol-Teal Cart Header matching Screenshot #2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "سلة التسوق",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                if (uiState.cart.isNotEmpty()) {
                    Text(
                        text = "${uiState.cart.size} أصناف جاهزة للدفع",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9AAAD8)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.darkElevated,
                    border = BorderStroke(1.dp, ext.darkBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenCategories() }
                ) {
                    Text(
                        text = "الأقسام",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                if (uiState.parkedCarts.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = HeroOrangeCta.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, HeroOrangeCta.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showParkedCartsDialog = true }
                            .testTag("pos_parked_carts_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "الفواتير المعلّقة", tint = HeroOrangeCta, modifier = Modifier.size(16.dp))
                            Text("المعلّقة (${uiState.parkedCarts.size})", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (uiState.cart.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.darkElevated,
                        border = BorderStroke(1.dp, VibrantEmerald.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onParkCart() }
                            .testTag("pos_park_cart_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = "تعليق الفاتورة", tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                            Text("تعليق", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DeepEmeraldAction,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (uiState.cart.isNotEmpty()) {
                                    onClearCart()
                                    uiState.cart.forEach { onUpdateQty(it.productId, 0.0) }
                                }
                            }
                            .testTag("pos_clear_cart_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "تفريغ السلة", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("تفريغ", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Pinned White Pill Search + Barcode Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("بحث بالاسم أو الباركود...", color = Color(0xFF64748B), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث", tint = DeepEmeraldAction) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "مسح البحث", tint = Color(0xFF475569))
                        }
                    }
                },
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = VibrantEmerald,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color(0xFF12183A),
                    unfocusedTextColor = Color(0xFF12183A)
                ),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("pos_product_search_input")
            )
            Surface(
                shape = CircleShape,
                color = VibrantEmerald,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { showScanner = true }
                    .testTag("pos_barcode_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود", tint = Color(0xFF052014))
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Main Scrollable White Cart Sheet & POS Content over Dark Petrol Canvas
        val listState = rememberLazyListState()
        val shouldLoadMore by remember(displayedProducts.size, uiState.hasMorePosProducts) {
            derivedStateOf {
                if (!uiState.hasMorePosProducts) false
                else {
                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                    lastVisible >= (displayedProducts.size - 5).coerceAtLeast(0)
                }
            }
        }
        LaunchedEffect(listState, uiState.hasMorePosProducts, displayedProducts.size) {
            snapshotFlow { shouldLoadMore }
                .distinctUntilChanged()
                .filter { it }
                .collect { onLoadMoreProducts() }
        }

        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = ext.softSheetBg,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("pos_main_list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Cart Items White Container (matches Screenshot #2)
                if (uiState.cart.isNotEmpty()) {
                    item(key = "pos_cart_items_sheet") {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                uiState.cart.forEachIndexed { idx, item ->
                                    val lineTotal = item.unitPrice * item.quantity - item.discountAmount
                                    val itemThumb = productImageById[item.productId]

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        PosProductWhiteBgThumb(imageUri = itemThumb, name = item.productName, sizeDp = 58)

                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = item.productName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.unitName} • الإجمالي: ${NumberFormatter.formatCurrency(lineTotal, item.priceCurrency, prefs.digitStyle)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${NumberFormatter.formatCurrency(item.unitPrice, item.priceCurrency, prefs.digitStyle)} / ${item.unitName}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = DeepEmeraldAction
                                            )
                                        }

                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            // Signature green +/- pill stepper with 48dp accessible hit targets
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xFFF1F5F9),
                                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 2.dp)
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .clickable { onUpdateQty(item.productId, item.quantity + 1.0) }
                                                            .testTag("pos_cart_plus_${item.productId}")
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = DeepEmeraldAction,
                                                            modifier = Modifier.size(30.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Filled.Add, contentDescription = "زيادة", tint = Color.White, modifier = Modifier.size(16.dp))
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = NumberFormatter.formatNumber(item.quantity, 0, prefs.digitStyle),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF12183A),
                                                        modifier = Modifier.padding(horizontal = 2.dp)
                                                    )
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .clickable { onUpdateQty(item.productId, item.quantity - 1.0) }
                                                            .testTag("pos_cart_minus_${item.productId}")
                                                    ) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = DeepEmeraldAction,
                                                            modifier = Modifier.size(30.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Filled.Remove, contentDescription = "إنقاص", tint = Color.White, modifier = Modifier.size(16.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                                if (canEditPrice) {
                                                    IconButton(
                                                        onClick = { editingCartItem = item }
                                                    ) {
                                                        Icon(Icons.Filled.Edit, contentDescription = "تعديل السعر", tint = Color(0xFF475569), modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { onUpdateQty(item.productId, 0.0) }
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }

                                    if (idx < uiState.cart.lastIndex) {
                                        HorizontalDivider(color = Color(0xFFF1F5F9))
                                    }
                                }
                            }
                        }
                    }
                }

                // Filters & Quick Product Add Section
                item(key = "pos_filters_header") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedTextField(
                                value = categoryQuery,
                                onValueChange = { q ->
                                    categoryQuery = q
                                    if (q.isNotBlank()) {
                                        val firstMatch = uiState.categories.firstOrNull {
                                            it.name.contains(q.trim(), ignoreCase = true)
                                        }
                                        onSelectCategory(firstMatch?.id)
                                    } else {
                                        onSelectCategory(null)
                                    }
                                },
                                placeholder = { Text("اسم التصنيف (اختياري)...") },
                                leadingIcon = { Icon(Icons.Filled.Category, contentDescription = "التصنيف", tint = DeepEmeraldAction) },
                                trailingIcon = {
                                    if (categoryQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            categoryQuery = ""
                                            onSelectCategory(null)
                                        }) {
                                            Icon(Icons.Filled.Close, contentDescription = "مسح")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("pos_category_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = uiState.salePriceMode == SalePriceMode.RETAIL,
                                        onClick = { onSaleModeChange(SalePriceMode.RETAIL) },
                                        label = { Text("مفرق") },
                                        modifier = Modifier.testTag("pos_retail_chip")
                                    )
                                    FilterChip(
                                        selected = uiState.salePriceMode == SalePriceMode.WHOLESALE,
                                        onClick = { onSaleModeChange(SalePriceMode.WHOLESALE) },
                                        label = { Text("جملة") },
                                        modifier = Modifier.testTag("pos_wholesale_chip")
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = uiState.displayCurrency == CurrencyCode.USD,
                                        onClick = { onDisplayCurrencyChange(CurrencyCode.USD) },
                                        label = { Text("$") }
                                    )
                                    FilterChip(
                                        selected = uiState.displayCurrency == CurrencyCode.SYP,
                                        onClick = { onDisplayCurrencyChange(CurrencyCode.SYP) },
                                        label = { Text("ل.س") }
                                    )
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (categoryQuery.isBlank()) {
                                    item {
                                        FilterChip(
                                            selected = uiState.selectedCategoryId == null,
                                            onClick = { onSelectCategory(null) },
                                            label = { Text("كل التصنيفات") },
                                            modifier = Modifier.testTag("pos_category_all")
                                        )
                                    }
                                }
                                items(matchingCategories, key = { it.id }) { cat ->
                                    val count = uiState.categoryCounts[cat.id]
                                    FilterChip(
                                        selected = uiState.selectedCategoryId == cat.id,
                                        onClick = {
                                            onSelectCategory(cat.id)
                                            fullScreenCategoryId = cat.id
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text(if (count != null) "${cat.name} ($count)" else cat.name) },
                                        modifier = Modifier.testTag("pos_category_${cat.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                if (displayedProducts.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            EmptyStateView(
                                icon = Icons.Filled.ShoppingCart,
                                title = "لا توجد أدوات ضمن هذا التصنيف",
                                subtitle = "اكتب اسم تصنيف آخر أو اختر تصنيفاً من الأعلى لعرض أدواته."
                            )
                        }
                    }
                } else {
                    items(displayedProducts, key = { it.id }) { prod ->
                        val outOfStock = prod.quantity <= 0.0
                        val inCartQty = cartQtyByProductId[prod.id] ?: 0.0
                        val isWholesale = uiState.salePriceMode == SalePriceMode.WHOLESALE
                        val price = if (isWholesale) prod.wholesalePrice else prod.retailPrice
                        val priceCurr = CurrencyCode.fromCode(if (isWholesale) prod.wholesaleCurrency else prod.retailCurrency)
                        val dispPrice = CurrencyConverter.convert(price, priceCurr, uiState.displayCurrency, uiState.currentExchangeRate)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (outOfStock) 0.45f else 1f)
                                .clickable(enabled = !outOfStock) { onAddProduct(prod) }
                                .testTag("pos_product_${prod.id}"),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                if (inCartQty > 0.0) 2.dp else 1.dp,
                                if (inCartQty > 0.0) VibrantEmerald else Color(0xFFE2E8F0)
                            ),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PosProductWhiteBgThumb(imageUri = prod.imageUri, name = prod.name, sizeDp = 54)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF12183A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = if (outOfStock) "نفد من المخزون" else "المتوفر: ${NumberFormatter.formatNumber(prod.quantity, 1, prefs.digitStyle)} ${prod.retailUnit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (outOfStock) ext.loss else Color(0xFF64748B)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        NumberFormatter.formatCurrency(dispPrice, uiState.displayCurrency, prefs.digitStyle),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepEmeraldAction
                                    )
                                    if (inCartQty > 0.0) {
                                        Text(
                                            "في السلة: ${NumberFormatter.formatNumber(inCartQty, 1, prefs.digitStyle)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepEmeraldAction,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (uiState.hasMorePosProducts) {
                        item(key = "pos_load_more_footer") {
                            OutlinedButton(
                                onClick = onLoadMoreProducts,
                                modifier = Modifier.fillMaxWidth().testTag("pos_load_more_btn")
                            ) {
                                Text("عرض المزيد (${displayedProducts.size} من ${uiState.filteredProductsTotalCount})")
                            }
                        }
                    }
                }

                // Customer & Payment Section
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("الزبون وطريقة الدفع", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF12183A))

                            OutlinedTextField(
                                value = customCustomerName,
                                onValueChange = { typed ->
                                    customCustomerName = typed
                                    onSelectCustomer(null, typed.ifBlank { "زبون نقدي" })
                                },
                                label = { Text("اسم الزبون (اختياري)") },
                                placeholder = { Text("اتركه فارغاً لـ زبون نقدي") },
                                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("pos_customer_name_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { showCustomerPicker = true },
                                    modifier = Modifier.weight(1f).testTag("pos_customer_picker_btn")
                                ) {
                                    Text("اختيار من القائمة: ${uiState.selectedCustomerName}")
                                }
                                IconButton(
                                    onClick = { showQuickAddCustomer = true },
                                    modifier = Modifier.testTag("pos_quick_add_customer_btn")
                                ) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = "زبون جديد")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = uiState.paymentMethod == PaymentMethodType.CASH,
                                    onClick = { onPaymentMethodChange(PaymentMethodType.CASH) },
                                    label = { Text("نقد") },
                                    modifier = Modifier.testTag("pos_pay_cash")
                                )
                                FilterChip(
                                    selected = uiState.paymentMethod == PaymentMethodType.CREDIT,
                                    onClick = { onPaymentMethodChange(PaymentMethodType.CREDIT) },
                                    label = { Text("دين") },
                                    modifier = Modifier.testTag("pos_pay_credit")
                                )
                                FilterChip(
                                    selected = uiState.paymentMethod == PaymentMethodType.PARTIAL,
                                    onClick = { onPaymentMethodChange(PaymentMethodType.PARTIAL) },
                                    label = { Text("تقسيط / جزئية") },
                                    modifier = Modifier.testTag("pos_pay_partial")
                                )
                            }

                            if (uiState.paymentMethod != PaymentMethodType.CASH) {
                                DebtDueDateQuickRow(
                                    selectedDueDateAt = uiState.debtDueDateAt,
                                    onSelectDueDateAt = onDebtDueDateChange,
                                    testTagPrefix = "pos_debt_due"
                                )
                            }

                            if (uiState.paymentMethod == PaymentMethodType.PARTIAL) {
                                OutlinedTextField(
                                    value = uiState.paidAmountText,
                                    onValueChange = onPaidAmountChange,
                                    label = { Text("المبلغ المدفوع (${uiState.displayCurrency.symbolAr})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("pos_partial_paid_input")
                                )
                            }

                            if (canEditPrice) {
                                OutlinedTextField(
                                    value = uiState.invoiceDiscountText,
                                    onValueChange = onDiscountChange,
                                    label = { Text("خصم الفاتورة (${uiState.displayCurrency.symbolAr})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("pos_discount_input")
                                )
                            }

                            OutlinedTextField(
                                value = uiState.notes,
                                onValueChange = onNotesChange,
                                label = { Text("ملاحظات الفاتورة (اختياري)") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showNotesOcr = true },
                                        modifier = Modifier.testTag("pos_notes_ocr_btn")
                                    ) {
                                        Icon(Icons.Filled.DocumentScanner, contentDescription = "قراءة ملاحظة بالكاميرا (OCR محلي)")
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Below-cost alert with exact loss calculation
        val belowCostEval = remember(uiState.cart, uiState.currentExchangeRate) {
            evaluateBelowCostCartItems(uiState.cart, uiState.currentExchangeRate)
        }
        AnimatedVisibility(visible = belowCostEval.hasBelowCostItems || uiState.belowCostWarningItems.isNotEmpty()) {
            if (belowCostEval.hasBelowCostItems) {
                BelowCostWarningBanner(
                    evaluation = belowCostEval,
                    prefs = prefs,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    testTag = "pos_below_cost_warning_banner"
                )
            } else {
                Surface(
                    color = ext.lossContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_below_cost_warning_banner")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.loss, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "تنبيه: سعر البيع أقل من سعر الشراء لـ: ${uiState.belowCostWarningItems.joinToString("، ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.loss
                        )
                    }
                }
            }
        }

        val invoiceDiscValue = remember(uiState.invoiceDiscountText) {
            uiState.invoiceDiscountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        }
        val posMarginGuard = remember(uiState.cart, invoiceDiscValue, uiState.displayCurrency, uiState.currentExchangeRate) {
            evaluateInvoiceMarginGuard(
                cart = uiState.cart,
                invoiceDiscountInCurrency = invoiceDiscValue,
                displayCurrency = uiState.displayCurrency,
                exchangeRate = uiState.currentExchangeRate
            )
        }
        AnimatedVisibility(visible = posMarginGuard.shouldWarn) {
            InvoiceProfitGuardBanner(
                evaluation = posMarginGuard,
                prefs = prefs,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                testTag = "pos_profit_guard_banner"
            )
        }

        val posSelectedCustomer = remember(uiState.customers, uiState.selectedCustomerId) {
            uiState.customers.firstOrNull { it.id == uiState.selectedCustomerId }
        }
        if (posSelectedCustomer != null && uiState.paymentMethod != PaymentMethodType.CASH) {
            val totalUsd = CurrencyConverter.toUsd(uiState.totalInDisplayCurrency, uiState.displayCurrency, uiState.currentExchangeRate)
            val paidUsd = if (uiState.paymentMethod == PaymentMethodType.PARTIAL) {
                CurrencyConverter.toUsd(uiState.paidAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0, uiState.displayCurrency, uiState.currentExchangeRate)
            } else {
                0.0
            }
            val creditEval = evaluateCreditLimitStatus(posSelectedCustomer, (totalUsd - paidUsd).coerceAtLeast(0.0))
            if (creditEval.level == CreditLimitLevel.NEAR_LIMIT || creditEval.level == CreditLimitLevel.EXCEEDED) {
                CreditLimitWarningBanner(
                    customerName = posSelectedCustomer.name,
                    evaluation = creditEval,
                    prefs = prefs,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        // Sticky Dark Petrol Bottom Checkout Bar matching Screenshot #2
        Surface(
            color = ext.darkCanvasStart,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, ext.darkBorder)
        ) {
            if (uiState.cart.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showCartSheet = true }
                            .testTag("pos_cart_summary_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = DeepEmeraldAction,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.ShoppingBag, contentDescription = "السلة", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        Column {
                            Text(
                                text = "إجمالي المشتريات (0)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = NumberFormatter.formatCurrency(uiState.totalInDisplayCurrency, uiState.displayCurrency, prefs.digitStyle),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = VibrantEmerald
                            )
                        }
                    }
                    Button(
                        onClick = { onCompleteSale(PosCompletionAction.SAVE_ONLY, context) },
                        enabled = false,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroOrangeCta,
                            contentColor = Color.White,
                            disabledContainerColor = HeroOrangeCta.copy(alpha = 0.45f),
                            disabledContentColor = Color.White.copy(alpha = 0.85f)
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(48.dp).testTag("pos_complete_btn")
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("إتمام الشراء", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { showCartSheet = true }
                            .testTag("pos_cart_summary_bar"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DeepEmeraldAction,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.ShoppingBag, contentDescription = "السلة", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                            Text(
                                text = "إجمالي المشتريات (${uiState.cart.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = NumberFormatter.formatCurrency(uiState.totalInDisplayCurrency, uiState.displayCurrency, prefs.digitStyle),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = VibrantEmerald
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onCompleteSale(PosCompletionAction.SAVE_ONLY, context) },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeroOrangeCta,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1.4f).height(52.dp).testTag("pos_complete_btn")
                        ) {
                            Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إتمام الشراء", fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = { onCompleteSale(PosCompletionAction.SAVE_AND_PRINT, context) },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, ext.darkBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(52.dp).testTag("pos_complete_print_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("طباعة", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onCompleteSale(PosCompletionAction.SAVE_AND_PDF, context) },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, ext.darkBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VibrantEmerald),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.widthIn(min = 50.dp).height(52.dp).testTag("pos_save_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = {
                onBarcodeScanned(it)
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showParkedCartsDialog) {
        AlertDialog(
            onDismissRequest = { showParkedCartsDialog = false },
            title = { Text("الفواتير المعلّقة (${uiState.parkedCarts.size})", fontWeight = FontWeight.ExtraBold) },
            text = {
                if (uiState.parkedCarts.isEmpty()) {
                    Text("لا توجد فواتير معلّقة حالياً.")
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.parkedCarts.forEach { parked ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(parked.label, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${parked.items.size} بند • ${NumberFormatter.formatCurrency(parked.totalInDisplayCurrency, parked.displayCurrency, prefs.digitStyle)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            NumberFormatter.formatDateTime(parked.parkedAt, prefs.digitStyle),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onRemoveParkedCart(parked.id) },
                                            modifier = Modifier.size(48.dp).testTag("pos_remove_parked_${parked.id}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف الفاتورة المعلّقة", tint = MaterialTheme.colorScheme.error)
                                        }
                                        Button(
                                            onClick = {
                                                onResumeParkedCart(parked.id)
                                                showParkedCartsDialog = false
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("pos_resume_parked_${parked.id}")
                                        ) {
                                            Text("استعادة")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showParkedCartsDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("إغلاق") }
            }
        )
    }

    if (showNotesOcr) {
        OfflineOcrScannerDialog(
            target = OcrScanTarget.NOTES,
            onApplyResult = { parsed, _ ->
                val textToAdd = parsed.normalizedText.ifBlank { parsed.suggestedNotes }
                val updated = if (uiState.notes.isBlank()) textToAdd else "${uiState.notes} | $textToAdd"
                onNotesChange(updated)
                showNotesOcr = false
            },
            onDismiss = { showNotesOcr = false }
        )
    }

    if (showCartSheet) {
        ModalBottomSheet(onDismissRequest = { showCartSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("سلة المشتريات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (uiState.cart.isEmpty()) {
                    Text("السلة فارغة.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.cart, key = { it.productId }) { item ->
                            val lineTotal = item.unitPrice * item.quantity - item.discountAmount
                            val itemThumb = productImageById[item.productId]
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PosProductWhiteBgThumb(imageUri = itemThumb, name = item.productName, sizeDp = 48)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.productName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${NumberFormatter.formatCurrency(item.unitPrice, item.priceCurrency, prefs.digitStyle)} × ${NumberFormatter.formatNumber(item.quantity, 1, prefs.digitStyle)} = ${NumberFormatter.formatCurrency(lineTotal, item.priceCurrency, prefs.digitStyle)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        IconButton(onClick = { onUpdateQty(item.productId, item.quantity - 1.0) }) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Filled.Remove, contentDescription = "إنقاص", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            NumberFormatter.formatNumber(item.quantity, 1, prefs.digitStyle),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                        IconButton(onClick = { onUpdateQty(item.productId, item.quantity + 1.0) }) {
                                            Surface(
                                                shape = CircleShape,
                                                color = ext.profit,
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Filled.Add, contentDescription = "زيادة", tint = Color.White, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                        if (canEditPrice) {
                                            IconButton(onClick = { editingCartItem = item }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "تعديل السعر", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { onUpdateQty(item.productId, 0.0) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.loss, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المجموع الكلي", fontWeight = FontWeight.Bold)
                        Text(
                            NumberFormatter.formatCurrency(uiState.totalInDisplayCurrency, uiState.displayCurrency, prefs.digitStyle),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = {
                            showCartSheet = false
                            onCompleteSale(PosCompletionAction.SAVE_ONLY, context)
                        },
                        enabled = !isSubmitting && uiState.cart.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("إتمام الشراء الآن", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editingCartItem?.let { item ->
        var priceText by remember { mutableStateOf(item.unitPrice.toString()) }
        var discText by remember { mutableStateOf(item.discountAmount.toString()) }
        var qtyText by remember { mutableStateOf(item.quantity.toString()) }
        AlertDialog(
            onDismissRequest = { editingCartItem = null },
            title = { Text("تعديل البند: ${item.productName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("الكمية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("السعر (${item.priceCurrency.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = discText,
                        onValueChange = { discText = it },
                        label = { Text("خصم البند") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    qtyText.toDoubleOrNull()?.let { onUpdateQty(item.productId, it) }
                    onUpdatePriceAndDiscount(
                        item.productId,
                        priceText.toDoubleOrNull() ?: item.unitPrice,
                        discText.toDoubleOrNull() ?: 0.0
                    )
                    editingCartItem = null
                }) { Text("تطبيق") }
            },
            dismissButton = { TextButton(onClick = { editingCartItem = null }) { Text("إلغاء") } }
        )
    }

    if (showCustomerPicker) {
        var custQuery by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text("اختيار الزبون") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = custQuery,
                        onValueChange = { custQuery = it },
                        label = { Text("بحث عن زبون...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        item {
                            TextButton(
                                onClick = { onSelectCustomer(null, "زبون نقدي"); showCustomerPicker = false },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("زبون نقدي (افتراضي)") }
                            HorizontalDivider()
                        }
                        val filteredCusts = uiState.customers.filter {
                            custQuery.isBlank() || it.name.contains(custQuery, ignoreCase = true)
                        }
                        items(filteredCusts) { cust ->
                            TextButton(
                                onClick = { onSelectCustomer(cust.id, cust.name); showCustomerPicker = false },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${cust.name} (رصيد: ${NumberFormatter.formatCurrency(cust.currentBalanceUsd, CurrencyCode.USD, prefs.digitStyle)})")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomerPicker = false }) { Text("إغلاق") } }
        )
    }

    if (showQuickAddCustomer) {
        var cname by remember { mutableStateOf("") }
        var cphone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickAddCustomer = false },
            title = { Text("إضافة زبون سريع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cname, onValueChange = { cname = it }, label = { Text("اسم الزبون *") })
                    OutlinedTextField(value = cphone, onValueChange = { cphone = it }, label = { Text("رقم الهاتف") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (cname.isNotBlank()) {
                        onQuickAddCustomer(cname, cphone)
                        showQuickAddCustomer = false
                    }
                }) { Text("إضافة واختيار") }
            },
            dismissButton = { TextButton(onClick = { showQuickAddCustomer = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun PosProductWhiteBgThumb(
    imageUri: String?,
    name: String,
    sizeDp: Int = 54
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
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
                    modifier = Modifier.fillMaxSize().padding(4.dp)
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
