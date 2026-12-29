# Saving images — from the share menu to the server (project)

Modules: `:local-images` (`io.projectmagnest.localimages`, infra: what a file on the phone really is; no UI, no Compose, KMP-03), the feature
trio `saving`, `:upload-queue` (`io.projectmagnest.uploadqueue`, infra: what was saved and is not on the server yet, and sending it; no UI, no Compose), and the
window for shared images in the host. Behaviour: `.docs/saving-images.md`.

Contents: 1. Surface · 2. Shared data · 3. Drafts · 4. The window · 5. Choices · 6. The queue · 7. Sending · 8. Testing

---

## 1. Surface

```kotlin
interface ImageInspector { suspend fun inspect(file: Path): LocalImage? }   // :local-images; null: no image
interface ScreenshotDetector { suspend fun detect(file: Path, image: LocalImage, name: String?): Screenshot? }   // null: ordinary image
interface SharedImages { fun open(address: String): SharedImage? }          // :saving; null: refused or not readable
interface Drafts { fun new(): String; suspend fun copy(draft, index, address): DraftResult; fun discard(draft: String)
                   suspend fun handOver(draft, take: suspend (Path) -> Boolean): Boolean }
interface ImageRenderer { suspend fun thumbnail(source, target, side); suspend fun toJpeg(source, target): Boolean
                          suspend fun crop(source, target, crop: CropRect): Boolean }   // :local-images
interface UploadQueue { val uploads: Flow<List<QueuedUpload>>               // of the signed-in user, or of the one whose session ended
                        suspend fun add(folder: Path, batch: NewBatch): Boolean; fun retryNow()
                        suspend fun retry(id); suspend fun saveAnyway(id); suspend fun delete(id); suspend fun deleteAll() }
interface UploadSettings { val wifiOnly: StateFlow<Boolean?>; suspend fun setWifiOnly(isOn: Boolean) }   // null: not read yet, nothing is sent
interface UploadNotifier { suspend fun showSending(SendingNotice?); suspend fun showAttention(AttentionNotice?): Boolean }  // bound in :shared
SharedApp.ShareContent(images, onSaved, onClose, onConnect, onSeeUploads)   // :shared, shown by ShareActivity
```

## 2. Shared data

**PRJ-SAVE-01** — What another app shares is untrusted. Only `content://` addresses of **other** apps are opened (`ContentSharedImages`);
`file://` and the app's own providers are refused. Name and type never decide what a file is (for the one use of the name see PRJ-SAVE-17): `ImageFormat` goes by the first bytes, with
the same rules as the server. Whatever the other app throws is caught where it is called. *Why:* the app can read its own files under any
address, so another app could make it upload them.
<!-- origin: project -->

**PRJ-SAVE-02** — `:local-images` reads headers and streams, never a whole file and never all pixels to find something out. *Why:* a small
file can unpack to gigabytes, and a share can hold a hundred images.
<!-- origin: project -->

## 3. Drafts

**PRJ-SAVE-03** — A shared image is copied into the `NoBackupFolder` as soon as the sheet opens, one after another, under a temporary name
that is replaced when the copy is complete. Nothing is copied while nobody is connected. *Why:* access can end with the window that
received the image.
<!-- origin: project -->

