package com.example.domain.engine

import com.example.data.local.dao.InventorySummaryStatsRow
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.OtherAssetEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.UserEntity
import com.example.domain.model.BestDayMetric
import com.example.domain.model.CapitalBalanceSheet
import com.example.domain.model.CashClosingSummaryMetric
import com.example.domain.model.CashFlowLine
import com.example.domain.model.CashFlowStatement
import com.example.domain.model.CategoryProfitMetric
import com.example.domain.model.ChartDataPoint
import com.example.domain.model.ComprehensiveChartBundle
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.EmployeePerformanceMetric
import com.example.domain.model.ExpenseCategoryBreakdown
import com.example.domain.model.KpiCardMetric
import com.example.domain.model.KpiDrillDownDetail
import com.example.domain.model.KpiDrillDownRow
import com.example.domain.model.KpiMetricKey
import com.example.domain.model.MoneyMovementRow
import com.example.domain.model.MoneyOutflowCategories
import com.example.domain.model.PeriodComparisonMetric
import com.example.domain.model.PeriodComparisonSummary
import com.example.domain.model.ProductPerformanceMetric
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.PurchaseReportSummary
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.SalesReportSummary
import com.example.domain.model.SupplierSpendMetric
import com.example.domain.model.TrueProfitBreakdown
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class FinancialDatasetInput(
    val products: List<ProductEntity>,
    val categories: List<CategoryEntity>,
    val salesInvoices: List<SalesInvoiceEntity>,
    val salesItems: List<SalesInvoiceItemEntity>,
    val purchaseInvoices: List<PurchaseInvoiceEntity>,
    val purchaseItems: List<PurchaseInvoiceItemEntity>,
    val returns: List<ReturnEntity>,
    val payments: List<PaymentEntity>,
    val debts: List<DebtEntity>,
    val expenses: List<ExpenseEntity>,
    val withdrawals: List<OwnerWithdrawalEntity>,
    val capitalEntries: List<CapitalEntity>,
    val cashClosings: List<CashClosingEntity>,
    val otherAssets: List<OtherAssetEntity>,
    val rateHistory: List<ExchangeRateEntity>,
    val currentExchangeRate: Double,
    val stagnantDaysThreshold: Int = 30,
    val inventorySummaryOverride: InventorySummaryStatsRow? = null,
    val categoryValuationOverride: Map<String, Double>? = null,
    val useGlobalLowStockThreshold: Boolean = false,
    val globalLowStockThreshold: Double = 5.0,
    val usdCurrencySymbol: String = NumberFormatter.customUsdSymbol,
    val localCurrencySymbol: String = NumberFormatter.customLocalSymbol,
    val users: List<UserEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList()
)

data class PeriodWindow(
    val mode: ReportPeriodMode,
    val titleAr: String,
    val dateRangeLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val prevStartMillis: Long,
    val prevEndMillis: Long
)

object ComprehensiveFinancialEngine {

