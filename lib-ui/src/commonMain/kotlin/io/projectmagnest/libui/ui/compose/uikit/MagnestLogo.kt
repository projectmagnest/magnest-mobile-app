package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import io.projectmagnest.libui.resources.Res
import io.projectmagnest.libui.resources.magnest_mark
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private val MarkSize = 28.dp
private val MarkGap = 10.dp

/** The logo: the mark on its own, without a tile or frame, beside the name. */
@Composable
fun MagnestLogo(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MarkGap),
    ) {
        // The name says it already: a screen reader reads it once.
        Icon(
            painter = painterResource(Res.drawable.magnest_mark),
            contentDescription = null,
            modifier = Modifier.size(MarkSize),
            tint = MagnestTheme.colors.brandMark,
        )
        // The product's name: the same in every language.
        Text("Magnest", style = MagnestTheme.typography.titleLarge, color = MagnestTheme.colors.onSurface)
    }
}

@ReferenceWidthPreview
@Composable
private fun LogoPreview() = MagnestTheme { MagnestLogo() }
