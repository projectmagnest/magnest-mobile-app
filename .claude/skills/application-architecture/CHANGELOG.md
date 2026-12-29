# Changelog — application-architecture

History of this skill's rules, newest first. Not linked from SKILL.md on purpose: it is read on demand.
Format: `## <YYYY-MM-DD> — <procedure>` (amend, capture, hygiene, new skill, upgrade …), then one bullet per
rule: `- <ID>: <what changed> (<why>)`.

The skill was installed from the architecture spec; the installed spec version is recorded in
`.arch-spec/state.json`.

## 2026-12-29 — capture, amend
- PRJ-NET-03: changes are never sent again by the HTTP client (a lost answer while hiding was told as "its images stay in the library")
- PRJ-DATA-12: a page shows kept sections until the server has answered (MOB-LIB-13)
- PRJ-DATA-14: a hidden collection and the trash (CORE-HID-6)
- PRJ-DATA-13: hidden collections, `LibraryDoubt`, `LiveList.replace` (MOB-LIB-15)
- PRJ-DATA-07: `SectionEditor`, `PlaceInCollection` (CORE-SEC-4 to 8: "Undo" returns an image to its section); PRJ-DATA-09: `SectionChoosing`
- PRJ-SAVE-06, 11, 16: the section of an image that is saved; PRJ-DATA-12: `KeptSections` (MOB-IMG-2, 10)
- PRJ-DATA-12: grids of sections, `ContentChanges.onPlaced`; PRJ-DATA-02: `SectionLists` (MOB-LIB-14)
- PRJ-SRV-15: `ServerVersion`, features that only a later API has (MOB-LIB-14, 15)
- PRJ-NET-01: `optionalFields`, so that a client from a later description still reads the answers of an older server

## 2026-12-27 — amend
- CI-02: pull requests also build the release APK, as a check; troubleshooting: a generator's output next to `baselineProfiles` (every
  Publish run failed on it while pull requests were green)

## 2026-12-26 — amend, capture
- PRJ-DATA-11: compressing, `CompressActions`, `CompressionRuns`, `ContentChanges.outdatedFiles` (MOB-LIB-11, CORE-COMP-4)
- PRJ-DATA-10: deleting for good, `TrashActions`, `outOfTrash`; PRJ-DATA-09: `Selecting` as the base (MOB-LIB-12)
- PRJ-DATA-09: selecting several images, groups of 500, `ImageSelecting`, `OnLeaving` (MOB-LIB-4)
- PRJ-DATA-08: `ContentChanges.leaving`, copies of trashed content; PRJ-DATA-07: unknown outcomes are looked up, not repeated (MOB-LIB-12)
- PRJ-DATA-07: `CollectionEditor`, `EditActions`, changes that outlive their screen; PRJ-MOD-01: the module `:editing` (MOB-LIB-6, 9)
- hygiene: PRJ-DATA-02 to 05 moved to the new reference `content.md`; PRJ-DATA-06: lost answers and texts changed on both sides (MOB-LIB-9)
- PRJ-DATA-05: how changes reach every screen, `ContentChanges`; PRJ-DATA-03: it replaces `GoneContent` (MOB-LIB-9, 12)
- PRJ-PAGE-01: reloading in place; NET-10: titles, descriptions and names are masked
- PRJ-IMG-03, 04: files for other apps and for the gallery; `CacheFolder` in `:files` (MOB-LIB-10)
- PRJ-IMG-02: files of the server on the phone, `StoredImages`; images toolchain: Telephoto, coil-gif (MOB-LIB-7, 13)
- PRJ-DATA-04: what a grid hands to the item view (MOB-LIB-7); PRJ-NET-01: requests of the tag "Items" are written by hand
- PRJ-DATA-03: content that is gone, and places that survive the end of the process (MOB-LIB-6)
- PRJ-SAVE-16: amended, "+" names the collection through an entry that is not exported (MOB-LIB-3)
- PRJ-DATA-01: `KeptContent` does the work, the feature owns its DTO; PRJ-DATA-02: `CollectionLists`, `ListPageResult` (MOB-LIB-5, 13)
- PRJ-DATA-02: the new `:content` module, shared by the library and collections (MOB-LIB-2, 5, 6); KMP-03: `:content` is headless; PRJ-SRV-11 points to it
- PRJ-SAVE-22: several images: places, marks, what "Done" applies to (MOB-IMG-7)
- PRJ-SAVE-21: how the frame of a screenshot is found, and when it is not sure (MOB-IMG-5)
- PRJ-SAVE-18 to 20: cropping: where the frame lives, what the new file contains, the crop screen (MOB-IMG-5, 6)
- PRJ-SAVE-17: the signs of a screenshot and the app's name (MOB-IMG-4); PRJ-SAVE-01 points to it
- PRJ-SAVE-16: "+" uses the window for shared images (MOB-LIB-3)
- PRJ-SAVE-14, 15, PRJ-CONN-02: "Wi-Fi only", and notifications decided in the module, drawn by the host (MOB-IMG-11, 13)
- PRJ-SAVE-09 to 13: sending in the background, answers, conversion, deletion, entry from outside (MOB-IMG-8, 10, 12, MOB-CONN-9, 10)
- PRJ-SRV-09: amended, returning to the app does not end the proof (it cut running uploads)
- PRJ-SRV-11: amended, also after the app returns and after uploads (MOB-IMG-8)
- NET-10: amended, private URL parameters are masked; `sendTo` for clients outside of `ApiClient`

