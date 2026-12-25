# INSTALL — rolling the architecture into a new Android + iOS project

You are an AI coding agent working inside an Android Studio project. The result is a Kotlin Multiplatform app: `:androidApp` is a
thin Android entry point, everything else is shared and also compiles for iOS. The user has placed this spec at
`.arch-spec/spec/` in the project root and asked you to follow this file. Read it top to bottom before acting.

Throughout, `$SPEC` means `.arch-spec/spec`, and **`R`** is the renderer. Define it once per shell as a
**function**: a string variable breaks in zsh, which doesn't word-split.

```bash
R() { python3 .arch-spec/spec/installer/render.py --target . "$@"; }
```

Run every command from the project root. Multi-line shell snippets assume `bash`; in zsh, run them as
`bash -c '…'`, or define helpers as functions as above. Paths like `$SPEC/specs/…` and `$SPEC/installer/…` always point inside
the spec copy. Never edit files under `.arch-spec/spec/`.

---

## 1. Golden rules

1. **Ask, never guess. Accept "skip".** Every question in the questionnaire may be answered with *skip* or *don't
   know yet*. Use the safe placeholder, record the item as deferred, and continue. Never block an install on a
   missing answer, and never invent a real-looking value such as a URL, colour or package.
2. **The renderer writes files; you don't.** Payload files are laid down only through `render.py`. You still edit
   code by hand where a component doc says so, and you resolve conflicts. You never re-type payload content
   yourself.
3. **Gates before commits.** After each component, run its `gate` commands from `installer/components.yml` and show
   the command plus the tail of its output. A red gate stops the install. Fix the cause or report it; never skip a
   gate silently.
4. **One commit per component** on branch `arch-spec/install`, message `chore(arch-spec): <component> [spec vX.Y.Z]`,
   where `X.Y.Z` is the content of `$SPEC/VERSION`. Never push, never merge (the user merges), never commit secrets.
   Stage with `git add -A` after checking `git status`: the renames and removals of stock files belong into the commit.
5. **Nothing external.** Do not create GitHub Apps, secrets, rulesets or remote repos, and do not publish anything.
   List those steps for the user instead.
6. **The user's work wins.** A file that differs from what the spec last rendered is the user's. `render.py` writes
   the new version beside it as `<file>.arch-spec-new` (exit code 2). Show the diff, ask, merge, then delete the
   `.arch-spec-new` file.
7. **Core is rules, Recommended is advice.** Core components (`foundation`, `architecture`, `ai-layer`, `docs`) are
   installed as-is. Recommended components are offered with their *When to use / When not to* from
   `specs/recommended/<id>.md`, and installed only on an explicit yes.
8. **Some components do not exist for this edition yet:** `access-loss`, `engineering-menu`, `hardware-input`, `media-store`,
   `mitm-testing` (`R manifest --not-ported` prints the current list). Do not offer them. The renderer refuses to plan or install
   them; if the user asks for one, say that it is not available yet, and never copy its payload by hand.

## 2. Pick the mode

Check whether `.arch-spec/state.json` exists, and what the user asked for:

| Situation | Mode | Go to |
|---|---|---|
| no state file | **fresh** install | §3 |
| "install / add `<component>`" | **add** | §4 |
| "the design / backend / signing is ready", or a deferred item is named | **complete deferred** | §5 |
| "add a feature `<name>`" | **add feature** | §6 |
| a newer spec was copied into `.arch-spec/spec/` (`render.py status` shows *available* > *installed*) | **upgrade** | §7 |
| "status", "what is installed", "check the project" | **doctor** | §8 |

---

## 3. Fresh install

### Step 0 — preflight

The checks below change nothing. Run them and report them in one short table. The git steps and `R init` follow only after the
user's go-ahead.
- **Empty project.** Expected: Android Studio's *Empty Activity* (Compose, Kotlin DSL): `settings.gradle.kts` with the one line
  `include(":app")`, a module folder `app/`, a stock `MainActivity` and `ui/theme`.
  - `R init` renames `app/` to `androidApp/` and the include with it (MOD-20). Tell the user before: Android Studio should be closed
    or synced again afterwards, and a run configuration for `app` has to be picked again.
  - If more than the stock project exists, stop and ask. Installing over real code means only **add** mode, one
    component at a time.
