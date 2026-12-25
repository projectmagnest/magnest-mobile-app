package io.projectmagnest.saving.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.domain.draft.Drafts

/** What the sheet needs to take in shared images. */
interface SavingInteractor {

    /**
     * Whether there is a server and a user to save for. A session that ended on its own counts: the images wait until the user has signed
     * in again. Waits while the stored session is being read.
     */
    suspend fun isConnected(): Boolean

    /** See [Drafts]. */
    fun newDraft(): String
    suspend fun copy(draft: String, index: Int, address: String): DraftResult
    fun discard(draft: String)
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultSavingInteractor internal constructor(
    private val auth: AuthManager,
    private val drafts: Drafts,
) : SavingInteractor {

    override suspend fun isConnected(): Boolean = when (val state = auth.authState.first { it != AuthState.Initializing }) {
        is AuthState.Unauthenticated -> state.serverId != null && state.isEnded
        else -> true
    }

    override fun newDraft(): String = drafts.new()

    override suspend fun copy(draft: String, index: Int, address: String): DraftResult = drafts.copy(draft, index, address)

    override fun discard(draft: String) = drafts.discard(draft)
}
