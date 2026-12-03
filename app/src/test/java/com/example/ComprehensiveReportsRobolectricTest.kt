package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.ComprehensiveReportExporter
import com.example.data.backup.BackupManager
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonRestoreMode
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.StocktakeLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.KpiMetricKey
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.StocktakeDraftRow
import com.example.ui.screens.reports.ExecutiveKpiDashboardSection
import com.example.ui.screens.reports.OfficialArchivedReportViewerDialog
import com.example.ui.theme.MamoAccountingTheme
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ComprehensiveReportsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var backupManager: BackupManager
    private lateinit var jsonPortability: JsonDatabasePortabilityManager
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
        txRepo = TransactionRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            invoiceDao = db.invoiceDao(),
            partyDao = db.partyDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            comprehensiveDao = db.comprehensiveAccountingDao()
        )
        prefsRepo = PreferencesRepository(context)
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo)
        jsonPortability = JsonDatabasePortabilityManager(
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
        exporter = ComprehensiveReportExporter(context)
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    private suspend fun seedAccountingScenario(): Triple<com.example.data.local.entity.UserEntity, com.example.data.local.entity.SalesInvoiceEntity, com.example.data.local.entity.PurchaseInvoiceEntity> {
        val admin = authRepo.setupSingleAdmin("أحمد نوار المامو", "1234", 13500.0, false, null).getOrThrow()
        val cats = db.inventoryDao().getCategoriesOnce()
        val catEle = cats.first()

        // Opening Capital $1,000
        txRepo.addCapitalEntry(
            entryType = "ADDITION",
            amount = 1000.0,
            currency = CurrencyCode.USD,
            note = "رأس مال افتتاحي",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val prodA = ProductEntity(
            id = "prod-cable-1",
            name = "كبل كهرباء نحاس 4مم",
            sku = "ELE-C4",
            barcode = "629100001",
            categoryId = catEle.id,
            retailUnit = "متر",
            wholesaleUnit = "لفة",
            unitsPerWholesale = 100.0,
            purchasePrice = 10.0,
            purchaseCurrency = "USD",
            wholesalePrice = 14.0,
            wholesaleCurrency = "USD",
            retailPrice = 16.0,
            retailCurrency = "USD",
            quantity = 20.0,
            minAlertQuantity = 5.0,
            createdBy = admin.id
        )
        val prodB = ProductEntity(
            id = "prod-switch-2",
            name = "قاطع حراري 63 أمبير",
            sku = "ELE-SW63",
            barcode = "629100002",
            categoryId = catEle.id,
            retailUnit = "قطعة",
            wholesaleUnit = "كرتون",
            unitsPerWholesale = 12.0,
            purchasePrice = 5.0,
            purchaseCurrency = "USD",
            wholesalePrice = 7.5,
            wholesaleCurrency = "USD",
            retailPrice = 9.0,
            retailCurrency = "USD",
            quantity = 3.0,
            minAlertQuantity = 5.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(prodA, admin.id, admin.name, isNew = true).getOrThrow()
        invRepo.saveProduct(prodB, admin.id, admin.name, isNew = true).getOrThrow()

        // Purchase 20 more units of prodA @ $12 -> WAC = (20*10 + 20*12)/40 = $11.00, qty = 40
        // Paid $100 cash, $140 credit
        val sup = txRepo.saveSupplier("شركة النور للتوريد", "099111222", "حلب", admin.id).getOrThrow()
        val pur = txRepo.completePurchase(
            lines = listOf(PurchaseLineInput(prodA.id, 20.0, 12.0, CurrencyCode.USD)),
            supplierId = sup.id,
            supplierName = sup.name,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.PARTIAL,
            paidAmountInDisplayCurrency = 100.0,
            discountInDisplayCurrency = 0.0,
            notes = "توريد كبلات",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // Sale: 10 units of prodA @ $16 = $160 (Cost = 10 * $11 = $110 -> Gross Profit = $50)
        // Partial payment: $100 cash, $60 customer debt
        val cust = txRepo.saveCustomer("ورشة الفرات", "0933888999", "حلب - الميسر", 500.0, admin.id).getOrThrow()
        val (sale, _) = txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prodA.id,
                    productName = prodA.name,
                    sku = prodA.sku,
                    unitName = prodA.retailUnit,
                    quantity = 10.0,
                    availableQuantity = 40.0,
                    unitPrice = 16.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 11.0,
                    costPriceOriginal = 11.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = cust.id,
            customerName = cust.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.PARTIAL,
            paidAmountInDisplayCurrency = 100.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = "فاتورة بيع رقم 1",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // Operating Expense: $15 (reduces Net Profit & Cash)
        txRepo.addExpense(
            category = "كهرباء وماء",
            amount = 15.0,
            currency = CurrencyCode.USD,
            isOperatingLoss = false,
            receiptUri = null,
            note = "فاتورة كهرباء شهرية",
            userId = admin.id,
            userName = admin.name,
            paymentMethod = "CASH",
            attachmentName = "receipt_elec.jpg"
        ).getOrThrow()

        // Owner Withdrawal: $25 (reduces Cash & Equity, MUST NOT reduce Net Profit!)
        txRepo.addOwnerWithdrawal(
            amount = 25.0,
            currency = CurrencyCode.USD,
            note = "سحب شخصي للمنزل",
            userId = admin.id,
            userName = admin.name,
            paymentMethod = "CASH"
        ).getOrThrow()

        // Other Asset: $200 shop shelves
        txRepo.addOtherAsset(
            name = "رفوف عرض حديد",
            assetType = "EQUIPMENT",
            amount = 200.0,
            currency = CurrencyCode.USD,
            note = "تجهيزات مستودع",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        return Triple(admin, sale, pur)
    }

    private suspend fun loadDatasetFromDb(): FinancialDatasetInput = FinancialDatasetInput(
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
        currentExchangeRate = 13500.0
    )

    @Test
    fun `comprehensive financial engine computes WAC profit, excludes owner withdrawals from profit, balances balance sheet, and resolves drill-downs`() = runTest {
        val (_, sale, pur) = seedAccountingScenario()
        val dataset = loadDatasetFromDb()
        val cal = Calendar.getInstance()
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            mode = ReportPeriodMode.MONTHLY,
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH)
        )

        val report = ComprehensiveFinancialEngine.buildReport(dataset, window)

        // All 14 KPIs present
        assertEquals(14, report.kpis.size)

        // Cash-Basis True Profit math: Sales = $160 ($100 paid cash, $60 open debt -> 62.5% collected)
        // Full invoice WAC COGS = $110 -> Realized COGS = 62.5% * $110 = $68.75 -> Realized Gross Profit = $31.25
        // Expected deferred profit on $60 open debt = 37.5% * $50 = $18.75
        // Operating Expenses = $15 -> Realized Net Profit = $16.25 (Owner Withdrawal $25 MUST NOT reduce profit!)
        assertEquals(160.0, report.profitBreakdown.netSalesUsd, 0.01)
        assertEquals(100.0, report.profitBreakdown.cashSalesUsd, 0.01)
        assertEquals(60.0, report.profitBreakdown.creditSalesUsd, 0.01)
        assertEquals(100.0, report.profitBreakdown.totalCollectedCashUsd, 0.01)
        assertEquals(68.75, report.profitBreakdown.movingWacCogsUsd, 0.01)
        assertEquals(31.25, report.profitBreakdown.realizedGrossProfitUsd, 0.01)
        assertEquals(18.75, report.profitBreakdown.expectedProfitFromUncollectedUsd, 0.01)
        assertEquals(15.0, report.profitBreakdown.operatingExpensesUsd, 0.01)
        assertEquals(16.25, report.profitBreakdown.realizedNetProfitUsd, 0.01)

        // Unrealized Inventory Profit: remaining prodA (30 * $11 cost = $330, 30 * $16 retail = $480) + prodB (3 * $5 = $15, 3 * $9 = $27)
        // Total cost = $345, Total retail = $507 -> Unrealized Potential = $162
        assertEquals(345.0, report.capitalSheet.inventoryCostValueUsd, 0.01)
        assertEquals(162.0, report.profitBreakdown.unrealizedInventoryPotentialProfitUsd, 0.01)

        // Cash Flow math: Capital +$1000, Cash Sale +$100, Cash Purchase -$100, Expense -$15, Withdrawal -$25 = $960
        assertEquals(960.0, report.cashFlow.closingCashUsd, 0.01)

        // Receivables & Payables & Other Assets & Balance Sheet
        assertEquals(60.0, report.capitalSheet.customerReceivablesUsd, 0.01)
        assertEquals(140.0, report.capitalSheet.supplierPayablesUsd, 0.01)
        assertEquals(200.0, report.capitalSheet.otherAssetsUsd, 0.01)
        // Assets = 960 cash + 345 inventory + 60 receivables + 200 other = 1565
        assertEquals(1565.0, report.capitalSheet.totalAssetsUsd, 0.01)
        // Equity = 1565 - 140 = 1425
        assertEquals(1425.0, report.capitalSheet.netCapitalEquityUsd, 0.01)
        assertTrue(report.capitalSheet.equationBalanced)

        // Check KPI drill-down resolves actual Sale & Purchase invoice target IDs
        val salesDrill = ComprehensiveFinancialEngine.buildKpiDrillDown(KpiMetricKey.TOTAL_SALES, dataset, window)
        assertEquals(160.0, salesDrill.summaryUsd, 0.01)
        assertEquals(1, salesDrill.rows.size)
        assertEquals("SALE_INVOICE", salesDrill.rows.first().targetType)
        assertEquals(sale.id, salesDrill.rows.first().targetId)

        val purDrill = ComprehensiveFinancialEngine.buildKpiDrillDown(KpiMetricKey.TOTAL_PURCHASES, dataset, window)
        assertEquals(240.0, purDrill.summaryUsd, 0.01)
        assertEquals("PURCHASE_INVOICE", purDrill.rows.first().targetType)
        assertEquals(pur.id, purDrill.rows.first().targetId)

        val outflowDrill = ComprehensiveFinancialEngine.buildKpiDrillDown(KpiMetricKey.OWNER_WITHDRAWALS, dataset, window)
        assertEquals(25.0, outflowDrill.summaryUsd, 0.01)
        assertEquals(1, outflowDrill.rows.size)
    }

    @Test
    fun `warehouse stocktaking supports PREVIEW_ONLY without mutating stock and RECONCILED with atomic STOCKTAKE_ADJUST`() = runTest {
        val (admin, _, _) = seedAccountingScenario()
        // Current stock of prodA = 30.0 (20 initial + 20 purchase - 10 sale)
        val beforeA = db.inventoryDao().getProductById("prod-cable-1")!!
        assertEquals(30.0, beforeA.quantity, 0.001)

        // 1. PREVIEW_ONLY with counted 27.0 -> saves session & items, leaves product quantity at 30.0
        val previewSession = txRepo.saveStocktakeSession(
            title = "جرد معاينة ديسمبر",
            lines = listOf(
                StocktakeLineInput(
                    productId = "prod-cable-1",
                    countedQtyInput = 27.0,
                    countedUnitName = "متر",
                    countedQtyInBaseUnit = 27.0
                )
            ),
            applyReconciliation = false,
            note = "للمعاينة فقط",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        assertEquals("PREVIEW_ONLY", previewSession.statusMode)
        assertEquals(1, previewSession.varianceItemsCount)
        assertEquals(33.0, previewSession.shortageUsd, 0.01) // -3 * $11
        assertEquals(30.0, db.inventoryDao().getProductById("prod-cable-1")!!.quantity, 0.001)
        val previewItems = db.comprehensiveAccountingDao().getStocktakeItemsForSession(previewSession.id)
        assertEquals(1, previewItems.size)
        assertFalse(previewItems.first().appliedAdjustment)

        // 2. RECONCILED with counted 28.0 -> updates quantity to 28.0 & records STOCKTAKE_ADJUST movement
        val reconciledSession = txRepo.saveStocktakeSession(
            title = "جرد اعتماد وتعديل",
            lines = listOf(
                StocktakeLineInput(
                    productId = "prod-cable-1",
                    countedQtyInput = 28.0,
                    countedUnitName = "متر",
                    countedQtyInBaseUnit = 28.0
                )
            ),
            applyReconciliation = true,
            note = "تسوية العجز الفعلي",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        assertEquals("RECONCILED", reconciledSession.statusMode)
        assertEquals(22.0, reconciledSession.shortageUsd, 0.01) // -2 * $11
        assertEquals(28.0, db.inventoryDao().getProductById("prod-cable-1")!!.quantity, 0.001)

        val movements = db.inventoryDao().getAllMovementsOnce().filter { it.movementType == "STOCKTAKE_ADJUST" }
        assertEquals(1, movements.size)
        assertEquals(-2.0, movements.first().quantityDelta, 0.001)
        assertEquals(30.0, movements.first().quantityBefore, 0.001)
        assertEquals(28.0, movements.first().quantityAfter, 0.001)
    }

    @Test
    fun `local smart advisor answers accounting questions offline from SQLite data and respects RBAC`() = runTest {
        seedAccountingScenario()
        val dataset = loadDatasetFromDb()
        val cal = Calendar.getInstance()
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            ReportPeriodMode.MONTHLY,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH)
        )
        val report = ComprehensiveFinancialEngine.buildReport(dataset, window)
        val stockRows = dataset.products.map { p ->
            StocktakeDraftRow(
                productId = p.id,
                sku = p.sku,
                barcode = p.barcode,
                productName = p.name,
                categoryId = p.categoryId,
                categoryName = "كهربائية",
                baseUnit = p.retailUnit,
                unitsPerWholesale = p.unitsPerWholesale,
                systemQty = p.quantity,
                minAlertQuantity = p.minAlertQuantity,
                unitCostUsd = p.purchasePrice,
                retailPriceUsd = p.retailPrice,
                lastSoldAt = p.lastSoldAt,
                countedQtyInputText = p.quantity.toString(),
                selectedUnit = p.retailUnit,
                countedBaseQty = p.quantity,
                differenceQty = 0.0,
                differenceValueUsd = 0.0,
                isLowStock = p.quantity <= p.minAlertQuantity,
                isOutOfStock = p.quantity <= 0.0,
                isSlowMoving = p.lastSoldAt == null
            )
        }

        val cashAnswer = MamoLocalAdvisorEngine.answerQuestion(
            question = "أين ذهبت الأموال ولماذا يختلف الكاش عن الربح؟",
            report = report,
            stocktakeRows = stockRows
        )
        assertTrue(cashAnswer.contains("960"))
        assertTrue(cashAnswer.contains("كهرباء وماء"))

        val profitAnswer = MamoLocalAdvisorEngine.answerQuestion(
            question = "ما هو صافي الربح الحقيقي وما حالة المبيعات؟",
            report = report,
            stocktakeRows = stockRows,
            canViewProfits = true,
            canViewCostPrice = true
        )
        assertTrue(profitAnswer.contains("16.25"))
        assertTrue(profitAnswer.contains("18.75"))
        assertTrue(profitAnswer.contains("160"))

        val redactedAnswer = MamoLocalAdvisorEngine.answerQuestion(
            question = "ما هو صافي الربح الحقيقي؟",
            report = report,
            stocktakeRows = stockRows,
            canViewProfits = false,
            canViewCostPrice = false
        )
        assertTrue(redactedAnswer.contains("مخفية"))

        val reorderAnswer = MamoLocalAdvisorEngine.answerQuestion(
            question = "ما الأصناف التي أوشكت على النفاد وتحتاج طلبية؟",
            report = report,
            stocktakeRows = stockRows
        )
        assertTrue(reorderAnswer.contains("قاطع حراري 63 أمبير"))
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun `exporter generates valid 5-sheet XLSX OOXML workbook and non-empty official A4 PDFs`() = runTest {
        val (admin, _, _) = seedAccountingScenario()
        val dataset = loadDatasetFromDb()
        val cal = Calendar.getInstance()
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            ReportPeriodMode.MONTHLY,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH)
        )
        val report = ComprehensiveFinancialEngine.buildReport(dataset, window)

        // 1. Export 5-sheet XLSX into ByteArrayOutputStream & inspect ZIP entries
        val xlsxOut = ByteArrayOutputStream()
        exporter.exportComprehensiveWorkbookXlsx(
            outputStream = xlsxOut,
            report = report,
            stocktakeRows = emptyList(),
            showProfits = true,
            showCosts = true
        )
        val bytes = xlsxOut.toByteArray()
        assertTrue(bytes.size > 500)

        val entries = mutableListOf<String>()
        ZipInputStream(bytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.contains("xl/workbook.xml"))
        assertTrue(entries.contains("xl/sharedStrings.xml"))
        for (i in 1..5) {
            assertTrue("Missing worksheet $i", entries.contains("xl/worksheets/sheet$i.xml"))
        }

        // 2. Generate Live PDF & Archived PDF
        val pdfFile = exporter.generateComprehensiveReportPdf(
            report = report,
            stocktakeRows = emptyList(),
            prefs = AppPreferences(),
            showProfits = true,
            showCosts = true
        )
        assertTrue(pdfFile.exists() && pdfFile.length() > 100L)

        val archiveEntity = MonthlyReportArchiveEntity(
            periodKey = "2026-12",
            title = report.periodTitle,
            periodMode = ReportPeriodMode.MONTHLY.name,
            periodStartMillis = report.periodStartMillis,
            periodEndMillis = report.periodEndMillis,
            exchangeRate = report.exchangeRateUsed,
            totalSalesUsd = report.salesSummary.netSalesUsd,
            totalPurchasesUsd = report.purchaseSummary.totalPurchasesUsd,
            grossProfitUsd = report.profitBreakdown.realizedGrossProfitUsd,
            netProfitUsd = report.profitBreakdown.realizedNetProfitUsd,
            operatingExpensesUsd = report.profitBreakdown.operatingExpensesUsd,
            withdrawalsUsd = report.capitalSheet.cumulativeWithdrawalsUsd,
            cashBalanceUsd = report.cashFlow.closingCashUsd,
            inventoryValueUsd = report.capitalSheet.inventoryCostValueUsd,
            totalCapitalUsd = report.capitalSheet.netCapitalEquityUsd,
            snapshotJson = Json.encodeToString(report),
            createdByUserName = admin.name,
            createdBy = admin.id
        )
        txRepo.saveMonthlyReportArchive(archiveEntity, admin.id, admin.name).getOrThrow()
        assertEquals(1, db.comprehensiveAccountingDao().getAllMonthlyArchivesOnce().size)

        val archPdf = exporter.generateArchivedReportPdf(
            archive = archiveEntity,
            prefs = AppPreferences(),
            showProfits = true,
            showCosts = true
        )
        assertTrue(archPdf.exists() && archPdf.length() > 100L)
    }

    @Test
    fun `json database portability exports full dataset and restores via SMART_MERGE and FULL_REPLACE with safety backup`() = runTest {
        val (admin, _, _) = seedAccountingScenario()
        val exportedJson = jsonPortability.exportFullDatabaseJsonString()
        val parsed = jsonPortability.parseAndValidateJson(exportedJson)

        assertEquals(1, parsed.salesInvoices.size)
        assertEquals(1, parsed.purchaseInvoices.size)
        assertEquals(2, parsed.products.size)
        assertEquals(1, parsed.otherAssets.size)
        assertEquals(1, parsed.expenses.size)
        assertEquals(1, parsed.withdrawals.size)

        // Mutate DB: delete product & clear other assets, then restore via FULL_REPLACE
        invRepo.softDeleteProduct("prod-switch-2", admin.id, admin.name).getOrThrow()
        assertEquals(1, db.inventoryDao().getProductsOnce().size)

        val replaceSummary = jsonPortability.importDatabaseJson(parsed, JsonRestoreMode.FULL_REPLACE).getOrThrow()
        assertEquals(JsonRestoreMode.FULL_REPLACE, replaceSummary.mode)
        assertNotNull(replaceSummary.safetyBackupFileName)
        assertTrue(replaceSummary.safetyBackupFileName!!.startsWith("MAMO_SAFETY_PRE_JSON_IMPORT"))
        assertEquals(2, db.inventoryDao().getProductsOnce().size)
        assertEquals(1, db.comprehensiveAccountingDao().getAllOtherAssetsOnce().size)

        // Also verify SMART_MERGE succeeds cleanly and creates safety backup
        val mergeSummary = jsonPortability.importDatabaseJson(parsed, JsonRestoreMode.SMART_MERGE).getOrThrow()
        assertEquals(JsonRestoreMode.SMART_MERGE, mergeSummary.mode)
        assertEquals(2, db.inventoryDao().getProductsOnce().size)
    }

    @Test
    fun `executive KPI cards render and support drill-down click in Compose`() {
        val report = kotlinx.coroutines.runBlocking {
            seedAccountingScenario()
            val dataset = loadDatasetFromDb()
            val cal = Calendar.getInstance()
            val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
                ReportPeriodMode.MONTHLY,
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH)
            )
            ComprehensiveFinancialEngine.buildReport(dataset, window)
        }

        var clickedKey = ""
        composeRule.setContent {
            MamoAccountingTheme {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    ExecutiveKpiDashboardSection(
                        report = report,
                        digitStyle = DigitStyle.ENGLISH,
                        canViewProfits = true,
                        canViewCostPrice = true,
                        onKpiClick = { clickedKey = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("kpi_card_TOTAL_SALES").performScrollTo().assertExists()
        composeRule.onNodeWithTag("kpi_card_NET_PROFIT").performScrollTo().assertExists()
        composeRule.onNodeWithTag("kpi_card_TOTAL_CAPITAL").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("TOTAL_CAPITAL", clickedKey)
    }

    @Test
    fun `official archive viewer dialog renders invoice-styled branding and triggers PDF export`() {
        val (admin, report) = kotlinx.coroutines.runBlocking {
            val (u, _, _) = seedAccountingScenario()
            val dataset = loadDatasetFromDb()
            val cal = Calendar.getInstance()
            val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
                ReportPeriodMode.MONTHLY,
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH)
            )
            u to ComprehensiveFinancialEngine.buildReport(dataset, window)
        }

        val archive = MonthlyReportArchiveEntity(
            periodKey = "2026-12",
            title = "أرشيف ديسمبر 2026",
            periodMode = "MONTHLY",
            periodStartMillis = report.periodStartMillis,
            periodEndMillis = report.periodEndMillis,
            exchangeRate = 13500.0,
            totalSalesUsd = 160.0,
            totalPurchasesUsd = 240.0,
            grossProfitUsd = 50.0,
            netProfitUsd = 35.0,
            operatingExpensesUsd = 15.0,
            withdrawalsUsd = 25.0,
            cashBalanceUsd = 960.0,
            inventoryValueUsd = 345.0,
            totalCapitalUsd = 1425.0,
            snapshotJson = Json.encodeToString(report),
            createdByUserName = admin.name,
            createdBy = admin.id
        )

        var pdfTriggered = false
        composeRule.setContent {
            MamoAccountingTheme {
                OfficialArchivedReportViewerDialog(
                    archive = archive,
                    parsedReport = report,
                    prefs = AppPreferences(),
                    canViewProfits = true,
                    canViewCostPrice = true,
                    onExportPdf = { pdfTriggered = true },
                    onPrintA4 = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("official_archive_viewer_dialog").assertExists()
        composeRule.onAllNodesWithText("متجر خردوات المامو", substring = true).assertCountEquals(1)
        composeRule.onNodeWithTag("archive_download_pdf_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(pdfTriggered)
    }
}
