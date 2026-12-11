package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CurrencyCode(val code: String, val symbolAr: String, val symbolEn: String) {
    USD("USD", "$", "$"),
    SYP("SYP", "ل.س", "SYP");

    companion object {
        fun fromCode(code: String?): CurrencyCode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: USD
    }
}

@Serializable
enum class UserRole {
    ADMIN, WORKER
}

@Serializable
data class WorkerPermissions(
    val canCreateSale: Boolean = true,
    val canViewCostPrice: Boolean = false,
    val canViewProfits: Boolean = false,
    val canEditPrices: Boolean = false,
    val canCancelInvoice: Boolean = false,
    val canViewReports: Boolean = false
) {
    companion object {
        val ADMIN_ALL = WorkerPermissions(
            canCreateSale = true,
            canViewCostPrice = true,
            canViewProfits = true,
            canEditPrices = true,
            canCancelInvoice = true,
            canViewReports = true
        )
        val DEFAULT_WORKER = WorkerPermissions()
    }
}

enum class ProfitFormulaMode {
    MARKUP_ON_COST, // (profit / cost) * 100  — Default confirmed by user
    MARGIN_ON_SALE  // (profit / sell) * 100
}

enum class DigitStyle {
    ENGLISH, // 1,234.50 — Default confirmed by user
    ARABIC   // ١٬٢٣٤٫٥٠
}

enum class SalePriceMode {
    RETAIL, WHOLESALE
}

enum class PaymentMethodType {
    CASH, CREDIT, PARTIAL
}

enum class StockStatus {
    AVAILABLE, LOW, OUT_OF_STOCK
}

enum class PrinterConnectionType {
    BLUETOOTH, USB, WIFI, ANDROID_PRINT
}

enum class PaperWidthMm(val mm: Int, val pixelWidth: Int) {
    MM_58(58, 384),
    MM_80(80, 576)
}

data class SaleCartItem(
    val productId: String,
    val productName: String,
    val sku: String,
    val unitName: String,
    val quantity: Double,
    val availableQuantity: Double,
    val unitPrice: Double,
    val priceCurrency: CurrencyCode,
    val costPriceInUsd: Double,
    val costPriceOriginal: Double,
    val costCurrency: CurrencyCode,
    val isWholesale: Boolean,
    val discountAmount: Double = 0.0
)

data class TableCountItem(
    val tableName: String,
    val arabicLabel: String,
    val rowCount: Long
)

enum class AutoBackupFrequency(val labelAr: String, val defaultHours: Int) {
    DAILY("يومي (كل 24 ساعة)", 24),
    WEEKLY("أسبوعي (كل 7 أيام)", 168),
    CUSTOM_HOURS("مخصص بالساعات", 12);

    companion object {
        fun fromName(name: String?): AutoBackupFrequency =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DAILY
    }
}

enum class DashboardProfitPeriodPreset(val labelAr: String) {
    SEVEN_DAYS("آخر 7 أيام"),
    THIS_MONTH("هذا الشهر"),
    CUSTOM("فترة مخصصة")
}

data class SqliteHealthReport(
    val isHealthy: Boolean,
    val integrityMessage: String,
    val readWriteProbePassed: Boolean,
    val dbSizeMb: Double,
    val freeStorageMb: Double,
    val dbFilePath: String = "",
    val tableCounts: List<TableCountItem>,
    val totalRecords: Long,
    val lastLocalBackupAt: Long?,
    val lastLocalBackupSizeBytes: Long?,
    val lastLocalBackupStatus: String?,
    val lastCloudBackupAt: Long?,
    val lastCloudBackupSizeBytes: Long?,
    val lastCloudBackupStatus: String?,
    val backupOverdueWarning: Boolean,
    val checkedAt: Long
)

data class BackupFileInspection(
    val fileName: String,
    val uriOrPath: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val integrityOk: Boolean,
    val integrityMessage: String,
    val userVersion: Int,
    val expectedVersion: Int,
    val schemaCompatible: Boolean,
    val recordCount: Long,
    val tablesPresentCount: Int,
    val requiredTablesCount: Int
)

data class SafFolderTestResult(
    val readable: Boolean,
    val writable: Boolean,
    val folderName: String,
    val message: String
)

data class LocalBackupEntry(
    val name: String,
    val uriStringOrPath: String,
    val isSaf: Boolean,
    val sizeBytes: Long,
    val lastModified: Long
)

data class ProfitAnalyticsRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val soldQty: Double,
    val revenueUsd: Double,
    val costUsd: Double,
    val profitUsd: Double,
    val marginPercent: Double
)

