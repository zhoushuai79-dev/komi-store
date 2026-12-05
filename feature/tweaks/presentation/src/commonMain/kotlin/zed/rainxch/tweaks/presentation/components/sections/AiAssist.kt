package zed.rainxch.tweaks.presentation.components.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import zed.rainxch.core.presentation.components.buttons.KomiButton
import zed.rainxch.core.presentation.components.buttons.KomiButtonSize
import zed.rainxch.core.presentation.components.buttons.KomiButtonVariant
import zed.rainxch.core.presentation.components.inputs.KomiSwitch
import zed.rainxch.core.presentation.components.inputs.KomiTextField
import zed.rainxch.core.presentation.components.text.KomiText
import zed.rainxch.core.presentation.components.text.KomiTextRole
import zed.rainxch.core.presentation.locals.LocalPersonality
import zed.rainxch.githubstore.core.presentation.res.Res
import zed.rainxch.githubstore.core.presentation.res.ai_assist_api_key
import zed.rainxch.githubstore.core.presentation.res.ai_assist_base_url
import zed.rainxch.githubstore.core.presentation.res.ai_assist_chinese_subtitle
import zed.rainxch.githubstore.core.presentation.res.ai_assist_chinese_title
import zed.rainxch.githubstore.core.presentation.res.ai_assist_help
import zed.rainxch.githubstore.core.presentation.res.ai_assist_model
import zed.rainxch.githubstore.core.presentation.res.ai_assist_save
import zed.rainxch.githubstore.core.presentation.res.ai_assist_summary_subtitle
import zed.rainxch.githubstore.core.presentation.res.ai_assist_summary_title
import zed.rainxch.tweaks.presentation.TweaksAction
import zed.rainxch.tweaks.presentation.TweaksState
import zed.rainxch.tweaks.presentation.components.shell.SettingsGroup
import zed.rainxch.tweaks.presentation.components.shell.SettingsRow

@Composable
fun aiAssistSectionContent(
    state: TweaksState,
    onAction: (TweaksAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsGroup(modifier = modifier) {
        SettingsRow(
            title = stringResource(Res.string.ai_assist_chinese_title),
            subtitle = stringResource(Res.string.ai_assist_chinese_subtitle),
            trailing = {
                KomiSwitch(
                    checked = state.aiChineseEnabled,
                    onCheckedChange = { onAction(TweaksAction.OnAiChineseEnabledToggle(it)) },
                )
            },
        )

        SettingsRow(
            title = stringResource(Res.string.ai_assist_summary_title),
            subtitle = stringResource(Res.string.ai_assist_summary_subtitle),
            last = true,
            trailing = {
                KomiSwitch(
                    checked = state.aiSummaryEnabled,
                    onCheckedChange = { onAction(TweaksAction.OnAiSummaryEnabledToggle(it)) },
                )
            },
        )
    }

    Column(
        modifier = Modifier.padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KomiText(
            text = stringResource(Res.string.ai_assist_help),
            role = KomiTextRole.Body,
            color = LocalPersonality.current.colors.onSurfaceVariant,
        )
        KomiTextField(
            value = state.aiApiKey,
            onValueChange = { onAction(TweaksAction.OnAiApiKeyChanged(it)) },
            label = stringResource(Res.string.ai_assist_api_key),
            password = true,
            keyboardType = KeyboardType.Password,
            modifier = Modifier.fillMaxWidth(),
        )
        KomiTextField(
            value = state.aiBaseUrl,
            onValueChange = { onAction(TweaksAction.OnAiBaseUrlChanged(it)) },
            label = stringResource(Res.string.ai_assist_base_url),
            placeholder = "https://api.deepseek.com",
            keyboardType = KeyboardType.Uri,
            modifier = Modifier.fillMaxWidth(),
        )
        KomiTextField(
            value = state.aiModel,
            onValueChange = { onAction(TweaksAction.OnAiModelChanged(it)) },
            label = stringResource(Res.string.ai_assist_model),
            placeholder = "deepseek-chat",
            modifier = Modifier.fillMaxWidth(),
        )
        KomiButton(
            onClick = { onAction(TweaksAction.OnAiCredentialsSave) },
            label = stringResource(Res.string.ai_assist_save),
            variant = KomiButtonVariant.Tonal,
            size = KomiButtonSize.Sm,
            enabled = state.aiApiKey.isNotBlank(),
            modifier = Modifier.align(Alignment.End),
        )
    }
}
