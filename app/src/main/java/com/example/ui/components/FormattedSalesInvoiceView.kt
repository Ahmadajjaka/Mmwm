package com.example.ui.components

import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.core.printing.MamoInvoiceArtRenderer
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.ArabicNumberToWords
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.ui.theme.IbmPlexArabicFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val InvoiceNavy = Color(0xFF0A35E8)
private val InvoiceGold = Color(0xFFFF6A1A)
private val InvoiceSoftGold = Color(0xFFFFE7D9)
private val InvoiceSlatePill = Color(0xFFEEF2FF)
private val InvoicePaperBg = Color(0xFFFCFCFD)

@Composable
fun FormattedSalesInvoiceDialog(
    invoice: SalesInvoiceEntity,
    items: List<SalesInvoiceItemEntity>,
    prefs: AppPreferences,
    customerPhone: String? = null,
    customerAddress: String? = null,
    canReturn: Boolean = false,
    canCancel: Boolean = false,
    onPrintThermal: () -> Unit,
    onPrintA4: () -> Unit,
    onSharePdf: () -> Unit,
    onShareWhatsApp: (() -> Unit)? = null,
    onRequestReturn: (() -> Unit)? = null,
    onCancelInvoice: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    pagerInvoices: List<SalesInvoiceEntity> = emptyList(),
    initialPageIndex: Int = 0,
    allSalesItems: List<SalesInvoiceItemEntity> = emptyList(),
    customersById: Map<String, CustomerEntity> = emptyMap(),
    onPageChanged: (SalesInvoiceEntity) -> Unit = {},
    onPrintThermalFor: ((SalesInvoiceEntity) -> Unit)? = null,
    onPrintA4For: ((SalesInvoiceEntity) -> Unit)? = null,
    onSharePdfFor: ((SalesInvoiceEntity) -> Unit)? = null,
    onShareWhatsAppFor: ((SalesInvoiceEntity) -> Unit)? = null,
    onRequestReturnFor: ((SalesInvoiceEntity) -> Unit)? = null,
    onCancelInvoiceFor: ((SalesInvoiceEntity) -> Unit)? = null
) {
    val pages = remember(pagerInvoices, invoice) {
        if (pagerInvoices.isNotEmpty()) pagerInvoices else listOf(invoice)
    }
    val safeInitialPage = initialPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitialPage, pageCount = { pages.size })
    val coroutineScope = rememberCoroutineScope()
    val activeInvoice = pages.getOrElse(pagerState.currentPage) { invoice }
    val activeItems = remember(activeInvoice.id, allSalesItems, items, invoice.id) {
        val fromAll = allSalesItems.filter { it.invoiceId == activeInvoice.id }
        when {
            fromAll.isNotEmpty() -> fromAll
            activeInvoice.id == invoice.id -> items
            else -> emptyList()
        }
    }

    LaunchedEffect(pagerState.currentPage, pages) {
        if (pages.size > 1) {
            onPageChanged(activeInvoice)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFF1F5F9),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("formatted_sales_invoice_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // شريط علوي واسع يعرض رقم الفاتورة ومؤشر التقليب بين الفواتير
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(InvoiceNavy)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "فاتورة #${activeInvoice.invoiceNumber}",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pages.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${pagerState.currentPage + 1} من ${pages.size}",
                                        color = InvoiceSoftGold,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                            .testTag("invoice_pager_counter")
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pages.size > 1) {
                                IconButton(
                                    onClick = {
                                        if (pagerState.currentPage > 0) {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                            }
                                        }
                                    },
                                    enabled = pagerState.currentPage > 0,
                                    modifier = Modifier.testTag("invoice_pager_prev_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "الفاتورة السابقة",
                                        tint = if (pagerState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.35f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (pagerState.currentPage < pages.lastIndex) {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                            }
                                        }
                                    },
                                    enabled = pagerState.currentPage < pages.lastIndex,
                                    modifier = Modifier.testTag("invoice_pager_next_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "الفاتورة التالية",
                                        tint = if (pagerState.currentPage < pages.lastIndex) Color.White else Color.White.copy(alpha = 0.35f)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("formatted_invoice_close_icon")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                            }
                        }
                    }

                    if (pages.size > 1) {
                        Text(
                            text = "اسحب يميناً أو يساراً للتقليب السريع بين الفواتير",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp
                        )
                    }
                }

                // مساحة المعاينة الكاملة مع تقليب أفقي سلس
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("formatted_invoice_horizontal_pager")
                ) { pageIdx ->
                    val pageInvoice = pages[pageIdx]
                    val pageItems = remember(pageInvoice.id, allSalesItems, items, invoice.id) {
                        val fromAll = allSalesItems.filter { it.invoiceId == pageInvoice.id }
                        when {
                            fromAll.isNotEmpty() -> fromAll
                            pageInvoice.id == invoice.id -> items
                            else -> emptyList()
                        }
                    }
                    val pageCustomer = pageInvoice.customerId?.let { customersById[it] }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FormattedSalesInvoiceSheet(
                            invoice = pageInvoice,
                            items = pageItems,
                            prefs = prefs,
                            customerPhone = pageCustomer?.phone ?: if (pageInvoice.id == invoice.id) customerPhone else null,
                            customerAddress = pageCustomer?.address ?: if (pageInvoice.id == invoice.id) customerAddress else null
                        )
                    }
                }

                Surface(color = Color.White, tonalElevation = 3.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPrintThermalFor?.invoke(activeInvoice) ?: onPrintThermal() },
                                modifier = Modifier.weight(1f).testTag("invoice_print_thermal_btn")
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حراري", fontSize = 12.sp)
                            }
                            Button(
                                onClick = { onPrintA4For?.invoke(activeInvoice) ?: onPrintA4() },
                                colors = ButtonDefaults.buttonColors(containerColor = InvoiceNavy),
                                modifier = Modifier.weight(1f).testTag("invoice_print_a4_btn")
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("طباعة A4", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onSharePdfFor?.invoke(activeInvoice) ?: onSharePdf() },
                                modifier = Modifier.weight(1f).testTag("invoice_share_pdf_btn")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF", fontSize = 12.sp)
                            }
                        }

                        val activeCanReturn = if (pagerInvoices.isNotEmpty()) {
                            !activeInvoice.isCancelled && activeItems.isNotEmpty()
                        } else {
                            canReturn && !activeInvoice.isCancelled && activeItems.isNotEmpty()
                        }

                        if (onShareWhatsAppFor != null || onShareWhatsApp != null) {
                            Button(
                                onClick = {
                                    onShareWhatsAppFor?.invoke(activeInvoice) ?: onShareWhatsApp?.invoke()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                modifier = Modifier.fillMaxWidth().testTag("invoice_share_whatsapp_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("إرسال الفاتورة عبر واتساب", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if ((activeCanReturn && (onRequestReturnFor != null || onRequestReturn != null)) ||
                            (canCancel && !activeInvoice.isCancelled && (onCancelInvoiceFor != null || onCancelInvoice != null))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (activeCanReturn && (onRequestReturnFor != null || onRequestReturn != null)) {
                                    OutlinedButton(
                                        onClick = { onRequestReturnFor?.invoke(activeInvoice) ?: onRequestReturn?.invoke() },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("تسجيل مرتجع", fontSize = 12.sp)
                                    }
                                }
                                if (canCancel && !activeInvoice.isCancelled && (onCancelInvoiceFor != null || onCancelInvoice != null)) {
                                    Button(
                                        onClick = { onCancelInvoiceFor?.invoke(activeInvoice) ?: onCancelInvoice?.invoke() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("إلغاء الفاتورة", fontSize = 12.sp)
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

@Composable
fun FormattedSalesInvoiceSheet(
    invoice: SalesInvoiceEntity,
    items: List<SalesInvoiceItemEntity>,
    prefs: AppPreferences,
    modifier: Modifier = Modifier,
    customerPhone: String? = null,
    customerAddress: String? = null
) {
    val context = LocalContext.current
    val invoiceTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) }.getOrNull() ?: Typeface.DEFAULT
    }
    val dispCurr = CurrencyCode.fromCode(invoice.displayCurrency)
    val yearStr = SimpleDateFormat("yyyy", Locale.US).format(Date(invoice.createdAt))
    val invCode = "INV-$yearStr-${invoice.invoiceNumber.toString().padStart(4, '0')}"
    val dateStr = formatShortDate(invoice.createdAt, prefs.digitStyle)
    val timeStr = formatArabicTime(invoice.createdAt, prefs.digitStyle)
    val storeTitle = prefs.storeName.ifBlank { "متجر خردوات المامو" }
    val storeSubtitle = prefs.storeSubtitle.ifBlank { "إدارة أحمد نوار المامو" }
    val storeAddress = listOf(
        prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" },
        prefs.storePhone.takeIf { it.isNotBlank() }
    ).filterNotNull().joinToString(" • ")

    val subtotalDisp = CurrencyConverter.fromUsd(invoice.subtotalUsd, dispCurr, invoice.exchangeRateAtCreation)
    val totalDisp = CurrencyConverter.fromUsd(invoice.totalUsd, dispCurr, invoice.exchangeRateAtCreation)
    val paidDisp = CurrencyConverter.fromUsd(invoice.paidUsd, dispCurr, invoice.exchangeRateAtCreation)
    val remDisp = CurrencyConverter.fromUsd(invoice.remainingUsd, dispCurr, invoice.exchangeRateAtCreation)
    val activeCurrSymbol = if (dispCurr == CurrencyCode.USD) prefs.usdCurrencySymbol else prefs.localCurrencySymbol
    val tafqeetText = ArabicNumberToWords.formatAmountInWords(totalDisp, dispCurr, customSymbol = activeCurrSymbol)

    val logoBitmap = remember {
        MamoInvoiceArtRenderer.renderLogoBitmap(240).asImageBitmap()
    }
    val stampAddress = prefs.storeAddress.ifBlank { "حلب - الميسر - مقابل شارع السلطان" }
    val stampBitmap = remember(storeTitle, storeSubtitle, stampAddress, invoiceTypeface) {
        MamoInvoiceArtRenderer.renderStampBitmap(
            sizePx = 300,
            storeName = storeTitle,
            subtitle = storeSubtitle,
            address = stampAddress,
            cairoTypeface = invoiceTypeface
        ).asImageBitmap()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ProvideTextStyle(
            value = TextStyle(
                fontFamily = IbmPlexArabicFontFamily,
                fontFeatureSettings = "tnum"
            )
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = InvoicePaperBg,
                border = BorderStroke(1.dp, InvoiceNavy.copy(alpha = 0.25f)),
                shadowElevation = 4.dp,
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("formatted_sales_invoice_sheet")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Top Store Identity Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = storeTitle,
                            color = InvoiceNavy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = storeSubtitle,
                            color = InvoiceGold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = InvoiceNavy
                        ) {
                            Text(
                                text = storeAddress,
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = storeTitle,
                        modifier = Modifier.size(width = 84.dp, height = 74.dp)
                    )
                }

                // 2. Sweeping Gold + Navy Wave & Scalloped "فاتورة مبيعات" Banner
                Box(
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(58.dp)) {
                        val w = size.width
                        val h = size.height
                        val goldCurve = Path().apply {
                            moveTo(0f, 0f)
                            quadraticTo(w * 0.48f, h * 0.44f, w, h * 0.08f)
                            lineTo(w, h * 0.22f)
                            quadraticTo(w * 0.48f, h * 0.54f, 0f, h * 0.14f)
                            close()
                        }
                        drawPath(goldCurve, InvoiceGold)
                        val navyCurve = Path().apply {
                            moveTo(0f, h * 0.11f)
                            quadraticTo(w * 0.48f, h * 0.50f, w, h * 0.14f)
                            lineTo(w, h * 0.34f)
                            quadraticTo(w * 0.48f, h * 0.66f, 0f, h * 0.33f)
                            close()
                        }
                        drawPath(navyCurve, InvoiceNavy)
                        drawLine(
                            InvoiceGold,
                            Offset(w * 0.03f, h * 0.68f),
                            Offset(w * 0.97f, h * 0.68f),
                            strokeWidth = (h * 0.025f).coerceAtLeast(1.8f)
                        )
                        drawLine(
                            InvoiceGold,
                            Offset(w * 0.03f, h * 0.74f),
                            Offset(w * 0.97f, h * 0.74f),
                            strokeWidth = (h * 0.014f).coerceAtLeast(1.0f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = InvoiceNavy,
                        border = BorderStroke(1.8.dp, InvoiceGold),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Text(
                            text = "فاتورة مبيعات",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 5.dp)
                        )
                    }
                }

                if (invoice.isCancelled) {
                    Text(
                        text = "فاتورة ملغاة",
                        color = Color(0xFFB91C1C),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }

                // 3. Metadata (Right) & Buyer Info Box (Left)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.03f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        InvoiceMetaPillRow(Icons.Filled.Receipt, "رقم الفاتورة:", invCode)
                        InvoiceMetaPillRow(Icons.Filled.CalendarToday, "تاريخ الإصدار:", dateStr)
                        InvoiceMetaPillRow(Icons.Filled.AccessTime, "وقت الإصدار:", timeStr)

                        val isCash = invoice.paymentMethod == "CASH"
                        val isInstallment = invoice.paymentMethod.equals("PARTIAL", ignoreCase = true) ||
                            invoice.paymentMethod.equals("INSTALLMENT", ignoreCase = true) ||
                            invoice.paymentStatus.equals("PARTIAL", ignoreCase = true)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            InvoiceMetaIcon(Icons.Filled.AttachMoney)
                            Text("نوع الفاتورة:", color = InvoiceNavy, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                            InvoiceCheckBoxLabel("نقدية", isCash)
                            InvoiceCheckBoxLabel("تقسيط", !isCash && isInstallment)
                            InvoiceCheckBoxLabel("آجلة", !isCash && !isInstallment)
                        }

                        val isSyp = dispCurr == CurrencyCode.SYP
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            InvoiceMetaIcon(Icons.Filled.CurrencyExchange)
                            Text("العملة:", color = InvoiceNavy, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                            Spacer(Modifier.width(8.dp))
                            InvoiceCheckBoxLabel(prefs.localCurrencySymbol, isSyp)
                            InvoiceCheckBoxLabel(prefs.usdCurrencySymbol, !isSyp)
                        }
                    }

                    // Buyer Info Card with framed input cells matching image
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.3.dp, InvoiceNavy),
                        modifier = Modifier.weight(0.97f)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(InvoiceNavy)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("بيانات المشتري", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                BuyerFramedFieldRow("اسم المشتري:", invoice.customerName.ifBlank { "زبون نقدي" })
                                BuyerFramedFieldRow("رقم الهاتف:", customerPhone?.takeIf { it.isNotBlank() } ?: "—")
                                BuyerFramedFieldRow("العنوان:", customerAddress?.takeIf { it.isNotBlank() } ?: "—")
                            }
                        }
                    }
                }

                // 4. 7-Column Items Table (Exact Headers)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .border(1.dp, InvoiceNavy, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(InvoiceNavy)
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableHeaderCell("الرقم التسلسلي", 0.72f)
                        HeaderDivider()
                        TableHeaderCell("اسم المادة", 1.78f)
                        HeaderDivider()
                        TableHeaderCell("الوحدة", 0.78f)
                        HeaderDivider()
                        TableHeaderCell("الكمية", 0.65f)
                        HeaderDivider()
                        TableHeaderCell("سعر الوحدة", 0.98f)
                        HeaderDivider()
                        TableHeaderCell("الخصم", 0.85f)
                        HeaderDivider()
                        TableHeaderCell("الإجمالي", 1.0f)
                    }

                    items.forEachIndexed { idx, item ->
                        val unitDisp = CurrencyConverter.fromUsd(item.unitPriceUsd, dispCurr, invoice.exchangeRateAtCreation)
                        val discDisp = CurrencyConverter.fromUsd(item.discountUsd, dispCurr, invoice.exchangeRateAtCreation)
                        val lineDisp = CurrencyConverter.fromUsd(item.lineTotalUsd, dispCurr, invoice.exchangeRateAtCreation)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .background(if (idx % 2 == 0) Color.White else Color(0xFFF8FAFC))
                                .border(0.5.dp, InvoiceNavy.copy(alpha = 0.65f)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableBodyCell(NumberFormatter.formatNumber((idx + 1).toDouble(), 0, prefs.digitStyle), 0.72f, bold = false)
                            TableDivider()
                            TableBodyCell(item.productName, 1.78f, bold = true)
                            TableDivider()
                            TableBodyCell(item.unitName, 0.78f, bold = false)
                            TableDivider()
                            TableBodyCell(NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle), 0.65f, bold = false)
                            TableDivider()
                            TableBodyCell(NumberFormatter.formatInvoiceCurrency(unitDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), 0.98f, bold = false)
                            TableDivider()
                            TableBodyCell(NumberFormatter.formatInvoiceCurrency(discDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), 0.85f, bold = false)
                            TableDivider()
                            TableBodyCell(NumberFormatter.formatInvoiceCurrency(lineDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), 1.0f, bold = true)
                        }
                    }
                }

                // 5. Totals Table (Right) & Amount in Words (Left)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.02f)
                            .border(1.dp, InvoiceNavy, RoundedCornerShape(4.dp))
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        InvoiceTotalRow("إجمالي قيمة المواد:", NumberFormatter.formatInvoiceCurrency(subtotalDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), highlight = false)
                        HorizontalDivider(color = InvoiceNavy, thickness = 0.8.dp)
                        InvoiceTotalRow("المجموع النهائي:", NumberFormatter.formatInvoiceCurrency(totalDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), highlight = true)
                        HorizontalDivider(color = InvoiceNavy, thickness = 0.8.dp)
                        InvoiceTotalRow("المبلغ المدفوع:", NumberFormatter.formatInvoiceCurrency(paidDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), highlight = false)
                        HorizontalDivider(color = InvoiceNavy, thickness = 0.8.dp)
                        InvoiceTotalRow("المبلغ المتبقي:", NumberFormatter.formatInvoiceCurrency(remDisp, dispCurr, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol), highlight = false)
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.3.dp, InvoiceNavy),
                        modifier = Modifier.weight(0.98f)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(InvoiceNavy)
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "المبلغ المستحق كتابة:",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = tafqeetText,
                                color = InvoiceNavy,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 14.dp)
                            )
                        }
                    }
                }

                // 6. Authentic Curved Circular Blue Store Stamp Centered (No Seller/Buyer Signatures)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("invoice_stamp_section"),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = stampBitmap,
                        contentDescription = "ختم $storeTitle",
                        modifier = Modifier
                            .size(110.dp)
                            .testTag("invoice_official_blue_stamp")
                    )
                }

                // 7. Additional Notes Ribbon & Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(shape = RoundedCornerShape(50), color = InvoiceNavy) {
                        Text(
                            text = "ملاحظات إضافية:",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        HorizontalDivider(color = InvoiceGold, thickness = 1.4.dp)
                        if (!invoice.notes.isNullOrBlank()) {
                            Text(
                                text = invoice.notes,
                                color = InvoiceNavy,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = prefs.invoiceFooter.ifBlank { "نشكركم على ثقتكم بمتجر خردوات المامو" },
                        color = InvoiceNavy,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = storeSubtitle,
                        color = InvoiceNavy,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.8.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }

                // Bottom Navy & Gold decorative corners
                Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                    val w = size.width
                    val h = size.height
                    val rightNavy = Path().apply {
                        moveTo(0f, 0f); lineTo(w * 0.27f, 0f); lineTo(w * 0.31f, h); lineTo(0f, h); close()
                    }
                    drawPath(rightNavy, InvoiceNavy)
                    val rightGold = Path().apply {
                        moveTo(w * 0.27f, 0f); lineTo(w * 0.36f, 0f); lineTo(w * 0.33f, h); lineTo(w * 0.31f, h); close()
                    }
                    drawPath(rightGold, InvoiceGold)

                    val leftNavy = Path().apply {
                        moveTo(w, 0f); lineTo(w * 0.73f, 0f); lineTo(w * 0.69f, h); lineTo(w, h); close()
                    }
                    drawPath(leftNavy, InvoiceNavy)
                    val leftGold = Path().apply {
                        moveTo(w * 0.73f, 0f); lineTo(w * 0.64f, 0f); lineTo(w * 0.67f, h); lineTo(w * 0.69f, h); close()
                    }
                    drawPath(leftGold, InvoiceGold)
                }
            }
        }
        }
    }
}

