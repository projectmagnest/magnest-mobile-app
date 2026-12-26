package io.projectmagnest.item.ui.screen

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
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ServerImage
import io.projectmagnest.item.domain.ItemInteractor
import io.projectmagnest.item.ui.api.ItemRoutes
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
import kotlin.math.abs

/**
 * One image full screen, and swiping through the grid it was opened from (MOB-LIB-7).
 *
 * The images are those the grid showed at that moment, in that order. A reload of the grid does not change them, so nothing jumps under
 * the user's finger. At both ends the server says what follows, a few images ahead. A deleted image leaves once the user has moved on.
 */
@AssistedInject
class ItemViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: ItemInteractor,
) : BaseViewModel(),
    ItemViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(ItemViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): ItemViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): ItemViewModel
    }

    /**
     * @param ids in the order of the grid, the deleted ones included.
     * @param images what the grid knew.
     * @param details what the server said, for the images the user came near.
     * @param attempt counts the user's wishes to try again.
     */
    private data class State(
        val ids: List<String>,
        val currentId: String,
        val images: Map<String, ServerImage> = emptyMap(),
        val details: Map<String, ImageDetails> = emptyMap(),
        val collectionName: String? = null,
        val failure: ListFailure? = null,
        val contactTimes: Int = 0,
        val address: String? = null,
        val attempt: Int = 0,
        val areBarsShown: Boolean = true,
    ) : ViewModelState

    private data class Need(val currentId: String, val contactTimes: Int, val attempt: Int)

    private val grid: ImageGrid? = when (savedState.get<String>(ItemRoutes.ARG_IN)) {
        ItemRoutes.IN_LIBRARY -> ImageGrid.Library
        ItemRoutes.IN_UNSORTED -> ImageGrid.Unsorted
        ItemRoutes.IN_COLLECTION -> savedState.get<String>(ItemRoutes.ARG_COLLECTION)?.let(ImageGrid::Collection)
        else -> null
    }

    private val mState = MutableStateFlow(startState())

    override val uiState: StateFlow<ItemUxState> = combine(mState, interactor.gone, ::toUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUxState(mState.value, interactor.gone.value))

    private fun startState(): State {
        val id = savedState.get<String>(CURRENT) ?: savedState.get<String>(ItemRoutes.ARG_ID).orEmpty()
        val opened = grid?.let { interactor.takeOpened(it, id) } ?: return State(listOf(id), id)
        return State(opened.images.map { it.id }, id, opened.images.associateBy { it.id }, collectionName = opened.name)
    }

    init {
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(address = it?.address) } } }
        viewModelScope.launch { interactor.contact.collect { mState.upd { copy(contactTimes = it.times) } } }
        viewModelScope.launch {
            mState.map { Need(it.currentId, it.contactTimes, it.attempt) }.distinctUntilChanged().collectLatest { load(it.currentId) }
        }
    }

    /** Always asks again: the image may have been deleted or moved since. */
    private suspend fun load(id: String) {
        val result = interactor.details(id, grid)
        keep(result)
        mState.upd { copy(failure = (result as? ImageDetailsResult.Failed)?.failure) }
        if (grid == null || mState.value.failure.let { it != null && it != ListFailure.Gone }) return
        val ids = shownIds()
        val index = ids.indexOf(id)
        // A neighbour that is deleted leaves before the user gets there.
        listOf(index + 1, index - 1).mapNotNull(ids::getOrNull).filter {
            it !in mState.value.details
        }.forEach { keep(interactor.details(it, grid)) }
        extend(isForward = true)
        extend(isForward = false)
    }

    /** Asks for what follows the last image (or comes before the first), until enough lies ahead of the user. */
    private suspend fun extend(isForward: Boolean) {
        val passed = mutableSetOf<String>()
        while (true) {
            val ids = shownIds()
            val index = ids.indexOf(mState.value.currentId)
            if ((if (isForward) ids.lastIndex - index else index) >= AHEAD) return
            val fromEnd = if (isForward) ids.asReversed() else ids
            val edge = fromEnd.firstOrNull { it !in passed && it !in interactor.gone.value } ?: return
            val details = when (val result = interactor.details(edge, grid).also(::keep)) {
                is ImageDetailsResult.Loaded -> result.details
                is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) continue else return
            }
            if (details.place == null) {
                // It was taken out of this grid: the one before it knows how the grid goes on.
                passed += edge
                continue
            }
            val next = (if (isForward) details.nextId else details.previousId) ?: return
            // Known already: the grid was sorted anew. Going on would repeat images.
            if (next in mState.value.ids) return
            mState.upd { copy(ids = if (isForward) ids.toMutableList().apply { add(next) } else listOf(next) + ids) }
        }
    }

    private fun keep(result: ImageDetailsResult) {
        if (result !is ImageDetailsResult.Loaded) return
        val details = result.details
        mState.upd { copy(details = this.details + (details.image.id to details)) }
    }

    private fun shownIds() = mState.value.shownIds(interactor.gone.value)

    private fun State.shownIds(gone: Set<String>) = ids.filter { it == currentId || it !in gone }

    override fun onShown(id: String) {
        if (id == mState.value.currentId) return
        savedState[CURRENT] = id
        mState.upd { copy(currentId = id, failure = null) }
    }

    override fun onImageTapped() = mState.upd { copy(areBarsShown = !areBarsShown) }

    override fun onRetry() {
        interactor.findServer()
        mState.upd { copy(attempt = attempt + 1) }
    }

    private fun toUxState(state: State, gone: Set<String>): ItemUxState {
        val ids = state.shownIds(gone)
        return ItemUxState(
            pages = ids.map { id ->
                ItemPage(
                    id = id,
                    smallUrl = interactor.smallUrl(id),
                    mediumUrl = interactor.mediumUrl(id),
                    title = (state.details[id]?.image ?: state.images[id])?.title,
                    isGone = id in gone,
                )
            },
            currentId = state.currentId,
            origin = origin(state),
            place = place(state, ids),
            areBarsShown = state.areBarsShown,
            contactTimes = state.contactTimes + state.attempt,
            isAllowed = state.failure != ListFailure.NotAllowed,
        )
    }

    private fun origin(state: State): ItemOrigin = when (grid) {
        null -> ItemOrigin.Nowhere
        ImageGrid.Library -> ItemOrigin.Library
        ImageGrid.Unsorted -> ItemOrigin.Unsorted
        is ImageGrid.Collection ->
            ItemOrigin.Collection(state.collectionName ?: state.details.values.firstNotNullOfOrNull { it.collections[grid.id] })
    }

    /** What the server said about this image, or counted from the closest one it said something about: a swipe does not wait. */
    private fun place(state: State, ids: List<String>): GridPlace? {
        val index = ids.indexOf(state.currentId)
        val (closest, known) = ids.withIndex()
            .mapNotNull { (at, id) -> state.details[id]?.place?.let { at to it } }
            .minByOrNull { (at, _) -> abs(at - index) } ?: return null
        val number = known.number + index - closest
        return if (number in 1..known.count) known.copy(number = number) else null
    }

    private companion object {
        /** The image the user is on: Android may close the app. */
        const val CURRENT = "current"

        /** So many images are known in both directions before the user gets there. */
        const val AHEAD = 3
    }
}
