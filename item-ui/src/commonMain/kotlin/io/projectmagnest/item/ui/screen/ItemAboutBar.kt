package io.projectmagnest.item.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_saved
import io.projectmagnest.itemui.resources.item_show_details
import io.projectmagnest.itemui.resources.item_unsorted
import io.projectmagnest.libui.ui.text.day
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The thin bar below the image (MOB-LIB-8): its title and the start of its description, otherwise where it is and since when. A tap or
 * pulling it up opens the details.
 *
 * @param collection the one the user came from, if they came from one.
 */
@Composable
internal fun ItemAboutBar(about: ItemAbout, collection: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val typography = MagnestTheme.typography
    val half = colors.imageBackdrop.copy(alpha = OVER_IMAGE_ALPHA)
    var pulled by remember { mutableFloatStateOf(0f) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, half, colors.imageBackdrop)))
            .draggable(
                state = rememberDraggableState { pulled += it },
                orientation = Orientation.Vertical,
                onDragStarted = { pulled = 0f },
                onDragStopped = { if (pulled < 0) onOpen() },
            )
            .clickable(onClickLabel = stringResource(Res.string.item_show_details), role = Role.Button, onClick = onOpen)
            .navigationBarsPadding()
            .heightIn(min = dimens.touchTarget)
            .padding(start = dimens.spaceRegular, end = dimens.spaceRegular, top = dimens.spaceLarge, bottom = dimens.spaceSmall),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
    ) {
        if (about.title != null) Line(about.title, typography.titleMedium, colors.onImageBackdrop)
        if (about.description != null) Line(about.description.replace('\n', ' '), typography.bodyMedium, colors.textSecondary)
        if (about.title == null && about.description == null) {
            val place = collection ?: about.collections?.let { it.firstOrNull() ?: stringResource(Res.string.item_unsorted) }
            val saved = stringResource(Res.string.item_saved, day(about.savedAt))
            Line(listOfNotNull(place, saved).joinToString(" · "), typography.bodyMedium, colors.textSecondary)
        }
        Box(
            Modifier
                .padding(top = dimens.spaceTiny)
                .align(Alignment.CenterHorizontally)
                .size(width = dimens.spaceXLarge, height = dimens.spaceTiny)
                .background(colors.outlineStrong, CircleShape),
        )
    }
}

@Composable
private fun Line(text: String, style: TextStyle, color: Color) =
    Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)

private const val OVER_IMAGE_ALPHA = 0.6f
