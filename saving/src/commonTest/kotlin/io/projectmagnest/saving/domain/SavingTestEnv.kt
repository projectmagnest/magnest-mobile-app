package io.projectmagnest.saving.domain

import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.PlaceInCollection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.io.files.Path
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.network.server.Server
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.saving.domain.choices.SaveChoicesService
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.domain.draft.Drafts
import io.projectmagnest.saving.domain.draft.Refusal
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadQueue

internal val Rules = SaveRules(35_000_000, 100_000_000, maxSide = 1024, compressionQuality = 95, originalsAllowed = true)
internal val Mountains = SaveCollection("m", "Mountains")
internal val Skies = SaveCollection("s", "Night skies")
internal val SignedIn = AuthState.Authenticated("key/1", "alex")
internal val Ended = AuthState.Unauthenticated("key/1", AuthState.Reason.SESSION_REVOKED, userId = "alex")
internal val SignedOut = AuthState.Unauthenticated("key/1", AuthState.Reason.SIGNED_OUT)

internal val Reached: ServerConnection = ServerAddress.ofBaseUrl("http://192.168.1.20/")!!.let {
    ServerConnection.Connected(it, it.toServer("key/1"))
}

internal class FakeAuth(state: AuthState = SignedIn) : AuthManager {
    override val authState = MutableStateFlow(state)
    override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
    override suspend fun signOut() = Unit
    override suspend fun forget(serverId: String) = Unit
}

internal class FakeLocalFiles : LocalFiles {
    val files = mutableMapOf<String, String>()
    override suspend fun read(folder: String, name: String) = files["$folder/$name"]
    override suspend fun write(folder: String, name: String, text: String) {
        files["$folder/$name"] = text
    }
    override suspend fun delete(folder: String, name: String) {
        files.remove("$folder/$name")
    }
    override suspend fun names(folder: String) = files.keys.filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }
}

internal class FakeChoicesService : SaveChoicesService {
    var collections: List<SaveCollection>? = listOf(Mountains, Skies)
    var rules: SaveRules? = Rules
    override suspend fun collections() = collections
    override suspend fun rules() = rules
}

internal class FakeCollectionEditor : CollectionEditor {
    var created: SaveCollectionResult = SaveCollectionResult.BadName(NameProblem.TAKEN)
    val names = mutableListOf<String>()
    override suspend fun createCollection(texts: CollectionTexts): SaveCollectionResult {
        names += texts.name
        return created
    }
    override suspend fun collectionNames() = error("not used")
    override suspend fun saveCollection(id: String, base: CollectionTexts, mine: CollectionTexts) = error("not used")
    override suspend fun checkCollection(id: String?, mine: CollectionTexts) = error("not used")
    override suspend fun checkTrash(id: String) = error("not used")
    override suspend fun trashCollection(id: String, withImages: Boolean) = error("not used")
    override suspend fun setHidden(id: String, isHidden: Boolean) = error("not used")
    override suspend fun restoreCollection(id: String) = error("not used")
    override suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override suspend fun removeFromCollection(id: String, images: List<String>) = error("not used")
}

/** Hands over the folder "d", as long as it was not discarded. */
internal class FakeDrafts : Drafts {
    override fun new() = "d"
    override suspend fun copy(draft: String, index: Int, address: String) = DraftResult.Refused(Refusal.UNREADABLE)
    override suspend fun handOver(draft: String, take: suspend (Path) -> Boolean) = take(Path("/drafts", draft))
    override fun discard(draft: String) = Unit
}

internal class FakeQueue(var hasRoom: Boolean = true) : UploadQueue {
    override val uploads = MutableStateFlow(emptyList<QueuedUpload>())
    val added = mutableListOf<Pair<String, NewBatch>>()
    override suspend fun add(folder: Path, batch: NewBatch): Boolean {
        if (hasRoom) added += folder.toString() to batch
        return hasRoom
    }
    override fun retryNow() = Unit
    override fun onNotificationsAnswered() = Unit
    override fun onShown(isShown: Boolean) = Unit
    override suspend fun retry(id: String) = Unit
    override suspend fun saveAnyway(id: String) = Unit
    override suspend fun delete(id: String) = Unit
    override suspend fun deleteAll() = Unit
}

internal class FakeServerManager : ServerManager {
    override val connection = MutableStateFlow<ServerConnection>(ServerConnection.Checking)
    override val addresses = MutableStateFlow(emptyList<ServerAddress>())
    override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
    override suspend fun add(address: ServerAddress, identityKey: String) = true
    override suspend fun remove(address: ServerAddress) = Unit
    override suspend fun move(address: ServerAddress, by: Int) = Unit
    override suspend fun forget() = Unit
    override fun tryAgain() = Unit
}

/** Sections of any collection: what is kept, and what the server says. */
internal class FakeSectionLists : SectionLists {
    val kept = MutableStateFlow<List<Section>?>(null)
    var answer: SectionsResult = SectionsResult.Failed(ListFailure.Unavailable)
    var requests = 0
    override fun kept(collectionId: String) = kept
    override suspend fun sections(collectionId: String) = answer.also { requests++ }
    override suspend fun section(collectionId: String, id: String) = error("not used")
}

internal class FakeSession : ContentSession {
    override val source = MutableStateFlow<ContentSource?>(null)
    override val contact = MutableStateFlow(ServerContact())
    override val canEdit = MutableStateFlow(true)
    override val knowsSections = MutableStateFlow(true)
    override fun findServer() = Unit
}
