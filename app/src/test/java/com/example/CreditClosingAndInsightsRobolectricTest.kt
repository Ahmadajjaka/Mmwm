package com.example

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AppBroadcast
import com.example.data.repository.BroadcastSeverity
import com.example.domain.engine.NumberFormatter
import com.example.ui.components.BroadcastAnnouncementBanner
import com.example.ui.screens.CreditLimitLevel
import com.example.ui.screens.CreditLimitWarningBanner
import com.example.ui.screens.DailyClosingReportDialog
import com.example.ui.screens.DashboardQuickActionsRow
import com.example.ui.screens.MonthlyProductInsightsCard
import com.example.ui.screens.computeDailyClosingSummary
import com.example.ui.screens.computeMonthlyProductInsights
import com.example.ui.screens.evaluateCreditLimitStatus
import com.example.ui.theme.MamoAccountingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class CreditClosingAndInsightsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun evaluateCreditLimitStatus_classifiesAllLevelsAndShowsWarningBanner() {
        val noLimit = CustomerEntity(id = "c0", name = "بلا سقف", currentBalanceUsd = 50.0, creditLimitUsd = null, createdBy = "U")
        assertEquals(CreditLimitLevel.NONE, evaluateCreditLimitStatus(noLimit, 100.0).level)

        val okCust = CustomerEntity(id = "c1", name = "سعيد", currentBalanceUsd = 20.0, creditLimitUsd = 100.0, createdBy = "U")
        assertEquals(CreditLimitLevel.OK, evaluateCreditLimitStatus(okCust, 30.0).level)

        val nearCust = CustomerEntity(id = "c2", name = "أحمد", currentBalanceUsd = 50.0, creditLimitUsd = 100.0, createdBy = "U")
        assertEquals(CreditLimitLevel.NEAR_LIMIT, evaluateCreditLimitStatus(nearCust, 35.0).level)

        val exceededEval = evaluateCreditLimitStatus(nearCust, 60.0)
        assertEquals(CreditLimitLevel.EXCEEDED, exceededEval.level)

        composeRule.setContent {
            MamoAccountingTheme {
                CreditLimitWarningBanner(
                    customerName = nearCust.name,
                    evaluation = exceededEval,
                    prefs = AppPreferences()
                )
            }
        }
        composeRule.onNodeWithTag("credit_limit_exceeded_banner").assertIsDisplayed()
    }

    @Test
    fun computeDailyClosingSummary_andDialogEnforce48dpActions() {
        val now = System.currentTimeMillis()
        val today = NumberFormatter.todayDateKey(now)
        val sales = listOf(
            SalesInvoiceEntity(
                id = "s1", invoiceNumber = 1, exchangeRateAtCreation = 13500.0,
                subtotalUsd = 100.0, totalUsd = 100.0, paidUsd = 70.0, remainingUsd = 30.0,
                totalCostUsd = 60.0, totalProfitUsd = 40.0, paymentMethod = "PARTIAL",
                paymentStatus = "PARTIAL", userId = "u", userName = "مدير", createdAt = now, createdBy = "u"
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                id = "e1", category = "نقل", amountOriginal = 10.0, currency = "USD",
                exchangeRateAtCreation = 13500.0, amountUsd = 10.0, expenseDateAt = now, createdBy = "u"
            )
        )
        val withdrawals = listOf(
            OwnerWithdrawalEntity(
                id = "w1", amountOriginal = 5.0, currency = "USD",
                exchangeRateAtCreation = 13500.0, amountUsd = 5.0, withdrawalDateAt = now, createdBy = "u"
            )
        )
        val summary = computeDailyClosingSummary(today, sales, expenses, withdrawals, 13500.0)
        assertEquals(1, summary.salesCount)
        assertEquals(100.0, summary.totalSalesUsd, 0.001)
        assertEquals(55.0, summary.netCashInDrawerUsd, 0.001)
        assertEquals(40.0, summary.totalProfitUsd, 0.001)

        var printed = false
        var sharedPdf = false
        composeRule.setContent {
            MamoAccountingTheme {
                DailyClosingReportDialog(
                    summary = summary,
                    prefs = AppPreferences(),
                    canSeeProfit = true,
                    onPrintThermal = { printed = true },
                    onSharePdf = { sharedPdf = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("daily_closing_print_btn").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("daily_closing_pdf_btn").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(printed)
        assertTrue(sharedPdf)
    }

    @Test
    fun monthlyInsightsAndQuickActions_renderAndSwitchTabs() {
        val now = System.currentTimeMillis()
        val inv = SalesInvoiceEntity(
            id = "s1", invoiceNumber = 1, exchangeRateAtCreation = 13500.0,
            subtotalUsd = 100.0, totalUsd = 100.0, paidUsd = 100.0, remainingUsd = 0.0,
            totalCostUsd = 70.0, totalProfitUsd = 30.0, paymentMethod = "CASH",
            paymentStatus = "PAID", userId = "u", userName = "مدير", createdAt = now, createdBy = "u"
        )
        val items = listOf(
            SalesInvoiceItemEntity(
                invoiceId = "s1", productId = "p1", productName = "دريل", unitName = "قطعة",
                quantity = 10.0, unitPriceOriginal = 5.0, priceCurrency = "USD",
                unitPriceUsd = 5.0, unitCostUsd = 2.0, lineTotalUsd = 50.0, lineProfitUsd = 30.0, createdBy = "u"
            ),
            SalesInvoiceItemEntity(
                invoiceId = "s1", productId = "p2", productName = "برغي", unitName = "قطعة",
                quantity = 2.0, unitPriceOriginal = 25.0, priceCurrency = "USD",
                unitPriceUsd = 25.0, unitCostUsd = 24.0, lineTotalUsd = 50.0, lineProfitUsd = 2.0, createdBy = "u"
            )
        )
        val products = listOf(
            ProductEntity(
                id = "p1", name = "دريل", sku = "S1", categoryId = "c", retailUnit = "قطعة",
                wholesaleUnit = "كرتونة", unitsPerWholesale = 1.0, purchasePrice = 2.0,
                purchaseCurrency = "USD", wholesalePrice = 5.0, wholesaleCurrency = "USD",
                retailPrice = 5.0, retailCurrency = "USD", quantity = 10.0, createdBy = "u"
            ),
            ProductEntity(
                id = "p2", name = "برغي", sku = "S2", categoryId = "c", retailUnit = "قطعة",
                wholesaleUnit = "كرتونة", unitsPerWholesale = 1.0, purchasePrice = 24.0,
                purchaseCurrency = "USD", wholesalePrice = 25.0, wholesaleCurrency = "USD",
                retailPrice = 25.0, retailCurrency = "USD", quantity = 10.0, createdBy = "u"
            )
        )
        val insights = computeMonthlyProductInsights(listOf(inv), items, products, now)
        assertEquals("دريل", insights.topSelling.first().productName)
        assertEquals("برغي", insights.lowestProfit.first().productName)

        var expenseTapped = false
        var closingTapped = false
        composeRule.setContent {
            MamoAccountingTheme {
                androidx.compose.foundation.layout.Column {
                    DashboardQuickActionsRow(
                        onQuickExpense = { expenseTapped = true },
                        onDailyClosing = { closingTapped = true }
                    )
                    MonthlyProductInsightsCard(
                        insights = insights,
                        prefs = AppPreferences(),
                        canSeeProfit = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("dashboard_quick_expense_btn").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("dashboard_daily_closing_btn").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(expenseTapped)
        assertTrue(closingTapped)
        composeRule.onNodeWithTag("insights_tab_lowest_profit").performClick()
        composeRule.onNodeWithTag("monthly_product_insights_card").assertIsDisplayed()
    }

    @Test
    fun broadcastAnnouncementBanner_displaysAndDismissesWith48dpTarget() {
        var dismissed = false
        val bc = AppBroadcast(
            id = "bc_1",
            title = "تحديث مهم",
            message = "تم إضافة ميزة إقفال الصندوق اليومي.",
            severity = BroadcastSeverity.IMPORTANT
        )
        composeRule.setContent {
            MamoAccountingTheme {
                BroadcastAnnouncementBanner(
                    broadcast = bc,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.onNodeWithTag("broadcast_announcement_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("broadcast_banner_dismiss_btn").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(dismissed)
    }
}
