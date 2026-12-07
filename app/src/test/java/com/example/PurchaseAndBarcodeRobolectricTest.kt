package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.notifications.LocalAlertNotifier
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.NewPurchaseProductSpec
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.model.ComprehensiveChartBundle
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.StocktakeDraftRow
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.NewPurchaseInvoiceDialog
import com.example.ui.screens.PosScreen
import com.example.ui.screens.QuickSaleDialog
import com.example.ui.screens.reports.warehouseStocktakeItems
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.InventoryUiState
import com.example.ui.viewmodel.PosUiState
import com.example.ui.viewmodel.StocktakeFilter
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PurchaseAndBarcodeRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository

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
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun `deleteSupplier is blocked when open debt exists and succeeds via soft delete once settled preserving history`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id
        val supplier = txRepo.saveSupplier("مورد النخبة", "099111222", "حلب", admin.id).getOrThrow()

        val prod = ProductEntity(
            name = "مفك كهربائي",
            sku = "EL-10",
            categoryId = catId,
            purchasePrice = 10.0,
            wholesalePrice = 14.0,
            retailPrice = 16.0,
            quantity = 5.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(prod, admin.id, admin.name, isNew = true).getOrThrow()

        // Create credit purchase -> supplier has open debt
        val purchaseRes = txRepo.completePurchase(
            lines = listOf(PurchaseLineInput(productId = prod.id, quantity = 5.0, unitCostOriginal = 10.0, costCurrency = CurrencyCode.USD)),
            supplierId = supplier.id,
            supplierName = supplier.name,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CREDIT,
            paidAmountInDisplayCurrency = 0.0,
            discountInDisplayCurrency = 0.0,
            notes = "شراء آجل",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        // Attempt delete while debt is open -> must fail
        val blockedResult = txRepo.deleteSupplier(supplier.id, admin.id, admin.name)
        assertTrue(blockedResult.isFailure)
        assertTrue(db.partyDao().observeSuppliers().first().any { it.id == supplier.id })

        // Settle the open supplier debt
        val openDebts = db.financeDao().getOpenDebtsForParty(supplier.id)
        assertEquals(1, openDebts.size)
        txRepo.recordDebtPayment(openDebts.first().id, 50.0, CurrencyCode.USD, "سداد كامل", admin.id, admin.name).getOrThrow()

        // Delete now succeeds (soft-delete) and preserves purchase invoice
        val deletedRes = txRepo.deleteSupplier(supplier.id, admin.id, admin.name)
        assertTrue(deletedRes.isSuccess)
        assertTrue(db.partyDao().observeSuppliers().first().none { it.id == supplier.id })
        val persistedInvoices = db.invoiceDao().observePurchaseInvoices().first()
        assertTrue(persistedInvoices.any { it.id == purchaseRes.id })
    }

    @Test
    fun `purchase with missing product creates new category, product, and purchase invoice atomically`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val supplier = txRepo.saveSupplier("مورد المعدات", null, null, admin.id).getOrThrow()

        val newSpec = NewPurchaseProductSpec(
            name = "منشار أركت ليزري",
            barcode = "629888777666",
            categoryId = null,
            newCategoryName = "مناشير حديثة",
            retailUnit = "قطعة",
            retailPrice = 30.0,
            retailCurrency = CurrencyCode.USD,
            wholesalePrice = 26.0,
            wholesaleCurrency = CurrencyCode.USD,
            minAlertQuantity = 4.0
        )

        val invoice = txRepo.completePurchase(
            lines = listOf(
                PurchaseLineInput(
                    productId = "temp-new-id",
                    quantity = 5.0,
                    unitCostOriginal = 20.0,
                    costCurrency = CurrencyCode.USD,
                    newProductSpec = newSpec
                )
            ),
            supplierId = supplier.id,
            supplierName = supplier.name,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 100.0,
            discountInDisplayCurrency = 0.0,
            notes = "أول توريد",
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val categories = db.inventoryDao().getCategoriesOnce()
        val createdCat = categories.firstOrNull { it.name == "مناشير حديثة" }
        assertNotNull(createdCat)

        val createdProd = db.inventoryDao().getProductByBarcode("629888777666")
        assertNotNull(createdProd)
        assertEquals("منشار أركت ليزري", createdProd!!.name)
        assertEquals(createdCat!!.id, createdProd.categoryId)
        assertEquals(5.0, createdProd.quantity, 0.001)
        assertEquals(20.0, createdProd.purchasePrice, 0.001)
        assertEquals(30.0, createdProd.retailPrice, 0.001)
        assertEquals(26.0, createdProd.wholesalePrice, 0.001)
        assertEquals(4.0, createdProd.minAlertQuantity, 0.001)
        assertEquals(100.0, invoice.totalUsd, 0.001)
    }

    @Test
    fun `purchase on existing item merges qty at weighted average cost and applies optional selling price override`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id
        val prod = ProductEntity(
            name = "صاروخ جلخ 9 إنش",
            sku = "GR-9",
            barcode = "629123456789",
            categoryId = catId,
            purchasePrice = 10.0,
            purchaseCurrency = "USD",
            wholesalePrice = 13.0,
            wholesaleCurrency = "USD",
            retailPrice = 15.0,
            retailCurrency = "USD",
            quantity = 10.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(prod, admin.id, admin.name, isNew = true).getOrThrow()

        txRepo.completePurchase(
            lines = listOf(
                PurchaseLineInput(
                    productId = prod.id,
                    quantity = 10.0,
                    unitCostOriginal = 16.0,
                    costCurrency = CurrencyCode.USD,
                    updatedRetailPrice = 21.0,
                    updatedRetailCurrency = CurrencyCode.USD,
                    updatedWholesalePrice = 18.5,
                    updatedWholesaleCurrency = CurrencyCode.USD
                )
            ),
            supplierId = null,
            supplierName = "مورد عام",
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 160.0,
            discountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val updated = db.inventoryDao().getProductById(prod.id)!!
        assertEquals(20.0, updated.quantity, 0.001)
        assertEquals(13.0, updated.purchasePrice, 0.001)
        assertEquals(21.0, updated.retailPrice, 0.001)
        assertEquals(18.5, updated.wholesalePrice, 0.001)
    }

    @Test
    fun `mergeProducts combines quantities at WAC and soft deletes duplicate product`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id
        val primary = ProductEntity(
            name = "مطرقة ثقيلة",
            sku = "HM-1",
            categoryId = catId,
            purchasePrice = 10.0,
            wholesalePrice = 13.0,
            retailPrice = 15.0,
            quantity = 4.0,
            createdBy = admin.id
        )
        val secondary = ProductEntity(
            name = "مطرقة ثقيلة دفعة 2",
            sku = "HM-2",
            categoryId = catId,
            purchasePrice = 20.0,
            wholesalePrice = 23.0,
            retailPrice = 25.0,
            quantity = 6.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(primary, admin.id, admin.name, isNew = true).getOrThrow()
        invRepo.saveProduct(secondary, admin.id, admin.name, isNew = true).getOrThrow()

        val merged = invRepo.mergeProducts(
            primaryProductId = primary.id,
            secondaryProductId = secondary.id,
            updatedRetailPrice = 22.0,
            updatedRetailCurrency = CurrencyCode.USD,
            updatedWholesalePrice = null,
            updatedWholesaleCurrency = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        assertEquals(10.0, merged.quantity, 0.001)
        assertEquals(16.0, merged.purchasePrice, 0.001) // (4*10 + 6*20) / 10 = 16
        assertEquals(22.0, merged.retailPrice, 0.001)
        assertNull(db.inventoryDao().getProductById(secondary.id))
    }

    @Test
    fun `sales UI uses barcode search instead of SKU and displays camera barcode scan button`() {
        val category = CategoryEntity(id = "cat-1", name = "عدد يدوية", createdBy = "admin")
        val sampleProd = ProductEntity(
            id = "prod-1",
            name = "كماشة عزل",
            sku = "SKU-1",
            barcode = "629000999111",
            categoryId = category.id,
            retailPrice = 8.0,
            wholesalePrice = 6.5,
            purchasePrice = 5.0,
            quantity = 12.0,
            createdBy = "admin"
        )
        val posState = PosUiState(
            categories = listOf(category),
            products = listOf(sampleProd),
            filteredProducts = listOf(sampleProd),
            quickSaleTools = listOf(sampleProd),
            inStockTotalCount = 1,
            inStockCategoryCounts = mapOf(category.id to 1)
        )

        composeRule.setContent {
            MamoAccountingTheme {
                QuickSaleDialog(
                    uiState = posState,
                    prefs = AppPreferences(),
                    isSubmitting = false,
                    onDismiss = {},
                    onOpenFullPos = {},
                    onSubmitCartSale = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("quick_sale_product_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_sale_barcode_btn").assertIsDisplayed()
        composeRule.onNodeWithText("بحث بالاسم أو الباركود...").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("بحث بالاسم/SKU...").fetchSemanticsNodes().size)
    }

    @Test
    fun `pos screen shows barcode search placeholder and camera barcode scan button`() {
        val adminUser = UserEntity(id = "u1", name = "أحمد", role = "ADMIN", pinHash = "hash", pinSalt = "salt", permissionsJson = "{}")
        val session = ActiveSession(adminUser, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        val category = CategoryEntity(id = "cat-1", name = "عدد يدوية", createdBy = "u1")
        val sampleProd = ProductEntity(
            id = "prod-1",
            name = "كماشة عزل",
            sku = "SKU-1",
            barcode = "629000999111",
            categoryId = category.id,
            retailPrice = 8.0,
            wholesalePrice = 6.5,
            purchasePrice = 5.0,
            quantity = 12.0,
            createdBy = "u1"
        )

        composeRule.setContent {
            MamoAccountingTheme {
                PosScreen(
                    uiState = PosUiState(
                        categories = listOf(category),
                        filteredProducts = listOf(sampleProd)
                    ),
                    session = session,
                    prefs = AppPreferences(),
                    isSubmitting = false,
                    onSelectCategory = {},
                    onSearchChange = {},
                    onBarcodeScanned = {},
                    onSaleModeChange = {},
                    onDisplayCurrencyChange = {},
                    onAddProduct = {},
                    onUpdateQty = { _, _ -> },
                    onUpdatePriceAndDiscount = { _, _, _ -> },
                    onSelectCustomer = { _, _ -> },
                    onQuickAddCustomer = { _, _ -> },
                    onPaymentMethodChange = {},
                    onPaidAmountChange = {},
                    onDiscountChange = {},
                    onNotesChange = {},
                    onCompleteSale = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("pos_product_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_barcode_btn").assertIsDisplayed()
        composeRule.onNodeWithText("بحث بالاسم أو الباركود...").assertIsDisplayed()
    }

    @Test
    fun `purchase invoice dialog warns on missing product, shows quick supplier buttons, and previews WAC merge`() {
        val category = CategoryEntity(id = "cat-1", name = "عدد كهربائية", createdBy = "u1")
        val existingProd = ProductEntity(
            id = "p-exist",
            name = "دريل بوش",
            sku = "DR-1",
            barcode = "629555111222",
            categoryId = category.id,
            purchasePrice = 50.0,
            wholesalePrice = 62.0,
            retailPrice = 70.0,
            quantity = 4.0,
            createdBy = "u1"
        )
        val supplier = SupplierEntity(id = "sup-1", name = "شركة النور", createdBy = "u1")

        composeRule.setContent {
            MamoAccountingTheme {
                NewPurchaseInvoiceDialog(
                    products = listOf(existingProd),
                    categories = listOf(category),
                    suppliers = listOf(supplier),
                    exchangeRate = 13500.0,
                    onSearchProducts = {},
                    onAddSupplier = { _, _, _, _ -> },
                    onDeleteSupplier = { _, _ -> },
                    onConfirm = { _, _, _, _, _, _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("purchase_add_supplier_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_delete_supplier_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_barcode_scan_btn").assertIsDisplayed()

        // Selecting existing product shows WAC merge preview + manual sell price switch
        composeRule.onNodeWithTag("purchase_picker_product_p-exist").performScrollTo().performClick()
        composeRule.onNodeWithTag("purchase_wac_merge_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_edit_selling_price_switch").performScrollTo().assertIsDisplayed()

        // Typing an unknown product shows missing inventory warning & define button
        composeRule.onNodeWithTag("purchase_product_search_input").performScrollTo().performTextInput("مادة غير موجودة")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("purchase_missing_product_alert").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_define_missing_product_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("purchase_define_missing_product_btn").performClick()
        composeRule.onNodeWithTag("define_product_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("define_product_new_category_chip").assertIsDisplayed()
    }

    @Test
    fun `quickSaleDialog tapping category opens fullscreen category view, adds item, and returns to cart without SKU`() {
        val buildCat = CategoryEntity(id = "cat-build", name = "بناء", createdBy = "admin")
        val cement = ProductEntity(
            id = "p-cement",
            name = "إسمنت أبيض",
            sku = "INTERNAL-CEM-99",
            barcode = "629111222333",
            categoryId = buildCat.id,
            retailPrice = 12.0,
            wholesalePrice = 10.5,
            purchasePrice = 8.0,
            quantity = 30.0,
            createdBy = "admin"
        )
        val posState = PosUiState(
            categories = listOf(buildCat),
            products = listOf(cement),
            filteredProducts = listOf(cement),
            quickSaleTools = listOf(cement),
            inStockTotalCount = 1,
            inStockCategoryCounts = mapOf(buildCat.id to 1)
        )

        composeRule.setContent {
            MamoAccountingTheme {
                QuickSaleDialog(
                    uiState = posState,
                    prefs = AppPreferences(),
                    isSubmitting = false,
                    onDismiss = {},
                    onOpenFullPos = {},
                    onSubmitCartSale = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Tapping category "بناء" opens full-screen category view
        composeRule.onNodeWithTag("quick_sale_category_cat-build").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_sale_category_fullscreen_view").assertIsDisplayed()
        composeRule.onNode(hasText("أصناف تصنيف: بناء", substring = true)).assertIsDisplayed()
        // SKU must never appear in UI
        assertEquals(0, composeRule.onAllNodes(hasText("INTERNAL-CEM-99", substring = true)).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasText("SKU", substring = true)).fetchSemanticsNodes().size)

        // Add product from fullscreen view and return to cart
        composeRule.onNodeWithTag("quick_sale_fs_tool_p-cement").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_sale_return_to_cart_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_sale_category_fullscreen_view").assertDoesNotExist()
        composeRule.onNode(hasText("١. إسمنت أبيض", substring = true) or hasText("1. إسمنت أبيض", substring = true)).assertExists()
    }

    @Test
    fun `posScreen tapping category opens fullscreen category view and returns to cart`() {
        val adminUser = UserEntity(id = "u1", name = "أحمد", role = "ADMIN", pinHash = "hash", pinSalt = "salt", permissionsJson = "{}")
        val session = ActiveSession(adminUser, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        val buildCat = CategoryEntity(id = "cat-build", name = "بناء", createdBy = "u1")
        val brick = ProductEntity(
            id = "p-brick",
            name = "طوب حراري",
            sku = "INTERNAL-BRK-77",
            barcode = "629444555666",
            categoryId = buildCat.id,
            retailPrice = 5.0,
            wholesalePrice = 4.0,
            purchasePrice = 3.0,
            quantity = 100.0,
            createdBy = "u1"
        )
        val addedIds = mutableListOf<String>()

        composeRule.setContent {
            MamoAccountingTheme {
                PosScreen(
                    uiState = PosUiState(
                        categories = listOf(buildCat),
                        filteredProducts = listOf(brick),
                        categoryCounts = mapOf(buildCat.id to 1),
                        filteredProductsTotalCount = 1
                    ),
                    session = session,
                    prefs = AppPreferences(),
                    isSubmitting = false,
                    onSelectCategory = {},
                    onSearchChange = {},
                    onBarcodeScanned = {},
                    onSaleModeChange = {},
                    onDisplayCurrencyChange = {},
                    onAddProduct = { addedIds += it.id },
                    onUpdateQty = { _, _ -> },
                    onUpdatePriceAndDiscount = { _, _, _ -> },
                    onSelectCustomer = { _, _ -> },
                    onQuickAddCustomer = { _, _ -> },
                    onPaymentMethodChange = {},
                    onPaidAmountChange = {},
                    onDiscountChange = {},
                    onNotesChange = {},
                    onCompleteSale = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pos_category_cat-build").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_category_fullscreen_view").assertIsDisplayed()
        composeRule.onNode(hasText("أصناف تصنيف: بناء", substring = true)).assertIsDisplayed()
        composeRule.onNodeWithTag("pos_fs_product_p-brick").performClick()
        assertEquals(listOf("p-brick"), addedIds)

        composeRule.onNodeWithTag("pos_return_to_cart_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_category_fullscreen_view").assertDoesNotExist()
        composeRule.onNodeWithTag("pos_complete_btn").assertIsDisplayed()
    }

    @Test
    fun `inventoryScreen and stocktake section remove visible SKU labels and fields`() {
        val adminUser = UserEntity(id = "u1", name = "أحمد", role = "ADMIN", pinHash = "hash", pinSalt = "salt", permissionsJson = "{}")
        val session = ActiveSession(adminUser, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        val cat = CategoryEntity(id = "cat-1", name = "بناء", createdBy = "u1")
        val prod = ProductEntity(
            id = "p-1",
            name = "حديد تسليح 12 مم",
            sku = "HIDE-SKU-999",
            barcode = "629777888999",
            categoryId = cat.id,
            purchasePrice = 10.0,
            wholesalePrice = 12.0,
            retailPrice = 14.0,
            quantity = 20.0,
            createdBy = "u1"
        )

        composeRule.setContent {
            MamoAccountingTheme {
                InventoryScreen(
                    uiState = InventoryUiState(
                        categories = listOf(cat),
                        products = listOf(prod),
                        filteredProducts = listOf(prod),
                        totalProductsCount = 1,
                        filteredTotalCount = 1
                    ),
                    session = session,
                    prefs = AppPreferences(),
                    repricePreview = emptyList(),
                    onSearchChange = {},
                    onSelectCategory = {},
                    onSelectStatus = {},
                    onSaveProduct = { _, _ -> },
                    onSaveMultiProducts = {},
                    onImportCsv = {},
                    onDeleteProduct = {},
                    onAddCategory = {},
                    onPreviewReprice = { _, _ -> },
                    onApplyReprice = { _, _ -> },
                    onRecordStocktake = { _, _, _ -> },
                    observeMovements = { emptyFlow() }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("بحث بالاسم أو الباركود...").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasText("HIDE-SKU-999", substring = true)).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasText("SKU", substring = true)).fetchSemanticsNodes().size)

        // Opening ProductEditorDialog must NOT show "الكود SKU"
        composeRule.onNodeWithTag("inventory_add_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_barcode_input").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasText("الكود SKU", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun `stocktake section hides SKU while keeping barcode search`() {
        val row = StocktakeDraftRow(
            productId = "p-1",
            sku = "HIDE-STOCK-SKU",
            barcode = "629111000222",
            productName = "رمل مغسول",
            categoryId = "cat-1",
            categoryName = "بناء",
            baseUnit = "متر",
            unitsPerWholesale = 1.0,
            systemQty = 15.0,
            minAlertQuantity = 2.0,
            unitCostUsd = 10.0,
            retailPriceUsd = 15.0,
            lastSoldAt = null,
            countedQtyInputText = "15",
            selectedUnit = "متر",
            countedBaseQty = 15.0,
            differenceQty = 0.0,
            differenceValueUsd = 0.0,
            isLowStock = false,
            isOutOfStock = false,
            isSlowMoving = false
        )
        val dummyReport = ComprehensiveFinancialReport(
            generatedAt = 0L,
            periodMode = ReportPeriodMode.MONTHLY.name,
            periodTitle = "شهر",
            dateRangeLabel = "2026-12",
            periodStartMillis = 0L,
            periodEndMillis = 1L,
            exchangeRateUsed = 13500.0,
            kpis = emptyList(),
            salesSummary = com.example.domain.model.SalesReportSummary(
                invoiceCount = 0,
                grossSalesUsd = 0.0,
                netSalesUsd = 0.0,
                cashSalesUsd = 0.0,
                creditSalesUsd = 0.0,
                collectedFromCustomersUsd = 0.0,
                discountsUsd = 0.0,
                returnsUsd = 0.0,
                totalCogsUsd = 0.0,
                grossProfitUsd = 0.0,
                topSellingProducts = emptyList(),
                leastSellingProducts = emptyList(),
                bestDays = emptyList()
            ),
            purchaseSummary = com.example.domain.model.PurchaseReportSummary(
                invoiceCount = 0,
                totalPurchasesUsd = 0.0,
                cashPurchasesUsd = 0.0,
                creditPurchasesUsd = 0.0,
                paidToSuppliersUsd = 0.0,
                remainingToSuppliersUsd = 0.0,
                supplierReturnsUsd = 0.0,
                purchasedGoodsCostUsd = 0.0,
                topSuppliers = emptyList(),
                topPurchasedProducts = emptyList()
            ),
            profitBreakdown = com.example.domain.model.TrueProfitBreakdown(
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
            ),
            outflowCategories = emptyList(),
            moneyMovements = emptyList(),
            cashFlow = com.example.domain.model.CashFlowStatement(
                openingCashUsd = 0.0,
                cashSalesReceivedUsd = 0.0,
                customerDebtCollectionsUsd = 0.0,
                capitalAdditionsCashUsd = 0.0,
                totalInflowsUsd = 0.0,
                cashPurchasesPaidUsd = 0.0,
                supplierDebtPaymentsUsd = 0.0,
                customerReturnRefundsUsd = 0.0,
                operatingExpensesPaidUsd = 0.0,
                ownerWithdrawalsUsd = 0.0,
                capitalReductionsUsd = 0.0,
                totalOutflowsUsd = 0.0,
                netPeriodCashFlowUsd = 0.0,
                closingCashUsd = 0.0,
                lines = emptyList()
            ),
            capitalSheet = com.example.domain.model.CapitalBalanceSheet(
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, true
            ),
            charts = ComprehensiveChartBundle(
                emptyList(), emptyList(), emptyList(), emptyList(),
                emptyList(), emptyList(), emptyList(), emptyList()
            ),
            smartInsights = emptyList(),
            lowStockProductsCount = 0,
            reorderAlertProductsCount = 0,
            stagnantProductsCount = 0,
            totalProductsCount = 1
        )

        composeRule.setContent {
            MamoAccountingTheme {
                LazyColumn(modifier = Modifier.testTag("stocktake_test_lazy")) {
                    warehouseStocktakeItems(
                        report = dummyReport,
                        rows = listOf(row),
                        filteredCount = 1,
                        hasMoreRows = false,
                        sessions = emptyList(),
                        activeFilter = StocktakeFilter.ALL,
                        query = "",
                        digitStyle = DigitStyle.ENGLISH,
                        canViewCostPrice = true,
                        onFilterChange = {},
                        onQueryChange = {},
                        onCountChange = { _, _ -> },
                        onUnitChange = { _, _ -> },
                        onResetInputs = {},
                        onRequestFinishStocktake = {},
                        onLoadMoreRows = {},
                        onOpenSessionDetails = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("ابحث بالاسم أو الباركود").assertExists()
        composeRule.onNodeWithTag("stocktake_test_lazy").performScrollToNode(hasTestTag("stocktake_row_HIDE-STOCK-SKU"))
        composeRule.onNodeWithTag("stocktake_row_HIDE-STOCK-SKU").assertExists()
        assertEquals(0, composeRule.onAllNodes(hasText("SKU", substring = true)).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasText("HIDE-STOCK-SKU", substring = true)).fetchSemanticsNodes().size)
    }
}
