package io.projectmagnest.saving.ui.queue

import androidx.compose.runtime.Composable
import kotlin.time.Instant

/** @param time as the phone writes it, such as "18:05". */
internal data class TimeText(val time: String, val isToday: Boolean)

/** Only for the last day: what is not today was yesterday. */
@Composable
internal expect fun timeText(at: Instant): TimeText
