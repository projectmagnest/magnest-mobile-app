package io.projectmagnest.saving.ui.queue

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.dateWithTimeIntervalSince1970
import kotlin.time.Instant

@Composable
internal actual fun timeText(at: Instant): TimeText {
    val date = remember(at) { NSDate.dateWithTimeIntervalSince1970(at.epochSeconds.toDouble()) }
    val time = remember(at) { NSDateFormatter.localizedStringFromDate(date, NSDateFormatterNoStyle, NSDateFormatterShortStyle) }
    return TimeText(time, NSCalendar.currentCalendar.isDateInToday(date))
}
