package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExchangeRateDao {
    @Query("SELECT * FROM exchange_rates WHERE isDeleted = 0 ORDER BY dateKey DESC, updatedAt DESC LIMIT 120")
    fun observeRateHistory(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates WHERE isDeleted = 0 ORDER BY dateKey DESC, updatedAt DESC LIMIT 1")
    fun observeLatestRate(): Flow<ExchangeRateEntity?>

    @Query("SELECT * FROM exchange_rates WHERE isDeleted = 0 ORDER BY dateKey DESC, updatedAt DESC LIMIT 1")
    suspend fun getLatestRate(): ExchangeRateEntity?

    @Query("SELECT * FROM exchange_rates WHERE dateKey = :dateKey AND isDeleted = 0 ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getRateForDate(dateKey: String): ExchangeRateEntity?

    @Upsert
    suspend fun insertRate(rate: ExchangeRateEntity)

    @Query("SELECT * FROM exchange_rates ORDER BY dateKey DESC, updatedAt DESC")
    suspend fun getAllRatesOnce(): List<ExchangeRateEntity>

    @Upsert
    suspend fun insertRates(rates: List<ExchangeRateEntity>)
}

data class CategoryProductCountRow(
    val categoryId: String,
    val itemCount: Int
)

data class InventorySummaryStatsRow(
    val totalCount: Int,
    val inStockCount: Int,
    val lowStockCount: Int,
    val outOfStockCount: Int,
    val stagnantCount: Int,
    val totalUnits: Double,
    val totalCostUsd: Double,
    val totalRetailUsd: Double
)

data class CategoryValuationRow(
    val categoryId: String,
    val totalCostUsd: Double
)

@Dao
interface InventoryDao {
    // Categories
    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY sortOrder ASC, name ASC")
    suspend fun getCategoriesOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getCategoryById(id: String): CategoryEntity?

    @Upsert
    suspend fun insertCategory(category: CategoryEntity)

    @Upsert
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Query("SELECT categoryId, COUNT(*) AS itemCount FROM products WHERE isDeleted = 0 GROUP BY categoryId")
    fun observeCategoryProductCounts(): Flow<List<CategoryProductCountRow>>

    @Query("SELECT categoryId, COUNT(*) AS itemCount FROM products WHERE isDeleted = 0 AND quantity > 0.0 GROUP BY categoryId")
    fun observeInStockCategoryProductCounts(): Flow<List<CategoryProductCountRow>>

    // Products (full streams kept for export/backup/compatibility; UI uses paged/aggregate queries)
    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC LIMIT :limit OFFSET :offset")
    suspend fun getProductsChunk(limit: Int, offset: Int): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id IN (:ids) AND isDeleted = 0")
    suspend fun getProductsByIds(ids: List<String>): List<ProductEntity>

    @Query("SELECT COUNT(*) FROM products WHERE isDeleted = 0")
    fun observeActiveProductCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM products WHERE isDeleted = 0")
    suspend fun getActiveProductCountOnce(): Int

    @Query("SELECT COUNT(*) FROM products WHERE isDeleted = 0 AND quantity > 0.0")
    fun observeInStockProductCount(): Flow<Int>

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN 1 ELSE 0 END), 0) AS inStockCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END) THEN 1 ELSE 0 END), 0) AS lowStockCount,
            COALESCE(SUM(CASE WHEN quantity <= 0.0 THEN 1 ELSE 0 END), 0) AS outOfStockCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff) THEN 1 ELSE 0 END), 0) AS stagnantCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity ELSE 0.0 END), 0.0) AS totalUnits,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity * (CASE WHEN purchaseCurrency = 'SYP' THEN purchasePrice / :rate ELSE purchasePrice END) ELSE 0.0 END), 0.0) AS totalCostUsd,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity * (CASE WHEN retailCurrency = 'SYP' THEN retailPrice / :rate ELSE retailPrice END) ELSE 0.0 END), 0.0) AS totalRetailUsd
        FROM products
        WHERE isDeleted = 0
        """
    )
    fun observeInventorySummaryStats(
        rate: Double,
        stagnantCutoff: Long,
        useGlobalThreshold: Int,
        globalThreshold: Double
    ): Flow<InventorySummaryStatsRow>

    fun observeInventorySummaryStats(rate: Double, stagnantCutoff: Long): Flow<InventorySummaryStatsRow> =
        observeInventorySummaryStats(rate, stagnantCutoff, 0, 5.0)

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN 1 ELSE 0 END), 0) AS inStockCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END) THEN 1 ELSE 0 END), 0) AS lowStockCount,
            COALESCE(SUM(CASE WHEN quantity <= 0.0 THEN 1 ELSE 0 END), 0) AS outOfStockCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff) THEN 1 ELSE 0 END), 0) AS stagnantCount,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity ELSE 0.0 END), 0.0) AS totalUnits,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity * (CASE WHEN purchaseCurrency = 'SYP' THEN purchasePrice / :rate ELSE purchasePrice END) ELSE 0.0 END), 0.0) AS totalCostUsd,
            COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity * (CASE WHEN retailCurrency = 'SYP' THEN retailPrice / :rate ELSE retailPrice END) ELSE 0.0 END), 0.0) AS totalRetailUsd
        FROM products
        WHERE isDeleted = 0
        """
    )
    suspend fun getInventorySummaryStatsOnce(
        rate: Double,
        stagnantCutoff: Long,
        useGlobalThreshold: Int,
        globalThreshold: Double
    ): InventorySummaryStatsRow

    suspend fun getInventorySummaryStatsOnce(rate: Double, stagnantCutoff: Long): InventorySummaryStatsRow =
        getInventorySummaryStatsOnce(rate, stagnantCutoff, 0, 5.0)

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity <= 0.0 ORDER BY updatedAt DESC LIMIT :limit")
    fun observeOutOfStockPreview(limit: Int): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END) ORDER BY quantity ASC, name ASC LIMIT :limit")
    fun observeLowStockPreview(limit: Int, useGlobalThreshold: Int, globalThreshold: Double): Flow<List<ProductEntity>>

    fun observeLowStockPreview(limit: Int): Flow<List<ProductEntity>> =
        observeLowStockPreview(limit, 0, 5.0)

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff) ORDER BY COALESCE(lastSoldAt, createdAt) ASC LIMIT :limit")
    fun observeStagnantPreview(stagnantCutoff: Long, limit: Int): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity <= 0.0 ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getOutOfStockPreviewOnce(limit: Int): List<ProductEntity>

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END) ORDER BY quantity ASC, name ASC LIMIT :limit")
    suspend fun getLowStockPreviewOnce(limit: Int, useGlobalThreshold: Int, globalThreshold: Double): List<ProductEntity>

    suspend fun getLowStockPreviewOnce(limit: Int): List<ProductEntity> =
        getLowStockPreviewOnce(limit, 0, 5.0)

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff) ORDER BY COALESCE(lastSoldAt, createdAt) ASC LIMIT :limit")
    suspend fun getStagnantPreviewOnce(stagnantCutoff: Long, limit: Int): List<ProductEntity>

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END) ORDER BY quantity ASC, name ASC")
    suspend fun getAllReorderProductsOnce(useGlobalThreshold: Int, globalThreshold: Double): List<ProductEntity>

    suspend fun getAllReorderProductsOnce(): List<ProductEntity> =
        getAllReorderProductsOnce(0, 5.0)

    @Query("SELECT COUNT(*) FROM products WHERE isDeleted = 0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END)")
    suspend fun getReorderProductsCountOnce(useGlobalThreshold: Int, globalThreshold: Double): Int

    suspend fun getReorderProductsCountOnce(): Int =
        getReorderProductsCountOnce(0, 5.0)

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END) ORDER BY quantity ASC, name ASC LIMIT :limit")
    suspend fun getReorderProductsPreviewOnce(limit: Int, useGlobalThreshold: Int, globalThreshold: Double): List<ProductEntity>

    suspend fun getReorderProductsPreviewOnce(limit: Int): List<ProductEntity> =
        getReorderProductsPreviewOnce(limit, 0, 5.0)

    @Query("UPDATE products SET minAlertQuantity = :threshold, updatedAt = :now WHERE isDeleted = 0")
    suspend fun updateAllProductsMinAlertQuantity(threshold: Double, now: Long = System.currentTimeMillis())

    @Query(
        """
        SELECT categoryId,
               COALESCE(SUM(CASE WHEN quantity > 0.0 THEN quantity * (CASE WHEN purchaseCurrency = 'SYP' THEN purchasePrice / :rate ELSE purchasePrice END) ELSE 0.0 END), 0.0) AS totalCostUsd
        FROM products
        WHERE isDeleted = 0
        GROUP BY categoryId
        """
    )
    fun observeInventoryValueByCategory(rate: Double): Flow<List<CategoryValuationRow>>

    @Query(
        """
        SELECT * FROM products
        WHERE isDeleted = 0 AND quantity > 0.0
        ORDER BY (quantity * (CASE WHEN purchaseCurrency = 'SYP' THEN purchasePrice / :rate ELSE purchasePrice END)) DESC
        LIMIT :limit
        """
    )
    suspend fun getTopInventoryValueProductsOnce(rate: Double, limit: Int): List<ProductEntity>

    @Query(
        """
        SELECT * FROM products
        WHERE isDeleted = 0
          AND (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:onlyInStock = 0 OR quantity > 0.0)
          AND (
              :stockFilter = 'ALL'
              OR (:stockFilter = 'AVAILABLE' AND quantity > (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'LOW' AND quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'OUT' AND quantity <= 0.0)
              OR (:stockFilter = 'REORDER' AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'LOW_OR_OUT' AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'SLOW' AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff))
              OR (:stockFilter = 'STAGNANT' AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff))
          )
          AND (:query = '' OR name LIKE '%' || :query || '%' OR internalCode LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR COALESCE(barcode, '') LIKE '%' || :query || '%')
        ORDER BY name ASC
        LIMIT :limit
        """
    )
    fun observeProductsPaged(
        query: String,
        categoryId: String?,
        onlyInStock: Int,
        stockFilter: String,
        stagnantCutoff: Long,
        limit: Int,
        useGlobalThreshold: Int,
        globalThreshold: Double
    ): Flow<List<ProductEntity>>

    fun observeProductsPaged(
        query: String,
        categoryId: String?,
        onlyInStock: Int,
        stockFilter: String,
        stagnantCutoff: Long,
        limit: Int
    ): Flow<List<ProductEntity>> = observeProductsPaged(
        query = query,
        categoryId = categoryId,
        onlyInStock = onlyInStock,
        stockFilter = stockFilter,
        stagnantCutoff = stagnantCutoff,
        limit = limit,
        useGlobalThreshold = 0,
        globalThreshold = 5.0
    )

    @Query(
        """
        SELECT COUNT(*) FROM products
        WHERE isDeleted = 0
          AND (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:onlyInStock = 0 OR quantity > 0.0)
          AND (
              :stockFilter = 'ALL'
              OR (:stockFilter = 'AVAILABLE' AND quantity > (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'LOW' AND quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'OUT' AND quantity <= 0.0)
              OR (:stockFilter = 'REORDER' AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'LOW_OR_OUT' AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'SLOW' AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff))
              OR (:stockFilter = 'STAGNANT' AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff))
          )
          AND (:query = '' OR name LIKE '%' || :query || '%' OR internalCode LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR COALESCE(barcode, '') LIKE '%' || :query || '%')
        """
    )
    fun observeFilteredProductsCount(
        query: String,
        categoryId: String?,
        onlyInStock: Int,
        stockFilter: String,
        stagnantCutoff: Long,
        useGlobalThreshold: Int,
        globalThreshold: Double
    ): Flow<Int>

    fun observeFilteredProductsCount(
        query: String,
        categoryId: String?,
        onlyInStock: Int,
        stockFilter: String,
        stagnantCutoff: Long
    ): Flow<Int> = observeFilteredProductsCount(
        query = query,
        categoryId = categoryId,
        onlyInStock = onlyInStock,
        stockFilter = stockFilter,
        stagnantCutoff = stagnantCutoff,
        useGlobalThreshold = 0,
        globalThreshold = 5.0
    )

    @Query(
        """
        SELECT * FROM products
        WHERE isDeleted = 0
          AND (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:onlyInStock = 0 OR quantity > 0.0)
          AND (
              :stockFilter = 'ALL'
              OR (:stockFilter = 'AVAILABLE' AND quantity > (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'LOW' AND quantity > 0.0 AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'OUT' AND quantity <= 0.0)
              OR (:stockFilter = 'REORDER' AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'LOW_OR_OUT' AND quantity <= (CASE WHEN :useGlobalThreshold = 1 THEN :globalThreshold ELSE minAlertQuantity END))
              OR (:stockFilter = 'SLOW' AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff))
              OR (:stockFilter = 'STAGNANT' AND quantity > 0.0 AND (lastSoldAt IS NULL OR lastSoldAt < :stagnantCutoff))
          )
          AND (:query = '' OR name LIKE '%' || :query || '%' OR internalCode LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' OR COALESCE(barcode, '') LIKE '%' || :query || '%')
        ORDER BY name ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getProductsPagedOnce(
        query: String,
        categoryId: String?,
        onlyInStock: Int,
        stockFilter: String,
        stagnantCutoff: Long,
        limit: Int,
        offset: Int,
        useGlobalThreshold: Int,
        globalThreshold: Double
    ): List<ProductEntity>

    suspend fun getProductsPagedOnce(
        query: String,
        categoryId: String?,
        onlyInStock: Int,
        stockFilter: String,
        stagnantCutoff: Long,
        limit: Int,
        offset: Int
    ): List<ProductEntity> = getProductsPagedOnce(
        query = query,
        categoryId = categoryId,
        onlyInStock = onlyInStock,
        stockFilter = stockFilter,
        stagnantCutoff = stagnantCutoff,
        limit = limit,
        offset = offset,
        useGlobalThreshold = 0,
        globalThreshold = 5.0
    )

    @Query(
        """
        SELECT * FROM products
        WHERE isDeleted = 0
          AND (
              LOWER(TRIM(internalCode)) = LOWER(TRIM(:code))
              OR LOWER(TRIM(COALESCE(barcode, ''))) = LOWER(TRIM(:code))
              OR LOWER(TRIM(sku)) = LOWER(TRIM(:code))
          )
        ORDER BY CASE
            WHEN LOWER(TRIM(internalCode)) = LOWER(TRIM(:code)) THEN 0
            WHEN LOWER(TRIM(COALESCE(barcode, ''))) = LOWER(TRIM(:code)) THEN 1
            ELSE 2
        END
        LIMIT 1
        """
    )
    suspend fun getProductByBarcodeOrSku(code: String): ProductEntity?

    @Query("SELECT * FROM products WHERE LOWER(TRIM(internalCode)) = LOWER(TRIM(:internalCode)) AND isDeleted = 0 LIMIT 1")
    suspend fun getProductByInternalCode(internalCode: String): ProductEntity?

    @Query("SELECT internalCode FROM products WHERE internalCode != ''")
    suspend fun getAllInternalCodesOnce(): List<String>

    @Query("SELECT * FROM products WHERE categoryId = :categoryId AND isDeleted = 0 ORDER BY name ASC")
    suspend fun getProductsByCategoryOnce(categoryId: String): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE LOWER(TRIM(COALESCE(barcode, ''))) = LOWER(TRIM(:barcode)) AND isDeleted = 0 LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM products WHERE sku = :sku AND isDeleted = 0 LIMIT 1")
    suspend fun getProductBySku(sku: String): ProductEntity?

    @Upsert
    suspend fun insertProduct(product: ProductEntity)

    @Upsert
    suspend fun insertProducts(products: List<ProductEntity>)

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Update
    suspend fun updateProducts(products: List<ProductEntity>)

    @Query("UPDATE products SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDeleteProduct(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE products SET isDeleted = 1, updatedAt = :now WHERE isDeleted = 0")
    suspend fun softDeleteAllProducts(now: Long = System.currentTimeMillis())

    // Price History
    @Query("SELECT * FROM product_prices WHERE productId = :productId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observePriceHistory(productId: String): Flow<List<ProductPriceEntity>>

    @Query("SELECT * FROM product_prices WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 500")
    fun observeAllPriceHistory(): Flow<List<ProductPriceEntity>>

    @Query("SELECT * FROM product_prices WHERE productId = :productId AND isDeleted = 0 ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestPriceHistoryForProduct(productId: String): ProductPriceEntity?

    @Query(
        """
        SELECT p1.* FROM product_prices p1
        INNER JOIN (
            SELECT productId, MAX(createdAt) AS maxCreated
            FROM product_prices
            WHERE isDeleted = 0
            GROUP BY productId
        ) p2 ON p1.productId = p2.productId AND p1.createdAt = p2.maxCreated
        WHERE p1.isDeleted = 0
        """
    )
    suspend fun getLatestPriceHistoriesPerProductOnce(): List<ProductPriceEntity>

    @Upsert
    suspend fun insertPriceHistory(price: ProductPriceEntity)

    @Upsert
    suspend fun insertPriceHistories(prices: List<ProductPriceEntity>)

    // Stock Movements
    @Query("SELECT * FROM stock_movements WHERE productId = :productId AND isDeleted = 0 ORDER BY createdAt DESC LIMIT 200")
    fun observeMovementsForProduct(productId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 400")
    fun observeAllMovements(): Flow<List<StockMovementEntity>>

    @Query(
        """
        SELECT sm.* FROM stock_movements sm
        LEFT JOIN products p ON p.id = sm.productId
        WHERE sm.isDeleted = 0
          AND (:movementGroup = 'ALL'
               OR (:movementGroup = 'SALE' AND UPPER(sm.movementType) = 'SALE')
               OR (:movementGroup = 'PURCHASE' AND UPPER(sm.movementType) = 'PURCHASE')
               OR (:movementGroup = 'STOCKTAKE' AND (
                    UPPER(sm.movementType) LIKE '%STOCKTAKE%' OR
                    UPPER(sm.movementType) LIKE '%ADJUST%' OR
                    UPPER(sm.movementType) LIKE '%MANUAL%' OR
                    UPPER(sm.movementType) = 'INITIAL' OR
                    UPPER(sm.movementType) LIKE '%MERGE%'
                  ))
               OR (:movementGroup = 'RETURN' AND (
                    UPPER(sm.movementType) LIKE '%RETURN%' OR
                    UPPER(sm.movementType) LIKE '%CANCEL%'
                  )))
          AND (:startMillis <= 0 OR sm.createdAt >= :startMillis)
          AND (:endMillis <= 0 OR sm.createdAt <= :endMillis)
          AND (:query = ''
               OR sm.productName LIKE '%' || :query || '%'
               OR sm.userName LIKE '%' || :query || '%'
               OR COALESCE(sm.note, '') LIKE '%' || :query || '%'
               OR COALESCE(sm.referenceInvoiceId, '') LIKE '%' || :query || '%'
               OR COALESCE(p.internalCode, '') LIKE '%' || :query || '%'
               OR COALESCE(p.sku, '') LIKE '%' || :query || '%'
               OR COALESCE(p.barcode, '') LIKE '%' || :query || '%')
        ORDER BY sm.createdAt DESC
        LIMIT :limit
        """
    )
    fun observeMovementsPaged(
        query: String,
        movementGroup: String,
        startMillis: Long,
        endMillis: Long,
        limit: Int
    ): Flow<List<StockMovementEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM stock_movements sm
        LEFT JOIN products p ON p.id = sm.productId
        WHERE sm.isDeleted = 0
          AND (:movementGroup = 'ALL'
               OR (:movementGroup = 'SALE' AND UPPER(sm.movementType) = 'SALE')
               OR (:movementGroup = 'PURCHASE' AND UPPER(sm.movementType) = 'PURCHASE')
               OR (:movementGroup = 'STOCKTAKE' AND (
                    UPPER(sm.movementType) LIKE '%STOCKTAKE%' OR
                    UPPER(sm.movementType) LIKE '%ADJUST%' OR
                    UPPER(sm.movementType) LIKE '%MANUAL%' OR
                    UPPER(sm.movementType) = 'INITIAL' OR
                    UPPER(sm.movementType) LIKE '%MERGE%'
                  ))
               OR (:movementGroup = 'RETURN' AND (
                    UPPER(sm.movementType) LIKE '%RETURN%' OR
                    UPPER(sm.movementType) LIKE '%CANCEL%'
                  )))
          AND (:startMillis <= 0 OR sm.createdAt >= :startMillis)
          AND (:endMillis <= 0 OR sm.createdAt <= :endMillis)
          AND (:query = ''
               OR sm.productName LIKE '%' || :query || '%'
               OR sm.userName LIKE '%' || :query || '%'
               OR COALESCE(sm.note, '') LIKE '%' || :query || '%'
               OR COALESCE(sm.referenceInvoiceId, '') LIKE '%' || :query || '%'
               OR COALESCE(p.internalCode, '') LIKE '%' || :query || '%'
               OR COALESCE(p.sku, '') LIKE '%' || :query || '%'
               OR COALESCE(p.barcode, '') LIKE '%' || :query || '%')
        """
    )
    fun observeMovementsFilteredCount(
        query: String,
        movementGroup: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<Int>

    @Upsert
    suspend fun insertMovement(movement: StockMovementEntity)

    @Upsert
    suspend fun insertMovements(movements: List<StockMovementEntity>)

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllCategoriesRawOnce(): List<CategoryEntity>

    @Query("SELECT * FROM products ORDER BY name ASC")
    suspend fun getAllProductsRawOnce(): List<ProductEntity>

    @Query("SELECT * FROM product_prices ORDER BY createdAt DESC")
    suspend fun getAllPriceHistoriesOnce(): List<ProductPriceEntity>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC")
    suspend fun getAllMovementsOnce(): List<StockMovementEntity>

    @Query("SELECT COUNT(*) FROM products WHERE createdBy = :creatorTag")
    suspend fun countProductsByCreator(creatorTag: String): Int

    @Query("DELETE FROM products WHERE createdBy = :creatorTag")
    suspend fun deleteProductsByCreator(creatorTag: String): Int

    @Query("DELETE FROM categories WHERE createdBy = :creatorTag")
    suspend fun deleteCategoriesByCreator(creatorTag: String): Int

    // Scalability v7: Category pagination & counts (5,000+ categories)
    @Query("SELECT COUNT(*) FROM categories WHERE isDeleted = 0")
    fun observeActiveCategoryCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM categories WHERE isDeleted = 0")
    suspend fun getActiveCategoryCountOnce(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE createdBy = :creatorTag")
    suspend fun countCategoriesByCreator(creatorTag: String): Int

    @Query(
        """
        SELECT * FROM categories
        WHERE isDeleted = 0
          AND (:query = '' OR name LIKE '%' || :query || '%')
        ORDER BY sortOrder ASC, name ASC
        LIMIT :limit
        """
    )
    fun observeCategoriesPaged(query: String, limit: Int): Flow<List<CategoryEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM categories
        WHERE isDeleted = 0
          AND (:query = '' OR name LIKE '%' || :query || '%')
        """
    )
    fun observeFilteredCategoriesCount(query: String): Flow<Int>

    @Query(
        """
        SELECT * FROM categories
        WHERE isDeleted = 0
          AND (:query = '' OR name LIKE '%' || :query || '%')
        ORDER BY sortOrder ASC, name ASC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getCategoriesPagedOnce(query: String, limit: Int, offset: Int): List<CategoryEntity>

    // Streaming backup chunk queries
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC LIMIT :limit OFFSET :offset")
    suspend fun getCategoriesChunk(limit: Int, offset: Int): List<CategoryEntity>

    @Query("SELECT * FROM product_prices ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getPriceHistoriesChunk(limit: Int, offset: Int): List<ProductPriceEntity>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getMovementsChunk(limit: Int, offset: Int): List<StockMovementEntity>

    // Parameterized FTS4 search hooks
    @RawQuery
    suspend fun searchProductsByRawQuery(query: SupportSQLiteQuery): List<ProductEntity>

    @RawQuery
    suspend fun searchCategoriesByRawQuery(query: SupportSQLiteQuery): List<CategoryEntity>
}
