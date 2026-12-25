package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.DebtEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.MoneyOutflowCategories
import com.example.core.ocr.OcrScanTarget
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.BackofficeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartiesAndDebtsScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onAddCustomer: (String, String?, String?, Double?) -> Unit,
    onAddSupplier: (String, String?, String?) -> Unit,
    onPayDebt: (String, Double, CurrencyCode, String?) -> Unit,
    onShareStatementPdf: (String, String, Boolean, Double) -> Unit,
    onUpdateDebtDueDate: (String, Long?) -> Unit = { _, _ -> },
    onDeleteSupplier: ((String, () -> Unit) -> Unit)? = null,
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null,
    onShareStatementWhatsApp: ((String, String, Boolean, Double, String?) -> Unit)? = null,
    onUpdateCustomerCreditLimit: ((String, Double?) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var partySearchQuery by remember { mutableStateOf("") }
    var debtFilter by remember { mutableIntStateOf(0) } // 0=all, 1=overdue, 2=receivable, 3=payable
    var showAddCustomer by remember { mutableStateOf(false) }
    var showAddSupplier by remember { mutableStateOf(false) }
    var supplierToDelete by remember { mutableStateOf<SupplierEntity?>(null) }
    var supplierPinTarget by remember { mutableStateOf<SupplierEntity?>(null) }
    var payingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var editingDueDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var editingLimitCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    val customerPhoneById = remember(uiState.customers) {
        uiState.customers.associate { it.id to it.phone }
    }
    val supplierPhoneById = remember(uiState.suppliers) {
        uiState.suppliers.associate { it.id to it.phone }
    }
    val filteredCustomers by remember(uiState.customers, partySearchQuery) {
        derivedStateOf {
            val q = NumberFormatter.normalizeArabicForSearch(partySearchQuery)
            if (q.isBlank()) uiState.customers
            else uiState.customers.filter {
                NumberFormatter.normalizeArabicForSearch(it.name).contains(q) ||
                    (it.phone?.contains(q, ignoreCase = true) == true)
            }
        }
    }
    val filteredSuppliers by remember(uiState.suppliers, partySearchQuery) {
        derivedStateOf {
            val q = NumberFormatter.normalizeArabicForSearch(partySearchQuery)
            if (q.isBlank()) uiState.suppliers
            else uiState.suppliers.filter {
                NumberFormatter.normalizeArabicForSearch(it.name).contains(q) ||
                    (it.phone?.contains(q, ignoreCase = true) == true)
            }
        }
    }
    val nowMillis = remember(uiState.debts) { System.currentTimeMillis() }
    val openDebtsAll by remember(uiState.debts) {
        derivedStateOf { uiState.debts.filter { it.status != "SETTLED" } }
    }
    val overdueDebtsCount by remember(openDebtsAll, nowMillis) {
        derivedStateOf { openDebtsAll.count { it.dueDateAt != null && it.dueDateAt < nowMillis } }
    }
    val filteredDebts by remember(openDebtsAll, debtFilter, partySearchQuery, nowMillis) {
        derivedStateOf {
            val q = NumberFormatter.normalizeArabicForSearch(partySearchQuery)
            openDebtsAll.filter { debt ->
                val matchesTabFilter = when (debtFilter) {
                    1 -> debt.dueDateAt != null && debt.dueDateAt < nowMillis
                    2 -> debt.partyType == "CUSTOMER"
                    3 -> debt.partyType != "CUSTOMER"
                    else -> true
                }
                val matchesQuery = q.isBlank() || NumberFormatter.normalizeArabicForSearch(debt.partyName).contains(q)
                matchesTabFilter && matchesQuery
            }.sortedWith(
                compareByDescending<DebtEntity> { it.dueDateAt != null && it.dueDateAt < nowMillis }
                    .thenBy { it.dueDateAt ?: Long.MAX_VALUE }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الزبائن والموردون والديون") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        },
        floatingActionButton = {
            if (tab == 0 || tab == 1) {
                FloatingActionButton(
                    onClick = { if (tab == 0) showAddCustomer = true else showAddSupplier = true },
                    containerColor = MaterialTheme.colorScheme.secondary
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الزبائن (${uiState.customers.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("الموردون (${uiState.suppliers.size})") })
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = {
                        Text(if (overdueDebtsCount > 0) "الديون ($overdueDebtsCount متأخر)" else "الديون (${openDebtsAll.size})")
                    }
                )
            }

            OutlinedTextField(
                value = partySearchQuery,
                onValueChange = { partySearchQuery = it },
                placeholder = {
                    Text(
                        when (tab) {
                            0 -> "بحث عن زبون بالاسم أو الهاتف..."
                            1 -> "بحث عن مورد بالاسم أو الهاتف..."
                            else -> "بحث عن اسم صاحب الدين..."
                        }
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                trailingIcon = {
                    if (partySearchQuery.isNotEmpty()) {
                        IconButton(onClick = { partySearchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("parties_search_input")
            )

            when (tab) {
                0 -> {
                    if (filteredCustomers.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.People,
                            title = if (uiState.customers.isEmpty()) "لا يوجد زبائن مسجلون" else "لا توجد نتائج مطابقة للبحث",
                            subtitle = if (uiState.customers.isEmpty()) "أضف الزبائن لمتابعة مشترياتهم وديونهم وكشوف حسابهم." else "جرّب البحث باسم أو رقم هاتف آخر.",
                            actionLabel = if (uiState.customers.isEmpty()) "إضافة زبون" else null,
                            onAction = if (uiState.customers.isEmpty()) ({ showAddCustomer = true }) else null
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filteredCustomers, key = { it.id }) { cust ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cust.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                cust.phone?.let { Text("هاتف: $it", style = MaterialTheme.typography.bodySmall) }
                                                Text(
                                                    "الرصيد: ${NumberFormatter.formatDualCurrency(cust.currentBalanceUsd, uiState.currentExchangeRate, prefs.digitStyle)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (cust.currentBalanceUsd > 0) ext.profit else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (onUpdateCustomerCreditLimit != null) {
                                                    IconButton(
                                                        onClick = { editingLimitCustomer = cust },
                                                        modifier = Modifier.size(48.dp).testTag("customer_edit_limit_btn_${cust.id}")
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.Edit,
                                                            contentDescription = "تعديل سقف الدين",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                                if (onShareStatementWhatsApp != null) {
                                                    IconButton(
                                                        onClick = {
                                                            onShareStatementWhatsApp(cust.id, cust.name, true, cust.currentBalanceUsd, cust.phone)
                                                        },
                                                        modifier = Modifier.size(48.dp).testTag("customer_whatsapp_btn_${cust.id}")
                                                    ) {
                                                        Icon(
                                                            Icons.AutoMirrored.Filled.Send,
                                                            contentDescription = "إرسال كشف حساب عبر واتساب",
                                                            tint = Color(0xFF16A34A)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        onShareStatementPdf(cust.id, cust.name, true, cust.currentBalanceUsd)
                                                    },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Filled.Share, contentDescription = "مشاركة كشف حساب")
                                                }
                                            }
                                        }
                                        if (cust.creditLimitUsd != null && cust.creditLimitUsd > 0.0) {
                                            CustomerCreditProgressBar(customer = cust, prefs = prefs)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (filteredSuppliers.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Filled.People,
                            title = if (uiState.suppliers.isEmpty()) "لا يوجد موردون مسجلون" else "لا توجد نتائج مطابقة للبحث",
                            subtitle = if (uiState.suppliers.isEmpty()) "أضف الموردين لمتابعة فواتير الشراء والدفعات المستحقة لهم." else "جرّب البحث باسم أو رقم هاتف آخر.",
                            actionLabel = if (uiState.suppliers.isEmpty()) "إضافة مورّد" else null,
                            onAction = if (uiState.suppliers.isEmpty()) ({ showAddSupplier = true }) else null
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filteredSuppliers, key = { it.id }) { sup ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sup.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            sup.phone?.let { Text("هاتف: $it", style = MaterialTheme.typography.bodySmall) }
                                            Text(
                                                "مستحق للمورد: ${NumberFormatter.formatDualCurrency(sup.currentBalanceUsd, uiState.currentExchangeRate, prefs.digitStyle)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (sup.currentBalanceUsd > 0) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (onShareStatementWhatsApp != null) {
                                                IconButton(
                                                    onClick = {
                                                        onShareStatementWhatsApp(sup.id, sup.name, false, sup.currentBalanceUsd, sup.phone)
                                                    },
                                                    modifier = Modifier.size(48.dp).testTag("supplier_whatsapp_btn_${sup.id}")
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = "إرسال كشف حساب عبر واتساب",
                                                        tint = Color(0xFF16A34A)
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    onShareStatementPdf(sup.id, sup.name, false, sup.currentBalanceUsd)
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Share, contentDescription = "مشاركة كشف حساب")
                                            }
                                            if (onDeleteSupplier != null) {
                                                IconButton(
                                                    onClick = { supplierToDelete = sup },
                                                    modifier = Modifier.size(48.dp).testTag("supplier_delete_btn_${sup.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "حذف المورّد",
                                                        tint = ext.loss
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
                2 -> {
                    val totalReceivableUsd = remember(openDebtsAll) {
                        openDebtsAll.filter { it.partyType == "CUSTOMER" }.sumOf { it.remainingAmountUsd }
                    }
                    val totalPayableUsd = remember(openDebtsAll) {
                        openDebtsAll.filter { it.partyType != "CUSTOMER" }.sumOf { it.remainingAmountUsd }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (openDebtsAll.isNotEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("لي عند الزبائن", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            NumberFormatter.formatCurrency(totalReceivableUsd, CurrencyCode.USD, prefs.digitStyle),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ext.profit
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("متأخر", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            "$overdueDebtsCount",
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (overdueDebtsCount > 0) ext.loss else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("عليّ للموردين", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            NumberFormatter.formatCurrency(totalPayableUsd, CurrencyCode.USD, prefs.digitStyle),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ext.loss
                                        )
                                    }
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = debtFilter == 0,
                                        onClick = { debtFilter = 0 },
                                        label = { Text("الكل (${openDebtsAll.size})") },
                                        modifier = Modifier.testTag("debts_filter_all")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = debtFilter == 1,
                                        onClick = { debtFilter = 1 },
                                        label = { Text("المتأخرة فقط ($overdueDebtsCount)") },
                                        modifier = Modifier.testTag("debts_filter_overdue")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = debtFilter == 2,
                                        onClick = { debtFilter = 2 },
                                        label = { Text("ديون لي") },
                                        modifier = Modifier.testTag("debts_filter_receivable")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = debtFilter == 3,
                                        onClick = { debtFilter = 3 },
                                        label = { Text("ديون عليّ") },
                                        modifier = Modifier.testTag("debts_filter_payable")
                                    )
                                }
                            }
                        }

                        if (filteredDebts.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Filled.Payments,
                                title = if (openDebtsAll.isEmpty()) "لا توجد ديون مفتوحة" else "لا توجد ديون ضمن هذا الفلتر",
                                subtitle = if (openDebtsAll.isEmpty()) {
                                    "ستظهر ديون الزبائن (لي) وديون الموردين (علي) هنا مع إمكانية السداد الجزئي."
                                } else {
                                    "جرّب تغيير الفلتر أو مسح كلمة البحث."
                                }
                            )
                        } else {
                            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(filteredDebts, key = { it.id }) { debt ->
                                    val isReceivable = debt.partyType == "CUSTOMER"
                                    val dueMillis = debt.dueDateAt
                                    val isOverdue = dueMillis != null && dueMillis < nowMillis
                                    val partyPhone = if (isReceivable) customerPhoneById[debt.partyId] else supplierPhoneById[debt.partyId]
                                    val dueText = when {
                                        dueMillis == null -> "بدون موعد استحقاق محدد"
                                        isOverdue -> "متأخر — استحق في ${NumberFormatter.todayDateKey(dueMillis)}"
                                        else -> "يستحق في: ${NumberFormatter.todayDateKey(dueMillis)}"
                                    }
                                    Card(
                                        modifier = Modifier.fillMaxWidth().testTag("debt_card_${debt.id}"),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isOverdue) ext.lossContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(debt.partyName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    if (isOverdue) {
                                                        StatusPill(
                                                            label = "متأخر",
                                                            containerColor = ext.loss,
                                                            contentColor = Color.White
                                                        )
                                                    }
                                                    StatusPill(
                                                        label = if (isReceivable) "دين لي" else "دين عليّ",
                                                        containerColor = if (isReceivable) ext.profitContainer else ext.lossContainer,
                                                        contentColor = if (isReceivable) ext.profit else ext.loss
                                                    )
                                                }
                                            }
                                            Text(
                                                "المتبقي: ${NumberFormatter.formatDualCurrency(debt.remainingAmountUsd, uiState.currentExchangeRate, prefs.digitStyle)}",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                dueText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isOverdue) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Button(
                                                    onClick = { payingDebt = debt },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                                    modifier = Modifier.weight(1f).height(48.dp)
                                                ) {
                                                    Text("سداد", fontWeight = FontWeight.Bold, maxLines = 1)
                                                }
                                                OutlinedButton(
                                                    onClick = { editingDueDebt = debt },
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Icon(Icons.Filled.DateRange, contentDescription = "موعد الاستحقاق", modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(if (dueMillis == null) "موعد" else "تعديل", maxLines = 1)
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val msg = buildDebtReminderMessage(
                                                            debt = debt,
                                                            exchangeRate = uiState.currentExchangeRate,
                                                            prefs = prefs,
                                                            isOverdue = isOverdue
                                                        )
                                                        shareDebtReminderText(context, msg, partyPhone)
                                                    },
                                                    modifier = Modifier.size(48.dp).testTag("debt_remind_btn_${debt.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.NotificationsActive,
                                                        contentDescription = "إرسال تذكير بالدين",
                                                        tint = if (isOverdue) ext.loss else Color(0xFF16A34A)
                                                    )
                                                }
                                                if (onShareStatementWhatsApp != null) {
                                                    IconButton(
                                                        onClick = {
                                                            onShareStatementWhatsApp(
                                                                debt.partyId,
                                                                debt.partyName,
                                                                isReceivable,
                                                                debt.remainingAmountUsd,
                                                                partyPhone
                                                            )
                                                        },
                                                        modifier = Modifier.size(48.dp).testTag("debt_statement_whatsapp_btn_${debt.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                                            contentDescription = "إرسال كشف الحساب عبر واتساب",
                                                            tint = Color(0xFF16A34A)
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
                }
            }
        }
    }

    if (showAddCustomer) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        var limit by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomer = false },
            title = { Text("إضافة زبون") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") })
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("العنوان") })
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it },
                        label = { Text("سقف الدين بالدولار (اختياري)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddCustomer(name, phone, addr, limit.toDoubleOrNull())
                        showAddCustomer = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddCustomer = false }) { Text("إلغاء") } }
        )
    }

    if (showAddSupplier) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSupplier = false },
            title = { Text("إضافة مورّد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") })
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("العنوان") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddSupplier(name, phone, addr)
                        showAddSupplier = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddSupplier = false }) { Text("إلغاء") } }
        )
    }

    supplierToDelete?.let { sup ->
        AlertDialog(
            onDismissRequest = { supplierToDelete = null },
            title = { Text("تأكيد حذف المورّد") },
            text = {
                Text(
                    "هل تريد حذف/أرشفة المورّد «${sup.name}» من القائمة؟ ستبقى فواتيره السابقة محفوظة في السجل، وسيُمنع الحذف إذا كان عليه دين مفتوح."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        supplierToDelete = null
                        if (onVerifyAdminPin != null) {
                            supplierPinTarget = sup
                        } else {
                            onDeleteSupplier?.invoke(sup.id) {}
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("parties_confirm_delete_supplier_btn")
                ) { Text("حذف المورّد") }
            },
            dismissButton = { TextButton(onClick = { supplierToDelete = null }) { Text("إلغاء") } }
        )
    }

    supplierPinTarget?.let { sup ->
        if (onVerifyAdminPin != null) {
            com.example.ui.components.AdminPinVerificationDialog(
                title = "رمز المدير لحذف المورّد",
                actionDescription = "أرشفة أو حذف المورّد (${sup.name}) يتطلب رمز PIN المدير.",
                onVerifyPin = { pin -> onVerifyAdminPin(pin, "حذف المورّد: ${sup.name}") },
                onVerified = {
                    supplierPinTarget = null
                    onDeleteSupplier?.invoke(sup.id) {}
                },
                onDismiss = { supplierPinTarget = null }
            )
        }
    }

    payingDebt?.let { debt ->
        var amount by remember { mutableStateOf(debt.remainingAmountUsd.toString()) }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payingDebt = null },
            title = { Text("سداد دين: ${debt.partyName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ (${curr.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onPayDebt(debt.id, it, curr, note)
                        payingDebt = null
                    }
                }) { Text("تثبيت الدفعة") }
            },
            dismissButton = { TextButton(onClick = { payingDebt = null }) { Text("إلغاء") } }
        )
    }

    editingDueDebt?.let { debt ->
        val dayMs = 24L * 60L * 60L * 1000L
        AlertDialog(
            onDismissRequest = { editingDueDebt = null },
            title = { Text("تحديد موعد استحقاق: ${debt.partyName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "اختر مهلة التذكير ليقوم التطبيق بإشعارك تلقائياً عند قرب أو حلول موعد السداد:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    listOf(
                        "بعد 3 أيام" to 3L,
                        "بعد أسبوع (7 أيام)" to 7L,
                        "بعد أسبوعين (14 يوماً)" to 14L,
                        "بعد شهر (30 يوماً)" to 30L
                    ).forEach { (label, days) ->
                        OutlinedButton(
                            onClick = {
                                onUpdateDebtDueDate(debt.id, System.currentTimeMillis() + days * dayMs)
                                editingDueDebt = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                    if (debt.dueDateAt != null) {
                        TextButton(
                            onClick = {
                                onUpdateDebtDueDate(debt.id, null)
                                editingDueDebt = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("إزالة موعد الاستحقاق", color = ext.loss)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingDueDebt = null }) { Text("إغلاق") }
            }
        )
    }

    editingLimitCustomer?.let { cust ->
        var limitText by remember(cust.id) { mutableStateOf(cust.creditLimitUsd?.takeIf { it > 0.0 }?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingLimitCustomer = null },
            modifier = Modifier.testTag("customer_edit_limit_dialog"),
            title = { Text("سقف الدين: ${cust.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "الرصيد الحالي: ${NumberFormatter.formatCurrency(cust.currentBalanceUsd, CurrencyCode.USD, prefs.digitStyle)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("سقف الدين بالدولار (اتركه فارغاً لإلغاء السقف)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("customer_edit_limit_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = limitText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it > 0.0 }
                        onUpdateCustomerCreditLimit?.invoke(cust.id, parsed)
                        editingLimitCustomer = null
                    },
                    modifier = Modifier.testTag("customer_edit_limit_save_btn")
                ) { Text("حفظ السقف") }
            },
            dismissButton = {
                TextButton(onClick = { editingLimitCustomer = null }) { Text("إلغاء") }
            }
        )
    }
}

internal fun buildDebtReminderMessage(
    debt: DebtEntity,
    exchangeRate: Double,
    prefs: AppPreferences,
    isOverdue: Boolean
): String {
    val storeName = prefs.storeName.ifBlank { "خردوات المامو" }
    val amountText = NumberFormatter.formatDualCurrency(
        debt.remainingAmountUsd,
        exchangeRate,
        prefs.digitStyle
    )
    val dueLine = debt.dueDateAt?.let { due ->
        val dateText = NumberFormatter.todayDateKey(due)
        if (isOverdue) "\nملاحظة: تجاوز المبلغ موعد الاستحقاق ($dateText)."
        else "\nموعد الاستحقاق: $dateText."
    }.orEmpty()
    return if (debt.partyType == "CUSTOMER") {
        buildString {
            append("السلام عليكم ورحمة الله، الأخ/الأخت ${debt.partyName} المحترم،\n")
            append("تذكير لطيف من متجر $storeName بخصوص الرصيد المتبقي في ذمتكم:\n")
            append("المبلغ المستحق: $amountText")
            append(dueLine)
            append("\nشاكرين لكم حسن تعاونكم وثقتكم الدائمة.")
            if (prefs.storePhone.isNotBlank()) append("\nللتواصل: ${prefs.storePhone}")
        }
    } else {
        buildString {
            append("السلام عليكم، السادة ${debt.partyName} المحترمين،\n")
            append("تحديث من متجر $storeName بخصوص الدفعة المستحقة لكم:\n")
            append("المبلغ المتبقي: $amountText")
            append(dueLine)
            if (prefs.storePhone.isNotBlank()) append("\nللتنسيق: ${prefs.storePhone}")
        }
    }
}

private fun shareDebtReminderText(
    context: Context,
    message: String,
    phone: String?
) {
    val cleanDigits = phone?.filter { it.isDigit() }.orEmpty()
    if (cleanDigits.length >= 7) {
        val waUri = android.net.Uri.parse(
            "https://wa.me/$cleanDigits?text=${android.net.Uri.encode(message)}"
        )
        val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedWa = runCatching { context.startActivity(waIntent) }.isSuccess
        if (launchedWa) return
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(sendIntent, "إرسال تذكير بالدين").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

