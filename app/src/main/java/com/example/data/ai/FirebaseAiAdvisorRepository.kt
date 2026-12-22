package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.BusinessProfile
import com.example.domain.model.DashboardSummary
import com.example.domain.model.ProductItem
import com.example.domain.util.MoneyUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AiBusinessAdvisor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class FirebaseAiAdvisorRepository {

    private fun buildSystemPrompt(): Content = content {
        text(
            """
            You are Karobar AI Advisor, a senior Pakistani retail & wholesale business analyst.
            STRICT RULES:
            1. Never fabricate financial figures, inventory quantities, or past sales. Only quote numbers explicitly present in the provided OBSERVED BUSINESS METRICS.
            2. Clearly separate "Observed Metrics" from "AI Recommendations".
            3. Never reveal private customer names or phone numbers; refer only to aggregated totals.
            4. Give concise, actionable advice tailored to Pakistani kiryana, retail, and wholesale mandi operations (PKR currency).
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemPrompt()
        )

    private val primaryModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    fun streamBusinessAdvice(
        business: BusinessProfile,
        summary: DashboardSummary,
        lowStockProducts: List<ProductItem>,
        userQuestion: String,
        attachedImage: Bitmap? = null
    ): Flow<String> = flow {
        val contextSummary = buildString {
            appendLine("=== OBSERVED BUSINESS METRICS (${business.name}, ${business.businessType.name}, ${business.city}) ===")
            appendLine("- Today Sales Count: ${summary.todaySalesCount}")
            appendLine("- Today Revenue: ${MoneyUtils.formatPkr(summary.todayRevenuePaisa)}")
            appendLine("- Today Cash: ${MoneyUtils.formatPkr(summary.todayCashPaisa)} | Digital: ${MoneyUtils.formatPkr(summary.todayDigitalPaisa)} | Credit Issued: ${MoneyUtils.formatPkr(summary.todayCreditPaisa)}")
            appendLine("- Today Purchases: ${MoneyUtils.formatPkr(summary.todayPurchasesPaisa)}")
            appendLine("- Today Gross Profit: ${MoneyUtils.formatPkr(summary.todayGrossProfitPaisa)} | Est Net Profit: ${MoneyUtils.formatPkr(summary.todayNetProfitPaisa)}")
            appendLine("- Total Customer Receivable (Udhaar): ${MoneyUtils.formatPkr(summary.totalReceivablePaisa)}")
            appendLine("- Total Supplier Payable: ${MoneyUtils.formatPkr(summary.totalPayablePaisa)}")
            appendLine("- Inventory Value (Cost): ${MoneyUtils.formatPkr(summary.inventoryCostValuePaisa)} | Retail Value: ${MoneyUtils.formatPkr(summary.inventoryRetailValuePaisa)}")
            appendLine("- Low Stock Alerts (${summary.lowStockCount}): ${lowStockProducts.take(8).joinToString { "${it.name} (${it.stockBaseUnits} ${it.baseUnit} left, threshold ${it.lowStockThreshold})" }.ifBlank { "None" }}")
            appendLine("- 7-Day Revenue Trend: ${summary.dailyTrendPaisa.joinToString { "${it.first}: ${MoneyUtils.formatPkr(it.second)}" }}")
            appendLine()
            appendLine("USER REQUEST: $userQuestion")
        }

        val promptContent = content {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(contextSummary)
        }

        val accumulated = StringBuilder()
        var usedFallback = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryModel.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI timed out; failing over to gemini-3.5-flash-lite", e)
            usedFallback = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary AI transient failure; failing over", e)
            usedFallback = true
        }

        if (usedFallback) {
            accumulated.clear()
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackModel.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("AI model returned an empty response.")
        }
    }
}
