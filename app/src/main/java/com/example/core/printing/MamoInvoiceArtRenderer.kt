package com.example.core.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * رسّام مشترك لشعار متجر خردوات المامو (الترس الميكانيكي الأزرق والبرتقالي ذو 18 سناً وحرف M)،
 * والختم الدائري الرسمي، وتوقيع البائع الحبري لضمان التطابق الكامل بين المعاينة وملفات PDF وطباعة A4.
 */
object MamoInvoiceArtRenderer {

    fun drawMamoHouseLogo(
        canvas: Canvas,
        left: Float,
        top: Float,
        size: Float,
        navyColor: Int = "#0A35E8".toColorInt(),
        goldColor: Int = "#FF6A1A".toColorInt()
    ) {
        val gearBoxSize = size * 0.78f
        val gearLeft = left + (size - gearBoxSize) * 0.5f
        val gearTop = top + size * 0.02f
        val scale = gearBoxSize / 200f

        fun gx(v: Float) = gearLeft + v * scale
        fun gy(v: Float) = gearTop + v * scale
        fun gr(v: Float) = v * scale

        val paperColor = "#FCFCFD".toColorInt()
        val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.FILL
        }
        val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.FILL
        }
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paperColor
            style = Paint.Style.FILL
        }

        // 1) 18-tooth outer gear in Royal Blue
        val teeth = 18
        val ro = 97f
        val ri = 85f
        val tw = 0.085f
        val bw = 0.125f
        val step = (2.0 * PI / teeth).toFloat()
        val gearPath = Path().apply {
            for (i in 0 until teeth) {
                val a = i * step - (PI / 2.0).toFloat()
                fun px(r: Float, ang: Float) = gx(100f + r * cos(ang))
                fun py(r: Float, ang: Float) = gy(100f + r * sin(ang))
                if (i == 0) moveTo(px(ri, a - bw), py(ri, a - bw))
                else lineTo(px(ri, a - bw), py(ri, a - bw))
                lineTo(px(ro, a - tw), py(ro, a - tw))
                lineTo(px(ro, a + tw), py(ro, a + tw))
                lineTo(px(ri, a + bw), py(ri, a + bw))
                val nextA = a + step - bw
                val midA = (a + bw + nextA) * 0.5f
                quadTo(px(ri * 1.003f, midA), py(ri * 1.003f, midA), px(ri, nextA), py(ri, nextA))
            }
            close()
        }
        canvas.drawPath(gearPath, bluePaint)

        // 2) Crisp paper rim + hairline blue ring + blue band + white center disc
        canvas.drawCircle(gx(100f), gy(100f), gr(80f), paperPaint)
        val rimStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.STROKE
            strokeWidth = (1.8f * scale).coerceAtLeast(1f)
        }
        canvas.drawCircle(gx(100f), gy(100f), gr(76f), rimStroke)
        canvas.drawCircle(gx(100f), gy(100f), gr(73.5f), bluePaint)
        canvas.drawCircle(gx(100f), gy(100f), gr(61.5f), paperPaint)

        // 3) 60 Vibrant Orange dots inside the blue ring
        for (i in 0 until 60) {
            val rad = (i * 6f * PI / 180.0).toFloat()
            canvas.drawCircle(
                gx(100f + 67.5f * cos(rad)),
                gy(100f + 67.5f * sin(rad)),
                gr(1.85f).coerceAtLeast(0.8f),
                orangePaint
            )
        }

        // 4) Inner bolted Royal Blue hexagon + bold M
        val hexPts = (0 until 6).map { k ->
            val rad = ((-90f + 60f * k) * PI / 180.0).toFloat()
            gx(100f + 45.5f * cos(rad)) to gy(100f + 45.5f * sin(rad))
        }
        val hexPath = Path().apply {
            hexPts.forEachIndexed { idx, (hx, hy) ->
                if (idx == 0) moveTo(hx, hy) else lineTo(hx, hy)
            }
            close()
        }
        val hexStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.STROKE
            strokeWidth = (2.8f * scale).coerceAtLeast(1f)
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(hexPath, hexStroke)

        val mPath = Path().apply {
            moveTo(gx(73f), gy(122f))
            lineTo(gx(73f), gy(79f))
            lineTo(gx(100f), gy(107f))
            lineTo(gx(127f), gy(79f))
            lineTo(gx(127f), gy(122f))
        }
        val mStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navyColor
            style = Paint.Style.STROKE
            strokeWidth = (10.5f * scale).coerceAtLeast(2.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(mPath, mStroke)

        // 5) 6 Orange vertex bolts
        hexPts.forEach { (hx, hy) ->
            canvas.drawCircle(hx, hy, gr(4.2f).coerceAtLeast(1.4f), orangePaint)
        }

        // 6) 4 Compass diamonds at 0, 90, 180, 270 degrees
        listOf(0f, 90f, 180f, 270f).forEach { deg ->
            val rad = (deg * PI / 180.0).toFloat()
            val dcx = gx(100f + 75.5f * cos(rad))
            val dcy = gy(100f + 75.5f * sin(rad))
            canvas.withRotation(45f, dcx, dcy) {
                val wH = gr(5.6f)
                val bH = gr(4.4f)
                val oH = gr(2.9f)
                drawRect(dcx - wH, dcy - wH, dcx + wH, dcy + wH, paperPaint)
                drawRect(dcx - bH, dcy - bH, dcx + bH, dcy + bH, bluePaint)
                drawRect(dcx - oH, dcy - oH, dcx + oH, dcy + oH, orangePaint)
            }
        }

        // 7) Bold "MAMO" wordmark below gear emblem
        val wordPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = size * 0.175f
            color = navyColor
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        canvas.drawText("MAMO", left + size * 0.5f, top + size * 0.96f, wordPaint)
    }

    fun drawCurvedOfficialBlueStamp(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        storeName: String,
        subtitle: String,
        address: String,
        cairoTypeface: Typeface,
        stampColor: Int = "#0A35E8".toColorInt()
    ) {
        val ringOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.048f
        }
        val ringMid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.018f
        }
        val ringInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.022f
        }

        canvas.drawCircle(cx, cy, radius, ringOuter)
        canvas.drawCircle(cx, cy, radius * 0.91f, ringMid)
        canvas.drawCircle(cx, cy, radius * 0.62f, ringInner)

        // Curved Top Arc Text (storeName)
        val topArcRadius = radius * 0.72f
        val topArcRect = RectF(cx - topArcRadius, cy - topArcRadius, cx + topArcRadius, cy + topArcRadius)
        val topPath = Path().apply {
            addArc(topArcRect, 200f, 140f)
        }
        val arcTopPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = radius * 0.175f
            color = stampColor
            textAlign = Paint.Align.CENTER
        }
        canvas.drawTextOnPath(storeName, topPath, 0f, 0f, arcTopPaint)

        // Curved Bottom Arc Text (address)
        val botArcRadius = radius * 0.79f
        val botArcRect = RectF(cx - botArcRadius, cy - botArcRadius, cx + botArcRadius, cy + botArcRadius)
        val botPath = Path().apply {
            addArc(botArcRect, 165f, -150f)
        }
        val arcBotPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = radius * 0.145f
            color = stampColor
            textAlign = Paint.Align.CENTER
        }
        canvas.drawTextOnPath(address, botPath, 0f, 0f, arcBotPaint)

        // Left & Right 5-point stars on the middle ring band
        drawFivePointStar(canvas, cx - radius * 0.76f, cy + radius * 0.02f, radius * 0.105f, stampColor)
        drawFivePointStar(canvas, cx + radius * 0.76f, cy + radius * 0.02f, radius * 0.105f, stampColor)

        // Mini gear + hexagon emblem inside top half of inner circle
        val miniPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = radius * 0.028f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val gearCy = cy - radius * 0.34f
        val hexR = radius * 0.13f
        val hexMini = Path().apply {
            for (k in 0 until 6) {
                val rad = ((-90f + 60f * k) * PI / 180.0).toDouble()
                val hx = cx + (hexR * cos(rad)).toFloat()
                val hy = gearCy + (hexR * sin(rad)).toFloat()
                if (k == 0) moveTo(hx, hy) else lineTo(hx, hy)
            }
            close()
        }
        canvas.drawPath(hexMini, miniPaint)
        canvas.drawCircle(cx, gearCy, radius * 0.045f, miniPaint)

        // Horizontal framing bars & bold MAMO center text
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            strokeWidth = radius * 0.022f
        }
        canvas.drawLine(cx - radius * 0.36f, cy - radius * 0.18f, cx - radius * 0.18f, cy - radius * 0.18f, barPaint)
        canvas.drawLine(cx + radius * 0.18f, cy - radius * 0.18f, cx + radius * 0.36f, cy - radius * 0.18f, barPaint)

        val mamoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = radius * 0.29f
            color = stampColor
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.05f
        }
        canvas.drawText("MAMO", cx, cy + radius * 0.10f, mamoPaint)

        canvas.drawLine(cx - radius * 0.36f, cy + radius * 0.16f, cx - radius * 0.16f, cy + radius * 0.16f, barPaint)
        canvas.drawLine(cx + radius * 0.16f, cy + radius * 0.16f, cx + radius * 0.36f, cy + radius * 0.16f, barPaint)

        // Subtitle below MAMO
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTypeface
            textSize = radius * 0.135f
            color = stampColor
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(subtitle, cx, cy + radius * 0.32f, subPaint)
    }

    fun drawInkSignature(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, inkColor: Int = "#0A35E8".toColorInt()) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            style = Paint.Style.STROKE
            strokeWidth = (height * 0.075f).coerceAtLeast(1.4f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val sig = Path().apply {
            moveTo(left + width * 0.10f, top + height * 0.65f)
            cubicTo(
                left + width * 0.25f, top + height * 0.10f,
                left + width * 0.38f, top + height * 0.90f,
                left + width * 0.42f, top + height * 0.25f
            )
            cubicTo(
                left + width * 0.45f, top + height * 0.05f,
                left + width * 0.22f, top + height * 0.72f,
                left + width * 0.14f, top + height * 0.85f
            )
            moveTo(left + width * 0.32f, top + height * 0.56f)
            cubicTo(
                left + width * 0.48f, top + height * 0.42f,
                left + width * 0.54f, top + height * 0.68f,
                left + width * 0.63f, top + height * 0.46f
            )
            cubicTo(
                left + width * 0.68f, top + height * 0.62f,
                left + width * 0.78f, top + height * 0.48f,
                left + width * 0.90f, top + height * 0.52f
            )
        }
        canvas.drawPath(sig, paint)
    }

    fun renderLogoBitmap(sizePx: Int): Bitmap {
        val bmp = createBitmap(sizePx, sizePx)
        val c = Canvas(bmp)
        drawMamoHouseLogo(c, 0f, 0f, sizePx.toFloat())
        return bmp
    }

    fun renderStampBitmap(
        sizePx: Int,
        storeName: String,
        subtitle: String,
        address: String,
        cairoTypeface: Typeface
    ): Bitmap {
        val bmp = createBitmap(sizePx, sizePx)
        val c = Canvas(bmp)
        drawCurvedOfficialBlueStamp(
            canvas = c,
            cx = sizePx / 2f,
            cy = sizePx / 2f,
            radius = sizePx * 0.46f,
            storeName = storeName,
            subtitle = subtitle,
            address = address,
            cairoTypeface = cairoTypeface
        )
        return bmp
    }

    private fun drawFivePointStar(canvas: Canvas, cx: Float, cy: Float, outerR: Float, color: Int) {
        val innerR = outerR * 0.42f
        val path = Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians((-90 + i * 36).toDouble())
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        })
    }
}
