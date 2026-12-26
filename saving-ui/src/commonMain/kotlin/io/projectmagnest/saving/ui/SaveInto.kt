package io.projectmagnest.saving.ui

/**
 * The place that is chosen when the sheet opens, because the images were added from there (MOB-LIB-3).
 *
 * @param collectionId `null` for Unsorted.
 * @param name of the collection: this phone may not know it yet.
 */
data class SaveInto(val collectionId: String?, val name: String?)
