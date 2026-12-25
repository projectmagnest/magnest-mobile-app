package io.projectmagnest.connect.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.Tailscale
import io.projectmagnest.server.TailscaleHelp
import kotlin.test.Test
import kotlin.test.assertEquals

class DefaultReachInteractorTest {

    private val servers = object : ServerManager {
        override val connection = MutableStateFlow<ServerConnection>(ServerConnection.Starting)
        override val addresses = MutableStateFlow(emptyList<ServerAddress>())
        override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
        override suspend fun add(address: ServerAddress, identityKey: String) = true
        override suspend fun remove(address: ServerAddress) = Unit
        override suspend fun move(address: ServerAddress, by: Int) = Unit
        override suspend fun forget() = Unit
        override fun tryAgain() = Unit
    }

    private val tailscale = object : Tailscale {
        var installed = true
        override val help = MutableStateFlow(TailscaleHelp.None)
        override fun isInstalled() = installed
        override fun turnOn() = Unit
        override fun open() = Unit
        override fun get() = Unit
    }

    private val interactor = DefaultReachInteractor(servers, tailscale)

    private fun attempt(baseUrl: String, failure: AddressFailure) =
        AddressAttempt(requireNotNull(ServerAddress.ofBaseUrl(baseUrl)), failure)

    @Test
    fun `every address is listed in order with its place and result`() = runTest {
        servers.connection.value = ServerConnection.Unreachable(
            offline = false,
            listOf(
                attempt("http://192.168.1.20:8080/", AddressFailure.HomeNetworkNotAllowed),
                attempt("http://nas.tail1.ts.net/", AddressFailure.TailscaleOff),
                attempt("https://photos.example/", AddressFailure.BadCertificate(CertificateProblem.entries.first())),
            ),
        )

        val tried = listOf(
            TriedAddress("192.168.1.20:8080", AddressPlace.HomeNetwork, TriedResult.HomeNetworkNotAllowed),
            TriedAddress("nas.tail1.ts.net", AddressPlace.Tailscale, TriedResult.TailscaleOff),
            TriedAddress("photos.example", AddressPlace.Internet, TriedResult.BadCertificate),
        )
        assertEquals(ReachState.Lost(tried, canTurnOnTailscale = true), interactor.state.first())

        tailscale.installed = false
        assertEquals(ReachState.Lost(tried, canTurnOnTailscale = false), interactor.state.first())
    }

    @Test
    fun `Tailscale is offered only when it is off`() = runTest {
        servers.connection.value =
            ServerConnection.Unreachable(offline = false, listOf(attempt("http://nas.tail1.ts.net/", AddressFailure.NoAnswer)))

        assertEquals(false, (interactor.state.first() as ReachState.Lost).canTurnOnTailscale)
    }
}
