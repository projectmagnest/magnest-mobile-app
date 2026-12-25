# 70 — Testing (TEST-*)

Tier: **Core** (MUST). Scope: the shared unit-test kit, the `:core-testing` module, fake conventions, what is tested
per layer, naming, and what CI runs. Device-level verification against scripted server responses is Recommended
and specified in `specs/recommended/mitm-testing.md`.

The design goal: **every behaviour that matters is pinned by a fast, deterministic test in `commonTest`**, because every
platform dependency sits behind a seam (`specs/60-data-and-errors.md` DATA-06/07) and every coroutine runs on a
dispatcher the test owns.

---

## 1. The kit

**TEST-01** — Unit tests live in `commonTest` and use **kotlin.test** (`kotlin.test.Test`, `assertEquals`, `assertFailsWith`),
**kotlinx-coroutines-test** (`runTest`, `StandardTestDispatcher`,
`UnconfinedTestDispatcher`, virtual time), **Turbine** (for flows whose emission *sequence* matters) and the HTTP client's own
mock engine (for anything that speaks HTTP). JUnit APIs (`org.junit.*`, rules, `@Before`) are used only in `androidHostTest`
and `androidApp`, when an Android class needs them. Versions come from the version catalog only.
*Why:* a small, boring, universally known kit that also runs on iOS; virtual time makes timing behaviour (polls, TTLs,
debounce, backoff) testable in milliseconds.

**TEST-02** — **No mocking library** (no MockK, no Mockito). Test doubles are hand-written fakes implementing the
production interface.
*Why:* a fake is a second implementation of the contract — it documents behaviour, is reused across tests, never
breaks on final/value/suspend/inline types, and failures read as behaviour instead of "unexpected call".

**TEST-03** — Test dependencies and test options are applied by the **convention plugins** (`specs/20-build-system.md`,
BUILD-15), not repeated per module: the standard test libraries in `commonTest`, host tests switched on, and
`isReturnDefaultValues = true` for them.
*Why:* the multiplatform Android plugin has **no** host tests until they are requested, so a module without the option has tests
that never run; and code that touches an Android class throws "not mocked" on the stub `android.jar`.

**TEST-04** — The `:core-testing` module (package `{{ROOT_PACKAGE}}.coretesting`) holds the test-side doubles of
**kernel seams only**. It is common code; the feature conventions add it to `commonTest`:

| Type | Purpose |
|---|---|
| `runMainTest(dispatcher = UnconfinedTestDispatcher()) { … }` | `runTest` with `Dispatchers.Main` replaced for its duration; the wrapper every ViewModel test uses |
| `TestDispatcherProvider(dispatcher)` | the kernel's `DispatcherProvider` with every dispatcher = one test dispatcher |
| `FakeTimeSource(nowMillis)` | the kernel's `TimeSource`, moved by hand with `advanceBy(...)` |
| `recordReports { reporter -> … }` | installs a recording `Reporter.ExternalReporter` and removes it again (KERNEL-07) |

Feature fakes (`FakeXInteractor`, `FakeXService`) do **not** go into `:core-testing`; they live in the `commonTest`
of the module whose tests use them. `:core-testing` MUST NOT depend on any feature or infra module. Fixtures are functions that
wrap the test body, not rules or base classes.
*Why:* kernel seams are needed everywhere and identical everywhere; feature fakes belong to one consumer, and a
shared module that knows features becomes a dependency hub that recompiles every test on every change. JUnit rules do not exist
on iOS, and a wrapper cannot be forgotten in a teardown.

**TEST-05** — A test moves out of `commonTest` only as far as it must: to `androidHostTest` / `iosTest` for a platform
implementation of a seam, and to a device (instrumented) test **only** where no host reaches: real platform
crypto (Keystore), StrictMode main-thread checks, real OS services. Device tests are not part of the default CI gate.
*Why:* emulator tests are slow and flaky in CI; a test in a platform source set checks one platform only.

**TEST-06** — Compose UI tests are optional (MAY). The primary UI safety net is: ViewModel tests over `UxState`
+ previews fed with literal `UxState` values (`specs/50-presentation.md`).
*Why:* `UxState` is plain data — asserting it is cheaper and more stable than asserting a rendered tree.

---

## 2. Fake conventions

