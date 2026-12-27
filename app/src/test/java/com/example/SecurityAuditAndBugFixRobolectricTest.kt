package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.ComprehensiveReportExporter
import com.example.core.export.CsvExcelHandler
import com.example.core.export.SpreadsheetEngine
import com.example.core.notifications.AlertCheckRunner
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.backup.BackupManager
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonRestoreMode
import com.example.data.backup.SqliteHealthChecker
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.BulkImportField
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.ProfitAnalyticsRow
import com.example.domain.model.RawSpreadsheetTable
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.WorkerPermissions
import com.example.ui.viewmodel.BulkImportViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.InventoryViewModel
import com.example.ui.viewmodel.InvoicesAndFinanceViewModel
import com.example.ui.viewmodel.JsonPortabilityViewModel
import com.example.ui.viewmodel.PosViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SecurityAuditAndBugFixRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var backupManager: BackupManager
    private lateinit var portabilityManager: JsonDatabasePortabilityManager
    private lateinit var csvHandler: CsvExcelHandler
    private lateinit var pdfGenerator: PdfInvoiceGenerator
    private lateinit var printerManager: EscPosPrinterManager
    private lateinit var healthChecker: SqliteHealthChecker
    private lateinit var alertCheckRunner: AlertCheckRunner
    private lateinit var reportExporter: ComprehensiveReportExporter

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        NumberFormatter.resetDisplaySymbols()

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        prefsRepo = PreferencesRepository(context)
        runBlocking {
            prefsRepo.setFirebaseCloudEnabled(false)
            prefsRepo.clearDriveLink(clearPassphrase = true)
            prefsRepo.clearBackupDedupSignatures()
        }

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
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo)
        portabilityManager = JsonDatabasePortabilityManager(
            context = context,
            db = db,
            userDao = db.userDao(),
            systemDao = db.systemDao(),
            exchangeRateDao = db.exchangeRateDao(),
            inventoryDao = db.inventoryDao(),
            partyDao = db.partyDao(),
            invoiceDao = db.invoiceDao(),
            financeDao = db.financeDao(),
            comprehensiveDao = db.comprehensiveAccountingDao(),
            backupManager = backupManager
        )
        csvHandler = CsvExcelHandler(context)
        pdfGenerator = PdfInvoiceGenerator(context)
        printerManager = EscPosPrinterManager(context, pdfGenerator)
        healthChecker = SqliteHealthChecker(context, db, db.systemDao())
        alertCheckRunner = AlertCheckRunner(
            exchangeRateDao = db.exchangeRateDao(),
            inventoryDao = db.inventoryDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao(),
            preferencesRepository = prefsRepo,
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        reportExporter = ComprehensiveReportExporter(context)
    }

    @After
    fun teardown() {
        runCatching { if (db.isOpen) db.close() }
        context.deleteDatabase(MamoDatabase.DB_NAME)
        backupManager.backupDirectory().deleteRecursively()
        File(context.cacheDir, "exports").deleteRecursively()
        File(context.cacheDir, "json_exports").deleteRecursively()
        File(context.filesDir, "security_captures").deleteRecursively()
        context.cacheDir.listFiles { f ->
            f.name.startsWith("inspect_gz_") || f.name.startsWith("stage_") || f.name.startsWith("bomb_")
        }?.forEach { it.delete() }
    }

    private suspend fun setupAdminAndSeedProduct(): String {
        val admin = authRepo.setupSingleAdmin(
            adminName = "مدير الاختبار",
            pin = "1234",
            initialExchangeRate = 13500.0,
            biometricEnabled = false,
            firebaseUser = null
        ).getOrThrow()

        db.exchangeRateDao().insertRate(
            ExchangeRateEntity(
                dateKey = NumberFormatter.todayDateKey(),
                usdToSypRate = 13500.0,
                createdBy = admin.id
            )
        )
        val cat = CategoryEntity(id = "cat-sec", name = "قسم الاختبار", createdBy = admin.id)
        db.inventoryDao().insertCategory(cat)
        val prod = ProductEntity(
            id = "prod-sec-1",
            name = "مفتاح ربط",
            sku = "SKU-SEC-1",
            internalCode = "MM-SEC-001",
            categoryId = cat.id,
            purchasePrice = 5.0,
            wholesalePrice = 7.0,
            retailPrice = 9.0,
            quantity = 20.0,
            createdBy = admin.id
        )
        db.inventoryDao().insertProduct(prod)
        return admin.id
    }

    private fun clearFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun `FileProvider exposes json_exports cache directory without IllegalArgumentException`() {
        val dir = File(context.cacheDir, "json_exports").apply { mkdirs() }
        val file = File(dir, "MAMO_FULL_DATA_test.json.gz").apply {
            writeBytes(byteArrayOf(0x1F, 0x8B.toByte(), 0x08))
        }

        clearFileProviderCache()
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            assertNotNull(uri)
            assertTrue(uri.toString().contains("json_exports"))
        } finally {
            clearFileProviderCache()
        }
    }

    @Test
    fun `backup and json gzip decompression reject oversized bombs and clean temporary files`() = runBlocking<Unit> {
        setupAdminAndSeedProduct()

        // 1. Oversized .db.gz bomb (> 128 MB uncompressed)
        val bombDbGz = File(backupManager.backupDirectory(), "bomb_test.db.gz").apply {
            parentFile?.mkdirs()
        }
        val oneMbZero = ByteArray(1024 * 1024)
        GZIPOutputStream(bombDbGz.outputStream().buffered()).use { gz ->
            repeat(130) { gz.write(oneMbZero) }
        }

        val dbInspect = backupManager.inspectLocalFile(bombDbGz)
        assertTrue(dbInspect.isFailure)
        val leftoverInspectTemps = context.cacheDir.listFiles { f -> f.name.startsWith("inspect_gz_") }.orEmpty()
        assertTrue(leftoverInspectTemps.isEmpty())

        // 2. Oversized JSON gzip bomb (> 64 MB uncompressed)
        val bombJsonGz = File(context.cacheDir, "bomb_json_test.json.gz")
        GZIPOutputStream(bombJsonGz.outputStream().buffered()).use { gz ->
            repeat(66) { gz.write(oneMbZero) }
        }
        val jsonInspect = portabilityManager.inspectJsonUri(Uri.fromFile(bombJsonGz))
        assertTrue(jsonInspect.isFailure)

        // 3. Normal createLocalBackup cleans up any stage_*.db temporary files
        val backupRes = backupManager.createLocalBackup()
        assertTrue(backupRes.isSuccess)
        val leftoverStage = context.cacheDir.listFiles { f -> f.name.startsWith("stage_") }.orEmpty()
        assertTrue(leftoverStage.isEmpty())
    }

    @Test
    fun `restore resets backup dedup signatures so immediate subsequent backup is not skipped`() = runBlocking<Unit> {
        setupAdminAndSeedProduct()

        // Initial local backup sets dedup signature
        val first = backupManager.createLocalBackup().getOrThrow()
        assertEquals("SUCCESS", first.status)
        assertTrue(prefsRepo.preferences.first().lastLocalBackupSignature.isNotBlank())

        // Unchanged backup skips with STATUS_SKIPPED_UNCHANGED
        val skipped = backupManager.createLocalBackup().getOrThrow()
        assertEquals(BackupManager.STATUS_SKIPPED_UNCHANGED, skipped.status)

        // JSON import clears dedup signatures
        val bundle = portabilityManager.parseAndValidateJson(
            portabilityManager.exportFullDatabaseJsonString()
        )
        portabilityManager.importDatabaseJson(bundle, JsonRestoreMode.FULL_REPLACE).getOrThrow()
        assertEquals("", prefsRepo.preferences.first().lastLocalBackupSignature)

        // Next local backup after restore runs as SUCCESS instead of skipping
        val afterImport = backupManager.createLocalBackup().getOrThrow()
        assertEquals("SUCCESS", afterImport.status)

        // Local file restore also clears dedup signatures
        backupManager.restoreFromLocalFile(File(first.filePathOrUri)).getOrThrow()
        assertEquals("", prefsRepo.preferences.first().lastLocalBackupSignature)
    }

    @Test
    fun `wifi thermal printer host and port parser validates ports and rejects malformed inputs`() {
        assertEquals("192.168.1.50" to 9100, printerManager.parseWifiHostAndPort("192.168.1.50"))
        assertEquals("192.168.1.50" to 9101, printerManager.parseWifiHostAndPort("192.168.1.50:9101"))

        val invalidAddresses = listOf(
            "",
            "   ",
            "192.168.1.1 9100",
            "192.168.1. 1:9100",
            "192.168.1.50:0",
            "192.168.1.50:70000",
            "192.168.1.50:abc",
            ":9100"
        )
        invalidAddresses.forEach { bad ->
            val failed = runCatching { printerManager.parseWifiHostAndPort(bad) }.isFailure
            assertTrue("Expected failure for '$bad'", failed)
        }
    }

    @Test
    fun `csv export neutralizes formula injection while preserving valid negative numbers and rejecting NaN`() = runBlocking<Unit> {
        // 1. Formula injection neutralization via SpreadsheetEngine.writeCsv
        val baos = ByteArrayOutputStream()
        SpreadsheetEngine.writeCsv(
            outputStream = baos,
            headers = listOf("Name", "Formula", "Negative"),
            rows = listOf(
                listOf("=CMD|'/C calc'!A0", "+1+1", "-2.5"),
                listOf("@SUM(1,1)", "-EXEC()", "\t=IMPORTXML")
            )
        )
        val csvText = baos.toString(Charsets.UTF_8.name())
        assertTrue(csvText.contains("\"'=CMD|'/C calc'!A0\""))
        assertTrue(csvText.contains("\"'+1+1\""))
        assertTrue(csvText.contains("\"-2.5\""))
        assertTrue(csvText.contains("\"'@SUM(1,1)\""))
        assertTrue(csvText.contains("\"'-EXEC()\""))
        assertTrue(csvText.contains("\"'\t=IMPORTXML\""))

        // 2. NaN / Infinity rejection in numeric parsers
        assertNull(SpreadsheetEngine.parseNumberOrNull("NaN"))
        assertNull(SpreadsheetEngine.parseNumberOrNull("Infinity"))
        assertNull(SpreadsheetEngine.parseNumberOrNull("-Infinity"))
        assertEquals(-42.5, SpreadsheetEngine.parseNumberOrNull("-42.5")!!, 0.0001)

        // 3. CsvExcelHandler rejects NaN / Infinity in product CSV fields and falls back safely
        val cat = CategoryEntity(id = "cat-csv", name = "عام", createdBy = "u1")
        val csvFile = File(context.cacheDir, "nan_products.csv").apply {
            writeText(
                "name,sku,barcode,categoryName,retailUnit,wholesaleUnit,unitsPerWholesale,purchasePrice,purchaseCurrency,wholesalePrice,wholesaleCurrency,retailPrice,retailCurrency,quantity,minAlert\n" +
                    "صنف سليم,SKU-N1,,عام,قطعة,كرتونة,Infinity,NaN,USD,Infinity,USD,NaN,USD,Infinity,-Infinity\n",
                Charsets.UTF_8
            )
        }
        val parsed = csvHandler.parseProductsCsv(Uri.fromFile(csvFile), listOf(cat), "u1").getOrThrow()
        assertEquals(1, parsed.size)
        val row = parsed.first()
        assertTrue(row.unitsPerWholesale.isFinite() && row.unitsPerWholesale == 1.0)
        assertTrue(row.purchasePrice.isFinite() && row.purchasePrice == 0.0)
        assertTrue(row.wholesalePrice.isFinite() && row.wholesalePrice == 0.0)
        assertTrue(row.retailPrice.isFinite() && row.retailPrice == 0.0)
        assertTrue(row.quantity.isFinite() && row.quantity == 0.0)
        assertTrue(row.minAlertQuantity.isFinite() && row.minAlertQuantity == 5.0)
        csvFile.delete()
    }

    @Test
    fun `repositories reject NaN, Infinity, and invalid negative financial inputs`() = runBlocking<Unit> {
        val adminId = setupAdminAndSeedProduct()

        assertTrue(invRepo.saveDailyExchangeRate(Double.NaN, null, adminId, "Admin").isFailure)
        assertTrue(invRepo.saveDailyExchangeRate(Double.POSITIVE_INFINITY, null, adminId, "Admin").isFailure)
        assertTrue(invRepo.saveDailyExchangeRate(0.0, null, adminId, "Admin").isFailure)

        val badProduct = ProductEntity(
            name = "صنف غير صالح",
            sku = "SKU-BAD",
            categoryId = "cat-sec",
            purchasePrice = Double.NaN,
            wholesalePrice = 5.0,
            retailPrice = 8.0,
            quantity = 1.0,
            createdBy = adminId
        )
        assertTrue(invRepo.saveProduct(badProduct, adminId, "Admin", isNew = true).isFailure)

        val negPriceProduct = badProduct.copy(purchasePrice = 5.0, retailPrice = -2.0)
        assertTrue(invRepo.saveProduct(negPriceProduct, adminId, "Admin", isNew = true).isFailure)

        assertTrue(txRepo.addExpense("إيجار", Double.NaN, CurrencyCode.USD, false, null, null, adminId, "Admin").isFailure)
        assertTrue(txRepo.addOwnerWithdrawal(Double.POSITIVE_INFINITY, CurrencyCode.USD, null, adminId, "Admin").isFailure)

        val prod = db.inventoryDao().getProductsOnce().first()
        val cart = listOf(
            SaleCartItem(
                productId = prod.id,
                productName = prod.name,
                sku = prod.sku,
                unitName = "قطعة",
                quantity = 1.0,
                availableQuantity = prod.quantity,
                unitPrice = 9.0,
                priceCurrency = CurrencyCode.USD,
                costPriceInUsd = 5.0,
                costPriceOriginal = 5.0,
                costCurrency = CurrencyCode.USD,
                isWholesale = false
            )
        )
        assertTrue(
            txRepo.completeSale(
                cartItems = cart,
                customerId = null,
                customerName = "زبون",
                salePriceMode = SalePriceMode.RETAIL,
                displayCurrency = CurrencyCode.USD,
                paymentMethod = PaymentMethodType.CASH,
                paidAmountInDisplayCurrency = Double.NaN,
                invoiceDiscountInDisplayCurrency = 0.0,
                notes = null,
                userId = adminId,
                userName = "Admin"
            ).isFailure
        )
        assertTrue(
            txRepo.completeSale(
                cartItems = cart,
                customerId = null,
                customerName = "زبون",
                salePriceMode = SalePriceMode.RETAIL,
                displayCurrency = CurrencyCode.USD,
                paymentMethod = PaymentMethodType.CASH,
                paidAmountInDisplayCurrency = 9.0,
                invoiceDiscountInDisplayCurrency = -5.0,
                notes = null,
                userId = adminId,
                userName = "Admin"
            ).isFailure
        )
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun `restricted worker is blocked from privileged ViewModel operations and exportReportPdf enforces permissions`() = runBlocking<Unit> {
        setupAdminAndSeedProduct()
        val restrictedWorker = authRepo.createWorker(
            name = "عامل محدود",
            pin = "5678",
            permissions = WorkerPermissions(
                canCreateSale = true,
                canViewCostPrice = false,
                canViewProfits = false,
                canEditPrices = false,
                canCancelInvoice = false,
                canViewReports = false
            )
        ).getOrThrow()

        authRepo.loginWithPin(restrictedWorker.id, "5678").getOrThrow()

        val rollupEngine = com.example.data.local.DailySummaryRollupEngine(
            database = db,
            invoiceDao = db.invoiceDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao()
        )
        val dashboardVm = DashboardViewModel(
            context = context,
            inventoryRepository = invRepo,
            transactionRepository = txRepo,
            authRepository = authRepo,
            preferencesRepository = prefsRepo,
            sqliteHealthChecker = healthChecker,
            backupManager = backupManager,
            pdfGenerator = pdfGenerator,
            csvHandler = csvHandler,
            systemDao = db.systemDao(),
            dailySummaryRollupEngine = rollupEngine
        )
        val portabilityVm = JsonPortabilityViewModel(context, portabilityManager, authRepo)
        val bulkImportVm = BulkImportViewModel(context, invRepo, authRepo, backupManager, prefsRepo)
        val inventoryVm = InventoryViewModel(invRepo, txRepo, authRepo, prefsRepo, csvHandler, pdfGenerator, printerManager)
        val financeVm = InvoicesAndFinanceViewModel(txRepo, invRepo, authRepo, prefsRepo, pdfGenerator, printerManager, alertCheckRunner, reportExporter)
        val posVm = PosViewModel(invRepo, txRepo, authRepo, prefsRepo, printerManager, pdfGenerator)

        // Dashboard privileged actions denied
        dashboardVm.runLocalBackup()
        assertTrue(dashboardVm.statusMessage.value.orEmpty().contains("المدير"))
        dashboardVm.clearMessage()

        var wiped = false
        dashboardVm.wipeAllDataFromDevice { wiped = true }
        assertFalse(wiped)
        assertTrue(dashboardVm.statusMessage.value.orEmpty().contains("المدير"))

        val pdfBlocked = runCatching {
            dashboardVm.exportReportPdf("تقرير", listOf(ProfitAnalyticsRow("p1", "صنف", "", 1.0, 9.0, 5.0, 4.0, 44.0)))
        }.exceptionOrNull()
        assertTrue(pdfBlocked is SecurityException)

        // JSON Portability denied for non-admin
        portabilityVm.shareDatabaseJson()
        assertTrue(portabilityVm.statusMessage.value.orEmpty().contains("المدير"))
        assertNull(portabilityVm.shareableFile.value)

        // Bulk import denied without canEditPrices
        bulkImportVm.loadSpreadsheetTableForPreview(
            RawSpreadsheetTable(fileName = "test.csv", format = "CSV", headers = listOf("الاسم"), rows = listOf(listOf("صنف")))
        )
        assertTrue(bulkImportVm.uiState.value.statusMessage.orEmpty().contains("المدير"))
        assertNull(bulkImportVm.uiState.value.rawTable)

        // Inventory edit & global threshold denied
        val prod = db.inventoryDao().getProductsOnce().first()
        inventoryVm.saveProduct(prod.copy(retailPrice = 999.0), isNew = false)
        assertTrue(inventoryVm.statusMessage.value.orEmpty().contains("المدير"))
        inventoryVm.clearMessage()
        inventoryVm.updateLowStockThreshold(25.0, applyGlobally = true)
        assertTrue(inventoryVm.statusMessage.value.orEmpty().contains("المدير"))
        assertEquals(9.0, db.inventoryDao().getProductsOnce().first().retailPrice, 0.001)

        // Finance & settings denied
        financeVm.updateStoreProfile("اختراق", "", "", "", "")
        assertTrue(financeVm.statusMessage.value.orEmpty().contains("المدير"))
        financeVm.clearMessage()
        financeVm.addCapital("IN", 500.0, CurrencyCode.USD, "test")
        assertTrue(financeVm.statusMessage.value.orEmpty().contains("المدير"))
        financeVm.clearMessage()
        financeVm.closeCashRegister(10.0, 0.0, null)
        assertTrue(financeVm.statusMessage.value.orEmpty().contains("المدير"))

        // POS manual price override denied when canEditPrices == false
        posVm.addProductToCart(prod)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        posVm.updateItemPriceAndDiscount(prod.id, newPrice = 1.0, newDiscount = 0.0)
        assertTrue(posVm.statusMessage.value.orEmpty().contains("المدير"))
        assertEquals(9.0, posVm.uiState.first { it.cart.isNotEmpty() }.cart.first().unitPrice, 0.001)

        // Switch back to Admin, customize store preferences, verify exportReportPdf works with live prefs
        val adminUser = db.userDao().getAdminUser()!!
        authRepo.loginWithPin(adminUser.id, "1234").getOrThrow()
        prefsRepo.updateStoreProfile("متجر المامو المعتمد", "فرع الاختبار", "0999999", "دمشق", "تذييل اختباري")
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val generatedPdf = dashboardVm.exportReportPdf(
            "تقرير الأرباح",
            listOf(ProfitAnalyticsRow("p1", "مفتاح ربط", "قسم", 2.0, 18.0, 10.0, 8.0, 44.4))
        )
        assertTrue(generatedPdf.exists() && generatedPdf.length() > 0L)
        generatedPdf.delete()
    }

    @Test
    fun `loginWithPin triggers security photo capture only on 3rd failed attempt and attaches path to audit and notifications`() = runBlocking<Unit> {
        val adminId = setupAdminAndSeedProduct()
        val capDir = File(context.filesDir, "security_captures").apply { mkdirs() }
        val mockPhoto = File(capDir, "pin_alert_test.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        }

        var captureInvokeCount = 0
        val captureCallback: suspend () -> String? = {
            captureInvokeCount++
            mockPhoto.absolutePath
        }

        // Attempts 1 and 2 must NOT trigger front-camera capture
        assertTrue(authRepo.loginWithPin(adminId, "0000", captureCallback).isFailure)
        assertEquals(0, captureInvokeCount)
        assertTrue(authRepo.loginWithPin(adminId, "1111", captureCallback).isFailure)
        assertEquals(0, captureInvokeCount)

        // Attempt 3 triggers capture and attaches path to CRITICAL audit log & SECURITY_ALERT notification
        assertTrue(authRepo.loginWithPin(adminId, "2222", captureCallback).isFailure)
        assertEquals(1, captureInvokeCount)

        val logs = db.systemDao().observeAuditLogs().first()
        val alertLog = logs.firstOrNull { it.actionType == "FAILED_PIN_LOGIN" && it.isUnusual }
        assertNotNull(alertLog)
        assertEquals("CRITICAL", alertLog?.severity)
        assertEquals(mockPhoto.absolutePath, alertLog?.attachmentPath)

        val notifications = db.systemDao().observeNotifications().first()
        val secNotif = notifications.firstOrNull { it.type == "SECURITY_ALERT" }
        assertNotNull(secNotif)
        assertEquals(mockPhoto.absolutePath, secNotif?.attachmentPath)

        // Successful PIN resets consecutive failure counter
        assertTrue(authRepo.loginWithPin(adminId, "1234", captureCallback).isSuccess)
        assertTrue(authRepo.loginWithPin(adminId, "9999", captureCallback).isFailure)
        assertEquals(1, captureInvokeCount)
    }
}
