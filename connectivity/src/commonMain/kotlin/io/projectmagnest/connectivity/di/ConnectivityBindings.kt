package io.projectmagnest.connectivity.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import io.projectmagnest.connectivity.ConnectivityConfig

/**
 * The probe's own HTTP engine, bound per platform. Not the app's: on a shared engine the probe would queue behind uploads to the
 * same host, or be sent on a kept connection that died with the previous network, and report a healthy server as unreachable.
 */
@Qualifier
annotation class ConnectivityEngine

/** App-lifetime scope for the watch and the banner controller. */
@Qualifier
annotation class ConnectivityScope

@BindingContainer
@ContributesTo(AppScope::class)
object ConnectivityBindings {

    /** The health path is the same for every server the app can select; the server itself is a runtime value (NET-01). */
    @Provides
    fun provideConnectivityConfig(): ConnectivityConfig = ConnectivityConfig(healthPath = "api/v1/server/info")

    @Provides
    @SingleIn(AppScope::class)
    @ConnectivityScope
    fun provideConnectivityScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