**TEST-10** — Fakes are named `Fake<Interface>` and live in `src/commonTest/.../<feature>/<layer>/Fake<Interface>.kt` or
in a `<Area>TestFixtures.kt` file together with builder functions (`item(id = "i-1", …)` with default
arguments). Classes that only capture what they are given are named `Recording<X>`. Each fake has a one-line
KDoc saying what it stands in for.
*Why:* predictable names make fakes discoverable and reusable.

**TEST-11** — Fakes are **scriptable**: per-call outcomes are replaceable per test —
`var result: XOutcome = XOutcome.Success(...)`, `var onRefresh: suspend () -> Outcome`, or an
`ArrayDeque<XFetchResult>` of queued answers (one per call, failing loudly when exhausted).
*Why:* each test states exactly the world it needs, in its own body.

**TEST-12** — Fakes **record**: call counters (`refreshCalls`), argument logs (`requests: List<…>`, `policies`,
`requestIdsSeen`), and cancellations (`cancelledOpens`).
*Why:* most invariants are about what was (not) sent — counts, ids reused, policies used.

**TEST-13** — Observed state in a fake is a `MutableStateFlow` the test drives (`val snapshot =
MutableStateFlow(Snapshot())`); hot event streams expose an `emit(...)` / `send(...)` driver.
*Why:* the test controls *when* upstream changes happen, so ordering bugs become reproducible.

**TEST-14** — **In-flight states** are tested with gates: the fake awaits a `CompletableDeferred` (`gate`) or
holds requests (`holdOpens = true`, `complete(id, result)`) so the test can assert the in-between state (spinner,
disabled button, second tap ignored) and resolve concurrent requests **out of order**.
*Why:* "what happens while it is running" is where double submits, stale overwrites and races live.

**TEST-15** — Navigation is asserted through a **recording `UiCallbacks`** implementation (a list of visited
destinations as strings, e.g. `"details:i-1"`); one-shot exits through `vm.exit.replayCache.firstOrNull()`.
*Why:* the VM's only navigation surface is `UiCallbacks` / the exit flow; recording them needs no NavController.

**TEST-16** — For complex graphs (session machinery, caches with several collaborators) a **test environment
object** (`XTestEnv(testScope)`) wires the real implementation over fakes on one `StandardTestDispatcher`,
exposes the fakes for seeding, builds the subject `by lazy` (seed first — constructors launch coroutines in
`init`), and keeps optional background behaviour **off** by default, opted in per test.
*Why:* one wiring point per subject; tests read as scenario setup, not plumbing.

---

## 3. What is tested, per layer

**TEST-20** — Every non-trivial class has a unit test in `commonTest`. By layer:

| Layer | How | Must cover |
|---|---|---|
| Pure logic (validators, mappers, policies, resolvers, formatters) | plain asserts, table-style | **exhaustively**: every branch, every boundary, unknown enum values, empty inputs |
| ViewModel | constructed directly with fake interactor + `SavedStateHandle(mapOf(...))`, inside `runMainTest` | state projection for each outcome, every intent, navigation via recording callbacks, resume semantics, double-submit guards, concurrency (last-tap-wins, cancellation) |
| Interactor | fake service/store | mapping of every service rung to an outcome; second-request decisions (DATA-04); attempt reuse (DATA-50/52) |
| Service | **mock engine + the real client configuration + the real `Json`** | request path, method, headers/tags, body; **every rung of the ladder** incl. malformed 2xx, empty body, unknown code, IO failure |
| Cache / store | virtual time, fakes for session/foreground | single-flight, TTL flip, identity-change clear, pause/resume of polling |
| Client plugins / infra | mock engine | headers, retry rules, body still readable afterwards |

*Why:* each layer has a cheapest place where its contract can be pinned; testing it higher up is slower and
less precise.

**TEST-21** — Concurrency invariants are tested explicitly, not assumed: N concurrent callers → 1 request
(single-flight); late result of a superseded request is dropped; a cancelled caller cancels its request; a retry
resends the same request id and body.
*Why:* these are the invariants code review misses and production finds.

**TEST-22** — Long-running loops (pollers, tickers) run on `TestScope.backgroundScope`, and suites that start them
use `runTest(timeout = …)`.
*Why:* `runTest` drains pending work before finishing — an endless poll on the test scope spins virtual time
forever; `backgroundScope` is cancelled first.

**TEST-23** — Time is advanced explicitly (`advanceTimeBy`, `advanceUntilIdle`, `runCurrent`); tests never call
`Thread.sleep` or depend on wall-clock time.
*Why:* determinism.

