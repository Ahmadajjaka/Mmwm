package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.security.UnusualActivityDetector
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.UserRole
import com.example.ui.components.AdminPinVerificationDialog
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.theme.LocalMamoColors
import com.example.ui.viewmodel.BackofficeUiState
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashClosingScreen(
    uiState: BackofficeUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    isSubmitting: Boolean = false,
    onBack: () -> Unit,
    onSubmitClosing: (actualUsd: Double, actualSyp: Double, note: String?) -> Unit,
    onVerifyAdminPin: (suspend (String, String) -> Boolean)? = null
) {
    BackHandler(onBack = onBack)
    val ext = LocalMamoColors.current
    val rate = uiState.currentExchangeRate.coerceAtLeast(1.0)
    val usdSym = prefs.usdCurrencySymbol
    val localSym = prefs.localCurrencySymbol

    val todayKey = remember { NumberFormatter.todayDateKey() }
    val todayClosing = remember(uiState.cashClosings, todayKey) {
        uiState.cashClosings.firstOrNull { !it.isDeleted && it.dateKey == todayKey }
    }

    val openingCashUsd = remember(uiState.cashClosings, todayKey) {
        uiState.cashClosings
            .filter { !it.isDeleted && it.dateKey < todayKey }
            .maxByOrNull { it.createdAt }
            ?.actualCountedUsd
            ?: 0.0
    }
    val cashSalesUsd = remember(uiState.salesInvoices, todayKey) {
        uiState.salesInvoices
            .filter { !it.isCancelled && !it.isDeleted && NumberFormatter.todayDateKey(it.createdAt) == todayKey }
            .sumOf { it.paidUsd }
    }
    val debtCollectionsUsd = remember(uiState.payments, todayKey) {
        uiState.payments
            .filter {
                !it.isDeleted &&
                    it.direction == "IN" &&
                    !it.note.orEmpty().startsWith("دفعة فاتورة مبيع") &&
                    NumberFormatter.todayDateKey(it.createdAt) == todayKey
            }
            .sumOf { it.amountUsd }
    }
    val cashPurchasesUsd = remember(uiState.purchaseInvoices, todayKey) {
        uiState.purchaseInvoices
            .filter { !it.isCancelled && !it.isDeleted && NumberFormatter.todayDateKey(it.createdAt) == todayKey }
            .sumOf { it.paidUsd }
    }
    val supplierPaymentsUsd = remember(uiState.payments, todayKey) {
        uiState.payments
            .filter { !it.isDeleted && it.direction == "OUT" && NumberFormatter.todayDateKey(it.createdAt) == todayKey }
            .sumOf { it.amountUsd }
    }
    val expensesUsd = remember(uiState.expenses, todayKey) {
        uiState.expenses
            .filter { !it.isDeleted && NumberFormatter.todayDateKey(it.expenseDateAt) == todayKey }
            .sumOf { it.amountUsd }
    }
    val outflowsAndExpensesUsd = cashPurchasesUsd + supplierPaymentsUsd + expensesUsd
    val ownerWithdrawalsUsd = remember(uiState.withdrawals, todayKey) {
        uiState.withdrawals
            .filter { !it.isDeleted && NumberFormatter.todayDateKey(it.withdrawalDateAt) == todayKey }
            .sumOf { it.amountUsd }
    }
    val expectedCashUsd = openingCashUsd + cashSalesUsd + debtCollectionsUsd - outflowsAndExpensesUsd - ownerWithdrawalsUsd

    var usdInput by remember { mutableStateOf("") }
    var sypInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }

    val parsedUsd = usdInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedSyp = sypInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val sypInUsd = CurrencyConverter.toUsd(parsedSyp, CurrencyCode.SYP, rate)
    val totalCountedUsd = parsedUsd + sypInUsd
    val liveVarianceUsd = totalCountedUsd - expectedCashUsd
    val isUnusualVariance = abs(liveVarianceUsd) >= UnusualActivityDetector.CASH_CLOSING_VARIANCE_USD_THRESHOLD

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ExecutiveCharcoal,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                title = {
                    Column {
                        Text("الإغلاق اليومي للصندوق", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(
                            text = "${prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }} • $todayKey",
                            fontSize = 11.5.sp,
                            color = ExecutiveGoldSoft
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("cash_closing_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("cash_closing_lazy_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Employee & status banner
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = ExecutiveGold, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "المسؤول: ${session.user.name}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                                Text(
                                    text = "${if (session.role == UserRole.ADMIN) "المدير العام" else "موظف"} • صرف اليوم: ${NumberFormatter.formatNumber(rate, 0, prefs.digitStyle)} $localSym",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (todayClosing != null) ext.profitContainer else ext.warningContainer
                        ) {
                            Text(
                                text = if (todayClosing != null) "مغلق اليوم ✓" else "مفتوح للمطابقة",
                                color = if (todayClosing != null) ext.profit else ext.warning,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // 2. Daily cash breakdown card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("ملخص حركة النقد اليومي ($todayKey)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }
                        HorizontalDivider()
                        CashBreakdownRow("الرصيد الافتتاحي المرحّل", openingCashUsd, prefs, MaterialTheme.colorScheme.onSurface)
                        CashBreakdownRow("مقبوضات المبيعات النقدية", cashSalesUsd, prefs, ext.profit)
                        CashBreakdownRow("تحصيلات الديون من الزبائن", debtCollectionsUsd, prefs, ext.profit)
                        CashBreakdownRow("المشتريات النقدية والمصاريف", -outflowsAndExpensesUsd, prefs, ext.loss)
                        CashBreakdownRow("مسحوبات المالك (منفصلة عن المصاريف)", -ownerWithdrawalsUsd, prefs, ext.warning)
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("النقد المتوقع بالصندوق:", fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = NumberFormatter.formatDualCurrency(expectedCashUsd, rate, prefs.digitStyle, usdSym, localSym),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.5.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 3. Today's closing status OR physical count form
            item {
                if (todayClosing != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ext.profitContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, ext.profit.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cash_closing_already_closed_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ext.profit)
                                Spacer(Modifier.width(8.dp))
                                Text("تم إغلاق صندوق اليوم وتثبيت المطابقة", fontWeight = FontWeight.ExtraBold, color = ext.profit)
                            }
                            Text(
                                "أُغلق بواسطة: ${todayClosing.closedByUserName} في ${NumberFormatter.formatDateTime(todayClosing.createdAt, prefs.digitStyle)}",
                                fontSize = 12.sp
                            )
                            Text(
                                "الفعلي المعدود: ${NumberFormatter.formatDualCurrency(todayClosing.actualCountedUsd, todayClosing.exchangeRateAtClosing, prefs.digitStyle, usdSym, localSym)} • الفارق: ${NumberFormatter.formatCurrency(todayClosing.varianceUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                } else {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("الجرد الفعلي للنقد الموجود في الدرج", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)

                            OutlinedTextField(
                                value = usdInput,
                                onValueChange = { usdInput = it },
                                label = { Text("النقد المعدود بالدولار ($usdSym)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cash_closing_usd_input")
                            )

                            OutlinedTextField(
                                value = sypInput,
                                onValueChange = { sypInput = it },
                                label = { Text("النقد المعدود بالليرة السورية ($localSym)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                supportingText = {
                                    Text(
                                        "المعادل: ${NumberFormatter.formatCurrency(sypInUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)} | الإجمالي الفعلي: ${NumberFormatter.formatCurrency(totalCountedUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}"
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cash_closing_syp_input")
                            )

                            val varianceColor = when {
                                abs(liveVarianceUsd) < 0.01 -> ext.profit
                                liveVarianceUsd > 0 -> ext.warning
                                else -> ext.loss
                            }
                            val varianceLabel = when {
                                abs(liveVarianceUsd) < 0.01 -> "مطابق تماماً ✓ (0.00)"
                                liveVarianceUsd > 0 -> "زيادة نقدية: +${NumberFormatter.formatCurrency(liveVarianceUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}"
                                else -> "عجز نقدي: ${NumberFormatter.formatCurrency(liveVarianceUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}"
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = varianceColor.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cash_closing_variance_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "معاينة الفرق المباشر: $varianceLabel",
                                        color = varianceColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    if (isUnusualVariance) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.loss, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "تنبيه: الفارق يتجاوز حد التدقيق وسيُسجّل كتنبيه أمني للإدارة.",
                                                color = ext.loss,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it },
                                label = { Text("ملاحظات الإغلاق (اختياري)") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cash_closing_notes_input")
                            )
                        }
                    }
                }
            }

            if (todayClosing == null) {
                item {
                    Button(
                        onClick = {
                            if (onVerifyAdminPin != null) {
                                showPinDialog = true
                            } else {
                                onSubmitClosing(parsedUsd, parsedSyp, noteInput.trim().takeIf { it.isNotBlank() })
                            }
                        },
                        enabled = !isSubmitting && (usdInput.isNotBlank() || sypInput.isNotBlank()),
                        colors = ButtonDefaults.buttonColors(containerColor = ExecutiveCharcoal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cash_closing_submit_btn")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ExecutiveGold, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = ExecutiveGold, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("اعتماد وإغلاق الصندوق اليومي", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 4. Immutable closing archive
            item {
                Text(
                    text = "سجل إغلاقات الصندوق الثابتة (${uiState.cashClosings.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            if (uiState.cashClosings.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لا توجد سجلات إغلاق صندوق محفوظة بعد.",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(uiState.cashClosings, key = { it.id }) { closing ->
                    val varColor = when {
                        abs(closing.varianceUsd) < 0.01 -> ext.profit
                        closing.varianceUsd > 0 -> ext.warning
                        else -> ext.loss
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${closing.dateKey} • ${closing.closedByUserName}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = if (closing.isLocked) "مقفل وثابت 🔒" else "مسجل",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "المتوقع: ${NumberFormatter.formatCurrency(closing.expectedCashUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)} | المعدود الفعلي: ${NumberFormatter.formatCurrency(closing.actualCountedUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}",
                                fontSize = 12.sp
                            )
                            Text(
                                text = "افتتاحي: ${NumberFormatter.formatCurrency(closing.openingCashUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)} • مبيع نقدي: ${NumberFormatter.formatCurrency(closing.cashSalesUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)} • مصاريف: ${NumberFormatter.formatCurrency(closing.outflowsAndExpensesUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)} • سحوبات: ${NumberFormatter.formatCurrency(closing.ownerWithdrawalsUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "الفرق: ${NumberFormatter.formatCurrency(closing.varianceUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}",
                                color = varColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                            closing.note?.takeIf { it.isNotBlank() }?.let { n ->
                                Text(text = "ملاحظة: $n", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog && onVerifyAdminPin != null) {
        AdminPinVerificationDialog(
            title = "تأكيد إغلاق الصندوق اليومي",
            actionDescription = "المتوقع: ${NumberFormatter.formatCurrency(expectedCashUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)} • المعدود: ${NumberFormatter.formatCurrency(totalCountedUsd, CurrencyCode.USD, prefs.digitStyle, usdSym, localSym)}",
            onVerifyPin = { pin -> onVerifyAdminPin(pin, "إغلاق الصندوق اليومي ($todayKey)") },
            onVerified = {
                showPinDialog = false
                onSubmitClosing(parsedUsd, parsedSyp, noteInput.trim().takeIf { it.isNotBlank() })
            },
            onDismiss = { showPinDialog = false }
        )
    }
}

@Composable
private fun CashBreakdownRow(
    label: String,
    amountUsd: Double,
    prefs: AppPreferences,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = NumberFormatter.formatCurrency(amountUsd, CurrencyCode.USD, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
