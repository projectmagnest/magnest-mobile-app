package io.projectmagnest.files.local

import kotlinx.io.files.Path

/** The app's own folder for files nobody misses: the system may empty it at any time, and it is never part of a backup. */
interface CacheFolder {
    val path: Path
}
