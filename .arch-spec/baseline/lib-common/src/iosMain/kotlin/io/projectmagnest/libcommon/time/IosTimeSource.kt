package io.projectmagnest.libcommon.time

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.CLOCK_MONOTONIC_RAW
import platform.posix.clock_gettime_nsec_np

/** `CLOCK_MONOTONIC_RAW` keeps counting while the device sleeps; `CLOCK_UPTIME_RAW` does not. */
@Inject
@ContributesBinding(AppScope::class)
@OptIn(ExperimentalForeignApi::class)
class IosTimeSource internal constructor() : TimeSource {
    override fun elapsedRealtimeMillis(): Long =
        (clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW.toUInt()) / NANOS_PER_MILLI).toLong()
}

private const val NANOS_PER_MILLI = 1_000_000uL
