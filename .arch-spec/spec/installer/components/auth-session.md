# Component: auth-session (Recommended)

Rules: `specs/recommended/auth-session.md` (AUTH-01 … AUTH-17); KMP-03, KMP-04.

## What it adds

| File | Purpose |
|---|---|
| `auth/src/commonMain/…` (module `:auth`) | `AuthManager` + `DefaultAuthManager`, `TokenVerdict`, bearer header and refused-token observer for `:network`'s seams, `SessionShell` / `SessionPolicy` |
| `auth/src/androidMain/…`, `auth/src/iosMain/…` | the encrypted store: Android Keystore, iOS Keychain |
| `auth/src/commonTest/…`, `auth/src/androidDeviceTest/…` | tests over `AuthTestEnv`; the Keystore round trip (needs a device) |
| `shared/…/shared/session/SessionHostExtension.kt`, `SessionHostConfig.kt` | the session's host layer: navigation, notice, the app's choices |
| `shared/…/shared/session/PlaceholderSignIn.kt` | **placeholder** sign-in that takes a token as text; the app replaces it |
| `shared/src/commonMain/composeResources/values/session_strings.xml` | notice texts |
| `.claude/skills/application-architecture/references/auth-session.md` | skill reference |

Marker inserts: settings (`:auth`), shared dependencies, `FeatureRegistrations.kt`, the backup exclusions in
`androidApp/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml`, the skill index, `CLAUDE.md`.

## Prerequisites

`network` installed (it supplies `ServerProvider`, the `Json`, the client seams).

## Questions

None. Tell the user:

- The app has to bring its own sign-in screen; the placeholder is only for trying out.
- How the backend says "token no longer valid" is an **example contract** (`ExampleTokenVerdict`); adapt it in code.
- There is no token refresh. If the backend issues refresh tokens, this version is not the right one.

## Install

```
R plan auth-session
R install auth-session
```

Check that the exclusion lines are in both backup rule files. If someone removed the markers by hand, the insert fails with "marker
block not found": restore the markers and re-run.

## Gate

```
./gradlew :androidApp:assembleDebug
./gradlew :auth:testAndroidHostTest :shared:testAndroidHostTest
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
```

Optional, on an emulator: `./gradlew :auth:connectedAndroidDeviceTest` (real Keystore cryptography).

## Completing deferred items

None of its own.

## Troubleshooting

| Symptom | Fix |
|---|---|
| The app starts on the home screen, then jumps to sign-in | expected while the stored session is read; add a launch screen (spec: "Adapting") |
| The app never leaves the sign-in screen | `SessionHostConfig.signInRoute` is not the route of the registered sign-in destination, or no server is current |
| A 401 does not end the session | the body has none of the codes in `ExampleTokenVerdict`; adapt it |
| `more than one ServerHeader is bound for [authorization]` | another module contributes the same header; keep one |
| Signed out after every restart (Android) | the Keystore of this device fails; look for "secure store" in the log |

## Commit message

`chore(arch-spec): auth-session [spec vX.Y.Z]`
