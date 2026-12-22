package com.example.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FirebaseAiAdvisorRepository
import com.example.domain.model.BusinessProfile
import com.example.domain.model.DashboardSummary
import com.example.domain.model.ProductItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AiAdvisorUiState(
    val isGenerating: Boolean = false,
    val promptText: String = "",
    val responseText: String = "",
    val errorMessage: String? = null,
    val attachedBitmap: Bitmap? = null,
    val lastQuestionAsked: String = ""
)

class AiAdvisorViewModel(
    private val aiRepository: FirebaseAiAdvisorRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiAdvisorUiState())
    val uiState: StateFlow<AiAdvisorUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun setPromptText(text: String) {
        _uiState.value = _uiState.value.copy(promptText = text)
    }

    fun attachBitmap(bitmap: Bitmap?) {
        _uiState.value = _uiState.value.copy(attachedBitmap = bitmap)
    }

    fun askAdvisor(
        business: BusinessProfile,
        summary: DashboardSummary,
        products: List<ProductItem>,
        questionOverride: String? = null
    ) {
        val question = (questionOverride ?: _uiState.value.promptText).trim()
        if (question.isBlank() && _uiState.value.attachedBitmap == null) {
            _uiState.value = _uiState.value.copy(errorMessage = "Please enter a business question or attach a shelf/invoice photo.")
            return
        }
        val effectiveQuestion = question.ifBlank { "Analyze the attached shop invoice or shelf photo alongside my observed business metrics." }
        val lowStock = products.filter { it.stockBaseUnits <= it.lowStockThreshold }
        val bitmap = _uiState.value.attachedBitmap

        activeJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isGenerating = true,
            responseText = "",
            errorMessage = null,
            lastQuestionAsked = effectiveQuestion
        )
        activeJob = viewModelScope.launch {
            try {
                aiRepository.streamBusinessAdvice(
                    business = business,
                    summary = summary,
                    lowStockProducts = lowStock,
                    userQuestion = effectiveQuestion,
                    attachedImage = bitmap
                ).collect { partial ->
                    _uiState.value = _uiState.value.copy(responseText = partial)
                }
                _uiState.value = _uiState.value.copy(isGenerating = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isGenerating = false,
                    errorMessage = e.localizedMessage ?: "AI Business Advisor is currently unavailable. Please verify connectivity and try again."
                )
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
