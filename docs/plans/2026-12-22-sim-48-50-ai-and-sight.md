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

## Outcome (SIM-50, 2026-12-22)
**Intent.** A model in a raised nest could not shoot at enemies close in front, because the sandbags it stands at hid the ground up to about 13".

**Applied solution.** `Sight.looksOver`: an obstacle the model's base touches, its top above the feet and below the eyes, does not block that model's sight; the ground or deck under it does, and so do smoke, walls and everything beyond. `Sight.blocker` takes the looking model's base and feet, so `view`, `cover`, `seesPoint` and the Eye view (`EyeCamera.hit`) agree. `Sight.seenOver`: whoever is seen only that way sees back, partly, and the model behind the obstacle is in Cover. Tests: 8 in `SightTest`.
- An obstacle level with or below the feet is ground (a crate stack looked down from its top hides as before).
- A piece both models touch still gives Cover, though the attacker looks over it.
- BLAST follows Line of Sight, so a model behind sandbags is now hit by blasts on ground it sees over them.
- Points and gun batteries look over nothing (a battery's eyes are below 1" sandbags).
- Speed, 100 games of Scenario I, 5 runs each: median 21.3 s before, 21.9 s after (+2.8%, limit 3%; the runs of one version differ by about 3 s). Seeded games change: that batch went from 68-29 (3 draws) to 59-34 (7 draws), too few games to say the balance moved.

**Left out.** Nothing. **Phone test:** none.
