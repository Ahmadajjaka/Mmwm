package com.example.core.ocr

import com.example.domain.model.CurrencyCode
import com.example.domain.model.SupportedProductUnits

enum class OcrScanTarget(val titleAr: String, val hintAr: String) {
    PRODUCT(
        titleAr = "مسح بطاقة صنف / سعر (OCR محلي)",
        hintAr = "صوّر ملصق الصنف أو قائمة الأسعار ثم قصّ النص لاستخراج الاسم والكود والباركود والكمية والسعر بدون إنترنت."
    ),
    PURCHASE_INVOICE(
        titleAr = "مسح فاتورة شراء (OCR محلي)",
        hintAr = "صوّر فاتورة المورّد ثم حدّد المنطقة المطلوبة لاستخراج البنود والكمية والتكلفة والعملة بدقة."
    ),
    EXPENSE(
        titleAr = "مسح إيصال مصروف (OCR محلي)",
        hintAr = "صوّر وصل المصروف لاستخراج المبلغ والعملة والبيان في حقول منظمة قابلة للتعديل."
    ),
    NOTES(
        titleAr = "قراءة ملاحظة / نص بالكاميرا (OCR محلي)",
        hintAr = "صوّر أي نص عربي أو إنجليزي أو أرقام مع قصّ الجزء المطلوب وتنسيقه سطرياً."
    )
}

data class ParsedOcrResult(
    val rawText: String,
    val normalizedText: String,
    val suggestedTitle: String? = null,
    val suggestedSku: String? = null,
    val suggestedBarcode: String? = null,
    val suggestedQuantity: Double? = null,
    val suggestedRetailPrice: Double? = null,
    val suggestedPurchasePrice: Double? = null,
    val suggestedExpenseAmount: Double? = null,
    val suggestedCurrency: CurrencyCode? = null,
    val suggestedUnit: String? = null,
    val suggestedNotes: String = "",
    val confidencePercent: Int? = null,
    val orderedLines: List<String> = emptyList(),
    val detectedBarcodeFromPixels: Boolean = false,
    val usingHighAccuracyModel: Boolean = false
)

object OcrDocumentParser {