- **Git.**
  - The working tree must be clean **except for the untracked `.arch-spec/`** you were given. If there is no repo
    yet, run `git init` with the user's OK.
  - The name and email for commits must be set (`git config user.name`, `user.email`); if not, ask the user to set them.
  - On go-ahead, commit a new project's stock files first, if there is no commit yet (`git add -A -- ':!.arch-spec'`, message
    `chore: empty Android Studio project`). Check that `local.properties` is ignored. Then create branch `arch-spec/install` and commit the spec copy first:
    `git add .arch-spec && git commit -m "chore(arch-spec): add spec vX.Y.Z"`. It stays committed, because later
    sessions, CI and upgrades need it.
- **Toolchain.**
  - Required: JDK 17 or newer (`java -version`). Newer is fine, because the Gradle daemon JVM is pinned separately
    by `gradle/gradle-daemon-jvm.properties`.
  - Required: `python3` (standard library only); the renderer and the gates run on it.
  - Required: network access. The first build downloads Gradle, a JDK 21 for its daemon, the libraries and the Kotlin/Native
    compiler (`~/.konan`, over 1 GB).
  - Required: an Android SDK with the `compileSdk` platform from `$SPEC/specs/toolchain.md`. Look for
    `$ANDROID_HOME/platforms/android-<N>*`, which may be named `android-<N>.0`. If it is missing, tell the user to
    install it from Android Studio → SDK Manager (or `sdkmanager "platforms;android-<N>"` when cmdline-tools
    exist), or offer the newest installed platform and record the deviation.
    Gradle finds the SDK through `local.properties` (Android Studio writes it) or `ANDROID_HOME`; without both every gate fails
    with "SDK location not found".
  - iOS: check `xcodebuild -version`. **Without full Xcode the install is compile-only for iOS**: every gate still runs, because the
    iOS compile needs no Xcode; `iosSimulatorArm64Test`, linking the framework and an iOS app do. Do not install Xcode or create
    `iosApp/`. Say in the report that iOS was compiled and not tested.
  - Optional: `actionlint` or `ruby` (ci-cd workflow check), `adb` + a device or an AVD (to start the app). Say which are missing.
- Run `R init` after the go-ahead. It derives the app name, application id, minSdk and project slug from the stock
  project, records the stock namespace, and prints the resolved values.

### Step 1 — questionnaire

Follow `$SPEC/installer/questionnaire.md`:
- Ask **at most three short rounds** and show defaults inline.
- Round B also gathers the *Questions* section of every selected component's doc, so nothing is asked later.
- Record the answers with `R set KEY=VALUE …`. A skipped item is `KEY=-`. A default the user accepts needs no entry: leave it out,
  so it keeps following the answer it is derived from.
- Show the resolved summary (`resolved` in the output of `R set`), including what will be deferred, and get a go-ahead.

### Step 2 — install components in order

```
foundation → architecture → ai-layer → <selected recommended, dependencies first> → docs
```

For each component `C`:
1. Read `$SPEC/installer/components/C.md`, the *install procedure*. The *why* is in `$SPEC/specs/…`; read it only
   when the procedure points there.
2. `R plan C` (dry run). Show the user anything unusual, such as replaced stock files or conflicts. The plan
   doesn't list marker lines for files that don't exist yet; those are applied when their owner is installed.
3. `R install C`. Exit code 2 means conflicts; resolve them as in rule 6. Never use `--fresh` in a normal install.
   It re-applies `replaces` and `removes` as if the component were new, and is only for repairing a broken
   install, on the user's request.
4. Do the manual steps from `C.md`, if any. A step that edits `.claude/settings.json` or other agent
   configuration is **never done by you**: show the user the exact entries and let them add them.
5. Run C's gates. If one is red, diagnose using the troubleshooting section and `$SPEC/specs/toolchain.md`. If it
   stays red, stop and report.
6. Commit. For `docs`, the last component, run Step 3 first. A fix that Step 3 makes necessary gets a commit of its own,
   `fix(<component>): …`.

### Step 3 — final checks and report

```
bash $SPEC/installer/gates/no-placeholders-left.sh .
bash tools/skills/lint.sh && bash tools/skills/check-refs.sh
./gradlew :androidApp:assembleDebug testAndroidHostTest :build-logic:convention:test
./gradlew spotlessCheck checkModuleGraph :androidApp:lintDebug
./gradlew compileKotlinIosArm64 compileKotlinIosSimulatorArm64 compileTestKotlinIosSimulatorArm64
bash $SPEC/installer/gates/test-summary.sh .       # test counts per module, from the JUnit XML results
R status
```

