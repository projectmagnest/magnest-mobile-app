package io.projectmagnest.saving.domain

import kotlinx.coroutines.flow.Flow
import io.projectmagnest.saving.domain.choices.NewCollectionResult
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveServer
import io.projectmagnest.saving.domain.draft.DraftImage
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.uploadqueue.SaveQuality

/** What the sheet for shared images needs. */
interface SavingInteractor {

    /**
     * Whether there is a server and a user to save for. A session that ended on its own counts: the images wait until the user has signed
     * in again. Waits while the stored session is being read.
     */
    suspend fun isConnected(): Boolean

    /** See `Drafts`. */
    fun newDraft(): String
    suspend fun copy(draft: String, index: Int, address: String): DraftResult
    fun discard(draft: String)

    /** What is remembered comes first, then what the server says. */
    val choices: Flow<SaveChoices>

    val server: Flow<SaveServer>

    /** Asks the server for collections and rules. `false`: it gave no usable answer, and what is remembered stays. */
    suspend fun refresh(): Boolean

    /** @param name already checked with `CollectionName`. */
    suspend fun createCollection(name: String): NewCollectionResult

    /**
     * Hands the images over to the upload queue and remembers the choice for the next time. Once begun it ends, also when the sheet
     * closes. `false`: there is no room on the phone; nothing was saved and the draft is still there.
     *
     * @param collection `null` for Unsorted.
     */
    suspend fun save(draft: String, images: List<DraftImage>, collection: SaveCollection?, quality: SaveQuality): Boolean

    /** After a save. `true` only once in the life of the app: the caller asks then. */
    suspend fun shouldAskForNotifications(): Boolean
    fun onNotificationsAnswered()
}
