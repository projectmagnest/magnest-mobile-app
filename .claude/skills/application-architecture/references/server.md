# Server — addresses and identity (project module)

Module `:server`, package `io.projectmagnest.server`; no UI, no Compose (KMP-03). It is the `ServerProvider` and the `ServerGate` of
`:network`. Stories: MOB-CONN-1 to 6 and 8 in the product documentation.

Contents: 1. Surface · 2. Rules · 3. Testing · 4. Changing it

---

## 1. Surface

| Need | Use |
|---|---|
| what is at a typed address | `ServerChecker.check(text)` → `ServerCheck` (`Ready` or the reason why not) |
| where the app stands | `ServerManager.connection`: `Starting` · `NoServer` · `Checking` · `Connected` · `Unreachable` with every attempt |
| the addresses in order | `ServerManager.addresses` |
| make a server the app's server | sign in with `AuthManager.signIn` first, then `ServerManager.connect(address, identityKey)` |
| the user pressed "Try again" | `ServerManager.tryAgain()` |
| may the app reach the home network | `HomeNetworkAccess.isAllowed`; `refresh()` after asking the user |
| home, Tailscale or internet | `AddressKind` (in `:network`, where the rule about plain HTTP is enforced) |

Internal: `DefaultServerManager` (the rounds and the gate), `ServerProbe` (the two public questions), `ServerStore` (in the
`SecureStore` of `:auth`), `SignatureVerifier` (Tink on Android), `CertificateProblems`,
`HomeNetworkGuard` with `NameLookup` (which addresses the phone would block).

## 2. Rules

**PRJ-SRV-01** — No request to the server passes before the server proved its identity at that address in the network the phone is in
now. `ServerHttpClientFactory` runs every such request inside `ServerGate.whileProven`, and reads the token only there. The proof ends
with every change of the network, the address or the server, and the requests that relied on it end with it. *Why:* in another network
the same address can be another device; a check made once would hand it the token.
<!-- origin: project -->

**PRJ-SRV-02** — The proof is a signature over a fresh random value, checked with the **pinned** key. The key in the answer is never
used. *Why:* anybody can repeat a public key.
<!-- origin: project -->

**PRJ-SRV-03** — `Server.id` is the identity key. *Why:* all addresses of one server then share one session and one image cache
(KMP-04), and another server at a known address shares nothing.
<!-- origin: project -->

**PRJ-SRV-04** — Plain HTTP only where `AddressKind.allowsHttp`; decided by the text of the host and enforced in
`ServerHttpClientFactory` for every client, request and redirect. The platform's own block is off, so no HTTP client is ever created
elsewhere. *Why:* users' addresses are unknown when the app is built, so the platform's configuration cannot name them.
<!-- origin: project -->

**PRJ-SRV-05** — A refused certificate ends the check. It never falls back to plain HTTP, and nothing in the app can ignore it. *Why:*
a fallback would turn the attack a certificate protects from into a working connection.
<!-- origin: project -->

**PRJ-SRV-06** — Whatever makes a new round necessary goes through the one `collectLatest` of `DefaultServerManager`. A round first ends
the proof, then drops all connections (`HttpConnections.dropAll`), then tries the addresses in order, 2 seconds each. *Why:* a newer
round cancels an older one, so no stale answer wins; a connection of the old network hangs instead of failing.
<!-- origin: project -->

**PRJ-SRV-09** — A new round follows every change of the network, every return of the app to the front, `tryAgain`, and a request without an
answer (`ServerGate.onNoAnswer`, called by `ServerHttpClientFactory` only) when the server does not answer a quiet question either. While no
address works and the app is in front, it tries again after 3 seconds, then twice as long each time, up to a minute, without changing the
state. While the server is connected, the return to the front only asks it quietly: the proof stays, and so does everything that runs on it.
*Why:* nothing announces that a server restarted, and one failed request must not end all the others (MOB-CONN-8).
<!-- origin: project -->

