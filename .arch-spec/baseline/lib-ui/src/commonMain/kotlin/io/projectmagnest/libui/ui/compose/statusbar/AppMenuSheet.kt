package io.projectmagnest.libui.ui.compose.statusbar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonContentLayout
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * The app menu's body: one full-width button per [AppMenuItem]. Tapping an entry closes the menu first
 * ([onClose]) and then runs the entry, so the action never runs under an open sheet.
 */
@Composable
fun AppMenuSheetContent(items: List<AppMenuItem>, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
    ) {
        items.forEach { item ->
            MagnestButton(
                text = item.title,
                onClick = {
                    onClose()
                    item.onClick()
                },
                variant = MagnestButtonVariant.Outline,
                icon = item.icon,
                contentLayout = MagnestButtonContentLayout.IconStart,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
