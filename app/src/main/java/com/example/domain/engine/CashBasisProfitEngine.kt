package com.example.domain.engine

import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.domain.model.ProfitFormulaMode
import kotlin.math.abs

/**
 * Represents a single cash-collection event (either initial cash paid at checkout T0
 * or a subsequent customer debt payment Tn) mapped deterministically to its invoice's
 * cost and profit ratio so profit can NEVER be counted twice.
 */
data class CashCollectionProfitEvent(
    val id: String,
    val timestamp: Long,
    val dateKey: String,
    val effectiveRate: Double,
    val invoiceId: String?,
    val invoiceNumber: Long?,
    val partyName: String,
    val sellerUserId: String?,
    val sellerUserName: String?,
    val cashCollectedUsd: Double,
    val cashCollectedSyp: Double,
    val realizedCostUsd: Double,
    val realizedCostSyp: Double,
    val realizedProfitUsd: Double,
    val realizedProfitSyp: Double,
    val isDebtCollection: Boolean
)

/**
 * Live collection & profit state of a single sales invoice across all time or up to a cutoff timestamp.
 */
data class InvoiceCashStatus(
    val invoice: SalesInvoiceEntity,
    val netInvoiceTotalUsd: Double,
    val netInvoiceCostUsd: Double,
    val totalAccountingProfitUsd: Double,
    val initialPaidAtSaleUsd: Double,
    val debtCollectedUsd: Double,
    val totalCollectedUsd: Double,
    val remainingUncollectedUsd: Double,
    val realizedProfitUsd: Double,
    val expectedProfitUsd: Double,
    val effectivePaymentStatus: String
)

data class CashProfitLedger(
    val events: List<CashCollectionProfitEvent>,
    val invoiceStatuses: Map<String, InvoiceCashStatus>,
    val totalOpenExpectedProfitUsd: Double,
    val itemUnitCostByKey: Map<String, Double> = emptyMap(),
    val returnedQtyByInvoice: Map<String, Double> = emptyMap(),
    val returnedQtyByInvoiceProduct: Map<String, Double> = emptyMap()
) {
    private val eventsByInvoiceId: Map<String, List<CashCollectionProfitEvent>> by lazy(LazyThreadSafetyMode.NONE) {
        val grouped = HashMap<String, MutableList<CashCollectionProfitEvent>>(invoiceStatuses.size.coerceAtLeast(16))
        for (ev in events) {
            val invId = ev.invoiceId ?: continue
            grouped.getOrPut(invId) { ArrayList(2) }.add(ev)
        }
        grouped
    }

    private val maxEventTimestamp: Long by lazy(LazyThreadSafetyMode.NONE) {
        events.maxOfOrNull { it.timestamp } ?: 0L
    }

    private val maxInvoiceTimestamp: Long by lazy(LazyThreadSafetyMode.NONE) {
        invoiceStatuses.values.maxOfOrNull { it.invoice.createdAt } ?: 0L
    }

    fun eventsInRange(startMillis: Long, endMillis: Long): List<CashCollectionProfitEvent> =
        events.filter { it.timestamp in startMillis..endMillis }

    fun invoiceStatusAsOf(invoiceId: String, asOfMillis: Long): InvoiceCashStatus? {
        val live = invoiceStatuses[invoiceId] ?: return null
        val invEvents = eventsByInvoiceId[invoiceId].orEmpty()
        var collectedSum = 0.0
        for (ev in invEvents) {
            if (ev.timestamp <= asOfMillis) {
                collectedSum += ev.cashCollectedUsd
            }
        }
        val collectedAsOf = collectedSum.coerceIn(0.0, live.netInvoiceTotalUsd)
        val remainingAsOf = (live.netInvoiceTotalUsd - collectedAsOf).coerceAtLeast(0.0)
        val profitRatio = if (live.netInvoiceTotalUsd > 0.0001) {
            live.totalAccountingProfitUsd / live.netInvoiceTotalUsd
        } else 0.0
        val realizedAsOf = collectedAsOf * profitRatio
        val expectedAsOf = remainingAsOf * profitRatio
        val statusAsOf = when {
            remainingAsOf <= 0.005 -> "PAID"
            collectedAsOf > 0.005 -> "PARTIAL"
            else -> "UNPAID"
        }
        return live.copy(
            debtCollectedUsd = (collectedAsOf - live.initialPaidAtSaleUsd).coerceAtLeast(0.0),
            totalCollectedUsd = collectedAsOf,
            remainingUncollectedUsd = remainingAsOf,
            realizedProfitUsd = realizedAsOf,
            expectedProfitUsd = expectedAsOf,
            effectivePaymentStatus = statusAsOf
        )
    }

    fun openExpectedProfitAsOf(asOfMillis: Long): Double {
        if (asOfMillis >= maxEventTimestamp && asOfMillis >= maxInvoiceTimestamp) {
            return totalOpenExpectedProfitUsd
        }
        var totalExpected = 0.0
        for ((invId, live) in invoiceStatuses) {
            if (live.invoice.createdAt > asOfMillis || live.netInvoiceTotalUsd <= 0.0001) continue
            val invEvents = eventsByInvoiceId[invId].orEmpty()
            var collected = 0.0
            for (ev in invEvents) {
                if (ev.timestamp <= asOfMillis) {
                    collected += ev.cashCollectedUsd
                }
            }
            val boundedCollected = collected.coerceIn(0.0, live.netInvoiceTotalUsd)
            val remaining = (live.netInvoiceTotalUsd - boundedCollected).coerceAtLeast(0.0)
            if (remaining > 0.0001) {
                val profitRatio = live.totalAccountingProfitUsd / live.netInvoiceTotalUsd
                totalExpected += remaining * profitRatio
            }
        }
        return totalExpected
    }
}

