# SIM-41: the player chooses, and sees, the target of each later AUTOMATIC shot

Written against 6fdc3fb (main, 2026-12-18). Size: about 3 h. Lane and model: [THREAD] [Opus] (also APP: a rules change in the attack loop, a new player choice, and its prompt on the map).

## Why
Christian, 2026-12-18: a Praetor with a heavy flamethrower took a Stigmatic Nun Out of Action, "but still shoot her again", and she ended with a Blood Marker and not Out of Action.

## What the rules say
- Rulebook p.24, AUTOMATIC (X): X Ranged Attacks, resolved one at a time; they may target different enemy models, all within 6" of each other.
- Rulebook p.22: a model taken Out of Action is removed from the battlefield, so it cannot be shot again.

## Cause (read from the code; nothing was run)
The heavy flamethrower is AUTOMATIC 2. In `doShoot` (`GameAttacks.kt`), when the target is no longer alive before a later shot, `automaticNext` (`GamePreviews.kt`) silently picks the nearest other living enemy within 6" of the first target. `resolveAttackCore` adds the FIRE Blood Marker only to a living model. So by the code the Nun who went Out stays Out with no new marker.

**Most likely what Christian saw (not confirmed):** the second attack went to another Stigmatic Nun within 6", who took the Blood Marker, and nothing said so. Less likely: a Communicant's Bodyguard took the first hit, so the Nun was never Out.

Real gaps either way: (a) the switch is not announced; (b) the player never chooses a later target, and cannot move to another enemy while the first still stands, which p.24 allows.

## Steps
1. **Tests first** (new `AutomaticTargetsTest.kt`, citing Rulebook p.24 and p.22, `ScriptedRng`): a Praetor with the heavy flamethrower and two Stigmatic Nuns within 6" of each other, both in range and sight.
   - First shot Out of Action, second a Minor Hit: the first Nun stays `Status.OUT` with no new Blood Marker, the second takes the hit (expected to pass today; it guards the report). If it fails, the report is a state bug: fix that first.
   - The same game: the log names the new target (fails today).
   - A chooser picks the second Nun while the first still stands (fails today).
   - Three enemies, AUTOMATIC 3: every target is within 6" of every other one chosen, not only of the first.
   - FOCUSED FIRE never switches; one legal target asks nothing.
2. **Engine.** Add `automaticTargets(m, w, chosen)`: living enemies in range and sight, within 6" of every target already chosen. Add a chooser hook `automaticTarget(...)` beside `strayShot` in `GameState.kt`; its default keeps today's pick (same target while it stands, else `automaticNext`), so the AI plays as before. Call it in `doShoot` before each later shot. When the target changes, log a note that names the shot's number and the new target (en and es texts).
3. **Player's prompt.** `Prompt.AutomaticTarget` in `InteractiveSession`, following `Prompt.StrayShot` in each place it appears (`InteractiveSession.kt`, `Sidebar.kt`, `GameScreen.kt`, `HudPrompts.kt`, `TestSessions.kt`): tap a marked enemy; the current target is suggested. Ask only when there is more than one legal target. Undo must replay the choice.
4. **Preview.** `automaticPlan` keeps the default pick; its text says a later shot may be moved. `AreaPreviewGapsTest` G2 stays green.

## Checks
`python tools/quicktest.py --run`, the slow `*FullGameStressTest` and `*SimTest`, `gradlew :app:compileDebugKotlin`, `gradlew :app:testDebugUnitTest`, CI.

**Phone test.** 07 smoke check, step 7: with an AUTOMATIC weapon and two enemies close together, the second shot asks for its target.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T01:57:52-05:00 | 2026-12-19T02:19:32-05:00 | 22m | 222a77f (PR 67) | done; stale check: no drift |

Started 2026-12-19T01:57:52-05:00 · Resolved 2026-12-19T02:19:32-05:00 · Elapsed 22m · Active 22m

## Outcome (2026-12-19)
**Intent:** the player chooses, and sees, who each later shot of an AUTOMATIC weapon goes at. Christian reported a Stigmatic Nun taken Out of Action who seemed to be shot again.

**Applied solution** (222a77f, PR 67): `automaticTargets` (`GamePreviews.kt`) lists the legal targets: in range, in sight and within 6" of every target chosen so far. `doShoot` (`GameAttacks.kt`) asks the chooser before each later shot when there is more than one (`BloodChooser.automaticTarget`, `Prompt.AutomaticTarget`); the choice is made on the map or from the list, the current target suggested, and Undo replays it. The log names the new target when a shot moves. The attack preview says the player picks the later targets. Tests: `AutomaticTargetsTest`, `AutomaticTargetPromptTest`.

**The report:** the test for a model taken Out with the first shot passes: it stays Out with no Blood Marker, and the second shot goes to another Nun in reach. No state bug was found; whether a second Nun was near in the reported game is not confirmed.

**Differences from the plan:** each shot now rolls its own Shooting into Melee (p.20), because p.24 resolves every attack with steps 2 to 6 of the sequence and a later target can stand next to a friend. Before, one roll covered all the shots, and a first shot with nobody to stray to ended the attack. The AI's picks are otherwise as before.

**Left out:** nothing.

**Phone test:** 07 smoke check, step 7.
