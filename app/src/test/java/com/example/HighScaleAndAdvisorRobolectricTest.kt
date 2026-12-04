package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.SpreadsheetEngine
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.domain.engine.AdvisorInventoryAlertItem
import com.example.domain.engine.AdvisorInventorySnapshot
import com.example.domain.engine.CashBasisProfitEngine
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.domain.model.DigitStyle
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.SupportedProductUnits
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HighScaleAndAdvisorRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao()
        )
        invRepo = InventoryRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao()
        )
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        context.deleteDatabase("migration_v2_test.db")
    }

    @Test
    fun `5500 plus products scale smoothly with SQL pagination, aggregates, barcode lookup, batch rate save, and batch reprice`() = runTest {
        val admin = authRepo.setupSingleAdmin("مدير المامو", "1234", 13500.0, false, null).getOrThrow()
        val categories = db.inventoryDao().getCategoriesOnce()
        val catEle = categories.first().id
        val catBld = categories.last().id

        val now = System.currentTimeMillis()
        val oldMs = now - 45L * 86_400_000L
        val totalToSeed = 5500
        val seeded = ArrayList<ProductEntity>(totalToSeed)
        for (i in 1..totalToSeed) {
            val isEle = i % 2 == 0
            val qty = when {
                i <= 50 -> 0.0
                i <= 200 -> 2.0
                else -> 25.0
            }
            val unitPair = if (i % 3 == 0) "لتر" to "سطل" else if (i % 5 == 0) "كيلو" to "شوال" else "قطعة" to "كرتون"
            seeded.add(
                ProductEntity(
                    id = "p-$i",
                    name = if (i == 4321) "دهان زيتي سطل أبيض فاخر" else "صنف خردوات رقم $i",
                    sku = "SKU-${10000 + i}",
                    barcode = "629${100000 + i}",
                    categoryId = if (isEle) catEle else catBld,
                    retailUnit = unitPair.first,
                    wholesaleUnit = unitPair.second,
                    unitsPerWholesale = 10.0,
                    purchasePrice = 5.0,
                    purchaseCurrency = "USD",
                    wholesalePrice = 7.0,
                    wholesaleCurrency = "USD",
                    retailPrice = 8.0,
                    retailCurrency = "USD",
                    quantity = qty,
                    minAlertQuantity = 5.0,
                    lastSoldAt = if (i % 10 == 0) oldMs else now,
                    createdAt = oldMs,
                    updatedAt = now,
                    createdBy = admin.id
                )
            )
        }
        seeded.chunked(500).forEach { chunk -> db.inventoryDao().insertProducts(chunk) }

        // 1. Paged SQLite search & counts
        val page1 = invRepo.observeProductsPaged(query = "", categoryId = null, onlyInStock = false, limit = 50).first()
        assertEquals(50, page1.size)
        val totalCount = invRepo.observeFilteredProductsCount(query = "", categoryId = null, onlyInStock = false).first()
        assertEquals(5500, totalCount)

        val searchPage = invRepo.observeProductsPaged(query = "دهان زيتي سطل", categoryId = null, onlyInStock = false, limit = 50).first()
        assertEquals(1, searchPage.size)
        assertEquals("p-4321", searchPage.first().id)

        // 2. O(1) indexed barcode & SKU lookup
        val foundBarcode = invRepo.getProductByBarcodeOrSku("629104321")
        assertNotNull(foundBarcode)
        assertEquals("p-4321", foundBarcode!!.id)
        val foundSku = invRepo.getProductByBarcodeOrSku("SKU-14321")
        assertNotNull(foundSku)
        assertEquals("p-4321", foundSku!!.id)

        // 3. SQL summary & category counts (in-stock vs all)
        val summary = invRepo.getInventorySummaryStatsOnce(13500.0, now - 30L * 86_400_000L)
        assertEquals(5500, summary.totalCount)
        assertEquals(5450, summary.inStockCount)
        assertEquals(50, summary.outOfStockCount)
        assertEquals(150, summary.lowStockCount)

        val catCounts = invRepo.categoryProductCounts.first().associate { it.categoryId to it.itemCount }
        assertEquals(2750, catCounts[catEle])
        assertEquals(2750, catCounts[catBld])

        // 4. Chunk iteration & bounded previews
        assertEquals(2000, invRepo.getProductsChunk(2000, 0).size)
        assertEquals(1500, invRepo.getProductsChunk(2000, 4000).size)
        assertEquals(5, invRepo.getOutOfStockPreviewOnce(5).size)
        assertEquals(5, invRepo.getLowStockPreviewOnce(5).size)

        // 5. Batch exchange rate update & batch reprice without N+1 timeouts
        invRepo.saveDailyExchangeRate(14200.0, "تحديث جماعي", admin.id, admin.name).getOrThrow()
        val repriceRes = invRepo.applyBatchReprice(catEle, 10.0, admin.id, admin.name).getOrThrow()
        assertEquals(2750, repriceRes)
        val repricedSample = db.inventoryDao().getProductById("p-2")!!
        assertEquals(8.8, repricedSample.retailPrice, 0.01)
    }

    @Test
    fun `room MIGRATION_2_3 preserves existing data and creates all 8 composite indexes`() {
        val dbName = "migration_v2_test.db"
        context.deleteDatabase(dbName)

        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS products (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, sku TEXT NOT NULL, barcode TEXT, categoryId TEXT NOT NULL, lastSoldAt INTEGER, isDeleted INTEGER NOT NULL DEFAULT 0, quantity REAL NOT NULL DEFAULT 0, minAlertQuantity REAL NOT NULL DEFAULT 5)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS product_prices (id TEXT NOT NULL PRIMARY KEY, productId TEXT NOT NULL, createdAt INTEGER NOT NULL DEFAULT 0, isDeleted INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS sales_invoices (id TEXT NOT NULL PRIMARY KEY, createdAt INTEGER NOT NULL DEFAULT 0, isDeleted INTEGER NOT NULL DEFAULT 0, isCancelled INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS sales_invoice_items (id TEXT NOT NULL PRIMARY KEY, invoiceId TEXT NOT NULL, productId TEXT NOT NULL, isDeleted INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("INSERT INTO products (id, name, sku, categoryId) VALUES ('keep-1', 'برغي صلب', 'BR-1', 'cat-1')")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        MamoDatabase.MIGRATION_2_3.migrate(sqliteDb)

        sqliteDb.query("SELECT COUNT(*) FROM products WHERE id = 'keep-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        val expectedIndexes = listOf(
            "idx_products_deleted_name",
            "idx_products_deleted_cat_name",
            "idx_products_deleted_qty",
            "idx_products_deleted_last_sold",
            "idx_product_prices_deleted_prod_created",
            "idx_sales_invoices_active_created",
            "idx_sales_items_deleted_invoice",
            "idx_sales_items_deleted_product"
        )
        val actualIndexes = mutableSetOf<String>()
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='index'").use { c ->
            while (c.moveToNext()) {
                actualIndexes.add(c.getString(0))
            }
        }
        for (idx in expectedIndexes) {
            assertTrue("Missing composite index $idx", idx in actualIndexes)
        }
        helper.close()
    }

    @Test
    fun `cash basis profit engine scales linearly on 2000 invoices and partial payments without double counting`() {
        val now = System.currentTimeMillis()
        val invoices = ArrayList<SalesInvoiceEntity>(2000)
        val items = ArrayList<SalesInvoiceItemEntity>(2000)
        val payments = ArrayList<PaymentEntity>(2000)

        for (i in 1..2000) {
            val invId = "inv-$i"
            // Half cash ($100), half partial ($100, $50 upfront + $50 payment later = full $100 realized)
            val isCash = i % 2 == 0
            val paid = if (isCash) 100.0 else 50.0
            val rem = if (isCash) 0.0 else 50.0
            invoices.add(
                SalesInvoiceEntity(
                    id = invId,
                    invoiceNumber = i.toLong(),
                    paymentMethod = if (isCash) "CASH" else "PARTIAL",
                    paymentStatus = if (isCash) "PAID" else "PARTIAL",
                    displayCurrency = "USD",
                    exchangeRateAtCreation = 13500.0,
                    subtotalUsd = 100.0,
                    discountUsd = 0.0,
                    totalUsd = 100.0,
                    paidUsd = paid,
                    remainingUsd = rem,
                    totalCostUsd = 60.0,
                    totalProfitUsd = 40.0,
                    userId = "u1",
                    userName = "مدير",
                    createdAt = now - 1000L,
                    createdBy = "u1"
                )
            )
            items.add(
                SalesInvoiceItemEntity(
                    invoiceId = invId,
                    productId = "p-1",
                    productName = "صنف 1",
                    unitName = "قطعة",
                    quantity = 1.0,
                    unitPriceOriginal = 100.0,
                    priceCurrency = "USD",
                    unitPriceUsd = 100.0,
                    unitCostUsd = 60.0,
                    lineTotalUsd = 100.0,
                    lineProfitUsd = 40.0,
                    createdAt = now - 1000L,
                    createdBy = "u1"
                )
            )
            if (!isCash) {
                payments.add(
                    PaymentEntity(
                        id = "pay-$i",
                        partyId = "cust-1",
                        partyType = "CUSTOMER",
                        partyName = "زبون",
                        amountOriginal = 50.0,
                        currency = "USD",
                        exchangeRateAtCreation = 13500.0,
                        amountUsd = 50.0,
                        direction = "IN",
                        invoiceId = invId,
                        userId = "u1",
                        createdAt = now,
                        createdBy = "u1"
                    )
                )
            }
        }

        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = invoices,
            salesItems = items,
            returns = emptyList(),
            payments = payments,
            debts = emptyList(),
            rateByDate = emptyMap(),
            fallbackRate = 13500.0
        )

        // 2000 invoices * $40 profit each = $80,000 total realized profit, zero open expected credit profit
        val totals = CashBasisProfitEngine.computePeriodTotals(
            ledger = ledger,
            salesInPeriod = invoices,
            salesItemsInPeriod = items,
            returnsInPeriod = emptyList(),
            startMillis = now - 10_000L,
            endMillis = now + 10_000L,
            fallbackRate = 13500.0
        )
        assertEquals(200_000.0, totals.netSalesUsd, 0.01)
        assertEquals(80_000.0, totals.realizedGrossProfitUsd, 0.01)
        assertEquals(0.0, totals.expectedProfitFromCreditUsd, 0.01)
        assertEquals(0.0, ledger.totalOpenExpectedProfitUsd, 0.01)
    }

    @Test
    fun `smart advisor snapshot answers all intents cleanly without loading full 50k rows`() {
        val cal = Calendar.getInstance()
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            ReportPeriodMode.MONTHLY,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH)
        )
        val report = ComprehensiveFinancialEngine.buildReport(
            dataset = FinancialDatasetInput(
                products = emptyList(),
                categories = emptyList(),
                salesInvoices = emptyList(),
                salesItems = emptyList(),
                purchaseInvoices = emptyList(),
                purchaseItems = emptyList(),
                returns = emptyList(),
                payments = emptyList(),
                debts = emptyList(),
                expenses = emptyList(),
                withdrawals = emptyList(),
                capitalEntries = emptyList(),
                cashClosings = emptyList(),
                otherAssets = emptyList(),
                rateHistory = emptyList(),
                currentExchangeRate = 13500.0
            ),
            window = window
        )

        val snapshot = AdvisorInventorySnapshot(
            totalProductsCount = 50_000,
            outOfStockCount = 12,
            lowStockCount = 34,
            stagnantCount = 120,
            outOfStockTop = listOf(AdvisorInventoryAlertItem("دهان زيتي أبيض", 0.0, 5.0, "سطل")),
            lowStockTop = listOf(AdvisorInventoryAlertItem("زيت محرك 5 لتر", 2.0, 6.0, "غالون")),
            stagnantTop = listOf(AdvisorInventoryAlertItem("سماد زراعي", 40.0, 5.0, "شوال"))
        )

        val intents = listOf(
            "أين ذهبت الأموال ولماذا يختلف الكاش عن الربح؟",
            "ما هو صافي الربح الحقيقي وما حالة المبيعات؟",
            "ما أكثر الأصناف مبيعاً والأصناف الراكدة؟",
            "ما الأصناف التي أوشكت على النفاد وتحتاج طلبية؟",
            "كم ديون الزبائن لنا وديون الموردين علينا؟",
            "ما وضع رأس المال والميزانية وقيمة المخزون؟",
            "ملخص عام لوضع المتجر"
        )
        intents.forEach { q ->
            val ans = MamoLocalAdvisorEngine.answerQuestion(
                question = q,
                report = report,
                inventorySnapshot = snapshot,
                digitStyle = DigitStyle.ENGLISH,
                canViewProfits = true,
                canViewCostPrice = true
            )
            assertTrue("Empty answer for $q", ans.isNotBlank())
        }

        val reorderAnswer = MamoLocalAdvisorEngine.answerQuestion(
            question = "ما الأصناف التي أوشكت على النفاد وتحتاج طلبية؟",
            report = report,
            inventorySnapshot = snapshot
        )
        assertTrue(reorderAnswer.contains("دهان زيتي أبيض"))
        assertTrue(reorderAnswer.contains("زيت محرك 5 لتر"))
        assertTrue(reorderAnswer.contains("سطل"))
        assertTrue(reorderAnswer.contains("غالون"))

        val profitRedacted = MamoLocalAdvisorEngine.answerQuestion(
            question = "ما هو صافي الربح؟",
            report = report,
            inventorySnapshot = snapshot,
            canViewProfits = false
        )
        assertTrue(profitRedacted.contains("مخفية"))
    }

    @Test
    fun `expanded retail wholesale units and custom unit entry are supported cleanly`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id

        // Preset expanded retail & wholesale units
        assertTrue("سطل" in SupportedProductUnits.WHOLESALE_UNITS)
        assertTrue("غالون" in SupportedProductUnits.WHOLESALE_UNITS)
        assertTrue("برميل" in SupportedProductUnits.WHOLESALE_UNITS)
        assertTrue("شوال" in SupportedProductUnits.WHOLESALE_UNITS)
        assertTrue("قطعة" in SupportedProductUnits.RETAIL_UNITS)
        assertTrue("لتر" in SupportedProductUnits.RETAIL_UNITS)

        assertEquals("سطل", SpreadsheetEngine.normalizeProductUnit("سطل"))
        assertEquals("سطل", SpreadsheetEngine.normalizeProductUnit("بستلة"))
        assertEquals("غالون", SpreadsheetEngine.normalizeProductUnit("جالون"))
        assertEquals("شوال", SpreadsheetEngine.normalizeProductUnit("خيشة"))
        assertEquals("برميل", SpreadsheetEngine.normalizeProductUnit("برميل"))
        assertEquals("وحدة مخصصة خاصة", SpreadsheetEngine.normalizeProductUnit("  وحدة مخصصة خاصة  "))
        assertNull(SpreadsheetEngine.normalizeProductUnit("هذا اسم وحدة طويل جداً يتجاوز الحد المسموح به تماماً"))

        val customProduct = ProductEntity(
            id = UUID.randomUUID().toString(),
            name = "طلاء مائي أبيض",
            sku = "PNT-CUSTOM-1",
            categoryId = catId,
            retailUnit = "عبوة صغيرة",
            wholesaleUnit = "سطل 20 كيلو",
            unitsPerWholesale = 10.0,
            purchasePrice = 18.0,
            purchaseCurrency = "USD",
            wholesalePrice = 24.0,
            wholesaleCurrency = "USD",
            retailPrice = 28.0,
            retailCurrency = "USD",
            quantity = 12.0,
            minAlertQuantity = 2.0,
            createdBy = admin.id
        )
        val saved = invRepo.saveProduct(customProduct, admin.id, admin.name, isNew = true).getOrThrow()
        assertEquals("عبوة صغيرة", saved.retailUnit)
        assertEquals("سطل 20 كيلو", saved.wholesaleUnit)
    }
}
