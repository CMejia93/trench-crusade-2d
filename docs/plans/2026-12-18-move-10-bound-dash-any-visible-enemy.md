# MOVE-10: a bound Dash may head for any visible enemy, measured in inches (plan)

Written against commit 5bb2c2b (2026-12-18, Claude Code project, planning conversation). No code changed.

**Lane / model / size:** [CODE] [Opus], 45-75 min (a rules reading taken here, the cell filter, the AI's pick, the map caption; MOVE-9 took 17 min Active for the cells alone).

## The finding
`dashCells` (`GameMovement.kt` ~38) narrows a bound Dash (PILGRIM without ELITE, Rulebook p.26; Envious, Court p.28) to the cells nearest the *closest* visible enemy, measured in whole-cell steps (`cheb`). So a Pilgrim with two enemies in sight can only run at the nearer one, and cells a fraction of an inch farther than the best are kept or dropped by rounding.

## The rules (checked on the page)
- Rulebook p.26, PILGRIM: a non-ELITE model taking a Dash ACTION "must end the move as close as possible to an enemy model that was visible to this model at the start of the move", by "the shortest route available that takes it directly towards an enemy model"; Climb, Jump, Jump Down and Dangerous terrain are optional "as long as the route you use to avoid the obstacles is as short as possible"; never within 1" of an enemy; no enemy visible, a normal Dash.
- Court p.28, Envious: the same words for a Yoke Fiend without a Restraining Muzzle.
- Rulebook p.48, Listen Here, Children, and Path of Righteousness (Castigator) lift the bond; `dashPrey` already handles both.

**Reading taken (planner, recommendation; Christian may overrule):** "an enemy model" is any one enemy visible at the start, the player's choice. The bound cells are the union, over each visible enemy E, of the reachable cells that end closest to E (inches, base edge to base edge, as `apart` measures). The player picks a cell from that union; the AI picks the enemy it wants to close on. The route rule ("shortest route ... optional obstacles") is already met by the route search; this plan does not change routes.

## Steps
1. **Failing test first:** `BoundDashTest` (cite Rulebook p.26 and Court p.28): a Trench Pilgrim with two visible enemies, one 10" away and one 14" away in another direction, on an open table; expect cells next to both in `dashCells`. A second case with two cells at the same whole-cell distance but different inches: only the nearer one is kept. A third: Envious Yoke Fiend, same as the first.
2. **`dashCells`:** for each prey E, `best(E) = min over cells of apart-in-hundredths(cell, E)` (use the same measure as `within`/`apart` with the model standing at the cell; add a small helper if none exists, with `Geometry.EPS` tolerance), keep the cells within EPS of `best(E)`, and return the union. Keep the early returns.
3. **AI:** `Ai.kt` takes its Dash from these cells; check how it scores them (grep `dashCells` in `GameTurns.kt` ~391 and `Ai.kt`). It should prefer the enemy it would attack next (its best charge or shot target), falling back to the nearest. No new weights; if the scoring already ranks cells by its own goals, nothing to change: say so in the Outcome.
4. **Map caption:** `dashLimit` keeps "must end as close as possible to an enemy (PILGRIM)"; reword the catalog text in `i18n/en.json` and `es.json` only if it says "the nearest enemy".
5. `DashCellsTest` (MOVE-9) stays green: it compares unbound models only, plus the bound count if it pins one (update that number and say why).

## Tests
`BoundDashTest` (new, quick), `DashCellsTest`, `TrenchPilgrimsV11Test`, `CourtSinTest` (Envy). `quicktest.py --run`, then the quick suite and the slow classes (main code changed).

Commit: `MOVE: MOVE-10 bound Dash heads for any visible enemy, in inches (Rulebook p.26, Court p.28)`.

## Amendment (2026-12-18, MOVE-14)
MOVE-14 (backlog, placed above this item) replaces the cell areas on the screens with a reach field on the ¼" lattice (`sim/ReachField.kt`) (a Dash path is still its own ACTION, separate from the Move: Christian, 2026-12-18). If MOVE-14 is done when this item starts, step 2 applies the bound filter to the Dash field's end points as well as to `dashCells`: for each visible enemy E keep the points whose base ends nearest E (the same inches measure, `Geometry.EPS` tolerance), and the union is what the Dash range shows (MOVE-14 M1 step 3 draws a bound Dash as end-point marks). Add one `BoundDashTest` case on the field. Size: add about 20 min. Model tag unchanged.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T21:37:45-05:00 | 2026-12-18T21:50:26-05:00 | 13m | 4f457bc (PR 61) | done; stale check: small drift |

Started 2026-12-18T21:37:45-05:00 · Resolved 2026-12-18T21:50:26-05:00 · Elapsed 13m · Active 13m

## Outcome (2026-12-18)
**Intent:** a bound Dash (PILGRIM without ELITE, Rulebook p.26; Envious, Court p.28) may head for any enemy visible at its start, the player's choice, measured in inches between the bases.

**Applied solution** (4f457bc, PR 61): `nearestEnds` (`GameMovement.kt`) keeps, for each visible enemy, the ends nearest it, and returns them together. `dashCells` uses it on the cells (`gapIn`). `reachField` uses it on the ¼" points of a bound Dash, so the marks on the map, the ghost and `pointMoveLegal` share one list. The one-ghost limit of a bound Dash stays. Tests: `BoundDashTest` (two enemies, inches against whole cells, an enemy out of sight, the field) and a bound Dash in `GhostPathSessionTest`.

**Differences from the plan:**
- The points are filtered by themselves, not inside the kept cells, so a mark can lie in a cell that `dashCells` leaves out when that point ends nearer the enemy. On open ground there is usually one mark per enemy.
- AI: no change. `Ai.kt` already scores every end cell by its own goals (attacks, charges set up, exposure, objectives). It still ends on cells, not on ¼" points.
- Map caption: no change, it already says "an enemy it sees" in both languages.
- `DashCellsTest` needed no new numbers.

**Left out:** nothing.

**Phone test:** none.
