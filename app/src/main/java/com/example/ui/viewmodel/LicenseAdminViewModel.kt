package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AdminAuditLogRecord
import com.example.data.repository.AuthRepository
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseRepository
import com.example.data.repository.LicenseTypeOption
import com.example.data.repository.OwnerGateStatus
import com.example.data.repository.OwnerSessionVerificationResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface OwnerGateLockUiState {
    data object Unknown : OwnerGateLockUiState
    data object Syncing : OwnerGateLockUiState
    data object LockedOnServer : OwnerGateLockUiState
    data object UnlockedOnServer : OwnerGateLockUiState
    data class Error(val message: String) : OwnerGateLockUiState
}

data class LicenseAdminUiState(
    val isOwnerVerified: Boolean = false,
    val signedInEmail: String? = null,
    val showSecretAuthDialog: Boolean = false,
    val openConsoleFromLockScreen: Boolean = false,
    val openConsoleAfterMenuVerification: Boolean = false,
    val ownerGateLockState: OwnerGateLockUiState = OwnerGateLockUiState.Unknown,
    val isAuthBusy: Boolean = false,
    val isLoadingList: Boolean = false,
    val isLoadingAuditLogs: Boolean = false,
    val isGenerating: Boolean = false,
    val deletingKey: String? = null,
    val togglingRevokeKey: String? = null,
    val transferringKey: String? = null,
    val renewingKey: String? = null,
    val licenses: List<CloudLicenseRecord> = emptyList(),
    val auditLogs: List<AdminAuditLogRecord> = emptyList(),
    val lastGeneratedLicense: CloudLicenseRecord? = null,
    val lastGeneratedBatch: List<CloudLicenseRecord> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val unauthorizedAlertMessage: String? = null,
    val referenceNowMillis: Long = 0L,
    val clockRollbackDetected: Boolean = false
)

