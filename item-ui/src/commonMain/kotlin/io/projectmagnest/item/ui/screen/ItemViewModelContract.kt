package io.projectmagnest.item.ui.screen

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
 * @param pages the images one can swipe to, never empty.
 * @param currentId the page the user is on.
 * @param place "12 of 48", as far as it is known.
 * @param areBarsShown a tap on the image hides them.
 * @param contactTimes changes when the server is reached again: what is missing is worth another try.
 * @param isAllowed `false`: the server refuses this phone, although it is signed in.
 */
data class ItemUxState(
    val pages: List<ItemPage>,
    val currentId: String,
    val origin: ItemOrigin,
    val place: GridPlace? = null,
    val areBarsShown: Boolean = true,
    val contactTimes: Int = 0,
    val isAllowed: Boolean = true,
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
    fun onRetry()
}
