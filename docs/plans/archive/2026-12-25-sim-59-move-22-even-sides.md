# SIM-59, MOVE-22: is Cinder Shelf even in Elimination, and a base's spots the same from both sides (plan)

Written against 03649cf5, checked again on be66ad2b (main, 2026-12-24, the planner). No code changed or run.

**Lane, model, size:** both [THREAD] [Opus], best in one thread, SIM-59 first: they use the same tools and build. SIM-59: 45 min if it closes at step 2, else 2-3 h more. MOVE-22: 2-3 h.
**Order:** SIM-59's step 1 before any MOVE-22 change: MOVE-22 changes the games, so "before" numbers cannot be taken after it.
**Collisions checked (be66ad2b):** APP-231 (built, not on main): `LevelLabels.kt`, `LevelDraw.kt`, the app's `Board.kt`; APP-120 (its bundles), APP-218, APP-227, APP-103: `app/` only; APP-146: figures only. No shared file with this plan. TEST-22, RULES-24: new tests and tools only. RULES-23 (finding): `Ai.kt`, other lines, but it changes the games of warbands with an Unholy Trinket: merge it before SIM-59 step 1 or after MOVE-22, not between. DOCS-15 (finding): texts only. The unmerged branches on GitHub are leftovers or named above.

**Amendment (2026-12-25, the planner), rule fixes that change these games:** RULES-23 is merged. RULES-29 (`2026-12-25-rules-25-29-app-235-docs-16.md`) lands before SIM-59 step 1. RULES-27 may change four Court lists: before step 1 or after MOVE-22, never between, and SIM-59 does not wait for it. RULES-25 and RULES-26 change none of the lists played.

**Tools:** `/mnt/project-files/tcsim-requests/sim-48/tools/` (`lean.sh`, `sum.py`: the lean of a table; `TwinProbe.kt`, `GeoProbe.kt`: a position and a table against their half-turn twins; `Seed.java`: new seeds for session tests). SIM-48's Outcome (`docs/plans/archive/2026-12-22-sim-48-50-ai-and-sight.md`) says how they were used. None is ever committed.

## SIM-59: Elimination on the new Cinder Shelf
**Seen:** 274 left, 315 right, 11 draws in 600 games (right +6.8%; chance swings such a run by 4.0%). Before SCENARIOS-18's new ruin SIM-48 read left +5.2%. Scenario I is even.

1. **Measure:** 2,400 Elimination games on Cinder Shelf (`cinder-shelf:skirmish`), new seeds (301 and 302, 1,200 each), sides and first pick balanced; about 40 min on 3 threads. The finding asked for 1,200; twice as many bring chance down to 2.0%. The old 600 do not count towards the answer: they are why the question was asked.
2. **The rule, fixed now:** right minus left under 5% either way over the 2,400: close SIM-59 with the table in the Outcome, no code. Then MOVE-22 as planned.
3. **5% or more:** keep SIM-59 open and do MOVE-22 first, since bases beside the new ruin's walls and floors are the first suspect. Then play the same 2,400 games again. Under 5%: close, MOVE-22 was the cause.
4. **Still 5% or more:** find the cause as SIM-48 did, on this table in Elimination: `TwinProbe` with `cinder-shelf` and `skirmish`, the first choice that differs. Look at what SIM-48 did not have: the corner ruins' decks held by the walls, their ladders and jumps down, and sight through their doors and windows. Fix it at the cause, never with a bonus for a side. A case for `TurnedTableTest`, then the same games once more.
5. If two causes are fixed and the lean is still 5% or more: stop, write what was found, and leave a finding.

## MOVE-22: a base's spots in a cell are the same turned round
**Today:** a cell holds the points 0, 25, 50 and 75 hundredths from its left and top edge (`ClearanceMap.SPOTS`); its right and bottom edge belong to the next cell. The far edge has stand-ins at 99 (`EDGE_SPOTS`, MOVE-4), tried only when nothing else fits. So 0 has no exact twin, and it is tried before the stand-ins:
- Centred at 0 on the edge of a floor, exactly half of the base is on it, which is not "more than half" (Rulebook p.15, Model Placement); at 99 it is a little more. So one side can stand there and the other cannot.
- `canPass` reads a point at 99 from the next cell's lattice point, so from the next cell's height.
- Equal spots go to the lower x, then the lower y, on both halves of the table.

