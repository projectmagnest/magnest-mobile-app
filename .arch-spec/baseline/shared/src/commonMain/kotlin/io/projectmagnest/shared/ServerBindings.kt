package io.projectmagnest.shared

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.network.server.FixedServerProvider
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

/**
 * The **one** place that decides which server the app talks to (NET-01). Here it is an address per build type, from the
 * installer's answers.
 *
 * An app whose user types or switches the server deletes this file and binds its own [ServerProvider] over the stored address;
 * nothing else changes.
 */
@BindingContainer
@ContributesTo(AppScope::class)
internal object ServerBindings {

    @Provides
    @SingleIn(AppScope::class)
    fun provideServerProvider(build: AppBuild): ServerProvider =
        FixedServerProvider(Server(baseUrl = if (build.isDebug) DEBUG_BASE_URL else RELEASE_BASE_URL))
}

private const val DEBUG_BASE_URL = "https://api.example.invalid/"
private const val RELEASE_BASE_URL = "https://api.example.invalid/"
