package com.example.data.repository

import com.example.core.security.LicenseProofEnvelope
import com.example.core.security.LicenseSecurityVault
import com.example.core.security.MonotonicClockEvaluation
import com.example.core.security.OperationType
import com.example.core.security.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LicenseStatus {
    data object Checking : LicenseStatus
    data object Required : LicenseStatus
    data class Verified(val envelope: LicenseProofEnvelope) : LicenseStatus
}

enum class LicenseTypeOption(
    val labelAr: String,
    val durationDays: Int
) {
    PERMANENT("دائم (مدى الحياة)", 0),
    ANNUAL("سنوي (365 يوم)", 365),
    SEMI_ANNUAL("نصف سنوي (180 يوم)", 180),
    MONTHLY("شهري (30 يوم)", 30),
    TRIAL("تجريبي (7 أيام)", 7);

    companion object {
        fun fromRaw(raw: String?): LicenseTypeOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PERMANENT
    }
}

data class CloudLicenseRecord(
    val key: String,
    val used: Boolean,
    val note: String = "",
    val licenseType: LicenseTypeOption = LicenseTypeOption.PERMANENT,
    val durationDays: Int = 0,
    val deviceFingerprint: String? = null,
    val appPackage: String? = null,
    val createdAtMillis: Long? = null,
    val activatedAtMillis: Long? = null,
    val lastSeenAtMillis: Long? = null,
    val revoked: Boolean = false,
    val revokedAtMillis: Long? = null,
    val createdBy: String? = null,
    val transferCount: Int = 0,
    val transferredAtMillis: Long? = null,
    val renewedAtMillis: Long? = null,
    val referenceNowMillis: Long = 0L,
    val clockRollbackDetected: Boolean = false
) {
    val expiresAtMillis: Long?
        get() = if (used && durationDays > 0 && activatedAtMillis != null) {
            activatedAtMillis + durationDays.toLong() * LicenseSecurityVault.MS_PER_DAY
        } else {
            null
        }

    val effectiveNowMillis: Long
        get() = maxOf(
            System.currentTimeMillis(),
            referenceNowMillis,
            lastSeenAtMillis ?: 0L,
            activatedAtMillis ?: 0L,
            renewedAtMillis ?: 0L
        )

    val effectiveClockRollback: Boolean
        get() = clockRollbackDetected ||
            System.currentTimeMillis() < (effectiveNowMillis - LicenseSecurityVault.CLOCK_ROLLBACK_TOLERANCE_MS)

    val daysRemaining: Int?
        get() {
            val exp = expiresAtMillis ?: return null
            val rem = exp - effectiveNowMillis
            if (rem <= 0L) return 0
            return ((rem + LicenseSecurityVault.MS_PER_DAY - 1L) / LicenseSecurityVault.MS_PER_DAY).toInt()
        }

    val isExpiredNow: Boolean
        get() = expiresAtMillis?.let { effectiveNowMillis > it } == true

    val isExpiringSoon: Boolean
        get() = used && !revoked && (daysRemaining?.let { it in 0..LicenseSecurityVault.EXPIRY_WARNING_THRESHOLD_DAYS } == true)
}

data class AdminAuditLogRecord(
    val id: String,
    val action: String,
    val licenseKey: String? = null,
    val details: String,
    val actorEmail: String,
    val createdAtMillis: Long? = null
)

sealed interface OwnerSessionVerificationResult {
    data class Authorized(
        val uid: String,
        val email: String,
        val viaCustomClaim: Boolean,
        val viaRegistry: Boolean
    ) : OwnerSessionVerificationResult

    data object NoActiveSession : OwnerSessionVerificationResult
    data class UnauthorizedAccount(val isDifferentEmail: Boolean) : OwnerSessionVerificationResult
    data class TransientFailure(val message: String) : OwnerSessionVerificationResult
}

sealed interface OwnerGateStatus {
    data object Unlocked : OwnerGateStatus
    data object UnlockedForOwnerDevice : OwnerGateStatus
    data object LockedByActiveAdmin : OwnerGateStatus
    data object UnavailableOrOffline : OwnerGateStatus
}

class LicenseActivationException(message: String) : Exception(message)