**PRJ-SRV-10** — `awaitLoaded` returns only when `current` and `connection` both hold what was stored. *Why:* "no server" for a moment reads as
"signed out", and what belongs to the user is then deleted from the phone.
<!-- origin: project -->

**PRJ-SRV-11** — A screen that shows content of the server loads it again whenever the server is reached again, the app returns to
the front, or this phone's own uploads have arrived (`ServerContact.times` of `:content`; a paged list leaves this to `LiveList`) and passes that number to `MagnestRemoteImage(retryKey = …)`. It does not report a lost server: the host does. *Why:*
one message for one cause, and no screen that waits for a tap.
<!-- origin: project -->

**PRJ-SRV-12** — "Tailscale is off" is an address failure of its own (`TailscaleOff`): a Tailscale address gave no answer and the phone has no
Tailscale address in any VPN (`LinkStatus.vpnAddresses`). Getting it back goes through `Tailscale` only (`help`: waiting, needs the user); the
entry points of the Tailscale app are in `AndroidTailscaleApp`. Nothing waits for an answer of that app: a new VPN is a change of the network,
and that starts a round. *Why:* Tailscale answers no caller, and another VPN is no Tailscale (MOB-CONN-7).
<!-- origin: project -->

**PRJ-SRV-13** — The addresses change only through `ServerManager.add`, `remove` and `move`. `add` takes the identity key the caller saw proven and
refuses another server; the last address cannot be removed; a call that changes nothing starts no round. Why an address before the one in use
was passed over is in `Connected.skipped`. *Why:* an address of another server would never be used, and a needless round ends running requests
(MOB-CONN-5, 6).
<!-- origin: project -->

**PRJ-SRV-14** — "Change server" asks the user. Then it ends the session (the server has to hear of it while the app still knows it), forgets
the session and last the server, and cannot be cancelled any more. *Why:* the host leaves the settings as soon as the session has ended, which cancels their ViewModel.
<!-- origin: project -->

**PRJ-SRV-15** — What a server can do is asked of `ServerVersion.api` only: the last version it said, asked for again after every proof of its
identity and on every return to the front, and kept for the time without a connection. A screen does not compare versions; it reads a
yes-or-no of its infra module (`ContentSession.knowsSections`). As long as it is "no", nothing of the feature is shown or requested.
*Why:* a home server is updated at any time, and the app has to work with the one it finds.
<!-- origin: project -->

**PRJ-SRV-07** — Talking to a server that is not trusted yet uses a client from `ServerHttpClientFactory.createUntrusted`: no token, no
redirect. *Why:* the ordinary client waits for a proof that only this conversation can bring.
<!-- origin: project -->

**PRJ-SRV-08** — Every place that opens a connection to a server address asks `HomeNetworkGuard.blocks` first and reports a blocked address
as its own outcome (`HomeNetworkNotAllowed`), never as "no answer". The screen `ConnectRoutes.homeNetwork(address)` explains, asks once and
returns when access is allowed. *Why:* without Android's permission a connection to a home address does not fail, it runs into its
time-out, and the user would look for the fault at the server.
<!-- origin: project -->

A secret that is sent before the server is the app's server (the sign-in code) is preceded by `ServerChecker.proves`.

## 3. Testing

- `DefaultServerManagerTest`, `DefaultServerCheckerTest` — over `FakeNetwork`, which says what answers at which address.
- `DefaultServerVersionTest` — an update of the server under a connected app, and the time without a connection.
- `ServerTrustTest` and `OkHttpConnectionsTest` in `:network` — the gate and the HTTP rule in the clients; dropping real sockets.
- `./gradlew :server:connectedAndroidDeviceTest` — the signature check on a device; run it on the oldest supported Android.

## 4. Changing it

- iOS compiles but connects to no server: its `SignatureVerifier` refuses every signature until a real one exists.
- The oldest API the app accepts is in `DefaultServerChecker`.
