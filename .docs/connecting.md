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

When the app starts, it shows the release artwork for two seconds with "Connecting to" and the host, or "Getting ready" when the user has to
connect first. It never waits for the server.

The user enters the address they open Magnest at in a browser. The app checks it, opens the server's page, and the user signs in and
confirms there. The app then shows the server, the user and the address. "Sign out" also ends the access on the server. In the settings
the user adds more addresses of the same server, orders and removes them; the first that answers is used. "Change server" also removes the
addresses and what was loaded.

**Identity**: a key pair of the server. The app remembers the public key from the first connection. **Home address**: a private IP
address, a `.local` name, or a name without a dot.

## Part 2 — for QA

| Constant | Value | Where |
|---|---|---|
| The artwork at the start | 2 s; up to 5 s while the phone's own storage is slow | `LaunchViewModel` |
| Time to check a typed address | 5 s | `DefaultServerChecker` |
| Time per known address when the network changes | 2 s | `DefaultServerManager` |
| Proof before the code is sent | 3 tries, 1 s apart | `DefaultConnectInteractor` |
| Life of the one-time code | 60 s, works once | the server |
| Trying again while nothing answers | after 3 s, 6 s, 12 s, 24 s, 48 s, then every 60 s; only while the app is in front | `DefaultServerManager` |
| "Connected to your server again" | 4 s | `HostMessages` |
| Waiting for Tailscale after "Turn on Tailscale" | 15 s, or 3 s after coming back from Tailscale | `DefaultTailscale` |
| A server that stays silent on an open connection | noticed after up to 20 s, or at once by a change of the network | `ServerHttpClientFactory` |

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
| 19 | The server stops while the app is open | After the next request: "Your server cannot be reached." with "Try again"; the library stays | `DefaultServerManagerTest`, `HostMessagesTest` |
| 20 | It starts again | Without a tap: "Connected to your server again." for 4 seconds, and the library is loaded again | `DefaultServerManagerTest`, `LibraryViewModelTest` |
| 21 | No network at all | "No connection." after half a second; it goes away with the network | `HostMessagesTest` |
| 22 | The app comes back to the front | The server proves itself again and the library is loaded again, without a message | `DefaultServerManagerTest` |
| 23 | The access was ended in the web app | "Sign in again." above the library, also after a restart. "Sign in" opens the server's page at once | `HostMessagesTest`, `ConnectViewModelTest` |
| 24 | Android 17, the home network is not allowed and nothing else works | "Magnest may not use your home network." with "Continue" | `HostMessagesTest` |
| 25 | Nothing answers, one address is a Tailscale address, Tailscale is not connected | "Tailscale is off." with "Turn on Tailscale" and "Details" | `DefaultServerManagerTest`, `HostMessagesTest` |
| 26 | "Turn on Tailscale", Tailscale is ready | "Waiting for Tailscale to connect."; then connected without a tap | `DefaultTailscaleTest` |
| 27 | "Turn on Tailscale", Tailscale is signed out or its VPN is not allowed | Tailscale opens itself. Back in Magnest, or after 15 seconds: "Tailscale needs you." with "Open Tailscale" | `DefaultTailscaleTest` |
| 28 | Tailscale is not installed | The message says so, with "Get Tailscale" | `HostMessagesTest` |
| 29 | "Details" | Every address with the reason it did not work. The screen closes by itself when the server is reached | `DefaultReachInteractorTest`, `ReachViewModelTest` |
| 30 | "Add an address": the same server answers there | It is the last in the list, without a new sign-in | `DefaultSettingsInteractorTest`, `DefaultServerManagerTest` |
| 31 | "Add an address": another Magnest server; nothing answers; already in the list | A message for each; the typed address stays | `DefaultSettingsInteractorTest`, `SettingsViewModelTest` |
| 32 | "Add an address": a home address, and the home network is not allowed | The explanation first; back without access: "Magnest may not use your home network, …" | `SettingsViewModelTest` |
| 33 | "Move up", "Move down", "Remove" | The first address that answers is in use. The only address has no menu | `DefaultServerManagerTest`, `SettingsViewModelTest` |
| 34 | Another device answers at an address | "Another server answers here" in the settings; the next address is used | `DefaultServerManagerTest`, `DefaultSettingsInteractorTest` |
| 35 | All addresses work only at home | The hint in the settings; "Not now" hides it for this server for good | `DefaultSettingsInteractorTest` |
| 36 | "Change server" | A question first; then the connect screen with an empty field, and the library is gone from the phone | `SettingsViewModelTest`, `DefaultSettingsInteractorTest` |
| 37 | The app starts, a user is signed in, or their session ended by itself | "Connecting to" and the host, then the library, also when the server is out of reach | `LaunchViewModelTest`, `DefaultLaunchInteractorTest` |
| 38 | The app starts, nobody is signed in | "Getting ready", then the connect screen | `DefaultLaunchInteractorTest` |
| 39 | Coming back to the app while it is open | No artwork | by hand |

Every message leaves the typed address in the field.

**Deliberately invisible — do not file as bugs**
- Up to Android 16 there is no question about the home network. Taking the permission away in the settings ends the app; that is Android.
- The browser that shows the sign-in page needs its own permission for the home network and may ask for it.
- An address that gave no answer has no remark in the settings, and the ones after the address in use are not tried at all.
- "Change server" always asks first, because every address would have to be typed again. "Sign out" does not: the addresses stay.
- Before the artwork Android shows its own short splash with the logo. An app cannot turn it off.
- Up to Android 11, "back" on the library closes the app; opening it again is a new start with the artwork.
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

5. `DefaultServerVersion` asks for the API's version after every proof and on every return to the app, and keeps the last answer. An updated
   server gets its new features in the app at the next contact, without signing in again.

Rules: `application-architecture`, references `server.md` (PRJ-SRV) and `auth-session.md` (PRJ-AUTH). Real server:
`scripts/android-flow` in the core repository shows the same flow over HTTP.

## Appendix

Endpoints: `GET /api/v1/server/info`, `POST /api/v1/server/identity-proof`, page `/connect`, `POST` and `DELETE /api/v1/auth/token`.

Known gaps: no iOS browser tab yet; addresses cannot be added yet.
