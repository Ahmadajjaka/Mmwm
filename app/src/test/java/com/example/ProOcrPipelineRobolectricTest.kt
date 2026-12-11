package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.core.ocr.NormalizedCropRect
import com.example.core.ocr.OcrBitmapPreprocessor
import com.example.core.ocr.OcrDocumentParser
import com.example.core.ocr.OcrLayoutLine
import com.example.core.ocr.OcrLayoutReconstructor
import com.example.core.ocr.OcrRecognitionOutput
import com.example.core.ocr.OcrScanTarget
import com.example.core.ocr.OcrTextRecognizer
import com.example.core.ocr.OfflineOcrEngine
import com.example.core.ocr.ParsedOcrResult
import com.example.domain.model.CurrencyCode
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.theme.MamoAccountingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProOcrPipelineRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `cropAndRotateBitmap crops normalized bounds and rotates dimensions cleanly`() {
        val src = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val crop = NormalizedCropRect(left = 0.25f, top = 0.1f, right = 0.75f, bottom = 0.9f)
        val out = OcrBitmapPreprocessor.cropAndRotateBitmap(
            source = src,
            cropRect = crop,
            rotationDegrees = 90
        )
        // Rotated 400x200 -> 200x400; cropped 50% width (100px) x 80% height (320px)
        assertEquals(100, out.width)
        assertEquals(320, out.height)
        out.recycle()
        src.recycle()
    }

    @Test
    fun `preprocessAdaptiveBinaryForOcr removes uneven shadow and pads white margins`() {
        val w = 1200
        val h = 900
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val color = when {
                    x in 720 until 1020 && y in 360 until 480 -> Color.rgb(35, 35, 35)
                    x >= 600 -> Color.rgb(140, 140, 140)
                    else -> Color.rgb(245, 245, 245)
                }
                pixels[y * w + x] = color
            }
        }
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }

        val binary = OcrBitmapPreprocessor.preprocessAdaptiveBinaryForOcr(src)
        assertTrue("Expected white quiet-zone padding around bitmap", binary.width > src.width)
        assertTrue(binary.height > src.height)

        // Corner margin pixel must be pure white
        assertEquals(Color.WHITE, binary.getPixel(4, 4))

        // At 1200x900 scale is 1.0, so padding is exactly (binary.width - src.width) / 2
        val padX = (binary.width - src.width) / 2
        val padY = (binary.height - src.height) / 2
        assertEquals(Color.BLACK, binary.getPixel(padX + 860, padY + 420))
        assertEquals(Color.WHITE, binary.getPixel(padX + 680, padY + 140))

        binary.recycle()
        src.recycle()
    }

    @Test
    fun `layout reconstructor groups same-row columns in RTL Arabic order and drops border junk`() {
        val rawTokens = listOf(
            // Second row (y ~ 110..145) fed out of order
            OcrLayoutLine(text = "24.75 $", left = 40, top = 112, right = 140, bottom = 144, confidence = 89f),
            OcrLayoutLine(text = "|", left = 2, top = 110, right = 8, bottom = 146, confidence = 30f),
            // First row (y ~ 30..65)
            OcrLayoutLine(text = "| دهان بلاستيك أبيض |", left = 220, top = 32, right = 500, bottom = 66, confidence = 92f),
            OcrLayoutLine(text = "الكمية: 10 سطل", left = 260, top = 110, right = 510, bottom = 146, confidence = 88f),
            // Low-confidence stray symbol noise
            OcrLayoutLine(text = "~", left = 10, top = 200, right = 18, bottom = 210, confidence = 4f)
        )

        val ordered = OcrLayoutReconstructor.reconstructLines(rawTokens)
        assertEquals(2, ordered.size)
        assertEquals("دهان بلاستيك أبيض", ordered[0])
        // RTL Arabic row puts the Arabic column before the left-side price column
        assertTrue(ordered[1].startsWith("الكمية: 10 سطل"))
        assertTrue(ordered[1].contains("24.75 $"))
    }

    @Test
    fun `OcrDocumentParser cleans OCR noise, prioritizes pixel barcode, and scores passes`() {
        val noisyInvoice = """
            | اسم الصنف: قفل باب نحاسي |
            SKU: LCK-88
            الكمية: ٦ قطعة
            سعر الشراء: 12.5O $
            سعر المبيع: 18.O0 U S D
            الإجمالي: 108,000 ل . س
        """.trimIndent()

        val parsed = OcrDocumentParser.parse(
            rawText = noisyInvoice,
            target = OcrScanTarget.PRODUCT,
            detectedBarcodes = listOf("6291000445512"),
            confidencePercent = 91
        )

        assertTrue(parsed.detectedBarcodeFromPixels)
        assertEquals("6291000445512", parsed.suggestedBarcode)
        assertEquals("LCK-88", parsed.suggestedSku)
        assertEquals("قفل باب نحاسي", parsed.suggestedTitle)
        assertEquals("قطعة", parsed.suggestedUnit)
        assertEquals(6.0, parsed.suggestedQuantity!!, 0.01)
        assertEquals(12.5, parsed.suggestedPurchasePrice!!, 0.01)
        assertEquals(18.0, parsed.suggestedRetailPrice!!, 0.01)
        assertEquals(CurrencyCode.USD, parsed.suggestedCurrency)
        assertEquals(91, parsed.confidencePercent)
        assertFalse(parsed.normalizedText.contains("ل . س"))

        val cleanScore = OfflineOcrEngine.scoreRecognitionPass(
            text = parsed.normalizedText,
            orderedLines = parsed.orderedLines,
            meanConfidence = 91
        )
        val junkScore = OfflineOcrEngine.scoreRecognitionPass(
            text = "~~~ ||| _ ^ a",
            orderedLines = listOf("~~~ ||| _ ^ a"),
            meanConfidence = 28
        )
        assertTrue(cleanScore > junkScore + 40.0)
    }

    @Test
    fun `OfflineOcrScannerDialog supports crop rotate, structured editable fields, and apply`() {
        val fakeBitmap = Bitmap.createBitmap(300, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.LTGRAY)
        }
        val fakeRecognizer = object : OcrTextRecognizer {
            override suspend fun recognizeText(bitmap: Bitmap): Result<String> = Result.success("")

            override suspend fun recognizeStructured(
                bitmap: Bitmap,
                enhanceContrast: Boolean
            ): Result<OcrRecognitionOutput> {
                return Result.success(
                    OcrRecognitionOutput(
                        text = "اسم الصنف: مطرقة فولاذية\nالكمية: 5 قطعة\nسعر الشراء: 8 $\nسعر المبيع: 11.5 $",
                        orderedLines = listOf(
                            "اسم الصنف: مطرقة فولاذية",
                            "الكمية: 5 قطعة",
                            "سعر الشراء: 8 $",
                            "سعر المبيع: 11.5 $"
                        ),
                        confidencePercent = 92,
                        detectedBarcodes = listOf("6299876543210"),
                        winningPassLabel = "adaptive_auto"
                    )
                )
            }
        }

        var appliedResult: ParsedOcrResult? = null
        composeRule.setContent {
            MamoAccountingTheme {
                OfflineOcrScannerDialog(
                    target = OcrScanTarget.PRODUCT,
                    onApplyResult = { parsed, _ -> appliedResult = parsed },
                    onDismiss = {},
                    recognizer = fakeRecognizer,
                    initialCapturedBitmap = fakeBitmap
                )
            }
        }

        // Crop & Rotate stage is active immediately
        composeRule.onNodeWithTag("ocr_rotate_right_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("ocr_crop_preset_receipt").performScrollTo().performClick()
        composeRule.onNodeWithTag("ocr_scan_cropped_btn").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("ocr_confidence_banner").fetchSemanticsNodes().isNotEmpty()
        }

        // Structured Review stage shows confidence, barcode, and editable fields
        composeRule.onNodeWithTag("ocr_confidence_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_field_title").performScrollTo().assertTextContains("مطرقة فولاذية")
        composeRule.onNodeWithTag("ocr_field_barcode").performScrollTo().assertTextContains("6299876543210")
        composeRule.onNodeWithTag("ocr_extracted_text_input").performScrollTo().assertIsDisplayed()

        // Edit fields directly before confirming
        composeRule.onNodeWithTag("ocr_field_title").performScrollTo().performTextReplacement("مطرقة فولاذية ثقيلة")
        composeRule.onNodeWithTag("ocr_field_retail_price").performScrollTo().performTextReplacement("13.25")
        composeRule.onNodeWithTag("ocr_currency_syp_chip").performScrollTo().performClick()

        composeRule.onNodeWithTag("ocr_apply_result_btn").performClick()
        composeRule.waitForIdle()

        val applied = requireNotNull(appliedResult)
        assertEquals("مطرقة فولاذية ثقيلة", applied.suggestedTitle)
        assertEquals("6299876543210", applied.suggestedBarcode)
        assertEquals(5.0, applied.suggestedQuantity!!, 0.01)
        assertEquals(8.0, applied.suggestedPurchasePrice!!, 0.01)
        assertEquals(13.25, applied.suggestedRetailPrice!!, 0.01)
        assertEquals(CurrencyCode.SYP, applied.suggestedCurrency)

        fakeBitmap.recycle()
    }
}
