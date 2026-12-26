package io.projectmagnest.library.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ImagePageResult
import io.projectmagnest.content.LiveList
import io.projectmagnest.content.LiveListState
import io.projectmagnest.content.ServerImage
import io.projectmagnest.images.ui.toTile
import io.projectmagnest.libcommon.paging.Page
import io.projectmagnest.libcommon.paging.PageLoadOutcome
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.library.domain.di.LibraryPaging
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
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class LibraryViewModel(
    private val interactor: LibraryInteractor,
    @LibraryPaging pagingConfig: PagingConfig,
) : BaseViewModel(),
    LibraryViewModelContract {

    /** @param kept `null` until it was read. */
    private data class State(val source: ContentSource? = null, val kept: List<ServerImage>? = null) : ViewModelState

    private enum class Failure { Unavailable, SessionExpired }

    private val mState = MutableStateFlow(State())

    private val list = LiveList<SessionOwner, ServerImage, Failure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { _, cursor, size ->
            when (val result = interactor.loadPage(cursor, size)) {
                is ImagePageResult.Loaded -> PageLoadOutcome.Loaded(Page(result.images, result.next))
                ImagePageResult.CursorExpired -> PageLoadOutcome.PositionRejected(Failure.Unavailable)
                ImagePageResult.SessionExpired -> PageLoadOutcome.Failed(Failure.SessionExpired)
                ImagePageResult.GridGone, ImagePageResult.NotAllowed, ImagePageResult.Unavailable ->
                    PageLoadOutcome.Failed(Failure.Unavailable)
            }
        },
        itemKey = { it.id },
        rowsBesides = { mState.value.kept.orEmpty().size },
    )

    override val uiState: StateFlow<LibraryUxState> = combine(mState, list.state, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, list.state.value))

    override val openUploads: StateFlow<Int> = interactor.openUploads.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        viewModelScope.launch { interactor.contact.collect(list::onContact) }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collectLatest { owner ->
                mState.upd { State(source = source) }
                list.leave()
                if (owner == null) return@collectLatest
                interactor.kept(owner).collect { images ->
                    mState.upd { copy(kept = images) }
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

    override fun onLastVisibleIndex(index: Int) = list.onLastVisibleIndex(index)

    private fun toUxState(state: State, live: LiveListState<ServerImage, Failure>): LibraryUxState {
        if (state.source == null || state.kept == null) return LibraryUxState.Loading
        val paging = live.paging
        val images = paging.items + state.kept.notYetIn(paging)
        return when {
            images.isNotEmpty() -> LibraryUxState.Content(
                tiles = images.map { it.toTile(interactor.previewUrl(it.id)) },
                paging = paging,
                isRefreshing = live.isRefreshing,
                hasRefreshFailed = live.unseenFailure == Failure.Unavailable,
                contactTimes = live.contactTimes,
            )
            paging.endReached || live.isRefreshing -> LibraryUxState.Empty(live.isRefreshing)
            paging.refreshFailure == Failure.Unavailable -> LibraryUxState.Failure
            else -> LibraryUxState.Loading
        }
    }

    /** The kept images that follow the last loaded one; all of them while nothing is loaded. */
    private fun List<ServerImage>.notYetIn(paging: PagingState<ServerImage, *>): List<ServerImage> {
        if (paging.endReached) return emptyList()
        val last = paging.items.lastOrNull() ?: return this
        val loaded = paging.items.mapTo(HashSet()) { it.id }
        return filter { it.savedAt <= last.savedAt && it.id !in loaded }
    }
}
