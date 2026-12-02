package com.example.domain.engine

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
import com.example.domain.model.BestDayMetric
import com.example.domain.model.CapitalBalanceSheet
import com.example.domain.model.CashFlowLine
import com.example.domain.model.CashFlowStatement
import com.example.domain.model.ChartDataPoint
import com.example.domain.model.ComprehensiveChartBundle
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.ExpenseCategoryBreakdown
import com.example.domain.model.KpiCardMetric
import com.example.domain.model.KpiDrillDownDetail
import com.example.domain.model.KpiDrillDownRow
import com.example.domain.model.KpiMetricKey
import com.example.domain.model.MoneyMovementRow
import com.example.domain.model.MoneyOutflowCategories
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
    val stagnantDaysThreshold: Int = 30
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

        val periodCalc = computePeriodSlice(
            startMillis = window.startMillis,
            endMillis = window.endMillis,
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
            rate = rate,
            formulaMode = formulaMode
        )

        val prevCalc = computePeriodSlice(
            startMillis = window.prevStartMillis,
            endMillis = window.prevEndMillis,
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
            rate = rate,
            formulaMode = formulaMode
        )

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

        // Live Assets, Liabilities, Capital Balance Sheet
        val inventoryCostValueUsd = activeProducts.sumOf { prod ->
            val unitCostUsd = CurrencyConverter.toUsd(prod.purchasePrice, CurrencyCode.fromCode(prod.purchaseCurrency), rate)
            prod.quantity.coerceAtLeast(0.0) * unitCostUsd
        }
        val unrealizedRetailValueUsd = activeProducts.sumOf { prod ->
            val unitSellUsd = CurrencyConverter.toUsd(prod.retailPrice, CurrencyCode.fromCode(prod.retailCurrency), rate)
            prod.quantity.coerceAtLeast(0.0) * unitSellUsd
        }
        val customerReceivablesUsd = activeDebts
            .filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" }
            .sumOf { it.remainingAmountUsd }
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

        val totalLifetimeSalesProfit = activeSales.sumOf { it.totalProfitUsd }
        val totalLifetimeExpenses = activeExpenses.sumOf { it.amountUsd }
        val accumulatedNetProfitUsd = totalLifetimeSalesProfit - totalLifetimeExpenses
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
            grossMarginPercent = if (periodCalc.netSalesUsd > 0.0) (periodCalc.grossProfitUsd / periodCalc.netSalesUsd) * 100.0 else 0.0,
            netMarginPercent = if (periodCalc.netSalesUsd > 0.0) (periodCalc.netProfitUsd / periodCalc.netSalesUsd) * 100.0 else 0.0
        )

        // 14 KPI Cards
        val kpis = listOf(
            makeKpi(KpiMetricKey.TOTAL_SALES, periodCalc.netSalesUsd, prevCalc.netSalesUsd, rate, "${periodCalc.salesSummary.invoiceCount} فاتورة"),
            makeKpi(KpiMetricKey.TOTAL_PURCHASES, periodCalc.totalPurchasesUsd, prevCalc.totalPurchasesUsd, rate, "${periodCalc.purchaseSummary.invoiceCount} فاتورة شراء"),
            makeKpi(KpiMetricKey.GROSS_PROFIT, periodCalc.grossProfitUsd, prevCalc.grossProfitUsd, rate, "هامش ${NumberFormatter.formatNumber(profitBreakdown.grossMarginPercent, 1)}%"),
            makeKpi(KpiMetricKey.NET_PROFIT, periodCalc.netProfitUsd, prevCalc.netProfitUsd, rate, "بعد خصم المصاريف والخسائر"),
            makeKpi(KpiMetricKey.OPERATING_EXPENSES, periodCalc.operatingExpensesUsd + periodCalc.operatingLossesUsd, prevCalc.operatingExpensesUsd + prevCalc.operatingLossesUsd, rate, "لا يشمل السحب الشخصي"),
            makeKpi(KpiMetricKey.OWNER_WITHDRAWALS, periodCalc.withdrawalsUsd, prevCalc.withdrawalsUsd, rate, "سحوبات شخصية للمالك"),
            makeKpi(KpiMetricKey.CASH_RECEIVED, cashFlow.cashSalesReceivedUsd + cashFlow.customerDebtCollectionsUsd, prevCalc.cashReceivedUsd, rate, "مبيعات نقدية + تحصيل ديون"),
            makeKpi(KpiMetricKey.CASH_PAID, cashFlow.cashPurchasesPaidUsd + cashFlow.supplierDebtPaymentsUsd + cashFlow.operatingExpensesPaidUsd + cashFlow.ownerWithdrawalsUsd, prevCalc.cashPaidUsd, rate, "مشتريات + سداد + مصاريف"),
            makeKpi(KpiMetricKey.CUSTOMER_RECEIVABLES, customerReceivablesUsd, null, rate, "ذمم مدينة مفتوحة"),
            makeKpi(KpiMetricKey.SUPPLIER_PAYABLES, supplierPayablesUsd, null, rate, "ذمم دائنة للموردين"),
            makeKpi(KpiMetricKey.CASH_BALANCE, liveCashBalanceUsd, null, rate, "الرصيد الدفتري الحي"),
            makeKpi(KpiMetricKey.INVENTORY_VALUE, inventoryCostValueUsd, null, rate, "${activeProducts.size} صنف بالتكلفة"),
            makeKpi(KpiMetricKey.TOTAL_CAPITAL, netCapitalEquityUsd, null, rate, "الأصول - الالتزامات"),
            makeKpi(KpiMetricKey.RETURNS_AND_DISCOUNTS, periodCalc.salesReturnsUsd + periodCalc.discountsUsd, prevCalc.salesReturnsUsd + prevCalc.discountsUsd, rate, "خصومات ومرتجعات الفترة")
        )

        val charts = buildChartBundle(
            window = window,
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
            rate = rate
        )

        val lowStockCount = activeProducts.count { it.quantity <= 0.0 }
        val reorderCount = activeProducts.count { it.quantity > 0.0 && it.quantity <= it.minAlertQuantity }
        val stagnantThresholdMillis = System.currentTimeMillis() - dataset.stagnantDaysThreshold * 86_400_000L
        val stagnantCount = activeProducts.count { prod ->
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
            rate = rate
        )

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
            totalProductsCount = activeProducts.size
        )
    }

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
        val cogsUsd: Double,
        val grossProfitUsd: Double,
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
        val moneyMovements: List<MoneyMovementRow>
    )

    private fun computePeriodSlice(
        startMillis: Long,
        endMillis: Long,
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

        val grossSalesUsd = periodSales.sumOf { it.subtotalUsd }
        val discountsUsd = periodSales.sumOf { it.discountUsd }
        val salesReturnsUsd = saleReturns.sumOf { it.totalAmountUsd }
        val netSalesUsd = (grossSalesUsd - discountsUsd - salesReturnsUsd).coerceAtLeast(0.0)

        // Adjust COGS down by cost of returned goods using original invoice item unit cost when matched
        val saleItemCostByKey = periodSaleItems.associateBy { "${it.invoiceId}:${it.productId}" }
        val returnedCogsUsd = saleReturns.sumOf { ret ->
            val matchedCost = saleItemCostByKey["${ret.originalInvoiceId}:${ret.productId}"]?.unitCostUsd
                ?: ret.unitAmountUsd * 0.75
            matchedCost * ret.quantity
        }
        val rawCogsUsd = periodSales.sumOf { it.totalCostUsd }
        val cogsUsd = (rawCogsUsd - returnedCogsUsd).coerceAtLeast(0.0)
        val grossProfitUsd = netSalesUsd - cogsUsd

        val cashSalesUsd = periodSales.sumOf { it.paidUsd }
        val creditSalesUsd = periodSales.sumOf { it.remainingUsd }
        val debtCollectionsIn = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "IN" && !isInitialInvoicePayment(it)
        }
        val collectedFromCustomersUsd = cashSalesUsd + debtCollectionsIn.sumOf { it.amountUsd }

        val productById = activeProducts.associateBy { it.id }
        val prodSalesStats = periodSaleItems.groupBy { it.productId }.map { (pid, items) ->
            val prod = productById[pid]
            val catName = prod?.categoryId?.let { categoryMap[it]?.name } ?: "عامة"
            val qty = items.sumOf { it.quantity }
            val rev = items.sumOf { it.lineTotalUsd }
            val cost = items.sumOf { it.unitCostUsd * it.quantity }
            val prof = rev - cost
            ProductPerformanceMetric(
                productId = pid,
                sku = prod?.sku ?: "",
                productName = items.firstOrNull()?.productName ?: prod?.name ?: "صنف",
                categoryName = catName,
                unitName = items.firstOrNull()?.unitName ?: prod?.retailUnit ?: "قطعة",
                quantityMoved = qty,
                revenueOrCostUsd = rev,
                costUsd = cost,
                profitUsd = prof,
                marginPercent = ProfitEngine.calculateProfitPercent(cost, rev, formulaMode)
            )
        }
        val topSelling = prodSalesStats.sortedByDescending { it.revenueOrCostUsd }.take(10)
        val leastSelling = prodSalesStats.sortedBy { it.quantityMoved }.take(10)

        val bestDays = periodSales.groupBy { NumberFormatter.todayDateKey(it.createdAt) }
            .map { (day, list) ->
                BestDayMetric(
                    dateKey = day,
                    invoiceCount = list.size,
                    totalSalesUsd = list.sumOf { it.totalUsd },
                    totalProfitUsd = list.sumOf { it.totalProfitUsd }
                )
            }
            .sortedByDescending { it.totalSalesUsd }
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
            bestDays = bestDays
        )

        // Purchases
        val totalPurchasesUsd = periodPurchases.sumOf { it.totalUsd }
        val cashPurchasesPaidUsd = periodPurchases.sumOf { it.paidUsd }
        val remainingPurchasesUsd = periodPurchases.sumOf { it.remainingUsd }
        val supplierDebtPayments = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "OUT"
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
            opExpUsd + opLossUsd + withdrawalsUsd

        return PeriodCalcResult(
            grossSalesUsd = grossSalesUsd,
            discountsUsd = discountsUsd,
            salesReturnsUsd = salesReturnsUsd,
            netSalesUsd = netSalesUsd,
            cogsUsd = cogsUsd,
            grossProfitUsd = grossProfitUsd,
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
            moneyMovements = movements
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
        val debtOut = activePayments.filter {
            it.createdAt in startMillis..endMillis && it.direction == "OUT"
        }.sumOf { it.amountUsd }
        val expOut = activeExpenses.filter { it.expenseDateAt in startMillis..endMillis }.sumOf { it.amountUsd }
        val withOut = activeWithdrawals.filter { it.withdrawalDateAt in startMillis..endMillis }.sumOf { it.amountUsd }

        val totalIn = cashSales + debtIn + capAdd
        val totalOut = cashPur + debtOut + expOut + withOut + capRed
        val netFlow = totalIn - totalOut
        val closingCash = openingCash + netFlow
        val latestClosing = cashClosings.maxByOrNull { it.createdAt }

        val lines = listOf(
            CashFlowLine("المبيعات النقدية والدفعات الفورية", cashSales, cashSales * rate, true),
            CashFlowLine("تحصيل الديون من الزبائن", debtIn, debtIn * rate, true),
            CashFlowLine("إضافات رأس المال النقدية", capAdd, capAdd * rate, true),
            CashFlowLine("المشتريات النقدية المدفوعة", cashPur, cashPur * rate, false),
            CashFlowLine("المدفوعات وسداد ديون الموردين", debtOut, debtOut * rate, false),
            CashFlowLine("المصاريف التشغيلية المدفوعة", expOut, expOut * rate, false),
            CashFlowLine("السحوبات الشخصية للمالك", withOut, withOut * rate, false),
            CashFlowLine("تخفيضات رأس المال", capRed, capRed * rate, false)
        )

        return CashFlowStatement(
            openingCashUsd = openingCash,
            cashSalesReceivedUsd = cashSales,
            customerDebtCollectionsUsd = debtIn,
            capitalAdditionsCashUsd = capAdd,
            totalInflowsUsd = totalIn,
            cashPurchasesPaidUsd = cashPur,
            supplierDebtPaymentsUsd = debtOut,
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
        rate: Double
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

        val salesVsPurchases = last6Months.map { mKey ->
            ChartDataPoint(
                label = mKey.substringAfter('-'),
                primaryValue = salesByMonth[mKey].orEmpty().sumOf { it.totalUsd },
                secondaryValue = purByMonth[mKey].orEmpty().sumOf { it.totalUsd }
            )
        }
        val grossVsNetProfit = last6Months.map { mKey ->
            val gross = salesByMonth[mKey].orEmpty().sumOf { it.totalProfitUsd }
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

        val inventoryByCategory = activeProducts.groupBy { it.categoryId }
            .map { (cid, prods) ->
                val catName = categoryMap[cid]?.name ?: "أخرى"
                val valUsd = prods.sumOf { prod ->
                    val cost = CurrencyConverter.toUsd(prod.purchasePrice, CurrencyCode.fromCode(prod.purchaseCurrency), rate)
                    prod.quantity.coerceAtLeast(0.0) * cost
                }
                ChartDataPoint(label = catName, primaryValue = valUsd)
            }.sortedByDescending { it.primaryValue }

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
        rate: Double
    ): List<String> = buildList {
        if (prevCalc.netSalesUsd > 0.0) {
            val delta = ((periodCalc.netSalesUsd - prevCalc.netSalesUsd) / prevCalc.netSalesUsd) * 100.0
            val dir = if (delta >= 0) "ارتفعت" else "انخفضت"
            add("$dir المبيعات الصافية بنسبة ${NumberFormatter.formatNumber(abs(delta), 1)}% مقارنة بالفترة السابقة (${NumberFormatter.formatCurrency(periodCalc.netSalesUsd, CurrencyCode.USD)}).")
        } else if (periodCalc.netSalesUsd > 0.0) {
            add("سجّل المتجر مبيعات صافية بقيمة ${NumberFormatter.formatDualCurrency(periodCalc.netSalesUsd, rate)} في هذه الفترة.")
        }

        if (periodCalc.netProfitUsd > 0.0 && periodCalc.withdrawalsUsd > periodCalc.netProfitUsd) {
            add("تنبيه سيولة: المسحوبات الشخصية (${NumberFormatter.formatCurrency(periodCalc.withdrawalsUsd, CurrencyCode.USD)}) تجاوزت صافي الربح الحقيقي للفترة (${NumberFormatter.formatCurrency(periodCalc.netProfitUsd, CurrencyCode.USD)}).")
        } else if (periodCalc.netProfitUsd < 0.0) {
            add("تحذير محاسبي: الفترة تسجّل صافي خسارة قدرها ${NumberFormatter.formatCurrency(abs(periodCalc.netProfitUsd), CurrencyCode.USD)} نتيجة تجاوز المصاريف لمجمل الربح.")
        } else if (periodCalc.netProfitUsd > 0.0) {
            add("صافي الربح الحقيقي للفترة إيجابي: ${NumberFormatter.formatCurrency(periodCalc.netProfitUsd, CurrencyCode.USD)} مع تغطية كاملة للمصاريف التشغيلية.")
        }

        if (lowStockCount > 0 || reorderCount > 0) {
            add("المستودع: يوجد $lowStockCount صنف نافد الكمية و$reorderCount صنف وصل لحد إعادة الطلب.")
        }
        if (stagnantCount > 0) {
            add("مخزون راكد: $stagnantCount صنف متوفر بالمستودع لم يُسجّل حركة بيع خلال آخر 30 يوماً.")
        }
        if (capitalSheet.customerReceivablesUsd > capitalSheet.cashBalanceUsd * 1.5 && capitalSheet.customerReceivablesUsd > 50.0) {
            add("نسبة الديون على الزبائن (${NumberFormatter.formatCurrency(capitalSheet.customerReceivablesUsd, CurrencyCode.USD)}) مرتفعة مقارنة برصيد الصندوق، يُنصح بتكثيف التحصيل.")
        }
        if (cashFlow.netPeriodCashFlowUsd < 0.0) {
            add("صافي التدفق النقدي للفترة سالب (${NumberFormatter.formatCurrency(cashFlow.netPeriodCashFlowUsd, CurrencyCode.USD)}) بسبب ارتفاع المدفوعات والمشتريات مقارنة بالمقبوضات.")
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
                totalUsd = list.sumOf { it.totalUsd }
                formulaNote = "مجموع فواتير المبيع النشطة بعد الخصم، ويظهر أثر المرتجعات في التقرير التفصيلي."
                rows = list.map { inv ->
                    KpiDrillDownRow(
                        id = inv.id,
                        title = "فاتورة بيع #${inv.invoiceNumber} — ${inv.customerName}",
                        subtitle = "المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD)} | البائع: ${inv.userName}",
                        amountUsd = inv.totalUsd,
                        amountSyp = inv.totalUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(inv.createdAt),
                        badge = inv.paymentStatus,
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
                val list = activeSales.filter { it.createdAt in start..end }
                val exp = activeExpenses.filter { it.expenseDateAt in start..end }
                val gross = list.sumOf { it.totalProfitUsd }
                val expSum = exp.sumOf { it.amountUsd }
                totalUsd = if (metricKey == KpiMetricKey.GROSS_PROFIT) gross else gross - expSum
                formulaNote = if (metricKey == KpiMetricKey.GROSS_PROFIT) {
                    "مجمل الربح = صافي المبيعات - تكلفة البضاعة المباعة (COGS التاريخية المحفوظة في الفواتير)."
                } else {
                    "صافي الربح الحقيقي = مجمل الربح - المصاريف التشغيلية والخسائر (لا يشمل المسحوبات الشخصية)."
                }
                rows = list.map { inv ->
                    KpiDrillDownRow(
                        id = inv.id,
                        title = "ربح فاتورة #${inv.invoiceNumber} — ${inv.customerName}",
                        subtitle = "بيع: ${NumberFormatter.formatCurrency(inv.totalUsd, CurrencyCode.USD)} | تكلفة: ${NumberFormatter.formatCurrency(inv.totalCostUsd, CurrencyCode.USD)}",
                        amountUsd = inv.totalProfitUsd,
                        amountSyp = inv.totalProfitUsd * rate,
                        dateLabel = NumberFormatter.formatDateTime(inv.createdAt),
                        badge = "ربح مبيع",
                        targetType = "SALE_INVOICE",
                        targetId = inv.id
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
                val supPay = activePayments.filter { it.createdAt in start..end && it.direction == "OUT" }
                val exps = activeExpenses.filter { it.expenseDateAt in start..end }
                val withs = activeWithdrawals.filter { it.withdrawalDateAt in start..end }
                totalUsd = cashPur.sumOf { it.paidUsd } + supPay.sumOf { it.amountUsd } + exps.sumOf { it.amountUsd } + withs.sumOf { it.amountUsd }
                formulaNote = "مجموع النقد الخارج على المشتريات وسداد الموردين والمصاريف والسحوبات."
                rows = cashPur.map { inv ->
                    KpiDrillDownRow(inv.id, "دفع فاتورة شراء #${inv.invoiceNumber}", inv.supplierName, inv.paidUsd, inv.paidUsd * rate, NumberFormatter.formatDateTime(inv.createdAt), "شراء نقدي", "PURCHASE_INVOICE", inv.id)
                } + supPay.map { p ->
                    KpiDrillDownRow(p.id, "سداد مورد: ${p.partyName}", p.note ?: "دفعة مورد", p.amountUsd, p.amountUsd * rate, NumberFormatter.formatDateTime(p.createdAt), "سداد", "PAYMENT", p.id)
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
                val scored = activeProducts.map { p ->
                    val unitCost = CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                    p to (p.quantity.coerceAtLeast(0.0) * unitCost)
                }.sortedByDescending { it.second }
                totalUsd = scored.sumOf { it.second }
                formulaNote = "قيمة المخزون الحالي بسعر التكلفة = مجموع (الكمية المتوفرة × المتوسط المرجح للتكلفة)."
                rows = scored.take(60).map { (p, valUsd) ->
                    KpiDrillDownRow(p.id, p.name, "الكمية: ${NumberFormatter.formatNumber(p.quantity, 1)} ${p.retailUnit} | الرمز: ${p.sku}", valUsd, valUsd * rate, NumberFormatter.formatDateTime(p.updatedAt), p.retailUnit, "PRODUCT", p.id)
                }
            }
            KpiMetricKey.TOTAL_CAPITAL -> {
                val invVal = activeProducts.sumOf { p ->
                    p.quantity.coerceAtLeast(0.0) * CurrencyConverter.toUsd(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency), rate)
                }
                val cash = computeCumulativeCashUpTo(Long.MAX_VALUE, activeSales, activePurchases, activePayments, activeExpenses, activeWithdrawals, activeCapital)
                val recv = activeDebts.filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" }.sumOf { it.remainingAmountUsd }
                val pay = activeDebts.filter { it.partyType == "SUPPLIER" && it.status != "SETTLED" }.sumOf { it.remainingAmountUsd }
                val oth = activeOtherAssets.sumOf { it.amountUsd }
                totalUsd = cash + invVal + recv + oth - pay
                formulaNote = "صافي رأس المال (حقوق الملكية) = (الصندوق + المخزون + ديون الزبائن + الأصول الأخرى) - ديون الموردين."
                rows = listOf(
                    KpiDrillDownRow("cash", "رصيد الصندوق النقدي", "أصل متداول", cash, cash * rate, "مباشر", "أصل"),
                    KpiDrillDownRow("inv", "قيمة البضاعة بالمستودع", "${activeProducts.size} صنف بالتكلفة", invVal, invVal * rate, "مباشر", "أصل"),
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
