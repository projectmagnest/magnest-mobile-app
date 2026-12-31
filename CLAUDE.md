# Magnest

Multi-module app for Android and iOS — Kotlin Multiplatform, Compose Multiplatform, Metro DI, Gradle convention
plugins in an included `build-logic` build. Every module's package lives under `io.projectmagnest`; convention plugins are
`projectmagnest.kmp.*` and, for feature modules, `projectmagnest.feature.*`; the design system
is **MagnestTheme**. The architecture was rolled in from a spec whose copy, install state and pristine baseline live in `.arch-spec/` (committed; never edit
`.arch-spec/baseline/` by hand). There is no iOS app yet: only the shared code compiles for iOS.

Codes such as `MOB-LIB-7` in comments and skills are the product's story numbers; their descriptions are not public.

## Architecture & conventions

Skills are the source of truth; this file only points at them. When a pointer here and a skill disagree, the
skill wins and this file is fixed in the same change.

- **application-architecture** — module layout and dependency direction, the build system (convention plugins,
  version catalog, toolchain gotchas), DI, the kernel (logging, flow state, seams), presentation (ViewModel
  contract, navigation), data and errors, testing, and every installed infra component. Load it before adding a
  module, wiring DI, editing Gradle files, or writing domain / ViewModel code.
- **compose-ui** — the design system (**MagnestTheme** colors / typography / dimens), the base UI kit,
  host chrome (app bar, banners) and screen layout. Load it before building or styling any screen or preview.
- **add-feature** — scaffolds a new feature (three modules), wires it into the host, writes its first screen.
  Load it whenever asked to add a feature.
- **skills-maintenance** — the only way skills change: amend, capture, audit, hygiene, new skill, upgrade from a
  newer spec. Load it when a convention changes, when a task ends with a new pattern, or when skills look stale.

Installed components (one line each; components add their own line on install):
<!-- <arch-spec:components> -->
- **foundation** — root Gradle files, version catalog, `build-logic` convention plugins (`projectmagnest.kmp.*`, `.feature.*`, `.android.*`), one version for both apps, signing in `androidApp/build.gradle.kts`.
- **architecture** — kernel modules, the shared host (`:shared`) and the thin Android app (`:androidApp`), design system and UI kit, `:core-testing`, the reference feature `library`; new features via the **add-feature** skill.
- **ai-layer** — this file, the skills in `.claude/skills/`, path-scoped rules in `.claude/rules/`, the task workflow in `.claude/workflow/`, skill tooling in `tools/skills/`.
- **network** — `:network`: `ApiClient` (Ktor) for every endpoint, the runtime server address (`ServerProvider`, bound in `:server`), the one `Json`, problem+json errors, debug HTTP logging. Skill ref: `application-architecture/references/network.md`.
- **auth-session** — `:auth`: one long-lived token per server, stored encrypted (Keystore / Keychain), no refresh. The feature `connect` signs in on the server's own page and calls `AuthManager.signIn`; `:shared` `session/` navigates and shows the notice. Skill ref: `application-architecture/references/auth-session.md`.
- **images** — `:files` (addresses of files on the current server) and `:images` (the one Coil loader over a `ServerHttpClientFactory` client, `MagnestRemoteImage`, `MagnestAvatar`); host config in `:shared` `FilesBindings.kt`. Skill refs: `application-architecture/references/images.md`, `compose-ui/references/images-ui.md`.
- **paging** — `Pager<K, P, T, F>` (page numbers or cursors) in `:lib-common` (`io.projectmagnest.libcommon.paging`) + `PagingScrollTrigger` / `pagingFooter` in `:lib-ui`; recipe `.arch-spec/spec/specs/patterns/paginated-picker.md`. Skill refs: `application-architecture/references/paging.md`, `compose-ui/references/paging-ui.md`.
- **connectivity** — `:connectivity`: `ConnectivityMonitor`, changes of the phone's network and VPN. Skill ref: `application-architecture/references/connectivity.md`.
- **ci-cd** — four GitHub Actions workflows (PR gate, publish on merge, release trigger, release build); setup in `ci_runbook.md`, QA guide in `docs/qa-installing-builds.md`. Skill ref: `application-architecture/references/ci-cd.md`.
- **docs** — `README.md`, layered behaviour docs in `.docs/` (PO / QA / developer parts), decision records in `.docs/decisions/`.
<!-- </arch-spec:components> -->

## Modules

