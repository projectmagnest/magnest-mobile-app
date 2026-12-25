package io.projectmagnest.server

import kotlinx.coroutines.flow.StateFlow

/** Where the help with Tailscale stands (MOB-CONN-7). */
enum class TailscaleHelp {
    /** Nobody asked for help, or it is no longer needed. */
    None,

    /** Tailscale was asked to connect. */
    Waiting,

    /** It did not connect: it is signed out, or the user has not allowed its VPN. Only the user can go on, in Tailscale itself. */
    NeedsUser,
}

/** Gets the user back onto Tailscale. As soon as it is connected, [ServerManager] notices the network and finds the server by itself. */
interface Tailscale {

    val help: StateFlow<TailscaleHelp>

    /** Read again each time: the user may install it meanwhile. */
    fun isInstalled(): Boolean

    /** Asks the Tailscale app to connect, without leaving this one if Tailscale is ready to. */
    fun turnOn()

    /** Shows the Tailscale app and waits for it. */
    fun open()

    /** Shows where to get the Tailscale app. */
    fun get()
}
