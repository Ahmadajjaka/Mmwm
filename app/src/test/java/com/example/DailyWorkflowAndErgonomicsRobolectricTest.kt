package com.example

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SaleCartItem
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PartiesAndDebtsScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.buildDebtReminderMessage
import com.example.ui.screens.buildSupplierReorderOrderText
import com.example.ui.screens.computeLowStockReorderSuggestions
import com.example.ui.screens.suggestedReorderQuantityFor
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BackofficeUiState
import com.example.ui.viewmodel.InventoryUiState
import com.example.ui.viewmodel.PosUiState
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class DailyWorkflowAndErgonomicsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val adminSession = ActiveSession(
        user = UserEntity(
            id = "u1",
            name = "المدير",
            role = "ADMIN",
            pinHash = "hash",
            pinSalt = "salt",
            permissionsJson = "{}"
        ),
        role = UserRole.ADMIN,
        permissions = WorkerPermissions()
    )

    @Test
    fun lowStockReorderSuggestionsAndOrderTextAreAccurate() {
        val prefs = AppPreferences(
            storeName = "خردوات المامو",
            storePhone = "0999111222",
            lowStockThreshold = 5.0,
            applyGlobalLowStockThreshold = true
        )
        val outOfStock = ProductEntity(
            id = "p_out",
            name = "مفك براغي",
            sku = "SKU-1",
            categoryId = "c1",
            retailUnit = "قطعة",
            wholesaleUnit = "علبة",
            unitsPerWholesale = 10.0,
            purchasePrice = 1.0,
            wholesalePrice = 2.0,
            retailPrice = 2.5,
            quantity = 0.0,
            createdBy = "ADMIN"
        )
        val lowItem = outOfStock.copy(id = "p_low", name = "كماشة حديد", quantity = 3.0)
        val okItem = outOfStock.copy(id = "p_ok", name = "مطرقة ثقيلة", quantity = 15.0)

        assertEquals(10.0, suggestedReorderQuantityFor(0.0, 5.0), 0.001)
        assertEquals(7.0, suggestedReorderQuantityFor(3.0, 5.0), 0.001)

        val suggestions = computeLowStockReorderSuggestions(listOf(okItem, lowItem, outOfStock), prefs)
        assertEquals(2, suggestions.size)
        assertEquals("p_out", suggestions[0].product.id)
        assertTrue(suggestions[0].isOutOfStock)
        assertEquals("p_low", suggestions[1].product.id)

        val orderText = buildSupplierReorderOrderText(suggestions, prefs)
        assertTrue(orderText.contains("خردوات المامو"))
        assertTrue(orderText.contains("مفك براغي"))
        assertTrue(orderText.contains("كماشة حديد"))
        assertTrue(orderText.contains("0999111222"))
        assertTrue(!orderText.contains("مطرقة ثقيلة"))
    }

    @Test
    fun debtReminderMessageIncludesDualCurrencyOverdueAndStorePhone() {
        val prefs = AppPreferences(storeName = "خردوات المامو", storePhone = "0944556677")
        val overdueDebt = DebtEntity(
            id = "d1",
            partyType = "CUSTOMER",
            partyId = "cust1",
            partyName = "أبو خالد",
            originalAmountUsd = 100.0,
            remainingAmountUsd = 45.0,
            exchangeRateAtCreation = 12000.0,
            dueDateAt = System.currentTimeMillis() - 86_400_000L * 3,
            createdBy = "ADMIN"
        )
        val message = buildDebtReminderMessage(overdueDebt, 12000.0, prefs, isOverdue = true)
        assertTrue(message.contains("أبو خالد"))
        assertTrue(message.contains("خردوات المامو"))
        assertTrue(message.contains("تجاوز المبلغ موعد الاستحقاق"))
        assertTrue(message.contains("0944556677"))
    }

    @Test
    fun inventoryScreenShowsReorderBannerWith48dpShareButton() {
        val prefs = AppPreferences(lowStockThreshold = 5.0, applyGlobalLowStockThreshold = true)
        val category = CategoryEntity(id = "c1", name = "عدد يدوية", createdBy = "ADMIN")
        val lowProd = ProductEntity(
            id = "p1",
            name = "مفتاح ربط 12",
            sku = "WR-12",
            internalCode = "MAMO-01",
            categoryId = "c1",
            retailUnit = "قطعة",
            wholesaleUnit = "علبة",
            unitsPerWholesale = 6.0,
            purchasePrice = 2.0,
            wholesalePrice = 3.0,
            retailPrice = 3.5,
            quantity = 2.0,
            createdBy = "ADMIN"
        )

        composeRule.setContent {
            MamoAccountingTheme {
                InventoryScreen(
                    uiState = InventoryUiState(
                        categories = listOf(category),
                        products = listOf(lowProd),
                        filteredProducts = listOf(lowProd),
                        totalProductsCount = 1,
                        filteredTotalCount = 1,
                        currentExchangeRate = 12000.0
                    ),
                    session = adminSession,
                    prefs = prefs,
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

        composeRule.onNodeWithTag("inventory_reorder_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_share_reorder_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("inventory_products_list").performScrollToKey("p1")
        composeRule.onNodeWithTag("product_reorder_hint_p1").assertIsDisplayed()
    }

    @Test
    fun partiesAndDebtsScreenFiltersOverdueAndSupportsSearch() {
        val now = System.currentTimeMillis()
        val overdue = DebtEntity(
            id = "d_over",
            partyType = "CUSTOMER",
            partyId = "c1",
            partyName = "سامر الحاج",
            originalAmountUsd = 80.0,
            remainingAmountUsd = 80.0,
            exchangeRateAtCreation = 12000.0,
            dueDateAt = now - 86_400_000L * 5,
            createdBy = "ADMIN"
        )
        val upcoming = DebtEntity(
            id = "d_next",
            partyType = "SUPPLIER",
            partyId = "s1",
            partyName = "مؤسسة النور",
            originalAmountUsd = 150.0,
            remainingAmountUsd = 150.0,
            exchangeRateAtCreation = 12000.0,
            dueDateAt = now + 86_400_000L * 5,
            createdBy = "ADMIN"
        )
        val customer = CustomerEntity(id = "c1", name = "سامر الحاج", phone = "0933221100", createdBy = "ADMIN")

        composeRule.setContent {
            MamoAccountingTheme {
                PartiesAndDebtsScreen(
                    uiState = BackofficeUiState(
                        customers = listOf(customer),
                        debts = listOf(overdue, upcoming),
                        currentExchangeRate = 12000.0
                    ),
                    prefs = AppPreferences(),
                    onBack = {},
                    onAddCustomer = { _, _, _, _ -> },
                    onAddSupplier = { _, _, _ -> },
                    onPayDebt = { _, _, _, _ -> },
                    onShareStatementPdf = { _, _, _, _ -> }
                )
            }
        }

        // Open Debts tab
        composeRule.onNodeWithText("الديون (1 متأخر)").performClick()
        composeRule.onNodeWithTag("debts_filter_overdue").performClick()
        composeRule.onNodeWithTag("debt_card_d_over").assertIsDisplayed()
        composeRule.onNodeWithTag("debt_card_d_next").assertDoesNotExist()
        composeRule.onNodeWithTag("debt_remind_btn_d_over")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Reset filter & verify search
        composeRule.onNodeWithTag("debts_filter_all").performClick()
        composeRule.onNodeWithTag("parties_search_input").performTextReplacement("النور")
        composeRule.onNodeWithTag("debt_card_d_next").assertIsDisplayed()
        composeRule.onNodeWithTag("debt_card_d_over").assertDoesNotExist()
    }

    @Test
    fun posCheckoutAndStepperControlsMeet48dpTouchTargets() {
        val cartItem = SaleCartItem(
            productId = "p1",
            productName = "منشار يدوي",
            sku = "SAW-1",
            unitName = "قطعة",
            quantity = 2.0,
            availableQuantity = 10.0,
            unitPrice = 5.0,
            priceCurrency = CurrencyCode.USD,
            costPriceInUsd = 3.0,
            costPriceOriginal = 3.0,
            costCurrency = CurrencyCode.USD,
            isWholesale = false
        )
        composeRule.setContent {
            MamoAccountingTheme {
                PosScreen(
                    uiState = PosUiState(
                        cart = listOf(cartItem),
                        totalInDisplayCurrency = 10.0,
                        displayCurrency = CurrencyCode.USD,
                        currentExchangeRate = 12000.0
                    ),
                    session = adminSession,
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

        composeRule.onNodeWithTag("pos_complete_btn").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("pos_complete_print_btn").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("pos_save_pdf_btn").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("pos_cart_plus_p1").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("pos_cart_minus_p1").assertHeightIsAtLeast(48.dp)
    }
}