data class PeriodCashProfitTotals(
    val grossSalesUsd: Double,
    val discountsUsd: Double,
    val salesReturnsUsd: Double,
    val netSalesUsd: Double,
    val cashSalesUsd: Double,
    val creditSalesUsd: Double,
    val debtCollectionsUsd: Double,
    val collectedFromCustomersUsd: Double,
    val realizedCogsUsd: Double,
    val realizedCogsSyp: Double,
    val totalAccountingCogsUsd: Double,
    val realizedGrossProfitUsd: Double,
    val realizedGrossProfitSyp: Double,
    val realizedProfitFromCashSalesUsd: Double,
    val realizedProfitFromDebtCollectionsUsd: Double,
    val expectedProfitFromCreditUsd: Double,
    val expectedProfitFromCreditSyp: Double,
    val totalAccountingProfitUsd: Double
)

object CashBasisProfitEngine {

    fun isInitialInvoicePayment(payment: PaymentEntity): Boolean =
        payment.direction == "IN" && payment.note.orEmpty().startsWith("دفعة فاتورة مبيع")

    private fun resolveRate(
        explicitRate: Double,
        timestamp: Long,
        rateByDate: Map<String, Double>,
        fallbackRate: Double
    ): Double {
        if (explicitRate > 0.0) return explicitRate
        val dk = NumberFormatter.todayDateKey(timestamp)
        return rateByDate[dk] ?: if (fallbackRate > 0.0) fallbackRate else 13500.0
    }

