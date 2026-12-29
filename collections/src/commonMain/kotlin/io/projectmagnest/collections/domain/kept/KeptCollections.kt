package io.projectmagnest.collections.domain.kept

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.KeptContent
import io.projectmagnest.files.local.LocalFiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The start of the list of collections as a file on the phone, one file per owner. */
@Inject
@SingleIn(AppScope::class)
class KeptCollections internal constructor(files: LocalFiles, json: Json) {

    private val content = KeptContent("collections", ListSerializer(KeptEntryDto.serializer()), files, json)

    internal fun entries(owner: SessionOwner): Flow<List<CollectionEntry>> =
        content.of(owner).map { entries -> entries.orEmpty().map { it.toDomain() } }

    internal suspend fun write(owner: SessionOwner, entries: List<CollectionEntry>) = content.write(owner, entries.map { it.toDto() })

    internal suspend fun remove(owner: SessionOwner, ids: Set<String>) =
        content.update(owner) { entries -> entries.map { it.toDomain() }.without(ids).map { it.toDto() } }

    internal suspend fun deleteAllBut(owner: SessionOwner?): Boolean = content.deleteAllBut(owner)
}

/** Neither these collections nor these images among the previews. */
internal fun List<CollectionEntry>.without(ids: Set<String>): List<CollectionEntry> = mapNotNull { entry ->
    when (entry) {
        is CollectionEntry.Unsorted -> entry.copy(newestImages = entry.newestImages - ids)
        is CollectionEntry.Collection -> entry.copy(newestImages = entry.newestImages - ids).takeIf { it.id !in ids }
    }
}

/** @param id `null` for Unsorted. */
@Serializable
internal data class KeptEntryDto(
    val id: String? = null,
    val name: String = "",
    val description: String? = null,
    val imageCount: Long,
    val newestImages: List<String>,
    val sectionCount: Int = 0,
    /** `null`: kept by a version of the app that did not know it. */
    val imagesOutsideSections: Long? = null,
    val isHidden: Boolean = false,
)

private fun CollectionEntry.toDto() = when (this) {
    is CollectionEntry.Unsorted -> KeptEntryDto(imageCount = imageCount, newestImages = newestImages)
    is CollectionEntry.Collection ->
        KeptEntryDto(id, name, description, imageCount, newestImages, sectionCount, imagesOutsideSections, isHidden)
}

private fun KeptEntryDto.toDomain() =
    if (id == null) {
        CollectionEntry.Unsorted(imageCount, newestImages)
    } else {
        CollectionEntry.Collection(
            id,
            name,
            description,
            imageCount,
            newestImages,
            sectionCount,
            imagesOutsideSections ?: imageCount,
            isHidden,
        )
    }
