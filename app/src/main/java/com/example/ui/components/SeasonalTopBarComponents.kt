package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EidEmeraldPrimary
import com.example.ui.theme.EidGoldAccent
import com.example.ui.theme.EidGoldGreeting
import com.example.ui.theme.EidTopBarBg
import com.example.ui.theme.RamadanGoldPrimary
import com.example.ui.theme.RamadanGoldSoft
import com.example.ui.theme.RamadanTopBarBg
import com.example.ui.theme.SeasonalOccasion
import com.example.ui.theme.SeasonalThemeSpec

fun seasonalTopBarContainerColor(occasion: SeasonalOccasion): Color = when (occasion) {
    SeasonalOccasion.RAMADAN -> RamadanTopBarBg
    SeasonalOccasion.EID_AL_FITR,
    SeasonalOccasion.EID_AL_ADHA -> EidTopBarBg
    SeasonalOccasion.NONE -> com.example.ui.theme.DarkPetrolCanvas
}

fun seasonalTopBarStoreTitleColor(occasion: SeasonalOccasion): Color = when (occasion) {
    SeasonalOccasion.RAMADAN -> RamadanGoldSoft
    SeasonalOccasion.EID_AL_FITR,
    SeasonalOccasion.EID_AL_ADHA -> EidGoldGreeting
    SeasonalOccasion.NONE -> Color(0xFFFFFFFF)
}

fun seasonalTopBarIconBadgeColor(occasion: SeasonalOccasion): Color = when (occasion) {
    SeasonalOccasion.RAMADAN -> Color(0xFF2B4162)
    SeasonalOccasion.EID_AL_FITR,
    SeasonalOccasion.EID_AL_ADHA -> Color(0xFF10B981)
    SeasonalOccasion.NONE -> Color(0xFF112980)
}

@Composable
fun SeasonalOrnamentIcon(
    occasion: SeasonalOccasion,
    primaryTint: Color,
    secondaryTint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)

        when (occasion) {
            SeasonalOccasion.RAMADAN -> {
                // Crescent moon on the leading side + small lantern
                val moonCenter = Offset(w * 0.34f, h * 0.46f)
                val outerR = minDim * 0.32f
                drawCircle(
                    color = primaryTint,
                    radius = outerR,
                    center = moonCenter
                )
                drawCircle(
                    color = RamadanTopBarBg,
                    radius = outerR * 0.78f,
                    center = Offset(moonCenter.x + outerR * 0.34f, moonCenter.y - outerR * 0.14f)
                )

                // Hanging lantern on the other side
                val lx = w * 0.74f
                drawLine(
                    color = secondaryTint,
                    start = Offset(lx, h * 0.08f),
                    end = Offset(lx, h * 0.30f),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val lanternPath = Path().apply {
                    moveTo(lx, h * 0.30f)
                    lineTo(lx + w * 0.14f, h * 0.46f)
                    lineTo(lx + w * 0.10f, h * 0.76f)
                    lineTo(lx - w * 0.10f, h * 0.76f)
                    lineTo(lx - w * 0.14f, h * 0.46f)
                    close()
                }
                drawPath(
                    path = lanternPath,
                    color = primaryTint,
                    style = Stroke(width = 1.6.dp.toPx())
                )
                drawCircle(
                    color = secondaryTint.copy(alpha = 0.9f),
                    radius = minDim * 0.09f,
                    center = Offset(lx, h * 0.56f)
                )
            }
            SeasonalOccasion.EID_AL_FITR,
            SeasonalOccasion.EID_AL_ADHA -> {
                // Festive crescent + decorative 4-point stars
                val moonCenter = Offset(w * 0.38f, h * 0.52f)
                val outerR = minDim * 0.30f
                drawCircle(
                    color = primaryTint,
                    radius = outerR,
                    center = moonCenter
                )
                drawCircle(
                    color = EidTopBarBg,
                    radius = outerR * 0.78f,
                    center = Offset(moonCenter.x + outerR * 0.32f, moonCenter.y - outerR * 0.16f)
                )

                fun drawSparkle(cx: Float, cy: Float, r: Float, color: Color) {
                    val path = Path().apply {
                        moveTo(cx, cy - r)
                        lineTo(cx + r * 0.28f, cy - r * 0.28f)
                        lineTo(cx + r, cy)
                        lineTo(cx + r * 0.28f, cy + r * 0.28f)
                        lineTo(cx, cy + r)
                        lineTo(cx - r * 0.28f, cy + r * 0.28f)
                        lineTo(cx - r, cy)
                        lineTo(cx - r * 0.28f, cy - r * 0.28f)
                        close()
                    }
                    drawPath(path = path, color = color)
                }

                drawSparkle(w * 0.76f, h * 0.34f, minDim * 0.16f, secondaryTint)
                drawSparkle(w * 0.66f, h * 0.70f, minDim * 0.10f, primaryTint)
            }
            SeasonalOccasion.NONE -> Unit
        }
    }
}

@Composable
fun SeasonalGreetingRibbon(
    seasonalSpec: SeasonalThemeSpec,
    modifier: Modifier = Modifier
) {
    if (!seasonalSpec.isSeasonalActive) return

    val bgBrush = when (seasonalSpec.occasion) {
        SeasonalOccasion.RAMADAN -> Brush.horizontalGradient(
            listOf(Color(0xFF091426), Color(0xFF132642), Color(0xFF091426))
        )
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> Brush.horizontalGradient(
            listOf(Color(0xFF064E3B), Color(0xFF047857), Color(0xFF064E3B))
        )
        SeasonalOccasion.NONE -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }

    val accentColor = when (seasonalSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanGoldPrimary
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> EidGoldGreeting
        SeasonalOccasion.NONE -> Color.Transparent
    }

    val softAccent = when (seasonalSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanGoldSoft
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> Color(0xFFFEF3C7)
        SeasonalOccasion.NONE -> Color.Transparent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgBrush)
            .testTag("seasonal_header_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            SeasonalOrnamentIcon(
                occasion = seasonalSpec.occasion,
                primaryTint = accentColor,
                secondaryTint = softAccent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = seasonalSpec.greetingTextAr,
                color = softAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("seasonal_greeting_text")
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = accentColor.copy(alpha = 0.45f)
        )
    }
}

@Composable
fun SeasonalGreetingPill(
    seasonalSpec: SeasonalThemeSpec,
    modifier: Modifier = Modifier
) {
    if (!seasonalSpec.isSeasonalActive) return

    val containerColor = when (seasonalSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanTopBarBg.copy(alpha = 0.94f)
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> EidEmeraldPrimary.copy(alpha = 0.94f)
        SeasonalOccasion.NONE -> MaterialTheme.colorScheme.primary
    }
    val borderColor = when (seasonalSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanGoldPrimary
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> EidGoldAccent
        SeasonalOccasion.NONE -> Color.Transparent
    }
    val textColor = when (seasonalSpec.occasion) {
        SeasonalOccasion.RAMADAN -> RamadanGoldSoft
        SeasonalOccasion.EID_AL_FITR,
        SeasonalOccasion.EID_AL_ADHA -> EidGoldGreeting
        SeasonalOccasion.NONE -> Color.White
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.85f)),
        shadowElevation = 2.dp,
        modifier = modifier.testTag("seasonal_login_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeasonalOrnamentIcon(
                occasion = seasonalSpec.occasion,
                primaryTint = borderColor,
                secondaryTint = textColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = seasonalSpec.badgeTextAr,
                color = textColor,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
