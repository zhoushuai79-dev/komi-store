package zed.rainxch.core.presentation.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import zed.rainxch.core.domain.repository.AiAssistRepository

// Null until the app root provides the repository, so previews and tests keep the original text.
val LocalAiAssistRepository = staticCompositionLocalOf<AiAssistRepository?> { null }

@Composable
fun rememberChineseDescription(description: String?): String? {
    val assist = LocalAiAssistRepository.current ?: return description
    var shown by remember(description) { mutableStateOf(description) }

    LaunchedEffect(description, assist) {
        if (description.isNullOrBlank()) return@LaunchedEffect
        val translated = assist.translateToChinese(description)
        if (!translated.isNullOrBlank()) shown = translated
    }

    return shown
}
