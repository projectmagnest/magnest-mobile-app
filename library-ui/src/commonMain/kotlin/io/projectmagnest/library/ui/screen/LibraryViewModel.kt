package io.projectmagnest.library.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.libcommon.paging.Page
import io.projectmagnest.libcommon.paging.PageLoadOutcome
import io.projectmagnest.libcommon.paging.Pager
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.library.domain.LibraryImage
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.library.domain.LibraryOwner
import io.projectmagnest.library.domain.LibraryPageResult
import io.projectmagnest.library.domain.LibrarySource
import io.projectmagnest.library.domain.ServerContact
import io.projectmagnest.library.domain.di.LibraryPaging
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd

/**
 * The library: what is kept on the phone at once, and the server's list as soon as it answers.
 *
 * The kept images also stay **below** a server's list that is not loaded to its end. So a list the user is already scrolling through does
 * not become shorter under their finger when the first page arrives.
 *
 * Every time the server is reached again, the list is loaded again (MOB-CONN-8). A user who is further down than the list would reach
 * afterwards keeps their place; the reload waits until they come back up.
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
    private data class State(
        val source: LibrarySource? = null,
        val kept: List<LibraryImage>? = null,
        val isPulled: Boolean = false,
        val isNoticeSeen: Boolean = false,
        val contact: ServerContact? = null,
    ) : ViewModelState

    private enum class Failure { Unavailable, SessionExpired }

    private val mState = MutableStateFlow(State())
    private val pageSize = pagingConfig.pageSize

    private var lastVisibleIndex = 0
    private var isReloadWaiting = false

    private val pager = Pager<LibraryOwner, String, LibraryImage, Failure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { _, cursor, size ->
            when (val result = interactor.loadPage(cursor, size)) {
                is LibraryPageResult.Loaded -> PageLoadOutcome.Loaded(Page(result.images, result.next))
                LibraryPageResult.CursorExpired -> PageLoadOutcome.PositionRejected(Failure.Unavailable)
                LibraryPageResult.SessionExpired -> PageLoadOutcome.Failed(Failure.SessionExpired)
                LibraryPageResult.Unavailable -> PageLoadOutcome.Failed(Failure.Unavailable)
            }
        },
        itemKey = { it.id },
    )

    override val uiState: StateFlow<LibraryUxState> = combine(mState, pager.state, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, pager.state.value))

    override val openUploads: StateFlow<Int> = interactor.openUploads.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        viewModelScope.launch {
            interactor.contact.collect { contact ->
                val before = mState.value.contact
                mState.upd { copy(contact = contact) }
                if (before != null && contact.times > before.times) reload()
            }
        }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collectLatest { owner ->
                mState.upd { State(source = source, contact = contact) }
                lastVisibleIndex = 0
                isReloadWaiting = false
                if (owner == null) return@collectLatest
                interactor.kept(owner).collect { images ->
                    mState.upd { copy(kept = images) }
                    // After the kept images, so that they are what the user sees first. An equal key does nothing.
                    pager.submitKey(owner)
                }
            }
        }
    }

    private fun reload() {
        isReloadWaiting = !staysInPlace(lastVisibleIndex)
        if (isReloadWaiting) {
            pager.retry()
        } else {
            mState.upd { copy(isPulled = false, isNoticeSeen = false) }
            pager.refresh()
        }
    }

    /** After a reload, the list is as long as its first page and what is kept. */
    private fun staysInPlace(index: Int) = index < maxOf(pageSize, mState.value.kept.orEmpty().size)

    override fun onRefresh() {
        interactor.findServer()
        isReloadWaiting = false
        mState.upd { copy(isPulled = true, isNoticeSeen = false) }
        pager.refresh()
    }

    override fun onRetry() {
        interactor.findServer()
        mState.upd { copy(isPulled = false, isNoticeSeen = false) }
        pager.retry()
    }

    override fun onNoticeDismissed() = mState.upd { copy(isNoticeSeen = true) }

    override fun onLastVisibleIndex(index: Int) {
        lastVisibleIndex = index
        if (isReloadWaiting && staysInPlace(index)) reload()
        pager.onLastVisibleIndex(index)
    }

    private fun toUxState(state: State, paging: PagingState<LibraryImage, Failure>): LibraryUxState {
        if (state.source == null || state.kept == null) return LibraryUxState.Loading
        val images = paging.items + state.kept.notYetIn(paging)
        val isRefreshing = state.isPulled && paging.isRefreshing
        return when {
            images.isNotEmpty() -> LibraryUxState.Content(
                tiles = images.map { it.toTile() },
                paging = paging,
                isRefreshing = isRefreshing,
                hasRefreshFailed = paging.refreshFailure == Failure.Unavailable && !state.isNoticeSeen && state.contact?.isLost != true,
                contactTimes = state.contact?.times ?: 0,
            )
            paging.endReached || isRefreshing -> LibraryUxState.Empty(isRefreshing)
            paging.refreshFailure == Failure.Unavailable -> LibraryUxState.Failure
            else -> LibraryUxState.Loading
        }
    }

    /** The kept images that follow the last loaded one; all of them while nothing is loaded. */
    private fun List<LibraryImage>.notYetIn(paging: PagingState<LibraryImage, *>): List<LibraryImage> {
        if (paging.endReached) return emptyList()
        val last = paging.items.lastOrNull() ?: return this
        val loaded = paging.items.mapTo(HashSet()) { it.id }
        return filter { it.savedAt <= last.savedAt && it.id !in loaded }
    }

    private fun LibraryImage.toTile() = LibraryTile(id, interactor.previewUrl(id), gridRatio(width, height), title, animatedFormat)
}

/** The image's own proportions. Only extremely tall or wide ones are cropped, to 1:2 and 2:1 (MOB-LIB-2). */
internal fun gridRatio(width: Int, height: Int): Float =
    if (width <= 0 || height <= 0) 1f else (width.toFloat() / height).coerceIn(TALLEST, WIDEST)

private const val TALLEST = 0.5f
private const val WIDEST = 2f
