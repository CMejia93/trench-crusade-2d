# APP-232: the engine's Worker fetches its data files side by side (plan)

Written against 0a7998b9 (main, 2026-12-24, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], about 1 h; most of it is the web build and the timing. Runs in the cloud or on the PC. Any day, beside APP-120.
**Collisions checked (0a7998b9):** APP-120 (P2a-P2c built, not on main; its bundles were read): `app/build.gradle.kts`, `Platform.web.kt`, `test_web_browsers.mjs`; this plan touches none of them. APP-231, APP-218, APP-227, SIM-44, SIM-48, APP-103, APP-146: no shared file. No open finding in 06. The other unmerged branches are leftovers of merged work.

## Today
`runWorkerHost` (`engine/src/wasmJsMain/.../play/net/WorkerTransport.kt`) reads each data file with a blocking request when the engine first asks for it (`readText`): 8 files, one after another. The browser has them from the page's own load, but asks the site about each one again, so every match pays 8 round trips, about 1 s on the live site (APP-224). It is the same for all four kinds of Worker: a match, a hosted room, a simulation batch, the dice check.

**The way:** the Worker fetches all the files at once before it starts: 2 round trips (the list, then the files). Expected saving, an estimate: about three quarters of that second, more on a slow connection.
**Not taken:** the page handing its own files over saves the last 2 round trips too, but a page left open across a deploy would give old data to a new engine.

## Steps
1. **`onStart` in `WorkerTransport.kt`:** when the page's message comes, fetch `resources + 'index.json'` (the site has it: `resourceIndex` in `app/build.gradle.kts`), then every file it names with one `Promise.all`, as text, into an object by name. A file that fails is left out; no list, or one that cannot be read, gives an empty object.
2. **Start the engine with `setTimeout(() => f(...), 0)`** once they are all in, not from inside the promise. `f` never returns, and an error in it must still reach the page's `worker.onerror`; from a promise it would be an unhandled rejection, and the page would wait for ever.
3. **`resourceReader`** takes the text from that object, else `readText` as now. Correct the comments that say how files are read (here and at `resourceReader` in `Platform.wasmJs.kt`).
4. **`webHostSite` in `engine/build.gradle.kts`:** write `resources/index.json` into the test site (`doLast`, the same list as `resourceIndex`). Do not move `resourceIndex`: APP-120 changes the lines next to it.
5. Nothing changes in `WebMatch`, `WebRoom`, `WebBatch`, or the app.

## Tests
- `tools/test_web_host.mjs`: its server counts the requests under `/resources/` whose `Referer` is the Worker's script (`/webhost/`). In each step `book-refs.json`, which no match reads, is asked for as often as `models.json`: so the files came side by side, and none was asked for a second time. The match itself must still end as on the JVM.
- Once by hand with `index.json` taken out of the test site: `?play` still passes, on the old way of reading. Once with the test server answering 404 for `models.json` to the Worker only (by the `Referer`; the page needs the file too): the page says that it failed and does not hang.
- `:engine:webHostTest`, `:engine:wasmJsNodeTest`. No JVM test changes. The "Web" run on GitHub plays the same pages in Firefox, WebKit and Chromium: look at it before closing.
- **Timing:** APP-224's way (its Outcome in `docs/plans/archive/2026-12-23-app-224-web-match-load.md`): the built site, each request 150 ms late, a saved 700 match, three reloads before and three after, on the same build machine. Put the numbers in the Outcome. If it saves under 0.3 s there, do not keep the change; say so and close.

Commit: `APP: APP-232 the engine's Worker fetches its data files side by side`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
