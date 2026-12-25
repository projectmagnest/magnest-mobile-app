package io.projectmagnest.saving.ui.queue

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.Date
import kotlin.time.Instant

@Composable
internal actual fun timeText(at: Instant): TimeText {
    val format = DateFormat.getTimeFormat(LocalContext.current)
    val millis = at.toEpochMilliseconds()
    return TimeText(remember(at, format) { format.format(Date(millis)) }, DateUtils.isToday(millis))
}
