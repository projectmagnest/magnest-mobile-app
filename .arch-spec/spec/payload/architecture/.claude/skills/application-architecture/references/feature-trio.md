# Feature trio — contract, UI and domain modules, host seams (component: architecture)

Spec: `.arch-spec/spec/specs/10-modules.md` §3 and §6. Golden rules in `SKILL.md`: MOD-08 (three modules),
MOD-11 (no edges between features). To create a feature use the **add-feature** skill; the reference
feature is `home` (`:home-ui-api`, `:home-ui`, `:home`).

Contents: 1. The three modules · 2. Package layout · 3. Registration · 4. Seams between siblings ·
5. Checklist

---

## 1. The three modules

| Module | Package | Holds | Depends on |
|---|---|---|---|
| `x-ui-api` | `{{ROOT_PACKAGE}}.x.ui.api` | `XFeatureApi : FeatureApi`, `object XRoutes`, small link types | `api(project(":feature-api"))` only |
| `x-ui` | `{{ROOT_PACKAGE}}.x.ui` | `XFeatureImpl`, screens, ViewModels, contracts, strings, drawables | `:lib-ui`, `x-ui-api`, `x` |
| `x` | `{{ROOT_PACKAGE}}.x.domain` | interactors, models, services, DTOs, stores, its DI contributions | `:lib-common` + the infra it uses |

**MOD-09** — The contract module is a multiplatform library built with the `{{CONVENTION_PREFIX}}.feature.api`
convention only (library convention + `api(project(":feature-api"))`, its one dependency, which also brings
UrlEncoder) — no Compose convention, no Metro. `x-ui` applies `{{CONVENTION_PREFIX}}.feature.ui`, `x` applies
`{{CONVENTION_PREFIX}}.feature.domain`; their build files add only the feature's own edges (BUILD-03). *Why:* a
contract that pulls Compose or DI makes every consumer (the host, every sibling that links to it) pay for it.
<!-- origin: arch-spec MOD-09 -->

**MOD-10** — The domain module uses no Compose, ViewModel, lifecycle or navigation types. It exposes interfaces
(interactor, service, store) that the UI module fakes in tests, returns feature-level sealed outcomes (never
HTTP types), and contributes its own implementations to the graph (DI-04). *Why:* the ViewModel branches on
outcomes only; keeping HTTP and persistence out of the UI module keeps ViewModel tests pure.
<!-- origin: arch-spec MOD-10 -->

## 2. Package layout

**MOD-12** — One predictable place per role:

```
x-ui-api  …/x/ui/api/XFeatureApi.kt, XRoutes.kt, [XLink.kt]
x-ui      …/x/ui/XFeatureImpl.kt
          …/x/ui/<screen>/XScreen.kt, XViewModel.kt, XViewModelContract.kt, components/*.kt
          …/x/ui/components/*.kt                     (shared within the feature)
          src/commonMain/composeResources/values/strings.xml   (keys prefixed with the feature id)
x         …/x/domain/XInteractor.kt, DefaultXInteractor.kt
          …/x/domain/model/XModels.kt
          …/x/domain/network/{XService, <Transport>XService, XMapper}.kt, dto/XDtos.kt   (with a backend)
          …/x/domain/di/XProviders.kt               (only for types that cannot be annotated, DI-06)
```
Kotlin paths are under `src/commonMain/kotlin`; a platform part goes to the same package in `androidMain` / `iosMain`.
*Why:* an agent finds and extends code without searching; the feature template renders exactly this shape
(the reference feature's screen package is `screen`).
<!-- origin: arch-spec MOD-12 -->

## 3. Registration

**DI-15** — Features are registered explicitly in `registerFeatures()` of `:shared` (`FeatureRegistrations.kt`,
inside the `arch-spec:feature-registrations` marker block), called by the shared startup of both platforms:
`XFeatureImpl(…seams…).addToRegistry()`. The NavHost iterates `FeaturesHolder.features()`. Registration is not
done through DI and not in an entry point. *Why:* the explicit call is where host seams (section 4) are filled,
once for both platforms; a contributed set is the recorded scale-up path.
<!-- origin: arch-spec DI-15 -->

```kotlin
// :shared — FeatureRegistrations.kt, registerFeatures()
HomeFeatureImpl().addToRegistry()
ListFeatureImpl(detailsRoute = DetailsRoutes::details).addToRegistry()
DetailsFeatureImpl(itemGoneResultKey = ListRoutes.RESULT_ITEM_GONE).addToRegistry()
```

## 4. Seams between siblings

**MOD-18** — Cross-feature navigation uses host-supplied seams: the FeatureImpl declares nullable constructor
parameters with `null` defaults, and the host fills them at registration.

| Seam | Type | Example |
|---|---|---|
| fixed route | `String?` | `homeRoute: String? = null` |
| route builder | `((id: String) -> String)?` | `detailsRoute = DetailsRoutes::details` |
| result key the sibling writes | `String?` / a result key | `itemGoneResultKey = ListRoutes.RESULT_ITEM_GONE` |
| route + key bundle | data class in the **caller's** contract module | `data class CaptureLink(val route: (String) -> String, val resultKey: String)` |

A `null` seam leaves the action inert (or routes to a local stub destination), never crashes; a route and the
result key that belong to one contract travel together in one link type. *Why:* a compile dependency between
two UI modules would break the module rules; nullable seams keep each feature runnable alone and the caller
ignorant of the callee's vocabulary.
<!-- origin: arch-spec MOD-18 -->

**MOD-19** — Sibling domain modules never depend on each other. When `a` must trigger something in `b`, `a`
declares its **own** small port (`fun interface ListInvalidator { suspend fun invalidate() }`), leaves it
unbound (saying so in the port's KDoc, DI-09), and `:shared` binds it to `b`'s API with a contribution of its own. Two features needing the same capability declare two ports. *Why:* a shared port would need a
module both can see — the very dependency the rules forbid; a per-consumer port also documents what each
feature needs.
<!-- origin: arch-spec MOD-19 -->

```kotlin
// :shared — di/CrossFeatureProviders.kt
@ContributesTo(AppScope::class)
interface CrossFeatureProviders {
    @Provides fun listInvalidator(cache: OrdersCache): ListInvalidator = ListInvalidator { cache.refresh() }
}
```

## 5. Checklist for a feature change

- The contract module still has exactly one dependency (MOD-09).
- No `project(":<other feature>…")` line in any of the three build files (MOD-11).
- New sibling links are seams filled in `registerFeatures()` (MOD-18) or ports bound in `:shared` (MOD-19).
- `:shared` depends on all three modules directly (MOD-14).
- New routes follow UI-19 (presentation reference); a new result key is owned by the reader.
- Module lines in `CLAUDE.md` exist for all three modules (MOD-22).
