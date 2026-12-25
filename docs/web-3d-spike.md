# The 3D table in the browser: trial results (APP-120 part 1, 2026-12-24) and timing (part 2)

Part 2 built it with Filament; it is on the site since 2026-12-25. The timing on a graphics card is in the last section; the rest is the trial as it was written.

Nothing of the trial is on `main`. Its code is one commit on `claude/app-120-spike` (f8241de9), kept as `app-120/spike.bundle` in the secondary project's files, with the pictures (`app-120/shots/`); `tools/spike3d/README.md` in it says how to build it. Plan: `docs/plans/archive/2026-12-21-app-120-3d-table-on-the-web.md`.

## Result
Both ways work, in the real web app and in a real match: the table is drawn on a page canvas under Compose's, the HUD and the rings stay on top and in step, and taps, the mouse wheel, pinch and the edge taps that turn the view reach it. **Christian chose A, Filament, as on Android (2026-12-24)**; the trial had recommended B, three.js. The frame rate on Christian's graphics card: last section.

| | A: Filament 1.75.1, web build | B: three.js 0.188 |
|---|---|---|
| Added download (raw / gzip / brotli) | 5.06 / 2.14 / 1.74 MB | 0.56 / 0.14 / 0.12 MB |
| Against the page's own code today (4.41 MB brotli) | +39% | +3% |
| Ready (program, textures, table, six figures; after the download, cloud) | 0.16 to 0.35 s | 0.04 s |
| One frame, 1280x720 / 1920x1080, no graphics card (cloud, software) | 508 / 768 ms | 120 / 214 ms |
| The same with A's ambient occlusion and bloom off | 432 / 622 ms | 120 / 216 ms |
| Renderer lines | 97 | 76 |
| Look | the Android app's own compiled materials, unchanged | very close; no ambient occlusion or bloom, a bit lighter; the materials are kept twice |

Both share about 85 lines of binding (`WebTable.kt`, `glue.mjs`) and the same pane. The software timings only compare the two; they say nothing about a real frame rate.

## Why the trial recommended B
A fifteenth of the download, about a quarter of the drawing work here, and a library that is kept up for the web. Its price: a change to the table's light or materials on Android has to be made again in the web's renderer. A's gain is the exact look, but its web side is thin:
- its JavaScript `setImage` fills only the first layer of a texture array; the trial widens the WebGL call as it passes to get all 23 surfaces in;
- it has no way to set an array parameter, which `terrain.mat` needs for the see-through walls (`focus`), so that material would need a web version;
- the npm package stops at 1.53.4: the files come from Filament's GitHub releases, in step with Android's version;
- it skips a frame when the graphics card is behind, so a table drawn only on a change must ask again.

## What part 2 can count on
- **Layering:** the canvas is `position: fixed; z-index: -1`, Compose cuts its hole with `BlendMode.Clear`, and `<body>` must have no background. Compose's own `HtmlElementView` is no use here: it lies over the canvas and takes the taps.
- **Data:** a table is about 22,000 vertices, built in 60 to 80 ms in the browser and handed over in about 10 ms.
- **`drawHdOverlay` (263 lines of `HdBoard.kt`) compiles for the web as it is**, with one import. The pan, pinch and pick code also moved over with small edits. Much of `HdBoard.kt` could go to `commonMain`, with the renderer behind an interface; its Android-only lines are the clock, the logs, the surface, the heat guard and the Eye view's small map.
- **Pictures:** the site packs only each sheet's idle row (BUILD-23). Walking and attack animations need more rows; all sheets together are 27 MB of PNG, so they should load by faction.
- webpack rewrites an `import()` written in Kotlin's `js()`: load the renderer from `index.html`.

## Not checked
- The frame rate on a real graphics card or a phone: the private page "3D table trial" times both (button "Time both"); Christian opens it.
- Firefox and Safari, and a picture from an Android device beside these two. A runs the Android app's Filament version, materials and settings, so it stands in for it, but it is not a device picture.
- In the trial the figures stand still, and there are no fires, smoke, aim marks on the ground, Eye view, camera moves or effects.

## Timing on a graphics card (part 2, 2026-12-25)
The live site in Claude's browser pane on Christian's PC: **NVIDIA GeForce RTX 3060 Laptop GPU**, Gallows Redoubt, both Warbands on the table (17 models), the camera turning a little each frame, 300 frames each. Milliseconds a frame, until its last pixel is read back: the median, and what the slowest 5% take at least.

| Look | 1920x1080 | 1280x720 |
|---|---|---|
| Full | 2.02 / 2.51 | 1.56 / 1.80 |
| No ambient occlusion | 1.56 / 1.81 | 1.37 / 1.51 |
| No bloom | 1.62 / 1.79 | 1.41 / 1.55 |
| Neither | 1.38 / 1.54 | 1.21 / 1.38 |
| Neither, at 0.75 of the resolution | 1.34 / 1.47 | 1.23 / 1.54 |

A second run of the full look at 1920x1080: 1.87 median (slowest 5% from 8.81, a hiccup). **The plan's rule: up to 4 ms, so the web starts with the full look.** A built-in graphics chip was taken as about 8 times slower, an estimate: about 16 ms, still 60 frames a second. Where it is slower, the page adapts (`SpeedGuard`).

**From the tap on 3D to the first picture:** about 3 s both times, but mostly the pane's doing: it gave the page only about 1.5 frames a second, and opening waits for several. The page's own long stretches of work were about 0.1 and 0.3 s; the first time the download comes on top (about 1.5 s there, 2.3 MB). Not measured in an ordinary browser window.
