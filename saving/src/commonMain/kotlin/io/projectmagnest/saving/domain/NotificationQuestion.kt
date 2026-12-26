package io.projectmagnest.saving.domain

import dev.zacsweers.metro.Inject
import io.projectmagnest.files.local.LocalFiles

/** The user is asked once whether Magnest may show notifications: after the first save, when the images are safe already (MOB-IMG-13). */
@Inject
class NotificationQuestion internal constructor(private val files: LocalFiles) {

    /** `true` only the first time. */
    internal suspend fun take(): Boolean {
        if (files.read(FOLDER, ASKED) != null) return false
        files.write(FOLDER, ASKED, "yes")
        return true
    }

    private companion object {
        const val FOLDER = "notifications"
        const val ASKED = "asked"
    }
}
