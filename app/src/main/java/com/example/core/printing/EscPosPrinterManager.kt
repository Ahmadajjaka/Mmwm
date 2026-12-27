package com.example.core.printing

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.example.R
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.local.entity.SalesInvoiceItemEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class BluetoothPrinterDevice(
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val isLikelyPrinter: Boolean = false
)

enum class BluetoothPrinterAvailability {
    READY,
    PERMISSION_REQUIRED,
    BLUETOOTH_DISABLED,
    NOT_SUPPORTED
}

data class BarcodePriceLabelItem(
    val productName: String,
    val code: String,
    val priceUsd: Double,
    val priceCurrency: CurrencyCode,
    val priceOriginal: Double,
    val exchangeRate: Double,
    val copies: Int = 1
)

@Singleton
class EscPosPrinterManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pdfGenerator: PdfInvoiceGenerator
) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val invoiceTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) ?: Typeface.DEFAULT
    }

    fun requiredBluetoothPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
        )
    } else {
        arrayOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN
        )
    }

    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasBluetoothScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun getBluetoothAvailability(): BluetoothPrinterAvailability {
        val btManager = context.getSystemService(BluetoothManager::class.java)
        val adapter = btManager?.adapter ?: return BluetoothPrinterAvailability.NOT_SUPPORTED
        if (!hasBluetoothConnectPermission()) return BluetoothPrinterAvailability.PERMISSION_REQUIRED
        return if (adapter.isEnabled) {
            BluetoothPrinterAvailability.READY
        } else {
            BluetoothPrinterAvailability.BLUETOOTH_DISABLED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedBluetoothPrinters(): Result<List<BluetoothPrinterDevice>> = runCatching {
        val btManager = context.getSystemService(BluetoothManager::class.java)
        val adapter = btManager?.adapter ?: error("البلوتوث غير مدعوم على هذا الجهاز")
        check(hasBluetoothConnectPermission()) { "يرجى منح صلاحية البلوتوث للوصول للطابعات المقترنة" }
        check(adapter.isEnabled) { "يرجى تشغيل البلوتوث على الجهاز أولاً" }
        adapter.bondedDevices.orEmpty().map { device ->
            val devName = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "طابعة بلوتوث (${device.address})" }
            val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
            val likelyPrinter = majorClass == BluetoothClass.Device.Major.IMAGING ||
                devName.contains("print", ignoreCase = true) ||
                devName.contains("pos", ignoreCase = true) ||
                devName.contains("thermal", ignoreCase = true) ||
                devName.contains("xp-", ignoreCase = true) ||
                devName.contains("mpt", ignoreCase = true) ||
                devName.contains("pt-", ignoreCase = true) ||
                devName.contains("rpp", ignoreCase = true)
            BluetoothPrinterDevice(
                name = devName,
                address = device.address,
                isBonded = true,
                isLikelyPrinter = likelyPrinter
            )
        }.sortedWith(compareByDescending<BluetoothPrinterDevice> { it.isLikelyPrinter }.thenBy { it.name })
    }

    @SuppressLint("MissingPermission")
    fun observeDiscoveredBluetoothPrinters(): Flow<BluetoothPrinterDevice> = callbackFlow {
        val btManager = context.getSystemService(BluetoothManager::class.java)
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled || !hasBluetoothScanPermission() || !hasBluetoothConnectPermission()) {
            close()
            return@callbackFlow
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_FOUND) return
                val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (device != null && !device.address.isNullOrBlank()) {
                    val devName = runCatching { device.name }.getOrNull().orEmpty().ifBlank { device.address }
                    val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
                    val likelyPrinter = majorClass == BluetoothClass.Device.Major.IMAGING ||
                        devName.contains("print", ignoreCase = true) ||
                        devName.contains("pos", ignoreCase = true) ||
                        devName.contains("thermal", ignoreCase = true)
                    trySend(
                        BluetoothPrinterDevice(
                            name = devName,
                            address = device.address,
                            isBonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
                            isLikelyPrinter = likelyPrinter
                        )
                    )
                }
            }
        }

        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }

        awaitClose {
            runCatching { adapter.cancelDiscovery() }
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    fun renderReceiptBitmap(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences
    ): Bitmap {
        val width = prefs.printerPaperWidth.pixelWidth
        val pad = 14
        val contentWidth = width - pad * 2
        val is58 = prefs.printerPaperWidth == PaperWidthMm.MM_58

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 24f else 31f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 17.5f else 21f
            color = Color.BLACK
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 18.5f else 22.5f
            color = Color.BLACK
        }
        val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 19f else 23f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val totalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 21.5f else 26.5f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 17.5f else 20.5f
            color = Color.BLACK
            isFakeBoldText = true
        }

        val dispCurr = CurrencyCode.fromCode(invoice.displayCurrency)
        val altCurr = if (dispCurr == CurrencyCode.USD) CurrencyCode.SYP else CurrencyCode.USD
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol
        val payLabel = when (invoice.paymentMethod) {
            "CASH" -> "نقدية"
            "CREDIT" -> "آجلة (دين)"
            "PARTIAL" -> "دفعة جزئية"
            else -> invoice.paymentMethod
        }

        val storeHeader = prefs.storeName.ifBlank { "متجر خردوات المامو" }
        val storeMetaText = buildString {
            if (prefs.storeSubtitle.isNotBlank()) append("${prefs.storeSubtitle}\n")
            if (prefs.storePhone.isNotBlank()) append("هاتف: ${prefs.storePhone}\n")
            if (prefs.storeAddress.isNotBlank()) append(prefs.storeAddress)
        }.trim()

        val invoiceMetaText = buildString {
            append("فاتورة مبيع #${invoice.invoiceNumber} — $payLabel\n")
            append("التاريخ: ${NumberFormatter.formatDateTime(invoice.createdAt, prefs.digitStyle)}\n")
            append("الزبون: ${invoice.customerName.ifBlank { "زبون نقدي" }}\n")
            append("البائع: ${invoice.userName}")
        }

        val itemsText = buildString {
            items.forEachIndexed { idx, item ->
                val unitDisp = CurrencyConverter.fromUsd(item.unitPriceUsd, dispCurr, invoice.exchangeRateAtCreation)
                val lineDisp = CurrencyConverter.fromUsd(item.lineTotalUsd, dispCurr, invoice.exchangeRateAtCreation)
                append("${idx + 1}. ${item.productName} (${item.unitName})\n")
                append(
                    "   ${NumberFormatter.formatNumber(item.quantity, 2, prefs.digitStyle)} × " +
                        NumberFormatter.formatCurrency(unitDisp, dispCurr, prefs.digitStyle, usdSym, localSym) +
                        " = ${NumberFormatter.formatCurrency(lineDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}"
                )
                if (item.discountUsd > 0.0) {
                    val discItemDisp = CurrencyConverter.fromUsd(item.discountUsd, dispCurr, invoice.exchangeRateAtCreation)
                    append(" (خصم ${NumberFormatter.formatCurrency(discItemDisp, dispCurr, prefs.digitStyle, usdSym, localSym)})")
                }
                if (idx < items.lastIndex) append("\n")
            }
        }

        val totalDisp = CurrencyConverter.fromUsd(invoice.totalUsd, dispCurr, invoice.exchangeRateAtCreation)
        val totalAlt = CurrencyConverter.fromUsd(invoice.totalUsd, altCurr, invoice.exchangeRateAtCreation)
        val paidDisp = CurrencyConverter.fromUsd(invoice.paidUsd, dispCurr, invoice.exchangeRateAtCreation)
        val remDisp = CurrencyConverter.fromUsd(invoice.remainingUsd, dispCurr, invoice.exchangeRateAtCreation)

        val totalHeadline = "الإجمالي النهائي: ${NumberFormatter.formatCurrency(totalDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}"
        val totalsDetailText = buildString {
            if (invoice.exchangeRateAtCreation > 0.0) {
                append("المعادل: ${NumberFormatter.formatCurrency(totalAlt, altCurr, prefs.digitStyle, usdSym, localSym)}\n")
            }
            if (invoice.discountUsd > 0.0) {
                val discDisp = CurrencyConverter.fromUsd(invoice.discountUsd, dispCurr, invoice.exchangeRateAtCreation)
                append("الخصم: ${NumberFormatter.formatCurrency(discDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}\n")
            }
            append("المدفوع: ${NumberFormatter.formatCurrency(paidDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}")
            if (invoice.remainingUsd > 0.0) {
                append("\nالمتبقي دين: ${NumberFormatter.formatCurrency(remDisp, dispCurr, prefs.digitStyle, usdSym, localSym)}")
            }
            append("\nعدد البنود: ${items.size}")
        }
        val footerText = prefs.invoiceFooter.ifBlank { "نشكركم على ثقتكم وتعاملكم معنا" }

        fun makeLayout(text: String, paint: TextPaint, align: Layout.Alignment): StaticLayout {
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(align)
                .setLineSpacing(5f, 1.12f)
                .build()
        }

        val titleLayout = makeLayout(storeHeader, headerPaint, Layout.Alignment.ALIGN_CENTER)
        val storeMetaLayout = if (storeMetaText.isNotBlank()) makeLayout(storeMetaText, subHeaderPaint, Layout.Alignment.ALIGN_CENTER) else null
        val invoiceMetaLayout = makeLayout(invoiceMetaText, bodyPaint, Layout.Alignment.ALIGN_NORMAL)
        val itemsHeaderLayout = makeLayout("الأصناف", boldBodyPaint, Layout.Alignment.ALIGN_NORMAL)
        val itemsLayout = makeLayout(itemsText.ifBlank { "—" }, bodyPaint, Layout.Alignment.ALIGN_NORMAL)
        val totalLayout = makeLayout(totalHeadline, totalPaint, Layout.Alignment.ALIGN_CENTER)
        val totalsDetailLayout = makeLayout(totalsDetailText, bodyPaint, Layout.Alignment.ALIGN_NORMAL)
        val footerLayout = makeLayout(footerText, footerPaint, Layout.Alignment.ALIGN_CENTER)

        val dividerGap = 18
        val totalHeight = 16 +
            titleLayout.height +
            (storeMetaLayout?.let { it.height + 6 } ?: 0) +
            dividerGap +
            invoiceMetaLayout.height +
            dividerGap +
            itemsHeaderLayout.height + 6 +
            itemsLayout.height +
            dividerGap +
            totalLayout.height + 16 +
            totalsDetailLayout.height +
            dividerGap +
            footerLayout.height +
            32

        val bmp = createBitmap(width, totalHeight)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val solidLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = if (is58) 2.2f else 2.8f
        }
        val thinLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = if (is58) 1.3f else 1.6f
        }
        val totalBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = if (is58) 2f else 2.4f
        }

        var y = 14f
        canvas.withTranslation(pad.toFloat(), y) { titleLayout.draw(this) }
        y += titleLayout.height.toFloat() + 4f

        storeMetaLayout?.let {
            canvas.withTranslation(pad.toFloat(), y) { it.draw(this) }
            y += it.height.toFloat() + 4f
        }

        y += 6f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, solidLine)
        canvas.drawLine(pad.toFloat(), y + 4f, (width - pad).toFloat(), y + 4f, thinLine)
        y += 12f

        canvas.withTranslation(pad.toFloat(), y) { invoiceMetaLayout.draw(this) }
        y += invoiceMetaLayout.height.toFloat() + 8f

        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, thinLine)
        y += 8f

        canvas.withTranslation(pad.toFloat(), y) { itemsHeaderLayout.draw(this) }
        y += itemsHeaderLayout.height.toFloat() + 4f
        canvas.withTranslation(pad.toFloat(), y) { itemsLayout.draw(this) }
        y += itemsLayout.height.toFloat() + 10f

        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, solidLine)
        y += 8f

        val boxTop = y
        val boxBottom = y + totalLayout.height + 10f
        canvas.drawRect(pad.toFloat(), boxTop, (width - pad).toFloat(), boxBottom, totalBoxPaint)
        canvas.withTranslation(pad.toFloat(), boxTop + 5f) { totalLayout.draw(this) }
        y = boxBottom + 8f

        canvas.withTranslation(pad.toFloat(), y) { totalsDetailLayout.draw(this) }
        y += totalsDetailLayout.height.toFloat() + 10f

        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, thinLine)
        y += 10f

        canvas.withTranslation(pad.toFloat(), y) { footerLayout.draw(this) }
        return bmp
    }

    /**
     * Converts monochrome bitmap to ESC/POS GS v 0 raster command for crisp Arabic thermal printing.
     */
    fun buildEscPosRasterBytes(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val widthBytes = (width + 7) / 8

        val out = ByteArrayOutputStream()
        // Initialize printer: ESC @
        out.write(byteArrayOf(0x1B, 0x40))
        // GS v 0 m xL xH yL yH
        out.write(
            byteArrayOf(
                0x1D, 0x76, 0x30, 0x00,
                (widthBytes and 0xFF).toByte(),
                ((widthBytes shr 8) and 0xFF).toByte(),
                (height and 0xFF).toByte(),
                ((height shr 8) and 0xFF).toByte()
            )
        )

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        for (y in 0 until height) {
            for (xByte in 0 until widthBytes) {
                var b = 0
                for (bit in 0 until 8) {
                    val x = xByte * 8 + bit
                    if (x < width) {
                        val color = pixels[y * width + x]
                        val lum = (Color.red(color) * 30 + Color.green(color) * 59 + Color.blue(color) * 11) / 100
                        if (lum < 150) {
                            b = b or (1 shl (7 - bit))
                        }
                    }
                }
                out.write(b)
            }
        }
        // Feed & partial cut: ESC d 4 + GS V 1
        out.write(byteArrayOf(0x1B, 0x64, 0x04, 0x1D, 0x56, 0x01))
        return out.toByteArray()
    }

    fun buildReceiptEscPosBytes(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences
    ): ByteArray {
        val bitmap = renderReceiptBitmap(invoice, items, prefs)
        return buildEscPosRasterBytes(bitmap)
    }

    suspend fun printThermalInvoice(
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val payload = buildReceiptEscPosBytes(invoice, items, prefs)
        sendRawEscPos(payload, prefs)
    }

    fun renderQrLabelBitmap(
        item: QrLabelPrintItem,
        prefs: AppPreferences
    ): Bitmap {
        val width = prefs.printerPaperWidth.pixelWidth
        val pad = 16
        val contentWidth = width - pad * 2
        val storeTitle = prefs.storeName.ifBlank { "متجر خردوات المامو" }
        val storePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (prefs.printerPaperWidth == PaperWidthMm.MM_58) 19f else 23f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (prefs.printerPaperWidth == PaperWidthMm.MM_58) 21f else 26f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (prefs.printerPaperWidth == PaperWidthMm.MM_58) 22f else 27f
            color = Color.BLACK
            isFakeBoldText = true
        }

        val storeLayout = StaticLayout.Builder.obtain(storeTitle, 0, storeTitle.length, storePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val nameLayout = StaticLayout.Builder.obtain(item.productName, 0, item.productName.length, namePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val codeLayout = StaticLayout.Builder.obtain(item.internalCode, 0, item.internalCode.length, codePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()

        val qrSize = if (prefs.printerPaperWidth == PaperWidthMm.MM_58) 200 else 240
        val qrBitmap = QrCodeGenerator.generateQrBitmap(item.internalCode, qrSize)
        val totalHeight = 16 + storeLayout.height + 10 + qrSize + 10 + nameLayout.height + 8 + codeLayout.height + 24

        val bmp = createBitmap(width, totalHeight)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        var y = 16f
        canvas.withTranslation(pad.toFloat(), y) { storeLayout.draw(this) }
        y += storeLayout.height + 10f
        val qrLeft = (width - qrSize) / 2f
        canvas.drawBitmap(qrBitmap, qrLeft, y, null)
        y += qrSize + 10f
        canvas.withTranslation(pad.toFloat(), y) { nameLayout.draw(this) }
        y += nameLayout.height + 8f
        canvas.withTranslation(pad.toFloat(), y) { codeLayout.draw(this) }
        return bmp
    }

    suspend fun printThermalQrLabels(
        items: List<QrLabelPrintItem>,
        prefs: AppPreferences
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val expanded = items
            .filter { it.internalCode.isNotBlank() }
            .flatMap { item -> List(item.copies.coerceIn(1, 50)) { item } }
        require(expanded.isNotEmpty()) { "لا توجد ملصقات صالحة للطباعة" }
        val combined = ByteArrayOutputStream()
        expanded.forEach { labelItem ->
            val bmp = renderQrLabelBitmap(labelItem, prefs)
            combined.write(buildEscPosRasterBytes(bmp))
        }
        sendRawEscPos(combined.toByteArray(), prefs)
    }

    fun renderPriceBarcodeLabelBitmap(
        item: BarcodePriceLabelItem,
        prefs: AppPreferences
    ): Bitmap {
        val width = prefs.printerPaperWidth.pixelWidth
        val pad = 16
        val contentWidth = width - pad * 2
        val is58 = prefs.printerPaperWidth == PaperWidthMm.MM_58
        val storeTitle = prefs.storeName.ifBlank { "متجر خردوات المامو" }

        val storePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 17f else 21f
            color = Color.BLACK
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 21f else 26f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val pricePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 28f else 34f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (is58) 18f else 22f
            color = Color.BLACK
            isFakeBoldText = true
        }

        val priceText = NumberFormatter.formatCurrency(
            item.priceOriginal,
            item.priceCurrency,
            prefs.digitStyle,
            prefs.usdCurrencySymbol,
            prefs.localCurrencySymbol
        )
        val altCurrency = if (item.priceCurrency == CurrencyCode.USD) CurrencyCode.SYP else CurrencyCode.USD
        val altPrice = CurrencyConverter.fromUsd(item.priceUsd, altCurrency, item.exchangeRate)
        val altPriceText = if (item.exchangeRate > 0.0) {
            NumberFormatter.formatCurrency(altPrice, altCurrency, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)
        } else ""

        val storeLayout = StaticLayout.Builder.obtain(storeTitle, 0, storeTitle.length, storePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val nameLayout = StaticLayout.Builder.obtain(item.productName, 0, item.productName.length, namePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val priceLayout = StaticLayout.Builder.obtain(priceText, 0, priceText.length, pricePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val altLayout = if (altPriceText.isNotBlank()) {
            StaticLayout.Builder.obtain(altPriceText, 0, altPriceText.length, storePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        } else null
        val codeLayout = StaticLayout.Builder.obtain(item.code, 0, item.code.length, codePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()

        val barWidth = contentWidth.coerceAtLeast(240)
        val barHeight = if (is58) 76 else 96
        val barcodeBmp = generateCode128Bitmap(item.code, barWidth, barHeight)

        val totalHeight = 14 +
            storeLayout.height + 6 +
            nameLayout.height + 8 +
            priceLayout.height + (altLayout?.let { it.height + 2 } ?: 0) + 10 +
            barHeight + 6 +
            codeLayout.height + 20

        val bmp = createBitmap(width, totalHeight)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        var y = 14f
        canvas.withTranslation(pad.toFloat(), y) { storeLayout.draw(this) }
        y += storeLayout.height + 6f
        canvas.withTranslation(pad.toFloat(), y) { nameLayout.draw(this) }
        y += nameLayout.height + 8f
        canvas.withTranslation(pad.toFloat(), y) { priceLayout.draw(this) }
        y += priceLayout.height
        altLayout?.let {
            y += 2f
            canvas.withTranslation(pad.toFloat(), y) { it.draw(this) }
            y += it.height
        }
        y += 10f
        canvas.drawBitmap(barcodeBmp, ((width - barWidth) / 2f), y, null)
        y += barHeight + 6f
        canvas.withTranslation(pad.toFloat(), y) { codeLayout.draw(this) }
        return bmp
    }

    private fun generateCode128Bitmap(content: String, width: Int, height: Int): Bitmap {
        val safeContent = content.trim().ifBlank { "000000" }
        return try {
            val matrix = com.google.zxing.oned.Code128Writer().encode(
                safeContent,
                com.google.zxing.BarcodeFormat.CODE_128,
                width,
                height
            )
            val bmp = createBitmap(width, height)
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val rowOff = y * width
                for (x in 0 until width) {
                    pixels[rowOff + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            bmp.setPixels(pixels, 0, width, 0, 0, width, height)
            bmp
        } catch (_: Throwable) {
            QrCodeGenerator.generateQrBitmap(safeContent, minOf(width, height))
        }
    }

    suspend fun printThermalBarcodePriceLabels(
        items: List<BarcodePriceLabelItem>,
        prefs: AppPreferences
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val expanded = items
            .filter { it.code.isNotBlank() }
            .flatMap { item -> List(item.copies.coerceIn(1, 50)) { item } }
        require(expanded.isNotEmpty()) { "لا توجد ملصقات أسعار صالحة للطباعة" }
        val combined = ByteArrayOutputStream()
        expanded.forEach { labelItem ->
            val bmp = renderPriceBarcodeLabelBitmap(labelItem, prefs)
            combined.write(buildEscPosRasterBytes(bmp))
        }
        sendRawEscPos(combined.toByteArray(), prefs)
    }

    fun renderDailyClosingReceiptBitmap(
        dateKey: String,
        salesCount: Int,
        totalSalesUsd: Double,
        totalCollectedUsd: Double,
        totalCreditAddedUsd: Double,
        totalExpensesUsd: Double,
        totalWithdrawalsUsd: Double,
        totalProfitUsd: Double,
        netCashInDrawerUsd: Double,
        exchangeRate: Double,
        includeProfit: Boolean,
        prefs: AppPreferences
    ): Bitmap {
        val width = prefs.printerPaperWidth.pixelWidth
        val pad = 14
        val contentWidth = width - pad * 2
        val is58 = prefs.printerPaperWidth == PaperWidthMm.MM_58
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 23f else 29f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 18.5f else 22.5f
            color = Color.BLACK
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = if (is58) 20f else 24f
            color = Color.BLACK
            isFakeBoldText = true
        }
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol
        val ds = prefs.digitStyle
        val header = "${prefs.storeName.ifBlank { "خردوات المامو" }}\nإقفال الصندوق اليومي\n$dateKey"
        val details = buildString {
            appendLine("عدد فواتير البيع: $salesCount")
            appendLine("إجمالي المبيعات: ${NumberFormatter.formatDualCurrency(totalSalesUsd, exchangeRate, ds, usdSym, localSym)}")
            appendLine("المحصّل نقداً: ${NumberFormatter.formatCurrency(totalCollectedUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            appendLine("مبيعات آجلة: ${NumberFormatter.formatCurrency(totalCreditAddedUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            appendLine("المصاريف اليومية: -${NumberFormatter.formatCurrency(totalExpensesUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            append("السحوبات الشخصية: -${NumberFormatter.formatCurrency(totalWithdrawalsUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            if (includeProfit) {
                append("\nإجمالي الربح اليوم: ${NumberFormatter.formatCurrency(totalProfitUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            }
        }
        val netLine = "صافي النقد بالصندوق:\n${NumberFormatter.formatDualCurrency(netCashInDrawerUsd, exchangeRate, ds, usdSym, localSym)}"

        val headerLayout = StaticLayout.Builder.obtain(header, 0, header.length, headerPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(4f, 1.1f).build()
        val bodyLayout = StaticLayout.Builder.obtain(details, 0, details.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(6f, 1.15f).build()
        val netLayout = StaticLayout.Builder.obtain(netLine, 0, netLine.length, boldPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(4f, 1.15f).build()

        val totalH = 20 + headerLayout.height + 16 + bodyLayout.height + 20 + netLayout.height + 36
        val bmp = createBitmap(width, totalH)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 2f }
        var y = 16f
        canvas.withTranslation(pad.toFloat(), y) { headerLayout.draw(this) }
        y += headerLayout.height + 10f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
        y += 10f
        canvas.withTranslation(pad.toFloat(), y) { bodyLayout.draw(this) }
        y += bodyLayout.height + 12f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
        y += 10f
        canvas.withTranslation(pad.toFloat(), y) { netLayout.draw(this) }
        return bmp
    }

    suspend fun printThermalDailyClosing(
        dateKey: String,
        salesCount: Int,
        totalSalesUsd: Double,
        totalCollectedUsd: Double,
        totalCreditAddedUsd: Double,
        totalExpensesUsd: Double,
        totalWithdrawalsUsd: Double,
        totalProfitUsd: Double,
        netCashInDrawerUsd: Double,
        exchangeRate: Double,
        includeProfit: Boolean,
        prefs: AppPreferences
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bmp = renderDailyClosingReceiptBitmap(
            dateKey = dateKey,
            salesCount = salesCount,
            totalSalesUsd = totalSalesUsd,
            totalCollectedUsd = totalCollectedUsd,
            totalCreditAddedUsd = totalCreditAddedUsd,
            totalExpensesUsd = totalExpensesUsd,
            totalWithdrawalsUsd = totalWithdrawalsUsd,
            totalProfitUsd = totalProfitUsd,
            netCashInDrawerUsd = netCashInDrawerUsd,
            exchangeRate = exchangeRate,
            includeProfit = includeProfit,
            prefs = prefs
        )
        sendRawEscPos(buildEscPosRasterBytes(bmp), prefs)
    }

    fun renderReturnReceiptBitmap(
        returnNumber: Long,
        isSaleReturn: Boolean,
        partyName: String,
        productName: String,
        quantity: Double,
        unitAmountUsd: Double,
        totalAmountUsd: Double,
        exchangeRate: Double,
        reason: String?,
        createdAtMillis: Long,
        userName: String,
        prefs: AppPreferences
    ): Bitmap {
        val width = prefs.printerPaperWidth.pixelWidth
        val pad = 16
        val contentWidth = width - pad * 2
        val ds = prefs.digitStyle
        val usdSym = prefs.usdCurrencySymbol
        val localSym = prefs.localCurrencySymbol

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 24f; color = Color.BLACK; isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 18f; color = Color.BLACK
        }
        val totalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface; textSize = 21f; color = Color.BLACK; isFakeBoldText = true
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; strokeWidth = 2f }

        val kindTitle = if (isSaleReturn) "إيصال مرتجع مبيع" else "إيصال مرتجع شراء"
        val partyLabel = if (isSaleReturn) "العميل" else "المورد"
        val header = "${prefs.storeName.ifBlank { "خردوات المامو" }}\n$kindTitle #$returnNumber\n${NumberFormatter.formatDateTime(createdAtMillis, ds)}"
        val body = buildString {
            appendLine("$partyLabel: ${partyName.ifBlank { "عام" }}")
            appendLine("الصنف: $productName")
            appendLine("الكمية المرتجعة: ${NumberFormatter.formatNumber(quantity, 2, ds)}")
            appendLine("سعر الوحدة: ${NumberFormatter.formatCurrency(unitAmountUsd, CurrencyCode.USD, ds, usdSym, localSym)}")
            if (!reason.isNullOrBlank()) appendLine("السبب: $reason")
            append("بواسطة: ${userName.ifBlank { "المدير" }}")
        }
        val totalLine = "قيمة المرتجع:\n${NumberFormatter.formatDualCurrency(totalAmountUsd, exchangeRate, ds, usdSym, localSym)}"

        val headerLayout = StaticLayout.Builder.obtain(header, 0, header.length, headerPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        val totalLayout = StaticLayout.Builder.obtain(totalLine, 0, totalLine.length, totalPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()

        val totalHeight = headerLayout.height + bodyLayout.height + totalLayout.height + 92
        val bmp = createBitmap(width, totalHeight)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        var y = 16f
        canvas.withTranslation(pad.toFloat(), y) { headerLayout.draw(this) }
        y += headerLayout.height + 12f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
        y += 10f
        canvas.withTranslation(pad.toFloat(), y) { bodyLayout.draw(this) }
        y += bodyLayout.height + 12f
        canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
        y += 10f
        canvas.withTranslation(pad.toFloat(), y) { totalLayout.draw(this) }
        return bmp
    }

    suspend fun printThermalReturnReceipt(
        ret: com.example.data.local.entity.ReturnEntity,
        prefs: AppPreferences
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bmp = renderReturnReceiptBitmap(
            returnNumber = ret.returnNumber,
            isSaleReturn = ret.returnType == "SALE_RETURN",
            partyName = ret.partyName,
            productName = ret.productName,
            quantity = ret.quantity,
            unitAmountUsd = ret.unitAmountUsd,
            totalAmountUsd = ret.totalAmountUsd,
            exchangeRate = ret.exchangeRateAtCreation,
            reason = ret.reason,
            createdAtMillis = ret.createdAt,
            userName = ret.userName,
            prefs = prefs
        )
        sendRawEscPos(buildEscPosRasterBytes(bmp), prefs)
    }

    suspend fun printTestPage(prefs: AppPreferences): Result<Unit> = withContext(Dispatchers.IO) {
        val width = prefs.printerPaperWidth.pixelWidth
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = invoiceTypeface
            textSize = 23f
            color = Color.BLACK
        }
        val sampleDual = NumberFormatter.formatDualCurrency(10.0, 13500.0, prefs.digitStyle, prefs.usdCurrencySymbol, prefs.localCurrencySymbol)
        val printerLabel = prefs.printerName.ifBlank { prefs.printerAddress.ifBlank { "الطابعة الحرارية" } }
        val msg = "${prefs.storeName}\n$printerLabel (${prefs.printerPaperWidth.mm}mm)\nاختبار الطباعة الحرارية بنجاح ✓\n$sampleDual"
        val layout = StaticLayout.Builder.obtain(msg, 0, msg.length, paint, width - 24)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val bmp = createBitmap(width, layout.height + 32)
        Canvas(bmp).apply {
            drawColor(Color.WHITE)
            translate(12f, 12f)
            layout.draw(this)
        }
        sendRawEscPos(buildEscPosRasterBytes(bmp), prefs)
    }

    internal fun parseWifiHostAndPort(address: String): Pair<String, Int> {
        val trimmed = address.trim()
        require(trimmed.isNotBlank()) { "يرجى إدخال عنوان IP للطابعة في الإعدادات" }
        val colonCount = trimmed.count { it == ':' }
        val host: String
        val port: Int
        if (colonCount == 1 && !trimmed.contains("[")) {
            val idx = trimmed.indexOf(':')
            host = trimmed.substring(0, idx).trim()
            val rawPort = trimmed.substring(idx + 1).trim()
            val parsedPort = rawPort.toIntOrNull()
            require(parsedPort != null && parsedPort in 1..65535) {
                "رقم منفذ الطابعة غير صالح (يجب أن يكون بين 1 و 65535)"
            }
            port = parsedPort
        } else {
            host = trimmed
            port = 9100
        }
        require(host.isNotBlank() && !host.any { it.isWhitespace() }) {
            "يرجى إدخال عنوان IP صالح للطابعة في الإعدادات"
        }
        return host to port
    }

    @SuppressLint("MissingPermission")
    private fun sendRawEscPos(payload: ByteArray, prefs: AppPreferences): Result<Unit> = runCatching {
        when (prefs.printerType) {
            PrinterConnectionType.WIFI -> {
                val (host, port) = parseWifiHostAndPort(prefs.printerAddress)
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 4000)
                    socket.getOutputStream().use { it.write(payload); it.flush() }
                }
            }
            PrinterConnectionType.BLUETOOTH -> {
                val btManager = context.getSystemService(BluetoothManager::class.java)
                val adapter = btManager?.adapter ?: error("البلوتوث غير مدعوم على هذا الجهاز")
                check(hasBluetoothConnectPermission()) { "يرجى منح صلاحية البلوتوث للاتصال بالطابعة" }
                check(adapter.isEnabled) { "يرجى تشغيل البلوتوث على الجهاز أولاً" }
                val address = prefs.printerAddress.trim()
                require(address.isNotBlank()) { "يرجى اختيار طابعة بلوتوث مقترنة من الإعدادات" }
                require(BluetoothAdapter.checkBluetoothAddress(address.uppercase())) { "عنوان MAC للبلوتوث غير صالح: $address" }

                if (hasBluetoothScanPermission()) {
                    runCatching { adapter.cancelDiscovery() }
                }
                val device = adapter.getRemoteDevice(address.uppercase())
                val socket = try {
                    device.createRfcommSocketToServiceRecord(sppUuid).also { it.connect() }
                } catch (_: IOException) {
                    device.createInsecureRfcommSocketToServiceRecord(sppUuid).also { it.connect() }
                }
                socket.use { sock ->
                    sock.outputStream.use { out ->
                        // Write in 1KB chunks for reliable buffer handling on offline portable thermal printers
                        val chunkSize = 1024
                        var offset = 0
                        while (offset < payload.size) {
                            val len = minOf(chunkSize, payload.size - offset)
                            out.write(payload, offset, len)
                            offset += len
                        }
                        out.flush()
                    }
                }
            }
            PrinterConnectionType.USB -> {
                val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                val device = usbManager.deviceList.values.firstOrNull()
                    ?: error("لا توجد طابعة USB متصلة")
                require(usbManager.hasPermission(device)) { "يرجى منح صلاحية USB للطابعة" }
                val iface = device.getInterface(0)
                val endpoint = (0 until iface.endpointCount)
                    .map { iface.getEndpoint(it) }
                    .firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
                    ?: error("تعذر العثور على منفذ الإخراج لطابعة USB")
                val conn = usbManager.openDevice(device) ?: error("تعذر فتح اتصال USB")
                try {
                    conn.claimInterface(iface, true)
                    conn.bulkTransfer(endpoint, payload, payload.size, 5000)
                } finally {
                    runCatching { conn.releaseInterface(iface) }
                    conn.close()
                }
            }
            PrinterConnectionType.ANDROID_PRINT -> {
                error("يرجى استخدام خيار طباعة A4 لطابعات النظام")
            }
        }
    }

    fun printA4ViaAndroidPrintService(
        activityContext: Context,
        invoice: SalesInvoiceEntity,
        items: List<SalesInvoiceItemEntity>,
        prefs: AppPreferences,
        customerPhone: String? = null,
        customerAddress: String? = null
    ) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = "فاتورة_${invoice.invoiceNumber}"
        var currentPdfFile: File? = null

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val media = newAttributes.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
                val targetW = ((media.widthMils * 72f) / 1000f).toInt().coerceAtLeast(300)
                val targetH = ((media.heightMils * 72f) / 1000f).toInt().coerceAtLeast(400)
                currentPdfFile = pdfGenerator.generateSalesInvoicePdf(
                    invoice = invoice,
                    items = items,
                    prefs = prefs,
                    customerPhone = customerPhone,
                    customerAddress = customerAddress,
                    pageWidth = targetW,
                    pageHeight = targetH
                )
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val pdf = currentPdfFile ?: pdfGenerator.generateSalesInvoicePdf(
                    invoice = invoice,
                    items = items,
                    prefs = prefs,
                    customerPhone = customerPhone,
                    customerAddress = customerAddress
                )
                try {
                    FileInputStream(pdf).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val defaultAttrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, defaultAttrs)
    }

    fun printPdfFile(activityContext: Context, pdfFile: File, jobName: String) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val defaultAttrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, defaultAttrs)
    }
}
