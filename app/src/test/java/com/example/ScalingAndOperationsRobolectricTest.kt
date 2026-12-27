package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.LocalPriceSuggestionEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SaleCartItem
import com.example.ui.screens.BelowCostWarningBanner
import com.example.ui.screens.ClearanceDiscountDialog
import com.example.ui.screens.ColorCodedReturnCard
import com.example.ui.screens.InvoiceTotalsSummaryCard
import com.example.ui.screens.LowStockPurchaseOrderDialog
import com.example.ui.screens.LowStockReorderSuggestion
import com.example.ui.screens.evaluateBelowCostCartItems
import com.example.ui.theme.MamoAccountingTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class ScalingAndOperationsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var db: MamoDatabase? = null

    @After
    fun tearDown() {
        db?.close()
        db = null
    }

    @Test
    fun invoiceDaoTotalsQueries_aggregateSalesAndPurchasesAccurately() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .allowMainThreadQueries()
            .build()
        db = database
        val dao = database.invoiceDao()
        val now = System.currentTimeMillis()
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)

        dao.insertSalesInvoice(
            SalesInvoiceEntity(
                id = "s1",
                invoiceNumber = 101,
                customerName = "أحمد",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 100.0,
                totalUsd = 100.0,
                paidUsd = 100.0,
                remainingUsd = 0.0,
                totalCostUsd = 70.0,
                totalProfitUsd = 30.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )
        dao.insertSalesInvoice(
            SalesInvoiceEntity(
                id = "s2",
                invoiceNumber = 102,
                customerName = "خالد",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 50.0,
                totalUsd = 50.0,
                paidUsd = 20.0,
                remainingUsd = 30.0,
                totalCostUsd = 40.0,
                totalProfitUsd = 10.0,
                paymentMethod = "PARTIAL",
                paymentStatus = "PARTIAL",
                userId = "u1",
                userName = "المالك",
                createdAt = twoDaysAgo,
                createdBy = "u1"
            )
        )
        // Cancelled invoice should be excluded from monetary totals
        dao.insertSalesInvoice(
            SalesInvoiceEntity(
                id = "s3",
                invoiceNumber = 103,
                customerName = "أحمد",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 200.0,
                totalUsd = 200.0,
                paidUsd = 200.0,
                remainingUsd = 0.0,
                totalCostUsd = 150.0,
                totalProfitUsd = 50.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                isCancelled = true,
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )

        val allSalesTotals = dao.observeFilteredSalesInvoicesTotals("", "ALL", "ALL", 0L, 0L).first()
        // invoiceCount matches total paginated rows (including cancelled) so hasMoreSales stays exact; monetary totals exclude cancelled rows
        assertEquals(3, allSalesTotals.invoiceCount)
        assertEquals(150.0, allSalesTotals.totalUsd, 0.01)
        assertEquals(120.0, allSalesTotals.paidUsd, 0.01)
        assertEquals(30.0, allSalesTotals.remainingUsd, 0.01)
        assertEquals(40.0, allSalesTotals.profitUsd, 0.01)

        val paidOnlyTotals = dao.observeFilteredSalesInvoicesTotals("", "ALL", "PAID", 0L, 0L).first()
        assertEquals(1, paidOnlyTotals.invoiceCount)
        assertEquals(100.0, paidOnlyTotals.totalUsd, 0.01)

        val queryTotals = dao.observeFilteredSalesInvoicesTotals("خالد", "ALL", "ALL", 0L, 0L).first()
        assertEquals(1, queryTotals.invoiceCount)
        assertEquals(30.0, queryTotals.remainingUsd, 0.01)

        dao.insertPurchaseInvoice(
            PurchaseInvoiceEntity(
                id = "p1",
                invoiceNumber = 501,
                supplierName = "مورد النور",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 80.0,
                totalUsd = 80.0,
                paidUsd = 50.0,
                remainingUsd = 30.0,
                paymentMethod = "PARTIAL",
                paymentStatus = "PARTIAL",
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )
        val purTotals = dao.observeFilteredPurchaseInvoicesTotals("", "ALL", 0L, 0L).first()
        assertEquals(1, purTotals.invoiceCount)
        assertEquals(80.0, purTotals.totalUsd, 0.01)
        assertEquals(50.0, purTotals.paidUsd, 0.01)
        assertEquals(30.0, purTotals.remainingUsd, 0.01)
    }

    @Test
    fun belowCostEvaluationAndBanner_detectsLossAndRendersWarning() {
        val cart = listOf(
            SaleCartItem(
                productId = "p_loss",
                productName = "مفتاح ربط 12",
                sku = "WR-12",
                unitName = "قطعة",
                quantity = 2.0,
                availableQuantity = 10.0,
                unitPrice = 4.0,
                priceCurrency = CurrencyCode.USD,
                costPriceInUsd = 5.5,
                costPriceOriginal = 5.5,
                costCurrency = CurrencyCode.USD,
                isWholesale = false
            ),
            SaleCartItem(
                productId = "p_ok",
                productName = "برغي",
                sku = "SC-1",
                unitName = "قطعة",
                quantity = 3.0,
                availableQuantity = 50.0,
                unitPrice = 2.0,
                priceCurrency = CurrencyCode.USD,
                costPriceInUsd = 1.0,
                costPriceOriginal = 1.0,
                costCurrency = CurrencyCode.USD,
                isWholesale = false
            )
        )

        val eval = evaluateBelowCostCartItems(cart, exchangeRate = 13500.0)
        assertTrue(eval.hasBelowCostItems)
        assertEquals(1, eval.items.size)
        assertEquals(3.0, eval.totalLossUsd, 0.01)

        composeRule.setContent {
            MamoAccountingTheme {
                BelowCostWarningBanner(evaluation = eval, prefs = AppPreferences())
            }
        }
        composeRule.onNodeWithTag("pos_below_cost_warning_banner").assertIsDisplayed()
        composeRule.onNodeWithText("مفتاح ربط 12", substring = true).assertIsDisplayed()
    }

    @Test
    fun clearanceDiscountEngineAndDialog_protectsCostFloorAndAppliesPrice() {
        val now = System.currentTimeMillis()
        val stagnantProduct = ProductEntity(
            id = "p_old",
            name = "مضخة مياه قديمة",
            sku = "PUMP-9",
            categoryId = "cat1",
            purchasePrice = 10.0,
            purchaseCurrency = "USD",
            wholesalePrice = 12.0,
            retailPrice = 16.0,
            retailCurrency = "USD",
            quantity = 4.0,
            lastSoldAt = now - TimeUnit.DAYS.toMillis(95),
            createdAt = now - TimeUnit.DAYS.toMillis(120),
            createdBy = "u1"
        )

        val suggestion = LocalPriceSuggestionEngine.suggestClearanceDiscount(
            product = stagnantProduct,
            nowMillis = now,
            exchangeRate = 13500.0
        )
        assertNotNull(suggestion)
        assertTrue(suggestion!!.daysIdle >= 90)
        assertEquals(3, suggestion.tiers.size)
        suggestion.tiers.forEach { tier ->
            assertTrue("Tier ${tier.id} must protect cost floor", tier.suggestedRetailPrice >= 10.0)
        }

        var appliedProduct: ProductEntity? = null
        composeRule.setContent {
            MamoAccountingTheme {
                ClearanceDiscountDialog(
                    product = stagnantProduct,
                    exchangeRate = 13500.0,
                    prefs = AppPreferences(),
                    onApplyRetailPrice = { appliedProduct = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("clearance_apply_btn").assertHeightIsAtLeast(48.dp).performClick()
        assertNotNull(appliedProduct)
        assertTrue(appliedProduct!!.retailPrice <= stagnantProduct.retailPrice)
    }

    @Test
    fun purchaseOrderDialog_andReturnReceiptCard_andSummaryCard_renderWith48dpTargets() {
        val lowProd = ProductEntity(
            id = "p_low",
            name = "كبل كهرباء",
            sku = "CB-1",
            categoryId = "c1",
            purchasePrice = 3.0,
            wholesalePrice = 4.0,
            retailPrice = 5.0,
            quantity = 1.0,
            minAlertQuantity = 5.0,
            createdBy = "u1"
        )
        val suggestion = LowStockReorderSuggestion(
            product = lowProd,
            effectiveThreshold = 5.0,
            suggestedOrderQty = 9.0,
            isOutOfStock = false
        )
        val supplier = SupplierEntity(id = "sup1", name = "مورد الشام", createdBy = "u1")
        var sharedText: String? = null

        composeRule.setContent {
            MamoAccountingTheme {
                LowStockPurchaseOrderDialog(
                    suggestions = listOf(suggestion),
                    suppliers = listOf(supplier),
                    exchangeRate = 13500.0,
                    prefs = AppPreferences(),
                    onDismiss = {},
                    onShareOverride = { sharedText = it }
                )
            }
        }
        composeRule.onNodeWithTag("po_supplier_sup1").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("purchase_order_share_btn").assertHeightIsAtLeast(48.dp).performClick()
        val capturedText = sharedText
        assertNotNull(capturedText)
        assertTrue(capturedText!!.contains("مورد الشام"))
        assertTrue(capturedText.contains("كبل كهرباء"))
    }

    @Test
    fun returnReceiptCard_andTotalsSummaryCard_displayActionsAndTotals() {
        val ret = ReturnEntity(
            id = "r1",
            returnNumber = 77,
            returnType = "SALE_RETURN",
            originalInvoiceId = "s1",
            partyName = "أحمد",
            productId = "p1",
            productName = "كماشة",
            quantity = 2.0,
            unitAmountUsd = 5.0,
            totalAmountUsd = 10.0,
            exchangeRateAtCreation = 13500.0,
            userId = "u1",
            userName = "المالك",
            createdBy = "u1"
        )
        var printed = false
        var sharedPdf = false

        composeRule.setContent {
            MamoAccountingTheme {
                InvoiceTotalsSummaryCard(
                    title = "فواتير المبيع",
                    totalCount = 70000,
                    loadedCount = 50,
                    totalUsd = 12345.0,
                    totalSyp = 166657500.0,
                    paidUsd = 10000.0,
                    remainingUsd = 2345.0,
                    profitUsd = 3000.0,
                    profitSyp = 40500000.0,
                    prefs = AppPreferences()
                )
                ColorCodedReturnCard(
                    ret = ret,
                    prefs = AppPreferences(),
                    onPrintThermal = { printed = true },
                    onSharePdf = { sharedPdf = true }
                )
            }
        }
        composeRule.onNodeWithText("70,000", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("return_receipt_print_btn_r1").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("return_receipt_pdf_btn_r1").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(printed)
        assertTrue(sharedPdf)
    }
}
