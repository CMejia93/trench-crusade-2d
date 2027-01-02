# APP-312: the movement line of a FLYING model

Written against ec3bd9c1. **Model:** [Sonnet]. **Size:** 30-45 min, one commit, app only.

**Collisions checked (ec3bd9c1):** APP-299 (backlog, being built on `claude/project-thread-tuwll1`): `Board.kt`, other lines; whoever lands second rebases. APP-298 (backlog): `GameScreen.kt`, other lines. APP-304, APP-305 (findings): `GameScreen.kt`, other functions. Open PRs 146 (APP-164) and 147 (APP-167): old, they rebase on the others.

**Reported (Christian, 2027-01-02, two screenshots):** a Hell Knight of Wrath with Locust Gait (Movement 6"/Flying) plans a 5.5" move from one roof to another. The 3D table draws the line down the walls into the street and up again, as if it climbed.

**Cause (read in the code, not run):** `PathDraw.ground` (`MoveDraw.kt`) gives each stretch of the line the standing height of its cell. Its only exception is `PathView.hops` (APP-295), which `InteractiveSession.pathPreview` leaves empty for a FLYING model (`if (!g.isFlying(m))`). The engine is right: Locust Gait gives the keyword, the route is a flight (`flightSearch`), and the figure is played in an arc (`TravelWay.fly`, MOVE-26). Only the planned line is wrong, for every FLYING model. A Charge's route has the same fault: `HdBoard.kt`, "a planned route", draws straight pieces between its cells at ground height, so they can go through a building.

## Steps
All in `app/src/commonMain/kotlin/tc/app/`. No engine change, so no new `PROTOCOL`.
1. **One helper** in `MoveDraw.kt`: `flightLine(board, travel: Motion.Travel, model: ModelView): List<V3>`: samples `FxPose.way(board, travel, model.baseMm, model.heightMm, flying = true)` with `at(t)` from 0 to 1, a point about every 0.25" and at least 24 (the arc is steep at its ends); `V3(x, y, z)` of each. The line is then the very way the figure will be played: level under a roof or a deck, an arc elsewhere.
2. **Move, Dash and Retreat:** `PathDraw.ground` returns `flightLine(board, walk, model)` when `model.flying`. A path through several ghosts is one arc over them all, as it is played. A Dash keeps its dashes.
3. **Charge:** `RouteDraw` gets `flight: List<V3> = emptyList()`. `GameScreen.kt` fills it where the mover flies, from `Motion.Travel(id, listOf(start) + cells, "charge")`: the picked option, the route under the mouse, and the enemy's charge in `EvadeChoice` / `EvadeWhere` (only if the prompt gives the charger; else leave that one and say so in the Outcome). `HdBoard.kt` draws `flight` instead of the straight pieces when it is not empty, with the amber dashes from the same share of the length as `split`, and the arrowhead on its last piece.
4. **The 2D map** stays as it is: a flight is straight over the ground, and the map has no heights.

## Tests
`PathLayerTest` (its `over` board: 4" ground with a gap to the table):
- `flying = true`: `ground` starts and ends at the standing heights, is never under what it crosses, its top is at least `FxPose.FLY_CLEAR` over the highest thing on the way, and it has no upright piece.
- The same over a wall in the middle of level ground, and with two ghosts (one arc).
- Under a deck it stays below it.
- Not flying: the four APP-295 tests unchanged.
- `flat` is the same, flying or not.
- `flightLine` of a Charge over a building does not go through it.

**Run:** those, the app compile, `:app:testAndroidHostTest` and CI. One screenshot of the 3D table: a Hell Knight with Locust Gait from roof to roof over a street.
Commit: `APP: APP-312 the movement line of a FLYING model is its flight`.
**07:** the smoke check on moving (step 5, "Move") adds: a FLYING model's line arcs over what it crosses, in a Move and in a Charge.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (laptop) | 2027-01-02T09:44:59-05:00 | 2027-01-02T10:05:00-05:00 | 20m | e89db7e9 | done |

## Outcome (2027-01-02)
**Intent:** the planned line of a FLYING model on the 3D table shows the flight, not a walk down the walls and up again.
**Applied solution:** `flightLine` and `flightSplit` (`MoveDraw.kt`) sample the way the figure is played; `PathDraw.ground` uses it for Move, Dash and Retreat, and `RouteDraw.flight` (filled in `GameScreen.kt`, drawn in `HdBoard.kt`) for a Charge, the route under the mouse, a confirmed cell route and the enemy's charge in `EvadeChoice` / `EvadeWhere` (both prompts give the charger). Beyond the plan: no ladder marks on a flyer's line in 3D. Commit e89db7e9; five tests in `PathLayerTest`. Screen check on the emulator with a test build (not committed) where every model flies: a Move from the top of a trench wall to the far side rose over it and came down, with no walk along the ground. It was not checked with a Hell Knight with Locust Gait, nor a Charge on screen.
**Left out:** nothing.
**Phone test:** none (the 07 smoke check's Move step now says a flyer's line arcs).
