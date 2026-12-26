package io.projectmagnest.trash.domain

import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.TrashActions
import io.projectmagnest.content.TrashLists
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Instant

/** The only thing the trash ViewModels talk to. Nothing of the trash is kept on the phone. */
interface TrashInteractor : ContentSession, TrashLists, TrashActions {

    /** `outOfTrash` are the images and collections that left it since a list was loaded. */
    val changes: StateFlow<ChangedContent>

    fun now(): Instant

    /** Previews at the server's current address. Not to be stored (IMG-03). */
    fun smallPreviewUrl(imageId: String): String?
    fun mediumPreviewUrl(imageId: String): String?

    /** Of an image that is not in the trash itself. */
    fun libraryPreviewUrl(imageId: String): String?
}
