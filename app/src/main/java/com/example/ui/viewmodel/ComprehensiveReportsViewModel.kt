package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.ComprehensiveReportExporter
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.core.security.AppSigningFingerprints
import com.example.core.security.AppSigningInfoHelper
import com.example.data.backup.JsonDatabasePortabilityManager
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.backup.JsonRestoreMode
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
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.StocktakeLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.MamoLocalAdvisorEngine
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
    val timestamp: Long = System.currentTimeMillis()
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
    val products: List<ProductEntity>,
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
    val currentRate: Double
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
    val stocktakeSessions: List<StocktakeSessionEntity> = emptyList(),
    val stocktakeFilter: StocktakeFilter = StocktakeFilter.ALL,
    val stocktakeQuery: String = "",
    val archives: List<MonthlyReportArchiveEntity> = emptyList(),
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
    private val jsonPortabilityManager: JsonDatabasePortabilityManager
) : ViewModel() {

    private val jsonSerializer = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val periodSelection = MutableStateFlow(PeriodSelectionState())
    private val stocktakeInputs = MutableStateFlow<Map<String, String>>(emptyMap())
    private val stocktakeUnitOverrides = MutableStateFlow<Map<String, String>>(emptyMap())
    private val stocktakeFilterFlow = MutableStateFlow(StocktakeFilter.ALL)
    private val stocktakeQueryFlow = MutableStateFlow("")
    private val isBusyFlow = MutableStateFlow(false)

    private var latestDataset: FinancialDatasetInput? = null
    private var latestWindow: PeriodWindow? = null

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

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

    private val _advisorMessages = MutableStateFlow(
        listOf(
            AdvisorChatMessage(
                id = "welcome",
                isUser = false,
                text = "أهلاً بك في المستشار المحاسبي المحلي لمتجر خردوات المامو. أعمل 100% محلياً على بيانات SQLite الحقيقية دون إنترنت أو Gemini API. اختر سؤالاً جاهزاً أو اكتب استفسارك أدناه."
            )
        )
    )
    val advisorMessages: StateFlow<List<AdvisorChatMessage>> = _advisorMessages.asStateFlow()

    private val _inspectedJsonBundle = MutableStateFlow<JsonPortableDatabaseBundle?>(null)
    val inspectedJsonBundle: StateFlow<JsonPortableDatabaseBundle?> = _inspectedJsonBundle.asStateFlow()

    val appSigningFingerprints: AppSigningFingerprints by lazy {
        AppSigningInfoHelper.readCurrentAppSigningFingerprints(context)
    }

    private val catalogFlow = combine(
        inventoryRepository.products,
        inventoryRepository.categories,
        inventoryRepository.latestRate,
        inventoryRepository.rateHistory,
        transactionRepository.otherAssets
    ) { prods, cats, latestRate, rates, assets ->
        arrayOf(prods, cats, latestRate?.usdToSypRate ?: 13500.0, rates, assets)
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
        combine(transactionRepository.capitalEntries, transactionRepository.cashClosings) { cap, close -> cap to close }
    ) { payments, debts, expenses, withdrawals, capClose ->
        arrayOf(payments, debts, expenses, withdrawals, capClose.first, capClose.second)
    }

    @Suppress("UNCHECKED_CAST")
    private val datasetFlow = combine(catalogFlow, ledgerPart1Flow, ledgerPart2Flow) { cat, p1, p2 ->
        BaseDatasetBundle(
            products = cat[0] as List<ProductEntity>,
            categories = cat[1] as List<CategoryEntity>,
            currentRate = cat[2] as Double,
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
            cashClosings = p2[5] as List<CashClosingEntity>
        )
    }

    private val metaFlow = combine(
        preferencesRepository.preferences,
        authRepository.activeSession,
        transactionRepository.stocktakeSessions,
        transactionRepository.monthlyArchives,
        isBusyFlow
    ) { prefs, session, sessions, archives, busy ->
        arrayOf(prefs, session, sessions, archives, busy)
    }

    private val stocktakeControlsFlow = combine(
        stocktakeInputs,
        stocktakeUnitOverrides,
        stocktakeFilterFlow,
        stocktakeQueryFlow
    ) { inputs, units, filter, query ->
        arrayOf(inputs, units, filter, query)
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<ComprehensiveReportsUiState> = combine(
        datasetFlow,
        periodSelection,
        metaFlow,
        stocktakeControlsFlow
    ) { data, period, meta, stCtrl ->
        val prefs = meta[0] as AppPreferences
        val session = meta[1] as ActiveSession?
        val sessions = meta[2] as List<StocktakeSessionEntity>
        val archives = meta[3] as List<MonthlyReportArchiveEntity>
        val busy = meta[4] as Boolean

        val inputCounts = stCtrl[0] as Map<String, String>
        val unitOverrides = stCtrl[1] as Map<String, String>
        val stFilter = stCtrl[2] as StocktakeFilter
        val stQuery = stCtrl[3] as String

        val input = FinancialDatasetInput(
            products = data.products,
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
            currentExchangeRate = data.currentRate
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

        val categoryMap = data.categories.associateBy { it.id }
        val now = System.currentTimeMillis()
        val thirtyDaysAgo = now - 30L * 86_400_000L

        val allDraftRows = data.products.filter { !it.isDeleted }.map { prod ->
            val selectedUnit = unitOverrides[prod.id] ?: prod.retailUnit.ifBlank { SupportedStocktakeUnit.PIECE.labelAr }
            val inputText = inputCounts[prod.id] ?: formatCleanNumber(prod.quantity)
            val parsedVal = inputText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: prod.quantity
            val countedBase = if (inputCounts.containsKey(prod.id)) {
                convertCountToBaseUnits(parsedVal, selectedUnit, prod.retailUnit, prod.unitsPerWholesale)
            } else {
                prod.quantity
            }
            val unitCostUsd = CurrencyConverter.toUsd(
                prod.purchasePrice,
                CurrencyCode.fromCode(prod.purchaseCurrency),
                data.currentRate
            )
            val retailPriceUsd = CurrencyConverter.toUsd(
                prod.retailPrice,
                CurrencyCode.fromCode(prod.retailCurrency),
                data.currentRate
            )
            val diffQty = countedBase - prod.quantity
            val diffUsd = diffQty * unitCostUsd
            val isOut = prod.quantity <= 0.0001
            val isLow = prod.quantity > 0.0001 && prod.quantity <= prod.minAlertQuantity
            val isSlow = prod.quantity > 0.0 && (prod.lastSoldAt == null || prod.lastSoldAt < thirtyDaysAgo)

            StocktakeDraftRow(
                productId = prod.id,
                sku = prod.sku,
                barcode = prod.barcode,
                productName = prod.name,
                categoryId = prod.categoryId,
                categoryName = categoryMap[prod.categoryId]?.name ?: "عامة",
                baseUnit = prod.retailUnit.ifBlank { "قطعة" },
                unitsPerWholesale = prod.unitsPerWholesale.coerceAtLeast(1.0),
                systemQty = prod.quantity,
                minAlertQuantity = prod.minAlertQuantity,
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
                isSlowMoving = isSlow
            )
        }

        val perms = session?.permissions
        ComprehensiveReportsUiState(
            periodMode = period.mode,
            selectedYear = period.year,
            selectedMonthZeroBased = period.monthZeroBased,
            customStartMillis = period.customStartMillis,
            customEndMillis = period.customEndMillis,
            report = report,
            periodSalesInvoices = periodSales,
            periodPurchaseInvoices = periodPurchases,
            otherAssets = data.otherAssets.filter { !it.isDeleted },
            stocktakeRows = allDraftRows,
            stocktakeSessions = sessions,
            stocktakeFilter = stFilter,
            stocktakeQuery = stQuery,
            archives = archives,
            preferences = prefs,
            canViewReports = perms?.canViewReports ?: false,
            canViewProfits = perms?.canViewProfits ?: false,
            canViewCostPrice = perms?.canViewCostPrice ?: false,
            isAdmin = session?.user?.role == "ADMIN",
            isBusy = busy
        )
    }.flowOn(Dispatchers.Default).stateIn(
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
        viewModelScope.launch(Dispatchers.Default) {
            _drillDownDetail.value = ComprehensiveFinancialEngine.buildKpiDrillDown(key, dataset, window)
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
    fun setStocktakeFilter(filter: StocktakeFilter) { stocktakeFilterFlow.value = filter }
    fun setStocktakeQuery(query: String) { stocktakeQueryFlow.value = query }

    fun updateStocktakeCount(productId: String, rawText: String) {
        stocktakeInputs.update { it + (productId to rawText) }
    }

    fun updateStocktakeUnit(productId: String, unitLabel: String) {
        stocktakeUnitOverrides.update { it + (productId to unitLabel) }
        // Reset input text only if user hasn't typed a manual count yet so unit conversions stay predictable
        val existingRow = uiState.value.stocktakeRows.firstOrNull { it.productId == productId }
        if (existingRow != null && !stocktakeInputs.value.containsKey(productId)) {
            val converted = convertBaseToSelectedUnit(
                existingRow.systemQty,
                unitLabel,
                existingRow.baseUnit,
                existingRow.unitsPerWholesale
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
        val rows = state.stocktakeRows
        if (rows.isEmpty()) {
            _statusMessage.value = "لا توجد أصناف في المخزون للجرد"
            return
        }
        val user = authRepository.activeSession.value?.user
        if (user == null) {
            _statusMessage.value = "يرجى تسجيل الدخول أولاً"
            return
        }
        viewModelScope.launch {
            isBusyFlow.value = true
            val lines = rows.map { r ->
                val rawQty = r.countedQtyInputText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: r.systemQty
                StocktakeLineInput(
                    productId = r.productId,
                    countedQtyInput = rawQty,
                    countedUnitName = r.selectedUnit,
                    countedQtyInBaseUnit = r.countedBaseQty
                )
            }
            transactionRepository.saveStocktakeSession(
                title = title.ifBlank { "جرد المستودع - ${state.report?.periodTitle.orEmpty()}" },
                lines = lines,
                applyReconciliation = applyReconciliation,
                note = note,
                userId = user.id,
                userName = user.name
            ).onSuccess { session ->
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
                exporter.generateComprehensiveReportPdf(
                    report = report,
                    stocktakeRows = state.stocktakeRows,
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
                exporter.generateComprehensiveWorkbookFile(
                    report = report,
                    stocktakeRows = state.stocktakeRows,
                    showProfits = state.canViewProfits,
                    showCosts = state.canViewCostPrice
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
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        exporter.exportComprehensiveWorkbookXlsx(
                            outputStream = out,
                            report = report,
                            stocktakeRows = state.stocktakeRows,
                            showProfits = state.canViewProfits,
                            showCosts = state.canViewCostPrice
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

    // Local Smart Advisor Q&A (100% offline SQLite, zero external API)
    fun sendAdvisorQuestion(rawQuestion: String) {
        val q = rawQuestion.trim()
        if (q.isBlank()) return
        val state = uiState.value
        val report = state.report ?: return
        val userMsg = AdvisorChatMessage(id = "u_${System.currentTimeMillis()}", isUser = true, text = q)
        val replyText = MamoLocalAdvisorEngine.answerQuestion(
            question = q,
            report = report,
            stocktakeRows = state.stocktakeRows,
            digitStyle = state.preferences.digitStyle,
            canViewProfits = state.canViewProfits,
            canViewCostPrice = state.canViewCostPrice
        )
        val botMsg = AdvisorChatMessage(id = "a_${System.currentTimeMillis() + 1}", isUser = false, text = replyText)
        _advisorMessages.update { it + userMsg + botMsg }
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

    private fun convertCountToBaseUnits(
        inputQty: Double,
        selectedUnit: String,
        productBaseUnit: String,
        unitsPerWholesale: Double
    ): Double {
        if (selectedUnit == productBaseUnit) return inputQty
        return when (selectedUnit) {
            SupportedStocktakeUnit.CARTON.labelAr -> inputQty * unitsPerWholesale.coerceAtLeast(1.0)
            SupportedStocktakeUnit.DOZEN.labelAr -> inputQty * 12.0
            else -> inputQty
        }
    }

    private fun convertBaseToSelectedUnit(
        baseQty: Double,
        selectedUnit: String,
        productBaseUnit: String,
        unitsPerWholesale: Double
    ): Double {
        if (selectedUnit == productBaseUnit) return baseQty
        return when (selectedUnit) {
            SupportedStocktakeUnit.CARTON.labelAr -> baseQty / unitsPerWholesale.coerceAtLeast(1.0)
            SupportedStocktakeUnit.DOZEN.labelAr -> baseQty / 12.0
            else -> baseQty
        }
    }

    private fun formatCleanNumber(v: Double): String {
        val rounded = kotlin.math.round(v * 100.0) / 100.0
        return if (abs(rounded - rounded.toLong()) < 0.001) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded)
        }
    }
}
