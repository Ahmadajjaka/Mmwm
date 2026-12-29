package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.WhatsAppShareHelper
import com.example.core.export.WhatsAppShareRequest
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.printing.QrCodeGenerator
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.CurrencyConverter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

private const val POS_PAGE_SIZE = 50
private const val QUICK_SALE_PAGE_SIZE = 40
private const val POS_CATEGORY_PAGE_SIZE = 60

data class PosUiState(
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val filteredProducts: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val salePriceMode: SalePriceMode = SalePriceMode.RETAIL,
    val displayCurrency: CurrencyCode = CurrencyCode.USD,
    val currentExchangeRate: Double = 13500.0,
    val cart: List<SaleCartItem> = emptyList(),
    val selectedCustomerId: String? = null,
    val selectedCustomerName: String = "زبون نقدي",
    val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
    val paidAmountText: String = "",
    val invoiceDiscountText: String = "",
    val notes: String = "",
    val subtotalInDisplayCurrency: Double = 0.0,
    val totalInDisplayCurrency: Double = 0.0,
    val belowCostWarningItems: List<String> = emptyList(),
    val filteredProductsTotalCount: Int = 0,
    val hasMorePosProducts: Boolean = false,
    val categoryCounts: Map<String, Int> = emptyMap(),
    val quickSaleTools: List<ProductEntity> = emptyList(),
    val quickSaleToolsTotalCount: Int = 0,
    val hasMoreQuickSaleTools: Boolean = false,
    val quickSaleCategoryId: String? = null,
    val quickSaleProductQuery: String = "",
    val inStockTotalCount: Int = 0,
    val inStockCategoryCounts: Map<String, Int> = emptyMap(),
    val debtDueDateAt: Long? = null,
    val categorySearchQuery: String = "",
    val totalCategoriesCount: Int = 0,
    val filteredCategoriesCount: Int = 0,
    val hasMoreCategories: Boolean = false,
    val parkedCarts: List<ParkedSaleCart> = emptyList()
)

data class ParkedSaleCart(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val items: List<SaleCartItem>,
    val saleMode: SalePriceMode,
    val displayCurrency: CurrencyCode,
    val customerId: String?,
    val customerName: String,
    val paymentMethod: PaymentMethodType,
    val paidAmountText: String,
    val discountText: String,
    val notes: String,
    val debtDueDateAt: Long?,
    val totalInDisplayCurrency: Double,
    val parkedAt: Long = System.currentTimeMillis()
)

