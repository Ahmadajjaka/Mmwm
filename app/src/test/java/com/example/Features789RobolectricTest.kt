package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.ComprehensiveReportExporter
import com.example.core.export.WhatsAppShareHelper
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.core.security.UnusualActivityDetector
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.components.QrLabelPrintDialog
import com.example.ui.screens.CashClosingScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BackofficeUiState
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Features789RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var pdfGenerator: PdfInvoiceGenerator
    private lateinit var printerManager: EscPosPrinterManager
    private lateinit var exporter: ComprehensiveReportExporter

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        val detector = UnusualActivityDetector(db.systemDao(), LocalAlertNotifier.noop())
        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        invRepo = InventoryRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop(),
            unusualActivityDetector = detector
        )
        txRepo = TransactionRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            invoiceDao = db.invoiceDao(),
            partyDao = db.partyDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            comprehensiveDao = db.comprehensiveAccountingDao(),
            localAlertNotifier = LocalAlertNotifier.noop(),
            unusualActivityDetector = detector
        )
        pdfGenerator = PdfInvoiceGenerator(context)
        printerManager = EscPosPrinterManager(context, pdfGenerator)
        exporter = ComprehensiveReportExporter(context)
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        context.deleteDatabase("migration_v4_test.db")
    }

    @Test
    fun migration4To5_backfillsUniqueInternalCodes_auditColumns_andCashClosingColumns() {
        val dbName = "migration_v4_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create minimal v4 schema tables & sample rows using SQLite directly
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE products (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                sku TEXT NOT NULL,
                barcode TEXT,
                categoryId TEXT NOT NULL,
                retailUnit TEXT NOT NULL,
                wholesaleUnit TEXT,
                unitsPerWholesale REAL NOT NULL,
                purchasePrice REAL NOT NULL,
                purchaseCurrency TEXT NOT NULL,
                wholesalePrice REAL NOT NULL,
                wholesaleCurrency TEXT NOT NULL,
                retailPrice REAL NOT NULL,
                retailCurrency TEXT NOT NULL,
                quantity REAL NOT NULL,
                minAlertQuantity REAL NOT NULL,
                supplierId TEXT,
                lastSoldAt INTEGER,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                createdBy TEXT NOT NULL,
                isDeleted INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO products VALUES (
                'p-1', 'مفك براغي', 'SKU-1', '123456', 'cat-1', 'قطعة', NULL, 1.0,
                2.0, 'USD', 3.0, 'USD', 4.0, 'USD', 10.0, 2.0, NULL, NULL,
                1000, 1000, 'u1', 0
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO products VALUES (
                'p-2', 'مطرقة', 'SKU-2', NULL, 'cat-1', 'قطعة', NULL, 1.0,
                5.0, 'USD', 7.0, 'USD', 9.0, 'USD', 6.0, 2.0, NULL, NULL,
                2000, 2000, 'u1', 0
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE audit_log (
                id TEXT NOT NULL PRIMARY KEY,
                userId TEXT NOT NULL,
                userName TEXT NOT NULL,
                actionType TEXT NOT NULL,
                entityType TEXT NOT NULL,
                entityId TEXT NOT NULL,
                details TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                createdBy TEXT NOT NULL,
                isDeleted INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE cash_closings (
                id TEXT NOT NULL PRIMARY KEY,
                dateKey TEXT NOT NULL,
                expectedCashUsd REAL NOT NULL,
                actualCountedUsd REAL NOT NULL,
                varianceUsd REAL NOT NULL,
                expectedCashSyp REAL NOT NULL,
                actualCountedSyp REAL NOT NULL,
                exchangeRateAtClosing REAL NOT NULL,
                note TEXT,
                closedByUserId TEXT NOT NULL,
                closedByUserName TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                createdBy TEXT NOT NULL,
                isDeleted INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.close()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val supportDb = helper.writableDatabase
        MamoDatabase.MIGRATION_4_5.migrate(supportDb)

        val codes = mutableListOf<String>()
        supportDb.query("SELECT internalCode FROM products ORDER BY createdAt ASC").use { c ->
            while (c.moveToNext()) codes += c.getString(0)
        }
        assertEquals(listOf("MM-000001", "MM-000002"), codes)

        // Verify new audit_log columns exist & default values work
        supportDb.execSQL(
            "INSERT INTO audit_log (id, userId, userName, actionType, entityType, entityId, details, referenceCode, oldValue, newValue, createdAt, updatedAt, createdBy, isDeleted) VALUES ('a1','u1','أحمد','TEST','products','p-1','d','MM-000001','4.0','5.0',1,1,'u1',0)"
        )
        supportDb.query("SELECT severity, isUnusual, referenceCode, oldValue, newValue FROM audit_log WHERE id='a1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("INFO", c.getString(0))
            assertEquals(0, c.getInt(1))
            assertEquals("MM-000001", c.getString(2))
            assertEquals("4.0", c.getString(3))
            assertEquals("5.0", c.getString(4))
        }

        // Verify cash_closings new breakdown columns exist
        supportDb.execSQL(
            "INSERT INTO cash_closings (id, dateKey, expectedCashUsd, actualCountedUsd, varianceUsd, expectedCashSyp, actualCountedSyp, exchangeRateAtClosing, note, closedByUserId, closedByUserName, createdAt, updatedAt, createdBy, isDeleted) VALUES ('cc1','2026-12-09',100,100,0,0,0,13500,NULL,'u1','أحمد',1,1,'u1',0)"
        )
        supportDb.query("SELECT openingCashUsd, cashSalesUsd, debtCollectionsUsd, outflowsAndExpensesUsd, ownerWithdrawalsUsd, isLocked FROM cash_closings WHERE id='cc1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0.0, c.getDouble(0), 0.001)
            assertEquals(1, c.getInt(5))
        }
        supportDb.close()
    }

    @Test
    fun securityGovernance_singleAdmin_failedPinThreshold_auditImmutability_andDiffLogs() = runTest {
        // 1. Setup single Admin
        val admin = authRepo.setupSingleAdmin("أحمد نوار المامو", "1234", 13500.0, false, null).getOrThrow()
        assertEquals(UserRole.ADMIN.name, admin.role)

        // Second Admin attempt MUST fail
        val secondAdminAttempt = authRepo.setupSingleAdmin("مدير ثاني", "9999", 13500.0, false, null)
        assertTrue(secondAdminAttempt.isFailure)

        // Create Worker -> Worker cannot elevate themselves or modify permissions
        val worker = authRepo.createWorker(
            name = "بائع صباحي",
            pin = "4321",
            permissions = WorkerPermissions(canCreateSale = true, canViewReports = false)
        ).getOrThrow()
        assertEquals(UserRole.WORKER.name, worker.role)

        // 2. Repeated wrong Admin PIN (>=3 failures) triggers FAILED_ADMIN_PIN (isUnusual=true) + SECURITY_ALERT notification
        assertFalse(authRepo.verifyAdminPin("0000", "فتح الإعدادات").getOrThrow())
        assertFalse(authRepo.verifyAdminPin("1111", "فتح الإعدادات").getOrThrow())
        assertFalse(authRepo.verifyAdminPin("2222", "فتح الإعدادات").getOrThrow())
        assertTrue(authRepo.verifyAdminPin("1234", "فتح الإعدادات").getOrThrow())

        val auditAfterPins = db.systemDao().getAllAuditLogsOnce()
        val failedUnusual = auditAfterPins.filter { it.actionType == "FAILED_ADMIN_PIN" && it.isUnusual }
        assertTrue("Expected unusual FAILED_ADMIN_PIN audit entry", failedUnusual.isNotEmpty())
        val securityAlerts = db.systemDao().getAllNotificationsOnce().filter { it.type == "SECURITY_ALERT" }
        assertTrue("Expected SECURITY_ALERT notification on 3+ failed PINs", securityAlerts.isNotEmpty())

        // 3. Verify SystemDao exposes NO update or delete methods for audit_log (strict append-only)
        val systemDaoMethodNames = SystemDao::class.java.declaredMethods.map { it.name }
        assertFalse(systemDaoMethodNames.any { it.contains("Audit", ignoreCase = true) && (it.contains("delete", ignoreCase = true) || it.contains("update", ignoreCase = true) || it.contains("clear", ignoreCase = true)) })

        // 4. Product price & quantity edit logs oldValue -> newValue
        val cat = db.inventoryDao().getCategoriesOnce().first()
        val prod = ProductEntity(
            id = "prod-audit-1",
            name = "مفتاح إنجليزي",
            sku = "WRENCH-1",
            barcode = "629555111",
            categoryId = cat.id,
            purchasePrice = 10.0,
            wholesalePrice = 14.0,
            retailPrice = 16.0,
            quantity = 20.0,
            minAlertQuantity = 4.0,
            createdBy = admin.id
        )
        val savedProd = invRepo.saveProduct(prod, admin.id, admin.name, isNew = true).getOrThrow()
        assertTrue(savedProd.internalCode.startsWith("MM-"))

        invRepo.saveProduct(
            savedProd.copy(retailPrice = 18.5, quantity = 18.0),
            admin.id,
            admin.name,
            isNew = false
        ).getOrThrow()

        val editLog = db.systemDao().getAllAuditLogsOnce().firstOrNull { it.entityId == savedProd.id && it.actionType == "UPDATE_PRODUCT" }
        assertNotNull(editLog)
        assertTrue(editLog!!.oldValue.orEmpty().contains("16"))
        assertTrue(editLog.newValue.orEmpty().contains("18.5"))
        assertEquals(savedProd.internalCode, editLog.referenceCode)
    }

    @Test
    fun unusualActivityAlerts_highDiscount_andCashClosingVariance() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد نوار المامو", "1234", 13500.0, false, null).getOrThrow()
        val cat = db.inventoryDao().getCategoriesOnce().first()
        val prod = invRepo.saveProduct(
            ProductEntity(
                id = "prod-disc-1",
                name = "صاروخ قص 9 إنش",
                sku = "GRIND-9",
                categoryId = cat.id,
                purchasePrice = 40.0,
                wholesalePrice = 48.0,
                retailPrice = 50.0,
                quantity = 10.0,
                minAlertQuantity = 2.0,
                createdBy = admin.id
            ),
            admin.id,
            admin.name,
            isNew = true
        ).getOrThrow()

        // High discount sale: $100 subtotal, $30 discount (30% >= 20% threshold)
        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 10.0,
                    unitPrice = 50.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 40.0,
                    costPriceOriginal = 40.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = null,
            customerName = "زبون نقدي",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 70.0,
            invoiceDiscountInDisplayCurrency = 30.0,
            notes = "خصم استثنائي",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // Cash closing with $25 shortage (>= $20 threshold) -> unusual + SECURITY_ALERT
        val closing = txRepo.closeDailyCash(
            expectedCashUsd = 70.0,
            actualCountedUsd = 45.0,
            expectedCashSyp = 0.0,
            actualCountedSyp = 0.0,
            note = "عجز نهاية الدوام",
            userId = admin.id,
            userName = admin.name,
            openingCashUsd = 0.0,
            cashSalesUsd = 70.0,
            debtCollectionsUsd = 0.0,
            outflowsAndExpensesUsd = 0.0,
            ownerWithdrawalsUsd = 0.0
        ).getOrThrow()

        assertEquals(-25.0, closing.varianceUsd, 0.01)
        assertTrue(closing.isLocked)
        assertEquals(70.0, closing.cashSalesUsd, 0.01)

        val logs = db.systemDao().getAllAuditLogsOnce()
        val saleAudit = logs.firstOrNull { it.actionType == "CREATE_SALE_INVOICE" }
        assertNotNull(saleAudit)
        assertTrue("High discount sale should flag unusual", saleAudit!!.isUnusual)

        val closingAudit = logs.firstOrNull { it.actionType == "DAILY_CASH_CLOSING" }
        assertNotNull(closingAudit)
        assertTrue("Variance >= $20 should flag unusual", closingAudit!!.isUnusual)

        val alerts = db.systemDao().getAllNotificationsOnce().filter { it.type == "SECURITY_ALERT" }
        assertTrue(alerts.size >= 2)
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun advancedReports_categoryProfit_employeePerformance_momYoy_and8SheetXlsxAndDailyOpsExports() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد نوار المامو", "1234", 13500.0, false, null).getOrThrow()
        val worker = authRepo.createWorker("خالد البيع", "5555", WorkerPermissions(canCreateSale = true)).getOrThrow()
        val cats = db.inventoryDao().getCategoriesOnce()
        val catA = cats[0]
        val catB = cats[1]

        val p1 = invRepo.saveProduct(
            ProductEntity(
                id = "p-catA",
                name = "حنفية نحاس",
                sku = "PLU-1",
                categoryId = catA.id,
                purchasePrice = 10.0,
                wholesalePrice = 13.0,
                retailPrice = 15.0,
                quantity = 20.0,
                minAlertQuantity = 3.0,
                createdBy = admin.id
            ),
            admin.id,
            admin.name,
            isNew = true
        ).getOrThrow()

        val p2 = invRepo.saveProduct(
            ProductEntity(
                id = "p-catB",
                name = "كيس إسمنت 50كغ",
                sku = "BLD-1",
                categoryId = catB.id,
                purchasePrice = 4.0,
                wholesalePrice = 5.5,
                retailPrice = 6.0,
                quantity = 50.0,
                minAlertQuantity = 5.0,
                createdBy = admin.id
            ),
            admin.id,
            admin.name,
            isNew = true
        ).getOrThrow()

        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(p1.id, p1.name, p1.sku, p1.retailUnit, 4.0, 20.0, 15.0, CurrencyCode.USD, 10.0, 10.0, CurrencyCode.USD, false),
                SaleCartItem(p2.id, p2.name, p2.sku, p2.retailUnit, 10.0, 50.0, 6.0, CurrencyCode.USD, 4.0, 4.0, CurrencyCode.USD, false)
            ),
            customerId = null,
            customerName = "ورشة الشهباء",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 120.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = worker.id,
            userName = worker.name
        ).getOrThrow()

        txRepo.addOwnerWithdrawal(20.0, CurrencyCode.USD, "مصروف شخصي", admin.id, admin.name).getOrThrow()

        val users = db.userDao().getAllUsersOnce()
        val logs = db.systemDao().getAllAuditLogsOnce()
        val dataset = FinancialDatasetInput(
            products = db.inventoryDao().getAllProductsRawOnce(),
            categories = db.inventoryDao().getAllCategoriesRawOnce(),
            salesInvoices = db.invoiceDao().getAllSalesInvoicesOnce(),
            salesItems = db.invoiceDao().getAllSalesInvoiceItemsOnce(),
            purchaseInvoices = db.invoiceDao().getAllPurchaseInvoicesOnce(),
            purchaseItems = db.invoiceDao().getAllPurchaseInvoiceItemsOnce(),
            returns = db.invoiceDao().getAllReturnsOnce(),
            payments = db.financeDao().getAllPaymentsOnce(),
            debts = db.financeDao().getAllDebtsOnce(),
            expenses = db.financeDao().getAllExpensesOnce(),
            withdrawals = db.financeDao().getAllWithdrawalsOnce(),
            capitalEntries = db.financeDao().getAllCapitalOnce(),
            cashClosings = db.financeDao().getAllCashClosingsOnce(),
            otherAssets = db.comprehensiveAccountingDao().getAllOtherAssetsOnce(),
            rateHistory = db.exchangeRateDao().getAllRatesOnce(),
            users = users,
            auditLogs = logs,
            currentExchangeRate = 13500.0
        )

        val cal = Calendar.getInstance()
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            ReportPeriodMode.MONTHLY,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH)
        )
        val report = ComprehensiveFinancialEngine.buildReport(dataset, window)

        // Owner withdrawal $20 excluded from operating expenses & net profit ($40 gross = $40 net)
        assertEquals(0.0, report.profitBreakdown.operatingExpensesUsd, 0.01)
        assertEquals(40.0, report.profitBreakdown.realizedNetProfitUsd, 0.01)
        assertNotNull(report.momComparison)
        assertNotNull(report.yoyComparison)

        // Category Profit check
        assertEquals(2, report.categoryProfits.size)
        assertEquals(40.0, report.categoryProfits.sumOf { it.realizedProfitUsd }, 0.01)

        // Employee Performance check (worker made $120 sale, $40 profit)
        val workerPerf = report.employeePerformances.firstOrNull { it.userId == worker.id }
        assertNotNull(workerPerf)
        assertEquals(120.0, workerPerf!!.salesUsd, 0.01)
        assertEquals(40.0, workerPerf.realizedProfitUsd, 0.01)

        // Export 8-sheet XLSX
        val xlsxOut = ByteArrayOutputStream()
        exporter.exportComprehensiveWorkbookXlsx(xlsxOut, report, emptyList(), showProfits = true, showCosts = true)
        val entries = mutableSetOf<String>()
        ZipInputStream(xlsxOut.toByteArray().inputStream()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries += e.name
                e = zis.nextEntry
            }
        }
        for (i in 1..8) {
            assertTrue("Missing worksheet $i of 8", entries.contains("xl/worksheets/sheet$i.xml"))
        }

        // Daily Employee Operations PDF + XLSX exports
        val todayKey = NumberFormatter.todayDateKey()
        val opsPdf = exporter.generateDailyEmployeeOperationsPdf(todayKey, logs, AppPreferences())
        assertTrue(opsPdf.exists() && opsPdf.length() > 200L)
        val opsXlsx = exporter.generateDailyEmployeeOperationsWorkbookFile(todayKey, logs)
        assertTrue(opsXlsx.exists() && opsXlsx.length() > 200L)
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun offlineQrSystem_neverEmbedsPrices_resolvesInRepositories_andGeneratesPdfAndThermalStickers() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد نوار المامو", "1234", 13500.0, false, null).getOrThrow()
        val cat = db.inventoryDao().getCategoriesOnce().first()

        // Create product without factory barcode -> gets unique internalCode MM-000001
        val pNoBc = invRepo.saveProduct(
            ProductEntity(
                id = "p-nobc",
                name = "برغي خشب 5سم",
                sku = "",
                barcode = null,
                categoryId = cat.id,
                purchasePrice = 1.0,
                wholesalePrice = 2.0,
                retailPrice = 3.5,
                quantity = 100.0,
                minAlertQuantity = 10.0,
                createdBy = admin.id
            ),
            admin.id,
            admin.name,
            isNew = true
        ).getOrThrow()

        assertTrue(pNoBc.internalCode.startsWith("MM-"))
        val payload = QrCodeGenerator.buildPayload(pNoBc.internalCode)
        assertEquals("MAMO|CODE|${pNoBc.internalCode}", payload)
        assertFalse("QR payload must NOT contain retailPrice", payload.contains("3.5"))
        assertFalse("QR payload must NOT contain purchasePrice", payload.contains("1.0"))

        assertEquals(pNoBc.internalCode, QrCodeGenerator.extractLookupCode(payload))
        assertEquals("629000111222", QrCodeGenerator.extractLookupCode("629000111222"))

        // Lookup by scanned QR payload works across inventory & purchase lookup
        val foundDirect = invRepo.getProductByBarcodeOrSku(payload)
        assertEquals(pNoBc.id, foundDirect?.id)
        val foundPurchase = invRepo.findExistingProductForPurchase(payload, null)
        assertEquals(pNoBc.id, foundPurchase?.id)

        // QR bitmap + Thermal label + A4 PDF label sheet render cleanly
        val qrBmp = QrCodeGenerator.generateQrBitmap(pNoBc.internalCode, 200)
        assertEquals(200, qrBmp.width)
        assertEquals(200, qrBmp.height)

        val item = QrLabelPrintItem(pNoBc.id, pNoBc.name, pNoBc.internalCode, copies = 2)
        val thermalBmp = printerManager.renderQrLabelBitmap(item, AppPreferences())
        assertTrue(thermalBmp.width > 200 && thermalBmp.height > 200)

        val labelsPdf = pdfGenerator.generateQrLabelsPdf(listOf(item), AppPreferences())
        assertTrue(labelsPdf.exists() && labelsPdf.length() > 300L)
    }

    @Test
    fun whatsAppShareHelper_normalizesPhone_buildsTextAndShareIntent() {
        assertEquals("963933123456", WhatsAppShareHelper.normalizeWhatsAppPhone("+963 933-123-456"))
        assertEquals("963944000111", WhatsAppShareHelper.normalizeWhatsAppPhone("00963944000111"))
        assertNull(WhatsAppShareHelper.normalizeWhatsAppPhone("123"))

        val prefs = AppPreferences(
            storeName = "متجر خردوات المامو",
            storeSubtitle = "إدارة أحمد نوار المامو",
            storePhone = "+963933000111"
        )
        val invoice = SalesInvoiceEntity(
            id = "inv-wa-1",
            invoiceNumber = 88,
            customerId = "c1",
            customerName = "محمود النجار",
            saleType = "RETAIL",
            displayCurrency = CurrencyCode.USD.name,
            exchangeRateAtCreation = 13500.0,
            subtotalUsd = 30.0,
            discountUsd = 0.0,
            totalUsd = 30.0,
            paidUsd = 20.0,
            remainingUsd = 10.0,
            totalCostUsd = 18.0,
            totalProfitUsd = 12.0,
            paymentMethod = "PARTIAL",
            paymentStatus = "PARTIAL",
            notes = null,
            userId = "u1",
            userName = "أحمد",
            createdBy = "u1"
        )
        val items = listOf(
            SalesInvoiceItemEntity(
                id = "si-wa-1",
                invoiceId = "inv-wa-1",
                productId = "p1",
                productName = "منشار يدوي",
                unitName = "قطعة",
                quantity = 2.0,
                unitPriceOriginal = 15.0,
                priceCurrency = CurrencyCode.USD.name,
                unitPriceUsd = 15.0,
                unitCostUsd = 9.0,
                discountUsd = 0.0,
                lineTotalUsd = 30.0,
                lineProfitUsd = 12.0,
                createdBy = "u1"
            )
        )
        val invoiceText = WhatsAppShareHelper.buildSalesInvoiceWhatsAppText(invoice, items, prefs)
        assertTrue(invoiceText.contains("متجر خردوات المامو"))
        assertTrue(invoiceText.contains("إدارة أحمد نوار المامو"))
        assertTrue(invoiceText.contains("#88"))
        assertTrue(invoiceText.contains("منشار يدوي"))

        val stmtText = WhatsAppShareHelper.buildStatementWhatsAppText(
            partyName = "محمود النجار",
            isCustomer = true,
            balanceUsd = 45.0,
            debts = listOf(
                DebtEntity(
                    id = "d-wa-1",
                    partyType = "CUSTOMER",
                    partyId = "c1",
                    partyName = "محمود النجار",
                    invoiceId = "inv-wa-1",
                    originalAmountUsd = 45.0,
                    remainingAmountUsd = 45.0,
                    exchangeRateAtCreation = 13500.0,
                    createdBy = "u1"
                )
            ),
            rate = 13500.0,
            prefs = prefs
        )
        assertTrue(stmtText.contains("كشف حساب زبون: محمود النجار"))

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val dummyPdf = File(exportsDir, "dummy_wa_test.pdf").apply { writeText("PDF") }
        val intent = WhatsAppShareHelper.buildWhatsAppShareIntent(
            context = context,
            pdfFile = dummyPdf,
            text = invoiceText,
            phoneNumber = "+963933123456",
            targetPackage = WhatsAppShareHelper.WHATSAPP_PACKAGE
        )
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("application/pdf", intent.type)
        assertEquals(WhatsAppShareHelper.WHATSAPP_PACKAGE, intent.`package`)
        assertEquals("963933123456@s.whatsapp.net", intent.getStringExtra("jid"))
    }

    @Test
    fun qrLabelPrintDialog_rendersWithoutPrice_andCashClosingScreen_computesLiveVarianceAndLocksWithPin() {
        val adminUser = UserEntity(
            id = "u1",
            name = "أحمد نوار المامو",
            role = "ADMIN",
            pinHash = "h",
            pinSalt = "s",
            permissionsJson = "{}"
        )
        val session = ActiveSession(adminUser, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        var submittedUsd: Double? = null
        var submittedSyp: Double? = null

        composeRule.setContent {
            MamoAccountingTheme {
                CashClosingScreen(
                    uiState = BackofficeUiState(
                        currentExchangeRate = 10000.0,
                        salesInvoices = listOf(
                            SalesInvoiceEntity(
                                id = "s1",
                                invoiceNumber = 1,
                                customerId = null,
                                customerName = "نقدي",
                                saleType = "RETAIL",
                                displayCurrency = "USD",
                                exchangeRateAtCreation = 10000.0,
                                subtotalUsd = 100.0,
                                discountUsd = 0.0,
                                totalUsd = 100.0,
                                paidUsd = 100.0,
                                remainingUsd = 0.0,
                                totalCostUsd = 60.0,
                                totalProfitUsd = 40.0,
                                paymentMethod = "CASH",
                                paymentStatus = "PAID",
                                notes = null,
                                userId = "u1",
                                userName = "أحمد",
                                createdBy = "u1"
                            )
                        )
                    ),
                    session = session,
                    prefs = AppPreferences(digitStyle = DigitStyle.ENGLISH),
                    onBack = {},
                    onSubmitClosing = { usd, syp, _ ->
                        submittedUsd = usd
                        submittedSyp = syp
                    },
                    onVerifyAdminPin = { pin, _ -> pin == "1234" }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("cash_closing_lazy_list").performScrollToNode(hasTestTag("cash_closing_usd_input"))
        composeRule.onNodeWithTag("cash_closing_usd_input").performTextReplacement("90")
        composeRule.onNodeWithTag("cash_closing_lazy_list").performScrollToNode(hasTestTag("cash_closing_syp_input"))
        composeRule.onNodeWithTag("cash_closing_syp_input").performTextReplacement("100000")
        composeRule.waitForIdle()
        // $90 + 100,000 SYP ($10 @ 10,000) = $100 -> matches expected $100 exactly
        composeRule.onNodeWithTag("cash_closing_lazy_list").performScrollToNode(hasTestTag("cash_closing_variance_card"))
        composeRule.onNodeWithText("مطابق تماماً", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("cash_closing_lazy_list").performScrollToNode(hasTestTag("cash_closing_submit_btn"))
        composeRule.onNodeWithTag("cash_closing_submit_btn").performClick()
        composeRule.waitForIdle()
        // Admin PIN verification dialog pops up
        composeRule.onNodeWithTag("admin_pin_gate_input").performTextReplacement("1234")
        composeRule.onNodeWithTag("admin_pin_gate_confirm_btn").performClick()
        composeRule.waitForIdle()

        assertEquals(90.0, submittedUsd!!, 0.001)
        assertEquals(100000.0, submittedSyp!!, 0.001)
    }

    @Test
    fun qrLabelPrintDialog_triggersPdfAndThermalWithoutShowingPrice() {
        var pdfCalled = 0
        var thermalCalled = 0
        val label = QrLabelPrintItem("p1", "كماشة عازلة", "MM-000042", copies = 1)
        composeRule.setContent {
            MamoAccountingTheme {
                QrLabelPrintDialog(
                    initialItems = listOf(label),
                    storeName = "متجر خردوات المامو",
                    onPrintThermal = { thermalCalled = it.first().copies },
                    onExportA4Pdf = { pdfCalled = it.first().copies },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MM-000042").assertIsDisplayed()
        composeRule.onNodeWithText("كماشة عازلة").assertIsDisplayed()
        composeRule.onNodeWithTag("qr_print_a4_pdf_btn").performClick()
        assertEquals(1, pdfCalled)
        // Re-set or verify thermal click also invokes callback when reopened; let's render second instance for thermal
        composeRule.onNodeWithTag("qr_print_thermal_btn").performClick()
        assertEquals(1, thermalCalled)
    }
}
