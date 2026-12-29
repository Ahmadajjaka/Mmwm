package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.preferences.WinterSnowEffectMode
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Resolves whether the winter snowfall & idle miniature diorama should be active
 * for the given user preference and calendar month.
 */
fun isWinterSnowEffectAllowed(
    mode: WinterSnowEffectMode,
    monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH)
): Boolean = when (mode) {
    WinterSnowEffectMode.OFF -> false
    WinterSnowEffectMode.ALWAYS_ON -> true
    WinterSnowEffectMode.WINTER_AUTO ->
        monthZeroBased == Calendar.DECEMBER ||
            monthZeroBased == Calendar.JANUARY ||
            monthZeroBased == Calendar.FEBRUARY
}

private data class SnowflakeSpec(
    val xFraction: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmpDp: Float,
    val swayPhase: Float,
    val alpha: Float,
    val isCrystal: Boolean
)

private val DefaultSnowflakes: List<SnowflakeSpec> = rememberSeededSnowflakes()

private fun rememberSeededSnowflakes(): List<SnowflakeSpec> {
    val rng = Random(20261229)
    return List(44) { idx ->
        SnowflakeSpec(
            xFraction = rng.nextFloat(),
            yOffset = rng.nextFloat(),
            speed = 0.08f + rng.nextFloat() * 0.14f,
            radiusDp = 1.6f + rng.nextFloat() * 3.1f,
            swayAmpDp = 6f + rng.nextFloat() * 14f,
            swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
            alpha = 0.42f + rng.nextFloat() * 0.50f,
            isCrystal = idx % 7 == 0
        )
    }
}

/**
 * Wraps app content with a non-blocking idle detector and renders the seasonal frosted
 * winter diorama with falling snow and miniature figures playing when left idle
 * (or immediately when [previewTrigger] increments).
 */
@Composable
fun WinterSnowHost(
    mode: WinterSnowEffectMode,
    previewTrigger: Int,
    idleTimeoutMs: Long = 15_000L,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val enabled = remember(mode) { isWinterSnowEffectAllowed(mode) }
    var lastInteractionAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDiorama by remember { mutableStateOf(false) }
    var previewGraceUntil by remember { mutableLongStateOf(0L) }

    LaunchedEffect(previewTrigger) {
        if (previewTrigger > 0) {
            val now = System.currentTimeMillis()
            previewGraceUntil = now + 1_200L
            showDiorama = true
        }
    }

    LaunchedEffect(enabled, lastInteractionAt, previewTrigger) {
        if (!enabled && previewTrigger == 0) {
            showDiorama = false
            return@LaunchedEffect
        }
        if (enabled && !showDiorama) {
            val elapsed = System.currentTimeMillis() - lastInteractionAt
            val remaining = (idleTimeoutMs - elapsed).coerceAtLeast(0L)
            delay(remaining)
            showDiorama = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled) {
                awaitPointerEventScope {
                    while (true) {
                        // Observe touches without consuming so every button/scroll works normally
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val hasPress = event.changes.any { it.pressed }
                        if (hasPress) {
                            val now = System.currentTimeMillis()
                            lastInteractionAt = now
                            if (showDiorama && now >= previewGraceUntil) {
                                showDiorama = false
                            }
                        }
                    }
                }
            }
    ) {
        content()

        AnimatedVisibility(
            visible = showDiorama,
            enter = fadeIn(animationSpec = tween(durationMillis = 900)),
            exit = fadeOut(animationSpec = tween(durationMillis = 360)),
            modifier = Modifier.fillMaxSize()
        ) {
            WinterSnowDioramaOverlay(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("winter_snow_diorama_overlay")
            )
        }
    }
}

/**
 * Pure Jetpack Compose Canvas overlay featuring creeping corner frost, gentle falling
 * snowflakes, a layered snowbank with a frozen pond, and animated miniature winter scenes
 * (snowball fight, ice skater, snowman builder, snow-capped pine trees).
 */
