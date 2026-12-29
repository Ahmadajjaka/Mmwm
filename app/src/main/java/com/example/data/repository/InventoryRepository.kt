package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.export.SpreadsheetEngine
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.notifications.LowStockAlertItem
import com.example.core.security.UnusualActivityDetector
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.CategoryProductCountRow
import com.example.data.local.dao.CategoryValuationRow
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InventorySummaryStatsRow
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.AnalyzedImportRow
import com.example.domain.model.BulkImportExecutionReport
import com.example.domain.model.BulkImportField
import com.example.domain.model.BulkImportMode
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DuplicateHandlingAction
import com.example.domain.model.DuplicateMatchReason
import com.example.domain.model.HardwareCategorySpec
import com.example.domain.model.ImportRowStatus
import com.example.domain.model.RawSpreadsheetTable
import com.example.domain.model.SupportedProductUnits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class RepricePreviewItem(
    val productId: String,
    val name: String,
    val oldRetailPrice: Double,
    val newRetailPrice: Double,
    val oldWholesalePrice: Double,
    val newWholesalePrice: Double,
    val retailCurrency: String
)

@Singleton
class InventoryRepository @Inject constructor(
    private val db: MamoDatabase,
    private val inventoryDao: InventoryDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val financeDao: FinanceDao,
    private val systemDao: SystemDao,
    private val localAlertNotifier: LocalAlertNotifier,
    private val unusualActivityDetector: UnusualActivityDetector
) {
    constructor(
        db: MamoDatabase,
        inventoryDao: InventoryDao,
        exchangeRateDao: ExchangeRateDao,
        financeDao: FinanceDao,
        systemDao: SystemDao,
        localAlertNotifier: LocalAlertNotifier
    ) : this(
        db = db,
        inventoryDao = inventoryDao,
        exchangeRateDao = exchangeRateDao,
        financeDao = financeDao,
        systemDao = systemDao,
        localAlertNotifier = localAlertNotifier,
        unusualActivityDetector = UnusualActivityDetector(systemDao, localAlertNotifier)
    )

    constructor(
        db: MamoDatabase,
        inventoryDao: InventoryDao,
        exchangeRateDao: ExchangeRateDao,
        financeDao: FinanceDao,
        systemDao: SystemDao
    ) : this(
        db = db,
        inventoryDao = inventoryDao,
        exchangeRateDao = exchangeRateDao,
        financeDao = financeDao,
        systemDao = systemDao,
        localAlertNotifier = LocalAlertNotifier.noop(),
        unusualActivityDetector = UnusualActivityDetector(systemDao, LocalAlertNotifier.noop())
    )

    private fun nextUniqueInternalCode(usedCodes: MutableSet<String>, startSeed: Int = usedCodes.size + 1): String {
        var seq = startSeed.coerceAtLeast(1)
        while (true) {
            val candidate = "MM-${seq.toString().padStart(6, '0')}"
            if (usedCodes.add(candidate)) return candidate
            seq++
        }
    }
    val categories: Flow<List<CategoryEntity>> = inventoryDao.observeCategories()
    val products: Flow<List<ProductEntity>> = inventoryDao.observeProducts()
    val activeCategoryCount: Flow<Int> = inventoryDao.observeActiveCategoryCount()
    val activeProductCount: Flow<Int> = inventoryDao.observeActiveProductCount()
    val inStockProductCount: Flow<Int> = inventoryDao.observeInStockProductCount()
    val categoryProductCounts: Flow<List<CategoryProductCountRow>> = inventoryDao.observeCategoryProductCounts()
    val inStockCategoryProductCounts: Flow<List<CategoryProductCountRow>> = inventoryDao.observeInStockCategoryProductCounts()
    val latestRate: Flow<ExchangeRateEntity?> = exchangeRateDao.observeLatestRate()
    val rateHistory: Flow<List<ExchangeRateEntity>> = exchangeRateDao.observeRateHistory()
    val allPriceHistory: Flow<List<ProductPriceEntity>> = inventoryDao.observeAllPriceHistory()
    val allMovements: Flow<List<StockMovementEntity>> = inventoryDao.observeAllMovements()

    fun observeMovementsPaged(
        query: String,
        movementGroup: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L,
        limit: Int = 50
    ): Flow<List<StockMovementEntity>> = inventoryDao.observeMovementsPaged(
        query = query.trim(),
        movementGroup = movementGroup,
        startMillis = startMillis,
        endMillis = endMillis,
        limit = limit.coerceAtLeast(10)
    )

    fun observeMovementsFilteredCount(
        query: String,
        movementGroup: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L
    ): Flow<Int> = inventoryDao.observeMovementsFilteredCount(
        query = query.trim(),
        movementGroup = movementGroup,
        startMillis = startMillis,
        endMillis = endMillis
    )

    fun observeCategoriesPaged(query: String, limit: Int = 60): Flow<List<CategoryEntity>> =
        inventoryDao.observeCategoriesPaged(query.trim(), limit.coerceAtLeast(10))

    fun observeFilteredCategoriesCount(query: String): Flow<Int> =
        inventoryDao.observeFilteredCategoriesCount(query.trim())

    suspend fun searchCategoriesFtsOnce(rawQuery: String, limit: Int = 60): List<CategoryEntity> =
        withContext(Dispatchers.IO) {
            val matchQuery = com.example.data.local.FtsQueryBuilder.buildPrefixMatchQuery(rawQuery)
                ?: return@withContext inventoryDao.getCategoriesPagedOnce("", limit, 0)
            runCatching {
                val sql = androidx.sqlite.db.SimpleSQLiteQuery(
                    """
                    SELECT c.* FROM categories c
                    INNER JOIN categories_fts f ON f.categoryId = c.id
                    WHERE c.isDeleted = 0 AND categories_fts MATCH ?
                    ORDER BY c.sortOrder ASC, c.name ASC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf<Any>(matchQuery, limit)
                )
                inventoryDao.searchCategoriesByRawQuery(sql)
            }.getOrElse {
                inventoryDao.getCategoriesPagedOnce(rawQuery.trim(), limit, 0)
            }
        }

    suspend fun searchProductsFtsOnce(
        rawQuery: String,
        categoryId: String? = null,
        onlyInStock: Boolean = false,
        limit: Int = 50,
        offset: Int = 0
    ): List<ProductEntity> = withContext(Dispatchers.IO) {
        val matchQuery = com.example.data.local.FtsQueryBuilder.buildPrefixMatchQuery(rawQuery)
            ?: return@withContext getProductsPagedOnce("", categoryId, onlyInStock, limit = limit, offset = offset)
        runCatching {
            val sql = androidx.sqlite.db.SimpleSQLiteQuery(
                """
                SELECT p.* FROM products p
                INNER JOIN products_fts f ON f.productId = p.id
                WHERE p.isDeleted = 0
                  AND products_fts MATCH ?
                  AND (? IS NULL OR p.categoryId = ?)
                  AND (? = 0 OR p.quantity > 0.0)
                ORDER BY p.name ASC
                LIMIT ? OFFSET ?
                """.trimIndent(),
                arrayOf<Any?>(matchQuery, categoryId, categoryId, if (onlyInStock) 1 else 0, limit, offset)
            )
            inventoryDao.searchProductsByRawQuery(sql)
        }.getOrElse {
            getProductsPagedOnce(rawQuery.trim(), categoryId, onlyInStock, limit = limit, offset = offset)
        }
    }

    fun observeProductMovements(productId: String): Flow<List<StockMovementEntity>> =
        inventoryDao.observeMovementsForProduct(productId)

    fun observeProductsPaged(
        query: String,
        categoryId: String?,
        onlyInStock: Boolean,
        stockFilter: String = "ALL",
        stagnantCutoff: Long = 0L,
        limit: Int = 50,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): Flow<List<ProductEntity>> = inventoryDao.observeProductsPaged(
        query = query.trim(),
        categoryId = categoryId,
        onlyInStock = if (onlyInStock) 1 else 0,
        stockFilter = stockFilter,
        stagnantCutoff = stagnantCutoff,
        limit = limit,
        useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
        globalThreshold = globalThreshold.coerceAtLeast(0.0)
    )

    fun observeFilteredProductsCount(
        query: String,
        categoryId: String?,
        onlyInStock: Boolean,
        stockFilter: String = "ALL",
        stagnantCutoff: Long = 0L,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): Flow<Int> = inventoryDao.observeFilteredProductsCount(
        query = query.trim(),
        categoryId = categoryId,
        onlyInStock = if (onlyInStock) 1 else 0,
        stockFilter = stockFilter,
        stagnantCutoff = stagnantCutoff,
        useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
        globalThreshold = globalThreshold.coerceAtLeast(0.0)
    )

    suspend fun getProductsPagedOnce(
        query: String,
        categoryId: String? = null,
        onlyInStock: Boolean = false,
        stockFilter: String = "ALL",
        stagnantCutoff: Long = 0L,
        limit: Int = 50,
        offset: Int = 0,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): List<ProductEntity> = withContext(Dispatchers.IO) {
        inventoryDao.getProductsPagedOnce(
            query = query.trim(),
            categoryId = categoryId,
            onlyInStock = if (onlyInStock) 1 else 0,
            stockFilter = stockFilter,
            stagnantCutoff = stagnantCutoff,
            limit = limit,
            offset = offset,
            useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
            globalThreshold = globalThreshold.coerceAtLeast(0.0)
        )
    }

    suspend fun getProductsByIds(ids: List<String>): List<ProductEntity> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) emptyList()
        else ids.distinct().chunked(500).flatMap { inventoryDao.getProductsByIds(it) }
    }

    suspend fun getProductByBarcodeOrSku(code: String): ProductEntity? = withContext(Dispatchers.IO) {
        val clean = com.example.core.printing.QrCodeGenerator.extractLookupCode(code)
        if (clean.isEmpty()) null else inventoryDao.getProductByBarcodeOrSku(clean)
    }

    suspend fun findExistingProductForPurchase(
        nameOrQuery: String,
        barcode: String? = null
    ): ProductEntity? = withContext(Dispatchers.IO) {
        val cleanBc = barcode
            ?.let { com.example.core.printing.QrCodeGenerator.extractLookupCode(it) }
            ?.takeIf { it.isNotBlank() }
        if (cleanBc != null) {
            inventoryDao.getProductByBarcodeOrSku(cleanBc)?.let { return@withContext it }
        }
        val cleanName = com.example.core.printing.QrCodeGenerator.extractLookupCode(nameOrQuery)
        if (cleanName.isEmpty()) return@withContext null
        // Check exact internalCode/barcode match if the user scanned or typed a code into search
        inventoryDao.getProductByBarcodeOrSku(cleanName)?.let { return@withContext it }
        val normalizedTarget = SpreadsheetEngine.normalizeArabicNameKey(cleanName)
        val candidates = inventoryDao.getProductsPagedOnce(
            query = cleanName,
            categoryId = null,
            onlyInStock = 0,
            stockFilter = "ALL",
            stagnantCutoff = 0L,
            limit = 40,
            offset = 0
        )
        candidates.firstOrNull {
            SpreadsheetEngine.normalizeArabicNameKey(it.name) == normalizedTarget
        } ?: run {
            if (normalizedTarget.isEmpty()) null
            else inventoryDao.getProductsOnce().firstOrNull {
                SpreadsheetEngine.normalizeArabicNameKey(it.name) == normalizedTarget
            }
        }
    }

    fun observeInventorySummaryStats(
        rate: Double,
        stagnantCutoff: Long,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): Flow<InventorySummaryStatsRow> =
        inventoryDao.observeInventorySummaryStats(
            rate = rate.coerceAtLeast(1.0),
            stagnantCutoff = stagnantCutoff,
            useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
            globalThreshold = globalThreshold.coerceAtLeast(0.0)
        )

    suspend fun getInventorySummaryStatsOnce(
        rate: Double,
        stagnantCutoff: Long,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): InventorySummaryStatsRow =
        withContext(Dispatchers.IO) {
            inventoryDao.getInventorySummaryStatsOnce(
                rate = rate.coerceAtLeast(1.0),
                stagnantCutoff = stagnantCutoff,
                useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
                globalThreshold = globalThreshold.coerceAtLeast(0.0)
            )
        }

    fun observeOutOfStockPreview(limit: Int = 20): Flow<List<ProductEntity>> =
        inventoryDao.observeOutOfStockPreview(limit)

    fun observeLowStockPreview(
        limit: Int = 20,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): Flow<List<ProductEntity>> =
        inventoryDao.observeLowStockPreview(
            limit = limit,
            useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
            globalThreshold = globalThreshold.coerceAtLeast(0.0)
        )

    fun observeStagnantPreview(stagnantCutoff: Long, limit: Int = 20): Flow<List<ProductEntity>> =
        inventoryDao.observeStagnantPreview(stagnantCutoff, limit)

    suspend fun getOutOfStockPreviewOnce(limit: Int = 5): List<ProductEntity> =
        withContext(Dispatchers.IO) { inventoryDao.getOutOfStockPreviewOnce(limit) }

    suspend fun getLowStockPreviewOnce(
        limit: Int = 5,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): List<ProductEntity> =
        withContext(Dispatchers.IO) {
            inventoryDao.getLowStockPreviewOnce(
                limit = limit,
                useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
                globalThreshold = globalThreshold.coerceAtLeast(0.0)
            )
        }

    suspend fun getStagnantPreviewOnce(stagnantCutoff: Long, limit: Int = 5): List<ProductEntity> =
        withContext(Dispatchers.IO) { inventoryDao.getStagnantPreviewOnce(stagnantCutoff, limit) }

    suspend fun getAllReorderProductsOnce(
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): List<ProductEntity> =
        withContext(Dispatchers.IO) {
            inventoryDao.getAllReorderProductsOnce(
                useGlobalThreshold = if (useGlobalThreshold) 1 else 0,
                globalThreshold = globalThreshold.coerceAtLeast(0.0)
            )
        }

    suspend fun applyLowStockThresholdToAllProducts(
        threshold: Double,
        userId: String,
        userName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safe = threshold.coerceAtLeast(0.0)
            db.withTransaction {
                inventoryDao.updateAllProductsMinAlertQuantity(safe)
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "UPDATE_LOW_STOCK_THRESHOLD",
                        entityType = "products",
                        entityId = "ALL",
                        details = "تحديث حد التنبيه لجميع الأصناف إلى $safe",
                        createdBy = userId
                    )
                )
            }
        }
    }

    suspend fun getProductsChunk(limit: Int, offset: Int): List<ProductEntity> =
        withContext(Dispatchers.IO) { inventoryDao.getProductsChunk(limit, offset) }

    fun observeInventoryValueByCategory(rate: Double): Flow<List<CategoryValuationRow>> =
        inventoryDao.observeInventoryValueByCategory(rate.coerceAtLeast(1.0))

    suspend fun getTopInventoryValueProductsOnce(rate: Double, limit: Int = 60): List<ProductEntity> =
        withContext(Dispatchers.IO) { inventoryDao.getTopInventoryValueProductsOnce(rate.coerceAtLeast(1.0), limit) }

    suspend fun getCurrentRateOrDefault(): Double {
        val today = NumberFormatter.todayDateKey()
        return exchangeRateDao.getRateForDate(today)?.usdToSypRate
            ?: exchangeRateDao.getLatestRate()?.usdToSypRate
            ?: 13500.0
    }

    suspend fun isTodayRateSet(): Boolean {
        val today = NumberFormatter.todayDateKey()
        return exchangeRateDao.getRateForDate(today) != null
    }

    suspend fun saveDailyExchangeRate(
        usdToSypRate: Double,
        note: String?,
        userId: String,
        userName: String,
        dateKey: String = NumberFormatter.todayDateKey()
    ): Result<ExchangeRateEntity> = withContext(Dispatchers.IO) {
        runCatching {
            require(usdToSypRate.isFinite() && usdToSypRate > 0.0) { "سعر الصرف يجب أن يكون أكبر من صفر" }
            val now = System.currentTimeMillis()
            val todayKey = NumberFormatter.todayDateKey(now)
            val cleanNote = note?.trim()?.takeIf { it.isNotBlank() }

            db.withTransaction {
                val existingForDate = exchangeRateDao.getRateForDate(dateKey)
                val entry = if (existingForDate != null) {
                    existingForDate.copy(
                        usdToSypRate = usdToSypRate,
                        note = cleanNote ?: existingForDate.note,
                        updatedAt = now
                    )
                } else {
                    ExchangeRateEntity(
                        dateKey = dateKey,
                        usdToSypRate = usdToSypRate,
                        note = cleanNote,
                        createdAt = now,
                        updatedAt = now,
                        createdBy = userId
                    )
                }
                exchangeRateDao.insertRate(entry)

                // Batch snapshot today's active product prices without N+1 queries (scales to 50,000+ items)
                if (dateKey == todayKey) {
                    val latestByProduct = inventoryDao.getLatestPriceHistoriesPerProductOnce()
                        .associateBy { it.productId }
                    val chunkSize = 2000
                    var offset = 0
                    val priceSnapshots = ArrayList<ProductPriceEntity>(2000)
                    while (true) {
                        val productChunk = inventoryDao.getProductsChunk(chunkSize, offset)
                        if (productChunk.isEmpty()) break
                        for (product in productChunk) {
                            val latestHist = latestByProduct[product.id]
                            val sameDaySameRate = latestHist != null &&
                                NumberFormatter.todayDateKey(latestHist.createdAt) == todayKey &&
                                abs(latestHist.exchangeRateAtChange - usdToSypRate) < 0.01 &&
                                abs(latestHist.retailPrice - product.retailPrice) < 0.0001
                            if (!sameDaySameRate) {
                                priceSnapshots.add(
                                    ProductPriceEntity(
                                        productId = product.id,
                                        purchasePrice = product.purchasePrice,
                                        purchaseCurrency = product.purchaseCurrency,
                                        wholesalePrice = product.wholesalePrice,
                                        wholesaleCurrency = product.wholesaleCurrency,
                                        retailPrice = product.retailPrice,
                                        retailCurrency = product.retailCurrency,
                                        exchangeRateAtChange = usdToSypRate,
                                        reason = "اعتماد سعر صرف اليوم ($dateKey)",
                                        createdAt = now,
                                        updatedAt = now,
                                        createdBy = userId
                                    )
                                )
                            }
                        }
                        if (priceSnapshots.size >= 500) {
                            priceSnapshots.chunked(500).forEach { inventoryDao.insertPriceHistories(it) }
                            priceSnapshots.clear()
                        }
                        if (productChunk.size < chunkSize) break
                        offset += productChunk.size
                    }
                    if (priceSnapshots.isNotEmpty()) {
                        priceSnapshots.chunked(500).forEach { inventoryDao.insertPriceHistories(it) }
                    }
                }

                val previousRate = existingForDate?.usdToSypRate ?: exchangeRateDao.getLatestRate()?.usdToSypRate
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "UPDATE_EXCHANGE_RATE",
                        entityType = "exchange_rates",
                        entityId = entry.id,
                        details = "اعتماد سعر صرف يوم $dateKey: $usdToSypRate ل.س",
                        referenceCode = dateKey,
                        oldValue = previousRate?.let { "${NumberFormatter.formatNumber(it, 0)} ل.س" },
                        newValue = "${NumberFormatter.formatNumber(usdToSypRate, 0)} ل.س",
                        severity = "WARNING",
                        createdBy = userId
                    )
                )
                entry
            }
        }
    }

    suspend fun addCategory(
        name: String,
        colorHex: String,
        userId: String
    ): Result<CategoryEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم التصنيف" }
        val existing = inventoryDao.getCategoriesOnce()
        val cat = CategoryEntity(
            name = name.trim(),
            colorHex = colorHex,
            sortOrder = existing.size + 1,
            createdBy = userId
        )
        inventoryDao.insertCategory(cat)
        cat
    }

    suspend fun saveProduct(
        product: ProductEntity,
        userId: String,
        userName: String,
        isNew: Boolean
    ): Result<ProductEntity> = runCatching {
        require(product.name.isNotBlank()) { "يرجى إدخال اسم الصنف" }
        require(
            product.purchasePrice.isFinite() && product.purchasePrice >= 0.0 &&
                product.wholesalePrice.isFinite() && product.wholesalePrice >= 0.0 &&
                product.retailPrice.isFinite() && product.retailPrice >= 0.0 &&
                product.quantity.isFinite() && product.quantity >= 0.0 &&
                product.minAlertQuantity.isFinite() && product.minAlertQuantity >= 0.0 &&
                product.unitsPerWholesale.isFinite() && product.unitsPerWholesale >= 1.0
        ) { "قيم الأسعار أو الكميات المدخلة غير صالحة" }
        val rate = getCurrentRateOrDefault()
        val now = System.currentTimeMillis()
        val cleanSku = product.sku.ifBlank { "MAMO-${now.toString().takeLast(6)}" }
        val target = db.withTransaction {
            val previous = if (isNew) null else inventoryDao.getProductById(product.id)
            val resolvedInternalCode = if (!isNew && previous != null && previous.internalCode.isNotBlank()) {
                previous.internalCode
            } else {
                val used = inventoryDao.getAllInternalCodesOnce().toMutableSet()
                val req = product.internalCode.trim()
                val isAutoDefault = req.matches(Regex("^MM-[0-9A-F]{10}$"))
                if (req.isNotBlank() && !isAutoDefault && used.add(req)) req else nextUniqueInternalCode(used)
            }
            val savedTarget = product.copy(
                sku = cleanSku,
                internalCode = resolvedInternalCode,
                updatedAt = now,
                createdBy = if (isNew) userId else product.createdBy
            )

            if (isNew) {
                inventoryDao.insertProduct(savedTarget)
                if (savedTarget.quantity > 0.0) {
                    val costUsd = CurrencyConverter.toUsd(
                        savedTarget.purchasePrice,
                        CurrencyCode.fromCode(savedTarget.purchaseCurrency),
                        rate
                    )
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = savedTarget.id,
                            productName = savedTarget.name,
                            movementType = "INITIAL",
                            quantityDelta = savedTarget.quantity,
                            quantityBefore = 0.0,
                            quantityAfter = savedTarget.quantity,
                            unitCostUsd = costUsd,
                            note = "رصيد افتتاحي عند الإضافة",
                            userId = userId,
                            userName = userName,
                            createdBy = userId
                        )
                    )
                }
            } else {
                inventoryDao.updateProduct(savedTarget)
                if (previous != null && abs(previous.quantity - savedTarget.quantity) > 0.0001) {
                    val costUsd = CurrencyConverter.toUsd(
                        savedTarget.purchasePrice,
                        CurrencyCode.fromCode(savedTarget.purchaseCurrency),
                        rate
                    )
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = savedTarget.id,
                            productName = savedTarget.name,
                            movementType = "STOCKTAKE_ADJUST",
                            quantityDelta = savedTarget.quantity - previous.quantity,
                            quantityBefore = previous.quantity,
                            quantityAfter = savedTarget.quantity,
                            unitCostUsd = costUsd,
                            note = "تعديل كمية من بطاقة الصنف",
                            userId = userId,
                            userName = userName,
                            createdBy = userId
                        )
                    )
                }
            }

            if (isNew || previous?.retailPrice != savedTarget.retailPrice || previous.purchasePrice != savedTarget.purchasePrice) {
                inventoryDao.insertPriceHistory(
                    ProductPriceEntity(
                        productId = savedTarget.id,
                        purchasePrice = savedTarget.purchasePrice,
                        purchaseCurrency = savedTarget.purchaseCurrency,
                        wholesalePrice = savedTarget.wholesalePrice,
                        wholesaleCurrency = savedTarget.wholesaleCurrency,
                        retailPrice = savedTarget.retailPrice,
                        retailCurrency = savedTarget.retailCurrency,
                        exchangeRateAtChange = rate,
                        reason = if (isNew) "تسعير أولي" else "تعديل سعر",
                        createdBy = userId
                    )
                )
            }

            if (savedTarget.quantity <= savedTarget.minAlertQuantity) {
                systemDao.insertNotification(
                    NotificationEntity(
                        title = if (savedTarget.quantity <= 0.0) "نفد الصنف: ${savedTarget.name}" else "قرب نفاد: ${savedTarget.name}",
                        message = "الكمية الحالية: ${savedTarget.quantity} ${savedTarget.retailUnit} (حد الطلب: ${savedTarget.minAlertQuantity})",
                        type = "LOW_STOCK",
                        referenceId = savedTarget.id,
                        createdBy = userId
                    )
                )
            }

            val oldDiff = if (previous == null) null else
                "شراء ${previous.purchasePrice} | مفرق ${previous.retailPrice} | كمية ${previous.quantity}"
            val newDiff = "شراء ${savedTarget.purchasePrice} | مفرق ${savedTarget.retailPrice} | كمية ${savedTarget.quantity}"
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = if (isNew) "CREATE_PRODUCT" else "UPDATE_PRODUCT",
                    entityType = "products",
                    entityId = savedTarget.id,
                    details = "${if (isNew) "إضافة" else "تعديل"} الصنف: ${savedTarget.name} [${savedTarget.internalCode}]",
                    referenceCode = savedTarget.internalCode,
                    oldValue = oldDiff,
                    newValue = newDiff,
                    severity = if (!isNew && previous != null && (previous.retailPrice != savedTarget.retailPrice || previous.purchasePrice != savedTarget.purchasePrice)) "WARNING" else "INFO",
                    createdBy = userId
                )
            )
            savedTarget
        }
        if (target.quantity <= target.minAlertQuantity) {
            localAlertNotifier.notifyImmediateLowStock(
                listOf(
                    LowStockAlertItem(
                        productId = target.id,
                        productName = target.name,
                        remainingQty = target.quantity,
                        minAlertQuantity = target.minAlertQuantity,
                        unitName = target.retailUnit
                    )
                )
            )
        }
        target
    }

    suspend fun insertBulkProducts(
        products: List<ProductEntity>,
        userId: String,
        userName: String
    ): Result<Int> = runCatching {
        require(products.isNotEmpty()) { "لا توجد أصناف صالحة للإضافة" }
        require(
            products.all { p ->
                p.purchasePrice.isFinite() && p.purchasePrice >= 0.0 &&
                    p.wholesalePrice.isFinite() && p.wholesalePrice >= 0.0 &&
                    p.retailPrice.isFinite() && p.retailPrice >= 0.0 &&
                    p.quantity.isFinite() && p.quantity >= 0.0 &&
                    p.minAlertQuantity.isFinite() && p.minAlertQuantity >= 0.0 &&
                    p.unitsPerWholesale.isFinite() && p.unitsPerWholesale >= 1.0
            }
        ) { "تحتوي قائمة الأصناف على قيم رقمية غير صالحة" }
        val rate = getCurrentRateOrDefault()
        db.withTransaction {
            val usedCodes = inventoryDao.getAllInternalCodesOnce().toMutableSet()
            val normalizedProducts = products.map { p ->
                val req = p.internalCode.trim()
                val code = if (req.isNotEmpty() && usedCodes.add(req)) req else nextUniqueInternalCode(usedCodes)
                p.copy(internalCode = code)
            }
            normalizedProducts.chunked(500).forEach { chunk ->
                inventoryDao.insertProducts(chunk)
            }
            val movements = normalizedProducts.mapNotNull { p ->
                if (p.quantity > 0.0) {
                    val costUsd = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                    StockMovementEntity(
                        productId = p.id,
                        productName = p.name,
                        movementType = "INITIAL",
                        quantityDelta = p.quantity,
                        quantityBefore = 0.0,
                        quantityAfter = p.quantity,
                        unitCostUsd = costUsd,
                        note = "إضافة جماعية / استيراد",
                        userId = userId,
                        userName = userName,
                        createdBy = userId
                    )
                } else null
            }
            movements.chunked(500).forEach { chunk ->
                inventoryDao.insertMovements(chunk)
            }
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "BULK_IMPORT_PRODUCTS",
                    entityType = "products",
                    entityId = null,
                    details = "إضافة/استيراد ${normalizedProducts.size} صنف إلى المخزون",
                    newValue = "${normalizedProducts.size} صنف",
                    createdBy = userId
                )
            )
        }
        products.size
    }

    /**
     * Analyzes spreadsheet rows against current SQLite inventory & intra-file duplicates without blocking UI.
     */
    suspend fun analyzeBulkImportTable(
        table: RawSpreadsheetTable,
        columnMapping: Map<BulkImportField, Int?>,
        defaultCurrency: CurrencyCode = CurrencyCode.USD
    ): List<AnalyzedImportRow> = withContext(Dispatchers.Default) {
        val existingCategories = inventoryDao.getCategoriesOnce()
        val existingProducts = inventoryDao.getProductsOnce()

        val catNameByNormalized = existingCategories.associateBy {
            SpreadsheetEngine.normalizeArabicNameKey(it.name)
        }

        val dbBySku = HashMap<String, ProductEntity>(existingProducts.size * 2)
        val dbByBarcode = HashMap<String, ProductEntity>(existingProducts.size * 2)
        val dbByNormName = HashMap<String, ProductEntity>(existingProducts.size * 2)
        for (p in existingProducts) {
            val skuKey = p.sku.trim().uppercase(Locale.ROOT)
            if (skuKey.isNotEmpty()) dbBySku[skuKey] = p
            val bcKey = p.barcode?.trim()?.uppercase(Locale.ROOT).orEmpty()
            if (bcKey.isNotEmpty()) dbByBarcode[bcKey] = p
            val nameKey = SpreadsheetEngine.normalizeArabicNameKey(p.name)
            if (nameKey.isNotEmpty()) dbByNormName[nameKey] = p
        }

        val seenSkusInFile = HashMap<String, String>(table.rows.size)
        val seenBarcodesInFile = HashMap<String, String>(table.rows.size)
        val seenNamesInFile = HashMap<String, String>(table.rows.size)

        fun cell(row: List<String>, field: BulkImportField): String {
            val idx = columnMapping[field] ?: return ""
            return row.getOrNull(idx)?.trim().orEmpty()
        }

        table.rows.mapIndexed { idx, rowCells ->
            val excelRowNumber = idx + 2
            val errors = ArrayList<String>(4)

            val rawName = cell(rowCells, BulkImportField.NAME)
            if (rawName.isBlank()) {
                errors.add("اسم الصنف مطلوب")
            }

            val rawSku = cell(rowCells, BulkImportField.SKU)
            val rawBarcode = cell(rowCells, BulkImportField.BARCODE).takeIf { it.isNotBlank() }
            val rawCat = cell(rowCells, BulkImportField.CATEGORY)
            val rawUnit = cell(rowCells, BulkImportField.UNIT)
            val rawQty = cell(rowCells, BulkImportField.QUANTITY)
            val rawPurchase = cell(rowCells, BulkImportField.PURCHASE_PRICE)
            val rawRetail = cell(rowCells, BulkImportField.RETAIL_PRICE)
            val rawWholesale = cell(rowCells, BulkImportField.WHOLESALE_PRICE)
            val rawMinStock = cell(rowCells, BulkImportField.MIN_STOCK)
            val rawSupplier = cell(rowCells, BulkImportField.SUPPLIER).takeIf { it.isNotBlank() }
            val rawNotes = cell(rowCells, BulkImportField.NOTES).takeIf { it.isNotBlank() }
            val rawCurr = cell(rowCells, BulkImportField.CURRENCY)

            // Resolve category against ELE/SAN/BLD/GEN or existing category names
            val catSpec = SpreadsheetEngine.resolveHardwareCategorySpec(rawCat)
            val existingCustomCat = if (rawCat.isNotBlank()) {
                catNameByNormalized[SpreadsheetEngine.normalizeArabicNameKey(rawCat)]
            } else null

            val resolvedCatCode: String
            val resolvedCatDisplay: String
            if (catSpec != null) {
                resolvedCatCode = catSpec.code
                resolvedCatDisplay = "${catSpec.code} - ${catSpec.shortArabicName}"
            } else if (existingCustomCat != null) {
                resolvedCatCode = existingCustomCat.id
                resolvedCatDisplay = existingCustomCat.name
            } else {
                resolvedCatCode = HardwareCategorySpec.GEN.code
                resolvedCatDisplay = rawCat
                errors.add("تصنيف غير معروف «$rawCat» (المدعوم: ELE كهربائية، SAN صحية، BLD بناء، GEN عامة)")
            }

            // Resolve unit (preset retail/wholesale units or custom unit up to 32 chars)
            val normalizedUnit = SpreadsheetEngine.normalizeProductUnit(rawUnit)
            val finalUnit = if (normalizedUnit != null) {
                normalizedUnit
            } else {
                errors.add("اسم الوحدة طويل جداً «$rawUnit» (الحد الأقصى 32 حرفاً)")
                rawUnit.take(32)
            }

            // Numeric fields validation
            val parsedQty = if (rawQty.isBlank()) 0.0 else SpreadsheetEngine.parseNumberOrNull(rawQty)
            if (parsedQty == null || parsedQty < 0.0) {
                errors.add("الكمية غير صالحة «$rawQty»")
            }

            val parsedPurchase = if (rawPurchase.isBlank()) 0.0 else SpreadsheetEngine.parseNumberOrNull(rawPurchase)
            if (parsedPurchase == null || parsedPurchase < 0.0) {
                errors.add("سعر الشراء غير صالح «$rawPurchase»")
            }

            val parsedWholesale = if (rawWholesale.isBlank()) null else SpreadsheetEngine.parseNumberOrNull(rawWholesale)
            if (rawWholesale.isNotBlank() && (parsedWholesale == null || parsedWholesale < 0.0)) {
                errors.add("سعر البيع جملة غير صالح «$rawWholesale»")
            }

            val parsedRetail = if (rawRetail.isBlank()) null else SpreadsheetEngine.parseNumberOrNull(rawRetail)
            if (rawRetail.isNotBlank() && (parsedRetail == null || parsedRetail < 0.0)) {
                errors.add("سعر البيع مفرق غير صالح «$rawRetail»")
            }

            val parsedMinStock = if (rawMinStock.isBlank()) 5.0 else SpreadsheetEngine.parseNumberOrNull(rawMinStock)
            if (parsedMinStock == null || parsedMinStock < 0.0) {
                errors.add("الحد الأدنى للمخزون غير صالح «$rawMinStock»")
            }

            val rowCurrency = if (rawCurr.isBlank()) null else {
                SpreadsheetEngine.parseCurrencyOrNull(rawCurr).also {
                    if (it == null) errors.add("العملة غير مدعومة «$rawCurr» (المسموح: USD أو SYP)")
                }
            }

            val safePurchase = (parsedPurchase ?: 0.0).coerceAtLeast(0.0)
            val safeWholesale = (parsedWholesale ?: safePurchase).coerceAtLeast(0.0)
            val safeRetail = (parsedRetail ?: parsedWholesale ?: safePurchase).coerceAtLeast(0.0)
            val safeQty = (parsedQty ?: 0.0).coerceAtLeast(0.0)
            val safeMin = (parsedMinStock ?: 5.0).coerceAtLeast(0.0)

            // Duplicate check (DB first, then intra-file; SKU -> Barcode -> Normalized Arabic Name)
            var dupReason = DuplicateMatchReason.NONE
            var matchedProd: ProductEntity? = null
            var intraFileMatchName: String? = null

            val skuKey = rawSku.trim().uppercase(Locale.ROOT)
            val bcKey = rawBarcode?.trim()?.uppercase(Locale.ROOT).orEmpty()
            val normName = SpreadsheetEngine.normalizeArabicNameKey(rawName)

            if (skuKey.isNotEmpty()) {
                val dbHit = dbBySku[skuKey]
                if (dbHit != null) {
                    dupReason = DuplicateMatchReason.SKU
                    matchedProd = dbHit
                } else if (seenSkusInFile.containsKey(skuKey)) {
                    dupReason = DuplicateMatchReason.INTRA_FILE
                    intraFileMatchName = seenSkusInFile[skuKey]
                }
            }
            if (dupReason == DuplicateMatchReason.NONE && bcKey.isNotEmpty()) {
                val dbHit = dbByBarcode[bcKey]
                if (dbHit != null) {
                    dupReason = DuplicateMatchReason.BARCODE
                    matchedProd = dbHit
                } else if (seenBarcodesInFile.containsKey(bcKey)) {
                    dupReason = DuplicateMatchReason.INTRA_FILE
                    intraFileMatchName = seenBarcodesInFile[bcKey]
                }
            }
            if (dupReason == DuplicateMatchReason.NONE && normName.isNotEmpty()) {
                val dbHit = dbByNormName[normName]
                if (dbHit != null) {
                    dupReason = DuplicateMatchReason.SIMILAR_ARABIC_NAME
                    matchedProd = dbHit
                } else if (seenNamesInFile.containsKey(normName)) {
                    dupReason = DuplicateMatchReason.INTRA_FILE
                    intraFileMatchName = seenNamesInFile[normName]
                }
            }

            if (errors.isEmpty() && dupReason == DuplicateMatchReason.NONE) {
                if (skuKey.isNotEmpty()) seenSkusInFile[skuKey] = rawName
                if (bcKey.isNotEmpty()) seenBarcodesInFile[bcKey] = rawName
                if (normName.isNotEmpty()) seenNamesInFile[normName] = rawName
            }

            val status = when {
                errors.isNotEmpty() -> ImportRowStatus.ERROR
                dupReason != DuplicateMatchReason.NONE -> ImportRowStatus.DUPLICATE
                else -> ImportRowStatus.VALID
            }

            AnalyzedImportRow(
                rowNumber = excelRowNumber,
                rawCells = rowCells,
                sku = rawSku,
                name = rawName.trim(),
                categoryInput = rawCat,
                categoryCode = resolvedCatCode,
                categoryNameDisplay = resolvedCatDisplay,
                unit = finalUnit,
                quantity = safeQty,
                purchasePrice = safePurchase,
                retailPrice = safeRetail,
                wholesalePrice = safeWholesale,
                minAlertQuantity = safeMin,
                barcode = rawBarcode,
                supplierName = rawSupplier,
                notes = rawNotes,
                rowCurrency = rowCurrency ?: defaultCurrency,
                status = status,
                duplicateReason = dupReason,
                matchedProductId = matchedProd?.id,
                matchedProductName = matchedProd?.name ?: intraFileMatchName,
                errorReasons = errors
            )
        }
    }

    /**
     * Executes high-scale bulk import atomically inside a SQLite transaction after taking an automatic safety backup.
     * Supports 1,000 - 5,000+ items via chunked batches and preloaded O(1) lookup maps.
     */
    suspend fun executeBulkImport(
        analyzedRows: List<AnalyzedImportRow>,
        importMode: BulkImportMode,
        defaultDuplicateAction: DuplicateHandlingAction,
        approveQuantityUpdateOnPriceUpdate: Boolean,
        defaultCurrency: CurrencyCode,
        userId: String,
        userName: String,
        preImportSafetyBackup: suspend () -> Result<BackupLogEntity>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
        onAfterCommitCloudSync: () -> Unit = {}
    ): Result<BulkImportExecutionReport> = withContext(Dispatchers.IO) {
        runCatching {
            val actionableRows = analyzedRows.filter { it.status != ImportRowStatus.ERROR }
            val errorRows = analyzedRows.filter { it.status == ImportRowStatus.ERROR }
            require(analyzedRows.isNotEmpty()) { "الملف لا يحتوي على صفوف للاستيراد" }

            // Mandatory Step 1: Automatic Safety Backup before any SQLite mutation
            val backupLog = preImportSafetyBackup().getOrThrow()

            val exchangeRate = getCurrentRateOrDefault()
            val now = System.currentTimeMillis()
            val totalRows = analyzedRows.size

            var addedCount = 0
            var updatedCount = 0
            var skippedCount = 0
            var archivedOldCount = 0
            var autoCreatedSuppliersCount = 0

            db.withTransaction {
                // Ensure the 4 standard hardware categories exist without duplicating already seeded ones
                val existingCats = inventoryDao.getCategoriesOnce().toMutableList()
                val catIdBySpecCode = HashMap<String, String>(8)
                val catByNormalizedName = HashMap<String, CategoryEntity>(16)

                for (c in existingCats) {
                    val norm = SpreadsheetEngine.normalizeArabicNameKey(c.name)
                    catByNormalizedName[norm] = c
                    SpreadsheetEngine.resolveHardwareCategorySpec(c.name)?.let { spec ->
                        if (!catIdBySpecCode.containsKey(spec.code)) {
                            catIdBySpecCode[spec.code] = c.id
                        }
                    }
                }
                val missingSpecs = HardwareCategorySpec.entries.filter { !catIdBySpecCode.containsKey(it.code) }
                if (missingSpecs.isNotEmpty()) {
                    val newCats = missingSpecs.mapIndexed { i, spec ->
                        CategoryEntity(
                            name = spec.defaultArabicName,
                            iconKey = spec.iconKey,
                            colorHex = spec.colorHex,
                            sortOrder = existingCats.size + i + 1,
                            createdAt = now,
                            updatedAt = now,
                            createdBy = userId
                        )
                    }
                    inventoryDao.insertCategories(newCats)
                    missingSpecs.zip(newCats).forEach { (spec, cat) ->
                        catIdBySpecCode[spec.code] = cat.id
                        catByNormalizedName[SpreadsheetEngine.normalizeArabicNameKey(cat.name)] = cat
                    }
                }

                fun resolveCategoryId(row: AnalyzedImportRow): String {
                    catIdBySpecCode[row.categoryCode]?.let { return it }
                    catByNormalizedName[SpreadsheetEngine.normalizeArabicNameKey(row.categoryInput)]?.let { return it.id }
                    return catIdBySpecCode[HardwareCategorySpec.GEN.code] ?: existingCats.first().id
                }

                // Preload suppliers for O(1) lookup + auto-creation
                val partyDao = db.partyDao()
                val supplierByNormName = HashMap<String, SupplierEntity>(128)
                for (s in partyDao.getSuppliersOnce()) {
                    val k = SpreadsheetEngine.normalizeArabicNameKey(s.name)
                    if (k.isNotEmpty()) supplierByNormName[k] = s
                }
                val newSuppliersToInsert = ArrayList<SupplierEntity>(64)

                fun resolveOrCreateSupplierId(rawName: String?): String? {
                    val clean = rawName?.trim()?.takeIf { it.isNotBlank() } ?: return null
                    val key = SpreadsheetEngine.normalizeArabicNameKey(clean)
                    val existing = supplierByNormName[key]
                    if (existing != null) return existing.id
                    val created = SupplierEntity(
                        name = clean,
                        createdAt = now,
                        updatedAt = now,
                        createdBy = userId
                    )
                    supplierByNormName[key] = created
                    newSuppliersToInsert.add(created)
                    autoCreatedSuppliersCount++
                    return created.id
                }

                // Preload products or archive old catalog on FULL_REPLACE
                val existingProducts = inventoryDao.getProductsOnce()
                val productById = LinkedHashMap<String, ProductEntity>(existingProducts.size + actionableRows.size)
                val productBySku = HashMap<String, ProductEntity>(existingProducts.size * 2)
                val productByBarcode = HashMap<String, ProductEntity>(existingProducts.size * 2)
                val productByNormName = HashMap<String, ProductEntity>(existingProducts.size * 2)

                if (importMode == BulkImportMode.FULL_REPLACE) {
                    if (existingProducts.isNotEmpty()) {
                        inventoryDao.softDeleteAllProducts(now)
                        archivedOldCount = existingProducts.size
                    }
                } else {
                    for (p in existingProducts) {
                        productById[p.id] = p
                        val sk = p.sku.trim().uppercase(Locale.ROOT)
                        if (sk.isNotEmpty()) productBySku[sk] = p
                        val bc = p.barcode?.trim()?.uppercase(Locale.ROOT).orEmpty()
                        if (bc.isNotEmpty()) productByBarcode[bc] = p
                        val nk = SpreadsheetEngine.normalizeArabicNameKey(p.name)
                        if (nk.isNotEmpty()) productByNormName[nk] = p
                    }
                }

                val usedInternalCodes = inventoryDao.getAllInternalCodesOnce().toMutableSet()
                val productsToInsert = LinkedHashMap<String, ProductEntity>(actionableRows.size)
                val productsToUpdate = LinkedHashMap<String, ProductEntity>(actionableRows.size)
                val priceHistoriesToInsert = ArrayList<ProductPriceEntity>(actionableRows.size)
                val movementsToInsert = ArrayList<StockMovementEntity>(actionableRows.size)

                fun findExistingInMemory(row: AnalyzedImportRow): ProductEntity? {
                    if (importMode == BulkImportMode.FULL_REPLACE) {
                        // Match only intra-file queued entries
                        val sk = row.sku.trim().uppercase(Locale.ROOT)
                        if (sk.isNotEmpty()) productBySku[sk]?.let { return it }
                        val bc = row.barcode?.trim()?.uppercase(Locale.ROOT).orEmpty()
                        if (bc.isNotEmpty()) productByBarcode[bc]?.let { return it }
                        val nk = SpreadsheetEngine.normalizeArabicNameKey(row.name)
                        if (nk.isNotEmpty()) productByNormName[nk]?.let { return it }
                        return null
                    }
                    row.matchedProductId?.let { id -> productById[id]?.let { return it } }
                    val sk = row.sku.trim().uppercase(Locale.ROOT)
                    if (sk.isNotEmpty()) productBySku[sk]?.let { return it }
                    val bc = row.barcode?.trim()?.uppercase(Locale.ROOT).orEmpty()
                    if (bc.isNotEmpty()) productByBarcode[bc]?.let { return it }
                    val nk = SpreadsheetEngine.normalizeArabicNameKey(row.name)
                    if (nk.isNotEmpty()) productByNormName[nk]?.let { return it }
                    return null
                }

                fun indexProductInMemory(p: ProductEntity) {
                    productById[p.id] = p
                    val sk = p.sku.trim().uppercase(Locale.ROOT)
                    if (sk.isNotEmpty()) productBySku[sk] = p
                    val bc = p.barcode?.trim()?.uppercase(Locale.ROOT).orEmpty()
                    if (bc.isNotEmpty()) productByBarcode[bc] = p
                    val nk = SpreadsheetEngine.normalizeArabicNameKey(p.name)
                    if (nk.isNotEmpty()) productByNormName[nk] = p
                }

                actionableRows.forEachIndexed { idx, row ->
                    val currCode = (row.rowCurrency ?: defaultCurrency).code
                    val catId = resolveCategoryId(row)
                    val supplierId = resolveOrCreateSupplierId(row.supplierName)
                    val matched = findExistingInMemory(row)

                    if (matched == null) {
                        if (importMode == BulkImportMode.UPDATE_EXISTING) {
                            skippedCount++
                        } else {
                            val generatedSku = row.sku.ifBlank {
                                "${row.categoryCode}-${(now % 100000L)}-${row.rowNumber}"
                            }
                            val entity = ProductEntity(
                                id = UUID.randomUUID().toString(),
                                name = row.name,
                                sku = generatedSku,
                                barcode = row.barcode,
                                internalCode = nextUniqueInternalCode(usedInternalCodes),
                                categoryId = catId,
                                retailUnit = row.unit,
                                wholesaleUnit = if (row.unit == "قطعة") "كرتون" else row.unit,
                                purchasePrice = row.purchasePrice,
                                purchaseCurrency = currCode,
                                wholesalePrice = row.wholesalePrice,
                                wholesaleCurrency = currCode,
                                retailPrice = row.retailPrice,
                                retailCurrency = currCode,
                                quantity = row.quantity,
                                minAlertQuantity = row.minAlertQuantity,
                                defaultSupplierId = supplierId,
                                notes = row.notes,
                                createdAt = now,
                                updatedAt = now,
                                createdBy = userId
                            )
                            indexProductInMemory(entity)
                            productsToInsert[entity.id] = entity
                            addedCount++

                            priceHistoriesToInsert.add(
                                ProductPriceEntity(
                                    productId = entity.id,
                                    purchasePrice = entity.purchasePrice,
                                    purchaseCurrency = entity.purchaseCurrency,
                                    wholesalePrice = entity.wholesalePrice,
                                    wholesaleCurrency = entity.wholesaleCurrency,
                                    retailPrice = entity.retailPrice,
                                    retailCurrency = entity.retailCurrency,
                                    exchangeRateAtChange = exchangeRate,
                                    reason = "استيراد جماعي أولي",
                                    createdAt = now,
                                    updatedAt = now,
                                    createdBy = userId
                                )
                            )
                            if (entity.quantity > 0.0) {
                                val costUsd = CurrencyConverter.toUsd(
                                    entity.purchasePrice,
                                    CurrencyCode.fromCode(entity.purchaseCurrency),
                                    exchangeRate
                                )
                                movementsToInsert.add(
                                    StockMovementEntity(
                                        productId = entity.id,
                                        productName = entity.name,
                                        movementType = "INITIAL",
                                        quantityDelta = entity.quantity,
                                        quantityBefore = 0.0,
                                        quantityAfter = entity.quantity,
                                        unitCostUsd = costUsd,
                                        note = "رصيد افتتاحي عبر الاستيراد الجماعي",
                                        userId = userId,
                                        userName = userName,
                                        createdAt = now,
                                        updatedAt = now,
                                        createdBy = userId
                                    )
                                )
                            }
                        }
                    } else {
                        val effectiveDupAction = row.duplicateActionOverride ?: defaultDuplicateAction
                        when (effectiveDupAction) {
                            DuplicateHandlingAction.SKIP -> {
                                skippedCount++
                            }
                            DuplicateHandlingAction.UPDATE -> {
                                // Requirement #12: Keep existing quantity untouched when updating prices unless explicitly approved
                                val targetQty = if (approveQuantityUpdateOnPriceUpdate) row.quantity else matched.quantity
                                val updated = matched.copy(
                                    name = row.name.ifBlank { matched.name },
                                    barcode = row.barcode ?: matched.barcode,
                                    categoryId = if (row.categoryInput.isNotBlank()) catId else matched.categoryId,
                                    retailUnit = if (row.unit.isNotBlank()) row.unit else matched.retailUnit,
                                    purchasePrice = row.purchasePrice,
                                    purchaseCurrency = currCode,
                                    wholesalePrice = row.wholesalePrice,
                                    wholesaleCurrency = currCode,
                                    retailPrice = row.retailPrice,
                                    retailCurrency = currCode,
                                    quantity = targetQty,
                                    minAlertQuantity = row.minAlertQuantity,
                                    defaultSupplierId = supplierId ?: matched.defaultSupplierId,
                                    notes = row.notes ?: matched.notes,
                                    updatedAt = now
                                )
                                indexProductInMemory(updated)
                                if (productsToInsert.containsKey(updated.id)) {
                                    productsToInsert[updated.id] = updated
                                } else {
                                    productsToUpdate[updated.id] = updated
                                }
                                updatedCount++

                                if (abs(matched.retailPrice - updated.retailPrice) > 0.0001 ||
                                    abs(matched.purchasePrice - updated.purchasePrice) > 0.0001 ||
                                    abs(matched.wholesalePrice - updated.wholesalePrice) > 0.0001
                                ) {
                                    priceHistoriesToInsert.add(
                                        ProductPriceEntity(
                                            productId = updated.id,
                                            purchasePrice = updated.purchasePrice,
                                            purchaseCurrency = updated.purchaseCurrency,
                                            wholesalePrice = updated.wholesalePrice,
                                            wholesaleCurrency = updated.wholesaleCurrency,
                                            retailPrice = updated.retailPrice,
                                            retailCurrency = updated.retailCurrency,
                                            exchangeRateAtChange = exchangeRate,
                                            reason = "تحديث أسعار عبر الاستيراد الجماعي",
                                            createdAt = now,
                                            updatedAt = now,
                                            createdBy = userId
                                        )
                                    )
                                }

                                if (approveQuantityUpdateOnPriceUpdate && abs(targetQty - matched.quantity) > 0.0001) {
                                    val costUsd = CurrencyConverter.toUsd(
                                        updated.purchasePrice,
                                        CurrencyCode.fromCode(updated.purchaseCurrency),
                                        exchangeRate
                                    )
                                    movementsToInsert.add(
                                        StockMovementEntity(
                                            productId = updated.id,
                                            productName = updated.name,
                                            movementType = "STOCKTAKE_ADJUST",
                                            quantityDelta = targetQty - matched.quantity,
                                            quantityBefore = matched.quantity,
                                            quantityAfter = targetQty,
                                            unitCostUsd = costUsd,
                                            note = "تعديل كمية بموافقة المستخدم أثناء الاستيراد",
                                            userId = userId,
                                            userName = userName,
                                            createdAt = now,
                                            updatedAt = now,
                                            createdBy = userId
                                        )
                                    )
                                }
                            }
                            DuplicateHandlingAction.MERGE -> {
                                // User Confirmed Merge Rule: replace quantity AND prices with new file values
                                val targetQty = row.quantity
                                val merged = matched.copy(
                                    name = row.name.ifBlank { matched.name },
                                    barcode = row.barcode ?: matched.barcode,
                                    categoryId = if (row.categoryInput.isNotBlank()) catId else matched.categoryId,
                                    retailUnit = row.unit,
                                    purchasePrice = row.purchasePrice,
                                    purchaseCurrency = currCode,
                                    wholesalePrice = row.wholesalePrice,
                                    wholesaleCurrency = currCode,
                                    retailPrice = row.retailPrice,
                                    retailCurrency = currCode,
                                    quantity = targetQty,
                                    minAlertQuantity = row.minAlertQuantity,
                                    defaultSupplierId = supplierId ?: matched.defaultSupplierId,
                                    notes = row.notes ?: matched.notes,
                                    updatedAt = now
                                )
                                indexProductInMemory(merged)
                                if (productsToInsert.containsKey(merged.id)) {
                                    productsToInsert[merged.id] = merged
                                } else {
                                    productsToUpdate[merged.id] = merged
                                }
                                updatedCount++

                                priceHistoriesToInsert.add(
                                    ProductPriceEntity(
                                        productId = merged.id,
                                        purchasePrice = merged.purchasePrice,
                                        purchaseCurrency = merged.purchaseCurrency,
                                        wholesalePrice = merged.wholesalePrice,
                                        wholesaleCurrency = merged.wholesaleCurrency,
                                        retailPrice = merged.retailPrice,
                                        retailCurrency = merged.retailCurrency,
                                        exchangeRateAtChange = exchangeRate,
                                        reason = "دمج واستبدال الأسعار والكمية عبر الاستيراد",
                                        createdAt = now,
                                        updatedAt = now,
                                        createdBy = userId
                                    )
                                )

                                if (abs(targetQty - matched.quantity) > 0.0001) {
                                    val costUsd = CurrencyConverter.toUsd(
                                        merged.purchasePrice,
                                        CurrencyCode.fromCode(merged.purchaseCurrency),
                                        exchangeRate
                                    )
                                    movementsToInsert.add(
                                        StockMovementEntity(
                                            productId = merged.id,
                                            productName = merged.name,
                                            movementType = "STOCKTAKE_ADJUST",
                                            quantityDelta = targetQty - matched.quantity,
                                            quantityBefore = matched.quantity,
                                            quantityAfter = targetQty,
                                            unitCostUsd = costUsd,
                                            note = "استبدال الكمية بوضع الدمج أثناء الاستيراد",
                                            userId = userId,
                                            userName = userName,
                                            createdAt = now,
                                            updatedAt = now,
                                            createdBy = userId
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if ((idx + 1) % 250 == 0) {
                        onProgress((idx + 1) / 2, totalRows)
                    }
                }

                // Batch write suppliers -> products -> price history -> movements in 500-row chunks
                newSuppliersToInsert.chunked(500).forEach { chunk ->
                    partyDao.insertSuppliers(chunk)
                }

                val insertList = productsToInsert.values.toList()
                val updateList = productsToUpdate.values.toList()
                val totalDbOps = (insertList.size + updateList.size).coerceAtLeast(1)
                var completedDbOps = 0

                insertList.chunked(500).forEach { chunk ->
                    inventoryDao.insertProducts(chunk)
                    completedDbOps += chunk.size
                    onProgress((totalRows / 2) + ((completedDbOps * (totalRows / 2)) / totalDbOps), totalRows)
                }

                updateList.chunked(500).forEach { chunk ->
                    inventoryDao.updateProducts(chunk)
                    completedDbOps += chunk.size
                    onProgress((totalRows / 2) + ((completedDbOps * (totalRows / 2)) / totalDbOps), totalRows)
                }

                priceHistoriesToInsert.chunked(500).forEach { chunk ->
                    inventoryDao.insertPriceHistories(chunk)
                }
                movementsToInsert.chunked(500).forEach { chunk ->
                    inventoryDao.insertMovements(chunk)
                }

                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "BULK_IMPORT_PRODUCTS",
                        entityType = "products",
                        entityId = null,
                        details = "استيراد جماعي (${importMode.labelAr}): مضاف $addedCount | محدث $updatedCount | متجاوز $skippedCount | أخطاء ${errorRows.size} | أرشفة $archivedOldCount",
                        createdBy = userId
                    )
                )
            }

            onProgress(totalRows, totalRows)
            onAfterCommitCloudSync()

            BulkImportExecutionReport(
                totalProcessed = totalRows,
                addedCount = addedCount,
                updatedCount = updatedCount,
                skippedCount = skippedCount,
                failedCount = errorRows.size,
                archivedOldCount = archivedOldCount,
                autoCreatedSuppliersCount = autoCreatedSuppliersCount,
                safetyBackupName = backupLog.fileName,
                safetyBackupPath = backupLog.filePathOrUri,
                cloudSyncQueued = false,
                failedRows = errorRows
            )
        }
    }

    suspend fun softDeleteProduct(productId: String, userId: String, userName: String): Result<Unit> = runCatching {
        val p = inventoryDao.getProductById(productId) ?: error("الصنف غير موجود")
        db.withTransaction {
            inventoryDao.softDeleteProduct(productId)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DELETE_PRODUCT",
                    entityType = "products",
                    entityId = productId,
                    details = "حذف الصنف: ${p.name} [${p.internalCode}]",
                    referenceCode = p.internalCode,
                    oldValue = "${p.name} (كمية: ${p.quantity})",
                    newValue = "محذوف",
                    severity = "WARNING",
                    createdBy = userId
                )
            )
        }
    }

    suspend fun previewBatchReprice(
        categoryId: String?,
        percentageDelta: Double
    ): List<RepricePreviewItem> = withContext(Dispatchers.IO) {
        val list = if (categoryId == null) inventoryDao.getProductsPagedOnce("", null, 0, "ALL", 0L, 500, 0)
        else inventoryDao.getProductsByCategoryOnce(categoryId).take(500)
        val factor = 1.0 + (percentageDelta / 100.0)
        list.map { p ->
            RepricePreviewItem(
                productId = p.id,
                name = p.name,
                oldRetailPrice = p.retailPrice,
                newRetailPrice = (p.retailPrice * factor).coerceAtLeast(0.0),
                oldWholesalePrice = p.wholesalePrice,
                newWholesalePrice = (p.wholesalePrice * factor).coerceAtLeast(0.0),
                retailCurrency = p.retailCurrency
            )
        }
    }

    suspend fun applyBatchReprice(
        categoryId: String?,
        percentageDelta: Double,
        userId: String,
        userName: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(percentageDelta.isFinite() && percentageDelta > -100.0 && percentageDelta <= 10000.0) {
                "نسبة تعديل الأسعار غير صالحة"
            }
            val items = if (categoryId == null) inventoryDao.getProductsOnce()
            else inventoryDao.getProductsByCategoryOnce(categoryId)
            require(items.isNotEmpty()) { "لا توجد أصناف لإعادة تسعيرها" }
            val factor = 1.0 + (percentageDelta / 100.0)
            val rate = getCurrentRateOrDefault()
            val now = System.currentTimeMillis()

            val updatedList = ArrayList<ProductEntity>(items.size)
            val priceHistoryList = ArrayList<ProductPriceEntity>(items.size)
            for (p in items) {
                val newRetail = (p.retailPrice * factor).coerceAtLeast(0.0)
                val newWholesale = (p.wholesalePrice * factor).coerceAtLeast(0.0)
                updatedList.add(
                    p.copy(
                        retailPrice = newRetail,
                        wholesalePrice = newWholesale,
                        updatedAt = now
                    )
                )
                priceHistoryList.add(
                    ProductPriceEntity(
                        productId = p.id,
                        purchasePrice = p.purchasePrice,
                        purchaseCurrency = p.purchaseCurrency,
                        wholesalePrice = newWholesale,
                        wholesaleCurrency = p.wholesaleCurrency,
                        retailPrice = newRetail,
                        retailCurrency = p.retailCurrency,
                        exchangeRateAtChange = rate,
                        reason = "إعادة تسعير جماعية (${percentageDelta}%)",
                        createdAt = now,
                        updatedAt = now,
                        createdBy = userId
                    )
                )
            }

            db.withTransaction {
                updatedList.chunked(500).forEach { chunk ->
                    inventoryDao.updateProducts(chunk)
                }
                priceHistoryList.chunked(500).forEach { chunk ->
                    inventoryDao.insertPriceHistories(chunk)
                }
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "BATCH_REPRICE",
                        entityType = "products",
                        entityId = categoryId,
                        details = "إعادة تسعير ${items.size} صنف بنسبة $percentageDelta%",
                        oldValue = "0%",
                        newValue = "${percentageDelta}%",
                        severity = if (abs(percentageDelta) >= 25.0) "WARNING" else "INFO",
                        isUnusual = abs(percentageDelta) >= 35.0,
                        createdBy = userId
                    )
                )
            }
            items.size
        }
    }

    /**
     * Physical Stocktake: records actual counted quantity and logs deficit as operating loss or surplus.
     */
    suspend fun adjustStockByCount(
        productId: String,
        actualQty: Double,
        note: String?,
        userId: String,
        userName: String
    ): Result<Double> = runCatching {
        require(actualQty.isFinite() && actualQty >= 0.0) { "الكمية الفعلية غير صالحة أو سالبة" }
        val p = inventoryDao.getProductById(productId) ?: error("الصنف غير موجود")
        val rate = getCurrentRateOrDefault()
        val delta = actualQty - p.quantity
        val unitCostUsd = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
        val now = System.currentTimeMillis()

        db.withTransaction {
            inventoryDao.updateProduct(p.copy(quantity = actualQty, updatedAt = now))
            inventoryDao.insertMovement(
                StockMovementEntity(
                    productId = p.id,
                    productName = p.name,
                    movementType = "STOCKTAKE_ADJUST",
                    quantityDelta = delta,
                    quantityBefore = p.quantity,
                    quantityAfter = actualQty,
                    unitCostUsd = unitCostUsd,
                    note = note?.takeIf { it.isNotBlank() } ?: "جرد مخزون فعلي",
                    userId = userId,
                    userName = userName,
                    createdBy = userId
                )
            )
            if (delta < -0.0001) {
                val lossUsd = abs(delta) * unitCostUsd
                financeDao.insertExpense(
                    ExpenseEntity(
                        id = UUID.randomUUID().toString(),
                        category = "فروقات جرد / تالف",
                        amountOriginal = lossUsd,
                        currency = "USD",
                        exchangeRateAtCreation = rate,
                        amountUsd = lossUsd,
                        isOperatingLoss = true,
                        note = "نقص جرد للصنف ${p.name}: ${abs(delta)} ${p.retailUnit}",
                        expenseDateAt = now,
                        createdBy = userId
                    )
                )
            }
            if (actualQty <= p.minAlertQuantity) {
                systemDao.insertNotification(
                    NotificationEntity(
                        title = if (actualQty <= 0.0) "نفاد صنف" else "قرب نفاد صنف",
                        message = "الصنف ${p.name} المتبقي منه $actualQty ${p.retailUnit}",
                        type = "LOW_STOCK",
                        referenceId = p.id,
                        createdBy = userId
                    )
                )
            }
            val varianceUsd = abs(delta) * unitCostUsd
            val isUnusualVariance = varianceUsd >= UnusualActivityDetector.STOCKTAKE_VARIANCE_USD_THRESHOLD
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "STOCKTAKE",
                    entityType = "products",
                    entityId = p.id,
                    details = "جرد ${p.name}: من ${p.quantity} إلى $actualQty (فرق $delta)",
                    referenceCode = p.internalCode,
                    oldValue = "${p.quantity} ${p.retailUnit}",
                    newValue = "$actualQty ${p.retailUnit}",
                    severity = if (isUnusualVariance) "CRITICAL" else "WARNING",
                    isUnusual = isUnusualVariance,
                    createdBy = userId
                )
            )
            if (isUnusualVariance) {
                unusualActivityDetector.recordNotificationInTransaction(
                    title = "تنبيه تعديل جرد كبير (${p.name})",
                    message = "عدّل $userName كمية ${p.name} من ${p.quantity} إلى $actualQty (أثر مالي: ${NumberFormatter.formatNumber(varianceUsd, 2)}$).",
                    type = "SECURITY_ALERT",
                    referenceId = p.id,
                    userId = userId
                )
            }
        }
        val postVarianceUsd = abs(delta) * unitCostUsd
        if (postVarianceUsd >= UnusualActivityDetector.STOCKTAKE_VARIANCE_USD_THRESHOLD) {
            unusualActivityDetector.notifyLocalOnly(
                title = "تنبيه تعديل جرد كبير (${p.name})",
                message = "عدّل $userName كمية ${p.name} من ${p.quantity} إلى $actualQty.",
                isCritical = true
            )
        }
        if (actualQty <= p.minAlertQuantity) {
            localAlertNotifier.notifyImmediateLowStock(
                listOf(
                    LowStockAlertItem(
                        productId = p.id,
                        productName = p.name,
                        remainingQty = actualQty,
                        minAlertQuantity = p.minAlertQuantity,
                        unitName = p.retailUnit
                    )
                )
            )
        }
        delta
    }

    /**
     * Merges a secondary duplicate product into a primary product:
     * sums quantities, computes Weighted Average Cost (WAC), applies optional manual selling prices,
     * logs stock movements and price history, and soft-deletes the secondary product.
     */
    suspend fun mergeProducts(
        primaryProductId: String,
        secondaryProductId: String,
        updatedRetailPrice: Double? = null,
        updatedRetailCurrency: CurrencyCode? = null,
        updatedWholesalePrice: Double? = null,
        updatedWholesaleCurrency: CurrencyCode? = null,
        userId: String,
        userName: String
    ): Result<ProductEntity> = withContext(Dispatchers.IO) {
        runCatching {
            require(primaryProductId != secondaryProductId) {
                "يرجى اختيار صنفين مختلفين للدمج"
            }
            require(
                (updatedRetailPrice == null || (updatedRetailPrice.isFinite() && updatedRetailPrice >= 0.0)) &&
                    (updatedWholesalePrice == null || (updatedWholesalePrice.isFinite() && updatedWholesalePrice >= 0.0))
            ) { "قيم الأسعار المحدثة غير صالحة" }
            val rate = getCurrentRateOrDefault()
            val now = System.currentTimeMillis()

            db.withTransaction {
                val primary = inventoryDao.getProductById(primaryProductId)
                    ?: error("الصنف الأساسي غير موجود")
                val secondary = inventoryDao.getProductById(secondaryProductId)
                    ?: error("الصنف الثانوي المراد دمجه غير موجود")

                val primaryCostUsd = CurrencyConverter.toUsd(
                    primary.purchasePrice,
                    CurrencyCode.fromCode(primary.purchaseCurrency),
                    rate
                )
                val secondaryCostUsd = CurrencyConverter.toUsd(
                    secondary.purchasePrice,
                    CurrencyCode.fromCode(secondary.purchaseCurrency),
                    rate
                )
                val newWacUsd = ProfitEngine.calculateWeightedAverageCostUsd(
                    currentQty = primary.quantity,
                    currentUnitCostUsd = primaryCostUsd,
                    addedQty = secondary.quantity,
                    addedUnitCostUsd = secondaryCostUsd
                )
                val primaryCurr = CurrencyCode.fromCode(primary.purchaseCurrency)
                val newWacInPrimaryCurr = CurrencyConverter.fromUsd(newWacUsd, primaryCurr, rate)
                val mergedQty = primary.quantity + secondary.quantity

                val finalRetailPrice = updatedRetailPrice?.coerceAtLeast(0.0) ?: primary.retailPrice
                val finalRetailCurr = updatedRetailCurrency?.code ?: primary.retailCurrency
                val finalWholesalePrice = updatedWholesalePrice?.coerceAtLeast(0.0) ?: primary.wholesalePrice
                val finalWholesaleCurr = updatedWholesaleCurrency?.code ?: primary.wholesaleCurrency
                val mergedBarcode = primary.barcode?.takeIf { it.isNotBlank() } ?: secondary.barcode

                val mergedPrimary = primary.copy(
                    barcode = mergedBarcode,
                    quantity = mergedQty,
                    purchasePrice = newWacInPrimaryCurr,
                    retailPrice = finalRetailPrice,
                    retailCurrency = finalRetailCurr,
                    wholesalePrice = finalWholesalePrice,
                    wholesaleCurrency = finalWholesaleCurr,
                    updatedAt = now
                )
                inventoryDao.updateProduct(mergedPrimary)
                inventoryDao.softDeleteProduct(secondary.id, now)

                if (secondary.quantity > 0.0) {
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = primary.id,
                            productName = primary.name,
                            movementType = "MERGE_IN",
                            quantityDelta = secondary.quantity,
                            quantityBefore = primary.quantity,
                            quantityAfter = mergedQty,
                            unitCostUsd = secondaryCostUsd,
                            note = "دمج كمية من الصنف (${secondary.name}) بمتوسط تكلفة جديد",
                            userId = userId,
                            userName = userName,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = secondary.id,
                            productName = secondary.name,
                            movementType = "MERGE_OUT",
                            quantityDelta = -secondary.quantity,
                            quantityBefore = secondary.quantity,
                            quantityAfter = 0.0,
                            unitCostUsd = secondaryCostUsd,
                            note = "تم دمجه في الصنف (${primary.name})",
                            userId = userId,
                            userName = userName,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                }

                inventoryDao.insertPriceHistory(
                    ProductPriceEntity(
                        productId = mergedPrimary.id,
                        purchasePrice = mergedPrimary.purchasePrice,
                        purchaseCurrency = mergedPrimary.purchaseCurrency,
                        wholesalePrice = mergedPrimary.wholesalePrice,
                        wholesaleCurrency = mergedPrimary.wholesaleCurrency,
                        retailPrice = mergedPrimary.retailPrice,
                        retailCurrency = mergedPrimary.retailCurrency,
                        exchangeRateAtChange = rate,
                        reason = "دمج صنفين واحتساب متوسط التكلفة (${secondary.name})",
                        createdAt = now,
                        createdBy = userId
                    )
                )

                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "MERGE_PRODUCTS",
                        entityType = "products",
                        entityId = mergedPrimary.id,
                        details = "دمج (${secondary.name}: ${secondary.quantity}) في (${primary.name}: ${primary.quantity}) -> الإجمالي $mergedQty بمتوسط شراء ${NumberFormatter.formatNumber(newWacInPrimaryCurr, 2)} ${primaryCurr.symbolAr}",
                        createdAt = now,
                        createdBy = userId
                    )
                )

                mergedPrimary
            }
        }
    }

    suspend fun getAllActiveProductsOnce(): List<ProductEntity> = withContext(Dispatchers.IO) {
        inventoryDao.getProductsOnce()
    }

    suspend fun updateProductImageUriOnly(productId: String, newImageUri: String?) = withContext(Dispatchers.IO) {
        val current = inventoryDao.getProductById(productId) ?: return@withContext
        inventoryDao.updateProduct(
            current.copy(
                imageUri = newImageUri,
                updatedAt = System.currentTimeMillis()
            )
        )
    }
}
