package io.projectmagnest.library.ui.screen

import kotlinx.coroutines.flow.drop
import io.projectmagnest.library.domain.KeptImagesOfLibrary
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.editing.SelectionContract
import io.projectmagnest.editing.ImageSelecting
import io.projectmagnest.content.ChangedContent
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
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.LiveList
import io.projectmagnest.content.LiveListState
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.toOutcome
import io.projectmagnest.images.ui.toTile
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.content.di.ImagePaging
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The library: what is kept on the phone at once, and the server's list as soon as it answers.
 *
 * The kept images also stay **below** a server's list that is not loaded to its end. So a list the user is already scrolling through does
 * not become shorter under their finger when the first page arrives.
 *
 * When the list is loaded again, [LiveList] decides.
 */
@AssistedInject
class LibraryViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: LibraryInteractor,
    @ImagePaging pagingConfig: PagingConfig,
) : BaseViewModel(),
    LibraryViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(LibraryViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): LibraryViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): LibraryViewModel
    }

    /** @param kept `null` until it was read. */
    private data class State(val source: ContentSource? = null, val kept: KeptImagesOfLibrary? = null) : ViewModelState

    private val mState = MutableStateFlow(State())

    private val list = LiveList<SessionOwner, ServerImage, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { _, cursor, size -> interactor.loadPage(cursor, size).toOutcome() },
        itemKey = { it.id },
        rowsBesides = { mState.value.kept?.images.orEmpty().size },
    )

    private val selecting = ImageSelecting(viewModelScope, savedState, interactor, interactor, interactor)
    override val selection: SelectionContract = selecting

    override val uiState: StateFlow<LibraryUxState> = combine(mState, list.state, interactor.changes, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, list.state.value, interactor.changes.value))

    override val compressing: StateFlow<RunningCompression?> = interactor.running

    override val openUploads: StateFlow<Int> = interactor.openUploads.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        savedState.get<Int>(PLACE)?.let(list::restore)
        viewModelScope.launch { interactor.contact.collect(list::onContact) }
        viewModelScope.launch { interactor.canEdit.collect(selecting::onCanEdit) }
        viewModelScope.launch { interactor.changes.collect { selecting.onContentChanged(it, ImageGrid.Library) } }
        viewModelScope.launch { interactor.changes.map { it.libraryTurns }.distinctUntilChanged().drop(1).collect { list.replace() } }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collectLatest { owner ->
                mState.upd { State(source = source) }
                list.leave()
                if (owner == null) return@collectLatest
                interactor.kept(owner).collect { kept ->
                    mState.upd { copy(kept = kept) }
                    // After the kept images, so that they are what the user sees first.
                    list.show(owner)
                }
            }
        }
    }

    override fun onRefresh() {
        interactor.findServer()
        list.refresh()
    }

    override fun onRetry() {
        interactor.findServer()
        list.retry()
    }

    override fun onNoticeDismissed() = list.dismissNotice()

    override fun onOpen() = interactor.onOpen(shownImages(mState.value, list.state.value.paging, interactor.changes.value))

    override fun onLastVisibleIndex(index: Int) {
        savedState[PLACE] = index
        list.onLastVisibleIndex(index)
    }

    private fun toUxState(state: State, live: LiveListState<ServerImage, ListFailure>, changes: ChangedContent): LibraryUxState {
        if (state.source == null || state.kept == null) return LibraryUxState.Loading
        val paging = live.paging
        val images = shownImages(state, paging, changes)
        return when {
            images.isNotEmpty() && live.isRestoring -> LibraryUxState.Loading
            images.isNotEmpty() -> LibraryUxState.Content(
                tiles = images.map { it.toTile(interactor.previewUrl(it.id)) },
                paging = paging,
                isRefreshing = live.isRefreshing,
                hasRefreshFailed = live.unseenFailure == ListFailure.Unavailable,
                contactTimes = live.contactTimes,
            )
            paging.endReached || live.isRefreshing -> LibraryUxState.Empty(live.isRefreshing)
            // The host leads away from an ended session.
            paging.refreshFailure == ListFailure.SessionExpired || paging.refreshFailure == null -> LibraryUxState.Loading
            else -> LibraryUxState.Failure(paging.refreshFailure != ListFailure.NotAllowed, isWaitingForHidden = state.kept.isInDoubt)
        }
    }

    private fun shownImages(state: State, paging: PagingState<ServerImage, *>, changes: ChangedContent) =
        changes.applyTo(paging.items + state.kept?.images.orEmpty().notYetIn(paging), ImageGrid.Library)

    /** The kept images that follow the last loaded one; all of them while nothing is loaded. */
    private fun List<ServerImage>.notYetIn(paging: PagingState<ServerImage, *>): List<ServerImage> {
        if (paging.endReached) return emptyList()
        val last = paging.items.lastOrNull() ?: return this
        val loaded = paging.items.mapTo(HashSet()) { it.id }
        return filter { it.savedAt <= last.savedAt && it.id !in loaded }
    }

    private companion object {
        /** The last row the user saw: Android may close the app. */
        const val PLACE = "place"
    }
}
