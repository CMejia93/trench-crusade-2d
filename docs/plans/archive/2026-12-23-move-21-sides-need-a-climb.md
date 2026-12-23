# MOVE-21: the sides of stairs and platforms need a Climb (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet], about 60 min. One rule function, its tests and a count over the maps. It changes the games the AI items measure: before SIM-52, SIM-51, SIM-46, SIM-44 and SIM-48, never beside them or SIM-53.

## Christian's finding (2026-12-23)
"units are able to climb stacked blocks that form stairs with no risky roll (units climb stairs that measure more than 1" high from the sides). only laders, ramps, ropes, and stairs should be able to be climbed with no risky roll but still respect the rules that Terrain up to 1" high does not require a risky climb".

## Cause
MOVE-16 (2026-12-19): `raisedSide` (`GameMovement.kt` ~128) makes every side of RAISED_GROUND up to 3" Open. Stair cells, mesas, platforms, bastions and gun decks are all RAISED_GROUND, so their 2" and 3" sides are walked up.

## The rules (Rulebook V1.1)
- p.19: "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs, and other devices meant for climbing - are treated as Open terrain."
- p.30, Raised Ground: "Any steep sides of a piece of raised ground must be climbed if they are more than 3” high (...). Agree with your opponent before a game what does or does not count as “steep”."

**The difference.** Christian's rule is stricter than p.30, which leaves sides of raised ground up to 3" Open. Asked on 2026-12-23, Christian confirmed his stricter rule. Trench walls stay Open up to 3" (p.19).

## Steps
1. **Count first,** as MOVE-16 did: per map, the steps that change, and whether each Deployment Zone, objective and flat top can still be reached with no Risky roll. Every one that could be before and cannot now goes in the Outcome. A Deployment Zone or an objective cut off: stop and report.
2. **Failing tests** (`ClimbCostTest`): the side of a stair 2" and 3" up is a Climb, its front (1" a step) is Open; a 3" platform is a Climb without a ladder and Open with one; a 1" side is Open; both sides of a zone parapet stay Open up to 3"; a 3" drop off a platform is a Fall. MOVE-16's tests for 2" and 3" sides change to this rule, citing it.
3. `raisedSide`: true only when the higher cell is part of a trench's bank: `Maps.isParapet(feature)` or a TRENCH_CORRIDOR piece. Everything else follows from `openStep` (climbs, falls, previews, AI). The KDoc says why it is stricter than p.30.
4. `MovementCostOracleTest` (~46): the same branch in the oracle.
5. The rules text: search the in-app text, English and Spanish, for raised ground up to 3" and correct it.
6. `python tools/quicktest.py --run`, then `HumanMoveStressTest`, `MapPickerTest` and `ScenarioTest`. Golden values that change go in the same commit. 100 AI games of Scenario I before and after: wins, length, time.

Commit: `MOVE: MOVE-21 the sides of stairs and platforms need a Climb`. No phone test.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T01:01:18-05:00 | 2026-12-23T01:31:40-05:00 | 30m | 2c74437c | part: steps 1-6, three tests left |
| 2 | 2026-12-23T02:40:42-05:00 | 2026-12-23T03:15:00-05:00 | 34m | PR 218 | done (Opus, tagged Sonnet) |

Started 2026-12-23T01:01:18-05:00 · Resolved 2026-12-23T03:15:00-05:00 · Elapsed 2h 14m · Active 1h 4m

## Outcome (2026-12-23)
**Intent.** Only ladders, ramps, ropes, stairs, trench walls up to 3" and terrain up to 1" are taken with no Risky roll (Rulebook p.19; stricter than p.30, Christian's rule).

**Applied solution.** `raisedSide` (`GameMovement.kt`) is true only for a side of a trench's bank: a zone parapet or a TRENCH_CORRIDOR piece, up to 3", with no obstacle on it. Every other side of more than 1" is a Climb unless it has a ladder, and a 3" drop off one is a Fall. The oracle has the same branch. Seven tests in `ClimbCostTest` (stairs from the side and the front, platforms with and without a ladder, a 1" side, banks, the parapets of a real table, a blocker on a bank).
- **The outer side of a trench piece's bank is Open now too;** MOVE-16 covered only RAISED_GROUND.
- **The rules text needed no change:** the legend and the guide already say that more than 1" is climbed.
- `ForcedMovesTest`: its Open 3" side is a trench bank now.
- `DragSessionTest`: the test compared the ruler with the route to the point asked for, not to the one the drag settled on. The ruler was right.
- `DiceTimelineTest` plays seed 2 and `SkirmisherPromptTest` seeds 1-3: in the old ones the AI no longer attacked, or charged no Skirmisher.

**The count (step 1),** steps between neighbouring cells on the battlefield, 32mm base, before and after:

| Table | Climbs | Falls |
|---|---|---|
| gallows-redoubt | 746 to 824 | 610 to 664 |
| cinder-shelf | 576 to 668 | 454 to 496 |
| barracks-row | 806 to 840 | 622 to 640 |
| shattered-abbey | 860 to 938 | 680 to 734 |
| forward-saps | 500 to 524 | 468 to 480 |
| crossing-saps | 552 to 606 | 468 to 504 |
| burnt-convoy | 650 to 704 | 482 to 524 |
| angels-rest | 654 to 708 | 534 to 570 |
| four-towers | 774 to 828 | 622 to 664 |
| buried-sap | 598 to 652 | 468 to 510 |
| smoke-hollow | 712 to 790 | 628 to 682 |

Every Deployment Zone, objective and flat top (4 cells or more) that could be reached with no Risky roll still can. Shattered Abbey's two fallen spires could not before either: they are climbed by design.

**100 games of Scenario I,** the lists of SIM-53, same seeds:

| | Before | After |
|---|---|---|
| Wins, Sultanate-New Antioch (draws) | 73-20 (7) | 75-19 (6) |
| Turns | 3.99 | 3.98 |
| VP per game | 13.30-9.42 | 13.46-9.10 |
| Time, median of 3 | 28.1 s | 25.6 s |

Runs of one version differ by up to 2.8 s, so the time says only that it is no slower.

**Tests.** `quicktest.py`: 921 passed, 2 failed (the two old seeds, which pass with the new ones). Slow `HumanMoveStressTest`, `MapPickerTest`, `ScenarioTest`, `MovementCostOracleTest`, `MapsTest`, `PlacementScanTest`: 44 passed.

**Left out.** TEST-17 (finding): two seeds where the dice animation changes the game. **Phone test:** none.
