package io.projectmagnest.editing

import io.projectmagnest.editing.resources.editing_selected_more
import io.projectmagnest.editing.resources.editing_compress
import io.projectmagnest.editing.resources.editing_working_compress
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.projectmagnest.editing.resources.editing_working_delete
import io.projectmagnest.editing.resources.editing_working_move
import io.projectmagnest.editing.resources.editing_working_bring_back
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_choose_add
import io.projectmagnest.editing.resources.editing_choose_leaving
import io.projectmagnest.editing.resources.editing_choose_none
import io.projectmagnest.editing.resources.editing_choose_not_loaded
import io.projectmagnest.editing.resources.editing_choose_title
import io.projectmagnest.editing.resources.editing_retry
import io.projectmagnest.editing.resources.editing_select
import io.projectmagnest.editing.resources.editing_select_end
import io.projectmagnest.editing.resources.editing_select_images
import io.projectmagnest.editing.resources.editing_selected
import io.projectmagnest.editing.resources.editing_selected_add
import io.projectmagnest.editing.resources.editing_selected_offline
import io.projectmagnest.editing.resources.editing_selected_take_out
import io.projectmagnest.editing.resources.editing_selected_trash
import io.projectmagnest.editing.resources.editing_working_add
import io.projectmagnest.editing.resources.editing_working_count
import io.projectmagnest.editing.resources.editing_working_take_out
import io.projectmagnest.editing.resources.editing_working_trash
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What a long press on an image does, for screen readers. */
@Composable
fun selectImageLabel(): String = stringResource(Res.string.editing_select)

@Composable
fun selectImagesMenuItem(isEnabled: Boolean, onClick: () -> Unit) =
    MagnestMenuItem(stringResource(Res.string.editing_select_images), MagnestIcons.CheckSquare, isEnabled = isEnabled, onClick = onClick)

/** Where [selectionStatusBar] has no room for it. */
@Composable
fun takeOutSelectedMenuItem(state: SelectionState, selection: SelectionContract) =
    MagnestMenuItem(
        stringResource(Res.string.editing_selected_take_out),
        MagnestIcons.FolderMinus,
        isEnabled = state.canAct,
        onClick = selection::onTakeOut,
    )

@Composable
fun compressSelectedMenuItem(state: SelectionState, selection: SelectionContract) =
    MagnestMenuItem(
        stringResource(Res.string.editing_compress),
        MagnestIcons.Compress,
        isEnabled = state.canAct,
        onClick = selection::onCompress,
    )

/**
 * The app bar while images are selected: how many, and what can be done with them. `null` while nothing is being selected: the screen shows
 * its own.
 *
 * @param onMenu opens the screen's menu, which has [compressSelectedMenuItem] meanwhile.
 * @param isInCollection the images can also be taken out of the collection whose page this is.
 * @param onMoveToSection its collection has sections. Then taking images out is in the menu: [takeOutSelectedMenuItem].
 */
@Composable
fun selectionStatusBar(
    state: SelectionState,
    selection: SelectionContract,
    isInCollection: Boolean,
    onMoveToSection: (() -> Unit)? = null,
    onMenu: () -> Unit,
): AppStatusBarConfig? {
    val currentOnMenu by rememberUpdatedState(onMenu)
    val currentOnMove by rememberUpdatedState(onMoveToSection)
    val hasSections = onMoveToSection != null
    val move = moveToSectionLabel()
    val more = stringResource(Res.string.editing_selected_more)
    val add = stringResource(Res.string.editing_selected_add)
    val takeOut = stringResource(Res.string.editing_selected_take_out)
    val trash = stringResource(Res.string.editing_selected_trash)
    val actions = remember(state.canAct, isInCollection, hasSections, selection, add, move, takeOut, trash, more) {
        listOfNotNull(
            StatusBarAction(MagnestIcons.Folder, add, isEnabled = state.canAct, onClick = selection::onChoose),
            StatusBarAction(MagnestIcons.FolderMinus, takeOut, isEnabled = state.canAct, onClick = selection::onTakeOut)
                .takeIf { isInCollection && !hasSections },
            StatusBarAction(MagnestIcons.Section, move, isEnabled = state.canAct) { currentOnMove?.invoke() }.takeIf { hasSections },
            StatusBarAction(MagnestIcons.Trash, trash, isEnabled = state.canAct, onClick = selection::onMoveToTrash),
            StatusBarAction(MagnestIcons.More, more, isEnabled = state.canAct) { currentOnMenu() },
        )
    }
    return selectionStatusBar(state, selection, actions)
}

/** The same with other [actions]. Grey them out while [SelectionState.canAct] is `false`; remember them. */
@Composable
fun selectionStatusBar(state: SelectionState, selection: SelectingContract, actions: List<StatusBarAction>): AppStatusBarConfig? {
    if (!state.isActive) return null
    val count = state.ids.size
    val title = pluralStringResource(Res.plurals.editing_selected, count, count)
    val subtitle = state.progress?.text() ?: if (state.canEdit) null else stringResource(Res.string.editing_selected_offline)
    val end = stringResource(Res.string.editing_select_end)
    return remember(title, subtitle, actions, end, selection) {
        AppStatusBarConfig(
            title,
            subtitle,
            actions = actions,
            close = StatusBarAction(MagnestIcons.Close, end, onClick = selection::onEnded),
        )
    }
}

