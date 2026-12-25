package io.projectmagnest.settings.ui.api

/**
 * Route strings of the settings feature, namespaced `"settings/<screen>"`.
 *
 * Conventions for routes added here:
 * - an argument is a `const val ARG_X` name, the registered template embeds it (`"settings/details/{$ARG_ID}"`),
 *   and a builder function encodes the value with `UrlEncoder` from `:lib-common`
 *   (`fun details(id: String) = "settings/details/${UrlEncoder.encode(id)}"`); navigate to builders, never to templates;
 * - optional arguments are query parameters, so callers without the value build the same route;
 * - routes carry ids only, never payloads — enough to re-read after process death;
 * - a result key (`NavResultKey`) is owned by the screen that **reads** it.
 */
object SettingsRoutes {
    /** The feature's entry screen. */
    const val MAIN = "settings/main"

    /** The settings with "Add an address" open, on top of another screen. Closing the dialog leads back there. */
    const val ADD_ADDRESS = "settings/add-address"
}
