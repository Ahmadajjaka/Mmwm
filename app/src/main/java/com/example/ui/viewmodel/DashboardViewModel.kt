package com.example.ui.viewmodel

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.CsvExcelHandler
import com.example.core.images.BatchImageOptimizationSummary
import com.example.core.images.ProductImageOptimizer
import com.example.core.images.WhiteBgStrength
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.backup.BackupManager
import com.example.data.backup.CloudBackupItem
import com.example.data.backup.DriveAuthState
import com.example.data.backup.SqliteHealthChecker
import com.example.data.local.DailySummaryRollupEngine
import com.example.data.local.MergedPeriodMetrics
import com.example.data.local.dao.InventorySummaryStatsRow
import com.example.data.local.dao.ReturnSumRow
import com.example.data.local.dao.SalesRangeSummaryRow
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.BackupLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DailySummaryEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.ProductPriceEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.AccountingAnalyticsCalculator
import com.example.domain.engine.CashBasisProfitEngine
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.AutoBackupFrequency
import com.example.domain.model.BackupFileInspection
import com.example.domain.model.CompactionResultSummary
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DailyPriceSnapshotItem
import com.example.domain.model.DashboardProfitPeriodPreset
import com.example.domain.model.LocalBackupEntry
import com.example.domain.model.PeriodProfitSummary
import com.example.domain.model.ProfitAnalyticsRow
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.SafFolderTestResult
import com.example.domain.model.SqliteHealthReport
import com.example.domain.model.StorageUsageSnapshot
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPerformanceRow
import com.example.workers.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class DailyChartPoint(
    val dateKey: String,
    val label: String,
    val salesUsd: Double,
    val profitUsd: Double
)

data class HomeSummaryUiState(
    val currentExchangeRate: Double = 13500.0,
    val isTodayRateMissing: Boolean = true,
    val rateHistory: List<ExchangeRateEntity> = emptyList(),
    val dailyPriceSnapshotsByDate: Map<String, List<DailyPriceSnapshotItem>> = emptyMap(),
    val todaySalesUsd: Double = 0.0,
    val todaySalesSyp: Double = 0.0,
    val todayInvoicesCount: Int = 0,
    val recentProducts: List<ProductEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val isLoading: Boolean = false
)

data class DashboardUiState(
    val currentExchangeRate: Double = 13500.0,
    val isTodayRateMissing: Boolean = true,
    val rateHistory: List<ExchangeRateEntity> = emptyList(),
    val dailyPriceSnapshotsByDate: Map<String, List<DailyPriceSnapshotItem>> = emptyMap(),
    val todaySalesUsd: Double = 0.0,
    val todaySalesSyp: Double = 0.0,
    val todayInvoicesCount: Int = 0,
    val todayProfitUsd: Double = 0.0,
    val todayProfitSyp: Double = 0.0,
    val todayProfitPercent: Double = 0.0,
    val todayProfitDeltaVsYesterday: Double = 0.0,
    val todayCashSalesUsd: Double = 0.0,
    val todayCreditSalesUsd: Double = 0.0,
    val todayDebtCollectionsUsd: Double = 0.0,
    val todayCollectedCashUsd: Double = 0.0,
    val todayExpectedProfitUsd: Double = 0.0,
    val monthSalesUsd: Double = 0.0,
    val monthSalesSyp: Double = 0.0,
    val monthGrossProfitUsd: Double = 0.0,
    val monthGrossProfitSyp: Double = 0.0,
    val monthExpensesUsd: Double = 0.0,
    val monthExpensesSyp: Double = 0.0,
    val monthLossesUsd: Double = 0.0,
    val monthLossesSyp: Double = 0.0,
    val monthNetProfitUsd: Double = 0.0,
    val monthNetProfitSyp: Double = 0.0,
    val monthProfitPercent: Double = 0.0,
    val monthProfitDeltaVsLastMonth: Double = 0.0,
    val monthWithdrawalsUsd: Double = 0.0,
    val monthCashSalesUsd: Double = 0.0,
    val monthCreditSalesUsd: Double = 0.0,
    val monthDebtCollectionsUsd: Double = 0.0,
    val monthCollectedCashUsd: Double = 0.0,
    val monthExpectedProfitUsd: Double = 0.0,
    val totalExpectedCreditProfitUsd: Double = 0.0,
    val selectedProfitPreset: DashboardProfitPeriodPreset = DashboardProfitPeriodPreset.SEVEN_DAYS,
    val customProfitStartKey: String = "",
    val customProfitEndKey: String = "",
    val selectedPeriodSummary: PeriodProfitSummary = PeriodProfitSummary(
        periodTitle = "تقرير أرباح وتكلفة الأسبوع",
        dateRangeLabel = "آخر 7 أيام"
    ),
    val weeklyProfitSummary: PeriodProfitSummary = PeriodProfitSummary(
        periodTitle = "تقرير أرباح وتكلفة الأسبوع",
        dateRangeLabel = "آخر 7 أيام"
    ),
    val monthlyProfitSummary: PeriodProfitSummary = PeriodProfitSummary(
        periodTitle = "تقرير أرباح وتكلفة الشهر",
        dateRangeLabel = "الشهر الحالي"
    ),
    val totalReceivablesUsd: Double = 0.0,
    val totalPayablesUsd: Double = 0.0,
    val chart7Days: List<DailyChartPoint> = emptyList(),
    val chart30Days: List<DailyChartPoint> = emptyList(),
    val chartWeekly8Weeks: List<DailyChartPoint> = emptyList(),
    val bestSelling: List<ProfitAnalyticsRow> = emptyList(),
    val mostProfitable: List<ProfitAnalyticsRow> = emptyList(),
    val stagnantProducts: List<ProductEntity> = emptyList(),
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val stockPreviewProducts: List<ProductEntity> = emptyList(),
    val totalProductsCount: Int = 0,
    val lowStockTotalCount: Int = 0,
    val outOfStockTotalCount: Int = 0,
    val stagnantTotalCount: Int = 0,
    val categoryNameById: Map<String, String> = emptyMap(),
    val workerPerformance: List<WorkerPerformanceRow> = emptyList(),
    val categoryProfitReport: List<ProfitAnalyticsRow> = emptyList(),
    val productProfitReport: List<ProfitAnalyticsRow> = emptyList(),
    val sqliteHealth: SqliteHealthReport? = null,
    val backupLogs: List<BackupLogEntity> = emptyList(),
    val driveAccountEmail: String = "",
    val hasCloudPassphrase: Boolean = false,
    val driveAuthorized: Boolean = false,
    val driveBackups: List<CloudBackupItem> = emptyList(),
    val driveError: String? = null,
    val localBackupFiles: List<File> = emptyList(),
    val localBackupEntries: List<LocalBackupEntry> = emptyList(),
    val safPermissionValid: Boolean = false,
    val safTestResult: SafFolderTestResult? = null,
    val inspectedBackup: BackupFileInspection? = null,
    val isInspectingBackup: Boolean = false,
    val mergedMonthMetrics: MergedPeriodMetrics = MergedPeriodMetrics(),
    val isLoading: Boolean = true
)

sealed interface PendingDriveAction {
    data object Load : PendingDriveAction
    data object Upload : PendingDriveAction
    data class Restore(val item: CloudBackupItem, val passphrase: String = "") : PendingDriveAction
    data class Delete(val item: CloudBackupItem) : PendingDriveAction
}

private data class InventoryPreviewBundle(
    val summaryStats: InventorySummaryStatsRow,
    val lowStockPreview: List<ProductEntity>,
    val outOfStockPreview: List<ProductEntity>,
    val stagnantPreview: List<ProductEntity>,
    val sampleProductsPreview: List<ProductEntity>,
    val rate: ExchangeRateEntity?
)

private data class BaseStreams(
    val invoices: List<SalesInvoiceEntity>,
    val items: List<SalesInvoiceItemEntity>,
    val inventoryBundle: InventoryPreviewBundle,
    val referencedProducts: List<ProductEntity>,
    val categories: List<CategoryEntity>,
    val dailySummaries: List<DailySummaryEntity>,
    val todaySummary: SalesRangeSummaryRow
)

private data class FinanceStreams(
    val expenses: List<ExpenseEntity>,
    val withdrawals: List<OwnerWithdrawalEntity>,
    val rateHistory: List<ExchangeRateEntity>,
    val priceHistory: List<ProductPriceEntity>,
    val backups: List<BackupLogEntity>,
    val prefs: AppPreferences
)

private data class BackupUiStreams(
    val health: SqliteHealthReport?,
    val localFiles: List<File>,
    val localEntries: List<LocalBackupEntry>,
    val safTest: SafFolderTestResult?,
    val inspection: BackupFileInspection?,
    val isInspecting: Boolean,
    val driveAuthorized: Boolean,
    val driveBackups: List<CloudBackupItem>,
    val driveError: String?
)

private data class CashLedgerStreams(
    val payments: List<PaymentEntity>,
    val returns: List<ReturnEntity>,
    val debts: List<DebtEntity>
)

