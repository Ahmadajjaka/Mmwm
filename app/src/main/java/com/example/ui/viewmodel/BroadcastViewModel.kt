package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.notifications.LocalAlertNotifier
import com.example.data.repository.AppBroadcast
import com.example.data.repository.BroadcastRepository
import com.example.data.repository.BroadcastSeverity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BroadcastUiState(
    val broadcasts: List<AppBroadcast> = emptyList(),
    val latestUnseen: AppBroadcast? = null,
    val isPublishing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class BroadcastViewModel @Inject constructor(
    private val broadcastRepository: BroadcastRepository,
    private val localAlertNotifier: LocalAlertNotifier
) : ViewModel() {

    private val _isPublishing = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val allBroadcasts: StateFlow<List<AppBroadcast>> = broadcastRepository.observeBroadcasts()
        .onEach { list ->
            if (list.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        broadcastRepository.processAndNotifyNewBroadcasts(localAlertNotifier, list)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uiState: StateFlow<BroadcastUiState> = combine(
        allBroadcasts,
        broadcastRepository.dismissedIds,
        _isPublishing,
        _statusMessage,
        _errorMessage
    ) { list, dismissed, publishing, status, error ->
        BroadcastUiState(
            broadcasts = list,
            latestUnseen = list.firstOrNull { it.id !in dismissed },
            isPublishing = publishing,
            statusMessage = status,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BroadcastUiState())

    fun dismissLatestBanner(broadcastId: String) {
        broadcastRepository.dismissBroadcast(broadcastId)
    }

    fun markAllSeen() {
        broadcastRepository.markAllBroadcastsSeen(allBroadcasts.value.map { it.id })
    }

    fun publishBroadcast(
        title: String,
        message: String,
        severity: BroadcastSeverity,
        actorEmail: String
    ) {
        if (_isPublishing.value) return
        viewModelScope.launch {
            _isPublishing.value = true
            _statusMessage.value = null
            _errorMessage.value = null
            broadcastRepository.publishBroadcast(title, message, severity, actorEmail)
                .onSuccess {
                    _statusMessage.value = "تم إرسال الإشعار لجميع مستخدمي التطبيق بنجاح ✓"
                }
                .onFailure {
                    _errorMessage.value = it.localizedMessage ?: "تعذر إرسال الإشعار العام"
                }
            _isPublishing.value = false
        }
    }

    fun deleteBroadcast(broadcastId: String) {
        viewModelScope.launch {
            _statusMessage.value = null
            _errorMessage.value = null
            broadcastRepository.deleteBroadcast(broadcastId)
                .onSuccess { _statusMessage.value = "تم حذف الإشعار العام" }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "تعذر حذف الإشعار" }
        }
    }
}
