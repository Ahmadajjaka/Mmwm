package com.example.core.ocr

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

data class OcrRecognitionOutput(
    val text: String,
    val orderedLines: List<String>,
    val confidencePercent: Int,
    val detectedBarcodes: List<String> = emptyList(),
    val winningPassLabel: String = "",
    val usingHighAccuracyModel: Boolean = false
)

interface OcrTextRecognizer {
    suspend fun recognizeText(bitmap: Bitmap): Result<String>

    suspend fun recognizeStructured(
        bitmap: Bitmap,
        enhanceContrast: Boolean = true
    ): Result<OcrRecognitionOutput> {
        return recognizeText(bitmap).map { text ->
            val lines = text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
            OcrRecognitionOutput(
                text = OcrLayoutReconstructor.formatCleanText(lines),
                orderedLines = lines,
                confidencePercent = if (lines.isEmpty()) 0 else 80
            )
        }
    }
}

internal data class OcrPassCandidate(
    val label: String,
    val text: String,
    val orderedLines: List<String>,
    val meanConfidence: Int,
    val qualityScore: Double
)

class OfflineOcrEngine(
    private val context: Context
) : OcrTextRecognizer {

    private val setupMutex = Mutex()
    private val tessBaseRoot: File
        get() = File(context.filesDir, "tesseract")

    private suspend fun ensureBundledTrainedDataReady(): File = withContext(Dispatchers.IO) {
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

    private suspend fun resolveActiveTrainedDataRoot(): Pair<File, Boolean> {
        return if (HighAccuracyOcrModelManager.isHighAccuracyActive(context)) {
            HighAccuracyOcrModelManager.tessBestRootDir(context) to true
        } else {
            ensureBundledTrainedDataReady() to false
        }
    }

    override suspend fun recognizeText(bitmap: Bitmap): Result<String> {
        return recognizeStructured(bitmap, enhanceContrast = true).map { it.text }
    }

    override suspend fun recognizeStructured(
        bitmap: Bitmap,
        enhanceContrast: Boolean
    ): Result<OcrRecognitionOutput> = withContext(Dispatchers.IO) {
        var grayPrepared: Bitmap? = null
        var binaryPrepared: Bitmap? = null
        var api: TessBaseAPI? = null
        try {
            val (initialRoot, initiallyBest) = resolveActiveTrainedDataRoot()
            val detectedBarcodes = detectBarcodesOffline(bitmap)

            val preparedPair = withContext(Dispatchers.Default) {
                val gray = OcrBitmapPreprocessor.preprocessForOcr(bitmap, enhanceContrast)
                val binary = OcrBitmapPreprocessor.preprocessAdaptiveBinaryForOcr(bitmap)
                gray to binary
            }
            grayPrepared = preparedPair.first
            binaryPrepared = preparedPair.second

            api = TessBaseAPI()
            var activeBest = initiallyBest
            var initialized = api.init(initialRoot.absolutePath, "ara+eng")
            if (!initialized && initiallyBest) {
                runCatching { api.recycle() }
                api = TessBaseAPI()
                val fallbackRoot = ensureBundledTrainedDataReady()
                initialized = api.init(fallbackRoot.absolutePath, "ara+eng")
                activeBest = false
            }
            if (!initialized) {
                return@withContext if (detectedBarcodes.isNotEmpty()) {
                    val code = detectedBarcodes.first()
                    Result.success(
                        OcrRecognitionOutput(
                            text = code,
                            orderedLines = listOf(code),
                            confidencePercent = 95,
                            detectedBarcodes = detectedBarcodes,
                            winningPassLabel = "barcode_only"
                        )
                    )
                } else {
                    Result.failure(IllegalStateException("تعذر تهيئة محرك قراءة النصوص المحلي (tessdata)"))
                }
            }

            api.setVariable("preserve_interword_spaces", "1")
            api.setVariable("user_defined_dpi", "300")

            val candidates = mutableListOf<OcrPassCandidate>()
            candidates += runTesseractPass(
                api = api,
                image = grayPrepared,
                psmMode = TessBaseAPI.PageSegMode.PSM_AUTO,
                label = "gray_auto"
            )
            candidates += runTesseractPass(
                api = api,
                image = binaryPrepared,
                psmMode = TessBaseAPI.PageSegMode.PSM_AUTO,
                label = "adaptive_auto"
            )

            val bestSoFar = candidates.maxByOrNull { it.qualityScore }
            val readableCount = bestSoFar?.text?.count { it.isLetterOrDigit() } ?: 0
            if (bestSoFar == null || bestSoFar.qualityScore < 68.0 || readableCount < 16) {
                candidates += runTesseractPass(
                    api = api,
                    image = binaryPrepared,
                    psmMode = TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT,
                    label = "adaptive_sparse"
                )
                candidates += runTesseractPass(
                    api = api,
                    image = grayPrepared,
                    psmMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK,
                    label = "gray_block"
                )
            }

            val best = candidates
                .filter { it.text.isNotBlank() }
                .maxByOrNull { it.qualityScore }

            if (best == null || best.text.isBlank()) {
                if (detectedBarcodes.isNotEmpty()) {
                    val primaryBarcode = detectedBarcodes.first()
                    Result.success(
                        OcrRecognitionOutput(
                            text = primaryBarcode,
                            orderedLines = detectedBarcodes,
                            confidencePercent = 95,
                            detectedBarcodes = detectedBarcodes,
                            winningPassLabel = "barcode_only"
                        )
                    )
                } else {
                    Result.failure(
                        IllegalStateException("لم يتم العثور على نص واضح في الصورة. تأكد من قص النص جيداً وتوفر إضاءة واضحة.")
                    )
                }
            } else {
                Result.success(
                    OcrRecognitionOutput(
                        text = best.text,
                        orderedLines = best.orderedLines,
                        confidencePercent = best.meanConfidence.coerceIn(0, 100),
                        detectedBarcodes = detectedBarcodes,
                        winningPassLabel = if (activeBest) "best_${best.label}" else best.label,
                        usingHighAccuracyModel = activeBest
                    )
                )
            }
        } catch (t: Throwable) {
            Result.failure(
                IllegalStateException("تعذر تشغيل محرك OCR المحلي: ${t.localizedMessage ?: t.javaClass.simpleName}", t)
            )
        } finally {
            runCatching { api?.recycle() }
            if (grayPrepared != null && grayPrepared !== bitmap) {
                runCatching { grayPrepared.recycle() }
            }
            if (binaryPrepared != null && binaryPrepared !== bitmap) {
                runCatching { binaryPrepared.recycle() }
            }
        }
    }

    private fun runTesseractPass(
        api: TessBaseAPI,
        image: Bitmap,
        psmMode: Int,
        label: String
    ): OcrPassCandidate {
        api.pageSegMode = psmMode
        api.setImage(image)
        val rawFallbackText = api.utF8Text.orEmpty().trim()
        val meanConf = runCatching { api.meanConfidence() }.getOrDefault(0).coerceIn(0, 100)

        val layoutLines = mutableListOf<OcrLayoutLine>()
        val iterator = runCatching { api.resultIterator }.getOrNull()
        if (iterator != null) {
            try {
                iterator.begin()
                var guard = 0
                do {
                    guard++
                    val lineText = runCatching {
                        iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                    }.getOrNull().orEmpty().trim()
                    val rect = runCatching {
                        iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                    }.getOrNull()
                    val conf = runCatching {
                        iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                    }.getOrDefault(meanConf.toFloat())
                    if (lineText.isNotBlank() && rect != null) {
                        layoutLines += OcrLayoutLine(
                            text = lineText,
                            left = rect.left,
                            top = rect.top,
                            right = rect.right,
                            bottom = rect.bottom,
                            confidence = conf
                        )
                    }
                } while (guard < 500 && iterator.next(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE))
            } finally {
                runCatching { iterator.delete() }
            }
        }

        val orderedLines = if (layoutLines.isNotEmpty()) {
            OcrLayoutReconstructor.reconstructLines(layoutLines)
        } else {
            rawFallbackText
                .lineSequence()
                .map { OcrLayoutReconstructor.cleanLineSegment(it) }
                .filter { it.isNotBlank() }
                .toList()
        }

        val formatted = OcrLayoutReconstructor.formatCleanText(orderedLines)
        val score = scoreRecognitionPass(formatted, orderedLines, meanConf)
        return OcrPassCandidate(
            label = label,
            text = formatted,
            orderedLines = orderedLines,
            meanConfidence = meanConf,
            qualityScore = score
        )
    }

    private suspend fun detectBarcodesOffline(bitmap: Bitmap): List<String> {
        val mlKitCodes = detectWithMlKit(bitmap)
        if (mlKitCodes.isNotEmpty()) return mlKitCodes
        return detectWithZxingFallback(bitmap)
    }

    private suspend fun detectWithMlKit(bitmap: Bitmap): List<String> {
        val scanner = runCatching { BarcodeScanning.getClient() }.getOrNull() ?: return emptyList()
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            suspendCancellableCoroutine { cont ->
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val values = barcodes
                            .mapNotNull { it.rawValue?.trim() }
                            .filter { it.isNotBlank() }
                            .distinct()
                        if (cont.isActive) cont.resume(values)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { scanner.close() }
        }
    }

    private fun detectWithZxingFallback(bitmap: Bitmap): List<String> {
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.TRY_HARDER to true,
                    DecodeHintType.POSSIBLE_FORMATS to listOf(
                        BarcodeFormat.EAN_13,
                        BarcodeFormat.EAN_8,
                        BarcodeFormat.UPC_A,
                        BarcodeFormat.UPC_E,
                        BarcodeFormat.CODE_128,
                        BarcodeFormat.CODE_39,
                        BarcodeFormat.ITF,
                        BarcodeFormat.QR_CODE
                    )
                )
            )
        }
        val longest = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scaled = if (longest > 1000) {
            val scale = 1000f / longest.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        try {
            val direct = decodeSingleZxing(reader, scaled)
            if (direct != null) return listOf(direct)
            val rotated = OcrBitmapPreprocessor.rotateBitmap(scaled, 90)
            return try {
                val rotCode = decodeSingleZxing(reader, rotated)
                if (rotCode != null) listOf(rotCode) else emptyList()
            } finally {
                if (rotated !== scaled) rotated.recycle()
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun decodeSingleZxing(reader: MultiFormatReader, bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        return runCatching { reader.decodeWithState(binary).text?.trim() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    companion object {
        internal fun scoreRecognitionPass(
            text: String,
            orderedLines: List<String>,
            meanConfidence: Int
        ): Double {
            if (text.isBlank()) return 0.0
            val totalChars = text.count { !it.isWhitespace() }.coerceAtLeast(1)
            val readableChars = text.count { it.isLetterOrDigit() }
            val arabicOrLatinLetters = text.count { it.isLetter() }
            val symbolNoise = text.count { it in setOf('~', '^', '|', '¦', '_', '`', '\\', '§') }

            val readableRatio = readableChars.toDouble() / totalChars.toDouble()
            val lengthBonus = (readableChars.coerceAtMost(140) / 140.0) * 18.0
            val letterBonus = (arabicOrLatinLetters.coerceAtMost(60) / 60.0) * 8.0
            val lineBonus = orderedLines.size.coerceAtMost(8) * 1.5
            val noisePenalty = symbolNoise * 3.5

            return (meanConfidence * 0.72) + (readableRatio * 18.0) + lengthBonus + letterBonus + lineBonus - noisePenalty
        }
    }
}
