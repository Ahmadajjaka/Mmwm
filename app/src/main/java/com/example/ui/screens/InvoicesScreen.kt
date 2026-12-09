package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.BackofficeUiState

private enum class InvoiceDateFilterMode {
    ALL,
    TODAY,
    WEEK,
    CUSTOM_FROM,
    CUSTOM_EXACT
}

private fun matchesInvoiceDate(
    timestamp: Long,
    mode: InvoiceDateFilterMode,
    selectedDateKey: String?,
    todayKey: String,
    weekKeys: Set<String>
): Boolean {
    val itemKey = NumberFormatter.todayDateKey(timestamp)
    return when (mode) {
        InvoiceDateFilterMode.ALL -> true
        InvoiceDateFilterMode.TODAY -> itemKey == todayKey
        InvoiceDateFilterMode.WEEK -> itemKey in weekKeys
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
    onShareSaleWhatsApp: ((SalesInvoiceEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val ext = LocalMamoColors.current
    val canCancel = session.role == UserRole.ADMIN || session.permissions.canCancelInvoice
    val canSeeProfit = session.role == UserRole.ADMIN || session.permissions.canViewProfits

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PAID, DEBT
    var dateFilterMode by remember { mutableStateOf(InvoiceDateFilterMode.ALL) }
    var selectedDateKey by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var inspectingSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var cancelConfirmSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var cancelPinTargetSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }
    var showNewPurchase by remember { mutableStateOf(false) }
    var returnTargetSale by remember { mutableStateOf<SalesInvoiceEntity?>(null) }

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

    Scaffold(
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("المبيعات") },
                    modifier = Modifier.testTag("invoices_tab_sales")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("المشتريات") },
                    modifier = Modifier.testTag("invoices_tab_purchases")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("المرتجعات") },
                    modifier = Modifier.testTag("invoices_tab_returns")
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            when (selectedTab) {
                                0 -> "ابحث باسم الزبون أو رقم الفاتورة أو البائع..."
                                1 -> "ابحث باسم المورّد أو رقم الفاتورة..."
                                else -> "ابحث باسم الزبون/المورّد أو الصنف..."
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("invoices_search_clear_btn")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoices_search_input")
                )

                // Quick party chips (customers on Sales tab, suppliers on Purchases tab)
                if (selectedTab == 0 && uiState.customers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

                // Date filters ("من تاريخ محدد" / "اليوم" / "آخر 7 أيام")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            modifier = Modifier.testTag("invoices_date_week_chip")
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
                            modifier = Modifier.testTag("invoices_date_filter_btn")
                        )
                    }
                }

                if (selectedDateKey != null &&
                    (dateFilterMode == InvoiceDateFilterMode.CUSTOM_FROM || dateFilterMode == InvoiceDateFilterMode.CUSTOM_EXACT)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

                if (selectedTab != 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("الكل") })
                        FilterChip(selected = statusFilter == "PAID", onClick = { statusFilter = "PAID" }, label = { Text("مدفوعة") })
                        FilterChip(selected = statusFilter == "DEBT", onClick = { statusFilter = "DEBT" }, label = { Text("غير مدفوعة/جزئي") })
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    val list = uiState.salesInvoices.filter { inv ->
                        val custPhone = inv.customerId?.let { customerById[it]?.phone }.orEmpty()
                        val effectiveStatus = cashLedger.invoiceStatuses[inv.id]?.effectivePaymentStatus ?: inv.paymentStatus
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
                        val matchDate = matchesInvoiceDate(
                            timestamp = inv.createdAt,
                            mode = dateFilterMode,
                            selectedDateKey = selectedDateKey,
                            todayKey = todayKey,
                            weekKeys = weekKeys
                        )
                        matchQ && matchSt && matchDate
                    }
                    val activeFiltered = list.filter { !it.isCancelled }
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

                    if (list.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = "لا توجد فواتير مبيع مطابقة",
                            subtitle = "جرّب تغيير اسم الزبون أو مسح فلتر التاريخ لعرض باقي الفواتير."
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("sales_filter_summary_bar")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = "عدد الفواتير: ${list.size} • الإجمالي: ${NumberFormatter.formatDualCurrencyExact(sumUsd, sumSyp, prefs.digitStyle)} • المحصل: ${NumberFormatter.formatCurrency(collectedUsd, CurrencyCode.USD, prefs.digitStyle)}",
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
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { inv ->
                                val st = cashLedger.invoiceStatuses[inv.id]
                                val effectiveStatus = st?.effectivePaymentStatus ?: inv.paymentStatus
                                val (lbl, bg, fg) = when {
                                    inv.isCancelled -> Triple("ملغاة", ext.lossContainer, ext.loss)
                                    effectiveStatus == "PAID" -> Triple("مدفوعة", ext.profitContainer, ext.profit)
                                    effectiveStatus == "PARTIAL" -> Triple("جزئية", ext.warningContainer, ext.warning)
                                    else -> Triple("دين", ext.lossContainer, ext.loss)
                                }
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onLoadSaleItems(inv.id)
                                            inspectingSale = inv
                                        }
                                        .testTag("sale_invoice_${inv.invoiceNumber}"),
                                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("فاتورة #${inv.invoiceNumber} • ${inv.customerName}", fontWeight = FontWeight.Bold)
                                            StatusPill(lbl, bg, fg)
                                        }
                                        val netTotal = st?.netInvoiceTotalUsd ?: inv.totalUsd
                                        val returnedDelta = (inv.totalUsd - netTotal).coerceAtLeast(0.0)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "${inv.userName} • ${NumberFormatter.formatDateTime(inv.createdAt, prefs.digitStyle)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    NumberFormatter.formatDualCurrency(netTotal, inv.exchangeRateAtCreation, prefs.digitStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (returnedDelta > 0.005) {
                                                    Text(
                                                        "خصم مرتجع: -${NumberFormatter.formatCurrency(returnedDelta, CurrencyCode.USD, prefs.digitStyle)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ext.warning
                                                    )
                                                }
                                            }
                                        }
                                        if (canSeeProfit && !inv.isCancelled) {
                                            val realized = st?.realizedProfitUsd ?: inv.totalProfitUsd
                                            val expected = st?.expectedProfitUsd ?: 0.0
                                            val realizedSyp = realized * inv.exchangeRateAtCreation
                                            Text(
                                                "ربح محقق: ${NumberFormatter.formatDualCurrencyExact(realized, realizedSyp, prefs.digitStyle)}" +
                                                    if (expected > 0.01) " • متوقع من الدين: ${NumberFormatter.formatCurrency(expected, CurrencyCode.USD, prefs.digitStyle)}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.profit
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val list = uiState.purchaseInvoices.filter { inv ->
                        val supPhone = inv.supplierId?.let { supplierById[it]?.phone }.orEmpty()
                        val matchQ = normalizedQuery.isBlank() ||
                            inv.invoiceNumber.toString().contains(normalizedQuery) ||
                            NumberFormatter.normalizeArabicForSearch(inv.supplierName).contains(normalizedQuery) ||
                            supPhone.contains(normalizedQuery)
                        val matchSt = when (statusFilter) {
                            "PAID" -> inv.paymentStatus == "PAID"
                            "DEBT" -> inv.paymentStatus != "PAID"
                            else -> true
                        }
                        val matchDate = matchesInvoiceDate(
                            timestamp = inv.createdAt,
                            mode = dateFilterMode,
                            selectedDateKey = selectedDateKey,
                            todayKey = todayKey,
                            weekKeys = weekKeys
                        )
                        matchQ && matchSt && matchDate
                    }
                    if (list.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = "لا توجد فواتير شراء مطابقة",
                            subtitle = "سجّل فواتير الشراء من الموردين أو عدّل معايير البحث والتاريخ.",
                            actionLabel = if (session.role == UserRole.ADMIN) "إنشاء فاتورة شراء" else null,
                            onAction = if (session.role == UserRole.ADMIN) { { showNewPurchase = true } } else null
                        )
                    } else {
                        val totalPurUsd = list.sumOf { it.totalUsd }
                        val totalPurSyp = list.sumOf { it.totalUsd * it.exchangeRateAtCreation }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("purchases_filter_summary_bar")
                        ) {
                            Text(
                                text = "فواتير الشراء: ${list.size} • الإجمالي: ${NumberFormatter.formatDualCurrencyExact(totalPurUsd, totalPurSyp, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { inv ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("purchase_invoice_${inv.invoiceNumber}"),
                                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("شراء #${inv.invoiceNumber} • ${inv.supplierName}", fontWeight = FontWeight.Bold)
                                            Text(
                                                NumberFormatter.formatDualCurrency(inv.totalUsd, inv.exchangeRateAtCreation, prefs.digitStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            "${NumberFormatter.formatDateTime(inv.createdAt, prefs.digitStyle)} • صرف اليوم: ${NumberFormatter.formatNumber(inv.exchangeRateAtCreation, 0, prefs.digitStyle)} ل.س",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD, prefs.digitStyle)} • المتبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        OutlinedButton(onClick = { onSharePurchasePdf(inv) }) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("مشاركة PDF")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val list = uiState.returns.filter { ret ->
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
                    if (list.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                            title = "لا توجد مرتجعات مطابقة",
                            subtitle = "يمكنك تسجيل مرتجع من تفاصيل أي فاتورة مبيع."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { ret ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                "${if (ret.returnType == "SALE_RETURN") "مرتجع مبيع" else "مرتجع شراء"} #${ret.returnNumber}",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                NumberFormatter.formatDateTime(ret.createdAt, prefs.digitStyle),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text("${ret.productName} • الكمية: ${ret.quantity} • الطرف: ${ret.partyName}")
                                        Text(
                                            "المبلغ: ${NumberFormatter.formatDualCurrency(ret.totalAmountUsd, ret.exchangeRateAtCreation, prefs.digitStyle)}",
                                            color = ext.warning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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
            onDismiss = { inspectingSale = null }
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
