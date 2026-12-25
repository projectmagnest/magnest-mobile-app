package io.projectmagnest.connectivity.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool
import java.util.concurrent.TimeUnit

@BindingContainer
@ContributesTo(AppScope::class)
object AndroidConnectivityBindings {

    @Provides
    @SingleIn(AppScope::class)
    @ConnectivityEngine
    fun provideConnectivityEngine(): HttpClientEngine = OkHttp.create {
        config {
            // Keep no connection: each probe must open one, or it tests a connection of the previous network.
            connectionPool(ConnectionPool(maxIdleConnections = 0, keepAliveDuration = 1, TimeUnit.SECONDS))
        }
    }
}
