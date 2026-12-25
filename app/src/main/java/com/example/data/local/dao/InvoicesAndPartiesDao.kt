package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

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
}
