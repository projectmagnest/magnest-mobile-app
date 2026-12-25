package io.projectmagnest.libcommon.build

/**
 * What only the app knows about the build that is running. A shared module has no build type and no `BuildConfig`, so each app
 * passes this into the dependency graph, and any module injects it (BUILD-23).
 */
class AppBuild(
    /** A debug build: diagnostics that must never run in a release (HTTP logging) check this. */
    val isDebug: Boolean,
)
