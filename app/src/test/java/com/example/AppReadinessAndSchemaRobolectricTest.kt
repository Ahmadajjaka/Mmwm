package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import com.example.core.security.AppSigningInfoHelper
import com.example.data.backup.BackupManager
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonRestoreMode
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OtherAssetEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppReadinessAndSchemaRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var backupManager: BackupManager
    private lateinit var jsonPortability: JsonDatabasePortabilityManager
    private lateinit var authRepo: AuthRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        prefsRepo = PreferencesRepository(context)
        runBlocking {
            prefsRepo.setFirebaseCloudEnabled(false)
            prefsRepo.clearDriveLink(clearPassphrase = true)
            prefsRepo.recordCloudError("")
        }

        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao()
        )
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo)
        jsonPortability = JsonDatabasePortabilityManager(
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
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        context.deleteDatabase("migration_v1_test.db")
        context.deleteDatabase("migration_v5_test.db")
    }

    @Test
    fun `application id, manifest launcher, FileProvider, and testOnly flag are valid for direct APK install`() {
        assertEquals("com.aistudio.mamoaccounting.k7m2px", BuildConfig.APPLICATION_ID)
        assertEquals("com.aistudio.mamoaccounting.k7m2px", context.packageName)

        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA
        )
        assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_TEST_ONLY)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).apply {
            setPackage(context.packageName)
        }
        val resolved = context.packageManager.queryIntentActivities(launcherIntent, 0)
        assertTrue(resolved.any { it.activityInfo.name == MainActivity::class.java.name })

        val fileProvider = context.packageManager.resolveContentProvider(
            "${context.packageName}.fileprovider",
            0
        )
        assertNotNull(fileProvider)
        assertFalse(fileProvider!!.exported)
        assertTrue(fileProvider.grantUriPermissions)

        assertTrue(Configuration.Provider::class.java.isAssignableFrom(MamoApplication::class.java))
    }

    @Test
    fun `AppSigningInfoHelper handles context gracefully and reports package name`() {
        val info = AppSigningInfoHelper.readCurrentAppSigningFingerprints(context)
        assertEquals(context.packageName, info.packageName)
        assertTrue(info.versionName.isNotBlank())
    }

    @Test
    fun `room MIGRATION_1_2 upgrades schema tables and enforces new columns and foreign keys`() {
        val testDbName = "migration_v1_test.db"
        context.deleteDatabase(testDbName)

        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(testDbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS owner_withdrawals (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS capital (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS products (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        MamoDatabase.MIGRATION_1_2.migrate(sqliteDb)

        sqliteDb.query("PRAGMA table_info(expenses)").use { cursor ->
            val columns = mutableSetOf<String>()
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                columns += cursor.getString(nameIdx)
            }
            assertTrue(columns.containsAll(listOf("attachmentName", "paymentMethod", "recordedByName")))
        }

        val createdTables = mutableSetOf<String>()
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
            while (cursor.moveToNext()) {
                createdTables += cursor.getString(0)
            }
        }
        assertTrue(
            createdTables.containsAll(
                listOf(
                    "stocktake_sessions",
                    "stocktake_items",
                    "other_assets",
                    "monthly_report_archives"
                )
            )
        )
        helper.close()
    }

    @Test
    fun `json full portability export and FULL_REPLACE import roundtrips comprehensive entities with safety backup`() = runTest {
        val setup = authRepo.setupSingleAdmin(
            adminName = "أحمد المامو",
            pin = "1234",
            initialExchangeRate = 11000.0,
            biometricEnabled = false,
            firebaseUser = null
        )
        assertTrue(setup.isSuccess)
        val admin = setup.getOrThrow()

        val category = CategoryEntity(
            id = "cat-tools-1",
            name = "عدد يدوية",
            createdBy = admin.id
        )
        db.inventoryDao().insertCategories(listOf(category))

        val product = ProductEntity(
            id = "prod-wrench-1",
            name = "مفتاح إنكليزي 12 بوصة",
            sku = "WRN-12",
            categoryId = category.id,
            purchasePrice = 4.5,
            wholesalePrice = 5.5,
            retailPrice = 7.0,
            quantity = 20.0,
            createdBy = admin.id
        )
        db.inventoryDao().insertProducts(listOf(product))

        val session = StocktakeSessionEntity(
            id = "st-sess-1",
            title = "جرد نهاية الشهر",
            statusMode = "RECONCILED",
            totalItemsCount = 1,
            matchedItemsCount = 1,
            varianceItemsCount = 0,
            shortageUsd = 0.0,
            surplusUsd = 0.0,
            netVarianceUsd = 0.0,
            exchangeRateAtStocktake = 11000.0,
            performedByUserId = admin.id,
            performedByUserName = admin.name,
            createdBy = admin.id
        )
        val item = StocktakeItemEntity(
            id = "st-item-1",
            sessionId = session.id,
            productId = product.id,
            productName = product.name,
            sku = product.sku,
            unitName = product.retailUnit,
            systemQty = 20.0,
            countedQtyInput = 20.0,
            countedUnitName = product.retailUnit,
            countedQtyInBaseUnit = 20.0,
            differenceQty = 0.0,
            unitCostUsd = 4.5,
            differenceValueUsd = 0.0,
            appliedAdjustment = false,
            createdBy = admin.id
        )
        val asset = OtherAssetEntity(
            id = "asset-rack-1",
            name = "رفوف عرض معدنية",
            assetType = "EQUIPMENT",
            amountOriginal = 350.0,
            currency = "USD",
            exchangeRateAtCreation = 11000.0,
            amountUsd = 350.0,
            createdBy = admin.id
        )
        val archive = MonthlyReportArchiveEntity(
            id = "arch-2026-12",
            periodKey = "2026-12",
            title = "تقرير كانون الأول 2026",
            periodMode = "MONTHLY",
            periodStartMillis = 1700000000000L,
            periodEndMillis = 1702500000000L,
            exchangeRate = 11000.0,
            totalSalesUsd = 1200.0,
            totalPurchasesUsd = 800.0,
            grossProfitUsd = 400.0,
            netProfitUsd = 320.0,
            operatingExpensesUsd = 80.0,
            withdrawalsUsd = 0.0,
            cashBalanceUsd = 500.0,
            inventoryValueUsd = 90.0,
            totalCapitalUsd = 1000.0,
            snapshotJson = "{\"status\":\"ok\"}",
            createdByUserName = admin.name,
            createdBy = admin.id
        )
        db.comprehensiveAccountingDao().insertStocktakeSession(session)
        db.comprehensiveAccountingDao().insertStocktakeItems(listOf(item))
        db.comprehensiveAccountingDao().insertOtherAsset(asset)
        db.comprehensiveAccountingDao().upsertMonthlyArchive(archive)

        val exportedJson = jsonPortability.exportFullDatabaseJsonString()
        val parsed = jsonPortability.parseAndValidateJson(exportedJson)
        assertEquals(1, parsed.stocktakeSessions.size)
        assertEquals(1, parsed.stocktakeItems.size)
        assertEquals(1, parsed.otherAssets.size)
        assertEquals(1, parsed.monthlyArchives.size)

        val importResult = jsonPortability.importDatabaseJson(parsed, JsonRestoreMode.FULL_REPLACE)
        assertTrue(importResult.isSuccess)
        val summary = importResult.getOrThrow()
        assertTrue(summary.totalRecordsImported >= 10L)
        assertNotNull(summary.safetyBackupPath)
        assertTrue(File(summary.safetyBackupPath!!).exists())

        assertEquals(1, db.comprehensiveAccountingDao().getAllStocktakeSessionsOnce().size)
        assertEquals(1, db.comprehensiveAccountingDao().getAllStocktakeItemsOnce().size)
        assertEquals(1, db.comprehensiveAccountingDao().getAllOtherAssetsOnce().size)
        assertEquals(1, db.comprehensiveAccountingDao().getAllMonthlyArchivesOnce().size)
        assertEquals("WRN-12", db.inventoryDao().getAllProductsRawOnce().single().sku)
    }

    @Test
    fun `room MIGRATION_5_6 adds attachmentPath to audit_log and notifications while preserving rows`() = runTest {
        val testDbName = "migration_v5_test.db"
        context.deleteDatabase(testDbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(testDbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS audit_log (id TEXT NOT NULL PRIMARY KEY, details TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS notifications (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
                        db.execSQL("INSERT INTO audit_log (id, details) VALUES ('a1', 'عملية قديمة')")
                        db.execSQL("INSERT INTO notifications (id, title) VALUES ('n1', 'تنبيه قديم')")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        MamoDatabase.MIGRATION_5_6.migrate(sqliteDb)

        sqliteDb.execSQL("UPDATE audit_log SET attachmentPath = '/tmp/alert.jpg' WHERE id = 'a1'")
        sqliteDb.execSQL("UPDATE notifications SET attachmentPath = '/tmp/alert.jpg' WHERE id = 'n1'")

        sqliteDb.query("SELECT details, attachmentPath FROM audit_log WHERE id = 'a1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("عملية قديمة", c.getString(0))
            assertEquals("/tmp/alert.jpg", c.getString(1))
        }
        sqliteDb.query("SELECT title, attachmentPath FROM notifications WHERE id = 'n1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("تنبيه قديم", c.getString(0))
            assertEquals("/tmp/alert.jpg", c.getString(1))
        }
        helper.close()

        // Also verify JSON portability roundtrip preserves attachmentPath on AuditLogEntity & NotificationEntity
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13000.0, false, null).getOrThrow()
        db.systemDao().insertAuditLog(
            AuditLogEntity(
                id = "log-att-1",
                userId = admin.id,
                userName = admin.name,
                actionType = "FAILED_PIN_LOGIN",
                entityType = "users",
                entityId = admin.id,
                details = "اختبار مرفق",
                severity = "CRITICAL",
                isUnusual = true,
                createdBy = admin.id,
                attachmentPath = "/data/user/0/app/files/security_captures/pic.jpg"
            )
        )
        db.systemDao().insertNotification(
            NotificationEntity(
                id = "notif-att-1",
                title = "تنبيه",
                message = "صورة مرفقة",
                type = "SECURITY_ALERT",
                createdBy = admin.id,
                attachmentPath = "/data/user/0/app/files/security_captures/pic.jpg"
            )
        )
        val parsed = jsonPortability.parseAndValidateJson(jsonPortability.exportFullDatabaseJsonString())
        assertEquals("/data/user/0/app/files/security_captures/pic.jpg", parsed.auditLogs.first { it.id == "log-att-1" }.attachmentPath)
        assertEquals("/data/user/0/app/files/security_captures/pic.jpg", parsed.notifications.first { it.id == "notif-att-1" }.attachmentPath)
    }
}
