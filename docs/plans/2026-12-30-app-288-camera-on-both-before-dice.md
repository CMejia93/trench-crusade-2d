# APP-288: the camera shows both models and stands still, then the action (plan)

Written against 0e991b1e (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

**Model, size:** [Opus] (3D camera, animation clock, a field on the wire), 90 to 120 min, one pull request, no gate.
**Collisions checked (0e991b1e):** MOVE-28 (being built in `.worktrees/akgv33`, uncommitted): `doCharge`, `Actions.kt`, `InteractiveSession.kt`, `Protocol.kt` (39); this one starts after it is merged. APP-287, RULES-40: `InteractiveSession.kt`, `PROTOCOL`, other lines; ordered. APP-262, APP-263 (findings): `GameScreen.kt`, `RemoteSession.kt`, other functions. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"when an interaction with a target is confirmed, before rolling any dice move/rotate the camera to focus on both active and target units. continue with the success roll or action only after the camera has stopped"

## Today
APP-253 made the camera go first, but:
1. **The wait is a fixed 450 ms** (`FxTiming.LEAD_MS`), not the camera's arrival. The glide starts some frames later and runs on the frame clock, so on a slow frame the dice start while it still moves.
2. **In 3D the camera does not turn** for a confirmed action: the `fx` effect of `HdBoard.kt` (~456) and `"show"` call `frame`. Only picking a target turns it (`turnTo`), so after a turn by hand, or when the opponent attacks, a wall can hide one of the two.
3. **A followed long shot shows the shooter alone** while its dice roll (`forShooter`, APP-99).
4. **A Charge frames its route only:** `Motion.Travel` does not name the target, and a Charge does not wait (`lead`: no dice).
5. **A spell or ACTION on a target with no dice** waits only when the pair is a new one.

## Decided
- It holds for every action with a target, yours and the opponent's, in 2D and 3D: Shoot, Fight, Charge, spells and other ACTIONS. In 2D there is no turn.
- One order: panels close, the camera glides (and turns), it stands still, then the Success Roll, or the action when nothing rolls.
- The view turns only as when aiming (`aimTurn`: one of the two is hidden, or both show at least 1.15 times larger). A view that is already good does not swing.
- The rolls of one attack still follow each other with no new wait (APP-253).
- A drag or pinch during the glide takes the camera: it counts as still, and the dice go. A tap goes straight to the dice, as today.
- At most 1.5 s of waiting, whatever the camera does.
- Moves, Dashes and rolls without a target: as today. "Camera follows the action" off: no wait and no glide, as today.

## Steps
1. **The charge's target** (engine): `Motion.Travel.target: Int = -1`, set in `doCharge`'s `emitMotion` to `t.id` (after an Evade, the model really charged). `CameraDirector.forFx` adds that model to the points of the route. `PROTOCOL` goes up by one (40 if MOVE-28 is the last before it) with its line; the one before joins `MatchRecord.READS`.
2. **Who waits** (`InteractiveSession.onMotion`): `target` also reads a Travel's; `lead(...)`'s third argument is true for dice, a Strike, or any `target >= 0` other than the actor, so the first action on a target always waits.
3. **When the camera is there** (`HudCamera.kt`, `Board.kt`, `HdBoard.kt`): each pane tells the focus control which `Fx` or `RollLook` it has handled (also when it had nothing to move), and `still(key)` is true once it has and neither glide nor swing runs. In 3D that includes `tc.spinDeg != 0`. Leave `moving` as it is: `PickMarks` uses it.
4. **The dice wait for it** (`GameScreen.kt`):
   - An `Fx` with `leadMs > 0`: from the end of its lead, while `still` is false and under the 1.5 s, its start moves on frame by frame, so no die shows. Move it as `tapDice` does (`play` and `diceClocks.move`; the sounds follow `play`), without starting the pane's framing again. Then one `s.holdFx(id, extra)`, so the game waits as much longer.
   - `extra` is the total: `InteractiveSession` keeps the largest value, `RemoteSession` adds each one to `playUntil`. With a slowed shot (APP-285, ~154) send the sum, and make `RemoteSession` count only what is new.
   - A roll with no animation (`look`): the engine waits up to 1.5 s in `lookFirst`, and the screen ends that with `skipDice()` once `still`, not before `LEAD_MS`, once per look. With no screen it waits nothing, as today. A tap does what it does now.
5. **The turn** (`HdBoard.kt`): the `fx` effect and a `RollLook` with two models use `turnTo` instead of `frame`, for shots of two or more models. With a turn, glide and swing take 700 ms; without one, `GLIDE_MS`. A camera locked by APP-237 is not turned.
6. **The followed shot** (`HdBoard.kt` ~466-485): no `forShooter`; both models are framed while the dice roll, then the camera goes to the projectile at launch. That is a cut today; if it looks hard, ease from the table camera over the first 300 ms in `applyCamera`. Remove `forShooter` and `SHOOTER_MS` if nothing else uses them, and adapt the wait before `followShot`.

## Tests
- Engine: `CameraDirectorTest`: a Charge frames its route and its target, also one that falls short; `SHOOTER_MS` lines go. `DiceTimelineTest`: a spell with no dice on the same target as the last action has a lead; the injury roll of one attack has none; a Move has none; `leadMs` 0 is as today. `LoopbackMatchTest`: `Travel.target` crosses the wire and a match saved before still opens; two holds of one `Fx` are not added up.
- `CameraFirstTest`: a camera kept moving past the lead: no strip until it stands, then the dice, and `holdFx` gets the overrun; a camera that never stands: the dice after 1.5 s; a drag during the glide: the dice come; a look ends with one `skipDice` when the camera stands. `Told` needs `holdFx` recorded.
- Same seed, same game with and without the wait.
- The 3D pane has no such test: look at it once, landscape and portrait, after turning the table so that a wall hides the target: a shot, a Fight, a Charge, a spell, an attack of the opponent, a followed shot, and a shot from the Eye view.
- Run: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, `python tools/runtests.py --quick --focus` once, CI.

**07:** smoke step 7 ("✔: the camera shows both models, turning in 3D when a wall hides one, stops, then the dice roll"), step 15 the same for the opponent; "APP-13 (phase 6)": the dice of a followed shot roll with both models in view.

Commit: `APP: APP-288 the camera shows both models and stands still before the dice or the action`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