enum class PosCompletionAction {
    SAVE_ONLY, SAVE_AND_PRINT, SAVE_AND_PDF
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class PosViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val printerManager: EscPosPrinterManager,
    private val pdfGenerator: PdfInvoiceGenerator
) : ViewModel() {

    private val _selectedCat = MutableStateFlow<String?>(null)
    private val _search = MutableStateFlow("")
    private val _posLimit = MutableStateFlow(POS_PAGE_SIZE)
    private val _categorySearchQuery = MutableStateFlow("")
    private val _categoryLimit = MutableStateFlow(POS_CATEGORY_PAGE_SIZE)

    private val _quickSaleCatId = MutableStateFlow<String?>(null)
    private val _quickSaleProductQuery = MutableStateFlow("")
    private val _quickSaleLimit = MutableStateFlow(QUICK_SALE_PAGE_SIZE)

    private val _saleMode = MutableStateFlow(SalePriceMode.RETAIL)
    private val _displayCurrency = MutableStateFlow(CurrencyCode.USD)
    private val _cart = MutableStateFlow<List<SaleCartItem>>(emptyList())
    private val _customer = MutableStateFlow<Pair<String?, String>>(null to "زبون نقدي")
    private val _paymentMethod = MutableStateFlow(PaymentMethodType.CASH)
    private val _paidAmount = MutableStateFlow("")
    private val _discount = MutableStateFlow("")
    private val _notes = MutableStateFlow("")
    private val _debtDueDateAt = MutableStateFlow<Long?>(null)
    private val _parkedCarts = MutableStateFlow<List<ParkedSaleCart>>(emptyList())
    private var currentTxUuid: String = UUID.randomUUID().toString()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _generatedPdfFile = MutableStateFlow<File?>(null)

    fun requiresBluetoothPrintPermission(prefs: AppPreferences): Boolean =
        prefs.printerType == PrinterConnectionType.BLUETOOTH && !printerManager.hasBluetoothConnectPermission()

    fun requiredBluetoothPermissions(): Array<String> =
        printerManager.requiredBluetoothPermissions()
    val generatedPdfFile: StateFlow<File?> = _generatedPdfFile.asStateFlow()

    private val _whatsAppShareRequest = MutableStateFlow<WhatsAppShareRequest?>(null)
    val whatsAppShareRequest: StateFlow<WhatsAppShareRequest?> = _whatsAppShareRequest.asStateFlow()

    private val _lastCompletedInvoice = MutableStateFlow<Pair<SalesInvoiceEntity, List<SalesInvoiceItemEntity>>?>(null)
    val lastCompletedInvoice: StateFlow<Pair<SalesInvoiceEntity, List<SalesInvoiceItemEntity>>?> = _lastCompletedInvoice.asStateFlow()

    private val _lastCompletedCustomerInfo = MutableStateFlow<Pair<String?, String?>>(null to null)
    val lastCompletedCustomerInfo: StateFlow<Pair<String?, String?>> = _lastCompletedCustomerInfo.asStateFlow()

    private data class PosMeta(
        val selectedCat: String?,
        val search: String,
        val saleMode: SalePriceMode,
        val displayCurrency: CurrencyCode,
        val customer: Pair<String?, String>,
        val quickCatId: String?,
        val quickQuery: String
    )

    private data class PosPaymentMeta(
        val method: PaymentMethodType,
        val paid: String,
        val discount: String,
        val notes: String,
        val debtDueDateAt: Long?
    )

    private data class PagedProductBundle(
        val posPage: List<ProductEntity>,
        val posFilteredTotal: Int,
        val quickPage: List<ProductEntity>,
        val quickFilteredTotal: Int
    )

    private val debouncedPosSearch = _search.debounce { if (it.isBlank()) 0L else 180L }
    private val debouncedQuickSearch = _quickSaleProductQuery.debounce { if (it.isBlank()) 0L else 180L }
    private val debouncedCategorySearch = _categorySearchQuery.debounce { if (it.isBlank()) 0L else 150L }

    private val pagedCategoriesFlow = combine(
        debouncedCategorySearch,
        _categoryLimit
    ) { q, lim -> q to lim }.flatMapLatest { (q, lim) ->
        combine(
            inventoryRepository.observeCategoriesPaged(q, lim),
            inventoryRepository.observeFilteredCategoriesCount(q),
            inventoryRepository.activeCategoryCount
        ) { cats, filteredCount, totalCount ->
            Triple(cats, filteredCount, totalCount)
        }
    }

    private val posPagedFlow = combine(
        debouncedPosSearch,
        _selectedCat,
        _posLimit
    ) { q, catId, lim -> Triple(q, catId, lim) }
        .flatMapLatest { (q, catId, lim) ->
            combine(
                inventoryRepository.observeProductsPaged(
                    query = q,
                    categoryId = catId,
                    onlyInStock = false,
                    limit = lim
                ),
                inventoryRepository.observeFilteredProductsCount(
                    query = q,
                    categoryId = catId,
                    onlyInStock = false
                )
            ) { page, total -> page to total }
        }

    private val quickSalePagedFlow = combine(
        debouncedQuickSearch,
        _quickSaleCatId,
        _quickSaleLimit
    ) { q, catId, lim -> Triple(q, catId, lim) }
        .flatMapLatest { (q, catId, lim) ->
            combine(
                inventoryRepository.observeProductsPaged(
                    query = q,
                    categoryId = catId,
                    onlyInStock = true,
                    limit = lim
                ),
                inventoryRepository.observeFilteredProductsCount(
                    query = q,
                    categoryId = catId,
                    onlyInStock = true
                )
            ) { page, total -> page to total }
        }

    private val pagedBundleFlow = combine(posPagedFlow, quickSalePagedFlow) { posPair, quickPair ->
        PagedProductBundle(
            posPage = posPair.first,
            posFilteredTotal = posPair.second,
            quickPage = quickPair.first,
            quickFilteredTotal = quickPair.second
        )
    }

    private val countsFlow = combine(
        inventoryRepository.categoryProductCounts.map { rows -> rows.associate { it.categoryId to it.itemCount } },
        inventoryRepository.inStockProductCount,
        inventoryRepository.inStockCategoryProductCounts.map { rows -> rows.associate { it.categoryId to it.itemCount } }
    ) { allCatCounts, inStockTotal, inStockCatCounts ->
        Triple(allCatCounts, inStockTotal, inStockCatCounts)
    }

    private val metaFlow = combine(
        _selectedCat,
        _search,
        _saleMode,
        _displayCurrency,
        _customer,
        _quickSaleCatId,
        _quickSaleProductQuery
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        PosMeta(
            selectedCat = args[0] as String?,
            search = args[1] as String,
            saleMode = args[2] as SalePriceMode,
            displayCurrency = args[3] as CurrencyCode,
            customer = args[4] as Pair<String?, String>,
            quickCatId = args[5] as String?,
            quickQuery = args[6] as String
        )
    }

    private val paymentMetaFlow = combine(_paymentMethod, _paidAmount, _discount, _notes, _debtDueDateAt) { a, b, c, d, due ->
        PosPaymentMeta(a, b, c, d, due)
    }

    private val cartAndParkedFlow = combine(_cart, _parkedCarts) { c, p -> c to p }

    val uiState: StateFlow<PosUiState> = combine(
        combine(
            pagedCategoriesFlow,
            transactionRepository.customers,
            inventoryRepository.latestRate,
            countsFlow,
            _categorySearchQuery
        ) { catTriple, custs, rate, counts, catQuery ->
            arrayOf<Any?>(catTriple, custs, rate?.usdToSypRate ?: 13500.0, counts, catQuery)
        },
        pagedBundleFlow,
        metaFlow,
        paymentMetaFlow,
        cartAndParkedFlow
    ) { dbBundle, paged, meta, pay, cartPair ->
        val cart = cartPair.first
        val parkedCarts = cartPair.second
        @Suppress("UNCHECKED_CAST")
        val catTriple = dbBundle[0] as Triple<List<CategoryEntity>, Int, Int>
        val cats = catTriple.first
        val filteredCatCount = catTriple.second
        val totalCatCount = catTriple.third
        @Suppress("UNCHECKED_CAST")
        val custs = dbBundle[1] as List<CustomerEntity>
        val rate = dbBundle[2] as Double
        @Suppress("UNCHECKED_CAST")
        val counts = dbBundle[3] as Triple<Map<String, Int>, Int, Map<String, Int>>
        val catQuery = dbBundle[4] as String

        val subtotalDisp = cart.sumOf { item ->
            val lineOriginal = item.unitPrice * item.quantity - item.discountAmount
            CurrencyConverter.convert(lineOriginal, item.priceCurrency, meta.displayCurrency, rate)
        }
        val discVal = pay.discount.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val totalDisp = (subtotalDisp - discVal).coerceAtLeast(0.0)

        val belowCost = cart.filter { item ->
            val unitSellUsd = CurrencyConverter.toUsd(item.unitPrice, item.priceCurrency, rate)
            val lineNetUnitUsd = unitSellUsd - CurrencyConverter.toUsd(
                item.discountAmount / item.quantity.coerceAtLeast(1.0),
                item.priceCurrency,
                rate
            )
            lineNetUnitUsd + 0.0001 < item.costPriceInUsd
        }.map { it.productName }

        PosUiState(
            categories = cats,
            products = emptyList(),
            filteredProducts = paged.posPage,
            customers = custs,
            selectedCategoryId = meta.selectedCat,
            searchQuery = meta.search,
            salePriceMode = meta.saleMode,
            displayCurrency = meta.displayCurrency,
            currentExchangeRate = rate,
            cart = cart,
            selectedCustomerId = meta.customer.first,
            selectedCustomerName = meta.customer.second,
            paymentMethod = pay.method,
            paidAmountText = pay.paid,
            invoiceDiscountText = pay.discount,
            notes = pay.notes,
            subtotalInDisplayCurrency = subtotalDisp,
            totalInDisplayCurrency = totalDisp,
            belowCostWarningItems = belowCost,
            filteredProductsTotalCount = paged.posFilteredTotal,
            hasMorePosProducts = paged.posPage.size < paged.posFilteredTotal,
            categoryCounts = counts.first,
            quickSaleTools = paged.quickPage,
            quickSaleToolsTotalCount = paged.quickFilteredTotal,
            hasMoreQuickSaleTools = paged.quickPage.size < paged.quickFilteredTotal,
            quickSaleCategoryId = meta.quickCatId,
            quickSaleProductQuery = meta.quickQuery,
            inStockTotalCount = counts.second,
            inStockCategoryCounts = counts.third,
            debtDueDateAt = pay.debtDueDateAt,
            categorySearchQuery = catQuery,
            totalCategoriesCount = totalCatCount,
            filteredCategoriesCount = filteredCatCount,
            hasMoreCategories = cats.size < filteredCatCount,
            parkedCarts = parkedCarts
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PosUiState())

    fun clearMessage() { _statusMessage.value = null }
    fun clearGeneratedPdf() { _generatedPdfFile.value = null }
    fun clearWhatsAppShare() { _whatsAppShareRequest.value = null }
    fun clearLastInvoice() {
        _lastCompletedInvoice.value = null
        _lastCompletedCustomerInfo.value = null to null
    }
    fun selectCategory(id: String?) {
        _posLimit.value = POS_PAGE_SIZE
        _selectedCat.value = id
    }
    fun setSearchQuery(q: String) {
        _posLimit.value = POS_PAGE_SIZE
        _search.value = q
    }
    fun loadMorePosProducts() {
        val current = uiState.value
        if (current.hasMorePosProducts || _posLimit.value <= current.filteredProducts.size) {
            _posLimit.update { it + POS_PAGE_SIZE }
        }
    }
    fun setCategorySearchQuery(q: String) {
        _categoryLimit.value = POS_CATEGORY_PAGE_SIZE
        _categorySearchQuery.value = q
    }
    fun loadMoreCategories() {
        val current = uiState.value
        if (current.hasMoreCategories || _categoryLimit.value <= current.categories.size) {
            _categoryLimit.update { it + POS_CATEGORY_PAGE_SIZE }
        }
    }
    fun setQuickSaleCategory(id: String?) {
        _quickSaleLimit.value = QUICK_SALE_PAGE_SIZE
        _quickSaleCatId.value = id
    }
    fun setQuickSaleProductQuery(q: String) {
        _quickSaleLimit.value = QUICK_SALE_PAGE_SIZE
        _quickSaleProductQuery.value = q
    }
    fun loadMoreQuickSaleTools() {
        val current = uiState.value
        if (current.hasMoreQuickSaleTools || _quickSaleLimit.value <= current.quickSaleTools.size) {
            _quickSaleLimit.update { it + QUICK_SALE_PAGE_SIZE }
        }
    }
    fun setDisplayCurrency(c: CurrencyCode) { _displayCurrency.value = c }
    fun selectCustomer(id: String?, name: String) { _customer.value = id to name }
    fun setPaymentMethod(method: PaymentMethodType) { _paymentMethod.value = method }
    fun setPaidAmountText(v: String) { _paidAmount.value = v }
    fun setDiscountText(v: String) { _discount.value = v }
    fun setNotes(v: String) { _notes.value = v }
    fun setDebtDueDateAt(millis: Long?) { _debtDueDateAt.value = millis }

    fun setSalePriceMode(mode: SalePriceMode) {
        _saleMode.value = mode
        val currentCart = _cart.value
        if (currentCart.isEmpty()) return
        val rate = uiState.value.currentExchangeRate
        viewModelScope.launch {
            val prods = inventoryRepository.getProductsByIds(currentCart.map { it.productId })
                .associateBy { it.id }
            _cart.update { items ->
                items.map { item ->
                    val p = prods[item.productId] ?: return@map item
                    val isWholesale = mode == SalePriceMode.WHOLESALE
                    val newPrice = if (isWholesale) p.wholesalePrice else p.retailPrice
                    val newCurr = CurrencyCode.fromCode(if (isWholesale) p.wholesaleCurrency else p.retailCurrency)
                    val costUsd = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                    item.copy(
                        unitPrice = newPrice,
                        priceCurrency = newCurr,
                        unitName = if (isWholesale) p.wholesaleUnit else p.retailUnit,
                        costPriceInUsd = costUsd,
                        isWholesale = isWholesale
                    )
                }
            }
        }
    }

    fun repriceQuickCartItems(
        cartItems: List<SaleCartItem>,
        newMode: SalePriceMode,
        targetCurrency: CurrencyCode,
        onRepriced: (List<SaleCartItem>) -> Unit
    ) {
        if (cartItems.isEmpty()) return
        val rate = uiState.value.currentExchangeRate
        viewModelScope.launch {
            val prods = inventoryRepository.getProductsByIds(cartItems.map { it.productId })
                .associateBy { it.id }
            val updated = cartItems.map { item ->
                val p = prods[item.productId] ?: return@map item
                val isWholesale = newMode == SalePriceMode.WHOLESALE
                val raw = if (isWholesale) p.wholesalePrice else p.retailPrice
                val srcCurr = CurrencyCode.fromCode(if (isWholesale) p.wholesaleCurrency else p.retailCurrency)
                val convertedPrice = CurrencyConverter.convert(raw, srcCurr, targetCurrency, rate)
                item.copy(
                    unitPrice = convertedPrice,
                    priceCurrency = targetCurrency,
                    unitName = if (isWholesale) p.wholesaleUnit else p.retailUnit,
                    isWholesale = isWholesale
                )
            }
            onRepriced(updated)
        }
    }

    fun addProductToCart(product: ProductEntity) {
        if (product.quantity <= 0.0) {
            _statusMessage.value = "الصنف ${product.name} غير متوفر حالياً (نفد من المخزون)"
            return
        }
        val rate = uiState.value.currentExchangeRate
        val isWholesale = _saleMode.value == SalePriceMode.WHOLESALE
        val existing = _cart.value.firstOrNull { it.productId == product.id }
        if (existing != null) {
            if (existing.quantity + 1.0 > product.quantity) {
                _statusMessage.value = "لا يمكن تجاوز الكمية المتاحة (${product.quantity})"
                return
            }
            _cart.value = _cart.value.map {
                if (it.productId == product.id) it.copy(quantity = it.quantity + 1.0) else it
            }
        } else {
            val price = if (isWholesale) product.wholesalePrice else product.retailPrice
            val curr = CurrencyCode.fromCode(if (isWholesale) product.wholesaleCurrency else product.retailCurrency)
            val costUsd = CurrencyConverter.toUsd(
                product.purchasePrice,
                CurrencyCode.fromCode(product.purchaseCurrency),
                rate
            )
            _cart.value = _cart.value + SaleCartItem(
                productId = product.id,
                productName = product.name,
                sku = product.sku,
                unitName = if (isWholesale) product.wholesaleUnit else product.retailUnit,
                quantity = 1.0,
                availableQuantity = product.quantity,
                unitPrice = price,
                priceCurrency = curr,
                costPriceInUsd = costUsd,
                costPriceOriginal = product.purchasePrice,
                costCurrency = CurrencyCode.fromCode(product.purchaseCurrency),
                isWholesale = isWholesale
            )
        }
    }

    fun addProductToCart(product: ProductEntity, qtyCount: Int) {
        val count = qtyCount.coerceAtLeast(1)
        repeat(count) {
            addProductToCart(product)
        }
    }

    fun addByBarcode(barcode: String) {
        val clean = QrCodeGenerator.extractLookupCode(barcode)
        if (clean.isBlank()) return
        viewModelScope.launch {
            val match = inventoryRepository.getProductByBarcodeOrSku(clean)
            if (match != null) {
                addProductToCart(match)
            } else {
                _statusMessage.value = "لم يتم العثور على صنف بالكود أو الباركود: $clean"
            }
        }
    }

    fun lookupProductByBarcodeForQuickSale(
        barcode: String,
        onFound: (ProductEntity) -> Unit,
        onNotFound: (String) -> Unit = {}
    ) {
        val clean = QrCodeGenerator.extractLookupCode(barcode)
        if (clean.isBlank()) return
        viewModelScope.launch {
            val match = inventoryRepository.getProductByBarcodeOrSku(clean)
            if (match != null) {
                onFound(match)
            } else {
                _statusMessage.value = "لم يتم العثور على صنف بالكود أو الباركود: $clean"
                onNotFound(clean)
            }
        }
    }

    fun updateItemQuantity(productId: String, newQty: Double) {
        if (!newQty.isFinite()) return
        if (newQty <= 0.0) {
            _cart.value = _cart.value.filterNot { it.productId == productId }
            return
        }
        _cart.value = _cart.value.map { item ->
            if (item.productId == productId) {
                val clamped = newQty.coerceAtMost(item.availableQuantity)
                if (newQty > item.availableQuantity) {
                    _statusMessage.value = "الحد الأقصى المتوفر هو ${item.availableQuantity}"
                }
                item.copy(quantity = clamped)
            } else item
        }
    }

    fun updateItemPriceAndDiscount(productId: String, newPrice: Double, newDiscount: Double) {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canEditPrices)) {
            _statusMessage.value = "تعديل الأسعار أو الخصم محصور بالمدير أو المخوّلين فقط"
            return
        }
        if (!newPrice.isFinite() || newPrice < 0.0 || !newDiscount.isFinite() || newDiscount < 0.0) {
            _statusMessage.value = "قيمة السعر أو الخصم غير صالحة"
            return
        }
        _cart.value = _cart.value.map { item ->
            if (item.productId == productId) {
                item.copy(unitPrice = newPrice, discountAmount = newDiscount)
            } else item
        }
    }

    fun clearCart() {
        _cart.value = emptyList()
        _paidAmount.value = ""
        _discount.value = ""
        _notes.value = ""
        _paymentMethod.value = PaymentMethodType.CASH
        _customer.value = null to "زبون نقدي"
        _debtDueDateAt.value = null
        currentTxUuid = UUID.randomUUID().toString()
    }

    fun parkCurrentCart() {
        val currentCart = _cart.value
        if (currentCart.isEmpty()) {
            _statusMessage.value = "السلة فارغة — لا يوجد ما يتم تعليقه"
            return
        }
        val state = uiState.value
        val customerLabel = state.selectedCustomerName.ifBlank { "زبون نقدي" }
        val parked = ParkedSaleCart(
            label = customerLabel,
            items = currentCart,
            saleMode = _saleMode.value,
            displayCurrency = _displayCurrency.value,
            customerId = _customer.value.first,
            customerName = customerLabel,
            paymentMethod = _paymentMethod.value,
            paidAmountText = _paidAmount.value,
            discountText = _discount.value,
            notes = _notes.value,
            debtDueDateAt = _debtDueDateAt.value,
            totalInDisplayCurrency = state.totalInDisplayCurrency
        )
        _parkedCarts.update { listOf(parked) + it }
        clearCart()
        _statusMessage.value = "تم تعليق فاتورة «$customerLabel» (${parked.items.size} بند) ✓"
    }

    fun resumeParkedCart(parkedId: String) {
        val target = _parkedCarts.value.firstOrNull { it.id == parkedId } ?: return
        val currentCart = _cart.value
        val remaining = _parkedCarts.value.filterNot { it.id == parkedId }
        val updatedParked = if (currentCart.isNotEmpty()) {
            val st = uiState.value
            val swapBack = ParkedSaleCart(
                label = st.selectedCustomerName.ifBlank { "زبون نقدي" },
                items = currentCart,
                saleMode = _saleMode.value,
                displayCurrency = _displayCurrency.value,
                customerId = _customer.value.first,
                customerName = st.selectedCustomerName.ifBlank { "زبون نقدي" },
                paymentMethod = _paymentMethod.value,
                paidAmountText = _paidAmount.value,
                discountText = _discount.value,
                notes = _notes.value,
                debtDueDateAt = _debtDueDateAt.value,
                totalInDisplayCurrency = st.totalInDisplayCurrency
            )
            listOf(swapBack) + remaining
        } else {
            remaining
        }
        _parkedCarts.value = updatedParked
        _cart.value = target.items
        _saleMode.value = target.saleMode
        _displayCurrency.value = target.displayCurrency
        _customer.value = target.customerId to target.customerName
        _paymentMethod.value = target.paymentMethod
        _paidAmount.value = target.paidAmountText
        _discount.value = target.discountText
        _notes.value = target.notes
        _debtDueDateAt.value = target.debtDueDateAt
        currentTxUuid = UUID.randomUUID().toString()
        _statusMessage.value = "تمت استعادة فاتورة «${target.label}» ✓"
    }

    fun removeParkedCart(parkedId: String) {
        _parkedCarts.update { list -> list.filterNot { it.id == parkedId } }
    }

    fun loadInvoiceForRepeat(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        onLoaded: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val rate = uiState.value.currentExchangeRate
            val isWholesale = invoice.saleType.equals("WHOLESALE", ignoreCase = true)
            val prodMap = if (items.isNotEmpty()) {
                inventoryRepository.getProductsByIds(items.map { it.productId }).associateBy { it.id }
            } else emptyMap()

            val loadedCart = mutableListOf<SaleCartItem>()
            var skippedCount = 0
            items.forEach { line ->
                val prod = prodMap[line.productId]
                if (prod == null || prod.quantity <= 0.0) {
                    skippedCount++
                    return@forEach
                }
                val qty = line.quantity.coerceAtLeast(1.0).coerceAtMost(prod.quantity)
                val lineCurrency = CurrencyCode.fromCode(line.priceCurrency)
                val costUsd = CurrencyConverter.toUsd(
                    prod.purchasePrice,
                    CurrencyCode.fromCode(prod.purchaseCurrency),
                    rate
                )
                loadedCart += SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = line.unitName.ifBlank { if (isWholesale) prod.wholesaleUnit else prod.retailUnit },
                    quantity = qty,
                    availableQuantity = prod.quantity,
                    unitPrice = line.unitPriceOriginal,
                    priceCurrency = lineCurrency,
                    discountAmount = CurrencyConverter.convert(
                        line.discountUsd,
                        CurrencyCode.USD,
                        lineCurrency,
                        rate
                    ),
                    costPriceInUsd = costUsd,
                    costPriceOriginal = prod.purchasePrice,
                    costCurrency = CurrencyCode.fromCode(prod.purchaseCurrency),
                    isWholesale = isWholesale
                )
            }

            _saleMode.value = if (isWholesale) SalePriceMode.WHOLESALE else SalePriceMode.RETAIL
            _displayCurrency.value = CurrencyCode.fromCode(invoice.displayCurrency)
            _paymentMethod.value = runCatching { PaymentMethodType.valueOf(invoice.paymentMethod) }
                .getOrDefault(PaymentMethodType.CASH)
            _customer.value = invoice.customerId to invoice.customerName.ifBlank { "زبون نقدي" }
            _notes.value = invoice.notes.orEmpty()
            _discount.value = if (invoice.discountUsd > 0.005) {
                val discDisp = CurrencyConverter.convert(
                    invoice.discountUsd,
                    CurrencyCode.USD,
                    _displayCurrency.value,
                    rate
                )
                if (discDisp == discDisp.toLong().toDouble()) discDisp.toLong().toString()
                else String.format(java.util.Locale.US, "%.2f", discDisp)
            } else ""
            _paidAmount.value = ""
            _debtDueDateAt.value = null
            _cart.value = loadedCart
            currentTxUuid = UUID.randomUUID().toString()

            _statusMessage.value = when {
                loadedCart.isEmpty() && items.isNotEmpty() ->
                    "تعذر تكرار الفاتورة #${invoice.invoiceNumber}: جميع أصنافها غير متوفرة حالياً في المخزون"
                skippedCount > 0 ->
                    "تم نسخ الفاتورة #${invoice.invoiceNumber} (${loadedCart.size} صنف • تم تخطي $skippedCount صنف غير متوفر)"
                else ->
                    "تم تحميل الفاتورة #${invoice.invoiceNumber} للتعديل أو التكرار"
            }
            onLoaded()
        }
    }

    fun quickAddCustomer(name: String, phone: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.saveCustomer(name, phone, null, null, user.id)
                .onSuccess { cust ->
                    _customer.value = cust.id to cust.name
                    _statusMessage.value = "تم إضافة واختيار الزبون: ${cust.name}"
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun printThermalInvoice(invoice: SalesInvoiceEntity, items: List<SalesInvoiceItemEntity>) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalInvoice(invoice, items, prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة الفاتورة #${invoice.invoiceNumber} ✓" }
                .onFailure { _statusMessage.value = "تعذر الطباعة الحرارية: ${it.localizedMessage}" }
        }
    }

    fun printA4Invoice(
        context: Context,
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val cust = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            printerManager.printA4ViaAndroidPrintService(
                activityContext = context,
                invoice = invoice,
                items = items,
                prefs = prefs,
                customerPhone = customerPhone ?: cust?.phone,
                customerAddress = customerAddress ?: cust?.address
            )
        }
    }

    fun shareInvoicePdf(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val cust = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            _generatedPdfFile.value = pdfGenerator.generateSalesInvoicePdf(
                invoice = invoice,
                items = items,
                prefs = prefs,
                customerPhone = customerPhone ?: cust?.phone,
                customerAddress = customerAddress ?: cust?.address
            )
        }
    }

    fun shareInvoiceToWhatsApp(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val cust = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            val resolvedPhone = customerPhone ?: cust?.phone
            val resolvedAddress = customerAddress ?: cust?.address
            val pdfFile = pdfGenerator.generateSalesInvoicePdf(
                invoice = invoice,
                items = items,
                prefs = prefs,
                customerPhone = resolvedPhone,
                customerAddress = resolvedAddress
            )
            val text = WhatsAppShareHelper.buildSalesInvoiceWhatsAppText(invoice, items, prefs)
            _whatsAppShareRequest.value = WhatsAppShareRequest(
                pdfFile = pdfFile,
                messageText = text,
                phoneNumber = resolvedPhone,
                chooserTitle = "إرسال الفاتورة #${invoice.invoiceNumber} عبر واتساب"
            )
        }
    }

    fun completeSale(action: PosCompletionAction, contextForPrint: Context? = null) {
        val state = uiState.value
        val session = authRepository.activeSession.value ?: return
        if (state.cart.isEmpty()) {
            _statusMessage.value = "السلة فارغة، اختر أصنافاً أولاً"
            return
        }
        val perms = session.permissions
        if (!perms.canCreateSale) {
            _statusMessage.value = "لا تملك صلاحية إنشاء فواتير بيع"
            return
        }

        val paidVal = state.paidAmountText.toDoubleOrNull() ?: 0.0
        val discVal = state.invoiceDiscountText.toDoubleOrNull() ?: 0.0
        if (!paidVal.isFinite() || paidVal < 0.0 || !discVal.isFinite() || discVal < 0.0) {
            _statusMessage.value = "قيم الدفع أو الخصم المدخلة غير صالحة"
            return
        }

        viewModelScope.launch {
            _isSubmitting.value = true
            val cust = state.selectedCustomerId?.let { transactionRepository.getCustomerById(it) }

            transactionRepository.completeSale(
                cartItems = state.cart,
                customerId = state.selectedCustomerId,
                customerName = state.selectedCustomerName.ifBlank { "زبون نقدي" },
                salePriceMode = state.salePriceMode,
                displayCurrency = state.displayCurrency,
                paymentMethod = state.paymentMethod,
                paidAmountInDisplayCurrency = paidVal,
                invoiceDiscountInDisplayCurrency = discVal,
                notes = state.notes,
                userId = session.user.id,
                userName = session.user.name,
                idempotencyUuid = currentTxUuid,
                debtDueDateAt = state.debtDueDateAt
            ).onSuccess { (invoice, items) ->
                _lastCompletedCustomerInfo.value = cust?.phone to cust?.address
                _lastCompletedInvoice.value = invoice to items
                val prefs: AppPreferences = preferencesRepository.preferences.first()
                when (action) {
                    PosCompletionAction.SAVE_ONLY -> {
                        _statusMessage.value = "تم إتمام فاتورة المبيع #${invoice.invoiceNumber} بنجاح ✓"
                    }
                    PosCompletionAction.SAVE_AND_PRINT -> {
                        printerManager.printThermalInvoice(invoice, items, prefs)
                            .onSuccess {
                                _statusMessage.value = "تم حفظ وطباعة الفاتورة #${invoice.invoiceNumber} ✓"
                            }
                            .onFailure {
                                if (contextForPrint != null) {
                                    printerManager.printA4ViaAndroidPrintService(
                                        contextForPrint, invoice, items, prefs, cust?.phone, cust?.address
                                    )
                                }
                                _statusMessage.value = "تم حفظ الفاتورة #${invoice.invoiceNumber} (تعذر الاتصال بالطابعة الحرارية: ${it.localizedMessage})"
                            }
                    }
                    PosCompletionAction.SAVE_AND_PDF -> {
                        val file = pdfGenerator.generateSalesInvoicePdf(invoice, items, prefs, cust?.phone, cust?.address)
                        _generatedPdfFile.value = file
                        _statusMessage.value = "تم حفظ الفاتورة #${invoice.invoiceNumber} وتوليد ملف PDF ✓"
                    }
                }
                clearCart()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "تعذر إتمام الفاتورة"
            }
            _isSubmitting.value = false
        }
    }

    fun submitQuickCartSale(
        cartItems: List<SaleCartItem>,
        saleMode: SalePriceMode,
        currency: CurrencyCode,
        customerId: String?,
        customerName: String,
        customerPhone: String? = null,
        customerAddress: String? = null,
        paymentMethod: PaymentMethodType,
        paidAmountInCurrency: Double,
        discountInCurrency: Double,
        notes: String,
        action: PosCompletionAction = PosCompletionAction.SAVE_ONLY,
        contextForPrint: Context? = null,
        debtDueDateAt: Long? = null,
        onCompleted: () -> Unit = {}
    ) {
        val session = authRepository.activeSession.value ?: return
        if (!session.permissions.canCreateSale) {
            _statusMessage.value = "لا تملك صلاحية إنشاء فواتير بيع"
            return
        }
        if (cartItems.isEmpty()) {
            _statusMessage.value = "أدرج أداة واحدة على الأقل في الفاتورة"
            return
        }

        val resolvedName = customerName.trim().ifBlank { "زبون نقدي" }
        viewModelScope.launch {
            _isSubmitting.value = true
            val cust = customerId?.let { transactionRepository.getCustomerById(it) }
            val resolvedPhone = customerPhone?.trim()?.takeIf { it.isNotBlank() } ?: cust?.phone
            val resolvedAddress = customerAddress?.trim()?.takeIf { it.isNotBlank() } ?: cust?.address

            transactionRepository.completeSale(
                cartItems = cartItems,
                customerId = customerId,
                customerName = resolvedName,
                salePriceMode = saleMode,
                displayCurrency = currency,
                paymentMethod = paymentMethod,
                paidAmountInDisplayCurrency = paidAmountInCurrency,
                invoiceDiscountInDisplayCurrency = discountInCurrency,
                notes = notes,
                userId = session.user.id,
                userName = session.user.name,
                idempotencyUuid = UUID.randomUUID().toString(),
                debtDueDateAt = debtDueDateAt
            ).onSuccess { (invoice, items) ->
                _lastCompletedCustomerInfo.value = resolvedPhone to resolvedAddress
                _lastCompletedInvoice.value = invoice to items
                val prefs: AppPreferences = preferencesRepository.preferences.first()
                when (action) {
                    PosCompletionAction.SAVE_ONLY -> {
                        _statusMessage.value = "تم تسجيل فاتورة المبيع #${invoice.invoiceNumber} بنجاح ✓"
                    }
                    PosCompletionAction.SAVE_AND_PRINT -> {
                        printerManager.printThermalInvoice(invoice, items, prefs)
                            .onSuccess {
                                _statusMessage.value = "تم تسجيل وطباعة الفاتورة #${invoice.invoiceNumber} ✓"
                            }
                            .onFailure {
                                if (contextForPrint != null) {
                                    printerManager.printA4ViaAndroidPrintService(
                                        contextForPrint, invoice, items, prefs, resolvedPhone, resolvedAddress
                                    )
                                }
                                _statusMessage.value = "تم تسجيل المبيع #${invoice.invoiceNumber} (تعذر الطباعة الحرارية)"
                            }
                    }
                    PosCompletionAction.SAVE_AND_PDF -> {
                        val file = pdfGenerator.generateSalesInvoicePdf(
                            invoice, items, prefs, resolvedPhone, resolvedAddress
                        )
                        _generatedPdfFile.value = file
                        _statusMessage.value = "تم تسجيل المبيع #${invoice.invoiceNumber} وتوليد PDF ✓"
                    }
                }
                onCompleted()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "تعذر تسجيل المبيع"
            }
            _isSubmitting.value = false
        }
    }

    fun submitQuickSale(
        product: ProductEntity,
        quantity: Double,
        unitPrice: Double,
        saleMode: SalePriceMode,
        currency: CurrencyCode,
        customerId: String?,
        customerName: String,
        paymentMethod: PaymentMethodType,
        paidAmountInCurrency: Double,
        discountInCurrency: Double,
        notes: String,
        action: PosCompletionAction = PosCompletionAction.SAVE_ONLY,
        contextForPrint: Context? = null,
        onCompleted: () -> Unit = {}
    ) {
        if (quantity <= 0.0 || quantity > product.quantity) {
            _statusMessage.value = "الكمية المطلوبة غير متوفرة (المتوفر: ${product.quantity})"
            return
        }
        val rate = uiState.value.currentExchangeRate
        val costUsd = CurrencyConverter.toUsd(
            product.purchasePrice,
            CurrencyCode.fromCode(product.purchaseCurrency),
            rate
        )
        val cartItem = SaleCartItem(
            productId = product.id,
            productName = product.name,
            sku = product.sku,
            unitName = if (saleMode == SalePriceMode.WHOLESALE) product.wholesaleUnit else product.retailUnit,
            quantity = quantity,
            availableQuantity = product.quantity,
            unitPrice = unitPrice.coerceAtLeast(0.0),
            priceCurrency = currency,
            costPriceInUsd = costUsd,
            costPriceOriginal = product.purchasePrice,
            costCurrency = CurrencyCode.fromCode(product.purchaseCurrency),
            isWholesale = saleMode == SalePriceMode.WHOLESALE
        )
        submitQuickCartSale(
            cartItems = listOf(cartItem),
            saleMode = saleMode,
            currency = currency,
            customerId = customerId,
            customerName = customerName,
            paymentMethod = paymentMethod,
            paidAmountInCurrency = paidAmountInCurrency,
            discountInCurrency = discountInCurrency,
            notes = notes,
            action = action,
            contextForPrint = contextForPrint,
            onCompleted = onCompleted
        )
    }
}
