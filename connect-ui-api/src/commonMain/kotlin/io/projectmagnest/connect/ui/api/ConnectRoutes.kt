package io.projectmagnest.connect.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/**
 * Route strings of the connect feature, namespaced `"connect/<screen>"`.
 *
 * Conventions for routes added here:
 * - an argument is a `const val ARG_X` name, the registered template embeds it (`"connect/details/{$ARG_ID}"`),
 *   and a builder function encodes the value with `UrlEncoder` from `:lib-common`
 *   (`fun details(id: String) = "connect/details/${UrlEncoder.encode(id)}"`); navigate to builders, never to templates;
 * - optional arguments are query parameters, so callers without the value build the same route;
 * - routes carry ids only, never payloads — enough to re-read after process death;
 * - a result key (`NavResultKey`) is owned by the screen that **reads** it.
 */
object ConnectRoutes {
    /** The artwork at the start of the app. Leads to the content or to [MAIN] by itself. */
    const val LAUNCH = "connect/launch"

    const val ARG_ADDRESS = "address"

    /** The address field. The feature itself decides when to leave it. */
    const val MAIN = "connect/main"

    /** [MAIN] for a session that ended by itself: opens the sign-in page of the known server at once. */
    const val SIGN_IN_AGAIN = "connect/sign-in-again"

    /** Server and user, right after connecting. */
    const val CONNECTED = "connect/connected"

    /** Which addresses were tried while the server is out of reach, and why each did not work. */
    const val REACH = "connect/reach"

    /** Why Android asks about the home network, and what to do when the user refused. */
    const val HOME_NETWORK = "connect/home-network/{$ARG_ADDRESS}"

    /** @param address the home address that is needed, as people write it. */
    fun homeNetwork(address: String) = "connect/home-network/${UrlEncoder.encode(address)}"
}
