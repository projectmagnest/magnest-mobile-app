# Connectivity — can we reach the backend? (component: connectivity)

Recommended guidance (SHOULD) from `.arch-spec/spec/specs/recommended/connectivity.md` (`CONN-*`). Module `:connectivity`
(`io.projectmagnest.connectivity`; no UI, no Compose, KMP-03; asks `:network` for the current server). Optional banner layer:
`ConnectivityBannerExtension` in the `connectivity` package of `:shared`.

Contents: 1. Surface · 2. Rules · 3. Using it · 4. Testing · 5. Changing it

---

## 1. Surface

| Type | Role |
|---|---|
| `NetworkStateWatch` | `networkState: StateFlow<NetworkState>`, `getCurrentNetworkState()`, `flush()` |
| `NetworkState` | `UNKNOWN` · `ONLINE` · `SERVER_UNREACHABLE` · `OFFLINE` |
| `ConnectivityBannerController` | host banner as state (`banner`, `retrying`), `onRetry()`, `onDismiss()` |
| `ConnectivityBannerPolicy` | pure banner transitions |
| `ConnectivityConfig` | the health path, provided in `ConnectivityBindings` |

Internal: `ConnectivityMonitor` (`LinkStatus`: connected + a fingerprint of the path; `AndroidConnectivityMonitor`,
`IosConnectivityMonitor`), `ServerHealthProbe` (`HttpServerHealthProbe` on `@ConnectivityEngine`, 5 s), `NetworkStateResolver` (pure),
`DefaultNetworkStateWatch` (the driver on `@ConnectivityScope`), `ForegroundReprobe` (start-up task).

## 2. Rules

**CONN-01** — One `NetworkStateWatch` combines the platform link (`ConnectivityManager`, `NWPathMonitor`) with a health probe of
the current server; consumers inject it, nobody else probes. Every change of the path is a new probe: another network, another
address, a VPN on or off. "Linked" means some network is up, not "has internet". *Why:* a link is not a reachable server (captive
portals, DNS, a down backend); one watch = one answer and one probe at a time; a home server behind a VPN works without internet.
<!-- origin: arch-spec CONN-01 -->

**CONN-02** — The probe asks the server selected at that moment, on its own client: unauthenticated, seconds-long timeouts, no
redirects; any 2xx is reachable, anything else or any IO failure is not. No server → no probe, `UNKNOWN`. Another server → the old
answer is dropped. *Why:* a probe tied to the session reports "offline" when a token expires, and a token must not reach a server
that was only typed in (ADR-0008); a followed redirect makes a captive portal look healthy.
<!-- origin: arch-spec CONN-02 -->

**CONN-03** — (link, probe answer) → state is the pure `NetworkStateResolver`, tested as a full table; no link for half
a second → `OFFLINE`, no probe. *Why:* every combination is a checked case; probing without a link is a guaranteed timeout; the
gap between two networks is not an outage.
<!-- origin: arch-spec CONN-03 -->

**CONN-04** — Link changes, server changes and `flush()` go through one `collectLatest` (a newer trigger cancels the probe in
flight); the state moves only on the offline short-circuit, a server switch or a completed probe. *Why:* no stale answer after a
fresh one, and `flush()` keeps the current value until the new answer (no flicker through `UNKNOWN`).
<!-- origin: arch-spec CONN-04 -->

**CONN-05** — `flush()` is conflated and there is no polling; `ForegroundReprobe` asks once when the app returns to the
foreground. *Why:* the platform reports link changes and the user asks for a re-probe; a timer drains battery and hits the backend
from every idle device; a server that came back is no link change.
<!-- origin: arch-spec CONN-05 -->

**CONN-06** — Banner rules (`ConnectivityBannerPolicy`): *Offline* on entering a problem (`OFFLINE`,
`SERVER_UNREACHABLE`); *Restored* only when leaving it for `ONLINE`; clear when leaving it for `UNKNOWN`; a banner
the user closed stays closed while the problem lasts. *Why:* no nagging after a dismissal, no false "restored".
<!-- origin: arch-spec CONN-06 -->

**CONN-07** — The banner is optional; it is a host layer (`order = 30`): below session and access notices, above screen banners.
*Offline* has retry + close and no timeout; *Restored* has no close and times out; retry re-probes once and spins
at least `ConnectivityBannerController.MIN_RETRY_SPIN_MILLIS`. *Why:* connectivity is host-level (UI-26); a
retry that visibly does nothing reads as broken.
<!-- origin: arch-spec CONN-07 -->

**CONN-08** — Code that decides before a call (skip a best-effort remote call when clearly offline) may read
`getCurrentNetworkState()`; it never replaces classifying the call's own result. *Why:* the watch is advisory
and lags by up to one probe.
<!-- origin: arch-spec CONN-08 -->

## 3. Using it

- A screen never shows its own offline banner; the host layer does. A screen MAY disable a "send" button while
  `networkState` is `OFFLINE` — through its interactor (DATA-02), not by injecting the watch into the ViewModel.
- Retry on a failed request is the feature's own `Transient` path; the banner's retry is only a re-probe.
- `ForegroundReprobe` starts the watch at app start. A second entry point that runs no start-up tasks gets the first probe when
  it injects `NetworkStateWatch`.
- Texts: `shared/src/commonMain/composeResources/values/connectivity_strings.xml`.

## 4. Testing

- `NetworkStateResolverTest` — the whole table.
- `DefaultNetworkStateWatchTest` — fakes `FakeConnectivityMonitor` and `FakeServerHealthProbe`: flush keeps the value until the
  answer, a burst costs one probe, a newer trigger cancels the probe in flight, a server switch forgets the old answer, a path
  change (VPN) probes again.
- `HttpServerHealthProbeTest` — Ktor's `MockEngine`: path relative to the server address, no credentials, redirect, 503, timeout.
- `ConnectivityBannerTest` — the policy table and the controller (closed stays closed, retry spin).
- On a device: airplane mode on and off, a VPN on and off, the server stopped and started. The two platform monitors have no unit
  test, so check them there after changing them.

Run: `./gradlew :connectivity:testAndroidHostTest`.

## 5. Changing it

- Health path: `render.py rerender HEALTH_PATH`, or edit `ConnectivityBindings`.
- No banner: delete `ConnectivityBannerExtension.kt` and `connectivity_strings.xml` in `:shared`.
- A degraded state (metered, cellular-only) = a new `NetworkState` value, a new column in the resolver table, a
  decision in the banner policy table.
- Keep: one watch, the unauthenticated probe client, pure resolver and policy, `collectLatest`, no polling.
