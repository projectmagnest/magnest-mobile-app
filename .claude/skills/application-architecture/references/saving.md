# Saving images — from the share menu to the server (project)

Modules: `:local-images` (`io.projectmagnest.localimages`, infra: what a file on the phone really is; no UI, no Compose, KMP-03), the feature
trio `saving`, `:upload-queue` (`io.projectmagnest.uploadqueue`, infra: what was saved and is not on the server yet; no UI, no Compose), and the
window for shared images in the host. Behaviour: `.docs/saving-images.md`.

Contents: 1. Surface · 2. Shared data · 3. Drafts · 4. The window · 5. Choices · 6. The queue · 7. Testing

---

## 1. Surface

```kotlin
interface ImageInspector { suspend fun inspect(file: Path): LocalImage? }   // :local-images; null: no image
interface SharedImages { fun open(address: String): SharedImage? }          // :saving; null: refused or not readable
interface Drafts { fun new(): String; suspend fun copy(draft, index, address): DraftResult; fun discard(draft: String)
                   suspend fun handOver(draft, take: suspend (Path) -> Boolean): Boolean }
interface UploadQueue { val uploads: StateFlow<List<QueuedUpload>>; suspend fun add(folder: Path, batch: NewBatch): Boolean }
SharedApp.ShareContent(images, onSaved, onClose, onConnect)                 // :shared, shown by ShareActivity
```

## 2. Shared data

**PRJ-SAVE-01** — What another app shares is untrusted. Only `content://` addresses of **other** apps are opened (`ContentSharedImages`);
`file://` and the app's own providers are refused. Name and type are never used for a decision: `ImageFormat` goes by the first bytes, with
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

## 5. Choices

**PRJ-SAVE-06** — What the sheet offers (collections, the server's rules, the last choice) is remembered per `SessionOwner` in `LocalFiles` and
shown at once; then the server is asked. `RememberedChoices` deletes the file of every other owner. A new collection is created on "Save",
after the images are copied, and becomes an ordinary picked one before the queue is asked. *Why:* saving has to work without a connection;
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

## 7. Testing

`FileDraftsTest` uses real files in the temporary folder and a scripted `SharedImages`; `UploadQueueTest` real files and a counting `FileSync`. `ContentSharedImages`, the activity and the size
reader need a device: share an image from another app, a text file with an image's type, and an address of the app's own files.
