package io.projectmagnest.network.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import io.projectmagnest.network.ApiObserver
import io.projectmagnest.network.ServerHeader
import io.projectmagnest.network.server.ServerCache

/**
 * The bindings of the HTTP stack that are not classes of their own. The engine comes from each platform's source set.
 *
 * Deliberately **unbound** here: `ServerProvider` and `ServerGate`. The app decides which server it talks to and when that server is
 * trusted (MOD-15); without that decision the build fails instead of calling a placeholder host. `:server` binds both.
 */
@ContributesTo(AppScope::class)
interface NetworkBindings {

    /** Credentials and other headers of the current server, from optional modules. */
    @Multibinds(allowEmpty = true)
    val serverHeaders: Set<ServerHeader>

    /** Optional modules that look at error responses. */
    @Multibinds(allowEmpty = true)
    val apiObservers: Set<ApiObserver>

    /** Everything that must be emptied when the app leaves a server. */
    @Multibinds(allowEmpty = true)
    val serverCaches: Set<ServerCache>

    /** Unknown fields are ignored (the server ships fields before the app reads them); absent optionals keep their default. */
    @Provides
    @SingleIn(AppScope::class)
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Provides
    @SingleIn(AppScope::class)
    @NetworkScope
    fun provideNetworkScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
