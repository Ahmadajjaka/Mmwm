package com.example.core.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized crop rectangle in `[0f..1f]` relative to the upright displayed bitmap.
 */
data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    fun normalized(minSpan: Float = 0.08f): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f - minSpan)
        val t = top.coerceIn(0f, 1f - minSpan)
        val r = right.coerceIn(l + minSpan, 1f)
        val b = bottom.coerceIn(t + minSpan, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    val isFullFrame: Boolean
        get() = left <= 0.01f && top <= 0.01f && right >= 0.99f && bottom >= 0.99f

    companion object {
        val FULL = NormalizedCropRect(0f, 0f, 1f, 1f)
        val RECEIPT_STRIP = NormalizedCropRect(0.08f, 0.06f, 0.92f, 0.94f)
        val PRODUCT_LABEL = NormalizedCropRect(0.06f, 0.16f, 0.94f, 0.84f)
    }
}

data class OcrLayoutLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Float
)

object OcrLayoutReconstructor {

    private val arabicCharRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")
    private val readableCharRegex = Regex("[\\p{L}\\p{N}]")
    private val strayEdgeChars = charArrayOf('|', '¦', '│', '┃', '┌', '┐', '└', '┘', '─', '━', '~', '^', '_')

    fun reconstructLines(rawLines: List<OcrLayoutLine>): List<String> {
        val cleanedTokens = rawLines.mapNotNull { token ->
            val sanitized = cleanLineSegment(token.text)
            if (sanitized.isBlank()) return@mapNotNull null
            if (!readableCharRegex.containsMatchIn(sanitized)) return@mapNotNull null
            if (token.confidence in 0.1f..7f && sanitized.length <= 2) return@mapNotNull null
            token.copy(text = sanitized)
        }
        if (cleanedTokens.isEmpty()) return emptyList()

        val heights = cleanedTokens.map { (it.bottom - it.top).coerceAtLeast(10) }.sorted()
        val medianHeight = heights[heights.size / 2].toFloat().coerceAtLeast(14f)
        val rowThreshold = medianHeight * 0.58f

        val sortedByTop = cleanedTokens.sortedBy { (it.top + it.bottom) * 0.5f }
        val rows = mutableListOf<MutableList<OcrLayoutLine>>()

        for (item in sortedByTop) {
            val itemCenterY = (item.top + item.bottom) * 0.5f
            val matchingRow = rows.lastOrNull()?.takeIf { row ->
                val rowCenterY = row.map { (it.top + it.bottom) * 0.5f }.average().toFloat()
                val verticalOverlap = min(item.bottom, row.maxOf { it.bottom }) - max(item.top, row.minOf { it.top })
                abs(itemCenterY - rowCenterY) <= rowThreshold || verticalOverlap >= medianHeight * 0.45f
            }
            if (matchingRow != null) {
                matchingRow += item
            } else {
                rows += mutableListOf(item)
            }
        }

        val resultLines = mutableListOf<String>()
        for (row in rows) {
            if (row.size == 1) {
                resultLines += row.first().text
                continue
            }
            val rowHasArabic = row.any { arabicCharRegex.containsMatchIn(it.text) }
            val ordered = if (rowHasArabic) {
                row.sortedByDescending { it.right }
            } else {
                row.sortedBy { it.left }
            }

            val joined = StringBuilder()
            for (idx in ordered.indices) {
                val cur = ordered[idx]
                if (idx > 0) {
                    val prev = ordered[idx - 1]
                    val horizontalGap = if (rowHasArabic) {
                        prev.left - cur.right
                    } else {
                        cur.left - prev.right
                    }
                    if (horizontalGap > medianHeight * 1.4f) {
                        joined.append(" | ")
                    } else {
                        joined.append(' ')
                    }
                }
                joined.append(cur.text)
            }
            val lineText = joined.toString().replace(Regex("\\s+"), " ").trim()
            if (lineText.isNotBlank()) {
                resultLines += lineText
            }
        }
        return resultLines
    }

