package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.CsvExcelHandler
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.RepricePreviewItem
import com.example.data.repository.TransactionRepository
import com.example.domain.model.CurrencyCode
import com.example.domain.model.StockStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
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
import javax.inject.Inject

private const val INVENTORY_PAGE_SIZE = 50

data class InventoryUiState(
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val filteredProducts: List<ProductEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val statusFilter: StockStatus? = null,
    val currentExchangeRate: Double = 13500.0,
    val totalProductsCount: Int = 0,
    val filteredTotalCount: Int = 0,
    val hasMoreProducts: Boolean = false,
    val categoryCounts: Map<String, Int> = emptyMap()
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val csvHandler: CsvExcelHandler
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    private val _statusFilter = MutableStateFlow<StockStatus?>(null)
    private val _limit = MutableStateFlow(INVENTORY_PAGE_SIZE)
    private val _repricePreview = MutableStateFlow<List<RepricePreviewItem>>(emptyList())
    val repricePreview: StateFlow<List<RepricePreviewItem>> = _repricePreview.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val debouncedQueryFlow = _searchQuery
        .debounce { q -> if (q.isBlank()) 0L else 180L }

    private val pagedResultFlow = combine(
        debouncedQueryFlow,
        _selectedCategoryId,
        _statusFilter,
        _limit
    ) { q, catId, status, lim ->
        val sqlFilter = when (status) {
            StockStatus.AVAILABLE -> "AVAILABLE"
            StockStatus.LOW -> "LOW"
            StockStatus.OUT_OF_STOCK -> "OUT"
            null -> "ALL"
        }
        arrayOf<Any?>(q, catId, sqlFilter, lim)
    }.flatMapLatest { arr ->
        val q = arr[0] as String
        val catId = arr[1] as String?
        val sqlFilter = arr[2] as String
        val lim = arr[3] as Int
        combine(
            inventoryRepository.observeProductsPaged(
                query = q,
                categoryId = catId,
                onlyInStock = false,
                stockFilter = sqlFilter,
                stagnantCutoff = 0L,
                limit = lim
            ),
            inventoryRepository.observeFilteredProductsCount(
                query = q,
                categoryId = catId,
                onlyInStock = false,
                stockFilter = sqlFilter,
                stagnantCutoff = 0L
            )
        ) { page, totalFiltered ->
            page to totalFiltered
        }
    }

    private val categoryCountsMapFlow = inventoryRepository.categoryProductCounts.map { rows ->
        rows.associate { it.categoryId to it.itemCount }
    }

    private val filtersSnapshotFlow = combine(
        _searchQuery,
        _selectedCategoryId,
        _statusFilter
    ) { q, cat, st -> Triple(q, cat, st) }

    val uiState: StateFlow<InventoryUiState> = combine(
        combine(
            inventoryRepository.categories,
            transactionRepository.suppliers,
            inventoryRepository.latestRate,
            inventoryRepository.activeProductCount,
            categoryCountsMapFlow
        ) { cats, suppliers, rate, totalCount, catCounts ->
            arrayOf<Any?>(cats, suppliers, rate?.usdToSypRate ?: 13500.0, totalCount, catCounts)
        },
        pagedResultFlow,
        filtersSnapshotFlow
    ) { meta, paged, filters ->
        @Suppress("UNCHECKED_CAST")
        val cats = meta[0] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val suppliers = meta[1] as List<SupplierEntity>
        val rateVal = meta[2] as Double
        val totalCount = meta[3] as Int
        @Suppress("UNCHECKED_CAST")
        val catCounts = meta[4] as Map<String, Int>
        val (pageRows, filteredTotal) = paged
        val (query, catId, statusFilter) = filters

        InventoryUiState(
            categories = cats,
            products = emptyList(),
            filteredProducts = pageRows,
            suppliers = suppliers,
            searchQuery = query,
            selectedCategoryId = catId,
            statusFilter = statusFilter,
            currentExchangeRate = rateVal,
            totalProductsCount = totalCount,
            filteredTotalCount = filteredTotal,
            hasMoreProducts = pageRows.size < filteredTotal,
            categoryCounts = catCounts
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InventoryUiState())

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun setSearchQuery(q: String) {
        _limit.value = INVENTORY_PAGE_SIZE
        _searchQuery.value = q
    }

    fun selectCategory(catId: String?) {
        _limit.value = INVENTORY_PAGE_SIZE
        _selectedCategoryId.value = catId
    }

    fun setStatusFilter(status: StockStatus?) {
        _limit.value = INVENTORY_PAGE_SIZE
        _statusFilter.value = status
    }

    fun loadMoreProducts() {
        val currentState = uiState.value
        if (currentState.hasMoreProducts || _limit.value <= currentState.filteredProducts.size) {
            _limit.update { it + INVENTORY_PAGE_SIZE }
        }
    }

    fun observeProductMovements(productId: String): Flow<List<StockMovementEntity>> =
        inventoryRepository.observeProductMovements(productId)

    fun saveProduct(product: ProductEntity, isNew: Boolean) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.saveProduct(product, user.id, user.name, isNew)
                .onSuccess { _statusMessage.value = if (isNew) "تمت إضافة الصنف بنجاح" else "تم تحديث الصنف" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun saveMultiProducts(products: List<ProductEntity>) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            val filled = products.map { it.copy(createdBy = user.id) }
            inventoryRepository.insertBulkProducts(filled, user.id, user.name)
                .onSuccess { count -> _statusMessage.value = "تمت إضافة $count أصناف بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun importCsvUri(uri: Uri) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            val cats = inventoryRepository.categories.first()
            csvHandler.parseProductsCsv(uri, cats, user.id)
                .onSuccess { parsed ->
                    inventoryRepository.insertBulkProducts(parsed, user.id, user.name)
                        .onSuccess { c -> _statusMessage.value = "تم استيراد $c صنف من الملف بنجاح" }
                        .onFailure { _statusMessage.value = it.localizedMessage }
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.softDeleteProduct(productId, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم حذف الصنف من القائمة" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addCategory(name: String, colorHex: String = "#1C377E") {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.addCategory(name, colorHex, user.id)
                .onSuccess { _statusMessage.value = "تمت إضافة التصنيف: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun loadRepricePreview(categoryId: String?, deltaPercent: Double) {
        viewModelScope.launch {
            _repricePreview.value = inventoryRepository.previewBatchReprice(categoryId, deltaPercent)
        }
    }

    fun applyBatchReprice(categoryId: String?, deltaPercent: Double) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.applyBatchReprice(categoryId, deltaPercent, user.id, user.name)
                .onSuccess { count ->
                    _repricePreview.value = emptyList()
                    _statusMessage.value = "تمت إعادة تسعير $count صنف بنجاح"
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun recordStocktake(productId: String, actualQty: Double, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.adjustStockByCount(productId, actualQty, note, user.id, user.name)
                .onSuccess { delta ->
                    val label = if (delta < 0) "تم تسجيل نقص جرد كخسارة" else "تمت مطابقة الجرد وتحديث الكمية"
                    _statusMessage.value = label
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun mergeProducts(
        primaryProductId: String,
        secondaryProductId: String,
        updatedRetailPrice: Double?,
        updatedRetailCurrency: CurrencyCode?,
        updatedWholesalePrice: Double?,
        updatedWholesaleCurrency: CurrencyCode?
    ) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            inventoryRepository.mergeProducts(
                primaryProductId = primaryProductId,
                secondaryProductId = secondaryProductId,
                updatedRetailPrice = updatedRetailPrice,
                updatedRetailCurrency = updatedRetailCurrency,
                updatedWholesalePrice = updatedWholesalePrice,
                updatedWholesaleCurrency = updatedWholesaleCurrency,
                userId = user.id,
                userName = user.name
            ).onSuccess { merged ->
                _statusMessage.value = "تم دمج الصنفين في «${merged.name}» بمتوسط شراء جديد ✓"
            }.onFailure {
                _statusMessage.value = it.localizedMessage
            }
        }
    }
}
