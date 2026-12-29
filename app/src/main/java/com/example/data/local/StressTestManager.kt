package com.example.data.local

import android.content.Context
import androidx.room.withTransaction
import com.example.data.backup.BackupManager
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.system.measureTimeMillis

enum class StressTestPreset(
    val labelAr: String,
    val subtitleAr: String,
    val categoryCount: Int,
    val productCount: Int,
    val invoiceCount: Int,
    val customerCount: Int
) {
    LIGHT(
        labelAr = "خفيف",
        subtitleAr = "50 تصنيف • 500 صنف • 5,000 فاتورة",
        categoryCount = 50,
        productCount = 500,
        invoiceCount = 5_000,
        customerCount = 50
    ),
    MEDIUM(
        labelAr = "متوسط",
        subtitleAr = "500 تصنيف • 2,000 صنف • 25,000 فاتورة",
        categoryCount = 500,
        productCount = 2_000,
        invoiceCount = 25_000,
        customerCount = 150
    ),
    FULL(
        labelAr = "كامل (70 ألف)",
        subtitleAr = "5,000 تصنيف • 5,000 صنف • 70,000 فاتورة",
        categoryCount = 5_000,
        productCount = 5_000,
        invoiceCount = 70_000,
        customerCount = 300
    ),
    ULTRA(
        labelAr = "أقصى تحمل (200 ألف)",
        subtitleAr = "5,000 تصنيف • 5,000 صنف • 200,000 فاتورة",
        categoryCount = 5_000,
        productCount = 5_000,
        invoiceCount = 200_000,
        customerCount = 500
    )
}

data class StressTestCounts(
    val stressCategories: Int = 0,
    val stressProducts: Int = 0,
    val stressInvoices: Int = 0,
    val stressInvoiceItems: Int = 0,
    val stressCustomers: Int = 0,
    val totalCategoriesInDb: Int = 0,
    val totalProductsInDb: Int = 0,
    val totalInvoicesInDb: Int = 0,
    val dbSizeBytes: Long = 0L
) {
    val hasStressData: Boolean
        get() = stressCategories > 0 || stressProducts > 0 || stressInvoices > 0 ||
            stressInvoiceItems > 0 || stressCustomers > 0
}

data class StressTestBenchmarks(
    val insertDurationMs: Long = 0L,
    val productCountMs: Long = 0L,
    val productSearchMs: Long = 0L,
    val ftsProductSearchMs: Long = 0L,
    val ftsCategorySearchMs: Long = 0L,
    val ftsInvoiceSearchMs: Long = 0L,
    val pagedCategoriesMs: Long = 0L,
    val recentInvoicesMs: Long = 0L,
    val invoiceSumMs: Long = 0L,
    val rollupBuildMs: Long = 0L,
    val mergedDashboardMs: Long = 0L,
    val totalSalesUsd: Double = 0.0,
    val dbSizeBytes: Long = 0L,
    val productsFoundInSearch: Int = 0
)

