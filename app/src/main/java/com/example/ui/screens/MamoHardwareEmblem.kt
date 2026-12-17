package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// رسوميات شعار MAMO HARDWARE المتجهية (الترس ذو 18 سناً، كلمة MAMO، الشريط، النجوم)
// ─────────────────────────────────────────────────────────────────────────────

internal fun DrawScope.drawBlueprintDots(
    stepPx: Float,
    dotRadiusPx: Float,
    dotColor: Color,
    maskedCenterFractionY: Float? = null
) {
    val cols = (size.width / stepPx).toInt() + 2
    val rows = (size.height / stepPx).toInt() + 2
    val centerPt = maskedCenterFractionY?.let { Offset(size.width * 0.5f, size.height * it) }
    val maxDistX = size.width * 0.42f
    val maxDistY = size.height * 0.34f

    for (r in 0..rows) {
        val y = r * stepPx
        for (c in 0..cols) {
            val x = c * stepPx
            val alphaMult = if (centerPt != null) {
                val dx = (x - centerPt.x) / maxDistX
                val dy = (y - centerPt.y) / maxDistY
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                (1f - d).coerceIn(0f, 1f)
            } else {
                1f
            }
            if (alphaMult > 0.02f) {
                drawCircle(
                    color = dotColor.copy(alpha = dotColor.alpha * alphaMult),
                    radius = dotRadiusPx,
                    center = Offset(x, y)
                )
            }
        }
    }
}

private fun buildGearPath(
    teeth: Int = 18,
    ro: Float = 97f,
    ri: Float = 85f,
    tw: Float = 0.085f,
    bw: Float = 0.125f
): Path {
    val step = (2.0 * PI / teeth).toFloat()
    return Path().apply {
        for (i in 0 until teeth) {
            val a = i * step - (PI / 2.0).toFloat()
            fun px(r: Float, ang: Float) = 100f + r * cos(ang)
            fun py(r: Float, ang: Float) = 100f + r * sin(ang)
            if (i == 0) {
                moveTo(px(ri, a - bw), py(ri, a - bw))
            } else {
                lineTo(px(ri, a - bw), py(ri, a - bw))
            }
            lineTo(px(ro, a - tw), py(ro, a - tw))
            lineTo(px(ro, a + tw), py(ro, a + tw))
            lineTo(px(ri, a + bw), py(ri, a + bw))
            val nextA = a + step - bw
            // قوس ناعم بين كل سن وآخر
            val midA = (a + bw + nextA) * 0.5f
            quadraticTo(
                px(ri * 1.003f, midA),
                py(ri * 1.003f, midA),
                px(ri, nextA),
                py(ri, nextA)
            )
        }
        close()
    }
}

private fun buildHexagonPoints(cx: Float, cy: Float, r: Float, rotDeg: Float): List<Offset> =
    (0 until 6).map { k ->
        val rad = ((rotDeg + 60f * k) * PI / 180.0).toFloat()
        Offset(cx + r * cos(rad), cy + r * sin(rad))
    }

private fun buildClosedPolygonPath(points: List<Offset>): Path = Path().apply {
    points.forEachIndexed { idx, pt ->
        if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
    }
    close()
}

private class MamoWordmarkGeometry {
    val pathM1 = Path().apply {
        moveTo(20f, 120f); lineTo(20f, 20f); lineTo(70f, 85f); lineTo(120f, 20f); lineTo(120f, 120f)
    }
    val pathA1 = Path().apply {
        moveTo(150f, 120f); lineTo(205f, 20f); lineTo(260f, 120f)
    }
    val pathA2 = Path().apply {
        moveTo(170f, 88f); lineTo(240f, 88f)
    }
    val pathM2 = Path().apply {
        moveTo(290f, 120f); lineTo(290f, 20f); lineTo(340f, 85f); lineTo(390f, 20f); lineTo(390f, 120f)
    }
    val pathO = buildClosedPolygonPath(buildHexagonPoints(480f, 70f, 56f, 0f))
    val pathOHole = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(480f - 17f, 70f - 17f, 480f + 17f, 70f + 17f))
    }

    private val measure = PathMeasure()

    fun partialPath(source: Path, fraction: Float): Path {
        val f = fraction.coerceIn(0f, 1f)
        if (f <= 0.001f) return Path()
        if (f >= 0.999f) return source
        val dst = Path()
        measure.setPath(source, false)
        measure.getSegment(0f, measure.length * f, dst, true)
        return dst
    }
}

