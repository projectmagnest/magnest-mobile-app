package io.projectmagnest.network.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

/** iOS talks HTTP through `NSURLSession`: system proxy and VPN settings, and App Transport Security, apply by themselves. */
@BindingContainer
@ContributesTo(AppScope::class)
object IosEngineBindings {

    @Provides
    @SingleIn(AppScope::class)
    fun provideHttpClientEngine(): HttpClientEngine = Darwin.create {
        configureSession {
            // The session's own cookie jar and response cache would keep one server's data for the next one.
            HTTPCookieStorage = null
            URLCache = null
        }
    }
}
