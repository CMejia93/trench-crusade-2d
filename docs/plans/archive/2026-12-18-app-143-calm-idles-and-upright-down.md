# APP-143, APP-144: calm idles that stay on their base, and Down shown without tilting the figure (plan)

Written against commit dde3726 (2026-12-18, the planner in the Claude Code project). No code changed.

**Items, lanes, models, sizes** (Active-time estimates, compared with the APP-63 parts, about 20-50 min a faction, and APP-37's 23 m, all Sonnet):
- **APP-144** [CODE] [Sonnet]: a Down model stands upright and still (no `down` row, no tilt), dimmed as today, with the amber ⬇ prone badge over it in 3D as the 2D board already shows. 30-45 min. Run it first: APP-143 changes the same lines.
- **APP-143** [THREAD] [Opus] (⛓ waits for APP-144: same lines in `TableRenderer.faceCamera` / `upright` and `SpriteRows.atRest`): every idle row rebuilt from one still frame with a one-pixel breath (no whole-figure lean, no specks), the off-centre figures moved onto their anchor, the mirror turned about the anchor, and a dead zone before a figure turns round. 2-3 h. Opus: rendering, 95 sheets of art judged on a contact sheet, and a new invariant test.

**Asked (Christian, 2026-12-18):** "idle animations for some models look random, they jitter and they always look like jumping, rotating or moving out of their position. also no longer tilt the sprites when a unit is down."

## What I measured (dde3726, all 95 sheets in `app/src/main/assets/sprites/`)
A throwaway script read every sheet's `idle` row (8 frames, 6-8 fps) and its frame 0. Four causes, from biggest to smallest:

1. **The whole figure re-shades every frame (the jitter).** Between two idle frames, 20-74% of a figure's opaque pixels change colour (faction means: Court 45%, the others 27-30%). Cause: `kit.up_idle` (`tools/sprites/kit.py` ~155) and the Court painters animate the idle by turning the whole body (`lean` ±1°, `head` ±1°, both knees +0..3°), drawn at 288 px and reduced to 96 px by `bake.reduce` (a 3 × 3 mode filter), then outlined and rim-lit (`bake.finish`). A turn of under one 96-px pixel moves every edge across the 3 × 3 grid differently, so the pixels "boil" all over the figure while the silhouette hardly moves. Worst: Praetor 71%, Yoke Fiends 2 and 5 69%, Yoke Fiend 4 67%, Hunter of the Left-Hand Path 64%, Yoke Fiends 3 and 1 60-62%, Sorcerer 52%, Herald of Beelzebub 41%, War Wolf 40%. Best: Heretic Trooper, Azeb, Ammo Monk about 20-28% (still far above a calm pixel-art idle, which changes a few chest and head pixels).
2. **Whole-body hops and swings (the jumping and rotating).** The Sorcerer's body moves 1 px up and down every other frame (a 2-px hop at 8 fps). The four-legged rig (`jabir96.idle`, `praetor_grim.idle_pose` and the rigs that copy them) swings the head 9-14 px and the tail across the frame: Grail Hound 14 px, Lion of Jabir 11 px, War Wolf 9 px, Brazen Bull 6 px; the Grail Hound rig also twitches the head 14° on frames 5-6 (`praetor_grim.idle_pose`, `tw`). Praetor: wings and body 3-4 px.
3. **Figures that stand off their base, and jump when they turn round (the drift).** The quad is placed so the atlas `anchor` (45, 86 on most sheets) sits on the model's position (`TableRenderer.sheetFor` ~577), but a figure facing left is drawn by swapping the U coordinates (`showFrame` ~596), which mirrors the picture about the frame's centre (48), not the anchor. So every humanoid shifts about 5 px (0.15") sideways each time it turns round. Worse, some figures are not centred on their anchor at all (body mean x minus anchor x on idle frame 0): Grail Hound +10, Lion of Jabir +10, War Wolf +10, Brazen Bull +11, Desecrated Saint +7, Yoke Fiends 2 and 5 +7, Yoke Fiend 4 +7, Pit Locust +4. A beast stands 0.3" off its base centre and jumps about 14 px (0.4") on every turn. A model turns round whenever the camera orbits past the side of its heading (`SpriteRows.facesRight`, ~158, flips on the sign of a dot product with no dead zone, and every model has a heading from deployment, `TableRenderer` ~538), so turning the camera makes models hop sideways one by one.
4. **Random specks.** Most idle rows carry 5-8 detached pixels (dust or embers left by the reduction or the painters) that appear and vanish frame to frame above the figure; the Sorcerer has 349 detached pixels that change.

The renderer itself places the quad steadily: the foot does not move at rest (`footAt`), the pixel sampler is `NEAREST`, and the idle clock is offset per model so a warband does not breathe in step (`SpriteRows.atRest`, `id * 137 % 1000`); none of that needs changing.

**Down today.** Every one of the 114 entries in `models.json` has a sheet (checked through `SpriteRows.sheetFor` and `SAME_FIGURE`), so the placeholder's tilt (`upright(..., tilt)`, `DOWN_TILT` 75°, `restTilt`) is never seen. What Christian sees is the `down` row: a Down model plays it when it falls (`SpriteRows.during`, result `"DOWN"`) and then lies on its last frame for as long as it is Down (`SpriteRows.atRest`, `Status.DOWN`): a humanoid slumped forward onto its knees, a beast on its side, a Praetor folded over. The 3D overlay (`HdBoard.drawHdOverlay`) shows nothing else for Down; the 2D board draws an amber ⬇ prone badge (`Board.kt` ~618).

## Decision taken (planner, 2026-12-18; Christian may overrule before it runs)
**How Down is shown, with no tilt.** The figure stays upright and still: the idle row's frame 0, not breathing (the clock stopped), dimmed as today (`tint` 0.45, `TableRenderer` ~547). Over it, the 2D board's amber ⬇ prone badge, drawn on the 3D overlay above the head where the cover badge sits (`HdBoard` ~425), so Down reads from any camera angle and matches the 2D board. When a blow takes a model Down it plays its `hit` recoil, then holds still. Why: a still, greyed figure with the same badge as the 2D board is clear at every zoom, costs no art, and never leaves the base; lying figures read badly on a camera-facing quad and were the tilt Christian asked to remove. The `down` rows stay in the sheets (unused on the table; `SpriteAtlasTest` still requires the base rows, and APP-78 no longer needs them, see its amendment).

**How calm an idle is.** One still frame plus a slow one-pixel breath: the rows above the waist rise 1 px for three of the eight frames, the feet and everything below the waist never move, nothing turns, nothing is detached. That is the usual pixel-art idle and keeps a model alive without moving it. Tails, wings and flames hold still too (they were most of the beasts' and the Praetor's motion); if Christian wants one living detail back for a model later, that is a new finding.

## APP-144: Down shown upright (run first)
1. **Failing tests first** (`SpriteRowsTest` ~53 and ~70, cite Christian's request in the test's KDoc; no book rule):
   - `SpriteRows.atRest(atlas, id, Status.DOWN)` gives the `idle` row held still: frame 0 at any time (a `SpritePlay("idle", it, speed = 0f)`: `frameAt` floors to 0).
   - `SpriteRows.during` for a target whose result is `"DOWN"` plays `hit` at the fall time (fallback: idle held still), never `down`.
   - `"OUT OF ACTION"` still plays `death`; a sheet with no `death` row now falls back to `hit`, not `down` (the `down` row is no longer used anywhere).
2. **Engine:** change `atRest` and `during` as above; update their KDoc ("a Down model stands still on its idle's first frame"). `FxPose.pose(...).tilt` keeps its meaning and tests (`FxPoseTest` ~58-64, `DiceTimelineTest` ~67-77): it is how far the fall has gone, which step 4 uses to time the badge. Rename nothing.
3. **App, no tilt:** `TableRenderer.faceCamera` (~829): the placeholder branch passes no tilt; drop `restTilt` and the `tilted` map's use for the transform (keep `tilted` only if `posed`'s other callers need it, else remove it with its `isNotEmpty()` checks at ~320-321). `upright` loses its `tilt` parameter and `DOWN_TILT`; update its KDoc (~950). The `lift` for a tilted quad goes with it.
4. **App, the badge:** in `HdBoard.drawHdOverlay`, for every model shown Down (`m.down` at rest; during a play, once `FxPose.shownStatus` is `DOWN`), draw the amber ⬇ badge above its head at the point the cover badge uses (`stand(m.pos) + Geometry.eyeHeight(m.baseMm) + 0.7`), the cover badge moving to its left when both show. Share the 2D badge's drawing (`Board.kt` ~618) as one function (`proneBadge(center, k)`) used by both boards.
5. `gradlew :app:compileDebugKotlin`; quick suite. Commit: `APP: APP-144 Down models stand still with the prone badge, no tilt`.

**Phone test:** reword 07's APP-38 step 4 (the code thread does it; it is a phone-test line, 01 "Phone tests"): "Knock a model Down and take one Out. Expect: the Down one recoils, then stands still, greyed, with the amber ⬇ badge over it, upright on its base; the Out one burns away."

## APP-143: calm idles that stay on their base
### Phase 1: the art (tools and the sheets)
1. **`calm_idle(frames, breath=(3, 4, 5))` in `tools/sprites/bake.py`**, applied to an already reduced and finished idle row (96 px RGBA frames):
   - Start from frame 0. Drop detached specks: 8-connected opaque parts of fewer than 6 px not touching the body's largest part.
   - Waist line: the row at 55% of the way from the top of the body's largest part to its lowest opaque row (for a four-legged rig, the top of the legs: the same rule lands there; check on the contact sheet).
   - Frames: 8, all a copy of the cleaned frame 0, except the `breath` frames, where every row above the waist line moves up 1 px and the waist line row is drawn twice (a one-row stretch, no gap). Rows at and below the waist line never change, so the feet and the in-art shadow stay put.
   - Return the frames; the row's `fps` becomes 5 (a 1.6 s breath), `loop` stays true, `frames` stays 8 (`SpriteAtlasTest` and `Figures.Idle` read the frame count; nothing else assumes 8 fps).
   - `bake.build` calls it for the `idle` row, so a later re-bake of any faction keeps calm idles (Court scripts that write sheets outside `bake.build`, such as `praetor96.py`, `saint96.py`, the `run96.py` modules: check each writes through `bake.build`; any that does not calls `calm_idle` itself).
2. **`tools/sprites/calm_idle.py`** (new, `--help`; run from `tools/sprites`): for each sheet under `app/src/main/assets/sprites/` (or the ones named), read the PNG and JSON, rewrite only the `idle` row's pixels and its `fps` with `calm_idle`, and leave every other row and the anchor untouched (check: `git diff --stat` shows only the sheets, and a pixel diff of the other rows is empty). Keep the JSON round-trip format of the atlases (read how `bake.build` writes them and write the same way).
3. **Centre the off-centre figures on their anchor.** For each sheet whose idle frame 0 body (largest part) has |mean x − anchor.x| > 2 px, shift every row of the sheet's pixels sideways by the rounded difference (the shadow ellipse in the art moves with the figure, so first check where the in-art shadow sits: the anchor must end up under the body and on the shadow's centre; if the painter drew the shadow under the anchor and the body beside it, fix the rig's x in its script instead, `set_scale(anchor_x=...)` or the rig's own offset, and re-bake that sheet). Expected list (from the measurement): grail-hound, lion-of-jabir, war-wolf, brazen-bull, desecrated-saint, yoke-fiend-2, -4, -5, pit-locust. Check no row clips at the frame edge after the shift.
4. **Contact sheet** `tools/sprites/calm-peek.png` (git-ignored like the other peeks, or written to `out96/`): every sheet's old and new idle frames 0 and 4 side by side with the anchor marked; look at it before committing and send it to Christian in the report. A breath that reads wrong on a model (a helmet plume cut, a weapon bent at the waist line) gets that sheet's waist line moved by a per-sheet override in `calm_idle.py`, not a new rule.
5. **Invariant test** in `SpriteAtlasTest` (engine; it already reads the sheets): for every sheet, decode the PNG with `javax.imageio.ImageIO` and check the idle row (a) changes at most 10% of the opaque pixels between any two frames, (b) has identical pixels in every frame from 12 rows above `anchor.y` to the bottom of the frame (the feet never move), (c) has frame 0's largest part centred within 2 px of `anchor.x`. Name it ``every idle row is calm and stands on its anchor``. Mind the test's speed (95 PNGs, about 0.3 MB each): decode each once.
6. Commit: `Art: APP-143 calm idle rows, figures centred on their anchor` (sheets, `bake.py`, `calm_idle.py`, the test, `tools/sprites/README.md` with a line on `calm_idle.py`).

### Phase 2: the table (app)
7. **Mirror about the anchor.** In `TableRenderer.showFrame` stop swapping `u0`/`u1`; instead `faceCamera` passes the facing to `upright` (after APP-144 it has no `tilt`), which negates the right vector (`rx`, `rz`) for a sheet figure facing left. The quad's x range (`-anchor.x / frameWidth` to `1 - anchor.x / frameWidth`) then mirrors about the foot, so the anchor stays on the model's position. `sprite.mat` is `doubleSided: true`, so the flipped winding still draws; check the see-through silhouette (`ghostMat`) and the shadow follow the same transform (they use the same `t`). The `uvKey` keeps the facing bit only if it still selects anything; otherwise drop it.
8. **A dead zone before turning round.** `SpriteRows.facesRight(hx, hy, rx, ry, current)` turns only when the heading's direction on screen passes 15° beyond the side line: with `d` the dot product of the unit heading and the camera's right, face right when `d > sin 15°`, left when `d < −sin 15°`, else keep `current`. The renderer keeps each model's current facing (a `facing` map next to `heading`) and passes it. Tests in `SpriteRowsTest`: a heading at 10° either side of the line keeps the facing; at 20° it turns.
9. `gradlew :app:compileDebugKotlin`; quick suite. Commit: `APP: APP-143 figures mirror about their anchor and turn with a dead zone`.

**Tests:** `SpriteAtlasTest`, `SpriteRowsTest` (both phases), quick suite; app compile. Engine code changes only in `play/SpriteRows.kt` (no sim code), so the slow classes are not needed by the CLAUDE.md rule beyond what `quicktest.py` asks for; CI runs the rest.

**Phone test:** reword 07's APP-38 step 1 ("breathes" becomes "stands still on its base and breathes by a pixel; nothing jitters, hops or swings") and step 2 ("turn the camera slowly round a model: it turns round once, without moving off its base"); the code thread does it. No new 07 test.

## Locks and other items
- **APP-143 ⛓ waits for APP-144**: both rewrite `TableRenderer.faceCamera` / `upright` and `SpriteRows.atRest`.
- **APP-78** (backlog) planned a `"forced-down"` move that holds the `down` row's last frame; after APP-144 the `down` row is not used, so it holds the idle's frame 0 still instead: amendment added to its plan. Order only, no lock (APP-78 runs much later; its tests will show the row).
- **APP-127** (backlog) fills the base discs in the Filament scene (`setHighlights`); different functions of `TableRenderer`, no lock. **RULES-14** (backlog) scales each figure to its own height; it reads the anchor and frame size, which APP-143 keeps, so no lock.
- **APP-36 S5** (started, waits for phone check APP-38): the tuning it does after APP-38 now starts from calm idles; nothing in its plan changes.

## Amendment (2026-12-18, code)
Three details of APP-143 changed while running it; no design choice, the intent is the same.
- **The calm test (step 5a).** A one-pixel lift of the upper body changes 25-47% of a figure's opaque pixels (every pixel whose colour differs from the one below it), so "at most 10% of the opaque pixels change" cannot hold for the breath the plan asks for. The test checks instead that every idle frame is frame 0, or frame 0 with the rows above a waist line lifted one pixel (so nothing boils), and that at most 10% of the silhouette (opaque or not) changes.
- **Centring (steps 3 and 5c).** The in-art shadow is drawn under the anchor and only the body stands beside it, so neither shifting the whole sheet nor moving the rig's anchor works. `bake.render` moves the reduced body (and its effects) sideways, never the shadow, by a per-sheet `bake.CENTRE_DX`, and every sheet is re-baked (all 88 re-bake byte for byte as committed, so only the idle rows and the moved sheets change). The measure is the mean x of the frame's solid pixels (alpha 255: the shadow is translucent); the largest part's mean includes the shadow. Every sheet more than 3 px off was moved (15 sheets: the plan's 9, plus Yoke Fiends 1 and 3, the Goetic Warlock, the Sin Eater and both Communicants, which measure 3.4-4.7 px), and the test's tolerance is 3 px, since a humanoid holding a weapon forward stands 1-3 px right of its feet.
- **The sheet count.** There are 88 sheets in the assets, not 95.

