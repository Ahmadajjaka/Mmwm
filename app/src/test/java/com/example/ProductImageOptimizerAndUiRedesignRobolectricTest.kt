package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.core.images.ProductImageOptimizer
import com.example.core.images.WhiteBgStrength
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.StockStatus
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.ProductEditorDialog
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.HomeSummaryUiState
import com.example.ui.viewmodel.InventoryUiState
import com.example.ui.viewmodel.PosUiState
import kotlinx.coroutines.flow.emptyFlow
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
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProductImageOptimizerAndUiRedesignRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        ProductImageOptimizer.imagesDirectory(context).deleteRecursively()
    }

    @After
    fun teardown() {
        ProductImageOptimizer.imagesDirectory(context).deleteRecursively()
        File(context.cacheDir, "test_img_input.png").delete()
    }

    @Test
    fun whiteBgProcessor_turnsOuterStudioBackgroundPureWhite_whilePreservingCenterProduct() {
        val width = 120
        val height = 120
        val bgColor = Color.rgb(212, 218, 215)
        val toolColor = Color.rgb(235, 110, 15)
        val pixels = IntArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            if (x in 36..84 && y in 36..84) toolColor else bgColor
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }

        val result = ProductImageOptimizer.applyWhiteBackground(bmp, WhiteBgStrength.BALANCED)
        try {
            // Corners and perimeter pixels must become crisp pure #FFFFFF
            assertEquals(Color.WHITE, result.getPixel(0, 0))
            assertEquals(Color.WHITE, result.getPixel(width - 1, 0))
            assertEquals(Color.WHITE, result.getPixel(0, height - 1))
            assertEquals(Color.WHITE, result.getPixel(width - 1, height - 1))
            assertEquals(Color.WHITE, result.getPixel(12, 12))

            // Center product pixels must remain vibrant orange (not bleached)
            val centerPixel = result.getPixel(60, 60)
            assertTrue(Color.red(centerPixel) > 200)
            assertTrue(Color.green(centerPixel) in 80..145)
            assertTrue(Color.blue(centerPixel) < 55)
        } finally {
            bmp.recycle()
            result.recycle()
        }
    }

    @Test
    fun optimizeFromUri_writesCompactWebpInProductImagesDir_andCleansUpOrphans() = runTest {
        val srcWidth = 1000
        val srcHeight = 800
        val bgColor = Color.rgb(220, 224, 222)
        val toolColor = Color.rgb(20, 140, 75)
        val pixels = IntArray(srcWidth * srcHeight) { idx ->
            val x = idx % srcWidth
            val y = idx / srcWidth
            if (x in 250..750 && y in 200..600) toolColor else bgColor
        }
        val srcBitmap = Bitmap.createBitmap(srcWidth, srcHeight, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, srcWidth, 0, 0, srcWidth, srcHeight)
        }

        val inputFile = File(context.cacheDir, "test_img_input.png")
        FileOutputStream(inputFile).use { out ->
            srcBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        srcBitmap.recycle()

        val optimized = ProductImageOptimizer.optimizeFromUri(
            context = context,
            sourceUri = Uri.fromFile(inputFile),
            applyWhiteBg = true,
            strength = WhiteBgStrength.BALANCED
        ).getOrThrow()

        val outFile = File(optimized.filePath)
        assertTrue(outFile.exists())
        assertTrue(outFile.name.endsWith(".webp"))
        assertTrue(outFile.name.contains("_wybg_"))
        assertTrue(optimized.whiteBgApplied)
        assertTrue(optimized.width <= ProductImageOptimizer.DEFAULT_MAX_DIMENSION_PX)
        assertTrue(optimized.height <= ProductImageOptimizer.DEFAULT_MAX_DIMENSION_PX)
        assertTrue(optimized.compressedBytes > 0L)

        // Add an orphan file and test measure + cleanup
        val orphan = File(ProductImageOptimizer.imagesDirectory(context), "orphan_old.webp").apply {
            writeBytes(ByteArray(512) { 1 })
        }
        val (countBefore, bytesBefore) = ProductImageOptimizer.measureProductImagesStorage(context)
        assertEquals(2, countBefore)
        assertTrue(bytesBefore >= optimized.compressedBytes + 512L)

        val (deleted, freed) = ProductImageOptimizer.cleanupOrphanedProductImages(
            context = context,
            activeImageUris = setOf(optimized.fileUri)
        )
        assertEquals(1, deleted)
        assertEquals(512L, freed)
        assertFalse(orphan.exists())
        assertTrue(outFile.exists())
    }

    @Test
    fun productEditorDialog_showsWhiteBgSwitch_andSavesProduct() {
        var savedProd: ProductEntity? = null
        val cats = listOf(CategoryEntity(id = "cat-1", name = "أدوات يدوية", createdBy = "u1"))

        composeRule.setContent {
            MamoAccountingTheme {
                ProductEditorDialog(
                    initial = null,
                    categories = cats,
                    rate = 13500.0,
                    prefs = AppPreferences(),
                    onSave = { p, _ -> savedProd = p },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product_pick_image_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("product_wybg_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("قوي").performScrollTo().performClick()
        composeRule.onNodeWithTag("product_wybg_switch").performScrollTo().performClick()

        composeRule.onNodeWithTag("product_name_input").performScrollTo().performTextReplacement("مثقاب ديوالت 20 فولت")
        composeRule.onNodeWithTag("product_save_btn").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedProd)
        assertEquals("مثقاب ديوالت 20 فولت", savedProd?.name)
    }

    @Test
    fun dashboardScreen_rendersMockupSearchCategoriesAndRecentProducts() {
        var searchedQuery = ""
        var clickedCategoryId: String? = null
        val admin = UserEntity(
            id = "u1",
            name = "أحمد محمد",
            role = UserRole.ADMIN.name,
            pinSalt = "s",
            pinHash = "h",
            permissionsJson = "{}"
        )
        val session = ActiveSession(admin, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        val categories = listOf(
            CategoryEntity(id = "c1", name = "أدوات يدوية", createdBy = "u1"),
            CategoryEntity(id = "c2", name = "دهانات", createdBy = "u1")
        )
        val recentProducts = listOf(
            ProductEntity(
                id = "p1",
                name = "مثقاب لاسلكي ديوالت",
                sku = "SKU-1",
                categoryId = "c1",
                purchasePrice = 90.0,
                retailPrice = 125.0,
                wholesalePrice = 110.0,
                quantity = 8.0,
                createdBy = "u1"
            )
        )

        composeRule.setContent {
            MamoAccountingTheme {
                DashboardScreen(
                    uiState = HomeSummaryUiState(
                        todaySalesUsd = 250.0,
                        todaySalesSyp = 3_375_000.0,
                        todayInvoicesCount = 5,
                        currentExchangeRate = 13500.0,
                        isTodayRateMissing = false,
                        categories = categories,
                        categoryCounts = mapOf("c1" to 4, "c2" to 3),
                        recentProducts = recentProducts
                    ),
                    session = session,
                    prefs = AppPreferences(displayCurrency = CurrencyCode.USD),
                    onUpdateRate = { _, _ -> },
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onNavigateToInvoices = {},
                    onToggleDisplayCurrency = {},
                    onOpenCategoryInInventory = { clickedCategoryId = it },
                    onOpenProductSearchInInventory = { searchedQuery = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_search_input").assertIsDisplayed()
            .performTextReplacement("مثقاب")
        composeRule.onNodeWithTag("dashboard_search_input").performImeAction()
        assertEquals("مثقاب", searchedQuery)

        composeRule.onNodeWithTag("dashboard_hero_sales_card").assertIsDisplayed()
        composeRule.onAllNodesWithText("الأقسام").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_cat_c2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("c2", clickedCategoryId)

        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasText("مثقاب لاسلكي ديوالت")))
        composeRule.onNodeWithText("مثقاب لاسلكي ديوالت").assertIsDisplayed()
    }

    @Test
    fun moreMenuScreen_displaysDarkGreetingHeaderAndTriggersLock() {
        var locked = false
        val admin = UserEntity(
            id = "u1",
            name = "أحمد محمد",
            role = UserRole.ADMIN.name,
            pinSalt = "s",
            pinHash = "h",
            permissionsJson = "{}"
        )
        val session = ActiveSession(admin, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)

        composeRule.setContent {
            MamoAccountingTheme {
                MoreMenuScreen(
                    session = session,
                    unreadNotifications = 2,
                    onNavigateSub = {},
                    onLockApp = { locked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("أهلاً بك").assertIsDisplayed()
        composeRule.onNodeWithText("أحمد محمد").assertIsDisplayed()
        composeRule.onNodeWithTag("more_menu_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("more_lock_app_btn"))
        composeRule.onNodeWithTag("more_lock_app_btn").performClick()
        assertTrue(locked)
    }

    @Test
    fun categoriesScreen_displays2ColTilesAndOpens2ColStoreWithStepperAddToCart() {
        val categories = listOf(
            CategoryEntity(id = "c1", name = "كهرباء", createdBy = "u1"),
            CategoryEntity(id = "c2", name = "دهانات", createdBy = "u1")
        )
        val products = listOf(
            ProductEntity(
                id = "p-paint-1",
                name = "دهان جوتن 5 لتر",
                sku = "SKU-P1",
                categoryId = "c2",
                purchasePrice = 20.0,
                retailPrice = 28.0,
                wholesalePrice = 25.0,
                quantity = 12.0,
                createdBy = "u1"
            )
        )
        var addedProductId: String? = null
        var addedQty = 0

        composeRule.setContent {
            MamoAccountingTheme {
                var activeCat by remember { mutableStateOf<String?>(null) }
                CategoriesScreen(
                    uiState = PosUiState(
                        categories = categories,
                        categoryCounts = mapOf("c1" to 3, "c2" to 1),
                        filteredProducts = products,
                        currentExchangeRate = 13500.0
                    ),
                    prefs = AppPreferences(displayCurrency = CurrencyCode.USD),
                    activeCategoryId = activeCat,
                    onSelectCategoryId = { activeCat = it },
                    onSearchChange = {},
                    onBarcodeScanned = {},
                    onDisplayCurrencyChange = {},
                    onAddProductToCart = { prod, qty ->
                        addedProductId = prod.id
                        addedQty = qty
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("categories_grid_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("category_tile_c2").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("category_products_store_view").assertIsDisplayed()
        composeRule.onNodeWithTag("cat_prod_qty_plus_p-paint-1").performScrollTo().performClick()
        composeRule.onNodeWithTag("cat_prod_add_p-paint-1").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("p-paint-1", addedProductId)
        assertEquals(2, addedQty)
    }

    @Test
    fun posScreen_displaysShoppingCartHeaderStepperAndClearCartButton() {
        val admin = UserEntity(
            id = "u1",
            name = "أحمد محمد",
            role = UserRole.ADMIN.name,
            pinSalt = "s",
            pinHash = "h",
            permissionsJson = "{}"
        )
        val session = ActiveSession(admin, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        val cartItem = SaleCartItem(
            productId = "p1",
            productName = "مفك كهربائي لاسلكي",
            sku = "SKU-1",
            unitName = "حبة",
            quantity = 2.0,
            availableQuantity = 10.0,
            unitPrice = 89.0,
            priceCurrency = CurrencyCode.USD,
            costPriceInUsd = 60.0,
            costPriceOriginal = 60.0,
            costCurrency = CurrencyCode.USD,
            isWholesale = false
        )
        var cleared = false
        var updatedQty = 0.0

        composeRule.setContent {
            MamoAccountingTheme {
                PosScreen(
                    uiState = PosUiState(
                        cart = listOf(cartItem),
                        subtotalInDisplayCurrency = 178.0,
                        totalInDisplayCurrency = 178.0,
                        currentExchangeRate = 13500.0,
                        paymentMethod = PaymentMethodType.CASH,
                        salePriceMode = SalePriceMode.RETAIL
                    ),
                    session = session,
                    prefs = AppPreferences(displayCurrency = CurrencyCode.USD),
                    isSubmitting = false,
                    onSelectCategory = {},
                    onSearchChange = {},
                    onBarcodeScanned = {},
                    onSaleModeChange = {},
                    onDisplayCurrencyChange = {},
                    onAddProduct = {},
                    onUpdateQty = { _, qty -> updatedQty = qty },
                    onUpdatePriceAndDiscount = { _, _, _ -> },
                    onSelectCustomer = { _, _ -> },
                    onQuickAddCustomer = { _, _ -> },
                    onPaymentMethodChange = {},
                    onPaidAmountChange = {},
                    onDiscountChange = {},
                    onNotesChange = {},
                    onCompleteSale = { _, _ -> },
                    onClearCart = { cleared = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("سلة التسوق").assertIsDisplayed()
        composeRule.onNodeWithText("مفك كهربائي لاسلكي").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_complete_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_cart_plus_p1").performClick()
        assertEquals(3.0, updatedQty, 0.01)

        composeRule.onNodeWithTag("pos_clear_cart_btn").performClick()
        assertTrue(cleared)
    }

    @Test
    fun inventoryScreen_displaysDarkHeaderSideBySideActionsAndStatusFilter() {
        val admin = UserEntity(
            id = "u1",
            name = "أحمد محمد",
            role = UserRole.ADMIN.name,
            pinSalt = "s",
            pinHash = "h",
            permissionsJson = "{}"
        )
        val session = ActiveSession(admin, UserRole.ADMIN, WorkerPermissions.ADMIN_ALL)
        val categories = listOf(CategoryEntity(id = "c1", name = "أدوات كهربائية", createdBy = "u1"))
        val products = listOf(
            ProductEntity(
                id = "p1",
                name = "مثقاب ديوالت احترافي",
                sku = "SKU-1",
                categoryId = "c1",
                purchasePrice = 90.0,
                retailPrice = 125.0,
                wholesalePrice = 110.0,
                quantity = 25.0,
                createdBy = "u1"
            )
        )
        var selectedStatus: StockStatus? = StockStatus.AVAILABLE

        composeRule.setContent {
            MamoAccountingTheme {
                InventoryScreen(
                    uiState = InventoryUiState(
                        products = products,
                        filteredProducts = products,
                        categories = categories,
                        currentExchangeRate = 13500.0
                    ),
                    session = session,
                    prefs = AppPreferences(displayCurrency = CurrencyCode.USD),
                    repricePreview = emptyList(),
                    onSearchChange = {},
                    onSelectCategory = {},
                    onSelectStatus = { selectedStatus = it },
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

        composeRule.onNodeWithText("إدارة المخزون").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_category_pager").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_products_list").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_add_fab").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_search_input").assertIsDisplayed()
        composeRule.onNodeWithText("مثقاب ديوالت احترافي").assertIsDisplayed()

        composeRule.onNodeWithText("نفد").performClick()
        assertEquals(StockStatus.OUT_OF_STOCK, selectedStatus)
    }

    @Test
    fun bundledAppIconAndWebpDrawables_loadWithoutError() {
        assertNotNull(context.getDrawable(R.mipmap.ic_launcher))
        assertNotNull(context.getDrawable(R.drawable.ic_launcher_foreground))
        assertNotNull(context.getDrawable(R.drawable.ic_launcher_background))
        assertNotNull(context.getDrawable(R.drawable.app_icon_mamo_1795931426913))
    }
}
