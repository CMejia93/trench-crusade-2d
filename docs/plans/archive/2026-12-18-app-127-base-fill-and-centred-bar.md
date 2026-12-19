# APP-127, APP-128, APP-129: filled bases instead of chevrons, a centred bar of equal buttons, ▶ Activate in the bar (plan)

Written against commit d489573 (2026-12-18, the planner in the Claude Code project). No code changed.

**Items, lanes, models, sizes** (Active-time estimates, compared with APP-81's 1 m, APP-82's 34 m shared session and APP-85's 2 m, all run by Opus):
- **APP-127** [CODE] [Opus]: the base disc filled in the side's colour for a model that can still activate, the ring alone otherwise; the gold chevrons go. 45-75 min. Opus because the 3D fill is drawn in the Filament scene (rendering), not on the overlay.
- **APP-128** [CODE] [Sonnet]: the action bar centred on the screen, all its buttons the same width, narrower as more buttons show. 30-45 min.
- **APP-129** [CODE] [Sonnet] (⛓ waits for APP-128: it uses `HudLayout.barLayout` and the equal button): ▶ Activate moves from over the model into the action bar; the ▶ marker over the model goes. 20-30 min.

Run them in the 03 order, APP-127, APP-128, APP-129; one session is fine. One commit per ID.

**Asked (Christian, 2026-12-18, during the APP-54 phone check, after step 1 passed):** "remove the chevrons from activable units, instead paint the circle that represents the base size of an unit with the color of the player side, when an unit can't be activated paint the ring only. Move the play button from being on top of the unit to the action bar. Action bar is not centered to screen and buttons should have the same size (reduce size when more buttons appear)."

**Readings taken by the planner (tell Christian; he may overrule any before it runs):**
1. **Which models are filled.** A model is filled when it can still activate this round: alive, on the table, not `activated`, not the active model or the waiting half of a paired Activation (`view.activeId`, `view.pairId`). That holds for **both sides**, each in its own side's colour (yours blue, the enemy's crimson, as the APP-81 ring), so the table shows at a glance what each side has left, like the force counter. While you pick a model (`Prompt.PickModel`), your side is filled exactly for `candidates` (a model a rule keeps from activating stays a ring). Everything else, Out of Action excluded since it is not drawn, is the ring alone.
2. **The fill is translucent** (alpha about 0.45) so the ground and terrain show through; the ring stays on top at its APP-81 width and alpha.
3. **▶ Activate lives in the action bar while you pick a model.** Today the bar shows only for `Prompt.PickAction`. While `Prompt.PickModel` in the tactical HUD and a candidate is previewed, the bar shows two buttons: ⓘ (that model's sheet) and ▶ Activate (with the model's name, cut to fit). With nothing previewed the bar is hidden, as today. A second tap on the previewed model still activates it (APP-82, kept: it is quick and nothing asked to remove it). The Classic layout (Options > Full-screen map off, removed later by APP-28 H7) keeps activating from its list (`Sidebar.kt` ~435) and by the second tap.
4. **Centred on the screen** means the bar's centre is the screen's centre in both orientations, not the centre of the room left of the force counter (APP-85 centred it there, which is what Christian saw as off-centre). Where a centred bar would reach the force counter, the counter moves up above the bar (it already does that in portrait, `HudLayout.counterBottom`).
5. **Equal size** means equal width and height for every button on the bar; the width is shared out by the number of buttons, between a widest and a narrowest size. A button shows its icon over a short label and, where it has one, a small count badge in its top right corner, so that labels fit the narrower widths.
6. The candidate cell highlight under each model you can pick (`Overlay.CANDIDATE`) stays as it is: nothing asked to remove it.

