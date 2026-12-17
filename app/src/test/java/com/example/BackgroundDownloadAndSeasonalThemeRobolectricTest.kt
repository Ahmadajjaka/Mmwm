package com.example

import android.app.Application
import android.content.Context
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.LocalLlmCatalog
import com.example.core.ai.LocalLlmManager
import com.example.core.ai.ModelDownloadOutcome
import com.example.core.ai.ModelInstallState
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesRepository
import com.example.ui.components.SeasonalGreetingRibbon
import com.example.ui.screens.MamoGlassSplashScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EidEmeraldPrimary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.theme.RamadanGoldPrimary
import com.example.ui.theme.RamadanNavyBg
import com.example.ui.theme.SeasonalOccasion
import com.example.ui.theme.SeasonalThemeResolver
import com.example.ui.theme.SeasonalThemeSpec
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackgroundDownloadAndSeasonalThemeRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var llmManager: LocalLlmManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "llm_models").deleteRecursively()
        prefsRepo = PreferencesRepository(context)
        llmManager = LocalLlmManager(
            context = context,
            preferencesRepository = prefsRepo
        )
    }

    @After
    fun tearDown() {
        File(context.filesDir, "llm_models").deleteRecursively()
    }

    @Test
    fun `resumable download preserves partial file on network drop and resumes via HTTP 206 Range`() = runTest {
        val modelId = LocalLlmCatalog.MODEL_ID_LITE
        val spec = llmManager.findModelSpec(modelId)!!
        val fullPayload = ByteArray(2048) { idx -> ((idx * 7 + 13) and 0xFF).toByte() }.apply {
            this[0] = 'G'.code.toByte()
            this[1] = 'G'.code.toByte()
            this[2] = 'U'.code.toByte()
            this[3] = 'F'.code.toByte()
        }

        // Attempt 1: send first 512 bytes, then drop with IOException
        var sawRangeOnAttempt2 = false
        var attempt = 0
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                attempt++
                val req = chain.request()
                val rangeHeader = req.header("Range")
                if (attempt == 1) {
                    val partialChunk = fullPayload.copyOfRange(0, 512)
                    val failingBody = object : ResponseBody() {
                        override fun contentType() = "application/octet-stream".toMediaType()
                        override fun contentLength() = fullPayload.size.toLong()
                        override fun source(): BufferedSource {
                            val rawBuffer = Buffer().write(partialChunk)
                            val throwingSource = object : ForwardingSource(rawBuffer) {
                                override fun read(sink: Buffer, byteCount: Long): Long {
                                    val n = super.read(sink, byteCount)
                                    if (n == -1L) {
                                        throw IOException("Simulated network drop after 512 bytes")
                                    }
                                    return n
                                }
                            }
                            return throwingSource.buffer()
                        }
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(failingBody)
                        .build()
                } else {
                    assertEquals("bytes=512-", rangeHeader)
                    sawRangeOnAttempt2 = true
                    val remaining = fullPayload.copyOfRange(512, fullPayload.size)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Range", "bytes 512-${fullPayload.size - 1}/${fullPayload.size}")
                        .body(remaining.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
            })
            .build()

        // First attempt drops network -> RetryableFailure & .part preserved!
        val firstOutcome = llmManager.downloadModelResumable(
            modelId = modelId,
            downloadUrlOverride = "https://example.test/model.gguf",
            clientOverride = client
        )
        assertTrue(firstOutcome is ModelDownloadOutcome.RetryableFailure)
        val partFile = File(llmManager.getModelsDirectory(), "${spec.fileName}.part")
        assertTrue(".part file must remain on disk after network failure", partFile.exists())
        assertEquals(512L, partFile.length())

        // Second attempt resumes from 512 using HTTP Range 206 -> Success!
        val secondOutcome = llmManager.downloadModelResumable(
            modelId = modelId,
            downloadUrlOverride = "https://example.test/model.gguf",
            clientOverride = client
        )
        assertEquals(ModelDownloadOutcome.Success, secondOutcome)
        assertTrue(sawRangeOnAttempt2)
        assertFalse(".part file should be promoted/removed after completion", partFile.exists())

        val targetFile = File(llmManager.getModelsDirectory(), spec.fileName)
        assertTrue(targetFile.exists())
        assertEquals(fullPayload.size.toLong(), targetFile.length())
        assertArrayEquals(fullPayload, targetFile.readBytes())

        val state = llmManager.modelsState.first().first { it.spec.id == modelId }.installState
        assertTrue(state is ModelInstallState.Downloaded)
    }

    @Test
    fun `resumable download handles HTTP 200 full overwrite when server ignores Range and cancel deletes part file`() = runTest {
        val modelId = LocalLlmCatalog.MODEL_ID_LITE
        val spec = llmManager.findModelSpec(modelId)!!
        val partFile = File(llmManager.getModelsDirectory(), "${spec.fileName}.part")
        partFile.parentFile?.mkdirs()
        // Pre-seed valid GGUF prefix partial bytes
        partFile.writeBytes(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) + ByteArray(252))

        val freshPayload = ByteArray(1536) { 0x2A }.apply {
            this[0] = 'G'.code.toByte()
            this[1] = 'G'.code.toByte()
            this[2] = 'U'.code.toByte()
            this[3] = 'F'.code.toByte()
        }

        val client200 = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                // Server ignores Range and replies with 200 OK full body
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(freshPayload.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            })
            .build()

        val outcome = llmManager.downloadModelResumable(
            modelId = modelId,
            downloadUrlOverride = "https://example.test/model.gguf",
            clientOverride = client200
        )
        assertEquals(ModelDownloadOutcome.Success, outcome)
        val targetFile = File(llmManager.getModelsDirectory(), spec.fileName)
        assertEquals("HTTP 200 fallback must overwrite rather than append", freshPayload.size.toLong(), targetFile.length())

        // Verify delete/cancel cleans .part and WorkManager tag parser works
        llmManager.deleteModel(modelId)
        partFile.writeBytes(ByteArray(128))
        llmManager.cancelDownload(modelId)
        assertFalse(".part must be deleted on cancelDownload", partFile.exists())
        assertEquals(
            modelId,
            LocalLlmManager.extractModelIdFromTags(
                setOf(LocalLlmManager.TAG_LLM_DOWNLOAD, LocalLlmManager.downloadTagForModel(modelId))
            )
        )
        assertEquals(
            4096L,
            LocalLlmManager.parseContentRangeTotal("bytes 512-1023/4096", 512L, 512L, 9999L)
        )
    }

    @Test
    fun `SeasonalThemeResolver auto-activates Ramadan and Eid across multiple Hijri years and auto-reverts`() {
        val tz = TimeZone.getTimeZone("Asia/Damascus")

        listOf(1446, 1447, 1448, 1449, 1450).forEach { hijriYear ->
            // Day before Ramadan (29 Sha'ban) -> NONE
            val shaban29 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.SHABAN, 29, 12, tz)
            assertEquals("Year $hijriYear 29 Sha'ban should be NONE", SeasonalOccasion.NONE, SeasonalThemeResolver.resolveCurrent(shaban29, tz).occasion)

            // 1 Ramadan & 15 Ramadan -> RAMADAN
            val ramadan1 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.RAMADAN, 1, 12, tz)
            val ramadan1Spec = SeasonalThemeResolver.resolveCurrent(ramadan1, tz)
            assertEquals("Year $hijriYear 1 Ramadan", SeasonalOccasion.RAMADAN, ramadan1Spec.occasion)
            assertTrue(ramadan1Spec.greetingTextAr.contains("رمضان كريم"))

            val ramadan15 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.RAMADAN, 15, 12, tz)
            assertEquals(SeasonalOccasion.RAMADAN, SeasonalThemeResolver.resolveCurrent(ramadan15, tz).occasion)

            // 1 Shawwal -> EID_AL_FITR ("كل عام وأنتم بخير")
            val shawwal1 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.SHAWWAL, 1, 12, tz)
            val eidFitrSpec = SeasonalThemeResolver.resolveCurrent(shawwal1, tz)
            assertEquals("Year $hijriYear 1 Shawwal", SeasonalOccasion.EID_AL_FITR, eidFitrSpec.occasion)
            assertTrue(eidFitrSpec.greetingTextAr.contains("كل عام وأنتم بخير"))

            // 4 Shawwal -> still EID_AL_FITR
            val shawwal4 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.SHAWWAL, 4, 12, tz)
            assertEquals(SeasonalOccasion.EID_AL_FITR, SeasonalThemeResolver.resolveCurrent(shawwal4, tz).occasion)

            // 5 Shawwal -> auto-reverts to NONE!
            val shawwal5 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.SHAWWAL, 5, 12, tz)
            assertEquals("Year $hijriYear 5 Shawwal should revert", SeasonalOccasion.NONE, SeasonalThemeResolver.resolveCurrent(shawwal5, tz).occasion)

            // 9 Dhul-Hijjah -> NONE, 10..13 -> EID_AL_ADHA, 14 -> NONE
            val dhul9 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.DHU_AL_HIJJAH, 9, 12, tz)
            assertEquals(SeasonalOccasion.NONE, SeasonalThemeResolver.resolveCurrent(dhul9, tz).occasion)

            val dhul10 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.DHU_AL_HIJJAH, 10, 12, tz)
            val eidAdhaSpec = SeasonalThemeResolver.resolveCurrent(dhul10, tz)
            assertEquals(SeasonalOccasion.EID_AL_ADHA, eidAdhaSpec.occasion)
            assertTrue(eidAdhaSpec.greetingTextAr.contains("كل عام وأنتم بخير"))

            val dhul13 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.DHU_AL_HIJJAH, 13, 12, tz)
            assertEquals(SeasonalOccasion.EID_AL_ADHA, SeasonalThemeResolver.resolveCurrent(dhul13, tz).occasion)

            val dhul14 = SeasonalThemeResolver.findEpochForHijriDate(hijriYear, IslamicCalendar.DHU_AL_HIJJAH, 14, 12, tz)
            assertEquals("Year $hijriYear 14 Dhul-Hijjah should revert", SeasonalOccasion.NONE, SeasonalThemeResolver.resolveCurrent(dhul14, tz).occasion)
        }
    }

    @Test
    fun `Compose MamoAccountingTheme switches between Ramadan NavyGold, Eid FestiveGreen, and Normal and Settings has no seasonal toggles`() {
        var activeSpec by mutableStateOf(
            SeasonalThemeSpec(
                occasion = SeasonalOccasion.RAMADAN,
                badgeTextAr = "رمضان كريم",
                greetingTextAr = "رمضان كريم • تقبل الله طاعاتكم"
            )
        )
        var capturedPrimary = Color.Unspecified
        var capturedBg = Color.Unspecified

        composeRule.setContent {
            MamoAccountingTheme(
                themeMode = ThemeMode.LIGHT,
                seasonalThemeSpec = activeSpec
            ) {
                capturedPrimary = MaterialTheme.colorScheme.primary
                capturedBg = MaterialTheme.colorScheme.background
                SeasonalGreetingRibbon(seasonalSpec = activeSpec)
            }
        }

        // 1. Ramadan Night Navy + Gold active
        composeRule.waitForIdle()
        assertEquals(RamadanGoldPrimary, capturedPrimary)
        assertEquals(RamadanNavyBg, capturedBg)
        composeRule.onNodeWithTag("seasonal_header_banner").assertIsDisplayed()
        composeRule.onNodeWithText("رمضان كريم • تقبل الله طاعاتكم").assertIsDisplayed()

        // 2. Auto switch to Eid Festive Emerald + Gold
        activeSpec = SeasonalThemeSpec(
            occasion = SeasonalOccasion.EID_AL_FITR,
            badgeTextAr = "عيد فطر مبارك",
            greetingTextAr = "عيد فطر مبارك • كل عام وأنتم بخير"
        )
        composeRule.waitForIdle()
        assertEquals(EidEmeraldPrimary, capturedPrimary)
        composeRule.onNodeWithTag("seasonal_header_banner").assertIsDisplayed()
        composeRule.onNodeWithText("عيد فطر مبارك • كل عام وأنتم بخير").assertIsDisplayed()

        // 3. Auto revert when holiday ends
        activeSpec = SeasonalThemeSpec.None
        composeRule.waitForIdle()
        assertEquals(IndigoPrimary, capturedPrimary)
        composeRule.onNodeWithTag("seasonal_header_banner").assertDoesNotExist()
    }

    @Test
    fun `SettingsScreen contains zero manual seasonal theme toggles or preview controls`() {
        composeRule.setContent {
            MamoAccountingTheme(seasonalThemeSpec = SeasonalThemeSpec.None) {
                SettingsScreen(
                    prefs = AppPreferences(),
                    firebaseUser = null,
                    onBack = {},
                    onThemeChange = {},
                    onDigitStyleChange = {},
                    onProfitModeChange = {},
                    onSaveStoreProfile = { _, _, _, _, _ -> },
                    onSavePrinter = { _, _, _, _ -> },
                    onTestPrinter = {},
                    onLinkGoogle = {},
                    onUpdateAdminPin = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("رمضان", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("معاينة الثيم", substring = true).assertDoesNotExist()
    }

    @Test
    fun `MamoGlassSplashScreen runs full 9s MAMO HARDWARE choreography without skip button and settles into login card`() {
        // Verify synchronized SFX audio & bundled Inter + IBM Plex Sans Arabic fonts exist
        context.resources.openRawResource(R.raw.intro_sfx).use { stream ->
            val header = ByteArray(4)
            assertEquals(4, stream.read(header))
            assertEquals("RIFF", String(header, Charsets.US_ASCII))
        }
        assertTrue(context.resources.openRawResource(R.font.inter).use { it.read() != -1 })
        assertTrue(context.resources.openRawResource(R.font.ibm_plex_sans_arabic).use { it.read() != -1 })

        var finished = false
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MamoAccountingTheme(seasonalThemeSpec = SeasonalThemeSpec.None) {
                MamoGlassSplashScreen(onFinished = { finished = true })
            }
        }

        // At 1500ms (writing dot stage), no skip button and login card is not shown yet
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mamo_intro_root").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_skip_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("glass_login_pin_input").assertDoesNotExist()
        assertFalse(finished)

        // At 8700ms (final white paper reveal + Arabic tagline + 3-dot loader), tagline is visible
        composeRule.mainClock.advanceTimeBy(7200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("intro_store_title").assertIsDisplayed()
        assertFalse(finished)

        // Advance past 9750ms -> splash finished and connected blue & orange white login card settled
        composeRule.mainClock.advanceTimeBy(1250L)
        composeRule.waitForIdle()
        assertTrue("Intro should finish automatically after 9 seconds", finished)
        composeRule.onNodeWithTag("glass_login_pin_input").assertIsDisplayed()
        composeRule.onNodeWithTag("pin_submit_button").assertIsDisplayed()
        composeRule.onNodeWithTag("glass_login_locale_chip").assertIsDisplayed()
    }
}
