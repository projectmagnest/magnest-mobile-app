package io.projectmagnest.network.di

import dev.zacsweers.metro.Qualifier

/** App-lifetime scope of this module (`SupervisorJob + Default`): the server watch and similar small jobs. */
@Qualifier
annotation class NetworkScope
