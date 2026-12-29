# Images UI — remote images and avatars (component: images)

Composables in `:images` (package `io.projectmagnest.images.ui`); the loader and URL rules are in the
application-architecture skill's `images.md`. Spec: `.arch-spec/spec/specs/recommended/images.md` (IMG-08).

## Pieces

| API | Use |
|---|---|
| `MagnestRemoteImage(url, contentDescription, modifier, contentScale = Crop, retryKey = null, placeholder = …)` | any server image; `placeholder` shows while loading, on error and for a `null` url; an image that failed is loaded again when `retryKey` changes |
| `MagnestLocalImage(path, contentDescription, modifier, contentScale = Crop)` | a file on the phone, read no larger than it is shown; a neutral surface when the phone cannot show it |
| `MagnestImageGrid(tiles, paging, contactTimes, texts, onRetry, onLastVisibleIndex, onOpen, gridReturn, modifier, state)` | the one grid for browsing images (library, collection, Unsorted); `ServerImage.toTile(previewUrl)` makes a tile, `ImageGridTexts` are the feature's own words. `gridReturn = entry.rememberReturn()` brings the image seen last in the item view into view (`LastSeenImage`, UI-21). `selection = GridSelection(…)` adds the marks, the long press and dragging over a range; the state is `ImageSelecting`'s (PRJ-DATA-09). `note` puts a few words on an image (`TileNote`), such as the days it has left in the trash. `above = { columns -> listOf(GridPart(…)) }` puts parts above the images, as wide as the grid or in its columns; parts in columns must all have the same height. Every part is an item of its own, so hundreds of cards stay lazy |
| `MagnestFullImage(smallUrl, largeUrl, size, contentDescription, onClick, onClickLabel, modifier, file, isCurrent, onDetailWanted, onSwipedUp, retryKey, overlay)` | one image, whole and as large as the space allows, with zoom: the small preview at once, then the large one, then `file` in parts, which the caller loads after `onDetailWanted` (at once for a moving image); `overlay` gets the `FullImageState` and says what is missing. On `colors.imageBackdrop` with `colors.onImageBackdrop` |
| `MagnestAvatar(imageUrl, name, modifier, size = 48.dp)` | round avatar; initials on a `primaryContainer` circle as the placeholder |
| `Initials.of(name)` | the pure initials rule (first + last word, upper-cased, code-point safe) |

All of them fetch through Coil's singleton loader, which `:images` configures — a plain
`coil3.compose.AsyncImage(model = url)` in a feature gets the same credentials (current server only) and cache.

## Rules

**IMG-08** — Loading, failure and `null` URL look the same (the placeholder); avatars fall back to initials. *Why:* a
failed image is not actionable; a stable placeholder avoids layout jumps.
<!-- origin: arch-spec IMG-08 -->

- Feed URLs from the VM's state (resolved by `FileUrlResolver` in the domain); never build URLs in a composable.
- Moving images move only in `MagnestFullImage`; no moving decoder in the shared loader, or the whole grid moves.
- `Modifier.zoomable` takes every tap: give the click to it and its label to the semantics, never add `clickable`.
- Size images explicitly (`Modifier.size(…)` from tokens, or an aspect ratio) so the placeholder and the image occupy
  the same box.
- `contentDescription`: the person's name for an avatar; `null` for decorative images.
- Previews: use `imageUrl = null` — previews have no network; the placeholder is what they can show.

```kotlin
MagnestAvatar(imageUrl = uiState.avatarUrl, name = uiState.userName, size = MagnestTheme.dimens.touchTarget)
MagnestRemoteImage(url = item.photoUrl, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f))
```