## 2026-12-25 — amend, capture
- PRJ-SAVE-06 to 08: remembered choices, and the new `:upload-queue` module (MOB-IMG-2, 3, 8, 10)
- auth-session: `SessionOwner`, the key for what is kept per user
- PRJ-SAVE-01 to 05: the new `:local-images` module and the `saving` feature: shared images, drafts, their window (MOB-IMG-1, 9)
- KMP-03: override, `:files`, `:local-images` and `:upload-queue` are headless too (the upload queue needs both without a UI)
- PRJ-UI-04: the launch screen, and the start route apart from the content route (MOB-CONN-12)
- PRJ-SRV-14: "Change server" asks first
- PRJ-SRV-13, 14: changing the addresses, and changing the server (MOB-CONN-5, 6, 10)
- PRJ-SRV-12, PRJ-CONN-01: noticing that Tailscale is off, and getting it back (MOB-CONN-7)
- PRJ-SRV-09 to 11: when the server is looked for again, what "loaded" means, and who reloads (MOB-CONN-8)
- AUTH-13: override, an ended session keeps the library and the host asks to sign in again (MOB-CONN-9)
- PRJ-IMG-01, PRJ-DATA-01: what stays on the phone, and where (MOB-LIB-13)
- the reference feature is `library` (`home` was a placeholder and is removed)
- PRJ-SRV-08: added, blocked home addresses are an outcome of their own (Android 17, MOB-CONN-4)
- PRJ-AUTH-01 to 03: signing in on the server's page (MOB-CONN-1, 6)
- AUTH-12: override, a refused sign-out is not a success (found with a real server: 406 left the token valid)
- PRJ-NET-02: requests accept problem details (same finding)
- PRJ-SRV-01 to 07: the new `:server` module: addresses, identity proof, gate, HTTP rule (MOB-CONN-2, 3, 5, 6)
- NET-01: override, the server is bound in `:server` (users run their own servers)
- CONN-01: override; CONN-02 to 08 removed (the health probe and its banner are replaced by the identity proof)
- NET-09: override, problem details and generated payload types (the server publishes its API description)
- PRJ-NET-01: how generated endpoints are called and updated
- AUTH-07: the verdict is the server's own rule, `MagnestTokenVerdict`
