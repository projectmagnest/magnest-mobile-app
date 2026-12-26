package io.projectmagnest.uploadqueue.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.files.local.LocalFiles
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-IMG-11. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultUploadSettingsTest {

    private val files = object : LocalFiles {
        val texts = mutableMapOf<String, String>()
        override suspend fun read(folder: String, name: String) = texts["$folder/$name"]
        override suspend fun write(folder: String, name: String, text: String) {
            texts["$folder/$name"] = text
        }
        override suspend fun delete(folder: String, name: String) {
            texts.remove("$folder/$name")
        }
        override suspend fun names(folder: String) = texts.keys.toList()
    }

    @Test
    fun `wi-fi only is off by default and stays after a restart`() = runTest {
        val settings = DefaultUploadSettings(files, backgroundScope)
        assertEquals(null, settings.wifiOnly.value)
        settings.start()
        runCurrent()
        assertEquals(false, settings.wifiOnly.value)

        settings.setWifiOnly(true)

        assertEquals(
            true,
            DefaultUploadSettings(files, backgroundScope).also {
                it.start()
                runCurrent()
            }.wifiOnly.value,
        )
    }
}
