# 3D view: animations for moves, attacks and ACTIONs (plan)

Written against commit 8edf803 (2026-12-12). No code changed. Lane: APP (`HdBoard.kt`, `TableRenderer.kt`, `FxDraw.kt`), with a small engine part
(`play/`). Camera movement is a separate plan (`2026-12-12-3d-camera-direction.md`); do this one after it or alongside.
Depends on APP-18 (an action has a start time and is cleared when it ends: `FxPlay`, `fxStart`).

## Today (checked on 8edf803)
- The game thread reports each move, attack and ACTION as an `Fx` (`InteractiveSession.kt:171`: `Motion` + `ms` + `byAi` + `text`) and
  waits `ms` for it to play.
- **2D** plays it: `BoardPane` animates `progress` 0→1 over `fx.ms` (`Board.kt:635`); `fxCentre` (`FxDraw.kt:119-147`) gives each token's
  position at time t (a mover along its path with an ease per kind; a striker lunging or recoiling by weapon; a target shoved and shaken on a
  hit); `drawTravelFx`, `drawStrikeFx`, `drawSpecialFx` draw an effect for each kind (footprints, dash afterimages, charge dust; pistol, rifle,
  sniper, burst, shotgun, flame, grenade, shell, arrow, spell, lash; stab, slash, cleave, thrust, bludgeon, smash, claws; 15 `SpecialFx`
  kinds). Everything is a pure function of t, so it can resume at any point.
- **3D** plays nothing: `HdBoardPane` takes no `fx` (KDoc: "Not yet here: animations"); `TableRenderer.setModels` puts each standee on its
  new cell at once. `docs/hd2d-spike.md`, Known gaps: no animations, no marker pips, the camera does not follow. The AI's caption ("X shoots
  Y with Z: DOWN") is drawn only by the 2D map.

## Design
Reuse the 2D animations' **timing and maths** and draw them in the 3D scene. Two layers:
1. **Models move in the 3D scene** (Filament): standees glide, lunge, recoil, are shoved; Down models lie down; Out of Action models fade.
2. **Effects are drawn by the Compose layer over the table** (the same Canvas that already draws rings and the route), from the same
   `FxDraw` functions, with every point projected through `TableCamera`. Tracers, flashes, sparks, flames, blast rings and spell effects then
   look like 2D's, in perspective, with no new art. Filament adds what 2D cannot: a short light for muzzle flashes, explosions and fire.

### Phase A0: shared pose maths (engine, `play/FxPose.kt`)
- Move `alongPath`, `travelEase`, `swing`, `impactAt` and `fxCentre` from `FxDraw.kt` into the engine (they use only `Motion`, `StrikeFx` and
  positions). Output a `Pose(x, z, lift, lean, tilt, alpha)` in table inches: `lift` is the height above the standing surface, `tilt`
  0 = upright, 1 = lying down.
- Heights along a path: interpolate the standing height between cells (`Board.heightAt`); a climb rises straight up at the wall, a Jump
  follows an arc, a jump down or Fall drops (Motion.Travel has the path; heights come from the board). A walk gets a small bob.
- Down: `tilt` goes 0→1 after the impact (`Motion.Strike.result == "DOWN"`, standing up reverses it); Out of Action: `alpha` 1→0.
- 2D keeps its look by calling the same function (`Offset(pose.x, pose.z)`), so the two views never drift apart.
- `FxPoseTest`: a mover is at the start at t=0 and the end at t=1; a 3-cell path is on cell 2 near t=2/3 for a Move; a striker's lunge peaks
  before `impactAt`; a missed ranged target does not move; a climb's lift reaches the height difference; same results as the old 2D code for
  a set of fixed motions (copy the current numbers into the test before moving the code).

### Phase A1: standees move (`TableRenderer`, `HdBoardPane`)
- `HdBoardPane(fx, fxStart, …)`. A `progress` Animatable as in 2D, resuming from `fxStart` (APP-18 rule).
- In the Canvas draw phase (where the camera is already pushed every frame), call `renderer.setPoses(poses)` for the models the motion
  touches: position, lift, `tilt` (rotate the standee quad about its foot to lie on the ground, along the camera's right), `alpha`
  (material parameter). Other models stay where `setModels` put them.
- At rest, Down models stay lying (tilt 1) and acted models stay dimmed, as `setModels` does today (`TableRenderer.kt:399`), so the state
  reads at a glance without marker pips (status-panel plan).

### Phase A2: effects over the table (`FxDraw`)
- Give the draw functions a small `FxSpace` instead of the cell size `c`: `pt(x, z, h)` → screen Offset and `px(inches, at)` → pixels there.
  `FlatSpace(c)` reproduces today's 2D (h ignored), `TableSpace(cam, w, h, board)` projects with `TableCamera.project` (shots at chest
  height, `0.6 × Geometry.bodyHeight(baseMm)` above the standing surface; ground marks at the surface).
- Ground marks (footprints, charge dust, blast rings, auras) become projected polygons: `ring(centre, radius)` → a 24-point polyline, so a
  BLAST 3" ring sits on the ground as an ellipse.
- Draw order: effects after the overlay's rings and before the ghost base. They are drawn over the picture, not hidden by walls, like
  today's rings and route (the spike note already lists this; a wall-aware version would need the effect in Filament).
