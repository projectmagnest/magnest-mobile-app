# Auth session — one token per server, sign-in seam (component: auth-session)

Recommended guidance (SHOULD) from `.arch-spec/spec/specs/recommended/auth-session.md` (`AUTH-*`). Module `:auth`
(`io.projectmagnest.auth`; no UI, no Compose, KMP-03). Host side: package `session` of `:shared`.

Contents: 1. Surface · 2. Signing in · 3. Storage · 4. When a session ends · 5. Host integration · 6. Testing · 7. Changing it

---

## 1. Surface

| Type | Role |
|---|---|
| `AuthManager` | the only way into the session: `authState`, `signIn(server, token, userId, userName)`, `signOut()`, `forget(serverId)` |
| `SessionOwner`, `AuthState.owner` | server and user, also after a session ended by itself; `null` after signing out. The key for everything kept per user |
| `AuthState` | `Initializing` · `Authenticated(serverId, userId, userName)` · `Unauthenticated(serverId, reason, endReason, userId)` |
| `SessionRevoker` | optional seam: tells the backend about a sign-out |
| `TokenVerdict` | seam: does this answer mean "the token is no longer valid"? `MagnestTokenVerdict`: only 401 with `auth.token-invalid` |
| `SessionShell` | the notice about an ended session; no UI |
| `SessionPolicy` | pure functions: destination, route, notice |

Internal: `DefaultAuthManager`, `BearerHeader`, `RejectedTokenObserver`, `SessionStore`, `SecureStore`. Features talk to their own
interactor, never to these (DATA-02).

**AUTH-01** — One source of truth: `authState`, for the current server. It carries no token; `SessionTokens.tokenFor(server)` is for this
module's network code only. *Why:* navigation and per-user caches derive from one flow; a state without a token cannot leak it.
<!-- origin: arch-spec AUTH-01 -->

## 2. Signing in

**AUTH-17** — Sign-in is a normal feature trio of the app. Its interactor obtains the token (form, browser, pairing code) and ends in
`authManager.signIn(server, token, userId)`; it navigates nowhere. Adding a server: sign in first, then make it the current one.
*Why:* the host leaves the sign-in screen when the session is live; with the token stored first, the switch shows no signed-out state.
<!-- origin: arch-spec AUTH-17 -->

```kotlin
when (val outcome = pairingService.redeem(server, code)) {
    is PairingResult.Success -> authManager.signIn(server, outcome.token, outcome.userId)
    …
}
```

The sign-in feature is `connect`. Its route is also in `launchRoutes` of
`shared/src/commonMain/kotlin/io/projectmagnest/shared/session/SessionHostConfig.kt`: it shows the connected server first and leaves
by itself.

**PRJ-AUTH-01** — The user signs in on the server's own page, in a browser tab inside the app: OAuth authorization code with PKCE
(`SignInAttempt`, `:connect`). The verifier and the state are kept in the `SecureStore` until the answer comes, because Android may end the app
while the browser is in front. The answer comes from outside, so it counts only with the state of the running attempt; another one is
dropped and the attempt goes on. *Why:* the app never sees the password, and any app can call the return address.
<!-- origin: project -->

**PRJ-AUTH-02** — The code goes out only after `ServerChecker.proves` succeeded again, through a client that logs no bodies, and the token
is kept only if the answer names the same identity key. *Why:* the network may have changed while the browser was open, and code plus
verifier are worth a token.
<!-- origin: project -->

**PRJ-AUTH-03** — `SignInReturnActivity` receives the return address, not `MainActivity`. *Why:* `MainActivity` would need the launch mode
`singleTask`, and opening the app from the launcher would then close the browser tab while the user fetches a password elsewhere.
<!-- origin: project -->

~~**AUTH-12** — `signOut()` is local-first: the contributed `SessionRevoker` gets a few attempts within a time limit (any answer below 500
is done), then the token is always wiped. Without a revoker, sign-out is local only.~~ *Why:* signing out offline must work.
<!-- origin: arch-spec AUTH-12 -->

> **Project override** — AUTH-12 — 2026-12-25
> Rule: as before, but only a success or a 401 is done; any other refusal is tried again and logged.
> Reason: the server answered 406 to a missing accepted type, and the token stayed valid while the app looked signed out.

```kotlin
@Inject
@ContributesIntoSet(AppScope::class)
class ServerSessionRevoker internal constructor(private val api: ApiClient) : SessionRevoker {
    override suspend fun revoke(): Boolean = api.exchange(onFailure = { false }) { server ->
        tokenHasEnded(AppTokenApi(server.baseUrl, this).revokeCurrentAppToken().status)
    }
}
```

## 3. Storage

