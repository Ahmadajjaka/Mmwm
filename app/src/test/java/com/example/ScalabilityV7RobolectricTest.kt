package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.local.DailySummaryRollupEngine
import com.example.data.local.FtsQueryBuilder
import com.example.data.local.MamoDatabase
import com.example.data.local.StressTestManager
import com.example.data.local.StressTestPreset
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.preferences.PreferencesRepository
import com.example.domain.engine.NumberFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class ScalabilityV7RobolectricTest {

    private var db: MamoDatabase? = null
    private var secondDb: MamoDatabase? = null

    @After
    fun tearDown() {
        db?.close()
        db = null
        secondDb?.close()
        secondDb = null
    }

    private fun openInMemoryDb(context: Context): MamoDatabase {
        return Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun ftsQueryBuilder_sanitizesOperatorsAndBuildsArabicPrefixQueries() {
        assertNull(FtsQueryBuilder.buildPrefixMatchQuery("   "))
        assertNull(FtsQueryBuilder.buildPrefixMatchQuery("***\"\"---:::"))
        assertEquals("برغ* فولا*", FtsQueryBuilder.buildPrefixMatchQuery("برغ  فولا"))
        assertEquals("مفت* 12*", FtsQueryBuilder.buildPrefixMatchQuery("\"مفت\"-12*"))
    }

    @Test
    fun fts4Triggers_syncInsertUpdateAndDeleteAcrossProductsCategoriesAndInvoices() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryDb(context).also { db = it }
        val invDao = database.inventoryDao()
        val invoiceDao = database.invoiceDao()

        val cat = CategoryEntity(id = "cat_1", name = "مفكات كهربائية", createdBy = "ADMIN")
        invDao.insertCategory(cat)
        val prod = ProductEntity(
            id = "prod_1",
            name = "مفك فليبس أصلي",
            sku = "SKU-FP-01",
            barcode = "622000111222",
            internalCode = "MM-0001",
            categoryId = "cat_1",
            purchasePrice = 5.0,
            wholesalePrice = 7.0,
            retailPrice = 9.0,
            quantity = 10.0,
            createdBy = "ADMIN"
        )
        invDao.insertProduct(prod)
        val inv = SalesInvoiceEntity(
            id = "inv_1",
            invoiceNumber = 4040L,
            customerName = "أحمد الخطيب",
            exchangeRateAtCreation = 13500.0,
            subtotalUsd = 9.0,
            totalUsd = 9.0,
            paidUsd = 9.0,
            remainingUsd = 0.0,
            totalCostUsd = 5.0,
            totalProfitUsd = 4.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            notes = "تسليم فوري",
            userId = "u1",
            userName = "مدير",
            createdBy = "ADMIN"
        )
        invoiceDao.insertSalesInvoice(inv)

        // Initial FTS matches
        val catHits = invDao.searchCategoriesByRawQuery(
            SimpleSQLiteQuery(
                "SELECT c.* FROM categories c INNER JOIN categories_fts f ON f.categoryId = c.id WHERE categories_fts MATCH ?",
                arrayOf("مفكا*")
            )
        )
        assertEquals(1, catHits.size)
        assertEquals("cat_1", catHits.first().id)

        val prodHits = invDao.searchProductsByRawQuery(
            SimpleSQLiteQuery(
                "SELECT p.* FROM products p INNER JOIN products_fts f ON f.productId = p.id WHERE products_fts MATCH ?",
                arrayOf("فليبس*")
            )
        )
        assertEquals(1, prodHits.size)
        assertEquals("prod_1", prodHits.first().id)

        val invHits = invoiceDao.searchSalesInvoicesByRawQuery(
            SimpleSQLiteQuery(
                "SELECT s.* FROM sales_invoices s INNER JOIN sales_invoices_fts f ON f.invoiceId = s.id WHERE sales_invoices_fts MATCH ?",
                arrayOf("الخطي*")
            )
        )
        assertEquals(1, invHits.size)
        assertEquals("inv_1", invHits.first().id)

        // Update trigger test
        invDao.insertProduct(prod.copy(name = "مطرقة حديدية"))
        val oldProdHits = invDao.searchProductsByRawQuery(
            SimpleSQLiteQuery(
                "SELECT p.* FROM products p INNER JOIN products_fts f ON f.productId = p.id WHERE products_fts MATCH ?",
                arrayOf("فليبس*")
            )
        )
        val newProdHits = invDao.searchProductsByRawQuery(
            SimpleSQLiteQuery(
                "SELECT p.* FROM products p INNER JOIN products_fts f ON f.productId = p.id WHERE products_fts MATCH ?",
                arrayOf("مطر*")
            )
        )
        assertTrue(oldProdHits.isEmpty())
        assertEquals(1, newProdHits.size)

        // Delete trigger test
        invoiceDao.deleteSalesInvoicesByCreator("ADMIN")
        val deletedInvHits = invoiceDao.searchSalesInvoicesByRawQuery(
            SimpleSQLiteQuery(
                "SELECT s.* FROM sales_invoices s INNER JOIN sales_invoices_fts f ON f.invoiceId = s.id WHERE sales_invoices_fts MATCH ?",
                arrayOf("الخطي*")
            )
        )
        assertTrue(deletedInvHits.isEmpty())
    }

    @Test
    fun sqlitePagination_pagesInvoicesBy50AndCategoriesBy60WithFilters() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryDb(context).also { db = it }
        val invDao = database.inventoryDao()
        val invoiceDao = database.invoiceDao()
        val now = System.currentTimeMillis()

        val categories = (1..130).map { idx ->
            CategoryEntity(
                id = "c_$idx",
                name = if (idx <= 5) "براغي خاصة #$idx" else "تصنيف عام #$idx",
                sortOrder = idx,
                createdAt = now,
                updatedAt = now,
                createdBy = "ADMIN"
            )
        }
        invDao.insertCategories(categories)

        val catPage1 = invDao.observeCategoriesPaged(query = "", limit = 60).first()
        assertEquals(60, catPage1.size)
        val filteredCats = invDao.observeCategoriesPaged(query = "براغي خاصة", limit = 60).first()
        assertEquals(5, filteredCats.size)
        assertEquals(5, invDao.observeFilteredCategoriesCount("براغي خاصة").first())

        val invoices = (1..120).map { idx ->
            val isDebt = idx % 3 == 0
            SalesInvoiceEntity(
                id = "inv_$idx",
                invoiceNumber = idx.toLong(),
                customerName = if (idx <= 10) "عميل مميز" else "عميل عادي $idx",
                exchangeRateAtCreation = 13500.0,
                subtotalUsd = 10.0,
                totalUsd = 10.0,
                paidUsd = if (isDebt) 0.0 else 10.0,
                remainingUsd = if (isDebt) 10.0 else 0.0,
                totalCostUsd = 6.0,
                totalProfitUsd = 4.0,
                paymentMethod = if (isDebt) "CREDIT" else "CASH",
                paymentStatus = if (isDebt) "DEBT" else "PAID",
                userId = "u1",
                userName = "مدير",
                createdAt = now - TimeUnit.MINUTES.toMillis(idx.toLong()),
                createdBy = "ADMIN"
            )
        }
        invoices.chunked(50).forEach { chunk ->
            chunk.forEach { invoiceDao.insertSalesInvoice(it) }
        }

        val page1 = invoiceDao.observeSalesInvoicesPaged(
            query = "",
            paymentMethod = "ALL",
            statusFilter = "ALL",
            startMillis = 0L,
            endMillis = 0L,
            limit = 50
        ).first()
        assertEquals(50, page1.size)
        assertEquals(120, invoiceDao.observeFilteredSalesInvoicesCount("", "ALL", "ALL", 0L, 0L).first())

        val debtOnly = invoiceDao.observeSalesInvoicesPaged(
            query = "",
            paymentMethod = "CREDIT",
            statusFilter = "DEBT",
            startMillis = 0L,
            endMillis = 0L,
            limit = 50
        ).first()
        assertEquals(40, debtOnly.size)

        val searchOnly = invoiceDao.observeSalesInvoicesPaged(
            query = "عميل مميز",
            paymentMethod = "ALL",
            statusFilter = "ALL",
            startMillis = 0L,
            endMillis = 0L,
            limit = 50
        ).first()
        assertEquals(10, searchOnly.size)
    }

    @Test
    fun dailySummaryRollupEngine_mergesPastRollupsWithLiveTodayAggregate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryDb(context).also { db = it }
        val engine = DailySummaryRollupEngine(
            database = database,
            invoiceDao = database.invoiceDao(),
            financeDao = database.financeDao(),
            exchangeRateDao = database.exchangeRateDao()
        )
        val now = System.currentTimeMillis()
        val todayStart = DailySummaryRollupEngine.startOfDayMillis(now)
        val yesterdayMid = todayStart - TimeUnit.HOURS.toMillis(12)
        val twoDaysAgoMid = todayStart - TimeUnit.HOURS.toMillis(36)

        database.exchangeRateDao().insertRate(
            ExchangeRateEntity(
                id = "r1",
                dateKey = NumberFormatter.todayDateKey(now),
                usdToSypRate = 13500.0,
                createdBy = "ADMIN"
            )
        )

        database.invoiceDao().insertSalesInvoice(
            SalesInvoiceEntity(
                id = "inv_y",
                invoiceNumber = 1L,
                exchangeRateAtCreation = 13500.0,
                subtotalUsd = 100.0,
                totalUsd = 100.0,
                paidUsd = 100.0,
                remainingUsd = 0.0,
                totalCostUsd = 60.0,
                totalProfitUsd = 40.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                userId = "u1",
                userName = "مدير",
                createdAt = yesterdayMid,
                createdBy = "ADMIN"
            )
        )
        database.invoiceDao().insertSalesInvoice(
            SalesInvoiceEntity(
                id = "inv_2d",
                invoiceNumber = 2L,
                exchangeRateAtCreation = 13500.0,
                subtotalUsd = 50.0,
                totalUsd = 50.0,
                paidUsd = 50.0,
                remainingUsd = 0.0,
                totalCostUsd = 30.0,
                totalProfitUsd = 20.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                userId = "u1",
                userName = "مدير",
                createdAt = twoDaysAgoMid,
                createdBy = "ADMIN"
            )
        )
        database.financeDao().insertExpense(
            ExpenseEntity(
                id = "exp_y",
                category = "كهرباء",
                amountOriginal = 10.0,
                currency = "USD",
                exchangeRateAtCreation = 13500.0,
                amountUsd = 10.0,
                expenseDateAt = yesterdayMid,
                createdAt = yesterdayMid,
                createdBy = "ADMIN"
            )
        )
        // Live today invoice (must NOT be double-counted, comes from live SQLite query)
        database.invoiceDao().insertSalesInvoice(
            SalesInvoiceEntity(
                id = "inv_today",
                invoiceNumber = 3L,
                exchangeRateAtCreation = 13500.0,
                subtotalUsd = 75.0,
                totalUsd = 75.0,
                paidUsd = 75.0,
                remainingUsd = 0.0,
                totalCostUsd = 45.0,
                totalProfitUsd = 30.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                userId = "u1",
                userName = "مدير",
                createdAt = todayStart + 60_000L,
                createdBy = "ADMIN"
            )
        )

        val builtDays = engine.rebuildPastDailySummaries(daysBack = 10, nowMillis = now)
        assertEquals(2, builtDays)

        val merged = engine.getMergedPeriodMetrics(
            startDateKey = NumberFormatter.todayDateKey(twoDaysAgoMid),
            endDateKey = NumberFormatter.todayDateKey(now),
            nowMillis = now
        )
        assertEquals(2, merged.pastDaysFromRollup)
        assertEquals(1, merged.todayInvoiceCount)
        assertEquals(225.0, merged.totalSalesUsd, 0.01)
        assertEquals(135.0, merged.totalCostUsd, 0.01)
        assertEquals(90.0, merged.grossProfitUsd, 0.01)
        assertEquals(10.0, merged.totalExpensesUsd, 0.01)
        assertEquals(80.0, merged.netProfitUsd, 0.01)
    }

    @Test
    fun streamingJsonBackup_exportsAndRestoresValidChunkedJson() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDb = openInMemoryDb(context).also { db = it }
        val prefs = PreferencesRepository(context)
        val sourceBackupManager = BackupManager(context, sourceDb, sourceDb.systemDao(), prefs)
        val sourcePortability = JsonDatabasePortabilityManager(
            context = context,
            db = sourceDb,
            userDao = sourceDb.userDao(),
            systemDao = sourceDb.systemDao(),
            exchangeRateDao = sourceDb.exchangeRateDao(),
            inventoryDao = sourceDb.inventoryDao(),
            partyDao = sourceDb.partyDao(),
            invoiceDao = sourceDb.invoiceDao(),
            financeDao = sourceDb.financeDao(),
            comprehensiveDao = sourceDb.comprehensiveAccountingDao(),
            backupManager = sourceBackupManager
        )

        val cats = (1..12).map { CategoryEntity(id = "bc_$it", name = "قسم نسخ $it", createdBy = "ADMIN") }
        sourceDb.inventoryDao().insertCategories(cats)
        val prods = (1..25).map {
            ProductEntity(
                id = "bp_$it",
                name = "صنف نسخ $it",
                sku = "BSKU-$it",
                internalCode = "MM-B$it",
                categoryId = "bc_${(it % 12) + 1}",
                purchasePrice = 2.0,
                wholesalePrice = 3.0,
                retailPrice = 4.0,
                quantity = 5.0,
                createdBy = "ADMIN"
            )
        }
        sourceDb.inventoryDao().insertProducts(prods)

        val out = ByteArrayOutputStream()
        val exportedCount = sourcePortability.writeFullJsonStreaming(out)
        assertEquals(37L, exportedCount)

        val jsonBytes = out.toByteArray()
        val parsed = Json.parseToJsonElement(jsonBytes.toString(Charsets.UTF_8)).jsonObject
        assertEquals(12, parsed["categories"]!!.jsonArray.size)
        assertEquals(25, parsed["products"]!!.jsonArray.size)

        val targetDb = openInMemoryDb(context).also { secondDb = it }
        val targetBackupManager = BackupManager(context, targetDb, targetDb.systemDao(), prefs)
        val targetPortability = JsonDatabasePortabilityManager(
            context = context,
            db = targetDb,
            userDao = targetDb.userDao(),
            systemDao = targetDb.systemDao(),
            exchangeRateDao = targetDb.exchangeRateDao(),
            inventoryDao = targetDb.inventoryDao(),
            partyDao = targetDb.partyDao(),
            invoiceDao = targetDb.invoiceDao(),
            financeDao = targetDb.financeDao(),
            comprehensiveDao = targetDb.comprehensiveAccountingDao(),
            backupManager = targetBackupManager
        )

        val importResult = targetPortability.importFullJsonStreaming(ByteArrayInputStream(jsonBytes), compressed = false)
        assertTrue(importResult.isSuccess)
        assertEquals(37L, importResult.getOrNull())
        assertEquals(12, targetDb.inventoryDao().getActiveCategoryCountOnce())
        assertEquals(25, targetDb.inventoryDao().getActiveProductCountOnce())
    }

    @Test
    fun stressTestManager_lightPresetSeedsBenchmarksAndCleansCategoriesAndRollups() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryDb(context).also { db = it }
        val rollupEngine = DailySummaryRollupEngine(
            database = database,
            invoiceDao = database.invoiceDao(),
            financeDao = database.financeDao(),
            exchangeRateDao = database.exchangeRateDao()
        )
        database.inventoryDao().insertCategory(CategoryEntity(id = "real_cat", name = "قسم أصلي", createdBy = "REAL_ADMIN"))
        database.inventoryDao().insertProduct(
            ProductEntity(
                id = "real_prod",
                name = "مفك أصلي",
                sku = "R1",
                internalCode = "MM-R1",
                categoryId = "real_cat",
                purchasePrice = 5.0,
                wholesalePrice = 7.0,
                retailPrice = 9.0,
                quantity = 5.0,
                createdBy = "REAL_ADMIN"
            )
        )

        val manager = StressTestManager(database, rollupEngine, context)
        val bench = manager.runStressTest(StressTestPreset.LIGHT) {}
        assertTrue(bench.totalSalesUsd > 0.0)
        assertTrue(bench.ftsProductSearchMs >= 0L)
        assertTrue(bench.ftsCategorySearchMs >= 0L)
        assertTrue(bench.ftsInvoiceSearchMs >= 0L)
        assertTrue(bench.pagedCategoriesMs >= 0L)
        assertTrue(bench.rollupBuildMs >= 0L)
        assertTrue(bench.mergedDashboardMs >= 0L)

        val countsAfterRun = manager.getCurrentCounts()
        assertEquals(StressTestPreset.LIGHT.categoryCount, countsAfterRun.stressCategories)
        assertEquals(StressTestPreset.LIGHT.productCount, countsAfterRun.stressProducts)
        assertEquals(StressTestPreset.LIGHT.invoiceCount, countsAfterRun.stressInvoices)
        assertEquals(StressTestPreset.LIGHT.categoryCount + 1, countsAfterRun.totalCategoriesInDb)

        val countsAfterClear = manager.clearStressTestData()
        assertEquals(0, countsAfterClear.stressCategories)
        assertEquals(0, countsAfterClear.stressProducts)
        assertEquals(0, countsAfterClear.stressInvoices)
        assertEquals(1, countsAfterClear.totalCategoriesInDb)
        assertEquals(1, countsAfterClear.totalProductsInDb)
        assertNotNull(database.inventoryDao().getProductById("real_prod"))
        assertTrue(database.financeDao().getAllDailySummariesOnce().none { it.createdBy == "ROLLUP_ENGINE" })
    }
}
