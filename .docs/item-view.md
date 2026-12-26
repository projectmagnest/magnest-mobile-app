# The item view

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| The whole image | As large as the screen allows, on black, never cropped |
| Swiping | Goes through the grid the user came from: the library, a collection or Unsorted. The top bar says where, such as "12 of 48 · Mountains" |
| Nothing covers the image | A tap hides the bars and the phone's status bar, another tap brings them back |
| Back leads to the right place | The grid shows the image that was seen last |

"Open" in the [upload queue](saving-images.md) shows only that image; back leads to the queue.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Images known ahead in both directions | 3 | `ItemViewModel` |

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | Swiping past what the grid had loaded | It goes on to the end of the grid | `ItemViewModelTest` |
| 2 | New images arrive meanwhile | The image on screen stays; its number changes | `ItemViewModelTest` |
| 3 | The image is deleted on the web while it is open | "This image is no longer in your library" as soon as the app asks again. It leaves the swipe when the user moves on, and every grid at once | `ItemViewModelTest` |
| 4 | A neighbour was deleted | It is skipped | `ItemViewModelTest` |
| 5 | No connection, the image was seen before | The image | by hand |
| 6 | No connection, only its small preview is on the phone | The small preview, and a note that says so | `FullImageStateTest` |
| 7 | No connection, nothing is on the phone | "The image could not be loaded" with "Try again" | `FullImageStateTest` |
| 8 | The server is back | The image appears without a tap | `ItemViewModelTest` |
| 9 | Rotation, or Android closed the app | The same image; swiping goes on in both directions | `ItemViewModelTest` |
| 10 | The phone lacks the permission | The message says so; the user stays signed in | `ItemViewModelTest` |

Deliberately invisible — do not file as bugs: zooming, moving images, the details, sharing and saving to the phone do not exist yet.

## Part 3 — for developers

1. The grid puts its list into `OpenedGridHolder` and navigates with the image's id. `ItemViewModel` takes the list and never loads it again.
2. For the image on screen, its neighbours and both ends of the list it asks `ImageDetailsSource`: number, neighbours, whether it still exists.
3. Every swipe writes the image's id for the grid below (`LastSeenImage`), because the system's back gesture does not ask the screen.

| Area | Test class |
|---|---|
| Swiping and screen states | `ItemViewModelTest` |
| Request and refusals | `ApiImageDetailsTest` |
| What the grid hands over | `OpenedGridHolderTest` |
