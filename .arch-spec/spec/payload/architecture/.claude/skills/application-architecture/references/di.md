# Dependency injection — one Metro graph (component: architecture)

Spec: `.arch-spec/spec/specs/30-di.md`. Golden rule in `SKILL.md`: DI-06 (interface + implementation that
contributes itself). Feature registration (DI-15) is in the feature-trio reference; which Kotlin versions Metro supports
(BUILD-46) in the toolchain reference.

Contents: 1. The graph · 2. Where bindings live · 3. Shapes · 4. Qualifiers and scopes ·
5. Collisions and optional sets · 6. Startup · 7. Tests

---

## 1. The graph

**DI-01** — The app has one graph, declared per platform in `:shared` (AndroidAppGraph, IosAppGraph, both
extending the common SharedGraph) and created once by the platform's entry point through SharedApp. What only a
platform can supply (the Android `Context`, the debug flag) is a factory or constructor parameter. Every screen
ViewModel is contributed to the graph and obtained with `metroViewModel()`. *Why:* one graph per process keeps
singletons single; declaring it per platform lets each add its own inputs, and a missing binding still fails the
compilation, not a launch.
<!-- origin: arch-spec DI-01 -->

**DI-02** — Every binding goes to `AppScope`; there are no ViewModel-, Activity- or flow-scoped graphs.
Per-screen state belongs to the ViewModel, per-flow state to Scopes. A type gets `@SingleIn(AppScope::class)`
only when it holds state or something expensive. *Why:* one scope keeps the graph flat and predictable.
<!-- origin: arch-spec DI-02 -->

**DI-03** — Constructor injection is the only form. An entry point reads what it needs from the graph it
created; nothing below the host sees the graph. *Why:* constructor injection makes every class constructible in
a plain test; a graph passed around is a service locator.
<!-- origin: arch-spec DI-03 -->

## 2. Where bindings live

**DI-04** — A binding is contributed by the module that owns the implementation, with an annotation on the
implementation; there is no list of modules to maintain. UI modules contribute only their ViewModels. `:shared`
holds only environment config (MOD-15), bindings that span two siblings (MOD-19) and its ViewModel factory.
*Why:* a binding next to its implementation cannot be forgotten when the implementation moves; the host wires
only what nobody else may see.
<!-- origin: arch-spec DI-04 -->

**DI-05** — Every module that declares an `@Inject` constructor or a `@Contributes…` type applies the
`{{CONVENTION_PREFIX}}.kmp.metro` convention (`feature.ui` and `feature.domain` include it), and `:shared`
depends on it directly (MOD-14). *Why:* the compiler plugin works only in modules where it runs and reads
contributions only from modules it can see; both omissions surface later as a confusing missing binding in
`:shared`.
<!-- origin: arch-spec DI-05 -->

## 3. Shapes

```kotlin
@Inject
@SingleIn(AppScope::class)                    // only when it holds state
@ContributesBinding(AppScope::class)          // binding = binding<X>() when it has several supertypes
class DefaultOrdersInteractor internal constructor(
    private val dispatchers: DispatcherProvider,
) : OrdersInteractor
```
The class is public with an `internal` constructor: the graph is generated in `:shared`, and Metro treats a contribution
that is internal to another module as missing. A type that cannot be annotated, or must stay `internal`, comes from a
provider interface:

```kotlin
@ContributesTo(AppScope::class)
interface OrdersProviders {
    @Provides fun ordersConfig(): OrdersConfig = OrdersConfig(pageSize = 50)
}
```
A ViewModel is contributed to a map, and `metroViewModel()` finds it by class:

```kotlin
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class OrdersViewModel(private val interactor: OrdersInteractor) : BaseViewModel(), OrdersViewModelContract
```
A ViewModel that reads route arguments is assisted instead (presentation reference, UI-10).

**DI-07** — Every seam a test fakes (interactor, service, store, cache, clock, dispatcher, OS facility) is an
interface; pure stateless helpers (validators, mappers, policies) stay concrete classes or `object`s used
directly. *Why:* interfaces where they buy a fake, concrete code where they would only add ceremony.
<!-- origin: arch-spec DI-07 -->

