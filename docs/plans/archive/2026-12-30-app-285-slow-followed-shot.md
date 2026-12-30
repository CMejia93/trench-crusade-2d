# APP-285: a followed shot flies at half speed, and you can move the camera (plan)

Written against 45884f5e (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

**Model, size:** [Opus] (3D camera, animation clock, a message on the wire), 60 to 80 min, one pull request, no gate.
**Collisions checked (45884f5e):** APP-282, APP-283, APP-284: `GameScreen.kt`, `HdBoard.kt`, `Input.kt`, other lines; ordered after them, no lock. APP-263 (finding): `RemoteSession.kt`, other functions. APP-262 (finding), APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items. No branch works on the shot camera.

## Asked (Christian, 2026-12-30)
"when long shoot is triggered and a prouectile is being followed halve game speed and allow the player to move the camera"

**Read as:** the long shot of APP-99 (a target over 12" away) that the camera follows in 3D. The followed shot at a point (APP-13) uses the same camera, so it gets the same.

## Decided
- **Half speed** from the moment the action starts, once its dice are done, until the projectile lands: figures, projectile, effects and sounds together. Dice before it and everything after the landing play at normal speed. It multiplies Options > Speed.
- **Only a followed shot:** Options > Follow the shot decides, as now (default: only shots fired from the Eye view). No new option. Nothing changes in 2D, where no camera follows a projectile.
- **The camera stays with the projectile** and moves round it: a drag turns it (any direction, 5 to 80 degrees above the horizon), a pinch or the wheel brings it from 1.5" to 15" away. Left alone it is today's camera. What you set holds for the rest of that shot; the next one starts from the usual place.
- **A tap still skips:** back to the table, and what is left of the action plays at normal speed. A drag never skips.
- **Another person's match:** only the screen that follows slows down; the game waits for it. The other player waits up to about 2 s more.

Extra time at normal speed (`nativeImpact` x the action's length, when no dice timing moves the hit): your rifle +0.6 s, your sniper rifle +0.8 s, the opponent's cannon with "Always" +2.1 s.

## Steps
1. **The clock** (engine, `InteractiveSession.kt`, `Fx`): new field `slowMs: Int = 0`, set by the screen only: how much of the action plays at half speed, counted in its own normal time.
   - `slowed(land: Int)`: a copy with `slowMs = land` and `ms + land`. `actMs` becomes `ms - waitMs - slowMs`, still the action's normal length, so `Projectiles`, `SoundCues`, `StatusEffects` and `drawStrikeFx` need no change in their plans. `startAt` stays: it is a part of the normal length.
   - `played(elapsed: Long): Long`: real time since the start to normal time: the same up to `waitMs`, half as fast for the next `2 * slowMs`, then `elapsed - slowMs`. `realAt(ms)`: the way back.
   - The factor is one constant (`FxTiming.FOLLOW_SLOW = 2`), so it can be tuned.
2. **Who reads the clock.** `FxClock.at` and `play`: the animated value stays linear in real time, `at` returns `played(...) / (ms - slowMs)`. `TableRenderer.Play`: keeps the `Fx`, and one function gives the normal time since the action started; `t()`, `animateSheet`, `flyShots` and `showLanding` use it instead of `uptimeMillis() - startMs`, with `Play.ms = fx.actMs`. `setMotion` with the same id takes the new `Fx` too, not only the start. `SoundCues.of` and the pop time in `StatusEffects.kt` (~247) go through `realAt`. Then grep `fx.ms`, `f.ms`, `actMs` and `startedAt` once more: whatever waits for the end keeps the real `ms`.
3. **When it lands** (`Projectiles`): `followLand(motion, flight, view, board, fxMs, fxId): Int?` gives the landing in normal time for both kinds: `longFlight`'s for a long shot, the one inside `followMs` for a point shot. Null (nothing flies, or its shell has landed and a model caught only reacts): not slowed.
4. **Slowing it** (`GameScreen.kt`, `fxListener`, on the UI thread, where `play` is set): when the 3D table shows, no look is open and `followFx` or `toFollow` would be true for this `Fx` and view, `play = FxPlay(f.slowed(land), now)` and `s.holdFx(f.id, land)`. Take the two conditions out into one function used here and at ~378-384, so what is slowed is what is followed.
5. **The game waits longer.** `GameDriver.holdFx(fxId, extraMs)`:
   - `InteractiveSession`: `Wait` keeps the largest extra asked for. `emitMotion`'s wait, when its time is up, waits that extra too (again until none is left), and so does the end time in `held`. An id that no longer plays does nothing. `skipFx` still ends it at once.
   - `SeatDriver` passes it on. `RemoteSession` adds it to `playUntil` and sends a new `ClientFrame.FxHold(fxId, ms)`; `HostSeat` passes it to the session, held to 0..5,000 ms. The web's solo match goes this way too.
   - `PROTOCOL` 37 with its line in the KDoc, 36 added to `MatchRecord.READS`.
6. **The camera** (engine, new pure `play/FollowCamera.kt`): `FollowCamera(yaw = 0, pitch, dist)`, whose defaults give today's place (3" behind, 1.4" above, looking 1.5" ahead). `turned(dx, dy)`, `zoomed(f)`, and `place(board, at, flight): Pair<V3, V3>` (eye, look):
   - `yaw` counts from the flight's direction. The look ahead shrinks to 0 as the camera leaves the back, so the projectile is in the middle from the side and the front.
   - Only once moved: the eye comes closer when something solid stands between it and the projectile, and never goes under the ground or a deck (`TableMeshes.drawnTop`, `board.deckOver`, as `ShotPath.clear` does).
7. **Drawing it** (`TableRenderer.kt`): `Follow` holds a `FollowCamera`; `turnFollow(dx, dy)`, `zoomFollow(f)`. `applyCamera` uses `place`. The shell and every figure face this camera while it follows: `faceCamera` takes its yaw as it does the Eye view's, every frame (today the figures face the table camera, which would show them edge-on from the side). When it ends by itself the pictures turn back (`faceDue`), as `stopFollow` does.
8. **The follow's own time** (`HdBoard.kt` ~214-232 and ~464-474): `el` and `land` in real time, so the camera still lands with the projectile; the wait for the camera to reach the shooter stays as it is.
9. **Input** (`HdBoard.kt` ~706): the layer that takes the tap also takes a one-finger drag, a pinch, the wheel and a right drag (`mouseCamera`), and W A S D and Q E while held (`cam.held`), which then do not move the table under it. A gesture past the touch slop is never a tap.
   - Tap, Space and Esc do the same: `renderer.stopFollow()`, and `play` becomes the rest of the action at normal speed (`f` without `slowMs`, its start set so that `played` goes on from where it is). Space today clears `play` through `skip()` and does not tell the renderer: check that the follow ends too.
10. **Texts** (`en.json`, `es.json`): `ui.options.follow.note` says it flies at half speed, that a drag looks round it and a pinch comes closer, and that a tap skips it.

## Tests
- Engine, new `SlowShotTest`: `played` at the start, during the dice, half way, at the landing, after it and at the end; `realAt` undoes it; `slowMs = 0` changes nothing; `actMs` and `startAt` the same as without; a rifle's cue for the hit comes at the slowed landing, its dice cues do not move.
- `FxSkipTest`: a held animation waits the extra; `skipFx` during the extra ends it; a hold for another id does nothing. `LoopbackMatchTest`: a hold from a seat keeps the host waiting, and one over the limit is cut.
- `ProjectilesTest`: `followLand` for a long shot, a point shot, and null for a model that only reacts.
- New `FollowCameraTest`: the defaults give today's eye and look; the limits of pitch and distance; the eye beside a wall and over a pit is never inside anything; the projectile is in the middle from the side.
- App: `TappedModelTest`: which shots are slowed (setting, side, Eye view, 2D, a look open). `TableRendererTest`: the followed shot turned and zoomed draws, and ends. Input: a drag does not skip, a tap does.
- **Run:** the engine as 05 says (`--quick --focus`), `:app:testAndroidHostTest`, `:app:compileDebugKotlin`, `:app:compileKotlinWasmJs`, CI.
- **Look once** at the end, on the built web page or the emulator, with "Always": a rifle over 12", a sniper, a Grenade at a point, a miss into a wall, one of the opponent's; turned to the front and the side; skipped half way.

**07:** smoke step 17: "The camera follows the shell" becomes: at half speed; a drag looks round it, a pinch comes closer, a tap skips it. APP-13 (phase 6) step 2: add a drag and a pinch while it flies; expect it to stay smooth.

Commit: `APP: APP-285 a followed shot flies at half speed and the camera moves round it`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T03:34:54-05:00 | 2026-12-30T04:36:08-05:00 | 1h 1m | b16b3c72 | done; stale check: small drift |

Started 2026-12-30T03:34:54-05:00 · Resolved 2026-12-30T04:36:08-05:00 · Elapsed 1h 1m · Active 1h 1m

## Outcome (2026-12-30)

**Intent:** a shot the camera follows in 3D flies at half speed until it lands, and the player can move the camera round it.

**Applied:** as planned. The clock is in `Fx` (`slowed`, `atSpeed`, `played`, `realAt`, `part`), the landing in `Projectiles.followLand`, the longer wait in `GameDriver.holdFx` (over the wire `ClientFrame.FxHold`, protocol 37), the camera in the new `FollowCamera`, the hand on it in `FollowLayer` (`HdBoard.kt`), and what is slowed in `slowedShot` (`GameScreen.kt`). Tests: `SlowShotTest`, `FollowCameraTest`, `FollowLayerTest` (new), and cases in `ProjectilesTest`, `FxSkipTest`, `LoopbackMatchTest`, `TappedModelTest`, `TableRendererTest`.

**Beyond the plan:** where coming nearer leaves the eye under 1" of room (the projectile beside a wall) it climbs instead; + and - bring the camera closer too; the sounds and the effect of the hit that are still to come move with a skip; a seat's own count of what is left to play takes no more than the limit either, or its screen would think it had fallen behind. The table's rings, objective numbers and head icons are not drawn while a shot is followed: they stood at the table camera's places, over the wrong things (so before this item too).

**Looked at:** the built web page in Chrome, 3D, Follow = Always, the opponent's long shots only: a Musket hit turned to the front, an Infernal Bomb skipped half way (twice), a Burning Inferno miss and a sniper's rocket miss turned to the side. Not seen: a shot of your own, a Grenade thrown at a point, a miss into a wall, the Eye view, a phone, a match between two devices (tests cover the wait).

**Left out:** nothing.

**Phone test:** 07 "APP-13 (phase 6)", step 2; smoke step 17.
