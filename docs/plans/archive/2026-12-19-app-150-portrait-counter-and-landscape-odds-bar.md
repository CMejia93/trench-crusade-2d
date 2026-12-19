# APP-150: the force counter at the top centre in portrait, the odds bars wider in landscape (plan)

Written against d674d31 (main, 2026-12-19; the planner in the Claude Code project, planning conversation). No code changed. Size: 45-75 min Active (compared with APP-133's 2 m logged / about 30 min planned and APP-138's 11 m, both small HUD items). Lane and model: [CODE] [Sonnet] (app-only layout work with every step specified; no engine, rules or books). The camera part of the same request was folded into APP-141 (backlog) as an amendment to its plan (`docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`, "Amendment (2026-12-19, APP-150 planning: framing the target)").

## Why
Christian, 2026-12-19, phone check of targeting and the odds bar on build 0.2.534:

> camera should move as close as possible and aling to display both activating and target models
>
> \# on portrait
> move the force panel to the center top middle of the screen (ther's a space where it should fit just fine)
>
> \# on lanscape
> odds bar should be longer to optmize horizontal spsace ussage

The first line is APP-141 (amended; Christian chose on a card, 2026-12-19, that the 3D view also turns so both models lie across the screen). This plan covers the other two.

**Readings taken by the planner (Christian may overrule any before the item runs):**
1. **"The force panel"** is the force counter (`HudForceCounter`, "[badge] 9 vs 8 [badge]", APP-80) at the bottom right. In **portrait** it moves to the top centre, in the gap of the top row between the ☰ row and the camera bar, vertically centred on the ☰ row. In **landscape** it stays at the bottom right (Christian named portrait only, and APP-128's bar layout keeps its room there).
2. **When the gap is too narrow** (a very narrow phone, or a ☰ row that has not shrunk to icons): the counter goes directly under the top row, centred on the screen, and the top-centre column (`hud-calc`) starts under it. It never overlaps the ☰ row or the camera bar.
3. **"Longer odds bar"** applies to every bar of the top-centre column in **landscape** (`OddsBar`, `ChargeBar`, `TestsBar`, `AreaBar`, and the cover pill that lines up with them): the bar takes the whole room between the ☰ row and the camera bar (the column keeps APP-133's same inset on both sides, so it stays centred), up to a new cap `CALC_MAX_WIDE = 600 dp`, and lays out as **one row**: on the left the ƒ mark, the target's badge and the weapon with its range (two lines, no ellipsis needed at that width), on the right the chances (label over value, as today), spread evenly. Its height stays about 44 dp (APP-133 asked for a taller bar; this keeps it, it only widens). **Portrait** keeps APP-133's two-line bar at most 340 dp wide.
4. When the landscape room is under 420 dp (a small landscape phone with a wide ☰ row), the bar keeps the two-line portrait layout at that width: one row would squeeze the chances.

## Today (d674d31)
- **Counter:** `HudForceCounter` (`HudActionBar.kt` ~223-237, at most `HudLayout.COUNTER_WIDTH` 150 dp, about 34 dp tall), placed in `GameScreen.kt` ~849-855 at `Alignment.BottomEnd` with `HudLayout.counterBottom` (`HudCamera.kt` ~98-106) and measured as `hud-count`. `counterShown = wide || (sheetId == null && !menuOpen)` (~848). The counter's rect feeds the model sheet's bounds (`bottomTops`, ~913) and the roll strip's reserved list and bottom spots (~942-947, `counterLifted`). `BarLayout.counterAbove` (`HudCamera.kt` ~121-140, ~192) is true in portrait ("the counter is always above the bar").
- **Top row in portrait:** `hud-top` (☰ ↶ 🎲 chip, "Your choice"), capped by `menuRowMaxWidth(screenW)` and icon-only when `menuRowCompact` (APP-138); the camera bar at the top right (`cameraOffset()`, `CAMERA_WIDTH` 126 dp, `CAMERA_HEIGHT` 33 dp).
- **Top-centre column:** `hud-calc` (`GameScreen.kt` ~666-680), placed by `HudLayout.calcPlacement(screenW, topRight, topBottom, cameraBottom)` (`HudCamera.kt` ~46-53; APP-149 changes this function and how its inputs are measured); width capped at `CALC_MAX` 340 dp. Bars: `CalcBarFrame` and `CalcCell` (`Sidebar.kt` ~88-110), `OddsBar`, `ChargeBar`, `TestsBar`, `AreaBar` (`Sidebar.kt` ~110-180), each two `Row`s inside the frame.
- **Tests:** `app/src/test/kotlin/tc/app/HudLayoutTest.kt` (APP-133's centring and overlap cases at 640 × 360, 800 × 360, 360 × 800; APP-128's bar cases; APP-149 adds its repro there or in `MatchStartLayoutTest.kt`).

## Files this item touches (for sequencing)
`app/.../GameScreen.kt` (counter placement, `counterShown`, the column's top, `bottomTops`, the roll reserved list), `app/.../HudCamera.kt` (`HudLayout`: a counter placement function, `calcPlacement`'s top, `CALC_MAX_WIDE`, `counterBottom` and `BarLayout.counterAbove` in portrait), `app/.../Sidebar.kt` (`CalcBarFrame` and the four bars' wide layout), `app/.../HudActionBar.kt` (only if the counter needs a compact form), `app/src/test/.../HudLayoutTest.kt`, `docs/07-phone-tests.md` (smoke steps 4 and 7, phone-only APP-54-style layout steps if present). No engine, no i18n catalogs (no new text), no menu screens.

- **APP-147** (backlog, PR 48): `Fit.kt`, `ScreenFrame.kt`, `Setup.kt`, `QuickMatchUi.kt`, catalogs, 07's APP-122 section. No shared file except 07 (different sections). Ordered before this item.
- **APP-149** (backlog): `GameScreen.kt` (the HUD box measuring, the `hud-calc` column at ~674), `HudCamera.kt` (`calcPlacement`, `cameraOffset`), `HudLayoutTest` or a new test. **Same lines** as steps 2 and 3 here: ⛓ this item waits for APP-149.
- **APP-148** (backlog): `Menu.kt`, the menu tests, catalogs, 07's APP-122 section. No shared file. Ordered before this item, as Christian asked for one build at a time.

## Steps
0. **Start from APP-149's code.** Read APP-149's Outcome: `calcPlacement` and the `hudRect` measuring are its versions (clamped, measured against the HUD box). Build on them; do not reintroduce a saved origin.
1. **Counter placement (pure, `HudCamera.kt`):** `fun counterTop(screenW: Dp, topRight: Dp?, topBottom: Dp?, counterW: Dp?): CounterTop?` returning null in landscape (the caller passes `wide`) and otherwise `CounterTop(top: Dp, inRow: Boolean)`. With `w = counterW ?: COUNTER_WIDTH` and `left = (topRight ?: menuRowMaxWidth(screenW)) + CALC_GAP`, `right = screenW - CAMERA_WIDTH - CALC_GAP`: when a counter centred on the screen fits between `left` and `right`, `inRow = true` and `top` puts its centre on the ☰ row's centre (`CAMERA_TOP + (CAMERA_HEIGHT - counterH) / 2`, clamped to ≥ 4 dp); else `inRow = false` and `top = max(topBottom ?: ROW_BELOW, CAMERA_TOP + CAMERA_HEIGHT) + 4.dp`. Negative or non-finite inputs count as unmeasured (APP-149's rule). Always centred on the screen (centring between `left` and `right` instead would look off-centre beside the column below).
2. **`GameScreen`:** in portrait (`!wide`) draw `HudForceCounter` at `Alignment.TopCenter` with `padding(top = counterTop.top)`, measured as `hud-count`; in landscape keep today's bottom-right placement unchanged. Portrait `counterShown`: hidden only while the pause screen (`menuOpen`) or a full-screen panel (the roll history in portrait) is open; a model sheet (bottom sheet) no longer hides it, since it no longer sits at the bottom. In portrait, `counterLift`, `counterLifted` and the counter's entries in `bottomTops` and the roll strip's bottom spots no longer apply (the counter is not at the bottom); keep them for landscape. `BarLayout.counterAbove` becomes false in portrait (nothing to keep above the bar); update its KDoc and `barLayout`'s.
3. **The column under the counter:** when the counter is not `inRow` (step 1), `calcPlacement` takes the counter's bottom (`hud-count`'s measured bottom, or `top + 34 dp` before the first layout) as the top it must clear: the column's `top` becomes `max(today's top, counterBottom + 4.dp)`. When the counter is in the row, nothing changes (the column already goes under the row in portrait, APP-133).
4. **Wide bars (`Sidebar.kt`, `HudCamera.kt`):** `HudLayout.CALC_MAX_WIDE = 600.dp` and `CALC_ONE_ROW_MIN = 420.dp`; `calcPlacement` returns the column's `maxWidth` too: in landscape (`wide`) the room between its insets capped at `CALC_MAX_WIDE`, in portrait `CALC_MAX`. `GameScreen` passes it to the column's `widthIn(max = …)` and down to the bars (a `wideRow: Boolean = maxWidth >= CALC_ONE_ROW_MIN && wide` parameter, or a `CompositionLocal` if threading it through four functions is clumsy). `CalcBarFrame` takes the max width instead of the fixed `CALC_MAX`, and with `wideRow` the bar is **one `Row`**: a left `Column` (weight 1, the ƒ mark, badge and weapon on its first line, range and notes on the second) and a right `Row` of `CalcCell`s (weight about 1.2, `SpaceEvenly`). `CalcCell` is unchanged, so the height stays about 44 dp. In portrait, or under `CALC_ONE_ROW_MIN`, today's two-line layout. The cover pill and the dash limit line in the same column keep centring and simply get the wider cap.
5. **Insets for the camera:** the fixed top band (`INSET_TOP` 110 dp) already covers a counter at the top in portrait; the portrait bottom band (`INSET_BOTTOM_PORTRAIT`) no longer needs room for the counter above the bar, but leave the constant alone here: APP-141 (backlog) replaces the bands with measured insets.
6. **Tests (`HudLayoutTest`):**
   - `counterTop`: at 360 × 800 with a compact ☰ row (measured right edge about 100 dp), the counter is in the row, centred on the screen within 1 dp, and overlaps neither `hud-top` nor `hud-camera`; with a ☰ row whose right edge is 200 dp it goes under the row, and `hud-calc` starts under it; at 800 × 360 it returns null (landscape keeps the bottom right).
   - The column's width: at 800 × 360 with an odds bar armed it is wider than 340 dp and at most `CALC_MAX_WIDE`, still centred within 1 dp and clear of `hud-top` and `hud-camera` (APP-133's case, cap updated); at 360 × 800 it is at most `CALC_MAX`; at 640 × 360 with a wide ☰ row (room under `CALC_ONE_ROW_MIN`) the bar keeps two lines.
   - A bar's height in the one-row layout is no taller than in the two-line layout (Robolectric measure of `OddsBar` with the long weapon "Bow of Lethe (Fell Arrows: +2 INJURY DICE)").
   - APP-128's portrait bar cases updated for `counterAbove = false`.
   App compile, app tests (`HudLayoutTest`, then the app suite once). No engine code changes, so no engine suite or slow classes (05).
7. **07:** smoke check step 4, "The bottom right shows both factions' badges and how many models each has left" becomes "The force counter (both badges and models left) is at the top centre in portrait, between the Menu row and the camera buttons, and at the bottom right in landscape." Step 7 adds: "In landscape the odds bar at the top is one wide row (weapon on the left, chances on the right) and still clear of the Menu row and the camera buttons; in portrait it is two short lines." If 07's APP-54 section still has steps naming the force counter (steps 2 and 6), say "the force counter (top centre in portrait)".

## Coordination with other plans (amended in the same commit)
- **APP-134** (backlog, scoreboard): it replaces this counter. Amended: in portrait the scoreboard takes the counter's top-centre spot from this item (`counterTop`), its two rows compact (stripe, badge, models left, VP, ▶; the "You" / "AI" labels only when they fit); landscape keeps the bottom right; the Turn panel stays at the bottom left in both.
- **APP-131** (backlog, roll strip at the top centre): amended: in portrait the strip goes under the top row and under the counter when the counter is not in the row; its room check in the top row counts the counter.
- **APP-141** (backlog): amended for the targeting framing (Christian's first line); its measured insets include `hud-count` wherever it is.
- **APP-136** (backlog, roll history handle under the strip's spot): no change; it follows APP-131's spot.
- **APP-133** (done, 08): its two-line bar stays the portrait layout; this item only widens landscape.

## Not in this plan
- The camera when a target is picked (APP-141, amended).
- Moving the counter in landscape.
- Any change to the bars' content (which chances show).

Commit: `APP: APP-150 force counter at the top centre in portrait, wide odds bars in landscape`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T21:19:01-05:00 | 2026-12-18T21:23:03-05:00 | 4m | 6d57389 (PR 60) | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-18T21:19:01-05:00 · Resolved 2026-12-18T21:23:03-05:00 · Elapsed 4m · Active 4m

## Outcome (2026-12-18)
**Intent:** in portrait the force counter in the free space at the top centre; in landscape a longer odds bar that uses the horizontal space.

**Applied solution** (6d57389, PR 60): `HudLayout.counterTop` places the counter centred on the screen, level with the ☰ row, or under it with the bars' column below. `HudLayout.calcPlacement` returns a `CalcShape` (width, fill, one row), handed to the bars through `LocalCalcShape`; `CalcBarFrame` lays out head, note and chances as one row or two lines. In landscape the bars fill the room between the ☰ row and the camera bar up to 600 dp, one row from 420 dp. Tests: `HudLayoutTest` (`counterGoesInTheTopRowOrUnderIt`, `calcColumnIsWiderInLandscape`, `oddsBarIsOneWideRowInLandscape`, the portrait overlap cases), app compile and the whole app suite (133).

**Differences from the plan:**
- The full-size counter (about 120 dp) cannot fit centred beside the camera bar at 360 dp (there is room for 96 dp), so under about 394 dp wide it is drawn smaller (`HudLayout.counterCompact`: 20 dp badges, 13 sp counts). With two-digit counts on both sides it may still go under the row there.
- `AreaBar` lists several models, so in landscape it shows them two to a line instead of as a single row.
- `counterBottom` is for landscape only now; its portrait cases and `CONFIRM_CLEAR` are gone.

**Left out:** nothing.

**Phone test:** smoke check steps 4 and 7, APP-54 steps 1, 2 and 4 (reworded). Not seen on a phone yet.
