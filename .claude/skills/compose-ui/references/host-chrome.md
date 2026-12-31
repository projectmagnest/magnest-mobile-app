# Host chrome — app bar, banners, app menu, insets (component: architecture)

Chrome is drawn by the host (`AppNavHost` in `:shared`) outside the NavHost and driven by screens. Spec:
`.arch-spec/spec/specs/50-presentation.md` §6. Golden rule in `SKILL.md`: UI-24 (`Set…` effects apply only
while RESUMED). Types live in `:lib-ui`: `…ui.compose.statusbar` (app bar, menu, the RESUMED mechanism)
and `…ui.compose.uikit` (banner controller and host).

Contents: 1. Controllers and effects · 2. Banners · 3. Re-rooting · 4. Insets · 5. Adding a host-level control

---

## 1. Controllers and effects

| Chrome | Controller (CompositionLocal) | Screen-side effect |
|---|---|---|
| app bar | AppStatusBarController (LocalAppStatusBarController) | `SetAppStatusBar(AppStatusBarConfig(title, subtitle, onBack, actions))`, or `SetFullBleed()` for a screen that owns the whole window. An action with `isDestructive` shows its `label` alone in `errorText` |
| screen banner | AppSnackbarController (LocalAppSnackbarController) | `SetAppSnackbar(data, onClose, onDismiss, onRetry)` |
| app menu | AppMenuController (LocalAppMenuController) | `SetAppMenuOptions(listOf(AppMenuItem(title, onClick, icon)))` |

**UI-23** — Chrome outside the NavHost is controlled through controllers provided as CompositionLocals with
**no default** (fail fast); controller state has a private setter; screens use only the declarative `Set…`
effects, never a controller directly. *Why:* screens declare what they need and the host decides how to draw
it; a missing provider is a crash in development, not a silently missing bar in production.
<!-- origin: arch-spec UI-23 -->

```kotlin
// inside XScreen (stateful part)
SetAppStatusBar(AppStatusBarConfig(title = stringResource(Res.string.orders_title), onBack = onBack))
SetAppSnackbar(
    data = ux.notice?.toSnackbarData(),
    onClose = viewModel::onNoticeDismissed,
    onDismiss = viewModel::onNoticeDismissed,
    onRetry = viewModel::onRetry,
)
```

The banner slot is **owned by the raiser**: `hide(request)` clears only if the slot still holds that same
request, and a screen's request is withdrawn when its data changes or it leaves composition (UI-24). The app
bar is not hidden on dispose — the arriving screen overwrites it, so nothing flickers.

## 2. Banners

~~**UI-26** — Notices are layered by nesting TopSnackbarHost outside the NavHost, **outermost = highest
priority** (e.g. session notices > connectivity banner > screen banner). Host-level notice enums map to
TopSnackbarData in private `@Composable` extensions in the host. Screens never host their own
TopSnackbarHost. *Why:* a screen-local host draws under the app bar instead of over it, and priority by
nesting needs no arbitration code.~~
<!-- origin: arch-spec UI-26 -->

> **Project override** — UI-26 — 2026-12-25
> Rule: a message about the server, Tailscale or the session is a MagnestInlineBanner under the app bar, drawn by the host, and
> pushes the content down. TopSnackbarHost stays for short screen notices, layered as described above.
> Reason: the design's page messages carry buttons and must not cover the images.

A module that adds a host-level notice (for example a connectivity banner) contributes a HostExtension
(`@ContributesIntoSet`) whose `Wrap` places one more TopSnackbarHost around the content; `AppNavHost` nests every
extension outside the screen-banner host, lower `order` = outer = higher priority. Core code never names the
module, and a screen never hosts a banner (seam details: application-architecture, modules reference, MOD-03).

## 3. Re-rooting and host events

**UI-25** — When the host re-roots navigation (session ended → sign-in), chrome that outlives destinations is
reset: `AppNavHost` clears the menu options on every destination change, and whoever re-roots withdraws its own
notices. A host action that only makes sense in a live session is gated by a flag from the host shell ViewModel,
not by a screen's opt-in. *Why:* chrome survives re-rooting; options last written by a popped screen go stale.
<!-- origin: arch-spec UI-25 -->

