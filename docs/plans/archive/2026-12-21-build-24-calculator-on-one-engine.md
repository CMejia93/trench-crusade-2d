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

Christian does not use `web/calculator.html` outside the app (2026-12-21), so step 4 needs no further question. Commit: `BUILD: BUILD-24 one engine for the calculator`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud thread, builds in CI and on the PC) | 2026-12-22T05:46-05:00 | 2026-12-22T06:15-05:00 | 0h 29m | `BUILD: BUILD-24 one engine for the calculator`; PR 172 | done; stale check: no drift |

Started 2026-12-22T05:46-05:00 · Resolved 2026-12-22T06:15-05:00 · Elapsed 0h 29m · Active 0h 29m

## Outcome (2026-12-22)
**Intent:** one copy of the odds. The calculator ran on a hand-written JavaScript port of the rules, in a generated page kept twice.

**Applied solution:** `CalculatorScreen` (`Calculator.kt`, `commonMain`), opened from `AppRoot` on Android and the web. `CalculatorState` turns the choices into an `AttackContext`; the numbers come from `Resolver` and `OddsCache`. Everything step 4 lists is deleted.

**What the old page offered (step 1), all in the new screen:**
- Duel: attacker, weapon and target with their cost; seven situations, those of the other kind of attack switched off; Blood Markers on the target (0 to 6), how they are spent (kept, dice, Bloodbath), and the attacker's own spent against it, with the "needs 6, or 3 if Down" message.
- Duel results: a headline with the net dice, four chances with a percentage, "1 in N" and a bar, the TOUGH warning, the rules not simulated, and how it was worked out (now the match's own explanation, whose lines open the item cards).
- Grid: every weapon against every model, a choice of four chances, the situations, and a tap that opens the cell as a duel. Rows are worked out one at a time off the UI thread; only the cells in view are composed (145 rows or more by 114 columns).

**Choices made while building:**
- Cover counts in melee too, as a Defended Obstacle (Rulebook p.21): the engine's rule. The old page ignored it.
- Only models with a weapon in their profile can attack (the old page broke on the others): APP-181.
- Grid names carry the faction's mark, since some models are in several factions under one name.

**Tests:** `CalculatorTest` (the shared fixtures, Blood Markers, grid against duel, both views at four phone sizes in English and Spanish). `gradlew :app:webSite` passed on the PC; in Chrome the grid's visible cells fill in 0.2 to 0.3 s.

**Left out:** 01 and 05 still name the deleted files; they are changed in a planning conversation (DOCS-13). **Phone test:** none.
