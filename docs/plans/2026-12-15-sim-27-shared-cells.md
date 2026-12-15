# SIM-27: two models may share a 1" cell; the invariant checks overlapping bases instead (plan)

Written against commit a7bfdb4 (2026-12-15, Team account). No code changed, no Gradle run.

**SIM-27:** [CODE] [Opus], 75-120 min (one invariant line, one helper, about 15 call sites reviewed, app taps, then the slow suites; MOVE-8's first session took 28 min for a smaller change).

**Decided (Christian, 2026-12-15): option A.** Rulebook p.15 (Model Placement) forbids only overlapping bases, and since 3ab2209 the movement code places by base (`standAt`, `crowded`), so two small bases may stand in one cell (Scenario I game 46: a 32mm Janissary and a 25mm Azeb 0.12" apart in cell 15,10). The engine keeps one cell per model (`ModelState.pos` = `at.cell`), but nothing may assume a cell holds at most one model. Takes in TEST-10 (the base-overlap check). Closes SIM-26 (no engine bug: the cause was the invariant) and lets MOVE-8 be delivered.

## Branch: work on top of MOVE-8
MOVE-8's fix (8fc4995 on `move-8-placement`) is done but not on main because the one-model-per-cell line turns `CavalcadeV11Test` and `MapGeneratorTest` red, and SIM-27's overlap check needs MOVE-8's deployment fix (bases set up clear of each other) or it turns seeded games red on the old deployment overlaps. So the two go to main together:
- Step 0: check out `move-8-placement`, rebase it on main, and run the stale-plan check on the files below (`git diff --stat a7bfdb4..HEAD`).
- SIM-27's commits go on the same branch; push to main only after step 6's suites pass with both.

## What changes (a7bfdb4)
### 1. The invariant (`GameState.kt` ~756, `invariantViolations`)
- Remove `if (!seen.add(m.pos)) v += "two models share ${m.pos}"` and the `seen` set.
- Add, for every pair of models on the table: `if (Geometry.gap(a.at, rad(a), b.at, rad(b)) < -Geometry.EPS) v += "${name(a)} and ${name(b)} overlap by ${...}\""` (one line per pair, `rad` and `distTo` are in inches). This is TEST-10.
- Measure first: run the 13 slow classes, `TerrainTest` in full, `MovementCostOracleTest` and the quick suite with the new line. For each red game, find the step that made the overlap (print the last Action and the models within 3").
  - The overlap comes from `Simulator.newGame`'s deployment: MOVE-8 should already have fixed it; if not, fix it there.
  - It comes from the placer's second fallback (`standAt(p, m, only = { false })`, added by MOVE-8: a terrain-clear spot that may overlap a base): see step 2, the forced moves are the likely callers. If a normal Move or Dash reaches it, that is a movement bug: write a MOVE finding, and for the invariant change that one fallback to report nothing new (do not hide other overlaps).
  - **Gate:** if the overlaps come from more than two causes, or any cause needs more than a one-line fix, stop, write the causes in the Execution log and ask Christian whether to keep the check in this item or plan it separately.

### 2. Forced moves test the base, not the cell
`occupied(p)` (`GameState.kt` ~422) and `walkable(p)` without a model (`GameMovement.kt` ~255, which uses `occupied`) refuse any cell that holds a model, even when the moved base would fit beside it. That never makes an overlap, but it stops forced moves short of where the book puts them ("as close as possible", Rulebook p.36 for Dragged Forwards) and it was written for one model per cell. Change each to the base test `walkable(p, t)` (which is `passable && !crowded(p, t) && fits(p, t)`):
- `GameAttacks.kt` ~634 (Tormentor Chain, Dragged Forwards) and ~649 (Lance of Asmoday, Yours to Take): `!walkable(next) || occupied(next) || !fits(next, t)` -> `!walkable(next, t)`.
- `GameMovement.kt` ~905 (`blowBack`): the same.
- `GameMovement.kt` ~883 (`pushOverLedge`): `!occupied(it)` -> `!crowded(it, t)`.
- `GameSpecials.kt` ~834, ~940, ~974 and `GameTurns.kt` ~108: `walkable(p) && fits(p, m)` -> `walkable(p, m)` (check that the model passed is the one being moved: at ~108 it is `d`, not `eater`).
- `Ai.kt` ~371 (the AI's othismos look-ahead): `g.models.any { ... it.pos == p1 }` -> `g.crowded(p1, t, only = { it !== m })`.
Keep `occupied(p)` for the callers left (deployment and any cell-level question), and say in its KDoc that it means "a model's base point is in this cell", not "no base fits".
These change some seeded games: say how many in the Execution log; do not re-tune tests to old outcomes.

### 3. "The model at this point" goes by bases
Add to `GameState.kt`, next to `occupied`: `fun baseAt(pt: Pt, only: (ModelState) -> Boolean = { true }): ModelState?`: the model on the table whose base contains `pt` (`pt.distTo(m.at) <= rad(m) + Geometry.EPS`), the one whose centre is nearest `pt` if more than one. Then:
- `GameSpecials.kt` ~163 (`rendReason`) and ~180 (`rendAction`): `models.firstOrNull { ... it.pos == at }` -> `baseAt(Pt.centreOf(at)) { it.alive && it.id != m.id }` (and `enemiesOf` for `rendAction`). Court p.38: the line ends "on a terrain piece or a model's base".
- `GameAttacks.kt` ~368 and ~401 (`v.pos == direct`, Murad Bombard's direct hit) and ~396 (`infernoDirect`, Court p.11 "the model whose base the point lands on"): the victim whose base contains the point, via `baseAt` with `only = { it in victims }`. Where `direct` is a `Pos`, use its centre point.
- `GamePreviews.kt` ~158 (`canShootPoint`), ~175 (`pointShots`) and `InteractiveSession.kt` ~977: "a model stands there" -> `baseAt(Pt.centreOf(at)) != null`. A cell holding only the edge of a base is a free point, as at the table.
- Leave as they are (they ask about the mover's own cell): `GameState.kt` ~556 `pointSees`, `GameTurns.kt` ~541/564/581, `GameMovement.kt` ~876.
- `Deployment.kt` ~50 (`taken`): keep one model per cell when deploying (a choice of the set-up code, stricter than the book and always legal). Add one line of KDoc saying so.
- `Render.kt` ~20 (`board`, the text map): `associateBy { it.pos }` silently drops one of two models. Use `groupBy` and draw the model `baseAt(Pt.centreOf(p))` finds, else the first.
Grep once more before step 4 for anything that assumes one model per cell: `tools/grep.sh -n "\.pos == \|associateBy { it\.pos\|occupied(" -- engine/src/main app/src/main`.

### 4. The app (`GameScreen.kt`)
Taps at ~330 (`PickModel`), ~357 (enemy token in `PickAction`) and ~486 (long press) take `firstOrNull { it.pos == p }`, which picks either model when two share the cell. When the tap handler has the table point (check whether the tap is turned into a `Pos` before this code; `Board.kt` ~1109 `onBase(m, x, y)` works on the point), pick the model whose base is under the finger (`onBase`), nearest centre first; otherwise the one whose `atX/atY` is nearest the cell's centre. One helper for the three sites. App compile (`:app:compileDebugKotlin`) is needed. Add a phone check to 07: "two small bases in one cell (set up a 25mm and a 32mm model side by side in one cell, or play until it happens): a tap on each picks that model".

### 5. Tests (in `PlacementReproTest` unless named)
- `scenario I game 46 keeps its invariants`: SIM-26's repro (Janissary and Azeb in cell 15,10), now passes. This is SIM-26's regression test.
- Invariant unit tests: two 25mm models in one cell, 0.1" apart, give no violation; two bases on neighbouring cells overlapping by 0.2" give one "overlap" violation (Rulebook p.15, Model Placement).
- `baseAt`: a point on the edge of one base and the centre of another picks the nearer centre; a point between two bases in one cell gives null.
- Rend the World at a cell whose centre is on an enemy's base that stands in a neighbouring cell targets that enemy (Court p.38); a cell holding only a friend's base edge is a point.
- Dragged Forwards (Rulebook p.36): a 25mm target dragged toward the attacker past a cell holding another 25mm model in its corner goes into that cell when its base fits.
- Then the quick suite, the 13 slow classes, `TerrainTest` in full, `MovementCostOracleTest`, `PlacementScanTest` and `BasePlacementTest`.

### 6. Deliver (with MOVE-8)
Push the branch to main, then the docs once: SIM-27's Outcome and Execution log here and its 08 entry; MOVE-8's Outcome and 08 entry (its plan, "To finish"); SIM-26's Outcome ("no engine bug: two bases legally shared a cell and the invariant said one per cell; cleared by SIM-27; repro kept as `scenario I game 46 keeps its invariants`") and 08 entry; remove all three from 03. Then watch the quick-suite CI run, and start a Slow tests run by hand (BUILD-16, if done; otherwise say so) as BUILD-15's first green run.

Commit messages: `Sim: SIM-27 models may share a cell; the invariant checks overlapping bases (TEST-10)`, `Sim: SIM-27 forced moves and point targets go by bases, not cells`, `App: SIM-27 a tap picks the base under the finger`.

## Left out
- `lineTouches` (Rend the World) measures from cell centres (`m.pos`), not base points; it does not depend on one model per cell. Not in this item.
- Deployment stays one model per cell (above).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T14:45:58-05:00 | 2026-12-15T15:34:22-05:00 | 48m | eb0d72b, 0b4caf7, aec5397 (with MOVE-8, f373b9c) | done (stale check: only docs changed since a7bfdb4) |

Started 2026-12-15T14:45:58-05:00 · Resolved 2026-12-15T15:34:22-05:00 · Elapsed 48m · Active 48m (waiting on tests included)

**Overlap measurement (step 1).** 720 AI games (3 warband pairs, Scenarios I, IX, XII, 80 seeds each) with the new check: 12 overlaps, all ending in `walk`'s roll-back, one cause, so the gate was not reached. `standAt` let a model that already overlaps another (it is passing through a friend) take any spot that overlaps it less, and took the one nearest the cell centre even when a clear spot existed. The move then ended up to 0.36" into the friend, and `walk` undid it and could leave the model overlapping on its starting cell. No overlap came from deployment or from the placer's second fallback. After the fix: 0 in the same 720 games.

**Seeded tests whose outcome changed:** one, `ChargeWrapPromptTest` (see Outcome).

## Outcome (2026-12-15)
**Intent.** Two models may stand in one 1" cell when their bases do not overlap (Rulebook p.15), and nothing in the engine or the app should assume one model per cell.
**Applied solution.**
- `invariantViolations()` reports overlapping bases, one line per pair, instead of shared cells (this is TEST-10).
- `standAt` takes an overlapping spot only when the cell has no clear one. This is a movement bug fixed inside the plan, one line: a move through a friend to the cell behind it could be cancelled.
- Forced moves (Dragged Forwards, Yours to Take, Blow Back, the ledge push, Light of Samael, the Goetic Portal, a Sin Eater's release, the AI's Othismos look-ahead) test the moved base. The portal tested the Warlock's base for the enemy it drags along; now the enemy's.
- `GameState.baseAt(pt)` finds the model at a point: Rend the World, the Bombard's and the Burning Inferno's scattered direct hits, point shots, the text map.
- App: the 2D and 3D boards pass the model under the finger with the cell, and `tapped` picks it (choosing a model, an enemy target, a Sin Marker holder, a stray shot, the long press).
**Differences from the plan.** The two taps for Sin Markers and stray shots and the tap on the active model were changed too (same ambiguity). Dragged Forwards also stops when the target is already in the attacker's cell. The charge prompt's spare inches are rounded up like its options' costs: it could say 1" left beside an option costing 2" (1.41"), which a changed seeded game showed.
**Tests.** `PlacementReproTest` (SIM-26's pinned game, shared cell and overlap, `baseAt`, a move through a friend, Dragged Forwards), `RendAtPointTest` (a base reaching into the next cell), app `TappedModelTest`. Quick suite 1,528 tests and the slow classes with `TerrainTest`, `MovementCostOracleTest`, `PlacementScanTest` and `BasePlacementTest` (189 tests) green on the PC.
**Left out.** As in the plan: `lineTouches` measures from cell centres; deployment keeps one model per cell. A Slow tests run by hand was not started: BUILD-16 is not done, and the push started one that is likely to reach the 90-minute timeout.
**Phone test:** 07 "Touch: moving models", step 7.
