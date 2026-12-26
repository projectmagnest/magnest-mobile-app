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

/**
 * @param isPulled the last load was asked for by pulling the list down.
 * @param isNoticeSeen the user closed the message about the last failed reload.
 * @param contact `null` until it is known.
 */
data class LiveListState<out T, out F>(
    val paging: PagingState<T, F> = PagingState(),
    val isPulled: Boolean = false,
    val isNoticeSeen: Boolean = false,
    val contact: ServerContact? = null,
) {
    /** Only what the user asked for shows an indicator. */
    val isRefreshing: Boolean get() = isPulled && paging.isRefreshing

    /** Worth a message: what is shown may be out of date although the server is reached. That it is lost, the host says. */
    val unseenFailure: F? get() = paging.refreshFailure.takeIf { !isNoticeSeen && contact?.isLost != true }

    /** Changes when the server is reached again: previews that are missing are worth another try. */
    val contactTimes: Int get() = contact?.times ?: 0
}

/**
 * A paged list of the server that is loaded again every time the server is reached again (MOB-CONN-8). A user who is further down than the
 * list would reach afterwards keeps their place: the reload waits until they come back up.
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
    private data class Flags(val isPulled: Boolean = false, val isNoticeSeen: Boolean = false, val contact: ServerContact? = null)

    private val flags = MutableStateFlow(Flags())
    private val pager = Pager(scope, config, source, itemKey)

    private var lastVisibleIndex = 0
    private var isReloadWaiting = false

    val state: StateFlow<LiveListState<T, F>> = combine(flags, pager.state, ::toState)
        .stateIn(scope, SharingStarted.Eagerly, toState(flags.value, pager.state.value))

    private fun toState(flags: Flags, paging: PagingState<T, F>) =
        LiveListState(paging, flags.isPulled, flags.isNoticeSeen, flags.contact)

    /** Loads the list of [key]. An equal key does nothing. */
    fun show(key: K) = pager.submitKey(key)

    /** Another list follows, or none: what the user did to this one no longer counts. */
    fun leave() {
        flags.update { Flags(contact = it.contact) }
        lastVisibleIndex = 0
        isReloadWaiting = false
    }

    fun onContact(contact: ServerContact) {
        val before = flags.value.contact
        flags.update { it.copy(contact = contact) }
        if (before != null && contact.times > before.times) reload()
    }

    private fun reload() {
        isReloadWaiting = !staysInPlace(lastVisibleIndex)
        if (isReloadWaiting) {
            pager.retry()
        } else {
            flags.update { it.copy(isPulled = false, isNoticeSeen = false) }
            pager.refresh()
        }
    }

    private fun staysInPlace(index: Int) = index < maxOf(config.pageSize, rowsBesides())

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
        if (isReloadWaiting && staysInPlace(index)) reload()
        pager.onLastVisibleIndex(index)
    }
}
