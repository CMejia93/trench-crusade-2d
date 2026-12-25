# APP-120: the 3D table in the browser (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus]. P1 (spike) 3-4 h; P2 15-25 h, sized again after P1. **⛓ waits for BUILD-23: the site exists. Gate after P1: Christian decides if it is worth it.**

## Today
The web shows the 2D board. On Android `TableRenderer` and `HdBoard` drive Filament's Java API. The parts that decide what is drawn are already shared and tested: `TableMeshes`, `TableCamera`, `FxPose`, `AreaView`, the sprite sheets.

## P1: spike, on a branch, merged only as a doc
Draw one real table (Gallows Redoubt), six figures from the sprite sheets with their billboards, a shadow light, orbit and pinch, two ways:
- **A:** Filament's own JavaScript/WebGL2 build, called through Kotlin/Wasm externals: the same materials and look, a download of a few MB.
- **B:** three.js, fed with the same mesh arrays: a smaller download, the materials written again.

Measure for each: first-load size, frame rate on Christian's PC (and a phone's browser if there is one), how it sits under the Compose canvas, whether taps reach the board, and the lines of binding needed. Recommend one, or neither, with pictures of both beside the Android table. Stop at the gate.

## P2: build the chosen one
An expected `Table3d` for the web behind the 2D/3D switch the Android app has, 2D staying the default. Order: terrain and camera, figures, picking and aim marks, effects. What it cannot do in the first version is listed as findings. Rewrite this part in detail after P1.

Commits: `APP: APP-120 P1 3D web spike (doc)`, then one per part. **Phone test:** none.

## Amendment (2026-12-24, part 2's steps, planned after the gate)
Written against eeb618b0. Replaces "P2: build the chosen one" above. No code changed or run. Input: `docs/web-3d-spike.md`, the trial (f8241de9, `app-120/spike.bundle`; copy from it, never merge it) and the source of Filament 1.75.1's web side.