**PRJ-SAVE-04** — A draft is deleted when its ViewModel is cleared, whatever the reason, and only after a running copy has stopped. What a
killed process left behind is deleted by the startup task `FileDrafts`, which waits a moment so that a sheet Android brings back can claim
its images (the draft's name is in the saved state). *Why:* "Cancel leaves no files behind" has to hold for every way out.
<!-- origin: project -->

## 4. The window

**PRJ-SAVE-05** — Shared images open `ShareActivity`: see-through, without a splash, outside the app's own task. It shows `ShareFlow`, which
has a small `NavHost` of its own (UI-18 is about the app's window). A ViewModel there takes its saved state from the destination, never from
the activity. *Why:* the host's background and bars would cover the other app; and the activity's saved state starts with the extras of the
intent, so another app could fill in our own keys.
<!-- origin: project -->

After "Save" the sheet is replaced by a message, and the activity shrinks its window to it (`onSaved`).

**PRJ-SAVE-16** — Every way into the app for images ends in this window: "+" (`rememberAddImages` in the host) opens Android's photo picker and
sends the result to an `activity-alias` of the share entry that is **not exported** (see the manifest): only there the intent may name the collection to
choose, and its section (`SaveInto`), because everybody can fill the intent of the exported one. Features get "+" from the host as a constructor argument. *Why:* one place copies, checks and
saves; the picker needs no permission. Its file names are not the real ones on newer phones (seen on Android 17: `25.png`).
<!-- origin: project -->

**PRJ-SAVE-17** — `ScreenshotDetector` combines the signs of a screenshot. A camera in the metadata rules it out. Without one, a name with
"Screenshot" and a date, Samsung's block at the end of the file, or a still JPEG or PNG of exactly the screen's size is enough. The app's name comes from the
file name, else from the package name if Android shows that app to us; no `<queries>` are added for it. Everything read from the block may be missing.
*Why:* MOB-IMG-4: unclear means ordinary; and newer photo pickers hide the name, so the other signs have to do. A new sign needs a test
with a file that has only this sign, and one with a camera.
<!-- origin: project -->

**PRJ-SAVE-18** — A crop is a `CropRect` in pixels of the upright image and travels next to the untouched file: `DraftImage.crop`,
`NewUpload.crop`, the stored description. `UploadEngine` cuts once, before the first try, and replaces the file; whether that was done already
shows in the size of the file. If cutting fails the upload fails: the whole image is never sent instead. *Why:* "Undo crop" costs nothing,
Save stays quick, and what the user cut away must not leave the phone.
<!-- origin: project -->

**PRJ-SAVE-19** — `ImageRenderer.crop` writes a new file with the pixels and a fixed list of tags (date, place, camera). Never copy the
metadata as a block: previews and Samsung's block show or name what was cut away. `StripCutter` reads the part in strips, so that memory
follows the part and not the photo. *Checked by* `:local-images:connectedAndroidDeviceTest` (bitmaps need a device).
<!-- origin: project -->

**PRJ-SAVE-20** — The crop screen is a state of the sheet (`SaveSheetUxState.Cropping`), not a destination: both work on the same images, and
the first screenshot opens it before the sheet. Its logic is in the pure classes `CropEditing` and `CropRect.moved`, its intents in
`CropIntents`. `Opening` draws nothing until it is clear which of the two comes first.
<!-- origin: project -->

**PRJ-SAVE-21** — `PictureSearch` measures the frame on a reduced copy (`PixelReader`) and answers `null` on every doubt; `DefaultFrameFinder`
then takes the screen without the system bars and `isSure = false`. A frame is sure only between two edges with the same plain colour outside, when it is
high enough, clearly the tallest block and not almost plain. *Why:* MOB-IMG-5; in a batch a sure frame is applied without asking, so a wrong
one costs more than an unsure one. A new rule needs a generated screen in `PictureSearchTest`; real screenshots are never committed.
<!-- origin: project -->

**PRJ-SAVE-22** — Images of a batch are named by their place in the share (`Images.places`), which stays the same when others are removed.
In a batch a sure frame is applied at once, an unsure one only marked. `decided` holds the images the user has set, also those that stay
whole. *Why:* MOB-IMG-7; swiping past an image whose crop was undone must not crop it again.
<!-- origin: project -->

## 5. Choices

**PRJ-SAVE-06** — What the sheet offers (collections, the server's rules, the last choice) is remembered per `SessionOwner` in `LocalFiles` and
shown at once; then the server is asked. `RememberedChoices` deletes the file of every other owner. A new collection is created on "Save",
after the images are copied, and becomes an ordinary picked one before the queue is asked. The sections of the chosen collection come from `SectionLists.kept`, then from
the server; "Save" never waits for them, and a picked section is not remembered. *Why:* saving has to work without a connection;
names of collections are private; "Cancel" must not leave a collection behind, and a second "Save" must not create it twice.
<!-- origin: project -->

## 6. The queue

**PRJ-SAVE-07** — One share enters the queue as one folder with one atomic rename (`<noBackup>/uploads/<batch>/{N, N.json}`), after its files
are written through to the disk. "Save" is confirmed only when `UploadQueue.add` returned `true`. *Why:* after "Save" no image may be lost,
and a share may not be there by half.
<!-- origin: project -->

**PRJ-SAVE-08** — Every entry carries its `SessionOwner` (server and user) and its own key for the server. *Why:* a queued image never goes to
another server or account, and a retry must not create a second copy.
<!-- origin: project -->

## 7. Sending

**PRJ-SAVE-09** — `UploadEngine` is the only sender: one upload at a time, only while its own user is `Authenticated` and its own server is
`Connected` (identity proved). It ends the request when the user or the upload goes. *Why:* two senders would send one image twice, and the
rules for the token hold for images too.
<!-- origin: project -->

**PRJ-SAVE-10** — WorkManager only keeps the process alive (`UploadWorker` waits for `UploadRound.run`); it never decides what is sent. The
job asks for any network, also one that Android calls "without internet" or a VPN. It is expedited from Android 12 on; before that an
expedited job needs a notification. `WorkManagerUploads.start` initialises WorkManager, and the manifest removes its own initializer. *Why:*
a home server needs no internet; and a job may start the process, when the graph has to be there first.
<!-- origin: project -->

**PRJ-SAVE-11** — Every answer becomes a `SendResult`; only an answer with the server's own error code can refuse an image. Everything else
(no code, 401, 429, 5xx, a page of a hotel's login) is `NotNow`. `SectionGone` and `CollectionGone` change the target and send the image
again under the same key; the queue keeps the lost name for its message. Uploads go through `HttpRequestBuilder.sendTo(server)` with the proved
server, not through `ApiClient`, and stream the file. *Why:* an image that is given up is lost, one more try costs nothing: the key
prevents the second copy.
<!-- origin: project -->

**PRJ-SAVE-12** — The bytes of an uncropped image are never touched, except HEIC, which `ImageRenderer.toJpeg` converts with its metadata.
The image is deleted once it arrived; a small picture and the outcome stay a day. Uploads of another owner are deleted only when somebody
else is `Authenticated`; `deleteAll` runs before `AuthManager.signOut`. *Why:* a session that cannot be read for a moment is no reason to
delete, and what outlives a sign-out would be sent at the next sign-in.
<!-- origin: project -->

**PRJ-SAVE-13** — What is outside of the app's navigation (the message after saving, a notification) opens a screen through `EntryRequests`,
which waits for the content route, and through `MainActivity.open(context)`, which equals the launcher's intent. *Why:* any other intent as
the first one of the task makes the launcher put a second `MainActivity` on top.
<!-- origin: project -->

**PRJ-SAVE-14** — "Wi-Fi only" is checked in two places: `UploadEngine` holds back and ends a running upload (`LinkStatus.onWifi`), and the
constraint of the job asks for Wi-Fi or a cable, not for an "unmetered" network. *Why:* the engine alone would not wake up a closed app, the
job alone does not stop an engine that runs because the app is open; and a hotspot is Wi-Fi for the user, although Android calls it metered.
<!-- origin: project -->

**PRJ-SAVE-15** — `UploadNotices` decides what is told and when, the host's `UploadNotifier` only how it looks. An image that needs the user is
told once (`Upload.isTold`, stored in one change for the whole batch), never while the queue is on the screen, and not marked as told while
notifications are not allowed. *Why:* MOB-IMG-13; a second change of the store in between made the phone sound twice.
<!-- origin: project -->

## 8. Testing

`FileDraftsTest` uses real files in the temporary folder and a scripted `SharedImages`; `UploadStoreTest` real files and a counting `FileSync`;
`UploadNoticesTest` and
`UploadEngineTest` a scripted `ImageSender` and virtual time; `ImageSenderTest` Ktor's mock engine. The background needs a device: kill the
process, restart the phone, switch the network off during an upload (`.docs/saving-images.md`, rows 17 to 23). `ContentSharedImages`, the activity and the size
reader need a device: share an image from another app, a text file with an image's type, and an address of the app's own files.
