# APP-224: a saved match on the web opens fast (plan)

Written against 35ce7211 (main, 2026-12-23, the planner). No code changed or run.

**Lane, model, size:** [THREAD] [Sonnet] to measure, 30-45 min. ⛓ waits for APP-211 (PR 222, with APP-223): it changes how a match is loaded, and may be the whole fix.
**Collisions checked (35ce7211):** APP-223, APP-211 (PR 222): `WebMatch.kt`, `Main.kt` of the web page, `SoloHost.kt`, waits for them; BUILD-31, BUILD-33: the compiler of the same page, measure on whichever is on main and name it.

**Seen (BUILD-23, live site, Chromium on the PC):** a reload that resumes a match shows "Loading the match..." for 10 to 30 s, already in Turn 1. The replay alone should be short there, so part of it may be the Worker's start (its Wasm and the data files), not the match.

1. Once PR 222 is on main and deployed: a 700 match against the AI, saved in Turn 1 and in the last Turn. Reload each three times in Chromium and once in Firefox. Note the time from the reload to the first prompt.
2. Split it, with `performance.now()` marks in a local build: page and data files; the Worker ready; the replay done; the first view drawn. Same match both times.
3. **At most 10 s for every one: close the item** with the table in the Outcome (APP-223's own limit).
4. Over it: write in the Outcome which part takes the time, with a profile of that part, and leave a finding for the planner. Do not fix it here, unless it is a file fetched twice or the Worker started late (under 30 lines).

Do the tests in a private window, or set the browser's saved match (`tc.match.*` in localStorage) aside first and put it back.

Commit: docs only, or `APP: APP-224 <what>`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
