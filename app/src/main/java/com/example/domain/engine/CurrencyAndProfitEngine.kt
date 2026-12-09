package com.example.domain.engine

import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DailyPeriodBreakdown
import com.example.domain.model.DigitStyle
import com.example.domain.model.PeriodProfitSummary
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.WorkerPerformanceRow
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object CurrencyConverter {
    fun toUsd(amount: Double, currency: CurrencyCode, usdToSypRate: Double): Double {
        if (currency == CurrencyCode.USD) return amount
        val safeRate = if (usdToSypRate > 0.0) usdToSypRate else 1.0
        return amount / safeRate
    }

    fun fromUsd(amountUsd: Double, targetCurrency: CurrencyCode, usdToSypRate: Double): Double {
        if (targetCurrency == CurrencyCode.USD) return amountUsd
        val safeRate = if (usdToSypRate > 0.0) usdToSypRate else 1.0
        return amountUsd * safeRate
    }

    fun convert(
        amount: Double,
        from: CurrencyCode,
        to: CurrencyCode,
        usdToSypRate: Double
    ): Double {
        if (from == to) return amount
        val usd = toUsd(amount, from, usdToSypRate)
        return fromUsd(usd, to, usdToSypRate)
    }
}

object NumberFormatter {
    @Volatile
    var customUsdSymbol: String = "$"
        private set

    @Volatile
    var customLocalSymbol: String = "ل.س"
        private set

    fun setDisplaySymbols(usdSymbol: String, localSymbol: String) {
        customUsdSymbol = usdSymbol.trim().ifBlank { "$" }
        customLocalSymbol = localSymbol.trim().ifBlank { "ل.س" }
    }

    fun resetDisplaySymbols() {
        customUsdSymbol = "$"
        customLocalSymbol = "ل.س"
    }

    fun symbolFor(
        currency: CurrencyCode,
        usdSymbol: String = customUsdSymbol,
        localSymbol: String = customLocalSymbol
    ): String = when (currency) {
        CurrencyCode.USD -> usdSymbol.trim().ifBlank { "$" }
        CurrencyCode.SYP -> localSymbol.trim().ifBlank { "ل.س" }
    }

    private fun attachCurrencySymbol(formattedNumber: String, symbol: String, prefixIfSingleChar: Boolean): String {
        val clean = symbol.trim()
        return if (prefixIfSingleChar && clean.length == 1 && clean[0] in charArrayOf('$', '€', '£', '¥', '₺')) {
            "$clean$formattedNumber"
        } else {
            "$formattedNumber $clean"
        }
    }

