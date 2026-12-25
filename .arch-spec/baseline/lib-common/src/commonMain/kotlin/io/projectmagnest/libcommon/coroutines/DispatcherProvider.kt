package io.projectmagnest.libcommon.coroutines

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Dispatcher seam. A suspend API that blocks (disk, crypto, parsing) switches to [io] / [default] itself, so
 * it is main-safe for every caller — and tests swap in a test dispatcher so the work stays deterministic.
 *
 * Inject this instead of referencing `Dispatchers.IO` directly in production code.
 */
interface DispatcherProvider {
    /** Blocking IO: disk, network sockets, crypto. */
    val io: CoroutineDispatcher

    /** CPU-bound work. */
    val default: CoroutineDispatcher
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultDispatcherProvider internal constructor() : DispatcherProvider {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
}
