# Component: connectivity (Recommended)

Rules: `specs/recommended/connectivity.md` (CONN-01 … CONN-08).

## What it adds

| File | Purpose |
|---|---|
| `connectivity/build.gradle.kts` | the module; platform HTTP engines for the probe |
| `connectivity/src/androidMain/AndroidManifest.xml` | `ACCESS_NETWORK_STATE`, `INTERNET` |
| `connectivity/src/commonMain/…` | the watch, the health probe on its own engine, pure resolver, probe on return to the foreground |
| `connectivity/src/androidMain/…`, `iosMain/…` | link state per platform (`ConnectivityManager`, `NWPathMonitor`) and the engines |
| `…/connectivity/banner/*` | pure banner policy + the banner controller |
| `connectivity/src/commonTest/…` | resolver table, watch (virtual time), probe (`MockEngine`), banner tests |
| `shared/src/commonMain/…/shared/connectivity/ConnectivityBannerExtension.kt`, `composeResources/values/connectivity_strings.xml` | the optional banner layer of the host |
| `.claude/skills/application-architecture/references/connectivity.md` | skill reference |

The server address is not asked: the probe follows the current server of `network` at runtime.

## Prerequisites

`network` installed. A health endpoint on the backend (unauthenticated, cheap, 2xx when healthy, no redirect).

## Questions (all skippable)

| Parameter | Ask | Safe placeholder |
|---|---|---|
| `HEALTH_PATH` | "Health-check path, relative to the server address (no leading slash)?" | `health` (deferred `connectivity.healthPath`) |
| — | "Show a banner when the server can't be reached?" | yes; for *no*, delete the two banner files after the install (CONN-07) |

## Install

```
R plan connectivity
R install connectivity
```

No manual edits.

## Gate

```
./gradlew :androidApp:assembleDebug
./gradlew :connectivity:testAndroidHostTest :shared:testAndroidHostTest
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
```

## Completing deferred items

- **`connectivity.healthPath`**: `R set HEALTH_PATH=…`, then `R rerender HEALTH_PATH`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| Banner "No connection to the server" on a working network | open `<server address><health path>` in a browser: it must answer 2xx itself, without a sign-in or a redirect |
| The same banner right after the install, with both server addresses skipped | expected: a skipped address becomes the placeholder server `https://api.example.invalid/`, which is selected and never answers. Set the address, or replace `ServerBindings.kt` with the app's own `ServerProvider`; while that returns `null` there is no probe and no banner |
| No probe at all, the state stays `UNKNOWN` | no server is selected (`ServerProvider.current` is `null`) |
| Banner never appears in airplane mode | the app lacks `ACCESS_NETWORK_STATE` in the merged manifest — check manifest merging |
| `http://` servers are always unreachable on Android | cleartext traffic is off by default; the app has to allow it for the hosts it needs |

## Commit message

`chore(arch-spec): connectivity [spec vX.Y.Z]`
