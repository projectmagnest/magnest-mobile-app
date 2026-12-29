package io.projectmagnest.trash.ui.screen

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
import io.projectmagnest.content.LiveList
import io.projectmagnest.content.LiveListState
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.content.TrashedCollection
import io.projectmagnest.content.TrashedImage
import io.projectmagnest.content.di.ImagePaging
import io.projectmagnest.content.toOutcome
import io.projectmagnest.editing.Selecting
import io.projectmagnest.editing.SelectingContract
import io.projectmagnest.editing.SelectionWork
import io.projectmagnest.images.ui.toTile
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.trash.domain.TrashInteractor
import io.projectmagnest.trash.domain.daysLeft
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What is in the trash (CORE-TRASH-2 to 4, MOB-LIB-12). Everything comes from the server: the phone keeps nothing of it. */
@AssistedInject
class TrashViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: TrashInteractor,
    @ImagePaging pagingConfig: PagingConfig,
) : BaseViewModel(),
    TrashViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(TrashViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): TrashViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): TrashViewModel
    }

    private data class State(
        val tab: TrashTab = TrashTab.Images,
        /** `null`: nobody is signed in, so nothing is shown. */
        val owner: SessionOwner? = null,
        val summary: TrashSummary? = null,
        val canEdit: Boolean = false,
        val openedId: String? = null,
        val question: DeleteQuestion? = null,
        val isEmptying: Boolean = false,
    ) : ViewModelState

    private val mState = MutableStateFlow(
        State(tab = savedState.get<String>(TAB)?.let { name -> TrashTab.entries.find { it.name == name } } ?: TrashTab.Images),
    )
    private var summaryJob: Job? = null

    private val images = LiveList<SessionOwner, TrashedImage, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { _, cursor, size ->
            // Whenever the list starts again, the numbers may have changed too.
            if (cursor == null) loadSummary()
            interactor.images(cursor, size).toOutcome()
        },
        itemKey = { it.image.id },
    )

    private val collections = LiveList<SessionOwner, TrashedCollection, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { _, cursor, size -> interactor.collections(cursor, size).toOutcome() },
        itemKey = { it.id },
    )

    private val lists = listOf(images, collections)
    private val shownList get() = if (mState.value.tab == TrashTab.Images) images else collections

    private val selecting = Selecting(viewModelScope, savedState)
    override val selection: SelectingContract = selecting

    override val uiState: StateFlow<TrashUxState> = combine(mState, images.state, collections.state, interactor.changes, ::toUxState)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUxState(mState.value, images.state.value, collections.state.value, interactor.changes.value),
        )

    init {
        viewModelScope.launch { interactor.contact.collect { contact -> lists.forEach { it.onContact(contact) } } }
        viewModelScope.launch {
            interactor.canEdit.collect {
                mState.upd { copy(canEdit = it) }
                selecting.onCanEdit(it)
            }
        }
        viewModelScope.launch { interactor.changes.collect { selecting.drop(it.outOfTrash) } }
        viewModelScope.launch {
            interactor.source.map { it?.owner }.distinctUntilChanged().collect { owner ->
                summaryJob?.cancel()
                mState.upd { State(tab = tab, owner = owner, canEdit = canEdit) }
                lists.forEach { it.leave() }
                if (owner != null) lists.forEach { it.show(owner) }
            }
        }
    }

    private fun loadSummary() {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            interactor.summary()?.let { mState.upd { copy(summary = it) } }
        }
    }

    override fun onTab(tab: TrashTab) {
        savedState[TAB] = tab.name
        selecting.onEnded()
        mState.upd { copy(tab = tab) }
    }

    override fun onRefresh() {
        interactor.findServer()
        // Both, because the numbers on the tabs are read again too.
        lists.forEach { it.refresh() }
    }

    override fun onRetry() {
        interactor.findServer()
        shownList.retry()
    }

    override fun onNoticeDismissed() = shownList.dismissNotice()
    override fun onLastVisibleIndex(index: Int) = shownList.onLastVisibleIndex(index)

    override fun onRestoreSelected() = selecting.work(SelectionWork.BringBack, interactor::bringBackImages)

    override fun onDeleteSelected() {
        val selected = selection.state.value
        if (selected.canAct) mState.upd { copy(question = DeleteQuestion.Images(selected.ids.size)) }
    }

    override fun onCollection(id: String) = mState.upd { copy(openedId = id) }
    override fun onCollectionClosed() = mState.upd { copy(openedId = null) }

    override fun onRestoreCollection() {
        val collection = uiState.value.opened ?: return
        if (!mState.value.canEdit) return
        onCollectionClosed()
        viewModelScope.launch { interactor.bringBackCollection(collection.id, collection.name) }
    }

    override fun onDeleteCollection() {
        val collection = uiState.value.opened ?: return
        if (mState.value.canEdit) mState.upd { copy(question = DeleteQuestion.Collection(collection.name, collection.isHidden)) }
    }

    override fun onEmpty() {
        val ux = uiState.value
        val summary = ux.summary ?: return
        if (ux.canEmpty) mState.upd { copy(question = DeleteQuestion.Everything(summary)) }
    }

    override fun onQuestionDismissed() = mState.upd { copy(question = null) }

    override fun onConfirmed() {
        val question = mState.value.question ?: return
        val opened = uiState.value.opened
        mState.upd { copy(question = null, openedId = null) }
        // The connection may have been lost while the question was open.
        if (!mState.value.canEdit) return
        when (question) {
            is DeleteQuestion.Images -> selecting.work(SelectionWork.Delete, interactor::deleteImages)
            is DeleteQuestion.Collection ->
                if (opened != null) viewModelScope.launch { interactor.deleteCollection(opened.id, opened.name) }
            is DeleteQuestion.Everything -> empty(question.summary)
        }
    }

    private fun empty(summary: TrashSummary) {
        val known = images.state.value.paging.items.map { it.image.id } + collections.state.value.paging.items.map { it.id }
        selecting.onEnded()
        mState.upd { copy(isEmptying = true) }
        viewModelScope.launch {
            interactor.emptyTrash(summary, known.toSet())
            mState.upd { copy(isEmptying = false) }
        }
    }

    private fun toUxState(
        state: State,
        images: LiveListState<TrashedImage, ListFailure>,
        collections: LiveListState<TrashedCollection, ListFailure>,
        changes: ChangedContent,
    ): TrashUxState {
        val now = interactor.now()
        val cards = collections.paging.items.filter { it.id !in changes.outOfTrash }.map { it.toCard(changes) }
        val shown = images.paging.items.filter { it.image.id !in changes.outOfTrash }
        val body = if (state.owner == null) {
            TrashBody.Loading
        } else {
            when (state.tab) {
                TrashTab.Images -> body(images, shown.isEmpty(), state.summary) {
                    TrashRows.Images(
                        shown.map { it.image.toTile(interactor.smallPreviewUrl(it.image.id)) },
                        shown.associate { it.image.id to daysLeft(it.purgeAt, now) },
                    )
                }
                TrashTab.Collections -> body(collections, cards.isEmpty(), state.summary) { TrashRows.Collections(cards) }
            }
        }
        return TrashUxState(
            tab = state.tab,
            summary = state.summary,
            body = body,
            canEdit = state.canEdit,
            opened = cards.find { it.id == state.openedId },
            question = state.question,
            isEmptying = state.isEmptying,
        )
    }

    private fun body(
        live: LiveListState<*, ListFailure>,
        isEmpty: Boolean,
        summary: TrashSummary?,
        rows: () -> TrashRows,
    ): TrashBody {
        val paging = live.paging
        return when {
            !isEmpty -> TrashBody.Content(
                rows = rows(),
                paging = paging,
                isRefreshing = live.isRefreshing,
                hasRefreshFailed = live.unseenFailure.let { it != null && it != ListFailure.SessionExpired },
                contactTimes = live.contactTimes,
            )
            paging.endReached || live.isRefreshing -> TrashBody.Empty(summary?.isEmpty == true, live.isRefreshing)
            // The host leads away from an ended session.
            paging.refreshFailure == ListFailure.SessionExpired || paging.refreshFailure == null -> TrashBody.Loading
            else -> TrashBody.Failure(isAllowed = paging.refreshFailure != ListFailure.NotAllowed)
        }
    }

    private fun TrashedCollection.toCard(changes: ChangedContent) = TrashedCard(
        id = id,
        name = name,
        imageCount = imageCount,
        previewUrls = (newestImages - changes.gone).map(interactor::libraryPreviewUrl),
        deletedAt = deletedAt,
        daysLeft = daysLeft(purgeAt, interactor.now()),
        isHidden = isHidden,
        imagesTrashedWithIt = imagesTrashedWithIt,
    )

    private companion object {
        const val TAB = "tab"
    }
}
