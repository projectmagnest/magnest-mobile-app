# Network — the HTTP stack (component: network)

Recommended guidance (SHOULD) from `.arch-spec/spec/specs/recommended/network.md` (`NET-*`), building on the Core service
rules in the data-and-errors reference (DATA-10 … DATA-24). Module `:network`, package `io.projectmagnest.network`: Ktor, with the
OkHttp engine on Android and `NSURLSession` on iOS.

Contents: 1. What lives where · 2. The server · 3. Switching the server · 4. Clients and seams · 5. Writing a service ·
6. Logging · 7. Testing · 8. Changing it

---

## 1. What lives where

| Need | Use |
|---|---|
| call an endpoint | inject `ApiClient`, `api.call(request, onFailure) { response -> rung }` |
| the path of a request | `endpoint("v1", "items", id)`: one argument per segment, each encoded |
| decode a body | `response.decode<T>(api.json)` |
| errors | `apiError(json)` (ProblemDto, RFC 9457), `apiErrorCode(json)`, `HttpStatus` |
| a Magnest endpoint | the generated classes of `:api-client`, inside `api.exchange` (NET-02 override) |
| the current server | inject `ServerProvider`, read `current` at the moment you need it |
| send a header to the server | contribute a `ServerHeader` |
| look at error responses | contribute an `ApiObserver` |
| empty a cache on a server switch | contribute a `ServerCache` |
| a client for another concern | `ServerHttpClientFactory.create(where, …)`, wrapped in your module's class |
| a request of such a client to the proved server | `HttpRequestBuilder.sendTo(server)` inside the request |
| a client for a server that is not trusted yet | `ServerHttpClientFactory.createUntrusted(where, …)` (PRJ-SRV-07) |
| end all connections | `HttpConnections.dropAll()`, called by `:server` only |

## 2. The server

~~**NET-01** — The address is a runtime value: `ServerProvider.current`. The app binds exactly one provider, in `:shared`: a fixed one or
its own class over a stored setting. Nothing keeps a copy of the address.~~
<!-- origin: arch-spec NET-01 -->

> **Project override** — NET-01 — 2026-12-25
> Rule: `ServerProvider` and `ServerGate` are bound by `DefaultServerManager` in `:server`, over the addresses the user entered
> ([server.md](server.md)). `current` is the address in use, or the last one while none answers. Nothing keeps a copy of the address.
> Reason: every user runs a server of their own, with several addresses.

## 3. Switching the server

**KMP-04** — A request belongs to the server that was current when it started: after a switch it is cancelled and its caller gets
`onFailure(ServerSwitchedException)`. Tokens are stored per server id. A cache stores `Server.id` with its data and compares it on
read, or is a `ServerCache` that is emptied at the switch; what survives a restart does the first. *Why:* a late answer shows one
account's data in another, and no test with one server ever sees it.
<!-- origin: arch-spec KMP-04 -->

- One server under several addresses (at home, over a VPN): give every `Server` the same `id`. Moving between them is no switch.
- A screen that is open during a switch reloads because it collects `ServerProvider.current`, or because the app re-roots.

## 4. Clients and seams

**NET-02** — Feature endpoints go through `ApiClient` only. Another concern gets its client from `ServerHttpClientFactory` and
wraps it in its own class (ADR-0008). Nobody binds a bare `HttpClient` or calls `HttpClient(…)`. *Why:* the address, credentials,
observers and logging apply uniformly only if every call uses the one client.
<!-- origin: arch-spec NET-02 -->

**NET-03** — One `Json` (`ignoreUnknownKeys`, `explicitNulls = false`), provided by `NetworkBindings`; a service reaches it as
the `json` of its `ApiClient`. *Why:* a second unqualified `Json` is a duplicate binding (DI-12); two configurations drift.
<!-- origin: arch-spec NET-03 -->

**NET-04** — Optional modules plug in through sets that may be empty: `ServerHeader`, `ApiObserver`, `ServerCache`. A `ServerHeader`
goes to requests for the current server's origin (scheme, host, port) and to nothing else, on every hop of a redirect. *Why:*
this module builds and runs without a session (MOD-03), and a call site that must remember the origin check forgets it once.
<!-- origin: arch-spec NET-04 -->

```kotlin
@Inject
@ContributesIntoSet(AppScope::class)
class TenantHeader internal constructor(private val tenants: TenantStore) : ServerHeader {
    override val name = "X-Tenant"
    override suspend fun value(server: Server): String? = tenants.idFor(server.id)   // from memory; null sends nothing
}
```

**NET-05** — Logging is installed by the factory, in debug builds only, below everything that changes a request. Clients that move
files log headers only. *Why:* the log shows the headers really sent; release never buffers or logs bodies.
<!-- origin: arch-spec NET-05 -->

**NET-06** — An `ApiObserver` only looks: it reads the code with `apiErrorCode(json)` and never retries. Error bodies are in memory
before it runs. *Why:* a stream read here would be empty for the service that classifies the same response (DATA-14).
<!-- origin: arch-spec NET-06 -->

## 5. Writing a service

**NET-07** — Each request is one `api.call(…)`; the service writes only the request and its ladder, and parses the error body at
most once, into a local. *Why:* main-safety, the narrow catch, cancellation and the binding to one server are implemented once
(DATA-08, DATA-13, KMP-04).
<!-- origin: arch-spec NET-07 -->