- 2D must look the same after the refactor: check by eye on the phone (no screenshot tests today).

### Phase A3: Filament touches (`TableRenderer`)
- A short point light at the muzzle (Strike ranged, at `impactAt - 0.1`), at the impact for grenades and shells (BLAST), and on flame
  attacks; colour from `StrikeFx.fire`/`gas`. One pooled light entity, moved and faded, not one per shot (low-end phones).
- Hit flash on the target standee (tint parameter for 120 ms) on a hit; nothing on a miss.

### Phase A4: captions and timing
- The AI caption (`fx.text` while `Prompt.Watching`) and the result word (DOWN / OUT OF ACTION / MISS) shown in 3D as in 2D.
- `pace` (normal / fast / off) applies as it does today: it scales `fx.ms`, and 3D reads the same `ms`.
- Once 3D animates, APP-25's `skipFx()` (cut the wait for your own moves in 3D) is no longer needed for moves: keep it only as the "off"
  pace behaviour.

### Phase A5: phone check and performance
- Target: the 2 GB / Android 9 phone from the Eye view plan. During an AI attack, fps should stay within ~10% of idle. The overlay work per
  frame is a few dozen projected points; Filament adds one light. If it drops, cut sparks and afterimages on the 3D path first.

## Sizes
| Phase | Days |
|---|---|
| A0 engine pose maths + tests | 0.5 |
| A1 standees move, lie down, fade | 1 |
| A2 effects through `FxSpace` (FxDraw refactor, 2D unchanged) | 1.5-2 |
| A3 lights and hit flash | 0.5-1 |
| A4 captions, pace, skipFx tidy | 0.25 |
| A5 phone check, tuning | 0.5 |
About 4.5-5 days, `[THREAD]`.

## Proposed backlog items
- **APP-30** [THREAD] (also SIM; after APP-18): 3D animations: shared pose maths in `play/FxPose.kt` (+ `FxPoseTest`), standees glide /
  lunge / recoil / lie down when Down / fade when Out, 2D effects drawn in 3D through a projecting `FxSpace`, muzzle and blast lights, AI
  caption in 3D: `docs/plans/2026-12-12-3d-animations.md`.
- **APP-31** [PHONE]: check APP-30 on the phone, 2D unchanged, fps during AI attacks on the low-end phone.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Progress (moved from the 03 entry on 2026-12-18, verbatim)
- **APP-30** [THREAD] [Opus] (also SIM; A0, A1, A4 done a942103): 3D animations. Done: pose maths shared in `play/FxPose.kt` (+ `FxPoseTest`), standees walk, lunge, recoil, are shoved and fall back when knocked Down (Down models lie back 75°), a target taken Out stays until the shot has played, AI caption in 3D; A3 (2026-12-13): one pooled flash light at the muzzle (at the target for BLAST), coloured fire / gas / warm, and a 120 ms red flash on a hit target. A2 (2026-12-13): the 2D effects of moves and melee strikes drawn on the 3D table through a perspective transform of a level plane (the ground for moves, chest height for blows) instead of an `FxSpace` refactor (ranged and spells are APP-42/43). Out of Action models fade (2026-12-15, 4d8264f). Left: fps check (A5). Plan: `docs/plans/2026-12-12-3d-animations.md`.

## Execution log (APP-30)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T02:17:33-05:00 | 2026-12-15T03:46:13-05:00 | 1h 29m | 4d8264f | fade done; left: A5 (phone) |

Started 2026-12-15T02:17:33-05:00 · Resolved 2026-12-15T03:46:13-05:00 · Elapsed 1h 29m · Active 1h 29m

## Outcome (2026-12-15): APP-30
- **Intent:** a model taken Out of Action leaves the 3D table without popping away.
- **Applied solution (4d8264f):** the sprite material has a `fade` parameter (an ordered dither, so the picture stays masked); `FxPose.gone` starts the fade a beat after the result shows and ends it before the animation does. Pixel-art sheets with their own death row keep it.
- **Tests:** one in `FxPoseTest`. Full run: 1601 tests, 0 failed, and TemplateSynergyTest passed. Not seen on a device.
- **Choices made while Christian was away:** a dither instead of a transparent material; only the target of the strike fades, other models caught by a blast still vanish at once.
- **Left out:** A5, the frame rate check. **Phone test:** 07 Frame rate, step 1.

## Outcome (2026-12-19): APP-30 closed
- **Intent:** moves, attacks and ACTIONs animated on the 3D table, as in 2D.
- **Applied solution:** A0 to A4 and the Out of Action fade: pose maths shared in `play/FxPose.kt` (`FxPoseTest`), standees walk, lunge, recoil, are shoved and lie back when Down (a942103); the 2D effects of moves and blows drawn on the table through a perspective plane (A2); one pooled muzzle and blast light and a hit flash (A3); the AI caption in 3D (A4); the fade (4d8264f). Details in "Progress" and the 2026-12-15 Outcome above.
- **Left out:** A5, the frame-rate check, which only a phone can answer: 07 "Frame rate", step 1. Christian closed the item without it (2026-12-19, plans audit, `docs/plans/2026-12-19-plans-audit.md`). If the check shows the 3D path dropping more than about 10% during an AI attack, that is a 06 finding (A5: cut sparks and afterimages on the 3D path first).
- **Phone test:** 07 "Frame rate".
