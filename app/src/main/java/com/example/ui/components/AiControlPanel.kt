package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ai.AiGroundingDepth
import com.example.core.ai.AiTaskPreset
import com.example.core.ai.LocalAiGenerationConfig
import com.example.core.ai.LocalLlmCatalog
import com.example.core.ai.LocalLlmManager
import com.example.core.ai.LocalLlmRuntimeState
import com.example.data.preferences.AppPreferences
import com.example.ui.theme.ExecutiveGold
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiControlPanel(
    prefs: AppPreferences,
    runtime: LocalLlmRuntimeState? = null,
    onSaveConfig: (LocalAiGenerationConfig) -> Unit,
    onResetDefaults: () -> Unit,
    onOpenModelManager: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val initialConfig = remember(
        prefs.aiTaskPresetId,
        prefs.aiCustomSystemPrompt,
        prefs.localLlmMaxTokens,
        prefs.localLlmContextSize,
        prefs.localLlmBatchSize,
        prefs.localLlmTemperature,
        prefs.localLlmTopP,
        prefs.localLlmTopK,
        prefs.localLlmMinP,
        prefs.localLlmRepeatPenalty,
        prefs.localLlmThreads,
        prefs.localLlmGroundingDepthId
    ) {
        LocalLlmManager.buildGenerationConfig(prefs)
    }

    var selectedPreset by remember(initialConfig) { mutableStateOf(initialConfig.taskPreset) }
    var customPrompt by remember(initialConfig) { mutableStateOf(initialConfig.customSystemPrompt) }
    var groundingDepth by remember(initialConfig) { mutableStateOf(initialConfig.groundingDepth) }
    var maxTokens by remember(initialConfig) { mutableIntStateOf(initialConfig.maxTokens) }
    var contextSize by remember(initialConfig) { mutableIntStateOf(initialConfig.contextSize) }
    var batchSize by remember(initialConfig) { mutableIntStateOf(initialConfig.batchSize) }
    var temperature by remember(initialConfig) { mutableDoubleStateOf(initialConfig.temperature) }
    var topP by remember(initialConfig) { mutableDoubleStateOf(initialConfig.topP) }
    var topK by remember(initialConfig) { mutableIntStateOf(initialConfig.topK) }
    var minP by remember(initialConfig) { mutableDoubleStateOf(initialConfig.minP) }
    var repeatPenalty by remember(initialConfig) { mutableDoubleStateOf(initialConfig.repeatPenalty) }
    var threads by remember(initialConfig) { mutableIntStateOf(initialConfig.threads) }

    fun currentConfig() = LocalAiGenerationConfig(
        taskPreset = selectedPreset,
        customSystemPrompt = customPrompt.trim(),
        maxTokens = maxTokens.coerceIn(128, 2048),
        contextSize = contextSize.coerceIn(1024, 8192),
        batchSize = batchSize.coerceIn(64, contextSize.coerceAtMost(512)),
        temperature = temperature.coerceIn(0.0, 1.5),
        topP = topP.coerceIn(0.1, 1.0),
        topK = topK.coerceIn(1, 100),
        minP = minP.coerceIn(0.0, 0.5),
        repeatPenalty = repeatPenalty.coerceIn(1.0, 1.5),
        threads = threads.coerceIn(1, 8),
        groundingDepth = groundingDepth
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (runtime != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = runtime.activeModelName ?: "المحرك الفوري المدمج (SQLite)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val telemetryParts = buildList {
                        add(if (runtime.is64BitSupported) "64-بت مدعوم" else "32-بت غير مدعوم للنماذج الكبيرة")
                        if (runtime.loadedContextSize > 0) add("السياق النشط: ${runtime.loadedContextSize} رمز")
                        if (runtime.loadedBatchSize > 0) add("Batch: ${runtime.loadedBatchSize}")
                        if (runtime.lastPromptTokens > 0) add("آخر برومبت: ${runtime.lastPromptTokens} رمز")
                        if (runtime.lastDurationMs > 0L) {
                            add(String.format(Locale.US, "الزمن: %.1f ث", runtime.lastDurationMs / 1000.0))
                        }
                    }
                    Text(
                        text = telemetryParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!runtime.lastError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.ErrorOutline,
                                    contentDescription = "خطأ في المحرك",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = runtime.lastError,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1. Task Presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "مهمة الذكاء الاصطناعي وأسلوب الرد",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiTaskPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = preset
                            temperature = preset.recommendedTemp
                            topP = preset.recommendedTopP
                            maxTokens = preset.recommendedMaxTokens
                        },
                        label = { Text(preset.labelAr, fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("ai_preset_chip_${preset.id}")
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${selectedPreset.labelAr}: ${selectedPreset.descriptionAr}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }

        // 2. Custom System Prompt
        OutlinedTextField(
            value = customPrompt,
            onValueChange = { if (it.length <= 2000) customPrompt = it },
            label = { Text("تعليمات إضافية مخصصة (System Prompt)") },
            placeholder = { Text("مثال: اجعل الرد مختصراً مع جدول أولويات الشراء والربحية") },
            minLines = 2,
            maxLines = 4,
            supportingText = { Text("${customPrompt.length} / 2000 حرف") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_custom_prompt_input")
        )

        // 3. SQLite RAG Grounding Depth
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "عمق قراءة البيانات من قاعدة SQLite",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiGroundingDepth.entries.forEach { depth ->
                    FilterChip(
                        selected = groundingDepth == depth,
                        onClick = { groundingDepth = depth },
                        label = { Text(depth.labelAr, fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("ai_grounding_chip_${depth.id}")
                    )
                }
            }
        }

        HorizontalDivider()

        // 4. Token & Context Window Controls
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("طول الإجابة الأقصى (Max Tokens)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "$maxTokens رمز",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("ai_max_tokens_value")
                )
            }
            Slider(
                value = maxTokens.toFloat(),
                onValueChange = { raw ->
                    maxTokens = ((raw / 64f).roundToInt() * 64).coerceIn(128, 2048)
                },
                valueRange = 128f..2048f,
                modifier = Modifier.testTag("ai_max_tokens_slider")
            )

            Text("سعة الذاكرة السياقية (Context n_ctx)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LocalLlmCatalog.contextSizeOptions.forEach { opt ->
                    FilterChip(
                        selected = contextSize == opt,
                        onClick = {
                            contextSize = opt
                            if (batchSize > opt) batchSize = opt.coerceAtMost(512)
                        },
                        label = { Text("$opt", fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("ai_ctx_chip_$opt")
                    )
                }
            }

            Text("حجم الدفعة (Batch n_batch)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LocalLlmCatalog.batchSizeOptions.forEach { opt ->
                    FilterChip(
                        selected = batchSize == opt,
                        enabled = opt <= contextSize,
                        onClick = { batchSize = opt },
                        label = { Text("$opt", fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("ai_batch_chip_$opt")
                    )
                }
            }
        }

        HorizontalDivider()

        // 5. Sampling Parameters (Temperature, Top-P, Top-K, Min-P, Repeat Penalty, CPU Threads)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ExecutiveGold, modifier = Modifier.size(18.dp))
                Text("معاملات الدقة والإبداع (Sampling)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }

            ParameterSliderRow(
                label = "درجة الحرارة (Temperature)",
                valueText = String.format(Locale.US, "%.2f", temperature),
                helper = "0.1–0.3 للدقة المحاسبية • 0.6–1.0 لصياغة أوسع",
                value = temperature.toFloat(),
                range = 0f..1.5f,
                onValueChange = { temperature = ((it * 20f).roundToInt() / 20.0).coerceIn(0.0, 1.5) },
                sliderTag = "ai_temperature_slider"
            )

            ParameterSliderRow(
                label = "الاحتمال التراكمي (Top-P)",
                valueText = String.format(Locale.US, "%.2f", topP),
                helper = null,
                value = topP.toFloat(),
                range = 0.1f..1.0f,
                onValueChange = { topP = ((it * 20f).roundToInt() / 20.0).coerceIn(0.1, 1.0) },
                sliderTag = "ai_top_p_slider"
            )

            ParameterSliderRow(
                label = "اختيار أعلى رموز (Top-K)",
                valueText = "$topK",
                helper = null,
                value = topK.toFloat(),
                range = 1f..100f,
                onValueChange = { topK = it.roundToInt().coerceIn(1, 100) },
                sliderTag = "ai_top_k_slider"
            )

            ParameterSliderRow(
                label = "الحد الأدنى للاحتمال (Min-P)",
                valueText = String.format(Locale.US, "%.2f", minP),
                helper = null,
                value = minP.toFloat(),
                range = 0f..0.5f,
                onValueChange = { minP = ((it * 50f).roundToInt() / 50.0).coerceIn(0.0, 0.5) },
                sliderTag = "ai_min_p_slider"
            )

            ParameterSliderRow(
                label = "عقوبة التكرار (Repeat Penalty)",
                valueText = String.format(Locale.US, "%.2f", repeatPenalty),
                helper = null,
                value = repeatPenalty.toFloat(),
                range = 1.0f..1.5f,
                onValueChange = { repeatPenalty = ((it * 50f).roundToInt() / 50.0).coerceIn(1.0, 1.5) },
                sliderTag = "ai_repeat_penalty_slider"
            )

            Text("خيوط المعالج (CPU Threads)", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 4, 6, 8).forEach { count ->
                    FilterChip(
                        selected = threads == count,
                        onClick = { threads = count },
                        label = { Text("$count", fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("ai_threads_chip_$count")
                    )
                }
            }
        }

        // 6. Save / Reset / Models actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onResetDefaults,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_controls_reset_btn")
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("الافتراضي", maxLines = 1)
            }
            Button(
                onClick = { onSaveConfig(currentConfig()) },
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("ai_controls_save_btn")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("حفظ وتطبيق", maxLines = 1)
            }
        }

        if (onOpenModelManager != null) {
            OutlinedButton(
                onClick = onOpenModelManager,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_controls_open_models_btn")
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("إدارة وتحميل نماذج GGUF")
            }
        }
    }
}

@Composable
private fun ParameterSliderRow(
    label: String,
    valueText: String,
    helper: String?,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    sliderTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(valueText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        if (!helper.isNullOrBlank()) {
            Text(helper, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag(sliderTag)
        )
    }
}
