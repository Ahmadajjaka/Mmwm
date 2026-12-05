package com.example.core.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

interface OcrTextRecognizer {
    suspend fun recognizeText(bitmap: Bitmap): Result<String>
}

object OcrBitmapPreprocessor {

    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDimPx: Int = 2000): Bitmap? {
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
        if (degrees % 360 == 0) return source
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Scales image into ideal DPI range (~1400..2000px), converts to grayscale,
     * and stretches luminance contrast so Arabic diacritics, dots, and digits read cleanly.
     */
    fun preprocessForOcr(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val shortest = min(source.width, source.height).coerceAtLeast(1)
        val scale = when {
            shortest < 700 -> (1200f / shortest.toFloat()).coerceAtMost(2.5f)
            longest > 2100 -> 1900f / longest.toFloat()
            else -> 1f
        }
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)

        val resized = if (scale != 1f) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }

        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // 1. Grayscale conversion + 1.55x contrast stretch
        val saturation = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.55f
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
        canvas.drawBitmap(resized, 0f, 0f, paint)
        if (resized !== source) {
            resized.recycle()
        }
        return out
    }
}

class OfflineOcrEngine(
    private val context: Context
) : OcrTextRecognizer {

    private val setupMutex = Mutex()
    private val tessBaseRoot: File
        get() = File(context.filesDir, "tesseract")

    private suspend fun ensureTrainedDataReady(): File = withContext(Dispatchers.IO) {
        setupMutex.withLock {
            val root = tessBaseRoot
            val tessDir = File(root, "tessdata")
            if (!tessDir.exists()) tessDir.mkdirs()

            for (langFile in listOf("ara.traineddata", "eng.traineddata")) {
                val outFile = File(tessDir, langFile)
                if (!outFile.exists() || outFile.length() == 0L) {
                    context.assets.open("tessdata/$langFile").use { input ->
                        outFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
            root
        }
    }

    override suspend fun recognizeText(bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        var prepared: Bitmap? = null
        var api: TessBaseAPI? = null
        try {
            val root = ensureTrainedDataReady()
            prepared = withContext(Dispatchers.Default) {
                OcrBitmapPreprocessor.preprocessForOcr(bitmap)
            }
            api = TessBaseAPI()
            val initialized = api.init(root.absolutePath, "ara+eng")
            if (!initialized) {
                return@withContext Result.failure(IllegalStateException("تعذر تهيئة محرك قراءة النصوص المحلي (tessdata)"))
            }
            api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            api.setImage(prepared)
            val text = api.utF8Text.orEmpty().trim()
            if (text.isBlank()) {
                Result.failure(IllegalStateException("لم يتم العثور على نص واضح في الصورة. قرّب الكاميرا وأعد المحاولة في إضاءة جيدة."))
            } else {
                Result.success(text)
            }
        } catch (t: Throwable) {
            Result.failure(
                IllegalStateException("تعذر تشغيل محرك OCR المحلي: ${t.localizedMessage ?: t.javaClass.simpleName}", t)
            )
        } finally {
            runCatching { api?.recycle() }
            if (prepared != null && prepared !== bitmap) {
                runCatching { prepared.recycle() }
            }
        }
    }
}
