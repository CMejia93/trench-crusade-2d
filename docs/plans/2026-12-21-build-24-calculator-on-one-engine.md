# BUILD-24: the calculator runs on the Kotlin engine; `web/engine.js` goes (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus], 3-4 h. BUILD-22 (the Wasm engine) is done.

## Today
`tools/build_calculator.py` puts the hand-ported `web/engine.js` (12 KB) and the data into one page, `calculator.html` (166 KB), kept in two copies: `web/` and the Android assets. Android opens its copy offline from `file:///android_asset/` in a WebView (`MainActivity.kt` ~66); the web app shows it in a frame (`Main.kt` ~119).

## The catch
A page opened from `file://` cannot fetch a `.wasm` file, and an old phone's WebView may lack Wasm GC. So "build the page on the Wasm engine" does not work for Android as it stands.

## Decision taken
Drop the page instead of porting it: a Compose screen in `commonMain`, used by Android and the web alike, that calls the engine's odds directly. No JS, no generated page, no two copies.

## Steps
1. List what `calculator.template.html` offers: the duel (attacker, weapon, defender, chips, meters) and the grid (`renderDuel`, `renderGrid`). Write the list in the Outcome; each line must exist in the new screen.
2. `Calculator.kt` in `app/src/commonMain`: two tabs, the same inputs, odds from `Resolver` and `OddsCache`; grid cells computed off the UI thread. Texts in English and Spanish.
3. Before deleting anything: a test that the new screen's numbers equal the shared Kotlin fixtures that `tools/test_engine_js.cjs` checks.
4. Point the menu at it on both platforms, then delete `web/engine.js`, `calculator.template.html`, both `calculator.html`, `tools/build_calculator.py`, `tools/test_engine_js.cjs`, the WebView activity, the CI steps (`ci.yml` ~39-44 and the JS check) and the `calculator.html` line of `webSite`. Update CLAUDE.md, `docs/testing.md` and BUILD-23's plan where they name them.
5. `python tools/quicktest.py --run`, app compile, `:app:testDebugUnitTest`, `gradlew :app:webSite`.

**If Christian uses `web/calculator.html` by itself**, outside the app: say so before step 4, and that page stays. Commit: `BUILD: BUILD-24 one engine for the calculator`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
