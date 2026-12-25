package io.projectmagnest.libcommon.time

/**
 * Monotonic clock seam for anything that measures durations: timeouts, retry budgets, "refresh when older
 * than", elapsed timers.
 *
 * Monotonic (time since boot) on purpose: unlike the wall clock it never jumps when the user or the network
 * changes the time, which would make a scheduled action fire far too early or too late. Tests inject a
 * fake that they advance by hand.
 *
 * It MUST keep counting while the device sleeps, so that data cached before two hours in a pocket is two hours old
 * afterwards. That is why each platform implements it: `kotlin.time.TimeSource.Monotonic` is `System.nanoTime()` on
 * Android, which stops during deep sleep. Use the Kotlin one directly only for what happens while the CPU is awake.
 */
interface TimeSource {
    fun elapsedRealtimeMillis(): Long
}
