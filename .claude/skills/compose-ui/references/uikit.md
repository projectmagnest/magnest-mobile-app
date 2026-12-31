# UI kit — the base components and their rules (component: architecture)

Spec: `.arch-spec/spec/specs/55-design-system.md` §3–4. Golden rule in `SKILL.md`: DS-13 (use the kit
component for its role). Package `io.projectmagnest.libui.ui.compose.uikit` in `:lib-ui`; each
component has previews in its file.

Contents: 1. Inventory · 2. Button and button row · 3. Text field · 4. Banner data · 5. Sheets and dialogs ·
6. Icons, accessibility · 7. Adding a component

---

## 1. Inventory

| Component | Role |
|---|---|
| MagnestButton (+ MagnestButtonVariant, MagnestButtonSize, MagnestButtonContentLayout) | the one parametrized button |
| MagnestButtonRow | buttons side by side, equal height |
| MagnestTextField | the one stateless text input |
| TopSnackBar / TopSnackbarHost / TopSnackbarData / TopSnackbarStyle | the banner, its host (host-chrome reference) and its data |
| MagnestSegmentedControl | one of two or three short options, all visible |
| MagnestRadioRow | one choice of a list; the rows go into a `selectableGroup()`; `description` below its text, `note` such as "now" at the end |
| MagnestCheckRow | one of several choices to tick; `isBusy` while it is being saved; `description` below its text, `maxLines` when the text is a sentence |
| MagnestTag (+ MagnestTagData) | a state of the thing whose name it follows, such as "Hidden"; cannot be tapped; rows of a list take it as `tag` |
| MagnestChip (+ ChipAction, ChipRemoval) | a short name that may react to a tap, with a way to take it away |
| MagnestMenu | what can be done with one thing, anchored to it; an item that takes something away is `isDestructive`; what needs the server is not `isEnabled` without it, and `note` says why |
| `fileSize(bytes)`, `day(instant)` (`libui.ui.text`) | "412 KB" and "3 December 2026", the same everywhere |
| MagnestFloatingButton | the one main action of a screen, above its list; the list leaves room below its last entry; it moves up by itself while a message is shown at the bottom |
| MagnestSwitchRow | a setting that is on or off, with a note about what the current value means |
| MagnestBottomSheet | modal sheet shown while a state flag is set; it opens to its full height, also when its content grows meanwhile; the menu of one entry in a list is `AppMenuSheetContent` in it, opened by `MagnestIcons.More` |
| MagnestDialog | dialog driven by state; actions are kit buttons, with a `MagnestTextField` above them when it asks for one value |
| MagnestBlockingMessageScreen (+ BlockingAction) | full-screen dead end / permission / failure body with actions |
| MagnestEmptyMessage | a list without entries: title and one sentence; can be pulled down |
| MagnestLoader, MagnestLoadingFrame | progress indicator; full-body loading state |
| MagnestBottomMessage (+ MagnestBottomMessageHost, BottomMessageData) | what was just done, with one action such as "Undo"; at the bottom for 8 seconds, longer when the accessibility settings ask for it; placed by the host. A screen with a bar of its own at the bottom calls `KeepBottomMessagesAbove(height)` |
| MagnestInlineBanner (+ InlineBannerData, InlineBannerAction, InlineBannerStyle) | a message that is part of the page and pushes the content down; `icon = null` shows a loader; `asCard` between other content |
| MagnestBottomBar (+ BottomBarItem) | the main parts of the app; drawn by the host only; takes any number of parts, `BottomBarFit` says what shrinks when they do not fit |
| MagnestPullToRefresh | pull down to load what is new; its content must scroll, also an empty state |
| MagnestLogo | the mark, white and without a frame, beside the name; the mark says nothing to a screen reader, because the name does |
| MagnestIcons | project-local vector glyphs used by the kit |

## 2. Button and button row

**DS-14** — MagnestButton is one component with `variant` (Primary, Secondary, Negative, Outline, Quiet = text only),
`size`, optional `icon` + `contentLayout`, `loading` and `enabled`; colors come from tokens per variant. Its
height is a token **minimum** (`heightIn`), never fixed; **width is the caller's** (`Modifier.fillMaxWidth()`
or `Modifier.weight(1f)` in a row). Labels are word-safe: a multi-word label wraps between words onto a second
line within the minimum height and shrinks in small steps down to a floor size rather than splitting a word; a
one-word label is single-line and ellipsizes past the floor. `loading` swaps the label for a loader and
disables input. *Why:* translations and small screens produce long labels; a button that grows or splits a
word is the most visible layout bug on small devices.
<!-- origin: arch-spec DS-14 -->

