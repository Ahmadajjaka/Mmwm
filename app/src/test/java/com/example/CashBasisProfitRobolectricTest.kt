package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.AccountingAnalyticsCalculator
import com.example.domain.engine.CashBasisProfitEngine
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.domain.engine.PeriodWindow
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashBasisProfitRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository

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
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    private suspend fun seedAdminAndProduct(
        costUsd: Double = 60.0,
        retailUsd: Double = 100.0,
        qty: Double = 20.0
    ): Pair<com.example.data.local.entity.UserEntity, ProductEntity> {
        val admin = authRepo.setupSingleAdmin("أحمد المامو", "1234", 13500.0, false, null).getOrThrow()
        val cat = db.inventoryDao().getCategoriesOnce().first()
        val product = ProductEntity(
            id = "prod-test-1",
            name = "مضخة مياه نحاس",
            sku = "PUMP-1",
            barcode = "629000111",
            categoryId = cat.id,
            retailUnit = "قطعة",
            wholesaleUnit = "صندوق",
            unitsPerWholesale = 4.0,
            purchasePrice = costUsd,
            purchaseCurrency = "USD",
            wholesalePrice = retailUsd - 10.0,
            wholesaleCurrency = "USD",
            retailPrice = retailUsd,
            retailCurrency = "USD",
            quantity = qty,
            minAlertQuantity = 2.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(product, admin.id, admin.name, isNew = true).getOrThrow()
        return admin to product
    }

    private suspend fun loadDataset(): FinancialDatasetInput = FinancialDatasetInput(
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

    private fun currentMonthWindow(): PeriodWindow {
        val cal = Calendar.getInstance()
        return ComprehensiveFinancialEngine.resolvePeriodWindow(
            mode = ReportPeriodMode.MONTHLY,
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH)
        )
    }

    @Test
    fun `cash sale realizes full profit immediately with zero expected debt profit`() = runTest {
        val (admin, prod) = seedAdminAndProduct(costUsd = 60.0, retailUsd = 100.0)
        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 20.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = null,
            customerName = "زبون نقدي",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 200.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val report = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        val pb = report.profitBreakdown
        assertEquals(200.0, pb.netSalesUsd, 0.001)
        assertEquals(200.0, pb.cashSalesUsd, 0.001)
        assertEquals(0.0, pb.creditSalesUsd, 0.001)
        assertEquals(200.0, pb.totalCollectedCashUsd, 0.001)
        assertEquals(0.0, pb.customerReceivablesUsd, 0.001)
        assertEquals(120.0, pb.movingWacCogsUsd, 0.001)
        assertEquals(80.0, pb.realizedGrossProfitUsd, 0.001)
        assertEquals(0.0, pb.expectedProfitFromUncollectedUsd, 0.001)
        assertEquals(80.0, pb.realizedNetProfitUsd, 0.001)
        assertEquals(200.0, report.cashFlow.closingCashUsd, 0.001)
    }

    @Test
    fun `credit sale excludes uncollected debt from cash box and realized profit while separating expected profit`() = runTest {
        val (admin, prod) = seedAdminAndProduct(costUsd = 60.0, retailUsd = 100.0)
        val cust = txRepo.saveCustomer("خالد للإنشاءات", "0999000111", "حلب", 1000.0, admin.id).getOrThrow()

        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 20.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = cust.id,
            customerName = cust.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = "بيع آجل",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val report = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        val pb = report.profitBreakdown
        assertEquals(200.0, pb.netSalesUsd, 0.001)
        assertEquals(0.0, pb.cashSalesUsd, 0.001)
        assertEquals(200.0, pb.creditSalesUsd, 0.001)
        assertEquals(0.0, pb.totalCollectedCashUsd, 0.001)
        assertEquals(200.0, pb.customerReceivablesUsd, 0.001)
        assertEquals(0.0, pb.movingWacCogsUsd, 0.001)
        assertEquals(0.0, pb.realizedGrossProfitUsd, 0.001)
        assertEquals(0.0, pb.realizedNetProfitUsd, 0.001)
        assertEquals(80.0, pb.expectedProfitFromUncollectedUsd, 0.001)
        assertEquals(80.0, pb.totalAccountingGrossProfitUsd, 0.001)
        assertEquals(0.0, report.cashFlow.closingCashUsd, 0.001)
    }

    @Test
    fun `partial and full debt collections recognize profit proportionally on collection date and never double count`() = runTest {
        val (admin, prod) = seedAdminAndProduct(costUsd = 60.0, retailUsd = 100.0)
        val cust = txRepo.saveCustomer("مؤسسة الشهباء", "0944555666", "حلب", 1000.0, admin.id).getOrThrow()

        val (sale, _) = txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 20.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = cust.id,
            customerName = cust.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = "بيع آجل للتسديد المجزأ",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val debt = db.financeDao().getDebtsByInvoiceId(sale.id).single()

        // Step 1: Collect 25% ($50 of $200 -> realizes $20 profit and $30 COGS)
        txRepo.recordDebtPayment(
            debtId = debt.id,
            amountOriginal = 50.0,
            currency = CurrencyCode.USD,
            note = "دفعة أولى 25%",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val afterFirst = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(50.0, afterFirst.profitBreakdown.debtCollectionsUsd, 0.001)
        assertEquals(50.0, afterFirst.profitBreakdown.totalCollectedCashUsd, 0.001)
        assertEquals(150.0, afterFirst.profitBreakdown.customerReceivablesUsd, 0.001)
        assertEquals(30.0, afterFirst.profitBreakdown.movingWacCogsUsd, 0.001)
        assertEquals(20.0, afterFirst.profitBreakdown.realizedGrossProfitUsd, 0.001)
        assertEquals(20.0, afterFirst.profitBreakdown.realizedProfitFromDebtCollectionsUsd, 0.001)
        assertEquals(60.0, afterFirst.profitBreakdown.expectedProfitFromUncollectedUsd, 0.001)
        assertEquals(50.0, afterFirst.cashFlow.closingCashUsd, 0.001)

        // Step 2: Collect remaining 75% ($150 -> realizes remaining $60 profit, total = $80 once!)
        txRepo.recordDebtPayment(
            debtId = debt.id,
            amountOriginal = 150.0,
            currency = CurrencyCode.USD,
            note = "دفعة نهائية 75%",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val afterFull = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(200.0, afterFull.profitBreakdown.debtCollectionsUsd, 0.001)
        assertEquals(200.0, afterFull.profitBreakdown.totalCollectedCashUsd, 0.001)
        assertEquals(0.0, afterFull.profitBreakdown.customerReceivablesUsd, 0.001)
        assertEquals(120.0, afterFull.profitBreakdown.movingWacCogsUsd, 0.001)
        assertEquals(80.0, afterFull.profitBreakdown.realizedGrossProfitUsd, 0.001)
        assertEquals(80.0, afterFull.profitBreakdown.realizedNetProfitUsd, 0.001)
        assertEquals(0.0, afterFull.profitBreakdown.expectedProfitFromUncollectedUsd, 0.001)
        assertEquals(200.0, afterFull.cashFlow.closingCashUsd, 0.001)

        // Step 3: Attempting to pay an already settled debt MUST fail and NEVER double-count profit!
        val duplicateResult = txRepo.recordDebtPayment(
            debtId = debt.id,
            amountOriginal = 50.0,
            currency = CurrencyCode.USD,
            note = "محاولة سداد مكرر",
            userId = admin.id,
            userName = admin.name
        )
        assertTrue(duplicateResult.isFailure)
        val afterDup = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(80.0, afterDup.profitBreakdown.realizedGrossProfitUsd, 0.001)
    }

    @Test
    fun `cross-month debt collection attributes profit to collection date and isolates monthly periods`() {
        val month1Start = 1_767_225_600_000L // 2026-01-01 00:00:00 UTC
        val saleTime = month1Start + 86_400_000L // Jan 2
        val month1End = 1_769_903_999_999L // 2026-01-31 23:59:59 UTC
        val month2Start = 1_769_904_000_000L // 2026-02-01 00:00:00 UTC
        val collectionTime = month2Start + 2 * 86_400_000L // Feb 3
        val month2End = 1_772_323_199_999L // 2026-02-28 23:59:59 UTC

        val creditInvoice = SalesInvoiceEntity(
            id = "inv-m1",
            invoiceNumber = 1L,
            customerId = "cust-1",
            customerName = "زبون آجل",
            exchangeRateAtCreation = 10000.0,
            subtotalUsd = 200.0,
            totalUsd = 200.0,
            paidUsd = 0.0,
            remainingUsd = 200.0,
            totalCostUsd = 120.0,
            totalProfitUsd = 80.0,
            paymentMethod = "CREDIT",
            paymentStatus = "UNPAID",
            userId = "u1",
            userName = "أحمد",
            createdAt = saleTime,
            createdBy = "u1"
        )
        val item = SalesInvoiceItemEntity(
            invoiceId = "inv-m1",
            productId = "p1",
            productName = "كبل",
            unitName = "متر",
            quantity = 10.0,
            unitPriceOriginal = 20.0,
            priceCurrency = "USD",
            unitPriceUsd = 20.0,
            unitCostUsd = 12.0,
            lineTotalUsd = 200.0,
            lineProfitUsd = 80.0,
            createdAt = saleTime,
            createdBy = "u1"
        )
        val partialCollection = PaymentEntity(
            id = "pay-m2",
            partyType = "CUSTOMER",
            partyId = "cust-1",
            partyName = "زبون آجل",
            direction = "IN",
            amountOriginal = 100.0,
            currency = "USD",
            exchangeRateAtCreation = 12000.0,
            amountUsd = 100.0,
            invoiceId = "inv-m1",
            note = "تحصيل نصف الدين في الشهر الثاني",
            userId = "u1",
            createdAt = collectionTime,
            createdBy = "u1"
        )
        // Even if someone passes an extra overpayment later, engine caps total invoice profit at $80!
        val excessivePayment = PaymentEntity(
            id = "pay-m2-over",
            partyType = "CUSTOMER",
            partyId = "cust-1",
            partyName = "زبون آجل",
            direction = "IN",
            amountOriginal = 250.0,
            currency = "USD",
            exchangeRateAtCreation = 12000.0,
            amountUsd = 250.0,
            invoiceId = "inv-m1",
            note = "دفعة زائدة لا يجب أن تضاعف الربح",
            userId = "u1",
            createdAt = collectionTime + 86_400_000L,
            createdBy = "u1"
        )

        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = listOf(creditInvoice),
            salesItems = listOf(item),
            returns = emptyList(),
            payments = listOf(partialCollection, excessivePayment),
            fallbackRate = 12000.0
        )
        assertEquals(80.0, ledger.events.sumOf { it.realizedProfitUsd }, 0.001)

        val month1Summary = AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "الشهر 1",
            dateRangeLabel = "يناير",
            invoicesInPeriod = listOf(creditInvoice),
            itemsForPeriodInvoices = listOf(item),
            expensesInPeriod = emptyList(),
            rateByDate = emptyMap(),
            fallbackRate = 10000.0,
            allSalesInvoices = listOf(creditInvoice),
            allSalesItems = listOf(item),
            allPayments = listOf(partialCollection, excessivePayment),
            startMillis = month1Start,
            endMillis = month1End,
            totalReceivablesUsd = 200.0
        )
        assertEquals(200.0, month1Summary.totalSalesUsd, 0.001)
        assertEquals(0.0, month1Summary.cashSalesUsd, 0.001)
        assertEquals(200.0, month1Summary.creditSalesUsd, 0.001)
        assertEquals(0.0, month1Summary.grossProfitUsd, 0.001)
        assertEquals(80.0, month1Summary.expectedProfitFromCreditUsd, 0.001)

        val month2Summary = AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "الشهر 2",
            dateRangeLabel = "فبراير",
            invoicesInPeriod = emptyList(),
            itemsForPeriodInvoices = emptyList(),
            expensesInPeriod = emptyList(),
            rateByDate = emptyMap(),
            fallbackRate = 12000.0,
            allSalesInvoices = listOf(creditInvoice),
            allSalesItems = listOf(item),
            allPayments = listOf(partialCollection, excessivePayment),
            startMillis = month2Start,
            endMillis = month2End,
            totalReceivablesUsd = 0.0
        )
        assertEquals(0.0, month2Summary.totalSalesUsd, 0.001)
        assertEquals(200.0, month2Summary.debtCollectionsUsd, 0.001)
        assertEquals(200.0, month2Summary.collectedFromCustomersUsd, 0.001)
        // Capped at $80 total accounting profit and 12,000 SYP/USD collection rate -> 960,000 SYP
        assertEquals(80.0, month2Summary.grossProfitUsd, 0.001)
        assertEquals(960_000.0, month2Summary.grossProfitSyp, 0.001)
        assertEquals(0.0, month2Summary.expectedProfitFromCreditUsd, 0.001)
    }

    @Test
    fun `unlinked old customer debt collection increases cash only with zero profit`() {
        val now = System.currentTimeMillis()
        val unlinkedDebtPayment = PaymentEntity(
            id = "pay-legacy-unlinked",
            partyType = "CUSTOMER",
            partyId = "cust-old",
            partyName = "زبون دين قديم",
            direction = "IN",
            amountOriginal = 120.0,
            currency = "USD",
            exchangeRateAtCreation = 13500.0,
            amountUsd = 120.0,
            invoiceId = null,
            note = "سداد دين قديم غير مرتبط بفاتورة",
            userId = "u1",
            createdAt = now,
            createdBy = "u1"
        )
        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = emptyList(),
            salesItems = emptyList(),
            returns = emptyList(),
            payments = listOf(unlinkedDebtPayment)
        )
        val totals = CashBasisProfitEngine.computePeriodTotals(
            ledger = ledger,
            salesInPeriod = emptyList(),
            salesItemsInPeriod = emptyList(),
            returnsInPeriod = emptyList(),
            startMillis = 0L,
            endMillis = now + 1000L,
            fallbackRate = 13500.0
        )
        assertEquals(120.0, totals.debtCollectionsUsd, 0.001)
        assertEquals(120.0, totals.collectedFromCustomersUsd, 0.001)
        assertEquals(0.0, totals.realizedGrossProfitUsd, 0.001)
        assertEquals(0.0, totals.realizedCogsUsd, 0.001)
    }

    @Test
    fun `sale return and cancellation on credit invoice reduce receivables and expected profit cleanly`() = runTest {
        val (admin, prod) = seedAdminAndProduct(costUsd = 60.0, retailUsd = 100.0)
        val cust = txRepo.saveCustomer("زبون مرتجع", "0933111222", "حلب", 1000.0, admin.id).getOrThrow()

        val (sale, _) = txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 20.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = cust.id,
            customerName = cust.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // Return 1 unit ($100 retail, $60 cost) -> remaining debt drops from $200 to $100, expected profit drops from $80 to $40
        txRepo.processReturn(
            isSaleReturn = true,
            originalInvoiceId = sale.id,
            productId = prod.id,
            quantity = 1.0,
            reason = "مرتجع قطعة واحدة",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val afterReturn = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(100.0, afterReturn.profitBreakdown.netSalesUsd, 0.001)
        assertEquals(100.0, afterReturn.profitBreakdown.customerReceivablesUsd, 0.001)
        assertEquals(0.0, afterReturn.profitBreakdown.realizedGrossProfitUsd, 0.001)
        assertEquals(40.0, afterReturn.profitBreakdown.expectedProfitFromUncollectedUsd, 0.001)

        // Cancel invoice -> debt & receivables become $0, expected profit becomes $0
        txRepo.cancelSalesInvoice(sale.id, admin.id, admin.name).getOrThrow()
        val afterCancel = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(0.0, afterCancel.profitBreakdown.customerReceivablesUsd, 0.001)
        assertEquals(0.0, afterCancel.profitBreakdown.realizedGrossProfitUsd, 0.001)
        assertEquals(0.0, afterCancel.profitBreakdown.expectedProfitFromUncollectedUsd, 0.001)
    }

    @Test
    fun `smart insights and local advisor separate all 9 indicators accurately in mixed scenario`() = runTest {
        val (admin, prod) = seedAdminAndProduct(costUsd = 60.0, retailUsd = 100.0)
        val custA = txRepo.saveCustomer("زبون أ", "0911111111", "حلب", 1000.0, admin.id).getOrThrow()

        // 1. Cash sale: 1 unit @ $100 (cost $60 -> realized profit $40)
        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 1.0,
                    availableQuantity = 20.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = null,
            customerName = "زبون نقدي",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 100.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // 2. Credit sale: 2 units @ $100 = $200 (cost $120 -> $80 profit), $0 paid
        val (creditInv, _) = txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 19.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = custA.id,
            customerName = custA.name,
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // 3. Pay $50 (25%) of the credit sale ($20 realized profit, $60 expected remaining)
        val debt = db.financeDao().getDebtsByInvoiceId(creditInv.id).single()
        txRepo.recordDebtPayment(debt.id, 50.0, CurrencyCode.USD, "دفعة", admin.id, admin.name).getOrThrow()

        // 4. Expense $10
        txRepo.addExpense("إيجار المحل", 10.0, CurrencyCode.USD, false, null, "مصاريف", admin.id, admin.name, "CASH").getOrThrow()

        val report = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        val pb = report.profitBreakdown

        // Check all 9 separated indicators:
        assertEquals(300.0, pb.netSalesUsd, 0.001)                     // 1. إجمالي المبيعات
        assertEquals(100.0, pb.cashSalesUsd, 0.001)                    // 2. المبيعات النقدية
        assertEquals(200.0, pb.creditSalesUsd, 0.001)                  // 3. المبيعات الآجلة
        assertEquals(150.0, pb.customerReceivablesUsd, 0.001)          // 4. إجمالي ديون العملاء
        assertEquals(150.0, pb.totalCollectedCashUsd, 0.001)           // 5. إجمالي المحصل فعلياً ($100 + $50)
        assertEquals(60.0, pb.expectedProfitFromUncollectedUsd, 0.001) // 6. الربح المتوقع من غير المحصل
        assertEquals(60.0, pb.realizedGrossProfitUsd, 0.001)           // 7. الربح النقدي المحقق ($40 + $20)
        assertEquals(10.0, pb.operatingExpensesUsd, 0.001)             // 8. المصروفات
        assertEquals(50.0, pb.realizedNetProfitUsd, 0.001)             // 9. صافي الربح بعد المصروفات ($60 - $10)

        assertTrue(report.smartInsights.any { it.contains("صافي الربح النقدي الحقيقي المحقق") })
        assertTrue(report.smartInsights.any { it.contains("المبيعات الآجلة (الديون)") })
        assertTrue(report.smartInsights.any { it.contains("ربح متوقع مؤجل غير محصّل") })
        assertTrue(report.smartInsights.any { it.contains("تحصيل ديون الفترة") })

        val advisorReply = MamoLocalAdvisorEngine.answerQuestion(
            question = "ما هو صافي الربح الحقيقي وما حالة المبيعات؟",
            report = report,
            stocktakeRows = emptyList()
        )
        assertTrue(advisorReply.contains("100"))
        assertTrue(advisorReply.contains("200"))
        assertTrue(advisorReply.contains("150"))
        assertTrue(advisorReply.contains("60"))
        assertTrue(advisorReply.contains("50"))
    }

    @Test
    fun `cash sale return zeroes returned profit, refunds cash box, updates top products, and blocks over-return`() = runTest {
        val (admin, prod) = seedAdminAndProduct(costUsd = 60.0, retailUsd = 100.0, qty = 20.0)

        // Cash sale: 2 units @ $100 (cost $60 -> $80 total profit, $200 cash in)
        val (sale, _) = txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    unitName = prod.retailUnit,
                    quantity = 2.0,
                    availableQuantity = 20.0,
                    unitPrice = 100.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 60.0,
                    costPriceOriginal = 60.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = null,
            customerName = "زبون نقدي",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 200.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // Return 1st unit -> net sales drops to $100, profit drops to $40, cash box refunds $100 leaving $100
        txRepo.processReturn(
            isSaleReturn = true,
            originalInvoiceId = sale.id,
            productId = prod.id,
            quantity = 1.0,
            reason = "مرتجع قطعة",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val afterFirstReturn = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(100.0, afterFirstReturn.profitBreakdown.netSalesUsd, 0.001)
        assertEquals(40.0, afterFirstReturn.profitBreakdown.realizedGrossProfitUsd, 0.001)
        assertEquals(40.0, afterFirstReturn.profitBreakdown.realizedNetProfitUsd, 0.001)
        assertEquals(40.0, afterFirstReturn.profitBreakdown.totalAccountingGrossProfitUsd, 0.001)
        assertEquals(100.0, afterFirstReturn.cashFlow.customerReturnRefundsUsd, 0.001)
        assertEquals(100.0, afterFirstReturn.cashFlow.totalOutflowsUsd, 0.001)
        assertEquals(100.0, afterFirstReturn.cashFlow.closingCashUsd, 0.001)
        assertEquals(1.0, afterFirstReturn.salesSummary.topSellingProducts.single().quantityMoved, 0.001)
        assertEquals(40.0, afterFirstReturn.salesSummary.topSellingProducts.single().profitUsd, 0.001)

        // Return 2nd unit -> net sales = $0, realized & accounting profit = $0, closing cash = $0, top products empty
        txRepo.processReturn(
            isSaleReturn = true,
            originalInvoiceId = sale.id,
            productId = prod.id,
            quantity = 1.0,
            reason = "إرجاع القطعة الثانية",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val afterFullReturn = ComprehensiveFinancialEngine.buildReport(loadDataset(), currentMonthWindow())
        assertEquals(0.0, afterFullReturn.profitBreakdown.netSalesUsd, 0.001)
        assertEquals(0.0, afterFullReturn.profitBreakdown.realizedGrossProfitUsd, 0.001)
        assertEquals(0.0, afterFullReturn.profitBreakdown.realizedNetProfitUsd, 0.001)
        assertEquals(0.0, afterFullReturn.profitBreakdown.totalAccountingGrossProfitUsd, 0.001)
        assertEquals(200.0, afterFullReturn.cashFlow.customerReturnRefundsUsd, 0.001)
        assertEquals(0.0, afterFullReturn.cashFlow.closingCashUsd, 0.001)
        assertTrue(afterFullReturn.salesSummary.topSellingProducts.isEmpty())

        // Verify inventory quantity restored to full 20.0
        assertEquals(20.0, db.inventoryDao().getProductById(prod.id)!!.quantity, 0.001)

        // Verify over-return beyond sold quantity is strictly blocked
        val overReturn = txRepo.processReturn(
            isSaleReturn = true,
            originalInvoiceId = sale.id,
            productId = prod.id,
            quantity = 1.0,
            reason = "محاولة إرجاع زائدة",
            userId = admin.id,
            userName = admin.name
        )
        assertTrue(overReturn.isFailure)
    }
}
