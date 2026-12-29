package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

data class SalesRangeSummaryRow(
    val invoiceCount: Int,
    val totalSalesUsd: Double,
    val totalPaidUsd: Double,
    val totalRemainingUsd: Double,
    val totalCostUsd: Double,
    val totalProfitUsd: Double,
    val cashSalesUsd: Double,
    val creditSalesUsd: Double
)

data class SalesFilteredTotalsRow(
    val invoiceCount: Int = 0,
    val totalUsd: Double = 0.0,
    val totalSyp: Double = 0.0,
    val paidUsd: Double = 0.0,
    val remainingUsd: Double = 0.0,
    val profitUsd: Double = 0.0,
    val profitSyp: Double = 0.0
)

data class PurchaseFilteredTotalsRow(
    val invoiceCount: Int = 0,
    val totalUsd: Double = 0.0,
    val totalSyp: Double = 0.0,
    val paidUsd: Double = 0.0,
    val remainingUsd: Double = 0.0
)

data class SalesDailyRollupRow(
    val dateKey: String,
    val invoiceCount: Int,
    val totalSalesUsd: Double,
    val totalCostUsd: Double,
    val totalProfitUsd: Double
)

data class ReturnSumRow(
    val totalUsd: Double,
    val totalSyp: Double
)

data class SupplierPurchaseSummaryRow(
    val supplierKey: String,
    val supplierId: String?,
    val supplierName: String,
    val invoiceCount: Int,
    val totalPurchasedUsd: Double,
    val totalPaidUsd: Double,
    val totalRemainingUsd: Double,
    val lastPurchaseAt: Long
)

