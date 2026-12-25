package io.projectmagnest.files.local

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path

/** Android leaves this folder out of cloud backups and device transfers by itself: no backup rule is needed. */
@Inject
@ContributesBinding(AppScope::class)
class AndroidNoBackupFolder internal constructor(private val context: Context) : NoBackupFolder {
    override val path: Path get() = Path(context.noBackupFilesDir.path)
}
