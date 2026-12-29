package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.LocalAdvisorCoordinator
import com.example.core.ai.LocalLlmRuntimeState
import com.example.core.ai.ModelInstallState
import com.example.core.export.ComprehensiveReportExporter
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.security.AppSigningFingerprints
import com.example.core.security.AppSigningInfoHelper
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.backup.JsonRestoreMode
import com.example.data.local.dao.InventorySummaryStatsRow
import com.example.data.local.dao.SupplierPurchaseSummaryRow
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.MonthlyReportArchiveEntity
import com.example.data.local.entity.OtherAssetEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.PurchaseInvoiceItemEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.StocktakeItemEntity
import com.example.data.local.entity.StocktakeSessionEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.StocktakeLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.AdvisorInventoryAlertItem
import com.example.domain.engine.AdvisorInventorySnapshot
import com.example.domain.engine.AnalyticsInsightsCalculator
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.DebtAgingSummary
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.domain.engine.MonthOverMonthComparison
import com.example.domain.engine.PeriodWindow
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.KpiDrillDownDetail
import com.example.domain.model.KpiMetricKey
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.StocktakeDraftRow
import com.example.domain.model.SupportedStocktakeUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

enum class StocktakeFilter(val labelAr: String) {
    ALL("الكل"),
    LOW_OR_OUT("عجز / نافد"),
    REORDER("حد الطلب"),
    SLOW_MOVING("راكد (+30 يوم)"),
    VARIANCES("فروقات الجرد")
}

data class AdvisorChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val modelUsed: String? = null,
    val groundingSummary: String? = null
)

data class SaleInvoiceModalData(
    val invoice: SalesInvoiceEntity,
    val items: List<SalesInvoiceItemEntity>,
    val customerPhone: String? = null,
    val customerAddress: String? = null
)

data class PurchaseInvoiceModalData(
    val invoice: PurchaseInvoiceEntity,
    val items: List<PurchaseInvoiceItemEntity>
)

data class ShareableExportFile(
    val file: File,
    val mimeType: String
)

private data class PeriodSelectionState(
    val mode: ReportPeriodMode = ReportPeriodMode.MONTHLY,
    val year: Int = Calendar.getInstance().get(Calendar.YEAR),
    val monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH),
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null
)

private data class BaseDatasetBundle(
    val referencedProducts: List<ProductEntity>,
    val inventorySummary: InventorySummaryStatsRow,
    val categoryValuations: Map<String, Double>,
    val categories: List<CategoryEntity>,
    val salesInvoices: List<SalesInvoiceEntity>,
    val salesItems: List<SalesInvoiceItemEntity>,
    val purchaseInvoices: List<PurchaseInvoiceEntity>,
    val purchaseItems: List<PurchaseInvoiceItemEntity>,
    val returns: List<ReturnEntity>,
    val payments: List<PaymentEntity>,
    val debts: List<DebtEntity>,
    val expenses: List<ExpenseEntity>,
    val withdrawals: List<OwnerWithdrawalEntity>,
    val capitalEntries: List<CapitalEntity>,
    val cashClosings: List<CashClosingEntity>,
    val otherAssets: List<OtherAssetEntity>,
    val rateHistory: List<ExchangeRateEntity>,
    val currentRate: Double,
    val users: List<UserEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList()
)

private data class StocktakeQuerySpec(
    val query: String,
    val filter: StocktakeFilter,
    val limit: Int,
    val editedIds: List<String>
)

private data class ReportComputationBundle(
    val period: PeriodSelectionState,
    val report: ComprehensiveFinancialReport,
    val periodSales: List<SalesInvoiceEntity>,
    val periodPurchases: List<PurchaseInvoiceEntity>,
    val otherAssets: List<OtherAssetEntity>,
    val debtAging: DebtAgingSummary,
    val prefs: AppPreferences,
    val session: ActiveSession?
)

private data class StocktakeBundle(
    val rows: List<StocktakeDraftRow>,
    val filteredCount: Int,
    val hasMore: Boolean,
    val filter: StocktakeFilter,
    val query: String
)

data class ComprehensiveReportsUiState(
    val periodMode: ReportPeriodMode = ReportPeriodMode.MONTHLY,
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH),
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
    val report: ComprehensiveFinancialReport? = null,
    val periodSalesInvoices: List<SalesInvoiceEntity> = emptyList(),
    val periodPurchaseInvoices: List<PurchaseInvoiceEntity> = emptyList(),
    val otherAssets: List<OtherAssetEntity> = emptyList(),
    val stocktakeRows: List<StocktakeDraftRow> = emptyList(),
    val filteredStocktakeCount: Int = 0,
    val hasMoreStocktakeRows: Boolean = false,
    val stocktakeSessions: List<StocktakeSessionEntity> = emptyList(),
    val stocktakeFilter: StocktakeFilter = StocktakeFilter.ALL,
    val stocktakeQuery: String = "",
    val archives: List<MonthlyReportArchiveEntity> = emptyList(),
    val monthOverMonth: MonthOverMonthComparison? = null,
    val debtAging: DebtAgingSummary = DebtAgingSummary(),
    val topSuppliers: List<SupplierPurchaseSummaryRow> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val canViewReports: Boolean = false,
    val canViewProfits: Boolean = false,
    val canViewCostPrice: Boolean = false,
    val isAdmin: Boolean = false,
    val isBusy: Boolean = false
)

