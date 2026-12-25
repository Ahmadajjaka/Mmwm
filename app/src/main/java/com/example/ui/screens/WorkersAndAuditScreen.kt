package com.example.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.ai.AiTaskPreset
import com.example.core.ai.LocalAiGenerationConfig
import com.example.core.ai.LocalLlmRuntimeState
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.ocr.HighAccuracyOcrModelManager
import com.example.core.ocr.HighAccuracyOcrState
import com.example.core.printing.BluetoothPrinterAvailability
import com.example.core.printing.BluetoothPrinterDevice
import com.example.core.security.SecurityCameraCaptureManager
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import com.example.ui.components.AiControlPanel
import com.example.ui.components.secretTripleTapRightSwipe
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.DeepForestHeroEnd
import com.example.ui.theme.DeepForestHeroStart
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.LocalSeasonalThemeSpec
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.BackofficeUiState
import com.google.firebase.auth.FirebaseUser
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Verified


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkersAndAuditScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onCreateWorker: (String, String, WorkerPermissions) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDeleteWorker: (String) -> Unit,
    onUpdateWorker: ((String, WorkerPermissions, String?) -> Unit)? = null,
    onExportDailyOpsPdf: ((String) -> Unit)? = null,
    onExportDailyOpsExcel: ((String) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    var tab by remember { mutableIntStateOf(0) }
    var showAddWorker by remember { mutableStateOf(false) }
    var editingWorker by remember { mutableStateOf<com.example.data.local.entity.UserEntity?>(null) }
    var deletingWorker by remember { mutableStateOf<com.example.data.local.entity.UserEntity?>(null) }
    var selectedAuditUserId by remember { mutableStateOf<String?>(null) }
    var onlyUnusualFilter by remember { mutableStateOf(false) }
    var onlySelectedDayFilter by remember { mutableStateOf(false) }
    var selectedDateKey by remember { mutableStateOf(NumberFormatter.todayDateKey()) }
    var previewPhotoPath by remember { mutableStateOf<String?>(null) }
    var hasCameraPerm by remember { mutableStateOf(SecurityCameraCaptureManager.hasCameraPermission(context)) }
    val auditCameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted || SecurityCameraCaptureManager.hasCameraPermission(context)
    }

    val shiftDateKey: (Int) -> Unit = { days ->
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val parsed = runCatching { fmt.parse(selectedDateKey) }.getOrNull() ?: java.util.Date()
        val cal = java.util.Calendar.getInstance().apply {
            time = parsed
            add(java.util.Calendar.DAY_OF_MONTH, days)
        }
        selectedDateKey = fmt.format(cal.time)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("العمال وسجل التدقيق (Audit Log)") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                }
            )
        },
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(onClick = { showAddWorker = true }, containerColor = MaterialTheme.colorScheme.secondary) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة عامل")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الموظفون والصلاحيات") })
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("سجل التدقيق المحمي (${uiState.auditLogs.size})") },
                    modifier = Modifier.testTag("workers_audit_tab")
                )
            }

            if (tab == 0) {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(uiState.users, key = { it.id }) { u ->
                        val isAdmin = u.role == UserRole.ADMIN.name
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(u.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isAdmin) "المدير العام الوحيد (إدارة أحمد نوار المامو)"
                                        else if (u.isActive) "عامل نشط — صلاحيات محددة"
                                        else "عامل موقوف",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!isAdmin) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (onUpdateWorker != null) {
                                            IconButton(
                                                onClick = { editingWorker = u },
                                                modifier = Modifier.testTag("worker_edit_btn_${u.id}")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = "تعديل صلاحيات العامل")
                                            }
                                        }
                                        Switch(checked = u.isActive, onCheckedChange = { onToggleActive(u.id, it) })
                                        IconButton(
                                            onClick = { deletingWorker = u },
                                            modifier = Modifier.testTag("worker_delete_btn_${u.id}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف العامل", tint = ext.loss)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Daily Employee Operations Report Card & Immutable Audit Log Notice
                val dailyLogs = remember(uiState.auditLogs, selectedDateKey) {
                    uiState.auditLogs.filter { NumberFormatter.todayDateKey(it.createdAt) == selectedDateKey }
                }
                val filteredLogs = remember(uiState.auditLogs, selectedAuditUserId, onlyUnusualFilter, onlySelectedDayFilter, selectedDateKey) {
                    uiState.auditLogs.filter { log ->
                        val matchUser = selectedAuditUserId == null || log.userId == selectedAuditUserId
                        val matchUnusual = !onlyUnusualFilter || log.isUnusual
                        val matchDate = !onlySelectedDayFilter || NumberFormatter.todayDateKey(log.createdAt) == selectedDateKey
                        matchUser && matchUnusual && matchDate
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("audit_logs_list")
                ) {
                    item {
                        val unusualDailyCount = dailyLogs.count { it.isUnusual }
                        val empSummaryLine = dailyLogs
                            .groupBy { it.userName.ifBlank { "النظام" } }
                            .entries
                            .joinToString(" | ") { (empName, empLogs) -> "$empName (${empLogs.size})" }
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("daily_employee_ops_card"),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("تقرير عمليات الموظفين اليومي", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { shiftDateKey(-1) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) { Text("<") }
                                        Text(selectedDateKey, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                        TextButton(
                                            onClick = { shiftDateKey(1) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) { Text(">") }
                                        StatusPill("للقراءة فقط", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(
                                    text = "اليوم: ${NumberFormatter.formatNumber(dailyLogs.size.toDouble(), 0, prefs.digitStyle)} حركات" +
                                        " • غير اعتيادية: ${NumberFormatter.formatNumber(unusualDailyCount.toDouble(), 0, prefs.digitStyle)}" +
                                        if (empSummaryLine.isNotBlank()) " ($empSummaryLine)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                                if (onExportDailyOpsPdf != null || onExportDailyOpsExcel != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        if (onExportDailyOpsPdf != null) {
                                            OutlinedButton(
                                                onClick = { onExportDailyOpsPdf(selectedDateKey) },
                                                modifier = Modifier.weight(1f).testTag("audit_export_daily_pdf_btn")
                                            ) {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("تقرير يومي PDF")
                                            }
                                        }
                                        if (onExportDailyOpsExcel != null) {
                                            OutlinedButton(
                                                onClick = { onExportDailyOpsExcel(selectedDateKey) },
                                                modifier = Modifier.weight(1f).testTag("audit_export_daily_excel_btn")
                                            ) {
                                                Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("تقرير يومي Excel")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!hasCameraPerm && prefs.securityCaptureOnFailedPin) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("audit_camera_permission_card"),
                                border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = ext.warning)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("إذن الكاميرا للتصوير الأمني", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "فعّل إذن الكاميرا ليتم التقاط صورة أمامية تلقائياً عند 3 محاولات دخول خاطئة.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { auditCameraPermLauncher.launch(Manifest.permission.CAMERA) },
                                        modifier = Modifier.testTag("audit_grant_camera_perm_btn")
                                    ) {
                                        Text("تفعيل")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("audit_employee_filter_row")
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedAuditUserId == null,
                                    onClick = { selectedAuditUserId = null },
                                    label = { Text("كل الموظفين") },
                                    modifier = Modifier.testTag("audit_filter_all")
                                )
                            }
                            items(uiState.users, key = { "filter_${it.id}" }) { user ->
                                FilterChip(
                                    selected = selectedAuditUserId == user.id,
                                    onClick = { selectedAuditUserId = user.id },
                                    label = { Text(user.name) },
                                    modifier = Modifier.testTag("audit_filter_user_${user.id}")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = onlyUnusualFilter,
                                    onClick = { onlyUnusualFilter = !onlyUnusualFilter },
                                    label = { Text("غير اعتيادي فقط (${uiState.auditLogs.count { it.isUnusual }})") },
                                    modifier = Modifier.testTag("audit_filter_unusual")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = onlySelectedDayFilter,
                                    onClick = { onlySelectedDayFilter = !onlySelectedDayFilter },
                                    label = { Text("يوم $selectedDateKey فقط") },
                                    modifier = Modifier.testTag("audit_filter_day")
                                )
                            }
                        }
                    }

                    if (filteredLogs.isEmpty()) {
                        item {
                            Text(
                                "لا توجد عمليات مسجلة لهذا الفلتر.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(filteredLogs, key = { it.id }) { log ->
                            val (sevLabel, sevBg, sevFg) = when {
                                log.severity == "CRITICAL" || log.isUnusual -> Triple("غير اعتيادي", ext.lossContainer, ext.loss)
                                log.severity == "WARNING" -> Triple("تنبيه", ext.warningContainer, ext.warning)
                                else -> Triple("اعتيادي", ext.profitContainer, ext.profit)
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("audit_log_item_${log.id}"),
                                border = if (log.isUnusual) BorderStroke(1.dp, ext.loss.copy(alpha = 0.6f)) else null
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(log.userName)
                                                append(" — ")
                                                append(log.actionType)
                                                log.referenceCode?.takeIf { it.isNotBlank() }?.let { append(" ($it)") }
                                            },
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StatusPill(label = sevLabel, containerColor = sevBg, contentColor = sevFg)
                                    }
                                    Text(log.details, style = MaterialTheme.typography.bodySmall)
                                    if (!log.oldValue.isNullOrBlank() || !log.newValue.isNullOrBlank()) {
                                        androidx.compose.material3.Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "التغيير: ${log.oldValue ?: "—"}  ←  ${log.newValue ?: "—"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    if (!log.attachmentPath.isNullOrBlank()) {
                                        SecurityPhotoPreviewBlock(
                                            attachmentPath = log.attachmentPath,
                                            tagPrefix = "audit_log_photo_${log.id}",
                                            onOpenPreview = { previewPhotoPath = it }
                                        )
                                    }
                                    Text(
                                        NumberFormatter.formatDateTime(log.createdAt, prefs.digitStyle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewPhotoPath?.let { path ->
        SecurityPhotoZoomDialog(
            photoPath = path,
            onDismiss = { previewPhotoPath = null }
        )
    }

    if (showAddWorker) {
        var name by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        var canSell by remember { mutableStateOf(true) }
        var canCost by remember { mutableStateOf(false) }
        var canProfit by remember { mutableStateOf(false) }
        var canEdit by remember { mutableStateOf(false) }
        var canCancel by remember { mutableStateOf(false) }
        var canReports by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddWorker = false },
            title = { Text("إضافة عامل جديد") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم العامل *") })
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
                        label = { Text("رمز PIN (4+ أرقام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    PermissionRow("إنشاء فواتير بيع", canSell) { canSell = it }
                    PermissionRow("رؤية سعر الشراء", canCost) { canCost = it }
                    PermissionRow("رؤية الأرباح", canProfit) { canProfit = it }
                    PermissionRow("تعديل الأسعار", canEdit) { canEdit = it }
                    PermissionRow("إلغاء/تعديل الفواتير", canCancel) { canCancel = it }
                    PermissionRow("رؤية التقارير", canReports) { canReports = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && pin.length >= 4) {
                        onCreateWorker(
                            name,
                            pin,
                            WorkerPermissions(canSell, canCost, canProfit, canEdit, canCancel, canReports)
                        )
                        showAddWorker = false
                    }
                }) { Text("إنشاء العامل") }
            },
            dismissButton = { TextButton(onClick = { showAddWorker = false }) { Text("إلغاء") } }
        )
    }

    editingWorker?.let { worker ->
        val existingPerms = remember(worker.id, worker.permissionsJson) {
            runCatching {
                kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                    .decodeFromString(WorkerPermissions.serializer(), worker.permissionsJson)
            }.getOrElse { WorkerPermissions() }
        }
        var newPin by remember { mutableStateOf("") }
        var canSell by remember(worker.id) { mutableStateOf(existingPerms.canCreateSale) }
        var canCost by remember(worker.id) { mutableStateOf(existingPerms.canViewCostPrice) }
        var canProfit by remember(worker.id) { mutableStateOf(existingPerms.canViewProfits) }
        var canEdit by remember(worker.id) { mutableStateOf(existingPerms.canEditPrices) }
        var canCancel by remember(worker.id) { mutableStateOf(existingPerms.canCancelInvoice) }
        var canReports by remember(worker.id) { mutableStateOf(existingPerms.canViewReports) }

        AlertDialog(
            onDismissRequest = { editingWorker = null },
            title = { Text("تعديل صلاحيات: ${worker.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                        label = { Text("رمز PIN جديد (اتركه فارغاً للإبقاء)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("worker_edit_pin_input")
                    )
                    PermissionRow("إنشاء فواتير بيع", canSell) { canSell = it }
                    PermissionRow("رؤية سعر الشراء", canCost) { canCost = it }
                    PermissionRow("رؤية الأرباح", canProfit) { canProfit = it }
                    PermissionRow("تعديل الأسعار", canEdit) { canEdit = it }
                    PermissionRow("إلغاء/تعديل الفواتير", canCancel) { canCancel = it }
                    PermissionRow("رؤية التقارير", canReports) { canReports = it }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateWorker?.invoke(
                            worker.id,
                            WorkerPermissions(canSell, canCost, canProfit, canEdit, canCancel, canReports),
                            newPin.trim().takeIf { it.isNotBlank() }
                        )
                        editingWorker = null
                    },
                    modifier = Modifier.testTag("worker_edit_save_btn")
                ) { Text("حفظ التعديل") }
            },
            dismissButton = { TextButton(onClick = { editingWorker = null }) { Text("إلغاء") } }
        )
    }

    deletingWorker?.let { worker ->
        com.example.ui.components.SensitiveDoubleConfirmDialog(
            title = "تأكيد حذف العامل",
            message = "هل تريد حذف حساب العامل (${worker.name})؟ سيبقى سجل عملياته التاريخية محفوظاً في سجل التدقيق.",
            confirmLabel = "تأكيد الحذف",
            onConfirm = {
                onDeleteWorker(worker.id)
                deletingWorker = null
            },
            onDismiss = { deletingWorker = null }
        )
    }
}

@Composable
private fun PermissionRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}



