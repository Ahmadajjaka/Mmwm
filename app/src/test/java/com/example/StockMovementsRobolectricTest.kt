package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.CsvExcelHandler
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import com.example.ui.screens.StockMovementsScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.InventoryViewModel
import com.example.ui.viewmodel.StockMovementFilter
import com.example.ui.viewmodel.StockMovementsUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
class StockMovementsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var authRepo: AuthRepository
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var csvHandler: CsvExcelHandler
    private lateinit var pdfGenerator: PdfInvoiceGenerator
    private lateinit var printerManager: EscPosPrinterManager
    private lateinit var viewModel: InventoryViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        NumberFormatter.resetDisplaySymbols()
        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()
        invRepo = InventoryRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            financeDao = db.financeDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        txRepo = TransactionRepository(
            db = db,
            inventoryDao = db.inventoryDao(),
            invoiceDao = db.invoiceDao(),
            partyDao = db.partyDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            comprehensiveDao = db.comprehensiveAccountingDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        )
        prefsRepo = PreferencesRepository(context)
        csvHandler = CsvExcelHandler(context)
        pdfGenerator = PdfInvoiceGenerator(context)
        printerManager = EscPosPrinterManager(context, pdfGenerator)

        runBlocking {
            authRepo.setupSingleAdmin(
                adminName = "أحمد المامو",
                pin = "1234",
                initialExchangeRate = 13500.0,
                biometricEnabled = false,
                firebaseUser = null
            ).getOrThrow()
            db.exchangeRateDao().insertRate(
                ExchangeRateEntity(
                    dateKey = NumberFormatter.todayDateKey(),
                    usdToSypRate = 13500.0,
                    createdBy = authRepo.activeSession.value!!.user.id
                )
            )
            seedMovementsDataset()
        }

        viewModel = InventoryViewModel(
            inventoryRepository = invRepo,
            transactionRepository = txRepo,
            authRepository = authRepo,
            preferencesRepository = prefsRepo,
            csvHandler = csvHandler,
            pdfGenerator = pdfGenerator,
            printerManager = printerManager
        )
    }

    @After
    fun teardown() {
        runCatching { if (db.isOpen) db.close() }
        context.deleteDatabase(MamoDatabase.DB_NAME)
        File(context.cacheDir, "exports").deleteRecursively()
    }

    private suspend fun seedMovementsDataset() {
        val adminId = authRepo.activeSession.value!!.user.id
        db.inventoryDao().insertCategory(CategoryEntity(id = "cat-hw", name = "عدة وأدوات", createdBy = adminId))

        val now = System.currentTimeMillis()
        val fortyDaysAgo = now - 40L * 24L * 60L * 60L * 1000L

        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "p-low",
                name = "مفك عادي",
                sku = "SKU-LOW-1",
                internalCode = "MM-000101",
                barcode = "629000101",
                categoryId = "cat-hw",
                purchasePrice = 2.0,
                wholesalePrice = 3.0,
                retailPrice = 4.0,
                quantity = 2.0,
                minAlertQuantity = 5.0,
                lastSoldAt = now - 3_600_000L,
                createdBy = adminId
            )
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "p-out",
                name = "شريط لحام",
                sku = "SKU-OUT-2",
                internalCode = "MM-000102",
                barcode = "629000102",
                categoryId = "cat-hw",
                purchasePrice = 1.0,
                wholesalePrice = 1.5,
                retailPrice = 2.5,
                quantity = 0.0,
                minAlertQuantity = 5.0,
                lastSoldAt = now - 7_200_000L,
                createdBy = adminId
            )
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "p-stag",
                name = "منشار حديد قديم",
                sku = "SKU-STAG-3",
                internalCode = "MM-000103",
                barcode = "629000103",
                categoryId = "cat-hw",
                purchasePrice = 8.0,
                wholesalePrice = 10.0,
                retailPrice = 12.0,
                quantity = 15.0,
                minAlertQuantity = 3.0,
                lastSoldAt = fortyDaysAgo,
                createdBy = adminId
            )
        )

        db.inventoryDao().insertMovements(
            listOf(
                StockMovementEntity(
                    id = "mov-sale",
                    productId = "p-low",
                    productName = "مفك عادي",
                    movementType = "SALE",
                    quantityDelta = -2.0,
                    quantityBefore = 4.0,
                    quantityAfter = 2.0,
                    unitCostUsd = 2.0,
                    referenceInvoiceId = "INV-1001",
                    note = "بيع نقدي",
                    userId = adminId,
                    userName = "أحمد المامو",
                    createdBy = adminId,
                    createdAt = now - 1000L
                ),
                StockMovementEntity(
                    id = "mov-purchase",
                    productId = "p-out",
                    productName = "شريط لحام",
                    movementType = "PURCHASE",
                    quantityDelta = 10.0,
                    quantityBefore = 0.0,
                    quantityAfter = 10.0,
                    unitCostUsd = 1.0,
                    referenceInvoiceId = "PUR-2001",
                    note = "توريد جديد",
                    userId = adminId,
                    userName = "أحمد المامو",
                    createdBy = adminId,
                    createdAt = now - 2000L
                ),
                StockMovementEntity(
                    id = "mov-initial",
                    productId = "p-stag",
                    productName = "منشار حديد قديم",
                    movementType = "INITIAL",
                    quantityDelta = 15.0,
                    quantityBefore = 0.0,
                    quantityAfter = 15.0,
                    unitCostUsd = 8.0,
                    note = "رصيد افتتاحي",
                    userId = adminId,
                    userName = "أحمد المامو",
                    createdBy = adminId,
                    createdAt = now - 3000L
                ),
                StockMovementEntity(
                    id = "mov-return",
                    productId = "p-low",
                    productName = "مفك عادي",
                    movementType = "SALE_RETURN",
                    quantityDelta = 1.0,
                    quantityBefore = 3.0,
                    quantityAfter = 4.0,
                    unitCostUsd = 2.0,
                    referenceInvoiceId = "RET-3001",
                    note = "مرتجع زبون",
                    userId = adminId,
                    userName = "أحمد المامو",
                    createdBy = adminId,
                    createdAt = now - 4000L
                )
            )
        )
    }

    private fun waitForUiCondition(timeoutMs: Long = 6000L, condition: () -> Boolean) {
        composeRule.waitUntil(timeoutMillis = timeoutMs) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeByFrame()
            condition()
        }
    }

    @Test
    fun kpiChips_filterChips_searchAndClear_andEmptyStates_workThroughViewModel() {
        composeRule.setContent {
            val state by viewModel.stockMovementsState.collectAsStateWithLifecycle()
            MamoAccountingTheme {
                StockMovementsScreen(
                    uiState = state,
                    prefs = AppPreferences(digitStyle = DigitStyle.ENGLISH),
                    onBack = {},
                    onSearchChange = { viewModel.setMovementSearchQuery(it) },
                    onSelectFilter = { viewModel.setMovementFilter(it) },
                    onOpenInventory = {}
                )
            }
        }

        waitForUiCondition(timeoutMs = 8000L) {
            composeRule.onAllNodesWithTag("stock_movements_low_stock_alert_banner").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movement_item_mov-sale"))
        composeRule.onNodeWithTag("stock_movement_item_mov-sale").assertIsDisplayed()

        // 1) Scroll back to top & click "نافد" KPI chip -> shows out-of-stock item & hides movements stream
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_kpi_out").performClick()
        waitForUiCondition {
            composeRule.onAllNodesWithTag("stock_movement_item_mov-sale").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("out_stock_row_p-out")))
        composeRule.onNodeWithTag("out_stock_row_p-out").assertIsDisplayed()

        // 2) Scroll to top & click "راكد" KPI chip -> shows stagnant product
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_kpi_stagnant").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("stagnant_stock_row_p-stag")))
        composeRule.onNodeWithTag("stagnant_stock_row_p-stag").assertIsDisplayed()

        // 3) Scroll to top & click "منخفض" KPI chip -> shows low/out reorder list
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_kpi_low").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("low_stock_row_p-low")))
        composeRule.onNodeWithTag("low_stock_row_p-low").assertIsDisplayed()

        // 4) Scroll to top & click "جرد وتعديل" filter chip -> includes INITIAL movement
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_movements_filter_row")
            .performScrollToNode(hasTestTag("stock_filter_stocktake"))
        composeRule.onNodeWithTag("stock_filter_stocktake").performClick()
        waitForUiCondition {
            viewModel.stockMovementsState.value.filter == StockMovementFilter.STOCKTAKE &&
                viewModel.stockMovementsState.value.movements.none { it.id == "mov-sale" }
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movement_item_mov-initial"))
        composeRule.onNodeWithTag("stock_movement_item_mov-initial").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_movement_item_mov-sale").assertDoesNotExist()

        // 5) Scroll to top & click "الكل" KPI chip -> shows all movements again
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_kpi_all").performClick()
        waitForUiCondition {
            viewModel.stockMovementsState.value.filter == StockMovementFilter.ALL &&
                viewModel.stockMovementsState.value.movements.size >= 4
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movement_item_mov-sale"))
        composeRule.onNodeWithTag("stock_movement_item_mov-sale").assertIsDisplayed()

        // 6) Search with QR payload prefix -> normalizes to MM-000101 and filters to "مفك عادي"
        viewModel.setMovementSearchQuery(QrCodeGenerator.buildPayload("MM-000101"))
        waitForUiCondition {
            viewModel.stockMovementsState.value.movements.none { it.id == "mov-purchase" }
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movement_item_mov-sale"))
        composeRule.onNodeWithTag("stock_movement_item_mov-sale").assertIsDisplayed()

        // 7) Scroll to top & click Clear button -> restores all movements
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_movements_clear_search_btn").performClick()
        waitForUiCondition {
            viewModel.stockMovementsState.value.searchQuery.isEmpty() &&
                viewModel.stockMovementsState.value.movements.size >= 4
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movement_item_mov-purchase"))
        composeRule.onNodeWithTag("stock_movement_item_mov-purchase").assertIsDisplayed()

        // 8) Search unmatched text -> shows empty state
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_movements_search_input").performTextReplacement("لا_يوجد_صنف_بهذا_الاسم")
        waitForUiCondition {
            viewModel.stockMovementsState.value.movements.isEmpty()
        }
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movements_empty_movements") or hasAnyDescendant(hasTestTag("stock_movements_empty_movements")))
        composeRule.onNodeWithTag("stock_movements_empty_movements").assertIsDisplayed()
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun productAndMovementDialogs_quickStocktakeWithPin_qrPrint_andDeepLinks_work() {
        var openedLowStockInv = false
        var openedProductInv: ProductEntity? = null
        var printedQrItems: List<QrLabelPrintItem>? = null
        var exportedPdfTriggered = false
        var backClicked = false

        composeRule.setContent {
            val state by viewModel.stockMovementsState.collectAsStateWithLifecycle()
            MamoAccountingTheme {
                StockMovementsScreen(
                    uiState = state,
                    prefs = AppPreferences(digitStyle = DigitStyle.ENGLISH),
                    onBack = { backClicked = true },
                    onSearchChange = { viewModel.setMovementSearchQuery(it) },
                    onSelectFilter = { viewModel.setMovementFilter(it) },
                    onOpenInventory = {},
                    onOpenLowStockInInventory = { openedLowStockInv = true },
                    onOpenProductInInventory = { openedProductInv = it },
                    onRecordStocktake = { id, qty, note -> viewModel.recordStocktake(id, qty, note) },
                    onVerifyAdminPin = { pin, action -> authRepo.verifyAdminPin(pin, action).getOrDefault(false) },
                    onPrintQrLabelsPdf = { printedQrItems = it },
                    onExportMovementsCsv = { uri, rows -> viewModel.exportStockMovementsCsv(uri, rows) },
                    onExportMovementsPdf = { rows, label ->
                        exportedPdfTriggered = true
                        viewModel.generateStockMovementsPdf(rows, label)
                    }
                )
            }
        }

        waitForUiCondition(timeoutMs = 8000L) {
            composeRule.onAllNodesWithTag("stock_movements_low_stock_alert_banner").fetchSemanticsNodes().isNotEmpty()
        }

        // 1) Click "عرض في المخزون" -> triggers low-stock deep link
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movements_view_all_inventory_btn") or hasAnyDescendant(hasTestTag("stock_movements_view_all_inventory_btn")))
        composeRule.onNodeWithTag("stock_movements_view_all_inventory_btn").performClick()
        assertTrue(openedLowStockInv)

        // 2) Click low-stock row -> opens Product Action dialog -> open QR Label Print -> PDF
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("low_stock_row_p-low") or hasAnyDescendant(hasTestTag("low_stock_row_p-low")))
        composeRule.onNodeWithTag("low_stock_row_p-low").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_product_action_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("product_action_print_qr_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("qr_print_a4_pdf_btn").performClick()
        assertEquals(listOf("MM-000101"), printedQrItems?.map { it.internalCode })

        // 3) Quick Stocktake picker -> select p-stag -> increment qty -> verify Admin PIN -> updates Room DB
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movements_quick_stocktake_btn") or hasAnyDescendant(hasTestTag("stock_movements_quick_stocktake_btn")))
        composeRule.onNodeWithTag("stock_movements_quick_stocktake_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_stocktake_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_stocktake_product_p-stag").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_movements_stocktake_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("stocktake_inc_btn").performClick() // 15 -> 16
        composeRule.onNodeWithTag("stocktake_note_input").performTextInput("جرد فعلي")
        composeRule.onNodeWithTag("stocktake_confirm_btn").performClick()
        composeRule.waitForIdle()

        // Admin PIN gate appears because quantity changed
        composeRule.onNodeWithTag("admin_pin_gate_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_pin_gate_input").performTextInput("1234")
        composeRule.onNodeWithTag("admin_pin_gate_confirm_btn").performClick()

        waitForUiCondition(timeoutMs = 8000L) {
            runBlocking { db.inventoryDao().getProductById("p-stag")?.quantity == 16.0 }
        }
        val updatedProduct = runBlocking { db.inventoryDao().getProductById("p-stag")!! }
        assertEquals(16.0, updatedProduct.quantity, 0.001)
        val movementsAfter = db.inventoryDao().observeMovementsForProduct("p-stag")
        val latestMov = runBlocking { movementsAfter.first() }.first()
        assertEquals("STOCKTAKE_ADJUST", latestMov.movementType)
        assertEquals(1.0, latestMov.quantityDelta, 0.001)

        // 4) Export PDF button triggers PDF generation
        composeRule.onNodeWithTag("stock_movements_lazy_column").performScrollToIndex(0)
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movements_export_pdf_btn") or hasAnyDescendant(hasTestTag("stock_movements_export_pdf_btn")))
        composeRule.onNodeWithTag("stock_movements_export_pdf_btn").performClick()
        assertTrue(exportedPdfTriggered)

        // 5) Click a movement card -> opens Movement Details Dialog -> Open in Inventory deep-link
        composeRule.onNodeWithTag("stock_movements_lazy_column")
            .performScrollToNode(hasTestTag("stock_movement_item_mov-sale") or hasAnyDescendant(hasTestTag("stock_movement_item_mov-sale")))
        composeRule.onNodeWithTag("stock_movement_item_mov-sale").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_movement_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("movement_detail_open_inventory_btn").performScrollTo().performClick()
        assertEquals("p-low", openedProductInv?.id)

        // 6) Back button works cleanly
        composeRule.onNodeWithTag("stock_movements_back_btn").performClick()
        assertTrue(backClicked)
    }

    @Test
    @Config(shadows = [ShadowPdfDocumentCompat::class])
    fun exportStockMovementsCsvAndPdf_writeValidFiles() = runTest {
        val movements = db.inventoryDao().getAllMovementsOnce()
        val csvFile = File(context.cacheDir, "test_movements.csv")
        csvHandler.exportStockMovementsCsv(Uri.fromFile(csvFile), movements).getOrThrow()
        val csvContent = csvFile.readText(Charsets.UTF_8)
        assertTrue(csvContent.contains("التاريخ والوقت,الصنف,نوع الحركة"))
        assertTrue(csvContent.contains("مفك عادي"))
        csvFile.delete()

        val pdfFile = pdfGenerator.generateStockMovementsPdf(
            movements = movements,
            filterLabel = StockMovementFilter.ALL.labelAr,
            prefs = AppPreferences(digitStyle = DigitStyle.ENGLISH)
        )
        assertTrue(pdfFile.exists() && pdfFile.length() > 500L)
    }
}
