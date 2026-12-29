package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.CsvExcelHandler
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.data.backup.BackupManager
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.RepricePreviewItem
import com.example.data.repository.TransactionRepository
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.StockStatus
import com.example.domain.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val INVENTORY_PAGE_SIZE = 50
private const val INVENTORY_CATEGORY_PAGE_SIZE = 60
private const val MOVEMENTS_PAGE_SIZE = 50

enum class StockMovementDateRange(val labelAr: String) {
    ALL("كل الأوقات"),
    TODAY("اليوم"),
    WEEK("آخر 7 أيام"),
    MONTH("آخر 30 يوماً")
}

enum class StockMovementFilter(val labelAr: String) {
    ALL("الكل"),
    LOW_STOCK("منخفض/نافد"),
    OUT_OF_STOCK("نافد"),
    STAGNANT("راكد"),
    SALE("بيع"),
    PURCHASE("شراء"),
    STOCKTAKE("جرد وتعديل"),
    RETURN("مرتجع")
}

data class StockMovementsUiState(
    val movements: List<StockMovementEntity> = emptyList(),
    val movementsFilteredCount: Int = 0,
    val hasMoreMovements: Boolean = false,
    val movementPageSize: Int = MOVEMENTS_PAGE_SIZE,
    val dateRange: StockMovementDateRange = StockMovementDateRange.ALL,
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val outOfStockProducts: List<ProductEntity> = emptyList(),
    val stagnantProducts: List<ProductEntity> = emptyList(),
    val categoryNameById: Map<String, String> = emptyMap(),
    val totalProductsCount: Int = 0,
    val lowStockTotalCount: Int = 0,
    val outOfStockTotalCount: Int = 0,
    val stagnantTotalCount: Int = 0,
    val searchQuery: String = "",
    val filter: StockMovementFilter = StockMovementFilter.ALL,
    val productsById: Map<String, ProductEntity> = emptyMap(),
    val allProductsForPicker: List<ProductEntity> = emptyList()
)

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
    val categoryCounts: Map<String, Int> = emptyMap(),
    val totalCategoriesCount: Int = 0,
    val filteredCategoriesCount: Int = 0,
    val hasMoreCategories: Boolean = false,
    val categorySearchQuery: String = ""
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class InventoryViewModel private constructor(
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val csvHandler: CsvExcelHandler,
    private val pdfGenerator: PdfInvoiceGenerator,
    private val printerManager: EscPosPrinterManager,
    private val backupManager: BackupManager?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) : ViewModel() {

    @Inject
    constructor(
        inventoryRepository: InventoryRepository,
        transactionRepository: TransactionRepository,
        authRepository: AuthRepository,
        preferencesRepository: PreferencesRepository,
        csvHandler: CsvExcelHandler,
        pdfGenerator: PdfInvoiceGenerator,
        printerManager: EscPosPrinterManager,
        backupManager: BackupManager
    ) : this(
        inventoryRepository,
        transactionRepository,
        authRepository,
        preferencesRepository,
        csvHandler,
        pdfGenerator,
        printerManager,
        backupManager,
        Unit
    )

    constructor(
        inventoryRepository: InventoryRepository,
        transactionRepository: TransactionRepository,
        authRepository: AuthRepository,
        preferencesRepository: PreferencesRepository,
        csvHandler: CsvExcelHandler,
        pdfGenerator: PdfInvoiceGenerator,
        printerManager: EscPosPrinterManager
    ) : this(
        inventoryRepository,
        transactionRepository,
        authRepository,
        preferencesRepository,
        csvHandler,
        pdfGenerator,
        printerManager,
        null,
        Unit
    )

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    private val _statusFilter = MutableStateFlow<StockStatus?>(null)
    private val _limit = MutableStateFlow(INVENTORY_PAGE_SIZE)
    private val _categorySearchQuery = MutableStateFlow("")
    private val _categoryLimit = MutableStateFlow(INVENTORY_CATEGORY_PAGE_SIZE)
    private val _movementSearchQuery = MutableStateFlow("")
    private val _movementFilter = MutableStateFlow(StockMovementFilter.ALL)
    private val _movementDateRange = MutableStateFlow(StockMovementDateRange.ALL)
    private val _movementLimit = MutableStateFlow(MOVEMENTS_PAGE_SIZE)
    private val _repricePreview = MutableStateFlow<List<RepricePreviewItem>>(emptyList())
    val repricePreview: StateFlow<List<RepricePreviewItem>> = _repricePreview.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _generatedQrPdfFile = MutableStateFlow<File?>(null)
    val generatedQrPdfFile: StateFlow<File?> = _generatedQrPdfFile.asStateFlow()

    private val _generatedMovementsPdfFile = MutableStateFlow<File?>(null)
    val generatedMovementsPdfFile: StateFlow<File?> = _generatedMovementsPdfFile.asStateFlow()

    private val debouncedQueryFlow = _searchQuery
        .debounce { q -> if (q.isBlank()) 0L else 180L }

    private val thresholdPrefFlow = preferencesRepository.preferences
        .map { it.applyGlobalLowStockThreshold to it.lowStockThreshold }
        .distinctUntilChanged()

    private val pagedResultFlow = combine(
        debouncedQueryFlow,
        _selectedCategoryId,
        _statusFilter,
        _limit,
        thresholdPrefFlow
    ) { q, catId, status, lim, thresh ->
        val sqlFilter = when (status) {
            StockStatus.AVAILABLE -> "AVAILABLE"
            StockStatus.LOW -> "LOW"
            StockStatus.OUT_OF_STOCK -> "OUT"
            null -> "ALL"
        }
        arrayOf<Any?>(q, catId, sqlFilter, lim, thresh.first, thresh.second)
    }.flatMapLatest { arr ->
        val q = arr[0] as String
        val catId = arr[1] as String?
        val sqlFilter = arr[2] as String
        val lim = arr[3] as Int
        val useGlobal = arr[4] as Boolean
        val globalThreshold = arr[5] as Double
        combine(
            inventoryRepository.observeProductsPaged(
                query = q,
                categoryId = catId,
                onlyInStock = false,
                stockFilter = sqlFilter,
                stagnantCutoff = 0L,
                limit = lim,
                useGlobalThreshold = useGlobal,
                globalThreshold = globalThreshold
            ),
            inventoryRepository.observeFilteredProductsCount(
                query = q,
                categoryId = catId,
                onlyInStock = false,
                stockFilter = sqlFilter,
                stagnantCutoff = 0L,
                useGlobalThreshold = useGlobal,
                globalThreshold = globalThreshold
            )
        ) { page, totalFiltered ->
            page to totalFiltered
        }
    }

    private val debouncedCategoryQueryFlow = _categorySearchQuery
        .debounce { q -> if (q.isBlank()) 0L else 150L }

    private val pagedCategoriesFlow = combine(
        debouncedCategoryQueryFlow,
        _categoryLimit
    ) { q, lim -> q to lim }.flatMapLatest { (q, lim) ->
        combine(
            inventoryRepository.observeCategoriesPaged(q, lim),
            inventoryRepository.observeFilteredCategoriesCount(q),
            inventoryRepository.activeCategoryCount
        ) { cats, filteredCatCount, totalCatCount ->
            Triple(cats, filteredCatCount, totalCatCount)
        }
    }

    private val categoryCountsMapFlow = inventoryRepository.categoryProductCounts.map { rows ->
        rows.associate { it.categoryId to it.itemCount }
    }

    private val filtersSnapshotFlow = combine(
        _searchQuery,
        _selectedCategoryId,
        _statusFilter,
        _categorySearchQuery
    ) { q, cat, st, catQ -> arrayOf<Any?>(q, cat, st, catQ) }

    val uiState: StateFlow<InventoryUiState> = combine(
        combine(
            pagedCategoriesFlow,
            transactionRepository.suppliers,
            inventoryRepository.latestRate,
            inventoryRepository.activeProductCount,
            categoryCountsMapFlow
        ) { catTriple, suppliers, rate, totalCount, catCounts ->
            arrayOf<Any?>(catTriple, suppliers, rate?.usdToSypRate ?: 13500.0, totalCount, catCounts)
        },
        pagedResultFlow,
        filtersSnapshotFlow
    ) { meta, paged, filters ->
        @Suppress("UNCHECKED_CAST")
        val catTriple = meta[0] as Triple<List<CategoryEntity>, Int, Int>
        val cats = catTriple.first
        val filteredCatCount = catTriple.second
        val totalCatCount = catTriple.third
        @Suppress("UNCHECKED_CAST")
        val suppliers = meta[1] as List<SupplierEntity>
        val rateVal = meta[2] as Double
        val totalCount = meta[3] as Int
        @Suppress("UNCHECKED_CAST")
        val catCounts = meta[4] as Map<String, Int>
        val (pageRows, filteredTotal) = paged
        val query = filters[0] as String
        val catId = filters[1] as String?
        val statusFilter = filters[2] as StockStatus?
        val catQuery = filters[3] as String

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
            categoryCounts = catCounts,
            totalCategoriesCount = totalCatCount,
            filteredCategoriesCount = filteredCatCount,
            hasMoreCategories = cats.size < filteredCatCount,
            categorySearchQuery = catQuery
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InventoryUiState())

    private fun resolveMovementDateBounds(range: StockMovementDateRange): Pair<Long, Long> {
        if (range == StockMovementDateRange.ALL) return 0L to 0L
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val endMs = System.currentTimeMillis()
        val startMs = when (range) {
            StockMovementDateRange.TODAY -> cal.timeInMillis
            StockMovementDateRange.WEEK -> cal.timeInMillis - 6L * 86_400_000L
            StockMovementDateRange.MONTH -> cal.timeInMillis - 29L * 86_400_000L
            StockMovementDateRange.ALL -> 0L
        }
        return startMs to endMs
    }

    private val movementSummaryBundleFlow = combine(
        inventoryRepository.latestRate,
        thresholdPrefFlow
    ) { rate, thresh ->
        (rate?.usdToSypRate ?: 13500.0) to thresh
    }.flatMapLatest { (rateVal, thresh) ->
        val (useGlobal, globalThreshold) = thresh
        val thirtyDaysMs = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        combine(
            inventoryRepository.observeInventorySummaryStats(rateVal, thirtyDaysMs, useGlobal, globalThreshold),
            inventoryRepository.observeLowStockPreview(60, useGlobal, globalThreshold),
            inventoryRepository.observeOutOfStockPreview(60),
            inventoryRepository.observeStagnantPreview(thirtyDaysMs, 60)
        ) { stats, lowPrev, outPrev, stagPrev ->
            arrayOf<Any?>(stats, lowPrev, outPrev, stagPrev)
        }
    }

    private val debouncedMovementQueryFlow = _movementSearchQuery
        .debounce { if (it.isBlank()) 0L else 150L }
        .distinctUntilChanged()

    private val movementPagingQueryFlow = combine(
        debouncedMovementQueryFlow,
        _movementFilter,
        _movementDateRange,
        _movementLimit
    ) { debouncedQ, filter, dateRange, lim ->
        val sqlGroup = when (filter) {
            StockMovementFilter.SALE -> "SALE"
            StockMovementFilter.PURCHASE -> "PURCHASE"
            StockMovementFilter.STOCKTAKE -> "STOCKTAKE"
            StockMovementFilter.RETURN -> "RETURN"
            else -> "ALL"
        }
        val skipMovements = filter == StockMovementFilter.LOW_STOCK ||
            filter == StockMovementFilter.OUT_OF_STOCK ||
            filter == StockMovementFilter.STAGNANT
        arrayOf<Any?>(debouncedQ.trim(), sqlGroup, dateRange, lim, skipMovements)
    }.flatMapLatest { arr ->
        val q = arr[0] as String
        val group = arr[1] as String
        val dateRange = arr[2] as StockMovementDateRange
        val lim = arr[3] as Int
        val skipMovements = arr[4] as Boolean
        if (skipMovements) {
            kotlinx.coroutines.flow.flowOf(Triple(emptyList<StockMovementEntity>(), 0, dateRange))
        } else {
            val (startMs, endMs) = resolveMovementDateBounds(dateRange)
            combine(
                inventoryRepository.observeMovementsPaged(q, group, startMs, endMs, lim),
                inventoryRepository.observeMovementsFilteredCount(q, group, startMs, endMs)
            ) { rows, count -> Triple(rows, count, dateRange) }
        }
    }

    private val movementRawSnapshotFlow = combine(
        _movementSearchQuery,
        debouncedMovementQueryFlow,
        _movementFilter,
        _movementDateRange
    ) { rawQ, debouncedQ, filter, dateRange ->
        arrayOf<Any?>(rawQ, debouncedQ, filter, dateRange)
    }

    private val pickerProductsFlow = inventoryRepository.observeProductsPaged(
        query = "",
        categoryId = null,
        onlyInStock = false,
        limit = 50
    )

    val stockMovementsState: StateFlow<StockMovementsUiState> = combine(
        movementSummaryBundleFlow,
        movementPagingQueryFlow,
        inventoryRepository.observeCategoriesPaged("", 100),
        pickerProductsFlow,
        movementRawSnapshotFlow
    ) { bundle, pagedMovements, cats, pickerProducts, snap ->
        val stats = bundle[0] as com.example.data.local.dao.InventorySummaryStatsRow
        @Suppress("UNCHECKED_CAST")
        val lowList = bundle[1] as List<ProductEntity>
        @Suppress("UNCHECKED_CAST")
        val outList = bundle[2] as List<ProductEntity>
        @Suppress("UNCHECKED_CAST")
        val stagList = bundle[3] as List<ProductEntity>

        val (movementsPage, movementsFilteredTotal, _) = pagedMovements
        val rawQuery = snap[0] as String
        val debouncedQuery = snap[1] as String
        val filter = snap[2] as StockMovementFilter
        val dateRange = snap[3] as StockMovementDateRange

        val activeSearch = if (rawQuery.isBlank()) "" else debouncedQuery
        val q = activeSearch.trim().lowercase()
        val productsById = (outList + lowList + stagList + pickerProducts)
            .associateBy { it.id }
            .toMutableMap()
        val missingIds = movementsPage.asSequence()
            .take(100)
            .map { it.productId }
            .filter { it !in productsById }
            .distinct()
            .toList()
        if (missingIds.isNotEmpty()) {
            inventoryRepository.getProductsByIds(missingIds).forEach { prod ->
                productsById[prod.id] = prod
            }
        }

        fun ProductEntity.matchesQuery(): Boolean {
            if (q.isEmpty()) return true
            return name.lowercase().contains(q) ||
                internalCode.lowercase().contains(q) ||
                sku.lowercase().contains(q) ||
                (barcode?.lowercase()?.contains(q) == true)
        }

        val combinedLow = (outList + lowList)
            .distinctBy { it.id }
            .filter { it.matchesQuery() }
        val filteredOut = outList.filter { it.matchesQuery() }
        val filteredStagnant = stagList.filter { it.matchesQuery() }

        StockMovementsUiState(
            movements = movementsPage,
            movementsFilteredCount = movementsFilteredTotal,
            hasMoreMovements = movementsPage.size < movementsFilteredTotal,
            movementPageSize = MOVEMENTS_PAGE_SIZE,
            dateRange = dateRange,
            lowStockProducts = combinedLow,
            outOfStockProducts = filteredOut,
            stagnantProducts = filteredStagnant,
            categoryNameById = cats.associate { it.id to it.name },
            totalProductsCount = stats.totalCount,
            lowStockTotalCount = stats.lowStockCount,
            outOfStockTotalCount = stats.outOfStockCount,
            stagnantTotalCount = stats.stagnantCount,
            searchQuery = rawQuery,
            filter = filter,
            productsById = productsById,
            allProductsForPicker = pickerProducts
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StockMovementsUiState())

    fun setMovementSearchQuery(q: String) {
        _movementLimit.value = MOVEMENTS_PAGE_SIZE
        _movementSearchQuery.value = if (q.trim().startsWith(QrCodeGenerator.PAYLOAD_PREFIX, ignoreCase = true)) {
            QrCodeGenerator.extractLookupCode(q)
        } else {
            q
        }
    }

    fun setMovementFilter(filter: StockMovementFilter) {
        _movementLimit.value = MOVEMENTS_PAGE_SIZE
        _movementFilter.value = filter
    }

    fun setMovementDateRange(range: StockMovementDateRange) {
        _movementLimit.value = MOVEMENTS_PAGE_SIZE
        _movementDateRange.value = range
    }

    fun loadMoreMovements() {
        val current = stockMovementsState.value
        if (current.hasMoreMovements || _movementLimit.value <= current.movements.size) {
            _movementLimit.update { it + MOVEMENTS_PAGE_SIZE }
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun clearGeneratedQrPdf() {
        _generatedQrPdfFile.value = null
    }

    fun clearGeneratedMovementsPdf() {
        _generatedMovementsPdfFile.value = null
    }

    fun exportStockMovementsCsv(uri: Uri, movements: List<StockMovementEntity>) {
        if (authRepository.activeSession.value == null) {
            _statusMessage.value = "يجب تسجيل الدخول أولاً"
            return
        }
        viewModelScope.launch {
            csvHandler.exportStockMovementsCsv(uri, movements)
                .onSuccess { _statusMessage.value = "تم تصدير سجل حركات المخزون بصيغة CSV بنجاح ✓" }
                .onFailure { _statusMessage.value = "تعذر تصدير الملف: ${it.localizedMessage}" }
        }
    }

    fun generateStockMovementsPdf(movements: List<StockMovementEntity>, filterLabel: String) {
        if (authRepository.activeSession.value == null) {
            _statusMessage.value = "يجب تسجيل الدخول أولاً"
            return
        }
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    pdfGenerator.generateStockMovementsPdf(movements, filterLabel, prefs)
                }
            }.onSuccess { file ->
                _generatedMovementsPdfFile.value = file
                _statusMessage.value = "تم تجهيز تقرير حركات المخزون PDF ✓"
            }.onFailure {
                _statusMessage.value = "تعذر إنشاء ملف PDF: ${it.localizedMessage}"
            }
        }
    }

    fun requiresBluetoothPrintPermission(prefs: AppPreferences): Boolean =
        prefs.printerType == PrinterConnectionType.BLUETOOTH && !printerManager.hasBluetoothConnectPermission()

    fun requiredBluetoothPermissions(): Array<String> =
        printerManager.requiredBluetoothPermissions()

    fun printQrLabelsPdf(items: List<QrLabelPrintItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    pdfGenerator.generateQrLabelsPdf(items, prefs)
                }
            }.onSuccess { file ->
                _generatedQrPdfFile.value = file
                _statusMessage.value = "تم تجهيز صفحة ملصقات QR بصيغة A4 PDF ✓"
            }.onFailure {
                _statusMessage.value = "تعذر توليد ملصقات QR: ${it.localizedMessage}"
            }
        }
    }

    fun printQrLabelsThermal(items: List<QrLabelPrintItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalQrLabels(items, prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة ملصقات QR الحرارية بنجاح ✓" }
                .onFailure { _statusMessage.value = "تعذر طباعة ملصقات QR: ${it.localizedMessage}" }
        }
    }

    fun setSearchQuery(q: String) {
        _limit.value = INVENTORY_PAGE_SIZE
        _searchQuery.value = if (q.trim().startsWith(QrCodeGenerator.PAYLOAD_PREFIX, ignoreCase = true)) {
            QrCodeGenerator.extractLookupCode(q)
        } else {
            q
        }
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

    fun setCategorySearchQuery(q: String) {
        _categoryLimit.value = INVENTORY_CATEGORY_PAGE_SIZE
        _categorySearchQuery.value = q
    }

    fun loadMoreCategories() {
        val currentState = uiState.value
        if (currentState.hasMoreCategories || _categoryLimit.value <= currentState.categories.size) {
            _categoryLimit.update { it + INVENTORY_CATEGORY_PAGE_SIZE }
        }
    }

    fun observeProductMovements(productId: String): Flow<List<StockMovementEntity>> =
        inventoryRepository.observeProductMovements(productId)

    private fun requireInventoryEditSession(): com.example.data.repository.ActiveSession? {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canEditPrices)) {
            _statusMessage.value = "تعديل الأصناف والأسعار والجرد محصور بالمدير أو المخوّلين فقط"
            return null
        }
        return session
    }

    fun saveProduct(product: ProductEntity, isNew: Boolean) {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
            inventoryRepository.saveProduct(product, user.id, user.name, isNew)
                .onSuccess { _statusMessage.value = if (isNew) "تمت إضافة الصنف بنجاح" else "تم تحديث الصنف" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun saveMultiProducts(products: List<ProductEntity>) {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
            val filled = products.map { it.copy(createdBy = user.id) }
            inventoryRepository.insertBulkProducts(filled, user.id, user.name)
                .onSuccess { count -> _statusMessage.value = "تمت إضافة $count أصناف بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun importCsvUri(uri: Uri) {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
            val cats = inventoryRepository.categories.first()
            csvHandler.parseProductsCsv(uri, cats, user.id)
                .onSuccess { parsed ->
                    val backupNote = if (parsed.isNotEmpty() && backupManager != null) {
                        val snap = backupManager.createSafetySnapshot("MAMO_SAFETY_PRE_CSV_IMPORT")
                        if (snap.isSuccess) " (تم حفظ نسخة أمان تلقائية)" else ""
                    } else ""
                    inventoryRepository.insertBulkProducts(parsed, user.id, user.name)
                        .onSuccess { c -> _statusMessage.value = "تم استيراد $c صنف من الملف بنجاح$backupNote" }
                        .onFailure { _statusMessage.value = it.localizedMessage }
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteProduct(productId: String) {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
            inventoryRepository.softDeleteProduct(productId, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم حذف الصنف من القائمة" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addCategory(name: String, colorHex: String = "#1C377E") {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
            inventoryRepository.addCategory(name, colorHex, user.id)
                .onSuccess { _statusMessage.value = "تمت إضافة التصنيف: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateLowStockThreshold(
        threshold: Double,
        applyGlobally: Boolean,
        applyToAllProducts: Boolean = false
    ) {
        val session = authRepository.activeSession.value
        if (session == null || session.role != UserRole.ADMIN) {
            _statusMessage.value = "تعديل حد النقص العام محصور بحساب المدير فقط"
            return
        }
        if (!threshold.isFinite() || threshold < 0.0) {
            _statusMessage.value = "قيمة حد النقص غير صالحة"
            return
        }
        val clean = threshold.coerceAtLeast(0.0)
        viewModelScope.launch {
            preferencesRepository.updateLowStockThreshold(clean, applyGlobally)
            if (applyToAllProducts) {
                val user = session.user
                inventoryRepository.applyLowStockThresholdToAllProducts(clean, user.id, user.name)
                    .onSuccess { count ->
                        _statusMessage.value = "تم تحديث حد النقص ($clean) وتطبيقه على $count صنف ✓"
                    }
                    .onFailure {
                        _statusMessage.value = "تم حفظ حد النقص العام، تعذر تعميمه على الأصناف"
                    }
            } else {
                _statusMessage.value = "تم تحديث حد النقص العام بنجاح ✓"
            }
        }
    }

    fun loadRepricePreview(categoryId: String?, deltaPercent: Double) {
        if (requireInventoryEditSession() == null) return
        if (!deltaPercent.isFinite()) return
        viewModelScope.launch {
            _repricePreview.value = inventoryRepository.previewBatchReprice(categoryId, deltaPercent)
        }
    }

    fun applyBatchReprice(categoryId: String?, deltaPercent: Double) {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
            inventoryRepository.applyBatchReprice(categoryId, deltaPercent, user.id, user.name)
                .onSuccess { count ->
                    _repricePreview.value = emptyList()
                    _statusMessage.value = "تمت إعادة تسعير $count صنف بنجاح"
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun recordStocktake(productId: String, actualQty: Double, note: String?) {
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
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
        val session = requireInventoryEditSession() ?: return
        val user = session.user
        viewModelScope.launch {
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

    fun printBarcodePriceLabelThermal(product: ProductEntity, copies: Int = 1) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val rate = uiState.value.currentExchangeRate
            val curr = CurrencyCode.fromCode(product.retailCurrency)
            val priceUsd = com.example.domain.engine.CurrencyConverter.toUsd(product.retailPrice, curr, rate)
            val labelCode = product.barcode?.takeIf { it.isNotBlank() }
                ?: product.internalCode.takeIf { it.isNotBlank() }
                ?: product.sku.ifBlank { product.id.take(10) }
            val item = com.example.core.printing.BarcodePriceLabelItem(
                productName = product.name,
                code = labelCode,
                priceUsd = priceUsd,
                priceCurrency = curr,
                priceOriginal = product.retailPrice,
                exchangeRate = rate,
                copies = copies.coerceIn(1, 50)
            )
            printerManager.printThermalBarcodePriceLabels(listOf(item), prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة ملصق الباركود والسعر لـ «${product.name}» ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "تعذرت طباعة ملصق السعر" }
        }
    }
}
