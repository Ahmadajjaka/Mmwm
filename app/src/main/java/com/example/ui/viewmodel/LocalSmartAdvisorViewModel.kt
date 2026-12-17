package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.LocalAdvisorCoordinator
import com.example.core.ai.LocalAiGenerationConfig
import com.example.core.ai.LocalLlmRuntimeState
import com.example.core.ai.ManagedLlmModelItem
import com.example.data.local.entity.AdvisorMessageEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.AuthRepository
import com.example.domain.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LocalSmartAdvisorUiState(
    val messages: List<AdvisorMessageEntity> = emptyList(),
    val models: List<ManagedLlmModelItem> = emptyList(),
    val runtime: LocalLlmRuntimeState = LocalLlmRuntimeState(),
    val isProcessingQuestion: Boolean = false,
    val activeGroundingBadge: String? = null,
    val preferences: AppPreferences = AppPreferences(),
    val canViewProfits: Boolean = true,
    val canViewCostPrice: Boolean = true,
    val statusMessage: String? = null
)

@HiltViewModel
class LocalSmartAdvisorViewModel @Inject constructor(
    private val coordinator: LocalAdvisorCoordinator,
    private val preferencesRepository: PreferencesRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val localStatus = MutableStateFlow<String?>(null)

    private val baseFlow = combine(
        coordinator.messages,
        coordinator.modelsState,
        coordinator.runtimeState,
        coordinator.isProcessingQuestion,
        coordinator.activeGroundingBadge
    ) { messages, models, runtime, processing, badge ->
        AdvisorStreamSlice(messages, models, runtime, processing, badge)
    }

    val uiState: StateFlow<LocalSmartAdvisorUiState> = combine(
        baseFlow,
        preferencesRepository.preferences,
        authRepository.activeSession,
        coordinator.llmStatusMessage,
        localStatus
    ) { slice, prefs, session, llmMsg, vmMsg ->
        val isAdmin = session?.role == UserRole.ADMIN
        val canProfits = isAdmin || (session?.permissions?.canViewProfits == true)
        val canCost = isAdmin || (session?.permissions?.canViewCostPrice == true)
        LocalSmartAdvisorUiState(
            messages = slice.messages,
            models = slice.models,
            runtime = slice.runtime,
            isProcessingQuestion = slice.processing,
            activeGroundingBadge = slice.badge,
            preferences = prefs,
            canViewProfits = canProfits,
            canViewCostPrice = canCost,
            statusMessage = vmMsg ?: llmMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LocalSmartAdvisorUiState()
    )

    fun sendQuestion(question: String) {
        val state = uiState.value
        if (question.isBlank() || state.isProcessingQuestion) return
        viewModelScope.launch {
            coordinator.askQuestion(
                rawQuestion = question,
                reportOverride = null,
                digitStyle = state.preferences.digitStyle,
                canViewProfits = state.canViewProfits,
                canViewCostPrice = state.canViewCostPrice
            )
        }
    }

    fun stopGeneration() = coordinator.stopGeneration()

    fun clearChat() {
        viewModelScope.launch {
            coordinator.clearHistory()
            localStatus.value = "تم مسح سجل المحادثة"
        }
    }

    fun downloadModel(modelId: String) = coordinator.downloadModel(modelId)

    fun cancelDownload(modelId: String) = coordinator.cancelDownload(modelId)

    fun activateModel(modelId: String) {
        viewModelScope.launch {
            coordinator.activateModel(modelId)
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            coordinator.unloadModel()
            localStatus.value = "تم تفريغ النموذج من الذاكرة"
        }
    }

    fun deleteModel(modelId: String) {
        viewModelScope.launch {
            coordinator.deleteModel(modelId)
        }
    }

    fun setThreads(threads: Int) {
        viewModelScope.launch {
            coordinator.setThreads(threads)
        }
    }

    fun importCustomGguf(uri: Uri) {
        viewModelScope.launch {
            coordinator.importCustomGguf(uri)
        }
    }

    fun updateAiConfig(config: LocalAiGenerationConfig) {
        viewModelScope.launch {
            coordinator.updateAiConfig(config)
                .onSuccess { localStatus.value = "تم حفظ وتطبيق إعدادات الذكاء الاصطناعي ✓" }
                .onFailure { localStatus.value = it.localizedMessage ?: "تعذر حفظ إعدادات الذكاء الاصطناعي" }
        }
    }

    fun resetAiConfigDefaults() {
        viewModelScope.launch {
            coordinator.resetAiConfigDefaults()
            localStatus.value = "تمت استعادة الإعدادات الافتراضية للذكاء الاصطناعي"
        }
    }

    fun clearStatusMessage() {
        localStatus.value = null
        coordinator.clearStatusMessage()
    }

    private data class AdvisorStreamSlice(
        val messages: List<AdvisorMessageEntity>,
        val models: List<ManagedLlmModelItem>,
        val runtime: LocalLlmRuntimeState,
        val processing: Boolean,
        val badge: String?
    )
}
