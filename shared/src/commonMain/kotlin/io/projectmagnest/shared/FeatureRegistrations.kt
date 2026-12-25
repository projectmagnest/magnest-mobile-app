package io.projectmagnest.shared

/**
 * One line per feature, so `AppNavHost` can attach its destinations on both platforms.
 *
 * Features whose screens lead into a sibling feature receive those routes here, as constructor arguments ("host-supplied
 * seams"), because sibling `:x-ui` modules may not depend on each other. The installer and the add-feature skill add lines
 * inside the marker block. Scale-up path: contributions into a `Set<FeatureApi>`.
 */
internal fun registerFeatures() {
    // <arch-spec:feature-registrations>
    io.projectmagnest.connect.ui.ConnectFeatureImpl(contentRoute = START_ROUTE).addToRegistry()
    io.projectmagnest.library.ui.LibraryFeatureImpl().addToRegistry()
    io.projectmagnest.settings.ui.SettingsFeatureImpl().addToRegistry()
    // </arch-spec:feature-registrations>
}
