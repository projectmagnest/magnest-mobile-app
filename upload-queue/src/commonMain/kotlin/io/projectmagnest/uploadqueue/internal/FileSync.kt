package io.projectmagnest.uploadqueue.internal

import kotlinx.io.files.Path

/** Makes sure that what was written survives a phone that turns off. Blocking; throws an `IOException` when the storage fails. */
interface FileSync {
    /** @param path a file, or a folder whose entries changed. */
    fun sync(path: Path)
}
