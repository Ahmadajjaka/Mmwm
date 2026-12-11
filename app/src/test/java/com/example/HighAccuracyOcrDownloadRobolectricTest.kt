package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.core.ocr.HighAccuracyOcrModelManager
import com.example.core.ocr.HighAccuracyOcrState
import com.example.core.ocr.OcrScanTarget
import com.example.data.preferences.AppPreferences
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MamoAccountingTheme
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HighAccuracyOcrDownloadRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        HighAccuracyOcrModelManager.resetSharedForTest()
        HighAccuracyOcrModelManager.tessBestRootDir(context).deleteRecursively()
        HighAccuracyOcrModelManager.clearPreference(context)
    }

    @After
    fun tearDown() {
        HighAccuracyOcrModelManager.resetSharedForTest()
        HighAccuracyOcrModelManager.tessBestRootDir(context).deleteRecursively()
        HighAccuracyOcrModelManager.clearPreference(context)
    }

    @Test
    fun `downloads, activates, toggles, and deletes high accuracy traineddata models cleanly`() = runTest {
        val fakeBinaryAra = ByteArray(2048) { idx -> ((idx % 200) + 20).toByte() }
        val fakeBinaryEng = ByteArray(3072) { idx -> ((idx % 180) + 30).toByte() }

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val payload = if (url.endsWith("ara.traineddata")) fakeBinaryAra else fakeBinaryEng
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            })
            .build()

        val mgr = HighAccuracyOcrModelManager(
            context = context,
            httpClient = client,
            modelUrls = mapOf(
                "ara.traineddata" to "https://example.test/ara.traineddata",
                "eng.traineddata" to "https://example.test/eng.traineddata"
            ),
            minValidBytesPerModel = 1024L,
            requiredFreeSpaceBytes = 1024L
        )

        assertFalse(mgr.state.value.isDownloaded)
        assertFalse(mgr.state.value.isActive)

        mgr.runDownloadInternal()

        val ready = mgr.state.value
        assertTrue(ready.isDownloaded)
        assertTrue(ready.isEnabled)
        assertTrue(ready.isActive)
        assertEquals(5120L, ready.installedSizeBytes)
        assertTrue(HighAccuracyOcrModelManager.isHighAccuracyActive(context, minValidBytes = 1024L))

        val araFile = File(HighAccuracyOcrModelManager.tessBestDataDir(context), "ara.traineddata")
        val engFile = File(HighAccuracyOcrModelManager.tessBestDataDir(context), "eng.traineddata")
        assertTrue(araFile.exists())
        assertTrue(engFile.exists())

        // Toggle off -> falls back to standard mode while keeping files on disk
        mgr.setEnabled(false)
        assertTrue(mgr.state.value.isDownloaded)
        assertFalse(mgr.state.value.isActive)
        assertFalse(HighAccuracyOcrModelManager.isHighAccuracyActive(context, minValidBytes = 1024L))

        // Delete -> frees disk and resets state
        mgr.deleteDownloadedModels()
        assertFalse(mgr.state.value.isDownloaded)
        assertFalse(mgr.state.value.isEnabled)
        assertFalse(araFile.exists())
        assertFalse(engFile.exists())
    }

    @Test
    fun `rejects HTML error page payloads and cleans up partial files`() = runTest {
        val htmlPayload = "<!DOCTYPE html><html><body>Not Found</body></html>".repeat(40).toByteArray()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(htmlPayload.toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val mgr = HighAccuracyOcrModelManager(
            context = context,
            httpClient = client,
            modelUrls = mapOf(
                "ara.traineddata" to "https://example.test/ara.traineddata",
                "eng.traineddata" to "https://example.test/eng.traineddata"
            ),
            minValidBytesPerModel = 512L,
            requiredFreeSpaceBytes = 512L
        )

        mgr.runDownloadInternal()

        assertFalse(mgr.state.value.isDownloaded)
        assertFalse(mgr.state.value.isEnabled)
        assertNotNull(mgr.state.value.errorMessage)
        assertFalse(File(HighAccuracyOcrModelManager.tessBestDataDir(context), "ara.traineddata.part").exists())
    }

    @Test
    fun `SettingsScreen shows high accuracy OCR states and triggers callbacks`() {
        var downloadTriggered = false
        var cancelTriggered = false
        var toggledValue: Boolean? = null
        var deleteTriggered = false

        // 1. Not downloaded -> shows download button
        composeRule.setContent {
            MamoAccountingTheme {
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
                    onUpdateAdminPin = { _, _ -> },
                    highAccuracyOcrState = HighAccuracyOcrState(isDownloaded = false),
                    onDownloadHighAccuracyOcr = { downloadTriggered = true },
                    onCancelHighAccuracyOcrDownload = { cancelTriggered = true },
                    onToggleHighAccuracyOcr = { toggledValue = it },
                    onDeleteHighAccuracyOcr = { deleteTriggered = true }
                )
            }
        }

        composeRule.onNodeWithTag("settings_high_accuracy_ocr_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_ocr_download_btn").performScrollTo().performClick()
        assertTrue(downloadTriggered)
        assertFalse(cancelTriggered)
        assertEquals(null, toggledValue)
        assertFalse(deleteTriggered)
    }

    @Test
    fun `OfflineOcrScannerDialog displays inline high accuracy download banner`() {
        val fakeBitmap = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        composeRule.setContent {
            MamoAccountingTheme {
                OfflineOcrScannerDialog(
                    target = OcrScanTarget.PRODUCT,
                    onApplyResult = { _, _ -> },
                    onDismiss = {},
                    initialCapturedBitmap = fakeBitmap
                )
            }
        }

        composeRule.onNodeWithTag("ocr_dialog_model_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_dialog_download_best_btn").assertIsDisplayed()
        fakeBitmap.recycle()
    }
}
