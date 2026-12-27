package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.StressTestBenchmarks
import com.example.data.local.StressTestPreset
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.StressTestUiState
import java.util.Locale

@Composable
fun StressTestAdminSection(
    uiState: StressTestUiState,
    onSelectPreset: (StressTestPreset) -> Unit,
    onStartTest: (StressTestPreset) -> Unit,
    onCancelRun: () -> Unit,
    onRunBenchmarks: () -> Unit,
    onClearStressData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    var showConfirmDelete by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.testTag("stress_test_admin_section"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "stress_warning_banner") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "أداة مخصصة للمالك فقط لقياس سرعة التطبيق عند أحجام بيانات كبيرة. تُوسم جميع السجلات التجريبية تلقائياً ويمكن حذفها بضغطة واحدة دون المساس ببيانات المتجر الحقيقية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        item(key = "stress_db_overview") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("الوضع الحالي لقاعدة البيانات", fontWeight = FontWeight.ExtraBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StressMetricBox(
                            label = "أصناف الاختبار",
                            value = formatInt(uiState.counts.stressProducts),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        StressMetricBox(
                            label = "فواتير الاختبار",
                            value = formatInt(uiState.counts.stressInvoices),
                            color = HeroOrangeCta,
                            modifier = Modifier.weight(1f)
                        )
                        StressMetricBox(
                            label = "حجم القاعدة",
                            value = formatMb(uiState.counts.dbSizeBytes),
                            color = DeepEmeraldAction,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "الإجمالي الكلي في القاعدة: ${formatInt(uiState.counts.totalCategoriesInDb)} تصنيف (${formatInt(uiState.counts.stressCategories)} اختبار) • ${formatInt(uiState.counts.totalProductsInDb)} صنف • ${formatInt(uiState.counts.totalInvoicesInDb)} فاتورة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "stress_presets") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("اختر حجم اختبار التحمل", fontWeight = FontWeight.ExtraBold)
                    StressTestPreset.entries.forEach { preset ->
                        val isSelected = uiState.selectedPreset == preset
                        Surface(
                            onClick = { onSelectPreset(preset) },
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("stress_preset_${preset.name.lowercase(Locale.US)}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = preset.labelAr,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = preset.subtitleAr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Text(
                                        text = "محدد",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onStartTest(uiState.selectedPreset) },
                        enabled = !uiState.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("stress_test_start_btn")
                    ) {
                        if (uiState.isRunning) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("جاري تنفيذ الاختبار...")
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "بدء اختبار التحمل (${uiState.selectedPreset.labelAr})",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item(key = "stress_progress") {
            AnimatedVisibility(visible = uiState.progress != null) {
                val p = uiState.progress ?: return@AnimatedVisibility
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stress_test_progress_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(p.phaseAr, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { p.fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (uiState.isRunning) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${(p.fraction * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = onCancelRun,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stress_test_cancel_btn")
                                ) {
                                    Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إيقاف")
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "stress_status") {
            val msg = uiState.errorMessage ?: uiState.statusMessage
            AnimatedVisibility(visible = !msg.isNullOrBlank()) {
                val isErr = !uiState.errorMessage.isNullOrBlank()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stress_test_status_banner")
                ) {
                    Text(
                        text = msg.orEmpty(),
                        color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        uiState.benchmarks?.let { bench ->
            item(key = "stress_benchmarks") {
                StressBenchmarksCard(benchmarks = bench, borderColor = ext.cardBorder)
            }
        }

        item(key = "stress_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRunBenchmarks,
                    enabled = !uiState.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("stress_test_benchmark_btn")
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("قياس السرعة")
                }

                OutlinedButton(
                    onClick = { showConfirmDelete = true },
                    enabled = !uiState.isBusy && uiState.counts.hasStressData,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (!uiState.isBusy && uiState.counts.hasStressData) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("stress_test_clear_btn")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حذف الاختبار")
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            modifier = Modifier.testTag("stress_test_clear_confirm_dialog"),
            title = { Text("حذف بيانات الاختبار فقط؟", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "سيتم حذف ${formatInt(uiState.counts.stressCategories)} تصنيف و${formatInt(uiState.counts.stressProducts)} صنف و${formatInt(uiState.counts.stressInvoices)} فاتورة اختبار نهائياً، مع الإبقاء على بيانات المتجر الحقيقية كما هي."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        onClearStressData()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("stress_test_clear_confirm_btn")
                ) {
                    Text("تأكيد الحذف")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmDelete = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun StressBenchmarksCard(
    benchmarks: StressTestBenchmarks,
    borderColor: Color
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stress_test_benchmarks_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Speed, contentDescription = null, tint = DeepEmeraldAction)
                Text("نتائج قياس الأداء الحقيقي", fontWeight = FontWeight.ExtraBold)
            }
            if (benchmarks.insertDurationMs > 0L) {
                BenchmarkRow("زمن الإدخال الكامل", String.format(Locale.US, "%.2f ثانية", benchmarks.insertDurationMs / 1000.0))
            }
            BenchmarkRow("استعلام عدّ الأصناف", "${benchmarks.productCountMs} ms")
            BenchmarkRow("بحث LIKE عن «برغي» (${benchmarks.productsFoundInSearch} نتيجة)", "${benchmarks.productSearchMs} ms")
            BenchmarkRow("بحث FTS4 فوري في الأصناف", "${benchmarks.ftsProductSearchMs} ms")
            BenchmarkRow("بحث FTS4 فوري في التصنيفات", "${benchmarks.ftsCategorySearchMs} ms")
            BenchmarkRow("بحث FTS4 فوري في الفواتير", "${benchmarks.ftsInvoiceSearchMs} ms")
            BenchmarkRow("صفحة التصنيفات (60 تصنيف)", "${benchmarks.pagedCategoriesMs} ms")
            BenchmarkRow("صفحة الفواتير (50 فاتورة)", "${benchmarks.recentInvoicesMs} ms")
            BenchmarkRow("بناء الملخصات اليومية (Rollup)", "${benchmarks.rollupBuildMs} ms")
            BenchmarkRow("ملخص الرئيسية المدمج (ماضي + يوم)", "${benchmarks.mergedDashboardMs} ms")
            BenchmarkRow("جمع إجمالي المبيعات", "${benchmarks.invoiceSumMs} ms")
            HorizontalDivider()
            BenchmarkRow("حجم قاعدة البيانات", formatMb(benchmarks.dbSizeBytes))
        }
    }
}

@Composable
private fun BenchmarkRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StressMetricBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.1f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(value, fontWeight = FontWeight.ExtraBold, color = color, style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatInt(value: Int): String = String.format(Locale.US, "%,d", value)

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
