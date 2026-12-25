package io.projectmagnest.network

import io.projectmagnest.network.server.Server

/**
 * A request header that belongs to the current server only: a bearer token, a session cookie, a tenant id. An **optional**
 * module contributes it with `@ContributesIntoSet`; this module never learns who did.
 *
 * It is attached to a request whose URL has the server's origin and removed from every other one, on each hop of a redirect. So
 * a file host, a CDN or a redirect target never sees it (NET-04). Two contributions with one [name] fail at startup.
 */
interface ServerHeader {

    val name: String

    /**
     * The value for [server], or `null` to send no header. Asked for every request: answer from memory. It suspends only so that
     * a request made at launch can wait until a stored token is read. MUST NOT return a value that belongs to another server.
     */
    suspend fun value(server: Server): String?
}
