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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.google.firebase.auth.FirebaseUser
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
// 2) المشهد الافتتاحي السينمائي 9:16 (6.8 ثوانٍ) مع ذرات معدنية وصوت متزامن
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MamoGlassSplashScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val progress = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }

    val audioPlayer = remember {
        runCatching {
            MediaPlayer.create(context, R.raw.intro_sfx)?.apply {
                setVolume(0.85f, 0.85f)
                start()
            }
        }.getOrNull()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                if (audioPlayer?.isPlaying == true) {
                    audioPlayer.stop()
                }
                audioPlayer?.release()
            }
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 6800, easing = LinearEasing))
        if (!skipped) {
            onFinished()
        }
    }

    val particles = remember {
        val rng = Random(20261212)
        List(150) { idx ->
            MetallicParticle(
                startAngleRad = rng.nextFloat() * (2f * PI.toFloat()),
                startRadiusFraction = 0.34f + rng.nextFloat() * 0.52f,
                swirlTurns = (if (idx % 2 == 0) 1f else -1f) * (0.45f + rng.nextFloat() * 0.65f),
                targetOffsetRatioX = (rng.nextFloat() - 0.5f) * 0.14f,
                targetOffsetRatioY = (rng.nextFloat() - 0.5f) * 0.14f,
                sizeDp = 1.4f + rng.nextFloat() * 2.8f,
                isSteelTone = idx % 3 == 0,
                delayFraction = rng.nextFloat() * 0.16f,
                durationFraction = 0.24f + rng.nextFloat() * 0.14f
            )
        }
    }

    val p = progress.value
    val bgFadeIn = seg(p, 0.0f, 0.14f, MamoEase.OutCubic)
    val bgZoom = 1.09f - 0.09f * seg(p, 0.0f, 0.94f, MamoEase.InOutSine)
    val exitAlpha = 1f - seg(p, 0.91f, 1.0f, MamoEase.OutCubic)

    // تجمّع الذرات المعدنية -> تشكل الأدوات -> ظهور الاسم حرفاً بحرف -> بريق ختامي
    val dustPresence = seg(p, 0.05f, 0.18f, MamoEase.OutCubic) *
        (1f - seg(p, 0.43f, 0.56f, MamoEase.OutCubic))
    val emblemReveal = seg(p, 0.24f, 0.46f, MamoEase.OutCubic)
    val emblemScale = 0.84f + 0.16f * seg(p, 0.24f, 0.48f, MamoEase.OutBack)
    val emblemRotate = (1f - seg(p, 0.24f, 0.46f, MamoEase.OutCubic)) * -10f
    val emblemShimmer = seg(p, 0.42f, 0.60f, MamoEase.InOutSine)

    val titleReveal = seg(p, 0.48f, 0.78f, LinearEasing)
    val floorGlow = seg(p, 0.52f, 0.82f, MamoEase.OutCubic)
    val finalTextShimmer = seg(p, 0.78f, 0.91f, MamoEase.InOutSine)
    val skipVisibleAlpha = seg(p, 0.16f, 0.25f, MamoEase.OutCubic) * exitAlpha

    val storeTitle = "متجر خردوات المامو"
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0705))
            .testTag("mamo_intro_root"),
        contentAlignment = Alignment.Center
    ) {
        val aspect = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
        val stageModifier = if (aspect > 0.68f) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(9f / 16f)
        } else {
            Modifier.fillMaxSize()
        }

        Box(
            modifier = stageModifier
                .clip(RoundedCornerShape(0.dp))
                .background(Color(0xFF0A0705))
        ) {
            // 1. خلفية متجر الخردوات الواقعية بإضاءة دافئة وخافتة
            Image(
                painter = painterResource(id = R.drawable.bg_intro_store_clean),
                contentDescription = "خلفية متجر خردوات المامو",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = bgFadeIn * exitAlpha
                        scaleX = bgZoom
                        scaleY = bgZoom
                    }
            )

            // إضاءة سينمائية دافئة + تظليل متوازن لإبراز المنتصف والمساحة النظيفة
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0x66090705),
                                0.35f to Color(0x280D0906),
                                0.68f to Color(0x450B0805),
                                1.0f to Color(0xC8090705)
                            )
                        )
                    )
            )

            // 2. هالة ذهبية دافئة وذرات معدنية تتجمع ببطء في منتصف الشاشة
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = exitAlpha }
            ) {
                val emblemCenter = Offset(size.width * 0.5f, size.height * 0.415f)
                val forgeGlowAlpha = (seg(p, 0.18f, 0.44f) * 0.55f) *
                    (1f - 0.35f * seg(p, 0.50f, 0.85f))
                if (forgeGlowAlpha > 0.01f) {
                    val glowRadius = size.minDimension * 0.42f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFF6C667).a(forgeGlowAlpha * 0.72f),
                                Color(0xFFB57224).a(forgeGlowAlpha * 0.30f),
                                Color.Transparent
                            ),
                            center = emblemCenter,
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = emblemCenter
                    )
                }

                // حركة الذرات المعدنية الدقيقة نحو المركز لتشكيل الأدوات
                if (dustPresence > 0.005f) {
                    particles.forEach { pt ->
                        val localT = seg(p, pt.delayFraction, pt.delayFraction + pt.durationFraction, MamoEase.OutCubic)
                        val r = size.minDimension * pt.startRadiusFraction * (1f - localT)
                        val theta = pt.startAngleRad + pt.swirlTurns * 2.2f * (1f - localT)
                        val tx = emblemCenter.x + size.minDimension * pt.targetOffsetRatioX * localT
                        val ty = emblemCenter.y + size.minDimension * pt.targetOffsetRatioY * localT
                        val px = tx + r * cos(theta)
                        val py = ty + r * sin(theta)

                        val baseColor = if (pt.isSteelTone) Color(0xFFE6ECF2) else Color(0xFFF5C163)
                        val pAlpha = dustPresence * (0.28f + 0.72f * localT)
                        val dotPx = pt.sizeDp.dp.toPx() * (0.75f + 0.45f * sin(localT * PI.toFloat()))

                        // ذيل حركة معدني دقيق أثناء التجمع
                        if (localT in 0.08f..0.92f) {
                            val tailR = r + 14.dp.toPx() * (1f - localT)
                            val tailTheta = theta - pt.swirlTurns * 0.14f
                            val tailX = tx + tailR * cos(tailTheta)
                            val tailY = ty + tailR * sin(tailTheta)
                            drawLine(
                                color = baseColor.a(pAlpha * 0.45f),
                                start = Offset(tailX, tailY),
                                end = Offset(px, py),
                                strokeWidth = dotPx * 0.7f,
                                cap = StrokeCap.Round
                            )
                        }

                        drawCircle(
                            color = baseColor.a(pAlpha),
                            radius = dotPx,
                            center = Offset(px, py)
                        )
                    }
                }
            }

            // 3. الشعار المعدني الواقعي للأدوات (مفتاح ربط ومسامير وصواميل من الصورة المرجعية)
            if (emblemReveal > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = exitAlpha }
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val emblemSize = (minOf(maxWidth, maxHeight) * 0.62f).coerceIn(210.dp, 310.dp)
                        val topOffset = maxHeight * 0.415f - emblemSize / 2f

                        Box(
                            modifier = Modifier
                                .padding(top = topOffset)
                                .align(Alignment.TopCenter)
                                .size(emblemSize)
                                .graphicsLayer {
                                    alpha = emblemReveal
                                    scaleX = emblemScale
                                    scaleY = emblemScale
                                    rotationZ = emblemRotate
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.emblem_intro_tools),
                                contentDescription = "شعار متجر خردوات المامو",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )

                            // بريق معدني سينمائي عابر فوق مفتاح الربط والمسامير
                            if (emblemShimmer in 0.01f..0.99f) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize(0.84f)
                                        .clip(CircleShape)
                                ) {
                                    val sweepX = size.width * (-0.35f + 1.70f * emblemShimmer)
                                    val bandW = size.width * 0.28f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color(0xFFFFF4D6).a(0.34f),
                                                Color.Transparent
                                            ),
                                            start = Offset(sweepX - bandW, 0f),
                                            end = Offset(sweepX + bandW, size.height)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. ظهور اسم «متجر خردوات المامو» حرفاً بعد حرف من اليمين إلى اليسار مع انعكاس دافئ
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = exitAlpha }
            ) {
                val titleTop = maxHeight * 0.605f
                val horizontalMargin = 24.dp
                val isCompactWidth = maxWidth < 370.dp
                val titleFontSize = if (isCompactWidth) 26.sp else 31.sp

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = titleTop, start = horizontalMargin, end = horizontalMargin)
                        .align(Alignment.TopCenter),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val textLayout = remember(storeTitle, titleFontSize) {
                        textMeasurer.measure(
                            text = storeTitle,
                            style = TextStyle(
                                fontFamily = CairoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = titleFontSize,
                                color = Color(0xFFF3D598)
                            )
                        )
                    }

                    val canvasWidthDp = with(androidx.compose.ui.platform.LocalDensity.current) {
                        textLayout.size.width.toDp()
                    }
                    val canvasHeightDp = with(androidx.compose.ui.platform.LocalDensity.current) {
                        textLayout.size.height.toDp()
                    }

                    // كشف حرفي متدرج من اليمين إلى اليسار مع الحفاظ على اتصال الخط العربي
                    Box(
                        modifier = Modifier
                            .width(canvasWidthDp)
                            .height(canvasHeightDp)
                            .testTag("intro_store_title"),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (titleReveal > 0.005f) {
                                val w = size.width
                                val h = size.height
                                val charProgress = (titleReveal * storeTitle.length).coerceIn(0f, storeTitle.length.toFloat())
                                val charIdx = charProgress.toInt().coerceIn(0, storeTitle.lastIndex)
                                val sub = charProgress - charIdx

                                val computedLeft = if (titleReveal >= 0.995f) {
                                    0f
                                } else {
                                    val box = runCatching { textLayout.getBoundingBox(charIdx) }.getOrNull()
                                    if (box != null && box.right >= box.left && box.width > 0.5f) {
                                        (box.right - box.width * sub).coerceIn(0f, w)
                                    } else {
                                        (w * (1f - titleReveal)).coerceIn(0f, w)
                                    }
                                }

                                clipRect(
                                    left = computedLeft,
                                    top = -10f,
                                    right = w + 10f,
                                    bottom = h + 10f
                                ) {
                                    drawText(
                                        textLayoutResult = textLayout,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFFFFEBC2),
                                                Color(0xFFE8B862),
                                                Color(0xFFC98B38)
                                            )
                                        )
                                    )

                                    if (finalTextShimmer in 0.01f..0.99f) {
                                        val shimmerX = w * (1.25f - 1.50f * finalTextShimmer)
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.White.a(0.32f),
                                                    Color.Transparent
                                                ),
                                                startX = shimmerX - w * 0.16f,
                                                endX = shimmerX + w * 0.16f
                                            )
                                        )
                                    }
                                }

                                // شرارة إضاءة معدنية خفيفة على الحرف الجاري كشفه
                                if (titleReveal in 0.02f..0.97f) {
                                    val sparkAlpha = (1f - seg(titleReveal, 0.90f, 0.98f)) * 0.85f
                                    val sparkPos = Offset(computedLeft.coerceIn(6f, w - 6f), h * 0.52f)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFFFFF4D2).a(sparkAlpha),
                                                Color(0xFFF4B956).a(sparkAlpha * 0.4f),
                                                Color.Transparent
                                            ),
                                            center = sparkPos,
                                            radius = 18.dp.toPx()
                                        ),
                                        radius = 18.dp.toPx(),
                                        center = sparkPos
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // خط الانعكاس الذهبي المضيء أسفل الاسم
                    if (floorGlow > 0.01f) {
                        Canvas(
                            modifier = Modifier
                                .width((canvasWidthDp * 0.82f).coerceAtLeast(180.dp))
                                .height(10.dp)
                        ) {
                            val half = (size.width * 0.5f) * floorGlow
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xFFF6C86E).a(0.85f * floorGlow),
                                        Color.Transparent
                                    ),
                                    startX = center.x - half,
                                    endX = center.x + half
                                ),
                                start = Offset(center.x - half, center.y),
                                end = Offset(center.x + half, center.y),
                                strokeWidth = 1.8.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFFFE7AD).a(0.55f * floorGlow),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = 24.dp.toPx()
                                ),
                                radius = 24.dp.toPx(),
                                center = center
                            )
                        }
                    }
                }
            }

            // زر تخطي أنيق وخافت في الزاوية العلوية
            if (skipVisibleAlpha > 0.02f) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0x881A140F),
                    border = BorderStroke(1.dp, Color(0x55E5B94C)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .graphicsLayer { alpha = skipVisibleAlpha }
                        .clickable {
                            if (!skipped) {
                                skipped = true
                                runCatching {
                                    if (audioPlayer?.isPlaying == true) audioPlayer.stop()
                                }
                                onFinished()
                            }
                        }
                        .testTag("splash_skip_btn")
                ) {
                    Text(
                        text = "تخطي",
                        color = MamoGlassColors.GoldSoft,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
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
    firebaseUser: FirebaseUser?,
    digitStyle: DigitStyle,
    storePhone: String,
    isBusy: Boolean,
    errorMessage: String?,
    onToggleDigitStyle: () -> Unit,
    onPinLogin: (userId: String, pin: String) -> Unit,
    onBiometricUnlock: () -> Unit,
    onGoogleSignInClick: () -> Unit,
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
            // الرأس العلوي بصورة الورشة والشعار المعدني واسم متجر خردوات المامو كما في الصورة المرجعية
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(255.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_login_workshop_header),
                    contentDescription = "واجهة متجر خردوات المامو",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(64.dp)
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

            // محتوى تسجيل الدخول الداكن الدافئ المتناغم مع الذهبي المعدني
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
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

                Spacer(Modifier.height(16.dp))

                Stagger(t, 0.48f, 0.92f) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(1.dp).background(MamoGlassColors.Border.a(0.45f)))
                        Text(
                            text = "أو",
                            color = MamoGlassColors.Hint,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                        Box(Modifier.weight(1f).height(1.dp).background(MamoGlassColors.Border.a(0.45f)))
                    }
                }

                Spacer(Modifier.height(16.dp))

                // زر تسجيل الدخول باستخدام Google
                Stagger(t, 0.54f, 1.0f) {
                    OutlinedButton(
                        onClick = onGoogleSignInClick,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("glass_login_google_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MamoGlassColors.Border.a(0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MamoGlassColors.FieldSurface,
                            contentColor = MamoGlassColors.GoldSoft
                        )
                    ) {
                        Icon(
                            imageVector = if (firebaseUser != null) Icons.Filled.CloudDone else Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = if (firebaseUser != null) Color(0xFF4ADE80) else MamoGlassColors.GoldGlow,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (firebaseUser != null) {
                                "مربوط: ${firebaseUser.email ?: "Google"}"
                            } else {
                                "تسجيل الدخول باستخدام Google"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
