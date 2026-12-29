package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.notifications.LowStockAlertItem
import com.example.core.security.UnusualActivityDetector
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ComprehensiveAccountingDao
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OtherAssetEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import com.example.data.local.entity.SupplierEntity
import com.example.domain.engine.CashBasisProfitEngine
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class NewPurchaseProductSpec(
    val name: String,
    val barcode: String? = null,
    val categoryId: String? = null,
    val newCategoryName: String? = null,
    val retailUnit: String = "قطعة",
    val wholesaleUnit: String = "كرتونة",
    val retailPrice: Double = 0.0,
    val retailCurrency: CurrencyCode = CurrencyCode.USD,
    val wholesalePrice: Double = 0.0,
    val wholesaleCurrency: CurrencyCode = CurrencyCode.USD,
    val minAlertQuantity: Double = 5.0
)

data class PurchaseLineInput(
    val productId: String,
    val quantity: Double,
    val unitCostOriginal: Double,
    val costCurrency: CurrencyCode,
    val newProductSpec: NewPurchaseProductSpec? = null,
    val updatedRetailPrice: Double? = null,
    val updatedRetailCurrency: CurrencyCode? = null,
    val updatedWholesalePrice: Double? = null,
    val updatedWholesaleCurrency: CurrencyCode? = null
)

data class StocktakeLineInput(
    val productId: String,
    val countedQtyInput: Double,
    val countedUnitName: String,
    val countedQtyInBaseUnit: Double
)

