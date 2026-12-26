package io.projectmagnest.collections.ui.api

/**
 * Route strings of the collections feature, namespaced `"collections/<screen>"`.
 *
 * Conventions for routes added here:
 * - an argument is a `const val ARG_X` name, the registered template embeds it (`"collections/details/{$ARG_ID}"`),
 *   and a builder function encodes the value with `UrlEncoder` from `:lib-common`
 *   (`fun details(id: String) = "collections/details/${UrlEncoder.encode(id)}"`); navigate to builders, never to templates;
 * - optional arguments are query parameters, so callers without the value build the same route;
 * - routes carry ids only, never payloads — enough to re-read after process death;
 * - a result key (`NavResultKey`) is owned by the screen that **reads** it.
 */
object CollectionsRoutes {
    /** The feature's entry screen. */
    const val MAIN = "collections/main"
}
