package io.projectmagnest.saving.ui.sheet

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.saving.ui.SaveInto
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.saving.domain.choices.CollectionName
import io.projectmagnest.saving.domain.choices.NameProblem
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.saving.ui.crop.CropIntents
import io.projectmagnest.saving.ui.crop.CropPage
import io.projectmagnest.uploadqueue.SaveQuality

/** Why an image cannot be saved (MOB-IMG-9). */
sealed interface ImageProblem {
    /** The phone found it. */
    data class Local(val refusal: Refusal) : ImageProblem

    /** Larger than the server takes; both such as "74 MB". */
    data class FileTooLarge(val size: String, val limit: String) : ImageProblem

    /** Both in megapixels. */
    data class TooManyPixels(val megapixels: Long, val limit: Long) : ImageProblem
}

/** One shared image in the sheet. */
sealed interface SheetImage {
    /** It is being copied into the app. */
    data object Preparing : SheetImage

    /**
     * @param path of the copy on the phone.
     * @param width `null` when this phone cannot read the size.
     * @param size such as "3.1 MB".
     * @param screenshot `null` for an ordinary image.
     * @param crop the part that will be saved; `null`: all of it.
     * @param needsCheck a screenshot whose picture was not found, and nobody has looked at it yet. It never stops saving.
     * @param canCrop not an image that moves, or that this phone cannot read.
     */
    data class Ready(
        val path: String,
        val width: Int?,
        val height: Int?,
        val size: String,
        val screenshot: Screenshot? = null,
        val crop: CropRect? = null,
        val canCrop: Boolean = false,
        val needsCheck: Boolean = false,
    ) : SheetImage

    /** @param path `null` when there is nothing to show. */
    data class Refused(val problem: ImageProblem, val path: String? = null) : SheetImage
}

/** @param id `null` for Unsorted, which has no name of its own. */
data class CollectionRow(val id: String?, val name: String?, val isSelected: Boolean)

/** The field for a new collection. */
data class NewCollectionField(val name: String, val problem: NewCollectionProblem? = null)

sealed interface NewCollectionProblem {
    data class Name(val problem: NameProblem) : NewCollectionProblem

    /** The server did not answer. */
    data object NoAnswer : NewCollectionProblem
}

/**
 * @param search `null`: there are few enough to see them all.
 * @param newCollection `null`: the user has not asked for one.
 * @param canCreate a new one needs the server.
 */
data class CollectionPicker(
    val rows: List<CollectionRow> = listOf(CollectionRow(null, null, isSelected = true)),
    val search: String? = null,
    val newCollection: NewCollectionField? = null,
    val canCreate: Boolean = true,
) {
    companion object {
        /** Above this many the list gets a search field (EXT-IMG-2). */
        const val SEARCH_ABOVE = 10
    }
}

/** @param maxSide in pixels, with [compression] in percent; `null` until the server has told them. */
data class QualityChoice(val quality: SaveQuality, val canChoose: Boolean, val maxSide: Int?, val compression: Int?)

/** Why the images will wait in the queue. */
enum class WaitingNote { SERVER_UNREACHABLE, SIGNED_OUT }

sealed interface SaveSheetUxState {
    /** Nothing is drawn: the next moment shows whether the sheet or the crop screen comes first. */
    data object Opening : SaveSheetUxState

    /** The stored session is being read: a moment after a cold start. */
    data object Loading : SaveSheetUxState

    /** There is no server to save to. The images are not kept. */
    data object NotConnected : SaveSheetUxState

    /**
     * @param images in the order they were shared, without those the user removed.
     * @param places of the [images] in the share: what the intents about one image expect.
     * @param isSaving after "Save", while images are still copied or the new collection is created.
     * @param isPhoneFull "Save" failed, because the images do not fit on the phone.
     */
    data class Images(
        val images: List<SheetImage>,
        val places: List<Int> = images.indices.toList(),
        val collections: CollectionPicker = CollectionPicker(),
        val quality: QualityChoice = QualityChoice(SaveQuality.COMPRESSED, canChoose = true, maxSide = null, compression = null),
        val waiting: WaitingNote? = null,
        val hasHeic: Boolean = false,
        val hasAnimated: Boolean = false,
        val isSaving: Boolean = false,
        val isPhoneFull: Boolean = false,
    ) : SaveSheetUxState {
        val refused: List<SheetImage.Refused> get() = images.filterIsInstance<SheetImage.Refused>()

        /** Those still being copied count until the opposite is known. */
        val savable: Int get() = images.size - refused.size

        /** Then the sheet offers only "Close" (MOB-IMG-9). */
        val isNothingToSave: Boolean get() = savable == 0
    }

    /** The crop screen covers everything. @param current the page on the screen. */
    data class Cropping(val pages: List<CropPage>, val current: Int) : SaveSheetUxState

    /** The sheet is gone, and a short message says what happens (MOB-IMG-8). @param collection `null` for Unsorted. */
    data class Saved(val count: Int, val collection: String?) : SaveSheetUxState
}

interface SaveSheetViewModelContract : CropIntents {

    interface UiCallbacks {
        fun close()
        fun connect()
        fun seeUploads()

        /** Asks whether the app may show notifications, and reports back with [onNotificationsAnswered]. */
        fun askForNotifications()
    }

    val uiState: StateFlow<SaveSheetUxState>
    var uiCallbacks: UiCallbacks?

    /** The images the window was opened with. Called again after a rotation, which changes nothing. */
    fun onImagesShared(addresses: List<String>, into: SaveInto? = null)

    fun onSearchChange(text: String)

    /** @param id `null` for Unsorted. */
    fun onCollectionPicked(id: String?)
    fun onNewCollection()

    /** At most [CollectionName.MAX_LENGTH] characters are taken. */
    fun onNewCollectionNameChange(name: String)
    fun onNewCollectionDismissed()
    fun onQualityPicked(quality: SaveQuality)

    /** Opens the crop screen. @param place of the image in the share. */
    fun onCrop(place: Int)
    fun onUndoCrop(place: Int)

    /** Takes one image out of a batch. */
    fun onRemove(place: Int)
    fun onSave()

    /** Cancel, Close, a tap beside the sheet and "back": nothing is saved and nothing stays on the phone. */
    fun onCancel()
    fun onConnect()
    fun onSeeUploads()
    fun onNotificationsAnswered()
}