@Composable
internal fun MamoHardwareLogoLockup(
    u: Dp,
    mainColor: Color,
    bgColor: Color,
    accentColor: Color,
    gearRotationDeg: Float,
    embAppearFraction: Float,
    m1Fraction: Float,
    aFraction: Float,
    aAccentColorFraction: Float,
    m2Fraction: Float,
    oFraction: Float,
    oHoleFraction: Float,
    hardwareFraction: Float,
    diamondPopFraction: Float,
    lineGrowFraction: Float,
    showSparkles: Boolean,
    timeSeconds: Float,
    modifier: Modifier = Modifier
) {
    val gearPath = remember { buildGearPath() }
    val hexVerts = remember { buildHexagonPoints(100f, 100f, 46f, -90f) }
    val hexPath = remember(hexVerts) { buildClosedPolygonPath(hexVerts) }
    val innerMPath = remember {
        Path().apply {
            moveTo(73f, 124f); lineTo(73f, 78f); lineTo(100f, 106f); lineTo(127f, 78f); lineTo(127f, 124f)
        }
    }
    val wordGeom = remember { MamoWordmarkGeometry() }
    val aColor = lerp(mainColor, accentColor, aAccentColorFraction.coerceIn(0f, 1f))

    // تثبيت الاتجاه LTR داخل الشعار لضمان دقة الحروف والترس
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier.width(u * 294f),
            contentAlignment = Alignment.TopCenter
        ) {
            if (showSparkles) {
                TwinklingSparklesOverlay(u = u, timeSeconds = timeSeconds)
            }

            // 1) الترس الهندسي + الصامولة السداسية وحرف M بالوسط
            val embScale = 0.2f + 0.8f * embAppearFraction.coerceIn(0f, 1f)
            val embRot = -140f * (1f - embAppearFraction.coerceIn(0f, 1f))
            Canvas(
                modifier = Modifier
                    .size(u * 156f)
                    .graphicsLayer {
                        alpha = embAppearFraction.coerceIn(0f, 1f)
                        scaleX = embScale
                        scaleY = embScale
                        rotationZ = embRot
                    }
            ) {
                val s = size.minDimension / 200f
                scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                    rotate(degrees = gearRotationDeg, pivot = Offset(100f, 100f)) {
                        drawPath(path = gearPath, color = mainColor)
                    }
                    drawCircle(color = bgColor, radius = 80f, center = Offset(100f, 100f))
                    drawCircle(
                        color = mainColor,
                        radius = 76f,
                        center = Offset(100f, 100f),
                        style = Stroke(width = 1.6f)
                    )
                    // حلقة النقاط البرتقالية المتقطعة (dasharray="0.1 7.1")
                    val dashCount = 60
                    for (i in 0 until dashCount) {
                        val rad = (i * (360f / dashCount) * PI / 180.0).toFloat()
                        drawCircle(
                            color = accentColor,
                            radius = 1.7f,
                            center = Offset(100f + 69f * cos(rad), 100f + 69f * sin(rad))
                        )
                    }
                    drawCircle(color = mainColor, radius = 62f, center = Offset(100f, 100f))
                    drawPath(
                        path = hexPath,
                        color = bgColor.copy(alpha = 0.9f),
                        style = Stroke(width = 2.4f, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = innerMPath,
                        color = bgColor,
                        style = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    hexVerts.forEach { v ->
                        drawCircle(color = accentColor, radius = 3.4f, center = v)
                    }
                    listOf(0f, 90f, 180f, 270f).forEach { deg ->
                        val rad = (deg * PI / 180.0).toFloat()
                        val cx = 100f + 79f * cos(rad)
                        val cy = 100f + 79f * sin(rad)
                        rotate(degrees = 45f, pivot = Offset(cx, cy)) {
                            drawRect(
                                color = bgColor,
                                topLeft = Offset(cx - 4.6f, cy - 4.6f),
                                size = Size(9.2f, 9.2f)
                            )
                            drawRect(
                                color = accentColor,
                                topLeft = Offset(cx - 3.6f, cy - 3.6f),
                                size = Size(7.2f, 7.2f)
                            )
                        }
                    }
                }
            }

            // 2) كلمة MAMO المرسومة بالمسار المتجهي (تحت الترس مباشرة)
            Canvas(
                modifier = Modifier
                    .padding(top = u * 158f)
                    .width(u * 262f)
                    .height(u * 66f)
            ) {
                val sx = size.width / 560f
                val sy = size.height / 140f
                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                    val strokeMain = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val strokeHole = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)

                    if (m1Fraction > 0.001f) {
                        drawPath(wordGeom.partialPath(wordGeom.pathM1, m1Fraction), mainColor, style = strokeMain)
                    }
                    if (aFraction > 0.001f) {
                        val legP = (aFraction / 0.72f).coerceIn(0f, 1f)
                        val barP = ((aFraction - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        drawPath(wordGeom.partialPath(wordGeom.pathA1, legP), aColor, style = strokeMain)
                        if (barP > 0.001f) {
                            drawPath(wordGeom.partialPath(wordGeom.pathA2, barP), aColor, style = strokeMain)
                        }
                    }
                    if (m2Fraction > 0.001f) {
                        drawPath(wordGeom.partialPath(wordGeom.pathM2, m2Fraction), mainColor, style = strokeMain)
                    }
                    if (oFraction > 0.001f) {
                        drawPath(wordGeom.partialPath(wordGeom.pathO, oFraction), mainColor, style = strokeMain)
                    }
                    if (oHoleFraction > 0.001f) {
                        drawPath(wordGeom.partialPath(wordGeom.pathOHole, oHoleFraction), mainColor, style = strokeHole)
                    }
                }
            }

            // 3) سطر HARDWARE مع المعيّن البرتقالي والخطين المتدرجين
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(u * 10f),
                modifier = Modifier
                    .padding(top = u * 234f)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(u * 2f)
                        .graphicsLayer {
                            alpha = lineGrowFraction
                            scaleX = lineGrowFraction.coerceAtLeast(0.001f)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                        }
                        .background(
                            Brush.horizontalGradient(listOf(Color.Transparent, accentColor)),
                            RoundedCornerShape(u * 2f)
                        )
                )
                Box(
                    modifier = Modifier
                        .size(u * 6f)
                        .graphicsLayer {
                            rotationZ = 45f
                            scaleX = diamondPopFraction
                            scaleY = diamondPopFraction
                        }
                        .background(accentColor)
                )
                val letterSp = (0.10f + 0.36f * hardwareFraction).em
                Text(
                    text = "HARDWARE",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (u.value * 15f).sp,
                    letterSpacing = letterSp,
                    color = mainColor,
                    maxLines = 1,
                    modifier = Modifier
                        .alpha(hardwareFraction.coerceIn(0f, 1f))
                        .padding(start = letterSp.value.dp * 0.25f)
                )
                Box(
                    modifier = Modifier
                        .size(u * 6f)
                        .graphicsLayer {
                            rotationZ = 45f
                            scaleX = diamondPopFraction
                            scaleY = diamondPopFraction
                        }
                        .background(accentColor)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(u * 2f)
                        .graphicsLayer {
                            alpha = lineGrowFraction
                            scaleX = lineGrowFraction.coerceAtLeast(0.001f)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        }
                        .background(
                            Brush.horizontalGradient(listOf(accentColor, Color.Transparent)),
                            RoundedCornerShape(u * 2f)
                        )
                )
            }
        }
    }
}

