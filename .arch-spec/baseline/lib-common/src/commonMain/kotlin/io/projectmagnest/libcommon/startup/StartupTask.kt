package io.projectmagnest.libcommon.startup

/**
 * Something that must run from app start, before any screen: an observer, a cache that polls, a filter that has to be
 * registered before the first user action.
 *
 * A module contributes one with `@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())` on a
 * `@SingleIn(AppScope::class)` class; the shared startup function creates and starts every contributed task. Without
 * it, a lazily created object starts whenever some screen happens to touch it, so its behaviour depends on the order
 * of navigation.
 */
interface StartupTask {

    /** Called once, on the main thread, after features are registered. MUST return quickly: the first frame waits. */
    fun start()

    /**
     * Suspends until the first real screen may be shown, for a task whose result that screen needs (a stored session, the
     * chosen theme). Most tasks have nothing to wait for and keep this default.
     *
     * MUST return after a failure too: an app that cannot read a setting still has to start. See [StartupReadiness].
     */
    suspend fun awaitReady() = Unit
}
