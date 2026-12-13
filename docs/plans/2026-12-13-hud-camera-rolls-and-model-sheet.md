# HUD fixes: camera controls, roll card, see-through terrain, dice animation, roll history, model sheet (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account), six items:
1. The roster rail and the camera controls overlap; all camera controls go to the upper left of the screen.
2. When a model acts (a shot, say) the roll card covers a large part of the screen and the models taking part.
3. The terrain should become see-through when the view focuses on a unit and its target, so it does not hide the action.
4. Attack animations play too fast: a rolling-dice animation of about 2 s on the same result card, playing while the unit's animation plays.
5. There is no menu to review every roll made so far.
6. There is no menu to view a model's state now (stats, equipment, actions taken).

Lane: APP (`GameScreen.kt`, `HudActionBar.kt`, `Sidebar.kt`, `HdBoard.kt`, `Board.kt`, `TableRenderer.kt`, `Options.kt`, `Settings.kt`,
`app/src/main/materials/terrain.mat`) with small engine pieces in `play/` (`InteractiveSession`, `FxTiming`, `FxPose`, `CameraDirector`, new
pure helpers) so the timing and placement rules can be tested on the JVM. No rule logic moves.

Related open items: APP-28 (backlog) (tactical HUD; its H5 roll toast and roster rail are what items 1, 2 and 4 change, and its unbuilt
"toggle to the enemy list" is used by item 6), APP-30 (backlog) (3D animations), APP-42 / APP-43 (finding) (3D projectiles and status pops: they
must use the same strike timeline as item 4), APP-34 (backlog) (camera turns to see a hidden target: item 3 makes it less needed, not obsolete).

## What the screen does today (HUD layout, landscape)
| Element | Where (`GameScreen.kt` ~600-640) | Size |
|---|---|---|
| ☰, turn / VP chip, "Your choice ☰" | `TopStart` row | 28 dp high |
| 2D/3D switch, ⟲, ⟳, compass (3D only) | `TopEnd` column | about 4 × 34 dp = 136 dp tall |
| −, +, ⤢, ? | `BottomEnd` row | 28 dp |
| Roster rail (`HudRosterRail`) | `CenterEnd`, `heightIn(max = 220.dp)` | on a 360 dp-high screen it spans about y 70-290 |
| Target card (`HudTargetCard`) | `BottomEnd`, 260 dp wide, 52 dp up | about 130 dp tall |
| Roll toast (`RollToast` → full `RollCard`) | `BottomCenter`, 240 dp wide, 70 dp up when the action bar shows | 150-210 dp tall for a hit + injury roll |
| Calculation bars (odds, charge, tests) | `TopCenter` | 1-4 rows |

So on a 360 dp-high phone the top-right column (y 6-142) and the bottom-right row run into the roster rail (y 70-290) and the target card,
and the roll toast covers more than half the height of the screen at its centre, which is where `CameraDirector` frames the attacker and target.

