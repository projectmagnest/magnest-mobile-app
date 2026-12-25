package io.projectmagnest.libcommon.logging

import android.util.Log

/** One tag for every line, so one logcat filter shows them all; the caller is in the line's `[where]` prefix. */
private const val TAG = "Reporter"

internal actual fun writePlatformLog(level: LogLevel, line: String, exception: Throwable?) {
    when (level) {
        LogLevel.DEBUG -> Log.d(TAG, line, exception)
        LogLevel.INFO -> Log.i(TAG, line, exception)
        LogLevel.WARN -> Log.w(TAG, line, exception)
        LogLevel.ERROR -> Log.e(TAG, line, exception)
    }
}
