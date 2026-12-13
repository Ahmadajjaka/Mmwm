package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.images.BatchImageOptimizationSummary
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CompactionResultSummary
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.StorageUsageSnapshot
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageCompressionScreen(
    usage: StorageUsageSnapshot?,
    lastResult: CompactionResultSummary?,
    sqliteHealth: SqliteHealthReport?,
    prefs: AppPreferences,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCompactDatabase: () -> Unit,
    onPurgeTempFiles: () -> Unit,
    onToggleGzipCompression: (Boolean) -> Unit,
    onOpenBackupScreen: () -> Unit,
    productImagesStats: Pair<Int, Long> = 0 to 0L,
    lastImageBatchSummary: BatchImageOptimizationSummary? = null,
    onOptimizeProductImages: (Boolean) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) {
        onRefresh()
    }

    val ext = LocalMamoColors.current
    val digits = prefs.digitStyle

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ضغط البيانات وتحسين الأداء") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("storage_compression_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !isBusy, modifier = Modifier.testTag("storage_refresh_btn")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "تحديث القياس")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("storage_compression_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isBusy) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            // 1) Navy Storage Overview Hero Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B344D)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Speed, contentDescription = null, tint = ext.limeGreen, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "استهلاك مساحة متجر المامو",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp
                                )
                            }
                            StatusPill(
                                label = "ضغط آمن 100%",
                                containerColor = ext.limeGreen.copy(alpha = 0.22f),
                                contentColor = ext.limeGreen
                            )
                        }

                        if (usage == null) {
                            Text("جاري قياس حجم القاعدة والملفات المؤقتة...", color = Color.White.copy(alpha = 0.8f))
                        } else {
                            val dbKb = usage.dbTotalBytes / 1024.0
                            val backupsMb = usage.backupsBytes / (1024.0 * 1024.0)
                            val tempKb = usage.tempCacheBytes / 1024.0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StorageMetricBox(
                                    title = "قاعدة SQLite",
                                    value = formatSizeLabel(usage.dbTotalBytes, digits),
                                    sub = "WAL: ${formatSizeLabel(usage.walBytes, digits)}",
                                    modifier = Modifier.weight(1f)
                                )
                                StorageMetricBox(
                                    title = "النسخ (${usage.backupsCount})",
                                    value = "${NumberFormatter.formatNumber(backupsMb, 2, digits)} MB",
                                    sub = "مضغوطة: ${usage.compressedBackupsCount}",
                                    modifier = Modifier.weight(1f)
                                )
                                StorageMetricBox(
                                    title = "مؤقتات (${usage.tempFilesCount})",
                                    value = "${NumberFormatter.formatNumber(tempKb, 0, digits)} KB",
                                    sub = "قابلة للتنظيف",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = "المساحة المتاحة على الهاتف: ${NumberFormatter.formatNumber(usage.freeStorageMb, 0, digits)} MB • حجم قاعدة البيانات الفعلي: ${NumberFormatter.formatNumber(dbKb, 1, digits)} KB",
                                color = Color.White.copy(alpha = 0.82f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            val lastSaved = usage.lastCompactionAt
                            if (lastSaved != null) {
                                Text(
                                    text = "آخر ضغط وتنظيف: ${NumberFormatter.formatDateTime(lastSaved, digits)} (توفير ${usage.lastCompactionSavedBytes / 1024} KB)",
                                    color = ext.limeGreen,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Last Run Summary
            if (lastResult != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.profitContainer,
                        border = BorderStroke(1.dp, ext.profit.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storage_last_result_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("اكتمل الضغط والتحسين بنجاح ✓", fontWeight = FontWeight.ExtraBold, color = ext.profit)
                            Text(
                                text = "حجم القاعدة: من ${formatSizeLabel(lastResult.beforeDbBytes, digits)} إلى ${formatSizeLabel(lastResult.afterDbBytes, digits)} • تنظيف ${lastResult.tempFilesDeleted} ملفات مؤقتة (${formatSizeLabel(lastResult.freedTempBytes, digits)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 2) SQLite VACUUM + WAL Checkpoint Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Compress, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("ضغط قاعدة البيانات (VACUUM + WAL)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "يدمج ملف سجل الكتابة المؤقت (WAL) ويعيد ترتيب صفحات SQLite وتحسين الفهارس لتسريع البحث ومنع بطء الهاتف دون حذف أي فاتورة أو صنف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onCompactDatabase,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("storage_compact_vacuum_btn")
                        ) {
                            Icon(Icons.Filled.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ضغط القاعدة وتنظيف المؤقتات الآن", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3) GZIP Backup Compression Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.FolderZip, contentDescription = null, tint = ext.profit)
                                Spacer(Modifier.width(8.dp))
                                Text("ضغط النسخ الاحتياطية بصيغة GZIP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Switch(
                                checked = prefs.compressLocalBackups,
                                onCheckedChange = onToggleGzipCompression,
                                modifier = Modifier.testTag("storage_gzip_switch")
                            )
                        }
                        Text(
                            "يضغط النسخ المحلية التلقائية واليدوية (.db.gz) وملفات التصدير (.json.gz) لتقليص الحجم بنسبة 65%–80% مع فحص السلامة الكامل والاستعادة التلقائية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        OutlinedButton(
                            onClick = onOpenBackupScreen,
                            modifier = Modifier.fillMaxWidth().testTag("storage_open_backup_btn")
                        ) {
                            Text("فتح إدارة النسخ الاحتياطي والاستعادة")
                        }
                    }
                }
            }

            // 4) Temporary Export & Staging Cache Cleaner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = ext.warning)
                            Spacer(Modifier.width(8.dp))
                            Text("تنظيف الملفات المؤقتة ومخلفات التصدير", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "يزيل ملفات PDF وExcel المؤقتة الخاصة بالمشاركة وملفات الفحص المؤقتة دون المساس ببيانات المتجر أو النسخ الاحتياطية المحفوظة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onPurgeTempFiles,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("storage_purge_temp_btn")
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            val countText = usage?.let { " (${it.tempFilesCount} ملف • ${formatSizeLabel(it.tempCacheBytes, digits)})" }.orEmpty()
                            Text("تنظيف المؤقتات الآن$countText")
                        }
                    }
                }
            }

            // 5) Product Images WebP + WhiteBG (WYBG) Compression Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = ext.profit)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "ضغط صور المنتجات (WebP) + WhiteBG",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            StatusPill(
                                label = "${productImagesStats.first} صورة • ${formatSizeLabel(productImagesStats.second, digits)}",
                                containerColor = ext.profitContainer,
                                contentColor = ext.profit
                            )
                        }
                        Text(
                            "يحوّل صور الأصناف إلى صيغة WebP خفيفة المساحة دون التأثير على وضوح الأداة، ويزيل الخلفية إلى أبيض ناصع (#FFFFFF - WhiteBG) لتبدو البطاقات كمتجر احترافي.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (lastImageBatchSummary != null) {
                            Text(
                                text = "آخر دفعة: ${lastImageBatchSummary.optimizedCount} صورة محسّنة • توفير ${formatSizeLabel(lastImageBatchSummary.savedBytes, digits)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.profit,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onOptimizeProductImages(true) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("storage_optimize_images_wybg_btn")
                            ) {
                                Text("ضغط WebP + WhiteBG", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onOptimizeProductImages(false) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("storage_optimize_images_webp_btn")
                            ) {
                                Text("ضغط WebP فقط")
                            }
                        }
                    }
                }
            }

            if (sqliteHealth != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("نتيجة فحص السلامة السريع", fontWeight = FontWeight.Bold)
                            Text(
                                "${sqliteHealth.integrityMessage} • ${NumberFormatter.formatNumber(sqliteHealth.totalRecords.toDouble(), 0, digits)} سجل نشط",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageMetricBox(
    title: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.12f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f))
        }
    }
}

private fun formatSizeLabel(bytes: Long, digits: com.example.domain.model.DigitStyle): String {
    return if (bytes >= 1024L * 1024L) {
        "${NumberFormatter.formatNumber(bytes / (1024.0 * 1024.0), 2, digits)} MB"
    } else {
        "${NumberFormatter.formatNumber((bytes / 1024.0).coerceAtLeast(0.0), 1, digits)} KB"
    }
}
