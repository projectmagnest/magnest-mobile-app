package io.projectmagnest.editing

import io.projectmagnest.editing.resources.editing_hidden_trashed_to_unsorted
import io.projectmagnest.editing.resources.editing_hidden_trashed_with_images
import io.projectmagnest.editing.resources.editing_hidden_trashed_empty
import io.projectmagnest.editing.resources.editing_hidden_trashed
import io.projectmagnest.editing.resources.editing_show_unknown
import io.projectmagnest.editing.resources.editing_hide_unknown
import io.projectmagnest.editing.resources.editing_show_failed
import io.projectmagnest.editing.resources.editing_hide_failed
import io.projectmagnest.editing.resources.editing_shown_unknown_count
import io.projectmagnest.editing.resources.editing_shown_done
import io.projectmagnest.editing.resources.editing_hidden_unknown_count
import io.projectmagnest.editing.resources.editing_hidden_none
import io.projectmagnest.editing.resources.editing_hidden_done
import io.projectmagnest.editing.resources.editing_compressing_partly
import io.projectmagnest.editing.resources.editing_compress_summary
import io.projectmagnest.editing.resources.editing_compressing
import io.projectmagnest.editing.resources.editing_compress_many_unknown
import io.projectmagnest.editing.resources.editing_compress_many_failed
import io.projectmagnest.editing.resources.editing_compressing_many
import io.projectmagnest.editing.resources.editing_compress_summary_failed
import io.projectmagnest.editing.resources.editing_compress_failed
import io.projectmagnest.editing.resources.editing_compress_animated
import io.projectmagnest.editing.resources.editing_compressed_shared
import io.projectmagnest.editing.resources.editing_compress_unknown
import io.projectmagnest.editing.resources.editing_compressed
import io.projectmagnest.editing.resources.editing_compress_already
import io.projectmagnest.editing.resources.editing_compressed_freed
import io.projectmagnest.editing.resources.editing_compress_not_smaller
import io.projectmagnest.editing.resources.editing_compress_gone
import io.projectmagnest.libui.ui.text.fileSize
import io.projectmagnest.content.NotCompressed
import io.projectmagnest.editing.resources.editing_delete_gone
import io.projectmagnest.editing.resources.editing_empty_unknown
import io.projectmagnest.editing.resources.editing_images_delete_failed
import io.projectmagnest.editing.resources.editing_collection_deleted
import io.projectmagnest.editing.resources.editing_images_partly_restored
import io.projectmagnest.editing.resources.editing_open
import io.projectmagnest.editing.resources.editing_delete_failed
import io.projectmagnest.editing.resources.editing_trash_emptied
import io.projectmagnest.editing.resources.editing_empty_failed
import io.projectmagnest.editing.resources.editing_images_delete_unknown
import io.projectmagnest.editing.resources.editing_images_partly_deleted
import io.projectmagnest.editing.resources.editing_delete_unknown
import io.projectmagnest.editing.resources.editing_image_back_in_unsorted
import io.projectmagnest.editing.resources.editing_image_back_in
import io.projectmagnest.editing.resources.editing_images_deleted
import io.projectmagnest.content.EditFailure
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.PluralStringResource
import io.projectmagnest.editing.resources.editing_images_restore_failed
import io.projectmagnest.editing.resources.editing_images_partly_trashed
import io.projectmagnest.editing.resources.editing_images_restored
import io.projectmagnest.editing.resources.editing_images_put_back
import io.projectmagnest.editing.resources.editing_images_partly_taken_out
import io.projectmagnest.editing.resources.editing_images_add_unknown
import io.projectmagnest.editing.resources.editing_images_take_out_failed
import io.projectmagnest.editing.resources.editing_images_were_in
import io.projectmagnest.editing.resources.editing_images_trash_failed
import io.projectmagnest.editing.resources.editing_images_added
import io.projectmagnest.editing.resources.editing_images_restore_unknown
import io.projectmagnest.editing.resources.editing_images_partly_added
import io.projectmagnest.editing.resources.editing_images_move_failed
import io.projectmagnest.editing.resources.editing_images_move_missing
import io.projectmagnest.editing.resources.editing_images_move_unknown
import io.projectmagnest.editing.resources.editing_images_moved
import io.projectmagnest.editing.resources.editing_images_moved_back
import io.projectmagnest.editing.resources.editing_images_moved_back_section_gone
import io.projectmagnest.editing.resources.editing_images_moved_out
import io.projectmagnest.editing.resources.editing_images_partly_moved
import io.projectmagnest.editing.resources.editing_section_gone
import io.projectmagnest.editing.resources.editing_images_add_failed
import io.projectmagnest.editing.resources.editing_images_taken_out
import io.projectmagnest.editing.resources.editing_images_trashed
import io.projectmagnest.editing.resources.editing_collection_gone
import io.projectmagnest.editing.resources.editing_images_missing
import io.projectmagnest.editing.resources.editing_images_trash_unknown
import io.projectmagnest.editing.resources.editing_images_take_out_unknown
import io.projectmagnest.editing.resources.editing_image_was_in
import io.projectmagnest.editing.resources.editing_images_added_to_many
import org.jetbrains.compose.resources.pluralStringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metro.Inject
import io.projectmagnest.content.EditAction
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.EditNotice
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_collection_restored
import io.projectmagnest.editing.resources.editing_collection_restored_as
import io.projectmagnest.editing.resources.editing_collection_trashed
import io.projectmagnest.editing.resources.editing_not_allowed
import io.projectmagnest.editing.resources.editing_restore_failed
import io.projectmagnest.editing.resources.editing_restore_gone
import io.projectmagnest.editing.resources.editing_restore_unknown
import io.projectmagnest.editing.resources.editing_retry
import io.projectmagnest.editing.resources.editing_section_deleted
import io.projectmagnest.editing.resources.editing_section_deleted_empty
import io.projectmagnest.editing.resources.editing_section_deleted_unknown
import io.projectmagnest.editing.resources.editing_section_delete_failed
import io.projectmagnest.editing.resources.editing_section_delete_unknown
import io.projectmagnest.editing.resources.editing_section_restored
import io.projectmagnest.editing.resources.editing_section_restore_failed
import io.projectmagnest.editing.resources.editing_section_restore_gone
import io.projectmagnest.editing.resources.editing_section_restore_unknown
import io.projectmagnest.editing.resources.editing_signed_out
import io.projectmagnest.editing.resources.editing_trash_failed
import io.projectmagnest.editing.resources.editing_trash_unknown
import io.projectmagnest.editing.resources.editing_undo
import io.projectmagnest.libui.ui.compose.uikit.BottomMessageData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomMessageHost
import org.jetbrains.compose.resources.stringResource

