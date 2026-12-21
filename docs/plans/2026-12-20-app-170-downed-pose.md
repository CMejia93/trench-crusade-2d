# APP-170: a drawn Down pose for every figure, kneeling or slumped, upright on its base (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 2.5-3.5 h in three parts, a gate after the pilot. Art in the shared rigs, then a re-bake of every sheet. Compare APP-143 (re-baked all 88 sheets in about 45 min) and APP-63's parts (20-50 min a faction).

## The finding and the choice (Christian, 2026-12-20)
"Need DOWNED status sprites for all models." Asked in this planning conversation: **kneeling or slumped**, a drawn pose that stays upright on its base and in its frame (one knee down, head bowed, weapon lowered), no rotation. That keeps APP-144's "no tilting" (Christian, 2026-12-18) and replaces its stand-in (the idle's first frame held still).

## Today (16edcb7)
- Every one of the 88 sheets has a `down` row (9 frames on 83 sheets, 8 on 5), drawn by a few shared rigs: `kit.up_down` (`tools/sprites/kit.py` ~259, the upright humanoid rig most factions use), `praetor_unit.anim_down` (~116, Praetor-style figures), `praetor_grim.anim_down` (~403, four-legged rigs that copy it), `pit_locust.down` (~172), `jabir96.down` (~247, Lion and Bull). It ends with the figure lying, which is what APP-144 stopped showing.
- APP-144 (1b4bd8c): `SpriteRows.atRest(DOWN)` holds the `idle` row's frame 0 (`engine/.../play/SpriteRows.kt` ~154-158); `SpriteRows.during` plays `hit` for a `DOWN` result; the `down` row is never played. `HdBoard` draws the amber ⬇ badge over Down heads, and `TableRenderer` dims Down figures.
- APP-146 (backlog, 128 px redraw, not started) re-bakes every sheet with the same rigs.

## Design
The `down` row becomes the fall to the pose: frames 0-5 sag and drop to one knee (or, for four-legged and insect rigs, crouch with the belly on the ground and the head low), frames 6-8 the held pose with a slight slump; the feet or the knee stay on the anchor's ground line (`set_scale` ground), and the figure never rotates. The held Down pose is the row's last frame. No new row, so `SpriteAtlasTest` and the atlas format stay as they are.

## Parts
- **P1, the rigs and the Court pilot (about 1 h).**
  1. Failing tests first (`SpriteRowsTest`): `atRest(atlas, id, DOWN)` is the `down` row's last frame, not moving (speed 0), falling back to idle frame 0 when a sheet has no `down` row; `during` for a `DOWN` result plays `down` (from its first frame) and then holds its last frame; Out of Action still plays `death`. A bake check in `tools/sprites` (or `SpriteAtlasTest` reading the PNG): in every sheet, the `down` row's last frame has opaque pixels on the anchor's ground line and its opaque box is at most as wide as the idle frame's plus 25% (a lying figure is far wider than an upright one).
  2. Redraw the keyframes in the five rig functions above. `bake.build` already re-bakes the rows; leave `calm_idle` alone.
  3. Re-bake the Court (17 sheets: the README's commands) and write a contact sheet of idle frame 0 beside the Down pose for each (`peek96.py`, or a `--down` option on it).
  4. Engine: `SpriteRows.atRest` and `during` as tested; update their KDoc. App: nothing (the badge and dimming stay; the badge still shows Down from any angle).
  5. **Gate:** send Christian the Court contact sheet and stop. His remarks become an amendment for P2-P3.
- **P2, every other faction (about 1-1.5 h).** Re-bake the other 71 sheets with the approved rigs (Sultanate, New Antioch, Mercenaries, Heretic Legions, Naval Raiders, Trench Pilgrims, Procession, Black Grail), one contact sheet per faction in the report.
- **P3, the close (about 20 min).** `gradlew :engine:test --tests '*SpriteAtlasTest' --tests '*SpriteRowsTest'`, the quick suite, the app compile; README line for the Down pose; 07 line.
Commits: `Art: APP-170 P1 Down pose in the rigs, Court`, `Art: APP-170 P2 Down pose, all factions`, `APP: APP-170 Down models hold their drawn pose`.

## Order
Before APP-146: its re-bake at 128 px then carries the new pose from the same rigs (APP-146's plan gets an amendment saying its contact sheets show the Down pose too). Not locked: APP-146 also works if it runs first, since this plan changes the rigs, not the sheet size.

## Phone test
Christian looks at the figures on the phone (07 `APP-38`, the unit sprites check): reword its step 4 to "Knock a model Down: it falls to one knee (a beast crouches) and holds that pose, upright on its base, greyed, with the amber ⬇ badge". Nothing in 03 waits for it.

## Amendment (2026-12-21, APP-146)
APP-146 now replaces the 71 sheets outside the Court with generated 160 px figures, each with its own kneeling or slumped `down` row (`docs/plans/2026-12-21-app-146-generated-sprites-160.md`). Re-baking them here would be thrown away.
- **P1 stays** (engine and the Court), with one change: until APP-146 reaches a faction, its `down` row still ends lying. So an atlas gets `"downPose": true` when its `down` row ends in the new pose; `atRest(DOWN)` and `during` use the row only then, and keep today's stand-in otherwise. The bake check covers those sheets only.
- **P2 is dropped.** P3 stays. Size about 1.5 h. The Court's rigs changed in pull request 152 (`redraw_court.py`, `redraw_court2.py`): map them before editing.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
