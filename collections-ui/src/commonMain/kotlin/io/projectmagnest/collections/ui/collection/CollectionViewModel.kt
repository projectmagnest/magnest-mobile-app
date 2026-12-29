package io.projectmagnest.collections.ui.collection

import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.HiddenTrash
import io.projectmagnest.content.named
import io.projectmagnest.content.NamedSection
import io.projectmagnest.editing.SectionChooser
import io.projectmagnest.editing.SectionChooserIntents
import io.projectmagnest.editing.SectionChoosing
import io.projectmagnest.editing.SelectionContract
import io.projectmagnest.editing.SelectionWork
import io.projectmagnest.editing.ImageSelecting
import io.projectmagnest.content.texts
import io.projectmagnest.content.CollectionField
import io.projectmagnest.collections.ui.form.CollectionFormEditing
import io.projectmagnest.collections.ui.form.SectionForm
import io.projectmagnest.collections.ui.form.SectionFormEditing
import io.projectmagnest.collections.ui.form.CollectionForm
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
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.di.ImagePaging
import io.projectmagnest.content.toOutcome
import io.projectmagnest.images.ui.toTile
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.libcommon.paging.PagingState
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
 * images need the server. In a collection with sections the images are those in none of them; a section has a page of its own, made by the
 * same class (MOB-LIB-14).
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

    /**
     * @param entry the server's answer, otherwise what the phone remembers.
     * @param sections like [entry]; [areSectionsNew]: they are the server's.
     * @param isEntryNew it is the server's: what the phone remembers must not become a new text by accident.
     */
    private data class State(
        val source: ContentSource? = null,
        val grid: ImageGrid,
        val sections: List<Section>? = null,
        val areSectionsNew: Boolean = false,
        val haveSectionsFailed: Boolean = false,
        val areSectionsOpen: Boolean = false,
        val section: Section? = null,
        val entry: CollectionEntry? = null,
        val isEntryNew: Boolean = false,
        val canEdit: Boolean = false,
        val isMovingToTrash: Boolean = false,
        val isTrashed: Boolean = false,
        val isChangingHidden: Boolean = false,
    ) : ViewModelState

    /** `null`: the route without an id is that of Unsorted. */
    private val id: String? = savedState[CollectionsRoutes.ARG_ID]

    /** `null`: the page of the whole collection. */
    private val sectionId: String? = savedState[CollectionsRoutes.ARG_SECTION]

    private val mState = MutableStateFlow(startState())
    private var entryJob: Job? = null

    private val list = LiveList<Pair<SessionOwner, ImageGrid>, ServerImage, ListFailure>(
        scope = viewModelScope,
        config = pagingConfig,
        source = { (_, grid), cursor, size ->
            // Whenever the list starts again, its number and its sections may have changed too.
            if (cursor == null) loadEntry(grid)
            interactor.loadImages(grid, cursor, size).toOutcome()
        },
        itemKey = { it.id },
    )

    private val editing = CollectionFormEditing(
        viewModelScope,
        savedState,
        interactor,
        canEdit = { mState.value.canEdit },
        onSaved = { mState.upd { copy(entry = it) } },
    )

    private val sectionEditing = SectionFormEditing(
        viewModelScope,
        savedState,
        // Never opened in Unsorted.
        id.orEmpty(),
        interactor,
        canEdit = { mState.value.canEdit },
        onSaved = { mState.upd { withSaved(it) } },
    )

    private val selecting = ImageSelecting(
        viewModelScope,
        savedState,
        interactor,
        interactor,
        interactor,
        openCollection = { (mState.value.entry as? CollectionEntry.Collection)?.named },
    )
    override val selection: SelectionContract = selecting

    private val choosing = SectionChoosing(viewModelScope, savedState, interactor, interactor::sections) { collection, to, from ->
        selecting.work(SelectionWork.Move) { ids, onProgress -> interactor.moveToSection(ids, collection, to, from, onProgress) }
    }
    override val sectionChooser: StateFlow<SectionChooser?> = choosing.state
    override val sectionChooserIntents: SectionChooserIntents = choosing

    private val asking = HiddenTrashAsking(viewModelScope, interactor::checkTrash) { collection, hidden ->
        // The connection may have been lost while the question was open.
        if (mState.value.canChange) moveToTrash(collection, hidden)
    }
    override val trashQuestion: StateFlow<HiddenTrashQuestion?> = asking.question
    override val trashIntents: HiddenTrashIntents = asking

    override fun onMoveSelectedToSection() {
        val collection = mState.value.entry as? CollectionEntry.Collection ?: return
        val selected = selecting.state.value.takeIf { it.canAct } ?: return
        // All of them are from the same grid.
        choosing.open(collection.named, selected.ids.size, sectionId)
    }

    override val uiState: StateFlow<CollectionUxState> = combine(
        mState,
        list.state,
        interactor.changes,
        editing.form,
        sectionEditing.form,
        ::toUxState,
    )
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUxState(mState.value, list.state.value, interactor.changes.value, editing.form.value, sectionEditing.form.value),
        )

    init {
        savedState.get<Int>(PLACE)?.let(list::restore)
        viewModelScope.launch {
            interactor.contact.collect {
                list.onContact(it)
                if (!it.isLost) {
                    editing.onServerReached()
                    sectionEditing.onServerReached()
                }
            }
        }
        viewModelScope.launch {
            interactor.canEdit.collect {
                mState.upd { copy(canEdit = it) }
                selecting.onCanEdit(it)
                choosing.onCanEdit(it)
            }
        }
        viewModelScope.launch { interactor.changes.collect { selecting.onContentChanged(it, mState.value.grid) } }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(source = it) } } }
        viewModelScope.launch {
            combine(interactor.source.map { it?.owner }, interactor.knowsSections, ::Pair).distinctUntilChanged()
                .collectLatest { (owner, knowsSections) ->
                    entryJob?.cancel()
                    asking.onTrashDismissed()
                    mState.upd { startState().copy(source = source, canEdit = canEdit, grid = gridOf(knowsSections)) }
                    list.leave()
                    if (owner == null) return@collectLatest
                    list.show(owner to mState.value.grid)
                    // Without a connection the page still shows what is known (MOB-LIB-13).
                    if (id != null && knowsSections) launch { interactor.keptSections(id).collect { mState.upd { withKept(it) } } }
                    interactor.kept(owner).collect { entries ->
                        val kept = entries.find { (it as? CollectionEntry.Collection)?.id == id }
                        mState.upd { copy(entry = entry ?: kept) }
                    }
                }
        }
    }

    private fun State.withKept(kept: List<Section>?) = copy(
        sections = if (areSectionsNew) sections else kept,
        section = section ?: kept?.find { it.id == sectionId },
    )

    private fun startState() = State(grid = gridOf(knowsSections = false), areSectionsOpen = savedState[SECTIONS_OPEN] ?: false)

    private fun gridOf(knowsSections: Boolean): ImageGrid = when {
        id == null -> ImageGrid.Unsorted
        sectionId != null -> ImageGrid.Section(id, sectionId)
        // The same images as long as there are no sections.
        knowsSections -> ImageGrid.OutsideSections(id)
        else -> ImageGrid.Collection(id)
    }

    private fun loadEntry(grid: ImageGrid) {
        entryJob?.cancel()
        entryJob = viewModelScope.launch {
            when (grid) {
                is ImageGrid.OutsideSections -> launch { loadSections(grid.collectionId) }
                is ImageGrid.Section -> launch { loadSection(grid) }
                else -> Unit
            }
            val result = interactor.entry(id)
            if (result is CollectionEntryResult.Loaded) mState.upd { copy(entry = result.entry, isEntryNew = true) }
        }
    }

    private suspend fun loadSections(collectionId: String) {
        val result = interactor.sections(collectionId)
        mState.upd {
            when (result) {
                is SectionsResult.Loaded -> copy(sections = result.sections, areSectionsNew = true, haveSectionsFailed = false)
                is SectionsResult.Failed -> copy(haveSectionsFailed = true)
            }
        }
    }

    private suspend fun loadSection(grid: ImageGrid.Section) {
        val result = interactor.section(grid.collectionId, grid.id)
        if (result is SectionResult.Loaded) mState.upd { copy(section = result.section) }
    }

    override fun onSectionsToggled() {
        mState.upd { copy(areSectionsOpen = !areSectionsOpen) }
        savedState[SECTIONS_OPEN] = mState.value.areSectionsOpen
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

    override fun onEdit() {
        val collection = mState.value.entry as? CollectionEntry.Collection ?: return
        if (mState.value.canChange) editing.open(collection.id, collection.texts)
    }

    override fun onHiddenChanged(isHidden: Boolean) {
        val collection = mState.value.entry as? CollectionEntry.Collection ?: return
        if (!mState.value.canChange || collection.isHidden == isHidden) return
        mState.upd { copy(isChangingHidden = true) }
        viewModelScope.launch {
            val isDone = interactor.setCollectionHidden(collection.named, isHidden, isEmpty = collection.imageCount == 0L)
            mState.upd {
                val now = entry as? CollectionEntry.Collection
                copy(isChangingHidden = false, entry = if (isDone && now != null) now.copy(isHidden = isHidden) else entry)
            }
        }
    }

    override fun onMoveToTrash() {
        val collection = mState.value.entry as? CollectionEntry.Collection ?: return
        if (!mState.value.canChange) return
        if (collection.isHidden) asking.ask(collection.named) else moveToTrash(collection.named, hidden = null)
    }

    private fun moveToTrash(collection: NamedCollection, hidden: HiddenTrash?) {
        mState.upd { copy(isMovingToTrash = true) }
        viewModelScope.launch {
            val isDone = interactor.moveCollectionToTrash(collection.id, collection.name, hidden)
            mState.upd { copy(isMovingToTrash = false, isTrashed = isDone) }
        }
    }

    /** At once; the server's order follows. */
    private fun State.withSaved(saved: Section): State {
        val others = sections.orEmpty()
        return copy(
            section = if (saved.id == sectionId) saved else section,
            sections = if (others.any { it.id == saved.id }) {
                others.map {
                    if (it.id ==
                        saved.id
                    ) {
                        saved
                    } else {
                        it
                    }
                }
            } else {
                listOf(saved) + others
            },
        )
    }

    override fun onNewSection() {
        if (mState.value.canChange) sectionEditing.open()
    }

    /** @param id `null`: the one whose page this is. */
    private fun State.sectionBy(id: String?): NamedSection? {
        val found = if (id == null) section else sections?.find { it.id == id }
        return found?.takeIf { canEdit && !isMovingToTrash }?.let { NamedSection(it.id, it.name) }
    }

    override fun onRenameSection(id: String?) {
        mState.value.sectionBy(id)?.let(sectionEditing::open)
    }

    override fun onDeleteSection(id: String?) {
        val collectionId = this.id ?: return
        val section = mState.value.sectionBy(id) ?: return
        val isThisPage = section.id == sectionId
        if (isThisPage) mState.upd { copy(isMovingToTrash = true) }
        viewModelScope.launch {
            val isDone = interactor.removeSection(collectionId, section)
            if (isThisPage) mState.upd { copy(isMovingToTrash = false, isTrashed = isDone) }
        }
    }

    override fun onSectionNameChanged(name: String) = sectionEditing.onSectionNameChanged(name)
    override fun onSectionSaved() = sectionEditing.onSectionSaved()
    override fun onSectionConflictSolved(keepMine: Boolean) = sectionEditing.onSectionConflictSolved(keepMine)
    override fun onSectionFormClosed() = sectionEditing.onSectionFormClosed()
    override fun onSectionFormKept() = sectionEditing.onSectionFormKept()
    override fun onSectionFormDiscarded() = sectionEditing.onSectionFormDiscarded()

    private val State.canChange get() = canEdit && isEntryNew && !isMovingToTrash && !isChangingHidden

    override fun onOpen() {
        val state = mState.value
        val name = if (sectionId != null) state.section?.name else (state.entry as? CollectionEntry.Collection)?.name
        interactor.onOpen(
            state.grid,
            name,
            state.hasSections(interactor.changes.value),
            interactor.changes.value.applyTo(list.state.value.paging.items, state.grid),
        )
    }

    override fun onLastVisibleIndex(index: Int) {
        savedState[PLACE] = index
        list.onLastVisibleIndex(index)
    }

    /** Also of the collection this section belongs to. */
    private fun State.hasSections(changes: ChangedContent) = when (grid) {
        is ImageGrid.Section -> true
        is ImageGrid.OutsideSections -> sections.orEmpty().any { it.id !in changes.gone }
        else -> false
    }

    private fun toUxState(
        state: State,
        live: LiveListState<ServerImage, ListFailure>,
        changes: ChangedContent,
        form: CollectionForm?,
        sectionForm: SectionForm?,
    ): CollectionUxState {
        val body = if (state.source == null) CollectionBody.Loading else body(state, live, changes)
        return CollectionUxState(
            id = id,
            header = state.entry?.toHeader(),
            // Until the screen has closed: it was not deleted by somebody else.
            body = if (state.isTrashed ||
                (state.isMovingToTrash && (body == CollectionBody.Gone || body == CollectionBody.SectionGone))
            ) {
                CollectionBody.Loading
            } else {
                body
            },
            menu = when {
                id == null -> CollectionMenu(canChange = false, body is CollectionBody.Content, PageKind.Unsorted)
                sectionId != null -> CollectionMenu(state.sectionBy(null) != null, body is CollectionBody.Content, PageKind.Section)
                    .takeIf { id !in changes.gone && sectionId !in changes.gone }
                id in changes.gone || state.entry == null -> null
                else -> CollectionMenu(
                    state.canChange,
                    (body as? CollectionBody.Content)?.tiles?.isNotEmpty() == true,
                    hasSections = state.grid is ImageGrid.OutsideSections,
                    // Known since the same version of the server.
                    isHidden = (state.entry as? CollectionEntry.Collection)?.isHidden?.takeIf { state.grid is ImageGrid.OutsideSections },
                )
            },
            form = form,
            sectionForm = sectionForm,
            isTrashed = state.isTrashed,
            canMoveToSection = state.hasSections(changes),
            section = sectionId?.let { SectionHeader(it, state.section?.name, state.section?.imageCount?.toCount()) },
            grid = state.grid,
        )
    }

    private fun body(state: State, live: LiveListState<ServerImage, ListFailure>, changes: ChangedContent): CollectionBody {
        val paging = live.paging
        val images = changes.applyTo(paging.items, state.grid)
        val sections = state.sectionGrid(changes, images.isEmpty(), live)
        // The cards go above the images: images that came first would jump down.
        val isWaiting = state.grid is ImageGrid.OutsideSections && state.sections.isNullOrEmpty() &&
            !state.areSectionsNew && !state.haveSectionsFailed
        return when {
            id in changes.gone -> CollectionBody.Gone
            sectionId in changes.gone -> CollectionBody.SectionGone
            images.isNotEmpty() && (live.isRestoring || isWaiting) -> CollectionBody.Loading
            images.isNotEmpty() || sections != null -> CollectionBody.Content(
                tiles = images.map { it.toTile(interactor.previewUrl(it.id)) },
                paging = if (images.isEmpty()) PagingState<Nothing, Nothing>() else paging,
                isRefreshing = live.isRefreshing,
                // Without images the place below the cards says it.
                hasRefreshFailed = images.isNotEmpty() && live.unseenFailure.let { it != null && it != ListFailure.SessionExpired },
                contactTimes = live.contactTimes,
                sections = sections,
            )
            isWaiting && paging.refreshFailure == null && !live.isRefreshing -> CollectionBody.Loading
            paging.endReached || live.isRefreshing -> CollectionBody.Empty(live.isRefreshing)
            // The host leads away from an ended session.
            paging.refreshFailure == ListFailure.SessionExpired || paging.refreshFailure == null -> CollectionBody.Loading
            else -> CollectionBody.Failure(isAllowed = paging.refreshFailure != ListFailure.NotAllowed)
        }
    }

    /** `null` when there is nothing to show above the images. */
    private fun State.sectionGrid(
        changes: ChangedContent,
        isEmpty: Boolean,
        live: LiveListState<ServerImage, ListFailure>,
    ): SectionGrid? {
        if (grid !is ImageGrid.OutsideSections) return null
        val collection = entry as? CollectionEntry.Collection
        val cards = sections.orEmpty().filter { it.id !in changes.gone }
        val hasFailed = sections.isNullOrEmpty() && !areSectionsNew && haveSectionsFailed && (collection?.sectionCount ?: 0) > 0
        if (cards.isEmpty() && !hasFailed) return null
        return SectionGrid(
            cards = cards.map { section ->
                SectionCard(
                    section.id,
                    section.name,
                    section.imageCount.toCount(),
                    section.newestImage?.takeIf { it !in changes.gone }?.let(interactor::previewUrl),
                )
            },
            isOpen = areSectionsOpen,
            canChange = canEdit,
            hasFailed = hasFailed,
            outside = when {
                !isEmpty -> OutsideSections.Images
                live.paging.refreshFailure == ListFailure.NotAllowed -> OutsideSections.NotAllowed
                live.paging.refreshFailure != null -> OutsideSections.Failed
                !live.paging.endReached -> OutsideSections.Loading
                collection?.imageCount == 0L -> OutsideSections.Empty
                else -> OutsideSections.AllSorted
            },
            imagesOutside = collection?.imagesOutsideSections?.toCount(),
        )
    }

    private fun Long.toCount() = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private fun CollectionEntry.toHeader() = CollectionHeader(
        name = (this as? CollectionEntry.Collection)?.name.orEmpty(),
        imageCount = imageCount.toCount(),
        description = (this as? CollectionEntry.Collection)?.description,
        sectionCount = (this as? CollectionEntry.Collection)?.sectionCount ?: 0,
        isHidden = (this as? CollectionEntry.Collection)?.isHidden == true,
    )

    private companion object {
        /** The last row the user saw: Android may close the app. */
        const val PLACE = "place"
        const val SECTIONS_OPEN = "sections-open"
    }
}