/** How a change went, with "Undo", above every screen: the change outlives the one it was made on. Placed by the host. */
@Inject
class EditMessages(private val actions: EditActions) {

    /**
     * @param onOpenImage "Open" after an image left the trash.
     * @param isHeld they wait: the launch artwork is still on screen.
     * @param bottomPadding what lies at the bottom of [content] and must stay reachable.
     */
    @Composable
    fun Host(
        onOpenImage: (id: String) -> Unit,
        modifier: Modifier = Modifier,
        bottomPadding: Dp = 0.dp,
        isHeld: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val shown by actions.editNotice.collectAsStateWithLifecycle()
        MagnestBottomMessageHost(
            data = shown?.takeUnless { isHeld }?.toMessage(),
            onAction = {
                shown?.let {
                    // It also takes the notice away.
                    actions.onNoticeAction(it.number)
                    (it.notice as? EditNotice.ImageBroughtBack)?.let { image -> onOpenImage(image.id) }
                }
            },
            onTimeout = { shown?.let { actions.onNoticeSeen(it.number) } },
            modifier = modifier,
            bottomPadding = bottomPadding,
            content = content,
        )
    }
}

@Composable
private fun ShownNotice.toMessage(): BottomMessageData {
    val undo = stringResource(Res.string.editing_undo)
    return when (val notice = notice) {
        is EditNotice.CollectionTrashed -> BottomMessageData(number, notice.text(), undo)
        is EditNotice.CollectionRestored -> {
            val isSame = notice.name == notice.oldName
            val text = if (isSame) Res.string.editing_collection_restored else Res.string.editing_collection_restored_as
            BottomMessageData(number, stringResource(text, notice.name))
        }
        is EditNotice.CollectionHidden -> BottomMessageData(number, notice.text(), undo)
        is EditNotice.CollectionShown -> BottomMessageData(number, notice.text())
        is EditNotice.SectionDeleted -> BottomMessageData(number, notice.text(), undo)
        is EditNotice.SectionRestored -> {
            val isSame = notice.name == notice.oldName
            val text = if (isSame) Res.string.editing_section_restored else Res.string.editing_collection_restored_as
            BottomMessageData(number, stringResource(text, notice.name))
        }
        is EditNotice.ImagesTrashed -> BottomMessageData(number, notice.text(), undo)
        is EditNotice.ImagesRestored -> {
            val count = notice.ids.size
            val text = if (count < notice.asked) {
                stringResource(Res.string.editing_images_partly_restored, count, notice.asked)
            } else {
                counted(Res.plurals.editing_images_restored, count)
            }
            BottomMessageData(number, text)
        }
        is EditNotice.ImageBroughtBack -> {
            val text = if (notice.collections.isEmpty()) {
                stringResource(Res.string.editing_image_back_in_unsorted)
            } else {
                stringResource(Res.string.editing_image_back_in, notice.collections.joinToString())
            }
            BottomMessageData(number, text, stringResource(Res.string.editing_open))
        }
        is EditNotice.ImagesDeleted -> {
            val text = if (notice.count < notice.asked) {
                stringResource(Res.string.editing_images_partly_deleted, notice.count, notice.asked)
            } else {
                counted(Res.plurals.editing_images_deleted, notice.count)
            }
            BottomMessageData(number, text)
        }
        is EditNotice.CollectionDeleted -> BottomMessageData(number, stringResource(Res.string.editing_collection_deleted, notice.name))
        is EditNotice.ImageCompressed -> {
            val freed = notice.freedBytes
            val text = when {
                freed == null -> stringResource(Res.string.editing_compressed)
                freed > 0 -> stringResource(Res.string.editing_compressed_freed, fileSize(freed))
                else -> stringResource(Res.string.editing_compressed_shared)
            }
            BottomMessageData(number, text)
        }
        is EditNotice.ImagesCompressing -> {
            val count = notice.count
            val asked = notice.asked
            val text = when {
                count == null || asked == null -> stringResource(Res.string.editing_compressing)
                count < asked -> stringResource(Res.string.editing_compressing_partly, count, asked)
                else -> counted(Res.plurals.editing_compressing_many, count)
            }
            BottomMessageData(number, text)
        }
        is EditNotice.ImagesCompressed -> {
            val result = notice.summary
            val freed = fileSize(result.freedBytes)
            val text = if (result.failed == 0) {
                stringResource(Res.string.editing_compress_summary, result.compressed, result.skipped, freed)
            } else {
                stringResource(Res.string.editing_compress_summary_failed, result.compressed, result.skipped, result.failed, freed)
            }
            BottomMessageData(number, text)
        }
        is EditNotice.ImageNotCompressed -> {
            val text = when (notice.reason) {
                NotCompressed.NotSmaller -> Res.string.editing_compress_not_smaller
                NotCompressed.Animated -> Res.string.editing_compress_animated
                NotCompressed.AlreadyCompressed -> Res.string.editing_compress_already
            }
            BottomMessageData(number, stringResource(text))
        }
        is EditNotice.TrashEmptied -> BottomMessageData(number, stringResource(Res.string.editing_trash_emptied))
        is EditNotice.ImagesAdded -> BottomMessageData(number, notice.text())
        is EditNotice.ImagesTakenOut -> {
            val name = notice.collection.name
            val text = if (notice.count < notice.asked) {
                stringResource(Res.string.editing_images_partly_taken_out, notice.count, notice.asked, name)
            } else {
                pluralStringResource(Res.plurals.editing_images_taken_out, notice.count, notice.count, name)
            }
            BottomMessageData(number, text, undo.takeIf { notice.places.isNotEmpty() })
        }
        is EditNotice.ImagesMoved -> BottomMessageData(number, notice.text(), undo.takeIf { notice.before.isNotEmpty() })
        is EditNotice.ImagesMovedBack -> {
            val text = when {
                notice.isSectionGone -> Res.plurals.editing_images_moved_back_section_gone
                else -> Res.plurals.editing_images_moved_back
            }
            BottomMessageData(number, counted(text, notice.ids.size))
        }
        is EditNotice.ImagesPutBack ->
            BottomMessageData(
                number,
                pluralStringResource(Res.plurals.editing_images_put_back, notice.count, notice.count, notice.collection.name),
            )
        is EditNotice.NotDone ->
            BottomMessageData(number, notice.text(), if (notice.canRetry) stringResource(Res.string.editing_retry) else null)
    }
}

