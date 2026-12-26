package io.projectmagnest.trash.ui.api

/**
 * Route strings of the trash feature, namespaced `"trash/<screen>"`.
 *
 * Conventions for routes added here:
 * - an argument is a `const val ARG_X` name, the registered template embeds it (`"trash/details/{$ARG_ID}"`),
 *   and a builder function encodes the value with `UrlEncoder` from `:lib-common`
 *   (`fun details(id: String) = "trash/details/${UrlEncoder.encode(id)}"`); navigate to builders, never to templates;
 * - optional arguments are query parameters, so callers without the value build the same route;
 * - routes carry ids only, never payloads — enough to re-read after process death;
 * - a result key (`NavResultKey`) is owned by the screen that **reads** it.
 */
object TrashRoutes {
    /** The feature's entry screen. */
    const val MAIN = "trash/main"
}
