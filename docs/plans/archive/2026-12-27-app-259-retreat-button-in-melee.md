# APP-259: in melee, the way out is the Retreat button (plan)

Written against 5834b18e (main, planning conversation, 2026-12-27). No code changed or run; the cause was read in the code, not seen on a screen.

**Lane, model, size:** [CODE] [Sonnet], about 1 h Active. No gate.
**Order:** after APP-243 (`Board.kt`, being built). Not beside SCENARIOS-33 (`Board.kt`).
**Collisions checked (5834b18e):** APP-243: `Board.kt`, ordered (its uncommitted work seen in its worktree: `Board.kt`, `MapBuilder.kt`, `TerrainTiles.kt`, `TerrainPicturesTest.kt`). SCENARIOS-33: `Board.kt`, ordered. APP-28 H7 (removes the Classic layout), APP-103: `GameScreen.kt`, `HudActionBar.kt`, ordered. APP-258 (finding): `Board.kt`, other lines. MOVE-25, RULES-38 (findings): engine only. Open PRs 146 and 147: leftovers of finished items. The rest: none.

## Christian's finding (2026-12-27)
"When a unit is in melee combat it can't move or dash unless they retreat first."

## The rule (checked in `rules/`)
- **Rulebook p.17, Moves:** a model that starts within 1" of enemies may move only if it stays within 1" of every one of them for the whole move, or it retreats. A Dash is carried out like a Move, after its Risky roll, and cannot retreat.
- **Rulebook p.18, Retreating:** the Retreat ends more than 1" from every enemy and gives each a free strike. The one-page summary near the front of the Rulebook and the quickstart say the same: getting away takes a Retreat.
- **So:** he is right about leaving. The book still lets a model shift round the enemy it fights. After a Retreat a Dash is allowed, a Move is not (one of Move, Charge or Retreat).
- **The engine does this already** (RULES-32: `engagedSearch`, `EngagedMoveTest`). It is not changed, and neither are the models with a rule of their own (Elitist, Grand Anchorite, Unstoppable; Slashing Attack, whose Dash may retreat).

## What is wrong
The screen makes a Retreat look like a free Move or Dash:
- `rangeOf` (`MoveDraw.kt`) draws the Retreat range whenever one is open, also with Retreat off or Dash on.
- `RangeArea.color` gives it amber, the Dash's colour. The legend (`overlayCell`, `Board.kt`) does the same.
- A tap in it plans a Retreat even if Retreat was never pressed (`landed` in `tap`, `GameScreen.kt`).

## Steps
1. **One range at a time.** `rangeOf(p, dashOn, retreatOn)`: with Retreat on only the Retreat range; else only the Move's or the Dash's, which in melee is the small ring round the enemy. Add `retreatOn(prompt)` to the keys of `rangeDraw0`'s `remember`.
2. **Retreat wins when pressed.** Today `dashOn` is true whenever no Move is left, so Retreat could not be switched on for Slashing Attack after a Charge. In `GameScreen.kt`:
   - `dashOn`: Dash cells, not `retreatMode`, and (`dashMode` or no Move cells).
   - `retreatOn`: Retreat cells, and (`retreatMode` or neither Move nor Dash cells).
   - `toggleRetreat` turns it off again only if a Move or Dash is open.
   - `barButtons` lights Retreat from `retreating` alone.
   Put the two tests in small pure functions so they can be tested.
3. **A tap outside the ring does not Retreat.** In `landed`, `Action.Retreat` only with Retreat on. With it off and the cell in `retreatCells`: `refuse` with the new text `ui.map.note.inMelee`, en "In melee: press Retreat to get away", es "En combate: pulsa Retirarse para alejarte". The same note when a drag ends more than 0.5" outside the ring (`PathView.far`).
4. **Its own colour.** Retreat in `P.crimson` (danger: a free strike) in `RangeArea.color` and `overlayCell`; `HdBoard.kt` has it for cells already, and its ranges read `RangeArea.color`.
5. **Classic layout:** it has no Retreat button, so there both ranges stay drawn and a tap still Retreats, in the new colour (`hudLayout` false).
6. **Guide:** add to `guide.dash_an_extra_move_of` (en and es) that beside an enemy a Dash only moves round it.

## Tests
- `RangeDrawTest`: Move, Dash and Retreat all open: one area each time, by mode; Retreat's colour is not the Dash's; Classic keeps both.
- `HudLayoutTest`: the RULES-32 case, and Retreat with Dash cells but no Move cells (Slashing Attack): it lights when pressed, and Dash does not.
- `:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. No engine rule changes; the texts are in `engine/`, so also `LanguageTest`.
- Once on the built web page: a unit in melee in 2D and 3D: the ring, a tap outside it, Retreat, then a Dash.
- 07, smoke check step 5: a tap away from the enemy says to press Retreat; the Retreat range is red.

Commit: `APP: APP-259 in melee a unit gets away only with the Retreat button`

## Amendment (2026-12-27, APP-260)
Christian then asked for one button that goes off, Move, Dash, off, with movement off at the start. Both items run in one thread, APP-260 first; nothing here was started.
- **Step 1:** `rangeOf` takes APP-260's `MoveCtl` instead of `dashOn` and `retreatOn`, and draws nothing when it is OFF.
- **Step 2 no longer holds:** APP-260 step 1 does it. Retreat is one of its modes and never turns on by itself, also when it is the only one open.
- **Step 3:** its note shows in melee for a tap away from the enemy whenever Retreat is not on, OFF included.
- Steps 4 to 6 stand. Size: about 40 min on top of APP-260.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Outcome (2026-12-28)
- **Intent:** in melee a unit gets away only with the Retreat button (Rulebook pp.17-18).
- **Applied:** one range at a time, Retreat in red, a tap or drag away from the enemy says to press Retreat; the guide says a Dash only moves round an enemy. Classic keeps both ranges. No engine rule changed.
- **Checked:** app tests (`MoveCtlTest`, `RangeDrawTest`, `HudLayoutTest`). A unit in melee was not reached on the built page; smoke check step 5 (07) covers it.
- Time and commit: as APP-260's log.
