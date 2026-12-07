package com.example.domain.engine

import com.example.core.export.SpreadsheetEngine
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SupplierEntity
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class DatabaseGroundingContext(
    val structuredPromptContext: String,
    val summaryBadge: String,
    val matchedProductsCount: Int = 0,
    val matchedCustomersCount: Int = 0,
    val matchedSuppliersCount: Int = 0,
    val matchedInvoicesCount: Int = 0
)

/**
 * محرك استخراج الحقائق من قاعدة SQLite بالزمن الحقيقي (High-Scale RAG Grounding Engine).
 * مصمم للعمل على قواعد بيانات 50,000+ صنف باستخدام استعلامات SQL مفهرسة ومحدودة (LIMIT/COUNT)
 * دون تحميل كامل الجداول في الذاكرة، مع الالتزام الكامل بصلاحيات الموظف.
 */
@Singleton
class DatabaseRagGroundingEngine @Inject constructor(
    private val inventoryDao: InventoryDao,
    private val partyDao: PartyDao,
    private val invoiceDao: InvoiceDao,
    private val financeDao: FinanceDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val systemDao: SystemDao,
    private val userDao: UserDao
) {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)

    suspend fun buildGroundingContext(
        question: String,
        report: ComprehensiveFinancialReport? = null,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        canViewProfits: Boolean = true,
        canViewCostPrice: Boolean = true
    ): DatabaseGroundingContext = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val stagnantCutoff = now - TimeUnit.DAYS.toMillis(30)
        val latestRate = exchangeRateDao.getLatestRate()?.usdToSypRate ?: report?.exchangeRateUsed ?: 13500.0
        val stats = inventoryDao.getInventorySummaryStatsOnce(latestRate, stagnantCutoff)
        val categories = inventoryDao.getCategoriesOnce().associate { it.id to it.name }
        val customersCount = systemDao.countCustomers()
        val suppliersCount = systemDao.countSuppliers()
        val salesCount = systemDao.countSalesInvoices()
        val purchaseCount = systemDao.countPurchaseInvoices()
        val openDebtsCount = systemDao.countDebts()
        val usersCount = userDao.getAllUsersOnce().count { !it.isDeleted && it.isActive }

        val searchTerms = extractSearchKeywords(question)
        val matchedProducts = linkedMapOf<String, ProductEntity>()
        val matchedCustomers = linkedMapOf<String, CustomerEntity>()
        val matchedSuppliers = linkedMapOf<String, SupplierEntity>()
        val matchedSales = linkedMapOf<String, SalesInvoiceEntity>()
        val matchedPurchases = linkedMapOf<String, PurchaseInvoiceEntity>()

        for (term in searchTerms) {
            inventoryDao.getProductsPagedOnce(
                query = term,
                categoryId = null,
                onlyInStock = 0,
                stockFilter = "ALL",
                stagnantCutoff = stagnantCutoff,
                limit = 4,
                offset = 0
            ).forEach { matchedProducts.putIfAbsent(it.id, it) }

            partyDao.searchCustomersPagedOnce(term, 4).forEach { matchedCustomers.putIfAbsent(it.id, it) }
            partyDao.searchSuppliersPagedOnce(term, 4).forEach { matchedSuppliers.putIfAbsent(it.id, it) }
            invoiceDao.searchSalesInvoicesOnce(term, 3).forEach { matchedSales.putIfAbsent(it.id, it) }
            invoiceDao.searchPurchaseInvoicesOnce(term, 3).forEach { matchedPurchases.putIfAbsent(it.id, it) }
        }

        val lowStockPreview = inventoryDao.getLowStockPreviewOnce(5)
        val outOfStockPreview = inventoryDao.getOutOfStockPreviewOnce(4)
        val stagnantPreview = inventoryDao.getStagnantPreviewOnce(stagnantCutoff, 4)
        val openDebts = financeDao.getTopOpenDebtsOnce(6)
        val topCustomers = partyDao.getTopReceivableCustomersOnce(4)
        val topSuppliers = partyDao.getTopPayableSuppliersOnce(4)
        val recentSales = invoiceDao.getRecentSalesInvoicesOnce(4)
        val recentPurchases = invoiceDao.getRecentPurchaseInvoicesOnce(3)
        val recentExpenses = financeDao.getRecentExpensesOnce(4)

        fun usd(v: Double) = NumberFormatter.formatCurrency(v, CurrencyCode.USD, digitStyle)
        fun dual(v: Double) = NumberFormatter.formatDualCurrency(v, latestRate, digitStyle)
        fun num(v: Double) = NumberFormatter.formatNumber(v, 1, digitStyle)

        val contextText = buildString {
            appendLine("=== لقطة حية من قاعدة بيانات متجر خردوات المامو (${dateFmt.format(Date(now))}) ===")
            appendLine("• سعر الصرف الحالي: 1$ = ${NumberFormatter.formatNumber(latestRate, 0, digitStyle)} ل.س")
            appendLine("• حجم المتجر: ${stats.totalCount} صنف (متوفر: ${stats.inStockCount} | قرب نفاد: ${stats.lowStockCount} | نافد: ${stats.outOfStockCount} | راكد +30يوم: ${stats.stagnantCount})")
            appendLine("• الزبائن: $customersCount | الموردون: $suppliersCount | الموظفون النشطون: $usersCount")
            appendLine("• فواتير المبيع: $salesCount | فواتير الشراء: $purchaseCount | قيود الديون المسجلة: $openDebtsCount")
            appendLine("• إجمالي قيمة المخزون بسعر المبيع: ${usd(stats.totalRetailUsd)}")
            if (canViewCostPrice) {
                appendLine("• إجمالي قيمة المخزون بالتكلفة: ${dual(stats.totalCostUsd)}")
            } else {
                appendLine("• ملاحظة صلاحية: هذا المستخدم لا يملك صلاحية الاطلاع على أسعار التكلفة والأرباح؛ لا تذكر أي تكلفة أو ربح.")
            }

            if (report != null) {
                val pb = report.profitBreakdown
                val ss = report.salesSummary
                val ps = report.purchaseSummary
                val cf = report.cashFlow
                val bs = report.capitalSheet
                appendLine()
                appendLine("=== الملخص المالي للفترة (${report.periodTitle}) ===")
                appendLine("• صافي المبيعات: ${dual(ss.netSalesUsd)} (${ss.invoiceCount} فاتورة) — نقدي: ${usd(pb.cashSalesUsd)} / آجل: ${usd(pb.creditSalesUsd)}")
                appendLine("• التحصيل النقدي الفعلي: ${usd(pb.totalCollectedCashUsd)} | المشتريات: ${usd(ps.totalPurchasesUsd)}")
                appendLine("• رصيد الصندوق النقدي الحالي: ${dual(cf.closingCashUsd)}")
                appendLine("• ديون الزبائن المفتوحة: ${usd(bs.customerReceivablesUsd)} | ديون الموردين علينا: ${usd(bs.supplierPayablesUsd)}")
                appendLine("• المصاريف والخسائر التشغيلية: ${usd(pb.operatingExpensesUsd + pb.operatingLossesUsd)}")
                if (canViewProfits && canViewCostPrice) {
                    appendLine("• تكلفة البضاعة المباعة المحققة (WAC COGS): ${usd(pb.movingWacCogsUsd)}")
                    appendLine("• الربح الإجمالي النقدي المحقق: ${usd(pb.realizedGrossProfitUsd)} | صافي الربح النقدي: ${dual(pb.realizedNetProfitUsd)}")
                    appendLine("• الربح المتوقع من الديون غير المحصلة: ${usd(pb.expectedProfitFromUncollectedUsd)}")
                }
                if (ss.topSellingProducts.isNotEmpty()) {
                    appendLine("• الأكثر مبيعاً: " + ss.topSellingProducts.take(4).joinToString("؛ ") {
                        "${it.productName} (${num(it.quantityMoved)} ${it.unitName} = ${usd(it.revenueOrCostUsd)})"
                    })
                }
            }

            if (matchedProducts.isNotEmpty()) {
                appendLine()
                appendLine("=== أصناف مطابقة لبحثك في المخزون ===")
                matchedProducts.values.take(6).forEach { p ->
                    val cat = categories[p.categoryId] ?: "غير مصنف"
                    val costPart = if (canViewCostPrice) " | شراء=${p.purchasePrice} ${p.purchaseCurrency}" else ""
                    val barcodePart = p.barcode?.takeIf { it.isNotBlank() }?.let { b -> " [باركود:$b]" }.orEmpty()
                    appendLine("• ${p.name}$barcodePart ($cat): المتوفر=${num(p.quantity)} ${p.retailUnit} (جملة:${p.wholesaleUnit}=${num(p.unitsPerWholesale)}) | حد الطلب=${num(p.minAlertQuantity)} | مفرق=${p.retailPrice} ${p.retailCurrency} | جملة=${p.wholesalePrice} ${p.wholesaleCurrency}$costPart")
                }
            }

            if (matchedCustomers.isNotEmpty()) {
                appendLine()
                appendLine("=== زبائن مطابقون لبحثك ===")
                matchedCustomers.values.take(5).forEach { c ->
                    appendLine("• زبون: ${c.name} ${c.phone?.let { "($it)" } ?: ""} — رصيد الدين المفتوح: ${dual(c.currentBalanceUsd)}")
                }
            }

            if (matchedSuppliers.isNotEmpty()) {
                appendLine()
                appendLine("=== موردون مطابقون لبحثك ===")
                matchedSuppliers.values.take(5).forEach { s ->
                    appendLine("• مورد: ${s.name} ${s.phone?.let { "($it)" } ?: ""} — المتبقي له: ${dual(s.currentBalanceUsd)}")
                }
            }

            if (matchedSales.isNotEmpty() || matchedPurchases.isNotEmpty()) {
                appendLine()
                appendLine("=== فواتير مطابقة لبحثك ===")
                matchedSales.values.take(4).forEach { inv ->
                    appendLine("• فاتورة مبيع #${inv.invoiceNumber} (${inv.customerName ?: "عميل نقدي"}): الإجمالي=${usd(inv.totalUsd)} | مدفوع=${usd(inv.paidUsd)} | متبقي=${usd(inv.remainingUsd)} | ${dateFmt.format(Date(inv.createdAt))}")
                }
                matchedPurchases.values.take(4).forEach { inv ->
                    appendLine("• فاتورة شراء #${inv.invoiceNumber} (${inv.supplierName ?: "مورد"}): الإجمالي=${usd(inv.totalUsd)} | مدفوع=${usd(inv.paidUsd)} | متبقي=${usd(inv.remainingUsd)} | ${dateFmt.format(Date(inv.createdAt))}")
                }
            }

            if (outOfStockPreview.isNotEmpty() || lowStockPreview.isNotEmpty()) {
                appendLine()
                appendLine("=== تنبيهات المخزون الحالية ===")
                outOfStockPreview.forEach { p ->
                    appendLine("• [نافد] ${p.name} (0 ${p.retailUnit} — حد الطلب ${num(p.minAlertQuantity)})")
                }
                lowStockPreview.forEach { p ->
                    appendLine("• [منخفض] ${p.name}: متبقي ${num(p.quantity)} ${p.retailUnit} (حد الطلب ${num(p.minAlertQuantity)})")
                }
            }

            if (stagnantPreview.isNotEmpty()) {
                appendLine("• عينة أصناف راكدة (+30 يوم): " + stagnantPreview.joinToString("؛ ") { "${it.name} (${num(it.quantity)} ${it.retailUnit})" })
            }

            if (openDebts.isNotEmpty() || topCustomers.isNotEmpty() || topSuppliers.isNotEmpty()) {
                appendLine()
                appendLine("=== أهم الديون والذمم ===")
                openDebts.take(5).forEach { d ->
                    val dir = if (d.partyType == "CUSTOMER") "لنا على الزبون" else "علينا للمورد"
                    val dueStr = d.dueDateAt?.let { due ->
                        if (due < now) "متأخر (${dateFmt.format(Date(due))})" else "يستحق ${dateFmt.format(Date(due))}"
                    } ?: "بدون موعد"
                    appendLine("• $dir ${d.partyName}: متبقي ${usd(d.remainingAmountUsd)} — $dueStr")
                }
                if (topCustomers.isNotEmpty()) {
                    appendLine("• أعلى زبائن مديونين: " + topCustomers.joinToString("؛ ") { "${it.name} (${usd(it.currentBalanceUsd)})" })
                }
                if (topSuppliers.isNotEmpty()) {
                    appendLine("• أعلى موردين دائنين: " + topSuppliers.joinToString("؛ ") { "${it.name} (${usd(it.currentBalanceUsd)})" })
                }
            }

            if (recentSales.isNotEmpty() || recentPurchases.isNotEmpty() || recentExpenses.isNotEmpty()) {
                appendLine()
                appendLine("=== أحدث الحركات ===")
                recentSales.take(3).forEach { s ->
                    appendLine("• مبيع #${s.invoiceNumber} (${s.customerName ?: "نقدي"}): ${usd(s.totalUsd)} (${dateFmt.format(Date(s.createdAt))})")
                }
                recentPurchases.take(2).forEach { p ->
                    appendLine("• شراء #${p.invoiceNumber} (${p.supplierName ?: "مورد"}): ${usd(p.totalUsd)} (${dateFmt.format(Date(p.createdAt))})")
                }
                recentExpenses.take(3).forEach { e ->
                    appendLine("• مصروف (${e.category}): ${usd(e.amountUsd)} ${e.note?.let { "- $it" } ?: ""} (${dateFmt.format(Date(e.expenseDateAt))})")
                }
            }
        }.trim()

        val badgeParts = mutableListOf<String>()
        if (matchedProducts.isNotEmpty()) badgeParts += "${matchedProducts.size} صنف مطابق"
        if (matchedCustomers.isNotEmpty()) badgeParts += "${matchedCustomers.size} زبون"
        if (matchedSuppliers.isNotEmpty()) badgeParts += "${matchedSuppliers.size} مورد"
        if (matchedSales.isNotEmpty() || matchedPurchases.isNotEmpty()) {
            badgeParts += "${matchedSales.size + matchedPurchases.size} فاتورة"
        }
        if (badgeParts.isEmpty()) {
            badgeParts += "ملخص ${stats.totalCount} صنف"
            if (openDebts.isNotEmpty()) badgeParts += "${openDebts.size} ديون نشطة"
        } else {
            badgeParts += "إحصائيات المتجر الحية"
        }

        DatabaseGroundingContext(
            structuredPromptContext = contextText,
            summaryBadge = "تم الفحص المباشر: ${badgeParts.joinToString(" • ")}",
            matchedProductsCount = matchedProducts.size,
            matchedCustomersCount = matchedCustomers.size,
            matchedSuppliersCount = matchedSuppliers.size,
            matchedInvoicesCount = matchedSales.size + matchedPurchases.size
        )
    }

    internal fun extractSearchKeywords(question: String): List<String> {
        val cleaned = question.trim()
            .replace(Regex("[\"'،؟?!.:;()\\[\\]{}/\\\\]"), " ")
        val stopWords = setOf(
            "ما", "وما", "كم", "وكم", "كيف", "وكيف", "هل", "وهل", "اين", "واين", "متى", "ومتى", "لماذا",
            "من", "في", "على", "عن", "الى", "مع", "عند", "عندي", "لدي", "لديه", "لديها", "يوجد", "توجد",
            "هذا", "هذه", "التي", "الذي", "الذين", "كل", "جميع", "بعض", "اكثر", "اقل", "عليه", "عليها",
            "هو", "هي", "هم", "انا", "نحن", "انت", "لي", "لنا", "علي", "علينا",
            "صنف", "اصناف", "منتج", "منتجات", "سلعة", "بضاعة", "سعر", "وسعر", "اسعار", "كمية", "متوفر", "ومتوفر",
            "مخزون", "جرد", "مبيع", "مبيعات", "شراء", "مشتريات", "فاتورة", "فواتير", "ربح", "ارباح",
            "كاش", "صندوق", "دين", "ديون", "ذمم", "زبون", "زبائن", "عميل", "عملاء", "مورد", "موردين",
            "مصروف", "مصاريف", "راس", "مال", "ميزانية", "اليوم", "الشهر", "الاسبوع",
            "احسب", "اعطني", "تقرير", "ملخص", "حلل", "تحليل", "اخبرني", "ماهو", "ماهي", "اعرض",
            "الموجود", "المتوفر", "الناقص", "النفاد", "الراكد", "المديون", "المستحق", "المتاخر"
        )
        return cleaned.split(Regex("\\s+"))
            .map { it.trim() }
            .filter { token ->
                token.length >= 2 &&
                    SpreadsheetEngine.normalizeArabicNameKey(token) !in stopWords
            }
            .distinct()
            .take(8)
    }
}
