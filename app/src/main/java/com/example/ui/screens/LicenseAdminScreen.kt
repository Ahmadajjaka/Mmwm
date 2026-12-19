package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.AdminAuditLogRecord
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseTypeOption
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.LicenseAdminUiState
import com.example.ui.viewmodel.OwnerGateLockUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LicenseFilterMode(val label: String) {
    ALL("الكل"),
    UNUSED("متاح"),
    USED("مُفعّل"),
    REVOKED("موقوف")
}

/**
 * Secret modal dialog invoked ONLY by a hidden long-press gesture when no active verified owner session exists.
 * Never reveals owner email or internal system details.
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LicenseAdminScreen(
    uiState: LicenseAdminUiState,
    onBack: () -> Unit,
    onGenerateLicense: (String, LicenseTypeOption) -> Unit,
    onToggleRevokeLicense: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteUnusedLicense: (String) -> Unit,
    onSignOutOwner: () -> Unit = {},
    onRetryLockGate: () -> Unit = {},
    onRecheckGate: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = LocalMamoColors.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var noteInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(LicenseTypeOption.PERMANENT) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(LicenseFilterMode.ALL) }
    var copiedKey by remember { mutableStateOf<String?>(null) }
    var pendingDeleteKey by remember { mutableStateOf<String?>(null) }
    var pendingRevokeRecord by remember { mutableStateOf<CloudLicenseRecord?>(null) }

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

    val shareLicenseKey: (CloudLicenseRecord) -> Unit = { record ->
        val shareText = buildString {
            appendLine("مفتاح ترخيص تطبيق متجر خردوات المامو:")
            appendLine(record.key)
            appendLine("نوع الترخيص: ${record.licenseType.labelAr}")
            if (record.note.isNotBlank()) {
                appendLine("ملاحظة: ${record.note}")
            }
            append("يُستخدم المفتاح لمرة واحدة فقط ويرتبط ببصمة جهازك.")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "إرسال مفتاح الترخيص"))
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
                    TabRow(selectedTabIndex = selectedTab) {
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
                            text = { Text("سجل الإدارة (${uiState.auditLogs.size})") },
                            icon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("license_admin_tab_audit")
                        )
                    }

                    if (selectedTab == 0) {
                        val totalCount = uiState.licenses.size
                        val unusedCount = uiState.licenses.count { !it.used && !it.revoked }
                        val usedCount = uiState.licenses.count { it.used && !it.revoked }
                        val revokedCount = uiState.licenses.count { it.revoked }

                        val filteredLicenses = remember(uiState.licenses, filterMode, searchQuery) {
                            val q = searchQuery.trim().lowercase(Locale.US)
                            uiState.licenses.filter { rec ->
                                val matchesFilter = when (filterMode) {
                                    LicenseFilterMode.ALL -> true
                                    LicenseFilterMode.UNUSED -> !rec.used && !rec.revoked
                                    LicenseFilterMode.USED -> rec.used && !rec.revoked
                                    LicenseFilterMode.REVOKED -> rec.revoked
                                }
                                val matchesSearch = q.isEmpty() ||
                                    rec.key.lowercase(Locale.US).contains(q) ||
                                    rec.note.lowercase(Locale.US).contains(q) ||
                                    rec.deviceFingerprint.orEmpty().lowercase(Locale.US).contains(q)
                                matchesFilter && matchesSearch
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("license_admin_licenses_list"),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                OwnerGateStatusBanner(
                                    lockState = uiState.ownerGateLockState,
                                    onRetryLockGate = onRetryLockGate,
                                    onRecheckGate = onRecheckGate
                                )
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LicenseStatBox(
                                        title = "الإجمالي",
                                        value = totalCount.toString(),
                                        accent = MamoGlassColors.BlueRoyal,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("license_stat_total")
                                    )
                                    LicenseStatBox(
                                        title = "متاح",
                                        value = unusedCount.toString(),
                                        accent = DeepEmeraldAction,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("license_stat_unused")
                                    )
                                    LicenseStatBox(
                                        title = "مُفعّل",
                                        value = usedCount.toString(),
                                        accent = HeroOrangeCta,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("license_stat_used")
                                    )
                                    LicenseStatBox(
                                        title = "موقوف",
                                        value = revokedCount.toString(),
                                        accent = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("license_stat_revoked")
                                    )
                                }
                            }

                            item {
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, MamoGlassColors.BlueRoyal.copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "توليد مفتاح ترخيص جديد",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            uiState.signedInEmail?.takeIf { it.isNotBlank() }?.let { ownerMail ->
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MamoGlassColors.BlueTint
                                                ) {
                                                    Text(
                                                        text = ownerMail,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MamoGlassColors.BlueRoyal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = "نوع الترخيص ومدته:",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            LicenseTypeOption.entries.forEach { option ->
                                                FilterChip(
                                                    selected = selectedType == option,
                                                    onClick = { selectedType = option },
                                                    label = { Text(option.labelAr) },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("license_type_chip_${option.name}")
                                                )
                                            }
                                        }

                                        OutlinedTextField(
                                            value = noteInput,
                                            onValueChange = { noteInput = it },
                                            label = { Text("اسم الزبون / ملاحظة (اختياري)") },
                                            placeholder = { Text("مثال: متجر النور - حلب") },
                                            singleLine = true,
                                            enabled = !uiState.isGenerating,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("owner_license_note_input")
                                        )

                                        Button(
                                            onClick = {
                                                onGenerateLicense(noteInput, selectedType)
                                                noteInput = ""
                                            },
                                            enabled = !uiState.isGenerating,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = HeroOrangeCta,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("generate_license_button")
                                        ) {
                                            if (uiState.isGenerating) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Text("جاري التوليد والحفظ...")
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.AddCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "توليد مفتاح (${selectedType.labelAr})",
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            uiState.lastGeneratedLicense?.let { fresh ->
                                item {
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = DeepEmeraldAction.copy(alpha = 0.12f)
                                        ),
                                        border = BorderStroke(1.5.dp, VibrantEmerald),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "جاهز للتسليم للزبون (${fresh.licenseType.labelAr}):",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = DeepEmeraldAction
                                            )
                                            Text(
                                                text = fresh.key,
                                                style = TextStyle(
                                                    fontFamily = InterFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 18.sp,
                                                    letterSpacing = 1.sp,
                                                    textDirection = TextDirection.Ltr
                                                ),
                                                modifier = Modifier.testTag("last_generated_license_key")
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboard.setText(AnnotatedString(fresh.key))
                                                        copiedKey = fresh.key
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("copy_generated_license_button")
                                                ) {
                                                    Icon(
                                                        imageVector = if (copiedKey == fresh.key) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(if (copiedKey == fresh.key) "تم النسخ" else "نسخ المفتاح")
                                                }
                                                Button(
                                                    onClick = { shareLicenseKey(fresh) },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = DeepEmeraldAction,
                                                        contentColor = Color.White
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("share_generated_license_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Share,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("إرسال للزبون")
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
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

                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        label = { Text("بحث بالمفتاح أو اسم الزبون أو بصمة الجهاز") },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("license_search_input")
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        LicenseFilterMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = filterMode == mode,
                                                onClick = { filterMode = mode },
                                                label = { Text(mode.label) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            )
                                        }
                                    }
                                }
                            }

                            if (uiState.isLoadingList && uiState.licenses.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            } else if (filteredLicenses.isEmpty()) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, ext.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Key,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(30.dp)
                                            )
                                            Text(
                                                text = "لا توجد مفاتيح مطابقة بعد",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "اضغط على زر التوليد أعلاه لإنشاء مفتاح فوري ومراقبة التفعيلات.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(filteredLicenses, key = { it.key }) { record ->
                                    LicenseMonitorCard(
                                        record = record,
                                        isCopied = copiedKey == record.key,
                                        isDeleting = uiState.deletingKey == record.key,
                                        isTogglingRevoke = uiState.togglingRevokeKey == record.key,
                                        dateFormatter = dateFormatter,
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(record.key))
                                            copiedKey = record.key
                                        },
                                        onShare = { shareLicenseKey(record) },
                                        onRequestToggleRevoke = { pendingRevokeRecord = record },
                                        onRequestDelete = { pendingDeleteKey = record.key }
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("license_admin_audit_list"),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.isLoadingAuditLogs && uiState.auditLogs.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            } else if (uiState.auditLogs.isEmpty()) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, ext.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.History,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(30.dp)
                                            )
                                            Text("لا توجد عمليات مسجلة بعد", fontWeight = FontWeight.Bold)
                                            Text(
                                                "يتم تسجيل عمليات التوليد والإلغاء والحذف والمصادقة هنا تلقائياً.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(uiState.auditLogs, key = { it.id }) { log ->
                                    AdminAuditLogCard(log = log, dateFormatter = dateFormatter, extBorder = ext.cardBorder)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteKey?.let { keyToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteKey = null },
            title = { Text("حذف المفتاح غير المستخدم؟") },
            text = { Text("سيتم حذف المفتاح $keyToDelete نهائياً ولن يتمكن أي زبون من استخدامه.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteKey = null
                        onDeleteUnusedLicense(keyToDelete)
                    }
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteKey = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    pendingRevokeRecord?.let { target ->
        val willRevoke = !target.revoked
        AlertDialog(
            onDismissRequest = { pendingRevokeRecord = null },
            title = {
                Text(if (willRevoke) "إيقاف / إلغاء الترخيص؟" else "إعادة تفعيل الترخيص؟")
            },
            text = {
                Text(
                    if (willRevoke) {
                        "سيتم وضع علامة إيقاف على المفتاح ${target.key} في الخادم وسجل التراخيص."
                    } else {
                        "سيتم رفع الإيقاف عن المفتاح ${target.key}."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRevokeRecord = null
                        onToggleRevokeLicense(target.key, willRevoke)
                    }
                ) {
                    Text(
                        text = if (willRevoke) "إيقاف الآن" else "إعادة تفعيل",
                        color = if (willRevoke) MaterialTheme.colorScheme.error else DeepEmeraldAction,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevokeRecord = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

private data class OwnerGateBannerStyle(
    val bg: Color,
    val border: Color,
    val iconTint: Color,
    val title: String,
    val subtitle: String
)

@Composable
private fun OwnerGateStatusBanner(
    lockState: OwnerGateLockUiState,
    onRetryLockGate: () -> Unit,
    onRecheckGate: () -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    val style = when (lockState) {
        OwnerGateLockUiState.LockedOnServer -> OwnerGateBannerStyle(
            bg = DeepEmeraldAction.copy(alpha = 0.10f),
            border = VibrantEmerald.copy(alpha = 0.45f),
            iconTint = DeepEmeraldAction,
            title = "بوابة الدخول مقفولة على الخادم ✓",
            subtitle = "لن تظهر نافذة تسجيل دخول Google على أي هاتف آخر طالما أنك مسجّل دخول."
        )
        OwnerGateLockUiState.Syncing,
        OwnerGateLockUiState.Unknown -> OwnerGateBannerStyle(
            bg = MamoGlassColors.BlueTint,
            border = MamoGlassColors.BlueRoyal.copy(alpha = 0.35f),
            iconTint = MamoGlassColors.BlueRoyal,
            title = "جاري تأكيد قفل البوابة على الخادم...",
            subtitle = "يتم التحقق من منع ظهور نافذة الدخول على الهواتف الأخرى."
        )
        OwnerGateLockUiState.UnlockedOnServer -> OwnerGateBannerStyle(
            bg = HeroOrangeCta.copy(alpha = 0.12f),
            border = HeroOrangeCta.copy(alpha = 0.50f),
            iconTint = HeroOrangeCta,
            title = "تنبيه: البوابة غير مقفولة حالياً",
            subtitle = "اضغط على زر التفعيل الآن لمنع ظهور نافذة الدخول على الأجهزة الأخرى."
        )
        is OwnerGateLockUiState.Error -> OwnerGateBannerStyle(
            bg = errorColor.copy(alpha = 0.10f),
            border = errorColor.copy(alpha = 0.45f),
            iconTint = errorColor,
            title = "تعذر تأكيد قفل البوابة على الخادم",
            subtitle = lockState.message
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = style.bg),
        border = BorderStroke(1.dp, style.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_gate_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (lockState is OwnerGateLockUiState.Syncing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = style.iconTint,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = style.iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = style.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = style.iconTint
                )
                Text(
                    text = style.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (lockState) {
                is OwnerGateLockUiState.Error,
                OwnerGateLockUiState.UnlockedOnServer -> {
                    TextButton(
                        onClick = onRetryLockGate,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("owner_gate_retry_lock_btn")
                    ) {
                        Text("تفعيل القفل", fontWeight = FontWeight.Bold)
                    }
                }
                OwnerGateLockUiState.LockedOnServer -> {
                    IconButton(
                        onClick = onRecheckGate,
                        modifier = Modifier.testTag("owner_gate_recheck_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "إعادة التحقق من حالة القفل",
                            tint = style.iconTint
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun LicenseStatBox(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LicenseMonitorCard(
    record: CloudLicenseRecord,
    isCopied: Boolean,
    isDeleting: Boolean,
    isTogglingRevoke: Boolean,
    dateFormatter: SimpleDateFormat,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRequestToggleRevoke: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    val (statusLabel, statusBg, statusFg) = when {
        record.revoked -> Triple("موقوف ⛔", errorColor.copy(alpha = 0.14f), errorColor)
        record.used && record.isExpiredNow -> Triple("منتهي ⌛", errorColor.copy(alpha = 0.14f), errorColor)
        record.used -> Triple("مُفعّل ✓", HeroOrangeCta.copy(alpha = 0.14f), HeroOrangeCta)
        else -> Triple("متاح", DeepEmeraldAction.copy(alpha = 0.14f), DeepEmeraldAction)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, statusFg.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("license_item_${record.key}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = record.key,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MamoGlassColors.BlueTint
                    ) {
                        Text(
                            text = record.licenseType.labelAr,
                            color = MamoGlassColors.BlueRoyal,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = statusLabel,
                            color = statusFg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (record.note.isNotBlank()) {
                Text(
                    text = "الزبون / الملاحظة: ${record.note}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            record.createdAtMillis?.let { created ->
                Text(
                    text = "تاريخ الإنشاء: ${dateFormatter.format(Date(created))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (record.used) {
                record.activatedAtMillis?.let { activated ->
                    Text(
                        text = "تاريخ التفعيل: ${dateFormatter.format(Date(activated))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeroOrangeCta,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                record.lastSeenAtMillis?.let { lastSeen ->
                    Text(
                        text = "آخر اتصال بالجهاز: ${dateFormatter.format(Date(lastSeen))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepEmeraldAction,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                record.expiresAtMillis?.let { expires ->
                    Text(
                        text = "تاريخ الانتهاء: ${dateFormatter.format(Date(expires))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (record.isExpiredNow) errorColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!record.deviceFingerprint.isNullOrBlank()) {
                    val shortFp = record.deviceFingerprint.take(12).uppercase(Locale.US).chunked(4).joinToString("-")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "بصمة الجهاز: $shortFp (${record.deviceFingerprint.take(16)}…)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = "نسخ المفتاح",
                        tint = if (isCopied) VibrantEmerald else MamoGlassColors.BlueRoyal,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!record.used) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "إرسال المفتاح",
                            tint = DeepEmeraldAction,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        enabled = !isDeleting
                    ) {
                        if (isDeleting) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "حذف المفتاح غير المستخدم",
                                tint = errorColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onRequestToggleRevoke,
                        enabled = !isTogglingRevoke,
                        modifier = Modifier.testTag("toggle_revoke_license_${record.key}")
                    ) {
                        if (isTogglingRevoke) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = if (record.revoked) Icons.Filled.Restore else Icons.Filled.Block,
                                contentDescription = if (record.revoked) "إعادة تفعيل الترخيص" else "إيقاف / إلغاء الترخيص",
                                tint = if (record.revoked) DeepEmeraldAction else errorColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAuditLogCard(
    log: AdminAuditLogRecord,
    dateFormatter: SimpleDateFormat,
    extBorder: Color
) {
    val (accent, badgeLabel) = when (log.action) {
        "GENERATE_LICENSE" -> DeepEmeraldAction to "توليد مفتاح"
        "REVOKE_LICENSE" -> MaterialTheme.colorScheme.error to "إيقاف ترخيص"
        "RESTORE_LICENSE" -> MamoGlassColors.BlueRoyal to "إعادة تفعيل"
        "DELETE_UNUSED_LICENSE" -> HeroOrangeCta to "حذف غير مستخدم"
        else -> MamoGlassColors.BlueRoyal to "توثيق جلسة"
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, extBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_audit_item_${log.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeLabel,
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                log.createdAtMillis?.let { ts ->
                    Text(
                        text = dateFormatter.format(Date(ts)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = log.details,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            if (!log.licenseKey.isNullOrBlank()) {
                Text(
                    text = log.licenseKey,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = MamoGlassColors.SlateMute
                )
            }
        }
    }
}
