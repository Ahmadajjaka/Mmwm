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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.minimumInteractiveComponentSize
import java.util.Calendar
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
fun CashLedgerAndExpensesScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onAddExpense: (String, Double, CurrencyCode, Boolean, String?, String?, String, String?) -> Unit,
    onAddWithdrawal: (Double, CurrencyCode, String?) -> Unit,
    onAddCapital: (String, Double, CurrencyCode, String?) -> Unit,
    onOpenDailyClosing: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    var tab by remember { mutableIntStateOf(0) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showWithdrawalDialog by remember { mutableStateOf(false) }
    var showCapitalDialog by remember { mutableStateOf(false) }
    var expenseSearchQuery by remember { mutableStateOf("") }
    var selectedExpenseCategory by remember { mutableStateOf<String?>(null) }
    var expenseCurrentMonthOnly by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الحسابات والمصاريف والصندوق") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    if (onOpenDailyClosing != null) {
                        IconButton(
                            onClick = onOpenDailyClosing,
                            modifier = Modifier.size(48.dp).testTag("cash_ledger_daily_closing_btn")
                        ) {
                            Icon(Icons.Filled.Assessment, contentDescription = "ملخص إقفال الصندوق اليومي")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الصندوق والميزانية") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("المصاريف") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("السحوبات ورأس المال") })
            }

            when (tab) {
                0 -> {
                    val receivables = uiState.customers.sumOf { it.currentBalanceUsd }
                    val payables = uiState.suppliers.sumOf { it.currentBalanceUsd }
                    val inventoryValueUsd = if (uiState.products.isEmpty()) {
                        uiState.inventoryCostValueUsd
                    } else {
                        uiState.products.sumOf { p ->
                            val c = com.example.domain.engine.CurrencyConverter.toUsd(
                                p.purchasePrice,
                                CurrencyCode.fromCode(p.purchaseCurrency),
                                uiState.currentExchangeRate
                            )
                            c * p.quantity
                        }
                    }
                    val totalCapital = uiState.capitalEntries.sumOf {
                        if (it.entryType == "REDUCTION") -it.amountUsd else it.amountUsd
                    }

                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("الميزانية المبسطة (ما لي وما علي)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("قيمة المخزون بالتكلفة: ${NumberFormatter.formatDualCurrency(inventoryValueUsd, uiState.currentExchangeRate, prefs.digitStyle)}")
                                    Text("لي عند الزبائن: ${NumberFormatter.formatCurrency(receivables, CurrencyCode.USD, prefs.digitStyle)}", color = ext.profit)
                                    Text("عليّ للموردين: ${NumberFormatter.formatCurrency(payables, CurrencyCode.USD, prefs.digitStyle)}", color = ext.loss)
                                    Text("رأس المال المسجل: ${NumberFormatter.formatCurrency(totalCapital, CurrencyCode.USD, prefs.digitStyle)}")
                                    HorizontalDivider()
                                    Text(
                                        "الصافي التقديري: ${NumberFormatter.formatCurrency(inventoryValueUsd + receivables - payables, CurrencyCode.USD, prefs.digitStyle)}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val monthStartMs = remember {
                        Calendar.getInstance().apply {
                            set(Calendar.DAY_OF_MONTH, 1)
                            set(Calendar.HOUR_OF_DAY, 0)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }
                    val currentMonthExpenses by remember(uiState.expenses, monthStartMs) {
                        derivedStateOf { uiState.expenses.filter { it.expenseDateAt >= monthStartMs } }
                    }
                    val monthTotalUsd = remember(currentMonthExpenses) {
                        currentMonthExpenses.sumOf { it.amountUsd }
                    }
                    val topCategoryEntry = remember(currentMonthExpenses) {
                        currentMonthExpenses
                            .groupBy { it.category }
                            .mapValues { (_, list) -> list.sumOf { it.amountUsd } }
                            .maxByOrNull { it.value }
                    }
                    val availableCategories = remember(uiState.expenses) {
                        (uiState.expenses.map { it.category } + MoneyOutflowCategories.ALL)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                    }
                    val filteredExpenses by remember(
                        uiState.expenses,
                        expenseSearchQuery,
                        selectedExpenseCategory,
                        expenseCurrentMonthOnly,
                        monthStartMs
                    ) {
                        derivedStateOf {
                            val q = expenseSearchQuery.trim()
                            uiState.expenses.filter { exp ->
                                val matchesMonth = !expenseCurrentMonthOnly || exp.expenseDateAt >= monthStartMs
                                val matchesCategory = selectedExpenseCategory == null || exp.category == selectedExpenseCategory
                                val matchesQuery = q.isEmpty() ||
                                    exp.category.contains(q, ignoreCase = true) ||
                                    exp.note.orEmpty().contains(q, ignoreCase = true) ||
                                    exp.recordedByName.orEmpty().contains(q, ignoreCase = true)
                                matchesMonth && matchesCategory && matchesQuery
                            }
                        }
                    }
                    val filteredTotalUsd = remember(filteredExpenses) {
                        filteredExpenses.sumOf { it.amountUsd }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Button(
                                onClick = { showExpenseDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("add_expense_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("تسجيل مصروف / خسارة")
                            }
                        }
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("expenses_monthly_summary_card"),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "ملخص مصروفات هذا الشهر",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            NumberFormatter.formatCurrency(monthTotalUsd, CurrencyCode.USD, prefs.digitStyle),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.loss
                                        )
                                        Text(
                                            "${currentMonthExpenses.size} عملية",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (topCategoryEntry != null) {
                                        Text(
                                            "الأعلى صرفاً: ${topCategoryEntry.key} (${NumberFormatter.formatCurrency(topCategoryEntry.value, CurrencyCode.USD, prefs.digitStyle)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            "لا توجد مصروفات مسجلة لهذا الشهر بعد.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = expenseSearchQuery,
                                onValueChange = { expenseSearchQuery = it },
                                modifier = Modifier.fillMaxWidth().testTag("expense_search_input"),
                                placeholder = { Text("بحث في التصنيف أو الملاحظة أو الموظف...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (expenseSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { expenseSearchQuery = "" },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    FilterChip(
                                        selected = expenseCurrentMonthOnly,
                                        onClick = { expenseCurrentMonthOnly = !expenseCurrentMonthOnly },
                                        label = { Text("هذا الشهر فقط") },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("expense_cat_chip_current_month")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = selectedExpenseCategory == null,
                                        onClick = { selectedExpenseCategory = null },
                                        label = { Text("الكل") },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("expense_cat_chip_all")
                                    )
                                }
                                items(availableCategories, key = { it }) { cat ->
                                    FilterChip(
                                        selected = selectedExpenseCategory == cat,
                                        onClick = {
                                            selectedExpenseCategory = if (selectedExpenseCategory == cat) null else cat
                                        },
                                        label = { Text(cat, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("expense_cat_chip_$cat")
                                    )
                                }
                            }
                        }
                        if (filteredExpenses.isNotEmpty() &&
                            (expenseSearchQuery.isNotBlank() || selectedExpenseCategory != null || expenseCurrentMonthOnly)
                        ) {
                            item {
                                Text(
                                    "النتائج: ${filteredExpenses.size} • الإجمالي: ${NumberFormatter.formatCurrency(filteredTotalUsd, CurrencyCode.USD, prefs.digitStyle)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (filteredExpenses.isEmpty()) {
                            item {
                                EmptyStateView(
                                    icon = Icons.Filled.Search,
                                    title = "لا توجد مصروفات مطابقة",
                                    subtitle = "جرّب تغيير البحث أو إزالة الفلاتر لعرض جميع السجلات."
                                )
                            }
                        } else {
                            items(filteredExpenses, key = { it.id }) { exp ->
                                Card(modifier = Modifier.fillMaxWidth().testTag("expense_row_${exp.id}")) {
                                    Row(
                                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exp.category, fontWeight = FontWeight.Bold)
                                            exp.note?.takeIf { it.isNotBlank() }?.let {
                                                Text(it, style = MaterialTheme.typography.bodySmall)
                                            }
                                            val meta = buildString {
                                                append(NumberFormatter.formatDateTime(exp.expenseDateAt, prefs.digitStyle))
                                                if (!exp.recordedByName.isNullOrBlank()) {
                                                    append(" • ")
                                                    append(exp.recordedByName)
                                                }
                                            }
                                            Text(
                                                meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            NumberFormatter.formatCurrency(exp.amountUsd, CurrencyCode.USD, prefs.digitStyle),
                                            color = ext.loss,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { showWithdrawalDialog = true }, modifier = Modifier.weight(1f)) {
                                    Text("سحب شخصي للمالك")
                                }
                                OutlinedButton(onClick = { showCapitalDialog = true }, modifier = Modifier.weight(1f)) {
                                    Text("حركة رأس مال")
                                }
                            }
                        }
                        item {
                            Text("سحوبات صاحب المتجر (تظهر منفصلة عن المصاريف التشغيلية)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(uiState.withdrawals, key = { it.id }) { w ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(w.note ?: "سحب شخصي", fontWeight = FontWeight.Bold)
                                        Text(NumberFormatter.formatDateTime(w.withdrawalDateAt, prefs.digitStyle), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(NumberFormatter.formatCurrency(w.amountUsd, CurrencyCode.USD, prefs.digitStyle), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExpenseDialog) {
        QuickExpenseDialog(
            onAddExpense = onAddExpense,
            onAddWithdrawal = onAddWithdrawal,
            onDismiss = { showExpenseDialog = false }
        )
    }

    if (showWithdrawalDialog) {
        var amount by remember { mutableStateOf("") }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWithdrawalDialog = false },
            title = { Text("تسجيل سحب شخصي لصاحب المتجر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onAddWithdrawal(it, curr, note)
                        showWithdrawalDialog = false
                    }
                }) { Text("تسجيل") }
            },
            dismissButton = { TextButton(onClick = { showWithdrawalDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showCapitalDialog) {
        var amount by remember { mutableStateOf("") }
        var curr by remember { mutableStateOf(CurrencyCode.USD) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCapitalDialog = false },
            title = { Text("إضافة رأس مال") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("المبلغ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("بيان") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    amount.toDoubleOrNull()?.let {
                        onAddCapital("ADDITION", it, curr, note)
                        showCapitalDialog = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showCapitalDialog = false }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickExpenseDialog(
    onAddExpense: (String, Double, CurrencyCode, Boolean, String?, String?, String, String?) -> Unit,
    onAddWithdrawal: (Double, CurrencyCode, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val cats = MoneyOutflowCategories.ALL
    var selectedCat by remember { mutableStateOf(cats[1]) }
    var amount by remember { mutableStateOf("") }
    var curr by remember { mutableStateOf(CurrencyCode.USD) }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var isLoss by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var attachmentName by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<String?>(null) }
    var ocrTarget by remember { mutableStateOf<OcrScanTarget?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            receiptUri = uri.toString()
            if (attachmentName.isBlank()) attachmentName = "صورة إيصال مرفقة"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("quick_expense_dialog"),
        title = { Text("تسجيل مصروف / صرف نقدي") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { ocrTarget = OcrScanTarget.EXPENSE },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("مسح وصل المصروف بالكاميرا (OCR محلي)")
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    cats.forEach { c ->
                        FilterChip(
                            selected = selectedCat == c,
                            onClick = {
                                selectedCat = c
                                isLoss = c.contains("خسار")
                            },
                            label = { Text(c) }
                        )
                    }
                }
                CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paymentMethod == "CASH",
                        onClick = { paymentMethod = "CASH" },
                        label = { Text("نقداً من الصندوق") }
                    )
                    FilterChip(
                        selected = paymentMethod == "BANK",
                        onClick = { paymentMethod = "BANK" },
                        label = { Text("حوالة / بنك") }
                    )
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("المبلغ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("quick_expense_amount_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("بيان / ملاحظة") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = attachmentName,
                    onValueChange = { attachmentName = it },
                    label = { Text("مرجع / اسم المرفق (اختياري)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (selectedCat != "سحب شخصي للمالك") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تصنيف كخسارة تشغيلية")
                        Switch(checked = isLoss, onCheckedChange = { isLoss = it })
                    }
                } else {
                    Text(
                        "ملاحظة: سيتم تسجيل السحب الشخصي في بند مستقل لا يؤثر على صافي أرباح المتجر.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (receiptUri == null) "إرفاق صورة إيصال (اختياري)" else "تم إرفاق الإيصال ✓")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    amount.toDoubleOrNull()?.let { amt ->
                        if (selectedCat == "سحب شخصي للمالك") {
                            onAddWithdrawal(amt, curr, note.ifBlank { null })
                        } else {
                            onAddExpense(selectedCat, amt, curr, isLoss, receiptUri, note, paymentMethod, attachmentName.ifBlank { null })
                        }
                        onDismiss()
                    }
                },
                modifier = Modifier.height(48.dp).testTag("quick_expense_save_btn")
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("إلغاء") }
        }
    )

    ocrTarget?.let { activeTarget ->
        OfflineOcrScannerDialog(
            target = activeTarget,
            onApplyResult = { parsed, sourceUri ->
                if (activeTarget == OcrScanTarget.EXPENSE) {
                    parsed.suggestedExpenseAmount?.let { amount = it.toString() }
                    parsed.suggestedCurrency?.let { curr = it }
                    if (attachmentName.isBlank() && parsed.suggestedTitle != null) {
                        attachmentName = parsed.suggestedTitle
                    }
                }
                val noteText = parsed.suggestedNotes.ifBlank { parsed.normalizedText }
                if (noteText.isNotBlank()) {
                    note = if (note.isBlank()) noteText else "$note | $noteText"
                }
                if (sourceUri != null && receiptUri == null) {
                    receiptUri = sourceUri.toString()
                }
                ocrTarget = null
            },
            onDismiss = { ocrTarget = null }
        )
    }
}

