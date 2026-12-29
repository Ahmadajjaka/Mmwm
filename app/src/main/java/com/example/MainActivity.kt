package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.export.WhatsAppShareHelper
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.security.SecurityCameraCaptureManager
import com.example.data.backup.BackupManager
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.UserRole
import com.example.ui.components.BroadcastAnnouncementBanner
import com.example.ui.components.FormattedSalesInvoiceDialog
import com.example.ui.components.MamoBrandLogo
import com.example.ui.components.SeasonalGreetingRibbon
import com.example.ui.components.SeasonalOrnamentIcon
import com.example.ui.components.WinterSnowHost
import com.example.ui.components.seasonalTopBarContainerColor
import com.example.ui.components.seasonalTopBarIconBadgeColor
import com.example.ui.components.seasonalTopBarStoreTitleColor
import com.example.ui.screens.BackupAndRestoreScreen
import com.example.ui.screens.CashLedgerAndExpensesScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.DailyClosingReportDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FirstRunSetupScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.LocalAiAdvisorScreen
import com.example.ui.screens.MamoConnectedSplashAndLoginScreen
import com.example.ui.screens.MamoWelcomeScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.MoreSubScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PartiesAndDebtsScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.QuickExpenseDialog
import com.example.ui.screens.computeDailyClosingSummary
import com.example.ui.screens.computeMonthlyProductInsights
import com.example.ui.viewmodel.BroadcastViewModel
import com.example.ui.viewmodel.StressTestViewModel
import com.example.ui.screens.QuickSaleDialog
import com.example.ui.screens.RestoreAndImportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockMovementsScreen
import com.example.ui.screens.StorageCompressionScreen
import com.example.ui.screens.WorkersAndAuditScreen
import com.example.ui.screens.reports.ComprehensiveReportsScreen
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.LocalSeasonalThemeSpec
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.theme.SeasonalOccasion
import com.example.ui.theme.SeasonalThemeResolver
import com.example.ui.theme.VibrantEmerald
import com.example.data.repository.LicenseStatus
import com.example.ui.screens.LicenseActivationScreen
import com.example.ui.components.LicenseExpiryWarningRibbon
import com.example.ui.screens.LicenseAdminScreen
import com.example.ui.screens.SecretOwnerAuthDialog
import com.example.ui.viewmodel.AuthGateState
import com.example.ui.viewmodel.BulkImportViewModel
import com.example.ui.viewmodel.ComprehensiveReportsViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.InventoryViewModel
import com.example.ui.viewmodel.InvoicesAndFinanceViewModel
import com.example.ui.viewmodel.JsonPortabilityViewModel
import com.example.ui.viewmodel.LicenseAdminViewModel
import com.example.ui.viewmodel.LocalSmartAdvisorViewModel
import com.example.ui.viewmodel.PosViewModel
import com.example.ui.viewmodel.SessionViewModel
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val inBottomBar: Boolean = true
) {
    HOME("الرئيسية", Icons.Filled.Home, "nav_tab_home", true),
    CATEGORIES("الأقسام", Icons.Filled.GridView, "nav_tab_categories", true),
    POS("السلة", Icons.Filled.ShoppingCart, "nav_tab_pos", true),
    INVENTORY("المخزون", Icons.Filled.Inventory2, "nav_tab_inventory", true),
    MORE("الحساب", Icons.Filled.Person, "nav_tab_more", true),
    INVOICES("الفواتير", Icons.AutoMirrored.Filled.ReceiptLong, "nav_tab_invoices", false)
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var pdfGenerator: PdfInvoiceGenerator

    @Inject
    lateinit var backupManager: BackupManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            val sessionViewModel: SessionViewModel = hiltViewModel()
            val prefs by sessionViewModel.preferences.collectAsStateWithLifecycle()
            val gateState by sessionViewModel.gateState.collectAsStateWithLifecycle()
            val hasAdmin by sessionViewModel.hasAdmin.collectAsStateWithLifecycle()
            val users by sessionViewModel.activeUsers.collectAsStateWithLifecycle()
            val isBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()
            val errorMessage by sessionViewModel.errorMessage.collectAsStateWithLifecycle()
            val licenseStatus by sessionViewModel.licenseStatus.collectAsStateWithLifecycle()
            val isLicenseBusy by sessionViewModel.isLicenseBusy.collectAsStateWithLifecycle()
            val licenseError by sessionViewModel.licenseErrorMessage.collectAsStateWithLifecycle()
            val licenseCooldown by sessionViewModel.licenseCooldownSeconds.collectAsStateWithLifecycle()
            val hasRecoverableExpired by sessionViewModel.hasRecoverableExpiredLicense.collectAsStateWithLifecycle()
            val licenseAdminVm: LicenseAdminViewModel = hiltViewModel()
            val licenseAdminState by licenseAdminVm.uiState.collectAsStateWithLifecycle()
            val broadcastVm: BroadcastViewModel = hiltViewModel()
            val broadcastState by broadcastVm.uiState.collectAsStateWithLifecycle()
            val stressTestVm: StressTestViewModel = hiltViewModel()
            val stressTestState by stressTestVm.uiState.collectAsStateWithLifecycle()
            var seasonalSpec by remember { mutableStateOf(SeasonalThemeResolver.resolveCurrent()) }
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner) {
                val timeChangeReceiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        seasonalSpec = SeasonalThemeResolver.resolveCurrent()
                        sessionViewModel.recheckLicenseIntegrity()
                        licenseAdminVm.refreshClockBaseline()
                    }
                }
                val timeFilter = IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_DATE_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                }
                ContextCompat.registerReceiver(
                    this@MainActivity,
                    timeChangeReceiver,
                    timeFilter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        seasonalSpec = SeasonalThemeResolver.resolveCurrent()
                        sessionViewModel.recheckLicenseIntegrity()
                        licenseAdminVm.refreshClockBaseline()
                        licenseAdminVm.refreshOwnerSession(forceTokenRefresh = true)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    runCatching { unregisterReceiver(timeChangeReceiver) }
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(licenseStatus is LicenseStatus.Verified) {
                if (licenseStatus is LicenseStatus.Verified) {
                    sessionViewModel.pingLicensedDeviceHeartbeatIfOnline()
                }
            }

            LaunchedEffect(Unit) {
                while (true) {
                    delay(SeasonalThemeResolver.millisUntilNextMidnight())
                    seasonalSpec = SeasonalThemeResolver.resolveCurrent()
                }
            }

            LaunchedEffect(gateState, seasonalSpec.occasion) {
                val isRamadan = seasonalSpec.occasion == SeasonalOccasion.RAMADAN
                when (gateState) {
                    AuthGateState.Splash,
                    AuthGateState.LicenseRequired,
                    AuthGateState.PinLogin -> enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT
                        )
                    )
                    is AuthGateState.Authenticated -> enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = if (isRamadan) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        }
                    )
                    else -> enableEdgeToEdge(
                        statusBarStyle = if (isRamadan) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        },
                        navigationBarStyle = if (isRamadan) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        }
                    )
                }
            }

            MamoAccountingTheme(
                themeMode = prefs.themeMode,
                seasonalThemeSpec = seasonalSpec
            ) {
                val context = LocalContext.current
                var winterPreviewTrigger by remember { mutableIntStateOf(0) }
                val gateTarget = when (gateState) {
                    AuthGateState.Splash,
                    AuthGateState.PinLogin -> GateCrossfadeTarget.ConnectedEntrance
                    else -> GateCrossfadeTarget.Other(gateState)
                }
                WinterSnowHost(
                    mode = prefs.winterSnowEffectMode,
                    previewTrigger = winterPreviewTrigger
                ) {
                    Crossfade(
                        targetState = gateTarget,
                        animationSpec = tween(500),
                        label = "auth_gate_crossfade"
                    ) { target ->
                    when (target) {
                        GateCrossfadeTarget.ConnectedEntrance -> {
                            val startSettled = remember { gateState != AuthGateState.Splash }
                            MamoConnectedSplashAndLoginScreen(
                                hasAdmin = hasAdmin,
                                users = users,
                                digitStyle = prefs.digitStyle,
                                storePhone = prefs.storePhone,
                                isBusy = isBusy,
                                errorMessage = errorMessage,
                                startSettled = startSettled,
                                showLoginCardAtEnd = licenseStatus is LicenseStatus.Verified,
                                onIntroFinished = { sessionViewModel.onSplashFinished() },
                                onToggleDigitStyle = {
                                    sessionViewModel.setDigitStyle(
                                        if (prefs.digitStyle == DigitStyle.ENGLISH) DigitStyle.ARABIC else DigitStyle.ENGLISH
                                    )
                                },
                                onPinLogin = { uid, pin ->
                                    sessionViewModel.loginWithPin(uid, pin) {
                                        if (prefs.securityCaptureOnFailedPin &&
                                            SecurityCameraCaptureManager.hasCameraPermission(context)
                                        ) {
                                            SecurityCameraCaptureManager.captureFrontPhotoOnce(context, lifecycleOwner)
                                        } else {
                                            null
                                        }
                                    }
                                },
                                onBiometricUnlock = { sessionViewModel.unlockAdminWithBiometric() },
                                onOpenFirstRunSetup = { sessionViewModel.openFirstRunSetup() }
                            )
                        }
                        is GateCrossfadeTarget.Other -> when (val gate = target.state) {
                            AuthGateState.Splash,
                            AuthGateState.PinLogin -> Unit
                            AuthGateState.LicenseRequired -> {
                                if (licenseAdminState.openConsoleFromLockScreen && licenseAdminState.isOwnerVerified) {
                                    LicenseAdminScreen(
                                        uiState = licenseAdminState,
                                        onBack = { licenseAdminVm.closeConsoleFromLockScreen() },
                                        onGenerateLicense = { note, type -> licenseAdminVm.generateLicenseKey(note, type) },
                                        onGenerateBatch = { count, note, type -> licenseAdminVm.generateLicenseBatch(count, note, type) },
                                        onTransferLicense = { rec -> licenseAdminVm.transferLicenseReset(rec) },
                                        onRenewLicense = { rec, days, perm -> licenseAdminVm.renewLicenseDuration(rec, days, perm) },
                                        onToggleRevokeLicense = { key, revoked -> licenseAdminVm.setLicenseRevoked(key, revoked) },
                                        onDeleteUnusedLicense = { key -> licenseAdminVm.deleteUnusedLicense(key) },
                                        onSignOutOwner = { licenseAdminVm.signOutOwnerSession() },
                                        onRetryLockGate = { licenseAdminVm.retryLockOwnerGate() },
                                        onRecheckGate = { licenseAdminVm.recheckOwnerGateStatus() },
                                        broadcasts = broadcastState.broadcasts,
                                        isPublishingBroadcast = broadcastState.isPublishing,
                                        broadcastStatusMessage = broadcastState.statusMessage,
                                        broadcastErrorMessage = broadcastState.errorMessage,
                                        onPublishBroadcast = { title, msg, sev ->
                                            broadcastVm.publishBroadcast(title, msg, sev, licenseAdminState.signedInEmail.orEmpty())
                                        },
                                        onDeleteBroadcast = { id -> broadcastVm.deleteBroadcast(id) },
                                        stressTestState = stressTestState,
                                        onSelectStressPreset = { stressTestVm.selectPreset(it) },
                                        onStartStressTest = { stressTestVm.startStressTest(it) },
                                        onCancelStressTest = { stressTestVm.cancelActiveRun() },
                                        onRunStressBenchmarks = { stressTestVm.runBenchmarksOnly() },
                                        onClearStressTestData = { stressTestVm.clearStressTestData() }
                                    )
                                } else {
                                    val combinedError = licenseAdminState.unauthorizedAlertMessage ?: licenseError
                                    LicenseActivationScreen(
                                        deviceDisplayCode = sessionViewModel.deviceDisplayFingerprint,
                                        isBusy = isLicenseBusy,
                                        errorMessage = combinedError,
                                        cooldownSeconds = licenseCooldown,
                                        onActivateKey = { sessionViewModel.activateLicenseKey(it) },
                                        onClearError = {
                                            sessionViewModel.clearLicenseError()
                                            licenseAdminVm.consumeUnauthorizedAlert()
                                        },
                                        onExitApp = { finish() },
                                        hasRecoverableExpiredLicense = hasRecoverableExpired,
                                        onCheckRenewal = { sessionViewModel.checkRemoteLicenseRenewal() },
                                        onSecretOwnerGesture = {
                                            licenseAdminVm.onSecretOwnerGestureTriggered(fromLockScreen = true)
                                        }
                                    )
                                }
                            }
                            is AuthGateState.Welcome -> {
                                if (licenseStatus !is LicenseStatus.Verified) {
                                    LaunchedEffect(licenseStatus) { sessionViewModel.recheckLicenseIntegrity() }
                                    LicenseActivationScreen(
                                        deviceDisplayCode = sessionViewModel.deviceDisplayFingerprint,
                                        isBusy = isLicenseBusy,
                                        errorMessage = licenseError,
                                        cooldownSeconds = licenseCooldown,
                                        onActivateKey = { sessionViewModel.activateLicenseKey(it) },
                                        onClearError = { sessionViewModel.clearLicenseError() },
                                        onExitApp = { finish() },
                                        onSecretOwnerGesture = {
                                            licenseAdminVm.onSecretOwnerGestureTriggered(fromLockScreen = true)
                                        }
                                    )
                                } else {
                                    MamoWelcomeScreen(
                                        hasAdmin = gate.hasAdmin,
                                        storeName = prefs.storeName,
                                        storeSubtitle = prefs.storeSubtitle,
                                        onContinueClick = { sessionViewModel.proceedFromWelcome() }
                                    )
                                }
                            }
                            AuthGateState.FirstRunSetup -> {
                                if (licenseStatus !is LicenseStatus.Verified) {
                                    LaunchedEffect(licenseStatus) { sessionViewModel.recheckLicenseIntegrity() }
                                    LicenseActivationScreen(
                                        deviceDisplayCode = sessionViewModel.deviceDisplayFingerprint,
                                        isBusy = isLicenseBusy,
                                        errorMessage = licenseError,
                                        cooldownSeconds = licenseCooldown,
                                        onActivateKey = { sessionViewModel.activateLicenseKey(it) },
                                        onClearError = { sessionViewModel.clearLicenseError() },
                                        onExitApp = { finish() },
                                        onSecretOwnerGesture = {
                                            licenseAdminVm.onSecretOwnerGestureTriggered(fromLockScreen = true)
                                        }
                                    )
                                } else {
                                    BackHandler { sessionViewModel.backToLogin() }
                                    FirstRunSetupScreen(
                                        isBusy = isBusy,
                                        errorMessage = errorMessage,
                                        onCompleteSetup = { name, pin, rate, biometric ->
                                            sessionViewModel.completeFirstRunSetup(name, pin, rate, biometric)
                                        },
                                        onBackToWelcome = { sessionViewModel.backToLogin() }
                                    )
                                }
                            }
                            is AuthGateState.Authenticated -> {
                                if (licenseStatus !is LicenseStatus.Verified) {
                                    LaunchedEffect(licenseStatus) { sessionViewModel.recheckLicenseIntegrity() }
                                    LicenseActivationScreen(
                                        deviceDisplayCode = sessionViewModel.deviceDisplayFingerprint,
                                        isBusy = isLicenseBusy,
                                        errorMessage = licenseError,
                                        cooldownSeconds = licenseCooldown,
                                        onActivateKey = { sessionViewModel.activateLicenseKey(it) },
                                        onClearError = { sessionViewModel.clearLicenseError() },
                                        onExitApp = { finish() },
                                        onSecretOwnerGesture = {
                                            licenseAdminVm.onSecretOwnerGestureTriggered(fromLockScreen = true)
                                        }
                                    )
                                } else {
                                    MainAppShell(
                                        session = gate.session,
                                        prefs = prefs,
                                        pdfGenerator = pdfGenerator,
                                        backupManager = backupManager,
                                        sessionViewModel = sessionViewModel,
                                        licenseAdminVm = licenseAdminVm,
                                        onPreviewWinterSnow = { winterPreviewTrigger++ }
                                    )
                                }
                            }
                        }
                    }
                }

                    if (!licenseAdminState.isOwnerVerified && licenseAdminState.showSecretAuthDialog) {
                        SecretOwnerAuthDialog(
                            isBusy = licenseAdminState.isAuthBusy,
                            errorMessage = licenseAdminState.errorMessage,
                            onSignInOwner = { licenseAdminVm.signInOwnerWithGoogle(context) },
                            onDismiss = { licenseAdminVm.dismissSecretAuthDialog() }
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as? MamoApplication)?.triggerSafeCloseBackup()
    }
}

private sealed interface GateCrossfadeTarget {
    data object ConnectedEntrance : GateCrossfadeTarget
    data class Other(val state: AuthGateState) : GateCrossfadeTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppShell(
    session: ActiveSession,
    prefs: AppPreferences,
    pdfGenerator: PdfInvoiceGenerator,
    backupManager: BackupManager,
    sessionViewModel: SessionViewModel,
    licenseAdminVm: LicenseAdminViewModel,
    onPreviewWinterSnow: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val licenseAdminState by licenseAdminVm.uiState.collectAsStateWithLifecycle()
    val dashVm: DashboardViewModel = hiltViewModel()
    val invVm: InventoryViewModel = hiltViewModel()
    val bulkImportVm: BulkImportViewModel = hiltViewModel()
    val posVm: PosViewModel = hiltViewModel()
    val backofficeVm: InvoicesAndFinanceViewModel = hiltViewModel()
    val portabilityVm: JsonPortabilityViewModel = hiltViewModel()
    val advisorVm: LocalSmartAdvisorViewModel = hiltViewModel()
    val broadcastVm: BroadcastViewModel = hiltViewModel()
    val broadcastState by broadcastVm.uiState.collectAsStateWithLifecycle()
    val stressTestVm: StressTestViewModel = hiltViewModel()
    val stressTestState by stressTestVm.uiState.collectAsStateWithLifecycle()

    val homeState by dashVm.homeState.collectAsStateWithLifecycle()
    val dashBusy by dashVm.isBusy.collectAsStateWithLifecycle()
    val pendingDriveConsent by dashVm.pendingDriveConsent.collectAsStateWithLifecycle()
    val invState by invVm.uiState.collectAsStateWithLifecycle()
    val bulkImportState by bulkImportVm.uiState.collectAsStateWithLifecycle()
    val repricePreview by invVm.repricePreview.collectAsStateWithLifecycle()
    val posState by posVm.uiState.collectAsStateWithLifecycle()
    val posSubmitting by posVm.isSubmitting.collectAsStateWithLifecycle()
    val backofficeState by backofficeVm.uiState.collectAsStateWithLifecycle()
    val pairedBluetoothPrinters by backofficeVm.pairedBluetoothPrinters.collectAsStateWithLifecycle()
    val discoveredBluetoothPrinters by backofficeVm.discoveredBluetoothPrinters.collectAsStateWithLifecycle()
    val isScanningBluetooth by backofficeVm.isScanningBluetooth.collectAsStateWithLifecycle()
    val selectedSaleItems by backofficeVm.selectedSaleItems.collectAsStateWithLifecycle()
    val purchasePickerProducts by backofficeVm.purchasePickerProducts.collectAsStateWithLifecycle()
    val inspectedJsonBundle by portabilityVm.inspectedJsonBundle.collectAsStateWithLifecycle()
    val inspectedInvoicesBundle by portabilityVm.inspectedInvoicesBundle.collectAsStateWithLifecycle()
    val portabilityBusy by portabilityVm.isBusy.collectAsStateWithLifecycle()

    var pendingBluetoothPrintAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val bluetoothPrintPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val action = pendingBluetoothPrintAction
        pendingBluetoothPrintAction = null
        action?.invoke()
    }
    fun runWithBluetoothPrintPermission(action: () -> Unit) {
        if (posVm.requiresBluetoothPrintPermission(prefs)) {
            pendingBluetoothPrintAction = action
            bluetoothPrintPermLauncher.launch(posVm.requiredBluetoothPermissions())
        } else {
            action()
        }
    }

    val dashMsg by dashVm.statusMessage.collectAsStateWithLifecycle()
    val invMsg by invVm.statusMessage.collectAsStateWithLifecycle()
    val posMsg by posVm.statusMessage.collectAsStateWithLifecycle()
    val backofficeMsg by backofficeVm.statusMessage.collectAsStateWithLifecycle()
    val portabilityMsg by portabilityVm.statusMessage.collectAsStateWithLifecycle()
    val sessionErr by sessionViewModel.errorMessage.collectAsStateWithLifecycle()
    val sessionMsg by sessionViewModel.statusMessage.collectAsStateWithLifecycle()
    val sessionBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()
    val portabilityShareableFile by portabilityVm.shareableFile.collectAsStateWithLifecycle()

    val posPdf by posVm.generatedPdfFile.collectAsStateWithLifecycle()
    val invQrPdf by invVm.generatedQrPdfFile.collectAsStateWithLifecycle()
    val invMovementsPdf by invVm.generatedMovementsPdfFile.collectAsStateWithLifecycle()
    val posWhatsAppReq by posVm.whatsAppShareRequest.collectAsStateWithLifecycle()
    val backofficeWhatsAppReq by backofficeVm.whatsAppShareRequest.collectAsStateWithLifecycle()
    val backofficePdf by backofficeVm.pdfToShare.collectAsStateWithLifecycle()
    val backofficeShareFile by backofficeVm.shareFile.collectAsStateWithLifecycle()
    val lastCompletedInvoice by posVm.lastCompletedInvoice.collectAsStateWithLifecycle()
    val lastCompletedCustomerInfo by posVm.lastCompletedCustomerInfo.collectAsStateWithLifecycle()

    val ocrModelManager = remember(context) {
        com.example.core.ocr.HighAccuracyOcrModelManager.shared(context.applicationContext)
    }
    val highAccuracyOcrState by ocrModelManager.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var promptedNotificationPerm by rememberSaveable { mutableStateOf(false) }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !promptedNotificationPerm &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            promptedNotificationPerm = true
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(dashMsg) {
        dashMsg?.let {
            snackbarHostState.showSnackbar(it)
            dashVm.clearMessage()
        }
    }
    LaunchedEffect(invMsg) {
        invMsg?.let {
            snackbarHostState.showSnackbar(it)
            invVm.clearMessage()
        }
    }
    LaunchedEffect(bulkImportState.statusMessage) {
        bulkImportState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            bulkImportVm.clearMessage()
        }
    }
    LaunchedEffect(highAccuracyOcrState.statusMessage, highAccuracyOcrState.errorMessage) {
        val msg = highAccuracyOcrState.statusMessage ?: highAccuracyOcrState.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            ocrModelManager.clearStatusMessage()
        }
    }
    LaunchedEffect(posMsg) {
        posMsg?.let {
            snackbarHostState.showSnackbar(it)
            posVm.clearMessage()
        }
    }
    LaunchedEffect(backofficeMsg) {
        backofficeMsg?.let {
            snackbarHostState.showSnackbar(it)
            backofficeVm.clearMessage()
        }
    }
    LaunchedEffect(portabilityMsg) {
        portabilityMsg?.let {
            snackbarHostState.showSnackbar(it)
            portabilityVm.clearStatusMessage()
        }
    }
    LaunchedEffect(sessionErr) {
        sessionErr?.let {
            snackbarHostState.showSnackbar(it)
            sessionViewModel.clearError()
        }
    }
    LaunchedEffect(sessionMsg) {
        sessionMsg?.let {
            snackbarHostState.showSnackbar(it)
            sessionViewModel.clearStatusMessage()
        }
    }
    LaunchedEffect(licenseAdminState.unauthorizedAlertMessage) {
        licenseAdminState.unauthorizedAlertMessage?.let {
            snackbarHostState.showSnackbar(it)
            licenseAdminVm.consumeUnauthorizedAlert()
        }
    }

    suspend fun safeShareChooser(intent: Intent, title: String) {
        val launched = runCatching {
            context.startActivity(Intent.createChooser(intent, title))
            true
        }.getOrDefault(false)
        if (!launched) {
            snackbarHostState.showSnackbar("تعذر فتح نافذة المشاركة: لا يوجد تطبيق متاح على الجهاز")
        }
    }

    LaunchedEffect(posPdf) {
        posPdf?.let { file ->
            runCatching { pdfGenerator.buildSharePdfIntent(file) }
                .onSuccess { intent -> safeShareChooser(intent, "مشاركة فاتورة PDF") }
                .onFailure { snackbarHostState.showSnackbar("تعذر تجهيز ملف PDF للمشاركة") }
            posVm.clearGeneratedPdf()
        }
    }
    LaunchedEffect(invQrPdf) {
        invQrPdf?.let { file ->
            runCatching { pdfGenerator.buildSharePdfIntent(file) }
                .onSuccess { intent -> safeShareChooser(intent, "مشاركة / طباعة ملصقات QR") }
                .onFailure { snackbarHostState.showSnackbar("تعذر تجهيز ملصقات QR للمشاركة") }
            invVm.clearGeneratedQrPdf()
        }
    }
    LaunchedEffect(invMovementsPdf) {
        invMovementsPdf?.let { file ->
            runCatching { pdfGenerator.buildSharePdfIntent(file) }
                .onSuccess { intent -> safeShareChooser(intent, "مشاركة تقرير حركات المخزون PDF") }
                .onFailure { snackbarHostState.showSnackbar("تعذر تجهيز تقرير حركات المخزون للمشاركة") }
            invVm.clearGeneratedMovementsPdf()
        }
    }
    LaunchedEffect(posWhatsAppReq) {
        posWhatsAppReq?.let { req ->
            val ok = WhatsAppShareHelper.shareToWhatsApp(context, req)
            posVm.clearWhatsAppShare()
            if (!ok) {
                snackbarHostState.showSnackbar("تعذر فتح تطبيق واتساب أو نافذة المشاركة")
            }
        }
    }
    LaunchedEffect(backofficeWhatsAppReq) {
        backofficeWhatsAppReq?.let { req ->
            val ok = WhatsAppShareHelper.shareToWhatsApp(context, req)
            backofficeVm.clearWhatsAppShare()
            if (!ok) {
                snackbarHostState.showSnackbar("تعذر فتح تطبيق واتساب أو نافذة المشاركة")
            }
        }
    }
    LaunchedEffect(backofficePdf) {
        backofficePdf?.let { file ->
            runCatching { pdfGenerator.buildSharePdfIntent(file) }
                .onSuccess { intent -> safeShareChooser(intent, "مشاركة مستند PDF") }
                .onFailure { snackbarHostState.showSnackbar("تعذر تجهيز مستند PDF للمشاركة") }
            backofficeVm.clearPdf()
        }
    }
    LaunchedEffect(backofficeShareFile) {
        backofficeShareFile?.let { (file, mime) ->
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.onSuccess { intent ->
                safeShareChooser(intent, "مشاركة التقرير")
            }.onFailure {
                snackbarHostState.showSnackbar("تعذر تجهيز ملف التقرير للمشاركة")
            }
            backofficeVm.clearShareFile()
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var selectedStoreCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var moreSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var restoreImportOriginTab by rememberSaveable { mutableStateOf(MainTab.MORE) }
    var restoreImportOriginSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var restoreImportInitialTab by rememberSaveable { mutableStateOf(0) }
    var reportsOriginTab by rememberSaveable { mutableStateOf(MainTab.MORE) }
    var reportsOriginSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var advisorOriginTab by rememberSaveable { mutableStateOf(MainTab.MORE) }
    var advisorOriginSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var stockMovementsOriginTab by rememberSaveable { mutableStateOf(MainTab.MORE) }
    var stockMovementsOriginSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var storageOriginSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var generalSubScreenReturn by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var openAdvisorModelManager by rememberSaveable { mutableStateOf(false) }
    var showQuickSaleDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickExpenseDialog by rememberSaveable { mutableStateOf(false) }
    var showDailyClosingDialog by rememberSaveable { mutableStateOf(false) }
    var pendingAdminGate by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    val verifyAdminPinFn: suspend (String, String) -> Boolean = { pin, action ->
        sessionViewModel.verifyAdminPin(pin, action) {
            if (prefs.securityCaptureOnFailedPin &&
                SecurityCameraCaptureManager.hasCameraPermission(context)
            ) {
                SecurityCameraCaptureManager.captureFrontPhotoOnce(context, lifecycleOwner)
            } else {
                null
            }
        }
    }
    fun openWithAdminPinGate(title: String, description: String, onUnlocked: () -> Unit) {
        pendingAdminGate = Triple(title, description, onUnlocked)
    }

    LaunchedEffect(selectedTab, moreSubScreen) {
        if (selectedTab == MainTab.MORE &&
            (moreSubScreen == MoreSubScreen.BACKUP_RESTORE || moreSubScreen == MoreSubScreen.RESTORE_AND_IMPORT)
        ) {
            dashVm.refreshSqliteHealthAndBackups()
        }
    }

    LaunchedEffect(portabilityShareableFile) {
        val share = portabilityShareableFile ?: return@LaunchedEffect
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", share.file)
            Intent(Intent.ACTION_SEND).apply {
                type = share.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.onSuccess { intent ->
            safeShareChooser(intent, "مشاركة ملف التصدير")
        }.onFailure {
            snackbarHostState.showSnackbar("تعذر تجهيز ملف التصدير للمشاركة")
        }
        portabilityVm.clearShareableFile()
    }

    if (selectedTab != MainTab.HOME && moreSubScreen == MoreSubScreen.MENU) {
        BackHandler {
            selectedTab = MainTab.HOME
        }
    }

    if (selectedTab == MainTab.MORE && moreSubScreen != MoreSubScreen.MENU) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (moreSubScreen) {
                MoreSubScreen.STOCK_MOVEMENTS -> {
                    val stockMovementsState by invVm.stockMovementsState.collectAsStateWithLifecycle()
                    StockMovementsScreen(
                        uiState = stockMovementsState,
                        prefs = prefs,
                        onBack = {
                            moreSubScreen = stockMovementsOriginSubScreen
                            selectedTab = stockMovementsOriginTab
                            stockMovementsOriginTab = MainTab.MORE
                            stockMovementsOriginSubScreen = MoreSubScreen.MENU
                        },
                        onSearchChange = { invVm.setMovementSearchQuery(it) },
                        onSelectFilter = { invVm.setMovementFilter(it) },
                        onSelectDateRange = { invVm.setMovementDateRange(it) },
                        onLoadMoreMovements = { invVm.loadMoreMovements() },
                        onOpenInventory = {
                            invVm.setStatusFilter(null)
                            invVm.setSearchQuery("")
                            moreSubScreen = MoreSubScreen.MENU
                            selectedTab = MainTab.INVENTORY
                        },
                        onOpenLowStockInInventory = {
                            invVm.selectCategory(null)
                            invVm.setSearchQuery("")
                            invVm.setStatusFilter(com.example.domain.model.StockStatus.LOW)
                            moreSubScreen = MoreSubScreen.MENU
                            selectedTab = MainTab.INVENTORY
                        },
                        onOpenOutOfStockInInventory = {
                            invVm.selectCategory(null)
                            invVm.setSearchQuery("")
                            invVm.setStatusFilter(com.example.domain.model.StockStatus.OUT_OF_STOCK)
                            moreSubScreen = MoreSubScreen.MENU
                            selectedTab = MainTab.INVENTORY
                        },
                        onOpenProductInInventory = { prod ->
                            invVm.selectCategory(null)
                            invVm.setStatusFilter(null)
                            invVm.setSearchQuery(prod.internalCode.ifBlank { prod.name })
                            moreSubScreen = MoreSubScreen.MENU
                            selectedTab = MainTab.INVENTORY
                        },
                        onOpenProductNameInInventory = { prodName ->
                            invVm.selectCategory(null)
                            invVm.setStatusFilter(null)
                            invVm.setSearchQuery(prodName)
                            moreSubScreen = MoreSubScreen.MENU
                            selectedTab = MainTab.INVENTORY
                        },
                        onRecordStocktake = { id, qty, note -> invVm.recordStocktake(id, qty, note) },
                        onVerifyAdminPin = verifyAdminPinFn,
                        onPrintQrLabelsPdf = { invVm.printQrLabelsPdf(it) },
                        onPrintQrLabelsThermal = { items ->
                            if (invVm.requiresBluetoothPrintPermission(prefs)) {
                                pendingBluetoothPrintAction = { invVm.printQrLabelsThermal(items) }
                                bluetoothPrintPermLauncher.launch(invVm.requiredBluetoothPermissions())
                            } else {
                                invVm.printQrLabelsThermal(items)
                            }
                        },
                        onExportMovementsCsv = { uri, rows -> invVm.exportStockMovementsCsv(uri, rows) },
                        onExportMovementsPdf = { rows, filterLabel ->
                            invVm.generateStockMovementsPdf(rows, filterLabel)
                        }
                    )
                }
                MoreSubScreen.STORAGE_COMPRESSION -> {
                    val dashState by dashVm.uiState.collectAsStateWithLifecycle()
                    val storageUsage by dashVm.storageUsage.collectAsStateWithLifecycle()
                    val lastCompaction by dashVm.lastCompactionResult.collectAsStateWithLifecycle()
                    val productImagesStats by dashVm.productImagesStats.collectAsStateWithLifecycle()
                    val lastImageBatchSummary by dashVm.lastImageBatchSummary.collectAsStateWithLifecycle()
                    StorageCompressionScreen(
                        usage = storageUsage,
                        lastResult = lastCompaction,
                        sqliteHealth = dashState.sqliteHealth,
                        prefs = prefs,
                        isBusy = dashBusy,
                        onBack = {
                            moreSubScreen = storageOriginSubScreen
                            storageOriginSubScreen = MoreSubScreen.MENU
                        },
                        onRefresh = {
                            dashVm.refreshStorageUsage()
                            dashVm.refreshSqliteHealthAndBackups()
                        },
                        onCompactDatabase = { dashVm.compactDatabaseAndCleanCaches(purgeTemp = true) },
                        onPurgeTempFiles = { dashVm.purgeTempCacheFiles() },
                        onToggleGzipCompression = { dashVm.setCompressLocalBackups(it) },
                        onOpenBackupScreen = {
                            openWithAdminPinGate(
                                "حماية النسخ الاحتياطي",
                                "إدارة النسخ الاحتياطي والاستعادة تتطلب رمز PIN المدير."
                            ) {
                                generalSubScreenReturn = MoreSubScreen.STORAGE_COMPRESSION
                                moreSubScreen = MoreSubScreen.BACKUP_RESTORE
                            }
                        },
                        productImagesStats = productImagesStats,
                        lastImageBatchSummary = lastImageBatchSummary,
                        onOptimizeProductImages = { applyWybg -> dashVm.optimizeAllProductImages(applyWybg) }
                    )
                }
                MoreSubScreen.COMPREHENSIVE_REPORTS -> {
                    val reportsVm: ComprehensiveReportsViewModel = hiltViewModel()
                    ComprehensiveReportsScreen(
                        viewModel = reportsVm,
                        onNavigateBack = {
                            moreSubScreen = reportsOriginSubScreen
                            selectedTab = reportsOriginTab
                            reportsOriginTab = MainTab.MORE
                            reportsOriginSubScreen = MoreSubScreen.MENU
                        },
                        onOpenAiAdvisor = {
                            advisorOriginTab = MainTab.MORE
                            advisorOriginSubScreen = MoreSubScreen.COMPREHENSIVE_REPORTS
                            openAdvisorModelManager = true
                            selectedTab = MainTab.MORE
                            moreSubScreen = MoreSubScreen.AI_ADVISOR
                        }
                    )
                }
                MoreSubScreen.AI_ADVISOR -> {
                    val advisorState by advisorVm.uiState.collectAsStateWithLifecycle()
                    LocalAiAdvisorScreen(
                        uiState = advisorState,
                        initialShowModelManager = openAdvisorModelManager,
                        onBack = {
                            openAdvisorModelManager = false
                            moreSubScreen = advisorOriginSubScreen
                            selectedTab = advisorOriginTab
                            advisorOriginTab = MainTab.MORE
                            advisorOriginSubScreen = MoreSubScreen.MENU
                        },
                        onSendQuestion = { advisorVm.sendQuestion(it) },
                        onStopGeneration = { advisorVm.stopGeneration() },
                        onClearChat = { advisorVm.clearChat() },
                        onDownloadModel = { advisorVm.downloadModel(it) },
                        onCancelDownload = { advisorVm.cancelDownload(it) },
                        onActivateModel = { advisorVm.activateModel(it) },
                        onUnloadModel = { advisorVm.unloadModel() },
                        onDeleteModel = { advisorVm.deleteModel(it) },
                        onSetThreads = { advisorVm.setThreads(it) },
                        onImportCustomGguf = { advisorVm.importCustomGguf(it) },
                        onClearStatusMessage = { advisorVm.clearStatusMessage() },
                        onSaveAiConfig = { advisorVm.updateAiConfig(it) },
                        onResetAiConfig = { advisorVm.resetAiConfigDefaults() }
                    )
                }
                MoreSubScreen.PARTIES_DEBTS -> PartiesAndDebtsScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = {
                        moreSubScreen = generalSubScreenReturn
                        generalSubScreenReturn = MoreSubScreen.MENU
                    },
                    onAddCustomer = { n, p, a, l -> backofficeVm.addCustomer(n, p, a, l) },
                    onAddSupplier = { n, p, a -> backofficeVm.addSupplier(n, p, a) },
                    onPayDebt = { id, amt, curr, note -> backofficeVm.payDebt(id, amt, curr, note) },
                    onShareStatementPdf = { id, name, isCust, bal ->
                        backofficeVm.sharePartyStatementPdf(id, name, isCust, bal)
                    },
                    onUpdateDebtDueDate = { id, dueAt -> backofficeVm.updateDebtDueDate(id, dueAt) },
                    onDeleteSupplier = { supId, onDone -> backofficeVm.deleteSupplier(supId, onDone) },
                    onVerifyAdminPin = verifyAdminPinFn,
                    onShareStatementWhatsApp = { id, name, isCust, bal, phone ->
                        backofficeVm.sharePartyStatementToWhatsApp(id, name, isCust, bal, phone)
                    },
                    onUpdateCustomerCreditLimit = { custId, newLimit ->
                        backofficeVm.updateCustomerCreditLimit(custId, newLimit)
                    }
                )
                MoreSubScreen.FINANCE_LEDGER -> CashLedgerAndExpensesScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = {
                        moreSubScreen = generalSubScreenReturn
                        generalSubScreenReturn = MoreSubScreen.MENU
                    },
                    onAddExpense = { cat, amt, curr, loss, uri, note, payMethod, attName ->
                        backofficeVm.addExpense(cat, amt, curr, loss, uri, note, payMethod, attName)
                    },
                    onAddWithdrawal = { amt, curr, note -> backofficeVm.addWithdrawal(amt, curr, note) },
                    onAddCapital = { type, amt, curr, note -> backofficeVm.addCapital(type, amt, curr, note) },
                    onOpenDailyClosing = { showDailyClosingDialog = true }
                )
                MoreSubScreen.RESTORE_AND_IMPORT -> {
                    val dashState by dashVm.uiState.collectAsStateWithLifecycle()
                    RestoreAndImportScreen(
                        dashboardState = dashState,
                        bulkImportState = bulkImportState,
                        prefs = prefs,
                        isRestoreBusy = dashBusy,
                        canRestoreDatabase = session.role == UserRole.ADMIN,
                        initialTab = restoreImportInitialTab,
                        onBack = {
                            moreSubScreen = restoreImportOriginSubScreen
                            selectedTab = restoreImportOriginTab
                            restoreImportOriginTab = MainTab.MORE
                            restoreImportOriginSubScreen = MoreSubScreen.MENU
                            restoreImportInitialTab = 0
                        },
                        onInspectSafUri = { dashVm.inspectSafBackupUri(it) },
                        onInspectEntry = { dashVm.inspectBackupEntry(it) },
                        onConfirmRestore = { dashVm.confirmRestoreInspectedBackup(it) },
                        onClearInspection = { dashVm.clearInspectedBackup() },
                        onVerifyAdminPin = verifyAdminPinFn,
                        onPickSpreadsheetUri = { bulkImportVm.loadSpreadsheetUri(it) },
                        onExportTemplate = { uri, isXlsx -> bulkImportVm.exportOfficialTemplate(uri, isXlsx) },
                        onExportErrors = { uri, isXlsx -> bulkImportVm.exportErrorsReport(uri, isXlsx) },
                        onUpdateColumnMapping = { f, idx -> bulkImportVm.updateColumnMapping(f, idx) },
                        onSelectImportMode = { bulkImportVm.setImportMode(it) },
                        onSelectDefaultDuplicateAction = { bulkImportVm.setDefaultDuplicateAction(it) },
                        onSetRowDuplicateAction = { rowNum, act -> bulkImportVm.setRowDuplicateAction(rowNum, act) },
                        onToggleApproveQtyUpdate = { bulkImportVm.setApproveQuantityUpdate(it) },
                        onSelectDefaultCurrency = { bulkImportVm.setDefaultCurrency(it) },
                        onSelectFilter = { bulkImportVm.setFilter(it) },
                        onExecuteImport = { bulkImportVm.executeImport() },
                        onResetBulkImport = { bulkImportVm.resetWizard() }
                    )
                }
                MoreSubScreen.BACKUP_RESTORE -> {
                    val dashState by dashVm.uiState.collectAsStateWithLifecycle()
                    BackupAndRestoreScreen(
                        dashboardState = dashState,
                        prefs = prefs,
                        firebaseUser = null,
                        isBusy = dashBusy || portabilityBusy || sessionBusy,
                        backupManager = backupManager,
                        pendingDriveConsent = pendingDriveConsent,
                        onBack = {
                            moreSubScreen = generalSubScreenReturn
                            generalSubScreenReturn = MoreSubScreen.MENU
                        },
                        onOpenRestoreScreen = {
                            restoreImportOriginTab = MainTab.MORE
                            restoreImportOriginSubScreen = MoreSubScreen.BACKUP_RESTORE
                            restoreImportInitialTab = 0
                            moreSubScreen = MoreSubScreen.RESTORE_AND_IMPORT
                        },
                        onRefreshHealth = { dashVm.refreshSqliteHealthAndBackups() },
                        onLinkGoogle = {},
                        onSetSafFolder = { dashVm.saveSafBackupFolder(it) },
                        onTestSafFolder = { dashVm.testSafFolder() },
                        onRunLocalBackup = { dashVm.runLocalBackup() },
                        onDeleteLocalEntry = { dashVm.deleteLocalBackupEntry(it) },
                        onUpdateAutoBackupConfig = { enabled, hour, freq, hrs, retention, onClose ->
                            dashVm.updateAutoBackupConfig(enabled, hour, freq, hrs, retention, onClose)
                        },
                        onToggleFirebaseCloud = { enabled ->
                            dashVm.setFirebaseCloudEnabled(enabled)
                        },
                        onDeleteLocalStoreDatabase = {
                            dashVm.deleteLocalStoreDatabase {
                                sessionViewModel.handleLocalDatabaseReset()
                            }
                        },
                        onDeleteFirebaseCloudData = {
                            dashVm.deleteFirebaseCloudData(accessToken = null) {}
                        },
                        onSelectDriveAccount = { email -> dashVm.selectDriveAccount(email, context) },
                        onUnlinkDriveAccount = { dashVm.unlinkDriveAccount() },
                        onSaveCloudPassphrase = { passphrase -> dashVm.saveCloudBackupPassphrase(passphrase) },
                        onDriveAction = { action, allowPrompt -> dashVm.triggerDriveAction(action, allowPrompt, context) },
                        onDriveConsentResult = { token, err -> dashVm.onDriveConsentResult(token, err) },
                        onExportDatabaseSafFile = { dashVm.exportDatabaseToSafFile(it) },
                        inspectedJsonBundle = inspectedJsonBundle,
                        inspectedInvoicesBundle = inspectedInvoicesBundle,
                        signingFingerprints = portabilityVm.appSigningFingerprints,
                        onExportJsonSaf = { portabilityVm.exportDatabaseJsonToSaf(it) },
                        onShareJsonFile = { portabilityVm.shareDatabaseJson(compressed = prefs.compressLocalBackups) },
                        onInspectJsonUri = { portabilityVm.inspectJsonFile(it) },
                        onConfirmJsonImport = { portabilityVm.confirmJsonImport(it) },
                        onClearJsonInspection = { portabilityVm.clearInspectedJsonBundle() },
                        onExportInvoicesOnlySaf = { portabilityVm.exportInvoicesOnlyJsonToSaf(it) },
                        onShareInvoicesOnlyJson = { portabilityVm.shareInvoicesOnlyJson() },
                        onExportCatalogOnlySaf = { portabilityVm.exportCatalogOnlyJsonToSaf(it) },
                        onShareCatalogOnlyJson = { portabilityVm.shareCatalogOnlyJson() },
                        onInspectInvoicesOnlyUri = { portabilityVm.inspectInvoicesOnlyFile(it) },
                        onConfirmInvoicesOnlyImport = { portabilityVm.confirmInvoicesOnlyImport(it) },
                        onClearInvoicesInspection = { portabilityVm.clearInspectedInvoicesBundle() },
                        onDeleteLocalStorePreservingAuth = { dashVm.deleteLocalStoreDataPreservingAuth() },
                        onPruneOldBackups = { dashVm.pruneOldBackupsNow() },
                        onAuditSafetyBackups = { dashVm.auditSafetyBackupsNow() },
                        onWipeAllDeviceFiles = {
                            dashVm.wipeAllDataFromDevice {
                                sessionViewModel.handleLocalDatabaseReset()
                            }
                        },
                        onVerifyAdminPin = verifyAdminPinFn
                    )
                }
                MoreSubScreen.WORKERS_AUDIT -> WorkersAndAuditScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = {
                        moreSubScreen = generalSubScreenReturn
                        generalSubScreenReturn = MoreSubScreen.MENU
                    },
                    onCreateWorker = { n, pin, perms -> backofficeVm.createWorker(n, pin, perms) },
                    onToggleActive = { id, active -> backofficeVm.toggleWorkerActive(id, active) },
                    onDeleteWorker = { backofficeVm.deleteWorker(it) },
                    onUpdateWorker = { id, perms, newPin -> backofficeVm.updateWorker(id, perms, newPin) },
                    onExportDailyOpsPdf = { dateKey -> backofficeVm.exportDailyEmployeeOperationsPdf(dateKey) },
                    onExportDailyOpsExcel = { dateKey -> backofficeVm.exportDailyEmployeeOperationsExcel(dateKey) }
                )
                MoreSubScreen.NOTIFICATIONS -> NotificationsScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = {
                        moreSubScreen = generalSubScreenReturn
                        generalSubScreenReturn = MoreSubScreen.MENU
                    },
                    onMarkRead = { backofficeVm.markNotificationRead(it) },
                    onMarkAllRead = { backofficeVm.markAllNotificationsRead() },
                    onRunChecksNow = { backofficeVm.runNotificationChecksNow() },
                    onToggleLowStockAlerts = { backofficeVm.setLowStockNotificationsEnabled(it) },
                    onToggleDebtAlerts = { backofficeVm.setDebtReminderNotificationsEnabled(it) },
                    onChangeDebtReminderDays = { backofficeVm.setDebtReminderDaysAhead(it) },
                    broadcasts = broadcastState.broadcasts
                )
                MoreSubScreen.SETTINGS -> {
                    val advisorState by advisorVm.uiState.collectAsStateWithLifecycle()
                    SettingsScreen(
                        prefs = prefs,
                        firebaseUser = null,
                        onBack = {
                            backofficeVm.stopBluetoothPrinterScan()
                            moreSubScreen = MoreSubScreen.MENU
                        },
                        onThemeChange = { sessionViewModel.setThemeMode(it) },
                        onWinterSnowModeChange = { sessionViewModel.setWinterSnowEffectMode(it) },
                        onPreviewWinterSnow = onPreviewWinterSnow,
                        onDigitStyleChange = { sessionViewModel.setDigitStyle(it) },
                        onProfitModeChange = { sessionViewModel.setProfitFormulaMode(it) },
                        onSaveStoreProfile = { n, sub, ph, addr, f ->
                            backofficeVm.updateStoreProfile(n, sub, ph, addr, f)
                        },
                        onSavePrinter = { type, addr, name, width ->
                            backofficeVm.updatePrinterConfig(type, addr, name, width)
                        },
                        onTestPrinter = { backofficeVm.testThermalPrinter() },
                        onLinkGoogle = {
                            generalSubScreenReturn = MoreSubScreen.SETTINGS
                            moreSubScreen = MoreSubScreen.BACKUP_RESTORE
                        },
                        onUpdateAdminPin = { pin, bio ->
                            backofficeVm.updateAdminSecurity(pin.takeIf { it.isNotBlank() }, bio, null)
                        },
                        onToggleLowStockAlerts = { backofficeVm.setLowStockNotificationsEnabled(it) },
                        onToggleDebtAlerts = { backofficeVm.setDebtReminderNotificationsEnabled(it) },
                        onChangeDebtReminderDays = { backofficeVm.setDebtReminderDaysAhead(it) },
                        pairedPrinters = pairedBluetoothPrinters,
                        discoveredPrinters = discoveredBluetoothPrinters,
                        isScanningBluetooth = isScanningBluetooth,
                        bluetoothAvailability = backofficeVm.getBluetoothAvailability(),
                        requiredBluetoothPermissions = backofficeVm.requiredBluetoothPermissions(),
                        onRefreshPairedPrinters = { backofficeVm.loadPairedBluetoothPrinters() },
                        onStartBluetoothScan = { backofficeVm.startBluetoothPrinterScan() },
                        onStopBluetoothScan = { backofficeVm.stopBluetoothPrinterScan() },
                        onSelectBluetoothPrinter = { dev, width -> backofficeVm.selectBluetoothPrinter(dev, width) },
                        onSaveLowStockThreshold = { threshold, applyGlobally, applyAll ->
                            backofficeVm.updateLowStockThreshold(threshold, applyGlobally, applyAll)
                        },
                        onSaveCurrencySymbols = { usdSym, localSym ->
                            backofficeVm.updateCurrencySymbols(usdSym, localSym)
                        },
                        onResetCurrencySymbols = {
                            backofficeVm.updateCurrencySymbols("$", "ل.س")
                        },
                        onOpenSubScreen = { target ->
                            when (target) {
                                MoreSubScreen.STOCK_MOVEMENTS -> {
                                    stockMovementsOriginTab = MainTab.MORE
                                    stockMovementsOriginSubScreen = MoreSubScreen.SETTINGS
                                    moreSubScreen = MoreSubScreen.STOCK_MOVEMENTS
                                }
                                MoreSubScreen.STORAGE_COMPRESSION -> {
                                    storageOriginSubScreen = MoreSubScreen.SETTINGS
                                    moreSubScreen = MoreSubScreen.STORAGE_COMPRESSION
                                }
                                MoreSubScreen.COMPREHENSIVE_REPORTS -> {
                                    reportsOriginTab = MainTab.MORE
                                    reportsOriginSubScreen = MoreSubScreen.SETTINGS
                                    moreSubScreen = MoreSubScreen.COMPREHENSIVE_REPORTS
                                }
                                MoreSubScreen.AI_ADVISOR -> {
                                    advisorOriginTab = MainTab.MORE
                                    advisorOriginSubScreen = MoreSubScreen.SETTINGS
                                    openAdvisorModelManager = false
                                    moreSubScreen = MoreSubScreen.AI_ADVISOR
                                }
                                MoreSubScreen.RESTORE_AND_IMPORT -> {
                                    restoreImportOriginTab = MainTab.MORE
                                    restoreImportOriginSubScreen = MoreSubScreen.SETTINGS
                                    restoreImportInitialTab = 0
                                    moreSubScreen = MoreSubScreen.RESTORE_AND_IMPORT
                                }
                                else -> {
                                    generalSubScreenReturn = MoreSubScreen.SETTINGS
                                    moreSubScreen = target
                                }
                            }
                        },
                        onOpenAiModelManager = {
                            advisorOriginTab = MainTab.MORE
                            advisorOriginSubScreen = MoreSubScreen.SETTINGS
                            openAdvisorModelManager = true
                            moreSubScreen = MoreSubScreen.AI_ADVISOR
                        },
                        onToggleGzipBackupCompression = { dashVm.setCompressLocalBackups(it) },
                        highAccuracyOcrState = highAccuracyOcrState,
                        onDownloadHighAccuracyOcr = { ocrModelManager.startDownload() },
                        onCancelHighAccuracyOcrDownload = { ocrModelManager.cancelDownload() },
                        onToggleHighAccuracyOcr = { enabled -> ocrModelManager.setEnabled(enabled) },
                        onDeleteHighAccuracyOcr = { ocrModelManager.deleteDownloadedModels() },
                        aiRuntimeState = advisorState.runtime,
                        onSaveAiConfig = { advisorVm.updateAiConfig(it) },
                        onResetAiConfig = { advisorVm.resetAiConfigDefaults() },
                        onToggleSecurityCapture = { sessionViewModel.setSecurityCaptureOnFailedPin(it) },
                        isVerifiedOwner = licenseAdminState.isOwnerVerified
                    )
                }
                MoreSubScreen.LICENSE_ADMIN -> {
                    LaunchedEffect(licenseAdminState.isOwnerVerified) {
                        if (!licenseAdminState.isOwnerVerified) {
                            moreSubScreen = MoreSubScreen.MENU
                        }
                    }
                    LaunchedEffect(Unit) {
                        licenseAdminVm.refreshOwnerSession(forceTokenRefresh = true)
                    }
                    if (licenseAdminState.isOwnerVerified) {
                        LicenseAdminScreen(
                            uiState = licenseAdminState,
                            onBack = {
                                moreSubScreen = generalSubScreenReturn
                                generalSubScreenReturn = MoreSubScreen.MENU
                            },
                            onGenerateLicense = { note, type -> licenseAdminVm.generateLicenseKey(note, type) },
                            onGenerateBatch = { count, note, type -> licenseAdminVm.generateLicenseBatch(count, note, type) },
                            onTransferLicense = { rec -> licenseAdminVm.transferLicenseReset(rec) },
                            onRenewLicense = { rec, days, perm -> licenseAdminVm.renewLicenseDuration(rec, days, perm) },
                            onToggleRevokeLicense = { key, revoked -> licenseAdminVm.setLicenseRevoked(key, revoked) },
                            onDeleteUnusedLicense = { key -> licenseAdminVm.deleteUnusedLicense(key) },
                            onSignOutOwner = {
                                licenseAdminVm.signOutOwnerSession()
                                moreSubScreen = MoreSubScreen.MENU
                            },
                            onRetryLockGate = { licenseAdminVm.retryLockOwnerGate() },
                            onRecheckGate = { licenseAdminVm.recheckOwnerGateStatus() },
                            broadcasts = broadcastState.broadcasts,
                            isPublishingBroadcast = broadcastState.isPublishing,
                            broadcastStatusMessage = broadcastState.statusMessage,
                            broadcastErrorMessage = broadcastState.errorMessage,
                            onPublishBroadcast = { title, msg, sev ->
                                broadcastVm.publishBroadcast(title, msg, sev, licenseAdminState.signedInEmail.orEmpty())
                            },
                            onDeleteBroadcast = { id -> broadcastVm.deleteBroadcast(id) },
                            stressTestState = stressTestState,
                            onSelectStressPreset = { stressTestVm.selectPreset(it) },
                            onStartStressTest = { stressTestVm.startStressTest(it) },
                            onCancelStressTest = { stressTestVm.cancelActiveRun() },
                            onRunStressBenchmarks = { stressTestVm.runBenchmarksOnly() },
                            onClearStressTestData = { stressTestVm.clearStressTestData() }
                        )
                    }
                }
                MoreSubScreen.MENU -> Unit
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
            pendingAdminGate?.let { (title, desc, onUnlocked) ->
                com.example.ui.components.AdminPinVerificationDialog(
                    title = title,
                    actionDescription = desc,
                    onVerifyPin = { pin -> verifyAdminPinFn(pin, title) },
                    onVerified = {
                        pendingAdminGate = null
                        onUnlocked()
                    },
                    onDismiss = { pendingAdminGate = null }
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val ext = LocalMamoColors.current
        val seasonalSpec = LocalSeasonalThemeSpec.current
        val topBarBgColor = seasonalTopBarContainerColor(seasonalSpec.occasion)
        val storeTitleColor = seasonalTopBarStoreTitleColor(seasonalSpec.occasion)
        val badgeIconBgColor = seasonalTopBarIconBadgeColor(seasonalSpec.occasion)

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = topBarBgColor,
                            titleContentColor = Color.White,
                            actionIconContentColor = Color.White
                        ),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = badgeIconBgColor,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (seasonalSpec.isSeasonalActive) {
                                            SeasonalOrnamentIcon(
                                                occasion = seasonalSpec.occasion,
                                                primaryTint = storeTitleColor,
                                                secondaryTint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else {
                                            MamoBrandLogo(size = 36.dp)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = prefs.storeName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = storeTitleColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${session.user.name} • ${if (session.role == UserRole.ADMIN) "المدير العام" else "مبيعات"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                    actions = {
                        IconButton(
                            onClick = {
                                selectedTab = MainTab.POS
                                moreSubScreen = MoreSubScreen.MENU
                            },
                            modifier = Modifier.testTag("topbar_cart_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (posState.cart.isNotEmpty()) {
                                        Badge(containerColor = HeroOrangeCta, contentColor = Color.White) {
                                            Text(posState.cart.size.toString(), fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.ShoppingCart, contentDescription = "السلة")
                            }
                        }
                        IconButton(
                            onClick = {
                                selectedTab = MainTab.MORE
                                moreSubScreen = MoreSubScreen.NOTIFICATIONS
                            },
                            modifier = Modifier.testTag("topbar_notifications_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (backofficeState.unreadNotifications > 0) {
                                        Badge(containerColor = Color(0xFFF59E0B), contentColor = Color.White) {
                                            Text(backofficeState.unreadNotifications.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = "الإشعارات")
                            }
                        }
                        IconButton(
                            onClick = {
                                selectedTab = MainTab.INVOICES
                                moreSubScreen = MoreSubScreen.MENU
                            },
                            modifier = Modifier.testTag("topbar_invoices_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = "الفواتير")
                        }
                        if (session.role == UserRole.ADMIN) {
                            IconButton(
                                onClick = {
                                    openWithAdminPinGate(
                                        "حماية إعدادات التطبيق",
                                        "الدخول إلى إعدادات المتجر والأمان يتطلب رمز PIN المدير."
                                    ) {
                                        selectedTab = MainTab.MORE
                                        moreSubScreen = MoreSubScreen.SETTINGS
                                    }
                                },
                                modifier = Modifier.testTag("topbar_settings_btn")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "الإعدادات")
                            }
                        }
                        IconButton(
                            onClick = { sessionViewModel.lockApp() },
                            modifier = Modifier.testTag("topbar_lock_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = "قفل التطبيق")
                        }
                    }
                    )
                    SeasonalGreetingRibbon(seasonalSpec = seasonalSpec)
                    val shellLicenseStatus by sessionViewModel.licenseStatus.collectAsStateWithLifecycle()
                    var expiryBannerDismissed by remember { mutableStateOf(false) }
                    LicenseExpiryWarningRibbon(
                        licenseStatus = shellLicenseStatus,
                        dismissed = expiryBannerDismissed,
                        onDismiss = { expiryBannerDismissed = true }
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    val bottomTabs = remember { MainTab.entries.filter { it.inBottomBar } }
                    Surface(
                        color = ext.bottomNavBg,
                        shadowElevation = 14.dp,
                        border = BorderStroke(1.dp, ext.darkBorder.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .height(64.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            bottomTabs.forEach { tab ->
                                val isSelected = selectedTab == tab ||
                                    (selectedTab == MainTab.INVOICES && tab == MainTab.MORE)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable {
                                            if (tab == MainTab.CATEGORIES) {
                                                selectedStoreCategoryId = null
                                                posVm.selectCategory(null)
                                            }
                                            selectedTab = tab
                                            if (tab != MainTab.MORE) moreSubScreen = MoreSubScreen.MENU
                                        }
                                        .testTag(tab.tag),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Top
                                ) {
                                    val activeNavTint = Color(0xFF7EA2FF)
                                    val inactiveNavTint = Color(0xFF9AAAD8)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.55f)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                                            .background(if (isSelected) HeroOrangeCta else Color.Transparent)
                                    )
                                    Spacer(Modifier.weight(1f))
                                    BadgedBox(
                                        badge = {
                                            if (tab == MainTab.POS && posState.cart.isNotEmpty()) {
                                                Badge(
                                                    containerColor = HeroOrangeCta,
                                                    contentColor = Color.White
                                                ) {
                                                    Text(posState.cart.size.toString(), fontWeight = FontWeight.ExtraBold)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (isSelected) activeNavTint else inactiveNavTint,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isSelected) activeNavTint else inactiveNavTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = ext.bottomNavBg
                    ) {
                        MainTab.entries.filter { it.inBottomBar }.forEach { tab ->
                            val isSelected = selectedTab == tab
                                val activeRailTint = Color(0xFF7EA2FF)
                                val inactiveRailTint = Color(0xFF9AAAD8)
                                NavigationRailItem(
                                selected = isSelected,
                                onClick = {
                                    if (tab == MainTab.CATEGORIES) {
                                        selectedStoreCategoryId = null
                                        posVm.selectCategory(null)
                                    }
                                    selectedTab = tab
                                    if (tab != MainTab.MORE) moreSubScreen = MoreSubScreen.MENU
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (tab == MainTab.POS && posState.cart.isNotEmpty()) {
                                                Badge(containerColor = HeroOrangeCta, contentColor = Color.White) {
                                                    Text(posState.cart.size.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (isSelected) activeRailTint else inactiveRailTint
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        tab.label,
                                        color = if (isSelected) activeRailTint else inactiveRailTint
                                    )
                                },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val monthlyInsights = remember(
                        backofficeState.salesInvoices,
                        backofficeState.salesItems,
                        backofficeState.products
                    ) {
                        computeMonthlyProductInsights(
                            salesInvoices = backofficeState.salesInvoices,
                            salesItems = backofficeState.salesItems,
                            products = backofficeState.products
                        )
                    }
                    when (selectedTab) {
                        MainTab.HOME -> Column(modifier = Modifier.fillMaxSize()) {
                            broadcastState.latestUnseen?.let { bc ->
                                BroadcastAnnouncementBanner(
                                    broadcast = bc,
                                    onDismiss = { broadcastVm.dismissLatestBanner(bc.id) },
                                    onOpenNotifications = {
                                        broadcastVm.dismissLatestBanner(bc.id)
                                        selectedTab = MainTab.MORE
                                        moreSubScreen = MoreSubScreen.NOTIFICATIONS
                                    }
                                )
                            }
                            DashboardScreen(
                                uiState = homeState,
                                session = session,
                                prefs = prefs,
                                onUpdateRate = { rate, note -> dashVm.updateDailyRate(rate, note) },
                                onUpdateRateForDate = { dateKey, rate, note -> dashVm.updateRateForDate(dateKey, rate, note) },
                                onLoadDailyPriceSnapshots = { dashVm.loadDailyPriceSnapshots() },
                                onNavigateToPos = { showQuickSaleDialog = true },
                                onNavigateToInventory = { selectedTab = MainTab.INVENTORY },
                                onNavigateToInvoices = { selectedTab = MainTab.INVOICES },
                                onToggleDisplayCurrency = {
                                    sessionViewModel.setDisplayCurrency(
                                        if (prefs.displayCurrency == CurrencyCode.USD) CurrencyCode.SYP else CurrencyCode.USD
                                    )
                                },
                                onOpenCategoryInInventory = { catId ->
                                    selectedStoreCategoryId = catId
                                    posVm.selectCategory(catId)
                                    posVm.setSearchQuery("")
                                    selectedTab = MainTab.CATEGORIES
                                },
                                onOpenProductSearchInInventory = { q ->
                                    invVm.selectCategory(null)
                                    invVm.setSearchQuery(q)
                                    selectedTab = MainTab.INVENTORY
                                },
                                onOpenCategoriesTab = {
                                    selectedStoreCategoryId = null
                                    posVm.selectCategory(null)
                                    selectedTab = MainTab.CATEGORIES
                                },
                                onAddProductToCart = { prod ->
                                    posVm.addProductToCart(prod)
                                },
                                monthlyInsights = monthlyInsights,
                                onQuickExpense = { showQuickExpenseDialog = true },
                                onOpenDailyClosing = { showDailyClosingDialog = true }
                            )
                        }
                        MainTab.CATEGORIES -> CategoriesScreen(
                            uiState = posState,
                            prefs = prefs,
                            activeCategoryId = selectedStoreCategoryId,
                            onSelectCategoryId = { catId ->
                                selectedStoreCategoryId = catId
                                posVm.selectCategory(catId)
                            },
                            onSearchChange = { posVm.setSearchQuery(it) },
                            onBarcodeScanned = { posVm.addByBarcode(it) },
                            onDisplayCurrencyChange = { posVm.setDisplayCurrency(it) },
                            onAddProductToCart = { prod, qtyCount ->
                                posVm.addProductToCart(prod, qtyCount)
                            },
                            onLoadMoreProducts = { posVm.loadMorePosProducts() },
                            onOpenCart = { selectedTab = MainTab.POS }
                        )
                        MainTab.INVENTORY -> InventoryScreen(
                            uiState = invState,
                            session = session,
                            prefs = prefs,
                            repricePreview = repricePreview,
                            onSearchChange = { invVm.setSearchQuery(it) },
                            onSelectCategory = { invVm.selectCategory(it) },
                            onSelectStatus = { invVm.setStatusFilter(it) },
                            onSaveProduct = { prod, isNew -> invVm.saveProduct(prod, isNew) },
                            onSaveMultiProducts = { invVm.saveMultiProducts(it) },
                            onImportCsv = { invVm.importCsvUri(it) },
                            onDeleteProduct = { invVm.deleteProduct(it) },
                            onAddCategory = { invVm.addCategory(it) },
                            onPreviewReprice = { catId, pct -> invVm.loadRepricePreview(catId, pct) },
                            onApplyReprice = { catId, pct -> invVm.applyBatchReprice(catId, pct) },
                            onRecordStocktake = { id, qty, note -> invVm.recordStocktake(id, qty, note) },
                            observeMovements = { invVm.observeProductMovements(it) },
                            onOpenBulkImport = {
                                restoreImportOriginTab = MainTab.INVENTORY
                                restoreImportOriginSubScreen = MoreSubScreen.MENU
                                restoreImportInitialTab = 1
                                selectedTab = MainTab.MORE
                                moreSubScreen = MoreSubScreen.RESTORE_AND_IMPORT
                            },
                            onLoadMoreProducts = { invVm.loadMoreProducts() },
                            onMergeProducts = { primaryId, secondaryId, rPrice, rCurr, wPrice, wCurr ->
                                invVm.mergeProducts(primaryId, secondaryId, rPrice, rCurr, wPrice, wCurr)
                            },
                            onUpdateLowStockThreshold = { threshold, applyGlobally, applyAll ->
                                invVm.updateLowStockThreshold(threshold, applyGlobally, applyAll)
                            },
                            onVerifyAdminPin = verifyAdminPinFn,
                            onPrintQrLabelsPdf = { invVm.printQrLabelsPdf(it) },
                            onPrintQrLabelsThermal = { items ->
                                if (invVm.requiresBluetoothPrintPermission(prefs)) {
                                    pendingBluetoothPrintAction = { invVm.printQrLabelsThermal(items) }
                                    bluetoothPrintPermLauncher.launch(invVm.requiredBluetoothPermissions())
                                } else {
                                    invVm.printQrLabelsThermal(items)
                                }
                            },
                            onOpenStockMovements = {
                                stockMovementsOriginTab = MainTab.INVENTORY
                                stockMovementsOriginSubScreen = MoreSubScreen.MENU
                                selectedTab = MainTab.MORE
                                moreSubScreen = MoreSubScreen.STOCK_MOVEMENTS
                            },
                            onPrintPriceLabel = { prod ->
                                if (invVm.requiresBluetoothPrintPermission(prefs)) {
                                    pendingBluetoothPrintAction = { invVm.printBarcodePriceLabelThermal(prod, 1) }
                                    bluetoothPrintPermLauncher.launch(invVm.requiredBluetoothPermissions())
                                } else {
                                    invVm.printBarcodePriceLabelThermal(prod, 1)
                                }
                            },
                            onCategorySearchChange = { invVm.setCategorySearchQuery(it) },
                            onLoadMoreCategories = { invVm.loadMoreCategories() },
                            suppliers = backofficeState.suppliers
                        )
                        MainTab.POS -> PosScreen(
                            uiState = posState,
                            session = session,
                            prefs = prefs,
                            isSubmitting = posSubmitting,
                            onSelectCategory = { posVm.selectCategory(it) },
                            onSearchChange = { posVm.setSearchQuery(it) },
                            onBarcodeScanned = { posVm.addByBarcode(it) },
                            onSaleModeChange = { posVm.setSalePriceMode(it) },
                            onDisplayCurrencyChange = { posVm.setDisplayCurrency(it) },
                            onAddProduct = { posVm.addProductToCart(it) },
                            onUpdateQty = { pid, qty -> posVm.updateItemQuantity(pid, qty) },
                            onUpdatePriceAndDiscount = { pid, p, d -> posVm.updateItemPriceAndDiscount(pid, p, d) },
                            onSelectCustomer = { id, name -> posVm.selectCustomer(id, name) },
                            onQuickAddCustomer = { name, phone -> posVm.quickAddCustomer(name, phone) },
                            onPaymentMethodChange = { posVm.setPaymentMethod(it) },
                            onPaidAmountChange = { posVm.setPaidAmountText(it) },
                            onDiscountChange = { posVm.setDiscountText(it) },
                            onNotesChange = { posVm.setNotes(it) },
                            onCompleteSale = { action, ctx ->
                                if (action == com.example.ui.viewmodel.PosCompletionAction.SAVE_AND_PRINT) {
                                    runWithBluetoothPrintPermission { posVm.completeSale(action, ctx) }
                                } else {
                                    posVm.completeSale(action, ctx)
                                }
                            },
                            onLoadMoreProducts = { posVm.loadMorePosProducts() },
                            onDebtDueDateChange = { posVm.setDebtDueDateAt(it) },
                            onClearCart = { posVm.clearCart() },
                            onParkCart = { posVm.parkCurrentCart() },
                            onResumeParkedCart = { posVm.resumeParkedCart(it) },
                            onRemoveParkedCart = { posVm.removeParkedCart(it) },
                            onOpenCategories = {
                                selectedStoreCategoryId = null
                                posVm.selectCategory(null)
                                selectedTab = MainTab.CATEGORIES
                            }
                        )
                        MainTab.INVOICES -> InvoicesScreen(
                            uiState = backofficeState,
                            selectedSaleItems = selectedSaleItems,
                            session = session,
                            prefs = prefs,
                            onLoadSaleItems = { backofficeVm.loadSaleItems(it) },
                            onPrintThermalSale = { inv -> runWithBluetoothPrintPermission { backofficeVm.printThermalSale(inv) } },
                            onPrintA4Sale = { ctx, inv -> backofficeVm.printA4Sale(ctx, inv) },
                            onShareSalePdf = { backofficeVm.shareSalePdf(it) },
                            onSharePurchasePdf = { backofficeVm.sharePurchasePdf(it) },
                            onCancelSaleInvoice = { backofficeVm.cancelSaleInvoice(it) },
                            onCreatePurchase = { lines, supId, supName, curr, method, paid, disc, notes ->
                                backofficeVm.createPurchaseInvoice(lines, supId, supName, curr, method, paid, disc, notes)
                            },
                            onCreatePurchaseWithDueDate = { lines, supId, supName, curr, method, paid, disc, notes, dueAt ->
                                backofficeVm.createPurchaseInvoice(lines, supId, supName, curr, method, paid, disc, notes, dueAt)
                            },
                            onProcessReturn = { isSale, invId, pid, qty, reason ->
                                backofficeVm.processReturn(isSale, invId, pid, qty, reason)
                            },
                            purchasePickerProducts = purchasePickerProducts,
                            onSearchPurchaseProducts = { backofficeVm.setPurchaseProductQuery(it) },
                            onFilterPurchaseCategory = { backofficeVm.setPurchaseCategoryFilter(it) },
                            onFindExistingProductForPurchase = { q, bc -> backofficeVm.findExistingProductForPurchase(q, bc) },
                            onQuickAddSupplier = { n, p, a, onCreated -> backofficeVm.addSupplier(n, p, a, onCreated) },
                            onDeleteSupplier = { id, onDone -> backofficeVm.deleteSupplier(id, onDone) },
                            onVerifyAdminPin = verifyAdminPinFn,
                            onShareSaleWhatsApp = { backofficeVm.shareSaleToWhatsApp(it) },
                            inspectedInvoicesBundle = inspectedInvoicesBundle,
                            onExportInvoicesOnlySaf = { portabilityVm.exportInvoicesOnlyJsonToSaf(it) },
                            onShareInvoicesOnlyJson = { portabilityVm.shareInvoicesOnlyJson() },
                            onExportCatalogOnlySaf = { portabilityVm.exportCatalogOnlyJsonToSaf(it) },
                            onShareCatalogOnlyJson = { portabilityVm.shareCatalogOnlyJson() },
                            onSearchQueryChange = { backofficeVm.setInvoiceSearchQuery(it) },
                            onPaymentFilterChange = { backofficeVm.setInvoicePaymentFilter(it) },
                            onStatusFilterChange = { backofficeVm.setInvoiceStatusFilter(it) },
                            onDateRangeChange = { s, e -> backofficeVm.setInvoiceDateRange(s, e) },
                            onLoadMoreSales = { backofficeVm.loadMoreSalesInvoices() },
                            onLoadMorePurchases = { backofficeVm.loadMorePurchaseInvoices() },
                            onInspectInvoicesOnlyUri = { portabilityVm.inspectInvoicesOnlyFile(it) },
                            onConfirmInvoicesOnlyImport = { portabilityVm.confirmInvoicesOnlyImport(it) },
                            onClearInvoicesInspection = { portabilityVm.clearInspectedInvoicesBundle() },
                            onRepeatSaleInvoice = { inv, items ->
                                posVm.loadInvoiceForRepeat(inv, items) {
                                    selectedTab = MainTab.POS
                                }
                            },
                            onPrintReturnThermal = { ret ->
                                runWithBluetoothPrintPermission { backofficeVm.printThermalReturnReceipt(ret) }
                            },
                            onShareReturnPdf = { ret ->
                                backofficeVm.shareReturnReceiptPdf(ret)
                            }
                        )
                        MainTab.MORE -> {
                            LaunchedEffect(licenseAdminState.openConsoleAfterMenuVerification) {
                                if (licenseAdminState.openConsoleAfterMenuVerification && licenseAdminState.isOwnerVerified) {
                                    licenseAdminVm.consumeOpenConsoleAfterMenuVerification()
                                    moreSubScreen = MoreSubScreen.LICENSE_ADMIN
                                }
                            }
                            val dashState by dashVm.uiState.collectAsStateWithLifecycle()
                            val moreBackupReminder = remember(
                                dashState.sqliteHealth?.lastLocalBackupAt,
                                prefs.lastCloudBackupAt,
                                prefs.autoBackupEnabled,
                                prefs.digitStyle
                            ) {
                                com.example.ui.screens.evaluateBackupFreshness(
                                    lastLocalBackupAt = dashState.sqliteHealth?.lastLocalBackupAt,
                                    lastCloudBackupAt = prefs.lastCloudBackupAt,
                                    autoBackupEnabled = prefs.autoBackupEnabled,
                                    digitStyle = prefs.digitStyle
                                )
                            }
                            MoreMenuScreen(
                                session = session,
                                unreadNotifications = backofficeState.unreadNotifications,
                                isVerifiedOwner = licenseAdminState.isOwnerVerified,
                                backupReminder = moreBackupReminder,
                                onSecretOwnerGesture = {
                                    licenseAdminVm.onSecretOwnerGestureTriggered(fromLockScreen = false)
                                },
                                onNavigateSub = { target ->
                                when (target) {
                                    MoreSubScreen.SETTINGS -> openWithAdminPinGate(
                                        "حماية إعدادات التطبيق",
                                        "الدخول إلى إعدادات المتجر والأمان يتطلب رمز PIN المدير."
                                    ) { moreSubScreen = target }
                                    MoreSubScreen.COMPREHENSIVE_REPORTS -> openWithAdminPinGate(
                                        "حماية التقارير المالية",
                                        "استعراض التقارير المالية والأرباح يتطلب رمز PIN المدير."
                                    ) { moreSubScreen = target }
                                    MoreSubScreen.WORKERS_AUDIT -> openWithAdminPinGate(
                                        "حماية سجل التدقيق والعمال",
                                        "إدارة الموظفين وسجل التدقيق تتطلب رمز PIN المدير."
                                    ) { moreSubScreen = target }
                                    MoreSubScreen.BACKUP_RESTORE -> openWithAdminPinGate(
                                        "حماية النسخ الاحتياطي",
                                        "إدارة النسخ الاحتياطي تتطلب رمز PIN المدير."
                                    ) { moreSubScreen = target }
                                    MoreSubScreen.LICENSE_ADMIN -> openWithAdminPinGate(
                                        "حماية لوحة التراخيص",
                                        "إدارة وتوليد مفاتيح التراخيص السحابية يتطلب رمز PIN المدير."
                                    ) { moreSubScreen = target }
                                    MoreSubScreen.RESTORE_AND_IMPORT -> {
                                        restoreImportOriginTab = MainTab.MORE
                                        restoreImportOriginSubScreen = MoreSubScreen.MENU
                                        if (session.role == UserRole.ADMIN) {
                                            restoreImportInitialTab = 0
                                            openWithAdminPinGate(
                                                "حماية استعادة قاعدة البيانات",
                                                "فتح مركز استعادة قاعدة البيانات واستيراد الأصناف يتطلب رمز PIN المدير."
                                            ) { moreSubScreen = target }
                                        } else {
                                            restoreImportInitialTab = 1
                                            moreSubScreen = target
                                        }
                                    }
                                    else -> moreSubScreen = target
                                }
                            },
                            onLockApp = { sessionViewModel.lockApp() },
                            onOpenInvoices = {
                                selectedTab = MainTab.INVOICES
                                moreSubScreen = MoreSubScreen.MENU
                            }
                        )
                        }
                    }
                }
            }
        }
    }

    pendingAdminGate?.let { (title, desc, onUnlocked) ->
        com.example.ui.components.AdminPinVerificationDialog(
            title = title,
            actionDescription = desc,
            onVerifyPin = { pin -> verifyAdminPinFn(pin, title) },
            onVerified = {
                pendingAdminGate = null
                onUnlocked()
            },
            onDismiss = { pendingAdminGate = null }
        )
    }

    if (showQuickSaleDialog) {
        QuickSaleDialog(
            uiState = posState,
            prefs = prefs,
            isSubmitting = posSubmitting,
            onDismiss = { showQuickSaleDialog = false },
            onOpenFullPos = {
                showQuickSaleDialog = false
                selectedTab = MainTab.POS
                moreSubScreen = MoreSubScreen.MENU
            },
            onSubmitCartSale = { cartItems, mode, curr, custId, custName, custPhone, custAddr, payMethod, paidAmt, disc, notes, action, ctx ->
                val submitBlock = {
                    posVm.submitQuickCartSale(
                        cartItems = cartItems,
                        saleMode = mode,
                        currency = curr,
                        customerId = custId,
                        customerName = custName,
                        customerPhone = custPhone,
                        customerAddress = custAddr,
                        paymentMethod = payMethod,
                        paidAmountInCurrency = paidAmt,
                        discountInCurrency = disc,
                        notes = notes,
                        action = action,
                        contextForPrint = ctx,
                        debtDueDateAt = posState.debtDueDateAt,
                        onCompleted = { showQuickSaleDialog = false }
                    )
                }
                if (action == com.example.ui.viewmodel.PosCompletionAction.SAVE_AND_PRINT) {
                    runWithBluetoothPrintPermission(submitBlock)
                } else {
                    submitBlock()
                }
            },
            onQuickSaleCategoryChange = { posVm.setQuickSaleCategory(it) },
            onQuickSaleSearchChange = { posVm.setQuickSaleProductQuery(it) },
            onLoadMoreQuickSaleTools = { posVm.loadMoreQuickSaleTools() },
            onRepriceQuickCart = { items, mode, curr, cb -> posVm.repriceQuickCartItems(items, mode, curr, cb) },
            onDebtDueDateChange = { posVm.setDebtDueDateAt(it) },
            onLookupBarcodeForQuickSale = { code, onFound, onNotFound ->
                posVm.lookupProductByBarcodeForQuickSale(code, onFound, onNotFound)
            }
        )
    }

    lastCompletedInvoice?.let { (invoice, items) ->
        FormattedSalesInvoiceDialog(
            invoice = invoice,
            items = items,
            prefs = prefs,
            customerPhone = lastCompletedCustomerInfo.first,
            customerAddress = lastCompletedCustomerInfo.second,
            onPrintThermal = { runWithBluetoothPrintPermission { posVm.printThermalInvoice(invoice, items) } },
            onPrintA4 = { posVm.printA4Invoice(context, invoice, items, lastCompletedCustomerInfo.first, lastCompletedCustomerInfo.second) },
            onSharePdf = { posVm.shareInvoicePdf(invoice, items, lastCompletedCustomerInfo.first, lastCompletedCustomerInfo.second) },
            onShareWhatsApp = { posVm.shareInvoiceToWhatsApp(invoice, items, lastCompletedCustomerInfo.first, lastCompletedCustomerInfo.second) },
            onDismiss = { posVm.clearLastInvoice() }
        )
    }

    if (showQuickExpenseDialog) {
        QuickExpenseDialog(
            onAddExpense = { cat, amt, curr, loss, uri, note, payMethod, attName ->
                backofficeVm.addExpense(cat, amt, curr, loss, uri, note, payMethod, attName)
            },
            onAddWithdrawal = { amt, curr, note ->
                backofficeVm.addWithdrawal(amt, curr, note)
            },
            onDismiss = { showQuickExpenseDialog = false }
        )
    }

    if (showDailyClosingDialog) {
        val todayKey = remember { NumberFormatter.todayDateKey() }
        val closingSummary = remember(
            todayKey,
            backofficeState.salesInvoices,
            backofficeState.expenses,
            backofficeState.withdrawals,
            backofficeState.currentExchangeRate
        ) {
            computeDailyClosingSummary(
                dateKey = todayKey,
                salesInvoices = backofficeState.salesInvoices,
                expenses = backofficeState.expenses,
                withdrawals = backofficeState.withdrawals,
                exchangeRate = backofficeState.currentExchangeRate
            )
        }
        val canSeeProfit = session.role == UserRole.ADMIN || session.permissions.canViewProfits
        DailyClosingReportDialog(
            summary = closingSummary,
            prefs = prefs,
            canSeeProfit = canSeeProfit,
            onPrintThermal = {
                runWithBluetoothPrintPermission {
                    backofficeVm.printDailyClosingReport(closingSummary, canSeeProfit)
                }
            },
            onSharePdf = {
                backofficeVm.shareDailyClosingPdf(closingSummary, canSeeProfit)
            },
            onDismiss = { showDailyClosingDialog = false }
        )
    }
}
