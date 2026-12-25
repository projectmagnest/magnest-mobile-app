package io.projectmagnest.featureapi

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * Process-wide registry of the features present in this build, filled by [FeatureApi.addToRegistry] from the host's
 * startup and read by its `NavHost`.
 *
 * - It never looks at a feature's class. R8 may merge small classes with the same shape into one, so in a shrunk release
 *   build two different features can share a runtime class; a registry keyed by class would then lose one of them.
 * - The startup calls [clear] before it registers, so a second run cannot attach a graph twice.
 * - Iteration follows registration order, so destination registration is deterministic.
 *
 * Scale-up path: when the feature list grows, replace explicit registration with contributions into a
 * `Set<FeatureApi>` (`@ContributesIntoSet`); the `NavHost` side does not change.
 */
@OptIn(ExperimentalAtomicApi::class)
object FeaturesHolder {

    // An immutable list swapped atomically: common code has no lock.
    private val registered = AtomicReference(emptyList<FeatureApi>())

    fun addFeature(feature: FeatureApi) {
        while (true) {
            val current = registered.load()
            if (current.any { it === feature } || registered.compareAndSet(current, current + feature)) return
        }
    }

    fun features(): List<FeatureApi> = registered.load()

    /** Empties the registry: before the startup fills it, and after a test, which would otherwise leak into the next. */
    fun clear() = registered.store(emptyList())
}