@HiltViewModel
class LicenseAdminViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val licenseRepository: LicenseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LicenseAdminUiState())
    val uiState: StateFlow<LicenseAdminUiState> = _uiState.asStateFlow()

    private var licenseListenerJob: Job? = null
    private var auditListenerJob: Job? = null
    private var sessionCheckJob: Job? = null
    private var secretGateCheckJob: Job? = null
    private var pendingFromLockScreen: Boolean = false
    private var ownerGateLockConfirmed: Boolean = false
    private var verifiedOwnerUid: String? = null

    init {
        refreshOwnerSession(forceTokenRefresh = false)
    }

    fun refreshClockBaseline() {
        val currentList = _uiState.value.licenses
        val serverFloor = currentList.maxOfOrNull { rec ->
            maxOf(
                rec.lastSeenAtMillis ?: 0L,
                rec.activatedAtMillis ?: 0L,
                rec.renewedAtMillis ?: 0L,
                rec.createdAtMillis ?: 0L
            )
        } ?: 0L
        val localEval = licenseRepository.evaluateGlobalClock(extraFloorMs = serverFloor)
        _uiState.update { state ->
            state.copy(
                referenceNowMillis = localEval.effectiveNowMs,
                clockRollbackDetected = localEval.rollbackDetected,
                licenses = state.licenses.map { rec ->
                    rec.copy(
                        referenceNowMillis = localEval.effectiveNowMs,
                        clockRollbackDetected = localEval.rollbackDetected
                    )
                }
            )
        }
        viewModelScope.launch {
            val serverEval = licenseRepository.refreshGlobalClockFromServer(extraFloorMs = serverFloor)
            _uiState.update { state ->
                state.copy(
                    referenceNowMillis = serverEval.effectiveNowMs,
                    clockRollbackDetected = serverEval.rollbackDetected,
                    licenses = state.licenses.map { rec ->
                        rec.copy(
                            referenceNowMillis = serverEval.effectiveNowMs,
                            clockRollbackDetected = serverEval.rollbackDetected
                        )
                    }
                )
            }
        }
    }

    fun refreshOwnerSession(forceTokenRefresh: Boolean = false) {
        if (sessionCheckJob?.isActive == true && !forceTokenRefresh) return
        sessionCheckJob?.cancel()
        sessionCheckJob = viewModelScope.launch {
            val wasVerified = _uiState.value.isOwnerVerified

            if (authRepository.getCurrentFirebaseUser() == null) {
                if (_uiState.value.showSecretAuthDialog) {
                    val gateStatus = licenseRepository.fetchOwnerGateStatus()
                    if (!isGateOpenForCurrentDevice(gateStatus)) {
                        dismissSecretAuthDialog()
                    }
                }
                evictOwnerSession(
                    signOutFirebase = false,
                    alertMessage = if (wasVerified) "تم إنهاء جلسة الإدارة." else null,
                    preserveDialog = _uiState.value.showSecretAuthDialog
                )
                return@launch
            }

            when (
                val check = licenseRepository.verifyServerOwnerSession(
                    forceRefreshToken = forceTokenRefresh,
                    allowBootstrapRegistry = false
                )
            ) {
                is OwnerSessionVerificationResult.Authorized -> {
                    verifiedOwnerUid = check.uid
                    _uiState.update { state ->
                        state.copy(
                            isOwnerVerified = true,
                            signedInEmail = check.email,
                            showSecretAuthDialog = false
                        )
                    }
                    startListeningAll()
                    ensureOwnerGateLocked(forceWrite = !ownerGateLockConfirmed)
                }
                is OwnerSessionVerificationResult.NoActiveSession -> {
                    evictOwnerSession(
                        signOutFirebase = false,
                        alertMessage = if (wasVerified) "تم إنهاء جلسة الإدارة." else null
                    )
                }
                is OwnerSessionVerificationResult.UnauthorizedAccount -> {
                    // Only clear Firebase Auth if the owner was active or attempted owner email;
                    // do not break a customer's personal Google Drive backup session on another email.
                    val shouldSignOut = wasVerified || !check.isDifferentEmail
                    evictOwnerSession(
                        signOutFirebase = shouldSignOut,
                        alertMessage = if (wasVerified) LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE else null
                    )
                }
                is OwnerSessionVerificationResult.TransientFailure -> {
                    if (!wasVerified) {
                        stopListeningAll()
                        _uiState.update {
                            it.copy(
                                isOwnerVerified = false,
                                openConsoleFromLockScreen = false,
                                openConsoleAfterMenuVerification = false
                            )
                        }
                    }
                }
            }
        }
    }

    fun onSecretOwnerGestureTriggered(fromLockScreen: Boolean) {
        val currentlyVerified = _uiState.value.isOwnerVerified
        if (currentlyVerified || licenseRepository.hasCandidateOwnerFirebaseUser()) {
            viewModelScope.launch {
                when (
                    val check = licenseRepository.verifyServerOwnerSession(
                        forceRefreshToken = true,
                        allowBootstrapRegistry = false
                    )
                ) {
                    is OwnerSessionVerificationResult.Authorized -> {
                        verifiedOwnerUid = check.uid
                        startListeningAll()
                        _uiState.update {
                            it.copy(
                                isOwnerVerified = true,
                                signedInEmail = check.email,
                                showSecretAuthDialog = false,
                                openConsoleFromLockScreen = if (fromLockScreen) true else it.openConsoleFromLockScreen,
                                openConsoleAfterMenuVerification = if (!fromLockScreen) true else it.openConsoleAfterMenuVerification
                            )
                        }
                        ensureOwnerGateLocked(forceWrite = !ownerGateLockConfirmed)
                    }
                    is OwnerSessionVerificationResult.UnauthorizedAccount,
                    is OwnerSessionVerificationResult.NoActiveSession -> {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = if (currentlyVerified) LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE else null
                        )
                    }
                    is OwnerSessionVerificationResult.TransientFailure -> {
                        if (currentlyVerified) {
                            _uiState.update {
                                it.copy(
                                    openConsoleFromLockScreen = if (fromLockScreen) true else it.openConsoleFromLockScreen,
                                    openConsoleAfterMenuVerification = if (!fromLockScreen) true else it.openConsoleAfterMenuVerification
                                )
                            }
                        }
                    }
                }
            }
            return
        }

        if (secretGateCheckJob?.isActive == true) return
        secretGateCheckJob = viewModelScope.launch {
            when (licenseRepository.fetchOwnerGateStatus()) {
                OwnerGateStatus.Unlocked,
                OwnerGateStatus.UnlockedForOwnerDevice -> {
                    pendingFromLockScreen = fromLockScreen
                    _uiState.update {
                        it.copy(
                            isOwnerVerified = false,
                            showSecretAuthDialog = true,
                            errorMessage = null,
                            statusMessage = null,
                            unauthorizedAlertMessage = null
                        )
                    }
                }
                OwnerGateStatus.LockedByActiveAdmin,
                OwnerGateStatus.UnavailableOrOffline -> {
                    // Fail closed with total silence: never show Google Sign-In dialog,
                    // spinner, toast, or hint when another admin session is active or offline.
                    pendingFromLockScreen = false
                }
            }
        }
    }

    fun dismissSecretAuthDialog() {
        pendingFromLockScreen = false
        _uiState.update {
            it.copy(
                showSecretAuthDialog = false,
                errorMessage = null
            )
        }
    }

    fun closeConsoleFromLockScreen() {
        _uiState.update { it.copy(openConsoleFromLockScreen = false) }
    }

    fun consumeOpenConsoleAfterMenuVerification() {
        _uiState.update { it.copy(openConsoleAfterMenuVerification = false) }
    }

    fun consumeUnauthorizedAlert() {
        _uiState.update { it.copy(unauthorizedAlertMessage = null) }
    }

    fun signInOwnerWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            if (_uiState.value.isAuthBusy) return@launch
            _uiState.update {
                it.copy(
                    isAuthBusy = true,
                    errorMessage = null,
                    statusMessage = null,
                    unauthorizedAlertMessage = null
                )
            }

            // Re-verify global gate right before invoking Google Sign-In to close TOCTOU windows.
            if (!isGateOpenForCurrentDevice(licenseRepository.fetchOwnerGateStatus())) {
                pendingFromLockScreen = false
                _uiState.update {
                    it.copy(
                        isAuthBusy = false,
                        isOwnerVerified = false,
                        showSecretAuthDialog = false,
                        errorMessage = null
                    )
                }
                return@launch
            }

            authRepository.signInWithGoogle(activityContext, linkToLocalAdmin = false)
                .onSuccess {
                    when (
                        val check = licenseRepository.verifyServerOwnerSession(
                            forceRefreshToken = true,
                            allowBootstrapRegistry = true
                        )
                    ) {
                        is OwnerSessionVerificationResult.Authorized -> {
                            verifiedOwnerUid = check.uid
                            val openFromLock = pendingFromLockScreen
                            pendingFromLockScreen = false
                            ensureOwnerGateLocked(forceWrite = true)
                            licenseRepository.recordOwnerAuthAudit(check.uid, check.email)
                            _uiState.update {
                                it.copy(
                                    isAuthBusy = false,
                                    isOwnerVerified = true,
                                    signedInEmail = check.email,
                                    showSecretAuthDialog = false,
                                    openConsoleFromLockScreen = openFromLock,
                                    openConsoleAfterMenuVerification = !openFromLock,
                                    errorMessage = null,
                                    statusMessage = "تم توثيق حساب المالك بنجاح."
                                )
                            }
                            startListeningAll()
                        }
                        is OwnerSessionVerificationResult.UnauthorizedAccount,
                        is OwnerSessionVerificationResult.NoActiveSession -> {
                            // Mandatory per spec: sign out immediately, clear state, close auth dialog,
                            // display generic message without disclosing owner email or internal details.
                            pendingFromLockScreen = false
                            authRepository.signOutFirebase()
                            stopListeningAll()
                            _uiState.update {
                                it.copy(
                                    isAuthBusy = false,
                                    isOwnerVerified = false,
                                    signedInEmail = null,
                                    showSecretAuthDialog = false,
                                    openConsoleFromLockScreen = false,
                                    openConsoleAfterMenuVerification = false,
                                    errorMessage = null,
                                    unauthorizedAlertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                                )
                            }
                        }
                        is OwnerSessionVerificationResult.TransientFailure -> {
                            pendingFromLockScreen = false
                            authRepository.signOutFirebase()
                            stopListeningAll()
                            _uiState.update {
                                it.copy(
                                    isAuthBusy = false,
                                    isOwnerVerified = false,
                                    signedInEmail = null,
                                    showSecretAuthDialog = false,
                                    errorMessage = null,
                                    unauthorizedAlertMessage = check.message
                                )
                            }
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            errorMessage = err.message ?: "تعذر إتمام التحقق عبر Google."
                        )
                    }
                }
        }
    }

    fun signOutOwnerSession() {
        viewModelScope.launch {
            val email = _uiState.value.signedInEmail ?: authRepository.getCurrentFirebaseUser()?.email
            val uid = verifiedOwnerUid ?: authRepository.getCurrentFirebaseUser()?.uid
            withContext(NonCancellable) {
                if (_uiState.value.isOwnerVerified || licenseRepository.hasCandidateOwnerFirebaseUser()) {
                    // Release global gate lock and write audit log BEFORE signing out Firebase Auth
                    // while `isOwnerAdmin()` is still authorized on Firestore.
                    licenseRepository.setOwnerGateLock(active = false)
                    if (!uid.isNullOrBlank() && !email.isNullOrBlank()) {
                        licenseRepository.recordOwnerSignOutAudit(uid, email)
                    }
                }
                evictOwnerSession(
                    signOutFirebase = true,
                    alertMessage = null
                )
            }
        }
    }

    fun generateLicenseKey(
        note: String,
        licenseType: LicenseTypeOption = LicenseTypeOption.PERMANENT
    ) {
        viewModelScope.launch {
            if (_uiState.value.isGenerating) return@launch
            _uiState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
            licenseRepository.generateCloudLicenseKey(note, licenseType)
                .onSuccess { created ->
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            lastGeneratedLicense = created,
                            statusMessage = "تم توليد مفتاح الترخيص (${licenseType.labelAr}) وحفظه على الخادم بنجاح."
                        )
                    }
                }
                .onFailure { err ->
                    if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                errorMessage = err.message ?: "تعذر توليد مفتاح الترخيص."
                            )
                        }
                    }
                }
        }
    }

    fun generateLicenseBatch(
        count: Int,
        notePrefix: String,
        licenseType: LicenseTypeOption = LicenseTypeOption.PERMANENT
    ) {
        val safeCount = count.coerceIn(1, 25)
        if (safeCount == 1) {
            generateLicenseKey(notePrefix, licenseType)
            return
        }
        viewModelScope.launch {
            if (_uiState.value.isGenerating) return@launch
            _uiState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
            licenseRepository.generateBatchCloudLicenseKeys(safeCount, notePrefix, licenseType)
                .onSuccess { createdList ->
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            lastGeneratedLicense = createdList.firstOrNull(),
                            lastGeneratedBatch = createdList,
                            statusMessage = "تم توليد ${createdList.size} مفاتيح (${licenseType.labelAr}) وحفظها على الخادم بنجاح."
                        )
                    }
                }
                .onFailure { err ->
                    if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                isGenerating = false,
                                errorMessage = err.message ?: "تعذر توليد دفعة المفاتيح."
                            )
                        }
                    }
                }
        }
    }

    fun transferLicenseReset(record: CloudLicenseRecord) {
        viewModelScope.launch {
            if (_uiState.value.transferringKey != null) return@launch
            _uiState.update { it.copy(transferringKey = record.key, errorMessage = null, statusMessage = null) }
            licenseRepository.transferLicenseToNewDevice(record)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            transferringKey = null,
                            statusMessage = "تم فك ارتباط الجهاز القديم للمفتاح ${record.key}. يمكن للزبون التفعيل على جهازه الجديد الآن."
                        )
                    }
                }
                .onFailure { err ->
                    if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                transferringKey = null,
                                errorMessage = err.message ?: "تعذر تحرير الترخيص للنقل."
                            )
                        }
                    }
                }
        }
    }

    fun renewLicenseDuration(
        record: CloudLicenseRecord,
        addDays: Int,
        upgradeToPermanent: Boolean = false
    ) {
        viewModelScope.launch {
            if (_uiState.value.renewingKey != null) return@launch
            _uiState.update { it.copy(renewingKey = record.key, errorMessage = null, statusMessage = null) }
            licenseRepository.renewLicenseDuration(record, addDays, upgradeToPermanent)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            renewingKey = null,
                            statusMessage = if (upgradeToPermanent) {
                                "تمت ترقية المفتاح ${record.key} إلى ترخيص دائم."
                            } else {
                                "تم تمديد صلاحية المفتاح ${record.key} بمقدار +$addDays يوم."
                            }
                        )
                    }
                }
                .onFailure { err ->
                    if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                renewingKey = null,
                                errorMessage = err.message ?: "تعذر تجديد مدة الترخيص."
                            )
                        }
                    }
                }
        }
    }

    fun setLicenseRevoked(key: String, revoked: Boolean) {
        viewModelScope.launch {
            if (_uiState.value.togglingRevokeKey != null) return@launch
            val existing = _uiState.value.licenses.firstOrNull { it.key == key }
            _uiState.update { it.copy(togglingRevokeKey = key, errorMessage = null, statusMessage = null) }
            licenseRepository.setLicenseRevoked(
                licenseKey = key,
                revoked = revoked,
                licenseType = existing?.licenseType ?: LicenseTypeOption.PERMANENT,
                durationDays = existing?.durationDays ?: 0,
                expiresAtMillis = existing?.expiresAtMillis ?: 0L
            )
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            togglingRevokeKey = null,
                            statusMessage = if (revoked) {
                                "تم إيقاف/إلغاء صلاحية المفتاح $key."
                            } else {
                                "تمت إعادة تفعيل المفتاح $key."
                            }
                        )
                    }
                }
                .onFailure { err ->
                    if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                togglingRevokeKey = null,
                                errorMessage = err.message ?: "تعذر تحديث حالة المفتاح."
                            )
                        }
                    }
                }
        }
    }

    fun deleteUnusedLicense(key: String) {
        viewModelScope.launch {
            if (_uiState.value.deletingKey != null) return@launch
            _uiState.update { it.copy(deletingKey = key, errorMessage = null, statusMessage = null) }
            licenseRepository.deleteUnusedCloudLicense(key)
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            deletingKey = null,
                            lastGeneratedLicense = if (state.lastGeneratedLicense?.key == key) null else state.lastGeneratedLicense,
                            statusMessage = "تم حذف المفتاح غير المستخدم ($key)."
                        )
                    }
                }
                .onFailure { err ->
                    if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                        evictOwnerSession(
                            signOutFirebase = true,
                            alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                deletingKey = null,
                                errorMessage = err.message ?: "تعذر حذف المفتاح."
                            )
                        }
                    }
                }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun retryLockOwnerGate() {
        if (!_uiState.value.isOwnerVerified) return
        viewModelScope.launch {
            ensureOwnerGateLocked(forceWrite = true)
        }
    }

    fun recheckOwnerGateStatus() {
        if (!_uiState.value.isOwnerVerified) return
        viewModelScope.launch {
            _uiState.update { it.copy(ownerGateLockState = OwnerGateLockUiState.Syncing) }
            when (licenseRepository.fetchOwnerGateStatus()) {
                OwnerGateStatus.LockedByActiveAdmin,
                OwnerGateStatus.UnlockedForOwnerDevice -> {
                    ownerGateLockConfirmed = true
                    _uiState.update { it.copy(ownerGateLockState = OwnerGateLockUiState.LockedOnServer) }
                }
                OwnerGateStatus.Unlocked -> {
                    ownerGateLockConfirmed = false
                    ensureOwnerGateLocked(forceWrite = true)
                }
                OwnerGateStatus.UnavailableOrOffline -> {
                    ownerGateLockConfirmed = false
                    _uiState.update {
                        it.copy(
                            ownerGateLockState = OwnerGateLockUiState.Error(
                                "تعذر قراءة حالة قفل البوابة من الخادم. تحقق من اتصال الإنترنت."
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun ensureOwnerGateLocked(forceWrite: Boolean) {
        if (!forceWrite && ownerGateLockConfirmed) return
        _uiState.update { it.copy(ownerGateLockState = OwnerGateLockUiState.Syncing) }
        withContext(NonCancellable) {
            val result = licenseRepository.setOwnerGateLock(active = true)
            result.onSuccess {
                ownerGateLockConfirmed = true
                _uiState.update { it.copy(ownerGateLockState = OwnerGateLockUiState.LockedOnServer) }
            }.onFailure { err ->
                ownerGateLockConfirmed = false
                _uiState.update {
                    it.copy(
                        ownerGateLockState = OwnerGateLockUiState.Error(
                            err.message ?: "تعذر تأكيد قفل بوابة الدخول على الخادم."
                        )
                    )
                }
            }
        }
    }

    private suspend fun evictOwnerSession(
        signOutFirebase: Boolean,
        alertMessage: String?,
        preserveDialog: Boolean = false
    ) {
        if (!preserveDialog) {
            pendingFromLockScreen = false
        }
        ownerGateLockConfirmed = false
        verifiedOwnerUid = null
        secretGateCheckJob?.cancel()
        secretGateCheckJob = null
        if (signOutFirebase) {
            authRepository.signOutFirebase()
        }
        stopListeningAll()
        _uiState.update {
            it.copy(
                isAuthBusy = false,
                isGenerating = false,
                deletingKey = null,
                togglingRevokeKey = null,
                transferringKey = null,
                renewingKey = null,
                isOwnerVerified = false,
                signedInEmail = null,
                showSecretAuthDialog = if (preserveDialog) it.showSecretAuthDialog else false,
                openConsoleFromLockScreen = false,
                openConsoleAfterMenuVerification = false,
                ownerGateLockState = OwnerGateLockUiState.Unknown,
                unauthorizedAlertMessage = alertMessage ?: it.unauthorizedAlertMessage
            )
        }
    }

    private fun isGateOpenForCurrentDevice(status: OwnerGateStatus): Boolean =
        status == OwnerGateStatus.Unlocked || status == OwnerGateStatus.UnlockedForOwnerDevice

    private fun startListeningAll() {
        if (licenseListenerJob?.isActive != true) {
            _uiState.update { it.copy(isLoadingList = true) }
            licenseListenerJob = viewModelScope.launch {
                licenseRepository.observeAllCloudLicenses().collect { result ->
                    result.onSuccess { list ->
                        val serverFloor = list.maxOfOrNull { rec ->
                            maxOf(
                                rec.lastSeenAtMillis ?: 0L,
                                rec.activatedAtMillis ?: 0L,
                                rec.renewedAtMillis ?: 0L,
                                rec.createdAtMillis ?: 0L
                            )
                        } ?: 0L
                        val clockEval = licenseRepository.evaluateGlobalClock(extraFloorMs = serverFloor)
                        _uiState.update {
                            it.copy(
                                isLoadingList = false,
                                referenceNowMillis = clockEval.effectiveNowMs,
                                clockRollbackDetected = clockEval.rollbackDetected,
                                licenses = list.map { rec ->
                                    rec.copy(
                                        referenceNowMillis = maxOf(rec.referenceNowMillis, clockEval.effectiveNowMs),
                                        clockRollbackDetected = rec.clockRollbackDetected || clockEval.rollbackDetected
                                    )
                                },
                                errorMessage = null
                            )
                        }
                    }.onFailure { err ->
                        if (err.message == LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE) {
                            evictOwnerSession(
                                signOutFirebase = true,
                                alertMessage = LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE
                            )
                        } else {
                            _uiState.update {
                                it.copy(
                                    isLoadingList = false,
                                    errorMessage = err.message ?: "تعذر تحميل قائمة التراخيص."
                                )
                            }
                        }
                    }
                }
            }
        }

        if (auditListenerJob?.isActive != true) {
            _uiState.update { it.copy(isLoadingAuditLogs = true) }
            auditListenerJob = viewModelScope.launch {
                licenseRepository.observeAdminAuditLogs().collect { result ->
                    result.onSuccess { logs ->
                        _uiState.update {
                            it.copy(
                                isLoadingAuditLogs = false,
                                auditLogs = logs
                            )
                        }
                    }.onFailure {
                        _uiState.update { it.copy(isLoadingAuditLogs = false) }
                    }
                }
            }
        }
    }

    private fun stopListeningAll() {
        licenseListenerJob?.cancel()
        licenseListenerJob = null
        auditListenerJob?.cancel()
        auditListenerJob = null
        _uiState.update {
            it.copy(
                isLoadingList = false,
                isLoadingAuditLogs = false,
                licenses = emptyList(),
                auditLogs = emptyList(),
                lastGeneratedLicense = null,
                lastGeneratedBatch = emptyList()
            )
        }
    }

    override fun onCleared() {
        sessionCheckJob?.cancel()
        secretGateCheckJob?.cancel()
        licenseListenerJob?.cancel()
        auditListenerJob?.cancel()
        super.onCleared()
    }
}
