package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import io.projectmagnest.network.ServerHttpClientFactory

@BindingContainer
@ContributesTo(AppScope::class)
object ConnectBindings {

    @Provides
    @SingleIn(AppScope::class)
    internal fun provideTokenExchange(clients: ServerHttpClientFactory, json: Json): TokenExchange = KtorTokenExchange(
        // INFO: no headers and no bodies, which hold the code, the verifier and the token.
        clients.createUntrusted(where = "Http-SignIn", logLevel = LogLevel.INFO) { install(ContentNegotiation) { json(json) } },
    )
}