**UI-28** — The host shell ViewModel emits host navigation events (go to sign-in) on
`MutableSharedFlow(replay = 0, extraBufferCapacity = 1)`, collected in `LaunchedEffect(navController)`.
*Why:* unlike a screen's exit flow, a host event must fire only while the host is collecting — a replayed
"go to sign-in" after recomposition would re-navigate wrongly.
<!-- origin: arch-spec UI-28 -->

## 4. Insets

**UI-27** — Both apps draw edge-to-edge; the host pads the NavHost from the navigation bar once
(`navigationBarsPadding()`; the home indicator on iOS) and consumes the status-bar inset while the app bar is
shown; the app bar keeps its content clear of navigation buttons at the side. Screens do not pad for system bars
again. A full-bleed screen (DS-19) declares `SetFullBleed()` instead of `SetAppStatusBar(…)`, gets the whole
window and pads its own content. Every destination declares one of the two. *Why:* insets applied at two levels
double the gap on some devices and vanish on others; a screen that declares nothing inherits the previous
screen's frame.
<!-- origin: arch-spec UI-27 -->

**PRJ-UI-01** — The main parts of the app (Home, Library, Collections, Settings) are the `MainPart` entries in `:shared` `MainParts.kt`. The host shows the bottom
bar on their first screens and on those listed as `inner`, such as a collection, where a tap on the same part leads to its first screen. The bar, not the NavHost, keeps clear of the system's bar there. Switching saves and restores each
part's state, with the library always below, and fades instead of sliding (`AppTransitions.partEnter`). A new part is one more entry; its
feature does not know about the bar. *Why:* it leads from one feature to another, which only the host may do (MOD-11), and "back" from any
part leads to the library (MOB-LIB-1).
<!-- origin: project -->

**PRJ-UI-06** — The bottom bar lies over the last `dimens.radiusPanel` of the content, which shows behind its rounded corners. The host provides
this overlap as `LocalBottomOverlap` (0 without the bar). Whatever scrolls on a main part adds it below its last entry, and whatever lies
at the bottom keeps above it; the image grid, `MagnestFloatingButton`, `MagnestEmptyMessage`, `MagnestBlockingMessageScreen` and the bottom
messages do it themselves. *Why:* it is a constant, so nothing depends on the height of the bar, and the system's inset stays in one place, the
bar.
<!-- origin: project -->

**PRJ-UI-07** — A tap in the bottom bar goes through `PartSwitch`, never straight to the `NavController`: the bar marks the part at once, and
the host navigates when the running transition is over. *Why:* a `NavHost` that is sent back to the screen it is just
leaving can stop half-way, and the content stays almost invisible.
<!-- origin: project -->

**PRJ-UI-03** — Messages about the server and the session are the cases of `HostMessage`; `HostMessages` decides which one is shown, at most one
at a time, and `HostBanner` draws it on the main parts only. A new message is a new case with a test in `HostMessagesTest`, never a banner in
a screen. *Why:* several causes hold at the same time, and only one place can put them in order.
<!-- origin: project -->

**PRJ-UI-05** — A screen over another one that needs the whole window from its first frame, such as the item view, is a route in
`FullWindowRoutes` (`AppNavHost`) and declares neither `SetAppStatusBar` nor `SetFullBleed`. It draws its own `AppStatusBar(isOverImage = true)`.
*Why:* `SetFullBleed` only counts once the transition is over, so the image would jump; and the bar of the screen below stays declared, so it
is there at once on the way back.
<!-- origin: project -->

## 5. Adding a host-level control

1. A controller class (`@Stable`, state with private setters) and a `staticCompositionLocalOf` that throws when
   missing, in `:lib-ui`.
2. A `Set…` effect built on the same RESUMED mechanism the existing effects use (`onResumed` in
   `ResumedEffects.kt`), withdrawing only its own request on dispose.
3. Provide the controller in `AppNavHost` and draw it there.
4. Unit tests for the controller's ownership rules (see AppSnackbarControllerTest).
5. Add a row to the table in section 1 (skills-maintenance, capture).
