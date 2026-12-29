package io.projectmagnest.saving.ui

import io.projectmagnest.saving.domain.choices.SaveSection

/**
 * The place that is chosen when the sheet opens, because the images were added from there (MOB-LIB-3).
 *
 * @param collectionId `null` for Unsorted.
 * @param name of the collection: this phone may not know it yet.
 * @param section of the collection, when the images were added from its page.
 */
data class SaveInto(val collectionId: String?, val name: String?, val section: SaveSection? = null)
