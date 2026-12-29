package io.projectmagnest.saving.domain.choices

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.libcommon.text.UrlEncoder
import io.projectmagnest.saving.domain.di.SavingScope
import io.projectmagnest.uploadqueue.SaveQuality

/**
 * The [SaveChoices] of the current user, one file per owner. The names of collections are private, so as soon as the owner changes, what
 * belongs to another one is deleted, also without a screen.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class RememberedChoices internal constructor(
    private val auth: AuthManager,
    private val files: LocalFiles,
    private val json: Json,
    @SavingScope private val scope: CoroutineScope,
) : StartupTask {

    private class Snapshot(val owner: SessionOwner, val choices: SaveChoices)

    private val logTag = logTag()
    private val guard = Mutex()
    private val current = MutableStateFlow<Snapshot?>(null)

    override fun start() {
        scope.launch {
            auth.authState.filter { it != AuthState.Initializing }.map { it.owner }.distinctUntilChanged().collect(::deleteAllBut)
        }
    }

    internal fun of(owner: SessionOwner): Flow<SaveChoices> = current
        .onStart { guard.withLock { read(owner) } }
        .mapNotNull { snapshot -> snapshot?.takeIf { it.owner == owner }?.choices }
        .distinctUntilChanged()

    internal suspend fun update(owner: SessionOwner, change: SaveChoices.() -> SaveChoices) = guard.withLock {
        val before = read(owner)
        val after = before.change()
        if (after == before) return@withLock
        current.value = Snapshot(owner, after)
        files.write(FOLDER, fileName(owner), json.encodeToString(after.toDto()))
    }

    private suspend fun read(owner: SessionOwner): SaveChoices {
        current.value?.takeIf { it.owner == owner }?.let { return it.choices }
        val choices = files.read(FOLDER, fileName(owner))?.let(::parse) ?: SaveChoices()
        current.value = Snapshot(owner, choices)
        return choices
    }

    private fun parse(text: String): SaveChoices? = try {
        json.decodeFromString<ChoicesDto>(text).toDomain()
    } catch (_: IllegalArgumentException) {
        // Without the exception: its message quotes the file.
        Reporter.warn("the remembered choices are unreadable", where = logTag)
        null
    }

    private suspend fun deleteAllBut(owner: SessionOwner?) = guard.withLock {
        (files.names(FOLDER) - listOfNotNull(owner?.let(::fileName)).toSet()).forEach { files.delete(FOLDER, it) }
        if (current.value?.owner != owner) current.value = null
    }

    /** Both ids come from the server, so they are encoded; the comma is not part of an encoded text. */
    private fun fileName(owner: SessionOwner) = "${UrlEncoder.encode(owner.serverId)},${UrlEncoder.encode(owner.userId)}.json"

    private companion object {
        const val FOLDER = "saving"
    }
}

@Serializable
private data class ChoicesDto(
    val collections: List<CollectionDto> = emptyList(),
    val rules: RulesDto? = null,
    val lastCollectionId: String? = null,
    val lastQuality: SaveQuality = SaveQuality.COMPRESSED,
)

@Serializable
private data class CollectionDto(val id: String, val name: String, val isHidden: Boolean = false)

@Serializable
private data class RulesDto(
    val maxFileSize: Long,
    val maxPixels: Long,
    val maxSide: Int,
    val compressionQuality: Int,
    val originalsAllowed: Boolean,
)

private fun SaveChoices.toDto() = ChoicesDto(
    collections.map { CollectionDto(it.id, it.name, it.isHidden) },
    rules?.run { RulesDto(maxFileSize, maxPixels, maxSide, compressionQuality, originalsAllowed) },
    lastCollectionId,
    lastQuality,
)

private fun ChoicesDto.toDomain() = SaveChoices(
    collections.map { SaveCollection(it.id, it.name, it.isHidden) },
    rules?.run { SaveRules(maxFileSize, maxPixels, maxSide, compressionQuality, originalsAllowed) },
    lastCollectionId,
    lastQuality,
)