data class WorkerPerformanceRow(
    val userId: String,
    val userName: String,
    val invoiceCount: Int,
    val soldQuantity: Double = 0.0,
    val totalSalesUsd: Double,
    val totalSalesSyp: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val totalCostSyp: Double = 0.0,
    val totalProfitUsd: Double,
    val totalProfitSyp: Double = 0.0,
    val marginPercent: Double = 0.0,
    val cashCollectedUsd: Double = 0.0,
    val creditSalesUsd: Double = 0.0,
    val expectedProfitUsd: Double = 0.0
)

data class DailyPeriodBreakdown(
    val dateKey: String,
    val exchangeRateForDay: Double,
    val invoiceCount: Int,
    val soldQuantity: Double,
    val salesUsd: Double,
    val salesSyp: Double,
    val costUsd: Double,
    val costSyp: Double,
    val profitUsd: Double,
    val profitSyp: Double,
    val cashCollectedUsd: Double = 0.0,
    val creditSalesUsd: Double = 0.0,
    val expectedProfitUsd: Double = 0.0
)

data class PeriodProfitSummary(
    val periodTitle: String,
    val dateRangeLabel: String,
    val invoiceCount: Int = 0,
    val totalSoldQuantity: Double = 0.0,
    val totalSalesUsd: Double = 0.0,
    val totalSalesSyp: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val totalCostSyp: Double = 0.0,
    val grossProfitUsd: Double = 0.0,
    val grossProfitSyp: Double = 0.0,
    val operatingExpensesUsd: Double = 0.0,
    val operatingExpensesSyp: Double = 0.0,
    val lossesUsd: Double = 0.0,
    val lossesSyp: Double = 0.0,
    val netProfitUsd: Double = 0.0,
    val netProfitSyp: Double = 0.0,
    val marginPercent: Double = 0.0,
    val cashSalesUsd: Double = 0.0,
    val creditSalesUsd: Double = 0.0,
    val debtCollectionsUsd: Double = 0.0,
    val collectedFromCustomersUsd: Double = 0.0,
    val totalReceivablesUsd: Double = 0.0,
    val realizedProfitFromCashSalesUsd: Double = 0.0,
    val realizedProfitFromDebtCollectionsUsd: Double = 0.0,
    val expectedProfitFromCreditUsd: Double = 0.0,
    val expectedProfitFromCreditSyp: Double = 0.0,
    val accountingGrossProfitUsd: Double = 0.0,
    val dailyBreakdown: List<DailyPeriodBreakdown> = emptyList(),
    val sellerBreakdown: List<WorkerPerformanceRow> = emptyList()
)

data class DailyPriceSnapshotItem(
    val productId: String,
    val productName: String,
    val dateKey: String,
    val exchangeRate: Double,
    val purchasePrice: Double,
    val purchaseCurrency: String,
    val wholesalePrice: Double,
    val wholesaleCurrency: String,
    val retailPrice: Double,
    val retailCurrency: String,
    val retailPriceUsd: Double,
    val retailPriceSyp: Double,
    val reason: String,
    val timestamp: Long
)

enum class BulkImportField(val labelAr: String, val isRequired: Boolean = false) {
    SKU("رمز الصنف", false),
    NAME("اسم الصنف", true),
    CATEGORY("التصنيف", false),
    UNIT("الوحدة", false),
    QUANTITY("الكمية", false),
    PURCHASE_PRICE("سعر الشراء", false),
    RETAIL_PRICE("سعر البيع مفرق", false),
    WHOLESALE_PRICE("سعر البيع جملة", false),
    MIN_STOCK("الحد الأدنى للمخزون", false),
    BARCODE("الباركود", false),
    SUPPLIER("المورد", false),
    NOTES("الملاحظات", false),
    CURRENCY("العملة (اختياري)", false)
}

enum class HardwareCategorySpec(
    val code: String,
    val defaultArabicName: String,
    val shortArabicName: String,
    val iconKey: String,
    val colorHex: String,
    val sortOrder: Int
) {
    ELE("ELE", "أدوات كهربائية", "كهربائية", "electrical", "#D97706", 1),
    SAN("SAN", "أدوات صحية", "صحية", "plumbing", "#0284C7", 2),
    BLD("BLD", "مواد بناء", "بناء", "construction", "#EA580C", 3),
    GEN("GEN", "خردوات صغيرة", "عامة", "hardware", "#1C377E", 4)
}

object SupportedProductUnits {
    val RETAIL_UNITS: List<String> = listOf(
        "قطعة", "حبة", "متر", "سم", "مم", "كيلو", "غرام",
        "لتر", "مل", "علبة", "قرص", "سيخ", "لوح", "ماسورة",
        "زوج", "بطاقة", "عصا", "مغلف", "قنينة", "عبوة",
        "باكيت", "كيس", "ربطة صغيرة"
    )