@Singleton
open class LicenseRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val vault: LicenseSecurityVault
) {
    private val _status = MutableStateFlow<LicenseStatus>(LicenseStatus.Checking)
    val status: StateFlow<LicenseStatus> = _status.asStateFlow()

    val deviceDisplayCode: String
        get() = vault.readDeviceIdentity().displayCode

    val deviceFingerprintHash: String
        get() = vault.readDeviceIdentity().fingerprintHash

    fun remainingCooldownSeconds(): Long = vault.remainingCooldownSeconds()

    fun isDeviceLicensedSync(): Boolean {
        val verified = vault.verifyLocalProof()
        _status.value = if (verified != null) {
            LicenseStatus.Verified(verified)
        } else {
            LicenseStatus.Required
        }
        return verified != null
    }

    open fun evaluateGlobalClock(
        serverWallMs: Long = 0L,
        extraFloorMs: Long = 0L
    ): MonotonicClockEvaluation = vault.evaluateAndAdvanceGlobalClock(
        serverWallMs = serverWallMs,
        extraFloorMs = extraFloorMs
    )

    open suspend fun refreshGlobalClockFromServer(
        extraFloorMs: Long = 0L
    ): MonotonicClockEvaluation = withContext(Dispatchers.IO) {
        val serverNow = fetchServerTimeMillis()
        vault.evaluateAndAdvanceGlobalClock(
            serverWallMs = serverNow,
            extraFloorMs = extraFloorMs
        )
    }

    suspend fun verifyLocalLicense(): Boolean = withContext(Dispatchers.IO) {
        isDeviceLicensedSync()
    }

    /**
     * Validates and atomically redeems a one-time license key from Firebase Firestore.
     * Once redeemed, `used` transitions permanently from `false` -> `true` on the server
     * and an Android Keystore hardware-bound activation proof is sealed locally.
     */
    suspend fun activateWithKey(rawInput: String): Result<LicenseProofEnvelope> = withContext(Dispatchers.IO) {
        val cooldown = vault.remainingCooldownSeconds()
        if (cooldown > 0L) {
            return@withContext Result.failure(
                LicenseActivationException("تم تجاوز عدد المحاولات المسموح. انتظر $cooldown ثانية ثم أعد المحاولة.")
            )
        }

        val candidate = normalizeCandidate(rawInput)
        if (!isValidLicenseFormat(candidate)) {
            val lockSec = vault.recordFailedAttempt()
            val msg = buildFailureMessage(
                "صيغة مفتاح الترخيص غير صالحة (يجب أن يكون 12 رمزاً على الأقل بالأحرف الإنجليزية والأرقام والشرطة).",
                lockSec
            )
            return@withContext Result.failure(LicenseActivationException(msg))
        }

        val identity = vault.readDeviceIdentity()
        val exactPath = "$COLLECTION_LICENSES/$candidate"
        var activePath = exactPath

        try {
            val redeemedInfo = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                db.runTransaction { tx ->
                    val exactRef = db.collection(COLLECTION_LICENSES).document(candidate)
                    var targetRef = exactRef
                    var snap = tx.get(exactRef)

                    if (!snap.exists()) {
                        val upperCandidate = candidate.uppercase(Locale.US)
                        if (upperCandidate != candidate && isValidLicenseFormat(upperCandidate)) {
                            val upperRef = db.collection(COLLECTION_LICENSES).document(upperCandidate)
                            activePath = upperRef.path
                            val upperSnap = tx.get(upperRef)
                            if (upperSnap.exists()) {
                                targetRef = upperRef
                                snap = upperSnap
                            }
                        }
                    }

                    if (!snap.exists()) {
                        throw LicenseActivationException("مفتاح الترخيص غير صحيح أو غير مسجّل في الخادم.")
                    }

                    val alreadyUsed = snap.getBoolean("used") ?: true
                    if (alreadyUsed) {
                        throw LicenseActivationException("هذا المفتاح مستخدم مسبقاً ولا يمكن استخدامه مرة ثانية.")
                    }

                    val isRevoked = snap.getBoolean("revoked") ?: false
                    if (isRevoked) {
                        throw LicenseActivationException("تم إيقاف هذا المفتاح ولا يمكن تفعيله.")
                    }

                    val rawType = snap.getString("licenseType")
                    val resolvedType = LicenseTypeOption.fromRaw(rawType)
                    val resolvedDays = (snap.getLong("durationDays")?.toInt()
                        ?: resolvedType.durationDays).coerceAtLeast(0)

                    tx.update(
                        targetRef,
                        mapOf(
                            "used" to true,
                            "deviceFingerprint" to identity.fingerprintHash,
                            "activatedAt" to FieldValue.serverTimestamp(),
                            "lastSeenAt" to FieldValue.serverTimestamp(),
                            "appPackage" to identity.appPackage,
                            "appSignatureSha256" to identity.appSignatureSha256
                        )
                    )
                    Triple(targetRef.id, resolvedType.name, resolvedDays)
                }.await()
            } ?: return@withContext Result.failure(
                LicenseActivationException("انتهت مهلة الاتصال بالخادم. تأكد من توفر الإنترنت وأعد المحاولة.")
            )

            val (redeemedKey, licType, durDays) = redeemedInfo
            var serverNowMs = fetchServerTimeMillis()
            if (serverNowMs <= 0L) {
                serverNowMs = runCatching {
                    withTimeoutOrNull(SERVER_TIME_TIMEOUT_MS) {
                        val docSnap = db.collection(COLLECTION_LICENSES)
                            .document(redeemedKey)
                            .get(Source.SERVER)
                            .await()
                        docSnap.getTimestamp("activatedAt")?.toDate()?.time
                            ?: docSnap.getTimestamp("lastSeenAt")?.toDate()?.time
                            ?: 0L
                    } ?: 0L
                }.getOrDefault(0L)
            }
            val envelope = vault.sealActivation(
                normalizedKey = redeemedKey,
                licenseType = licType,
                durationDays = durDays,
                serverNowMillis = serverNowMs
            )
            _status.value = LicenseStatus.Verified(envelope)
            Result.success(envelope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LicenseActivationException) {
            val lockSec = vault.recordFailedAttempt()
            Result.failure(LicenseActivationException(buildFailureMessage(e.message ?: "فشل تفعيل المفتاح", lockSec)))
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()

            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.WRITE, activePath)
                val friendly = when (firestoreErr.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                        val lockSec = vault.recordFailedAttempt()
                        buildFailureMessage(
                            "هذا المفتاح مستخدم مسبقاً أو غير مصرح بتفعيله.",
                            lockSec
                        )
                    }
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                        "تعذر الوصول إلى خادم التراخيص. تأكد من اتصال الإنترنت لإتمام التفعيل لمرة واحدة."
                    FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                        "تم بلوغ حد القراءة المجاني في قاعدة البيانات مؤقتاً. يرجى المحاولة لاحقاً."
                    else -> {
                        val lockSec = vault.recordFailedAttempt()
                        buildFailureMessage("تعذر إتمام التفعيل (${firestoreErr.code.name}).", lockSec)
                    }
                }
                Result.failure(LicenseActivationException(friendly))
            } else {
                handleFirestoreError(e, OperationType.WRITE, activePath)
                val lockSec = vault.recordFailedAttempt()
                Result.failure(
                    LicenseActivationException(
                        buildFailureMessage("حدث خطأ أثناء التحقق من الترخيص. تأكد من اتصال الإنترنت.", lockSec)
                    )
                )
            }
        }
    }

    fun hasRecoverableExpiredLicense(): Boolean {
        val env = vault.readEnvelopeForRenewalSync() ?: return false
        return vault.isEnvelopeExpired(env) &&
            isValidLicenseFormat(env.licenseKeyPlaintext)
    }

    /**
     * Fetches authoritative UTC epoch millis from a lightweight HTTPS HEAD Date header.
     * Fails gracefully with 0L when offline or timed out so offline operation is never blocked.
     */
    private suspend fun fetchServerTimeMillis(): Long = withContext(Dispatchers.IO) {
        withTimeoutOrNull(SERVER_TIME_TIMEOUT_MS) {
            runCatching {
                val conn = (URL(SERVER_TIME_ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 3_000
                    readTimeout = 3_000
                    useCaches = false
                    instanceFollowRedirects = false
                }
                try {
                    conn.connect()
                    val serverDate = conn.date
                    if (serverDate > 1_700_000_000_000L) serverDate else 0L
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(0L)
        } ?: 0L
    }

    /**
     * Non-blocking online telemetry heartbeat + zero-PII renewal/revocation sync via `/license_sync/{key}`.
     * Anchors the local monotonic clock to authoritative server time when reachable and safely supports
     * already-expired local proofs so remote renewals unlock the app automatically.
     * Returns `true` if a valid license proof is active after sync.
     */
    open suspend fun syncLicensedDeviceWithServerIfOnline(): Boolean = withContext(Dispatchers.IO) {
        val envelope = vault.readEnvelopeForRenewalSync() ?: return@withContext false
        val key = envelope.licenseKeyPlaintext.takeIf { isValidLicenseFormat(it) }
            ?: return@withContext (vault.verifyLocalProof() != null)
        val wasExpired = vault.isEnvelopeExpired(envelope)

        if (!wasExpired) {
            runCatching {
                withTimeoutOrNull(HEARTBEAT_TIMEOUT_MS) {
                    db.collection(COLLECTION_LICENSES)
                        .document(key)
                        .update(
                            mapOf(
                                "deviceFingerprint" to envelope.deviceFingerprint,
                                "lastSeenAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .await()
                }
            }
        }

        var bestServerNowMs = fetchServerTimeMillis()

        runCatching {
            val syncSnap = withTimeoutOrNull(HEARTBEAT_TIMEOUT_MS) {
                db.collection(COLLECTION_LICENSE_SYNC)
                    .document(key)
                    .get(Source.SERVER)
                    .await()
            }
            if (syncSnap != null && syncSnap.exists()) {
                val syncUpdatedAtMs = syncSnap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                if (syncUpdatedAtMs > bestServerNowMs) {
                    bestServerNowMs = syncUpdatedAtMs
                }
                val remoteRevoked = syncSnap.getBoolean("revoked") ?: false
                if (remoteRevoked) {
                    vault.revokeLocalProof()
                    _status.value = LicenseStatus.Required
                    return@withContext false
                }
                val remoteType = LicenseTypeOption.fromRaw(syncSnap.getString("licenseType"))
                val remoteDays = (syncSnap.getLong("durationDays")?.toInt()
                    ?: remoteType.durationDays).coerceAtLeast(0)
                val remoteExpiresAt = syncSnap.getLong("expiresAtMillis") ?: 0L
                val localMatchesRemote = envelope.licenseType == remoteType.name &&
                    envelope.durationDays == remoteDays &&
                    (remoteExpiresAt <= 0L || envelope.expiresAtMillis == remoteExpiresAt)
                if (!localMatchesRemote) {
                    val updated = vault.updateProofTerm(
                        licenseType = remoteType.name,
                        durationDays = remoteDays,
                        serverExpiresAtMillis = remoteExpiresAt,
                        serverNowMillis = bestServerNowMs
                    )
                    if (updated != null) {
                        val validNow = !vault.isEnvelopeExpired(updated, bestServerNowMs)
                        _status.value = if (validNow) LicenseStatus.Verified(updated) else LicenseStatus.Required
                        return@withContext validNow
                    }
                }
            }
        }

        if (bestServerNowMs <= 0L) {
            runCatching {
                val licSnap = withTimeoutOrNull(HEARTBEAT_TIMEOUT_MS) {
                    db.collection(COLLECTION_LICENSES)
                        .document(key)
                        .get(Source.SERVER)
                        .await()
                }
                if (licSnap != null && licSnap.exists()) {
                    val serverDocMs = maxOf(
                        licSnap.getTimestamp("lastSeenAt")?.toDate()?.time ?: 0L,
                        licSnap.getTimestamp("activatedAt")?.toDate()?.time ?: 0L,
                        licSnap.getTimestamp("renewedAt")?.toDate()?.time ?: 0L
                    )
                    if (serverDocMs > bestServerNowMs) {
                        bestServerNowMs = serverDocMs
                    }
                }
            }
        }

        val currentValid = vault.verifyLocalProof(serverNowMillis = bestServerNowMs)
        _status.value = if (currentValid != null) LicenseStatus.Verified(currentValid) else LicenseStatus.Required
        currentValid != null
    }

    suspend fun pingLicensedDeviceHeartbeatIfOnline() {
        syncLicensedDeviceWithServerIfOnline()
    }

    open fun hasCandidateOwnerFirebaseUser(): Boolean {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return false
        return user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
    }

    fun currentSignedInEmail(): String? =
        runCatching { Firebase.auth.currentUser?.email }.getOrNull()

    /**
     * Checks the server-authoritative zero-PII `/app_config/owner_gate` lock document.
     * Strictly fails closed: returns [OwnerGateStatus.LockedByActiveAdmin] when the document
     * is missing or active, and [OwnerGateStatus.UnavailableOrOffline] when offline/unreachable.
     * Only an explicit `ownerSessionActive == false` document unlocks secret Google Sign-In.
     */
    open suspend fun fetchOwnerGateStatus(): OwnerGateStatus = withContext(Dispatchers.IO) {
        val gateRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_OWNER_GATE)
        try {
            val snap = withTimeoutOrNull(AUTH_VERIFY_TIMEOUT_MS) {
                gateRef.get(Source.SERVER).await()
            } ?: return@withContext OwnerGateStatus.UnavailableOrOffline

            if (!snap.exists()) {
                OwnerGateStatus.LockedByActiveAdmin
            } else {
                val active = snap.getBoolean("ownerSessionActive") ?: true
                if (!active) {
                    OwnerGateStatus.Unlocked
                } else {
                    val pinnedFp = snap.getString("ownerDeviceFingerprint").orEmpty()
                    val localFp = vault.readDeviceIdentity().fingerprintHash
                    val isSameOwnerDevice = pinnedFp.length == 64 &&
                        localFp.length == 64 &&
                        MessageDigest.isEqual(
                            pinnedFp.toByteArray(Charsets.US_ASCII),
                            localFp.toByteArray(Charsets.US_ASCII)
                        )
                    if (isSameOwnerDevice) {
                        OwnerGateStatus.UnlockedForOwnerDevice
                    } else {
                        OwnerGateStatus.LockedByActiveAdmin
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.GET, "$COLLECTION_APP_CONFIG/$DOC_OWNER_GATE")
            }
            OwnerGateStatus.UnavailableOrOffline
        }
    }

    /**
     * Locks (`active = true`, pinning the owner device's SHA-256 fingerprint so wiping app storage
     * on the owner's own phone never locks the owner out) or unlocks (`active = false`)
     * the global `/app_config/owner_gate` document.
     */
    open suspend fun setOwnerGateLock(active: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val gatePath = "$COLLECTION_APP_CONFIG/$DOC_OWNER_GATE"
        try {
            val payload = buildMap<String, Any> {
                put("ownerSessionActive", active)
                put("updatedAt", FieldValue.serverTimestamp())
                if (active) {
                    put("ownerDeviceFingerprint", vault.readDeviceIdentity().fingerprintHash)
                }
            }
            val saved = withTimeoutOrNull(AUTH_VERIFY_TIMEOUT_MS) {
                db.collection(COLLECTION_APP_CONFIG)
                    .document(DOC_OWNER_GATE)
                    .set(payload)
                    .await()
                true
            } ?: return@withContext Result.failure(
                LicenseActivationException("انتهت مهلة الاتصال أثناء تحديث قفل بوابة الإدارة على الخادم.")
            )
            if (saved) Result.success(Unit) else Result.failure(LicenseActivationException("تعذر تحديث حالة قفل الإدارة."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.WRITE, gatePath)
                val friendly = when (firestoreErr.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "تم رفض تحديث قفل البوابة على الخادم (PERMISSION_DENIED). تحقق من قواعد الأمان أو صلاحية المالك."
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                        "تعذر الوصول إلى خادم Firebase لتفعيل قفل البوابة. تحقق من الإنترنت وأعد المحاولة."
                    else ->
                        "تعذر تحديث قفل البوابة على الخادم (${firestoreErr.code.name})."
                }
                Result.failure(LicenseActivationException(friendly))
            } else {
                handleFirestoreError(e, OperationType.WRITE, gatePath)
                Result.failure(LicenseActivationException("تعذر تحديث حالة قفل البوابة على الخادم."))
            }
        }
    }

    /**
     * Multi-factor server-trusted owner authorization check:
     * 1. Live FirebaseAuth user present
     * 2. Verified email matches designated owner identity
     * 3. Live Firebase ID token check (`getIdToken(forceRefresh)`) + custom claims check
     * 4. Server-authoritative `/app_config/owner_registry` (`Source.SERVER`) verifying pinned UID & active == true
     */
    open suspend fun verifyServerOwnerSession(
        forceRefreshToken: Boolean,
        allowBootstrapRegistry: Boolean
    ): OwnerSessionVerificationResult = withContext(Dispatchers.IO) {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: return@withContext OwnerSessionVerificationResult.NoActiveSession

        val email = user.email.orEmpty()
        if (!email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true) || !user.isEmailVerified) {
            return@withContext OwnerSessionVerificationResult.UnauthorizedAccount(
                isDifferentEmail = !email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
            )
        }

        val tokenResult = try {
            withTimeoutOrNull(AUTH_VERIFY_TIMEOUT_MS) {
                user.getIdToken(forceRefreshToken).await()
            } ?: return@withContext OwnerSessionVerificationResult.TransientFailure(
                "تعذر التحقق من صلاحية جلسة الدخول حالياً."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            return@withContext OwnerSessionVerificationResult.UnauthorizedAccount(isDifferentEmail = false)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            return@withContext OwnerSessionVerificationResult.UnauthorizedAccount(isDifferentEmail = false)
        } catch (e: Exception) {
            return@withContext OwnerSessionVerificationResult.TransientFailure(
                "تعذر التحقق من جلسة المصادقة."
            )
        }

        val claims = tokenResult.claims
        val hasCustomClaim = (claims["admin"] as? Boolean == true) ||
            (claims["role"] as? String == OWNER_ROLE_VALUE)

        val regRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_OWNER_REGISTRY)
        try {
            val serverSnap = withTimeoutOrNull(AUTH_VERIFY_TIMEOUT_MS) {
                regRef.get(Source.SERVER).await()
            } ?: return@withContext OwnerSessionVerificationResult.TransientFailure(
                "تعذر الاتصال بخادم التحقق من الصلاحيات."
            )

            if (!serverSnap.exists()) {
                if (allowBootstrapRegistry) {
                    val bootstrapped = withTimeoutOrNull(AUTH_VERIFY_TIMEOUT_MS) {
                        regRef.set(
                            mapOf(
                                "ownerUid" to user.uid,
                                "ownerEmail" to OWNER_ADMIN_EMAIL,
                                "role" to OWNER_ROLE_VALUE,
                                "active" to true,
                                "registeredAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        true
                    } ?: false
                    if (!bootstrapped) {
                        return@withContext OwnerSessionVerificationResult.TransientFailure(
                            "تعذر تثبيت سجل صلاحيات الإدارة."
                        )
                    }
                    return@withContext OwnerSessionVerificationResult.Authorized(
                        uid = user.uid,
                        email = email,
                        viaCustomClaim = hasCustomClaim,
                        viaRegistry = true
                    )
                }

                return@withContext if (hasCustomClaim) {
                    OwnerSessionVerificationResult.Authorized(
                        uid = user.uid,
                        email = email,
                        viaCustomClaim = true,
                        viaRegistry = false
                    )
                } else {
                    OwnerSessionVerificationResult.UnauthorizedAccount(isDifferentEmail = false)
                }
            }

            val active = serverSnap.getBoolean("active") ?: false
            val pinnedUid = serverSnap.getString("ownerUid")
            val pinnedEmail = serverSnap.getString("ownerEmail")
            val role = serverSnap.getString("role")

            val registryValid = active &&
                pinnedUid == user.uid &&
                pinnedEmail.equals(OWNER_ADMIN_EMAIL, ignoreCase = true) &&
                role == OWNER_ROLE_VALUE

            if (!active || !registryValid) {
                return@withContext OwnerSessionVerificationResult.UnauthorizedAccount(isDifferentEmail = false)
            }

            OwnerSessionVerificationResult.Authorized(
                uid = user.uid,
                email = email,
                viaCustomClaim = hasCustomClaim,
                viaRegistry = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.GET, "$COLLECTION_APP_CONFIG/$DOC_OWNER_REGISTRY")
                return@withContext when (firestoreErr.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        OwnerSessionVerificationResult.UnauthorizedAccount(isDifferentEmail = false)
                    else ->
                        OwnerSessionVerificationResult.TransientFailure("تعذر التحقق من الصلاحيات عبر الخادم.")
                }
            }
            OwnerSessionVerificationResult.TransientFailure("تعذر التحقق من الصلاحيات عبر الخادم.")
        }
    }

    open fun observeAllCloudLicenses(): Flow<Result<List<CloudLicenseRecord>>> = callbackFlow {
        if (!hasCandidateOwnerFirebaseUser()) {
            trySend(Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE)))
            awaitClose {}
            return@callbackFlow
        }

        val registration = db.collection(COLLECTION_LICENSES)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, COLLECTION_LICENSES)
                    val friendly = when (error.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED -> GENERIC_UNAUTHORIZED_MESSAGE
                        FirebaseFirestoreException.Code.UNAVAILABLE ->
                            "تعذر الاتصال بخادم التراخيص حالياً. تحقق من الإنترنت."
                        else -> "تعذر تحديث قائمة التراخيص."
                    }
                    trySend(Result.failure(LicenseActivationException(friendly)))
                    return@addSnapshotListener
                }

                val rawRecords = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val keyId = doc.id
                    if (!isValidLicenseFormat(keyId)) return@mapNotNull null
                    val parsedType = LicenseTypeOption.fromRaw(doc.getString("licenseType"))
                    val parsedDuration = (doc.getLong("durationDays")?.toInt()
                        ?: parsedType.durationDays).coerceAtLeast(0)
                    CloudLicenseRecord(
                        key = keyId,
                        used = doc.getBoolean("used") ?: false,
                        note = doc.getString("note").orEmpty(),
                        licenseType = parsedType,
                        durationDays = parsedDuration,
                        deviceFingerprint = doc.getString("deviceFingerprint"),
                        appPackage = doc.getString("appPackage"),
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
                        activatedAtMillis = doc.getTimestamp("activatedAt")?.toDate()?.time,
                        lastSeenAtMillis = doc.getTimestamp("lastSeenAt")?.toDate()?.time,
                        revoked = doc.getBoolean("revoked") ?: false,
                        revokedAtMillis = doc.getTimestamp("revokedAt")?.toDate()?.time,
                        createdBy = doc.getString("createdBy"),
                        transferCount = (doc.getLong("transferCount")?.toInt() ?: 0).coerceAtLeast(0),
                        transferredAtMillis = doc.getTimestamp("transferredAt")?.toDate()?.time,
                        renewedAtMillis = doc.getTimestamp("renewedAt")?.toDate()?.time
                    )
                }
                val serverFloor = rawRecords.maxOfOrNull { rec ->
                    maxOf(
                        rec.lastSeenAtMillis ?: 0L,
                        rec.activatedAtMillis ?: 0L,
                        rec.renewedAtMillis ?: 0L,
                        rec.createdAtMillis ?: 0L
                    )
                } ?: 0L
                val clockEval = vault.evaluateAndAdvanceGlobalClock(extraFloorMs = serverFloor)
                val records = rawRecords.map { rec ->
                    rec.copy(
                        referenceNowMillis = clockEval.effectiveNowMs,
                        clockRollbackDetected = clockEval.rollbackDetected
                    )
                }.sortedWith(
                    compareBy<CloudLicenseRecord> { it.revoked }
                        .thenBy { it.used }
                        .thenByDescending { it.activatedAtMillis ?: it.createdAtMillis ?: 0L }
                        .thenBy { it.key }
                )

                trySend(Result.success(records))
            }

        awaitClose { registration.remove() }
    }

    open fun observeAdminAuditLogs(): Flow<Result<List<AdminAuditLogRecord>>> = callbackFlow {
        if (!hasCandidateOwnerFirebaseUser()) {
            trySend(Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE)))
            awaitClose {}
            return@callbackFlow
        }

        val registration = db.collection(COLLECTION_ADMIN_AUDIT_LOGS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, COLLECTION_ADMIN_AUDIT_LOGS)
                    val friendly = when (error.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED -> GENERIC_UNAUTHORIZED_MESSAGE
                        else -> "تعذر تحديث سجل عمليات الإدارة."
                    }
                    trySend(Result.failure(LicenseActivationException(friendly)))
                    return@addSnapshotListener
                }

                val logs = snapshot?.documents.orEmpty().map { doc ->
                    AdminAuditLogRecord(
                        id = doc.id,
                        action = doc.getString("action").orEmpty(),
                        licenseKey = doc.getString("licenseKey"),
                        details = doc.getString("details").orEmpty(),
                        actorEmail = doc.getString("actorEmail").orEmpty(),
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time
                    )
                }
                trySend(Result.success(logs))
            }

        awaitClose { registration.remove() }
    }

    open suspend fun generateCloudLicenseKey(
        note: String = "",
        licenseType: LicenseTypeOption = LicenseTypeOption.PERMANENT
    ): Result<CloudLicenseRecord> = withContext(Dispatchers.IO) {
        val verification = verifyServerOwnerSession(
            forceRefreshToken = false,
            allowBootstrapRegistry = false
        )
        if (verification !is OwnerSessionVerificationResult.Authorized) {
            return@withContext Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE))
        }

        val cleanNote = note.trim().take(200)
        val newKey = generateHighEntropyLicenseKey()
        val docPath = "$COLLECTION_LICENSES/$newKey"

        try {
            val created = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                val payload = buildMap<String, Any> {
                    put("used", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("createdBy", verification.email)
                    put("licenseType", licenseType.name)
                    put("durationDays", licenseType.durationDays)
                    put("revoked", false)
                    if (cleanNote.isNotEmpty()) {
                        put("note", cleanNote)
                    }
                }
                val batch = db.batch()
                batch.set(db.collection(COLLECTION_LICENSES).document(newKey), payload)
                batch.set(
                    db.collection(COLLECTION_LICENSE_SYNC).document(newKey),
                    mapOf(
                        "licenseType" to licenseType.name,
                        "durationDays" to licenseType.durationDays,
                        "expiresAtMillis" to 0L,
                        "revoked" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                true
            } ?: return@withContext Result.failure(
                LicenseActivationException("انتهت مهلة الاتصال بالخادم أثناء توليد المفتاح.")
            )

            if (!created) {
                return@withContext Result.failure(LicenseActivationException("تعذر حفظ المفتاح الجديد."))
            }

            appendAuditLog(
                uid = verification.uid,
                email = verification.email,
                action = "GENERATE_LICENSE",
                licenseKey = newKey,
                details = buildString {
                    append("توليد مفتاح (${licenseType.labelAr})")
                    if (cleanNote.isNotBlank()) append(" • $cleanNote")
                }
            )

            Result.success(
                CloudLicenseRecord(
                    key = newKey,
                    used = false,
                    note = cleanNote,
                    licenseType = licenseType,
                    durationDays = licenseType.durationDays,
                    revoked = false,
                    createdAtMillis = System.currentTimeMillis(),
                    createdBy = verification.email
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.WRITE, docPath)
                val msg = when (firestoreErr.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> GENERIC_UNAUTHORIZED_MESSAGE
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                        "تعذر الاتصال بالخادم. تأكد من الإنترنت لتوليد مفتاح جديد."
                    else -> "فشل توليد المفتاح (${firestoreErr.code.name})."
                }
                Result.failure(LicenseActivationException(msg))
            } else {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Result.failure(LicenseActivationException("حدث خطأ أثناء توليد مفتاح الترخيص."))
            }
        }
    }

    open suspend fun generateBatchCloudLicenseKeys(
        count: Int,
        notePrefix: String = "",
        licenseType: LicenseTypeOption = LicenseTypeOption.PERMANENT
    ): Result<List<CloudLicenseRecord>> = withContext(Dispatchers.IO) {
        val safeCount = count.coerceIn(1, 25)
        if (safeCount == 1) {
            return@withContext generateCloudLicenseKey(notePrefix, licenseType).map { listOf(it) }
        }
        val verification = verifyServerOwnerSession(
            forceRefreshToken = false,
            allowBootstrapRegistry = false
        )
        if (verification !is OwnerSessionVerificationResult.Authorized) {
            return@withContext Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE))
        }

        val cleanPrefix = notePrefix.trim().take(185)
        val generatedKeys = linkedSetOf<String>()
        while (generatedKeys.size < safeCount) {
            generatedKeys.add(generateHighEntropyLicenseKey())
        }
        val nowMs = System.currentTimeMillis()
        val records = generatedKeys.mapIndexed { index, key ->
            val note = if (cleanPrefix.isEmpty()) "" else "$cleanPrefix #${index + 1}"
            CloudLicenseRecord(
                key = key,
                used = false,
                note = note,
                licenseType = licenseType,
                durationDays = licenseType.durationDays,
                revoked = false,
                createdAtMillis = nowMs,
                createdBy = verification.email
            )
        }

        try {
            val done = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                val batch = db.batch()
                records.forEach { rec ->
                    val payload = buildMap<String, Any> {
                        put("used", false)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("createdBy", verification.email)
                        put("licenseType", licenseType.name)
                        put("durationDays", licenseType.durationDays)
                        put("revoked", false)
                        if (rec.note.isNotEmpty()) {
                            put("note", rec.note)
                        }
                    }
                    batch.set(db.collection(COLLECTION_LICENSES).document(rec.key), payload)
                    batch.set(
                        db.collection(COLLECTION_LICENSE_SYNC).document(rec.key),
                        mapOf(
                            "licenseType" to licenseType.name,
                            "durationDays" to licenseType.durationDays,
                            "expiresAtMillis" to 0L,
                            "revoked" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                true
            } ?: return@withContext Result.failure(
                LicenseActivationException("انتهت مهلة الاتصال أثناء توليد دفعة المفاتيح.")
            )
            if (!done) {
                return@withContext Result.failure(LicenseActivationException("تعذر حفظ دفعة المفاتيح."))
            }

            appendAuditLog(
                uid = verification.uid,
                email = verification.email,
                action = "BATCH_GENERATE_LICENSES",
                licenseKey = records.firstOrNull()?.key,
                details = buildString {
                    append("توليد دفعة من $safeCount مفاتيح (${licenseType.labelAr})")
                    if (cleanPrefix.isNotBlank()) append(" • $cleanPrefix")
                }
            )
            Result.success(records)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.WRITE, COLLECTION_LICENSES)
                val msg = if (firestoreErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    GENERIC_UNAUTHORIZED_MESSAGE
                } else {
                    "فشل توليد دفعة المفاتيح (${firestoreErr.code.name})."
                }
                Result.failure(LicenseActivationException(msg))
            } else {
                handleFirestoreError(e, OperationType.WRITE, COLLECTION_LICENSES)
                Result.failure(LicenseActivationException("حدث خطأ أثناء توليد دفعة المفاتيح."))
            }
        }
    }

    open suspend fun transferLicenseToNewDevice(record: CloudLicenseRecord): Result<Unit> =
        withContext(Dispatchers.IO) {
            val verification = verifyServerOwnerSession(
                forceRefreshToken = false,
                allowBootstrapRegistry = false
            )
            if (verification !is OwnerSessionVerificationResult.Authorized) {
                return@withContext Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE))
            }
            val nextTransferCount = (record.transferCount + 1).coerceIn(1, 1000)
            val docPath = "$COLLECTION_LICENSES/${record.key}"
            try {
                val done = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                    val batch = db.batch()
                    batch.update(
                        db.collection(COLLECTION_LICENSES).document(record.key),
                        mapOf(
                            "used" to false,
                            "revoked" to false,
                            "deviceFingerprint" to FieldValue.delete(),
                            "activatedAt" to FieldValue.delete(),
                            "lastSeenAt" to FieldValue.delete(),
                            "appPackage" to FieldValue.delete(),
                            "appSignatureSha256" to FieldValue.delete(),
                            "revokedAt" to FieldValue.delete(),
                            "transferCount" to nextTransferCount,
                            "transferredAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        db.collection(COLLECTION_LICENSE_SYNC).document(record.key),
                        mapOf(
                            "licenseType" to record.licenseType.name,
                            "durationDays" to record.durationDays,
                            "expiresAtMillis" to 0L,
                            "revoked" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.commit().await()
                    true
                } ?: return@withContext Result.failure(
                    LicenseActivationException("انتهت مهلة الاتصال أثناء تحرير الترخيص للنقل.")
                )
                if (!done) {
                    return@withContext Result.failure(LicenseActivationException("تعذر تحرير الترخيص للنقل."))
                }

                appendAuditLog(
                    uid = verification.uid,
                    email = verification.email,
                    action = "TRANSFER_RESET_LICENSE",
                    licenseKey = record.key,
                    details = "فك ارتباط الجهاز القديم وإتاحة إعادة التفعيل على جهاز جديد (نقل #$nextTransferCount)"
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firestoreErr = generateSequence(e as Throwable) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreErr != null) {
                    handleFirestoreError(firestoreErr, OperationType.WRITE, docPath)
                    val msg = if (firestoreErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        GENERIC_UNAUTHORIZED_MESSAGE
                    } else {
                        "تعذر نقل الترخيص (${firestoreErr.code.name})."
                    }
                    Result.failure(LicenseActivationException(msg))
                } else {
                    handleFirestoreError(e, OperationType.WRITE, docPath)
                    Result.failure(LicenseActivationException("حدث خطأ أثناء تحرير الترخيص للنقل."))
                }
            }
        }

    open suspend fun renewLicenseDuration(
        record: CloudLicenseRecord,
        addDays: Int,
        upgradeToPermanent: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val verification = verifyServerOwnerSession(
            forceRefreshToken = false,
            allowBootstrapRegistry = false
        )
        if (verification !is OwnerSessionVerificationResult.Authorized) {
            return@withContext Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE))
        }

        val now = vault.evaluateAndAdvanceGlobalClock(
            serverWallMs = fetchServerTimeMillis(),
            extraFloorMs = maxOf(
                record.lastSeenAtMillis ?: 0L,
                record.activatedAtMillis ?: 0L,
                record.renewedAtMillis ?: 0L
            )
        ).effectiveNowMs
        val newType: LicenseTypeOption
        val newDurationDays: Int
        val newExpiresAtMillis: Long

        if (upgradeToPermanent) {
            newType = LicenseTypeOption.PERMANENT
            newDurationDays = 0
            newExpiresAtMillis = 0L
        } else {
            val safeAddDays = addDays.coerceIn(1, 3650)
            if (record.used && record.activatedAtMillis != null) {
                val effectiveBaseEnd = maxOf(now, record.expiresAtMillis ?: now)
                val targetEnd = effectiveBaseEnd + safeAddDays.toLong() * LicenseSecurityVault.MS_PER_DAY
                val rawSpan = targetEnd - record.activatedAtMillis
                newDurationDays = (((rawSpan + LicenseSecurityVault.MS_PER_DAY - 1L) / LicenseSecurityVault.MS_PER_DAY).toInt())
                    .coerceIn(1, 3650)
                newExpiresAtMillis = record.activatedAtMillis + newDurationDays.toLong() * LicenseSecurityVault.MS_PER_DAY
            } else {
                newDurationDays = (record.durationDays + safeAddDays).coerceIn(1, 3650)
                newExpiresAtMillis = 0L
            }
            newType = when {
                record.licenseType != LicenseTypeOption.PERMANENT -> record.licenseType
                safeAddDays >= 365 -> LicenseTypeOption.ANNUAL
                safeAddDays >= 180 -> LicenseTypeOption.SEMI_ANNUAL
                safeAddDays >= 30 -> LicenseTypeOption.MONTHLY
                else -> LicenseTypeOption.TRIAL
            }
        }

        val docPath = "$COLLECTION_LICENSES/${record.key}"
        try {
            val done = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                val batch = db.batch()
                batch.update(
                    db.collection(COLLECTION_LICENSES).document(record.key),
                    mapOf(
                        "licenseType" to newType.name,
                        "durationDays" to newDurationDays,
                        "renewedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection(COLLECTION_LICENSE_SYNC).document(record.key),
                    mapOf(
                        "licenseType" to newType.name,
                        "durationDays" to newDurationDays,
                        "expiresAtMillis" to newExpiresAtMillis,
                        "revoked" to record.revoked,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                true
            } ?: return@withContext Result.failure(
                LicenseActivationException("انتهت مهلة الاتصال أثناء تجديد مدة الترخيص.")
            )
            if (!done) {
                return@withContext Result.failure(LicenseActivationException("تعذر تجديد مدة الترخيص."))
            }

            appendAuditLog(
                uid = verification.uid,
                email = verification.email,
                action = "RENEW_LICENSE",
                licenseKey = record.key,
                details = if (upgradeToPermanent) {
                    "ترقية الترخيص ${record.key} إلى ترخيص دائم (مدى الحياة)"
                } else {
                    "تمديد مدة الترخيص ${record.key} بمقدار +${addDays.coerceIn(1, 3650)} يوم (الإجمالي: $newDurationDays يوم)"
                }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreErr = generateSequence(e as Throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr != null) {
                handleFirestoreError(firestoreErr, OperationType.WRITE, docPath)
                val msg = if (firestoreErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    GENERIC_UNAUTHORIZED_MESSAGE
                } else {
                    "تعذر تجديد الترخيص (${firestoreErr.code.name})."
                }
                Result.failure(LicenseActivationException(msg))
            } else {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Result.failure(LicenseActivationException("حدث خطأ أثناء تجديد مدة الترخيص."))
            }
        }
    }

    open suspend fun setLicenseRevoked(
        licenseKey: String,
        revoked: Boolean,
        licenseType: LicenseTypeOption = LicenseTypeOption.PERMANENT,
        durationDays: Int = 0,
        expiresAtMillis: Long = 0L
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            val verification = verifyServerOwnerSession(
                forceRefreshToken = false,
                allowBootstrapRegistry = false
            )
            if (verification !is OwnerSessionVerificationResult.Authorized) {
                return@withContext Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE))
            }
            val docPath = "$COLLECTION_LICENSES/$licenseKey"
            try {
                val done = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                    val batch = db.batch()
                    batch.update(
                        db.collection(COLLECTION_LICENSES).document(licenseKey),
                        mapOf(
                            "revoked" to revoked,
                            "revokedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        db.collection(COLLECTION_LICENSE_SYNC).document(licenseKey),
                        mapOf(
                            "licenseType" to licenseType.name,
                            "durationDays" to durationDays.coerceAtLeast(0),
                            "expiresAtMillis" to expiresAtMillis.coerceAtLeast(0L),
                            "revoked" to revoked,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.commit().await()
                    true
                } ?: return@withContext Result.failure(
                    LicenseActivationException("انتهت مهلة الاتصال أثناء تحديث حالة المفتاح.")
                )
                if (!done) {
                    return@withContext Result.failure(LicenseActivationException("تعذر تحديث حالة المفتاح."))
                }
                appendAuditLog(
                    uid = verification.uid,
                    email = verification.email,
                    action = if (revoked) "REVOKE_LICENSE" else "RESTORE_LICENSE",
                    licenseKey = licenseKey,
                    details = if (revoked) "إيقاف/إلغاء صلاحية الترخيص $licenseKey" else "إعادة تفعيل صلاحية الترخيص $licenseKey"
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firestoreErr = generateSequence(e as Throwable) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreErr != null) {
                    handleFirestoreError(firestoreErr, OperationType.WRITE, docPath)
                    val msg = if (firestoreErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        GENERIC_UNAUTHORIZED_MESSAGE
                    } else {
                        "تعذر تحديث حالة المفتاح (${firestoreErr.code.name})."
                    }
                    Result.failure(LicenseActivationException(msg))
                } else {
                    handleFirestoreError(e, OperationType.WRITE, docPath)
                    Result.failure(LicenseActivationException("حدث خطأ أثناء تحديث حالة المفتاح."))
                }
            }
        }

    open suspend fun deleteUnusedCloudLicense(licenseKey: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val verification = verifyServerOwnerSession(
                forceRefreshToken = false,
                allowBootstrapRegistry = false
            )
            if (verification !is OwnerSessionVerificationResult.Authorized) {
                return@withContext Result.failure(LicenseActivationException(GENERIC_UNAUTHORIZED_MESSAGE))
            }
            val docPath = "$COLLECTION_LICENSES/$licenseKey"
            try {
                val done = withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                    val batch = db.batch()
                    batch.delete(db.collection(COLLECTION_LICENSES).document(licenseKey))
                    batch.delete(db.collection(COLLECTION_LICENSE_SYNC).document(licenseKey))
                    batch.commit().await()
                    true
                } ?: return@withContext Result.failure(
                    LicenseActivationException("انتهت مهلة الاتصال أثناء حذف المفتاح.")
                )
                if (!done) return@withContext Result.failure(LicenseActivationException("تعذر حذف المفتاح."))
                appendAuditLog(
                    uid = verification.uid,
                    email = verification.email,
                    action = "DELETE_UNUSED_LICENSE",
                    licenseKey = licenseKey,
                    details = "حذف مفتاح غير مستخدم ($licenseKey)"
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firestoreErr = generateSequence(e as Throwable) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreErr != null) {
                    handleFirestoreError(firestoreErr, OperationType.DELETE, docPath)
                    val msg = if (firestoreErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        "لا يمكن حذف مفتاح مُستخدم مسبقاً؛ تبقى سجلات التفعيل محفوظة دائماً."
                    } else {
                        "تعذر حذف المفتاح (${firestoreErr.code.name})."
                    }
                    Result.failure(LicenseActivationException(msg))
                } else {
                    handleFirestoreError(e, OperationType.DELETE, docPath)
                    Result.failure(LicenseActivationException("حدث خطأ أثناء حذف المفتاح."))
                }
            }
        }

    open suspend fun recordOwnerAuthAudit(uid: String, email: String) {
        appendAuditLog(
            uid = uid,
            email = email,
            action = "OWNER_AUTH_VERIFIED",
            licenseKey = null,
            details = "تم التحقق من جلسة المالك وفتح لوحة الإدارة"
        )
    }

    open suspend fun recordOwnerSignOutAudit(uid: String, email: String) {
        appendAuditLog(
            uid = uid,
            email = email,
            action = "OWNER_SIGN_OUT",
            licenseKey = null,
            details = "تم إنهاء جلسة المالك وإتاحة تسجيل الدخول مجدداً"
        )
    }

    private suspend fun appendAuditLog(
        uid: String,
        email: String,
        action: String,
        licenseKey: String?,
        details: String
    ) {
        runCatching {
            val id = "aud_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
            val payload = buildMap<String, Any> {
                put("action", action.take(64))
                put("details", details.take(400))
                put("actorUid", uid)
                put("actorEmail", email)
                put("createdAt", FieldValue.serverTimestamp())
                if (!licenseKey.isNullOrBlank()) {
                    put("licenseKey", licenseKey.take(64))
                }
            }
            withTimeoutOrNull(6_000L) {
                db.collection(COLLECTION_ADMIN_AUDIT_LOGS).document(id).set(payload).await()
            }
        }
    }

    private fun buildFailureMessage(base: String, lockSeconds: Long): String {
        return if (lockSeconds > 0L) {
            "$base\nتم تفعيل الحماية المؤقتة: انتظر $lockSeconds ثانية قبل المحاولة التالية."
        } else {
            base
        }
    }

    companion object {
        const val COLLECTION_LICENSES = "licenses"
        const val COLLECTION_LICENSE_SYNC = "license_sync"
        private const val SERVER_TIME_ENDPOINT = "https://clients3.google.com/generate_204"
        private const val SERVER_TIME_TIMEOUT_MS = 3_500L
        const val COLLECTION_APP_CONFIG = "app_config"
        const val DOC_OWNER_REGISTRY = "owner_registry"
        const val DOC_OWNER_GATE = "owner_gate"
        const val COLLECTION_ADMIN_AUDIT_LOGS = "admin_audit_logs"
        const val OWNER_ADMIN_EMAIL = "garmarmar293@gmail.com"
        const val OWNER_ROLE_VALUE = "SUPER_OWNER"
        const val GENERIC_UNAUTHORIZED_MESSAGE = "هذا الحساب غير مخوّل للوصول"

        private const val TRANSACTION_TIMEOUT_MS = 20_000L
        private const val AUTH_VERIFY_TIMEOUT_MS = 12_000L
        private const val HEARTBEAT_TIMEOUT_MS = 5_000L
        private const val KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val KEY_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9_\\-]{10,62}[A-Za-z0-9]$")

        fun normalizeCandidate(raw: String): String =
            raw.trim().replace(" ", "")

        fun isValidLicenseFormat(key: String): Boolean =
            key.length in 12..64 && KEY_REGEX.matches(key)

        fun generateHighEntropyLicenseKey(random: SecureRandom = SecureRandom()): String {
            fun group(len: Int): String = buildString(len) {
                repeat(len) {
                    append(KEY_ALPHABET[random.nextInt(KEY_ALPHABET.length)])
                }
            }
            return "MAMO-${group(4)}-${group(4)}-${group(4)}"
        }
    }
}
