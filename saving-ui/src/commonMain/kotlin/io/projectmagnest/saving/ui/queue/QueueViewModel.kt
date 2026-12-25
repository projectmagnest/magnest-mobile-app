package io.projectmagnest.saving.ui.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.queue.QueueContent
import io.projectmagnest.saving.domain.queue.QueueInteractor
import io.projectmagnest.saving.ui.sheet.problemOf
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadState

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class QueueViewModel(private val interactor: QueueInteractor) :
    BaseViewModel(),
    QueueViewModelContract {

    override val uiState: StateFlow<QueueUxState> = interactor.content
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, QueueUxState())

    override fun onRetryNow() = interactor.retryNow()

    override fun onRetry(id: String) {
        viewModelScope.launch { interactor.retry(id) }
    }

    override fun onSaveAnyway(id: String) {
        viewModelScope.launch { interactor.saveAnyway(id) }
    }

    override fun onDelete(id: String) {
        viewModelScope.launch { interactor.delete(id) }
    }
}

private fun QueueContent.toUxState(): QueueUxState {
    val (finished, open) = uploads.partition { it.state is UploadState.Finished }
    return QueueUxState(
        isLoading = false,
        open = open.map { it.toRow(rules) },
        finished = finished.sortedByDescending { (it.state as UploadState.Finished).at }.map { it.toRow(rules) },
    )
}

private fun QueuedUpload.toRow(rules: SaveRules?) = QueueRow(
    id = id,
    picture = picture?.toString(),
    collection = target.collectionName,
    state = when (val state = state) {
        is UploadState.Uploading -> QueueRowState.Uploading(state.percent)
        UploadState.Waiting -> QueueRowState.Waiting
        UploadState.WaitingForServer -> QueueRowState.WaitingForServer
        UploadState.WaitingForSignIn -> QueueRowState.WaitingForSignIn
        is UploadState.AlreadySaved -> QueueRowState.AlreadySaved(state.itemId)
        is UploadState.Failed -> QueueRowState.Failed(state.problem, rules.problemOf(image))
        is UploadState.Finished -> QueueRowState.Finished(state.at, state.itemId, missingCollection)
    },
)
