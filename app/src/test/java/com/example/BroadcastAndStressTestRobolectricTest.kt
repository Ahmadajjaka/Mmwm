package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.notifications.LocalAlertNotifier
import com.example.data.local.MamoDatabase
import com.example.data.local.StressTestCounts
import com.example.data.local.StressTestManager
import com.example.data.local.StressTestPreset
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AppBroadcast
import com.example.data.repository.BroadcastRepository
import com.example.data.repository.BroadcastSeverity
import com.example.domain.engine.LocalPriceSuggestionEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.ProfitFormulaMode
import com.example.ui.components.StressTestAdminSection
import com.example.ui.screens.ProductEditorDialog
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.StressTestUiState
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
class BroadcastAndStressTestRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var db: MamoDatabase? = null

    @After
    fun tearDown() {
        db?.close()
        db = null
    }

    @Test
    fun ensureChannels_registersHighImportanceOwnerBroadcastChannel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LocalAlertNotifier.ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        val channel = nm?.getNotificationChannel(LocalAlertNotifier.CHANNEL_OWNER_BROADCASTS)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel?.importance)
    }

    @Test
    fun processAndNotifyNewBroadcasts_deduplicatesAndCapsFirstInstallFlood() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(BroadcastRepository.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val noop = LocalAlertNotifier.noop()
        val now = System.currentTimeMillis()
        val oldTime = now - TimeUnit.DAYS.toMillis(30)

        val initialBatch = listOf(
            AppBroadcast(id = "bc_new", title = "تحديث هام", message = "رسالة جديدة", severity = BroadcastSeverity.IMPORTANT, createdAtMillis = now),
            AppBroadcast(id = "bc_recent_2", title = "تحديث 2", message = "رسالة أخرى", severity = BroadcastSeverity.INFO, createdAtMillis = now - 10_000),
            AppBroadcast(id = "bc_old", title = "قديم", message = "رسالة قديمة", severity = BroadcastSeverity.INFO, createdAtMillis = oldTime)
        )

        val firstCount = BroadcastRepository.processAndNotifyNewBroadcastsWithPrefs(prefs, noop, initialBatch, nowMillis = now)
        assertEquals(1, firstCount)

        val secondCount = BroadcastRepository.processAndNotifyNewBroadcastsWithPrefs(prefs, noop, initialBatch, nowMillis = now)
        assertEquals(0, secondCount)

        val updatedBatch = listOf(
            AppBroadcast(id = "bc_latest", title = "تنبيه جديد", message = "ميزة جديدة وصلت", severity = BroadcastSeverity.WARNING, createdAtMillis = now + 1_000)
        ) + initialBatch
        val thirdCount = BroadcastRepository.processAndNotifyNewBroadcastsWithPrefs(prefs, noop, updatedBatch, nowMillis = now + 1_000)
        assertEquals(1, thirdCount)
        val tracked = prefs.getStringSet(BroadcastRepository.KEY_NOTIFIED_IDS, emptySet()).orEmpty()
        assertTrue("bc_latest" in tracked)
    }

    @Test
    fun stressTestManager_insertsAndClearsOnlyStressRowsKeepingRealData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .allowMainThreadQueries()
            .build()
        db = database

        database.inventoryDao().insertCategory(
            CategoryEntity(id = "real_cat", name = "قسم حقيقي", createdBy = "REAL_ADMIN")
        )
        database.inventoryDao().insertProduct(
            ProductEntity(
                id = "real_prod",
                name = "مفك أصلي",
                sku = "REAL-1",
                internalCode = "MM-REAL001",
                categoryId = "real_cat",
                purchasePrice = 5.0,
                wholesalePrice = 7.0,
                retailPrice = 9.0,
                quantity = 12.0,
                createdBy = "REAL_ADMIN"
            )
        )
        database.invoiceDao().insertSalesInvoice(
            SalesInvoiceEntity(
                id = "real_inv",
                invoiceNumber = 1001L,
                exchangeRateAtCreation = 13500.0,
                subtotalUsd = 9.0,
                totalUsd = 9.0,
                paidUsd = 9.0,
                remainingUsd = 0.0,
                totalCostUsd = 5.0,
                totalProfitUsd = 4.0,
                paymentMethod = "CASH",
                paymentStatus = "PAID",
                userId = "u1",
                userName = "المدير",
                createdBy = "REAL_ADMIN"
            )
        )

        val rollupEngine = com.example.data.local.DailySummaryRollupEngine(
            database = database,
            invoiceDao = database.invoiceDao(),
            financeDao = database.financeDao(),
            exchangeRateDao = database.exchangeRateDao()
        )
        val manager = StressTestManager(database, rollupEngine, context)
        val bench = manager.runStressTest(StressTestPreset.LIGHT) { }
        assertTrue(bench.totalSalesUsd > 0.0)

        val afterRun = manager.getCurrentCounts()
        assertEquals(StressTestPreset.LIGHT.productCount, afterRun.stressProducts)
        assertEquals(StressTestPreset.LIGHT.invoiceCount, afterRun.stressInvoices)
        assertEquals(StressTestPreset.LIGHT.productCount + 1, afterRun.totalProductsInDb)
        assertEquals(StressTestPreset.LIGHT.invoiceCount + 1, afterRun.totalInvoicesInDb)

        val afterClean = manager.clearStressTestData()
        assertEquals(0, afterClean.stressProducts)
        assertEquals(0, afterClean.stressInvoices)
        assertEquals(0, afterClean.stressInvoiceItems)
        assertEquals(1, afterClean.totalProductsInDb)
        assertEquals(1, afterClean.totalInvoicesInDb)
        assertNotNull(database.inventoryDao().getProductById("real_prod"))
        assertNotNull(database.invoiceDao().getSalesInvoiceById("real_inv"))
    }

    @Test
    fun stressTestAdminSection_rendersPresetsEnforces48dpAndConfirmsClear() {
        var selectedPreset: StressTestPreset? = null
        var startedPreset: StressTestPreset? = null
        var cleared = false

        val state = StressTestUiState(
            selectedPreset = StressTestPreset.FULL,
            counts = StressTestCounts(
                stressProducts = 5000,
                stressInvoices = 70000,
                stressInvoiceItems = 70000,
                totalProductsInDb = 5005,
                totalInvoicesInDb = 70020,
                dbSizeBytes = 24L * 1024L * 1024L
            )
        )

        composeRule.setContent {
            MamoAccountingTheme {
                StressTestAdminSection(
                    uiState = state,
                    onSelectPreset = { selectedPreset = it },
                    onStartTest = { startedPreset = it },
                    onCancelRun = {},
                    onRunBenchmarks = {},
                    onClearStressData = { cleared = true }
                )
            }
        }

        composeRule.onNodeWithTag("stress_preset_full").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(StressTestPreset.FULL, selectedPreset)

        composeRule.onNodeWithTag("stress_test_start_btn").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(StressTestPreset.FULL, startedPreset)

        composeRule.onNodeWithTag("stress_test_clear_btn").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("stress_test_clear_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("stress_test_clear_confirm_btn").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(cleared)
    }

    @Test
    fun localPriceSuggestionEngine_learnsFromStoreHistoryAndFallsBackCleanly() {
        val storeItems = listOf(
            ProductEntity(
                id = "p1", name = "برغي فولاذ 6 مم", sku = "S1", internalCode = "MM-1",
                categoryId = "cat_fasteners", purchasePrice = 10.0, wholesalePrice = 12.0, retailPrice = 14.0, createdBy = "U"
            ),
            ProductEntity(
                id = "p2", name = "برغي خشب 4 سم", sku = "S2", internalCode = "MM-2",
                categoryId = "cat_fasteners", purchasePrice = 20.0, wholesalePrice = 24.0, retailPrice = 28.0, createdBy = "U"
            )
        )

        val learned = LocalPriceSuggestionEngine.suggestPrices(
            productName = "برغي مجلفن 8 مم",
            categoryId = "cat_fasteners",
            categoryName = "براغي ومثبتات",
            purchasePrice = 10.0,
            purchaseCurrency = CurrencyCode.USD,
            retailCurrency = CurrencyCode.USD,
            wholesaleCurrency = CurrencyCode.USD,
            exchangeRate = 13500.0,
            referenceProducts = storeItems,
            profitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST
        )
        assertNotNull(learned)
        assertEquals(2, learned!!.matchedStoreItemsCount)
        assertTrue(learned.recommended.retailPrice >= learned.recommended.wholesalePrice)
        assertTrue(learned.recommended.wholesalePrice >= 10.0)

        val fallback = LocalPriceSuggestionEngine.suggestPrices(
            productName = "دريل لاسلكي",
            categoryId = "cat_empty",
            categoryName = "معدات كهربائية",
            purchasePrice = 50.0,
            purchaseCurrency = CurrencyCode.USD,
            retailCurrency = CurrencyCode.USD,
            wholesaleCurrency = CurrencyCode.USD,
            exchangeRate = 13500.0,
            referenceProducts = emptyList(),
            profitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST
        )
        assertNotNull(fallback)
        assertEquals(0, fallback!!.matchedStoreItemsCount)
        assertTrue(fallback.recommended.retailPrice > fallback.recommended.wholesalePrice)
    }

    @Test
    fun productEditorDialog_showsSideBySidePricesAndAppliesLocalAiSuggestion() {
        var savedProduct: ProductEntity? = null
        val categories = listOf(CategoryEntity(id = "cat1", name = "براغي ومثبتات", createdBy = "U"))
        composeRule.setContent {
            MamoAccountingTheme {
                ProductEditorDialog(
                    initial = null,
                    categories = categories,
                    rate = 13500.0,
                    prefs = AppPreferences(),
                    onSave = { prod, _ -> savedProduct = prod },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("product_purchase_price_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("product_retail_price_input").assertIsDisplayed()
        composeRule.onNodeWithTag("product_wholesale_price_input").assertIsDisplayed()

        composeRule.onNodeWithTag("product_name_input").performScrollTo().performTextInput("برغي فولاذ")
        composeRule.onNodeWithTag("product_purchase_price_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("product_purchase_price_input").performTextInput("10")

        composeRule.onNodeWithTag("product_ai_suggest_price_btn").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("product_ai_suggestion_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("product_ai_apply_price_btn").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("product_save_btn").performClick()

        assertNotNull(savedProduct)
        assertTrue((savedProduct?.retailPrice ?: 0.0) > 10.0)
        assertTrue((savedProduct?.wholesalePrice ?: 0.0) > 10.0)
        assertTrue((savedProduct?.retailPrice ?: 0.0) >= (savedProduct?.wholesalePrice ?: 0.0))
    }
}
