package io.projectmagnest.saving.domain.frame

import android.content.Context
import android.os.Build
import android.view.WindowInsets
import android.view.WindowManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** Android tells the heights without a window since version 11. */
@Inject
@ContributesBinding(AppScope::class)
class AndroidSystemBars internal constructor(private val context: Context) : SystemBars {

    override fun of(width: Int, height: Int): BarHeights? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics
        if (screen.bounds.width() != width || screen.bounds.height() != height) return null
        val bars = screen.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
        return BarHeights(bars.top, bars.bottom).takeIf { it.top > 0 }
    }
}
