package io.projectmagnest.settings.domain

import io.projectmagnest.uploadqueue.UploadSettings
import kotlin.time.Instant
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.uploadqueue.UploadProblem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerCheck
import io.projectmagnest.server.ServerChecker
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-5, 6 and 10. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSettingsInteractorTest {

    private val home = address("http://192.168.1.20:8080/")
    private val away = address("http://nas.tail1.ts.net/")
    private val calls = mutableListOf<String>()

    private val servers = object : ServerProvider {
        override val current = MutableStateFlow<Server?>(home.toServer(KEY))
        override suspend fun awaitLoaded() = Unit
    }

    private val manager = object : ServerManager {
        override val connection = MutableStateFlow<ServerConnection>(ServerConnection.Connected(home, home.toServer(KEY)))
        override val addresses = MutableStateFlow(listOf(home, away))
        override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
        override suspend fun add(address: ServerAddress, identityKey: String): Boolean {
            addresses.value += address
            return true
        }
        override suspend fun remove(address: ServerAddress) = Unit
        override suspend fun move(address: ServerAddress, by: Int) = Unit
        override suspend fun forget() {
            calls += "forget server"
        }
        override fun tryAgain() = Unit
    }

    private val auth = object : AuthManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Authenticated(KEY, "u1", "Alex"))
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
        override suspend fun signOut() {
            gate?.await()
            calls += "sign out"
        }
        override suspend fun forget(serverId: String) {
            calls += "forget session $serverId"
        }
    }

    private val checker = object : ServerChecker {
        var check: ServerCheck = ServerCheck.NoAnswer
        override suspend fun check(typed: String) = check
        override suspend fun proves(address: ServerAddress, identityKey: String) = false
    }

    private val files = object : LocalFiles {
        val texts = mutableMapOf<String, String>()
        override suspend fun read(folder: String, name: String) = texts["$folder/$name"]
        override suspend fun write(folder: String, name: String, text: String) {
            texts["$folder/$name"] = text
        }
        override suspend fun delete(folder: String, name: String) {
            texts.remove("$folder/$name")
        }
        override suspend fun names(folder: String) = texts.keys.toList()
    }

    private val uploadSettings = object : UploadSettings {
        override val wifiOnly = MutableStateFlow<Boolean?>(false)
        override suspend fun setWifiOnly(isOn: Boolean) {
            wifiOnly.value = isOn
        }
    }
    private val uploads by lazy { FakeUploadQueue(calls) }

    private fun TestScope.interactor() =
        DefaultSettingsInteractor(
            auth,
            servers,
            manager,
            checker,
            files,
            TestDispatcherProvider(UnconfinedTestDispatcher(testScheduler)),
            uploads,
            uploadSettings,
        )

    private suspend fun DefaultSettingsInteractor.current() = requireNotNull(server.first())

    @Test
    fun `addresses are shown in order with the one in use`() = runTest {
        val settings = interactor().current()

        assertEquals("192.168.1.20", settings.host)
        assertEquals("Alex", settings.userName)
        assertEquals(
            listOf(
                SettingsAddress(home.baseUrl, "192.168.1.20:8080", AddressPlace.HomeNetwork, AddressStatus.InUse),
                SettingsAddress(away.baseUrl, "nas.tail1.ts.net", AddressPlace.Tailscale, AddressStatus.Idle),
            ),
            settings.addresses,
        )
    }

    @Test
    fun `another server at a skipped address is named also while a later one is in use`() = runTest {
        manager.connection.value =
            ServerConnection.Connected(away, away.toServer(KEY), skipped = listOf(AddressAttempt(home, AddressFailure.OtherServer)))

        assertEquals(listOf(AddressStatus.OtherServer, AddressStatus.InUse), interactor().current().addresses.map { it.status })
    }

    @Test
    fun `the last result stays while the addresses are tried again`() = runTest {
        val seen = mutableListOf<List<AddressStatus>?>()
        interactor().server.onEach { seen += it?.addresses?.map { a -> a.status } }.launchIn(backgroundScope)
        runCurrent()
        manager.connection.value = ServerConnection.Checking
        runCurrent()

        assertEquals(listOf(AddressStatus.InUse, AddressStatus.Idle), seen.last())
    }

    @Test
    fun `only the app's own server is added`() = runTest {
        val interactor = interactor()
        val new = address("https://photos.example/")

        checker.check = ServerCheck.Ready(new, "other key")
        assertEquals(AddResult.Refused(AddProblem.OtherServer), interactor.addAddress("photos.example"))
        checker.check = ServerCheck.Ready(home, KEY)
        assertEquals(AddResult.Refused(AddProblem.AlreadyThere), interactor.addAddress("192.168.1.20:8080"))
        assertEquals(listOf(home, away), manager.addresses.value)

        checker.check = ServerCheck.Ready(new, KEY)
        assertEquals(AddResult.Added, interactor.addAddress("photos.example"))
        assertEquals(listOf(home, away, new), manager.addresses.value)
    }

    @Test
    fun `the reasons for a refusal are told apart`() = runTest {
        val interactor = interactor()
        mapOf(
            ServerCheck.HomeNetworkNotAllowed(home) to AddResult.NeedsHomeNetwork("192.168.1.20:8080"),
            ServerCheck.BadCertificate(CertificateProblem.EXPIRED) to AddResult.Refused(AddProblem.CertificateExpired),
            ServerCheck.NoAnswer to AddResult.Refused(AddProblem.NoAnswer),
            ServerCheck.TooOld to AddResult.Refused(AddProblem.OtherServer),
        ).forEach { (check, result) ->
            checker.check = check
            assertEquals(result, interactor.addAddress("x"))
        }
    }

    @Test
    fun `the hint is for home addresses only and stays away once dismissed`() = runTest {
        assertEquals(false, interactor().current().showsHomeHint)
        manager.addresses.value = listOf(home)
        val interactor = interactor()
        assertEquals(true, interactor.current().showsHomeHint)

        interactor.dismissHomeHint()

        assertEquals(false, interactor.current().showsHomeHint)
        assertEquals(false, interactor().current().showsHomeHint, "also after a restart")
    }

    @Test
    fun `changing the server ends the session and finishes although the screen is gone`() = runTest {
        val gate = CompletableDeferred<Unit>().also { auth.gate = it }
        val interactor = interactor()
        val screen = launch { interactor.changeServer() }
        runCurrent()

        screen.cancel()
        gate.complete(Unit)
        screen.join()

        assertEquals(listOf("delete uploads", "sign out", "forget session $KEY", "forget server"), calls)
    }

    @Test
    fun `signing out deletes the queue first`() = runTest {
        interactor().signOut()

        assertEquals(listOf("delete uploads", "sign out"), calls)
    }

    @Test
    fun `wi-fi only is the setting of the upload queue`() = runTest {
        val interactor = interactor()
        assertEquals(false, interactor.uploadsOnWifiOnly.first())

        interactor.setUploadsOnWifiOnly(true)

        assertEquals(true, uploadSettings.wifiOnly.value)
        assertEquals(true, interactor.uploadsOnWifiOnly.first())
    }

    @Test
    fun `everything that is not on the server yet counts`() = runTest {
        uploads.hold(
            UploadState.Waiting,
            UploadState.AlreadySaved("i"),
            UploadState.Failed(UploadProblem.TOO_LARGE),
            UploadState.Finished(Instant.fromEpochSeconds(0)),
        )

        assertEquals(3, interactor().openUploads.first())
    }

    private companion object {
        const val KEY = "key"
        fun address(baseUrl: String) = requireNotNull(ServerAddress.ofBaseUrl(baseUrl))
    }
}
