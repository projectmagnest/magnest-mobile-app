package io.projectmagnest.collections.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/** Routes of the collections feature, namespaced `"collections/<screen>"`. */
object CollectionsRoutes {
    const val ARG_ID = "id"

    /** The list of collections. */
    const val MAIN = "collections/main"

    /** The images of one collection. */
    const val COLLECTION = "collections/collection/{$ARG_ID}"

    /** The images in no collection. */
    const val UNSORTED = "collections/unsorted"

    fun collection(id: String) = "collections/collection/${UrlEncoder.encode(id)}"
}
