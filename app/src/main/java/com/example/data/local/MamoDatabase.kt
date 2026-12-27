package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.ComprehensiveAccountingDao
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.FinanceDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.PartyDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.AdvisorMessageEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DailySummaryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.MonthlySummaryEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OtherAssetEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SettingEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        CategoryEntity::class,
        ProductEntity::class,
        ProductPriceEntity::class,
        StockMovementEntity::class,
        ExchangeRateEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        SalesInvoiceEntity::class,
        SalesInvoiceItemEntity::class,
        PurchaseInvoiceEntity::class,
        PurchaseInvoiceItemEntity::class,
        ReturnEntity::class,
        PaymentEntity::class,
        DebtEntity::class,
        ExpenseEntity::class,
        OwnerWithdrawalEntity::class,
        CapitalEntity::class,
        CashClosingEntity::class,
        DailySummaryEntity::class,
        MonthlySummaryEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
        BackupLogEntity::class,
        SettingEntity::class,
        StocktakeSessionEntity::class,
        StocktakeItemEntity::class,
        OtherAssetEntity::class,
        MonthlyReportArchiveEntity::class,
        AdvisorMessageEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class MamoDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun systemDao(): SystemDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun partyDao(): PartyDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun financeDao(): FinanceDao
    abstract fun comprehensiveAccountingDao(): ComprehensiveAccountingDao

    companion object {
        const val DB_NAME = "mamo_accounting.db"

        val FOREIGN_KEY_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                installFtsAndScalabilityIndexes(db, backfillExisting = false)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.setForeignKeyConstraintsEnabled(true)
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN attachmentName TEXT")
                db.execSQL("ALTER TABLE expenses ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE expenses ADD COLUMN recordedByName TEXT NOT NULL DEFAULT 'الإدارة'")
                db.execSQL("ALTER TABLE owner_withdrawals ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE owner_withdrawals ADD COLUMN recordedByName TEXT NOT NULL DEFAULT 'الإدارة'")
                db.execSQL("ALTER TABLE capital ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE capital ADD COLUMN recordedByName TEXT NOT NULL DEFAULT 'الإدارة'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stocktake_sessions (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        statusMode TEXT NOT NULL,
                        totalItemsCount INTEGER NOT NULL,
                        matchedItemsCount INTEGER NOT NULL,
                        varianceItemsCount INTEGER NOT NULL,
                        shortageUsd REAL NOT NULL,
                        surplusUsd REAL NOT NULL,
                        netVarianceUsd REAL NOT NULL,
                        exchangeRateAtStocktake REAL NOT NULL,
                        note TEXT,
                        performedByUserId TEXT NOT NULL,
                        performedByUserName TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        createdBy TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stocktake_sessions_statusMode ON stocktake_sessions(statusMode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stocktake_sessions_createdAt ON stocktake_sessions(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stocktake_sessions_isDeleted ON stocktake_sessions(isDeleted)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stocktake_items (
                        id TEXT NOT NULL PRIMARY KEY,
                        sessionId TEXT NOT NULL,
                        productId TEXT NOT NULL,
                        productName TEXT NOT NULL,
                        sku TEXT NOT NULL,
                        unitName TEXT NOT NULL,
                        systemQty REAL NOT NULL,
                        countedQtyInput REAL NOT NULL,
                        countedUnitName TEXT NOT NULL,
                        countedQtyInBaseUnit REAL NOT NULL,
                        differenceQty REAL NOT NULL,
                        unitCostUsd REAL NOT NULL,
                        differenceValueUsd REAL NOT NULL,
                        appliedAdjustment INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        createdBy TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL,
                        FOREIGN KEY(sessionId) REFERENCES stocktake_sessions(id) ON DELETE CASCADE,
                        FOREIGN KEY(productId) REFERENCES products(id) ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stocktake_items_sessionId ON stocktake_items(sessionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stocktake_items_productId ON stocktake_items(productId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stocktake_items_isDeleted ON stocktake_items(isDeleted)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS other_assets (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        assetType TEXT NOT NULL,
                        amountOriginal REAL NOT NULL,
                        currency TEXT NOT NULL,
                        exchangeRateAtCreation REAL NOT NULL,
                        amountUsd REAL NOT NULL,
                        note TEXT,
                        acquiredAt INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        createdBy TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_other_assets_assetType ON other_assets(assetType)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_other_assets_acquiredAt ON other_assets(acquiredAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_other_assets_isDeleted ON other_assets(isDeleted)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS monthly_report_archives (
                        id TEXT NOT NULL PRIMARY KEY,
                        periodKey TEXT NOT NULL,
                        title TEXT NOT NULL,
                        periodMode TEXT NOT NULL,
                        periodStartMillis INTEGER NOT NULL,
                        periodEndMillis INTEGER NOT NULL,
                        exchangeRate REAL NOT NULL,
                        totalSalesUsd REAL NOT NULL,
                        totalPurchasesUsd REAL NOT NULL,
                        grossProfitUsd REAL NOT NULL,
                        netProfitUsd REAL NOT NULL,
                        operatingExpensesUsd REAL NOT NULL,
                        withdrawalsUsd REAL NOT NULL,
                        cashBalanceUsd REAL NOT NULL,
                        inventoryValueUsd REAL NOT NULL,
                        totalCapitalUsd REAL NOT NULL,
                        snapshotJson TEXT NOT NULL,
                        pdfPath TEXT,
                        createdByUserName TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        createdBy TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_monthly_report_archives_periodKey ON monthly_report_archives(periodKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_monthly_report_archives_periodMode ON monthly_report_archives(periodMode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_monthly_report_archives_createdAt ON monthly_report_archives(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_monthly_report_archives_isDeleted ON monthly_report_archives(isDeleted)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_products_deleted_name ON products(isDeleted, name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_products_deleted_cat_name ON products(isDeleted, categoryId, name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_products_deleted_qty ON products(isDeleted, quantity)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_products_deleted_last_sold ON products(isDeleted, lastSoldAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_product_prices_deleted_prod_created ON product_prices(isDeleted, productId, createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_invoices_active_created ON sales_invoices(isDeleted, isCancelled, createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_items_deleted_invoice ON sales_invoice_items(isDeleted, invoiceId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_items_deleted_product ON sales_invoice_items(isDeleted, productId)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS advisor_messages (
                        id TEXT NOT NULL PRIMARY KEY,
                        isUser INTEGER NOT NULL,
                        messageText TEXT NOT NULL,
                        modelId TEXT NOT NULL,
                        modelName TEXT NOT NULL,
                        groundingSummary TEXT NOT NULL,
                        isLocalLlm INTEGER NOT NULL,
                        durationMs INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        createdBy TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_advisor_messages_createdAt ON advisor_messages(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_advisor_messages_isDeleted ON advisor_messages(isDeleted)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Products: immutable unique internalCode backfilled deterministically
                db.execSQL("ALTER TABLE products ADD COLUMN internalCode TEXT NOT NULL DEFAULT ''")
                val usedCodes = HashSet<String>()
                var seq = 1
                db.query("SELECT id, internalCode FROM products ORDER BY createdAt ASC, id ASC").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        val existingCode = cursor.getString(1)?.trim().orEmpty()
                        val code = if (existingCode.isNotEmpty() && usedCodes.add(existingCode)) {
                            existingCode
                        } else {
                            var candidate: String
                            do {
                                candidate = "MM-${seq.toString().padStart(6, '0')}"
                                seq++
                            } while (!usedCodes.add(candidate))
                            candidate
                        }
                        db.execSQL(
                            "UPDATE products SET internalCode = ? WHERE id = ?",
                            arrayOf<Any>(code, id)
                        )
                    }
                }
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_products_internalCode ON products(internalCode)")

                // 2. Audit Log: diff values, referenceCode, severity, unusual flag
                db.execSQL("ALTER TABLE audit_log ADD COLUMN referenceCode TEXT")
                db.execSQL("ALTER TABLE audit_log ADD COLUMN oldValue TEXT")
                db.execSQL("ALTER TABLE audit_log ADD COLUMN newValue TEXT")
                db.execSQL("ALTER TABLE audit_log ADD COLUMN severity TEXT NOT NULL DEFAULT 'INFO'")
                db.execSQL("ALTER TABLE audit_log ADD COLUMN isUnusual INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_log_severity ON audit_log(severity)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_log_isUnusual ON audit_log(isUnusual)")

                // 3. Cash Closings: breakdown snapshot columns & immutability lock
                db.execSQL("ALTER TABLE cash_closings ADD COLUMN openingCashUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_closings ADD COLUMN cashSalesUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_closings ADD COLUMN debtCollectionsUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_closings ADD COLUMN outflowsAndExpensesUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_closings ADD COLUMN ownerWithdrawalsUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_closings ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE audit_log ADD COLUMN attachmentPath TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN attachmentPath TEXT")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                installFtsAndScalabilityIndexes(db, backfillExisting = true)
            }
        }

        /**
         * Installs composite B-tree indexes for large-scale pagination/rollups and
         * SQLite FTS4 virtual tables with auto-sync triggers for instant prefix search.
         */
        fun installFtsAndScalabilityIndexes(
            db: SupportSQLiteDatabase,
            backfillExisting: Boolean
        ) {
            // Composite indexes for pagination, filters, date rollups, and stress-test cleanup
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_categories_deleted_sort_name ON categories(isDeleted, sortOrder, name)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_invoices_active_method_created ON sales_invoices(isDeleted, isCancelled, paymentMethod, createdAt DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_invoices_active_status_created ON sales_invoices(isDeleted, isCancelled, paymentStatus, createdAt DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_invoices_creator ON sales_invoices(createdBy)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_sales_items_creator ON sales_invoice_items(createdBy)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_purchase_invoices_deleted_created ON purchase_invoices(isDeleted, createdAt DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_products_creator ON products(createdBy)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_categories_creator ON categories(createdBy)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_customers_creator ON customers(createdBy)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_expenses_deleted_date ON expenses(isDeleted, expenseDateAt DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_withdrawals_deleted_date ON owner_withdrawals(isDeleted, withdrawalDateAt DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_returns_deleted_type_created ON returns(isDeleted, returnType, createdAt DESC)")

            // FTS4: Products
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS products_fts USING fts4(
                    productId UNINDEXED,
                    name,
                    sku,
                    barcode,
                    internalCode,
                    tokenize=unicode61
                )
                """.trimIndent()
            )
            db.execSQL("DROP TRIGGER IF EXISTS trg_products_fts_ai")
            db.execSQL("DROP TRIGGER IF EXISTS trg_products_fts_au")
            db.execSQL("DROP TRIGGER IF EXISTS trg_products_fts_ad")
            db.execSQL(
                """
                CREATE TRIGGER trg_products_fts_ai AFTER INSERT ON products BEGIN
                    DELETE FROM products_fts WHERE productId = NEW.id;
                    INSERT INTO products_fts(productId, name, sku, barcode, internalCode)
                    VALUES (NEW.id, NEW.name, NEW.sku, COALESCE(NEW.barcode, ''), NEW.internalCode);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER trg_products_fts_au AFTER UPDATE ON products BEGIN
                    DELETE FROM products_fts WHERE productId = OLD.id;
                    INSERT INTO products_fts(productId, name, sku, barcode, internalCode)
                    VALUES (NEW.id, NEW.name, NEW.sku, COALESCE(NEW.barcode, ''), NEW.internalCode);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER trg_products_fts_ad AFTER DELETE ON products BEGIN
                    DELETE FROM products_fts WHERE productId = OLD.id;
                END
                """.trimIndent()
            )

            // FTS4: Categories (scales cleanly to 5,000+ categories)
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS categories_fts USING fts4(
                    categoryId UNINDEXED,
                    name,
                    tokenize=unicode61
                )
                """.trimIndent()
            )
            db.execSQL("DROP TRIGGER IF EXISTS trg_categories_fts_ai")
            db.execSQL("DROP TRIGGER IF EXISTS trg_categories_fts_au")
            db.execSQL("DROP TRIGGER IF EXISTS trg_categories_fts_ad")
            db.execSQL(
                """
                CREATE TRIGGER trg_categories_fts_ai AFTER INSERT ON categories BEGIN
                    DELETE FROM categories_fts WHERE categoryId = NEW.id;
                    INSERT INTO categories_fts(categoryId, name) VALUES (NEW.id, NEW.name);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER trg_categories_fts_au AFTER UPDATE ON categories BEGIN
                    DELETE FROM categories_fts WHERE categoryId = OLD.id;
                    INSERT INTO categories_fts(categoryId, name) VALUES (NEW.id, NEW.name);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER trg_categories_fts_ad AFTER DELETE ON categories BEGIN
                    DELETE FROM categories_fts WHERE categoryId = OLD.id;
                END
                """.trimIndent()
            )

            // FTS4: Sales Invoices (scales cleanly to 200,000+ invoices)
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS sales_invoices_fts USING fts4(
                    invoiceId UNINDEXED,
                    invoiceNumberText,
                    customerName,
                    notes,
                    tokenize=unicode61
                )
                """.trimIndent()
            )
            db.execSQL("DROP TRIGGER IF EXISTS trg_sales_invoices_fts_ai")
            db.execSQL("DROP TRIGGER IF EXISTS trg_sales_invoices_fts_au")
            db.execSQL("DROP TRIGGER IF EXISTS trg_sales_invoices_fts_ad")
            db.execSQL(
                """
                CREATE TRIGGER trg_sales_invoices_fts_ai AFTER INSERT ON sales_invoices BEGIN
                    DELETE FROM sales_invoices_fts WHERE invoiceId = NEW.id;
                    INSERT INTO sales_invoices_fts(invoiceId, invoiceNumberText, customerName, notes)
                    VALUES (NEW.id, CAST(NEW.invoiceNumber AS TEXT), NEW.customerName, COALESCE(NEW.notes, ''));
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER trg_sales_invoices_fts_au AFTER UPDATE ON sales_invoices BEGIN
                    DELETE FROM sales_invoices_fts WHERE invoiceId = OLD.id;
                    INSERT INTO sales_invoices_fts(invoiceId, invoiceNumberText, customerName, notes)
                    VALUES (NEW.id, CAST(NEW.invoiceNumber AS TEXT), NEW.customerName, COALESCE(NEW.notes, ''));
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER trg_sales_invoices_fts_ad AFTER DELETE ON sales_invoices BEGIN
                    DELETE FROM sales_invoices_fts WHERE invoiceId = OLD.id;
                END
                """.trimIndent()
            )

            if (backfillExisting) {
                db.execSQL("DELETE FROM products_fts")
                db.execSQL(
                    """
                    INSERT INTO products_fts(productId, name, sku, barcode, internalCode)
                    SELECT id, name, sku, COALESCE(barcode, ''), internalCode FROM products WHERE isDeleted = 0
                    """.trimIndent()
                )
                db.execSQL("DELETE FROM categories_fts")
                db.execSQL(
                    """
                    INSERT INTO categories_fts(categoryId, name)
                    SELECT id, name FROM categories WHERE isDeleted = 0
                    """.trimIndent()
                )
                db.execSQL("DELETE FROM sales_invoices_fts")
                db.execSQL(
                    """
                    INSERT INTO sales_invoices_fts(invoiceId, invoiceNumberText, customerName, notes)
                    SELECT id, CAST(invoiceNumber AS TEXT), customerName, COALESCE(notes, '') FROM sales_invoices WHERE isDeleted = 0
                    """.trimIndent()
                )
            }
        }
    }
}
