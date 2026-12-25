package com.example.core.security

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceIdentitySnapshot(
    val fingerprintHash: String,
    val displayCode: String,
    val appPackage: String,
    val appSignatureSha256: String
)

@Serializable
data class LicenseProofEnvelope(
    val version: Int = 1,
    val licenseKeyHash: String,
    val deviceFingerprint: String,
    val appPackage: String,
    val appSignatureSha256: String,
    val activatedAtMillis: Long,
    val nonce: String,
    val licenseType: String = "PERMANENT",
    val durationDays: Int = 0,
    val expiresAtMillis: Long = 0L,
    val licenseKeyPlaintext: String = ""
)

@Serializable
private data class ThrottleRecord(
    val failedAttempts: Int = 0,
    val lockedUntilWallMs: Long = 0L,
    val lockedUntilElapsedMs: Long = 0L
)

interface KeystoreAeadCipher {
    fun encrypt(plainBytes: ByteArray): ByteArray
    fun decrypt(sealedBytes: ByteArray): ByteArray
}

class AndroidKeystoreLicenseCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : KeystoreAeadCipher {

    override fun encrypt(plainBytes: ByteArray): ByteArray {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv.size == GCM_IV_LENGTH) { "Unexpected GCM IV length" }
        val cipherText = cipher.doFinal(plainBytes)
        return MAGIC_HEADER + iv + cipherText
    }

    override fun decrypt(sealedBytes: ByteArray): ByteArray {
        require(sealedBytes.size > MAGIC_HEADER.size + GCM_IV_LENGTH + 16) {
            "Corrupted license proof length"
        }
        val header = sealedBytes.copyOfRange(0, MAGIC_HEADER.size)
        require(header.contentEquals(MAGIC_HEADER)) { "Invalid license proof header" }
        val iv = sealedBytes.copyOfRange(MAGIC_HEADER.size, MAGIC_HEADER.size + GCM_IV_LENGTH)
        val cipherText = sealedBytes.copyOfRange(MAGIC_HEADER.size + GCM_IV_LENGTH, sealedBytes.size)
        val secretKey = getExistingSecretKey()
            ?: throw IllegalStateException("AndroidKeyStore key missing for license proof")
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    private fun getExistingSecretKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getKey(keyAlias, null) as? SecretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "mamo_hardware_license_aes_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private val MAGIC_HEADER = "MLC1".toByteArray(Charsets.US_ASCII)
    }
}

