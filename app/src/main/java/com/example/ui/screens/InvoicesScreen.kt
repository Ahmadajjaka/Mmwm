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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.backup.InvoicesOnlyImportMode
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.local.entity.SupplierEntity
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
    onRepeatSaleInvoice: ((SalesInvoiceEntity, List<SalesInvoiceItemEntity>) -> Unit)? = null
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
                            onValueChange = { searchQuery = it },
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
                                        onClick = { searchQuery = "" },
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
                                    onClick = { searchQuery = if (isSelected) "" else cust.name },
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
                                    onClick = { searchQuery = if (isSelected) "" else sup.name },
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
                                    count = statusCounts.first,
                                    selected = statusFilter == "ALL",
                                    accent = Color(0xFF0F766E),
                                    countTag = "invoice_status_count_all",
                                    chipTag = "invoice_status_chip_all",
                                    onClick = { statusFilter = "ALL" }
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
                                    onClick = { statusFilter = "PAID" }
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
                                    onClick = { statusFilter = "DEBT" }
                                )
                            }
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.ALL,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.ALL
                                    selectedDateKey = null
                                },
                                label = { Text("كل التواريخ") },
                                modifier = Modifier.testTag("invoices_date_all_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.TODAY,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.TODAY
                                    selectedDateKey = todayKey
                                },
                                label = { Text("اليوم") },
                                modifier = Modifier.testTag("invoices_date_today_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = dateFilterMode == InvoiceDateFilterMode.WEEK,
                                onClick = {
                                    dateFilterMode = InvoiceDateFilterMode.WEEK
                                    selectedDateKey = null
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
                                    onClick = { paymentMethodFilter = "ALL" },
                                    label = { Text("كل طرق الدفع") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_all")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "CASH",
                                    onClick = { paymentMethodFilter = "CASH" },
                                    label = { Text("نقدية") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_cash")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "CREDIT",
                                    onClick = { paymentMethodFilter = "CREDIT" },
                                    label = { Text("آجلة") },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoices_pay_credit")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = paymentMethodFilter == "PARTIAL",
                                    onClick = { paymentMethodFilter = "PARTIAL" },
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
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .testTag("sales_filter_summary_bar")
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "عدد الفواتير: ${filteredSales.size} • الإجمالي: ${NumberFormatter.formatDualCurrencyExact(sumUsd, sumSyp, prefs.digitStyle)} • المحصل: ${NumberFormatter.formatCurrency(collectedUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (canSeeProfit && activeFiltered.isNotEmpty()) {
                                        Text(
                                            text = "الربح النقدي المحقق: ${NumberFormatter.formatDualCurrencyExact(realizedProfitUsd, realizedProfitSyp, prefs.digitStyle)}" +
                                                if (expectedProfitUsd > 0.01) " • متوقع من الديون: ${NumberFormatter.formatCurrency(expectedProfitUsd, CurrencyCode.USD, prefs.digitStyle)}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.profit,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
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
                        item(key = "purchases_summary_bar") {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .testTag("purchases_filter_summary_bar")
                            ) {
                                Text(
                                    text = "فواتير الشراء: ${filteredPurchases.size} • الإجمالي: ${NumberFormatter.formatDualCurrencyExact(totalPurUsd, totalPurSyp, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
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
                                ColorCodedReturnCard(ret = ret, prefs = prefs)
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
                        item(key = "all_summary_bar") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .testTag("all_invoices_summary_bar")
                            ) {
                                Text(
                                    text = "الإجمالي: ${unifiedEntries.size} فاتورة ($salesCount بيع • $purCount شراء)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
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
        if (selectedSaleItems.isNotEmpty()) {
            var selectedItemId by remember(inv.id, selectedSaleItems) {
                mutableStateOf(selectedSaleItems.first().id)
            }
            val targetItem = selectedSaleItems.firstOrNull { it.id == selectedItemId } ?: selectedSaleItems.first()
            val alreadyReturned = remember(uiState.returns, inv.id, targetItem.productId) {
                uiState.returns
                    .filter { !it.isDeleted && it.returnType == "SALE_RETURN" && it.originalInvoiceId == inv.id && it.productId == targetItem.productId }
                    .sumOf { it.quantity }
            }
            val remainingReturnable = (targetItem.quantity - alreadyReturned).coerceAtLeast(0.0)
            var qtyText by remember(targetItem.id, remainingReturnable) {
                mutableStateOf(if (remainingReturnable >= 1.0) "1" else remainingReturnable.toString())
            }
            var reasonText by remember { mutableStateOf("") }
            val parsedQty = qtyText.toDoubleOrNull() ?: 0.0
            val qtyValid = parsedQty > 0.0 && parsedQty <= remainingReturnable + 0.0001

            AlertDialog(
                onDismissRequest = { returnTargetSale = null },
                title = { Text("مرتجع من فاتورة #${inv.invoiceNumber}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedSaleItems.size > 1) {
                            Text("اختر الصنف المراد إرجاعه:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(selectedSaleItems, key = { it.id }) { line ->
                                    FilterChip(
                                        selected = line.id == targetItem.id,
                                        onClick = { selectedItemId = line.id },
                                        label = { Text(line.productName) },
                                        modifier = Modifier.testTag("return_item_${line.productId}")
                                    )
                                }
                            }
                        }
                        Text(
                            "الصنف: ${targetItem.productName} • المباع: ${NumberFormatter.formatNumber(targetItem.quantity, 1, prefs.digitStyle)}" +
                                if (alreadyReturned > 0.0) " • المرتجع سابقاً: ${NumberFormatter.formatNumber(alreadyReturned, 1, prefs.digitStyle)}" else ""
                        )
                        Text(
                            "المتاح للإرجاع: ${NumberFormatter.formatNumber(remainingReturnable, 1, prefs.digitStyle)} ${targetItem.unitName} (تُخصم قيمته وربحه بالكامل)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("الكمية المرتجعة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = qtyText.isNotBlank() && !qtyValid,
                            modifier = Modifier.fillMaxWidth().testTag("return_qty_input")
                        )
                        OutlinedTextField(
                            value = reasonText,
                            onValueChange = { reasonText = it },
                            label = { Text("سبب الإرجاع") },
                            modifier = Modifier.fillMaxWidth().testTag("return_reason_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (qtyValid) {
                                onProcessReturn(true, inv.id, targetItem.productId, parsedQty, reasonText)
                                returnTargetSale = null
                            }
                        },
                        enabled = qtyValid,
                        modifier = Modifier.testTag("return_confirm_btn")
                    ) { Text("تثبيت المرتجع") }
                },
                dismissButton = { TextButton(onClick = { returnTargetSale = null }) { Text("إلغاء") } }
            )
        }
    }
}

@Composable
private fun InvoiceStatusCountChip(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    countTag: String,
    chipTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else accent.copy(alpha = 0.42f)
        ),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .widthIn(min = 72.dp)
            .heightIn(min = 48.dp)
            .testTag(chipTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Black,
                color = if (selected) Color.White else accent,
                maxLines = 1,
                modifier = Modifier.testTag(countTag)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                lineHeight = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (selected) Color.White.copy(alpha = 0.95f) else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