**AUTH-02** — One encrypted entry per server id: AES-GCM under an Android Keystore key (`KeystoreSecureStore`), the Keychain on iOS
(`KeychainSecureStore`). Unreadable → "no session". The first access of a new iOS installation empties the store. *Why:* a long-lived
token is as good as a password; a lost key must mean "sign in again"; the Keychain outlives a deleted app.
<!-- origin: arch-spec AUTH-02 -->

**AUTH-03** — Never in a backup or a device transfer: `KeystoreSecureStore.PREFS_FILE_NAME` is excluded inside the marker blocks of
`androidApp/src/main/res/xml/backup_rules.xml` and `androidApp/src/main/res/xml/data_extraction_rules.xml`; the Keychain entries are
"this device only". Rename the file → update both XML files. *Why:* a restored copy cannot be decrypted.
<!-- origin: arch-spec AUTH-03 -->

**AUTH-04** — A stored token means signed in, without asking the server; `Initializing` ends when the store is read (part of
`StartupReadiness`), and requests sent before that wait for the token. *Why:* the app opens offline; a request without the token would
look like an ended session.
<!-- origin: arch-spec AUTH-04 -->

## 4. When a session ends

**AUTH-06** — `RejectedTokenObserver` reads the token from the refused **request**; `DefaultAuthManager` ends the session only if it is still
the live one of the same server. *Why:* a late 401 for an old token must not end a newer session, and ten refusals end it once.
<!-- origin: arch-spec AUTH-06 -->

**AUTH-07** — Only `TokenVerdict` ends a session, and only on a definitive answer: a 401 with a known code. A bare 401, 403, 5xx, timeout
and no connection keep it. *Why:* DATA-17 — never a false sign-out; proxies and captive portals answer 401 too.
<!-- origin: arch-spec AUTH-07 -->

There is no token refresh in this version; AUTH-05, AUTH-08 … AUTH-11 and AUTH-16 are reserved.

In `DefaultAuthManager` every change runs under the mutex and in NonCancellable, store first, memory second. No network call runs while
the lock is held.

## 5. Host integration

**AUTH-13** — `SessionHostExtension` combines the session state with the back stack and applies `SessionPolicy.route`; re-rooting closes the
menu and clears a screen banner. `SessionHostConfig.onEnded` chooses what an **ended** session does: `EndedSessionBehavior.GoToSignIn` re-roots,
`EndedSessionBehavior.KeepContent` leaves the user in the cached content and gives the notice a retry action that opens sign-in. *Why:* a one-shot event
delivered to a dead activity is lost; whether content may outlive the session is the product's decision.
<!-- origin: arch-spec AUTH-13 -->

With `EndedSessionBehavior.KeepContent`, also show a permanent way back in where the app shows the account: `authState` is
`Unauthenticated` with `isEnded == true`, also after a restart, when there is no notice.

**AUTH-14** — `SessionPolicy.noticeFor` raises a notice only when a live session of the same server ends, preferring the precise
`SessionEndReason`; silent for sign-out and launch. Rendered in the outermost banner layer (`order = 10`), cleared by any later change.
*Why:* explain an unexpected end without nagging on every signed-out launch.
<!-- origin: arch-spec AUTH-14 -->

**AUTH-15** — Features swallow their `SessionExpired` rung (stop loading, show nothing, no navigation). *Why:* the host is already
reacting (DATA-18).
<!-- origin: arch-spec AUTH-15 -->

> **Project override** — AUTH-13 — 2026-12-25
> Rule: the app uses `EndedSessionBehavior.KeepContent`. There is no notice with a retry action; `HostBanner` (`:shared` `message/`) shows "Sign in
> again" for as long as `isEnded` holds, and opens `ConnectRoutes.SIGN_IN_AGAIN`, which goes straight to the server's page.
> Reason: MOB-CONN-9: the library stays usable, and a notice that can be closed is no way back.

A launch screen lists its route in `SessionHostConfig.launchRoutes`; otherwise the session re-roots away from it.

## 6. Testing

- `AuthTestEnv` wires the real `DefaultAuthManager` over `InMemorySecureStore` and `FakeServerProvider`; a second env over the same `disk`
  is an app restart; `disk.gate` holds the first read back.
- `SessionHttpTest` drives the observer with real responses of a `MockEngine`: add your backend's exact bodies there.
- Keystore cryptography needs a device: `./gradlew :auth:connectedAndroidDeviceTest`, not in the default gate (TEST-05). The Keychain has
  no automated test; check it by hand on an iPhone when `KeychainSecureStore` changes.

Run: `./gradlew :auth:testAndroidHostTest`.

## 7. Changing it

- The server's contract lives in `MagnestTokenVerdict` and `BearerHeader`. `SessionEndReason` is unused: the server gives no reason.
- An iOS app extension reads the session with `KeychainConfig(accessGroup, defaultsSuite)`.
- Never: log a token or put it into a state; end a session on a transient failure; keep the token of a server the user removed (call
  `forget`).
