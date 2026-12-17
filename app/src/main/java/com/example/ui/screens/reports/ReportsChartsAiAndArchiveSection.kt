package com.example.ui.screens.reports

import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.core.printing.MamoInvoiceArtRenderer
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.ChartDataPoint
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.theme.ExecutiveNavy
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.AdvisorChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun ComprehensiveChartsSection(
    report: ComprehensiveFinancialReport,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    canViewCostPrice: Boolean
) {
    val charts = report.charts
    val colors = LocalMamoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChartCard(title = "1. المبيعات مقابل المشتريات") {
            DualBarComparisonChart(
                points = charts.salesVsPurchases,
                primaryColor = colors.profit,
                secondaryColor = Color(0xFF38BDF8),
                primaryLabel = "مبيعات",
                secondaryLabel = "مشتريات",
                digitStyle = digitStyle
            )
        }

        if (canViewProfits) {
            ChartCard(title = "2. الربح النقدي المحقق مقابل صافي الربح") {
                DualBarComparisonChart(
                    points = charts.grossVsNetProfit,
                    primaryColor = ExecutiveGold,
                    secondaryColor = colors.profit,
                    primaryLabel = "الربح النقدي المحقق",
                    secondaryLabel = "صافي الربح النقدي",
                    digitStyle = digitStyle
                )
            }
        }

        ChartCard(title = "3. توزيع المصاريف والسحوبات") {
            DonutDistributionChart(points = charts.expensesDistribution, digitStyle = digitStyle)
        }

        ChartCard(title = "4. التدفق النقدي الداخل مقابل الخارج") {
            SingleBarChart(
                points = charts.cashInVsOut,
                barColors = listOf(colors.profit, colors.loss, ExecutiveGold),
                digitStyle = digitStyle
            )
        }

        if (canViewCostPrice) {
            ChartCard(title = "5. قيمة المخزون حسب التصنيف") {
                SingleBarChart(
                    points = charts.inventoryByCategory,
                    barColors = listOf(Color(0xFF38BDF8), ExecutiveGold, colors.profit, colors.warning),
                    digitStyle = digitStyle
                )
            }
        }

        ChartCard(title = "6. أعلى المنتجات مبيعاً") {
            SingleBarChart(
                points = charts.topProductsSales,
                barColors = listOf(ExecutiveGold, Color(0xFF60A5FA), colors.profit),
                digitStyle = digitStyle
            )
        }

        if (canViewProfits) {
            ChartCard(title = "7. تطور الأرباح النقدية الشهرية (آخر 6 أشهر)") {
                LineTrendChart(
                    points = charts.monthlyProfitTrend,
                    lineColor = ExecutiveGold,
                    secondaryLineColor = Color(0xFF38BDF8),
                    digitStyle = digitStyle
                )
            }
        }

        ChartCard(title = "8. ديون الزبائن لنا مقابل ديون الموردين علينا") {
            SingleBarChart(
                points = charts.receivablesVsPayables,
                barColors = listOf(colors.warning, colors.loss),
                digitStyle = digitStyle
            )
        }
    }
}

@Composable
private fun ChartCard(
    title: String,
    content: @Composable () -> Unit
) {
    ReportSummaryCard(title = title, content = content)
}