## Execution log (APP-144)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T14:35:22+00:00 | 2026-12-18T14:46:26+00:00 | ~12m | 1b4bd8c | done (cloud thread, Sonnet) |

Started 2026-12-18T14:35:22+00:00 · Resolved 2026-12-18T14:46:26+00:00 · Elapsed ~12m · Active ~12m

## Execution log (APP-143)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T15:20:17+00:00 | 2026-12-18T16:05:00+00:00 | 45m | e51bee3, 95d07a3 | done (cloud thread, Opus); amended; stale check: small drift |

Started 2026-12-18T15:20:17+00:00 · Resolved 2026-12-18T16:05:00+00:00 · Elapsed 45m · Active 45m

## Outcome (2026-12-18, APP-144)
**Intent.** Christian asked that sprites no longer tilt when a unit is Down; a Down model shows upright and still with the 2D board's ⬇ badge.

**Applied solution** (commit 1b4bd8c). `SpriteRows.atRest(DOWN)` is the `idle` row at speed 0 (frame 0 at any time); `SpriteRows.during` plays `hit` for a `DOWN` result (fallback: idle held still) and `death` then `hit` for Out of Action, so the `down` row is never played. `TableRenderer`: `restTilt`, `tilted`, `DOWN_TILT` and the `tilt` parameter of `upright` are gone (the `tilted` checks in the redraw tests went with them: `play != null` already covers a fall). `Board.kt` gained `proneBadge(center, k)`, used by the 2D token and by `HdBoard.drawHdOverlay`, which draws it at the cover badge's point (head + 0.7") for any model whose `FxPose.shownStatus` is DOWN; the cover badge moves 24 dp left of it. Tests: `SpriteRowsTest` (Down recoils with `hit`, rests on idle frame 0); quick suite 1686 tests, 0 failed.

