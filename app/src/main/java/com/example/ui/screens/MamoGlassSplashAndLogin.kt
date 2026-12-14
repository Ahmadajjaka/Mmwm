package com.example.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.domain.model.DigitStyle
import com.example.domain.model.UserRole
import com.example.ui.components.BiometricAuthHelper
import com.example.ui.components.SeasonalGreetingPill
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.LocalSeasonalThemeSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────────────────────
// 1) الألوان والمنحنيات لهوية متجر خردوات المامو (ذهبي معدني + خلفية ورشة داكنة دافئة)
// ─────────────────────────────────────────────────────────────────────────────

object MamoGlassColors {
    val Orange = Color(0xFFD99B4E)
    val OrangeDark = Color(0xFFC28236)
    val GoldSoft = Color(0xFFF5E6C8)
    val GoldGlow = Color(0xFFF7CA74)
    val Navy = Color(0xFF1A140F)
    val CanvasDaylight = Color(0xFF14110E)
    val FieldSurface = Color(0xFF1D1712)
    val Ink = Color(0xFFF5E6C8)
    val Border = Color(0xFF8C693C)
    val Hint = Color(0xFFB8A894)
}

private object MamoEase {
    val OutCubic: Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
    val OutBack: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val InOutSine: Easing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
}

private fun seg(p: Float, a: Float, b: Float, easing: Easing = LinearEasing): Float =
    easing.transform(((p - a) / (b - a)).coerceIn(0f, 1f))

private fun Color.a(alpha: Float) = copy(alpha = alpha.coerceIn(0f, 1f))

private data class MetallicParticle(
    val startAngleRad: Float,
    val startRadiusFraction: Float,
    val swirlTurns: Float,
    val targetOffsetRatioX: Float,
    val targetOffsetRatioY: Float,
    val sizeDp: Float,
    val isSteelTone: Boolean,
    val delayFraction: Float,
    val durationFraction: Float
)

