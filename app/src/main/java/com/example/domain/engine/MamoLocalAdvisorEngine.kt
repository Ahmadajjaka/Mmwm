package com.example.domain.engine

import com.example.core.export.SpreadsheetEngine
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.StocktakeDraftRow
import kotlin.math.abs

data class AdvisorInventoryAlertItem(
    val productName: String,
    val quantity: Double,
    val minAlertQuantity: Double,
    val baseUnit: String
)

data class AdvisorInventorySnapshot(
    val totalProductsCount: Int = 0,
    val outOfStockCount: Int = 0,
    val lowStockCount: Int = 0,
    val stagnantCount: Int = 0,
    val outOfStockTop: List<AdvisorInventoryAlertItem> = emptyList(),
    val lowStockTop: List<AdvisorInventoryAlertItem> = emptyList(),
    val stagnantTop: List<AdvisorInventoryAlertItem> = emptyList()
)

/**
 * المستشار المحاسبي المحلي الذكي (MAMO Local Smart Advisor)
 * يعمل محلياً 100% بالاعتماد على بيانات SQLite الحقيقية دون أي اتصال خارجي أو Gemini API.
 */
object MamoLocalAdvisorEngine {

    val suggestedQuestions: List<String> = listOf(
        "أين ذهبت الأموال ولماذا يختلف الكاش عن الربح؟",
        "ما هو صافي الربح الحقيقي وما حالة المبيعات؟",
        "ما أكثر الأصناف مبيعاً والأصناف الراكدة؟",
        "ما الأصناف التي أوشكت على النفاد وتحتاج طلبية؟",
        "كم ديون الزبائن لنا وديون الموردين علينا؟",
        "ما وضع رأس المال والميزانية وقيمة المخزون؟"
    )

    fun answerQuestion(
        question: String,
        report: ComprehensiveFinancialReport,
        stocktakeRows: List<StocktakeDraftRow>,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        canViewProfits: Boolean = true,
        canViewCostPrice: Boolean = true
    ): String {
        val outTop = ArrayList<AdvisorInventoryAlertItem>(5)
        val lowTop = ArrayList<AdvisorInventoryAlertItem>(5)
        val stagTop = ArrayList<AdvisorInventoryAlertItem>(5)
        var outCount = 0
        var lowCount = 0
        var stagCount = 0
        for (row in stocktakeRows) {
            if (row.isOutOfStock) {
                outCount++
                if (outTop.size < 5) {
                    outTop.add(AdvisorInventoryAlertItem(row.productName, row.systemQty, row.minAlertQuantity, row.baseUnit))
                }
            } else if (row.isLowStock) {
                lowCount++
                if (lowTop.size < 5) {
                    lowTop.add(AdvisorInventoryAlertItem(row.productName, row.systemQty, row.minAlertQuantity, row.baseUnit))
                }
            }
            if (row.isSlowMoving && row.systemQty > 0.0) {
                stagCount++
                if (stagTop.size < 5) {
                    stagTop.add(AdvisorInventoryAlertItem(row.productName, row.systemQty, row.minAlertQuantity, row.baseUnit))
                }
            }
        }
        val snapshot = AdvisorInventorySnapshot(
            totalProductsCount = report.totalProductsCount.coerceAtLeast(stocktakeRows.size),
            outOfStockCount = outCount,
            lowStockCount = lowCount,
            stagnantCount = stagCount.coerceAtLeast(report.stagnantProductsCount),
            outOfStockTop = outTop,
            lowStockTop = lowTop,
            stagnantTop = stagTop
        )
        return answerQuestion(
            question = question,
            report = report,
            inventorySnapshot = snapshot,
            digitStyle = digitStyle,
            canViewProfits = canViewProfits,
            canViewCostPrice = canViewCostPrice
        )
    }

