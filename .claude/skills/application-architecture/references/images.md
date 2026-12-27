# Images — server files and the image loader (component: images)

`:files` (`io.projectmagnest.files`, infra, no UI) resolves file addresses; `:images` (`io.projectmagnest.images`) builds the app's one Coil
loader and ships the image composables (see the compose-ui skill's `images-ui.md`). Spec:
`.arch-spec/spec/specs/recommended/images.md` (IMG-*).

Contents: 1. Surface · 2. Rules · 3. Credentials · 4. Caches · 5. Toolchain · 6. Testing

---

## 1. Surface

```kotlin
class FilesConfig(filesPath: String = "v1/files/", baseUrl: (Server) -> String = Server::baseUrl)  // :shared FilesBindings.kt
class FileUrlResolver { fun fileUrl(fileName: String?): String? }   // null: no name or no server
coil3.ImageLoader                                                   // :images ImageLoaderBindings, Coil's singleton
```

Dependency directions: domain → `:files`; UI → `:images`; `:shared` → both.

## 2. Rules

**IMG-01** — `:files` (infra, no UI) vs `:images` (Coil + composables); domains depend on `:files` only. *Why:* resolving a URL must not
compile Compose.
<!-- origin: arch-spec IMG-01 -->

**IMG-02** — `FilesConfig` is its own class, provided by the host in
`shared/src/commonMain/kotlin/io/projectmagnest/shared/FilesBindings.kt`; the files host is a function of the current server. *Why:*
the host owns config; files can move to a CDN by changing one provider; a fixed address is wrong after a server switch.
<!-- origin: arch-spec IMG-02 -->

**IMG-03** — URLs come from `FileUrlResolver` in the domain/VM; no name or no server → `null` → placeholder, no request. Never store a
resolved URL. *Why:* one owner of the URL scheme; a stored URL keeps the old server's address.
<!-- origin: arch-spec IMG-03 -->

**IMG-04** — Images have their own client from `ServerHttpClientFactory`, never `ApiClient`; credentials go to the current server's origin
only, checked on every hop; no `ApiObserver`. *Why:* image addresses come from data, so any host may appear in them; a refused image is
a placeholder, not the end of a session.
<!-- origin: arch-spec IMG-04 -->

**IMG-05** — Debug-only logging of headers, masked, tag `Http-Images`. *Why:* diagnose failed loads from headers and status.
<!-- origin: arch-spec IMG-05 -->

**IMG-06** — One loader from the graph, registered by the startup task `ImageLoaderStartup` with a lazy factory; features never build
loaders. *Why:* every `AsyncImage` behaves the same, one cache, and no screen can create Coil's default loader first.
<!-- origin: arch-spec IMG-06 -->

**IMG-07** — Coil is held at the release that fits the project's Kotlin and Compose (catalog comment, BUILD-39). *Why:* a newer one pulls
in newer versions of both, and the build fails far from the cause.
<!-- origin: arch-spec IMG-07 -->

## 3. Credentials

| Case | What happens |
|---|---|
| `network` only | no `ServerHeader` bound → requests go out plain; protected images show placeholders |
| `network` + `auth-session` | `BearerHeader` is attached to images of the current server |
| a cookie or another header | contribute a `ServerHeader`; it applies to calls and images alike |
| another host, a redirect to one, the previous server | no credentials |

## 4. Caches

`ServerImageKeys` keys an image below the current server's address by server id and path, in memory and on disk. Two servers never share an
entry; one server under two addresses keeps one set. A `diskCacheKey` or `memoryCacheKey` set by the caller wins: set one for pre-signed
URLs, whose text changes with every answer.

**PRJ-IMG-01** — The disk cache lies in the `NoBackupFolder` (`:files`), at most 250 MB, the least recently used first. A domain that wants
images to stay on the phone hands their URLs to `KeptImages.keep` (`:files`, implemented by `CoilKeptImages`); it loads only what is missing.
`KeptImages.remove` deletes single ones (PRJ-DATA-08), `KeptImages.clear` empties both caches and is called when the owner of the content changes. *Why:* one copy per image, whoever asked first;
the system may empty its own cache folder, and a backup would carry the images to other places.
<!-- origin: project -->

**PRJ-IMG-02** — The file of an image, as the server stores it, comes from `StoredImages.get` (`:content`) only: for zooming, moving images and
handing it to other apps. It has a folder per owner in the `NoBackupFolder`, at most 200 MB apart from the previews, and the file's size is part of
its name. It is loaded when the user needs it, never ahead. *Why:* a file can be 50 MB and must not push the previews out; compressing replaces
the file at the same address, so the address alone would show the old one (MOB-LIB-7, 13).
<!-- origin: project -->

**PRJ-IMG-03** — A file for another app is a copy made by `SharedCopies` (`:item`) in `CacheFolder/shared-images/<when>-<random>/`, handed over with
the `FileProvider` of `:androidApp` and a read permission. Never a path, a server address or a file of `StoredImages`. Copies go after an hour and
with a sign-out. *Why:* nobody tells when the other app has finished reading, and the address must say nothing about the server or the user (MOB-LIB-10).
<!-- origin: project -->

**PRJ-IMG-04** — Pictures go to the gallery through `PhoneGallery` only: a "pending" MediaStore entry, completed at the end, deleted on failure, and
swept at the next start under the same lock. Android 10 and later versions ask for pending entries differently: try both. *Why:* no permission,
and no half image, even when the app is closed in the middle (MOB-LIB-10).
<!-- origin: project -->

Feature code: `AsyncImage(model = url, …)` or the kit composables — never `ImageLoader.Builder`.

## 5. Toolchain

Catalog section `component: images`: `coil`, `coil-compose`, `coil-network-ktor`, `coil-gif` and `telephoto-sub-sampling` (Android only),
`telephoto-zoomable`. Telephoto is built against an older Compose: after every update of either, try the item view by hand. Bump Coil together with `kotlin` and
`composeMultiplatform` and run `:androidApp:assembleDebug`.

## 6. Testing

**IMG-09** — Resolver tests, cache-key tests, pure UI helpers (initials). Where credentials go is tested in `:network`. *Why:* a wrong
address or key fails silently as a grey placeholder, or as somebody else's picture.
<!-- origin: arch-spec IMG-09 -->

Run: `./gradlew :files:testAndroidHostTest :images:testAndroidHostTest`.
