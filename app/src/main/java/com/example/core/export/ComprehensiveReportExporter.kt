package com.example.core.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withTranslation
import com.example.R
import com.example.core.printing.MamoInvoiceArtRenderer
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.StocktakeDraftRow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class ComprehensiveReportExporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val cairoTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) ?: Typeface.DEFAULT
    }

    private fun exportsDir(): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun generateArchivedReportPdf(
        archive: MonthlyReportArchiveEntity,
        prefs: AppPreferences,
        showProfits: Boolean,
        showCosts: Boolean
    ): File {
        val report = runCatching {
            json.decodeFromString<ComprehensiveFinancialReport>(archive.snapshotJson)
        }.getOrNull()
        if (report != null) {
            return generateComprehensiveReportPdf(
                report = report,
                stocktakeRows = emptyList(),
                prefs = prefs,
                showProfits = showProfits,
                showCosts = showCosts,
                fileNamePrefix = "mamo_archive_${archive.periodKey}"
            )
        }
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val canvas = page.canvas
        val df = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        val range = "${df.format(Date(archive.periodStartMillis))} — ${df.format(Date(archive.periodEndMillis))}"
        drawOfficialHeader(canvas, 595f, 842f, prefs, archive.title, range, 1)
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 11f; color = "#0F172A".toColorInt()
        }
        drawRtlText(
            canvas,
            "المبيعات: ${NumberFormatter.formatCurrency(archive.totalSalesUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}\n" +
                "المشتريات: ${NumberFormatter.formatCurrency(archive.totalPurchasesUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}\n" +
                "المصاريف التشغيلية: ${NumberFormatter.formatCurrency(archive.operatingExpensesUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}\n" +
                if (showProfits) "صافي الربح: ${NumberFormatter.formatCurrency(archive.netProfitUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}" else "",
            bodyPaint,
            530,
            32f,
            190f,
            Layout.Alignment.ALIGN_NORMAL
        )
        drawOfficialFooterAndStamp(canvas, 595f, 842f, prefs, 1)
        doc.finishPage(page)
        val out = File(exportsDir(), "mamo_archive_${archive.periodKey}.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        return out
    }

    /**
     * يولّد تقرير مالي شهري/مخصص A4 متعدد الصفحات بنفس الهوية البصرية الرسمية لفواتير متجر خردوات المامو
     * (الشعار الذهبي والأزرق الداكن، الأمواج المتقاطعة، الجداول الكحلية المخططة، والختم الأزرق المقوس).
     */
    fun generateComprehensiveReportPdf(
        report: ComprehensiveFinancialReport,
        stocktakeRows: List<StocktakeDraftRow>,
        prefs: AppPreferences,
        showProfits: Boolean,
        showCosts: Boolean,
        fileNamePrefix: String = "mamo_financial_report"
    ): File {
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val logicalW = 595f
        val logicalH = 842f
        val d = prefs.digitStyle
        val uSym = prefs.usdCurrencySymbol
        val lSym = prefs.localCurrencySymbol

        val navyColor = "#1A334D".toColorInt()
        val goldColor = "#C89B4B".toColorInt()
        val rowEvenColor = "#F5F7FA".toColorInt()
        val rowOddColor = "#FFFFFF".toColorInt()

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 12f; color = navyColor; isFakeBoldText = true
        }
        val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 9.2f; color = Color.WHITE; isFakeBoldText = true
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 8.8f; color = "#0F172A".toColorInt()
        }
        val cellBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 8.8f; color = navyColor; isFakeBoldText = true
        }
        val subNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 8.5f; color = "#475569".toColorInt()
        }
        val navyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyColor; style = Paint.Style.FILL }
        val goldStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor; style = Paint.Style.STROKE; strokeWidth = 1.2f }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#CBD5E1".toColorInt(); style = Paint.Style.STROKE; strokeWidth = 0.7f }
        val rowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        var y = drawOfficialHeader(
            canvas,
            logicalW,
            logicalH,
            prefs,
            "التقرير المالي الشامل — ${report.periodTitle}",
            "${report.dateRangeLabel}  |  سعر الصرف: ${NumberFormatter.formatNumber(report.exchangeRateUsed, 0, d)} $lSym",
            pageNum
        )

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > logicalH - 72f) {
                drawOfficialFooterAndStamp(canvas, logicalW, logicalH, prefs, pageNum, drawStamp = false)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                y = drawCompactContinuationHeader(canvas, logicalW, logicalH, prefs, report.periodTitle, pageNum)
            }
        }

        fun drawSectionTitle(title: String) {
            ensureSpace(34f)
            canvas.drawLine(28f, y + 6f, logicalW - 28f, y + 6f, goldStroke)
            y = drawRtlText(canvas, title, sectionPaint, 539, 28f, y + 10f, Layout.Alignment.ALIGN_NORMAL) + 6f
        }

        fun redactIfHidden(valueStr: String, keyName: String): String {
            val isProfit = keyName == "GROSS_PROFIT" || keyName == "NET_PROFIT"
            val isCost = keyName == "INVENTORY_VALUE"
            return when {
                isProfit && !showProfits -> "***"
                isCost && !showCosts -> "***"
                else -> valueStr
            }
        }

        fun drawTwoColTable(headers: Pair<String, String>, rows: List<Pair<String, String>>) {
            ensureSpace(26f)
            canvas.drawRect(28f, y, logicalW - 28f, y + 20f, navyFill)
            drawRtlText(canvas, headers.first, thPaint, 300, 260f, y + 4f, Layout.Alignment.ALIGN_NORMAL)
            drawRtlText(canvas, headers.second, thPaint, 220, 34f, y + 4f, Layout.Alignment.ALIGN_OPPOSITE)
            y += 20f
            rows.forEachIndexed { idx, (label, value) ->
                ensureSpace(22f)
                rowBgPaint.color = if (idx % 2 == 0) rowEvenColor else rowOddColor
                canvas.drawRect(28f, y, logicalW - 28f, y + 19f, rowBgPaint)
                canvas.drawRect(28f, y, logicalW - 28f, y + 19f, borderPaint)
                drawRtlText(canvas, label, cellPaint, 300, 260f, y + 4f, Layout.Alignment.ALIGN_NORMAL)
                drawRtlText(canvas, value, cellBoldPaint, 220, 34f, y + 4f, Layout.Alignment.ALIGN_OPPOSITE)
                y += 19f
            }
            y += 10f
        }

        // Section 1: 14 KPIs
        drawSectionTitle("1. المؤشرات المالية الرئيسية (14 مؤشر)")
        val kpiRows = report.kpis.map { kpi ->
            val formatted = redactIfHidden(
                NumberFormatter.formatDualCurrencyExact(kpi.valueUsd, kpi.valueSyp, d, uSym, lSym),
                kpi.keyName
            )
            kpi.titleAr to formatted
        }
        drawTwoColTable("المؤشر المالي" to "القيمة ($uSym / $lSym)", kpiRows)

        // Section 2: True Cash-Basis Profit P&L
        if (showProfits && showCosts) {
            drawSectionTitle("2. قائمة الدخل والأرباح النقدية الحقيقية (الربح المحقق عند التحصيل)")
            val pb = report.profitBreakdown
            val plRows = listOf(
                "إجمالي المبيعات قبل الخصم" to NumberFormatter.formatDualCurrency(pb.grossSalesUsd, report.exchangeRateUsed, d, uSym, lSym),
                "الخصومات ومرتجعات المبيعات" to NumberFormatter.formatCurrency(pb.discountsUsd + pb.salesReturnsUsd, CurrencyCode.USD, d, uSym, lSym),
                "إجمالي المبيعات (الصافي)" to NumberFormatter.formatDualCurrency(pb.netSalesUsd, report.exchangeRateUsed, d, uSym, lSym),
                "المبيعات النقدية" to NumberFormatter.formatDualCurrency(pb.cashSalesUsd, report.exchangeRateUsed, d, uSym, lSym),
                "المبيعات الآجلة (الديون)" to NumberFormatter.formatDualCurrency(pb.creditSalesUsd, report.exchangeRateUsed, d, uSym, lSym),
                "تحصيل ديون العملاء في الفترة" to NumberFormatter.formatDualCurrency(pb.debtCollectionsUsd, report.exchangeRateUsed, d, uSym, lSym),
                "إجمالي المبالغ المحصلة فعلياً" to NumberFormatter.formatDualCurrency(pb.totalCollectedCashUsd, report.exchangeRateUsed, d, uSym, lSym),
                "إجمالي ديون العملاء المفتوحة" to NumberFormatter.formatDualCurrency(pb.customerReceivablesUsd, report.exchangeRateUsed, d, uSym, lSym),
                "الربح المتوقع من المبيعات غير المحصلة" to NumberFormatter.formatDualCurrency(pb.expectedProfitFromUncollectedUsd, report.exchangeRateUsed, d, uSym, lSym),
                "تكلفة البضاعة المحققة فعلياً (COGS)" to NumberFormatter.formatDualCurrency(pb.movingWacCogsUsd, report.exchangeRateUsed, d, uSym, lSym),
                "الربح النقدي المحقق فعلياً (هامش ${NumberFormatter.formatPercent(pb.grossMarginPercent, d)})" to NumberFormatter.formatDualCurrency(pb.realizedGrossProfitUsd, report.exchangeRateUsed, d, uSym, lSym),
                "المصاريف التشغيلية والتالف والخسائر" to NumberFormatter.formatCurrency(pb.operatingExpensesUsd + pb.operatingLossesUsd, CurrencyCode.USD, d, uSym, lSym),
                "صافي الربح النقدي بعد المصاريف (هامش ${NumberFormatter.formatPercent(pb.netMarginPercent, d)})" to NumberFormatter.formatDualCurrency(pb.realizedNetProfitUsd, report.exchangeRateUsed, d, uSym, lSym),
                "الربح الكامن غير المحقق بالمخزون" to NumberFormatter.formatDualCurrency(pb.unrealizedInventoryPotentialProfitUsd, report.exchangeRateUsed, d, uSym, lSym)
            )
            drawTwoColTable("بند قائمة الدخل النقدية" to "المبلغ", plRows)
        }

        // Section 3: Where did the money go (9 categories)
        drawSectionTitle("3. أين ذهبت الأموال؟ (المصاريف والسحوبات)")
        val outflowRows = report.outflowCategories.filter { it.totalUsd > 0.0 || it.count > 0 }.ifEmpty {
            report.outflowCategories.take(5)
        }.map { cat ->
            "${cat.category} (${cat.count} حركة • ${NumberFormatter.formatPercent(cat.sharePercent, d)})" to
                NumberFormatter.formatDualCurrencyExact(cat.totalUsd, cat.totalSyp, d, uSym, lSym)
        }
        drawTwoColTable("البند (9 فئات معتمدة)" to "الإجمالي المصروف", outflowRows)

        // Section 4: Cash Flow Statement
        drawSectionTitle("4. قائمة التدفقات النقدية الحقيقية (الكاش الفعلي)")
        val cfRows = report.cashFlow.lines.map { line ->
            val sign = if (line.isInflow) "+" else "-"
            line.label to "$sign ${NumberFormatter.formatDualCurrencyExact(line.amountUsd, line.amountSyp, d, uSym, lSym)}"
        }
        drawTwoColTable("حركة التدفق النقدي" to "المبلغ", cfRows)

        // Section 5: Capital Balance Sheet
        drawSectionTitle("5. رأس المال والميزانية العمومية")
        val bs = report.capitalSheet
        val balanceRows = listOf(
            "رصيد الصندوق النقدي" to NumberFormatter.formatDualCurrency(bs.cashBalanceUsd, report.exchangeRateUsed, d, uSym, lSym),
            "المخزون الحالي بالتكلفة" to if (showCosts) NumberFormatter.formatDualCurrency(bs.inventoryCostValueUsd, report.exchangeRateUsed, d, uSym, lSym) else "***",
            "ذمم الزبائن المدينة (لنا)" to NumberFormatter.formatDualCurrency(bs.customerReceivablesUsd, report.exchangeRateUsed, d, uSym, lSym),
            "الأصول والمعدات الأخرى" to NumberFormatter.formatDualCurrency(bs.otherAssetsUsd, report.exchangeRateUsed, d, uSym, lSym),
            "إجمالي الأصول" to NumberFormatter.formatDualCurrency(bs.totalAssetsUsd, report.exchangeRateUsed, d, uSym, lSym),
            "التزامات الموردين (علينا)" to NumberFormatter.formatDualCurrency(bs.supplierPayablesUsd, report.exchangeRateUsed, d, uSym, lSym),
            "صافي حقوق الملكية ورأس المال الحالي" to NumberFormatter.formatDualCurrency(bs.netCapitalEquityUsd, report.exchangeRateUsed, d, uSym, lSym),
            "حالة توازن المعادلة المحاسبية" to if (bs.equationBalanced) "متوازنة (الأصول = الالتزامات + الملكية) ✓" else "تحتاج مراجعة"
        )
        drawTwoColTable("بند المركز المالي" to "القيمة", balanceRows)

        // Section 6: Top Products & Stocktake summary
        if (report.salesSummary.topSellingProducts.isNotEmpty()) {
            drawSectionTitle("6. الأكثر مبيعاً وتنبيهات المخزون")
            val prodRows = report.salesSummary.topSellingProducts.take(10).map { p ->
                val profitTxt = if (showProfits) " | ربح ${NumberFormatter.formatCurrency(p.profitUsd, CurrencyCode.USD, d, uSym, lSym)}" else ""
                "${p.productName} (${NumberFormatter.formatNumber(p.quantityMoved, 1, d)} ${p.unitName})" to
                    "${NumberFormatter.formatCurrency(p.revenueOrCostUsd, CurrencyCode.USD, d, uSym, lSym)}$profitTxt"
            }
            drawTwoColTable("الصنف" to "المبيعات والربح", prodRows)
        }

        if (stocktakeRows.isNotEmpty()) {
            val alertRows = stocktakeRows.filter { it.isOutOfStock || it.isLowStock || it.isSlowMoving }.take(12)
            if (alertRows.isNotEmpty()) {
                drawTwoColTable(
                    "تنبيهات الجرد (${alertRows.size} صنف)" to "الحالة والكمية",
                    alertRows.map { s ->
                        val tag = when {
                            s.isOutOfStock -> "نافد"
                            s.isLowStock -> "حد الطلب"
                            else -> "راكد +30 يوم"
                        }
                        s.productName to "$tag • متاح ${NumberFormatter.formatNumber(s.systemQty, 1, d)} ${s.baseUnit}"
                    }
                )
            }
        }

        // Section 7: Category Profitability
        if (report.categoryProfits.isNotEmpty()) {
            drawSectionTitle("7. الأرباح والمبيعات حسب التصنيف")
            val catRows = report.categoryProfits.map { c ->
                val profitTxt = if (showProfits) " | ربح ${NumberFormatter.formatCurrency(c.realizedProfitUsd, CurrencyCode.USD, d, uSym, lSym)}" else ""
                "${c.categoryName} (${NumberFormatter.formatPercent(c.sharePercent, d)})" to
                    "${NumberFormatter.formatCurrency(c.revenueUsd, CurrencyCode.USD, d, uSym, lSym)}$profitTxt"
            }
            drawTwoColTable("التصنيف" to "المبيعات والربح", catRows)
        }

        // Section 8: MoM & YoY Comparisons
        val comparisons = listOfNotNull(
            report.momComparison?.let { "مقارنة بالفترة/الشهر السابق (${it.previousPeriodLabel})" to it },
            report.yoyComparison?.let { "مقارنة بنفس الفترة العام الماضي (${it.previousPeriodLabel})" to it }
        )
        if (comparisons.isNotEmpty()) {
            drawSectionTitle("8. مقارنة الفترات والسنوات (MoM / YoY)")
            comparisons.forEach { (heading, comp) ->
                val compRows = listOfNotNull(
                    comp.salesComparison,
                    comp.purchasesComparison,
                    if (showProfits) comp.grossProfitComparison else null,
                    if (showProfits) comp.netProfitComparison else null,
                    comp.collectedCashComparison,
                    comp.expensesComparison
                ).map { m ->
                    val pctTxt = m.deltaPercent?.let { " (${if (it >= 0) "+" else ""}${NumberFormatter.formatNumber(it, 1, d)}%)" }.orEmpty()
                    m.label to "${NumberFormatter.formatCurrency(m.currentUsd, CurrencyCode.USD, d, uSym, lSym)} ← السابق ${NumberFormatter.formatCurrency(m.previousUsd, CurrencyCode.USD, d, uSym, lSym)}$pctTxt"
                }
                drawTwoColTable(heading to "الحالي ← السابق", compRows)
            }
        }

        // Section 9: Employee Performance & Cash Closings
        if (report.employeePerformances.isNotEmpty()) {
            drawSectionTitle("9. تقرير أداء العمال والرقابة")
            val empRows = report.employeePerformances.map { e ->
                val profPart = if (showProfits) " | ربح: ${NumberFormatter.formatCurrency(e.realizedProfitUsd, CurrencyCode.USD, d, uSym, lSym)}" else ""
                "${e.userName} (${e.invoiceCount} فاتورة | تنبيهات: ${e.unusualAuditCount})" to
                    "مبيعات ${NumberFormatter.formatCurrency(e.salesUsd, CurrencyCode.USD, d, uSym, lSym)} | تحصيل ${NumberFormatter.formatCurrency(e.cashCollectedUsd, CurrencyCode.USD, d, uSym, lSym)}$profPart"
            }
            drawTwoColTable("الموظف والانضباط" to "المبيعات والتحصيل", empRows)
        }

        if (report.cashClosingsInPeriod.isNotEmpty()) {
            drawTwoColTable(
                "إغلاقات الصندوق خلال الفترة (${report.cashClosingsInPeriod.size})" to "المتوقع / المعدود / الفرق",
                report.cashClosingsInPeriod.map { cc ->
                    "${cc.closingDateKey} — ${cc.closedByUserName}" to
                        "${NumberFormatter.formatCurrency(cc.expectedCashUsd, CurrencyCode.USD, d, uSym, lSym)} / ${NumberFormatter.formatCurrency(cc.actualCountedUsd, CurrencyCode.USD, d, uSym, lSym)} (فارق ${NumberFormatter.formatCurrency(cc.varianceUsd, CurrencyCode.USD, d, uSym, lSym)})"
                }
            )
        }

        // Section 10: Local Smart Advisor Insights
        if (report.smartInsights.isNotEmpty()) {
            drawSectionTitle("10. توصيات المستشار المحاسبي المحلي")
            report.smartInsights.forEach { insight ->
                ensureSpace(24f)
                y = drawRtlText(canvas, "• $insight", subNotePaint, 532, 30f, y, Layout.Alignment.ALIGN_NORMAL) + 5f
            }
        }

        // Stamp cleanly on last page
        ensureSpace(96f)
        drawOfficialFooterAndStamp(canvas, logicalW, logicalH, prefs, pageNum, drawStamp = true)
        doc.finishPage(page)

        val outFile = File(exportsDir(), "${fileNamePrefix}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    private fun drawOfficialHeader(
        canvas: Canvas,
        logicalW: Float,
        logicalH: Float,
        prefs: AppPreferences,
        bannerTitle: String,
        metaLine: String,
        pageNum: Int
    ): Float {
        val navyColor = "#1A334D".toColorInt()
        val goldColor = "#C89B4B".toColorInt()
        canvas.drawColor("#FAFBFD".toColorInt())

        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#F1F5F9".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawCircle(logicalW * 0.14f, logicalH * 0.45f, 90f, watermarkPaint)
        canvas.drawCircle(logicalW * 0.86f, logicalH * 0.72f, 110f, watermarkPaint)

        MamoInvoiceArtRenderer.drawMamoHouseLogo(canvas, 28f, 10f, 82f, navyColor, goldColor)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 22f; color = navyColor; isFakeBoldText = true
        }
        val subtitleGoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 12.5f; color = goldColor; isFakeBoldText = true
        }
        val pillWhitePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 9f; color = Color.WHITE; isFakeBoldText = true
        }
        val navyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyColor; style = Paint.Style.FILL }
        val goldFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor; style = Paint.Style.FILL }
        val goldStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor; style = Paint.Style.STROKE; strokeWidth = 1.4f }

        drawRtlText(canvas, prefs.storeName.ifBlank { "متجر خردوات المامو" }, titlePaint, 420, 140f, 12f, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }, subtitleGoldPaint, 420, 140f, 42f, Layout.Alignment.ALIGN_CENTER)

        val addressLabel = listOf(
            prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
            prefs.storePhone.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" • ")
        canvas.drawRoundRect(RectF(195f, 66f, 505f, 86f), 10f, 10f, navyFill)
        drawRtlText(canvas, addressLabel, pillWhitePaint, 300, 200f, 69f, Layout.Alignment.ALIGN_CENTER)

        val goldWave = Path().apply {
            moveTo(0f, 95f)
            quadTo(logicalW * 0.48f, 126f, logicalW, 98f)
            lineTo(logicalW, 112f)
            quadTo(logicalW * 0.48f, 136f, 0f, 108f)
            close()
        }
        canvas.drawPath(goldWave, goldFill)

        val navyWave = Path().apply {
            moveTo(0f, 103f)
            quadTo(logicalW * 0.48f, 132f, logicalW, 106f)
            lineTo(logicalW, 120f)
            quadTo(logicalW * 0.48f, 143f, 0f, 119f)
            close()
        }
        canvas.drawPath(navyWave, navyFill)

        canvas.drawLine(28f, 142f, 148f, 142f, goldStroke)
        canvas.drawLine(447f, 142f, 567f, 142f, goldStroke)
        val bannerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 13.5f; color = navyColor; isFakeBoldText = true
        }
        val afterBanner = drawRtlText(canvas, bannerTitle, bannerPaint, 290, 152f, 132f, Layout.Alignment.ALIGN_CENTER)

        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 9.2f; color = "#334155".toColorInt()
        }
        return drawRtlText(canvas, "$metaLine  |  صفحة $pageNum", metaPaint, 535, 30f, afterBanner + 4f, Layout.Alignment.ALIGN_CENTER) + 10f
    }

    private fun drawCompactContinuationHeader(
        canvas: Canvas,
        logicalW: Float,
        logicalH: Float,
        prefs: AppPreferences,
        periodTitle: String,
        pageNum: Int
    ): Float {
        val navyColor = "#1A334D".toColorInt()
        val goldColor = "#C89B4B".toColorInt()
        canvas.drawColor("#FAFBFD".toColorInt())
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyColor }
        canvas.drawRect(0f, 0f, logicalW, 38f, bar)
        val goldLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor; strokeWidth = 2f }
        canvas.drawLine(0f, 39f, logicalW, 39f, goldLine)
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 10.5f; color = Color.WHITE; isFakeBoldText = true
        }
        drawRtlText(
            canvas,
            "${prefs.storeName.ifBlank { "متجر خردوات المامو" }} — تابع التقرير الشامل ($periodTitle) — صفحة $pageNum",
            headerPaint,
            535,
            30f,
            10f,
            Layout.Alignment.ALIGN_CENTER
        )
        return 52f
    }

    private fun drawOfficialFooterAndStamp(
        canvas: Canvas,
        logicalW: Float,
        logicalH: Float,
        prefs: AppPreferences,
        pageNum: Int,
        drawStamp: Boolean = true
    ) {
        val navyColor = "#1A334D".toColorInt()
        val goldColor = "#C89B4B".toColorInt()
        if (drawStamp) {
            MamoInvoiceArtRenderer.drawCurvedOfficialBlueStamp(
                canvas = canvas,
                cx = 105f,
                cy = logicalH - 86f,
                radius = 40f,
                storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" },
                subtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
                address = prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
                cairoTypeface = cairoTypeface
            )
            val sigLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = cairoTypeface; textSize = 9.5f; color = navyColor; isFakeBoldText = true
            }
            drawRtlText(canvas, "التقرير معتمد من نظام المحاسبة المحلي SQLite", sigLabelPaint, 300, 260f, logicalH - 88f, Layout.Alignment.ALIGN_NORMAL)
            val timeStamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            drawRtlText(canvas, "تاريخ الطباعة: $timeStamp", sigLabelPaint.apply { textSize = 8.5f; isFakeBoldText = false }, 300, 260f, logicalH - 70f, Layout.Alignment.ALIGN_NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 8.5f; color = goldColor; isFakeBoldText = true
        }
        val bottomBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyColor }
        canvas.drawRect(0f, logicalH - 28f, logicalW, logicalH, bottomBar)
        drawRtlText(
            canvas,
            "${prefs.storeName} • ${prefs.storeSubtitle} • صفحة $pageNum",
            footerPaint,
            540,
            28f,
            logicalH - 21f,
            Layout.Alignment.ALIGN_CENTER
        )
    }

    /**
     * تصدير ملف Excel متعدد الأوراق (.xlsx) حقيقي بصيغة OOXML متوافق مع Excel و Google Sheets.
     */
    fun generateComprehensiveWorkbookFile(
        report: ComprehensiveFinancialReport,
        stocktakeRows: List<StocktakeDraftRow>,
        showProfits: Boolean,
        showCosts: Boolean,
        prefs: AppPreferences = AppPreferences()
    ): File {
        val file = File(exportsDir(), "mamo_report_${System.currentTimeMillis()}.xlsx")
        FileOutputStream(file).use { out ->
            exportComprehensiveWorkbookXlsx(out, report, stocktakeRows, showProfits, showCosts, prefs)
        }
        return file
    }

    fun exportComprehensiveWorkbookXlsx(
        outputStream: OutputStream,
        report: ComprehensiveFinancialReport,
        stocktakeRows: List<StocktakeDraftRow>,
        showProfits: Boolean,
        showCosts: Boolean,
        prefs: AppPreferences = AppPreferences()
    ) {
        val pb = report.profitBreakdown
        val sheet1Rows = buildList {
            report.kpis.forEach { kpi ->
                val hiddenProfit = (kpi.keyName == "GROSS_PROFIT" || kpi.keyName == "NET_PROFIT") && !showProfits
                val hiddenCost = kpi.keyName == "INVENTORY_VALUE" && !showCosts
                add(
                    listOf(
                        kpi.titleAr,
                        if (hiddenProfit || hiddenCost) "***" else String.format(Locale.US, "%.2f", kpi.valueUsd),
                        if (hiddenProfit || hiddenCost) "***" else String.format(Locale.US, "%.0f", kpi.valueSyp),
                        kpi.subtitle
                    )
                )
            }
            fun addSummaryRow(title: String, usd: Double, note: String = "") {
                add(
                    listOf(
                        title,
                        String.format(Locale.US, "%.2f", usd),
                        String.format(Locale.US, "%.0f", CurrencyConverter.fromUsd(usd, CurrencyCode.SYP, report.exchangeRateUsed)),
                        note
                    )
                )
            }
            addSummaryRow("المبيعات النقدية", pb.cashSalesUsd, "تحصيل فوري")
            addSummaryRow("المبيعات الآجلة (الديون)", pb.creditSalesUsd, "ذمم غير محصلة عند البيع")
            addSummaryRow("تحصيل ديون العملاء في الفترة", pb.debtCollectionsUsd, "سداد ديون سابقة")
            addSummaryRow("إجمالي المبالغ المحصلة فعلياً", pb.totalCollectedCashUsd, "نقدي + تحصيل ديون")
            if (showProfits) {
                addSummaryRow("الربح المتوقع من المبيعات غير المحصلة", pb.expectedProfitFromUncollectedUsd, "مؤجل لحين السداد")
            }
        }

        val sheet2Rows = buildList {
            report.salesSummary.topSellingProducts.forEach { p ->
                add(
                    listOf(
                        "مبيع",
                        p.productName,
                        p.categoryName,
                        String.format(Locale.US, "%.2f", p.quantityMoved),
                        p.unitName,
                        String.format(Locale.US, "%.2f", p.revenueOrCostUsd),
                        if (showProfits) String.format(Locale.US, "%.2f", p.profitUsd) else "***"
                    )
                )
            }
            report.purchaseSummary.topPurchasedProducts.forEach { p ->
                add(
                    listOf(
                        "شراء",
                        p.productName,
                        p.categoryName,
                        String.format(Locale.US, "%.2f", p.quantityMoved),
                        p.unitName,
                        if (showCosts) String.format(Locale.US, "%.2f", p.revenueOrCostUsd) else "***",
                        "0"
                    )
                )
            }
        }

        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sheet3Rows = report.moneyMovements.map { m ->
            listOf(
                df.format(Date(m.timestamp)),
                if (m.type == "WITHDRAWAL") "سحب شخصي للمالك" else "مصروف",
                m.category,
                String.format(Locale.US, "%.2f", m.amountUsd),
                String.format(Locale.US, "%.0f", m.amountSyp),
                m.paymentMethod,
                m.recordedByName,
                m.attachmentName.orEmpty(),
                m.note.orEmpty()
            )
        }

        val sheet4Rows = stocktakeRows.map { s ->
            val status = when {
                s.isOutOfStock -> "نافد"
                s.isLowStock -> "حد الطلب"
                s.isSlowMoving -> "راكد"
                else -> "سليم"
            }
            listOf(
                s.productName,
                s.categoryName,
                s.baseUnit,
                String.format(Locale.US, "%.2f", s.systemQty),
                String.format(Locale.US, "%.2f", s.countedBaseQty),
                String.format(Locale.US, "%.2f", s.differenceQty),
                if (showCosts) String.format(Locale.US, "%.2f", s.unitCostUsd) else "***",
                String.format(Locale.US, "%.2f", s.retailPriceUsd),
                status
            )
        }

        val bs = report.capitalSheet
        val sheet5Rows = buildList {
            report.cashFlow.lines.forEach { l ->
                add(
                    listOf(
                        "تدفق نقدي",
                        l.label,
                        if (l.isInflow) "داخل (+)" else "خارج (-)",
                        String.format(Locale.US, "%.2f", l.amountUsd),
                        String.format(Locale.US, "%.0f", l.amountSyp)
                    )
                )
            }
            add(listOf("ميزانية", "رصيد الصندوق", "أصل", String.format(Locale.US, "%.2f", bs.cashBalanceUsd), String.format(Locale.US, "%.0f", CurrencyConverter.fromUsd(bs.cashBalanceUsd, CurrencyCode.SYP, report.exchangeRateUsed))))
            add(listOf("ميزانية", "المخزون بالتكلفة", "أصل", if (showCosts) String.format(Locale.US, "%.2f", bs.inventoryCostValueUsd) else "***", ""))
            add(listOf("ميزانية", "ذمم الزبائن", "أصل", String.format(Locale.US, "%.2f", bs.customerReceivablesUsd), ""))
            add(listOf("ميزانية", "الأصول الأخرى", "أصل", String.format(Locale.US, "%.2f", bs.otherAssetsUsd), ""))
            add(listOf("ميزانية", "التزامات الموردين", "التزام", String.format(Locale.US, "%.2f", bs.supplierPayablesUsd), ""))
            add(listOf("ميزانية", "صافي حقوق الملكية", "ملكية", String.format(Locale.US, "%.2f", bs.netCapitalEquityUsd), ""))
        }

        val uSym = prefs.usdCurrencySymbol
        val lSym = prefs.localCurrencySymbol

        val sheet6Rows = report.categoryProfits.map { c ->
            listOf(
                c.categoryName,
                String.format(Locale.US, "%.2f", c.soldQuantity),
                String.format(Locale.US, "%.2f", c.revenueUsd),
                if (showCosts) String.format(Locale.US, "%.2f", c.cogsUsd) else "***",
                if (showProfits) String.format(Locale.US, "%.2f", c.realizedProfitUsd) else "***",
                if (showProfits) String.format(Locale.US, "%.1f", c.marginPercent) else "***",
                String.format(Locale.US, "%.1f", c.sharePercent)
            )
        }

        val sheet7Rows = report.employeePerformances.map { e ->
            listOf(
                e.userName,
                if (e.role == "ADMIN") "مدير" else "عامل",
                e.invoiceCount.toString(),
                String.format(Locale.US, "%.2f", e.salesUsd),
                String.format(Locale.US, "%.2f", e.cashCollectedUsd),
                String.format(Locale.US, "%.2f", e.creditSalesUsd),
                if (showProfits) String.format(Locale.US, "%.2f", e.realizedProfitUsd) else "***",
                String.format(Locale.US, "%.2f", e.returnsUsd),
                String.format(Locale.US, "%.2f", e.discountGivenUsd),
                e.sensitiveAuditCount.toString(),
                e.unusualAuditCount.toString(),
                e.evaluationSummary
            )
        }

        val sheet8Rows = buildList {
            report.momComparison?.let { comp ->
                listOfNotNull(
                    comp.salesComparison,
                    comp.purchasesComparison,
                    if (showProfits) comp.grossProfitComparison else null,
                    if (showProfits) comp.netProfitComparison else null,
                    comp.collectedCashComparison,
                    comp.expensesComparison
                ).forEach { m ->
                    add(
                        listOf(
                            "شهري/فترة: ${comp.previousPeriodLabel}",
                            m.label,
                            String.format(Locale.US, "%.2f", m.currentUsd),
                            String.format(Locale.US, "%.2f", m.previousUsd),
                            String.format(Locale.US, "%.2f", m.deltaUsd),
                            m.deltaPercent?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
                        )
                    )
                }
            }
            report.yoyComparison?.let { comp ->
                listOfNotNull(
                    comp.salesComparison,
                    comp.purchasesComparison,
                    if (showProfits) comp.grossProfitComparison else null,
                    if (showProfits) comp.netProfitComparison else null,
                    comp.collectedCashComparison,
                    comp.expensesComparison
                ).forEach { m ->
                    add(
                        listOf(
                            "سنوي: ${comp.previousPeriodLabel}",
                            m.label,
                            String.format(Locale.US, "%.2f", m.currentUsd),
                            String.format(Locale.US, "%.2f", m.previousUsd),
                            String.format(Locale.US, "%.2f", m.deltaUsd),
                            m.deltaPercent?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
                        )
                    )
                }
            }
        }

        val sheets = listOf(
            WorkbookSheet("الملخص والمؤشرات", listOf("المؤشر", "القيمة ($uSym)", "القيمة ($lSym)", "ملاحظات"), sheet1Rows),
            WorkbookSheet("المبيعات والمشتريات", listOf("النوع", "الصنف", "التصنيف", "الكمية", "الوحدة", "المبلغ ($uSym)", "الربح ($uSym)"), sheet2Rows),
            WorkbookSheet("المصاريف والسحوبات", listOf("التاريخ", "النوع", "الفئة", "المبلغ ($uSym)", "المبلغ ($lSym)", "طريقة الدفع", "المسجل", "المرفق", "الملاحظة"), sheet3Rows),
            WorkbookSheet("الجرد والتقييم", listOf("الصنف", "التصنيف", "الوحدة", "النظام", "الفعلي", "الفرق", "التكلفة ($uSym)", "البيع ($uSym)", "الحالة"), sheet4Rows),
            WorkbookSheet("الميزانية والتدفق", listOf("القسم", "البند", "الطبيعة", "المبلغ ($uSym)", "المبلغ ($lSym)"), sheet5Rows),
            WorkbookSheet("أرباح التصنيفات", listOf("التصنيف", "الكمية", "المبيعات ($uSym)", "التكلفة ($uSym)", "الربح ($uSym)", "الهامش %", "الحصة %"), sheet6Rows),
            WorkbookSheet("أداء الموظفين", listOf("الموظف", "الدور", "الفواتير", "المبيعات ($uSym)", "التحصيل ($uSym)", "الآجل ($uSym)", "الربح ($uSym)", "المرتجعات ($uSym)", "الخصومات ($uSym)", "حساسة", "غير اعتيادية", "التقييم"), sheet7Rows),
            WorkbookSheet("مقارنة الفترات", listOf("نوع المقارنة", "البند", "الحالي ($uSym)", "السابق ($uSym)", "الفرق ($uSym)", "التغير %"), sheet8Rows)
        )

        writeMultiSheetXlsx(outputStream, sheets)
    }

    private data class WorkbookSheet(
        val name: String,
        val headers: List<String>,
        val rows: List<List<String>>
    )

    private fun writeMultiSheetXlsx(outputStream: OutputStream, sheets: List<WorkbookSheet>) {
        val sharedMap = linkedMapOf<String, Int>()
        val sharedList = mutableListOf<String>()
        fun intern(value: String): Int = sharedMap.getOrPut(value) {
            sharedList.add(value)
            sharedList.lastIndex
        }

        data class SheetEncoded(
            val safeName: String,
            val colCount: Int,
            val headerIds: List<Int>,
            val rowSpecs: List<List<Pair<Boolean, String>>> // true -> numeric literal, false -> shared string index
        )

        val encodedSheets = sheets.mapIndexed { idx, s ->
            val safeName = s.name.take(31).ifBlank { "Sheet${idx + 1}" }
            val headerIds = s.headers.map { intern(it) }
            val rows = s.rows.map { row ->
                s.headers.indices.map { colIdx ->
                    val raw = row.getOrNull(colIdx).orEmpty()
                    val num = raw.trim().toDoubleOrNull()
                    val preserveText = colIdx == 0 && raw.startsWith("0") && raw.length > 1
                    if (num != null && num.isFinite() && !preserveText && !raw.contains("-")) {
                        true to raw.trim()
                    } else {
                        false to intern(raw).toString()
                    }
                }
            }
            SheetEncoded(safeName, max(s.headers.size, 1), headerIds, rows)
        }

        ZipOutputStream(outputStream).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml") { w ->
                w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                w.write("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                w.write("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
                w.write("""<Default Extension="xml" ContentType="application/xml"/>""")
                w.write("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
                w.write("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
                w.write("""<Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>""")
                encodedSheets.indices.forEach { idx ->
                    w.write("""<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
                }
                w.write("</Types>")
            }

            writeZipEntry(zos, "_rels/.rels") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
                )
            }

            writeZipEntry(zos, "xl/_rels/workbook.xml.rels") { w ->
                w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                w.write("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                encodedSheets.indices.forEach { idx ->
                    w.write("""<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>""")
                }
                val styleId = encodedSheets.size + 1
                val sstId = encodedSheets.size + 2
                w.write("""<Relationship Id="rId$styleId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
                w.write("""<Relationship Id="rId$sstId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>""")
                w.write("</Relationships>")
            }

            writeZipEntry(zos, "xl/workbook.xml") { w ->
                w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                w.write("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
                encodedSheets.forEachIndexed { idx, s ->
                    w.write("""<sheet name="${escapeXml(s.safeName)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
                }
                w.write("</sheets></workbook>")
            }

            writeZipEntry(zos, "xl/styles.xml") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1A334D"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border><left style="thin"/><right style="thin"/><top style="thin"/><bottom style="thin"/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
  </cellXfs>
</styleSheet>"""
                )
            }

            writeZipEntry(zos, "xl/sharedStrings.xml") { w ->
                w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                w.write("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedList.size}" uniqueCount="${sharedList.size}">""")
                sharedList.forEach { str ->
                    w.write("<si><t xml:space=\"preserve\">${escapeXml(str)}</t></si>")
                }
                w.write("</sst>")
            }

            encodedSheets.forEachIndexed { idx, s ->
                writeZipEntry(zos, "xl/worksheets/sheet${idx + 1}.xml") { w ->
                    w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    w.write("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
                    w.write("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
                    w.write("<cols>")
                    for (c in 1..s.colCount) {
                        w.write("""<col min="$c" max="$c" width="20" customWidth="1"/>""")
                    }
                    w.write("</cols><sheetData>")
                    w.write("""<row r="1" ht="26" customHeight="1">""")
                    s.headerIds.forEachIndexed { colIdx, strId ->
                        w.write("""<c r="${colLetters(colIdx)}1" t="s" s="1"><v>$strId</v></c>""")
                    }
                    w.write("</row>")
                    s.rowSpecs.forEachIndexed { rIdx, specs ->
                        val rowNum = rIdx + 2
                        w.write("""<row r="$rowNum">""")
                        specs.forEachIndexed { colIdx, (isNum, valStr) ->
                            val ref = "${colLetters(colIdx)}$rowNum"
                            if (isNum) {
                                w.write("""<c r="$ref" s="0"><v>$valStr</v></c>""")
                            } else {
                                w.write("""<c r="$ref" t="s" s="0"><v>$valStr</v></c>""")
                            }
                        }
                        w.write("</row>")
                    }
                    w.write("</sheetData></worksheet>")
                }
            }
        }
    }

    fun generateDailyEmployeeOperationsPdf(
        dateKey: String,
        logs: List<com.example.data.local.entity.AuditLogEntity>,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val logicalW = 595f
        val logicalH = 842f
        val d = prefs.digitStyle
        val navyColor = "#1A334D".toColorInt()
        val goldColor = "#C89B4B".toColorInt()

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 11.5f; color = navyColor; isFakeBoldText = true
        }
        val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 9.0f; color = Color.WHITE; isFakeBoldText = true
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 8.4f; color = "#0F172A".toColorInt()
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface; textSize = 8.6f; color = navyColor; isFakeBoldText = true
        }
        val navyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navyColor; style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#CBD5E1".toColorInt(); style = Paint.Style.STROKE; strokeWidth = 0.7f }
        val rowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        var y = drawOfficialHeader(
            canvas,
            logicalW,
            logicalH,
            prefs,
            "التقرير اليومي لعمليات الموظفين",
            "التاريخ: $dateKey  |  إجمالي الحركات: ${NumberFormatter.formatNumber(logs.size.toDouble(), 0, d)}  |  غير اعتيادية: ${NumberFormatter.formatNumber(logs.count { it.isUnusual }.toDouble(), 0, d)}",
            pageNum
        )

        fun ensureSpace(needed: Float) {
            if (y + needed > logicalH - 72f) {
                drawOfficialFooterAndStamp(canvas, logicalW, logicalH, prefs, pageNum, drawStamp = false)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                y = drawCompactContinuationHeader(canvas, logicalW, logicalH, prefs, "عمليات الموظفين $dateKey", pageNum)
            }
        }

        // Per-employee summary
        val byEmployee = logs.groupBy { it.userName.ifBlank { "النظام" } }
        y = drawRtlText(canvas, "ملخص نشاط كل موظف ($dateKey)", sectionPaint, 535, 30f, y, Layout.Alignment.ALIGN_NORMAL) + 6f
        ensureSpace(26f)
        canvas.drawRect(28f, y, logicalW - 28f, y + 20f, navyFill)
        drawRtlText(canvas, "الموظف", thPaint, 180, 380f, y + 4f, Layout.Alignment.ALIGN_NORMAL)
        drawRtlText(canvas, "عدد العمليات", thPaint, 95, 275f, y + 4f, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, "تعديلات حساسة", thPaint, 110, 155f, y + 4f, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, "تنبيهات غير اعتيادية", thPaint, 115, 32f, y + 4f, Layout.Alignment.ALIGN_CENTER)
        y += 20f

        byEmployee.entries.forEachIndexed { idx, (empName, empLogs) ->
            ensureSpace(22f)
            rowBgPaint.color = if (idx % 2 == 0) "#F5F7FA".toColorInt() else Color.WHITE
            canvas.drawRect(28f, y, logicalW - 28f, y + 20f, rowBgPaint)
            canvas.drawRect(28f, y, logicalW - 28f, y + 20f, borderPaint)
            val sensitiveCount = empLogs.count {
                it.severity == "CRITICAL" || it.severity == "WARNING" ||
                    it.actionType.contains("CANCEL") || it.actionType.contains("DELETE") ||
                    it.actionType.contains("PRICE") || it.actionType.contains("STOCKTAKE")
            }
            val unusualCount = empLogs.count { it.isUnusual }
            drawRtlText(canvas, empName, boldPaint, 180, 380f, y + 4f, Layout.Alignment.ALIGN_NORMAL)
            drawRtlText(canvas, NumberFormatter.formatNumber(empLogs.size.toDouble(), 0, d), cellPaint, 95, 275f, y + 4f, Layout.Alignment.ALIGN_CENTER)
            drawRtlText(canvas, NumberFormatter.formatNumber(sensitiveCount.toDouble(), 0, d), cellPaint, 110, 155f, y + 4f, Layout.Alignment.ALIGN_CENTER)
            drawRtlText(canvas, NumberFormatter.formatNumber(unusualCount.toDouble(), 0, d), boldPaint, 115, 32f, y + 4f, Layout.Alignment.ALIGN_CENTER)
            y += 20f
        }
        y += 14f

        // Detailed Audit rows
        y = drawRtlText(canvas, "التفاصيل الزمنية للعمليات والتعديلات", sectionPaint, 535, 30f, y, Layout.Alignment.ALIGN_NORMAL) + 6f
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        logs.forEachIndexed { idx, log ->
            val diffLine = if (!log.oldValue.isNullOrBlank() || !log.newValue.isNullOrBlank()) {
                "\nمن: ${log.oldValue ?: "—"}  ←  إلى: ${log.newValue ?: "—"}"
            } else ""
            val refPrefix = log.referenceCode?.takeIf { it.isNotBlank() }?.let { "[$it] " }.orEmpty()
            val warnTag = if (log.isUnusual) " [غير اعتيادي]" else ""
            val line = "${timeFmt.format(Date(log.createdAt))} • ${log.userName} • $refPrefix${log.actionType}$warnTag\n${log.details}$diffLine"
            ensureSpace(46f)
            rowBgPaint.color = when {
                log.isUnusual -> "#FEF2F2".toColorInt()
                idx % 2 == 0 -> "#F8FAFC".toColorInt()
                else -> Color.WHITE
            }
            val startY = y
            val endY = drawRtlText(canvas, line, cellPaint, 520, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL) + 6f
            canvas.drawRect(28f, startY, logicalW - 28f, endY, borderPaint)
            // subtle gold/navy tint divider
            canvas.drawLine(28f, endY, logicalW - 28f, endY, Paint().apply { color = goldColor; strokeWidth = 0.5f })
            y = endY + 3f
        }

        ensureSpace(96f)
        drawOfficialFooterAndStamp(canvas, logicalW, logicalH, prefs, pageNum, drawStamp = true)
        doc.finishPage(page)

        val outFile = File(exportsDir(), "daily_employee_ops_${dateKey}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateDailyEmployeeOperationsWorkbookFile(
        dateKey: String,
        logs: List<com.example.data.local.entity.AuditLogEntity>
    ): File {
        val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val byEmployee = logs.groupBy { it.userName.ifBlank { "النظام" } }.map { (name, empLogs) ->
            val sensitive = empLogs.count {
                it.severity == "CRITICAL" || it.severity == "WARNING" ||
                    it.actionType.contains("CANCEL") || it.actionType.contains("DELETE") ||
                    it.actionType.contains("PRICE") || it.actionType.contains("STOCKTAKE")
            }
            val unusual = empLogs.count { it.isUnusual }
            listOf(
                name,
                empLogs.size.toString(),
                sensitive.toString(),
                unusual.toString()
            )
        }
        val detailRows = logs.map { log ->
            listOf(
                timeFmt.format(Date(log.createdAt)),
                log.userName,
                log.actionType,
                log.referenceCode.orEmpty(),
                log.severity,
                if (log.isUnusual) "نعم" else "لا",
                log.oldValue.orEmpty(),
                log.newValue.orEmpty(),
                log.details
            )
        }
        val sheets = listOf(
            WorkbookSheet(
                name = "ملخص الموظفين",
                headers = listOf("الموظف", "إجمالي العمليات", "عمليات حساسة", "تنبيهات غير اعتيادية"),
                rows = byEmployee
            ),
            WorkbookSheet(
                name = "سجل التدقيق المفصل",
                headers = listOf("الوقت", "الموظف", "نوع العملية", "المرجع", "الخطورة", "غير اعتيادي", "القيمة القديمة", "القيمة الجديدة", "التفاصيل"),
                rows = detailRows
            )
        )
        val outFile = File(exportsDir(), "daily_employee_ops_${dateKey}_${System.currentTimeMillis()}.xlsx")
        FileOutputStream(outFile).use { writeMultiSheetXlsx(it, sheets) }
        return outFile
    }

    fun buildShareFileIntent(file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, writeBody: (java.io.Writer) -> Unit) {
        zos.putNextEntry(ZipEntry(name))
        val writer = zos.bufferedWriter(Charsets.UTF_8)
        writeBody(writer)
        writer.flush()
        zos.closeEntry()
    }

    private fun colLetters(index: Int): String {
        val sb = StringBuilder()
        var n = index + 1
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        width: Int,
        x: Float,
        y: Float,
        alignment: Layout.Alignment
    ): Float {
        val safeW = width.coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(2f, 1.0f)
            .setIncludePad(false)
            .build()
        canvas.withTranslation(x, y) {
            layout.draw(this)
        }
        return y + layout.height
    }
}
