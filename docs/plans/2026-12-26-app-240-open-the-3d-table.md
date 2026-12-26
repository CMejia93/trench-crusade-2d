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

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