**DI-08** — Injected configs are `data class`es, never a bare primitive or a `typealias` for one. Environment
configs have no defaults and are set in one place (MOD-15); tuning configs may be defaulted by their owner.
*Why:* two unqualified `String`s are the same key to a graph; a missing environment binding must fail the build,
not fall back to a placeholder.
<!-- origin: arch-spec DI-08 -->

**DI-09** — The KDoc of a consumer-declared port says that it is deliberately left unbound in its module and
that the host binds it (MOD-19). *Why:* without it the next agent "fixes" the missing binding inside the feature
and creates the sibling edge the port exists to avoid.
<!-- origin: arch-spec DI-09 -->

## 4. Qualifiers and scopes

**DI-10** — Each module that owns a client, a long-lived scope or a private dispatcher declares qualifiers in
its `…/di/Qualifiers.kt` and qualifies every HTTP client, app-lifetime scope and module-private
dispatcher; a per-screen config another screen might also need is qualified per consumer.
*Why:* qualifiers make ownership explicit, let two modules provide the same type without colliding, and make
"which client does this call use?" answerable from the signature.
<!-- origin: arch-spec DI-10 -->

```kotlin
@Qualifier annotation class OrdersScope        // CoroutineScope
@Qualifier annotation class OrdersIoDispatcher // CoroutineDispatcher
```

**DI-11** — App-lifetime scopes are provided `@SingleIn(AppScope::class)` as `CoroutineScope(SupervisorJob() + dispatcher)`
under the owning module's qualifier. `GlobalScope` and ad-hoc scopes created inside classes are forbidden.
*Why:* `SupervisorJob` keeps one failing child from cancelling the rest; an injected scope can be replaced by a
test scope driven by virtual time.
<!-- origin: arch-spec DI-11 -->

## 5. Collisions and optional sets

**DI-12** — No duplicate unqualified bindings: when two modules provide one type, all but at most one are
qualified, and singletons that must be identical (one `Json` configuration) are provided once and reused.
*Why:* duplicates compile in their own modules and fail only when the host aggregates them — the error points
at the host, not the cause.
<!-- origin: arch-spec DI-12 -->

**DI-13** — A `Set<T>` that may legitimately be empty (plugin drivers, contributions from optional components)
is declared with `@Multibinds(allowEmpty = true)` on the graph interface that consumes it; contributors add with
`@ContributesIntoSet`. A set of a type that exists on one platform is declared on that platform's graph.
*Why:* without `@Multibinds` an empty set is a missing binding, and the build fails exactly in the
configuration that did not install the optional module (MOD-03).
<!-- origin: arch-spec DI-13 -->

```kotlin
internal interface SharedGraph : ViewModelGraph {
    @Multibinds(allowEmpty = true)
    val hostExtensions: Set<HostExtension>   // may be empty: no optional module installed
}
```

## 6. Startup

**DI-14** — Machinery that must start with the app (the foreground watch, a polling cache, a filter that must see the first
request, a stale-file sweeper) implements StartupTask and contributes itself to the set the shared startup runs.
`startShared(…)` in `:shared` is the **only** startup code of both apps, in this order: logging, feature registration, every
`StartupTask.start()`. Nothing starts work in a constructor or `init`, and nothing is added to `Application.onCreate` or to
the iOS app instead. `start()` returns quickly; long work is launched on the task's own injected scope; the order between
tasks is not defined. Objects bound to the Android Activity implement HostActivityObserver.
*Why:* a lazy singleton starts whenever the first screen touches it, so behaviour depends on navigation order;
one function gives both platforms the same start.
<!-- origin: arch-spec DI-14 -->

```kotlin
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<OrdersCache>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultOrdersCache internal constructor(@OrdersScope private val scope: CoroutineScope) : OrdersCache, StartupTask {
    override fun start() { scope.launch { pollWhileForeground() } }
}
```

## 7. Tests

**DI-16** — Unit tests construct the class under test directly with fakes and never build a graph. The one
exception is the host's graph test in `:shared`, which creates the real graph and asserts the set and map
entries the app relies on. *Why:* direct construction is faster and fails to compile when a dependency is added,
exactly when the test must be updated; the graph test covers what the compiler accepts silently, a contribution
that is not there.
<!-- origin: arch-spec DI-16 -->
