package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ComprehensiveAccountingDao
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DailySummaryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.MonthlySummaryEntity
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
import com.example.data.local.entity.SettingEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class JsonRestoreMode(val labelAr: String, val descriptionAr: String) {
    SMART_MERGE("دمج ذكي (Smart Merge)", "دمج السجلات حسب المعرف وحفظ أحدث تحديث دون حذف البيانات الحالية"),
    FULL_REPLACE("استبدال كامل (بعد نسخة أمان)", "أخذ نسخة احتياطية تلقائية بصيغة .db ثم استبدال كامل القاعدة ببيانات الملف")
}

enum class JsonExportScope(val code: String, val labelAr: String) {
    FULL("FULL", "نسخة قاعدة بيانات كاملة"),
    INVOICES_COMPREHENSIVE("INVOICES_COMPREHENSIVE", "تصدير شامل للفواتير فقط"),
    CATEGORIES_AND_PRODUCTS("CATEGORIES_AND_PRODUCTS", "تصدير التصنيفات والأصناف فقط");

    companion object {
        fun fromCode(code: String?): JsonExportScope =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: FULL
    }
}

enum class InvoicesOnlyImportMode(val labelAr: String, val descriptionAr: String) {
    SKIP_DUPLICATES(
        "دمج آمن (تخطي الفواتير الموجودة مسبقاً)",
        "يستورد الفواتير الجديدة فقط مع بنودها ودفعاتها وديونها ومرتجعاتها دون المساس بالأصناف أو الفواتير الحالية"
    ),
    UPSERT_OVERWRITE(
        "تحديث المطابق وإضافة الجديد",
        "يحدّث الفواتير المطابقة بنفس المعرّف ويضيف الفواتير الجديدة دون حذف باقي بيانات المتجر"
    )
}

@Serializable
data class ComprehensiveInvoicesExportSummary(
    val totalSalesInvoices: Int = 0,
    val totalPurchaseInvoices: Int = 0,
    val totalReturns: Int = 0,
    val totalSalesItems: Int = 0,
    val totalPurchaseItems: Int = 0,
    val cashInvoicesCount: Int = 0,
    val installmentInvoicesCount: Int = 0,
    val debtInvoicesCount: Int = 0,
    val cancelledInvoicesCount: Int = 0,
    val totalSalesUsd: Double = 0.0,
    val totalPurchasesUsd: Double = 0.0,
    val totalPaidUsd: Double = 0.0,
    val totalRemainingDebtUsd: Double = 0.0,
    val totalProfitUsd: Double = 0.0,
    val linkedPaymentsCount: Int = 0,
    val linkedDebtsCount: Int = 0,
    val referencedCustomersCount: Int = 0,
    val referencedSuppliersCount: Int = 0
)

@Serializable
data class JsonPortableDatabaseBundle(
    val formatVersion: Int = 3,
    val appName: String = "MAMO Accounting",
    val exportScope: String = JsonExportScope.FULL.code,
    val exportedAt: Long = System.currentTimeMillis(),
    val invoiceExportSummary: ComprehensiveInvoicesExportSummary? = null,
    val users: List<UserRowDto> = emptyList(),
    val settings: List<SettingRowDto> = emptyList(),
    val exchangeRates: List<ExchangeRateRowDto> = emptyList(),
    val categories: List<CategoryRowDto> = emptyList(),
    val suppliers: List<SupplierRowDto> = emptyList(),
    val customers: List<CustomerRowDto> = emptyList(),
    val products: List<ProductRowDto> = emptyList(),
    val productPrices: List<ProductPriceRowDto> = emptyList(),
    val salesInvoices: List<SalesInvoiceRowDto> = emptyList(),
    val salesInvoiceItems: List<SalesInvoiceItemRowDto> = emptyList(),
    val purchaseInvoices: List<PurchaseInvoiceRowDto> = emptyList(),
    val purchaseInvoiceItems: List<PurchaseInvoiceItemRowDto> = emptyList(),
    val returns: List<ReturnRowDto> = emptyList(),
    val payments: List<PaymentRowDto> = emptyList(),
    val debts: List<DebtRowDto> = emptyList(),
    val expenses: List<ExpenseRowDto> = emptyList(),
    val withdrawals: List<WithdrawalRowDto> = emptyList(),
    val capitalEntries: List<CapitalRowDto> = emptyList(),
    val cashClosings: List<CashClosingRowDto> = emptyList(),
    val stockMovements: List<StockMovementRowDto> = emptyList(),
    val stocktakeSessions: List<StocktakeSessionRowDto> = emptyList(),
    val stocktakeItems: List<StocktakeItemRowDto> = emptyList(),
    val otherAssets: List<OtherAssetRowDto> = emptyList(),
    val monthlyArchives: List<MonthlyArchiveRowDto> = emptyList(),
    val dailySummaries: List<DailySummaryRowDto> = emptyList(),
    val monthlySummaries: List<MonthlySummaryRowDto> = emptyList(),
    val notifications: List<NotificationRowDto> = emptyList(),
    val auditLogs: List<AuditLogRowDto> = emptyList(),
    val backupLogs: List<BackupLogRowDto> = emptyList()
) {
    fun resolvedScope(): JsonExportScope = JsonExportScope.fromCode(exportScope)

    fun totalRecordCount(): Long = (
        users.size + settings.size + exchangeRates.size + categories.size +
            suppliers.size + customers.size + products.size + productPrices.size +
            salesInvoices.size + salesInvoiceItems.size + purchaseInvoices.size + purchaseInvoiceItems.size +
            returns.size + payments.size + debts.size + expenses.size + withdrawals.size +
            capitalEntries.size + cashClosings.size + stockMovements.size +
            stocktakeSessions.size + stocktakeItems.size + otherAssets.size + monthlyArchives.size +
            dailySummaries.size + monthlySummaries.size + notifications.size + auditLogs.size + backupLogs.size
        ).toLong()
}

data class JsonImportResultSummary(
    val mode: JsonRestoreMode,
    val totalRecordsImported: Long,
    val safetyBackupFileName: String?,
    val safetyBackupPath: String?
)

data class InvoicesOnlyImportSummary(
    val mode: InvoicesOnlyImportMode,
    val importedSalesCount: Int,
    val importedPurchasesCount: Int,
    val importedItemsCount: Int,
    val importedReturnsCount: Int,
    val importedPaymentsCount: Int,
    val importedDebtsCount: Int,
    val skippedDuplicatesCount: Int,
    val reassignedNumbersCount: Int,
    val createdStubProductsCount: Int,
    val safetyBackupFileName: String?,
    val safetyBackupPath: String?
) {
    val totalImportedInvoices: Int get() = importedSalesCount + importedPurchasesCount
}