## Today (d489573)
- Ring (APP-81): 2D `drawTokens` in `Board.kt` ~569 (a stroke of `Geometry.radius(baseMm)` in `P.blue` / `P.crimson` at 0.8 alpha, drawn before the token); 3D `drawHdOverlay` in `HdBoard.kt` ~392-398 (`ring(m, 0.0, ...)` on the Compose overlay over the Filament view; a model walking has none until it stands).
- Markers (APP-82): `ActivateMarks`, `activateMark`, `MARK_DP`, `CONFIRM_DP`, `mark2d` (`Board.kt` ~1142-1167, ~1202, drawn ~610-615, hit-tested ~999-1011); `mark3d` (`HdBoard.kt` ~665, drawn ~415-420, hit-tested ~276-285); built in `GameScreen.kt` ~476-481 and passed to both boards ~564-569; the second-tap activation `GameScreen.kt` ~397. `HudLayoutTest` ~191 tests the marker position.
- Ground marks in 3D: `TableRenderer.setHighlights` (~418-489) builds one vertex-coloured mesh with `highlightMat` at `solidTop + 0.04`, rebuilt only when its key changes, so walls and raised ground in front hide it.
- Action bar (APP-85): `barButtons` and `HudActionBar` (`HudActionBar.kt` ~47-114: buttons `heightIn(min = 40.dp).widthIn(min = 40.dp)`, one line of 13 sp text, a scrolling `Row` in landscape and a `FlowRow` in portrait); placed in `GameScreen.kt` ~773-786 with `end = COUNTER_WIDTH + 12.dp` in landscape, which centres it left of the counter. Room it takes: `HudLayout.INSET_BOTTOM` (70) and `INSET_BOTTOM_PORTRAIT` (122) in `HudCamera.kt` ~58-63, used as `barRoom` (`GameScreen.kt` ~516) by the counter, the end note, the roll strip and the sheet bounds.

## Steps

