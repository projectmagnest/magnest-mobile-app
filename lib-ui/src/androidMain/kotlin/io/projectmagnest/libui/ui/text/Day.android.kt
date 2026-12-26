package io.projectmagnest.libui.ui.text

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Instant
import kotlin.time.toJavaInstant

private val format = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

actual fun day(instant: Instant): String = format.format(instant.toJavaInstant().atZone(ZoneId.systemDefault()))
