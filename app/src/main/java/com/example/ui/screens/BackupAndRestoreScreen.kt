package com.example.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.example.core.security.AppSigningFingerprints
import com.example.data.backup.BackupManager
import com.example.data.backup.CloudBackupItem
import com.example.data.backup.InvoicesOnlyImportMode
import com.example.data.backup.JsonExportScope
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.backup.JsonRestoreMode
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.AutoBackupFrequency
import com.example.domain.model.LocalBackupEntry
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.PendingDriveAction
import com.google.android.gms.auth.api.identity.Identity
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestoreScreen(
    dashboardState: DashboardUiState,
    prefs: AppPreferences,
    firebaseUser: FirebaseUser?,
    isBusy: Boolean,
    backupManager: BackupManager,
    pendingDriveConsent: PendingIntent?,
    onBack: () -> Unit,
    onOpenRestoreScreen: () -> Unit,
    onRefreshHealth: () -> Unit,
    onLinkGoogle: () -> Unit,
    onSetSafFolder: (android.net.Uri) -> Unit,
    onTestSafFolder: () -> Unit,
    onRunLocalBackup: () -> Unit,
    onDeleteLocalEntry: (LocalBackupEntry) -> Unit,
    onUpdateAutoBackupConfig: (
        enabled: Boolean,
        hour: Int,
        frequency: AutoBackupFrequency,
        intervalHours: Int,
        retention: Int,
        backupOnClose: Boolean
    ) -> Unit,
    onToggleFirebaseCloud: (Boolean) -> Unit,
    onDeleteLocalStoreDatabase: () -> Unit,
    onDeleteFirebaseCloudData: () -> Unit,
    onDriveAction: (PendingDriveAction, Boolean) -> Unit,
    onDriveConsentResult: (String?, String?) -> Unit,
    onExportDatabaseSafFile: (android.net.Uri) -> Unit = {},
    inspectedJsonBundle: JsonPortableDatabaseBundle? = null,
    inspectedInvoicesBundle: JsonPortableDatabaseBundle? = null,
    signingFingerprints: AppSigningFingerprints? = null,
    onExportJsonSaf: (android.net.Uri) -> Unit = {},
    onShareJsonFile: () -> Unit = {},
    onInspectJsonUri: (android.net.Uri) -> Unit = {},
    onConfirmJsonImport: (JsonRestoreMode) -> Unit = {},
    onClearJsonInspection: () -> Unit = {},
    onExportInvoicesOnlySaf: (android.net.Uri) -> Unit = {},
    onShareInvoicesOnlyJson: () -> Unit = {},
    onExportCatalogOnlySaf: (android.net.Uri) -> Unit = {},
    onShareCatalogOnlyJson: () -> Unit = {},
    onInspectInvoicesOnlyUri: (android.net.Uri) -> Unit = {},
    onConfirmInvoicesOnlyImport: (InvoicesOnlyImportMode) -> Unit = {},
    onClearInvoicesInspection: () -> Unit = {},
    onSelectDriveAccount: (String) -> Unit = {},
    onUnlinkDriveAccount: () -> Unit = {},
    onSaveCloudPassphrase: (String) -> Unit = {},
    onDeleteLocalStorePreservingAuth: () -> Unit = {},
    onPruneOldBackups: () -> Unit = {},
    onWipeAllDeviceFiles: () -> Unit = {},
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val ext = LocalMamoColors.current

    var autoEnabled by remember(prefs.autoBackupEnabled) { mutableStateOf(prefs.autoBackupEnabled) }
    var autoFreq by remember(prefs.autoBackupFrequency) { mutableStateOf(prefs.autoBackupFrequency) }
    var customHoursText by remember(prefs.autoBackupIntervalHours) {
        mutableStateOf(prefs.autoBackupIntervalHours.toString())
    }
    var retentionCount by remember(prefs.backupRetentionCount) { mutableIntStateOf(prefs.backupRetentionCount) }
    var backupOnClose by remember(prefs.backupOnAppCloseEnabled) { mutableStateOf(prefs.backupOnAppCloseEnabled) }

    var pendingDeleteLocalEntry by remember { mutableStateOf<LocalBackupEntry?>(null) }
    var pendingDriveRestoreItem by remember { mutableStateOf<CloudBackupItem?>(null) }
    var pendingDriveDeleteItem by remember { mutableStateOf<CloudBackupItem?>(null) }
    var pendingAdminPinAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    // Double Confirmation State for Store-Only Wipe (Keep Auth), Full Local DB Wipe, Full Device Files Wipe & Firebase Wipe
    var storeKeepAuthWipeStep by remember { mutableIntStateOf(0) } // 0 = closed, 1 = warn, 2 = final confirm
    var localWipeStep by remember { mutableIntStateOf(0) } // 0 = closed, 1 = warn, 2 = final confirm
    var wipeAllFilesStep by remember { mutableIntStateOf(0) } // 0 = closed, 1 = warn, 2 = final confirm
    var firebaseWipeStep by remember { mutableIntStateOf(0) } // 0 = closed, 1 = warn, 2 = final confirm

    var passphraseInput by remember(prefs.cloudBackupPassphrase) {
        mutableStateOf(prefs.cloudBackupPassphrase)
    }
    var passphraseConfirmInput by remember(prefs.cloudBackupPassphrase) {
        mutableStateOf(prefs.cloudBackupPassphrase)
    }
    var showPassphrase by remember { mutableStateOf(false) }
    var passphraseValidationError by remember { mutableStateOf<String?>(null) }

    val hostActivity = remember(context) { context.findHostActivity() ?: context }

    val googleAccountPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val selectedEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim()
            if (!selectedEmail.isNullOrBlank()) {
                onSelectDriveAccount(selectedEmail)
            } else {
                onDriveConsentResult(null, "لم يتم اختيار حساب Google.")
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK && result.data == null) {
            onDriveConsentResult(
                null,
                "تم إلغاء منح صلاحية Google Drive. تأكد من اختيار حساب Google والموافقة على الصلاحية (وتفعيل Google Drive API في Google Cloud)."
            )
            return@rememberLauncherForActivityResult
        }
        runCatching {
            val authResult = Identity.getAuthorizationClient(hostActivity)
                .getAuthorizationResultFromIntent(result.data)
            authResult.accessToken
        }.onSuccess { token ->
            onDriveConsentResult(token, null)
        }.onFailure { err ->
            onDriveConsentResult(null, BackupManager.mapCloudErrorMessage(err))
        }
    }

    LaunchedEffect(pendingDriveConsent) {
        pendingDriveConsent?.let { pi ->
            runCatching {
                driveConsentLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            }.onFailure { err ->
                onDriveConsentResult(
                    null,
                    "تعذر فتح نافذة موافقة Google Drive: ${BackupManager.mapCloudErrorMessage(err)}"
                )
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSetSafFolder(uri)
        }
    }

    val safDbFileExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            onExportDatabaseSafFile(uri)
        }
    }

    val safJsonExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJsonSaf(uri)
    }

    val safJsonImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectJsonUri(uri)
    }

    val safInvoicesOnlyExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportInvoicesOnlySaf(uri)
    }

    val safCatalogOnlyExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportCatalogOnlySaf(uri)
    }

    val safInvoicesOnlyImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectInvoicesOnlyUri(uri)
    }

    LaunchedEffect(prefs.firebaseCloudEnabled, prefs.driveAccountEmail, firebaseUser?.uid) {
        if (prefs.firebaseCloudEnabled && (prefs.driveAccountEmail.isNotBlank() || firebaseUser != null)) {
            onDriveAction(PendingDriveAction.Load, false)
        }
    }

    val health = dashboardState.sqliteHealth
    val dbPathDisplay = health?.dbFilePath?.ifBlank { backupManager.getLocalDatabasePath() }
        ?: backupManager.getLocalDatabasePath()
    val lastLocalTimeText = if (health?.lastLocalBackupAt != null) {
        "${NumberFormatter.formatDateTime(health.lastLocalBackupAt, prefs.digitStyle)} (${((health.lastLocalBackupSizeBytes ?: 0L) / 1024).coerceAtLeast(1)} KB)"
    } else "لم يُنشأ بعد"
    val lastCloudTimeText = when {
        prefs.lastCloudBackupAt > 0L -> NumberFormatter.formatDateTime(prefs.lastCloudBackupAt, prefs.digitStyle)
        health?.lastCloudBackupAt != null -> NumberFormatter.formatDateTime(health.lastCloudBackupAt, prefs.digitStyle)
        else -> "لا توجد بعد"
    }
    val safFolderLabel = prefs.safBackupFolderName.ifBlank {
        if (prefs.safBackupTreeUri.isNotBlank()) prefs.safBackupTreeUri else "غير محدد بعد (يُحفظ داخل مجلد التطبيق)"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("إعدادات النسخ الاحتياطي") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("backup_back_btn")) {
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
                .testTag("backup_settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            // 1. SQLite Local Database Health & Store DB Wipe
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(
                        1.dp,
                        if (health?.isHealthy != false) ext.profit.copy(alpha = 0.4f) else ext.loss.copy(alpha = 0.5f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("حالة قاعدة البيانات المحلية (SQLite)", fontWeight = FontWeight.Bold)
                            }
                            StatusPill(
                                label = if (health?.isHealthy != false) "متصل وسليم 100%" else "يوجد خطأ",
                                containerColor = if (health?.isHealthy != false) ext.profitContainer else ext.lossContainer,
                                contentColor = if (health?.isHealthy != false) ext.profit else ext.loss
                            )
                        }

                        if (health != null) {
                            Text(
                                "حجم قاعدة البيانات: ${NumberFormatter.formatNumber(health.dbSizeMb, 2, prefs.digitStyle)} MB • السجلات: ${NumberFormatter.formatNumber(health.totalRecords.toDouble(), 0, prefs.digitStyle)} • فحص: ${health.integrityMessage}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            "المسار المحلي: $dbPathDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "آخر نسخة احتياطية محلية: $lastLocalTimeText",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (prefs.lastLocalBackupError.isNotBlank()) {
                            Text(
                                "آخر خطأ نسخ محلي: ${prefs.lastLocalBackupError}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.loss
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onRefreshHealth,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("backup_check_integrity_btn")
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("فحص السلامة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = onRunLocalBackup,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("backup_now_local_btn")
                            ) {
                                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إنشاء نسخة الآن", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        OutlinedButton(
                            onClick = { safDbFileExporter.launch(backupManager.buildDefaultDatabaseExportFileName()) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("saf_export_db_file_btn")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تصدير ملف القاعدة كاملة عبر SAF (.db)")
                        }

                        Button(
                            onClick = onOpenRestoreScreen,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_restore_screen_btn")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استعادة قاعدة البيانات (مع الفحص والمعاينة)")
                        }
                    }
                }
            }

            // 1b. Local Store & Database Wipe Options (double confirmation + pre-wipe safety snapshot)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("إعادة الضبط وحذف البيانات المحلية", fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = { storeKeepAuthWipeStep = 1 },
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.warning),
                            border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("wipe_local_keep_auth_btn")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حذف بيانات المتجر فقط (مع إبقاء الحسابات والموظفين وسجلات الدخول)")
                        }
                        Text(
                            "يحذف المنتجات والفواتير والديون والمصاريف ويُبقي على تسجيل دخولك، الموظفين، الصلاحيات وسجلات الدخول.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedButton(
                            onClick = { localWipeStep = 1 },
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.loss),
                            border = BorderStroke(1.dp, ext.loss.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("wipe_local_db_btn")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حذف قواعد البيانات المحلية بالكامل (شامل الحسابات)")
                        }

                        HorizontalDivider()

                        Button(
                            onClick = { wipeAllFilesStep = 1 },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.loss,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("wipe_all_device_files_btn")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حذف جميع البيانات والملفات كاملة من الجهاز")
                        }
                        Text(
                            "إجراء نهائي: يمسح كل البيانات، النسخ الاحتياطية المحلية ومجلد SAF والملفات المصدرة والمؤقتة من الجهاز دون حفظ أي نسخة أمان.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.loss
                        )
                    }
                }
            }

            // 2. Local Backup Setup (SAF) & Auto Backup Schedule
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("إعداد النسخ الاحتياطي المحلي (SAF) والنسخ التلقائي", fontWeight = FontWeight.Bold)
                        Text(
                            "المجلد المحدد: $safFolderLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("حالة صلاحية SAF:", style = MaterialTheme.typography.labelLarge)
                            StatusPill(
                                label = when {
                                    prefs.safBackupTreeUri.isBlank() -> "غير محدد"
                                    dashboardState.safPermissionValid -> "صلاحية القراءة/الكتابة فعّالة"
                                    else -> "يتطلب إعادة تحديد"
                                },
                                containerColor = if (dashboardState.safPermissionValid) ext.profitContainer else ext.warningContainer,
                                contentColor = if (dashboardState.safPermissionValid) ext.profit else ext.warning
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { folderPicker.launch(null) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("saf_pick_folder_btn")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تحديد المجلد (SAF)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onTestSafFolder,
                                enabled = !isBusy && prefs.safBackupTreeUri.isNotBlank(),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("saf_test_rw_btn")
                            ) {
                                Text("اختبار الصلاحية", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        dashboardState.safTestResult?.let { res ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (res.readable && res.writable) ext.profitContainer else ext.lossContainer
                            ) {
                                Text(
                                    text = res.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (res.readable && res.writable) ext.profit else ext.loss,
                                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("النسخ التلقائي الدوري", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "تسمية موحدة: MAMO_BACKUP_yyyy-MM-dd_HHmmss.db",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoEnabled,
                                onCheckedChange = { autoEnabled = it },
                                modifier = Modifier.testTag("auto_backup_switch")
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AutoBackupFrequency.entries) { freq ->
                                FilterChip(
                                    selected = autoFreq == freq,
                                    onClick = {
                                        autoFreq = freq
                                        if (freq != AutoBackupFrequency.CUSTOM_HOURS) {
                                            customHoursText = freq.defaultHours.toString()
                                        }
                                    },
                                    label = { Text(freq.labelAr) }
                                )
                            }
                        }

                        if (autoFreq == AutoBackupFrequency.CUSTOM_HOURS) {
                            OutlinedTextField(
                                value = customHoursText,
                                onValueChange = { if (it.all(Char::isDigit)) customHoursText = it },
                                label = { Text("الفاصل الزمني بالساعات (1 - 720)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text("الاحتفاظ بعدد من أحدث النسخ المحلية:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(3, 7, 14, 30)) { keep ->
                                FilterChip(
                                    selected = retentionCount == keep,
                                    onClick = { retentionCount = keep },
                                    label = { Text("$keep نسخ") }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("نسخ آمن عند إغلاق التطبيق", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = backupOnClose,
                                onCheckedChange = { backupOnClose = it }
                            )
                        }

                        Button(
                            onClick = {
                                val hrs = customHoursText.toIntOrNull()?.coerceIn(1, 720) ?: autoFreq.defaultHours
                                onUpdateAutoBackupConfig(autoEnabled, prefs.autoBackupHour, autoFreq, hrs, retentionCount, backupOnClose)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("save_auto_backup_config_btn")
                        ) {
                            Text("حفظ إعدادات النسخ التلقائي")
                        }
                    }
                }
            }

            // 3. Saved Local Backups (SAF + Internal) with Inspect/Restore, Share, Delete & Age Pruning
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "النسخ المحلية المحفوظة (${dashboardState.localBackupEntries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "ملاحظة: يُمنع تكرار النسخ عند عدم تغير البيانات، وتُحذف النسخ الأقدم من شهر (30 يوماً) والقديمة جداً تلقائياً.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onPruneOldBackups,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("prune_old_backups_btn")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("حذف النسخ القديمة والأقدم من شهر الآن")
                    }
                }
            }
            if (dashboardState.localBackupEntries.isEmpty()) {
                item {
                    Text(
                        "لا توجد نسخ محلية محفوظة بعد. اضغط «إنشاء نسخة الآن» لإنشاء أول نسخة آمنة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(dashboardState.localBackupEntries, key = { "${it.isSaf}_${it.uriStringOrPath}" }) { entry ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val srcLabel = if (entry.isSaf) "مجلد SAF الخارجي" else "مجلد التطبيق المحلي"
                                val sizeKb = (entry.sizeBytes / 1024).coerceAtLeast(1)
                                Text(
                                    "$srcLabel • $sizeKb KB • ${NumberFormatter.formatDateTime(entry.lastModified, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(backupManager.buildShareBackupEntryIntent(entry), "مشاركة النسخة")
                                            )
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "مشاركة")
                                }
                                TextButton(
                                    onClick = onOpenRestoreScreen,
                                    enabled = !isBusy
                                ) {
                                    Text("استعادة")
                                }
                                IconButton(
                                    onClick = { pendingDeleteLocalEntry = entry },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("entry_delete_${entry.name}")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف النسخة", tint = ext.loss)
                                }
                            }
                        }
                    }
                }
            }

            // 4. Optional Google Drive Cloud Backup (Per-User Google Account + Portable Encryption Password)
            item {
                val activeDriveEmail = prefs.driveAccountEmail.ifBlank { firebaseUser?.email.orEmpty() }
                val hasSavedPassphrase = prefs.cloudBackupPassphrase.trim().length >= BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (prefs.firebaseCloudEnabled) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("النسخ السحابي عبر Google Drive (اختياري)", fontWeight = FontWeight.Bold)
                            StatusPill(
                                label = if (prefs.firebaseCloudEnabled) "مفعّل" else "متوقف (محلي 100%)",
                                containerColor = if (prefs.firebaseCloudEnabled) ext.profitContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (prefs.firebaseCloudEnabled) ext.profit else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "يعمل التطبيق محلياً 100%. عند التفعيل، يختار كل مستخدم حساب Google الموجود على هاتفه بحرية ويحمي النسخة بكلمة سر يحددها لاستعادتها على أي جهاز.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("تاريخ آخر نسخة سحابية: $lastCloudTimeText", style = MaterialTheme.typography.bodySmall)
                        val cloudErr = dashboardState.driveError ?: prefs.lastCloudError.takeIf { it.isNotBlank() }
                        if (cloudErr != null) {
                            Text(
                                "رسالة آخر خطأ سحابي: $cloudErr",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.loss
                            )
                        }

                        Button(
                            onClick = { onToggleFirebaseCloud(!prefs.firebaseCloudEnabled) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (prefs.firebaseCloudEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("toggle_firebase_cloud_btn")
                        ) {
                            Icon(
                                if (prefs.firebaseCloudEnabled) Icons.Filled.CloudOff else Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (prefs.firebaseCloudEnabled) "إيقاف النسخ عبر Google Drive" else "تفعيل النسخ عبر Google Drive")
                        }

                        if (prefs.firebaseCloudEnabled) {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("حساب Google للنسخ الاحتياطي", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (activeDriveEmail.isNotBlank()) activeDriveEmail else "لم يُختر حساب من الهاتف بعد",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (activeDriveEmail.isNotBlank()) ext.profit else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = when {
                                        activeDriveEmail.isBlank() -> "غير مرتبط"
                                        dashboardState.driveAuthorized -> "مصرح به ✓"
                                        else -> "بانتظار الصلاحية"
                                    },
                                    containerColor = if (dashboardState.driveAuthorized) ext.profitContainer else ext.warningContainer,
                                    contentColor = if (dashboardState.driveAuthorized) ext.profit else ext.warning
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        runCatching {
                                            googleAccountPickerLauncher.launch(
                                                backupManager.buildChooseGoogleAccountIntent(
                                                    prefs.driveAccountEmail.takeIf { it.isNotBlank() }
                                                )
                                            )
                                        }.onFailure { err ->
                                            onDriveConsentResult(null, "تعذر فتح منتقي حسابات Google: ${err.localizedMessage}")
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pick_drive_account_btn")
                                ) {
                                    Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (activeDriveEmail.isBlank()) "اختيار حساب Google" else "تغيير الحساب",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (activeDriveEmail.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = onUnlinkDriveAccount,
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.loss),
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("unlink_drive_account_btn")
                                    ) {
                                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("فك الربط")
                                    }
                                }
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("كلمة سر تشفير النسخة السحابية", fontWeight = FontWeight.SemiBold)
                                }
                                StatusPill(
                                    label = if (hasSavedPassphrase) "محفوظة ✓" else "مطلوبة قبل الرفع",
                                    containerColor = if (hasSavedPassphrase) ext.profitContainer else ext.warningContainer,
                                    contentColor = if (hasSavedPassphrase) ext.profit else ext.warning
                                )
                            }
                            Text(
                                "تُشفّر نسختك محلياً بتشفير AES-256 بهذه الكلمة قبل رفعها. احتفظ بها لتتمكن من استعادة بياناتك على أي هاتف آخر.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = passphraseInput,
                                onValueChange = {
                                    passphraseInput = it
                                    passphraseValidationError = null
                                },
                                label = { Text("كلمة سر التشفير (${BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH} أحرف على الأقل)") },
                                singleLine = true,
                                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                        Icon(
                                            if (showPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showPassphrase) "إخفاء كلمة السر" else "إظهار كلمة السر"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("cloud_passphrase_input")
                            )
                            OutlinedTextField(
                                value = passphraseConfirmInput,
                                onValueChange = {
                                    passphraseConfirmInput = it
                                    passphraseValidationError = null
                                },
                                label = { Text("تأكيد كلمة سر التشفير") },
                                singleLine = true,
                                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth().testTag("cloud_passphrase_confirm_input")
                            )
                            passphraseValidationError?.let { msg ->
                                Text(msg, style = MaterialTheme.typography.labelSmall, color = ext.loss)
                            }
                            OutlinedButton(
                                onClick = {
                                    val p1 = passphraseInput.trim()
                                    val p2 = passphraseConfirmInput.trim()
                                    when {
                                        p1.length < BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH ->
                                            passphraseValidationError = "يجب أن تكون كلمة السر ${BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH} أحرف أو أرقام على الأقل."
                                        p1 != p2 ->
                                            passphraseValidationError = "كلمتا السر غير متطابقتين."
                                        else -> {
                                            passphraseValidationError = null
                                            onSaveCloudPassphrase(p1)
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_cloud_passphrase_btn")
                            ) {
                                Text("حفظ كلمة سر التشفير")
                            }

                            if (activeDriveEmail.isNotBlank()) {
                                HorizontalDivider()
                                Text(
                                    text = if (prefs.autoBackupEnabled) {
                                        "الرفع التلقائي الدوري: مفعّل حسب الجدول (${prefs.autoBackupFrequency.labelAr}) للحساب $activeDriveEmail"
                                    } else {
                                        "الرفع التلقائي الدوري متوقف — يمكنك الرفع يدوياً في أي وقت."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onDriveAction(PendingDriveAction.Upload, true) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("backup_now_drive_btn")
                                    ) {
                                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("رفع إلى Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { onDriveAction(PendingDriveAction.Load, true) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("drive_refresh_list_btn")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (dashboardState.driveAuthorized) "تحديث Drive" else "ربط Drive",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "خطوات الربط:\n" +
                                        "1. اضغط «اختيار حساب Google» وحدد أي حساب Google موجود في الهاتف.\n" +
                                        "2. احفظ كلمة سر التشفير ثم اضغط «ربط Drive» ومنح صلاحية الحفظ.\n" +
                                        "3. للمطور: لإتاحة الربط لكل المستخدمين على أي هاتف، فعّل Google Drive API وحوّل شاشة OAuth إلى Production مع مطابقة SHA-1 بالأسفل.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        HorizontalDivider()

                        OutlinedButton(
                            onClick = { firebaseWipeStep = 1 },
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.loss),
                            border = BorderStroke(1.dp, ext.loss.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("wipe_firebase_data_btn")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فك الارتباط السحابي وإيقافه (دون مساس بالمحلي)")
                        }
                    }
                }
            }

            // Full JSON Database Export / Import (Portability)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "تصدير واستيراد قاعدة البيانات الكاملة (JSON)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "يتيح نقل جميع المنتجات والفواتير والديون والتقارير والأرصدة بصيغة JSON، مع أخذ نسخة أمان تلقائية بصيغة .db قبل أي استيراد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { safJsonExporter.launch("MAMO_FULL_DATA_${System.currentTimeMillis()}.json") },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).testTag("export_json_saf_btn")
                            ) {
                                Text("حفظ JSON")
                            }
                            OutlinedButton(
                                onClick = onShareJsonFile,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).testTag("share_json_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                        }
                        OutlinedButton(
                            onClick = { safJsonImporter.launch(arrayOf("application/json", "*/*")) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("import_json_btn")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد قاعدة البيانات من ملف JSON (دمج ذكي / استبدال)")
                        }
                    }
                }
            }

            // Selective Export / Import (Comprehensive Invoices-Only & Categories/Products-Only)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "تصدير واستيراد انتقائي (فواتير فقط / تصنيفات وأصناف فقط)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "تصدير الفواتير بشكل شامل (المبيعات، المشتريات، التقسيط، الديون، الدفعات، المرتجعات والبنود) أو تصدير التصنيفات والأصناف فقط دون بقية السجلات.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text("1) الفواتير بشكل شامل فقط", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { safInvoicesOnlyExporter.launch("MAMO_INVOICES_${System.currentTimeMillis()}.json") },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_invoices_only_saf_btn")
                            ) {
                                Text("تصدير فواتير فقط", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onShareInvoicesOnlyJson,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("share_invoices_only_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة الفواتير", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = { safInvoicesOnlyImporter.launch(arrayOf("application/json", "*/*")) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("import_invoices_only_btn")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد فواتير فقط (دون المساس بالأصناف أو الإعدادات)")
                        }

                        HorizontalDivider()

                        Text("2) التصنيفات والأصناف فقط", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { safCatalogOnlyExporter.launch("MAMO_CATEGORIES_PRODUCTS_${System.currentTimeMillis()}.json") },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_catalog_only_saf_btn")
                            ) {
                                Text("تصدير تصنيفات وأصناف", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onShareCatalogOnlyJson,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("share_catalog_only_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Read-Only APK Signing Certificate Fingerprints (for Backup / Security Verification)
            if (signingFingerprints != null) {
                item {
                    val clipboardManager = LocalClipboardManager.current
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text("معلومات التوقيع الرقمي للتطبيق (للقراءة فقط)", fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "المعرّف: ${signingFingerprints.packageName} • الإصدار: ${signingFingerprints.versionName}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("SHA-1: ${signingFingerprints.sha1}", style = MaterialTheme.typography.labelSmall)
                            Text("SHA-256: ${signingFingerprints.sha256}", style = MaterialTheme.typography.labelSmall)
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(
                                        AnnotatedString("Package: ${signingFingerprints.packageName}\nSHA-1: ${signingFingerprints.sha1}\nSHA-256: ${signingFingerprints.sha256}")
                                    )
                                },
                                modifier = Modifier.testTag("copy_signing_fingerprints_btn")
                            ) {
                                Text("نسخ بصمات التوقيع SHA-1 / SHA-256")
                            }
                        }
                    }
                }
            }

            if (prefs.firebaseCloudEnabled &&
                (prefs.driveAccountEmail.isNotBlank() || firebaseUser != null) &&
                dashboardState.driveBackups.isNotEmpty()
            ) {
                item {
                    Text(
                        "نسخ Google Drive المشفرة (${dashboardState.driveBackups.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(dashboardState.driveBackups, key = { "gdrive_${it.fullPath}" }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.SemiBold)
                                val sizeKb = (item.sizeBytes / 1024).coerceAtLeast(1)
                                val dateStr = if (item.updatedAt > 0) {
                                    NumberFormatter.formatDateTime(item.updatedAt, prefs.digitStyle)
                                } else ""
                                Text("Google Drive • $sizeKb KB • $dateStr", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { pendingDriveRestoreItem = item },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("drive_restore_btn_${item.fullPath}")
                                ) { Text("استعادة") }
                                IconButton(
                                    onClick = { pendingDriveDeleteItem = item },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف من Drive", tint = ext.loss)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete individual local backup entry confirmation
    pendingDeleteLocalEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteLocalEntry = null },
            title = { Text("حذف ملف النسخة الاحتياطية") },
            text = { Text("سيتم حذف ملف النسخة (${entry.name}) فقط دون التأثير على قاعدة بيانات المتجر الحية. هل تريد المتابعة؟") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteLocalEntry = null
                        onDeleteLocalEntry(entry)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss)
                ) { Text("حذف الملف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteLocalEntry = null }) { Text("إلغاء") }
            }
        )
    }

    // Google Drive Restore confirmation with portable decryption password input
    pendingDriveRestoreItem?.let { item ->
        var restorePassphrase by remember(item.fullPath, prefs.cloudBackupPassphrase) {
            mutableStateOf(prefs.cloudBackupPassphrase)
        }
        var showRestorePass by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pendingDriveRestoreItem = null },
            title = { Text("استعادة النسخة من Google Drive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "سيتم أخذ نسخة أمان تلقائية أولاً ثم تنزيل وفك تشفير (${item.name}) والتحقق من سلامة SQLite.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it },
                        label = { Text("كلمة سر فك التشفير") },
                        singleLine = true,
                        visualTransformation = if (showRestorePass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showRestorePass = !showRestorePass }) {
                                Icon(
                                    if (showRestorePass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showRestorePass) "إخفاء كلمة السر" else "إظهار كلمة السر"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("drive_restore_passphrase_input")
                    )
                    if (restorePassphrase.isBlank()) {
                        Text(
                            "أدخل نفس كلمة السر المستخدمة عند إنشاء هذه النسخة.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosenPass = restorePassphrase.trim()
                        pendingDriveRestoreItem = null
                        if (onVerifyAdminPin != null) {
                            pendingAdminPinAction = Triple(
                                "استعادة من Google Drive",
                                "استعادة النسخة السحابية (${item.name}) واستبدال البيانات يتطلب رمز PIN المدير."
                            ) {
                                onDriveAction(PendingDriveAction.Restore(item, chosenPass), true)
                            }
                        } else {
                            onDriveAction(PendingDriveAction.Restore(item, chosenPass), true)
                        }
                    },
                    enabled = restorePassphrase.trim().isNotEmpty(),
                    modifier = Modifier.testTag("drive_restore_confirm_btn")
                ) { Text("استعادة الآن") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDriveRestoreItem = null }) { Text("إلغاء") }
            }
        )
    }

    // Google Drive Delete confirmation
    pendingDriveDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDriveDeleteItem = null },
            title = { Text("حذف النسخة من Google Drive") },
            text = { Text("هل أنت متأكد من حذف (${item.name}) من مجلد النسخ الاحتياطي في Google Drive؟") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDriveDeleteItem = null
                        onDriveAction(PendingDriveAction.Delete(item), true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDriveDeleteItem = null }) { Text("إلغاء") }
            }
        )
    }

    // Double Confirmation 1/2: Delete Local Store Data Only (Keep Users, Workers & Login History)
    if (storeKeepAuthWipeStep == 1) {
        AlertDialog(
            onDismissRequest = { storeKeepAuthWipeStep = 0 },
            modifier = Modifier.testTag("wipe_keep_auth_step1_dialog"),
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.warning) },
            title = { Text("تحذير: حذف بيانات المتجر فقط (خطوة 1 من 2)") },
            text = {
                Text("سيتم حذف جميع الأصناف والفواتير والديون والمصاريف والزبائن والموردين من الهاتف، مع الإبقاء التام على حسابك وحسابات الموظفين وصلاحياتهم وسجلات تسجيل الدخول دون تسجيل خروج. سيُحفظ قبل ذلك ملف نسخة أمان (.db).")
            },
            confirmButton = {
                Button(
                    onClick = { storeKeepAuthWipeStep = 2 },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.warning),
                    modifier = Modifier.testTag("wipe_keep_auth_step1_next")
                ) { Text("متابعة للتأكيد النهائي") }
            },
            dismissButton = {
                TextButton(onClick = { storeKeepAuthWipeStep = 0 }) { Text("إلغاء") }
            }
        )
    } else if (storeKeepAuthWipeStep == 2) {
        AlertDialog(
            onDismissRequest = { storeKeepAuthWipeStep = 0 },
            modifier = Modifier.testTag("wipe_keep_auth_step2_dialog"),
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = ext.loss) },
            title = { Text("التأكيد النهائي (خطوة 2 من 2)") },
            text = {
                Text("هل تؤكد حفظ نسخة أمان الآن ثم تفريغ بيانات المتجر مع بقاء المستخدمين والموظفين وسجلات دخولهم؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        storeKeepAuthWipeStep = 0
                        if (onVerifyAdminPin != null) {
                            pendingAdminPinAction = Triple(
                                "تفريغ بيانات المتجر",
                                "حذف بيانات المتجر المحلية (مع إبقاء الحسابات) يتطلب رمز PIN المدير."
                            ) {
                                onDeleteLocalStorePreservingAuth()
                            }
                        } else {
                            onDeleteLocalStorePreservingAuth()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_keep_auth_step2_confirm")
                ) { Text("حفظ نسخة الأمان وحذف بيانات المتجر") }
            },
            dismissButton = {
                TextButton(onClick = { storeKeepAuthWipeStep = 0 }) { Text("تراجع") }
            }
        )
    }

    // Double Confirmation 1/2: Delete Local Store Database (with Mandatory Safety Backup)
    if (localWipeStep == 1) {
        AlertDialog(
            onDismissRequest = { localWipeStep = 0 },
            modifier = Modifier.testTag("wipe_local_db_step1_dialog"),
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.loss) },
            title = { Text("تحذير: حذف قواعد البيانات المحلية (خطوة 1 من 2)") },
            text = {
                Text("سيؤدي هذا الإجراء إلى تفريغ جميع المنتجات والفواتير والديون والحسابات المحلية وإعادة التطبيق للإعداد الأولي. قبل الحذف سيحفظ التطبيق نسخة أمان تلقائية في مجلد النسخ الاحتياطي.")
            },
            confirmButton = {
                Button(
                    onClick = { localWipeStep = 2 },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_local_db_step1_next")
                ) { Text("متابعة للتأكيد النهائي") }
            },
            dismissButton = {
                TextButton(onClick = { localWipeStep = 0 }) { Text("إلغاء") }
            }
        )
    } else if (localWipeStep == 2) {
        AlertDialog(
            onDismissRequest = { localWipeStep = 0 },
            modifier = Modifier.testTag("wipe_local_db_step2_dialog"),
            icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = ext.loss) },
            title = { Text("التأكيد النهائي (خطوة 2 من 2)") },
            text = {
                Text("هل أنت متأكد تماماً من حفظ نسخة أمان الآن ثم حذف جميع بيانات المتجر المحلية في الهاتف؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        localWipeStep = 0
                        if (onVerifyAdminPin != null) {
                            pendingAdminPinAction = Triple(
                                "حذف قاعدة البيانات بالكامل",
                                "حذف جميع قواعد البيانات المحلية والحسابات يتطلب رمز PIN المدير."
                            ) {
                                onDeleteLocalStoreDatabase()
                            }
                        } else {
                            onDeleteLocalStoreDatabase()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_local_db_step2_confirm")
                ) { Text("حفظ نسخة الأمان وحذف البيانات") }
            },
            dismissButton = {
                TextButton(onClick = { localWipeStep = 0 }) { Text("تراجع") }
            }
        )
    }

    // Double Confirmation 1/2: Complete Wipe of ALL App Data & Device Files (NO safety copy)
    if (wipeAllFilesStep == 1) {
        AlertDialog(
            onDismissRequest = { wipeAllFilesStep = 0 },
            modifier = Modifier.testTag("wipe_all_files_step1_dialog"),
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.loss) },
            title = { Text("تحذير شديد: حذف كامل من ملفات الجهاز (1 من 2)") },
            text = {
                Text("سيتم حذف جميع بيانات المتجر والحسابات وكل النسخ الاحتياطية (الداخلية ومجلد SAF) والملفات المصدرة وملفات التطبيق من الجهاز نهائياً دون الاحتفاظ بأي نسخة أمان.")
            },
            confirmButton = {
                Button(
                    onClick = { wipeAllFilesStep = 2 },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_all_files_step1_next")
                ) { Text("متابعة للتأكيد النهائي") }
            },
            dismissButton = {
                TextButton(onClick = { wipeAllFilesStep = 0 }) { Text("إلغاء") }
            }
        )
    } else if (wipeAllFilesStep == 2) {
        AlertDialog(
            onDismissRequest = { wipeAllFilesStep = 0 },
            modifier = Modifier.testTag("wipe_all_files_step2_dialog"),
            icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = ext.loss) },
            title = { Text("التأكيد النهائي للحذف الكامل (2 من 2)") },
            text = {
                Text("لا يمكن التراجع بعد هذه الخطوة أو استعادة أي نسخة محلية من الجهاز. هل تريد مسح جميع البيانات والملفات نهائياً الآن؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        wipeAllFilesStep = 0
                        if (onVerifyAdminPin != null) {
                            pendingAdminPinAction = Triple(
                                "حذف جميع البيانات والملفات من الجهاز",
                                "المسح الكامل لقاعدة البيانات وكل النسخ والملفات من الجهاز يتطلب رمز PIN المدير."
                            ) {
                                onWipeAllDeviceFiles()
                            }
                        } else {
                            onWipeAllDeviceFiles()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_all_files_step2_confirm")
                ) { Text("مسح كل شيء نهائياً") }
            },
            dismissButton = {
                TextButton(onClick = { wipeAllFilesStep = 0 }) { Text("تراجع") }
            }
        )
    }

    // Double Confirmation 1/2: Delete Firebase Cloud Data (Local SQLite Untouched)
    if (firebaseWipeStep == 1) {
        AlertDialog(
            onDismissRequest = { firebaseWipeStep = 0 },
            modifier = Modifier.testTag("wipe_firebase_step1_dialog"),
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.warning) },
            title = { Text("تحذير: حذف بيانات فايربيس (خطوة 1 من 2)") },
            text = {
                Text("سيتم إلغاء ربط حساب Google/Firebase وإيقاف الاتصال السحابي وإزالة أي نسخ مرتبطة إن وُجدت، مع الحفاظ التام على جميع بيانات المتجر المحلية في SQLite بنسبة 100%.")
            },
            confirmButton = {
                Button(
                    onClick = { firebaseWipeStep = 2 },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_firebase_step1_next")
                ) { Text("متابعة للتأكيد النهائي") }
            },
            dismissButton = {
                TextButton(onClick = { firebaseWipeStep = 0 }) { Text("إلغاء") }
            }
        )
    } else if (firebaseWipeStep == 2) {
        AlertDialog(
            onDismissRequest = { firebaseWipeStep = 0 },
            modifier = Modifier.testTag("wipe_firebase_step2_dialog"),
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = ext.loss) },
            title = { Text("التأكيد النهائي لحذف بيانات فايربيس (2 من 2)") },
            text = {
                Text("هل تؤكد حذف ارتباط Firebase وإيقاف السحابة؟ لن تتأثر قاعدة البيانات المحلية أبداً.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        firebaseWipeStep = 0
                        onDeleteFirebaseCloudData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("wipe_firebase_step2_confirm")
                ) { Text("تأكيد الحذف") }
            },
            dismissButton = {
                TextButton(onClick = { firebaseWipeStep = 0 }) { Text("إلغاء") }
            }
        )
    }

    inspectedJsonBundle?.let { bundle ->
        val scope = bundle.resolvedScope()
        AlertDialog(
            onDismissRequest = onClearJsonInspection,
            title = { Text("استيراد ملف JSON (${scope.labelAr})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "تم فحص الملف بنجاح: يحتوي على ${bundle.totalRecordCount()} سجل (${bundle.categories.size} تصنيف، ${bundle.products.size} صنف، ${bundle.salesInvoices.size} فاتورة بيع، ${bundle.purchaseInvoices.size} فاتورة شراء).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "ملاحظة أمان: سيقوم التطبيق تلقائياً بحفظ نسخة احتياطية كاملة بصيغة (.db) قبل تنفيذ أي خيار.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.profit
                    )
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onConfirmJsonImport(JsonRestoreMode.SMART_MERGE) },
                        modifier = Modifier.fillMaxWidth().testTag("json_confirm_smart_merge_btn")
                    ) {
                        Text(JsonRestoreMode.SMART_MERGE.labelAr)
                    }
                    if (scope == JsonExportScope.FULL) {
                        OutlinedButton(
                            onClick = {
                                if (onVerifyAdminPin != null) {
                                    pendingAdminPinAction = Triple(
                                        "استبدال كامل من JSON",
                                        "استبدال قاعدة البيانات بالكامل بملف JSON يتطلب رمز PIN المدير."
                                    ) {
                                        onConfirmJsonImport(JsonRestoreMode.FULL_REPLACE)
                                    }
                                } else {
                                    onConfirmJsonImport(JsonRestoreMode.FULL_REPLACE)
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.loss),
                            modifier = Modifier.fillMaxWidth().testTag("json_confirm_full_replace_btn")
                        ) {
                            Text(JsonRestoreMode.FULL_REPLACE.labelAr)
                        }
                    }
                    TextButton(onClick = onClearJsonInspection, modifier = Modifier.align(Alignment.End)) {
                        Text("إلغاء")
                    }
                }
            }
        )
    }

    inspectedInvoicesBundle?.let { bundle ->
        InvoicesOnlyImportConfirmDialog(
            bundle = bundle,
            onConfirmMode = onConfirmInvoicesOnlyImport,
            onDismiss = onClearInvoicesInspection
        )
    }

    pendingAdminPinAction?.let { (title, desc, action) ->
        if (onVerifyAdminPin != null) {
            com.example.ui.components.AdminPinVerificationDialog(
                title = title,
                actionDescription = desc,
                onVerifyPin = { pin -> onVerifyAdminPin(pin, title) },
                onVerified = {
                    pendingAdminPinAction = null
                    action()
                },
                onDismiss = { pendingAdminPinAction = null }
            )
        }
    }
}

