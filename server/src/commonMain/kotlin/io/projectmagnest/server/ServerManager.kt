package io.projectmagnest.server

import kotlinx.coroutines.flow.StateFlow

/** The one server this app is connected to, with all its addresses. */
interface ServerManager {

    /** Hot, always has a value. */
    val connection: StateFlow<ServerConnection>

    /** In the order they are tried. Empty while no server is connected. */
    val addresses: StateFlow<List<ServerAddress>>

    /**
     * Makes the server with [identityKey] the app's server, reachable at [address]. If it already is, [address] is added to its other
     * addresses. Store its session first: then no signed-out state is shown in between.
     */
    suspend fun connect(address: ServerAddress, identityKey: String)

    /** Forgets the server and all its addresses. */
    suspend fun forget()

    /** Tries the addresses again now. */
    fun tryAgain()
}
