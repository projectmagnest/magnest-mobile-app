package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private val VerticalPadding = 3.dp

data class MagnestTagData(val text: String, val icon: ImageVector)

/** A state of the thing whose name it follows, such as "Hidden". It cannot be tapped. **Stateless.** */
@Composable
fun MagnestTag(tag: MagnestTagData, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier.background(
            colors.surfaceVariant,
            CircleShape,
        ).padding(horizontal = dimens.spaceSmall, vertical = VerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tag.icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(dimens.iconSizeTiny))
        Text(tag.text, style = MagnestTheme.typography.labelMedium, color = colors.textSecondary, maxLines = 1)
    }
}

/** The name in a row of a list, with the tag right behind it. A long name is cut, the tag never. */
@Composable
internal fun NameWithTag(name: String, tag: MagnestTagData?, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Row(modifier, Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall), Alignment.CenterVertically) {
        Text(
            text = name,
            style = MagnestTheme.typography.bodyLarge,
            color = MagnestTheme.colors.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (tag != null) MagnestTag(tag)
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestTagPreview() = MagnestTheme { MagnestTag(MagnestTagData("Hidden", MagnestIcons.EyeOff)) }