@Composable
fun InvoicesOnlyImportConfirmDialog(
    bundle: JsonPortableDatabaseBundle,
    onConfirmMode: (InvoicesOnlyImportMode) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    val summary = bundle.invoiceExportSummary
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("invoices_only_import_dialog"),
        title = { Text("استيراد الفواتير فقط", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "فواتير البيع: ${bundle.salesInvoices.size} • فواتير الشراء: ${bundle.purchaseInvoices.size} • البنود: ${bundle.salesInvoiceItems.size + bundle.purchaseInvoiceItems.size}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "الدفعات المرتبطة: ${bundle.payments.size} • الديون المرتبطة: ${bundle.debts.size} • المرتجعات: ${bundle.returns.size}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (summary != null) {
                    Text(
                        "نقدي: ${summary.cashInvoicesCount} • تقسيط: ${summary.installmentInvoicesCount} • دين: ${summary.debtInvoicesCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "لن تتأثر الأصناف أو التصنيفات أو المستخدمون الحاليون، وسيتم أخذ نسخة أمان (.db) تلقائياً قبل الاستيراد.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.profit
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onConfirmMode(InvoicesOnlyImportMode.SKIP_DUPLICATES) },
                    modifier = Modifier.fillMaxWidth().testTag("invoices_import_skip_duplicates_btn")
                ) {
                    Text(InvoicesOnlyImportMode.SKIP_DUPLICATES.labelAr)
                }
                OutlinedButton(
                    onClick = { onConfirmMode(InvoicesOnlyImportMode.UPSERT_OVERWRITE) },
                    modifier = Modifier.fillMaxWidth().testTag("invoices_import_upsert_btn")
                ) {
                    Text(InvoicesOnlyImportMode.UPSERT_OVERWRITE.labelAr)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("إلغاء")
                }
            }
        }
    )
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
