# Changelog

Versions follow semver. **MAJOR** changes require manual migration notes, **MINOR** adds components or rules, and
**PATCH** fixes the spec or payload without changing any rule. Each entry lists what changes in an installed project
and how the **upgrade** procedure (INSTALL.md §7) handles it.

## 0.3.0 — Kotlin Multiplatform edition: core architecture, network, session, connectivity, images, paging, CI

**MAJOR in effect.** The spec moves from an Android app to one app for Android and iOS (Kotlin
Multiplatform, Compose Multiplatform). The Core components are ported (`foundation`, `ai-layer`, `architecture`, `docs`).
Of the Recommended components, `network`, `auth-session`, `connectivity`, `images`, `paging` and `ci-cd` are ported. `access-loss`,
`engineering-menu`, `hardware-input`, `media-store` and `mitm-testing` still target the Android-only build of 0.2.0; the renderer
**refuses to install them**. There is no upgrade path from a 0.2.0 project.

**New rules**
- KMP-01, KMP-02, KMP-07 (new area, `specs/25-multiplatform.md`): no platform imports in common code; every pull request
  compiles and tests both platforms; one iOS framework with a deliberate surface. KMP-06 is reserved.
- KMP-03: `:network`, `:auth` and `:connectivity` work without the UI (checked by `checkModuleGraph`). KMP-04: data of one server never appears
  under another. KMP-05: a generated client lives in one module, its types never leave the data layer, and a test proves what the
  compiler cannot.
- BUILD-45 … BUILD-48: Kotlin's supported range of Gradle and AGP; Metro's range of Kotlin versions; Compose Multiplatform
  and the minor `compileSdk`; Android Lint for shared modules.
- KERNEL-21, UI-33: startup readiness; a launch screen is an ordinary destination that re-roots when the app is ready.

