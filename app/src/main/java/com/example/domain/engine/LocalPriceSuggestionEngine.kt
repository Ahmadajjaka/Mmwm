package com.example.domain.engine

import com.example.data.local.entity.ProductEntity
import com.example.domain.model.CurrencyCode
import com.example.domain.model.ProfitFormulaMode
import java.util.Locale
import kotlin.math.roundToLong

data class PriceTierOption(
    val id: String,
    val labelAr: String,
    val retailPrice: Double,
    val wholesalePrice: Double,
    val retailMarginPercent: Double,
    val wholesaleMarginPercent: Double
)

data class LocalPriceSuggestion(
    val recommendedTierId: String,
    val tiers: List<PriceTierOption>,
    val confidenceLabelAr: String,
    val sourceLabelAr: String,
    val reasonAr: String,
    val matchedStoreItemsCount: Int
) {
    val recommended: PriceTierOption
        get() = tiers.firstOrNull { it.id == recommendedTierId } ?: tiers.first()
}

/**
 * Pure on-device local AI pricing advisor.
 * Learns optimal retail/wholesale markup patterns from similar items already stored
 * in the local store database, and falls back to hardware-store domain heuristics
 * with market-friendly price rounding when store history is sparse.
 */
object LocalPriceSuggestionEngine {

    private val HARDWARE_STOP_WORDS = setOf(
        "من", "في", "مع", "على", "او", "أو", "ال", "قطعة", "كرتونة", "علبة", "طقم", "مقاس", "رقم", "سم", "مم", "متر", "فولت"
    )

