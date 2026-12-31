# Tokens — colors, typography, dimens, theme mode (component: architecture)

Spec: `.arch-spec/spec/specs/55-design-system.md` §1–2 and §5. Golden rules in `SKILL.md`: DS-03 (read through
the theme accessor), DS-06 (no hardcoded values), DS-11 (previews). Files, all in
`lib-ui/src/commonMain/kotlin/io/projectmagnest/libui/ui/theme/`:

| File | Holds |
|---|---|
| `Color.kt` | private Palette (raw values) · MagnestColors (semantic roles) · light / dark builders · `toMaterialColorScheme()` |
| `Type.kt` | `magnestFontFamilies()` · MagnestTypography (named styles) · `toMaterialTypography()` |
| `Dimens.kt` | MagnestDimens (spacing scale, semantic aliases, radius scale, component metrics) |
| `Theme.kt` | the MagnestTheme composable + the same-named accessor object · MagnestThemeMode |

Contents: 1. Architecture · 2. Colors · 3. Typography · 4. Dimens · 5. Theme mode · 6. Adding a token ·
7. When the design arrives

---

## 1. Architecture

**DS-01** — The theme is three immutable holders in `:lib-ui` — MagnestColors,
MagnestTypography, MagnestDimens — each `@Immutable`. *Why:* every UI module depends on
`:lib-ui`, so every feature gets the theme with no wiring; immutable holders let Compose skip
recomposition.
<!-- origin: arch-spec DS-01 -->

**DS-02** — Each holder is provided through a `staticCompositionLocalOf` with **no default** — the factory
throws "Wrap content in MagnestTheme". *Why:* a default silently renders a second, wrong palette
(typically in a preview or a forgotten root); throwing makes the mistake impossible to miss.
<!-- origin: arch-spec DS-02 -->

**DS-04** — The theme composable also provides a real MaterialTheme built from the same tokens, so stock
Material 3 components follow the palette. Roles with no Material slot are read from the accessor directly.
*Why:* stock components used anywhere pick up the same palette instead of Material's defaults.
<!-- origin: arch-spec DS-04 -->

## 2. Colors

**DS-07** — Colors are semantic, named by role, never by hue. The private Palette holds raw values;
MagnestColors exposes roles: Material slots (`primary`, `onPrimary`, `primaryContainer`, `background`,
`surface`, `onSurface`, `surfaceVariant`, `outline`, `error` …) plus roles Material lacks — `success`,
`warning`, `info`, `neutral` with `on*` and soft `*Container` variants, `textSecondary`, `textSecondaryStrong` (icons
that stand alone), `textTertiary`,
`outlineStrong`, input roles (`inputFill`, `inputBorder`, `inputBorderFocus`, `errorBorder`, `errorText`),
`scrim`, `brandMark` (the mark of the logo, not its name). The few colors Android draws itself repeat tokens under the
same names in `colors.xml` of `:androidApp`. *Why:* a role survives a rebrand; a hue name in a call site does not.
<!-- origin: arch-spec DS-07 -->

**DS-08** — Two roles with the same value today are still two tokens; imperceptibly different design values
map to the nearest existing role instead of a new token. *Why:* names say what is meant, so either can move
independently; near-duplicates are palette noise.
<!-- origin: arch-spec DS-08 -->

```kotlin
Text(title, color = MagnestTheme.colors.onSurface)
Box(Modifier.background(MagnestTheme.colors.warningContainer))
```

## 3. Typography

~~**DS-09** — One font family (returned by the composable `magnestFontFamily()`: the system font until the design supplies one).
The scale mirrors the design's named text styles (`displayLarge` … `labelSmall`); a new style maps to a design
style rather than inventing a size; text styles carry no color. *Why:* matching names keep design and code
reviewable side by side; color in a style fights the ambient content color.~~
<!-- origin: arch-spec DS-09 -->