> **Project override** — DS-14 — 2026-12-27
> Rule: there is one more `variant`, QuietNegative: text only in `errorText`, for a destructive action that is not the main one of its screen.
> Reason: the details of an image end with a quiet red "Move to trash" in the mockup (MOB-LIB-12).

**DS-15** — Buttons side by side go in MagnestButtonRow (intrinsic-min height; each child
`Modifier.weight(1f).fillMaxHeight()`); every row of buttons uses it. *Why:* when one label wraps, its
neighbours stay the same height.
<!-- origin: arch-spec DS-15 -->

```kotlin
MagnestButtonRow {
    MagnestButton(stringResource(Res.string.orders_cancel), onClick = onCancel,
        variant = MagnestButtonVariant.Outline, modifier = Modifier.weight(1f).fillMaxHeight())
    MagnestButton(stringResource(Res.string.orders_confirm), onClick = onConfirm,
        loading = ux.isSubmitting, modifier = Modifier.weight(1f).fillMaxHeight())
}
```

## 3. Text field

**DS-16** — MagnestTextField is stateless: the caller owns `value`, `isError`, `enabled`; `errorText`
shows only when `isError`; a trailing icon has a content description and is clickable only when
`onTrailingIconClick` is given. *Why:* state held inside an input fights the ViewModel's single source of
truth (UI-04).
<!-- origin: arch-spec DS-16 -->

> **Project override** — DS-16 — 2026-12-26
> Rule: MagnestTextField shows what was typed at once and keeps it until the owner's `value` catches up (`TypedText`). The owner still has the
> last word: a value that is no echo of the typing replaces the text, and after a second of quiet `value` counts.
> Reason: a value that returns a moment late overwrote letters of fast typing (found on the emulator, MOB-LIB-6).

## 4. Banner data

**DS-17** — TopSnackbarData is the single source of truth for a banner, and its UX rules live on the data
class, pinned by TopSnackbarDataTest: a banner with a close (X) never auto-dismisses; when X is the only
action, a tap anywhere on the banner closes it; with a retry action only X closes; `durationMillis = null`
means no timeout. A screen raises at most one banner, only through `SetAppSnackbar` (host-chrome reference).
*Why:* a rule a call site can forget gets forgotten; on the model it applies to every banner, including ones
written later.
<!-- origin: arch-spec DS-17 -->

```kotlin
@Composable
private fun OrdersNotice.toSnackbarData() = when (this) {
    OrdersNotice.RefreshFailed -> TopSnackbarData(
        title = stringResource(Res.string.orders_refresh_failed),
        style = TopSnackbarStyle.Error, showRetry = true, showClose = true,
    )
}
```

## 5. Sheets and dialogs

**DS-18** — Sheets and dialogs are state-driven: shown while a State flag or sealed value is set, dismissed by
an intent that clears it; they never own business state. *Why:* a dialog living only in composition state is
lost on rotation and invisible to tests.
<!-- origin: arch-spec DS-18 -->

## 6. Icons and accessibility

**DS-22** — Icons and illustrations are vector drawables converted from SVG (paths only; filters and shadows
dropped) in `<module>/src/commonMain/composeResources/drawable/`, loaded with `painterResource(Res.drawable.…)` /
`vectorResource(Res.drawable.…)`; raster-only art goes there as-is. Kit glyphs are project-local
(MagnestIcons); the Material icons artifact is not a dependency. A bundled font ships its licence file.
The launcher icon stays in `:androidApp`.
The path of the logo exists twice, both unchanged from the design: `magnest_mark.xml` for `MagnestLogo`, and the string `logo_mark` in
`:androidApp`, which the launcher icon, Android's splash and the notification icon share. A changed logo replaces both. *Why:* vectors scale to any density at a fraction of the size, and one
copy serves both platforms; the extended icon set is large and rarely matches the design.
<!-- origin: arch-spec DS-22 -->

**DS-23** — Interactive icons have a `contentDescription`, decorative ones pass `null`; touch targets meet the
platform minimum (`touchTarget` dimen); color is never the only carrier of meaning (status also has an icon or
text). *Why:* cheap at design-system level, expensive to retrofit per screen.
<!-- origin: arch-spec DS-23 -->

## 7. Adding a component

A component moves into the kit only when a second feature needs it; until then it lives in the feature's
`components` package. A kit component takes data and lambdas (no ViewModel), reads only tokens, has previews
per state at the reference width, a unit test for any decision it makes (put the decision on its data class,
UI-31), and a row in the inventory above — added in the same change (skills-maintenance, capture).
