package io.projectmagnest.uploadqueue.internal

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path
import java.io.IOException

@Inject
@ContributesBinding(AppScope::class)
class AndroidFileSync internal constructor() : FileSync {

    override fun sync(path: Path) = try {
        val file = Os.open(path.toString(), OsConstants.O_RDONLY, 0)
        try {
            Os.fsync(file)
        } finally {
            Os.close(file)
        }
    } catch (e: ErrnoException) {
        throw IOException("a file could not be secured", e)
    }
}
