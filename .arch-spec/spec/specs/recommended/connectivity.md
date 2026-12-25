# Recommended: connectivity — can we reach the backend? (CONN)

Tier: **Recommended** (component `connectivity`, depends on `network` for the current server). SHOULD / MAY guidance.
Placeholder: `{{HEALTH_PATH}}`. Related: KMP-03 (works without the UI), KMP-04 (data of one server never under another), ADR-0008
(separate HTTP clients per concern).

## When to use

- Users work where the network comes and goes (field work, transit, large buildings) and should be told
  before an action fails, not after.
- The backend has (or can get) a cheap unauthenticated health endpoint.

## When not to

- Fully offline-first apps with background sync — they need a sync-status model, not a banner.
- No backend, or no health endpoint and no way to add one (an OS-only "online" signal lies behind captive
  portals; the component would then only report link state).

## What it adds

`:connectivity` (`{{ROOT_PACKAGE}}.connectivity`; no UI, no Compose): `NetworkState`, `NetworkStateWatch` +
`DefaultNetworkStateWatch`, `ConnectivityMonitor` (one implementation per platform), `ServerHealthProbe` on its own HTTP
engine (`@ConnectivityEngine`), the pure `NetworkStateResolver`, `ConnectivityConfig` (the health path), `ForegroundReprobe`, and
the banner logic `ConnectivityBannerPolicy` + `ConnectivityBannerController`. In `:shared`: `connectivity/ConnectivityBannerExtension`
and `composeResources/values/connectivity_strings.xml`, both optional (CONN-07).

---

**CONN-01** — The app SHOULD have one `NetworkStateWatch` singleton — `UNKNOWN` · `ONLINE` · `SERVER_UNREACHABLE` ·
`OFFLINE` — combining the platform's link state with a health probe of the current server; consumers inject it, nobody else
probes. It lives in a module without Compose, so a second entry point (a share extension, a background worker) reads the same
answer. The link comes from the platform's own reporter: `ConnectivityManager` callbacks on Android, `NWPathMonitor` on iOS.
- A link change is **any** change of the path to the server, not only "gone" and "back": another network, another address, a
  VPN turned on or off. Each one SHOULD trigger a new probe without an app restart. On Android a VPN needs its own callback:
  one that carries only some routes does not become the default network.
- "Linked" means *some* network is up. It SHOULD NOT require a working internet connection.
*Why:* "Wi-Fi is up" is not "the server answers" (captive portals, DNS, a down backend); one watch means one answer for every
screen and one probe at a time. A server in a home or company network is often reachable only through a VPN, or without any
internet at all: a check for "internet" would call that offline.

**CONN-02** — The probe SHOULD ask the server that is selected **at that moment**, through its own client: unauthenticated,
short timeouts (seconds), no redirects, no request headers of the app, `GET <server address><health path>`; any 2xx is reachable,
anything else (and any IO failure) is not. No server selected means no probe and `UNKNOWN`. Selecting another server drops the
old answer and probes again.
*Why:* a probe that depends on session state reports "offline" when the token expired, and a token must never travel to a server
that was only just typed in; a slow probe is already an answer (ADR-0008). Following redirects would call a captive portal's
login page a healthy server. An answer about one server says nothing about the next (KMP-04).

**CONN-03** — The mapping SHOULD be a pure function of (link, probe answer), tested as a full truth table; no
link → `OFFLINE` without a probe, as soon as it lasted half a second.
*Why:* the decision is the contract; a pure table makes every combination a checked case, and skipping the probe
without a link saves a guaranteed timeout. Switching networks or turning a VPN off leaves a gap of milliseconds; reporting it
would flash "offline" and "restored" for nothing.

**CONN-04** — Triggers (link change, server change, `flush()`) SHOULD go through one `collectLatest`, so a newer trigger
cancels a probe in flight; the state only moves on the offline short-circuit, a switch to another server or a **completed**
probe.
*Why:* a stale probe answer must not land after a fresh one; never resetting on a trigger is what lets `flush()`
keep the current value until the new answer (no flicker through `UNKNOWN`).

**CONN-05** — `flush()` SHOULD be conflated (a burst costs one probe) and there SHOULD be no periodic polling. One probe when the
app returns to the foreground replaces it.
*Why:* the platform reports link changes; the user asks for a re-probe; a timer drains battery and hits the backend
from every idle device. A server that came back is no link change, and in the background the app may have been paused: without
the probe on return the user would see an answer that is hours old.

**CONN-06** — The banner rules SHOULD be pure and tested: show *Offline* on **entering** a problem state
(`OFFLINE` or `SERVER_UNREACHABLE`), *Restored* only when leaving it for `ONLINE`, clear when leaving it for
`UNKNOWN`, and keep a banner the user closed closed while the problem lasts.
*Why:* re-raising on every problem emission nags a user who already dismissed it; announcing "restored" for an
unknown state is a lie.

**CONN-07** — The banner is optional: the watch works without it. If the app shows one, it SHOULD be rendered by a host extension layer (below session and access notices, above
screen banners); *Offline* carries retry + close and does not time out, *Restored* has no close and times out;
retry re-probes once and spins a minimum time.
*Why:* connectivity is host-level — a per-screen banner duplicates and disappears on navigation; priority by
layer needs no arbitration (UI-26); a retry that visibly does nothing for a fast unchanged answer reads as broken.

**CONN-08** — Code that must decide *before* a call (skip a best-effort remote revoke, defer a sync) MAY read
`getCurrentNetworkState()`; it SHOULD NOT replace classifying the call's own result.
*Why:* the watch is advisory and lags reality by up to one probe; the call's own outcome is authoritative.

---

## Adapting this to your app

- **Health path:** `{{HEALTH_PATH}}`, relative to the server address, is rendered into `ConnectivityBindings`; re-render with
  `render.py rerender HEALTH_PATH`. The server address is a runtime value of `network`; nothing is configured here.
- **No banner:** delete `connectivity/ConnectivityBannerExtension.kt` and `connectivity_strings.xml` in `:shared`. Nothing else
  refers to them.
- **A server that sleeps or restarts often:** call `flush()` from the action that needs it (pull to refresh, a retry button).
- **Degraded states:** an app that must warn on metered or cellular-only links adds a state and a column to the
  resolver's table; keep the table test exhaustive.
- **Copy and style:** the banner texts live in `shared/src/commonMain/composeResources/values/connectivity_strings.xml`.
- **Keep:** one watch, own unauthenticated probe client, pure resolver + pure banner policy, `collectLatest`
  supersession, no polling.