    fun answerQuestion(
        question: String,
        report: ComprehensiveFinancialReport,
        inventorySnapshot: AdvisorInventorySnapshot,
        digitStyle: DigitStyle = DigitStyle.ENGLISH,
        canViewProfits: Boolean = true,
        canViewCostPrice: Boolean = true
    ): String {
        val q = SpreadsheetEngine.normalizeArabicNameKey(question)
        val rate = report.exchangeRateUsed
        fun fmtUsd(v: Double) = NumberFormatter.formatCurrency(v, CurrencyCode.USD, digitStyle)
        fun fmtDual(v: Double) = NumberFormatter.formatDualCurrency(v, rate, digitStyle)
        fun fmtNum(v: Double) = NumberFormatter.formatNumber(v, 1, digitStyle)

        val pb = report.profitBreakdown
        val cf = report.cashFlow
        val bs = report.capitalSheet
        val ss = report.salesSummary
        val ps = report.purchaseSummary

        // 1) أين ذهبت الأموال / فرق الكاش عن الربح
        if (q.contains("اين ذهبت") || q.contains("الاموال") || q.contains("الكاش") ||
            q.contains("الصندوق") || q.contains("التدفق") || q.contains("يختلف") || q.contains("سيوله")
        ) {
            val topOutflow = report.outflowCategories.filter { it.totalUsd > 0.0 }.take(4)
            return buildString {
                appendLine("تحليل حركة النقدية وأين ذهبت الأموال (${report.periodTitle}):")
                appendLine("• رصيد الصندوق التراكمي الحالي: ${fmtDual(cf.closingCashUsd)}")
                appendLine("• المقبوضات النقدية خلال الفترة: ${fmtUsd(cf.totalInflowsUsd)} (مبيعات نقدية ${fmtUsd(cf.cashSalesReceivedUsd)} + تحصيل ديون ${fmtUsd(cf.customerDebtCollectionsUsd)})")
                appendLine("• المدفوعات النقدية خلال الفترة: ${fmtUsd(cf.totalOutflowsUsd)} (مشتريات نقدية ${fmtUsd(cf.cashPurchasesPaidUsd)} + سداد موردين ${fmtUsd(cf.supplierDebtPaymentsUsd)} + مصاريف ${fmtUsd(cf.operatingExpensesPaidUsd)} + سحوبات المالك ${fmtUsd(cf.ownerWithdrawalsUsd)})")
                if (ss.creditSalesUsd > 0.0 || pb.expectedProfitFromUncollectedUsd > 0.0) {
                    appendLine("• سبب الفرق عن الربح: الديون والمبيعات الآجلة (${fmtUsd(ss.creditSalesUsd)}) لا تدخل الصندوق ولا تُحسب في الربح النقدي المحقق؛ لها ربح متوقع (${fmtUsd(pb.expectedProfitFromUncollectedUsd)}) يتحقق عند التحصيل. كما أن شراء بضاعة للمخزون يستهلك سيولة ولا يُحسب مصروفاً إلا عند البيع.")
                }
                if (topOutflow.isNotEmpty()) {
                    appendLine("• أعلى بنود الصرف:")
                    topOutflow.forEach { cat ->
                        appendLine("  - ${cat.category}: ${fmtUsd(cat.totalUsd)} (${NumberFormatter.formatPercent(cat.sharePercent, digitStyle)})")
                    }
                }
            }.trim()
        }

        // 2) الأرباح والخسائر والمبيعات
        if (q.contains("ربح") || q.contains("ارباح") || q.contains("مبيعات") || q.contains("دخل") || q.contains("اداء")) {
            return buildString {
                appendLine("ملخص المبيعات والربحية النقدية (${report.periodTitle}):")
                appendLine("• عدد الفواتير الصالحة: ${NumberFormatter.formatNumber(ss.invoiceCount.toDouble(), 0, digitStyle)} فاتورة")
                appendLine("• إجمالي المبيعات (الصافي): ${fmtDual(ss.netSalesUsd)}")
                appendLine("• المبيعات النقدية: ${fmtUsd(pb.cashSalesUsd)} | المبيعات الآجلة (الديون): ${fmtUsd(pb.creditSalesUsd)}")
                appendLine("• إجمالي المبالغ المحصلة فعلياً: ${fmtUsd(pb.totalCollectedCashUsd)} (نقدي ${fmtUsd(pb.cashSalesUsd)} + تحصيل ديون ${fmtUsd(pb.debtCollectionsUsd)})")
                appendLine("• إجمالي ديون العملاء المفتوحة: ${fmtUsd(pb.customerReceivablesUsd)}")
                appendLine("• الخصومات والمرتجعات: خصم ${fmtUsd(ss.discountsUsd)} • مرتجعات ${fmtUsd(ss.returnsUsd)}")
                if (canViewProfits && canViewCostPrice) {
                    appendLine("• تكلفة البضاعة المحققة فعلياً (COGS): ${fmtUsd(pb.movingWacCogsUsd)}")
                    appendLine("• الربح النقدي المحقق فعلياً: ${fmtUsd(pb.realizedGrossProfitUsd)} (هامش ${NumberFormatter.formatPercent(pb.grossMarginPercent, digitStyle)})")
                    if (pb.realizedProfitFromDebtCollectionsUsd > 0.005) {
                        appendLine("  - منه ربح تحقق من تحصيل الديون: ${fmtUsd(pb.realizedProfitFromDebtCollectionsUsd)}")
                    }
                    appendLine("• الربح المتوقع من المبيعات غير المحصلة: ${fmtUsd(pb.expectedProfitFromUncollectedUsd)}")
                    appendLine("• المصاريف والخسائر: ${fmtUsd(pb.operatingExpensesUsd + pb.operatingLossesUsd)}")
                    appendLine("• صافي الربح النقدي بعد المصروفات: ${fmtDual(pb.realizedNetProfitUsd)} (هامش ${NumberFormatter.formatPercent(pb.netMarginPercent, digitStyle)})")
                    appendLine("• الربح الكامن غير المحقق في المخزون الحالي: ${fmtUsd(pb.unrealizedInventoryPotentialProfitUsd)}")
                } else {
                    appendLine("• تفاصيل التكلفة وصافي الربح مخفية حسب صلاحيات المستخدم الحالية.")
                }
                val bestDay = ss.bestDays.firstOrNull()
                if (bestDay != null) {
                    appendLine("• أفضل يوم بيع: ${bestDay.dateKey} بمبيعات ${fmtUsd(bestDay.totalSalesUsd)} (${bestDay.invoiceCount} فاتورة).")
                }
            }.trim()
        }

        // 3) تنبيهات النفاد وحد الطلب والجرد (تُفحص قبل بنود الأصناف العامة حتى لا تتداخل مع كلمة "الأصناف")
        if (q.contains("نفاد") || q.contains("نقص") || q.contains("عجز") || q.contains("حد الطلب") || q.contains("جرد") || q.contains("طلبي")) {
            return buildString {
                appendLine("موقف الجرد وتنبيهات المخزون:")
                appendLine("• إجمالي الأصناف النشطة: ${inventorySnapshot.totalProductsCount} صنف")
                appendLine("• أصناف نافدة تماماً (الكمية ≤ 0): ${inventorySnapshot.outOfStockCount} صنف")
                inventorySnapshot.outOfStockTop.forEach {
                    appendLine("  - ${it.productName} (${it.baseUnit} — حد الطلب: ${fmtNum(it.minAlertQuantity)})")
                }
                appendLine("• أصناف وصلت لحد إعادة الطلب: ${inventorySnapshot.lowStockCount} صنف")
                inventorySnapshot.lowStockTop.forEach {
                    appendLine("  - ${it.productName}: متبقي ${fmtNum(it.quantity)} ${it.baseUnit} من أصل حد ${fmtNum(it.minAlertQuantity)}")
                }
                if (canViewCostPrice) {
                    appendLine("• قيمة المخزون الإجمالية بالتكلفة: ${fmtDual(bs.inventoryCostValueUsd)}")
                }
            }.trim()
        }

        // 4) الأصناف الأعلى مبيعاً والأقل مبيعاً والراكدة
        if (q.contains("راكد") || q.contains("مبيع") || q.contains("اصناف") || q.contains("منتج") || q.contains("بطيء")) {
            val top = ss.topSellingProducts.take(5)
            val least = ss.leastSellingProducts.take(4)
            return buildString {
                appendLine("تحليل حركة الأصناف (${report.periodTitle}):")
                if (top.isEmpty()) {
                    appendLine("• لا توجد مبيعات أصناف مسجلة خلال هذه الفترة.")
                } else {
                    appendLine("• الأكثر مبيعاً:")
                    top.forEachIndexed { idx, p ->
                        val profitText = if (canViewProfits) " | ربح ${fmtUsd(p.profitUsd)}" else ""
                        appendLine("  ${idx + 1}. ${p.productName} (${fmtNum(p.quantityMoved)} ${p.unitName}) — ${fmtUsd(p.revenueOrCostUsd)}$profitText")
                    }
                }
                if (least.isNotEmpty()) {
                    appendLine("• الأقل مبيعاً:")
                    least.forEach { p ->
                        appendLine("  - ${p.productName}: ${fmtNum(p.quantityMoved)} ${p.unitName} (${fmtUsd(p.revenueOrCostUsd)})")
                    }
                }
                appendLine("• إجمالي الأصناف الراكدة (لم تُبع منذ +30 يوماً): ${inventorySnapshot.stagnantCount} صنف")
                inventorySnapshot.stagnantTop.forEach { s ->
                    appendLine("  - ${s.productName} | متاح: ${fmtNum(s.quantity)} ${s.baseUnit}")
                }
            }.trim()
        }

        // 5) الديون والموردين والزبائن
        if (q.contains("دين") || q.contains("ديون") || q.contains("زبائن") || q.contains("ذمم") || q.contains("مورد")) {
            val totalRec = report.kpis.firstOrNull { it.keyName == "CUSTOMER_RECEIVABLES" }?.valueUsd ?: bs.customerReceivablesUsd
            val totalPay = report.kpis.firstOrNull { it.keyName == "SUPPLIER_PAYABLES" }?.valueUsd ?: bs.supplierPayablesUsd
            return buildString {
                appendLine("تقرير الديون والالتزامات:")
                appendLine("• ديون الزبائن لنا (ذمم مدينة غير محصلة): ${fmtDual(totalRec)}")
                if (canViewProfits && pb.expectedProfitFromUncollectedUsd > 0.0) {
                    appendLine("• الربح المتوقع من ديون المبيعات (لا يُحسب ربحاً حقيقياً حتى السداد): ${fmtDual(pb.expectedProfitFromUncollectedUsd)}")
                }
                appendLine("• ديون الموردين علينا (ذمم دائنة): ${fmtDual(totalPay)}")
                appendLine("• صافي المركز الائتماني (ما لنا - ما علينا): ${fmtDual(totalRec - totalPay)}")
                appendLine("• المشتريات في الفترة: ${fmtUsd(ps.totalPurchasesUsd)} (${ps.invoiceCount} فاتورة، مدفوع ${fmtUsd(ps.paidToSuppliersUsd)}، متبقي ${fmtUsd(ps.remainingToSuppliersUsd)})")
                if (ps.topSuppliers.isNotEmpty()) {
                    appendLine("• أبرز الموردين:")
                    ps.topSuppliers.take(3).forEach { s ->
                        appendLine("  - ${s.supplierName}: مشتريات ${fmtUsd(s.totalPurchasedUsd)} (متبقي له ${fmtUsd(s.remainingUsd)})")
                    }
                }
            }.trim()
        }

        // 6) رأس المال والميزانية
        if (q.contains("راس المال") || q.contains("ميزاني") || q.contains("اصول") || q.contains("حقوق")) {
            return buildString {
                appendLine("قائمة المركز المالي ورأس المال:")
                appendLine("• الأصول الإجمالية: ${fmtDual(bs.totalAssetsUsd)}")
                appendLine("  - الصندوق النقدي: ${fmtUsd(bs.cashBalanceUsd)}")
                appendLine("  - المخزون بالتكلفة: ${if (canViewCostPrice) fmtUsd(bs.inventoryCostValueUsd) else "***"}")
                appendLine("  - ذمم الزبائن: ${fmtUsd(bs.customerReceivablesUsd)}")
                appendLine("  - الأصول والمعدات الأخرى: ${fmtUsd(bs.otherAssetsUsd)}")
                appendLine("• الالتزامات (ديون الموردين): ${fmtUsd(bs.supplierPayablesUsd)}")
                appendLine("• صافي حقوق الملكية ورأس المال الحالي: ${fmtDual(bs.netCapitalEquityUsd)}")
                appendLine("• رأس المال المدفوع الصافي: ${fmtUsd(bs.paidInCapitalUsd)} | السحوبات التراكمية: ${fmtUsd(bs.cumulativeWithdrawalsUsd)}")
                appendLine("• حالة توازن المعادلة (الأصول = الالتزامات + الملكية): ${if (bs.equationBalanced) "متوازنة ✓" else "تحتاج مراجعة"}")
            }.trim()
        }

        // 7) رد شامل ذكي عند الأسئلة العامة
        return buildString {
            appendLine("الملخص التنفيذي الشامل (${report.periodTitle} — تحليل محلي من قاعدة SQLite):")
            appendLine("• إجمالي المبيعات (الصافي): ${fmtDual(ss.netSalesUsd)} (${ss.invoiceCount} فاتورة) — نقدي ${fmtUsd(pb.cashSalesUsd)} / آجل ${fmtUsd(pb.creditSalesUsd)}")
            appendLine("• المبالغ المحصلة فعلياً: ${fmtUsd(pb.totalCollectedCashUsd)} | المشتريات: ${fmtDual(ps.totalPurchasesUsd)}")
            if (canViewProfits && canViewCostPrice) {
                appendLine("• الربح النقدي المحقق فعلياً: ${fmtUsd(pb.realizedGrossProfitUsd)} | صافي الربح النقدي: ${fmtDual(pb.realizedNetProfitUsd)}")
                appendLine("• الربح المتوقع من المبيعات غير المحصلة: ${fmtUsd(pb.expectedProfitFromUncollectedUsd)}")
            }
            appendLine("• رصيد الصندوق: ${fmtUsd(cf.closingCashUsd)} | قيمة المخزون بالتكلفة: ${if (canViewCostPrice) fmtUsd(bs.inventoryCostValueUsd) else "***"}")
            appendLine("• ديون الزبائن لنا: ${fmtUsd(bs.customerReceivablesUsd)} | للموردين علينا: ${fmtUsd(bs.supplierPayablesUsd)}")
            if (report.smartInsights.isNotEmpty()) {
                appendLine("\nأبرز التوصيات المباشرة:")
                report.smartInsights.take(4).forEach { insight ->
                    appendLine("• $insight")
                }
            }
            val delta = report.kpis.firstOrNull { it.keyName == "TOTAL_SALES" }?.deltaPercent
            if (delta != null && abs(delta) >= 1.0) {
                val dir = if (delta >= 0) "ارتفعت" else "انخفضت"
                appendLine("• مقارنة بالفترة السابقة: المبيعات $dir بنسبة ${NumberFormatter.formatPercent(abs(delta), digitStyle)}.")
            }
        }.trim()
    }
}
