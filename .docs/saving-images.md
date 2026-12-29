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
on "Save". If the collection has sections, one can be chosen as well; "+" on the page of a section has it chosen already. After "Save" a
short message replaces the sheet, and the other app can be used again. The images are in the upload queue on the phone, also when the server
cannot be reached. They are sent one after another, also when the app is closed or the phone was restarted, and wait as long as it takes.
"See uploads" and Settings lead to the upload queue: what waits and why, what needs the user, and what arrived in the last day.

With "Upload on Wi-Fi only" in Settings, images wait until the phone is on Wi-Fi; any Wi-Fi counts, also the hotspot of another phone.
A mark in the library shows how many images are not there yet, and opens the queue.

While images are sent, one quiet notification shows the progress. A second one comes only when an image needs the user, once for a batch and
never while the queue is on the screen. The phone asks whether Magnest may show notifications after the first "Save". Uploads work without.

An image that is in the library already is not saved twice: the queue offers to open it, to save it anyway or to delete it. If the chosen
collection was deleted meanwhile, the image goes to Unsorted, and the queue says so. If only the section was
deleted, it goes to the collection, in no section. HEIC photos become JPEG on the phone, because the
server does not accept HEIC. Everything else is sent as it is.

Magnest recognises screenshots by the name of the file, by what Samsung phones write into it, or by the exact size of the screen, as long as
the file names no camera. The sheet, the queue and the details in the web app then say "Screenshot from Instagram", or "Screenshot" when the
app is not known. If the signs are not clear, the image is an ordinary one.

One shared screenshot opens the crop screen first, with the frame already on the picture. If Magnest is not sure where the picture is, the
frame leaves out only the system bars, and a note asks to check it. This is measured on the phone. The frame can be moved by its corners and edges; "Use whole image" skips cropping, "Done"
goes on to the sheet. Any other image has "Crop" in the sheet, and then "Adjust crop" and "Undo crop". Images that move cannot be cropped.
Only the part inside the frame leaves the phone, with date, place and camera but without anything else of the file.

Several images are shown in a row and saved together. Screenshots are cropped already and marked "Cropped"; where Magnest is not sure, the
image stays whole and is marked "Check crop", which never stops saving. A tap on an image offers to adjust or undo its crop, or to remove it
from this save. In the crop screen a swipe leads to the next image.

The images belong to the server and the user they were saved for. When a session ends by itself they wait for the next sign-in. "Sign out",
"Change server" and signing in as somebody else delete them; the app asks before.

