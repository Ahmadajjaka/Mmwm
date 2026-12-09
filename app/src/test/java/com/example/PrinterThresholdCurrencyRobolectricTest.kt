package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.ComprehensiveReportExporter
import com.example.core.notifications.AlertCheckRunner
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.printing.BluetoothPrinterAvailability
import com.example.core.printing.BluetoothPrinterDevice
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.ArabicNumberToWords
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.ProfitAnalyticsRow
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.components.FormattedSalesInvoiceSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.QuickSaleDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockMovementsScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.HomeSummaryUiState
import com.example.ui.viewmodel.InventoryUiState
import com.example.ui.viewmodel.StockMovementsUiState
import com.example.ui.viewmodel.PosCompletionAction
import com.example.ui.viewmodel.PosUiState
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PrinterThresholdCurrencyRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var pdfGenerator: PdfInvoiceGenerator
    private lateinit var printerManager: EscPosPrinterManager
    private lateinit var reportExporter: ComprehensiveReportExporter
    private lateinit var prefsRepo: PreferencesRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        NumberFormatter.resetDisplaySymbols()
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()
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
        pdfGenerator = PdfInvoiceGenerator(context)
        printerManager = EscPosPrinterManager(context, pdfGenerator)
        reportExporter = ComprehensiveReportExporter(context)
        prefsRepo = PreferencesRepository(context)
    }

    @After
    fun teardown() {
        runBlocking {
            runCatching {
                prefsRepo.updateCurrencySymbols("$", "ل.س")
                prefsRepo.updateLowStockThreshold(5.0, false)
            }
        }
        NumberFormatter.resetDisplaySymbols()
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun escPosManager_rendersReceiptAndEscPosBytes_for58And80mm_andHandlesMissingBluetoothSafely() = runTest {
        val invoice = SalesInvoiceEntity(
            id = "inv-1",
            invoiceNumber = 1042,
            customerId = null,
            customerName = "سامي الحلبي",
            saleType = "RETAIL",
            displayCurrency = CurrencyCode.USD.name,
            exchangeRateAtCreation = 13500.0,
            subtotalUsd = 50.0,
            discountUsd = 0.0,
            totalUsd = 50.0,
            paidUsd = 50.0,
            remainingUsd = 0.0,
            totalCostUsd = 30.0,
            totalProfitUsd = 20.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            notes = "تسليم فوري",
            userId = "u1",
            userName = "أحمد",
            createdBy = "u1"
        )
        val items = listOf(
            SalesInvoiceItemEntity(
                id = "item-1",
                invoiceId = "inv-1",
                productId = "p-1",
                productName = "مفك براغي",
                unitName = "قطعة",
                quantity = 2.0,
                unitPriceOriginal = 25.0,
                priceCurrency = CurrencyCode.USD.name,
                unitPriceUsd = 25.0,
                unitCostUsd = 15.0,
                discountUsd = 0.0,
                lineTotalUsd = 50.0,
                lineProfitUsd = 20.0,
                createdBy = "u1"
            )
        )
        val prefs58 = AppPreferences(
            printerType = PrinterConnectionType.BLUETOOTH,
            printerPaperWidth = PaperWidthMm.MM_58,
            printerAddress = "",
            usdCurrencySymbol = "USD",
            localCurrencySymbol = "ر.س"
        )
        val prefs80 = prefs58.copy(printerPaperWidth = PaperWidthMm.MM_80)

        val bmp58 = printerManager.renderReceiptBitmap(invoice, items, prefs58)
        val bmp80 = printerManager.renderReceiptBitmap(invoice, items, prefs80)
        assertEquals(PaperWidthMm.MM_58.pixelWidth, bmp58.width)
        assertEquals(PaperWidthMm.MM_80.pixelWidth, bmp80.width)
        assertTrue(bmp58.height > 100)

        val escBytes58 = printerManager.buildReceiptEscPosBytes(invoice, items, prefs58)
        assertTrue(escBytes58.size > 20)
        // ESC @ (0x1B 0x40) init header
        assertEquals(0x1B.toByte(), escBytes58[0])
        assertEquals(0x40.toByte(), escBytes58[1])

        // Blank BT address or missing runtime permission must fail cleanly without throwing uncaught exceptions
        val res = printerManager.printThermalInvoice(invoice, items, prefs58)
        assertTrue(res.isFailure)
        val testRes = printerManager.printTestPage(prefs58)
        assertTrue(testRes.isFailure)
    }

    @Test
    fun lowStockThreshold_updatesDaoQueries_alertRunner_andDashboardFlagging() = runTest {
        val cat = CategoryEntity(id = "cat-1", name = "عدة", createdBy = "u1")
        db.inventoryDao().insertCategory(cat)
        db.exchangeRateDao().insertRate(
            ExchangeRateEntity(
                dateKey = NumberFormatter.todayDateKey(),
                usdToSypRate = 13500.0,
                createdBy = "u1"
            )
        )
        val adminUser = UserEntity(
            id = "u1",
            name = "المدير",
            role = "ADMIN",
            pinHash = "h",
            pinSalt = "s",
            permissionsJson = "{}"
        )
        db.userDao().insertUser(adminUser)

        val prodAboveDefaultLowBelowCustom = ProductEntity(
            id = "p-drill",
            name = "مثقاب كهربائي",
            sku = "DRILL-1",
            barcode = "629100001",
            categoryId = "cat-1",
            purchasePrice = 20.0,
            wholesalePrice = 28.0,
            retailPrice = 32.0,
            quantity = 8.0,
            minAlertQuantity = 3.0,
            createdBy = "u1"
        )
        val prodHealthy = ProductEntity(
            id = "p-hammer",
            name = "مطرقة فولاذ",
            sku = "HAM-1",
            barcode = "629100002",
            categoryId = "cat-1",
            purchasePrice = 5.0,
            wholesalePrice = 8.0,
            retailPrice = 10.0,
            quantity = 20.0,
            minAlertQuantity = 3.0,
            createdBy = "u1"
        )
        db.inventoryDao().insertProduct(prodAboveDefaultLowBelowCustom)
        db.inventoryDao().insertProduct(prodHealthy)

        // Default per-product mode: qty 8 > minAlert 3 -> 0 low stock items
        val statsDefault = invRepo.observeInventorySummaryStats(13500.0, 0L, false, 5.0).first()
        assertEquals(0, statsDefault.lowStockCount)

        // Enable global threshold = 10.0 -> qty 8 <= 10 -> 1 low stock item flagged automatically
        prefsRepo.updateLowStockThreshold(threshold = 10.0, applyGlobally = true)
        val updatedPrefs = prefsRepo.preferences.first()
        assertEquals(10.0, updatedPrefs.lowStockThreshold, 0.001)
        assertTrue(updatedPrefs.applyGlobalLowStockThreshold)

        val statsGlobal = invRepo.observeInventorySummaryStats(
            13500.0, 0L, updatedPrefs.applyGlobalLowStockThreshold, updatedPrefs.lowStockThreshold
        ).first()
        assertEquals(1, statsGlobal.lowStockCount)

        val previewLow = invRepo.observeLowStockPreview(10, true, 10.0).first()
        assertEquals(listOf("p-drill"), previewLow.map { it.id })

        val pagedLow = invRepo.observeProductsPaged(
            query = "",
            categoryId = null,
            onlyInStock = false,
            stockFilter = "LOW",
            stagnantCutoff = 0L,
            limit = 20,
            useGlobalThreshold = true,
            globalThreshold = 10.0
        ).first()
        assertEquals(listOf("p-drill"), pagedLow.map { it.id })

        // AlertCheckRunner picks up global threshold reorder item and persists notification
        val runner = AlertCheckRunner(
            exchangeRateDao = db.exchangeRateDao(),
            inventoryDao = db.inventoryDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao(),
            preferencesRepository = prefsRepo,
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        val checkSummary = runner.runScheduledChecks(postSystemNotifications = false)
        assertEquals(1, checkSummary.lowStockCount)

        // Batch apply threshold to all products
        val applied = invRepo.applyLowStockThresholdToAllProducts(12.0, "u1", "المدير")
        assertTrue(applied.isSuccess)
        assertEquals(12.0, db.inventoryDao().getProductById("p-hammer")!!.minAlertQuantity, 0.001)

        // Verify StockMovementsScreen flags p-drill visually under global threshold
        composeRule.setContent {
            MamoAccountingTheme {
                StockMovementsScreen(
                    uiState = StockMovementsUiState(
                        lowStockProducts = listOf(prodAboveDefaultLowBelowCustom),
                        lowStockTotalCount = 1,
                        totalProductsCount = 2,
                        categoryNameById = mapOf("cat-1" to "عدة")
                    ),
                    prefs = updatedPrefs,
                    onBack = {},
                    onSearchChange = {},
                    onSelectFilter = {},
                    onOpenInventory = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_movements_low_stock_alert_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("low_stock_row_p-drill")))
        composeRule.onNodeWithTag("low_stock_badge_p-drill", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("low_stock_badge_p-hammer", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun currencySymbols_customizeFormatter_words_pdf_excel_andInvoiceSheet() = runTest {
        prefsRepo.updateCurrencySymbols(usdSymbol = "USD", localSymbol = "ر.س")
        val prefs = prefsRepo.preferences.first()
        assertEquals("USD", prefs.usdCurrencySymbol)
        assertEquals("ر.س", prefs.localCurrencySymbol)

        assertEquals("100 USD", NumberFormatter.formatCurrency(100.0, CurrencyCode.USD, DigitStyle.ENGLISH))
        assertEquals("100.00 USD", NumberFormatter.formatInvoiceCurrency(100.0, CurrencyCode.USD, DigitStyle.ENGLISH))
        assertEquals("500 ر.س", NumberFormatter.formatCurrency(500.0, CurrencyCode.SYP, DigitStyle.ENGLISH))
        assertTrue(NumberFormatter.formatDualCurrency(10.0, 13500.0, DigitStyle.ENGLISH).contains("USD"))
        assertTrue(NumberFormatter.formatDualCurrency(10.0, 13500.0, DigitStyle.ENGLISH).contains("ر.س"))
        assertTrue(ArabicNumberToWords.formatAmountInWords(100.0, CurrencyCode.SYP, customSymbol = "ر.س").contains("ر.س"))

        val saleInvoice = SalesInvoiceEntity(
            id = "inv-curr-1",
            invoiceNumber = 55,
            customerId = null,
            customerName = "طارق",
            saleType = "RETAIL",
            displayCurrency = CurrencyCode.SYP.name,
            exchangeRateAtCreation = 13500.0,
            subtotalUsd = 10.0,
            discountUsd = 0.0,
            totalUsd = 10.0,
            paidUsd = 10.0,
            remainingUsd = 0.0,
            totalCostUsd = 6.0,
            totalProfitUsd = 4.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            notes = null,
            userId = "u1",
            userName = "أحمد",
            createdBy = "u1"
        )
        val saleItems = listOf(
            SalesInvoiceItemEntity(
                id = "si-1",
                invoiceId = "inv-curr-1",
                productId = "p-1",
                productName = "مفتاح إنجليزي",
                unitName = "قطعة",
                quantity = 1.0,
                unitPriceOriginal = 10.0,
                priceCurrency = CurrencyCode.USD.name,
                unitPriceUsd = 10.0,
                unitCostUsd = 6.0,
                discountUsd = 0.0,
                lineTotalUsd = 10.0,
                lineProfitUsd = 4.0,
                createdBy = "u1"
            )
        )
        val salePdf = pdfGenerator.generateSalesInvoicePdf(saleInvoice, saleItems, prefs)
        assertTrue(salePdf.exists() && salePdf.length() > 1000L)

        val purchasePdf = pdfGenerator.generatePurchaseInvoicePdf(
            PurchaseInvoiceEntity(
                id = "pi-1",
                invoiceNumber = 12,
                supplierId = null,
                supplierName = "مورد الشرق",
                displayCurrency = "USD",
                exchangeRateAtCreation = 13500.0,
                subtotalUsd = 40.0,
                discountUsd = 0.0,
                totalUsd = 40.0,
                paidUsd = 40.0,
                remainingUsd = 0.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                notes = null,
                userId = "u1",
                userName = "أحمد",
                createdBy = "u1"
            ),
            listOf(
                PurchaseInvoiceItemEntity(
                    id = "pii-1",
                    invoiceId = "pi-1",
                    productId = "p-1",
                    productName = "مفتاح",
                    unitName = "قطعة",
                    quantity = 4.0,
                    unitCostOriginal = 10.0,
                    costCurrency = CurrencyCode.USD.name,
                    unitCostUsd = 10.0,
                    lineTotalUsd = 40.0,
                    createdBy = "u1"
                )
            ),
            prefs
        )
        assertTrue(purchasePdf.exists() && purchasePdf.length() > 500L)

        val debtPdf = pdfGenerator.generateDebtStatementPdf(
            partyName = "طارق",
            isCustomer = true,
            balanceUsd = 25.0,
            debts = listOf(
                DebtEntity(
                    id = "d-1",
                    partyType = "CUSTOMER",
                    partyId = "c-1",
                    partyName = "طارق",
                    invoiceId = "inv-curr-1",
                    originalAmountUsd = 25.0,
                    remainingAmountUsd = 25.0,
                    exchangeRateAtCreation = 13500.0,
                    createdBy = "u1"
                )
            ),
            rate = 13500.0,
            prefs = prefs
        )
        assertTrue(debtPdf.exists() && debtPdf.length() > 500L)

        val profitPdf = pdfGenerator.generateProfitReportPdf(
            title = "الأرباح",
            rows = listOf(ProfitAnalyticsRow("k", "مفتاح", "2 صنف", 2.0, 20.0, 12.0, 8.0, 40.0)),
            rate = 13500.0,
            prefs = prefs
        )
        assertTrue(profitPdf.exists() && profitPdf.length() > 500L)

        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(ReportPeriodMode.MONTHLY, 2026, 11)
        val report = ComprehensiveFinancialEngine.buildReport(
            dataset = FinancialDatasetInput(
                products = emptyList(),
                categories = emptyList(),
                salesInvoices = listOf(saleInvoice),
                salesItems = saleItems,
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
                currentExchangeRate = 13500.0,
                usdCurrencySymbol = prefs.usdCurrencySymbol,
                localCurrencySymbol = prefs.localCurrencySymbol
            ),
            window = window,
            formulaMode = ProfitFormulaMode.MARKUP_ON_COST
        )
        val reportPdf = reportExporter.generateComprehensiveReportPdf(
            report = report,
            stocktakeRows = emptyList(),
            prefs = prefs,
            showProfits = true,
            showCosts = true
        )
        assertTrue(reportPdf.exists() && reportPdf.length() > 1000L)

        val xlsxBytes = ByteArrayOutputStream()
        reportExporter.exportComprehensiveWorkbookXlsx(
            outputStream = xlsxBytes,
            report = report,
            stocktakeRows = emptyList(),
            showProfits = true,
            showCosts = true,
            prefs = prefs
        )
        var sharedStringsXml = ""
        ZipInputStream(xlsxBytes.toByteArray().inputStream()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "xl/sharedStrings.xml") {
                    sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
            }
        }
        assertTrue(sharedStringsXml.contains("القيمة (USD)"))
        assertTrue(sharedStringsXml.contains("القيمة (ر.س)"))

        // UI renders custom currency labels inside FormattedSalesInvoiceSheet
        composeRule.setContent {
            MamoAccountingTheme {
                FormattedSalesInvoiceSheet(
                    invoice = saleInvoice,
                    items = saleItems,
                    prefs = prefs
                )
            }
        }
        composeRule.onNodeWithText("ر.س").assertIsDisplayed()
        composeRule.onNodeWithText("USD").assertIsDisplayed()
    }

    @Test
    fun settingsUi_updatesCurrency_lowStockThreshold_andBluetoothSelection() {
        var savedThreshold: Triple<Double, Boolean, Boolean>? = null
        var savedCurrency: Pair<String, String>? = null
        var selectedBt: BluetoothPrinterDevice? = null

        val pairedMock = listOf(
            BluetoothPrinterDevice(
                name = "Xprinter-58H",
                address = "00:11:22:33:44:55",
                isBonded = true,
                isLikelyPrinter = true
            )
        )

        composeRule.setContent {
            MamoAccountingTheme {
                SettingsScreen(
                    prefs = AppPreferences(),
                    firebaseUser = null,
                    onBack = {},
                    onThemeChange = {},
                    onDigitStyleChange = {},
                    onProfitModeChange = {},
                    onSaveStoreProfile = { _, _, _, _, _ -> },
                    onSavePrinter = { _, _, _, _ -> },
                    onTestPrinter = {},
                    onLinkGoogle = {},
                    onUpdateAdminPin = { _, _ -> },
                    pairedPrinters = pairedMock,
                    bluetoothAvailability = BluetoothPrinterAvailability.READY,
                    onSelectBluetoothPrinter = { dev, _ -> selectedBt = dev },
                    onSaveLowStockThreshold = { t, g, all -> savedThreshold = Triple(t, g, all) },
                    onSaveCurrencySymbols = { u, l -> savedCurrency = u to l }
                )
            }
        }

        // Customize currency symbols & save
        composeRule.onNodeWithTag("settings_usd_symbol_input").performScrollTo().performTextReplacement("USD")
        composeRule.onNodeWithTag("settings_local_symbol_input").performScrollTo().performTextReplacement("د.ع")
        composeRule.onNodeWithTag("settings_currency_save_btn").performScrollTo().performClick()
        assertEquals("USD" to "د.ع", savedCurrency)

        // Set global low-stock threshold & save
        composeRule.onNodeWithTag("settings_low_stock_threshold_input").performScrollTo().performTextReplacement("15")
        composeRule.onNodeWithTag("settings_low_stock_global_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_low_stock_save_btn").performScrollTo().performClick()
        assertEquals(Triple(15.0, true, false), savedThreshold)

        // Pick paired Bluetooth printer
        composeRule.onNodeWithTag("settings_bt_device_0").performScrollTo().performClick()
        assertEquals("00:11:22:33:44:55", selectedBt?.address)
    }

    @Test
    fun quickSale_thermalPrintButton_submitsSaveAndPrintAction() {
        var submittedAction: PosCompletionAction? = null
        val tool = ProductEntity(
            id = "p-tape",
            name = "لاصق كهرباء",
            sku = "TAPE-1",
            barcode = "111222",
            categoryId = "c1",
            purchasePrice = 1.0,
            wholesalePrice = 1.5,
            retailPrice = 2.0,
            quantity = 12.0,
            minAlertQuantity = 3.0,
            createdBy = "u1"
        )
        val cat = CategoryEntity(id = "c1", name = "كهرباء", createdBy = "u1")

        composeRule.setContent {
            MamoAccountingTheme {
                QuickSaleDialog(
                    uiState = PosUiState(
                        categories = listOf(cat),
                        quickSaleTools = listOf(tool),
                        inStockTotalCount = 1,
                        inStockCategoryCounts = mapOf("c1" to 1)
                    ),
                    prefs = AppPreferences(digitStyle = DigitStyle.ENGLISH),
                    isSubmitting = false,
                    onDismiss = {},
                    onOpenFullPos = {},
                    onSubmitCartSale = { _, _, _, _, _, _, _, _, _, _, _, action, _ ->
                        submittedAction = action
                    }
                )
            }
        }

        composeRule.onNodeWithTag("quick_sale_tool_p-tape").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick_sale_thermal_print_btn").performClick()
        assertEquals(PosCompletionAction.SAVE_AND_PRINT, submittedAction)
    }

    @Test
    fun inventoryScreen_lowStockThresholdDialog_savesConfiguration() {
        var invThresholdResult: Triple<Double, Boolean, Boolean>? = null
        val session = ActiveSession(
            user = UserEntity(
                id = "u1",
                name = "المدير",
                role = "ADMIN",
                pinHash = "h",
                pinSalt = "s",
                permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions()
        )
        composeRule.setContent {
            MamoAccountingTheme {
                InventoryScreen(
                    uiState = InventoryUiState(totalProductsCount = 0),
                    session = session,
                    prefs = AppPreferences(),
                    repricePreview = emptyList(),
                    onSearchChange = {},
                    onSelectCategory = {},
                    onSelectStatus = {},
                    onSaveProduct = { _, _ -> },
                    onSaveMultiProducts = {},
                    onImportCsv = {},
                    onDeleteProduct = {},
                    onAddCategory = {},
                    onPreviewReprice = { _, _ -> },
                    onApplyReprice = { _, _ -> },
                    onRecordStocktake = { _, _, _ -> },
                    observeMovements = { emptyFlow() },
                    onUpdateLowStockThreshold = { t, g, all -> invThresholdResult = Triple(t, g, all) }
                )
            }
        }
        composeRule.onNodeWithTag("inventory_actions_row")
            .performScrollToNode(hasTestTag("inventory_low_stock_settings_btn"))
        composeRule.onNodeWithTag("inventory_actions_row")
            .performScrollToNode(hasTestTag("inventory_low_stock_settings_btn"))
        composeRule.onNodeWithTag("inventory_low_stock_settings_btn").performClick()
        composeRule.onNodeWithTag("inventory_threshold_input").performTextReplacement("9")
        composeRule.onNodeWithTag("inventory_threshold_global_switch").performClick()
        composeRule.onNodeWithTag("inventory_threshold_save_btn").performClick()
        assertEquals(Triple(9.0, true, false), invThresholdResult)
    }
}
