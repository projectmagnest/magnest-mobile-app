# Content — the user's images and collections (project)

What `:content` offers to every feature that shows or changes images, and the rules for lists, changes and texts. How it is kept on the phone:
PRJ-DATA-01 in the data-and-errors reference.

**PRJ-DATA-02** — The user's images on the server are read through `:content` only: `ImageLists` (library, Unsorted, a collection, a section),
`CollectionLists`, `SectionLists`, both with a `ListPageResult`,
`ContentSession` (whose they are, and when the server is worth asking again) and `LiveList`, the paged list that loads itself again. A
feature's interactor extends `ContentSession` by delegation and adds what is its own. *Why:* three grids and the item view show the same
images; features may not depend on each other (MOD-11), and a second copy of "when to reload" would behave differently.
<!-- origin: project -->

**PRJ-DATA-12** — An `ImageGrid` names which images a grid shows; a collection with sections is shown as `OutsideSections` below its cards, a
section as `Section`. Which of them is right is decided by `ContentSession.knowsSections`: never ask a server for sections that does not know
them. Where an image went is published with `ContentChanges.onPlaced(collectionId, itemId → sectionId or null)`; `applyTo` then leaves it out of
every other section grid of that collection. An image is in at most one section per collection, so the old section need not be known. `ApiSectionLists` keeps what it reads (`KeptSections`, the 100 collections read last), so every
screen gets the sections without a connection from `SectionLists.kept`; `null` there means "not known", not "none". A page shows them until the server has
answered once, and never again afterwards. *Why:* a
grid that is not told keeps the image until its next reload, and the caller often knows only the new place (MOB-LIB-14, CORE-SEC-5).
<!-- origin: project -->

**PRJ-DATA-13** — Which images the library shows, only the server decides (hidden collections, CORE-HID-1): never work it out in the app, not even
for one image. A request that may take images out of the library runs inside `LibraryDoubt.during` (`:content`), which writes a mark to the phone
**before** it. While the mark is there nothing kept of the library is shown; `LibraryKeeper` settles it with a list that was asked for after the
change (`mark()` before the request, `settle` after writing). `ContentChanges.libraryTurns` tells a library on screen to call
`LiveList.replace()`: loaded again however far down the user is, and dropped if the server does not answer. `isHidden` comes with every
collection and is shown with `hiddenTag()` (`:editing`). *Why:* an image may be in several collections, and the phone knows them only in part; a
lost answer or a closed app must not leave hidden images in the kept library (MOB-LIB-15).
<!-- origin: project -->

**PRJ-DATA-14** — A hidden collection goes to the trash only after the question with the server's numbers (`CollectionEditor.checkTrash`,
`HiddenTrash`), and restoring always asks for the images that went with it (`withImages`): the server knows them by their time. Which images
these are, the app does not learn, so `onFilesOutdated(null)` deletes the files of all images kept on the phone. *Why:* they must not stay
readable on the phone, and listing them could take a hundred requests (CORE-HID-6, PRJ-DATA-08).
<!-- origin: project -->

**PRJ-DATA-03** — A screen that gets 404 for an image or a collection reports the id to `ContentChanges` (`:content`, `onGone`); every list leaves these ids
out until the server lists them again, and the keepers take them out of what is on the phone. A paged screen stores its last visible row in the `SavedStateHandle` and calls `LiveList.restore` with
it: the screen waits until that row is loaded again. *Why:* what is gone must not stay in another grid until its next reload; a grid that is
drawn while it is still too short forgets its place.
<!-- origin: project -->

**PRJ-DATA-04** — A grid that opens an image puts what it shows into `OpenedGridHolder` (`:content`) and then navigates with the id; the item
view takes it once and keeps that order. Beyond it, and after the end of the process, `ImageDetailsSource` names the neighbours. The lists
are never loaded again under a swipe. *Why:* a route carries ids only, and a reload would make a swipe jump, repeat or skip (MOB-LIB-7).
<!-- origin: project -->

**PRJ-DATA-05** — A change of the user's content goes to the server first and is published in `ContentChanges` once the server confirmed it. Screens lay
its `ChangedContent` over their lists (`applyTo`), and every `LiveList` loads itself again through `ContentSession.contact`: as far as the user has
scrolled, at most 1000 rows, replaced in one go. Whoever loads takes a `mark()` before the request and hands it to `onListed`. Actions are
greyed out while `ContentSession.canEdit` is false and are never kept for later. *Why:* all screens show the same state without a restart, the
user keeps their place, and an answer that started before a change must not bring back what was removed (MOB-CONN-8, MOB-LIB-9, 12).
<!-- origin: project -->