    /**
     * Builds the complete, deterministic, non-overlapping cash-collection & realized-profit ledger.
     * Enforces an absolute ceiling per invoice equal to its net sales revenue after returns so
     * profit can never be recognized more than once regardless of partial payments or retries.
     */
    fun buildLedger(
        salesInvoices: List<SalesInvoiceEntity>,
        salesItems: List<SalesInvoiceItemEntity>,
        returns: List<ReturnEntity>,
        payments: List<PaymentEntity>,
        debts: List<DebtEntity> = emptyList(),
        rateByDate: Map<String, Double> = emptyMap(),
        fallbackRate: Double = 13500.0
    ): CashProfitLedger {
        val activeSales = salesInvoices.filter { !it.isDeleted && !it.isCancelled }
        val activeSalesById = activeSales.associateBy { it.id }
        val activeSaleItems = salesItems.filter { !it.isDeleted && it.invoiceId in activeSalesById }
        val itemCostByKey = activeSaleItems.associateBy { "${it.invoiceId}:${it.productId}" }

        val saleReturnsByInvoice = returns
            .filter { !it.isDeleted && it.returnType == "SALE_RETURN" }
            .groupBy { it.originalInvoiceId }

        val events = mutableListOf<CashCollectionProfitEvent>()

        data class MutableInvoiceTracker(
            val invoice: SalesInvoiceEntity,
            val netTotalUsd: Double,
            val netCostUsd: Double,
            val netProfitUsd: Double,
            val profitRatio: Double,
            val costRatio: Double,
            val initialPaidUsd: Double,
            var remainingCollectableUsd: Double,
            var debtCollectedUsd: Double = 0.0
        )

        val trackers = linkedMapOf<String, MutableInvoiceTracker>()

        activeSales.sortedBy { it.createdAt }.forEach { inv ->
            val invReturns = saleReturnsByInvoice[inv.id].orEmpty()
            val returnedRevenueUsd = invReturns.sumOf { it.totalAmountUsd }.coerceIn(0.0, inv.totalUsd)
            val rawReturnedCostUsd = invReturns.sumOf { ret ->
                val itemCost = itemCostByKey["${inv.id}:${ret.productId}"]?.unitCostUsd
                    ?: if (inv.totalUsd > 0.0001) ret.unitAmountUsd * (inv.totalCostUsd / inv.totalUsd) else 0.0
                itemCost * ret.quantity
            }.coerceIn(0.0, inv.totalCostUsd)

            val netTotalUsd = (inv.totalUsd - returnedRevenueUsd).coerceAtLeast(0.0)
            val netCostUsd = (inv.totalCostUsd - rawReturnedCostUsd).coerceAtLeast(0.0)
            val netProfitUsd = netTotalUsd - netCostUsd
            val profitRatio = if (netTotalUsd > 0.0001) netProfitUsd / netTotalUsd else 0.0
            val costRatio = if (netTotalUsd > 0.0001) netCostUsd / netTotalUsd else 0.0

            val initialPaid = inv.paidUsd.coerceIn(0.0, netTotalUsd)
            val remainingAfterInitial = (netTotalUsd - initialPaid).coerceAtLeast(0.0)

            trackers[inv.id] = MutableInvoiceTracker(
                invoice = inv,
                netTotalUsd = netTotalUsd,
                netCostUsd = netCostUsd,
                netProfitUsd = netProfitUsd,
                profitRatio = profitRatio,
                costRatio = costRatio,
                initialPaidUsd = initialPaid,
                remainingCollectableUsd = remainingAfterInitial
            )

            if (initialPaid > 0.0001) {
                val effRate = resolveRate(inv.exchangeRateAtCreation, inv.createdAt, rateByDate, fallbackRate)
                val realizedCost = initialPaid * costRatio
                val realizedProfit = initialPaid * profitRatio
                events += CashCollectionProfitEvent(
                    id = "sale_init_${inv.id}",
                    timestamp = inv.createdAt,
                    dateKey = NumberFormatter.todayDateKey(inv.createdAt),
                    effectiveRate = effRate,
                    invoiceId = inv.id,
                    invoiceNumber = inv.invoiceNumber,
                    partyName = inv.customerName,
                    sellerUserId = inv.userId,
                    sellerUserName = inv.userName,
                    cashCollectedUsd = initialPaid,
                    cashCollectedSyp = initialPaid * effRate,
                    realizedCostUsd = realizedCost,
                    realizedCostSyp = realizedCost * effRate,
                    realizedProfitUsd = realizedProfit,
                    realizedProfitSyp = realizedProfit * effRate,
                    isDebtCollection = false
                )
            }
        }

        // Process subsequent customer debt collection payments chronologically
        val linkedCollectionSumsByInvoice = mutableMapOf<String, Double>()
        val subsequentCustomerPayments = payments
            .filter { !it.isDeleted && it.direction == "IN" && !isInitialInvoicePayment(it) }
            .sortedBy { it.createdAt }

        subsequentCustomerPayments.forEach { payment ->
            val effRate = resolveRate(payment.exchangeRateAtCreation, payment.createdAt, rateByDate, fallbackRate)
            val invId = payment.invoiceId
            val tracker = invId?.let { trackers[it] }

            if (tracker != null) {
                val applied = payment.amountUsd.coerceIn(0.0, tracker.remainingCollectableUsd)
                if (applied > 0.0001) {
                    tracker.remainingCollectableUsd = (tracker.remainingCollectableUsd - applied).coerceAtLeast(0.0)
                    tracker.debtCollectedUsd += applied
                    linkedCollectionSumsByInvoice[tracker.invoice.id] =
                        (linkedCollectionSumsByInvoice[tracker.invoice.id] ?: 0.0) + applied

                    val realizedCost = applied * tracker.costRatio
                    val realizedProfit = applied * tracker.profitRatio
                    events += CashCollectionProfitEvent(
                        id = "debt_pay_${payment.id}",
                        timestamp = payment.createdAt,
                        dateKey = NumberFormatter.todayDateKey(payment.createdAt),
                        effectiveRate = effRate,
                        invoiceId = tracker.invoice.id,
                        invoiceNumber = tracker.invoice.invoiceNumber,
                        partyName = payment.partyName,
                        sellerUserId = tracker.invoice.userId,
                        sellerUserName = tracker.invoice.userName,
                        cashCollectedUsd = applied,
                        cashCollectedSyp = applied * effRate,
                        realizedCostUsd = realizedCost,
                        realizedCostSyp = realizedCost * effRate,
                        realizedProfitUsd = realizedProfit,
                        realizedProfitSyp = realizedProfit * effRate,
                        isDebtCollection = true
                    )
                }
            } else if (invId == null) {
                // Old or manual customer debt not tied to a sales invoice:
                // cash inflow is recorded, profit stays 0.0 (cost unknown).
                val cashAmt = payment.amountUsd.coerceAtLeast(0.0)
                if (cashAmt > 0.0001) {
                    events += CashCollectionProfitEvent(
                        id = "manual_debt_pay_${payment.id}",
                        timestamp = payment.createdAt,
                        dateKey = NumberFormatter.todayDateKey(payment.createdAt),
                        effectiveRate = effRate,
                        invoiceId = null,
                        invoiceNumber = null,
                        partyName = payment.partyName,
                        sellerUserId = null,
                        sellerUserName = null,
                        cashCollectedUsd = cashAmt,
                        cashCollectedSyp = cashAmt * effRate,
                        realizedCostUsd = 0.0,
                        realizedCostSyp = 0.0,
                        realizedProfitUsd = 0.0,
                        realizedProfitSyp = 0.0,
                        isDebtCollection = true
                    )
                }
            }
        }

        // Legacy safeguard: if an existing backup/database has DebtEntity.paidAmountUsd > recorded PaymentEntity sum
        debts
            .filter { !it.isDeleted && it.partyType == "CUSTOMER" && it.invoiceId != null && it.paidAmountUsd > 0.005 }
            .forEach { debt ->
                val tracker = debt.invoiceId?.let { trackers[it] } ?: return@forEach
                val alreadyLogged = linkedCollectionSumsByInvoice[tracker.invoice.id] ?: 0.0
                val missingLegacyPaid = (debt.paidAmountUsd - alreadyLogged).coerceIn(0.0, tracker.remainingCollectableUsd)
                if (missingLegacyPaid > 0.005) {
                    tracker.remainingCollectableUsd = (tracker.remainingCollectableUsd - missingLegacyPaid).coerceAtLeast(0.0)
                    tracker.debtCollectedUsd += missingLegacyPaid
                    linkedCollectionSumsByInvoice[tracker.invoice.id] = alreadyLogged + missingLegacyPaid

                    val ts = debt.updatedAt.coerceAtLeast(tracker.invoice.createdAt)
                    val effRate = resolveRate(debt.exchangeRateAtCreation, ts, rateByDate, fallbackRate)
                    val realizedCost = missingLegacyPaid * tracker.costRatio
                    val realizedProfit = missingLegacyPaid * tracker.profitRatio
                    events += CashCollectionProfitEvent(
                        id = "legacy_debt_${debt.id}",
                        timestamp = ts,
                        dateKey = NumberFormatter.todayDateKey(ts),
                        effectiveRate = effRate,
                        invoiceId = tracker.invoice.id,
                        invoiceNumber = tracker.invoice.invoiceNumber,
                        partyName = debt.partyName,
                        sellerUserId = tracker.invoice.userId,
                        sellerUserName = tracker.invoice.userName,
                        cashCollectedUsd = missingLegacyPaid,
                        cashCollectedSyp = missingLegacyPaid * effRate,
                        realizedCostUsd = realizedCost,
                        realizedCostSyp = realizedCost * effRate,
                        realizedProfitUsd = realizedProfit,
                        realizedProfitSyp = realizedProfit * effRate,
                        isDebtCollection = true
                    )
                }
            }

        val statuses = trackers.mapValues { (_, t) ->
            val collected = (t.initialPaidUsd + t.debtCollectedUsd).coerceIn(0.0, t.netTotalUsd)
            val remaining = (t.netTotalUsd - collected).coerceAtLeast(0.0)
            val realizedProfit = collected * t.profitRatio
            val expectedProfit = remaining * t.profitRatio
            val status = when {
                remaining <= 0.005 -> "PAID"
                collected > 0.005 -> "PARTIAL"
                else -> "UNPAID"
            }
            InvoiceCashStatus(
                invoice = t.invoice,
                netInvoiceTotalUsd = t.netTotalUsd,
                netInvoiceCostUsd = t.netCostUsd,
                totalAccountingProfitUsd = t.netProfitUsd,
                initialPaidAtSaleUsd = t.initialPaidUsd,
                debtCollectedUsd = t.debtCollectedUsd,
                totalCollectedUsd = collected,
                remainingUncollectedUsd = remaining,
                realizedProfitUsd = realizedProfit,
                expectedProfitUsd = expectedProfit,
                effectivePaymentStatus = status
            )
        }

        val returnedQtyByInv = mutableMapOf<String, Double>()
        val returnedQtyByInvProd = mutableMapOf<String, Double>()
        saleReturnsByInvoice.forEach { (invId, rets) ->
            returnedQtyByInv[invId] = rets.sumOf { it.quantity }
            rets.forEach { r ->
                val k = "$invId:${r.productId}"
                returnedQtyByInvProd[k] = (returnedQtyByInvProd[k] ?: 0.0) + r.quantity
            }
        }

        val totalOpenExpected = statuses.values.sumOf { it.expectedProfitUsd }
        return CashProfitLedger(
            events = events.sortedBy { it.timestamp },
            invoiceStatuses = statuses,
            totalOpenExpectedProfitUsd = totalOpenExpected,
            itemUnitCostByKey = itemCostByKey.mapValues { it.value.unitCostUsd },
            returnedQtyByInvoice = returnedQtyByInv,
            returnedQtyByInvoiceProduct = returnedQtyByInvProd
        )
    }