**Changed rules**
- BUILD-02 … BUILD-06, BUILD-08, BUILD-09: convention set `.kmp.library` / `.kmp.compose` / `.kmp.metro` / `.kmp.shared`; the
  `.android.library*` and `.android.hilt` ids are gone (new edition, so BUILD-09's promise starts over here).
- BUILD-15: shared tests in `commonTest`, run on the JVM and on the iOS simulator.
- BUILD-17 … BUILD-19: one version for both apps; `generateIosVersionConfig`; own build-number override for iOS; the test
  marker of iOS is a separate label.
- BUILD-22: a runtime class is not an identity under R8; `FeaturesHolder` is a plain list now (ADR-0003).
- BUILD-23 … BUILD-26: no flavors in shared modules; `:androidApp` / `:shared` in the module check; lint is about Android
  code; ktlint covers every source set.
- BUILD-30, BUILD-31 (`:androidApp` only), BUILD-35, BUILD-38, BUILD-39 (Coil's Kotlin pin lifted, iOS artifacts and Metro
  included), BUILD-44 (`Res` instead of `R`).
- MOD-01, MOD-20, MOD-22: module names `:androidApp` and `:shared`.
- MOD-03 … MOD-07, MOD-09, MOD-10, MOD-12 … MOD-20, MOD-22: the host is `:shared`, `:androidApp` is a thin entry point;
  `:lib-android` is now `:lib-ui`; `:shared` depends directly on every module that contributes to the graph.
- DI-01 … DI-06, DI-08 … DI-16: Metro instead of Hilt. One graph per platform, implementations contribute themselves,
  startup tasks instead of eager singletons, features registered in `:shared`.
- KERNEL-01 … KERNEL-04, KERNEL-07, KERNEL-08, KERNEL-12 … KERNEL-14, KERNEL-16, KERNEL-19, KERNEL-20: platform log writer and
  a debug flag from the app, lock-free state, one foreground watch and one clock per platform, `kotlin.time`.
- UI-01, UI-06, UI-10, UI-11, UI-18 … UI-20, UI-25, UI-27, UI-29, UI-30: contributed and assisted ViewModels, `UrlEncoder`,
  transitions set once by the host (a dragged back gesture stays linear), `SetFullBleed`, permissions per platform.
- DS-05 (`dark-only` added), DS-19 … DS-22 (Compose resources, system bars of both platforms).
- DATA-02, DATA-06, DATA-09, DATA-10, DATA-13, DATA-14, DATA-23, DATA-40, DATA-61, DATA-62: DI and type names only; the
  transport itself follows with `network`.
- TEST-01, TEST-03 … TEST-05, TEST-10, TEST-20, TEST-30, TEST-50: kotlin.test in `commonTest`, wrappers instead of JUnit
  rules, no punctuation in test names. AI-05: new path globs of `compose-ui.md` and `tests.md`.
- `specs/patterns/`: back handling, permissions, startup and clocks reworded for shared code. ADR-0003 and ADR-0011 amended.

- NET-01, NET-02, NET-04 … NET-07, NET-09, NET-12 (component `network`, now Ktor): the server address is a runtime value from one
  injected provider; one client factory attaches credentials to the current server's origin only; `ServerHeader`, `ApiObserver` and
  `ServerCache` replace the interceptor and authenticator sets. NET-08 is not in this version (no token refresh). ADR-0008 amended.
- AUTH-01 … AUTH-04, AUTH-06, AUTH-07, AUTH-12 … AUTH-15 (component `auth-session`): one long-lived token per server without
  refresh, stored in the Android Keystore or the iOS Keychain. AUTH-17 is new: the app brings its own sign-in; the email + password
  feature is gone. AUTH-05, AUTH-08 … AUTH-11 and AUTH-16 are not in this version; ADR-0009 is not applied.
- IMG-02 … IMG-06, IMG-09 (component `images`): one Coil loader from the dependency graph over a Ktor client; credentials go to the
  current server's origin only, on every hop; images are cached per server id. The pluggable `FilesAuthorizer` is gone.
- PAGE-04: reloading the same key keeps the rows; a failed reload is a notice (`reloadFailure`), and the server and the user are
  part of the key.
- PAGE-07, PAGE-08 (component `paging`): positions are page numbers or cursors (`Pager<K, P, T, F>`); `PagingConfig.firstPage` is gone;
  a rejected cursor restarts the list once.
- CONN-01 … CONN-05, CONN-07 (component `connectivity`, now depends on `network`): link state per platform, a VPN
  turned on or off is a link change, "linked" no longer means "has internet"; the probe follows the server selected at runtime and
  ignores redirects; a gap between two networks is not "offline"; one probe on return to the foreground; the banner is optional. The mitm scenario left the component.
- CI-02, and CI-16 (new) (component `ci-cd`): shared tests on the JVM, iOS compile on Linux, iOS simulator tests on macOS behind the
  repository variable `IOS_SIMULATOR_TESTS`. KMP-02 allows them to be off while only the Android app ships.

**Removed rules** (struck through, ids not reused): BUILD-32, BUILD-33, BUILD-34, BUILD-37, BUILD-40, BUILD-42 (KSP and
Hilt only).

**Installer and tests**
- `AppBuild` (`:lib-common`): each app passes "is this a debug build" into the graph.
- The Android app lives in `androidApp/`; new module `shared/`; new parameter `IOS_DEPLOYMENT_TARGET`.
- `render.py init` renames a stock `app/` folder to `androidApp/` and reports it. New automatic insert `shared_dependencies`;
  `scaffold-feature` adds all three modules to `:shared`, and a re-install keeps scaffolded features.
- `THEME_MODE` accepts `dark-only`; new derived placeholder `WINDOW_THEME_PARENT`.
- `components.yml` marks a component that is not ported (`not_ported: true`): `plan` and `install` refuse it, `manifest` hides it
  (`manifest --not-ported` lists it), `status` lists `can_be_added` and `cannot_be_installed_yet`.
- The install order is foundation, architecture, ai-layer: the skills name modules of `architecture`. `R set` prints the resolved
  values. The gates of the data components also run the tests of `:shared`.
- INSTALL.md, questionnaire, README and the doctor describe this edition: folder rename, package name, compile-only iOS.

## 0.2.0 — build-enforced module rules, feature conventions, lint and formatting, spec CI

Upgrade (INSTALL.md §7): automatic for every file the project has not modified; modified files get the usual
three-way merge. Old convention plugin ids keep working, so feature modules created before this version build
unchanged; switching them to the new role conventions is optional.

**New rules and decisions**
- BUILD-24 (new) — `checkModuleGraph` on every module, hooked into `check`; fails with the rule id on edges that
  break MOD-01, MOD-07, MOD-09, MOD-10, MOD-11 or MOD-19. MOD-01 and MOD-11 reference it. ADR-0012 records why it
  is a convention task and not dependency-guard or a third-party graph plugin.
- BUILD-25 (new) — Android Lint defaults in the conventions; `:app` checks dependencies and owns
  `app/lint-baseline.xml` (rendered empty; findings are fixed, never baselined).
- BUILD-26 (new) — ktlint through Spotless on `src/**/*.kt` and module `*.gradle.kts`, configured by a root
  `.editorconfig`; `spotlessCheck` is part of `check`.
- BUILD-03 / BUILD-04 / BUILD-09 — new role conventions `{{CONVENTION_PREFIX}}.feature.api`, `.feature.ui`,
  `.feature.domain`; convention ids may be `…android.<name>` or `…feature.<role>`; ids are never removed.
- MOD-09, MOD-22 — the contract module uses `feature.api`; the checklist names the role conventions.
- UI-19 — arguments are named only through `ARG_*` constants; type-safe `@Serializable` routes were evaluated and
  rejected (ADR-0011). No other navigation rule changed.
- CI-02 (Recommended) — the PR gate also runs `spotlessCheck checkModuleGraph :app:lintDebug`.
- `toolchain.md` — new rows: Spotless Gradle plugin, ktlint, compose-lints (catalog only); navigation row points
  at ADR-0011.

**What changes in an installed project**
- `foundation`: new `build-logic` sources (`AndroidFeature{Api,Ui,Domain}ConventionPlugin.kt`, `CodeQuality.kt`,
  `ModuleGraphRules.kt`, `CheckModuleGraphTask.kt`, `src/test/kotlin/ModuleGraphRulesTest.kt`), library /
  application conventions apply lint, Spotless and the module-graph check; `build-logic/convention/build.gradle.kts`
  (`compileOnly` Spotless plugin, `testImplementation` JUnit, three registrations); catalog (`spotless`, `ktlint`,
  `composeLints` versions, `spotless-gradlePlugin`, `compose-lints`, `spotless` plugin, three `-feature-*` markers);
  root `build.gradle.kts` (`spotless` `apply false`); new `.editorconfig`, `app/lint-baseline.xml`;
  `app/build.gradle.kts` reformatted (no behaviour change).
- `architecture`: feature template build files (and so every **newly scaffolded** feature) use the role
  conventions; `home` is rendered from it, so an unmodified `home*` build file is upgraded, a modified one keeps
  its plugin list (still valid). `BaseViewModel.onCleared` no longer calls the empty `super` (lint EmptySuperCall).
  Kotlin formatting of several kit previews and theme accessors.
- `auth-session`: `login*` build files use the role conventions; the token and profile stores use the KTX
  `edit(commit = true) { }` (same synchronous behaviour, lint-clean); formatting.
- `engineering-menu`: `engineering-ui*` build files use the role conventions.
- `hardware-input`: `:input` adds `implementation(libs.androidx.core.ktx)`; the settings store uses `edit { }`.
- `access-loss`, `network`, `paging`: formatting only (sources and tests).
- `ai-layer`: `CLAUDE.md` build commands (`spotlessApply`, `spotlessCheck checkModuleGraph :app:lintDebug`) and one
  non-negotiable; `.claude/workflow/general.md` and `templates/verification.md` verify step; `.claude/rules/gradle.md`;
  `tools/skills/skills_tool.py` (check-refs) understands `includeBuild(...)` projects such as
  `:build-logic:convention`. No `.claude/settings.json` change.
- `ci-cd`: `pr-build.yml` runs the quality gates and uploads lint reports on failure; runbook, PR template.
- Skill references: `build-system.md` (role conventions, BUILD-24..26, recipes), `modules.md`, `feature-trio.md`,
  `presentation.md` (UI-19), `ci-cd.md`; `application-architecture/SKILL.md` (MOD-01, MOD-11);
  `add-feature/SKILL.md`.
- No renamed or moved rendered paths. No new placeholders.

**Gates**
- `foundation`: `./gradlew :build-logic:convention:test`, `./gradlew :app:assembleDebug checkModuleGraph` (no
  `spotlessCheck` or lint yet: the stock sources, replaced by `architecture`, are neither formatted nor, with a
  non-stock `APP_PACKAGE`, consistent with the manifest).
- `architecture`: `./gradlew assembleDebug checkModuleGraph`, `./gradlew testDebugUnitTest`,
  `./gradlew spotlessCheck :app:lintDebug`.
- Upgrading a project that has its own code: run `./gradlew spotlessApply` once and commit it on its own; existing
  lint findings in the project's own code may be baselined once (`:app:updateLintBaseline`), with review.

**Spec repository**
- `.github/workflows/spec-ci.yml`: render self-check, English-only leak check, skills lint, and the `startup`
  install smoke on every PR and push to `main`; `backend-app` and `long-names` on manual dispatch.
- `tests/smoke/install-smoke.sh` (`startup` | `backend-app` | `everything` | `long-names`), `render.py manifest` (read-only), and
  the MAINTAINING.md dry-run section that describes them.
- Fix: `installer/gates/skills-lint.sh` "tab in frontmatter" used `\t` inside a grep regex, which GNU grep reads as
  a literal `t` (false failures on Linux for any indented frontmatter line starting with "t") and BSD grep never
  matched (no check at all on macOS). It now matches a real tab character.

## 0.1.0 — initial

- Core components: `foundation`, `ai-layer`, `architecture` (incl. design system and test kit), `docs`.
- Recommended components: `ci-cd`, `mitm-testing`, `network`, `auth-session`, `access-loss`, `connectivity`,
  `paging`, `images`, `media-store`, `hardware-input`, `engineering-menu`.
- `installer/render.py`: deterministic rendering (contents and paths), checksums with `.arch-spec-new` conflict
  files, deferred items with how-to lines, marker-block inserts, `snapshot` / `rebase` for three-way upgrades,
  `relocate` for renamed modules, recorded install order.
- Gates: `no-placeholders-left`, `skills-lint`, `test-summary`, `workflows-check`, and the maintainer-only
  `domain-leak`.
- Project skill tooling: `tools/skills/{lint,check-refs}.sh`, and `skills-maintenance` procedures (amend, capture,
  audit, hygiene, new-skill, upgrade, rename-module).
- Verified by three agent-driven dry runs (startup, backend app + add component, skill evolution + upgrade) and a
  full install of every component.