/** Back ends selecting. */
@Composable
fun SelectionBackHandler(state: SelectionState, selection: SelectingContract) {
    if (state.isActive) NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = selection::onEnded)
}

@Composable
private fun SelectionProgress.text(): String {
    val what = stringResource(
        when (work) {
            SelectionWork.Add -> Res.string.editing_working_add
            SelectionWork.Move -> Res.string.editing_working_move
            SelectionWork.TakeOut -> Res.string.editing_working_take_out
            SelectionWork.Trash -> Res.string.editing_working_trash
            SelectionWork.BringBack -> Res.string.editing_working_bring_back
            SelectionWork.Compress -> Res.string.editing_working_compress
            SelectionWork.Delete -> Res.string.editing_working_delete
        },
    )
    return if (done == 0) what else stringResource(Res.string.editing_working_count, what, done, total)
}

/** Back ends selecting, the collections to choose from while they are open, and the question before compressing. */
@Composable
fun SelectionOverlay(state: SelectionState, selection: SelectionContract) {
    SelectionBackHandler(state, selection)
    if (!state.isActive) return
    state.question?.let {
        CompressDialog(
            it,
            state.canEdit,
            selection::onCompressConfirmed,
            selection::onCompressRetry,
            selection::onCompressDismissed,
            count = state.ids.size,
        )
    }
    val chooser = state.chooser ?: return
    if (chooser.names != null || chooser.hasFailed) {
        MagnestBottomSheet(onDismissRequest = selection::onChooserDismissed) { Chooser(chooser, state.canEdit, selection) }
    }
    if (chooser.isLeaving) {
        DiscardDialog(stringResource(Res.string.editing_choose_leaving), selection::onChooserKept, selection::onChooserDiscarded)
    }
}

@Composable
private fun ColumnScope.Chooser(chooser: SelectionChooser, canEdit: Boolean, selection: SelectionContract) {
    val dimens = MagnestTheme.dimens
    val picker = chooser.toPicker()
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = stringResource(Res.string.editing_choose_title),
            style = MagnestTheme.typography.titleLarge,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        when {
            chooser.hasFailed -> MagnestInlineBanner(
                InlineBannerData(
                    stringResource(Res.string.editing_choose_not_loaded),
                    MagnestIcons.AlertTriangle,
                    primary = InlineBannerAction(stringResource(Res.string.editing_retry), selection::onChooserRetry),
                ),
                asCard = true,
            )
            picker != null -> CollectionPickerList(picker, selection.pickerActions(), isMultiple = true)
            else -> MagnestLoader(MagnestTheme.colors.primary, Modifier.align(Alignment.CenterHorizontally))
        }
        if (!canEdit) {
            Text(
                stringResource(Res.string.editing_selected_offline),
                style = MagnestTheme.typography.bodyMedium,
                color = MagnestTheme.colors.textSecondary,
            )
        }
        // A name in the field becomes one more.
        val count = chooser.picked.size + if (chooser.newCollection?.name.isNullOrBlank()) 0 else 1
        val text = if (count == 0) {
            stringResource(Res.string.editing_choose_none)
        } else {
            pluralStringResource(Res.plurals.editing_choose_add, count, count)
        }
        MagnestButton(
            text,
            selection::onChosen,
            Modifier.fillMaxWidth(),
            enabled = count > 0 && canEdit,
            loading = chooser.newCollection?.isCreating == true,
        )
    }
}

private fun SelectionContract.pickerActions() = CollectionPickerActions(
    onSearchChange = ::onSearchChange,
    onPicked = { id -> id?.let(::onPicked) },
    onNew = ::onNewCollection,
    onNameChange = ::onNameChange,
    onNameDone = ::onNameDone,
    onNameDismissed = ::onNameDismissed,
)

@ReferenceDevicePreview
@Composable
private fun SelectionChooserPreview() = MagnestTheme {
    val names = listOf("Mountains", "Autumn palette", "Night skies").map { NamedCollection(it, it) }
    Column { Chooser(SelectionChooser(names, picked = setOf("Mountains")), canEdit = true, NoSelection) }
}

/** For previews. */
private object NoSelection : SelectionContract {
    override val state = MutableStateFlow(SelectionState())
    override fun onStarted() = Unit
    override fun onToggled(id: String) = Unit
    override fun onSelected(ids: Set<String>) = Unit
    override fun onEnded() = Unit
    override fun onMoveToTrash() = Unit
    override fun onTakeOut() = Unit
    override fun onChoose() = Unit
    override fun onChooserRetry() = Unit
    override fun onSearchChange(text: String) = Unit
    override fun onPicked(id: String) = Unit
    override fun onNewCollection() = Unit
    override fun onNameChange(name: String) = Unit
    override fun onNameDismissed() = Unit
    override fun onNameDone() = Unit
    override fun onChosen() = Unit
    override fun onChooserDismissed() = Unit
    override fun onChooserKept() = Unit
    override fun onChooserDiscarded() = Unit
    override fun onCompress() = Unit
    override fun onCompressRetry() = Unit
    override fun onCompressConfirmed() = Unit
    override fun onCompressDismissed() = Unit
}
