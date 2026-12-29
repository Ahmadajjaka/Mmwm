package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.core.export.WhatsAppShareHelper
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.AnalyticsInsightsCalculator
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.SaleCartItem
import com.example.ui.screens.CashLedgerAndExpensesScreen
import com.example.ui.screens.InvoiceMarginGuardLevel
import com.example.ui.screens.InvoiceProfitGuardBanner
import com.example.ui.screens.QuickSaleBottomActionBar
import com.example.ui.screens.evaluateInvoiceMarginGuard
import com.example.ui.screens.reports.DebtAgingReportCard
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BackofficeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class PosAndBackupImprovementsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleCartItem(unitPrice: Double = 10.0, costUsd: Double = 8.0, qty: Double = 2.0) =
        SaleCartItem(
            productId = "p1",
            productName = "مثقاب كهربائي",
            sku = "DRL-1",
            unitName = "قطعة",
            quantity = qty,
            availableQuantity = 10.0,
            unitPrice = unitPrice,
            priceCurrency = CurrencyCode.USD,
            costPriceInUsd = costUsd,
            costPriceOriginal = costUsd,
            costCurrency = CurrencyCode.USD,
            isWholesale = false
        )

    @Test
    fun invoiceMarginGuard_detectsSafeLowMarginAndLoss() {
        val cart = listOf(sampleCartItem(unitPrice = 10.0, costUsd = 8.0, qty = 2.0)) // subtotal=20, cost=16

        // No discount -> SAFE
        val noDisc = evaluateInvoiceMarginGuard(cart, 0.0, CurrencyCode.USD, 13000.0)
        assertEquals(InvoiceMarginGuardLevel.SAFE, noDisc.level)
        assertFalse(noDisc.shouldWarn)

        // Small discount ($1 -> net $19, profit $3, margin 15.8%) -> SAFE
        val safeDisc = evaluateInvoiceMarginGuard(cart, 1.0, CurrencyCode.USD, 13000.0)
        assertEquals(InvoiceMarginGuardLevel.SAFE, safeDisc.level)
        assertEquals(3.0, safeDisc.estimatedProfitUsd, 0.001)

        // Heavy discount ($3.5 -> net $16.5, profit $0.5, margin 3.0%) -> LOW_MARGIN
        val lowMargin = evaluateInvoiceMarginGuard(cart, 3.5, CurrencyCode.USD, 13000.0)
        assertEquals(InvoiceMarginGuardLevel.LOW_MARGIN, lowMargin.level)
        assertTrue(lowMargin.shouldWarn)

        // Loss discount ($6 -> net $14, profit -$2) -> LOSS
        val loss = evaluateInvoiceMarginGuard(cart, 6.0, CurrencyCode.USD, 13000.0)
        assertEquals(InvoiceMarginGuardLevel.LOSS, loss.level)
        assertTrue(loss.shouldWarn)
        assertEquals(-2.0, loss.estimatedProfitUsd, 0.001)

        // Zero cost -> SAFE
        val zeroCostCart = listOf(sampleCartItem(unitPrice = 10.0, costUsd = 0.0, qty = 1.0))
        val zeroCostEval = evaluateInvoiceMarginGuard(zeroCostCart, 5.0, CurrencyCode.USD, 13000.0)
        assertEquals(InvoiceMarginGuardLevel.SAFE, zeroCostEval.level)
    }

    @Test
    fun whatsappOverdueReminderText_containsRequiredDetails() {
        val msg = WhatsAppShareHelper.buildOverdueDebtReminderText(
            debtorName = "أحمد خليل",
            overdueAmountUsd = 125.5,
            oldestDays = 42,
            openCount = 2,
            storeName = "خردوات المامو",
            storePhone = "0912345678",
            digitStyle = DigitStyle.ENGLISH
        )
        assertTrue(msg.contains("أحمد خليل"))
        assertTrue(msg.contains("125.5"))
        assertTrue(msg.contains("42"))
        assertTrue(msg.contains("خردوات المامو"))
        assertTrue(msg.contains("0912345678"))
    }

    @Test
    fun profitGuardBanner_quickSaleBar_andDebtRemindButton_meetTouchTargets() {
        val cart = listOf(sampleCartItem(unitPrice = 10.0, costUsd = 8.0, qty = 2.0))
        val lossEval = evaluateInvoiceMarginGuard(cart, 6.0, CurrencyCode.USD, 13000.0)
        val now = System.currentTimeMillis()
        val aging = AnalyticsInsightsCalculator.calculateDebtAging(
            listOf(
                DebtEntity(
                    id = "d_over",
                    partyType = "CUSTOMER",
                    partyId = "c_over",
                    partyName = "خالد منصور",
                    originalAmountUsd = 300.0,
                    remainingAmountUsd = 300.0,
                    exchangeRateAtCreation = 13000.0,
                    createdAt = now - TimeUnit.DAYS.toMillis(50),
                    createdBy = "u1"
                )
            ),
            now
        )
        var remindedName: String? = null
        var confirmed = false

        composeRule.setContent {
            MamoAccountingTheme {
                Column {
                    InvoiceProfitGuardBanner(
                        evaluation = lossEval,
                        prefs = AppPreferences(),
                        testTag = "pos_profit_guard_banner"
                    )
                    DebtAgingReportCard(
                        summary = aging,
                        digitStyle = DigitStyle.ENGLISH,
                        storeName = "خردوات المامو",
                        onRemindDebtor = { debtor -> remindedName = debtor.partyName }
                    )
                    QuickSaleBottomActionBar(
                        isSubmitting = false,
                        onDismiss = {},
                        onThermalPrint = {},
                        onSharePdf = {},
                        onConfirmSale = { confirmed = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pos_profit_guard_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("debt_remind_whatsapp_c_over")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals("خالد منصور", remindedName)

        composeRule.onNodeWithTag("quick_sale_confirm_btn")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(confirmed)
    }

    @Test
    fun expensesTab_showsMonthlySummaryAndFiltersBySearch() {
        val now = System.currentTimeMillis()
        val state = BackofficeUiState(
            expenses = listOf(
                ExpenseEntity(
                    id = "e1",
                    category = "كهرباء",
                    amountOriginal = 45.0,
                    currency = "USD",
                    exchangeRateAtCreation = 13000.0,
                    amountUsd = 45.0,
                    recordedByName = "محمد",
                    note = "فاتورة مولد الحي",
                    expenseDateAt = now,
                    createdBy = "u1"
                ),
                ExpenseEntity(
                    id = "e2",
                    category = "نقل",
                    amountOriginal = 15.0,
                    currency = "USD",
                    exchangeRateAtCreation = 13000.0,
                    amountUsd = 15.0,
                    recordedByName = "سامي",
                    note = "توصيل بضاعة",
                    expenseDateAt = now - 5000L,
                    createdBy = "u1"
                )
            )
        )

        composeRule.setContent {
            MamoAccountingTheme {
                CashLedgerAndExpensesScreen(
                    uiState = state,
                    prefs = AppPreferences(),
                    onBack = {},
                    onAddExpense = { _, _, _, _, _, _, _, _ -> },
                    onAddWithdrawal = { _, _, _ -> },
                    onAddCapital = { _, _, _, _ -> }
                )
            }
        }

        // Open Expenses tab
        composeRule.onNodeWithText("المصاريف").performClick()
        composeRule.onNodeWithTag("expenses_monthly_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("expense_row_e1").assertIsDisplayed()
        composeRule.onNodeWithTag("expense_row_e2").assertIsDisplayed()

        // Search filters down to matching expense only
        composeRule.onNodeWithTag("expense_search_input").performTextInput("مولد")
        composeRule.onNodeWithTag("expense_row_e1").assertIsDisplayed()
        composeRule.onNodeWithTag("expense_row_e2").assertDoesNotExist()
    }
}
