package io.projectmagnest.collections.ui.collection

import io.projectmagnest.content.ImageGrid
import io.projectmagnest.editing.SectionChooser
import io.projectmagnest.editing.SectionChooserIntents
import io.projectmagnest.editing.SelectionContract
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.collections.ui.form.CollectionForm
import io.projectmagnest.collections.ui.form.CollectionFormIntents
import io.projectmagnest.collections.ui.form.SectionForm
import io.projectmagnest.collections.ui.form.SectionFormIntents
import kotlinx.coroutines.flow.StateFlow

/** What is known about the collection itself. For Unsorted only the number counts. */
data class CollectionHeader(
    val name: String,
    val imageCount: Int,
    val description: String?,
    val sectionCount: Int = 0,
    val isHidden: Boolean = false,
)

/** The page shows one section of the collection. Name and number are `null` until they are known. */
data class SectionHeader(val id: String, val name: String? = null, val imageCount: Int? = null)

data class SectionCard(val id: String, val name: String, val imageCount: Int, val previewUrl: String?)

/** Where the images are that are in no section: below the cards. */
enum class OutsideSections {
    Images,

    /** Every image is in a section. */
    AllSorted,

    /** The whole collection has no images. */
    Empty,
    Loading,

    /** They need the server, and it does not answer. */
    Failed,

    /** This phone was connected without the permission. */
    NotAllowed,
}

/**
 * The sections of the collection, above its other images (CORE-SEC-1, 2).
 *
 * @param canChange see [CollectionMenu.canChange].
 * @param isOpen all of them are shown, not only the first rows.
 * @param hasFailed there are sections, but they could not be loaded.
 * @param imagesOutside `null` until it is known.
 */
data class SectionGrid(
    val cards: List<SectionCard>,
    val isOpen: Boolean = false,
    val canChange: Boolean = true,
    val hasFailed: Boolean = false,
    val outside: OutsideSections = OutsideSections.Images,
    val imagesOutside: Int? = null,
)

sealed interface CollectionBody {
    data object Loading : CollectionBody

    /** @param isAllowed `false`: this phone was connected without the permission to look at collections. */
    data class Failure(val isAllowed: Boolean = true) : CollectionBody

    /** The collection was deleted meanwhile. */
    data object Gone : CollectionBody

    /** The section was deleted meanwhile. Its images are still in the collection. */
    data object SectionGone : CollectionBody

    data class Empty(val isRefreshing: Boolean = false) : CollectionBody

    /**
     * @param tiles the images; with [sections] only those in none of them.
     * @param sections `null`: the collection has none, or this is not the page of a collection.
     * @param paging for the footer only.
     * @param isRefreshing the user pulled the list down.
     * @param hasRefreshFailed what is shown may be out of date, although the server is reached.
     * @param contactTimes changes when the server is reached again: previews that are missing are worth another try.
     */
    data class Content(
        val tiles: List<ImageTile>,
        val paging: PagingState<*, *> = PagingState<Nothing, Nothing>(),
        val isRefreshing: Boolean = false,
        val hasRefreshFailed: Boolean = false,
        val contactTimes: Int = 0,
        val sections: SectionGrid? = null,
    ) : CollectionBody
}

/**
 * @param id `null` for Unsorted.
 * @param canMoveToSection the collection has sections.
 * @param section `null`: the page is that of the whole collection.
 * @param grid the images that are shown.
 * @param header of the collection. `null` until something is known, from the phone or the server.
 * @param menu what can be done here; `null` while there is nothing to do it with.
 * @param form for its name and description, while it is open.
 * @param isTrashed this phone just moved it to the trash: the screen closes.
 */
data class CollectionUxState(
    val id: String?,
    val header: CollectionHeader? = null,
    val body: CollectionBody = CollectionBody.Loading,
    val menu: CollectionMenu? = null,
    val form: CollectionForm? = null,
    val sectionForm: SectionForm? = null,
    val isTrashed: Boolean = false,
    val canMoveToSection: Boolean = false,
    val section: SectionHeader? = null,
    val grid: ImageGrid = ImageGrid.Unsorted,
)

/**
 * @param canChange `false`: the server is not reached.
 * @param canSelect there are images.
 * @param hasSections the server knows sections: a new one can be added.
 * @param isHidden from the library; `null`: the server does not know hiding.
 */
data class CollectionMenu(
    val canChange: Boolean,
    val canSelect: Boolean = true,
    val kind: PageKind = PageKind.Collection,
    val hasSections: Boolean = false,
    val isHidden: Boolean? = null,
)

/** [Unsorted] can neither be changed nor deleted. */
enum class PageKind { Unsorted, Collection, Section }

interface CollectionViewModelContract : CollectionFormIntents, SectionFormIntents {
    val uiState: StateFlow<CollectionUxState>

    /** Selecting several images, and what can be done with them. */
    val selection: SelectionContract

    /** The open sheet "Move to section" for the selected images; `null` while it is closed. */
    val sectionChooser: StateFlow<SectionChooser?>
    val sectionChooserIntents: SectionChooserIntents
    fun onMoveSelectedToSection()

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()

    /** All sections, or only the first rows. */
    fun onSectionsToggled()

    fun onEdit()

    fun onNewSection()

    /** @param id of the section on a card; `null` on the page of a section: that one. */
    fun onRenameSection(id: String? = null)

    /** Like [onMoveToTrash], for a section. @param id see [onRenameSection]. */
    fun onDeleteSection(id: String? = null)

    /** "Hide from library" or "Show in library". At once, like [onMoveToTrash]. */
    fun onHiddenChanged(isHidden: Boolean)

    /** At once, and it can be taken back: the app says so on every screen. A hidden collection asks first: [trashQuestion]. */
    fun onMoveToTrash()
    val trashQuestion: StateFlow<HiddenTrashQuestion?>
    val trashIntents: HiddenTrashIntents

    /** The user opens one of the images: called before the navigation. */
    fun onOpen()
    fun onLastVisibleIndex(index: Int)
}
