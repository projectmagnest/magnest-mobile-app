package io.projectmagnest.collections.ui.screen

import io.projectmagnest.content.ChangedContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.collections.domain.CollectionsInteractor
import io.projectmagnest.collections.domain.di.CollectionsPaging
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.LiveList
import io.projectmagnest.content.LiveListState
import io.projectmagnest.content.toOutcome
import io.projectmagnest.libcommon.paging.PagingConfig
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

/** The list of collections: what is kept on the phone at once, and the server's list as soon as its first page is here. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class CollectionsViewModel(
    private val interactor: CollectionsInteractor,
    @CollectionsPaging pagingConfig: PagingConfig,
) : BaseViewModel(),
    CollectionsViewModelContract {

    /** @param kept `null` until it was read. */
    private data class State(val source: ContentSource? = null, val kept: List<CollectionEntry>? = null) : ViewModelState

    private val mState = MutableStateFlow(State())

    private val list = LiveList<SessionOwner, CollectionEntry, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { owner, cursor, size -> interactor.loadPage(owner, cursor, size).toOutcome() },
        itemKey = { (it as? CollectionEntry.Collection)?.id ?: UNSORTED_KEY },
        rowsBesides = { mState.value.kept.orEmpty().size },
    )

    override val uiState: StateFlow<CollectionsUxState> = combine(mState, list.state, interactor.changes, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, list.state.value, interactor.changes.value))

    init {
        viewModelScope.launch { interactor.contact.collect(list::onContact) }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collectLatest { owner ->
                mState.upd { State(source = source) }
                list.leave()
                if (owner == null) return@collectLatest
                interactor.kept(owner).collect { entries ->
                    mState.upd { copy(kept = entries) }
                    // After the kept entries, so that they are what the user sees first.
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

    private fun toUxState(state: State, live: LiveListState<CollectionEntry, ListFailure>, changes: ChangedContent): CollectionsUxState {
        if (state.source == null || state.kept == null) return CollectionsUxState.Loading
        val paging = live.paging
        // The server's first page is never empty: it starts with Unsorted.
        val entries = paging.items.ifEmpty { state.kept }.filter { (it as? CollectionEntry.Collection)?.id !in changes.gone }
        return when {
            entries.isNotEmpty() -> CollectionsUxState.Content(
                cards = entries.map { it.toCard() },
                isEmpty = paging.endReached && entries.none { it is CollectionEntry.Collection },
                paging = paging,
                isRefreshing = live.isRefreshing,
                hasRefreshFailed = live.unseenFailure.let { it != null && it != ListFailure.SessionExpired },
                contactTimes = live.contactTimes,
            )
            // The host leads away from an ended session.
            paging.refreshFailure == ListFailure.SessionExpired || paging.refreshFailure == null -> CollectionsUxState.Loading
            else -> CollectionsUxState.Failure(isAllowed = paging.refreshFailure != ListFailure.NotAllowed)
        }
    }

    private fun CollectionEntry.toCard() = CollectionCard(
        id = (this as? CollectionEntry.Collection)?.id,
        name = (this as? CollectionEntry.Collection)?.name.orEmpty(),
        imageCount = imageCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        previewUrls = newestImages.map(interactor::previewUrl),
    )

    private companion object {
        const val UNSORTED_KEY = ""
    }
}
