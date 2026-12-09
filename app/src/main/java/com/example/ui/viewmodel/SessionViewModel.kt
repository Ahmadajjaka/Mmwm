package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.ProfitFormulaMode
import com.example.ui.theme.ThemeMode
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface AuthGateState {
    data object Splash : AuthGateState
    data class Welcome(val hasAdmin: Boolean) : AuthGateState
    data object FirstRunSetup : AuthGateState
    data object PinLogin : AuthGateState
    data class Authenticated(val session: ActiveSession) : AuthGateState
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val activeUsers: StateFlow<List<UserEntity>> = authRepository.activeUsers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSession: StateFlow<ActiveSession?> = authRepository.activeSession

    private val _gateState = MutableStateFlow<AuthGateState>(AuthGateState.Splash)
    val gateState: StateFlow<AuthGateState> = _gateState.asStateFlow()

    private val _hasAdmin = MutableStateFlow(false)
    val hasAdmin: StateFlow<Boolean> = _hasAdmin.asStateFlow()

    private val _firebaseUser = MutableStateFlow<FirebaseUser?>(null)
    val firebaseUser: StateFlow<FirebaseUser?> = _firebaseUser.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var cachedHasAdmin: Boolean = false
    private val hasAdminLoaded = CompletableDeferred<Boolean>()

    init {
        viewModelScope.launch {
            val adminExists = withContext(Dispatchers.IO) { authRepository.hasAdminAccount() }
            cachedHasAdmin = adminExists
            _hasAdmin.value = adminExists
            hasAdminLoaded.complete(adminExists)

            val prefs = withContext(Dispatchers.IO) { preferencesRepository.preferences.first() }
            if (prefs.firebaseCloudEnabled) {
                _firebaseUser.value = authRepository.getCurrentFirebaseUser()
                if (adminExists && _firebaseUser.value == null) {
                    val adminLinked = withContext(Dispatchers.IO) {
                        authRepository.getAdminUser()?.firebaseUid != null
                    }
                    if (adminLinked) {
                        val silentUser = withContext(Dispatchers.IO) {
                            authRepository.attemptSilentGoogleSignIn()
                        }
                        if (silentUser != null) _firebaseUser.value = silentUser
                    }
                }
            } else {
                _firebaseUser.value = null
            }
        }
    }

    fun refreshFirebaseUserState() {
        viewModelScope.launch {
            val prefs = withContext(Dispatchers.IO) { preferencesRepository.preferences.first() }
            _firebaseUser.value = if (prefs.firebaseCloudEnabled) {
                authRepository.getCurrentFirebaseUser()
            } else {
                null
            }
        }
    }

    fun handleLocalDatabaseReset() {
        authRepository.lockSession()
        cachedHasAdmin = false
        _hasAdmin.value = false
        _errorMessage.value = null
        _gateState.value = AuthGateState.FirstRunSetup
    }

    fun onSplashFinished() {
        viewModelScope.launch {
            val adminExists = hasAdminLoaded.await()
            cachedHasAdmin = adminExists
            _hasAdmin.value = adminExists
            if (_gateState.value == AuthGateState.Splash) {
                _gateState.value = AuthGateState.PinLogin
            }
        }
    }

    fun openFirstRunSetup() {
        _errorMessage.value = null
        _gateState.value = AuthGateState.FirstRunSetup
    }

    fun backToLogin() {
        _errorMessage.value = null
        _gateState.value = AuthGateState.PinLogin
    }

    fun proceedFromWelcome() {
        val current = _gateState.value
        val hasAdminFlag = if (current is AuthGateState.Welcome) current.hasAdmin else cachedHasAdmin
        _gateState.value = if (hasAdminFlag) AuthGateState.PinLogin else AuthGateState.FirstRunSetup
    }

    fun reopenWelcome() {
        _errorMessage.value = null
        _gateState.value = AuthGateState.Welcome(hasAdmin = cachedHasAdmin)
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            _statusMessage.value = null
            preferencesRepository.setFirebaseCloudEnabled(true)
            authRepository.signInWithGoogle(activityContext)
                .onSuccess { user ->
                    _firebaseUser.value = user
                    preferencesRepository.recordCloudError("")
                    _statusMessage.value = "تم ربط حساب Google (${user.email ?: user.uid}) بنجاح ✓"
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "فشل تسجيل الدخول السحابي"
                    _errorMessage.value = msg
                    preferencesRepository.recordCloudError(msg)
                }
            _isBusy.value = false
        }
    }

    fun completeFirstRunSetup(
        adminName: String,
        pin: String,
        initialExchangeRate: Double,
        biometricEnabled: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            authRepository.setupSingleAdmin(
                adminName = adminName,
                pin = pin,
                initialExchangeRate = initialExchangeRate,
                biometricEnabled = biometricEnabled,
                firebaseUser = _firebaseUser.value
            ).onSuccess {
                cachedHasAdmin = true
                _hasAdmin.value = true
                authRepository.activeSession.value?.let { session ->
                    _gateState.value = AuthGateState.Authenticated(session)
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage
            }
            _isBusy.value = false
        }
    }

    fun loginWithPin(userId: String, pin: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            authRepository.loginWithPin(userId, pin)
                .onSuccess { session ->
                    _gateState.value = AuthGateState.Authenticated(session)
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage
                }
            _isBusy.value = false
        }
    }

    fun unlockAdminWithBiometric() {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            authRepository.unlockAdminWithBiometric()
                .onSuccess { session ->
                    _gateState.value = AuthGateState.Authenticated(session)
                }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage
                }
            _isBusy.value = false
        }
    }

    fun lockApp() {
        authRepository.lockSession()
        _gateState.value = AuthGateState.PinLogin
    }

    suspend fun verifyAdminPin(pin: String, actionLabel: String): Boolean {
        return withContext(Dispatchers.IO) {
            authRepository.verifyAdminPin(pin, actionLabel).getOrDefault(false)
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    fun setDigitStyle(style: DigitStyle) = viewModelScope.launch { preferencesRepository.setDigitStyle(style) }
    fun setProfitFormulaMode(mode: ProfitFormulaMode) = viewModelScope.launch { preferencesRepository.setProfitFormulaMode(mode) }
    fun setDisplayCurrency(currency: CurrencyCode) = viewModelScope.launch { preferencesRepository.setDisplayCurrency(currency) }
}
