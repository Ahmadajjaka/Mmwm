
package com.example.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import javax.inject.Inject
import javax.inject.Singleton

data class LowStockAlertItem(
    val productId: String,
    val productName: String,
    val remainingQty: Double,
    val minAlertQuantity: Double,
    val unitName: String
)

@Singleton
class LocalAlertNotifier private constructor(
    private val context: Context?,
    private val preferencesRepository: PreferencesRepository?,
    private val isNoop: Boolean
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        preferencesRepository: PreferencesRepository
    ) : this(context, preferencesRepository, false)

    companion object {
        const val CHANNEL_LOW_STOCK = "mamo_low_stock_channel"
        const val CHANNEL_DEBT_REMINDERS = "mamo_debt_reminders_channel"
        const val CHANNEL_SYSTEM_ALERTS = "mamo_alerts_channel"
        const val CHANNEL_SECURITY_ALERTS = "mamo_security_alerts_channel"
        const val CHANNEL_AI_DOWNLOADS = "mamo_ai_downloads_channel"
        const val CHANNEL_OWNER_BROADCASTS = "mamo_owner_broadcasts_channel"

        const val NOTIF_ID_EXCHANGE_RATE = 1001
        const val NOTIF_ID_PERIODIC_LOW_STOCK = 1002
        const val NOTIF_ID_DEBT_REMINDERS = 1003

        private const val IMMEDIATE_LOW_STOCK_BASE_ID = 2200
        private const val UNUSUAL_SECURITY_ALERT_BASE_ID = 3400
        private const val OWNER_BROADCAST_BASE_ID = 4500

        fun noop(): LocalAlertNotifier =
            LocalAlertNotifier(null, null, true)

        fun hasPostNotificationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return true
            }

            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

            val nm = context.getSystemService(
                NotificationManager::class.java
            ) ?: return

            val lowStockChannel = NotificationChannel(
                CHANNEL_LOW_STOCK,
                "تنبيهات نقص المخزون",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description =
                    "إشعارات فورية ودورية عند نزول أي صنف إلى حد الطلب أو دونه"
            }

            val debtChannel = NotificationChannel(
                CHANNEL_DEBT_REMINDERS,
                "تذكير الديون والاستحقاقات",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description =
                    "تنبيهات الديون المستحقة والمتأخرة للزبائن والموردين"
            }

            val systemChannel = NotificationChannel(
                CHANNEL_SYSTEM_ALERTS,
                "تنبيهات المتجر وسعر الصرف",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description =
                    "تنبيهات سعر الصرف والنسخ الاحتياطي"
            }

            val securityChannel = NotificationChannel(
                CHANNEL_SECURITY_ALERTS,
                "الرقابة الإدارية والتنبيهات الأمنية",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description =
                    "تنبيهات فورية للعمليات الحساسة أو المحاولات غير الاعتيادية"
            }

            val aiDownloadsChannel = NotificationChannel(
                CHANNEL_AI_DOWNLOADS,
                "تنزيل نماذج الذكاء الاصطناعي",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description =
                    "متابعة تقدم تحميل نماذج الذكاء الاصطناعي المحلية في الخلفية"
            }

            val ownerBroadcastsChannel = NotificationChannel(
                CHANNEL_OWNER_BROADCASTS,
                "إشعارات وإعلانات الإدارة",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات وتحديثات عامة يرسلها مالك التطبيق لجميع المستخدمين"
                enableVibration(true)
            }

            nm.createNotificationChannel(lowStockChannel)
            nm.createNotificationChannel(debtChannel)
            nm.createNotificationChannel(systemChannel)
            nm.createNotificationChannel(securityChannel)
            nm.createNotificationChannel(aiDownloadsChannel)
            nm.createNotificationChannel(ownerBroadcastsChannel)
        }
    }

    suspend fun notifyImmediateLowStock(
        items: List<LowStockAlertItem>
    ) {
        if (isNoop || items.isEmpty()) return

        val ctx = context ?: return

        val prefs = runCatching {
            preferencesRepository?.preferences?.first()
        }.getOrNull() ?: AppPreferences()

        if (!prefs.lowStockNotificationsEnabled) return
        if (!hasPostNotificationPermission(ctx)) return

        ensureChannels(ctx)

        if (items.size == 1) {
            val item = items.first()
            val isOut = item.remainingQty <= 0.0

            val title = if (isOut) {
                "نفاد صنف: ${item.productName}"
            } else {
                "انخفاض مخزون: ${item.productName}"
            }

            val qtyStr = NumberFormatter.formatNumber(
                item.remainingQty,
                1,
                prefs.digitStyle
            )

            val minStr = NumberFormatter.formatNumber(
                item.minAlertQuantity,
                1,
                prefs.digitStyle
            )

            val body = if (isOut) {
                "نفد رصيد ${item.productName} بالكامل (حد التنبيه: $minStr ${item.unitName})."
            } else {
                "الكمية المتبقية: $qtyStr ${item.unitName} — وصل لحد الطلب ($minStr ${item.unitName})."
            }

            val notifId =
                IMMEDIATE_LOW_STOCK_BASE_ID +
                    abs(item.productId.hashCode() % 1000)

            post(
                ctx,
                CHANNEL_LOW_STOCK,
                notifId,
                title,
                body,
                NotificationCompat.PRIORITY_HIGH
            )
        } else {
            val title =
                "تنبيه مخزون: ${items.size} أصناف وصلت لحد الطلب"

            val summary = items.take(5).joinToString(" • ") { item ->
                val q = NumberFormatter.formatNumber(
                    item.remainingQty,
                    1,
                    prefs.digitStyle
                )
                "${item.productName} ($q ${item.unitName})"
            }

            val fullBody = if (items.size > 5) {
                "$summary + ${items.size - 5} أصناف أخرى"
            } else {
                summary
            }

            post(
                ctx,
                CHANNEL_LOW_STOCK,
                NOTIF_ID_PERIODIC_LOW_STOCK,
                title,
                fullBody,
                NotificationCompat.PRIORITY_HIGH
            )
        }
    }

    fun notifyPeriodicLowStockSummary(
        totalCount: Int,
        previewProducts: List<ProductEntity>,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ) {
        val ctx = context ?: return

        if (totalCount <= 0) return
        if (!hasPostNotificationPermission(ctx)) return

        ensureChannels(ctx)

        val title = "تنبيه المخزون المنخفض ($totalCount صنف)"

        val previewLine = previewProducts.take(5).joinToString("\n") { p ->
            val q = NumberFormatter.formatNumber(
                p.quantity,
                1,
                digitStyle
            )

            val min = NumberFormatter.formatNumber(
                p.minAlertQuantity,
                1,
                digitStyle
            )

            "• ${p.name}: متبقي $q ${p.retailUnit} (الحد $min)"
        }

        val extra = if (
            totalCount > previewProducts.size.coerceAtMost(5)
        ) {
            "\n+ ${totalCount - previewProducts.size.coerceAtMost(5)} أصناف أخرى بحاجة لإعادة طلب"
        } else {
            ""
        }

        val message = if (previewLine.isNotBlank()) {
            previewLine + extra
        } else {
            "يوجد $totalCount أصناف وصلت لحد الطلب أو نفدت."
        }

        post(
            ctx,
            CHANNEL_LOW_STOCK,
            NOTIF_ID_PERIODIC_LOW_STOCK,
            title,
            message,
            NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyPeriodicDebtReminders(
        totalDueCount: Int,
        overdueCount: Int,
        previewDebts: List<DebtEntity>,
        nowMillis: Long,
        exchangeRate: Double,
        digitStyle: DigitStyle = DigitStyle.ENGLISH
    ) {
        val ctx = context ?: return

        if (totalDueCount <= 0) return
        if (!hasPostNotificationPermission(ctx)) return

        ensureChannels(ctx)

        val title = if (overdueCount > 0) {
            "تذكير ديون متأخرة ومستحقة ($totalDueCount)"
        } else {
            "تذكير بمواعيد استحقاق الديون ($totalDueCount)"
        }

        val lines = previewDebts.take(5).joinToString("\n") { d ->
            val roleLabel = if (d.partyType == "CUSTOMER") {
                "دين لي"
            } else {
                "دين عليّ"
            }

            val due = d.dueDateAt ?: nowMillis
            val diffDays = TimeUnit.MILLISECONDS.toDays(
                due - nowMillis
            )

            val timingLabel = when {
                due < nowMillis -> "متأخر"
                diffDays <= 0L -> "يستحق اليوم"
                else -> "خلال $diffDays يوم"
            }

            val amt = NumberFormatter.formatDualCurrency(
                d.remainingAmountUsd,
                exchangeRate,
                digitStyle
            )

            "• ${d.partyName} ($roleLabel - $timingLabel): $amt"
        }

        val extra = if (
            totalDueCount > previewDebts.size.coerceAtMost(5)
        ) {
            "\n+ ${totalDueCount - previewDebts.size.coerceAtMost(5)} ديون أخرى مستحقة"
        } else {
            ""
        }

        val message = if (lines.isNotBlank()) {
            lines + extra
        } else {
            "يوجد $totalDueCount دين مستحق أو قريب الاستحقاق."
        }

        post(
            ctx,
            CHANNEL_DEBT_REMINDERS,
            NOTIF_ID_DEBT_REMINDERS,
            title,
            message,
            NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyExchangeRateMissing(todayKey: String) {
        val ctx = context ?: return

        if (!hasPostNotificationPermission(ctx)) return

        ensureChannels(ctx)

        post(
            ctx = ctx,
            channelId = CHANNEL_SYSTEM_ALERTS,
            notifId = NOTIF_ID_EXCHANGE_RATE,
            title = "تنبيه سعر الصرف اليومي",
            message = "لم يتم تحديد سعر صرف الدولار اليوم ($todayKey). يرجى تحديثه من الشاشة الرئيسية.",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyUnusualActivity(
        title: String,
        message: String,
        isCritical: Boolean = true
    ) {
        if (isNoop) return
        val ctx = context ?: return
        if (!hasPostNotificationPermission(ctx)) return
        ensureChannels(ctx)
        val notifId = UNUSUAL_SECURITY_ALERT_BASE_ID + abs((title + message).hashCode() % 900)
        post(
            ctx = ctx,
            channelId = CHANNEL_SECURITY_ALERTS,
            notifId = notifId,
            title = title,
            message = message,
            priority = if (isCritical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyOwnerBroadcast(
        broadcastId: String,
        title: String,
        message: String,
        isImportant: Boolean = false
    ) {
        if (isNoop) return
        val ctx = context ?: return
        if (!hasPostNotificationPermission(ctx)) return
        ensureChannels(ctx)

        val launchIntent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = launchIntent?.let {
            val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            PendingIntent.getActivity(
                ctx,
                OWNER_BROADCAST_BASE_ID + abs(broadcastId.hashCode() % 900),
                it,
                piFlags
            )
        }

        val notifId = OWNER_BROADCAST_BASE_ID + abs(broadcastId.hashCode() % 900)
        post(
            ctx = ctx,
            channelId = CHANNEL_OWNER_BROADCASTS,
            notifId = notifId,
            title = title,
            message = message,
            priority = if (isImportant) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT,
            contentIntent = contentIntent
        )
    }

    private fun post(
        ctx: Context,
        channelId: String,
        notifId: Int,
        title: String,
        message: String,
        priority: Int,
        contentIntent: PendingIntent? = null
    ) {
        if (!hasPostNotificationPermission(ctx)) return

        try {
            val singleLineSummary =
                message.lineSequence().firstOrNull().orEmpty()

            val builder = NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(singleLineSummary)
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(message)
                )
                .setPriority(priority)
                .setAutoCancel(true)

            if (contentIntent != null) {
                builder.setContentIntent(contentIntent)
            }

            NotificationManagerCompat.from(ctx).notify(
                notifId,
                builder.build()
            )
        } catch (e: SecurityException) {
            // قد تُسحب صلاحية الإشعارات أثناء التنفيذ
            return
        }
    }
}
