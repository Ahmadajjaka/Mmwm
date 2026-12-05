package com.example.core.ocr

import com.example.domain.model.CurrencyCode
import com.example.domain.model.SupportedProductUnits

enum class OcrScanTarget(val titleAr: String, val hintAr: String) {
    PRODUCT(
        titleAr = "مسح بطاقة صنف / سعر (OCR محلي)",
        hintAr = "صوّر ملصق الصنف أو قائمة الأسعار لاستخراج الاسم، الكود، الكمية، الوحدة، والسعر بدون إنترنت."
    ),
    PURCHASE_INVOICE(
        titleAr = "مسح فاتورة شراء (OCR محلي)",
        hintAr = "صوّر فاتورة المورّد لاستخراج البنود، الكمية، التكلفة، والملاحظات تلقائياً."
    ),
    EXPENSE(
        titleAr = "مسح إيصال مصروف (OCR محلي)",
        hintAr = "صوّر وصل المصروف أو الفاتورة لاستخراج المبلغ، العملة، والبيان محلياً."
    ),
    NOTES(
        titleAr = "قراءة ملاحظة / نص بالكاميرا (OCR محلي)",
        hintAr = "صوّر أي نص عربي أو إنجليزي أو أرقام لإدراجه مباشرة في خانة الملاحظات."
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
    val suggestedNotes: String = ""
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
                ch == '٫' || ch == '،' -> sb.append(if (ch == '٫') '.' else '،')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parse(rawText: String, target: OcrScanTarget = OcrScanTarget.PRODUCT): ParsedOcrResult {
        val cleanedRaw = rawText.trim()
        val normalized = normalizeDigits(cleanedRaw)
        val lines = normalized
            .lineSequence()
            .map { it.replace(Regex("[\\t ]+"), " ").trim() }
            .filter { it.isNotBlank() }
            .toList()

        if (lines.isEmpty()) {
            return ParsedOcrResult(rawText = cleanedRaw, normalizedText = normalized)
        }

        val fullLower = normalized.lowercase()
        val currency = detectCurrency(fullLower)
        val unit = detectUnit(lines)
        val barcode = extractBarcode(normalized)
        val sku = extractSku(lines, barcode)
        val qty = extractQuantity(lines, unit)

        var purchasePrice: Double? = null
        var retailPrice: Double? = null
        var expenseTotal: Double? = null
        val looseAmounts = mutableListOf<Double>()

        for (line in lines) {
            val lLower = line.lowercase()
            val nums = extractNumbers(line).filter { num ->
                // Filter out likely EAN/barcodes (long integers >= 8 digits without decimal)
                !(num >= 10_000_000.0 && num % 1.0 == 0.0 && !lLower.contains("ل.س") && !lLower.contains("syp") && !lLower.contains("لير"))
            }
            if (nums.isEmpty()) continue

            when {
                lLower.contains("شراء") || lLower.contains("التكلفة") || lLower.contains("تكلفة") || lLower.contains("cost") -> {
                    if (purchasePrice == null) purchasePrice = nums.last()
                }
                lLower.contains("مبيع") || lLower.contains("بيع") || lLower.contains("سعر") || lLower.contains("price") -> {
                    if (retailPrice == null) retailPrice = nums.last()
                }
                lLower.contains("الإجمالي") || lLower.contains("الاجمالي") || lLower.contains("المجموع") ||
                    lLower.contains("المبلغ") || lLower.contains("total") || lLower.contains("amount") ||
                    lLower.contains("صافي") -> {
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
        val notesSummary = lines.joinToString(" | ").take(420)

        return ParsedOcrResult(
            rawText = cleanedRaw,
            normalizedText = normalized,
            suggestedTitle = title,
            suggestedSku = sku,
            suggestedBarcode = barcode,
            suggestedQuantity = qty,
            suggestedRetailPrice = retailPrice,
            suggestedPurchasePrice = purchasePrice,
            suggestedExpenseAmount = expenseTotal,
            suggestedCurrency = currency,
            suggestedUnit = unit,
            suggestedNotes = notesSummary
        )
    }

    private fun detectCurrency(lowerText: String): CurrencyCode? {
        val hasUsd = lowerText.contains("$") || lowerText.contains("usd") || lowerText.contains("دولار")
        val hasSyp = lowerText.contains("ل.س") || lowerText.contains("ل س") || lowerText.contains("syp") || lowerText.contains("ليرة")
        return when {
            hasUsd && !hasSyp -> CurrencyCode.USD
            hasSyp && !hasUsd -> CurrencyCode.SYP
            hasUsd -> CurrencyCode.USD
            hasSyp -> CurrencyCode.SYP
            else -> null
        }
    }

    private fun detectUnit(lines: List<String>): String? {
        val joined = lines.joinToString(" ")
        // Check longer unit names first (e.g. "ربطة صغيرة", "كيس كبير")
        val sortedUnits = SupportedProductUnits.ALL.sortedByDescending { it.length }
        for (unit in sortedUnits) {
            if (joined.contains(unit)) return unit
        }
        // Common colloquial OCR variants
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
            val m = Regex("(?:sku|code|كود|رمز)\\s*[:\\-]?\\s*([A-Za-z0-9\\-_]{3,24})", RegexOption.IGNORE_CASE).find(line)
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
        // Remove thousands separators inside 1,500 or 15,000 patterns before matching
        val compacted = line.replace(Regex("(?<=\\d),(?=\\d{3}\\b)"), "")
        return Regex("\\d+(?:\\.\\d+)?")
            .findAll(compacted)
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
    }

    private fun extractTitle(lines: List<String>, barcode: String?, sku: String?): String? {
        val ignoredPrefixes = listOf(
            "السعر", "سعر", "المبيع", "الشراء", "التكلفة", "الكمية", "الإجمالي", "الاجمالي",
            "المجموع", "التاريخ", "رقم", "فاتورة", "total", "qty", "sku", "price", "date", "tel"
        )
        for (line in lines) {
            val cleaned = line
                .let { if (barcode != null) it.replace(barcode, "") else it }
                .let { if (sku != null) it.replace(sku, "") else it }
                .replace(Regex("[\\d\\$\\.,:\\-/]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length < 3) continue
            val lower = cleaned.lowercase()
            if (ignoredPrefixes.any { lower.startsWith(it) || lower == it }) continue
            // Keep original descriptive line without noisy trailing price tokens
            val originalWithoutLabel = line
                .replace(Regex("^(?:اسم الصنف|الصنف|المادة|البيان|product|item)\\s*[:\\-]\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\d+(?:[.,]\\d+)?\\s*(?:\\$|usd|ل\\.س|syp|ليرة)?\\s*$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (originalWithoutLabel.length >= 2) return originalWithoutLabel.take(80)
            return cleaned.take(80)
        }
        return lines.firstOrNull()?.take(80)
    }
}
