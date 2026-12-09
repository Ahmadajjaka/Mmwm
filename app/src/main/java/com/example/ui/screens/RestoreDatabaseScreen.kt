package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.BackupFileInspection
import com.example.domain.model.LocalBackupEntry
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.DashboardUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestoreDatabaseScreen(
    dashboardState: DashboardUiState,
    prefs: AppPreferences,
    isBusy: Boolean,
    onBack: () -> Unit,
    onInspectSafUri: (android.net.Uri) -> Unit,
    onInspectEntry: (LocalBackupEntry) -> Unit,
    onConfirmRestore: (BackupFileInspection) -> Unit,
    onClearInspection: () -> Unit,
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    var showConfirmRestoreDialog by remember { mutableStateOf(false) }
    var showPinRestoreDialog by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onInspectSafUri(uri)
        }
    }

    val inspection = dashboardState.inspectedBackup

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("استعادة قاعدة البيانات") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("restore_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("restore_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBusy || dashboardState.isInspectingBackup) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("استيراد وفحص ملف قاعدة بيانات محلي (.db)", fontWeight = FontWeight.Bold)
                        Text(
                            "قبل استبدال قاعدة البيانات الحية، يقوم التطبيق بفحص سلامة الملف (PRAGMA integrity_check) وتوافق البنية والإصدار، ثم يحفظ نسخة أمان تلقائية لبياناتك الحالية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = !isBusy && !dashboardState.isInspectingBackup,
                            modifier = Modifier.fillMaxWidth().testTag("restore_pick_external_db_btn")
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("اختيار ملف .db من الهاتف أو البطاقة الخارجية")
                        }
                    }
                }
            }

            if (inspection != null) {
                val isValid = inspection.integrityOk && inspection.schemaCompatible
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("restore_inspection_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isValid) ext.profitContainer.copy(alpha = 0.45f) else ext.lossContainer.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(1.5.dp, if (isValid) ext.profit else ext.loss)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        if (isValid) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (isValid) ext.profit else ext.loss
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = inspection.fileName,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusPill(
                                    label = if (isValid) "صالح للاستعادة" else "ملف غير صالح",
                                    containerColor = if (isValid) ext.profitContainer else ext.lossContainer,
                                    contentColor = if (isValid) ext.profit else ext.loss
                                )
                            }

                            HorizontalDivider()
                            val sizeKb = (inspection.sizeBytes / 1024).coerceAtLeast(1)
                            Text("الحجم: $sizeKb KB • التاريخ: ${NumberFormatter.formatDateTime(inspection.modifiedAt, prefs.digitStyle)}", style = MaterialTheme.typography.bodySmall)
                            Text("نتيجة فحص السلامة: ${inspection.integrityMessage}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "الإصدار: v${inspection.userVersion} (المطلوب حتى v${inspection.expectedVersion}) • الجداول: ${inspection.tablesPresentCount}/${inspection.requiredTablesCount} • السجلات: ${NumberFormatter.formatNumber(inspection.recordCount.toDouble(), 0, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelLarge
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = onClearInspection,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("إلغاء الفحص")
                                }
                                Button(
                                    onClick = { showConfirmRestoreDialog = true },
                                    enabled = isValid && !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.forestGreen),
                                    modifier = Modifier.weight(1f).testTag("restore_confirm_action_btn")
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تأكيد الاستعادة")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "أو اختر من النسخ الاحتياطية المحفوظة للفحص والاستعادة (${dashboardState.localBackupEntries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (dashboardState.localBackupEntries.isEmpty()) {
                item {
                    Text(
                        "لا توجد نسخ محلية متاحة حالياً. يمكنك اختيار ملف .db يدوياً من الزر أعلاه.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(dashboardState.localBackupEntries, key = { "restore_${it.isSaf}_${it.uriStringOrPath}" }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspectEntry(entry) }
                            .testTag("restore_entry_${entry.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val src = if (entry.isSaf) "SAF الخارجي" else "مجلد التطبيق"
                                val sizeKb = (entry.sizeBytes / 1024).coerceAtLeast(1)
                                Text(
                                    "$src • $sizeKb KB • ${NumberFormatter.formatDateTime(entry.lastModified, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { onInspectEntry(entry) },
                                enabled = !isBusy && !dashboardState.isInspectingBackup
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("فحص ومعاينة")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmRestoreDialog && inspection != null) {
        AlertDialog(
            onDismissRequest = { showConfirmRestoreDialog = false },
            modifier = Modifier.testTag("restore_final_confirm_dialog"),
            title = { Text("تأكيد استعادة قاعدة البيانات") },
            text = {
                Text(
                    "سيتم أخذ نسخة أمان تلقائية لقاعدة البيانات الحالية أولاً، ثم استبدالها بالملف (${inspection.fileName}) المحتوي على ${NumberFormatter.formatNumber(inspection.recordCount.toDouble(), 0, prefs.digitStyle)} سجل وإعادة تشغيل التطبيق. هل تريد المتابعة؟"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmRestoreDialog = false
                        if (onVerifyAdminPin != null) {
                            showPinRestoreDialog = true
                        } else {
                            onConfirmRestore(inspection)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.forestGreen),
                    modifier = Modifier.testTag("restore_final_confirm_btn")
                ) { Text("استعادة الآن") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRestoreDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showPinRestoreDialog && inspection != null && onVerifyAdminPin != null) {
        com.example.ui.components.AdminPinVerificationDialog(
            title = "تحقق المدير للاستعادة",
            actionDescription = "استبدال قاعدة البيانات الحية بالنسخة (${inspection.fileName}) يتطلب رمز PIN المدير.",
            onVerifyPin = { pin -> onVerifyAdminPin(pin, "استعادة قاعدة البيانات: ${inspection.fileName}") },
            onVerified = {
                showPinRestoreDialog = false
                onConfirmRestore(inspection)
            },
            onDismiss = { showPinRestoreDialog = false }
        )
    }
}