    fun suggestPrices(
        productName: String,
        categoryId: String,
        categoryName: String,
        purchasePrice: Double,
        purchaseCurrency: CurrencyCode,
        retailCurrency: CurrencyCode,
        wholesaleCurrency: CurrencyCode,
        exchangeRate: Double,
        referenceProducts: List<ProductEntity>,
        profitFormulaMode: ProfitFormulaMode,
        excludeProductId: String? = null
    ): LocalPriceSuggestion? {
        if (purchasePrice <= 0.0 || purchasePrice.isNaN() || purchasePrice.isInfinite()) return null
        val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
        val costUsd = CurrencyConverter.toUsd(purchasePrice, purchaseCurrency, safeRate)
        if (costUsd <= 0.0) return null

        val nameTokens = tokenizeArabic(productName)
        val catTokens = tokenizeArabic(categoryName)

        // 1. Learn from similar products in local store DB (outlier-resistant weighted median)
        val retailMarkups = mutableListOf<Double>()
        val wholesaleMarkups = mutableListOf<Double>()
        var strongMatches = 0

        for (item in referenceProducts) {
            if (item.isDeleted || item.id == excludeProductId) continue
            if (item.purchasePrice <= 0.0 || item.retailPrice <= 0.0) continue

            val itemCostUsd = CurrencyConverter.toUsd(
                item.purchasePrice,
                CurrencyCode.fromCode(item.purchaseCurrency),
                safeRate
            )
            val itemRetailUsd = CurrencyConverter.toUsd(
                item.retailPrice,
                CurrencyCode.fromCode(item.retailCurrency),
                safeRate
            )
            if (itemCostUsd <= 0.0 || itemRetailUsd <= itemCostUsd) continue

            val itemRetailMarkup = ((itemRetailUsd - itemCostUsd) / itemCostUsd) * 100.0
            if (itemRetailMarkup !in 3.0..180.0) continue

            val sameCat = categoryId.isNotBlank() && item.categoryId == categoryId
            val itemTokens = tokenizeArabic(item.name)
            val overlap = if (nameTokens.isNotEmpty() && itemTokens.isNotEmpty()) {
                nameTokens.count { it in itemTokens }
            } else {
                0
            }

            if (!sameCat && overlap == 0) continue

            val itemWholesaleUsd = if (item.wholesalePrice > 0.0) {
                CurrencyConverter.toUsd(
                    item.wholesalePrice,
                    CurrencyCode.fromCode(item.wholesaleCurrency),
                    safeRate
                )
            } else {
                0.0
            }
            val itemWholesaleMarkup = if (itemWholesaleUsd > itemCostUsd && itemWholesaleUsd <= itemRetailUsd) {
                ((itemWholesaleUsd - itemCostUsd) / itemCostUsd) * 100.0
            } else {
                itemRetailMarkup * 0.56
            }

            val repeatWeight = when {
                sameCat && overlap > 0 -> 3
                overlap > 0 -> 2
                else -> 1
            }
            if (sameCat || overlap > 0) {
                strongMatches++
            }
            repeat(repeatWeight) {
                retailMarkups.add(itemRetailMarkup)
                wholesaleMarkups.add(itemWholesaleMarkup.coerceIn(2.0, itemRetailMarkup * 0.92))
            }
        }

        val baseRetailMarkup: Double
        val baseWholesaleMarkup: Double
        val confidenceLabel: String
        val sourceLabel: String
        val reason: String

        if (strongMatches >= 2 && retailMarkups.isNotEmpty()) {
            baseRetailMarkup = median(retailMarkups).coerceIn(8.0, 120.0)
            baseWholesaleMarkup = median(wholesaleMarkups).coerceIn(4.0, baseRetailMarkup * 0.88)
            confidenceLabel = if (strongMatches >= 5) "دقة عالية" else "دقة متوسطة"
            sourceLabel = "تحليل أصناف المتجر ($strongMatches صنف مشابه)"
            val catText = categoryName.takeIf { it.isNotBlank() }?.let { " في قسم «$it»" }.orEmpty()
            reason = "مقترح محلياً بناءً على وسيط هوامش $strongMatches صنف مشابه$catText مع تقريب تسويقي ذكي."
        } else {
            val (domainRetail, domainWholesale, domainLabel) = resolveHardwareHeuristic(
                nameTokens = nameTokens,
                catTokens = catTokens,
                costUsd = costUsd
            )
            baseRetailMarkup = domainRetail
            baseWholesaleMarkup = domainWholesale
            confidenceLabel = "تقدير ذكي"
            sourceLabel = "قواعد سوق الخردوات المحلية"
            reason = "لا توجد أصناف مشابهة كافية بعد، فتم تطبيق هامش «$domainLabel» المعتاد مع تقريب تسويقي ذكي."
        }

        val costInRetail = CurrencyConverter.convert(purchasePrice, purchaseCurrency, retailCurrency, safeRate)
        val costInWholesale = CurrencyConverter.convert(purchasePrice, purchaseCurrency, wholesaleCurrency, safeRate)

        val tierSpecs = listOf(
            Triple("ECONOMY", "اقتصادي (منافس)", 0.78),
            Triple("BALANCED", "متوازن (موصى)", 1.00),
            Triple("PREMIUM", "ربح أعلى", 1.25)
        )

        val tiers = tierSpecs.map { (id, label, factor) ->
            val rMarkup = (baseRetailMarkup * factor).coerceIn(5.0, 160.0)
            val wMarkup = (baseWholesaleMarkup * factor).coerceIn(3.0, rMarkup * 0.85)

            val rawRetail = costInRetail * (1.0 + rMarkup / 100.0)
            val rawWholesale = costInWholesale * (1.0 + wMarkup / 100.0)

            var roundedRetail = smartMarketRound(rawRetail, retailCurrency)
            var roundedWholesale = smartMarketRound(rawWholesale, wholesaleCurrency)

            // Guarantee logical ordering: cost <= wholesale <= retail
            val minRetailUsd = costUsd * 1.02
            if (CurrencyConverter.toUsd(roundedRetail, retailCurrency, safeRate) < minRetailUsd) {
                roundedRetail = smartMarketRound(costInRetail * 1.05, retailCurrency)
            }
            val wholesaleUsd = CurrencyConverter.toUsd(roundedWholesale, wholesaleCurrency, safeRate)
            val retailUsd = CurrencyConverter.toUsd(roundedRetail, retailCurrency, safeRate)
            if (wholesaleUsd < costUsd) {
                roundedWholesale = smartMarketRound(costInWholesale * 1.03, wholesaleCurrency)
            }
            if (CurrencyConverter.toUsd(roundedWholesale, wholesaleCurrency, safeRate) > retailUsd) {
                roundedWholesale = smartMarketRound(
                    CurrencyConverter.convert(roundedRetail * 0.92, retailCurrency, wholesaleCurrency, safeRate),
                    wholesaleCurrency
                )
            }

            val finalRetailUsd = CurrencyConverter.toUsd(roundedRetail, retailCurrency, safeRate)
            val finalWholesaleUsd = CurrencyConverter.toUsd(roundedWholesale, wholesaleCurrency, safeRate)

            PriceTierOption(
                id = id,
                labelAr = label,
                retailPrice = roundedRetail,
                wholesalePrice = roundedWholesale,
                retailMarginPercent = ProfitEngine.calculateProfitPercent(costUsd, finalRetailUsd, profitFormulaMode),
                wholesaleMarginPercent = ProfitEngine.calculateProfitPercent(costUsd, finalWholesaleUsd, profitFormulaMode)
            )
        }

        return LocalPriceSuggestion(
            recommendedTierId = "BALANCED",
            tiers = tiers,
            confidenceLabelAr = confidenceLabel,
            sourceLabelAr = sourceLabel,
            reasonAr = reason,
            matchedStoreItemsCount = strongMatches
        )
    }