---

## 4. Naming and structure

**TEST-30** — Test class: `<ClassUnderTest>Test`; a large subject MAY be split by behaviour
(`<Subject><UseCase>Test`). Test methods are **backtick sentences stating the behaviour**, often with the reason:
`` `a stale list is treated as no list` ``, `` `a field error clears when that field changes` ``,
`` `an empty list is a success and not a failure` ``. In shared code a name has **no punctuation** beyond apostrophes and
hyphens: Kotlin/Native rejects `, . : ; ( ) [ ] { } < > / \ $ & * ? # %` and similar in a name.
*Why:* the test report reads as a specification; a failure names the broken promise. A comma compiles on the JVM and fails
only when the iOS tests are compiled, so `compileTestKotlinIosSimulatorArm64` is part of the gate (it needs no Xcode).

**TEST-31** — Large test classes group cases with `// region <topic>` … `// endregion`. Assertion messages state
intent when the assertion alone does not: `assertTrue(snapshot.isStale, "an hour-old list must not be shown as current")`.
*Why:* navigable files, self-explaining failures.

**TEST-32** — Tests use the same seams as production (fakes, test dispatchers, `FakeTimeSource`) — no
reflection, no `@VisibleForTesting` back doors into private state.
*Why:* tests that reach around the contract break on refactors that keep behaviour.

---

## 5. Evidence habits (unit and device level)

**TEST-40** — Prove invariants with a **contrast pair**: next to the negative case, a positive control that
differs in exactly one input (*background tick → 0 credential refreshes* next to *user pull → exactly 1*).
*Why:* a lone "nothing happened" passes just as well when the code under test never ran.

**TEST-41** — **Absence of a call** is first-class evidence: assert `fake.calls == 0` after advancing virtual time
past the interval in which the call would have happened — never immediately.
*Why:* absence is only meaningful over a window long enough for presence to have been possible.

---

## 6. What runs where

**TEST-50** — While coding and on every pull request:

| Command | When |
|---|---|
| `./gradlew :<module>:testAndroidHostTest` | while iterating on one module |
| `./gradlew testAndroidHostTest` | every pull request; a failing test blocks merge |
| `./gradlew compileTestKotlinIosSimulatorArm64` | before a commit that touches shared tests, and in CI |
| `./gradlew iosSimulatorArm64Test` | CI, on a Mac with Xcode (KMP-02) |

The task plan names the exact commands (`specs/90-ai-workflow.md` AI-26).
*Why:* host tests run the shared logic in seconds on any machine; the iOS run finds what differs in Kotlin/Native and needs
more machine than every developer has.

**TEST-51** — A change that adds or alters behaviour adds or updates the test that pins it **in the same
change**. Implementation logs record the command and the counts ("N tests, 0 failures").
*Why:* an untested behaviour change is indistinguishable from a regression.

**TEST-52** — Device-level verification (emulator, scripted responses, request logs, UI dumps, screenshots) is
**on demand only** — run when explicitly asked to verify a task — and follows
`specs/recommended/mitm-testing.md`. Unit tests remain the default verification.
*Why:* device runs are slow and stateful; they confirm integration, they do not replace unit tests.

---

## Shape — a ViewModel test

```kotlin
class ItemListViewModelTest {
    private val interactor = FakeItemListInteractor()

    private class Callbacks : ItemListViewModelContract.UiCallbacks {
        val visited = mutableListOf<String>()
        override fun goToItem(id: String) { visited += "item:$id" }
    }

    // region opening an item
    @Test fun `a second tap on another item wins over the first`() = runMainTest(StandardTestDispatcher()) {
        interactor.holdOpens = true
        val callbacks = Callbacks()
        val vm = ItemListViewModel(interactor).also { it.uiCallbacks = callbacks }   // created inside the block
        vm.onItemClick("a"); vm.onItemClick("b")
        interactor.complete("b", OpenOutcome.Ready)
        interactor.complete("a", OpenOutcome.Ready)          // late result of the superseded tap
        advanceUntilIdle()
        assertEquals(listOf("item:b"), callbacks.visited)
        assertEquals(listOf("a"), interactor.cancelledOpens)
    }
    // endregion
}
```

A service test has the same shape: a real client over a mock engine that answers with a status and a body, and one test per
rung (`` `a 2xx without a body is transient and not success` ``). The transport component shows it in code.
