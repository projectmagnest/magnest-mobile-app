package io.projectmagnest.item.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/** Routes of the item view, namespaced `"item/<screen>"`. */
object ItemRoutes {

    const val ARG_ID = "id"

    /** The grid the user came from, one of [IN_LIBRARY], [IN_UNSORTED] and [IN_COLLECTION]. Without it there is nothing to swipe to. */
    const val ARG_IN = "in"
    const val ARG_COLLECTION = "collectionId"

    const val IN_LIBRARY = "library"
    const val IN_UNSORTED = "unsorted"
    const val IN_COLLECTION = "collection"

    /** One image, full screen. */
    const val VIEW = "item/view/{$ARG_ID}?$ARG_IN={$ARG_IN}&$ARG_COLLECTION={$ARG_COLLECTION}"

    /** Only this image. */
    fun single(id: String) = "item/view/${UrlEncoder.encode(id)}"

    fun inLibrary(id: String) = "${single(id)}?$ARG_IN=$IN_LIBRARY"

    /** @param collectionId `null` for Unsorted. */
    fun inCollection(id: String, collectionId: String?) =
        if (collectionId == null) {
            "${single(id)}?$ARG_IN=$IN_UNSORTED"
        } else {
            "${single(id)}?$ARG_IN=$IN_COLLECTION&$ARG_COLLECTION=${UrlEncoder.encode(collectionId)}"
        }
}
