package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.KeystoreAeadCipher
import com.example.core.security.LicenseSecurityVault
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseStatus
import com.example.data.repository.LicenseTypeOption
import com.example.ui.components.LicenseExpiryWarningRibbon
import com.example.ui.screens.LicenseMonitorCard
import com.example.ui.theme.MamoAccountingTheme
import java.text.SimpleDateFormat
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class LicenseClockProtectionRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var cipher: KeystoreAeadCipher
    private var fakeWallMs: Long = 1_760_000_000_000L
    private var fakeElapsedMs: Long = 100_000L
    private var fakeBootCount: Int = 10
    private lateinit var vault: LicenseSecurityVault

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        cipher = object : KeystoreAeadCipher {
            override fun encrypt(plainBytes: ByteArray): ByteArray = plainBytes.reversedArray()
            override fun decrypt(sealedBytes: ByteArray): ByteArray = sealedBytes.reversedArray()
        }
        fakeWallMs = System.currentTimeMillis()
        fakeElapsedMs = 100_000L
        fakeBootCount = 10
        vault = LicenseSecurityVault(
            context = context,
            cipherOverride = cipher,
            wallClockProvider = { fakeWallMs },
            elapsedClockProvider = { fakeElapsedMs },
            bootCountProvider = { fakeBootCount }
        )
        vault.clearProofForTest()
    }

    @After
    fun tearDown() {
        vault.clearProofForTest()
    }

    @Test
    fun rollbackByOneDay_freezesRemainingDaysAtSixAndFlagsRollback() {
        val sealed = vault.sealActivation(
            normalizedKey = "MAMO-TRIAL-1111-2222",
            licenseType = "TRIAL",
            durationDays = 7,
            serverNowMillis = fakeWallMs
        )
        assertEquals(
            7,
            LicenseSecurityVault.daysUntilExpiry(
                sealed,
                LicenseSecurityVault.effectiveNowMillis(sealed, fakeWallMs, fakeElapsedMs, fakeBootCount)
            )
        )
        assertFalse(sealed.clockRollbackDetected)

        // Advance 1 day and 10 minutes -> 6 days left
        val advanceMs = LicenseSecurityVault.MS_PER_DAY + 10L * 60L * 1000L
        fakeWallMs += advanceMs
        fakeElapsedMs += advanceMs
        val dayOneProof = vault.verifyLocalProof()
        assertNotNull(dayOneProof)
        assertEquals(
            6,
            LicenseSecurityVault.daysUntilExpiry(
                dayOneProof!!,
                LicenseSecurityVault.effectiveNowMillis(dayOneProof, fakeWallMs, fakeElapsedMs, fakeBootCount)
            )
        )
        assertFalse(dayOneProof.clockRollbackDetected)

        // User rolls device clock back by 1 full day!
        fakeWallMs -= LicenseSecurityVault.MS_PER_DAY
        val afterRollback = vault.verifyLocalProof()
        assertNotNull(afterRollback)
        // Must STAY 6 days, NEVER jump back to 7!
        assertEquals(
            6,
            LicenseSecurityVault.daysUntilExpiry(
                afterRollback!!,
                LicenseSecurityVault.effectiveNowMillis(afterRollback, fakeWallMs, fakeElapsedMs, fakeBootCount)
            )
        )
        assertTrue(afterRollback.clockRollbackDetected)

        // Fixing clock back to real time clears warning while staying at 6 days
        fakeWallMs += LicenseSecurityVault.MS_PER_DAY
        val afterFix = vault.verifyLocalProof()
        assertNotNull(afterFix)
        assertFalse(afterFix!!.clockRollbackDetected)
        assertEquals(
            6,
            LicenseSecurityVault.daysUntilExpiry(
                afterFix,
                LicenseSecurityVault.effectiveNowMillis(afterFix, fakeWallMs, fakeElapsedMs, fakeBootCount)
            )
        )
    }

    @Test
    fun rollbackWithin15MinuteTolerance_doesNotTriggerWarning() {
        vault.sealActivation("MAMO-TOL1-1111-2222", "TRIAL", 7, serverNowMillis = fakeWallMs)
        // Advance 1 hour
        fakeWallMs += 60L * 60L * 1000L
        fakeElapsedMs += 60L * 60L * 1000L
        assertNotNull(vault.verifyLocalProof())

        // Roll back 10 minutes (< 15 min tolerance)
        fakeWallMs -= 10L * 60L * 1000L
        val afterSmallShift = vault.verifyLocalProof()
        assertNotNull(afterSmallShift)
        assertFalse(afterSmallShift!!.clockRollbackDetected)

        // Roll back another 10 minutes (total 20 min > 15 min tolerance)
        fakeWallMs -= 10L * 60L * 1000L
        val afterBigShift = vault.verifyLocalProof()
        assertNotNull(afterBigShift)
        assertTrue(afterBigShift!!.clockRollbackDetected)
    }

    @Test
    fun offlineUptimeAdvancesEffectiveTime_evenWhileWallClockStaysRolledBack() {
        vault.sealActivation("MAMO-UPTM-1111-2222", "TRIAL", 7, serverNowMillis = fakeWallMs)
        // Move forward 1 day and roll wall back 1 day
        fakeWallMs += LicenseSecurityVault.MS_PER_DAY + 60_000L
        fakeElapsedMs += LicenseSecurityVault.MS_PER_DAY + 60_000L
        assertNotNull(vault.verifyLocalProof())
        fakeWallMs -= LicenseSecurityVault.MS_PER_DAY
        val firstRollback = vault.verifyLocalProof()!!
        assertEquals(
            6,
            LicenseSecurityVault.daysUntilExpiry(
                firstRollback,
                LicenseSecurityVault.effectiveNowMillis(firstRollback, fakeWallMs, fakeElapsedMs, fakeBootCount)
            )
        )

        // Device stays offline with rolled-back wall clock for 2 more days of uptime
        fakeElapsedMs += 2L * LicenseSecurityVault.MS_PER_DAY
        val afterUptime = vault.verifyLocalProof()
        assertNotNull(afterUptime)
        assertTrue(afterUptime!!.clockRollbackDetected)
        assertEquals(4, LicenseSecurityVault.daysUntilExpiry(afterUptime, afterUptime.maxSeenWallMs))
    }

    @Test
    fun rebootPreservesHighWaterMark_cannotRecoverDaysOrReviveExpiredLicense() {
        vault.sealActivation("MAMO-BOOT-1111-2222", "TRIAL", 7, serverNowMillis = fakeWallMs)
        // Advance 3 days -> 4 days left
        fakeWallMs += 3L * LicenseSecurityVault.MS_PER_DAY + 60_000L
        fakeElapsedMs += 3L * LicenseSecurityVault.MS_PER_DAY + 60_000L
        val mid = vault.verifyLocalProof()!!
        assertEquals(
            4,
            LicenseSecurityVault.daysUntilExpiry(
                mid,
                LicenseSecurityVault.effectiveNowMillis(mid, fakeWallMs, fakeElapsedMs, fakeBootCount)
            )
        )

        // Reboot phone AND roll date back 5 days
        fakeBootCount = 11
        fakeElapsedMs = 5_000L
        fakeWallMs -= 5L * LicenseSecurityVault.MS_PER_DAY
        val afterReboot = vault.verifyLocalProof()
        assertNotNull(afterReboot)
        assertTrue(afterReboot!!.clockRollbackDetected)
        assertEquals(4, LicenseSecurityVault.daysUntilExpiry(afterReboot, afterReboot.maxSeenWallMs))

        // Advance past expiration (another 5 days)
        fakeWallMs = mid.maxSeenWallMs + 5L * LicenseSecurityVault.MS_PER_DAY
        fakeElapsedMs += 5L * LicenseSecurityVault.MS_PER_DAY
        assertNull(vault.verifyLocalProof())

        // Try rolling back date 10 days after expiration -> MUST stay locked!
        fakeWallMs -= 10L * LicenseSecurityVault.MS_PER_DAY
        assertNull(vault.verifyLocalProof())
    }

    @Test
    fun serverTimeSync_anchorsClockEvenIfActivatedWithPastDeviceDate() {
        val realServerNow = fakeWallMs
        // Device clock is mistakenly set 2 days in the past during activation
        fakeWallMs = realServerNow - 2L * LicenseSecurityVault.MS_PER_DAY
        val sealed = vault.sealActivation(
            normalizedKey = "MAMO-SRVR-1111-2222",
            licenseType = "TRIAL",
            durationDays = 7,
            serverNowMillis = realServerNow
        )
        assertTrue(sealed.clockRollbackDetected)
        assertEquals(realServerNow, sealed.maxSeenWallMs)
        assertEquals(7, LicenseSecurityVault.daysUntilExpiry(sealed, sealed.maxSeenWallMs))
    }

    @Test
    fun warningRibbon_displaysFrozenSixDayRollbackAlertAnd48dpDismissButton() {
        val now = fakeWallMs
        val sealed = vault.sealActivation("MAMO-RIBN-1111-2222", "TRIAL", 7, serverNowMillis = now)
        fakeWallMs = now + LicenseSecurityVault.MS_PER_DAY + 60_000L
        fakeElapsedMs += LicenseSecurityVault.MS_PER_DAY + 60_000L
        val dayOne = vault.verifyLocalProof()!!
        // Roll back 1 day
        val rolledWall = fakeWallMs - LicenseSecurityVault.MS_PER_DAY
        var dismissed = false

        composeRule.setContent {
            MamoAccountingTheme {
                LicenseExpiryWarningRibbon(
                    licenseStatus = LicenseStatus.Verified(dayOne),
                    dismissed = dismissed,
                    onDismiss = { dismissed = true },
                    nowWallMsOverride = rolledWall,
                    elapsedMsOverride = fakeElapsedMs,
                    bootCountOverride = fakeBootCount
                )
            }
        }

        composeRule.onNodeWithTag("license_expiry_warning_banner").assertIsDisplayed()
        composeRule.onNodeWithText("تم اكتشاف إرجاع تاريخ الجهاز", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("6 أيام", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("license_expiry_warning_dismiss_btn")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(dismissed)
        assertNotNull(sealed)
    }

    @Test
    fun cloudLicenseRecord_freezesDaysRemainingAndExpiryUsingMonotonicReferenceAndLastSeen() {
        val now = System.currentTimeMillis()
        // Activated 1 day + 1 hour ago for 7 days -> 6 days left
        val activated = now - LicenseSecurityVault.MS_PER_DAY - 3_600_000L
        val record = CloudLicenseRecord(
            key = "MAMO-ADMN-1111-2222",
            used = true,
            licenseType = LicenseTypeOption.TRIAL,
            durationDays = 7,
            activatedAtMillis = activated,
            lastSeenAtMillis = now,
            referenceNowMillis = now + 10_000L,
            clockRollbackDetected = true
        )
        assertEquals(6, record.daysRemaining)
        assertFalse(record.isExpiredNow)
        assertTrue(record.effectiveClockRollback)

        // Even if system clock were 3 days earlier (simulated via referenceNowMillis in the future)
        val futureRef = activated + 3L * LicenseSecurityVault.MS_PER_DAY + 60_000L
        val rolledBackRecord = record.copy(referenceNowMillis = futureRef, clockRollbackDetected = false)
        assertEquals(4, rolledBackRecord.daysRemaining)
        assertTrue(rolledBackRecord.effectiveClockRollback)

        // Expired according to lastSeenAtMillis / referenceNowMillis stays expired!
        val expiredRecord = record.copy(
            referenceNowMillis = activated + 8L * LicenseSecurityVault.MS_PER_DAY
        )
        assertEquals(0, expiredRecord.daysRemaining)
        assertTrue(expiredRecord.isExpiredNow)
    }

    @Test
    fun globalClock_persistsHighWaterMarkAcrossProofRevocationAndAdminEvaluation() {
        val start = fakeWallMs
        vault.sealActivation("MAMO-GLBL-1111-2222", "TRIAL", 7, serverNowMillis = start)
        // Advance 2 days -> global clock records day 2
        val day2 = start + 2L * LicenseSecurityVault.MS_PER_DAY + 60_000L
        fakeWallMs = day2
        fakeElapsedMs += 2L * LicenseSecurityVault.MS_PER_DAY + 60_000L
        val evalDay2 = vault.evaluateAndAdvanceGlobalClock()
        assertEquals(day2, evalDay2.effectiveNowMs)
        assertFalse(evalDay2.rollbackDetected)

        // Revoke local proof & roll device clock back 1 day
        vault.revokeLocalProof()
        fakeWallMs = day2 - LicenseSecurityVault.MS_PER_DAY
        val evalAfterRollback = vault.evaluateAndAdvanceGlobalClock()
        assertEquals(day2, evalAfterRollback.effectiveNowMs)
        assertTrue(evalAfterRollback.rollbackDetected)

        // Re-sealing a proof while clock is rolled back immediately flags rollback and keeps high-water mark
        val resealed = vault.sealActivation("MAMO-GLBL-3333-4444", "TRIAL", 7, serverNowMillis = fakeWallMs)
        assertTrue(resealed.clockRollbackDetected)
        assertEquals(day2, resealed.maxSeenWallMs)
    }

    @Test
    fun warningRibbon_staysVisibleOnRollbackEvenWhenDismissed() {
        val now = fakeWallMs
        vault.sealActivation("MAMO-KEEP-1111-2222", "TRIAL", 7, serverNowMillis = now)
        fakeWallMs = now + LicenseSecurityVault.MS_PER_DAY + 60_000L
        fakeElapsedMs += LicenseSecurityVault.MS_PER_DAY + 60_000L
        val dayOne = vault.verifyLocalProof()!!
        val rolledWall = fakeWallMs - LicenseSecurityVault.MS_PER_DAY

        composeRule.setContent {
            MamoAccountingTheme {
                LicenseExpiryWarningRibbon(
                    licenseStatus = LicenseStatus.Verified(dayOne),
                    dismissed = true,
                    onDismiss = {},
                    nowWallMsOverride = rolledWall,
                    elapsedMsOverride = fakeElapsedMs,
                    bootCountOverride = fakeBootCount
                )
            }
        }

        composeRule.onNodeWithTag("license_expiry_warning_banner").assertIsDisplayed()
        composeRule.onNodeWithText("تم اكتشاف إرجاع تاريخ الجهاز", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("6 أيام", substring = true).assertIsDisplayed()
    }

    @Test
    fun licenseMonitorCard_showsFrozenLabelWhenRollbackDetected() {
        val now = System.currentTimeMillis()
        val record = CloudLicenseRecord(
            key = "MAMO-CARD-1111-2222",
            used = true,
            licenseType = LicenseTypeOption.TRIAL,
            durationDays = 7,
            activatedAtMillis = now - LicenseSecurityVault.MS_PER_DAY - 60_000L,
            lastSeenAtMillis = now,
            referenceNowMillis = now,
            clockRollbackDetected = true
        )
        val fmt = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)

        composeRule.setContent {
            MamoAccountingTheme {
                LicenseMonitorCard(
                    record = record,
                    isCopied = false,
                    isDeleting = false,
                    isTogglingRevoke = false,
                    isTransferring = false,
                    isRenewing = false,
                    dateFormatter = fmt,
                    onCopy = {},
                    onShare = {},
                    onRequestRenew = {},
                    onRequestTransfer = {},
                    onRequestToggleRevoke = {},
                    onRequestDelete = {}
                )
            }
        }

        composeRule.onNodeWithText("مثبّت: 6 يوم", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("المتبقي المثبّت 6 يوم", substring = true).assertIsDisplayed()
    }
}
