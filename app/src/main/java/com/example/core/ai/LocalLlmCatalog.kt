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

enum class AiTaskPreset(
    val id: String,
    val labelAr: String,
    val shortBadgeAr: String,
    val descriptionAr: String,
    val systemInstructionAr: String,
    val recommendedTemp: Double,
    val recommendedTopP: Double,
    val recommendedMaxTokens: Int
) {
    GENERAL_ADVISOR(
        id = "GENERAL_ADVISOR",
        labelAr = "المساعد الشامل",
        shortBadgeAr = "شامل",
        descriptionAr = "إجابات متوازنة لجميع أسئلة المبيعات والمخزون والديون",
        systemInstructionAr = "أنت المستشار الذكي الرسمي لمتجر «خردوات المامو». أجب بالعربية الفصحى الواضحة والعملية وبنقاط منظمة بالاعتماد الحصري على بيانات المتجر الحية دون اختراع أرقام.",
        recommendedTemp = 0.30,
        recommendedTopP = 0.90,
        recommendedMaxTokens = 512
    ),
    FINANCIAL_ACCOUNTANT(
        id = "FINANCIAL_ACCOUNTANT",
        labelAr = "محاسب مالي ومراقب أرباح",
        shortBadgeAr = "محاسب",
        descriptionAr = "يركّز على الصندوق، الأرباح المحققة، المصاريف، والفروقات الرقمية بدقة",
        systemInstructionAr = "تصرّف كمحاسب مالي دقيق لمتجر خردوات المامو. ركّز على الأرقام الصافية، السيولة النقدية، الربح المحقق مقابل المصاريف، واذكر المبالغ بالعملتين عند توفرها وبدقة عالية دون تعميم.",
        recommendedTemp = 0.15,
        recommendedTopP = 0.85,
        recommendedMaxTokens = 640
    ),
    INVENTORY_PRICING(
        id = "INVENTORY_PRICING",
        labelAr = "محلل مخزون وتسعير",
        shortBadgeAr = "مخزون",
        descriptionAr = "يحلل النواقص والراكد ويقترح أولويات التوريد والتسعير",
        systemInstructionAr = "تصرّف كخبير إدارة مستودع وتسعير لمتجر خردوات. أبرز الأصناف النافدة أو القريبة من النفاد والأصناف الراكدة، واقترح كميات إعادة طلب عملية وملاحظات تسعير بناءً على الأسعار المتوفرة.",
        recommendedTemp = 0.25,
        recommendedTopP = 0.90,
        recommendedMaxTokens = 576
    ),
    DEBTS_COLLECTOR(
        id = "DEBTS_COLLECTOR",
        labelAr = "متابع ديون وتحصيل",
        shortBadgeAr = "ديون",
        descriptionAr = "يرتّب ذمم الزبائن المتأخرة والتزامات الموردين وأولويات السداد",
        systemInstructionAr = "تصرّف كمسؤول متابعة ديون وتحصيل مالي. رتب الزبائن الأكثر مديونية والديون المتأخرة أولاً ثم التزامات الموردين، واقترح خطة تحصيل واضحة ومهذبة.",
        recommendedTemp = 0.20,
        recommendedTopP = 0.88,
        recommendedMaxTokens = 512
    ),
    EXECUTIVE_BRIEF(
        id = "EXECUTIVE_BRIEF",
        labelAr = "موجز تنفيذي سريع",
        shortBadgeAr = "موجز",
        descriptionAr = "ردود قصيرة جداً ومباشرة في 3 إلى 5 نقاط لأصحاب القرار",
        systemInstructionAr = "قدّم إجابة تنفيذية مختصرة جداً في 3 إلى 5 نقاط مرقّمة مباشرة دون مقدمات طويلة، مع إبراز الأرقام الحرجة فقط.",
        recommendedTemp = 0.20,
        recommendedTopP = 0.85,
        recommendedMaxTokens = 320
    ),
    CUSTOM_TASK(
        id = "CUSTOM_TASK",
        labelAr = "مهمة مخصصة بالكامل",
        shortBadgeAr = "مخصص",
        descriptionAr = "توجيه حر يعتمد أساساً على التعليمات المخصصة التي تكتبها",
        systemInstructionAr = "التزم بدقة بتعليمات المالك المخصصة أدناه مع الاعتماد فقط على أرقام قاعدة البيانات الحية المرفقة.",
        recommendedTemp = 0.35,
        recommendedTopP = 0.90,
        recommendedMaxTokens = 512
    );

    companion object {
        fun fromId(id: String?): AiTaskPreset =
            entries.firstOrNull { it.id == id } ?: GENERAL_ADVISOR
    }
}

enum class AiGroundingDepth(
    val id: String,
    val labelAr: String,
    val promptBudgetShare: Double,
    val maxHistoryTurns: Int
) {
    COMPACT("COMPACT", "مختصر وسريع", 0.45, 2),
    BALANCED("BALANCED", "متوازن (موصى به)", 0.65, 4),
    DEEP("DEEP", "شامل (بيانات أوسع)", 0.82, 6);

    companion object {
        fun fromId(id: String?): AiGroundingDepth =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

data class LocalAiGenerationConfig(
    val taskPreset: AiTaskPreset = AiTaskPreset.GENERAL_ADVISOR,
    val customSystemPrompt: String = "",
    val maxTokens: Int = 512,
    val contextSize: Int = 3072,
    val batchSize: Int = 256,
    val temperature: Double = 0.30,
    val topP: Double = 0.90,
    val topK: Int = 40,
    val minP: Double = 0.05,
    val repeatPenalty: Double = 1.12,
    val threads: Int = 4,
    val groundingDepth: AiGroundingDepth = AiGroundingDepth.BALANCED
)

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
    val loadedContextSize: Int = 0,
    val loadedBatchSize: Int = 0,
    val lastPromptTokens: Int = 0,
    val lastDurationMs: Long = 0L,
    val is64BitSupported: Boolean = true,
    val lastError: String? = null,
    val deviceTotalRamGb: Double = 0.0,
    val freeStorageGb: Double = 0.0
)

object LocalLlmCatalog {
    const val MODEL_ID_LITE = "qwen2_5_0_5b_q4"
    const val MODEL_ID_BALANCED = "qwen2_5_1_5b_q4"
    const val MODEL_ID_STRONG = "qwen2_5_3b_q4"

    val contextSizeOptions = listOf(1024, 2048, 3072, 4096, 8192)
    val batchSizeOptions = listOf(128, 256, 512)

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
