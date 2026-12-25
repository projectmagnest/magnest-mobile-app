# ADR-0008 — Separate, qualified HTTP clients per concern

Status: accepted, amended in 0.3.0 (one factory, no refresh client) · Area: DI-10, DI-12 / Recommended `network`, `auth-session`, `connectivity`, `images`

## Context

One shared HTTP client for everything would make a health probe depend on session state, report a refused image as if the API
had refused the user, and force one timeout and logging policy on calls with very different needs. Fully separate clients
repeat, in every module, the part that must never differ: which host may see the credentials.

## Decision

Each concern owns its own client in its own module, wrapped in a class with a name (`ApiClient`), and **all clients come from
`ServerHttpClientFactory`** of `:network`:

| Client | Owner | On top of the factory | Why separate |
|---|---|---|---|
| API client | `network` (`ApiClient`) | JSON, observers, the binding of a call to one server, body logging | every business endpoint |
| image client | `images` | header logging only | a refused image is a placeholder, not a session event |
| health probe | `connectivity` (not ported yet) | short timeouts | its verdict must not depend on the session |

The factory gives each the platform's one engine, the credentials rule (current server's origin only, checked on every hop) and
masked debug logging. One shared `Json` is provided once.

## Consequences

- Timeouts, observers and log level differ per concern; the credentials rule cannot.
- All clients share one engine and so one connection pool.
- A session component that adds token refresh needs a client without credentials for the refresh call, so that a refused
  refresh cannot trigger another one.