@Composable
private fun InvoiceMetaIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(InvoiceNavy),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
    }
}

@Composable
private fun InvoiceMetaPillRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        InvoiceMetaIcon(icon)
        Text(
            text = label,
            color = InvoiceNavy,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            modifier = Modifier.width(68.dp),
            maxLines = 1
        )
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = InvoiceSlatePill,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = value,
                color = InvoiceNavy,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InvoiceCheckBoxLabel(label: String, checked: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .border(1.2.dp, InvoiceNavy, RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = InvoiceNavy, modifier = Modifier.size(10.dp))
            }
        }
        Text(label, color = InvoiceNavy, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BuyerFramedFieldRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = InvoiceNavy, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.width(58.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .border(0.7.dp, Color(0xFFCBD5E1), RoundedCornerShape(3.dp))
                .background(Color(0xFFF8FAFC), RoundedCornerShape(3.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                color = Color(0xFF0F172A),
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TableHeaderCell(text: String, weight: Float) {
    Text(
        text = text,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 9.sp,
        textAlign = TextAlign.Center,
        maxLines = 2,
        lineHeight = 13.sp,
        modifier = Modifier.weight(weight).padding(horizontal = 2.dp, vertical = 2.dp)
    )
}

@Composable
private fun HeaderDivider() {
    Box(
        modifier = Modifier
            .width(0.7.dp)
            .fillMaxHeight()
            .background(Color.White.copy(alpha = 0.35f))
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TableBodyCell(text: String, weight: Float, bold: Boolean) {
    Text(
        text = text,
        color = Color(0xFF0F172A),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        fontSize = 10.sp,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 14.sp,
        modifier = Modifier.weight(weight).padding(horizontal = 3.dp, vertical = 6.dp)
    )
}

@Composable
private fun TableDivider() {
    Box(
        modifier = Modifier
            .width(0.7.dp)
            .fillMaxHeight()
            .background(InvoiceNavy.copy(alpha = 0.6f))
    )
}

@Composable
private fun InvoiceTotalRow(label: String, value: String, highlight: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight()
                .background(InvoiceNavy)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (highlight) Color(0xFFFFD8C2) else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center
            )
        }
        Box(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .background(if (highlight) InvoiceSoftGold else Color.White)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                color = InvoiceNavy,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun formatShortDate(timestamp: Long, digitStyle: DigitStyle): String {
    val raw = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(timestamp))
    return if (digitStyle == DigitStyle.ARABIC) NumberFormatter.toArabicDigits(raw) else raw
}

private fun formatArabicTime(timestamp: Long, digitStyle: DigitStyle): String {
    val hour24 = SimpleDateFormat("HH", Locale.US).format(Date(timestamp)).toIntOrNull() ?: 0
    val amPm = if (hour24 < 12) "ص" else "م"
    val raw = SimpleDateFormat("hh:mm", Locale.US).format(Date(timestamp)) + " $amPm"
    return if (digitStyle == DigitStyle.ARABIC) NumberFormatter.toArabicDigits(raw) else raw
}