data class StressTestProgress(
    val phaseAr: String,
    val done: Int,
    val total: Int
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

/**
 * Generates and safely cleans up synthetic stress-test records tagged with [STRESS_TAG]
 * so the owner can benchmark real SQLite/Room performance without touching real store data.
 */
@Singleton
class StressTestManager private constructor(
    private val database: MamoDatabase,
    private val dailySummaryRollupEngine: DailySummaryRollupEngine,
    private val context: Context,
    private val backupManager: BackupManager?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) {
    @Inject
    constructor(
        database: MamoDatabase,
        dailySummaryRollupEngine: DailySummaryRollupEngine,
        @ApplicationContext context: Context,
        backupManager: BackupManager
    ) : this(database, dailySummaryRollupEngine, context, backupManager, Unit)

    constructor(
        database: MamoDatabase,
        dailySummaryRollupEngine: DailySummaryRollupEngine,
        context: Context
    ) : this(database, dailySummaryRollupEngine, context, null, Unit)

    private val inventoryDao get() = database.inventoryDao()
    private val partyDao get() = database.partyDao()
    private val invoiceDao get() = database.invoiceDao()

    suspend fun getCurrentCounts(): StressTestCounts = withContext(Dispatchers.IO) {
        StressTestCounts(
            stressCategories = inventoryDao.countCategoriesByCreator(STRESS_TAG),
            stressProducts = inventoryDao.countProductsByCreator(STRESS_TAG),
            stressInvoices = invoiceDao.countSalesInvoicesByCreator(STRESS_TAG),
            stressInvoiceItems = invoiceDao.countSalesInvoiceItemsByCreator(STRESS_TAG),
            stressCustomers = partyDao.countCustomersByCreator(STRESS_TAG),
            totalCategoriesInDb = inventoryDao.getActiveCategoryCountOnce(),
            totalProductsInDb = inventoryDao.getActiveProductCountOnce(),
            totalInvoicesInDb = invoiceDao.getActiveSalesInvoiceCountOnce(),
            dbSizeBytes = computeDatabaseSizeBytes()
        )
    }

    suspend fun runStressTest(
        preset: StressTestPreset,
        onProgress: (StressTestProgress) -> Unit
    ): StressTestBenchmarks = withContext(Dispatchers.IO) {
        val totalWork = preset.categoryCount + preset.productCount + preset.invoiceCount
        onProgress(StressTestProgress("جاري تنظيف أي بيانات اختبار سابقة...", 0, totalWork))
        clearStressDataInternal()

        val now = System.currentTimeMillis()
        val yearMillis = 365L * 24L * 60L * 60L * 1000L

        val insertMs = measureTimeMillis {
            // 1. Seed stress categories in chunks of 500
            var categoriesDone = 0
            while (categoriesDone < preset.categoryCount) {
                currentCoroutineContext().ensureActive()
                val batchEnd = (categoriesDone + CATEGORY_BATCH_SIZE).coerceAtMost(preset.categoryCount)
                val catBatch = ArrayList<CategoryEntity>(batchEnd - categoriesDone)
                for (idx in categoriesDone until batchEnd) {
                    catBatch.add(
                        CategoryEntity(
                            id = "${STRESS_ID_PREFIX}cat_$idx",
                            name = "${CATEGORY_NAMES[idx % CATEGORY_NAMES.size]} #${idx + 1} (اختبار)",
                            sortOrder = 900 + idx,
                            createdAt = now,
                            updatedAt = now,
                            createdBy = STRESS_TAG
                        )
                    )
                }
                database.withTransaction {
                    inventoryDao.insertCategories(catBatch)
                }
                categoriesDone = batchEnd
                onProgress(
                    StressTestProgress(
                        phaseAr = "جاري إضافة التصنيفات ($categoriesDone / ${preset.categoryCount})",
                        done = categoriesDone,
                        total = totalWork
                    )
                )
            }

            // 2. Seed stress customers
            val customers = (0 until preset.customerCount).map { idx ->
                CustomerEntity(
                    id = "${STRESS_ID_PREFIX}cust_$idx",
                    name = "زبون اختبار #${idx + 1}",
                    phone = "0900${String.format(Locale.US, "%06d", idx + 1)}",
                    creditLimitUsd = 500.0 + (idx % 10) * 150.0,
                    currentBalanceUsd = (idx % 5) * 25.0,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = STRESS_TAG
                )
            }
            database.withTransaction {
                partyDao.insertCustomers(customers)
            }

            // 3. Seed products in chunks
            var productsDone = 0
            while (productsDone < preset.productCount) {
                currentCoroutineContext().ensureActive()
                val batchEnd = (productsDone + PRODUCT_BATCH_SIZE).coerceAtMost(preset.productCount)
                val productBatch = ArrayList<ProductEntity>(batchEnd - productsDone)
                for (idx in productsDone until batchEnd) {
                    val catIdx = idx % preset.categoryCount.coerceAtLeast(1)
                    val baseName = PRODUCT_BASES[idx % PRODUCT_BASES.size]
                    val cost = 1.0 + (idx % 45) * 0.75
                    val retail = cost * 1.35
                    val wholesale = cost * 1.2
                    productBatch.add(
                        ProductEntity(
                            id = "${STRESS_ID_PREFIX}prod_$idx",
                            name = "$baseName #${idx + 1}",
                            sku = "ST-${idx + 1}",
                            barcode = "990000${String.format(Locale.US, "%06d", idx + 1)}",
                            internalCode = "STRESS-${String.format(Locale.US, "%06d", idx + 1)}",
                            categoryId = "${STRESS_ID_PREFIX}cat_$catIdx",
                            purchasePrice = cost,
                            wholesalePrice = wholesale,
                            retailPrice = retail,
                            quantity = (idx % 60).toDouble(),
                            minAlertQuantity = 5.0,
                            createdAt = now - ((idx % 180) * DAY_MILLIS),
                            updatedAt = now,
                            createdBy = STRESS_TAG
                        )
                    )
                }
                database.withTransaction {
                    inventoryDao.insertProducts(productBatch)
                }
                productsDone = batchEnd
                onProgress(
                    StressTestProgress(
                        phaseAr = "جاري إضافة الأصناف ($productsDone / ${preset.productCount})",
                        done = preset.categoryCount + productsDone,
                        total = totalWork
                    )
                )
            }

            // 4. Seed sales invoices + line items in chunks
            var invoicesDone = 0
            while (invoicesDone < preset.invoiceCount) {
                currentCoroutineContext().ensureActive()
                val batchEnd = (invoicesDone + INVOICE_BATCH_SIZE).coerceAtMost(preset.invoiceCount)
                val countInBatch = batchEnd - invoicesDone
                val invoiceBatch = ArrayList<SalesInvoiceEntity>(countInBatch)
                val itemBatch = ArrayList<SalesInvoiceItemEntity>(countInBatch)

                for (idx in invoicesDone until batchEnd) {
                    val invId = "${STRESS_ID_PREFIX}inv_$idx"
                    val prodIdx = idx % preset.productCount
                    val custIdx = if (idx % 3 == 0) null else idx % preset.customerCount
                    val qty = 1.0 + (idx % 4)
                    val unitCost = 1.0 + (prodIdx % 45) * 0.75
                    val unitPrice = unitCost * 1.35
                    val total = unitPrice * qty
                    val costTotal = unitCost * qty
                    val profit = total - costTotal
                    val method = when (idx % 5) {
                        0 -> "CREDIT"
                        1 -> "PARTIAL"
                        else -> "CASH"
                    }
                    val paid = when (method) {
                        "CREDIT" -> 0.0
                        "PARTIAL" -> total * 0.5
                        else -> total
                    }
                    val remaining = (total - paid).coerceAtLeast(0.0)
                    val status = when {
                        remaining <= 0.001 -> "PAID"
                        paid > 0.0 -> "PARTIAL"
                        else -> "UNPAID"
                    }
                    val createdAt = now - ((idx.toLong() * yearMillis) / preset.invoiceCount.coerceAtLeast(1))
                    val productName = "${PRODUCT_BASES[prodIdx % PRODUCT_BASES.size]} #${prodIdx + 1}"

                    invoiceBatch.add(
                        SalesInvoiceEntity(
                            id = invId,
                            invoiceNumber = STRESS_INVOICE_NUMBER_BASE + idx,
                            customerId = custIdx?.let { "${STRESS_ID_PREFIX}cust_$it" },
                            customerName = custIdx?.let { "زبون اختبار #${it + 1}" } ?: "زبون نقدي",
                            exchangeRateAtCreation = 13500.0,
                            subtotalUsd = total,
                            totalUsd = total,
                            paidUsd = paid,
                            remainingUsd = remaining,
                            totalCostUsd = costTotal,
                            totalProfitUsd = profit,
                            paymentMethod = method,
                            paymentStatus = status,
                            userId = STRESS_TAG,
                            userName = "اختبار التحمل",
                            createdAt = createdAt,
                            updatedAt = createdAt,
                            createdBy = STRESS_TAG
                        )
                    )
                    itemBatch.add(
                        SalesInvoiceItemEntity(
                            id = "${STRESS_ID_PREFIX}item_$idx",
                            invoiceId = invId,
                            productId = "${STRESS_ID_PREFIX}prod_$prodIdx",
                            productName = productName,
                            unitName = "قطعة",
                            quantity = qty,
                            unitPriceOriginal = unitPrice,
                            priceCurrency = "USD",
                            unitPriceUsd = unitPrice,
                            unitCostUsd = unitCost,
                            lineTotalUsd = total,
                            lineProfitUsd = profit,
                            createdAt = createdAt,
                            updatedAt = createdAt,
                            createdBy = STRESS_TAG
                        )
                    )
                }

                database.withTransaction {
                    invoiceDao.upsertSalesInvoices(invoiceBatch)
                    invoiceDao.upsertSalesInvoiceItems(itemBatch)
                }
                invoicesDone = batchEnd
                onProgress(
                    StressTestProgress(
                        phaseAr = "جاري إضافة الفواتير ($invoicesDone / ${preset.invoiceCount})",
                        done = preset.categoryCount + preset.productCount + invoicesDone,
                        total = totalWork
                    )
                )
            }
        }

        onProgress(StressTestProgress("جاري بناء الملخصات اليومية وقياس سرعة FTS4...", totalWork, totalWork))
        runBenchmarksInternal(insertDurationMs = insertMs)
    }

    suspend fun runBenchmarksOnly(): StressTestBenchmarks = withContext(Dispatchers.IO) {
        runBenchmarksInternal(insertDurationMs = 0L)
    }

    suspend fun clearStressTestData(
        onProgress: ((StressTestProgress) -> Unit)? = null
    ): StressTestCounts = withContext(Dispatchers.IO) {
        val current = getCurrentCounts()
        if (current.hasStressData && backupManager != null) {
            onProgress?.invoke(StressTestProgress("جاري أخذ نسخة أمان تلقائية قبل الحذف...", 0, 2))
            backupManager.createSafetySnapshot("MAMO_SAFETY_PRE_CLEAR_STRESS").getOrThrow()
        }
        onProgress?.invoke(StressTestProgress("جاري حذف بيانات الاختبار فقط...", 1, 2))
        clearStressDataInternal()
        onProgress?.invoke(StressTestProgress("تم الحذف بنجاح", 2, 2))
        getCurrentCounts()
    }

    private suspend fun clearStressDataInternal() {
        database.withTransaction {
            invoiceDao.deleteSalesInvoiceItemsByCreator(STRESS_TAG)
            invoiceDao.deleteSalesInvoicesByCreator(STRESS_TAG)
            inventoryDao.deleteProductsByCreator(STRESS_TAG)
            inventoryDao.deleteCategoriesByCreator(STRESS_TAG)
            partyDao.deleteCustomersByCreator(STRESS_TAG)
            database.openHelper.writableDatabase.execSQL("DELETE FROM daily_summary WHERE createdBy = 'ROLLUP_ENGINE'")
        }
    }

    private suspend fun runBenchmarksInternal(insertDurationMs: Long): StressTestBenchmarks {
        val productCountMs = measureTimeMillis {
            inventoryDao.getActiveProductCountOnce()
        }
        var searchFound = 0
        val productSearchMs = measureTimeMillis {
            searchFound = inventoryDao.getProductsPagedOnce(
                query = "برغي",
                categoryId = null,
                onlyInStock = 0,
                stockFilter = "ALL",
                stagnantCutoff = 0L,
                limit = 50,
                offset = 0
            ).size
        }
        val ftsProductSearchMs = measureTimeMillis {
            runCatching {
                val q = androidx.sqlite.db.SimpleSQLiteQuery(
                    "SELECT p.* FROM products p INNER JOIN products_fts f ON f.productId = p.id WHERE p.isDeleted = 0 AND products_fts MATCH ? LIMIT 50",
                    arrayOf<Any>("برغي*")
                )
                inventoryDao.searchProductsByRawQuery(q)
            }
        }
        val ftsCategorySearchMs = measureTimeMillis {
            runCatching {
                val q = androidx.sqlite.db.SimpleSQLiteQuery(
                    "SELECT c.* FROM categories c INNER JOIN categories_fts f ON f.categoryId = c.id WHERE c.isDeleted = 0 AND categories_fts MATCH ? LIMIT 60",
                    arrayOf<Any>("براغي*")
                )
                inventoryDao.searchCategoriesByRawQuery(q)
            }
        }
        val ftsInvoiceSearchMs = measureTimeMillis {
            runCatching {
                val q = androidx.sqlite.db.SimpleSQLiteQuery(
                    "SELECT s.* FROM sales_invoices s INNER JOIN sales_invoices_fts f ON f.invoiceId = s.id WHERE s.isDeleted = 0 AND sales_invoices_fts MATCH ? ORDER BY s.createdAt DESC LIMIT 50",
                    arrayOf<Any>("زبون*")
                )
                invoiceDao.searchSalesInvoicesByRawQuery(q)
            }
        }
        val pagedCategoriesMs = measureTimeMillis {
            inventoryDao.getCategoriesPagedOnce("", 60, 0)
        }
        val recentInvoicesMs = measureTimeMillis {
            invoiceDao.getRecentSalesInvoicesOnce(50)
        }
        var totalSales = 0.0
        val invoiceSumMs = measureTimeMillis {
            totalSales = invoiceDao.getTotalActiveSalesUsdOnce()
        }
        val rollupBuildMs = measureTimeMillis {
            runCatching { dailySummaryRollupEngine.rebuildPastDailySummaries(daysBack = 365) }
        }
        val mergedDashboardMs = measureTimeMillis {
            val nowCal = java.util.Calendar.getInstance()
            val todayKey = com.example.domain.engine.NumberFormatter.todayDateKey(nowCal.timeInMillis)
            val monthStartCal = (nowCal.clone() as java.util.Calendar).apply { set(java.util.Calendar.DAY_OF_MONTH, 1) }
            val monthStartKey = com.example.domain.engine.NumberFormatter.todayDateKey(monthStartCal.timeInMillis)
            runCatching {
                dailySummaryRollupEngine.getMergedPeriodMetrics(monthStartKey, todayKey, nowCal.timeInMillis)
            }
        }
        return StressTestBenchmarks(
            insertDurationMs = insertDurationMs,
            productCountMs = productCountMs,
            productSearchMs = productSearchMs,
            ftsProductSearchMs = ftsProductSearchMs,
            ftsCategorySearchMs = ftsCategorySearchMs,
            ftsInvoiceSearchMs = ftsInvoiceSearchMs,
            pagedCategoriesMs = pagedCategoriesMs,
            recentInvoicesMs = recentInvoicesMs,
            invoiceSumMs = invoiceSumMs,
            rollupBuildMs = rollupBuildMs,
            mergedDashboardMs = mergedDashboardMs,
            totalSalesUsd = totalSales,
            dbSizeBytes = computeDatabaseSizeBytes(),
            productsFoundInSearch = searchFound
        )
    }

    private fun computeDatabaseSizeBytes(): Long {
        val dbFile = context.getDatabasePath(MamoDatabase.DB_NAME)
        val wal = File(dbFile.path + "-wal")
        val shm = File(dbFile.path + "-shm")
        return listOf(dbFile, wal, shm).sumOf { if (it.exists()) it.length() else 0L }
    }

    companion object {
        const val STRESS_TAG = "STRESS_TEST"
        private const val STRESS_ID_PREFIX = "stress_"
        private const val STRESS_INVOICE_NUMBER_BASE = 900_000_000L
        private const val CATEGORY_BATCH_SIZE = 500
        private const val PRODUCT_BATCH_SIZE = 500
        private const val INVOICE_BATCH_SIZE = 1_000
        private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

        private val CATEGORY_NAMES = listOf(
            "براغي ومثبتات",
            "عدد يدوية",
            "أقفال ومفصلات",
            "مواد كهربائية",
            "صحية وتمديدات",
            "دهانات ومواد لصق",
            "سلاسل وحبال",
            "معدات سلامة",
            "قطع غيار",
            "مستلزمات ورش"
        )

        private val PRODUCT_BASES = listOf(
            "برغي فولاذ",
            "مفك عزل كهربائي",
            "قفل نحاس ثقيل",
            "شريط لاصق صناعي",
            "كماشة قطع",
            "مفتاح إنجليزي",
            "صمام مياه نحاس",
            "ريشة ثقب حديد",
            "مفصلة باب فولاذ",
            "سلك نحاس معزول"
        )
    }
}