    private val arabicIndicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val arIdx = arabicIndicDigits.indexOf(ch)
            val faIdx = persianDigits.indexOf(ch)
            when {
                arIdx >= 0 -> sb.append(('0'.code + arIdx).toChar())
                faIdx >= 0 -> sb.append(('0'.code + faIdx).toChar())
                ch == '٫' -> sb.append('.')
                ch == '٬' -> sb.append(',')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Cleans common OCR artifacts (zero-width marks, stray borders, spaced currencies,
     * and obvious numeric O/I confusion inside numeric-currency patterns) while preserving real text.
     */
    fun cleanOcrNoise(input: String): String {
        val digitsNormalized = normalizeDigits(input)
        val strippedInvisible = digitsNormalized
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\uFEFF", "")
            .replace("ل . س", "ل.س")
            .replace("ل .س", "ل.س")
            .replace("ل. س", "ل.س")
            .replace("ل,س", "ل.س")
            .replace(Regex("\\bU\\s*S\\s*D\\b", RegexOption.IGNORE_CASE), "USD")
            .replace(Regex("\\bS\\s*Y\\s*P\\b", RegexOption.IGNORE_CASE), "SYP")

        return strippedInvisible
            .lineSequence()
            .map { rawLine ->
                var line = OcrLayoutReconstructor.cleanLineSegment(rawLine)
                // Fix O/o or l/I inside mixed numeric tokens immediately followed by digits, decimals, or currency
                line = line.replace(Regex("(?<=[\\d.])[Oo](?=[\\d.,]|\\s*(?:\\$|USD|SYP|ل\\.س))")) { "0" }
                line = line.replace(Regex("(?<=[\\d.])[lI](?=[\\d.])")) { "1" }
                line.replace(Regex("\\s{2,}"), " ").trim()
            }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    @JvmOverloads
    fun parse(
        rawText: String,
        target: OcrScanTarget = OcrScanTarget.PRODUCT,
        detectedBarcodes: List<String> = emptyList(),
        confidencePercent: Int? = null,
        usingHighAccuracyModel: Boolean = false
    ): ParsedOcrResult {
        val cleanedRaw = rawText.trim()
        val cleanedText = cleanOcrNoise(cleanedRaw)
        val lines = cleanedText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
        val orderedFormatted = lines.joinToString("\n")

        val pixelBarcode = detectedBarcodes.firstOrNull { it.isNotBlank() }?.trim()

        if (lines.isEmpty()) {
            return ParsedOcrResult(
                rawText = cleanedRaw,
                normalizedText = pixelBarcode.orEmpty(),
                suggestedBarcode = pixelBarcode,
                confidencePercent = confidencePercent,
                orderedLines = if (pixelBarcode != null) listOf(pixelBarcode) else emptyList(),
                detectedBarcodeFromPixels = pixelBarcode != null,
                usingHighAccuracyModel = usingHighAccuracyModel
            )
        }

        val fullLower = orderedFormatted.lowercase()
        val currency = detectCurrency(fullLower)
        val unit = detectUnit(lines)
        val barcode = pixelBarcode ?: extractBarcode(orderedFormatted)
        val sku = extractSku(lines, barcode)
        val qty = extractQuantity(lines, unit)

        var purchasePrice: Double? = null
        var retailPrice: Double? = null
        var expenseTotal: Double? = null
        val looseAmounts = mutableListOf<Double>()

        for (line in lines) {
            val lLower = line.lowercase()
            val nums = extractNumbers(line).filter { num ->
                // Filter out likely EAN/barcodes (long integers >= 8 digits without currency hint)
                !(num >= 10_000_000.0 &&
                    num % 1.0 == 0.0 &&
                    !lLower.contains("ل.س") &&
                    !lLower.contains("syp") &&
                    !lLower.contains("لير"))
            }
            if (nums.isEmpty()) continue

            when {
                lLower.contains("شراء") || lLower.contains("التكلفة") || lLower.contains("تكلفة") ||
                    lLower.contains("كلفة") || lLower.contains("cost") || lLower.contains("purchase") -> {
                    if (purchasePrice == null) purchasePrice = nums.last()
                }

                lLower.contains("مبيع") || lLower.contains("البيع") || lLower.contains("بيع") ||
                    lLower.contains("سعر") || lLower.contains("price") || lLower.contains("retail") -> {
                    if (retailPrice == null) retailPrice = nums.last()
                }

                lLower.contains("الإجمالي") || lLower.contains("الاجمالي") || lLower.contains("المجموع") ||
                    lLower.contains("المبلغ") || lLower.contains("المدفوع") || lLower.contains("total") ||
                    lLower.contains("amount") || lLower.contains("صافي") -> {
                    expenseTotal = nums.last()
                    if (retailPrice == null) retailPrice = nums.last()
                }

                else -> {
                    val hasCurrHint = line.contains("$") || lLower.contains("usd") || lLower.contains("دولار") ||
                        lLower.contains("ل.س") || lLower.contains("syp") || lLower.contains("ليرة")
                    if (hasCurrHint) {
                        looseAmounts += nums.last()
                    } else if (nums.any { it.toString().contains('.') } || nums.last() != qty) {
                        looseAmounts += nums.last()
                    }
                }
            }
        }

        if (retailPrice == null && looseAmounts.isNotEmpty()) {
            retailPrice = if (target == OcrScanTarget.EXPENSE) looseAmounts.maxOrNull() else looseAmounts.firstOrNull()
        }
        if (expenseTotal == null) {
            expenseTotal = retailPrice ?: purchasePrice ?: looseAmounts.maxOrNull()
        }
        if (purchasePrice == null && target == OcrScanTarget.PURCHASE_INVOICE) {
            purchasePrice = looseAmounts.firstOrNull() ?: retailPrice
        }

        val title = extractTitle(lines, barcode, sku)
        val notesSummary = buildStructuredNotes(lines, target)

        return ParsedOcrResult(
            rawText = cleanedRaw,
            normalizedText = orderedFormatted,
            suggestedTitle = title,
            suggestedSku = sku,
            suggestedBarcode = barcode,
            suggestedQuantity = qty,
            suggestedRetailPrice = retailPrice,
            suggestedPurchasePrice = purchasePrice,
            suggestedExpenseAmount = expenseTotal,
            suggestedCurrency = currency,
            suggestedUnit = unit,
            suggestedNotes = notesSummary,
            confidencePercent = confidencePercent,
            orderedLines = lines,
            detectedBarcodeFromPixels = pixelBarcode != null,
            usingHighAccuracyModel = usingHighAccuracyModel
        )
    }

    private fun buildStructuredNotes(lines: List<String>, target: OcrScanTarget): String {
        return when (target) {
            OcrScanTarget.NOTES -> lines.joinToString("\n").take(600)
            else -> lines.joinToString(" | ").take(420)
        }
    }

    private fun detectCurrency(lowerText: String): CurrencyCode? {
        val usdHits = Regex("(\\$|usd|دولار)").findAll(lowerText).count()
        val sypHits = Regex("(ل\\.س|ل س|syp|ليرة)").findAll(lowerText).count()
        return when {
            usdHits > 0 && sypHits == 0 -> CurrencyCode.USD
            sypHits > 0 && usdHits == 0 -> CurrencyCode.SYP
            usdHits > sypHits -> CurrencyCode.USD
            sypHits > usdHits -> CurrencyCode.SYP
            usdHits > 0 -> CurrencyCode.USD
            else -> null
        }
    }

    private fun detectUnit(lines: List<String>): String? {
        val joined = lines.joinToString(" ")
        val sortedUnits = SupportedProductUnits.ALL.sortedByDescending { it.length }
        for (unit in sortedUnits) {
            if (joined.contains(unit)) return unit
        }
        val aliases = listOf(
            "غـالون" to "غالون",
            "جالون" to "غالون",
            "براميل" to "برميل",
            "اسطل" to "سطل",
            "سطول" to "سطل",
            "كراتين" to "كرتون",
            "كرتونة" to "كرتون",
            "شوالات" to "شوال",
            "كيلوغرام" to "كيلو",
            "كغ" to "كيلو",
            "kg" to "كيلو",
            "pcs" to "قطعة",
            "pc" to "قطعة",
            "box" to "صندوق",
            "liter" to "لتر"
        )
        val lower = joined.lowercase()
        for ((alias, canonical) in aliases) {
            if (lower.contains(alias)) return canonical
        }
        return null
    }

    private fun extractBarcode(text: String): String? {
        return Regex("\\b\\d{8,14}\\b").find(text)?.value
    }

    private fun extractSku(lines: List<String>, barcode: String?): String? {
        for (line in lines) {
            val m = Regex("(?:sku|code|كود|رمز|رقم الصنف)\\s*[:\\-]?\\s*([A-Za-z0-9\\-_]{3,24})", RegexOption.IGNORE_CASE).find(line)
            if (m != null) {
                val cand = m.groupValues[1].trim()
                if (cand != barcode) return cand
            }
        }
        for (line in lines) {
            val m = Regex("\\b[A-Za-z]{1,6}[-_]?\\d{2,10}\\b").find(line)
            if (m != null && m.value != barcode) return m.value
        }
        return null
    }

    private fun extractQuantity(lines: List<String>, detectedUnit: String?): Double? {
        for (line in lines) {
            val lLower = line.lowercase()
            if (lLower.contains("الكمية") || lLower.contains("كمية") || lLower.contains("العدد") ||
                lLower.contains("qty") || lLower.contains("quantity")
            ) {
                val n = extractNumbers(line).firstOrNull()
                if (n != null && n > 0.0 && n < 1_000_000.0) return n
            }
            if (detectedUnit != null && line.contains(detectedUnit)) {
                val m = Regex("(\\d+(?:\\.\\d+)?)\\s*${Regex.escape(detectedUnit)}").find(line)
                val v = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                if (v != null && v > 0.0) return v
            }
        }
        return null
    }

    private fun extractNumbers(line: String): List<Double> {
        val compacted = line.replace(Regex("(?<=\\d),(?=\\d{3}\\b)"), "")
        return Regex("\\d+(?:\\.\\d+)?")
            .findAll(compacted)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
    }

    private fun extractTitle(lines: List<String>, barcode: String?, sku: String?): String? {
        val ignoredPrefixes = listOf(
            "السعر", "سعر", "المبيع", "الشراء", "التكلفة", "تكلفة", "الكمية", "الإجمالي", "الاجمالي",
            "المجموع", "التاريخ", "رقم", "فاتورة", "total", "qty", "sku", "price", "date", "tel", "cost"
        )
        for (line in lines) {
            val firstSegment = line.split("|").firstOrNull()?.trim() ?: line
            val cleaned = firstSegment
                .let { if (barcode != null) it.replace(barcode, "") else it }
                .let { if (sku != null) it.replace(sku, "") else it }
                .replace(Regex("[\\d\\$\\.,:\\-/|]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length < 3) continue
            val lower = cleaned.lowercase()
            if (ignoredPrefixes.any { lower.startsWith(it) || lower == it }) continue
            val originalWithoutLabel = firstSegment
                .replace(Regex("^(?:اسم الصنف|الصنف|المادة|البيان|الوصف|product|item|desc)\\s*[:\\-]\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\d+(?:[.,]\\d+)?\\s*(?:\\$|usd|ل\\.س|syp|ليرة)?\\s*$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (originalWithoutLabel.length >= 2) return originalWithoutLabel.take(80)
            return cleaned.take(80)
        }
        return lines.firstOrNull()?.take(80)
    }
}
