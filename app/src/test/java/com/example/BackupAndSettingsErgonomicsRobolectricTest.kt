package com.example

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SaleCartItem
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.BackupFreshnessLevel
import com.example.ui.screens.BackupReminderBanner
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.QuickSaleCartItemRow
import com.example.ui.screens.evaluateBackupFreshness
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BackofficeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class BackupAndSettingsErgonomicsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val adminSession = ActiveSession(
        user = UserEntity(
            id = "admin1",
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
    fun evaluateBackupFreshness_classifiesNeverFreshAndStaleAccurately() {
        val now = 1_750_000_000_000L
        val oneDayAgo = now - TimeUnit.DAYS.toMillis(1)
        val fiveDaysAgo = now - TimeUnit.DAYS.toMillis(5)

        val never = evaluateBackupFreshness(
            lastLocalBackupAt = null,
            lastCloudBackupAt = 0L,
            autoBackupEnabled = true,
            nowMillis = now
        )
        assertEquals(BackupFreshnessLevel.NEVER, never.level)

        val fresh = evaluateBackupFreshness(
            lastLocalBackupAt = oneDayAgo,
            lastCloudBackupAt = 0L,
            autoBackupEnabled = true,
            nowMillis = now
        )
        assertEquals(BackupFreshnessLevel.FRESH, fresh.level)
        assertEquals(1, fresh.daysElapsed)

        val staleByAge = evaluateBackupFreshness(
            lastLocalBackupAt = fiveDaysAgo,
            lastCloudBackupAt = 0L,
            autoBackupEnabled = true,
            nowMillis = now
        )
        assertEquals(BackupFreshnessLevel.STALE, staleByAge.level)
        assertEquals(5, staleByAge.daysElapsed)

        val staleByDisabledAuto = evaluateBackupFreshness(
            lastLocalBackupAt = oneDayAgo,
            lastCloudBackupAt = 0L,
            autoBackupEnabled = false,
            nowMillis = now
        )
        assertEquals(BackupFreshnessLevel.STALE, staleByDisabledAuto.level)
    }

    @Test
    fun backupReminderBanner_displaysAndActionButtonIs48dp() {
        var clicked = false
        val info = evaluateBackupFreshness(
            lastLocalBackupAt = null,
            lastCloudBackupAt = 0L,
            autoBackupEnabled = true
        )
        composeRule.setContent {
            MamoAccountingTheme {
                BackupReminderBanner(
                    info = info,
                    actionLabel = "نسخ الآن",
                    onAction = { clicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("backup_reminder_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_reminder_action_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(clicked)
    }

    @Test
    fun invoicesScreen_supportsMonthAndPaymentFiltersAndOneTapRepeat() {
        val now = System.currentTimeMillis()
        val cashInvoice = SalesInvoiceEntity(
            id = "inv_cash",
            invoiceNumber = 101L,
            customerName = "أحمد نقدي",
            exchangeRateAtCreation = 12000.0,
            subtotalUsd = 50.0,
            totalUsd = 50.0,
            paidUsd = 50.0,
            remainingUsd = 0.0,
            totalCostUsd = 30.0,
            totalProfitUsd = 20.0,
            paymentMethod = "CASH",
            paymentStatus = "PAID",
            userId = "admin1",
            userName = "المدير",
            createdAt = now,
            createdBy = "admin1"
        )
        val creditInvoice = SalesInvoiceEntity(
            id = "inv_credit",
            invoiceNumber = 102L,
            customerName = "سليم آجل",
            exchangeRateAtCreation = 12000.0,
            subtotalUsd = 80.0,
            totalUsd = 80.0,
            paidUsd = 0.0,
            remainingUsd = 80.0,
            totalCostUsd = 50.0,
            totalProfitUsd = 30.0,
            paymentMethod = "CREDIT",
            paymentStatus = "UNPAID",
            userId = "admin1",
            userName = "المدير",
            createdAt = now,
            createdBy = "admin1"
        )
        val item = SalesInvoiceItemEntity(
            id = "line_1",
            invoiceId = "inv_cash",
            productId = "p1",
            productName = "مطرقة حديد",
            unitName = "قطعة",
            quantity = 2.0,
            unitPriceOriginal = 25.0,
            priceCurrency = "USD",
            unitPriceUsd = 25.0,
            unitCostUsd = 15.0,
            lineTotalUsd = 50.0,
            lineProfitUsd = 20.0,
            createdBy = "admin1"
        )

        var repeatedId: String? = null
        var repeatedItemsCount = -1

        composeRule.setContent {
            MamoAccountingTheme {
                InvoicesScreen(
                    uiState = BackofficeUiState(
                        salesInvoices = listOf(cashInvoice, creditInvoice),
                        salesItems = listOf(item)
                    ),
                    selectedSaleItems = emptyList(),
                    session = adminSession,
                    prefs = AppPreferences(),
                    onLoadSaleItems = {},
                    onPrintThermalSale = {},
                    onPrintA4Sale = { _, _ -> },
                    onShareSalePdf = {},
                    onSharePurchasePdf = {},
                    onCancelSaleInvoice = {},
                    onCreatePurchase = { _, _, _, _, _, _, _, _ -> },
                    onProcessReturn = { _, _, _, _, _ -> },
                    onRepeatSaleInvoice = { inv, items ->
                        repeatedId = inv.id
                        repeatedItemsCount = items.size
                    }
                )
            }
        }

        // Filter to CREDIT payment method
        composeRule.onNodeWithTag("invoices_filters_row")
            .performScrollToNode(hasTestTag("invoices_pay_credit"))
        composeRule.onNodeWithTag("invoices_pay_credit").performClick()
        composeRule.onNodeWithTag("sale_invoice_102").assertIsDisplayed()

        // Switch back to CASH payment method and trigger one-tap repeat
        composeRule.onNodeWithTag("invoices_filters_row")
            .performScrollToNode(hasTestTag("invoices_pay_cash"))
        composeRule.onNodeWithTag("invoices_pay_cash").performClick()
        composeRule.onNodeWithTag("sale_invoice_101").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_repeat_btn_inv_cash")
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals("inv_cash", repeatedId)
        assertEquals(1, repeatedItemsCount)
    }

    @Test
    fun quickSaleCartItemRow_buttonsMeet48dpTouchTargets() {
        val sampleItem = SaleCartItem(
            productId = "tool_1",
            productName = "مفك براغي",
            sku = "SKU1",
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
                QuickSaleCartItemRow(
                    index = 0,
                    item = sampleItem,
                    displayCurrency = CurrencyCode.USD,
                    exchangeRate = 12000.0,
                    prefs = AppPreferences(),
                    onEdit = {},
                    onDecrement = {},
                    onIncrement = {},
                    onRemove = {}
                )
            }
        }

        listOf("edit", "dec", "inc", "remove").forEach { action ->
            composeRule.onNodeWithTag("quick_sale_item_${action}_tool_1")
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }
    }
}
