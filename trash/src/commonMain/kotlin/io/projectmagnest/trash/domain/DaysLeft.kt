package io.projectmagnest.trash.domain

import kotlin.math.ceil
import kotlin.time.DurationUnit
import kotlin.time.Instant

/** A day that has begun counts, as on the web. Never less than one: until the server has deleted it, it can be restored. */
fun daysLeft(purgeAt: Instant, now: Instant): Int = ceil((purgeAt - now).toDouble(DurationUnit.DAYS)).toInt().coerceAtLeast(1)

/** From here on the number stands out (CORE-TRASH-2). */
const val SOON_DAYS = 3
