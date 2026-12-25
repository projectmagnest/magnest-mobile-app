package io.projectmagnest.libcommon.context

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * In-memory holder that keeps flow-scoped models alive across the screens of one flow, so large objects
 * never travel through navigation arguments (routes carry ids only).
 *
 * A [Scope] is created lazily by [getOrOpenScope], replaced by [updateScope], read without creating by
 * [peekScope], read-and-closed in one step by [consumeScope], and destroyed by [closeScope] — typically from
 * the owning ViewModel's `onCleared()`.
 *
 * Features declare their own [ScopeKey]s and [Scope] types; this class never changes when a flow is added.
 *
 * **Not process-death safe.** The store lives in memory only, so a consumer MUST tolerate a missing scope
 * (fall back to a re-read, or step back). Anything that must survive process death belongs in a route
 * argument or in the back stack's saved state instead.
 *
 * Every operation is atomic: the store is an immutable map swapped by compare-and-set, because common code has no
 * lock. Two threads opening the same scope at once may both call [ScopeKey.create]; both get the one that won.
 */
@Inject
@SingleIn(AppScope::class)
@OptIn(ExperimentalAtomicApi::class)
class Scopes {

    /** Marker for anything stored as a flow scope. */
    interface Scope

    /**
     * Identifies one scope slot and knows how to create it. [id] MUST be unique across the app, and [create] MUST have
     * no side effects (its result may be dropped, see [Scopes]).
     */
    interface ScopeKey<T : Scope> {
        val id: String
        fun create(): T
    }

    private val store = AtomicReference(emptyMap<String, Scope>())

    @Suppress("UNCHECKED_CAST")
    fun <T : Scope> getOrOpenScope(key: ScopeKey<T>): T {
        while (true) {
            val current = store.load()
            current[key.id]?.let { return it as T }
            val created = key.create()
            if (store.compareAndSet(current, current + (key.id to created))) return created
        }
    }

    fun <T : Scope> updateScope(key: ScopeKey<T>, scope: T) {
        swap { it + (key.id to scope) }
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Scope> peekScope(key: ScopeKey<T>): T? = store.load()[key.id] as T?

    /** Reads the scope for [key] (if any) and closes it — a one-shot handoff, to one caller only. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Scope> consumeScope(key: ScopeKey<T>): T? = swap { it - key.id }[key.id] as T?

    fun isOpen(key: ScopeKey<*>): Boolean = key.id in store.load()

    fun closeScope(key: ScopeKey<*>) {
        swap { it - key.id }
    }

    fun closeAll() {
        swap { emptyMap() }
    }

    /** Replaces the map atomically and returns the one that was replaced. */
    private inline fun swap(change: (Map<String, Scope>) -> Map<String, Scope>): Map<String, Scope> {
        while (true) {
            val current = store.load()
            if (store.compareAndSet(current, change(current))) return current
        }
    }
}
