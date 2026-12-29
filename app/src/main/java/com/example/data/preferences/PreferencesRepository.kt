package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.AutoBackupFrequency
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.ProfitFormulaMode
import com.example.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.mamoDataStore by preferencesDataStore(name = "mamo_preferences")

enum class WinterSnowEffectMode(val labelAr: String) {
    WINTER_AUTO("تلقائي في الشتاء"),
    ALWAYS_ON("مفعّل دائماً"),
    OFF("إيقاف");

    companion object {
        fun fromName(name: String?): WinterSnowEffectMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: WINTER_AUTO
    }
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val digitStyle: DigitStyle = DigitStyle.ENGLISH,
    val profitFormulaMode: ProfitFormulaMode = ProfitFormulaMode.MARKUP_ON_COST,
    val displayCurrency: CurrencyCode = CurrencyCode.USD,
    val storeName: String = "متجر خردوات المامو",
    val storeSubtitle: String = "إدارة أحمد نوار المامو",
    val storePhone: String = "",
    val storeAddress: String = "حلب - الميسر - مقابل شارع السلطان",
    val invoiceFooter: String = "نشكركم على ثقتكم بمتجر خردوات المامو",
    val printerType: PrinterConnectionType = PrinterConnectionType.BLUETOOTH,
    val printerAddress: String = "",
    val printerName: String = "",
    val printerPaperWidth: PaperWidthMm = PaperWidthMm.MM_80,
    val autoBackupEnabled: Boolean = true,
    val autoBackupHour: Int = 22,
    val autoBackupFrequency: AutoBackupFrequency = AutoBackupFrequency.DAILY,
    val autoBackupIntervalHours: Int = 24,
    val backupOnAppCloseEnabled: Boolean = true,
    val backupRetentionCount: Int = 7,
    val safBackupTreeUri: String = "",
    val safBackupFolderName: String = "",
    val sqlCipherEnabled: Boolean = false,
    // Optional Google Drive cloud backup — disabled by default for 100% offline SQLite-first mode
    val firebaseCloudEnabled: Boolean = false,
    val driveAccountEmail: String = "",
    val cloudBackupPassphrase: String = "",
    val lastCloudBackupAt: Long = 0L,
    val lastCloudError: String = "",
    val lastLocalBackupError: String = "",
    val lastUploadedBackupSha256: String = "",
    val pendingCloudBackup: Boolean = false,
    val legacyMigrationCompleted: Boolean = false,
    val lowStockNotificationsEnabled: Boolean = true,
    val debtReminderNotificationsEnabled: Boolean = true,
    val debtReminderDaysAhead: Int = 3,
    val activeLocalLlmModelId: String = "",
    val localLlmThreads: Int = 4,
    val aiTaskPresetId: String = "GENERAL_ADVISOR",
    val aiCustomSystemPrompt: String = "",
    val localLlmMaxTokens: Int = 512,
    val localLlmContextSize: Int = 3072,
    val localLlmBatchSize: Int = 256,
    val localLlmTemperature: Double = 0.30,
    val localLlmTopP: Double = 0.90,
    val localLlmTopK: Int = 40,
    val localLlmMinP: Double = 0.05,
    val localLlmRepeatPenalty: Double = 1.12,
    val localLlmGroundingDepthId: String = "BALANCED",
    val securityCaptureOnFailedPin: Boolean = true,
    val lowStockThreshold: Double = 5.0,
    val applyGlobalLowStockThreshold: Boolean = false,
    val usdCurrencySymbol: String = "$",
    val localCurrencySymbol: String = "ل.س",
    val compressLocalBackups: Boolean = true,
    val lastCompactionAt: Long = 0L,
    val lastCompactionSavedBytes: Long = 0L,
    val lastLocalBackupSignature: String = "",
    val lastUploadedContentSha256: String = "",
    val winterSnowEffectMode: WinterSnowEffectMode = WinterSnowEffectMode.WINTER_AUTO
)

