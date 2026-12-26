package io.projectmagnest.libui.ui.text

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import kotlin.time.Instant

actual fun day(instant: Instant): String = NSDateFormatter().run {
    locale = NSLocale("en_GB")
    dateFormat = "d MMMM yyyy"
    stringFromDate(NSDate.dateWithTimeIntervalSince1970(instant.epochSeconds.toDouble()))
}
