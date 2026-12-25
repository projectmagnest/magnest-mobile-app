package io.projectmagnest.saving.ui.sheet

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.saving.domain.draft.Refusal

/** One shared image in the sheet. */
sealed interface SheetImage {
    /** It is being copied into the app. */
    data object Preparing : SheetImage

    /**
     * @param path of the copy on the phone.
     * @param width `null` when this phone cannot read the size.
     * @param size such as "3.1 MB".
     */
    data class Ready(val path: String, val width: Int?, val height: Int?, val size: String) : SheetImage

    data class Refused(val reason: Refusal) : SheetImage
}

sealed interface SaveSheetUxState {
    /** The stored session is being read: a moment after a cold start. */
    data object Loading : SaveSheetUxState

    /** There is no server to save to. The images are not kept. */
    data object NotConnected : SaveSheetUxState

    /** @param images in the order they were shared. */
    data class Images(val images: List<SheetImage>) : SaveSheetUxState {
        val refused: List<SheetImage.Refused> get() = images.filterIsInstance<SheetImage.Refused>()

        /** Then the sheet offers only "Close" (MOB-IMG-9). */
        val isNothingToSave: Boolean get() = refused.size == images.size
    }
}

interface SaveSheetViewModelContract {

    interface UiCallbacks {
        fun close()
        fun connect()
    }

    val uiState: StateFlow<SaveSheetUxState>
    var uiCallbacks: UiCallbacks?

    /** The images the window was opened with. Called again after a rotation, which changes nothing. */
    fun onImagesShared(addresses: List<String>)

    /** Cancel, Close, a tap beside the sheet and "back": nothing is saved and nothing stays on the phone. */
    fun onCancel()
    fun onConnect()
}
