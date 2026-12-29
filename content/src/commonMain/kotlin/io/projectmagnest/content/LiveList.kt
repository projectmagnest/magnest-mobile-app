package io.projectmagnest.content

import io.projectmagnest.libcommon.paging.PageSource
import io.projectmagnest.libcommon.paging.Pager
import io.projectmagnest.libcommon.paging.PagingConfig
import io.projectmagnest.libcommon.paging.PagingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @param isPulled the last load was asked for by pulling the list down.
 * @param isNoticeSeen the user closed the message about the last failed reload.
 * @param contact `null` until it is known.
 * @param isRestoring the rows up to the user's old place are not all here yet, see [LiveList.restore].
 */
data class LiveListState<out T, out F>(
    val paging: PagingState<T, F> = PagingState(),
    val isPulled: Boolean = false,
    val isNoticeSeen: Boolean = false,
    val contact: ServerContact? = null,
    val isRestoring: Boolean = false,
) {
    /** Only what the user asked for shows an indicator. */
    val isRefreshing: Boolean get() = isPulled && paging.isRefreshing

    /** Worth a message: what is shown may be out of date although the server is reached. That it is lost, the host says. */
    val unseenFailure: F? get() = paging.refreshFailure.takeIf { !isNoticeSeen && contact?.isLost != true }

    /** Changes when the server is reached again: previews that are missing are worth another try. */
    val contactTimes: Int get() = contact?.times ?: 0
}

/**
 * A paged list of the server that is loaded again every time the server is reached again (MOB-CONN-8), and after a change ([reload]). A
 * user who is further down keeps their place: the list is loaded again as far as they are and replaced in one go. Only beyond
 * [MAX_RELOADED] rows the reload waits until they come back up, unless the old rows must not stay ([replace]).
 *
 * Call everything from [scope]'s dispatcher, like [Pager].
 *
 * @param rowsBesides how many rows the screen can show without the server.
 */
class LiveList<K : Any, T : Any, F : Any>(
    scope: CoroutineScope,
    private val config: PagingConfig,
    source: PageSource<K, String, T, F>,
    itemKey: (T) -> Any,
    private val rowsBesides: () -> Int = { 0 },
) {
    /** What is still loaded from before [replace]. */
    private enum class OldRows { Fine, StayForNow, Dropped }

    private data class Flags(
        val isPulled: Boolean = false,
        val isNoticeSeen: Boolean = false,
        val contact: ServerContact? = null,
        val oldRows: OldRows = OldRows.Fine,
    )

    private val flags = MutableStateFlow(Flags())
    private val pager = Pager(scope, config, source, itemKey)

    private var lastVisibleIndex = 0
    private var isReloadWaiting = false

    /** The place that is being restored, until it is there. */
    private var wanted: Int? = null
    private var isShown = false

    val state: StateFlow<LiveListState<T, F>> = combine(flags, pager.state, ::toState)
        .stateIn(scope, SharingStarted.Eagerly, toState(flags.value, pager.state.value))

    private fun toState(flags: Flags, paging: PagingState<T, F>) =
        LiveListState(
            // Without its rows it is not a list that was loaded to its end: that would look like an empty one.
            if (flags.hides(paging)) paging.copy(items = emptyList(), endReached = false) else paging,
            flags.isPulled,
            flags.isNoticeSeen,
            flags.contact,
            isRestoring = wanted.let {
                it != null && !has(it, paging)
            },
        )

    private fun Flags.hides(paging: PagingState<T, F>) =
        oldRows == OldRows.Dropped || (oldRows == OldRows.StayForNow && paging.refreshFailure != null)

    private fun has(index: Int, paging: PagingState<T, F>) =
        maxOf(paging.items.size, rowsBesides()) > index || paging.endReached || paging.appendFailure != null

    init {
        scope.launch {
            pager.state.collect { paging ->
                onLoaded(paging)
                val index = wanted ?: return@collect
                if (has(index, paging)) wanted = null else pager.onLastVisibleIndex(index)
            }
        }
    }

    private fun onLoaded(paging: PagingState<T, F>) {
        if (flags.value.oldRows == OldRows.Fine || paging.isRefreshing) return
        flags.update { it.copy(oldRows = if (paging.refreshFailure == null) OldRows.Fine else OldRows.Dropped) }
    }

    /**
     * Android closed the app while the user was at [index]: loads until that row is there. Call it before the first [show]. The screen
     * waits while [LiveListState.isRestoring]; a shorter list would forget the place.
     */
    fun restore(index: Int) {
        wanted = index.coerceAtMost(MAX_RELOADED - 1)
        lastVisibleIndex = index
    }

    /** Loads the list of [key]. An equal key does nothing. */
    fun show(key: K) {
        isShown = true
        pager.submitKey(key)
    }

    /** Another list follows, or none: what the user did to this one no longer counts. */
    fun leave() {
        flags.update { Flags(contact = it.contact) }
        if (!isShown) return
        wanted = null
        lastVisibleIndex = 0
        isReloadWaiting = false
    }

    fun onContact(contact: ServerContact) {
        val before = flags.value.contact
        flags.update { it.copy(contact = contact) }
        if (before != null && contact.times > before.times) reload()
    }

    /** Something in the list changed on the server. Does nothing before the first [show]. */
    fun reload() {
        val rows = lastVisibleIndex.coerceAtMost(pager.state.value.items.lastIndex) + 1
        isReloadWaiting = rows > MAX_RELOADED && flags.value.oldRows == OldRows.Fine
        if (isReloadWaiting) {
            pager.retry()
        } else {
            flags.update { it.copy(isPulled = false, isNoticeSeen = false) }
            pager.reloadInPlace(maxOf(rows, wanted?.plus(1) ?: 0))
        }
    }

    /**
     * The list may contain what must no longer be shown, and only the server knows what. Loads it again as far as the user is, however far
     * that is. The old rows stay until then, so nothing jumps; if the server does not answer, they go. Does nothing before the first [show].
     */
    fun replace() {
        if (!isShown) return
        flags.update { if (it.oldRows == OldRows.Dropped) it else it.copy(oldRows = OldRows.StayForNow) }
        reload()
    }

    /** The user pulled the list down. */
    fun refresh() {
        isReloadWaiting = false
        flags.update { it.copy(isPulled = true, isNoticeSeen = false) }
        pager.refresh()
    }

    fun retry() {
        flags.update { it.copy(isPulled = false, isNoticeSeen = false) }
        pager.retry()
    }

    fun dismissNotice() = flags.update { it.copy(isNoticeSeen = true) }

    fun onLastVisibleIndex(index: Int) {
        lastVisibleIndex = index
        if (isReloadWaiting && index < MAX_RELOADED) reload()
        pager.onLastVisibleIndex(index)
    }

    private companion object {
        /** Further down, more requests would take too long. A restored grid then starts at the last row that was loaded again. */
        const val MAX_RELOADED = 1000
    }
}