One line per module — `module` `package` — purpose (components and the add-feature skill add lines here):
<!-- <arch-spec:modules> -->
- `:androidApp` `io.projectmagnest.app` — the Android app: App (creates SharedApp), MainActivity, manifest, signing
- `:shared` `io.projectmagnest.shared` — the host of both apps: dependency graph, feature registration, startup, AppNavHost (single NavHost + host chrome), the iOS framework
- `:lib-common` `io.projectmagnest.libcommon` — kernel: Reporter + logTag, Scopes, StartupTask, AppForegroundWatch, DispatcherProvider, TimeSource, UrlEncoder (no Compose, no UI)
- `:feature-api` `io.projectmagnest.featureapi` — FeatureApi contract + FeaturesHolder registry
- `:lib-ui` `io.projectmagnest.libui` — MagnestTheme tokens, host chrome (AppStatusBar, TopSnackbar, app menu), base UI kit, BaseViewModel, nav helpers
- `:core-testing` `io.projectmagnest.coretesting` — runMainTest, recordReports, TestDispatcherProvider, FakeTimeSource (commonTest only)
- `:<feature>-ui-api` / `:<feature>-ui` / `:<feature>` `io.projectmagnest.<feature>.ui.api` / `.ui` / `.domain` — one trio per feature
- `:home-ui-api` / `:home-ui` `io.projectmagnest.home.ui.api` / `.ui` — Home, so far only a notice that it is under construction; no domain module yet
- `:library-ui-api` / `:library-ui` / `:library` `io.projectmagnest.library.ui.api` / `.ui` / `.domain` — the start destination: the grid of the user's images, and the newest 300 kept on the phone
- `:settings-ui-api` / `:settings-ui` / `:settings` `io.projectmagnest.settings.ui.api` / `.ui` / `.domain` — the server's addresses, signing out and changing the server
- `:collections-ui-api` / `:collections-ui` / `:collections` `io.projectmagnest.collections.ui.api` / `.ui` / `.domain` — the list of collections with Unsorted, its first 100 entries kept on the phone, and the page of one collection with its sections; creating, changing and trashing collections
- `:item-ui-api` / `:item-ui` / `:item` `io.projectmagnest.item.ui.api` / `.ui` / `.domain` — the item view: one image full screen with zoom and its details, swiping through the grid it was opened from, changing its texts and collections, compressing it, moving it to the trash, sharing and saving to the phone
- `:trash-ui-api` / `:trash-ui` / `:trash` `io.projectmagnest.trash.ui.api` / `.ui` / `.domain` — the trash: images and collections with the days they have left, looking at an image, restoring, deleting for good, emptying
- `:connect-ui-api` `io.projectmagnest.connect.ui.api` — routes of the connect screens
- `:connect-ui` `io.projectmagnest.connect.ui` — the launch screen with the artwork, entering the server's address, the question about the home network, "Connected", and the browser tab for signing in
- `:connect` `io.projectmagnest.connect.domain` — checking the address and signing in with PKCE; tells the server about a sign-out
- `:saving-ui-api` / `:saving-ui` / `:saving` `io.projectmagnest.saving.ui.api` / `.ui` / `.domain` — saving images from other apps: the sheet over the app that shares, the copies of what was shared, the choice of collection and quality, and the upload queue
- `:network` `io.projectmagnest.network` — HTTP stack and its DI seams; no Compose, no session knowledge
- `:api-client` `io.projectmagnest.apiclient` — the server's API, generated at build time from `api-client/openapi/`; data layers only
- `:auth` `io.projectmagnest.auth` — session infrastructure; no UI, no Compose; plugs the bearer header into `:network`
- `:files` `io.projectmagnest.files` — server-file addresses, text files outside of backups, the port for images kept on the phone (no UI)
- `:images` `io.projectmagnest.images` — Coil image loading and the remote-image / avatar composables
- `:local-images` `io.projectmagnest.localimages` — images on the phone that are not on the server yet: real format, size, animation, small pictures, cropping, HEIC to JPEG, whether it is a screenshot and of which app; no UI, no Compose
- `:upload-queue` `io.projectmagnest.uploadqueue` — images that were saved and are not on the server yet: kept, sent in the background; no UI, no Compose
- `:content` `io.projectmagnest.content` — the user's images as the server lists them (library, Unsorted, collections), whose they are, lists that load themselves again, the sections kept on the phone, changing and compressing them, and the image files kept on the phone; no UI, no Compose
- `:editing` `io.projectmagnest.editing` — what several features show to change content: the list of collections with a new one, moving images to a section, two versions of a text, the question before leaving, the message with "Undo", selecting several images, the question before compressing
- `:connectivity` `io.projectmagnest.connectivity` — changes of the phone's network; no UI, no Compose
- `:server` `io.projectmagnest.server` — the user's server: addresses, proof of identity, plain HTTP only at home, access to the home network, getting back on Tailscale; no UI, no Compose
<!-- </arch-spec:modules> -->

