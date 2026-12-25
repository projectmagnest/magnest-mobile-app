package io.projectmagnest.connectivity.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

@BindingContainer
@ContributesTo(AppScope::class)
object IosConnectivityBindings {

    @Provides
    @SingleIn(AppScope::class)
    @ConnectivityEngine
    fun provideConnectivityEngine(): HttpClientEngine = Darwin.create {
        configureSession {
            // An answer from a cache would call a dead server healthy.
            URLCache = null
            HTTPCookieStorage = null
        }
    }
}
