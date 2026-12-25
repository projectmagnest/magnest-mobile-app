# Recommended: auth-session — one long-lived token per server, sign-in seam (AUTH)

Tier: **Recommended** (component `auth-session`, depends on `network`). SHOULD / MAY guidance with a *why*.
No parameters of its own: the server comes from `network`'s `ServerProvider`.

Related: KMP-03 (works without the UI), KMP-04 (data of one server never under another), ADR-0008 (one place attaches
credentials), `../60-data-and-errors.md` DATA-17 … DATA-19 (ambiguous failures, host-owned outcomes).

## When to use

- The backend issues **one long-lived token** (a device token, a personal access token) that is valid until it expires or is
  revoked, and the app must stay signed in across restarts.
- How the user signs in is the app's own matter: a form, the system browser, a pairing code.

## When not to

- The backend issues short-lived access tokens with a **refresh token**. That needs a single-flight refresh, which this version
  does not have (AUTH-05, AUTH-08 … AUTH-11); take it from the Android-only edition or an OIDC library.
- An SDK owns the tokens: keep the rules about definitive refusals, host-owned navigation and backup exclusion; drop the manager.
- No sign-in at all.

## What it adds

`:auth` (`{{ROOT_PACKAGE}}.auth`, no UI, no Compose): `AuthManager` / `AuthState` / `SessionEndReason`, `SessionRevoker` (an
optional seam), `TokenVerdict` (the backend's "token no longer valid"), `BearerHeader` and `RejectedTokenObserver` contributed to
`:network`, `SecureStore` with a Keystore and a Keychain implementation, `SessionShell` + `SessionPolicy`. In `:shared`:
`session/SessionHostExtension`, `SessionHostConfig` (the sign-in route, what an ended session does) and a **placeholder** sign-in
screen that takes a token as text. In `:androidApp`: the session file's exclusions in the backup rule files.

---

## 1. Session model

**AUTH-01** — The session SHOULD have one source of truth, `AuthManager.authState: StateFlow<AuthState>` (`Initializing` ·
`Authenticated(serverId, userId?)` · `Unauthenticated(serverId?, reason, endReason?, userId?)`), for the **current** server. The
state carries no token; only the module's own network code can ask for one, and only for a named server.
*Why:* every consumer (host navigation, caches keyed by user) derives from one flow; a state without a token cannot leak one into
a log or a screen; asking by server makes "the wrong server's token" impossible to express (KMP-04).

**AUTH-02** — The token SHOULD be stored encrypted by the platform, one entry per server id: AES-GCM under an Android Keystore key in
a dedicated preferences file, and the iOS Keychain. Anything that cannot be read degrades to "no session" (KERNEL-17).
`EncryptedSharedPreferences` is not used. On iOS, the first access of a new installation empties the store.
*Why:* a long-lived token is as good as a password; a Keystore key never leaves the device; a lost key must read as "sign in again",
never as a crash loop; the Keychain outlives a deleted app, and a reinstalled app must not be signed in by surprise.

**AUTH-03** — The stored session SHOULD be excluded from backup **and** device transfer on both platforms: on Android through both
backup rule files, next to a comment naming the store that writes the file; on iOS through a "this device only" accessibility
class.
*Why:* restored onto another device, Keystore-encrypted data can never be decrypted; and one token must not sign in two devices.

**AUTH-04** — A stored token SHOULD mean "signed in" at launch, without waiting for the server. `Initializing` lasts only until the
store is read, and a request sent in that moment waits for the token.
*Why:* the app must open offline and at once with its cached content; whether the token is still valid shows with the first request,
and AUTH-07 handles the answer. A request that went out without the token would come back as a 401 and look like an ended session.

## 2. End of a session

**AUTH-05**, **AUTH-08** … **AUTH-11** — *not in this version.* Single-flight refresh, the authenticator's retry, the separate
client for refresh, the activity-gated keep-alive and activity stamping all serve short-lived tokens. The IDs stay reserved for a
session **with** refresh.
*Why:* a single long-lived token has nothing to refresh, and unused refresh code is the part of a session most likely to break it.

**AUTH-06** — A refusal SHOULD end the session only if the request carried the token that is live **now**, on the same server. The
token is read from the request that was refused, not from the session.
*Why:* a slow request sent before a new sign-in answers 401 for the old token; ending the new session for it would sign the user out
seconds after signing in. The same check makes ten refusals at once end the session once.

**AUTH-07** — Only a **definitive** "this token is no longer valid" SHOULD end a session: by default a 401 whose body carries one of
the backend's known codes (`TokenVerdict`). A 401 without such a body, a 403, a 5xx, a timeout or no connection keep it.
*Why:* DATA-17 — a false sign-out is the most expensive bug this layer can produce, and a bare 401 also comes from a proxy or a
hotel Wi-Fi in front of the server.

**AUTH-12** — Sign-out SHOULD be local-first: a best-effort remote revoke with a few retries and a time limit (any answer below 500
counts as done), then **always** the local wipe. A refusal of the token during sign-out is not reported as an ended session.
*Why:* a user who taps "sign out" offline must be signed out; a revoke that cannot reach the server must not keep the token on
the device.

## 3. Host integration

**AUTH-13** — Navigation SHOULD follow the session **state**, not events: the host extension combines `AuthManager.authState` with
the back stack and applies `SessionPolicy.route`, closing the menu and clearing screen banners when it re-roots (UI-25). The app
chooses what an **ended** session does (`EndedSessionBehavior`): sign-in becomes the new root, or the cached content stays and the
notice offers to sign in again. No session and an explicit sign-out always lead to sign-in.
*Why:* a one-shot "go to sign-in" event delivered to a dead activity is lost, state is re-evaluated after recreation and process
restore. Whether content may outlive the session is a product decision: right for an offline photo library, wrong on a shared till.

**AUTH-14** — A notice SHOULD be raised only when a **live** session ends, choosing the backend's precise `SessionEndReason` over the
coarse reason, silent for an explicit sign-out and a launch; it is shown in the outermost host banner layer and cleared by the next
session and by a server switch.
*Why:* the user needs to know why they are suddenly signed out, but not every time they open the app signed out.

**AUTH-15** — Features SHOULD swallow their `SessionExpired` rung (stop spinners, show nothing) and never navigate on it (DATA-18).
*Why:* the host is already reacting; two reactions produce double navigation and duplicate banners.

**AUTH-16** — *not in this version.* It described the shipped email + password screen; sign-in now belongs to the app. The parts that
stay true for any sign-in feature are KERNEL-05 (no secrets in published state) and DATA-17 (keep the input on an ambiguous failure).

**AUTH-17** — Sign-in SHOULD be an ordinary feature of the app that ends in `AuthManager.signIn(server, token, userId)`. It navigates
nowhere itself. An app that adds a server signs in **before** it makes the server the current one.
*Why:* backends differ most in how a token is obtained, so the template must not guess; the session state already decides where the
user goes; and with the token stored first, the switch finds a live session instead of showing sign-in in between.

---

## Adapting this to your app

- **Do first:** replace the placeholder. Write the sign-in feature trio, register it in `registerFeatures()`, point
  `SessionHostConfig.signInRoute` to it, delete `PlaceholderSignIn.kt` and its two strings.
- **Example contract — adapt in code:** `ExampleTokenVerdict` (the codes and where the precise reason lives), `SessionEndReason`,
  `BearerHeader` (a cookie or another header).
- **Sign-out on the server:** contribute a `SessionRevoker`. Without one, sign-out only wipes the device.
- **Launch screen:** wait for `StartupReadiness` (the stored session is part of it), then `navigateAsRoot`. List its route in
  `SessionHostConfig.launchRoutes`, or the session takes the user away from it.
- **A second entry point** (a share extension, a widget, a worker): read `authState` and call services as usual; nothing here needs a
  screen (KMP-03). An iOS extension also needs `KeychainConfig` with the shared access group and App Group.
- **Caches:** an ended session keeps its `userId`, so cached content can stay under its owner. When a **different** user signs in,
  clear or re-key what is cached.
- **Keep:** the check against the token the request carried, definitive-only session end, platform encryption, backup exclusions,
  state-driven host navigation.