    private val enSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }

    private val arabicDigitsMap = mapOf(
        '0' to '٠', '1' to '١', '2' to '٢', '3' to '٣', '4' to '٤',
        '5' to '٥', '6' to '٦', '7' to '٧', '8' to '٨', '9' to '٩',
        ',' to '٬', '.' to '٫'
    )

    fun toArabicDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            append(arabicDigitsMap[ch] ?: ch)
        }
    }

    fun formatNumber(
        value: Double,
        decimals: Int = 2,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        val pattern = if (decimals <= 0) "#,##0" else "#,##0." + "#".repeat(decimals)
        val df = DecimalFormat(pattern, enSymbols)
        val raw = df.format(if (abs(value) < 0.0001) 0.0 else value)
        return if (digitStyle == DigitStyle.ARABIC) toArabicDigits(raw) else raw
    }

    fun formatCurrency(
        amount: Double,
        currency: CurrencyCode,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        usdSymbol: String = customUsdSymbol,
        localSymbol: String = customLocalSymbol
    ): String {
        val decimals = if (currency == CurrencyCode.SYP) 0 else 2
        val formatted = formatNumber(amount, decimals, digitStyle)
        val sym = symbolFor(currency, usdSymbol, localSymbol)
        return attachCurrencySymbol(formatted, sym, prefixIfSingleChar = currency == CurrencyCode.USD)
    }

    fun formatInvoiceCurrency(
        amount: Double,
        currency: CurrencyCode,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        usdSymbol: String = customUsdSymbol,
        localSymbol: String = customLocalSymbol
    ): String {
        val safeVal = if (abs(amount) < 0.0001) 0.0 else amount
        val raw = if (currency == CurrencyCode.SYP) {
            DecimalFormat("#,##0", enSymbols).format(safeVal)
        } else {
            DecimalFormat("#,##0.00", enSymbols).format(safeVal)
        }
        val formatted = if (digitStyle == DigitStyle.ARABIC) toArabicDigits(raw) else raw
        val sym = symbolFor(currency, usdSymbol, localSymbol)
        return attachCurrencySymbol(formatted, sym, prefixIfSingleChar = currency == CurrencyCode.USD)
    }

    fun formatDualCurrency(
        amountUsd: Double,
        usdToSypRate: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        usdSymbol: String = customUsdSymbol,
        localSymbol: String = customLocalSymbol
    ): String {
        val usdStr = formatCurrency(amountUsd, CurrencyCode.USD, digitStyle, usdSymbol, localSymbol)
        val sypVal = CurrencyConverter.fromUsd(amountUsd, CurrencyCode.SYP, usdToSypRate)
        val sypStr = formatCurrency(sypVal, CurrencyCode.SYP, digitStyle, usdSymbol, localSymbol)
        return "$usdStr • $sypStr"
    }

    fun formatDualCurrencyExact(
        amountUsd: Double,
        amountSyp: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        usdSymbol: String = customUsdSymbol,
        localSymbol: String = customLocalSymbol
    ): String {
        val usdStr = formatCurrency(amountUsd, CurrencyCode.USD, digitStyle, usdSymbol, localSymbol)
        val sypStr = formatCurrency(amountSyp, CurrencyCode.SYP, digitStyle, usdSymbol, localSymbol)
        return "$usdStr • $sypStr"
    }

    fun formatPercent(
        percent: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ): String {
        return "${formatNumber(percent, 1, digitStyle)}%"
    }

    fun todayDateKey(timestamp: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))

    fun dateKeyFromUtcPickerMillis(utcMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(utcMillis))
    }

    fun utcPickerMillisFromDateKey(dateKey: String): Long? = runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        fmt.parse(dateKey)?.time
    }.getOrNull()

    fun monthKey(timestamp: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date(timestamp))

    fun formatDateTime(timestamp: Long, digitStyle: DigitStyle = DigitStyle.ENGLISH): String {
        val raw = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(timestamp))
        return if (digitStyle == DigitStyle.ARABIC) toArabicDigits(raw) else raw
    }

    fun normalizeArabicForSearch(input: String): String =
        input.trim()
            .lowercase(Locale.ROOT)
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("[\u064B-\u065F\u0670]"), "")
            .replace(Regex("\\s+"), " ")
}

object ProfitEngine {
    /**
     * Weighted Average Cost (WAC) when adding new stock via purchase.
     */
    fun calculateWeightedAverageCostUsd(
        currentQty: Double,
        currentUnitCostUsd: Double,
        addedQty: Double,
        addedUnitCostUsd: Double
    ): Double {
        val safeCurrentQty = currentQty.coerceAtLeast(0.0)
        val safeAddedQty = addedQty.coerceAtLeast(0.0)
        val totalQty = safeCurrentQty + safeAddedQty
        if (totalQty <= 0.0) return addedUnitCostUsd
        return ((safeCurrentQty * currentUnitCostUsd) + (safeAddedQty * addedUnitCostUsd)) / totalQty
    }

    /**
     * Markup on cost: (sell - cost) / cost * 100
     * Gross margin on sale: (sell - cost) / sell * 100
     */
    fun calculateProfitPercent(
        costUsd: Double,
        sellUsd: Double,
        mode: ProfitFormulaMode
    ): Double {
        val profit = sellUsd - costUsd
        return when (mode) {
            ProfitFormulaMode.MARKUP_ON_COST -> {
                if (costUsd <= 0.0) 0.0 else (profit / costUsd) * 100.0
            }
            ProfitFormulaMode.MARGIN_ON_SALE -> {
                if (sellUsd <= 0.0) 0.0 else (profit / sellUsd) * 100.0
            }
        }
    }

