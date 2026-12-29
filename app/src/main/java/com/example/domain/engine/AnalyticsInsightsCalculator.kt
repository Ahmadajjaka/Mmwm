package com.example.domain.engine

import com.example.data.local.dao.SalesRangeSummaryRow
import com.example.data.local.entity.DebtEntity
import java.util.Calendar
import kotlin.math.abs

private const val DAY_MS = 86_400_000L

data class MonthOverMonthComparison(
    val currentMonthLabel: String,
    val previousMonthLabel: String,
    val currentSalesUsd: Double,
    val previousSalesUsd: Double,
    val salesDeltaUsd: Double,
    val salesDeltaPercent: Double?,
    val currentProfitUsd: Double,
    val previousProfitUsd: Double,
    val profitDeltaUsd: Double,
    val profitDeltaPercent: Double?,
    val currentInvoiceCount: Int,
    val previousInvoiceCount: Int,
    val invoiceDeltaCount: Int,
    val invoiceDeltaPercent: Double?
)

enum class DebtAgingBucketKey(val labelAr: String, val isOverdueAlert: Boolean) {
    DAYS_0_7("0–7 أيام", false),
    DAYS_8_30("8–30 يوماً", false),
    DAYS_31_60("31–60 يوماً", true),
    DAYS_60_PLUS("+60 يوماً", true)
}

data class DebtAgingBucketSummary(
    val key: DebtAgingBucketKey,
    val count: Int = 0,
    val totalUsd: Double = 0.0,
    val sharePercent: Double = 0.0
)

data class OverdueDebtorRow(
    val partyId: String,
    val partyName: String,
    val partyType: String,
    val totalOverdueUsd: Double,
    val oldestDays: Int,
    val openCount: Int
)

data class DebtAgingSummary(
    val buckets: List<DebtAgingBucketSummary> = DebtAgingBucketKey.entries.map { DebtAgingBucketSummary(it) },
    val totalOpenUsd: Double = 0.0,
    val totalOpenCount: Int = 0,
    val overdueOver30Count: Int = 0,
    val overdueOver30Usd: Double = 0.0,
    val overdueDebtors: List<OverdueDebtorRow> = emptyList()
)

object AnalyticsInsightsCalculator {

    fun safePercentChange(current: Double, previous: Double): Double? {
        if (abs(previous) < 0.0001) {
            return if (abs(current) < 0.0001) 0.0 else null
        }
        return ((current - previous) / abs(previous)) * 100.0
    }

    fun calculateMonthOverMonth(
        current: SalesRangeSummaryRow,
        previous: SalesRangeSummaryRow,
        currentMonthLabel: String = "هذا الشهر",
        previousMonthLabel: String = "الشهر السابق"
    ): MonthOverMonthComparison {
        val salesDelta = current.totalSalesUsd - previous.totalSalesUsd
        val profitDelta = current.totalProfitUsd - previous.totalProfitUsd
        val invoiceDelta = current.invoiceCount - previous.invoiceCount
        return MonthOverMonthComparison(
            currentMonthLabel = currentMonthLabel,
            previousMonthLabel = previousMonthLabel,
            currentSalesUsd = current.totalSalesUsd,
            previousSalesUsd = previous.totalSalesUsd,
            salesDeltaUsd = salesDelta,
            salesDeltaPercent = safePercentChange(current.totalSalesUsd, previous.totalSalesUsd),
            currentProfitUsd = current.totalProfitUsd,
            previousProfitUsd = previous.totalProfitUsd,
            profitDeltaUsd = profitDelta,
            profitDeltaPercent = safePercentChange(current.totalProfitUsd, previous.totalProfitUsd),
            currentInvoiceCount = current.invoiceCount,
            previousInvoiceCount = previous.invoiceCount,
            invoiceDeltaCount = invoiceDelta,
            invoiceDeltaPercent = safePercentChange(
                current.invoiceCount.toDouble(),
                previous.invoiceCount.toDouble()
            )
        )
    }

    /**
     * Resolves exact start/end epoch bounds for the selected calendar month and the immediately preceding month.
     */
    fun monthAndPreviousMonthBounds(
        year: Int,
        monthZeroBased: Int
    ): Pair<Pair<Long, Long>, Pair<Long, Long>> {
        val currentStart = Calendar.getInstance().apply {
            set(year, monthZeroBased, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val currentEnd = (currentStart.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        val prevStart = (currentStart.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        val prevEnd = (prevStart.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return (currentStart.timeInMillis to currentEnd.timeInMillis) to
            (prevStart.timeInMillis to prevEnd.timeInMillis)
    }

    fun calculateDebtAging(
        debts: List<DebtEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        partyTypeFilter: String? = "CUSTOMER"
    ): DebtAgingSummary {
        val openDebts = debts.filter { d ->
            !d.isDeleted &&
                !d.status.equals("SETTLED", ignoreCase = true) &&
                d.remainingAmountUsd > 0.0001 &&
                (partyTypeFilter == null || d.partyType.equals(partyTypeFilter, ignoreCase = true))
        }
        if (openDebts.isEmpty()) return DebtAgingSummary()

        val counts = IntArray(DebtAgingBucketKey.entries.size)
        val totals = DoubleArray(DebtAgingBucketKey.entries.size)
        val overdueByParty = linkedMapOf<String, MutableList<Pair<DebtEntity, Int>>>()

        var totalUsd = 0.0
        var overdueCount = 0
        var overdueUsd = 0.0

        openDebts.forEach { debt ->
            val anchor = debt.dueDateAt?.takeIf { it > 0L } ?: debt.createdAt
            val ageDays = ((nowMillis - anchor).coerceAtLeast(0L) / DAY_MS).toInt()
            val bucketIdx = when {
                ageDays <= 7 -> 0
                ageDays <= 30 -> 1
                ageDays <= 60 -> 2
                else -> 3
            }
            counts[bucketIdx] += 1
            totals[bucketIdx] += debt.remainingAmountUsd
            totalUsd += debt.remainingAmountUsd

            if (ageDays > 30) {
                overdueCount += 1
                overdueUsd += debt.remainingAmountUsd
                val partyKey = "${debt.partyType}|${debt.partyId.ifBlank { debt.partyName }}"
                overdueByParty.getOrPut(partyKey) { mutableListOf() }.add(debt to ageDays)
            }
        }

        val buckets = DebtAgingBucketKey.entries.mapIndexed { idx, key ->
            val amount = totals[idx]
            DebtAgingBucketSummary(
                key = key,
                count = counts[idx],
                totalUsd = amount,
                sharePercent = if (totalUsd > 0.0) (amount / totalUsd) * 100.0 else 0.0
            )
        }

        val overdueDebtors = overdueByParty.values.map { list ->
            val first = list.first().first
            OverdueDebtorRow(
                partyId = first.partyId,
                partyName = first.partyName.ifBlank { "عميل غير مسمى" },
                partyType = first.partyType,
                totalOverdueUsd = list.sumOf { it.first.remainingAmountUsd },
                oldestDays = list.maxOf { it.second },
                openCount = list.size
            )
        }.sortedWith(compareByDescending<OverdueDebtorRow> { it.totalOverdueUsd }.thenByDescending { it.oldestDays })

        return DebtAgingSummary(
            buckets = buckets,
            totalOpenUsd = totalUsd,
            totalOpenCount = openDebts.size,
            overdueOver30Count = overdueCount,
            overdueOver30Usd = overdueUsd,
            overdueDebtors = overdueDebtors
        )
    }
}