private data class ProfitSelection(
    val preset: DashboardProfitPeriodPreset = DashboardProfitPeriodPreset.SEVEN_DAYS,
    val customStartKey: String = NumberFormatter.todayDateKey(
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }.timeInMillis
    ),
    val customEndKey: String = NumberFormatter.todayDateKey()
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val sqliteHealthChecker: SqliteHealthChecker,
    private val backupManager: BackupManager,
    private val pdfGenerator: PdfInvoiceGenerator,
    private val csvHandler: CsvExcelHandler,
    private val systemDao: SystemDao,
    private val dailySummaryRollupEngine: DailySummaryRollupEngine
) : ViewModel() {

    private val _sqliteHealth = MutableStateFlow<SqliteHealthReport?>(null)
    private val _driveAuthorized = MutableStateFlow(false)
    private val _driveBackups = MutableStateFlow<List<CloudBackupItem>>(emptyList())
    private val _driveError = MutableStateFlow<String?>(null)
    private val _pendingDriveConsent = MutableStateFlow<PendingIntent?>(null)
    val pendingDriveConsent: StateFlow<PendingIntent?> = _pendingDriveConsent.asStateFlow()
    private var queuedDriveAction: PendingDriveAction = PendingDriveAction.Load

    private val _localFiles = MutableStateFlow<List<File>>(emptyList())
    private val _localEntries = MutableStateFlow<List<LocalBackupEntry>>(emptyList())
    private val _safTestResult = MutableStateFlow<SafFolderTestResult?>(null)
    private val _inspectedBackup = MutableStateFlow<BackupFileInspection?>(null)
    private val _isInspectingBackup = MutableStateFlow(false)
    private val _profitSelection = MutableStateFlow(ProfitSelection())
    private val _storageUsage = MutableStateFlow<StorageUsageSnapshot?>(null)
    val storageUsage: StateFlow<StorageUsageSnapshot?> = _storageUsage.asStateFlow()
    private val _lastCompactionResult = MutableStateFlow<CompactionResultSummary?>(null)
    val lastCompactionResult: StateFlow<CompactionResultSummary?> = _lastCompactionResult.asStateFlow()
    private val _productImagesStats = MutableStateFlow(0 to 0L)
    val productImagesStats: StateFlow<Pair<Int, Long>> = _productImagesStats.asStateFlow()
    private val _lastImageBatchSummary = MutableStateFlow<BatchImageOptimizationSummary?>(null)
    val lastImageBatchSummary: StateFlow<BatchImageOptimizationSummary?> = _lastImageBatchSummary.asStateFlow()
    private val _dailyPriceSnapshots = MutableStateFlow<Map<String, List<DailyPriceSnapshotItem>>>(emptyMap())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    @Volatile
    private var currentPrefs: AppPreferences = AppPreferences()

    private val _mergedMonthMetrics = MutableStateFlow(MergedPeriodMetrics())
    val mergedMonthMetrics: StateFlow<MergedPeriodMetrics> = _mergedMonthMetrics.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                currentPrefs = prefs
            }
        }
        refreshDailyRollups()
    }

    fun refreshDailyRollups() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                dailySummaryRollupEngine.rebuildPastDailySummaries(daysBack = 365)
                val nowCal = Calendar.getInstance()
                val monthStartCal = (nowCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val monthStartKey = NumberFormatter.todayDateKey(monthStartCal.timeInMillis)
                val todayKey = NumberFormatter.todayDateKey(nowCal.timeInMillis)
                _mergedMonthMetrics.value = dailySummaryRollupEngine.getMergedPeriodMetrics(
                    startDateKey = monthStartKey,
                    endDateKey = todayKey,
                    nowMillis = nowCal.timeInMillis
                )
            }
        }
    }

    private fun requireAdminSession(actionLabel: String): com.example.data.repository.ActiveSession? {
        val session = authRepository.activeSession.value
        if (session == null || session.role != UserRole.ADMIN) {
            _statusMessage.value = "هذه العملية محصورة بحساب المدير فقط ($actionLabel)"
            return null
        }
        return session
    }

    private fun requirePriceEditSession(actionLabel: String): com.example.data.repository.ActiveSession? {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canEditPrices)) {
            _statusMessage.value = "لا تملك صلاحية تنفيذ هذه العملية ($actionLabel)"
            return null
        }
        return session
    }

    private val homeCatalogMetaFlow = combine(
        inventoryRepository.observeProductsPaged(
            query = "",
            categoryId = null,
            onlyInStock = false,
            limit = 8
        ),
        inventoryRepository.observeCategoriesPaged("", 40),
        inventoryRepository.categoryProductCounts
    ) { recent, cats, counts ->
        Triple(recent, cats, counts.associate { it.categoryId to it.itemCount })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val todayLiveSalesFlow = inventoryRepository.latestRate.flatMapLatest { latestRateEntity ->
        val todayStart = DailySummaryRollupEngine.startOfDayMillis()
        val todayEnd = DailySummaryRollupEngine.endOfDayMillis()
        val fallbackRate = latestRateEntity?.usdToSypRate ?: 13500.0
        combine(
            transactionRepository.observeSalesRangeSummary(todayStart, todayEnd),
            transactionRepository.observeSaleReturnsSum(todayStart, todayEnd, fallbackRate)
        ) { summary, returnsSum -> summary to returnsSum }
    }

    val homeState: StateFlow<HomeSummaryUiState> = combine(
        combine(
            todayLiveSalesFlow,
            inventoryRepository.latestRate,
            inventoryRepository.rateHistory,
            _dailyPriceSnapshots
        ) { livePair, latestRateEntity, rateHistory, snapshots ->
            arrayOf<Any?>(livePair.first, livePair.second, latestRateEntity, rateHistory, snapshots)
        },
        homeCatalogMetaFlow
    ) { arr, catalogMeta ->
        val todaySummary = arr[0] as SalesRangeSummaryRow
        val todayReturns = arr[1] as ReturnSumRow
        val latestRateEntity = arr[2] as ExchangeRateEntity?
        @Suppress("UNCHECKED_CAST")
        val rateHistory = arr[3] as List<ExchangeRateEntity>
        @Suppress("UNCHECKED_CAST")
        val snapshots = arr[4] as Map<String, List<DailyPriceSnapshotItem>>

        val todayKey = NumberFormatter.todayDateKey()
        val latestRate = rateHistory.firstOrNull { it.dateKey == todayKey }?.usdToSypRate
            ?: latestRateEntity?.usdToSypRate
            ?: 13500.0
        val isTodayMissing = rateHistory.none { it.dateKey == todayKey }

        val todaySalesUsd = (todaySummary.totalSalesUsd - todayReturns.totalUsd).coerceAtLeast(0.0)
        val todaySalesSyp = ((todaySummary.totalSalesUsd * latestRate) - todayReturns.totalSyp).coerceAtLeast(0.0)

        HomeSummaryUiState(
            currentExchangeRate = latestRate,
            isTodayRateMissing = isTodayMissing,
            rateHistory = rateHistory,
            dailyPriceSnapshotsByDate = snapshots,
            todaySalesUsd = todaySalesUsd,
            todaySalesSyp = todaySalesSyp,
            todayInvoicesCount = todaySummary.invoiceCount,
            recentProducts = catalogMeta.first,
            categories = catalogMeta.second,
            categoryCounts = catalogMeta.third,
            isLoading = false
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeSummaryUiState())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val inventoryStatsAndPreviewsFlow = combine(
        inventoryRepository.latestRate,
        preferencesRepository.preferences
            .map { it.applyGlobalLowStockThreshold to it.lowStockThreshold }
            .distinctUntilChanged()
    ) { rate, thresholdPair ->
        rate to thresholdPair
    }.flatMapLatest { (rate, thresholdPair) ->
        val rateVal = rate?.usdToSypRate ?: 13500.0
        val (useGlobal, globalThreshold) = thresholdPair
        val thirtyDaysMs = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        combine(
            inventoryRepository.observeInventorySummaryStats(rateVal, thirtyDaysMs, useGlobal, globalThreshold),
            inventoryRepository.observeLowStockPreview(15, useGlobal, globalThreshold),
            inventoryRepository.observeOutOfStockPreview(10),
            inventoryRepository.observeStagnantPreview(thirtyDaysMs, 15)
        ) { stats, lowPrev, outPrev, stagPrev ->
            val sample = if (outPrev.isEmpty() && lowPrev.isEmpty() && stats.totalCount > 0) {
                inventoryRepository.getProductsPagedOnce(query = "", limit = 4)
            } else {
                emptyList()
            }
            InventoryPreviewBundle(stats, lowPrev, outPrev, stagPrev, sample, rate)
        }
    }

    private val analyticsWindowStartMillis: Long
        get() = DailySummaryRollupEngine.startOfDayMillis() - 60L * 24L * 60L * 60L * 1000L

    private val recentSalesInvoicesFlow = transactionRepository.observeRecentSalesInvoicesSince(
        startMillis = analyticsWindowStartMillis,
        limit = 1000
    )

    private val recentSalesItemsFlow = transactionRepository.observeRecentSalesInvoiceItemsSince(
        startMillis = analyticsWindowStartMillis,
        limit = 3000
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val referencedProductsFlow = combine(
        recentSalesItemsFlow,
        inventoryRepository.allPriceHistory
    ) { items, prices ->
        (items.asSequence().filter { !it.isDeleted }.map { it.productId } +
            prices.asSequence().map { it.productId }).distinct().toList()
    }.mapLatest { ids ->
        inventoryRepository.getProductsByIds(ids)
    }

    private val rollupAndTodayFlow = combine(
        transactionRepository.dailySummaries,
        transactionRepository.observeSalesRangeSummary(
            DailySummaryRollupEngine.startOfDayMillis(),
            DailySummaryRollupEngine.endOfDayMillis()
        )
    ) { summaries, todayRow -> summaries to todayRow }

    private val baseFlow = combine(
        combine(recentSalesInvoicesFlow, recentSalesItemsFlow) { invs, items -> invs to items },
        inventoryStatsAndPreviewsFlow,
        referencedProductsFlow,
        inventoryRepository.observeCategoriesPaged("", 60),
        rollupAndTodayFlow
    ) { invPair, invBundle, refProducts, categories, rollupPair ->
        BaseStreams(
            invoices = invPair.first,
            items = invPair.second,
            inventoryBundle = invBundle,
            referencedProducts = refProducts,
            categories = categories,
            dailySummaries = rollupPair.first,
            todaySummary = rollupPair.second
        )
    }

    private val financeFlow = combine(
        transactionRepository.expenses,
        transactionRepository.withdrawals,
        combine(inventoryRepository.rateHistory, inventoryRepository.allPriceHistory) { rh, ph -> rh to ph },
        systemDao.observeBackups(),
        preferencesRepository.preferences
    ) { expenses, withdrawals, rateAndPrices, backups, prefs ->
        FinanceStreams(expenses, withdrawals, rateAndPrices.first, rateAndPrices.second, backups, prefs)
    }

    private val localBackupMetaFlow = combine(
        _localFiles,
        _localEntries,
        _safTestResult,
        _inspectedBackup,
        _isInspectingBackup
    ) { files, entries, safTest, inspection, isInspecting ->
        LocalBackupHolder(files, entries, safTest, inspection, isInspecting)
    }

    private val driveMetaFlow = combine(
        _driveAuthorized,
        _driveBackups,
        _driveError
    ) { auth, list, err ->
        Triple(auth, list, err)
    }

    private val backupStreamsFlow = combine(
        _sqliteHealth,
        localBackupMetaFlow,
        driveMetaFlow
    ) { health, local, drive ->
        BackupUiStreams(
            health = health,
            localFiles = local.files,
            localEntries = local.entries,
            safTest = local.safTest,
            inspection = local.inspection,
            isInspecting = local.isInspecting,
            driveAuthorized = drive.first,
            driveBackups = drive.second,
            driveError = drive.third
        )
    }

    private val partyAndSelectionFlow = combine(
        transactionRepository.customers,
        transactionRepository.suppliers,
        _profitSelection
    ) { customers, suppliers, sel ->
        Triple(
            customers.sumOf { it.currentBalanceUsd },
            suppliers.sumOf { it.currentBalanceUsd },
            sel
        )
    }

    private val cashLedgerFlow = combine(
        transactionRepository.payments,
        transactionRepository.returns,
        transactionRepository.debts
    ) { payments, returns, debts ->
        CashLedgerStreams(payments, returns, debts)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        baseFlow,
        financeFlow,
        partyAndSelectionFlow,
        backupStreamsFlow,
        cashLedgerFlow
    ) { base, fin, partySel, backup, cashLedger ->
        computeDashboardState(
            base = base,
            fin = fin,
            receivablesUsd = partySel.first,
            payablesUsd = partySel.second,
            profitSelection = partySel.third,
            backup = backup,
            cashLedger = cashLedger
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun selectProfitPeriod(
        preset: DashboardProfitPeriodPreset,
        customStartDateKey: String? = null,
        customEndDateKey: String? = null
    ) {
        val curr = _profitSelection.value
        val start = customStartDateKey ?: curr.customStartKey
        val end = customEndDateKey ?: curr.customEndKey
        val orderedStart = if (start <= end) start else end
        val orderedEnd = if (start <= end) end else start
        _profitSelection.value = ProfitSelection(
            preset = preset,
            customStartKey = orderedStart,
            customEndKey = orderedEnd
        )
    }

    fun refreshSqliteHealthAndBackups() {
        viewModelScope.launch {
            _sqliteHealth.value = sqliteHealthChecker.runFullHealthCheck()
            _localFiles.value = backupManager.listLocalBackupFiles()
            _localEntries.value = backupManager.listAllLocalBackups()
            _storageUsage.value = backupManager.measureStorageUsage()
            _productImagesStats.value = ProductImageOptimizer.measureProductImagesStorage(context)
        }
    }

    fun refreshStorageUsage() {
        viewModelScope.launch {
            _storageUsage.value = backupManager.measureStorageUsage()
            _productImagesStats.value = ProductImageOptimizer.measureProductImagesStorage(context)
        }
    }

    fun optimizeAllProductImages(applyWhiteBg: Boolean = true) {
        if (requireAdminSession("ضغط صور الأصناف") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                val allProducts = inventoryRepository.getAllActiveProductsOnce()
                val withImages = allProducts.filter { !it.imageUri.isNullOrBlank() }
                var optimizedCount = 0
                var skippedCount = 0
                var beforeBytes = 0L
                var afterBytes = 0L
                val activeUris = mutableSetOf<String>()

                for (prod in withImages) {
                    val uriStr = prod.imageUri.orEmpty()
                    val alreadyWybgWebp = uriStr.endsWith(".webp", ignoreCase = true) &&
                        uriStr.contains("_wybg_")
                    val alreadyOptWebp = uriStr.endsWith(".webp", ignoreCase = true) &&
                        uriStr.contains("/${ProductImageOptimizer.PRODUCT_IMAGES_DIR}/")
                    if ((applyWhiteBg && alreadyWybgWebp) || (!applyWhiteBg && alreadyOptWebp)) {
                        skippedCount++
                        activeUris.add(uriStr)
                        continue
                    }

                    val res = ProductImageOptimizer.optimizeFromUri(
                        context = context,
                        sourceUri = Uri.parse(uriStr),
                        applyWhiteBg = applyWhiteBg,
                        strength = WhiteBgStrength.BALANCED
                    )
                    res.onSuccess { opt ->
                        inventoryRepository.updateProductImageUriOnly(prod.id, opt.fileUri)
                        optimizedCount++
                        beforeBytes += opt.originalBytes
                        afterBytes += opt.compressedBytes
                        activeUris.add(opt.fileUri)
                    }.onFailure {
                        skippedCount++
                        activeUris.add(uriStr)
                    }
                }

                // Collect all remaining active image URIs for orphan cleanup
                allProducts.mapNotNull { it.imageUri }.forEach { activeUris.add(it) }
                val (orphansDeleted, orphanBytes) = ProductImageOptimizer.cleanupOrphanedProductImages(context, activeUris)

                BatchImageOptimizationSummary(
                    scannedProducts = withImages.size,
                    optimizedCount = optimizedCount,
                    skippedCount = skippedCount,
                    totalBeforeBytes = beforeBytes + orphanBytes,
                    totalAfterBytes = afterBytes
                )
            }.onSuccess { summary ->
                _lastImageBatchSummary.value = summary
                _productImagesStats.value = ProductImageOptimizer.measureProductImagesStorage(context)
                _storageUsage.value = backupManager.measureStorageUsage()
                val savedKb = summary.savedBytes / 1024L
                _statusMessage.value = if (summary.optimizedCount > 0) {
                    "تم ضغط ${summary.optimizedCount} صورة بصيغة WebP${if (applyWhiteBg) " مع WhiteBG" else ""} (توفير $savedKb KB) ✓"
                } else {
                    "جميع صور الأصناف مضغوطة ومحسّنة بالفعل ✓"
                }
            }.onFailure { err ->
                _statusMessage.value = "تعذر ضغط صور المنتجات: ${err.localizedMessage}"
            }
            _isBusy.value = false
        }
    }

    fun setCompressLocalBackups(enabled: Boolean) {
        if (requireAdminSession("إعدادات ضغط النسخ") == null) return
        viewModelScope.launch {
            preferencesRepository.setCompressLocalBackups(enabled)
            _statusMessage.value = if (enabled) {
                "تم تفعيل ضغط النسخ الاحتياطية (GZIP) لتقليل المساحة ✓"
            } else {
                "تم تعطيل ضغط النسخ التلقائي (حفظ بصيغة .db مباشرة)"
            }
        }
    }

    fun purgeTempCacheFiles() {
        if (requireAdminSession("تنظيف الملفات المؤقتة") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            val (deletedCount, freedBytes) = backupManager.purgeTemporaryCaches()
            _storageUsage.value = backupManager.measureStorageUsage()
            _statusMessage.value = if (deletedCount > 0) {
                "تم حذف $deletedCount ملف مؤقت وتوفير ${freedBytes / 1024} KB ✓"
            } else {
                "لا توجد ملفات مؤقتة زائدة للتنظيف ✓"
            }
            _isBusy.value = false
        }
    }

    fun compactDatabaseAndCleanCaches(purgeTemp: Boolean = true) {
        val session = requireAdminSession("ضغط قاعدة البيانات") ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val user = session.user
            backupManager.compactAndVacuumDatabase(
                operatorUserId = user.id,
                operatorUserName = user.name,
                purgeTempFiles = purgeTemp
            ).onSuccess { summary ->
                _lastCompactionResult.value = summary
                _sqliteHealth.value = sqliteHealthChecker.runFullHealthCheck()
                _storageUsage.value = backupManager.measureStorageUsage()
                val totalSavedKb = (summary.savedDbBytes + summary.freedTempBytes) / 1024L
                _statusMessage.value =
                    "تم ضغط قاعدة البيانات (VACUUM + WAL) وتنظيف ${summary.tempFilesDeleted} ملفات مؤقتة — التوفير: $totalSavedKb KB ✓"
            }.onFailure { err ->
                _statusMessage.value = "تعذر ضغط القاعدة: ${err.localizedMessage}"
            }
            _isBusy.value = false
        }
    }

    fun loadDailyPriceSnapshots() {
        viewModelScope.launch(Dispatchers.Default) {
            val prices = inventoryRepository.allPriceHistory.first()
            val rates = inventoryRepository.rateHistory.first()
            val prodIds = prices.map { it.productId }.distinct()
            val prodMap = inventoryRepository.getProductsByIds(prodIds).associateBy { it.id }
            val latestRate = rates.firstOrNull()?.usdToSypRate ?: 13500.0
            val rateByDate = AccountingAnalyticsCalculator.buildRateLookupByDate(rates, latestRate)
            val grouped = prices
                .groupBy { NumberFormatter.todayDateKey(it.createdAt) }
                .mapValues { (dk, entries) ->
                    val dayRate = rateByDate[dk] ?: entries.firstOrNull()?.exchangeRateAtChange ?: latestRate
                    entries.groupBy { it.productId }.values.mapNotNull { productEntries ->
                        val latest = productEntries.maxByOrNull { it.createdAt } ?: return@mapNotNull null
                        val effRate = latest.exchangeRateAtChange.takeIf { it > 0.0 } ?: dayRate
                        val retailCurr = CurrencyCode.fromCode(latest.retailCurrency)
                        val retailUsd = CurrencyConverter.toUsd(latest.retailPrice, retailCurr, effRate)
                        val retailSyp = CurrencyConverter.fromUsd(retailUsd, CurrencyCode.SYP, effRate)
                        DailyPriceSnapshotItem(
                            productId = latest.productId,
                            productName = prodMap[latest.productId]?.name ?: "صنف",
                            dateKey = dk,
                            exchangeRate = effRate,
                            purchasePrice = latest.purchasePrice,
                            purchaseCurrency = latest.purchaseCurrency,
                            wholesalePrice = latest.wholesalePrice,
                            wholesaleCurrency = latest.wholesaleCurrency,
                            retailPrice = latest.retailPrice,
                            retailCurrency = latest.retailCurrency,
                            retailPriceUsd = retailUsd,
                            retailPriceSyp = retailSyp,
                            reason = latest.reason,
                            timestamp = latest.createdAt
                        )
                    }
                }
            _dailyPriceSnapshots.value = grouped
        }
    }

    fun saveSafBackupFolder(uri: Uri) {
        if (requireAdminSession("تحديد مجلد SAF") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = backupManager.saveSafBackupFolder(uri)
            _safTestResult.value = res
            _statusMessage.value = res.message
            refreshSqliteHealthAndBackups()
            _isBusy.value = false
        }
    }

    fun testSafFolder() {
        if (requireAdminSession("فحص مجلد SAF") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = backupManager.testSafFolderReadWrite()
            _safTestResult.value = res
            _statusMessage.value = res.message
            _isBusy.value = false
        }
    }

    fun updateAutoBackupConfig(
        enabled: Boolean,
        hour: Int,
        frequency: AutoBackupFrequency,
        intervalHours: Int,
        retention: Int,
        backupOnAppClose: Boolean
    ) {
        if (requireAdminSession("إعدادات النسخ التلقائي") == null) return
        viewModelScope.launch {
            val effectiveHours = if (frequency == AutoBackupFrequency.CUSTOM_HOURS) {
                intervalHours.coerceIn(1, 720)
            } else {
                frequency.defaultHours
            }
            preferencesRepository.updateBackupSettings(
                autoEnabled = enabled,
                hour = hour,
                retention = retention,
                frequency = frequency,
                intervalHours = effectiveHours,
                backupOnAppClose = backupOnAppClose
            )
            WorkScheduler.scheduleAutoBackup(
                context = context,
                enabled = enabled,
                intervalHours = effectiveHours,
                replace = true
            )
            _statusMessage.value = if (enabled) {
                "تم حفظ جدول النسخ الاحتياطي التلقائي (${frequency.labelAr}) ✓"
            } else {
                "تم إيقاف النسخ الاحتياطي التلقائي"
            }
        }
    }

    fun setFirebaseCloudEnabled(enabled: Boolean) {
        if (requireAdminSession("إعدادات النسخ السحابي") == null) return
        viewModelScope.launch {
            preferencesRepository.setFirebaseCloudEnabled(enabled)
            if (!enabled) {
                _driveAuthorized.value = false
                _driveBackups.value = emptyList()
                _driveError.value = null
                _statusMessage.value = "تم إيقاف النسخ السحابي عبر Google Drive — يعمل التطبيق محلياً بنسبة 100%"
            } else {
                _statusMessage.value = "تم تفعيل النسخ الاحتياطي السحابي عبر Google Drive (بيانات SQLite محفوظة دون تغيير) ✓"
            }
        }
    }

    fun selectDriveAccount(email: String, callerContext: Context = context) {
        if (requireAdminSession("ربط حساب Drive") == null) return
        val clean = email.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            preferencesRepository.setFirebaseCloudEnabled(true)
            preferencesRepository.setDriveAccountEmail(clean)
            _driveAuthorized.value = false
            _driveBackups.value = emptyList()
            _driveError.value = null
            _statusMessage.value = "تم اختيار حساب Google: $clean"
            triggerDriveAction(PendingDriveAction.Load, allowConsentPrompt = true, callerContext = callerContext)
        }
    }

    fun unlinkDriveAccount() {
        if (requireAdminSession("فك ربط Drive") == null) return
        viewModelScope.launch {
            backupManager.unlinkDriveAccountOnly()
            _driveAuthorized.value = false
            _driveBackups.value = emptyList()
            _driveError.value = null
            _statusMessage.value = "تم فك ارتباط حساب Google Drive بنجاح"
        }
    }

    fun saveCloudBackupPassphrase(passphrase: String) {
        if (requireAdminSession("كلمة سر النسخ السحابي") == null) return
        val clean = passphrase.trim()
        if (clean.length < BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH) {
            _statusMessage.value = "يجب أن تتكون كلمة سر التشفير من ${BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH} أحرف على الأقل."
            return
        }
        viewModelScope.launch {
            preferencesRepository.setCloudBackupPassphrase(clean)
            _statusMessage.value = "تم حفظ كلمة سر تشفير النسخ السحابية بنجاح ✓"
        }
    }

    fun updateDailyRate(rate: Double, note: String? = null) {
        val session = requirePriceEditSession("تحديث سعر الصرف") ?: return
        viewModelScope.launch {
            val user = session.user
            inventoryRepository.saveDailyExchangeRate(rate, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تحديث سعر الصرف اليومي بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateRateForDate(dateKey: String, rate: Double, note: String? = null) {
        val session = requirePriceEditSession("تعديل سعر الصرف") ?: return
        viewModelScope.launch {
            val user = session.user
            inventoryRepository.saveDailyExchangeRate(rate, note, user.id, user.name, dateKey = dateKey)
                .onSuccess { _statusMessage.value = "تم تثبيت سعر الصرف ليوم $dateKey بنجاح ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun runLocalBackup() {
        val session = requireAdminSession("إنشاء نسخة احتياطية") ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val user = session.user
            backupManager.createLocalBackup(createdBy = user.name)
                .onSuccess { log ->
                    _statusMessage.value = if (log.status == BackupManager.STATUS_SKIPPED_UNCHANGED) {
                        "لا توجد تغييرات جديدة منذ آخر نسخة (${log.fileName}) — تم منع التكرار ✓"
                    } else {
                        "تم حفظ النسخة (${log.fileName}) والتحقق من سلامتها ✓"
                    }
                    refreshSqliteHealthAndBackups()
                }
                .onFailure { _statusMessage.value = "فشل النسخ المحلي: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun pruneOldBackupsNow() {
        if (requireAdminSession("تنظيف النسخ القديمة") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                val summary = backupManager.pruneOldBackups()
                val audit = backupManager.auditAndCleanupSafetyBackups()
                summary to audit
            }
                .onSuccess { (summary, audit) ->
                    val totalDeleted = summary.totalDeletedFiles + audit.totalDeletedCount
                    val kbFreed = ((summary.freedBytes + audit.freedBytes) / 1024L).coerceAtLeast(0L)
                    _statusMessage.value = if (totalDeleted > 0) {
                        val corruptedPart = if (audit.corruptedDeletedCount > 0) " (منها ${audit.corruptedDeletedCount} تالفة)" else ""
                        "تم حذف $totalDeleted نسخة قديمة/زائدة$corruptedPart وتوفير $kbFreed KB ✓"
                    } else {
                        "لا توجد نسخ قديمة أو تالفة حالياً (تم فحص ${audit.checkedCount} نسخة أمان) ✓"
                    }
                    refreshSqliteHealthAndBackups()
                }
                .onFailure {
                    _statusMessage.value = "تعذر تنظيف النسخ القديمة: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun auditSafetyBackupsNow() {
        if (requireAdminSession("فحص سلامة نسخ الأمان") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { backupManager.auditAndCleanupSafetyBackups() }
                .onSuccess { audit ->
                    val kbFreed = (audit.freedBytes / 1024L).coerceAtLeast(0L)
                    _statusMessage.value = when {
                        audit.checkedCount == 0 ->
                            "لا توجد نسخ أمان تلقائية للفحص حالياً ✓"
                        audit.totalDeletedCount > 0 ->
                            "تم فحص ${audit.checkedCount} نسخة أمان: السليمة ${audit.validCount}، حذف ${audit.corruptedDeletedCount} تالفة و${audit.oldPrunedCount} قديمة (توفير $kbFreed KB) ✓"
                        else ->
                            "جميع نسخ الأمان (${audit.validCount}/${audit.checkedCount}) سليمة وجاهزة للاسترجاع ✓"
                    }
                    refreshSqliteHealthAndBackups()
                }
                .onFailure {
                    _statusMessage.value = "تعذر فحص سلامة نسخ الأمان: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun exportDatabaseToSafFile(uri: Uri) {
        val session = requireAdminSession("تصدير قاعدة البيانات") ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val user = session.user
            backupManager.exportRoomDatabaseToSafFile(uri, createdBy = user.name)
                .onSuccess { info ->
                    val sizeKb = (info.sizeBytes / 1024).coerceAtLeast(1)
                    _statusMessage.value = "تم تصدير قاعدة البيانات عبر SAF بنجاح (${info.fileName} • $sizeKb KB • ${info.recordCount} سجل ✓)"
                    refreshSqliteHealthAndBackups()
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "فشل تصدير قاعدة البيانات عبر SAF"
                }
            _isBusy.value = false
        }
    }

    fun inspectBackupFile(file: File) {
        if (requireAdminSession("فحص ملف النسخة") == null) return
        viewModelScope.launch {
            _isInspectingBackup.value = true
            backupManager.inspectLocalFile(file)
                .onSuccess { _inspectedBackup.value = it }
                .onFailure { _statusMessage.value = "تعذر فحص ملف النسخة: ${it.localizedMessage}" }
            _isInspectingBackup.value = false
        }
    }

    fun inspectSafBackupUri(uri: Uri) {
        if (requireAdminSession("فحص ملف النسخة") == null) return
        viewModelScope.launch {
            _isInspectingBackup.value = true
            backupManager.inspectSafUri(uri)
                .onSuccess { _inspectedBackup.value = it }
                .onFailure { _statusMessage.value = "تعذر فحص ملف النسخة: ${it.localizedMessage}" }
            _isInspectingBackup.value = false
        }
    }

    fun inspectBackupEntry(entry: LocalBackupEntry) {
        if (requireAdminSession("فحص ملف النسخة") == null) return
        if (entry.isSaf) {
            inspectSafBackupUri(entry.uriStringOrPath.toUri())
        } else {
            inspectBackupFile(File(entry.uriStringOrPath))
        }
    }

    fun clearInspectedBackup() {
        _inspectedBackup.value = null
    }

    fun confirmRestoreInspectedBackup(inspection: BackupFileInspection) {
        if (requireAdminSession("استعادة قاعدة البيانات") == null) return
        if (inspection.uriOrPath.startsWith("content://")) {
            restoreFromSafUri(inspection.uriOrPath.toUri())
        } else {
            restoreLocalBackup(File(inspection.uriOrPath))
        }
    }

    fun deleteLocalBackupEntry(entry: LocalBackupEntry) {
        if (requireAdminSession("حذف ملف نسخة احتياطية") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.deleteLocalBackupEntry(entry)
                .onSuccess {
                    if (_inspectedBackup.value?.uriOrPath == entry.uriStringOrPath) {
                        _inspectedBackup.value = null
                    }
                    _statusMessage.value = "تم حذف ملف النسخة الاحتياطية (${entry.name}) دون المساس ببيانات المتجر"
                    refreshSqliteHealthAndBackups()
                }
                .onFailure {
                    _statusMessage.value = "تعذر حذف ملف النسخة: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun restoreLocalBackup(file: File) {
        if (requireAdminSession("استعادة قاعدة البيانات") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.restoreFromLocalFile(file)
                .onSuccess {
                    _inspectedBackup.value = null
                    _statusMessage.value = "تمت الاستعادة بنجاح، جاري إعادة تشغيل التطبيق..."
                    backupManager.restartAppAfterRestore()
                }
                .onFailure { _statusMessage.value = "فشل الاستعادة: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun restoreFromSafUri(uri: Uri) {
        if (requireAdminSession("استعادة قاعدة البيانات") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.restoreFromSafUri(uri)
                .onSuccess {
                    _inspectedBackup.value = null
                    _statusMessage.value = "تمت الاستعادة بنجاح، جاري إعادة تشغيل التطبيق..."
                    backupManager.restartAppAfterRestore()
                }
                .onFailure { _statusMessage.value = "فشل الاستعادة: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun deleteLocalStoreDatabase(onResetComplete: () -> Unit) {
        if (requireAdminSession("حذف بيانات المتجر") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.clearLocalStoreDatabase()
                .onSuccess { safetyPath ->
                    val fileName = File(safetyPath).name
                    _statusMessage.value = "تم حفظ نسخة أمان ($fileName) وحذف بيانات المتجر المحلية بنجاح"
                    refreshSqliteHealthAndBackups()
                    onResetComplete()
                }
                .onFailure {
                    _statusMessage.value = "تعذر حذف قواعد البيانات المحلية: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun wipeAllDataFromDevice(onResetComplete: () -> Unit) {
        if (requireAdminSession("الحذف الكامل للبيانات والملفات") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.wipeAllDataAndDeviceFiles()
                .onSuccess { summary ->
                    _driveAuthorized.value = false
                    _driveBackups.value = emptyList()
                    _driveError.value = null
                    _safTestResult.value = null
                    _inspectedBackup.value = null
                    val totalRemoved = summary.deletedFilesCount + summary.deletedSafFilesCount
                    _statusMessage.value = "تم حذف جميع البيانات و$totalRemoved ملف نهائياً من الجهاز ✓"
                    refreshSqliteHealthAndBackups()
                    onResetComplete()
                }
                .onFailure {
                    _statusMessage.value = "تعذر الحذف الكامل للبيانات والملفات: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun deleteLocalStoreDataPreservingAuth(onComplete: () -> Unit = {}) {
        val session = requireAdminSession("حذف بيانات المتجر") ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val user = session.user
            backupManager.clearLocalStoreDataPreservingAuth(
                operatorUserId = user.id,
                operatorUserName = user.name
            )
                .onSuccess { safetyPath ->
                    val fileName = File(safetyPath).name
                    _statusMessage.value = "تم حفظ نسخة أمان ($fileName) وحذف بيانات المتجر مع الإبقاء على الحسابات والموظفين وسجلات الدخول ✓"
                    refreshSqliteHealthAndBackups()
                    onComplete()
                }
                .onFailure {
                    _statusMessage.value = "تعذر حذف بيانات المتجر المحلية: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun deleteFirebaseCloudData(accessToken: String? = null, onUnlinked: () -> Unit) {
        if (requireAdminSession("حذف البيانات السحابية") == null) return
        viewModelScope.launch {
            _isBusy.value = true
            backupManager.clearFirebaseCloudData(accessToken)
                .onSuccess { deletedDriveCount ->
                    _driveAuthorized.value = false
                    _driveBackups.value = emptyList()
                    _driveError.value = null
                    _statusMessage.value = if (deletedDriveCount > 0) {
                        "تم فك ارتباط Google Drive وحذف $deletedDriveCount نسخة من السحابة (القاعدة المحلية محفوظة 100%)"
                    } else {
                        "تم فك ارتباط Google Drive وإيقاف النسخ السحابي (القاعدة المحلية محفوظة 100%)"
                    }
                    onUnlinked()
                }
                .onFailure {
                    _statusMessage.value = "تعذر فك ارتباط Google Drive: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun triggerDriveAction(
        action: PendingDriveAction,
        allowConsentPrompt: Boolean = true,
        callerContext: Context = context
    ) {
        if (authRepository.activeSession.value?.role != UserRole.ADMIN) {
            if (allowConsentPrompt) {
                _statusMessage.value = "عمليات Google Drive محصورة بحساب المدير فقط"
            }
            return
        }
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            if (!prefs.firebaseCloudEnabled) {
                _driveAuthorized.value = false
                _driveError.value = "النسخ السحابي عبر Google Drive متوقف افتراضياً. اختر حساب Google أو فعّله أولاً."
                if (allowConsentPrompt) _statusMessage.value = _driveError.value
                return@launch
            }
            val hasLinkedAccount = prefs.driveAccountEmail.isNotBlank()
            if (!hasLinkedAccount) {
                _driveAuthorized.value = false
                _driveError.value = "يرجى اختيار حساب Google من الهاتف أولاً لربطه بـ Google Drive."
                if (allowConsentPrompt) _statusMessage.value = _driveError.value
                return@launch
            }
            if (action is PendingDriveAction.Upload &&
                prefs.cloudBackupPassphrase.trim().length < BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH
            ) {
                val msg = "يرجى تعيين كلمة سر تشفير النسخة السحابية (${BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH} أحرف على الأقل) قبل الرفع إلى Google Drive."
                _driveError.value = msg
                if (allowConsentPrompt) _statusMessage.value = msg
                return@launch
            }
            queuedDriveAction = action
            _isBusy.value = true
            backupManager.requestGoogleDriveAuth(
                activityContext = callerContext,
                accountEmail = prefs.driveAccountEmail.takeIf { it.isNotBlank() }
            )
                .onSuccess { state ->
                    when (state) {
                        is DriveAuthState.Authorized -> {
                            _driveAuthorized.value = true
                            _driveError.value = null
                            preferencesRepository.recordCloudError("")
                            executeDriveAction(state.accessToken, action)
                        }
                        is DriveAuthState.NeedsConsent -> {
                            if (allowConsentPrompt) {
                                _pendingDriveConsent.value = state.pendingIntent
                            } else {
                                _driveAuthorized.value = false
                            }
                            _isBusy.value = false
                        }
                    }
                }
                .onFailure { err ->
                    val msg = BackupManager.mapCloudErrorMessage(err)
                    _driveAuthorized.value = false
                    _driveError.value = msg
                    preferencesRepository.recordCloudError(msg)
                    if (allowConsentPrompt) _statusMessage.value = msg
                    _isBusy.value = false
                }
        }
    }

    fun onDriveConsentResult(accessToken: String?, errorMessage: String?) {
        _pendingDriveConsent.value = null
        if (requireAdminSession("تفويض Drive") == null) return
        if (accessToken.isNullOrBlank()) {
            _driveAuthorized.value = false
            val msg = errorMessage ?: "تم إلغاء منح صلاحية Google Drive"
            _driveError.value = msg
            _statusMessage.value = msg
            viewModelScope.launch { preferencesRepository.recordCloudError(msg) }
            return
        }
        viewModelScope.launch {
            _driveAuthorized.value = true
            _driveError.value = null
            preferencesRepository.recordCloudError("")
            _isBusy.value = true
            executeDriveAction(accessToken, queuedDriveAction)
        }
    }

    private suspend fun executeDriveAction(accessToken: String, action: PendingDriveAction) {
        when (action) {
            PendingDriveAction.Load -> {
                backupManager.listGoogleDriveBackups(accessToken)
                    .onSuccess { list ->
                        _driveBackups.value = list
                        _driveError.value = null
                        preferencesRepository.recordCloudError("")
                    }
                    .onFailure { err ->
                        val msg = BackupManager.mapCloudErrorMessage(err)
                        _driveError.value = msg
                        preferencesRepository.recordCloudError(msg)
                    }
            }
            PendingDriveAction.Upload -> {
                val user = authRepository.activeSession.value?.user
                backupManager.uploadEncryptedBackupToGoogleDrive(
                    accessToken = accessToken,
                    createdBy = user?.name ?: "ADMIN"
                ).onSuccess { log ->
                    _driveError.value = null
                    preferencesRepository.recordCloudError("")
                    _statusMessage.value = if (log.status == BackupManager.STATUS_SKIPPED_UNCHANGED) {
                        "البيانات لم تتغير منذ آخر نسخة على Google Drive — تم منع التكرار ✓"
                    } else {
                        "تم تشفير ورفع النسخة إلى Google Drive بنجاح ✓"
                    }
                    refreshSqliteHealthAndBackups()
                    backupManager.listGoogleDriveBackups(accessToken).onSuccess { _driveBackups.value = it }
                }.onFailure { err ->
                    val msg = BackupManager.mapCloudErrorMessage(err)
                    _driveError.value = msg
                    _statusMessage.value = msg
                }
            }
            is PendingDriveAction.Restore -> {
                backupManager.restoreFromGoogleDriveItem(
                    accessToken = accessToken,
                    item = action.item,
                    decryptionPassphrase = action.passphrase.takeIf { it.isNotBlank() }
                )
                    .onSuccess {
                        _driveError.value = null
                        preferencesRepository.recordCloudError("")
                        _statusMessage.value = "تمت الاستعادة من Google Drive بنجاح، جاري إعادة التشغيل..."
                        backupManager.restartAppAfterRestore()
                    }
                    .onFailure { err ->
                        _statusMessage.value = "فشل الاستعادة من Google Drive: ${BackupManager.mapCloudErrorMessage(err)}"
                    }
            }
            is PendingDriveAction.Delete -> {
                backupManager.deleteGoogleDriveBackup(accessToken, action.item)
                    .onSuccess {
                        _driveError.value = null
                        preferencesRepository.recordCloudError("")
                        _statusMessage.value = "تم حذف النسخة من Google Drive ✓"
                        backupManager.listGoogleDriveBackups(accessToken).onSuccess { _driveBackups.value = it }
                    }
                    .onFailure { err ->
                        _statusMessage.value = "فشل الحذف من Google Drive: ${BackupManager.mapCloudErrorMessage(err)}"
                    }
            }
        }
        _isBusy.value = false
    }

    fun exportReportPdf(title: String, rows: List<ProfitAnalyticsRow>): File {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canViewReports && !session.permissions.canViewProfits)) {
            throw SecurityException("لا تملك صلاحية تصدير التقارير المالية")
        }
        val state = uiState.value
        return pdfGenerator.generateProfitReportPdf(title, rows, state.currentExchangeRate, currentPrefs)
    }

    fun exportReportCsv(uri: Uri, rows: List<ProfitAnalyticsRow>) {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canViewReports && !session.permissions.canViewProfits)) {
            _statusMessage.value = "لا تملك صلاحية تصدير التقارير المالية"
            return
        }
        viewModelScope.launch {
            csvHandler.exportProfitReportCsv(uri, rows)
                .onSuccess { _statusMessage.value = "تم تصدير التقرير بصيغة Excel/CSV بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    private fun dayStartMillis(cal: Calendar): Long = (cal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayEndMillis(cal: Calendar): Long = (cal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    private fun rangeFromDateKeys(startKey: String, endKey: String): Pair<Long, Long> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val startMs = runCatching {
            fmt.parse(startKey)?.time?.let { t ->
                dayStartMillis(Calendar.getInstance().apply { timeInMillis = t })
            }
        }.getOrNull() ?: 0L
        val endMs = runCatching {
            fmt.parse(endKey)?.time?.let { t ->
                dayEndMillis(Calendar.getInstance().apply { timeInMillis = t })
            }
        }.getOrNull() ?: Long.MAX_VALUE
        return startMs to endMs
    }

    private fun computeDashboardState(
        base: BaseStreams,
        fin: FinanceStreams,
        receivablesUsd: Double,
        payablesUsd: Double,
        profitSelection: ProfitSelection,
        backup: BackupUiStreams,
        cashLedger: CashLedgerStreams
    ): DashboardUiState {
        val now = System.currentTimeMillis()
        val nowCal = Calendar.getInstance().apply { timeInMillis = now }
        val todayKey = NumberFormatter.todayDateKey(now)
        val todayStart = dayStartMillis(nowCal)
        val todayEnd = dayEndMillis(nowCal)

        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayKey = NumberFormatter.todayDateKey(yesterdayCal.timeInMillis)
        val yesterdayStart = dayStartMillis(yesterdayCal)
        val yesterdayEnd = dayEndMillis(yesterdayCal)

        val currentMonthKey = NumberFormatter.monthKey(now)
        val monthStartCal = (nowCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val monthStart = dayStartMillis(monthStartCal)
        val monthEndCal = (monthStartCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val monthEnd = dayEndMillis(monthEndCal)

        val prevMonthCal = (monthStartCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val lastMonthKey = NumberFormatter.monthKey(prevMonthCal.timeInMillis)
        val lastMonthStart = dayStartMillis(prevMonthCal)
        val lastMonthEndCal = (prevMonthCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val lastMonthEnd = dayEndMillis(lastMonthEndCal)

        val latestRate = fin.rateHistory.firstOrNull { it.dateKey == todayKey }?.usdToSypRate
            ?: base.inventoryBundle.rate?.usdToSypRate
            ?: 13500.0
        val isTodayMissing = fin.rateHistory.none { it.dateKey == todayKey }
        val rateByDate = AccountingAnalyticsCalculator.buildRateLookupByDate(fin.rateHistory, latestRate)
        val mode = fin.prefs.profitFormulaMode

        val activeInvoices = base.invoices.filter { !it.isCancelled && !it.isDeleted }
        val validInvoiceIds = activeInvoices.map { it.id }.toSet()
        val validItems = base.items.filter { !it.isDeleted && it.invoiceId in validInvoiceIds }
        val activeReturns = cashLedger.returns.filter { !it.isDeleted }
        val activePayments = cashLedger.payments.filter { !it.isDeleted }
        val activeDebts = cashLedger.debts.filter { !it.isDeleted }

        val ledger = CashBasisProfitEngine.buildLedger(
            salesInvoices = activeInvoices,
            salesItems = validItems,
            returns = activeReturns,
            payments = activePayments,
            debts = activeDebts,
            rateByDate = rateByDate,
            fallbackRate = latestRate
        )

        val openDebtsReceivablesUsd = activeDebts
            .filter { it.partyType == "CUSTOMER" && it.status != "SETTLED" }
            .sumOf { it.remainingAmountUsd }
        val effectiveReceivablesUsd = if (receivablesUsd > 0.001) receivablesUsd else openDebtsReceivablesUsd

        val todayInvoices = activeInvoices.filter { NumberFormatter.todayDateKey(it.createdAt) == todayKey }
        val monthInvoices = activeInvoices.filter { NumberFormatter.monthKey(it.createdAt) == currentMonthKey }

        val todaySaleReturns = activeReturns.filter {
            it.returnType == "SALE_RETURN" && NumberFormatter.todayDateKey(it.createdAt) == todayKey
        }
        val todayTotals = CashBasisProfitEngine.computePeriodTotals(
            ledger = ledger,
            salesInPeriod = todayInvoices,
            salesItemsInPeriod = validItems,
            returnsInPeriod = todaySaleReturns,
            startMillis = todayStart,
            endMillis = todayEnd,
            fallbackRate = latestRate
        )
        val dailySummaryByKey = base.dailySummaries.associateBy { it.dateKey }
        val hasRollups = dailySummaryByKey.isNotEmpty()
        val liveToday = base.todaySummary

        val todaySales = if (liveToday.invoiceCount > 0 || hasRollups) {
            (liveToday.totalSalesUsd - todaySaleReturns.sumOf { it.totalAmountUsd }).coerceAtLeast(0.0)
        } else {
            todayTotals.netSalesUsd
        }
        val todaySalesSyp = if (liveToday.invoiceCount > 0 || hasRollups) {
            todaySales * latestRate
        } else {
            todayInvoices.sumOf {
                val netUsd = ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd
                netUsd * AccountingAnalyticsCalculator.effectiveInvoiceRate(it, rateByDate, latestRate)
            }
        }
        val todayProfit = if (liveToday.invoiceCount > 0 && todayTotals.realizedGrossProfitUsd == 0.0) {
            liveToday.totalProfitUsd
        } else {
            todayTotals.realizedGrossProfitUsd
        }
        val todayProfitSyp = todayTotals.realizedGrossProfitSyp.takeIf { it != 0.0 } ?: (todayProfit * latestRate)
        val todayPct = ProfitEngine.calculateProfitPercent(
            todayTotals.realizedCogsUsd.takeIf { it > 0.0 } ?: liveToday.totalCostUsd,
            todayTotals.collectedFromCustomersUsd.takeIf { it > 0.0 } ?: liveToday.totalPaidUsd,
            mode
        )
        val yesterdayProfit = dailySummaryByKey[yesterdayKey]?.grossProfitUsd
            ?: ledger.eventsInRange(yesterdayStart, yesterdayEnd).sumOf { it.realizedProfitUsd }

        val monthSaleReturns = activeReturns.filter {
            it.returnType == "SALE_RETURN" && NumberFormatter.monthKey(it.createdAt) == currentMonthKey
        }
        val monthTotals = CashBasisProfitEngine.computePeriodTotals(
            ledger = ledger,
            salesInPeriod = monthInvoices,
            salesItemsInPeriod = validItems,
            returnsInPeriod = monthSaleReturns,
            startMillis = monthStart,
            endMillis = monthEnd,
            fallbackRate = latestRate
        )

        val monthPastRollups = base.dailySummaries.filter { it.dateKey.startsWith(currentMonthKey) && it.dateKey < todayKey }
        val monthSales = if (monthPastRollups.isNotEmpty()) {
            monthPastRollups.sumOf { it.totalSalesUsd } + liveToday.totalSalesUsd
        } else {
            monthTotals.netSalesUsd
        }
        val monthSalesSyp = if (monthPastRollups.isNotEmpty()) {
            monthSales * latestRate
        } else {
            monthInvoices.sumOf {
                val netUsd = ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd
                netUsd * AccountingAnalyticsCalculator.effectiveInvoiceRate(it, rateByDate, latestRate)
            }
        }
        val monthGross = if (monthPastRollups.isNotEmpty()) {
            monthPastRollups.sumOf { it.grossProfitUsd } + liveToday.totalProfitUsd
        } else {
            monthTotals.realizedGrossProfitUsd
        }
        val monthGrossSyp = if (monthPastRollups.isNotEmpty()) {
            monthGross * latestRate
        } else {
            monthTotals.realizedGrossProfitSyp
        }

        val monthExpensesList = fin.expenses.filter { !it.isDeleted && NumberFormatter.monthKey(it.expenseDateAt) == currentMonthKey }
        val monthOpExpensesList = monthExpensesList.filter { !it.isOperatingLoss }
        val monthLossList = monthExpensesList.filter { it.isOperatingLoss }
        val monthOpExpenses = monthOpExpensesList.sumOf { it.amountUsd }
        val monthOpExpensesSyp = monthOpExpensesList.sumOf {
            AccountingAnalyticsCalculator.effectiveExpenseSyp(it, rateByDate, latestRate)
        }
        val monthLosses = monthLossList.sumOf { it.amountUsd }
        val monthLossesSyp = monthLossList.sumOf {
            AccountingAnalyticsCalculator.effectiveExpenseSyp(it, rateByDate, latestRate)
        }
        val monthNet = ProfitEngine.calculateMonthlyNetProfit(monthGross, monthOpExpenses, monthLosses)
        val monthNetSyp = monthGrossSyp - monthOpExpensesSyp - monthLossesSyp
        val monthPct = if (monthTotals.realizedCogsUsd > 0.0) {
            (monthNet / monthTotals.realizedCogsUsd) * 100.0
        } else 0.0

        val lastMonthPastRollups = base.dailySummaries.filter { it.dateKey.startsWith(lastMonthKey) }
        val lastMonthGross = if (lastMonthPastRollups.isNotEmpty()) {
            lastMonthPastRollups.sumOf { it.grossProfitUsd }
        } else {
            ledger.eventsInRange(lastMonthStart, lastMonthEnd).sumOf { it.realizedProfitUsd }
        }
        val lastMonthExpenses = fin.expenses
            .filter { !it.isDeleted && NumberFormatter.monthKey(it.expenseDateAt) == lastMonthKey }
            .sumOf { it.amountUsd }
        val lastMonthProfit = lastMonthGross - lastMonthExpenses
        val monthWithdrawals = fin.withdrawals
            .filter { !it.isDeleted && NumberFormatter.monthKey(it.withdrawalDateAt) == currentMonthKey }
            .sumOf { it.amountUsd }

        val dayFmt = SimpleDateFormat("MM/dd", Locale.US)
        val invoicesByDate = activeInvoices.groupBy { NumberFormatter.todayDateKey(it.createdAt) }
        val eventsByDate = ledger.events.groupBy { it.dateKey }
        val chart30 = (29 downTo 0).map { daysAgo ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
            val dk = NumberFormatter.todayDateKey(c.timeInMillis)
            val ds = dailySummaryByKey[dk]
            val salesPoint = when {
                dk == todayKey && (liveToday.invoiceCount > 0 || hasRollups) -> liveToday.totalSalesUsd
                ds != null -> ds.totalSalesUsd
                else -> invoicesByDate[dk].orEmpty().sumOf { ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd }
            }
            val profitPoint = when {
                dk == todayKey && (liveToday.invoiceCount > 0 || hasRollups) -> liveToday.totalProfitUsd
                ds != null -> ds.grossProfitUsd
                else -> eventsByDate[dk].orEmpty().sumOf { it.realizedProfitUsd }
            }
            DailyChartPoint(
                dateKey = dk,
                label = dayFmt.format(Date(c.timeInMillis)),
                salesUsd = salesPoint,
                profitUsd = profitPoint
            )
        }
        val chart7 = chart30.takeLast(7)

        val chartWeekly8 = (7 downTo 0).map { weeksAgo ->
            val wEndCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(weeksAgo * 7)) }
            val wStartCal = (wEndCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -6) }
            val wStartKey = NumberFormatter.todayDateKey(wStartCal.timeInMillis)
            val wEndKey = NumberFormatter.todayDateKey(wEndCal.timeInMillis)
            val weekInvs = activeInvoices.filter {
                val dk = NumberFormatter.todayDateKey(it.createdAt)
                dk in wStartKey..wEndKey
            }
            val weekEvents = ledger.events.filter { it.dateKey in wStartKey..wEndKey }
            DailyChartPoint(
                dateKey = wStartKey,
                label = dayFmt.format(Date(wStartCal.timeInMillis)),
                salesUsd = weekInvs.sumOf { ledger.invoiceStatuses[it.id]?.netInvoiceTotalUsd ?: it.totalUsd },
                profitUsd = weekEvents.sumOf { it.realizedProfitUsd }
            )
        }

        val prodMap = base.referencedProducts.associateBy { it.id }
        val catMap = base.categories.associateBy { it.id }

        val remReturnedByInvProd = ledger.returnedQtyByInvoiceProduct.toMutableMap()
        val netLineMetricsByItemId = LinkedHashMap<String, Triple<Double, Double, Double>>(validItems.size)
        for (line in validItems) {
            val k = "${line.invoiceId}:${line.productId}"
            val availRet = remReturnedByInvProd[k] ?: 0.0
            val deducted = availRet.coerceIn(0.0, line.quantity)
            if (deducted > 0.0) {
                remReturnedByInvProd[k] = (availRet - deducted).coerceAtLeast(0.0)
            }
            val netQty = (line.quantity - deducted).coerceAtLeast(0.0)
            val keepRatio = if (line.quantity > 0.0001) (netQty / line.quantity).coerceIn(0.0, 1.0) else 0.0
            val netRev = line.lineTotalUsd * keepRatio
            val netCost = line.unitCostUsd * netQty
            netLineMetricsByItemId[line.id] = Triple(netQty, netRev, netCost)
        }

        val productRows = validItems.groupBy { it.productId }.mapNotNull { (pid, lines) ->
            val p = prodMap[pid]
            val catName = p?.let { catMap[it.categoryId]?.name } ?: "عام"
            var qty = 0.0
            var rev = 0.0
            var rawCost = 0.0
            var realizedCost = 0.0
            var realizedProfit = 0.0
            var accountingProfit = 0.0
            for (line in lines) {
                val (netQty, netRev, netCost) = netLineMetricsByItemId[line.id] ?: continue
                val ratio = CashBasisProfitEngine.realizedRatioForInvoice(ledger, line.invoiceId)
                qty += netQty
                rev += netRev
                rawCost += netCost
                realizedCost += netCost * ratio
                val lineProf = netRev - netCost
                accountingProfit += lineProf
                realizedProfit += lineProf * ratio
            }
            if (qty <= 0.0001) return@mapNotNull null
            val pct = when (mode) {
                ProfitFormulaMode.MARKUP_ON_COST -> if (rawCost > 0) (accountingProfit / rawCost) * 100.0 else 0.0
                ProfitFormulaMode.MARGIN_ON_SALE -> if (rev > 0) (accountingProfit / rev) * 100.0 else 0.0
            }
            ProfitAnalyticsRow(
                key = pid,
                title = p?.name ?: lines.firstOrNull()?.productName.orEmpty(),
                subtitle = catName,
                soldQty = qty,
                revenueUsd = rev,
                costUsd = realizedCost,
                profitUsd = realizedProfit,
                marginPercent = pct
            )
        }

        val categoryRows = validItems.groupBy { item ->
            prodMap[item.productId]?.categoryId ?: "other"
        }.mapNotNull { (cid, lines) ->
            val catName = catMap[cid]?.name ?: "أخرى"
            var qty = 0.0
            var rev = 0.0
            var rawCost = 0.0
            var realizedCost = 0.0
            var realizedProfit = 0.0
            var accountingProfit = 0.0
            val activeProdIds = mutableSetOf<String>()
            for (line in lines) {
                val (netQty, netRev, netCost) = netLineMetricsByItemId[line.id] ?: continue
                if (netQty <= 0.0001) continue
                activeProdIds += line.productId
                val ratio = CashBasisProfitEngine.realizedRatioForInvoice(ledger, line.invoiceId)
                qty += netQty
                rev += netRev
                rawCost += netCost
                realizedCost += netCost * ratio
                val lineProf = netRev - netCost
                accountingProfit += lineProf
                realizedProfit += lineProf * ratio
            }
            if (qty <= 0.0001) return@mapNotNull null
            val pct = if (rawCost > 0) (accountingProfit / rawCost) * 100.0 else 0.0
            ProfitAnalyticsRow(
                key = cid,
                title = catName,
                subtitle = "${activeProdIds.size} صنف",
                soldQty = qty,
                revenueUsd = rev,
                costUsd = realizedCost,
                profitUsd = realizedProfit,
                marginPercent = pct
            )
        }.sortedByDescending { it.profitUsd }

        val invStats = base.inventoryBundle.summaryStats
        val stagnant = base.inventoryBundle.stagnantPreview
        val lowStock = (base.inventoryBundle.outOfStockPreview + base.inventoryBundle.lowStockPreview)
            .distinctBy { it.id }
            .take(15)
        val stockPreview = (base.inventoryBundle.outOfStockPreview +
            base.inventoryBundle.lowStockPreview +
            base.inventoryBundle.sampleProductsPreview)
            .distinctBy { it.id }
            .take(4)
        val catNames = catMap.mapValues { it.value.name }

        val workersPerf = AccountingAnalyticsCalculator.calculateSellerProfitRows(
            activeInvoices = activeInvoices,
            activeItems = validItems,
            rateByDate = rateByDate,
            fallbackRate = latestRate,
            formulaMode = mode,
            payments = activePayments,
            returns = activeReturns,
            debts = activeDebts,
            allSalesInvoices = activeInvoices
        )

        val weekKeys = AccountingAnalyticsCalculator.lastSevenDaysKeys(now)
        val weekStartKey = weekKeys.minOrNull() ?: todayKey
        val (weekStartMs, weekEndMs) = rangeFromDateKeys(weekStartKey, todayKey)
        val weekInvoices = activeInvoices.filter { NumberFormatter.todayDateKey(it.createdAt) in weekKeys }
        val weekExpenses = fin.expenses.filter { NumberFormatter.todayDateKey(it.expenseDateAt) in weekKeys }
        val weekSaleReturns = activeReturns.filter {
            it.returnType == "SALE_RETURN" && NumberFormatter.todayDateKey(it.createdAt) in weekKeys
        }
        val weeklySummary = AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "تقرير أرباح وتكلفة الأسبوع",
            dateRangeLabel = "من $weekStartKey إلى $todayKey",
            invoicesInPeriod = weekInvoices,
            itemsForPeriodInvoices = validItems,
            expensesInPeriod = weekExpenses,
            rateByDate = rateByDate,
            fallbackRate = latestRate,
            formulaMode = mode,
            allSalesInvoices = activeInvoices,
            allSalesItems = validItems,
            allReturns = activeReturns,
            returnsInPeriod = weekSaleReturns,
            allPayments = activePayments,
            allDebts = activeDebts,
            startMillis = weekStartMs,
            endMillis = weekEndMs,
            totalReceivablesUsd = effectiveReceivablesUsd
        )

        val monthlySummary = AccountingAnalyticsCalculator.calculatePeriodSummary(
            periodTitle = "تقرير أرباح وتكلفة الشهر",
            dateRangeLabel = "شهر $currentMonthKey",
            invoicesInPeriod = monthInvoices,
            itemsForPeriodInvoices = validItems,
            expensesInPeriod = monthExpensesList,
            rateByDate = rateByDate,
            fallbackRate = latestRate,
            formulaMode = mode,
            allSalesInvoices = activeInvoices,
            allSalesItems = validItems,
            allReturns = activeReturns,
            returnsInPeriod = monthSaleReturns,
            allPayments = activePayments,
            allDebts = activeDebts,
            startMillis = monthStart,
            endMillis = monthEnd,
            totalReceivablesUsd = effectiveReceivablesUsd
        )

        val selectedPeriodSummary = when (profitSelection.preset) {
            DashboardProfitPeriodPreset.SEVEN_DAYS -> weeklySummary
            DashboardProfitPeriodPreset.THIS_MONTH -> monthlySummary
            DashboardProfitPeriodPreset.CUSTOM -> {
                val startKey = profitSelection.customStartKey.ifBlank { weekStartKey }
                val endKey = profitSelection.customEndKey.ifBlank { todayKey }
                val (cStartMs, cEndMs) = rangeFromDateKeys(startKey, endKey)
                val customInvoices = activeInvoices.filter {
                    val dk = NumberFormatter.todayDateKey(it.createdAt)
                    dk in startKey..endKey
                }
                val customExpenses = fin.expenses.filter {
                    val dk = NumberFormatter.todayDateKey(it.expenseDateAt)
                    dk in startKey..endKey
                }
                val customReturns = activeReturns.filter {
                    val dk = NumberFormatter.todayDateKey(it.createdAt)
                    it.returnType == "SALE_RETURN" && dk in startKey..endKey
                }
                AccountingAnalyticsCalculator.calculatePeriodSummary(
                    periodTitle = "تقرير أرباح وتكلفة الفترة المخصصة",
                    dateRangeLabel = "من $startKey إلى $endKey",
                    invoicesInPeriod = customInvoices,
                    itemsForPeriodInvoices = validItems,
                    expensesInPeriod = customExpenses,
                    rateByDate = rateByDate,
                    fallbackRate = latestRate,
                    formulaMode = mode,
                    allSalesInvoices = activeInvoices,
                    allSalesItems = validItems,
                    allReturns = activeReturns,
                    returnsInPeriod = customReturns,
                    allPayments = activePayments,
                    allDebts = activeDebts,
                    startMillis = cStartMs,
                    endMillis = cEndMs,
                    totalReceivablesUsd = effectiveReceivablesUsd
                )
            }
        }

        val priceSnapshotsByDate = fin.priceHistory
            .groupBy { NumberFormatter.todayDateKey(it.createdAt) }
            .mapValues { (dk, entries) ->
                val dayRate = rateByDate[dk] ?: entries.firstOrNull()?.exchangeRateAtChange ?: latestRate
                entries.groupBy { it.productId }.values.mapNotNull { productEntries ->
                    val latestForProductOnDay = productEntries.maxByOrNull { it.createdAt } ?: return@mapNotNull null
                    val effectiveRate = latestForProductOnDay.exchangeRateAtChange.takeIf { it > 0.0 } ?: dayRate
                    val retailCurr = CurrencyCode.fromCode(latestForProductOnDay.retailCurrency)
                    val retailUsd = CurrencyConverter.toUsd(latestForProductOnDay.retailPrice, retailCurr, effectiveRate)
                    val retailSyp = CurrencyConverter.fromUsd(retailUsd, CurrencyCode.SYP, effectiveRate)
                    DailyPriceSnapshotItem(
                        productId = latestForProductOnDay.productId,
                        productName = prodMap[latestForProductOnDay.productId]?.name ?: "صنف",
                        dateKey = dk,
                        exchangeRate = effectiveRate,
                        purchasePrice = latestForProductOnDay.purchasePrice,
                        purchaseCurrency = latestForProductOnDay.purchaseCurrency,
                        wholesalePrice = latestForProductOnDay.wholesalePrice,
                        wholesaleCurrency = latestForProductOnDay.wholesaleCurrency,
                        retailPrice = latestForProductOnDay.retailPrice,
                        retailCurrency = latestForProductOnDay.retailCurrency,
                        retailPriceUsd = retailUsd,
                        retailPriceSyp = retailSyp,
                        reason = latestForProductOnDay.reason,
                        timestamp = latestForProductOnDay.createdAt
                    )
                }
            }

        val safValid = fin.prefs.safBackupTreeUri.isNotBlank() &&
            backupManager.hasValidSafPermission(fin.prefs.safBackupTreeUri)

        return DashboardUiState(
            currentExchangeRate = latestRate,
            isTodayRateMissing = isTodayMissing,
            rateHistory = fin.rateHistory,
            dailyPriceSnapshotsByDate = priceSnapshotsByDate,
            todaySalesUsd = todaySales,
            todaySalesSyp = todaySalesSyp,
            todayInvoicesCount = liveToday.invoiceCount.takeIf { it > 0 || hasRollups } ?: todayInvoices.size,
            todayProfitUsd = todayProfit,
            todayProfitSyp = todayProfitSyp,
            todayProfitPercent = todayPct,
            todayProfitDeltaVsYesterday = todayProfit - yesterdayProfit,
            todayCashSalesUsd = todayTotals.cashSalesUsd,
            todayCreditSalesUsd = todayTotals.creditSalesUsd,
            todayDebtCollectionsUsd = todayTotals.debtCollectionsUsd,
            todayCollectedCashUsd = todayTotals.collectedFromCustomersUsd,
            todayExpectedProfitUsd = todayTotals.expectedProfitFromCreditUsd,
            monthSalesUsd = monthSales,
            monthSalesSyp = monthSalesSyp,
            monthGrossProfitUsd = monthGross,
            monthGrossProfitSyp = monthGrossSyp,
            monthExpensesUsd = monthOpExpenses,
            monthExpensesSyp = monthOpExpensesSyp,
            monthLossesUsd = monthLosses,
            monthLossesSyp = monthLossesSyp,
            monthNetProfitUsd = monthNet,
            monthNetProfitSyp = monthNetSyp,
            monthProfitPercent = monthPct,
            monthProfitDeltaVsLastMonth = monthNet - lastMonthProfit,
            monthWithdrawalsUsd = monthWithdrawals,
            monthCashSalesUsd = monthTotals.cashSalesUsd,
            monthCreditSalesUsd = monthTotals.creditSalesUsd,
            monthDebtCollectionsUsd = monthTotals.debtCollectionsUsd,
            monthCollectedCashUsd = monthTotals.collectedFromCustomersUsd,
            monthExpectedProfitUsd = monthTotals.expectedProfitFromCreditUsd,
            totalExpectedCreditProfitUsd = ledger.totalOpenExpectedProfitUsd,
            selectedProfitPreset = profitSelection.preset,
            customProfitStartKey = profitSelection.customStartKey,
            customProfitEndKey = profitSelection.customEndKey,
            selectedPeriodSummary = selectedPeriodSummary,
            weeklyProfitSummary = weeklySummary,
            monthlyProfitSummary = monthlySummary,
            totalReceivablesUsd = effectiveReceivablesUsd,
            totalPayablesUsd = payablesUsd,
            chart7Days = chart7,
            chart30Days = chart30,
            chartWeekly8Weeks = chartWeekly8,
            bestSelling = productRows.sortedByDescending { it.soldQty }.take(10),
            mostProfitable = productRows.sortedByDescending { it.profitUsd }.take(10),
            stagnantProducts = stagnant,
            lowStockProducts = lowStock,
            stockPreviewProducts = stockPreview,
            totalProductsCount = invStats.totalCount,
            lowStockTotalCount = invStats.lowStockCount,
            outOfStockTotalCount = invStats.outOfStockCount,
            stagnantTotalCount = invStats.stagnantCount,
            categoryNameById = catNames,
            workerPerformance = workersPerf,
            categoryProfitReport = categoryRows,
            productProfitReport = productRows.sortedByDescending { it.profitUsd },
            sqliteHealth = backup.health,
            backupLogs = fin.backups,
            driveAccountEmail = fin.prefs.driveAccountEmail,
            hasCloudPassphrase = fin.prefs.cloudBackupPassphrase.trim().length >= BackupManager.MIN_CLOUD_PASSPHRASE_LENGTH,
            driveAuthorized = backup.driveAuthorized,
            driveBackups = backup.driveBackups,
            driveError = backup.driveError,
            localBackupFiles = backup.localFiles,
            localBackupEntries = backup.localEntries,
            safPermissionValid = safValid,
            safTestResult = backup.safTest,
            inspectedBackup = backup.inspection,
            isInspectingBackup = backup.isInspecting,
            mergedMonthMetrics = _mergedMonthMetrics.value,
            isLoading = false
        )
    }
}

private data class LocalBackupHolder(
    val files: List<File>,
    val entries: List<LocalBackupEntry>,
    val safTest: SafFolderTestResult?,
    val inspection: BackupFileInspection?,
    val isInspecting: Boolean
)
