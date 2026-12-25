package io.projectmagnest.network.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import io.projectmagnest.network.HttpConnections

/** iOS talks HTTP through `NSURLSession`: system proxy and VPN settings, and App Transport Security, apply by themselves. */
@BindingContainer
@ContributesTo(AppScope::class)
object IosEngineBindings {

    /** Not available yet: `NSURLSession` notices a lost interface itself, but nothing here ends its connections on demand. */
    @Provides
    fun provideHttpConnections(): HttpConnections = object : HttpConnections {
        override suspend fun dropAll() = Unit
    }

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
