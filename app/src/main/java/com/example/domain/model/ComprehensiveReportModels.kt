package com.example.domain.model

import kotlinx.serialization.Serializable

enum class ReportPeriodMode(val labelAr: String) {
    DAILY("يومي"),
    WEEKLY("أسبوعي"),
    MONTHLY("شهري"),
    YEARLY("سنوي"),
    CUSTOM("مخصص")
}

enum class KpiMetricKey(val titleAr: String, val iconKey: String) {
    TOTAL_SALES("إجمالي المبيعات", "sales"),
    TOTAL_PURCHASES("إجمالي المشتريات", "purchases"),
    GROSS_PROFIT("الربح النقدي المحقق", "gross"),
    NET_PROFIT("صافي الربح النقدي الحقيقي", "net"),
    OPERATING_EXPENSES("المصاريف التشغيلية", "expenses"),
    OWNER_WITHDRAWALS("السحوبات الشخصية", "withdrawals"),
    CASH_RECEIVED("المقبوضات النقدية", "cash_in"),
    CASH_PAID("المدفوعات النقدية", "cash_out"),
    CUSTOMER_RECEIVABLES("ديون الزبائن لنا", "receivables"),
    SUPPLIER_PAYABLES("ديون الموردين علينا", "payables"),
    CASH_BALANCE("رصيد الصندوق الحالي", "cash_box"),
    INVENTORY_VALUE("قيمة المخزون بالتكلفة", "inventory"),
    TOTAL_CAPITAL("رأس المال الحالي", "capital"),
    RETURNS_AND_DISCOUNTS("المرتجعات والخصومات", "returns")
}

@Serializable
data class KpiCardMetric(
    val keyName: String,
    val titleAr: String,
    val valueUsd: Double,
    val valueSyp: Double,
    val prevPeriodUsd: Double? = null,
    val deltaPercent: Double? = null,
    val subtitle: String = ""
)

@Serializable
data class KpiDrillDownRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val amountUsd: Double,
    val amountSyp: Double,
    val dateLabel: String,
    val badge: String = "",
    val targetType: String = "", // SALE_INVOICE, PURCHASE_INVOICE, EXPENSE, WITHDRAWAL, DEBT, PAYMENT, PRODUCT, CAPITAL
    val targetId: String = ""
)

@Serializable
data class KpiDrillDownDetail(
    val titleAr: String,
    val summaryUsd: Double,
    val summarySyp: Double,
    val formulaNote: String,
    val rows: List<KpiDrillDownRow>
)

@Serializable
data class ProductPerformanceMetric(
    val productId: String,
    val sku: String,
    val productName: String,
    val categoryName: String,
    val unitName: String,
    val quantityMoved: Double,
    val revenueOrCostUsd: Double,
    val costUsd: Double,
    val profitUsd: Double,
    val marginPercent: Double
)

@Serializable
data class BestDayMetric(
    val dateKey: String,
    val invoiceCount: Int,
    val totalSalesUsd: Double,
    val totalProfitUsd: Double
)

@Serializable
data class SalesReportSummary(
    val invoiceCount: Int,
    val grossSalesUsd: Double,
    val netSalesUsd: Double,
    val cashSalesUsd: Double,
    val creditSalesUsd: Double,
    val collectedFromCustomersUsd: Double,
    val discountsUsd: Double,
    val returnsUsd: Double,
    val totalCogsUsd: Double,
    val grossProfitUsd: Double,
    val topSellingProducts: List<ProductPerformanceMetric>,
    val leastSellingProducts: List<ProductPerformanceMetric>,
    val bestDays: List<BestDayMetric>,
    val debtCollectionsInPeriodUsd: Double = 0.0,
    val expectedProfitFromCreditUsd: Double = 0.0,
    val realizedProfitFromCashSalesUsd: Double = 0.0,
    val realizedProfitFromDebtCollectionsUsd: Double = 0.0
)

@Serializable
data class SupplierSpendMetric(
    val supplierId: String,
    val supplierName: String,
    val invoiceCount: Int,
    val totalPurchasedUsd: Double,
    val paidUsd: Double,
    val remainingUsd: Double
)

@Serializable
data class PurchaseReportSummary(
    val invoiceCount: Int,
    val totalPurchasesUsd: Double,
    val cashPurchasesUsd: Double,
    val creditPurchasesUsd: Double,
    val paidToSuppliersUsd: Double,
    val remainingToSuppliersUsd: Double,
    val supplierReturnsUsd: Double,
    val purchasedGoodsCostUsd: Double,
    val topSuppliers: List<SupplierSpendMetric>,
    val topPurchasedProducts: List<ProductPerformanceMetric>
)

