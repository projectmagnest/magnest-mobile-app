package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.uploadqueue.UploadSettings
import io.projectmagnest.uploadqueue.di.UploadScope

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<UploadSettings>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultUploadSettings internal constructor(
    private val files: LocalFiles,
    @UploadScope private val scope: CoroutineScope,
) : UploadSettings,
    StartupTask {

    private val mWifiOnly = MutableStateFlow<Boolean?>(null)
    override val wifiOnly: StateFlow<Boolean?> = mWifiOnly.asStateFlow()

    override fun start() {
        scope.launch { mWifiOnly.compareAndSet(null, files.read(FOLDER, WIFI_ONLY) == true.toString()) }
    }

    override suspend fun setWifiOnly(isOn: Boolean) {
        mWifiOnly.value = isOn
        files.write(FOLDER, WIFI_ONLY, isOn.toString())
    }

    private companion object {
        const val FOLDER = "upload-settings"
        const val WIFI_ONLY = "wifi-only"
    }
}
