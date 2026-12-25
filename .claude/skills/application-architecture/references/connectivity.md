# Connectivity — changes of the phone's network (component: connectivity)

Started from `.arch-spec/spec/specs/recommended/connectivity.md` (`CONN-*`). Module `:connectivity` (`io.projectmagnest.connectivity`; no
UI, no Compose, KMP-03). Whether the server can be reached is decided in `:server`, see [server.md](server.md).

**PRJ-CONN-01** — `LinkStatus.vpnAddresses` holds the phone's own addresses inside its VPNs, `null` where the platform does not say (iOS). It is
for telling VPNs apart, never for deciding whether something is reachable. *Why:* CONN-01: only the server's answer decides that.
<!-- origin: project -->

**PRJ-CONN-02** — `LinkStatus.onWifi` says that traffic goes over Wi-Fi or a cable and not over mobile data, also below a VPN. It is for
costs ("Wi-Fi only"), never for deciding whether the server is at home. *Why:* any Wi-Fi counts, and a home server can be far away.
<!-- origin: project -->

## 1. Surface

`ConnectivityMonitor.linkStatus`: the current `LinkStatus` first, then every change. `connected` means that some network is up, not "has
internet"; `fingerprint` changes with the network and with a VPN. Implementations: `AndroidConnectivityMonitor`, `IosConnectivityMonitor`.

## 2. Rules

~~**CONN-01** — One watch combines the platform link with a health probe of the current server.~~
<!-- origin: arch-spec CONN-01 -->

> **Project override** — CONN-01 — 2026-12-25
> Rule: this module reports the link only. `ServerManager.connection` in `:server` is the one answer to "can the server be reached";
> nobody else probes. Every change of the path is a new round there.
> Reason: a health check without a proof of identity calls a stranger's device healthy (PRJ-SRV-01), and there are several addresses.

~~CONN-02~~ — removed 2026-12-25: the health probe is replaced by the identity proof (PRJ-SRV-02, PRJ-SRV-07).
<!-- origin: arch-spec CONN-02 -->

~~CONN-03~~ — removed 2026-12-25: `ServerConnection` replaces the state table; half a second without a link still counts as no change.
<!-- origin: arch-spec CONN-03 -->

~~CONN-04~~ — removed 2026-12-25: replaced by PRJ-SRV-06, which keeps the one `collectLatest`.
<!-- origin: arch-spec CONN-04 -->

~~CONN-05~~ — removed 2026-12-25: a server that restarts is no change of the network, and the product wants the app to notice it.
<!-- origin: arch-spec CONN-05 -->

~~CONN-06~~ — removed 2026-12-25: the banner showed "offline" and "restored" only; the product's messages say what to do.
<!-- origin: arch-spec CONN-06 -->

~~CONN-07~~ — removed 2026-12-25: messages about the server are inline banners (UI-26 override in the compose-ui skill).
<!-- origin: arch-spec CONN-07 -->

~~CONN-08~~ — removed 2026-12-25: there is no advisory state to read; a call without a proven server fails at once.
<!-- origin: arch-spec CONN-08 -->

## 3. Testing

The platform monitors have no unit test. After changing them, check on a device: airplane mode, Wi-Fi to mobile data, a VPN on and off.
