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
    io.projectmagnest.home.ui.HomeFeatureImpl().addToRegistry()
    io.projectmagnest.shared.session.PlaceholderSignInFeature().addToRegistry()
    io.projectmagnest.connect.ui.ConnectFeatureImpl().addToRegistry()
    io.projectmagnest.library.ui.LibraryFeatureImpl().addToRegistry()
    io.projectmagnest.settings.ui.SettingsFeatureImpl().addToRegistry()
    io.projectmagnest.saving.ui.SavingFeatureImpl().addToRegistry()
    io.projectmagnest.collections.ui.CollectionsFeatureImpl().addToRegistry()
    io.projectmagnest.item.ui.ItemFeatureImpl().addToRegistry()
    io.projectmagnest.trash.ui.TrashFeatureImpl().addToRegistry()
    // </arch-spec:feature-registrations>
}
