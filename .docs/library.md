# The library

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| Newest first | The same images as in the web app |
| Without hidden ones | Images that are only in [hidden collections](collections.md) are not here, also not without a connection |
| Images keep their proportions | Two columns on a phone; each image goes into the shorter one. Only extremely tall or wide images are cropped, to 1:2 and 2:1 |
| The app is not empty without a server | The newest 300 images and their previews stay on the phone |
| Only the user's own | Signing out, or another user, removes what is kept. It is never part of a backup |

"+" opens the phone's own photo picker. For what the user chose, the same sheet opens as for shared images, see
[saving images](saving-images.md). The app never asks for access to all photos.

The "…" menu has "Select images" and "Trash", see [the trash](trash.md).

The bar at the bottom has Home, Library, [Collections](collections.md) and Settings. The selected one is a pill with its name, the others are
round buttons. Each keeps its place while the user is in another one. The app opens in the Library; "Back" leads there, and from there out of
the app. Home only says that it is under construction.

On a phone the app stays upright. On screens from 600 dp, such as tablets, Android lets it turn.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Images loaded at once while scrolling | 50 | `ContentBindings` |
| Next images are asked for | 20 before the end | `ContentBindings` |
| Rows loaded again after Android closed the app | up to 1000 | `LiveList` |
| Images kept on the phone | 300 | `LibraryKeeper` |
| Room for previews | 250 MB, the least recently used are removed first | `ImageLoaderBindings` |

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | First start after signing in | A loader, then the images | `LibraryViewModelTest` |
| 2 | Later start | The kept images at once, then what is new | `LibraryViewModelTest` |
| 3 | Start without a connection | The kept images with their previews, and "Your library could not be refreshed" | `LibraryViewModelTest` |
| 4 | Nothing kept, no connection | "Your library could not be loaded" with "Try again" | `LibraryViewModelTest` |
| 5 | Empty library | "Nothing here yet" and how to add images; it can be pulled down | `LibraryViewModelTest` |
| 6 | Pulling down at the top | New images appear at the top | `LibraryViewModelTest` |
| 7 | More images cannot be loaded | The images stay, with "Try again" below them | `LibraryViewModelTest` |
| 8 | An image was deleted on the server | It is gone after the next refresh, also from the phone | `LibraryKeeperTest` |
| 9 | Animated image | A still preview with its format, such as "GIF" | `ApiImageListsTest` |
| 10 | "Sign out" | List and previews are removed from the phone | `LibraryKeeperTest` |
| 11 | The session ends by itself | List and previews stay | `LibraryKeeperTest` |
| 12 | The server is reached again | The list is loaded again as far as the user has scrolled, replaced in one go, and missing previews appear. Beyond 1000 images the reload waits until the user scrolls up | `LibraryViewModelTest` |
| 13 | Android closed the app far down in the grid | The grid is loaded up to that place, then shown there | `LibraryViewModelTest`, `LiveListTest` |
| 14 | "+" | The photo picker, then the sheet. "Cancel" in either leads back to the library | by hand |
| 36 | Quick taps between the parts | The last one counts, and its content is fully visible | `PartSwitchTest`, by hand |
| 37 | Narrow screen or large text | The sides of the bar shrink, then the pill, then the name ends with "…". Nothing leaves the screen | `BottomBarFitTest`, by hand |
| 38 | Android's animations are off | The parts change at once | by hand |
| 34 | A collection was hidden or shown again | The images leave or come back, and the user keeps their place, also beyond 1000 images. If the server does not answer then, the old list goes | `LiveListTest`, `LibraryViewModelTest`, by hand |
| 35 | The connection is lost, or the app is closed, right after hiding | The library is empty and says why: some of the kept images may be hidden by now. They appear as soon as the server has answered | `LibraryDoubtTest`, `LibraryKeeperTest`, `LibraryViewModelTest` |

A tap on an image opens the [item view](item-view.md).

### Selecting several images

