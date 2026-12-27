package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.StressTestBenchmarks
import com.example.data.local.StressTestCounts
import com.example.data.local.StressTestManager
import com.example.data.local.StressTestPreset
import com.example.data.local.StressTestProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StressTestUiState(
    val selectedPreset: StressTestPreset = StressTestPreset.FULL,
    val counts: StressTestCounts = StressTestCounts(),
    val progress: StressTestProgress? = null,
    val benchmarks: StressTestBenchmarks? = null,
    val isRunning: Boolean = false,
    val isCleaning: Boolean = false,
    val isBenchmarking: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val isBusy: Boolean get() = isRunning || isCleaning || isBenchmarking
}

@HiltViewModel
class StressTestViewModel @Inject constructor(
    private val stressTestManager: StressTestManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(StressTestUiState())
    val uiState: StateFlow<StressTestUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        refreshCounts()
    }

    fun selectPreset(preset: StressTestPreset) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(selectedPreset = preset, statusMessage = null, errorMessage = null) }
    }

    fun refreshCounts() {
        viewModelScope.launch {
            runCatching { stressTestManager.getCurrentCounts() }
                .onSuccess { counts ->
                    _uiState.update { it.copy(counts = counts) }
                }
        }
    }

    fun startStressTest(preset: StressTestPreset = _uiState.value.selectedPreset) {
        if (_uiState.value.isBusy) return
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedPreset = preset,
                    isRunning = true,
                    statusMessage = null,
                    errorMessage = null,
                    progress = StressTestProgress("جاري التحضير...", 0, preset.categoryCount + preset.productCount + preset.invoiceCount)
                )
            }
            try {
                val results = stressTestManager.runStressTest(preset) { progress ->
                    _uiState.update { it.copy(progress = progress) }
                }
                val updatedCounts = stressTestManager.getCurrentCounts()
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progress = null,
                        benchmarks = results,
                        counts = updatedCounts,
                        statusMessage = "اكتمل اختبار التحمل بنجاح (${preset.categoryCount} تصنيف، ${preset.productCount} صنف و${preset.invoiceCount} فاتورة)."
                    )
                }
            } catch (_: CancellationException) {
                val updatedCounts = runCatching { stressTestManager.getCurrentCounts() }.getOrElse { _uiState.value.counts }
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progress = null,
                        counts = updatedCounts,
                        statusMessage = "تم إيقاف الاختبار. يمكنك حذف بيانات الاختبار الجزئية في أي وقت."
                    )
                }
            } catch (e: Exception) {
                val updatedCounts = runCatching { stressTestManager.getCurrentCounts() }.getOrElse { _uiState.value.counts }
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progress = null,
                        counts = updatedCounts,
                        errorMessage = e.localizedMessage ?: "حدث خطأ أثناء تنفيذ اختبار التحمل"
                    )
                }
            }
        }
    }

    fun cancelActiveRun() {
        activeJob?.cancel()
        activeJob = null
    }

    fun runBenchmarksOnly() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBenchmarking = true, statusMessage = null, errorMessage = null) }
            runCatching { stressTestManager.runBenchmarksOnly() }
                .onSuccess { results ->
                    val counts = runCatching { stressTestManager.getCurrentCounts() }.getOrElse { _uiState.value.counts }
                    _uiState.update {
                        it.copy(
                            isBenchmarking = false,
                            benchmarks = results,
                            counts = counts,
                            statusMessage = "تم تحديث قياسات السرعة بنجاح."
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isBenchmarking = false,
                            errorMessage = e.localizedMessage ?: "تعذر قياس سرعة الاستعلامات"
                        )
                    }
                }
        }
    }

    fun clearStressTestData() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCleaning = true,
                    statusMessage = null,
                    errorMessage = null,
                    progress = StressTestProgress("جاري حذف بيانات الاختبار فقط...", 0, 1)
                )
            }
            runCatching { stressTestManager.clearStressTestData() }
                .onSuccess { updatedCounts ->
                    _uiState.update {
                        it.copy(
                            isCleaning = false,
                            progress = null,
                            counts = updatedCounts,
                            benchmarks = null,
                            statusMessage = "تم حذف جميع بيانات الاختبار مع بقاء بيانات المتجر الحقيقية سليمة."
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isCleaning = false,
                            progress = null,
                            errorMessage = "تعذر حذف بعض بيانات الاختبار (قد تكون مرتبطة بفاتورة حقيقية): ${e.localizedMessage.orEmpty()}"
                        )
                    }
                }
        }
    }
}
