package io.projectmagnest.collections.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.collections.domain.kept.CollectionsKeeper
import io.projectmagnest.collections.domain.kept.KeptCollections
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.smallPreviewUrl
import io.projectmagnest.files.FileUrlResolver
import kotlinx.coroutines.flow.Flow

@Inject
@ContributesBinding(AppScope::class, binding = binding<CollectionsInteractor>())
class DefaultCollectionsInteractor internal constructor(
    private val lists: CollectionLists,
    private val keptCollections: KeptCollections,
    private val keeper: CollectionsKeeper,
    private val files: FileUrlResolver,
    session: ContentSession,
) : CollectionsInteractor, ContentSession by session {

    override fun kept(owner: SessionOwner): Flow<List<CollectionEntry>> = keptCollections.entries(owner)

    override suspend fun loadPage(owner: SessionOwner, cursor: String?, size: Int): ListPageResult<CollectionEntry> {
        val result = lists.page(cursor, size)
        if (cursor == null && result is ListPageResult.Loaded) keeper.keep(owner, result.items)
        return result
    }

    override fun previewUrl(imageId: String): String? = files.smallPreviewUrl(imageId)
}
