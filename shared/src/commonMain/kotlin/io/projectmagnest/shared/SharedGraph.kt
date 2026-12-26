package io.projectmagnest.shared

import io.projectmagnest.editing.EditMessages
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import io.projectmagnest.connect.domain.SignInReturns
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.libui.host.HostExtension
import io.projectmagnest.shared.message.HostBanner
import kotlin.reflect.KClass

/**
 * What the shared host reads from the app's one dependency graph. Each platform source set declares the final graph
 * (`AndroidAppGraph`, `IosAppGraph`), because only it can supply what the platform gives, such as the Android `Context`.
 *
 * Nothing is bound here: every module contributes its own bindings to `AppScope`, and the graph collects them from the
 * modules `:shared` depends on **directly**. A missing binding fails the compilation of `:shared`.
 *
 * The sets may be empty: a Core-only install has no host extension.
 */
internal interface SharedGraph : ViewModelGraph {

    /** Read here, so it counts as used before the first component injects it. */
    val build: AppBuild

    /** Takes the address the browser comes back with after signing in. */
    val signInReturns: SignInReturns

    /** Work that must run from app start, contributed by any module. See [StartupTask]. */
    @Multibinds(allowEmpty = true)
    val startupTasks: Set<StartupTask>

    /** Screens that are asked for from outside of the navigation. */
    val entryRequests: EntryRequests

    /** Messages about the server and the session, above the content. */
    val hostBanner: HostBanner
    val editMessages: EditMessages

    /** Host UI contributed by optional modules. See [HostExtension]. */
    @Multibinds(allowEmpty = true)
    val hostExtensions: Set<HostExtension>
}

/** Creates every screen's ViewModel from the graph; `metroViewModel()` reaches it through a CompositionLocal. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class AppViewModelFactory(
    override val viewModelProviders: Map<KClass<out ViewModel>, () -> ViewModel>,
    override val assistedFactoryProviders: Map<KClass<out ViewModel>, () -> ViewModelAssistedFactory>,
    override val manualAssistedFactoryProviders: Map<KClass<out ManualViewModelAssistedFactory>, () -> ManualViewModelAssistedFactory>,
) : MetroViewModelFactory()