    private val shortDateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)

    fun resolvePeriodWindow(
        mode: ReportPeriodMode,
        year: Int,
        monthZeroBased: Int,
        customStartMillis: Long? = null,
        customEndMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): PeriodWindow {
        val cal = Calendar.getInstance()
        return when (mode) {
            ReportPeriodMode.DAILY -> {
                cal.timeInMillis = nowMillis
                setStartOfDay(cal)
                val start = cal.timeInMillis
                setEndOfDay(cal)
                val end = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -1)
                setStartOfDay(cal)
                val prevStart = cal.timeInMillis
                setEndOfDay(cal)
                val prevEnd = cal.timeInMillis
                PeriodWindow(
                    mode = mode,
                    titleAr = "التقرير اليومي (${shortDateFmt.format(Date(start))})",
                    dateRangeLabel = shortDateFmt.format(Date(start)),
                    startMillis = start,
                    endMillis = end,
                    prevStartMillis = prevStart,
                    prevEndMillis = prevEnd
                )
            }
            ReportPeriodMode.WEEKLY -> {
                cal.timeInMillis = nowMillis
                setEndOfDay(cal)
                val end = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -6)
                setStartOfDay(cal)
                val start = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -1)
                setEndOfDay(cal)
                val prevEnd = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -6)
                setStartOfDay(cal)
                val prevStart = cal.timeInMillis
                PeriodWindow(
                    mode = mode,
                    titleAr = "التقرير الأسبوعي (آخر 7 أيام)",
                    dateRangeLabel = "${shortDateFmt.format(Date(start))} — ${shortDateFmt.format(Date(end))}",
                    startMillis = start,
                    endMillis = end,
                    prevStartMillis = prevStart,
                    prevEndMillis = prevEnd
                )
            }
            ReportPeriodMode.MONTHLY -> {
                cal.set(year, monthZeroBased, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                setEndOfDay(cal)
                val end = cal.timeInMillis

                cal.set(year, monthZeroBased, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.add(Calendar.MONTH, -1)
                val prevStart = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                setEndOfDay(cal)
                val prevEnd = cal.timeInMillis
                PeriodWindow(
                    mode = mode,
                    titleAr = "التقرير الشهري (${arabicMonthName(monthZeroBased)} $year)",
                    dateRangeLabel = "${shortDateFmt.format(Date(start))} — ${shortDateFmt.format(Date(end))}",
                    startMillis = start,
                    endMillis = end,
                    prevStartMillis = prevStart,
                    prevEndMillis = prevEnd
                )
            }
            ReportPeriodMode.YEARLY -> {
                cal.set(year, Calendar.JANUARY, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(year, Calendar.DECEMBER, 31)
                setEndOfDay(cal)
                val end = cal.timeInMillis

                cal.set(year - 1, Calendar.JANUARY, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val prevStart = cal.timeInMillis
                cal.set(year - 1, Calendar.DECEMBER, 31)
                setEndOfDay(cal)
                val prevEnd = cal.timeInMillis
                PeriodWindow(
                    mode = mode,
                    titleAr = "التقرير السنوي ($year)",
                    dateRangeLabel = "${shortDateFmt.format(Date(start))} — ${shortDateFmt.format(Date(end))}",
                    startMillis = start,
                    endMillis = end,
                    prevStartMillis = prevStart,
                    prevEndMillis = prevEnd
                )
            }
            ReportPeriodMode.CUSTOM -> {
                val rawStart = customStartMillis ?: (nowMillis - 29L * 86_400_000L)
                val rawEnd = customEndMillis ?: nowMillis
                cal.timeInMillis = minOf(rawStart, rawEnd)
                setStartOfDay(cal)
                val start = cal.timeInMillis
                cal.timeInMillis = maxOf(rawStart, rawEnd)
                setEndOfDay(cal)
                val end = cal.timeInMillis
                val span = (end - start).coerceAtLeast(86_400_000L)
                val prevEnd = start - 1L
                val prevStart = prevEnd - span
                PeriodWindow(
                    mode = mode,
                    titleAr = "تقرير فترة مخصصة",
                    dateRangeLabel = "${shortDateFmt.format(Date(start))} — ${shortDateFmt.format(Date(end))}",
                    startMillis = start,
                    endMillis = end,
                    prevStartMillis = prevStart,
                    prevEndMillis = prevEnd
                )
            }
        }
    }

    private fun setStartOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun setEndOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
    }

    fun arabicMonthName(monthZeroBased: Int): String = when (monthZeroBased) {
        0 -> "يناير"
        1 -> "فبراير"
        2 -> "مارس"
        3 -> "أبريل"
        4 -> "مايو"
        5 -> "يونيو"
        6 -> "يوليو"
        7 -> "أغسطس"
        8 -> "سبتمبر"
        9 -> "أكتوبر"
        10 -> "نوفمبر"
        else -> "ديسمبر"
    }

    private fun isInitialInvoicePayment(payment: PaymentEntity): Boolean =
        payment.direction == "IN" && payment.note.orEmpty().startsWith("دفعة فاتورة مبيع")

    fun buildReport(
        dataset: FinancialDatasetInput,
        window: PeriodWindow,
        formulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST
    ): ComprehensiveFinancialReport {
        val rate = dataset.currentExchangeRate.takeIf { it > 0.0 } ?: 13500.0
        val activeProducts = dataset.products.filter { !it.isDeleted }
        val categoryMap = dataset.categories.filter { !it.isDeleted }.associateBy { it.id }

        val activeSales = dataset.salesInvoices.filter { !it.isDeleted && !it.isCancelled }
        val activeSalesIds = activeSales.map { it.id }.toSet()
        val activeSalesItems = dataset.salesItems.filter { !it.isDeleted && it.invoiceId in activeSalesIds }

        val activePurchases = dataset.purchaseInvoices.filter { !it.isDeleted && !it.isCancelled }
        val activePurchasesIds = activePurchases.map { it.id }.toSet()
        val activePurchaseItems = dataset.purchaseItems.filter { !it.isDeleted && it.invoiceId in activePurchasesIds }

        val activeReturns = dataset.returns.filter { !it.isDeleted }
        val activePayments = dataset.payments.filter { !it.isDeleted }
        val activeDebts = dataset.debts.filter { !it.isDeleted }
        val activeExpenses = dataset.expenses.filter { !it.isDeleted }
        val activeWithdrawals = dataset.withdrawals.filter { !it.isDeleted }
        val activeCapital = dataset.capitalEntries.filter { !it.isDeleted }
        val activeOtherAssets = dataset.otherAssets.filter { !it.isDeleted }

        val rateByDate = AccountingAnalyticsCalculator.buildRateLookupByDate(dataset.rateHistory, rate)
        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = activeSales,
            salesItems = activeSalesItems,
            returns = activeReturns,
            payments = activePayments,
            debts = activeDebts,
            rateByDate = rateByDate,
            fallbackRate = rate
        )
        val customerReceivablesUsd = activeDebts
            .filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" }
            .sumOf { it.remainingAmountUsd }

        val periodCalc = computePeriodSlice(
            startMillis = window.startMillis,
            endMillis = window.endMillis,
            ledger = ledger,
            customerReceivablesUsd = customerReceivablesUsd,
            activeProducts = activeProducts,
            categoryMap = categoryMap,
            activeSales = activeSales,
            activeSalesItems = activeSalesItems,
            activePurchases = activePurchases,
            activePurchaseItems = activePurchaseItems,
            activeReturns = activeReturns,
            activePayments = activePayments,
            activeExpenses = activeExpenses,
            activeWithdrawals = activeWithdrawals,
            users = dataset.users,
            auditLogs = dataset.auditLogs,
            rate = rate,
            formulaMode = formulaMode
        )

        val prevCalc = computePeriodSlice(
            startMillis = window.prevStartMillis,
            endMillis = window.prevEndMillis,
            ledger = ledger,
            customerReceivablesUsd = customerReceivablesUsd,
            activeProducts = activeProducts,
            categoryMap = categoryMap,
            activeSales = activeSales,
            activeSalesItems = activeSalesItems,
            activePurchases = activePurchases,
            activePurchaseItems = activePurchaseItems,
            activeReturns = activeReturns,
            activePayments = activePayments,
            activeExpenses = activeExpenses,
            activeWithdrawals = activeWithdrawals,
            users = dataset.users,
            auditLogs = dataset.auditLogs,
            rate = rate,
            formulaMode = formulaMode
        )

        val yoyStartCal = Calendar.getInstance().apply {
            timeInMillis = window.startMillis
            add(Calendar.YEAR, -1)
        }
        val yoyEndCal = Calendar.getInstance().apply {
            timeInMillis = window.endMillis
            add(Calendar.YEAR, -1)
        }
        val yoyCalc = if (window.mode == ReportPeriodMode.YEARLY) {
            prevCalc
        } else {
            computePeriodSlice(
                startMillis = yoyStartCal.timeInMillis,
                endMillis = yoyEndCal.timeInMillis,
                ledger = ledger,
                customerReceivablesUsd = customerReceivablesUsd,
                activeProducts = activeProducts,
                categoryMap = categoryMap,
                activeSales = activeSales,
                activeSalesItems = activeSalesItems,
                activePurchases = activePurchases,
                activePurchaseItems = activePurchaseItems,
                activeReturns = activeReturns,
                activePayments = activePayments,
                activeExpenses = activeExpenses,
                activeWithdrawals = activeWithdrawals,
                users = dataset.users,
                auditLogs = dataset.auditLogs,
                rate = rate,
                formulaMode = formulaMode
            )
        }

        val momComparison = if (window.mode != ReportPeriodMode.YEARLY) {
            val prevLabel = if (window.mode == ReportPeriodMode.MONTHLY) {
                val prevCal = Calendar.getInstance().apply { timeInMillis = window.prevStartMillis }
                "الشهر السابق (${arabicMonthName(prevCal.get(Calendar.MONTH))} ${prevCal.get(Calendar.YEAR)})"
            } else {
                "الفترة السابقة (${shortDateFmt.format(Date(window.prevStartMillis))})"
            }
            buildComparisonSummary(prevLabel, periodCalc, prevCalc)
        } else null

        val yoyLabel = if (window.mode == ReportPeriodMode.YEARLY) {
            "السنة السابقة (${yoyStartCal.get(Calendar.YEAR)})"
        } else {
            "نفس الفترة العام الماضي (${shortDateFmt.format(Date(yoyStartCal.timeInMillis))})"
        }
        val yoyComparison = buildComparisonSummary(yoyLabel, periodCalc, yoyCalc)

        // Cash Flow Statement (Opening -> Period -> Closing, zero double counting)
        val cashFlow = computeCashFlowStatement(
            startMillis = window.startMillis,
            endMillis = window.endMillis,
            activeSales = activeSales,
            activePurchases = activePurchases,
            activePayments = activePayments,
            activeExpenses = activeExpenses,
            activeWithdrawals = activeWithdrawals,
            activeCapital = activeCapital,
            cashClosings = dataset.cashClosings.filter { !it.isDeleted },
            rate = rate
        )

        // Live Assets, Liabilities, Capital Balance Sheet (uses SQL aggregate override if provided for 50k+ scale)
        val summaryOverride = dataset.inventorySummaryOverride
        val inventoryCostValueUsd = summaryOverride?.totalCostUsd ?: activeProducts.sumOf { prod ->
            val unitCostUsd = CurrencyConverter.toUsd(prod.purchasePrice, CurrencyCode.fromCode(prod.purchaseCurrency), rate)
            prod.quantity.coerceAtLeast(0.0) * unitCostUsd
        }
        val unrealizedRetailValueUsd = summaryOverride?.totalRetailUsd ?: activeProducts.sumOf { prod ->
            val unitSellUsd = CurrencyConverter.toUsd(prod.retailPrice, CurrencyCode.fromCode(prod.retailCurrency), rate)
            prod.quantity.coerceAtLeast(0.0) * unitSellUsd
        }
        val supplierPayablesUsd = activeDebts
            .filter { it.partyType == "SUPPLIER" && it.status != "SETTLED" }
            .sumOf { it.remainingAmountUsd }
        val otherAssetsUsd = activeOtherAssets.sumOf { it.amountUsd }

        val liveCashBalanceUsd = computeCumulativeCashUpTo(
            endMillis = Long.MAX_VALUE,
            activeSales = activeSales,
            activePurchases = activePurchases,
            activePayments = activePayments,
            activeExpenses = activeExpenses,
            activeWithdrawals = activeWithdrawals,
            activeCapital = activeCapital
        )

        val paidInCapitalUsd = activeCapital.sumOf { cap ->
            if (cap.entryType == "REDUCTION") -cap.amountUsd else cap.amountUsd
        }
        val totalAssetsUsd = liveCashBalanceUsd + inventoryCostValueUsd + customerReceivablesUsd + otherAssetsUsd
        val netCapitalEquityUsd = totalAssetsUsd - supplierPayablesUsd

        val totalLifetimeRealizedProfit = ledger.events.sumOf { it.realizedProfitUsd }
        val totalLifetimeExpenses = activeExpenses.sumOf { it.amountUsd }
        val accumulatedNetProfitUsd = totalLifetimeRealizedProfit - totalLifetimeExpenses
        val cumulativeWithdrawalsUsd = activeWithdrawals.sumOf { it.amountUsd }

        val capitalSheet = CapitalBalanceSheet(
            paidInCapitalUsd = paidInCapitalUsd,
            cashBalanceUsd = liveCashBalanceUsd,
            inventoryCostValueUsd = inventoryCostValueUsd,
            customerReceivablesUsd = customerReceivablesUsd,
            otherAssetsUsd = otherAssetsUsd,
            totalAssetsUsd = totalAssetsUsd,
            supplierPayablesUsd = supplierPayablesUsd,
            totalLiabilitiesUsd = supplierPayablesUsd,
            netCapitalEquityUsd = netCapitalEquityUsd,
            accumulatedNetProfitUsd = accumulatedNetProfitUsd,
            cumulativeWithdrawalsUsd = cumulativeWithdrawalsUsd,
            equationBalanced = abs(totalAssetsUsd - (supplierPayablesUsd + netCapitalEquityUsd)) < 0.01
        )

        val unrealizedProfitUsd = (unrealizedRetailValueUsd - inventoryCostValueUsd).coerceAtLeast(0.0)
        val marginBaseUsd = periodCalc.cashReceivedUsd
        val profitBreakdown = TrueProfitBreakdown(
            grossSalesUsd = periodCalc.grossSalesUsd,
            discountsUsd = periodCalc.discountsUsd,
            salesReturnsUsd = periodCalc.salesReturnsUsd,
            netSalesUsd = periodCalc.netSalesUsd,
            movingWacCogsUsd = periodCalc.cogsUsd,
            realizedGrossProfitUsd = periodCalc.grossProfitUsd,
            operatingExpensesUsd = periodCalc.operatingExpensesUsd,
            operatingLossesUsd = periodCalc.operatingLossesUsd,
            netOperatingProfitUsd = periodCalc.grossProfitUsd - periodCalc.operatingExpensesUsd,
            realizedNetProfitUsd = periodCalc.netProfitUsd,
            unrealizedInventoryRetailValueUsd = unrealizedRetailValueUsd,
            unrealizedInventoryPotentialProfitUsd = unrealizedProfitUsd,
            otherIncomeUsd = 0.0,
            grossMarginPercent = if (marginBaseUsd > 0.0) (periodCalc.grossProfitUsd / marginBaseUsd) * 100.0 else 0.0,
            netMarginPercent = if (marginBaseUsd > 0.0) (periodCalc.netProfitUsd / marginBaseUsd) * 100.0 else 0.0,
            cashSalesUsd = periodCalc.cashSalesUsd,
            creditSalesUsd = periodCalc.creditSalesUsd,
            debtCollectionsUsd = periodCalc.debtCollectionsUsd,
            totalCollectedCashUsd = periodCalc.cashReceivedUsd,
            customerReceivablesUsd = customerReceivablesUsd,
            expectedProfitFromUncollectedUsd = periodCalc.expectedProfitFromCreditUsd,
            realizedProfitFromCashSalesUsd = periodCalc.realizedProfitFromCashSalesUsd,
            realizedProfitFromDebtCollectionsUsd = periodCalc.realizedProfitFromDebtCollectionsUsd,
            totalAccountingCogsUsd = periodCalc.accountingCogsUsd,
            totalAccountingGrossProfitUsd = periodCalc.accountingGrossProfitUsd
        )

        val activeProductsCount = summaryOverride?.totalCount ?: activeProducts.size
        val kpis = listOf(
            makeKpi(KpiMetricKey.TOTAL_SALES, periodCalc.netSalesUsd, prevCalc.netSalesUsd, rate, "نقدي ${NumberFormatter.formatCurrency(periodCalc.cashSalesUsd, CurrencyCode.USD)} | آجل ${NumberFormatter.formatCurrency(periodCalc.creditSalesUsd, CurrencyCode.USD)}"),
            makeKpi(KpiMetricKey.TOTAL_PURCHASES, periodCalc.totalPurchasesUsd, prevCalc.totalPurchasesUsd, rate, "${periodCalc.purchaseSummary.invoiceCount} فاتورة شراء"),
            makeKpi(KpiMetricKey.GROSS_PROFIT, periodCalc.grossProfitUsd, prevCalc.grossProfitUsd, rate, "هامش محصّل ${NumberFormatter.formatNumber(profitBreakdown.grossMarginPercent, 1)}% • متوقع آجل ${NumberFormatter.formatCurrency(periodCalc.expectedProfitFromCreditUsd, CurrencyCode.USD)}"),
            makeKpi(KpiMetricKey.NET_PROFIT, periodCalc.netProfitUsd, prevCalc.netProfitUsd, rate, "الربح النقدي المحقق بعد خصم المصاريف والخسائر"),
            makeKpi(KpiMetricKey.OPERATING_EXPENSES, periodCalc.operatingExpensesUsd + periodCalc.operatingLossesUsd, prevCalc.operatingExpensesUsd + prevCalc.operatingLossesUsd, rate, "لا يشمل السحب الشخصي"),
            makeKpi(KpiMetricKey.OWNER_WITHDRAWALS, periodCalc.withdrawalsUsd, prevCalc.withdrawalsUsd, rate, "سحوبات شخصية للمالك"),
            makeKpi(KpiMetricKey.CASH_RECEIVED, cashFlow.cashSalesReceivedUsd + cashFlow.customerDebtCollectionsUsd, prevCalc.cashReceivedUsd, rate, "نقدي ${NumberFormatter.formatCurrency(cashFlow.cashSalesReceivedUsd, CurrencyCode.USD)} + تحصيل ${NumberFormatter.formatCurrency(cashFlow.customerDebtCollectionsUsd, CurrencyCode.USD)}"),
            makeKpi(KpiMetricKey.CASH_PAID, cashFlow.cashPurchasesPaidUsd + cashFlow.supplierDebtPaymentsUsd + cashFlow.customerReturnRefundsUsd + cashFlow.operatingExpensesPaidUsd + cashFlow.ownerWithdrawalsUsd, prevCalc.cashPaidUsd, rate, "مشتريات + سداد + مصاريف"),
            makeKpi(KpiMetricKey.CUSTOMER_RECEIVABLES, customerReceivablesUsd, null, rate, "ربح متوقع مؤجل: ${NumberFormatter.formatCurrency(periodCalc.expectedProfitFromCreditUsd, CurrencyCode.USD)}"),
            makeKpi(KpiMetricKey.SUPPLIER_PAYABLES, supplierPayablesUsd, null, rate, "ذمم دائنة للموردين"),
            makeKpi(KpiMetricKey.CASH_BALANCE, liveCashBalanceUsd, null, rate, "الرصيد الدفتري الحي"),
            makeKpi(KpiMetricKey.INVENTORY_VALUE, inventoryCostValueUsd, null, rate, "$activeProductsCount صنف بالتكلفة"),
            makeKpi(KpiMetricKey.TOTAL_CAPITAL, netCapitalEquityUsd, null, rate, "الأصول - الالتزامات"),
            makeKpi(KpiMetricKey.RETURNS_AND_DISCOUNTS, periodCalc.salesReturnsUsd + periodCalc.discountsUsd, prevCalc.salesReturnsUsd + prevCalc.discountsUsd, rate, "خصومات ومرتجعات الفترة")
        )

        val charts = buildChartBundle(
            window = window,
            ledger = ledger,
            activeProducts = activeProducts,
            categoryMap = categoryMap,
            activeSales = activeSales,
            activePurchases = activePurchases,
            activeExpenses = activeExpenses,
            activeWithdrawals = activeWithdrawals,
            periodCalc = periodCalc,
            cashFlow = cashFlow,
            customerReceivablesUsd = customerReceivablesUsd,
            supplierPayablesUsd = supplierPayablesUsd,
            rate = rate,
            categoryValuationOverride = dataset.categoryValuationOverride
        )

        val lowStockCount = summaryOverride?.outOfStockCount ?: activeProducts.count { it.quantity <= 0.0 }
        val reorderCount = summaryOverride?.lowStockCount ?: activeProducts.count { prod ->
            val threshold = if (dataset.useGlobalLowStockThreshold) dataset.globalLowStockThreshold else prod.minAlertQuantity
            prod.quantity > 0.0 && prod.quantity <= threshold
        }
        val stagnantThresholdMillis = System.currentTimeMillis() - dataset.stagnantDaysThreshold * 86_400_000L
        val stagnantCount = summaryOverride?.stagnantCount ?: activeProducts.count { prod ->
            prod.quantity > 0.0 && (prod.lastSoldAt == null || prod.lastSoldAt < stagnantThresholdMillis)
        }

        val smartInsights = generateSmartArabicInsights(
            periodCalc = periodCalc,
            prevCalc = prevCalc,
            cashFlow = cashFlow,
            capitalSheet = capitalSheet,
            lowStockCount = lowStockCount,
            reorderCount = reorderCount,
            stagnantCount = stagnantCount,
            rate = rate,
            usdSymbol = dataset.usdCurrencySymbol,
            localSymbol = dataset.localCurrencySymbol
        )

        val periodCashClosings = dataset.cashClosings
            .filter { !it.isDeleted && it.createdAt in window.startMillis..window.endMillis }
            .sortedByDescending { it.createdAt }
            .map { cc ->
                CashClosingSummaryMetric(
                    id = cc.id,
                    closingDateKey = cc.dateKey,
                    expectedCashUsd = cc.expectedCashUsd,
                    actualCountedUsd = cc.actualCountedUsd,
                    varianceUsd = cc.varianceUsd,
                    closedByUserName = cc.closedByUserName,
                    createdAt = cc.createdAt
                )
            }

        return ComprehensiveFinancialReport(
            generatedAt = System.currentTimeMillis(),
            periodMode = window.mode.name,
            periodTitle = window.titleAr,
            dateRangeLabel = window.dateRangeLabel,
            periodStartMillis = window.startMillis,
            periodEndMillis = window.endMillis,
            exchangeRateUsed = rate,
            kpis = kpis,
            salesSummary = periodCalc.salesSummary,
            purchaseSummary = periodCalc.purchaseSummary,
            profitBreakdown = profitBreakdown,
            outflowCategories = periodCalc.outflowCategories,
            moneyMovements = periodCalc.moneyMovements,
            cashFlow = cashFlow,
            capitalSheet = capitalSheet,
            charts = charts,
            smartInsights = smartInsights,
            lowStockProductsCount = lowStockCount,
            reorderAlertProductsCount = reorderCount,
            stagnantProductsCount = stagnantCount,
            totalProductsCount = activeProductsCount,
            momComparison = momComparison,
            yoyComparison = yoyComparison,
            categoryProfits = periodCalc.categoryProfits,
            employeePerformances = periodCalc.employeePerformances,
            cashClosingsInPeriod = periodCashClosings
        )
    }

    private fun makeComparisonMetric(label: String, currentUsd: Double, previousUsd: Double): PeriodComparisonMetric {
        val delta = currentUsd - previousUsd
        val pct = if (abs(previousUsd) > 0.01) (delta / abs(previousUsd)) * 100.0 else null
        return PeriodComparisonMetric(
            label = label,
            currentUsd = currentUsd,
            previousUsd = previousUsd,
            deltaUsd = delta,
            deltaPercent = pct
        )
    }

    private fun buildComparisonSummary(
        prevLabel: String,
        current: PeriodCalcResult,
        previous: PeriodCalcResult
    ): PeriodComparisonSummary = PeriodComparisonSummary(
        previousPeriodLabel = prevLabel,
        salesComparison = makeComparisonMetric("صافي المبيعات", current.netSalesUsd, previous.netSalesUsd),
        purchasesComparison = makeComparisonMetric("إجمالي المشتريات", current.totalPurchasesUsd, previous.totalPurchasesUsd),
        grossProfitComparison = makeComparisonMetric("الربح النقدي المحقق", current.grossProfitUsd, previous.grossProfitUsd),
        netProfitComparison = makeComparisonMetric("صافي الربح النقدي", current.netProfitUsd, previous.netProfitUsd),
        collectedCashComparison = makeComparisonMetric("التحصيل النقدي الفعلي", current.cashReceivedUsd, previous.cashReceivedUsd),
        expensesComparison = makeComparisonMetric("المصاريف التشغيلية", current.operatingExpensesUsd + current.operatingLossesUsd, previous.operatingExpensesUsd + previous.operatingLossesUsd)
    )

    private fun makeKpi(
        key: KpiMetricKey,
        usd: Double,
        prevUsd: Double?,
        rate: Double,
        subtitle: String
    ): KpiCardMetric {
        val deltaPct = if (prevUsd != null && abs(prevUsd) > 0.01) {
            ((usd - prevUsd) / abs(prevUsd)) * 100.0
        } else null
        return KpiCardMetric(
            keyName = key.name,
            titleAr = key.titleAr,
            valueUsd = usd,
            valueSyp = usd * rate,
            prevPeriodUsd = prevUsd,
            deltaPercent = deltaPct,
            subtitle = subtitle
        )
    }

    private data class PeriodCalcResult(
        val grossSalesUsd: Double,
        val discountsUsd: Double,
        val salesReturnsUsd: Double,
        val netSalesUsd: Double,
        val cashSalesUsd: Double,
        val creditSalesUsd: Double,
        val debtCollectionsUsd: Double,
        val cogsUsd: Double,
        val accountingCogsUsd: Double,
        val grossProfitUsd: Double,
        val accountingGrossProfitUsd: Double,
        val realizedProfitFromCashSalesUsd: Double,
        val realizedProfitFromDebtCollectionsUsd: Double,
        val expectedProfitFromCreditUsd: Double,
        val totalPurchasesUsd: Double,
        val operatingExpensesUsd: Double,
        val operatingLossesUsd: Double,
        val netProfitUsd: Double,
        val withdrawalsUsd: Double,
        val cashReceivedUsd: Double,
        val cashPaidUsd: Double,
        val salesSummary: SalesReportSummary,
        val purchaseSummary: PurchaseReportSummary,
        val outflowCategories: List<ExpenseCategoryBreakdown>,
        val moneyMovements: List<MoneyMovementRow>,
        val categoryProfits: List<CategoryProfitMetric> = emptyList(),
        val employeePerformances: List<EmployeePerformanceMetric> = emptyList()
    )

    private fun computePeriodSlice(
        startMillis: Long,
        endMillis: Long,
        ledger: CashProfitLedger,
        customerReceivablesUsd: Double,
        activeProducts: List<ProductEntity>,
        categoryMap: Map<String, CategoryEntity>,
        activeSales: List<SalesInvoiceEntity>,
        activeSalesItems: List<SalesInvoiceItemEntity>,
        activePurchases: List<PurchaseInvoiceEntity>,
        activePurchaseItems: List<PurchaseInvoiceItemEntity>,
        activeReturns: List<ReturnEntity>,
        activePayments: List<PaymentEntity>,
        activeExpenses: List<ExpenseEntity>,
        activeWithdrawals: List<OwnerWithdrawalEntity>,
        users: List<UserEntity>,
        auditLogs: List<AuditLogEntity>,
        rate: Double,
        formulaMode: ProfitFormulaMode
    ): PeriodCalcResult {
        val periodSales = activeSales.filter { it.createdAt in startMillis..endMillis }
        val periodSaleIds = periodSales.map { it.id }.toSet()
        val periodSaleItems = activeSalesItems.filter { it.invoiceId in periodSaleIds }

        val periodPurchases = activePurchases.filter { it.createdAt in startMillis..endMillis }
        val periodPurchaseIds = periodPurchases.map { it.id }.toSet()
        val periodPurchaseItems = activePurchaseItems.filter { it.invoiceId in periodPurchaseIds }

        val periodReturns = activeReturns.filter { it.createdAt in startMillis..endMillis }
        val saleReturns = periodReturns.filter { it.returnType == "SALE_RETURN" }
        val purchaseReturns = periodReturns.filter { it.returnType == "PURCHASE_RETURN" }

        val totals = CashBasisProfitEngine.computePeriodTotals(
            ledger = ledger,
            salesInPeriod = periodSales,
            salesItemsInPeriod = periodSaleItems,
            returnsInPeriod = saleReturns,
            startMillis = startMillis,
            endMillis = endMillis,
            fallbackRate = rate
        )

        val grossSalesUsd = totals.grossSalesUsd
        val discountsUsd = totals.discountsUsd
        val salesReturnsUsd = totals.salesReturnsUsd
        val netSalesUsd = totals.netSalesUsd
        val cogsUsd = totals.realizedCogsUsd
        val grossProfitUsd = totals.realizedGrossProfitUsd
        val cashSalesUsd = totals.cashSalesUsd
        val creditSalesUsd = totals.creditSalesUsd
        val collectedFromCustomersUsd = totals.collectedFromCustomersUsd

        val productById = activeProducts.associateBy { it.id }
        val remainingReturnedByInvProd = ledger.returnedQtyByInvoiceProduct.toMutableMap()
        val prodSalesStats = periodSaleItems.groupBy { it.productId }.mapNotNull { (pid, items) ->
            val prod = productById[pid]
            val catName = prod?.categoryId?.let { categoryMap[it]?.name } ?: "عامة"
            var netQty = 0.0
            var netRev = 0.0
            var netRawCost = 0.0
            var realizedCost = 0.0
            var realizedProf = 0.0
            for (item in items) {
                val key = "${item.invoiceId}:${item.productId}"
                val availRet = remainingReturnedByInvProd[key] ?: 0.0
                val deductedQty = availRet.coerceIn(0.0, item.quantity)
                if (deductedQty > 0.0) {
                    remainingReturnedByInvProd[key] = (availRet - deductedQty).coerceAtLeast(0.0)
                }
                val lineNetQty = (item.quantity - deductedQty).coerceAtLeast(0.0)
                val lineKeepRatio = if (item.quantity > 0.0001) (lineNetQty / item.quantity).coerceIn(0.0, 1.0) else 0.0
                val lineNetRev = item.lineTotalUsd * lineKeepRatio
                val lineNetCost = item.unitCostUsd * lineNetQty
                val cashRatio = CashBasisProfitEngine.realizedRatioForInvoice(ledger, item.invoiceId)

                netQty += lineNetQty
                netRev += lineNetRev
                netRawCost += lineNetCost
                realizedCost += lineNetCost * cashRatio
                realizedProf += (lineNetRev - lineNetCost) * cashRatio
            }
            if (netQty <= 0.0001) return@mapNotNull null
            ProductPerformanceMetric(
                productId = pid,
                sku = prod?.sku ?: "",
                productName = items.firstOrNull()?.productName ?: prod?.name ?: "صنف",
                categoryName = catName,
                unitName = items.firstOrNull()?.unitName ?: prod?.retailUnit ?: "قطعة",
                quantityMoved = netQty,
                revenueOrCostUsd = netRev,
                costUsd = realizedCost,
                profitUsd = realizedProf,
                marginPercent = ProfitEngine.calculateProfitPercent(netRawCost, netRev, formulaMode)
            )
        }
        val topSelling = prodSalesStats.sortedByDescending { it.revenueOrCostUsd }.take(10)
        val leastSelling = prodSalesStats.sortedBy { it.quantityMoved }.take(10)

        // Category Profit Breakdown
        val catRemainingRet = ledger.returnedQtyByInvoiceProduct.toMutableMap()
        data class CatAgg(
            val categoryName: String,
            var qty: Double = 0.0,
            var rev: Double = 0.0,
            var rawCost: Double = 0.0,
            var realizedCogs: Double = 0.0,
            var realizedProfit: Double = 0.0
        )
        val catAggMap = linkedMapOf<String, CatAgg>()
        for (item in periodSaleItems) {
            val prod = productById[item.productId]
            val catId = prod?.categoryId ?: "general"
            val catName = categoryMap[catId]?.name ?: "عامة"
            val key = "${item.invoiceId}:${item.productId}"
            val availRet = catRemainingRet[key] ?: 0.0
            val deductedQty = availRet.coerceIn(0.0, item.quantity)
            if (deductedQty > 0.0) catRemainingRet[key] = (availRet - deductedQty).coerceAtLeast(0.0)
            val lineNetQty = (item.quantity - deductedQty).coerceAtLeast(0.0)
            if (lineNetQty <= 0.0001) continue
            val keepRatio = if (item.quantity > 0.0001) (lineNetQty / item.quantity).coerceIn(0.0, 1.0) else 0.0
            val lineNetRev = item.lineTotalUsd * keepRatio
            val lineNetCost = item.unitCostUsd * lineNetQty
            val cashRatio = CashBasisProfitEngine.realizedRatioForInvoice(ledger, item.invoiceId)

            val agg = catAggMap.getOrPut(catId) { CatAgg(catName) }
            agg.qty += lineNetQty
            agg.rev += lineNetRev
            agg.rawCost += lineNetCost
            agg.realizedCogs += lineNetCost * cashRatio
            agg.realizedProfit += (lineNetRev - lineNetCost) * cashRatio
        }
        val totalCatRev = catAggMap.values.sumOf { it.rev }.coerceAtLeast(0.0001)
        val categoryProfits = catAggMap.entries.map { (catId, agg) ->
            CategoryProfitMetric(
                categoryId = catId,
                categoryName = agg.categoryName,
                soldQuantity = agg.qty,
                revenueUsd = agg.rev,
                cogsUsd = agg.realizedCogs,
                realizedProfitUsd = agg.realizedProfit,
                marginPercent = ProfitEngine.calculateProfitPercent(agg.rawCost, agg.rev, formulaMode),
                sharePercent = (agg.rev / totalCatRev) * 100.0
            )
        }.sortedByDescending { it.realizedProfitUsd }

        // Employee Performance Breakdown (real sales + returns + collections + audit anomalies)
        val userMap = users.filter { !it.isDeleted }.associateBy { it.id }
        val periodLogs = auditLogs.filter { it.createdAt in startMillis..endMillis }
        val periodCollections = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "IN" && !isInitialInvoicePayment(it)
        }
        val salesByUser = periodSales.groupBy { it.userId.ifBlank { "unknown" } }
        val returnsByUser = saleReturns.groupBy { it.userId.ifBlank { "unknown" } }
        val collectionsByUser = periodCollections.groupBy { it.userId.ifBlank { "unknown" } }
        val logsByUser = periodLogs.groupBy { it.userId.ifBlank { "unknown" } }
        val saleItemsByInv = periodSaleItems.groupBy { it.invoiceId }
        val empRetRem = ledger.returnedQtyByInvoiceProduct.toMutableMap()

        val allEmpIds = (salesByUser.keys + returnsByUser.keys + collectionsByUser.keys + logsByUser.keys + userMap.keys)
            .filter { it.isNotBlank() && it != "system" && it != "unknown" }
            .distinct()

        val employeePerformances = allEmpIds.mapNotNull { uid ->
            val u = userMap[uid]
            val uSales = salesByUser[uid].orEmpty()
            val uReturns = returnsByUser[uid].orEmpty()
            val uCollections = collectionsByUser[uid].orEmpty()
            val uLogs = logsByUser[uid].orEmpty()
            if (uSales.isEmpty() && uReturns.isEmpty() && uCollections.isEmpty() && uLogs.isEmpty()) return@mapNotNull null

            val empName = u?.name
                ?: uSales.firstOrNull()?.userName
                ?: uLogs.firstOrNull()?.userName
                ?: "موظف"
            val empRole = u?.role ?: "WORKER"

            var empNetSalesUsd = 0.0
            var empRealizedCostUsd = 0.0
            var empRealizedProfitUsd = 0.0
            var empImmediateCashUsd = 0.0
            var empCreditSalesUsd = 0.0
            var empDiscountUsd = 0.0

            uSales.forEach { inv ->
                val status = ledger.invoiceStatuses[inv.id]
                val netInvTotal = status?.netInvoiceTotalUsd ?: inv.totalUsd
                val cashRatio = CashBasisProfitEngine.realizedRatioForInvoice(ledger, inv.id)
                empNetSalesUsd += netInvTotal
                empImmediateCashUsd += inv.paidUsd
                empCreditSalesUsd += status?.remainingUncollectedUsd ?: inv.remainingUsd
                empDiscountUsd += inv.discountUsd

                saleItemsByInv[inv.id].orEmpty().forEach { item ->
                    val key = "${item.invoiceId}:${item.productId}"
                    val availRet = empRetRem[key] ?: 0.0
                    val dedQty = availRet.coerceIn(0.0, item.quantity)
                    if (dedQty > 0.0) empRetRem[key] = (availRet - dedQty).coerceAtLeast(0.0)
                    val netQty = (item.quantity - dedQty).coerceAtLeast(0.0)
                    val keepRatio = if (item.quantity > 0.0001) (netQty / item.quantity).coerceIn(0.0, 1.0) else 0.0
                    val lineRev = item.lineTotalUsd * keepRatio
                    val lineCost = item.unitCostUsd * netQty
                    empRealizedCostUsd += lineCost * cashRatio
                    empRealizedProfitUsd += (lineRev - lineCost) * cashRatio
                }
            }

            val totalCashCollectedUsd = empImmediateCashUsd + uCollections.sumOf { it.amountUsd }
            val returnsUsd = uReturns.sumOf { it.totalAmountUsd }
            val sensitiveCount = uLogs.count {
                it.severity == "CRITICAL" || it.severity == "WARNING" ||
                    it.actionType.contains("CANCEL") || it.actionType.contains("DELETE") ||
                    it.actionType.contains("PRICE") || it.actionType.contains("STOCKTAKE")
            }
            val unusualCount = uLogs.count { it.isUnusual }

            val evalSummary = when {
                unusualCount > 0 -> "يحتاج مراجعة إدارية ($unusualCount تنبيه غير اعتيادي)"
                uSales.isEmpty() && uLogs.isNotEmpty() -> "عمليات إدارية ومراقبة (${uLogs.size} حركة)"
                empNetSalesUsd > 0.0 && returnsUsd / empNetSalesUsd > 0.2 -> "مرتجعات مرتفعة مقارنة بالمبيعات"
                empNetSalesUsd > 0.0 && empDiscountUsd / empNetSalesUsd > 0.15 -> "نسبة خصومات مرتفعة"
                uSales.isNotEmpty() -> "أداء متوازن ومنضبط ✓"
                else -> "نشاط تحصيل ومتابعة"
            }

            EmployeePerformanceMetric(
                userId = uid,
                userName = empName,
                role = empRole,
                invoiceCount = uSales.size,
                salesUsd = empNetSalesUsd,
                costUsd = empRealizedCostUsd,
                realizedProfitUsd = empRealizedProfitUsd,
                cashCollectedUsd = totalCashCollectedUsd,
                creditSalesUsd = empCreditSalesUsd,
                returnsCount = uReturns.size,
                returnsUsd = returnsUsd,
                discountGivenUsd = empDiscountUsd,
                sensitiveAuditCount = sensitiveCount,
                unusualAuditCount = unusualCount,
                evaluationSummary = evalSummary
            )
        }.sortedByDescending { it.salesUsd + it.cashCollectedUsd }

        val periodEvents = ledger.eventsInRange(startMillis, endMillis)
        val salesByDay = periodSales.groupBy { NumberFormatter.todayDateKey(it.createdAt) }
        val eventsByDay = periodEvents.groupBy { it.dateKey }
        val allDays = (salesByDay.keys + eventsByDay.keys).distinct()
        val bestDays = allDays.map { day ->
            val list = salesByDay[day].orEmpty()
            val evList = eventsByDay[day].orEmpty()
            BestDayMetric(
                dateKey = day,
                invoiceCount = list.size,
                totalSalesUsd = list.sumOf { ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd },
                totalProfitUsd = evList.sumOf { it.realizedProfitUsd }
            )
        }
            .sortedByDescending { it.totalProfitUsd.coerceAtLeast(0.0) + it.totalSalesUsd }
            .take(10)

        val salesSummary = SalesReportSummary(
            invoiceCount = periodSales.size,
            grossSalesUsd = grossSalesUsd,
            netSalesUsd = netSalesUsd,
            cashSalesUsd = cashSalesUsd,
            creditSalesUsd = creditSalesUsd,
            collectedFromCustomersUsd = collectedFromCustomersUsd,
            discountsUsd = discountsUsd,
            returnsUsd = salesReturnsUsd,
            totalCogsUsd = cogsUsd,
            grossProfitUsd = grossProfitUsd,
            topSellingProducts = topSelling,
            leastSellingProducts = leastSelling,
            bestDays = bestDays,
            debtCollectionsInPeriodUsd = totals.debtCollectionsUsd,
            expectedProfitFromCreditUsd = totals.expectedProfitFromCreditUsd,
            realizedProfitFromCashSalesUsd = totals.realizedProfitFromCashSalesUsd,
            realizedProfitFromDebtCollectionsUsd = totals.realizedProfitFromDebtCollectionsUsd
        )

        // Purchases
        val totalPurchasesUsd = periodPurchases.sumOf { it.totalUsd }
        val cashPurchasesPaidUsd = periodPurchases.sumOf { it.paidUsd }
        val remainingPurchasesUsd = periodPurchases.sumOf { it.remainingUsd }
        val supplierDebtPayments = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "OUT" && it.partyType != "CUSTOMER"
        }
        val customerReturnRefunds = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "OUT" && it.partyType == "CUSTOMER"
        }
        val paidToSuppliersUsd = cashPurchasesPaidUsd + supplierDebtPayments.sumOf { it.amountUsd }
        val supplierReturnsUsd = purchaseReturns.sumOf { it.totalAmountUsd }

        val topSuppliers = periodPurchases.groupBy { it.supplierId ?: it.supplierName }
            .map { (key, list) ->
                SupplierSpendMetric(
                    supplierId = list.firstOrNull()?.supplierId ?: key,
                    supplierName = list.firstOrNull()?.supplierName ?: "مورد عام",
                    invoiceCount = list.size,
                    totalPurchasedUsd = list.sumOf { it.totalUsd },
                    paidUsd = list.sumOf { it.paidUsd },
                    remainingUsd = list.sumOf { it.remainingUsd }
                )
            }
            .sortedByDescending { it.totalPurchasedUsd }

        val topPurchasedProducts = periodPurchaseItems.groupBy { it.productId }.map { (pid, items) ->
            val prod = productById[pid]
            val catName = prod?.categoryId?.let { categoryMap[it]?.name } ?: "عامة"
            val qty = items.sumOf { it.quantity }
            val cost = items.sumOf { it.lineTotalUsd }
            ProductPerformanceMetric(
                productId = pid,
                sku = prod?.sku ?: "",
                productName = items.firstOrNull()?.productName ?: prod?.name ?: "صنف",
                categoryName = catName,
                unitName = items.firstOrNull()?.unitName ?: prod?.retailUnit ?: "قطعة",
                quantityMoved = qty,
                revenueOrCostUsd = cost,
                costUsd = cost,
                profitUsd = 0.0,
                marginPercent = 0.0
            )
        }.sortedByDescending { it.revenueOrCostUsd }.take(10)

        val purchaseSummary = PurchaseReportSummary(
            invoiceCount = periodPurchases.size,
            totalPurchasesUsd = totalPurchasesUsd,
            cashPurchasesUsd = cashPurchasesPaidUsd,
            creditPurchasesUsd = remainingPurchasesUsd,
            paidToSuppliersUsd = paidToSuppliersUsd,
            remainingToSuppliersUsd = remainingPurchasesUsd,
            supplierReturnsUsd = supplierReturnsUsd,
            purchasedGoodsCostUsd = (totalPurchasesUsd - supplierReturnsUsd).coerceAtLeast(0.0),
            topSuppliers = topSuppliers,
            topPurchasedProducts = topPurchasedProducts
        )

        // Expenses & Owner Withdrawals ("أين ذهبت الأموال؟")
        val periodExpenses = activeExpenses.filter { it.expenseDateAt in startMillis..endMillis }
        val periodWithdrawals = activeWithdrawals.filter { it.withdrawalDateAt in startMillis..endMillis }

        val opExpUsd = periodExpenses.filter { !it.isOperatingLoss }.sumOf { it.amountUsd }
        val opLossUsd = periodExpenses.filter { it.isOperatingLoss }.sumOf { it.amountUsd }
        val netProfitUsd = ProfitEngine.calculateMonthlyNetProfit(grossProfitUsd, opExpUsd, opLossUsd)
        val withdrawalsUsd = periodWithdrawals.sumOf { it.amountUsd }

        val movements = buildList {
            periodExpenses.forEach { e ->
                add(
                    MoneyMovementRow(
                        id = e.id,
                        type = if (e.isOperatingLoss) "LOSS" else "EXPENSE",
                        category = MoneyOutflowCategories.normalizeCategory(e.category),
                        amountOriginal = e.amountOriginal,
                        currency = e.currency,
                        amountUsd = e.amountUsd,
                        amountSyp = e.amountUsd * rate,
                        paymentMethod = e.paymentMethod,
                        recordedByName = e.recordedByName,
                        note = e.note,
                        attachmentName = e.attachmentName,
                        timestamp = e.expenseDateAt
                    )
                )
            }
            periodWithdrawals.forEach { w ->
                add(
                    MoneyMovementRow(
                        id = w.id,
                        type = "WITHDRAWAL",
                        category = "سحب شخصي للمالك",
                        amountOriginal = w.amountOriginal,
                        currency = w.currency,
                        amountUsd = w.amountUsd,
                        amountSyp = w.amountUsd * rate,
                        paymentMethod = w.paymentMethod,
                        recordedByName = w.recordedByName,
                        note = w.note,
                        attachmentName = null,
                        timestamp = w.withdrawalDateAt
                    )
                )
            }
        }.sortedByDescending { it.timestamp }

        val totalOutflowsForCats = movements.sumOf { it.amountUsd }.coerceAtLeast(0.0001)
        val byCategory = movements.groupBy { it.category }
        val outflowCategories = MoneyOutflowCategories.ALL.map { cat ->
            val list = byCategory[cat].orEmpty()
            val sumUsd = list.sumOf { it.amountUsd }
            ExpenseCategoryBreakdown(
                category = cat,
                totalUsd = sumUsd,
                totalSyp = sumUsd * rate,
                sharePercent = if (movements.isEmpty()) 0.0 else (sumUsd / totalOutflowsForCats) * 100.0,
                count = list.size,
                isWithdrawal = cat == "سحب شخصي للمالك"
            )
        }.filter { it.count > 0 || it.totalUsd > 0.0 }
            .ifEmpty {
                MoneyOutflowCategories.ALL.map { cat ->
                    ExpenseCategoryBreakdown(cat, 0.0, 0.0, 0.0, 0, cat == "سحب شخصي للمالك")
                }
            }

        val cashPaidUsd = cashPurchasesPaidUsd +
            supplierDebtPayments.sumOf { it.amountUsd } +
            customerReturnRefunds.sumOf { it.amountUsd } +
            opExpUsd + opLossUsd + withdrawalsUsd

        return PeriodCalcResult(
            grossSalesUsd = grossSalesUsd,
            discountsUsd = discountsUsd,
            salesReturnsUsd = salesReturnsUsd,
            netSalesUsd = netSalesUsd,
            cashSalesUsd = cashSalesUsd,
            creditSalesUsd = creditSalesUsd,
            debtCollectionsUsd = totals.debtCollectionsUsd,
            cogsUsd = cogsUsd,
            accountingCogsUsd = totals.totalAccountingCogsUsd,
            grossProfitUsd = grossProfitUsd,
            accountingGrossProfitUsd = totals.totalAccountingProfitUsd,
            realizedProfitFromCashSalesUsd = totals.realizedProfitFromCashSalesUsd,
            realizedProfitFromDebtCollectionsUsd = totals.realizedProfitFromDebtCollectionsUsd,
            expectedProfitFromCreditUsd = totals.expectedProfitFromCreditUsd,
            totalPurchasesUsd = totalPurchasesUsd,
            operatingExpensesUsd = opExpUsd,
            operatingLossesUsd = opLossUsd,
            netProfitUsd = netProfitUsd,
            withdrawalsUsd = withdrawalsUsd,
            cashReceivedUsd = collectedFromCustomersUsd,
            cashPaidUsd = cashPaidUsd,
            salesSummary = salesSummary,
            purchaseSummary = purchaseSummary,
            outflowCategories = outflowCategories,
            moneyMovements = movements,
            categoryProfits = categoryProfits,
            employeePerformances = employeePerformances
        )
    }

    private fun computeCumulativeCashUpTo(
        endMillis: Long,
        activeSales: List<SalesInvoiceEntity>,
        activePurchases: List<PurchaseInvoiceEntity>,
        activePayments: List<PaymentEntity>,
        activeExpenses: List<ExpenseEntity>,
        activeWithdrawals: List<OwnerWithdrawalEntity>,
        activeCapital: List<CapitalEntity>
    ): Double {
        val capIn = activeCapital.filter { it.createdAt <= endMillis && it.entryType != "REDUCTION" }.sumOf { it.amountUsd }
        val capOut = activeCapital.filter { it.createdAt <= endMillis && it.entryType == "REDUCTION" }.sumOf { it.amountUsd }
        val salesIn = activeSales.filter { it.createdAt <= endMillis }.sumOf { it.paidUsd }
        val debtIn = activePayments.filter {
            it.createdAt <= endMillis && it.direction == "IN" && !isInitialInvoicePayment(it)
        }.sumOf { it.amountUsd }
        val purOut = activePurchases.filter { it.createdAt <= endMillis }.sumOf { it.paidUsd }
        val debtOut = activePayments.filter {
            it.createdAt <= endMillis && it.direction == "OUT"
        }.sumOf { it.amountUsd }
        val expOut = activeExpenses.filter { it.expenseDateAt <= endMillis }.sumOf { it.amountUsd }
        val withOut = activeWithdrawals.filter { it.withdrawalDateAt <= endMillis }.sumOf { it.amountUsd }

        return (capIn + salesIn + debtIn) - (capOut + purOut + debtOut + expOut + withOut)
    }

    private fun computeCashFlowStatement(
        startMillis: Long,
        endMillis: Long,
        activeSales: List<SalesInvoiceEntity>,
        activePurchases: List<PurchaseInvoiceEntity>,
        activePayments: List<PaymentEntity>,
        activeExpenses: List<ExpenseEntity>,
        activeWithdrawals: List<OwnerWithdrawalEntity>,
        activeCapital: List<CapitalEntity>,
        cashClosings: List<CashClosingEntity>,
        rate: Double
    ): CashFlowStatement {
        val openingCash = computeCumulativeCashUpTo(
            endMillis = startMillis - 1L,
            activeSales = activeSales,
            activePurchases = activePurchases,
            activePayments = activePayments,
            activeExpenses = activeExpenses,
            activeWithdrawals = activeWithdrawals,
            activeCapital = activeCapital
        )

        val capAdd = activeCapital.filter { it.createdAt in startMillis..endMillis && it.entryType != "REDUCTION" }.sumOf { it.amountUsd }
        val capRed = activeCapital.filter { it.createdAt in startMillis..endMillis && it.entryType == "REDUCTION" }.sumOf { it.amountUsd }
        val cashSales = activeSales.filter { it.createdAt in startMillis..endMillis }.sumOf { it.paidUsd }
        val debtIn = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "IN" && !isInitialInvoicePayment(it)
        }.sumOf { it.amountUsd }
        val cashPur = activePurchases.filter { it.createdAt in startMillis..endMillis }.sumOf { it.paidUsd }
        val supplierDebtOut = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "OUT" && it.partyType != "CUSTOMER"
        }.sumOf { it.amountUsd }
        val customerRefundsOut = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "OUT" && it.partyType == "CUSTOMER"
        }.sumOf { it.amountUsd }
        val expOut = activeExpenses.filter { it.expenseDateAt in startMillis..endMillis }.sumOf { it.amountUsd }
        val withOut = activeWithdrawals.filter { it.withdrawalDateAt in startMillis..endMillis }.sumOf { it.amountUsd }

        val totalIn = cashSales + debtIn + capAdd
        val totalOut = cashPur + supplierDebtOut + customerRefundsOut + expOut + withOut + capRed
        val netFlow = totalIn - totalOut
        val closingCash = openingCash + netFlow
        val latestClosing = cashClosings.maxByOrNull { it.createdAt }

        val lines = buildList {
            add(CashFlowLine("المبيعات النقدية والدفعات الفورية", cashSales, cashSales * rate, true))
            add(CashFlowLine("تحصيل الديون من الزبائن", debtIn, debtIn * rate, true))
            add(CashFlowLine("إضافات رأس المال النقدية", capAdd, capAdd * rate, true))
            add(CashFlowLine("المشتريات النقدية المدفوعة", cashPur, cashPur * rate, false))
            add(CashFlowLine("المدفوعات وسداد ديون الموردين", supplierDebtOut, supplierDebtOut * rate, false))
            if (customerRefundsOut > 0.005) {
                add(CashFlowLine("رديات ومرتجعات مبيعات نقدية", customerRefundsOut, customerRefundsOut * rate, false))
            }
            add(CashFlowLine("المصاريف التشغيلية المدفوعة", expOut, expOut * rate, false))
            add(CashFlowLine("السحوبات الشخصية للمالك", withOut, withOut * rate, false))
            add(CashFlowLine("تخفيضات رأس المال", capRed, capRed * rate, false))
        }

        return CashFlowStatement(
            openingCashUsd = openingCash,
            cashSalesReceivedUsd = cashSales,
            customerDebtCollectionsUsd = debtIn,
            capitalAdditionsCashUsd = capAdd,
            totalInflowsUsd = totalIn,
            cashPurchasesPaidUsd = cashPur,
            supplierDebtPaymentsUsd = supplierDebtOut,
            customerReturnRefundsUsd = customerRefundsOut,
            operatingExpensesPaidUsd = expOut,
            ownerWithdrawalsUsd = withOut,
            capitalReductionsUsd = capRed,
            totalOutflowsUsd = totalOut,
            netPeriodCashFlowUsd = netFlow,
            closingCashUsd = closingCash,
            latestClosingActualUsd = latestClosing?.actualCountedUsd,
            latestClosingVarianceUsd = latestClosing?.varianceUsd,
            lines = lines
        )
    }

    private fun buildChartBundle(
        window: PeriodWindow,
        ledger: CashProfitLedger,
        activeProducts: List<ProductEntity>,
        categoryMap: Map<String, CategoryEntity>,
        activeSales: List<SalesInvoiceEntity>,
        activePurchases: List<PurchaseInvoiceEntity>,
        activeExpenses: List<ExpenseEntity>,
        activeWithdrawals: List<OwnerWithdrawalEntity>,
        periodCalc: PeriodCalcResult,
        cashFlow: CashFlowStatement,
        customerReceivablesUsd: Double,
        supplierPayablesUsd: Double,
        rate: Double,
        categoryValuationOverride: Map<String, Double>? = null
    ): ComprehensiveChartBundle {
        // Group last 6 months trend
        val cal = Calendar.getInstance()
        val last6Months = (5 downTo 0).map { offset ->
            cal.timeInMillis = window.endMillis
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, -offset)
            monthFmt.format(Date(cal.timeInMillis))
        }

        val salesByMonth = activeSales.groupBy { monthFmt.format(Date(it.createdAt)) }
        val purByMonth = activePurchases.groupBy { monthFmt.format(Date(it.createdAt)) }
        val expByMonth = activeExpenses.groupBy { monthFmt.format(Date(it.expenseDateAt)) }
        val cashEventsByMonth = ledger.events.groupBy { monthFmt.format(Date(it.timestamp)) }

        val salesVsPurchases = last6Months.map { mKey ->
            ChartDataPoint(
                label = mKey.substringAfter('-'),
                primaryValue = salesByMonth[mKey].orEmpty().sumOf { ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd },
                secondaryValue = purByMonth[mKey].orEmpty().sumOf { it.totalUsd }
            )
        }
        val grossVsNetProfit = last6Months.map { mKey ->
            val gross = cashEventsByMonth[mKey].orEmpty().sumOf { it.realizedProfitUsd }
            val exp = expByMonth[mKey].orEmpty().sumOf { it.amountUsd }
            ChartDataPoint(
                label = mKey.substringAfter('-'),
                primaryValue = gross,
                secondaryValue = gross - exp
            )
        }
        val monthlyProfitTrend = grossVsNetProfit.map {
            ChartDataPoint(label = it.label, primaryValue = it.secondaryValue)
        }

        val expensesDistribution = periodCalc.outflowCategories
            .filter { it.totalUsd > 0.0 }
            .sortedByDescending { it.totalUsd }
            .map { ChartDataPoint(label = it.category, primaryValue = it.totalUsd) }

        val cashInVsOut = listOf(
            ChartDataPoint("التدفقات الداخلة", cashFlow.totalInflowsUsd, 0.0),
            ChartDataPoint("التدفقات الخارجة", cashFlow.totalOutflowsUsd, 0.0),
            ChartDataPoint("صافي الصندوق", cashFlow.closingCashUsd.coerceAtLeast(0.0), 0.0)
        )

        val inventoryByCategory = if (categoryValuationOverride != null) {
            categoryValuationOverride.map { (cid, valUsd) ->
                val catName = categoryMap[cid]?.name ?: "أخرى"
                ChartDataPoint(label = catName, primaryValue = valUsd)
            }.sortedByDescending { it.primaryValue }
        } else {
            activeProducts.groupBy { it.categoryId }
                .map { (cid, prods) ->
                    val catName = categoryMap[cid]?.name ?: "أخرى"
                    val valUsd = prods.sumOf { prod ->
                        val cost = CurrencyConverter.toUsd(prod.purchasePrice, CurrencyCode.fromCode(prod.purchaseCurrency), rate)
                        prod.quantity.coerceAtLeast(0.0) * cost
                    }
                    ChartDataPoint(label = catName, primaryValue = valUsd)
                }.sortedByDescending { it.primaryValue }
        }

        val topProductsSales = periodCalc.salesSummary.topSellingProducts.take(6).map {
            ChartDataPoint(label = it.productName.take(14), primaryValue = it.revenueOrCostUsd, secondaryValue = it.profitUsd)
        }

        val receivablesVsPayables = listOf(
            ChartDataPoint("ديون الزبائن لنا", customerReceivablesUsd),
            ChartDataPoint("ديون الموردين علينا", supplierPayablesUsd)
        )

        return ComprehensiveChartBundle(
            salesVsPurchases = salesVsPurchases,
            grossVsNetProfit = grossVsNetProfit,
            expensesDistribution = expensesDistribution,
            cashInVsOut = cashInVsOut,
            inventoryByCategory = inventoryByCategory,
            topProductsSales = topProductsSales,
            monthlyProfitTrend = monthlyProfitTrend,
            receivablesVsPayables = receivablesVsPayables
        )
    }

    private fun generateSmartArabicInsights(
        periodCalc: PeriodCalcResult,
        prevCalc: PeriodCalcResult,
        cashFlow: CashFlowStatement,
        capitalSheet: CapitalBalanceSheet,
        lowStockCount: Int,
        reorderCount: Int,
        stagnantCount: Int,
        rate: Double,
        usdSymbol: String = NumberFormatter.customUsdSymbol,
        localSymbol: String = NumberFormatter.customLocalSymbol
    ): List<String> = buildList {
        fun fmtUsd(v: Double) = NumberFormatter.formatCurrency(v, CurrencyCode.USD, usdSymbol = usdSymbol, localSymbol = localSymbol)
        if (prevCalc.netSalesUsd > 0.0) {
            val delta = ((periodCalc.netSalesUsd - prevCalc.netSalesUsd) / prevCalc.netSalesUsd) * 100.0
            val dir = if (delta >= 0) "ارتفعت" else "انخفضت"
            add("$dir المبيعات الصافية بنسبة ${NumberFormatter.formatNumber(abs(delta), 1)}% مقارنة بالفترة السابقة (${fmtUsd(periodCalc.netSalesUsd)}).")
        } else if (periodCalc.netSalesUsd > 0.0) {
            add("سجّل المتجر مبيعات صافية بقيمة ${NumberFormatter.formatDualCurrency(periodCalc.netSalesUsd, rate, usdSymbol = usdSymbol, localSymbol = localSymbol)} في هذه الفترة.")
        }

        if (periodCalc.creditSalesUsd > 0.0) {
            add("تنبيه المبيعات الآجلة (الديون): تم بيع ${fmtUsd(periodCalc.creditSalesUsd)} بالدين خلال الفترة؛ لا يُحسب غير المحصّل في الصندوق أو الربح النقدي الحقيقي حتى يسدد الزبائن.")
        }
        if (periodCalc.expectedProfitFromCreditUsd > 0.0) {
            add("ربح متوقع مؤجل غير محصّل: ${fmtUsd(periodCalc.expectedProfitFromCreditUsd)} ضمن ديون العملاء (${fmtUsd(capitalSheet.customerReceivablesUsd)}) وسيتحول إلى ربح نقدي حقيقي فور التحصيل.")
        }
        if (periodCalc.debtCollectionsUsd > 0.0) {
            add("تحصيل ديون الفترة: تم قبض ${fmtUsd(periodCalc.debtCollectionsUsd)} من الزبائن، وتحقق منها ربح نقدي فعلي بقيمة ${fmtUsd(periodCalc.realizedProfitFromDebtCollectionsUsd)}.")
        }

        if (periodCalc.netProfitUsd > 0.0 && periodCalc.withdrawalsUsd > periodCalc.netProfitUsd) {
            add("تنبيه سيولة: المسحوبات الشخصية (${fmtUsd(periodCalc.withdrawalsUsd)}) تجاوزت صافي الربح النقدي الحقيقي للفترة (${fmtUsd(periodCalc.netProfitUsd)}).")
        } else if (periodCalc.netProfitUsd < 0.0) {
            add("تحذير محاسبي: الفترة تسجّل صافي خسارة نقدية قدرها ${fmtUsd(abs(periodCalc.netProfitUsd))} نتيجة تجاوز المصاريف للربح النقدي المحقق.")
        } else if (periodCalc.netProfitUsd > 0.0) {
            add("صافي الربح النقدي الحقيقي المحقق إيجابي: ${fmtUsd(periodCalc.netProfitUsd)} بعد تغطية المصاريف التشغيلية.")
        }

        if (lowStockCount > 0 || reorderCount > 0) {
            add("المستودع: يوجد $lowStockCount صنف نافد الكمية و$reorderCount صنف وصل لحد إعادة الطلب.")
        }
        if (stagnantCount > 0) {
            add("مخزون راكد: $stagnantCount صنف متوفر بالمستودع لم يُسجّل حركة بيع خلال آخر 30 يوماً.")
        }
        if (capitalSheet.customerReceivablesUsd > capitalSheet.cashBalanceUsd * 1.5 && capitalSheet.customerReceivablesUsd > 50.0) {
            add("نسبة الديون على الزبائن (${fmtUsd(capitalSheet.customerReceivablesUsd)}) مرتفعة مقارنة برصيد الصندوق، يُنصح بتكثيف التحصيل.")
        }
        if (cashFlow.netPeriodCashFlowUsd < 0.0) {
            add("صافي التدفق النقدي للفترة سالب (${fmtUsd(cashFlow.netPeriodCashFlowUsd)}) بسبب ارتفاع المدفوعات والمشتريات مقارنة بالمقبوضات.")
        }
    }

    /**
     * Produces full drill-down operation list for any of the 14 KPI cards.
     */
    fun buildKpiDrillDown(
        metricKey: KpiMetricKey,
        dataset: FinancialDatasetInput,
        window: PeriodWindow
    ): KpiDrillDownDetail {
        val rate = dataset.currentExchangeRate.takeIf { it > 0.0 } ?: 13500.0
        val start = window.startMillis
        val end = window.endMillis
        val activeSales = dataset.salesInvoices.filter { !it.isDeleted && !it.isCancelled }
        val activePurchases = dataset.purchaseInvoices.filter { !it.isDeleted && !it.isCancelled }
        val activeReturns = dataset.returns.filter { !it.isDeleted }
        val activePayments = dataset.payments.filter { !it.isDeleted }
        val activeDebts = dataset.debts.filter { !it.isDeleted }
        val activeExpenses = dataset.expenses.filter { !it.isDeleted }
        val activeWithdrawals = dataset.withdrawals.filter { !it.isDeleted }
        val activeProducts = dataset.products.filter { !it.isDeleted }
        val activeCapital = dataset.capitalEntries.filter { !it.isDeleted }
        val activeOtherAssets = dataset.otherAssets.filter { !it.isDeleted }

        val rows: List<KpiDrillDownRow>
        val formulaNote: String
        val totalUsd: Double

        when (metricKey) {
            KpiMetricKey.TOTAL_SALES -> {
                val list = activeSales.filter { it.createdAt in start..end }
                val rateByDate = AccountingAnalyticsCalculator.buildRateLookupByDate(dataset.rateHistory, rate)
                val ledger = CashBasisProfitEngine.buildLedger(
                    salesInvoices = activeSales,
                    salesItems = dataset.salesItems.filter { !it.isDeleted },
                    returns = activeReturns,
                    payments = activePayments,
                    debts = activeDebts,
                    rateByDate = rateByDate,
                    fallbackRate = rate
                )
                totalUsd = list.sumOf { ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd }
                formulaNote = "صافي فواتير المبيع النشطة بعد خصم الفاتورة والمرتجعات."
                rows = list.map { inv ->
                    val netUsd = ledger.invoiceStatuses[inv.id]?.netInvoiceTotalUsd ?: inv.totalUsd
                    KpiDrillDownRow(
                        id = inv.id,
                        title = "فاتورة بيع #${inv.invoiceNumber} — ${inv.customerName}",
                        subtitle = "المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD)} | البائع: ${inv.userName}",
                        amountUsd = netUsd,
                        amountSyp = netUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(inv.createdAt),
                        badge = ledger.invoiceStatuses[inv.id]?.effectivePaymentStatus ?: inv.paymentStatus,
                        targetType = "SALE_INVOICE",
                        targetId = inv.id
                    )
                }
            }
            KpiMetricKey.TOTAL_PURCHASES -> {
                val list = activePurchases.filter { it.createdAt in start..end }
                totalUsd = list.sumOf { it.totalUsd }
                formulaNote = "إجمالي فواتير الشراء المضافة للمستودع بتكلفة المتوسط المرجح المتحرك."
                rows = list.map { inv ->
                    KpiDrillDownRow(
                        id = inv.id,
                        title = "فاتورة شراء #${inv.invoiceNumber} — ${inv.supplierName}",
                        subtitle = "المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD)} | المتبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD)}",
                        amountUsd = inv.totalUsd,
                        amountSyp = inv.totalUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(inv.createdAt),
                        badge = inv.paymentStatus,
                        targetType = "PURCHASE_INVOICE",
                        targetId = inv.id
                    )
                }
            }
            KpiMetricKey.GROSS_PROFIT, KpiMetricKey.NET_PROFIT -> {
                val rateByDate = AccountingAnalyticsCalculator.buildRateLookupByDate(dataset.rateHistory, rate)
                val activeSalesItems = dataset.salesItems.filter { !it.isDeleted }
                val ledger = CashBasisProfitEngine.buildLedger(
                    salesInvoices = activeSales,
                    salesItems = activeSalesItems,
                    returns = activeReturns,
                    payments = activePayments,
                    debts = activeDebts,
                    rateByDate = rateByDate,
                    fallbackRate = rate
                )
                val cashEvents = ledger.eventsInRange(start, end)
                val exp = activeExpenses.filter { it.expenseDateAt in start..end }
                val gross = cashEvents.sumOf { it.realizedProfitUsd }
                val expSum = exp.sumOf { it.amountUsd }
                totalUsd = if (metricKey == KpiMetricKey.GROSS_PROFIT) gross else gross - expSum
                formulaNote = if (metricKey == KpiMetricKey.GROSS_PROFIT) {
                    "الربح النقدي المحقق = ربح المبالغ المحصّلة فعلياً فقط (نقدي + تحصيل الديون بنسبة السداد من التكلفة والربح دون احتساب الديون غير المحصلة)."
                } else {
                    "صافي الربح النقدي الحقيقي = الربح النقدي المحقق - المصاريف التشغيلية والخسائر (لا يشمل المسحوبات الشخصية ولا الديون غير المحصلة)."
                }
                rows = cashEvents.sortedByDescending { it.timestamp }.map { ev ->
                    val title = when {
                        ev.invoiceNumber != null && ev.isDebtCollection ->
                            "ربح تحصيل دين فاتورة #${ev.invoiceNumber} — ${ev.partyName}"
                        ev.invoiceNumber != null ->
                            "ربح مبيع نقدي فاتورة #${ev.invoiceNumber} — ${ev.partyName}"
                        else ->
                            "تحصيل دين سابق غير مرتبط بفاتورة — ${ev.partyName}"
                    }
                    val badge = if (ev.isDebtCollection) {
                        if (ev.invoiceId != null) "تحصيل دين" else "دين سابق"
                    } else "مبيع نقدي"
                    KpiDrillDownRow(
                        id = ev.id,
                        title = title,
                        subtitle = "المحصّل: ${NumberFormatter.formatCurrency(ev.cashCollectedUsd, CurrencyCode.USD)} | تكلفة محققة: ${NumberFormatter.formatCurrency(ev.realizedCostUsd, CurrencyCode.USD)}",
                        amountUsd = ev.realizedProfitUsd,
                        amountSyp = ev.realizedProfitSyp,
                        dateLabel = NumberFormatter.formatDateTime(ev.timestamp),
                        badge = badge,
                        targetType = if (ev.invoiceId != null) "SALE_INVOICE" else "PAYMENT",
                        targetId = ev.invoiceId ?: ev.id
                    )
                } + if (metricKey == KpiMetricKey.NET_PROFIT) {
                    exp.map { e ->
                        KpiDrillDownRow(
                            id = e.id,
                            title = "(-) ${MoneyOutflowCategories.normalizeCategory(e.category)}",
                            subtitle = e.note ?: "مصروف تشغيلي",
                            amountUsd = -e.amountUsd,
                            amountSyp = -e.amountUsd * rate,
                            dateLabel = NumberFormatter.formatDateTime(e.expenseDateAt),
                            badge = "خصم مصروف",
                            targetType = "EXPENSE",
                            targetId = e.id
                        )
                    }
                } else emptyList()
            }
            KpiMetricKey.OPERATING_EXPENSES -> {
                val list = activeExpenses.filter { it.expenseDateAt in start..end }
                totalUsd = list.sumOf { it.amountUsd }
                formulaNote = "جميع المصاريف التشغيلية والخسائر المسجلة في الفترة (مفصولة عن المسحوبات الشخصية)."
                rows = list.map { e ->
                    KpiDrillDownRow(
                        id = e.id,
                        title = MoneyOutflowCategories.normalizeCategory(e.category),
                        subtitle = "${e.note ?: "بدون ملاحظة"} • ${e.recordedByName}",
                        amountUsd = e.amountUsd,
                        amountSyp = e.amountUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(e.expenseDateAt),
                        badge = if (e.isOperatingLoss) "خسارة" else "مصروف",
                        targetType = "EXPENSE",
                        targetId = e.id
                    )
                }
            }
            KpiMetricKey.OWNER_WITHDRAWALS -> {
                val list = activeWithdrawals.filter { it.withdrawalDateAt in start..end }
                totalUsd = list.sumOf { it.amountUsd }
                formulaNote = "السحوبات الشخصية للمالك تؤثر على الصندوق وحقوق الملكية ولا تُحسب مصروفاً تشغيلياً."
                rows = list.map { w ->
                    KpiDrillDownRow(
                        id = w.id,
                        title = "سحب شخصي للمالك",
                        subtitle = "${w.note ?: "بدون ملاحظة"} • ${w.recordedByName}",
                        amountUsd = w.amountUsd,
                        amountSyp = w.amountUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(w.withdrawalDateAt),
                        badge = w.paymentMethod,
                        targetType = "WITHDRAWAL",
                        targetId = w.id
                    )
                }
            }
            KpiMetricKey.CASH_RECEIVED -> {
                val cashSales = activeSales.filter { it.createdAt in start..end && it.paidUsd > 0.0 }
                val debtCollections = activePayments.filter { it.createdAt in start..end && it.direction == "IN" && !isInitialInvoicePayment(it) }
                totalUsd = cashSales.sumOf { it.paidUsd } + debtCollections.sumOf { it.amountUsd }
                formulaNote = "مجموع الدفعات الفورية في فواتير البيع + دفعات تحصيل ديون الزبائن (دون أي تكرار)."
                rows = (cashSales.map { inv ->
                    KpiDrillDownRow(
                        id = inv.id,
                        title = "مقبوض فاتورة بيع #${inv.invoiceNumber}",
                        subtitle = inv.customerName,
                        amountUsd = inv.paidUsd,
                        amountSyp = inv.paidUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(inv.createdAt),
                        badge = "مبيع نقدي",
                        targetType = "SALE_INVOICE",
                        targetId = inv.id
                    )
                } + debtCollections.map { p ->
                    KpiDrillDownRow(
                        id = p.id,
                        title = "تحصيل دين: ${p.partyName}",
                        subtitle = p.note ?: "سداد دين زبون",
                        amountUsd = p.amountUsd,
                        amountSyp = p.amountUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(p.createdAt),
                        badge = "تحصيل دين",
                        targetType = "PAYMENT",
                        targetId = p.id
                    )
                }).sortedByDescending { it.dateLabel }
            }
            KpiMetricKey.CASH_PAID -> {
                val cashPur = activePurchases.filter { it.createdAt in start..end && it.paidUsd > 0.0 }
                val outPayments = activePayments.filter { it.createdAt in start..end && it.direction == "OUT" }
                val exps = activeExpenses.filter { it.expenseDateAt in start..end }
                val withs = activeWithdrawals.filter { it.withdrawalDateAt in start..end }
                totalUsd = cashPur.sumOf { it.paidUsd } + outPayments.sumOf { it.amountUsd } + exps.sumOf { it.amountUsd } + withs.sumOf { it.amountUsd }
                formulaNote = "مجموع النقد الخارج على المشتريات وسداد الموردين ورديات المرتجعات والمصاريف والسحوبات."
                rows = cashPur.map { inv ->
                    KpiDrillDownRow(inv.id, "دفع فاتورة شراء #${inv.invoiceNumber}", inv.supplierName, inv.paidUsd, inv.paidUsd * rate, NumberFormatter.formatDateTime(inv.createdAt), "شراء نقدي", "PURCHASE_INVOICE", inv.id)
                } + outPayments.map { p ->
                    val title = if (p.partyType == "CUSTOMER") "رد نقدي مرتجع: ${p.partyName}" else "سداد مورد: ${p.partyName}"
                    val badge = if (p.partyType == "CUSTOMER") "رد مرتجع" else "سداد"
                    KpiDrillDownRow(p.id, title, p.note ?: "دفعة صادرة", p.amountUsd, p.amountUsd * rate, NumberFormatter.formatDateTime(p.createdAt), badge, "PAYMENT", p.id)
                } + exps.map { e ->
                    KpiDrillDownRow(e.id, "مصروف: ${e.category}", e.note ?: "", e.amountUsd, e.amountUsd * rate, NumberFormatter.formatDateTime(e.expenseDateAt), "مصروف", "EXPENSE", e.id)
                } + withs.map { w ->
                    KpiDrillDownRow(w.id, "سحب شخصي للمالك", w.note ?: "", w.amountUsd, w.amountUsd * rate, NumberFormatter.formatDateTime(w.withdrawalDateAt), "سحب", "WITHDRAWAL", w.id)
                }
            }
            KpiMetricKey.CUSTOMER_RECEIVABLES -> {
                val list = activeDebts.filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" }
                totalUsd = list.sumOf { it.remainingAmountUsd }
                formulaNote = "جميع الذمم المدينة المفتوحة والجزئية المستحقة على الزبائن."
                rows = list.map { d ->
                    KpiDrillDownRow(d.id, d.partyName, "الأصل: ${NumberFormatter.formatCurrency(d.originalAmountUsd, CurrencyCode.USD)} | المدفوع: ${NumberFormatter.formatCurrency(d.paidAmountUsd, CurrencyCode.USD)}", d.remainingAmountUsd, d.remainingAmountUsd * rate, NumberFormatter.formatDateTime(d.createdAt), d.status, "DEBT", d.id)
                }
            }
            KpiMetricKey.SUPPLIER_PAYABLES -> {
                val list = activeDebts.filter { it.partyType == "SUPPLIER" && it.status != "SETTLED" }
                totalUsd = list.sumOf { it.remainingAmountUsd }
                formulaNote = "جميع الذمم الدائنة المستحقة للموردين."
                rows = list.map { d ->
                    KpiDrillDownRow(d.id, d.partyName, "الأصل: ${NumberFormatter.formatCurrency(d.originalAmountUsd, CurrencyCode.USD)} | المسدد: ${NumberFormatter.formatCurrency(d.paidAmountUsd, CurrencyCode.USD)}", d.remainingAmountUsd, d.remainingAmountUsd * rate, NumberFormatter.formatDateTime(d.createdAt), d.status, "DEBT", d.id)
                }
            }
            KpiMetricKey.CASH_BALANCE -> {
                totalUsd = computeCumulativeCashUpTo(Long.MAX_VALUE, activeSales, activePurchases, activePayments, activeExpenses, activeWithdrawals, activeCapital)
                formulaNote = "رصيد الصندوق = (رأس المال المضاف + المقبوضات) - (تخفيض رأس المال + المدفوعات + المصاريف + السحوبات)."
                val recentIn = activeSales.filter { it.paidUsd > 0.0 }.take(15).map {
                    KpiDrillDownRow(it.id, "+ فاتورة بيع #${it.invoiceNumber}", it.customerName, it.paidUsd, it.paidUsd * rate, NumberFormatter.formatDateTime(it.createdAt), "دخل", "SALE_INVOICE", it.id)
                }
                val recentOut = activeExpenses.take(15).map {
                    KpiDrillDownRow(it.id, "- ${it.category}", it.note ?: "مصروف", -it.amountUsd, -it.amountUsd * rate, NumberFormatter.formatDateTime(it.expenseDateAt), "خرج", "EXPENSE", it.id)
                }
                rows = recentIn + recentOut
            }
            KpiMetricKey.INVENTORY_VALUE -> {
                val summary = dataset.inventorySummaryOverride
                val scored = activeProducts.map { p ->
                    val unitCost = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                    p to (p.quantity.coerceAtLeast(0.0) * unitCost)
                }.sortedByDescending { it.second }
                totalUsd = summary?.totalCostUsd ?: scored.sumOf { it.second }
                formulaNote = "قيمة المخزون الحالي بسعر التكلفة = مجموع (الكمية المتوفرة × المتوسط المرجح للتكلفة)."
                rows = scored.take(60).map { (p, valUsd) ->
                    val bcPart = p.barcode?.takeIf { it.isNotBlank() }?.let { " | باركود: $it" }.orEmpty()
                    KpiDrillDownRow(p.id, p.name, "الكمية: ${NumberFormatter.formatNumber(p.quantity, 1)} ${p.retailUnit}$bcPart", valUsd, valUsd * rate, NumberFormatter.formatDateTime(p.updatedAt), p.retailUnit, "PRODUCT", p.id)
                }
            }
            KpiMetricKey.TOTAL_CAPITAL -> {
                val summary = dataset.inventorySummaryOverride
                val invVal = summary?.totalCostUsd ?: activeProducts.sumOf { p ->
                    p.quantity.coerceAtLeast(0.0) * CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                }
                val invCount = summary?.totalCount ?: activeProducts.size
                val cash = computeCumulativeCashUpTo(Long.MAX_VALUE, activeSales, activePurchases, activePayments, activeExpenses, activeWithdrawals, activeCapital)
                val recv = activeDebts.filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" }.sumOf { it.remainingAmountUsd }
                val pay = activeDebts.filter { it.partyType == "SUPPLIER" && it.status != "SETTLED" }.sumOf { it.remainingAmountUsd }
                val oth = activeOtherAssets.sumOf { it.amountUsd }
                totalUsd = cash + invVal + recv + oth - pay
                formulaNote = "صافي رأس المال (حقوق الملكية) = (الصندوق + المخزون + ديون الزبائن + الأصول الأخرى) - ديون الموردين."
                rows = listOf(
                    KpiDrillDownRow("cash", "رصيد الصندوق النقدي", "أصل متداول", cash, cash * rate, "مباشر", "أصل"),
                    KpiDrillDownRow("inv", "قيمة البضاعة بالمستودع", "$invCount صنف بالتكلفة", invVal, invVal * rate, "مباشر", "أصل"),
                    KpiDrillDownRow("recv", "ديون الزبائن لنا", "ذمم مدينة", recv, recv * rate, "مباشر", "أصل"),
                    KpiDrillDownRow("oth", "الأصول والمعدات الأخرى", "${activeOtherAssets.size} بند", oth, oth * rate, "مباشر", "أصل"),
                    KpiDrillDownRow("pay", "(-) ديون الموردين علينا", "التزامات", -pay, -pay * rate, "مباشر", "التزام")
                )
            }
            KpiMetricKey.RETURNS_AND_DISCOUNTS -> {
                val rets = activeReturns.filter { it.createdAt in start..end }
                val discSales = activeSales.filter { it.createdAt in start..end && it.discountUsd > 0.0 }
                totalUsd = rets.sumOf { it.totalAmountUsd } + discSales.sumOf { it.discountUsd }
                formulaNote = "مجموع خصومات فواتير المبيع والمرتجعات المسجلة خلال الفترة."
                rows = rets.map { r ->
                    KpiDrillDownRow(r.id, "مرتجع #${r.returnNumber} — ${r.productName}", "${r.partyName} | كمية: ${r.quantity}", r.totalAmountUsd, r.totalAmountUsd * rate, NumberFormatter.formatDateTime(r.createdAt), r.returnType, "RETURN", r.originalInvoiceId)
                } + discSales.map { inv ->
                    KpiDrillDownRow(inv.id, "خصم فاتورة بيع #${inv.invoiceNumber}", inv.customerName, inv.discountUsd, inv.discountUsd * rate, NumberFormatter.formatDateTime(inv.createdAt), "خصم", "SALE_INVOICE", inv.id)
                }
            }
        }

        return KpiDrillDownDetail(
            titleAr = metricKey.titleAr,
            summaryUsd = totalUsd,
            summarySyp = totalUsd * rate,
            formulaNote = formulaNote,
            rows = rows
        )
    }
}
