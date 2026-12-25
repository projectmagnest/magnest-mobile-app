package io.projectmagnest.network.server

import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transform
import kotlinx.io.IOException

/** No server is chosen, so there is nowhere to send the request. */
class NoServerException : IOException("no server is chosen")

/** The user switched to another server while the request ran. Its answer was dropped (KMP-04). */
class ServerSwitchedException : IOException("the server was switched while the request ran")

/**
 * Runs [block] for [server] and returns its result only while [server] is still the current one. A switch cancels [block] and
 * throws [ServerSwitchedException].
 *
 * It throws instead of cancelling the caller: a cancelled caller would leave its screen loading forever.
 */
internal suspend fun <T> ServerProvider.whileCurrent(server: Server, block: suspend () -> T): T {
    val switchedAway = current
        .filter { it?.id != server.id }
        .transform<Server?, T> { throw ServerSwitchedException() }
    return merge(flow { emit(block()) }, switchedAway).first()
}

/** The last look before a result leaves the network layer: a switch may land between the answer and its delivery. */
internal fun ServerProvider.requireCurrent(server: Server) {
    if (current.value?.id != server.id) throw ServerSwitchedException()
}
