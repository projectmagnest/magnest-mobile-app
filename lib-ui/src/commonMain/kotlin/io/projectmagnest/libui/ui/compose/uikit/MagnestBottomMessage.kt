package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Stable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import kotlinx.coroutines.delay

private val Elevation = 6.dp

/** What was done, and a way to take it back. @param id another one starts the time anew, even with the same words. */
@Immutable
data class BottomMessageData(val id: Long, val text: String, val action: String? = null)

/** @property height what the screen on top has at its own bottom that a message must not cover. @property covered by the message shown now. */
@Stable
internal class BottomMessageSpace {
    var height by mutableStateOf(0.dp)
    var covered by mutableStateOf(0.dp)
}

internal val LocalBottomMessageSpace = staticCompositionLocalOf<BottomMessageSpace?> { null }

/** For a screen that draws a bar at its bottom itself: messages of the host appear above it. @param height without the system's bar. */
@Composable
fun KeepBottomMessagesAbove(height: Dp) {
    val space = LocalBottomMessageSpace.current ?: return
    DisposableEffect(space, height) {
        space.height = height
        onDispose { space.height = 0.dp }
    }
}

/**
 * Shows [data] above [content], at the bottom, for [BOTTOM_MESSAGE_MILLIS] or as long as the user's accessibility settings ask for. Placed by
 * the **host**, so it outlives the screen the change was made on. A newer message replaces the old one.
 *
 * @param bottomPadding what lies at the bottom of the screen and must stay reachable, such as the system's bar when
 *   [content] is drawn behind it.
 */
@Composable
fun MagnestBottomMessageHost(
    data: BottomMessageData?,
    onAction: () -> Unit,
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val space = remember { BottomMessageSpace() }
    Box(modifier) {
        CompositionLocalProvider(LocalBottomMessageSpace provides space, content)
        var last by remember { mutableStateOf<BottomMessageData?>(null) }
        if (data != null) last = data
        val accessibility = LocalAccessibilityManager.current
        val currentOnTimeout by rememberUpdatedState(onTimeout)
        LaunchedEffect(data?.id) {
            if (data == null) return@LaunchedEffect
            val millis = accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = BOTTOM_MESSAGE_MILLIS,
                containsText = true,
                containsControls = data.action != null,
            )
            delay(millis ?: BOTTOM_MESSAGE_MILLIS)
            currentOnTimeout()
        }
        AnimatedVisibility(
            visible = data != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(bottom = bottomPadding + space.height),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            val density = LocalDensity.current
            DisposableEffect(Unit) { onDispose { space.covered = 0.dp } }
            last?.let { message ->
                MagnestBottomMessage(
                    message,
                    onAction,
                    Modifier.onSizeChanged { space.covered = with(density) { it.height.toDp() } },
                )
            }
        }
    }
}

const val BOTTOM_MESSAGE_MILLIS = 8_000L

/** **Stateless.** Light on the dark app, so it stands out from the images. Read out by screen readers as soon as it appears. */
@Composable
fun MagnestBottomMessage(data: BottomMessageData, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    val shape = RoundedCornerShape(dimens.radiusMedium)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
        modifier = modifier
            .padding(dimens.spaceMedium)
            .fillMaxWidth()
            .shadow(Elevation, shape)
            .background(colors.inverseSurface, shape)
            .heightIn(min = dimens.buttonHeightLarge)
            .padding(start = dimens.spaceRegular, end = dimens.spaceTiny),
    ) {
        Text(
            text = data.text,
            style = MagnestTheme.typography.bodyMedium,
            color = colors.onInverseSurface,
            modifier = Modifier.weight(1f).padding(vertical = dimens.spaceMedium).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (data.action != null) {
            TextButton(onAction) { Text(data.action, style = MagnestTheme.typography.labelLarge, color = colors.inversePrimary) }
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestBottomMessagePreview() = MagnestTheme {
    MagnestBottomMessage(BottomMessageData(0, "3 images moved to the trash. They were in 2 collections.", "Undo"), {})
}
