package io.projectmagnest.libcommon.logging

internal enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/**
 * Writes one line to the platform's own log: logcat on Android, the system log on iOS.
 *
 * `expect` instead of an injected interface because [Reporter] is a global object that works before, and without, a
 * dependency graph.
 */
internal expect fun writePlatformLog(level: LogLevel, line: String, exception: Throwable?)
