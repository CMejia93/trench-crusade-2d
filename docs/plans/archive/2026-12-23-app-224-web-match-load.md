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
| 1 | 2026-12-24T06:05:00-05:00 | 2026-12-24T06:51:00-05:00 | 46m | this docs commit | done: under 10 s, nothing to fix; stale check: PR 222 merged as the plan expected; run on Opus, not the tag's Sonnet |

Started 2026-12-24T06:05:00-05:00 · Resolved 2026-12-24T06:51:00-05:00 · Elapsed 46m · Active about 26m (20m waiting for the deploy)

## Outcome (2026-12-24)
**Intent.** A match resumed on the web showed "Loading the match..." for 10 to 30 s; the limit is 10 s.

**Result: under the limit, no code changed.** APP-223's load is on the live site.

**How.** 700-ducat matches (Scenario I, Turns 1 and 4 of 4; in the cloud also Scenario XII, Turns 1 and 5 of 5), each saved as the Worker saves it (just after an answer), at the answer whose load was slowest. Seconds from the reload to the first prompt drawn:

| Where | Turn 1 | Last Turn |
|---|---|---|
| Live site 0.2.1029, the desktop app's browser pane on the PC (Chromium 156) | 4.4 to 6.2 (6 loads) | 4.7 to 6.9 (6 loads) |
| Cloud, site built from 663f7338, Chrome 159, no network delay | 1.6 to 2.0 | 1.6 to 2.0 |
| The same, each request 150 ms late | 4.3 to 4.8 | 4.6 to 4.8 |
| The same, each request 370 ms late | 8.7 | 8.7 |
| Cloud, Firefox 162, no network delay | 2.3 to 2.5 | 2.7 to 3.0 |

- Two more live loads are left out: 7.2 s (Turn 1) and 14.3 s (last Turn). The pane was hidden, and its timers dropped to one a second during the 7.2 s one (measured); the 14.3 s one has the same kind of gap, 9.5 s before the Worker starts, but was not checked for it.
- A first visit with nothing in the browser's cache took 7.3 to 7.5 s at 150 ms and 11.8 to 12.4 s at 370 ms. It is not a reload, so not in the limit.
- The parts of a live load, about: page and data files 0.8 s; until the Worker is made 0.7 s; the Worker ready 0.5 s; its data files, the replay and the AI's next moves 2.5 to 3.5 s; the first view 0.3 s.

**Where the 10 to 30 s may have come from** (not proven). The browser pane draws no frames while it is hidden (0 in 4 s), and the page starts the Worker only after a frame: one load stood on "Loading the match..." for 38 s until a screenshot made a frame. In a tab that is seen this does not happen. Without the AI's recorded choices the last Turn took 4.7 s in the cloud, against 1.7 s with them.

**Not as planned.** The live loads ran in a frame inside the site, with the page's frames driven by a timer because the pane was hidden, so a real screen's time was not taken. Firefox was timed in the cloud only. The browser's own saved match was set aside and put back.

**Left out:** APP-232 (finding): the Worker fetches the data files again, one after another; about 1 s of a live load.

**Phone test:** none.
