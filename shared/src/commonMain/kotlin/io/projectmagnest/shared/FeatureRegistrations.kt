package io.projectmagnest.shared

import io.projectmagnest.saving.domain.choices.SaveSection
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.item.ui.api.ItemRoutes
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.saving.ui.SaveInto
import io.projectmagnest.saving.ui.api.SavingRoutes
import io.projectmagnest.settings.ui.api.SettingsRoutes
import io.projectmagnest.trash.ui.api.TrashRoutes

/**
 * One line per feature, so `AppNavHost` can attach its destinations on both platforms.
 *
 * Features whose screens lead into a sibling feature receive those routes here, as constructor arguments ("host-supplied
 * seams"), because sibling `:x-ui` modules may not depend on each other. The installer and the add-feature skill add lines
 * inside the marker block. Scale-up path: contributions into a `Set<FeatureApi>`.
 */
internal fun registerFeatures() {
    // <arch-spec:feature-registrations>
    io.projectmagnest.connect.ui.ConnectFeatureImpl(
        contentRoute = CONTENT_ROUTE,
        addAddressRoute = SettingsRoutes.ADD_ADDRESS,
    ).addToRegistry()
    io.projectmagnest.library.ui.LibraryFeatureImpl(
        uploadsRoute = SavingRoutes.QUEUE,
        rememberAddImages = { rememberAddImages(into = null) },
        imageRoute = ItemRoutes::inLibrary,
        trashRoute = TrashRoutes.MAIN,
    ).addToRegistry()
    io.projectmagnest.settings.ui.SettingsFeatureImpl(
        homeNetworkRoute = ConnectRoutes::homeNetwork,
        uploadsRoute = SavingRoutes.QUEUE,
    ).addToRegistry()
    io.projectmagnest.saving.ui.SavingFeatureImpl(imageRoute = ::uploadedImageRoute).addToRegistry()
    io.projectmagnest.collections.ui.CollectionsFeatureImpl(
        rememberAddImages = { id, name, section ->
            rememberAddImages(SaveInto(id, name, section?.let { SaveSection(it.id, it.name) }))
        },
        imageRoute = ::imageRoute,
    ).addToRegistry()
    io.projectmagnest.item.ui.ItemFeatureImpl().addToRegistry()
    io.projectmagnest.trash.ui.TrashFeatureImpl().addToRegistry()
    io.projectmagnest.home.ui.HomeFeatureImpl().addToRegistry()
    // </arch-spec:feature-registrations>
}

/** The item view of an image from the upload queue: on its own (MOB-IMG-12), a hidden one inside its collection (CORE-HID-5). */
internal fun uploadedImageRoute(id: String, collectionId: String?): String =
    if (collectionId == null) ItemRoutes.single(id) else ItemRoutes.inCollection(id, collectionId)

/** The item view of an image, opened from [grid]: it goes through the images of that grid. */
internal fun imageRoute(id: String, grid: ImageGrid): String = when (grid) {
    ImageGrid.Library -> ItemRoutes.inLibrary(id)
    ImageGrid.Unsorted -> ItemRoutes.inUnsorted(id)
    is ImageGrid.Collection -> ItemRoutes.inCollection(id, grid.id)
    is ImageGrid.OutsideSections -> ItemRoutes.inOutsideSections(id, grid.collectionId)
    is ImageGrid.Section -> ItemRoutes.inSection(id, grid.collectionId, grid.id)
}