@Composable
private fun DualBarComparisonChart(
    points: List<ChartDataPoint>,
    primaryColor: Color,
    secondaryColor: Color,
    primaryLabel: String,
    secondaryLabel: String,
    digitStyle: DigitStyle
) {
    if (points.isEmpty()) {
        Text("لا توجد بيانات كافية لعرض الرسم البياني.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val maxVal = max(1.0, points.maxOf { max(it.primaryValue, it.secondaryValue) })
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(primaryColor, primaryLabel)
        LegendDot(secondaryColor, secondaryLabel)
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(145.dp)
            .padding(top = 8.dp)
    ) {
        val groupW = size.width / points.size.coerceAtLeast(1)
        val barW = (groupW * 0.28f).coerceAtLeast(8f)
        val usableH = size.height - 14f
        points.forEachIndexed { idx, pt ->
            val centerX = groupW * idx + groupW * 0.5f
            val h1 = ((pt.primaryValue.coerceAtLeast(0.0) / maxVal) * usableH).toFloat()
            val h2 = ((pt.secondaryValue.coerceAtLeast(0.0) / maxVal) * usableH).toFloat()
            drawRoundRect(
                color = primaryColor,
                topLeft = Offset(centerX - barW - 2f, size.height - h1),
                size = Size(barW, h1.coerceAtLeast(2f)),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = secondaryColor,
                topLeft = Offset(centerX + 2f, size.height - h2),
                size = Size(barW, h2.coerceAtLeast(2f)),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        points.takeLast(4).forEach { pt ->
            Text(
                "${pt.label}: ${NumberFormatter.formatNumber(pt.primaryValue, 0, digitStyle)}$",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SingleBarChart(
    points: List<ChartDataPoint>,
    barColors: List<Color>,
    digitStyle: DigitStyle
) {
    if (points.isEmpty()) {
        Text("لا توجد بيانات كافية حالياً.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val maxVal = max(1.0, points.maxOf { it.primaryValue })
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        points.forEachIndexed { idx, pt ->
            val color = barColors[idx % barColors.size]
            val ratio = (pt.primaryValue.coerceAtLeast(0.0) / maxVal).toFloat().coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(pt.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(NumberFormatter.formatCurrency(pt.primaryValue, CurrencyCode.USD, digitStyle), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
            ) {
                drawRoundRect(
                    color = color.copy(alpha = 0.16f),
                    size = size,
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = color,
                    size = Size(size.width * ratio, size.height),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }
    }
}

@Composable
private fun DonutDistributionChart(
    points: List<ChartDataPoint>,
    digitStyle: DigitStyle
) {
    val nonZero = points.filter { it.primaryValue > 0.0 }
    if (nonZero.isEmpty()) {
        Text("لا توجد مصاريف أو سحوبات مسجلة في هذه الفترة.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val total = nonZero.sumOf { it.primaryValue }.coerceAtLeast(1.0)
    val palette = listOf(
        ExecutiveGold, Color(0xFF38BDF8), Color(0xFF22C55E), Color(0xFFF97316),
        Color(0xFFA855F7), Color(0xFFEF4444), Color(0xFF14B8A6), Color(0xFFEAB308), Color(0xFF64748B)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size(110.dp)) {
            var startAngle = -90f
            nonZero.forEachIndexed { idx, pt ->
                val sweep = ((pt.primaryValue / total) * 360.0).toFloat()
                drawArc(
                    color = palette[idx % palette.size],
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = 24f)
                )
                startAngle += sweep
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            nonZero.take(6).forEachIndexed { idx, pt ->
                val pct = (pt.primaryValue / total) * 100.0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(palette[idx % palette.size]))
                    Text(
                        "${pt.label}: ${NumberFormatter.formatPercent(pct, digitStyle)}",
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LineTrendChart(
    points: List<ChartDataPoint>,
    lineColor: Color,
    secondaryLineColor: Color,
    digitStyle: DigitStyle
) {
    if (points.isEmpty()) {
        Text("لا توجد بيانات تاريخية كافية.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val maxVal = max(1.0, points.maxOf { max(it.primaryValue, it.secondaryValue) })
    val minVal = points.minOf { minOf(0.0, it.primaryValue) }
    val span = (maxVal - minVal).coerceAtLeast(1.0)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LegendDot(secondaryLineColor, "المبيعات")
        LegendDot(lineColor, "صافي الربح")
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .padding(vertical = 8.dp)
    ) {
        val count = points.size
        val stepX = if (count > 1) size.width / (count - 1) else size.width
        val pathProfit = Path()
        val pathSales = Path()
        points.forEachIndexed { idx, pt ->
            val x = if (count == 1) size.width * 0.5f else stepX * idx
            val yProfit = size.height - (((pt.primaryValue - minVal) / span) * (size.height - 16f)).toFloat() - 8f
            val ySales = size.height - (((pt.secondaryValue - minVal) / span) * (size.height - 16f)).toFloat() - 8f
            if (idx == 0) {
                pathProfit.moveTo(x, yProfit)
                pathSales.moveTo(x, ySales)
            } else {
                pathProfit.lineTo(x, yProfit)
                pathSales.lineTo(x, ySales)
            }
            drawCircle(lineColor, radius = 5f, center = Offset(x, yProfit))
            drawCircle(secondaryLineColor, radius = 4f, center = Offset(x, ySales))
        }
        drawPath(pathSales, secondaryLineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        drawPath(pathProfit, lineColor, style = Stroke(width = 4.5f, cap = StrokeCap.Round))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        points.forEach { pt ->
            Text(
                "${pt.label}\n${NumberFormatter.formatNumber(pt.primaryValue, 0, digitStyle)}$",
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun LazyListScope.localSmartAdvisorItems(
    report: ComprehensiveFinancialReport,
    messages: List<AdvisorChatMessage>,
    isAdvisorThinking: Boolean,
    input: String,
    onInputChange: (String) -> Unit,
    onSendQuestion: (String) -> Unit,
    activeModelName: String? = null,
    downloadedModelsCount: Int = 0,
    streamingText: String = "",
    isGeneratingLlm: Boolean = false,
    onStopGeneration: () -> Unit = {},
    onOpenModelManager: () -> Unit = {}
) {
    item(key = "advisor_header_and_insights") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ExecutiveCharcoal,
                border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = ExecutiveGold)
                            Text("المستشار المحاسبي المحلي الذكي", color = ExecutiveGoldSoft, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenModelManager,
                            border = BorderStroke(1.dp, ExecutiveGold),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("reports_advisor_models_btn")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = ExecutiveGoldSoft, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (downloadedModelsCount > 0) "النماذج ($downloadedModelsCount)" else "تحميل نموذج",
                                color = ExecutiveGoldSoft,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.OfflineBolt, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(16.dp))
                        Text(
                            text = if (!activeModelName.isNullOrBlank()) {
                                "نشط: $activeModelName • 100% محلي دون إنترنت"
                            } else {
                                "يعمل 100% محلياً من قاعدة SQLite دون إنترنت أو Gemini API"
                            },
                            color = Color(0xFF4ADE80),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (report.smartInsights.isNotEmpty()) {
                ReportSummaryCard(title = "مؤشرات ذكية مستخلصة تلقائياً") {
                    report.smartInsights.forEach { insight ->
                        Text("• $insight", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Text("أسئلة سريعة مقترحة:", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(MamoLocalAdvisorEngine.suggestedQuestions) { idx, q ->
                    FilterChip(
                        selected = false,
                        enabled = !isAdvisorThinking,
                        onClick = { onSendQuestion(q) },
                        label = { Text(q, fontSize = 11.sp) },
                        modifier = Modifier.testTag("advisor_quick_q_$idx")
                    )
                }
            }
        }
    }

    items(items = messages, key = { it.id }) { msg ->
        val align = if (msg.isUser) Alignment.End else Alignment.Start
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (msg.isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else ExecutiveGold.copy(alpha = 0.35f)),
                modifier = Modifier.widthIn(max = 520.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!msg.isUser && !msg.modelUsed.isNullOrBlank()) {
                        Text(
                            text = msg.modelUsed,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = msg.text,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp
                    )
                    if (!msg.isUser && !msg.groundingSummary.isNullOrBlank()) {
                        Text(
                            text = msg.groundingSummary,
                            fontSize = 10.sp,
                            color = Color(0xFF15803D)
                        )
                    }
                }
            }
        }
    }

    if (isAdvisorThinking) {
        item(key = "advisor_thinking_indicator") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isGeneratingLlm) "يكتب النموذج المحلي الآن..." else "جاري تحليل البيانات المحاسبية والمخزون في الخلفية...",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (isGeneratingLlm) {
                        OutlinedButton(onClick = onStopGeneration, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Icon(Icons.Filled.Stop, contentDescription = "إيقاف", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إيقاف", fontSize = 11.sp)
                        }
                    }
                }
                if (streamingText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "$streamingText ▌",
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    item(key = "advisor_input_bar") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                placeholder = { Text("اسأل المستشار عن الأرباح، الكاش، الديون، الراكد...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("advisor_question_input")
            )
            Button(
                enabled = !isAdvisorThinking && input.isNotBlank(),
                onClick = {
                    if (input.isNotBlank()) {
                        onSendQuestion(input)
                        onInputChange("")
                    }
                },
                modifier = Modifier.testTag("advisor_send_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال السؤال")
            }
        }
    }
}

@Composable
fun LocalSmartAdvisorSection(
    report: ComprehensiveFinancialReport,
    messages: List<AdvisorChatMessage>,
    onSendQuestion: (String) -> Unit,
    isAdvisorThinking: Boolean = false
) {
    var input by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ExecutiveCharcoal,
            border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Psychology, contentDescription = null, tint = ExecutiveGold)
                    Text("المستشار المحاسبي المحلي الذكي", color = ExecutiveGoldSoft, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.OfflineBolt, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(16.dp))
                    Text(
                        "يعمل 100% محلياً من قاعدة SQLite دون إنترنت أو Gemini API",
                        color = Color(0xFF4ADE80),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (report.smartInsights.isNotEmpty()) {
            ReportSummaryCard(title = "مؤشرات ذكية مستخلصة تلقائياً") {
                report.smartInsights.forEach { insight ->
                    Text("• $insight", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Text("أسئلة سريعة مقترحة:", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(MamoLocalAdvisorEngine.suggestedQuestions) { idx, q ->
                FilterChip(
                    selected = false,
                    enabled = !isAdvisorThinking,
                    onClick = { onSendQuestion(q) },
                    label = { Text(q, fontSize = 11.sp) },
                    modifier = Modifier.testTag("advisor_quick_q_$idx")
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            messages.forEach { msg ->
                val align = if (msg.isUser) Alignment.End else Alignment.Start
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (msg.isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else ExecutiveGold.copy(alpha = 0.35f)),
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Text(
                            text = msg.text,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        if (isAdvisorThinking) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("اسأل المستشار عن الأرباح، الكاش، الديون، الراكد...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("advisor_question_input")
            )
            Button(
                enabled = !isAdvisorThinking && input.isNotBlank(),
                onClick = {
                    if (input.isNotBlank()) {
                        onSendQuestion(input)
                        input = ""
                    }
                },
                modifier = Modifier.testTag("advisor_send_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال السؤال")
            }
        }
    }
}

@Composable
fun MonthlyArchivesSection(
    archives: List<MonthlyReportArchiveEntity>,
    digitStyle: DigitStyle,
    canViewProfits: Boolean,
    isAdmin: Boolean,
    onSaveArchive: () -> Unit,
    onOpenArchive: (MonthlyReportArchiveEntity) -> Unit,
    onDeleteArchive: (String) -> Unit
) {
    val colors = LocalMamoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(title = "أرشيف التقارير الشهرية والمعتمدة (${archives.size})") {
            Button(
                onClick = onSaveArchive,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("archive_current_report_btn")
            ) {
                Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("حفظ تقرير الفترة الحالية في الأرشيف")
            }

            if (archives.isEmpty()) {
                Text(
                    "لا توجد تقارير مؤرشفة بعد. احفظ تقريراً للرجوع إليه وطباعته بالتصميم الرسمي المعتمد في أي وقت.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                archives.forEach { arch ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenArchive(arch) }
                            .testTag("archive_item_${arch.periodKey}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(arch.title, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                                Text(
                                    "المبيعات: ${NumberFormatter.formatCurrency(arch.totalSalesUsd, CurrencyCode.USD, digitStyle)} • ${if (canViewProfits) "صافي الربح: ${NumberFormatter.formatCurrency(arch.netProfitUsd, CurrencyCode.USD, digitStyle)}" else ""}",
                                    fontSize = 11.5.sp,
                                    color = colors.profit
                                )
                                Text(
                                    "بواسطة ${arch.createdByUserName} • ${NumberFormatter.formatDateTime(arch.createdAt, digitStyle)}",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin) {
                                IconButton(onClick = { onDeleteArchive(arch.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف الأرشيف", tint = colors.loss)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * عارض التقرير المؤرشف بتصميم الفاتورة الرسمية المعتمد لمتجر خردوات المامو
 * (الشعار الهندسي، الأمواج الزرقاء والذهبية، الجداول الكحلية، والختم الرسمي الأزرق المقوّس).
 */
@Composable
fun OfficialArchivedReportViewerDialog(
    archive: MonthlyReportArchiveEntity,
    parsedReport: ComprehensiveFinancialReport?,
    prefs: AppPreferences,
    canViewProfits: Boolean,
    canViewCostPrice: Boolean,
    onExportPdf: () -> Unit,
    onPrintA4: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cairoTypeface = remember { ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) ?: Typeface.DEFAULT }
    val d = prefs.digitStyle
    val logoBitmap = remember {
        createBitmap(180, 180).apply {
            val c = android.graphics.Canvas(this)
            MamoInvoiceArtRenderer.drawMamoHouseLogo(c, 10f, 10f, 160f)
        }.asImageBitmap()
    }
    val stampBitmap = remember(prefs.storeName, prefs.storeSubtitle, prefs.storeAddress) {
        createBitmap(260, 260).apply {
            val c = android.graphics.Canvas(this)
            MamoInvoiceArtRenderer.drawCurvedOfficialBlueStamp(
                canvas = c,
                cx = 130f,
                cy = 130f,
                radius = 106f,
                storeName = prefs.storeName.ifBlank { "متجر خردوات المامو" },
                subtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
                address = prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
                cairoTypeface = cairoTypeface
            )
        }.asImageBitmap()
    }
    val df = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFFAFBFD),
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 640.dp)
                .padding(vertical = 10.dp)
                .testTag("official_archive_viewer_dialog")
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ExecutiveNavy)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("التقرير المعتمد — ${archive.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Official Header Banner matching MAMO Invoice
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(
                                    prefs.storeName.ifBlank { "متجر خردوات المامو" },
                                    color = ExecutiveNavy,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 19.sp
                                )
                                Text(
                                    prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" },
                                    color = Color(0xFFFF6A1A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                                Surface(
                                    color = ExecutiveNavy,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Text(
                                        prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Image(
                                bitmap = logoBitmap,
                                contentDescription = "شعار متجر خردوات المامو",
                                modifier = Modifier.size(66.dp)
                            )
                        }

                        // Sweeping Orange & Royal Blue Wave Divider
                        Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
                            val orangePath = Path().apply {
                                moveTo(0f, 2f)
                                quadraticTo(size.width * 0.5f, 16f, size.width, 2f)
                                lineTo(size.width, 9f)
                                quadraticTo(size.width * 0.5f, 20f, 0f, 9f)
                                close()
                            }
                            drawPath(orangePath, Color(0xFFFF6A1A))
                            val navyPath = Path().apply {
                                moveTo(0f, 7f)
                                quadraticTo(size.width * 0.5f, 20f, size.width, 7f)
                                lineTo(size.width, 15f)
                                quadraticTo(size.width * 0.5f, 24f, 0f, 15f)
                                close()
                            }
                            drawPath(navyPath, ExecutiveNavy)
                        }

                        Text(
                            text = "الفترة: ${df.format(Date(archive.periodStartMillis))} — ${df.format(Date(archive.periodEndMillis))}  •  الصرف: ${NumberFormatter.formatNumber(archive.exchangeRate, 0, d)} ل.س",
                            color = ExecutiveNavy,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Official Dark Navy Striped Table
                        val rows = buildList {
                            add("صافي المبيعات" to NumberFormatter.formatDualCurrency(archive.totalSalesUsd, archive.exchangeRate, d))
                            if (parsedReport != null) {
                                val pb = parsedReport.profitBreakdown
                                add("المبيعات النقدية" to NumberFormatter.formatDualCurrency(pb.cashSalesUsd, archive.exchangeRate, d))
                                add("المبيعات الآجلة (الديون)" to NumberFormatter.formatDualCurrency(pb.creditSalesUsd, archive.exchangeRate, d))
                                add("إجمالي المبالغ المحصلة فعلياً" to NumberFormatter.formatDualCurrency(pb.totalCollectedCashUsd, archive.exchangeRate, d))
                                add("ديون العملاء المفتوحة" to NumberFormatter.formatDualCurrency(pb.customerReceivablesUsd, archive.exchangeRate, d))
                                add("الربح المتوقع من غير المحصل" to if (canViewProfits) NumberFormatter.formatDualCurrency(pb.expectedProfitFromUncollectedUsd, archive.exchangeRate, d) else "***")
                            }
                            add("إجمالي المشتريات" to NumberFormatter.formatDualCurrency(archive.totalPurchasesUsd, archive.exchangeRate, d))
                            add("الربح النقدي المحقق فعلياً" to if (canViewProfits) NumberFormatter.formatDualCurrency(archive.grossProfitUsd, archive.exchangeRate, d) else "***")
                            add("المصاريف التشغيلية" to NumberFormatter.formatDualCurrency(archive.operatingExpensesUsd, archive.exchangeRate, d))
                            add("صافي الربح النقدي الحقيقي" to if (canViewProfits) NumberFormatter.formatDualCurrency(archive.netProfitUsd, archive.exchangeRate, d) else "***")
                            add("السحوبات الشخصية" to NumberFormatter.formatDualCurrency(archive.withdrawalsUsd, archive.exchangeRate, d))
                            add("رصيد الصندوق النقدي" to NumberFormatter.formatDualCurrency(archive.cashBalanceUsd, archive.exchangeRate, d))
                            add("قيمة المخزون بالتكلفة" to if (canViewCostPrice) NumberFormatter.formatDualCurrency(archive.inventoryValueUsd, archive.exchangeRate, d) else "***")
                            add("رأس المال الحالي" to NumberFormatter.formatDualCurrency(archive.totalCapitalUsd, archive.exchangeRate, d))
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ExecutiveNavy, RoundedCornerShape(6.dp))
                                .clip(RoundedCornerShape(6.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ExecutiveNavy)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("البند المحاسبي", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                Text("القيمة المعتمدة", color = Color(0xFFE8C973), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                            }
                            rows.forEachIndexed { idx, (lbl, v) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 0) Color(0xFFF5F7FA) else Color.White)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(lbl, color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                    Text(v, color = ExecutiveNavy, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                                }
                            }
                        }

                        if (parsedReport != null && parsedReport.smartInsights.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("ملخص الملاحظات الذكية للفترة:", color = ExecutiveNavy, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                parsedReport.smartInsights.take(4).forEach { ins ->
                                    Text("• $ins", color = Color(0xFF334155), fontSize = 10.5.sp)
                                }
                            }
                        }

                        // Official Curved Blue Stamp & Approval Footer
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                bitmap = stampBitmap,
                                contentDescription = "الختم الرسمي لمتجر خردوات المامو",
                                modifier = Modifier.size(92.dp)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text("أُرشف بواسطة: ${archive.createdByUserName}", color = ExecutiveNavy, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                Text(NumberFormatter.formatDateTime(archive.createdAt, d), color = Color(0xFF475569), fontSize = 10.sp)
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onExportPdf,
                            colors = ButtonDefaults.buttonColors(containerColor = ExecutiveNavy),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("archive_download_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تنزيل PDF")
                        }
                        OutlinedButton(
                            onClick = onPrintA4,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("archive_print_a4_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("طباعة A4")
                        }
                    }
                }
            }
        }
    }
}