@Singleton
class PreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DIGIT_STYLE = stringPreferencesKey("digit_style")
        val PROFIT_FORMULA = stringPreferencesKey("profit_formula")
        val DISPLAY_CURRENCY = stringPreferencesKey("display_currency")
        val STORE_NAME = stringPreferencesKey("store_name")
        val STORE_SUBTITLE = stringPreferencesKey("store_subtitle")
        val STORE_PHONE = stringPreferencesKey("store_phone")
        val STORE_ADDRESS = stringPreferencesKey("store_address")
        val INVOICE_FOOTER = stringPreferencesKey("invoice_footer")
        val PRINTER_TYPE = stringPreferencesKey("printer_type")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_PAPER_MM = intPreferencesKey("printer_paper_mm")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_HOUR = intPreferencesKey("auto_backup_hour")
        val AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
        val AUTO_BACKUP_INTERVAL_HOURS = intPreferencesKey("auto_backup_interval_hours")
        val BACKUP_ON_APP_CLOSE = booleanPreferencesKey("backup_on_app_close_enabled")
        val BACKUP_RETENTION = intPreferencesKey("backup_retention")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val SAF_FOLDER_NAME = stringPreferencesKey("saf_folder_name")
        val SQLCIPHER_ENABLED = booleanPreferencesKey("sqlcipher_enabled")
        val FIREBASE_CLOUD_ENABLED = booleanPreferencesKey("firebase_cloud_enabled")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val CLOUD_BACKUP_PASSPHRASE = stringPreferencesKey("cloud_backup_passphrase")
        val LAST_CLOUD_BACKUP_AT = longPreferencesKey("last_cloud_backup_at")
        val LAST_CLOUD_ERROR = stringPreferencesKey("last_cloud_error")
        val LAST_LOCAL_ERROR = stringPreferencesKey("last_local_backup_error")
        val LAST_UPLOADED_SHA256 = stringPreferencesKey("last_uploaded_backup_sha256")
        val PENDING_CLOUD_BACKUP = booleanPreferencesKey("pending_cloud_backup")
        val LEGACY_MIGRATION_COMPLETED = booleanPreferencesKey("legacy_migration_completed")
        val LOW_STOCK_ALERTS_ENABLED = booleanPreferencesKey("low_stock_alerts_enabled")
        val DEBT_REMINDER_ALERTS_ENABLED = booleanPreferencesKey("debt_reminder_alerts_enabled")
        val DEBT_REMINDER_DAYS_AHEAD = intPreferencesKey("debt_reminder_days_ahead")
        val ACTIVE_LOCAL_LLM_MODEL_ID = stringPreferencesKey("active_local_llm_model_id")
        val LOCAL_LLM_THREADS = intPreferencesKey("local_llm_threads")
        val AI_TASK_PRESET_ID = stringPreferencesKey("ai_task_preset_id")
        val AI_CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("ai_custom_system_prompt")
        val LOCAL_LLM_MAX_TOKENS = intPreferencesKey("local_llm_max_tokens")
        val LOCAL_LLM_CONTEXT_SIZE = intPreferencesKey("local_llm_context_size")
        val LOCAL_LLM_BATCH_SIZE = intPreferencesKey("local_llm_batch_size")
        val LOCAL_LLM_TEMPERATURE = doublePreferencesKey("local_llm_temperature")
        val LOCAL_LLM_TOP_P = doublePreferencesKey("local_llm_top_p")
        val LOCAL_LLM_TOP_K = intPreferencesKey("local_llm_top_k")
        val LOCAL_LLM_MIN_P = doublePreferencesKey("local_llm_min_p")
        val LOCAL_LLM_REPEAT_PENALTY = doublePreferencesKey("local_llm_repeat_penalty")
        val LOCAL_LLM_GROUNDING_DEPTH_ID = stringPreferencesKey("local_llm_grounding_depth_id")
        val SECURITY_CAPTURE_ON_FAILED_PIN = booleanPreferencesKey("security_capture_on_failed_pin")
        val LOW_STOCK_THRESHOLD = doublePreferencesKey("low_stock_threshold")
        val APPLY_GLOBAL_LOW_STOCK_THRESHOLD = booleanPreferencesKey("apply_global_low_stock_threshold")
        val USD_CURRENCY_SYMBOL = stringPreferencesKey("usd_currency_symbol")
        val LOCAL_CURRENCY_SYMBOL = stringPreferencesKey("local_currency_symbol")
        val COMPRESS_LOCAL_BACKUPS = booleanPreferencesKey("compress_local_backups")
        val LAST_COMPACTION_AT = longPreferencesKey("last_compaction_at")
        val LAST_COMPACTION_SAVED_BYTES = longPreferencesKey("last_compaction_saved_bytes")
        val LAST_LOCAL_BACKUP_SIGNATURE = stringPreferencesKey("last_local_backup_signature")
        val LAST_UPLOADED_CONTENT_SHA256 = stringPreferencesKey("last_uploaded_content_sha256")
        val WINTER_SNOW_EFFECT_MODE = stringPreferencesKey("winter_snow_effect_mode")
    }

    val preferences: Flow<AppPreferences> = context.mamoDataStore.data.map { prefs ->
        val freq = AutoBackupFrequency.fromName(prefs[Keys.AUTO_BACKUP_FREQUENCY])
        val interval = (prefs[Keys.AUTO_BACKUP_INTERVAL_HOURS] ?: freq.defaultHours).coerceAtLeast(1)
        val usdSym = (prefs[Keys.USD_CURRENCY_SYMBOL] ?: "$").trim().ifBlank { "$" }
        val localSym = (prefs[Keys.LOCAL_CURRENCY_SYMBOL] ?: "ل.س").trim().ifBlank { "ل.س" }
        NumberFormatter.setDisplaySymbols(usdSym, localSym)
        AppPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name)
            }.getOrDefault(ThemeMode.LIGHT),
            digitStyle = runCatching {
                DigitStyle.valueOf(prefs[Keys.DIGIT_STYLE] ?: DigitStyle.ENGLISH.name)
            }.getOrDefault(DigitStyle.ENGLISH),
            profitFormulaMode = runCatching {
                ProfitFormulaMode.valueOf(prefs[Keys.PROFIT_FORMULA] ?: ProfitFormulaMode.MARKUP_ON_COST.name)
            }.getOrDefault(ProfitFormulaMode.MARKUP_ON_COST),
            displayCurrency = CurrencyCode.fromCode(prefs[Keys.DISPLAY_CURRENCY] ?: "USD"),
            storeName = prefs[Keys.STORE_NAME] ?: "متجر خردوات المامو",
            storeSubtitle = prefs[Keys.STORE_SUBTITLE] ?: "إدارة أحمد نوار المامو",
            storePhone = prefs[Keys.STORE_PHONE] ?: "",
            storeAddress = prefs[Keys.STORE_ADDRESS] ?: "حلب - الميسر - مقابل شارع السلطان",
            invoiceFooter = prefs[Keys.INVOICE_FOOTER] ?: "نشكركم على ثقتكم بمتجر خردوات المامو",
            printerType = runCatching {
                PrinterConnectionType.valueOf(prefs[Keys.PRINTER_TYPE] ?: PrinterConnectionType.BLUETOOTH.name)
            }.getOrDefault(PrinterConnectionType.BLUETOOTH),
            printerAddress = prefs[Keys.PRINTER_ADDRESS] ?: "",
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            printerPaperWidth = if ((prefs[Keys.PRINTER_PAPER_MM] ?: 80) == 58) PaperWidthMm.MM_58 else PaperWidthMm.MM_80,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            autoBackupHour = prefs[Keys.AUTO_BACKUP_HOUR] ?: 22,
            autoBackupFrequency = freq,
            autoBackupIntervalHours = interval,
            backupOnAppCloseEnabled = prefs[Keys.BACKUP_ON_APP_CLOSE] ?: true,
            backupRetentionCount = prefs[Keys.BACKUP_RETENTION] ?: 7,
            safBackupTreeUri = prefs[Keys.SAF_TREE_URI] ?: "",
            safBackupFolderName = prefs[Keys.SAF_FOLDER_NAME] ?: "",
            sqlCipherEnabled = prefs[Keys.SQLCIPHER_ENABLED] ?: false,
            firebaseCloudEnabled = prefs[Keys.FIREBASE_CLOUD_ENABLED] ?: false,
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL] ?: "",
            cloudBackupPassphrase = prefs[Keys.CLOUD_BACKUP_PASSPHRASE] ?: "",
            lastCloudBackupAt = prefs[Keys.LAST_CLOUD_BACKUP_AT] ?: 0L,
            lastCloudError = prefs[Keys.LAST_CLOUD_ERROR] ?: "",
            lastLocalBackupError = prefs[Keys.LAST_LOCAL_ERROR] ?: "",
            lastUploadedBackupSha256 = prefs[Keys.LAST_UPLOADED_SHA256] ?: "",
            pendingCloudBackup = prefs[Keys.PENDING_CLOUD_BACKUP] ?: false,
            legacyMigrationCompleted = prefs[Keys.LEGACY_MIGRATION_COMPLETED] ?: false,
            lowStockNotificationsEnabled = prefs[Keys.LOW_STOCK_ALERTS_ENABLED] ?: true,
            debtReminderNotificationsEnabled = prefs[Keys.DEBT_REMINDER_ALERTS_ENABLED] ?: true,
            debtReminderDaysAhead = (prefs[Keys.DEBT_REMINDER_DAYS_AHEAD] ?: 3).coerceIn(1, 30),
            activeLocalLlmModelId = prefs[Keys.ACTIVE_LOCAL_LLM_MODEL_ID] ?: "",
            localLlmThreads = (prefs[Keys.LOCAL_LLM_THREADS] ?: 4).coerceIn(1, 8),
            aiTaskPresetId = prefs[Keys.AI_TASK_PRESET_ID] ?: "GENERAL_ADVISOR",
            aiCustomSystemPrompt = prefs[Keys.AI_CUSTOM_SYSTEM_PROMPT] ?: "",
            localLlmMaxTokens = (prefs[Keys.LOCAL_LLM_MAX_TOKENS] ?: 512).coerceIn(128, 2048),
            localLlmContextSize = (prefs[Keys.LOCAL_LLM_CONTEXT_SIZE] ?: 3072).coerceIn(1024, 8192),
            localLlmBatchSize = (prefs[Keys.LOCAL_LLM_BATCH_SIZE] ?: 256).coerceIn(64, 512),
            localLlmTemperature = (prefs[Keys.LOCAL_LLM_TEMPERATURE] ?: 0.30).coerceIn(0.0, 1.5),
            localLlmTopP = (prefs[Keys.LOCAL_LLM_TOP_P] ?: 0.90).coerceIn(0.1, 1.0),
            localLlmTopK = (prefs[Keys.LOCAL_LLM_TOP_K] ?: 40).coerceIn(1, 100),
            localLlmMinP = (prefs[Keys.LOCAL_LLM_MIN_P] ?: 0.05).coerceIn(0.0, 0.5),
            localLlmRepeatPenalty = (prefs[Keys.LOCAL_LLM_REPEAT_PENALTY] ?: 1.12).coerceIn(1.0, 1.5),
            localLlmGroundingDepthId = prefs[Keys.LOCAL_LLM_GROUNDING_DEPTH_ID] ?: "BALANCED",
            securityCaptureOnFailedPin = prefs[Keys.SECURITY_CAPTURE_ON_FAILED_PIN] ?: true,
            lowStockThreshold = (prefs[Keys.LOW_STOCK_THRESHOLD] ?: 5.0).coerceAtLeast(0.0),
            applyGlobalLowStockThreshold = prefs[Keys.APPLY_GLOBAL_LOW_STOCK_THRESHOLD] ?: false,
            usdCurrencySymbol = usdSym,
            localCurrencySymbol = localSym,
            compressLocalBackups = prefs[Keys.COMPRESS_LOCAL_BACKUPS] ?: true,
            lastCompactionAt = prefs[Keys.LAST_COMPACTION_AT] ?: 0L,
            lastCompactionSavedBytes = prefs[Keys.LAST_COMPACTION_SAVED_BYTES] ?: 0L,
            lastLocalBackupSignature = prefs[Keys.LAST_LOCAL_BACKUP_SIGNATURE] ?: "",
            lastUploadedContentSha256 = prefs[Keys.LAST_UPLOADED_CONTENT_SHA256] ?: "",
            winterSnowEffectMode = WinterSnowEffectMode.fromName(prefs[Keys.WINTER_SNOW_EFFECT_MODE])
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.mamoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setWinterSnowEffectMode(mode: WinterSnowEffectMode) {
        context.mamoDataStore.edit { it[Keys.WINTER_SNOW_EFFECT_MODE] = mode.name }
    }

    suspend fun setDigitStyle(style: DigitStyle) {
        context.mamoDataStore.edit { it[Keys.DIGIT_STYLE] = style.name }
    }

    suspend fun setProfitFormulaMode(mode: ProfitFormulaMode) {
        context.mamoDataStore.edit { it[Keys.PROFIT_FORMULA] = mode.name }
    }

    suspend fun setDisplayCurrency(currency: CurrencyCode) {
        context.mamoDataStore.edit { it[Keys.DISPLAY_CURRENCY] = currency.code }
    }

    suspend fun updateStoreProfile(name: String, subtitle: String, phone: String, address: String, footer: String) {
        context.mamoDataStore.edit {
            it[Keys.STORE_NAME] = name.ifBlank { "متجر خردوات المامو" }
            it[Keys.STORE_SUBTITLE] = subtitle.ifBlank { "بإدارة أحمد نوار المامو" }
            it[Keys.STORE_PHONE] = phone
            it[Keys.STORE_ADDRESS] = address
            it[Keys.INVOICE_FOOTER] = footer
        }
    }

    suspend fun updatePrinterConfig(
        type: PrinterConnectionType,
        address: String,
        name: String,
        paperWidth: PaperWidthMm
    ) {
        context.mamoDataStore.edit {
            it[Keys.PRINTER_TYPE] = type.name
            it[Keys.PRINTER_ADDRESS] = address
            it[Keys.PRINTER_NAME] = name
            it[Keys.PRINTER_PAPER_MM] = paperWidth.mm
        }
    }

    suspend fun updateBackupSettings(
        autoEnabled: Boolean,
        hour: Int,
        retention: Int,
        frequency: AutoBackupFrequency = AutoBackupFrequency.DAILY,
        intervalHours: Int = frequency.defaultHours,
        backupOnAppClose: Boolean = true
    ) {
        context.mamoDataStore.edit {
            it[Keys.AUTO_BACKUP_ENABLED] = autoEnabled
            it[Keys.AUTO_BACKUP_HOUR] = hour.coerceIn(0, 23)
            it[Keys.BACKUP_RETENTION] = retention.coerceIn(3, 30)
            it[Keys.AUTO_BACKUP_FREQUENCY] = frequency.name
            it[Keys.AUTO_BACKUP_INTERVAL_HOURS] = intervalHours.coerceIn(1, 720)
            it[Keys.BACKUP_ON_APP_CLOSE] = backupOnAppClose
        }
    }

    suspend fun setSafBackupFolder(uriString: String, folderName: String = "") {
        context.mamoDataStore.edit {
            it[Keys.SAF_TREE_URI] = uriString
            it[Keys.SAF_FOLDER_NAME] = folderName
        }
    }

    suspend fun setSafBackupTreeUri(uriString: String) {
        setSafBackupFolder(uriString, "")
    }

    suspend fun setSqlCipherEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { it[Keys.SQLCIPHER_ENABLED] = enabled }
    }

    suspend fun setFirebaseCloudEnabled(enabled: Boolean) {
        context.mamoDataStore.edit {
            it[Keys.FIREBASE_CLOUD_ENABLED] = enabled
            if (!enabled) {
                it[Keys.PENDING_CLOUD_BACKUP] = false
            }
        }
    }

    suspend fun setDriveAccountEmail(email: String) {
        context.mamoDataStore.edit {
            it[Keys.DRIVE_ACCOUNT_EMAIL] = email.trim()
            it[Keys.LAST_CLOUD_ERROR] = ""
            it[Keys.LAST_UPLOADED_CONTENT_SHA256] = ""
        }
    }

    suspend fun setCloudBackupPassphrase(passphrase: String) {
        context.mamoDataStore.edit {
            it[Keys.CLOUD_BACKUP_PASSPHRASE] = passphrase.trim()
        }
    }

    suspend fun clearDriveLink(clearPassphrase: Boolean = false) {
        context.mamoDataStore.edit {
            it[Keys.DRIVE_ACCOUNT_EMAIL] = ""
            it[Keys.LAST_CLOUD_ERROR] = ""
            it[Keys.PENDING_CLOUD_BACKUP] = false
            it[Keys.LAST_UPLOADED_CONTENT_SHA256] = ""
            if (clearPassphrase) {
                it[Keys.CLOUD_BACKUP_PASSPHRASE] = ""
            }
        }
    }

    suspend fun recordCloudBackupSuccess(
        sha256: String,
        timestamp: Long = System.currentTimeMillis(),
        contentSha256: String? = null
    ) {
        context.mamoDataStore.edit {
            it[Keys.LAST_UPLOADED_SHA256] = sha256
            if (!contentSha256.isNullOrBlank()) {
                it[Keys.LAST_UPLOADED_CONTENT_SHA256] = contentSha256
            }
            it[Keys.LAST_CLOUD_BACKUP_AT] = timestamp
            it[Keys.LAST_CLOUD_ERROR] = ""
            it[Keys.PENDING_CLOUD_BACKUP] = false
        }
    }

    suspend fun recordLocalBackupSignature(signature: String) {
        context.mamoDataStore.edit {
            it[Keys.LAST_LOCAL_BACKUP_SIGNATURE] = signature
        }
    }

    suspend fun clearBackupDedupSignatures() {
        context.mamoDataStore.edit {
            it[Keys.LAST_LOCAL_BACKUP_SIGNATURE] = ""
            it[Keys.LAST_UPLOADED_CONTENT_SHA256] = ""
            it[Keys.LAST_UPLOADED_SHA256] = ""
        }
    }

    suspend fun clearAllPreferences() {
        context.mamoDataStore.edit { it.clear() }
        NumberFormatter.setDisplaySymbols("$", "ل.س")
    }

    suspend fun recordCloudError(error: String) {
        context.mamoDataStore.edit { it[Keys.LAST_CLOUD_ERROR] = error }
    }

    suspend fun recordLocalBackupError(error: String) {
        context.mamoDataStore.edit { it[Keys.LAST_LOCAL_ERROR] = error }
    }

    suspend fun markCloudUploadCompleted(sha256: String) {
        recordCloudBackupSuccess(sha256)
    }

    suspend fun setPendingCloudBackup(pending: Boolean) {
        context.mamoDataStore.edit { it[Keys.PENDING_CLOUD_BACKUP] = pending }
    }

    suspend fun markLegacyMigrationCompleted() {
        context.mamoDataStore.edit { it[Keys.LEGACY_MIGRATION_COMPLETED] = true }
    }

    suspend fun setLowStockNotificationsEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { it[Keys.LOW_STOCK_ALERTS_ENABLED] = enabled }
    }

    suspend fun setDebtReminderNotificationsEnabled(enabled: Boolean) {
        context.mamoDataStore.edit { it[Keys.DEBT_REMINDER_ALERTS_ENABLED] = enabled }
    }

    suspend fun setDebtReminderDaysAhead(days: Int) {
        context.mamoDataStore.edit { it[Keys.DEBT_REMINDER_DAYS_AHEAD] = days.coerceIn(1, 30) }
    }

    suspend fun setActiveLocalLlmModelId(modelId: String) {
        context.mamoDataStore.edit { it[Keys.ACTIVE_LOCAL_LLM_MODEL_ID] = modelId }
    }

    suspend fun setLocalLlmThreads(threads: Int) {
        context.mamoDataStore.edit { it[Keys.LOCAL_LLM_THREADS] = threads.coerceIn(1, 8) }
    }

    suspend fun updateLocalAiConfig(
        taskPresetId: String,
        customSystemPrompt: String,
        maxTokens: Int,
        contextSize: Int,
        batchSize: Int,
        temperature: Double,
        topP: Double,
        topK: Int,
        minP: Double,
        repeatPenalty: Double,
        threads: Int,
        groundingDepthId: String
    ) {
        val clampedCtx = contextSize.coerceIn(1024, 8192)
        val clampedBatch = batchSize.coerceIn(64, clampedCtx.coerceAtMost(512))
        context.mamoDataStore.edit {
            it[Keys.AI_TASK_PRESET_ID] = taskPresetId
            it[Keys.AI_CUSTOM_SYSTEM_PROMPT] = customSystemPrompt.trim().take(2000)
            it[Keys.LOCAL_LLM_MAX_TOKENS] = maxTokens.coerceIn(128, 2048)
            it[Keys.LOCAL_LLM_CONTEXT_SIZE] = clampedCtx
            it[Keys.LOCAL_LLM_BATCH_SIZE] = clampedBatch
            it[Keys.LOCAL_LLM_TEMPERATURE] = temperature.coerceIn(0.0, 1.5)
            it[Keys.LOCAL_LLM_TOP_P] = topP.coerceIn(0.1, 1.0)
            it[Keys.LOCAL_LLM_TOP_K] = topK.coerceIn(1, 100)
            it[Keys.LOCAL_LLM_MIN_P] = minP.coerceIn(0.0, 0.5)
            it[Keys.LOCAL_LLM_REPEAT_PENALTY] = repeatPenalty.coerceIn(1.0, 1.5)
            it[Keys.LOCAL_LLM_THREADS] = threads.coerceIn(1, 8)
            it[Keys.LOCAL_LLM_GROUNDING_DEPTH_ID] = groundingDepthId
        }
    }

    suspend fun resetLocalAiConfigToDefaults() {
        updateLocalAiConfig(
            taskPresetId = "GENERAL_ADVISOR",
            customSystemPrompt = "",
            maxTokens = 512,
            contextSize = 3072,
            batchSize = 256,
            temperature = 0.30,
            topP = 0.90,
            topK = 40,
            minP = 0.05,
            repeatPenalty = 1.12,
            threads = 4,
            groundingDepthId = "BALANCED"
        )
    }

    suspend fun setSecurityCaptureOnFailedPin(enabled: Boolean) {
        context.mamoDataStore.edit { it[Keys.SECURITY_CAPTURE_ON_FAILED_PIN] = enabled }
    }

    suspend fun updateLowStockThreshold(threshold: Double, applyGlobally: Boolean) {
        context.mamoDataStore.edit {
            it[Keys.LOW_STOCK_THRESHOLD] = threshold.coerceAtLeast(0.0)
            it[Keys.APPLY_GLOBAL_LOW_STOCK_THRESHOLD] = applyGlobally
        }
    }

    suspend fun updateCurrencySymbols(usdSymbol: String, localSymbol: String) {
        val cleanUsd = usdSymbol.trim().ifBlank { "$" }
        val cleanLocal = localSymbol.trim().ifBlank { "ل.س" }
        NumberFormatter.setDisplaySymbols(cleanUsd, cleanLocal)
        context.mamoDataStore.edit {
            it[Keys.USD_CURRENCY_SYMBOL] = cleanUsd
            it[Keys.LOCAL_CURRENCY_SYMBOL] = cleanLocal
        }
    }

    suspend fun setCompressLocalBackups(enabled: Boolean) {
        context.mamoDataStore.edit { it[Keys.COMPRESS_LOCAL_BACKUPS] = enabled }
    }

    suspend fun recordStorageCompaction(savedBytes: Long, timestamp: Long = System.currentTimeMillis()) {
        context.mamoDataStore.edit {
            it[Keys.LAST_COMPACTION_AT] = timestamp
            it[Keys.LAST_COMPACTION_SAVED_BYTES] = savedBytes.coerceAtLeast(0L)
        }
    }
}
