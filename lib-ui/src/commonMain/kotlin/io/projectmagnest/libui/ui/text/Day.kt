package io.projectmagnest.libui.ui.text

import kotlin.time.Instant

/** "3 December 2026" where the phone is. In English, like every text of the app. */
expect fun day(instant: Instant): String
