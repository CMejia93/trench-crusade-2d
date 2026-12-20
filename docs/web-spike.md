# The game in a browser: spike results (APP-116, 2026-12-20)

Code: branch `spike/web` (32d4d46, on Christian's PC only, never merged), folder `spike/web`. Measured on the PC (20 cores) with Kotlin 2.2.20, Node 22, and headless Chrome and Edge. Firefox and Safari are not installed there, so neither was tried.

## Decisions
- **Waiting in the worker: option (a)** of the plan's decision 4, `Atomics.wait` on a `SharedArrayBuffer`. It works in Chrome and Edge.
- **Option (b), replay, is out:** replaying a late game takes about 3 s against the 300 ms allowed (1.3 to 1.8 s on the JVM too).
- **Option A holds** (one engine, Compose for web): the download is small enough and panning is smooth. Compose Multiplatform **1.10.3** is the newest release built with Kotlin 2.2.20, so no Kotlin bump is needed; 1.11 and later need 2.3.20 or more.

## The engine on Wasm
- Untouched, the sources give 622 compile errors (many follow from others), 155 of them in `InteractiveSession.kt` and 81 in the command-line files. The causes: `Math.*`, `java.util` and `java.util.concurrent`, `@Volatile`, `synchronized`, `String.format` / `Locale`, `System`, resources, `Thread`, and JVM-only collection calls (`merge`, `putIfAbsent`, `toSortedMap`, `sortedSetOf`).
- About 250 lines of stand-ins cover all of it, with one edit to the engine itself: `HashSet` is final outside the JVM, and `ModelState.spellsCast` extends it.
- **Same games as the JVM:** 5 AI games and 4 whole sessions give the same log, line for line, once three things match: `SplittableRandom`'s numbers, `PriorityQueue`'s order for ties, and the order a `HashMap` or `HashSet` is walked in. With Kotlin/Wasm's own maps, which keep insertion order, the dice match but every game goes another way.

| Measure | Wasm | JVM |
|---|---|---|
| Data load | 35 to 64 ms | 141 to 245 ms |
| One AI against AI game, warm (median) | 2.9 s (Chrome) | 1.5 s |
| The first game | 7.2 s (Chrome) | 5.3 s |
| Replay of a session of about 98 prompts | 3.2 s median, 3.5 s max (Edge) | 1.8 s median (several runs at once); 1.3 s median, 1.6 s max (one run of 10) |
| Engine `.wasm` | 1.48 MB, 0.44 MB gzipped, 0.34 MB brotli | |

The timings had two or three runs going at once on the PC, so read them as about a quarter either way.

## Waiting in a worker
A Kotlin worker asks the page, blocks, and reads the answer from the shared buffer. Over 2,000 round trips the median was 0.03 ms in Chrome and 0.02 ms in Edge, the longest 0.6 ms. The page must be cross-origin isolated (COOP `same-origin`, COEP `require-corp`).

## The Compose page
Scenario I's board (43 x 37 cells) with 12 unit sprites, drag and wheel, and the whole engine linked in.

| Measure | Result |
|---|---|
| Download, brotli | 3.2 MB of code (Skia 2.6, app and engine 0.48, JS 0.08), 0.3 MB of rules data (gzip), 4.0 MB for the 12 sprite sheets |
| Download, uncompressed | 15.4 MB |
| First frame, cold / cached | 0.73 s / 0.20 s (Chrome, local server: no network time) |
| Sprites shown, cold / cached | 1.23 s / 0.62 s |
| Frame time while panning and zooming | 7.0 ms median, 7.1 ms at the 95th percentile, 14 to 27 ms at worst |

The sheets weigh more than the code, so BUILD-23's sprite packing matters more than trimming Skia. The mouse drag and wheel are in the page but were not tried by hand; the panning measured was driven by the page.
