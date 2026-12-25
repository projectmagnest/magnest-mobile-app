package io.projectmagnest.connect.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private val BadgeSize = 72.dp
private val BadgeIconSize = 34.dp

/** The round icon above the title of a screen that says one thing. */
@Composable
internal fun ScreenBadge(icon: ImageVector, tint: Color, background: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(BadgeSize).background(background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(BadgeIconSize))
    }
}
