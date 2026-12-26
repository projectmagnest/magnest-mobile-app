package io.projectmagnest.library.domain.kept

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.KeptContent
import io.projectmagnest.content.ServerImage
import io.projectmagnest.files.local.LocalFiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** The newest images of a library as a file on the phone, one file per owner. The previews are kept by `KeptImages`. */
@Inject
@SingleIn(AppScope::class)
class KeptLibrary internal constructor(files: LocalFiles, json: Json) {

    private val content = KeptContent("library", ListSerializer(KeptImageDto.serializer()), files, json)

    internal fun images(owner: SessionOwner): Flow<List<ServerImage>> =
        content.of(owner).map { images -> images.orEmpty().map { it.toDomain() } }

    internal suspend fun write(owner: SessionOwner, images: List<ServerImage>) = content.write(owner, images.map { it.toDto() })

    internal suspend fun remove(owner: SessionOwner, ids: Set<String>) =
        content.update(owner) { images -> images.filterNot { it.id in ids } }

    internal suspend fun isEmpty(owner: SessionOwner): Boolean = content.isEmpty(owner)

    /** Returns whether anything of another owner was there. */
    internal suspend fun deleteAllBut(owner: SessionOwner?): Boolean = content.deleteAllBut(owner)
}

@Serializable
internal data class KeptImageDto(
    val id: String,
    val width: Int,
    val height: Int,
    val savedAt: Instant,
    val title: String? = null,
    val animatedFormat: String? = null,
)

private fun ServerImage.toDto() = KeptImageDto(id, width, height, savedAt, title, animatedFormat)

private fun KeptImageDto.toDomain() = ServerImage(id, width, height, savedAt, title, animatedFormat)
