package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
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

    // Products
    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE categoryId = :categoryId AND isDeleted = 0 ORDER BY name ASC")
    suspend fun getProductsByCategoryOnce(categoryId: String): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode AND isDeleted = 0 LIMIT 1")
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

    @Upsert
    suspend fun insertPriceHistory(price: ProductPriceEntity)

    @Upsert
    suspend fun insertPriceHistories(prices: List<ProductPriceEntity>)

    // Stock Movements
    @Query("SELECT * FROM stock_movements WHERE productId = :productId AND isDeleted = 0 ORDER BY createdAt DESC LIMIT 200")
    fun observeMovementsForProduct(productId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT 400")
    fun observeAllMovements(): Flow<List<StockMovementEntity>>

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
}
