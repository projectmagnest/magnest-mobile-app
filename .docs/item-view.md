# The item view

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| The whole image | As large as the screen allows, on black, never cropped |
| Swiping | Goes through the grid the user came from: the library, a collection or Unsorted. The top bar says where, such as "12 of 48 · Mountains" |
| A closer look | Two fingers or a double tap zoom in, and the image itself takes the place of its preview. At the edge of a zoomed image, swiping goes on to the next one |
| Moving images move | GIF, WebP and other moving images play, only the one on screen |
| What the image is about | A thin bar below shows the title and the start of the description, otherwise the collection and the day it was saved. A tap or pulling it up opens the details, and so does swiping up on the image: title, description, collections, size, format, whether it is the original or compressed, file size, day, source, and whether it is a screenshot |
| Its texts can be changed | Title and description are fields in the details. A text is saved when the user goes on to something else, and "Saved" confirms it. Nothing that was typed is lost: closing the details with a text that cannot be saved asks first |
| It can leave Magnest | "Share" hands the file as it is stored to another app. "Save to phone" puts it into Pictures › Magnest, as it is stored or as JPEG or PNG, named after its title. Neither asks for a permission |
| Nothing covers the image | A tap hides the bars and the phone's status bar, another tap brings them back |
| Back leads to the right place | The grid shows the image that was seen last |

"Open" in the [upload queue](saving-images.md) shows only that image; back leads to the queue.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Images known ahead in both directions | 3 | `ItemViewModel` |
| Largest zoom | 2 screen pixels per image pixel, at least 3 times what fits the screen | `zoomLimits` |
| Double tap | 2.5 times, or until the image fills the screen | `zoomLimits` |
| Longest title and description | 200 and 2000 characters; an emoji counts as one | `TextField` |
| "Saved" is shown | 2 seconds | `TextsEditing` |
| Copies for other apps | deleted after an hour, at the next share or start | `SharedCopies` |
| Longest wait for a conversion | 2 minutes | `StoredImageLoader` |
| Image files kept on the phone | 200 MB, the one unused for longest goes first | `DefaultStoredImages` |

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
| 11 | Zooming into a large image | A small loader, then it is sharp. Without zooming, the file is not loaded | `ItemViewModelTest` |
| 12 | Zooming without a connection | An image that was zoomed before is sharp. Otherwise a note says that this is only the preview, and it gets sharp when the server is back | `ItemViewModelTest`, `DefaultStoredImagesTest` |
| 13 | A very large or very tall image | It opens, zooms and does not close the app | by hand |
| 14 | Back while zoomed in | Back to the grid | by hand |
| 15 | Swiping on from a zoomed image and returning | It is shown whole again | by hand |
| 16 | "Sign out" | The kept image files are deleted. A session that has ended keeps them | `DefaultStoredImagesTest` |
| 17 | The details without a connection | A message, and what the phone knows: title, size in pixels and day. The rest appears when the server is back | `ItemViewModelTest` |
| 18 | Back while the details are open | The details close, the image stays | by hand |
| 19 | Rotation, or Android closed the app, with open details | They are open again | `ItemViewModelTest` |
| 20 | The source is not a web address | It is text, not a link | `ItemViewModelTest` |
| 21 | "Share" | The phone's share menu with the image. The chosen app can read this file only; Magnest itself is not in the list | by hand |
| 22 | "Save to phone" | The format the image has is not offered twice; a moving image only as it is stored | `ItemViewModelTest` |
| 23 | Leaving the image while it is being saved | Saving goes on; a message on any screen says how it went | `DefaultImageExportTest` |
| 24 | Saving fails, the phone is full, or Android closes the app | No half image in the gallery; leftovers go at the next start | by hand |
| 25 | Without a connection | An image whose file is on the phone can be shared and saved as it is stored. Otherwise a message says why not | `DefaultImageExportTest` |
| 26 | The same name again | The phone adds a number | by hand |
| 27 | A text is too long | It stays, is marked and is not sent | `ItemTextsTest` |
| 28 | Without a connection | The fields are grey. A text that was already begun stays and can be saved later with "Try again"; it is never sent by itself | `ItemTextsTest` |
| 29 | The same text was changed on the web meanwhile | Both are shown: "Keep mine" or "Use the other". Nothing is saved before | `ItemTextsTest`, `DefaultImageEditorTest` |
| 30 | Only the other text was changed on the web | Both changes are kept | `DefaultImageEditorTest` |
| 31 | The connection is lost while saving | The app says that it does not know yet, and looks as soon as the server answers | `ItemTextsTest`, `DefaultImageEditorTest` |
| 32 | The image was moved to the trash or deleted while a text was typed | It says so. From the trash: "Restore and save". Deleted: the text can still be copied | `ItemTextsTest` |
| 33 | Rotation, or Android closed the app, with a text that is not saved | It is there again. Swiping the app away loses it | `ItemTextsTest` |

