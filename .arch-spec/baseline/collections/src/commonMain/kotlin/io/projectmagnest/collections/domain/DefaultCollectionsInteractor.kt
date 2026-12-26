package io.projectmagnest.collections.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * Production [CollectionsInteractor]. Scaffolded with a local, empty summary so the feature runs end to
 * end before it has a data source; replace the body with the real read (a repository or service injected
 * through the constructor) and map its failures onto [CollectionsResult].
 *
 * Main-safe: it moves its own work to [DispatcherProvider.io], so callers never pick a dispatcher. Let
 * `CancellationException` propagate — catch only the failures you can classify.
 *
 * The class is public because the app's graph in `:shared` must see the contribution; the constructor is `internal`, so
 * only the graph creates it and everybody else depends on [CollectionsInteractor].
 */
@Inject
@ContributesBinding(AppScope::class)
class DefaultCollectionsInteractor internal constructor(
    private val dispatchers: DispatcherProvider,
) : CollectionsInteractor {

    private val logTag = logTag()

    override suspend fun loadSummary(): CollectionsResult = withContext(dispatchers.io) {
        Reporter.debug("loadSummary", where = logTag)
        CollectionsResult.Success(CollectionsSummary(itemCount = 0))
    }
}