@Singleton
class JsonDatabasePortabilityManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MamoDatabase,
    private val userDao: UserDao,
    private val systemDao: SystemDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val inventoryDao: InventoryDao,
    private val partyDao: PartyDao,
    private val invoiceDao: InvoiceDao,
    private val financeDao: FinanceDao,
    private val comprehensiveDao: ComprehensiveAccountingDao,
    private val backupManager: BackupManager
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportFullDatabaseJsonString(): String = withContext(Dispatchers.IO) {
        val bundle = JsonPortableDatabaseBundle(
            users = userDao.getAllUsersOnce().map { it.toDto() },
            settings = systemDao.getAllSettingsOnce().map { it.toDto() },
            exchangeRates = exchangeRateDao.getAllRatesOnce().map { it.toDto() },
            categories = inventoryDao.getAllCategoriesRawOnce().map { it.toDto() },
            suppliers = partyDao.getAllSuppliersRawOnce().map { it.toDto() },
            customers = partyDao.getAllCustomersOnce().map { it.toDto() },
            products = inventoryDao.getAllProductsRawOnce().map { it.toDto() },
            productPrices = inventoryDao.getAllPriceHistoriesOnce().map { it.toDto() },
            salesInvoices = invoiceDao.getAllSalesInvoicesOnce().map { it.toDto() },
            salesInvoiceItems = invoiceDao.getAllSalesInvoiceItemsOnce().map { it.toDto() },
            purchaseInvoices = invoiceDao.getAllPurchaseInvoicesOnce().map { it.toDto() },
            purchaseInvoiceItems = invoiceDao.getAllPurchaseInvoiceItemsOnce().map { it.toDto() },
            returns = invoiceDao.getAllReturnsOnce().map { it.toDto() },
            payments = financeDao.getAllPaymentsOnce().map { it.toDto() },
            debts = financeDao.getAllDebtsOnce().map { it.toDto() },
            expenses = financeDao.getAllExpensesOnce().map { it.toDto() },
            withdrawals = financeDao.getAllWithdrawalsOnce().map { it.toDto() },
            capitalEntries = financeDao.getAllCapitalOnce().map { it.toDto() },
            cashClosings = financeDao.getAllCashClosingsOnce().map { it.toDto() },
            stockMovements = inventoryDao.getAllMovementsOnce().map { it.toDto() },
            stocktakeSessions = comprehensiveDao.getAllStocktakeSessionsOnce().map { it.toDto() },
            stocktakeItems = comprehensiveDao.getAllStocktakeItemsOnce().map { it.toDto() },
            otherAssets = comprehensiveDao.getAllOtherAssetsOnce().map { it.toDto() },
            monthlyArchives = comprehensiveDao.getAllMonthlyArchivesOnce().map { it.toDto() },
            dailySummaries = financeDao.getAllDailySummariesOnce().map { it.toDto() },
            monthlySummaries = financeDao.getAllMonthlySummariesOnce().map { it.toDto() },
            notifications = systemDao.getAllNotificationsOnce().map { it.toDto() },
            auditLogs = systemDao.getAllAuditLogsOnce().map { it.toDto() },
            backupLogs = systemDao.getAllBackupLogsOnce().map { it.toDto() }
        )
        json.encodeToString(bundle)
    }

    suspend fun buildInvoicesOnlyBundle(): JsonPortableDatabaseBundle = withContext(Dispatchers.IO) {
        val sales = invoiceDao.getAllSalesInvoicesOnce()
        val saleItems = invoiceDao.getAllSalesInvoiceItemsOnce()
        val purchases = invoiceDao.getAllPurchaseInvoicesOnce()
        val purchaseItems = invoiceDao.getAllPurchaseInvoiceItemsOnce()
        val allReturns = invoiceDao.getAllReturnsOnce()
        val invoiceIds = (sales.map { it.id } + purchases.map { it.id }).toHashSet()
        val linkedReturns = allReturns.filter { it.originalInvoiceId in invoiceIds }
        val linkedPayments = financeDao.getAllPaymentsOnce().filter { it.invoiceId != null && it.invoiceId in invoiceIds }
        val linkedDebts = financeDao.getAllDebtsOnce().filter { it.invoiceId != null && it.invoiceId in invoiceIds }

        val referencedCustomerIds = (
            sales.mapNotNull { it.customerId } +
                linkedDebts.filter { it.partyType == "CUSTOMER" }.map { it.partyId } +
                linkedPayments.filter { it.partyType == "CUSTOMER" }.map { it.partyId }
            ).toHashSet()
        val referencedSupplierIds = (
            purchases.mapNotNull { it.supplierId } +
                linkedDebts.filter { it.partyType == "SUPPLIER" }.map { it.partyId } +
                linkedPayments.filter { it.partyType == "SUPPLIER" }.map { it.partyId }
            ).toHashSet()

        val referencedCustomers = partyDao.getAllCustomersOnce().filter { it.id in referencedCustomerIds }
        val referencedSuppliers = partyDao.getAllSuppliersRawOnce().filter { it.id in referencedSupplierIds }
        val rates = exchangeRateDao.getAllRatesOnce()

        val activeSales = sales.filter { !it.isDeleted && !it.isCancelled }
        val activePurchases = purchases.filter { !it.isDeleted && !it.isCancelled }
        val cashCount = activeSales.count { it.paymentStatus == "PAID" || it.paymentMethod == "CASH" } +
            activePurchases.count { it.paymentStatus == "PAID" || it.paymentMethod == "CASH" }
        val installmentCount = activeSales.count { it.paymentStatus == "PARTIAL" || it.paymentMethod == "PARTIAL" || it.paymentMethod == "INSTALLMENT" } +
            activePurchases.count { it.paymentStatus == "PARTIAL" || it.paymentMethod == "PARTIAL" || it.paymentMethod == "INSTALLMENT" }
        val debtCount = activeSales.count { it.paymentStatus == "UNPAID" || (it.paymentMethod == "CREDIT" && it.paymentStatus != "PAID") } +
            activePurchases.count { it.paymentStatus == "UNPAID" || (it.paymentMethod == "CREDIT" && it.paymentStatus != "PAID") }
        val cancelledCount = sales.count { it.isCancelled } + purchases.count { it.isCancelled }

        val summary = ComprehensiveInvoicesExportSummary(
            totalSalesInvoices = sales.size,
            totalPurchaseInvoices = purchases.size,
            totalReturns = linkedReturns.size,
            totalSalesItems = saleItems.size,
            totalPurchaseItems = purchaseItems.size,
            cashInvoicesCount = cashCount,
            installmentInvoicesCount = installmentCount,
            debtInvoicesCount = debtCount,
            cancelledInvoicesCount = cancelledCount,
            totalSalesUsd = activeSales.sumOf { it.totalUsd },
            totalPurchasesUsd = activePurchases.sumOf { it.totalUsd },
            totalPaidUsd = activeSales.sumOf { it.paidUsd } + activePurchases.sumOf { it.paidUsd },
            totalRemainingDebtUsd = activeSales.sumOf { it.remainingUsd } + activePurchases.sumOf { it.remainingUsd },
            totalProfitUsd = activeSales.sumOf { it.totalProfitUsd },
            linkedPaymentsCount = linkedPayments.size,
            linkedDebtsCount = linkedDebts.size,
            referencedCustomersCount = referencedCustomers.size,
            referencedSuppliersCount = referencedSuppliers.size
        )

        JsonPortableDatabaseBundle(
            exportScope = JsonExportScope.INVOICES_COMPREHENSIVE.code,
            invoiceExportSummary = summary,
            exchangeRates = rates.map { it.toDto() },
            suppliers = referencedSuppliers.map { it.toDto() },
            customers = referencedCustomers.map { it.toDto() },
            salesInvoices = sales.map { it.toDto() },
            salesInvoiceItems = saleItems.map { it.toDto() },
            purchaseInvoices = purchases.map { it.toDto() },
            purchaseInvoiceItems = purchaseItems.map { it.toDto() },
            returns = linkedReturns.map { it.toDto() },
            payments = linkedPayments.map { it.toDto() },
            debts = linkedDebts.map { it.toDto() }
        )
    }

    suspend fun exportInvoicesOnlyJsonString(): String = withContext(Dispatchers.IO) {
        json.encodeToString(buildInvoicesOnlyBundle())
    }

    suspend fun buildCatalogOnlyBundle(): JsonPortableDatabaseBundle = withContext(Dispatchers.IO) {
        JsonPortableDatabaseBundle(
            exportScope = JsonExportScope.CATEGORIES_AND_PRODUCTS.code,
            categories = inventoryDao.getAllCategoriesRawOnce().map { it.toDto() },
            products = inventoryDao.getAllProductsRawOnce().map { it.toDto() }
        )
    }

    suspend fun exportCatalogOnlyJsonString(): String = withContext(Dispatchers.IO) {
        json.encodeToString(buildCatalogOnlyBundle())
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private suspend fun writeJsonArrayFieldSuspended(
        writer: java.io.BufferedWriter,
        key: String,
        leadingComma: Boolean,
        fetchChunk: suspend (limit: Int, offset: Int) -> List<String>
    ): Long {
        if (leadingComma) writer.write(",\n")
        writer.write("\"")
        writer.write(key)
        writer.write("\":[")
        var offset = 0
        var count = 0L
        var first = true
        while (true) {
            val encodedRows = fetchChunk(STREAM_CHUNK_SIZE, offset)
            if (encodedRows.isEmpty()) break
            for (encoded in encodedRows) {
                if (!first) writer.write(",")
                first = false
                writer.write(encoded)
                count++
            }
            if (encodedRows.size < STREAM_CHUNK_SIZE) break
            offset += encodedRows.size
        }
        writer.write("]")
        return count
    }

    private suspend fun writeSingleShotArrayField(
        writer: java.io.BufferedWriter,
        key: String,
        leadingComma: Boolean,
        encodedItems: List<String>
    ): Long {
        if (leadingComma) writer.write(",\n")
        writer.write("\"")
        writer.write(key)
        writer.write("\":[")
        encodedItems.forEachIndexed { idx, encoded ->
            if (idx > 0) writer.write(",")
            writer.write(encoded)
        }
        writer.write("]")
        return encodedItems.size.toLong()
    }

    /**
     * Streams the entire database as JSON directly to [outputStream] in chunks of 500 rows.
     * Never allocates the full JSON payload in memory — safe for 5K categories + 5K products + 200K+ invoices.
     */
    suspend fun writeFullJsonStreaming(outputStream: java.io.OutputStream): Long = withContext(Dispatchers.IO) {
        val writer = java.io.BufferedWriter(java.io.OutputStreamWriter(outputStream, Charsets.UTF_8), STREAM_BUFFER_BYTES)
        var totalRecords = 0L
        writer.write("{\"formatVersion\":3,\"appName\":\"MAMO Accounting\",\"exportScope\":\"")
        writer.write(JsonExportScope.FULL.code)
        writer.write("\",\"exportedAt\":")
        writer.write(System.currentTimeMillis().toString())

        totalRecords += writeSingleShotArrayField(writer, "users", true, userDao.getAllUsersOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "settings", true, systemDao.getAllSettingsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "exchangeRates", true, exchangeRateDao.getAllRatesOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeJsonArrayFieldSuspended(writer, "categories", true) { lim, off ->
            inventoryDao.getCategoriesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeSingleShotArrayField(writer, "suppliers", true, partyDao.getAllSuppliersRawOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "customers", true, partyDao.getAllCustomersOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeJsonArrayFieldSuspended(writer, "products", true) { lim, off ->
            inventoryDao.getProductsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "productPrices", true) { lim, off ->
            inventoryDao.getPriceHistoriesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "salesInvoices", true) { lim, off ->
            invoiceDao.getSalesInvoicesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "salesInvoiceItems", true) { lim, off ->
            invoiceDao.getSalesInvoiceItemsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "purchaseInvoices", true) { lim, off ->
            invoiceDao.getPurchaseInvoicesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "purchaseInvoiceItems", true) { lim, off ->
            invoiceDao.getPurchaseInvoiceItemsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "returns", true) { lim, off ->
            invoiceDao.getReturnsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "payments", true) { lim, off ->
            financeDao.getPaymentsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "debts", true) { lim, off ->
            financeDao.getDebtsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "expenses", true) { lim, off ->
            financeDao.getExpensesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "withdrawals", true) { lim, off ->
            financeDao.getWithdrawalsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeSingleShotArrayField(writer, "capitalEntries", true, financeDao.getAllCapitalOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "cashClosings", true, financeDao.getAllCashClosingsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeJsonArrayFieldSuspended(writer, "stockMovements", true) { lim, off ->
            inventoryDao.getMovementsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeSingleShotArrayField(writer, "stocktakeSessions", true, comprehensiveDao.getAllStocktakeSessionsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "stocktakeItems", true, comprehensiveDao.getAllStocktakeItemsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "otherAssets", true, comprehensiveDao.getAllOtherAssetsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "monthlyArchives", true, comprehensiveDao.getAllMonthlyArchivesOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "dailySummaries", true, financeDao.getAllDailySummariesOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "monthlySummaries", true, financeDao.getAllMonthlySummariesOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "notifications", true, systemDao.getAllNotificationsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "auditLogs", true, systemDao.getAllAuditLogsOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "backupLogs", true, systemDao.getAllBackupLogsOnce().map { compactJson.encodeToString(it.toDto()) })

        writer.write("}")
        writer.flush()
        totalRecords
    }

    suspend fun writeInvoicesOnlyJsonStreaming(outputStream: java.io.OutputStream): Long = withContext(Dispatchers.IO) {
        val writer = java.io.BufferedWriter(java.io.OutputStreamWriter(outputStream, Charsets.UTF_8), STREAM_BUFFER_BYTES)
        var totalRecords = 0L
        writer.write("{\"formatVersion\":3,\"appName\":\"MAMO Accounting\",\"exportScope\":\"")
        writer.write(JsonExportScope.INVOICES_COMPREHENSIVE.code)
        writer.write("\",\"exportedAt\":")
        writer.write(System.currentTimeMillis().toString())

        totalRecords += writeSingleShotArrayField(writer, "exchangeRates", true, exchangeRateDao.getAllRatesOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "suppliers", true, partyDao.getAllSuppliersRawOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeSingleShotArrayField(writer, "customers", true, partyDao.getAllCustomersOnce().map { compactJson.encodeToString(it.toDto()) })
        totalRecords += writeJsonArrayFieldSuspended(writer, "salesInvoices", true) { lim, off ->
            invoiceDao.getSalesInvoicesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "salesInvoiceItems", true) { lim, off ->
            invoiceDao.getSalesInvoiceItemsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "purchaseInvoices", true) { lim, off ->
            invoiceDao.getPurchaseInvoicesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "purchaseInvoiceItems", true) { lim, off ->
            invoiceDao.getPurchaseInvoiceItemsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "returns", true) { lim, off ->
            invoiceDao.getReturnsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "payments", true) { lim, off ->
            financeDao.getPaymentsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "debts", true) { lim, off ->
            financeDao.getDebtsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }

        writer.write("}")
        writer.flush()
        totalRecords
    }

    suspend fun writeCatalogOnlyJsonStreaming(outputStream: java.io.OutputStream): Long = withContext(Dispatchers.IO) {
        val writer = java.io.BufferedWriter(java.io.OutputStreamWriter(outputStream, Charsets.UTF_8), STREAM_BUFFER_BYTES)
        var totalRecords = 0L
        writer.write("{\"formatVersion\":3,\"appName\":\"MAMO Accounting\",\"exportScope\":\"")
        writer.write(JsonExportScope.CATEGORIES_AND_PRODUCTS.code)
        writer.write("\",\"exportedAt\":")
        writer.write(System.currentTimeMillis().toString())

        totalRecords += writeJsonArrayFieldSuspended(writer, "categories", true) { lim, off ->
            inventoryDao.getCategoriesChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }
        totalRecords += writeJsonArrayFieldSuspended(writer, "products", true) { lim, off ->
            inventoryDao.getProductsChunk(lim, off).map { compactJson.encodeToString(it.toDto()) }
        }

        writer.write("}")
        writer.flush()
        totalRecords
    }

    /**
     * Streams a JSON (or GZIP-compressed JSON) backup directly into SQLite in batches of 500 rows.
     * Avoids holding the whole file or parsed bundle in heap memory.
     */
    suspend fun importFullJsonStreaming(
        inputStream: InputStream,
        compressed: Boolean = false
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            backupManager.createSafetySnapshot("MAMO_SAFETY_PRE_STREAM_IMPORT").getOrThrow()
            val rawStream = if (compressed) GZIPInputStream(inputStream.buffered(STREAM_BUFFER_BYTES)) else inputStream.buffered(STREAM_BUFFER_BYTES)
            var imported = 0L
            android.util.JsonReader(rawStream.reader(Charsets.UTF_8)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "categories" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<CategoryRowDto>(it).toEntity() }
                            db.withTransaction { inventoryDao.insertCategories(entities) }
                        }
                        "products" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<ProductRowDto>(it).toEntity() }
                            db.withTransaction { inventoryDao.insertProducts(entities) }
                        }
                        "salesInvoices" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<SalesInvoiceRowDto>(it).toEntity() }
                            db.withTransaction { invoiceDao.upsertSalesInvoices(entities) }
                        }
                        "salesInvoiceItems" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<SalesInvoiceItemRowDto>(it).toEntity() }
                            db.withTransaction { invoiceDao.upsertSalesInvoiceItems(entities) }
                        }
                        "purchaseInvoices" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<PurchaseInvoiceRowDto>(it).toEntity() }
                            db.withTransaction { invoiceDao.upsertPurchaseInvoices(entities) }
                        }
                        "purchaseInvoiceItems" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<PurchaseInvoiceItemRowDto>(it).toEntity() }
                            db.withTransaction { invoiceDao.upsertPurchaseInvoiceItems(entities) }
                        }
                        "returns" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<ReturnRowDto>(it).toEntity() }
                            db.withTransaction { invoiceDao.upsertReturns(entities) }
                        }
                        "payments" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<PaymentRowDto>(it).toEntity() }
                            db.withTransaction { financeDao.insertPayments(entities) }
                        }
                        "debts" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<DebtRowDto>(it).toEntity() }
                            db.withTransaction { financeDao.insertDebts(entities) }
                        }
                        "expenses" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<ExpenseRowDto>(it).toEntity() }
                            db.withTransaction { financeDao.insertExpenses(entities) }
                        }
                        "withdrawals" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<WithdrawalRowDto>(it).toEntity() }
                            db.withTransaction { financeDao.insertWithdrawals(entities) }
                        }
                        "customers" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<CustomerRowDto>(it).toEntity() }
                            db.withTransaction { partyDao.insertCustomers(entities) }
                        }
                        "suppliers" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<SupplierRowDto>(it).toEntity() }
                            db.withTransaction { partyDao.insertSuppliers(entities) }
                        }
                        "exchangeRates" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<ExchangeRateRowDto>(it).toEntity() }
                            db.withTransaction { exchangeRateDao.insertRates(entities) }
                        }
                        "dailySummaries" -> imported += readArrayInBatches(reader) { batch ->
                            val entities = batch.map { compactJson.decodeFromString<DailySummaryRowDto>(it).toEntity() }
                            db.withTransaction { financeDao.insertDailySummaries(entities) }
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
            imported
        }
    }

    private suspend fun readArrayInBatches(
        reader: android.util.JsonReader,
        batchSize: Int = STREAM_CHUNK_SIZE,
        flush: suspend (List<String>) -> Unit
    ): Long {
        if (reader.peek() == android.util.JsonToken.NULL) {
            reader.nextNull()
            return 0L
        }
        val batch = ArrayList<String>(batchSize)
        var total = 0L
        reader.beginArray()
        while (reader.hasNext()) {
            batch.add(copyJsonValueToString(reader))
            total++
            if (batch.size >= batchSize) {
                flush(batch)
                batch.clear()
            }
        }
        if (batch.isNotEmpty()) {
            flush(batch)
            batch.clear()
        }
        reader.endArray()
        return total
    }

    private fun copyJsonValueToString(reader: android.util.JsonReader): String {
        val sw = java.io.StringWriter(256)
        android.util.JsonWriter(sw).use { writer ->
            copyToken(reader, writer)
        }
        return sw.toString()
    }

    private fun copyToken(reader: android.util.JsonReader, writer: android.util.JsonWriter) {
        when (reader.peek()) {
            android.util.JsonToken.BEGIN_OBJECT -> {
                reader.beginObject()
                writer.beginObject()
                while (reader.hasNext()) {
                    writer.name(reader.nextName())
                    copyToken(reader, writer)
                }
                reader.endObject()
                writer.endObject()
            }
            android.util.JsonToken.BEGIN_ARRAY -> {
                reader.beginArray()
                writer.beginArray()
                while (reader.hasNext()) copyToken(reader, writer)
                reader.endArray()
                writer.endArray()
            }
            android.util.JsonToken.STRING -> writer.value(reader.nextString())
            android.util.JsonToken.NUMBER -> {
                val raw = reader.nextString()
                if (raw.contains('.') || raw.contains('e', ignoreCase = true)) {
                    writer.value(raw.toDouble())
                } else {
                    raw.toLongOrNull()?.let { writer.value(it) } ?: writer.value(raw.toDouble())
                }
            }
            android.util.JsonToken.BOOLEAN -> writer.value(reader.nextBoolean())
            android.util.JsonToken.NULL -> {
                reader.nextNull()
                writer.nullValue()
            }
            else -> reader.skipValue()
        }
    }

    suspend fun writeFullJsonToCacheFile(compressed: Boolean = true): Result<File> =
        writeStreamToCacheFile(
            filePrefix = "MAMO_FULL_DATA",
            compressed = compressed
        ) { out -> writeFullJsonStreaming(out) }

    suspend fun writeInvoicesOnlyJsonToCacheFile(compressed: Boolean = false): Result<File> =
        writeStreamToCacheFile(
            filePrefix = "MAMO_INVOICES_COMPREHENSIVE",
            compressed = compressed
        ) { out -> writeInvoicesOnlyJsonStreaming(out) }

    suspend fun writeCatalogOnlyJsonToCacheFile(compressed: Boolean = false): Result<File> =
        writeStreamToCacheFile(
            filePrefix = "MAMO_CATEGORIES_PRODUCTS",
            compressed = compressed
        ) { out -> writeCatalogOnlyJsonStreaming(out) }

    suspend fun writeFullJsonToSafUri(uri: Uri, compressed: Boolean = false): Result<Long> =
        writeStreamToSafUri(uri, compressed) { out -> writeFullJsonStreaming(out) }

    suspend fun writeInvoicesOnlyJsonToSafUri(uri: Uri, compressed: Boolean = false): Result<Long> =
        writeStreamToSafUri(uri, compressed) { out -> writeInvoicesOnlyJsonStreaming(out) }

    suspend fun writeCatalogOnlyJsonToSafUri(uri: Uri, compressed: Boolean = false): Result<Long> =
        writeStreamToSafUri(uri, compressed) { out -> writeCatalogOnlyJsonStreaming(out) }

    private suspend fun writeStreamToCacheFile(
        filePrefix: String,
        compressed: Boolean,
        streamer: suspend (java.io.OutputStream) -> Long
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date())
            val outDir = File(context.cacheDir, "json_exports").apply { mkdirs() }
            if (compressed) {
                val file = File(outDir, "${filePrefix}_$stamp.json.gz")
                GZIPOutputStream(file.outputStream().buffered(STREAM_BUFFER_BYTES)).use { gz ->
                    streamer(gz)
                    gz.finish()
                }
                file
            } else {
                val file = File(outDir, "${filePrefix}_$stamp.json")
                file.outputStream().buffered(STREAM_BUFFER_BYTES).use { out ->
                    streamer(out)
                    out.flush()
                }
                file
            }
        }
    }

    private suspend fun writeStreamToSafUri(
        uri: Uri,
        compressed: Boolean,
        streamer: suspend (java.io.OutputStream) -> Long
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val isGzTarget = compressed || uri.toString().lowercase(Locale.US).endsWith(".gz")
            var byteCount = 0L
            context.contentResolver.openOutputStream(uri)?.use { rawOut ->
                val countingOut = object : java.io.FilterOutputStream(rawOut) {
                    override fun write(b: Int) {
                        out.write(b)
                        byteCount++
                    }

                    override fun write(b: ByteArray, off: Int, len: Int) {
                        out.write(b, off, len)
                        byteCount += len
                    }
                }
                if (isGzTarget) {
                    GZIPOutputStream(countingOut.buffered(STREAM_BUFFER_BYTES)).use { gz ->
                        streamer(gz)
                        gz.finish()
                    }
                } else {
                    countingOut.buffered(STREAM_BUFFER_BYTES).use { buffered ->
                        streamer(buffered)
                        buffered.flush()
                    }
                }
                rawOut.flush()
            } ?: error("تعذر فتح ملف الوجهة لحفظ JSON")
            byteCount
        }
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "حجم ملف JSON يتجاوز الحد الأقصى المسموح (${maxBytes / (1024L * 1024L)} MB)"
                )
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    suspend fun inspectJsonUri(uri: Uri): Result<JsonPortableDatabaseBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use {
                readBoundedBytes(it, MAX_IMPORT_JSON_BYTES)
            } ?: error("تعذر قراءة ملف JSON المحدد")
            val isGzip = rawBytes.size >= 2 &&
                (rawBytes[0].toInt() and 0xFF) == 0x1F &&
                (rawBytes[1].toInt() and 0xFF) == 0x8B
            val raw = if (isGzip) {
                GZIPInputStream(rawBytes.inputStream()).use { gzIn ->
                    readBoundedBytes(gzIn, MAX_IMPORT_JSON_BYTES).toString(Charsets.UTF_8)
                }
            } else {
                rawBytes.toString(Charsets.UTF_8)
            }
            parseAndValidateJson(raw)
        }
    }

    fun parseAndValidateJson(rawJson: String): JsonPortableDatabaseBundle {
        require(rawJson.isNotBlank()) { "ملف JSON فارغ" }
        val bundle = json.decodeFromString<JsonPortableDatabaseBundle>(rawJson)
        require(bundle.appName.contains("MAMO", ignoreCase = true) || bundle.formatVersion >= 1) {
            "تنسيق ملف JSON لا يعود لتطبيق المامو للمحاسبة"
        }
        return bundle
    }

    suspend fun importDatabaseJson(
        bundle: JsonPortableDatabaseBundle,
        mode: JsonRestoreMode
    ): Result<JsonImportResultSummary> = withContext(Dispatchers.IO) {
        val scope = bundle.resolvedScope()
        if (scope != JsonExportScope.FULL && mode == JsonRestoreMode.FULL_REPLACE) {
            return@withContext Result.failure(
                IllegalArgumentException("ملفات التصدير الجزئي (${scope.labelAr}) تُستورد بوضع الدمج الذكي فقط حفاظاً على بيانات المتجر.")
            )
        }
        if (scope == JsonExportScope.INVOICES_COMPREHENSIVE) {
            return@withContext importInvoicesOnlyJson(bundle, InvoicesOnlyImportMode.UPSERT_OVERWRITE).map { summary ->
                JsonImportResultSummary(
                    mode = mode,
                    totalRecordsImported = (
                        summary.importedSalesCount + summary.importedPurchasesCount +
                            summary.importedItemsCount + summary.importedReturnsCount +
                            summary.importedPaymentsCount + summary.importedDebtsCount
                        ).toLong(),
                    safetyBackupFileName = summary.safetyBackupFileName,
                    safetyBackupPath = summary.safetyBackupPath
                )
            }
        }

        runCatching {
            // Mandatory automatic .db safety backup before ANY JSON restore
            val safetyFile = backupManager.createSafetySnapshot("MAMO_SAFETY_PRE_JSON_IMPORT").getOrThrow()

            db.withTransaction {
                if (mode == JsonRestoreMode.FULL_REPLACE) {
                    db.clearAllTables()
                }

                // Parent tables before child foreign-key tables
                if (bundle.users.isNotEmpty()) userDao.upsertUsers(bundle.users.map { it.toEntity() })
                if (bundle.settings.isNotEmpty()) systemDao.upsertSettings(bundle.settings.map { it.toEntity() })
                if (bundle.exchangeRates.isNotEmpty()) exchangeRateDao.insertRates(bundle.exchangeRates.map { it.toEntity() })
                if (bundle.categories.isNotEmpty()) inventoryDao.insertCategories(bundle.categories.map { it.toEntity() })
                if (bundle.suppliers.isNotEmpty()) partyDao.insertSuppliers(bundle.suppliers.map { it.toEntity() })
                if (bundle.customers.isNotEmpty()) partyDao.insertCustomers(bundle.customers.map { it.toEntity() })
                if (bundle.products.isNotEmpty()) {
                    val existingCodes = if (mode == JsonRestoreMode.FULL_REPLACE) {
                        HashSet()
                    } else {
                        inventoryDao.getAllInternalCodesOnce().toHashSet()
                    }
                    var nextSeq = existingCodes.size + 1
                    val normalizedProducts = bundle.products.map { dto ->
                        val candidate = dto.internalCode.trim()
                        val safeCode = if (candidate.isNotEmpty() && existingCodes.add(candidate)) {
                            candidate
                        } else {
                            var gen: String
                            do {
                                gen = "MM-${nextSeq.toString().padStart(6, '0')}"
                                nextSeq++
                            } while (!existingCodes.add(gen))
                            gen
                        }
                        dto.toEntity(safeCode)
                    }
                    inventoryDao.insertProducts(normalizedProducts)
                }
                if (bundle.productPrices.isNotEmpty()) inventoryDao.insertPriceHistories(bundle.productPrices.map { it.toEntity() })

                if (bundle.salesInvoices.isNotEmpty()) invoiceDao.upsertSalesInvoices(bundle.salesInvoices.map { it.toEntity() })
                if (bundle.salesInvoiceItems.isNotEmpty()) invoiceDao.upsertSalesInvoiceItems(bundle.salesInvoiceItems.map { it.toEntity() })
                if (bundle.purchaseInvoices.isNotEmpty()) invoiceDao.upsertPurchaseInvoices(bundle.purchaseInvoices.map { it.toEntity() })
                if (bundle.purchaseInvoiceItems.isNotEmpty()) invoiceDao.upsertPurchaseInvoiceItems(bundle.purchaseInvoiceItems.map { it.toEntity() })
                if (bundle.returns.isNotEmpty()) invoiceDao.upsertReturns(bundle.returns.map { it.toEntity() })

                if (bundle.payments.isNotEmpty()) financeDao.insertPayments(bundle.payments.map { it.toEntity() })
                if (bundle.debts.isNotEmpty()) financeDao.insertDebts(bundle.debts.map { it.toEntity() })
                if (bundle.expenses.isNotEmpty()) financeDao.insertExpenses(bundle.expenses.map { it.toEntity() })
                if (bundle.withdrawals.isNotEmpty()) financeDao.insertWithdrawals(bundle.withdrawals.map { it.toEntity() })
                if (bundle.capitalEntries.isNotEmpty()) financeDao.insertCapitalEntries(bundle.capitalEntries.map { it.toEntity() })
                if (bundle.cashClosings.isNotEmpty()) financeDao.insertCashClosings(bundle.cashClosings.map { it.toEntity() })
                if (bundle.stockMovements.isNotEmpty()) inventoryDao.insertMovements(bundle.stockMovements.map { it.toEntity() })

                if (bundle.stocktakeSessions.isNotEmpty()) comprehensiveDao.insertStocktakeSessions(bundle.stocktakeSessions.map { it.toEntity() })
                if (bundle.stocktakeItems.isNotEmpty()) comprehensiveDao.insertStocktakeItems(bundle.stocktakeItems.map { it.toEntity() })
                if (bundle.otherAssets.isNotEmpty()) comprehensiveDao.insertOtherAssets(bundle.otherAssets.map { it.toEntity() })
                if (bundle.monthlyArchives.isNotEmpty()) comprehensiveDao.insertMonthlyArchives(bundle.monthlyArchives.map { it.toEntity() })

                if (bundle.dailySummaries.isNotEmpty()) financeDao.insertDailySummaries(bundle.dailySummaries.map { it.toEntity() })
                if (bundle.monthlySummaries.isNotEmpty()) financeDao.insertMonthlySummaries(bundle.monthlySummaries.map { it.toEntity() })
                if (bundle.notifications.isNotEmpty()) systemDao.insertNotifications(bundle.notifications.map { it.toEntity() })
                if (bundle.auditLogs.isNotEmpty()) systemDao.insertAuditLogs(bundle.auditLogs.map { it.toEntity() })
                if (bundle.backupLogs.isNotEmpty()) systemDao.insertBackupLogs(bundle.backupLogs.map { it.toEntity() })
            }

            backupManager.resetBackupSignaturesAfterRestore()

            JsonImportResultSummary(
                mode = mode,
                totalRecordsImported = bundle.totalRecordCount(),
                safetyBackupFileName = safetyFile.name,
                safetyBackupPath = safetyFile.absolutePath
            )
        }
    }

    suspend fun importInvoicesOnlyJson(
        bundle: JsonPortableDatabaseBundle,
        mode: InvoicesOnlyImportMode = InvoicesOnlyImportMode.SKIP_DUPLICATES
    ): Result<InvoicesOnlyImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            require(bundle.resolvedScope() != JsonExportScope.CATEGORIES_AND_PRODUCTS) {
                "هذا الملف مخصص للتصنيفات والأصناف فقط ولا يحتوي على فواتير للاستيراد"
            }
            require(
                bundle.salesInvoices.isNotEmpty() ||
                    bundle.purchaseInvoices.isNotEmpty() ||
                    bundle.returns.isNotEmpty()
            ) {
                "ملف الفواتير لا يحتوي على أي فواتير صالحة للاستيراد"
            }

            val safetyFile = backupManager.createSafetySnapshot("MAMO_SAFETY_PRE_INVOICES_IMPORT").getOrThrow()

            var importedSalesCount = 0
            var importedPurchasesCount = 0
            var importedItemsCount = 0
            var importedReturnsCount = 0
            var importedPaymentsCount = 0
            var importedDebtsCount = 0
            var skippedDuplicatesCount = 0
            var reassignedNumbersCount = 0
            var createdStubProductsCount = 0

            db.withTransaction {
                val existingSales = invoiceDao.getAllSalesInvoicesOnce()
                val existingSalesById = existingSales.associateBy { it.id }
                val usedSalesNumbers = existingSales.map { it.invoiceNumber }.toHashSet()
                var maxSalesNumber = (existingSales.maxOfOrNull { it.invoiceNumber } ?: 1000L).coerceAtLeast(1000L)

                val existingPurchases = invoiceDao.getAllPurchaseInvoicesOnce()
                val existingPurchasesById = existingPurchases.associateBy { it.id }
                val usedPurchaseNumbers = existingPurchases.map { it.invoiceNumber }.toHashSet()
                var maxPurchaseNumber = (existingPurchases.maxOfOrNull { it.invoiceNumber } ?: 2000L).coerceAtLeast(2000L)

                val salesToUpsert = mutableListOf<SalesInvoiceEntity>()
                val importedSaleIds = HashSet<String>()
                bundle.salesInvoices.forEach { dto ->
                    val existing = existingSalesById[dto.id]
                    if (existing != null && mode == InvoicesOnlyImportMode.SKIP_DUPLICATES) {
                        skippedDuplicatesCount++
                        return@forEach
                    }
                    val resolvedNumber = if (existing != null && existing.invoiceNumber == dto.invoiceNumber) {
                        dto.invoiceNumber
                    } else if (usedSalesNumbers.add(dto.invoiceNumber)) {
                        dto.invoiceNumber
                    } else {
                        do {
                            maxSalesNumber++
                        } while (!usedSalesNumbers.add(maxSalesNumber))
                        reassignedNumbersCount++
                        maxSalesNumber
                    }
                    val resolvedNotes = if (resolvedNumber != dto.invoiceNumber) {
                        val suffix = "(مرجع مستورد #${dto.invoiceNumber})"
                        listOfNotNull(dto.notes?.takeIf { it.isNotBlank() }, suffix).joinToString(" • ")
                    } else {
                        dto.notes
                    }
                    salesToUpsert += dto.toEntity().copy(
                        invoiceNumber = resolvedNumber,
                        notes = resolvedNotes
                    )
                    importedSaleIds += dto.id
                }

                val purchasesToUpsert = mutableListOf<PurchaseInvoiceEntity>()
                val importedPurchaseIds = HashSet<String>()
                bundle.purchaseInvoices.forEach { dto ->
                    val existing = existingPurchasesById[dto.id]
                    if (existing != null && mode == InvoicesOnlyImportMode.SKIP_DUPLICATES) {
                        skippedDuplicatesCount++
                        return@forEach
                    }
                    val resolvedNumber = if (existing != null && existing.invoiceNumber == dto.invoiceNumber) {
                        dto.invoiceNumber
                    } else if (usedPurchaseNumbers.add(dto.invoiceNumber)) {
                        dto.invoiceNumber
                    } else {
                        do {
                            maxPurchaseNumber++
                        } while (!usedPurchaseNumbers.add(maxPurchaseNumber))
                        reassignedNumbersCount++
                        maxPurchaseNumber
                    }
                    val resolvedNotes = if (resolvedNumber != dto.invoiceNumber) {
                        val suffix = "(مرجع مستورد #${dto.invoiceNumber})"
                        listOfNotNull(dto.notes?.takeIf { it.isNotBlank() }, suffix).joinToString(" • ")
                    } else {
                        dto.notes
                    }
                    purchasesToUpsert += dto.toEntity().copy(
                        invoiceNumber = resolvedNumber,
                        notes = resolvedNotes
                    )
                    importedPurchaseIds += dto.id
                }

                val allImportedInvoiceIds = importedSaleIds + importedPurchaseIds
                val saleItemsToUpsert = bundle.salesInvoiceItems
                    .filter { it.invoiceId in importedSaleIds }
                    .map { it.toEntity() }
                val purchaseItemsToUpsert = bundle.purchaseInvoiceItems
                    .filter { it.invoiceId in importedPurchaseIds }
                    .map { it.toEntity() }
                val returnsToUpsert = bundle.returns
                    .filter { it.originalInvoiceId in allImportedInvoiceIds }
                    .map { it.toEntity() }
                val paymentsToUpsert = bundle.payments
                    .filter { it.invoiceId != null && it.invoiceId in allImportedInvoiceIds }
                    .map { it.toEntity() }
                val debtsToUpsert = bundle.debts
                    .filter { it.invoiceId != null && it.invoiceId in allImportedInvoiceIds }
                    .map { it.toEntity() }

                // Referenced exchange rates (only add new rate IDs so existing rates remain untouched)
                if (bundle.exchangeRates.isNotEmpty()) {
                    val existingRateIds = exchangeRateDao.getAllRatesOnce().map { it.id }.toHashSet()
                    val newRates = bundle.exchangeRates.filter { it.id !in existingRateIds }.map { it.toEntity() }
                    if (newRates.isNotEmpty()) exchangeRateDao.insertRates(newRates)
                }

                // Referenced customers & suppliers (insert missing parties; adjust open debt delta safely for existing parties)
                val existingDebtIds = financeDao.getAllDebtsOnce().map { it.id }.toHashSet()
                val newOpenCustomerDebtByParty = HashMap<String, Double>()
                val newOpenSupplierDebtByParty = HashMap<String, Double>()
                debtsToUpsert.forEach { d ->
                    if (!d.isDeleted && d.id !in existingDebtIds && d.status != "SETTLED" && d.remainingAmountUsd > 0.005) {
                        if (d.partyType == "CUSTOMER") {
                            newOpenCustomerDebtByParty[d.partyId] = (newOpenCustomerDebtByParty[d.partyId] ?: 0.0) + d.remainingAmountUsd
                        } else if (d.partyType == "SUPPLIER") {
                            newOpenSupplierDebtByParty[d.partyId] = (newOpenSupplierDebtByParty[d.partyId] ?: 0.0) + d.remainingAmountUsd
                        }
                    }
                }

                val existingCustomersById = partyDao.getAllCustomersOnce().associateBy { it.id }
                val referencedCustIds = (
                    salesToUpsert.mapNotNull { it.customerId } +
                        debtsToUpsert.filter { it.partyType == "CUSTOMER" }.map { it.partyId } +
                        paymentsToUpsert.filter { it.partyType == "CUSTOMER" }.map { it.partyId }
                    ).toHashSet()
                val customersToUpsert = mutableListOf<CustomerEntity>()
                bundle.customers.filter { it.id in referencedCustIds }.forEach { dto ->
                    val existing = existingCustomersById[dto.id]
                    if (existing == null) {
                        customersToUpsert += dto.toEntity()
                    } else {
                        val delta = newOpenCustomerDebtByParty[dto.id] ?: 0.0
                        if (delta > 0.005) {
                            customersToUpsert += existing.copy(
                                currentBalanceUsd = existing.currentBalanceUsd + delta,
                                updatedAt = System.currentTimeMillis()
                            )
                        }
                    }
                }
                if (customersToUpsert.isNotEmpty()) partyDao.insertCustomers(customersToUpsert)

                val existingSuppliersById = partyDao.getAllSuppliersRawOnce().associateBy { it.id }
                val referencedSupIds = (
                    purchasesToUpsert.mapNotNull { it.supplierId } +
                        debtsToUpsert.filter { it.partyType == "SUPPLIER" }.map { it.partyId } +
                        paymentsToUpsert.filter { it.partyType == "SUPPLIER" }.map { it.partyId }
                    ).toHashSet()
                val suppliersToUpsert = mutableListOf<SupplierEntity>()
                bundle.suppliers.filter { it.id in referencedSupIds }.forEach { dto ->
                    val existing = existingSuppliersById[dto.id]
                    if (existing == null) {
                        suppliersToUpsert += dto.toEntity()
                    } else {
                        val delta = newOpenSupplierDebtByParty[dto.id] ?: 0.0
                        if (delta > 0.005) {
                            suppliersToUpsert += existing.copy(
                                currentBalanceUsd = existing.currentBalanceUsd + delta,
                                updatedAt = System.currentTimeMillis()
                            )
                        }
                    }
                }
                if (suppliersToUpsert.isNotEmpty()) partyDao.insertSuppliers(suppliersToUpsert)

                // Ensure FK satisfaction for imported invoice line items without polluting active Inventory
                val existingProductIds = inventoryDao.getAllProductsRawOnce().map { it.id }.toHashSet()
                val missingStubProducts = mutableListOf<ProductEntity>()
                val missingSaleItems = saleItemsToUpsert.filter { it.productId !in existingProductIds }
                val missingPurchaseItems = purchaseItemsToUpsert.filter { it.productId !in existingProductIds }
                if (missingSaleItems.isNotEmpty() || missingPurchaseItems.isNotEmpty()) {
                    val archiveCategoryId = "archived_imported_invoices_cat"
                    val existingCategoryIds = inventoryDao.getAllCategoriesRawOnce().map { it.id }.toHashSet()
                    if (archiveCategoryId !in existingCategoryIds) {
                        inventoryDao.insertCategory(
                            CategoryEntity(
                                id = archiveCategoryId,
                                name = "أصناف فواتير مستوردة",
                                iconKey = "hardware",
                                colorHex = "#64748B",
                                sortOrder = 999,
                                createdBy = "INVOICE_IMPORT",
                                isDeleted = true
                            )
                        )
                    }
                    val existingInternalCodes = inventoryDao.getAllInternalCodesOnce().toHashSet()
                    var stubSeq = existingInternalCodes.size + 1
                    fun nextStubCode(): String {
                        var candidate: String
                        do {
                            candidate = "MM-IMP-${stubSeq.toString().padStart(5, '0')}"
                            stubSeq++
                        } while (!existingInternalCodes.add(candidate))
                        return candidate
                    }
                    val seenMissingIds = HashSet<String>()
                    missingSaleItems.forEach { item ->
                        if (seenMissingIds.add(item.productId)) {
                            missingStubProducts += ProductEntity(
                                id = item.productId,
                                name = item.productName,
                                sku = "IMP-${item.productId.take(6).uppercase(Locale.US)}",
                                internalCode = nextStubCode(),
                                categoryId = archiveCategoryId,
                                retailUnit = item.unitName,
                                wholesaleUnit = item.unitName,
                                unitsPerWholesale = 1.0,
                                purchasePrice = item.unitCostUsd,
                                purchaseCurrency = "USD",
                                wholesalePrice = item.unitPriceUsd,
                                wholesaleCurrency = "USD",
                                retailPrice = item.unitPriceUsd,
                                retailCurrency = "USD",
                                quantity = 0.0,
                                minAlertQuantity = 0.0,
                                notes = "سجل مرجعي لصنف من فاتورة مستوردة",
                                createdBy = "INVOICE_IMPORT",
                                isDeleted = true
                            )
                        }
                    }
                    missingPurchaseItems.forEach { item ->
                        if (seenMissingIds.add(item.productId)) {
                            missingStubProducts += ProductEntity(
                                id = item.productId,
                                name = item.productName,
                                sku = "IMP-${item.productId.take(6).uppercase(Locale.US)}",
                                internalCode = nextStubCode(),
                                categoryId = archiveCategoryId,
                                retailUnit = item.unitName,
                                wholesaleUnit = item.unitName,
                                unitsPerWholesale = 1.0,
                                purchasePrice = item.unitCostUsd,
                                purchaseCurrency = "USD",
                                wholesalePrice = item.unitCostUsd,
                                wholesaleCurrency = "USD",
                                retailPrice = item.unitCostUsd,
                                retailCurrency = "USD",
                                quantity = 0.0,
                                minAlertQuantity = 0.0,
                                notes = "سجل مرجعي لصنف من فاتورة شراء مستوردة",
                                createdBy = "INVOICE_IMPORT",
                                isDeleted = true
                            )
                        }
                    }
                    if (missingStubProducts.isNotEmpty()) {
                        inventoryDao.insertProducts(missingStubProducts)
                        createdStubProductsCount = missingStubProducts.size
                    }
                }

                if (salesToUpsert.isNotEmpty()) {
                    invoiceDao.upsertSalesInvoices(salesToUpsert)
                    importedSalesCount = salesToUpsert.size
                }
                if (saleItemsToUpsert.isNotEmpty()) {
                    invoiceDao.upsertSalesInvoiceItems(saleItemsToUpsert)
                    importedItemsCount += saleItemsToUpsert.size
                }
                if (purchasesToUpsert.isNotEmpty()) {
                    invoiceDao.upsertPurchaseInvoices(purchasesToUpsert)
                    importedPurchasesCount = purchasesToUpsert.size
                }
                if (purchaseItemsToUpsert.isNotEmpty()) {
                    invoiceDao.upsertPurchaseInvoiceItems(purchaseItemsToUpsert)
                    importedItemsCount += purchaseItemsToUpsert.size
                }
                if (returnsToUpsert.isNotEmpty()) {
                    invoiceDao.upsertReturns(returnsToUpsert)
                    importedReturnsCount = returnsToUpsert.size
                }
                if (paymentsToUpsert.isNotEmpty()) {
                    financeDao.insertPayments(paymentsToUpsert)
                    importedPaymentsCount = paymentsToUpsert.size
                }
                if (debtsToUpsert.isNotEmpty()) {
                    financeDao.insertDebts(debtsToUpsert)
                    importedDebtsCount = debtsToUpsert.size
                }
            }

            backupManager.resetBackupSignaturesAfterRestore()

            InvoicesOnlyImportSummary(
                mode = mode,
                importedSalesCount = importedSalesCount,
                importedPurchasesCount = importedPurchasesCount,
                importedItemsCount = importedItemsCount,
                importedReturnsCount = importedReturnsCount,
                importedPaymentsCount = importedPaymentsCount,
                importedDebtsCount = importedDebtsCount,
                skippedDuplicatesCount = skippedDuplicatesCount,
                reassignedNumbersCount = reassignedNumbersCount,
                createdStubProductsCount = createdStubProductsCount,
                safetyBackupFileName = safetyFile.name,
                safetyBackupPath = safetyFile.absolutePath
            )
        }
    }

    companion object {
        const val MAX_IMPORT_JSON_BYTES = 64L * 1024L * 1024L
        const val STREAM_CHUNK_SIZE = 500
        const val STREAM_BUFFER_BYTES = 32 * 1024
    }
}

