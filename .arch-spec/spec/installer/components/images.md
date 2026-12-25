# Component: images (Recommended)

Rules: `specs/recommended/images.md` (IMG-01 … IMG-09); KMP-04; toolchain pin `specs/toolchain.md` (BUILD-39). Shorthands as in
`INSTALL.md`: `SPEC=.arch-spec/spec`, `R` = `python3 $SPEC/installer/render.py --target .`

## What it adds

| Module / file | Purpose |
|---|---|
| `:files` (`{{ROOT_PACKAGE}}.files`) | `FilesConfig`, `FileUrlResolver` |
| `:images` (`{{ROOT_PACKAGE}}.images`) | the Coil `ImageLoader` over a `ServerHttpClientFactory` client (`ImageLoaderBindings`), its registration at startup (`ImageLoaderStartup`), cache keys per server (`ServerImageKeys`), `{{THEME_PREFIX}}RemoteImage`, `{{THEME_PREFIX}}Avatar`, `Initials` |
| `shared/…/shared/FilesBindings.kt` | the host's `FilesConfig`; a new file, no Core file edited |
| tests | resolver, cache keys, initials |
| skill refs | `application-architecture/references/images.md`, `compose-ui/references/images-ui.md` |

Marker edits: `include(":files")`, `include(":images")`, two `:shared` dependency lines, skill index lines, `CLAUDE.md` `components` +
`modules`. The catalog entries (`coil`, `coil-compose`, `coil-network-ktor`) ship in the foundation catalog.

## Prerequisites

- `network` installed (the server, the client factory).
- Optional: `auth-session`, before or after: images of the current server then carry the session's token.

## Questions (skippable)

| Ask | Default |
|---|---|
| "Are files served from the API host under `v1/files/`, or from another host/path?" | API host + `v1/files/` (example contract) |

Another answer is applied by hand after install, in `FilesBindings.kt` (`FilesConfig(filesPath = …, baseUrl = { … })`). Nothing is a
renderer parameter.

## Install

```
R plan images
R install images
```

## Gate

```
./gradlew :androidApp:assembleDebug
./gradlew :files:testAndroidHostTest :images:testAndroidHostTest :shared:testAndroidHostTest
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
```

## Completing deferred items

None of its own; files follow the current server.

## Troubleshooting

| Symptom | Fix |
|---|---|
| "incompatible metadata version", or a demand for a newer `compileSdk`, in modules that see Coil | Coil was bumped past the project's Kotlin or Compose — revert the `coil` version (BUILD-39) |
| Server images always show the placeholder | look at the `Http-Images` log lines of a debug build: 401/403 = no or wrong credentials; no line at all = the URL is `null` |
| An image on another host has no credentials | intended (IMG-04) |
| `[Metro/MissingBinding]` for `FilesConfig` | `FilesBindings.kt` is missing, or `:files` is not a direct dependency of `:shared` |

## Commit message

`chore(arch-spec): images [spec vX.Y.Z]`