**Differences / not done.** The app compile (`:app:compileDebugKotlin`) could not run in this cloud thread (no Android SDK; the Google Maven host is not reachable), so CI's app job is the check. The test runs used a local init script pointing at `repo1.maven.org` because Maven Central's main host returned 429. The sheet-without-`death` fallback now goes to `hit` as planned but has no test (no sheet lacks `death`). Not tried on a phone.

**Phone test:** 07 APP-38 step 4 reworded.

## Outcome (2026-12-18, APP-143)
**Intent.** Christian: "idle animations for some models look random, they jitter and they always look like jumping, rotating or moving out of their position." Every figure should stand still on its base and only breathe.

**Applied solution** (commits e51bee3, 95d07a3).
- Art: `bake.calm_idle` rebuilds each idle row from frame 0: specks under 6 px dropped, the rows above the waist (55% down the figure, `bake.WAIST` for overrides, none needed) lifted one pixel on frames 3-5, 5 fps. `bake.build` calls it, so a re-bake keeps calm idles; `tools/sprites/calm_idle.py` (`--check`, `--help`) rewrites the idle rows of the sheets in the assets without a re-bake. `bake.CENTRE_DX` moves the body (never the shadow) of 15 figures onto their anchor: Grail Hound, War Wolf and Lion of Jabir 10 px, Brazen Bull 11, Desecrated Saint 7, Yoke Fiends 4, 8, 5, 7 and 7, Pit Locust 4, Goetic Warlock 5, Sin Eater 4, Communicant 4, Lazarist Communicant 3. All 88 sheets were re-baked; the 73 unmoved sheets differ only in their idle row and its fps.
- Table: a sheet model facing left is mirrored by its transform about the quad's x = 0 (the anchor) in `TableRenderer.upright`, not by swapping UVs about the frame centre; `SpriteRows.facesRight` turns only 15° past the side line and otherwise keeps the facing the renderer remembers (`facing`).
- Tests: `SpriteAtlasTest` ``every idle row is calm and stands on its anchor`` (fails on the old War Wolf sheet), `SpriteRowsTest` ``a model turns round only once its heading is 15 degrees past the side line``; quick suite 1,689 tests, 0 failed. Contact sheet of every figure's old and new idle frames 0 and 4: `tools/sprites/out96/calm-peek.png` (git-ignored; written by a throwaway script).

**Differences / left out.** See the amendment above (the calm test, how figures are centred, 15 sheets moved instead of 9). Moving a body left cuts a few more weapon pixels at the frame's left edge on the backswing frames of the Desecrated Saint's melee rows (already touching the edge before), one frame of the Sin Eater's Tenderiser Maul and two of the Brazen Bull's `shoot_heavy` row. The app compile could not run in this cloud thread (no Android SDK, `dl.google.com` blocked), so CI's app job is the check. Not tried on a phone.

**Phone test:** 07 APP-38 steps 1 and 2 reworded.
