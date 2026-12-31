# Changelog — compose-ui

History of this skill's rules, newest first. Not linked from SKILL.md on purpose: it is read on demand.
Format: `## <YYYY-MM-DD> — <procedure>` (amend, capture, hygiene, new skill, upgrade …), then one bullet per
rule: `- <ID>: <what changed> (<why>)`.

The skill was installed from the architecture spec; the installed spec version is recorded in
`.arch-spec/state.json`.

## 2026-12-31 — amend, capture
- uikit: `MagnestLogo` shows the real mark; DS-22: where the two copies of its path are; DS-07: token `brandMark`, colors of `:androidApp`
- PRJ-UI-01: Home is a main part; PRJ-UI-06: content behind the corners of the bottom bar; PRJ-UI-07: quick taps in the bar (MOB-LIB-1)
- uikit: new `MagnestBottomBar`, icon `Home`; tokens `textSecondaryStrong`, `labelNavigation`, `radiusPanel`, `iconSizeMedium`, `bottomBarTop`, `bottomBarMaxWidth`

## 2026-12-29 — amend
- images-ui: `MagnestImageGrid(above)` with `GridPart` replaces `header` (cards of sections, MOB-LIB-14)
- uikit: `MagnestBottomSheet` grows while it opens; `MagnestCheckRow(description, maxLines)` (CORE-HID-6)
- uikit: `MagnestTag`, `tag` of `MagnestRadioRow` and `MagnestCheckRow`, icons `Eye`, `EyeOff`; token `iconSizeTiny` (MOB-LIB-15)
- uikit: `MagnestRadioRow(note)`, `MagnestChip(action)`, icons `Section`, `ChevronDown` (CORE-SEC-5, 9)

## 2026-12-27 — amend
- DS-14: project override, variant `QuietNegative` (the quiet red "Move to trash" in the details, MOB-LIB-12)

## 2026-12-26 — amend, capture
- uikit: icon `Compress` (MOB-LIB-11)
- images-ui: `MagnestImageGrid(note)` with `TileNote`; host-chrome: `StatusBarAction.isDestructive` (MOB-LIB-12)
- images-ui: `MagnestImageGrid(selection)`; uikit: `AppStatusBarConfig.close`, `MagnestFloatingButton` keeps clear of messages, icons `Check`, `CheckSquare`, `FolderMinus` (MOB-LIB-4)
- uikit: `KeepBottomMessagesAbove`; `MagnestFullImage(onSwipedUp)` (MOB-LIB-8, 12)
- DS-16: project override, `TypedText` keeps up with fast typing (MOB-LIB-6)
- uikit: `MagnestCheckRow`, `MagnestChip`, `MagnestMenu(note)` and disabled items; icons `Edit`, `Trash` (MOB-LIB-6, 9)
- uikit: `MagnestTextField(supportingText)`, and room above and below several lines (MOB-LIB-9)
- uikit: `MagnestBottomMessage`; colour roles `inverseSurface`, `onInverseSurface`, `inversePrimary` (MOB-LIB-12)
- uikit: icons `Share`, `Download`; `MagnestRadioRow(description)` (MOB-LIB-10)
- uikit: `fileSize` (moved from saving) and `day` are shared texts (MOB-LIB-8)
- images-ui: `MagnestFullImage` zooms, reads large files in parts and plays moving images (MOB-LIB-7)
- PRJ-UI-05: screens that have the whole window from their first frame; `AppStatusBar(isOverImage)` (MOB-LIB-7)
- images-ui: `MagnestFullImage`; `MagnestImageGrid` opens images and returns to the one seen last; tokens `imageBackdrop`, `onImageBackdrop` (MOB-LIB-7)
- uikit: `MagnestEmptyMessage`, icon `Folder`; PRJ-UI-01: Collections is a main part, and the bar stays on `inner` screens (MOB-LIB-1, 5)
- images-ui: `MagnestImageGrid` has a header that scrolls with the images; the back button of the app bar has a label (MOB-LIB-6)
- images-ui: `MagnestImageGrid`, moved here from the library so that collections use the same grid (MOB-LIB-2, 6)
- uikit: `MagnestMenu`, token `thumbnailInRow` (MOB-IMG-7)
- images-ui: `MagnestLocalImagePart` shows the part of a file that will be saved (MOB-IMG-5, 6)
- uikit: `MagnestFloatingButton`, token `floatingButton` (MOB-LIB-3)
- uikit: `MagnestSwitchRow`; host chrome: `StatusBarAction.label` makes a mark with a number (MOB-IMG-11, 12)
- dimens: token `stateIcon`, the round picture of an empty screen (MOB-IMG-12)

## 2026-12-25 — amend, capture
- uikit: `MagnestSegmentedControl`, `MagnestRadioRow`; icon `ArrowUp`; token `listInSheet` (MOB-IMG-2, 3)
- images-ui: `MagnestLocalImage` for files on the phone; token `thumbnail` (MOB-IMG-1)
- uikit: the menu of a list entry, a dialog with one field; icons `Plus`, `More`
- uikit: an inline banner without an icon shows a loader; icon `Shield`
- PRJ-UI-03: one place decides which host message is shown (MOB-CONN-8, 9); icon `Lock`; `retryKey` of remote images
- PRJ-UI-01: the bottom bar with the main parts (MOB-LIB-1)
- PRJ-UI-02: new rows above the first one stay visible (found on the emulator)
- uikit inventory: MagnestBottomBar, MagnestPullToRefresh; paging UI for staggered grids; token `radiusImage`
- the reference screen is `LibraryScreen` (`home` was a placeholder and is removed)
- DS-09: override, three bundled font families (the design arrived)
- UI-26: override, page messages are inline banners that push the content down (the design's mockups)
- uikit inventory: MagnestInlineBanner, MagnestLogo, the Quiet button variant and the Small button size
- tokens: the dark set holds the values of the product's design tokens
