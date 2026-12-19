# MOVE-16: a side of raised ground up to 3" high is Open, not a Climb (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. Movement rules, one rule function, the test oracle and a count over the maps. About 30-45 min. Compare MOVE-10 and RULES-10 (short single-rule fixes). The count and the slow movement classes add to it.

## The finding
`GameMovement.kt` ~115: `trenchWall(from, to)` lets a step of up to 3" up or down go as an ordinary move only when one of the two cells is a TRENCH cell. `climbs` (~117) and `falls` (~132) use it. So a 2"-3" steep side of raised ground away from a trench still takes a Climb and its Risky roll. A drop of exactly 3" off it still counts as Falling.

## The rules (Rulebook V1.1, checked)
- **p.30, Raised Ground:** raised ground "is usually treated as being Open terrain for the purposes of movement ... Any steep sides of a piece of raised ground must be climbed if they are more than 3” high (▶ see Climbing). Agree with your opponent before a game what does or does not count as “steep”."
- **p.19, Terrain:** "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs, and other devices meant for climbing - are treated as Open terrain."
- **p.31, Trenches:** trenches are built as corridors between pieces of raised ground "2” to 4” high". So the 3" rule for raised ground and for trench walls is the same rule, seen from two sides.

So a step onto or off a piece of raised ground that rises or drops no more than 3" is Open: no Climb, no Falling, no extra movement. The "what is steep" agreement needs no setting. The app treats every side of raised ground as steep, and that only matters above 3". Slopes and ladders are Open already (`ladderBetween`, MOVE-5).

## Design
In `GameMovement.kt`, next to `trenchWall`:
- `raisedSide(from, to)`: the height difference is at most 3", and the higher of the two cells belongs to a `RAISED_GROUND` feature (`board.featureAt(p)?.kind == FeatureKind.RAISED_GROUND`) with no obstacle on it (`board.obstacleAt(p) == 0`). A step onto a wall, a building or a blocker that stands on raised ground is still a Climb: those are not the ground's side. A step from one level of raised ground to a smaller piece on top of it counts, because both are raised ground (p.30: "smaller pieces of raised ground").
- `openStep(from, to) = trenchWall(from, to) || raisedSide(from, to)`. `climbs` and `falls` use `openStep` where they use `trenchWall` today. The KDoc cites p.19 and p.30. `trenchWall` keeps its name and meaning.
- Nothing else calls `trenchWall` in main code (b3a26bb). Every caller of `climbs` (AI, previews, the session, `climbsOver`) follows by itself.

## Steps
1. **Count first** (an `@Test` or a throwaway `main` in the test tree, not committed if throwaway). Across every map in `Maps`, count the steps between neighbouring cells that change with the fix: a rise of 2" or 3" onto raised ground away from a trench, and drops of 3". Write the count per map in the Outcome. If it is 0, stop: the fix still goes in (for maps to come), but say so to Christian.
2. **Failing tests first** (in `ClimbCostTest`, beside `LadderClimbTest`'s cases):
   - on a small `Board` with a RAISED_GROUND feature 3" high and no trench, a model walks up its side with no Climb (no Risky roll, no climb cost) and walks down it without Falling;
   - the same with a 4" side: a Climb up, and Falling down;
   - a 2" wall obstacle on top of 1" raised ground (3" in all): stepping onto the wall is still a Climb.
   Cite p.30 and p.19.
3. Add `raisedSide` and `openStep`, and switch `climbs` and `falls` to `openStep`.
4. `MovementCostOracleTest.climbsUp` (~31) is the oracle's own copy of the rule. Give it the same raised ground branch so the oracle and the engine agree.
5. `python tools/quicktest.py --run`. Of the slow classes, `HumanMoveStressTest`, `MapPickerTest` and `ScenarioTest` (routes over the real maps).

Commit: `MOVE: MOVE-16 raised ground sides up to 3" are Open (Rulebook p.30)`.

## Phone test
None (the 07 smoke check covers moving on the table).

## Amendment (2026-12-19, MOVE-16)
Model tag [Opus] to [Sonnet] before the first session (Christian, 2026-12-19: a rules fix whose plan holds the book reading runs on Sonnet; 01, "IDs and tags"). The 03 entry says so too. If a step turns out harder than written, run it on Opus and note `done (Opus, tagged Sonnet)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T15:16:00-05:00 | 2026-12-19T15:30:21-05:00 | 14m | ae92b82 | done |

Started 2026-12-19T15:16:00-05:00 · Resolved 2026-12-19T15:30:21-05:00 · Elapsed 14m · Active 14m

## Outcome (2026-12-19)
**Intent.** A step up or down of at most 3" on a side of raised ground is Open terrain: no Climb, no Falling (Rulebook p.30, p.19).

**Applied solution.** `GameMovement.kt`: `raisedSide(from, to)` (height difference at most 3" and the higher cell is in a RAISED_GROUND feature with no obstacle on it) and `openStep` (`trenchWall || raisedSide`); `climbs` and `falls` use `openStep`. `MovementCostOracleTest.climbsUp` got the same branch. Four new tests in `ClimbCostTest` (3" and 2" sides Open, a 4" side still a Climb and a Fall, a 2" blocker on 1" raised ground still a Climb). One difference from the plan: a walk onto a 3" raised side measures 125 hundredths in the test, not 100, because the model stands at its cell's best spot (MOVE-14), so the test asserts "under 200" (a 3" climb would be 300). Quick suite 1,809 passed; slow `HumanMoveStressTest`, `MapPickerTest` and `ScenarioTest` passed (20). Commit ae92b82 (PR 95).

**The count (step 1).** Steps between neighbouring cells that change with the fix (rises of 2-3" and drops of 3" onto or off raised ground away from a trench), per map, both directions: nml-broken-halls, nml-cinder-rise, nml-wire-and-rubble, nml-sunken-lane, nml-smokescreen, no-mans-land, artillery-park, wire-gardens and cathedral 24 rises and 12 drops each; chapel-crossroads 30/18; drowned-meadows 42/20; highlands 172/150; hellmouth 120/60; village 36/24; marsh 46/24; quarry 144/124. Total 1,334 changed steps on 16 of the 19 maps, so the fix matters on the real maps.

**Left out.** Nothing. **Phone test.** None (07 smoke check covers moving on the table).

