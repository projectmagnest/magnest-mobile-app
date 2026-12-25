package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** What a message is about; each maps to a soft background and the full colour for icon and hairline. */
enum class InlineBannerStyle { Info, Success, Warning, Error }

/** A button of a message. */
@Immutable
data class InlineBannerAction(val label: String, val onClick: () -> Unit)

/**
 * A message that is part of the page.
 *
 * @param icon `null` shows a loader instead: something is running.
 * @param title shown in bold in front of [message].
 * @param primary the filled button, [secondary] the quiet one beside it.
 * @param primaryIsFilled `false` draws [primary] as a secondary button, for a hint that must not compete with the screen's action.
 */
@Immutable
data class InlineBannerData(
    val message: String,
    val icon: ImageVector?,
    val title: String? = null,
    val style: InlineBannerStyle = InlineBannerStyle.Warning,
    val primary: InlineBannerAction? = null,
    val secondary: InlineBannerAction? = null,
    val primaryIsFilled: Boolean = true,
)

private const val HAIRLINE_ALPHA = 0.4f

/**
 * A message that **pushes the content down** instead of covering it, as the design's page messages do. Under the app bar it spans
 * the width and ends in a hairline; with [asCard] it is a rounded block between other content.
 */
@Composable
fun MagnestInlineBanner(data: InlineBannerData, modifier: Modifier = Modifier, asCard: Boolean = false) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    val (soft, full) = when (data.style) {
        InlineBannerStyle.Info -> colors.infoContainer to colors.info
        InlineBannerStyle.Success -> colors.successContainer to colors.success
        InlineBannerStyle.Warning -> colors.warningContainer to colors.warning
        InlineBannerStyle.Error -> colors.errorContainer to colors.error
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (asCard) Modifier.clip(RoundedCornerShape(dimens.radiusMedium)) else Modifier)
            .background(soft)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceMedium),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
        ) {
            if (data.icon == null) {
                MagnestLoader(color = full, diameter = dimens.iconSizeSmall)
            } else {
                Icon(data.icon, contentDescription = null, tint = full, modifier = Modifier.size(dimens.iconSizeSmall))
            }
            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                Text(data.text(), style = MagnestTheme.typography.bodyMedium, color = colors.onSurface)
                Actions(data)
            }
        }
        if (!asCard) HorizontalDivider(thickness = dimens.borderWidth, color = full.copy(alpha = HAIRLINE_ALPHA))
    }
}

private fun InlineBannerData.text() = buildAnnotatedString {
    if (title != null) {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(title) }
        append(' ')
    }
    append(message)
}

@Composable
private fun Actions(data: InlineBannerData) {
    if (data.primary == null && data.secondary == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall)) {
        data.primary?.let {
            val variant = if (data.primaryIsFilled) MagnestButtonVariant.Primary else MagnestButtonVariant.Secondary
            MagnestButton(it.label, it.onClick, variant = variant, size = MagnestButtonSize.Small)
        }
        data.secondary?.let {
            MagnestButton(it.label, it.onClick, variant = MagnestButtonVariant.Quiet, size = MagnestButtonSize.Small)
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun InlineBannerPreview() = MagnestTheme {
    Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceRegular), modifier = Modifier.background(Color.Black)) {
        MagnestInlineBanner(
            InlineBannerData(
                title = "Something is off.",
                message = "A longer explanation that wraps onto a second line.",
                icon = MagnestIcons.AlertTriangle,
                primary = InlineBannerAction("Turn on") {},
                secondary = InlineBannerAction("Details") {},
            ),
        )
        MagnestInlineBanner(InlineBannerData("All good again.", MagnestIcons.CheckCircle, style = InlineBannerStyle.Success))
        MagnestInlineBanner(
            InlineBannerData("A hint.", MagnestIcons.Info, primary = InlineBannerAction("Add") {}, primaryIsFilled = false),
            asCard = true,
        )
    }
}
