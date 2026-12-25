package io.projectmagnest.saving.domain.draft

import kotlinx.io.RawSource

/** An image of another app, open for reading. [name] is what that app calls the file; it may be anything. */
class SharedImage(val name: String?, val content: RawSource)

/**
 * Opens what another app shared. The address comes from outside: an implementation refuses everything that could lead to this app's own
 * files. Blocking.
 */
interface SharedImages {
    /** `null` when the address is refused or cannot be opened, for example because the access has ended. */
    fun open(address: String): SharedImage?
}
