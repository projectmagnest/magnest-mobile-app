# Saving images

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| Magnest is in the share menu for images only | Not for links, text or other files |
| The sheet lies over the other app | No splash, and the other app stays as it was |
| Nothing is saved without "Save" | Leaving the sheet in any way deletes what it had copied |
| One bad image does not stop the others | The sheet says which reason it has |

The sheet asks for the collection and for the original or a compressed image, and starts with the last choice. A new collection is created
on "Save". After "Save" a short message replaces the sheet, and the other app can be used again. The images are in the upload queue on the
phone, also when the server cannot be reached. **They are not sent yet: sending is not built.**

Images are copied into the app the moment they are shared, because the other app may withdraw them. The copies are never part of a backup.
Without a server the sheet offers to connect, and the images are not kept.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Largest file that is copied at all | 250 MB | `DraftLimits` |
| Leftovers of a killed sheet are deleted | 30 s after the next start | `FileDrafts` |

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | One image shared | Picture, size in pixels and megabytes | `SaveSheetViewModelTest` |
| 2 | A text file that claims to be an image | "Cannot save", with the reason | `FileDraftsTest` |
| 3 | A damaged image, or one that breaks off | "Cannot save", with the reason | `FileDraftsTest` |
| 4 | No image can be saved | Only "Close" is offered | `SaveSheetViewModelTest` |
| 5 | Not connected, or signed out | "Connect to your server first" with "Connect" | `DefaultSavingInteractorTest` |
| 6 | The session ended by itself | The sheet works as always | `DefaultSavingInteractorTest` |
| 7 | Cancel, a tap beside the sheet, "back" | The other app is there again, no file is left | `FileDraftsTest` |
| 8 | Rotation | Nothing is copied twice | `SaveSheetViewModelTest` |
| 9 | AVIF on Android 10 and 11 | No picture and no size in pixels, but it can be saved | `DefaultImageInspectorTest` |
| 10 | More than ten collections | A search field; it finds a part of the name | `SaveSheetViewModelTest` |
| 11 | New collection with a name that exists | The field says so, nothing is saved | `SaveSheetViewModelTest` |
| 12 | The admin allows no originals | No switch; images are compressed | `SaveSheetViewModelTest` |
| 13 | A file or an image above the server's limits | "Cannot save" with both numbers; the others are saved | `SaveSheetViewModelTest` |
| 14 | The server cannot be reached | A note; saving works, a new collection does not | `SaveSheetViewModelTest` |
| 15 | No free space on the phone | Nothing is saved, and the sheet says so | `UploadQueueTest` |
| 16 | Another user signs in | Collections and last choice of the first one are gone | `DefaultSavingInteractorTest` |

## Part 3 — for developers

1. `ShareActivity` takes the addresses out of the intent and shows `ShareFlow`.
2. `SaveSheetViewModel` asks whether there is a user to save for, then lets `Drafts` copy one image after another.
3. `ContentSharedImages` refuses addresses that could lead to the app's own files. `FileDrafts` looks at the first bytes, copies in pieces
   and lets `ImageInspector` describe the result.
4. `RememberedChoices` shows what is known, `SaveChoicesService` asks the server.
5. "Save" waits for the copies, creates the new collection and moves the draft's folder into `UploadQueue`.
6. When the ViewModel is cleared, a draft that was not saved is deleted.

| Area | Test class |
|---|---|
| Real format, animation | `ImageFormatTest`, `DefaultImageInspectorTest` |
| Copies and their end | `FileDraftsTest` |
| Collections, rules, last choice | `DefaultSavingInteractorTest`, `SaveChoicesServiceTest` |
| The queue on the disk | `UploadQueueTest` |
| What the sheet shows | `SaveSheetViewModelTest` |
