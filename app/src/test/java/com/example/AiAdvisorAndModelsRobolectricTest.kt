package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.LocalAdvisorCoordinator
import com.example.core.ai.LocalLlmCatalog
import com.example.core.ai.LocalLlmManager
import com.example.core.ai.LocalLlmRuntimeState
import com.example.core.ai.ManagedLlmModelItem
import com.example.core.ai.ModelInstallState
import com.example.core.ai.ModelTier
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.backup.BackupManager
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.AdvisorMessageEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.DatabaseRagGroundingEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SaleCartItem
import com.example.domain.model.SalePriceMode
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LocalAiAdvisorScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.LocalSmartAdvisorUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AiAdvisorAndModelsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var authRepo: AuthRepository
    private lateinit var invRepo: InventoryRepository
    private lateinit var txRepo: TransactionRepository
    private lateinit var backupManager: BackupManager
    private lateinit var llmManager: LocalLlmManager
    private lateinit var ragEngine: DatabaseRagGroundingEngine
    private lateinit var coordinator: LocalAdvisorCoordinator

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        context.deleteDatabase("migration_v3_test.db")
        File(context.filesDir, "llm_models").deleteRecursively()

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        prefsRepo = PreferencesRepository(context)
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
        backupManager = BackupManager(
            context = context,
            db = db,
            systemDao = db.systemDao(),
            preferencesRepository = prefsRepo
        )
        llmManager = LocalLlmManager(
            context = context,
            preferencesRepository = prefsRepo
        )
        ragEngine = DatabaseRagGroundingEngine(
            inventoryDao = db.inventoryDao(),
            partyDao = db.partyDao(),
            invoiceDao = db.invoiceDao(),
            financeDao = db.financeDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            userDao = db.userDao()
        )
        coordinator = LocalAdvisorCoordinator(
            localLlmManager = llmManager,
            databaseRagGroundingEngine = ragEngine,
            systemDao = db.systemDao(),
            inventoryDao = db.inventoryDao(),
            inventoryRepository = invRepo,
            transactionRepository = txRepo,
            preferencesRepository = prefsRepo
        )
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
        context.deleteDatabase("migration_v3_test.db")
        File(context.filesDir, "llm_models").deleteRecursively()
    }

    @Test
    fun `room MIGRATION_3_4 preserves v3 store data and creates advisor_messages table`() {
        val dbName = "migration_v3_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS products (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
                        db.execSQL("INSERT INTO products (id, name) VALUES ('prod-v3', 'مفك نجمة')")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        MamoDatabase.MIGRATION_3_4.migrate(sqliteDb)

        sqliteDb.query("SELECT COUNT(*) FROM products WHERE id = 'prod-v3'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        sqliteDb.execSQL(
            """
            INSERT INTO advisor_messages (id, isUser, messageText, modelId, modelName, groundingSummary, isLocalLlm, durationMs, createdAt, updatedAt, createdBy, isDeleted)
            VALUES ('m1', 1, 'كم المبيعات؟', 'sql-instant', 'المحلل', 'ملخص', 0, 10, 1000, 1000, 'SYSTEM', 0)
            """.trimIndent()
        )
        sqliteDb.query("SELECT messageText FROM advisor_messages WHERE id = 'm1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("كم المبيعات؟", c.getString(0))
        }
        helper.close()
    }

    @Test
    fun `DatabaseRagGroundingEngine searches across 1200 plus items and parties and enforces worker permissions`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد المامو", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id
        val now = System.currentTimeMillis()

        val bulkProducts = (1..1200).map { i ->
            ProductEntity(
                id = "bulk-$i",
                name = if (i == 987) "صاروخ جلخ بوش أصلي" else "أداة خردوات رقم $i",
                sku = "SKU-$i",
                barcode = "629555$i",
                categoryId = catId,
                retailUnit = "قطعة",
                wholesaleUnit = "صندوق",
                unitsPerWholesale = 5.0,
                purchasePrice = 42.5,
                purchaseCurrency = "USD",
                wholesalePrice = 52.0,
                wholesaleCurrency = "USD",
                retailPrice = 60.0,
                retailCurrency = "USD",
                quantity = if (i <= 10) 1.0 else 18.0,
                minAlertQuantity = 4.0,
                createdBy = admin.id
            )
        }
        bulkProducts.chunked(400).forEach { db.inventoryDao().insertProducts(it) }

        val customer = CustomerEntity(
            id = "cust-1",
            name = "مقاولات الشام الحديثة",
            phone = "0999111222",
            currentBalanceUsd = 450.0,
            createdBy = admin.id
        )
        db.partyDao().insertCustomer(customer)
        val supplier = SupplierEntity(
            id = "sup-1",
            name = "مستورد بوش الإقليمي",
            phone = "0988777666",
            currentBalanceUsd = 320.0,
            createdBy = admin.id
        )
        db.partyDao().insertSupplier(supplier)
        db.financeDao().insertDebt(
            DebtEntity(
                partyType = "CUSTOMER",
                partyId = customer.id,
                partyName = customer.name,
                originalAmountUsd = 450.0,
                remainingAmountUsd = 450.0,
                exchangeRateAtCreation = 13500.0,
                dueDateAt = now + TimeUnit.DAYS.toMillis(2),
                status = "OPEN",
                createdBy = admin.id
            )
        )

        // 1. Admin query matching product + customer + supplier
        val adminGrounding = ragEngine.buildGroundingContext(
            question = "كم سعر ومتوفر صاروخ بوش وهل يوجد دين على مقاولات الشام؟",
            report = null,
            digitStyle = DigitStyle.ENGLISH,
            canViewProfits = true,
            canViewCostPrice = true
        )
        assertTrue(adminGrounding.matchedProductsCount >= 1)
        assertTrue(adminGrounding.matchedCustomersCount >= 1)
        assertTrue(adminGrounding.structuredPromptContext.contains("صاروخ جلخ بوش أصلي"))
        assertTrue(adminGrounding.structuredPromptContext.contains("مقاولات الشام الحديثة"))
        assertTrue(adminGrounding.structuredPromptContext.contains("شراء=42.5"))
        assertTrue(adminGrounding.structuredPromptContext.contains("قيمة المخزون بالتكلفة"))

        // 2. Worker without profit/cost permissions must NOT receive cost prices
        val workerGrounding = ragEngine.buildGroundingContext(
            question = "كم سعر ومتوفر صاروخ بوش؟",
            report = null,
            digitStyle = DigitStyle.ENGLISH,
            canViewProfits = false,
            canViewCostPrice = false
        )
        assertTrue(workerGrounding.structuredPromptContext.contains("صاروخ جلخ بوش أصلي"))
        assertFalse(workerGrounding.structuredPromptContext.contains("شراء=42.5"))
        assertFalse(workerGrounding.structuredPromptContext.contains("قيمة المخزون بالتكلفة"))
        assertTrue(workerGrounding.structuredPromptContext.contains("لا يملك صلاحية"))
    }

    @Test
    fun `LocalLlmManager validates GGUF magic header imports custom model deletes safely and survives store data wipe`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد المامو", "1234", 13500.0, false, null).getOrThrow()

        // Verify 3 preset tiers exist
        assertEquals(3, LocalLlmCatalog.builtInModels.size)
        assertEquals(ModelTier.LITE, LocalLlmCatalog.builtInModels[0].tier)
        assertEquals(ModelTier.BALANCED, LocalLlmCatalog.builtInModels[1].tier)
        assertEquals(ModelTier.STRONG, LocalLlmCatalog.builtInModels[2].tier)

        // 1. Reject invalid file without GGUF magic header
        val badFile = File(context.cacheDir, "invalid.gguf").apply {
            writeBytes("NOT_GGUF_DATA_123456".toByteArray())
        }
        val badResult = llmManager.importCustomGguf(Uri.fromFile(badFile), "invalid.gguf")
        assertTrue("Non-GGUF file should fail validation", badResult.isFailure)

        // 2. Accept valid GGUF magic header file
        val validBytes = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) +
            ByteArray(2048) { 0x1A }
        val goodFile = File(context.cacheDir, "my-arabic-model.gguf").apply {
            writeBytes(validBytes)
        }
        val goodResult = llmManager.importCustomGguf(Uri.fromFile(goodFile), "my-arabic-model.gguf")
        assertTrue("Valid GGUF header file should import", goodResult.isSuccess)
        val importedSpec = goodResult.getOrThrow()

        val modelsAfterImport = llmManager.modelsState.first()
        val importedItem = modelsAfterImport.firstOrNull { it.spec.id == importedSpec.id }
        assertTrue(importedItem?.installState is ModelInstallState.Downloaded)

        // 3. Persist an advisor message and verify clearLocalStoreDataPreservingAuth clears chat DB but keeps GGUF model file!
        db.systemDao().insertAdvisorMessage(
            AdvisorMessageEntity(isUser = true, messageText = "اختبار استعلام")
        )
        assertEquals(1, db.systemDao().getRecentAdvisorMessagesOnce(10).size)

        backupManager.clearLocalStoreDataPreservingAuth(admin.id, admin.name).getOrThrow()
        assertEquals(0, db.systemDao().getRecentAdvisorMessagesOnce(10).size)
        val storedModelFile = File(llmManager.getModelsDirectory(), importedSpec.fileName)
        assertTrue("Downloaded/imported GGUF model file must NOT be wiped with store reset", storedModelFile.exists())

        // 4. Delete custom model frees disk & removes catalog entry
        llmManager.deleteModel(importedSpec.id).getOrThrow()
        assertFalse(storedModelFile.exists())
        assertTrue(llmManager.modelsState.first().none { it.spec.id == importedSpec.id })
    }

    @Test
    fun `LocalAdvisorCoordinator persists offline grounded Q&A into SQLite when no LLM downloaded`() = runTest {
        val admin = authRepo.setupSingleAdmin("أحمد المامو", "1234", 13500.0, false, null).getOrThrow()
        val catId = db.inventoryDao().getCategoriesOnce().first().id
        val product = ProductEntity(
            name = "مطرقة حديد",
            sku = "HAM-10",
            categoryId = catId,
            purchasePrice = 5.0,
            wholesalePrice = 7.0,
            retailPrice = 9.0,
            quantity = 12.0,
            minAlertQuantity = 3.0,
            createdBy = admin.id
        )
        invRepo.saveProduct(product, isNew = true, userId = admin.id, userName = admin.name).getOrThrow()
        txRepo.completeSale(
            cartItems = listOf(
                SaleCartItem(
                    productId = product.id,
                    productName = product.name,
                    sku = product.sku,
                    unitName = "قطعة",
                    quantity = 2.0,
                    availableQuantity = 12.0,
                    unitPrice = 9.0,
                    priceCurrency = CurrencyCode.USD,
                    costPriceInUsd = 5.0,
                    costPriceOriginal = 5.0,
                    costCurrency = CurrencyCode.USD,
                    isWholesale = false
                )
            ),
            customerId = null,
            customerName = "عميل نقدي",
            salePriceMode = SalePriceMode.RETAIL,
            displayCurrency = CurrencyCode.USD,
            paymentMethod = PaymentMethodType.CASH,
            paidAmountInDisplayCurrency = 18.0,
            invoiceDiscountInDisplayCurrency = 0.0,
            notes = null,
            userId = admin.id,
            userName = admin.name
        ).getOrThrow()

        val result = coordinator.askQuestion(
            rawQuestion = "ما حالة المبيعات وما سعر مطرقة حديد؟",
            reportOverride = null,
            digitStyle = DigitStyle.ENGLISH,
            canViewProfits = true,
            canViewCostPrice = true
        )
        assertTrue(result.isSuccess)
        val savedMessages = db.systemDao().observeAdvisorMessages().first()
        assertEquals(2, savedMessages.size)
        assertTrue(savedMessages[0].isUser)
        assertFalse(savedMessages[1].isUser)
        assertTrue(savedMessages[1].messageText.contains("مطرقة حديد"))
        assertTrue(savedMessages[1].groundingSummary.isNotBlank())

        coordinator.clearHistory()
        assertEquals(0, db.systemDao().observeAdvisorMessages().first().size)
    }

    @Test
    fun `Compose UI shows Dashboard AI shortcut`() {
        var openedAdvisorFromDashboard = false
        var openedModelsFromDashboard = false

        val session = ActiveSession(
            user = UserEntity(
                id = "u-admin",
                name = "أحمد المامو",
                role = "ADMIN",
                pinHash = "hash",
                pinSalt = "salt",
                permissionsJson = "{}",
                createdBy = "SYSTEM"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        composeRule.setContent {
            MamoAccountingTheme {
                DashboardScreen(
                    uiState = DashboardUiState(isLoading = false),
                    session = session,
                    prefs = AppPreferences(),
                    isBusy = false,
                    pdfGenerator = PdfInvoiceGenerator(context),
                    onUpdateRate = { _, _ -> },
                    onRefreshSqlite = {},
                    onLocalBackup = {},
                    onOpenRestoreScreen = {},
                    onNavigateToPos = {},
                    onExportCsv = { _, _ -> },
                    activeAiModelName = LocalLlmCatalog.builtInModels.first().name,
                    downloadedAiModelsCount = 1,
                    onOpenAiAdvisor = { openedAdvisorFromDashboard = true },
                    onOpenAiModelManager = { openedModelsFromDashboard = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasTestTag("dashboard_ai_advisor_btn"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_ai_advisor_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("dashboard_ai_models_btn").assertIsDisplayed().performClick()
        assertTrue(openedAdvisorFromDashboard)
        assertTrue(openedModelsFromDashboard)
    }

    @Test
    fun `Compose UI shows LocalAiAdvisorScreen Model Manager 3-tier cards`() {
        var sentQuestionText = ""
        var requestedDownloadId = ""

        val sampleModels = LocalLlmCatalog.builtInModels.mapIndexed { idx, spec ->
            ManagedLlmModelItem(
                spec = spec,
                installState = if (idx == 0) ModelInstallState.Downloaded(417_000_000L) else ModelInstallState.NotDownloaded,
                isSelected = idx == 0,
                isLoadedInMemory = false
            )
        }

        composeRule.setContent {
            MamoAccountingTheme {
                LocalAiAdvisorScreen(
                    uiState = LocalSmartAdvisorUiState(
                        messages = listOf(
                            AdvisorMessageEntity(
                                id = "m1",
                                isUser = false,
                                messageText = "صافي المبيعات اليوم 120$",
                                modelName = LocalLlmCatalog.builtInModels[0].name,
                                groundingSummary = "تم الفحص المباشر: ملخص 10 أصناف"
                            )
                        ),
                        models = sampleModels,
                        runtime = LocalLlmRuntimeState(
                            activeModelId = LocalLlmCatalog.MODEL_ID_LITE,
                            activeModelName = LocalLlmCatalog.builtInModels[0].name,
                            deviceTotalRamGb = 6.0,
                            freeStorageGb = 24.0
                        )
                    ),
                    initialShowModelManager = false,
                    onBack = {},
                    onSendQuestion = { sentQuestionText = it },
                    onStopGeneration = {},
                    onClearChat = {},
                    onDownloadModel = { requestedDownloadId = it },
                    onCancelDownload = {},
                    onActivateModel = {},
                    onUnloadModel = {},
                    onDeleteModel = {},
                    onSetThreads = {},
                    onImportCustomGguf = {},
                    onClearStatusMessage = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("صافي المبيعات اليوم 120$").assertIsDisplayed()
        composeRule.onNodeWithTag("advisor_standalone_input").performTextInput("كم الديون المفتوحة؟")
        composeRule.onNodeWithTag("advisor_standalone_send_btn").performClick()
        assertEquals("كم الديون المفتوحة؟", sentQuestionText)

        composeRule.onNodeWithTag("advisor_open_models_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("llm_import_custom_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("llm_model_card_${LocalLlmCatalog.MODEL_ID_LITE}").assertIsDisplayed()
        composeRule.onNodeWithTag("llm_models_lazy_column")
            .performScrollToNode(hasTestTag("llm_download_${LocalLlmCatalog.MODEL_ID_BALANCED}"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("llm_download_${LocalLlmCatalog.MODEL_ID_BALANCED}").performClick()
        assertEquals(LocalLlmCatalog.MODEL_ID_BALANCED, requestedDownloadId)
    }
}
