package io.projectmagnest.saving.ui

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_image_photo
import io.projectmagnest.savingui.resources.saving_image_screenshot
import io.projectmagnest.savingui.resources.saving_image_screenshot_of

/** What an image is called where its name is not shown. The web app uses the same words. @param screenshot `null` for an ordinary image. */
@Composable
internal fun imageTitle(screenshot: Screenshot?): String {
    val app = screenshot?.app
    return when {
        screenshot == null -> stringResource(Res.string.saving_image_photo)
        app == null -> stringResource(Res.string.saving_image_screenshot)
        else -> stringResource(Res.string.saving_image_screenshot_of, app)
    }
}
