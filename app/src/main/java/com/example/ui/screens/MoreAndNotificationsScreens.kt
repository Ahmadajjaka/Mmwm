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
import com.example.data.repository.AppBroadcast
import com.example.data.repository.BroadcastSeverity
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


enum class MoreSubScreen {
    MENU,
    COMPREHENSIVE_REPORTS,
    AI_ADVISOR,
    PARTIES_DEBTS,
    FINANCE_LEDGER,
    RESTORE_AND_IMPORT,
    BACKUP_RESTORE,
    WORKERS_AUDIT,
    NOTIFICATIONS,
    SETTINGS,
    STOCK_MOVEMENTS,
    STORAGE_COMPRESSION,
    LICENSE_ADMIN
}

@Composable
fun MoreMenuScreen(
    session: ActiveSession,
    unreadNotifications: Int,
    isVerifiedOwner: Boolean = false,
    onSecretOwnerGesture: () -> Unit = {},
    onNavigateSub: (MoreSubScreen) -> Unit,
    onLockApp: () -> Unit,
    onOpenInvoices: () -> Unit = {},
    backupReminder: BackupFreshnessInfo? = null
) {
    val ext = LocalMamoColors.current
    val seasonalSpec = LocalSeasonalThemeSpec.current
    val canvasBrush = Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd))

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBrush)
            .testTag("more_menu_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            val cardBrush = if (seasonalSpec.isSeasonalActive) {
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        ext.darkElevated
                    )
                )
            } else {
                Brush.verticalGradient(listOf(Color(0xFF0E3742), Color(0xFF08252E)))
            }
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, VibrantEmerald.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .secretTripleTapRightSwipe(
                        enabled = session.role == UserRole.ADMIN && !isVerifiedOwner,
                        minSwipeDistance = 32.dp,
                        onTriggered = onSecretOwnerGesture
                    )
                    .testTag("more_menu_profile_header_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cardBrush)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(contentAlignment = Alignment.BottomStart) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(2.dp, VibrantEmerald.copy(alpha = 0.75f)),
                                modifier = Modifier.size(60.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = VibrantEmerald,
                                modifier = Modifier.size(20.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = null,
                                        tint = Color(0xFF052014),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "أهلاً بك",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF9EE6B8)
                            )
                            Text(
                                session.user.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (session.role == UserRole.ADMIN) "المدير العام — صلاحيات كاملة" else "موظف مبيعات",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                            Spacer(Modifier.height(2.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = DeepEmeraldAction,
                                border = BorderStroke(0.8.dp, VibrantEmerald.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Verified,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (session.role == UserRole.ADMIN) "حساب مدير معتمد" else "موظف معتمد",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    // Signature glowing bottom emerald line from Screenshot #1
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, VibrantEmerald, Color.Transparent)
                                )
                            )
                    )
                }
            }
        }

        if (session.role == UserRole.ADMIN &&
            backupReminder != null &&
            backupReminder.level != BackupFreshnessLevel.FRESH
        ) {
            item(key = "more_backup_reminder_banner") {
                BackupReminderBanner(
                    info = backupReminder,
                    actionLabel = "النسخ الآن",
                    onDarkBackground = true,
                    onAction = { onNavigateSub(MoreSubScreen.BACKUP_RESTORE) }
                )
            }
        }

        item {
            MoreMenuRow(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                title = "الطلبات والفواتير",
                subtitle = "متابعة فواتير البيع والشراء والتقسيط والديون والتصدير",
                badgeColor = DeepEmeraldAction
            ) {
                onOpenInvoices()
            }
        }

        item {
            MoreMenuRow(
                icon = Icons.Filled.SwapVert,
                title = "حركة المخزون والتنبيهات",
                subtitle = "متابعة حركات البيع والشراء والجرد والأصناف منخفضة المخزون",
                badgeColor = DeepEmeraldAction
            ) {
                onNavigateSub(MoreSubScreen.STOCK_MOVEMENTS)
            }
        }
        if (session.role == UserRole.ADMIN || session.permissions.canViewReports || session.permissions.canViewProfits) {
            item {
                MoreMenuRow(
                    icon = Icons.Filled.Analytics,
                    title = "التقارير المالية الشاملة والتحليل الشهري الذكي",
                    subtitle = "المؤشرات (14)، الأرباح الحقيقية، التدفق النقدي، الجرد الشامل، والمستشار المحلي",
                    badgeColor = HeroOrangeCta
                ) {
                    onNavigateSub(MoreSubScreen.COMPREHENSIVE_REPORTS)
                }
            }
        }
        item {
            MoreMenuRow(
                icon = Icons.Filled.Psychology,
                title = "المستشار الذكي المحلي وإدارة النماذج",
                subtitle = "محادثة ذكاء اصطناعي حقيقية بدون إنترنت مع قاعدة البيانات وتحميل نماذج GGUF",
                badgeColor = ext.darkCanvasStart
            ) {
                onNavigateSub(MoreSubScreen.AI_ADVISOR)
            }
        }
        item {
            MoreMenuRow(
                icon = Icons.Filled.People,
                title = "الزبائن والموردون والديون",
                subtitle = "كشوف الحساب وسقف الدين والدفعات الجزئية",
                badgeColor = DeepEmeraldAction
            ) {
                onNavigateSub(MoreSubScreen.PARTIES_DEBTS)
            }
        }
        if (session.role == UserRole.ADMIN || session.permissions.canViewReports) {
            item {
                MoreMenuRow(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "الحسابات والمصاريف ورأس المال",
                    subtitle = "الميزانية المبسطة، المصاريف، السحوبات، رأس المال",
                    badgeColor = ext.darkCanvasStart
                ) {
                    onNavigateSub(MoreSubScreen.FINANCE_LEDGER)
                }
            }
        }
        if (session.role == UserRole.ADMIN || session.permissions.canEditPrices) {
            item {
                MoreMenuRow(
                    icon = Icons.Filled.Restore,
                    title = "استعادة قاعدة البيانات واستيراد الأصناف",
                    subtitle = if (session.role == UserRole.ADMIN) {
                        "فحص واستعادة ملف .db أو استيراد الأصناف جماعياً (Excel / CSV)"
                    } else {
                        "استيراد الأصناف جماعياً (Excel / CSV)"
                    },
                    badgeColor = HeroOrangeCta,
                    modifier = Modifier.testTag("more_menu_restore_import_row")
                ) {
                    onNavigateSub(MoreSubScreen.RESTORE_AND_IMPORT)
                }
            }
        }
        item {
            MoreMenuRow(
                icon = Icons.Filled.Notifications,
                title = "الإشعارات والتنبيهات ($unreadNotifications)",
                subtitle = "تنبيهات نقص المخزون وسعر الصرف والنسخ",
                badgeColor = HeroOrangeCta
            ) {
                onNavigateSub(MoreSubScreen.NOTIFICATIONS)
            }
        }
        if (session.role == UserRole.ADMIN) {
            item {
                MoreMenuRow(
                    icon = Icons.Filled.Compress,
                    title = "ضغط البيانات وتحسين الأداء",
                    subtitle = "ضغط SQLite (VACUUM + WAL)، نسخ GZIP، وتنظيف الملفات المؤقتة",
                    badgeColor = DeepEmeraldAction
                ) {
                    onNavigateSub(MoreSubScreen.STORAGE_COMPRESSION)
                }
            }
            item {
                MoreMenuRow(
                    icon = Icons.Filled.Backup,
                    title = "النسخ الاحتياطي وربط Google Drive",
                    subtitle = "ربط حسابك الشخصي في Google Drive، مجلد SAF، وتصدير .db والنسخ التلقائي",
                    badgeColor = ext.darkCanvasStart
                ) {
                    onNavigateSub(MoreSubScreen.BACKUP_RESTORE)
                }
            }
            item {
                MoreMenuRow(
                    icon = Icons.Filled.ManageAccounts,
                    title = "العمال والصلاحيات وسجل العمليات",
                    subtitle = "إدارة الموظفين ومراقبة Audit Log",
                    badgeColor = ext.darkCanvasStart
                ) {
                    onNavigateSub(MoreSubScreen.WORKERS_AUDIT)
                }
            }
            item {
                MoreMenuRow(
                    icon = Icons.Filled.Settings,
                    title = "الإعدادات والطابعة والأمان",
                    subtitle = "أيقونات الأدوات المتقدمة، تخصيص المتجر، الطابعة، وPIN",
                    badgeColor = ext.darkCanvasStart
                ) {
                    onNavigateSub(MoreSubScreen.SETTINGS)
                }
            }
            if (isVerifiedOwner) {
                item {
                    MoreMenuRow(
                        icon = Icons.Filled.Key,
                        title = "لوحة المالك: توليد ومراقبة التراخيص",
                        subtitle = "توليد مفتاح استخدام واحد بضغطة زر ومراقبة الأجهزة المُفعّلة",
                        badgeColor = HeroOrangeCta,
                        modifier = Modifier.testTag("more_menu_license_admin_row")
                    ) {
                        onNavigateSub(MoreSubScreen.LICENSE_ADMIN)
                    }
                }
            }
        }

        // Bottom full-width orange CTA matching Screenshot #1
        item {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onLockApp,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeroOrangeCta,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("more_lock_app_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "تسجيل الخروج",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "تسجيل الخروج / تبديل المستخدم",
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeColor,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(21.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF12183A)
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFF64748B)
            )
        }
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
    onChangeDebtReminderDays: (Int) -> Unit = {},
    broadcasts: List<AppBroadcast> = emptyList()
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    var selectedFilter by remember { mutableStateOf("ALL") }
    var previewPhotoPath by remember { mutableStateOf<String?>(null) }
    var hasNotifPermission by remember { mutableStateOf(LocalAlertNotifier.hasPostNotificationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || LocalAlertNotifier.hasPostNotificationPermission(context)
    }

    val filtered = remember(uiState.notifications, selectedFilter) {
        when (selectedFilter) {
            "SECURITY_ALERT" -> uiState.notifications.filter { it.type == "SECURITY_ALERT" }
            "LOW_STOCK" -> uiState.notifications.filter { it.type == "LOW_STOCK" }
            "DEBT_DUE" -> uiState.notifications.filter { it.type == "DEBT_DUE" }
            "SYSTEM" -> uiState.notifications.filter {
                it.type != "LOW_STOCK" && it.type != "DEBT_DUE" && it.type != "SECURITY_ALERT"
            }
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
            if (broadcasts.isNotEmpty()) {
                item(key = "broadcasts_header") {
                    Text(
                        "إعلانات وتنبيهات الإدارة",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                items(broadcasts, key = { "bc_${it.id}" }) { bc ->
                    val (badgeBg, badgeFg) = when (bc.severity) {
                        BroadcastSeverity.IMPORTANT -> ext.lossContainer to ext.loss
                        BroadcastSeverity.WARNING -> ext.warningContainer to ext.warning
                        BroadcastSeverity.INFO -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("notif_broadcast_card_${bc.id}"),
                        border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(bc.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                StatusPill(label = bc.severity.labelAr, containerColor = badgeBg, contentColor = badgeFg)
                            }
                            Text(bc.message, style = MaterialTheme.typography.bodySmall)
                            bc.createdAtMillis?.let { ts ->
                                Text(
                                    NumberFormatter.formatDateTime(ts, prefs.digitStyle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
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
                            selected = selectedFilter == "SECURITY_ALERT",
                            onClick = { selectedFilter = "SECURITY_ALERT" },
                            label = { Text("تنبيهات رقابية") },
                            modifier = Modifier.testTag("notif_filter_security")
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
                        "SECURITY_ALERT" -> Triple("تنبيه رقابي", ext.lossContainer, ext.loss)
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
                            if (!n.attachmentPath.isNullOrBlank()) {
                                SecurityPhotoPreviewBlock(
                                    attachmentPath = n.attachmentPath,
                                    tagPrefix = "notif_photo_${n.id}",
                                    onOpenPreview = { previewPhotoPath = it }
                                )
                            }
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

    previewPhotoPath?.let { path ->
        SecurityPhotoZoomDialog(
            photoPath = path,
            onDismiss = { previewPhotoPath = null }
        )
    }
}

