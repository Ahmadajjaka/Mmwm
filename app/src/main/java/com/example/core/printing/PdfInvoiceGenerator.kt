package com.example.core.printing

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
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.ArabicNumberToWords
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.ProfitAnalyticsRow
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PdfInvoiceGenerator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val invoiceTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) ?: Typeface.DEFAULT
    }

    private fun exportsDir(): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun generateSalesInvoicePdf(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences,
        customerPhone: String? = null,
        customerAddress: String? = null,
        pageWidth: Int = 595,
        pageHeight: Int = 842
    ): File {
        val doc = PdfDocument()
        val logicalW = 595f
        val scale = pageWidth.toFloat() / logicalW
        val logicalH = (pageHeight.toFloat() / scale).coerceAtLeast(700f)

        val navyColor = "#0A35E8".toColorInt()
        val goldColor = "#FF6A1A".toColorInt()
        val softGoldColor = "#FFD8C2".toColorInt()
        val slatePillColor = "#EEF2FF".toColorInt()
        val paperBgColor = "#FCFCFD".toColorInt()
        val stampBlue = "#0A35E8".toColorInt()
        val redCancel = "#B91C1C".toColorInt()

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun preparePageCanvas(c: Canvas) {
            c.drawColor(paperBgColor)
            c.save()
            c.scale(scale, scale)
            val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#F1F5F9".toColorInt()
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            c.drawCircle(logicalW * 0.14f, logicalH * 0.45f, 90f, watermarkPaint)
            c.drawCircle(logicalW * 0.86f, logicalH * 0.72f, 110f, watermarkPaint)
        }

        preparePageCanvas(canvas)

        // Top-left MAMO Hardware Store Emblem positioned cleanly ABOVE the header wave
        MamoInvoiceArtRenderer.drawMamoHouseLogo(canvas, 28f, 10f, 86f, navyColor, goldColor)

        val storeTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 23f
            color = navyColor
            isFakeBoldText = true
        }
        val subtitleGoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 14f
            color = goldColor
        }
        val pillWhitePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 10.5f
            color = Color.WHITE
        }
        val navyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.FILL
        }
        val goldFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.FILL
        }
        val navyStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val goldStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }

        drawRtlText(canvas, prefs.storeName.ifBlank { "متجر خردوات المامو" }, storeTitlePaint, 420, 140f, 12f, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }, subtitleGoldPaint, 420, 140f, 46f, Layout.Alignment.ALIGN_CENTER)

        val addressLabel = listOf(
            prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
            prefs.storePhone.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" • ")
        val pillRect = RectF(195f, 70f, 505f, 91f)
        canvas.drawRoundRect(pillRect, 10.5f, 10.5f, navyFillPaint)
        drawRtlText(canvas, addressLabel, pillWhitePaint, 300, 200f, 72.5f, Layout.Alignment.ALIGN_CENTER)

        // Sweeping Gold & Navy Header Wave (starts cleanly below MAMO logo and address pill)
        val goldWave = Path().apply {
            moveTo(0f, 99f)
            quadTo(logicalW * 0.48f, 131f, logicalW, 102f)
            lineTo(logicalW, 117f)
            quadTo(logicalW * 0.48f, 141f, 0f, 112f)
            close()
        }
        canvas.drawPath(goldWave, goldFillPaint)

        val navyWave = Path().apply {
            moveTo(0f, 107f)
            quadTo(logicalW * 0.48f, 137f, logicalW, 110f)
            lineTo(logicalW, 125f)
            quadTo(logicalW * 0.48f, 148f, 0f, 124f)
            close()
        }
        canvas.drawPath(navyWave, navyFillPaint)

        // Centered "فاتورة مبيعات" Ribbon Banner with side gold lines
        canvas.drawLine(28f, 143f, 184f, 143f, goldStrokePaint.apply { strokeWidth = 1.6f })
        canvas.drawLine(28f, 147f, 184f, 147f, goldStrokePaint.apply { strokeWidth = 0.9f })
        canvas.drawLine(411f, 143f, 567f, 143f, goldStrokePaint.apply { strokeWidth = 1.6f })
        canvas.drawLine(411f, 147f, 567f, 147f, goldStrokePaint.apply { strokeWidth = 0.9f })

        val ribbonRect = RectF(188f, 127f, 407f, 161f)
        canvas.drawRoundRect(ribbonRect, 17f, 17f, navyFillPaint)
        canvas.drawRoundRect(
            RectF(191f, 130f, 404f, 158f),
            14f,
            14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldColor
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }
        )
        val bannerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 16f
            color = Color.WHITE
            isFakeBoldText = true
        }
        drawRtlText(canvas, "فاتورة مبيعات", bannerPaint, 200, 197.5f, 132f, Layout.Alignment.ALIGN_CENTER)

        if (invoice.isCancelled) {
            val cancelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = invoiceTypeface
                textSize = 13f
                color = redCancel
            }
            drawRtlText(canvas, "فاتورة ملغاة", cancelPaint, 160, 217f, 162f, Layout.Alignment.ALIGN_CENTER)
        }

        // Metadata (Right) & Buyer Info Box (Left)
        var y = 176f
        val yearStr = SimpleDateFormat("yyyy", Locale.US).format(Date(invoice.createdAt))
        val dateStr = formatShortDate(invoice.createdAt, prefs.digitStyle)
        val timeStr = formatArabicTime(invoice.createdAt, prefs.digitStyle)
        val invCode = "INV-$yearStr-${invoice.invoiceNumber.toString().padStart(4, '0')}"

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 11f
            color = navyColor
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 11f
            color = "#0F172A".toColorInt()
        }
        val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 10.5f
            color = "#0F172A".toColorInt()
        }

        // Right Column Metadata (x = 310..567)
        val metaRows = listOf(
            "رقم الفاتورة:" to invCode,
            "تاريخ الإصدار:" to dateStr,
            "وقت الإصدار:" to timeStr
        )
        val slateFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = slatePillColor }
        var metaY = y
        metaRows.forEach { (lbl, valStr) ->
            canvas.drawCircle(558f, metaY + 10f, 5.5f, navyFillPaint)
            drawRtlText(canvas, lbl, labelPaint, 82, 466f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
            val vRect = RectF(314f, metaY, 462f, metaY + 19f)
            canvas.drawRoundRect(vRect, 4f, 4f, slateFill)
            drawRtlText(canvas, valStr, valuePaint, 142, 317f, metaY + 2f, Layout.Alignment.ALIGN_CENTER)
            metaY += 23f
        }

        val isCashInvoice = invoice.paymentMethod == "CASH"
        canvas.drawCircle(558f, metaY + 10f, 5.5f, navyFillPaint)
        drawRtlText(canvas, "نوع الفاتورة:", labelPaint, 82, 466f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 444f, metaY + 4f, isCashInvoice, navyColor)
        drawRtlText(canvas, "نقدية", smallPaint, 44, 396f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 374f, metaY + 4f, !isCashInvoice, navyColor)
        drawRtlText(canvas, "آجلة", smallPaint, 44, 326f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        metaY += 22f

        val dispCurr = CurrencyCode.fromCode(invoice.displayCurrency)
        val isSyp = dispCurr == CurrencyCode.SYP
        canvas.drawCircle(558f, metaY + 10f, 5.5f, navyFillPaint)
        drawRtlText(canvas, "العملة:", labelPaint, 82, 466f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 444f, metaY + 4f, isSyp, navyColor)
        drawRtlText(canvas, prefs.localCurrencySymbol, smallPaint, 40, 400f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)
        drawCheckbox(canvas, 374f, metaY + 4f, !isSyp, navyColor)
        drawRtlText(canvas, prefs.usdCurrencySymbol, smallPaint, 40, 330f, metaY + 2f, Layout.Alignment.ALIGN_NORMAL)

        // Left Column: Buyer Info Card (x = 28..296, y = 176..290)
        val buyerBox = RectF(28f, y, 296f, y + 114f)
        canvas.drawRoundRect(buyerBox, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(buyerBox, 8f, 8f, navyStrokePaint.apply { strokeWidth = 1.2f })
        val buyerHeader = Path().apply {
            addRoundRect(RectF(28f, y, 296f, y + 25f), floatArrayOf(8f, 8f, 8f, 8f, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
        canvas.drawPath(buyerHeader, navyFillPaint)
        val whiteHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 11.5f
            color = Color.WHITE
        }
        drawRtlText(canvas, "بيانات المشتري", whiteHeaderPaint, 250, 38f, y + 4.5f, Layout.Alignment.ALIGN_CENTER)

        val buyerRows = listOf(
            "اسم المشتري:" to invoice.customerName.ifBlank { "زبون نقدي" },
            "رقم الهاتف:" to (customerPhone?.takeIf { it.isNotBlank() } ?: "—"),
            "العنوان:" to (customerAddress?.takeIf { it.isNotBlank() } ?: "—")
        )
        val buyerFrameFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#F8FAFC".toColorInt() }
        val buyerFrameBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#CBD5E1".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        var by = y + 32f
        buyerRows.forEach { (lbl, valStr) ->
            drawRtlText(canvas, lbl, labelPaint, 76, 212f, by + 2.5f, Layout.Alignment.ALIGN_NORMAL)
            val valBox = RectF(36f, by, 206f, by + 20f)
            canvas.drawRoundRect(valBox, 3f, 3f, buyerFrameFill)
            canvas.drawRoundRect(valBox, 3f, 3f, buyerFrameBorder)
            drawRtlText(canvas, valStr, valuePaint, 162, 40f, by + 2.5f, Layout.Alignment.ALIGN_CENTER)
            by += 26f
        }

        // 7-Column RTL Table
        y = 306f
        val colBounds = floatArrayOf(567f, 513f, 333f, 275f, 227f, 157f, 97f, 28f)
        val colHeaders = listOf("الرقم التسلسلي", "اسم المادة", "الوحدة", "الكمية", "سعر الوحدة", "الخصم", "الإجمالي")

        fun drawTableHeader(topY: Float): Float {
            val h = 30f
            val hRect = RectF(28f, topY, 567f, topY + h)
            canvas.drawRoundRect(hRect, 4f, 4f, navyFillPaint)
            val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = invoiceTypeface
                textSize = 10.5f
                color = Color.WHITE
            }
            val divPaint = Paint().apply { color = Color.argb(110, 255, 255, 255); strokeWidth = 0.8f }
            for (i in colHeaders.indices) {
                val rightX = colBounds[i]
                val leftX = colBounds[i + 1]
                val w = (rightX - leftX).toInt()
                drawRtlText(canvas, colHeaders[i], thPaint, w, leftX, topY + 7f, Layout.Alignment.ALIGN_CENTER)
                if (i < colHeaders.lastIndex) {
                    canvas.drawLine(leftX, topY + 3f, leftX, topY + h - 3f, divPaint)
                }
            }
            return topY + h
        }

        y = drawTableHeader(y)

        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 10.8f
            color = "#0F172A".toColorInt()
        }
        val cellBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 10.8f
            color = navyColor
        }
        val rowWhitePaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        val rowAltPaint = Paint().apply { color = "#F8FAFC".toColorInt(); style = Paint.Style.FILL }
        val gridPaint = Paint().apply { color = navyColor; style = Paint.Style.STROKE; strokeWidth = 0.8f }

        items.forEachIndexed { idx, item ->
            val unitDisp = CurrencyConverter.fromUsd(item.unitPriceUsd, dispCurr, invoice.exchangeRateAtCreation)
            val discDisp = CurrencyConverter.fromUsd(item.discountUsd, dispCurr, invoice.exchangeRateAtCreation)
            val lineDisp = CurrencyConverter.fromUsd(item.lineTotalUsd, dispCurr, invoice.exchangeRateAtCreation)

            val nameLayout = StaticLayout.Builder.obtain(item.productName, 0, item.productName.length, cellBoldPaint, 170)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(4f, 1.15f)
                .setIncludePad(false)
                .build()
            val rowH = maxOf(28f, nameLayout.height + 14f)

            if (y + rowH > logicalH - 290f) {
                canvas.restore()
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                preparePageCanvas(canvas)
                y = 32f
                y = drawTableHeader(y)
            }

            val rRect = RectF(28f, y, 567f, y + rowH)
            canvas.drawRect(rRect, if (idx % 2 == 0) rowWhitePaint else rowAltPaint)
            canvas.drawRect(rRect, gridPaint)

            for (i in 1 until colBounds.size - 1) {
                canvas.drawLine(colBounds[i], y, colBounds[i], y + rowH, gridPaint)
            }

            val cells = listOf(
                NumberFormatter.formatNumber((idx + 1).toDouble(), 0, prefs.digitStyle),
                item.productName,
                item.unitName,
                NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle),
                NumberFormatter.formatInvoiceCurrency(unitDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol),
                NumberFormatter.formatInvoiceCurrency(discDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol),
                NumberFormatter.formatInvoiceCurrency(lineDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)
            )
            cells.forEachIndexed { cIdx, txt ->
                val rightX = colBounds[cIdx]
                val leftX = colBounds[cIdx + 1]
                val w = (rightX - leftX).toInt() - 4
                val paintToUse = if (cIdx == 1 || cIdx == 6) cellBoldPaint else cellPaint
                drawRtlText(canvas, txt, paintToUse, w.coerceAtLeast(10), leftX + 2f, y + (rowH - 13f) / 2f, Layout.Alignment.ALIGN_CENTER)
            }
            y += rowH
        }

        // Pad up to 5 ruled rows on single-page invoices so the table matches the full-page invoice geometry
        if (pageNum == 1 && items.size < 5) {
            val minRowsToDraw = 5 - items.size
            for (padIdx in 0 until minRowsToDraw) {
                val emptyRowH = 26f
                if (y + emptyRowH > logicalH - 300f) break
                val rowIdx = items.size + padIdx
                val rRect = RectF(28f, y, 567f, y + emptyRowH)
                canvas.drawRect(rRect, if (rowIdx % 2 == 0) rowWhitePaint else rowAltPaint)
                canvas.drawRect(rRect, gridPaint)
                for (i in 1 until colBounds.size - 1) {
                    canvas.drawLine(colBounds[i], y, colBounds[i], y + emptyRowH, gridPaint)
                }
                y += emptyRowH
            }
        }

        // Ensure room for Totals, Words, Stamp, Signatures, Footer
        if (y > logicalH - 295f) {
            canvas.restore()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            preparePageCanvas(canvas)
            y = 40f
        } else {
            y += 16f
        }

        // Totals (Right) + Amount in Words Box (Left)
        val subtotalDisp = CurrencyConverter.fromUsd(invoice.subtotalUsd, dispCurr, invoice.exchangeRateAtCreation)
        val totalDisp = CurrencyConverter.fromUsd(invoice.totalUsd, dispCurr, invoice.exchangeRateAtCreation)
        val paidDisp = CurrencyConverter.fromUsd(invoice.paidUsd, dispCurr, invoice.exchangeRateAtCreation)
        val remDisp = CurrencyConverter.fromUsd(invoice.remainingUsd, dispCurr, invoice.exchangeRateAtCreation)

        val totalsRows = buildList {
            add(Triple("إجمالي قيمة المواد:", NumberFormatter.formatInvoiceCurrency(subtotalDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), false))
            if (invoice.discountUsd > 0.0) {
                val discDisp = CurrencyConverter.fromUsd(invoice.discountUsd, dispCurr, invoice.exchangeRateAtCreation)
                add(Triple("خصم الفاتورة:", NumberFormatter.formatInvoiceCurrency(discDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), false))
            }
            add(Triple("المجموع النهائي:", NumberFormatter.formatInvoiceCurrency(totalDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), true))
            add(Triple("المبلغ المدفوع:", NumberFormatter.formatInvoiceCurrency(paidDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), false))
            add(Triple("المبلغ المتبقي:", NumberFormatter.formatInvoiceCurrency(remDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), false))
        }

        val totLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 11f; color = Color.WHITE
        }
        val totLabelGoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 11.2f; color = softGoldColor
        }
        val totValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 11.5f; color = navyColor
        }
        val totValHighlightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 12.2f; color = navyColor; isFakeBoldText = true
        }
        val goldRowPaint = Paint().apply { color = "#FFE7D9".toColorInt(); style = Paint.Style.FILL }

        var ty = y
        totalsRows.forEach { (lbl, valStr, isHighlight) ->
            val rH = if (isHighlight) 27f else 23f
            val lblRect = RectF(445f, ty, 567f, ty + rH)
            val valRect = RectF(314f, ty, 445f, ty + rH)
            canvas.drawRect(lblRect, navyFillPaint)
            canvas.drawRect(valRect, if (isHighlight) goldRowPaint else rowWhitePaint)
            canvas.drawRect(RectF(314f, ty, 567f, ty + rH), gridPaint)
            canvas.drawLine(445f, ty, 445f, ty + rH, gridPaint)
            val textOffsetY = ty + (rH - 13f) / 2f
            drawRtlText(canvas, lbl, if (isHighlight) totLabelGoldPaint else totLabelPaint, 114, 449f, textOffsetY, Layout.Alignment.ALIGN_CENTER)
            drawRtlText(canvas, valStr, if (isHighlight) totValHighlightPaint else totValPaint, 125, 317f, textOffsetY, Layout.Alignment.ALIGN_CENTER)
            ty += rH
        }

        // Left: "المبلغ المستحق كتابة:" + Dual-currency equivalent
        val wordsBox = RectF(28f, y + 6f, 296f, y + 104f)
        canvas.drawRoundRect(wordsBox, 8f, 8f, rowWhitePaint)
        canvas.drawRoundRect(wordsBox, 8f, 8f, navyStrokePaint.apply { strokeWidth = 1.2f })
        val wordsHdr = Path().apply {
            addRoundRect(RectF(28f, y + 6f, 296f, y + 31f), floatArrayOf(8f, 8f, 8f, 8f, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
        canvas.drawPath(wordsHdr, navyFillPaint)
        drawRtlText(canvas, "المبلغ المستحق كتابة:", whiteHeaderPaint, 250, 38f, y + 11f, Layout.Alignment.ALIGN_CENTER)
        val activeCurrSymbol = if (dispCurr == CurrencyCode.USD) prefs.usdCurrencySymbol else prefs.localCurrencySymbol
        val tafqeet = ArabicNumberToWords.formatAmountInWords(totalDisp, dispCurr, customSymbol = activeCurrSymbol)
        drawRtlText(canvas, tafqeet, valuePaint, 252, 36f, y + 42f, Layout.Alignment.ALIGN_CENTER)
        if (invoice.exchangeRateAtCreation > 0.0) {
            val altCurr = if (dispCurr == CurrencyCode.USD) CurrencyCode.SYP else CurrencyCode.USD
            val altTotal = CurrencyConverter.fromUsd(invoice.totalUsd, altCurr, invoice.exchangeRateAtCreation)
            val altText = "المعادل: ${NumberFormatter.formatInvoiceCurrency(altTotal, altCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}"
            drawRtlText(canvas, altText, smallPaint, 252, 36f, y + 81f, Layout.Alignment.ALIGN_CENTER)
        }

        // Anchor Official Circular Blue Store Stamp + Notes + Footer cleanly to the bottom of the page (No Signatures)
        val stampY = maxOf(ty + 18f, logicalH - 196f)

        MamoInvoiceArtRenderer.drawCurvedOfficialBlueStamp(
            canvas = canvas,
            cx = 297.5f,
            cy = stampY + 46f,
            radius = 48f,
            storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" },
            subtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
            address = prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
            cairoTypeface = invoiceTypeface,
            stampColor = stampBlue
        )

        // Notes Ribbon + Footer anchored relative to logicalH
        val notesY = stampY + 100f
        canvas.drawLine(28f, notesY + 10f, 466f, notesY + 10f, goldStrokePaint.apply { strokeWidth = 1.2f })
        canvas.drawRoundRect(RectF(468f, notesY, 567f, notesY + 20f), 10f, 10f, navyFillPaint)
        drawRtlText(canvas, "ملاحظات إضافية:", pillWhitePaint, 95, 470f, notesY + 3f, Layout.Alignment.ALIGN_CENTER)
        if (!invoice.notes.isNullOrBlank()) {
            drawRtlText(canvas, invoice.notes, smallPaint, 430, 28f, notesY + 23f, Layout.Alignment.ALIGN_NORMAL)
        }

        val footerTextY = logicalH - 60f
        val footerMsg = prefs.invoiceFooter.ifBlank { "نشكركم على ثقتكم بمتجر خردوات المامو" }
        drawRtlText(canvas, footerMsg, labelPaint, 400, 97.5f, footerTextY, Layout.Alignment.ALIGN_CENTER)
        drawRtlText(canvas, prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }, labelPaint, 400, 97.5f, footerTextY + 15f, Layout.Alignment.ALIGN_CENTER)

        // Bottom Gold & Navy Ribbon Footer
        val btmLeftNavy = Path().apply {
            moveTo(0f, logicalH - 22f)
            lineTo(155f, logicalH - 22f)
            lineTo(175f, logicalH)
            lineTo(0f, logicalH)
            close()
        }
        canvas.drawPath(btmLeftNavy, navyFillPaint)
        val btmLeftGold = Path().apply {
            moveTo(155f, logicalH - 22f)
            lineTo(205f, logicalH - 22f)
            lineTo(185f, logicalH)
            lineTo(175f, logicalH)
            close()
        }
        canvas.drawPath(btmLeftGold, goldFillPaint)

        val btmRightNavy = Path().apply {
            moveTo(logicalW, logicalH - 22f)
            lineTo(logicalW - 155f, logicalH - 22f)
            lineTo(logicalW - 175f, logicalH)
            lineTo(logicalW, logicalH)
            close()
        }
        canvas.drawPath(btmRightNavy, navyFillPaint)
        val btmRightGold = Path().apply {
            moveTo(logicalW - 155f, logicalH - 22f)
            lineTo(logicalW - 205f, logicalH - 22f)
            lineTo(logicalW - 185f, logicalH)
            lineTo(logicalW - 175f, logicalH)
            close()
        }
        canvas.drawPath(btmRightGold, goldFillPaint)

        canvas.restore()
        doc.finishPage(page)
        val outFile = File(exportsDir(), "invoice_sale_${invoice.invoiceNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    private fun drawCheckbox(canvas: Canvas, x: Float, y: Float, checked: Boolean, color: Int) {
        val boxSize = 11f
        val rect = RectF(x, y, x + boxSize, y + boxSize)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        canvas.drawRoundRect(rect, 2f, 2f, stroke)
        if (checked) {
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(x + 2.5f, y + 6f, x + 5f, y + 8.5f, tickPaint)
            canvas.drawLine(x + 5f, y + 8.5f, x + 9f, y + 2.5f, tickPaint)
        }
    }

    private fun formatShortDate(timestamp: Long, digitStyle: DigitStyle): String {
        val raw = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(timestamp))
        return if (digitStyle == DigitStyle.ARABIC) NumberFormatter.toArabicDigits(raw) else raw
    }

    private fun formatArabicTime(timestamp: Long, digitStyle: DigitStyle): String {
        val hour24 = SimpleDateFormat("HH", Locale.US).format(Date(timestamp)).toIntOrNull() ?: 0
        val amPm = if (hour24 < 12) "ص" else "م"
        val raw = SimpleDateFormat("hh:mm", Locale.US).format(Date(timestamp)) + " $amPm"
        return if (digitStyle == DigitStyle.ARABIC) NumberFormatter.toArabicDigits(raw) else raw
    }

    fun generatePurchaseInvoicePdf(
        invoice: PurchaseInvoiceEntity,
        items: List<PurchaseInvoiceItemEntity>,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = 36f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 18.5f; color = "#0A35E8".toColorInt(); isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 12.2f; color = "#0F172A".toColorInt()
        }

        y = drawRtlText(canvas, "${prefs.storeName} - فاتورة شراء #${invoice.invoiceNumber}", titlePaint, pageWidth - 72, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y = drawRtlText(
            canvas,
            "المورّد: ${invoice.supplierName}  |  التاريخ: ${NumberFormatter.formatDateTime(invoice.createdAt, prefs.digitStyle)}\n" +
                "سعر الصرف: ${NumberFormatter.formatNumber(invoice.exchangeRateAtCreation, 0, prefs.digitStyle)} ${prefs.localCurrencySymbol}",
            bodyPaint,
            pageWidth - 72,
            36f,
            y + 12f,
            Layout.Alignment.ALIGN_NORMAL
        )
        y += 12f
        items.forEach { item ->
            y = drawRtlText(
                canvas,
                "• ${item.productName}: ${NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle)} ${item.unitName} × " +
                    NumberFormatter.formatCurrency(item.unitCostUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol),
                bodyPaint,
                pageWidth - 72,
                36f,
                y + 5f,
                Layout.Alignment.ALIGN_NORMAL
            )
        }
        y += 12f
        drawRtlText(
            canvas,
            "الإجمالي: ${NumberFormatter.formatDualCurrency(invoice.totalUsd, invoice.exchangeRateAtCreation, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}\n" +
                "المدفوع: ${NumberFormatter.formatCurrency(invoice.paidUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}  |  المتبقي: ${NumberFormatter.formatCurrency(invoice.remainingUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}",
            bodyPaint,
            pageWidth - 72,
            36f,
            y,
            Layout.Alignment.ALIGN_NORMAL
        )
        doc.finishPage(page)
        val outFile = File(exportsDir(), "invoice_purchase_${invoice.invoiceNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateDebtStatementPdf(
        partyName: String,
        isCustomer: Boolean,
        balanceUsd: Double,
        debts: List<DebtEntity>,
        rate: Double,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = 36f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 18.5f; color = "#0A35E8".toColorInt(); isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 12.2f; color = "#0F172A".toColorInt()
        }

        val roleLabel = if (isCustomer) "كشف حساب زبون" else "كشف حساب مورّد"
        y = drawRtlText(canvas, "${prefs.storeName}\n$roleLabel: $partyName", titlePaint, pageWidth - 72, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y = drawRtlText(
            canvas,
            "الرصيد الحالي: ${NumberFormatter.formatDualCurrency(balanceUsd, rate, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)}",
            bodyPaint,
            pageWidth - 72,
            36f,
            y + 12f,
            Layout.Alignment.ALIGN_NORMAL
        )
        y += 10f
        debts.forEach { d ->
            val line = "${NumberFormatter.formatDateTime(d.createdAt, prefs.digitStyle)} — المتبقي: " +
                "${NumberFormatter.formatCurrency(d.remainingAmountUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)} " +
                "(الأصل: ${NumberFormatter.formatCurrency(d.originalAmountUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)})"
            y = drawRtlText(canvas, line, bodyPaint, pageWidth - 72, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL)
        }
        doc.finishPage(page)
        val outFile = File(exportsDir(), "statement_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateProfitReportPdf(
        title: String,
        rows: List<ProfitAnalyticsRow>,
        rate: Double,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 36f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 17.5f; color = "#0A35E8".toColorInt(); isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 11.8f; color = "#0F172A".toColorInt()
        }

        y = drawRtlText(canvas, "${prefs.storeName} - $title", titlePaint, pageWidth - 72, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y += 12f
        rows.forEach { row ->
            if (y > pageHeight - 80) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 36f
            }
            val text = "${row.title} (${row.subtitle}) | مبيع: ${NumberFormatter.formatNumber(row.soldQty, 1, prefs.digitStyle)} | " +
                "مبيعات: ${NumberFormatter.formatCurrency(row.revenueUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)} | " +
                "ربح: ${NumberFormatter.formatCurrency(row.profitUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)} (${NumberFormatter.formatPercent(row.marginPercent, prefs.digitStyle)})"
            y = drawRtlText(canvas, text, bodyPaint, pageWidth - 72, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL)
        }
        doc.finishPage(page)
        val outFile = File(exportsDir(), "profit_report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateQrLabelsPdf(
        items: List<QrLabelPrintItem>,
        prefs: AppPreferences
    ): File {
        val expanded = items
            .filter { it.internalCode.isNotBlank() }
            .flatMap { item -> List(item.copies.coerceIn(1, 100)) { item } }
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 22f
        val marginY = 24f
        val cols = 3
        val rows = 7
        val gapX = 10f
        val gapY = 8f
        val cellW = (pageWidth - marginX * 2 - gapX * (cols - 1)) / cols
        val cellH = (pageHeight - marginY * 2 - gapY * (rows - 1)) / rows
        val perPage = cols * rows

        val storeHeader = prefs.storeName.ifBlank { "متجر خردوات المامو" }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#94A3B8".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f, 3f), 0f)
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 7.8f
            color = "#475569".toColorInt()
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 9.5f
            color = "#0F172A".toColorInt()
            isFakeBoldText = true
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 9.5f
            color = "#0A35E8".toColorInt()
            isFakeBoldText = true
        }

        val qrCache = mutableMapOf<String, android.graphics.Bitmap>()
        val chunks = if (expanded.isEmpty()) listOf(emptyList()) else expanded.chunked(perPage)
        chunks.forEachIndexed { pageIndex, chunk ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create())
            val canvas = page.canvas
            canvas.drawColor("#F8FAFC".toColorInt())
            chunk.forEachIndexed { idx, labelItem ->
                val r = idx / cols
                val c = idx % cols
                val left = marginX + c * (cellW + gapX)
                val top = marginY + r * (cellH + gapY)
                val rect = RectF(left, top, left + cellW, top + cellH)
                canvas.drawRoundRect(rect, 6f, 6f, bgPaint)
                canvas.drawRoundRect(rect, 6f, 6f, borderPaint)

                drawRtlText(canvas, storeHeader, headerPaint, (cellW - 10f).toInt(), left + 5f, top + 4f, Layout.Alignment.ALIGN_CENTER)

                val qrSize = 54f
                val qrBmp = qrCache.getOrPut(labelItem.internalCode) {
                    QrCodeGenerator.generateQrBitmap(labelItem.internalCode, 180)
                }
                val qrLeft = left + (cellW - qrSize) / 2f
                val qrTop = top + 16f
                canvas.drawBitmap(qrBmp, null, RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), null)

                val safeName = labelItem.productName.take(36)
                drawRtlText(canvas, safeName, namePaint, (cellW - 10f).toInt(), left + 5f, qrTop + qrSize + 2f, Layout.Alignment.ALIGN_CENTER)
                drawRtlText(canvas, labelItem.internalCode, codePaint, (cellW - 10f).toInt(), left + 5f, top + cellH - 16f, Layout.Alignment.ALIGN_CENTER)
            }
            doc.finishPage(page)
        }

        val outFile = File(exportsDir(), "qr_labels_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateStockMovementsPdf(
        movements: List<com.example.data.local.entity.StockMovementEntity>,
        filterLabel: String,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 32f
        val contentWidth = pageWidth - 64

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 16f
            color = "#0A35E8".toColorInt()
            isFakeBoldText = true
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 10f
            color = "#475569".toColorInt()
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 9.5f
            color = "#0F172A".toColorInt()
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#CBD5E1".toColorInt()
            strokeWidth = 0.8f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 34f

        fun drawHeader(c: Canvas): Float {
            var curY = 30f
            val storeHeader = prefs.storeName.ifBlank { "متجر خردوات المامو" }
            curY = drawRtlText(c, "سجل حركات المخزون — $storeHeader", titlePaint, contentWidth, marginX, curY, Layout.Alignment.ALIGN_NORMAL)
            val generatedAt = NumberFormatter.formatDateTime(System.currentTimeMillis(), prefs.digitStyle)
            curY = drawRtlText(
                c,
                "التصنيف: $filterLabel  •  عدد الحركات: ${NumberFormatter.formatNumber(movements.size.toDouble(), 0, prefs.digitStyle)}  •  $generatedAt",
                subtitlePaint,
                contentWidth,
                marginX,
                curY + 4f,
                Layout.Alignment.ALIGN_NORMAL
            )
            c.drawLine(marginX, curY + 8f, pageWidth - marginX, curY + 8f, dividerPaint)
            return curY + 14f
        }

        y = drawHeader(canvas)

        if (movements.isEmpty()) {
            drawRtlText(canvas, "لا توجد حركات مخزون مطابقة للفلتر الحالي.", bodyPaint, contentWidth, marginX, y + 10f, Layout.Alignment.ALIGN_NORMAL)
        } else {
            movements.forEach { m ->
                if (y > pageHeight - 68f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = drawHeader(canvas)
                }
                val typeLabel = when {
                    m.movementType.equals("SALE", ignoreCase = true) -> "بيع"
                    m.movementType.equals("PURCHASE", ignoreCase = true) -> "شراء"
                    m.movementType.equals("INITIAL", ignoreCase = true) -> "رصيد افتتاحي"
                    m.movementType.contains("STOCKTAKE", ignoreCase = true) -> "جرد"
                    m.movementType.contains("RETURN", ignoreCase = true) -> "مرتجع"
                    m.movementType.contains("CANCEL", ignoreCase = true) -> "إلغاء فاتورة"
                    m.movementType.contains("MERGE", ignoreCase = true) -> "دمج صنف"
                    else -> "تعديل رصيد"
                }
                val sign = if (m.quantityDelta >= 0) "+" else ""
                val deltaStr = "$sign${NumberFormatter.formatNumber(m.quantityDelta, 1, prefs.digitStyle)}"
                val beforeStr = NumberFormatter.formatNumber(m.quantityBefore, 1, prefs.digitStyle)
                val afterStr = NumberFormatter.formatNumber(m.quantityAfter, 1, prefs.digitStyle)
                val dateStr = NumberFormatter.formatDateTime(m.createdAt, prefs.digitStyle)
                val notePart = m.note?.takeIf { it.isNotBlank() }?.let { " | $it" } ?: ""
                val line = "${m.productName} [$typeLabel] | التغيير: $deltaStr ($beforeStr ← $afterStr) | الموظف: ${m.userName} | $dateStr$notePart"
                y = drawRtlText(canvas, line, bodyPaint, contentWidth, marginX, y + 4f, Layout.Alignment.ALIGN_NORMAL)
                canvas.drawLine(marginX, y + 4f, pageWidth - marginX, y + 4f, dividerPaint)
                y += 8f
            }
        }

        doc.finishPage(page)
        val outFile = File(exportsDir(), "stock_movements_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateDailyClosingPdf(
        dateKey: String,
        salesCount: Int,
        totalSalesUsd: Double,
        totalCollectedUsd: Double,
        totalCreditAddedUsd: Double,
        totalExpensesUsd: Double,
        totalWithdrawalsUsd: Double,
        totalProfitUsd: Double,
        netCashInDrawerUsd: Double,
        exchangeRate: Double,
        includeProfit: Boolean,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        val contentWidth = pageWidth - 72
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol
        val ds = prefs.digitStyle

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 19f; color = "#0A35E8".toColorInt(); isFakeBoldText = true
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 12f; color = "#475569".toColorInt()
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 13f; color = "#0F172A".toColorInt()
        }
        val highlightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 15f; color = "#0A35E8".toColorInt(); isFakeBoldText = true
        }
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#CBD5E1".toColorInt(); strokeWidth = 1f }

        var y = 40f
        y = drawRtlText(canvas, "${prefs.storeName.ifBlank { "خردوات المامو" }} — ملخص إقفال الصندوق اليومي", titlePaint, contentWidth, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y = drawRtlText(canvas, "التاريخ: $dateKey  •  سعر الصرف: ${NumberFormatter.formatNumber(exchangeRate, 0, ds)} $localSym", subtitlePaint, contentWidth, 36f, y + 8f, Layout.Alignment.ALIGN_CENTER)
        y += 16f
        canvas.drawLine(36f, y, (pageWidth - 36).toFloat(), y, divider)
        y += 18f

        val rows = buildList {
            add("عدد فواتير البيع" to "$salesCount")
            add("إجمالي المبيعات" to NumberFormatter.formatDualCurrency(totalSalesUsd, exchangeRate, ds, usdSym, localSym))
            add("المحصّل نقداً" to NumberFormatter.formatCurrency(totalCollectedUsd, CurrencyCode.USD, ds, usdSym, localSym))
            add("المبيعات الآجلة (ديون جديدة)" to NumberFormatter.formatCurrency(totalCreditAddedUsd, CurrencyCode.USD, ds, usdSym, localSym))
            add("المصاريف اليومية" to "-${NumberFormatter.formatCurrency(totalExpensesUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            add("السحوبات الشخصية" to "-${NumberFormatter.formatCurrency(totalWithdrawalsUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            if (includeProfit) {
                add("إجمالي ربح الفواتير" to NumberFormatter.formatCurrency(totalProfitUsd, CurrencyCode.USD, ds, usdSym, localSym))
            }
        }
        rows.forEach { (label, value) ->
            y = drawRtlText(canvas, "$label: $value", bodyPaint, contentWidth, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL)
            canvas.drawLine(36f, y + 6f, (pageWidth - 36).toFloat(), y + 6f, divider)
            y += 12f
        }
        y += 10f
        drawRtlText(
            canvas,
            "صافي النقد المتوقع في الصندوق: ${NumberFormatter.formatDualCurrency(netCashInDrawerUsd, exchangeRate, ds, usdSym, localSym)}",
            highlightPaint,
            contentWidth,
            36f,
            y,
            Layout.Alignment.ALIGN_CENTER
        )
        doc.finishPage(page)
        val outFile = File(exportsDir(), "daily_closing_${dateKey}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateReturnReceiptPdf(
        ret: com.example.data.local.entity.ReturnEntity,
        prefs: AppPreferences
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        val contentWidth = pageWidth - 72
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol
        val ds = prefs.digitStyle
        val isSaleReturn = ret.returnType == "SALE_RETURN"

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 19f; color = "#C2410C".toColorInt(); isFakeBoldText = true
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 12f; color = "#475569".toColorInt()
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 13f; color = "#0F172A".toColorInt()
        }
        val highlightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 16f; color = "#C2410C".toColorInt(); isFakeBoldText = true
        }
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#CBD5E1".toColorInt(); strokeWidth = 1f }

        val kindLabel = if (isSaleReturn) "إيصال مرتجع مبيع" else "إيصال مرتجع شراء"
        val partyLabel = if (isSaleReturn) "العميل" else "المورد"

        var y = 44f
        y = drawRtlText(canvas, "${prefs.storeName.ifBlank { "خردوات المامو" }} — $kindLabel", titlePaint, contentWidth, 36f, y, Layout.Alignment.ALIGN_CENTER)
        y = drawRtlText(canvas, "رقم الإيصال: #${ret.returnNumber}  •  التاريخ: ${NumberFormatter.formatDateTime(ret.createdAt, ds)}", subtitlePaint, contentWidth, 36f, y + 8f, Layout.Alignment.ALIGN_CENTER)
        y += 16f
        canvas.drawLine(36f, y, (pageWidth - 36).toFloat(), y, divider)
        y += 18f

        val rows = buildList {
            add("نوع العملية" to kindLabel)
            add(partyLabel to ret.partyName.ifBlank { "عام" })
            add("الصنف المرتجع" to ret.productName)
            add("الكمية المرتجعة" to NumberFormatter.formatNumber(ret.quantity, 2, ds))
            add("سعر الوحدة" to NumberFormatter.formatCurrency(ret.unitAmountUsd, CurrencyCode.USD, ds, usdSym, localSym))
            add("سعر الصرف" to "${NumberFormatter.formatNumber(ret.exchangeRateAtCreation, 0, ds)} $localSym")
            if (!ret.reason.isNullOrBlank()) add("سبب الإرجاع" to ret.reason)
            add("المسؤول عن التسجيل" to ret.userName.ifBlank { "المدير" })
        }
        rows.forEach { (label, value) ->
            y = drawRtlText(canvas, "$label: $value", bodyPaint, contentWidth, 36f, y + 6f, Layout.Alignment.ALIGN_NORMAL)
            canvas.drawLine(36f, y + 6f, (pageWidth - 36).toFloat(), y + 6f, divider)
            y += 12f
        }
        y += 16f
        drawRtlText(
            canvas,
            "إجمالي قيمة المرتجع: ${NumberFormatter.formatDualCurrency(ret.totalAmountUsd, ret.exchangeRateAtCreation, ds, usdSym, localSym)}",
            highlightPaint,
            contentWidth,
            36f,
            y,
            Layout.Alignment.ALIGN_CENTER
        )
        doc.finishPage(page)
        val outFile = File(exportsDir(), "return_${ret.returnNumber}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun buildSharePdfIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
            .setLineSpacing(4f, 1.15f)
            .setIncludePad(false)
            .build()
        canvas.withTranslation(x, y) {
            layout.draw(this)
        }
        return y + layout.height
    }
}
