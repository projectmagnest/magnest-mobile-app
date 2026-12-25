package io.projectmagnest.network

/** The open connections of all HTTP clients of the app. */
interface HttpConnections {

    /**
     * Ends every running request and closes every connection. After a change of the network an old connection often hangs instead of
     * failing, and a new request would be sent on it (MOB-CONN-8).
     */
    suspend fun dropAll()
}
