package io.projectmagnest.collections.ui.collection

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
import io.projectmagnest.collections.domain.CollectionsInteractor
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.LiveList
import io.projectmagnest.content.LiveListState
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.di.ImagePaging
import io.projectmagnest.content.toOutcome
import io.projectmagnest.images.ui.toTile
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import kotlinx.coroutines.Job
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
 * Inside a collection, or in Unsorted (MOB-LIB-6). The name and the number are there at once if the phone knows them from the list; the
 * images need the server.
 */
@AssistedInject
class CollectionViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: CollectionsInteractor,
    @ImagePaging pagingConfig: PagingConfig,
) : BaseViewModel(),
    CollectionViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(CollectionViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): CollectionViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): CollectionViewModel
    }

    /** @param entry the server's answer, otherwise what the phone remembers. */
    private data class State(val source: ContentSource? = null, val entry: CollectionEntry? = null) : ViewModelState

    /** `null`: the route without an id is that of Unsorted. */
    private val id: String? = savedState[CollectionsRoutes.ARG_ID]

    private val grid: ImageGrid = if (id == null) ImageGrid.Unsorted else ImageGrid.Collection(id)

    private val mState = MutableStateFlow(State())
    private var entryJob: Job? = null

    private val list = LiveList<SessionOwner, ServerImage, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { _, cursor, size ->
            // Whenever the list starts again, its number may have changed too.
            if (cursor == null) loadEntry()
            interactor.loadImages(id, cursor, size).toOutcome()
        },
        itemKey = { it.id },
    )

    override val uiState: StateFlow<CollectionUxState> = combine(mState, list.state, interactor.changes, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, list.state.value, interactor.changes.value))

    init {
        savedState.get<Int>(PLACE)?.let(list::restore)
        viewModelScope.launch { interactor.contact.collect(list::onContact) }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collectLatest { owner ->
                entryJob?.cancel()
                mState.upd { State(source = source) }
                list.leave()
                if (owner == null) return@collectLatest
                list.show(owner)
                interactor.kept(owner).collect { entries ->
                    val kept = entries.find { (it as? CollectionEntry.Collection)?.id == id }
                    mState.upd { copy(entry = entry ?: kept) }
                }
            }
        }
    }

    private fun loadEntry() {
        entryJob?.cancel()
        entryJob = viewModelScope.launch {
            val result = interactor.entry(id)
            if (result is CollectionEntryResult.Loaded) mState.upd { copy(entry = result.entry) }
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

    override fun onOpen() = interactor.onOpen(
        id,
        (mState.value.entry as? CollectionEntry.Collection)?.name,
        interactor.changes.value.applyTo(list.state.value.paging.items, grid),
    )

    override fun onLastVisibleIndex(index: Int) {
        savedState[PLACE] = index
        list.onLastVisibleIndex(index)
    }

    private fun toUxState(state: State, live: LiveListState<ServerImage, ListFailure>, changes: ChangedContent) =
        CollectionUxState(id, state.entry?.toHeader(), if (state.source == null) CollectionBody.Loading else body(live, changes))

    private fun body(live: LiveListState<ServerImage, ListFailure>, changes: ChangedContent): CollectionBody {
        val paging = live.paging
        val images = changes.applyTo(paging.items, grid)
        return when {
            id in changes.gone -> CollectionBody.Gone
            images.isNotEmpty() && live.isRestoring -> CollectionBody.Loading
            images.isNotEmpty() -> CollectionBody.Content(
                tiles = images.map { it.toTile(interactor.previewUrl(it.id)) },
                paging = paging,
                isRefreshing = live.isRefreshing,
                hasRefreshFailed = live.unseenFailure.let { it != null && it != ListFailure.SessionExpired },
                contactTimes = live.contactTimes,
            )
            paging.endReached || live.isRefreshing -> CollectionBody.Empty(live.isRefreshing)
            // The host leads away from an ended session.
            paging.refreshFailure == ListFailure.SessionExpired || paging.refreshFailure == null -> CollectionBody.Loading
            else -> CollectionBody.Failure(isAllowed = paging.refreshFailure != ListFailure.NotAllowed)
        }
    }

    private fun CollectionEntry.toHeader() = CollectionHeader(
        name = (this as? CollectionEntry.Collection)?.name.orEmpty(),
        imageCount = imageCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        description = (this as? CollectionEntry.Collection)?.description,
    )

    private companion object {
        /** The last row the user saw: Android may close the app. */
        const val PLACE = "place"
    }
}
