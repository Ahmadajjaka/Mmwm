package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.StressTestPreset
import com.example.data.repository.AppBroadcast
import com.example.data.repository.BroadcastSeverity
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseTypeOption
import com.example.ui.components.BroadcastAdminSection
import com.example.ui.components.StressTestAdminSection
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.LicenseAdminUiState
import com.example.ui.viewmodel.StressTestUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Secret modal dialog invoked ONLY by the hidden triple-tap + right-swipe gesture
 * when no active verified owner session exists (or on the owner's own pinned device).
 */
@Composable
fun SecretOwnerAuthDialog(
    isBusy: Boolean,
    errorMessage: String?,
    onSignInOwner: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("secret_owner_auth_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MamoGlassColors.BlueRoyal
            )
        },
        title = {
            Text(
                text = "التحقق من الصلاحية الإدارية",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "يرجى متابعة التوثيق عبر حساب Google المعتمد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("owner_gate_error_text")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSignInOwner,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MamoGlassColors.BlueRoyal,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("owner_google_signin_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جاري التوثيق...")
                } else {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("متابعة عبر Google", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier.testTag("secret_owner_auth_cancel_button")
            ) {
                Text("إغلاق")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicenseAdminScreen(
    uiState: LicenseAdminUiState,
    onBack: () -> Unit,
    onGenerateLicense: (String, LicenseTypeOption) -> Unit,
    onGenerateBatch: (Int, String, LicenseTypeOption) -> Unit = { _, note, type ->
        onGenerateLicense(note, type)
    },
    onTransferLicense: (CloudLicenseRecord) -> Unit = {},
    onRenewLicense: (CloudLicenseRecord, Int, Boolean) -> Unit = { _, _, _ -> },
    onToggleRevokeLicense: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteUnusedLicense: (String) -> Unit,
    onSignOutOwner: () -> Unit = {},
    onRetryLockGate: () -> Unit = {},
    onRecheckGate: () -> Unit = {},
    broadcasts: List<AppBroadcast> = emptyList(),
    isPublishingBroadcast: Boolean = false,
    broadcastStatusMessage: String? = null,
    broadcastErrorMessage: String? = null,
    onPublishBroadcast: (String, String, BroadcastSeverity) -> Unit = { _, _, _ -> },
    onDeleteBroadcast: (String) -> Unit = {},
    stressTestState: StressTestUiState = StressTestUiState(),
    onSelectStressPreset: (StressTestPreset) -> Unit = {},
    onStartStressTest: (StressTestPreset) -> Unit = {},
    onCancelStressTest: () -> Unit = {},
    onRunStressBenchmarks: () -> Unit = {},
    onClearStressTestData: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = LocalMamoColors.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var noteInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(LicenseTypeOption.PERMANENT) }
    var batchCount by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(LicenseFilterMode.ALL) }
    var copiedKey by remember { mutableStateOf<String?>(null) }
    var pendingDeleteKey by remember { mutableStateOf<String?>(null) }
    var pendingRevokeRecord by remember { mutableStateOf<CloudLicenseRecord?>(null) }
    var pendingTransferRecord by remember { mutableStateOf<CloudLicenseRecord?>(null) }
    var pendingRenewRecord by remember { mutableStateOf<CloudLicenseRecord?>(null) }

    val dateFormatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }

    // Fail-closed guard: never keep this screen accessible if owner session is missing or dropped
    LaunchedEffect(uiState.isOwnerVerified) {
        if (!uiState.isOwnerVerified) {
            onBack()
        }
    }

    LaunchedEffect(copiedKey) {
        if (copiedKey != null) {
            delay(1800L)
            copiedKey = null
        }
    }

    val stats by remember(uiState.licenses) {
        derivedStateOf {
            var unused = 0
            var used = 0
            var revoked = 0
            uiState.licenses.forEach { rec ->
                when {
                    rec.revoked -> revoked++
                    rec.used -> used++
                    else -> unused++
                }
            }
            Triple(unused, used, revoked)
        }
    }

    val filteredLicenses by remember(uiState.licenses, filterMode, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase(Locale.US)
            uiState.licenses.filter { rec ->
                val matchesFilter = when (filterMode) {
                    LicenseFilterMode.ALL -> true
                    LicenseFilterMode.UNUSED -> !rec.used && !rec.revoked
                    LicenseFilterMode.USED -> rec.used && !rec.revoked
                    LicenseFilterMode.EXPIRING -> rec.isExpiringSoon || (rec.used && !rec.revoked && rec.isExpiredNow)
                    LicenseFilterMode.REVOKED -> rec.revoked
                }
                val matchesSearch = q.isEmpty() ||
                    rec.key.lowercase(Locale.US).contains(q) ||
                    rec.note.lowercase(Locale.US).contains(q) ||
                    rec.deviceFingerprint.orEmpty().lowercase(Locale.US).contains(q)
                matchesFilter && matchesSearch
            }
        }
    }

    val shareTextIntent: (String, String) -> Unit = { text, chooserTitle ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    val shareLicenseKey: (CloudLicenseRecord) -> Unit = { record ->
        val shareText = buildString {
            appendLine("مفتاح ترخيص تطبيق متجر خردوات المامو:")
            appendLine(record.key)
            appendLine("نوع الترخيص: ${record.licenseType.labelAr}")
            if (record.note.isNotBlank()) appendLine("ملاحظة: ${record.note}")
            append("يُستخدم المفتاح لمرة واحدة فقط ويرتبط ببصمة جهازك.")
        }
        shareTextIntent(shareText, "إرسال مفتاح الترخيص")
    }

    val formatBatchShareText: (List<CloudLicenseRecord>) -> String = { batch ->
        buildString {
            appendLine("مفاتيح ترخيص متجر خردوات المامو (${batch.size} مفاتيح - ${batch.first().licenseType.labelAr}):")
            batch.forEachIndexed { idx, rec ->
                append("${idx + 1}) ${rec.key}")
                if (rec.note.isNotBlank()) append(" — ${rec.note}")
                appendLine()
            }
            append("يُستخدم كل مفتاح لمرة واحدة فقط ويرتبط ببصمة الجهاز.")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("لوحة المالك — التوليد والمراقبة") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("license_admin_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSignOutOwner,
                        modifier = Modifier.testTag("license_admin_signout_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "إنهاء جلسة المالك")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("license_admin_screen"),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!uiState.isOwnerVerified) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("التراخيص (${uiState.licenses.size})") },
                            icon = { Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("license_admin_tab_licenses")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("السجل (${uiState.auditLogs.size})") },
                            icon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("license_admin_tab_audit")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("إشعارات (${broadcasts.size})") },
                            icon = { Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("license_admin_tab_broadcasts")
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            text = { Text("التحمل") },
                            icon = { Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("license_admin_tab_stress_test")
                        )
                    }

                    if (selectedTab == 0) {
                        val (unusedCount, usedCount, revokedCount) = stats
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("license_admin_licenses_list"),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "owner_gate_banner") {
                                OwnerGateStatusBanner(
                                    lockState = uiState.ownerGateLockState,
                                    onRetryLockGate = onRetryLockGate,
                                    onRecheckGate = onRecheckGate
                                )
                            }

                            if (uiState.clockRollbackDetected) {
                                item(key = "clock_rollback_banner") {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = HeroOrangeCta.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, HeroOrangeCta.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("license_admin_clock_rollback_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Warning,
                                                contentDescription = "تنبيه إرجاع تاريخ الجهاز",
                                                tint = HeroOrangeCta,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "تم اكتشاف إرجاع تاريخ الجهاز وتم تثبيت عداد الأيام المتبقية لمنع زيادتها. يرجى ضبط التاريخ الصحيح.",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "stats_row") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LicenseStatBox("الإجمالي", uiState.licenses.size.toString(), MamoGlassColors.BlueRoyal, Modifier.weight(1f).testTag("license_stat_total"))
                                    LicenseStatBox("متاح", unusedCount.toString(), DeepEmeraldAction, Modifier.weight(1f).testTag("license_stat_unused"))
                                    LicenseStatBox("مُفعّل", usedCount.toString(), HeroOrangeCta, Modifier.weight(1f).testTag("license_stat_used"))
                                    LicenseStatBox("موقوف", revokedCount.toString(), MaterialTheme.colorScheme.error, Modifier.weight(1f).testTag("license_stat_revoked"))
                                }
                            }

                            item(key = "generator_card") {
                                LicenseGeneratorCard(
                                    signedInEmail = uiState.signedInEmail,
                                    selectedType = selectedType,
                                    batchCount = batchCount,
                                    noteInput = noteInput,
                                    isGenerating = uiState.isGenerating,
                                    onSelectType = { selectedType = it },
                                    onSelectBatchCount = { batchCount = it },
                                    onNoteChange = { noteInput = it },
                                    onGenerate = {
                                        if (batchCount > 1) {
                                            onGenerateBatch(batchCount, noteInput, selectedType)
                                        } else {
                                            onGenerateLicense(noteInput, selectedType)
                                        }
                                        noteInput = ""
                                    }
                                )
                            }

                            if (uiState.lastGeneratedBatch.size > 1) {
                                item(key = "generated_batch_card") {
                                    val batch = uiState.lastGeneratedBatch
                                    GeneratedBatchCard(
                                        batch = batch,
                                        isCopied = copiedKey == "__BATCH__",
                                        onCopyAll = {
                                            clipboard.setText(AnnotatedString(batch.joinToString("\n") { it.key }))
                                            copiedKey = "__BATCH__"
                                        },
                                        onShareAll = {
                                            shareTextIntent(formatBatchShareText(batch), "مشاركة دفعة مفاتيح الترخيص")
                                        }
                                    )
                                }
                            } else uiState.lastGeneratedLicense?.let { fresh ->
                                item(key = "generated_single_card") {
                                    SingleGeneratedLicenseCard(
                                        fresh = fresh,
                                        isCopied = copiedKey == fresh.key,
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(fresh.key))
                                            copiedKey = fresh.key
                                        },
                                        onShare = { shareLicenseKey(fresh) }
                                    )
                                }
                            }

                            item(key = "status_banner") {
                                AnimatedVisibility(visible = !uiState.errorMessage.isNullOrBlank() || !uiState.statusMessage.isNullOrBlank()) {
                                    val isError = !uiState.errorMessage.isNullOrBlank()
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isError) MaterialTheme.colorScheme.errorContainer else MamoGlassColors.BlueTint,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = uiState.errorMessage ?: uiState.statusMessage.orEmpty(),
                                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MamoGlassColors.InkNavy,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }

                            item(key = "filter_bar") {
                                LicenseFilterBar(
                                    searchQuery = searchQuery,
                                    filterMode = filterMode,
                                    onSearchChange = { searchQuery = it },
                                    onFilterChange = { filterMode = it }
                                )
                            }

                            if (uiState.isLoadingList && uiState.licenses.isEmpty()) {
                                item(key = "loading_licenses") {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                }
                            } else if (filteredLicenses.isEmpty()) {
                                item(key = "empty_licenses") {
                                    EmptyLicensesPlaceholder(extBorder = ext.cardBorder)
                                }
                            } else {
                                items(filteredLicenses, key = { it.key }) { record ->
                                    LicenseMonitorCard(
                                        record = record,
                                        isCopied = copiedKey == record.key,
                                        isDeleting = uiState.deletingKey == record.key,
                                        isTogglingRevoke = uiState.togglingRevokeKey == record.key,
                                        isTransferring = uiState.transferringKey == record.key,
                                        isRenewing = uiState.renewingKey == record.key,
                                        dateFormatter = dateFormatter,
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(record.key))
                                            copiedKey = record.key
                                        },
                                        onShare = { shareLicenseKey(record) },
                                        onRequestRenew = { pendingRenewRecord = record },
                                        onRequestTransfer = { pendingTransferRecord = record },
                                        onRequestToggleRevoke = { pendingRevokeRecord = record },
                                        onRequestDelete = { pendingDeleteKey = record.key }
                                    )
                                }
                            }
                        }
                    } else if (selectedTab == 1) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("license_admin_audit_list"),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.isLoadingAuditLogs && uiState.auditLogs.isEmpty()) {
                                item(key = "loading_audit") {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                }
                            } else if (uiState.auditLogs.isEmpty()) {
                                item(key = "empty_audit") {
                                    EmptyAuditPlaceholder(extBorder = ext.cardBorder)
                                }
                            } else {
                                items(uiState.auditLogs, key = { it.id }) { log ->
                                    AdminAuditLogCard(log = log, dateFormatter = dateFormatter, extBorder = ext.cardBorder)
                                }
                            }
                        }
                    } else if (selectedTab == 2) {
                        BroadcastAdminSection(
                            broadcasts = broadcasts,
                            isPublishing = isPublishingBroadcast,
                            statusMessage = broadcastStatusMessage,
                            errorMessage = broadcastErrorMessage,
                            onPublish = onPublishBroadcast,
                            onDelete = onDeleteBroadcast,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        StressTestAdminSection(
                            uiState = stressTestState,
                            onSelectPreset = onSelectStressPreset,
                            onStartTest = onStartStressTest,
                            onCancelRun = onCancelStressTest,
                            onRunBenchmarks = onRunStressBenchmarks,
                            onClearStressData = onClearStressTestData,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    pendingDeleteKey?.let { keyToDelete ->
        DeleteLicenseDialog(
            keyToDelete = keyToDelete,
            onConfirm = {
                pendingDeleteKey = null
                onDeleteUnusedLicense(keyToDelete)
            },
            onDismiss = { pendingDeleteKey = null }
        )
    }

    pendingRevokeRecord?.let { target ->
        ToggleRevokeLicenseDialog(
            target = target,
            onConfirm = { willRevoke ->
                pendingRevokeRecord = null
                onToggleRevokeLicense(target.key, willRevoke)
            },
            onDismiss = { pendingRevokeRecord = null }
        )
    }

    pendingTransferRecord?.let { target ->
        TransferLicenseDialog(
            target = target,
            onConfirm = {
                pendingTransferRecord = null
                onTransferLicense(target)
            },
            onDismiss = { pendingTransferRecord = null }
        )
    }

    pendingRenewRecord?.let { target ->
        RenewLicenseDialog(
            target = target,
            onConfirm = { addDays, upgradePermanent ->
                pendingRenewRecord = null
                onRenewLicense(target, addDays, upgradePermanent)
            },
            onDismiss = { pendingRenewRecord = null }
        )
    }
}

@Composable
private fun EmptyLicensesPlaceholder(extBorder: Color) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, extBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
            Text("لا توجد مفاتيح مطابقة بعد", fontWeight = FontWeight.Bold)
            Text(
                "اضغط على زر التوليد أعلاه لإنشاء مفتاح فوري أو دفعة مفاتيح.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyAuditPlaceholder(extBorder: Color) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, extBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
            Text("لا توجد عمليات مسجلة بعد", fontWeight = FontWeight.Bold)
            Text(
                "يتم تسجيل عمليات التوليد والدفعات والنقل والتجديد والإلغاء هنا تلقائياً.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
