# Collections

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| The web app's order | Unsorted first, then the collection with the newest addition |
| One entry | Name, number of images, up to four of the newest images |
| Unsorted | Every image that is in no collection. It is always there, also when it is empty |
| The list is there without a server | The first 100 collections stay on the phone, as they were the last time the server answered. Signing out, or another user, removes them |

A tap opens a collection: its name, the number of images, the description, and the same grid as in the library, the newest addition first. A
tap on an image opens the [item view](item-view.md). "+" adds images from the phone, and the sheet opens with this collection chosen; on the
page of a section, with the section as well; in Unsorted, with Unsorted chosen. The bar at the bottom stays, and a tap on "Collections"
leads back to the list.

A collection can have **sections**: "Mountains" with "Peaks" and "Lakes". Its page shows them as cards with the newest image, the name and
the number, in the order of the web app. The first two rows are there at once, "Show all 9 sections" opens the rest. Below them, under "Not in
a section", are the images that are in none. A tap on a card opens the page of the section; its bar says "Mountains › Peaks · 14 images", and
swiping through its images stays inside it. A server older than 0.1.0-alpha.4 knows no sections: a collection shows all its images, as before.

"New section" in the "…" menu of a collection adds one. "Rename section" and "Delete section" are in the menu of the section's page, and a
long press on its card opens the same menu. A deleted section does not go to the trash: its images stay in the collection, in no section. "Undo" in
the message brings it back with its images, for 8 seconds.

"Move to section" sorts images: one from the [item view](item-view.md), any number from a selection. They leave the section they were in and
stay in the collection. "Undo" puts each one back where it was.

"Hide from library" in the "…" menu of a collection takes its images out of the library, for collections such as memes. The collection keeps its
place in the list, with "Hidden" behind its name and dimmed previews; its page says so too, with "Show" to bring the images back. An image that is
also in a collection that is shown stays in the library. A message says how many images left, with "Undo" for 8 seconds. Wherever a collection
is chosen, "Hidden" stands behind its name. Moving a hidden collection to the trash asks first, because images that are only in it would appear in the
library: they can go to the trash with it, and come back with it. Unsorted cannot be hidden, and a server older than 0.1.0-alpha.4 does not offer it.

