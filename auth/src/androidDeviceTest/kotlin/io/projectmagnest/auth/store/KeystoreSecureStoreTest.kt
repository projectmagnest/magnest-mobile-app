package io.projectmagnest.auth.store

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import io.projectmagnest.coretesting.TestDispatcherProvider

/**
 * The one part of the session that needs a device: the real cipher and Android Keystore round trip (TEST-05).
 * Not part of the default gate; run with `./gradlew :auth:connectedAndroidDeviceTest` on an emulator.
 */
@RunWith(AndroidJUnit4::class)
class KeystoreSecureStoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences(KeystoreSecureStore.PREFS_FILE_NAME, Context.MODE_PRIVATE)
    private val store = KeystoreSecureStore(context, TestDispatcherProvider(Dispatchers.IO))

    @Before
    @After
    fun clear() = prefs.edit(commit = true) { clear() }

    @Test
    fun aWrittenValueReadsBackAndIsStoredEncrypted(): Unit = runBlocking {
        store.write("a", "secret")

        assertEquals("secret", store.read("a"))
        assertFalse(prefs.getString("a", null)!!.contains("secret"))
    }

    @Test
    fun aDeletedValueIsGone(): Unit = runBlocking {
        store.write("a", "secret")
        store.delete("a")

        assertNull(store.read("a"))
    }

    @Test
    fun damagedDataAndAValueMovedToAnotherKeyReadAsNull(): Unit = runBlocking {
        store.write("a", "secret")
        prefs.edit(commit = true) {
            putString("moved", prefs.getString("a", null))
            putString("damaged", "bm90LWNpcGhlcnRleHQtYXQtYWxs")
            putString("not-base64", "%%%")
        }

        assertNull(store.read("moved"))
        assertNull(store.read("damaged"))
        assertNull(store.read("not-base64"))
    }
}
