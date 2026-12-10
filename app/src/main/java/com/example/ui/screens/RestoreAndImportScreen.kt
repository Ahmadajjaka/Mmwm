package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import com.example.domain.model.BackupFileInspection
import com.example.domain.model.BulkImportField
import com.example.domain.model.BulkImportMode
import com.example.domain.model.BulkImportPreviewFilter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DuplicateHandlingAction
import com.example.domain.model.LocalBackupEntry
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.BulkImportUiState
import com.example.ui.viewmodel.DashboardUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestoreAndImportScreen(
    dashboardState: DashboardUiState,
    bulkImportState: BulkImportUiState,
    prefs: AppPreferences,
    isRestoreBusy: Boolean,
    canRestoreDatabase: Boolean = true,
    initialTab: Int = 0,
    onBack: () -> Unit,
    onInspectSafUri: (android.net.Uri) -> Unit,
    onInspectEntry: (LocalBackupEntry) -> Unit,
    onConfirmRestore: (BackupFileInspection) -> Unit,
    onClearInspection: () -> Unit,
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null,
    onPickSpreadsheetUri: (android.net.Uri) -> Unit,
    onExportTemplate: (android.net.Uri, Boolean) -> Unit,
    onExportErrors: (android.net.Uri, Boolean) -> Unit,
    onUpdateColumnMapping: (BulkImportField, Int?) -> Unit,
    onSelectImportMode: (BulkImportMode) -> Unit,
    onSelectDefaultDuplicateAction: (DuplicateHandlingAction) -> Unit,
    onSetRowDuplicateAction: (Int, DuplicateHandlingAction) -> Unit,
    onToggleApproveQtyUpdate: (Boolean) -> Unit,
    onSelectDefaultCurrency: (CurrencyCode) -> Unit,
    onSelectFilter: (BulkImportPreviewFilter) -> Unit,
    onExecuteImport: () -> Unit,
    onResetBulkImport: () -> Unit
) {
    BackHandler(onBack = onBack)
    val clampedInitial = initialTab.coerceIn(0, 1)
    var selectedTab by rememberSaveable(clampedInitial) { mutableIntStateOf(clampedInitial) }

    LaunchedEffect(clampedInitial) {
        selectedTab = clampedInitial
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "استعادة قاعدة البيانات واستيراد الأصناف",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("restore_import_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.fillMaxWidth().testTag("restore_import_tabs")
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            "استعادة قاعدة البيانات",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = {
                        Icon(
                            Icons.Filled.Restore,
                            contentDescription = "استعادة قاعدة البيانات",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("restore_import_tab_restore")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            "استيراد الأصناف",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = {
                        Icon(
                            Icons.Filled.UploadFile,
                            contentDescription = "استيراد الأصناف",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("restore_import_tab_import")
                )
            }

            when (selectedTab) {
                0 -> {
                    if (canRestoreDatabase) {
                        RestoreDatabaseContent(
                            dashboardState = dashboardState,
                            prefs = prefs,
                            isBusy = isRestoreBusy,
                            onInspectSafUri = onInspectSafUri,
                            onInspectEntry = onInspectEntry,
                            onConfirmRestore = onConfirmRestore,
                            onClearInspection = onClearInspection,
                            onVerifyAdminPin = onVerifyAdminPin,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        EmptyStateView(
                            icon = Icons.Filled.AdminPanelSettings,
                            title = "استعادة قاعدة البيانات للمدير فقط",
                            subtitle = "يمكنك استخدام تبويب «استيراد الأصناف» لاستيراد ملفات Excel و CSV وفق صلاحياتك.",
                            actionLabel = "الانتقال إلى استيراد الأصناف",
                            onAction = { selectedTab = 1 },
                            modifier = Modifier.fillMaxSize().testTag("restore_admin_only_notice")
                        )
                    }
                }
                else -> {
                    BulkImportContent(
                        uiState = bulkImportState,
                        prefs = prefs,
                        onPickSpreadsheetUri = onPickSpreadsheetUri,
                        onExportTemplate = onExportTemplate,
                        onExportErrors = onExportErrors,
                        onUpdateColumnMapping = onUpdateColumnMapping,
                        onSelectImportMode = onSelectImportMode,
                        onSelectDefaultDuplicateAction = onSelectDefaultDuplicateAction,
                        onSetRowDuplicateAction = onSetRowDuplicateAction,
                        onToggleApproveQtyUpdate = onToggleApproveQtyUpdate,
                        onSelectDefaultCurrency = onSelectDefaultCurrency,
                        onSelectFilter = onSelectFilter,
                        onExecuteImport = onExecuteImport,
                        onReset = onResetBulkImport,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
