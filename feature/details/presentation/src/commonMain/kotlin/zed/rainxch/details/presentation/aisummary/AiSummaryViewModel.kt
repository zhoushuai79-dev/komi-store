package zed.rainxch.details.presentation.aisummary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import zed.rainxch.core.domain.repository.AiAssistRepository
import zed.rainxch.core.domain.repository.AiProjectSummaryRequest
import zed.rainxch.details.domain.repository.DetailsRepository
import zed.rainxch.githubstore.core.presentation.res.Res
import zed.rainxch.githubstore.core.presentation.res.ai_summary_failed

class AiSummaryViewModel(
    private val repositoryId: Long,
    private val owner: String,
    private val repo: String,
    private val sourceHost: String?,
    private val detailsRepository: DetailsRepository,
    private val aiAssistRepository: AiAssistRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AiSummaryState())
    val state = _state.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        job?.cancel()
        job =
            viewModelScope.launch {
                if (!aiAssistRepository.isSummaryEnabled().first()) {
                    _state.value = AiSummaryState(isAvailable = false)
                    return@launch
                }

                _state.update { it.copy(isAvailable = true, isLoading = true, errorMessage = null) }

                runCatching {
                    val resolved =
                        if (owner.isNotBlank() && repo.isNotBlank()) {
                            detailsRepository.getRepositoryByOwnerAndName(owner, repo, sourceHost)
                        } else {
                            detailsRepository.getRepositoryById(repositoryId)
                        }
                    val readme =
                        runCatching {
                            detailsRepository
                                .getReadme(
                                    owner = resolved.owner.login,
                                    repo = resolved.name,
                                    defaultBranch = resolved.defaultBranch,
                                    sourceHost = sourceHost,
                                )?.first
                        }.getOrNull()

                    aiAssistRepository.summarizeProject(
                        AiProjectSummaryRequest(
                            fullName = resolved.fullName,
                            description = resolved.description,
                            topics = resolved.topics.orEmpty(),
                            readmeMarkdown = readme,
                        ),
                    )
                }.onSuccess { summary ->
                    _state.update { it.copy(isLoading = false, summary = summary, errorMessage = null) }
                }.onFailure { _ ->
                    _state.update { it.copy(isLoading = false, errorMessage = getString(Res.string.ai_summary_failed)) }
                }
            }
    }
}
