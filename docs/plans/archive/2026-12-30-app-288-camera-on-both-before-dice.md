# APP-288: the camera shows both models and stands still, then the action (plan)

Written against 0e991b1e (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

**Model, size:** [Opus] (3D camera, animation clock, a field on the wire), 2.5 to 3 h, one pull request, two commits, no gate.
**Collisions checked (0e991b1e):** MOVE-28 (being built in `.worktrees/akgv33`, uncommitted): `doCharge`, `Actions.kt`, `InteractiveSession.kt`, `Protocol.kt` (39); this one starts after it is merged. APP-287, RULES-40: `InteractiveSession.kt`, `PROTOCOL`, other lines; ordered. APP-262, APP-263 (findings): `GameScreen.kt`, `RemoteSession.kt`, other functions. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"when an interaction with a target is confirmed, before rolling any dice move/rotate the camera to focus on both active and target units. continue with the success roll or action only after the camera has stopped"

Same day: "when rolling for injury dice center the camera on the model taking the injury. also always when the game is moving the camera, do not perform any rolls"

## Today
APP-253 made the camera go first, but:
1. **The wait is a fixed 450 ms** (`FxTiming.LEAD_MS`), not the camera's arrival. The glide starts some frames later and runs on the frame clock, so on a slow frame the dice start while it still moves.
2. **In 3D the camera does not turn** for a confirmed action: the `fx` effect of `HdBoard.kt` (~456) and `"show"` call `frame`. Only picking a target turns it (`turnTo`), so after a turn by hand, or when the opponent attacks, a wall can hide one of the two.
3. **A followed long shot shows the shooter alone** while its dice roll (`forShooter`, APP-99).
4. **A Charge frames its route only:** `Motion.Travel` does not name the target, and a Charge does not wait (`lead`: no dice).
5. **A spell or ACTION on a target with no dice** waits only when the pair is a new one.
6. **An Injury Roll keeps the framing of its attack.** Hit and injury are two steps of one `RollEvent`, timed by `FxTiming.sequence` with `RESULT_HOLD_MS` (600 ms) between them; the camera moves only once per `Fx`.

## Decided
- It holds for every action with a target, yours and the opponent's, in 2D and 3D: Shoot, Fight, Charge, spells and other ACTIONS. In 2D there is no turn.
- One order: panels close, the camera glides (and turns), it stands still, then the Success Roll, or the action when nothing rolls.
- The view turns only as when aiming (`aimTurn`: one of the two is hidden, or both show at least 1.15 times larger). A view that is already good does not swing.
- **No die starts while the game moves the camera**, for any roll: also one with no target, the later rolls of an action, and one that comes after a question. The player's own drag does not hold the dice.
- **Injury dice** (every step with `DiceStep.injury`, also from a fall, Dangerous ground or a spell): the camera first centres on the model that takes the injury, with the ground round it (`forPrompt`), the view not turned. A BLAST goes from one model to the next. If another model takes the hit (Meat Shield, Bodyguard), it is that one.
- That glide uses the pause in which the hit's result shows, so an attack takes no longer than today unless the camera is late.
- After the last injury dice the camera goes back to both models in the same kind of pause, then the shot or blow plays; not when both are in view already, nor before a followed shot, which has its own camera.
- A drag or pinch during the glide takes the camera: it counts as still, and the dice go. A tap goes straight to the dice, as today.
- At most 1.5 s of waiting for each stop, whatever the camera does.
- Moves, Dashes and rolls without a target: as today. "Camera follows the action" off: no wait and no glide, as today.

## Steps
1. **The charge's target** (engine): `Motion.Travel.target: Int = -1`, set in `doCharge`'s `emitMotion` to `t.id` (after an Evade, the model really charged). `CameraDirector.forFx` adds that model to the points of the route. `PROTOCOL` goes up by one (40 if MOVE-28 is the last before it) with its line; the one before joins `MatchRecord.READS`.
2. **Who waits** (`InteractiveSession.onMotion`): `target` also reads a Travel's; `lead(...)`'s third argument is true for dice, a Strike, or any `target >= 0` other than the actor, so the first action on a target always waits.
3. **When the camera is there** (`HudCamera.kt`, `Board.kt`, `HdBoard.kt`): each pane tells the focus control which `Fx` or `RollLook` it has handled (also when it had nothing to move), and `still(key)` is true once it has and neither glide nor swing runs. In 3D that includes `tc.spinDeg != 0`. Leave `moving` as it is: `PickMarks` uses it.
4. **The dice wait for it** (`GameScreen.kt`):
   - An `Fx` with `leadMs > 0`: from the end of its lead, while `still` is false and under the 1.5 s, its start moves on frame by frame, so no die shows. Move it as `tapDice` does (`play` and `diceClocks.move`; the sounds follow `play`), without starting the pane's framing again. Then one `s.holdFx(id, extra)`, so the game waits as much longer.
   - `extra` is the total: `InteractiveSession` keeps the largest value, `RemoteSession` adds each one to `playUntil`. With a slowed shot (APP-285, ~154) send the sum, and make `RemoteSession` count only what is new.
   - A roll with no animation (`look`): the engine waits up to 1.5 s in `lookFirst`, and the screen ends that with `skipDice()` once `still`, at once if nothing had to move, else not before `LEAD_MS`, once per look. With no screen it waits nothing, as today. A tap does what it does now.
5. **The turn** (`HdBoard.kt`): the `fx` effect and a `RollLook` with two models use `turnTo` instead of `frame`, for shots of two or more models. With a turn, glide and swing take 700 ms; without one, `GLIDE_MS`. A camera locked by APP-237 is not turned.
6. **The followed shot** (`HdBoard.kt` ~466-485): no `forShooter`; both models are framed while the dice roll, then the camera goes to the projectile at launch. That is a cut today; if it looks hard, ease from the table camera over the first 300 ms in `applyCamera`. Remove `forShooter` and `SHOOTER_MS` if nothing else uses them, and adapt the wait before `followShot`.

7. **Injury dice, the timing** (engine): `RollSpan` gets the indexes of its injury steps (`span`, and the open rolls in `awaitAttackDice`). In `FxTiming.sequence` the pause before an injury step, and the one between the last injury dice and the action, is at least `leadMs` when that is over 0, whatever the pace.
8. **Injury dice, the camera** (app): from the pause before each step the pane frames what that step is about: an injury step the roll's `targetId`, else both models; after the last one both again. A pure function in `CameraDirector` (the `Fx`, the rolls, the elapsed time: which shot) so it is tested without a screen. The wait of step 4 applies at the start of every step and of the action, not only at the lead; every shift goes into the one total of `holdFx`, kept under `HOLD_MAX_MS`.
9. **Injury dice with no animation of their own:** `lookFirst` gets `RollLook(null, target)` for an injury. `awaitAttackDice`, when both hit and injury are still to be shown, shows the hit, looks at the target, then shows the injury. `WRACK WITH PAIN` (`GameSpecials.kt` ~981) emits no target: give it `v`, and check that nothing reads its absence.
10. **Every other roll:** `lookFirst` always tells the screen, also when `lead` finds nothing new (a question may have left the camera moving); a still camera ends it at once.

Commit 1 is steps 1 to 6, commit 2 steps 7 to 10.

## Tests
- Engine: `CameraDirectorTest`: a Charge frames its route and its target, also one that falls short; `SHOOTER_MS` lines go. `DiceTimelineTest`: a spell with no dice on the same target as the last action has a lead; the injury roll of one attack has none; a Move has none; `leadMs` 0 is as today. `LoopbackMatchTest`: `Travel.target` crosses the wire and a match saved before still opens; two holds of one `Fx` are not added up.
- `CameraFirstTest`: a camera kept moving past the lead: no strip until it stands, then the dice, and `holdFx` gets the overrun; a camera that never stands: the dice after 1.5 s; a drag during the glide: the dice come; a look ends with one `skipDice` when the camera stands. `Told` needs `holdFx` recorded.
- Injury, engine (`DiceTimelineTest`, `CameraDirectorTest`): hit then injury: both, the target, both; a BLAST on two models: one after the other; a miss never leaves the pair; a fall frames the model that falls; pace 0.25 still leaves `leadMs` before the injury dice; with `leadMs` 0 every time is as today. `HitBeforeQuestionTest`: hit, look, injury, question.
- Injury, app (`CameraFirstTest`): the target is in the middle and the camera stands before the injury dice start; a loose roll sent while the camera moves shows no dice until it stands.
- Same seed, same game with and without the wait.
- The 3D pane has no such test: look at it once, landscape and portrait, after turning the table so that a wall hides the target: a shot, a Fight, a Charge, a spell, an attack of the opponent, a followed shot, and a shot from the Eye view.
- Run: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, `python tools/runtests.py --quick --focus` once, CI.

**07:** smoke step 7 ("✔: the camera shows both models, turning in 3D when a wall hides one, stops, then the dice roll"), step 15 the same for the opponent; "APP-13 (phase 6)": the dice of a followed shot roll with both models in view.

Smoke steps 7, 9 and 15 also: "before the injury dice the camera centres on the model taking the injury".

Commits: `APP: APP-288 the camera shows both models and stands still before the dice or the action`, `APP: APP-288 the camera is on the injured model for the injury dice, and no die rolls while it moves`

## Amendment (2026-12-30, Christian's second request)
Written into the plan above before its first session: the camera on the model that takes an injury (steps 7 to 9), and no roll of any kind while the game moves the camera (steps 4, 8 and 10). The size goes from 90-120 min to 2.5-3 h; the model stays.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T14:01:01-05:00 | 2026-12-30T15:05:57-05:00 | 1h 4m | 95a57078 | done; stale check: small drift |

Started 14:01 · Resolved 15:05 · Elapsed 1h 4m · Active 1h 4m

## Outcome (2026-12-30)
**Intent.** Before an action on a target, yours or the opponent's, the camera shows both models and stands still, then the dice roll or the action plays; for injury dice it is on the model that takes the injury; no die rolls while the game moves the camera (Christian).

**Applied solution.** 95a57078. Engine: `Motion.Travel.target` for a Charge (`PROTOCOL` 42, version 41 still read); every action on another model has a lead; `CameraDirector.stops` and `gates` say where the camera goes during an animation and which moments wait for it; `FxTiming.sequence` leaves the camera time before and after injury dice; `lookFirst` also before an injury with no animation, and after the hit of an attack that asks something; `RemoteSession.holdFx` counts only what is new. App: `FocusCtl.still`, told by both panes; the gate in `GameScreen` puts the start of the dice or the action off until the camera stands, at most 1.5 s, and tells the game; in 3D the view turns when one of the two is hidden. A drag, a pinch or a tap ends the wait. Tests: `CameraDirectorTest`, `DiceTimelineTest`, `HitBeforeQuestionTest`, `LoopbackMatchTest`, `CameraFirstTest`.

**Looked at in 3D** (emulator, a passing log of every wait): shots, a grenade on three models, a Fight and Charges of the opponent, a spell, a followed shot (its 12" lowered for the look) and one from the Eye view, in portrait, and the first ones in landscape with the table turned. The camera stood before every die; it was waited for 0.1 to 0.6 s, up to 1.1 s before a Charge that turned the view.

**Differences.** One code commit, not two: both halves share the same lines. The launch of a followed shot stays a cut. In 2D a glide of nothing is skipped only for these framings: for all of them it broke the aim at a point in portrait (`TargetRowTest`).

**Left out.** Nothing. **Phone test:** none (smoke steps 7, 9 and 15).