@Composable
private fun counted(text: PluralStringResource, count: Int) = pluralStringResource(text, count, count)

/** Of a hidden collection it says where its images are now (CORE-HID-6). */
@Composable
private fun EditNotice.CollectionTrashed.text(): String {
    val hidden = hidden ?: return stringResource(Res.string.editing_collection_trashed, name)
    val count = hidden.check.onlyHere.toCount()
    return when {
        hidden.check.images == 0L -> stringResource(Res.string.editing_hidden_trashed_empty, name)
        count == 0 -> stringResource(Res.string.editing_hidden_trashed, name)
        hidden.withImages -> pluralStringResource(Res.plurals.editing_hidden_trashed_with_images, count, name, count)
        else -> pluralStringResource(Res.plurals.editing_hidden_trashed_to_unsorted, count, name, count)
    }
}

@Composable
private fun EditNotice.CollectionHidden.text(): String = when (val count = images?.toCount()) {
    null -> stringResource(Res.string.editing_hidden_unknown_count, collection.name)
    0 -> stringResource(Res.string.editing_hidden_none, collection.name)
    else -> pluralStringResource(Res.plurals.editing_hidden_done, count, collection.name, count)
}

@Composable
private fun EditNotice.CollectionShown.text(): String = when (val count = images?.toCount()) {
    null, 0 -> stringResource(Res.string.editing_shown_unknown_count, name)
    else -> pluralStringResource(Res.plurals.editing_shown_done, count, name, count)
}

