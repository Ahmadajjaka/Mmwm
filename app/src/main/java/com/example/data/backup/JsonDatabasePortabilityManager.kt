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

@Serializable
data class JsonPortableDatabaseBundle(
    val formatVersion: Int = 2,
    val appName: String = "MAMO Accounting",
    val exportedAt: Long = System.currentTimeMillis(),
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

    suspend fun writeFullJsonToCacheFile(compressed: Boolean = true): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = exportFullDatabaseJsonString()
            val stamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date())
            val outDir = File(context.cacheDir, "json_exports").apply { mkdirs() }
            if (compressed) {
                val file = File(outDir, "MAMO_FULL_DATA_$stamp.json.gz")
                GZIPOutputStream(file.outputStream().buffered()).use { gz ->
                    gz.write(payload.toByteArray(Charsets.UTF_8))
                }
                file
            } else {
                val file = File(outDir, "MAMO_FULL_DATA_$stamp.json")
                file.writeText(payload, Charsets.UTF_8)
                file
            }
        }
    }

    suspend fun writeFullJsonToSafUri(uri: Uri, compressed: Boolean = false): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = exportFullDatabaseJsonString()
            val rawBytes = payload.toByteArray(Charsets.UTF_8)
            val isGzTarget = compressed || uri.toString().lowercase(Locale.US).endsWith(".gz")
            var writtenBytes = rawBytes.size.toLong()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                if (isGzTarget) {
                    val baos = java.io.ByteArrayOutputStream()
                    GZIPOutputStream(baos).use { it.write(rawBytes) }
                    val gzBytes = baos.toByteArray()
                    out.write(gzBytes)
                    writtenBytes = gzBytes.size.toLong()
                } else {
                    out.write(rawBytes)
                }
                out.flush()
            } ?: error("تعذر فتح ملف الوجهة لحفظ JSON")
            writtenBytes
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

    companion object {
        const val MAX_IMPORT_JSON_BYTES = 64L * 1024L * 1024L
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
    val isRead: Boolean = false, val createdAt: Long, val updatedAt: Long, val createdBy: String = "SYSTEM", val isDeleted: Boolean = false
)
@Serializable
data class AuditLogRowDto(
    val id: String, val userId: String, val userName: String, val actionType: String, val entityType: String,
    val entityId: String? = null, val details: String,
    val referenceCode: String? = null, val oldValue: String? = null, val newValue: String? = null,
    val severity: String = "INFO", val isUnusual: Boolean = false,
    val createdAt: Long, val updatedAt: Long, val createdBy: String, val isDeleted: Boolean = false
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
private fun NotificationEntity.toDto() = NotificationRowDto(id, title, message, type, referenceId, isRead, createdAt, updatedAt, createdBy, isDeleted)
private fun NotificationRowDto.toEntity() = NotificationEntity(id, title, message, type, referenceId, isRead, createdAt, updatedAt, createdBy, isDeleted)
private fun AuditLogEntity.toDto() = AuditLogRowDto(id, userId, userName, actionType, entityType, entityId, details, referenceCode, oldValue, newValue, severity, isUnusual, createdAt, updatedAt, createdBy, isDeleted)
private fun AuditLogRowDto.toEntity() = AuditLogEntity(id, userId, userName, actionType, entityType, entityId, details, referenceCode, oldValue, newValue, severity, isUnusual, createdAt, updatedAt, createdBy, isDeleted)
private fun BackupLogEntity.toDto() = BackupLogRowDto(id, backupType, fileName, filePathOrUri, sizeBytes, recordCount, integrityPassed, status, errorMessage, createdAt, updatedAt, createdBy, isDeleted)
private fun BackupLogRowDto.toEntity() = BackupLogEntity(id, backupType, fileName, filePathOrUri, sizeBytes, recordCount, integrityPassed, status, errorMessage, createdAt, updatedAt, createdBy, isDeleted)
