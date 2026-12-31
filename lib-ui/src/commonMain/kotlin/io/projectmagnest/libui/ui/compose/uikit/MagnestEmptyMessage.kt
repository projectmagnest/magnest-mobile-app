package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** A list without entries: what belongs here, and how it gets here. Can be pulled down inside of a [MagnestPullToRefresh]. */
@Composable
fun MagnestEmptyMessage(title: String, message: String, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            // It must scroll, or it could not be pulled down.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.spaceXLarge, vertical = dimens.spaceXXLarge)
            .padding(bottom = LocalBottomOverlap.current),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall, Alignment.CenterVertically),
    ) {
        Text(
            text = title,
            style = MagnestTheme.typography.headlineSmall,
            color = MagnestTheme.colors.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = message,
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@ReferenceDevicePreview
@Composable
private fun MagnestEmptyMessagePreview() = MagnestTheme { MagnestEmptyMessage("Nothing here yet", "Add images with “+”.") }
