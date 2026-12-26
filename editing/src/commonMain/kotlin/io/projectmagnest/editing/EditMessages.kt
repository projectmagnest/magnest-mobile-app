package io.projectmagnest.editing

import io.projectmagnest.editing.resources.editing_image_restore_failed
import io.projectmagnest.editing.resources.editing_image_trash_failed
import io.projectmagnest.editing.resources.editing_image_restore_unknown
import io.projectmagnest.editing.resources.editing_image_trash_unknown
import io.projectmagnest.editing.resources.editing_image_restored
import io.projectmagnest.editing.resources.editing_image_was_in
import io.projectmagnest.editing.resources.editing_image_trashed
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

    /** @param bottomPadding what lies at the bottom of [content] and must stay reachable. */
    @Composable
    fun Host(modifier: Modifier = Modifier, bottomPadding: Dp = 0.dp, content: @Composable () -> Unit) {
        val shown by actions.editNotice.collectAsStateWithLifecycle()
        MagnestBottomMessageHost(
            data = shown?.toMessage(),
            onAction = { shown?.let { actions.onNoticeAction(it.number) } },
            onTimeout = { shown?.let { actions.onNoticeSeen(it.number) } },
            modifier = modifier,
            bottomPadding = bottomPadding,
            content = content,
        )
    }
}

@Composable
private fun ShownNotice.toMessage(): BottomMessageData = when (val notice = notice) {
    is EditNotice.CollectionTrashed ->
        BottomMessageData(
            number,
            stringResource(Res.string.editing_collection_trashed, notice.name),
            stringResource(Res.string.editing_undo),
        )
    is EditNotice.CollectionRestored -> {
        val text = if (notice.name == notice.oldName) Res.string.editing_collection_restored else Res.string.editing_collection_restored_as
        BottomMessageData(number, stringResource(text, notice.name))
    }
    is EditNotice.ImagesTrashed -> {
        val count = notice.inCollections
        val text = stringResource(Res.string.editing_image_trashed)
        val from = if (count > 0) " " + pluralStringResource(Res.plurals.editing_image_was_in, count, count) else ""
        BottomMessageData(number, text + from, stringResource(Res.string.editing_undo))
    }
    is EditNotice.ImagesRestored -> BottomMessageData(number, stringResource(Res.string.editing_image_restored))
    is EditNotice.NotDone ->
        BottomMessageData(number, notice.text(), if (notice.canRetry) stringResource(Res.string.editing_retry) else null)
}

@Composable
private fun EditNotice.NotDone.text(): String {
    val (name, isTrash) = when (val action = action) {
        is EditAction.TrashCollection -> action.name to true
        is EditAction.RestoreCollection -> action.name to false
        is EditAction.TrashImages -> null to true
        is EditAction.RestoreImages -> null to false
    }
    if (!reason.isKnown) {
        return if (name == null) {
            stringResource(if (isTrash) Res.string.editing_image_trash_unknown else Res.string.editing_image_restore_unknown)
        } else {
            stringResource(if (isTrash) Res.string.editing_trash_unknown else Res.string.editing_restore_unknown, name)
        }
    }
    if (name != null && !isTrash && reason.failure == ListFailure.Gone) return stringResource(Res.string.editing_restore_gone, name)
    val failed = if (name == null) {
        stringResource(if (isTrash) Res.string.editing_image_trash_failed else Res.string.editing_image_restore_failed)
    } else {
        stringResource(if (isTrash) Res.string.editing_trash_failed else Res.string.editing_restore_failed, name)
    }
    return when (reason.failure) {
        ListFailure.NotAllowed -> failed + " " + stringResource(Res.string.editing_not_allowed)
        ListFailure.SessionExpired -> failed + " " + stringResource(Res.string.editing_signed_out)
        ListFailure.Unavailable, ListFailure.Gone -> failed
    }
}
