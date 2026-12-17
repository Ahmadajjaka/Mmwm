package com.example.ui.screens

import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.domain.model.DigitStyle
import com.example.ui.components.SeasonalGreetingPill
import com.example.ui.theme.IbmPlexArabicFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalSeasonalThemeSpec
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// 1) لوحة ألوان MAMO HARDWARE (الأزرق الملكي والبرتقالي الصناعي على ورق أبيض هندسي)
// ─────────────────────────────────────────────────────────────────────────────

object MamoGlassColors {
    val PaperWhite = Color(0xFFFCFCFD)
    val BlueRoyal = Color(0xFF0A35E8)
    val BlueHi = Color(0xFF1D4DFF)
    val BlueLo = Color(0xFF0728B8)
    val OrangeVibrant = Color(0xFFFF6A1A)
    val InkNavy = Color(0xFF12183A)
    val SlateMute = Color(0xFF6B7089)
    val CardWhite = Color(0xFFFFFFFF)
    val CardFieldBg = Color(0xFFF6F8FF)
    val CardBorder = Color(0xFFD5DDF5)
    val BlueTint = Color(0xFFEAF0FF)
    val OrangeTint = Color(0xFFFFF0E8)
}

internal object MamoTimelineMath {
    const val SPLASH_DURATION_MS = 9000
    const val TOTAL_DURATION_MS = 9750

    val OutEase: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val StrokeEase: Easing = CubicBezierEasing(0.5f, 0f, 0.2f, 1f)
    val FloodPopEase: Easing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)
    val FloodExpandEase: Easing = CubicBezierEasing(0.6f, 0f, 0.2f, 1f)
    val SmoothInOutEase: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    fun msSeg(ms: Float, startMs: Float, endMs: Float, easing: Easing = LinearEasing): Float =
        easing.transform(((ms - startMs) / (endMs - startMs)).coerceIn(0f, 1f))

    fun eio(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3f) / 2f
    }

    fun eo(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return 1f - (1f - t).pow(3f)
    }
}

private fun circleRevealShape(centerFractionX: Float, centerFractionY: Float, radiusPx: Float) =
    GenericShape { size, _ ->
        val cx = size.width * centerFractionX
        val cy = size.height * centerFractionY
        addOval(Rect(cx - radiusPx, cy - radiusPx, cx + radiusPx, cy + radiusPx))
    }

