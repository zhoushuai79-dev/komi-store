package zed.rainxch.details.presentation.aisummary

import androidx.compose.runtime.Immutable

@Immutable
data class AiSummaryState(
    val isAvailable: Boolean = true,
    val isLoading: Boolean = false,
    val summary: String? = null,
    val errorMessage: String? = null,
)
