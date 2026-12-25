package io.projectmagnest.settings.domain

import io.projectmagnest.uploadqueue.UploadSettings
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.uploadqueue.UploadQueue
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.http.Url
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.network.server.AddressKind
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerCheck
import io.projectmagnest.server.ServerChecker
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager

@Inject
@ContributesBinding(AppScope::class)
class DefaultSettingsInteractor internal constructor(
    private val auth: AuthManager,
    private val servers: ServerProvider,
    private val manager: ServerManager,
    private val checker: ServerChecker,
    private val files: LocalFiles,
    private val dispatchers: DispatcherProvider,
    private val uploads: UploadQueue,
    private val uploadSettings: UploadSettings,
) : SettingsInteractor {

    /** The id of the server whose hint was dismissed. */
    private val hintDismissedFor = MutableStateFlow<String?>(null)

    /** While the addresses are tried again, the last result stays: a list that blinks at every change of the network helps nobody. */
    private val statuses: Flow<Map<ServerAddress, AddressStatus>> = flow {
        var last = emptyMap<ServerAddress, AddressStatus>()
        manager.connection.collect { connection ->
            last = when (connection) {
                ServerConnection.Starting, ServerConnection.Checking -> last
                ServerConnection.NoServer -> emptyMap()
                is ServerConnection.Connected -> connection.skipped.statuses() + (connection.address to AddressStatus.InUse)
                is ServerConnection.Unreachable -> connection.attempts.statuses()
            }
            emit(last)
        }
    }

    override val server: Flow<ServerSettings?> =
        combine(servers.current, manager.addresses, statuses, auth.authState, hintDismissedFor) {
                server,
                addresses,
                statuses,
                session,
                hidden,
            ->
            if (server == null || addresses.isEmpty()) return@combine null
            ServerSettings(
                host = Url(server.baseUrl).host,
                userName = (session as? AuthState.Authenticated)?.userName,
                addresses = addresses.map { SettingsAddress(it.baseUrl, it.label, it.place(), statuses[it] ?: AddressStatus.Idle) },
                showsHomeHint = addresses.all { it.kind == AddressKind.HOME } && hidden != server.id,
            )
        }.onStart { hintDismissedFor.value = files.read(FOLDER, HINT_FILE) }

    override suspend fun addAddress(typed: String): AddResult = withContext(dispatchers.io) {
        when (val check = checker.check(typed)) {
            is ServerCheck.Ready -> add(check)
            is ServerCheck.HomeNetworkNotAllowed -> AddResult.NeedsHomeNetwork(check.address.label)
            is ServerCheck.BadCertificate -> AddResult.Refused(check.problem.toAddProblem())
            ServerCheck.InvalidAddress -> AddResult.Refused(AddProblem.InvalidAddress)
            ServerCheck.NeedsHttps -> AddResult.Refused(AddProblem.NeedsHttps)
            ServerCheck.NoAnswer -> AddResult.Refused(AddProblem.NoAnswer)
            ServerCheck.NotMagnest -> AddResult.Refused(AddProblem.NotMagnest)
            ServerCheck.UseHttpsAddress -> AddResult.Refused(AddProblem.UseHttpsAddress)
            // The app's own server is set up and has an identity.
            ServerCheck.SetupNotFinished, ServerCheck.TooOld -> AddResult.Refused(AddProblem.OtherServer)
        }
    }

    private suspend fun add(check: ServerCheck.Ready): AddResult = when {
        check.identityKey != servers.current.value?.id -> AddResult.Refused(AddProblem.OtherServer)
        check.address in manager.addresses.value -> AddResult.Refused(AddProblem.AlreadyThere)
        manager.add(check.address, check.identityKey) -> AddResult.Added
        else -> AddResult.Refused(AddProblem.OtherServer)
    }

    override suspend fun removeAddress(id: String) {
        ServerAddress.ofBaseUrl(id)?.let { manager.remove(it) }
    }

    override suspend fun moveAddress(id: String, by: Int) {
        ServerAddress.ofBaseUrl(id)?.let { manager.move(it, by) }
    }

    override suspend fun dismissHomeHint() {
        val id = servers.current.value?.id ?: return
        hintDismissedFor.value = id
        files.write(FOLDER, HINT_FILE, id)
    }

    override val openUploads: Flow<Int> = uploads.uploads.map { queue ->
        queue.count { it.state !is UploadState.Finished }
    }.distinctUntilChanged()

    override val uploadsOnWifiOnly: Flow<Boolean?> = uploadSettings.wifiOnly

    override suspend fun setUploadsOnWifiOnly(isOn: Boolean) = uploadSettings.setWifiOnly(isOn)

    /** The queue first: images that are still there after a sign-out would be sent once the same user is back. */
    override suspend fun signOut() = withContext(NonCancellable) {
        uploads.deleteAll()
        auth.signOut()
    }

    /** Not cancellable: the settings close as soon as the session has ended, and the rest must still happen. */
    override suspend fun changeServer() = withContext(NonCancellable) {
        val id = servers.current.value?.id
        uploads.deleteAll()
        auth.signOut()
        // A session that had ended before still has its owner, and with them the kept library.
        if (id != null) auth.forget(id)
        files.delete(FOLDER, HINT_FILE)
        manager.forget()
    }

    private companion object {
        const val FOLDER = "settings"
        const val HINT_FILE = "home-hint-dismissed"
    }
}

private fun List<AddressAttempt>.statuses() = associate { (address, failure) ->
    address to when (failure) {
        AddressFailure.NoAnswer -> AddressStatus.Idle
        AddressFailure.OtherServer -> AddressStatus.OtherServer
        AddressFailure.HomeNetworkNotAllowed -> AddressStatus.HomeNetworkNotAllowed
        AddressFailure.TailscaleOff -> AddressStatus.TailscaleOff
        is AddressFailure.BadCertificate -> AddressStatus.BadCertificate
    }
}

private fun ServerAddress.place() = when (kind) {
    AddressKind.HOME -> AddressPlace.HomeNetwork
    AddressKind.TAILSCALE -> AddressPlace.Tailscale
    AddressKind.INTERNET -> AddressPlace.Internet
}

private fun CertificateProblem.toAddProblem() = when (this) {
    CertificateProblem.NOT_TRUSTED -> AddProblem.CertificateNotTrusted
    CertificateProblem.EXPIRED -> AddProblem.CertificateExpired
    CertificateProblem.OTHER_NAME -> AddProblem.CertificateOtherName
}
