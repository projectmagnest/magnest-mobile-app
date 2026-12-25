package {{ROOT_PACKAGE}}.shared

import androidx.compose.ui.window.ComposeUIViewController
import dev.zacsweers.metro.createGraphFactory
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import {{ROOT_PACKAGE}}.libcommon.build.AppBuild
import {{ROOT_PACKAGE}}.libui.ui.theme.{{THEME_PREFIX}}ThemeMode

/**
 * The shared app as Swift sees it, and all of `:shared` that is public on iOS. Creating it builds the dependency graph and
 * runs the shared startup, so create it exactly once, when the app launches, on the main thread.
 *
 * @param isDebug pass `true` from a debug build (`#if DEBUG`); it turns on the local logs.
 */
public class SharedApp(isDebug: Boolean) {

    private val graph = createGraphFactory<IosAppGraph.Factory>().create(AppBuild(isDebug))

    init {
        startShared(graph.startupTasks, isDebug)
    }

    /**
     * The root view controller with the whole UI. Show it full screen, safe areas ignored: the shared host handles them.
     *
     * An app with a single theme overrides the system style, so that the status bar's text and native dialogs match the
     * app and not the system's dark setting.
     */
    public fun mainViewController(): UIViewController = ComposeUIViewController { AppRoot(graph, START_ROUTE) }.apply {
        overrideUserInterfaceStyle = when ({{THEME_PREFIX}}ThemeMode.current) {
            {{THEME_PREFIX}}ThemeMode.LightOnly -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            {{THEME_PREFIX}}ThemeMode.DarkOnly -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
            {{THEME_PREFIX}}ThemeMode.LightDark -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        }
    }
}
