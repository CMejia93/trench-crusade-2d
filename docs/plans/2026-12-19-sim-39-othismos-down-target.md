# SIM-39: Othismos pushes a Down model only over a ledge (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. A rules reading and one target check, shared with the AI's scoring. About 20-30 min. Compare RULES-10 (6 min) and SIM-33's `staysDown` checks.

## The finding
`GameSultanate.kt` `othismosTarget` (~88) offers Othismos at any single enemy on a base of 40 mm or less in contact with the Bull, Down or not. `othismos` (~96) then pushes it the whole way. SIM-33 made every other blow-back respect p.11 (`staysDown`), but this one does not.

## The rules (checked)
- **Down Results** (Rulebook p.11): "Until a model that is Down stands back up, it cannot be moved for any reason unless it falls (▶ see Falling)."
- **Othismos** (Iron Wall Kalkan, Sultanate p.20): the Bull moves "in a straight line, directly towards the enemy model it is in contact with. The enemy model is pushed in front of the Brazen Bull as it moves along. This move also be used to push a model off a terrain piece, so that it Falls ... but if it pushes the enemy model into contact with another model or a terrain piece more than ½" high, both the enemy model and the Brazen Bull must stop moving, and if it was a terrain piece, an Injury Roll is made for the enemy model." The page says nothing about a Down model. So it does not override p.11 (01: a model's own rule wins only where the two disagree).

## Reading (planner, 2026-12-19; approved by Christian, 2026-12-19)
p.11 lets a Down model move only when it falls. Othismos names exactly that case ("push a model off a terrain piece, so that it Falls"). So a Down model can be the target of Othismos **only when the straight push, within the Bull's Movement, takes it over a drop where it Falls** before anything else stops it: a model, a terrain piece more than ½" high, the table edge, or the Bull's own path being blocked. Otherwise there is no Othismos at a Down model. It cannot be pushed along the ground or crushed against terrain, because that moves it without a fall. A Standing model is pushed as today.

## Design
- Split the push's line from `othismos` into `othismosLine(m, t): OthismosEnd` (no side effects): the cells the enemy passes, and how the push ends (`FALL`, `CRUSHED`, `BLOCKED`, `SPENT`). `othismos` walks that line and applies the effects as today. The AI's own copy of the walk (`Ai.kt` ~516) uses it too, so the two cannot drift.
- `othismosTarget`: a Down enemy qualifies only if `othismosLine(m, it).end == FALL`. The `staysDown` note is written only when the action is actually tried, not on every listing, so the log stays quiet.
- No change to the Bull's own movement or to the AI's worth for a Standing target.

## Steps
1. **Failing tests first** in `Sim12Test` (Othismos's tests), citing Sultanate p.20 and Rulebook p.11:
   - a Down 32 mm enemy in contact on flat ground: `othismosTarget` is null (no Othismos);
   - a Down enemy 2" from a 3" drop, straight ahead of the Bull: Othismos is offered; the enemy is pushed, Falls and takes the Falling roll;
   - a Down enemy with a ½"+ wall straight behind it: not offered (it would be crushed, not fall);
   - a Standing enemy on flat ground: as today.
2. `othismosLine`, `othismosTarget`, `othismos` and `Ai.kt` as in Design.
3. `python tools/quicktest.py --run`. Of the slow classes, `SimTest`.

Commit: `SIM: SIM-39 Othismos pushes a Down model only over a ledge (Rulebook p.11, Sultanate p.20)`.

## Phone test
None.

## Amendment (2026-12-19, SIM-39)
Christian approved the reading above on 2026-12-19 ("approve all"). The heading now says so; nothing else changes.

## Amendment (2026-12-19, SIM-39)
Model tag [Opus] to [Sonnet] before the first session (Christian, 2026-12-19: a rules fix whose plan holds the book reading runs on Sonnet; 01, "IDs and tags"). The 03 entry says so too. If a step turns out harder than written, run it on Opus and note `done (Opus, tagged Sonnet)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