### APP-127: filled bases, no chevrons
1. A pure function `baseFilled(m: ModelView, view: ViewState, candidates: Set<Int>?): Boolean` (in `HudActionBar.kt` next to `forceCounts`, or a new small `BaseMarks.kt`): reading 1; `candidates` is the PickModel candidates' ids while you pick, else null.
2. **2D** (`Board.kt` `drawTokens`): before the APP-81 ring, when `baseFilled`, `drawCircle(base.copy(alpha = 0.45f), Geometry.radius(baseMm) * c, centre)`; the ring after it as today. The token sits on top, so the fill shows as a band between token and ring.
3. **3D**: the fill goes into the Filament scene, not the overlay (an overlay disc would paint over the figure's feet). `TableRenderer.setBaseDiscs(key, discs: List<BaseDisc>, b)`, `BaseDisc(x, z, radius, r, g, b, alpha)`: one mesh of triangle fans (24 segments each) at `TableMeshes.solidTop(b, pos) + 0.03` (under the cell highlights at +0.04), `highlightMat`, premultiplied colours, `castShadows(false)`, rebuilt only when the key changes (ids, filled flags, positions), destroyed in `destroy()` like the highlights. Called from `HdBoard` where `setHighlights` is called. A walking model gets no disc until it stands (as its ring). The overlay ring stays as it is.
4. Remove the chevron: `activateMark` draws only what APP-129 still needs (nothing once APP-129 is done; if APP-127 runs first, keep only the ▶ branch and draw it for `marks.confirm` alone). `MARK_DP` goes.
5. Tests: a unit test of `baseFilled` (yours and the enemy's, activated, active, paired half, Down but not activated (filled), a mine not among the candidates while picking (ring only)). App compile, app tests (`NoHardcodedUiTextTest` unaffected: no text).

### APP-128: a centred bar of equal buttons
1. A pure `HudLayout.barLayout(screenW: Dp, n: Int, wide: Boolean): BarLayout(buttonW: Dp, rows: Int, counterAbove: Boolean)`. Constants: `BAR_BTN_MAX = 88.dp`, `BAR_BTN_MIN = 56.dp`, `BAR_BTN_H = 48.dp`, gap 5 dp, frame padding 5 dp.
   - Landscape: first try the room the counter leaves on **both** sides (`screenW - 2 * (COUNTER_WIDTH + 12.dp)`), so the centred bar never meets the counter: `buttonW = clamp((room - gaps) / n, MIN, MAX)`. If that is under `MIN`, use the whole width (`screenW - 12.dp`) and set `counterAbove = true`. One row.
   - Portrait: one row if `n` buttons fit at `MIN` in `screenW - 12.dp`, else two rows with `ceil(n / 2)` per row; `buttonW` from the widest row, clamped; `counterAbove = true` as today.
2. `HudActionBar`: every button `Modifier.size(buttonW, BAR_BTN_H)`: icon (17 sp) over a short label (10 sp, one line, ellipsis), count (if any) as a small badge in the top right corner. `BarButton` gets `icon`, `label` and `count` instead of one `text` (the strings stay the same `Tr` keys; ⚡'s 🎲 and inches go into the label, "6\"" or "🎲 6\""). Landscape: a plain `Row` (no scroll); portrait: rows of equal buttons, centred. The whole bar is centred on the screen: `Alignment.BottomCenter` with symmetric padding, no `end = COUNTER_WIDTH + 12.dp`.
3. Placement: `GameScreen.kt` ~773-786 uses `barLayout`; `HudLayout.counterBottom` lifts the counter above the bar when `counterAbove` (landscape as well as portrait). `INSET_BOTTOM` and `INSET_BOTTOM_PORTRAIT` follow the new height (48 dp buttons: about 70 and 122 still hold; recheck and adjust so `barRoom` stays right for the end note, roll strip and sheet bounds).
4. Tests: `HudLayoutTest.actionBarIsCentredAndInOrder` reworked: at 640 × 360, 800 × 360 and 360 × 800, with 2, 4 and 7 buttons: the bar's centre is the screen's centre (within 1 dp); every button has the same width; a bar with more buttons has buttons no wider than one with fewer; widths stay within MIN and MAX; no overlap with the counter, the end note (`hud-note`) or the target card; the order is unchanged. Unit tests of `barLayout` (the counter-above switch, portrait rows). App compile, app tests.

### APP-129: ▶ Activate in the bar (⛓ waits for APP-128)
1. `pickBarButtons(previewed: ModelView?, info: Boolean): List<BarButton>`: empty when nothing is previewed; else ⓘ and ▶ Activate (label: the model's name, cut by the button's ellipsis). New text key `ui.hud.activate` (English "Activate"; Spanish in the APP-64 catalog if it exists by then, else the English fallback as other new keys).
2. `GameScreen`: while `Prompt.PickModel` in the HUD layout, not acting, and `previewId` is a candidate, show the bar (`HudSlide` as the PickAction bar) with those buttons, laid out by `barLayout`. ▶ does what `ActivateMarks.onConfirm` does today (skip a pause, land dice, else `s.chooseModel`); ⓘ sets `sheetId`. `barShown` covers it, so the counter, notes and roll strip keep clear of it.
3. Remove the ▶ marker: `ActivateMarks`, `activateMark`, `CONFIRM_DP`, `mark2d`, `mark3d`, the marker hit-tests in `Board.kt` ~999-1011 and `HdBoard.kt` ~276-285, the `marks` parameters, and the marker test in `HudLayoutTest` (~191). The second tap on the previewed model (`GameScreen.kt` ~397) stays; update its comment.
4. Tests: `pickBarButtons` (nothing previewed: none; previewed: ⓘ and ▶ in that order); `HudLayoutTest`: the pick bar is centred and clears the counter; `NoHardcodedUiTextTest` and `LanguageTest` for `ui.hud.activate`. App compile, app tests.

## Not in this plan
No engine change, so the engine quick suite is the only engine check (05: no slow classes for app-only changes). APP-101 (backlog) gets an amendment in its plan (`docs/plans/2026-12-17-app-97-camera-behaviour.md`) for the marker that goes.

## Phone tests (07)
The code thread rewrites these lines in the same commit as the item that changes them (01: one line per smoke-check change; no new B test, the APP-54 layout test already covers the bar):
- **Smoke check step 4** (APP-127 and APP-129), first two sentences become: "A model that can still activate has its base filled in its side's colour (yours or the enemy's); one that has activated, or cannot, shows only the thin ring. The bottom right shows both factions' badges and how many models each has left ("5 vs 4"). Tap a model: it previews and the action bar shows ⓘ and ▶ Activate; tap ▶ (or the model again): it activates." Rest of the step as it is, with (APP-128) "The action bar at the bottom centre" reading "The action bar, centred on the screen with buttons all the same size, shows ...".
- **APP-54 step 1** (if APP-54 is still in 07 when the item runs; if Christian has passed it and it is gone, nothing): "With many models, pick a unit. Expect: the base of each model that can still activate is filled in its side's colour, the others show only the ring; a tap on one of yours shows ⓘ and ▶ Activate in the action bar, centred on the screen, and a tap on ▶ activates it. The force counter at the bottom right ("5 vs 4") never touches the camera buttons at the top right."
- **APP-54 step 2** (APP-128, same condition): "Activate a model and arm an attack so the target card shows. Expect: the action bar is centred on the screen with buttons of one size; in landscape it ends before the force counter, or the counter sits above it when the bar is wide; in portrait the counter sits above the bar. The target card meets neither."

Commits: `APP: APP-127 filled bases instead of chevrons`, `APP: APP-128 centred action bar of equal buttons`, `APP: APP-129 Activate in the action bar`.

## Amendment (2026-12-18, APP-127)
Christian confirmed reading 1 (2026-12-18, decision in the planning thread): both sides are filled, each model in its own side's colour, while it has not activated this round. The other readings stand as written.

## Execution log (APP-127)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T12:41:41+00:00 | 2026-12-18T12:44:07+00:00 | 2m | c922978 (PR 18) | done |

Started 2026-12-18T12:41:41+00:00 · Resolved 2026-12-18T12:44:07+00:00 · Elapsed 2m · Active 2m

## Execution log (APP-128)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T13:47:41+00:00 | 2026-12-18T13:52:00+00:00 | 4m | 1ae4da0 (PR 24) | done (Opus, tagged Sonnet) |
| 2 (cloud, Claude Code project) | 2026-12-18T13:53:40+00:00 | 2026-12-18T14:09:00+00:00 | 15m | 1a56035 and the test change (PR 24) | fix: CI 50308971485 |

Started 2026-12-18T13:47:41+00:00 · Resolved 2026-12-18T14:09:00+00:00 · Elapsed 21m · Active 19m

## Execution log (APP-129)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T14:23:28+00:00 | 2026-12-18T14:30:00+00:00 | 7m | 1c2590d (PR 28) | done (Opus, tagged Sonnet) |

Started 2026-12-18T14:23:28+00:00 · Resolved 2026-12-18T14:30:00+00:00 · Elapsed 7m · Active 7m

## Outcome (2026-12-18) APP-127
- **Intent:** Christian asked, during the APP-54 phone check, for the gold chevrons over the models that can activate to go, and for the base circle to be painted in the side's colour instead, the ring alone once a model cannot activate (both sides, confirmed in the amendment above).
- **Applied solution:** `baseFilled` and `filledBases` in the new `app/.../BaseMarks.kt` (reading 1: alive, on the table, not activated, not the active model or the paired half; while you pick, your side follows the PickModel candidates), with `BASE_FILL_ALPHA = 0.45`. `GameScreen` computes the set and passes it as `filled` to both boards. 2D (`Board.kt` `drawTokens`): a translucent disc of the base's radius under the APP-81 ring. 3D: `TableRenderer.setBaseDiscs` lays one mesh of 24-segment triangle fans at `solidTop + 0.03` with `highlightMat` (priority 5, under the cell highlights at 6), rebuilt only when the list of discs changes, destroyed in `destroy()`; the APP-81 overlay ring stays. The chevrons and `MARK_DP` are gone; `activateMark` now draws only the ▶ marker of the previewed model, which APP-129 removes. Commit c922978, PR 18. Tests: `BaseMarksTest` (both sides, activated, active, paired half, Down not activated, Out of Action and off the table, a model of yours not among the candidates), `HudLayoutTest.activationMarkerSitsAboveTheToken` updated for the chevron that went. The app compile and app tests ran in CI (no Android SDK in the cloud thread).
- **Differs from the plan:** step 3's "a walking model gets no disc until it stands" is not coded: the model walking is the active one, which is never filled, so the case does not arise in practice (a model pushed by another's action would show its disc at the end of its path while it slides). The disc's key is the list of discs itself (ids, positions, colours), not a separate key.
- **Left out:** nothing.
- **Phone test:** smoke check step 4 and APP-54 step 1 in 07 rewritten for the filled bases (the ▶ marker wording stays until APP-129).

## Outcome (2026-12-18) APP-128
- **Intent:** Christian saw the action bar off-centre (APP-85 centred it in the room left of the force counter) and asked for it centred on the screen, with every button the same size, narrower as more buttons show.
- **Applied solution:** `HudLayout.barLayout(screenW, n, wide)` and `BarLayout(buttonW, rows, perRow, counterAbove)` in `HudCamera.kt`, with `BAR_BTN_MAX` 88 dp, `BAR_BTN_MIN` 56 dp, `BAR_BTN_H` 48 dp, gap and padding 5 dp. `HudActionBar` draws every button at `buttonW × 48 dp`: the icon (17 sp) over a one-line label (10 sp, ellipsis), a count as a small badge in the top right; rows of `perRow` buttons, no scroll and no FlowRow (the `wrap` parameter became `layout`). `BarButton` has `icon`, `label` and `count` instead of `text`; `iconAndLabel` splits "✔ End" from the catalog; `barButtonsFor` lets `GameScreen` count the buttons before drawing. `GameScreen` centres the bar with symmetric padding, and `counterBottom` lifts the counter above the bar whenever it is passed a bar (portrait always; landscape when `counterAbove`); the landscape model sheet also clears the lifted counter. `INSET_BOTTOM` (70) and `INSET_BOTTOM_PORTRAIT` (122) still hold (one row 58 + 6 dp, two rows 111 + 6 dp). Commit 1ae4da0, PR 24. Tests: `HudLayoutTest` (bar centred within 1 dp and every button one size at 640 × 360, 800 × 360 and 360 × 800; `barLayoutSharesTheWidthOut`; `barButtonTextSplitsIntoIconAndLabel`; `counterBottom` in landscape). App compile and app tests in CI (no Android SDK in the cloud thread).
- **Differs from the plan:** step 1 said that when the room between the counters is too narrow, the buttons share the whole width; that would make 7 buttons wider (84 dp at 640 dp) than 4 (73 dp), against "narrower as more buttons show". So past that point the buttons stay at `BAR_BTN_MIN` and the counter goes above the bar; in portrait the two rows are also at `BAR_BTN_MIN`. Widths now only shrink as buttons are added. The compose test checks the real game's bar at three screen sizes rather than 2, 4 and 7 buttons each (the counts are covered by the `barLayout` unit test).
- **Also fixed:** with the counter above the bar, the roll strip's bottom spots now end above the counter (`GameScreen`, `rollAnchor` `bottomY`), commit 1a56035. The new portrait test showed the strip over the camera row in portrait when the acting models cover its bottom spots; that placement predates APP-128, so it is finding APP-145 and the portrait test checks the strip only against the bar and the counter.
- **Left out:** nothing.
- **Phone test:** smoke check step 4 ("centred on the screen with buttons all the same size") and APP-54 step 2 in 07 rewritten.

## Outcome (2026-12-18) APP-129
- **Intent:** Christian asked for the play button over the previewed unit to move into the action bar.
- **Applied solution:** `pickBarButtons(previewed, info)` in `HudActionBar.kt`: nothing until a model is previewed, then ⓘ (its sheet) and ▶ Activate, in that order. The bar's drawing moved into `HudBar(list, layout, modifier, onPress)`, which `HudActionBar` and the pick bar share, so both are centred and laid out by `HudLayout.barLayout` (two buttons: the widest size, ending before the force counter in landscape, the counter above it in portrait). `GameScreen` shows it in the same `HudSlide` while `Prompt.PickModel` is up in the HUD, a candidate is previewed, and nothing plays (the bar's `quiet`), with the drawer and the menu closed; `barShown` covers it, so the counter, notes and roll strip keep clear. ▶ runs `activatePreviewed()` (what the marker's `onConfirm` did: skip a pause, land dice, else `chooseModel`). The second tap on the previewed model stays. The ▶ marker is gone: `ActivateMarks`, `activateMark`, `CONFIRM_DP`, `mark2d`, `mark3d`, both hit-tests and the `marks` parameters. New text key `ui.hud.activate` ("▶ Activate", Spanish "▶ Activar"), split by `iconAndLabel` like "✔ End". Commit 1c2590d, PR 28. Tests: `HudLayoutTest.pickBarShowsInfoAndActivate` (none, then ⓘ and ▶ in order; without ⓘ), `pickBarIsCentredAndClearsTheCounter` (layout at 640 × 360, 800 × 360 and 360 × 800; the bar drawn centred with two equal buttons, ▶ and ⓘ pressing the right ones); `activationMarkerSitsAboveTheToken` removed; the no-overlap test now also checks that no bar shows before a model is previewed. App compile, app tests and the engine quick suite ran in CI (the cloud container could not download the Gradle plugins: dl.google.com blocked, Maven Central answering 429).
- **Differs from the plan:** the plan put the model's name on ▶; it went on ⓘ instead (the sheet it opens) and ▶ reads "Activate", so the bar says both what you are looking at and what the button does at the 88 dp width. The compose test draws `HudBar` itself rather than the whole game screen with a previewed model, since a preview needs a tap on the map at the model's place.
- **Left out:** nothing.
- **Phone test:** smoke check step 4 and APP-54 step 1 in 07 rewritten for ▶ Activate in the bar.