The same in the library, in Unsorted and in a collection.

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 15 | Long press on an image, or "Select images" in the "…" menu | The bar shows how many are selected; taps add and remove images; "+" is hidden | `ImageSelectingTest`, by hand |
| 16 | Dragging on after the long press | Everything between is selected; near the upper or lower edge the grid scrolls along | `MagnestImageGridTest`, by hand |
| 17 | X, back, or another screen | The selection ends. What was already started goes on | `ImageSelectingTest` |
| 18 | Rotation, more images are loaded, Android closed the app | The selection stays; after Android closed the app at most 500 images of it | `ImageSelectingTest`, `LibraryViewModelTest` |
| 19 | "Add to collections" | A list to tick and a new collection; saved together with "Add to N collections". Nothing is taken out of other collections | `ImageSelectingTest`, `DefaultEditActionsTest` |
| 20 | "Remove from this collection", only inside one | At once, with "Undo", which brings them back to their old places | `DefaultEditActionsTest` |
| 21 | "Move to trash" | At once, with "Undo" and how many of them were in collections | `DefaultEditActionsTest` |
| 22 | More than 500 images | Groups of 500 with progress. If one fails, what is done stays done, "Undo" is about that part, and the rest stays selected | `DefaultEditActionsTest` |
| 23 | A selected image was deleted elsewhere | It is no longer selected, or is skipped and counted | `ImageSelectingTest`, `DefaultCollectionEditorTest` |
| 24 | No connection | Selecting works, the actions are grey: "Changes need your server." | `ImageSelectingTest` |
| 25 | The answer is lost | The app says so, looks when the server answers, and then says how it went. It never does it later by itself | `DefaultEditActionsTest`, by hand |
| 26 | "Compress" in the "…" menu | A question with the number of originals, the size, the quality, about how much space it frees, and what is skipped | `ImageSelectingTest`, by hand |
| 27 | After confirming | The server compresses in the background and the user can go on. The library's bar shows "Compressing: 12 of 40 images", brought up to date every 3 seconds while the app is in front | `CompressionRunsTest` |
| 28 | It is done | One summary, such as "18 compressed, 6 skipped, 74 MB freed.", also for more than 500 images | `CompressionRunsTest` |
| 29 | The app was closed meanwhile | The summary comes at the next start or return. There is no notification | `CompressionRunsTest`, by hand |
| 30 | The web app has shown the summary first | The phone shows none, but loads everything again | `CompressionRunsTest` |
| 31 | One selected image | It is compressed at once, see the [item view](item-view.md) | `DefaultEditActionsTest` |
| 32 | The server stops during the run | It goes on after its restart; the app then shows the summary | by hand |
| 33 | The answer to starting is lost | The app looks for the new run, and starts again only if there is none | `CompressionRunsTest` |

Deliberately invisible — do not file as bugs: "0 KB freed" although images were compressed. The server keeps an original for 10 minutes after
its upload, and while another image uses it. An image without a title is read out as "Image without a title".

## Part 3 — for developers

1. `LibraryViewModel` shows `kept(owner)` first, then starts the `Pager` with the owner as its key. While the server's list is not loaded to
   its end, the kept images that follow its last one stay below it.
2. A loaded first page makes `LibraryKeeper` load the newest 300 (3 requests), write them, and give their previews to `KeptImages`.
3. `LibraryKeeper` runs from app start and deletes everything that does not belong to the current owner. The owner is the server and the
   user, never the address.
4. `LibraryDoubt` (`:content`) writes a mark to the phone before a request that may hide images: hiding a collection, and for users with
   hidden collections also adding, removing and the trash. While it is there, `kept(owner)` gives no images. It goes when `LibraryKeeper` has
   kept a list that was asked for afterwards.
5. `CompressionRuns` (`:content`) starts the runs and asks how they go. The server does not say which images a run is about: for a run this
   phone did not start, all image files kept on the phone are deleted (PRJ-DATA-11).

| Area | Test class |
|---|---|
| Compressing a selection | `CompressionRunsTest`, `DefaultEditActionsTest` |
| Screen states | `LibraryViewModelTest` |
| Columns and cropping | `MagnestImageGridTest` |
| What is kept after hiding | `LibraryDoubtTest`, `LibraryKeeperTest`, `DefaultLibraryInteractorTest` |
| When a list is loaded again | `LiveListTest`, `DefaultContentSessionTest` |
| What stays and what is deleted | `LibraryKeeperTest`, `KeptLibraryTest` |
| Files outside of backups | `NoBackupFilesTest` |
