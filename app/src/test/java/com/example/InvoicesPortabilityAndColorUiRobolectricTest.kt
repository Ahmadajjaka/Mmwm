package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.backup.InvoicesOnlyImportMode
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonExportScope
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.screens.BackupAndRestoreScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.BackofficeUiState
import com.example.ui.viewmodel.DashboardUiState
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class InvoicesPortabilityAndColorUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var backupManager: BackupManager
    private lateinit var portabilityManager: JsonDatabasePortabilityManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        val prefsRepo = PreferencesRepository(context)
        backupManager = BackupManager(context, db, db.systemDao(), prefsRepo)

        portabilityManager = JsonDatabasePortabilityManager(
            context = context,
            db = db,
            userDao = db.userDao(),
            systemDao = db.systemDao(),
            exchangeRateDao = db.exchangeRateDao(),
            inventoryDao = db.inventoryDao(),
            partyDao = db.partyDao(),
            invoiceDao = db.invoiceDao(),
            financeDao = db.financeDao(),
            comprehensiveDao = db.comprehensiveAccountingDao(),
            backupManager = backupManager
        )
    }

    @After
    fun tearDown() {
        runCatching { if (db.isOpen) db.close() }
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun `invoices-only export includes only invoice ecosystem and catalog-only export includes only categories and products`() = runTest {
        val now = System.currentTimeMillis()
        db.userDao().upsertUsers(
            listOf(UserEntity("u-admin", "مدير", UserRole.ADMIN.name, "s", "h", "{}"))
        )
        db.exchangeRateDao().insertRate(
            ExchangeRateEntity(
                id = "rate-1",
                dateKey = "2026-01-01",
                usdToSypRate = 15000.0,
                note = "سعر اليوم",
                createdAt = now,
                updatedAt = now,
                createdBy = "u-admin"
            )
        )
        db.inventoryDao().insertCategory(
            CategoryEntity(id = "cat-1", name = "براغي ومسامير", createdAt = now, updatedAt = now, createdBy = "u-admin")
        )
        db.inventoryDao().insertCategory(
            CategoryEntity(id = "cat-2", name = "مفاتيح", createdAt = now, updatedAt = now, createdBy = "u-admin")
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "prod-1",
                name = "برغي 10",
                sku = "HW-10",
                internalCode = "MM-TEST-10",
                categoryId = "cat-1",
                purchasePrice = 1.0,
                wholesalePrice = 1.5,
                retailPrice = 2.0,
                quantity = 50.0,
                createdAt = now,
                updatedAt = now,
                createdBy = "u-admin"
            )
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "prod-2",
                name = "مفتاح إنجليزي",
                sku = "HW-20",
                internalCode = "MM-TEST-20",
                categoryId = "cat-2",
                purchasePrice = 3.0,
                wholesalePrice = 5.0,
                retailPrice = 6.0,
                quantity = 20.0,
                createdAt = now,
                updatedAt = now,
                createdBy = "u-admin"
            )
        )
        db.partyDao().insertCustomer(
            CustomerEntity(id = "cust-1", name = "سامي الحسن", phone = "0911111", createdAt = now, updatedAt = now, createdBy = "u-admin")
        )
        db.partyDao().insertCustomer(
            CustomerEntity(id = "cust-unused", name = "زبون بلا فواتير", phone = "0922222", createdAt = now, updatedAt = now, createdBy = "u-admin")
        )
        db.partyDao().insertSupplier(
            SupplierEntity(id = "sup-1", name = "مؤسسة الفجر", phone = "0933333", createdAt = now, updatedAt = now, createdBy = "u-admin")
        )
        db.financeDao().insertExpense(
            ExpenseEntity(
                id = "exp-1",
                category = "كهرباء",
                amountOriginal = 25.0,
                currency = "USD",
                exchangeRateAtCreation = 15000.0,
                amountUsd = 25.0,
                note = "فاتورة كهرباء",
                createdAt = now,
                updatedAt = now,
                createdBy = "u-admin"
            )
        )

        // Cash sale + Installment sale + Debt sale + Purchase + Return + Linked Payment/Debt
        db.invoiceDao().upsertSalesInvoices(
            listOf(
                SalesInvoiceEntity(
                    id = "inv-cash", invoiceNumber = 101, customerId = "cust-1", customerName = "سامي الحسن",
                    displayCurrency = "USD", exchangeRateAtCreation = 15000.0, subtotalUsd = 10.0, discountUsd = 0.0,
                    totalUsd = 10.0, paidUsd = 10.0, remainingUsd = 0.0, totalCostUsd = 5.0, totalProfitUsd = 5.0,
                    paymentMethod = "CASH", paymentStatus = "PAID", userId = "u-admin", userName = "مدير",
                    createdAt = now, updatedAt = now, createdBy = "u-admin"
                ),
                SalesInvoiceEntity(
                    id = "inv-inst", invoiceNumber = 102, customerId = "cust-1", customerName = "سامي الحسن",
                    displayCurrency = "USD", exchangeRateAtCreation = 15000.0, subtotalUsd = 20.0, discountUsd = 0.0,
                    totalUsd = 20.0, paidUsd = 8.0, remainingUsd = 12.0, totalCostUsd = 10.0, totalProfitUsd = 10.0,
                    paymentMethod = "PARTIAL", paymentStatus = "PARTIAL", userId = "u-admin", userName = "مدير",
                    createdAt = now, updatedAt = now, createdBy = "u-admin"
                ),
                SalesInvoiceEntity(
                    id = "inv-debt", invoiceNumber = 103, customerId = "cust-1", customerName = "سامي الحسن",
                    displayCurrency = "USD", exchangeRateAtCreation = 15000.0, subtotalUsd = 30.0, discountUsd = 0.0,
                    totalUsd = 30.0, paidUsd = 0.0, remainingUsd = 30.0, totalCostUsd = 15.0, totalProfitUsd = 15.0,
                    paymentMethod = "CREDIT", paymentStatus = "UNPAID", userId = "u-admin", userName = "مدير",
                    createdAt = now, updatedAt = now, createdBy = "u-admin"
                )
            )
        )
        db.invoiceDao().insertSalesInvoiceItems(
            listOf(
                SalesInvoiceItemEntity("si-1", "inv-cash", "prod-1", "برغي 10", "قطعة", 5.0, 2.0, "USD", 2.0, 1.0, 0.0, 10.0, 5.0, now, now, "u-admin"),
                SalesInvoiceItemEntity("si-2", "inv-inst", "prod-1", "برغي 10", "قطعة", 10.0, 2.0, "USD", 2.0, 1.0, 0.0, 20.0, 10.0, now, now, "u-admin"),
                SalesInvoiceItemEntity("si-3", "inv-debt", "prod-1", "برغي 10", "قطعة", 15.0, 2.0, "USD", 2.0, 1.0, 0.0, 30.0, 15.0, now, now, "u-admin")
            )
        )
        db.invoiceDao().upsertPurchaseInvoices(
            listOf(
                PurchaseInvoiceEntity(
                    id = "pur-1", invoiceNumber = 201, supplierId = "sup-1", supplierName = "مؤسسة الفجر",
                    displayCurrency = "USD", exchangeRateAtCreation = 15000.0, subtotalUsd = 50.0, discountUsd = 0.0,
                    totalUsd = 50.0, paidUsd = 20.0, remainingUsd = 30.0, paymentMethod = "PARTIAL", paymentStatus = "PARTIAL",
                    userId = "u-admin", userName = "مدير", createdAt = now, updatedAt = now, createdBy = "u-admin"
                )
            )
        )
        db.invoiceDao().insertPurchaseInvoiceItems(
            listOf(
                PurchaseInvoiceItemEntity("pi-1", "pur-1", "prod-2", "مفتاح إنجليزي", "قطعة", 10.0, 5.0, "USD", 5.0, 50.0, now, now, "u-admin")
            )
        )
        db.invoiceDao().upsertReturns(
            listOf(
                ReturnEntity(
                    id = "ret-1", returnNumber = 3001, returnType = "SALE_RETURN", originalInvoiceId = "inv-cash",
                    partyId = "cust-1", partyName = "سامي الحسن", productId = "prod-1", productName = "برغي 10",
                    quantity = 1.0, unitAmountUsd = 2.0, totalAmountUsd = 2.0, exchangeRateAtCreation = 15000.0,
                    reason = "تلف", userId = "u-admin", userName = "مدير", createdAt = now, updatedAt = now, createdBy = "u-admin"
                )
            )
        )
        db.financeDao().insertDebt(
            DebtEntity(
                id = "debt-1", partyType = "CUSTOMER", partyId = "cust-1", partyName = "سامي الحسن",
                invoiceId = "inv-inst", originalAmountUsd = 12.0, paidAmountUsd = 0.0, remainingAmountUsd = 12.0,
                exchangeRateAtCreation = 15000.0, status = "OPEN", createdAt = now, updatedAt = now, createdBy = "u-admin"
            )
        )
        db.financeDao().insertPayment(
            PaymentEntity(
                id = "pay-1", partyType = "CUSTOMER", partyId = "cust-1", partyName = "سامي الحسن",
                direction = "IN", amountOriginal = 8.0, currency = "USD", exchangeRateAtCreation = 15000.0,
                amountUsd = 8.0, invoiceId = "inv-inst", note = "دفعة أولى", userId = "u-admin",
                createdAt = now, updatedAt = now, createdBy = "u-admin"
            )
        )

        val invoicesBundle = portabilityManager.buildInvoicesOnlyBundle()
        assertEquals(JsonExportScope.INVOICES_COMPREHENSIVE.code, invoicesBundle.exportScope)
        assertEquals(3, invoicesBundle.salesInvoices.size)
        assertEquals(1, invoicesBundle.purchaseInvoices.size)
        assertEquals(1, invoicesBundle.returns.size)
        assertEquals(3, invoicesBundle.salesInvoiceItems.size)
        assertEquals(1, invoicesBundle.purchaseInvoiceItems.size)
        assertEquals(1, invoicesBundle.debts.size)
        assertEquals(1, invoicesBundle.payments.size)
        // Referenced customer/supplier only
        assertEquals(listOf("cust-1"), invoicesBundle.customers.map { it.id })
        assertEquals(listOf("sup-1"), invoicesBundle.suppliers.map { it.id })
        // Strictly NO products, categories, users, or expenses in invoices-only export
        assertTrue(invoicesBundle.products.isEmpty())
        assertTrue(invoicesBundle.categories.isEmpty())
        assertTrue(invoicesBundle.users.isEmpty())
        assertTrue(invoicesBundle.expenses.isEmpty())

        val summary = invoicesBundle.invoiceExportSummary!!
        assertEquals(1, summary.cashInvoicesCount)
        assertEquals(2, summary.installmentInvoicesCount) // inv-inst + pur-1
        assertEquals(1, summary.debtInvoicesCount)

        // Categories & Products-Only Export
        val catalogBundle = portabilityManager.buildCatalogOnlyBundle()
        assertEquals(JsonExportScope.CATEGORIES_AND_PRODUCTS.code, catalogBundle.exportScope)
        assertEquals(2, catalogBundle.categories.size)
        assertEquals(2, catalogBundle.products.size)
        assertTrue(catalogBundle.salesInvoices.isEmpty())
        assertTrue(catalogBundle.purchaseInvoices.isEmpty())
        assertTrue(catalogBundle.debts.isEmpty())
        assertTrue(catalogBundle.payments.isEmpty())
        assertTrue(catalogBundle.users.isEmpty())
        assertTrue(catalogBundle.expenses.isEmpty())
    }

    @Test
    fun `invoices-only import preserves unrelated catalog handles number collision and creates soft-deleted FK stubs`() = runTest {
        val now = System.currentTimeMillis()
        db.inventoryDao().insertCategory(
            CategoryEntity(id = "src-cat", name = "تصنيف مصدر", createdAt = now, updatedAt = now, createdBy = "u1")
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "src-prod", name = "صنف خارجي", sku = "EXT-1", internalCode = "MM-EXT-1",
                categoryId = "src-cat", purchasePrice = 1.0, wholesalePrice = 2.0, retailPrice = 3.0,
                quantity = 10.0, createdAt = now, updatedAt = now, createdBy = "u1"
            )
        )
        db.partyDao().insertCustomer(
            CustomerEntity(id = "src-cust", name = "زبون مستورد", phone = "094444", createdAt = now, updatedAt = now, createdBy = "u1")
        )
        db.invoiceDao().upsertSalesInvoices(
            listOf(
                SalesInvoiceEntity(
                    id = "inv-imported-1", invoiceNumber = 500, customerId = "src-cust", customerName = "زبون مستورد",
                    displayCurrency = "USD", exchangeRateAtCreation = 15000.0, subtotalUsd = 15.0, discountUsd = 0.0,
                    totalUsd = 15.0, paidUsd = 15.0, remainingUsd = 0.0, totalCostUsd = 5.0, totalProfitUsd = 10.0,
                    paymentMethod = "CASH", paymentStatus = "PAID", userId = "u1", userName = "بائع",
                    createdAt = now, updatedAt = now, createdBy = "u1"
                )
            )
        )
        db.invoiceDao().insertSalesInvoiceItems(
            listOf(
                SalesInvoiceItemEntity("si-imp-1", "inv-imported-1", "src-prod", "صنف خارجي", "قطعة", 5.0, 3.0, "USD", 3.0, 1.0, 0.0, 15.0, 10.0, now, now, "u1")
            )
        )

        val exportedJson = portabilityManager.exportInvoicesOnlyJsonString()
        val parsedInvoicesBundle = portabilityManager.parseAndValidateJson(exportedJson)

        // Reset DB to simulate target store with its own catalog and a colliding invoiceNumber #500
        db.clearAllTables()
        db.inventoryDao().insertCategory(
            CategoryEntity(id = "keep-cat", name = "تصنيف حالي", createdAt = now, updatedAt = now, createdBy = "u1")
        )
        db.inventoryDao().insertProduct(
            ProductEntity(
                id = "keep-prod", name = "صنف حالي", sku = "KEEP-1", internalCode = "MM-KEEP-1",
                categoryId = "keep-cat", purchasePrice = 2.0, wholesalePrice = 3.0, retailPrice = 4.0,
                quantity = 25.0, createdAt = now, updatedAt = now, createdBy = "u1"
            )
        )
        db.invoiceDao().upsertSalesInvoices(
            listOf(
                SalesInvoiceEntity(
                    id = "inv-local-existing", invoiceNumber = 500, customerId = null, customerName = "زبون محلي",
                    displayCurrency = "USD", exchangeRateAtCreation = 15000.0, subtotalUsd = 20.0, discountUsd = 0.0,
                    totalUsd = 20.0, paidUsd = 20.0, remainingUsd = 0.0, totalCostUsd = 14.0, totalProfitUsd = 6.0,
                    paymentMethod = "CASH", paymentStatus = "PAID", userId = "u1", userName = "أحمد",
                    createdAt = now, updatedAt = now, createdBy = "u1"
                )
            )
        )

        val result = portabilityManager.importInvoicesOnlyJson(parsedInvoicesBundle, InvoicesOnlyImportMode.SKIP_DUPLICATES).getOrThrow()
        assertEquals(1, result.importedSalesCount)
        assertEquals(1, result.reassignedNumbersCount)
        assertEquals(1, result.createdStubProductsCount)

        // Existing catalog must be completely preserved, and FK stub product must NOT appear in active inventory!
        val activeProducts = db.inventoryDao().getProductsOnce()
        assertEquals(listOf("keep-prod"), activeProducts.map { it.id })

        val allSales = db.invoiceDao().getAllSalesInvoicesOnce()
        assertEquals(2, allSales.size)
        val importedInv = allSales.first { it.id == "inv-imported-1" }
        assertNotEquals(500L, importedInv.invoiceNumber)

        // Importing again with SKIP_DUPLICATES skips the existing invoice without error
        val secondPass = portabilityManager.importInvoicesOnlyJson(parsedInvoicesBundle, InvoicesOnlyImportMode.SKIP_DUPLICATES).getOrThrow()
        assertEquals(0, secondPass.importedSalesCount)
        assertEquals(1, secondPass.skippedDuplicatesCount)

        // Importing catalog-only bundle via importInvoicesOnlyJson must be rejected cleanly
        val catalogBundle = portabilityManager.parseAndValidateJson(portabilityManager.exportCatalogOnlyJsonString())
        val rejection = portabilityManager.importInvoicesOnlyJson(catalogBundle, InvoicesOnlyImportMode.SKIP_DUPLICATES)
        assertTrue(rejection.isFailure)
    }

    @Test
    fun `invoices screen renders color-coded tiles filters installment and debt and opens selective export dialog`() {
        val now = System.currentTimeMillis()
        val cashSale = SalesInvoiceEntity(
            id = "s-cash", invoiceNumber = 3001, customerId = "c1", customerName = "زبون نقدي",
            userId = "a1", userName = "أحمد", subtotalUsd = 50.0, discountUsd = 0.0, totalUsd = 50.0,
            paidUsd = 50.0, remainingUsd = 0.0, totalCostUsd = 35.0, totalProfitUsd = 15.0,
            paymentMethod = "CASH", paymentStatus = "PAID", displayCurrency = "USD",
            exchangeRateAtCreation = 15000.0, createdAt = now, notes = null, createdBy = "a1"
        )
        val installmentSale = SalesInvoiceEntity(
            id = "s-inst", invoiceNumber = 3002, customerId = "c2", customerName = "زبون تقسيط",
            userId = "a1", userName = "أحمد", subtotalUsd = 100.0, discountUsd = 0.0, totalUsd = 100.0,
            paidUsd = 40.0, remainingUsd = 60.0, totalCostUsd = 70.0, totalProfitUsd = 30.0,
            paymentMethod = "PARTIAL", paymentStatus = "PARTIAL", displayCurrency = "USD",
            exchangeRateAtCreation = 15000.0, createdAt = now - 1000L, notes = null, createdBy = "a1"
        )
        val debtSale = SalesInvoiceEntity(
            id = "s-debt", invoiceNumber = 3003, customerId = "c3", customerName = "زبون دين",
            userId = "a1", userName = "أحمد", subtotalUsd = 80.0, discountUsd = 0.0, totalUsd = 80.0,
            paidUsd = 0.0, remainingUsd = 80.0, totalCostUsd = 60.0, totalProfitUsd = 20.0,
            paymentMethod = "CREDIT", paymentStatus = "UNPAID", displayCurrency = "USD",
            exchangeRateAtCreation = 15000.0, createdAt = now - 2000L, notes = null, createdBy = "a1"
        )
        val purchaseInv = PurchaseInvoiceEntity(
            id = "p-1", invoiceNumber = 4001, supplierId = "sup1", supplierName = "مورد الأدوات",
            subtotalUsd = 120.0, discountUsd = 0.0, totalUsd = 120.0, paidUsd = 120.0, remainingUsd = 0.0,
            paymentMethod = "CASH", paymentStatus = "PAID", displayCurrency = "USD",
            exchangeRateAtCreation = 15000.0, userId = "a1", userName = "أحمد",
            createdAt = now - 500L, notes = null, createdBy = "a1"
        )

        val adminSession = ActiveSession(
            user = UserEntity("a1", "أحمد نوار المامو", UserRole.ADMIN.name, "s", "h", "{}"),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        composeRule.setContent {
            MamoAccountingTheme {
                InvoicesScreen(
                    uiState = BackofficeUiState(
                        salesInvoices = listOf(cashSale, installmentSale, debtSale),
                        purchaseInvoices = listOf(purchaseInv)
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
                    onProcessReturn = { _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // All 4 color-coded category tiles & selective export/import actions must be visible
        composeRule.onNodeWithTag("invoice_type_chip_sale").assertExists()
        composeRule.onNodeWithTag("invoice_type_chip_sale_count", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("invoice_type_chip_purchase").assertExists()
        composeRule.onNodeWithTag("invoice_type_chip_installment").assertExists()
        composeRule.onNodeWithTag("invoice_type_chip_debt").assertExists()
        composeRule.onNodeWithTag("invoice_type_chip_debt_count", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("invoice_status_chip_paid").assertExists()
        composeRule.onNodeWithTag("invoice_status_count_paid", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("invoice_status_chip_debt").assertExists()
        composeRule.onNodeWithTag("invoice_status_count_debt", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("invoices_export_only_btn").assertExists()
        composeRule.onNodeWithTag("invoices_import_only_btn").assertExists()

        // Filter to Installment (تقسيط)
        composeRule.onNodeWithTag("invoice_type_chip_installment").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sale_invoice_3002").assertExists()
        composeRule.onNodeWithTag("sale_invoice_3001").assertDoesNotExist()
        composeRule.onNodeWithTag("sale_invoice_3003").assertDoesNotExist()

        // Filter to Debt (دين)
        composeRule.onNodeWithTag("invoice_type_chip_debt").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sale_invoice_3003").assertExists()
        composeRule.onNodeWithTag("sale_invoice_3002").assertDoesNotExist()

        // Toggle Debt off, switch to Unified "الكل" tab -> displays both sales and purchases
        composeRule.onNodeWithTag("invoice_type_chip_debt").performClick()
        composeRule.onNodeWithTag("invoices_tab_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sale_invoice_3001").assertExists()
        composeRule.onNodeWithTag("invoices_all_list")
            .performScrollToNode(hasTestTag("purchase_invoice_4001"))
        composeRule.onNodeWithTag("purchase_invoice_4001").assertExists()

        // Scroll back up to the unified header and open selective export dialog from InvoicesScreen
        composeRule.onNodeWithTag("invoices_all_list")
            .performScrollToNode(hasTestTag("invoices_export_only_btn"))
        composeRule.onNodeWithTag("invoices_export_only_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("invoices_export_dialog").assertExists()
        composeRule.onNodeWithTag("invoices_dialog_export_invoices_saf_btn").assertExists()
        composeRule.onNodeWithTag("invoices_dialog_export_catalog_saf_btn").assertExists()
    }

    @Test
    fun `invoices screen opens spacious horizontal pager viewer and flips between sales invoices`() {
        val now = System.currentTimeMillis()
        val inv1 = SalesInvoiceEntity(
            id = "s-1", invoiceNumber = 5001, customerId = null, customerName = "زبون أول",
            userId = "a1", userName = "أحمد", subtotalUsd = 20.0, discountUsd = 0.0, totalUsd = 20.0,
            paidUsd = 20.0, remainingUsd = 0.0, totalCostUsd = 12.0, totalProfitUsd = 8.0,
            paymentMethod = "CASH", paymentStatus = "PAID", displayCurrency = "USD",
            exchangeRateAtCreation = 15000.0, createdAt = now, notes = null, createdBy = "a1"
        )
        val inv2 = SalesInvoiceEntity(
            id = "s-2", invoiceNumber = 5002, customerId = null, customerName = "زبون ثاني",
            userId = "a1", userName = "أحمد", subtotalUsd = 35.0, discountUsd = 0.0, totalUsd = 35.0,
            paidUsd = 35.0, remainingUsd = 0.0, totalCostUsd = 20.0, totalProfitUsd = 15.0,
            paymentMethod = "CASH", paymentStatus = "PAID", displayCurrency = "USD",
            exchangeRateAtCreation = 15000.0, createdAt = now - 5000L, notes = null, createdBy = "a1"
        )
        val items = listOf(
            SalesInvoiceItemEntity("i-1", "s-1", "p1", "مفتاح ربط", "قطعة", 1.0, 20.0, "USD", 20.0, 12.0, 0.0, 20.0, 8.0, now, now, "a1"),
            SalesInvoiceItemEntity("i-2", "s-2", "p2", "مطرقة", "قطعة", 1.0, 35.0, "USD", 35.0, 20.0, 0.0, 35.0, 15.0, now, now, "a1")
        )
        val loadedIds = mutableListOf<String>()
        val adminSession = ActiveSession(
            user = UserEntity("a1", "أحمد نوار المامو", UserRole.ADMIN.name, "s", "h", "{}"),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        composeRule.setContent {
            MamoAccountingTheme {
                InvoicesScreen(
                    uiState = BackofficeUiState(
                        salesInvoices = listOf(inv1, inv2),
                        salesItems = items
                    ),
                    selectedSaleItems = items.filter { it.invoiceId == "s-1" },
                    session = adminSession,
                    prefs = AppPreferences(),
                    onLoadSaleItems = { loadedIds.add(it) },
                    onPrintThermalSale = {},
                    onPrintA4Sale = { _, _ -> },
                    onShareSalePdf = {},
                    onSharePurchasePdf = {},
                    onCancelSaleInvoice = {},
                    onCreatePurchase = { _, _, _, _, _, _, _, _ -> },
                    onProcessReturn = { _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Scroll to and tap first sale invoice inside unified full-screen LazyColumn
        composeRule.onNodeWithTag("invoices_main_list")
            .performScrollToNode(hasTestTag("sale_invoice_5001"))
        composeRule.onNodeWithTag("sale_invoice_5001").performClick()
        composeRule.waitForIdle()

        // Spacious horizontal pager viewer opens at page 1 of 2
        composeRule.onNodeWithTag("formatted_sales_invoice_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("formatted_invoice_horizontal_pager").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_pager_counter").assertIsDisplayed()
        composeRule.onNodeWithText("1 من 2").assertIsDisplayed()

        // Flip to next invoice via next button
        composeRule.onNodeWithTag("invoice_pager_next_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 من 2").assertIsDisplayed()
        composeRule.onNodeWithText("فاتورة #5002").assertIsDisplayed()
        assertTrue(loadedIds.contains("s-2"))

        // Verify original splash intro SFX resource exists
        context.resources.openRawResource(R.raw.intro_sfx).use { stream ->
            val buf = ByteArray(4)
            assertEquals(4, stream.read(buf))
            assertEquals("RIFF", String(buf, Charsets.US_ASCII))
        }
    }

    @Test
    fun `backup screen displays selective invoices and catalog export import controls`() {
        composeRule.setContent {
            MamoAccountingTheme {
                BackupAndRestoreScreen(
                    dashboardState = DashboardUiState(),
                    prefs = AppPreferences(),
                    firebaseUser = null,
                    isBusy = false,
                    backupManager = backupManager,
                    pendingDriveConsent = null,
                    onBack = {},
                    onOpenRestoreScreen = {},
                    onRefreshHealth = {},
                    onLinkGoogle = {},
                    onSetSafFolder = {},
                    onTestSafFolder = {},
                    onRunLocalBackup = {},
                    onDeleteLocalEntry = {},
                    onUpdateAutoBackupConfig = { _, _, _, _, _, _ -> },
                    onToggleFirebaseCloud = {},
                    onDeleteLocalStoreDatabase = {},
                    onDeleteFirebaseCloudData = {},
                    onDriveAction = { _, _ -> },
                    onDriveConsentResult = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup_settings_list")
            .performScrollToNode(hasTestTag("export_invoices_only_saf_btn"))
        composeRule.onNodeWithTag("export_invoices_only_saf_btn").assertExists()
        composeRule.onNodeWithTag("share_invoices_only_btn").assertExists()
        composeRule.onNodeWithTag("import_invoices_only_btn").assertExists()

        composeRule.onNodeWithTag("backup_settings_list")
            .performScrollToNode(hasTestTag("export_catalog_only_saf_btn"))
        composeRule.onNodeWithTag("export_catalog_only_saf_btn").assertExists()
        composeRule.onNodeWithTag("share_catalog_only_btn").assertExists()
    }
}