    fun computePeriodTotals(
        ledger: CashProfitLedger,
        salesInPeriod: List<SalesInvoiceEntity>,
        salesItemsInPeriod: List<SalesInvoiceItemEntity>,
        returnsInPeriod: List<ReturnEntity>,
        startMillis: Long,
        endMillis: Long,
        fallbackRate: Double
    ): PeriodCashProfitTotals {
        val activePeriodSales = salesInPeriod.filter { !it.isDeleted && !it.isCancelled }
        val activePeriodIds = activePeriodSales.map { it.id }.toSet()
        val periodItems = salesItemsInPeriod.filter { !it.isDeleted && it.invoiceId in activePeriodIds }
        val saleItemCostByKey = periodItems.associateBy { "${it.invoiceId}:${it.productId}" }

        val periodSaleReturns = returnsInPeriod.filter { !it.isDeleted && it.returnType == "SALE_RETURN" }
        val grossSalesUsd = activePeriodSales.sumOf { it.subtotalUsd }
        val discountsUsd = activePeriodSales.sumOf { it.discountUsd }
        val salesReturnsUsd = periodSaleReturns.sumOf { it.totalAmountUsd }
        val netSalesUsd = (grossSalesUsd - discountsUsd - salesReturnsUsd).coerceAtLeast(0.0)

        val returnedCogsUsd = periodSaleReturns.sumOf { ret ->
            val key = "${ret.originalInvoiceId}:${ret.productId}"
            val matchedCost = saleItemCostByKey[key]?.unitCostUsd
                ?: ledger.itemUnitCostByKey[key]
                ?: ret.unitAmountUsd * 0.75
            matchedCost * ret.quantity
        }
        val accountingCogsUsd = (activePeriodSales.sumOf { it.totalCostUsd } - returnedCogsUsd).coerceAtLeast(0.0)
        val totalAccountingProfitUsd = netSalesUsd - accountingCogsUsd

        val cashSalesUsd = activePeriodSales.sumOf {
            ledger.invoiceStatuses[it.id]?.initialPaidAtSaleUsd ?: it.paidUsd
        }
        val creditSalesUsd = activePeriodSales.sumOf { inv ->
            val st = ledger.invoiceStatuses[inv.id]
            if (st != null) (st.netInvoiceTotalUsd - st.initialPaidAtSaleUsd).coerceAtLeast(0.0)
            else inv.remainingUsd
        }

        val events = ledger.eventsInRange(startMillis, endMillis)
        val cashSaleEvents = events.filter { !it.isDebtCollection }
        val debtCollectionEvents = events.filter { it.isDebtCollection }

        val debtCollectionsUsd = debtCollectionEvents.sumOf { it.cashCollectedUsd }
        val collectedFromCustomersUsd = cashSalesUsd + debtCollectionsUsd

        val realizedCogsUsd = events.sumOf { it.realizedCostUsd }
        val realizedCogsSyp = events.sumOf { it.realizedCostSyp }
        val realizedFromCash = cashSaleEvents.sumOf { it.realizedProfitUsd }
        val realizedFromDebt = debtCollectionEvents.sumOf { it.realizedProfitUsd }
        val realizedGrossProfitUsd = realizedFromCash + realizedFromDebt
        val realizedGrossProfitSyp = events.sumOf { it.realizedProfitSyp }

        val safeEnd = endMillis.coerceAtLeast(0L)
        val expectedFromCreditUsd = ledger.openExpectedProfitAsOf(safeEnd)
        val expectedFromCreditSyp = expectedFromCreditUsd * (if (fallbackRate > 0.0) fallbackRate else 13500.0)

        return PeriodCashProfitTotals(
            grossSalesUsd = grossSalesUsd,
            discountsUsd = discountsUsd,
            salesReturnsUsd = salesReturnsUsd,
            netSalesUsd = netSalesUsd,
            cashSalesUsd = cashSalesUsd,
            creditSalesUsd = creditSalesUsd,
            debtCollectionsUsd = debtCollectionsUsd,
            collectedFromCustomersUsd = collectedFromCustomersUsd,
            realizedCogsUsd = realizedCogsUsd,
            realizedCogsSyp = realizedCogsSyp,
            totalAccountingCogsUsd = accountingCogsUsd,
            realizedGrossProfitUsd = realizedGrossProfitUsd,
            realizedGrossProfitSyp = realizedGrossProfitSyp,
            realizedProfitFromCashSalesUsd = realizedFromCash,
            realizedProfitFromDebtCollectionsUsd = realizedFromDebt,
            expectedProfitFromCreditUsd = expectedFromCreditUsd,
            expectedProfitFromCreditSyp = expectedFromCreditSyp,
            totalAccountingProfitUsd = totalAccountingProfitUsd
        )
    }

