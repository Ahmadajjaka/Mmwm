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
import com.example.data.local.dao.SalesRangeSummaryRow
import com.example.data.local.dao.SupplierPurchaseSummaryRow
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.domain.engine.AnalyticsInsightsCalculator
import com.example.domain.model.DigitStyle
import com.example.ui.screens.StockMovementLoadMoreFooter
import com.example.ui.screens.reports.DebtAgingReportCard
import com.example.ui.screens.reports.MonthOverMonthComparisonCard
import com.example.ui.screens.reports.TopSuppliersSummaryCard
import com.example.ui.theme.MamoAccountingTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class ReportsAndMovementsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var db: MamoDatabase? = null

    @After
    fun tearDown() {
        db?.close()
        db = null
    }

    private fun buildDb(): MamoDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .allowMainThreadQueries()
            .build()
            .also { db = it }
    }

    @Test
    fun movementsPaged_filtersByQueryTypeDateAndLimit() = runBlocking {
        val database = buildDb()
        val invDao = database.inventoryDao()
        val now = System.currentTimeMillis()
        val tenDaysAgo = now - TimeUnit.DAYS.toMillis(10)

        invDao.insertCategory(
            CategoryEntity(id = "cat1", name = "براغي", createdBy = "u1")
        )
        invDao.insertProduct(
            ProductEntity(
                id = "p1",
                name = "برغي فولاذ",
                internalCode = "MM-000123",
                sku = "BRG-1",
                categoryId = "cat1",
                quantity = 50.0,
                purchasePrice = 1.0,
                retailPrice = 2.0,
                wholesalePrice = 1.5,
                createdBy = "u1"
            )
        )
        invDao.insertProduct(
            ProductEntity(
                id = "p2",
                name = "مطرقة ثقيلة",
                internalCode = "MM-000456",
                sku = "HMR-1",
                categoryId = "cat1",
                quantity = 20.0,
                purchasePrice = 5.0,
                retailPrice = 9.0,
                wholesalePrice = 7.5,
                createdBy = "u1"
            )
        )

        invDao.insertMovements(
            listOf(
                StockMovementEntity(
                    id = "m1",
                    productId = "p1",
                    productName = "برغي فولاذ",
                    movementType = "SALE",
                    quantityDelta = -2.0,
                    quantityBefore = 52.0,
                    quantityAfter = 50.0,
                    unitCostUsd = 1.0,
                    userId = "u1",
                    userName = "أحمد",
                    createdAt = now,
                    createdBy = "u1"
                ),
                StockMovementEntity(
                    id = "m2",
                    productId = "p1",
                    productName = "برغي فولاذ",
                    movementType = "PURCHASE",
                    quantityDelta = 10.0,
                    quantityBefore = 42.0,
                    quantityAfter = 52.0,
                    unitCostUsd = 1.0,
                    userId = "u1",
                    userName = "خالد",
                    createdAt = tenDaysAgo,
                    createdBy = "u1"
                ),
                StockMovementEntity(
                    id = "m3",
                    productId = "p2",
                    productName = "مطرقة ثقيلة",
                    movementType = "SALE_RETURN",
                    quantityDelta = 1.0,
                    quantityBefore = 19.0,
                    quantityAfter = 20.0,
                    unitCostUsd = 5.0,
                    userId = "u1",
                    userName = "سامي",
                    createdAt = now - 1000L,
                    createdBy = "u1"
                ),
                StockMovementEntity(
                    id = "m4",
                    productId = "p2",
                    productName = "مطرقة ثقيلة",
                    movementType = "STOCKTAKE_ADJUST",
                    quantityDelta = -1.0,
                    quantityBefore = 21.0,
                    quantityAfter = 20.0,
                    unitCostUsd = 5.0,
                    userId = "u1",
                    userName = "أحمد",
                    createdAt = now - 2000L,
                    createdBy = "u1"
                )
            )
        )

        // Limit pagination
        val firstTwo = invDao.observeMovementsPaged("", "ALL", 0L, 0L, 2).first()
        val totalAll = invDao.observeMovementsFilteredCount("", "ALL", 0L, 0L).first()
        assertEquals(2, firstTwo.size)
        assertEquals(4, totalAll)

        // Search by linked product internal code
        val byCode = invDao.observeMovementsPaged("MM-000123", "ALL", 0L, 0L, 50).first()
        assertEquals(2, byCode.size)

        // Filter by RETURN group
        val returns = invDao.observeMovementsPaged("", "RETURN", 0L, 0L, 50).first()
        assertEquals(listOf("m3"), returns.map { it.id })

        // Filter by date window (last 3 days)
        val recentCount = invDao.observeMovementsFilteredCount(
            "",
            "ALL",
            now - TimeUnit.DAYS.toMillis(3),
            now
        ).first()
        assertEquals(3, recentCount)
    }

    @Test
    fun topSuppliersSummary_aggregatesAndExcludesCancelledOrDeleted() = runBlocking {
        val database = buildDb()
        val dao = database.invoiceDao()
        val now = System.currentTimeMillis()

        dao.insertPurchaseInvoice(
            PurchaseInvoiceEntity(
                id = "pi1",
                invoiceNumber = 1,
                supplierId = "supA",
                supplierName = "شركة الأمل",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 500.0,
                totalUsd = 500.0,
                paidUsd = 300.0,
                remainingUsd = 200.0,
                paymentMethod = "CREDIT",
                paymentStatus = "PARTIAL",
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )
        dao.insertPurchaseInvoice(
            PurchaseInvoiceEntity(
                id = "pi2",
                invoiceNumber = 2,
                supplierId = "supA",
                supplierName = "شركة الأمل",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 250.0,
                totalUsd = 250.0,
                paidUsd = 250.0,
                remainingUsd = 0.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )
        dao.insertPurchaseInvoice(
            PurchaseInvoiceEntity(
                id = "pi3",
                invoiceNumber = 3,
                supplierId = "supB",
                supplierName = "مورد النور",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 300.0,
                totalUsd = 300.0,
                paidUsd = 100.0,
                remainingUsd = 200.0,
                paymentMethod = "CREDIT",
                paymentStatus = "PARTIAL",
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )
        dao.insertPurchaseInvoice(
            PurchaseInvoiceEntity(
                id = "pi_cancelled",
                invoiceNumber = 4,
                supplierId = "supB",
                supplierName = "مورد النور",
                exchangeRateAtCreation = 13000.0,
                subtotalUsd = 9999.0,
                totalUsd = 9999.0,
                paidUsd = 0.0,
                remainingUsd = 9999.0,
                paymentMethod = "CREDIT",
                paymentStatus = "UNPAID",
                isCancelled = true,
                userId = "u1",
                userName = "المالك",
                createdAt = now,
                createdBy = "u1"
            )
        )

        val rows = dao.getTopSuppliersSummaryOnce(10)
        assertEquals(2, rows.size)
        assertEquals("شركة الأمل", rows[0].supplierName)
        assertEquals(2, rows[0].invoiceCount)
        assertEquals(750.0, rows[0].totalPurchasedUsd, 0.001)
        assertEquals(200.0, rows[0].totalRemainingUsd, 0.001)

        assertEquals("مورد النور", rows[1].supplierName)
        assertEquals(1, rows[1].invoiceCount)
        assertEquals(300.0, rows[1].totalPurchasedUsd, 0.001)
    }

    @Test
    fun analyticsCalculator_computesMomAndDebtAgingCorrectly() {
        val current = SalesRangeSummaryRow(
            invoiceCount = 12,
            totalSalesUsd = 1200.0,
            totalPaidUsd = 1000.0,
            totalRemainingUsd = 200.0,
            totalCostUsd = 800.0,
            totalProfitUsd = 400.0,
            cashSalesUsd = 1000.0,
            creditSalesUsd = 200.0
        )
        val previous = SalesRangeSummaryRow(
            invoiceCount = 10,
            totalSalesUsd = 1000.0,
            totalPaidUsd = 900.0,
            totalRemainingUsd = 100.0,
            totalCostUsd = 700.0,
            totalProfitUsd = 300.0,
            cashSalesUsd = 900.0,
            creditSalesUsd = 100.0
        )
        val mom = AnalyticsInsightsCalculator.calculateMonthOverMonth(current, previous)
        assertEquals(200.0, mom.salesDeltaUsd, 0.001)
        assertEquals(20.0, mom.salesDeltaPercent ?: 0.0, 0.001)
        assertEquals(2, mom.invoiceDeltaCount)

        val zeroPrev = previous.copy(invoiceCount = 0, totalSalesUsd = 0.0, totalProfitUsd = 0.0)
        val newMom = AnalyticsInsightsCalculator.calculateMonthOverMonth(current, zeroPrev)
        assertNull(newMom.salesDeltaPercent)

        val now = System.currentTimeMillis()
        val debts = listOf(
            DebtEntity(
                id = "d1", partyType = "CUSTOMER", partyId = "c1", partyName = "عمر",
                originalAmountUsd = 100.0, remainingAmountUsd = 100.0,
                exchangeRateAtCreation = 13000.0, createdAt = now - TimeUnit.DAYS.toMillis(3), createdBy = "u1"
            ),
            DebtEntity(
                id = "d2", partyType = "CUSTOMER", partyId = "c2", partyName = "سعيد",
                originalAmountUsd = 250.0, remainingAmountUsd = 200.0,
                exchangeRateAtCreation = 13000.0, createdAt = now - TimeUnit.DAYS.toMillis(40), createdBy = "u1"
            ),
            DebtEntity(
                id = "d3", partyType = "CUSTOMER", partyId = "c3", partyName = "فؤاد",
                originalAmountUsd = 500.0, remainingAmountUsd = 500.0,
                exchangeRateAtCreation = 13000.0, createdAt = now - TimeUnit.DAYS.toMillis(75), createdBy = "u1"
            ),
            DebtEntity(
                id = "d_settled", partyType = "CUSTOMER", partyId = "c4", partyName = "مسدد",
                originalAmountUsd = 300.0, paidAmountUsd = 300.0, remainingAmountUsd = 0.0,
                status = "SETTLED", exchangeRateAtCreation = 13000.0, createdAt = now - TimeUnit.DAYS.toMillis(90), createdBy = "u1"
            )
        )
        val aging = AnalyticsInsightsCalculator.calculateDebtAging(debts, now, "CUSTOMER")
        assertEquals(3, aging.totalOpenCount)
        assertEquals(800.0, aging.totalOpenUsd, 0.001)
        assertEquals(2, aging.overdueOver30Count)
        assertEquals(700.0, aging.overdueOver30Usd, 0.001)
        assertEquals("فؤاد", aging.overdueDebtors.first().partyName)
        assertTrue(aging.overdueDebtors.first().oldestDays >= 74)
    }

    @Test
    fun analyticsCardsAndLoadMoreFooter_renderAndMeetTouchTargets() {
        val now = System.currentTimeMillis()
        val mom = AnalyticsInsightsCalculator.calculateMonthOverMonth(
            current = SalesRangeSummaryRow(15, 1500.0, 1200.0, 300.0, 900.0, 600.0, 1200.0, 300.0),
            previous = SalesRangeSummaryRow(10, 1000.0, 900.0, 100.0, 650.0, 350.0, 900.0, 100.0)
        )
        val aging = AnalyticsInsightsCalculator.calculateDebtAging(
            listOf(
                DebtEntity(
                    id = "d_old", partyType = "CUSTOMER", partyId = "c1", partyName = "مازن",
                    originalAmountUsd = 400.0, remainingAmountUsd = 400.0,
                    exchangeRateAtCreation = 13000.0, createdAt = now - TimeUnit.DAYS.toMillis(45), createdBy = "u1"
                )
            ),
            now
        )
        val suppliers = listOf(
            SupplierPurchaseSummaryRow("sup1", "sup1", "مؤسسة الريادة", 5, 2200.0, 1500.0, 700.0, now)
        )
        var loadMoreClicked = false

        composeRule.setContent {
            MamoAccountingTheme {
                androidx.compose.foundation.layout.Column {
                    MonthOverMonthComparisonCard(comparison = mom, digitStyle = DigitStyle.ENGLISH, canViewProfits = true)
                    DebtAgingReportCard(summary = aging, digitStyle = DigitStyle.ENGLISH)
                    TopSuppliersSummaryCard(suppliers = suppliers, digitStyle = DigitStyle.ENGLISH)
                    StockMovementLoadMoreFooter(
                        loadedCount = 50,
                        totalCount = 140,
                        pageSize = 50,
                        digits = DigitStyle.ENGLISH,
                        onLoadMore = { loadMoreClicked = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("mom_comparison_card").assertIsDisplayed()
        composeRule.onNodeWithTag("debt_aging_report_card").assertIsDisplayed()
        composeRule.onNodeWithTag("debt_aging_overdue_alert").assertIsDisplayed()
        composeRule.onNodeWithTag("top_suppliers_summary_card").assertIsDisplayed()
        composeRule.onNodeWithText("مؤسسة الريادة").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_movements_load_more_btn")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(loadMoreClicked)
    }
}
