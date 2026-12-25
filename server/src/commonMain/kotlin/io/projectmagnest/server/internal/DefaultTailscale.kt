package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.Tailscale
import io.projectmagnest.server.TailscaleHelp
import io.projectmagnest.server.di.ServerScope

/** The Tailscale app on this phone. It answers nothing: whether it connected shows in the network only. */
interface TailscaleApp {
    fun isInstalled(): Boolean
    fun turnOn()
    fun open()
    fun get()
}

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultTailscale internal constructor(
    private val app: TailscaleApp,
    private val servers: ServerManager,
    private val foreground: AppForegroundWatch,
    @param:ServerScope private val scope: CoroutineScope,
) : Tailscale {

    private val mHelp = MutableStateFlow(TailscaleHelp.None)
    override val help: StateFlow<TailscaleHelp> = mHelp.asStateFlow()

    private var waiting: Job? = null

    override fun isInstalled() = app.isInstalled()

    override fun turnOn() {
        app.turnOn()
        waitForIt { withTimeoutOrNull(TURN_ON_MILLIS) { awaitReturn() } }
    }

    override fun open() {
        app.open()
        waitForIt { awaitReturn() }
    }

    override fun get() = app.get()

    /** @param patience ends when Tailscale had its chance. */
    private fun waitForIt(patience: suspend () -> Unit) {
        val before = waiting
        waiting = scope.launch {
            before?.cancelAndJoin()
            mHelp.value = TailscaleHelp.Waiting
            val givingUp = launch {
                patience()
                mHelp.value = TailscaleHelp.NeedsUser
            }
            awaitNoLongerNeeded()
            givingUp.cancelAndJoin()
            mHelp.value = TailscaleHelp.None
        }
    }

    /** The user was in the Tailscale app and is back. What they did there may need a moment to take effect. */
    private suspend fun awaitReturn() {
        foreground.isForeground.first { !it }
        foreground.isForeground.first { it }
        delay(AFTER_RETURN_MILLIS)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun awaitNoLongerNeeded() {
        servers.connection.mapLatest { connection ->
            when (connection) {
                is ServerConnection.Connected, ServerConnection.NoServer -> true
                ServerConnection.Starting, ServerConnection.Checking -> false
                is ServerConnection.Unreachable -> {
                    val isOn = !connection.offline && connection.attempts.none { it.failure == AddressFailure.TailscaleOff }
                    // Right after it turned on, names are not found yet: the next try will do.
                    if (isOn) delay(SETTLE_MILLIS)
                    isOn
                }
            }
        }.first { it }
    }

    internal companion object {
        const val TURN_ON_MILLIS = 15_000L
        const val AFTER_RETURN_MILLIS = 3_000L
        const val SETTLE_MILLIS = 6_000L
    }
}