@HiltViewModel
class ComprehensiveReportsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val inventoryRepository: InventoryRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val exporter: ComprehensiveReportExporter,
    private val pdfGenerator: PdfInvoiceGenerator,
    private val printerManager: EscPosPrinterManager,
    private val jsonPortabilityManager: JsonDatabasePortabilityManager,
    private val advisorCoordinator: LocalAdvisorCoordinator
) : ViewModel() {

    private val jsonSerializer = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val periodSelection = MutableStateFlow(PeriodSelectionState())
    private val stocktakeInputs = MutableStateFlow<Map<String, String>>(emptyMap())
    private val stocktakeUnitOverrides = MutableStateFlow<Map<String, String>>(emptyMap())
    private val stocktakeFilterFlow = MutableStateFlow(StocktakeFilter.ALL)
    private val stocktakeQueryFlow = MutableStateFlow("")
    private val _stocktakeLimit = MutableStateFlow(STOCKTAKE_PAGE_SIZE)
    private val isBusyFlow = MutableStateFlow(false)

    private var latestDataset: FinancialDatasetInput? = null
    private var latestWindow: PeriodWindow? = null

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val isAdvisorThinking: StateFlow<Boolean> = advisorCoordinator.isProcessingQuestion
    val advisorRuntimeState: StateFlow<LocalLlmRuntimeState> = advisorCoordinator.runtimeState
    val advisorDownloadedModelsCount: StateFlow<Int> = advisorCoordinator.modelsState
        .map { items -> items.count { it.installState is ModelInstallState.Downloaded } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _drillDownDetail = MutableStateFlow<KpiDrillDownDetail?>(null)
    val drillDownDetail: StateFlow<KpiDrillDownDetail?> = _drillDownDetail.asStateFlow()

    private val _saleModalData = MutableStateFlow<SaleInvoiceModalData?>(null)
    val saleModalData: StateFlow<SaleInvoiceModalData?> = _saleModalData.asStateFlow()

    private val _purchaseModalData = MutableStateFlow<PurchaseInvoiceModalData?>(null)
    val purchaseModalData: StateFlow<PurchaseInvoiceModalData?> = _purchaseModalData.asStateFlow()

    private val _selectedSessionItems = MutableStateFlow<Pair<StocktakeSessionEntity, List<StocktakeItemEntity>>?>(null)
    val selectedSessionItems: StateFlow<Pair<StocktakeSessionEntity, List<StocktakeItemEntity>>?> = _selectedSessionItems.asStateFlow()

    private val _selectedArchiveReport = MutableStateFlow<Pair<MonthlyReportArchiveEntity, ComprehensiveFinancialReport?>?>(null)
    val selectedArchiveReport: StateFlow<Pair<MonthlyReportArchiveEntity, ComprehensiveFinancialReport?>?> = _selectedArchiveReport.asStateFlow()

    private val _shareableFile = MutableStateFlow<ShareableExportFile?>(null)
    val shareableFile: StateFlow<ShareableExportFile?> = _shareableFile.asStateFlow()

    private val welcomeMessage = AdvisorChatMessage(
        id = "welcome",
        isUser = false,
        text = "أهلاً بك في المستشار المحاسبي المحلي لمتجر خردوات المامو. أعمل 100% محلياً على قاعدة SQLite الكاملة دون إنترنت. يمكنك أيضاً تحميل نماذج ذكاء اصطناعي محلية (خفيف / متوسط / قوي) من إدارة النماذج.",
        modelUsed = "المستشار المحلي"
    )

    val advisorMessages: StateFlow<List<AdvisorChatMessage>> = advisorCoordinator.messages
        .map { persisted ->
            if (persisted.isEmpty()) {
                listOf(welcomeMessage)
            } else {
                persisted.map { entity ->
                    AdvisorChatMessage(
                        id = entity.id,
                        isUser = entity.isUser,
                        text = entity.messageText,
                        timestamp = entity.createdAt,
                        modelUsed = entity.modelName,
                        groundingSummary = entity.groundingSummary
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(welcomeMessage))

    private val _inspectedJsonBundle = MutableStateFlow<JsonPortableDatabaseBundle?>(null)
    val inspectedJsonBundle: StateFlow<JsonPortableDatabaseBundle?> = _inspectedJsonBundle.asStateFlow()

    val appSigningFingerprints: AppSigningFingerprints by lazy {
        AppSigningInfoHelper.readCurrentAppSigningFingerprints(context)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val inventoryStatsAndValFlow = combine(
        inventoryRepository.latestRate,
        preferencesRepository.preferences
            .map { it.applyGlobalLowStockThreshold to it.lowStockThreshold }
            .distinctUntilChanged()
    ) { rate, thresholdPair ->
        rate to thresholdPair
    }.flatMapLatest { (rate, thresholdPair) ->
        val rateVal = rate?.usdToSypRate ?: 13500.0
        val (useGlobal, globalThreshold) = thresholdPair
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L
        combine(
            inventoryRepository.observeInventorySummaryStats(rateVal, thirtyDaysAgo, useGlobal, globalThreshold),
            inventoryRepository.observeInventoryValueByCategory(rateVal)
        ) { summary, catVals ->
            Triple(summary, catVals.associate { it.categoryId to it.totalCostUsd }, rateVal)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val referencedProductsFlow = combine(
        transactionRepository.allSalesItems,
        transactionRepository.allPurchaseItems
    ) { salesItems, purchaseItems ->
        (salesItems.asSequence().filter { !it.isDeleted }.map { it.productId } +
            purchaseItems.asSequence().filter { !it.isDeleted }.map { it.productId }).distinct().toList()
    }.mapLatest { ids ->
        inventoryRepository.getProductsByIds(ids)
    }

    private val catalogFlow = combine(
        inventoryStatsAndValFlow,
        referencedProductsFlow,
        inventoryRepository.categories,
        inventoryRepository.rateHistory,
        transactionRepository.otherAssets
    ) { statsTriple, refProds, cats, rates, assets ->
        arrayOf(statsTriple, refProds, cats, rates, assets)
    }

    private val ledgerPart1Flow = combine(
        transactionRepository.salesInvoices,
        transactionRepository.allSalesItems,
        transactionRepository.purchaseInvoices,
        transactionRepository.allPurchaseItems,
        transactionRepository.returns
    ) { sales, salesItems, purchases, purItems, returns ->
        arrayOf(sales, salesItems, purchases, purItems, returns)
    }

    private val ledgerPart2Flow = combine(
        transactionRepository.payments,
        transactionRepository.debts,
        transactionRepository.expenses,
        transactionRepository.withdrawals,
        combine(
            transactionRepository.capitalEntries,
            transactionRepository.cashClosings,
            transactionRepository.auditLogs,
            authRepository.allUsers
        ) { cap, close, audits, users -> arrayOf(cap, close, audits, users) }
    ) { payments, debts, expenses, withdrawals, extra ->
        arrayOf(payments, debts, expenses, withdrawals, extra[0], extra[1], extra[2], extra[3])
    }

    @Suppress("UNCHECKED_CAST")
    private val datasetFlow = combine(catalogFlow, ledgerPart1Flow, ledgerPart2Flow) { cat, p1, p2 ->
        val statsTriple = cat[0] as Triple<InventorySummaryStatsRow, Map<String, Double>, Double>
        BaseDatasetBundle(
            referencedProducts = cat[1] as List<ProductEntity>,
            inventorySummary = statsTriple.first,
            categoryValuations = statsTriple.second,
            currentRate = statsTriple.third,
            categories = cat[2] as List<CategoryEntity>,
            rateHistory = cat[3] as List<ExchangeRateEntity>,
            otherAssets = cat[4] as List<OtherAssetEntity>,
            salesInvoices = p1[0] as List<SalesInvoiceEntity>,
            salesItems = p1[1] as List<SalesInvoiceItemEntity>,
            purchaseInvoices = p1[2] as List<PurchaseInvoiceEntity>,
            purchaseItems = p1[3] as List<PurchaseInvoiceItemEntity>,
            returns = p1[4] as List<ReturnEntity>,
            payments = p2[0] as List<PaymentEntity>,
            debts = p2[1] as List<DebtEntity>,
            expenses = p2[2] as List<ExpenseEntity>,
            withdrawals = p2[3] as List<OwnerWithdrawalEntity>,
            capitalEntries = p2[4] as List<CapitalEntity>,
            cashClosings = p2[5] as List<CashClosingEntity>,
            auditLogs = p2[6] as List<AuditLogEntity>,
            users = p2[7] as List<UserEntity>
        )
    }

    private val reportBundleFlow = combine(
        datasetFlow,
        periodSelection,
        preferencesRepository.preferences,
        authRepository.activeSession
    ) { data, period, prefs, session ->
        val input = FinancialDatasetInput(
            products = data.referencedProducts,
            categories = data.categories,
            salesInvoices = data.salesInvoices,
            salesItems = data.salesItems,
            purchaseInvoices = data.purchaseInvoices,
            purchaseItems = data.purchaseItems,
            returns = data.returns,
            payments = data.payments,
            debts = data.debts,
            expenses = data.expenses,
            withdrawals = data.withdrawals,
            capitalEntries = data.capitalEntries,
            cashClosings = data.cashClosings,
            otherAssets = data.otherAssets,
            rateHistory = data.rateHistory,
            currentExchangeRate = data.currentRate,
            inventorySummaryOverride = data.inventorySummary,
            categoryValuationOverride = data.categoryValuations,
            useGlobalLowStockThreshold = prefs.applyGlobalLowStockThreshold,
            globalLowStockThreshold = prefs.lowStockThreshold,
            usdCurrencySymbol = prefs.usdCurrencySymbol,
            localCurrencySymbol = prefs.localCurrencySymbol,
            users = data.users,
            auditLogs = data.auditLogs
        )
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            mode = period.mode,
            year = period.year,
            monthZeroBased = period.monthZeroBased,
            customStartMillis = period.customStartMillis,
            customEndMillis = period.customEndMillis
        )
        latestDataset = input
        latestWindow = window

        val report = ComprehensiveFinancialEngine.buildReport(
            dataset = input,
            window = window,
            formulaMode = prefs.profitFormulaMode
        )

        val periodSales = data.salesInvoices
            .filter { !it.isDeleted && !it.isCancelled && it.createdAt in window.startMillis..window.endMillis }
            .sortedByDescending { it.createdAt }
        val periodPurchases = data.purchaseInvoices
            .filter { !it.isDeleted && !it.isCancelled && it.createdAt in window.startMillis..window.endMillis }
            .sortedByDescending { it.createdAt }

        val debtAging = AnalyticsInsightsCalculator.calculateDebtAging(
            debts = data.debts,
            nowMillis = System.currentTimeMillis(),
            partyTypeFilter = "CUSTOMER"
        )

        ReportComputationBundle(
            period = period,
            report = report,
            periodSales = periodSales,
            periodPurchases = periodPurchases,
            otherAssets = data.otherAssets.filter { !it.isDeleted },
            debtAging = debtAging,
            prefs = prefs,
            session = session
        )
    }.flowOn(Dispatchers.Default)

    @OptIn(FlowPreview::class)
    private val debouncedStocktakeQueryFlow = stocktakeQueryFlow
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val pagedStocktakeProductsFlow = combine(
        debouncedStocktakeQueryFlow,
        stocktakeFilterFlow,
        _stocktakeLimit,
        stocktakeInputs,
        preferencesRepository.preferences
            .map { it.applyGlobalLowStockThreshold to it.lowStockThreshold }
            .distinctUntilChanged()
    ) { q, filter, limit, inputs, thresh ->
        Triple(StocktakeQuerySpec(q, filter, limit, inputs.keys.toList()), thresh.first, thresh.second)
    }.flatMapLatest { (spec, useGlobal, globalThreshold) ->
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L
        if (spec.filter == StocktakeFilter.VARIANCES) {
            flow {
                val edited = inventoryRepository.getProductsByIds(spec.editedIds)
                val qLower = spec.query.trim().lowercase()
                val matched = edited.filter { p ->
                    !p.isDeleted && (qLower.isBlank() ||
                        p.name.lowercase().contains(qLower) ||
                        p.internalCode.lowercase().contains(qLower) ||
                        p.sku.lowercase().contains(qLower) ||
                        p.barcode.orEmpty().lowercase().contains(qLower))
                }
                emit(Triple(matched.take(spec.limit), matched.size, spec.limit))
            }
        } else {
            val sqlFilter = when (spec.filter) {
                StocktakeFilter.LOW_OR_OUT -> "LOW_OR_OUT"
                StocktakeFilter.REORDER -> "LOW_OR_OUT"
                StocktakeFilter.SLOW_MOVING -> "STAGNANT"
                else -> "ALL"
            }
            combine(
                inventoryRepository.observeProductsPaged(
                    query = spec.query,
                    categoryId = null,
                    onlyInStock = false,
                    stockFilter = sqlFilter,
                    stagnantCutoff = thirtyDaysAgo,
                    limit = spec.limit,
                    useGlobalThreshold = useGlobal,
                    globalThreshold = globalThreshold
                ),
                inventoryRepository.observeFilteredProductsCount(
                    query = spec.query,
                    categoryId = null,
                    onlyInStock = false,
                    stockFilter = sqlFilter,
                    stagnantCutoff = thirtyDaysAgo,
                    useGlobalThreshold = useGlobal,
                    globalThreshold = globalThreshold
                )
            ) { list, count -> Triple(list, count, spec.limit) }
        }
    }

    private val stocktakeControlsFlow = combine(
        stocktakeInputs,
        stocktakeUnitOverrides,
        stocktakeFilterFlow,
        stocktakeQueryFlow,
        preferencesRepository.preferences
            .map { it.applyGlobalLowStockThreshold to it.lowStockThreshold }
            .distinctUntilChanged()
    ) { inputs, units, filter, query, thresh ->
        arrayOf(inputs, units, filter, query, thresh.first, thresh.second)
    }

    @Suppress("UNCHECKED_CAST")
    private val stocktakeBundleFlow = combine(
        pagedStocktakeProductsFlow,
        inventoryRepository.categories,
        inventoryRepository.latestRate,
        stocktakeControlsFlow
    ) { pagedTriple, cats, latestRate, ctrl ->
        val (products, totalCount, limitUsed) = pagedTriple
        val inputCounts = ctrl[0] as Map<String, String>
        val unitOverrides = ctrl[1] as Map<String, String>
        val stFilter = ctrl[2] as StocktakeFilter
        val stQuery = ctrl[3] as String
        val useGlobal = ctrl[4] as Boolean
        val globalThreshold = ctrl[5] as Double

        val categoryMap = cats.associateBy { it.id }
        val currentRate = latestRate?.usdToSypRate ?: 13500.0
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L

        val mapped = products.filter { !it.isDeleted }.map { prod ->
            mapProductToStocktakeRow(
                prod = prod,
                categoryMap = categoryMap,
                currentRate = currentRate,
                inputCounts = inputCounts,
                unitOverrides = unitOverrides,
                thirtyDaysAgo = thirtyDaysAgo,
                useGlobalThreshold = useGlobal,
                globalThreshold = globalThreshold
            )
        }
        val finalRows = if (stFilter == StocktakeFilter.VARIANCES) {
            mapped.filter { abs(it.differenceQty) > 0.0001 }
        } else {
            mapped
        }
        val effectiveCount = if (stFilter == StocktakeFilter.VARIANCES) finalRows.size else totalCount
        StocktakeBundle(
            rows = finalRows,
            filteredCount = effectiveCount,
            hasMore = finalRows.size < effectiveCount && limitUsed < effectiveCount,
            filter = stFilter,
            query = stQuery
        )
    }.flowOn(Dispatchers.Default)

    private val archiveAndSessionMetaFlow = combine(
        transactionRepository.stocktakeSessions,
        transactionRepository.monthlyArchives,
        isBusyFlow
    ) { sessions, archives, busy ->
        Triple(sessions, archives, busy)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthOverMonthFlow = periodSelection
        .map { it.year to it.monthZeroBased }
        .distinctUntilChanged()
        .flatMapLatest { (year, monthZero) ->
            flow {
                val (currentBounds, prevBounds) = AnalyticsInsightsCalculator.monthAndPreviousMonthBounds(year, monthZero)
                val currentSummary = transactionRepository.getSalesRangeSummaryOnce(currentBounds.first, currentBounds.second)
                val prevSummary = transactionRepository.getSalesRangeSummaryOnce(prevBounds.first, prevBounds.second)
                val prevCal = Calendar.getInstance().apply {
                    set(year, monthZero, 1)
                    add(Calendar.MONTH, -1)
                }
                emit(
                    AnalyticsInsightsCalculator.calculateMonthOverMonth(
                        current = currentSummary,
                        previous = prevSummary,
                        currentMonthLabel = "${ComprehensiveFinancialEngine.arabicMonthName(monthZero)} $year",
                        previousMonthLabel = "${ComprehensiveFinancialEngine.arabicMonthName(prevCal.get(Calendar.MONTH))} ${prevCal.get(Calendar.YEAR)}"
                    )
                )
            }
        }
        .flowOn(Dispatchers.IO)

    private val insightsMetaFlow = combine(
        monthOverMonthFlow,
        transactionRepository.observeTopSuppliersSummary(8)
    ) { mom, topSuppliers -> mom to topSuppliers }

    val uiState: StateFlow<ComprehensiveReportsUiState> = combine(
        reportBundleFlow,
        stocktakeBundleFlow,
        archiveAndSessionMetaFlow,
        insightsMetaFlow
    ) { repBundle, stBundle, meta, insights ->
        val perms = repBundle.session?.permissions
        ComprehensiveReportsUiState(
            periodMode = repBundle.period.mode,
            selectedYear = repBundle.period.year,
            selectedMonthZeroBased = repBundle.period.monthZeroBased,
            customStartMillis = repBundle.period.customStartMillis,
            customEndMillis = repBundle.period.customEndMillis,
            report = repBundle.report,
            periodSalesInvoices = repBundle.periodSales,
            periodPurchaseInvoices = repBundle.periodPurchases,
            otherAssets = repBundle.otherAssets,
            stocktakeRows = stBundle.rows,
            filteredStocktakeCount = stBundle.filteredCount,
            hasMoreStocktakeRows = stBundle.hasMore,
            stocktakeSessions = meta.first,
            stocktakeFilter = stBundle.filter,
            stocktakeQuery = stBundle.query,
            archives = meta.second,
            monthOverMonth = insights.first,
            debtAging = repBundle.debtAging,
            topSuppliers = insights.second,
            preferences = repBundle.prefs,
            canViewReports = perms?.canViewReports ?: false,
            canViewProfits = perms?.canViewProfits ?: false,
            canViewCostPrice = perms?.canViewCostPrice ?: false,
            isAdmin = repBundle.session?.user?.role == "ADMIN",
            isBusy = meta.third
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ComprehensiveReportsUiState()
    )

    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearDrillDown() { _drillDownDetail.value = null }
    fun clearSaleModal() { _saleModalData.value = null }
    fun clearPurchaseModal() { _purchaseModalData.value = null }
    fun clearSessionDetails() { _selectedSessionItems.value = null }
    fun clearArchiveModal() { _selectedArchiveReport.value = null }
    fun clearShareableFile() { _shareableFile.value = null }
    fun clearInspectedJsonBundle() { _inspectedJsonBundle.value = null }

    fun setPeriodMode(mode: ReportPeriodMode) {
        periodSelection.update { it.copy(mode = mode) }
    }

    fun selectMonthYear(year: Int, monthZeroBased: Int) {
        periodSelection.update {
            it.copy(mode = ReportPeriodMode.MONTHLY, year = year, monthZeroBased = monthZeroBased)
        }
    }

    fun shiftMonth(delta: Int) {
        periodSelection.update { cur ->
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, cur.year)
                set(Calendar.MONTH, cur.monthZeroBased)
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, delta)
            }
            cur.copy(
                mode = ReportPeriodMode.MONTHLY,
                year = cal.get(Calendar.YEAR),
                monthZeroBased = cal.get(Calendar.MONTH)
            )
        }
    }

    fun shiftYear(delta: Int) {
        periodSelection.update { cur ->
            cur.copy(
                mode = ReportPeriodMode.YEARLY,
                year = (cur.year + delta).coerceIn(2000, 2100)
            )
        }
    }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        periodSelection.update {
            it.copy(
                mode = ReportPeriodMode.CUSTOM,
                customStartMillis = minOf(startMillis, endMillis),
                customEndMillis = maxOf(startMillis, endMillis)
            )
        }
    }

    fun openKpiDrillDown(keyName: String) {
        val dataset = latestDataset ?: return
        val window = latestWindow ?: return
        val key = runCatching { KpiMetricKey.valueOf(keyName) }.getOrNull() ?: return
        val state = uiState.value
        if ((key == KpiMetricKey.GROSS_PROFIT || key == KpiMetricKey.NET_PROFIT) && !state.canViewProfits) {
            _statusMessage.value = "عرض تفاصيل الأرباح متاح للمدير أو المخوّلين فقط"
            return
        }
        if (key == KpiMetricKey.INVENTORY_VALUE && !state.canViewCostPrice) {
            _statusMessage.value = "عرض تفاصيل التكلفة متاح للمدير أو المخوّلين فقط"
            return
        }
        viewModelScope.launch {
            val effectiveDataset = if (key == KpiMetricKey.INVENTORY_VALUE) {
                val topProducts = inventoryRepository.getTopInventoryValueProductsOnce(dataset.currentExchangeRate, 60)
                dataset.copy(products = topProducts)
            } else {
                dataset
            }
            _drillDownDetail.value = withContext(Dispatchers.Default) {
                ComprehensiveFinancialEngine.buildKpiDrillDown(key, effectiveDataset, window)
            }
        }
    }

    fun openSaleInvoiceDetails(invoiceId: String) {
        viewModelScope.launch {
            val inv = transactionRepository.getSalesInvoiceById(invoiceId)
            if (inv == null) {
                _statusMessage.value = "تعذر العثور على الفاتورة المطلوبة"
                return@launch
            }
            val items = transactionRepository.getSalesInvoiceItems(invoiceId)
            val customer = inv.customerId?.let { transactionRepository.getCustomerById(it) }
            _saleModalData.value = SaleInvoiceModalData(inv, items, customer?.phone, customer?.address)
        }
    }

    fun openPurchaseInvoiceDetails(invoiceId: String) {
        viewModelScope.launch {
            val inv = transactionRepository.getPurchaseInvoiceById(invoiceId)
            if (inv == null) {
                _statusMessage.value = "تعذر العثور على فاتورة الشراء"
                return@launch
            }
            val items = transactionRepository.getPurchaseInvoiceItems(invoiceId)
            _purchaseModalData.value = PurchaseInvoiceModalData(inv, items)
        }
    }

    fun printSaleA4(context: Context, modal: SaleInvoiceModalData) {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            printerManager.printA4ViaAndroidPrintService(
                context,
                modal.invoice,
                modal.items,
                prefs,
                modal.customerPhone,
                modal.customerAddress
            )
        }
    }

    fun shareSalePdf(modal: SaleInvoiceModalData) {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val file = withContext(Dispatchers.IO) {
                pdfGenerator.generateSalesInvoicePdf(
                    modal.invoice,
                    modal.items,
                    prefs,
                    modal.customerPhone,
                    modal.customerAddress
                )
            }
            _shareableFile.value = ShareableExportFile(file, "application/pdf")
        }
    }

    fun sharePurchasePdf(modal: PurchaseInvoiceModalData) {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val file = withContext(Dispatchers.IO) {
                pdfGenerator.generatePurchaseInvoicePdf(modal.invoice, modal.items, prefs)
            }
            _shareableFile.value = ShareableExportFile(file, "application/pdf")
        }
    }

    // Stocktaking actions
    fun setStocktakeFilter(filter: StocktakeFilter) {
        stocktakeFilterFlow.value = filter
        _stocktakeLimit.value = STOCKTAKE_PAGE_SIZE
    }

    fun setStocktakeQuery(query: String) {
        stocktakeQueryFlow.value = if (query.trim().startsWith(com.example.core.printing.QrCodeGenerator.PAYLOAD_PREFIX, ignoreCase = true)) {
            com.example.core.printing.QrCodeGenerator.extractLookupCode(query)
        } else {
            query
        }
        _stocktakeLimit.value = STOCKTAKE_PAGE_SIZE
    }

    fun loadMoreStocktakeRows() {
        _stocktakeLimit.update { it + STOCKTAKE_PAGE_SIZE }
    }

    fun updateStocktakeCount(productId: String, rawText: String) {
        stocktakeInputs.update { it + (productId to rawText) }
    }

    fun updateStocktakeUnit(productId: String, unitLabel: String) {
        stocktakeUnitOverrides.update { it + (productId to unitLabel) }
        val existingRow = uiState.value.stocktakeRows.firstOrNull { it.productId == productId }
        if (existingRow != null && !stocktakeInputs.value.containsKey(productId)) {
            val converted = convertBaseToSelectedUnit(
                baseQty = existingRow.systemQty,
                selectedUnit = unitLabel,
                productBaseUnit = existingRow.baseUnit,
                productWholesaleUnit = existingRow.wholesaleUnit,
                unitsPerWholesale = existingRow.unitsPerWholesale
            )
            stocktakeInputs.update { it + (productId to formatCleanNumber(converted)) }
        }
    }

    fun resetStocktakeInputs() {
        stocktakeInputs.value = emptyMap()
        stocktakeUnitOverrides.value = emptyMap()
    }

    fun saveStocktakeSession(title: String, applyReconciliation: Boolean, note: String?) {
        val state = uiState.value
        val user = authRepository.activeSession.value?.user
        if (user == null) {
            _statusMessage.value = "يرجى تسجيل الدخول أولاً"
            return
        }
        viewModelScope.launch {
            isBusyFlow.value = true
            val currentRate = state.report?.exchangeRateUsed ?: inventoryRepository.getCurrentRateOrDefault()
            val categories = withContext(Dispatchers.IO) { inventoryRepository.categories.first() }
            val categoryMap = categories.associateBy { it.id }
            val inputCounts = stocktakeInputs.value
            val unitOverrides = stocktakeUnitOverrides.value
            val editedIds = (inputCounts.keys + unitOverrides.keys).distinct()
            val editedRows = if (editedIds.isNotEmpty()) {
                val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L
                withContext(Dispatchers.IO) { inventoryRepository.getProductsByIds(editedIds) }
                    .filter { !it.isDeleted }
                    .map { prod ->
                        mapProductToStocktakeRow(prod, categoryMap, currentRate, inputCounts, unitOverrides, thirtyDaysAgo)
                    }
            } else {
                emptyList()
            }
            val rows = (editedRows + state.stocktakeRows).distinctBy { it.productId }
            if (rows.isEmpty()) {
                _statusMessage.value = "لا توجد أصناف في المخزون للجرد"
                isBusyFlow.value = false
                return@launch
            }
            val lines = rows.map { r ->
                val rawQty = r.countedQtyInputText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: r.systemQty
                StocktakeLineInput(
                    productId = r.productId,
                    countedQtyInput = rawQty,
                    countedUnitName = r.selectedUnit,
                    countedQtyInBaseUnit = r.countedBaseQty
                )
            }
            withContext(Dispatchers.IO) {
                transactionRepository.saveStocktakeSession(
                    title = title.ifBlank { "جرد المستودع - ${state.report?.periodTitle.orEmpty()}" },
                    lines = lines,
                    applyReconciliation = applyReconciliation,
                    note = note,
                    userId = user.id,
                    userName = user.name
                )
            }.onSuccess { session ->
                resetStocktakeInputs()
                _statusMessage.value = if (applyReconciliation) {
                    "تم اعتماد الجرد وتسوية المخزون وتسجيل حركات الفروقات (${session.varianceItemsCount} صنف) ✓"
                } else {
                    "تم حفظ معاينة الجرد وتوثيق الفروقات دون تعديل كميات المخزون ✓"
                }
            }.onFailure {
                _statusMessage.value = "تعذر حفظ الجرد: ${it.localizedMessage}"
            }
            isBusyFlow.value = false
        }
    }

    fun openStocktakeSessionDetails(session: StocktakeSessionEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getStocktakeItems(session.id)
            _selectedSessionItems.value = session to items
        }
    }

    // Other Assets (for Capital & Balance Sheet)
    fun addOtherAsset(name: String, assetType: String, amount: Double, currency: CurrencyCode, note: String?) {
        val user = authRepository.activeSession.value?.user ?: return
        viewModelScope.launch {
            transactionRepository.addOtherAsset(name, assetType, amount, currency, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تمت إضافة الأصل: ${it.name} ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteOtherAsset(id: String) {
        val user = authRepository.activeSession.value?.user ?: return
        viewModelScope.launch {
            transactionRepository.deleteOtherAsset(id, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم حذف الأصل من الميزانية" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // Archives
    fun saveCurrentReportToArchive() {
        val state = uiState.value
        val report = state.report ?: return
        val user = authRepository.activeSession.value?.user ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            val snapshotJson = withContext(Dispatchers.Default) { jsonSerializer.encodeToString(report) }
            val periodKey = if (state.periodMode == ReportPeriodMode.MONTHLY) {
                String.format(Locale.US, "%04d-%02d", state.selectedYear, state.selectedMonthZeroBased + 1)
            } else {
                "${state.periodMode.name}_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(report.periodStartMillis))}"
            }
            val pb = report.profitBreakdown
            val bs = report.capitalSheet
            val archive = MonthlyReportArchiveEntity(
                periodKey = periodKey,
                title = report.periodTitle,
                periodMode = state.periodMode.name,
                periodStartMillis = report.periodStartMillis,
                periodEndMillis = report.periodEndMillis,
                exchangeRate = report.exchangeRateUsed,
                totalSalesUsd = report.salesSummary.netSalesUsd,
                totalPurchasesUsd = report.purchaseSummary.totalPurchasesUsd,
                grossProfitUsd = pb.realizedGrossProfitUsd,
                netProfitUsd = pb.realizedNetProfitUsd,
                operatingExpensesUsd = pb.operatingExpensesUsd,
                withdrawalsUsd = report.cashFlow.ownerWithdrawalsUsd,
                cashBalanceUsd = bs.cashBalanceUsd,
                inventoryValueUsd = bs.inventoryCostValueUsd,
                totalCapitalUsd = bs.netCapitalEquityUsd,
                snapshotJson = snapshotJson,
                createdByUserName = user.name,
                createdBy = user.id
            )
            transactionRepository.saveMonthlyReportArchive(archive, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم حفظ التقرير في الأرشيف الشهري المعتمد ✓" }
                .onFailure { _statusMessage.value = "تعذر الأرشفة: ${it.localizedMessage}" }
            isBusyFlow.value = false
        }
    }

    fun openArchivedReport(archive: MonthlyReportArchiveEntity) {
        val parsed = runCatching {
            jsonSerializer.decodeFromString<ComprehensiveFinancialReport>(archive.snapshotJson)
        }.getOrNull()
        _selectedArchiveReport.value = archive to parsed
    }

    fun deleteArchive(id: String) {
        viewModelScope.launch {
            transactionRepository.deleteMonthlyReportArchive(id)
                .onSuccess { _statusMessage.value = "تم حذف التقرير من الأرشيف" }
        }
    }

    fun exportOrPrintArchivedReport(context: Context, archive: MonthlyReportArchiveEntity, printDirect: Boolean) {
        val state = uiState.value
        viewModelScope.launch {
            isBusyFlow.value = true
            val file = withContext(Dispatchers.IO) {
                exporter.generateArchivedReportPdf(archive, state.preferences, state.canViewProfits, state.canViewCostPrice)
            }
            isBusyFlow.value = false
            if (printDirect) {
                printerManager.printPdfFile(context, file, archive.title)
            } else {
                _shareableFile.value = ShareableExportFile(file, "application/pdf")
            }
        }
    }

    // Exports & Print for Live Report
    fun exportCurrentReportPdf(context: Context, printDirect: Boolean) {
        val state = uiState.value
        val report = state.report ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            val file = withContext(Dispatchers.IO) {
                val categories = inventoryRepository.categories.first()
                val exportRows = buildAllStocktakeDraftRowsForExport(report.exchangeRateUsed, categories)
                exporter.generateComprehensiveReportPdf(
                    report = report,
                    stocktakeRows = exportRows,
                    prefs = state.preferences,
                    showProfits = state.canViewProfits,
                    showCosts = state.canViewCostPrice
                )
            }
            isBusyFlow.value = false
            if (printDirect) {
                printerManager.printPdfFile(context, file, report.periodTitle)
            } else {
                _shareableFile.value = ShareableExportFile(file, "application/pdf")
            }
        }
    }

    fun shareCurrentReportExcel() {
        val state = uiState.value
        val report = state.report ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            val file = withContext(Dispatchers.IO) {
                val categories = inventoryRepository.categories.first()
                val exportRows = buildAllStocktakeDraftRowsForExport(report.exchangeRateUsed, categories)
                exporter.generateComprehensiveWorkbookFile(
                    report = report,
                    stocktakeRows = exportRows,
                    showProfits = state.canViewProfits,
                    showCosts = state.canViewCostPrice,
                    prefs = state.preferences
                )
            }
            isBusyFlow.value = false
            _shareableFile.value = ShareableExportFile(
                file,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            )
        }
    }

    fun exportCurrentReportExcelToUri(uri: Uri) {
        val state = uiState.value
        val report = state.report ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            runCatching {
                withContext(Dispatchers.IO) {
                    val categories = inventoryRepository.categories.first()
                    val exportRows = buildAllStocktakeDraftRowsForExport(report.exchangeRateUsed, categories)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        exporter.exportComprehensiveWorkbookXlsx(
                            outputStream = out,
                            report = report,
                            stocktakeRows = exportRows,
                            showProfits = state.canViewProfits,
                            showCosts = state.canViewCostPrice,
                            prefs = state.preferences
                        )
                    } ?: error("تعذر فتح الملف لحفظ Excel")
                }
            }.onSuccess {
                _statusMessage.value = "تم تصدير ملف Excel متعدد الأوراق بنجاح ✓"
            }.onFailure {
                _statusMessage.value = "فشل تصدير Excel: ${it.localizedMessage}"
            }
            isBusyFlow.value = false
        }
    }

    // Local Smart Advisor Q&A (100% offline SQLite + optional GGUF LLM, non-blocking for 50k+ items)
    fun sendAdvisorQuestion(rawQuestion: String) {
        val q = rawQuestion.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            val state = uiState.value
            try {
                advisorCoordinator.askQuestion(
                    rawQuestion = q,
                    reportOverride = state.report,
                    digitStyle = state.preferences.digitStyle,
                    canViewProfits = state.canViewProfits || state.isAdmin,
                    canViewCostPrice = state.canViewCostPrice || state.isAdmin
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _statusMessage.value = "تعذر تحليل السؤال حالياً: ${e.localizedMessage ?: "خطأ غير متوقع"}"
            }
        }
    }

    fun stopAdvisorGeneration() {
        advisorCoordinator.stopGeneration()
    }

    // Full JSON Portability
    fun exportDatabaseJsonToSaf(uri: Uri) {
        viewModelScope.launch {
            isBusyFlow.value = true
            jsonPortabilityManager.writeFullJsonToSafUri(uri)
                .onSuccess { bytes ->
                    _statusMessage.value = "تم تصدير قاعدة البيانات بصيغة JSON بنجاح (${bytes / 1024} KB) ✓"
                }
                .onFailure {
                    _statusMessage.value = "فشل تصدير JSON: ${it.localizedMessage}"
                }
            isBusyFlow.value = false
        }
    }

    fun shareDatabaseJson() {
        viewModelScope.launch {
            isBusyFlow.value = true
            jsonPortabilityManager.writeFullJsonToCacheFile()
                .onSuccess { file ->
                    _shareableFile.value = ShareableExportFile(file, "application/json")
                }
                .onFailure {
                    _statusMessage.value = "فشل تجهيز ملف JSON: ${it.localizedMessage}"
                }
            isBusyFlow.value = false
        }
    }

    fun inspectJsonFile(uri: Uri) {
        viewModelScope.launch {
            isBusyFlow.value = true
            jsonPortabilityManager.inspectJsonUri(uri)
                .onSuccess { bundle -> _inspectedJsonBundle.value = bundle }
                .onFailure { _statusMessage.value = "ملف JSON غير صالح: ${it.localizedMessage}" }
            isBusyFlow.value = false
        }
    }

    fun confirmJsonImport(mode: JsonRestoreMode) {
        val bundle = _inspectedJsonBundle.value ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            jsonPortabilityManager.importDatabaseJson(bundle, mode)
                .onSuccess { summary ->
                    _inspectedJsonBundle.value = null
                    _statusMessage.value = "تم استيراد ${summary.totalRecordsImported} سجل بنجاح (${mode.labelAr}) مع حفظ نسخة أمان: ${summary.safetyBackupFileName}"
                }
                .onFailure {
                    _statusMessage.value = "فشل استيراد JSON: ${it.localizedMessage}"
                }
            isBusyFlow.value = false
        }
    }

    private suspend fun buildAllStocktakeDraftRowsForExport(
        currentRate: Double,
        categories: List<CategoryEntity>
    ): List<StocktakeDraftRow> = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val categoryMap = categories.associateBy { it.id }
        val inputCounts = stocktakeInputs.value
        val unitOverrides = stocktakeUnitOverrides.value
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L
        val allRows = ArrayList<StocktakeDraftRow>(512)
        var offset = 0
        val chunkSize = 2000
        while (true) {
            val chunk = inventoryRepository.getProductsChunk(chunkSize, offset)
            if (chunk.isEmpty()) break
            for (prod in chunk) {
                allRows.add(
                    mapProductToStocktakeRow(
                        prod = prod,
                        categoryMap = categoryMap,
                        currentRate = currentRate,
                        inputCounts = inputCounts,
                        unitOverrides = unitOverrides,
                        thirtyDaysAgo = thirtyDaysAgo,
                        useGlobalThreshold = prefs.applyGlobalLowStockThreshold,
                        globalThreshold = prefs.lowStockThreshold
                    )
                )
            }
            if (chunk.size < chunkSize) break
            offset += chunkSize
        }
        allRows
    }

    private fun mapProductToStocktakeRow(
        prod: ProductEntity,
        categoryMap: Map<String, CategoryEntity>,
        currentRate: Double,
        inputCounts: Map<String, String>,
        unitOverrides: Map<String, String>,
        thirtyDaysAgo: Long,
        useGlobalThreshold: Boolean = false,
        globalThreshold: Double = 5.0
    ): StocktakeDraftRow {
        val baseUnit = prod.retailUnit.ifBlank { SupportedStocktakeUnit.PIECE.labelAr }
        val wholesaleUnit = prod.wholesaleUnit.ifBlank { SupportedStocktakeUnit.CARTON.labelAr }
        val selectedUnit = unitOverrides[prod.id] ?: baseUnit
        val inputText = inputCounts[prod.id] ?: formatCleanNumber(prod.quantity)
        val parsedVal = inputText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: prod.quantity
        val countedBase = if (inputCounts.containsKey(prod.id)) {
            convertCountToBaseUnits(
                inputQty = parsedVal,
                selectedUnit = selectedUnit,
                productBaseUnit = baseUnit,
                productWholesaleUnit = wholesaleUnit,
                unitsPerWholesale = prod.unitsPerWholesale
            )
        } else {
            prod.quantity
        }
        val unitCostUsd = CurrencyConverter.toUsd(
            prod.purchasePrice,
            CurrencyCode.fromCode(prod.purchaseCurrency),
            currentRate
        )
        val retailPriceUsd = CurrencyConverter.toUsd(
            prod.retailPrice,
            CurrencyCode.fromCode(prod.retailCurrency),
            currentRate
        )
        val diffQty = countedBase - prod.quantity
        val diffUsd = diffQty * unitCostUsd
        val effectiveThreshold = if (useGlobalThreshold) globalThreshold else prod.minAlertQuantity
        val isOut = prod.quantity <= 0.0001
        val isLow = prod.quantity > 0.0001 && prod.quantity <= effectiveThreshold
        val isSlow = prod.quantity > 0.0 && (prod.lastSoldAt == null || prod.lastSoldAt < thirtyDaysAgo)

        return StocktakeDraftRow(
            productId = prod.id,
            sku = prod.sku,
            barcode = prod.barcode,
            productName = prod.name,
            categoryId = prod.categoryId,
            categoryName = categoryMap[prod.categoryId]?.name ?: "عامة",
            baseUnit = baseUnit,
            unitsPerWholesale = prod.unitsPerWholesale.coerceAtLeast(1.0),
            systemQty = prod.quantity,
            minAlertQuantity = effectiveThreshold,
            unitCostUsd = unitCostUsd,
            retailPriceUsd = retailPriceUsd,
            lastSoldAt = prod.lastSoldAt,
            countedQtyInputText = inputText,
            selectedUnit = selectedUnit,
            countedBaseQty = countedBase,
            differenceQty = diffQty,
            differenceValueUsd = diffUsd,
            isLowStock = isLow,
            isOutOfStock = isOut,
            isSlowMoving = isSlow,
            wholesaleUnit = wholesaleUnit
        )
    }

    private fun convertCountToBaseUnits(
        inputQty: Double,
        selectedUnit: String,
        productBaseUnit: String,
        productWholesaleUnit: String,
        unitsPerWholesale: Double
    ): Double {
        if (selectedUnit == productBaseUnit) return inputQty
        if (selectedUnit == productWholesaleUnit ||
            selectedUnit == SupportedStocktakeUnit.CARTON.labelAr ||
            selectedUnit == "كرتونة"
        ) {
            return inputQty * unitsPerWholesale.coerceAtLeast(1.0)
        }
        if (selectedUnit == SupportedStocktakeUnit.DOZEN.labelAr) {
            return inputQty * 12.0
        }
        return inputQty
    }

    private fun convertBaseToSelectedUnit(
        baseQty: Double,
        selectedUnit: String,
        productBaseUnit: String,
        productWholesaleUnit: String,
        unitsPerWholesale: Double
    ): Double {
        if (selectedUnit == productBaseUnit) return baseQty
        if (selectedUnit == productWholesaleUnit ||
            selectedUnit == SupportedStocktakeUnit.CARTON.labelAr ||
            selectedUnit == "كرتونة"
        ) {
            return baseQty / unitsPerWholesale.coerceAtLeast(1.0)
        }
        if (selectedUnit == SupportedStocktakeUnit.DOZEN.labelAr) {
            return baseQty / 12.0
        }
        return baseQty
    }

    private fun formatCleanNumber(v: Double): String {
        val rounded = kotlin.math.round(v * 100.0) / 100.0
        return if (abs(rounded - rounded.toLong()) < 0.001) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded)
        }
    }

    companion object {
        private const val STOCKTAKE_PAGE_SIZE = 50
    }
}
