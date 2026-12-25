package io.projectmagnest.network.log

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.network.di.NetworkScope

/**
 * The live HTTP logging policy: read by every client's logger **on each message**, written by whatever
 * diagnostics UI the app has (a debug menu).
 *
 * [policy] starts at the defaults rather than at `null` (the exception KERNEL-18 allows for a flow that only
 * renders): the defaults (off, 512 KB) are exactly what a never-configured device should do, so the moment before
 * the disk read lands needs no special state.
 */
@Inject
@SingleIn(AppScope::class)
class HttpLogSettingsRepository internal constructor(
    private val store: HttpLogSettingsStore,
    build: AppBuild,
    @param:NetworkScope private val scope: CoroutineScope,
) {

    private val logTag = logTag()

    private val mPolicy = MutableStateFlow(HttpLogPolicy())
    val policy: StateFlow<HttpLogPolicy> = mPolicy.asStateFlow()

    /**
     * Whether full HTTP logging can be turned on at all. Release builds install no HTTP logging (and the
     * Reporter prints nothing locally), so a diagnostics UI should show the switch disabled there.
     */
    val isAvailable: Boolean = build.isDebug

    init {
        scope.launch {
            val loaded = store.read()
            mPolicy.value = loaded
            Reporter.debug("HTTP log policy loaded: $loaded", where = logTag)
        }
    }

    /** Applies at once (the next logged message obeys it) and persists. */
    suspend fun setPrintFullBodies(enabled: Boolean) = persist { it.copy(printFullBodies = enabled) }

    /** Applies at once and persists. */
    suspend fun setLimit(limit: HttpLogLimit) = persist { it.copy(limit = limit) }

    private suspend fun persist(transform: (HttpLogPolicy) -> HttpLogPolicy) {
        mPolicy.update(transform)
        val updated = mPolicy.value
        store.write(updated)
        Reporter.debug("HTTP log policy set: $updated", where = logTag)
    }
}