Rolls: `GameState` reports a `RollEvent` through `rollListener` while it resolves the attack, before the `Motion.Strike` is emitted, so the
toast shows the final dice the moment the animation starts. Your own Strike lasts `1100` (ranged) or `950` (melee) × 1.1 × 1.25 × pace, about
1.5 s / 1.3 s at pace 1; the AI's lasts 2400 × 1.375 ≈ 3.3 s (`InteractiveSession.kt` ~705-715). The snapshot carries only the last 30 rolls
(`rolls = rollLog.takeLast(30)`, ~878); there is no screen that lists them all (the drawer's log tab is the text log).

Model state: `UnitSheet` (stats, state pills, weapons, equipment, abilities with their rules) and `ActionHistory` exist (`Sidebar.kt`
1002-1087), but in the HUD they are reachable only through ☰ → Units tab → tap a row. Nothing opens them from the map, the rail or the target
card, and enemy models are not on the rail.

3D terrain: one opaque lit mesh (`TableMeshes.build`, `terrain.mat`, `TableRenderer.setBoard`). Models hidden behind it get a see-through
silhouette (`ghost.mat`), but the wall itself stays solid, so the action behind it is not seen. 2D: tokens are drawn over the cached terrain
bitmap, so terrain never hides a token there; what clutters the 2D map during an action is the prop icons, height labels and cover badges.

## Item 1: camera controls together in the upper left (APP-48) [CODE], about 0.5 day
- New `HudCameraBar` (in `HudActionBar.kt` or a new `HudCamera.kt`), under the ☰ / turn row at the top left, two rows of `MapButton`s:
  - row 1: **2D/3D** (`ViewSwitchButton`, keeps its lock ring), and in 3D **⟲ · compass · ⟳**;
  - row 2: **− · + · ⤢ · ?**.
  About 140 dp wide and 70 dp tall, so the top-left block (☰ row + camera bar) ends at about y 110.
- The `TopEnd` column and the `BottomEnd` tools row go away in the HUD layout (the Classic layout keeps its own; it is deleted in APP-28 H7).
- When the drawer is open it covers the left of the map: the camera bar moves to the drawer's right edge (`start = leftWidth + 6.dp`), so the
  view can still be turned while a prompt is read.
- Eye view (APP-13): the bar shows only ⤢ (back to the table), as the aim row does today.
- The right edge then holds only the roster rail and the target card: the rail is anchored `TopEnd` at y 46 and its max height is
  "screen height − 46 − (target card height + 58 if it shows, else 6)", measured with `onGloballyPositioned` on the card, so the two never touch.
- The calculation bars (`TopCenter`) get a start padding of the camera bar's width when the screen is narrower than 600 dp (portrait), so
  they do not run under it.
- Check: at 800 × 360 dp and 360 × 800 dp no two of ☰ row, camera bar, calc bars, rail, target card, action bar and roll strip overlap
  (a Robolectric layout test, `HudLayoutTest`, if the ui-test dependencies of BUILD-7 are in place; otherwise a phone check).

## Item 2: a small roll strip placed away from the action (APP-49) [CODE], about 1 day
- **Compact card.** New `RollStrip` (in `DiceUi.kt`) replaces the full `RollCard` in the toast:
  - header, one line: actor badge → target badge, title (one line, ellipsised), outcome pill;
  - one 22 dp line per `DiceStep`: short label, the dice as 14 dp dice (`DieIcon`), `= total`, verdict;
  - at most 3 step lines; more show as "+N more". About 90 dp tall for a hit + injury roll (today 150-210 dp), 220 dp wide.
  - A tap pins it and expands to today's full `RollCard` (with the Explain toggle); a second tap or ✕ closes it. Unpinned it hides 2.5 s
    after its dice settle (item 4), not 3.5 s after it appears.
- **Placed where the action is not.** The board panes report where the models in the current Fx are on screen, without recomposing the board
  (fps rule from APP-8 / APP-28): a small holder like `CameraCtl` (`FocusBox`, written from the draw/frame loop of `HdBoardPane` via
  `tc.project(...)` of the actor and target, and from `BoardPane` via its camera offset and zoom). `GameScreen` reads it once per Fx.
- A pure function in the engine, `play/HudPlacement.kt`: `rollAnchor(screen, focus, card, reserved): Anchor` picks, in order, bottom centre
  (above the action bar), top centre (under the calc bars), bottom left, top right (left of the rail): the first spot whose rectangle misses
  the focus box and every reserved rectangle (top-left block, rail, target card, action bar). `HudPlacementTest` covers: focus low → top;
  focus high → bottom; focus filling the centre → a corner; nothing fits → the spot with the least overlap.
- **Framing keeps clear of the HUD.** `CameraDirector` frames the attacker and target in the middle of the whole view. Give it the HUD's
  reserved bands as insets (top about 110 dp, bottom about 70 dp, right about 50 dp, as fractions of the view) so the shot is framed in the
  free part of the screen. `CameraDirectorTest`: with insets, both models project inside the free rectangle for the existing test shots.
- AI turns use the same strip and placement.

## Item 3: see-through terrain around the action (APP-50) [THREAD], about 2.5 days
**3D (the main part).** A cut-away in the terrain material, so the one mesh stays one draw call:
- `terrain.mat` gets `blending : masked` and parameters `float4 focus[4]` (x, y, z of a model's foot, w = radius in inches),
  `float3 camPos`, `float cut` (0 to 1, animated). In the fragment shader, for each focus point: the distance from the fragment's world position
  to the segment camera → focus (a capsule a little wider than the base, about 1.2"); a fragment inside a capsule, nearer the camera than the
  model and higher than the model's foot + 0.1" (so the ground under and around it stays) gets alpha `1 − cut × 0.7`, applied as screen-door
  dither (4×4 Bayer on `gl_FragCoord`) against the mask threshold. The wall reads as about 30% solid; models behind it are seen in full colour
  (their ghost silhouette is still drawn where the wall is left solid).
- `camPos` is set from the app, not read from the built-in camera, so the shadow pass cuts the same fragments (shadows of the cut part
  disappear near the focus: accepted for v1; listed in Risks).
- Rebuild with `tools/build_materials.sh` and matc 1.75.1 (same release as filament-android); commit the `.mat` and the `.filamat`.
- Embers and glow sprites inside a capsule fade the same way (tint alpha).
**Which models are the focus** (a pure engine helper `play/FocusSet.kt`, tested by `FocusSetTest`):
- while an Fx plays: its actor and target (or the area's centre for a BLAST, the path's end for a Travel);
- while you aim (an armed attack, a charge, a point ACTION): the active model and the target or the aimed cell;
- with a unit previewed (rail tap, PickModel): that unit;
- otherwise nothing (cut = 0). The eye view (APP-13) turns the cut off: it has its own look.
- To avoid cutting walls that hide nothing, a focus point counts only when `Sight` says terrain stands between the camera and that model
  (reuse the 3D camera's ray against the board heights, as `EyeCamera` does).
- `cut` eases in over 200 ms and out over 300 ms after the Fx ends, in `TableRenderer.doFrame` (no recomposition).
**2D (small).** During an Fx or while aiming, the terrain props layer (icons, height labels) is drawn at 35% alpha and the cover badges of
models that are not in focus are hidden, so the line between attacker and target reads clearly. Nothing else changes in 2D: tokens are
already drawn over the terrain.
**Options** (In a match): "See-through terrain": Around the action (default) / Off. A second mode, "All raised terrain at 50%", is cheap
to add with the same shader (cut everywhere above foot level) if the default is not enough on the phone.

## Item 4: rolling dice for about 2 s while the action plays (APP-51) [THREAD], about 1.5 days
**Engine (`play/`):**
- `Fx` gets `rollIds: List<Int>`: the ids of the `RollEvent`s recorded since the previous Fx (the session keeps the roll id at the last Fx).
  So the app knows which rolls belong to which animation without matching actor and target.
- `FxTiming.DICE_MS = 2000`. A Fx that carries rolls lasts at least `DICE_MS × pace + REVEAL_MS × pace` (`REVEAL_MS = 600`): your own
  Strike goes from about 1.5 s to about 2.6 s at pace 1; the AI's (3.3 s) already fits. Specials with rolls (spells, tests) get the same floor;
  Fx without rolls keep today's lengths (moves are not slowed).
- `FxTiming.settleAt(step, steps): Float` = the moment, as a fraction of `DICE_MS`, when each dice step lands: steps spread evenly, the last at
  1.0 (hit dice at 1.0 s and injury dice at 2.0 s for a two-step roll).
- `FxPose.impactAt(fx)` is mapped onto that timeline: the wind-up spreads over the hit dice, the shot or blow lands when the hit step settles,
  and the target's Down / Out reaction plays when the injury step settles (today it lands at 30-65% of a shorter Fx). APP-42's projectiles and
  APP-43's pops use the same fractions.
- Tests: `FxTimingTest` (a Strike with rolls lasts at least `DICE_MS + REVEAL_MS` at pace 1 and scales with pace; one without rolls is
  unchanged); `FxPoseTest` (impact never before the hit step settles; Down/Out not before the injury step); `FxSkipTest` (skipping still ends the
  Fx at once); `MovePaceTest` (moves unchanged).
**App:**
- `RollStrip` (item 2) gets a rolling state driven by the Fx start time (`withFrameMillis`, no state per frame outside the strip): until a step
  settles its dice show random faces changing every 70 ms with a little tumble (`graphicsLayer` rotation and a 2 dp bounce), its total reads
  "= ?", and its verdict is hidden; at its settle time the real faces land, kept and dropped dice take their colours, and the verdict appears;
  at 2.0 s the outcome pill pops (scale 1.2 → 1). The same strip is the top card of the Classic right panel.
- A tap on the strip during the roll shows the result at once (it does not skip the model's animation; the ⏭ skip already does both).
- A roll that belongs to no Fx (a test at a prompt, a Blood Marker roll) rolls for 0.8 s.
- Undo replays show no animation (replays emit no Fx), as today.
- Options (In a match): "Dice animation" on (default) / off; pace still scales it.

## Item 5: roll history (APP-52) [CODE], about 1 day
- Engine: `InteractiveSession.rollHistory(): List<RollEvent>`, a copy of the whole `rollLog` (snapshots keep the last 30 so they stay cheap).
  `RollHistoryTest`: after a scripted game the history holds every roll in order with rising ids; after Undo the undone action's rolls are gone
  and none is doubled (the replay re-records them through `rollListener`).
- App: a 🎲 button in the top-left block (next to the turn chip) and a "Dice" row in the ☰ drawer open `RollHistorySheet`: a panel over the
  right half of the map in landscape, full screen in portrait.
  - Newest first, a sticky header per Turn ("Turn 3"), and inside it one line per roll: actor → target badges, title, outcome pill in its tone.
    A tap expands the line to the full `RollCard` with its Explain.
  - Filters: All · Mine · Opponent · one model (set when it is opened from a model sheet, item 6).
  - Read once on open (`rollHistory()`), refreshed when `view.rolls.size` changes while it is open.
- Classic layout: under the right panel's last rolls, an "All rolls…" link opens the same sheet.
- Later, not in this item: a per-filter tally ("hit 7 of 12, expected 54%") needs each roll's odds kept with it.

## Item 6: model sheet (APP-53) [CODE], about 1 day
- `ModelSheet` (new `HudModelSheet.kt`): a panel 300 dp wide on the right in landscape (the map stays visible on the left), a bottom sheet in
  portrait, with ✕. It holds, top to bottom:
  - `UnitSheet` as it is (name, entry, cost, Move / Ranged / Melee / Armour, Down/Out, markers, Tough, Flying, acted, this Activation's
    Stood up / Moved / Dashed / Shot / Fought; weapons, equipment and abilities, each tap opening its rules);
  - "Actions": `view.history` for this model grouped by Turn, the current Activation first and highlighted;
  - "Rolls": the last 5 rolls with this model as actor or target, as one-line rows, and "All…" opening item 5 filtered on it.
- Opened by:
  - a long-press on any model on the 2D or 3D map (a tap keeps its meaning: preview, target, lift-to-move);
  - a long-press on a roster rail token;
  - an ⓘ on the target card (the target) and on the action bar (the active model);
  - a tap on the AI caption during its turn (the acting model).
- The roster rail gets the toggle at its top that APP-28 H5 planned (yours / the opponent's models), so an enemy's sheet is reachable without
  finding it on the map.
- No engine change; `HistoryEntry` already has the turn and the actor. (Optional: an activation counter in `HistoryEntry` to group by
  Activation instead of Turn.)
- Long-press check: the active model's drag (`DragCtl`) starts on a drag, not a long-press, and lift-to-move is a tap, so a long-press is free;
  confirm the 3D pointer handler (`HdBoard.kt` ~199) does not treat a still finger as the start of a pan.

## Order and size
| Step | Item | Lane | Days |
|---|---|---|---|
| 1 | APP-48 camera bar to the upper left, rail sized to fit | CODE | 0.5 |
| 2 | APP-49 roll strip + placement + framing insets | CODE | 1 |
| 3 | APP-51 dice timeline and rolling strip (needs step 2) | THREAD | 1.5 |
| 4 | APP-52 roll history | CODE | 1 |
| 5 | APP-53 model sheet and enemy toggle on the rail | CODE | 1 |
| 6 | APP-50 see-through terrain (3D shader, 2D props fade) | THREAD | 2.5 |
Total about 7.5 days. Steps 1, 4 and 5 are independent and can go in any order; 3 needs 2; 6 is independent but the largest. Each step: PC app
compile, engine tests for the engine pieces, and a phone check (APP-54).

## Risks
- Screen-door dither can shimmer when the camera moves. Fallback if it looks poor on the phone: draw the terrain twice, the opaque material
  skipping the cut fragments and a second, `transparent` material instance on the same mesh drawing only them at 30% (the mesh cannot be split
  ahead of time because the focus moves). Shadows near the focus are cut with the walls (v1).
- Longer own Strikes (1.5 → 2.6 s) slow your turn; pace 0.5 halves it and the strip tap reveals at once. APP-39's lag numbers should be
  re-read after step 3.
- Placement depends on the board reporting screen positions every Fx; if it lags a frame the strip may jump once. Read the box at Fx start
  plus 100 ms.

## Proposed backlog items
- **APP-48** [CODE]: HUD camera controls (2D/3D, ⟲ ⟳ compass, − + ⤢ ?) moved together to the upper left under the ☰ row; the roster rail sized
  so it never meets them or the target card. Plan: this file, item 1.
- **APP-49** [CODE]: compact roll strip (about 90 dp instead of 150-210) placed away from the acting models; `HudPlacement` + test;
  `CameraDirector` framing insets. Item 2.
- **APP-50** [THREAD]: see-through terrain around the focus models in 3D (masked dither cut-away in `terrain.mat`, `FocusSet` + test), 2D props
  faded during actions, Options switch. Item 3.
- **APP-51** [THREAD] (after APP-49): rolling dice for 2 s on the roll strip in step with the attack animation: `Fx.rollIds`, `FxTiming.DICE_MS`,
  impact and Down/Out on the dice settle times, own Strikes about 2.6 s at pace 1. Item 4.
- **APP-52** [CODE]: roll history sheet (all rolls, by Turn, filters), `InteractiveSession.rollHistory()` + `RollHistoryTest`. Item 5.
- **APP-53** [CODE]: model sheet (stats, state, equipment, actions taken, its rolls) opened by long-press on the map or rail and ⓘ on the
  target card / action bar; enemy toggle on the rail. Item 6.
- **APP-54** [PHONE]: phone check of APP-48 to APP-53 on the phone, landscape and portrait (goes to 07 when the first of them is done).