Images are copied into the app the moment they are shared, because the other app may withdraw them. The copies are never part of a backup.
Without a server the sheet offers to connect, and the images are not kept.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Largest file that is copied at all | 250 MB | `DraftLimits` |
| Leftovers of a killed sheet are deleted | 30 s after the next start | `FileDrafts` |
| Pause after a failed try, app running | 5 s, doubled up to 60 s; none once the server answers again | `UploadEngine` |
| Pause between tries in the background | 30 s, doubled up to 15 min | `WorkManagerUploads` |
| Finished uploads stay in the list | 1 day | `UploadEngine` |
| Progress notification: appears, stays between two images | after 1 s, 2 s | `UploadNotices` |
| Message after "Save" | 7 s, from the answer on if the phone asks about notifications | `SaveSheetViewModel` |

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
| 11 | New collection with a name that exists, or longer than 100 characters | The field says so, nothing is saved and nothing is cut off | `SaveSheetViewModelTest` |
| 12 | The admin allows no originals | No switch; images are compressed | `SaveSheetViewModelTest` |
| 13 | A file or an image above the server's limits | "Cannot save" with both numbers; the others are saved | `SaveSheetViewModelTest` |
| 14 | The server cannot be reached | A note; saving works, a new collection does not | `SaveSheetViewModelTest` |
| 15 | No free space on the phone | Nothing is saved, and the sheet says so | `UploadStoreTest` |
| 16 | Another user signs in | Collections and last choice of the first one are gone | `DefaultSavingInteractorTest` |
| 17 | The connection breaks during an upload | It is sent again; one copy in the library | `UploadEngineTest`, `ImageSenderTest` |
| 18 | The app is opened during an upload | The upload goes on | `DefaultServerManagerTest` |
| 19 | The phone is restarted with images waiting | They are sent without opening the app. After a hard power-off within about 10 seconds of the first save they wait until Magnest is opened: Android had not yet stored that the app wants to know about restarts | by hand |
| 20 | The same image again | "Already saved in your library" with "Open", "Save anyway", "Delete" | `UploadEngineTest` |
| 21 | The collection was deleted meanwhile | "Saved to Unsorted, because …" with "Open" | `UploadEngineTest` |
| 22 | The session was ended | "Waiting until you sign in"; sent after signing in as the same user | `UploadEngineTest` |
| 23 | "Sign out" while images wait | Asks with their number; then nothing of them is left on the phone | `SettingsViewModelTest` |
| 24 | A batch arrives, or the app is opened again | The library shows the new images without a pull | `DefaultLibraryInteractorTest` |
| 25 | "Wi-Fi only" on, mobile data only | "Waiting for Wi-Fi"; an upload that runs ends; sent as soon as there is Wi-Fi, also with the app closed | `UploadEngineTest`, by hand |
| 26 | A batch with two duplicates | One notification "2 images need you" after the batch; a tap opens the queue | `UploadNoticesTest` |
| 27 | Notifications not allowed | Uploads work, nothing is shown | `UploadNoticesTest` |
| 28 | First "Save" on Android 13 and later | The phone's question, once; the message stays until it is answered | `SaveSheetViewModelTest` |
| 29 | `Screenshot_20261225_112906_Instagram.jpg` | "Screenshot from Instagram" in the sheet, the queue and the web app | `DefaultScreenshotDetectorTest`, `ImageSenderTest` |
| 30 | A screenshot chosen with "+" on a newer phone, which hides the name | "Screenshot", with the app only if Samsung's block names one that Magnest may see | `DefaultScreenshotDetectorTest`, by hand |
| 31 | A camera photo, whatever its name and size | "Photo" | `DefaultScreenshotDetectorTest` |
| 32 | A downloaded picture of exactly the screen's size, without camera data | "Screenshot": it cannot be told apart | `DefaultScreenshotDetectorTest` |
| 33 | One screenshot is shared | The crop screen comes first; "back" returns to the other app and keeps nothing | `SaveSheetViewModelTest` |
| 34 | "Done", then "Adjust crop" | The frame is where it was left; "back" changes nothing | `SaveSheetViewModelTest` |
| 35 | A photo taken lying on its side | The crop is upright | `StoredAreaTest`, `CropOnDeviceTest` |
| 36 | A part of more than 50 megapixels | It is scaled down to 50 | `CropOnDeviceTest` |
| 37 | A cropped PNG, a transparent WebP, any other image | PNG, PNG, JPEG of 95% | `CropOnDeviceTest` |
| 38 | The part cannot be cut out | "Could not be saved"; the whole image is never sent | `UploadEngineTest` |
| 39 | A picture between plain areas of an app, light or dark, with or without side margins | "Crop: screenshot found", the frame is exact to a few pixels | `PictureSearchTest` |
| 40 | A picture that fills the screen, two of about the same height, a nearly black photo in a dark app | "Crop: frame not sure" | `PictureSearchTest` |
| 41 | Several images, screenshots among them | Marks and "2 screenshots cropped, 1 to check, 1 photo" | `SaveSheetViewModelTest` |
| 42 | Swiping through a batch, then "Done" | Every frame that was on the screen counts; an undone crop stays undone | `SaveSheetViewModelTest` |
| 43 | "Remove from this save" | It is not saved; without any image left the sheet closes | `SaveSheetViewModelTest` |
| 44 | The chosen collection has sections | "Section in Mountains" below the collections, with "No section" at first, also when the last image went to a section. A tap opens the list, with a search above ten | `SaveSheetSectionTest` |
| 45 | The collection has no sections, is new, or the server is older than 0.1.0-alpha.4 | No such choice; the sheet looks as always | `SaveSheetSectionTest`, `DefaultSavingInteractorTest` |
| 46 | "Save" before the sections are loaded | It does not wait: the image goes to no section | `SaveSheetSectionTest` |
| 47 | No connection | The sections are offered if the collection was opened or chosen on this phone before; the last 100 collections are kept | `KeptSectionsTest`, `DefaultSavingInteractorTest` |
| 48 | The section is deleted while the sheet is open | "No section", with a note | `SaveSheetSectionTest` |
| 49 | The section was deleted while the image waited | It is sent again without it, once: "The section “Peaks” was deleted. Saved to Mountains, in no section" with "Open" | `UploadEngineTest`, `ImageSenderTest` |
| 50 | Section and collection were deleted | Unsorted, as in 21 | `UploadEngineTest` |
| 52 | The chosen collection is hidden from the library | "Hidden" behind its name, and "Saving 4 images to Memes, hidden from the library" | `SaveSheetViewModelTest`, `SaveChoicesServiceTest` |
| 53 | "Open" for an image that is already saved, but hidden from the library | The queue says "Already saved, in a hidden collection". It opens in there, with swiping through that; back leads to the queue. Any other one opens on its own | `ImageSenderTest`, `ImageRouteTest`, by hand |
| 51 | An update of the app while images wait | All of them are still there and are sent once | `UploadStoreTest`, by hand |