// ─────────────────────────────────────────────────────────────────────────────
// 2) شاشة البداية المتحركة (9 ثوانٍ بدون زر تخطي) + صعود بطاقة الدخول المتصلة
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MamoConnectedSplashAndLoginScreen(
    hasAdmin: Boolean,
    users: List<UserEntity>,
    digitStyle: DigitStyle,
    storePhone: String,
    isBusy: Boolean,
    errorMessage: String?,
    startSettled: Boolean = false,
    showLoginCardAtEnd: Boolean = true,
    onIntroFinished: () -> Unit,
    onToggleDigitStyle: () -> Unit,
    onPinLogin: (userId: String, pin: String) -> Unit,
    onBiometricUnlock: () -> Unit,
    onOpenFirstRunSetup: () -> Unit
) {
    val context = LocalContext.current
    val timelineProgress = remember(startSettled) {
        Animatable(if (startSettled) 1f else 0f)
    }
    var introFinishedDispatched by remember(startSettled) { mutableStateOf(startSettled) }
    var sfxPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    fun releaseAudio() {
        runCatching {
            sfxPlayerRef?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        sfxPlayerRef = null
    }

    fun finishIntroOnce() {
        if (introFinishedDispatched) return
        introFinishedDispatched = true
        onIntroFinished()
    }

    DisposableEffect(startSettled) {
        if (!startSettled) {
            runCatching {
                MediaPlayer.create(context, R.raw.intro_sfx)?.let { mp ->
                    mp.setVolume(0.42f, 0.42f)
                    mp.setOnCompletionListener {
                        runCatching { it.release() }
                        if (sfxPlayerRef === it) sfxPlayerRef = null
                    }
                    sfxPlayerRef = mp
                    mp.start()
                }
            }
        }
        onDispose {
            releaseAudio()
        }
    }

    LaunchedEffect(startSettled) {
        if (!startSettled) {
            timelineProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MamoTimelineMath.TOTAL_DURATION_MS,
                    easing = LinearEasing
                )
            )
            finishIntroOnce()
            releaseAudio()
        }
    }

    val p = if (startSettled) 1f else timelineProgress.value.coerceIn(0f, 1f)
    val ms = p * MamoTimelineMath.TOTAL_DURATION_MS
    val tSec = ms / 1000f

    LaunchedEffect(tSec >= 9.0f) {
        if (!startSettled && tSec >= 9.0f) {
            finishIntroOnce()
        }
    }

    // دوران مستمر هادئ للترس (دورة كل 36 ثانية) ونبض النجوم اللامعة بعد ظهورها
    val infinite = rememberInfiniteTransition(label = "mamo_idle_motion")
    val continuousGearDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gear_spin"
    )
    val loaderWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loader_pulse"
    )
    val sparkleClockSec = if (startSettled || tSec >= 9.75f) {
        9.75f + (continuousGearDeg / 360f) * 36f
    } else {
        tSec
    }
    val activeGearDeg = continuousGearDeg

    // معاملات رسم الشعار (4.7s .. 7.4s)
    val m1P = MamoTimelineMath.msSeg(tSec, 4.70f, 5.30f, MamoTimelineMath.StrokeEase)
    val aP = MamoTimelineMath.msSeg(tSec, 5.05f, 5.65f, MamoTimelineMath.StrokeEase)
    val aAccP = MamoTimelineMath.msSeg(tSec, 5.55f, 5.90f, MamoTimelineMath.SmoothInOutEase)
    val m2P = MamoTimelineMath.msSeg(tSec, 5.40f, 6.00f, MamoTimelineMath.StrokeEase)
    val oP = MamoTimelineMath.msSeg(tSec, 5.75f, 6.35f, MamoTimelineMath.StrokeEase)
    val oHoleP = MamoTimelineMath.msSeg(tSec, 6.00f, 6.60f, MamoTimelineMath.StrokeEase)
    val hwP = MamoTimelineMath.msSeg(tSec, 6.05f, 7.05f, MamoTimelineMath.OutEase)
    val dmP = MamoTimelineMath.msSeg(tSec, 6.40f, 6.90f, MamoTimelineMath.OutEase)
    val lnP = MamoTimelineMath.msSeg(tSec, 6.50f, 7.30f, MamoTimelineMath.OutEase)
    val embP = MamoTimelineMath.msSeg(tSec, 6.45f, 7.35f, MamoTimelineMath.OutEase)

    // انتقال البطاقة البيضاء المتصلة أسفل الشعار (9.00s .. 9.75s)
    val loginShift = MamoTimelineMath.msSeg(ms, 9000f, 9750f, MamoTimelineMath.OutEase)
    val pillIn = MamoTimelineMath.msSeg(ms, 9200f, 9700f, MamoTimelineMath.OutEase)
    val bottomIntroFadeOut = 1f - MamoTimelineMath.msSeg(ms, 9000f, 9280f, MamoTimelineMath.SmoothInOutEase)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MamoGlassColors.PaperWhite)
            .testTag("mamo_intro_root")
    ) {
        val density = LocalDensity.current
        val rootMaxHeight = maxHeight
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { rootMaxHeight.toPx() }
        val unitDp = minOf(maxWidth, rootMaxHeight * (360f / 740f)) / 360f
        val uPx = with(density) { unitDp.toPx() }

        // موقع كتلة الشعار قبل وبعد صعود البطاقة (فوق البطاقة البيضاء بسلاسة)
        val logoScaleSettled = 0.72f
        val curLogoScale = 1f - (1f - logoScaleSettled) * loginShift
        val splashLogoTopPx = heightPx * 0.145f
        val settledLogoTopPx = (heightPx * 0.045f).coerceAtLeast(with(density) { 46.dp.toPx() })
        val curLogoTopPx = splashLogoTopPx + (settledLogoTopPx - splashLogoTopPx) * loginShift

        // ── الطبقة 1: الورق الهندسي المنقّط + النص المكتوب + النقطة الكاتبة (0.0s .. 3.5s) ──
        if (tSec < 4.75f && !startSettled) {
            var tagSize by remember { mutableStateOf(IntSize.Zero) }
            val tagCenterY = heightPx * 0.46f
            val tagLeft = (widthPx - tagSize.width.toFloat()) * 0.5f
            val tagWidth = tagSize.width.toFloat().coerceAtLeast(uPx * 220f)

            val dotWriteP = if (tSec < 0.85f) 0f else if (tSec < 2.70f) {
                MamoTimelineMath.eio((tSec - 0.85f) / 1.85f)
            } else 1f
            val tagOpacity = if (tSec < 2.90f) 1f else (1f - (tSec - 2.90f) / 0.40f).coerceIn(0f, 1f)

            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(MamoGlassColors.PaperWhite)
                    drawBlueprintDots(
                        stepPx = uPx * 18f,
                        dotRadiusPx = uPx * 1.1f,
                        dotColor = MamoGlassColors.BlueRoyal.copy(alpha = 0.08f)
                    )
                }

                // السطر الإنجليزي المكتوب من اليسار لليمين
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "EVERY TOOL. EVERY TRADE. ONE STORE.",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (unitDp.value * 10.5f).sp,
                        letterSpacing = 0.09.em,
                        color = MamoGlassColors.BlueRoyal,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = with(density) { (tagCenterY - tagSize.height * 0.5f).toDp() })
                            .onSizeChanged { tagSize = it }
                            .graphicsLayer { alpha = tagOpacity }
                            .drawWithContent {
                                clipRect(
                                    left = 0f,
                                    top = -8f,
                                    right = size.width * dotWriteP,
                                    bottom = size.height + 8f
                                ) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    )
                }

                // النقطة الزرقاء الكاتبة مع التمطيط الحركي
                Canvas(modifier = Modifier.fillMaxSize()) {
                    fun dotAt(ts: Float): Offset {
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.46f
                        return when {
                            ts < 0.35f -> Offset(-20f, tagCenterY)
                            ts < 0.85f -> {
                                val k = MamoTimelineMath.eo((ts - 0.35f) / 0.50f)
                                val x = -20f + (tagLeft - 8f * uPx + 20f) * k
                                val y = tagCenterY - 15f * uPx * (1f - 0.4f * k)
                                Offset(x, y)
                            }
                            ts < 2.70f -> {
                                val pr = MamoTimelineMath.eio((ts - 0.85f) / 1.85f)
                                val x = tagLeft + pr * tagWidth + 8f * uPx
                                val y = tagCenterY - uPx * (13f + 9f * sin(pr * 6.283f * 2.5f))
                                Offset(x, y)
                            }
                            ts < 3.30f -> {
                                val m = MamoTimelineMath.eio((ts - 2.70f) / 0.60f)
                                val sx0 = tagLeft + tagWidth + 8f * uPx
                                val sy0 = tagCenterY - uPx * 13f
                                val x = sx0 + (cx - sx0) * m
                                val y = sy0 + (cy - sy0) * m - sin(m * PI.toFloat()) * 26f * uPx
                                Offset(x, y)
                            }
                            else -> Offset(cx, cy)
                        }
                    }

                    if (tSec in 0.35f..3.35f) {
                        val cur = dotAt(tSec)
                        val prev = dotAt((tSec - 0.016f).coerceAtLeast(0.35f))
                        val dx = cur.x - prev.x
                        val dy = cur.y - prev.y
                        val dist = hypot(dx, dy)
                        val angDeg = if (dist > 0.4f) (atan2(dy, dx) * 180f / PI.toFloat()) else 0f
                        val sx = 1f + min(dist / (3.5f * uPx), 1.1f)
                        val sy = 1f - min(dist / (14f * uPx), 0.3f)
                        val r = uPx * 5.5f
                        rotate(degrees = angDeg, pivot = cur) {
                            scale(scaleX = sx, scaleY = sy, pivot = cur) {
                                drawCircle(color = MamoGlassColors.BlueRoyal, radius = r, center = cur)
                            }
                        }
                    }
                }
            }
        }

        // ── الطبقة 2: الامتلاء الأزرق الملكي والشعار المرسوم بالأبيض والبرتقالي (3.3s .. 8.4s) ──
        val floodRadiusPx = when {
            tSec < 3.30f -> 0f
            tSec < 3.832f -> {
                val f = MamoTimelineMath.FloodPopEase.transform(((tSec - 3.30f) / 0.532f).coerceIn(0f, 1f))
                5f + (uPx * 34f - 5f) * f
            }
            tSec < 4.00f -> uPx * 34f
            tSec < 4.70f -> {
                val f = MamoTimelineMath.FloodExpandEase.transform(((tSec - 4.00f) / 0.70f).coerceIn(0f, 1f))
                uPx * 34f + (heightPx * 1.5f - uPx * 34f) * f
            }
            else -> heightPx * 1.5f
        }

        val whiteRevealRadiusPx = if (startSettled) {
            heightPx * 1.6f
        } else if (tSec < 7.40f) {
            0f
        } else {
            val f = MamoTimelineMath.msSeg(tSec, 7.40f, 8.40f, MamoTimelineMath.OutEase)
            heightPx * 1.6f * f
        }

        if (floodRadiusPx > 1f && whiteRevealRadiusPx < heightPx * 1.45f && !startSettled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(circleRevealShape(0.5f, 0.46f, floodRadiusPx))
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to MamoGlassColors.BlueHi,
                                0.58f to MamoGlassColors.BlueRoyal,
                                1.0f to MamoGlassColors.BlueLo
                            ),
                            center = Offset(widthPx * 0.5f, heightPx * 0.40f),
                            radius = maxOf(widthPx, heightPx) * 0.85f
                        )
                    )
            ) {
                if (tSec >= 4.70f) {
                    MamoHardwareLogoLockup(
                        u = unitDp,
                        mainColor = Color.White,
                        bgColor = MamoGlassColors.BlueRoyal,
                        accentColor = MamoGlassColors.OrangeVibrant,
                        gearRotationDeg = activeGearDeg,
                        embAppearFraction = embP,
                        m1Fraction = m1P,
                        aFraction = aP,
                        aAccentColorFraction = aAccP,
                        m2Fraction = m2P,
                        oFraction = oP,
                        oHoleFraction = oHoleP,
                        hardwareFraction = hwP,
                        diamondPopFraction = dmP,
                        lineGrowFraction = lnP,
                        showSparkles = false,
                        timeSeconds = sparkleClockSec,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                translationY = curLogoTopPx
                            }
                    )
                }
            }
        }

        // ── الطبقة 3: الكشف بالورق الأبيض والشعار النهائي (أزرق + برتقالي) وبطاقة الدخول ──
        if (whiteRevealRadiusPx > 1f || startSettled) {
            val layerModifier = if (startSettled || whiteRevealRadiusPx >= heightPx * 1.45f) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .clip(circleRevealShape(0.5f, 0.34f, whiteRevealRadiusPx))
            }

            Box(modifier = layerModifier) {
                // خلفية الورق الأبيض مع الشبكة المنقّطة المركّزة خلف الشعار
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(MamoGlassColors.PaperWhite)
                    drawBlueprintDots(
                        stepPx = uPx * 18f,
                        dotRadiusPx = uPx * 1.1f,
                        dotColor = MamoGlassColors.BlueRoyal.copy(alpha = 0.085f),
                        maskedCenterFractionY = 0.36f
                    )
                }

                // الشعار النهائي بالأزرق الملكي والبرتقالي (يرتفع بلطف فوق البطاقة عند 9.0s)
                MamoHardwareLogoLockup(
                    u = unitDp,
                    mainColor = MamoGlassColors.BlueRoyal,
                    bgColor = MamoGlassColors.PaperWhite,
                    accentColor = MamoGlassColors.OrangeVibrant,
                    gearRotationDeg = activeGearDeg,
                    embAppearFraction = if (startSettled) 1f else embP,
                    m1Fraction = if (startSettled) 1f else m1P,
                    aFraction = if (startSettled) 1f else aP,
                    aAccentColorFraction = 1f,
                    m2Fraction = if (startSettled) 1f else m2P,
                    oFraction = if (startSettled) 1f else oP,
                    oHoleFraction = if (startSettled) 1f else oHoleP,
                    hardwareFraction = if (startSettled) 1f else hwP,
                    diamondPopFraction = if (startSettled) 1f else dmP,
                    lineGrowFraction = if (startSettled) 1f else lnP,
                    showSparkles = true,
                    timeSeconds = sparkleClockSec,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            translationY = curLogoTopPx
                            scaleX = curLogoScale
                            scaleY = curLogoScale
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        }
                )

                // الشعار النصي السفلي ومؤشر التحميل (8.3s .. 9.25s)
                val finalTagRise = MamoTimelineMath.msSeg(tSec, 8.30f, 8.95f, MamoTimelineMath.OutEase)
                val loaderFade = MamoTimelineMath.msSeg(tSec, 8.70f, 9.00f, MamoTimelineMath.SmoothInOutEase)
                val taglineAlpha = finalTagRise * bottomIntroFadeOut
                if (!startSettled && taglineAlpha > 0.01f) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = unitDp * 48f)
                            .graphicsLayer {
                                alpha = taglineAlpha
                                translationY = (1f - finalTagRise) * uPx * 12f
                            }
                    ) {
                        Text(
                            text = "كل عُدّة.. وكل حرفة.. في مكان واحد",
                            fontFamily = IbmPlexArabicFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (unitDp.value * 15f).sp,
                            color = MamoGlassColors.InkNavy,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("intro_store_title")
                        )
                        Spacer(Modifier.height(unitDp * 5f))
                        Text(
                            text = "EVERY TOOL. EVERY TRADE. ONE STORE.",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = (unitDp.value * 8.5f).sp,
                            letterSpacing = 0.18.em,
                            color = MamoGlassColors.SlateMute,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(unitDp * 16f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(unitDp * 7f),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.graphicsLayer { alpha = loaderFade * bottomIntroFadeOut }
                        ) {
                            listOf(
                                0.0f to MamoGlassColors.BlueRoyal,
                                0.15f to MamoGlassColors.OrangeVibrant,
                                0.30f to MamoGlassColors.BlueRoyal
                            ).forEach { (delaySec, dotColor) ->
                                val phase = ((loaderWave + delaySec) % 1f) * 2f * PI.toFloat()
                                val bounce = 0.5f - 0.5f * cos(phase)
                                Box(
                                    modifier = Modifier
                                        .size(unitDp * 7f)
                                        .graphicsLayer {
                                            translationY = -bounce * uPx * 4f
                                            alpha = 0.4f + 0.6f * bounce
                                        }
                                        .background(dotColor, CircleShape)
                                )
                            }
                        }
                    }
                }

                // بطاقة تسجيل الدخول البيضاء بالأزرق والبرتقالي أسفل الشعار (9.00s+) - تظهر فقط إذا كان الجهاز مرخصاً
                if (showLoginCardAtEnd && (ms >= 8980f || startSettled)) {
                    val cardSlide = if (startSettled) 1f else MamoTimelineMath.msSeg(
                        ms, 9020f, 9750f, MamoTimelineMath.OutEase
                    )
                    MamoLoginCardSheet(
                        timelineMs = if (startSettled) MamoTimelineMath.TOTAL_DURATION_MS.toFloat() else ms,
                        cardSlideFraction = cardSlide,
                        maxCardHeight = rootMaxHeight * 0.64f,
                        hasAdmin = hasAdmin,
                        users = users,
                        storePhone = storePhone,
                        isBusy = isBusy,
                        errorMessage = errorMessage,
                        onPinLogin = onPinLogin,
                        onBiometricUnlock = onBiometricUnlock,
                        onOpenFirstRunSetup = onOpenFirstRunSetup,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                // كبسولة اللغة والأرقام العلوية (تظهر أعلى اليسار مع استقرار البطاقة)
                val activePillAlpha = if (startSettled) 1f else pillIn
                if (activePillAlpha > 0.01f) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MamoGlassColors.CardWhite,
                        border = BorderStroke(1.dp, MamoGlassColors.CardBorder),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                alpha = activePillAlpha
                                translationY = (1f - activePillAlpha) * -10.dp.toPx()
                            }
                            .clickable(enabled = activePillAlpha > 0.3f) { onToggleDigitStyle() }
                            .testTag("glass_login_locale_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "العربية",
                                fontFamily = IbmPlexArabicFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MamoGlassColors.InkNavy
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (digitStyle == DigitStyle.ENGLISH) "123" else "١٢٣",
                                fontFamily = IbmPlexArabicFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = MamoGlassColors.BlueRoyal
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = "تبديل نمط الأرقام",
                                tint = MamoGlassColors.OrangeVibrant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    val seasonalSpec = LocalSeasonalThemeSpec.current
                    if (seasonalSpec.isSeasonalActive) {
                        SeasonalGreetingPill(
                            seasonalSpec = seasonalSpec,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .graphicsLayer { alpha = activePillAlpha }
                        )
                    }
                }
            }
        }
    }
}

