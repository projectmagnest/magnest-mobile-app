package io.projectmagnest.network.server

import kotlinx.io.IOException

/**
 * Holds back every request to the current server until the server has proved its identity at the address the request goes to
 * (MOB-CONN-6). In another network the same address can belong to another device, so a proof ends with every change of the network and
 * of the address.
 *
 * The app binds exactly one implementation.
 */
interface ServerGate {

    /**
     * Runs [block] while the proof of [server] holds. If a check is running, it waits for it first.
     *
     * [block] reads the credentials and sends the request; when the proof ends, it is cancelled.
     *
     * @throws ServerNotProvenException when [server] did not prove its identity, or the proof ended meanwhile.
     */
    suspend fun <T> whileProven(server: Server, block: suspend () -> T): T

    /** A request to [server] got no answer, or a proxy said that the server gives none. Returns at once; whether it is true is checked later. */
    fun onNoAnswer(server: Server)
}

/** The server cannot be reached right now, or something else answers at its address. */
class ServerNotProvenException : IOException("the server has not proved its identity at this address")
