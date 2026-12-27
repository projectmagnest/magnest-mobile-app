package io.projectmagnest.collections.domain

import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.OpenedGridHolder
import io.projectmagnest.content.OpenedGrid
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.collections.domain.kept.CollectionsKeeper
import io.projectmagnest.collections.domain.kept.KeptCollections
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.smallPreviewUrl
import io.projectmagnest.files.FileUrlResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@Inject
@ContributesBinding(AppScope::class, binding = binding<CollectionsInteractor>())
class DefaultCollectionsInteractor internal constructor(
    private val lists: CollectionLists,
    private val images: ImageLists,
    private val keptCollections: KeptCollections,
    private val keeper: CollectionsKeeper,
    private val files: FileUrlResolver,
    private val contentChanges: ContentChanges,
    private val opened: OpenedGridHolder,
    session: ContentSession,
    editor: CollectionEditor,
    actions: EditActions,
    compressing: CompressActions,
) : CollectionsInteractor, ContentSession by session, CollectionEditor by editor, EditActions by actions, CompressActions by compressing {

    override val changes: StateFlow<ChangedContent> = contentChanges.state

    override fun kept(owner: SessionOwner): Flow<List<CollectionEntry>> = keptCollections.entries(owner)

    override suspend fun loadPage(owner: SessionOwner, cursor: String?, size: Int): ListPageResult<CollectionEntry> {
        val result = lists.page(cursor, size)
        if (cursor == null && result is ListPageResult.Loaded) keeper.keep(owner, result.items)
        return result
    }

    override suspend fun entry(id: String?): CollectionEntryResult = lists.entry(id).also { result ->
        if (id != null && result == CollectionEntryResult.Failed(ListFailure.Gone)) contentChanges.onGone(id)
    }

    override suspend fun loadImages(id: String?, cursor: String?, size: Int): ListPageResult<ServerImage> {
        val result = images.page(gridOf(id), cursor, size)
        if (id != null && result == ListPageResult.Failed(ListFailure.Gone)) contentChanges.onGone(id)
        return result
    }

    override fun previewUrl(imageId: String): String? = files.smallPreviewUrl(imageId)

    override fun onOpen(id: String?, name: String?, images: List<ServerImage>) = opened.open(OpenedGrid(gridOf(id), images, name))

    private fun gridOf(id: String?) = if (id == null) ImageGrid.Unsorted else ImageGrid.Collection(id)
}
