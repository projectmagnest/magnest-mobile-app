# The trash

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

"Trash" is in the "…" menu of [the library](library.md). What the user moved there waits for as many days as the server says, 30 as a rule,
and is then deleted for good by the server.

| Always true | |
|---|---|
| Images and collections are apart | Two tabs with their numbers. Each entry says how many days it has left; the last three days stand out |
| In the trash, an image can only be looked at, restored or deleted | No sharing, no editing, no saving to the phone |
| Deleting for good always asks first | With the number of images and collections, and that it cannot be undone |
| A collection is only a name with a list | Deleting it leaves its images where they are |
| Nothing of the trash is kept on the phone | Without the server the trash cannot be opened |

## Part 2 — for QA

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | Tap on an image | The image large, its days left, both dates and the collections it was in | `TrashedImageViewModelTest` |
| 2 | "Restore" for one image | It is back in its old places. "Restored to Hills." with "Open"; without a collection "Restored to Unsorted." | `DefaultEditActionsTest`, by hand |
| 3 | Its collection is in the trash too | The image goes to Unsorted. When the collection is restored later, the image is in it again | by hand |
| 4 | Long press on an image | Several can be selected, as in [the library](library.md#selecting-several-images); the bar has "Restore" and "Delete forever" | `TrashViewModelTest` |
| 5 | Tap on a collection | A sheet with "Restore" and "Delete forever" | `TrashViewModelTest` |
| 6 | A collection's name is taken meanwhile | It comes back under another name, and the message says which | `DefaultEditActionsTest` |
| 7 | "Empty" | A question with both numbers. It may take up to two minutes; the user can leave, and a message says how it went | `TrashViewModelTest`, by hand |
| 8 | No connection while the trash is open | The lists stay, everything that changes something is grey: "Restoring and deleting need your server." | `TrashViewModelTest`, by hand |
| 9 | An image was restored or deleted elsewhere while it is open | "Not in the trash any more" | `TrashedImageViewModelTest` |
| 10 | The answer to a deletion is lost | The app says so, looks when the server answers, and says how it went. It never deletes later by itself, and offers no "Try again" | `TrashEditorTest`, `DefaultEditActionsTest`, by hand |
| 11 | The phone was connected without the permission | It says so and how to change it; the user stays signed in | `TrashViewModelTest` |
| 12 | Nothing in the trash, or in one tab | "The trash is empty", or a line below the tabs | `TrashViewModelTest` |
| 13 | A [hidden collection](collections.md) | "Hidden" behind its name, also after restoring. Images that went to the trash with it are counted apart: "2 images, 14 more in the trash" | `TrashViewModelTest`, `ApiTrashTest` |
| 14 | It is restored | Those images come back with it, and are hidden again | `DefaultEditActionsTest`, by hand |

Deliberately invisible — do not file as bugs: a day that has begun counts, so an entry with a few hours says "1 day left". The numbers on the
tabs are read again when the list is pulled down, not when something changes on the web.

## Part 3 — for developers

1. `TrashLists` (`:content`) reads, `TrashActions` changes; both are part of `TrashInteractor` (`:trash`). Deleting is in `TrashEditor`.
2. `ContentChanges.outOfTrash` holds what was restored or deleted, so that it leaves the lists before they are loaded again.
3. Previews come from `/api/v1/trash/`. `ServerImageKeys` (`:images`) keeps those out of the disk cache (`isOfTrash`).
4. The message after restoring one image has "Open"; the host leads to the item view (`EditMessages.Host(onOpenImage)`).