**PRJ-DATA-11** — Compressing goes through `CompressActions` (`:content`), after `CompressAsking` (`:editing`) has shown the server's estimate. The
request is never sent twice; after a lost answer the app looks how the image is stored. Whatever learns that a file was replaced calls
`ContentChanges.onCompressed`: `StoredImages` deletes the original and screens drop the file they hold. Several images go to the server as runs,
followed by `CompressionRuns` alone: it asks only while a run is going and the app is in front, shows one summary for all that ended, and calls
`onFilesOutdated`, for every image when another device started the run. *Why:* the original is gone for good on
the server, so the phone must not go on showing or sharing it (MOB-LIB-11, CORE-COMP-3).
<!-- origin: project -->

**PRJ-DATA-10** — What deletes for good goes through `TrashActions` (`:content`), after the screen has asked with the number of things. A deletion
is sent again at most at once, and only where the server ignores what is gone already; emptying is never sent twice, the numbers are read
instead. Found out later, it is only told, and its notice has no "Try again" (`EditAction.isForGood`). Content of the trash is addressed below
`/api/v1/trash/` and never written to the phone (`isOfTrash`); its lists leave out `ContentChanges.outOfTrash`. *Why:* the user agreed to what was
there when they were asked; something thrown away meanwhile must not go with it (CORE-TRASH-4, MOB-LIB-12).
<!-- origin: project -->

**PRJ-DATA-09** — Changes of several images go through `EditActions`, which cuts them into groups of `IMAGES_AT_ONCE` (500, the server's limit), reports
progress and returns the ids that are done. A failed group ends the work: what is done stays done and can be undone, the others stay selected.
A ViewModel with a grid has one `ImageSelecting` (`:editing`; the trash, with other actions, its base `Selecting`) and hands its `SelectionContract` to the screen, which shows `selectionStatusBar` and
`SelectionOverlay`; it ends when the user leaves (`OnLeaving` in the FeatureImpl).
"Move to section" has one sheet as well: `SectionChoosing` with `SectionChooserSheet` (`:editing`), for a grid and for the item view. *Why:* selecting is the same everywhere (MOB-LIB-4), and an
entry's lifecycle cannot tell leaving from rotation.
<!-- origin: project -->

**PRJ-DATA-08** — Whatever keeps content on the phone follows `ContentChanges.leaving` and deletes what is in the trash or gone: lists, previews
(`KeptImages.remove`) and files (`StoredImages`). Before writing an answer it also leaves out `gone`, because the answer may be older than
the change. *Why:* trashed content must not stay visible or readable in the phone's copies (MOB-LIB-12).
<!-- origin: project -->

**PRJ-DATA-07** — Collections are changed through `CollectionEditor`, their sections through `SectionEditor`. What takes an image away
returns where it was (`PlaceInCollection`, `MoveImagesResult.Moved.before`), and "Undo" sends exactly that. A change that has begun is finished in the content scope (`finish`), also when
its screen closes. What offers "Undo" after its screen is gone goes through `EditActions`; the host shows its `editNotice` (`EditMessages`), no
screen does. After an unknown outcome `EditActions`
looks at the server and never carries the change out later by itself. The one change shown before the server confirmed it is the tick in the list of collections: it is marked as being saved and
jumps back on a failure. *Why:* a cancelled request may have been carried out, and then no list would hear of it (MOB-LIB-6, 9, 12).
<!-- origin: project -->

**PRJ-DATA-06** — A request that changes something ends in `EditAnswer`: `Done`, `Refused` (the server said no, nothing changed) or `Lost` (no answer, or
one that is not the server's). After `Lost` the app finds out what happened before it says anything: it reads and compares, or sends again
what the server ignores the second time. If the server cannot be asked, the outcome is "not known" and is looked up when it answers.
Texts are compared three ways right before saving (`ImageEditor`): what the user started from, what they typed, what the server has now.
*Why:* a proxy may give up while the server goes on, and the server has no versions that would refuse an old text (MOB-LIB-9).
<!-- origin: project -->
