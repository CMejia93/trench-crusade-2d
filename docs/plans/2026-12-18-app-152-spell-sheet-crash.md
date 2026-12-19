# APP-152: the app crashes after a Wrath Praetor casts Undo Creation

Written against f4a5aa9 (main, 2026-12-18). Size: about 1 h. Lane and model: [CODE] [Sonnet] (one composable in the app module and its tests; no rules, engine or books).

## Why
Christian, 2026-12-18: "wrath praetor casted undo creation an it crashed the app". No crash text was given.

## Cause (read from the code; not reproduced yet, step 1 does that)
`CastFlow` in `Sidebar.kt` (the spell sheet's body) ends its target step with:

```kotlin
val prices = ofSpell.filter { it.action.targetId == tgt.first && it.action.cmd == tgt.second }.sortedBy { it.cost }
...
} else if (prices.firstOrNull()?.label?.contains(':') == true || tgt.second.isNotEmpty()) Text(prices.first().label, ...)
```

`prices.first()` throws `NoSuchElementException` when `prices` is empty, there is no target model (id -1) and the command is not empty. Undo Creation is such a cast: `Action.Cast("undo-creation", -1, 3, "x,y")` (`GameSpecials.kt`, `undoTargets`).

`prices` is empty when the sheet is drawn with a new prompt and the old choice:
1. The player casts. `armed` and `castTgt` still hold the cast.
2. The next `Prompt.PickAction` arrives (the Praetor can still act). That piece now burns, so `undoTargets` no longer offers it.
3. `GameScreen` clears `armed`, `castSpell`, `castTgt` and `spellsOpen` in `LaunchedEffect(prompt)`, which runs only after that composition. The composition itself still has `spellsOpen` true and draws `CastFlow` with the new prompt and the old cast.

While `acting` is true the sheet is hidden and keeps its old prompt (`rememberLast`), so it depends on whether the animation ends on screen before the new prompt arrives. The game thread and the screen time it separately, so the crash may come and go.

Same shape, same risk: the other casts with id -1 and a place (`left-hand-path`, `goetic-portal`). The classic panel calls `CastFlow` too.

Checked and not the cause as far as reading shows: the engine effect, `Board.withFire`, the texts in both languages. An engine error would show the "game stopped" card, not close the app. Not ruled out: a native Filament crash in `TableRenderer.setBoard`, which rebuilds the 3D table when the board changes; it would leave nothing in Options > About > Last crash.

## Steps
1. **Failing test first.** New `app/src/test/kotlin/tc/app/SpellSheetTest.kt` (Robolectric, set up like `HudRouteTest`). Compose `SpellSheetBody` with a `Prompt.PickAction` that offers Undo Creation and that cast as `armed` / `castTgt`; then, in one step, swap in a `PickAction` whose `casts` no longer hold it, leaving `armed` and `castTgt` as they were. Expect before the fix: `NoSuchElementException`. Second case: the same with `left-hand-path`.
2. **Whole path.** In the same class, play it through `InteractiveSession` and `GameScreen` with `praetor+heavy-flamethrower+ruinous-pernach+undo-creation+~pistol+~reinforced-armour+~sword-axe`, 3 Sin Markers on its side and a terrain piece within 12" in sight, `pace = 0.0`: cast it, reach the next prompt, assert the screen is alive, the spell sheet is closed and the piece is ablaze.
3. **Fix in `CastFlow`.** Use a remembered choice only if this prompt offers it: take `armedCast` only when `p.casts.any { it.action == armed }`, and `castTgt` only when it is in `targets`. Then the sheet falls back to the target or spell list for that one composition. Replace `prices.first().label` with a null-safe read. Check the `‹` rows in `SpellSheetBody` and `ActionBody` for the same stale read.
4. **If step 1 does not throw,** the cause above is wrong: stop, write what was seen in this file, and ask Christian for Options > About > Last crash, and whether the 3D table was on. An empty Last crash points at the native 3D path.

## Checks
`gradlew :app:compileDebugKotlin`, `gradlew :app:testDebugUnitTest`, CI. No engine suite (UI-only).

**Phone test.** 07 smoke check, step 8b: add "cast a spell that targets terrain or a place (Undo Creation); the game goes on".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T00:51:35-05:00 | 2026-12-19T01:01:15-05:00 | 10m | 62bf38d (PR 64) | done; stale check: no drift |
| 2 | about 2026-12-19T03:54-05:00 | 2026-12-19T03:57:39-05:00 | about 4m | 57f69a0 (PR 70) | fix: CI 50466577160: the screen test looked before the screen had the next prompt (a race in the test, no app change) |

Started 2026-12-19T00:51:35-05:00 · Resolved 2026-12-19T03:57:39-05:00 · Elapsed 3h 7m · Active 14m (run on Opus)

## Outcome (2026-12-19)

**Intent:** the app must not close after a Wrath Praetor casts Undo Creation.

**Applied solution** (62bf38d, PR 64): the cause above was right. The new `SpellSheetTest` reproduced it before the fix, both on the sheet alone and by casting Undo Creation on the match screen (`NoSuchElementException` at `CastFlow`). `CastFlow` (`Sidebar.kt`) now uses an armed cast or a picked target only when the prompt offers it, and reads the label null-safely. The ‹ rows had no such read.

**Differences from the plan:** none. In the whole-screen test the system clock is moved by hand, because the Sin Marker pop ends by that clock, which stands still in Robolectric.

**Left out:** nothing.

**Phone test:** 07 smoke check, step 8b.