| 34 | A tick in the list of collections | It changes at once and shows that it is being saved; if that fails, it jumps back and says why | `ItemCollectionsTest` |
| 35 | "×" at a collection in the details | The image is taken out, with "Undo": it returns to its old place there | `ItemCollectionsTest` |
| 36 | "New collection" in the list | It is created and gets the image. "Done" with a name in the field creates it first | `ItemCollectionsTest` |
| 37 | Closing the list with a typed name | A question | `ItemCollectionsTest` |
| 38 | The connection is lost while a tick is saved | The app says that it does not know yet; the collections are read again when the server answers | `ItemCollectionsTest` |
| 39 | No connection | "Add" and "×" are grey | `ItemCollectionsTest` |
| 40 | Swiping up on the image | The details open, also while the bars are hidden. An image that is zoomed in is moved instead. Swiping down does nothing | by hand |
| 41 | "Move to trash" in the "…" menu | No question. The image stays until the server has confirmed it, then the next one is shown, at the end the one before; after the last one the grid | `ItemTrashTest` |
| 42 | The message afterwards | "Moved to the trash. It was in 2 collections." with "Undo" for 8 seconds, also on other screens. "Undo" leads back to the image if the item view is still open | `ItemTrashTest`, `DefaultEditActionsTest` |
| 43 | The answer is lost | The app says so, looks when the server answers, and then offers "Undo" or "Try again". It never moves the image later by itself | `DefaultEditActionsTest`, `DefaultImageEditorTest` |
| 44 | No connection | "Move to trash" is grey, with a note | `ItemTrashTest` |
| 45 | What the phone had kept of the image | Previews, file and its place in the kept lists are deleted; after "Undo" they are loaded again | `LibraryKeeperTest`, `DefaultStoredImagesTest`, `DefaultCollectionsInteractorTest` |

Deliberately invisible — do not file as bugs: compressing, and tags do not exist yet.

## Part 3 — for developers

1. The grid puts its list into `OpenedGridHolder` and navigates with the image's id. `ItemViewModel` takes the list and never loads it again.
2. For the image on screen, its neighbours and both ends of the list it asks `ImageDetailsSource`: number, neighbours, whether it still exists.
3. Every swipe writes the image's id for the grid below (`LastSeenImage`), because the system's back gesture does not ask the screen.
4. `MagnestFullImage` draws previews and file in the pixels of the image, so the zoom stays when one takes the place of the other. A file is
   read in the parts one can see; formats the phone cannot read in parts are shown reduced.
5. `StoredImages` loads `GET /api/v1/items/{id}/file` through a client of its own and keeps it in the no-backup folder of its owner. The size is
   part of the file's name, because compressing an image on the server replaces the file at the same address.
6. `ImageExport` shares and saves. It is not part of the screen: `ExportNotices` shows the result above every screen. `SharedCopies` keeps the
   copies for other apps in the cache folder, the only one the `FileProvider` opens. `MediaStoreGallery` writes "pending" entries, which no
   other app sees before they are complete.
7. `TextsEditing` holds what was typed, with the text the user started from, in the `SavedStateHandle`. `ImageEditor` (`:content`) reads the image
   right before saving and compares three ways, because the server has no versions; after a lost answer it reads again (PRJ-DATA-05, 06).
8. `CollectionChoosing` puts the image into collections and takes it out. Only here a change is shown before the server confirmed it.
9. `EditActions` moves the image to the trash and undoes it. The ViewModel follows its notice: to the next image, or back to the restored one.

| Area | Test class |
|---|---|
| Swiping and screen states | `ItemViewModelTest` |
| Changing the texts | `ItemTextsTest`, `DefaultImageEditorTest`, `ApiEditCallsTest` |
| Changing the collections | `ItemCollectionsTest`, `DefaultCollectionEditorTest` |
| Moving to the trash | `ItemTrashTest`, `DefaultEditActionsTest` |
| Request and refusals | `ApiImageDetailsTest` |
| Files kept on the phone | `DefaultStoredImagesTest`, `StoredImageLoaderTest` |
| Sharing and saving | `DefaultImageExportTest`, `DownloadNameTest` |
| How far one can zoom | `ZoomLimitsTest` |
| What the grid hands over | `OpenedGridHolderTest` |