    /**
     * Inverse calculation: given cost and desired % -> calculate sell price.
     */
    fun calculateSellFromPercent(
        cost: Double,
        percent: Double,
        mode: ProfitFormulaMode
    ): Double {
        if (cost <= 0.0) return 0.0
        return when (mode) {
            ProfitFormulaMode.MARKUP_ON_COST -> cost * (1.0 + percent / 100.0)
            ProfitFormulaMode.MARGIN_ON_SALE -> {
                val denom = 1.0 - (percent / 100.0)
                if (denom <= 0.01) cost else cost / denom
            }
        }
    }

    fun calculateMonthlyNetProfit(
        grossProfitUsd: Double,
        operatingExpensesUsd: Double,
        lossesUsd: Double
    ): Double = grossProfitUsd - operatingExpensesUsd - lossesUsd
}

object AccountingAnalyticsCalculator {

    fun buildRateLookupByDate(
        rateHistory: List<ExchangeRateEntity>,
        fallbackRate: Double
    ): Map<String, Double> {
        val map = linkedMapOf<String, Double>()
        rateHistory.sortedByDescending { it.updatedAt }.forEach { entry ->
            if (!map.containsKey(entry.dateKey) && entry.usdToSypRate > 0.0) {
                map[entry.dateKey] = entry.usdToSypRate
            }
        }
        return map
    }

    fun effectiveInvoiceRate(
        invoice: SalesInvoiceEntity,
        rateByDate: Map<String, Double>,
        fallbackRate: Double
    ): Double {
        if (invoice.exchangeRateAtCreation > 0.0) return invoice.exchangeRateAtCreation
        val dayKey = NumberFormatter.todayDateKey(invoice.createdAt)
        return rateByDate[dayKey] ?: if (fallbackRate > 0.0) fallbackRate else 13500.0
    }

    fun effectiveExpenseSyp(
        expense: ExpenseEntity,
        rateByDate: Map<String, Double>,
        fallbackRate: Double
    ): Double {
        if (expense.currency.equals(CurrencyCode.SYP.code, ignoreCase = true)) {
            return expense.amountOriginal
        }
        val rate = if (expense.exchangeRateAtCreation > 0.0) {
            expense.exchangeRateAtCreation
        } else {
            rateByDate[NumberFormatter.todayDateKey(expense.expenseDateAt)]
                ?: if (fallbackRate > 0.0) fallbackRate else 13500.0
        }
        return expense.amountUsd * rate
    }