@Serializable
data class TrueProfitBreakdown(
    val grossSalesUsd: Double,
    val discountsUsd: Double,
    val salesReturnsUsd: Double,
    val netSalesUsd: Double,
    val movingWacCogsUsd: Double,
    val realizedGrossProfitUsd: Double,
    val operatingExpensesUsd: Double,
    val operatingLossesUsd: Double,
    val netOperatingProfitUsd: Double,
    val realizedNetProfitUsd: Double,
    val unrealizedInventoryRetailValueUsd: Double,
    val unrealizedInventoryPotentialProfitUsd: Double,
    val otherIncomeUsd: Double,
    val grossMarginPercent: Double,
    val netMarginPercent: Double,
    val cashSalesUsd: Double = 0.0,
    val creditSalesUsd: Double = 0.0,
    val debtCollectionsUsd: Double = 0.0,
    val totalCollectedCashUsd: Double = 0.0,
    val customerReceivablesUsd: Double = 0.0,
    val expectedProfitFromUncollectedUsd: Double = 0.0,
    val realizedProfitFromCashSalesUsd: Double = 0.0,
    val realizedProfitFromDebtCollectionsUsd: Double = 0.0,
    val totalAccountingCogsUsd: Double = movingWacCogsUsd,
    val totalAccountingGrossProfitUsd: Double = realizedGrossProfitUsd
)

object MoneyOutflowCategories {
    val ALL: List<String> = listOf(
        "سحب شخصي للمالك",
        "رواتب الموظفين",
        "إيجار المحل",
        "كهرباء وماء",
        "نقل وشحن",
        "صيانة",
        "ضيافة",
        "مشتريات تشغيلية",
        "مصاريف أخرى"
    )

    fun normalizeCategory(raw: String): String {
        val t = raw.trim()
        return when {
            t == "سحب شخصي للمالك" || t.contains("سحب") -> "سحب شخصي للمالك"
            t == "رواتب الموظفين" || t.contains("راتب") || t.contains("رواتب") -> "رواتب الموظفين"
            t == "إيجار المحل" || t.contains("ايجار") || t.contains("إيجار") -> "إيجار المحل"
            t == "كهرباء وماء" || t.contains("كهرباء") || t.contains("ماء") || t.contains("مياه") -> "كهرباء وماء"
            t == "نقل وشحن" || t.contains("نقل") || t.contains("شحن") -> "نقل وشحن"
            t == "صيانة" -> "صيانة"
            t == "ضيافة" -> "ضيافة"
            t == "مشتريات تشغيلية" -> "مشتريات تشغيلية"
            else -> "مصاريف أخرى"
        }
    }
}

@Serializable
data class ExpenseCategoryBreakdown(
    val category: String,
    val totalUsd: Double,
    val totalSyp: Double,
    val sharePercent: Double,
    val count: Int,
    val isWithdrawal: Boolean = false
)

@Serializable
data class MoneyMovementRow(
    val id: String,
    val type: String, // EXPENSE or WITHDRAWAL
    val category: String,
    val amountOriginal: Double,
    val currency: String,
    val amountUsd: Double,
    val amountSyp: Double,
    val paymentMethod: String,
    val recordedByName: String,
    val note: String?,
    val attachmentName: String?,
    val timestamp: Long
)

@Serializable
data class CashFlowLine(
    val label: String,
    val amountUsd: Double,
    val amountSyp: Double,
    val isInflow: Boolean
)

@Serializable
data class CashFlowStatement(
    val openingCashUsd: Double,
    val cashSalesReceivedUsd: Double,
    val customerDebtCollectionsUsd: Double,
    val capitalAdditionsCashUsd: Double,
    val totalInflowsUsd: Double,
    val cashPurchasesPaidUsd: Double,
    val supplierDebtPaymentsUsd: Double,
    val customerReturnRefundsUsd: Double = 0.0,
    val operatingExpensesPaidUsd: Double,
    val ownerWithdrawalsUsd: Double,
    val capitalReductionsUsd: Double,
    val totalOutflowsUsd: Double,
    val netPeriodCashFlowUsd: Double,
    val closingCashUsd: Double,
    val latestClosingActualUsd: Double? = null,
    val latestClosingVarianceUsd: Double? = null,
    val lines: List<CashFlowLine>
)

@Serializable
data class CapitalBalanceSheet(
    val paidInCapitalUsd: Double,
    val cashBalanceUsd: Double,
    val inventoryCostValueUsd: Double,
    val customerReceivablesUsd: Double,
    val otherAssetsUsd: Double,
    val totalAssetsUsd: Double,
    val supplierPayablesUsd: Double,
    val totalLiabilitiesUsd: Double,
    val netCapitalEquityUsd: Double,
    val accumulatedNetProfitUsd: Double,
    val cumulativeWithdrawalsUsd: Double,
    val equationBalanced: Boolean
)

enum class SupportedStocktakeUnit(val labelAr: String, val multiplierToBase: Double) {
    PIECE("قطعة", 1.0),
    CARTON("كرتون", 12.0),
    DOZEN("دستة", 12.0),
    METER("متر", 1.0);

