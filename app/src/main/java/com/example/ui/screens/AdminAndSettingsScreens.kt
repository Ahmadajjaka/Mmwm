package com.example.ui.screens

import android.Manifest
import android.os.Build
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.notifications.LocalAlertNotifier
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.BackofficeUiState
import com.google.firebase.auth.FirebaseUser

enum class MoreSubScreen {
    MENU, COMPREHENSIVE_REPORTS, AI_ADVISOR, PARTIES_DEBTS, FINANCE_LEDGER, BULK_IMPORT, BACKUP_RESTORE, RESTORE_DATABASE, WORKERS_AUDIT, NOTIFICATIONS, SETTINGS
}

@Composable
fun MoreMenuScreen(
    session: ActiveSession,
    unreadNotifications: Int,
    onNavigateSub: (MoreSubScreen) -> Unit,
    onLockApp: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(session.user.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (session.role == UserRole.ADMIN) "المدير العام — صلاحيات كاملة" else "موظف مبيعات",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = onLockApp, modifier = Modifier.testTag("more_lock_app_btn")) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "قفل")
                        Spacer(Modifier.width(4.dp))
                        Text("تبديل المستخدم")
                    }
                }
            }
        }

        if (session.role == UserRole.ADMIN || session.permissions.canViewReports || session.permissions.canViewProfits) {
            item {
                MoreMenuRow(
                    Icons.Filled.Analytics,
                    "التقارير المالية الشاملة والتحليل الشهري الذكي",
                    "المؤشرات (14)، الأرباح الحقيقية، التدفق النقدي، الجرد الشامل، والمستشار المحلي"
                ) {
                    onNavigateSub(MoreSubScreen.COMPREHENSIVE_REPORTS)
                }
            }
        }
        item {
            MoreMenuRow(
                Icons.Filled.Psychology,
                "المستشار الذكي المحلي وإدارة النماذج",
                "محادثة ذكاء اصطناعي حقيقية بدون إنترنت مع قاعدة البيانات وتحميل نماذج GGUF"
            ) {
                onNavigateSub(MoreSubScreen.AI_ADVISOR)
            }
        }
        item {
            MoreMenuRow(Icons.Filled.People, "الزبائن والموردون والديون", "كشوف الحساب وسقف الدين والدفعات الجزئية") {
                onNavigateSub(MoreSubScreen.PARTIES_DEBTS)
            }
        }
        if (session.role == UserRole.ADMIN || session.permissions.canViewReports) {
            item {
                MoreMenuRow(Icons.Filled.AccountBalanceWallet, "الحسابات والمصاريف وإغلاق الصندوق", "الميزانية المبسطة، المصاريف، السحوبات، رأس المال") {
                    onNavigateSub(MoreSubScreen.FINANCE_LEDGER)
                }
            }
        }
        if (session.role == UserRole.ADMIN || session.permissions.canEditPrices) {
            item {
                MoreMenuRow(Icons.Filled.UploadFile, "الاستيراد الجماعي للأصناف (Excel / CSV)", "استيراد آلاف الأصناف ومعاينة الأخطاء والتكرار وتحميل القوالب") {
                    onNavigateSub(MoreSubScreen.BULK_IMPORT)
                }
            }
        }
        item {
            MoreMenuRow(Icons.Filled.Notifications, "الإشعارات والتنبيهات ($unreadNotifications)", "تنبيهات نقص المخزون وسعر الصرف والنسخ") {
                onNavigateSub(MoreSubScreen.NOTIFICATIONS)
            }
        }
        if (session.role == UserRole.ADMIN) {
            item {
                MoreMenuRow(Icons.Filled.Backup, "النسخ الاحتياطي وإدارة السحابة", "إدارة SQLite المحلي، مجلد SAF، وتصدير .db والنسخ التلقائي") {
                    onNavigateSub(MoreSubScreen.BACKUP_RESTORE)
                }
            }
            item {
                MoreMenuRow(Icons.Filled.Restore, "استعادة قاعدة البيانات", "فحص ملف .db والتحقق من سلامة SQLite قبل الاستبدال الآمن") {
                    onNavigateSub(MoreSubScreen.RESTORE_DATABASE)
                }
            }
            item {
                MoreMenuRow(Icons.Filled.ManageAccounts, "العمال والصلاحيات وسجل العمليات", "إدارة الموظفين ومراقبة Audit Log") {
                    onNavigateSub(MoreSubScreen.WORKERS_AUDIT)
                }
            }
            item {
                MoreMenuRow(Icons.Filled.Settings, "الإعدادات والطابعة والأمان", "تخصيص المتجر، الأرقام، الطابعة، PIN والبصمة") {
                    onNavigateSub(MoreSubScreen.SETTINGS)
                }
            }
        }
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkersAndAuditScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onCreateWorker: (String, String, WorkerPermissions) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDeleteWorker: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableIntStateOf(0) }
    var showAddWorker by remember { mutableStateOf(false) }
    var selectedAuditUserId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("العمال وسجل العمليات") },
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
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الموظفون") })
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("سجل العمليات (Audit)") },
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isAdmin) "مدير النظام (أحمد نوار المامو)" else if (u.isActive) "عامل نشط" else "عامل موقوف",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (!isAdmin) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(checked = u.isActive, onCheckedChange = { onToggleActive(u.id, it) })
                                        IconButton(onClick = { onDeleteWorker(u.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف العامل", tint = LocalMamoColors.current.loss)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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
                }

                val filteredLogs = remember(uiState.auditLogs, selectedAuditUserId) {
                    if (selectedAuditUserId == null) uiState.auditLogs
                    else uiState.auditLogs.filter { it.userId == selectedAuditUserId }
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("audit_logs_list")
                ) {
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
                            Card(modifier = Modifier.fillMaxWidth().testTag("audit_log_item_${log.id}")) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${log.userName} — ${log.actionType}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                    Text(log.details, style = MaterialTheme.typography.bodySmall)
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
}

@Composable
private fun PermissionRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onRunChecksNow: () -> Unit = {},
    onToggleLowStockAlerts: (Boolean) -> Unit = {},
    onToggleDebtAlerts: (Boolean) -> Unit = {},
    onChangeDebtReminderDays: (Int) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    var selectedFilter by remember { mutableStateOf("ALL") }
    var hasNotifPermission by remember { mutableStateOf(LocalAlertNotifier.hasPostNotificationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || LocalAlertNotifier.hasPostNotificationPermission(context)
    }

    val filtered = remember(uiState.notifications, selectedFilter) {
        when (selectedFilter) {
            "LOW_STOCK" -> uiState.notifications.filter { it.type == "LOW_STOCK" }
            "DEBT_DUE" -> uiState.notifications.filter { it.type == "DEBT_DUE" }
            "SYSTEM" -> uiState.notifications.filter { it.type != "LOW_STOCK" && it.type != "DEBT_DUE" }
            else -> uiState.notifications
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الإشعارات والتنبيهات") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                },
                actions = {
                    TextButton(onClick = onMarkAllRead) { Text("تعليم الكل كمقروء") }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("notification_permission_card"),
                        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.65f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("تفعيل إشعارات النظام المحلية", fontWeight = FontWeight.Bold)
                            Text(
                                "فعّل إذن الإشعارات ليصلك تنبيه فوري في شريط الهاتف فور انخفاض أي صنف عن حد الطلب أو اقتراب موعد سداد دين.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.testTag("grant_notifications_btn")
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("السماح بإرسال الإشعارات")
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ضبط التنبيهات التلقائية", fontWeight = FontWeight.Bold)
                            OutlinedButton(
                                onClick = onRunChecksNow,
                                modifier = Modifier.testTag("check_alerts_now_btn")
                            ) {
                                Text("فحص الآن")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تنبيه انخفاض المخزون (فوري + دوري)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = prefs.lowStockNotificationsEnabled,
                                onCheckedChange = onToggleLowStockAlerts
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تذكير مواعيد الديون الدورية", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = prefs.debtReminderNotificationsEnabled,
                                onCheckedChange = onToggleDebtAlerts
                            )
                        }
                        if (prefs.debtReminderNotificationsEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("التذكير قبل:", style = MaterialTheme.typography.labelMedium)
                                listOf(1, 3, 7).forEach { days ->
                                    FilterChip(
                                        selected = prefs.debtReminderDaysAhead == days,
                                        onClick = { onChangeDebtReminderDays(days) },
                                        label = { Text(if (days == 1) "يوم واحد" else "$days أيام") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFilter == "ALL",
                            onClick = { selectedFilter = "ALL" },
                            label = { Text("الكل (${uiState.notifications.size})") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFilter == "LOW_STOCK",
                            onClick = { selectedFilter = "LOW_STOCK" },
                            label = { Text("نقص المخزون") },
                            modifier = Modifier.testTag("notif_filter_low_stock")
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFilter == "DEBT_DUE",
                            onClick = { selectedFilter = "DEBT_DUE" },
                            label = { Text("تذكير الديون") },
                            modifier = Modifier.testTag("notif_filter_debt_due")
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFilter == "SYSTEM",
                            onClick = { selectedFilter = "SYSTEM" },
                            label = { Text("الصرف والنسخ") }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Filled.Notifications,
                        title = "لا توجد تنبيهات في هذا التصنيف",
                        subtitle = "اضغط «فحص الآن» للتحقق من الأصناف المنخفضة والديون المستحقة."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { n ->
                    val (badgeText, badgeBg, badgeFg) = when (n.type) {
                        "LOW_STOCK" -> Triple("نقص مخزون", ext.warningContainer, ext.warning)
                        "DEBT_DUE" -> Triple("تذكير دين", ext.lossContainer, ext.loss)
                        "EXCHANGE_RATE" -> Triple("سعر الصرف", ext.profitContainer, ext.profit)
                        "BACKUP" -> Triple("نسخ احتياطي", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                        else -> Triple("النظام", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onMarkRead(n.id) },
                        border = if (!n.isRead) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(n.title, fontWeight = if (n.isRead) FontWeight.Medium else FontWeight.Bold, modifier = Modifier.weight(1f))
                                StatusPill(label = badgeText, containerColor = badgeBg, contentColor = badgeFg)
                            }
                            Text(n.message, style = MaterialTheme.typography.bodySmall)
                            Text(
                                NumberFormatter.formatDateTime(n.createdAt, prefs.digitStyle),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    firebaseUser: FirebaseUser?,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDigitStyleChange: (DigitStyle) -> Unit,
    onProfitModeChange: (ProfitFormulaMode) -> Unit,
    onSaveStoreProfile: (String, String, String, String, String) -> Unit,
    onSavePrinter: (PrinterConnectionType, String, String, PaperWidthMm) -> Unit,
    onTestPrinter: () -> Unit,
    onLinkGoogle: () -> Unit,
    onUpdateAdminPin: (String, Boolean) -> Unit,
    onToggleLowStockAlerts: (Boolean) -> Unit = {},
    onToggleDebtAlerts: (Boolean) -> Unit = {},
    onChangeDebtReminderDays: (Int) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    var storeName by remember(prefs) { mutableStateOf(prefs.storeName) }
    var storeSub by remember(prefs) { mutableStateOf(prefs.storeSubtitle) }
    var storePhone by remember(prefs) { mutableStateOf(prefs.storePhone) }
    var storeAddr by remember(prefs) { mutableStateOf(prefs.storeAddress) }
    var footer by remember(prefs) { mutableStateOf(prefs.invoiceFooter) }

    var printerType by remember(prefs) { mutableStateOf(prefs.printerType) }
    var printerAddr by remember(prefs) { mutableStateOf(prefs.printerAddress) }
    var paperWidth by remember(prefs) { mutableStateOf(prefs.printerPaperWidth) }
    var newPin by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الإعدادات") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Appearance & Numbers
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المظهر والأرقام ونسبة الربح", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = prefs.themeMode == ThemeMode.SYSTEM, onClick = { onThemeChange(ThemeMode.SYSTEM) }, label = { Text("النظام") })
                        FilterChip(selected = prefs.themeMode == ThemeMode.LIGHT, onClick = { onThemeChange(ThemeMode.LIGHT) }, label = { Text("نهاري") })
                        FilterChip(selected = prefs.themeMode == ThemeMode.DARK, onClick = { onThemeChange(ThemeMode.DARK) }, label = { Text("داكن") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = prefs.digitStyle == DigitStyle.ENGLISH, onClick = { onDigitStyleChange(DigitStyle.ENGLISH) }, label = { Text("أرقام 123") })
                        FilterChip(selected = prefs.digitStyle == DigitStyle.ARABIC, onClick = { onDigitStyleChange(DigitStyle.ARABIC) }, label = { Text("أرقام ١٢٣") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = prefs.profitFormulaMode == ProfitFormulaMode.MARKUP_ON_COST,
                            onClick = { onProfitModeChange(ProfitFormulaMode.MARKUP_ON_COST) },
                            label = { Text("ربح على التكلفة") }
                        )
                        FilterChip(
                            selected = prefs.profitFormulaMode == ProfitFormulaMode.MARGIN_ON_SALE,
                            onClick = { onProfitModeChange(ProfitFormulaMode.MARGIN_ON_SALE) },
                            label = { Text("هامش على المبيع") }
                        )
                    }
                }
            }

            // Store Profile
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("بيانات المتجر والفاتورة", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = storeName, onValueChange = { storeName = it }, label = { Text("اسم المتجر") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storeSub, onValueChange = { storeSub = it }, label = { Text("الإدارة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storePhone, onValueChange = { storePhone = it }, label = { Text("الهاتف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storeAddr, onValueChange = { storeAddr = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("السطر الختامي للفاتورة") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { onSaveStoreProfile(storeName, storeSub, storePhone, storeAddr, footer) }) {
                        Text("حفظ بيانات المتجر")
                    }
                }
            }

            // Thermal Printer
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إعدادات الطابعة الحرارية (ESC/POS)", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = printerType == PrinterConnectionType.BLUETOOTH, onClick = { printerType = PrinterConnectionType.BLUETOOTH }, label = { Text("بلوتوث") })
                        FilterChip(selected = printerType == PrinterConnectionType.WIFI, onClick = { printerType = PrinterConnectionType.WIFI }, label = { Text("Wi-Fi") })
                        FilterChip(selected = printerType == PrinterConnectionType.USB, onClick = { printerType = PrinterConnectionType.USB }, label = { Text("USB") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = paperWidth == PaperWidthMm.MM_58, onClick = { paperWidth = PaperWidthMm.MM_58 }, label = { Text("58mm") })
                        FilterChip(selected = paperWidth == PaperWidthMm.MM_80, onClick = { paperWidth = PaperWidthMm.MM_80 }, label = { Text("80mm") })
                    }
                    OutlinedTextField(
                        value = printerAddr,
                        onValueChange = { printerAddr = it },
                        label = { Text(if (printerType == PrinterConnectionType.WIFI) "IP الطابعة (مثال 192.168.1.50:9100)" else "عنوان MAC للبلوتوث") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSavePrinter(printerType, printerAddr, "Thermal", paperWidth) }, modifier = Modifier.weight(1f)) {
                            Text("حفظ الطابعة")
                        }
                        OutlinedButton(onClick = onTestPrinter, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Print, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("اختبار")
                        }
                    }
                }
            }

            // Security & Optional Google Drive Account
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الأمان وحساب النسخ السحابي (Google Drive)", fontWeight = FontWeight.Bold)
                    val linkedEmail = prefs.driveAccountEmail.ifBlank { firebaseUser?.email.orEmpty() }
                    Text(
                        text = when {
                            !prefs.firebaseCloudEnabled -> "النسخ السحابي متوقف افتراضياً (التطبيق يعمل محلياً 100%). يمكنك تفعيله من «النسخ الاحتياطي وإدارة السحابة»."
                            linkedEmail.isNotBlank() -> "حساب Google Drive المختار: $linkedEmail"
                            else -> "النسخ السحابي مفعّل — لم يتم اختيار حساب Google بعد"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onLinkGoogle) {
                        Text(if (linkedEmail.isNotBlank()) "إدارة حساب Google Drive" else "اختيار وربط حساب Google Drive")
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                        label = { Text("تغيير رمز PIN للمدير (اتركه فارغاً للإبقاء)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        onUpdateAdminPin(newPin, true)
                        newPin = ""
                    }) { Text("تحديث الأمان") }
                }
            }

            // Local Notifications Settings
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("التنبيهات المحلية للمخزون والديون", fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("إشعار فوري ودوري عند انخفاض الصنف", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = prefs.lowStockNotificationsEnabled, onCheckedChange = onToggleLowStockAlerts)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تذكير مواعيد الديون", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = prefs.debtReminderNotificationsEnabled, onCheckedChange = onToggleDebtAlerts)
                    }
                    if (prefs.debtReminderNotificationsEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("مهلة التذكير:", style = MaterialTheme.typography.labelMedium)
                            listOf(1, 3, 7).forEach { days ->
                                FilterChip(
                                    selected = prefs.debtReminderDaysAhead == days,
                                    onClick = { onChangeDebtReminderDays(days) },
                                    label = { Text("$days ي") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
