# APP-164: in portrait the roll strip always sits under the top buttons, the screen's width (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. 30-60 min: find the path that puts it low, then one placement rule and its test. Compare APP-131 (30 min, the rule this changes) and APP-150. Phone check needed (portrait layout).

## The finding (Christian, 2026-12-20)
"On portrait mode dice roll panel sometimes appears at bottom and sometimes at top; it should always be displayed below the top buttons and occupy the width of the screen."

## Today (16edcb7)
- The HUD's roll strip is `HudRolls` (`GameScreen.kt` ~1170-1215), a `HudSlide(SlideEdge.TOP)` aligned `TopCenter` with `padding(top = topFor(width))`. Its width is `STRIP_WIDTH` (220 dp x `ROLL_SCALE`) or, pinned, `CARD_WIDTH` (at least 260 dp), capped at the screen width minus 12 dp.
- `HudLayout.rollTop` (`HudCamera.kt` ~165): 4 dp from the top when the strip fits between the ☰ row and the camera bar, else under both. An unmeasured edge falls back to the row's and bar's own sizes (`menuRowMaxWidth`, `CAMERA_WIDTH`, `ROW_BELOW`, `CAMERA_TOP + CAMERA_HEIGHT`).
- The roll history handle (`HudHistoryDrawer`, APP-136) and the calculation bars (`hud-calc`, APP-131/150) are placed under the strip's measured rect.
- The Classic layout (Options, HUD off) shows rolls in the side panel (`LogPanel`), which in portrait is the lower half of the screen (`GameScreen.kt` ~1146, `Column { map; side }`).
- Nothing in the code places the HUD strip at the bottom, so step 1 has to find what Christian saw.

## Steps
1. **Find the low panel** (15 min, no guessing). Candidates, in order: (a) the Classic layout's `LogPanel` (rolls at the bottom half in portrait), if Christian's phone has the HUD switched off or a screen falls back to it; (b) a prompt that shows dice (a Blood Marker, Blessing or Black Heart prompt, `HudPrompts.kt`) in the bottom prompt sheet; (c) `rollTop` right after a rotation, when `hud-top`/`hud-camera` rects are stale from landscape; (d) the pinned `RollCard` taller than the space, pushed by `HudSlide`. Check each with a Robolectric test at a portrait size (`HudLayoutTest` / `MatchStartLayoutTest` set-ups, 411 x 891 dp and 360 x 780 dp). If none matches, ask Christian for a screenshot (gate) and stop there; otherwise go on.
2. **Failing test first** (`HudLayoutTest`): in portrait (`screenW < screenH`), `rollTop` is never 4 dp (never beside the ☰ row and camera bar): it is under both, `maxOf(☰ row bottom, camera bar bottom, the portrait counter's bottom when it sits under them (`counterTop`)) + 4 dp`; and the strip's width is `screenW - 12 dp` (6 dp each side). Landscape keeps APP-131's rule unchanged (existing tests stay green).
3. **Placement.** Give `rollTop` the orientation (or a `portrait: Boolean`) and a `rollWidth(screenW, portrait, pinned)` beside it; `HudRolls` uses both, pinned or not (the pinned card is the same width in portrait). The history handle and the calculation bars already follow the strip's measured rect; check them in the same test.
4. **Fix what step 1 found**, if it is not the HUD strip: (a) Classic in portrait shows its newest roll strip at the top of the map the same way (one `RollStrip` over the map, the side panel keeps the list), or (b) the prompt's dice stay in the prompt (it is a choice, not a roll) and the roll itself still shows at the top. Say which in the Outcome.
5. App compile, `:app:testDebugUnitTest`. Commit: `APP: APP-164 portrait roll strip under the top buttons, full width`.

## Order with other items
APP-159 (finding: a portrait scoreboard under the ☰ row) changes `counterTop` in the same function family. It is not planned yet; when it is, it builds on this rule (the strip goes under the scoreboard too). No lock.

## Phone test
A phone-only test (portrait layout, 01 "Phone tests"): add to 07 as `APP-164`: "Portrait, HUD on. Roll dice several times (a shot, a charge, a Dash, an Injury Roll) and rotate once mid-game. Expect: every roll strip appears under the ☰ row and the camera buttons, as wide as the screen, never at the bottom; tapping it opens the full card at the same place." Nothing in 03 waits for it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-20T17:12:00-05:00 | 2026-12-20T17:35:00-05:00 | 23m | see PR 146 | stale check: small drift (APP-118 moved the app files to `commonMain`); done (Sonnet, tagged Sonnet) |

Started 2026-12-20T17:12:00-05:00 · Resolved 2026-12-20T17:35:00-05:00 · Elapsed 23m · Active 23m

## Outcome (2026-12-20)
**Intent.** In portrait the roll strip is always under the top buttons and as wide as the screen, never at the bottom or beside the buttons.

**Applied solution.** PR 146. Step 1: nothing in the HUD places the strip at the bottom; what varied was APP-131's rule (4 dp beside the ☰ row when it fits, else under it), and the strip was only 220 dp wide. `HudLayout.rollTop` takes `portrait` and `counterBottom` (the force counter's bottom when it sits under the buttons, `counterUnder`) and in portrait is always under the ☰ row, the camera bar and the counter; new `HudLayout.rollWidth` (screen width less 12 dp in portrait, as drawn in landscape, pinned card included). `HudRolls`, the camera insets and the history handle use both. Test: `RollStripTest` (360, 411 and 480 dp, counter under, unmeasured pieces, landscape unchanged). Differences from the plan: step 4 not needed for the HUD; the Classic layout's side panel (lower half in portrait) is untouched, since APP-28 H7 removes that layout.

**Left out.** If Christian's phone has the HUD switched off, the log in the lower half is the Classic layout; nothing to fix before APP-28 H7. The phone check below confirms what he saw.

**Phone test.** `APP-164` in 07.
