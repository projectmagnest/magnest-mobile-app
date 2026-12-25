package io.projectmagnest.connect.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.connect.domain.ConnectProblem
import io.projectmagnest.connect.domain.FinishResult
import io.projectmagnest.connect.domain.StartResult
import io.projectmagnest.coretesting.runMainTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-1: what the connect screen shows and when it opens the sign-in page. */
class ConnectViewModelTest {

    private val interactor = FakeConnectInteractor()

    private class RecordingCallbacks(private val hasBrowser: Boolean = true) : ConnectViewModelContract.UiCallbacks {
        val pages = mutableListOf<String>()
        val homeNetwork = mutableListOf<String>()
        var connected = 0
        override fun openSignInPage(url: String): Boolean {
            pages += url
            return hasBrowser
        }
        override fun openConnected() {
            connected++
        }
        override fun openHomeNetwork(address: String) {
            homeNetwork += address
        }
    }

    private fun vm(callbacks: RecordingCallbacks? = RecordingCallbacks()) =
        ConnectViewModel(interactor).also { it.uiCallbacks = callbacks }

    private fun ConnectViewModel.connectTo(address: String) {
        onAddressChanged(address)
        onConnect()
    }

    @Test
    fun `connect checks the address once and opens the page`() = runMainTest {
        val callbacks = RecordingCallbacks()
        val vm = vm(callbacks)
        interactor.gate = CompletableDeferred()

        vm.connectTo("nas")
        vm.onConnect()
        assertEquals(ConnectUxState("nas", isBusy = true), vm.uiState.value)
        interactor.gate!!.complete(Unit)

        assertEquals(listOf("nas"), interactor.typed)
        assertEquals(listOf("http://nas/connect"), callbacks.pages)
        assertEquals(ConnectUxState("nas"), vm.uiState.value)
    }

    @Test
    fun `an empty address does nothing`() = runMainTest {
        vm().connectTo("  ")

        assertEquals(emptyList(), interactor.typed)
    }

    @Test
    fun `a refused address stays in the field with the reason until it is changed`() = runMainTest {
        interactor.start = StartResult.Refused(ConnectProblem.NoAnswer)
        val vm = vm()

        vm.connectTo("nas")
        assertEquals(ConnectUxState("nas", problem = ConnectProblem.NoAnswer), vm.uiState.value)

        vm.onAddressChanged("nas2")
        assertEquals(ConnectUxState("nas2"), vm.uiState.value)
    }

    @Test
    fun `a closed browser tab reads as cancelled`() = runMainTest {
        val vm = vm()
        vm.onResumed()
        assertEquals(null, vm.uiState.value.notice)

        vm.connectTo("nas")
        vm.onResumed()

        assertEquals(ConnectUxState("nas", notice = ConnectNotice.Cancelled), vm.uiState.value)
    }

    @Test
    fun `the answer of the browser connects and is not taken for a closed tab`() = runMainTest {
        val callbacks = RecordingCallbacks()
        val vm = vm(callbacks)
        vm.connectTo("nas")

        interactor.signInReturn.value = "answer"
        vm.onResumed()

        assertEquals(1, callbacks.connected)
        assertEquals(null, vm.uiState.value.notice)
    }

    @Test
    fun `an answer that came before the screen existed is used`() = runMainTest {
        interactor.signInReturn.value = "answer"
        val vm = vm(callbacks = null)

        val callbacks = RecordingCallbacks().also { vm.uiCallbacks = it }

        assertEquals(1, callbacks.connected)
    }

    @Test
    fun `cancel and failure say so and a foreign answer changes nothing`() = runMainTest {
        val vm = vm()
        vm.onAddressChanged("nas")

        listOf(
            FinishResult.Cancelled to ConnectNotice.Cancelled,
            FinishResult.Failed to ConnectNotice.Failed,
            FinishResult.NotOurs to ConnectNotice.Failed, // as it was before
        ).forEach { (result, notice) ->
            interactor.finish = result
            interactor.signInReturn.value = "answer"
            assertEquals(ConnectUxState("nas", notice = notice), vm.uiState.value)
        }
    }

    @Test
    fun `a phone without a browser says so`() = runMainTest {
        val vm = vm(RecordingCallbacks(hasBrowser = false))

        vm.connectTo("nas")
        vm.onResumed()

        assertEquals(ConnectNotice.NoBrowser, vm.uiState.value.notice)
    }

    @Test
    fun `a home address asks for the home network first and then goes on by itself`() = runMainTest {
        interactor.start = StartResult.NeedsHomeNetwork("nas")
        val callbacks = RecordingCallbacks()
        val vm = vm(callbacks)
        vm.connectTo("http://nas")
        assertEquals(listOf("nas"), callbacks.homeNetwork)
        assertEquals(emptyList(), callbacks.pages)
        assertEquals(ConnectUxState("http://nas"), vm.uiState.value)

        interactor.start = StartResult.OpenPage("http://nas/connect")
        vm.onHomeNetworkAllowed("nas")

        assertEquals(listOf("http://nas", "http://nas"), interactor.typed)
        assertEquals(listOf("http://nas/connect"), callbacks.pages)
    }

    @Test
    fun `a new start of the app takes the allowed address`() = runMainTest {
        vm().onHomeNetworkAllowed("nas")

        assertEquals(listOf("nas"), interactor.typed)
    }

    @Test
    fun `the known address is filled in`() = runMainTest {
        interactor.known = "magnest.example.com"

        assertEquals("magnest.example.com", vm().uiState.value.address)
    }

    @Test
    fun `another user is asked and only a yes connects`() = runMainTest {
        interactor.finish = FinishResult.OtherUser
        val callbacks = RecordingCallbacks()
        val vm = vm(callbacks)

        interactor.signInReturn.value = "first"
        assertEquals(ConnectUxState(asksOtherUser = true), vm.uiState.value)
        vm.onOtherUserDeclined()
        assertEquals(ConnectUxState(notice = ConnectNotice.Cancelled), vm.uiState.value)
        assertEquals(0, callbacks.connected)

        interactor.signInReturn.value = "second"
        vm.onOtherUserConfirmed()
        assertEquals(1, callbacks.connected)
        assertEquals(listOf("declined", "confirmed"), interactor.otherUser)
    }

    @Test
    fun `signing in again opens the page of the known server once`() = runMainTest {
        interactor.known = "nas"
        val callbacks = RecordingCallbacks()
        val vm = vm(callbacks)

        repeat(2) { vm.onSignInAgain() }

        assertEquals(listOf("nas"), interactor.typed)
        assertEquals(1, callbacks.pages.size)
    }

    @Test
    fun `signing in again does nothing when no address is known`() = runMainTest {
        vm().onSignInAgain()

        assertEquals(emptyList(), interactor.typed)
    }
}
