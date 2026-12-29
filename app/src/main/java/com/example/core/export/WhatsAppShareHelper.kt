package com.example.core.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import java.io.File

data class WhatsAppShareRequest(
    val pdfFile: File?,
    val messageText: String,
    val phoneNumber: String? = null,
    val chooserTitle: String = "مشاركة عبر واتساب"
)

object WhatsAppShareHelper {

    const val WHATSAPP_PACKAGE = "com.whatsapp"
    const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"

    fun normalizeWhatsAppPhone(phone: String?): String? {
        val raw = phone?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val digitsOnly = raw.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return null
        val stripped = if (digitsOnly.startsWith("00")) digitsOnly.drop(2) else digitsOnly
        return stripped.takeIf { it.length >= 7 }
    }

    fun resolveWhatsAppPackage(packageManager: PackageManager): String? {
        val candidates = listOf(WHATSAPP_PACKAGE, WHATSAPP_BUSINESS_PACKAGE)
        for (pkg in candidates) {
            val installed = try {
                packageManager.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
            if (installed) return pkg
        }
        return null
    }

    fun buildSalesInvoiceWhatsAppText(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences
    ): String {
        val storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" }
        val subtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }
        val dispCurr = CurrencyCode.fromCode(invoice.displayCurrency)
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol
        val totalDisp = CurrencyConverter.fromUsd(invoice.totalUsd, dispCurr, invoice.exchangeRateAtCreation)
        val paidDisp = CurrencyConverter.fromUsd(invoice.paidUsd, dispCurr, invoice.exchangeRateAtCreation)
        val remDisp = CurrencyConverter.fromUsd(invoice.remainingUsd, dispCurr, invoice.exchangeRateAtCreation)
        return buildString {
            appendLine("*$storeName*")
            appendLine(subtitle)
            appendLine("فاتورة مبيعات #${invoice.invoiceNumber}")
            appendLine("التاريخ: ${NumberFormatter.formatDateTime(invoice.createdAt, prefs.digitStyle)}")
            appendLine("الزبون: ${invoice.customerName.ifBlank { "زبون نقدي" }}")
            if (items.isNotEmpty()) {
                appendLine("الأصناف (${items.size}):")
                items.take(15).forEach { item ->
                    val lineDisp = CurrencyConverter.fromUsd(item.lineTotalUsd, dispCurr, invoice.exchangeRateAtCreation)
                    appendLine(
                        "• ${item.productName}: ${NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle)} ${item.unitName} = " +
                            NumberFormatter.formatInvoiceCurrency(lineDisp, dispCurr, prefs.digitStyle, usdSym, localSym)
                    )
                }
                if (items.size > 15) {
                    appendLine("... و ${items.size - 15} أصناف أخرى في ملف PDF المرفق")
                }
            }
            appendLine("الإجمالي: ${NumberFormatter.formatInvoiceCurrency(totalDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}")
            appendLine("المدفوع: ${NumberFormatter.formatInvoiceCurrency(paidDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}")
            if (invoice.remainingUsd > 0.005) {
                appendLine("المتبقي: ${NumberFormatter.formatInvoiceCurrency(remDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}")
            }
            if (prefs.storePhone.isNotBlank()) {
                appendLine("للتواصل: ${prefs.storePhone}")
            }
        }.trim()
    }

    fun buildStatementWhatsAppText(
        partyName: String,
        isCustomer: Boolean,
        balanceUsd: Double,
        debts: List<DebtEntity>,
        rate: Double,
        prefs: AppPreferences
    ): String {
        val storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" }
        val subtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol
        val openDebts = debts.filter { !it.isDeleted && it.status != "SETTLED" && it.remainingAmountUsd > 0.005 }
        return buildString {
            appendLine("*$storeName*")
            appendLine(subtitle)
            appendLine(if (isCustomer) "كشف حساب زبون: $partyName" else "كشف حساب مورّد: $partyName")
            appendLine("الرصيد الحالي: ${NumberFormatter.formatDualCurrency(balanceUsd, rate, prefs.digitStyle, usdSym, localSym)}")
            if (openDebts.isNotEmpty()) {
                appendLine("الذمم المفتوحة (${openDebts.size}):")
                openDebts.take(10).forEach { d ->
                    val dueStr = d.dueDateAt?.let { " | استحقاق: ${NumberFormatter.todayDateKey(it)}" }.orEmpty()
                    appendLine(
                        "• ${NumberFormatter.todayDateKey(d.createdAt)}: متبقي " +
                            NumberFormatter.formatCurrency(d.remainingAmountUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym) +
                            dueStr
                    )
                }
            }
            if (prefs.storePhone.isNotBlank()) {
                appendLine("للتواصل: ${prefs.storePhone}")
            }
        }.trim()
    }

    fun buildWhatsAppShareIntent(
        context: Context,
        pdfFile: File?,
        text: String,
        phoneNumber: String? = null,
        targetPackage: String? = null
    ): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            if (pdfFile != null) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
                normalizeWhatsAppPhone(phoneNumber)?.let { digits ->
                    putExtra("jid", "$digits@s.whatsapp.net")
                }
            }
        }
    }

    fun shareToWhatsApp(
        context: Context,
        request: WhatsAppShareRequest
    ): Boolean {
        val pkg = resolveWhatsAppPackage(context.packageManager)
        if (pkg != null) {
            val directIntent = buildWhatsAppShareIntent(
                context = context,
                pdfFile = request.pdfFile,
                text = request.messageText,
                phoneNumber = request.phoneNumber,
                targetPackage = pkg
            )
            val launched = try {
                context.startActivity(directIntent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
            if (launched) return true
        }
        val fallbackIntent = buildWhatsAppShareIntent(
            context = context,
            pdfFile = request.pdfFile,
            text = request.messageText,
            phoneNumber = request.phoneNumber,
            targetPackage = null
        )
        return try {
            context.startActivity(Intent.createChooser(fallbackIntent, request.chooserTitle))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun buildOverdueDebtReminderText(
        debtorName: String,
        overdueAmountUsd: Double,
        oldestDays: Int,
        openCount: Int,
        storeName: String,
        storePhone: String = "",
        digitStyle: com.example.domain.model.DigitStyle = com.example.domain.model.DigitStyle.ENGLISH
    ): String {
        val cleanStore = storeName.ifBlank { "خردوات المامو" }
        val amountText = NumberFormatter.formatCurrency(overdueAmountUsd, CurrencyCode.USD, digitStyle)
        val daysText = NumberFormatter.formatNumber(oldestDays.toDouble(), 0, digitStyle)
        val countText = NumberFormatter.formatNumber(openCount.toDouble(), 0, digitStyle)
        return buildString {
            appendLine("السلام عليكم أستاذ ${debtorName.ifBlank { "الكريم" }}،")
            appendLine("تحية طيبة من *$cleanStore*.")
            appendLine("نود تذكيركم بلطف بوجود رصيد مستحق متأخر منذ *$daysText يوماً*:")
            appendLine("• المبلغ المتبقي: *$amountText* ($countText دفعة/فاتورة مفتوحة)")
            appendLine("نرجو التكرم بمراجعة الحساب أو التواصل لتنسيق السداد في الوقت المناسب لكم.")
            if (storePhone.isNotBlank()) {
                appendLine("للاستفسار: $storePhone")
            }
            append("شاكرين تعاونكم الدائم")
        }
    }
}
