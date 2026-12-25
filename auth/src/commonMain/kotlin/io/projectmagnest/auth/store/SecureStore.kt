package io.projectmagnest.auth.store

/**
 * Small secrets, encrypted by the platform: an AES key in the Android Keystore, the Keychain on iOS. Entries are excluded from
 * backup and device transfer on both (AUTH-03).
 *
 * Main-safe, and it never throws: a secret that cannot be read (the key is gone, the data is damaged) reads as `null`, and one
 * that cannot be written is reported and lost. "Sign in again" is an acceptable answer, a crash at every launch is not.
 */
interface SecureStore {
    suspend fun read(key: String): String?
    suspend fun write(key: String, value: String)
    suspend fun delete(key: String)
}
