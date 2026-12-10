package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.SpreadsheetEngine
import com.example.data.backup.BackupManager
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.model.AnalyzedImportRow
import com.example.domain.model.BulkImportExecutionReport
import com.example.domain.model.BulkImportField
import com.example.domain.model.BulkImportMode
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DuplicateHandlingAction
import com.example.domain.model.DuplicateMatchReason
import com.example.domain.model.ImportRowStatus
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.RawSpreadsheetTable
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.SupportedProductUnits
import com.example.ui.screens.RestoreAndImportScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BulkImportUiState
import com.example.ui.viewmodel.DashboardUiState
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BulkImportAndSafRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao()
        )
        invRepo = InventoryRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao()
        )
        txRepo = TransactionRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            invoiceDao = db.invoiceDao(),
            partyDao = db.partyDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            comprehensiveDao = db.comprehensiveAccountingDao()
        )
        prefsRepo = PreferencesRepository(context)
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo)
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun `official XLSX and CSV templates contain all 12 required headers and parse cleanly`() {
        val xlsxOut = ByteArrayOutputStream()
        SpreadsheetEngine.writeOfficialTemplateXlsx(xlsxOut)
        val xlsxTable = SpreadsheetEngine.readXlsx(ByteArrayInputStream(xlsxOut.toByteArray()), "template.xlsx")
        assertEquals("XLSX", xlsxTable.format)
        assertEquals(SpreadsheetEngine.OFFICIAL_HEADERS, xlsxTable.headers)
        assertEquals(4, xlsxTable.rows.size)

        val csvOut = ByteArrayOutputStream()
        SpreadsheetEngine.writeOfficialTemplateCsv(csvOut)
        val csvTable = SpreadsheetEngine.readCsv(ByteArrayInputStream(csvOut.toByteArray()), "template.csv")
        assertEquals("CSV", csvTable.format)
        assertEquals(SpreadsheetEngine.OFFICIAL_HEADERS, csvTable.headers)
        assertEquals(4, csvTable.rows.size)

        val mapping = SpreadsheetEngine.autoDetectColumnMapping(xlsxTable.headers)
        assertEquals(0, mapping[BulkImportField.SKU])
        assertEquals(1, mapping[BulkImportField.NAME])
        assertEquals(11, mapping[BulkImportField.NOTES])
    }

    @Test
    fun `bulk import handles 1000 XLSX items with auto suppliers categories units and safety backup`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()

        val catCodes = listOf("ELE", "SAN", "BLD", "GEN")
        val rows = (1..1000).map { i ->
            listOf(
                "XLSX-$i",
                "صنف خردوات إكسل رقم $i",
                catCodes[i % catCodes.size],
                SupportedProductUnits.ALL[i % SupportedProductUnits.ALL.size],
                "${(i % 40) + 1}",
                "5.0",
                "8.5",
                "7.0",
                "3",
                "6299000${i.toString().padStart(5, '0')}",
                "مورد رقم ${(i % 15) + 1}",
                "ملاحظة $i"
            )
        }
        val xlsxBytes = ByteArrayOutputStream().also { out ->
            SpreadsheetEngine.writeXlsx(out, "الاصناف", SpreadsheetEngine.OFFICIAL_HEADERS, rows)
        }.toByteArray()

        val parsed = SpreadsheetEngine.readXlsx(ByteArrayInputStream(xlsxBytes), "bulk_1000.xlsx")
        assertEquals(1000, parsed.rows.size)
        val mapping = SpreadsheetEngine.autoDetectColumnMapping(parsed.headers)
        val analyzed = invRepo.analyzeBulkImportTable(parsed, mapping, CurrencyCode.USD)
        assertEquals(1000, analyzed.count { it.status == ImportRowStatus.VALID })

        val report = invRepo.executeBulkImport(
            analyzedRows = analyzed,
            importMode = BulkImportMode.ADD_NEW,
            defaultDuplicateAction = DuplicateHandlingAction.SKIP,
            approveQuantityUpdateOnPriceUpdate = false,
            defaultCurrency = CurrencyCode.USD,
            userId = admin.id,
            userName = admin.name,
            preImportSafetyBackup = {
                backupManager.createLocalBackup("PRE_IMPORT", admin.name)
            }
        ).getOrThrow()

        assertEquals(1000, report.addedCount)
        assertEquals(0, report.failedCount)
        assertEquals(15, report.autoCreatedSuppliersCount)
        assertTrue(report.safetyBackupName.startsWith("MAMO_BACKUP_"))

        val storedProducts = db.inventoryDao().getProductsOnce()
        assertEquals(1000, storedProducts.size)
        val storedSuppliers = db.partyDao().getSuppliersOnce()
        assertEquals(15, storedSuppliers.size)
    }

    @Test
    fun `bulk import handles 5000 CSV items cleanly inside SQLite transaction`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()

        val catInputs = listOf("كهربائية", "صحية", "بناء", "عامة")
        val rows = (1..5000).map { i ->
            listOf(
                "CSV-$i",
                "مادة مخزن رقم $i",
                catInputs[i % catInputs.size],
                SupportedProductUnits.ALL[i % SupportedProductUnits.ALL.size],
                "12",
                "2.50",
                "4.00",
                "3.25",
                "2",
                "880000${i.toString().padStart(6, '0')}",
                "شركة التوريد ${(i % 20) + 1}",
                ""
            )
        }
        val csvBytes = ByteArrayOutputStream().also { out ->
            SpreadsheetEngine.writeCsv(out, SpreadsheetEngine.OFFICIAL_HEADERS, rows)
        }.toByteArray()

        val parsed = SpreadsheetEngine.readCsv(ByteArrayInputStream(csvBytes), "bulk_5000.csv")
        assertEquals(5000, parsed.rows.size)
        val mapping = SpreadsheetEngine.autoDetectColumnMapping(parsed.headers)
        val analyzed = invRepo.analyzeBulkImportTable(parsed, mapping, CurrencyCode.USD)
        assertEquals(5000, analyzed.count { it.status == ImportRowStatus.VALID })

        val report = invRepo.executeBulkImport(
            analyzedRows = analyzed,
            importMode = BulkImportMode.ADD_NEW,
            defaultDuplicateAction = DuplicateHandlingAction.SKIP,
            approveQuantityUpdateOnPriceUpdate = false,
            defaultCurrency = CurrencyCode.USD,
            userId = admin.id,
            userName = admin.name,
            preImportSafetyBackup = {
                backupManager.createLocalBackup("PRE_IMPORT", admin.name)
            }
        ).getOrThrow()

        assertEquals(5000, report.addedCount)
        assertEquals(5000, db.inventoryDao().getProductsOnce().size)
    }

    @Test
    fun `duplicate detection guards against minor Arabic spelling differences and protects quantities on price update`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val categories = db.inventoryDao().getCategoriesOnce()
        val catId = categories.first().id

        val p1 = ProductEntity(
            name = "مفك براغي كهربائي",
            sku = "SKU-1",
            barcode = "111111",
            categoryId = catId,
            purchasePrice = 5.0,
            wholesalePrice = 7.0,
            retailPrice = 9.0,
            quantity = 40.0,
            createdBy = admin.id
        )
        val p2 = ProductEntity(
            name = "مفتاح إنكليزي 12 إنش",
            sku = "SKU-2",
            barcode = "222222",
            categoryId = catId,
            purchasePrice = 4.0,
            wholesalePrice = 6.0,
            retailPrice = 8.0,
            quantity = 25.0,
            createdBy = admin.id
        )
        val p3 = ProductEntity(
            name = "قاطع كهربائي 32 أمبير",
            sku = "SKU-3",
            barcode = "333333",
            categoryId = catId,
            purchasePrice = 3.0,
            wholesalePrice = 4.5,
            retailPrice = 6.0,
            quantity = 10.0,
            createdBy = admin.id
        )
        db.inventoryDao().insertProducts(listOf(p1, p2, p3))

        val table = RawSpreadsheetTable(
            fileName = "dup_test.csv",
            format = "CSV",
            headers = SpreadsheetEngine.OFFICIAL_HEADERS,
            rows = listOf(
                listOf("", "مفكّ براغى كهربائى", "ELE", "قطعة", "99", "6.0", "11.0", "8.5", "5", "", "", ""),
                listOf("SKU-2", "مفتاح إنكليزي 12 إنش", "GEN", "قطعة", "100", "5.0", "10.0", "7.5", "5", "", "", ""),
                listOf("NEW-SKU-IGNORED", "قاطع كهربائي 32 أمبير", "ELE", "قطعة", "77", "4.0", "9.5", "6.5", "5", "333333", "", "")
            )
        )
        val mapping = SpreadsheetEngine.autoDetectColumnMapping(table.headers)
        val analyzed = invRepo.analyzeBulkImportTable(table, mapping, CurrencyCode.USD)

        assertEquals(ImportRowStatus.DUPLICATE, analyzed[0].status)
        assertEquals(DuplicateMatchReason.SIMILAR_ARABIC_NAME, analyzed[0].duplicateReason)
        assertEquals(ImportRowStatus.DUPLICATE, analyzed[1].status)
        assertEquals(DuplicateMatchReason.SKU, analyzed[1].duplicateReason)
        assertEquals(ImportRowStatus.DUPLICATE, analyzed[2].status)
        assertEquals(DuplicateMatchReason.BARCODE, analyzed[2].duplicateReason)

        val customized = listOf(
            analyzed[0].copy(duplicateActionOverride = DuplicateHandlingAction.SKIP),
            analyzed[1].copy(duplicateActionOverride = DuplicateHandlingAction.UPDATE),
            analyzed[2].copy(duplicateActionOverride = DuplicateHandlingAction.MERGE)
        )

        val report = invRepo.executeBulkImport(
            analyzedRows = customized,
            importMode = BulkImportMode.ADD_NEW,
            defaultDuplicateAction = DuplicateHandlingAction.SKIP,
            approveQuantityUpdateOnPriceUpdate = false,
            defaultCurrency = CurrencyCode.USD,
            userId = admin.id,
            userName = admin.name,
            preImportSafetyBackup = { backupManager.createLocalBackup("PRE_IMPORT", admin.name) }
        ).getOrThrow()

        assertEquals(0, report.addedCount)
        assertEquals(2, report.updatedCount)
        assertEquals(1, report.skippedCount)

        val afterP1 = db.inventoryDao().getProductById(p1.id)!!
        assertEquals(40.0, afterP1.quantity, 0.01)
        assertEquals(9.0, afterP1.retailPrice, 0.01)

        val afterP2 = db.inventoryDao().getProductById(p2.id)!!
        assertEquals(10.0, afterP2.retailPrice, 0.01)
        assertEquals(25.0, afterP2.quantity, 0.01)

        val afterP3 = db.inventoryDao().getProductById(p3.id)!!
        assertEquals(9.5, afterP3.retailPrice, 0.01)
        assertEquals(77.0, afterP3.quantity, 0.01)
    }

    @Test
    fun `full replace archives old products safely without breaking past invoice foreign keys`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id
        val oldProd = ProductEntity(
            name = "مادة قديمة مباعة",
            sku = "OLD-1",
            categoryId = catId,
            purchasePrice = 10.0,
            wholesalePrice = 12.0,
            retailPrice = 15.0,
            quantity = 10.0,
            createdBy = admin.id
        )
        db.inventoryDao().insertProduct(oldProd)

        val (inv, _) = txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = oldProd.id,
                    productName = oldProd.name,
                    sku = oldProd.sku,
                    unitName = "قطعة",
                    quantity = 2.0,
                    availableQuantity = 10.0,
                    unitPrice = 15.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 10.0,
                    costPriceOriginal = 10.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = null,
            customerName = "عميل نقدي",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 30.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val replacementTable = RawSpreadsheetTable(
            fileName = "replace.csv",
            format = "CSV",
            headers = SpreadsheetEngine.OFFICIAL_HEADERS,
            rows = listOf(
                listOf("NEW-1", "صنف بديل جديد", "BLD", "كرتون", "15", "20.0", "28.0", "24.0", "3", "", "مورد جديد", "")
            )
        )
        val analyzed = invRepo.analyzeBulkImportTable(
            replacementTable,
            SpreadsheetEngine.autoDetectColumnMapping(replacementTable.headers),
            CurrencyCode.USD
        )

        val report = invRepo.executeBulkImport(
            analyzedRows = analyzed,
            importMode = BulkImportMode.FULL_REPLACE,
            defaultDuplicateAction = DuplicateHandlingAction.SKIP,
            approveQuantityUpdateOnPriceUpdate = false,
            defaultCurrency = CurrencyCode.USD,
            userId = admin.id,
            userName = admin.name,
            preImportSafetyBackup = { backupManager.createLocalBackup("PRE_IMPORT", admin.name) }
        ).getOrThrow()

        assertEquals(1, report.archivedOldCount)
        assertEquals(1, report.addedCount)
        val activeProducts = db.inventoryDao().getProductsOnce()
        assertEquals(1, activeProducts.size)
        assertEquals("NEW-1", activeProducts.first().sku)

        assertNotNull(db.invoiceDao().getSalesInvoiceById(inv.id))
        assertEquals(1, db.invoiceDao().getSalesInvoiceItems(inv.id).size)
    }

    @Test
    fun `bulk import rolls back safely when pre-import safety backup fails`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val table = RawSpreadsheetTable(
            fileName = "rollback.csv",
            format = "CSV",
            headers = SpreadsheetEngine.OFFICIAL_HEADERS,
            rows = listOf(
                listOf("RB-1", "صنف لن يحفظ عند الفشل", "GEN", "قطعة", "5", "2.0", "3.0", "2.5", "1", "", "", "")
            )
        )
        val analyzed = invRepo.analyzeBulkImportTable(
            table,
            SpreadsheetEngine.autoDetectColumnMapping(table.headers),
            CurrencyCode.USD
        )

        val failedRes = invRepo.executeBulkImport(
            analyzedRows = analyzed,
            importMode = BulkImportMode.ADD_NEW,
            defaultDuplicateAction = DuplicateHandlingAction.SKIP,
            approveQuantityUpdateOnPriceUpdate = false,
            defaultCurrency = CurrencyCode.USD,
            userId = admin.id,
            userName = admin.name,
            preImportSafetyBackup = { Result.failure(IllegalStateException("فشل أخذ نسخة الأمان")) }
        )

        assertTrue(failedRes.isFailure)
        assertEquals(0, db.inventoryDao().getProductsOnce().size)
    }

    @Test
    fun `errors report exports XLSX and CSV cleanly and SAF SQLite export produces integrity-verified db file`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val table = RawSpreadsheetTable(
            fileName = "errors.csv",
            format = "CSV",
            headers = SpreadsheetEngine.OFFICIAL_HEADERS,
            rows = listOf(
                listOf("BAD-1", "", "UNKNOWN_CAT", "وحدة_خاطئة", "-5", "abc", "10", "8", "2", "", "", "")
            )
        )
        val analyzed = invRepo.analyzeBulkImportTable(
            table,
            SpreadsheetEngine.autoDetectColumnMapping(table.headers),
            CurrencyCode.USD
        )
        assertEquals(1, analyzed.count { it.status == ImportRowStatus.ERROR })
        assertTrue(analyzed.first().errorReasons.size >= 4)

        val errXlsx = ByteArrayOutputStream()
        SpreadsheetEngine.writeErrorsReportXlsx(errXlsx, analyzed)
        val readBackErr = SpreadsheetEngine.readXlsx(ByteArrayInputStream(errXlsx.toByteArray()), "errors.xlsx")
        assertTrue(readBackErr.headers.contains("سبب الخطأ"))
        assertEquals(1, readBackErr.rows.size)
        assertTrue(readBackErr.rows.first().last().contains("اسم الصنف مطلوب"))

        val errCsv = ByteArrayOutputStream()
        SpreadsheetEngine.writeErrorsReportCsv(errCsv, analyzed)
        val readBackCsv = SpreadsheetEngine.readCsv(ByteArrayInputStream(errCsv.toByteArray()), "errors.csv")
        assertTrue(readBackCsv.headers.contains("سبب الخطأ"))
        assertEquals(1, readBackCsv.rows.size)

        val exportFile = File(context.cacheDir, "saf_test_export.db")
        if (exportFile.exists()) exportFile.delete()
        val safUri = Uri.fromFile(exportFile)
        val inspection = backupManager.exportRoomDatabaseToSafFile(safUri, admin.name).getOrThrow()
        assertTrue(inspection.integrityOk)
        assertTrue(inspection.schemaCompatible)
        assertTrue(exportFile.exists() && exportFile.length() > 0L)
        exportFile.delete()
    }

    @Test
    fun `bulk import screen displays preview counts full replace confirmation and post-import report`() {
        val sampleRows = listOf(
            AnalyzedImportRow(
                rowNumber = 2,
                rawCells = emptyList(),
                sku = "ELE-1",
                name = "مفتاح كهربائي",
                categoryInput = "ELE",
                categoryCode = "ELE",
                categoryNameDisplay = "ELE - كهربائية",
                unit = "قطعة",
                quantity = 10.0,
                purchasePrice = 2.0,
                retailPrice = 3.5,
                wholesalePrice = 2.8,
                minAlertQuantity = 2.0,
                barcode = null,
                supplierName = "مورد النور",
                notes = null,
                rowCurrency = CurrencyCode.USD,
                status = ImportRowStatus.VALID
            ),
            AnalyzedImportRow(
                rowNumber = 3,
                rawCells = emptyList(),
                sku = "ELE-2",
                name = "سلك نحاس",
                categoryInput = "ELE",
                categoryCode = "ELE",
                categoryNameDisplay = "ELE - كهربائية",
                unit = "متر",
                quantity = 50.0,
                purchasePrice = 1.0,
                retailPrice = 2.0,
                wholesalePrice = 1.5,
                minAlertQuantity = 5.0,
                barcode = "999",
                supplierName = null,
                notes = null,
                rowCurrency = CurrencyCode.USD,
                status = ImportRowStatus.DUPLICATE,
                duplicateReason = DuplicateMatchReason.BARCODE,
                matchedProductName = "سلك نحاس 2مم"
            ),
            AnalyzedImportRow(
                rowNumber = 4,
                rawCells = emptyList(),
                sku = "BAD-3",
                name = "",
                categoryInput = "XXX",
                categoryCode = "GEN",
                categoryNameDisplay = "XXX",
                unit = "وحدة",
                quantity = 0.0,
                purchasePrice = 0.0,
                retailPrice = 0.0,
                wholesalePrice = 0.0,
                minAlertQuantity = 5.0,
                barcode = null,
                supplierName = null,
                notes = null,
                rowCurrency = CurrencyCode.USD,
                status = ImportRowStatus.ERROR,
                errorReasons = listOf("اسم الصنف مطلوب")
            )
        )

        var selectedMode = BulkImportMode.FULL_REPLACE
        var executeCalled = false

        val state = BulkImportUiState(
            rawTable = RawSpreadsheetTable("items.xlsx", "XLSX", SpreadsheetEngine.OFFICIAL_HEADERS, listOf(emptyList())),
            analyzedRows = sampleRows,
            importMode = selectedMode,
            report = BulkImportExecutionReport(
                totalProcessed = 3,
                addedCount = 1,
                updatedCount = 0,
                skippedCount = 1,
                failedCount = 1,
                archivedOldCount = 2,
                autoCreatedSuppliersCount = 1,
                safetyBackupName = "MAMO_BACKUP_PRE.db",
                safetyBackupPath = "/tmp/MAMO_BACKUP_PRE.db",
                failedRows = listOf(sampleRows[2])
            )
        )

        composeRule.setContent {
            MamoAccountingTheme {
                RestoreAndImportScreen(
                    dashboardState = DashboardUiState(),
                    bulkImportState = state,
                    prefs = AppPreferences(),
                    isRestoreBusy = false,
                    canRestoreDatabase = true,
                    initialTab = 1,
                    onBack = {},
                    onInspectSafUri = {},
                    onInspectEntry = {},
                    onConfirmRestore = {},
                    onClearInspection = {},
                    onPickSpreadsheetUri = {},
                    onExportTemplate = { _, _ -> },
                    onExportErrors = { _, _ -> },
                    onUpdateColumnMapping = { _, _ -> },
                    onSelectImportMode = { selectedMode = it },
                    onSelectDefaultDuplicateAction = {},
                    onSetRowDuplicateAction = { _, _ -> },
                    onToggleApproveQtyUpdate = {},
                    onSelectDefaultCurrency = {},
                    onSelectFilter = {},
                    onExecuteImport = { executeCalled = true },
                    onResetBulkImport = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bulk_import_report_card").assertExists()
        composeRule.onNodeWithTag("bulk_export_errors_xlsx_btn").assertExists()
        composeRule.onNodeWithTag("bulk_import_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("bulk_stat_valid")))
        composeRule.onNodeWithText("الصحيحة: 1").assertExists()
        composeRule.onNodeWithText("المكررة: 1").assertExists()
        composeRule.onNodeWithText("الخاطئة: 1").assertExists()

        composeRule.onNodeWithTag("bulk_import_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("bulk_execute_import_btn")))
        composeRule.onNodeWithTag("bulk_execute_import_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bulk_full_replace_confirm_dialog").assertExists()
        composeRule.onNodeWithTag("bulk_full_replace_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(executeCalled)
    }
}
