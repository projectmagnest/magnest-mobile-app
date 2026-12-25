# Connecting to a server

Part 1 is for everyone, Part 2 for QA, Part 3 for developers. Nothing here is aspirational: it describes the shipped behaviour and is
updated with the code.

## Part 1 — for everyone

| Always true | |
|---|---|
| The app never sees the password | The user signs in on the server's own page, in a browser tab inside the app |
| The server proves who it is | Before every use of an address, and again after every change of network, the server signs a random value |
| Plain HTTP stays at home | Only home addresses and Tailscale may use it; every other address needs HTTPS |
| Home addresses need a permission | From Android 17 on. The app explains it first and asks once; Tailscale and internet addresses work without it |
| A bad certificate is never ignored | There is no button or setting for it |

The user enters the address they open Magnest at in a browser. The app checks it, opens the server's page, and the user signs in and
confirms there. The app then shows the server, the user and the address. "Sign out" also ends the access on the server.

**Identity**: a key pair of the server. The app remembers the public key from the first connection. **Home address**: a private IP
address, a `.local` name, or a name without a dot.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| Time to check a typed address | 5 s | `DefaultServerChecker` |
| Time per known address when the network changes | 2 s | `DefaultServerManager` |
| Proof before the code is sent | 3 tries, 1 s apart | `DefaultConnectInteractor` |
| Life of the one-time code | 60 s, works once | the server |

| # | Situation | Expected result | Pinned by |
|---|---|---|---|
| 1 | Correct address without `http://` or `https://` | HTTPS is tried first, then HTTP for a home address; the page opens | `DefaultServerCheckerTest` |
| 2 | Not an address | "This is not an address. …" | `DefaultServerCheckerTest` |
| 3 | Nothing there | "Nothing answers at this address. …" | `DefaultServerCheckerTest` |
| 4 | Another web server | "Something answers at this address, but it is not Magnest. …" | `DefaultServerCheckerTest` |
| 5 | `http://` with a public name | "This address needs HTTPS. …" | `DefaultServerCheckerTest` |
| 6 | Certificate not trusted, expired, or for another name | Three different messages, each with how to install a certificate | `DefaultServerCheckerTest` |
| 7 | Setup of the server not finished; server too old | "Finish setting up your server first. …"; "Update your Magnest server first. …" | `DefaultServerCheckerTest` |
| 8 | "Cancel" on the page, or the tab is closed | "Connecting was cancelled. …"; the address stays | `ConnectViewModelTest` |
| 9 | Android ends the app while the page is open | Confirming still connects | `DefaultConnectInteractorTest` |
| 10 | The server is gone when the user comes back | "Connecting did not work. …" | `DefaultConnectInteractorTest` |
| 11 | Only a home address is known | The hint "This address works only at home. …" | `ConnectedViewModelTest` |
| 12 | Sign out, then open the app | The connect screen, with the last address filled in | `DefaultConnectInteractorTest` |
| 13 | Android 17, home address, never asked | The explanation, then Android's question; after "Allow" the sign-in page opens by itself | `HomeNetworkViewModelTest`, `ConnectViewModelTest` |
| 14 | The same after "Don't allow" | "Magnest cannot reach your home network" with the address, at once; Android is not asked again | `DefaultHomeNetworkInteractorTest` |
| 15 | "Open settings", allow there, come back | Connecting goes on by itself | `HomeNetworkViewModelTest` |
| 16 | A public name that leads only to private IP addresses | Like a home address, but it still needs HTTPS | `HomeNetworkGuardTest` |
| 17 | The session ended by itself and another user signs in | "Use another account?"; "Cancel" keeps everything, "Use this account" removes the previous library from the phone | `DefaultConnectInteractorTest`, `ConnectViewModelTest` |
| 18 | Another user signs in after "Sign out" | No question: signing out has already removed the library | `DefaultConnectInteractorTest` |

Every message leaves the typed address in the field.

**Deliberately invisible — do not file as bugs**
- Up to Android 16 there is no question about the home network. Taking the permission away in the settings ends the app; that is Android.
- The browser that shows the sign-in page needs its own permission for the home network and may ask for it.
- Signing out without a connection takes a few seconds and says nothing; the entry in Settings › Devices then stays on the server.
- The browser keeps its own sign-in, so after signing out of the app the page may ask only for the confirmation.
- Android's system log shows the return address with the one-time code. It is used up by then and useless without the app's verifier.

## Part 3 — for developers

`:connect-ui` (screens, browser tab) → `:connect` (sign-in) → `:server` (addresses, proof), `:auth` (token), `:network`, `:api-client`.

1. `ServerChecker.check` stops at a home address the phone would block (`ConnectRoutes.HOME_NETWORK` takes over), finds the scheme, proves the identity and reads the server's version.
2. `SignInAttempt` makes verifier and state, is stored encrypted, and gives the address of the page.
3. `SignInReturnActivity` hands the return address to `SignInReturns` and brings the app to the front.
4. `DefaultConnectInteractor.finishSignIn` compares the state, asks for a new proof, exchanges the code, compares the identity key, stores
   the session and then the server.

Rules: `application-architecture`, references `server.md` (PRJ-SRV) and `auth-session.md` (PRJ-AUTH). Real server:
`scripts/android-flow` in the core repository shows the same flow over HTTP.

## Appendix

Endpoints: `GET /api/v1/server/info`, `POST /api/v1/server/identity-proof`, page `/connect`, `POST` and `DELETE /api/v1/auth/token`.

Known gaps: no iOS browser tab yet; no message while the server is out of reach; addresses cannot be added yet.
