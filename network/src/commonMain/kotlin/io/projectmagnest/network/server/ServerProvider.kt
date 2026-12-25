package io.projectmagnest.network.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The one source of the server address. Everything that needs the address reads it here at the moment of the request; nobody
 * keeps a copy (NET-01).
 *
 * The app binds exactly one implementation: [FixedServerProvider] when the address is known at build time, or its own class
 * over a stored setting when the user types or switches the server.
 */
interface ServerProvider {

    /** The current server, or `null` while none is chosen. Emitting a server with another [Server.id] is a **switch**. */
    val current: StateFlow<Server?>

    /**
     * Suspends until [current] is what the user last chose, for a provider that reads it from disk. Until then `null` means
     * "not read yet". MUST return after a failed read too: the app then starts without a server.
     */
    suspend fun awaitLoaded() = Unit
}

/** A [ServerProvider] for an app with one server, known at build time. */
class FixedServerProvider(server: Server) : ServerProvider {
    override val current: StateFlow<Server?> = MutableStateFlow(server)
}