    val WHOLESALE_UNITS: List<String> = listOf(
        "كرتون", "صندوق", "سطل", "غالون", "برميل", "شوال",
        "دبة", "تنكة", "دستة", "طرد", "باليت", "ربطة",
        "حزمة", "لفة", "رول", "طقم", "طن", "قنطار",
        "قفص", "سحارة", "كيس كبير"
    )

    val ALL: List<String> = (RETAIL_UNITS + WHOLESALE_UNITS).distinct()
}

enum class BulkImportMode(val labelAr: String, val descriptionAr: String) {
    ADD_NEW("إضافة جديد", "إضافة الأصناف الجديدة ومعالجة المكرر حسب اختيارك"),
    UPDATE_EXISTING("تحديث الموجود", "تحديث الأصناف المطابقة في المخزون وتجاهل الجديدة"),
    FULL_REPLACE("استبدال كامل", "أرشفة الأصناف القديمة حفاظاً على الفواتير واستبدال القائمة")
}

enum class DuplicateHandlingAction(val labelAr: String) {
    SKIP("تجاوز"),
    UPDATE("تحديث"),
    MERGE("دمج")
}

enum class DuplicateMatchReason(val labelAr: String) {
    NONE(""),
    SKU("تطابق رمز الصنف"),
    BARCODE("تطابق الباركود"),
    SIMILAR_ARABIC_NAME("تشابه اسم الصنف"),
    INTRA_FILE("تكرار داخل الملف")
}

enum class ImportRowStatus {
    VALID, DUPLICATE, ERROR
}

enum class BulkImportPreviewFilter(val labelAr: String) {
    ALL("الكل"),
    VALID("الصحيحة"),
    DUPLICATE("المكررة"),
    ERROR("الخاطئة")
}

data class RawSpreadsheetTable(
    val fileName: String,
    val format: String, // XLSX or CSV
    val headers: List<String>,
    val rows: List<List<String>>
)

data class AnalyzedImportRow(
    val rowNumber: Int,
    val rawCells: List<String>,
    val sku: String,
    val name: String,
    val categoryInput: String,
    val categoryCode: String,
    val categoryNameDisplay: String,
    val unit: String,
    val quantity: Double,
    val purchasePrice: Double,
    val retailPrice: Double,
    val wholesalePrice: Double,
    val minAlertQuantity: Double,
    val barcode: String?,
    val supplierName: String?,
    val notes: String?,
    val rowCurrency: CurrencyCode?,
    val status: ImportRowStatus,
    val duplicateReason: DuplicateMatchReason = DuplicateMatchReason.NONE,
    val matchedProductId: String? = null,
    val matchedProductName: String? = null,
    val duplicateActionOverride: DuplicateHandlingAction? = null,
    val errorReasons: List<String> = emptyList()
)

data class BulkImportExecutionReport(
    val totalProcessed: Int,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val archivedOldCount: Int = 0,
    val autoCreatedSuppliersCount: Int = 0,
    val safetyBackupName: String,
    val safetyBackupPath: String,
    val cloudSyncQueued: Boolean = false,
    val failedRows: List<AnalyzedImportRow> = emptyList()
)

data class StorageUsageSnapshot(
    val dbTotalBytes: Long = 0L,
    val dbMainBytes: Long = 0L,
    val walBytes: Long = 0L,
    val shmBytes: Long = 0L,
    val backupsBytes: Long = 0L,
    val backupsCount: Int = 0,
    val compressedBackupsCount: Int = 0,
    val tempCacheBytes: Long = 0L,
    val tempFilesCount: Int = 0,
    val freeStorageMb: Double = 0.0,
    val lastCompactionAt: Long? = null,
    val lastCompactionSavedBytes: Long = 0L
)

data class CompactionResultSummary(
    val beforeDbBytes: Long,
    val afterDbBytes: Long,
    val savedDbBytes: Long,
    val tempFilesDeleted: Int,
    val freedTempBytes: Long
)

data class BackupCleanupSummary(
    val deletedLocalCount: Int = 0,
    val deletedSafCount: Int = 0,
    val deletedDriveCount: Int = 0,
    val deletedLogCount: Int = 0,
    val freedBytes: Long = 0L
) {
    val totalDeletedFiles: Int
        get() = deletedLocalCount + deletedSafCount + deletedDriveCount
}

data class CompleteWipeSummary(
    val deletedFilesCount: Int = 0,
    val deletedSafFilesCount: Int = 0,
    val freedBytes: Long = 0L
)

