package io.projectmagnest.collections.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.projectmagnest.collectionsui.resources.Res
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_also
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_also_hint
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_check_failed
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_checking
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_confirm
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_empty
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_none
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_only_here
import io.projectmagnest.collectionsui.resources.collections_hidden_trash_title
import io.projectmagnest.collectionsui.resources.collections_form_cancel
import io.projectmagnest.collectionsui.resources.collections_not_allowed
import io.projectmagnest.collectionsui.resources.collections_offline
import io.projectmagnest.collectionsui.resources.collections_retry
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.TrashCheck
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestCheckRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** @param canChange `false`: the server is not reached. */
@Composable
internal fun HiddenTrashSheet(question: HiddenTrashQuestion, canChange: Boolean, intents: HiddenTrashIntents) =
    MagnestBottomSheet(onDismissRequest = intents::onTrashDismissed) { Question(question, canChange, intents) }

@Composable
private fun ColumnScope.Question(question: HiddenTrashQuestion, canChange: Boolean, intents: HiddenTrashIntents) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = stringResource(Res.string.collections_hidden_trash_title, question.collection.name),
            style = MagnestTheme.typography.titleLarge,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        when (val check = question.check) {
            HiddenTrashCheck.Checking -> Row(
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MagnestLoader(MagnestTheme.colors.primary, diameter = dimens.iconSizeSmall)
                Message(stringResource(Res.string.collections_hidden_trash_checking))
            }
            is HiddenTrashCheck.Failed -> MagnestInlineBanner(
                InlineBannerData(
                    stringResource(
                        if (check.isAllowed) Res.string.collections_hidden_trash_check_failed else Res.string.collections_not_allowed,
                    ),
                    MagnestIcons.AlertTriangle,
                    primary = InlineBannerAction(stringResource(Res.string.collections_retry), intents::onTrashCheckRetry),
                ),
                asCard = true,
            )
            is HiddenTrashCheck.Ready -> Numbers(check.numbers, question.withImages, intents::onTrashWithImages)
        }
        if (!canChange) Message(stringResource(Res.string.collections_offline))
        MagnestButtonRow {
            val button = Modifier.weight(1f).fillMaxHeight()
            MagnestButton(
                stringResource(Res.string.collections_form_cancel),
                intents::onTrashDismissed,
                button,
                MagnestButtonVariant.Quiet,
            )
            MagnestButton(
                stringResource(Res.string.collections_hidden_trash_confirm),
                intents::onTrashConfirmed,
                button,
                enabled = canChange && question.check is HiddenTrashCheck.Ready,
            )
        }
    }
}

@Composable
private fun Numbers(numbers: TrashCheck, withImages: Boolean, onChange: (Boolean) -> Unit) {
    val onlyHere = numbers.onlyHere.toCount()
    val elsewhere = (numbers.images - numbers.onlyHere).toCount()
    Message(
        when {
            numbers.images == 0L -> stringResource(Res.string.collections_hidden_trash_empty)
            onlyHere == 0 -> stringResource(Res.string.collections_hidden_trash_none)
            else -> pluralStringResource(Res.plurals.collections_hidden_trash_only_here, onlyHere, onlyHere)
        },
    )
    if (onlyHere == 0) return
    val dimens = MagnestTheme.dimens
    MagnestCheckRow(
        text = pluralStringResource(Res.plurals.collections_hidden_trash_also, onlyHere, onlyHere),
        isChecked = withImages,
        onChange = onChange,
        modifier = Modifier
            .background(MagnestTheme.colors.background, RoundedCornerShape(dimens.radiusMedium))
            .border(dimens.borderWidth, MagnestTheme.colors.outline, RoundedCornerShape(dimens.radiusMedium)),
        description = pluralStringResource(Res.plurals.collections_hidden_trash_also_hint, elsewhere, elsewhere).takeIf { elsewhere > 0 },
        maxLines = Int.MAX_VALUE,
    )
}

/** Read out when it changes: the numbers come after the question has opened. */
@Composable
private fun Message(text: String) = Text(
    text,
    style = MagnestTheme.typography.bodyMedium,
    color = MagnestTheme.colors.onSurfaceVariant,
    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
)

private fun Long.toCount() = coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

private object NoIntents : HiddenTrashIntents {
    override fun onTrashWithImages(withImages: Boolean) = Unit
    override fun onTrashCheckRetry() = Unit
    override fun onTrashConfirmed() = Unit
    override fun onTrashDismissed() = Unit
}

@Composable
private fun PreviewOf(check: HiddenTrashCheck) = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        Question(HiddenTrashQuestion(NamedCollection("m", "Memes", isHidden = true), check), canChange = true, NoIntents)
    }
}

@ReferenceDevicePreview
@Composable
private fun HiddenTrashPreview() = PreviewOf(HiddenTrashCheck.Ready(TrashCheck(images = 23, onlyHere = 21)))

@ReferenceDevicePreview
@Composable
private fun HiddenTrashElsewherePreview() = PreviewOf(HiddenTrashCheck.Ready(TrashCheck(images = 23, onlyHere = 0)))

@ReferenceDevicePreview
@Composable
private fun HiddenTrashCheckingPreview() = PreviewOf(HiddenTrashCheck.Checking)

@ReferenceDevicePreview
@Composable
private fun HiddenTrashFailedPreview() = PreviewOf(HiddenTrashCheck.Failed())
