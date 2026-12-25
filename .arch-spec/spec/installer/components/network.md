# Component: network (Recommended)

Rules: `specs/recommended/network.md` (NET-01 … NET-12) and KMP-03, KMP-04, on top of Core DATA-10 … DATA-24.

## What it adds

| File | Purpose |
|---|---|
| `network/build.gradle.kts` | the module: Ktor, with the OkHttp engine on Android and the Darwin engine on iOS |
| `network/src/androidMain/AndroidManifest.xml` | `INTERNET` permission |
| `…/network/ApiClient.kt`, `ServerHttpClientFactory.kt` | the business client; the factory of every HTTP client |
| `…/network/server/*` | `Server`, `ServerProvider`, `FixedServerProvider`, the switch guard, `ServerCache` |
| `…/network/{ServerHeader,ApiObserver}.kt` | the seams optional modules contribute to |
| `…/network/{ApiError,HttpStatus}.kt`, `dto/ApiEnvelope.kt` | error helpers and the example envelope |
| `…/network/log/*` | HTTP logging through `Reporter`: masking, splitter, stored policy |
| `…/network/di/*` | `Json`, the sets, the engine of each platform |
| `shared/…/shared/ServerBindings.kt` | the app's one choice of server (a fixed address per build type) |
| `network/src/commonTest/…` | tests over Ktor's `MockEngine`, with the reusable `support/NetworkTestEnv.kt` |
| `.claude/skills/application-architecture/references/network.md` | skill reference |

Marker inserts: `settings.gradle.kts` (`:network`), `shared/build.gradle.kts`, the application-architecture `SKILL.md` references
index, `CLAUDE.md` components + modules. Catalog entries (Ktor, kotlinx-serialization) are already in Core's
`gradle/libs.versions.toml`.

## Prerequisites

`architecture` installed.

## Questions (all skippable)

| Parameter | Ask | Safe placeholder |
|---|---|---|
| `BASE_URL_DEBUG` | "API base URL for debug builds (ends with `/`)?" | `https://api.example.invalid/` (deferred `network.baseUrl`) |
| `BASE_URL_RELEASE` | "…and for release builds?" (default: same as debug) | = `BASE_URL_DEBUG` |

If the app's **user** enters or switches the server, skip both and tell the user that `ServerBindings.kt` is to be replaced by their
own `ServerProvider` (skill reference, section 2). Also tell them the envelope / error shape is an **example contract** they adapt in
code (`dto/ApiEnvelope.kt`, `ApiError.kt`) — it is not asked.

## Install

```
R plan network
R install network
```

No manual steps.

## Gate

```
./gradlew :androidApp:assembleDebug
./gradlew :network:testAndroidHostTest :shared:testAndroidHostTest
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
```

## Completing deferred items

- **`network.baseUrl`**: `R set BASE_URL_DEBUG=https://…/ BASE_URL_RELEASE=https://…/`, then `R rerender BASE_URL_DEBUG
  BASE_URL_RELEASE` (re-renders `shared/…/ServerBindings.kt` if unmodified; otherwise edit its two constants by hand). Re-run the
  gate.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `Server.baseUrl must be an http(s) URL ending with '/'` at startup | the address lacks the trailing slash; `R set` validates it, a hand edit does not |
| `[Metro/MissingBinding]` for `ServerProvider` | `ServerBindings.kt` was deleted and no own provider is contributed, or its module is not a direct dependency of `:shared` |
| `[Metro/DuplicateBinding]` for `ServerProvider` | an own provider was added and `ServerBindings.kt` is still there |
| `CLEARTEXT communication … not permitted` (Android), `-1022` (iOS) | the server is plain `http://`; the app has to allow it (network security config, `Info.plist`) |
| `more than one ServerHeader is bound for [authorization]` | two modules contribute the same header; keep one |
| every call ends in `NoServerException` | the provider's `current` is `null`: no server chosen, or the stored one is not read yet |

## Commit message

`chore(arch-spec): network [spec vX.Y.Z]`
