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
    repositoryId: Long,
    owner: String,
    repo: String,
    sourceHost: String?,
    private val detailsRepository: DetailsRepository,
    private val aiAssistRepository: AiAssistRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AiSummaryState())
    val state = _state.asStateFlow()

    private var job: Job? = null

    private var currentKey: String = keyOf(repositoryId, owner, repo, sourceHost)
    private var targetId: Long = repositoryId
    private var targetOwner: String = owner
    private var targetRepo: String = repo
    private var targetHost: String? = sourceHost

    init {
        load()
    }

    /**
     * 同一份 ViewModel 复用到另一个仓库时调用：先清掉上一个仓库的解读，再重新拉取，
     * 避免“换项目后仍显示上一个项目的中文总结”。
     */
    fun show(
        repositoryId: Long,
        owner: String,
        repo: String,
        sourceHost: String?,
    ) {
        val nextKey = keyOf(repositoryId, owner, repo, sourceHost)
        if (nextKey == currentKey) return

        currentKey = nextKey
        targetId = repositoryId
        targetOwner = owner
        targetRepo = repo
        targetHost = sourceHost

        job?.cancel()
        job = null
        _state.value = AiSummaryState()
        load()
    }

    fun retry() {
        load()
    }

    private fun keyOf(
        repositoryId: Long,
        owner: String,
        repo: String,
        sourceHost: String?,
    ): String = "$repositoryId|$owner/$repo|${sourceHost.orEmpty()}"

    private fun load() {
        job?.cancel()
        job =
            viewModelScope.launch {
                if (!aiAssistRepository.isSummaryEnabled().first()) {
                    _state.value = AiSummaryState(isAvailable = false)
                    return@launch
                }

                val keyAtStart = currentKey

                _state.update {
                    it.copy(isAvailable = true, isLoading = true, summary = null, errorMessage = null)
                }

                runCatching {
                    val resolved =
                        if (targetOwner.isNotBlank() && targetRepo.isNotBlank()) {
                            detailsRepository.getRepositoryByOwnerAndName(targetOwner, targetRepo, targetHost)
                        } else {
                            detailsRepository.getRepositoryById(targetId)
                        }
                    val readme =
                        runCatching {
                            detailsRepository
                                .getReadme(
                                    owner = resolved.owner.login,
                                    repo = resolved.name,
                                    defaultBranch = resolved.defaultBranch,
                                    sourceHost = targetHost,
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
                    if (keyAtStart == currentKey) {
                        _state.update { it.copy(isLoading = false, summary = summary, errorMessage = null) }
                    }
                }.onFailure { _ ->
                    if (keyAtStart == currentKey) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                summary = null,
                                errorMessage = getString(Res.string.ai_summary_failed),
                            )
                        }
                    }
                }
            }
    }
}