@Composable
fun WinterSnowDioramaOverlay(
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val transition = rememberInfiniteTransition(label = "winter_diorama_motion")
    val snowPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_fall_phase"
    )
    val playPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "winter_play_phase"
    )

    val frostEdgeColor = if (isDark) Color(0xFFBDE3FF).copy(alpha = 0.24f) else Color(0xFF9ACFFF).copy(alpha = 0.34f)
    val snowHighlight = if (isDark) Color(0xFFEAF6FF) else Color(0xFFFFFFFF)
    val snowShadow = if (isDark) Color(0xFF8AB8DF) else Color(0xFFCAE4FA)
    val snowMid = if (isDark) Color(0xFFC5E3FA) else Color(0xFFE6F3FF)
    val pondColor = if (isDark) Color(0xFF5FA8DC) else Color(0xFF9AD0F5)
    val figureDark = if (isDark) Color(0xFF1A2942) else Color(0xFF203556)
    val scarfRed = Color(0xFFE4504E)
    val beanieTeal = Color(0xFF1F9D8F)
    val beanieGold = Color(0xFFF2A93B)
    val treeDark = if (isDark) Color(0xFF2A596E) else Color(0xFF2B6763)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawFrostCorners(frostEdgeColor, snowHighlight)
            drawSnowflakes(snowPhase, snowHighlight, isDark)
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val w = size.width
                val h = size.height
                val baseY = h * 0.72f

                // Soft ice-mist halo rising behind the diorama
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, frostEdgeColor.copy(alpha = 0.38f), snowShadow.copy(alpha = 0.55f)),
                        startY = 0f,
                        endY = h
                    )
                )

                // Background pine trees framing both sides
                drawSnowPine(x = w * 0.08f, baseY = baseY + 6.dp.toPx(), height = 46.dp.toPx(), treeDark, snowHighlight)
                drawSnowPine(x = w * 0.14f, baseY = baseY + 10.dp.toPx(), height = 34.dp.toPx(), treeDark, snowHighlight)
                drawSnowPine(x = w * 0.87f, baseY = baseY + 8.dp.toPx(), height = 36.dp.toPx(), treeDark, snowHighlight)
                drawSnowPine(x = w * 0.93f, baseY = baseY + 5.dp.toPx(), height = 48.dp.toPx(), treeDark, snowHighlight)

                // Back snow hill ridge
                val backHill = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, baseY + 6.dp.toPx())
                    cubicTo(w * 0.20f, baseY - 14.dp.toPx(), w * 0.36f, baseY + 10.dp.toPx(), w * 0.54f, baseY - 4.dp.toPx())
                    cubicTo(w * 0.72f, baseY - 16.dp.toPx(), w * 0.88f, baseY + 6.dp.toPx(), w, baseY - 8.dp.toPx())
                    lineTo(w, h)
                    close()
                }
                drawPath(backHill, color = snowMid)

                // Front fluffy snowbank
                val frontHill = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, baseY + 16.dp.toPx())
                    cubicTo(w * 0.25f, baseY + 2.dp.toPx(), w * 0.50f, baseY + 20.dp.toPx(), w * 0.75f, baseY + 6.dp.toPx())
                    cubicTo(w * 0.90f, baseY + 0.dp.toPx(), w * 0.96f, baseY + 12.dp.toPx(), w, baseY + 8.dp.toPx())
                    lineTo(w, h)
                    close()
                }
                drawPath(frontHill, color = snowHighlight)

                // Frozen pond oval in center for the ice skater
                val pondW = (w * 0.26f).coerceIn(72.dp.toPx(), 150.dp.toPx())
                val pondH = 18.dp.toPx()
                val pondLeft = w * 0.50f - pondW / 2f
                val pondTop = baseY + 10.dp.toPx()
                drawOval(
                    color = pondColor,
                    topLeft = Offset(pondLeft, pondTop),
                    size = Size(pondW, pondH)
                )
                drawOval(
                    color = snowHighlight.copy(alpha = 0.75f),
                    topLeft = Offset(pondLeft, pondTop),
                    size = Size(pondW, pondH),
                    style = Stroke(width = 1.6.dp.toPx())
                )
                // Diagonal ice reflection gleam
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(pondLeft + pondW * 0.24f, pondTop + pondH * 0.68f),
                    end = Offset(pondLeft + pondW * 0.44f, pondTop + pondH * 0.28f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // 1) Snowball fight pair on the left side
                drawSnowballFight(
                    leftX = w * 0.22f,
                    rightX = w * 0.34f,
                    groundY = baseY + 14.dp.toPx(),
                    phase = playPhase,
                    figureColor = figureDark,
                    scarfA = scarfRed,
                    scarfB = beanieGold,
                    beanieA = beanieTeal,
                    beanieB = scarfRed,
                    snowColor = snowHighlight
                )

                // 2) Graceful ice skater gliding across the frozen pond
                drawIceSkater(
                    pondCenterX = w * 0.50f,
                    pondSpanX = pondW * 0.34f,
                    skateY = pondTop + pondH * 0.45f,
                    phase = playPhase,
                    figureColor = figureDark,
                    beanieColor = beanieGold,
                    scarfColor = scarfRed,
                    iceSparkColor = snowHighlight
                )

                // 3) Snowman & happy builder waving on the right side
                drawSnowmanScene(
                    snowmanX = w * 0.70f,
                    builderX = w * 0.79f,
                    groundY = baseY + 13.dp.toPx(),
                    phase = playPhase,
                    snowColor = snowHighlight,
                    snowShade = snowShadow,
                    figureColor = figureDark,
                    scarfColor = scarfRed,
                    beanieColor = beanieTeal
                )

                // Crisp icy border shimmer along bottom edge
                drawLine(
                    color = snowShadow,
                    start = Offset(0f, h - 1.dp.toPx()),
                    end = Offset(w, h - 1.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            }

            // Quiet hint badge resting neatly just above the snowbank
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.86f),
                border = BorderStroke(1.dp, snowShadow.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AcUnit,
                        contentDescription = null,
                        tint = Color(0xFF3E95E5),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "أجواء شتوية • المس الشاشة للمتابعة",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFrostCorners(
    frostEdgeColor: Color,
    highlightColor: Color
) {
    val cornerRadius = size.minDimension * 0.42f
    val centers = listOf(
        Offset(0f, 0f),
        Offset(size.width, 0f)
    )
    centers.forEach { center ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(frostEdgeColor, Color.Transparent),
                center = center,
                radius = cornerRadius
            ),
            radius = cornerRadius,
            center = center
        )
    }

    // Delicate crystalline frost fronds at top corners
    val crystalLen = 28.dp.toPx()
    drawFrostFrond(Offset(14.dp.toPx(), 14.dp.toPx()), 40f, crystalLen, highlightColor.copy(alpha = 0.55f))
    drawFrostFrond(Offset(size.width - 14.dp.toPx(), 14.dp.toPx()), 140f, crystalLen, highlightColor.copy(alpha = 0.55f))
}