A phone puts apps that are hardly ever used to sleep and cuts them off from the network. Images then leave with a delay, or when the app is
opened. A freshly installed app on an emulator is such an app: `adb shell am set-standby-bucket io.projectmagnest.app active`.

## Part 3 — for developers

1. `ShareActivity` takes the addresses out of the intent and shows `ShareFlow`.
2. `SaveSheetViewModel` asks whether there is a user to save for, then lets `Drafts` copy one image after another.
3. `ContentSharedImages` refuses addresses that could lead to the app's own files. `FileDrafts` looks at the first bytes, copies in pieces
   and lets `ImageInspector` describe the result and `ScreenshotDetector` look for the signs of a screenshot.
4. `RememberedChoices` shows what is known, `SaveChoicesService` asks the server.
5. "Save" waits for the copies, creates the new collection and moves the draft's folder into `UploadQueue`.
6. When the ViewModel is cleared, a draft that was not saved is deleted.
7. `UploadEngine` sends while the process lives; `WorkManagerUploads` starts the process again and keeps it alive.
8. `ImageSender` streams the file and turns the answer into a `SendResult`; `UploadStore` keeps the outcome next to the image.
9. `UploadNotices` decides what is told; `AndroidUploadNotifier` in the host shows it.
10. `EntryRequests` in the host opens the queue for "See uploads" once the library is there.

| Area | Test class |
|---|---|
| Real format, animation | `ImageFormatTest`, `DefaultImageInspectorTest` |
| Signs of a screenshot, the app's name | `DefaultScreenshotDetectorTest` |
| Cutting and metadata, on a device | `CropOnDeviceTest` (`./gradlew :local-images:connectedAndroidDeviceTest`) |
| The frame and the crop screen | `CropFrameTest`, `SaveSheetViewModelTest`, `DefaultFrameFinderTest`, `PictureSearchTest` |
| Copies and their end | `FileDraftsTest` |
| Sections in the sheet and on the phone | `SaveSheetSectionTest`, `KeptSectionsTest` |
| Collections, rules, last choice | `DefaultSavingInteractorTest`, `SaveChoicesServiceTest` |
| The queue on the disk | `UploadStoreTest` |
| Order, pauses, outcomes, other users | `UploadEngineTest` |
| The request and its answers | `ImageSenderTest` |
| What the queue shows | `QueueViewModelTest` |
| "Wi-Fi only" is remembered | `DefaultUploadSettingsTest` |
| What notifications tell | `UploadNoticesTest` |
| What the sheet shows | `SaveSheetViewModelTest` |
