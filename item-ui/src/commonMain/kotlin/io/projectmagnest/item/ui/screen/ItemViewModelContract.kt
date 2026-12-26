package io.projectmagnest.item.ui.screen

import io.projectmagnest.item.domain.export.SharedImage
import io.projectmagnest.item.domain.export.SaveFormat
import kotlin.time.Instant
import io.projectmagnest.content.ScreenshotOf
import io.projectmagnest.content.TextField
import io.projectmagnest.content.GridPlace
import kotlinx.coroutines.flow.StateFlow

/** Where the user came from. */
sealed interface ItemOrigin {
    data object Library : ItemOrigin
    data object Unsorted : ItemOrigin

    /** @param name `null` until it is known. */
    data class Collection(val name: String?) : ItemOrigin

    /** One image on its own, such as from the upload queue. */
    data object Nowhere : ItemOrigin
}

/** The image as the server stores it, for zooming in and for moving images. */
sealed interface ItemFile {
    data object Loading : ItemFile
    data class Ready(val path: String, val isAnimated: Boolean) : ItemFile

    /** The preview stays. */
    data object Failed : ItemFile
}

/**
 * @param width in pixels, 0 while it is not known; the same for [height].
 * @param file only for the image the user is on, and only once it is needed.
 * @param isGone deleted on the server while the user was looking at it.
 */
data class ItemPage(
    val id: String,
    val smallUrl: String?,
    val mediumUrl: String?,
    val title: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val file: ItemFile? = null,
    val isGone: Boolean = false,
)

/**
 * What an image is about (MOB-LIB-8), as far as it is known: the grid knows less than the server.
 *
 * @param collections the names of those it is in; empty for an unsorted one, `null` while that is not known.
 * @param format its name, such as "WebP".
 */
data class ItemAbout(
    val savedAt: Instant,
    val width: Int,
    val height: Int,
    val title: String? = null,
    val description: String? = null,
    val collections: List<String>? = null,
    val format: String? = null,
    val isCompressed: Boolean = false,
    val bytes: Long? = null,
    val sourceUrl: String? = null,
    val screenshot: ScreenshotOf? = null,
)

/**
 * The question in which format the image goes to the phone (MOB-LIB-10).
 *
 * @param name of the file, without its ending.
 * @param formats those that make sense: not the one the file has already, and a moving image only as it is.
 */
data class ItemSaveChoice(val name: String, val formats: List<SaveFormat>, val selected: SaveFormat)

/**
 * A text the user can change.
 *
 * @param isSaved confirmed for a moment.
 * @param theirs the text somebody else saved meanwhile, when the user has to choose.
 */
data class ItemText(val text: String, val isTooLong: Boolean = false, val isSaved: Boolean = false, val theirs: String? = null)

/** @param isEnabled the server is reached, and what it has is known. A text that is not saved yet can always be changed. */
data class ItemTexts(
    val title: ItemText,
    val description: ItemText,
    val isEnabled: Boolean,
    val isSaving: Boolean = false,
    val problem: TextsProblem? = null,
)

/** The user closed the details and their texts are not saved yet. */
sealed interface ItemLeaving {
    data object Saving : ItemLeaving

    /** Keep editing, or give the texts up? */
    data class Question(val problem: TextsProblem) : ItemLeaving
}

/** Why the details may be incomplete or old. */
enum class ItemHint {
    Loading,
    NoConnection,
    NotAllowed,
}

/**
 * @param pages the images one can swipe to, never empty.
 * @param currentId the page the user is on.
 * @param place "12 of 48", as far as it is known.
 * @param about the current image; `null` when nothing is known of it, or it is gone.
 * @param areDetailsOpen the sheet with everything about the image.
 * @param texts what can be changed; `null` while the server has not said what it is.
 * @param saveChoice the open sheet "Save to phone".
 * @param isPreparingShare the file is on its way to the phone.
 * @param toShare ready for the phone's share menu, see [ItemViewModelContract.onShareOpened].
 * @param areBarsShown a tap on the image hides them.
 * @param contactTimes changes when the server is reached again: what is missing is worth another try.
 */
data class ItemUxState(
    val pages: List<ItemPage>,
    val currentId: String,
    val origin: ItemOrigin,
    val place: GridPlace? = null,
    val about: ItemAbout? = null,
    val hint: ItemHint? = null,
    val areDetailsOpen: Boolean = false,
    val texts: ItemTexts? = null,
    val leaving: ItemLeaving? = null,
    val saveChoice: ItemSaveChoice? = null,
    val isPreparingShare: Boolean = false,
    val toShare: SharedImage? = null,
    val areBarsShown: Boolean = true,
    val contactTimes: Int = 0,
) {
    val currentIndex: Int get() = pages.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
}

interface ItemViewModelContract {
    val uiState: StateFlow<ItemUxState>

    /** The user swiped to this image. */
    fun onShown(id: String)
    fun onImageTapped()

    /** The user zoomed in further than the preview is sharp. */
    fun onDetailWanted(id: String)
    fun onDetailsOpened()
    fun onDetailsClosed()

    fun onTextChanged(field: TextField, text: String)

    /** The user went on to something else: the text is saved. */
    fun onTextLeft()
    fun onTextsRetry()
    fun onConflictSolved(field: TextField, keepMine: Boolean)
    fun onRestoreAndSave()
    fun onKeepEditing()
    fun onTextsDiscarded()
    fun onShare()

    /** The share menu was opened: once is enough. */
    fun onShareOpened()
    fun onSaveOpened()
    fun onSaveFormatChosen(format: SaveFormat)
    fun onSaveConfirmed()
    fun onSaveClosed()
    fun onRetry()
}