    fun formatCleanText(lines: List<String>): String {
        val cleaned = lines.mapNotNull { line ->
            val clean = cleanLineSegment(line)
            if (clean.isBlank()) null else clean
        }
        return cleaned.joinToString("\n")
    }

    fun cleanLineSegment(input: String): String {
        var s = input
            .replace("\u200B", "")
            .replace("\uFEFF", "")
            .replace("\t", " ")
            .trim()
        while (s.isNotEmpty() && s.first() in strayEdgeChars) {
            s = s.drop(1).trimStart()
        }
        while (s.isNotEmpty() && s.last() in strayEdgeChars) {
            s = s.dropLast(1).trimEnd()
        }
        return s.replace(Regex("[ ]{2,}"), " ").trim()
    }
}

object OcrBitmapPreprocessor {

    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDimPx: Int = 2200): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var inSampleSize = 1
        while (max(origW / inSampleSize, origH / inSampleSize) > maxDimPx * 2) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val rotationDegrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { exifStream ->
                when (
                    ExifInterface(exifStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)

        return if (rotationDegrees != 0) {
            val rotated = rotateBitmap(decoded, rotationDegrees)
            if (rotated !== decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }
    }

    fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val normalizedDeg = ((degrees % 360) + 360) % 360
        if (normalizedDeg == 0) return source
        val matrix = Matrix().apply { postRotate(normalizedDeg.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun cropNormalized(source: Bitmap, cropRect: NormalizedCropRect): Bitmap {
        val norm = cropRect.normalized()
        if (norm.isFullFrame) return source
        val x = (norm.left * source.width).roundToInt().coerceIn(0, source.width - 1)
        val y = (norm.top * source.height).roundToInt().coerceIn(0, source.height - 1)
        val w = ((norm.right - norm.left) * source.width).roundToInt().coerceIn(1, source.width - x)
        val h = ((norm.bottom - norm.top) * source.height).roundToInt().coerceIn(1, source.height - y)
        return Bitmap.createBitmap(source, x, y, w, h)
    }

    fun cropAndRotateBitmap(
        source: Bitmap,
        cropRect: NormalizedCropRect,
        rotationDegrees: Int
    ): Bitmap {
        val rotated = rotateBitmap(source, rotationDegrees)
        val cropped = cropNormalized(rotated, cropRect)
        if (rotated !== source && cropped !== rotated) {
            rotated.recycle()
        }
        return cropped
    }

    /**
     * Produces a DPI-normalized, sharpened grayscale image with a white quiet-zone border
     * so Tesseract detects line edges and Arabic dots/diacritics accurately.
     */
    @JvmOverloads
    fun preprocessForOcr(source: Bitmap, enhanceContrast: Boolean = true): Bitmap {
        val scaled = scaleToIdealOcrRange(source)
        val w = scaled.width
        val h = scaled.height

        val gray = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(gray)

        val saturation = ColorMatrix().apply { setSaturation(0f) }
        val contrast = if (enhanceContrast) 1.48f else 1.15f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        saturation.postConcat(contrastMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(saturation)
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled !== source) scaled.recycle()

        val sharpened = if (enhanceContrast) {
            applyMildUnsharpMask(gray, amount = 0.42f).also {
                if (it !== gray) gray.recycle()
            }
        } else {
            gray
        }

        val padded = addWhiteMarginPadding(sharpened)
        if (padded !== sharpened) sharpened.recycle()
        return padded
    }

    /**
     * Generates a shadow-resistant Bradley-Roth adaptive binary image with white quiet-zone padding,
     * ideal for receipts, cardboard labels, and uneven store lighting.
     */
    fun preprocessAdaptiveBinaryForOcr(source: Bitmap): Bitmap {
        val scaled = scaleToIdealOcrRange(source)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()

        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (77 * r + 150 * g + 29 * b) ushr 8
        }

        // Integral image for O(1) local mean calculation
        val integral = LongArray((w + 1) * (h + 1))
        val stride = w + 1
        for (y in 0 until h) {
            var rowSum = 0L
            val rowOff = y * w
            val intRow = (y + 1) * stride
            val prevIntRow = y * stride
            for (x in 0 until w) {
                rowSum += luma[rowOff + x]
                integral[intRow + x + 1] = integral[prevIntRow + x + 1] + rowSum
            }
        }

        val radius = max(12, min(w, h) / 34).coerceAtMost(42)
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = (y - radius).coerceAtLeast(0)
            val y2 = (y + radius).coerceAtMost(h - 1)
            val rowOff = y * w
            for (x in 0 until w) {
                val x1 = (x - radius).coerceAtLeast(0)
                val x2 = (x + radius).coerceAtMost(w - 1)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[(y2 + 1) * stride + (x2 + 1)] -
                    integral[y1 * stride + (x2 + 1)] -
                    integral[(y2 + 1) * stride + x1] +
                    integral[y1 * stride + x1]
                val localMean = sum.toFloat() / count.toFloat()
                val px = luma[rowOff + x]
                val isInk = (px < localMean * 0.87f && px < 228) || (px <= 68 && localMean <= 115f)
                outPixels[rowOff + x] = if (isInk) Color.BLACK else Color.WHITE
            }
        }

        val binary = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        binary.setPixels(outPixels, 0, w, 0, 0, w, h)
        val padded = addWhiteMarginPadding(binary)
        if (padded !== binary) binary.recycle()
        return padded
    }

    fun addWhiteMarginPadding(source: Bitmap, marginPx: Int? = null): Bitmap {
        val margin = marginPx ?: max(24, (min(source.width, source.height) * 0.04f).roundToInt()).coerceAtMost(48)
        val out = Bitmap.createBitmap(
            source.width + margin * 2,
            source.height + margin * 2,
            Bitmap.Config.ARGB_8888
        )
        out.eraseColor(Color.WHITE)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, margin.toFloat(), margin.toFloat(), null)
        return out
    }

    private fun scaleToIdealOcrRange(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val shortest = min(source.width, source.height).coerceAtLeast(1)
        val scale = when {
            shortest < 900 -> (1350f / shortest.toFloat()).coerceAtMost(2.6f)
            longest > 2200 -> 2000f / longest.toFloat()
            else -> 1f
        }
        if (scale == 1f) return source
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun applyMildUnsharpMask(grayBitmap: Bitmap, amount: Float): Bitmap {
        val w = grayBitmap.width
        val h = grayBitmap.height
        if (w < 8 || h < 8) return grayBitmap

        val pixels = IntArray(w * h)
        grayBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            luma[i] = pixels[i] and 0xFF
        }

        val sharpened = IntArray(w * h)
        for (y in 0 until h) {
            val yUp = (y - 1).coerceAtLeast(0)
            val yDn = (y + 1).coerceAtMost(h - 1)
            val row = y * w
            val rowUp = yUp * w
            val rowDn = yDn * w
            for (x in 0 until w) {
                val xL = (x - 1).coerceAtLeast(0)
                val xR = (x + 1).coerceAtMost(w - 1)
                val center = luma[row + x]
                val avgBlur = (
                    luma[rowUp + xL] + luma[rowUp + x] + luma[rowUp + xR] +
                        luma[row + xL] + center + luma[row + xR] +
                        luma[rowDn + xL] + luma[rowDn + x] + luma[rowDn + xR]
                    ) / 9f
                val outV = (center + amount * (center - avgBlur)).roundToInt().coerceIn(0, 255)
                sharpened[row + x] = Color.rgb(outV, outV, outV)
            }
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(sharpened, 0, w, 0, 0, w, h)
        return result
    }
}