```kotlin
/** Ladder: 200 → Success · 401 → SessionExpired · 403 → Refused(code) · 404 → Unavailable · everything else → Transient. */
@Inject
@ContributesBinding(AppScope::class)
class KtorItemsService internal constructor(private val api: ApiClient) : ItemsService {
    private val logTag = logTag()

    override suspend fun item(id: String): ItemResult = api.call(
        request = { endpoint("v1", "items", id) },
        onFailure = { ItemResult.Transient(it) },          // no server, no connection, timeout, undecodable body, switch
    ) { r ->
        when (r.status.value) {
            HttpStatus.OK -> ItemResult.Success(r.decode<ItemDto>(api.json).toDomain())
            HttpStatus.UNAUTHORIZED -> ItemResult.SessionExpired
            HttpStatus.FORBIDDEN -> ItemResult.Refused(r.apiErrorCode(api.json))
            HttpStatus.NOT_FOUND -> ItemResult.Unavailable
            else -> ItemResult.Transient(null).also { Reporter.error("GET item → ${r.status}", where = logTag) }
        }
    }
}
```

A body: `method = HttpMethod.Post; contentType(ContentType.Application.Json); setBody(dto)`. A query: `parameter("q", text)`.
Code that needs the `HttpClient` (a generated client) runs inside `api.exchange(onFailure) { server -> … }` and is created there.

NET-08 (a mark that keeps background calls from refreshing the session) is not in this version: there is no token refresh.
<!-- origin: arch-spec NET-08 -->

~~**NET-09** — This module exposes raw wire codes (`String?`) only; each feature maps them to its own vocabulary and declares its own
payload DTOs. The envelope is an example: replace it in the envelope DTO file and `ApiError.kt`, for instance with RFC 9457
`problem+json`. *Why:* a shared module that knows feature codes becomes the module every feature edits (DATA-24).~~
<!-- origin: arch-spec NET-09 -->

> **Project override** — NET-09 — 2026-12-25
> Rule: this module exposes raw wire codes (`String?`) only, read from problem details (`ProblemDto`); each feature maps them to its
> own vocabulary. Payload types come from the generated `:api-client` and stay in the data layer (`<Transport>XService` maps them).
> Reason: the server publishes its API description, so hand-written payload DTOs would only drift from it.

**PRJ-NET-02** — Every API request accepts problem details besides JSON (`ApiClient`). *Why:* the server answers 406, and does nothing,
when an endpoint without a body is called by a client that takes only JSON.
<!-- origin: project -->

**PRJ-NET-03** — Only GET and HEAD may be sent again by the HTTP client itself; `OkHttpConnections` turns that off for every other method.
*Why:* OkHttp repeats a request when a kept connection breaks, although the server may already have acted. The app then gets the second
answer ("0 images", "name taken") and never learns that one was lost, so PRJ-DATA-06 and 07 cannot work.
<!-- origin: project -->

**PRJ-NET-01** — Endpoints of the Magnest server are called through the classes generated in `:api-client`, created inside
`api.exchange(onFailure) { server -> LibraryApi(server.baseUrl, this)… }`. The description in `api-client/openapi/` is a copy and is
never edited; its README says where it comes from. A new tag is added to `apis` in `api-client/build.gradle.kts`. The tag "Items" does
not compile with this generator (a query parameter named `in`): its requests are written with `api.call` and use the generated models,
as in `ApiImageDetails`. A field that is `required` only since a later API than the oldest one the app accepts is listed under
`optionalFields` there, and the data layer says what its absence means. Generated models with a token in them are
mapped at once: their `toString()` holds it. *Why:* one contract with the server, and every rule of the shared client still applies.
<!-- origin: project -->

## 6. Logging

**NET-10** — Every HTTP log message is masked (`HttpLogMasking`: secret JSON fields, titles, descriptions and names, URL parameters, credential headers) before it
is split and reported. Add your backend's secret names to `HttpLogMasking.SECRET_FIELDS`, and URL
parameters that tell something about the user to `PRIVATE_PARAMETERS`. *Why:* reporters may forward debug output
(KERNEL-05); masking first means a split cannot hide half a secret.
<!-- origin: arch-spec NET-10 -->

**NET-11** — Long messages go through `HttpLogChunker` under the `HttpLogPolicy` read per message from
`HttpLogSettingsRepository`: one entry with a "truncated" hint by default, numbered parts up to `HttpLogLimit` when
`printFullBodies` is on. *Why:* Android's log drops what does not fit one entry (in bytes) and drops bursts; per-message reads
make a toggle apply to the next request.
<!-- origin: arch-spec NET-11 -->

**NET-12** — The policy is kept in the platform's plain preferences, survives sign-out and a server switch, and falls back to the
defaults on unknown values. *Why:* a device-local diagnostic switch, not a secret (KERNEL-17).
<!-- origin: arch-spec NET-12 -->

A diagnostics screen toggles it with `setPrintFullBodies` / `setLimit` and disables the controls while
`HttpLogSettingsRepository.isAvailable` is false (release).

## 7. Testing

- Services: the real `ApiClient` over Ktor's `MockEngine`, in `commonTest`. Copy `support/NetworkTestEnv.kt` from this module's tests.
  Cover every rung, a 2xx without a usable body, a dropped connection (throw `IOException` in the handler) and cancellation. Use
  the exact JSON your backend returns.
- Your own `ServerHeader`: the request to the server has it, a request to another host does not.
- Pure helpers (`HttpLogChunker`, `HttpLogMasking`, `Server`): table tests.

Run: `./gradlew :network:testAndroidHostTest`, and `:network:compileTestKotlinIosSimulatorArm64` for iOS.

## 8. Changing it

- New global behaviour = a new contribution to one of the seams, never an edit of `ServerHttpClientFactory`.
- No Compose and no edge to a UI module here: a share extension uses this module without the UI (KMP-03).
- Reading the server's address anywhere else than from `ServerProvider` is a bug, a constant in a test included.
