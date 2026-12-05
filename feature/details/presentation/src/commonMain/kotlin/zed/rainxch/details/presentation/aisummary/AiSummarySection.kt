package zed.rainxch.details.presentation.aisummary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import zed.rainxch.core.presentation.components.buttons.KomiButton
import zed.rainxch.core.presentation.components.buttons.KomiButtonSize
import zed.rainxch.core.presentation.components.buttons.KomiButtonVariant
import zed.rainxch.core.presentation.components.progress.KomiCircularProgress
import zed.rainxch.core.presentation.components.surfaces.KomiSurface
import zed.rainxch.core.presentation.components.surfaces.KomiSurfacePaper
import zed.rainxch.core.presentation.components.text.KomiText
import zed.rainxch.core.presentation.components.text.KomiTextRole
import zed.rainxch.core.presentation.locals.LocalPersonality
import zed.rainxch.core.presentation.spacing.Spacing
import zed.rainxch.githubstore.core.presentation.res.Res
import zed.rainxch.githubstore.core.presentation.res.ai_summary_loading
import zed.rainxch.githubstore.core.presentation.res.ai_summary_title
import zed.rainxch.githubstore.core.presentation.res.retry

@Composable
fun AiSummarySection(
    repositoryId: Long,
    owner: String,
    repo: String,
    sourceHost: String?,
    modifier: Modifier = Modifier,
    viewModel: AiSummaryViewModel =
        koinViewModel(key = "aiSummary|$repositoryId|$owner/$repo|${sourceHost.orEmpty()}") {
            parametersOf(repositoryId, owner, repo, sourceHost)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val currentRepoKey = "$repositoryId|$owner/$repo|${sourceHost.orEmpty()}"
    LaunchedEffect(currentRepoKey) {
        viewModel.show(repositoryId, owner, repo, sourceHost)
    }
    if (!state.isAvailable) return

    val colors = LocalPersonality.current.colors

    KomiSurface(
        modifier = modifier.fillMaxWidth(),
        paper = KomiSurfacePaper.Tinted,
        contentPadding = PaddingValues(Spacing.lg),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            KomiText(
                text = stringResource(Res.string.ai_summary_title),
                role = KomiTextRole.SectionTitle,
                color = colors.onBackground,
            )

            when {
                state.isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        KomiCircularProgress(modifier = Modifier.size(18.dp))
                        KomiText(
                            text = stringResource(Res.string.ai_summary_loading),
                            role = KomiTextRole.Caption,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                state.summary != null -> {
                    KomiText(
                        text = state.summary.orEmpty(),
                        role = KomiTextRole.Body,
                        color = colors.onSurface,
                    )
                }

                state.errorMessage != null -> {
                    KomiText(
                        text = state.errorMessage.orEmpty(),
                        role = KomiTextRole.Body,
                        color = colors.error,
                    )
                    KomiButton(
                        onClick = viewModel::retry,
                        label = stringResource(Res.string.retry),
                        variant = KomiButtonVariant.Text,
                        size = KomiButtonSize.Sm,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}
