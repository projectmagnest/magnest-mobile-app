# Magnest for Android

Magnest is a self-hosted system for collecting, organizing and sharing media: your images live on a server that you run yourself. This is its
Android app. It saves images from other apps' share menu to your server, and lets you look through, sort and edit your library on the phone.

The app needs a running [Magnest server](https://github.com/projectmagnest/magnest-core), version **0.1.0-alpha.3 or newer**. Sections and
hidden collections need 0.1.0-alpha.4.

## Status

Early and unfinished. The app is not on Google Play, and anything may still change. Builds are under [Releases](../../releases).

**Works today**

- Connecting to your server by its address, and signing in on the server's own page
- Saving images from the share menu or the photo picker, with cropping of screenshots and an upload queue that waits for the server
- The library, with the newest 300 images also there without a connection
- Collections, with sections and hidden collections
- One image full screen: zoom, details, editing its texts, compressing, sharing, saving to the phone
- Acting on several images at once, and the trash

**Not there yet**

- Home, which only shows a notice
- Tags and search
- An iOS app. The shared code compiles for iOS, but there is no app around it

How each part behaves is described in [`.docs/`](.docs/README.md).

## Build and run

You need:

- JDK 17 or newer to start Gradle, which downloads the JDK 21 it builds with
- The Android SDK with platform 37. Gradle finds it through `ANDROID_HOME`, or through `local.properties`, which Android Studio writes when it
  opens the project
- A phone or emulator with Android 10 or newer

No signing key is needed.

```bash
./gradlew assembleDebug         # build androidApp/build/outputs/apk/debug/androidApp-debug.apk
./gradlew installDebug          # build it and install it on the connected phone or emulator
./gradlew testAndroidHostTest   # the shared unit tests, without a device
```

Before a pull request, also run what CI checks:

```bash
./gradlew spotlessApply         # format the code
./gradlew spotlessCheck checkModuleGraph :androidApp:lintDebug
./gradlew compileTestKotlinIosSimulatorArm64   # the shared code compiles for iOS, no Xcode needed
```

Release builds without a key are signed with the debug key. To use your own, copy `keystore.properties.template` to `keystore.properties`.
The pipelines are described in [`ci_runbook.md`](ci_runbook.md).

## How it is built

Kotlin Multiplatform and Compose Multiplatform, with Metro for dependency injection. `:androidApp` is a thin entry point, and `:shared` puts
the features together. Each feature has up to three modules: `x-ui-api` (its routes), `x-ui` (its screens) and `x` (its logic). Features never
depend on each other.

[`CLAUDE.md`](CLAUDE.md) lists all modules, and the [architecture](.claude/skills/application-architecture/SKILL.md) and
[UI](.claude/skills/compose-ui/SKILL.md) rules explain the conventions. They are written for people and for coding agents, which help build
this app. The architecture comes from a template, kept in `.arch-spec/`.

## Security

Please report security problems privately, with "Report a vulnerability" in this repository's Security tab, not in a public issue.

## License

The code is under the [MIT License](LICENSE).

The Magnest name, logo (including the app icon) and release artwork are not covered by it. The fonts have their own license, the SIL Open Font
License: [Inter](lib-ui/src/commonMain/composeResources/files/inter_OFL.txt),
[Space Grotesk](lib-ui/src/commonMain/composeResources/files/space_grotesk_OFL.txt) and
[JetBrains Mono](lib-ui/src/commonMain/composeResources/files/jetbrains_mono_OFL.txt). The template in `.arch-spec/spec` has its own
[MIT License](.arch-spec/spec/LICENSE).
