package zed.rainxch.core.domain.repository

import kotlinx.coroutines.flow.Flow

data class AiProjectSummaryRequest(
    val fullName: String,
    val description: String?,
    val topics: List<String>,
    val readmeMarkdown: String?,
)

class AiAssistNotConfiguredException : RuntimeException("AI assistant is not configured")

interface AiAssistRepository {
    // Both flows are false until an API key is stored, so callers can stay on the original text.
    fun isChineseEnabled(): Flow<Boolean>

    fun isSummaryEnabled(): Flow<Boolean>

    // Returns null when the feature is off, the text is already Chinese, or the call failed.
    suspend fun translateToChinese(text: String): String?

    suspend fun summarizeProject(request: AiProjectSummaryRequest): String
}
