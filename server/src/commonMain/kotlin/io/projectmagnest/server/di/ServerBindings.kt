package io.projectmagnest.server.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import io.projectmagnest.network.ServerHttpClientFactory
import io.projectmagnest.server.internal.CertificateProblems
import io.projectmagnest.server.internal.ServerProbe
import io.projectmagnest.server.internal.SignatureVerifier

/** App-lifetime scope of the connection to the server. */
@Qualifier
annotation class ServerScope

@BindingContainer
@ContributesTo(AppScope::class)
object ServerBindings {

    @Provides
    @SingleIn(AppScope::class)
    @ServerScope
    fun provideServerScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @SingleIn(AppScope::class)
    internal fun provideServerProbe(
        clients: ServerHttpClientFactory,
        signatures: SignatureVerifier,
        certificates: CertificateProblems,
        json: Json,
    ): ServerProbe = ServerProbe(
        http = clients.createUntrusted(where = "Http-Check") { install(ContentNegotiation) { json(json) } },
        signatures = signatures,
        certificates = certificates,
    )
}
