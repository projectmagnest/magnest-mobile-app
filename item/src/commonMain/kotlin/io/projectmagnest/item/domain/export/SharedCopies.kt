package io.projectmagnest.item.domain.export

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.files.local.CacheFolder
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.security.secureRandomBytes
import io.projectmagnest.libcommon.startup.StartupTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/**
 * Copies for other apps, `shared-images/<when>-<random>/<name>` in the cache folder: the only folder of Magnest another app can be let into.
 * Nobody tells when the other app has read its copy, so each stays for an hour; a sign-out deletes all of them.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class SharedCopies internal constructor(
    private val auth: AuthManager,
    private val cache: CacheFolder,
    private val dispatchers: DispatcherProvider,
    @param:ContentScope private val scope: CoroutineScope,
) : StartupTask {

    private val logTag = logTag()
    private val disk = SystemFileSystem
    private val guard = Mutex()
    private val folder get() = Path(cache.path, "shared-images")

    /** Settable for tests. */
    internal var now: () -> Long = { Clock.System.now().toEpochMilliseconds() }

    override fun start() {
        scope.launch {
            var before: SessionOwner? = null
            auth.authState.filter { it != AuthState.Initializing }.map { it.owner }.distinctUntilChanged().collect { owner ->
                // After a start the app that got a copy may still be reading it.
                val isSame = owner != null && (before == null || before == owner)
                before = owner
                guard.withLock { withContext(dispatchers.io) { clean(onlyOld = isSame) } }
            }
        }
    }

    /** Main-safe. Throws an [IOException] when there is no room. */
    suspend fun add(file: Path, fileName: String): Path = guard.withLock {
        withContext(dispatchers.io) {
            clean(onlyOld = true)
            val place = Path(folder, "${now()}-${secureRandomBytes(RANDOM_BYTES).toHexString()}")
            val copy = Path(place, fileName)
            var isDone = false
            try {
                disk.createDirectories(place)
                disk.source(file).buffered().use { source -> disk.sink(copy).buffered().use { it.transferFrom(source) } }
                isDone = true
                copy
            } finally {
                if (!isDone) delete(place)
            }
        }
    }

    private fun clean(onlyOld: Boolean) = try {
        val limit = now() - KEPT.inWholeMilliseconds
        names(folder).filter { !onlyOld || (it.substringBefore('-').toLongOrNull() ?: 0) < limit }.forEach { delete(Path(folder, it)) }
    } catch (e: IOException) {
        Reporter.warn("shared copies could not be deleted", where = logTag, exception = e)
    }

    private fun delete(place: Path) {
        names(place).forEach { disk.delete(Path(place, it), mustExist = false) }
        disk.delete(place, mustExist = false)
    }

    private fun names(path: Path) = if (disk.exists(path)) disk.list(path).map { it.name } else emptyList()

    private companion object {
        val KEPT = 1.hours
        const val RANDOM_BYTES = 8
    }
}
