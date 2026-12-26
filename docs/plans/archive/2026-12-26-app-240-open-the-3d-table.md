# APP-240: opening the 3D table on the web without a stop (plan)

Written against fbeaf927 (main, 2026-12-26, planning conversation). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], 2.5-3 h Active (compare APP-239 P2 and P4: 39 min; this has more parts).
**Collisions checked (fbeaf927):** APP-241: `Device.web.kt` at most, ordered. APP-227: light values in `TableRenderer.kt`, done, waits for a look. APP-146 (paused): new sheets at 160 px are larger, which this helps; its branches are only on the PC. SCENARIOS-29 P0: two new surfaces in the terrain tiles, whoever lands second rebases. PR 147: `HdBoard.kt` at its old path, a leftover of APP-167. Other branches: none.

**Now:** 2D to 3D stops the page once for 516 to 1,221 ms, after 150 to 700 ms of shorter stops (headless Chromium, RTX 3060). Android builds the same things on other threads (`Gpu3d.work`); the web's `work` runs at once on the page's thread.

**What the code does in one go after the button** (candidates, only the first is timed):
| Part | Where |
|---|---|
| the table's mesh, about 90 ms, and turning its normals into quaternions | `TableRenderer.ready`, `gpu.mjs` `normals` |
| each figure's sheet drawn to a canvas, read back, premultiplied and sent, up to 68 MB, all that have come in one composition | `TableRenderer.setModels`, `gpu.mjs` `sheet`, `picture` |
| a faction's idle bundle unpacked by Skia | `Platform.web.kt` `SiteFigures.decode` |
| the engine and all materials made, and their shaders at the first frame | `gpu.mjs` `Table` constructor, first `draw` |
| terrain tiles read back, premultiplied, mipmaps | `gpu.mjs` `tiles` |

## P1. Measure (about 30 min)
`performance.mark` and `measure` around each part above, kept in the code behind Show timings, one line each in `TimingsPanel`. Same table, warbands and size as APP-239's table. Write the parts in this plan; the order of P2 follows the numbers, and a part under 30 ms is left alone.

**The numbers before** (today's code with P1's timings; headless Chromium, RTX 3060, 874 x 402 at 3x, a Quick match with a fixed seed, deployed; two runs; ms):
| | First opening | Again |
|---|---|---|
| Longest stop | 1,452 and 1,531 | 382 and 383 |
| Other stops over 100 | 634 to 638, 281 to 301, 158, 132, 117 to 125, 111 | 291 to 301, 207 to 261, 142 to 175, 103 |
| First frame with the table, since the tap | 2,495 and 2,571 | 748 and 746 |

| Part | ms each | What P2 does |
|---|---|---|
| First frame | 1,096 to 1,177 (again 281 to 291) | about 990 of it is WebGL waiting for some 26 shader programs to link, the longest 244, and 160 for them to compile |
| Sheet, colours times alpha | 15 to 82, some 14 sheets, up to four in a row | faster loop, one sheet a frame |
| Sheet read back | 8 to 18 | the same |
| Figure's idle row copied and sent | 17 to 31, ten in a row | one a frame |
| Engine | 32 to 64 | alone in its task already |
| Table's mesh | 44 to 60 | a job of its own |
| Lights and look | 29 to 50 | a task of its own |
| Surfaces read, sent; normals, numbers packed; idle bundle unpacked; materials | under 18 | left alone |

## P2. In pieces (about 1.5-2 h)
1. **The 2D map stays until the table is ready.** `HdBoardPane` shows a dark box while `rememberGpu()` is null; keep the 2D map drawn, taps included, until the first 3D frame with the terrain is up, with a small "3D..." on the button.
2. **One piece a frame:** a queue in `WebGpu.work` that runs one job between frames, instead of at once; `setBoard`'s first build goes through `gpu.work` too on the web. `asked` already drops a mesh that comes back late.
3. **Sheets:** at most one sheet sent a frame; the figure stands on its idle row meanwhile, as it does while the file loads. Then the readback: ask the browser for a premultiplied `ImageBitmap` of only the rows needed (`createImageBitmap` with a crop and `premultiplyAlpha`) and hand it to WebGL as it is, by the way `picture` already widens Filament's own call. If Filament's JavaScript does not allow it, send a sheet in strips of rows, one strip a frame.
4. **Idle bundle:** unpacked by the browser (`createImageBitmap`), not by Skia.
5. **Mesh and normals:** if still over 50 ms, `TableMeshes.build` a band of rows at a time, giving the thread back between bands as `paintSliced` does (Board.kt).
6. **Shaders:** compile them while the 2D map still shows (step 1): draw one frame of each material on a 1 x 1 view, one a frame.

