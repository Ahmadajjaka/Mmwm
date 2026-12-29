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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.AcUnit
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
import com.example.data.preferences.WinterSnowEffectMode


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    onChangeDebtReminderDays: (Int) -> Unit = {},
    pairedPrinters: List<BluetoothPrinterDevice> = emptyList(),
    discoveredPrinters: List<BluetoothPrinterDevice> = emptyList(),
    isScanningBluetooth: Boolean = false,
    bluetoothAvailability: BluetoothPrinterAvailability = BluetoothPrinterAvailability.READY,
    requiredBluetoothPermissions: Array<String> = emptyArray(),
    onRefreshPairedPrinters: () -> Unit = {},
    onStartBluetoothScan: () -> Unit = {},
    onStopBluetoothScan: () -> Unit = {},
    onSelectBluetoothPrinter: (BluetoothPrinterDevice, PaperWidthMm) -> Unit = { _, _ -> },
    onSaveLowStockThreshold: (Double, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onSaveCurrencySymbols: (String, String) -> Unit = { _, _ -> },
    onResetCurrencySymbols: () -> Unit = {},
    onOpenSubScreen: (MoreSubScreen) -> Unit = {},
    onOpenAiModelManager: () -> Unit = {},
    onToggleGzipBackupCompression: (Boolean) -> Unit = {},
    highAccuracyOcrState: HighAccuracyOcrState? = null,
    onDownloadHighAccuracyOcr: (() -> Unit)? = null,
    onCancelHighAccuracyOcrDownload: (() -> Unit)? = null,
    onToggleHighAccuracyOcr: ((Boolean) -> Unit)? = null,
    onDeleteHighAccuracyOcr: (() -> Unit)? = null,
    aiRuntimeState: LocalLlmRuntimeState? = null,
    onSaveAiConfig: (LocalAiGenerationConfig) -> Unit = {},
    onResetAiConfig: () -> Unit = {},
    onToggleSecurityCapture: (Boolean) -> Unit = {},
    isVerifiedOwner: Boolean = false,
    onWinterSnowModeChange: (WinterSnowEffectMode) -> Unit = {},
    onPreviewWinterSnow: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var showAiControlsExpanded by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(SecurityCameraCaptureManager.hasCameraPermission(context))
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted || SecurityCameraCaptureManager.hasCameraPermission(context)
    }
    val ocrModelMgr = remember(context) { HighAccuracyOcrModelManager.shared(context.applicationContext) }
    val observedOcrState by ocrModelMgr.state.collectAsStateWithLifecycle()
    val ocrState = highAccuracyOcrState ?: observedOcrState
    val doDownloadOcr: () -> Unit = onDownloadHighAccuracyOcr ?: { ocrModelMgr.startDownload() }
    val doCancelOcr: () -> Unit = onCancelHighAccuracyOcrDownload ?: { ocrModelMgr.cancelDownload() }
    val doToggleOcr: (Boolean) -> Unit = onToggleHighAccuracyOcr ?: { enabled -> ocrModelMgr.setEnabled(enabled) }
    val doDeleteOcr: () -> Unit = onDeleteHighAccuracyOcr ?: { ocrModelMgr.deleteDownloadedModels() }
    val ext = LocalMamoColors.current
    var storeName by remember(prefs) { mutableStateOf(prefs.storeName) }
    var storeSub by remember(prefs) { mutableStateOf(prefs.storeSubtitle) }
    var storePhone by remember(prefs) { mutableStateOf(prefs.storePhone) }
    var storeAddr by remember(prefs) { mutableStateOf(prefs.storeAddress) }
    var footer by remember(prefs) { mutableStateOf(prefs.invoiceFooter) }

    var printerType by remember(prefs) { mutableStateOf(prefs.printerType) }
    var printerAddr by remember(prefs) { mutableStateOf(prefs.printerAddress) }
    var printerName by remember(prefs) { mutableStateOf(prefs.printerName) }
    var paperWidth by remember(prefs) { mutableStateOf(prefs.printerPaperWidth) }
    var newPin by remember { mutableStateOf("") }

    var lowStockThresholdText by remember(prefs) {
        mutableStateOf(
            if (prefs.lowStockThreshold % 1.0 == 0.0) {
                prefs.lowStockThreshold.toInt().toString()
            } else {
                prefs.lowStockThreshold.toString()
            }
        )
    }
    var applyGlobalLowStockThreshold by remember(prefs) { mutableStateOf(prefs.applyGlobalLowStockThreshold) }
    var applyThresholdToAllProducts by remember { mutableStateOf(false) }

    var usdSymbolInput by remember(prefs) { mutableStateOf(prefs.usdCurrencySymbol) }
    var localSymbolInput by remember(prefs) { mutableStateOf(prefs.localCurrencySymbol) }

    var pendingBluetoothAction by remember { mutableStateOf<String?>(null) } // "REFRESH" | "SCAN" | "TEST"
    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            when (pendingBluetoothAction) {
                "REFRESH" -> onRefreshPairedPrinters()
                "SCAN" -> onStartBluetoothScan()
                "TEST" -> onTestPrinter()
                else -> onRefreshPairedPrinters()
            }
        }
        pendingBluetoothAction = null
    }
    val btEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPairedPrinters()
    }

    LaunchedEffect(printerType, bluetoothAvailability) {
        if (printerType == PrinterConnectionType.BLUETOOTH &&
            bluetoothAvailability == BluetoothPrinterAvailability.READY
        ) {
            onRefreshPairedPrinters()
        }
    }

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
            // Settings Tool & Module Icon Hub (Moved secondary features from Home)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_tools_icon_hub_card"),
                border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("مركز الأدوات والأقسام المتقدمة", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "حركة المخزون، ضغط البيانات، التقارير، واستعادة/استيراد البيانات في أيقونات سريعة لإبقاء الرئيسية خفيفة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val hubItems = listOf(
                        Triple(Icons.Filled.SwapVert, "حركة المخزون", MoreSubScreen.STOCK_MOVEMENTS to "settings_hub_stock_movements_btn"),
                        Triple(Icons.Filled.Compress, "ضغط البيانات", MoreSubScreen.STORAGE_COMPRESSION to "settings_hub_storage_compression_btn"),
                        Triple(Icons.Filled.Analytics, "التقارير الشاملة", MoreSubScreen.COMPREHENSIVE_REPORTS to "settings_hub_reports_btn"),
                        Triple(Icons.Filled.Psychology, "المستشار الذكي", MoreSubScreen.AI_ADVISOR to "settings_hub_ai_advisor_btn"),
                        Triple(Icons.Filled.ManageAccounts, "العمال والتدقيق", MoreSubScreen.WORKERS_AUDIT to "settings_hub_workers_audit_btn"),
                        Triple(Icons.Filled.Backup, "النسخ الاحتياطي", MoreSubScreen.BACKUP_RESTORE to "settings_hub_backup_btn"),
                        Triple(Icons.Filled.Restore, "استعادة واستيراد", MoreSubScreen.RESTORE_AND_IMPORT to "settings_hub_restore_import_btn"),
                        Triple(Icons.Filled.People, "الزبائن والديون", MoreSubScreen.PARTIES_DEBTS to "settings_hub_parties_btn"),
                        Triple(Icons.Filled.AccountBalanceWallet, "المصاريف والمال", MoreSubScreen.FINANCE_LEDGER to "settings_hub_finance_btn"),
                        Triple(Icons.Filled.Notifications, "الإشعارات", MoreSubScreen.NOTIFICATIONS to "settings_hub_notifications_btn")
                    )

                    hubItems.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { (icon, title, routeAndTag) ->
                                val (target, tag) = routeAndTag
                                SettingsHubIconTile(
                                    icon = icon,
                                    label = title,
                                    onClick = { onOpenSubScreen(target) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(tag)
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenAiModelManager,
                            modifier = Modifier.weight(1f).testTag("settings_hub_ai_models_btn")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("نماذج الذكاء المحلي", maxLines = 1)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleGzipBackupCompression(!prefs.compressLocalBackups) }
                                .padding(horizontal = 6.dp)
                        ) {
                            Switch(
                                checked = prefs.compressLocalBackups,
                                onCheckedChange = onToggleGzipBackupCompression,
                                modifier = Modifier.testTag("settings_hub_gzip_switch")
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("ضغط GZIP", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Full Local AI Controls & Tasks Card
            val activeAiPreset = remember(prefs.aiTaskPresetId) { AiTaskPreset.fromId(prefs.aiTaskPresetId) }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_ai_controls_card"),
                border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAiControlsExpanded = !showAiControlsExpanded }
                            .testTag("settings_ai_controls_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("ضبط الذكاء الاصطناعي والمهام (Tokens & Temperature)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "المهمة: ${activeAiPreset.labelAr} • Max Tokens: ${prefs.localLlmMaxTokens} • Temp: ${String.format(Locale.US, "%.2f", prefs.localLlmTemperature)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showAiControlsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showAiControlsExpanded) "إخفاء الإعدادات" else "توسيع الإعدادات"
                        )
                    }

                    AnimatedVisibility(visible = showAiControlsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider()
                            AiControlPanel(
                                prefs = prefs,
                                runtime = aiRuntimeState,
                                onSaveConfig = onSaveAiConfig,
                                onResetDefaults = onResetAiConfig,
                                onOpenModelManager = onOpenAiModelManager
                            )
                        }
                    }
                }
            }

            // High-Accuracy Offline OCR Model Pack Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_high_accuracy_ocr_card"),
                border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("محرك قراءة النصوص (OCR عالي الدقة)", fontWeight = FontWeight.Bold)
                        }
                        StatusPill(
                            label = when {
                                ocrState.isDownloading -> "جارٍ التحميل"
                                ocrState.isActive -> "عالي الدقة نشط"
                                ocrState.isDownloaded -> "محمّل (متوقف)"
                                else -> "الوضع القياسي"
                            },
                            containerColor = when {
                                ocrState.isActive -> ext.profitContainer
                                ocrState.isDownloading -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when {
                                ocrState.isActive -> ext.profit
                                ocrState.isDownloading -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = "تحميل حزمة نماذج LSTM عالية الدقة (العربية + الإنجليزية ~30 MB) لقراءة الفواتير الصغيرة والصور ضعيفة التباين محلياً بدون إنترنت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    when {
                        ocrState.isDownloading -> {
                            val pct = (ocrState.progressFraction * 100f).roundToInt().coerceIn(0, 100)
                            LinearProgressIndicator(
                                progress = { ocrState.progressFraction },
                                modifier = Modifier.fillMaxWidth().testTag("settings_ocr_download_progress")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${ocrState.currentStepLabelAr} ($pct%) • ${HighAccuracyOcrModelManager.formatSizeMb(ocrState.downloadedBytes)} / ${HighAccuracyOcrModelManager.formatSizeMb(ocrState.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = doCancelOcr,
                                    modifier = Modifier.testTag("settings_ocr_cancel_download_btn")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إلغاء")
                                }
                            }
                        }

                        ocrState.isDownloaded -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { doToggleOcr(!ocrState.isEnabled) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("تفعيل الدقة العالية في الماسح", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "الحجم المثبّت على الجهاز: ${HighAccuracyOcrModelManager.formatSizeMb(ocrState.installedSizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = ocrState.isEnabled,
                                    onCheckedChange = doToggleOcr,
                                    modifier = Modifier.testTag("settings_ocr_enable_switch")
                                )
                            }
                            OutlinedButton(
                                onClick = doDeleteOcr,
                                modifier = Modifier.fillMaxWidth().testTag("settings_ocr_delete_btn")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حذف حزمة الدقة العالية لتوفير المساحة")
                            }
                        }

                        else -> {
                            Button(
                                onClick = doDownloadOcr,
                                modifier = Modifier.fillMaxWidth().testTag("settings_ocr_download_btn")
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تحميل حزمة OCR عالية الدقة (~30 MB)")
                            }
                        }
                    }

                    if (ocrState.errorMessage != null) {
                        Text(
                            text = ocrState.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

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
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AcUnit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("أجواء الشتاء والثلج (عند الخمول)", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "عند ترك التطبيق دون لمس لمدة 15 ثانية يتساقط الثلج وتظهر مشاهد شتوية صغيرة متحركة (تراشق بالثلج، متزلج، رجل ثلج)، وتختفي فوراً عند لمس الشاشة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WinterSnowEffectMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.winterSnowEffectMode == mode,
                                onClick = { onWinterSnowModeChange(mode) },
                                label = { Text(mode.labelAr) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_winter_mode_${mode.name}")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onPreviewWinterSnow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_winter_preview_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AcUnit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("معاينة أجواء الشتاء الآن")
                    }
                }
            }

            // Currency Display Symbols
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تخصيص رموز العملات في الفواتير والتقارير", fontWeight = FontWeight.Bold)
                    Text(
                        "اختر رمز العرض المفضل للعملة الرئيسية والمحلية في الفواتير الحرارية، PDF، Excel، وكافة التقارير.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = usdSymbolInput,
                        onValueChange = { if (it.length <= 12) usdSymbolInput = it },
                        label = { Text("رمز العملة الرئيسية (الأساسية)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_usd_symbol_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("$", "USD", "€").forEach { preset ->
                            FilterChip(
                                selected = usdSymbolInput.trim() == preset,
                                onClick = { usdSymbolInput = preset },
                                label = { Text(preset) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = localSymbolInput,
                        onValueChange = { if (it.length <= 12) localSymbolInput = it },
                        label = { Text("رمز العملة المحلية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_local_symbol_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ل.س", "SYP", "ر.س", "د.ع", "ج.م").forEach { preset ->
                            FilterChip(
                                selected = localSymbolInput.trim() == preset,
                                onClick = { localSymbolInput = preset },
                                label = { Text(preset) }
                            )
                        }
                    }
                    val previewUsd = usdSymbolInput.trim().ifBlank { "$" }
                    val previewLocal = localSymbolInput.trim().ifBlank { "ل.س" }
                    Text(
                        text = "معاينة العرض: ${NumberFormatter.formatDualCurrency(100.0, 13500.0, prefs.digitStyle, previewUsd, previewLocal)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("settings_currency_preview")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveCurrencySymbols(previewUsd, previewLocal) },
                            modifier = Modifier.weight(1f).testTag("settings_currency_save_btn")
                        ) {
                            Text("حفظ رموز العملة")
                        }
                        OutlinedButton(
                            onClick = {
                                usdSymbolInput = "$"
                                localSymbolInput = "ل.س"
                                onResetCurrencySymbols()
                            },
                            modifier = Modifier.testTag("settings_currency_reset_btn")
                        ) {
                            Text("افتراضي")
                        }
                    }
                }
            }

            // Global Low Stock Threshold
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("حد النقص الموحد وإعادة الطلب", fontWeight = FontWeight.Bold)
                        if (prefs.applyGlobalLowStockThreshold) {
                            StatusPill("مفعّل موحداً", ext.warningContainer, ext.warning)
                        }
                    }
                    Text(
                        "عند تفعيل الحد الموحد يتم تمييز جميع الأصناف التي تقل كميتها أو تساوي هذا الحد تلقائياً في لوحة التحكم والتقارير.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = lowStockThresholdText,
                        onValueChange = { lowStockThresholdText = it },
                        label = { Text("الحد الأدنى للكمية قبل تنبيه إعادة الطلب") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_low_stock_threshold_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "تطبيق هذا الحد الموحد على لوحة التحكم والمنبهات",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = applyGlobalLowStockThreshold,
                            onCheckedChange = { applyGlobalLowStockThreshold = it },
                            modifier = Modifier.testTag("settings_low_stock_global_switch")
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyThresholdToAllProducts = !applyThresholdToAllProducts },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = applyThresholdToAllProducts,
                            onCheckedChange = { applyThresholdToAllProducts = it },
                            modifier = Modifier.testTag("settings_low_stock_apply_all_checkbox")
                        )
                        Text("تحديث حد التنبيه في جميع بطاقات الأصناف الحالية", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            val parsed = lowStockThresholdText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0)
                                ?: prefs.lowStockThreshold
                            onSaveLowStockThreshold(parsed, applyGlobalLowStockThreshold, applyThresholdToAllProducts)
                            applyThresholdToAllProducts = false
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_low_stock_save_btn")
                    ) {
                        Text("حفظ حد النقص")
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("إعدادات الطابعة الحرارية (ESC/POS)", fontWeight = FontWeight.Bold)
                        if (printerType == PrinterConnectionType.BLUETOOTH) {
                            val (statusText, bg, fg) = when (bluetoothAvailability) {
                                BluetoothPrinterAvailability.READY -> Triple("بلوتوث جاهز", ext.profitContainer, ext.profit)
                                BluetoothPrinterAvailability.PERMISSION_REQUIRED -> Triple("صلاحية مطلوبة", ext.warningContainer, ext.warning)
                                BluetoothPrinterAvailability.BLUETOOTH_DISABLED -> Triple("بلوتوث متوقف", ext.lossContainer, ext.loss)
                                BluetoothPrinterAvailability.NOT_SUPPORTED -> Triple("غير مدعوم", ext.lossContainer, ext.loss)
                            }
                            StatusPill(statusText, bg, fg)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = printerType == PrinterConnectionType.BLUETOOTH, onClick = { printerType = PrinterConnectionType.BLUETOOTH }, label = { Text("بلوتوث") })
                        FilterChip(selected = printerType == PrinterConnectionType.WIFI, onClick = { printerType = PrinterConnectionType.WIFI }, label = { Text("Wi-Fi") })
                        FilterChip(selected = printerType == PrinterConnectionType.USB, onClick = { printerType = PrinterConnectionType.USB }, label = { Text("USB") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = paperWidth == PaperWidthMm.MM_58, onClick = { paperWidth = PaperWidthMm.MM_58 }, label = { Text("58mm") })
                        FilterChip(selected = paperWidth == PaperWidthMm.MM_80, onClick = { paperWidth = PaperWidthMm.MM_80 }, label = { Text("80mm") })
                    }

                    if (printerType == PrinterConnectionType.BLUETOOTH) {
                        if (bluetoothAvailability == BluetoothPrinterAvailability.PERMISSION_REQUIRED && requiredBluetoothPermissions.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    pendingBluetoothAction = "REFRESH"
                                    btPermissionLauncher.launch(requiredBluetoothPermissions)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("settings_bt_permission_btn")
                            ) {
                                Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("منح صلاحية البلوتوث لاكتشاف الطابعات")
                            }
                        } else if (bluetoothAvailability == BluetoothPrinterAvailability.BLUETOOTH_DISABLED) {
                            OutlinedButton(
                                onClick = {
                                    btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                },
                                modifier = Modifier.fillMaxWidth().testTag("settings_bt_enable_btn")
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تفعيل البلوتوث الآن")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    if (bluetoothAvailability == BluetoothPrinterAvailability.PERMISSION_REQUIRED && requiredBluetoothPermissions.isNotEmpty()) {
                                        pendingBluetoothAction = "REFRESH"
                                        btPermissionLauncher.launch(requiredBluetoothPermissions)
                                    } else {
                                        onRefreshPairedPrinters()
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("settings_bt_refresh_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تحديث المقترنة")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isScanningBluetooth) {
                                        onStopBluetoothScan()
                                    } else if (bluetoothAvailability == BluetoothPrinterAvailability.PERMISSION_REQUIRED && requiredBluetoothPermissions.isNotEmpty()) {
                                        pendingBluetoothAction = "SCAN"
                                        btPermissionLauncher.launch(requiredBluetoothPermissions)
                                    } else {
                                        onStartBluetoothScan()
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("settings_bt_discover_btn")
                            ) {
                                Icon(Icons.Filled.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isScanningBluetooth) "إيقاف البحث" else "بحث قريب")
                            }
                        }

                        val allBtDevices = remember(pairedPrinters, discoveredPrinters) {
                            (pairedPrinters + discoveredPrinters).distinctBy { it.address.uppercase() }
                        }
                        if (allBtDevices.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("الطابعات المكتشفة والمقترنة (اضغط للاختيار):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                allBtDevices.forEachIndexed { idx, device ->
                                    val isSelected = printerAddr.equals(device.address, ignoreCase = true)
                                    androidx.compose.material3.Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) ext.profitContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, if (isSelected) ext.profit else ext.cardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                printerAddr = device.address
                                                printerName = device.name
                                                onSelectBluetoothPrinter(device, paperWidth)
                                            }
                                            .testTag("settings_bt_device_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(device.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    buildString {
                                                        append(device.address)
                                                        if (device.isBonded) append(" • مقترنة")
                                                        if (device.isLikelyPrinter) append(" • طابعة حرارية")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = "محددة", tint = ext.profit)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = printerAddr,
                        onValueChange = { printerAddr = it },
                        label = { Text(if (printerType == PrinterConnectionType.WIFI) "IP الطابعة (مثال 192.168.1.50:9100)" else "عنوان MAC للبلوتوث") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_printer_address_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSavePrinter(printerType, printerAddr, printerName.ifBlank { "Thermal" }, paperWidth) },
                            modifier = Modifier.weight(1f).testTag("settings_printer_save_btn")
                        ) {
                            Text("حفظ الطابعة")
                        }
                        OutlinedButton(
                            onClick = {
                                if (printerType == PrinterConnectionType.BLUETOOTH &&
                                    bluetoothAvailability == BluetoothPrinterAvailability.PERMISSION_REQUIRED &&
                                    requiredBluetoothPermissions.isNotEmpty()
                                ) {
                                    pendingBluetoothAction = "TEST"
                                    btPermissionLauncher.launch(requiredBluetoothPermissions)
                                } else {
                                    onTestPrinter()
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("settings_printer_test_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("اختبار")
                        }
                    }
                }
            }

            // Security & Optional Personal Google Drive Account
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الأمان وحساب النسخ السحابي (Google Drive)", fontWeight = FontWeight.Bold)
                    val linkedEmail = prefs.driveAccountEmail
                    Text(
                        text = when {
                            linkedEmail.isNotBlank() && prefs.firebaseCloudEnabled -> "حساب Google Drive المربوط: $linkedEmail (مفعّل ✓)"
                            linkedEmail.isNotBlank() -> "حساب Google Drive المربوط: $linkedEmail (متوقف مؤقتاً)"
                            else -> "يمكن لأي مستخدم ربط حسابه الشخصي في Google Drive للنسخ الاحتياطي المشفر، بينما يعمل التطبيق محلياً 100%."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onLinkGoogle) {
                        Text(if (linkedEmail.isNotBlank()) "إدارة حساب Google Drive" else "ربط حساب Google Drive للنسخ الاحتياطي")
                    }
                    if (isVerifiedOwner) {
                        OutlinedButton(
                            onClick = { onOpenSubScreen(MoreSubScreen.LICENSE_ADMIN) },
                            modifier = Modifier.testTag("settings_open_license_admin_btn")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("لوحة المالك: توليد ومراقبة التراخيص")
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("التصوير الأمني التلقائي بالكاميرا الأمامية", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "عند 3 محاولات دخول فاشلة متتالية يلتقط صورة صامتة ويرسلها لسجل التدقيق والإشعارات.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.securityCaptureOnFailedPin,
                            onCheckedChange = { enabled ->
                                onToggleSecurityCapture(enabled)
                                if (enabled && !hasCameraPermission) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.testTag("settings_security_cam_switch")
                        )
                    }
                    if (prefs.securityCaptureOnFailedPin) {
                        if (hasCameraPermission) {
                            Text(
                                "إذن الكاميرا مفعّل وجاهز للتصوير الأمني ✓",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.profit
                            )
                        } else {
                            OutlinedButton(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.fillMaxWidth().testTag("settings_grant_camera_perm_btn")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("منح إذن الكاميرا للتصوير الأمني")
                            }
                        }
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

@Composable
private fun SettingsHubIconTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(86.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SecurityPhotoPreviewBlock(
    attachmentPath: String,
    tagPrefix: String,
    onOpenPreview: (String) -> Unit
) {
    val photoFile = remember(attachmentPath) { File(attachmentPath) }
    val exists = remember(attachmentPath) { photoFile.exists() && photoFile.length() > 0L }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = exists) { onOpenPreview(attachmentPath) }
            .testTag("${tagPrefix}_card")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (exists) {
                AsyncImage(
                    model = photoFile,
                    contentDescription = "صورة محاولة الدخول الخاطئة",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .testTag("${tagPrefix}_thumb")
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = "صورة غير متوفرة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "صورة الكاميرا الأمامية عند الخطأ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    if (exists) "اضغط للمعاينة والتكبير" else "ملف الصورة غير موجود على الجهاز",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (exists) {
                Icon(
                    Icons.Filled.ZoomIn,
                    contentDescription = "تكبير الصورة",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
internal fun SecurityPhotoZoomDialog(
    photoPath: String,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("security_photo_zoom_dialog")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "معاينة صورة التنبيه الأمني",
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("security_photo_zoom_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق المعاينة")
                    }
                }
                AsyncImage(
                    model = File(photoPath),
                    contentDescription = "صورة محاولة الدخول الخاطئة مكبرة",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.08f))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("إغلاق")
                    }
                }
            }
        }
    }
}

