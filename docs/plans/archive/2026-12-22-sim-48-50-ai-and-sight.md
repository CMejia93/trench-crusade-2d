# SIM-50, SIM-48: seeing over low cover, Cinder Shelf's lean (plan)

Written against 760b29a (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** each its own thread, [THREAD] [Opus]: SIM-50 1.5-2 h, SIM-48 2-3 h (mostly games). SIM-48 never runs beside another item that measures the AI (SIM-45, SIM-46, SIM-44).

## SIM-50: a model touching low cover sees over it
**Christian's choice (card, 2026-12-22):** "Yes, it sees over low cover": models in raised nests can shoot at enemies close in front and be shot back at, always in cover.

**Books:** Rulebook p.15: "stoop down and take a look from behind the attacking model and check if it can see any part of the target". P.19: a target is in Cover when a piece it touches partly blocks the view. Nothing says how a model looks over cover it touches, so this is a house reading.

**Today:** `Sight.view` draws the line from the eyes over the middle of the base. Behind 1" sandbags on a raised top, a 1.5" model first sees a man on the ground at about 13".

1. A cover obstacle does not block the sight of a model whose base touches it (`Geometry.CONTACT`) when its top is below that model's eyes. Only the obstacle: the ground, walls, decks and pieces beyond it block as before.
2. Both ways: if the model behind it sees an enemy only by this rule, the enemy sees it too, partly, and it is in Cover.
3. One place, `Sight.blocker` with the viewer's touching cells passed in, so `view`, `cover`, `seesPoint`, the Eye view and the aim line agree. The cache key does not change: contact follows from the place and the base already in it.
4. Tests: the nest on a 3" parapet with a 32 mm trooper against a man at 2", 6" and 13"; a Hell Knight; a gun deck; no change behind a 2" wall fragment taller than the eyes, or one cell away from the sandbags; seen from both ends. `SightTest` and the cover tests stay green.
5. Speed: `Sight` runs millions of times in a batch. Time 100 games before and after; under 3% slower.

## SIM-48: the right side wins more on Cinder Shelf
The table is half-turn symmetric, yet the right side won 197 to 171 in 384 games on new seeds. SCENARIOS-14 has since changed every table's trenches.

1. **Measure again first,** on today's tables: 400 games on Cinder Shelf and 400 on Gallows Redoubt as the control, sides and first pick balanced. If the lean is under 5% of the games, close it.
2. **Find the asymmetry with turned games:** play a position and its half-turn twin with the same dice and compare each choice. The first choice that differs names the cause. Look in this order: `Deployment.aiChoose` and the Infiltrators' choice, `allMovePlans`, `perches`, the routes in `GameMovement`, then the cells of each piece and its twin.
3. Suspects: ties settled by scan order (top left first), which the small random term does not reach when scores differ by rounding, and hash-set order.
4. Fix at the cause: break ties by the distance from the model's own table edge, not by x and y. Seeded games will change, so update the golden values in the same commit and say so.
5. Test: on three tables, a deployment and one Activation choice equal those of their half-turn twins.
6. Measure again: a lean under 5% on Cinder Shelf and none new on Gallows Redoubt.

Commits: `SIM: <ID> <what>`. Tests: `python tools/quicktest.py --run` plus the slow AI classes in `docs/testing.md`. **Phone test:** none.

## Execution log (SIM-50)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Opus 5.6) | 2026-12-22T20:50:42-05:00 | 2026-12-22T21:11:48-05:00 | 21m | 691dea97, 9c8e0197 | done; stale check: small drift |

Started 2026-12-22T20:50:42-05:00 · Resolved 2026-12-22T21:11:48-05:00 · Elapsed 21m · Active 21m

## Execution log (SIM-48)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Opus 5.6) | 2026-12-24T11:51:00-05:00 | 2026-12-24T13:07:36-05:00 | 1h 16m | e23216cd | done; stale check: small drift |

Started 2026-12-24T11:51:00-05:00 · Resolved 2026-12-24T13:07:36-05:00 · Elapsed 1h 16m · Active 1h 16m

## Outcome (SIM-50, 2026-12-22)
**Intent.** A model in a raised nest could not shoot at enemies close in front, because the sandbags it stands at hid the ground up to about 13".

**Applied solution.** `Sight.looksOver`: an obstacle the model's base touches, its top above the feet and below the eyes, does not block that model's sight; the ground or deck under it does, and so do smoke, walls and everything beyond. `Sight.blocker` takes the looking model's base and feet, so `view`, `cover`, `seesPoint` and the Eye view (`EyeCamera.hit`) agree. `Sight.seenOver`: whoever is seen only that way sees back, partly, and the model behind the obstacle is in Cover. Tests: 8 in `SightTest`.
- An obstacle level with or below the feet is ground (a crate stack looked down from its top hides as before).
- A piece both models touch still gives Cover, though the attacker looks over it.
- BLAST follows Line of Sight, so a model behind sandbags is now hit by blasts on ground it sees over them.
- Points and gun batteries look over nothing (a battery's eyes are below 1" sandbags).
- Speed, 100 games of Scenario I, 5 runs each: median 21.3 s before, 21.9 s after (+2.8%, limit 3%; the runs of one version differ by about 3 s). Seeded games change: that batch went from 68-29 (3 draws) to 59-34 (7 draws), too few games to say the balance moved.

**Left out.** Nothing. **Phone test:** none.

## Outcome (SIM-48, 2026-12-24)
**Intent.** Cinder Shelf is the same table turned half way round, so neither side should win more on it, yet the right side did.

**Measured first** (d974ac02; the AI against itself, 194 templates of at most 14 models, each pair played both ways round, Scenario I and Elimination, 400 games a table): Cinder Shelf 178 left, 212 right, 10 draws (right +8.5%); Gallows Redoubt 210, 182, 8 (left +7.0%). One such run swings by about 5% by chance.

**Causes** (found by comparing each score, route and spot with its turned twin):
1. The AI measured objectives to the marker's cell. The middle of the table lies between four cells, so the marker is a cell nearer the right and bottom edges. In Scenario I, 1181 of 8383 turned Moves were scored differently; 22 of 7068 after causes 1 and 2 were fixed.
2. `Board.platformSpots` took each platform block's top left corner, whichever side looked at it.
3. Straight runs were computed from their leftmost end and equal routes settled from the top left, so a few ways existed for one side only.
4. Equal places (deployment, Infiltrators, charge ends, Dashes that set up a Charge) went to the first in scan or hash order.

**Applied solution** (e23216cd). `Board.objectiveSteps` measures to the objective's area. `platformSpots` reads each half of the table from its own edge. `Board.lineFrom` computes a run from the mover's end. `NodeOrder`, `placeOrder` and `Deployment.fromOwnEdge` settle equals from the model's own table edge. Test: `TurnedTableTest` (objectives; platform spots on every table; routes; deployments and one first choice on three tables against their turned twins).
- **Seeded games change.** "Before" numbers older than e23216cd no longer count. New seeds in `BloodFrenzyPromptTest`, `SkirmisherPromptTest`, `PointTargetSessionTest`, `DiceTimelineTest` and `CoverViewTest`: their old games no longer reached the moment they check. No check was loosened.
- **Measured again** (seeds 101 and 102 together, Scenarios I, XII and Elimination on Cinder Shelf, I and Elimination on Gallows Redoubt; the rule, both tables under 5% over all games, was fixed before the second run):

| Table | Games | Left | Right | Draws | Right minus left |
|---|---|---|---|---|---|
| Cinder Shelf | 1600 | 783 | 784 | 33 | +0.1% (chance: 2.5%) |
| Gallows Redoubt | 800 | 385 | 389 | 26 | +0.5% (chance: 3.5%) |

  By scenario Cinder Shelf reads I +4.0% (600), XII +2.0% (400), Elimination -5.2% (600; chance 4.1%): opposite signs, each about one swing of chance or less than one and a half.
- Tests: the quick selection (260 classes, 2,103 tests; the five classes above re-run after their new seeds) and 15 slow classes.

**Left out.** Twins are not identical in every case: the grid a base is placed on is itself uneven (MOVE-22, finding). It showed no lean in the games. **Phone test:** none.
