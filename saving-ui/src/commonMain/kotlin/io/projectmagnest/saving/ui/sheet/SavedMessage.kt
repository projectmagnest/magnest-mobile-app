package io.projectmagnest.saving.ui.sheet

import io.projectmagnest.savingui.resources.saving_saved_hidden
import io.projectmagnest.savingui.resources.saving_place_in_section
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonSize
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_collection_unsorted
import io.projectmagnest.savingui.resources.saving_saved
import io.projectmagnest.savingui.resources.saving_see_uploads

/** Such as "Mountains › Peaks". @param collection `null` for Unsorted. */
@Composable
internal fun placeText(collection: String?, section: String?): String = when {
    collection == null -> stringResource(Res.string.saving_collection_unsorted)
    section == null -> collection
    else -> stringResource(Res.string.saving_place_in_section, collection, section)
}

/** Lies at the bottom over the other app for a few seconds (MOB-IMG-8). */
@Composable
internal fun SavedMessage(saved: SaveSheetUxState.Saved, onSeeUploads: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusLarge)
    val collection = placeText(saved.collection, saved.section)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(dimens.spaceRegular)
            .background(colors.surfaceVariant, shape)
            .border(dimens.borderWidth, colors.outline, shape)
            .heightIn(min = dimens.touchTarget)
            .padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceMedium)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MagnestIcons.ArrowUp, contentDescription = null, tint = colors.primary, modifier = Modifier.size(dimens.iconSizeSmall))
        Text(
            text = pluralStringResource(
                if (saved.isHidden) Res.plurals.saving_saved_hidden else Res.plurals.saving_saved,
                saved.count,
                saved.count,
                collection,
            ),
            style = MagnestTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        MagnestButton(
            text = stringResource(Res.string.saving_see_uploads),
            onClick = onSeeUploads,
            variant = MagnestButtonVariant.Quiet,
            size = MagnestButtonSize.Small,
        )
    }
}

@ReferenceWidthPreview
@Composable
private fun SavedMessagePreview() = MagnestTheme { SavedMessage(SaveSheetUxState.Saved(4, "Mountains"), {}) }
