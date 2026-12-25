package {{ROOT_PACKAGE}}.{{FEATURE_PKG}}.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import {{ROOT_PACKAGE}}.libcommon.coroutines.DispatcherProvider
import {{ROOT_PACKAGE}}.libcommon.logging.Reporter
import {{ROOT_PACKAGE}}.libcommon.logging.logTag

/**
 * Production [{{FEATURE_PASCAL}}Interactor]. Scaffolded with a local, empty summary so the feature runs end to
 * end before it has a data source; replace the body with the real read (a repository or service injected
 * through the constructor) and map its failures onto [{{FEATURE_PASCAL}}Result].
 *
 * Main-safe: it moves its own work to [DispatcherProvider.io], so callers never pick a dispatcher. Let
 * `CancellationException` propagate — catch only the failures you can classify.
 *
 * The class is public because the app's graph in `:shared` must see the contribution; the constructor is `internal`, so
 * only the graph creates it and everybody else depends on [{{FEATURE_PASCAL}}Interactor].
 */
@Inject
@ContributesBinding(AppScope::class)
class Default{{FEATURE_PASCAL}}Interactor internal constructor(
    private val dispatchers: DispatcherProvider,
) : {{FEATURE_PASCAL}}Interactor {

    private val logTag = logTag()

    override suspend fun loadSummary(): {{FEATURE_PASCAL}}Result = withContext(dispatchers.io) {
        Reporter.debug("loadSummary", where = logTag)
        {{FEATURE_PASCAL}}Result.Success({{FEATURE_PASCAL}}Summary(itemCount = 0))
    }
}
