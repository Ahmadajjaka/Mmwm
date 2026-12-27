package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.backup.InvoicesOnlyImportMode
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
import kotlinx.coroutines.flow.distinctUntilChanged
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.data.repository.PurchaseLineInput
import com.example.domain.engine.AccountingAnalyticsCalculator
import com.example.domain.engine.CashBasisProfitEngine
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.UserRole
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormattedSalesInvoiceDialog
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.BackofficeUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class InvoiceDateFilterMode {
    ALL,
    TODAY,
    WEEK,
    MONTH,
    CUSTOM_FROM,
    CUSTOM_EXACT
}

private sealed interface UnifiedInvoiceEntry {
    val stableKey: String
    val createdAt: Long

    data class Sale(val invoice: SalesInvoiceEntity) : UnifiedInvoiceEntry {
        override val stableKey: String = "sale_${invoice.id}"
        override val createdAt: Long = invoice.createdAt
    }

    data class Purchase(val invoice: PurchaseInvoiceEntity) : UnifiedInvoiceEntry {
        override val stableKey: String = "purchase_${invoice.id}"
        override val createdAt: Long = invoice.createdAt
    }
}

private fun matchesInvoiceDate(
    timestamp: Long,
    mode: InvoiceDateFilterMode,
    selectedDateKey: String?,
    todayKey: String,
    weekKeys: Set<String>
): Boolean {
    val itemKey = NumberFormatter.todayDateKey(timestamp)
    val monthPrefix = todayKey.take(7)
    return when (mode) {
        InvoiceDateFilterMode.ALL -> true
        InvoiceDateFilterMode.TODAY -> itemKey == todayKey
        InvoiceDateFilterMode.WEEK -> itemKey in weekKeys
        InvoiceDateFilterMode.MONTH -> itemKey.startsWith(monthPrefix)
        InvoiceDateFilterMode.CUSTOM_FROM -> selectedDateKey == null || itemKey >= selectedDateKey
        InvoiceDateFilterMode.CUSTOM_EXACT -> selectedDateKey == null || itemKey == selectedDateKey
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoicesScreen(
    uiState: BackofficeUiState,
    selectedSaleItems: List<SalesInvoiceItemEntity>,
    session: ActiveSession,
    prefs: AppPreferences,
    onLoadSaleItems: (String) -> Unit,
    onPrintThermalSale: (SalesInvoiceEntity) -> Unit,
    onPrintA4Sale: (android.content.Context, SalesInvoiceEntity) -> Unit,
    onShareSalePdf: (SalesInvoiceEntity) -> Unit,
    onSharePurchasePdf: (PurchaseInvoiceEntity) -> Unit,
    onCancelSaleInvoice: (String) -> Unit,
    onCreatePurchase: (List<PurchaseLineInput>, String?, String, CurrencyCode, PaymentMethodType, Double, Double, String?) -> Unit,
    onProcessReturn: (Boolean, String, String, Double, String?) -> Unit,
    purchasePickerProducts: List<ProductEntity> = emptyList(),
    onSearchPurchaseProducts: (String) -> Unit = {},
    onFilterPurchaseCategory: (String?) -> Unit = {},
    onFindExistingProductForPurchase: (suspend (String, String?) -> ProductEntity?)? = null,
    onQuickAddSupplier: ((String, String?, String?, (SupplierEntity) -> Unit) -> Unit)? = null,
    onDeleteSupplier: ((String, () -> Unit) -> Unit)? = null,
    onCreatePurchaseWithDueDate: ((List<PurchaseLineInput>, String?, String, CurrencyCode, PaymentMethodType, Double, Double, String?, Long?) -> Unit)? = null,
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null,
    onShareSaleWhatsApp: ((SalesInvoiceEntity) -> Unit)? = null,
    inspectedInvoicesBundle: JsonPortableDatabaseBundle? = null,
    onExportInvoicesOnlySaf: (Uri) -> Unit = {},
    onShareInvoicesOnlyJson: () -> Unit = {},
    onExportCatalogOnlySaf: (Uri) -> Unit = {},
    onShareCatalogOnlyJson: () -> Unit = {},
    onInspectInvoicesOnlyUri: (Uri) -> Unit = {},
    onConfirmInvoicesOnlyImport: (InvoicesOnlyImportMode) -> Unit = {},
    onClearInvoicesInspection: () -> Unit = {},
    onRepeatSaleInvoice: ((SalesInvoiceEntity, List<SalesInvoiceItemEntity>) -> Unit)? = null,
    onSearchQueryChange: (String) -> Unit = {},
    onPaymentFilterChange: (String) -> Unit = {},
    onStatusFilterChange: (String) -> Unit = {},
    onDateRangeChange: (Long, Long) -> Unit = { _, _ -> },
    onLoadMoreSales: () -> Unit = {},
    onLoadMorePurchases: () -> Unit = {},
    onPrintReturnThermal: (ReturnEntity) -> Unit = {},
    onShareReturnPdf: (ReturnEntity) -> Unit = {}
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canCancel = session.role == UserRole.ADMIN || session.permissions.canCancelInvoice
    val canSeeProfit = session.role == UserRole.ADMIN || session.permissions.canViewProfits
    val canExport = session.role == UserRole.ADMIN || session.permissions.canViewReports
    val canImportInvoices = session.role == UserRole.ADMIN

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeTypeFilter by remember { mutableStateOf<InvoiceTypeFilter?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PAID, DEBT
    var paymentMethodFilter by remember { mutableStateOf("ALL") } // ALL, CASH, CREDIT, PARTIAL
    var dateFilterMode by remember { mutableStateOf(InvoiceDateFilterMode.ALL) }
    var selectedDateKey by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showSelectiveExportDialog by remember { mutableStateOf(false) }
    var inspectingSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var cancelConfirmSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var cancelPinTargetSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var showNewPurchase by remember { mutableStateOf(false) }
    var returnTargetSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }

    val safInvoicesOnlyExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportInvoicesOnlySaf(uri)
    }

    val safCatalogOnlyExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportCatalogOnlySaf(uri)
    }

    val safInvoicesOnlyImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectInvoicesOnlyUri(uri)
    }

    val todayKey = remember { NumberFormatter.todayDateKey() }
    val weekKeys = remember { AccountingAnalyticsCalculator.lastSevenDaysKeys() }
    val normalizedQuery = remember(searchQuery) { NumberFormatter.normalizeArabicForSearch(searchQuery) }
    val customerById = remember(uiState.customers) { uiState.customers.associateBy { it.id } }
    val supplierById = remember(uiState.suppliers) { uiState.suppliers.associateBy { it.id } }
    val cashLedger = remember(uiState.salesInvoices, uiState.salesItems, uiState.returns, uiState.payments, uiState.debts) {
        CashBasisProfitEngine.buildLedger(
            salesInvoices = uiState.salesInvoices,
            salesItems = uiState.salesItems,
            returns = uiState.returns,
            payments = uiState.payments,
            debts = uiState.debts
        )
    }

    val typeCounts = remember(uiState.salesInvoices, uiState.purchaseInvoices, cashLedger) {
        var saleCount = 0
        var installmentCount = 0
        var debtCount = 0
        uiState.salesInvoices.forEach { inv ->
            when (resolveSaleColorKind(inv, cashLedger.invoiceStatuses[inv.id])) {
                InvoiceColorKind.SALE -> saleCount++
                InvoiceColorKind.INSTALLMENT -> installmentCount++
                InvoiceColorKind.DEBT -> debtCount++
                InvoiceColorKind.PURCHASE, InvoiceColorKind.CANCELLED -> Unit
            }
        }
        uiState.purchaseInvoices.forEach { inv ->
            when (resolvePurchaseSettlementKind(inv)) {
                InvoiceColorKind.INSTALLMENT -> installmentCount++
                InvoiceColorKind.DEBT -> debtCount++
                else -> Unit
            }
        }
        mapOf(
            InvoiceTypeFilter.SALE to saleCount,
            InvoiceTypeFilter.PURCHASE to uiState.purchaseInvoices.size,
            InvoiceTypeFilter.INSTALLMENT to installmentCount,
            InvoiceTypeFilter.DEBT to debtCount
        )
    }

    val filteredSales = remember(
        uiState.salesInvoices,
        normalizedQuery,
        statusFilter,
        paymentMethodFilter,
        activeTypeFilter,
        dateFilterMode,
        selectedDateKey,
        customerById,
        cashLedger
    ) {
        uiState.salesInvoices.filter { inv ->
            val custPhone = inv.customerId?.let { customerById[it]?.phone }.orEmpty()
            val st = cashLedger.invoiceStatuses[inv.id]
            val effectiveStatus = st?.effectivePaymentStatus ?: inv.paymentStatus
            val colorKind = resolveSaleColorKind(inv, st)
            val matchQ = normalizedQuery.isBlank() ||
                inv.invoiceNumber.toString().contains(normalizedQuery) ||
                NumberFormatter.normalizeArabicForSearch(inv.customerName).contains(normalizedQuery) ||
                NumberFormatter.normalizeArabicForSearch(inv.userName).contains(normalizedQuery) ||
                custPhone.contains(normalizedQuery)
            val matchSt = when (statusFilter) {
                "PAID" -> effectiveStatus == "PAID"
                "DEBT" -> effectiveStatus != "PAID"
                else -> true
            }
            val matchPay = paymentMethodFilter == "ALL" ||
                inv.paymentMethod.equals(paymentMethodFilter, ignoreCase = true)
            val matchType = when (activeTypeFilter) {
                null -> true
                InvoiceTypeFilter.SALE -> colorKind == InvoiceColorKind.SALE
                InvoiceTypeFilter.PURCHASE -> false
                InvoiceTypeFilter.INSTALLMENT -> colorKind == InvoiceColorKind.INSTALLMENT
                InvoiceTypeFilter.DEBT -> colorKind == InvoiceColorKind.DEBT
            }
            val matchDate = matchesInvoiceDate(
                timestamp = inv.createdAt,
                mode = dateFilterMode,
                selectedDateKey = selectedDateKey,
                todayKey = todayKey,
                weekKeys = weekKeys
            )
            matchQ && matchSt && matchPay && matchType && matchDate
        }
    }

    val filteredPurchases = remember(
        uiState.purchaseInvoices,
        normalizedQuery,
        statusFilter,
        paymentMethodFilter,
        activeTypeFilter,
        dateFilterMode,
        selectedDateKey,
        supplierById
    ) {
        uiState.purchaseInvoices.filter { inv ->
            val supPhone = inv.supplierId?.let { supplierById[it]?.phone }.orEmpty()
            val settlementKind = resolvePurchaseSettlementKind(inv)
            val matchQ = normalizedQuery.isBlank() ||
                inv.invoiceNumber.toString().contains(normalizedQuery) ||
                NumberFormatter.normalizeArabicForSearch(inv.supplierName).contains(normalizedQuery) ||
                supPhone.contains(normalizedQuery)
            val matchSt = when (statusFilter) {
                "PAID" -> inv.paymentStatus == "PAID"
                "DEBT" -> inv.paymentStatus != "PAID"
                else -> true
            }
            val matchPay = paymentMethodFilter == "ALL" ||
                inv.paymentMethod.equals(paymentMethodFilter, ignoreCase = true)
            val matchType = when (activeTypeFilter) {
                null -> true
                InvoiceTypeFilter.SALE -> false
                InvoiceTypeFilter.PURCHASE -> true
                InvoiceTypeFilter.INSTALLMENT -> settlementKind == InvoiceColorKind.INSTALLMENT
                InvoiceTypeFilter.DEBT -> settlementKind == InvoiceColorKind.DEBT
            }
            val matchDate = matchesInvoiceDate(
                timestamp = inv.createdAt,
                mode = dateFilterMode,
                selectedDateKey = selectedDateKey,
                todayKey = todayKey,
                weekKeys = weekKeys
            )
            matchQ && matchSt && matchPay && matchType && matchDate
        }
    }

    val statusCounts = remember(
        selectedTab,
        uiState.salesInvoices,
        uiState.purchaseInvoices,
        normalizedQuery,
        activeTypeFilter,
        dateFilterMode,
        selectedDateKey,
        customerById,
        supplierById,
        cashLedger
    ) {
        var paidCount = 0
        var debtCount = 0
        var allCount = 0

        if (selectedTab == 0 || selectedTab == 3) {
            uiState.salesInvoices.forEach { inv ->
                val custPhone = inv.customerId?.let { customerById[it]?.phone }.orEmpty()
                val st = cashLedger.invoiceStatuses[inv.id]
                val effectiveStatus = st?.effectivePaymentStatus ?: inv.paymentStatus
                val colorKind = resolveSaleColorKind(inv, st)
                val matchQ = normalizedQuery.isBlank() ||
                    inv.invoiceNumber.toString().contains(normalizedQuery) ||
                    NumberFormatter.normalizeArabicForSearch(inv.customerName).contains(normalizedQuery) ||
                    NumberFormatter.normalizeArabicForSearch(inv.userName).contains(normalizedQuery) ||
                    custPhone.contains(normalizedQuery)
                val matchType = when (activeTypeFilter) {
                    null -> true
                    InvoiceTypeFilter.SALE -> colorKind == InvoiceColorKind.SALE
                    InvoiceTypeFilter.PURCHASE -> false
                    InvoiceTypeFilter.INSTALLMENT -> colorKind == InvoiceColorKind.INSTALLMENT
                    InvoiceTypeFilter.DEBT -> colorKind == InvoiceColorKind.DEBT
                }
                val matchDate = matchesInvoiceDate(
                    timestamp = inv.createdAt,
                    mode = dateFilterMode,
                    selectedDateKey = selectedDateKey,
                    todayKey = todayKey,
                    weekKeys = weekKeys
                )
                if (matchQ && matchType && matchDate) {
                    allCount++
                    if (effectiveStatus == "PAID") paidCount++ else debtCount++
                }
            }
        }

        if (selectedTab == 1 || selectedTab == 3) {
            uiState.purchaseInvoices.forEach { inv ->
                val supPhone = inv.supplierId?.let { supplierById[it]?.phone }.orEmpty()
                val settlementKind = resolvePurchaseSettlementKind(inv)
                val matchQ = normalizedQuery.isBlank() ||
                    inv.invoiceNumber.toString().contains(normalizedQuery) ||
                    NumberFormatter.normalizeArabicForSearch(inv.supplierName).contains(normalizedQuery) ||
                    supPhone.contains(normalizedQuery)
                val matchType = when (activeTypeFilter) {
                    null -> true
                    InvoiceTypeFilter.SALE -> false
                    InvoiceTypeFilter.PURCHASE -> true
                    InvoiceTypeFilter.INSTALLMENT -> settlementKind == InvoiceColorKind.INSTALLMENT
                    InvoiceTypeFilter.DEBT -> settlementKind == InvoiceColorKind.DEBT
                }
                val matchDate = matchesInvoiceDate(
                    timestamp = inv.createdAt,
                    mode = dateFilterMode,
                    selectedDateKey = selectedDateKey,
                    todayKey = todayKey,
                    weekKeys = weekKeys
                )
                if (matchQ && matchType && matchDate) {
                    allCount++
                    if (inv.paymentStatus == "PAID") paidCount++ else debtCount++
                }
            }
        }

        Triple(allCount, paidCount, debtCount)
    }

    fun selectColorTile(tile: InvoiceTypeFilter) {
        val nextFilter = if (activeTypeFilter == tile) null else tile
        activeTypeFilter = nextFilter
        if (nextFilter != null) {
            when (nextFilter) {
                InvoiceTypeFilter.SALE -> if (selectedTab != 0 && selectedTab != 3) selectedTab = 0
                InvoiceTypeFilter.PURCHASE -> if (selectedTab != 1 && selectedTab != 3) selectedTab = 1
                InvoiceTypeFilter.INSTALLMENT, InvoiceTypeFilter.DEBT -> if (selectedTab == 2) selectedTab = 3
            }
        }
    }

    val returnsList = remember(
        uiState.returns,
        normalizedQuery,
        dateFilterMode,
        selectedDateKey,
        todayKey,
        weekKeys
    ) {
        uiState.returns.filter { ret ->
            val matchQ = normalizedQuery.isBlank() ||
                ret.returnNumber.toString().contains(normalizedQuery) ||
                NumberFormatter.normalizeArabicForSearch(ret.partyName).contains(normalizedQuery) ||
                NumberFormatter.normalizeArabicForSearch(ret.productName).contains(normalizedQuery) ||
                NumberFormatter.normalizeArabicForSearch(ret.userName).contains(normalizedQuery)
            val matchDate = matchesInvoiceDate(
                timestamp = ret.createdAt,
                mode = dateFilterMode,
                selectedDateKey = selectedDateKey,
                todayKey = todayKey,
                weekKeys = weekKeys
            )
            matchQ && matchDate
        }
    }

    val unifiedEntries = remember(filteredSales, filteredPurchases) {
        (filteredSales.map { UnifiedInvoiceEntry.Sale(it) } +
            filteredPurchases.map { UnifiedInvoiceEntry.Purchase(it) })
            .sortedByDescending { it.createdAt }
    }

    val activeSalesPagerList = remember(selectedTab, filteredSales, unifiedEntries) {
        when (selectedTab) {
            3 -> unifiedEntries.filterIsInstance<UnifiedInvoiceEntry.Sale>().map { it.invoice }
            else -> filteredSales
        }
    }

    val listState = rememberLazyListState()
    val currentTabState by rememberUpdatedState(selectedTab)
    val hasMoreSalesState by rememberUpdatedState(uiState.hasMoreSales)
    val hasMorePurchasesState by rememberUpdatedState(uiState.hasMorePurchases)
    val salesLoadedCountState by rememberUpdatedState(uiState.salesInvoices.size)
    val purchaseLoadedCountState by rememberUpdatedState(uiState.purchaseInvoices.size)
    val loadMoreSalesCallback by rememberUpdatedState(onLoadMoreSales)
    val loadMorePurchasesCallback by rememberUpdatedState(onLoadMorePurchases)
    var lastAutoLoadedSalesSize by remember { mutableIntStateOf(-1) }
    var lastAutoLoadedPurchaseSize by remember { mutableIntStateOf(-1) }

    LaunchedEffect(uiState.invoiceSearchQuery, uiState.invoicePaymentMethod, uiState.invoiceStatusFilter, uiState.invoiceDateStartMillis, uiState.invoiceDateEndMillis) {
        lastAutoLoadedSalesSize = -1
        lastAutoLoadedPurchaseSize = -1
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to totalItems
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalItems) ->
                if (totalItems > 4 && lastVisible >= totalItems - 5) {
                    val tab = currentTabState
                    if ((tab == 0 || tab == 3) && hasMoreSalesState && salesLoadedCountState != lastAutoLoadedSalesSize) {
                        lastAutoLoadedSalesSize = salesLoadedCountState
                        loadMoreSalesCallback()
                    }
                    if ((tab == 1 || tab == 3) && hasMorePurchasesState && purchaseLoadedCountState != lastAutoLoadedPurchaseSize) {
                        lastAutoLoadedPurchaseSize = purchaseLoadedCountState
                        loadMorePurchasesCallback()
                    }
                }
            }
    }

    Scaffold(
        containerColor = ext.softSheetBg,
        floatingActionButton = {
            if (selectedTab == 1 && session.role == UserRole.ADMIN) {
                FloatingActionButton(
                    onClick = { showNewPurchase = true },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("new_purchase_invoice_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "فاتورة شراء جديدة")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(ext.softSheetBg)
                .testTag(if (selectedTab == 3) "invoices_all_list" else "invoices_main_list"),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 1) الرأس الداكن الموحّد القابل للتمرير (العنوان + أزرار التصدير/الاستيراد + المربعات اللونية + شريط البحث)
            item(key = "invoices_dark_header") {
                Surface(
                    shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.verticalGradient(
                                listOf(ext.darkCanvasStart, ext.darkCanvasEnd)
                            ),
                            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "الفواتير",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "بيع • شراء • تقسيط • دين",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VibrantEmerald,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canExport || canImportInvoices) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (canExport) {
                                        OutlinedButton(
                                            onClick = { showSelectiveExportDialog = true },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = ext.darkElevated,
                                                contentColor = Color.White
                                            ),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, ext.darkBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("invoices_export_only_btn")
                                        ) {
                                            Icon(Icons.Filled.FileUpload, contentDescription = "تصدير انتقائي", modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("تصدير", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (canImportInvoices) {
                                        FilledTonalButton(
                                            onClick = { safInvoicesOnlyImporter.launch(arrayOf("application/json", "text/*", "*/*")) },
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = HeroOrangeCta,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("invoices_import_only_btn")
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = "استيراد فواتير فقط", modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("استيراد فواتير", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // 4 Color-Coded Category Tiles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InvoiceTypeFilter.entries.forEach { tile ->
                                InvoiceColorCategoryTile(
                                    filter = tile,
                                    count = typeCounts[tile] ?: 0,
                                    selected = activeTypeFilter == tile,
                                    onClick = { selectColorTile(tile) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // شريط البحث الأبيض المدمج داخل الرأس الداكن مثل واجهة المخزون
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                onSearchQueryChange(it)
                            },
                            placeholder = {
                                Text(
                                    when (selectedTab) {
                                        0 -> "ابحث باسم الزبون أو رقم الفاتورة أو البائع..."
                                        1 -> "ابحث باسم المورّد أو رقم الفاتورة..."
                                        2 -> "ابحث باسم الزبون/المورّد أو الصنف..."
                                        else -> "ابحث في جميع الفواتير بالاسم أو الرقم..."
                                    },
                                    fontSize = 13.sp,
                                    color = Color(0xFF6B7F78)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = "بحث",
                                    tint = Color(0xFF12183A)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            onSearchQueryChange("")
                                        },
                                        modifier = Modifier.testTag("invoices_search_clear_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "مسح البحث",
                                            tint = Color(0xFF12183A)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(999.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                focusedBorderColor = VibrantEmerald,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = Color(0xFF12183A),
                                unfocusedTextColor = Color(0xFF12183A)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("invoices_search_input")
                        )
                    }
                }
            }

            // 2) التبويبات والفلاتر السريعة القابلة للتمرير مع القائمة (تترك مساحة الشاشة كلها للفواتير)
            item(key = "invoices_tabs_and_filters") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = ext.softSheetBg
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                if (activeTypeFilter == InvoiceTypeFilter.PURCHASE) activeTypeFilter = null
                            },
                            text = { Text("المبيعات", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("invoices_tab_sales")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                if (activeTypeFilter == InvoiceTypeFilter.SALE) activeTypeFilter = null
                            },
                            text = { Text("المشتريات", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("invoices_tab_purchases")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = {
                                selectedTab = 2
                                activeTypeFilter = null
                            },
                            text = { Text("المرتجعات", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("invoices_tab_returns")
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            text = { Text("الكل", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("invoices_tab_all")
                        )
                    }

                    // شريط الفلاتر المدمج (الأطراف + التواريخ + الحالة)
                    if (selectedTab == 0 && uiState.customers.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(uiState.customers.take(10), key = { it.id }) { cust ->
                                val isSelected = normalizedQuery.isNotBlank() &&
                                    NumberFormatter.normalizeArabicForSearch(cust.name) == normalizedQuery
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        val next = if (isSelected) "" else cust.name
                                        searchQuery = next
                                        onSearchQueryChange(next)
                                    },
                                    label = { Text(cust.name) }
                                )
                            }
                        }
                    } else if (selectedTab == 1 && uiState.suppliers.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(uiState.suppliers.take(10), key = { it.id }) { sup ->
                                val isSelected = normalizedQuery.isNotBlank() &&
                                    NumberFormatter.normalizeArabicForSearch(sup.name) == normalizedQuery
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        val next = if (isSelected) "" else sup.name
                                        searchQuery = next
                                        onSearchQueryChange(next)
                                    },
                                    label = { Text(sup.name) }
                                )
                            }
                        }
                    }

                    // فلاتر التاريخ + فلاتر الحالة مع الأرقام أعلى المدفوع والدين
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("invoices_filters_row")
                    ) {
                        if (selectedTab != 2) {
                            item {
                                InvoiceStatusCountChip(
                                    label = "كل الحالات",
                                    count = if (selectedTab == 1) uiState.purchaseFilteredTotal else uiState.salesFilteredTotal.takeIf { it > 0 } ?: statusCounts.first,
                                    selected = statusFilter == "ALL",
                                    accent = Color(0xFF0F766E),
                                    countTag = "invoice_status_count_all",
                                    chipTag = "invoice_status_chip_all",
                                    onClick = {
                                        statusFilter = "ALL"
                                        onStatusFilterChange("ALL")
                                    }
                                )
                            }
                            item {
                                InvoiceStatusCountChip(
                                    label = "مدفوعة",
                                    count = statusCounts.second,
                                    selected = statusFilter == "PAID",
                                    accent = Color(0xFF15803D),
                                    countTag = "invoice_status_count_paid",
                                    chipTag = "invoice_status_chip_paid",
                                    onClick = {
                                        statusFilter = "PAID"
                                        onStatusFilterChange("PAID")
                                    }
                                )
                            }
                            item {
                                InvoiceStatusCountChip(
                                    label = "دين وتقسيط",
                                    count = statusCounts.third,
                                    selected = statusFilter == "DEBT",
                                    accent = Color(0xFFDC2626),
                                    countTag = "invoice_status_count_debt",
                                    chipTag = "invoice_status_chip_debt",
                                    onClick = {
                                        statusFilter = "DEBT"
                                        onStatusFilterChange("DEBT")
                                    }
                                )
                            }
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.ALL,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.ALL
                                    selectedDateKey = null
                                    onDateRangeChange(0L, 0L)
                                },
                                label = { Text("كل التواريخ") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_date_all_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.TODAY,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.TODAY
                                    selectedDateKey = todayKey
                                    val s = com.example.data.local.DailySummaryRollupEngine.startOfDayMillis()
                                    val e = com.example.data.local.DailySummaryRollupEngine.endOfDayMillis()
                                    onDateRangeChange(s, e)
                                },
                                label = { Text("اليوم") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_date_today_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.WEEK,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.WEEK
                                    selectedDateKey = null
                                    val s = com.example.data.local.DailySummaryRollupEngine.startOfDayMillis() - 6L * 24L * 60L * 60L * 1000L
                                    val e = com.example.data.local.DailySummaryRollupEngine.endOfDayMillis()
                                    onDateRangeChange(s, e)
                                },
                                label = { Text("آخر 7 أيام") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_date_week_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.MONTH,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.MONTH
                                    selectedDateKey = null
                                    val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.DAY_OF_MONTH, 1) }
                                    val s = com.example.data.local.DailySummaryRollupEngine.startOfDayMillis(cal.timeInMillis)
                                    val e = com.example.data.local.DailySummaryRollupEngine.endOfDayMillis()
                                    onDateRangeChange(s, e)
                                },
                                label = { Text("هذا الشهر") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_date_month_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM ||
                                    dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT,
                                onClick = { showDatePicker = true },
                                leadingIcon = {
                                    Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text(
                                        if (selectedDateKey != null && (dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM || dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT)) {
                                            "تاريخ: $selectedDateKey"
                                        } else {
                                            "من تاريخ محدد"
                                        }
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_date_filter_btn")
                            )
                        }
                        if (selectedTab != 2) {
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "ALL",
                                    onClick = {
                                        paymentMethodFilter = "ALL"
                                        onPaymentFilterChange("ALL")
                                    },
                                    label = { Text("كل طرق الدفع") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_all")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "CASH",
                                    onClick = {
                                        paymentMethodFilter = "CASH"
                                        onPaymentFilterChange("CASH")
                                    },
                                    label = { Text("نقدية") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_cash")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "CREDIT",
                                    onClick = {
                                        paymentMethodFilter = "CREDIT"
                                        onPaymentFilterChange("CREDIT")
                                    },
                                    label = { Text("آجلة") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_credit")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "PARTIAL",
                                    onClick = {
                                        paymentMethodFilter = "PARTIAL"
                                        onPaymentFilterChange("PARTIAL")
                                    },
                                    label = { Text("جزئية") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_partial")
                                )
                            }
                        }
                    }

                    if (selectedDateKey != null &&
                        (dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM || dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT)
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM,
                                    onClick = { dateFilterMode = InvoiceDateFilterMode.CUSTOM_FROM },
                                    label = { Text("من $selectedDateKey فصاعداً") },
                                    modifier = Modifier.testTag("invoices_date_mode_from")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT,
                                    onClick = { dateFilterMode = InvoiceDateFilterMode.CUSTOM_EXACT },
                                    label = { Text("يوم $selectedDateKey فقط") },
                                    modifier = Modifier.testTag("invoices_date_mode_exact")
                                )
                            }
                            item {
                                TextButton(
                                    onClick = {
                                        dateFilterMode = InvoiceDateFilterMode.ALL
                                        selectedDateKey = null
                                    },
                                    modifier = Modifier.testTag("invoices_date_clear_btn")
                                ) {
                                    Text("مسح التاريخ")
                                }
                            }
                        }
                    }
                }
            }

            // 3) محتوى الفواتير بعرض كامل الشاشة وارتفاع مريح داخل نفس القائمة الموحدة
            when (selectedTab) {
                0 -> {
                    val activeFiltered = filteredSales.filter { !it.isCancelled }
                    val sumUsd = activeFiltered.sumOf { inv ->
                        cashLedger.invoiceStatuses[inv.id]?.netInvoiceTotalUsd ?: inv.totalUsd
                    }
                    val sumSyp = activeFiltered.sumOf { inv ->
                        val net = cashLedger.invoiceStatuses[inv.id]?.netInvoiceTotalUsd ?: inv.totalUsd
                        net * inv.exchangeRateAtCreation
                    }
                    val collectedUsd = activeFiltered.sumOf { inv ->
                        cashLedger.invoiceStatuses[inv.id]?.totalCollectedUsd ?: inv.paidUsd
                    }
                    val realizedProfitUsd = activeFiltered.sumOf { inv ->
                        cashLedger.invoiceStatuses[inv.id]?.realizedProfitUsd ?: inv.totalProfitUsd
                    }
                    val realizedProfitSyp = activeFiltered.sumOf { inv ->
                        val rp = cashLedger.invoiceStatuses[inv.id]?.realizedProfitUsd ?: inv.totalProfitUsd
                        rp * inv.exchangeRateAtCreation
                    }
                    val expectedProfitUsd = activeFiltered.sumOf { inv ->
                        cashLedger.invoiceStatuses[inv.id]?.expectedProfitUsd ?: 0.0
                    }

                    if (filteredSales.isEmpty()) {
                        item(key = "empty_sales") {
                            Box(modifier = Modifier.fillParentMaxHeight(0.55f).fillMaxWidth()) {
                                EmptyStateView(
                                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                    title = "لا توجد فواتير مبيع مطابقة",
                                    subtitle = "جرّب تغيير نوع الفاتورة أو اسم الزبون أو مسح فلتر التاريخ."
                                )
                            }
                        }
                    } else {
                        item(key = "sales_summary_bar") {
                            InvoiceTotalsSummaryCard(
                                title = "فواتير المبيع",
                                totalCount = if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.invoiceCount else filteredSales.size,
                                loadedCount = filteredSales.size,
                                totalUsd = if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.totalUsd else sumUsd,
                                totalSyp = if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.totalSyp else sumSyp,
                                paidUsd = if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.paidUsd else collectedUsd,
                                remainingUsd = if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.remainingUsd else (sumUsd - collectedUsd).coerceAtLeast(0.0),
                                profitUsd = if (canSeeProfit) (if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.profitUsd else realizedProfitUsd) else null,
                                profitSyp = if (canSeeProfit) (if (uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.profitSyp else realizedProfitSyp) else null,
                                prefs = prefs,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp)
                                    .testTag("sales_filter_summary_bar")
                            )
                        }
                        items(filteredSales, key = { it.id }) { inv ->
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                val invItems = remember(inv.id, uiState.salesItems) {
                                    uiState.salesItems.filter { it.invoiceId == inv.id }
                                }
                                ColorCodedSaleInvoiceCard(
                                    inv = inv,
                                    ledgerStatus = cashLedger.invoiceStatuses[inv.id],
                                    prefs = prefs,
                                    canSeeProfit = canSeeProfit,
                                    onClick = {
                                        onLoadSaleItems(inv.id)
                                        inspectingSale = inv
                                    },
                                    onRepeat = onRepeatSaleInvoice?.let { cb ->
                                        { cb(inv, invItems) }
                                    }
                                )
                            }
                        }
                        if (uiState.salesFilteredTotal > 0) {
                            item(key = "sales_pagination_footer") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "عرض ${uiState.salesInvoices.size} من أصل ${uiState.salesFilteredTotal} فاتورة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (uiState.hasMoreSales) {
                                        OutlinedButton(
                                            onClick = onLoadMoreSales,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("invoices_load_more_sales_btn")
                                        ) {
                                            Text("تحميل 50 فاتورة إضافية", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (filteredPurchases.isEmpty()) {
                        item(key = "empty_purchases") {
                            Box(modifier = Modifier.fillParentMaxHeight(0.55f).fillMaxWidth()) {
                                EmptyStateView(
                                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                    title = "لا توجد فواتير شراء مطابقة",
                                    subtitle = "سجّل فواتير الشراء من الموردين أو عدّل معايير البحث والتاريخ.",
                                    actionLabel = if (session.role == UserRole.ADMIN) "إنشاء فاتورة شراء" else null,
                                    onAction = if (session.role == UserRole.ADMIN) { { showNewPurchase = true } } else null
                                )
                            }
                        }
                    } else {
                        val totalPurUsd = filteredPurchases.sumOf { it.totalUsd }
                        val totalPurSyp = filteredPurchases.sumOf { it.totalUsd * it.exchangeRateAtCreation }
                        val totalPurPaidUsd = filteredPurchases.sumOf { it.paidUsd }
                        val totalPurRemUsd = filteredPurchases.sumOf { it.remainingUsd }
                        item(key = "purchases_summary_bar") {
                            InvoiceTotalsSummaryCard(
                                title = "فواتير الشراء",
                                totalCount = if (uiState.purchaseTotals.invoiceCount > 0) uiState.purchaseTotals.invoiceCount else filteredPurchases.size,
                                loadedCount = filteredPurchases.size,
                                totalUsd = if (uiState.purchaseTotals.invoiceCount > 0) uiState.purchaseTotals.totalUsd else totalPurUsd,
                                totalSyp = if (uiState.purchaseTotals.invoiceCount > 0) uiState.purchaseTotals.totalSyp else totalPurSyp,
                                paidUsd = if (uiState.purchaseTotals.invoiceCount > 0) uiState.purchaseTotals.paidUsd else totalPurPaidUsd,
                                remainingUsd = if (uiState.purchaseTotals.invoiceCount > 0) uiState.purchaseTotals.remainingUsd else totalPurRemUsd,
                                prefs = prefs,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp)
                                    .testTag("purchases_filter_summary_bar")
                            )
                        }
                        items(filteredPurchases, key = { it.id }) { inv ->
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                ColorCodedPurchaseInvoiceCard(
                                    inv = inv,
                                    prefs = prefs,
                                    onSharePdf = { onSharePurchasePdf(inv) }
                                )
                            }
                        }
                        if (uiState.purchaseFilteredTotal > 0) {
                            item(key = "purchases_pagination_footer") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "عرض ${uiState.purchaseInvoices.size} من أصل ${uiState.purchaseFilteredTotal} فاتورة شراء",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (uiState.hasMorePurchases) {
                                        OutlinedButton(
                                            onClick = onLoadMorePurchases,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("invoices_load_more_purchases_btn")
                                        ) {
                                            Text("تحميل 50 فاتورة شراء إضافية", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (returnsList.isEmpty()) {
                        item(key = "empty_returns") {
                            Box(modifier = Modifier.fillParentMaxHeight(0.55f).fillMaxWidth()) {
                                EmptyStateView(
                                    icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                                    title = "لا توجد مرتجعات مطابقة",
                                    subtitle = "يمكنك تسجيل مرتجع من تفاصيل أي فاتورة مبيع."
                                )
                            }
                        }
                    } else {
                        items(returnsList, key = { it.id }) { ret ->
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                ColorCodedReturnCard(
                                    ret = ret,
                                    prefs = prefs,
                                    onPrintThermal = { onPrintReturnThermal(ret) },
                                    onSharePdf = { onShareReturnPdf(ret) }
                                )
                            }
                        }
                    }
                }
                3 -> {
                    if (unifiedEntries.isEmpty()) {
                        item(key = "empty_all") {
                            Box(modifier = Modifier.fillParentMaxHeight(0.55f).fillMaxWidth()) {
                                EmptyStateView(
                                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                    title = "لا توجد فواتير مطابقة",
                                    subtitle = "جرّب تغيير الفلتر أو البحث لعرض فواتير البيع والشراء والتقسيط والدين."
                                )
                            }
                        }
                    } else {
                        val salesCount = unifiedEntries.count { it is UnifiedInvoiceEntry.Sale }
                        val purCount = unifiedEntries.count { it is UnifiedInvoiceEntry.Purchase }
                        val allTotalCount = if (uiState.salesTotals.invoiceCount > 0 || uiState.purchaseTotals.invoiceCount > 0) {
                            uiState.salesTotals.invoiceCount + uiState.purchaseTotals.invoiceCount
                        } else {
                            unifiedEntries.size
                        }
                        item(key = "all_summary_bar") {
                            InvoiceTotalsSummaryCard(
                                title = "إجمالي الفواتير",
                                totalCount = allTotalCount,
                                loadedCount = unifiedEntries.size,
                                totalUsd = uiState.salesTotals.totalUsd + uiState.purchaseTotals.totalUsd,
                                totalSyp = uiState.salesTotals.totalSyp + uiState.purchaseTotals.totalSyp,
                                paidUsd = uiState.salesTotals.paidUsd + uiState.purchaseTotals.paidUsd,
                                remainingUsd = uiState.salesTotals.remainingUsd + uiState.purchaseTotals.remainingUsd,
                                profitUsd = if (canSeeProfit && uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.profitUsd else null,
                                profitSyp = if (canSeeProfit && uiState.salesTotals.invoiceCount > 0) uiState.salesTotals.profitSyp else null,
                                prefs = prefs,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp)
                                    .testTag("all_invoices_summary_bar")
                            )
                        }
                        items(unifiedEntries, key = { it.stableKey }) { entry ->
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                when (entry) {
                                    is UnifiedInvoiceEntry.Sale -> {
                                        val invItems = remember(entry.invoice.id, uiState.salesItems) {
                                            uiState.salesItems.filter { it.invoiceId == entry.invoice.id }
                                        }
                                        ColorCodedSaleInvoiceCard(
                                            inv = entry.invoice,
                                            ledgerStatus = cashLedger.invoiceStatuses[entry.invoice.id],
                                            prefs = prefs,
                                            canSeeProfit = canSeeProfit,
                                            onClick = {
                                                onLoadSaleItems(entry.invoice.id)
                                                inspectingSale = entry.invoice
                                            },
                                            onRepeat = onRepeatSaleInvoice?.let { cb ->
                                                { cb(entry.invoice, invItems) }
                                            }
                                        )
                                    }
                                    is UnifiedInvoiceEntry.Purchase -> ColorCodedPurchaseInvoiceCard(
                                        inv = entry.invoice,
                                        prefs = prefs,
                                        onSharePdf = { onSharePurchasePdf(entry.invoice) }
                                    )
                                }
                            }
                        }
                        if (uiState.hasMoreSales || uiState.hasMorePurchases) {
                            item(key = "all_pagination_footer") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "عرض ${uiState.salesInvoices.size}/${uiState.salesFilteredTotal} بيع • ${uiState.purchaseInvoices.size}/${uiState.purchaseFilteredTotal} شراء",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (uiState.hasMoreSales) onLoadMoreSales()
                                            if (uiState.hasMorePurchases) onLoadMorePurchases()
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("invoices_load_more_all_btn")
                                    ) {
                                        Text("تحميل 50 فاتورة إضافية", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSelectiveExportDialog) {
        val stamp = remember { SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) }
        InvoicesSelectiveExportDialog(
            onExportInvoicesOnlySaf = {
                safInvoicesOnlyExporter.launch("mamo_invoices_only_$stamp.json")
            },
            onShareInvoicesOnlyJson = onShareInvoicesOnlyJson,
            onExportCatalogOnlySaf = {
                safCatalogOnlyExporter.launch("mamo_categories_products_$stamp.json")
            },
            onShareCatalogOnlyJson = onShareCatalogOnlyJson,
            onDismiss = { showSelectiveExportDialog = false }
        )
    }

    inspectedInvoicesBundle?.let { bundle ->
        InvoicesOnlyImportConfirmDialog(
            bundle = bundle,
            onConfirmMode = onConfirmInvoicesOnlyImport,
            onDismiss = onClearInvoicesInspection
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateKey?.let { NumberFormatter.utcPickerMillisFromDateKey(it) }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utcMillis ->
                        selectedDateKey = NumberFormatter.dateKeyFromUtcPickerMillis(utcMillis)
                        if (dateFilterMode != InvoiceDateFilterMode.CUSTOM_EXACT) {
                            dateFilterMode = InvoiceDateFilterMode.CUSTOM_FROM
                        }
                    }
                    showDatePicker = false
                }) { Text("تطبيق التاريخ") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    inspectingSale?.let { inv ->
        val matchedCustomer = remember(inv.customerId, uiState.customers) {
            inv.customerId?.let { cid -> uiState.customers.firstOrNull { it.id == cid } }
        }
        val initialIdx = remember(inv.id, activeSalesPagerList) {
            activeSalesPagerList.indexOfFirst { it.id == inv.id }.coerceAtLeast(0)
        }
        FormattedSalesInvoiceDialog(
            invoice = inv,
            items = selectedSaleItems,
            prefs = prefs,
            customerPhone = matchedCustomer?.phone,
            customerAddress = matchedCustomer?.address,
            canReturn = !inv.isCancelled && selectedSaleItems.isNotEmpty(),
            canCancel = canCancel && !inv.isCancelled,
            onPrintThermal = { onPrintThermalSale(inv) },
            onPrintA4 = { onPrintA4Sale(context, inv) },
            onSharePdf = { onShareSalePdf(inv) },
            onShareWhatsApp = onShareSaleWhatsApp?.let { cb -> { cb(inv) } },
            onRequestReturn = { returnTargetSale = inv; inspectingSale = null },
            onCancelInvoice = {
                inspectingSale = null
                cancelConfirmSale = inv
            },
            onDismiss = { inspectingSale = null },
            pagerInvoices = activeSalesPagerList,
            initialPageIndex = initialIdx,
            allSalesItems = uiState.salesItems,
            customersById = customerById,
            onPageChanged = { pagedInv -> onLoadSaleItems(pagedInv.id) },
            onPrintThermalFor = { pagedInv -> onPrintThermalSale(pagedInv) },
            onPrintA4For = { pagedInv -> onPrintA4Sale(context, pagedInv) },
            onSharePdfFor = { pagedInv -> onShareSalePdf(pagedInv) },
            onShareWhatsAppFor = onShareSaleWhatsApp?.let { cb -> { pagedInv -> cb(pagedInv) } },
            onRequestReturnFor = { pagedInv ->
                onLoadSaleItems(pagedInv.id)
                returnTargetSale = pagedInv
                inspectingSale = null
            },
            onCancelInvoiceFor = { pagedInv ->
                inspectingSale = null
                cancelConfirmSale = pagedInv
            }
        )
    }

    cancelConfirmSale?.let { inv ->
        com.example.ui.components.SensitiveDoubleConfirmDialog(
            title = "تأكيد إلغاء الفاتورة #${inv.invoiceNumber}",
            message = "سيتم إلغاء الفاتورة وإرجاع كمياتها إلى المخزون وإلغاء ذمتها المالية. هل تريد المتابعة؟",
            confirmLabel = "متابعة الإلغاء",
            onConfirm = {
                cancelConfirmSale = null
                if (onVerifyAdminPin != null) {
                    cancelPinTargetSale = inv
                } else {
                    onCancelSaleInvoice(inv.id)
                }
            },
            onDismiss = { cancelConfirmSale = null }
        )
    }

    cancelPinTargetSale?.let { inv ->
        if (onVerifyAdminPin != null) {
            com.example.ui.components.AdminPinVerificationDialog(
                title = "رمز المدير لإلغاء الفاتورة",
                actionDescription = "إلغاء فاتورة المبيع #${inv.invoiceNumber} يتطلب رمز PIN المدير.",
                onVerifyPin = { pin -> onVerifyAdminPin(pin, "إلغاء فاتورة مبيع #${inv.invoiceNumber}") },
                onVerified = {
                    cancelPinTargetSale = null
                    onCancelSaleInvoice(inv.id)
                },
                onDismiss = { cancelPinTargetSale = null }
            )
        }
    }

    if (showNewPurchase) {
        val pickerProducts = if (purchasePickerProducts.isNotEmpty() || uiState.products.isEmpty()) {
            purchasePickerProducts
        } else {
            uiState.products
        }
        NewPurchaseInvoiceDialog(
            products = pickerProducts,
            categories = uiState.categories,
            suppliers = uiState.suppliers,
            exchangeRate = uiState.currentExchangeRate,
            onSearchProducts = onSearchPurchaseProducts,
            onFilterCategory = onFilterPurchaseCategory,
            onFindExistingProduct = onFindExistingProductForPurchase,
            onAddSupplier = onQuickAddSupplier,
            onDeleteSupplier = onDeleteSupplier,
            onConfirm = { lines, supId, supName, curr, method, paid, disc, notes, dueDateAt ->
                if (onCreatePurchaseWithDueDate != null) {
                    onCreatePurchaseWithDueDate(lines, supId, supName, curr, method, paid, disc, notes, dueDateAt)
                } else {
                    onCreatePurchase(lines, supId, supName, curr, method, paid, disc, notes)
                }
                showNewPurchase = false
            },
            onDismiss = { showNewPurchase = false }
        )
    }

    returnTargetSale?.let { inv ->
        InvoiceReturnDialog(
            invoice = inv,
            selectedSaleItems = selectedSaleItems,
            returns = uiState.returns,
            prefs = prefs,
            onConfirm = { productId, qty, reason ->
                onProcessReturn(true, inv.id, productId, qty, reason)
                returnTargetSale = null
            },
            onDismiss = { returnTargetSale = null }
        )
    }
}
