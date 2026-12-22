# APP-194, APP-195: the camera follows a moving unit; Dash at half speed (plan)

Written against 760b29a (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** one thread, [THREAD] [Opus]: APP-195 15-20 min first, then APP-194 60-90 min.

## Christian's asks (2026-12-22)
- "When unit performs an action that only affects themselves (for example moving or dashing) make camera keep following the unit."
- "Make dash movement speed 50%."

## Today (760b29a)
- `CameraDirector.forFx` frames a move's whole path once, in 450 ms at most; the unit then walks through a still picture (`Board.kt` ~1103, `HdBoard.kt` ~277).
- `travelBase` (InteractiveSession.kt:2192) gives a Dash the same time as a Move: about 1.05 s for 6" on your side, 3.1 s on the opponent's. `travelEase("dash")` starts at three times the average speed, and `SpriteRows.DASH_SPEED` runs the legs at 1.5.

## APP-195
1. **Christian's choice (card, 2026-12-22):** the model crosses the table at half of today's Dash speed, so your 6" Dash takes about 2.1 s. The distance stays the full Movement (Rulebook p.17). The opponent's Dashes already run slower than that and stay as they are.
2. `travelBase`: a `"dash"` of yours takes twice the time (a named constant, `DASH_PACE = 0.5`). `SpriteRows.DASH_SPEED` stays 1.5: the ask is about the model's speed over the table, "not the animation speed".
3. Tests: `MovePaceTest`: your Dash takes twice your Move, the opponent's Dash is unchanged; `DiceTimelineTest` stays green.

## APP-194
1. `CameraDirector.follows(fx)`, pure: true for a `Travel` of kind move, dash, retreat or evade. A charge, a forced move, an attack and an ACTION with a target keep the framing they have, since others take part. An ACTION on the model itself is already centred on it.
2. While such an action plays, the camera's centre is the unit's drawn place, `FxPose.centre` at `FxTiming.actionT`, every frame, inside the HUD's insets. It stands on the unit while its dice roll. A move in parts (APP-183) is followed across all its parts, with no jump between them.
3. **Zoom:** kept if the unit and 5" round it (`CameraDirector.AROUND`) fit, else eased to that size once at the start. The first 250 ms ease from where the camera was to the unit.
4. When the action ends the camera stays on the unit. A drag, a pinch or a turn of the view during the action stops the following for that action.
5. 2D: drive `center` from the same clock as the figure. 3D: update `tc` from the frame loop, as `followShot` does, not through a new `glide` each frame. The web uses the 2D code.
6. Options > "Camera follows the action" off: no following, as today. A pane that appears late jumps to the unit.

## Tests
`CameraDirectorTest`: `follows` for each kind of motion; the centre at 0, half and the end of a bent path equals the figure's place, and stays put before `startAt`. An app test: a drag during a move leaves the camera where the drag put it. App compile and `:app:testDebugUnitTest`.
07: add to smoke step 5 (move and dash) that the camera goes with the unit; one phone-only check that a long Dash in 3D stays smooth.

Commits: `APP: APP-195 Dash at half speed`, `APP: APP-194 the camera follows a moving unit`.

## Amendment (2026-12-22, Christian)
APP-195, before its first session: step 1 now holds Christian's choice, and step 2 leaves the leg animation alone (it slowed it to 0.75).

## Execution log (APP-194)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-195)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
