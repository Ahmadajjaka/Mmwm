package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.domain.model.CompactionResultSummary
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.StorageUsageSnapshot
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.BackupAndRestoreScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.MoreSubScreen
import com.example.ui.screens.RestoreAndImportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StorageCompressionScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BulkImportUiState
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.HomeSummaryUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StorageCompressionAndHomeRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var backupManager: BackupManager
    private lateinit var portabilityManager: JsonDatabasePortabilityManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        prefsRepo = PreferencesRepository(context)
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo)
        portabilityManager = JsonDatabasePortabilityManager(
            context = context,
            db = db,
            userDao = db.userDao(),
            systemDao = db.systemDao(),
            exchangeRateDao = db.exchangeRateDao(),
            inventoryDao = db.inventoryDao(),
            partyDao = db.partyDao(),
            invoiceDao = db.invoiceDao(),
            financeDao = db.financeDao(),
            comprehensiveDao = db.comprehensiveAccountingDao(),
            backupManager = backupManager
        )
    }

    @After
    fun teardown() {
        runCatching { if (db.isOpen) db.close() }
        context.deleteDatabase(MamoDatabase.DB_NAME)
        backupManager.backupDirectory().deleteRecursively()
        File(context.cacheDir, "exports").deleteRecursively()
        File(context.cacheDir, "json_exports").deleteRecursively()
    }

    private suspend fun seedSampleData() {
        db.userDao().insertUser(
            UserEntity(
                id = "u-admin",
                name = "أحمد المامو",
                role = "ADMIN",
                pinHash = "hash",
                pinSalt = "salt",
                permissionsJson = "{}",
                createdBy = "SYSTEM"
            )
        )
        db.inventoryDao().insertCategory(
            CategoryEntity(id = "cat-1", name = "عدة يدوية", createdBy = "u-admin")
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "p-1",
                name = "مفتاح إنجليزي",
                sku = "SKU-WR-01",
                internalCode = "MAMO-WR-01",
                categoryId = "cat-1",
                quantity = 20.0,
                purchasePrice = 5.0,
                retailPrice = 8.0,
                wholesalePrice = 7.0,
                createdBy = "u-admin"
            )
        )
    }

    @Test
    fun gzipBackup_compressesInspectsRestores_andSupportsUncompressedFallback() = runTest {
        seedSampleData()

        // 1) Compressed backup enabled (default true)
        prefsRepo.setCompressLocalBackups(true)
        val gzLog = backupManager.createLocalBackup(createdBy = "TEST").getOrThrow()
        assertTrue(gzLog.fileName.endsWith(".db.gz"))
        val gzFile = File(gzLog.filePathOrUri)
        assertTrue(gzFile.exists() && gzFile.length() > 0L)

        // Inspect .db.gz transparently
        val inspection = backupManager.inspectLocalFile(gzFile).getOrThrow()
        assertTrue(inspection.integrityOk)
        assertTrue(inspection.schemaCompatible)
        assertEquals(1L, inspection.recordCount)

        // Mutate DB then restore from .db.gz
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "p-extra",
                name = "منتج مؤقت",
                sku = "SKU-EX-01",
                internalCode = "MAMO-EX-01",
                categoryId = "cat-1",
                quantity = 1.0,
                purchasePrice = 1.0,
                retailPrice = 2.0,
                wholesalePrice = 1.5,
                createdBy = "u-admin"
            )
        )
        assertNotNull(db.inventoryDao().getProductById("p-extra"))

        val restoredCount = backupManager.restoreFromLocalFile(gzFile).getOrThrow()
        assertEquals(1L, restoredCount)

        // Reopen DB instance after swapDatabaseFile closed old instance
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        assertNotNull(db.inventoryDao().getProductById("p-1"))
        assertEquals(null, db.inventoryDao().getProductById("p-extra"))

        // 2) Uncompressed .db still works when GZIP toggle is off
        prefsRepo.setCompressLocalBackups(false)
        val rawBackupManager = BackupManager(context, db, db.systemDao(), prefsRepo)
        val rawLog = rawBackupManager.createLocalBackup(createdBy = "TEST").getOrThrow()
        assertTrue(rawLog.fileName.endsWith(".db"))
        assertFalse(rawLog.fileName.endsWith(".gz"))
        val rawInspect = rawBackupManager.inspectLocalFile(File(rawLog.filePathOrUri)).getOrThrow()
        assertTrue(rawInspect.integrityOk)
    }

    @Test
    fun compactAndVacuumDatabase_cleansTempCaches_logsAudit_andCompressesJsonGzip() = runTest {
        seedSampleData()

        // Create temp files in cacheDir/exports, cacheDir/json_exports and staging prefix
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val jsonExportsDir = File(context.cacheDir, "json_exports").apply { mkdirs() }
        val dummyPdf = File(exportsDir, "old_invoice.pdf").apply { writeBytes(ByteArray(4096) { 1 }) }
        val dummyJson = File(jsonExportsDir, "old_export.json").apply { writeBytes(ByteArray(2048) { 2 }) }
        val dummyStage = File(context.cacheDir, "inspect_saf_999.db").apply { writeBytes(ByteArray(1024) { 3 }) }

        val usageBefore = backupManager.measureStorageUsage()
        assertEquals(3, usageBefore.tempFilesCount)
        assertTrue(usageBefore.tempCacheBytes >= 7168L)

        val summary = backupManager.compactAndVacuumDatabase(
            operatorUserId = "u-admin",
            operatorUserName = "أحمد المامو",
            purgeTempFiles = true
        ).getOrThrow()

        assertEquals(3, summary.tempFilesDeleted)
        assertTrue(summary.freedTempBytes >= 7168L)
        assertFalse(dummyPdf.exists())
        assertFalse(dummyJson.exists())
        assertFalse(dummyStage.exists())

        val auditLogs = db.systemDao().observeAuditLogs().first()
        assertTrue(auditLogs.any { it.actionType == "STORAGE_COMPACT_VACUUM" })

        val updatedPrefs = prefsRepo.preferences.first()
        assertTrue(updatedPrefs.lastCompactionAt > 0L)

        // Verify JSON GZIP export & round-trip inspection
        val gzJsonFile = portabilityManager.writeFullJsonToCacheFile(compressed = true).getOrThrow()
        assertTrue(gzJsonFile.name.endsWith(".json.gz"))
        val bundle = portabilityManager.inspectJsonUri(Uri.fromFile(gzJsonFile)).getOrThrow()
        assertEquals(1, bundle.products.size)
        assertEquals("مفتاح إنجليزي", bundle.products.first().name)
    }

    @Test
    fun streamlinedDashboardScreen_showsOnlyEssentialSummary_andHidesMovedSections() {
        val adminUser = UserEntity(
            id = "u-admin",
            name = "أحمد المامو",
            role = "ADMIN",
            pinHash = "h",
            pinSalt = "s",
            permissionsJson = "{}",
            createdBy = "SYSTEM"
        )
        val session = ActiveSession(
            user = adminUser,
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )
        var currencyToggled = false
        var posClicked = false

        composeRule.setContent {
            MamoAccountingTheme {
                DashboardScreen(
                    uiState = HomeSummaryUiState(
                        todaySalesUsd = 120.0,
                        todaySalesSyp = 1_620_000.0,
                        todayInvoicesCount = 4,
                        currentExchangeRate = 13500.0,
                        isTodayRateMissing = false
                    ),
                    session = session,
                    prefs = AppPreferences(displayCurrency = CurrencyCode.USD),
                    onUpdateRate = { _, _ -> },
                    onNavigateToPos = { posClicked = true },
                    onNavigateToInventory = {},
                    onNavigateToInvoices = {},
                    onToggleDisplayCurrency = { currencyToggled = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Essential sections & unclipped Shopping labels must exist
        composeRule.onNodeWithTag("dashboard_hero_sales_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_banner_shop_btn").assertIsDisplayed()
        composeRule.onNodeWithText("تسوق الآن").assertIsDisplayed()
        composeRule.onNodeWithText("تسوق الآن • بيع سريع").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_currency_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("dashboard_quick_sale_btn").assertIsDisplayed().performClick()
        assertTrue(currencyToggled)
        assertTrue(posClicked)

        // Heavy / secondary sections must NOT exist on Home
        composeRule.onNodeWithTag("dashboard_low_stock_alert_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("weekly_profit_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_ai_advisor_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_comprehensive_reports_btn").assertDoesNotExist()
    }

    @Test
    fun storageCompressionScreen_andSettingsHub_triggerExpectedActions() {
        var compactClicked = false
        var purgeClicked = false
        var gzipToggledTo: Boolean? = null

        composeRule.setContent {
            MamoAccountingTheme {
                StorageCompressionScreen(
                    usage = StorageUsageSnapshot(
                        dbTotalBytes = 250_000L,
                        dbMainBytes = 240_000L,
                        walBytes = 10_000L,
                        shmBytes = 0L,
                        backupsBytes = 90_000L,
                        backupsCount = 2,
                        compressedBackupsCount = 2,
                        tempCacheBytes = 12_000L,
                        tempFilesCount = 3,
                        freeStorageMb = 7000.0,
                        lastCompactionAt = null,
                        lastCompactionSavedBytes = 0L
                    ),
                    lastResult = CompactionResultSummary(
                        beforeDbBytes = 260_000L,
                        afterDbBytes = 250_000L,
                        savedDbBytes = 10_000L,
                        tempFilesDeleted = 3,
                        freedTempBytes = 12_000L
                    ),
                    sqliteHealth = SqliteHealthReport(
                        isHealthy = true,
                        integrityMessage = "ok",
                        readWriteProbePassed = true,
                        dbSizeMb = 0.25,
                        freeStorageMb = 7000.0,
                        dbFilePath = "/data/user/0/com.example/databases/mamo_hardware.db",
                        tableCounts = emptyList(),
                        totalRecords = 15L,
                        lastLocalBackupAt = null,
                        lastLocalBackupSizeBytes = null,
                        lastLocalBackupStatus = null,
                        lastCloudBackupAt = null,
                        lastCloudBackupSizeBytes = null,
                        lastCloudBackupStatus = null,
                        backupOverdueWarning = false,
                        checkedAt = 1_700_000_000_000L
                    ),
                    prefs = AppPreferences(compressLocalBackups = true),
                    isBusy = false,
                    onBack = {},
                    onRefresh = {},
                    onCompactDatabase = { compactClicked = true },
                    onPurgeTempFiles = { purgeClicked = true },
                    onToggleGzipCompression = { gzipToggledTo = it },
                    onOpenBackupScreen = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("storage_compression_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("storage_compact_vacuum_btn")))
        composeRule.onNodeWithTag("storage_compact_vacuum_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("storage_compression_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("storage_gzip_switch")))
        composeRule.onNodeWithTag("storage_gzip_switch").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("storage_compression_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("storage_purge_temp_btn")))
        composeRule.onNodeWithTag("storage_purge_temp_btn").assertIsDisplayed().performClick()
        assertTrue(compactClicked)
        assertTrue(purgeClicked)
        assertEquals(false, gzipToggledTo)
    }

    @Test
    fun settingsIconHub_hidesDeletedScreensAndUsesSingleUnifiedRestoreImportIcon() {
        val clickedTargets = mutableListOf<MoreSubScreen>()
        composeRule.setContent {
            MamoAccountingTheme {
                SettingsScreen(
                    prefs = AppPreferences(),
                    firebaseUser = null,
                    onBack = {},
                    onThemeChange = {},
                    onDigitStyleChange = {},
                    onProfitModeChange = {},
                    onSaveStoreProfile = { _, _, _, _, _ -> },
                    onSavePrinter = { _, _, _, _ -> },
                    onTestPrinter = {},
                    onLinkGoogle = {},
                    onUpdateAdminPin = { _, _ -> },
                    onOpenSubScreen = { clickedTargets.add(it) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_tools_icon_hub_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_analytics_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_hub_cash_closing_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_hub_bulk_import_btn").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_hub_stock_movements_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_hub_storage_compression_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_hub_restore_import_btn").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(
            listOf(
                MoreSubScreen.STOCK_MOVEMENTS,
                MoreSubScreen.STORAGE_COMPRESSION,
                MoreSubScreen.RESTORE_AND_IMPORT
            ),
            clickedTargets
        )
    }

    @Test
    fun moreMenu_hidesDeletedScreensAndRoutesToUnifiedRestoreAndImportScreen() {
        val session = ActiveSession(
            user = UserEntity(
                id = "admin",
                name = "أحمد",
                role = UserRole.ADMIN.name,
                pinSalt = "s",
                pinHash = "h",
                permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )
        var navigatedTarget: MoreSubScreen? = null
        composeRule.setContent {
            MamoAccountingTheme {
                MoreMenuScreen(
                    session = session,
                    unreadNotifications = 0,
                    onNavigateSub = { navigatedTarget = it },
                    onLockApp = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("ملخص الأداء والرسوم البيانية").assertDoesNotExist()
        composeRule.onNodeWithText("إغلاق الصندوق اليومي والمطابقة").assertDoesNotExist()
        composeRule.onNodeWithTag("more_menu_list")
            .performScrollToNode(hasTestTag("more_menu_restore_import_row"))
        composeRule.onNodeWithTag("more_menu_restore_import_row").performClick()
        assertEquals(MoreSubScreen.RESTORE_AND_IMPORT, navigatedTarget)
    }

    @Test
    fun restoreAndImportScreen_switchesBetweenRestoreDatabaseAndImportProductsTabs() {
        composeRule.setContent {
            MamoAccountingTheme {
                RestoreAndImportScreen(
                    dashboardState = DashboardUiState(),
                    bulkImportState = BulkImportUiState(),
                    prefs = AppPreferences(),
                    isRestoreBusy = false,
                    canRestoreDatabase = true,
                    initialTab = 0,
                    onBack = {},
                    onInspectSafUri = {},
                    onInspectEntry = {},
                    onConfirmRestore = {},
                    onClearInspection = {},
                    onPickSpreadsheetUri = {},
                    onExportTemplate = { _, _ -> },
                    onExportErrors = { _, _ -> },
                    onUpdateColumnMapping = { _, _ -> },
                    onSelectImportMode = {},
                    onSelectDefaultDuplicateAction = {},
                    onSetRowDuplicateAction = { _, _ -> },
                    onToggleApproveQtyUpdate = {},
                    onSelectDefaultCurrency = {},
                    onSelectFilter = {},
                    onExecuteImport = {},
                    onResetBulkImport = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("restore_pick_external_db_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_import_tab_import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bulk_pick_file_btn").assertIsDisplayed()
    }

    @Test
    fun backupDeduplication_skipsIdenticalSnapshot_andCreatesNewOneAfterDataChange() = runTest {
        seedSampleData()
        prefsRepo.recordLocalBackupSignature("")
        prefsRepo.setCompressLocalBackups(true)

        val first = backupManager.createLocalBackup(createdBy = "TEST").getOrThrow()
        assertEquals("SUCCESS", first.status)
        val countAfterFirst = backupManager.listLocalBackupFiles().size
        assertEquals(1, countAfterFirst)

        // Second backup with zero database changes must be skipped cleanly (no duplicate file or log)
        val second = backupManager.createLocalBackup(createdBy = "TEST").getOrThrow()
        assertEquals(BackupManager.STATUS_SKIPPED_UNCHANGED, second.status)
        assertEquals(first.fileName, second.fileName)
        assertEquals(1, backupManager.listLocalBackupFiles().size)
        assertEquals(1, db.systemDao().getAllBackupLogsOnce().size)

        // Mutate product quantity, wait >1s for unique timestamp filename, then backup -> creates new file
        val existingProd = db.inventoryDao().getProductById("p-1")!!
        db.inventoryDao().insertProduct(existingProd.copy(quantity = 99.0))
        Thread.sleep(1050)

        val third = backupManager.createLocalBackup(createdBy = "TEST").getOrThrow()
        assertEquals("SUCCESS", third.status)
        assertEquals(2, backupManager.listLocalBackupFiles().size)
        assertEquals(2, db.systemDao().getAllBackupLogsOnce().size)
    }

    @Test
    fun pruneOldBackups_deletesBackupsOlderThanOneMonth_andExcessOldSafetyFiles() = runTest {
        seedSampleData()
        val now = System.currentTimeMillis()
        val fortyDaysAgo = now - (40L * 24L * 60L * 60L * 1000L)
        val fiveDaysAgo = now - (5L * 24L * 60L * 60L * 1000L)

        val dir = backupManager.backupDirectory()
        val oldMonthlyBackup = File(dir, "MAMO_BACKUP_2026-01-01_100000.db.gz").apply {
            writeBytes(ByteArray(256) { 1 })
            setLastModified(fortyDaysAgo)
        }
        val oldMonthlySafety = File(dir, "MAMO_SAFETY_PRE_RESTORE_2026-01-02_100000.db").apply {
            writeBytes(ByteArray(256) { 2 })
            setLastModified(fortyDaysAgo)
        }
        val recentBackup = File(dir, "MAMO_BACKUP_2026-12-05_100000.db.gz").apply {
            writeBytes(ByteArray(256) { 3 })
            setLastModified(fiveDaysAgo)
        }
        // Create 4 recent safety backups; max safety backups kept should trim oldest 1 (keep 3)
        val safetyFiles = (1..4).map { idx ->
            File(dir, "MAMO_SAFETY_PRE_RESTORE_2026-12-0${idx}_100000.db").apply {
                writeBytes(ByteArray(128) { idx.toByte() })
                setLastModified(fiveDaysAgo + (idx * 60_000L))
            }
        }

        db.systemDao().insertBackupLog(
            BackupLogEntity(
                id = "old-log",
                backupType = "LOCAL",
                fileName = oldMonthlyBackup.name,
                filePathOrUri = oldMonthlyBackup.absolutePath,
                sizeBytes = 256L,
                recordCount = 1L,
                integrityPassed = true,
                status = "SUCCESS",
                createdBy = "TEST",
                createdAt = fortyDaysAgo
            )
        )
        db.systemDao().insertBackupLog(
            BackupLogEntity(
                id = "recent-log",
                backupType = "LOCAL",
                fileName = recentBackup.name,
                filePathOrUri = recentBackup.absolutePath,
                sizeBytes = 256L,
                recordCount = 1L,
                integrityPassed = true,
                status = "SUCCESS",
                createdBy = "TEST",
                createdAt = fiveDaysAgo
            )
        )

        val summary = backupManager.pruneOldBackups(nowMs = now)
        assertFalse(oldMonthlyBackup.exists())
        assertFalse(oldMonthlySafety.exists())
        assertTrue(recentBackup.exists())
        assertFalse(safetyFiles.first().exists())
        assertTrue(safetyFiles.drop(1).all { it.exists() })
        assertEquals(3, summary.deletedLocalCount)
        assertEquals(1, summary.deletedLogCount)
        val remainingLogs = db.systemDao().getAllBackupLogsOnce()
        assertEquals(listOf("recent-log"), remainingLogs.map { it.id })
    }

    @Test
    fun wipeAllDataAndDeviceFiles_erasesDatabaseBackupsExportsAndPreferencesWithoutSafetyCopy() = runTest {
        seedSampleData()
        prefsRepo.updateStoreProfile("متجر تجريبي", "فرع 1", "0999", "حلب", "شكراً")
        prefsRepo.setDriveAccountEmail("owner@gmail.com")
        backupManager.createLocalBackup(createdBy = "TEST").getOrThrow()
        assertTrue(backupManager.listLocalBackupFiles().isNotEmpty())

        val exportsFile = File(File(context.cacheDir, "exports").apply { mkdirs() }, "inv.pdf").apply {
            writeBytes(ByteArray(512) { 7 })
        }
        val ocrFile = File(File(context.filesDir, "tesseract").apply { mkdirs() }, "ara.traineddata").apply {
            writeBytes(ByteArray(512) { 8 })
        }

        val summary = backupManager.wipeAllDataAndDeviceFiles().getOrThrow()
        assertTrue(summary.deletedFilesCount >= 3)
        assertEquals(0L, db.systemDao().countProducts())
        assertEquals(0, db.userDao().countAdmins())
        assertTrue(backupManager.listLocalBackupFiles().isEmpty())
        assertFalse(exportsFile.exists())
        assertFalse(ocrFile.exists())

        val clearedPrefs = prefsRepo.preferences.first()
        assertEquals("", clearedPrefs.driveAccountEmail)
        assertEquals("", clearedPrefs.lastLocalBackupSignature)
        assertEquals("متجر خردوات المامو", clearedPrefs.storeName)
    }

    @Test
    fun backupAndRestoreScreen_triggersPruneAndFullDeviceWipeDoubleConfirmation() {
        var pruneClicked = false
        var fullDeviceWipeClicked = false

        composeRule.setContent {
            MamoAccountingTheme {
                BackupAndRestoreScreen(
                    dashboardState = DashboardUiState(isLoading = false),
                    prefs = AppPreferences(),
                    firebaseUser = null,
                    isBusy = false,
                    backupManager = backupManager,
                    pendingDriveConsent = null,
                    onBack = {},
                    onOpenRestoreScreen = {},
                    onRefreshHealth = {},
                    onLinkGoogle = {},
                    onSetSafFolder = {},
                    onTestSafFolder = {},
                    onRunLocalBackup = {},
                    onDeleteLocalEntry = {},
                    onUpdateAutoBackupConfig = { _, _, _, _, _, _ -> },
                    onToggleFirebaseCloud = {},
                    onDeleteLocalStoreDatabase = {},
                    onDeleteFirebaseCloudData = {},
                    onDriveAction = { _, _ -> },
                    onDriveConsentResult = { _, _ -> },
                    onPruneOldBackups = { pruneClicked = true },
                    onWipeAllDeviceFiles = { fullDeviceWipeClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup_settings_list")
            .performScrollToNode(hasTestTag("prune_old_backups_btn"))
        composeRule.onNodeWithTag("prune_old_backups_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(pruneClicked)

        composeRule.onNodeWithTag("backup_settings_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("wipe_all_device_files_btn")))
        composeRule.onNodeWithTag("wipe_all_device_files_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wipe_all_files_step1_dialog").assertExists()
        assertFalse(fullDeviceWipeClicked)
        composeRule.onNodeWithTag("wipe_all_files_step1_next").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wipe_all_files_step2_dialog").assertExists()
        composeRule.onNodeWithTag("wipe_all_files_step2_confirm").performClick()
        composeRule.waitForIdle()
        assertTrue(fullDeviceWipeClicked)
    }
}

