package com.example.core.printing

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

data class QrLabelPrintItem(
    val productId: String = "",
    val productName: String,
    val internalCode: String,
    val copies: Int = 1
)

/**
 * Generates offline QR payloads and bitmaps for internal product/shelf labels.
 * STRICT RULE: Never embed prices inside QR payloads or sticker labels so prices
 * always stay authoritative inside SQLite even when updated later.
 */
object QrCodeGenerator {

    const val PAYLOAD_PREFIX = "MAMO|CODE|"

    fun buildPayload(internalCode: String): String {
        val clean = internalCode.trim()
        require(clean.isNotEmpty()) { "الكود الداخلي للصنف فارغ" }
        return "$PAYLOAD_PREFIX$clean"
    }

    fun extractLookupCode(rawScan: String): String {
        val trimmed = rawScan.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith(PAYLOAD_PREFIX, ignoreCase = true)) {
            trimmed.substring(PAYLOAD_PREFIX.length).trim()
        } else {
            trimmed
        }
    }

    fun generateQrBitmap(internalCode: String, sizePx: Int = 320): Bitmap {
        val safeSize = sizePx.coerceIn(96, 1024)
        val payload = buildPayload(internalCode)
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1
        )
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, safeSize, safeSize, hints)
        val pixels = IntArray(safeSize * safeSize)
        for (y in 0 until safeSize) {
            val rowOffset = y * safeSize
            for (x in 0 until safeSize) {
                pixels[rowOffset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, safeSize, 0, 0, safeSize, safeSize)
        }
    }
}
