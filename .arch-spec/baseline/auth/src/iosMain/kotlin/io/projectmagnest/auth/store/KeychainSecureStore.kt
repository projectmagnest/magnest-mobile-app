package io.projectmagnest.auth.store

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessGroup
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.darwin.OSStatus
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * [SecureStore] in the iOS Keychain, one generic password per key.
 *
 * - "This device only": the entries are in no backup that can be restored on another device and are never synchronised (AUTH-03).
 *   "After first unlock": work that iOS starts in the background, with the screen locked, can still read the session.
 * - The Keychain **outlives the app**: after deleting and installing the app again the old token would still be there. So the first
 *   access of an installation, recognised by a missing marker in the user defaults, empties the store.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class KeychainSecureStore internal constructor(
    private val config: KeychainConfig,
    private val dispatchers: DispatcherProvider,
) : SecureStore {

    private val logTag = logTag()

    override suspend fun read(key: String): String? = access {
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = withQuery(key, { CFDictionaryAddValue(it, kSecReturnData, kCFBooleanTrue) }) { query ->
                SecItemCopyMatching(query, result.ptr)
            }
            if (status != errSecSuccess) {
                report("read", status)
                return@memScoped null
            }
            (CFBridgingRelease(result.value) as? NSData)?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }
        }
    }

    /** Replaces the entry instead of updating it, so an entry written with other attributes cannot keep them. */
    @Suppress("CAST_NEVER_SUCCEEDS") // String is NSString on this platform.
    override suspend fun write(key: String, value: String) = access {
        withQuery(key) { SecItemDelete(it) }
        val data = CFBridgingRetain((value as NSString).dataUsingEncoding(NSUTF8StringEncoding))
        val attributes: (CFMutableDictionaryRef?) -> Unit = {
            CFDictionaryAddValue(it, kSecValueData, data)
            CFDictionaryAddValue(it, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
        }
        report("write", withQuery(key, attributes) { SecItemAdd(it, null) })
        release(data)
    }

    override suspend fun delete(key: String) = access {
        report("delete", withQuery(key) { SecItemDelete(it) })
    }

    private suspend fun <T> access(block: () -> T): T = withContext(dispatchers.io) {
        forgetPreviousInstallation()
        block()
    }

    private fun forgetPreviousInstallation() {
        val defaults = config.defaultsSuite?.let { NSUserDefaults(suiteName = it) } ?: NSUserDefaults.standardUserDefaults
        if (defaults.boolForKey(INSTALLED_MARKER)) return
        withQuery(key = null) { SecItemDelete(it) }
        defaults.setBool(true, forKey = INSTALLED_MARKER)
    }

    /** Builds the query for [key], or for every entry of this store when it is `null`, and releases it after [use]. */
    private fun withQuery(
        key: String?,
        attributes: (CFMutableDictionaryRef?) -> Unit = {},
        use: (CFMutableDictionaryRef?) -> OSStatus,
    ): OSStatus {
        // The callbacks make the dictionary retain what is added, so our own references can go right after `use`.
        val query = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val owned = listOf(kSecAttrService to SERVICE, kSecAttrAccount to key, kSecAttrAccessGroup to config.accessGroup)
            .mapNotNull { (name, value) -> value?.let { name to CFBridgingRetain(it) } }
        CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
        owned.forEach { (name: CFStringRef?, value) -> CFDictionaryAddValue(query, name, value) }
        attributes(query)
        return try {
            use(query)
        } finally {
            owned.forEach { (_, value) -> release(value) }
            release(query)
        }
    }

    private fun release(reference: CFTypeRef?) {
        if (reference != null) CFRelease(reference)
    }

    private fun report(what: String, status: OSStatus) {
        if (status != errSecSuccess && status != errSecItemNotFound) {
            Reporter.warn("keychain: $what failed with status $status", where = logTag)
        }
    }

    private companion object {
        const val SERVICE = "session"
        const val INSTALLED_MARKER = "session_store_installed"
    }
}
