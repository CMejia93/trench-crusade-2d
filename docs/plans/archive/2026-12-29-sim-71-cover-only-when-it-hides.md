# SIM-71: Cover only from a piece that is touched, in the way and as wide as the base (plan)

Written against e284bb47 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], about 1 h 15 min, one pull request, no gate. No book reading left.
**Order:** before SIM-69, which gives low cover its drawn shape in `Sight.kt`.
**Collisions checked (e284bb47):** SIM-69: `Sight.kt`, ordered after this. APP-269: `PROTOCOL` and `MatchRecord.READS`, whichever comes second takes the next number. APP-271: only calls `Sight`. SIM-67, SCENARIOS-39, SCENARIOS-40 (findings): measured AI games, their numbers may move a little. Open PRs 146 (APP-164) and 147 (APP-167): app only. Other unmerged branches: leftovers of merged work.

## Christian's finding (2026-12-29)
Cover triggers without contact with a piece that fulfils the rule. The piece must be over 0.5" high, match the base's width and block part of the body; an attacker on the flank, from whose view it hides nothing, gives no Cover.

## The rule (Rulebook, Terrain Types, p.19; Defended Obstacle, p.21)
"on or in contact with" a piece at least 1/2" high and at least as wide as the base, which "partially blocks the Line of Sight". The same as Christian's reading: standing on a piece is contact, not Cover by itself. (He says over 0.5", the book at least; every obstacle here is 1" or more, so nothing changes.)

## Today
1. **Standing on a piece is always Cover.** `GameState.inCover` returns true at once on `Board.onCover`: the target's cell is an obstacle (rubble, rocks, a crate stack, a wreck, a wall's ledge) as wide as the base. It never asks whether anything is in the way, so a model on top in plain view has Cover from every side. Left from MOVE-3 (2026-12-12). `batteryCover` and `cacheContext` do the same.
2. **Seen only over its own cover:** `Sight.cover` returns `seenOver` without the width test, so a 50mm base behind one 1" barrel can get Cover.
3. **Width adds up pieces:** `runWidth` walks over every touching cell that rises, whatever piece it is, so two narrow pieces side by side count as one wide one.
4. **Flank:** the test is there and right for whole cells, but low walls and sandbags fill their cell for the rules and 0.35" of it in the drawing. That is SIM-69, not this.

Right already: contact, height, the piece nearest the target, the Cover shields on screen (they ask `inCover`).

## Decided
- Christian's message replaces MOVE-3's "still give cover when stood in". Rubble and rocks stay standable. A model on them has Cover only from something that rises 1/2" over its feet and hides part of it.
- Contact stays 0.3" from the piece's cell: a base cannot enter the cell, and stand spots are 1/4" apart.
- Unchanged: a deck over more than half the base (Christian, 2026-12-21), solid parts (SIM-70), and the COVER Keyword (Fortify, Dug In, water, gear), which holds from every side.

## Steps
1. **Failing tests first** (list below), to see each fault.
2. **`onCover` goes:** remove it from `GameState.inCover`, `batteryCover` (`GameBattery.kt`) and `cacheContext` (`ScenarioTasks.kt`), then delete it from `Board.kt`. `Sight.cover` already handles a target on a piece: `rises` counts from its feet. `Board.targetInCover` stays: only `MapValidator` and tests read it. Correct the KDocs of `inCover` and `Sight.cover`.
3. **Width when seen only over cover:** in `Sight.cover`, where `!seen`, `seenOver` must be true and one of the blocking cells found must pass the same `runWidth` test (or `part` be true). `seenOver` itself does not change: `view` uses it for sight.
4. **One piece:** `runWidth` goes on only into a cell of the same feature (`featureAt`) or where `lineGoesOn` says it is one line (sandbags laid end to end). Bare test boards have no features, so they do not change. `sheltered` shares it (Non Pavebo, Court p.17). Correct the KDoc of `lineGoesOn`, which says only drawing asks it.
5. **The AI must not look for Cover that is gone:** `Ai.kt` ~614, remove the bonus for ending on a COVER or BLOCKER cell (`exposureAt` weighs the real Cover). `Deployment.kt` ~114, a shooter's +1.5 goes to a cell with a `Sight.rises` cell next to it on the enemy's side, not to one on the obstacle; ~316, drop "stands on it" and count COVER neighbours with BLOCKER and WALL.
6. **`PROTOCOL`** one up, the old number into `MatchRecord.READS`, as SIM-70 did.

## Tests
- `SightTest` (p.19): on a 3 by 3 heap of rubble, seen in full from four sides: no Cover. The same with sandbags in front that rise over its feet: Cover from that side only. A 3" line of sandbags: Cover from across it, none from along it or from behind the target. A 50mm base seen only over one 1" barrel: seen, no Cover; over a 2" wide one, Cover. Two pieces of 1" side by side: Cover to 25mm, none to 40mm; one piece of 2": Cover to 40mm.
- One test each for the gun battery and the cache.
- `ObstacleSqueezeTest`, `p19 rubble and rocks stay standable and still give cover when stood in`: becomes "stay standable, and give no Cover to a model on top in plain view".
- `CoverViewTest`: no shield for a model on a crate stack in the open. `CourtSinTest` stays green (Non Pavebo asks for Open terrain, another rule).
- Other tests with a target standing on an obstacle: check that the rule, not a fault, moved them.
- `python tools/runtests.py --quick --focus` once, the slow classes that `docs/testing.md` names for Cover, CI.
- 400 AI games before and after on two tables, one with much rubble, the same seeds: each side's wins within 5 points, else a finding. Note the share of shots at a target in Cover, before and after.

**07:** none.

Commit: `SIM: SIM-71 Cover only from a piece in the way, as wide as the base (Rulebook p.19)`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-29T07:42-05:00 | 2026-12-29T08:14-05:00 | 32m | 8e4124a0 | done |

Started 2026-12-29T07:42-05:00 · Resolved 2026-12-29T08:14-05:00 · Elapsed 32m · Active 32m

## Outcome (2026-12-29)
**Intent:** Cover only when a touched piece at least 1/2" high and as wide as the base hides part of the body (Rulebook p.19); standing on a piece is contact, not Cover by itself.
**Applied solution:** as the steps: `Board.onCover` is gone; a model seen only over its cover needs the width too; `runWidth` goes on only within one piece or line; the AI and deployment no longer seek obstacles to stand on; `PROTOCOL` 33, since APP-269 took 32 (32 still opens). PR 375.
**Tests:** six in `SightTest`, one in `CoverViewTest`, `ObstacleSqueezeTest`'s rubble test reversed. Three older tests had the target standing on its cover and now put it behind the piece (`AiValueTest`, `FactionGapsTest`, `RulebookV11Test`): the rule moved them, not a fault. `CourtSinTest` and `SimTest` green.
**Measured, 400 AI games before and after, the same seeds (Mine Crater, the table with most rubble, and Crossroads), wins of side A:** 63.75% to 59.75%, 60.5% to 61.5%. Both within 5 points. Shots at a target in Cover: 24.8% to 13.4% and 9.6% to 9.4%.
**Left out:** low walls and sandbags drawn narrower than their cells are SIM-69 (backlog).
**Phone test:** none.
