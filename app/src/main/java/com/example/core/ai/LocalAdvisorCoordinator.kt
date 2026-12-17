package com.example.core.ai

import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.entity.AdvisorMessageEntity
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.TransactionRepository
import com.example.domain.engine.AdvisorInventoryAlertItem
import com.example.domain.engine.AdvisorInventorySnapshot
import com.example.domain.engine.ComprehensiveFinancialEngine
import com.example.domain.engine.DatabaseGroundingContext
import com.example.domain.engine.DatabaseRagGroundingEngine
import com.example.domain.engine.FinancialDatasetInput
import com.example.domain.engine.MamoLocalAdvisorEngine
import com.example.domain.model.ComprehensiveFinancialReport
import com.example.domain.model.DigitStyle
import com.example.domain.model.ReportPeriodMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalAdvisorCoordinator @Inject constructor(
    private val localLlmManager: LocalLlmManager,
    private val databaseRagGroundingEngine: DatabaseRagGroundingEngine,
    private val systemDao: SystemDao,
    private val inventoryDao: InventoryDao,
    private val inventoryRepository: InventoryRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: PreferencesRepository
) {
    val messages: Flow<List<AdvisorMessageEntity>> = systemDao.observeAdvisorMessages()
    val modelsState: StateFlow<List<ManagedLlmModelItem>> = localLlmManager.modelsState
    val runtimeState: StateFlow<LocalLlmRuntimeState> = localLlmManager.runtimeState
    val llmStatusMessage: StateFlow<String?> = localLlmManager.statusMessage

    private val _isProcessingQuestion = MutableStateFlow(false)
    val isProcessingQuestion: StateFlow<Boolean> = _isProcessingQuestion.asStateFlow()

    private val _activeGroundingBadge = MutableStateFlow<String?>(null)
    val activeGroundingBadge: StateFlow<String?> = _activeGroundingBadge.asStateFlow()

    suspend fun askQuestion(
        rawQuestion: String,
        reportOverride: ComprehensiveFinancialReport?,
        digitStyle: DigitStyle,
        canViewProfits: Boolean,
        canViewCostPrice: Boolean
    ): Result<AdvisorMessageEntity> {
        val question = rawQuestion.trim()
        if (question.isBlank()) {
            return Result.failure(IllegalArgumentException("السؤال فارغ"))
        }

        val now = System.currentTimeMillis()
        val userEntity = AdvisorMessageEntity(
            isUser = true,
            messageText = question,
            createdAt = now
        )
        withContext(Dispatchers.IO) {
            systemDao.insertAdvisorMessage(userEntity)
        }

        _isProcessingQuestion.value = true
        return try {
            val report = reportOverride ?: buildLiveMonthlyReportSnapshot()
            val grounding = databaseRagGroundingEngine.buildGroundingContext(
                question = question,
                report = report,
                digitStyle = digitStyle,
                canViewProfits = canViewProfits,
                canViewCostPrice = canViewCostPrice
            )
            _activeGroundingBadge.value = grounding.summaryBadge

            val recentHistory = withContext(Dispatchers.IO) {
                systemDao.getRecentAdvisorMessagesOnce(12)
            }

            var modelIdLabel = "sql-instant"
            var modelNameLabel = "المستشار التحليلي المدمج"
            var usedLocalLlm = false
            var replyText: String? = null
            val genStartMs = System.currentTimeMillis()

            val preferredSpec = localLlmManager.getPreferredDownloadedSpec()
            if (preferredSpec != null) {
                val llmResult = localLlmManager.generateGroundedReply(
                    question = question,
                    grounding = grounding,
                    recentHistory = recentHistory,
                    canViewProfits = canViewProfits,
                    canViewCostPrice = canViewCostPrice
                )
                llmResult.onSuccess { generated ->
                    replyText = generated
                    modelIdLabel = preferredSpec.id
                    modelNameLabel = preferredSpec.name
                    usedLocalLlm = true
                }.onFailure { err ->
                    // Fallback gracefully to the deterministic offline analyzer with a clear notice
                    val fallback = buildDeterministicFallback(
                        question = question,
                        report = report,
                        grounding = grounding,
                        digitStyle = digitStyle,
                        canViewProfits = canViewProfits,
                        canViewCostPrice = canViewCostPrice
                    )
                    replyText = "ملاحظة: تعذر تشغيل النموذج المحلي (${err.localizedMessage ?: "خطأ في الذاكرة"})، فتم الرد عبر المحرك التحليلي الفوري:\n\n$fallback"
                    modelIdLabel = "sql-instant-fallback"
                    modelNameLabel = "المحرك الفوري البديل"
                }
            }

            if (replyText == null) {
                replyText = buildDeterministicFallback(
                    question = question,
                    report = report,
                    grounding = grounding,
                    digitStyle = digitStyle,
                    canViewProfits = canViewProfits,
                    canViewCostPrice = canViewCostPrice
                )
            }

            val assistantEntity = AdvisorMessageEntity(
                isUser = false,
                messageText = replyText!!,
                modelId = modelIdLabel,
                modelName = modelNameLabel,
                groundingSummary = grounding.summaryBadge,
                isLocalLlm = usedLocalLlm,
                durationMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(0L),
                createdAt = System.currentTimeMillis()
            )
            withContext(Dispatchers.IO) {
                systemDao.insertAdvisorMessage(assistantEntity)
            }
            Result.success(assistantEntity)
        } finally {
            _isProcessingQuestion.value = false
            _activeGroundingBadge.value = null
        }
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        systemDao.clearAdvisorMessages()
    }

    fun stopGeneration() = localLlmManager.stopGeneration()

    fun downloadModel(modelId: String) = localLlmManager.downloadModel(modelId)

    fun cancelDownload(modelId: String) = localLlmManager.cancelDownload(modelId)

    suspend fun activateModel(modelId: String) = localLlmManager.activateModel(modelId)

    suspend fun unloadModel() = localLlmManager.unloadModel()

    suspend fun deleteModel(modelId: String) = localLlmManager.deleteModel(modelId)

    suspend fun setThreads(threads: Int) = localLlmManager.setThreads(threads)

    suspend fun importCustomGguf(uri: android.net.Uri, preferredName: String? = null) =
        localLlmManager.importCustomGguf(uri, preferredName)

    suspend fun updateAiConfig(config: LocalAiGenerationConfig): Result<Unit> = runCatching {
        preferencesRepository.updateLocalAiConfig(
            taskPresetId = config.taskPreset.id,
            customSystemPrompt = config.customSystemPrompt,
            maxTokens = config.maxTokens,
            contextSize = config.contextSize,
            batchSize = config.batchSize,
            temperature = config.temperature,
            topP = config.topP,
            topK = config.topK,
            minP = config.minP,
            repeatPenalty = config.repeatPenalty,
            threads = config.threads,
            groundingDepthId = config.groundingDepth.id
        )
        val runtime = localLlmManager.runtimeState.value
        val activeId = runtime.activeModelId
        if (!activeId.isNullOrBlank() && runtime.loadedContextSize > 0) {
            localLlmManager.ensureModelLoaded(activeId)
        }
    }

    suspend fun resetAiConfigDefaults() {
        preferencesRepository.resetLocalAiConfigToDefaults()
        val runtime = localLlmManager.runtimeState.value
        val activeId = runtime.activeModelId
        if (!activeId.isNullOrBlank() && runtime.loadedContextSize > 0) {
            localLlmManager.ensureModelLoaded(activeId)
        }
    }

    fun clearStatusMessage() = localLlmManager.clearStatusMessage()

    private suspend fun buildDeterministicFallback(
        question: String,
        report: ComprehensiveFinancialReport,
        grounding: DatabaseGroundingContext,
        digitStyle: DigitStyle,
        canViewProfits: Boolean,
        canViewCostPrice: Boolean
    ): String {
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L
        val snapshot = withContext(Dispatchers.IO) {
            val summary = inventoryRepository.getInventorySummaryStatsOnce(report.exchangeRateUsed, thirtyDaysAgo)
            val outTop = inventoryRepository.getOutOfStockPreviewOnce(5).map {
                AdvisorInventoryAlertItem(it.name, it.quantity, it.minAlertQuantity, it.retailUnit.ifBlank { "قطعة" })
            }
            val lowTop = inventoryRepository.getLowStockPreviewOnce(5).map {
                AdvisorInventoryAlertItem(it.name, it.quantity, it.minAlertQuantity, it.retailUnit.ifBlank { "قطعة" })
            }
            val stagTop = inventoryRepository.getStagnantPreviewOnce(thirtyDaysAgo, 5).map {
                AdvisorInventoryAlertItem(it.name, it.quantity, it.minAlertQuantity, it.retailUnit.ifBlank { "قطعة" })
            }
            AdvisorInventorySnapshot(
                totalProductsCount = summary.totalCount,
                outOfStockCount = summary.outOfStockCount,
                lowStockCount = summary.lowStockCount,
                stagnantCount = summary.stagnantCount,
                outOfStockTop = outTop,
                lowStockTop = lowTop,
                stagnantTop = stagTop
            )
        }
        val baseReply = withContext(Dispatchers.Default) {
            MamoLocalAdvisorEngine.answerQuestion(
                question = question,
                report = report,
                inventorySnapshot = snapshot,
                digitStyle = digitStyle,
                canViewProfits = canViewProfits,
                canViewCostPrice = canViewCostPrice
            )
        }
        val hasEntityMatches = grounding.matchedProductsCount > 0 ||
            grounding.matchedCustomersCount > 0 ||
            grounding.matchedSuppliersCount > 0 ||
            grounding.matchedInvoicesCount > 0
        return if (!hasEntityMatches) {
            baseReply
        } else {
            val extractedSections = extractRelevantMatchedSections(grounding.structuredPromptContext)
            if (extractedSections.isBlank()) baseReply else "$extractedSections\n\n$baseReply"
        }
    }

    private fun extractRelevantMatchedSections(promptContext: String): String {
        val targetHeaders = listOf(
            "=== أصناف مطابقة لبحثك في المخزون ===",
            "=== زبائن مطابقون لبحثك ===",
            "=== موردون مطابقون لبحثك ===",
            "=== فواتير مطابقة لبحثك ==="
        )
        val lines = promptContext.lines()
        val collected = mutableListOf<String>()
        var capture = false
        for (line in lines) {
            if (line.startsWith("===")) {
                capture = targetHeaders.any { line.startsWith(it) }
                if (capture) collected.add(line.replace("===", "").trim())
            } else if (capture && line.isNotBlank()) {
                collected.add(line)
            }
        }
        return collected.joinToString("\n")
    }

    private suspend fun buildLiveMonthlyReportSnapshot(): ComprehensiveFinancialReport = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val cal = Calendar.getInstance()
        val window = ComprehensiveFinancialEngine.resolvePeriodWindow(
            mode = ReportPeriodMode.MONTHLY,
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH),
            customStartMillis = null,
            customEndMillis = null
        )
        val rate = inventoryRepository.getCurrentRateOrDefault()
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 86_400_000L
        val invSummary = inventoryDao.getInventorySummaryStatsOnce(rate, thirtyDaysAgo)
        val catVal = inventoryRepository.observeInventoryValueByCategory(rate).first().associate { it.categoryId to it.totalCostUsd }
        val sales = transactionRepository.salesInvoices.first()
        val salesItems = transactionRepository.allSalesItems.first()
        val purchases = transactionRepository.purchaseInvoices.first()
        val purchaseItems = transactionRepository.allPurchaseItems.first()
        val referencedIds = (salesItems.asSequence().filter { !it.isDeleted }.map { it.productId } +
            purchaseItems.asSequence().filter { !it.isDeleted }.map { it.productId }).distinct().toList()
        val referencedProducts = inventoryRepository.getProductsByIds(referencedIds)

        val input = FinancialDatasetInput(
            products = referencedProducts,
            categories = inventoryRepository.categories.first(),
            salesInvoices = sales,
            salesItems = salesItems,
            purchaseInvoices = purchases,
            purchaseItems = purchaseItems,
            returns = transactionRepository.returns.first(),
            payments = transactionRepository.payments.first(),
            debts = transactionRepository.debts.first(),
            expenses = transactionRepository.expenses.first(),
            withdrawals = transactionRepository.withdrawals.first(),
            capitalEntries = transactionRepository.capitalEntries.first(),
            cashClosings = transactionRepository.cashClosings.first(),
            otherAssets = transactionRepository.otherAssets.first(),
            rateHistory = inventoryRepository.rateHistory.first(),
            currentExchangeRate = rate,
            inventorySummaryOverride = invSummary,
            categoryValuationOverride = catVal
        )
        withContext(Dispatchers.Default) {
            ComprehensiveFinancialEngine.buildReport(
                dataset = input,
                window = window,
                formulaMode = prefs.profitFormulaMode
            )
        }
    }
}