The "+" in the bar of the list creates a collection. The "…" menu of a collection changes its name and description, or moves it to the
trash; Unsorted has neither. Both have "Select images" there, see [the library](library.md#selecting-several-images). A change is shown when the server has confirmed it, and then on every screen.

The images of a collection need the server. Without it, the name, the number, "Hidden" and the cards of its sections are shown as they were last
time, and the images appear as soon as it answers. The sections are known for the 100 collections that were opened or chosen for saving last.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Collections loaded at once | 100 | `CollectionsBindings` |
| Collections kept on the phone | 100, and Unsorted | `CollectionsKeeper` |

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | No collection yet | Unsorted, and a hint how to create one | `CollectionsViewModelTest` |
| 2 | Without a connection | The kept list. Previews that were never seen show a quiet placeholder | `CollectionsViewModelTest` |
| 3 | Nothing kept, no connection | "Your collections could not be loaded" with "Try again"; it goes on by itself when the server answers | `CollectionsViewModelTest` |
| 4 | The phone lacks the permission | The message says so; the user stays signed in | `CollectionsViewModelTest` |
| 5 | "Sign out", or another user | The list is removed from the phone | `DefaultCollectionsInteractorTest` |
| 6 | The session ends by itself | The list stays | `DefaultCollectionsInteractorTest` |
| 7 | An empty collection, or nothing unsorted | A message; it can be pulled down | `CollectionViewModelTest` |
| 8 | The collection is deleted on the web while it is open | "This collection no longer exists" at the next load; it leaves the list, also without a server | `CollectionViewModelTest`, `CollectionsViewModelTest` |
| 9 | "+" in a collection the phone does not know yet | It is chosen in the sheet nevertheless | `SaveSheetViewModelTest` |
| 10 | Android closed the app far down in a collection | The grid is loaded up to that place, then shown there | `CollectionViewModelTest` |
| 11 | A new name, or a changed one, that exists already, in any spelling of capitals | "You already have a collection with this name."; the text stays | `CollectionFormTest`, `DefaultCollectionEditorTest` |
| 12 | Name empty or longer than 100 characters, description longer than 2000 | The field says so, nothing is sent and nothing is cut off | `CollectionFormTest` |
| 13 | The collection was changed on the web while it is edited | The same text on both sides: "Keep mine" or "Use the other". Different texts: both changes are kept | `DefaultCollectionEditorTest`, `CollectionFormTest` |
| 14 | It was moved to the trash or deleted on the web while it is edited | It says so. From the trash: "Restore and save" | `CollectionFormTest` |
| 15 | Leaving with a text that is not saved | A question. Rotation, or Android closing the app, keeps the text | `CollectionFormTest` |
| 16 | "Move collection to trash" | No question; back in the list, with "Undo" for 8 seconds, later through [the trash](trash.md). Its images stay in the library | `DefaultEditActionsTest`, `CollectionViewModelTest` |
| 17 | "Undo", and the name was taken meanwhile | It comes back with a number: "Restored as …" | `DefaultEditActionsTest` |
| 18 | The answer to a change is lost | The app finds out what the server did before it says anything; "create" pressed again does not create a second one | `DefaultCollectionEditorTest`, `DefaultEditActionsTest` |
| 19 | No connection | "+" and the menu's entries are grey; the bar and the menu say that changes need the server | `CollectionsViewModelTest`, by hand |
| 20 | A collection with 200 sections | Two rows of cards, then "Show all 200 sections"; it scrolls smoothly and stays open after Android closed the app | `ApiSectionListsTest`, `CollectionSectionsTest` |
| 21 | Every image is in a section | The cards, and "Every image of this collection is in a section." | `CollectionSectionsTest` |
| 22 | The sections do not load, but the images do | The images, and "The sections could not be loaded." with "Try again" | `CollectionSectionsTest` |
| 23 | The section is deleted on the web while it is open | "This section no longer exists", its images are still in the collection, with the way there | `CollectionSectionsTest`, `ApiImageListsTest` |
| 24 | An older server | All images, no cards. After its update they appear, without a new start of the app | `CollectionSectionsTest` |
| 25 | The name of a section is empty, longer than 100 characters, or taken in this collection, in any spelling of capitals | The field says so, the text stays. "Unsorted" is allowed here | `SectionFormTest`, `DefaultSectionEditorTest` |
| 26 | The section was renamed on the web while it is renamed here | "Keep mine" or "Use the other" | `SectionFormTest`, `DefaultSectionEditorTest` |
| 27 | "Delete section" | No question. "“Peaks” deleted. Its 14 images are back under Not in a section." with "Undo" for 8 seconds. From its page, back to the collection | `DefaultEditActionsTest`, `SectionFormTest` |
| 28 | "Undo", and the name was taken meanwhile | It comes back with a number: "Restored as …" | `DefaultEditActionsTest` |
| 29 | The answer to a change of a section is lost | As for collections, see 18 | `DefaultSectionEditorTest`, `DefaultEditActionsTest` |
| 30 | "Move to section" for selected images, only in a collection with sections | "No section", every section, and "New section"; where they are is marked "now". Above ten sections there is a search. "Remove from this collection" is then in the "…" menu | `SectionChoosingTest`, `CollectionSectionsTest` |
| 31 | "Move" with a name in the field | The section is created and gets the images. A name that is taken stays in the field with the reason | `SectionChoosingTest` |
| 32 | Afterwards | "3 images moved to “Lakes”." with "Undo", which returns each image to the section it was in, also if they came from different ones | `DefaultEditActionsTest`, `DefaultSectionEditorTest` |
| 33 | An image left the collection, or the section was deleted meanwhile | The images are counted, the rest is moved. A deleted section takes none, and "Undo" into a deleted section leaves the images in none; both are said | `DefaultEditActionsTest` |
| 34 | "Remove from this collection" on the page of a section, then "Undo" | The image is in its section again | `ApiEditCallsTest`, by hand |
| 35 | "Hide from library" | No question. "“Memes” is hidden. 12 images left the library." with "Undo". If all of them are also in collections that are shown: "… so they stay in the library." | `DefaultEditActionsTest`, `CollectionViewModelTest` |
| 36 | "Show in library", in the menu or beside the line on the page | "“Memes” is shown in the library again, with 12 images.", without "Undo" | `DefaultEditActionsTest`, `CollectionViewModelTest` |
| 37 | The answer to hiding is lost | The app looks at the collection before it says anything; how many images left is then not known and not said | `DefaultCollectionEditorTest`, `DefaultEditActionsTest` |
| 38 | Without a connection | "Hidden" is still there; the menu's entry and "Show" are grey | `DefaultCollectionsInteractorTest`, `CollectionViewModelTest` |
| 39 | An older server | Neither the menu's entry nor the label | `CollectionViewModelTest` |
| 40 | "Move collection to trash" for a hidden one | A question with the server's numbers, "Checking its images…" until they are there: how many images are in no other collection, and "Also move these 14 images to the trash", off at first. Without the numbers nothing can be confirmed | `CollectionViewModelTest`, `DefaultCollectionEditorTest` |
| 41 | All its images are also in other collections, or it has none | It asks nevertheless, without that choice | `CollectionViewModelTest`, by hand |
| 42 | Afterwards | "“Memes” and 14 images moved to the trash." or "“Memes” moved to the trash. 14 images are now in Unsorted and your library." with "Undo": it is hidden again, with the images that went with it | `DefaultEditActionsTest` |
| 43 | The connection is lost while the question is open | "Changes need your server.", and the button is grey | `CollectionViewModelTest`, by hand |
| 44 | A collection with sections without a connection, also after a new start | The cards from last time. Below them, that the images need the server; the same on the page of a section. Everything in the menus is grey, "+" works | `CollectionSectionsTest`, `KeptSectionsTest` |
| 45 | The server answers again | Its sections replace the kept ones, and the images appear | `CollectionSectionsTest` |

Deliberately invisible — do not file as bugs: images may change
their column after a change, because the grid places them by itself.

## Part 3 — for developers

1. `ApiCollectionLists` asks for the collections, the counts and the newest images of Unsorted at the same time. The first page is complete
   or fails as a whole.
2. `CollectionsViewModel` shows `kept(owner)` first; the server's first page replaces it.
3. `CollectionEditor` and `SectionEditor` (`:content`) create, change, delete and restore; `CollectionFormEditing` holds what was typed in the `SavedStateHandle`.
4. `EditActions` (`:content`) trashes and undoes in the scope of the app, so the message outlives the screen; the host shows it (`EditMessages`).
5. The page of a section is a `CollectionViewModel` with a `sectionId`. `ImageGrid` says which images a page shows: `Collection`,
   `OutsideSections` or `Section`; `SectionLists` (`:content`) reads all sections of a collection.
6. Which images are hidden, only the server decides. What the phone keeps of the library meanwhile: see [the library](library.md), Part 3.
7. `CollectionsKeeper` writes every first page and deletes what belongs to another owner, from app start.

| Area | Test class |
|---|---|
| Requests and refusals | `ApiCollectionListsTest` |
| Screen states | `CollectionsViewModelTest` |
| Inside a collection | `CollectionViewModelTest` |
| Moving images between sections | `SectionChoosingTest`, `CollectionSectionsTest`, `DefaultEditActionsTest` |
| Sections | `CollectionSectionsTest`, `ApiSectionListsTest`, `ImageRouteTest` |
| Creating and changing | `CollectionFormTest`, `DefaultCollectionEditorTest`, `SectionFormTest`, `DefaultSectionEditorTest` |
| Trash and "Undo" | `DefaultEditActionsTest` |
| Hiding and showing | `DefaultCollectionEditorTest`, `DefaultEditActionsTest`, `CollectionViewModelTest` |
| What stays and what is deleted | `DefaultCollectionsInteractorTest` |
