# ADR-0003 — Explicit feature registration; multibinding as the scale path

Status: accepted · Area: MOD-18, DI-15, UI-18

## Context

Features attach their destinations to the single `NavHost` through `FeatureApi.registerGraph`. They must be
collected somewhere. Options: DI contributions (`@ContributesIntoSet` in each `:x-ui`), or explicit calls in the
host's startup. Most features also need **host-supplied seams** (routes and result keys of
siblings, MOD-18), which only the host can fill.

## Decision

The host registers features **explicitly**:
```kotlin
// :shared, FeatureRegistrations.kt
internal fun registerFeatures() {
    HomeFeatureImpl(settingsRoute = SettingsRoutes.MAIN).addToRegistry()
    SettingsFeatureImpl().addToRegistry()
}
```
`FeaturesHolder` keeps them in insertion order, de-duplicated by concrete class; tests call `clear()`.

## Consequences

- Seams are visible in one place; a missing seam is a reviewable `null`, not a hidden DI binding.
- A new feature needs one line in the host (installer marker `feature-registrations`).
- **Scale path:** when the number of features makes the list unwieldy, switch to a contributed
  `Set<FeatureApi>` with
  seams supplied through injected host-provided link objects; record that as a new ADR superseding this one.
- `FeaturesHolder` is a global mutable registry; tests that register features must clear it afterwards.

## Amendment: Kotlin Multiplatform

The calls moved from the Android `Application` to `registerFeatures()` in `:shared`, which the shared startup runs on both
platforms (DI-14, DI-15). The decision is unchanged: with one list per platform, a feature would sooner or later be missing on
one of them.

`FeaturesHolder` no longer de-duplicates by concrete class. In a shrunk release build R8 merged two small feature classes into
one, the second registration replaced the first, and the app crashed at launch because the start route had no destination. The
registry is now a plain list; the shared startup clears it before registering, so a second run still cannot attach a graph
twice.