/** شعار الترس المتحرك المصغّر */
@Composable
fun GearMark(
    assemble: Float,
    ring: Float,
    letter: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val w = size.width
        val c = center
        val teeth = 8
        val toothW = w * 0.15f
        val toothH = w * 0.17f
        val teethRadius = w * 0.40f

        for (i in 0 until teeth) {
            val p = ((assemble - i * 0.05f) / 0.65f).coerceIn(0f, 1f)
            if (p == 0f) continue
            val e = MamoEase.OutBack.transform(p)
            val dist = (1f - e) * w * 1.2f
            val spinDeg = (1f - e) * (if (i % 2 == 0) 1.6f else -1.6f) * (180f / PI.toFloat())

            rotate(degrees = i * (360f / teeth) + spinDeg, pivot = c) {
                drawRoundRect(
                    color = color.a(p),
                    topLeft = Offset(c.x - toothW / 2, c.y - (teethRadius + dist) - toothH / 2),
                    size = Size(toothW, toothH),
                    cornerRadius = CornerRadius(toothW * 0.28f)
                )
            }
        }

        if (ring > 0f) {
            val r = w * 0.24f
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * ring,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = w * 0.12f, cap = StrokeCap.Round)
            )
        }

        if (letter > 0f) {
            val layout = measurer.measure(
                text = "م",
                style = TextStyle(
                    color = color.a(letter),
                    fontSize = (w * 0.26f).toSp(),
                    fontWeight = FontWeight.Black
                )
            )
            val s = 0.6f + 0.4f * MamoEase.OutBack.transform(letter.coerceIn(0f, 1f))
            scale(scale = s, pivot = c) {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2) شاشة السبلاتش الأصلية بالهوية الداكنة الذهبية (متطابقة مع شاشة تسجيل الدخول)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MamoGlassSplashScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val progress = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    var finishedDispatched by remember { mutableStateOf(false) }
    var sfxPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    val particles = remember {
        val rnd = Random(2026)
        List(44) { idx ->
            MetallicParticle(
                startAngleRad = rnd.nextFloat() * (2f * PI.toFloat()),
                startRadiusFraction = 0.55f + rnd.nextFloat() * 0.48f,
                swirlTurns = 0.55f + rnd.nextFloat() * 0.85f,
                targetOffsetRatioX = (rnd.nextFloat() - 0.5f) * 0.58f,
                targetOffsetRatioY = (rnd.nextFloat() - 0.5f) * 0.58f,
                sizeDp = 2.5f + rnd.nextFloat() * 4.5f,
                isSteelTone = idx % 3 == 0,
                delayFraction = (idx % 12) * 0.018f,
                durationFraction = 0.34f + rnd.nextFloat() * 0.14f
            )
        }
    }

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
        if (finishedDispatched) return
        finishedDispatched = true
        releaseAudio()
        onFinished()
    }

    DisposableEffect(Unit) {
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
        onDispose {
            releaseAudio()
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 6800, easing = LinearEasing))
        if (!skipped) {
            finishIntroOnce()
        }
    }

    val p = progress.value
    val exitAlpha = 1f - seg(p, 0.92f, 1.0f, MamoEase.OutCubic)
    val bgAlpha = 0.20f + 0.24f * seg(p, 0.0f, 0.42f, MamoEase.OutCubic)
    val bgScale = 1.10f - 0.09f * seg(p, 0.0f, 0.90f, MamoEase.OutCubic)

    val emblemReveal = seg(p, 0.08f, 0.40f, MamoEase.OutBack)
    val emblemTwist = (1f - seg(p, 0.08f, 0.42f, MamoEase.OutCubic)) * -20f
    val emblemFloatY = kotlin.math.sin((p - 0.35f).coerceAtLeast(0f) * PI.toFloat() * 4.5f) * 4f
    val shockwave = seg(p, 0.20f, 0.46f, MamoEase.OutCubic)

    val ringSweep = seg(p, 0.12f, 0.52f, MamoEase.OutCubic)
    val outerDialReveal = seg(p, 0.18f, 0.56f, MamoEase.OutCubic)

    val titleReveal = seg(p, 0.19f, 0.25f, MamoEase.OutCubic)
    val titleTypeProgress = seg(p, 0.20f, 0.52f, LinearEasing)
    val titleScaleReveal = seg(p, 0.20f, 0.54f, MamoEase.OutBack)
    val dividerReveal = seg(p, 0.44f, 0.68f, MamoEase.OutCubic)
    val badgeReveal = seg(p, 0.50f, 0.72f, MamoEase.OutBack)
    val taglineReveal = seg(p, 0.58f, 0.78f, MamoEase.OutCubic)

    val sheenOne = seg(p, 0.36f, 0.60f, MamoEase.InOutSine)
    val sheenTwo = seg(p, 0.72f, 0.92f, MamoEase.InOutSine)
    val titleShimmer = seg(p, 0.48f, 0.90f, MamoEase.InOutSine)
    val glowPulse = 0.55f + 0.45f * kotlin.math.sin(p * PI.toFloat() * 4f).coerceIn(0f, 1f)
    val skipVisibleAlpha = 0.92f * exitAlpha

    val darkGoldBackdrop = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0xFF1D150E),
            0.38f to MamoGlassColors.CanvasDaylight,
            0.76f to Color(0xFF1A130D),
            1.0f to MamoGlassColors.CanvasDaylight
        )
    )

    val shimmerCenter = (-0.25f + titleShimmer * 1.5f).coerceIn(0.02f, 0.98f)
    val titleMetallicBrush = Brush.horizontalGradient(
        colorStops = arrayOf(
            0.0f to MamoGlassColors.Orange,
            (shimmerCenter - 0.18f).coerceIn(0.01f, 0.96f) to MamoGlassColors.GoldSoft,
            shimmerCenter to Color(0xFFFFFAEB),
            (shimmerCenter + 0.18f).coerceIn(0.04f, 0.99f) to MamoGlassColors.GoldGlow,
            1.0f to MamoGlassColors.OrangeDark
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(darkGoldBackdrop)
            .graphicsLayer { alpha = exitAlpha }
            .testTag("mamo_intro_root")
    ) {
        // خلفية الورشة الدافئة مع حركة تقريب سينمائية هادئة
        Image(
            painter = painterResource(id = R.drawable.bg_intro_store_clean),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = bgAlpha,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = bgScale
                    scaleY = bgScale
                }
        )

        // إضاءة دائرية ذهبية من مصباح الورشة العلوي + تظليل الحواف
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to MamoGlassColors.GoldGlow.a(0.16f + 0.08f * glowPulse),
                            0.42f to MamoGlassColors.Orange.a(0.10f),
                            0.72f to MamoGlassColors.CanvasDaylight.a(0.76f),
                            1.0f to MamoGlassColors.CanvasDaylight.a(0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // الشريط العلوي: زر التخطي
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        if (!skipped) {
                            skipped = true
                            finishIntroOnce()
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xCC1B1612),
                    border = BorderStroke(1.dp, MamoGlassColors.GoldGlow.a(0.72f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .graphicsLayer { alpha = skipVisibleAlpha.coerceAtLeast(0.15f) }
                        .testTag("splash_skip_btn")
                ) {
                    Text(
                        text = "تخطي",
                        fontFamily = CairoFontFamily,
                        color = MamoGlassColors.GoldSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                    )
                }
            }

            // الوسط: الشعار المعدني المدمج بحلقات الموشن + عنوان المتجر المتوهج
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // حاوية الأيقونة المتمركزة بدقة مع الجزيئات والحلقات الميكانيكية
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(238.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = center
                        val maxR = size.minDimension / 2f

                        // هالة إضاءة ذهبية نابضة خلف الأيقونة
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to MamoGlassColors.GoldGlow.a(0.32f * glowPulse),
                                    0.55f to MamoGlassColors.Orange.a(0.14f),
                                    1.0f to Color.Transparent
                                ),
                                center = c,
                                radius = maxR
                            ),
                            radius = maxR,
                            center = c
                        )

                        // موجة ارتداد ضوئية عند تثبيت الأيقونة
                        if (shockwave in 0.01f..0.99f) {
                            val waveR = maxR * (0.44f + 0.54f * shockwave)
                            val waveAlpha = (1f - shockwave) * 0.65f
                            drawCircle(
                                color = MamoGlassColors.GoldGlow.a(waveAlpha),
                                radius = waveR,
                                center = c,
                                style = Stroke(width = (3.5f * (1f - shockwave) + 0.8f).dp.toPx())
                            )
                        }

                        // جزيئات الشرر المعدني المتجمعة ثم الصاعدة بهدوء
                        particles.forEachIndexed { idx, pt ->
                            val localP = ((p - pt.delayFraction) / pt.durationFraction).coerceIn(0f, 1f)
                            if (localP <= 0f) return@forEachIndexed
                            val eased = MamoEase.OutCubic.transform(localP)
                            val angle = pt.startAngleRad + eased * pt.swirlTurns * 2f * PI.toFloat()
                            val startR = pt.startRadiusFraction * maxR * 1.45f
                            val endX = pt.targetOffsetRatioX * (maxR * 1.25f)
                            val endY = pt.targetOffsetRatioY * (maxR * 1.25f) - (p * 18.dp.toPx() * ((idx % 3) + 1) * 0.25f)
                            val curX = (cos(angle) * startR) * (1f - eased) + endX * eased
                            val curY = (sin(angle) * startR) * (1f - eased) + endY * eased
                            val fadeOut = 1f - seg(p, 0.76f, 0.98f, MamoEase.OutCubic)
                            val alpha = (0.35f + 0.65f * kotlin.math.sin(localP * PI.toFloat())) * fadeOut
                            val tone = if (pt.isSteelTone) Color(0xFFE0D7CA) else MamoGlassColors.GoldGlow
                            drawCircle(
                                color = tone.a(alpha),
                                radius = pt.sizeDp.dp.toPx() * (0.55f + 0.45f * (1f - eased)),
                                center = Offset(c.x + curX, c.y + curY)
                            )
                        }

                        // الحلقة الخارجية الميكانيكية (قرص تدريج ذهبي دوار)
                        if (outerDialReveal > 0f) {
                            val dialR = maxR * 0.90f
                            val ticks = 32
                            val visibleTicks = (ticks * outerDialReveal).toInt()
                            rotate(degrees = p * 38f, pivot = c) {
                                for (i in 0 until visibleTicks) {
                                    val deg = i * (360f / ticks)
                                    val rad = deg * (PI.toFloat() / 180f)
                                    val isMajor = i % 4 == 0
                                    val tickLen = if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                                    val rIn = dialR - tickLen
                                    val p1 = Offset(c.x + cos(rad) * rIn, c.y + sin(rad) * rIn)
                                    val p2 = Offset(c.x + cos(rad) * dialR, c.y + sin(rad) * dialR)
                                    drawLine(
                                        color = if (isMajor) MamoGlassColors.GoldGlow.a(0.75f * outerDialReveal)
                                        else MamoGlassColors.Border.a(0.45f * outerDialReveal),
                                        start = p1,
                                        end = p2,
                                        strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        // حلقة ذهبية متوهجة دوارة عكس عقارب الساعة مع نقطة بريق
                        if (ringSweep > 0f) {
                            val ringR = maxR * 0.79f
                            val startDeg = -90f - p * 64f
                            val sweepDeg = 360f * ringSweep
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(
                                        MamoGlassColors.OrangeDark.a(0.28f),
                                        MamoGlassColors.GoldGlow.a(0.95f),
                                        MamoGlassColors.GoldSoft.a(0.90f),
                                        MamoGlassColors.Orange.a(0.35f)
                                    ),
                                    center = c
                                ),
                                startAngle = startDeg,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = Offset(c.x - ringR, c.y - ringR),
                                size = Size(ringR * 2f, ringR * 2f),
                                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                            )

                            val tipRad = (startDeg + sweepDeg) * (PI.toFloat() / 180f)
                            val tipPos = Offset(c.x + cos(tipRad) * ringR, c.y + sin(tipRad) * ringR)
                            drawCircle(
                                color = Color(0xFFFFF8E1).a(0.92f * ringSweep),
                                radius = 3.2.dp.toPx(),
                                center = tipPos
                            )
                        }
                    }

                    // الأيقونة الدائرية بدون حواف بيضاء + حركة تدوير وارتداد ولمعة معدنية عابرة
                    Surface(
                        shape = CircleShape,
                        color = MamoGlassColors.CanvasDaylight,
                        border = BorderStroke(
                            width = 2.4.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    MamoGlassColors.GoldSoft.a(0.78f + 0.22f * glowPulse),
                                    MamoGlassColors.Border.a(0.65f),
                                    MamoGlassColors.GoldGlow.a(0.90f)
                                )
                            )
                        ),
                        shadowElevation = 18.dp,
                        modifier = Modifier
                            .size(162.dp)
                            .graphicsLayer {
                                val safeReveal = emblemReveal.coerceAtLeast(0.01f)
                                alpha = emblemReveal.coerceIn(0f, 1f)
                                val s = 0.48f + 0.52f * safeReveal
                                scaleX = s
                                scaleY = s
                                rotationZ = emblemTwist
                                translationY = emblemFloatY
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.emblem_intro_tools),
                                contentDescription = "شعار متجر خردوات المامو",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        // تكبير طفيف لإزالة الهالة البيضاء الخارجية وإبراز المعدن الذهبي
                                        scaleX = 1.24f
                                        scaleY = 1.24f
                                    }
                            )
                            // دمج حواف الأيقونة بظل دائري دافئ مع الإطار الذهبي
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Transparent,
                                                0.72f to Color.Transparent,
                                                0.90f to Color(0x8814100C),
                                                1.0f to Color(0xEE14100C)
                                            )
                                        )
                                    )
                            )
                            // لمعة معدنية قطرية تعبر الأيقونة بسلاسة
                            val activeSheen = when {
                                sheenOne in 0.01f..0.99f -> sheenOne
                                sheenTwo in 0.01f..0.99f -> sheenTwo
                                else -> null
                            }
                            if (activeSheen != null) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val sweepX = (-0.5f + activeSheen * 2.0f) * size.width
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Transparent,
                                                0.45f to Color(0x44FFF4D4),
                                                0.50f to Color(0x88FFF9E6),
                                                0.55f to Color(0x44FFF4D4),
                                                1.0f to Color.Transparent
                                            ),
                                            start = Offset(sweepX - size.width * 0.45f, 0f),
                                            end = Offset(sweepX + size.width * 0.45f, size.height)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // كتلة اسم التطبيق والهوية مع إضاءة خلفية وفاصل ذهبي متحرك
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val storeTitleText = "متجر خردوات المامو"
                        var titleLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

                        // وهج ذهبي خفيف خلف اسم المتجر يتمدد مع ظهور الحروف
                        Box(
                            modifier = Modifier
                                .width(300.dp)
                                .height(46.dp)
                                .graphicsLayer {
                                    alpha = titleReveal * (0.25f + 0.50f * titleTypeProgress)
                                    scaleX = 0.35f + 0.65f * titleTypeProgress
                                }
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            MamoGlassColors.Orange.a(0.30f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        Text(
                            text = storeTitleText,
                            maxLines = 1,
                            onTextLayout = { titleLayoutResult = it },
                            style = TextStyle(
                                brush = titleMetallicBrush,
                                fontFamily = CairoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 31.sp,
                                textAlign = TextAlign.Center,
                                shadow = Shadow(
                                    color = Color(0xCC0C0906),
                                    offset = Offset(0f, 5f),
                                    blurRadius = 14f
                                )
                            ),
                            modifier = Modifier
                                .graphicsLayer {
                                    alpha = titleReveal
                                    val s = 0.94f + 0.06f * titleScaleReveal.coerceAtLeast(0.01f)
                                    scaleX = s
                                    scaleY = s
                                    translationY = (1f - titleReveal) * 14.dp.toPx()
                                }
                                .drawWithContent {
                                    val layout = titleLayoutResult
                                    val charCount = storeTitleText.length
                                    val rawStep = (titleTypeProgress * charCount).coerceIn(0f, charCount.toFloat())
                                    val revealLeftX: Float = if (titleTypeProgress >= 0.999f) {
                                        -24f
                                    } else if (layout != null && layout.layoutInput.text.length == charCount) {
                                        val k = rawStep.toInt().coerceIn(0, charCount - 1)
                                        val frac = MamoEase.OutCubic.transform((rawStep - k).coerceIn(0f, 1f))
                                        val prevX = runCatching {
                                            layout.getHorizontalPosition(k, usePrimaryDirection = true)
                                        }.getOrDefault(size.width)
                                        val nextX = runCatching {
                                            layout.getHorizontalPosition(k + 1, usePrimaryDirection = true)
                                        }.getOrDefault(0f)
                                        (prevX + (nextX - prevX) * frac).coerceIn(0f, size.width)
                                    } else {
                                        size.width * (1f - titleTypeProgress)
                                    }

                                    clipRect(
                                        left = revealLeftX,
                                        top = -24f,
                                        right = size.width + 24f,
                                        bottom = size.height + 24f
                                    ) {
                                        this@drawWithContent.drawContent()
                                    }

                                    if (titleTypeProgress in 0.01f..0.985f) {
                                        val sparkCenter = Offset(
                                            x = revealLeftX.coerceIn(0f, size.width),
                                            y = size.height * 0.52f
                                        )
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                listOf(
                                                    Color(0xFFFFFCEB).a(0.95f),
                                                    MamoGlassColors.GoldGlow.a(0.60f),
                                                    Color.Transparent
                                                ),
                                                center = sparkCenter,
                                                radius = 16.dp.toPx()
                                            ),
                                            radius = 16.dp.toPx(),
                                            center = sparkCenter
                                        )
                                        drawCircle(
                                            color = Color(0xFFFFF8DC),
                                            radius = 2.6.dp.toPx(),
                                            center = sparkCenter
                                        )
                                    }
                                }
                                .testTag("intro_store_title")
                        )
                    }

                    // فاصل ذهبي هندسي ينفتح من المنتصف بنقطة ألماسية
                    Canvas(
                        modifier = Modifier
                            .width(210.dp)
                            .height(12.dp)
                            .graphicsLayer { alpha = dividerReveal }
                    ) {
                        val cy = size.height / 2f
                        val cx = size.width / 2f
                        val halfSpan = (size.width / 2f - 8.dp.toPx()) * dividerReveal
                        if (halfSpan > 1f) {
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        MamoGlassColors.GoldGlow.a(0.90f)
                                    ),
                                    startX = cx - halfSpan,
                                    endX = cx - 8.dp.toPx()
                                ),
                                start = Offset(cx - halfSpan, cy),
                                end = Offset(cx - 8.dp.toPx(), cy),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    listOf(
                                        MamoGlassColors.GoldGlow.a(0.90f),
                                        Color.Transparent
                                    ),
                                    startX = cx + 8.dp.toPx(),
                                    endX = cx + halfSpan
                                ),
                                start = Offset(cx + 8.dp.toPx(), cy),
                                end = Offset(cx + halfSpan, cy),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        rotate(degrees = 45f, pivot = Offset(cx, cy)) {
                            val d = 4.dp.toPx() * dividerReveal.coerceAtLeast(0.1f)
                            drawRect(
                                color = MamoGlassColors.GoldSoft,
                                topLeft = Offset(cx - d, cy - d),
                                size = Size(d * 2f, d * 2f)
                            )
                        }
                    }

                    // شارة الإدارة بتدرج زجاجي برونزي وترس دوار مصغر
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        border = BorderStroke(
                            width = 1.1.dp,
                            brush = Brush.horizontalGradient(
                                listOf(
                                    MamoGlassColors.Border.a(0.55f),
                                    MamoGlassColors.GoldGlow.a(0.85f),
                                    MamoGlassColors.Border.a(0.55f)
                                )
                            )
                        ),
                        shadowElevation = 6.dp,
                        modifier = Modifier.graphicsLayer {
                            val safe = badgeReveal.coerceIn(0f, 1.08f)
                            alpha = badgeReveal.coerceIn(0f, 1f)
                            val s = 0.88f + 0.12f * safe
                            scaleX = s
                            scaleY = s
                            translationY = (1f - badgeReveal.coerceIn(0f, 1f)) * 16.dp.toPx()
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xE6221A13),
                                            Color(0xF02B2016),
                                            Color(0xE6221A13)
                                        )
                                    )
                                )
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            GearMark(
                                assemble = badgeReveal.coerceIn(0f, 1f),
                                ring = ringSweep,
                                letter = 0f,
                                color = MamoGlassColors.GoldGlow,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = p * 220f }
                            )
                            Text(
                                text = "بإدارة أحمد نوار المامو",
                                fontFamily = CairoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = MamoGlassColors.GoldSoft
                            )
                        }
                    }

                    Text(
                        text = "أدوات ومعدات احترافية لعمل متقن",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = MamoGlassColors.Hint,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer {
                            alpha = taglineReveal
                            translationY = (1f - taglineReveal) * 10.dp.toPx()
                        }
                    )
                }
            }

            // التذييل السفلي: شريط التقدم الذهبي مع نقطة بريق متحركة
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "جاري تجهيز المتجر...",
                    fontFamily = CairoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = MamoGlassColors.GoldSoft.a(0.86f)
                )
                Box(
                    modifier = Modifier
                        .width(196.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MamoGlassColors.Border.a(0.30f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(p.coerceIn(0.05f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MamoGlassColors.OrangeDark,
                                        MamoGlassColors.Orange,
                                        MamoGlassColors.GoldGlow,
                                        MamoGlassColors.GoldSoft
                                    )
                                )
                            )
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3) شاشة تسجيل الدخول الداكنة الدافئة المتناسقة مع الصور المرجعية
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun Stagger(t: Float, a: Float, b: Float, content: @Composable () -> Unit) {
    val v = seg(t, a, b, MamoEase.OutCubic)
    Box(
        Modifier.graphicsLayer {
            alpha = v
            translationY = 18f * density * (1f - v)
        }
    ) { content() }
}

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
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(900, easing = LinearEasing)) }
    val t = enter.value

    var selectedUserId by remember(users) { mutableStateOf(users.firstOrNull()?.id ?: "") }
    val selectedUser = remember(users, selectedUserId) {
        users.firstOrNull { it.id == selectedUserId } ?: users.firstOrNull()
    }
    var password by rememberSaveable { mutableStateOf("") }
    var obscure by rememberSaveable { mutableStateOf(true) }
    var passError by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showAdminCreateInfoDialog by remember { mutableStateOf(false) }

    val showBiometric = hasAdmin &&
        selectedUser?.role == UserRole.ADMIN.name &&
        selectedUser.biometricEnabled &&
        activity != null &&
        BiometricAuthHelper.canUseBiometric(activity)

    fun submit() {
        if (!hasAdmin) {
            onOpenFirstRunSetup()
            return
        }
        passError = if (password.length < 4) "أدخل رمز PIN أو كلمة المرور (4 أرقام على الأقل)" else null
        if (passError != null) return
        selectedUser?.let { onPinLogin(it.id, password) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MamoGlassColors.CanvasDaylight)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // الرأس العلوي بصورة الورشة والشعار المعدني واسم متجر خردوات المامو كاملاً بدون قص
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
            ) {
                val headerHeight = (maxWidth * (553f / 760f)).coerceIn(270.dp, 330.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.bg_login_workshop_header),
                        contentDescription = "واجهة متجر خردوات المامو",
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier.fillMaxSize()
                    )

                    // دمج حافة الصورة السفلية بنعومة دون تغطية اسم المتجر
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(14.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, MamoGlassColors.CanvasDaylight)
                                )
                            )
                    )

                    // زر تبديل نمط الأرقام
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xCC1B1612),
                        border = BorderStroke(1.dp, MamoGlassColors.Border.a(0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(14.dp)
                            .clickable(onClick = onToggleDigitStyle)
                            .testTag("glass_login_locale_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (digitStyle == DigitStyle.ENGLISH) "123" else "١٢٣",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = MamoGlassColors.GoldSoft
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = "تبديل نمط الأرقام",
                                tint = MamoGlassColors.GoldGlow,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    val seasonalSpec = LocalSeasonalThemeSpec.current
                    if (seasonalSpec.isSeasonalActive) {
                        SeasonalGreetingPill(
                            seasonalSpec = seasonalSpec,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(14.dp)
                        )
                    }
                }
            }

            // محتوى تسجيل الدخول الداكن الدافئ المتناغم مع الذهبي المعدني
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Stagger(t, 0.05f, 0.45f) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "مرحبًا بك",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = MamoGlassColors.GoldSoft,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (hasAdmin) "سجّل الدخول إلى حسابك" else "قم بإعداد حساب المدير لبدء العمل",
                            fontSize = 15.sp,
                            color = MamoGlassColors.Hint,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (hasAdmin && users.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Stagger(t, 0.12f, 0.55f) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            users.forEach { user ->
                                val isSel = user.id == selectedUser?.id
                                val isAdmin = user.role == UserRole.ADMIN.name
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        selectedUserId = user.id
                                        password = ""
                                    },
                                    label = { Text(user.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isAdmin) Icons.Filled.AdminPanelSettings else Icons.Filled.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MamoGlassColors.FieldSurface,
                                        labelColor = MamoGlassColors.Hint,
                                        selectedContainerColor = MamoGlassColors.Orange.a(0.22f),
                                        selectedLabelColor = MamoGlassColors.GoldSoft,
                                        selectedLeadingIconColor = MamoGlassColors.GoldGlow
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = MamoGlassColors.Border.a(0.45f),
                                        selectedBorderColor = MamoGlassColors.GoldGlow
                                    ),
                                    modifier = Modifier.testTag("user_select_${user.id}")
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // حقل كلمة المرور / رمز PIN فقط
                Stagger(t, 0.20f, 0.65f) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            passError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glass_login_pin_input"),
                        placeholder = {
                            Text(
                                if (hasAdmin) "كلمة المرور / رمز PIN" else "اضغط تسجيل الدخول لإعداد حساب المدير",
                                color = MamoGlassColors.Hint
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MamoGlassColors.GoldGlow)
                        },
                        trailingIcon = {
                            IconButton(onClick = { obscure = !obscure }) {
                                Icon(
                                    if (obscure) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "إظهار/إخفاء الرمز",
                                    tint = MamoGlassColors.Hint
                                )
                            }
                        },
                        visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                        singleLine = true,
                        isError = passError != null,
                        supportingText = passError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        colors = glassFieldColors()
                    )
                }

                Stagger(t, 0.28f, 0.72f) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "نسيت كلمة المرور؟",
                            color = MamoGlassColors.GoldSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable { showForgotDialog = true }
                                .padding(vertical = 6.dp)
                        )
                        if (showBiometric) {
                            TextButton(
                                onClick = {
                                    BiometricAuthHelper.authenticate(
                                        activity = activity,
                                        onSuccess = onBiometricUnlock,
                                        onError = {}
                                    )
                                },
                                modifier = Modifier.testTag("biometric_login_button")
                            ) {
                                Icon(Icons.Filled.Fingerprint, contentDescription = "البصمة", tint = MamoGlassColors.GoldGlow)
                                Spacer(Modifier.width(4.dp))
                                Text("فتح بالبصمة", color = MamoGlassColors.GoldGlow, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = Color(0xFFF87171),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                // زر تسجيل الدخول الذهبي المتدرج كما في الصورة المرجعية
                Stagger(t, 0.35f, 0.80f) {
                    Button(
                        onClick = { submit() },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pin_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = MamoGlassColors.Navy,
                            disabledContainerColor = MamoGlassColors.Orange.a(0.45f),
                            disabledContentColor = MamoGlassColors.Navy
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xFFE7B972),
                                            Color(0xFFD59B4E),
                                            Color(0xFFC3843A)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = MamoGlassColors.Navy,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Text(
                                    text = if (hasAdmin) "تسجيل الدخول" else "إعداد حساب المدير الآن",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MamoGlassColors.Navy
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // زر إنشاء حساب جديد المحدد بالإطار الذهبي
                Stagger(t, 0.42f, 0.86f) {
                    OutlinedButton(
                        onClick = {
                            if (!hasAdmin) {
                                onOpenFirstRunSetup()
                            } else {
                                showAdminCreateInfoDialog = true
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("glass_login_secondary_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.3.dp, MamoGlassColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MamoGlassColors.FieldSurface,
                            contentColor = MamoGlassColors.GoldSoft
                        )
                    ) {
                        Text(
                            text = "إنشاء حساب جديد",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(72.dp))
            }
        }

        // زر الدعم الفعّال
        Surface(
            shape = CircleShape,
            color = MamoGlassColors.FieldSurface,
            border = BorderStroke(1.dp, MamoGlassColors.Border.a(0.75f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(18.dp)
                .size(48.dp)
                .clickable { showSupportDialog = true }
                .testTag("glass_login_support_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.SupportAgent,
                    contentDescription = "الدعم والمساعدة",
                    tint = MamoGlassColors.GoldGlow,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("استعادة الدخول") },
            text = {
                Text(
                    if (showBiometric) {
                        "يعمل التطبيق محلياً بالكامل على SQLite. يمكنك فتح حساب المدير فوراً باستخدام بصمة الإصبع ثم تحديث رمز PIN من الإعدادات."
                    } else {
                        "يعمل التطبيق محلياً بالكامل على SQLite دون خادم كلمات مرور خارجي. إذا نسيت رمز عامل، يمكن للمدير إعادة تعيينه من شاشة العمال والصلاحيات."
                    }
                )
            },
            confirmButton = {
                if (showBiometric) {
                    Button(onClick = {
                        showForgotDialog = false
                        BiometricAuthHelper.authenticate(
                            activity = activity,
                            onSuccess = onBiometricUnlock,
                            onError = {}
                        )
                    }) { Text("فتح بالبصمة") }
                } else {
                    TextButton(onClick = { showForgotDialog = false }) { Text("حسناً") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("إغلاق") }
            }
        )
    }

    if (showAdminCreateInfoDialog) {
        AlertDialog(
            onDismissRequest = { showAdminCreateInfoDialog = false },
            title = { Text("إضافة حساب عامل جديد") },
            text = {
                Text("حساب المدير الرئيسي مُعدّ بالفعل على هذا الجهاز. لإضافة حساب بائع أو محاسب جديد، سجّل دخول المدير أولاً ثم انتقل إلى (المزيد ← العمال والصلاحيات).")
            },
            confirmButton = {
                TextButton(onClick = { showAdminCreateInfoDialog = false }) { Text("فهمت") }
            }
        )
    }

    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("دعم متجر خردوات المامو") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• قاعدة البيانات محلية 100% (SQLite Offline-First).")
                    Text("• النسخ السحابي الاختياري عبر Google Drive متاح من إعدادات النسخ الاحتياطي.")
                    if (storePhone.isNotBlank()) {
                        Text("• هاتف المتجر المسجل: $storePhone")
                    }
                }
            },
            confirmButton = {
                if (storePhone.isNotBlank()) {
                    Button(onClick = {
                        showSupportDialog = false
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$storePhone".toUri()))
                        }
                    }) {
                        Icon(Icons.Filled.Phone, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("اتصال")
                    }
                } else {
                    TextButton(onClick = { showSupportDialog = false }) { Text("إغلاق") }
                }
            },
            dismissButton = {
                if (storePhone.isNotBlank()) {
                    TextButton(onClick = { showSupportDialog = false }) { Text("إغلاق") }
                }
            }
        )
    }
}

@Composable
private fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MamoGlassColors.GoldGlow,
    unfocusedBorderColor = MamoGlassColors.Border.a(0.75f),
    focusedContainerColor = MamoGlassColors.FieldSurface,
    unfocusedContainerColor = MamoGlassColors.FieldSurface,
    errorBorderColor = Color(0xFFE05252),
    focusedTextColor = MamoGlassColors.GoldSoft,
    unfocusedTextColor = MamoGlassColors.GoldSoft,
    cursorColor = MamoGlassColors.GoldGlow
)
