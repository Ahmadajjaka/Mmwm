package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.export.ComprehensiveReportExporter
import com.example.core.export.WhatsAppShareHelper
import com.example.core.export.WhatsAppShareRequest
import com.example.core.notifications.AlertCheckRunner
import com.example.core.printing.BluetoothPrinterAvailability
import com.example.core.printing.BluetoothPrinterDevice
import com.example.core.printing.EscPosPrinterManager
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.local.dao.PurchaseFilteredTotalsRow
import com.example.data.local.dao.SalesFilteredTotalsRow
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CapitalEntity
import com.example.data.local.entity.CashClosingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.ExpenseEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.OwnerWithdrawalEntity
import com.example.data.local.entity.PaymentEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private const val INVOICES_PAGE_SIZE = 50

data class BackofficeUiState(
    val salesInvoices: List<SalesInvoiceEntity> = emptyList(),
    val salesItems: List<SalesInvoiceItemEntity> = emptyList(),
    val purchaseInvoices: List<PurchaseInvoiceEntity> = emptyList(),
    val returns: List<ReturnEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val inventoryCostValueUsd: Double = 0.0,
    val activeProductsCount: Int = 0,
    val debts: List<DebtEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val withdrawals: List<OwnerWithdrawalEntity> = emptyList(),
    val capitalEntries: List<CapitalEntity> = emptyList(),
    val cashClosings: List<CashClosingEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val unreadNotifications: Int = 0,
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val currentExchangeRate: Double = 13500.0,
    val salesFilteredTotal: Int = 0,
    val purchaseFilteredTotal: Int = 0,
    val salesTotals: SalesFilteredTotalsRow = SalesFilteredTotalsRow(),
    val purchaseTotals: PurchaseFilteredTotalsRow = PurchaseFilteredTotalsRow(),
    val hasMoreSales: Boolean = false,
    val hasMorePurchases: Boolean = false,
    val invoiceSearchQuery: String = "",
    val invoicePaymentMethod: String = "ALL",
    val invoiceStatusFilter: String = "ALL",
    val invoiceDateStartMillis: Long = 0L,
    val invoiceDateEndMillis: Long = 0L
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class InvoicesAndFinanceViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val inventoryRepository: InventoryRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val pdfGenerator: PdfInvoiceGenerator,
    private val printerManager: EscPosPrinterManager,
    private val alertCheckRunner: AlertCheckRunner,
    private val reportExporter: ComprehensiveReportExporter
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pdfToShare = MutableStateFlow<File?>(null)
    val pdfToShare: StateFlow<File?> = _pdfToShare.asStateFlow()

    private val _shareFile = MutableStateFlow<Pair<File, String>?>(null)
    val shareFile: StateFlow<Pair<File, String>?> = _shareFile.asStateFlow()

    private val _whatsAppShareRequest = MutableStateFlow<WhatsAppShareRequest?>(null)
    val whatsAppShareRequest: StateFlow<WhatsAppShareRequest?> = _whatsAppShareRequest.asStateFlow()

    private val _isClosingCash = MutableStateFlow(false)
    val isClosingCash: StateFlow<Boolean> = _isClosingCash.asStateFlow()

    private val _selectedSaleItems = MutableStateFlow<List<SalesInvoiceItemEntity>>(emptyList())
    val selectedSaleItems: StateFlow<List<SalesInvoiceItemEntity>> = _selectedSaleItems.asStateFlow()

    private val _pairedBluetoothPrinters = MutableStateFlow<List<BluetoothPrinterDevice>>(emptyList())
    val pairedBluetoothPrinters: StateFlow<List<BluetoothPrinterDevice>> = _pairedBluetoothPrinters.asStateFlow()

    private val _discoveredBluetoothPrinters = MutableStateFlow<List<BluetoothPrinterDevice>>(emptyList())
    val discoveredBluetoothPrinters: StateFlow<List<BluetoothPrinterDevice>> = _discoveredBluetoothPrinters.asStateFlow()

    private val _isScanningBluetooth = MutableStateFlow(false)
    val isScanningBluetooth: StateFlow<Boolean> = _isScanningBluetooth.asStateFlow()

    private var bluetoothScanJob: Job? = null

    private val _purchaseProductQuery = MutableStateFlow("")
    private val _purchaseCategoryId = MutableStateFlow<String?>(null)
    val purchasePickerProducts: StateFlow<List<ProductEntity>> = combine(
        _purchaseProductQuery.debounce { if (it.isBlank()) 0L else 150L },
        _purchaseCategoryId
    ) { q, catId -> q to catId }
        .flatMapLatest { (q, catId) ->
            inventoryRepository.observeProductsPaged(
                query = q,
                categoryId = catId,
                onlyInStock = false,
                limit = 40
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _invoiceSearchQuery = MutableStateFlow("")
    private val _invoicePaymentFilter = MutableStateFlow("ALL")
    private val _invoiceStatusFilter = MutableStateFlow("ALL")
    private val _invoiceDateRange = MutableStateFlow(0L to 0L)
    private val _salesLimit = MutableStateFlow(INVOICES_PAGE_SIZE)
    private val _purchaseLimit = MutableStateFlow(INVOICES_PAGE_SIZE)

    private val debouncedInvoiceSearch = _invoiceSearchQuery
        .debounce { q -> if (q.isBlank()) 0L else 180L }

    private data class InvoiceQueryParams(
        val query: String,
        val paymentMethod: String,
        val statusFilter: String,
        val startMillis: Long,
        val endMillis: Long,
        val salesLimit: Int,
        val purchaseLimit: Int
    )

    private val invoiceParamsFlow = combine(
        debouncedInvoiceSearch,
        _invoicePaymentFilter,
        _invoiceStatusFilter,
        _invoiceDateRange,
        combine(_salesLimit, _purchaseLimit) { s, p -> s to p }
    ) { q, pay, status, dateRange, limits ->
        InvoiceQueryParams(
            query = q,
            paymentMethod = pay,
            statusFilter = status,
            startMillis = dateRange.first,
            endMillis = dateRange.second,
            salesLimit = limits.first,
            purchaseLimit = limits.second
        )
    }

    private val pagedInvoicesBundleFlow = invoiceParamsFlow.flatMapLatest { p ->
        val countsAndTotals = combine(
            transactionRepository.observeFilteredSalesInvoicesTotals(
                query = p.query,
                paymentMethod = p.paymentMethod,
                statusFilter = p.statusFilter,
                startMillis = p.startMillis,
                endMillis = p.endMillis
            ),
            transactionRepository.observeFilteredPurchaseInvoicesTotals(
                query = p.query,
                statusFilter = p.statusFilter,
                startMillis = p.startMillis,
                endMillis = p.endMillis
            )
        ) { sTot, pTot -> sTot to pTot }

        combine(
            transactionRepository.observeSalesInvoicesPaged(
                query = p.query,
                paymentMethod = p.paymentMethod,
                statusFilter = p.statusFilter,
                startMillis = p.startMillis,
                endMillis = p.endMillis,
                limit = p.salesLimit
            ),
            transactionRepository.observePurchaseInvoicesPaged(
                query = p.query,
                statusFilter = p.statusFilter,
                startMillis = p.startMillis,
                endMillis = p.endMillis,
                limit = p.purchaseLimit
            ),
            countsAndTotals
        ) { sales, purchases, (salesTotals, purchaseTotals) ->
            arrayOf<Any>(sales, salesTotals, purchases, purchaseTotals)
        }
    }

    private val invoiceFilterSnapshotFlow = combine(
        _invoiceSearchQuery,
        _invoicePaymentFilter,
        _invoiceStatusFilter,
        _invoiceDateRange
    ) { q, pay, status, dateRange ->
        arrayOf<Any>(q, pay, status, dateRange.first, dateRange.second)
    }

    private val rateAndInventorySummaryFlow = inventoryRepository.latestRate.flatMapLatest { rate ->
        val rateVal = rate?.usdToSypRate ?: 13500.0
        inventoryRepository.observeInventorySummaryStats(rateVal, 0L).map { summary ->
            rateVal to summary
        }
    }

    private val invoicesFlow = combine(
        pagedInvoicesBundleFlow,
        transactionRepository.returns,
        rateAndInventorySummaryFlow,
        invoiceFilterSnapshotFlow
    ) { paged, rets, rateAndSummary, filterSnap ->
        arrayOf<Any?>(paged, rets, rateAndSummary.first, rateAndSummary.second, filterSnap)
    }

    private val partyDebtFlow = combine(
        transactionRepository.customers,
        transactionRepository.suppliers,
        transactionRepository.debts,
        transactionRepository.payments,
        transactionRepository.expenses
    ) { c, s, d, p, e ->
        Triple(c to s, d to p, e)
    }

    private val ledgerAdminFlow = combine(
        transactionRepository.withdrawals,
        transactionRepository.capitalEntries,
        transactionRepository.cashClosings,
        transactionRepository.notifications,
        combine(transactionRepository.auditLogs, authRepository.allUsers) { a, u -> a to u }
    ) { w, cap, close, notifs, auditUsers ->
        Triple(w to cap, close to notifs, auditUsers)
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<BackofficeUiState> = combine(
        invoicesFlow,
        partyDebtFlow,
        ledgerAdminFlow,
        inventoryRepository.observeCategoriesPaged("", 60)
    ) { inv, party, admin, cats ->
        val unread = admin.second.second.count { !it.isRead }
        val pagedArr = inv[0] as Array<Any>
        val salesPage = pagedArr[0] as List<SalesInvoiceEntity>
        val salesTotals = pagedArr[1] as SalesFilteredTotalsRow
        val purchasePage = pagedArr[2] as List<PurchaseInvoiceEntity>
        val purchaseTotals = pagedArr[3] as PurchaseFilteredTotalsRow
        val invSummary = inv[3] as com.example.data.local.dao.InventorySummaryStatsRow
        val filterSnap = inv[4] as Array<Any>
        BackofficeUiState(
            salesInvoices = salesPage,
            salesItems = emptyList(),
            purchaseInvoices = purchasePage,
            returns = inv[1] as List<ReturnEntity>,
            products = emptyList(),
            categories = cats,
            inventoryCostValueUsd = invSummary.totalCostUsd,
            activeProductsCount = invSummary.totalCount,
            currentExchangeRate = inv[2] as Double,
            customers = party.first.first,
            suppliers = party.first.second,
            debts = party.second.first,
            payments = party.second.second,
            expenses = party.third,
            withdrawals = admin.first.first,
            capitalEntries = admin.first.second,
            cashClosings = admin.second.first,
            notifications = admin.second.second,
            unreadNotifications = unread,
            auditLogs = admin.third.first,
            users = admin.third.second,
            salesFilteredTotal = salesTotals.invoiceCount,
            purchaseFilteredTotal = purchaseTotals.invoiceCount,
            salesTotals = salesTotals,
            purchaseTotals = purchaseTotals,
            hasMoreSales = salesPage.size < salesTotals.invoiceCount,
            hasMorePurchases = purchasePage.size < purchaseTotals.invoiceCount,
            invoiceSearchQuery = filterSnap[0] as String,
            invoicePaymentMethod = filterSnap[1] as String,
            invoiceStatusFilter = filterSnap[2] as String,
            invoiceDateStartMillis = filterSnap[3] as Long,
            invoiceDateEndMillis = filterSnap[4] as Long
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackofficeUiState())

    fun setInvoiceSearchQuery(q: String) {
        _salesLimit.value = INVOICES_PAGE_SIZE
        _purchaseLimit.value = INVOICES_PAGE_SIZE
        _invoiceSearchQuery.value = q
    }

    fun setInvoicePaymentFilter(method: String) {
        _salesLimit.value = INVOICES_PAGE_SIZE
        _invoicePaymentFilter.value = method
    }

    fun setInvoiceStatusFilter(status: String) {
        _salesLimit.value = INVOICES_PAGE_SIZE
        _purchaseLimit.value = INVOICES_PAGE_SIZE
        _invoiceStatusFilter.value = status
    }

    fun setInvoiceDateRange(startMillis: Long, endMillis: Long) {
        _salesLimit.value = INVOICES_PAGE_SIZE
        _purchaseLimit.value = INVOICES_PAGE_SIZE
        _invoiceDateRange.value = startMillis to endMillis
    }

    fun loadMoreSalesInvoices() {
        val current = uiState.value
        if (current.hasMoreSales || _salesLimit.value <= current.salesInvoices.size) {
            _salesLimit.update { it + INVOICES_PAGE_SIZE }
        }
    }

    fun loadMorePurchaseInvoices() {
        val current = uiState.value
        if (current.hasMorePurchases || _purchaseLimit.value <= current.purchaseInvoices.size) {
            _purchaseLimit.update { it + INVOICES_PAGE_SIZE }
        }
    }

    fun clearMessage() { _statusMessage.value = null }
    fun clearPdf() { _pdfToShare.value = null }
    fun clearShareFile() { _shareFile.value = null }
    fun clearWhatsAppShare() { _whatsAppShareRequest.value = null }

    private fun requireAdminSession(actionLabel: String): com.example.data.repository.ActiveSession? {
        val session = authRepository.activeSession.value
        if (session == null || session.role != UserRole.ADMIN) {
            _statusMessage.value = "هذه العملية محصورة بحساب المدير فقط ($actionLabel)"
            return null
        }
        return session
    }

    private fun requireReportsOrAdminSession(actionLabel: String): com.example.data.repository.ActiveSession? {
        val session = authRepository.activeSession.value
        if (session == null || (session.role != UserRole.ADMIN && !session.permissions.canViewReports)) {
            _statusMessage.value = "لا تملك صلاحية تنفيذ هذه العملية ($actionLabel)"
            return null
        }
        return session
    }
    fun setPurchaseProductQuery(query: String) { _purchaseProductQuery.value = query }
    fun setPurchaseCategoryFilter(categoryId: String?) { _purchaseCategoryId.value = categoryId }

    suspend fun findExistingProductForPurchase(
        nameOrQuery: String,
        barcode: String? = null
    ): ProductEntity? = inventoryRepository.findExistingProductForPurchase(nameOrQuery, barcode)

    fun loadSaleItems(invoiceId: String) {
        viewModelScope.launch {
            _selectedSaleItems.value = transactionRepository.getSalesInvoiceItems(invoiceId)
        }
    }

    fun printThermalSale(invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalInvoice(invoice, items, prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة الفاتورة #${invoice.invoiceNumber}" }
                .onFailure { _statusMessage.value = "تعذر الطباعة الحرارية: ${it.localizedMessage}" }
        }
    }

    fun printA4Sale(context: Context, invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val customer = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            val prefs = preferencesRepository.preferences.first()
            printerManager.printA4ViaAndroidPrintService(
                context,
                invoice,
                items,
                prefs,
                customerPhone = customer?.phone,
                customerAddress = customer?.address
            )
        }
    }

    fun shareSalePdf(invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val customer = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            val prefs = preferencesRepository.preferences.first()
            _pdfToShare.value = pdfGenerator.generateSalesInvoicePdf(
                invoice,
                items,
                prefs,
                customerPhone = customer?.phone,
                customerAddress = customer?.address
            )
        }
    }

    fun shareSaleToWhatsApp(invoice: SalesInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getSalesInvoiceItems(invoice.id)
            val customer = invoice.customerId?.let { transactionRepository.getCustomerById(it) }
            val prefs = preferencesRepository.preferences.first()
            val pdfFile = pdfGenerator.generateSalesInvoicePdf(
                invoice = invoice,
                items = items,
                prefs = prefs,
                customerPhone = customer?.phone,
                customerAddress = customer?.address
            )
            val text = WhatsAppShareHelper.buildSalesInvoiceWhatsAppText(invoice, items, prefs)
            _whatsAppShareRequest.value = WhatsAppShareRequest(
                pdfFile = pdfFile,
                messageText = text,
                phoneNumber = customer?.phone,
                chooserTitle = "إرسال الفاتورة #${invoice.invoiceNumber} عبر واتساب"
            )
        }
    }

    fun sharePurchasePdf(invoice: PurchaseInvoiceEntity) {
        viewModelScope.launch {
            val items = transactionRepository.getPurchaseInvoiceItems(invoice.id)
            val prefs = preferencesRepository.preferences.first()
            _pdfToShare.value = pdfGenerator.generatePurchaseInvoicePdf(invoice, items, prefs)
        }
    }

    fun cancelSaleInvoice(invoiceId: String) {
        viewModelScope.launch {
            val session = authRepository.activeSession.value ?: return@launch
            if (!session.permissions.canCancelInvoice) {
                _statusMessage.value = "إلغاء الفواتير محصور بالمدير أو المخوّلين فقط"
                return@launch
            }
            transactionRepository.cancelSalesInvoice(invoiceId, session.user.id, session.user.name)
                .onSuccess { _statusMessage.value = "تم إلغاء الفاتورة وإرجاع المخزون" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun createPurchaseInvoice(
        lines: List<PurchaseLineInput>,
        supplierId: String?,
        supplierName: String,
        displayCurrency: CurrencyCode,
        paymentMethod: PaymentMethodType,
        paidAmount: Double,
        discount: Double,
        notes: String?,
        debtDueDateAt: Long? = null
    ) {
        val session = requireAdminSession("إنشاء فاتورة شراء") ?: return
        val user = session.user
        viewModelScope.launch {
            transactionRepository.completePurchase(
                lines, supplierId, supplierName, displayCurrency, paymentMethod, paidAmount, discount, notes, user.id, user.name, debtDueDateAt
            ).onSuccess {
                _statusMessage.value = "تم تسجيل فاتورة الشراء #${it.invoiceNumber} وتحديث المخزون ومتوسط التكلفة ✓"
            }.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun processReturn(isSaleReturn: Boolean, invoiceId: String, productId: String, qty: Double, reason: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.processReturn(isSaleReturn, invoiceId, productId, qty, reason, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل المرتجع #${it.returnNumber} وتحديث المخزون ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun printThermalReturnReceipt(ret: ReturnEntity) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalReturnReceipt(ret, prefs)
                .onSuccess { _statusMessage.value = "تمت طباعة إيصال المرتجع #${ret.returnNumber} ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "تعذرت الطباعة الحرارية لإيصال المرتجع" }
        }
    }

    fun shareReturnReceiptPdf(ret: ReturnEntity) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val file = pdfGenerator.generateReturnReceiptPdf(ret, prefs)
            _pdfToShare.value = file
        }
    }

    fun addCustomer(name: String, phone: String?, address: String?, creditLimitUsd: Double?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.saveCustomer(name, phone, address, creditLimitUsd, user.id)
                .onSuccess { _statusMessage.value = "تمت إضافة الزبون: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateCustomerCreditLimit(customerId: String, newLimitUsd: Double?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.updateCustomerCreditLimit(customerId, newLimitUsd, user.id)
                .onSuccess {
                    val label = if (it.creditLimitUsd == null) "تم إلغاء سقف الدين لـ ${it.name}" else "تم تحديث سقف الدين لـ ${it.name} ✓"
                    _statusMessage.value = label
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun printDailyClosingReport(
        summary: com.example.ui.screens.DailyClosingSummary,
        includeProfit: Boolean
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printThermalDailyClosing(
                dateKey = summary.dateKey,
                salesCount = summary.salesCount,
                totalSalesUsd = summary.totalSalesUsd,
                totalCollectedUsd = summary.totalCollectedUsd,
                totalCreditAddedUsd = summary.totalCreditAddedUsd,
                totalExpensesUsd = summary.totalExpensesUsd,
                totalWithdrawalsUsd = summary.totalWithdrawalsUsd,
                totalProfitUsd = summary.totalProfitUsd,
                netCashInDrawerUsd = summary.netCashInDrawerUsd,
                exchangeRate = summary.exchangeRate,
                includeProfit = includeProfit,
                prefs = prefs
            ).onSuccess {
                _statusMessage.value = "تمت طباعة ملخص إقفال الصندوق اليومي ✓"
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "تعذرت الطباعة الحرارية"
            }
        }
    }

    fun shareDailyClosingPdf(
        summary: com.example.ui.screens.DailyClosingSummary,
        includeProfit: Boolean
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val file = pdfGenerator.generateDailyClosingPdf(
                dateKey = summary.dateKey,
                salesCount = summary.salesCount,
                totalSalesUsd = summary.totalSalesUsd,
                totalCollectedUsd = summary.totalCollectedUsd,
                totalCreditAddedUsd = summary.totalCreditAddedUsd,
                totalExpensesUsd = summary.totalExpensesUsd,
                totalWithdrawalsUsd = summary.totalWithdrawalsUsd,
                totalProfitUsd = summary.totalProfitUsd,
                netCashInDrawerUsd = summary.netCashInDrawerUsd,
                exchangeRate = summary.exchangeRate,
                includeProfit = includeProfit,
                prefs = prefs
            )
            _pdfToShare.value = file
        }
    }

    fun addSupplier(
        name: String,
        phone: String?,
        address: String?,
        onCreated: (SupplierEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.saveSupplier(name, phone, address, user.id)
                .onSuccess {
                    _statusMessage.value = "تمت إضافة المورّد: ${it.name}"
                    onCreated(it)
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteSupplier(supplierId: String, onDeleted: () -> Unit = {}) {
        val session = requireAdminSession("حذف مورّد") ?: return
        val user = session.user
        viewModelScope.launch {
            transactionRepository.deleteSupplier(supplierId, user.id, user.name)
                .onSuccess {
                    _statusMessage.value = "تم حذف/أرشفة المورّد بنجاح مع حفظ الفواتير السابقة"
                    onDeleted()
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun payDebt(debtId: String, amount: Double, currency: CurrencyCode, note: String?) {
        viewModelScope.launch {
            val user = authRepository.activeSession.value?.user ?: return@launch
            transactionRepository.recordDebtPayment(debtId, amount, currency, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل الدفعة وتحديث الرصيد ✓" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateDebtDueDate(debtId: String, dueDateAt: Long?) {
        viewModelScope.launch {
            transactionRepository.updateDebtDueDate(debtId, dueDateAt)
                .onSuccess {
                    _statusMessage.value = if (dueDateAt != null) "تم تحديد موعد استحقاق الدين ✓" else "تمت إزالة موعد الاستحقاق"
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun sharePartyStatementPdf(partyId: String, partyName: String, isCustomer: Boolean, balanceUsd: Double) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val partyDebts = uiState.value.debts.filter { it.partyId == partyId }
            _pdfToShare.value = pdfGenerator.generateDebtStatementPdf(
                partyName, isCustomer, balanceUsd, partyDebts, uiState.value.currentExchangeRate, prefs
            )
        }
    }

    fun sharePartyStatementToWhatsApp(
        partyId: String,
        partyName: String,
        isCustomer: Boolean,
        balanceUsd: Double,
        phone: String? = null
    ) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val rate = uiState.value.currentExchangeRate
            val partyDebts = uiState.value.debts.filter { it.partyId == partyId }
            val resolvedPhone = phone?.takeIf { it.isNotBlank() } ?: if (isCustomer) {
                uiState.value.customers.firstOrNull { it.id == partyId }?.phone
            } else {
                uiState.value.suppliers.firstOrNull { it.id == partyId }?.phone
            }
            val pdfFile = pdfGenerator.generateDebtStatementPdf(
                partyName, isCustomer, balanceUsd, partyDebts, rate, prefs
            )
            val text = WhatsAppShareHelper.buildStatementWhatsAppText(
                partyName = partyName,
                isCustomer = isCustomer,
                balanceUsd = balanceUsd,
                debts = partyDebts,
                rate = rate,
                prefs = prefs
            )
            _whatsAppShareRequest.value = WhatsAppShareRequest(
                pdfFile = pdfFile,
                messageText = text,
                phoneNumber = resolvedPhone,
                chooserTitle = "إرسال كشف حساب ($partyName) عبر واتساب"
            )
        }
    }

    fun addExpense(
        category: String,
        amount: Double,
        currency: CurrencyCode,
        isLoss: Boolean,
        receiptUri: String?,
        note: String?,
        paymentMethod: String = "CASH",
        attachmentName: String? = null
    ) {
        val session = requireReportsOrAdminSession("تسجيل مصروف") ?: return
        val user = session.user
        viewModelScope.launch {
            transactionRepository.addExpense(
                category = category,
                amount = amount,
                currency = currency,
                isOperatingLoss = isLoss,
                receiptUri = receiptUri,
                note = note,
                userId = user.id,
                userName = user.name,
                paymentMethod = paymentMethod,
                attachmentName = attachmentName
            )
                .onSuccess { _statusMessage.value = "تم تسجيل المصروف بنجاح" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addWithdrawal(
        amount: Double,
        currency: CurrencyCode,
        note: String?,
        paymentMethod: String = "CASH"
    ) {
        val session = requireReportsOrAdminSession("تسجيل سحب شخصي") ?: return
        val user = session.user
        viewModelScope.launch {
            transactionRepository.addOwnerWithdrawal(
                amount = amount,
                currency = currency,
                note = note,
                userId = user.id,
                userName = user.name,
                paymentMethod = paymentMethod
            )
                .onSuccess { _statusMessage.value = "تم تسجيل السحب الشخصي (منفصل عن المصاريف)" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun addCapital(type: String, amount: Double, currency: CurrencyCode, note: String?) {
        val session = requireAdminSession("حركة رأس المال") ?: return
        val user = session.user
        viewModelScope.launch {
            transactionRepository.addCapitalEntry(type, amount, currency, note, user.id, user.name)
                .onSuccess { _statusMessage.value = "تم تسجيل حركة رأس المال" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun closeCashRegister(
        actualUsd: Double,
        actualSyp: Double,
        note: String?,
        openingCashOverrideUsd: Double? = null
    ) {
        val session = requireAdminSession("إغلاق الصندوق اليومي") ?: return
        if (!actualUsd.isFinite() || actualUsd < 0.0 || !actualSyp.isFinite() || actualSyp < 0.0 ||
            (openingCashOverrideUsd != null && (!openingCashOverrideUsd.isFinite() || openingCashOverrideUsd < 0.0))
        ) {
            _statusMessage.value = "القيم المالية المدخلة غير صالحة"
            return
        }
        if (_isClosingCash.value) return
        viewModelScope.launch {
            _isClosingCash.value = true
            try {
                val user = session.user
                val today = NumberFormatter.todayDateKey()
                val todayStart = com.example.data.local.DailySummaryRollupEngine.startOfDayMillis()
                val todayEnd = com.example.data.local.DailySummaryRollupEngine.endOfDayMillis()
                val openingCashUsd = openingCashOverrideUsd ?: (
                    uiState.value.cashClosings
                        .filter { !it.isDeleted && it.dateKey < today }
                        .maxByOrNull { it.createdAt }
                        ?.actualCountedUsd
                        ?: 0.0
                    )
                val todayCashSalesUsd = transactionRepository
                    .observeSalesRangeSummary(todayStart, todayEnd)
                    .first()
                    .totalPaidUsd
                val todayDebtCollectionsUsd = uiState.value.payments
                    .filter {
                        !it.isDeleted &&
                            it.direction == "IN" &&
                            !it.note.orEmpty().startsWith("دفعة فاتورة مبيع") &&
                            NumberFormatter.todayDateKey(it.createdAt) == today
                    }
                    .sumOf { it.amountUsd }
                val todayCashPurchasesUsd = uiState.value.purchaseInvoices
                    .filter { !it.isCancelled && !it.isDeleted && NumberFormatter.todayDateKey(it.createdAt) == today }
                    .sumOf { it.paidUsd }
                val todaySupplierPaymentsUsd = uiState.value.payments
                    .filter { !it.isDeleted && it.direction == "OUT" && NumberFormatter.todayDateKey(it.createdAt) == today }
                    .sumOf { it.amountUsd }
                val todayExpensesUsd = uiState.value.expenses
                    .filter { !it.isDeleted && NumberFormatter.todayDateKey(it.expenseDateAt) == today }
                    .sumOf { it.amountUsd }
                val todayWithdrawalsUsd = uiState.value.withdrawals
                    .filter { !it.isDeleted && NumberFormatter.todayDateKey(it.withdrawalDateAt) == today }
                    .sumOf { it.amountUsd }
                val outflowsAndExpensesUsd = todayCashPurchasesUsd + todaySupplierPaymentsUsd + todayExpensesUsd
                val expectedUsd = (
                    openingCashUsd +
                        todayCashSalesUsd + todayDebtCollectionsUsd -
                        outflowsAndExpensesUsd - todayWithdrawalsUsd
                    )

                transactionRepository.closeDailyCash(
                    expectedCashUsd = expectedUsd,
                    actualCountedUsd = actualUsd,
                    expectedCashSyp = 0.0,
                    actualCountedSyp = actualSyp,
                    note = note,
                    userId = user.id,
                    userName = user.name,
                    openingCashUsd = openingCashUsd,
                    cashSalesUsd = todayCashSalesUsd,
                    debtCollectionsUsd = todayDebtCollectionsUsd,
                    outflowsAndExpensesUsd = outflowsAndExpensesUsd,
                    ownerWithdrawalsUsd = todayWithdrawalsUsd
                )
                    .onSuccess { _statusMessage.value = "تم إغلاق الصندوق اليومي وحفظ المطابقة ✓" }
                    .onFailure { _statusMessage.value = it.localizedMessage }
            } finally {
                _isClosingCash.value = false
            }
        }
    }

    fun markNotificationRead(id: String) = viewModelScope.launch { transactionRepository.markNotificationRead(id) }
    fun markAllNotificationsRead() = viewModelScope.launch { transactionRepository.markAllNotificationsRead() }

    fun runNotificationChecksNow() {
        viewModelScope.launch {
            val summary = alertCheckRunner.runScheduledChecks(postSystemNotifications = true)
            _statusMessage.value = "تم الفحص: ${summary.lowStockCount} صنف منخفض المخزون • ${summary.dueDebtsCount} دين مستحق/قريب"
        }
    }

    fun setLowStockNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLowStockNotificationsEnabled(enabled) }
    }

    fun setDebtReminderNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDebtReminderNotificationsEnabled(enabled) }
    }

    fun setDebtReminderDaysAhead(days: Int) {
        viewModelScope.launch { preferencesRepository.setDebtReminderDaysAhead(days) }
    }

    // Workers (Admin Only)
    fun createWorker(name: String, pin: String, permissions: WorkerPermissions) {
        viewModelScope.launch {
            authRepository.createWorker(name, pin, permissions)
                .onSuccess { _statusMessage.value = "تم إنشاء حساب العامل: ${it.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateWorker(workerId: String, permissions: WorkerPermissions, newPin: String?) {
        viewModelScope.launch {
            authRepository.updateWorkerPermissions(workerId, permissions, newPin)
                .onSuccess { _statusMessage.value = "تم تحديث صلاحيات العامل" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleWorkerActive(workerId: String, active: Boolean) {
        viewModelScope.launch {
            authRepository.toggleWorkerActive(workerId, active)
                .onSuccess { _statusMessage.value = if (active) "تم تفعيل العامل" else "تم إيقاف العامل" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteWorker(workerId: String) {
        viewModelScope.launch {
            authRepository.deleteWorker(workerId)
                .onSuccess { _statusMessage.value = "تم حذف العامل" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun exportDailyEmployeeOperationsPdf(dateKey: String) {
        if (requireReportsOrAdminSession("تصدير تقرير الموظفين") == null) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val dayLogs = uiState.value.auditLogs.filter { NumberFormatter.todayDateKey(it.createdAt) == dateKey }
            val file = kotlinx.coroutines.withContext(Dispatchers.IO) {
                reportExporter.generateDailyEmployeeOperationsPdf(dateKey, dayLogs, prefs)
            }
            _pdfToShare.value = file
            _statusMessage.value = "تم تجهيز تقرير عمليات الموظفين PDF ($dateKey) ✓"
        }
    }

    fun exportDailyEmployeeOperationsExcel(dateKey: String) {
        if (requireReportsOrAdminSession("تصدير تقرير الموظفين") == null) return
        viewModelScope.launch {
            val dayLogs = uiState.value.auditLogs.filter { NumberFormatter.todayDateKey(it.createdAt) == dateKey }
            val file = kotlinx.coroutines.withContext(Dispatchers.IO) {
                reportExporter.generateDailyEmployeeOperationsWorkbookFile(dateKey, dayLogs)
            }
            _shareFile.value = file to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            _statusMessage.value = "تم تجهيز تقرير عمليات الموظفين Excel ($dateKey) ✓"
        }
    }

    // Settings
    fun updateStoreProfile(name: String, subtitle: String, phone: String, address: String, footer: String) {
        if (requireAdminSession("بيانات المتجر") == null) return
        viewModelScope.launch {
            preferencesRepository.updateStoreProfile(name, subtitle, phone, address, footer)
            _statusMessage.value = "تم حفظ بيانات المتجر"
        }
    }

    fun updatePrinterConfig(type: PrinterConnectionType, address: String, name: String, width: PaperWidthMm) {
        if (requireAdminSession("إعدادات الطابعة") == null) return
        viewModelScope.launch {
            preferencesRepository.updatePrinterConfig(type, address, name, width)
            _statusMessage.value = "تم حفظ إعدادات الطابعة"
        }
    }

    fun getBluetoothAvailability(): BluetoothPrinterAvailability = printerManager.getBluetoothAvailability()

    fun requiredBluetoothPermissions(): Array<String> = printerManager.requiredBluetoothPermissions()

    fun loadPairedBluetoothPrinters(silent: Boolean = false) {
        printerManager.getPairedBluetoothPrinters()
            .onSuccess { list ->
                _pairedBluetoothPrinters.value = list
                if (!silent && list.isEmpty()) {
                    _statusMessage.value = "لا توجد طابعات بلوتوث مقترنة حالياً"
                }
            }
            .onFailure {
                if (!silent) _statusMessage.value = it.localizedMessage
            }
    }

    fun startBluetoothPrinterScan() {
        val availability = printerManager.getBluetoothAvailability()
        if (availability != BluetoothPrinterAvailability.READY || !printerManager.hasBluetoothScanPermission()) {
            _statusMessage.value = when (availability) {
                BluetoothPrinterAvailability.NOT_SUPPORTED -> "البلوتوث غير مدعوم على هذا الجهاز"
                BluetoothPrinterAvailability.BLUETOOTH_DISABLED -> "يرجى تشغيل البلوتوث أولاً للبحث عن الطابعات"
                BluetoothPrinterAvailability.PERMISSION_REQUIRED,
                BluetoothPrinterAvailability.READY -> "يرجى منح صلاحيات البلوتوث أولاً"
            }
            return
        }
        loadPairedBluetoothPrinters(silent = true)
        bluetoothScanJob?.cancel()
        _discoveredBluetoothPrinters.value = emptyList()
        _isScanningBluetooth.value = true
        bluetoothScanJob = viewModelScope.launch {
            val collector = launch {
                printerManager.observeDiscoveredBluetoothPrinters().collect { dev ->
                    _discoveredBluetoothPrinters.update { current ->
                        if (current.any { it.address.equals(dev.address, ignoreCase = true) }) {
                            current
                        } else {
                            current + dev
                        }
                    }
                }
            }
            delay(15_000L)
            collector.cancel()
            _isScanningBluetooth.value = false
        }
    }

    fun stopBluetoothPrinterScan() {
        bluetoothScanJob?.cancel()
        bluetoothScanJob = null
        _isScanningBluetooth.value = false
    }

    fun selectBluetoothPrinter(device: BluetoothPrinterDevice, width: PaperWidthMm) {
        stopBluetoothPrinterScan()
        if (requireAdminSession("اختيار الطابعة") == null) return
        viewModelScope.launch {
            preferencesRepository.updatePrinterConfig(
                PrinterConnectionType.BLUETOOTH,
                device.address,
                device.name,
                width
            )
            _statusMessage.value = "تم اختيار طابعة البلوتوث: ${device.name} ✓"
        }
    }

    fun updateLowStockThreshold(
        threshold: Double,
        applyGlobally: Boolean,
        applyToExistingProducts: Boolean = false
    ) {
        val session = requireAdminSession("حد النقص العام") ?: return
        if (!threshold.isFinite() || threshold < 0.0) {
            _statusMessage.value = "قيمة حد النقص غير صالحة"
            return
        }
        val clean = threshold.coerceAtLeast(0.0)
        viewModelScope.launch {
            preferencesRepository.updateLowStockThreshold(clean, applyGlobally)
            if (applyToExistingProducts) {
                val user = session.user
                inventoryRepository.applyLowStockThresholdToAllProducts(clean, user.id, user.name)
                    .onSuccess { count ->
                        _statusMessage.value = "تم حفظ حد النقص ($clean) وتطبيقه على $count صنف ✓"
                    }
                    .onFailure {
                        _statusMessage.value = "تم حفظ حد النقص العام، تعذر تعميمه على الأصناف"
                    }
            } else {
                _statusMessage.value = "تم حفظ حد النقص العام بنجاح ✓"
            }
        }
    }

    fun updateCurrencySymbols(usdSymbol: String, localSymbol: String) {
        if (requireAdminSession("رموز العملة") == null) return
        viewModelScope.launch {
            preferencesRepository.updateCurrencySymbols(usdSymbol, localSymbol)
            _statusMessage.value = "تم تحديث رمز العملة في التقارير والفواتير ✓"
        }
    }

    fun testThermalPrinter() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            printerManager.printTestPage(prefs)
                .onSuccess { _statusMessage.value = "تم إرسال صفحة الاختبار للطابعة بنجاح ✓" }
                .onFailure { _statusMessage.value = "فشل اختبار الطابعة: ${it.localizedMessage}" }
        }
    }

    fun updateBackupConfig(autoEnabled: Boolean, hour: Int, retention: Int) {
        if (requireAdminSession("إعدادات النسخ الاحتياطي") == null) return
        viewModelScope.launch {
            preferencesRepository.updateBackupSettings(autoEnabled, hour, retention)
            _statusMessage.value = "تم تحديث جدول النسخ الاحتياطي"
        }
    }

    fun setSafBackupUri(uri: Uri) {
        if (requireAdminSession("مجلد النسخ الاحتياطي") == null) return
        viewModelScope.launch {
            preferencesRepository.setSafBackupTreeUri(uri.toString())
            _statusMessage.value = "تم تحديد مجلد النسخ الاحتياطي المحلي بنجاح"
        }
    }

    fun updateAdminSecurity(newPin: String?, biometricEnabled: Boolean, firebaseUser: FirebaseUser?) {
        if (requireAdminSession("إعدادات الأمان") == null) return
        viewModelScope.launch {
            authRepository.updateAdminSecurity(newPin, biometricEnabled, firebaseUser)
                .onSuccess { _statusMessage.value = "تم تحديث إعدادات الأمان" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }
}
