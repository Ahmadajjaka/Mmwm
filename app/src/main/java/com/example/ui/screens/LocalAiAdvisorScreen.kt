package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ai.AiTaskPreset
import com.example.core.ai.LocalAiGenerationConfig
import com.example.core.ai.LocalLlmCatalog
import com.example.core.ai.ManagedLlmModelItem
import com.example.core.ai.ModelInstallState
import com.example.core.ai.ModelTier
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.ui.components.AiControlPanel
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveGold
import com.example.ui.theme.ExecutiveGoldSoft
import com.example.ui.viewmodel.LocalSmartAdvisorUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalAiAdvisorScreen(
    uiState: LocalSmartAdvisorUiState,
    initialShowModelManager: Boolean = false,
    onBack: () -> Unit,
    onSendQuestion: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onClearChat: () -> Unit,
    onDownloadModel: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onActivateModel: (String) -> Unit,
    onUnloadModel: () -> Unit,
    onDeleteModel: (String) -> Unit,
    onSetThreads: (Int) -> Unit,
    onImportCustomGguf: (Uri) -> Unit,
    onClearStatusMessage: () -> Unit,
    onSaveAiConfig: (LocalAiGenerationConfig) -> Unit = {},
    onResetAiConfig: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    var inputText by remember { mutableStateOf("") }
    var showModelManager by remember(initialShowModelManager) { mutableStateOf(initialShowModelManager) }
    var showAiControls by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingDeleteModel by remember { mutableStateOf<ManagedLlmModelItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val downloadedCount = remember(uiState.models) {
        uiState.models.count { it.installState is ModelInstallState.Downloaded }
    }
    val activeItem = remember(uiState.models, uiState.runtime.activeModelId) {
        uiState.models.firstOrNull { it.spec.id == uiState.runtime.activeModelId && it.installState is ModelInstallState.Downloaded }
            ?: uiState.models.firstOrNull { it.isSelected && it.installState is ModelInstallState.Downloaded }
            ?: uiState.models.firstOrNull { it.installState is ModelInstallState.Downloaded }
    }

    val ggufPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCustomGguf(uri)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearStatusMessage()
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.isProcessingQuestion) {
        val targetIndex = (uiState.messages.size - 1).coerceAtLeast(0)
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ExecutiveCharcoal,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("advisor_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Psychology, contentDescription = null, tint = ExecutiveGold, modifier = Modifier.size(20.dp))
                            Text(
                                "المستشار الذكي المحلي",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = ExecutiveGoldSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = activeItem?.spec?.name ?: "المحرك الفوري المدمج • جاهز بدون إنترنت",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showAiControls = true },
                        modifier = Modifier.testTag("advisor_open_ai_controls_btn")
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "ضبط مهام ومعاملات الذكاء الاصطناعي")
                    }
                    IconButton(
                        onClick = { showModelManager = true },
                        modifier = Modifier.testTag("advisor_open_models_btn")
                    ) {
                        BadgedBox(
                            badge = {
                                if (downloadedCount > 0) {
                                    Badge(containerColor = ExecutiveGold, contentColor = ExecutiveCharcoal) {
                                        Text(downloadedCount.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = "إدارة النماذج المحلية")
                        }
                    }
                    if (uiState.messages.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.testTag("advisor_clear_chat_btn")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "مسح المحادثة")
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState.activeGroundingBadge != null && uiState.isProcessingQuestion) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.OfflineBolt, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(15.dp))
                            Text(
                                text = uiState.activeGroundingBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    "اسأل عن صنف، زبون، فاتورة، ديون، أرباح...",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("advisor_standalone_input")
                        )
                        if (uiState.runtime.isGenerating) {
                            FilledIconButton(
                                onClick = onStopGeneration,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("advisor_stop_btn")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "إيقاف التوليد")
                            }
                        } else {
                            FilledIconButton(
                                enabled = !uiState.isProcessingQuestion && inputText.isNotBlank(),
                                onClick = {
                                    val q = inputText.trim()
                                    if (q.isNotBlank()) {
                                        onSendQuestion(q)
                                        inputText = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("advisor_standalone_send_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("advisor_messages_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "engine_status_banner") {
                val activePreset = remember(uiState.preferences.aiTaskPresetId) {
                    AiTaskPreset.fromId(uiState.preferences.aiTaskPresetId)
                }
                ActiveModelBannerCard(
                    activeItem = activeItem,
                    downloadedCount = downloadedCount,
                    isLoadedInMemory = activeItem?.isLoadedInMemory == true,
                    isLoadingModel = uiState.runtime.isLoadingModel,
                    presetBadgeAr = activePreset.labelAr,
                    maxTokens = uiState.preferences.localLlmMaxTokens,
                    temperature = uiState.preferences.localLlmTemperature,
                    lastError = uiState.runtime.lastError,
                    onOpenModelManager = { showModelManager = true },
                    onOpenAiControls = { showAiControls = true }
                )
            }

            if (uiState.messages.isEmpty() && !uiState.isProcessingQuestion) {
                item(key = "welcome_hero") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "مستشار متجرك الحقيقي بدون إنترنت",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "أقرأ مباشرة من قاعدة بيانات SQLite الكاملة (الأصناف، الفواتير، الزبائن، الموردين، الديون، والمصاريف) مع احترام كامل لصلاحيات المستخدم.",
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("جرّب أحد الأسئلة السريعة:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(MamoLocalAdvisorEngine.suggestedQuestions) { idx, q ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onSendQuestion(q) },
                                        label = { Text(q, fontSize = 11.sp) },
                                        modifier = Modifier.testTag("advisor_standalone_quick_q_$idx")
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "quick_prompts_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(MamoLocalAdvisorEngine.suggestedQuestions.take(3)) { idx, q ->
                            FilterChip(
                                selected = false,
                                enabled = !uiState.isProcessingQuestion,
                                onClick = { onSendQuestion(q) },
                                label = { Text(q, fontSize = 10.5.sp) },
                                modifier = Modifier.testTag("advisor_standalone_quick_q_$idx")
                            )
                        }
                    }
                }
            }

            items(items = uiState.messages, key = { it.id }) { msg ->
                val align = if (msg.isUser) Alignment.End else Alignment.Start
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (msg.isUser) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (msg.isUser) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            } else {
                                ExecutiveGold.copy(alpha = 0.45f)
                            }
                        ),
                        tonalElevation = if (msg.isUser) 0.dp else 2.dp,
                        modifier = Modifier.widthIn(max = 540.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!msg.isUser && (msg.modelName.isNotBlank() || msg.groundingSummary.isNotBlank())) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = ExecutiveGold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = msg.modelName.ifBlank { "المستشار المحلي" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = msg.messageText,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!msg.isUser && msg.groundingSummary.isNotBlank()) {
                                Text(
                                    text = msg.groundingSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF15803D)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isProcessingQuestion) {
                item(key = "streaming_bubble") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, ExecutiveGold.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = when {
                                        uiState.runtime.isLoadingModel -> "جاري تحميل النموذج المحلي في الذاكرة..."
                                        uiState.runtime.isGenerating -> "يكتب الآن محلياً (${uiState.runtime.generatedTokensCount} رمز)..."
                                        else -> "جاري فحص جداول SQLite واستخراج الحقائق..."
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (uiState.runtime.streamingText.isNotBlank()) {
                                Text(
                                    text = uiState.runtime.streamingText + " ▌",
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAiControls) {
        val controlsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAiControls = false },
            sheetState = controlsSheetState,
            modifier = Modifier.testTag("advisor_ai_controls_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "التحكم الكامل في الذكاء الاصطناعي المحلي",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                    IconButton(onClick = { showAiControls = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                    }
                }
                AiControlPanel(
                    prefs = uiState.preferences,
                    runtime = uiState.runtime,
                    onSaveConfig = { cfg ->
                        onSaveAiConfig(cfg)
                        showAiControls = false
                    },
                    onResetDefaults = onResetAiConfig,
                    onOpenModelManager = {
                        showAiControls = false
                        showModelManager = true
                    }
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showModelManager) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showModelManager = false },
            sheetState = sheetState,
            modifier = Modifier.testTag("llm_model_manager_sheet")
        ) {
            ModelManagerSheetContent(
                uiState = uiState,
                onDownloadModel = onDownloadModel,
                onCancelDownload = onCancelDownload,
                onActivateModel = onActivateModel,
                onUnloadModel = onUnloadModel,
                onRequestDeleteModel = { pendingDeleteModel = it },
                onSetThreads = onSetThreads,
                onImportCustomClick = { ggufPickerLauncher.launch(arrayOf("*/*")) },
                onClose = { showModelManager = false }
            )
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("مسح سجل المحادثة؟") },
            text = { Text("سيتم حذف جميع الرسائل السابقة من المستشار الذكي المحلي فقط دون التأثير على بيانات المتجر أو النماذج المحمّلة.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearChat()
                    }
                ) { Text("مسح") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("إلغاء") }
            }
        )
    }

    pendingDeleteModel?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteModel = null },
            title = { Text("حذف النموذج المحلي") },
            text = {
                Text("هل تريد حذف ملف «${target.spec.name}» من الجهاز وتحرير مساحة التخزين (${LocalLlmCatalog.formatBytes(target.spec.expectedSizeBytes)})؟")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        pendingDeleteModel = null
                        onDeleteModel(target.spec.id)
                    }
                ) { Text("حذف نهائياً") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModel = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ActiveModelBannerCard(
    activeItem: ManagedLlmModelItem?,
    downloadedCount: Int,
    isLoadedInMemory: Boolean,
    isLoadingModel: Boolean,
    presetBadgeAr: String,
    maxTokens: Int,
    temperature: Double,
    lastError: String?,
    onOpenModelManager: () -> Unit,
    onOpenAiControls: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ExecutiveCharcoal,
        border = BorderStroke(1.dp, ExecutiveGold.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = if (activeItem != null) Color(0xFF4ADE80) else ExecutiveGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (activeItem != null) {
                                "النموذج النشط: ${activeItem.spec.tier.badgeAr}"
                            } else {
                                "الوضع المدمج (لا يوجد نموذج LLM محمّل)"
                            },
                            color = ExecutiveGoldSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Text(
                        text = when {
                            isLoadingModel -> "جاري تحضير النموذج في الذاكرة..."
                            activeItem != null && isLoadedInMemory -> "${activeItem.spec.name} • محمّل وجاهز دون إنترنت"
                            activeItem != null -> "${activeItem.spec.name} • جاهز على الجهاز ($downloadedCount نماذج)"
                            else -> "يمكنك تحميل باقة النماذج (خفيف/متوسط/قوي) أو استيراد ملف GGUF لتشغيل ذكاء محلي حقيقي"
                        },
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "المهمة: $presetBadgeAr • Tokens: $maxTokens • Temp: ${String.format(Locale.US, "%.2f", temperature)}",
                        color = ExecutiveGoldSoft.copy(alpha = 0.85f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                    OutlinedButton(
                        onClick = onOpenModelManager,
                        border = BorderStroke(1.dp, ExecutiveGold),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("advisor_banner_manage_models_btn")
                    ) {
                        Text("النماذج", color = ExecutiveGoldSoft, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenAiControls,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("advisor_banner_ai_controls_btn")
                    ) {
                        Text("ضبط المهام", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                    }
                }
            }
            if (!lastError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advisor_banner_last_error")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = "تنبيه المحرك",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = lastError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelManagerSheetContent(
    uiState: LocalSmartAdvisorUiState,
    onDownloadModel: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onActivateModel: (String) -> Unit,
    onUnloadModel: () -> Unit,
    onRequestDeleteModel: (ManagedLlmModelItem) -> Unit,
    onSetThreads: (Int) -> Unit,
    onImportCustomClick: () -> Unit,
    onClose: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("llm_models_lazy_column"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "sheet_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("إدارة نماذج الذكاء الاصطناعي المحلية", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        val ramStr = if (uiState.runtime.deviceTotalRamGb > 0.1) {
                            String.format(Locale.US, "رام %.1f GB", uiState.runtime.deviceTotalRamGb)
                        } else {
                            "جهاز Android"
                        }
                        val storageStr = String.format(Locale.US, "متاح %.1f GB", uiState.runtime.freeStorageGb)
                        Text(
                            "$ramStr • $storageStr • صيغة GGUF محلية",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                    }
                }

                if (!uiState.runtime.is64BitSupported) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "تنبيه: تشغيل نماذج LLM المحلية يتطلب معمارية 64-بت؛ على هذا الجهاز سيعمل المحرك التحليلي الفوري.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Threads selector + Import button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("الخيوط:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        listOf(2, 4, 6).forEach { count ->
                            FilterChip(
                                selected = uiState.runtime.threads == count,
                                onClick = { onSetThreads(count) },
                                label = { Text("$count", fontSize = 11.sp) },
                                modifier = Modifier.testTag("llm_threads_$count")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onImportCustomClick,
                        modifier = Modifier.testTag("llm_import_custom_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("استيراد GGUF", fontSize = 12.sp)
                    }
                }
                HorizontalDivider()
            }
        }

        items(items = uiState.models, key = { it.spec.id }) { item ->
            ModelTierCard(
                item = item,
                deviceTotalRamGb = uiState.runtime.deviceTotalRamGb,
                isLoadingModel = uiState.runtime.isLoadingModel && uiState.runtime.activeModelId == item.spec.id,
                onDownload = { onDownloadModel(item.spec.id) },
                onCancel = { onCancelDownload(item.spec.id) },
                onActivate = { onActivateModel(item.spec.id) },
                onUnload = onUnloadModel,
                onDelete = { onRequestDeleteModel(item) }
            )
        }

        item(key = "sheet_bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ModelTierCard(
    item: ManagedLlmModelItem,
    deviceTotalRamGb: Double,
    isLoadingModel: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit
) {
    val tierColor = when (item.spec.tier) {
        ModelTier.LITE -> Color(0xFF0284C7)
        ModelTier.BALANCED -> Color(0xFF16A34A)
        ModelTier.STRONG -> Color(0xFF9333EA)
        ModelTier.CUSTOM -> ExecutiveGold
    }
    val lowRamWarning = deviceTotalRamGb > 0.5 && (deviceTotalRamGb + 0.4) < item.spec.minRamGb

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (item.isSelected) 1.6.dp else 1.dp,
            color = if (item.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("llm_model_card_${item.spec.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = tierColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${item.spec.tier.labelAr} • ${item.spec.tier.badgeAr}",
                        color = tierColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "${LocalLlmCatalog.formatBytes(item.spec.expectedSizeBytes)} • ${item.spec.tier.ramHintAr}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(item.spec.name, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            Text(item.spec.subtitleAr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.spec.capabilitiesAr, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)

            if (lowRamWarning) {
                Text(
                    "تنبيه: الذاكرة العشوائية لجهازك قد لا تكفي لتشغيل هذا الحجم بسلاسة.",
                    fontSize = 11.sp,
                    color = Color(0xFFD97706),
                    fontWeight = FontWeight.SemiBold
                )
            }

            when (val st = item.installState) {
                is ModelInstallState.NotDownloaded -> {
                    if (item.spec.downloadUrl != null) {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("llm_download_${item.spec.id}")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تحميل النموذج (${LocalLlmCatalog.formatBytes(item.spec.expectedSizeBytes)})")
                        }
                    }
                }
                is ModelInstallState.Downloading -> {
                    val fraction = if (st.totalBytes > 0L) (st.bytesRead.toFloat() / st.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val statusCaption = if (st.speedBytesPerSec > 0L) {
                            val speedMb = st.speedBytesPerSec / (1024.0 * 1024.0)
                            "${LocalLlmCatalog.formatBytes(st.bytesRead)} / ${LocalLlmCatalog.formatBytes(st.totalBytes)} (${String.format(Locale.US, "%.1f", speedMb)} MB/s)"
                        } else if (st.bytesRead > 0L) {
                            "${LocalLlmCatalog.formatBytes(st.bytesRead)} / ${LocalLlmCatalog.formatBytes(st.totalBytes)} • استئناف تلقائي بالخلفية"
                        } else {
                            "جاري التنزيل في الخلفية (${LocalLlmCatalog.formatBytes(st.totalBytes)})..."
                        }
                        Text(
                            text = statusCaption,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("llm_cancel_${item.spec.id}")
                        ) {
                            Text("إلغاء", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                is ModelInstallState.Downloaded -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            enabled = !isLoadingModel,
                            onClick = onActivate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("llm_activate_${item.spec.id}")
                        ) {
                            if (isLoadingModel) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(
                                    imageVector = if (item.isSelected) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    isLoadingModel -> "جاري التحميل..."
                                    item.isLoadedInMemory -> "نشط في الذاكرة ✓"
                                    item.isSelected -> "مختار • تشغيل الآن"
                                    else -> "تفعيل هذا النموذج"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.isLoadedInMemory) {
                            OutlinedButton(onClick = onUnload) {
                                Text("تفريغ", fontSize = 11.sp)
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("llm_delete_${item.spec.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف النموذج", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                is ModelInstallState.Error -> {
                    Text(st.message, color = MaterialTheme.colorScheme.error, fontSize = 11.5.sp)
                    if (item.spec.downloadUrl != null) {
                        OutlinedButton(
                            onClick = onDownload,
                            modifier = Modifier.testTag("llm_retry_${item.spec.id}")
                        ) {
                            Text("إعادة المحاولة")
                        }
                    }
                }
            }
        }
    }
}