    private fun resolveHardwareHeuristic(
        nameTokens: Set<String>,
        catTokens: Set<String>,
        costUsd: Double
    ): Triple<Double, Double, String> {
        val combined = (nameTokens + catTokens).joinToString(" ")
        val (baseRetail, baseWholesale, label) = when {
            combined.containsAny("برغي", "براغي", "مسمار", "مسامير", "صامولة", "واشر", "مثبت", "خابور") ->
                Triple(38.0, 20.0, "البراغي والمثبتات")
            combined.containsAny("دريل", "مثقاب", "صاروخ", "منشار", "مولد", "كومبرسور", "لحام") ->
                Triple(20.0, 11.0, "المعدات والآلات الكهربائية")
            combined.containsAny("سلك", "كابل", "كهربا", "قاطع", "مفتاح كهرب", "فيش", "لمبة") ->
                Triple(22.0, 12.0, "المواد الكهربائية")
            combined.containsAny("قفل", "مفصلة", "مفصلات", "مقبض", "غال", "مزلاج", "سلسلة") ->
                Triple(30.0, 16.0, "الأقفال والمفصلات")
            combined.containsAny("دهان", "بوية", "لصق", "غراء", "سيليكون", "شريط", "فرشاة", "معجون") ->
                Triple(28.0, 15.0, "الدهانات ومواد اللصق")
            combined.containsAny("صمام", "حنفية", "انبوب", "أنبوب", "ماسورة", "صحية", "تمديد", "مياه") ->
                Triple(26.0, 14.0, "الصحية والتمديدات")
            combined.containsAny("مفك", "كماشة", "زرادية", "مطرقة", "شاكوش", "عدة", "مفتاح انجليزي") ->
                Triple(28.0, 15.0, "العدد اليدوية")
            else -> Triple(25.0, 14.0, "الخردوات العامة")
        }

        // Low-ticket consumables tolerate higher % margins; high-ticket tools take leaner %
        val ticketAdjustment = when {
            costUsd < 2.0 -> 1.15
            costUsd < 10.0 -> 1.00
            costUsd < 50.0 -> 0.88
            else -> 0.78
        }
        val adjRetail = (baseRetail * ticketAdjustment).coerceIn(10.0, 65.0)
        val adjWholesale = (baseWholesale * ticketAdjustment).coerceIn(6.0, adjRetail * 0.75)
        return Triple(adjRetail, adjWholesale, label)
    }

    private fun smartMarketRound(value: Double, currency: CurrencyCode): Double {
        if (value <= 0.0) return 0.0
        return when (currency) {
            CurrencyCode.SYP -> {
                val step = when {
                    value < 5_000.0 -> 250.0
                    value < 25_000.0 -> 500.0
                    value < 100_000.0 -> 1_000.0
                    else -> 5_000.0
                }
                ((value / step).roundToLong() * step).coerceAtLeast(step)
            }
            CurrencyCode.USD -> {
                val step = when {
                    value < 2.0 -> 0.05
                    value < 15.0 -> 0.25
                    value < 100.0 -> 0.50
                    else -> 1.00
                }
                val rounded = (value / step).roundToLong() * step
                String.format(Locale.US, "%.2f", rounded.coerceAtLeast(step)).toDouble()
            }
        }
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }

    private fun tokenizeArabic(text: String): Set<String> {
        return text
            .lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in HARDWARE_STOP_WORDS }
            .toSet()
    }

    private fun String.containsAny(vararg words: String): Boolean = words.any { this.contains(it) }

    fun suggestClearanceDiscount(
        product: ProductEntity,
        nowMillis: Long = System.currentTimeMillis(),
        exchangeRate: Double = 13500.0,
        profitFormulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST
    ): ClearanceDiscountSuggestion? {
        if (product.quantity <= 0.0 || product.retailPrice <= 0.0) return null
        val safeRate = if (exchangeRate > 0.0) exchangeRate else 13500.0
        val retailCurr = CurrencyCode.fromCode(product.retailCurrency)
        val costCurr = CurrencyCode.fromCode(product.purchaseCurrency)
        val costInRetail = CurrencyConverter.convert(product.purchasePrice, costCurr, retailCurr, safeRate)
        val currentRetail = product.retailPrice
        val refTime = product.lastSoldAt ?: product.createdAt
        val daysIdle = ((nowMillis - refTime).coerceAtLeast(0L) / (24L * 60L * 60L * 1000L)).toInt()
        val tiedUpCapitalUsd = CurrencyConverter.toUsd(costInRetail * product.quantity, retailCurr, safeRate)

        val urgencyLabel = when {
            daysIdle >= 90 -> "ركود مرتفع جداً (+90 يوم)"
            daysIdle >= 45 -> "ركود متوسط (+45 يوم)"
            daysIdle >= 21 -> "حركة بطيئة (+21 يوم)"
            else -> "تنشيط مبيعات اختياري"
        }

        val baseDiscount = when {
            daysIdle >= 90 -> 25.0
            daysIdle >= 45 -> 15.0
            daysIdle >= 21 -> 10.0
            else -> 7.0
        }

        val tierConfigs = listOf(
            Triple("GENTLE", "تخفيض لطيف", (baseDiscount * 0.6).coerceIn(5.0, 20.0)),
            Triple("BALANCED", "تصفية سريعة (موصى)", baseDiscount.coerceIn(10.0, 35.0)),
            Triple("AT_COST", "تصفية عند التكلفة", -1.0)
        )

        val tiers = tierConfigs.map { (id, label, pct) ->
            val rawPrice = if (pct < 0.0 && costInRetail > 0.0) {
                costInRetail * 1.02 // minimal buffer for break-even
            } else {
                val discPct = pct.coerceIn(5.0, 45.0)
                val target = currentRetail * (1.0 - discPct / 100.0)
                if (costInRetail > 0.0) target.coerceAtLeast(costInRetail * 1.02) else target
            }
            val rounded = smartMarketRound(rawPrice, retailCurr).coerceAtMost(currentRetail)
            val effectiveDiscPct = if (currentRetail > 0.0) {
                ((currentRetail - rounded) / currentRetail * 100.0).coerceAtLeast(0.0)
            } else {
                0.0
            }
            val costUsd = CurrencyConverter.toUsd(costInRetail, retailCurr, safeRate)
            val newPriceUsd = CurrencyConverter.toUsd(rounded, retailCurr, safeRate)
            val profitUsdPerUnit = newPriceUsd - costUsd
            val expectedCashRecoveryUsd = newPriceUsd * product.quantity
            ClearanceDiscountTier(
                id = id,
                labelAr = label,
                suggestedRetailPrice = rounded,
                discountPercent = effectiveDiscPct,
                marginPercent = if (costUsd > 0.0) ProfitEngine.calculateProfitPercent(costUsd, newPriceUsd, profitFormulaMode) else 0.0,
                expectedCashRecoveryUsd = expectedCashRecoveryUsd,
                expectedProfitUsd = profitUsdPerUnit * product.quantity
            )
        }

        val reason = "الصنف غير مباع منذ $daysIdle يوماً ورأس المال المجمّد يقارب ${String.format(Locale.US, "%.2f", tiedUpCapitalUsd)} $. تم اقتراح نسب التخفيض مع حماية سعر التكلفة لتجنب الخسارة."

        return ClearanceDiscountSuggestion(
            daysIdle = daysIdle,
            tiedUpCapitalUsd = tiedUpCapitalUsd,
            urgencyLabelAr = urgencyLabel,
            reasonAr = reason,
            recommendedTierId = "BALANCED",
            tiers = tiers
        )
    }
}

data class ClearanceDiscountTier(
    val id: String,
    val labelAr: String,
    val suggestedRetailPrice: Double,
    val discountPercent: Double,
    val marginPercent: Double,
    val expectedCashRecoveryUsd: Double,
    val expectedProfitUsd: Double
)

data class ClearanceDiscountSuggestion(
    val daysIdle: Int,
    val tiedUpCapitalUsd: Double,
    val urgencyLabelAr: String,
    val reasonAr: String,
    val recommendedTierId: String,
    val tiers: List<ClearanceDiscountTier>
) {
    val recommended: ClearanceDiscountTier
        get() = tiers.firstOrNull { it.id == recommendedTierId } ?: tiers.first()
}