@Singleton
class TransactionRepository @Inject constructor(
    private val db: MamoDatabase,
    private val inventoryDao: InventoryDao,
    private val invoiceDao: InvoiceDao,
    private val partyDao: PartyDao,
    private val financeDao: FinanceDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val systemDao: SystemDao,
    private val comprehensiveDao: ComprehensiveAccountingDao,
    private val localAlertNotifier: LocalAlertNotifier,
    private val unusualActivityDetector: UnusualActivityDetector
) {
    constructor(
        db: MamoDatabase,
        inventoryDao: InventoryDao,
        invoiceDao: InvoiceDao,
        partyDao: PartyDao,
        financeDao: FinanceDao,
        exchangeRateDao: ExchangeRateDao,
        systemDao: SystemDao,
        comprehensiveDao: ComprehensiveAccountingDao,
        localAlertNotifier: LocalAlertNotifier
    ) : this(
        db = db,
        inventoryDao = inventoryDao,
        invoiceDao = invoiceDao,
        partyDao = partyDao,
        financeDao = financeDao,
        exchangeRateDao = exchangeRateDao,
        systemDao = systemDao,
        comprehensiveDao = comprehensiveDao,
        localAlertNotifier = localAlertNotifier,
        unusualActivityDetector = UnusualActivityDetector(systemDao, localAlertNotifier)
    )

    constructor(
        db: MamoDatabase,
        inventoryDao: InventoryDao,
        invoiceDao: InvoiceDao,
        partyDao: PartyDao,
        financeDao: FinanceDao,
        exchangeRateDao: ExchangeRateDao,
        systemDao: SystemDao,
        comprehensiveDao: ComprehensiveAccountingDao
    ) : this(
        db = db,
        inventoryDao = inventoryDao,
        invoiceDao = invoiceDao,
        partyDao = partyDao,
        financeDao = financeDao,
        exchangeRateDao = exchangeRateDao,
        systemDao = systemDao,
        comprehensiveDao = comprehensiveDao,
        localAlertNotifier = LocalAlertNotifier.noop(),
        unusualActivityDetector = UnusualActivityDetector(systemDao, LocalAlertNotifier.noop())
    )
    val salesInvoices: Flow<List<SalesInvoiceEntity>> = invoiceDao.observeSalesInvoices()
    val allSalesItems: Flow<List<SalesInvoiceItemEntity>> = invoiceDao.observeAllSalesInvoiceItems()
    val purchaseInvoices: Flow<List<PurchaseInvoiceEntity>> = invoiceDao.observePurchaseInvoices()
    val allPurchaseItems: Flow<List<PurchaseInvoiceItemEntity>> = invoiceDao.observeAllPurchaseInvoiceItems()
    val returns: Flow<List<ReturnEntity>> = invoiceDao.observeReturns()
    val customers: Flow<List<CustomerEntity>> = partyDao.observeCustomers()
    val suppliers: Flow<List<SupplierEntity>> = partyDao.observeSuppliers()
    val debts: Flow<List<DebtEntity>> = financeDao.observeDebts()
    val payments: Flow<List<PaymentEntity>> = financeDao.observePayments()
    val expenses: Flow<List<ExpenseEntity>> = financeDao.observeExpenses()
    val withdrawals: Flow<List<OwnerWithdrawalEntity>> = financeDao.observeWithdrawals()
    val capitalEntries: Flow<List<CapitalEntity>> = financeDao.observeCapital()
    val cashClosings: Flow<List<CashClosingEntity>> = financeDao.observeCashClosings()
    val notifications: Flow<List<NotificationEntity>> = systemDao.observeNotifications()
    val unreadNotificationCount: Flow<Int> = systemDao.observeUnreadNotificationCount()
    val auditLogs: Flow<List<AuditLogEntity>> = systemDao.observeAuditLogs()
    val stocktakeSessions: Flow<List<StocktakeSessionEntity>> = comprehensiveDao.observeStocktakeSessions()
    val otherAssets: Flow<List<OtherAssetEntity>> = comprehensiveDao.observeOtherAssets()
    val monthlyArchives: Flow<List<MonthlyReportArchiveEntity>> = comprehensiveDao.observeMonthlyArchives()
    val dailySummaries = financeDao.observeDailySummaries()

    fun observeRecentSalesInvoicesSince(startMillis: Long, limit: Int = 1000): Flow<List<SalesInvoiceEntity>> =
        invoiceDao.observeRecentSalesInvoicesSince(startMillis, limit)

    fun observeRecentSalesInvoiceItemsSince(startMillis: Long, limit: Int = 3000): Flow<List<SalesInvoiceItemEntity>> =
        invoiceDao.observeRecentSalesInvoiceItemsSince(startMillis, limit)

    suspend fun getSalesRangeSummaryOnce(startMillis: Long, endMillis: Long): com.example.data.local.dao.SalesRangeSummaryRow =
        withContext(Dispatchers.IO) {
            invoiceDao.getSalesRangeSummaryOnce(startMillis, endMillis)
        }

    suspend fun getTopSuppliersSummaryOnce(limit: Int = 10): List<com.example.data.local.dao.SupplierPurchaseSummaryRow> =
        withContext(Dispatchers.IO) {
            invoiceDao.getTopSuppliersSummaryOnce(limit.coerceIn(1, 100))
        }

    fun observeTopSuppliersSummary(limit: Int = 10): Flow<List<com.example.data.local.dao.SupplierPurchaseSummaryRow>> =
        invoiceDao.observeTopSuppliersSummary(limit.coerceIn(1, 100))

    fun observeSalesInvoicesPaged(
        query: String,
        paymentMethod: String = "ALL",
        statusFilter: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L,
        limit: Int = 50
    ): Flow<List<SalesInvoiceEntity>> = invoiceDao.observeSalesInvoicesPaged(
        query = query.trim(),
        paymentMethod = paymentMethod,
        statusFilter = statusFilter,
        startMillis = startMillis,
        endMillis = endMillis,
        limit = limit.coerceAtLeast(10)
    )

    fun observeFilteredSalesInvoicesCount(
        query: String,
        paymentMethod: String = "ALL",
        statusFilter: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L
    ): Flow<Int> = invoiceDao.observeFilteredSalesInvoicesCount(
        query = query.trim(),
        paymentMethod = paymentMethod,
        statusFilter = statusFilter,
        startMillis = startMillis,
        endMillis = endMillis
    )

    fun observePurchaseInvoicesPaged(
        query: String,
        statusFilter: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L,
        limit: Int = 50
    ): Flow<List<PurchaseInvoiceEntity>> = invoiceDao.observePurchaseInvoicesPaged(
        query = query.trim(),
        statusFilter = statusFilter,
        startMillis = startMillis,
        endMillis = endMillis,
        limit = limit.coerceAtLeast(10)
    )

    fun observeFilteredPurchaseInvoicesCount(
        query: String,
        statusFilter: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L
    ): Flow<Int> = invoiceDao.observeFilteredPurchaseInvoicesCount(
        query = query.trim(),
        statusFilter = statusFilter,
        startMillis = startMillis,
        endMillis = endMillis
    )

    fun observeFilteredSalesInvoicesTotals(
        query: String,
        paymentMethod: String = "ALL",
        statusFilter: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L
    ) = invoiceDao.observeFilteredSalesInvoicesTotals(
        query = query.trim(),
        paymentMethod = paymentMethod,
        statusFilter = statusFilter,
        startMillis = startMillis,
        endMillis = endMillis
    )

    fun observeFilteredPurchaseInvoicesTotals(
        query: String,
        statusFilter: String = "ALL",
        startMillis: Long = 0L,
        endMillis: Long = 0L
    ) = invoiceDao.observeFilteredPurchaseInvoicesTotals(
        query = query.trim(),
        statusFilter = statusFilter,
        startMillis = startMillis,
        endMillis = endMillis
    )

    fun observeSalesRangeSummary(startMillis: Long, endMillis: Long) =
        invoiceDao.observeSalesRangeSummary(startMillis, endMillis)

    fun observeSaleReturnsSum(startMillis: Long, endMillis: Long, fallbackRate: Double) =
        invoiceDao.observeSaleReturnsSum(startMillis, endMillis, fallbackRate)

    suspend fun searchSalesInvoicesFtsOnce(rawQuery: String, limit: Int = 50): List<SalesInvoiceEntity> {
        val matchQuery = com.example.data.local.FtsQueryBuilder.buildPrefixMatchQuery(rawQuery)
            ?: return invoiceDao.getRecentSalesInvoicesOnce(limit)
        return runCatching {
            val sql = androidx.sqlite.db.SimpleSQLiteQuery(
                """
                SELECT s.* FROM sales_invoices s
                INNER JOIN sales_invoices_fts f ON f.invoiceId = s.id
                WHERE s.isDeleted = 0 AND sales_invoices_fts MATCH ?
                ORDER BY s.createdAt DESC
                LIMIT ?
                """.trimIndent(),
                arrayOf<Any>(matchQuery, limit)
            )
            invoiceDao.searchSalesInvoicesByRawQuery(sql)
        }.getOrElse {
            invoiceDao.searchSalesInvoicesOnce(rawQuery.trim(), limit)
        }
    }

    suspend fun getSalesInvoiceById(invoiceId: String): SalesInvoiceEntity? =
        invoiceDao.getSalesInvoiceById(invoiceId)

    suspend fun getSalesInvoiceItems(invoiceId: String): List<SalesInvoiceItemEntity> =
        invoiceDao.getSalesInvoiceItems(invoiceId)

    suspend fun getPurchaseInvoiceById(invoiceId: String): PurchaseInvoiceEntity? =
        invoiceDao.getPurchaseInvoiceById(invoiceId)

    suspend fun getPurchaseInvoiceItems(invoiceId: String): List<PurchaseInvoiceItemEntity> =
        invoiceDao.getPurchaseInvoiceItems(invoiceId)

    suspend fun getCustomerById(customerId: String): CustomerEntity? =
        partyDao.getCustomerById(customerId)

    suspend fun getStocktakeItems(sessionId: String): List<StocktakeItemEntity> =
        comprehensiveDao.getStocktakeItemsForSession(sessionId)

    suspend fun markNotificationRead(id: String) = systemDao.markNotificationRead(id)
    suspend fun markAllNotificationsRead() = systemDao.markAllNotificationsRead()

    private suspend fun resolveRateForDate(timestamp: Long = System.currentTimeMillis()): Double {
        val dateKey = NumberFormatter.todayDateKey(timestamp)
        return exchangeRateDao.getRateForDate(dateKey)?.usdToSypRate
            ?: exchangeRateDao.getLatestRate()?.usdToSypRate
            ?: 13500.0
    }

    /**
     * Atomic POS Sale inside a single SQLite Transaction:
     * validates stock, creates invoice + items with frozen exchange rate, deducts stock,
     * logs stock movements, updates customer debt, records payment, writes audit log, triggers low-stock alerts.
     */
    suspend fun completeSale(
        cartItems: List<SaleCartItem>,
        customerId: String?,
        customerName: String,
        salePriceMode: SalePriceMode,
        displayCurrency: CurrencyCode,
        paymentMethod: PaymentMethodType,
        paidAmountInDisplayCurrency: Double,
        invoiceDiscountInDisplayCurrency: Double,
        notes: String?,
        userId: String,
        userName: String,
        idempotencyUuid: String = UUID.randomUUID().toString(),
        debtDueDateAt: Long? = null
    ): Result<Pair<SalesInvoiceEntity, List<SalesInvoiceItemEntity>>> = runCatching {
        require(cartItems.isNotEmpty()) { "السلة فارغة، أضف أصنافاً أولاً" }
        require(
            paidAmountInDisplayCurrency.isFinite() && paidAmountInDisplayCurrency >= 0.0 &&
                invoiceDiscountInDisplayCurrency.isFinite() && invoiceDiscountInDisplayCurrency >= 0.0
        ) { "قيم الدفع أو الخصم غير صالحة" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()
        val immediateLowStockAlerts = mutableListOf<LowStockAlertItem>()
        var pendingSaleAnomaly: com.example.core.security.AnomalyEvaluation? = null

        val result = db.withTransaction {
            // Prevent duplicate execution for same UUID
            invoiceDao.getSalesInvoiceById(idempotencyUuid)?.let { existing ->
                return@withTransaction existing to invoiceDao.getSalesInvoiceItems(existing.id)
            }

            val nextNumber = invoiceDao.getMaxSalesInvoiceNumber() + 1L
            var subtotalUsd = 0.0
            var totalCostUsd = 0.0
            val itemEntities = mutableListOf<SalesInvoiceItemEntity>()

            for (cart in cartItems) {
                require(cart.quantity.isFinite() && cart.quantity > 0.0) { "الكمية يجب أن تكون أكبر من صفر (${cart.productName})" }
                require(
                    cart.unitPrice.isFinite() && cart.unitPrice >= 0.0 &&
                        cart.discountAmount.isFinite() && cart.discountAmount >= 0.0
                ) { "سعر أو خصم غير صالح (${cart.productName})" }
                val product = inventoryDao.getProductById(cart.productId)
                    ?: error("الصنف غير موجود: ${cart.productName}")
                require(product.quantity + 0.0001 >= cart.quantity) {
                    "الكمية المتوفرة غير كافية للصنف ${product.name} (المتاح: ${product.quantity})"
                }

                val unitPriceUsd = CurrencyConverter.toUsd(cart.unitPrice, cart.priceCurrency, rate)
                val unitCostUsd = CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val lineDiscUsd = CurrencyConverter.toUsd(cart.discountAmount, cart.priceCurrency, rate)
                val lineTotalUsd = (unitPriceUsd * cart.quantity - lineDiscUsd).coerceAtLeast(0.0)
                val lineCostUsd = unitCostUsd * cart.quantity
                val lineProfitUsd = lineTotalUsd - lineCostUsd

                subtotalUsd += lineTotalUsd
                totalCostUsd += lineCostUsd

                itemEntities += SalesInvoiceItemEntity(
                    invoiceId = idempotencyUuid,
                    productId = product.id,
                    productName = product.name,
                    unitName = cart.unitName,
                    quantity = cart.quantity,
                    unitPriceOriginal = cart.unitPrice,
                    priceCurrency = cart.priceCurrency.code,
                    unitPriceUsd = unitPriceUsd,
                    unitCostUsd = unitCostUsd,
                    discountUsd = lineDiscUsd,
                    lineTotalUsd = lineTotalUsd,
                    lineProfitUsd = lineProfitUsd,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )

                val newQty = (product.quantity - cart.quantity).coerceAtLeast(0.0)
                inventoryDao.updateProduct(
                    product.copy(
                        quantity = newQty,
                        lastSoldAt = now,
                        updatedAt = now
                    )
                )
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "SALE",
                        quantityDelta = -cart.quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = unitCostUsd,
                        referenceInvoiceId = idempotencyUuid,
                        note = "فاتورة بيع #$nextNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )

                if (newQty <= product.minAlertQuantity) {
                    systemDao.insertNotification(
                        NotificationEntity(
                            title = if (newQty <= 0.0) "نفد الصنف: ${product.name}" else "قرب نفاد: ${product.name}",
                            message = "الكمية المتبقية: $newQty ${product.retailUnit}",
                            type = "LOW_STOCK",
                            referenceId = product.id,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                    immediateLowStockAlerts += LowStockAlertItem(
                        productId = product.id,
                        productName = product.name,
                        remainingQty = newQty,
                        minAlertQuantity = product.minAlertQuantity,
                        unitName = product.retailUnit
                    )
                }
            }

            val discountUsd = CurrencyConverter.toUsd(invoiceDiscountInDisplayCurrency, displayCurrency, rate)
                .coerceIn(0.0, subtotalUsd)
            val totalUsd = (subtotalUsd - discountUsd).coerceAtLeast(0.0)
            val totalProfitUsd = totalUsd - totalCostUsd

            val paidUsd = when (paymentMethod) {
                PaymentMethodType.CASH -> totalUsd
                PaymentMethodType.CREDIT -> 0.0
                PaymentMethodType.PARTIAL -> CurrencyConverter.toUsd(paidAmountInDisplayCurrency, displayCurrency, rate)
                    .coerceIn(0.0, totalUsd)
            }
            val remainingUsd = (totalUsd - paidUsd).coerceAtLeast(0.0)
            val paymentStatus = when {
                remainingUsd <= 0.005 -> "PAID"
                paidUsd > 0.0 -> "PARTIAL"
                else -> "UNPAID"
            }

            if (remainingUsd > 0.005 && customerId == null) {
                error("يرجى اختيار زبون مسجل لتسجيل مبلغ الدين المتبقي")
            }

            if (customerId != null && remainingUsd > 0.005) {
                val cust = partyDao.getCustomerById(customerId) ?: error("الزبون غير موجود")
                val newBalance = cust.currentBalanceUsd + remainingUsd
                if (cust.creditLimitUsd != null && newBalance > cust.creditLimitUsd) {
                    error("تجاوز الزبون ${cust.name} سقف الدين المسموح (${cust.creditLimitUsd}$)")
                }
                partyDao.updateCustomer(cust.copy(currentBalanceUsd = newBalance, updatedAt = now))
                financeDao.insertDebt(
                    DebtEntity(
                        partyType = "CUSTOMER",
                        partyId = cust.id,
                        partyName = cust.name,
                        invoiceId = idempotencyUuid,
                        originalAmountUsd = remainingUsd,
                        paidAmountUsd = 0.0,
                        remainingAmountUsd = remainingUsd,
                        exchangeRateAtCreation = rate,
                        dueDateAt = debtDueDateAt,
                        status = "OPEN",
                        note = "متبقي فاتورة مبيع #$nextNumber",
                        createdAt = now,
                        createdBy = userId
                    )
                )
            }

            if (customerId != null && paidUsd > 0.005) {
                financeDao.insertPayment(
                    PaymentEntity(
                        partyType = "CUSTOMER",
                        partyId = customerId,
                        partyName = customerName,
                        direction = "IN",
                        amountOriginal = CurrencyConverter.fromUsd(paidUsd, displayCurrency, rate),
                        currency = displayCurrency.code,
                        exchangeRateAtCreation = rate,
                        amountUsd = paidUsd,
                        invoiceId = idempotencyUuid,
                        note = "دفعة فاتورة مبيع #$nextNumber",
                        userId = userId,
                        createdAt = now,
                        createdBy = userId
                    )
                )
            }

            val invoice = SalesInvoiceEntity(
                id = idempotencyUuid,
                invoiceNumber = nextNumber,
                customerId = customerId,
                customerName = customerName.ifBlank { "زبون نقدي" },
                saleType = salePriceMode.name,
                displayCurrency = displayCurrency.code,
                exchangeRateAtCreation = rate,
                subtotalUsd = subtotalUsd,
                discountUsd = discountUsd,
                totalUsd = totalUsd,
                paidUsd = paidUsd,
                remainingUsd = remainingUsd,
                totalCostUsd = totalCostUsd,
                totalProfitUsd = totalProfitUsd,
                paymentMethod = paymentMethod.name,
                paymentStatus = paymentStatus,
                notes = notes?.takeIf { it.isNotBlank() },
                userId = userId,
                userName = userName,
                createdAt = now,
                updatedAt = now,
                createdBy = userId
            )

            invoiceDao.insertSalesInvoice(invoice)
            invoiceDao.insertSalesInvoiceItems(itemEntities)
            val saleAnomaly = unusualActivityDetector.evaluateSale(
                invoiceNumber = nextNumber,
                subtotalUsd = subtotalUsd,
                discountUsd = discountUsd,
                totalUsd = totalUsd,
                totalCostUsd = totalCostUsd,
                userName = userName
            )
            pendingSaleAnomaly = saleAnomaly
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CREATE_SALE_INVOICE",
                    entityType = "sales_invoices",
                    entityId = invoice.id,
                    details = "فاتورة بيع #$nextNumber بمبلغ ${NumberFormatter.formatNumber(totalUsd, 2)}$ (${invoice.customerName})",
                    referenceCode = "#$nextNumber",
                    oldValue = if (discountUsd > 0.005) "قبل الخصم: ${NumberFormatter.formatNumber(subtotalUsd, 2)}$" else null,
                    newValue = "الصافي: ${NumberFormatter.formatNumber(totalUsd, 2)}$",
                    severity = saleAnomaly.severity,
                    isUnusual = saleAnomaly.isUnusual,
                    createdAt = now,
                    createdBy = userId
                )
            )
            if (saleAnomaly.isUnusual && saleAnomaly.alertTitle != null && saleAnomaly.alertMessage != null) {
                unusualActivityDetector.recordNotificationInTransaction(
                    title = saleAnomaly.alertTitle,
                    message = saleAnomaly.alertMessage,
                    type = "SECURITY_ALERT",
                    referenceId = invoice.id,
                    userId = userId
                )
            }
            invoice to itemEntities
        }
        if (immediateLowStockAlerts.isNotEmpty()) {
            localAlertNotifier.notifyImmediateLowStock(immediateLowStockAlerts)
        }
        pendingSaleAnomaly?.let { anomaly ->
            if (anomaly.isUnusual && anomaly.alertTitle != null && anomaly.alertMessage != null) {
                unusualActivityDetector.notifyLocalOnly(
                    title = anomaly.alertTitle,
                    message = anomaly.alertMessage,
                    isCritical = anomaly.severity == "CRITICAL"
                )
            }
        }
        result
    }

    /**
     * Atomic Purchase Invoice: increases stock, updates Weighted Average Cost (WAC),
     * logs stock movements, and records supplier balance/debt.
     */
    suspend fun completePurchase(
        lines: List<PurchaseLineInput>,
        supplierId: String?,
        supplierName: String,
        displayCurrency: CurrencyCode,
        paymentMethod: PaymentMethodType,
        paidAmountInDisplayCurrency: Double,
        discountInDisplayCurrency: Double,
        notes: String?,
        userId: String,
        userName: String,
        debtDueDateAt: Long? = null
    ): Result<PurchaseInvoiceEntity> = runCatching {
        require(lines.isNotEmpty()) { "أضف صنفاً واحداً على الأقل لفاتورة الشراء" }
        require(
            paidAmountInDisplayCurrency.isFinite() && paidAmountInDisplayCurrency >= 0.0 &&
                discountInDisplayCurrency.isFinite() && discountInDisplayCurrency >= 0.0
        ) { "قيم الدفع أو الخصم غير صالحة" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()
        val invoiceId = UUID.randomUUID().toString()

        db.withTransaction {
            val nextNumber = invoiceDao.getMaxPurchaseInvoiceNumber() + 1L
            var subtotalUsd = 0.0
            val itemEntities = mutableListOf<PurchaseInvoiceItemEntity>()

            val existingCategories = inventoryDao.getCategoriesOnce().toMutableList()
            val pendingCreatedProductsByKey = mutableMapOf<String, ProductEntity>()
            val usedInternalCodes = inventoryDao.getAllInternalCodesOnce().toMutableSet()
            var nextInternalSeq = usedInternalCodes.size + 1
            fun nextInternalCode(): String {
                while (true) {
                    val code = "MM-${nextInternalSeq.toString().padStart(6, '0')}"
                    nextInternalSeq++
                    if (usedInternalCodes.add(code)) return code
                }
            }

            suspend fun resolveCategoryForNewProduct(spec: NewPurchaseProductSpec): String {
                val explicitCatId = spec.categoryId?.takeIf { id -> existingCategories.any { it.id == id } }
                if (explicitCatId != null) return explicitCatId

                val newCatRaw = spec.newCategoryName?.trim()?.takeIf { it.isNotBlank() }
                if (newCatRaw != null) {
                    val normNew = NumberFormatter.normalizeArabicForSearch(newCatRaw)
                    existingCategories.firstOrNull {
                        NumberFormatter.normalizeArabicForSearch(it.name) == normNew
                    }?.let { return it.id }

                    val createdCat = CategoryEntity(
                        name = newCatRaw,
                        colorHex = "#1C377E",
                        sortOrder = existingCategories.size + 1,
                        createdAt = now,
                        updatedAt = now,
                        createdBy = userId
                    )
                    inventoryDao.insertCategory(createdCat)
                    existingCategories += createdCat
                    return createdCat.id
                }

                existingCategories.firstOrNull()?.let { return it.id }
                val defaultCat = CategoryEntity(
                    name = "عام",
                    colorHex = "#1C377E",
                    sortOrder = 1,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )
                inventoryDao.insertCategory(defaultCat)
                existingCategories += defaultCat
                return defaultCat.id
            }

            for ((lineIdx, line) in lines.withIndex()) {
                require(line.quantity.isFinite() && line.quantity > 0.0) { "الكمية المشتراة يجب أن تكون أكبر من صفر" }
                require(line.unitCostOriginal.isFinite() && line.unitCostOriginal >= 0.0) { "سعر التكلفة غير صالح" }

                val resolvedSpec = line.newProductSpec
                val product: ProductEntity = if (resolvedSpec != null) {
                    val cleanName = resolvedSpec.name.trim()
                    require(cleanName.isNotBlank()) { "يرجى إدخال اسم الصنف المراد تعريفه" }
                    val cleanBarcode = resolvedSpec.barcode?.trim()?.takeIf { it.isNotBlank() }
                    val cacheKey = cleanBarcode?.lowercase() ?: NumberFormatter.normalizeArabicForSearch(cleanName)

                    val alreadyInDb = (if (cleanBarcode != null) inventoryDao.getProductByBarcode(cleanBarcode) else null)
                        ?: pendingCreatedProductsByKey[cacheKey]

                    if (alreadyInDb != null) {
                        alreadyInDb
                    } else {
                        val catId = resolveCategoryForNewProduct(resolvedSpec)
                        val safeRetail = resolvedSpec.retailPrice.coerceAtLeast(0.0)
                        val safeWholesale = resolvedSpec.wholesalePrice.coerceAtLeast(0.0)
                            .let { if (it > 0.0) it else safeRetail }
                        val createdProd = ProductEntity(
                            id = line.productId.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                            name = cleanName,
                            sku = "MAMO-${(now + lineIdx).toString().takeLast(6)}",
                            barcode = cleanBarcode,
                            internalCode = nextInternalCode(),
                            categoryId = catId,
                            retailUnit = resolvedSpec.retailUnit.ifBlank { "قطعة" },
                            wholesaleUnit = resolvedSpec.wholesaleUnit.ifBlank { "كرتونة" },
                            purchasePrice = line.unitCostOriginal,
                            purchaseCurrency = line.costCurrency.code,
                            wholesalePrice = safeWholesale,
                            wholesaleCurrency = resolvedSpec.wholesaleCurrency.code,
                            retailPrice = safeRetail,
                            retailCurrency = resolvedSpec.retailCurrency.code,
                            quantity = 0.0,
                            minAlertQuantity = resolvedSpec.minAlertQuantity.coerceAtLeast(0.0),
                            defaultSupplierId = supplierId,
                            createdAt = now,
                            updatedAt = now,
                            createdBy = userId
                        )
                        inventoryDao.insertProduct(createdProd)
                        pendingCreatedProductsByKey[cacheKey] = createdProd
                        systemDao.insertAuditLog(
                            AuditLogEntity(
                                userId = userId,
                                userName = userName,
                                actionType = "CREATE_PRODUCT_FROM_PURCHASE",
                                entityType = "products",
                                entityId = createdProd.id,
                                details = "تعريف صنف جديد من فاتورة الشراء #$nextNumber: ${createdProd.name} [${createdProd.internalCode}]",
                                referenceCode = createdProd.internalCode,
                                newValue = "شراء ${line.unitCostOriginal} | مفرق $safeRetail",
                                createdAt = now,
                                createdBy = userId
                            )
                        )
                        createdProd
                    }
                } else {
                    inventoryDao.getProductById(line.productId) ?: error("الصنف غير موجود في المخزون")
                }

                val incomingUnitCostUsd = CurrencyConverter.toUsd(line.unitCostOriginal, line.costCurrency, rate)
                val existingUnitCostUsd = CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )

                val newWacUsd = if (product.quantity <= 0.0) {
                    incomingUnitCostUsd
                } else {
                    ProfitEngine.calculateWeightedAverageCostUsd(
                        currentQty = product.quantity,
                        currentUnitCostUsd = existingUnitCostUsd,
                        addedQty = line.quantity,
                        addedUnitCostUsd = incomingUnitCostUsd
                    )
                }
                val newWacInProductCurr = CurrencyConverter.fromUsd(
                    newWacUsd,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val newQty = product.quantity + line.quantity
                val lineTotalUsd = incomingUnitCostUsd * line.quantity
                subtotalUsd += lineTotalUsd

                val finalRetailPrice = line.updatedRetailPrice?.coerceAtLeast(0.0) ?: product.retailPrice
                val finalRetailCurrency = line.updatedRetailCurrency?.code ?: product.retailCurrency
                val finalWholesalePrice = line.updatedWholesalePrice?.coerceAtLeast(0.0) ?: product.wholesalePrice
                val finalWholesaleCurrency = line.updatedWholesaleCurrency?.code ?: product.wholesaleCurrency

                val updatedProduct = product.copy(
                    quantity = newQty,
                    purchasePrice = newWacInProductCurr,
                    retailPrice = finalRetailPrice,
                    retailCurrency = finalRetailCurrency,
                    wholesalePrice = finalWholesalePrice,
                    wholesaleCurrency = finalWholesaleCurrency,
                    defaultSupplierId = supplierId ?: product.defaultSupplierId,
                    updatedAt = now
                )
                inventoryDao.updateProduct(updatedProduct)
                pendingCreatedProductsByKey.entries
                    .filter { it.value.id == updatedProduct.id }
                    .forEach { it.setValue(updatedProduct) }

                if (resolvedSpec != null ||
                    kotlin.math.abs(product.purchasePrice - newWacInProductCurr) > 0.0001 ||
                    kotlin.math.abs(product.retailPrice - finalRetailPrice) > 0.0001 ||
                    kotlin.math.abs(product.wholesalePrice - finalWholesalePrice) > 0.0001
                ) {
                    inventoryDao.insertPriceHistory(
                        ProductPriceEntity(
                            productId = updatedProduct.id,
                            purchasePrice = updatedProduct.purchasePrice,
                            purchaseCurrency = updatedProduct.purchaseCurrency,
                            wholesalePrice = updatedProduct.wholesalePrice,
                            wholesaleCurrency = updatedProduct.wholesaleCurrency,
                            retailPrice = updatedProduct.retailPrice,
                            retailCurrency = updatedProduct.retailCurrency,
                            exchangeRateAtChange = rate,
                            reason = if (resolvedSpec != null) {
                                "تعريف صنف من فاتورة شراء #$nextNumber"
                            } else {
                                "تحديث متوسط التكلفة من فاتورة شراء #$nextNumber"
                            },
                            createdAt = now,
                            updatedAt = now,
                            createdBy = userId
                        )
                    )
                }

                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "PURCHASE",
                        quantityDelta = line.quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = incomingUnitCostUsd,
                        referenceInvoiceId = invoiceId,
                        note = "فاتورة شراء #$nextNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )
                itemEntities += PurchaseInvoiceItemEntity(
                    invoiceId = invoiceId,
                    productId = product.id,
                    productName = product.name,
                    unitName = product.retailUnit,
                    quantity = line.quantity,
                    unitCostOriginal = line.unitCostOriginal,
                    costCurrency = line.costCurrency.code,
                    unitCostUsd = incomingUnitCostUsd,
                    lineTotalUsd = lineTotalUsd,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )
            }

            val discountUsd = CurrencyConverter.toUsd(discountInDisplayCurrency, displayCurrency, rate)
                .coerceIn(0.0, subtotalUsd)
            val totalUsd = (subtotalUsd - discountUsd).coerceAtLeast(0.0)
            val paidUsd = when (paymentMethod) {
                PaymentMethodType.CASH -> totalUsd
                PaymentMethodType.CREDIT -> 0.0
                PaymentMethodType.PARTIAL -> CurrencyConverter.toUsd(paidAmountInDisplayCurrency, displayCurrency, rate)
                    .coerceIn(0.0, totalUsd)
            }
            val remainingUsd = (totalUsd - paidUsd).coerceAtLeast(0.0)
            val paymentStatus = when {
                remainingUsd <= 0.005 -> "PAID"
                paidUsd > 0.0 -> "PARTIAL"
                else -> "UNPAID"
            }

            if (supplierId != null && remainingUsd > 0.005) {
                val sup = partyDao.getSupplierById(supplierId) ?: error("المورّد غير موجود")
                partyDao.updateSupplier(sup.copy(currentBalanceUsd = sup.currentBalanceUsd + remainingUsd, updatedAt = now))
                financeDao.insertDebt(
                    DebtEntity(
                        partyType = "SUPPLIER",
                        partyId = sup.id,
                        partyName = sup.name,
                        invoiceId = invoiceId,
                        originalAmountUsd = remainingUsd,
                        paidAmountUsd = 0.0,
                        remainingAmountUsd = remainingUsd,
                        exchangeRateAtCreation = rate,
                        dueDateAt = debtDueDateAt,
                        status = "OPEN",
                        note = "متبقي فاتورة شراء #$nextNumber",
                        createdAt = now,
                        createdBy = userId
                    )
                )
            }

            val invoice = PurchaseInvoiceEntity(
                id = invoiceId,
                invoiceNumber = nextNumber,
                supplierId = supplierId,
                supplierName = supplierName.ifBlank { "مورد عام" },
                displayCurrency = displayCurrency.code,
                exchangeRateAtCreation = rate,
                subtotalUsd = subtotalUsd,
                discountUsd = discountUsd,
                totalUsd = totalUsd,
                paidUsd = paidUsd,
                remainingUsd = remainingUsd,
                paymentMethod = paymentMethod.name,
                paymentStatus = paymentStatus,
                notes = notes?.takeIf { it.isNotBlank() },
                userId = userId,
                userName = userName,
                createdAt = now,
                updatedAt = now,
                createdBy = userId
            )
            invoiceDao.insertPurchaseInvoice(invoice)
            invoiceDao.insertPurchaseInvoiceItems(itemEntities)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CREATE_PURCHASE_INVOICE",
                    entityType = "purchase_invoices",
                    entityId = invoiceId,
                    details = "فاتورة شراء #$nextNumber بمبلغ ${NumberFormatter.formatNumber(totalUsd, 2)}$",
                    createdAt = now,
                    createdBy = userId
                )
            )
            invoice
        }
    }

    suspend fun processReturn(
        isSaleReturn: Boolean,
        originalInvoiceId: String,
        productId: String,
        quantity: Double,
        reason: String?,
        userId: String,
        userName: String
    ): Result<ReturnEntity> = runCatching {
        require(quantity.isFinite() && quantity > 0.0) { "كمية المرتجع يجب أن تكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()

        db.withTransaction {
            val product = inventoryDao.getProductById(productId) ?: error("الصنف غير موجود")
            val retNumber = invoiceDao.getMaxReturnNumber() + 1L

            if (isSaleReturn) {
                val saleInv = invoiceDao.getSalesInvoiceById(originalInvoiceId) ?: error("فاتورة المبيع غير موجودة")
                require(!saleInv.isCancelled) { "لا يمكن تسجيل مرتجع لفاتورة ملغاة" }
                val saleItem = invoiceDao.getSalesInvoiceItems(originalInvoiceId).firstOrNull { it.productId == productId }
                    ?: error("هذا الصنف غير موجود ضمن الفاتورة")
                val priorSaleReturns = invoiceDao.getReturnsByInvoiceId(originalInvoiceId)
                    .filter { it.returnType == "SALE_RETURN" }
                val alreadyReturnedItemQty = priorSaleReturns
                    .filter { it.productId == productId }
                    .sumOf { it.quantity }
                val maxReturnableQty = (saleItem.quantity - alreadyReturnedItemQty).coerceAtLeast(0.0)
                require(quantity <= maxReturnableQty + 0.0001) {
                    "الكمية المطلوب إرجاعها تتجاوز المتاح للإرجاع من الفاتورة ($maxReturnableQty)"
                }

                val baseLineUnitUsd = if (saleItem.quantity > 0.0001) {
                    saleItem.lineTotalUsd / saleItem.quantity
                } else {
                    saleItem.unitPriceUsd
                }
                val invoiceNetFactor = if (saleInv.subtotalUsd > 0.0001) {
                    (saleInv.totalUsd / saleInv.subtotalUsd).coerceIn(0.0, 1.0)
                } else 1.0
                val unitAmountUsd = (baseLineUnitUsd * invoiceNetFactor).coerceAtLeast(0.0)
                val alreadyReturnedTotalUsd = priorSaleReturns.sumOf { it.totalAmountUsd }
                val remainingInvoiceNetUsd = (saleInv.totalUsd - alreadyReturnedTotalUsd).coerceAtLeast(0.0)
                val totalAmountUsd = (unitAmountUsd * quantity).coerceAtMost(remainingInvoiceNetUsd)

                val newQty = product.quantity + quantity
                inventoryDao.updateProduct(product.copy(quantity = newQty, updatedAt = now))
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "SALE_RETURN",
                        quantityDelta = quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = saleItem.unitCostUsd,
                        referenceInvoiceId = originalInvoiceId,
                        note = "مرتجع مبيع #$retNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )
                var debtReductionApplied = 0.0
                val linkedDebts = financeDao.getDebtsByInvoiceId(originalInvoiceId)
                    .filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" && it.remainingAmountUsd > 0.0 }
                var remainingReturnToOffset = totalAmountUsd
                for (d in linkedDebts) {
                    if (remainingReturnToOffset <= 0.005) break
                    val dec = remainingReturnToOffset.coerceAtMost(d.remainingAmountUsd)
                    val newRem = (d.remainingAmountUsd - dec).coerceAtLeast(0.0)
                    val newStatus = when {
                        newRem <= 0.005 -> "SETTLED"
                        d.paidAmountUsd > 0.005 -> "PARTIAL"
                        else -> d.status
                    }
                    financeDao.updateDebt(
                        d.copy(
                            remainingAmountUsd = newRem,
                            status = newStatus,
                            note = "${d.note.orEmpty()} | خصم مرتجع #$retNumber".trim(' ', '|'),
                            updatedAt = now
                        )
                    )
                    debtReductionApplied += dec
                    remainingReturnToOffset -= dec
                }

                saleInv.customerId?.let { cid ->
                    val balanceDelta = if (linkedDebts.isNotEmpty()) debtReductionApplied else 0.0
                    if (balanceDelta > 0.005) {
                        partyDao.getCustomerById(cid)?.let { cust ->
                            partyDao.updateCustomer(
                                cust.copy(
                                    currentBalanceUsd = (cust.currentBalanceUsd - balanceDelta).coerceAtLeast(0.0),
                                    updatedAt = now
                                )
                            )
                        }
                    }
                }

                // Deduct refunded cash from cash box when return exceeds open invoice debt
                if (remainingReturnToOffset > 0.005) {
                    val linkedPayments = financeDao.getPaymentsByInvoiceId(originalInvoiceId)
                    val priorDebtCollectionsIn = linkedPayments
                        .filter { it.direction == "IN" && !CashBasisProfitEngine.isInitialInvoicePayment(it) }
                        .sumOf { it.amountUsd }
                    val priorCashRefundsOut = linkedPayments
                        .filter { it.direction == "OUT" && it.partyType == "CUSTOMER" }
                        .sumOf { it.amountUsd }
                    val maxCashRefundable = (saleInv.paidUsd + priorDebtCollectionsIn - priorCashRefundsOut)
                        .coerceAtLeast(0.0)
                    val cashRefundUsd = remainingReturnToOffset.coerceAtMost(maxCashRefundable)
                    if (cashRefundUsd > 0.005) {
                        val dispCurr = CurrencyCode.fromCode(saleInv.displayCurrency)
                        financeDao.insertPayment(
                            PaymentEntity(
                                partyType = "CUSTOMER",
                                partyId = saleInv.customerId ?: "CASH_CUSTOMER",
                                partyName = saleInv.customerName,
                                direction = "OUT",
                                amountOriginal = CurrencyConverter.fromUsd(cashRefundUsd, dispCurr, rate),
                                currency = dispCurr.code,
                                exchangeRateAtCreation = rate,
                                amountUsd = cashRefundUsd,
                                invoiceId = originalInvoiceId,
                                note = "رد نقدي مرتجع مبيع #$retNumber",
                                userId = userId,
                                createdAt = now,
                                createdBy = userId
                            )
                        )
                    }
                }

                val ret = ReturnEntity(
                    returnNumber = retNumber,
                    returnType = "SALE_RETURN",
                    originalInvoiceId = originalInvoiceId,
                    partyId = saleInv.customerId,
                    partyName = saleInv.customerName,
                    productId = product.id,
                    productName = product.name,
                    quantity = quantity,
                    unitAmountUsd = unitAmountUsd,
                    totalAmountUsd = totalAmountUsd,
                    exchangeRateAtCreation = rate,
                    reason = reason,
                    userId = userId,
                    userName = userName,
                    createdAt = now,
                    createdBy = userId
                )
                invoiceDao.insertReturn(ret)
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "SALE_RETURN",
                        entityType = "returns",
                        entityId = ret.id,
                        details = "مرتجع مبيع #$retNumber للصنف ${product.name} (${quantity})",
                        referenceCode = "RET-$retNumber",
                        oldValue = "فاتورة #${saleInv.invoiceNumber}",
                        newValue = "مرتجع $quantity (${NumberFormatter.formatNumber(totalAmountUsd, 2)}$)",
                        severity = "WARNING",
                        createdAt = now,
                        createdBy = userId
                    )
                )
                ret
            } else {
                val purInv = invoiceDao.getPurchaseInvoiceById(originalInvoiceId) ?: error("فاتورة الشراء غير موجودة")
                require(product.quantity >= quantity) { "الكمية في المخزون أقل من كمية مرتجع الشراء" }
                val purItem = invoiceDao.getPurchaseInvoiceItems(originalInvoiceId).firstOrNull { it.productId == productId }
                val unitAmountUsd = purItem?.unitCostUsd ?: CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val totalAmountUsd = unitAmountUsd * quantity
                val newQty = product.quantity - quantity
                inventoryDao.updateProduct(product.copy(quantity = newQty, updatedAt = now))
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        movementType = "PURCHASE_RETURN",
                        quantityDelta = -quantity,
                        quantityBefore = product.quantity,
                        quantityAfter = newQty,
                        unitCostUsd = unitAmountUsd,
                        referenceInvoiceId = originalInvoiceId,
                        note = "مرتجع شراء #$retNumber",
                        userId = userId,
                        userName = userName,
                        createdAt = now,
                        createdBy = userId
                    )
                )
                purInv.supplierId?.let { sid ->
                    partyDao.getSupplierById(sid)?.let { sup ->
                        partyDao.updateSupplier(
                            sup.copy(
                                currentBalanceUsd = (sup.currentBalanceUsd - totalAmountUsd).coerceAtLeast(0.0),
                                updatedAt = now
                            )
                        )
                    }
                }
                val ret = ReturnEntity(
                    returnNumber = retNumber,
                    returnType = "PURCHASE_RETURN",
                    originalInvoiceId = originalInvoiceId,
                    partyId = purInv.supplierId,
                    partyName = purInv.supplierName,
                    productId = product.id,
                    productName = product.name,
                    quantity = quantity,
                    unitAmountUsd = unitAmountUsd,
                    totalAmountUsd = totalAmountUsd,
                    exchangeRateAtCreation = rate,
                    reason = reason,
                    userId = userId,
                    userName = userName,
                    createdAt = now,
                    createdBy = userId
                )
                invoiceDao.insertReturn(ret)
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        userId = userId,
                        userName = userName,
                        actionType = "PURCHASE_RETURN",
                        entityType = "returns",
                        entityId = ret.id,
                        details = "مرتجع شراء #$retNumber للصنف ${product.name} (${quantity})",
                        createdAt = now,
                        createdBy = userId
                    )
                )
                ret
            }
        }
    }

    suspend fun cancelSalesInvoice(invoiceId: String, userId: String, userName: String): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val invoice = invoiceDao.getSalesInvoiceById(invoiceId) ?: error("الفاتورة غير موجودة")
            require(!invoice.isCancelled) { "الفاتورة ملغاة مسبقاً" }
            val items = invoiceDao.getSalesInvoiceItems(invoiceId)

            items.forEach { item ->
                inventoryDao.getProductById(item.productId)?.let { product ->
                    val newQty = product.quantity + item.quantity
                    inventoryDao.updateProduct(product.copy(quantity = newQty, updatedAt = now))
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = product.id,
                            productName = product.name,
                            movementType = "CANCEL_REVERSAL",
                            quantityDelta = item.quantity,
                            quantityBefore = product.quantity,
                            quantityAfter = newQty,
                            unitCostUsd = item.unitCostUsd,
                            referenceInvoiceId = invoice.id,
                            note = "إلغاء فاتورة بيع #${invoice.invoiceNumber}",
                            userId = userId,
                            userName = userName,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                }
            }

            val linkedDebts = financeDao.getDebtsByInvoiceId(invoice.id)
                .filter { it.partyType == "CUSTOMER" }
            val actualOpenDebtUsd = linkedDebts.sumOf { it.remainingAmountUsd }
            linkedDebts.forEach { d ->
                financeDao.updateDebt(
                    d.copy(
                        remainingAmountUsd = 0.0,
                        status = "SETTLED",
                        isDeleted = true,
                        note = "${d.note.orEmpty()} | ملغاة بإلغاء الفاتورة".trim(' ', '|'),
                        updatedAt = now
                    )
                )
            }
            val balanceOffset = if (linkedDebts.isNotEmpty()) actualOpenDebtUsd else invoice.remainingUsd
            if (invoice.customerId != null && balanceOffset > 0.005) {
                partyDao.getCustomerById(invoice.customerId)?.let { cust ->
                    partyDao.updateCustomer(
                        cust.copy(
                            currentBalanceUsd = (cust.currentBalanceUsd - balanceOffset).coerceAtLeast(0.0),
                            updatedAt = now
                        )
                    )
                }
            }

            invoiceDao.updateSalesInvoice(invoice.copy(isCancelled = true, updatedAt = now))
            val cancelTitle = "تنبيه: إلغاء فاتورة مبيع (#${invoice.invoiceNumber})"
            val cancelMsg = "ألغى $userName فاتورة البيع #${invoice.invoiceNumber} بقيمة ${NumberFormatter.formatNumber(invoice.totalUsd, 2)}$ وأعاد الأصناف للمخزون."
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CANCEL_SALE_INVOICE",
                    entityType = "sales_invoices",
                    entityId = invoice.id,
                    details = "إلغاء فاتورة بيع #${invoice.invoiceNumber} وإرجاع الكميات للمخزون",
                    referenceCode = "#${invoice.invoiceNumber}",
                    oldValue = "نشطة (${NumberFormatter.formatNumber(invoice.totalUsd, 2)}$)",
                    newValue = "ملغاة",
                    severity = "CRITICAL",
                    isUnusual = true,
                    createdAt = now,
                    createdBy = userId
                )
            )
            unusualActivityDetector.recordNotificationInTransaction(
                title = cancelTitle,
                message = cancelMsg,
                type = "SECURITY_ALERT",
                referenceId = invoice.id,
                userId = userId
            )
            cancelTitle to cancelMsg
        }
        unusualActivityDetector.notifyLocalOnly(
            title = "تنبيه: إلغاء فاتورة مبيع",
            message = "تم إلغاء فاتورة مبيع وإرجاع كمياتها للمخزون بواسطة $userName.",
            isCritical = true
        )
    }

    // Customers & Suppliers
    suspend fun saveCustomer(
        name: String,
        phone: String?,
        address: String?,
        creditLimitUsd: Double?,
        userId: String
    ): Result<CustomerEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم الزبون" }
        require(creditLimitUsd == null || (creditLimitUsd.isFinite() && creditLimitUsd >= 0.0)) {
            "سقف الدين غير صالح"
        }
        val customer = CustomerEntity(
            name = name.trim(),
            phone = phone?.trim()?.takeIf { it.isNotBlank() },
            address = address?.trim()?.takeIf { it.isNotBlank() },
            creditLimitUsd = creditLimitUsd?.takeIf { it > 0.0 },
            createdBy = userId
        )
        partyDao.insertCustomer(customer)
        customer
    }

    suspend fun updateCustomerCreditLimit(
        customerId: String,
        newLimitUsd: Double?,
        userId: String
    ): Result<CustomerEntity> = runCatching {
        require(newLimitUsd == null || (newLimitUsd.isFinite() && newLimitUsd >= 0.0)) {
            "سقف الدين غير صالح"
        }
        val existing = partyDao.getCustomerById(customerId)
            ?: error("الزبون غير موجود")
        val updated = existing.copy(
            creditLimitUsd = newLimitUsd?.takeIf { it > 0.0 },
            updatedAt = System.currentTimeMillis()
        )
        partyDao.updateCustomer(updated)
        updated
    }

    suspend fun saveSupplier(
        name: String,
        phone: String?,
        address: String?,
        userId: String
    ): Result<SupplierEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم المورّد" }
        val supplier = SupplierEntity(
            name = name.trim(),
            phone = phone?.trim()?.takeIf { it.isNotBlank() },
            address = address?.trim()?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        partyDao.insertSupplier(supplier)
        supplier
    }

    suspend fun deleteSupplier(
        supplierId: String,
        userId: String,
        userName: String
    ): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val supplier = partyDao.getSupplierById(supplierId)
                ?: error("المورّد غير موجود")
            val openDebts = financeDao.getOpenDebtsForParty(supplierId)
                .filter { it.partyType == "SUPPLIER" && it.remainingAmountUsd > 0.005 }
            val debtAmountUsd = maxOf(
                supplier.currentBalanceUsd,
                openDebts.sumOf { it.remainingAmountUsd }
            )
            require(debtAmountUsd <= 0.005) {
                "لا يمكن حذف المورّد «${supplier.name}» لأن عليه ديناً مفتوحاً بقيمة ${NumberFormatter.formatNumber(debtAmountUsd, 2)}$؛ يرجى سداده أولاً."
            }

            partyDao.softDeleteSupplier(supplierId, now)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DELETE_SUPPLIER",
                    entityType = "suppliers",
                    entityId = supplierId,
                    details = "أرشفة/حذف المورّد: ${supplier.name}",
                    createdAt = now,
                    createdBy = userId
                )
            )
        }
    }

    suspend fun updateDebtDueDate(debtId: String, dueDateAt: Long?): Result<Unit> = runCatching {
        financeDao.updateDebtDueDate(debtId, dueDateAt)
    }

    suspend fun recordDebtPayment(
        debtId: String,
        amountOriginal: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String,
        userName: String
    ): Result<Unit> = runCatching {
        require(amountOriginal.isFinite() && amountOriginal > 0.0) { "المبلغ المدفوع يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amountOriginal, currency, rate)
        val now = System.currentTimeMillis()

        db.withTransaction {
            val debt = financeDao.getDebtById(debtId) ?: error("سجل الدين غير موجود")
            require(debt.remainingAmountUsd > 0.005 && debt.status != "SETTLED") {
                "هذا الدين مسدد بالكامل مسبقاً"
            }
            val appliedUsd = amountUsd.coerceAtMost(debt.remainingAmountUsd)
            val newPaid = debt.paidAmountUsd + appliedUsd
            val newRem = (debt.remainingAmountUsd - appliedUsd).coerceAtLeast(0.0)
            val newStatus = if (newRem <= 0.005) "SETTLED" else "PARTIAL"

            financeDao.updateDebt(
                debt.copy(
                    paidAmountUsd = newPaid,
                    remainingAmountUsd = newRem,
                    status = newStatus,
                    updatedAt = now
                )
            )
            if (debt.partyType == "CUSTOMER") {
                partyDao.getCustomerById(debt.partyId)?.let { c ->
                    partyDao.updateCustomer(
                        c.copy(currentBalanceUsd = (c.currentBalanceUsd - appliedUsd).coerceAtLeast(0.0), updatedAt = now)
                    )
                }
            } else {
                partyDao.getSupplierById(debt.partyId)?.let { s ->
                    partyDao.updateSupplier(
                        s.copy(currentBalanceUsd = (s.currentBalanceUsd - appliedUsd).coerceAtLeast(0.0), updatedAt = now)
                    )
                }
            }
            financeDao.insertPayment(
                PaymentEntity(
                    partyType = debt.partyType,
                    partyId = debt.partyId,
                    partyName = debt.partyName,
                    direction = if (debt.partyType == "CUSTOMER") "IN" else "OUT",
                    amountOriginal = amountOriginal,
                    currency = currency.code,
                    exchangeRateAtCreation = rate,
                    amountUsd = appliedUsd,
                    invoiceId = debt.invoiceId,
                    note = note?.takeIf { it.isNotBlank() } ?: "سداد دين",
                    userId = userId,
                    createdAt = now,
                    createdBy = userId
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DEBT_PAYMENT",
                    entityType = "debts",
                    entityId = debt.id,
                    details = "دفعة سداد دين (${debt.partyName}): ${NumberFormatter.formatNumber(appliedUsd, 2)}$",
                    createdAt = now,
                    createdBy = userId
                )
            )
        }
    }

    suspend fun addExpense(
        category: String,
        amount: Double,
        currency: CurrencyCode,
        isOperatingLoss: Boolean,
        receiptUri: String?,
        note: String?,
        userId: String,
        userName: String,
        paymentMethod: String = "CASH",
        attachmentName: String? = null,
        expenseDateAt: Long = System.currentTimeMillis()
    ): Result<ExpenseEntity> = runCatching {
        require(amount.isFinite() && amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate(expenseDateAt)
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val expense = ExpenseEntity(
            category = category,
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            isOperatingLoss = isOperatingLoss,
            receiptImageUri = receiptUri,
            attachmentName = attachmentName?.takeIf { it.isNotBlank() },
            paymentMethod = paymentMethod,
            recordedByName = userName,
            note = note?.takeIf { it.isNotBlank() },
            expenseDateAt = expenseDateAt,
            createdBy = userId
        )
        db.withTransaction {
            financeDao.insertExpense(expense)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "ADD_EXPENSE",
                    entityType = "expenses",
                    entityId = expense.id,
                    details = "تسجيل مصروف ($category): ${NumberFormatter.formatNumber(amountUsd, 2)}$",
                    createdBy = userId
                )
            )
        }
        expense
    }

    suspend fun addOwnerWithdrawal(
        amount: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String,
        userName: String,
        paymentMethod: String = "CASH",
        withdrawalDateAt: Long = System.currentTimeMillis()
    ): Result<OwnerWithdrawalEntity> = runCatching {
        require(amount.isFinite() && amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate(withdrawalDateAt)
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val entry = OwnerWithdrawalEntity(
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            paymentMethod = paymentMethod,
            recordedByName = userName,
            note = note?.takeIf { it.isNotBlank() },
            withdrawalDateAt = withdrawalDateAt,
            createdBy = userId
        )
        db.withTransaction {
            financeDao.insertWithdrawal(entry)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "OWNER_WITHDRAWAL",
                    entityType = "owner_withdrawals",
                    entityId = entry.id,
                    details = "سحب شخصي لصاحب المتجر: ${NumberFormatter.formatNumber(amountUsd, 2)}$",
                    createdBy = userId
                )
            )
        }
        entry
    }

    suspend fun addCapitalEntry(
        entryType: String,
        amount: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String,
        userName: String = "الإدارة",
        paymentMethod: String = "CASH"
    ): Result<CapitalEntity> = runCatching {
        require(amount.isFinite() && amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val entry = CapitalEntity(
            entryType = entryType,
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            paymentMethod = paymentMethod,
            recordedByName = userName,
            note = note?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        db.withTransaction {
            financeDao.insertCapital(entry)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "CAPITAL_ENTRY",
                    entityType = "capital",
                    entityId = entry.id,
                    details = "حركة رأس مال ($entryType): ${NumberFormatter.formatNumber(amountUsd, 2)}$",
                    createdBy = userId
                )
            )
        }
        entry
    }

    suspend fun addOtherAsset(
        name: String,
        assetType: String,
        amount: Double,
        currency: CurrencyCode,
        note: String?,
        userId: String,
        userName: String
    ): Result<OtherAssetEntity> = runCatching {
        require(name.isNotBlank()) { "يرجى إدخال اسم الأصل" }
        require(amount.isFinite() && amount >= 0.0) { "القيمة غير صالحة" }
        val rate = resolveRateForDate()
        val amountUsd = CurrencyConverter.toUsd(amount, currency, rate)
        val entity = OtherAssetEntity(
            name = name.trim(),
            assetType = assetType,
            amountOriginal = amount,
            currency = currency.code,
            exchangeRateAtCreation = rate,
            amountUsd = amountUsd,
            note = note?.takeIf { it.isNotBlank() },
            createdBy = userId
        )
        db.withTransaction {
            comprehensiveDao.insertOtherAsset(entity)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "ADD_OTHER_ASSET",
                    entityType = "other_assets",
                    entityId = entity.id,
                    details = "إضافة أصل متجر (${entity.name}): ${NumberFormatter.formatNumber(amountUsd, 2)}$",
                    createdBy = userId
                )
            )
        }
        entity
    }

    suspend fun deleteOtherAsset(id: String, userId: String, userName: String): Result<Unit> = runCatching {
        db.withTransaction {
            comprehensiveDao.softDeleteOtherAsset(id)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DELETE_OTHER_ASSET",
                    entityType = "other_assets",
                    entityId = id,
                    details = "حذف أصل من قائمة الأصول",
                    createdBy = userId
                )
            )
        }
    }

    /**
     * Physical Warehouse Stocktaking:
     * - applyReconciliation = false -> PREVIEW_ONLY (saves audit snapshot without modifying live inventory)
     * - applyReconciliation = true  -> RECONCILED (updates product.quantity atomically + inserts STOCKTAKE_ADJUST movements)
     */
    suspend fun saveStocktakeSession(
        title: String,
        lines: List<StocktakeLineInput>,
        applyReconciliation: Boolean,
        note: String?,
        userId: String,
        userName: String
    ): Result<StocktakeSessionEntity> = runCatching {
        require(lines.isNotEmpty()) { "لا توجد أصناف للجرد" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()
        val sessionId = UUID.randomUUID().toString()

        val lowStockAlerts = mutableListOf<LowStockAlertItem>()
        var pendingStocktakeAnomaly: com.example.core.security.AnomalyEvaluation? = null

        val sessionResult = db.withTransaction {
            var matchedCount = 0
            var varianceCount = 0
            var shortageUsd = 0.0
            var surplusUsd = 0.0
            val itemEntities = mutableListOf<StocktakeItemEntity>()

            for (line in lines) {
                val product = inventoryDao.getProductById(line.productId) ?: continue
                val unitCostUsd = CurrencyConverter.toUsd(
                    product.purchasePrice,
                    CurrencyCode.fromCode(product.purchaseCurrency),
                    rate
                )
                val countedBase = line.countedQtyInBaseUnit.coerceAtLeast(0.0)
                val diffQty = countedBase - product.quantity
                val diffUsd = diffQty * unitCostUsd
                if (kotlin.math.abs(diffQty) <= 0.0001) {
                    matchedCount++
                } else {
                    varianceCount++
                    if (diffUsd < 0.0) shortageUsd += kotlin.math.abs(diffUsd) else surplusUsd += diffUsd
                }

                itemEntities += StocktakeItemEntity(
                    sessionId = sessionId,
                    productId = product.id,
                    productName = product.name,
                    sku = product.sku,
                    unitName = product.retailUnit,
                    systemQty = product.quantity,
                    countedQtyInput = line.countedQtyInput,
                    countedUnitName = line.countedUnitName,
                    countedQtyInBaseUnit = countedBase,
                    differenceQty = diffQty,
                    unitCostUsd = unitCostUsd,
                    differenceValueUsd = diffUsd,
                    appliedAdjustment = applyReconciliation && kotlin.math.abs(diffQty) > 0.0001,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = userId
                )

                if (applyReconciliation && kotlin.math.abs(diffQty) > 0.0001) {
                    inventoryDao.updateProduct(
                        product.copy(quantity = countedBase, updatedAt = now)
                    )
                    inventoryDao.insertMovement(
                        StockMovementEntity(
                            productId = product.id,
                            productName = product.name,
                            movementType = "STOCKTAKE_ADJUST",
                            quantityDelta = diffQty,
                            quantityBefore = product.quantity,
                            quantityAfter = countedBase,
                            unitCostUsd = unitCostUsd,
                            referenceInvoiceId = sessionId,
                            note = "تسوية جرد فعلي ($title)",
                            userId = userId,
                            userName = userName,
                            createdAt = now,
                            createdBy = userId
                        )
                    )
                    if (countedBase <= product.minAlertQuantity) {
                        systemDao.insertNotification(
                            NotificationEntity(
                                title = if (countedBase <= 0.0) "نفد الصنف: ${product.name}" else "قرب نفاد: ${product.name}",
                                message = "الكمية المتبقية بعد الجرد: $countedBase ${product.retailUnit}",
                                type = "LOW_STOCK",
                                referenceId = product.id,
                                createdAt = now,
                                createdBy = userId
                            )
                        )
                        lowStockAlerts += LowStockAlertItem(
                            productId = product.id,
                            productName = product.name,
                            remainingQty = countedBase,
                            minAlertQuantity = product.minAlertQuantity,
                            unitName = product.retailUnit
                        )
                    }
                }
            }

            val session = StocktakeSessionEntity(
                id = sessionId,
                title = title.ifBlank { "جلسة جرد المستودع" },
                statusMode = if (applyReconciliation) "RECONCILED" else "PREVIEW_ONLY",
                totalItemsCount = itemEntities.size,
                matchedItemsCount = matchedCount,
                varianceItemsCount = varianceCount,
                shortageUsd = shortageUsd,
                surplusUsd = surplusUsd,
                netVarianceUsd = surplusUsd - shortageUsd,
                exchangeRateAtStocktake = rate,
                note = note?.takeIf { it.isNotBlank() },
                performedByUserId = userId,
                performedByUserName = userName,
                createdAt = now,
                updatedAt = now,
                createdBy = userId
            )

            comprehensiveDao.insertStocktakeSession(session)
            comprehensiveDao.insertStocktakeItems(itemEntities)
            val eval = unusualActivityDetector.evaluateStocktakeVariance(
                sessionTitle = session.title,
                varianceItemsCount = varianceCount,
                totalItemsCount = itemEntities.size,
                netVarianceUsd = session.netVarianceUsd,
                shortageUsd = shortageUsd,
                userName = userName
            )
            pendingStocktakeAnomaly = eval
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = if (applyReconciliation) "STOCKTAKE_RECONCILE" else "STOCKTAKE_PREVIEW",
                    entityType = "stocktake_sessions",
                    entityId = sessionId,
                    details = "${if (applyReconciliation) "اعتماد وتسوية" else "معاينة وحفظ"} جرد (${itemEntities.size} صنف) — صافي الفرق: ${NumberFormatter.formatNumber(session.netVarianceUsd, 2)}$",
                    oldValue = "عجز ${NumberFormatter.formatNumber(shortageUsd, 2)}$",
                    newValue = "فائض ${NumberFormatter.formatNumber(surplusUsd, 2)}$ | صافي ${NumberFormatter.formatNumber(session.netVarianceUsd, 2)}$",
                    severity = eval.severity,
                    isUnusual = eval.isUnusual,
                    createdAt = now,
                    createdBy = userId
                )
            )
            if (eval.isUnusual && eval.alertTitle != null && eval.alertMessage != null) {
                unusualActivityDetector.recordNotificationInTransaction(
                    title = eval.alertTitle,
                    message = eval.alertMessage,
                    type = "SECURITY_ALERT",
                    referenceId = sessionId,
                    userId = userId
                )
            }
            session
        }
        if (lowStockAlerts.isNotEmpty()) {
            localAlertNotifier.notifyImmediateLowStock(lowStockAlerts)
        }
        pendingStocktakeAnomaly?.let { eval ->
            if (eval.isUnusual && eval.alertTitle != null && eval.alertMessage != null) {
                unusualActivityDetector.notifyLocalOnly(eval.alertTitle, eval.alertMessage, eval.severity == "CRITICAL")
            }
        }
        sessionResult
    }

    suspend fun saveMonthlyReportArchive(
        archive: MonthlyReportArchiveEntity,
        userId: String,
        userName: String
    ): Result<MonthlyReportArchiveEntity> = runCatching {
        db.withTransaction {
            comprehensiveDao.upsertMonthlyArchive(archive)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "ARCHIVE_MONTHLY_REPORT",
                    entityType = "monthly_report_archives",
                    entityId = archive.id,
                    details = "أرشفة التقرير المالي: ${archive.title}",
                    createdBy = userId
                )
            )
        }
        archive
    }

    suspend fun deleteMonthlyReportArchive(id: String): Result<Unit> = runCatching {
        comprehensiveDao.softDeleteMonthlyArchive(id)
    }

    suspend fun closeDailyCash(
        expectedCashUsd: Double,
        actualCountedUsd: Double,
        expectedCashSyp: Double,
        actualCountedSyp: Double,
        note: String?,
        userId: String,
        userName: String,
        openingCashUsd: Double = 0.0,
        cashSalesUsd: Double = 0.0,
        debtCollectionsUsd: Double = 0.0,
        outflowsAndExpensesUsd: Double = 0.0,
        ownerWithdrawalsUsd: Double = 0.0
    ): Result<CashClosingEntity> = runCatching {
        require(
            expectedCashUsd.isFinite() && expectedCashSyp.isFinite() &&
                actualCountedUsd.isFinite() && actualCountedUsd >= 0.0 &&
                actualCountedSyp.isFinite() && actualCountedSyp >= 0.0 &&
                openingCashUsd.isFinite() && cashSalesUsd.isFinite() &&
                debtCollectionsUsd.isFinite() && outflowsAndExpensesUsd.isFinite() &&
                ownerWithdrawalsUsd.isFinite()
        ) { "قيم إغلاق الصندوق غير صالحة" }
        val rate = resolveRateForDate()
        val now = System.currentTimeMillis()
        val totalActualUsd = actualCountedUsd + CurrencyConverter.toUsd(actualCountedSyp, CurrencyCode.SYP, rate)
        val totalExpectedUsd = expectedCashUsd + CurrencyConverter.toUsd(expectedCashSyp, CurrencyCode.SYP, rate)
        val closing = CashClosingEntity(
            dateKey = NumberFormatter.todayDateKey(now),
            expectedCashUsd = totalExpectedUsd,
            actualCountedUsd = totalActualUsd,
            varianceUsd = totalActualUsd - totalExpectedUsd,
            expectedCashSyp = expectedCashSyp,
            actualCountedSyp = actualCountedSyp,
            exchangeRateAtClosing = rate,
            note = note?.takeIf { it.isNotBlank() },
            closedByUserId = userId,
            closedByUserName = userName,
            openingCashUsd = openingCashUsd,
            cashSalesUsd = cashSalesUsd,
            debtCollectionsUsd = debtCollectionsUsd,
            outflowsAndExpensesUsd = outflowsAndExpensesUsd,
            ownerWithdrawalsUsd = ownerWithdrawalsUsd,
            isLocked = true,
            createdAt = now,
            createdBy = userId
        )
        val eval = unusualActivityDetector.evaluateCashClosingVariance(
            dateKey = closing.dateKey,
            varianceUsd = closing.varianceUsd,
            userName = userName
        )
        db.withTransaction {
            financeDao.insertCashClosing(closing)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = userId,
                    userName = userName,
                    actionType = "DAILY_CASH_CLOSING",
                    entityType = "cash_closings",
                    entityId = closing.id,
                    details = "إغلاق الصندوق اليومي (${closing.dateKey}) — الفرق: ${NumberFormatter.formatNumber(closing.varianceUsd, 2)}$",
                    referenceCode = closing.dateKey,
                    oldValue = "المتوقع: ${NumberFormatter.formatNumber(totalExpectedUsd, 2)}$",
                    newValue = "الفعلي: ${NumberFormatter.formatNumber(totalActualUsd, 2)}$",
                    severity = eval.severity,
                    isUnusual = eval.isUnusual,
                    createdAt = now,
                    createdBy = userId
                )
            )
            if (eval.isUnusual && eval.alertTitle != null && eval.alertMessage != null) {
                unusualActivityDetector.recordNotificationInTransaction(
                    title = eval.alertTitle,
                    message = eval.alertMessage,
                    type = "SECURITY_ALERT",
                    referenceId = closing.id,
                    userId = userId
                )
            }
        }
        if (eval.isUnusual && eval.alertTitle != null && eval.alertMessage != null) {
            unusualActivityDetector.notifyLocalOnly(eval.alertTitle, eval.alertMessage, eval.severity == "CRITICAL")
        }
        closing
    }
}