@Singleton
class LicenseSecurityVault @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var cipherOverride: KeystoreAeadCipher? = null

    internal constructor(
        context: Context,
        cipherOverride: KeystoreAeadCipher
    ) : this(context) {
        this.cipherOverride = cipherOverride
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val aeadCipher: KeystoreAeadCipher
        get() = cipherOverride ?: AndroidKeystoreLicenseCipher()

    private val lock = Any()

    private fun licenseProofFile(): File {
        val dir = context.noBackupFilesDir ?: context.filesDir
        return File(dir, LICENSE_FILE_NAME)
    }

    private fun throttleFile(): File {
        val dir = context.noBackupFilesDir ?: context.filesDir
        return File(dir, THROTTLE_FILE_NAME)
    }

    @SuppressLint("HardwareIds")
    fun readDeviceIdentity(): DeviceIdentitySnapshot {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "unknown_aid" }

        val signing = AppSigningInfoHelper.readCurrentAppSigningFingerprints(context)
        val sigHex = signing.sha256.replace(":", "").lowercase(Locale.US)
            .takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
            ?: sha256Hex("fallback_sig_${context.packageName}")

        val hardwareSeed = listOf(
            "MAMO_HW_V1",
            androidId,
            Build.BOARD.orEmpty(),
            Build.BRAND.orEmpty(),
            Build.DEVICE.orEmpty(),
            Build.HARDWARE.orEmpty(),
            Build.MANUFACTURER.orEmpty(),
            Build.MODEL.orEmpty(),
            Build.PRODUCT.orEmpty(),
            context.packageName,
            sigHex
        ).joinToString("|")

        val fingerprintHash = sha256Hex(hardwareSeed)
        val upper12 = fingerprintHash.take(12).uppercase(Locale.US)
        val displayCode = upper12.chunked(4).joinToString("-")

        return DeviceIdentitySnapshot(
            fingerprintHash = fingerprintHash,
            displayCode = displayCode,
            appPackage = context.packageName,
            appSignatureSha256 = sigHex
        )
    }

    fun hashLicenseKey(normalizedKey: String): String =
        sha256Hex("MAMO_LIC_KEY_V1|$normalizedKey")

    fun sealActivation(
        normalizedKey: String,
        licenseType: String = "PERMANENT",
        durationDays: Int = 0
    ): LicenseProofEnvelope {
        synchronized(lock) {
            val identity = readDeviceIdentity()
            val nonceBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val now = System.currentTimeMillis()
            val expiresAt = if (durationDays > 0) {
                now + durationDays.toLong() * 86_400_000L
            } else {
                0L
            }
            val envelope = LicenseProofEnvelope(
                version = 1,
                licenseKeyHash = hashLicenseKey(normalizedKey),
                deviceFingerprint = identity.fingerprintHash,
                appPackage = identity.appPackage,
                appSignatureSha256 = identity.appSignatureSha256,
                activatedAtMillis = now,
                nonce = nonceBytes.joinToString("") { "%02x".format(it) },
                licenseType = licenseType,
                durationDays = durationDays.coerceAtLeast(0),
                expiresAtMillis = expiresAt,
                licenseKeyPlaintext = normalizedKey
            )
            writeSealedEnvelope(envelope)
            clearFailedAttempts()
            return envelope
        }
    }

    /**
     * Strictly verifies the hardware-encrypted license proof against live device fingerprint,
     * package name, APK signing certificate, and optional expiration window.
     * Fails closed on ANY mismatch or tampering.
     */
    fun verifyLocalProof(): LicenseProofEnvelope? {
        val envelope = readEnvelopeForRenewalSync() ?: return null
        val notExpired = envelope.expiresAtMillis <= 0L ||
            System.currentTimeMillis() <= envelope.expiresAtMillis
        return if (notExpired) envelope else null
    }

    /**
     * Reads and strictly authenticates the sealed proof (GCM tag, hardware fingerprint,
     * package name, APK signing cert, hashes, nonce, version) while allowing expired terms
     * so remote renewals can unlock the device seamlessly without re-entering the key.
     */
    fun readEnvelopeForRenewalSync(): LicenseProofEnvelope? {
        synchronized(lock) {
            val target = licenseProofFile()
            if (!target.exists() || !target.isFile) return null
            return runCatching {
                val sealedBytes = target.readBytes()
                val plainBytes = aeadCipher.decrypt(sealedBytes)
                val envelope = json.decodeFromString<LicenseProofEnvelope>(
                    plainBytes.toString(Charsets.UTF_8)
                )
                val live = readDeviceIdentity()
                val fingerprintMatches = MessageDigest.isEqual(
                    envelope.deviceFingerprint.toByteArray(Charsets.US_ASCII),
                    live.fingerprintHash.toByteArray(Charsets.US_ASCII)
                )
                val packageMatches = envelope.appPackage == live.appPackage
                val sigMatches = MessageDigest.isEqual(
                    envelope.appSignatureSha256.toByteArray(Charsets.US_ASCII),
                    live.appSignatureSha256.toByteArray(Charsets.US_ASCII)
                )
                val keyHashValid = isLowerHex(envelope.licenseKeyHash, 64) &&
                    isLowerHex(envelope.deviceFingerprint, 64) &&
                    isLowerHex(envelope.appSignatureSha256, 64) &&
                    isLowerHex(envelope.nonce, 32) &&
                    envelope.activatedAtMillis > 0L &&
                    envelope.version == 1

                if (fingerprintMatches && packageMatches && sigMatches && keyHashValid) {
                    envelope
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    /**
     * Atomically updates the license term on an existing hardware-bound proof after
     * confirming a remote renewal or permanent upgrade from the server sync mirror.
     */
    fun updateProofTerm(
        licenseType: String,
        durationDays: Int,
        serverExpiresAtMillis: Long
    ): LicenseProofEnvelope? {
        synchronized(lock) {
            val current = readEnvelopeForRenewalSync() ?: return null
            val resolvedDuration = durationDays.coerceAtLeast(0)
            val resolvedExpiry = when {
                resolvedDuration == 0 || licenseType == "PERMANENT" -> 0L
                serverExpiresAtMillis > 0L -> serverExpiresAtMillis
                else -> current.activatedAtMillis + resolvedDuration.toLong() * MS_PER_DAY
            }
            val updated = current.copy(
                licenseType = licenseType,
                durationDays = resolvedDuration,
                expiresAtMillis = resolvedExpiry
            )
            writeSealedEnvelope(updated)
            return updated
        }
    }

    private fun writeSealedEnvelope(envelope: LicenseProofEnvelope) {
        val plainBytes = json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
        val sealedBytes = aeadCipher.encrypt(plainBytes)
        val target = licenseProofFile()
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeBytes(sealedBytes)
        if (!temp.renameTo(target)) {
            target.writeBytes(sealedBytes)
            temp.delete()
        }
    }

    fun revokeLocalProof() {
        synchronized(lock) {
            runCatching { licenseProofFile().delete() }
        }
    }

    fun clearProofForTest() {
        synchronized(lock) {
            licenseProofFile().delete()
            throttleFile().delete()
        }
    }

    fun remainingCooldownSeconds(): Long {
        synchronized(lock) {
            val record = readThrottleRecord() ?: return 0L
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val remWallMs = (record.lockedUntilWallMs - nowWall).coerceAtLeast(0L)
            val remElapsedMs = (record.lockedUntilElapsedMs - nowElapsed).coerceAtLeast(0L)
            val maxRemMs = maxOf(remWallMs, remElapsedMs)
            return if (maxRemMs <= 0L) 0L else ((maxRemMs + 999L) / 1000L)
        }
    }

    fun recordFailedAttempt(): Long {
        synchronized(lock) {
            val prev = readThrottleRecord() ?: ThrottleRecord()
            val attempts = prev.failedAttempts + 1
            val cooldownMs = when {
                attempts < 5 -> 0L
                attempts == 5 -> 30_000L
                attempts == 6 -> 120_000L
                else -> 600_000L
            }
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val next = ThrottleRecord(
                failedAttempts = attempts,
                lockedUntilWallMs = if (cooldownMs > 0L) nowWall + cooldownMs else 0L,
                lockedUntilElapsedMs = if (cooldownMs > 0L) nowElapsed + cooldownMs else 0L
            )
            writeThrottleRecord(next)
            return cooldownMs / 1000L
        }
    }

    fun clearFailedAttempts() {
        synchronized(lock) {
            runCatching { throttleFile().delete() }
        }
    }

    private fun readThrottleRecord(): ThrottleRecord? {
        val file = throttleFile()
        if (!file.exists()) return null
        return runCatching {
            val bytes = aeadCipher.decrypt(file.readBytes())
            json.decodeFromString<ThrottleRecord>(bytes.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun writeThrottleRecord(record: ThrottleRecord) {
        runCatching {
            val file = throttleFile()
            file.parentFile?.mkdirs()
            val sealed = aeadCipher.encrypt(json.encodeToString(record).toByteArray(Charsets.UTF_8))
            file.writeBytes(sealed)
        }
    }

    companion object {
        private const val LICENSE_FILE_NAME = ".mamo_lic_v1.bin"
        private const val THROTTLE_FILE_NAME = ".mamo_lic_throttle.bin"
        const val MS_PER_DAY = 86_400_000L
        const val EXPIRY_WARNING_THRESHOLD_DAYS = 7

        fun daysUntilExpiry(
            envelope: LicenseProofEnvelope,
            nowMillis: Long = System.currentTimeMillis()
        ): Int? {
            if (envelope.expiresAtMillis <= 0L) return null
            val remainingMs = envelope.expiresAtMillis - nowMillis
            if (remainingMs <= 0L) return 0
            return ((remainingMs + MS_PER_DAY - 1L) / MS_PER_DAY).toInt()
        }

        fun shouldWarnExpiry(
            envelope: LicenseProofEnvelope,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            val days = daysUntilExpiry(envelope, nowMillis) ?: return false
            return days in 0..EXPIRY_WARNING_THRESHOLD_DAYS
        }

        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun isLowerHex(value: String, expectedLength: Int): Boolean {
            return value.length == expectedLength &&
                value.all { ch -> ch in '0'..'9' || ch in 'a'..'f' }
        }
    }
}