/**
 * غلاف متوافق للاختبارات أو الاستدعاءات المستقلة لشاشة البداية (9 ثوانٍ بدون زر تخطي + البطاقة المتصلة).
 */
@Composable
fun MamoGlassSplashScreen(
    onFinished: () -> Unit
) {
    MamoConnectedSplashAndLoginScreen(
        hasAdmin = false,
        users = emptyList(),
        digitStyle = DigitStyle.ENGLISH,
        storePhone = "",
        isBusy = false,
        errorMessage = null,
        startSettled = false,
        onIntroFinished = onFinished,
        onToggleDigitStyle = {},
        onPinLogin = { _, _ -> },
        onBiometricUnlock = {},
        onOpenFirstRunSetup = {}
    )
}

/**
 * غلاف متوافق لشاشة تسجيل الدخول المستقرة (يبدأ مباشرة بالبطاقة البيضاء والأزرق والبرتقالي).
 */
@Composable
fun MamoGlassLoginScreen(
    hasAdmin: Boolean,
    users: List<UserEntity>,
    digitStyle: DigitStyle,
    storePhone: String,
    isBusy: Boolean,
    errorMessage: String?,
    onToggleDigitStyle: () -> Unit,
    onPinLogin: (userId: String, pin: String) -> Unit,
    onBiometricUnlock: () -> Unit,
    onOpenFirstRunSetup: () -> Unit
) {
    MamoConnectedSplashAndLoginScreen(
        hasAdmin = hasAdmin,
        users = users,
        digitStyle = digitStyle,
        storePhone = storePhone,
        isBusy = isBusy,
        errorMessage = errorMessage,
        startSettled = true,
        onIntroFinished = {},
        onToggleDigitStyle = onToggleDigitStyle,
        onPinLogin = onPinLogin,
        onBiometricUnlock = onBiometricUnlock,
        onOpenFirstRunSetup = onOpenFirstRunSetup
    )
}
