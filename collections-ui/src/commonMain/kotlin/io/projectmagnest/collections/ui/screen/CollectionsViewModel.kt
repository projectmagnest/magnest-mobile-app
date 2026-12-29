package io.projectmagnest.collections.ui.screen

import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.Assisted
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.CollectionField
import io.projectmagnest.collections.ui.form.CollectionFormEditing
import io.projectmagnest.collections.ui.form.CollectionForm
import io.projectmagnest.content.ChangedContent
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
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
@AssistedInject
class CollectionsViewModel(
    @Assisted savedState: SavedStateHandle,
    private val interactor: CollectionsInteractor,
    @CollectionsPaging pagingConfig: PagingConfig,
) : BaseViewModel(),
    CollectionsViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(CollectionsViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): CollectionsViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): CollectionsViewModel
    }

    /** @param kept `null` until it was read. */
    private data class State(
        val source: ContentSource? = null,
        val kept: List<CollectionEntry>? = null,
        val canEdit: Boolean = false,
        val isOffline: Boolean = false,
    ) : ViewModelState

    private val mState = MutableStateFlow(State())

    private val list = LiveList<SessionOwner, CollectionEntry, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { owner, cursor, size -> interactor.loadPage(owner, cursor, size).toOutcome() },
        itemKey = { (it as? CollectionEntry.Collection)?.id ?: UNSORTED_KEY },
        rowsBesides = { mState.value.kept.orEmpty().size },
    )

    private val editing = CollectionFormEditing(viewModelScope, savedState, interactor, canEdit = { mState.value.canEdit })

    override val uiState: StateFlow<CollectionsUxState> = combine(mState, list.state, interactor.changes, editing.form, ::toUxState)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUxState(mState.value, list.state.value, interactor.changes.value, editing.form.value),
        )

    init {
        viewModelScope.launch {
            interactor.contact.collect {
                list.onContact(it)
                mState.upd { copy(isOffline = it.isLost) }
                if (!it.isLost) editing.onServerReached()
            }
        }
        viewModelScope.launch { interactor.canEdit.collect { mState.upd { copy(canEdit = it) } } }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collectLatest { owner ->
                mState.upd { State(source = source, canEdit = canEdit, isOffline = isOffline) }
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

    override fun onFormChanged(field: CollectionField, text: String) = editing.onChanged(field, text)
    override fun onFormSaved() = editing.save()
    override fun onFormConflictSolved(field: CollectionField, keepMine: Boolean) = editing.onConflictSolved(field, keepMine)
    override fun onFormRestoreAndSave() = editing.onRestoreAndSave()
    override fun onFormClosed() = editing.onClose()
    override fun onFormKept() = editing.onKeepEditing()
    override fun onFormDiscarded() = editing.onDiscarded()

    override fun onNoticeDismissed() = list.dismissNotice()

    override fun onLastVisibleIndex(index: Int) = list.onLastVisibleIndex(index)

    override fun onNewCollection() {
        if (mState.value.canEdit) editing.open()
    }

    private fun toUxState(
        state: State,
        live: LiveListState<CollectionEntry, ListFailure>,
        changes: ChangedContent,
        form: CollectionForm?,
    ) = CollectionsUxState(body(state, live, changes), state.canEdit, form, state.isOffline)

    private fun body(state: State, live: LiveListState<CollectionEntry, ListFailure>, changes: ChangedContent): CollectionsBody {
        if (state.source == null || state.kept == null) return CollectionsBody.Loading
        val paging = live.paging
        // The server's first page is never empty: it starts with Unsorted.
        val entries = paging.items.ifEmpty { state.kept }.filter { (it as? CollectionEntry.Collection)?.id !in changes.gone }
        return when {
            entries.isNotEmpty() -> CollectionsBody.Content(
                cards = entries.map { it.toCard(changes.gone) },
                isEmpty = paging.endReached && entries.none { it is CollectionEntry.Collection },
                paging = paging,
                isRefreshing = live.isRefreshing,
                hasRefreshFailed = live.unseenFailure.let { it != null && it != ListFailure.SessionExpired },
                contactTimes = live.contactTimes,
            )
            // The host leads away from an ended session.
            paging.refreshFailure == ListFailure.SessionExpired || paging.refreshFailure == null -> CollectionsBody.Loading
            else -> CollectionsBody.Failure(isAllowed = paging.refreshFailure != ListFailure.NotAllowed)
        }
    }

    private fun CollectionEntry.toCard(gone: Set<String>) = CollectionCard(
        id = (this as? CollectionEntry.Collection)?.id,
        name = (this as? CollectionEntry.Collection)?.name.orEmpty(),
        imageCount = imageCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        previewUrls = (newestImages - gone).map(interactor::previewUrl),
        isHidden = (this as? CollectionEntry.Collection)?.isHidden == true,
    )

    private companion object {
        const val UNSORTED_KEY = ""
    }
}
