package com.example

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.security.KeystoreAeadCipher
import com.example.core.security.LicenseProofEnvelope
import com.example.core.security.LicenseSecurityVault
import com.example.data.local.MamoDatabase
import com.example.data.local.entity.UserEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.ActiveSession
import com.example.data.repository.AdminAuditLogRecord
import com.example.data.repository.AuthRepository
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseRepository
import com.example.data.repository.LicenseStatus
import com.example.data.repository.LicenseTypeOption
import com.example.data.repository.OwnerGateStatus
import com.example.data.repository.OwnerSessionVerificationResult
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.components.LicenseExpiryWarningRibbon
import com.example.ui.screens.LicenseActivationScreen
import com.example.ui.screens.LicenseAdminScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.SecretOwnerAuthDialog
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.AuthGateState
import com.example.ui.viewmodel.LicenseAdminUiState
import com.example.ui.viewmodel.LicenseAdminViewModel
import com.example.ui.viewmodel.OwnerGateLockUiState
import com.example.ui.viewmodel.SessionViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private class InMemoryAesGcmCipher(
    keyBytes: ByteArray = ByteArray(32) { idx -> (idx * 7 + 3).toByte() }
) : KeystoreAeadCipher {

    private val secretKey: SecretKey = SecretKeySpec(keyBytes, "AES")

    override fun encrypt(plainBytes: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val cipherText = cipher.doFinal(plainBytes)
        return byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), '1'.code.toByte()) + iv + cipherText
    }

    override fun decrypt(sealedBytes: ByteArray): ByteArray {
        require(sealedBytes.size > 3 + 12 + 16) { "Corrupted bytes" }
        require(
            sealedBytes[0] == 'M'.code.toByte() &&
                sealedBytes[1] == 'T'.code.toByte() &&
                sealedBytes[2] == '1'.code.toByte()
        ) { "Bad header" }
        val iv = sealedBytes.copyOfRange(3, 15)
        val cipherText = sealedBytes.copyOfRange(15, sealedBytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LicenseGateAndSecurityRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var authRepo: AuthRepository
    private lateinit var cipher: InMemoryAesGcmCipher
    private lateinit var vault: LicenseSecurityVault
    private lateinit var licenseRepo: LicenseRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MamoDatabase.DB_NAME)

        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID,
            "robo_device_android_id_001"
        )

        if (FirebaseApp.getApps(context).isEmpty()) {
            val initialized = FirebaseApp.initializeApp(context)
            if (initialized == null) {
                FirebaseApp.initializeApp(
                    context,
                    FirebaseOptions.Builder()
                        .setProjectId("gen-lang-client-0193390316")
                        .setApplicationId("1:813081652212:android:robolectrictest")
                        .setApiKey("AIzaSyRobolectricTestKey0000000000000")
                        .build()
                )
            }
        }

        val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

        cipher = InMemoryAesGcmCipher()
        vault = LicenseSecurityVault(context, cipher)
        vault.clearProofForTest()

        licenseRepo = LicenseRepository(firestore, vault)

        db = Room.databaseBuilder(context, MamoDatabase::class.java, MamoDatabase.DB_NAME)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .addCallback(MamoDatabase.FOREIGN_KEY_CALLBACK)
            .build()

        prefsRepo = PreferencesRepository(context)
        authRepo = AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        )
    }

    @After
    fun teardown() {
        vault.clearProofForTest()
        db.close()
        context.deleteDatabase(MamoDatabase.DB_NAME)
    }

    @Test
    fun licenseVault_sealsAndVerifiesOnSameDevice_andFailsClosedOnTamperCloneOrExpiry() {
        assertNull(vault.verifyLocalProof())

        val sealed = vault.sealActivation("MAMO-9F4K-7X2Q-8B1M")
        val verified = vault.verifyLocalProof()
        assertNotNull(verified)
        assertEquals(sealed.deviceFingerprint, verified!!.deviceFingerprint)
        assertEquals(sealed.licenseKeyHash, verified.licenseKeyHash)

        // 1. Cloning the encrypted file onto another device (different hardware KeyStore key) fails closed
        val otherDeviceVault = LicenseSecurityVault(
            context,
            InMemoryAesGcmCipher(ByteArray(32) { idx -> (idx * 13 + 9).toByte() })
        )
        assertNull(otherDeviceVault.verifyLocalProof())

        // 2. Same device key, but ANDROID_ID changed (clone/emulator spoofing) fails closed
        val originalIdentity = vault.readDeviceIdentity()
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID,
            "cloned_device_android_id_999"
        )
        val spoofedIdentity = vault.readDeviceIdentity()
        assertNotEquals(originalIdentity.fingerprintHash, spoofedIdentity.fingerprintHash)
        assertNull(vault.verifyLocalProof())

        // Restore original ANDROID_ID -> verification works again
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID,
            "robo_device_android_id_001"
        )
        assertNotNull(vault.verifyLocalProof())

        // 3. Expired timed envelope fails closed
        val expiredEnvelope = sealed.copy(
            licenseType = "TRIAL",
            durationDays = 7,
            expiresAtMillis = System.currentTimeMillis() - 10_000L
        )
        val noBackupDir = context.noBackupFilesDir ?: context.filesDir
        val proofFile = File(noBackupDir, ".mamo_lic_v1.bin")
        proofFile.writeBytes(cipher.encrypt(Json.encodeToString(expiredEnvelope).toByteArray(Charsets.UTF_8)))
        assertNull(vault.verifyLocalProof())

        // 4. Legacy v1 payload JSON without newly added fields remains 100% valid offline
        val legacyJson = """
            {"version":1,"licenseKeyHash":"${sealed.licenseKeyHash}","deviceFingerprint":"${sealed.deviceFingerprint}","appPackage":"${sealed.appPackage}","appSignatureSha256":"${sealed.appSignatureSha256}","activatedAtMillis":${sealed.activatedAtMillis},"nonce":"${sealed.nonce}"}
        """.trimIndent()
        proofFile.writeBytes(cipher.encrypt(legacyJson.toByteArray(Charsets.UTF_8)))
        val legacyVerified = vault.verifyLocalProof()
        assertNotNull(legacyVerified)
        assertEquals("PERMANENT", legacyVerified!!.licenseType)

        // 5. Bit-flipping the sealed proof file fails GCM tag verification cleanly
        val bytes = proofFile.readBytes()
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
        proofFile.writeBytes(bytes)
        assertNull(vault.verifyLocalProof())
    }

    @Test
    fun licenseVault_enforcesBruteForceCooldownAfterFiveFailures() {
        assertEquals(0L, vault.remainingCooldownSeconds())
        repeat(4) {
            assertEquals(0L, vault.recordFailedAttempt())
        }
        val fifthLock = vault.recordFailedAttempt()
        assertEquals(30L, fifthLock)
        assertTrue(vault.remainingCooldownSeconds() in 1L..30L)

        val sixthLock = vault.recordFailedAttempt()
        assertEquals(120L, sixthLock)

        val seventhLock = vault.recordFailedAttempt()
        assertEquals(600L, seventhLock)

        vault.clearFailedAttempts()
        assertEquals(0L, vault.remainingCooldownSeconds())
    }

    @Test
    fun licenseRepository_validatesKeyFormatAndSanitizesUnauthorizedErrorMessages() {
        assertTrue(LicenseRepository.isValidLicenseFormat("MAMO-9F4K-7X2Q-8B1M"))
        assertTrue(LicenseRepository.isValidLicenseFormat("AB12_CD34-EF56"))
        assertEquals("MAMO-9F4K-7X2Q-8B1M", LicenseRepository.normalizeCandidate("  MAMO - 9F4K - 7X2Q - 8B1M  "))

        assertFalse(LicenseRepository.isValidLicenseFormat("MAMO-123"))
        assertFalse(LicenseRepository.isValidLicenseFormat("-MAMO9F4K7X2Q"))
        assertFalse(LicenseRepository.isValidLicenseFormat("MAMO-9F4K-7X2Q-!@#$"))
        assertFalse(LicenseRepository.isValidLicenseFormat("A".repeat(65)))

        assertEquals("هذا الحساب غير مخوّل للوصول", LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE)
        assertFalse(LicenseRepository.GENERIC_UNAUTHORIZED_MESSAGE.contains(LicenseRepository.OWNER_ADMIN_EMAIL))
    }

    @Test
    fun sessionViewModel_locksAllRoutesToLicenseRequiredWhenUnlicensed_andAllowsPinLoginWhenLicensed() {
        val vm = SessionViewModel(authRepo, prefsRepo, licenseRepo)
        awaitCondition { licenseRepo.status.value is LicenseStatus.Required }

        vm.onSplashFinished()
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        vm.openFirstRunSetup()
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        vm.proceedFromWelcome()
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        vm.reopenWelcome()
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        vm.completeFirstRunSetup("مدير", "1234", 15000.0, false)
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        vm.loginWithPin("u1", "1234")
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        vm.unlockAdminWithBiometric()
        awaitCondition { vm.gateState.value == AuthGateState.LicenseRequired }

        runBlocking {
            assertFalse(vm.verifyAdminPin("1234", "تست"))
        }

        // Now seal valid hardware-bound proof -> new SessionViewModel enters PinLogin cleanly
        vault.sealActivation("MAMO-9F4K-7X2Q-8B1M")
        val licensedVm = SessionViewModel(authRepo, prefsRepo, licenseRepo)
        awaitCondition { licenseRepo.status.value is LicenseStatus.Verified }
        licensedVm.onSplashFinished()
        awaitCondition { licensedVm.gateState.value == AuthGateState.PinLogin }
    }

    private fun awaitCondition(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25L)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    @Test
    fun licenseActivationScreen_submitsKey_displaysErrorAndCooldown_andBlocksBackBypass() {
        var submittedKey: String? = null
        var backExitTriggered = false

        composeRule.setContent {
            MamoAccountingTheme {
                LicenseActivationScreen(
                    deviceDisplayCode = "A1B2-C3D4-E5F6",
                    isBusy = false,
                    errorMessage = "مفتاح الترخيص غير صحيح.",
                    cooldownSeconds = 0L,
                    onActivateKey = { submittedKey = it },
                    onClearError = {},
                    onExitApp = { backExitTriggered = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("license_activation_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("device_fingerprint_code").assertIsDisplayed()
        composeRule.onNodeWithText("A1B2-C3D4-E5F6").assertIsDisplayed()
        composeRule.onNodeWithTag("license_error_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("activate_license_button").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("license_key_input").performScrollTo().performTextInput("MAMO-9F4K-7X2Q-8B1M")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("activate_license_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("MAMO-9F4K-7X2Q-8B1M", submittedKey)

        composeRule.runOnUiThread {
            (composeRule.activity as OnBackPressedDispatcherOwner)
                .onBackPressedDispatcher
                .onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue(backExitTriggered)
    }

    @Test
    fun licenseRepository_generatesUniqueHighEntropyValidKeys() {
        val keys = (1..25).map { LicenseRepository.generateHighEntropyLicenseKey() }.toSet()
        assertEquals(25, keys.size)
        keys.forEach { key ->
            assertTrue("Generated key $key must satisfy format", LicenseRepository.isValidLicenseFormat(key))
            assertTrue(key.startsWith("MAMO-"))
            assertEquals(19, key.length)
        }
    }

    @Test
    fun secretLongPress_and_LicenseAdminConsole_enforceSeparationTypesRevokeAndAuditLog() {
        var longPressed = false
        var signInClicked = false
        var generatedPair: Pair<String, LicenseTypeOption>? = null
        var revokedCall: Pair<String, Boolean>? = null
        val verifiedState = androidx.compose.runtime.mutableStateOf(false)
        val showAuthDialog = androidx.compose.runtime.mutableStateOf(false)

        val adminSession = ActiveSession(
            user = UserEntity(
                id = "admin1",
                name = "المالك",
                role = UserRole.ADMIN.name,
                pinHash = "hash",
                pinSalt = "salt",
                permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        composeRule.setContent {
            MamoAccountingTheme {
                if (showAuthDialog.value && !verifiedState.value) {
                    SecretOwnerAuthDialog(
                        isBusy = false,
                        errorMessage = null,
                        onSignInOwner = {
                            signInClicked = true
                            verifiedState.value = true
                            showAuthDialog.value = false
                        },
                        onDismiss = { showAuthDialog.value = false }
                    )
                }
                if (verifiedState.value) {
                    LicenseAdminScreen(
                        uiState = LicenseAdminUiState(
                            isOwnerVerified = true,
                            signedInEmail = LicenseRepository.OWNER_ADMIN_EMAIL,
                            licenses = listOf(
                                CloudLicenseRecord(
                                    key = "MAMO-AAAA-BBBB-CCCC",
                                    used = true,
                                    note = "عميل حلب",
                                    licenseType = LicenseTypeOption.ANNUAL,
                                    durationDays = 365,
                                    deviceFingerprint = "a".repeat(64),
                                    createdAtMillis = 1_760_000_000_000L,
                                    activatedAtMillis = 1_760_001_000_000L,
                                    lastSeenAtMillis = 1_760_002_000_000L
                                )
                            ),
                            auditLogs = listOf(
                                AdminAuditLogRecord(
                                    id = "aud_01",
                                    action = "GENERATE_LICENSE",
                                    licenseKey = "MAMO-AAAA-BBBB-CCCC",
                                    details = "توليد مفتاح سنوي (365 يوم) • عميل حلب",
                                    actorEmail = LicenseRepository.OWNER_ADMIN_EMAIL,
                                    createdAtMillis = 1_760_000_000_000L
                                )
                            )
                        ),
                        onBack = {},
                        onGenerateLicense = { note, type -> generatedPair = note to type },
                        onToggleRevokeLicense = { key, revoked -> revokedCall = key to revoked },
                        onDeleteUnusedLicense = {}
                    )
                } else {
                    MoreMenuScreen(
                        session = adminSession,
                        unreadNotifications = 0,
                        isVerifiedOwner = false,
                        onSecretOwnerGesture = {
                            longPressed = true
                            showAuthDialog.value = true
                        },
                        onNavigateSub = {},
                        onLockApp = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Customer / unverified device NEVER sees the owner license row or auth dialog
        composeRule.onNodeWithTag("more_menu_license_admin_row").assertDoesNotExist()
        composeRule.onNodeWithTag("secret_owner_auth_dialog").assertDoesNotExist()

        // Old single long-press must NOT trigger anymore
        composeRule.onNodeWithTag("more_menu_profile_header_card")
            .performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertFalse(longPressed)
        composeRule.onNodeWithTag("secret_owner_auth_dialog").assertDoesNotExist()

        // 3 taps + swipe LEFT must NOT trigger
        composeRule.onNodeWithTag("more_menu_profile_header_card").performTouchInput {
            repeat(3) {
                click()
                advanceEventTime(80L)
            }
            swipeLeft()
        }
        composeRule.waitForIdle()
        assertFalse(longPressed)

        // 3 taps + swipe RIGHT on profile header opens the secret auth dialog
        composeRule.onNodeWithTag("more_menu_profile_header_card").performTouchInput {
            repeat(3) {
                click()
                advanceEventTime(80L)
            }
            swipeRight()
        }
        composeRule.waitForIdle()
        assertTrue(longPressed)

        composeRule.onNodeWithTag("secret_owner_auth_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_google_signin_button").performClick()
        composeRule.waitForIdle()
        assertTrue(signInClicked)

        // After verification, auth dialog vanishes and full LicenseAdminScreen opens
        composeRule.onNodeWithTag("secret_owner_auth_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("license_admin_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("license_stat_total").assertIsDisplayed()
        composeRule.onNodeWithTag("license_type_chip_ANNUAL").performScrollTo().performClick()
        composeRule.onNodeWithTag("owner_license_note_input").performScrollTo().performTextInput("ورشة النور")
        composeRule.onNodeWithTag("generate_license_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("ورشة النور" to LicenseTypeOption.ANNUAL, generatedPair)

        // Revoke activated license works cleanly via confirmation dialog
        composeRule.onNodeWithTag("license_admin_licenses_list")
            .performScrollToKey("MAMO-AAAA-BBBB-CCCC")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_revoke_license_MAMO-AAAA-BBBB-CCCC")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("إيقاف الآن").performClick()
        composeRule.waitForIdle()
        assertEquals("MAMO-AAAA-BBBB-CCCC" to true, revokedCall)

        // Admin Audit Log tab shows recorded cloud audit entries
        composeRule.onNodeWithTag("license_admin_tab_audit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_audit_item_aud_01").assertIsDisplayed()
    }

    @Test
    fun moreMenuScreen_hidesLongPressEntryWhenOwnerAlreadyVerified_andAdminScreenFailsClosedIfUnverified() {
        var longPressTriggeredDuringVerified = false
        var failClosedBackCalled = false

        val adminSession = ActiveSession(
            user = UserEntity(
                id = "admin1",
                name = "المالك",
                role = UserRole.ADMIN.name,
                pinHash = "hash",
                pinSalt = "salt",
                permissionsJson = "{}"
            ),
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        val showUnverifiedAdminConsole = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            MamoAccountingTheme {
                if (showUnverifiedAdminConsole.value) {
                    LicenseAdminScreen(
                        uiState = LicenseAdminUiState(isOwnerVerified = false),
                        onBack = {
                            failClosedBackCalled = true
                            showUnverifiedAdminConsole.value = false
                        },
                        onGenerateLicense = { _, _ -> },
                        onDeleteUnusedLicense = {}
                    )
                } else {
                    MoreMenuScreen(
                        session = adminSession,
                        unreadNotifications = 0,
                        isVerifiedOwner = true,
                        onSecretOwnerGesture = { longPressTriggeredDuringVerified = true },
                        onNavigateSub = {},
                        onLockApp = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Unverified LicenseAdminScreen MUST immediately trigger onBack and hide console
        assertTrue(failClosedBackCalled)
        composeRule.onNodeWithTag("license_stat_total").assertDoesNotExist()

        // When verified owner is active on MoreMenuScreen, secret triple-tap + right swipe is suppressed
        composeRule.onNodeWithTag("more_menu_profile_header_card").performTouchInput {
            repeat(3) {
                click()
                advanceEventTime(80L)
            }
            swipeRight()
        }
        composeRule.waitForIdle()
        assertFalse(longPressTriggeredDuringVerified)
    }

    @Test
    fun licenseActivationScreen_tripleTapThenRightSwipeLogoTriggersHiddenOwnerFlow_withNoVisibleOwnerButtons() {
        var logoGestureTriggered = false
        composeRule.setContent {
            MamoAccountingTheme {
                LicenseActivationScreen(
                    deviceDisplayCode = "A1B2-C3D4-E5F6",
                    isBusy = false,
                    errorMessage = null,
                    cooldownSeconds = 0L,
                    onActivateKey = {},
                    onClearError = {},
                    onSecretOwnerGesture = { logoGestureTriggered = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("owner_google_signin_button").assertDoesNotExist()

        // Single long-press does NOT trigger
        composeRule.onNodeWithTag("license_logo_secret_trigger")
            .performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertFalse(logoGestureTriggered)

        // Swiping right without 3 taps does NOT trigger
        composeRule.onNodeWithTag("license_logo_secret_trigger")
            .performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        assertFalse(logoGestureTriggered)

        // 3 taps + swipe right triggers the hidden owner flow
        composeRule.onNodeWithTag("license_logo_secret_trigger").performTouchInput {
            repeat(3) {
                click()
                advanceEventTime(80L)
            }
            swipeRight()
        }
        composeRule.waitForIdle()
        assertTrue(logoGestureTriggered)
    }

    @Test
    fun licenseAdminViewModel_silentlyBlocksSecretSignInWhenLockedOrOffline_andUnlocksBeforeSignOut() {
        val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        val events = mutableListOf<String>()
        var simulatedGateStatus: OwnerGateStatus = OwnerGateStatus.LockedByActiveAdmin
        var simulatedCandidateOwner = false
        var simulatedSessionResult: OwnerSessionVerificationResult = OwnerSessionVerificationResult.NoActiveSession

        val fakeAuthRepo = object : AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        ) {
            override fun getCurrentFirebaseUser(): FirebaseUser? = null

            override suspend fun signInWithGoogle(
                activityContext: Context,
                linkToLocalAdmin: Boolean
            ): Result<FirebaseUser> {
                events.add("GOOGLE_SIGNIN_INVOKED")
                return Result.failure(IllegalStateException("Should not invoke in locked test"))
            }

            override suspend fun signOutFirebase() {
                events.add("FIREBASE_SIGN_OUT")
            }
        }

        val fakeLicenseRepo = object : LicenseRepository(firestore, vault) {
            override fun hasCandidateOwnerFirebaseUser(): Boolean = simulatedCandidateOwner

            override suspend fun fetchOwnerGateStatus(): OwnerGateStatus = simulatedGateStatus

            override suspend fun setOwnerGateLock(active: Boolean): Result<Unit> {
                events.add("SET_OWNER_GATE:$active")
                simulatedGateStatus = if (active) OwnerGateStatus.LockedByActiveAdmin else OwnerGateStatus.Unlocked
                return Result.success(Unit)
            }

            override suspend fun verifyServerOwnerSession(
                forceRefreshToken: Boolean,
                allowBootstrapRegistry: Boolean
            ): OwnerSessionVerificationResult = simulatedSessionResult

            override fun observeAllCloudLicenses(): Flow<Result<List<com.example.data.repository.CloudLicenseRecord>>> = emptyFlow()

            override fun observeAdminAuditLogs(): Flow<Result<List<AdminAuditLogRecord>>> = emptyFlow()

            override suspend fun recordOwnerSignOutAudit(uid: String, email: String) {
                events.add("RECORD_SIGNOUT_AUDIT:$uid")
            }
        }

        val vm = LicenseAdminViewModel(fakeAuthRepo, fakeLicenseRepo)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // 1. Admin is active on another phone -> customer gesture MUST stay 100% silent
        simulatedGateStatus = OwnerGateStatus.LockedByActiveAdmin
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        Thread.sleep(60L)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse(vm.uiState.value.showSecretAuthDialog)
        assertNull(vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.unauthorizedAlertMessage)

        // 2. Customer device is offline -> fail-closed silent denial
        simulatedGateStatus = OwnerGateStatus.UnavailableOrOffline
        vm.onSecretOwnerGestureTriggered(fromLockScreen = false)
        Thread.sleep(60L)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse(vm.uiState.value.showSecretAuthDialog)
        assertNull(vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.unauthorizedAlertMessage)

        // 3. No active admin anywhere and online -> dialog opens cleanly
        simulatedGateStatus = OwnerGateStatus.Unlocked
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        awaitCondition { vm.uiState.value.showSecretAuthDialog }
        assertTrue(vm.uiState.value.showSecretAuthDialog)

        // 4. TOCTOU race: if another phone locks the gate before Google Sign-In button completes,
        // dialog closes silently without launching Credential Manager
        simulatedGateStatus = OwnerGateStatus.LockedByActiveAdmin
        vm.signInOwnerWithGoogle(composeRule.activity)
        awaitCondition { !vm.uiState.value.showSecretAuthDialog && !vm.uiState.value.isAuthBusy }
        assertFalse(events.contains("GOOGLE_SIGNIN_INVOKED"))

        // 5. Verified owner device opens console directly even when global gate is locked,
        // and explicit sign-out unlocks global gate BEFORE calling signOutFirebase()
        events.clear()
        simulatedCandidateOwner = true
        simulatedGateStatus = OwnerGateStatus.LockedByActiveAdmin
        simulatedSessionResult = OwnerSessionVerificationResult.Authorized(
            uid = "owner_uid_pinned_01",
            email = LicenseRepository.OWNER_ADMIN_EMAIL,
            viaCustomClaim = false,
            viaRegistry = true
        )
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        awaitCondition { vm.uiState.value.isOwnerVerified && vm.uiState.value.openConsoleFromLockScreen }
        assertFalse(vm.uiState.value.showSecretAuthDialog)

        events.clear()
        vm.signOutOwnerSession()
        awaitCondition { !vm.uiState.value.isOwnerVerified && events.contains("FIREBASE_SIGN_OUT") }

        val unlockIdx = events.indexOf("SET_OWNER_GATE:false")
        val signOutIdx = events.indexOf("FIREBASE_SIGN_OUT")
        assertTrue("Expected SET_OWNER_GATE:false before FIREBASE_SIGN_OUT, got $events", unlockIdx in 0 until signOutIdx)
        assertEquals(OwnerGateStatus.Unlocked, simulatedGateStatus)
    }

    @Test
    fun ownerGateStatusBanner_displaysLockedAndErrorStates_andTriggersActions() {
        var recheckClicks = 0
        var retryClicks = 0
        val lockState = androidx.compose.runtime.mutableStateOf<OwnerGateLockUiState>(
            OwnerGateLockUiState.LockedOnServer
        )

        composeRule.setContent {
            MamoAccountingTheme {
                LicenseAdminScreen(
                    uiState = LicenseAdminUiState(
                        isOwnerVerified = true,
                        signedInEmail = LicenseRepository.OWNER_ADMIN_EMAIL,
                        ownerGateLockState = lockState.value
                    ),
                    onBack = {},
                    onGenerateLicense = { _, _ -> },
                    onDeleteUnusedLicense = {},
                    onRetryLockGate = { retryClicks++ },
                    onRecheckGate = { recheckClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("owner_gate_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_gate_recheck_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("owner_gate_retry_lock_btn").assertDoesNotExist()
        assertEquals(1, recheckClicks)

        composeRule.runOnUiThread {
            lockState.value = OwnerGateLockUiState.Error("تعذر الاتصال بالخادم")
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("تعذر الاتصال بالخادم").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_gate_retry_lock_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("owner_gate_recheck_btn").assertDoesNotExist()
        assertEquals(1, retryClicks)
    }

    @Test
    fun licenseAdminViewModel_autoDismissesOpenDialogWhenGateLocksOrOffline_andRecoversFromLockFailure() {
        val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        var simulatedGateStatus: OwnerGateStatus = OwnerGateStatus.Unlocked
        var simulatedCandidateOwner = false
        var simulatedLockResult: Result<Unit> = Result.success(Unit)
        var simulatedSessionResult: OwnerSessionVerificationResult = OwnerSessionVerificationResult.NoActiveSession

        val fakeAuthRepo = object : AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        ) {
            override fun getCurrentFirebaseUser(): FirebaseUser? = null

            override suspend fun signOutFirebase() = Unit
        }

        val fakeLicenseRepo = object : LicenseRepository(firestore, vault) {
            override fun hasCandidateOwnerFirebaseUser(): Boolean = simulatedCandidateOwner

            override suspend fun fetchOwnerGateStatus(): OwnerGateStatus = simulatedGateStatus

            override suspend fun setOwnerGateLock(active: Boolean): Result<Unit> {
                if (active) {
                    if (simulatedLockResult.isSuccess) {
                        simulatedGateStatus = OwnerGateStatus.LockedByActiveAdmin
                    }
                    return simulatedLockResult
                }
                simulatedGateStatus = OwnerGateStatus.Unlocked
                return Result.success(Unit)
            }

            override suspend fun verifyServerOwnerSession(
                forceRefreshToken: Boolean,
                allowBootstrapRegistry: Boolean
            ): OwnerSessionVerificationResult = simulatedSessionResult

            override fun observeAllCloudLicenses(): Flow<Result<List<CloudLicenseRecord>>> = emptyFlow()

            override fun observeAdminAuditLogs(): Flow<Result<List<AdminAuditLogRecord>>> = emptyFlow()
        }

        val vm = LicenseAdminViewModel(fakeAuthRepo, fakeLicenseRepo)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // 1. Open dialog while Unlocked, then returning from background while Locked auto-closes it
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        awaitCondition { vm.uiState.value.showSecretAuthDialog }

        simulatedGateStatus = OwnerGateStatus.LockedByActiveAdmin
        vm.refreshOwnerSession(forceTokenRefresh = true)
        awaitCondition { !vm.uiState.value.showSecretAuthDialog }
        assertFalse(vm.uiState.value.showSecretAuthDialog)

        // 2. Open dialog while Unlocked, then returning from background while Offline auto-closes it
        simulatedGateStatus = OwnerGateStatus.Unlocked
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        awaitCondition { vm.uiState.value.showSecretAuthDialog }

        simulatedGateStatus = OwnerGateStatus.UnavailableOrOffline
        vm.refreshOwnerSession(forceTokenRefresh = true)
        awaitCondition { !vm.uiState.value.showSecretAuthDialog }
        assertFalse(vm.uiState.value.showSecretAuthDialog)

        // 3. Verified owner encounters server lock failure -> Error state exposed -> Retry succeeds to LockedOnServer
        simulatedCandidateOwner = true
        simulatedSessionResult = OwnerSessionVerificationResult.Authorized(
            uid = "owner_uid_pinned_01",
            email = LicenseRepository.OWNER_ADMIN_EMAIL,
            viaCustomClaim = false,
            viaRegistry = true
        )
        simulatedLockResult = Result.failure(IllegalStateException("فشل كتابة القفل"))
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        awaitCondition {
            vm.uiState.value.isOwnerVerified && vm.uiState.value.ownerGateLockState is OwnerGateLockUiState.Error
        }
        assertEquals(
            "فشل كتابة القفل",
            (vm.uiState.value.ownerGateLockState as OwnerGateLockUiState.Error).message
        )

        simulatedLockResult = Result.success(Unit)
        vm.retryLockOwnerGate()
        awaitCondition { vm.uiState.value.ownerGateLockState == OwnerGateLockUiState.LockedOnServer }
        assertEquals(OwnerGateStatus.LockedByActiveAdmin, simulatedGateStatus)

        // 4. Rechecking when server was unlocked externally automatically re-locks
        simulatedGateStatus = OwnerGateStatus.Unlocked
        vm.recheckOwnerGateStatus()
        awaitCondition {
            vm.uiState.value.ownerGateLockState == OwnerGateLockUiState.LockedOnServer &&
                simulatedGateStatus == OwnerGateStatus.LockedByActiveAdmin
        }
    }

    @Test
    fun licenseVault_supportsRemoteRenewalAndExpiryWarningThreshold() {
        val sealed = vault.sealActivation(
            normalizedKey = "MAMO-RNW1-2233-4455",
            licenseType = "TRIAL",
            durationDays = 5
        )
        assertEquals(5, LicenseSecurityVault.daysUntilExpiry(sealed, sealed.activatedAtMillis))
        assertTrue(LicenseSecurityVault.shouldWarnExpiry(sealed, sealed.activatedAtMillis))

        // Simulate expired proof on disk
        val expiredEnvelope = sealed.copy(
            expiresAtMillis = System.currentTimeMillis() - 60_000L
        )
        val noBackupDir = context.noBackupFilesDir ?: context.filesDir
        val proofFile = File(noBackupDir, ".mamo_lic_v1.bin")
        proofFile.writeBytes(cipher.encrypt(Json.encodeToString(expiredEnvelope).toByteArray(Charsets.UTF_8)))
        assertNull(vault.verifyLocalProof())
        assertNotNull(vault.readEnvelopeForRenewalSync())

        // Remote renewal extends term cleanly -> device unlocks again
        val futureExpiry = System.currentTimeMillis() + 30L * LicenseSecurityVault.MS_PER_DAY
        val renewed = vault.updateProofTerm(
            licenseType = "MONTHLY",
            durationDays = 35,
            serverExpiresAtMillis = futureExpiry
        )
        assertNotNull(renewed)
        assertNotNull(vault.verifyLocalProof())
        assertFalse(LicenseSecurityVault.shouldWarnExpiry(renewed!!))

        // Remote upgrade to PERMANENT clears expiry
        val perm = vault.updateProofTerm(
            licenseType = "PERMANENT",
            durationDays = 0,
            serverExpiresAtMillis = 0L
        )
        assertNotNull(perm)
        assertEquals(0L, perm!!.expiresAtMillis)
        assertNull(LicenseSecurityVault.daysUntilExpiry(perm))
        assertFalse(LicenseSecurityVault.shouldWarnExpiry(perm))
    }

    @Test
    fun licenseAdminViewModel_allowsSameOwnerDeviceRecoveryWhenGateLocked_andHandlesBatchTransferRenew() {
        val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        var simulatedGateStatus: OwnerGateStatus = OwnerGateStatus.UnlockedForOwnerDevice
        var simulatedSessionResult: OwnerSessionVerificationResult = OwnerSessionVerificationResult.Authorized(
            uid = "owner_uid_pinned_01",
            email = LicenseRepository.OWNER_ADMIN_EMAIL,
            viaCustomClaim = false,
            viaRegistry = true
        )
        var batchRequested: Triple<Int, String, LicenseTypeOption>? = null
        var transferredKey: String? = null
        var renewedCall: Triple<String, Int, Boolean>? = null

        val fakeAuthRepo = object : AuthRepository(
            context = context,
            db = db,
            userDao = db.userDao(),
            inventoryDao = db.inventoryDao(),
            exchangeRateDao = db.exchangeRateDao(),
            systemDao = db.systemDao(),
            localAlertNotifier = LocalAlertNotifier.noop()
        ) {
            override fun getCurrentFirebaseUser(): FirebaseUser? = null
            override suspend fun signOutFirebase() = Unit
        }

        val fakeLicenseRepo = object : LicenseRepository(firestore, vault) {
            override fun hasCandidateOwnerFirebaseUser(): Boolean = false
            override suspend fun fetchOwnerGateStatus(): OwnerGateStatus = simulatedGateStatus
            override suspend fun setOwnerGateLock(active: Boolean): Result<Unit> = Result.success(Unit)
            override suspend fun verifyServerOwnerSession(
                forceRefreshToken: Boolean,
                allowBootstrapRegistry: Boolean
            ): OwnerSessionVerificationResult = simulatedSessionResult

            override fun observeAllCloudLicenses(): Flow<Result<List<CloudLicenseRecord>>> = emptyFlow()
            override fun observeAdminAuditLogs(): Flow<Result<List<AdminAuditLogRecord>>> = emptyFlow()

            override suspend fun generateBatchCloudLicenseKeys(
                count: Int,
                notePrefix: String,
                licenseType: LicenseTypeOption
            ): Result<List<CloudLicenseRecord>> {
                batchRequested = Triple(count, notePrefix, licenseType)
                return Result.success(
                    (1..count).map { idx ->
                        CloudLicenseRecord(
                            key = "MAMO-BCH${idx}-1111-2222",
                            used = false,
                            note = "$notePrefix #$idx",
                            licenseType = licenseType,
                            durationDays = licenseType.durationDays
                        )
                    }
                )
            }

            override suspend fun transferLicenseToNewDevice(record: CloudLicenseRecord): Result<Unit> {
                transferredKey = record.key
                return Result.success(Unit)
            }

            override suspend fun renewLicenseDuration(
                record: CloudLicenseRecord,
                addDays: Int,
                upgradeToPermanent: Boolean
            ): Result<Unit> {
                renewedCall = Triple(record.key, addDays, upgradeToPermanent)
                return Result.success(Unit)
            }
        }

        val vm = LicenseAdminViewModel(fakeAuthRepo, fakeLicenseRepo)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        // Same owner device recovers even after clearing app storage while server gate stays locked for others
        vm.onSecretOwnerGestureTriggered(fromLockScreen = true)
        awaitCondition { vm.uiState.value.showSecretAuthDialog }
        assertTrue(vm.uiState.value.showSecretAuthDialog)

        // Batch generation
        vm.generateLicenseBatch(5, "دفعة رمضان", LicenseTypeOption.MONTHLY)
        awaitCondition { vm.uiState.value.lastGeneratedBatch.size == 5 }
        assertEquals(Triple(5, "دفعة رمضان", LicenseTypeOption.MONTHLY), batchRequested)

        // Transfer & renew
        val targetRecord = CloudLicenseRecord(
            key = "MAMO-TRNS-1111-2222",
            used = true,
            licenseType = LicenseTypeOption.MONTHLY,
            durationDays = 30,
            activatedAtMillis = System.currentTimeMillis() - 25L * LicenseSecurityVault.MS_PER_DAY
        )
        vm.transferLicenseReset(targetRecord)
        awaitCondition { transferredKey == "MAMO-TRNS-1111-2222" }

        vm.renewLicenseDuration(targetRecord, 90, false)
        awaitCondition { renewedCall == Triple("MAMO-TRNS-1111-2222", 90, false) }
    }

    @Test
    fun licenseExpiryWarningRibbon_and_AdminBatchTransferRenewUi_workProperly() {
        val now = System.currentTimeMillis()
        val expiringEnv = LicenseProofEnvelope(
            licenseKeyHash = "a".repeat(64),
            deviceFingerprint = "b".repeat(64),
            appPackage = "com.aistudio.mamoaccounting.k7m2px",
            appSignatureSha256 = "c".repeat(64),
            activatedAtMillis = now - 4L * LicenseSecurityVault.MS_PER_DAY,
            nonce = "d".repeat(32),
            licenseType = "TRIAL",
            durationDays = 7,
            expiresAtMillis = now + 3L * LicenseSecurityVault.MS_PER_DAY
        )
        val dismissed = androidx.compose.runtime.mutableStateOf(false)
        var batchCall: Triple<Int, String, LicenseTypeOption>? = null
        var transferCalled = false
        var renewCall: Pair<Int, Boolean>? = null

        val batchList = listOf(
            CloudLicenseRecord(key = "MAMO-BT01-AAAA-BBBB", used = false, note = "متجر #1", licenseType = LicenseTypeOption.MONTHLY, durationDays = 30),
            CloudLicenseRecord(key = "MAMO-BT02-AAAA-BBBB", used = false, note = "متجر #2", licenseType = LicenseTypeOption.MONTHLY, durationDays = 30)
        )
        val activeRec = CloudLicenseRecord(
            key = "MAMO-ACT1-CCCC-DDDD",
            used = true,
            note = "عميل دمشق",
            licenseType = LicenseTypeOption.MONTHLY,
            durationDays = 30,
            deviceFingerprint = "f".repeat(64),
            activatedAtMillis = now - 28L * LicenseSecurityVault.MS_PER_DAY
        )

        composeRule.setContent {
            MamoAccountingTheme {
                androidx.compose.foundation.layout.Column {
                    LicenseExpiryWarningRibbon(
                        licenseStatus = LicenseStatus.Verified(expiringEnv),
                        dismissed = dismissed.value,
                        onDismiss = { dismissed.value = true }
                    )
                    LicenseAdminScreen(
                        uiState = LicenseAdminUiState(
                            isOwnerVerified = true,
                            signedInEmail = LicenseRepository.OWNER_ADMIN_EMAIL,
                            licenses = listOf(activeRec),
                            lastGeneratedBatch = batchList
                        ),
                        onBack = {},
                        onGenerateLicense = { _, _ -> },
                        onGenerateBatch = { count, note, type -> batchCall = Triple(count, note, type) },
                        onTransferLicense = { transferCalled = true },
                        onRenewLicense = { _, days, perm -> renewCall = days to perm },
                        onDeleteUnusedLicense = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Customer expiry warning banner displays and dismisses cleanly
        composeRule.onNodeWithTag("license_expiry_warning_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("license_expiry_warning_dismiss_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed.value)

        // Batch generation card & controls
        composeRule.onNodeWithTag("batch_count_chip_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("owner_license_note_input").performScrollTo().performTextInput("موزع")
        composeRule.onNodeWithTag("generate_license_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(5, "موزع", LicenseTypeOption.PERMANENT), batchCall)

        composeRule.onNodeWithTag("license_admin_licenses_list").performScrollToKey("generated_batch_card")
        composeRule.onNodeWithTag("generated_batch_card").assertIsDisplayed()

        // Transfer & Renew dialogs on active license
        composeRule.onNodeWithTag("license_admin_licenses_list").performScrollToKey("MAMO-ACT1-CCCC-DDDD")
        composeRule.onNodeWithTag("transfer_license_MAMO-ACT1-CCCC-DDDD").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_transfer_license_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(transferCalled)

        composeRule.onNodeWithTag("renew_license_MAMO-ACT1-CCCC-DDDD").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("renew_days_chip_90").performClick()
        composeRule.onNodeWithTag("confirm_renew_license_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(90 to false, renewCall)
    }

    @Test
    fun licenseActivationScreen_showsRenewalCheckButtonOnlyWhenExpiredLicenseExists() {
        var checkClicked = false
        val hasExpired = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            MamoAccountingTheme {
                LicenseActivationScreen(
                    deviceDisplayCode = "A1B2-C3D4-E5F6",
                    isBusy = false,
                    errorMessage = null,
                    cooldownSeconds = 0L,
                    onActivateKey = {},
                    onClearError = {},
                    hasRecoverableExpiredLicense = hasExpired.value,
                    onCheckRenewal = { checkClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("check_license_renewal_button").assertDoesNotExist()

        composeRule.runOnUiThread { hasExpired.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("check_license_renewal_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(checkClicked)
    }
}