1. **Count first** (`GeoProbe`, every table, bases of 25 to 60 mm): cells where only one of two twins can be stood in, or passed; and spots that differ from their twin's **by more than 0.02"**. The finding's 400 to 600 cells a table may be mostly 0 against 99, one hundredth apart, which no rule can feel: say how many are left. **If no cell and no spot is left, go to step 6.**
2. **Failing test** in `TurnedTableTest`: on every table and for all five base sizes a cell and its twin agree on `stopsIn`, `passesIn` and `passesBetween`, and `spot` gives twin points, exactly.
3. **The points of a cell** become 1, 25, 50, 75 and 99 each way: the nine inner ones first (`SPOTS`), then those on an edge (`EDGE_SPOTS`), nearest the centre first. Both lists are then their own half-turn twins. Points at 0 stay legal where a player puts a base (`canStandAt`, `ReachField`); the game just no longer picks them by itself.
4. **What reads the points:** `canPass` works out a point off the lattice where it is, as `canStop` does; `Geometry.keeps` also keeps 1; the lists of points in `InteractiveSession` (drag, Retreat, deployment) must still offer 0, or a finger loses the points on the line between two cells: give them the lattice points as well. `GameState.standAt` and `ptOf` need no change of their own but the ties below.
5. **Ties:** equal spots are settled by the half of the table the cell is in: from the top left on the left half, turned on the right half, as `platformSpots` does since SIM-48. The same rule in `spot`, `standAt` and `ptOf`; the order is worked out once, not sorted at each call.
6. **`mineWorth`** (`Ai.kt`): distances to an objective use `Board.objectiveSteps`, both for the model and for the piece (the least over its cells), in place of `cheb` to the marker. Test: a mine's worth equals its twin's with the objective in the middle of the table.
7. **Left as it is:** the bare middle objective (a point with 3x3 cells round it, only on tables with no objective pieces). Making it even would change which cells hold it, a rule and not a rounding.

**Speed:** `standAt` and `canStop` run all the time, and more points are now off the lattice. Time 100 games before and after, same seeds and machine: under 3% slower, else keep the off-lattice answers in an array as the lattice's are.

**Seeded games change.** New seeds only where an old game no longer reaches the moment its test checks (`Seed.java`; SIM-48 and SCENARIOS-18 needed `BloodFrenzyPromptTest`, `SkirmisherPromptTest`); no check is loosened. Golden values move in the same commit, and the commit says so. A match saved before may come back different: the game already says so when it is loaded (`MatchMark`), and `PROTOCOL` stays.

**Check the sides after it:** Scenario I and Elimination on Cinder Shelf and Gallows Redoubt, 400 games each, one new seed. The rule: each table under 5% over its 800. Over it: 800 more on another seed, both together. Still over: do not merge, say so.

**Tests:** `TurnedTableTest`, `GeometryTest`, `PlacementScanTest` and `LargeBaseLevelTest` (slow parts too: no spot the Rulebook allows is lost), `ClearanceCopyTest`, `FineSpotTest`, `FineSpotRetreatDeployTest`, `DragSessionTest`, `DeploySnapTest`; then `python tools/quicktest.py --run` and the slow classes of `docs/testing.md` that play whole games. The web check `:engine:wasmJsNodeTest`: the same games as on the JVM.

**If it does not pay:** the count of step 1 small (under 5 cells a table with one side only, and no other spot), and the fix over the speed limit: keep only step 6, close MOVE-22 and say why. It showed no lean in 2,400 games.

Commits: `SIM: SIM-59 <what>` (docs only if it closes at step 2); `MOVE: MOVE-22 a base's spots in a cell are the same turned round`. **Phone test:** none.

## Execution log
SIM-59:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-24T23:42:00-05:00 | 2026-12-25T01:40:00-05:00 | 1h 38m | docs only | done: closed at step 2; stale check: small drift; SCENARIOS-19 changed how Elimination is scored on the way, so the games were scored both ways |