    /**
     * Allocates realized cash profit per sold product/category proportionally to how much of each
     * invoice has actually been collected to date. Uncollected credit sales show 0 realized profit.
     */
    fun realizedRatioForInvoice(
        ledger: CashProfitLedger,
        invoiceId: String
    ): Double {
        val st = ledger.invoiceStatuses[invoiceId] ?: return 0.0
        if (st.netInvoiceTotalUsd <= 0.0001) return 0.0
        return (st.totalCollectedUsd / st.netInvoiceTotalUsd).coerceIn(0.0, 1.0)
    }

    fun calculateSellerCashProfitRows(
        ledger: CashProfitLedger,
        activeInvoices: List<SalesInvoiceEntity>,
        activeItems: List<SalesInvoiceItemEntity>,
        rateByDate: Map<String, Double>,
        fallbackRate: Double,
        formulaMode: ProfitFormulaMode,
        startMillis: Long? = null,
        endMillis: Long? = null
    ): List<com.example.domain.model.WorkerPerformanceRow> {
        val periodInvoices = if (startMillis != null && endMillis != null) {
            activeInvoices.filter { !it.isDeleted && !it.isCancelled && it.createdAt in startMillis..endMillis }
        } else {
            activeInvoices.filter { !it.isDeleted && !it.isCancelled }
        }
        val periodEvents = if (startMillis != null && endMillis != null) {
            ledger.eventsInRange(startMillis, endMillis)
        } else {
            ledger.events
        }

        val qtyByInvoiceId = activeItems
            .filter { !it.isDeleted }
            .groupBy { it.invoiceId }
            .mapValues { (_, list) -> list.sumOf { it.quantity } }

        val userNames = mutableMapOf<String, String>()
        periodInvoices.forEach { userNames[it.userId] = it.userName }
        periodEvents.forEach { ev ->
            val uid = ev.sellerUserId
            val uname = ev.sellerUserName
            if (!uid.isNullOrBlank() && !uname.isNullOrBlank()) {
                userNames.putIfAbsent(uid, uname)
            }
        }

        val allSellerIds = (periodInvoices.map { it.userId } + periodEvents.mapNotNull { it.sellerUserId }).toSet()

        return allSellerIds.map { uid ->
            val invList = periodInvoices.filter { it.userId == uid }
            val evList = periodEvents.filter { it.sellerUserId == uid }

            var salesUsd = 0.0
            var salesSyp = 0.0
            var creditSalesUsd = 0.0
            var expectedProfitUsd = 0.0
            var soldQty = 0.0

            invList.forEach { inv ->
                val dayRate = AccountingAnalyticsCalculator.effectiveInvoiceRate(inv, rateByDate, fallbackRate)
                val st = ledger.invoiceStatuses[inv.id]
                val netInvUsd = st?.netInvoiceTotalUsd ?: inv.totalUsd
                val netCreditUsd = if (st != null) {
                    (st.netInvoiceTotalUsd - st.initialPaidAtSaleUsd).coerceAtLeast(0.0)
                } else {
                    inv.remainingUsd
                }
                val retQty = ledger.returnedQtyByInvoice[inv.id] ?: 0.0
                salesUsd += netInvUsd
                salesSyp += netInvUsd * dayRate
                creditSalesUsd += netCreditUsd
                soldQty += ((qtyByInvoiceId[inv.id] ?: 0.0) - retQty).coerceAtLeast(0.0)
                expectedProfitUsd += st?.expectedProfitUsd ?: 0.0
            }

            val cashCollectedUsd = evList.sumOf { it.cashCollectedUsd }
            val realizedCostUsd = evList.sumOf { it.realizedCostUsd }
            val realizedCostSyp = evList.sumOf { it.realizedCostSyp }
            val realizedProfitUsd = evList.sumOf { it.realizedProfitUsd }
            val realizedProfitSyp = evList.sumOf { it.realizedProfitSyp }

            com.example.domain.model.WorkerPerformanceRow(
                userId = uid,
                userName = userNames[uid] ?: "مستخدم",
                invoiceCount = invList.size,
                soldQuantity = soldQty,
                totalSalesUsd = salesUsd,
                totalSalesSyp = salesSyp,
                totalCostUsd = realizedCostUsd,
                totalCostSyp = realizedCostSyp,
                totalProfitUsd = realizedProfitUsd,
                totalProfitSyp = realizedProfitSyp,
                marginPercent = ProfitEngine.calculateProfitPercent(realizedCostUsd, cashCollectedUsd, formulaMode),
                cashCollectedUsd = cashCollectedUsd,
                creditSalesUsd = creditSalesUsd,
                expectedProfitUsd = expectedProfitUsd
            )
        }.sortedByDescending { it.totalProfitUsd }
    }

    fun isNearZero(value: Double): Boolean = abs(value) <= 0.005
}
