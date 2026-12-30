# APP-292: an X on the ghost base where it touches another base or terrain (plan)

Written against 2d4e7683 (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 75 to 100 min, one pull request, no gate.
**Waits:** none.
**Collisions checked (2d4e7683):** RULES-40, APP-287 (PR 427, open): `GameScreen.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, other lines; start after it is merged or rebase, `PROTOCOL` takes the next number. MOVE-29 (backlog): `PROTOCOL`, and it changes routes, not where a base is put down; whichever is second rebases. APP-288, APP-291 (backlog): `GameScreen.kt`, `HdBoard.kt`, `Board.kt`, other functions. APP-289 (backlog): none. APP-263 (finding): `RemoteSession`, none. RULES-39 (finding): `chargeSearch`, none. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"when any of the player's model performs an move action (dash/move/retreat/charge) when chosing the target point of movement draw small X on the preview ghost base where the base touches another base or a terrain piece."

## Today
- **Move, Dash:** ghosts of a `GhostPath`, drawn by `drawGhostPath` (`MoveDraw.kt`, 2D) and in `HdBoard.kt` ~1026 (3D).
- **Retreat:** a drag shows one ghost ring (`DragSnap`: `drawGhost` in `Board.kt` ~1811, `HdBoard.kt` ~1048). A tap shows only the route, no ghost.
- **Charge:** the player picks a target, not a point. Only the route is drawn (`RouteDraw`), with no ghost.

## Decided
- **Touching** is what the engine already counts as contact: a gap of at most `Geometry.CONTACT` + `EPS` (0.3"; bases stand on a 1/4" grid, so they are seldom flush).
- **Where:** on the ghost's rim, at the point nearest what it touches. One X for each base; for terrain one for each side touched, so two in a corner.
- **Which bases:** every model on the table but the moving one: friend, enemy, neutral, Down. Not one more than 1" higher or lower, nor one the ghost stands on (the Dragon's back).
- **Which terrain:** what rises at least 1/2" above the ghost's feet, as for Cover (`Sight.rises`), and Impassable cells, gun batteries included. Not flat ground (wire, mud, craters), a drop, the table edge, markers, a deck overhead, or cells the base stands partly on.
- **Which ghost:** the one under the finger, else the last one, where the model would end. None on a red ghost (out of reach) or on the ghosts of deployment.
- **Look:** bone white with a dark edge, about 0.12" to each side, never under 4 dp. Crimson stays for "not allowed" (`climbMark`).
- **Retreat by tap** gets the ghost a drag has.
- **Charge** gets a ghost where it would end if the Charge Bonus is enough for the whole route, shown with the route. A charge that rolls less may end elsewhere, as today.

## Steps
1. **Engine, the points:** new `engine/.../play/BaseContacts.kt`, a pure function of what a screen has (`ViewState`, `Board`), so it asks the game nothing and works online: `BaseContacts.of(board, models, moverId, at: Pt, baseMm, heightMm): List<Pt>`.
   - Bases: `Geometry.gap` between -`EPS` and `CONTACT` + `EPS`, stand heights (`Board.standHeight` plus `ModelView.lift`) at most 1" apart; the rim point towards the other centre.
   - Terrain: the cells round the base as `ducks` walks them (`GameAttacks.kt` ~96: `board.levels`, no deck overhead), `Sight.rises` or not `passable`, `Geometry.baseToCell` at most `CONTACT` + `EPS`, not in `Geometry.overlapped`. Keep a cell only if none of its four neighbours in that list is nearer; points under 0.3" apart become one.
2. **Engine, the end of a Charge:** `Option.endsAt: Pt?`, filled where `route` is (`InteractiveSession.kt`, `charges`): `g.standAt(plan.cells.last(), m, t.at)`, what `doCharge` uses. `PROTOCOL` up by one, the old number into `MatchRecord.READS`.
3. **Drawing:** `contactMark(o, k)` beside `climbMark` in `MoveDraw.kt`, used by both views.
   - `PathDraw.contacts`, lazy: for ghost `held ?: lastIndex`, empty when it is lost. Drawn after the ghosts in `drawGhostPath`, and in `HdBoard.kt` after the rings, with `onGround`.
   - Retreat: the same for `drag.ghost` when `drag.startOk == null`, in `drawGhost` and in `HdBoard.kt`. `DrawScope` code computes nothing: the points are remembered in `GameScreen.kt` by ghost and view, and passed in.
4. **Retreat by tap** (`GameScreen.kt` ~868): call `placeGhost` with the tapped point. A second tap on the same cell still confirms: compare `to`, not the whole action, and send the waiting one.
5. **Charge:** `RouteDraw` gets `ghost: Pt?`, the model and its contacts from `shownOption.endsAt`. 2D: `ghostToken`. 3D: the ring, and the standing figure through `renderer.setGhosts`, as a path has. It goes when the target is dropped or the charge starts. No ghost on the route of an enemy's charge (`EvadeChoice`).
6. Guide text `guide.move_walk_up_to_your` (en, es), one sentence: an X on the see-through base marks where it touches a base or terrain.

## Tests
- `BaseContactsTest` (engine; Rulebook p.15, "In Contact"): open ground, none; a friend and an enemy touched, one X each at the right rim point; gaps of 0.30" and 0.35"; a flat wall, one X for a 25 mm and for a 60 mm base; a corner, two; a crate stack beside it, one, and standing on it, none; wire and a drop, none; a model on a 3" ledge beside it, none; under a deck, none for the deck; the mover's old place, none.
- `GhostScreenTest` or `GhostPathSessionTest`: `endsAt` of a Charge is where `doCharge` puts the model with a full bonus, plain and over obstacles.
- `PathLayerTest`: contacts of the held ghost, else the last; none when lost.
- App: a Retreat tap lays a ghost and a second tap Retreats; an armed Charge shows its ghost, and dropping it takes the ghost away.
- Saved matches: the previous `PROTOCOL` still loads (`SavedMatchTest`).
- Run: `python tools/quicktest.py --run` while working; at the end `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, `python tools/runtests.py --quick --focus` once, CI.
- Looked at once, 2D and 3D: a ghost in a wall corner beside a friend, and a Charge. The X must be readable at the farthest zoom and not hide the figure.

**07:** smoke step 5 adds: "Where the see-through copy touches a wall or another base, a small white X marks it (APP-292)". Step 8 adds: "a see-through copy shows where the Charge would end".

Commit: `APP: APP-292 an X where the ghost base touches a base or terrain`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC thread, secondary account) | 2026-12-30T14:47:00-05:00 | 2026-12-30T15:45:55-05:00 | 58m | 19ead271, 16562328 | done; stale check: small drift |

## Outcome (2026-12-30)

**Intent.** A small X on the ghost base of a Move, Dash, Retreat or Charge where it would touch another base or a terrain piece.

**Applied solution.** `BaseContacts` (engine/play) works the points out from the view and the board; `contactMark` draws them in both views. A Retreat tap lays a ghost, and a Charge has a ghost where it would end (`Option.endsAt`, protocol 43).

**Different from the plan.** Cells the base reaches into are not left out: a base may overhang the foot of a 3" trench wall, and leaving those cells out marked the wall's neighbours instead of the wall.

**Checked.** 2D and 3D in the emulator (a ghost against a trench wall beside a friend). The Charge ghost's drawing was looked at with a throwaway build that placed it by hand, not in a real Charge; its end point is covered by tests. No app test covers the armed Charge's ghost.