@Serializable
data class UserRowDto(
    val id: String, val name: String, val role: String, val pinHash: String, val pinSalt: String,
    val permissionsJson: String, val firebaseUid: String? = null, val firebaseEmail: String? = null,
    val biometricEnabled: Boolean = false, val isActive: Boolean = true,
    val createdAt: Long, val updatedAt: Long, val createdBy: String = "SYSTEM", val isDeleted: Boolean = false
)
@Serializable
data class SettingRowDto(val id: String, val settingKey: String, val settingValue: String, val createdAt: Long, val updatedAt: Long, val createdBy: String = "SYSTEM", val isDeleted: Boolean = false)
@Serializable
data class ExchangeRateRowDto(val id: String, val dateKey: String, val usdToSypRate: Double, val note: String? = null, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false)
@Serializable
data class CategoryRowDto(val id: String, val name: String, val iconKey: String, val colorHex: String, val sortOrder: Int, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false)
@Serializable
data class SupplierRowDto(val id: String, val name: String, val phone: String? = null, val address: String? = null, val currentBalanceUsd: Double = 0.0, val notes: String? = null, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false)
@Serializable
data class CustomerRowDto(val id: String, val name: String, val phone: String? = null, val address: String? = null, val creditLimitUsd: Double? = null, val currentBalanceUsd: Double = 0.0, val notes: String? = null, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false)
@Serializable
data class ProductRowDto(
    val id: String, val name: String, val sku: String, val barcode: String? = null, val internalCode: String = "", val categoryId: String,
    val subCategory: String? = null, val imageUri: String? = null, val retailUnit: String = "قطعة",
    val wholesaleUnit: String = "كرتونة", val unitsPerWholesale: Double = 1.0,
    val purchasePrice: Double, val purchaseCurrency: String = "USD",
    val wholesalePrice: Double, val wholesaleCurrency: String = "USD",
    val retailPrice: Double, val retailCurrency: String = "USD",
    val quantity: Double = 0.0, val minAlertQuantity: Double = 5.0,
    val defaultSupplierId: String? = null, val notes: String? = null, val lastSoldAt: Long? = null,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class ProductPriceRowDto(
    val id: String, val productId: String, val purchasePrice: Double, val purchaseCurrency: String,
    val wholesalePrice: Double, val wholesaleCurrency: String, val retailPrice: Double, val retailCurrency: String,
    val exchangeRateAtChange: Double, val reason: String, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class SalesInvoiceRowDto(
    val id: String, val invoiceNumber: Long, val customerId: String? = null, val customerName: String,
    val saleType: String, val displayCurrency: String, val exchangeRateAtCreation: Double,
    val subtotalUsd: Double, val discountUsd: Double, val totalUsd: Double, val paidUsd: Double, val remainingUsd: Double,
    val totalCostUsd: Double, val totalProfitUsd: Double, val paymentMethod: String, val paymentStatus: String,
    val isCancelled: Boolean = false, val notes: String? = null, val userId: String, val userName: String,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class SalesInvoiceItemRowDto(
    val id: String, val invoiceId: String, val productId: String, val productName: String, val unitName: String,
    val quantity: Double, val unitPriceOriginal: Double, val priceCurrency: String, val unitPriceUsd: Double,
    val unitCostUsd: Double, val discountUsd: Double = 0.0, val lineTotalUsd: Double, val lineProfitUsd: Double,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class PurchaseInvoiceRowDto(
    val id: String, val invoiceNumber: Long, val supplierId: String? = null, val supplierName: String,
    val displayCurrency: String, val exchangeRateAtCreation: Double,
    val subtotalUsd: Double, val discountUsd: Double, val totalUsd: Double, val paidUsd: Double, val remainingUsd: Double,
    val paymentMethod: String, val paymentStatus: String, val isCancelled: Boolean = false, val notes: String? = null,
    val userId: String, val userName: String, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class PurchaseInvoiceItemRowDto(
    val id: String, val invoiceId: String, val productId: String, val productName: String, val unitName: String,
    val quantity: Double, val unitCostOriginal: Double, val costCurrency: String, val unitCostUsd: Double,
    val lineTotalUsd: Double, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class ReturnRowDto(
    val id: String, val returnNumber: Long, val returnType: String, val originalInvoiceId: String,
    val partyId: String? = null, val partyName: String, val productId: String, val productName: String,
    val quantity: Double, val unitAmountUsd: Double, val totalAmountUsd: Double, val exchangeRateAtCreation: Double,
    val reason: String? = null, val userId: String, val userName: String, val createdAt: Long, val updatedAt: Long,
    val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class PaymentRowDto(
    val id: String, val partyType: String, val partyId: String, val partyName: String, val direction: String,
    val amountOriginal: Double, val currency: String, val exchangeRateAtCreation: Double, val amountUsd: Double,
    val invoiceId: String? = null, val note: String? = null, val userId: String,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class DebtRowDto(
    val id: String, val partyType: String, val partyId: String, val partyName: String, val invoiceId: String? = null,
    val originalAmountUsd: Double, val paidAmountUsd: Double, val remainingAmountUsd: Double,
    val exchangeRateAtCreation: Double, val dueDateAt: Long? = null, val status: String, val note: String? = null,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class ExpenseRowDto(
    val id: String, val category: String, val amountOriginal: Double, val currency: String,
    val exchangeRateAtCreation: Double, val amountUsd: Double, val isOperatingLoss: Boolean = false,
    val receiptImageUri: String? = null, val attachmentName: String? = null, val paymentMethod: String = "CASH",
    val recordedByName: String = "الإدارة", val note: String? = null, val expenseDateAt: Long,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class WithdrawalRowDto(
    val id: String, val amountOriginal: Double, val currency: String, val exchangeRateAtCreation: Double,
    val amountUsd: Double, val paymentMethod: String = "CASH", val recordedByName: String = "الإدارة",
    val note: String? = null, val withdrawalDateAt: Long, val createdAt: Long, val updatedAt: Long,
    val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class CapitalRowDto(
    val id: String, val entryType: String, val amountOriginal: Double, val currency: String,
    val exchangeRateAtCreation: Double, val amountUsd: Double, val paymentMethod: String = "CASH",
    val recordedByName: String = "الإدارة", val note: String? = null, val createdAt: Long, val updatedAt: Long,
    val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class CashClosingRowDto(
    val id: String, val dateKey: String, val expectedCashUsd: Double, val actualCountedUsd: Double,
    val varianceUsd: Double, val expectedCashSyp: Double, val actualCountedSyp: Double,
    val exchangeRateAtClosing: Double, val note: String? = null, val closedByUserId: String, val closedByUserName: String,
    val openingCashUsd: Double = 0.0, val cashSalesUsd: Double = 0.0, val debtCollectionsUsd: Double = 0.0,
    val outflowsAndExpensesUsd: Double = 0.0, val ownerWithdrawalsUsd: Double = 0.0, val isLocked: Boolean = true,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class StockMovementRowDto(
    val id: String, val productId: String, val productName: String, val movementType: String,
    val quantityDelta: Double, val quantityBefore: Double, val quantityAfter: Double, val unitCostUsd: Double,
    val referenceInvoiceId: String? = null, val note: String? = null, val userId: String, val userName: String,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class StocktakeSessionRowDto(
    val id: String, val title: String, val statusMode: String, val totalItemsCount: Int,
    val matchedItemsCount: Int, val varianceItemsCount: Int, val shortageUsd: Double, val surplusUsd: Double,
    val netVarianceUsd: Double, val exchangeRateAtStocktake: Double, val note: String? = null,
    val performedByUserId: String, val performedByUserName: String, val createdAt: Long, val updatedAt: Long,
    val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class StocktakeItemRowDto(
    val id: String, val sessionId: String, val productId: String, val productName: String, val sku: String,
    val unitName: String, val systemQty: Double, val countedQtyInput: Double, val countedUnitName: String,
    val countedQtyInBaseUnit: Double, val differenceQty: Double, val unitCostUsd: Double,
    val differenceValueUsd: Double, val appliedAdjustment: Boolean = false, val createdAt: Long, val updatedAt: Long,
    val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class OtherAssetRowDto(
    val id: String, val name: String, val assetType: String, val amountOriginal: Double, val currency: String,
    val exchangeRateAtCreation: Double, val amountUsd: Double, val note: String? = null, val acquiredAt: Long,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class MonthlyArchiveRowDto(
    val id: String, val periodKey: String, val title: String, val periodMode: String,
    val periodStartMillis: Long, val periodEndMillis: Long, val exchangeRate: Double,
    val totalSalesUsd: Double, val totalPurchasesUsd: Double, val grossProfitUsd: Double, val netProfitUsd: Double,
    val operatingExpensesUsd: Double, val withdrawalsUsd: Double, val cashBalanceUsd: Double,
    val inventoryValueUsd: Double, val totalCapitalUsd: Double, val snapshotJson: String, val pdfPath: String? = null,
    val createdByUserName: String, val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)
@Serializable
data class DailySummaryRowDto(
    val id: String, val dateKey: String, val totalSalesUsd: Double, val totalCostUsd: Double, val grossProfitUsd: Double,
    val totalExpensesUsd: Double, val netProfitUsd: Double, val withdrawalsUsd: Double, val exchangeRate: Double,
    val createdAt: Long, val updatedAt: Long, val createdBy: String = "SYSTEM", val isDeleted: Boolean = false
)
@Serializable
data class MonthlySummaryRowDto(
    val id: String, val monthKey: String, val totalSalesUsd: Double, val totalCostUsd: Double, val grossProfitUsd: Double,
    val totalExpensesUsd: Double, val netProfitUsd: Double, val withdrawalsUsd: Double,
    val createdAt: Long, val updatedAt: Long, val createdBy: String = "SYSTEM", val isDeleted: Boolean = false
)
@Serializable
data class NotificationRowDto(
    val id: String, val title: String, val message: String, val type: String, val referenceId: String? = null,
    val isRead: Boolean = false, val createdAt: Long, val updatedAt: Long, val createdBy: String = "SYSTEM", val isDeleted: Boolean = false,
    val attachmentPath: String? = null
)
@Serializable
data class AuditLogRowDto(
    val id: String, val userId: String, val userName: String, val actionType: String, val entityType: String,
    val entityId: String? = null, val details: String,
    val referenceCode: String? = null, val oldValue: String? = null, val newValue: String? = null,
    val severity: String = "INFO", val isUnusual: Boolean = false,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false,
    val attachmentPath: String? = null
)
@Serializable
data class BackupLogRowDto(
    val id: String, val backupType: String, val fileName: String, val filePathOrUri: String, val sizeBytes: Long,
    val recordCount: Long, val integrityPassed: Boolean, val status: String, val errorMessage: String? = null,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
)

private fun UserEntity.toDto() = UserRowDto(id, name, role, pinHash, pinSalt, permissionsJson, firebaseUid, firebaseEmail, biometricEnabled, isActive, createdAt, updatedAt, createdBy, isDeleted)
private fun UserRowDto.toEntity() = UserEntity(id, name, role, pinHash, pinSalt, permissionsJson, firebaseUid, firebaseEmail, biometricEnabled, isActive, createdAt, updatedAt, createdBy, isDeleted)
private fun SettingEntity.toDto() = SettingRowDto(id, settingKey, settingValue, createdAt, updatedAt, createdBy, isDeleted)
private fun SettingRowDto.toEntity() = SettingEntity(id, settingKey, settingValue, createdAt, updatedAt, createdBy, isDeleted)
private fun ExchangeRateEntity.toDto() = ExchangeRateRowDto(id, dateKey, usdToSypRate, note, createdAt, updatedAt, createdBy, isDeleted)
private fun ExchangeRateRowDto.toEntity() = ExchangeRateEntity(id, dateKey, usdToSypRate, note, createdAt, updatedAt, createdBy, isDeleted)
private fun CategoryEntity.toDto() = CategoryRowDto(id, name, iconKey, colorHex, sortOrder, createdAt, updatedAt, createdBy, isDeleted)
private fun CategoryRowDto.toEntity() = CategoryEntity(id, name, iconKey, colorHex, sortOrder, createdAt, updatedAt, createdBy, isDeleted)
private fun SupplierEntity.toDto() = SupplierRowDto(id, name, phone, address, currentBalanceUsd, notes, createdAt, updatedAt, createdBy, isDeleted)
private fun SupplierRowDto.toEntity() = SupplierEntity(id, name, phone, address, currentBalanceUsd, notes, createdAt, updatedAt, createdBy, isDeleted)
private fun CustomerEntity.toDto() = CustomerRowDto(id, name, phone, address, creditLimitUsd, currentBalanceUsd, notes, createdAt, updatedAt, createdBy, isDeleted)
private fun CustomerRowDto.toEntity() = CustomerEntity(id, name, phone, address, creditLimitUsd, currentBalanceUsd, notes, createdAt, updatedAt, createdBy, isDeleted)
private fun ProductEntity.toDto() = ProductRowDto(id, name, sku, barcode, internalCode, categoryId, subCategory, imageUri, retailUnit, wholesaleUnit, unitsPerWholesale, purchasePrice, purchaseCurrency, wholesalePrice, wholesaleCurrency, retailPrice, retailCurrency, quantity, minAlertQuantity, defaultSupplierId, notes, lastSoldAt, createdAt, updatedAt, createdBy, isDeleted)
private fun ProductRowDto.toEntity(resolvedInternalCode: String = internalCode) = ProductEntity(id, name, sku, barcode, resolvedInternalCode, categoryId, subCategory, imageUri, retailUnit, wholesaleUnit, unitsPerWholesale, purchasePrice, purchaseCurrency, wholesalePrice, wholesaleCurrency, retailPrice, retailCurrency, quantity, minAlertQuantity, defaultSupplierId, notes, lastSoldAt, createdAt, updatedAt, createdBy, isDeleted)
private fun ProductPriceEntity.toDto() = ProductPriceRowDto(id, productId, purchasePrice, purchaseCurrency, wholesalePrice, wholesaleCurrency, retailPrice, retailCurrency, exchangeRateAtChange, reason, createdAt, updatedAt, createdBy, isDeleted)
private fun ProductPriceRowDto.toEntity() = ProductPriceEntity(id, productId, purchasePrice, purchaseCurrency, wholesalePrice, wholesaleCurrency, retailPrice, retailCurrency, exchangeRateAtChange, reason, createdAt, updatedAt, createdBy, isDeleted)
private fun SalesInvoiceEntity.toDto() = SalesInvoiceRowDto(id, invoiceNumber, customerId, customerName, saleType, displayCurrency, exchangeRateAtCreation, subtotalUsd, discountUsd, totalUsd, paidUsd, remainingUsd, totalCostUsd, totalProfitUsd, paymentMethod, paymentStatus, isCancelled, notes, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun SalesInvoiceRowDto.toEntity() = SalesInvoiceEntity(id, invoiceNumber, customerId, customerName, saleType, displayCurrency, exchangeRateAtCreation, subtotalUsd, discountUsd, totalUsd, paidUsd, remainingUsd, totalCostUsd, totalProfitUsd, paymentMethod, paymentStatus, isCancelled, notes, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun SalesInvoiceItemEntity.toDto() = SalesInvoiceItemRowDto(id, invoiceId, productId, productName, unitName, quantity, unitPriceOriginal, priceCurrency, unitPriceUsd, unitCostUsd, discountUsd, lineTotalUsd, lineProfitUsd, createdAt, updatedAt, createdBy, isDeleted)
private fun SalesInvoiceItemRowDto.toEntity() = SalesInvoiceItemEntity(id, invoiceId, productId, productName, unitName, quantity, unitPriceOriginal, priceCurrency, unitPriceUsd, unitCostUsd, discountUsd, lineTotalUsd, lineProfitUsd, createdAt, updatedAt, createdBy, isDeleted)
private fun PurchaseInvoiceEntity.toDto() = PurchaseInvoiceRowDto(id, invoiceNumber, supplierId, supplierName, displayCurrency, exchangeRateAtCreation, subtotalUsd, discountUsd, totalUsd, paidUsd, remainingUsd, paymentMethod, paymentStatus, isCancelled, notes, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun PurchaseInvoiceRowDto.toEntity() = PurchaseInvoiceEntity(id, invoiceNumber, supplierId, supplierName, displayCurrency, exchangeRateAtCreation, subtotalUsd, discountUsd, totalUsd, paidUsd, remainingUsd, paymentMethod, paymentStatus, isCancelled, notes, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun PurchaseInvoiceItemEntity.toDto() = PurchaseInvoiceItemRowDto(id, invoiceId, productId, productName, unitName, quantity, unitCostOriginal, costCurrency, unitCostUsd, lineTotalUsd, createdAt, updatedAt, createdBy, isDeleted)
private fun PurchaseInvoiceItemRowDto.toEntity() = PurchaseInvoiceItemEntity(id, invoiceId, productId, productName, unitName, quantity, unitCostOriginal, costCurrency, unitCostUsd, lineTotalUsd, createdAt, updatedAt, createdBy, isDeleted)
private fun ReturnEntity.toDto() = ReturnRowDto(id, returnNumber, returnType, originalInvoiceId, partyId, partyName, productId, productName, quantity, unitAmountUsd, totalAmountUsd, exchangeRateAtCreation, reason, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun ReturnRowDto.toEntity() = ReturnEntity(id, returnNumber, returnType, originalInvoiceId, partyId, partyName, productId, productName, quantity, unitAmountUsd, totalAmountUsd, exchangeRateAtCreation, reason, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun PaymentEntity.toDto() = PaymentRowDto(id, partyType, partyId, partyName, direction, amountOriginal, currency, exchangeRateAtCreation, amountUsd, invoiceId, note, userId, createdAt, updatedAt, createdBy, isDeleted)
private fun PaymentRowDto.toEntity() = PaymentEntity(id, partyType, partyId, partyName, direction, amountOriginal, currency, exchangeRateAtCreation, amountUsd, invoiceId, note, userId, createdAt, updatedAt, createdBy, isDeleted)
private fun DebtEntity.toDto() = DebtRowDto(id, partyType, partyId, partyName, invoiceId, originalAmountUsd, paidAmountUsd, remainingAmountUsd, exchangeRateAtCreation, dueDateAt, status, note, createdAt, updatedAt, createdBy, isDeleted)
private fun DebtRowDto.toEntity() = DebtEntity(id, partyType, partyId, partyName, invoiceId, originalAmountUsd, paidAmountUsd, remainingAmountUsd, exchangeRateAtCreation, dueDateAt, status, note, createdAt, updatedAt, createdBy, isDeleted)
private fun ExpenseEntity.toDto() = ExpenseRowDto(id, category, amountOriginal, currency, exchangeRateAtCreation, amountUsd, isOperatingLoss, receiptImageUri, attachmentName, paymentMethod, recordedByName, note, expenseDateAt, createdAt, updatedAt, createdBy, isDeleted)
private fun ExpenseRowDto.toEntity() = ExpenseEntity(id, category, amountOriginal, currency, exchangeRateAtCreation, amountUsd, isOperatingLoss, receiptImageUri, attachmentName, paymentMethod, recordedByName, note, expenseDateAt, createdAt, updatedAt, createdBy, isDeleted)
private fun OwnerWithdrawalEntity.toDto() = WithdrawalRowDto(id, amountOriginal, currency, exchangeRateAtCreation, amountUsd, paymentMethod, recordedByName, note, withdrawalDateAt, createdAt, updatedAt, createdBy, isDeleted)
private fun WithdrawalRowDto.toEntity() = OwnerWithdrawalEntity(id, amountOriginal, currency, exchangeRateAtCreation, amountUsd, paymentMethod, recordedByName, note, withdrawalDateAt, createdAt, updatedAt, createdBy, isDeleted)
private fun CapitalEntity.toDto() = CapitalRowDto(id, entryType, amountOriginal, currency, exchangeRateAtCreation, amountUsd, paymentMethod, recordedByName, note, createdAt, updatedAt, createdBy, isDeleted)
private fun CapitalRowDto.toEntity() = CapitalEntity(id, entryType, amountOriginal, currency, exchangeRateAtCreation, amountUsd, paymentMethod, recordedByName, note, createdAt, updatedAt, createdBy, isDeleted)
private fun CashClosingEntity.toDto() = CashClosingRowDto(id, dateKey, expectedCashUsd, actualCountedUsd, varianceUsd, expectedCashSyp, actualCountedSyp, exchangeRateAtClosing, note, closedByUserId, closedByUserName, openingCashUsd, cashSalesUsd, debtCollectionsUsd, outflowsAndExpensesUsd, ownerWithdrawalsUsd, isLocked, createdAt, updatedAt, createdBy, isDeleted)
private fun CashClosingRowDto.toEntity() = CashClosingEntity(id, dateKey, expectedCashUsd, actualCountedUsd, varianceUsd, expectedCashSyp, actualCountedSyp, exchangeRateAtClosing, note, closedByUserId, closedByUserName, openingCashUsd, cashSalesUsd, debtCollectionsUsd, outflowsAndExpensesUsd, ownerWithdrawalsUsd, isLocked, createdAt, updatedAt, createdBy, isDeleted)
private fun StockMovementEntity.toDto() = StockMovementRowDto(id, productId, productName, movementType, quantityDelta, quantityBefore, quantityAfter, unitCostUsd, referenceInvoiceId, note, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun StockMovementRowDto.toEntity() = StockMovementEntity(id, productId, productName, movementType, quantityDelta, quantityBefore, quantityAfter, unitCostUsd, referenceInvoiceId, note, userId, userName, createdAt, updatedAt, createdBy, isDeleted)
private fun StocktakeSessionEntity.toDto() = StocktakeSessionRowDto(id, title, statusMode, totalItemsCount, matchedItemsCount, varianceItemsCount, shortageUsd, surplusUsd, netVarianceUsd, exchangeRateAtStocktake, note, performedByUserId, performedByUserName, createdAt, updatedAt, createdBy, isDeleted)
private fun StocktakeSessionRowDto.toEntity() = StocktakeSessionEntity(id, title, statusMode, totalItemsCount, matchedItemsCount, varianceItemsCount, shortageUsd, surplusUsd, netVarianceUsd, exchangeRateAtStocktake, note, performedByUserId, performedByUserName, createdAt, updatedAt, createdBy, isDeleted)
private fun StocktakeItemEntity.toDto() = StocktakeItemRowDto(id, sessionId, productId, productName, sku, unitName, systemQty, countedQtyInput, countedUnitName, countedQtyInBaseUnit, differenceQty, unitCostUsd, differenceValueUsd, appliedAdjustment, createdAt, updatedAt, createdBy, isDeleted)
private fun StocktakeItemRowDto.toEntity() = StocktakeItemEntity(id, sessionId, productId, productName, sku, unitName, systemQty, countedQtyInput, countedUnitName, countedQtyInBaseUnit, differenceQty, unitCostUsd, differenceValueUsd, appliedAdjustment, createdAt, updatedAt, createdBy, isDeleted)
private fun OtherAssetEntity.toDto() = OtherAssetRowDto(id, name, assetType, amountOriginal, currency, exchangeRateAtCreation, amountUsd, note, acquiredAt, createdAt, updatedAt, createdBy, isDeleted)
private fun OtherAssetRowDto.toEntity() = OtherAssetEntity(id, name, assetType, amountOriginal, currency, exchangeRateAtCreation, amountUsd, note, acquiredAt, createdAt, updatedAt, createdBy, isDeleted)
private fun MonthlyReportArchiveEntity.toDto() = MonthlyArchiveRowDto(id, periodKey, title, periodMode, periodStartMillis, periodEndMillis, exchangeRate, totalSalesUsd, totalPurchasesUsd, grossProfitUsd, netProfitUsd, operatingExpensesUsd, withdrawalsUsd, cashBalanceUsd, inventoryValueUsd, totalCapitalUsd, snapshotJson, pdfPath, createdByUserName, createdAt, updatedAt, createdBy, isDeleted)
private fun MonthlyArchiveRowDto.toEntity() = MonthlyReportArchiveEntity(id, periodKey, title, periodMode, periodStartMillis, periodEndMillis, exchangeRate, totalSalesUsd, totalPurchasesUsd, grossProfitUsd, netProfitUsd, operatingExpensesUsd, withdrawalsUsd, cashBalanceUsd, inventoryValueUsd, totalCapitalUsd, snapshotJson, pdfPath, createdByUserName, createdAt, updatedAt, createdBy, isDeleted)
private fun DailySummaryEntity.toDto() = DailySummaryRowDto(id, dateKey, totalSalesUsd, totalCostUsd, grossProfitUsd, totalExpensesUsd, netProfitUsd, withdrawalsUsd, exchangeRate, createdAt, updatedAt, createdBy, isDeleted)
private fun DailySummaryRowDto.toEntity() = DailySummaryEntity(id, dateKey, totalSalesUsd, totalCostUsd, grossProfitUsd, totalExpensesUsd, netProfitUsd, withdrawalsUsd, exchangeRate, createdAt, updatedAt, createdBy, isDeleted)
private fun MonthlySummaryEntity.toDto() = MonthlySummaryRowDto(id, monthKey, totalSalesUsd, totalCostUsd, grossProfitUsd, totalExpensesUsd, netProfitUsd, withdrawalsUsd, createdAt, updatedAt, createdBy, isDeleted)
private fun MonthlySummaryRowDto.toEntity() = MonthlySummaryEntity(id, monthKey, totalSalesUsd, totalCostUsd, grossProfitUsd, totalExpensesUsd, netProfitUsd, withdrawalsUsd, createdAt, updatedAt, createdBy, isDeleted)
private fun NotificationEntity.toDto() = NotificationRowDto(id, title, message, type, referenceId, isRead, createdAt, updatedAt, createdBy, isDeleted, attachmentPath)
private fun NotificationRowDto.toEntity() = NotificationEntity(id, title, message, type, referenceId, isRead, createdAt, updatedAt, createdBy, isDeleted, attachmentPath)
private fun AuditLogEntity.toDto() = AuditLogRowDto(id, userId, userName, actionType, entityType, entityId, details, referenceCode, oldValue, newValue, severity, isUnusual, createdAt, updatedAt, createdBy, isDeleted, attachmentPath)
private fun AuditLogRowDto.toEntity() = AuditLogEntity(id, userId, userName, actionType, entityType, entityId, details, referenceCode, oldValue, newValue, severity, isUnusual, createdAt, updatedAt, createdBy, isDeleted, attachmentPath)
private fun BackupLogEntity.toDto() = BackupLogRowDto(id, backupType, fileName, filePathOrUri, sizeBytes, recordCount, integrityPassed, status, errorMessage, createdAt, updatedAt, createdBy, isDeleted)
private fun BackupLogRowDto.toEntity() = BackupLogEntity(id, backupType, fileName, filePathOrUri, sizeBytes, recordCount, integrityPassed, status, errorMessage, createdAt, updatedAt, createdBy, isDeleted)
