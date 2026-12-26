package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private const val DISABLED_ALPHA = 0.6f

/**
 * The one text input of the design system: an optional [label] above a filled, rounded box, and an optional
 * [errorText] below it.
 *
 * **Stateless / unidirectional** — the caller (ultimately the ViewModel) owns [value], [isError] and
 * [enabled] and receives edits through [onValueChange]; state kept inside an input fights the screen's single
 * source of truth. The one exception is [TypedText]: what was typed is shown before the owner has answered.
 *
 * Built on [BasicTextField] rather than Material's `OutlinedTextField` because the design controls the box
 * height, the inner padding and the error border width, which the Material component fixes.
 *
 * States, all from tokens: rest (`inputFill`, 1dp `inputBorder`), focused (`inputBorderFocus`), error
 * (`errorBorder`, message in `errorText`), disabled (dimmed, wins over error — a field the user cannot act
 * on should not shout).
 *
 * @param supportingText a short word below the box, such as "Saved"; an error replaces it. Read out when it appears.
 * @param trailingIcon optional glyph inside the box; clickable only when [onTrailingIconClick] is given (and
 *   the field is enabled). Give it a [trailingIconContentDescription] when it is an action — the password
 *   reveal toggle is the reference use (the caller flips [visualTransformation] and the glyph).
 */
@Composable
fun MagnestTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorText: String? = null,
    supportingText: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: ImageVector? = null,
    onTrailingIconClick: (() -> Unit)? = null,
    trailingIconContentDescription: String? = null,
) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    val typography = MagnestTheme.typography
    val shape = RoundedCornerShape(dimens.radiusMedium)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val typed = remember { TypedText(value) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) { typed.onValue(value) }
    LaunchedEffect(value, typed.field.text) {
        delay(TypedText.QUIET_MILLIS)
        typed.settle(value)
    }

    val showError = enabled && isError
    val fill = if (enabled) colors.inputFill else colors.surfaceVariant
    val borderColor = when {
        showError -> colors.errorBorder
        enabled && focused -> colors.inputBorderFocus
        else -> colors.inputBorder
    }

    Column(modifier = modifier) {
        if (label != null) {
            Text(
                text = label,
                style = typography.labelMedium,
                color = colors.onSurface,
                modifier = Modifier.padding(bottom = dimens.spaceTiny),
            )
        }

        BasicTextField(
            value = typed.field,
            onValueChange = { typed.onTyped(it, currentOnValueChange) },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (singleLine) Modifier.height(dimens.inputHeight) else Modifier.heightIn(min = dimens.inputHeight))
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
            enabled = enabled,
            singleLine = singleLine,
            textStyle = typography.bodyLarge.copy(color = if (enabled) colors.onSurface else colors.textTertiary),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            cursorBrush = SolidColor(if (showError) colors.errorBorder else colors.primary),
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(fill, shape)
                        .border(dimens.borderWidth, borderColor, shape)
                        .padding(horizontal = dimens.spaceMedium, vertical = if (singleLine) 0.dp else dimens.spaceMedium),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (typed.field.text.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                style = typography.bodyLarge,
                                color = colors.textTertiary,
                                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                    if (trailingIcon != null) {
                        val clickable = onTrailingIconClick != null && enabled
                        Icon(
                            imageVector = trailingIcon,
                            contentDescription = trailingIconContentDescription,
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .padding(start = dimens.spaceSmall)
                                .then(if (clickable) Modifier.clickable(onClick = onTrailingIconClick) else Modifier)
                                .size(dimens.iconSize),
                        )
                    }
                }
            },
        )

        if (showError && errorText != null) {
            Text(
                text = errorText,
                style = typography.bodyMedium,
                color = colors.errorText,
                modifier = Modifier.padding(top = dimens.spaceTiny).semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (supportingText != null) {
            Text(
                text = supportingText,
                style = typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = dimens.spaceTiny).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun TextFieldPreview() = MagnestTheme {
    Column(modifier = Modifier.padding(MagnestTheme.dimens.screenEdge)) {
        MagnestTextField(value = "", onValueChange = {}, label = "Name", placeholder = "Your name")
        MagnestTextField(
            value = "abc",
            onValueChange = {},
            label = "Code",
            isError = true,
            errorText = "The code has 6 digits",
            trailingIcon = MagnestIcons.Close,
            onTrailingIconClick = {},
            trailingIconContentDescription = "Clear",
        )
    }
}