private fun Long.toCount() = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

@Composable
private fun EditNotice.SectionDeleted.text(): String = when (val count = imagesBack?.toCount()) {
    null -> stringResource(Res.string.editing_section_deleted_unknown, section.name)
    0 -> stringResource(Res.string.editing_section_deleted_empty, section.name)
    else -> pluralStringResource(Res.plurals.editing_section_deleted, count, section.name, count)
}

@Composable
private fun EditNotice.ImagesTrashed.text(): String {
    val count = ids.size
    if (count < asked) return stringResource(Res.string.editing_images_partly_trashed, count, asked)
    val trashed = counted(Res.plurals.editing_images_trashed, count)
    if (inCollections == 0) return trashed
    return trashed + " " + counted(if (count == 1) Res.plurals.editing_image_was_in else Res.plurals.editing_images_were_in, inCollections)
}

@Composable
private fun EditNotice.ImagesAdded.text(): String {
    val collection = collections.singleOrNull()
    val added = when {
        count + missing < asked -> stringResource(Res.string.editing_images_partly_added, count, asked)
        collection != null -> pluralStringResource(Res.plurals.editing_images_added, count, count, collection.name)
        else -> pluralStringResource(Res.plurals.editing_images_added_to_many, count, count, collections.size)
    }
    return if (missing == 0) added else added + " " + counted(Res.plurals.editing_images_missing, missing)
}

@Composable
private fun EditNotice.ImagesMoved.text(): String {
    val count = before.size
    val to = to?.name
    if (count == 0) return counted(Res.plurals.editing_images_move_missing, missing)
    val moved = when {
        count + missing < asked -> stringResource(Res.string.editing_images_partly_moved, count, asked)
        to != null -> pluralStringResource(Res.plurals.editing_images_moved, count, count, to)
        else -> counted(Res.plurals.editing_images_moved_out, count)
    }
    return if (missing == 0) moved else moved + " " + counted(Res.plurals.editing_images_move_missing, missing)
}

/** The words for one kind of change that is not done. */
private class NotDoneTexts(val failed: PluralStringResource, val unknown: StringResource)

private val TrashTexts = NotDoneTexts(Res.plurals.editing_images_trash_failed, Res.string.editing_images_trash_unknown)
private val RestoreTexts = NotDoneTexts(Res.plurals.editing_images_restore_failed, Res.string.editing_images_restore_unknown)
private val DeleteTexts = NotDoneTexts(Res.plurals.editing_images_delete_failed, Res.string.editing_images_delete_unknown)
private val AddTexts = NotDoneTexts(Res.plurals.editing_images_add_failed, Res.string.editing_images_add_unknown)
private val MoveTexts = NotDoneTexts(Res.plurals.editing_images_move_failed, Res.string.editing_images_move_unknown)
private val TakeOutTexts = NotDoneTexts(Res.plurals.editing_images_take_out_failed, Res.string.editing_images_take_out_unknown)

