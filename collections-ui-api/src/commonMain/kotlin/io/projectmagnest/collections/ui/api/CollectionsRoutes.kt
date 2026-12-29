package io.projectmagnest.collections.ui.api

import io.projectmagnest.libcommon.text.UrlEncoder

/** Routes of the collections feature, namespaced `"collections/<screen>"`. */
object CollectionsRoutes {
    const val ARG_ID = "id"
    const val ARG_SECTION = "sectionId"

    /** The list of collections. */
    const val MAIN = "collections/main"

    /** The images of one collection. */
    const val COLLECTION = "collections/collection/{$ARG_ID}"

    /** The images in one section of a collection. */
    const val SECTION = "collections/collection/{$ARG_ID}/section/{$ARG_SECTION}"

    /** The images in no collection. */
    const val UNSORTED = "collections/unsorted"

    fun section(collectionId: String, id: String) = "${collection(collectionId)}/section/${UrlEncoder.encode(id)}"

    fun collection(id: String) = "collections/collection/${UrlEncoder.encode(id)}"
}
