package io.projectmagnest.network

import io.ktor.client.statement.HttpResponse
import io.projectmagnest.network.server.Server

/**
 * Sees every **error** response (status 400 and up) of the business client before the service that classifies it. An optional
 * module contributes one with `@ContributesIntoSet`: a session that must notice a rejected token, access-loss reporting.
 *
 * The body is already in memory, so reading it here does not take it away from the service (NET-06). An observer only looks: it
 * cannot change or retry the response, and it should return quickly, because the caller waits for it.
 */
interface ApiObserver {

    /** @param server the server the request was sent to; by now the app may be using another one. */
    suspend fun onErrorResponse(server: Server, response: HttpResponse)
}
