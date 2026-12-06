package com.example.core.ai

import kotlinx.serialization.Serializable
import java.util.Locale

enum class ModelTier(
    val labelAr: String,
    val badgeAr: String,
    val ramHintAr: String
) {
    LITE(
        labelAr = "خفيف وسريع",
        badgeAr = "Lite • 0.5B",
        ramHintAr = "رام 3+ GB"
    ),
    BALANCED(
        labelAr = "متوسط متوازن",
        badgeAr = "Balanced • 1.5B",
        ramHintAr = "رام 4+ GB"
    ),
    STRONG(
        labelAr = "قوي وعالي الدقة",
        badgeAr = "Strong • 3B",
        ramHintAr = "رام 6+ GB"
    ),
    CUSTOM(
        labelAr = "ملف مخصص محلي",
        badgeAr = "Custom GGUF",
        ramHintAr = "حسب حجم الملف"
    )
}

data class LocalLlmModelSpec(
    val id: String,
    val name: String,
    val subtitleAr: String,
    val tier: ModelTier,
    val fileName: String,
    val downloadUrl: String?,
    val expectedSizeBytes: Long,
    val minRamGb: Int,
    val capabilitiesAr: String,
    val isCustom: Boolean = false
)

@Serializable
data class CustomLlmEntry(
    val id: String,
    val name: String,
    val fileName: String,
    val sizeBytes: Long,
    val addedAt: Long
)

sealed interface ModelInstallState {
    data object NotDownloaded : ModelInstallState
    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : ModelInstallState
    data class Downloaded(val fileSizeBytes: Long) : ModelInstallState
    data class Error(val message: String) : ModelInstallState
}

data class ManagedLlmModelItem(
    val spec: LocalLlmModelSpec,
    val installState: ModelInstallState,
    val isSelected: Boolean,
    val isLoadedInMemory: Boolean
)

data class LocalLlmRuntimeState(
    val activeModelId: String? = null,
    val activeModelName: String? = null,
    val isLoadingModel: Boolean = false,
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val generatedTokensCount: Int = 0,
    val threads: Int = 4,
    val is64BitSupported: Boolean = true,
    val lastError: String? = null,
    val deviceTotalRamGb: Double = 0.0,
    val freeStorageGb: Double = 0.0
)

object LocalLlmCatalog {
    const val MODEL_ID_LITE = "qwen2_5_0_5b_q4"
    const val MODEL_ID_BALANCED = "qwen2_5_1_5b_q4"
    const val MODEL_ID_STRONG = "qwen2_5_3b_q4"

    val builtInModels: List<LocalLlmModelSpec> = listOf(
        LocalLlmModelSpec(
            id = MODEL_ID_LITE,
            name = "Qwen 2.5 (0.5B) — سريع وخفيف",
            subtitleAr = "تحميل سريع وحجم صغير يناسب أغلب الهواتف للاستفسارات المحاسبية السريعة",
            tier = ModelTier.LITE,
            fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            expectedSizeBytes = 417_000_000L, // ~398 MB
            minRamGb = 3,
            capabilitiesAr = "استجابة فورية • استهلاك بطارية وذاكرة منخفض • تلخيص الفواتير والمخزون"
        ),
        LocalLlmModelSpec(
            id = MODEL_ID_BALANCED,
            name = "Qwen 2.5 (1.5B) — متوازن للعربية",
            subtitleAr = "التوازن المثالي للغة العربية وفهم أسئلة المتجر والديون والأرباح بدون إنترنت",
            tier = ModelTier.BALANCED,
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            expectedSizeBytes = 1_118_000_000L, // ~1.04 GB
            minRamGb = 4,
            capabilitiesAr = "فهم ممتاز للعربية • تحليل الفروقات والديون • توصيات تسعير وتوريد"
        ),
        LocalLlmModelSpec(
            id = MODEL_ID_STRONG,
            name = "Qwen 2.5 (3B) — قوي وعالي الدقة",
            subtitleAr = "أقوى استدلال تحليلي ومقارنات مالية دقيقة للأجهزة ذات الذاكرة العالية",
            tier = ModelTier.STRONG,
            fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
            expectedSizeBytes = 2_104_000_000L, // ~1.96 GB
            minRamGb = 6,
            capabilitiesAr = "أعلى دقة تحليلية • مقارنات عميقة للأرباح والسيولة والراكد • صياغة تقارير تنفيذية"
        )
    )

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }
}