@Composable
private fun TwinklingSparklesOverlay(u: Dp, timeSeconds: Float) {
    val stars = remember {
        listOf(
            Triple(Offset(-110f, -24f), MamoGlassColors.OrangeVibrant, 0.0f),
            Triple(Offset(118f, -34f), MamoGlassColors.BlueRoyal, 0.7f),
            Triple(Offset(148f, 54f), MamoGlassColors.OrangeVibrant, 1.4f),
            Triple(Offset(-140f, 70f), MamoGlassColors.BlueRoyal, 2.0f),
            Triple(Offset(54f, -66f), MamoGlassColors.OrangeVibrant, 0.3f)
        )
    }
    val starPath = remember {
        Path().apply {
            moveTo(0f, -10f)
            quadraticTo(0f, 0f, 10f, 0f)
            quadraticTo(0f, 0f, 0f, 10f)
            quadraticTo(0f, 0f, -10f, 0f)
            quadraticTo(0f, 0f, 0f, -10f)
            close()
        }
    }
    stars.forEach { (rel, color, delay) ->
        val local = (timeSeconds - 8.4f - delay).coerceAtLeast(0f)
        val wave = if (timeSeconds >= 8.4f) {
            0.5f - 0.5f * cos(((local % 2.4f) / 2.4f) * 2f * PI.toFloat())
        } else {
            0f
        }
        val sc = 0.3f + 0.7f * wave
        Canvas(
            modifier = Modifier
                .offset(x = u * rel.x, y = u * rel.y)
                .size(u * 16f)
                .graphicsLayer {
                    alpha = wave
                    scaleX = sc
                    scaleY = sc
                    rotationZ = 45f * wave
                }
        ) {
            val s = size.minDimension / 24f
            translate(left = size.width / 2f, top = size.height / 2f) {
                scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                    drawPath(starPath, color)
                }
            }
        }
    }
}