    companion object {
        fun fromLabel(label: String): SupportedStocktakeUnit =
            entries.firstOrNull { it.labelAr == label } ?: PIECE
    }
}

data class StocktakeDraftRow(
    val productId: String,
    val sku: String,
    val barcode: String?,
    val productName: String,
    val categoryId: String,
    val categoryName: String,
    val baseUnit: String,
    val unitsPerWholesale: Double,
    val systemQty: Double,
    val minAlertQuantity: Double,
    val unitCostUsd: Double,
    val retailPriceUsd: Double,
    val lastSoldAt: Long?,
    val countedQtyInputText: String,
    val selectedUnit: String,
    val countedBaseQty: Double,
    val differenceQty: Double,
    val differenceValueUsd: Double,
    val isLowStock: Boolean,
    val isOutOfStock: Boolean,
    val isSlowMoving: Boolean,
    val wholesaleUnit: String = "كرتون"
)

@Serializable
data class ChartDataPoint(
    val label: String,
    val primaryValue: Double,
    val secondaryValue: Double = 0.0
)

@Serializable
data class ComprehensiveChartBundle(
    val salesVsPurchases: List<ChartDataPoint>,
    val grossVsNetProfit: List<ChartDataPoint>,
    val expensesDistribution: List<ChartDataPoint>,
    val cashInVsOut: List<ChartDataPoint>,
    val inventoryByCategory: List<ChartDataPoint>,
    val topProductsSales: List<ChartDataPoint>,
    val monthlyProfitTrend: List<ChartDataPoint>,
    val receivablesVsPayables: List<ChartDataPoint>
)

@Serializable
data class PeriodComparisonMetric(
    val label: String,
    val currentUsd: Double,
    val previousUsd: Double,
    val deltaUsd: Double,
    val deltaPercent: Double? = null
)

@Serializable
data class PeriodComparisonSummary(
    val previousPeriodLabel: String = "",
    val salesComparison: PeriodComparisonMetric? = null,
    val purchasesComparison: PeriodComparisonMetric? = null,
    val grossProfitComparison: PeriodComparisonMetric? = null,
    val netProfitComparison: PeriodComparisonMetric? = null,
    val collectedCashComparison: PeriodComparisonMetric? = null,
    val expensesComparison: PeriodComparisonMetric? = null
)

@Serializable
data class CategoryProfitMetric(
    val categoryId: String,
    val categoryName: String,
    val soldQuantity: Double,
    val revenueUsd: Double,
    val cogsUsd: Double,
    val realizedProfitUsd: Double,
    val marginPercent: Double,
    val sharePercent: Double
)

@Serializable
data class EmployeePerformanceMetric(
    val userId: String,
    val userName: String,
    val role: String = "WORKER",
    val invoiceCount: Int,
    val salesUsd: Double,
    val costUsd: Double,
    val realizedProfitUsd: Double,
    val cashCollectedUsd: Double,
    val creditSalesUsd: Double,
    val returnsCount: Int = 0,
    val returnsUsd: Double = 0.0,
    val discountGivenUsd: Double = 0.0,
    val sensitiveAuditCount: Int = 0,
    val unusualAuditCount: Int = 0,
    val evaluationSummary: String = ""
)

@Serializable
data class CashClosingSummaryMetric(
    val id: String,
    val closingDateKey: String,
    val expectedCashUsd: Double,
    val actualCountedUsd: Double,
    val varianceUsd: Double,
    val closedByUserName: String,
    val createdAt: Long
)

@Serializable
data class ComprehensiveFinancialReport(
    val generatedAt: Long,
    val periodMode: String,
    val periodTitle: String,
    val dateRangeLabel: String,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val exchangeRateUsed: Double,
    val kpis: List<KpiCardMetric>,
    val salesSummary: SalesReportSummary,
    val purchaseSummary: PurchaseReportSummary,
    val profitBreakdown: TrueProfitBreakdown,
    val outflowCategories: List<ExpenseCategoryBreakdown>,
    val moneyMovements: List<MoneyMovementRow>,
    val cashFlow: CashFlowStatement,
    val capitalSheet: CapitalBalanceSheet,
    val charts: ComprehensiveChartBundle,
    val smartInsights: List<String>,
    val lowStockProductsCount: Int,
    val reorderAlertProductsCount: Int,
    val stagnantProductsCount: Int,
    val totalProductsCount: Int,
    val momComparison: PeriodComparisonSummary? = null,
    val yoyComparison: PeriodComparisonSummary? = null,
    val categoryProfits: List<CategoryProfitMetric> = emptyList(),
    val employeePerformances: List<EmployeePerformanceMetric> = emptyList(),
    val cashClosingsInPeriod: List<CashClosingSummaryMetric> = emptyList()
)
