# APP-254, APP-255: landscape places, and panels that use the screen (plan)

Written against 77a43ee (planning conversation). No code changed.

**Lane, model, size:** a pull request each, no gate. APP-254 [CODE] [Opus], 75-90 min. APP-255 [THREAD] [Opus], 2 to 2.5 h.
**Waits:** APP-253, then in number order. `PROTOCOL` 25 for APP-255 (step 4).
**Collisions checked (77a43ee):** all six items of 2026-12-27 (APP-250 to 255) touch `GameScreen.kt`, so they run one at a time, in number order. APP-248 (PR 311, in progress): `UnitFigure.kt`, `Platform.web.kt`, `Table3d.web.kt`; start after it is merged. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `HudCamera.kt`, `Board.kt`, `HdBoard.kt`, `InteractiveSession.kt`; they rebase on this work. APP-28 H7 (removes the Classic layout) edits `GameScreen.kt` and `Sidebar.kt`: ordered. APP-103 (badges in `HudActionBar.kt`): ordered.

## Christian's findings (2026-12-27)
- "In Landscape, Activation panel displays from bottom."
- "In Landscape, display summary model status at center top, but bellow the buttoms panel height."
- "Remove the dice roll panel drawer, make it a button at the top of the screen."
- "Replace the small force panel with a larger one that uses most of the screen (like the pause panel) to display the information of both warbands models (faction, variant, models, model quantity)."
- "When displaying the full model status panel use most of the screen like the pause panel"
- "the deploy panel also moves to the bottom in landscape" (answering how the first line was read)

## APP-254: landscape
Files: `GameScreen.kt`, `HudCamera.kt` (`HudLayout`), `HudDeployRow.kt`, `HudStatPanel.kt`, `HudLayoutTest`, `ModelSheetTest`.
1. **Both panels, to deploy (`HudDeployRow`) and to choose a unit to activate (`HudPickRow`),** are a row along the bottom edge in landscape too, sliding up from it, with "Auto" or "Activate" fixed at the right end. The column at the left goes: the `column` parameter, `DEPLOY_COL_W` and `leftPanel` for these two, with `HudLayout.edgeOf(HudPanel.DEPLOY, …)` BOTTOM in both orientations. The bar with ✔ and ✕ while a unit is placed (`HudPlaceBar`) and the notes stand clear of the row. The Turn panel and the scoreboard rise above the row as they do in portrait (`counterLift`); `hudInsets` count it at the bottom, so the camera centres in what is left.
2. **The summary of a unit** (`HudStatPanel`) stands at the top centre in landscape, its top edge just under the row of buttons, whatever side it was on. Portrait does not change. The roll strip and the odds bars start below it when both show; if they do not fit, the summary gives way, since the dice matter then.
3. **Small phones:** at 640x360 the summary, the row and the buttons must fit with table to be seen between: use the lower cards of APP-251, and show the summary wide and low (two columns of stats). `statRect` and `statHeight` say the room.
4. **Tests** at 640x360, 800x360 and 1280x800: both rows touch the bottom and nothing is left at the left edge; the Auto card is on the screen before and after scrolling; a place in the Deployment Zone nearest the bottom can still be brought clear of the row and chosen; the summary is centred and below the buttons; nothing covers "Activate", the Turn panel or the scoreboard; portrait numbers are as before.

**07:** reword the deployment and activation lines for landscape.
Commit: `APP: APP-254 landscape: deployment and activation from the bottom, unit summary at the top centre`.

## APP-255: full-screen panels
Files: `GameScreen.kt`, `HudRollHistory.kt`, `HudModelSheet.kt`, `HudActionBar.kt`, a new `HudForces.kt`, `HudCamera.kt`, `Simulator.kt` (`Warband`), `Roster.kt`, `CampaignRoster.kt`, `Protocol.kt`, the texts.
1. **One frame, `HudFullPanel`:** what the pause screen has: dark behind, most of the screen, its own ✕ where ☰ is, Back and a tap outside close it, the content scrolls. The match goes on behind it. One at a time; all join `closePanels()` of APP-253.
2. **Roll history:** a 🎲 button in the row at the top left, after ↶ and the tape, opens it in the frame. The drawer, its handle (`hud-handle`) and pulling the strip down go, with `HistoryDrawer`'s numbers and the room kept for the handle in `statTop`. The row must still fit at 360 dp wide beside the camera's buttons. The Classic layout keeps its own until APP-28 H7.
3. **Full status of a model** (`ModelSheet`) uses the frame in both orientations: one column in portrait; in landscape the figure and stats at the left, weapons, kit and rules at the right. The PC layout, which has its own lists, does not change.
4. **Warbands panel:** the small scoreboard stays as the counter of points and, with the Turn panel, is no larger; a tap on it opens the new panel instead of the Glorious Deeds window. Both warbands, side by side in landscape and one under the other in portrait. For each:
   - its name and whose it is, badge, faction and variant;
   - each kind of model: figure, name, and how many are left of how many ("3 / 4"), those Down or out of action told apart; a tap opens that kind's full status;
   - totals: models left, value left, Victory Points; then Glorious Deeds as a last section, as in today's window.
   What a scene hides from a player (reinforcements waiting, the Force left out) is shown only as `ViewState` already gives it.
   `Warband` has no faction or variant today: add `faction` and `variant`, both null by default, filled in `Rosters.warband` and `CampaignWarband.toWarband`. An old save or a made-up warband shows its models' faction and no variant. They go to an online guest in the greeting: `PROTOCOL` 25 with its line; a match saved before still opens.
