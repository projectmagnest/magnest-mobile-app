package io.projectmagnest.connect.domain

import io.ktor.http.Url
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.libcommon.security.sha256
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerCheck
import io.projectmagnest.server.ServerChecker
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-CONN-1 and 6: signing in on the server's page, from the checked address to the stored session. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultConnectInteractorTest {

    private val home = ServerAddress.ofBaseUrl("http://192.168.1.20:8080/")!!

    /** What happened, in order. */
    private val events = mutableListOf<String>()

    private val checker = object : ServerChecker {
        var check: ServerCheck = ServerCheck.Ready(home, "key")
        var proofs = ArrayDeque(listOf(true))
        override suspend fun check(typed: String) = check
        override suspend fun proves(address: ServerAddress, identityKey: String): Boolean {
            events += "prove $address"
            return if (proofs.size > 1) proofs.removeFirst() else proofs.first()
        }
    }

    private val servers = object : ServerProvider {
        override val current = MutableStateFlow<Server?>(null)
    }

    private val manager = object : ServerManager {
        override val connection = MutableStateFlow<ServerConnection>(ServerConnection.NoServer)
        override val addresses = MutableStateFlow(emptyList<ServerAddress>())
        override suspend fun connect(address: ServerAddress, identityKey: String) {
            events += "connect $address"
            addresses.value = listOf(address)
            servers.current.value = address.toServer(identityKey)
        }
        override suspend fun add(address: ServerAddress, identityKey: String) = true
        override suspend fun remove(address: ServerAddress) = Unit
        override suspend fun move(address: ServerAddress, by: Int) = Unit
        override suspend fun forget() = Unit
        override fun tryAgain() = Unit
    }

    private val auth = object : AuthManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Initializing)
        override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) {
            events += "sign in $token"
            authState.value = AuthState.Authenticated(server.id, userId, userName)
        }
        override suspend fun signOut() = Unit
        override suspend fun forget(serverId: String) {
            events += "forget $serverId"
        }
    }

    private val disk = object : SecureStore {
        val entries = mutableMapOf<String, String>()
        override suspend fun read(key: String) = entries[key]
        override suspend fun write(key: String, value: String) {
            entries[key] = value
        }
        override suspend fun delete(key: String) {
            entries.remove(key)
        }
    }

    private val tokens = object : TokenExchange {
        var grant: TokenGrant? = TokenGrant("token", "u1", "Alex", "key")
        var verifier: String? = null
        override suspend fun exchange(attempt: SignInAttempt, code: String): TokenGrant? {
            events += "exchange $code"
            verifier = attempt.verifier
            return grant
        }
    }

    private val returns = SignInReturns()

    /** Each call is a new start of the app over the same [disk]. */
    private fun TestScope.interactor() = DefaultConnectInteractor(
        checker,
        manager,
        servers,
        auth,
        SignInAttemptStore(disk, Json),
        returns,
        tokens,
        TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
    )

    private suspend fun DefaultConnectInteractor.openPage(): Url = Url(assertIs<StartResult.OpenPage>(startSignIn("nas")).url)

    private fun comeBack(query: String) = returns.receive("io.projectmagnest.android:/connected?$query")

    @Test
    fun `a blocked home network is told apart from a server that does not answer`() = runTest {
        checker.check = ServerCheck.HomeNetworkNotAllowed(home)

        assertEquals(StartResult.NeedsHomeNetwork("192.168.1.20:8080"), interactor().startSignIn("nas"))
    }

    @Test
    fun `the page is opened with everything the server asks for`() = runTest {
        val url = interactor().openPage()
        comeBack("code=c&state=${url.parameters["state"]}")
        interactor().finishSignIn()

        assertEquals("http://192.168.1.20:8080/connect", url.toString().substringBefore('?'))
        val expected = mapOf(
            "response_type" to "code",
            "client_id" to "magnest-android",
            "platform" to "android",
            "redirect_uri" to "io.projectmagnest.android:/connected",
            "scope" to "images:write library:read library:write",
            "code_challenge_method" to "S256",
        )
        assertEquals(expected, expected.keys.associateWith { url.parameters[it] })
        val challenge = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(sha256(tokens.verifier!!.encodeToByteArray()))
        assertEquals(challenge, url.parameters["code_challenge"])
        assertTrue(tokens.verifier!!.length in 43..128)
        assertFalse(tokens.verifier!! in url.toString())
    }

    @Test
    fun `every sign-in has secrets of its own`() = runTest {
        val interactor = interactor()

        val (first, second) = List(2) { interactor.openPage().parameters }

        assertNotEquals(first["state"], second["state"])
        assertNotEquals(first["code_challenge"], second["code_challenge"])
    }

    @Test
    fun `no page opens when the address is refused`() = runTest {
        val expected = mapOf(
            ServerCheck.InvalidAddress to ConnectProblem.InvalidAddress,
            ServerCheck.NeedsHttps to ConnectProblem.NeedsHttps,
            ServerCheck.NoAnswer to ConnectProblem.NoAnswer,
            ServerCheck.NotMagnest to ConnectProblem.NotMagnest,
            ServerCheck.SetupNotFinished to ConnectProblem.SetupNotFinished,
            ServerCheck.UseHttpsAddress to ConnectProblem.UseHttpsAddress,
            ServerCheck.TooOld to ConnectProblem.ServerTooOld,
            ServerCheck.BadCertificate(CertificateProblem.NOT_TRUSTED) to ConnectProblem.CertificateNotTrusted,
            ServerCheck.BadCertificate(CertificateProblem.EXPIRED) to ConnectProblem.CertificateExpired,
            ServerCheck.BadCertificate(CertificateProblem.OTHER_NAME) to ConnectProblem.CertificateOtherName,
        )
        expected.forEach { (check, problem) ->
            checker.check = check
            assertEquals(StartResult.Refused(problem), interactor().startSignIn("nas"))
        }
        assertEquals(emptyMap(), disk.entries)
    }

    @Test
    fun `the server proves itself again before it gets the code and the session is stored before the server`() = runTest {
        val state = interactor().openPage().parameters["state"]
        comeBack("code=c1&state=$state")

        // A new instance: Android may have ended the app while the browser was open.
        assertEquals(FinishResult.Connected, interactor().finishSignIn())

        assertEquals(listOf("prove $home", "exchange c1", "sign in token", "connect $home"), events)
        assertEquals(ConnectedServer("192.168.1.20", "192.168.1.20:8080", "Alex", onlyAtHome = true), interactor().connectedServer.first())
        assertEquals(emptyMap(), disk.entries)
        assertNull(returns.pending.value)
    }

    @Test
    fun `without a proof the code is not sent`() = runTest {
        checker.proofs = ArrayDeque(listOf(false))
        comeBack("code=c1&state=${interactor().openPage().parameters["state"]}")

        assertEquals(FinishResult.Failed, interactor().finishSignIn())
        assertEquals(List(3) { "prove $home" }, events)
    }

    @Test
    fun `a network that needs a moment does not end the sign-in`() = runTest {
        checker.proofs = ArrayDeque(listOf(false, true))
        comeBack("code=c1&state=${interactor().openPage().parameters["state"]}")

        assertEquals(FinishResult.Connected, interactor().finishSignIn())
    }

    @Test
    fun `cancel on the page and a refused code are told apart`() = runTest {
        comeBack("error=access_denied&state=${interactor().openPage().parameters["state"]}")
        assertEquals(FinishResult.Cancelled, interactor().finishSignIn())

        tokens.grant = null
        comeBack("code=c1&state=${interactor().openPage().parameters["state"]}")
        assertEquals(FinishResult.Failed, interactor().finishSignIn())
        assertFalse(events.any { it.startsWith("sign in") })
    }

    @Test
    fun `a token from a server with another identity is not kept`() = runTest {
        tokens.grant = TokenGrant("token", "u1", "Alex", "other-key")
        comeBack("code=c1&state=${interactor().openPage().parameters["state"]}")

        assertEquals(FinishResult.Failed, interactor().finishSignIn())
        assertFalse(events.any { it.startsWith("sign in") })
    }

    @Test
    fun `an answer another app made up is dropped and the right one still counts`() = runTest {
        val state = interactor().openPage().parameters["state"]
        comeBack("code=evil&state=guess")
        assertEquals(FinishResult.NotOurs, interactor().finishSignIn())
        assertEquals(emptyList(), events)

        comeBack("code=c1&state=$state")
        assertEquals(FinishResult.Connected, interactor().finishSignIn())
    }

    @Test
    fun `only the app's own return address is taken`() {
        listOf("io.projectmagnest.android:/other?code=c", "https://evil.example/connected?code=c", "").forEach(returns::receive)

        assertNull(returns.pending.value)
    }

    private suspend fun DefaultConnectInteractor.signInAgain(ended: AuthState): FinishResult {
        auth.authState.value = ended
        comeBack("code=c1&state=${openPage().parameters["state"]}")
        return finishSignIn()
    }

    private fun ended(userId: String, reason: AuthState.Reason = AuthState.Reason.SESSION_REVOKED) =
        AuthState.Unauthenticated("key", reason, userId = userId)

    @Test
    fun `another user than the one whose session ended is asked first`() = runTest {
        val interactor = interactor()

        assertEquals(FinishResult.OtherUser, interactor.signInAgain(ended("u2")))
        assertFalse(events.any { it.startsWith("sign in") || it.startsWith("connect") })

        assertEquals(FinishResult.Connected, interactor.confirmOtherUser())
        assertEquals(listOf("sign in token", "connect $home"), events.takeLast(2))
        assertEquals(FinishResult.Failed, interactor.confirmOtherUser())
    }

    @Test
    fun `declining leaves the ended session as it was`() = runTest {
        val interactor = interactor()
        interactor.signInAgain(ended("u2"))

        interactor.declineOtherUser()

        assertEquals(FinishResult.Failed, interactor.confirmOtherUser())
        assertEquals(ended("u2"), auth.authState.value)
    }

    @Test
    fun `the same user and one after a sign-out are not asked`() = runTest {
        assertEquals(FinishResult.Connected, interactor().signInAgain(ended("u1")))
        assertEquals(FinishResult.Connected, interactor().signInAgain(ended("u2", AuthState.Reason.SIGNED_OUT)))
    }

    @Test
    fun `connecting to another server forgets the session of the one before`() = runTest {
        servers.current.value = Server("http://old/", id = "old-key")
        comeBack("code=c1&state=${interactor().openPage().parameters["state"]}")

        interactor().finishSignIn()

        assertEquals("forget old-key", events.last())
    }

    @Test
    fun `the known address is offered for signing in again`() = runTest {
        assertNull(interactor().knownAddress())

        manager.addresses.value = listOf(home)
        assertEquals("192.168.1.20:8080", interactor().knownAddress())
        manager.addresses.value = listOf(ServerAddress.ofBaseUrl("http://nas/")!!)
        assertEquals("http://nas", interactor().knownAddress())
        manager.addresses.value = listOf(ServerAddress.ofBaseUrl("https://magnest.example.com/")!!)
        assertEquals("magnest.example.com", interactor().knownAddress())
    }
}