Started 2026-12-24T23:42 · Resolved 2026-12-25T01:40 · Elapsed 1h 58m · Active 1h 38m (the MOVE-22 code was written while the games ran)

MOVE-22:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-24T23:50:00-05:00 | 2026-12-25T02:01:00-05:00 | 1h 51m | d70f333d | done; steps 1 to 6 as planned |

Started 2026-12-24T23:50 · Resolved 2026-12-25T02:01 · Elapsed 2h 11m · Active 1h 51m

## Outcome (2026-12-25)
**Intent.** Tell whether the right side wins more in Elimination on Cinder Shelf (SIM-59), and let a base stand in the same places on both halves of a table (MOVE-22).

**SIM-59: no lean, closed at step 2 with no code.** 2,400 Elimination games on Cinder Shelf (seeds 301 and 302, 1,200 each; on 9ad4a6e6, before MOVE-22). SCENARIOS-19 changes only who wins at the turn limit, so the same games were read both ways:

| Scored by | Left | Right | Draws | Right minus left |
|---|---|---|---|---|
| Victory Points (before SCENARIOS-19) | 1178 | 1182 | 40 | +0.2% (chance: 2.0%) |
| value taken, ☼ as 30 ducats (SCENARIOS-19) | 1194 | 1192 | 14 | -0.1% (chance: 2.0%) |

**MOVE-22, counted first** (11 tables, bases of 25 to 60 mm): 10 to 36 cells a table, all base sizes together, that only one of two twins could be stood in (232 in all, bases of 40 mm and more), 68 cells a 60 mm base passed on one side only, and 1,274 spots more than 0.02" from their twin's, nearly all by a quarter inch. After it: none, and every spot is its twin's exactly.

**Applied solution** (d70f333d, pull request 242). `ClearanceMap.SPOTS` are the nine inner points of a cell, `EDGE_SPOTS` those a hundredth from its edges, on all four sides; `spotsIn` gives them in the order of the cell's own half of the table, for `spot`, `standAt` and `ptOf`. `canPass` works out a point off the lattice where it is; `canStop` keeps those points in an array. `lattice` gives the player's points (0, 25, 50, 75) to the drag, the Retreat and deployment. `mineWorth` measures an objective with `Board.objectiveSteps`. Tests: three new ones in `TurnedTableTest` (every table and base size; spots taken beside and toward other models; a mine's worth); all three failed before.
- **A rule that now reads alike both ways:** a 40mm base may climb a 1" ledge, with 50.8% of it on the ledge (Rulebook p.15, more than half). It was allowed on a ledge facing right and refused on one facing left. `ClimbRoomTest`, which had only the second, now checks both.
- Other tests: `BasePlacementTest` allows the spot a hundredth nearer the wall (inside the 0.01" tolerance); `DiceTimelineTest` works out how far a stopped move got from its line; new seeds in `DiceTimelineTest` (9) and the slow part of `SkirmisherPromptTest` (13 to 20). No golden value moved.
- **Speed:** the same 100 positions (routes and spots of every model) 7.7% faster; 100 whole games +1.4% (limit 3%).
- **The sides after it** (Scenario I and Elimination, real winners; the rule, under 5% a table, was the plan's):

| Table | Games | Left | Right | Draws | Right minus left |
|---|---|---|---|---|---|
| Cinder Shelf (seed 401) | 800 | 390 | 394 | 16 | +0.5% (chance: 3.5%) |
| Gallows Redoubt (seed 401) | 800 | 410 | 368 | 22 | -5.2% (chance: 3.5%) |
| Gallows Redoubt (seeds 401 and 402) | 1600 | 807 | 757 | 36 | -3.1% (chance: 2.5%) |

  The first 800 games on Gallows Redoubt were just over the limit, so 800 more were played, as the plan says; the second 800 read -1.0%.
- Tests run: the quick selection (252 classes, 2,156 tests), 13 slow classes (before the last rebase, which brought only scoring and app changes), `:engine:wasmJsNodeTest`, and the pull request's CI.
- Tools (not committed): `/mnt/project-files/tcsim-requests/move-22/`.

**Left out.** The bare middle objective, as planned (step 7). **Phone test:** none.
