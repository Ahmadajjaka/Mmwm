package com.example.core.notifications

import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.NotificationEntity
import com.example.data.preferences.PreferencesRepository
import com.example.domain.engine.NumberFormatter
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AlertCheckSummary(
    val lowStockCount: Int,
    val dueDebtsCount: Int,
    val overdueDebtsCount: Int,
    val exchangeRateMissing: Boolean
)

@Singleton
class AlertCheckRunner @Inject constructor(
    private val exchangeRateDao: ExchangeRateDao,
    private val inventoryDao: InventoryDao,
    private val financeDao: FinanceDao,
    private val systemDao: SystemDao,
    private val preferencesRepository: PreferencesRepository,
    private val localAlertNotifier: LocalAlertNotifier
) {
    suspend fun runScheduledChecks(postSystemNotifications: Boolean = true): AlertCheckSummary {
        val prefs = preferencesRepository.preferences.first()
        val now = System.currentTimeMillis()
        val today = NumberFormatter.todayDateKey(now)
        val todayRate = exchangeRateDao.getRateForDate(today)
        val latestRate = todayRate?.usdToSypRate ?: exchangeRateDao.getLatestRate()?.usdToSypRate ?: 13500.0

        val rateMissing = todayRate == null
        if (rateMissing) {
            val msg = "لم يتم تحديد سعر صرف الدولار اليوم ($today). يرجى تحديثه من الشاشة الرئيسية."
            systemDao.insertNotification(
                NotificationEntity(
                    title = "تنبيه سعر الصرف اليومي",
                    message = msg,
                    type = "EXCHANGE_RATE"
                )
            )
            if (postSystemNotifications) {
                localAlertNotifier.notifyExchangeRateMissing(today)
            }
        }

        // 50,000+ Scale-Safe Low Stock Check using SQL COUNT + LIMIT 5 preview
        var lowStockCount = 0
        if (prefs.lowStockNotificationsEnabled) {
            val useGlobal = if (prefs.applyGlobalLowStockThreshold) 1 else 0
            val threshold = prefs.lowStockThreshold.coerceAtLeast(0.0)
            lowStockCount = inventoryDao.getReorderProductsCountOnce(useGlobal, threshold)
            if (lowStockCount > 0) {
                val preview = inventoryDao.getReorderProductsPreviewOnce(5, useGlobal, threshold)
                val previewText = preview.joinToString(" • ") { p ->
                    val qStr = NumberFormatter.formatNumber(p.quantity, 1, prefs.digitStyle)
                    "${p.name} ($qStr ${p.retailUnit})"
                }
                val msg = if (previewText.isNotBlank()) {
                    "يوجد $lowStockCount أصناف وصلت لحد التنبيه أو نفدت: $previewText"
                } else {
                    "يوجد $lowStockCount أصناف وصلت لحد التنبيه أو نفدت من المخزون."
                }
                systemDao.insertNotification(
                    NotificationEntity(
                        title = "تنبيه المخزون المنخفض ($lowStockCount)",
                        message = msg,
                        type = "LOW_STOCK"
                    )
                )
                if (postSystemNotifications) {
                    localAlertNotifier.notifyPeriodicLowStockSummary(lowStockCount, preview, prefs.digitStyle)
                }
            }
        }

        // Indexed Debt Due-Date Reminders (Overdue + Due within configured daysAhead)
        var dueDebtsCount = 0
        var overdueDebtsCount = 0
        if (prefs.debtReminderNotificationsEnabled) {
            val cutoffMillis = now + TimeUnit.DAYS.toMillis(prefs.debtReminderDaysAhead.toLong())
            dueDebtsCount = financeDao.getDueOrUpcomingDebtsCountOnce(cutoffMillis)
            if (dueDebtsCount > 0) {
                val previewDebts = financeDao.getDueOrUpcomingDebtsOnce(cutoffMillis, 5)
                overdueDebtsCount = previewDebts.count { (it.dueDateAt ?: now) < now }
                val lines = previewDebts.joinToString(" • ") { d ->
                    val role = if (d.partyType == "CUSTOMER") "لنا" else "علينا"
                    val amt = NumberFormatter.formatDualCurrency(
                        amountUsd = d.remainingAmountUsd,
                        usdToSypRate = latestRate,
                        digitStyle = prefs.digitStyle,
                        usdSymbol = prefs.usdCurrencySymbol,
                        localSymbol = prefs.localCurrencySymbol
                    )
                    "${d.partyName} ($role: $amt)"
                }
                val title = if (overdueDebtsCount > 0) {
                    "تذكير ديون متأخرة ومستحقة ($dueDebtsCount)"
                } else {
                    "تذكير مواعيد استحقاق الديون ($dueDebtsCount)"
                }
                val msg = if (lines.isNotBlank()) lines else "يوجد $dueDebtsCount دين مستحق أو قريب الاستحقاق."
                systemDao.insertNotification(
                    NotificationEntity(
                        title = title,
                        message = msg,
                        type = "DEBT_DUE"
                    )
                )
                if (postSystemNotifications) {
                    localAlertNotifier.notifyPeriodicDebtReminders(
                        totalDueCount = dueDebtsCount,
                        overdueCount = overdueDebtsCount,
                        previewDebts = previewDebts,
                        nowMillis = now,
                        exchangeRate = latestRate,
                        digitStyle = prefs.digitStyle
                    )
                }
            }
        }

        return AlertCheckSummary(
            lowStockCount = lowStockCount,
            dueDebtsCount = dueDebtsCount,
            overdueDebtsCount = overdueDebtsCount,
            exchangeRateMissing = rateMissing
        )
    }
}
