# Recommended: network — the business HTTP stack (NET)

Tier: **Recommended** (component `network`). SHOULD / MAY guidance, each rule with a *why*.
Placeholders: `{{BASE_URL_DEBUG}}`, `{{BASE_URL_RELEASE}}`.

The Core rules for services, sealed results and error handling are in `../60-data-and-errors.md`
(DATA-10 … DATA-24); this component ships the transport they run on and the *example contract* they classify.
Client separation per concern: ADR-0008.

## When to use

- The app talks to an HTTP/JSON backend from more than one feature.
- You want every feature to call its endpoints through one client whose behaviour (server address, credentials, response
  observers, logging) is decided in one place.

## When not to

- No backend, or only a third-party SDK that owns its own networking.
- A GraphQL / gRPC stack: keep the rules (one client, classified results, one serializer), replace the payload.

## What it adds

`:network` (`{{ROOT_PACKAGE}}.network`), a Ktor client (OkHttp engine on Android, `NSURLSession` on iOS): `ApiClient` with
`call` / `exchange`, the runtime address (`Server`, `ServerProvider`, `FixedServerProvider`), `ServerHttpClientFactory` for
clients of other concerns, the shared `Json`, the extension seams `ServerHeader`, `ApiObserver` and `ServerCache` (sets), the
example envelope DTOs with `decode` / `apiError` / `apiErrorCode`, `HttpStatus`, and debug-only HTTP logging
(`HttpLogChunker`, `HttpLogMasking`, `HttpLogSettingsRepository`). In `:shared`: `ServerBindings`, the app's choice of server.
Skill reference: `application-architecture/references/network.md`.

---

## 1. Server and clients

**NET-01** — The server address SHOULD be a **runtime value from one injected provider**: `ServerProvider.current`, a flow of
`Server?` that is empty while no server is chosen. The app binds exactly one provider, in `:shared`: `FixedServerProvider` for an
address known at build time (`ServerBindings`, one address per build type through `AppBuild`), or its own class over a stored
setting when the user types or switches the server. Everything that needs the address reads it at the moment of the request;
nothing keeps a copy. `Server` rejects an address that is not an http(s) URL ending with `/`.
*Why:* MOD-15 asks for one owner of the environment, and `:network` binds none, so a missing decision is a build error instead
of a request to a placeholder host. A flow costs an app with a fixed address nothing; retrofitting one into code that treats the
address as a constant means finding every copy. What a switch does to running requests and caches is KMP-04.

**NET-02** — Every feature endpoint SHOULD go through the injected `ApiClient`. A client for another concern (images, a health
probe) comes from `ServerHttpClientFactory.create(…)` and is wrapped in a class of its own module (ADR-0008); no module binds a bare
`HttpClient` or creates one with `HttpClient(…)`.
*Why:* one client is where the address, credentials, observers and logging apply uniformly; a feature with its own client
silently loses them. The factory gives other concerns the same credential and logging rules while their timeouts and
observers stay separate.

**NET-03** — The app SHOULD have exactly one `Json` (`ignoreUnknownKeys = true`, `explicitNulls = false`),
provided once by this module and injected everywhere (DATA-20, DI-12).
*Why:* a second unqualified `Json` is a duplicate binding; two configurations drift until one module rejects a
payload the other accepts.

## 2. Extension seams

**NET-04** — Optional modules SHOULD plug into the HTTP stack only through its DI seams, each a set that may be empty:
- `ServerHeader`: a header that belongs to the current server (a bearer token, a session cookie, a tenant id);
- `ApiObserver`: sees every error response of the business client;
- `ServerCache`: is emptied when the app leaves a server (KMP-04).

A `ServerHeader` is attached only to a request whose URL has the current server's **origin** (scheme, host and port) and is
removed on every other hop, redirects included. Two contributions of one header name fail at startup.
*Why:* `:network` must build and run without a session (MOD-03), so the dependency points from the optional module to this one.
The origin check lives in the client because a call site forgets it once and a token is on somebody else's server; Ktor itself
drops only `Authorization` on a redirect, a cookie or tenant header would travel on.

**NET-05** — HTTP logging SHOULD be installed by `ServerHttpClientFactory` only, in debug builds only (`AppBuild.isDebug`),
below everything that changes a request. A client that moves images or files logs headers, not bodies.
*Why:* at the bottom the log shows the headers really sent, on every hop. A shared module has no `BuildConfig` (BUILD-23), so the
app states the build type once. Release builds must neither pay for body buffering nor risk logging it.

