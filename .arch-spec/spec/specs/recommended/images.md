# Recommended: images — server files and image loading (IMG)

Tier: **Recommended** (component `images`, depends on `network`). SHOULD / MAY guidance with a *why* per rule.

The component adds two modules: `:files` (`{{ROOT_PACKAGE}}.files`, infra, no UI — `FilesConfig`, `FileUrlResolver`) and `:images`
(`{{ROOT_PACKAGE}}.images` — the app's single Coil `ImageLoader`, registered as Coil's singleton during shared startup, plus
`<Prefix>RemoteImage` and `<Prefix>Avatar`), and the host's `FilesBindings` in `:shared`. With `auth-session` installed, images of the
current server are requested with the session's token automatically.

## When to use

- The app shows images (avatars, item photos, attachments) served by **your** backend, especially when the files host
  requires the user's credentials.
- Several screens show remote images and should share one cache and one configuration.

## When not to

- Only public CDN images with no auth: plain Coil with its default loader is enough (you may still want the URL
  resolver).
- Images bundled with the app: resources / vector drawables.
- Heavy media (video streaming, large downloads): use a download manager or a player stack, not an image loader.

---

## 1. Modules and configuration

**IMG-01** — Server-file concerns SHOULD be split into an infra module without UI (`:files`: config, URL resolver) and a UI module
(`:images`: Coil loader and its client, composables). Domain modules depend on `:files` only;
UI modules on `:images`.
*Why:* a domain resolving a URL must not compile Compose and Coil; Coil is a UI concern.

**IMG-02** — `FilesConfig` (files path + the files host of a server) SHOULD be its own config class, provided by the **host**
(`shared/…/shared/FilesBindings.kt`). The files host is a **function of the current server**, by default the server itself.
*Why:* the host owns environment config (MOD-15) and the mapping between two infra configs (MOD-16); a separate class lets files
move to a CDN by changing one provider; and an address that is fixed at startup is wrong after the user switches the server.

**IMG-03** — URLs SHOULD be built by `FileUrlResolver` in the domain/VM layer from the bare names the API returns; a null or blank
name, or no current server, SHOULD resolve to `null` so the UI shows its placeholder without a request. A resolved URL SHOULD NOT be
stored.
*Why:* one place knows the URL scheme; screens never concatenate hosts; a request for a known-missing image is waste; a stored URL
keeps the address of a server that may no longer be the current one (KMP-04).

## 2. The client

**IMG-04** — Images SHOULD be fetched through their own client from `ServerHttpClientFactory`, never through `ApiClient`. Credentials
come from the same `ServerHeader`s as everywhere else and are attached **per hop, to the current server's origin only**: not to
another host, not on a redirect to one, not to the previous server after a switch. The client has no `ApiObserver`.
*Why:* image addresses come from data, so any host may appear in them, and a token sent there is a leaked token; checking every hop
closes the redirect too; one source of credentials means images and calls cannot disagree. A refused image is a placeholder, not the
end of a session.

**IMG-05** — The image client SHOULD log in debug builds only, headers but not bodies, below the point where credentials are attached,
and masked like every other client (NET-05).
*Why:* a failed image load is diagnosed from the logged request headers and status; a logged image body is noise; release must not
log.

## 3. Loading

**IMG-06** — The app SHOULD have **one** Coil `ImageLoader`, created by the dependency graph and registered as Coil's singleton by a
`StartupTask` (`SingletonImageLoader.setSafe` with a lazy factory). Feature code SHOULD NOT build loaders. An image of the current
server is cached under the server's **id** and its path (`ServerImageKeys`), not under its address.
*Why:* plain `AsyncImage(url)` everywhere then behaves the same; one loader = one memory and disk cache; shared startup runs before the
first composition on both platforms, so no screen can create Coil's default loader first. With the id in the key two servers never
show each other's images (KMP-04), and a server reached under two addresses keeps one set of them.

**IMG-07** — Library versions coupled to the Kotlin compiler SHOULD be pinned with the reason next to the version:
Coil is held at the last release built for the project's Kotlin and Compose versions (BUILD-39, BUILD-47).
*Why:* a newer Coil pulls in newer versions of both; the build then fails in every module that sees Coil, far from the cause.

## 4. Composables

**IMG-08** — Remote images SHOULD render through `<Prefix>RemoteImage(url, …, placeholder)`, which shows the same
placeholder while loading, on failure and for a `null` URL; avatars through `<Prefix>Avatar(imageUrl, name)` with an
**initials** fallback (first letters of the first and last words, code-point safe).
*Why:* an image that cannot load is not an error the user can act on; a stable placeholder avoids layout jumps; naive
initials break on extra whitespace and non-ASCII names.

## 5. Testing

**IMG-09** — The resolver SHOULD be unit-tested (slashes, encoding, null/blank, no server, a switch), the cache key tested (same server
under two addresses; two servers at one address; a foreign host) and pure UI helpers (initials) tested. That credentials go to the
server's origin only is tested once, in `:network`, on the factory every client comes from.
*Why:* a wrong address or key fails silently, as a grey placeholder or as somebody else's picture.

## Adapting this to your app

- **Example-only:** the files path `v1/files/` (`FilesConfig.filesPath`). If the API returns paths or full URLs, change
  `FileUrlResolver` or skip it.
- **CDN:** give `FilesConfig.baseUrl` the CDN's address in `FilesBindings`. It gets no credentials, because it is not the server.
- **Signed URLs** (pre-signed, expiring): pass them as they are. They change with every answer, so give the request a stable
  `diskCacheKey`, or nothing is ever found in the cache.
- **Removing a server or a user:** the images stay in the cache until they are displaced. If they must go at once, clear
  `ImageLoader.memoryCache` and `ImageLoader.diskCache` in that flow.
- **Placeholders and avatar style** follow your design; keep the null / loading / error equivalence.
