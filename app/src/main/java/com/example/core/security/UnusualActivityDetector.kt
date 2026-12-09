package com.example.core.security

import com.example.core.notifications.LocalAlertNotifier
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.NotificationEntity
import com.example.domain.engine.NumberFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class AnomalyEvaluation(
    val isUnusual: Boolean,
    val severity: String, // INFO, WARNING, CRITICAL
    val alertTitle: String? = null,
    val alertMessage: String? = null
)

@Singleton
class UnusualActivityDetector @Inject constructor(
    private val systemDao: SystemDao,
    private val localAlertNotifier: LocalAlertNotifier
) {
    companion object {
        const val HIGH_DISCOUNT_PERCENT_THRESHOLD = 20.0
        const val STOCKTAKE_VARIANCE_USD_THRESHOLD = 100.0
        const val CASH_CLOSING_VARIANCE_USD_THRESHOLD = 20.0
        const val FAILED_PIN_ALERT_THRESHOLD = 3
    }

    fun evaluateSale(
        invoiceNumber: Long,
        subtotalUsd: Double,
        discountUsd: Double,
        totalUsd: Double,
        totalCostUsd: Double,
        userName: String
    ): AnomalyEvaluation {
        val discountPct = if (subtotalUsd > 0.005) (discountUsd / subtotalUsd) * 100.0 else 0.0
        val belowCost = totalCostUsd > 0.0 && totalUsd + 0.01 < totalCostUsd
        return when {
            belowCost -> AnomalyEvaluation(
                isUnusual = true,
                severity = "CRITICAL",
                alertTitle = "تنبيه بيع بأقل من التكلفة (#$invoiceNumber)",
                alertMessage = "نفّذ $userName فاتورة #$invoiceNumber بمبلغ ${NumberFormatter.formatNumber(totalUsd, 2)}$ أقل من التكلفة (${NumberFormatter.formatNumber(totalCostUsd, 2)}$)."
            )
            discountPct >= HIGH_DISCOUNT_PERCENT_THRESHOLD -> AnomalyEvaluation(
                isUnusual = true,
                severity = "WARNING",
                alertTitle = "تنبيه خصم مرتفع على فاتورة (#$invoiceNumber)",
                alertMessage = "تم منح خصم بنسبة ${NumberFormatter.formatNumber(discountPct, 1)}% بواسطة $userName على الفاتورة #$invoiceNumber."
            )
            else -> AnomalyEvaluation(isUnusual = false, severity = "INFO")
        }
    }

    fun evaluateStocktakeVariance(
        sessionTitle: String,
        varianceItemsCount: Int,
        totalItemsCount: Int,
        netVarianceUsd: Double,
        shortageUsd: Double,
        userName: String
    ): AnomalyEvaluation {
        val absImpact = maxOf(abs(netVarianceUsd), shortageUsd)
        val pctVariance = if (totalItemsCount > 0) (varianceItemsCount.toDouble() / totalItemsCount) * 100.0 else 0.0
        return if (absImpact >= STOCKTAKE_VARIANCE_USD_THRESHOLD || pctVariance >= 25.0) {
            AnomalyEvaluation(
                isUnusual = true,
                severity = if (shortageUsd >= STOCKTAKE_VARIANCE_USD_THRESHOLD) "CRITICAL" else "WARNING",
                alertTitle = "تنبيه فرق جرد غير اعتيادي ($sessionTitle)",
                alertMessage = "سجّل $userName فرق جرد بقيمة عجز ${NumberFormatter.formatNumber(shortageUsd, 2)}$ وصافي ${NumberFormatter.formatNumber(netVarianceUsd, 2)}$."
            )
        } else {
            AnomalyEvaluation(isUnusual = false, severity = "INFO")
        }
    }

    fun evaluateCashClosingVariance(
        dateKey: String,
        varianceUsd: Double,
        userName: String
    ): AnomalyEvaluation {
        val absVar = abs(varianceUsd)
        return if (absVar >= CASH_CLOSING_VARIANCE_USD_THRESHOLD) {
            val status = if (varianceUsd < 0) "عجز" else "زيادة"
            AnomalyEvaluation(
                isUnusual = true,
                severity = if (varianceUsd < 0) "CRITICAL" else "WARNING",
                alertTitle = "تنبيه فرق إغلاق صندوق ($dateKey)",
                alertMessage = "سجّل $userName $status في الصندوق بمقدار ${NumberFormatter.formatNumber(absVar, 2)}$ بتاريخ $dateKey."
            )
        } else {
            AnomalyEvaluation(isUnusual = false, severity = "INFO")
        }
    }

    /**
     * Call inside DB transaction for NotificationEntity persistence, then call emitSystemNotification outside.
     */
    suspend fun recordNotificationInTransaction(
        title: String,
        message: String,
        type: String,
        referenceId: String?,
        userId: String
    ) {
        systemDao.insertNotification(
            NotificationEntity(
                title = title,
                message = message,
                type = type,
                referenceId = referenceId,
                createdBy = userId
            )
        )
    }

    suspend fun emitUnusualAlert(
        title: String,
        message: String,
        referenceId: String? = null,
        userId: String = "SYSTEM",
        type: String = "SECURITY_ALERT"
    ) {
        systemDao.insertNotification(
            NotificationEntity(
                title = title,
                message = message,
                type = type,
                referenceId = referenceId,
                createdBy = userId
            )
        )
        localAlertNotifier.notifyUnusualActivity(title, message, isCritical = true)
    }

    fun notifyLocalOnly(title: String, message: String, isCritical: Boolean = true) {
        localAlertNotifier.notifyUnusualActivity(title, message, isCritical)
    }

    suspend fun logAuditSafe(
        userId: String,
        userName: String,
        actionType: String,
        entityType: String,
        entityId: String?,
        details: String,
        referenceCode: String? = null,
        oldValue: String? = null,
        newValue: String? = null,
        severity: String = "INFO",
        isUnusual: Boolean = false
    ) {
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = userId,
                userName = userName,
                actionType = actionType,
                entityType = entityType,
                entityId = entityId,
                details = details,
                referenceCode = referenceCode,
                oldValue = oldValue,
                newValue = newValue,
                severity = severity,
                isUnusual = isUnusual,
                createdBy = userId
            )
        )
    }
}