**NET-06** — An `ApiObserver` SHOULD only look: it reads the body with `apiErrorCode(json)` and never retries or changes the
response. The client loads every error body into memory **before** the observers run.
*Why:* a response body is a stream that can be read once. If an observer consumed it, the service that classifies the same
response would see "no code" and misclassify it (DATA-14).

## 3. Classification helpers

**NET-07** — A service SHOULD make each request with `api.call(request, onFailure) { response -> … }` and write only the request
(`endpoint("v1", "items", id)`, parameters, body) and its status ladder. Bodies are decoded with `response.decode<T>(api.json)`; the
error body is parsed at most once, into a local. Code that needs the `HttpClient` itself, such as a generated client (KMP-05), runs
inside `api.exchange(onFailure) { server -> … }` and is created there, from that `server`.
*Why:* the helper implements once what every service would otherwise re-type and forget: main-safety (DATA-08), the narrow set
of caught failures, cancellation that propagates (DATA-13), and the binding to one server (KMP-04). `endpoint` encodes each
segment whole, so an id that contains `/` cannot turn the request into another one.

**NET-08** — *Not in this version.* It described `RefreshPolicy`, a per-request mark that stops background calls from refreshing the
session. The session component of this version has no token refresh, so there is nothing to stop. The rule returns with refresh.
*Why:* the id stays reserved, because projects and the DATA rules may refer to it.

**NET-09** — Infra helpers SHOULD expose raw wire codes (`String?`), never feature vocabulary (DATA-24). The envelope
(`ApiResponse`, `ApiErrorResponseDto`, `parseApiError`) is an **example contract**: a project replaces it with its backend's shape,
for instance RFC 9457 `application/problem+json`, in `dto/ApiEnvelope.kt` and `ApiError.kt` only. Features declare their own payloads.
*Why:* a shared module that knows feature codes becomes the module every feature must edit. Backends disagree about envelopes
more than about anything else, so no other code in this module may depend on one.

## 4. HTTP logging

**NET-10** — Every HTTP log line SHOULD be masked (`HttpLogMasking`: secret JSON fields and credential headers)
**before** it is chunked and handed to the `Reporter` (KERNEL-01, KERNEL-05). Extend the field list with your
backend's secret names.
*Why:* external reporters receive debug output too; masking before chunking means a split cannot cut a secret
in two and hide it from the mask.

**NET-11** — Long messages SHOULD go through `HttpLogChunker`: one UTF-8-byte-budgeted entry with a
"truncated" hint by default, or numbered parts up to a ceiling when `HttpLogPolicy.printFullBodies` is on, paced
by a millisecond per part. The policy is read **per message** from `HttpLogSettingsRepository`.
*Why:* Android's log silently drops what does not fit one entry (counted in bytes, not characters) and drops bursts;
reading per message lets a diagnostics toggle apply to the next request.

**NET-12** — The logging policy SHOULD be stored in the platform's plain preferences (SharedPreferences, `NSUserDefaults`),
survive sign-out and a server switch, and fall back to the defaults on unknown values (KERNEL-17).
*Why:* it is a device-local diagnostic switch, not a secret; a developer who turned it on expects it to stay on.

---

## Adapting this to your app

- **Example-only — adapt in code:** the envelope (`dto/ApiEnvelope.kt`, `parseApiError`), the masked field names, the timeouts.
- **Fixed address:** answer the base-URL questions, or later `render.py set BASE_URL_DEBUG=…` + `render.py rerender
  BASE_URL_DEBUG BASE_URL_RELEASE` (re-renders `ServerBindings.kt` in `:shared` if unmodified).
- **The user chooses the server:** delete `ServerBindings.kt` and contribute a class that implements `ServerProvider` over the
  stored address; implement `awaitLoaded()`, check typed text with `Server.isValidBaseUrl`. One server under several addresses
  (at home, over a VPN) keeps one `Server.id`, so moving between them is not a switch.
- **Plain `http://`:** both platforms refuse it by default. Allowing it is the app's decision, in the Android network security
  config and the iOS `Info.plist`, never here.
- **No session yet:** nothing to do; the seams resolve empty and requests go out without credentials.
- **Keep:** one client per concern from the one factory, one `Json`, seams instead of edits, the origin check, debug-only logging.
