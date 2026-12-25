package io.projectmagnest.connect.ui.homenetwork

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberHomeNetworkPermission(onAnswered: () -> Unit): HomeNetworkPermission {
    val context = LocalContext.current
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswered() }
    return remember(context, question) {
        object : HomeNetworkPermission {
            // Opened only where the permission exists: elsewhere the access counts as allowed.
            override fun ask() = question.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)

            override fun openSettings() = context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        }
    }
}
