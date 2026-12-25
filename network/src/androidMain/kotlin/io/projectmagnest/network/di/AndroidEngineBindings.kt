package io.projectmagnest.network.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.network.HttpConnections

/** Android talks HTTP through OkHttp: HTTP/2, the platform's certificate store and its cleartext policy. */
@BindingContainer
@ContributesTo(AppScope::class)
object AndroidEngineBindings {

    @Provides
    @SingleIn(AppScope::class)
    internal fun provideOkHttpConnections(dispatchers: DispatcherProvider): OkHttpConnections = OkHttpConnections(dispatchers)

    @Provides
    internal fun provideHttpConnections(connections: OkHttpConnections): HttpConnections = connections

    @Provides
    @SingleIn(AppScope::class)
    internal fun provideHttpClientEngine(connections: OkHttpConnections): HttpClientEngine = connections.createEngine()
}