With a device or emulator at hand, also start the app once: `./gradlew :androidApp:installDebug`, then open it. The reference
feature `home` is the start screen. Without one, say that the app was not started.

Report to the user with:
- **Installed** components, with gate evidence: the command, its result, and test counts from `test-summary.sh`.
- **iOS**: compiled only, or also tested on a simulator. An app for iOS needs the Xcode project `iosApp/`, which this version does
  not create.
- **Deferred** items exactly as `R status` lists them: the item and its `how` line. Items of components that
  aren't installed are not listed; they are not deferred, they are absent.
- **Manual steps for you**: merging `arch-spec/install`, a Gradle sync in Android Studio, CI secrets, GitHub App, keystore, SDK
  packages, bundling a font.
- **Next steps**:
  - "read `CLAUDE.md`";
  - "add your first feature: ask me to *add feature <name>*";
  - "when the design or backend arrives: ask me to *complete deferred design* / *network*".

---

## 4. Add a component later

1. `R status` shows what is installed (`components`), what can be added (`can_be_added`) and what does not exist for this edition yet
   (`cannot_be_installed_yet`, golden rule 8). Read `$SPEC/specs/recommended/<id>.md` and tell the user when the component
   fits and when it doesn't.
2. Ask only this component's *Questions* (`$SPEC/installer/components/<id>.md`), all skippable. Record them with
   `R set`.
3. If a dependency is missing, offer to install it first. It goes through the same steps.
4. Work on a new branch `arch-spec/add-<id>` from the current branch. Run Step 2 for the component, then the Step 3
   checks, and report in the Step 3 format. The component adds its own skill reference files and index lines, so
   the skills describe the new capability automatically.

## 5. Complete deferred items

`R status` lists `deferred` with hints. For each item the user can now answer:

1. `R set KEY=VALUE`
2. `R rerender KEY [KEY …]`. This re-renders only the files that use those placeholders and that nobody has edited
   since. Edited files get `.arch-spec-new` siblings; resolve them as in rule 6.
3. Do any extra step named by the component doc, e.g. dropping font files into `lib-ui/src/commonMain/composeResources/font/` for
   `design.typography`, or adding the keystore for `ci.signing`.
4. Run the gates of the affected components, then commit
   `chore(arch-spec): complete <item>`.

Design arriving later (palette, typography, Figma) is the most common case. Follow `installer/components/architecture.md` §
"Completing the design".

## 6. Add a feature

Use the installed `add-feature` skill. It wraps `R scaffold-feature <name>`, then:
- wires any host seams;
- writes the feature's first real screen with the user;
- updates the skills through the `skills-maintenance` **capture** procedure.

## 7. Upgrade to a newer spec

The user replaces `.arch-spec/spec/` with the newer copy (delete the old folder first, so removed files don't
linger). Then follow the installed `skills-maintenance` skill, procedure **upgrade**
(`.claude/skills/skills-maintenance/references/upgrade.md`). It is the single upgrade procedure, for code files
as well as skills:
- `R snapshot` produces *theirs*;
- merge base / ours / theirs;
- `R rebase` finishes.

A module the project renamed is handled by `R relocate` (procedure **rename-module**).

## 8. Doctor (read-only)

Run `R status`, `tools/skills/lint.sh`, `tools/skills/check-refs.sh`, `./gradlew checkModuleGraph spotlessCheck` and, for the iOS
side, `./gradlew compileKotlinIosArm64 compileKotlinIosSimulatorArm64` (no Xcode needed). Then spot-check the Core rules in
`$SPEC/specs/00-constitution.md` against the code. Report:
- installed / deferred / modified-since-install. A modified file is not a fault: the project owns its files;
- what can still be added, and what cannot be installed yet;
- the shape: `settings.gradle.kts` includes `:androidApp` and `:shared`, no `:app` and no `app/` folder; every module that
  contributes to the dependency graph is a direct dependency of `:shared` (MOD-14);
- iOS: compiled only (no Xcode), or tested. A missing `iosApp/` is normal in this version;
- unresolved `.arch-spec-new` files;
- skill lint results;
- rule violations, each with its rule ID and file:line.

Change nothing.