@Composable
private fun EditNotice.NotDone.text(): String = when (val action = action) {
    is EditAction.TrashCollection -> collectionText(action.name, isTrash = true)
    is EditAction.RestoreCollection -> collectionText(action.name, isTrash = false)
    is EditAction.SetHidden -> if (reason.isKnown) {
        val failed = if (action.isHidden) Res.string.editing_hide_failed else Res.string.editing_show_failed
        listOfNotNull(stringResource(failed, action.collection.name), reason.why()).joinToString(" ")
    } else {
        stringResource(if (action.isHidden) Res.string.editing_hide_unknown else Res.string.editing_show_unknown, action.collection.name)
    }
    is EditAction.DeleteSection -> if (reason.isKnown) {
        listOfNotNull(stringResource(Res.string.editing_section_delete_failed, action.section.name), reason.why()).joinToString(" ")
    } else {
        stringResource(Res.string.editing_section_delete_unknown, action.section.name)
    }
    is EditAction.RestoreSection -> when {
        !reason.isKnown -> stringResource(Res.string.editing_section_restore_unknown, action.section.name)
        reason.failure == ListFailure.SectionGone -> stringResource(Res.string.editing_section_restore_gone, action.section.name)
        reason.failure == ListFailure.Gone -> stringResource(Res.string.editing_collection_gone)
        else ->
            listOfNotNull(stringResource(Res.string.editing_section_restore_failed, action.section.name), reason.why()).joinToString(" ")
    }
    is EditAction.TrashImages -> imagesText(TrashTexts, action.ids.size)
    is EditAction.RestoreImages -> imagesText(RestoreTexts, action.ids.size)
    is EditAction.AddImages -> imagesText(AddTexts, action.ids.size)
    is EditAction.DeleteImages -> imagesText(DeleteTexts, action.ids.size)
    is EditAction.DeleteCollection -> when {
        !reason.isKnown -> stringResource(Res.string.editing_delete_unknown, action.name)
        reason.failure == ListFailure.Gone -> stringResource(Res.string.editing_delete_gone, action.name)
        else -> listOfNotNull(stringResource(Res.string.editing_delete_failed, action.name), reason.why()).joinToString(" ")
    }
    is EditAction.CompressImage -> when {
        !reason.isKnown -> stringResource(Res.string.editing_compress_unknown)
        reason.failure == ListFailure.Gone -> stringResource(Res.string.editing_compress_gone)
        else -> listOfNotNull(stringResource(Res.string.editing_compress_failed), reason.why()).joinToString(" ")
    }
    is EditAction.CompressImages -> when {
        !reason.isKnown -> stringResource(Res.string.editing_compress_many_unknown)
        else -> listOfNotNull(stringResource(Res.string.editing_compress_many_failed), reason.why()).joinToString(" ")
    }
    is EditAction.EmptyTrash -> when {
        !reason.isKnown -> stringResource(Res.string.editing_empty_unknown)
        else -> listOfNotNull(stringResource(Res.string.editing_empty_failed), reason.why()).joinToString(" ")
    }
    is EditAction.TakeOutImages -> imagesText(TakeOutTexts, action.ids.size)
    is EditAction.PutBackImages -> imagesText(AddTexts, action.places.size)
    is EditAction.MoveImages -> imagesText(MoveTexts, action.ids.size)
    is EditAction.MoveImagesBack -> imagesText(MoveTexts, action.places.size)
}

@Composable
private fun EditNotice.NotDone.imagesText(texts: NotDoneTexts, count: Int): String {
    if (!reason.isKnown) return stringResource(texts.unknown)
    val why = when (reason.failure) {
        ListFailure.Gone -> stringResource(Res.string.editing_collection_gone)
        ListFailure.SectionGone -> stringResource(Res.string.editing_section_gone)
        else -> reason.why()
    }
    return listOfNotNull(counted(texts.failed, count), why).joinToString(" ")
}

@Composable
private fun EditNotice.NotDone.collectionText(name: String, isTrash: Boolean): String {
    if (!reason.isKnown) return stringResource(if (isTrash) Res.string.editing_trash_unknown else Res.string.editing_restore_unknown, name)
    if (!isTrash && reason.failure == ListFailure.Gone) return stringResource(Res.string.editing_restore_gone, name)
    val failed = stringResource(if (isTrash) Res.string.editing_trash_failed else Res.string.editing_restore_failed, name)
    return listOfNotNull(failed, reason.why()).joinToString(" ")
}

@Composable
private fun EditFailure.why(): String? = failure.why()

@Composable
internal fun ListFailure.why(): String? = when (this) {
    ListFailure.NotAllowed -> stringResource(Res.string.editing_not_allowed)
    ListFailure.SessionExpired -> stringResource(Res.string.editing_signed_out)
    ListFailure.Unavailable, ListFailure.Gone, ListFailure.SectionGone -> null
}