Dependency direction (never invert; only `:androidApp` depends on the host `:shared`):
```
:androidApp ──▶ :shared ──▶ :x-ui ──▶ :x-ui-api ──▶ :feature-api ──▶ :lib-common
                   │          ├────▶ :x (domain) ──────────────────▶ :lib-common
                   │          └────▶ :lib-ui ──▶ :feature-api, :lib-common
                   └──▶ infra modules ──▶ :lib-common          (:core-testing: test source sets only)
```

**Every UI feature is three modules** — `x-ui-api` (contract: routes + marker interface), `x-ui` (screens,
ViewModels), `x` (domain, no Compose). Features never depend on each other; the host wires them together.
A trivial feature may omit the domain module. Use the **add-feature** skill to create one.

## Build / verify

```
./gradlew assembleDebug                           # full build (configuration cache is on)
./gradlew testAndroidHostTest                     # all shared unit tests, on the JVM — the CI gate
./gradlew :<module>:testAndroidHostTest           # one module while iterating
./gradlew compileTestKotlinIosSimulatorArm64      # shared code and tests also compile for iOS (no Xcode needed)
./gradlew spotlessApply                           # format Kotlin + build scripts (ktlint); run before verifying
./gradlew spotlessCheck checkModuleGraph :androidApp:lintDebug   # formatting, module dependency rules, Android Lint
bash tools/skills/lint.sh && bash tools/skills/check-refs.sh    # AI-layer health (skills, rules, this file)
python3 .arch-spec/spec/installer/render.py --target . status   # installed components, deferred items
```

## Non-negotiables (details and reasons in the skills)

- Versions only in `gradle/libs.versions.toml`; shared build config only in `build-logic` convention plugins;
  module build files are declarative.
- On AGP with built-in Kotlin never apply the standalone Kotlin Android plugin; the configuration cache stays
  on, so build scripts read files only through `providers`.
- Formatting is ktlint's (`spotlessApply`), not yours; lint findings are fixed, never added to
  `androidApp/lint-baseline.xml`; a red `checkModuleGraph` means the dependency is wrong, not the check.
- Log only through the kernel Reporter (`where = logTag`); never a platform log elsewhere; never log
  credentials.
- Shared code is common first: no `android.*` or `java.*` in `commonMain`; a platform part goes behind an interface or
  `expect` in `androidMain` / `iosMain`.
- Every screen: a contributed ViewModel + thin base class + a per-screen contract interface; navigation code only in
  the feature's FeatureImpl.
- Style only from **MagnestTheme** tokens; no hardcoded colors, sizes or user-visible text.
- Every non-trivial class gets a unit test in `commonTest` with hand-written fakes; no mocking library.

## Working on a task

- Follow `.claude/workflow/general.md`: analyse → ask explicitly → plan → implement only after explicit
  approval → update the owning skill in the same change. Templates: `.claude/workflow/templates/`.
- Questions for a non-developer decision maker follow `.claude/workflow/ba-round-rules.md`.
- Task folders live in `.claude/no-commit-files/<task>/`, excluded through `.git/info/exclude`. Committed files
  never point into them.
- Unit tests are the default verification; device / emulator verification runs only when explicitly asked.
- Never commit, push or open a pull request unless asked; then work on a branch, never on the default branch.

## Deferred items

Questions skipped at install time (design, backend URLs, signing …) rendered safe placeholders. They are listed
under `deferred` in `.arch-spec/state.json`; `render.py status` (above) prints them with a hint. Completing
one follows `.arch-spec/spec/INSTALL.md`, section "Complete deferred items".

## Keeping the AI layer true

- A change that extends or alters a convention updates the owning skill (and the `.docs` page describing the
  behaviour, if any) **in the same change**, with a `CHANGELOG.md` entry next to that skill's `SKILL.md`.
- Skills change only through the **skills-maintenance** procedures; spec rules are overridden with a recorded
  Project override block, never edited silently.
- Before declaring a task done, run the capture checklist from **skills-maintenance**.
