package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** Colour variants of [MagnestButton]; each maps to theme roles, never to literal colours. [Quiet] is text only. */
enum class MagnestButtonVariant { Primary, Secondary, Negative, Outline, Quiet, QuietNegative }

/** [Small] sits inside a message; [Medium] is the default for screen actions; [Large] for prominent, isolated actions. */
enum class MagnestButtonSize { Small, Medium, Large }

/**
 * [Centered]: icon and label centred together. [IconStart]: icon pinned to the leading edge, label centred in
 * the button.
 */
enum class MagnestButtonContentLayout { Centered, IconStart }

private const val DISABLED_ALPHA = 0.5f
private const val MAX_LABEL_LINES = 2
private val MinLabelFontSize = 12.sp
private val LoaderDiameter = 24.dp

/** A one-word label is held to one line, so past the shrink floor it ellipsizes rather than splits. */
private fun maxLabelLines(text: String): Int = if (text.any(Char::isWhitespace)) MAX_LABEL_LINES else 1

private data class ButtonColors(val background: Color, val content: Color, val outline: Color?)

@Composable
private fun MagnestButtonVariant.colors(): ButtonColors {
    val colors = MagnestTheme.colors
    return when (this) {
        MagnestButtonVariant.Primary -> ButtonColors(colors.primary, colors.onPrimary, outline = null)
        MagnestButtonVariant.Secondary -> ButtonColors(colors.neutralContainer, colors.onNeutralContainer, outline = colors.outlineStrong)
        MagnestButtonVariant.Negative -> ButtonColors(colors.error, colors.onError, outline = null)
        MagnestButtonVariant.Outline -> ButtonColors(colors.surface, colors.primary, outline = colors.primary)
        MagnestButtonVariant.QuietNegative -> ButtonColors(Color.Transparent, colors.errorText, outline = null)
        MagnestButtonVariant.Quiet -> ButtonColors(Color.Transparent, colors.primary, outline = null)
    }
}

/**
 * The one parametrized button of the design system.
 *
 * - **Height** is a `heightIn` minimum from tokens; **width is the caller's** — `Modifier.fillMaxWidth()` for a
 *   full-width action, `Modifier.weight(1f)` inside a [MagnestButtonRow].
 * - **Word-safe label.** A multi-word label wraps between words onto a second line that still fits the
 *   minimum height (the vertical padding is sized for two lines). A word is never split: the label shrinks in
 *   0.5sp steps (down to 12sp) until every break falls on whitespace; a one-word label stays on one line and
 *   ellipsizes past the floor. Long translated labels are the most visible layout bug on small screens.
 * - [loading] swaps the content for [MagnestLoader] and disables input; [enabled] `false` dims it.
 * - With [MagnestButtonContentLayout.IconStart] the icon's width is reserved on both sides so the
 *   label stays optically centred and never runs under the icon.
 */
@Composable
fun MagnestButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: MagnestButtonVariant = MagnestButtonVariant.Primary,
    size: MagnestButtonSize = MagnestButtonSize.Medium,
    icon: ImageVector? = null,
    contentLayout: MagnestButtonContentLayout = MagnestButtonContentLayout.Centered,
    enabled: Boolean = true,
    loading: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val dimens = MagnestTheme.dimens
    val buttonColors = variant.colors()
    val shape = RoundedCornerShape(dimens.radiusMedium)
    val interactionSource = remember { MutableInteractionSource() }
    val clickable = enabled && !loading
    val minHeight = when (size) {
        MagnestButtonSize.Small -> dimens.buttonHeightSmall
        MagnestButtonSize.Medium -> dimens.buttonHeight
        MagnestButtonSize.Large -> dimens.buttonHeightLarge
    }

    Box(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(shape)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(buttonColors.background)
            .then(if (buttonColors.outline != null) Modifier.border(dimens.borderWidth, buttonColors.outline, shape) else Modifier)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = clickable,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceTiny),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = loading, label = "MagnestButtonLoading") { isLoading ->
            if (isLoading) {
                MagnestLoader(color = buttonColors.content, diameter = LoaderDiameter)
            } else {
                ButtonContent(text, icon, buttonColors.content, contentLayout, size)
            }
        }
    }
}

@Composable
private fun ButtonContent(
    text: String,
    icon: ImageVector?,
    contentColor: Color,
    contentLayout: MagnestButtonContentLayout,
    size: MagnestButtonSize,
) {
    val dimens = MagnestTheme.dimens
    val baseStyle = if (size == MagnestButtonSize.Small) MagnestTheme.typography.titleSmall else MagnestTheme.typography.labelLarge
    // Two label lines must fit the minimum height: keep the line height at the font size.
    val style = baseStyle.copy(lineHeight = baseStyle.fontSize * 1.25f)
    val autoSize = remember(style.fontSize) {
        WordSafeTextAutoSize(maxFontSize = style.fontSize, minFontSize = MinLabelFontSize)
    }
    val label: @Composable (Modifier) -> Unit = { labelModifier ->
        Text(
            text = text,
            color = contentColor,
            style = style,
            autoSize = autoSize,
            maxLines = maxLabelLines(text),
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = labelModifier,
        )
    }
    val iconContent: @Composable () -> Unit = {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(dimens.iconSize))
        }
    }

    when (contentLayout) {
        // A small button is as wide as its label unless the caller says otherwise.
        MagnestButtonContentLayout.Centered -> Row(
            modifier = if (size == MagnestButtonSize.Small) Modifier else Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                iconContent()
                Spacer(Modifier.width(dimens.spaceSmall))
            }
            label(Modifier)
        }
        MagnestButtonContentLayout.IconStart -> Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            iconContent()
            label(Modifier.weight(1f).padding(horizontal = dimens.spaceSmall))
            if (icon != null) Spacer(Modifier.width(dimens.iconSize))
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun ButtonPreview() = MagnestTheme {
    Column(
        modifier = Modifier.padding(MagnestTheme.dimens.screenEdge),
        verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
    ) {
        MagnestButton("Continue", onClick = {}, modifier = Modifier.fillMaxWidth())
        MagnestButton(
            "Secondary",
            onClick = {},
            variant = MagnestButtonVariant.Secondary,
            modifier = Modifier.fillMaxWidth(),
        )
        MagnestButton(
            "Delete",
            onClick = {},
            variant = MagnestButtonVariant.Negative,
            modifier = Modifier.fillMaxWidth(),
        )
        MagnestButton(
            "Back",
            onClick = {},
            variant = MagnestButtonVariant.Outline,
            icon = MagnestIcons.ArrowBack,
            contentLayout = MagnestButtonContentLayout.IconStart,
            modifier = Modifier.fillMaxWidth(),
        )
        MagnestButton("Saving", onClick = {}, loading = true, modifier = Modifier.fillMaxWidth())
        MagnestButtonRow {
            MagnestButton(
                "Cancel",
                onClick = {},
                variant = MagnestButtonVariant.Secondary,
                modifier = Modifier.weight(1f),
            )
            MagnestButton("A considerably longer label", onClick = {}, modifier = Modifier.weight(1f))
        }
    }
}