**Lane, model, size:** [THREAD] [Opus], about 3-4 h active in four parts, each a commit of its own on `main` (APP-118, the same kind of move, took 1h 50m). **P2a runs on the PC** (Android emulator); P2b-P2d run there or in the cloud (the web app builds without the SDK).
**Collisions checked (eeb618b0):** APP-218 (branch `claude/project-thread-n7lrml`, one line in `TableRenderer`'s `init`): any order; if it merges first its line moves with the file, if not P2a leaves an `Affects: APP-218` finding with the new place. APP-227: only Christian's look is left. APP-28 H7: `GameScreen.kt`, other lines. APP-231, SIM-46/44/48, APP-103, APP-232: no shared file. APP-146 (paused): larger sheets, same loading. Other branches that touch these files are leftovers of merged work.

**The way:** one renderer for both. `TableRenderer.kt` and `HdBoard.kt` move to `commonMain`, on a thin layer over Filament that has an Android side (its Java API) and a web side (its JavaScript API). The look, the marks and the effects are then written once, and a later change to the 3D table reaches the web by itself. The trial's `a.mjs` and `glue.mjs` show the web calls; they are not kept as a second renderer.

### What Filament's web side lacks, and the answer
| Lack | Answer |
|---|---|
| No array parameter (`terrain.mat`: `focus`, `float4[4]`) | It has `setMat4Parameter`: make `focus` one `mat4` (a column a point; `focus[i]` in the shader stays). Android sets it with `FloatElement.MAT4`. One material for both, no web version |
| `setImage` fills one layer of a texture array | The trial's widened `texSubImage3D`, in one place, while the tiles load |
| A frame is skipped when the card is behind | `FramePacer` already asks again when `beginFrame` says no: `drawn()` is not called |
| No threads for the table's mesh | Built in place on the web (60-80 ms, on a new board or when the Eye view opens) |
| npm stops at 1.53.4 | The release file `filament-v1.75.1-web.tgz` (2.1 MB), fetched by Gradle, same version constant as Android |

### P2a: one renderer, Android unchanged
1. **Before:** emulator pictures, fixed map and seed: Gallows Redoubt and a map with fire; the table, an aimed attack past a wall (see-through), a BLAST aim, the Eye view; portrait and landscape; and the fps while the camera glides.
2. **The layer** (`Gpu3d.kt`, `commonMain`), only what `TableRenderer` calls: load a material, make an instance and set its parameters; a mesh (positions, colours, or the terrain's four buffers; indices, bounds, priority, shadows) and new data for one of its buffers; a texture from premultiplied RGBA, one or many layers; an entity's transform, shown or not; the sun, a point light and its colour, place and strength; the camera; the picture settings (ambient occlusion, bloom, resolution scale, fog, grading, clearing); draw a frame (false when refused); a frame callback; work off the UI thread; destroy. Handles are opaque. `AndroidGpu.kt` (`src/main`) holds the Filament calls, `SurfaceView`, `UiHelper` and `Choreographer`.
3. **`TableRenderer.kt` to `commonMain`.** The seven near-equal mesh blocks (smoke, haze, highlights, ranges, blast, discs, terrain) become one helper. `SystemClock` becomes `uptimeMillis()`, `Math.*` Kotlin's. The four drawn pictures (figure, ember, round, ring) are drawn with Compose on an `ImageBitmap`. No value of `Dials` changes.
4. **Sheets:** `SheetSprites.Cut` and its measuring to `commonMain` on `ImageBitmap`; where a cut comes from is an interface that may answer "not yet". Android keeps its region decoder.
5. **`HdBoard.kt` to `commonMain`:** `HdBoardPane` stops being `expect`. Per platform: the surface under the overlay, the lifecycle, the heat, the log. `EyeInset`'s map becomes an `ImageBitmap`; `drawTableFx`'s `android.graphics.Matrix` a four-point transform of our own, applied through the platform's canvas.
6. **`terrain.mat`:** `focus` as `mat4`; rebuild with `tools/build_materials.sh` (`matc` 1.75.1). First rebuild without the change: the files must come out equal to those in the repo, or say so.
7. **After:** the pictures of step 1 again, no visible difference; fps within 5%. A difference is fixed here, not left for the web.

Tests: a `FakeGpu` in the app tests: every handle made is destroyed when the table closes, also after a new board, a 2D/3D switch and an action; nothing is rebuilt when nothing changed; a refused frame is asked for again. The four-point transform sends its corners where they belong. `:app:compileDebugKotlin`, `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest`.
Commit: `APP: APP-120 P2a the 3D table's renderer shared by Android and the web`.

### P2b: the web draws it, hidden, and is timed
1. **Files:** Gradle fetches the release (an `ivy` repository on Filament's GitHub releases, for that group only) and `webSite` puts `filament.js`, `filament.wasm`, Filament's Apache 2.0 licence text (not in that file: add it to the repo) and `assets/materials/*.filamat` in `table3d/1.75.1/`, kept for a year by `_headers`. Loaded when 3D is first opened, never before; from `index.html` (webpack rewrites `import()`).
2. **`WebGpu.kt` (`wasmJsMain`):** the layer over the JavaScript API; arrays handed over whole. `.delete()` on what the API returns as an object (transform and light instances). `powerPreference: high-performance`. Closing gives the WebGL context back (`WEBGL_lose_context`).
3. **The canvas** as in the trial: `position: fixed; z-index: -1`, a hole cut with `BlendMode.Clear`, no `<body>` background. When the camera changed, draw in the same browser frame as Compose, so rings and feet stay together.
4. **The switch stays hidden:** `TABLE_3D` on the web is true only with `?3d=1` in the address; `ScreenKeep.hd` starts from a new `START_3D` (Android true, web false). Players see no change until P2d.
5. **When it fails** (no WebGL 2, download failed, context lost): the existing `ui.map.no3d` message, and 2D goes on.
6. **Timing on a real graphics card** (missing since P1). Deploy, then in Claude's browser pane on Christian's PC, `https://tc-web.trench2d.workers.dev/?3d=1`. Checked 2026-12-24: the pane draws on the PC's NVIDIA RTX 3060 Laptop (WebGL 2, through Direct3D 11), so Christian need not do anything.
   - The hidden pane fires no frame callbacks: a `window.table3dTime(frames, settings)`, there only with `?3d=1`, forces the frames, turns the camera a little each time and ends each with a one-pixel `readPixels`, so the card's work is counted. Set the pane's saved match (`tc.match.*`) aside and put it back.
   - Gallows Redoubt with both warbands, 1920x1080 and 1280x720, 300 frames each, median and slowest 5%: full look; no ambient occlusion; no bloom; neither; neither at 0.75 scale. Also the time from the tap on 3D to the first picture, first and second time. Write the table and the card's name in `docs/web-3d-spike.md`.
   - **What it decides** (1920x1080, full look; a weak built-in graphics chip is taken as about 8 times slower, an estimate): up to 4 ms: the web starts with the full look. 4 to 12 ms: it starts without ambient occlusion. Over 12 ms even with neither: stop, **gate** for Christian with the numbers.
   - If Christian has pressed "Time both" on the trial page before this, compare; it replaces nothing.

Tests: `test_web_browsers.mjs` opens a match with `?3d=1` in all three browsers: the table's canvas is not one flat colour, no page error, a tap on a figure selects it, 20 switches 2D/3D leave one canvas; keeps a picture. Software drawing is slow there (about 0.5 to 0.8 s a frame): few frames, small window. In WebKit, if 3D does not start, the message must show.
Commits: `APP: APP-120 P2b the 3D table in the browser, hidden`, then `DOCS: APP-120 timing on a graphics card`.

### P2c: figures that move
1. `tools/pack_web_sprites.py` also writes each whole sheet, `sprites/sheets/<sheet>.webp` (lossless; measured: 88 sheets, 8.0 MB together against 28 MB as PNG, the largest 0.26 MB). One file a sheet, not a faction: a match needs only its own models'. The idle bundles stay for 2D and the Builder.
2. The web's sheet source: loads the sheets of the match's models when 3D opens, four at a time; until one is there its figure stands on its idle row. A sheet that fails keeps the idle row and is tried again at the next opening.
3. Check in a real match: walk, charge, melee, shot, hit, down, death, mirrored figures, ghosts of a path; pictures beside Android's of the same moment.

Tests: `test_pack_web_sprites.py`: every sheet's file has its atlas's size and pixels. App test: a sheet that comes late replaces the idle row, once.
Commit: `APP: APP-120 P2c the figures' animations in the browser's 3D table`.

### P2d: everything else, then on for everybody
1. Go through, in the browser, with mouse and with touch: tap, long press, hover, drag of a ghost, wheel, pinch, edge turn, the camera buttons; aim marks, ranges, BLAST ball, auras, see-through walls, smoke; projectiles, blast ring, muzzle light, fire; the followed shot; the Eye view and its small map; the map builder's 3D look; a window made larger, browser zoom, a tab left and come back to; a dialog and the menu over the table. Fix what is small; the rest are findings.
2. **It adapts:** under 30 frames a second over 2 s of movement, the battery saver's settings go on for the rest of the match, without a message; still under, bloom goes too. The rule is a pure function in `commonMain`. The fps line (Options > Show timings) also names the card.
3. **On:** `TABLE_3D` true on the web, `?3d=1` and `table3dTime` go, the 2D/3D button shows; 2D stays what a match opens in. The texts that say 3D is Android only (`GameScreen.kt` ~292, `pack_web_sprites.py`) are corrected.
4. Look at the live site after the deploy: the first load is no larger than before (nothing of 3D is fetched until the button).

Tests: the adapting rule (steady, one slow moment, slow twice). The browser test without `?3d=1`: a match opens in 2D and asks for no `table3d/` file; the button opens 3D.
Commit: `APP: APP-120 P2d the 3D table on the web for everybody`. **Phone test:** one line in 07: "the web page in the phone's browser: open 3D, turn the table, play one attack; is it smooth?".

**Not in part 2:** 3D as the web's first view; loading Filament ahead of time.

## Execution log
P1:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-24T05:50:00-05:00 | 2026-12-24T06:22:00-05:00 | 32m | this doc commit; the trial f8241de9 is not merged | gate: build part 2 with three.js (recommended), with Filament, or not at all; stale check: small drift |

**Gate answered (Christian, 2026-12-24): part 2 is built with Filament, as on Android.** P1 results: `docs/web-3d-spike.md`; its list of what Filament's web side lacks is input for part 2's steps, which a planning conversation still has to write. The frame rate on the PC and a phone waits for Christian (the page "3D table trial").

P2:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-24T07:47:00-05:00 | 2026-12-24T09:12:00-05:00 | 1h 25m | - | P2a-P2c built and tested in the cloud; wait: the Android check needed Remote Control |
| same, with the PC | 2026-12-24T16:52:00-05:00 | 2026-12-24T18:16:00-05:00 | 1h 24m | - | Android check on the PC's emulator passed; wait: a day without another drawing change (the rule was dropped that night) |
| same | 2026-12-24T23:43:00-05:00 | 2026-12-25T01:03:44-05:00 | 0h 55m | dd79b1fe, 67b701c9, 4fb08465, f8e245d2, c8eee62e | P2a-P2d on main, timed, live; 25m waiting for CI not counted |

Started 2026-12-24T05:50:00-05:00 · Resolved 2026-12-25T01:03:44-05:00 · Elapsed 19h 13m · Active 4h 16m

## Outcome (2026-12-25)
**Intent.** The web shows the same 3D table as the Android app, not only the 2D map.

**Applied solution.** One renderer for both, drawn by Filament 1.75.1.
- **P2a** (dd79b1fe): `TableRenderer`, `HdBoard` and `HeatGuard` moved to `commonMain` over the new interface `Gpu3d`; Android's side is `AndroidGpu.kt`. `terrain.mat` takes its see-through spots as one `mat4`, because the web cannot set an array. On the PC's emulator 18 pairs of pictures before and after look alike and the frame rate is within -3% to +6%.
- **P2b** (67b701c9): the web's side, `WebGpu.kt` and `table3d/gpu.mjs`; Filament's files come from its GitHub release at build time (`settings.gradle.kts`, `app/build.gradle.kts`) and are fetched when 3D is first opened. APP-218's fix is in both sides.
- **P2c** (4fb08465): whole sprite sheets, one file each (`sprites/sheets/`, 7.8 MB, only those of the match). They are cut in the page's JavaScript: handing pixels to Kotlin/Wasm costs about 25 ms a MB and stopped the page for 1.7 s. The look also adapts to a slow graphics card here (`SpeedGuard`), planned for P2d.
- **Timing** (f8e245d2, `docs/web-3d-spike.md`): 2.02 ms a frame at 1920x1080 on an RTX 3060 Laptop, so the web starts with the full look.
- **P2d** (c8eee62e): the 2D/3D button for everybody. A match opens on the 2D map and fetches nothing of 3D before the button.

Tests: `TableRendererTest` (10, on `FakeGpu`), `SpeedGuardTest` (4), `test_pack_web_sprites.py`, and the 3D match of `test_web_browsers.mjs` in Firefox, WebKit and Chromium. Tried by hand in Chromium: camera, wheel, pinch, edge turn, hover, tap, long press, dragging a model with mouse and finger, a shot, Eye view, menu, resizing, screen scaling, a hidden tab, the map builder, a failed download, a lost graphics context.

Differences from the plan:
- The materials (`table3d/materials/`) are checked at each visit, not kept a year: their names carry no version.
- The browser test does not tap a figure.
- `sprite.filamat`, rebuilt from its unchanged source, differs in 12 bytes; the old file was kept.

**Left out.** Not tried on the web: a BLAST aim and its ring, a table with fire or smoke, the followed shot. They run the same shared code as on Android, where a BLAST aim and a lava table were checked. Not measured: the time to open 3D in an ordinary browser window, and a phone's browser. **Phone test:** APP-120.
