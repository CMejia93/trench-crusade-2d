# APP-159: a portrait scoreboard that holds the turn (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [CODE] [Sonnet], 1.5-2 h. **Gate: Christian picks the layout from step 1's pictures.**

## Today
Landscape has `HudScoreboard` and `HudTurnPanel` (`HudActionBar.kt` ~245-300). Portrait keeps APP-150's one-line counter (`HudLayout.counterTop`, `HudCamera.kt` 80) and the top chip's "T2/5 · VP 3-1". At 360 dp wide the room between the ☰ row and the camera bar is too narrow for two rows.

## The choices
- **A (recommended):** a two-row panel centred under the ☰ row, the turn as a thin header over the two rows (badge, name, count, VP). Costs about 40 dp more height than the counter.
- **B:** one line under the ☰ row, full width: my side, the turn in the middle, their side. Costs nothing more than the counter, but the names are dropped.

## Steps
1. Draw A and B with the real composables at 360 x 800 and 411 x 891 in a Robolectric picture test, over a match with an odds bar and a prompt open. Send Christian the pictures with the recommendation, and stop.
2. Build the chosen one: `scoreRows(view, ...)` and `turnText(view)` as in landscape, tap opens the deeds; `counterTop` places it, always under the ☰ row in portrait; `calcPlacement` already starts the calculation bars under its measured bottom.
3. The top chip shows the dice alone in both orientations (`GameScreen.kt` chip text).
4. `HudLayoutTest`: at 360 x 800 the panel meets neither the ☰ row, the camera bar, the bars nor the roll strip; landscape unchanged. Remove `counterCompact` if nothing uses it.
5. App compile and `:app:testDebugUnitTest`. Classic layout is not touched (APP-28 H7 removes it).

Commit: `APP: APP-159 portrait scoreboard`. **Phone test:** none; the pictures are the check.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| APP-159, APP-178 batch | 2026-12-22T04:27:36-05:00 | 2026-12-22T05:32:58-05:00 | 1h 5m | `APP: APP-159 portrait scoreboard` and two follow-ups | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-22T04:27:36-05:00 · Resolved 2026-12-22T05:32:58-05:00 · Elapsed 1h 5m · Active 1h 5m (shared with APP-178)

## Outcome (2026-12-22)
**Intent:** in portrait, a scoreboard with names, counts, VP and the Turn, in place of the one-line counter.

**Applied solution:** layout A. Christian was away and asked for the recommended option on decisions, so the gate was passed without his pick and B was not drawn. `HudScoreboard` takes the Turn as a thin header (`turn`) with rows of 26 dp; `HudLayout.counterTop` puts it under the ☰ row and the camera bar, always. The calculation bars, the roll strip and the resting framing (`INSET_TOP_PORTRAIT`) start under it. `HudForceCounter`, `counterCompact` and the text `ui.hud.vs` are gone. Tests: `HudLayoutTest` (`scoreboardGoesUnderTheTopRow`, `portraitScoreboardClearsTheBars` at 360 and 411 dp, the portrait overlap checks); pictures at both sizes with an attack armed.

**Differs from the plan:** step 3 (the chip shows the dice alone) was already so since APP-136. The pictures showed the roll history's handle over the "Tap a target" line, so the handle now hides while a target is chosen (`otherPanel`, `GameScreen.kt`). On a table with decks the scoreboard also goes under the Ground / Upper switch.

**Left out:** nothing. **Phone test:** none; APP-54 steps 1, 2 and 4 reworded.