> **Project override** — DS-09 — 2026-12-25
> Rule: three bundled families from `magnestFontFamilies()`: Space Grotesk for headings (`display*`, `headline*`, `titleLarge`),
> Inter for everything else, JetBrains Mono for addresses (`mono`). The mapping from the design's style names to the slots is in
> the KDoc of MagnestTypography.
> Reason: the product's design uses three families.

`labelNavigation` is the name in the bottom bar.

## 4. Dimens

**DS-10** — MagnestDimens holds a spacing scale (`spaceTiny` … `spaceXLarge`), semantic aliases
(`screenEdge`, `itemSpacing`, `contentSpacing`), one radius scale (`radiusSmall` … `radiusXLarge`) and component
metrics (`borderWidth`, `buttonHeight`, `inputHeight`, `appBarHeight`, `iconSize`, `touchTarget`, `thumbnail`). Shapes are
built from radius tokens (`RoundedCornerShape(dimens.radiusMedium)`). *Why:* one scale per concept; semantic
aliases let a screen say "gutter" instead of a number.
<!-- origin: arch-spec DS-10 -->

Added since: `radiusPanel` (top corners of the bottom bar), `iconSizeMedium`, `bottomBarTop`, `bottomBarMaxWidth`.

## 5. Theme mode

**DS-05** — Theme mode is the install answer `THEME_MODE`, recorded in MagnestThemeMode. Default
`light-only`; `dark-only` is the same for an app designed dark: one set of colors, the system setting is never
read. `light-dark` has both sets under the **same token names** and follows the system. No dynamic (wallpaper)
color without its own recorded decision. *Why:* a second theme doubles every visual review; making it a
parameter keeps the choice explicit (ADR-0007 in the spec).
<!-- origin: arch-spec DS-05 -->

## 6. Adding a token

**DS-26** — To add a token: add the raw value to Palette (or the scale), expose it as a semantic field on the
holder (both light and dark builders when `light-dark`), wire it into the Material mapping if a slot exists,
and update this reference in the same change. *Why:* a token missing from the skill is a token the next agent
re-invents under another name.
<!-- origin: arch-spec DS-26 -->

## 7. When the design arrives

**DS-24** — Missing design inputs are first-class: without a palette the install renders neutral placeholder
colors (`COLOR_PRIMARY`, `COLOR_ERROR`, `COLOR_SUCCESS`, `COLOR_WARNING`), the system font, the default
reference device and `light-only`, and records each as deferred in `.arch-spec/state.json`. The app builds
and runs with them. *Why:* architecture work does not wait for a design file; placeholders that compile let
screens be built against stable token names.
<!-- origin: arch-spec DS-24 -->

**DS-25** — Completing a design input changes only token **values** — never names or call sites; new roles
the design introduces become tokens, never literals. *Why:* the payoff of semantic tokens — a rebrand is a
one-file change.
<!-- origin: arch-spec DS-25 -->

Procedure (also in `.arch-spec/spec/INSTALL.md`, "Complete deferred items"):

1. Palette: `python3 .arch-spec/spec/installer/render.py set --target . COLOR_PRIMARY=#RRGGBB …`, then
   `python3 .arch-spec/spec/installer/render.py rerender --target . COLOR_PRIMARY COLOR_ERROR COLOR_SUCCESS COLOR_WARNING`.
   An edited `Color.kt` is not overwritten — the new rendering lands next to it as `Color.kt.arch-spec-new`;
   merge the four brand values by hand. Map any further design colors to roles (DS-07, DS-08).
2. Font: drop the static font faces and their licence into `<lib-ui>/src/commonMain/composeResources/font/`, then
   return them from the font function in `Type.kt` as its KDoc describes; set `FONT_FAMILY`.
3. Reference device: set `REFERENCE_DEVICE_DP=<w>x<h>` and rerender it — the preview annotations follow.
4. Theme mode: set `THEME_MODE` and rerender; with `light-dark` fill the dark builder in `Color.kt`.
5. Compare previews of the reference screens before and after; run `./gradlew assembleDebug testAndroidHostTest`.
