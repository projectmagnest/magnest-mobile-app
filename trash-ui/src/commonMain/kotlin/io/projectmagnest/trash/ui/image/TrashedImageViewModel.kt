package io.projectmagnest.trash.ui.image

import io.projectmagnest.libui.base.state.upd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.TrashedImageDetails
import io.projectmagnest.content.TrashedImageResult
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.trash.domain.TrashInteractor
import io.projectmagnest.trash.domain.daysLeft
import io.projectmagnest.trash.ui.api.TrashRoutes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One image in the trash: it can only be looked at, restored or deleted for good. */
@AssistedInject
class TrashedImageViewModel(@Assisted savedState: SavedStateHandle, private val interactor: TrashInteractor) :
    BaseViewModel(),
    TrashedImageViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(TrashedImageViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): TrashedImageViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): TrashedImageViewModel
    }

    private data class State(
        val details: TrashedImageDetails? = null,
        val failure: ListFailure? = null,
        val canEdit: Boolean = false,
        val isBusy: Boolean = false,
        val isAsking: Boolean = false,
        val isClosed: Boolean = false,
        val contactTimes: Int = 0,
    ) : ViewModelState

    private val id: String = requireNotNull(savedState[TrashRoutes.ARG_ID])
    private val mState = MutableStateFlow(State())
    private var loading: Job? = null

    override val uiState: StateFlow<TrashedImageUxState> = combine(mState, interactor.changes, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, interactor.changes.value))

    init {
        viewModelScope.launch { interactor.canEdit.collect { mState.upd { copy(canEdit = it) } } }
        viewModelScope.launch {
            interactor.contact.collect { contact ->
                val isNew = contact.times != mState.value.contactTimes || loading == null
                mState.upd { copy(contactTimes = contact.times) }
                if (isNew) load()
            }
        }
    }

    private fun load() {
        if (mState.value.isBusy || mState.value.isClosed) return
        loading?.cancel()
        loading = viewModelScope.launch {
            when (val result = interactor.image(id)) {
                is TrashedImageResult.Loaded -> mState.upd { copy(details = result.details, failure = null) }
                is TrashedImageResult.Failed -> mState.upd { copy(failure = result.failure) }
            }
        }
    }

    override fun onRetry() {
        interactor.findServer()
        mState.upd { copy(failure = null) }
        load()
    }

    override fun onRestore() = act { interactor.bringBackImages(listOf(id)) }

    override fun onDelete() {
        if (mState.value.canAct) mState.upd { copy(isAsking = true) }
    }

    override fun onDeleteDismissed() = mState.upd { copy(isAsking = false) }

    override fun onDeleteConfirmed() {
        mState.upd { copy(isAsking = false) }
        act { interactor.deleteImages(listOf(id)) }
    }

    private val State.canAct get() = canEdit && !isBusy && !isClosed && details != null

    private fun act(change: suspend () -> Set<String>) {
        if (!mState.value.canAct) return
        mState.upd { copy(isBusy = true) }
        viewModelScope.launch {
            val isDone = change().isNotEmpty()
            mState.upd { copy(isBusy = false, isClosed = isDone) }
        }
    }

    private fun toUxState(state: State, changes: ChangedContent) = TrashedImageUxState(
        body = body(state, changes),
        canEdit = state.canEdit,
        isBusy = state.isBusy,
        isAsking = state.isAsking,
        isClosed = state.isClosed,
        contactTimes = state.contactTimes,
    )

    private fun body(state: State, changes: ChangedContent): TrashedImageBody {
        val details = state.details
        // Until the screen has closed, it is this screen's own doing.
        val isGone = (id in changes.outOfTrash || state.failure == ListFailure.Gone) && !state.isBusy && !state.isClosed
        return when {
            isGone -> TrashedImageBody.Gone
            details != null -> TrashedImageBody.Content(
                title = details.trashed.image.title,
                smallUrl = interactor.smallPreviewUrl(id),
                mediumUrl = interactor.mediumPreviewUrl(id),
                width = details.trashed.image.width,
                height = details.trashed.image.height,
                deletedAt = details.trashed.deletedAt,
                purgeAt = details.trashed.purgeAt,
                daysLeft = daysLeft(details.trashed.purgeAt, interactor.now()),
                collections = details.collections.map { it.name },
            )
            state.failure == null || state.failure == ListFailure.SessionExpired -> TrashedImageBody.Loading
            else -> TrashedImageBody.Failure(isAllowed = state.failure != ListFailure.NotAllowed)
        }
    }
}
