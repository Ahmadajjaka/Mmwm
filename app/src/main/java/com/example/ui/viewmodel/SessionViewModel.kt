package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.AuthRepository
import com.example.data.repository.LicenseRepository
import com.example.data.repository.LicenseStatus
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.ProfitFormulaMode
import com.example.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface AuthGateState {
    data object Splash : AuthGateState
    data object LicenseRequired : AuthGateState
    data class Welcome(val hasAdmin: Boolean) : AuthGateState
    data object FirstRunSetup : AuthGateState
    data object PinLogin : AuthGateState
    data class Authenticated(val session: ActiveSession) : AuthGateState
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val licenseRepository: LicenseRepository
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val activeUsers: StateFlow<List<UserEntity>> = authRepository.activeUsers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSession: StateFlow<ActiveSession?> = authRepository.activeSession

    val licenseStatus: StateFlow<LicenseStatus> = licenseRepository.status

    val deviceDisplayFingerprint: String
        get() = licenseRepository.deviceDisplayCode

    private val _gateState = MutableStateFlow<AuthGateState>(AuthGateState.Splash)
    val gateState: StateFlow<AuthGateState> = _gateState.asStateFlow()

    private val _hasAdmin = MutableStateFlow(false)
    val hasAdmin: StateFlow<Boolean> = _hasAdmin.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isLicenseBusy = MutableStateFlow(false)
    val isLicenseBusy: StateFlow<Boolean> = _isLicenseBusy.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _licenseErrorMessage = MutableStateFlow<String?>(null)
    val licenseErrorMessage: StateFlow<String?> = _licenseErrorMessage.asStateFlow()

    private val _licenseCooldownSeconds = MutableStateFlow(0L)
    val licenseCooldownSeconds: StateFlow<Long> = _licenseCooldownSeconds.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _hasRecoverableExpiredLicense = MutableStateFlow(false)
    val hasRecoverableExpiredLicense: StateFlow<Boolean> = _hasRecoverableExpiredLicense.asStateFlow()

    private var cachedHasAdmin: Boolean = false
    private val hasAdminLoaded = CompletableDeferred<Boolean>()
    private val licenseLoaded = CompletableDeferred<Boolean>()

    init {
        viewModelScope.launch {
            val licensed = licenseRepository.verifyLocalLicense()
            _hasRecoverableExpiredLicense.value = withContext(Dispatchers.IO) {
                !licensed && licenseRepository.hasRecoverableExpiredLicense()
            }
            _licenseCooldownSeconds.value = withContext(Dispatchers.IO) {
                licenseRepository.remainingCooldownSeconds()
            }
            licenseLoaded.complete(licensed)

            val adminExists = withContext(Dispatchers.IO) { authRepository.hasAdminAccount() }
            cachedHasAdmin = adminExists
            _hasAdmin.value = adminExists
            hasAdminLoaded.complete(adminExists)
        }
    }

    private suspend fun requireLicenseOrLock(): Boolean {
        val licensed = licenseRepository.verifyLocalLicense()
        if (!licensed) {
            authRepository.lockSession()
            _licenseCooldownSeconds.value = withContext(Dispatchers.IO) {
                licenseRepository.remainingCooldownSeconds()
            }
            _gateState.value = AuthGateState.LicenseRequired
        }
        return licensed
    }

    fun recheckLicenseIntegrity() {
        viewModelScope.launch {
            if (_gateState.value == AuthGateState.Splash) return@launch
            requireLicenseOrLock()
        }
    }

    fun pingLicensedDeviceHeartbeatIfOnline() {
        viewModelScope.launch {
            val activeNow = licenseRepository.syncLicensedDeviceWithServerIfOnline()
            _hasRecoverableExpiredLicense.value = withContext(Dispatchers.IO) {
                !activeNow && licenseRepository.hasRecoverableExpiredLicense()
            }
            if (!activeNow && _gateState.value != AuthGateState.Splash && _gateState.value != AuthGateState.LicenseRequired) {
                authRepository.lockSession()
                _gateState.value = AuthGateState.LicenseRequired
            }
        }
    }

    fun checkRemoteLicenseRenewal() {
        viewModelScope.launch {
            if (_isLicenseBusy.value) return@launch
            _isLicenseBusy.value = true
            _licenseErrorMessage.value = null
            val restored = licenseRepository.syncLicensedDeviceWithServerIfOnline()
            _hasRecoverableExpiredLicense.value = withContext(Dispatchers.IO) {
                !restored && licenseRepository.hasRecoverableExpiredLicense()
            }
            if (restored) {
                _licenseCooldownSeconds.value = 0L
                val adminExists = hasAdminLoaded.await()
                cachedHasAdmin = adminExists
                _hasAdmin.value = adminExists
                _statusMessage.value = "تم التحقق من تجديد الترخيص بنجاح."
                _gateState.value = AuthGateState.PinLogin
            } else {
                _licenseErrorMessage.value = "لم يتم العثور على تجديد نشط بعد. تأكد من الاتصال بالإنترنت أو أدخل مفتاحاً جديداً."
            }
            _isLicenseBusy.value = false
        }
    }

    fun activateLicenseKey(rawKey: String) {
        viewModelScope.launch {
            if (_isLicenseBusy.value) return@launch
            _isLicenseBusy.value = true
            _licenseErrorMessage.value = null
            licenseRepository.activateWithKey(rawKey)
                .onSuccess {
                    _licenseCooldownSeconds.value = 0L
                    _licenseErrorMessage.value = null
                    _hasRecoverableExpiredLicense.value = false
                    val adminExists = hasAdminLoaded.await()
                    cachedHasAdmin = adminExists
                    _hasAdmin.value = adminExists
                    _statusMessage.value = "تم تفعيل الترخيص بنجاح وربطه بهذا الجهاز."
                    _gateState.value = AuthGateState.PinLogin
                }
                .onFailure { err ->
                    _licenseCooldownSeconds.value = withContext(Dispatchers.IO) {
                        licenseRepository.remainingCooldownSeconds()
                    }
                    _licenseErrorMessage.value = err.message ?: "تعذر تفعيل مفتاح الترخيص."
                }
            _isLicenseBusy.value = false
        }
    }

    fun clearLicenseError() {
        _licenseErrorMessage.value = null
    }

    fun handleLocalDatabaseReset() {
        viewModelScope.launch {
            authRepository.lockSession()
            cachedHasAdmin = false
            _hasAdmin.value = false
            _errorMessage.value = null
            if (!requireLicenseOrLock()) return@launch
            _gateState.value = AuthGateState.FirstRunSetup
        }
    }

    fun onSplashFinished() {
        viewModelScope.launch {
            val licensed = licenseLoaded.await() && licenseRepository.verifyLocalLicense()
            val adminExists = hasAdminLoaded.await()
            cachedHasAdmin = adminExists
            _hasAdmin.value = adminExists
            if (_gateState.value == AuthGateState.Splash) {
                if (licensed) {
                    _gateState.value = AuthGateState.PinLogin
                } else {
                    _licenseCooldownSeconds.value = withContext(Dispatchers.IO) {
                        licenseRepository.remainingCooldownSeconds()
                    }
                    _gateState.value = AuthGateState.LicenseRequired
                }
            }
        }
    }

    fun openFirstRunSetup() {
        viewModelScope.launch {
            if (!requireLicenseOrLock()) return@launch
            _errorMessage.value = null
            _gateState.value = AuthGateState.FirstRunSetup
        }
    }

    fun backToLogin() {
        viewModelScope.launch {
            if (!requireLicenseOrLock()) return@launch
            _errorMessage.value = null
            _gateState.value = AuthGateState.PinLogin
        }
    }

    fun proceedFromWelcome() {
        viewModelScope.launch {
            if (!requireLicenseOrLock()) return@launch
            val current = _gateState.value
            val hasAdminFlag = if (current is AuthGateState.Welcome) current.hasAdmin else cachedHasAdmin
            _gateState.value = if (hasAdminFlag) AuthGateState.PinLogin else AuthGateState.FirstRunSetup
        }
    }

    fun reopenWelcome() {
        viewModelScope.launch {
            if (!requireLicenseOrLock()) return@launch
            _errorMessage.value = null
            _gateState.value = AuthGateState.Welcome(hasAdmin = cachedHasAdmin)
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun completeFirstRunSetup(
        adminName: String,
        pin: String,
        initialExchangeRate: Double,
        biometricEnabled: Boolean
    ) {
        viewModelScope.launch {
            if (!requireLicenseOrLock()) return@launch
            _isBusy.value = true
            _errorMessage.value = null
            authRepository.setupSingleAdmin(
                adminName = adminName,
                pin = pin,
                initialExchangeRate = initialExchangeRate,
                biometricEnabled = biometricEnabled,
                firebaseUser = null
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

    fun loginWithPin(
        userId: String,
        pin: String,
        onSecurityAlertCapture: (suspend () -> String?)? = null
    ) {
        viewModelScope.launch {
            if (!requireLicenseOrLock()) return@launch
            _isBusy.value = true
            _errorMessage.value = null
            authRepository.loginWithPin(userId, pin, onSecurityAlertCapture)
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
            if (!requireLicenseOrLock()) return@launch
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
        viewModelScope.launch {
            authRepository.lockSession()
            if (!requireLicenseOrLock()) return@launch
            _gateState.value = AuthGateState.PinLogin
        }
    }

    suspend fun verifyAdminPin(
        pin: String,
        actionLabel: String,
        onSecurityAlertCapture: (suspend () -> String?)? = null
    ): Boolean {
        if (!licenseRepository.verifyLocalLicense()) return false
        return withContext(Dispatchers.IO) {
            authRepository.verifyAdminPin(pin, actionLabel, onSecurityAlertCapture).getOrDefault(false)
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    fun setWinterSnowEffectMode(mode: com.example.data.preferences.WinterSnowEffectMode) = viewModelScope.launch {
        preferencesRepository.setWinterSnowEffectMode(mode)
    }
    fun setDigitStyle(style: DigitStyle) = viewModelScope.launch { preferencesRepository.setDigitStyle(style) }
    fun setProfitFormulaMode(mode: ProfitFormulaMode) = viewModelScope.launch { preferencesRepository.setProfitFormulaMode(mode) }
    fun setDisplayCurrency(currency: CurrencyCode) = viewModelScope.launch { preferencesRepository.setDisplayCurrency(currency) }
    fun setSecurityCaptureOnFailedPin(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.setSecurityCaptureOnFailedPin(enabled)
    }
}