Nothing is fetched before the button is pressed (APP-120's choice stays).

## P3. Measure again (about 20 min)
**Target:** no stop over 100 ms on the PC from the tap to the first full frame, and the whole not slower than 1.3 times today's. What is over it after P2: say which part in the Outcome, no second round.

**Tests:** `TableRendererTest` with `FakeGpu`: jobs run one a frame and in order; a table changed meanwhile shows the last one; closing the 3D table with jobs waiting leaves nothing behind; the finished picture has the same nodes as before. App compile, `:app:testAndroidHostTest`, `:app:compileKotlinWasmJs`, `gradlew :engine:webHostTest`. On the emulator: Android's 3D opens as before.
Commits: `APP: APP-240 P1 timings of opening the 3D table`, `APP: APP-240 P2 the 3D table opens in pieces behind the 2D map`.
**Phone test:** add to APP-239 in 07: press 3D; the map stays until the table is there, and nothing freezes.

## Amendment (2026-12-26, code)
Step 6 is done by letting the browser compile while the page answers Filament from the shader's text: a frame of each material on a 1 x 1 view would still have waited for each link (up to 244 ms). Steps 3 (`createImageBitmap`) and 4 are not needed by the numbers.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-26T06:16:05-05:00 | 2026-12-26T10:31:04-05:00 | 4h 14m | 51ec571a, 066a3532 (PR 276) | done; amended |

Started 2026-12-26T06:16:05-05:00 · Resolved 2026-12-26T10:31:04-05:00 · Elapsed 4h 14m · Active 4h 14m

## Outcome (2026-12-26)
**Intent.** Pressing 3D on the web page must not freeze it.

**Applied solution.**
- P1: `OpenClock.kt` times the parts of an opening, shown with Show timings in `TimingsPanel`.
- P2: `HdBoardPane` is composed under the 2D map, which stays with its taps until the table has its terrain and every figure; the button says "3D…" and a tap on it cancels. `WebGpu.work` runs one job a frame (`gpu.mjs` `soon`), and the mesh is built 16 rows a job (`TableMeshes.steps`). Android keeps its own threads (`Gpu3d.pieces` is false there).
- Shaders (step 6): instead of a frame of each material on a 1 x 1 view, `LateShaders` in `gpu.mjs` answers Filament's questions about a program from its text while the browser compiles it alongside, keeps the values meant for it, and skips its draws until it is ready. The table shows only after a frame that skipped nothing.
- Sheets (step 3): one a frame and a faster loop were enough; no `createImageBitmap`. Step 4 left out: the idle bundle takes under 18 ms.

**The numbers after** (same machine and view as before; both pages built on the same main and measured in turn with no build running; two landscape runs and one portrait; ms):
| | Before | After |
|---|---|---|
| Longest stop, first opening | 463 to 469 | 200 to 212 |
| Other stops over 100, first opening | 268 to 283, 112 | 176 to 190, 138 to 159 |
| Longest stop, again | 124 to 128 | none of 50 or more |
| Table there, first opening | about 1,180 to 1,240 (the end of its longest stop) | 1,386 to 1,428 |
| 2D button back, again | 424 to 501 | 495 to 586 |

The table in P1 was taken while other builds ran, so its numbers are about three times these. With builds running, the longest stop went from 1,132 to 1,370 down to 579 to 624 (three runs each, not quite the same match).

**Against the target.** The total is about 1.2 times the old one (1.3 allowed). Opening again has no stop over 100 ms. **The first opening of a visit is still over it: three stops of 140 to 210 ms.** In a profile the time goes to Skia, the library that draws the rest of the page, asking for its own shaders (131 ms) and programs (46 ms) as it first draws the pane and the rings over the table. The third stop is a frame of the table itself (about 170 ms); none of its own shader questions wait, so it probably waits behind Skia's in the browser's graphics process (not proven). No second round, as planned.

**Tests.** `TableRendererTest`: six new cases (same picture in pieces, one a frame, cuts after the table, no part-drawn frame, a table changed meanwhile, closed with jobs waiting). They caught one bug: a path's ghosts asked for before their figure was up stayed missing. Quick picks 789 passed, app and web host 490 passed, production web build, CI. Emulator (`-gpu host`): Android's 3D opens and plays as before; after the two black openings of APP-245, 15 more all drew the table (told by the brightness of the picture; one was dark and not looked at).

**Left out.** The map builder's 3D look uses the same pane without a 2D map under it, so it keeps its dark box while opening. APP-245 (finding): the 3D table can be black on the emulator right after it boots; main's own APK does it too.

**Phone test:** APP-239 in 07, step 4.
