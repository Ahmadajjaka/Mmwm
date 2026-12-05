package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.notifications.AlertCheckRunner
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.ocr.OcrDocumentParser
import com.example.core.ocr.OcrScanTarget
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.backup.BackupManager
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.WorkerPermissions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NewFeaturesRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        prefsRepo = PreferencesRepository(context)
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
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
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
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        backupManager = BackupManager(
            context = context,
            db = db,
            systemDao = db.systemDao(),
            preferencesRepository = prefsRepo
        )
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun `clearLocalStoreDataPreservingAuth wipes store tables while preserving admin workers login logs categories and rates`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد المامو", "1234", 13500.0, true, null).getOrThrow()
        val worker = authRepo.createWorker("رامي المبيعات", "5678", WorkerPermissions.DEFAULT_WORKER).getOrThrow()

        // Perform employee login and switch back to admin so login logs exist
        val workerSession = authRepo.loginWithPin(worker.id, "5678").getOrThrow()
        assertEquals(worker.id, workerSession.user.id)
        val adminSession = authRepo.loginWithPin(admin.id, "1234").getOrThrow()
        assertEquals(admin.id, adminSession.user.id)

        val categoriesBefore = db.inventoryDao().getCategoriesOnce()
        assertTrue(categoriesBefore.isNotEmpty())
        val catId = categoriesBefore.first().id

        // Add store operational data: product, customer, supplier, sale, debt, expense, operational log
        val product = ProductEntity(
            name = "مفتاح إنجليزي",
            sku = "WR-101",
            barcode = "629000111222",
            categoryId = catId,
            retailUnit = "قطعة",
            wholesaleUnit = "صندوق",
            unitsPerWholesale = 10.0,
            purchasePrice = 4.0,
            purchaseCurrency = "USD",
            wholesalePrice = 5.5,
            wholesaleCurrency = "USD",
            retailPrice = 7.0,
            retailCurrency = "USD",
            quantity = 20.0,
            minAlertQuantity = 3.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(product, isNew = true, userId = admin.id, userName = admin.name).getOrThrow()

        val customer = txRepo.saveCustomer("شركة البناء", "0991122334", "حلب", null, admin.id).getOrThrow()
        txRepo.saveSupplier("مورد الأدوات", "0998877665", "دمشق", admin.id).getOrThrow()
        txRepo.addExpense("كهرباء", 25.0, CurrencyCode.USD, false, null, "فاتورة", admin.id, admin.name).getOrThrow()

        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = product.id,
                    productName = product.name,
                    sku = product.sku,
                    unitName = "قطعة",
                    quantity = 2.0,
                    availableQuantity = 20.0,
                    unitPrice = 7.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 4.0,
                    costPriceOriginal = 4.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = customer.id,
            customerName = customer.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = "بيع آجل",
            userId = admin.id,
            userName = admin.name,
            debtDueDateAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(5)
        ).getOrThrow()

        // Extra operational audit log that SHOULD be cleared
        db.systemDao().insertAuditLog(
            AuditLogEntity(
                userId = admin.id,
                userName = admin.name,
                actionType = "CREATE_PRODUCT",
                entityType = "products",
                entityId = product.id,
                details = "إنشاء صنف تجريبي",
                createdBy = admin.id
            )
        )

        val safetyPath = backupManager.clearLocalStoreDataPreservingAuth(admin.id, admin.name).getOrThrow()
        assertTrue("Safety backup file should exist before wipe", File(safetyPath).exists())

        // 1. Store operational data must be cleared
        assertEquals(0L, db.systemDao().countProducts())
        assertEquals(0L, db.systemDao().countCustomers())
        assertEquals(0L, db.systemDao().countSuppliers())
        assertEquals(0L, db.systemDao().countSalesInvoices())
        assertEquals(0L, db.systemDao().countPurchaseInvoices())
        assertEquals(0L, db.systemDao().countDebts())
        assertEquals(0L, db.systemDao().countExpenses())
        assertEquals(0L, db.systemDao().countNotifications())

        // 2. Users (admin + worker), PINs, active session, categories, exchange rates must be preserved!
        val keptUsers = db.userDao().getAllUsersOnce()
        assertEquals(2, keptUsers.size)
        assertTrue(keptUsers.any { it.id == admin.id && it.role == "ADMIN" })
        assertTrue(keptUsers.any { it.id == worker.id && it.role == "WORKER" })
        assertNotNull("Active session must remain logged in", authRepo.activeSession.value)

        // Worker can still log in with original PIN
        val relogin = authRepo.loginWithPin(worker.id, "5678")
        assertTrue("Worker PIN login must still succeed after store wipe", relogin.isSuccess)

        val keptCategories = db.inventoryDao().getCategoriesOnce()
        assertEquals(categoriesBefore.size, keptCategories.size)
        assertNotNull(db.exchangeRateDao().getLatestRate())

        // 3. Employee login & worker logs kept; operational store log cleared; wipe audit recorded
        val auditLogs = db.systemDao().getAllAuditLogsOnce()
        assertTrue(auditLogs.any { it.actionType == "USER_LOGIN" && it.userId == worker.id })
        assertTrue(auditLogs.any { it.actionType == "CREATE_WORKER" })
        assertTrue(auditLogs.any { it.actionType == "LOCAL_STORE_DATA_WIPED_KEEP_USERS" })
        assertTrue("Operational product log should be removed", auditLogs.none { it.actionType == "CREATE_PRODUCT" })

        val backupLogs = db.systemDao().getAllBackupLogsOnce()
        assertTrue(backupLogs.any { it.backupType == "LOCAL_SAFETY_PRE_WIPE" && it.integrityPassed })
    }

    @Test
    fun `AlertCheckRunner detects immediate low stock and overdue or upcoming debts using SQL queries`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد المامو", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id

        // Product drops to minAlertQuantity -> immediate notification inserted
        val lowProd = ProductEntity(
            name = "صمام نحاس 1 إنش",
            sku = "VALVE-01",
            categoryId = catId,
            retailUnit = "قطعة",
            wholesaleUnit = "علبة",
            unitsPerWholesale = 10.0,
            purchasePrice = 2.0,
            purchaseCurrency = "USD",
            wholesalePrice = 3.0,
            wholesaleCurrency = "USD",
            retailPrice = 4.0,
            retailCurrency = "USD",
            quantity = 6.0,
            minAlertQuantity = 4.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(lowProd, isNew = true, userId = admin.id, userName = admin.name).getOrThrow()

        val customer = txRepo.saveCustomer("محمود الخطيب", "0991234567", "حلب", null, admin.id).getOrThrow()

        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = lowProd.id,
                    productName = lowProd.name,
                    sku = lowProd.sku,
                    unitName = "قطعة",
                    quantity = 3.0,
                    availableQuantity = 6.0,
                    unitPrice = 4.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 2.0,
                    costPriceOriginal = 2.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = customer.id,
            customerName = customer.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name,
            debtDueDateAt = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1) // Already overdue!
        ).getOrThrow()

        // Immediate low-stock notification should already exist
        val immediateNotifs = db.systemDao().observeNotifications().first()
        assertTrue(immediateNotifs.any { it.type == "LOW_STOCK" && it.title.contains("صمام نحاس") })

        // Periodic scheduled check detects both low stock and overdue debt
        val runner = AlertCheckRunner(
            exchangeRateDao = db.exchangeRateDao(),
            inventoryDao = db.inventoryDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao(),
            preferencesRepository = prefsRepo,
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        val summary = runner.runScheduledChecks(postSystemNotifications = false)
        assertEquals(1, summary.lowStockCount)
        assertEquals(1, summary.dueDebtsCount)
        assertEquals(1, summary.overdueDebtsCount)

        val allNotifs = db.systemDao().observeNotifications().first()
        assertTrue(allNotifs.any { it.type == "DEBT_DUE" && it.message.contains("محمود الخطيب") })
    }

    @Test
    fun `OcrDocumentParser normalizes Arabic digits and extracts units, barcode, SKU, qty, and prices`() {
        val sampleText = """
            اسم الصنف: دهان بلاستيك أبيض ممتاز
            SKU: PNT-405
            6291041500214
            الكمية: ١٢ سطل
            سعر الشراء: ١٨.٥ دولار
            سعر المبيع: ٢٤.٧٥ $
        """.trimIndent()

        val parsed = OcrDocumentParser.parse(sampleText, OcrScanTarget.PRODUCT)
        assertTrue(parsed.suggestedTitle?.contains("دهان بلاستيك أبيض") == true)
        assertEquals("PNT-405", parsed.suggestedSku)
        assertEquals("6291041500214", parsed.suggestedBarcode)
        assertEquals("سطل", parsed.suggestedUnit)
        assertEquals(12.0, parsed.suggestedQuantity!!, 0.01)
        assertEquals(18.5, parsed.suggestedPurchasePrice!!, 0.01)
        assertEquals(24.75, parsed.suggestedRetailPrice!!, 0.01)
        assertEquals(CurrencyCode.USD, parsed.suggestedCurrency)

        val expenseText = """
            وصل فاتورة كهرباء الورشة
            المبلغ الإجمالي: ١٥٠,٠٠٠ ل.س
        """.trimIndent()
        val parsedExpense = OcrDocumentParser.parse(expenseText, OcrScanTarget.EXPENSE)
        assertEquals(150000.0, parsedExpense.suggestedExpenseAmount!!, 0.01)
        assertEquals(CurrencyCode.SYP, parsedExpense.suggestedCurrency)
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun `PdfInvoiceGenerator builds valid non-empty A4 PDF with IBM Plex Sans Arabic`() {
        val generator = PdfInvoiceGenerator(context)
        val invoice = SalesInvoiceEntity(
            invoiceNumber = 1042L,
            customerName = "شركة الإعمار الهندسية",
            saleType = "WHOLESALE",
            displayCurrency = "USD",
            exchangeRateAtCreation = 13500.0,
            subtotalUsd = 120.0,
            discountUsd = 0.0,
            totalUsd = 120.0,
            paidUsd = 120.0,
            remainingUsd = 0.0,
            totalCostUsd = 90.0,
            totalProfitUsd = 30.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            notes = "تسليم فوري مع الضمان",
            userId = "u1",
            userName = "أحمد المامو",
            createdBy = "u1"
        )
        val items = listOf(
            SalesInvoiceItemEntity(
                invoiceId = invoice.id,
                productId = "p1",
                productName = "طلاء أكريليك مقاوم للرطوبة",
                unitName = "غالون",
                quantity = 4.0,
                unitPriceOriginal = 30.0,
                priceCurrency = "USD",
                unitPriceUsd = 30.0,
                unitCostUsd = 22.5,
                discountUsd = 0.0,
                lineTotalUsd = 120.0,
                lineProfitUsd = 30.0,
                createdBy = "u1"
            )
        )
        val pdfFile = generator.generateSalesInvoicePdf(invoice, items, AppPreferences())
        assertTrue(pdfFile.exists())
        assertTrue("PDF size should be > 500 bytes", pdfFile.length() > 500L)
        assertTrue("PDF header should start with %PDF", pdfFile.readText().startsWith("%PDF"))
    }
}
