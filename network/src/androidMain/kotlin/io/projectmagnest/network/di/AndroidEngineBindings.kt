package io.projectmagnest.network.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

/** Android talks HTTP through OkHttp: HTTP/2, the platform's certificate store and its cleartext policy. */
@BindingContainer
@ContributesTo(AppScope::class)
object AndroidEngineBindings {

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClientEngine(): HttpClientEngine = OkHttp.create()
}
