package io.projectmagnest.editing

import androidx.compose.runtime.Composable
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_hidden
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestTagData
import org.jetbrains.compose.resources.stringResource

/** "Hidden", behind the name of a collection whose images are not in the library. The same everywhere (MOB-LIB-15). */
@Composable
fun hiddenTag() = MagnestTagData(stringResource(Res.string.editing_hidden), MagnestIcons.EyeOff)
