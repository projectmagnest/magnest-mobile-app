package io.projectmagnest.libcommon.logging

import platform.Foundation.NSLog

/** The level is already in the line's prefix, and `NSLog` has none of its own. */
internal actual fun writePlatformLog(level: LogLevel, line: String, exception: Throwable?) {
    val text = if (exception == null) line else "$line\n${exception.stackTraceToString()}"
    // The first argument of NSLog is a format string: an unescaped `%` in a message would read a missing argument.
    NSLog(text.replace("%", "%%"))
}