@Dao
interface PartyDao {
    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Upsert
    suspend fun insertCustomer(customer: CustomerEntity)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getSuppliersOnce(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getSupplierById(id: String): SupplierEntity?

    @Upsert
    suspend fun insertSupplier(supplier: SupplierEntity)

    @Upsert
    suspend fun insertSuppliers(suppliers: List<SupplierEntity>)

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Query("UPDATE suppliers SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDeleteSupplier(id: String, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM customers ORDER BY name ASC")
    suspend fun getAllCustomersOnce(): List<CustomerEntity>

    @Upsert
    suspend fun insertCustomers(customers: List<CustomerEntity>)

    @Query("SELECT * FROM suppliers ORDER BY name ASC")
    suspend fun getAllSuppliersRawOnce(): List<SupplierEntity>

    @Query("SELECT * FROM customers WHERE isDeleted = 0 AND (name LIKE '%' || :query || '%' OR COALESCE(phone, '') LIKE '%' || :query || '%') ORDER BY currentBalanceUsd DESC, name ASC LIMIT :limit")
    suspend fun searchCustomersPagedOnce(query: String, limit: Int): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE isDeleted = 0 AND currentBalanceUsd > 0.005 ORDER BY currentBalanceUsd DESC LIMIT :limit")
    suspend fun getTopReceivableCustomersOnce(limit: Int): List<CustomerEntity>

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 AND (name LIKE '%' || :query || '%' OR COALESCE(phone, '') LIKE '%' || :query || '%') ORDER BY currentBalanceUsd DESC, name ASC LIMIT :limit")
    suspend fun searchSuppliersPagedOnce(query: String, limit: Int): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 AND currentBalanceUsd > 0.005 ORDER BY currentBalanceUsd DESC LIMIT :limit")
    suspend fun getTopPayableSuppliersOnce(limit: Int): List<SupplierEntity>

    @Query("SELECT COUNT(*) FROM customers WHERE createdBy = :creatorTag")
    suspend fun countCustomersByCreator(creatorTag: String): Int

    @Query("DELETE FROM customers WHERE createdBy = :creatorTag")
    suspend fun deleteCustomersByCreator(creatorTag: String): Int
}

@Dao
interface InvoiceDao {
    // Sales Invoices
    @Query("SELECT * FROM sales_invoices WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeSalesInvoices(): Flow<List<SalesInvoiceEntity>>

    @Query("SELECT * FROM sales_invoices WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getSalesInvoiceById(id: String): SalesInvoiceEntity?

    @Query("SELECT * FROM sales_invoice_items WHERE invoiceId = :invoiceId AND isDeleted = 0")
    suspend fun getSalesInvoiceItems(invoiceId: String): List<SalesInvoiceItemEntity>

    @Query("SELECT * FROM sales_invoice_items WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAllSalesInvoiceItems(): Flow<List<SalesInvoiceItemEntity>>

    @Query("SELECT COALESCE(MAX(invoiceNumber), 1000) FROM sales_invoices")
    suspend fun getMaxSalesInvoiceNumber(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSalesInvoice(invoice: SalesInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSalesInvoiceItems(items: List<SalesInvoiceItemEntity>)

    @Upsert
    suspend fun upsertSalesInvoices(invoices: List<SalesInvoiceEntity>)

    @Upsert
    suspend fun upsertSalesInvoiceItems(items: List<SalesInvoiceItemEntity>)

    @Update
    suspend fun updateSalesInvoice(invoice: SalesInvoiceEntity)

    // Purchase Invoices
    @Query("SELECT * FROM purchase_invoices WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observePurchaseInvoices(): Flow<List<PurchaseInvoiceEntity>>

    @Query("SELECT * FROM purchase_invoices WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getPurchaseInvoiceById(id: String): PurchaseInvoiceEntity?

    @Query("SELECT * FROM purchase_invoice_items WHERE invoiceId = :invoiceId AND isDeleted = 0")
    suspend fun getPurchaseInvoiceItems(invoiceId: String): List<PurchaseInvoiceItemEntity>

    @Query("SELECT * FROM purchase_invoice_items WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAllPurchaseInvoiceItems(): Flow<List<PurchaseInvoiceItemEntity>>

    @Query("SELECT COALESCE(MAX(invoiceNumber), 2000) FROM purchase_invoices")
    suspend fun getMaxPurchaseInvoiceNumber(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseInvoice(invoice: PurchaseInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseInvoiceItems(items: List<PurchaseInvoiceItemEntity>)

    @Upsert
    suspend fun upsertPurchaseInvoices(invoices: List<PurchaseInvoiceEntity>)

    @Upsert
    suspend fun upsertPurchaseInvoiceItems(items: List<PurchaseInvoiceItemEntity>)

    @Update
    suspend fun updatePurchaseInvoice(invoice: PurchaseInvoiceEntity)

    // Returns
    @Query("SELECT * FROM returns WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeReturns(): Flow<List<ReturnEntity>>

    @Query("SELECT * FROM returns WHERE originalInvoiceId = :invoiceId AND isDeleted = 0 ORDER BY createdAt DESC")
    suspend fun getReturnsByInvoiceId(invoiceId: String): List<ReturnEntity>

    @Query("SELECT COALESCE(MAX(returnNumber), 3000) FROM returns")
    suspend fun getMaxReturnNumber(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReturn(ret: ReturnEntity)

    @Upsert
    suspend fun upsertReturns(returns: List<ReturnEntity>)

    @Query("SELECT * FROM sales_invoices ORDER BY createdAt DESC")
    suspend fun getAllSalesInvoicesOnce(): List<SalesInvoiceEntity>

    @Query("SELECT * FROM sales_invoice_items ORDER BY createdAt DESC")
    suspend fun getAllSalesInvoiceItemsOnce(): List<SalesInvoiceItemEntity>

    @Query("SELECT * FROM purchase_invoices ORDER BY createdAt DESC")
    suspend fun getAllPurchaseInvoicesOnce(): List<PurchaseInvoiceEntity>

    @Query("SELECT * FROM purchase_invoice_items ORDER BY createdAt DESC")
    suspend fun getAllPurchaseInvoiceItemsOnce(): List<PurchaseInvoiceItemEntity>

    @Query("SELECT * FROM returns ORDER BY createdAt DESC")
    suspend fun getAllReturnsOnce(): List<ReturnEntity>

    @Query("SELECT * FROM sales_invoices WHERE isDeleted = 0 AND isCancelled = 0 ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentSalesInvoicesOnce(limit: Int): List<SalesInvoiceEntity>

    @Query("SELECT * FROM sales_invoices WHERE isDeleted = 0 AND isCancelled = 0 AND (CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%' OR COALESCE(customerName, '') LIKE '%' || :query || '%' OR COALESCE(notes, '') LIKE '%' || :query || '%') ORDER BY createdAt DESC LIMIT :limit")
    suspend fun searchSalesInvoicesOnce(query: String, limit: Int): List<SalesInvoiceEntity>

    @Query("SELECT * FROM purchase_invoices WHERE isDeleted = 0 ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentPurchaseInvoicesOnce(limit: Int): List<PurchaseInvoiceEntity>

    @Query("SELECT * FROM purchase_invoices WHERE isDeleted = 0 AND (CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%' OR COALESCE(supplierName, '') LIKE '%' || :query || '%' OR COALESCE(notes, '') LIKE '%' || :query || '%') ORDER BY createdAt DESC LIMIT :limit")
    suspend fun searchPurchaseInvoicesOnce(query: String, limit: Int): List<PurchaseInvoiceEntity>

    @Query("SELECT COUNT(*) FROM sales_invoices WHERE isDeleted = 0")
    suspend fun getActiveSalesInvoiceCountOnce(): Int

    @Query("SELECT COALESCE(SUM(totalUsd), 0.0) FROM sales_invoices WHERE isDeleted = 0 AND isCancelled = 0")
    suspend fun getTotalActiveSalesUsdOnce(): Double

    @Query("SELECT COUNT(*) FROM sales_invoices WHERE createdBy = :creatorTag")
    suspend fun countSalesInvoicesByCreator(creatorTag: String): Int

    @Query("SELECT COUNT(*) FROM sales_invoice_items WHERE createdBy = :creatorTag")
    suspend fun countSalesInvoiceItemsByCreator(creatorTag: String): Int

    @Query("DELETE FROM sales_invoice_items WHERE createdBy = :creatorTag")
    suspend fun deleteSalesInvoiceItemsByCreator(creatorTag: String): Int

    @Query("DELETE FROM sales_invoices WHERE createdBy = :creatorTag")
    suspend fun deleteSalesInvoicesByCreator(creatorTag: String): Int

    // Scalability v7: 50-per-page SQLite invoice pagination & server-side filters
    @Query(
        """
        SELECT * FROM sales_invoices
        WHERE isDeleted = 0
          AND (:paymentMethod = 'ALL' OR paymentMethod = :paymentMethod)
          AND (
              :statusFilter = 'ALL'
              OR (:statusFilter = 'PAID' AND isCancelled = 0 AND remainingUsd <= 0.005)
              OR (:statusFilter = 'DEBT' AND isCancelled = 0 AND remainingUsd > 0.005)
              OR (:statusFilter = 'CANCELLED' AND isCancelled = 1)
          )
          AND (:startMillis <= 0 OR createdAt >= :startMillis)
          AND (:endMillis <= 0 OR createdAt <= :endMillis)
          AND (
              :query = ''
              OR CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%'
              OR customerName LIKE '%' || :query || '%'
              OR COALESCE(notes, '') LIKE '%' || :query || '%'
          )
        ORDER BY createdAt DESC
        LIMIT :limit
        """
    )
    fun observeSalesInvoicesPaged(
        query: String,
        paymentMethod: String,
        statusFilter: String,
        startMillis: Long,
        endMillis: Long,
        limit: Int
    ): Flow<List<SalesInvoiceEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM sales_invoices
        WHERE isDeleted = 0
          AND (:paymentMethod = 'ALL' OR paymentMethod = :paymentMethod)
          AND (
              :statusFilter = 'ALL'
              OR (:statusFilter = 'PAID' AND isCancelled = 0 AND remainingUsd <= 0.005)
              OR (:statusFilter = 'DEBT' AND isCancelled = 0 AND remainingUsd > 0.005)
              OR (:statusFilter = 'CANCELLED' AND isCancelled = 1)
          )
          AND (:startMillis <= 0 OR createdAt >= :startMillis)
          AND (:endMillis <= 0 OR createdAt <= :endMillis)
          AND (
              :query = ''
              OR CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%'
              OR customerName LIKE '%' || :query || '%'
              OR COALESCE(notes, '') LIKE '%' || :query || '%'
          )
        """
    )
    fun observeFilteredSalesInvoicesCount(
        query: String,
        paymentMethod: String,
        statusFilter: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<Int>

    @Query(
        """
        SELECT * FROM purchase_invoices
        WHERE isDeleted = 0
          AND (
              :statusFilter = 'ALL'
              OR (:statusFilter = 'PAID' AND isCancelled = 0 AND remainingUsd <= 0.005)
              OR (:statusFilter = 'DEBT' AND isCancelled = 0 AND remainingUsd > 0.005)
          )
          AND (:startMillis <= 0 OR createdAt >= :startMillis)
          AND (:endMillis <= 0 OR createdAt <= :endMillis)
          AND (
              :query = ''
              OR CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%'
              OR supplierName LIKE '%' || :query || '%'
              OR COALESCE(notes, '') LIKE '%' || :query || '%'
          )
        ORDER BY createdAt DESC
        LIMIT :limit
        """
    )
    fun observePurchaseInvoicesPaged(
        query: String,
        statusFilter: String,
        startMillis: Long,
        endMillis: Long,
        limit: Int
    ): Flow<List<PurchaseInvoiceEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM purchase_invoices
        WHERE isDeleted = 0
          AND (
              :statusFilter = 'ALL'
              OR (:statusFilter = 'PAID' AND isCancelled = 0 AND remainingUsd <= 0.005)
              OR (:statusFilter = 'DEBT' AND isCancelled = 0 AND remainingUsd > 0.005)
          )
          AND (:startMillis <= 0 OR createdAt >= :startMillis)
          AND (:endMillis <= 0 OR createdAt <= :endMillis)
          AND (
              :query = ''
              OR CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%'
              OR supplierName LIKE '%' || :query || '%'
              OR COALESCE(notes, '') LIKE '%' || :query || '%'
          )
        """
    )
    fun observeFilteredPurchaseInvoicesCount(
        query: String,
        statusFilter: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<Int>

    @Query(
        """
        SELECT
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN totalUsd ELSE 0.0 END), 0.0) AS totalUsd,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN totalUsd * exchangeRateAtCreation ELSE 0.0 END), 0.0) AS totalSyp,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN paidUsd ELSE 0.0 END), 0.0) AS paidUsd,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN remainingUsd ELSE 0.0 END), 0.0) AS remainingUsd,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN totalProfitUsd ELSE 0.0 END), 0.0) AS profitUsd,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN totalProfitUsd * exchangeRateAtCreation ELSE 0.0 END), 0.0) AS profitSyp
        FROM sales_invoices
        WHERE isDeleted = 0
          AND (:paymentMethod = 'ALL' OR paymentMethod = :paymentMethod)
          AND (
              :statusFilter = 'ALL'
              OR (:statusFilter = 'PAID' AND isCancelled = 0 AND remainingUsd <= 0.005)
              OR (:statusFilter = 'DEBT' AND isCancelled = 0 AND remainingUsd > 0.005)
              OR (:statusFilter = 'CANCELLED' AND isCancelled = 1)
          )
          AND (:startMillis <= 0 OR createdAt >= :startMillis)
          AND (:endMillis <= 0 OR createdAt <= :endMillis)
          AND (
              :query = ''
              OR CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%'
              OR customerName LIKE '%' || :query || '%'
              OR COALESCE(notes, '') LIKE '%' || :query || '%'
          )
        """
    )
    fun observeFilteredSalesInvoicesTotals(
        query: String,
        paymentMethod: String,
        statusFilter: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<SalesFilteredTotalsRow>

    @Query(
        """
        SELECT
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN totalUsd ELSE 0.0 END), 0.0) AS totalUsd,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN totalUsd * exchangeRateAtCreation ELSE 0.0 END), 0.0) AS totalSyp,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN paidUsd ELSE 0.0 END), 0.0) AS paidUsd,
            COALESCE(SUM(CASE WHEN isCancelled = 0 THEN remainingUsd ELSE 0.0 END), 0.0) AS remainingUsd
        FROM purchase_invoices
        WHERE isDeleted = 0
          AND (
              :statusFilter = 'ALL'
              OR (:statusFilter = 'PAID' AND isCancelled = 0 AND remainingUsd <= 0.005)
              OR (:statusFilter = 'DEBT' AND isCancelled = 0 AND remainingUsd > 0.005)
          )
          AND (:startMillis <= 0 OR createdAt >= :startMillis)
          AND (:endMillis <= 0 OR createdAt <= :endMillis)
          AND (
              :query = ''
              OR CAST(invoiceNumber AS TEXT) LIKE '%' || :query || '%'
              OR supplierName LIKE '%' || :query || '%'
              OR COALESCE(notes, '') LIKE '%' || :query || '%'
          )
        """
    )
    fun observeFilteredPurchaseInvoicesTotals(
        query: String,
        statusFilter: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<PurchaseFilteredTotalsRow>

    // Live SQLite aggregates for today & date ranges (zero invoice list loaded in memory)
    @Query(
        """
        SELECT
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(totalUsd), 0.0) AS totalSalesUsd,
            COALESCE(SUM(paidUsd), 0.0) AS totalPaidUsd,
            COALESCE(SUM(remainingUsd), 0.0) AS totalRemainingUsd,
            COALESCE(SUM(totalCostUsd), 0.0) AS totalCostUsd,
            COALESCE(SUM(totalProfitUsd), 0.0) AS totalProfitUsd,
            COALESCE(SUM(CASE WHEN paymentMethod = 'CASH' THEN totalUsd ELSE paidUsd END), 0.0) AS cashSalesUsd,
            COALESCE(SUM(CASE WHEN paymentMethod != 'CASH' THEN remainingUsd ELSE 0.0 END), 0.0) AS creditSalesUsd
        FROM sales_invoices
        WHERE isDeleted = 0 AND isCancelled = 0
          AND createdAt >= :startMillis AND createdAt <= :endMillis
        """
    )
    fun observeSalesRangeSummary(startMillis: Long, endMillis: Long): Flow<SalesRangeSummaryRow>

    @Query(
        """
        SELECT
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(totalUsd), 0.0) AS totalSalesUsd,
            COALESCE(SUM(paidUsd), 0.0) AS totalPaidUsd,
            COALESCE(SUM(remainingUsd), 0.0) AS totalRemainingUsd,
            COALESCE(SUM(totalCostUsd), 0.0) AS totalCostUsd,
            COALESCE(SUM(totalProfitUsd), 0.0) AS totalProfitUsd,
            COALESCE(SUM(CASE WHEN paymentMethod = 'CASH' THEN totalUsd ELSE paidUsd END), 0.0) AS cashSalesUsd,
            COALESCE(SUM(CASE WHEN paymentMethod != 'CASH' THEN remainingUsd ELSE 0.0 END), 0.0) AS creditSalesUsd
        FROM sales_invoices
        WHERE isDeleted = 0 AND isCancelled = 0
          AND createdAt >= :startMillis AND createdAt <= :endMillis
        """
    )
    suspend fun getSalesRangeSummaryOnce(startMillis: Long, endMillis: Long): SalesRangeSummaryRow

    @Query(
        """
        SELECT
            COALESCE(SUM(totalAmountUsd), 0.0) AS totalUsd,
            COALESCE(SUM(totalAmountUsd * (CASE WHEN exchangeRateAtCreation > 0.0 THEN exchangeRateAtCreation ELSE :fallbackRate END)), 0.0) AS totalSyp
        FROM returns
        WHERE isDeleted = 0 AND returnType = 'SALE_RETURN'
          AND createdAt >= :startMillis AND createdAt <= :endMillis
        """
    )
    fun observeSaleReturnsSum(startMillis: Long, endMillis: Long, fallbackRate: Double): Flow<ReturnSumRow>

    @Query(
        """
        SELECT
            date(createdAt / 1000, 'unixepoch', 'localtime') AS dateKey,
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(totalUsd), 0.0) AS totalSalesUsd,
            COALESCE(SUM(totalCostUsd), 0.0) AS totalCostUsd,
            COALESCE(SUM(totalProfitUsd), 0.0) AS totalProfitUsd
        FROM sales_invoices
        WHERE isDeleted = 0 AND isCancelled = 0
          AND createdAt >= :startMillis AND createdAt <= :endMillis
        GROUP BY dateKey
        ORDER BY dateKey ASC
        """
    )
    suspend fun getSalesDailyRollupRangeOnce(startMillis: Long, endMillis: Long): List<SalesDailyRollupRow>

    @Query(
        """
        SELECT
            COALESCE(NULLIF(supplierId, ''), supplierName) AS supplierKey,
            NULLIF(supplierId, '') AS supplierId,
            MAX(COALESCE(NULLIF(supplierName, ''), 'مورد عام')) AS supplierName,
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(totalUsd), 0.0) AS totalPurchasedUsd,
            COALESCE(SUM(paidUsd), 0.0) AS totalPaidUsd,
            COALESCE(SUM(remainingUsd), 0.0) AS totalRemainingUsd,
            MAX(createdAt) AS lastPurchaseAt
        FROM purchase_invoices
        WHERE isDeleted = 0 AND isCancelled = 0
        GROUP BY COALESCE(NULLIF(supplierId, ''), supplierName)
        ORDER BY totalPurchasedUsd DESC, invoiceCount DESC
        LIMIT :limit
        """
    )
    suspend fun getTopSuppliersSummaryOnce(limit: Int = 10): List<SupplierPurchaseSummaryRow>

    @Query(
        """
        SELECT
            COALESCE(NULLIF(supplierId, ''), supplierName) AS supplierKey,
            NULLIF(supplierId, '') AS supplierId,
            MAX(COALESCE(NULLIF(supplierName, ''), 'مورد عام')) AS supplierName,
            COUNT(*) AS invoiceCount,
            COALESCE(SUM(totalUsd), 0.0) AS totalPurchasedUsd,
            COALESCE(SUM(paidUsd), 0.0) AS totalPaidUsd,
            COALESCE(SUM(remainingUsd), 0.0) AS totalRemainingUsd,
            MAX(createdAt) AS lastPurchaseAt
        FROM purchase_invoices
        WHERE isDeleted = 0 AND isCancelled = 0
        GROUP BY COALESCE(NULLIF(supplierId, ''), supplierName)
        ORDER BY totalPurchasedUsd DESC, invoiceCount DESC
        LIMIT :limit
        """
    )
    fun observeTopSuppliersSummary(limit: Int = 10): Flow<List<SupplierPurchaseSummaryRow>>

    // Streaming backup chunk queries
    @Query("SELECT * FROM sales_invoices ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getSalesInvoicesChunk(limit: Int, offset: Int): List<SalesInvoiceEntity>

    @Query("SELECT * FROM sales_invoice_items ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getSalesInvoiceItemsChunk(limit: Int, offset: Int): List<SalesInvoiceItemEntity>

    @Query("SELECT * FROM purchase_invoices ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getPurchaseInvoicesChunk(limit: Int, offset: Int): List<PurchaseInvoiceEntity>

    @Query("SELECT * FROM purchase_invoice_items ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getPurchaseInvoiceItemsChunk(limit: Int, offset: Int): List<PurchaseInvoiceItemEntity>

    @Query("SELECT * FROM returns ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getReturnsChunk(limit: Int, offset: Int): List<ReturnEntity>

    // Bounded recent window streams for analytics panels (avoids OOM on 200K+ rows)
    @Query("SELECT * FROM sales_invoices WHERE isDeleted = 0 AND isCancelled = 0 AND createdAt >= :startMillis ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecentSalesInvoicesSince(startMillis: Long, limit: Int): Flow<List<SalesInvoiceEntity>>

    @Query(
        """
        SELECT si.* FROM sales_invoice_items si
        INNER JOIN sales_invoices s ON s.id = si.invoiceId
        WHERE si.isDeleted = 0 AND s.isDeleted = 0 AND s.isCancelled = 0
          AND s.createdAt >= :startMillis
        ORDER BY si.createdAt DESC
        LIMIT :limit
        """
    )
    fun observeRecentSalesInvoiceItemsSince(startMillis: Long, limit: Int): Flow<List<SalesInvoiceItemEntity>>

    // Parameterized FTS4 search hook
    @RawQuery
    suspend fun searchSalesInvoicesByRawQuery(query: SupportSQLiteQuery): List<SalesInvoiceEntity>
}
