package com.example.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.ui.theme.LocalMamoColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MamoBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp
) {
    val gearPath = remember {
        val teeth = 18
        val ro = 97f
        val ri = 85f
        val tw = 0.085f
        val bw = 0.125f
        val step = (2.0 * PI / teeth).toFloat()
        Path().apply {
            for (i in 0 until teeth) {
                val a = i * step - (PI / 2.0).toFloat()
                fun px(r: Float, ang: Float) = 100f + r * cos(ang)
                fun py(r: Float, ang: Float) = 100f + r * sin(ang)
                if (i == 0) moveTo(px(ri, a - bw), py(ri, a - bw))
                else lineTo(px(ri, a - bw), py(ri, a - bw))
                lineTo(px(ro, a - tw), py(ro, a - tw))
                lineTo(px(ro, a + tw), py(ro, a + tw))
                lineTo(px(ri, a + bw), py(ri, a + bw))
                val nextA = a + step - bw
                val midA = (a + bw + nextA) * 0.5f
                quadraticTo(px(ri * 1.003f, midA), py(ri * 1.003f, midA), px(ri, nextA), py(ri, nextA))
            }
            close()
        }
    }
    val hexVerts = remember {
        (0 until 6).map { k ->
            val rad = ((-90f + 60f * k) * PI / 180.0).toFloat()
            Offset(100f + 45.5f * cos(rad), 100f + 45.5f * sin(rad))
        }
    }
    val hexPath = remember(hexVerts) {
        Path().apply {
            hexVerts.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
            close()
        }
    }
    val innerMPath = remember {
        Path().apply {
            moveTo(73f, 122f)
            lineTo(73f, 79f)
            lineTo(100f, 107f)
            lineTo(127f, 79f)
            lineTo(127f, 122f)
        }
    }
    val cornerRadius = (size * 0.25f).coerceAtLeast(8.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF2257FF),
                        Color(0xFF0A35E8),
                        Color(0xFF0622A6)
                    )
                )
            )
            .semantics { contentDescription = "شعار متجر المامو" }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val emblemScale = 0.80f
            val target = size.toPx() * emblemScale
            val sc = target / 200f
            val offset = (size.toPx() - target) / 2f
            val royalBlue = Color(0xFF0A35E8)
            val orange = Color(0xFFFF6A1A)

            translate(left = offset, top = offset) {
                scale(scaleX = sc, scaleY = sc, pivot = Offset.Zero) {
                    drawPath(path = gearPath, color = Color.White)
                    drawCircle(color = Color.White, radius = 80f, center = Offset(100f, 100f))
                    drawCircle(
                        color = royalBlue,
                        radius = 76f,
                        center = Offset(100f, 100f),
                        style = Stroke(width = 1.8f)
                    )
                    drawCircle(color = royalBlue, radius = 73.5f, center = Offset(100f, 100f))
                    drawCircle(color = Color.White, radius = 61.5f, center = Offset(100f, 100f))

                    for (i in 0 until 60) {
                        val rad = (i * 6f * PI / 180.0).toFloat()
                        drawCircle(
                            color = orange,
                            radius = 1.85f,
                            center = Offset(100f + 67.5f * cos(rad), 100f + 67.5f * sin(rad))
                        )
                    }

                    drawPath(
                        path = hexPath,
                        color = royalBlue,
                        style = Stroke(width = 2.8f, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = innerMPath,
                        color = royalBlue,
                        style = Stroke(width = 10.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    hexVerts.forEach { v ->
                        drawCircle(color = orange, radius = 4.2f, center = v)
                    }
                    listOf(0f, 90f, 180f, 270f).forEach { deg ->
                        val rad = (deg * PI / 180.0).toFloat()
                        val cx = 100f + 75.5f * cos(rad)
                        val cy = 100f + 75.5f * sin(rad)
                        rotate(degrees = 45f, pivot = Offset(cx, cy)) {
                            drawRect(color = Color.White, topLeft = Offset(cx - 5.9f, cy - 5.9f), size = Size(11.8f, 11.8f))
                            drawRect(color = royalBlue, topLeft = Offset(cx - 4.6f, cy - 4.6f), size = Size(9.2f, 9.2f))
                            drawRect(color = orange, topLeft = Offset(cx - 3.0f, cy - 3.0f), size = Size(6.0f, 6.0f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExchangeRateBanner(
    currentRate: Double,
    isTodayMissing: Boolean,
    digitStyle: DigitStyle,
    onEditRateClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDailyRatesClick: (() -> Unit)? = null
) {
    val ext = LocalMamoColors.current
    val bgBrush = Brush.horizontalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        )
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .background(bgBrush)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CurrencyExchange,
                                contentDescription = "سعر الصرف",
                                tint = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "سعر الصرف اليومي (${NumberFormatter.todayDateKey()})",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = "1$ = ${NumberFormatter.formatNumber(currentRate, 0, digitStyle)} ل.س",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenDailyRatesClick != null) {
                        Surface(
                            onClick = onOpenDailyRatesClick,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("daily_rates_history_btn")
                        ) {
                            Text(
                                text = "سجل الأيام",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = onEditRateClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("edit_exchange_rate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "تعديل سعر الصرف",
                            tint = Color.White
                        )
                    }
                }
            }
            if (isTodayMissing) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.brandOrange
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "تنبيه",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "تنبيه: لم يتم تثبيت سعر الصرف لليوم بعد — اضغط أيقونة التعديل لتحديثه.",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    primaryValue: String,
    secondaryValue: String,
    modifier: Modifier = Modifier,
    trendDeltaUsd: Double? = null,
    percentBadge: String? = null,
    isPositiveGood: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val ext = LocalMamoColors.current
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (percentBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = percentBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = secondaryValue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trendDeltaUsd != null) {
                Spacer(Modifier.height(6.dp))
                val isUp = trendDeltaUsd >= 0.0
                val good = if (isPositiveGood) isUp else !isUp
                val trendColor = if (good) ext.profit else ext.loss
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isUp) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                        contentDescription = if (isUp) "ارتفاع" else "انخفاض",
                        tint = trendColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isUp) "أعلى من الفترة السابقة" else "أقل من الفترة السابقة",
                        style = MaterialTheme.typography.labelSmall,
                        color = trendColor
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CurrencySwitchRow(
    selected: CurrencyCode,
    onSelect: (CurrencyCode) -> Unit,
    modifier: Modifier = Modifier,
    usdSymbol: String = com.example.domain.engine.NumberFormatter.customUsdSymbol,
    localSymbol: String = com.example.domain.engine.NumberFormatter.customLocalSymbol
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selected == CurrencyCode.USD,
            onClick = { onSelect(CurrencyCode.USD) },
            label = { Text("العملة الرئيسية ($usdSymbol)") },
            modifier = Modifier.testTag("currency_usd_chip")
        )
        FilterChip(
            selected = selected == CurrencyCode.SYP,
            onClick = { onSelect(CurrencyCode.SYP) },
            label = { Text("العملة المحلية ($localSymbol)") },
            modifier = Modifier.testTag("currency_syp_chip")
        )
    }
}

@Composable
fun DebtDueDateQuickRow(
    selectedDueDateAt: Long?,
    onSelectDueDateAt: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "debt_due"
) {
    val dayMs = 24L * 60L * 60L * 1000L
    val daysRemaining = selectedDueDateAt?.let {
        (((it - System.currentTimeMillis()) + dayMs / 2) / dayMs).toInt().coerceAtLeast(0)
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (selectedDueDateAt == null) {
                "موعد استحقاق الدين (اختياري):"
            } else {
                "موعد السداد: ${NumberFormatter.todayDateKey(selectedDueDateAt)}"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedDueDateAt == null,
                onClick = { onSelectDueDateAt(null) },
                label = { Text("بدون") },
                modifier = Modifier.testTag("${testTagPrefix}_none")
            )
            FilterChip(
                selected = daysRemaining in 2..4,
                onClick = { onSelectDueDateAt(System.currentTimeMillis() + 3L * dayMs) },
                label = { Text("3 أيام") },
                modifier = Modifier.testTag("${testTagPrefix}_3d")
            )
            FilterChip(
                selected = daysRemaining in 6..8,
                onClick = { onSelectDueDateAt(System.currentTimeMillis() + 7L * dayMs) },
                label = { Text("أسبوع") },
                modifier = Modifier.testTag("${testTagPrefix}_7d")
            )
            FilterChip(
                selected = daysRemaining != null && daysRemaining >= 25,
                onClick = { onSelectDueDateAt(System.currentTimeMillis() + 30L * dayMs) },
                label = { Text("شهر") },
                modifier = Modifier.testTag("${testTagPrefix}_30d")
            )
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun SkeletonLoadingCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .alpha(alpha),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Spacer(Modifier.height(92.dp))
    }
}

object BiometricAuthHelper {
    fun canUseBiometric(activity: FragmentActivity): Boolean {
        val bm = BiometricManager.from(activity)
        return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "تأكيد الهوية بالبصمة",
        subtitle: String = "متجر خردوات المامو — دخول المدير",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("استخدام رمز PIN")
            .build()
        prompt.authenticate(info)
    }
}