    fun calculateSellerProfitRows(
        activeInvoices: List<SalesInvoiceEntity>,
        activeItems: List<SalesInvoiceItemEntity>,
        rateByDate: Map<String, Double>,
        fallbackRate: Double,
        formulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST,
        payments: List<com.example.data.local.entity.PaymentEntity> = emptyList(),
        returns: List<com.example.data.local.entity.ReturnEntity> = emptyList(),
        debts: List<com.example.data.local.entity.DebtEntity> = emptyList(),
        allSalesInvoices: List<SalesInvoiceEntity> = activeInvoices,
        startMillis: Long? = null,
        endMillis: Long? = null
    ): List<WorkerPerformanceRow> {
        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = allSalesInvoices,
            salesItems = activeItems,
            returns = returns,
            payments = payments,
            debts = debts,
            rateByDate = rateByDate,
            fallbackRate = fallbackRate
        )
        return CashBasisProfitEngine.calculateSellerCashProfitRows(
            ledger = ledger,
            activeInvoices = activeInvoices,
            activeItems = activeItems,
            rateByDate = rateByDate,
            fallbackRate = fallbackRate,
            formulaMode = formulaMode,
            startMillis = startMillis,
            endMillis = endMillis
        )
    }

    fun calculatePeriodSummary(
        periodTitle: String,
        dateRangeLabel: String,
        invoicesInPeriod: List<SalesInvoiceEntity>,
        itemsForPeriodInvoices: List<SalesInvoiceItemEntity>,
        expensesInPeriod: List<ExpenseEntity>,
        rateByDate: Map<String, Double>,
        fallbackRate: Double,
        formulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST,
        allSalesInvoices: List<SalesInvoiceEntity> = invoicesInPeriod,
        allSalesItems: List<SalesInvoiceItemEntity> = itemsForPeriodInvoices,
        allReturns: List<com.example.data.local.entity.ReturnEntity> = emptyList(),
        returnsInPeriod: List<com.example.data.local.entity.ReturnEntity> = allReturns,
        allPayments: List<com.example.data.local.entity.PaymentEntity> = emptyList(),
        allDebts: List<com.example.data.local.entity.DebtEntity> = emptyList(),
        startMillis: Long? = null,
        endMillis: Long? = null,
        totalReceivablesUsd: Double? = null
    ): PeriodProfitSummary {
        val resolvedStart = startMillis ?: 0L
        val resolvedEnd = endMillis ?: Long.MAX_VALUE

        val activeInvoices = invoicesInPeriod.filter { !it.isCancelled && !it.isDeleted }
        val activeInvoiceIds = activeInvoices.map { it.id }.toSet()
        val validItems = itemsForPeriodInvoices.filter { !it.isDeleted && it.invoiceId in activeInvoiceIds }
        val qtyByInvoice = validItems.groupBy { it.invoiceId }
            .mapValues { (_, list) -> list.sumOf { it.quantity } }

        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = allSalesInvoices,
            salesItems = allSalesItems,
            returns = allReturns,
            payments = allPayments,
            debts = allDebts,
            rateByDate = rateByDate,
            fallbackRate = fallbackRate
        )
        val totals = CashBasisProfitEngine.computePeriodTotals(
            ledger = ledger,
            salesInPeriod = activeInvoices,
            salesItemsInPeriod = validItems,
            returnsInPeriod = returnsInPeriod,
            startMillis = resolvedStart,
            endMillis = resolvedEnd,
            fallbackRate = fallbackRate
        )

        val opExpenses = expensesInPeriod.filter { !it.isOperatingLoss && !it.isDeleted }
        val losses = expensesInPeriod.filter { it.isOperatingLoss && !it.isDeleted }

        val opExpUsd = opExpenses.sumOf { it.amountUsd }
        val opExpSyp = opExpenses.sumOf { effectiveExpenseSyp(it, rateByDate, fallbackRate) }
        val lossUsd = losses.sumOf { it.amountUsd }
        val lossSyp = losses.sumOf { effectiveExpenseSyp(it, rateByDate, fallbackRate) }

        val netUsd = ProfitEngine.calculateMonthlyNetProfit(totals.realizedGrossProfitUsd, opExpUsd, lossUsd)
        val netSyp = totals.realizedGrossProfitSyp - opExpSyp - lossSyp
        val marginPct = ProfitEngine.calculateProfitPercent(
            totals.realizedCogsUsd,
            totals.collectedFromCustomersUsd,
            formulaMode
        )

        val periodEvents = ledger.eventsInRange(resolvedStart, resolvedEnd)
        val invoicesByDay = activeInvoices.groupBy { NumberFormatter.todayDateKey(it.createdAt) }
        val eventsByDay = periodEvents.groupBy { it.dateKey }
        val allDayKeys = (invoicesByDay.keys + eventsByDay.keys).distinct().sortedDescending()

        val dailyBreakdown = allDayKeys.map { dayKey ->
            val dayInvoices = invoicesByDay[dayKey].orEmpty()
            val dayEvents = eventsByDay[dayKey].orEmpty()
            val dayRate = rateByDate[dayKey]
                ?: dayInvoices.firstOrNull()?.exchangeRateAtCreation?.takeIf { it > 0.0 }
                ?: dayEvents.firstOrNull()?.effectiveRate?.takeIf { it > 0.0 }
                ?: fallbackRate
            DailyPeriodBreakdown(
                dateKey = dayKey,
                exchangeRateForDay = dayRate,
                invoiceCount = dayInvoices.size,
                soldQuantity = dayInvoices.sumOf {
                    ((qtyByInvoice[it.id] ?: 0.0) - (ledger.returnedQtyByInvoice[it.id] ?: 0.0)).coerceAtLeast(0.0)
                },
                salesUsd = dayInvoices.sumOf { ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd },
                salesSyp = dayInvoices.sumOf {
                    val netUsd = ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd
                    netUsd * effectiveInvoiceRate(it, rateByDate, fallbackRate)
                },
                costUsd = dayEvents.sumOf { it.realizedCostUsd },
                costSyp = dayEvents.sumOf { it.realizedCostSyp },
                profitUsd = dayEvents.sumOf { it.realizedProfitUsd },
                profitSyp = dayEvents.sumOf { it.realizedProfitSyp },
                cashCollectedUsd = dayEvents.sumOf { it.cashCollectedUsd },
                creditSalesUsd = dayInvoices.sumOf { inv ->
                    val st = ledger.invoiceStatuses[inv.id]
                    if (st != null) (st.netInvoiceTotalUsd - st.initialPaidAtSaleUsd).coerceAtLeast(0.0)
                    else inv.remainingUsd
                },
                expectedProfitUsd = dayInvoices.sumOf { ledger.invoiceStatuses[it.id]?.expectedProfitUsd ?: 0.0 }
            )
        }

        val sellerRows = CashBasisProfitEngine.calculateSellerCashProfitRows(
            ledger = ledger,
            activeInvoices = activeInvoices,
            activeItems = allSalesItems,
            rateByDate = rateByDate,
            fallbackRate = fallbackRate,
            formulaMode = formulaMode,
            startMillis = startMillis,
            endMillis = endMillis
        )

        val receivablesUsd = totalReceivablesUsd ?: allDebts
            .filter { !it.isDeleted && it.partyType == "CUSTOMER" && it.status != "SETTLED" }
            .sumOf { it.remainingAmountUsd }

        return PeriodProfitSummary(
            periodTitle = periodTitle,
            dateRangeLabel = dateRangeLabel,
            invoiceCount = activeInvoices.size,
            totalSoldQuantity = activeInvoices.sumOf {
                ((qtyByInvoice[it.id] ?: 0.0) - (ledger.returnedQtyByInvoice[it.id] ?: 0.0)).coerceAtLeast(0.0)
            },
            totalSalesUsd = totals.netSalesUsd,
            totalSalesSyp = activeInvoices.sumOf {
                val netUsd = ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd
                netUsd * effectiveInvoiceRate(it, rateByDate, fallbackRate)
            },
            totalCostUsd = totals.realizedCogsUsd,
            totalCostSyp = totals.realizedCogsSyp,
            grossProfitUsd = totals.realizedGrossProfitUsd,
            grossProfitSyp = totals.realizedGrossProfitSyp,
            operatingExpensesUsd = opExpUsd,
            operatingExpensesSyp = opExpSyp,
            lossesUsd = lossUsd,
            lossesSyp = lossSyp,
            netProfitUsd = netUsd,
            netProfitSyp = netSyp,
            marginPercent = marginPct,
            cashSalesUsd = totals.cashSalesUsd,
            creditSalesUsd = totals.creditSalesUsd,
            debtCollectionsUsd = totals.debtCollectionsUsd,
            collectedFromCustomersUsd = totals.collectedFromCustomersUsd,
            totalReceivablesUsd = receivablesUsd,
            realizedProfitFromCashSalesUsd = totals.realizedProfitFromCashSalesUsd,
            realizedProfitFromDebtCollectionsUsd = totals.realizedProfitFromDebtCollectionsUsd,
            expectedProfitFromCreditUsd = totals.expectedProfitFromCreditUsd,
            expectedProfitFromCreditSyp = totals.expectedProfitFromCreditSyp,
            accountingGrossProfitUsd = totals.totalAccountingProfitUsd,
            dailyBreakdown = dailyBreakdown,
            sellerBreakdown = sellerRows
        )
    }

    fun lastSevenDaysKeys(referenceMillis: Long = System.currentTimeMillis()): Set<String> =
        (0..6).map { daysAgo ->
            Calendar.getInstance().apply {
                timeInMillis = referenceMillis
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }.let { NumberFormatter.todayDateKey(it.timeInMillis) }
        }.toSet()
}