private fun DrawScope.drawFrostFrond(
    origin: Offset,
    angleDeg: Float,
    length: Float,
    color: Color
) {
    val rad = angleDeg * PI.toFloat() / 180f
    val tip = Offset(origin.x + cos(rad) * length, origin.y + sin(rad) * length)
    drawLine(color = color, start = origin, end = tip, strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
    val mid = Offset((origin.x + tip.x) * 0.55f, (origin.y + tip.y) * 0.55f)
    listOf(-38f, 38f).forEach { branchOffset ->
        val bRad = (angleDeg + branchOffset) * PI.toFloat() / 180f
        val bEnd = Offset(mid.x + cos(bRad) * length * 0.42f, mid.y + sin(bRad) * length * 0.42f)
        drawLine(color = color, start = mid, end = bEnd, strokeWidth = 1.1.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawSnowflakes(
    snowPhase: Float,
    snowColor: Color,
    isDark: Boolean
) {
    val w = size.width
    val h = size.height
    DefaultSnowflakes.forEach { flake ->
        val rawY = (flake.yOffset + snowPhase * (1f + flake.speed * 4f)) % 1.0f
        val y = rawY * h
        val sway = sin((rawY * 2f * PI.toFloat() * 1.4f) + flake.swayPhase) * flake.swayAmpDp.dp.toPx()
        val x = (flake.xFraction * w + sway + w) % w
        val r = flake.radiusDp.dp.toPx()
        val alpha = if (isDark) flake.alpha else (flake.alpha * 0.85f)
        if (flake.isCrystal) {
            for (k in 0 until 3) {
                val a = k * (PI.toFloat() / 3f) + snowPhase * PI.toFloat()
                val dx = cos(a) * r * 1.35f
                val dy = sin(a) * r * 1.35f
                drawLine(
                    color = snowColor.copy(alpha = alpha),
                    start = Offset(x - dx, y - dy),
                    end = Offset(x + dx, y + dy),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        } else {
            drawCircle(
                color = snowColor.copy(alpha = alpha),
                radius = r,
                center = Offset(x, y)
            )
        }
    }
}

private fun DrawScope.drawSnowPine(
    x: Float,
    baseY: Float,
    height: Float,
    treeColor: Color,
    snowColor: Color
) {
    // Trunk
    drawRect(
        color = Color(0xFF5D4037),
        topLeft = Offset(x - 2.dp.toPx(), baseY - 7.dp.toPx()),
        size = Size(4.dp.toPx(), 8.dp.toPx())
    )
    // Two cozy pine tiers with snow caps
    val tier1 = Path().apply {
        moveTo(x, baseY - height * 0.72f)
        lineTo(x - height * 0.34f, baseY - 6.dp.toPx())
        lineTo(x + height * 0.34f, baseY - 6.dp.toPx())
        close()
    }
    drawPath(tier1, color = treeColor)
    val tier2 = Path().apply {
        moveTo(x, baseY - height)
        lineTo(x - height * 0.25f, baseY - height * 0.42f)
        lineTo(x + height * 0.25f, baseY - height * 0.42f)
        close()
    }
    drawPath(tier2, color = treeColor)
    val snowCap = Path().apply {
        moveTo(x, baseY - height)
        lineTo(x - height * 0.14f, baseY - height * 0.72f)
        lineTo(x + height * 0.14f, baseY - height * 0.72f)
        close()
    }
    drawPath(snowCap, color = snowColor)
}

private fun DrawScope.drawMiniPerson(
    x: Float,
    groundY: Float,
    facingRight: Boolean,
    leanPx: Float,
    armRaise: Float,
    stride: Float,
    bodyColor: Color,
    beanieColor: Color,
    scarfColor: Color,
    scarfWave: Float
) {
    val dir = if (facingRight) 1f else -1f
    val headR = 4.2.dp.toPx()
    val hipY = groundY - 8.dp.toPx()
    val shoulderY = groundY - 19.dp.toPx()
    val headCenter = Offset(x + leanPx, shoulderY - headR - 1.dp.toPx())
    val strokeW = 2.6.dp.toPx()

    // Legs
    drawLine(bodyColor, Offset(x, hipY), Offset(x - 3.dp.toPx() - stride, groundY), strokeW, StrokeCap.Round)
    drawLine(bodyColor, Offset(x, hipY), Offset(x + 3.dp.toPx() + stride, groundY), strokeW, StrokeCap.Round)
    // Coat torso
    drawRoundRect(
        color = bodyColor,
        topLeft = Offset(x - 4.5.dp.toPx() + leanPx * 0.4f, shoulderY),
        size = Size(9.dp.toPx(), 12.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    // Scarf fluttering behind
    drawLine(
        color = scarfColor,
        start = Offset(headCenter.x, shoulderY + 1.dp.toPx()),
        end = Offset(headCenter.x - dir * 9.dp.toPx(), shoulderY + 3.dp.toPx() + scarfWave),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Throwing / waving arm
    val armEnd = Offset(
        x + leanPx * 0.6f + dir * (9.dp.toPx() - armRaise * 2.dp.toPx()),
        shoulderY + 5.dp.toPx() - armRaise * 9.dp.toPx()
    )
    drawLine(bodyColor, Offset(x + leanPx * 0.4f, shoulderY + 3.dp.toPx()), armEnd, 2.2.dp.toPx(), StrokeCap.Round)
    // Head & cozy beanie hat
    drawCircle(color = Color(0xFFFFDFC4), radius = headR, center = headCenter)
    drawArc(
        color = beanieColor,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(headCenter.x - headR * 1.05f, headCenter.y - headR * 1.15f),
        size = Size(headR * 2.1f, headR * 1.85f)
    )
    drawCircle(
        color = Color.White,
        radius = 1.6.dp.toPx(),
        center = Offset(headCenter.x, headCenter.y - headR * 1.15f)
    )
}

private fun DrawScope.drawSnowballFight(
    leftX: Float,
    rightX: Float,
    groundY: Float,
    phase: Float,
    figureColor: Color,
    scarfA: Color,
    scarfB: Color,
    beanieA: Color,
    beanieB: Color,
    snowColor: Color
) {
    // 0..0.5 left throws to right, 0.5..1 right throws to left
    val leftThrows = phase < 0.5f
    val t = if (leftThrows) phase * 2f else (phase - 0.5f) * 2f
    val wave = sin(phase * 4f * PI.toFloat()) * 2.2.dp.toPx()

    val leftArm = if (leftThrows && t < 0.25f) 1f else if (!leftThrows && t > 0.78f) 0.5f else 0.15f
    val rightArm = if (!leftThrows && t < 0.25f) 1f else if (leftThrows && t > 0.78f) 0.5f else 0.15f

    drawMiniPerson(
        x = leftX,
        groundY = groundY,
        facingRight = true,
        leanPx = if (leftThrows) sin(t * PI.toFloat()) * 2.dp.toPx() else -1.dp.toPx(),
        armRaise = leftArm,
        stride = 0f,
        bodyColor = figureColor,
        beanieColor = beanieA,
        scarfColor = scarfA,
        scarfWave = wave
    )
    drawMiniPerson(
        x = rightX,
        groundY = groundY,
        facingRight = false,
        leanPx = if (!leftThrows) -sin(t * PI.toFloat()) * 2.dp.toPx() else 1.dp.toPx(),
        armRaise = rightArm,
        stride = 0f,
        bodyColor = figureColor,
        beanieColor = beanieB,
        scarfColor = scarfB,
        scarfWave = -wave
    )

    // Arcing snowball in flight
    val startX = if (leftThrows) leftX + 7.dp.toPx() else rightX - 7.dp.toPx()
    val endX = if (leftThrows) rightX - 4.dp.toPx() else leftX + 4.dp.toPx()
    val flightProgress = ((t - 0.12f) / 0.72f).coerceIn(0f, 1f)
    if (t in 0.12f..0.84f) {
        val bx = startX + (endX - startX) * flightProgress
        val arcHeight = 20.dp.toPx() * sin(flightProgress * PI.toFloat())
        val by = groundY - 22.dp.toPx() - arcHeight
        drawCircle(color = snowColor, radius = 3.dp.toPx(), center = Offset(bx, by))
    } else if (t > 0.84f) {
        // Tiny puff burst on impact
        val burstProgress = (t - 0.84f) / 0.16f
        val puffX = endX
        val puffY = groundY - 21.dp.toPx()
        val burstR = 4.dp.toPx() + burstProgress * 7.dp.toPx()
        val puffAlpha = (1f - burstProgress).coerceIn(0f, 1f)
        for (a in 0 until 5) {
            val ang = a * (2f * PI.toFloat() / 5f)
            drawCircle(
                color = snowColor.copy(alpha = puffAlpha),
                radius = 2.dp.toPx(),
                center = Offset(puffX + cos(ang) * burstR, puffY + sin(ang) * burstR)
            )
        }
    }
}

private fun DrawScope.drawIceSkater(
    pondCenterX: Float,
    pondSpanX: Float,
    skateY: Float,
    phase: Float,
    figureColor: Color,
    beanieColor: Color,
    scarfColor: Color,
    iceSparkColor: Color
) {
    val sway = sin(phase * 2f * PI.toFloat())
    val movingRight = cos(phase * 2f * PI.toFloat()) >= 0f
    val x = pondCenterX + sway * pondSpanX
    val bobY = skateY - kotlin.math.abs(sin(phase * 4f * PI.toFloat())) * 1.8.dp.toPx()
    val stride = sin(phase * 4f * PI.toFloat()) * 2.5.dp.toPx()
    val wave = sin(phase * 6f * PI.toFloat()) * 2.dp.toPx()

    drawMiniPerson(
        x = x,
        groundY = bobY,
        facingRight = movingRight,
        leanPx = if (movingRight) 2.5.dp.toPx() else -2.5.dp.toPx(),
        armRaise = 0.55f,
        stride = stride,
        bodyColor = figureColor,
        beanieColor = beanieColor,
        scarfColor = scarfColor,
        scarfWave = wave
    )

    // Sparkling ice spray behind the skates
    val dir = if (movingRight) -1f else 1f
    for (i in 1..3) {
        drawCircle(
            color = iceSparkColor.copy(alpha = (0.7f - i * 0.18f).coerceAtLeast(0.15f)),
            radius = (1.8f - i * 0.35f).dp.toPx(),
            center = Offset(x + dir * (4 + i * 4).dp.toPx(), bobY - (i * 1.5f).dp.toPx())
        )
    }
}

private fun DrawScope.drawSnowmanScene(
    snowmanX: Float,
    builderX: Float,
    groundY: Float,
    phase: Float,
    snowColor: Color,
    snowShade: Color,
    figureColor: Color,
    scarfColor: Color,
    beanieColor: Color
) {
    val bottomR = 9.dp.toPx()
    val midR = 6.8.dp.toPx()
    val headR = 4.8.dp.toPx()
    val bottomY = groundY - bottomR + 1.dp.toPx()
    val midY = bottomY - bottomR - midR + 2.5.dp.toPx()
    val headY = midY - midR - headR + 2.dp.toPx()

    // Snowman body balls with subtle cool outline
    listOf(bottomY to bottomR, midY to midR, headY to headR).forEach { (cy, r) ->
        drawCircle(color = snowColor, radius = r, center = Offset(snowmanX, cy))
        drawCircle(
            color = snowShade.copy(alpha = 0.7f),
            radius = r,
            center = Offset(snowmanX, cy),
            style = Stroke(width = 1.dp.toPx())
        )
    }
    // Coal eyes & buttons
    drawCircle(figureColor, 0.9.dp.toPx(), Offset(snowmanX - 1.5.dp.toPx(), headY - 1.dp.toPx()))
    drawCircle(figureColor, 0.9.dp.toPx(), Offset(snowmanX + 1.5.dp.toPx(), headY - 1.dp.toPx()))
    drawCircle(figureColor, 1.dp.toPx(), Offset(snowmanX, midY - 1.5.dp.toPx()))
    drawCircle(figureColor, 1.dp.toPx(), Offset(snowmanX, midY + 2.dp.toPx()))
    // Carrot nose
    val nose = Path().apply {
        moveTo(snowmanX + 0.5.dp.toPx(), headY + 0.5.dp.toPx())
        lineTo(snowmanX + 5.2.dp.toPx(), headY + 1.4.dp.toPx())
        lineTo(snowmanX + 0.5.dp.toPx(), headY + 2.2.dp.toPx())
        close()
    }
    drawPath(nose, color = Color(0xFFFF7A21))
    // Snowman scarf fluttering gently
    val scarfWave = sin(phase * 4f * PI.toFloat()) * 1.8.dp.toPx()
    drawLine(
        color = scarfColor,
        start = Offset(snowmanX - headR * 0.8f, headY + headR - 0.5.dp.toPx()),
        end = Offset(snowmanX + headR * 0.8f, headY + headR - 0.5.dp.toPx()),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = scarfColor,
        start = Offset(snowmanX + headR * 0.6f, headY + headR),
        end = Offset(snowmanX + headR * 1.5f, headY + headR + 4.dp.toPx() + scarfWave),
        strokeWidth = 2.2.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Snowman stick arms
    drawLine(Color(0xFF5D4037), Offset(snowmanX - midR, midY), Offset(snowmanX - midR - 6.dp.toPx(), midY - 4.dp.toPx()), 1.4.dp.toPx(), StrokeCap.Round)
    drawLine(Color(0xFF5D4037), Offset(snowmanX + midR, midY), Offset(snowmanX + midR + 6.dp.toPx(), midY - 4.dp.toPx()), 1.4.dp.toPx(), StrokeCap.Round)

    // Happy builder next to the snowman waving their arm!
    val waveRaise = 0.5f + 0.45f * sin(phase * 4f * PI.toFloat())
    drawMiniPerson(
        x = builderX,
        groundY = groundY,
        facingRight = false,
        leanPx = -0.8.dp.toPx(),
        armRaise = waveRaise,
        stride = 0f,
        bodyColor = figureColor,
        beanieColor = beanieColor,
        scarfColor = Color(0xFFF2A93B),
        scarfWave = -scarfWave
    )
}
