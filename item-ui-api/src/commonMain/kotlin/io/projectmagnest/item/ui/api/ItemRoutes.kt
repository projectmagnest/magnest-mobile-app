package io.projectmagnest.item.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/** Routes of the item view, namespaced `"item/<screen>"`. */
object ItemRoutes {

    const val ARG_ID = "id"

    /** The grid the user came from, one of the `IN_` values. Without it there is nothing to swipe to. */
    const val ARG_IN = "in"
    const val ARG_COLLECTION = "collectionId"
    const val ARG_SECTION = "sectionId"

    const val IN_LIBRARY = "library"
    const val IN_UNSORTED = "unsorted"
    const val IN_COLLECTION = "collection"

    /** The images of a collection that are in none of its sections. */
    const val IN_OUTSIDE_SECTIONS = "outside-sections"
    const val IN_SECTION = "section"

    /** One image, full screen. */
    const val VIEW = "item/view/{$ARG_ID}?$ARG_IN={$ARG_IN}&$ARG_COLLECTION={$ARG_COLLECTION}&$ARG_SECTION={$ARG_SECTION}"

    /** Only this image. */
    fun single(id: String) = "item/view/${UrlEncoder.encode(id)}"

    fun inLibrary(id: String) = "${single(id)}?$ARG_IN=$IN_LIBRARY"

    fun inUnsorted(id: String) = "${single(id)}?$ARG_IN=$IN_UNSORTED"

    fun inCollection(id: String, collectionId: String) = inPlace(id, IN_COLLECTION, collectionId)

    fun inOutsideSections(id: String, collectionId: String) = inPlace(id, IN_OUTSIDE_SECTIONS, collectionId)

    fun inSection(id: String, collectionId: String, sectionId: String) =
        "${inPlace(id, IN_SECTION, collectionId)}&$ARG_SECTION=${UrlEncoder.encode(sectionId)}"

    private fun inPlace(id: String, place: String, collectionId: String) =
        "${single(id)}?$ARG_IN=$place&$ARG_COLLECTION=${UrlEncoder.encode(collectionId)}"
}