5. **Tests:** the three panels cover most of the screen at 360x640 and 640x360, close with ✕, Back and a tap outside, and only one shows; no `hud-handle`; 🎲 opens the history; the counts agree with the state after a model dies; a variant of a template shows its name for host and guest; an old save opens; Spanish fits.

**07:** reword the lines of the model sheet and the roll history, drop the phone test "APP-136: the roll history handle", add one for the warbands panel.
Commits: `APP: APP-255 the roll history behind a button and the full status on most of the screen`, `APP: APP-255 the warbands panel`.

## Execution log
**APP-254**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC, Opus) | 2026-12-27T20:06:58-05:00 | 2026-12-27T20:31:22-05:00 | 24m | 948fe7a7, PR 316 | done |

Started 2026-12-27T20:06:58-05:00 · Resolved 2026-12-27T20:31:22-05:00 · Elapsed 24m · Active 24m. Stale check: small drift.

**APP-255**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC, Opus) | 2026-12-27T20:48:25-05:00 | 2026-12-27T21:20:43-05:00 | 32m | 2fd55404, PR 318 | done |

Started 2026-12-27T20:48:25-05:00 · Resolved 2026-12-27T21:20:43-05:00 · Elapsed 32m · Active 32m. Stale check: no drift.

## Outcome APP-254 (2026-12-27)
- **Intent:** in landscape the panels to deploy and to choose a unit come from the bottom, and the summary of a unit is at the top centre, below the buttons.
- **Applied:** `HudDeployRow` and `HudPickRow` are the same row in both orientations; the column, `DEPLOY_COL_W` and `leftPanel` are gone. The Turn panel, the scoreboard and the notes stand over the row. `HudStatPanel` has a wide, low form (stats two by two beside the kit) at `HudLayout.statTopWide`. Commit 948fe7a7, PR 316. Tests: `HudLayoutTest` (640x360, 800x360, 1280x800), `SelectionTest` (the lowest place in the zone).
- **Differs:** the model sheet takes the row's place in landscape too (`sheetCovers`): over the row and the scoreboard it had no height left on a phone; APP-255 replaces that sheet. On the 2D map the table can be dragged as far as the panels over its edges (`BoardPane.over`), or its lowest places could not be reached. A unit read while the camera is locked on another, and standing under the summary, is brought clear of it. On a phone the summary gives way to a roll while you choose a unit (`statLeavesRoom`).
- **For APP-255:** `statTopWide` and `statLeavesRoom` keep room for the history handle, which goes there.
- **Left out:** nothing. **Phone test:** none (smoke check, steps 3 and 4).

## Outcome APP-255 (2026-12-27)
- **Intent:** the roll history opens from a button at the top; the full status of a model and a new panel of both warbands use most of the screen, like the pause panel.
- **Applied:** `HudFullPanel` (new `HudForces.kt`) is the one frame: dark behind, ✕ where ☰ is; ✕, Back and a tap outside close it. 🎲 (`hud-dice`) opens the roll history; the drawer, its handle and pulling the strip down are gone. `ModelSheet` is one column in portrait and two in landscape. A tap on the scoreboard opens `HudForces`: name, faction, variant, models and value left, Victory Points, each kind of model with how many are left, Down and out, then the Glorious Deeds; a tap on a kind opens its full status, and closing it goes back. `Warband` has `faction` and `variant`; `PROTOCOL` 25, and a match saved with 24 opens. Commit 2fd55404, PR 318. Tests: `FullPanelTest` (new), `HudLayoutTest`, `ModelSheetTest`, `SelectionTest`, `LoopbackMatchTest`, `SavedMatchTest`, `CampaignRosterTest`.
- **Differs:** in landscape a model's latest Activation is under its stats, at the left. With the handle's room free, a roll fits under the unit summary on a phone in landscape, so both show. The PC layout has no 🎲 (its rolls are listed at the right) and keeps its model list, but a tap on its scoreboard opens the warbands. A new question, deploying and choosing a target close the panel.
- **Left out:** nothing. **Phone test:** 07 "APP-255".
