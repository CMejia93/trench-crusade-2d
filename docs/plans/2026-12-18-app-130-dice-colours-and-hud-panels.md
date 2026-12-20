# APP-130 to APP-142: shorter dice, side colours, the roll strip at the top, a scoreboard, avatars, a pull-down roll history targets picked on the board, no game panel, a pause screen actions framed close and a model sheet whose actions show their rolls (plan)

Written against commit 7bded96 (2026-12-18, the planner in the Claude Code project, planning conversation). No code changed. Open docs PRs at the time: PR 14 (SCENARIOS-4, APP-126) and PR 15 (APP-127 to APP-129); this plan builds on both (see "Coordination").

**Asked (Christian, 2026-12-18):**
> - rolling animation dice is too long, should scalate with rolling dice number, also add an indicator to the player that they can tap to cancel the animation and show the roll result instead
> - testing roll menu is not at the most top center of the screen and it always get's painted with the result of the roll before displaying the result, also paint the rolling menu and dices with the color of the player, but injury rolls are always red dice. (change color of enemy player)
> - let player chose their own color for it's side
> - in cover from x of y enemies message panel is not centered
> - Score panel should be at bottom left corner should also differentiate between players
> - let player chose an avatar for their profile (so it gets displayed in the X vs Y units)
> - stack and combine the info for the warband sizes and the score (both go ti tge right corner)
> - put the turn X on the panel at the bottm left corner
> - make the rolling history panel slideable and show a Handle that allows the player to see all rolls made so far (with the proper links to their explanation (whould be at the top center of the screen and also not visible when other panels appear)

**Asked later the same day (Christian, 2026-12-18, phone test in portrait, two screenshots: the action bar's "Attack 24" opens the game panel's list "Shoot A Corpse Guard with Bow of Lethe ..." over the top half of the map):**
> When in portrait mode, force counter stays above action bar but targeting is complicated as it blocks the screen also it should not show this options only the possible targets in game (in the board) remove this targeting menu

**Items, lanes, models, sizes** (Active-time estimates, compared with APP-81's 35 m and APP-91's 28 m, both small HUD items run by Opus):

| ID | Lane, model | Size | What |
|---|---|---|---|
| APP-137 | [CODE] [Sonnet] | 45-75 min | Attacks and Charge in the action bar no longer open the game panel's list of targets: the possible targets are marked on the board, a tap on one shows the target card (with its weapons when there are several), the card's ☰ goes |
| APP-138 | [CODE] [Sonnet] | 20-30 min | The camera bar (⟲ ⤢ 2D/3D) always in the top right corner, in portrait too (today under the Menu row in portrait) |
| APP-140 | [CODE] [Sonnet] | 1-1.5 h | ☰ opens a pause screen over the whole match, semi-transparent: Resume, Options, Rules, Log, Restart, End; the AI waits while it is open. Replaces the APP-91 left menu |
| APP-139 | [CODE] [Opus] | 1.5-2.5 h | No game panel in the HUD: spells (Act) open a spell sheet at the bottom, Black Heart and Blessing set-aside move to the action bar, every "open the panel" route goes; every prompt keeps a way to answer it |
| APP-133 | [CODE] [Sonnet] | 30-50 min | The top-centre message column (the "🛡 In cover from 2 of 3 enemies" pill, the odds bars, the tests bar) centred on the screen and clear of the ☰ row and the camera bar; the odds bars shorter and taller (two lines, at most 340 dp wide) |
| APP-130 | [CODE] [Sonnet] | 45-75 min | Dice roll for a time that grows with the number of dice (about 0.4 to 0.9 s a step instead of 1 to 3 s); a "Tap to show the result" hint; one tap lands every die of the roll |
| APP-132 | [CODE] [Sonnet] | 1-1.5 h | Side colours from one place, chosen by the player in Options (a palette with no red); the enemy's default no longer crimson; every side use in 2D, 3D, the HUD and the panels follows it |
| APP-131 | [CODE] [Sonnet] | 40-60 min | The roll strip always at the top centre; its frame and dice in the rolling side's colour from the first frame (never the result's colour before the dice land); Injury dice always red |
| APP-141 | [CODE] [Opus] | 1-1.5 h | During an action the camera frames the acting model and its target so they fill most of the free screen (no zooming out): fit their projected points, not a table-aligned box, inside the HUD actually shown |
| APP-134 | [CODE] [Sonnet] | 1-1.5 h | A scoreboard at the bottom right, one row per side (side colour, faction badge, models left, VP, whose Activation it is), replacing the force counter and the VP in the top chip; a Turn panel at the bottom left |
| APP-136 | [CODE] [Sonnet] | 1-1.5 h | The roll history as a panel pulled down from a handle at the top centre (every roll, newest first, each opening its calculation); the handle hides while another panel is open; the 🎲 chip goes |
| APP-142 | [CODE] [Sonnet] | 1-1.5 h | The model sheet: no "MODEL" title row, ✕ inside the stats panel; Actions and Rolls merged into one list where each action is followed by the dice it rolled, each opening its details; history entries carry their roll ids (engine) |
| APP-135 | [CODE] [Sonnet] | 45-75 min | An avatar for your side, picked in Options from the app's figures, shown on your scoreboard row; the AI's row shows its leader's figure |

All but APP-139 and APP-141 are app work with clear steps, so [Sonnet]; APP-141 is [Opus] (3D camera); APP-139 is [Opus] because removing the panel can leave a game choice with no way to answer it (a soft lock), so every prompt's route has to be checked. None reads the books. APP-130 and APP-131 change a little engine code (`FxTiming`, `DiceStep`), so those two run the slow classes before their commit (05); the others are app-only. One commit per ID.

**Readings taken by the planner (tell Christian; he may overrule any before the item runs):**
1. **Where the score goes** (his list says both "Score panel ... bottom left" and "warband sizes and the score ... both go to the right corner"): one **scoreboard at the bottom right**, a row per side stacking the warband size (models left) and the score (VP), and the **Turn panel at the bottom left**. Asked on a decision card; **Christian chose this layout (2026-12-18)**.
2. **"Scale with the number of dice"**: each step (the hit roll, then the Injury roll) rolls for 300 ms plus 80 ms a die, at most 900 ms (1 die 0.38 s, 2 dice 0.46 s, 4 dice 0.62 s, 8 or more 0.9 s); the pause on a result before the next step goes from 1 s to 0.6 s; a Success Roll (a Dash, a RISKY ACTION) no longer rolls a second longer. A typical shot (2 hit dice, 2 injury dice) goes from about 4 s of dice to about 2.1 s. The Options pace still multiplies all of it, and Options > dice animation off still skips it.
3. **"Tap to cancel the animation and show the result"**: one tap anywhere on the strip (or on the map, as today) lands **every remaining die of the sequence** at once, so the final result shows; a second tap ends the result's pause. Today the first tap lands only the step rolling now (APP-93). The hint reads "Tap to show the result" in small text at the bottom of the strip while dice roll, and goes when they land.
4. **"The colour of the player"** is the side that rolls: the actor's side; a roll with no actor (a Morale test of a warband, a Blood Marker roll on a target) the target's side. The frame and the non-Injury dice take that colour from the first frame; the result's colour shows only on the outcome pill and verdicts once the dice land (today the frame is the result's colour at once, which gives the result away). **Injury and Bloodbath dice are always red**, whoever rolls.
5. **The enemy's colour changes** because red now means Injury dice (and danger): the side palette has no red. Defaults: **yours blue** (as today), **the enemy's orange**. The player picks **their own side's colour** in Options; the enemy takes orange, or blue when you pick orange, so the two never match. The palette: blue, orange, teal, purple, green, pink, bone white (seven, all clear of the Injury red and of each other on the dark table; the code thread checks contrast and may swap one shade). Danger uses of `P.crimson` (a failed test, Out of Action, a refused move) stay crimson.
6. **The scoreboard tells the sides apart** by a colour stripe and border in each side's colour, its avatar (APP-135) and faction badge, a "You" / "AI" label, and a ▶ on the row of the side whose Activation it is. VP show only in a scenario that scores them (`view.usesVp`).
7. **The roll strip owns the top centre**: always at the top centre (as close to the top edge as the ☰ row and camera bar allow in portrait); the odds bars and notes of the top-centre column sit under it while it shows. The APP-49 search for a free spot (bottom centre, top centre, bottom left, top left) goes, and with it "the strip moves to the top or bottom" (APP-54 step 5).
8. **The roll history handle** sits at the top centre, under the strip's spot; drag it down (or tap it) and the history slides down from the top (about 70% of the height, at most 520 dp wide, centred); drag it up, tap the handle or ✕ to close. The handle and the history hide while any other panel is open (the game menu, the game panel drawer, a model sheet, the prompt sheet, the target card, a calculation dialog). Each roll line opens its roll card (dice, modifiers, outcome bars) and its "Why?" opens the full calculation, as the 🎲 history does today. The 🎲 turn chip goes from the top row (the turn moved to the bottom left in APP-134); a model sheet's "All rolls" opens the same panel, filtered on that model.
9. **The avatar** is picked from the app's own figures (the unit sprites in `assets/sprites`, every faction), shown head and shoulders in a circle: no photos, no permissions, nothing to upload. Until you pick one, your row shows your warband's LEADER figure; the AI's row always shows its LEADER figure (its faction badge when it has none). The choice is kept on the phone (`Settings`), like the language.
10. **Pass-and-play and network play later** (APP-105 to APP-109): colours and avatars are per phone: each player sees their own side in their own colour and avatar, the other side in the enemy colour and its leader figure. Nothing goes on the wire for now; APP-105's plan may add it.

11. **APP-137, "remove this targeting menu"**: the list goes for **Attacks and Charge** (both are a choice of target); a spell or ACTION (Act) still opens its steps in the panel (APP-28 H4), since its steps are not only a target. Tapping Attacks or Charge marks every possible target on the board (the A, B ... target rings the map already draws, for the attacks or charges of that button only) and shows "Tap a target" at the top centre; a tap on a marked model shows the target card. When one target can be hit several ways (two weapons, Shoot and Fight), the card shows them as chips to switch between, the first preselected. The card's ☰ (open the panel) goes; until APP-139 the panel stays reachable from the game menu (Black Heart and Blessing set-aside live there), and APP-139 then removes it. A tap on an enemy with no button tapped first keeps working as today (it arms the first attack at it, or opens its sheet when there is none).

**Asked later the same day (Christian, 2026-12-18, answering the APP-80 questions and adding a plan):**
> - both slide in from the left, yes
> - camera buttons stay at the top right in landscape and sit under the Menu row in portrait (but should always be a utmost top right corner at all times)
> - still turn and zoom the view with the panel open yes
>
> new plan remove game panel panel for now, and the match menu should open a pause screen that covers the screen (make it semi transparent)

12. **APP-138, camera corner:** the camera bar sits in the top right corner (6 dp in) in both orientations; in portrait the Menu row (☰ ↶ 🎲 ...) ends before it. If a very narrow screen cannot fit both in one row, the Menu row's chips shrink to icons first; the camera bar never moves down.
13. **APP-139, "remove game panel for now":** the HUD has no game panel (the left drawer with the action list, the Units tab, Dice and Help). "For now" means the panel's code (`Sidebar`, `ActionBody`) stays: the Classic layout still uses it until APP-28 H7, and the prompt sheet draws its prompts with it. What the panel alone offered moves: (a) **spells and ACTIONs (Act)** open a spell sheet at the bottom of the screen, the prompt sheet's frame, with today's cast flow (spell, target, cost) inside; targets that can be tapped on the map stay tappable as today; (b) **Black Heart** and **Blessing set-aside** (both "for the next Success Roll of the active model") become action bar buttons, shown only when the model can use them: ♥ toggles Black Heart (lit when armed), ✦ +n steps the Blessing Markers set aside (0 to the most allowed, a tap adds one and wraps to 0); they are choices made during the Activation, so the bar is where they belong rather than the pause screen; (c) **Units** is the model sheets (a tap on a model) and **Dice** the roll history (APP-136); (d) **Help** and the log go to the pause screen (APP-140). The coordinator suggested the pause screen for (b); the planner chose the bar because the pause screen stops the game and these are part of a move.
14. **APP-140, pause screen:** ☰ opens a full-screen layer over the match (the map visible through a dark scrim at about 70% opacity, `P.bg`), not a left panel; it slides in from the left like the old menu ("both slide in from the left, yes"). While it is open the match is paused: the AI's next action and the end-of-Activation pause wait, and an animation already playing finishes under it. Its buttons, large and centred: Resume, Options, Rules (the guide the panel's ? opened), Log (the log, full height, in the same layer), Restart and End match (one confirm dialog, as today). Until APP-139, it also has "Game panel". The map cannot be turned or zoomed while it is open (it is a pause); "still turn and zoom the view with the panel open" was about the game panel, which APP-139 removes.

**Asked later the same day (Christian, 2026-12-18, phone test):**
> both times roll strip displayed at bottom, this will move to the top later and should stay there, but the camera zooms out and the action is not focused. performing units should occupy most of the screen when possible.

15. **APP-141, "performing units should occupy most of the screen":** while an action plays, the models taking part (the actor, its target or landing point, a move's start and end) fill at least about two thirds of the free part of the screen across its longer direction, as far as `MAX_ZOOM` allows; models in base contact are shown at `MAX_ZOOM`. "Free" is the screen minus what the HUD shows during the action (the top row and the roll strip at the top; the bar, the card and the prompt sheet are hidden while acting, APP-88), not the fixed bands for the HUD at rest. The roll strip at the top is APP-131.

**Asked later the same day (Christian, 2026-12-18, answering the APP-83 question "Does the sheet slide in from the right?"):**
> Does the sheet slide in from the right yes, but remove the model panel title and move the X inside the model stats panel combine the actions log with the rolls so for example a dash log will next show the dice roll made and a link to it's details

16. **APP-142, "combine the actions log with the rolls":** in the model sheet, the separate Actions and Rolls sections become one list, by Activation as today (APP-59), where each action line ("dashes 7"") is followed by the roll or rolls it made (a compact line: dice, total, outcome), and a tap on a roll opens its card in place (dice, modifiers, outcome bars, "Why?" for the full calculation), as the roll history does. Rolls that belong to no action (a Morale test, a Blood Marker roll on the model) show under their Activation on their own. "All rolls" (the history filtered on the model, APP-136) stays as the link at the end. The game-wide log with roll links is APP-92 (backlog), which reuses this item's roll ids.

## Today (7bded96)
- **Dice timing:** `FxTiming` (`engine/.../play/FxTiming.kt`): `DICE_MS = 2000` shared by an attack's steps, `RESULT_HOLD_MS = 1000`, `SUCCESS_DICE_MS = 3000`, `LOOSE_ROLL_MS = 800`; `sequence(rolls: List<RollSpan>, pace)`, `RollSpan(rollId, steps, ms)`; `tapTo(beats, elapsed)` (next landing or end). Callers: `InteractiveSession.kt` ~877 and ~935 (the animation's `beats` and `waitMs`), `DiceUi.kt` `DiceClocks.of` ~248-258 (a loose roll's clock). Taps: `GameScreen.kt` `tapDice` ~104-111, `diceClocks.onTap` ~112-122, `landDice` ~123-129; the strip's click in `HudRolls` ~912-915. Tests: `FxTimingTest` (engine), `DiceClockTest` (app).
- **Roll strip:** `RollStrip` / `RollStripBody` (`DiceUi.kt` ~149-213): the frame `border(1.dp, toneColor(e.tone))` from the first frame (the leak), dice `DieIcon(face, 14.dp)` in `CalcColors.die`; `DieIcon(face, size, fill, ring, struck, faded)` ~62. Placed by `HudRolls` (`GameScreen.kt` ~871-925) through `HudPlacement.rollAnchor` (`engine/.../play/HudPlacement.kt`, four `RollSpot`s, `focus` and `reserved`), moved by messages (APP-74, `MOVES_STRIP`). `DiceStep` (`engine/.../sim/RollEvent.kt` ~6) has no kind; its two builders are `GameState.kt` ~850 (hit or test) and ~859 (INJURY / BLOODBATH). Tests: `RollStripTest`, `HudPlacementTest` (engine, if present: `tools/grep.sh -l rollAnchor -- engine/src/test`).
- **Side colours:** `P.blue` "friendly" and `P.crimson` "enemy / danger" (`Theme.kt` ~42-43), used about 100 times (`tools/grep.sh -c "P\.crimson\|P\.blue" -- app/src/main`: Sidebar 24, Board 16, Builder 16, FxDraw 16, GameScreen 4, HdBoard 4, HudActionBar 4, InfoUi 3, others 1-2). `TokenBadge(glyph, mine)` (`Theme.kt` ~115), `factionColor(faction, mine)` and `FactionBadge` (`HudActionBar.kt` ~150-166), the APP-81 ring (`Board.kt` ~569, `HdBoard.kt` ~392-398), and after APP-127 the filled base (2D `drawTokens`, 3D `TableRenderer.setBaseDiscs`).
- **Cover message:** `coverNote` (`GameScreen.kt` ~315) as a `Pill` in the top-centre column `hud-calc` (~616-643), which is `Alignment.TopCenter` with `padding(start = calcStart, end = HudLayout.CAMERA_WIDTH)`: centred between its paddings, so off the screen's centre by half the camera bar's width in landscape.
- **Top row:** `hud-top` (`GameScreen.kt` ~731-744): ☰, ↶, the 🎲 chip "🎲 T2/5 · VP 3–1" (opens the roll history, APP-52), "Your choice".
- **Force counter:** `HudForceCounter` (`HudActionBar.kt` ~115-128, `COUNTER_WIDTH`), placed at the bottom right by `HudLayout.counterBottom` (`HudCamera.kt` ~76), `hud-count`. Nothing sits at the bottom left in the HUD except the point-ACTION aim buttons (`GameScreen.kt` ~651, `Alignment.BottomStart`) and the debug timings text.
- **Roll history:** `RollHistorySheet` (`HudRollHistory.kt` ~63-103): filters, by Turn, newest first, a line opens its `RollCard`; opened by the 🎲 chip and a model sheet's `onAllRolls`; shown at `GameScreen.kt` ~860 as the right half (landscape) or the whole screen (portrait).
- **Settings:** `Settings` (`Settings.kt`), prefs with a setter per value; Options groups in `Options.kt`. Sprites: `app/src/main/assets/sprites/<faction>/<model>.png` + `.json` (9 factions), read by `SheetSprites.kt`.

## Steps

### APP-133: the top-centre messages centred on the screen, clear of the top row; shorter, taller odds bars
**Added 2026-12-18 (Christian, landscape screenshot: the odds bar "Bow of Lethe (Fell Arrows: +2 INJURY DICE) 16" HIT 81% WND 79% DWN 43% OUT 17%" is one long line that runs under the 🎲 turn chip):** "Odds bar displayed under menus also needs to be less long and a bit more tall." Step 0 below and the overlap check in step 3 were added before the item's first session.

0. **Bar shape:** `OddsBar`, `ChargeBar`, `TestsBar` and `AreaBar` (`Sidebar.kt` ~88-179) become two lines, at most 340 dp wide (`HudLayout.CALC_MAX`): line 1 the ƒ mark, the target's badge, the weapon and range (one line, ellipsis); line 2 the chances, each a small label over a larger value (labels 9 sp, values 14 sp, spread evenly across the width), so the bar is about 44 dp tall instead of 22. The column's width is capped at `CALC_MAX` too, so the cover pill and the tests bar line up under it.
1. In `GameScreen`, give the `hud-calc` column the same inset on both sides: `side = max(width of hud-top's right edge, HudLayout.CAMERA_WIDTH) + 6.dp`, from `hudRects` (fall back to `CAMERA_WIDTH` before the first layout). Its centre is then the screen's centre in both orientations; in a narrow portrait screen where that leaves under 200 dp, keep today's portrait rule (start right of the rail, `calcStart`) and move the column below the top row instead (top = `hud-top`'s bottom + 4 dp) with no side inset, centred.
2. Every piece in the column (the cover note, the odds and charge bars, the tests bar, the dash limit line) is centred by the column (`CenterHorizontally`, already).
3. Tests: `HudLayoutTest`: with an attack armed (odds bar, a long weapon name such as "Bow of Lethe (Fell Arrows: +2 INJURY DICE)") and, separately, a move planned so the cover note shows, at 640 × 360, 800 × 360 and 360 × 800, the `hud-calc` centre is the screen's centre within 1 dp and it overlaps neither `hud-top` nor `hud-camera` (with the 🎲 turn chip still in `hud-top`), and the odds bar is at most `CALC_MAX` wide. App compile, app tests.
4. 07: smoke check step 7 adds: "The odds bar at the top centre is two short lines (weapon, then the chances) and never runs under the ☰ row or the camera buttons."

### APP-130: dice that roll for as long as they have dice, and a tap that shows the result
1. **Engine, `FxTiming`:** `RollSpan(rollId, dice: List<Int>)`, the number of dice of each step (from `RollEvent.steps[i].dice.size`); `stepMs(dice) = min(STEP_BASE_MS + STEP_DIE_MS * dice, STEP_MAX_MS)` with `STEP_BASE_MS = 300`, `STEP_DIE_MS = 80`, `STEP_MAX_MS = 900`; `RESULT_HOLD_MS = 600`. `sequence` times each step by its own `stepMs * pace` (kept: a hold after a step only when the sequence has two or more steps; a single step's action starts as it lands, APP-73). `DICE_MS`, `SUCCESS_DICE_MS` and `LOOSE_ROLL_MS` go; their KDoc readers (`InteractiveSession.kt` ~877, ~935, `DiceUi.kt` ~240-255) pass the dice instead. A roll that rides along with an action (APP-93's "as short as a loose one") uses the same formula.
2. **One tap shows the result:** `FxTiming.skipTo(beats, elapsed): Int?`: while any die of the sequence is still to land, the landing time of the **last** step of the **last** roll; during the last result's hold, the sequence's end; null when over. `tapDice`, the loose-roll branch of `diceClocks.onTap` and `landDice` use `skipTo` instead of `tapTo` (`tapTo` stays if a test or another caller needs it; else remove it). The strip shows every step landed at once (each `settled(i)` is true at that time), including the Injury line that APP-93 shows only after the hit's result.
3. **The hint:** in `RollStripBody`, while `clock != null && clock.rolling(now)`, a last line "Tap to show the result" (`ui.dice.tapToSkip`, English and Spanish; 9 sp, `P.muted`, centred); `rollStripHeight` counts it while rolling (or reserve its line always, whichever keeps the strip from jumping: reserve it, and leave it blank once landed).
4. Tests: `FxTimingTest`: `stepMs` for 1, 2, 4, 8 and 12 dice; a two-step attack's beats (2 and 2 dice) end at 460 + 600 + 460 + 600 at pace 1 and scale with pace; a single-step Success Roll has no hold; `skipTo` from inside the first step lands the last step; from the last hold, the end. `DiceClockTest`: the hint line shows while rolling and not after. `NoHardcodedUiTextTest`, `LanguageTest` for the new key. Engine quick suite plus the slow classes (engine code changed; `SimTest`, `FullGameStressTest` and `HumanMoveStressTest` read the animation lengths). App compile, app tests.
5. 07: smoke check step 6, "the Dash dice roll for about 3 seconds" becomes "the Dash dice roll for under a second, with "Tap to show the result" under them"; step 7, "holds the result for about 1 s" becomes "holds the result for a little over half a second"; add to step 7: "Tap the strip while the hit dice roll: the hit and injury dice land at once and the result shows."

### APP-132: side colours the player picks (⛓ waits for APP-127: it recolours the filled bases APP-127 adds)
1. **One source:** `SideColors` in `Theme.kt`: `PALETTE: List<SideColor(id: String, nameKey: String, color: Color)>` with reading 5's seven colours (blue `0xFF3E7CB1`, orange about `0xFFE08A2E`, teal about `0xFF2A9D8F`, purple about `0xFF8A63C9`, green about `0xFF6A994E`, pink about `0xFFD0619A`, bone about `0xFFD9D2C3`); `mine: Color` (from `Settings.sideColor`, default "blue"), `theirs: Color` (orange, or blue when mine is orange), `side(mine: Boolean): Color`. Backed by Compose state so a change redraws. `P.blue` and `P.crimson` stay for their other uses; add `P.injury` (the red of Injury dice, `0xFFC0392B` or `CalcColors.down`, whichever reads better on `P.slate`).
2. **Convert every side use:** go through each `P.blue` / `P.crimson` hit (`tools/grep.sh -n "P\.crimson\|P\.blue" -- app/src/main`) and sort it: a side (mine / theirs, friendly / enemy: rings, filled bases, token badges, faction badge borders, `factionColor`'s fallback, roster and sheet headers, arrows and markers that say whose model, FxDraw's side tints, the Builder's side marks if any) becomes `SideColors.side(mine)` or `.mine` / `.theirs`; danger (a failed or refused thing, Out of Action, a hazard) stays `P.crimson`; plain accents stay. List the sorting in the commit message body (file: count side / count danger). The 3D side colours (APP-127's `BaseDisc` colours and any Filament tint) take `SideColors` values, and their mesh keys include the colour so a change rebuilds them.
3. **Options:** in the game group, "Your colour" (`ui.options.sideColor`, note `ui.options.sideColor.note`: "The enemy takes orange, or blue if you pick orange. Red is kept for Injury dice."): a row of seven 40 dp swatches (48 dp touch targets), the chosen one ringed, and beside them the enemy's swatch with "Opponent". `Settings.sideColor` with `setSideColor`, saved in prefs, reset by `resetAll`. Colour names in both catalogs (`ui.color.blue` ...) for TalkBack.
4. Tests: `SideColorsTest`: `theirs != mine` for every choice; every palette colour is at least a set distance (RGB, or a simple ΔE) from `P.injury` and from each other; the default is blue vs orange. `OptionsTest`: the row shows and saves. `NoHardcodedUiTextTest`, `LanguageTest`. App compile, app tests.
5. 07: smoke check step 4, "a thin ring in your colour or the enemy's" stays; add one line to the Options step (or step 1 if Options has none): "Options > Your colour: pick teal; in a match your rings, bases and badges are teal and the enemy's orange."

### APP-131: the roll strip at the top centre, in the roller's colour, Injury dice red (⛓ waits for APP-132: `SideColors`)
1. **Engine:** `DiceStep` gets `val injury: Boolean = false`, set true by the INJURY / BLOODBATH builder (`GameState.kt` ~859). No other engine change.
2. **Colours** (`DiceUi.kt`): `rollSide(e, view): Boolean?`: the actor's `mine`, else the target's, else null. The strip's frame: `SideColors.side(it)` (or `P.hair` when null) from the first frame, never `toneColor(e.tone)`; the outcome pill and the step verdicts keep their tone colours, shown only once landed (as today). Dice: a non-Injury step's dice filled in the side colour with bone pips, an Injury step's in `P.injury` with bone pips, tumbling or landed; dropped dice faded as today. `DieIcon` takes a `pip` colour (default `CalcColors.pip`). The pinned `RollCard`, the history's lines and cards use the same colours.
3. **Placement:** `HudRolls` puts the strip at the top centre, always: top = 4 dp when the room between `hud-top`'s right edge and `hud-camera`'s left edge is at least the strip's width, else under the top row (`hud-top`'s bottom + 4 dp); horizontally centred on the screen. The pinned card takes the same spot, wider. The `hud-calc` column (APP-133) starts under the strip while the strip shows (its top padding = the strip's bottom + 4 dp). Remove the spot search: `HudPlacement.rollAnchor`, `RollSpot`, `RollAnchor` (and their engine test) if nothing else uses them, the `place`, `messages`, `moved` parameters, the APP-74 move, and `MOVES_STRIP`'s use for the strip (keep `hudRect` for the other pieces). The camera framing keeps `INSET_TOP` (110 dp) clear, which already covers the strip's band; check it still does in portrait (strip under the top row) and raise the portrait inset if not.
4. Tests: `RollStripTest`: a roll whose outcome tone is BAD shows a frame in the actor's side colour before its dice land (not the BAD colour); an enemy actor's roll uses `SideColors.theirs`; an Injury step's dice use `P.injury` and a hit step's the side colour. `HudLayoutTest`: the strip's centre is the screen's centre at 640 × 360, 800 × 360 and 360 × 800, it overlaps neither `hud-top` nor `hud-camera`, and `hud-calc` sits under it. Engine quick suite plus the slow classes (engine code changed). App compile, app tests.
5. 07: smoke check step 7 adds: "The roll strip shows at the top centre; its frame and dice are in the shooter's colour until they land, the injury dice red." APP-54 step 5 (if still in 07) becomes: "Shoot when both models are in the upper part of the screen, then in the lower part. Expect: the roll strip stays at the top centre in both, and the camera keeps both models clear of it."

### APP-141: actions framed close (after APP-131: the strip's band at the top is part of the insets)
**Today:** `CameraDirector.forFx` (`engine/.../play/CameraDirector.kt` ~43-58) frames a box aligned with the table (`halfW`, `halfH` from the two cells plus `MARGIN = 2.5"` each side); `TableCamera.framing` (`TableCamera.kt` ~168-182) fits that box's eight corners (ground and `FRAME_HEIGHT`) inside the free rectangle with a 6% margin. Three things zoom it out: (a) on a view turned 45° (APP-20 steps) a table-aligned box round two models on a diagonal projects much wider than the models; (b) the margins add 5" plus 12% of the screen; (c) the insets are fixed bands (`GameScreen.kt` ~517: `INSET_TOP` 110 dp and `INSET_BOTTOM` 70 dp, about half the height of a 360 dp landscape screen) even while the bar and card are hidden.
1. **Points, not a box:** `Shot` gets `points: List<Pair<Double, Double>>` (table inches) with today's box kept as the fallback; `forFx`, `forAim` and `forPreview` fill it with the models' centres (a Strike's actor and target or landing point; a Travel's start, end and the path's turning points; a Special's actor and target). `TableCamera.framing` fits, for each point, the base's rim (four points at the base radius) at ground level and at the model's height (`FRAME_HEIGHT`, or RULES-14's `heightMm` once it exists), so the fit follows the view's turn.
2. **Margins:** the framing margin goes from 6% to 4% of the free rectangle and `MARGIN` (the inches round the box) no longer applies to the point fit (the base rim is the margin). A single model keeps `SINGLE`.
3. **Insets of the moment:** `GameScreen` passes insets built from the HUD pieces shown when the action starts (`hudRects`: `hud-top`, the roll strip's spot from APP-131, and `hud-actionbar` / `hud-card` / `hud-prompt` only if shown), so an action uses nearly the whole height. The fixed bands stay for previews and aims, when the bar shows.
4. **2D map:** the 2D view turns a `Shot` into its own zoom; make it fit the same points (its zoom so the points' bounding box, in its unturned grid, takes the same share), keeping `SINGLE_ZOOM_2D` for one model.
5. **Tests** (`CameraDirectorTest`, engine): two models 12" apart on a diagonal, view turned 45°: their projected points span at least 65% of the free width or height on a 800 × 360 screen with action-time insets; the same pair at turn 0; two models in base contact are framed at `MAX_ZOOM`; a Travel of 6" keeps its start and end on screen; a framing with the fixed bands is unchanged for `forPreview`. Engine quick suite plus the slow classes (engine code changed). App compile, app tests.
6. **Later camera items** (APP-98 zoom on the next model, APP-99 follow a long shot, APP-101 centre on a tapped model): ordered after this one and built on the same `framing`; no lock, they only call it.
7. 07: APP-54 step 6 (if still in 07) becomes: "Watch the camera follow a shot in 3D and in 2D, once with the shooter and target on a diagonal. Expect: the two models fill most of the screen between the top row and the bottom edge, never under the camera buttons or the roll strip." Smoke check step 7 adds: "the camera closes in on the shooter and the target while the dice roll."

### APP-134: a scoreboard at the bottom right and the Turn at the bottom left (⛓ waits for APP-128: same counter placement, `counterBottom` and `barLayout`)
1. **Rows:** a pure `scoreRows(view, factions): List<ScoreRow(mine, faction, left, vp: Int?, active)>`: yours first; `left` from `forceCounts`, `vp` from `view.vpMine` / `vpTheirs` when `view.usesVp`, else null; `active` when the side has the current Activation (`view.activeId`'s model's `mine`, or the side the prompt is for).
2. **`HudScoreboard`** (in `HudActionBar.kt` beside the counter it replaces, or a new `HudScore.kt`): two stacked rows in one panel at most `COUNTER_WIDTH` wide (raise the constant if two rows need it, and APP-128's `barLayout` follows it on both sides), each row: a 4 dp stripe in `SideColors.side(mine)`, an avatar slot (empty until APP-135), `FactionBadge`, "You" / "AI" (`ui.hud.side.you`, `ui.hud.side.ai`), the models left with a small figure glyph, the VP ("3 VP", gold) when not null, a ▶ in the side colour on the active row. Placed where `HudForceCounter` is (`hud-count`, renamed `hud-score`), with `counterBottom` as today. `HudForceCounter` goes; `forceCounts` stays.
3. **Turn panel:** "Turn 2 / 5" (`ui.hud.turn`, the existing turn text if there is one) in the same panel style at the bottom left, `hud-turn`, mirrored: its bottom from `counterBottom` too, so it clears the bar (APP-128 already keeps the counter's width free on both sides of a centred bar) and the prompt sheet. The point-ACTION aim buttons (`GameScreen.kt` ~651) sit above it (their bottom padding adds its height). Hidden when the game panel drawer or the game menu is open, as the counter is.
4. **Top chip:** "🎲 T2/5 · VP 3–1" becomes "🎲" alone (it still opens the history until APP-136 removes it).
5. **The Glorious Deeds table (APP-126, PR 14):** if APP-126 is done, its in-match entry (a tap on the scenario pill / the top chip) moves to a tap on the scoreboard (either VP); if APP-126 is not done yet, its code thread uses the scoreboard as that entry (the planner amends APP-126 when PR 14 is merged).
6. **Placement data:** `sheetBounds`' `bottomTops` and the camera insets include `hud-score` and `hud-turn` where they used `hud-count`; the APP-49 roll reserved list is gone after APP-131 (if APP-131 has not run, add `hud-turn` to it).
7. Tests: `scoreRows` (counts, VP only with `usesVp`, the active side; a side with every model Out of Action shows 0). `HudLayoutTest` (reworked from the counter's cases): at 640 × 360, 800 × 360 and 360 × 800 with 2, 4 and 7 bar buttons, the scoreboard is in the bottom right corner and the Turn panel in the bottom left, neither overlaps the action bar, the target card, the prompt sheet, the camera bar or each other. `NoHardcodedUiTextTest`, `LanguageTest`. App compile, app tests.
8. 07: smoke check step 4, "the bottom right shows both factions' badges and how many models each has left ("5 vs 4")" becomes "the bottom right shows a scoreboard, one row per side in its colour (badge, models left, VP in a VP scenario, ▶ on the side that is acting), and the bottom left shows "Turn 1 / 5""; APP-54 step 1 and 2 (if still in 07): "force counter" becomes "scoreboard", and step 2 adds "and the Turn panel at the bottom left meets neither".

### APP-136: the roll history pulled down from the top centre (⛓ waits for APP-131: the strip's top-centre spot; ⛓ waits for APP-134: the turn leaves the 🎲 chip first)
1. **Handle:** a tab at the top centre (about 64 × 22 dp, 48 dp touch height; a grab bar and "🎲 n", n the rolls so far), `hud-handle`, right under the strip's spot (under the strip while it shows). Hidden while any other panel is open: the game menu, the game panel drawer, a model sheet, the prompt sheet, the target card, a calculation dialog (`explainItems`), the end-of-game summary; and while nothing has been rolled.
2. **Panel:** `RollHistorySheet`'s content (filters, by Turn, newest first; a line opens its `RollCard`; the card's "Why?" (`ui.dice.why`, add if missing) opens the roll's `Explanation` in the calculation dialog the odds bars use, `explainItems`) in a panel that slides down from the top centre: width `min(screenW - 12.dp, 520.dp)`, height about 70% of the screen, the handle at its bottom edge. Dragging the handle (Compose `AnchoredDraggable`, foundation 1.7 in BOM 2024.12.01; two anchors, closed and open, settling on release) opens and closes it and it follows the finger; a tap on the handle toggles it; ✕ closes it. Dragging the roll strip down opens it too.
3. **Callers:** the 🎲 chip in the top row goes; a model sheet's "All rolls" (`onAllRolls`) opens this panel filtered on that model. The old placements of `RollHistorySheet` (right half / full screen, `GameScreen.kt` ~860) go. While the panel is open the action bar and the scoreboard stay where they are (the panel covers the map only from the top).
4. **APP-92** (backlog) later links its log entries to rolls: its links open this panel at that roll (amendment in its plan, same commit as this plan).
5. Tests: `HudLayoutTest`: the handle's centre is the screen's centre at the three sizes; it is not shown with the menu, the drawer, a sheet, the prompt sheet or the target card open; the open panel overlaps neither the scoreboard nor the action bar at 640 × 360. `RollHistoryFilterTest` unchanged. `NoHardcodedUiTextTest`, `LanguageTest`. App compile, app tests.
6. 07: smoke check step 12 becomes: "**Dice history.** Pull down the 🎲 handle at the top centre (or tap it): every roll, newest first, with Mine / Opponent / All filters; tap a roll for its dice and "Why?" for its calculation; push it back up to close. The handle hides while the menu or a sheet is open." A phone-only B test (touch gesture, 07 "For agents"): "APP-136. Drag the 🎲 handle down slowly and let go halfway, then flick it up. Expect: the panel follows the finger, settles open or closed, never sticks halfway, and the map does not pan while you drag." APP-54 step 7's last sentence (if still in 07) becomes "The dice history comes down from the top centre."

### APP-142: the model sheet, its title row gone and its actions with their rolls
1. **Engine:** `HistoryEntry` gets `val rollIds: List<Int> = emptyList()`; where an action's entry is added (`InteractiveSession.kt` ~908), pass the ids of `taken` (the rolls made since the last animation, ~891: the same rolls the action's `Fx` carries) that this actor made or was rolled at. Entries without rolls keep the empty list.
2. **Title row:** `ModelSheet` (`HudModelSheet.kt` ~39-52) drops the row with "MODEL" (`ui.hud.model`) and its ✕; `UnitSheet` (`Sidebar.kt` ~1062) gets `onClose: (() -> Unit)? = null` and, when given, draws ✕ (44 dp touch target) at the right end of its header row, after the figure. The Classic layout passes none.
3. **One list:** `ModelActions` and `ModelRolls` become `ModelTimeline(id, view)`: `timeline(history, rolls, id): List<ActionGroup>` where each group's items are entries with their `RollEvent`s (looked up by id) followed by the model's rolls of that Activation that no entry claims (by `turn` and the roll id falling between the group's entries). A roll line: indented, a die glyph, the outcome in its tone colour (after APP-131, the dice in its side colour and red for Injury), the title cut to one line; a tap toggles its `RollCard` in place. Newest Activation first, as today; the current one highlighted. "All rolls" under the list (APP-136's panel filtered on the model; until then today's sheet).
4. Tests: engine, `InteractiveSession` (or the APP-59 history test): a scripted Dash's entry carries the Dash roll's id; a shot's entry carries its hit and injury rolls; an entry with no roll has none. App: `timeline` puts each roll after its entry and an unclaimed roll in its Activation; `ModelSheetTest`: no "MODEL" title, ✕ in the stats panel closes the sheet. `NoHardcodedUiTextTest`. Engine quick suite plus the slow classes (engine code changed). App compile, app tests.
5. **APP-92** (backlog): its `LogEntry.rollIds` (step 1) come from `HistoryEntry.rollIds` instead of being matched afterwards; amended in its plan.
6. 07: smoke check, the long-press / model sheet step (APP-54 step 7 if still in 07): "The sheet has no title row; its ✕ is in the stats panel. Under Actions, a Dash shows its dice right after it; tap them for the roll's details."

### APP-135: your avatar (⛓ waits for APP-134: the scoreboard's avatar slot)
1. **Avatars:** `Avatars.all(ctx)`: every figure in `assets/sprites/<faction>/*.png` with its first idle frame's rectangle from the `.json` (`SheetSprites.kt` reads these), keyed "<faction>/<model>". `AvatarImage(key, size, ring: Color)`: the frame's top 60% (head and shoulders) in a circle, `FilterQuality.None`, ringed in the side colour; a missing key draws the faction badge.
2. **Picking:** Options > "Your avatar" (`ui.options.avatar`): the current avatar and "Change", which opens a full-screen picker: a faction drop-down (APP-123's `ChoiceBox` if it exists, else chips) and a grid of that faction's figures (56 dp cells), plus "Your leader" (the default: no fixed avatar). `Settings.avatar: String?`, saved in prefs, reset by `resetAll`.
3. **Shown:** your scoreboard row shows `Settings.avatar`, or your warband's LEADER figure when none is chosen; the AI's row shows its LEADER figure (`ModelView` with the LEADER keyword; the first model when none), its faction badge if the figure has no sprite. 24 dp in the row, beside the faction badge.
4. Tests: every faction folder has at least one avatar and each key round-trips; a missing key falls back to the badge; the leader default picks the LEADER model. `OptionsTest`: the row shows and saves. `NoHardcodedUiTextTest`, `LanguageTest`. App compile, app tests.
5. 07: add to the Options line APP-132 adds: "Options > Your avatar: pick a figure; the scoreboard's top row shows it."

### APP-137: targets picked on the board, no targeting list (⛓ waits for APP-128: same `barButtons`, `BarButton` and bar callbacks)
1. **Bar:** in `GameScreen`, the bar's `onCat` for Attacks and Charge (today `HudBridge.cat = c; tab = 0; drawer = true`, ~781) sets a new `targetMode: ActCat?` (Shoot, Fight, both, or Charge) instead of opening the drawer; Act (cast) keeps opening it. A second tap on the same button, ✕ or a tap on empty ground leaves the mode.
2. **Board:** while `targetMode` is set, the target marks (`attackable` and the lettered target rings, ~320) show only that mode's targets (`prompt.shoots` / `fights` / `charges`), and a caption "Tap a target" (`ui.map.pickTarget`) shows at the top centre (in the `hud-calc` column). A tap on a marked model arms the first option at it (`armed = option.action`), which shows the target card as today; a tap on any other model keeps today's behaviour.
3. **Target card** (`HudTargetCard`, `HudActionBar.kt` ~174): when `options.filter { it.targetId == target }` has more than one entry, a row of chips (weapon name, or verb and weapon) under the name switches `armed` between them; the ☰ button (`onMore`) goes. In portrait the card keeps its full width but its height stays its content (no list), so the map above it stays free.
4. **Drawer opening by itself:** the `LaunchedEffect(castSpell, armed)` (~753) opens the drawer only for `castSpell`, no longer when an armed attack has no card option (that case leaves the mode instead).
5. Tests: a unit test of the target filter (`targetsFor(mode, prompt)`: Shoot gives the shoot targets, Charge the charge targets, both for Attacks when the model can shoot and fight); `HudLayoutTest`: with an attack armed in portrait 360 × 800, the drawer is closed and the card plus the scoreboard / force counter overlap neither each other nor the bar, and the card's height is under 40% of the screen. `NoHardcodedUiTextTest`, `LanguageTest`. App compile, app tests.
6. 07: smoke check step 7 starts "Tap Attacks: the enemies you can shoot are marked on the board and "Tap a target" shows; tap one: the target card at the bottom shows ..."; add to step 8 (Fight / Charge, if it has one) the same for Charge. No new phone-only test.

### APP-138: the camera bar in the top right corner, always
1. `HudLayout.cameraOffset` (`HudCamera.kt` ~101) returns `6.dp to CAMERA_TOP` in both orientations, for any drawer state (the `drawer` argument goes once APP-139 removes the drawer; until then the bar stays in the corner and the drawer, which starts under the Menu row, sits below it).
2. The Menu row `hud-top` gets `end = camera bar width + 12 dp` so it never runs under the bar; on a screen where it would not fit, its text chips (the 🎲 turn chip until APP-134, "Your choice") show their icon only.
3. Follow-ons: `sheetBounds` (its top is already `CAMERA_TOP + CAMERA_HEIGHT + SHEET_GAP`), `INSET_TOP` for the camera framing in portrait (the top band may get thinner: recheck), APP-133's inset (measured, so unaffected).
4. Tests: `HudLayoutTest`: at 360 × 800, 411 × 891 and 640 × 360 the camera bar's top right is at (screen width - 6, 6) within 1 dp and does not overlap `hud-top`; with the drawer open (until APP-139) too. App compile, app tests.
5. 07: APP-54 step 1 (if still in 07): "never touches the camera buttons at the top right" stays; add "in portrait too, the camera buttons sit in the top right corner, level with ☰".

### APP-140: the pause screen (replaces the APP-91 game menu)
1. **Layer:** `HudPauseScreen` (new, or `HudGameMenu.kt` reworked): `Modifier.fillMaxSize().background(P.bg.copy(alpha = 0.7f))`, consuming every touch, sliding in from the left (`HudSlide(SlideEdge.LEFT)`); a title "Paused" (`ui.hud.paused`), then a centred column (at most 360 dp wide) of tall buttons: Resume, Options, Rules, Log, Restart, End match; "Game panel" under them until APP-139. Back (system back) = Resume. ☰ in the top row shows ✕ while it is open and closes it.
2. **Paused:** `InteractiveSession` gets `paused: Boolean` (engine, `play/`): while true the AI driver does not start its next action and the end-of-Activation pause (`endPauseMs`) does not count down; an animation already playing finishes. Find where the AI's step and the pause are scheduled (`tools/grep.sh -n "endPauseMs\|skipPause" -- engine/src/main app/src/main`) and gate both; set it from `GameScreen` while the screen is open.
3. **Log:** "Log" replaces the column of buttons with `LogBody(view)` at full height and a ← back to the buttons. **Rules:** the guide the game panel's ? opens (`Guide.kt`), in the same layer. **Options:** as today (`optionsOpen`), over the match; returning comes back to the pause screen.
4. Remove the APP-91 left menu (`menuOpen` panel at `GameScreen.kt` ~819-823, the `hud-menu` rect and its uses in the roll strip's reserved list and the handle's hide list).
5. Tests: `InteractiveSession` (engine): while `paused` the AI takes no action in a scripted AI turn and resumes after; `HudLayoutTest`: the pause screen covers the whole screen and the top row's ✕ is above it; `NoHardcodedUiTextTest`, `LanguageTest`. Engine quick suite plus the slow classes (engine code changed). App compile, app tests.
6. 07: smoke check, the step that opens the Menu (or step 12's neighbour if none): "Tap ☰ during the AI's turn: a dark see-through pause screen covers the match and the AI stops; Resume and it carries on. Log shows the log; End match asks first." APP-92's log (backlog) lives in this screen; amended in its plan.

### APP-139: no game panel in the HUD (⛓ waits for APP-137: attacks and charges already chosen on the board; ⛓ waits for APP-140: same menu file, the "Game panel" button it removes)
1. **A route for every prompt:** a pure `hudRoute(p: Prompt): HudRoute` with an exhaustive `when` over every `Prompt` subclass (no `else`, so a new prompt fails to compile until it has a route): `BAR` (PickAction), `BOARD` (Deploy, PickModel and the map-pick prompts the HUD already handles), `SHEET` (every prompt the prompt sheet shows today, `prompt.inSheet()`), `SPELLS` (the cast flow of PickAction). Read `GameScreen`'s `inSheet` and the drawer's `ActionBody` cases (`Sidebar.kt` ~398-683) and give each its route; a prompt that today only the drawer answers goes to `SHEET`.
2. **Spell sheet:** Act (`onCat(ActCat.Cast)`) opens the prompt sheet's frame (`HudPromptSheet`, its height and placement) with `CastFlow` inside (made `internal`; its state stays in `GameScreen`: `castSpell`, `castTgt`, `armed`). Folding the sheet cancels the cast. A spell target tapped on the map works as today.
3. **Bar buttons:** in `barButtons` (APP-128's equal buttons): ♥ when `p.blackHeartSin > 0` (toggles `s.blackHeartNext`, lit when armed, calls what `onBlackHeart` calls today so a route's odds refresh); ✦ +n when the active model has Blessing Markers to set aside (`activeBless` as `ActionBody` computes it), a tap stepping `s.blessNext` 0 → max → 0, label "✦ +n". Text keys for their labels and TalkBack descriptions.
4. **Remove the drawer from the HUD:** `drawer` state, its `HudSlide` (~778), every `drawer = true` (the bar's `onCat` for Act now opens the spell sheet; the prompt sheet's `onMore` goes; the pause screen's "Game panel" goes; the `LaunchedEffect` at ~753 goes), the `drawer` arguments of `cameraOffset`, `counterShown` and the handle's hide list, the Dice row (`onRollHistory`), the Units tab. Keep `Sidebar` and `ActionBody` for the Classic layout and the prompt sheet.
5. **Tests:** `HudRouteTest`: every `Prompt` subclass (reflection over the sealed class) has a route and none is a drawer; the spell sheet opens for a model with a spell and closes on fold; `barButtons` shows ♥ only with `blackHeartSin > 0` and ✦ only with markers, and the ✦ step wraps. A Robolectric smoke: a scripted HUD game (`SmokeTest`) plays a Turn with a spell, Black Heart armed and a Blessing set aside, never opening a drawer. App compile, app tests; the engine is untouched.
6. 07: smoke check, the spell step (if any; else add one line to step 7's neighbour): "Tap Act: the spells open in a sheet at the bottom; pick one and a target. A Heretic with Black Heart shows ♥ on the bar; tap it, then Dash: Black Heart is cast on the Dash roll." Remove any smoke check line that opens the game panel.

## Coordination with other plans
- **APP-127** (PR 15): fills the base disc in `P.blue` / `P.crimson`; APP-132 waits for it and moves those colours (2D fill, 3D `BaseDisc`) to `SideColors`. No change to APP-127's plan.
- **APP-128** (PR 15): centres the bar and keeps `COUNTER_WIDTH + 12 dp` free on both sides in landscape, which is the room APP-134's Turn panel takes on the left; if APP-134 widens the scoreboard past `COUNTER_WIDTH`, it updates the constant that `barLayout` reads. APP-134 waits for APP-128.
- **APP-129** (PR 15): no overlap (the pick bar is the action bar).
- **APP-126** (PR 14): its in-match entry to the deeds table becomes a tap on the scoreboard (APP-134 step 5). The planner amends APP-126's plan once PR 14 is on main.
- **APP-103** (backlog): its emblems go on `FactionBadge`, which the scoreboard keeps; amended in its plan (the counter's wording).
- **APP-92** (backlog): its roll links open the APP-136 panel, and its log lives in the APP-140 pause screen instead of the APP-91 menu; amended in its plan.
- **APP-28 H7** and the Classic layout: APP-139 removes the game panel from the HUD only; `Sidebar` stays for the Classic layout until H7.
- **APP-28 H7** (removes the Classic layout): these items change only the tactical HUD; the Classic layout keeps its own roll column and list.

## Not in this plan
- Pass-and-play or network colours and avatars (reading 10).
- A player name or photo avatar.
- The deeds table itself (APP-126).

Commits: `APP: APP-137 targets picked on the board`, `APP: APP-138 camera bar in the top right corner`, `APP: APP-140 pause screen`, `APP: APP-139 no game panel in the HUD`, `APP: APP-133 top-centre messages centred`, `APP: APP-130 dice time by the number of dice, tap to show the result`, `APP: APP-132 side colours chosen in Options`, `APP: APP-131 roll strip at the top centre in the roller's colour`, `APP: APP-141 actions framed close`, `APP: APP-134 scoreboard and Turn panel`, `APP: APP-136 roll history pulled down from the top`, `APP: APP-142 model sheet actions with their rolls`, `APP: APP-135 avatars`.

## Amendment (2026-12-19, APP-150 planning: framing the target)
Written before APP-141's, APP-131's and APP-134's first sessions (their Execution logs are empty); the steps above stand except where this section says otherwise. The new HUD item is `docs/plans/archive/2026-12-19-app-150-portrait-counter-and-landscape-odds-bar.md` (APP-150, backlog).

**Asked (Christian, 2026-12-19, phone check of targeting on build 0.2.534):**
> camera should move as close as possible and aling to display both activating and target models

**Decided (Christian, 2026-12-19, on a decision card):** "Turn so both lie across the screen": in 3D the view turns to the nearest eighth that lays the actor and the target side by side, then zooms in as far as fits.

**APP-141 grows to cover the moment a target is picked** (the armed target: the target card shows, before ✔), not only the action as it plays. Size 1-1.5 h becomes 2-3 h; still [CODE] [Opus] (3D camera). Changes to its steps:
- **Step 1:** unchanged, and `forAim(attacker, target)` uses the points fit too (the two models' base rims at ground and head height), not the table-aligned box with `MARGIN`.
- **New step 1b, the turn (3D only):** `CameraDirector.aimTurn(attacker, target, cam: TableCamera, w, h, insets): Int` (engine, pure), the number of eighths (`TableCamera.STEPS`, `turned(by)`) to turn, from -3 to +4: try each of the eight turns, fit the two points with `framing`, and keep the turn with the highest zoom; prefer the current turn unless another gains at least 15% zoom (so a pair already across the screen does not make the view swing), and on a tie the smallest turn. The 3D view (`HdBoard.kt`, `LaunchedEffect(armedTarget)`) glides the yaw and the framing together (the existing turn glide, about 350 ms) and stays turned after the attack (the player can turn back with ⟲ ⟳ or the compass's home). A tap that only previews a unit (`forPreview`) and the action's own follow (`forFx`) never turn. The 2D map does not turn (it has no yaw); it only uses the points fit. Options > Camera follows off (`Settings.cameraFollow`) also skips the aim framing and its turn, as it skips the follow. When APP-97 replaces the eighths with 22.5° edge taps, its plan takes this turn to 16 steps if it changes `STEPS` (APP-97 is ordered after APP-141 and only calls `framing`; no lock).
- **Step 3, insets:** the aim framing also uses the insets of the moment instead of the fixed bands: `hud-top`, `hud-camera`, `hud-calc` (the odds bar), `hud-count` (the force counter, at the top centre in portrait after APP-150, at the bottom right in landscape), `hud-card` and `hud-actionbar`, each only when shown. Previews (`forPreview`) keep the fixed bands. The inset is the free rectangle left by those pieces: the band above the lowest top piece and the band below the highest bottom piece (the corner pieces, the counter in landscape and the camera bar, count only when they reach into the middle third of the width).
- **Step 5, tests:** add (`CameraDirectorTest`): two models 10" apart along the view's depth at turn 0 on an 800 × 360 screen: `aimTurn` picks a turn that lays them across the screen and the fitted zoom is at least 15% higher than at turn 0; the same pair already across the screen: `aimTurn` returns 0; a pair in base contact: `aimTurn` returns 0 (already `MAX_ZOOM`) and they are framed at `MAX_ZOOM`; with aim-time insets (top row, odds bar, card, bar), the projected points span at least 65% of the free rectangle's longer side, as far as `MAX_ZOOM` allows. App: the 3D pane calls `aimTurn` only for the armed target (a Robolectric check or a pure helper test, whichever the code allows).
- **Step 7, 07:** smoke check step 7 adds: "Tap a target: in 3D the view turns, if that helps, so the shooter and the target sit side by side, and closes in until both nearly fill the space between the odds bar and the target card; in 2D it closes in without turning."

**APP-131, step 3 (placement), amended for APP-150:** in portrait the force counter sits at the top centre (APP-150): in the top row when it fits, else directly under it. The strip's room check in the top row counts the counter (the strip goes under the top row in portrait whenever the counter is in the row), and when the counter is under the row the strip goes under the counter. `hud-calc` still starts under the strip while the strip shows. Tests (step 4): the 360 × 800 case includes the counter and checks the strip overlaps it neither in the row nor under it.

**APP-134, steps 2 and 3, amended for APP-150:** in portrait the scoreboard takes the force counter's top-centre spot (APP-150's `counterTop`; in the row, or under it when it does not fit), with its two rows compact (stripe, badge, models left, VP when used, ▶; the "You" / "AI" labels only when the row's width allows); the camera insets and `hud-calc` follow `hud-score` there as they followed `hud-count`. Landscape keeps the bottom right as planned; the Turn panel stays at the bottom left in both orientations. Tests (step 7): at 360 × 800 the scoreboard is at the top centre and overlaps neither the ☰ row, the camera bar nor `hud-calc`. 07 (step 8): "the bottom right shows a scoreboard" becomes "the scoreboard (bottom right in landscape, top centre in portrait)".

## Amendment (2026-12-19, APP-92)
APP-92 (done, 08) built APP-142 step 1: `HistoryEntry.rollIds` exists, set to the rolls made since the previous history entry (not since the last animation, so an Activation's opening rolls go with its first entry). APP-142 skips step 1 and its engine test of `rollIds` (`LogEntryTest` covers shots and fights); its step 3 reads the rolls from `HistoryEntry.rollIds`.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). No open item of this plan has a session yet.
- **Waits:** APP-127 and APP-128 are done (08). APP-132's ⛓ on APP-127 and APP-134's ⛓ on APP-128 (their step headings) no longer hold, and are gone from 03.
- **APP-134 step 3, APP-136 step 1:** the game panel drawer is gone (APP-139) and the APP-91 game menu is now the pause screen (APP-140, `hud-pause`). Read "the game panel drawer or the game menu" as "the pause screen"; the drawer cases drop.
- **APP-136 step 4:** APP-92 is done (08). Its log shows each action's rolls as pills that open their `RollCard` in place (`HudGameLog.kt`, `LogActionRow`); keep that. No link from the log to the pull-down panel is needed.
- **APP-133:** done (08, 55eca69, PR 27). Its Execution log row and Outcome were missing; they are added below from the 08 entry.
- **APP-138, APP-140:** their Commits cells said "see PR": they are 19e6aa3 (PR 32) and d304447 (PR 33).

## Execution log (APP-137)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T14:52:00+00:00 | 2026-12-18T15:03:33+00:00 | 12m | d3c1841, PR 31 | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-18T14:52:00+00:00 · Resolved 2026-12-18T15:03:33+00:00 · Elapsed 12m · Active 12m

## Execution log (APP-138)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T15:04:00+00:00 | 2026-12-18T15:15:00+00:00 | 11m | 19e6aa3 (PR 32) | done (Sonnet) |

Started 2026-12-18T15:04:00+00:00 · Resolved 2026-12-18T15:15:00+00:00 · Elapsed 11m · Active 11m

### Outcome (APP-138, 2026-12-18)
**Intent:** the camera bar always in the top right corner, in portrait too, with the Menu row ending before it.
**Applied:** `HudLayout.cameraOffset()` takes no arguments and returns `6.dp to CAMERA_TOP`; `menuRowMaxWidth(screenW)` caps the ☰ row at `screenW - CAMERA_WIDTH - 12 dp`; below 300 dp of room (`menuRowCompact`) the 🎲 chip and "Your choice" show an icon only (🎲, !). `calcPlacement`'s default camera bottom is now `CAMERA_TOP + CAMERA_HEIGHT`. Tests: `HudLayoutTest.cameraBarIsAlwaysInTheTopRightCorner`; the game-screen layout check and the calc-column portrait numbers updated. `INSET_TOP` left as is (the top band is still covered by the calculation bars). The app compile and app tests ran in CI only (no Android SDK in the cloud thread).
**Decisions:** icon-only chips are 🎲 and "!" (APP-134 replaces the chip anyway). APP-145 resolved by this change: the roll strip's top spot (46 dp) is now under both rows in portrait; no code of its own.

## Execution log (APP-140)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T15:16:00+00:00 | 2026-12-18T15:50:00+00:00 | 34m | d304447 (PR 33) | done (Sonnet) |

Started 2026-12-18T15:16:00+00:00 · Resolved 2026-12-18T15:50:00+00:00 · Elapsed 34m · Active 34m

### Outcome (APP-140, 2026-12-18)
**Intent:** ☰ opens a pause screen over the whole match instead of the APP-91 left menu, and the game waits while it is open.
**Applied:** `HudPauseScreen` (in `HudGameMenu.kt`) is a full-screen layer, `P.bg` at 70% (`PAUSE_SCRIM`), that takes every touch and slides in from the left, with Resume, Options, Rules (the guide, `GuideDialog`), Log (full height, ← back), Restart, End match (one confirm dialog, as before) and, until APP-139, Game panel; system back is Resume (or back from the log); its own ✕ sits where ☰ was. `GameScreen` shows it last in the match box, tagged `hud-pause`, and sets `InteractiveSession.paused` while it is open (HUD layout only); the `hud-menu` rect and its entry in the roll strip's reserved list are gone. Engine: `InteractiveSession.paused` holds the game thread before the opponent's next action is shown and in the wait after an Activation (the wait is counted in 50 ms slices that do not run while paused); an animation already playing finishes. Tests: `ActivationEndSessionTest` (the opponent takes nothing while paused and the game finishes after), `HudLayoutTest` (the pause screen covers the screen, Resume clears it, ✕ in the corner; landscape and portrait). Keys `ui.hud.paused`, `ui.hud.pause.*` (en, es); `ui.hud.menu.end` removed.
**Decisions:** the pause hold is in `onMotion` and after the end wait, not in the AI itself, so headless simulations are untouched. Restart and End match are two buttons that open the same confirm dialog (Restart / Quit / Keep playing). The app compile and app tests could not run in this cloud thread (no Android SDK); CI runs them.
**Phone test:** smoke check step 13 reworded.

## Execution log (APP-139)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T16:12:16+00:00 | 2026-12-18T16:23:00+00:00 | 11m | 9d6d4d8, PR 37 | done |
| 2 (cloud, Claude Code project) | 2026-12-18T16:26:00+00:00 | 2026-12-18T16:33:00+00:00 | 7m | 627dd3f, PR 37 | fix: CI 50337235670 |

Started 2026-12-18T16:12:16+00:00 · Resolved 2026-12-18T16:33:00+00:00 · Elapsed 21m · Active 18m

### Outcome (APP-139, 2026-12-18)
**Intent:** "remove game panel for now": the tactical HUD has no game panel, and every choice the game stops for keeps a way to answer it.
**Applied** (9d6d4d8, 627dd3f, PR 37): `hudRoute(p)` (`HudPrompts.kt`) is an exhaustive `when` over every `Prompt`, with no `else`: `BAR` (PickAction), `BOARD` (PickModel), `NONE` (Starting, Watching), `SHEET` (every other prompt; `inSheet()` reads it). Game Over and a failed game, which only the drawer showed, open in the prompt sheet, whose footer now gets Restart. Act opens the spell sheet (`HudPromptSheet` frame titled "✦ ACT", tagged `hud-spells`, `SpellSheetBody` in `Sidebar.kt` with a ‹ row that steps back and `CastFlow`); its state (`spellsOpen`, `castSpell`, `castTgt`, `armed`) lives in `GameScreen`; ▾ folds it and cancels the cast; a move closes it. The bar gains ♥ (shown when `blackHeartSin > 0`, lit when armed, toggles `blackHeartNext` and refreshes a waiting route's odds) and ✦ +n (shown when the active model has Blessing Markers; `nextBless` steps `blessNext` 0 → most (at most 6, as the panel's row) → 0), after Attacks, each with a TalkBack description (`BarButton.desc`). Removed: the drawer, `HudBridge`, the prompt sheet's ☰, the Sidebar's Dice row (`onRollHistory`), the pause screen's Game panel button, `DRAWER_PORTRAIT`; keys `ui.game.dice`, `ui.hud.menu.panel` (added `ui.hud.heart`, `ui.hud.bless.desc`, en and es). Tests: `HudRouteTest` (every prompt's route, by reflection over Prompt's nested classes; the ✦ step; Act opens and ▾ folds the spell sheet with a War Prophet; ♥ toggles Black Heart with a Praetor; ✦ only with markers), `HudLayoutTest` (bar order with ♥ ✦, Game Over in the sheet). The armed Black Heart's icon keeps animating, so the ♥ test steps the clock by hand (627dd3f, after CI run 50337235670 hung on it).
**Differs from the plan:** Deploy and the map-pick prompts (ChooseCell, EvadeWhere, DeployAltar, PuppetMove) keep the `SHEET` route (the sheet plus taps on the map), not `BOARD`: their sheet holds the button that ends them (Deploy the rest). No `SPELLS` route value: the spell sheet is the bar's Act, inside `BAR`. While a spell is being aimed, a tap on a model it can target arms the cast before an attack at the same model. The Units tab stays in the Classic layout's panel (the HUD has no panel to hold it). The scripted SmokeTest turn (a spell, Black Heart armed and a Blessing set aside in one game) is replaced by the three `HudRouteTest` game checks above. The app compile and app tests ran in CI only (no Android SDK in this cloud thread).
**Left out:** nothing.
**Phone test:** smoke check step 8b (Act, ♥, ✦); step 9 and APP-54 step 3 reworded (no panel).

## Execution log (APP-133)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (row added 2026-12-19 by the plans audit, from the 08 entry) | 2026-12-18T09:12-05:00 | 2026-12-18T09:14-05:00 | 2m | 55eca69 (PR 27) | done |

Started 2026-12-18T09:12-05:00 · Resolved 2026-12-18T09:14-05:00 · Elapsed 2m · Active 2m (as 08 records them)

### Outcome (APP-133, 2026-12-18; written 2026-12-19 by the plans audit from the 08 entry)
**Intent:** the top-centre messages (the cover pill, the odds bars) centred on the screen and clear of the ☰ row and the camera bar; the odds bars shorter and taller.
**Applied** (55eca69, PR 27): the `hud-calc` column has the same inset on both sides (the wider of the ☰ row's measured right edge and the camera bar, `HudLayout.calcPlacement`), so it is centred on the screen, at most `CALC_MAX` (340 dp) wide; on a narrow screen it goes under the ☰ row and the camera bar. The odds, charge and tests bars are two lines (weapon, then label-over-value chances, 9 sp over 14 sp). Tests: `HudLayoutTest` (`calcColumnIsCentredAndClearOfTheTopRow`, `oddsBarIsTwoShortLinesAtTheTopCentre`); app compile and app tests in CI only.
**Decisions:** no new i18n keys (the charge bar's labels are icons); in portrait the column sits under the camera bar; `INSET_TOP` left at 110 dp.
**Phone test:** smoke check step 7.

## Execution log (APP-130)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T18:42:00-05:00 | 2026-12-19T19:00:00-05:00 | 18m | PR 104 | done (stale check: small drift) |

Started 2026-12-19T18:42:00-05:00 · Resolved 2026-12-19T19:00:00-05:00 · Elapsed 18m · Active 18m

## Execution log (APP-132)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T19:00:00-05:00 | 2026-12-19T20:00:00-05:00 | 1h | PR 106 | done (stale check: small drift) |

Started 2026-12-19T19:00:00-05:00 · Resolved 2026-12-19T20:00:00-05:00 · Elapsed 1h · Active 1h

## Execution log (APP-131)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:00:00-05:00 | 2026-12-20T00:30:00-05:00 | 30m | PR 109 | done (stale check: small drift) |

Started 2026-12-20T00:00:00-05:00 · Resolved 2026-12-20T00:30:00-05:00 · Elapsed 18m · Active 18m

## Execution log (APP-141)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T00:29:06-05:00 | 2026-12-20T00:36:25-05:00 | 7m | PR 110 | done |

Started 2026-12-20T00:29:06-05:00 · Resolved 2026-12-20T00:36:25-05:00 · Elapsed 7m · Active 7m

## Execution log (APP-134)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T20:05:00-05:00 | 2026-12-19T20:50:00-05:00 | 45m | PR 107 | done (stale check: small drift) |

Started 2026-12-19T20:05:00-05:00 · Resolved 2026-12-19T20:50:00-05:00 · Elapsed 45m · Active 45m

## Execution log (APP-136)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC) | 2026-12-20T05:27:00-05:00 | 2026-12-20T05:37:00-05:00 | 10m | a77a75e, PR 126 | done (stale check: small drift) |

Started 2026-12-20T05:27:00-05:00 · Resolved 2026-12-20T05:37:00-05:00 · Elapsed 10m · Active 10m

## Execution log (APP-142)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T18:05:00-05:00 | 2026-12-19T18:35:00-05:00 | 30m | PR 102 | done (stale check: small drift) |

Started 2026-12-19T18:05:00-05:00 · Resolved 2026-12-19T18:35:00-05:00 · Elapsed 18m · Active 18m

## Execution log (APP-135)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC) | 2026-12-20T05:52:00-05:00 | 2026-12-20T06:10:00-05:00 | 18m | see 08 | done (stale check: small drift) |

Started 2026-12-20T05:52:00-05:00 · Resolved 2026-12-20T06:10:00-05:00 · Elapsed 18m · Active 18m

## Outcome (2026-12-18, APP-137)
**Intent.** Christian's portrait phone test: the targeting list of the game panel covered the map. Attacks and Charge should pick their target on the board instead, and the target card should offer the weapons when there are several.

**Applied solution** (d3c1841, PR 31). `TargetMode` (Attacks, Charge) in `HudActionBar.kt`: the bar's Attacks and Charge buttons set it and are lit while it is set (a second tap on the lit one, ✕ on the card, a tap on empty ground, a move or a point ACTION leaves it); Act still opens the panel. `targetsFor` gives the mode's options: while a mode is set the board marks only those targets (`attackable` in `GameScreen`) and "Tap a target" (`ui.map.pickTarget`, en and es) shows at the top of the `hud-calc` column. A tap on a marked enemy arms the mode's first option at it; an enemy tapped with no mode works as before. `HudTargetCard` loses its ☰ and gains a row of chips (`cardChoices`, `choiceLabel`: the kind's icon and the weapon) when the target can be taken several ways; a chip switches `armed`. The `LaunchedEffect(castSpell, armed)` opens the panel only for a spell (`castSpell` or an armed `Action.Cast`); an armed choice with no card leaves the mode. Tests: `TargetPickTest` (the filter, the chips, the chip labels); `HudLayoutTest`: the lit button per mode, and `targetCardShowsChipsAndStaysShortInPortrait` (360 × 800: full width, under 40% of the height, two chips, a chip switches the option, no ☰).

**Differs from the plan.** The plan's `HudLayoutTest` case played a real game to an armed attack in portrait and checked the drawer stayed closed and the card, counter and bar did not overlap; the test game (Scenario I) starts with no enemy in reach, so the card is checked on its own composable instead, and the drawer no longer has any code path from Attacks or Charge (the bar's `onTargets` never touches `drawer`). The `targetMode` is an `enum TargetMode { Attacks, Charge }` instead of `ActCat?` (Attacks covers Shoot and Fight together). Run on Opus (tagged Sonnet), from a cloud thread: no Android SDK there (Google's Maven host is blocked), so the app compile and app tests ran in CI only.

**Left out.** Nothing.

**Phone test.** Smoke check steps 7 and 8 in 07 now start with tapping Attacks or Charge; no phone-only test.

## Outcome (2026-12-19, APP-142)
**Intent.** The model sheet had a title row that only held ✕, and its Actions and Rolls were two lists the player had to match by eye.

**Applied solution** (PR 102). `HudModelSheet.kt`: the title row is gone; `UnitSheet(..., onClose)` draws ✕ (44 dp, tag `sheet.close`) at the end of its header row. `ModelActions` and `ModelRolls` became `ModelTimeline`: `timeline(history, rolls, id)` returns the model's Activations, newest first, each action with the `RollEvent`s of its `HistoryEntry.rollIds` (APP-92 built step 1) and then the model's rolls of that turn that no entry claims (the Activation whose first claimed roll id is the latest at or before it, else the turn's first); a roll line is a die, its title on one line and its outcome in the tone colour, and a tap opens its `RollCard` in place; "All rolls" stays at the top right of the list. `ui.hud.model` and `ui.hud.rolls` removed. Tests: `ModelSheetTest` (the timeline), `HudLayoutTest` (no "MODEL" text, ✕ closes the sheet), the app tests (151) and the engine quick picks (46).

**Differs from the plan.** Step 1 was already done by APP-92. The roll lines do not yet show the side colour or red Injury dice (APP-131 and APP-132 are not built); they use the tone colour. "All rolls" sits beside the heading, not under the list.

**Left out.** Nothing.

**Phone test.** 07 smoke step 11 reworded.

## Outcome (2026-12-19, APP-130)
**Intent.** Dice rolled for 1 to 3 s whatever their number, with no way to cut it short except two taps, and the strip held each result for a second.

**Applied solution** (PR 104). `FxTiming`: `stepMs(dice) = min(300 + 80 * dice, 900)` times each step; `RollSpan(rollId, dice: List<Int>)` (the dice of each step); `RESULT_HOLD_MS` 600; `DICE_MS`, `SUCCESS_DICE_MS`, `LOOSE_ROLL_MS` and `tapTo` removed. `skipTo(beats, elapsed)`: one tap lands every die (the last step of the last roll), the next ends the hold, then null. `InteractiveSession` and `DiceClocks` time attack, Success and loose rolls alike with `stepMs`. `RollStripBody`: a line "Tap to show the result" (`ui.dice.tapToSkip`, English and Spanish) while the dice roll, its line kept blank afterwards (`HINT_LINE` in `rollStripHeight`). Tests: `DiceTimelineTest` (`stepMs`, a two-step attack's beats, `skipTo`, pace), `DiceClockTest`, `RollStripTest` (the hint shows while rolling and keeps its line), the engine quick suite (1,830), slow `SimTest` and `HumanMoveStressTest`.

**Differs from the plan.** `FullGameStressTest` was also run (the plan named it) and fails, but it fails the same way on main without this change: finding TEST-15. APP-93's rule that a roll that rides along with an action is "as short as a loose one" is gone: every roll uses the same formula.

**Left out.** Nothing.

**Phone test.** 07 smoke steps 6 and 7 reworded.

## Outcome (2026-12-19, APP-132)
**Intent.** The side colours were the fixed `P.blue` and `P.crimson` in about 100 places, and the player could not choose theirs.

**Applied solution** (PR 106). `SideColors` in `Theme.kt`: `PALETTE` of seven (`SideColor(id, nameKey, color)`), `mine` and `theirs` read `Settings.sideColor` (a Compose state, default blue; the enemy is orange, or blue when the player picks orange), `side(mine)`; `P.injury` added for APP-131. Converted the side uses: rings, 2D and 3D filled bases, objective owner marks, VP pills, token and faction badges, the move ghost's base, Quick match lineups (Board 5, HdBoard 3, FxDraw 1, HudActionBar 2, MoveDraw 1, QuickMatchUi 2, Theme 1). The other `P.blue` / `P.crimson` hits are danger, accents or overlay kinds and stay. Options > Camera and view > Your colour: seven 48 dp swatches, the opponent's beside them (`SideColorRow`). Tests: `SideColorsTest`, `OptionsTest`.

**Differs from the plan.** The Options row sits in the view group, not the game group (Options has no game group). 3D bases take the colour through `baseDiscs` (the mesh key already holds the colour, so a change rebuilds them). Sidebar's Classic layout and the lobby seat chips keep their fixed colours.

**Left out.** Nothing.

**Phone test.** 07 smoke step 4 names the colour; no phone-only test.

## Outcome (2026-12-19, APP-134)
**Intent.** The force counter showed only the two counts, the turn and VP lived in a top chip, and nothing said whose Activation it was.

**Applied solution** (PR 107). `HudActionBar.kt`: `ScoreRow`, `scoreRows(view, mineFaction, theirFaction, showVp)` (yours first, models left from `forceCounts`, VP, the side of the active model marked), `turnText(view)` ("Turn 2 / 5", "Deployment" before Turn 1), `HudScoreboard` (a row per side: stripe in `SideColors.side`, `FactionBadge`, You / AI, models left, VP in gold, a play mark on the acting side; an `onTap` for APP-126's Glorious Deeds entry) and `HudTurnPanel`. `GameScreen.kt`: in landscape the scoreboard is at the bottom right (`hud-score`, was `hud-count`) and the Turn panel at the bottom left (`hud-turn`), both lifted by `counterBottom`; the top chip is the dice alone; the point-ACTION aim buttons clear the Turn panel (`HudLayout.TURN_ROOM`); `COUNTER_BOTTOM_ROOM` 44 to 76 dp for the taller panel; `hud-turn` joins the roll strip's reserved list. Texts `ui.hud.turn`, `ui.hud.turn.deploy`, `ui.hud.side.you`, `ui.hud.side.ai`. Tests: `HudLayoutTest` (`scoreRowsAndTurnText`; the layout check asserts the Turn panel at the bottom left, level with the scoreboard, overlapping nothing).

**Differs from the plan.** Portrait keeps APP-150's one-line counter at the top and the chip text "T2/5 · VP": a two-row panel does not fit the top row, and the plan placed the new panels only at the bottom corners (finding APP-159). `ViewState` has no `usesVp`, so VP always shows, as the chip did. The avatar slot is not drawn until APP-135. APP-126's entry is `HudScoreboard(onTap = ...)`, left unset because APP-126 is not built. `COUNTER_WIDTH` stays 150 dp (the rows fit).

**Left out.** The portrait scoreboard and Turn panel (finding APP-159).

**Phone test.** 07 smoke step 4 and APP-54 steps 1 and 2 reworded.

## Outcome (2026-12-20, APP-131)
**Intent.** The roll strip moved about the screen looking for a free spot, was framed in the outcome's colour before its dice landed, and drew every die the same.

**Applied solution** (PR 109). Engine: `DiceStep.injury`, true for the INJURY / BLOODBATH step. App: `rollSide` (the actor's side, else the target's), `rollFrame`, `diceFill` and `pipOn` in `DiceUi.kt`; the strip's frame and dice take the roller's `SideColors` colour from the first frame, Injury dice are `P.injury`, pips are bone (dark on the light Bone colour); `RollCard` and its `DiceRow` likewise; the outcome pill and the verdicts keep their tone. `HudRolls` puts the strip at the top centre (`HudLayout.rollTop`: 4 dp when it fits between the ☰ row and the camera bar, else under both), the pinned card in the same spot, and the calculation bars start under it while it shows (`hud-roll`, `rollOn`). Removed: `HudPlacement.rollAnchor`, `RollSpot`, `RollAnchor`, `HudPlacementTest`, `FOCUS_PAD`, `MOVES_STRIP`, the `messages` count and the APP-74 move. Tests: `RollStripTest` (`theStripIsAtTheTopCentre`, `theRollersColourFramesTheStripAndInjuryDiceAreRed`), `RollEventTest`.

**Differs from the plan.** The strip's centring is by construction (`Alignment.TopCenter`), with a pure test of its top (`rollTop`), not a screen test at the three sizes: a roll cannot be driven into the layout harness without a long scripted fight. The slide of the strip was already from the top, so `HudSlide` stays. `INSET_TOP` (110 dp) was not changed and not measured against the strip in portrait (under the top row it ends about 140 dp down): 07 APP-54 step 5 checks the camera framing on the phone, and APP-141 reads the strip's band.

**Left out.** A screen test of the strip's centre and of the calculation bars under it (finding below if the phone check fails).

**Phone test.** 07 smoke step 7 and APP-54 step 5 reworded.

## Outcome (2026-12-20, APP-141)
**Intent.** While an action plays, and when a target is picked, the models taking part fill the free part of the screen; in 3D the view turns so the two lie side by side.

**Applied solution** (PR 110). Engine: `FramePoint` (base radius, body height, ground height) and `Shot.points`, filled by `forFx` and `forAim`; `Shot.on(board)` puts them on the ground they stand on, `Shot.flat()` is the box round the bases for the 2D map; `TableCamera.framing` fits the points (`fitting`, margin 4%) and centres what they cover on screen; `CameraDirector.aimTurn`. App: `HudLayout.momentInsets` from the HUD pieces that show (`HudRects.now`), read by both panes when an action starts or, two frames after a target is picked, when the odds bar and the card are laid out; the 3D view glides and turns together (`swing`) and stays turned. Camera follow off skips the aim framing; the note in Options says so. Tests: seven in `CameraDirectorTest`, one in `HudLayoutTest`.

**Differs from the plan.** `forPreview` has no points: step 1 lists it, but step 5 and the amendment keep previews as they were. `aimTurn` takes the aim's `Shot`, not the two models. Body heights come from RULES-14's `heightMm`. The opponent's caption and the Turn panel count in the insets too. The 2D map may zoom to 4x for these shots (3.2x before). On a large table `MAX_ZOOM` (5) keeps two close models under two thirds of the screen, as the plan allows. That the pane turns only for the armed target is by construction, with no app test.

**Left out.** Nothing. Not checked on a device.

**Phone test.** 07 smoke step 7 and APP-54 step 6 reworded.

## Outcome (2026-12-20, APP-136)
**Intent.** The roll history opened from a 🎲 chip in the top row, as a half or full screen panel; it should come down from the top centre instead and free the chip.

**Applied solution** (a77a75e). `HudHistoryDrawer` (`HudRollHistory.kt`): a handle (64 dp wide, 48 dp touch, `hud-handle`, a grab bar and "🎲 n") at the top centre, under the roll strip while it shows (placed with `HudLayout.rollTop` or the strip's bottom); an `AnchoredDraggableState` (foundation 1.7.6: thresholds in the state's constructor, `animateTo` an extension) opens and closes the panel under the finger and settles on release; a tap toggles it; the sheet's ✕ closes it; dragging the roll strip down opens it too (`HudRolls` `onPull`). The panel is `HistoryDrawer.panelWidth` (min of screen - 12 dp and 520 dp) by `panelHeight` (70% of the screen, never into the bottom row). The handle shows only once something was rolled and hides, closing the panel, while the pause screen, a model sheet, the prompt sheet, the target card, a calculation dialog, rules, options or the deeds table is open. The 🎲 chip is gone from the top row; a model sheet's "All rolls" closes the sheet and opens the panel filtered on that model. The Classic layout keeps `RollHistorySheet` in its old place. Tests: `HudLayoutTest` (`historyHandleAndPanelNumbers`; `historyDrawerIsCentredAt...` at 640 x 360, 800 x 360 and 360 x 800: handle and panel centred, panel clear of the bottom row, a tap closes it).

**Differs from the plan.** The roll card keeps its own "Why?" toggle (`ExplainToggle`, inline) instead of opening `explainItems`; the drawer's "other panel" test lists the panels as above (no game panel drawer exists any more). The open panel is checked as a composable of its own, not inside a played game (the test game has no rolls at its first choice).

**Left out.** Nothing.

**Phone test.** 07: smoke step 12 reworded, and a phone-only test "APP-136: the roll history handle" (drag it halfway, flick it up).

## Outcome (2026-12-20, APP-135)
**Intent.** Your side had no face on the scoreboard; the player can pick a figure from the app's art as their avatar, and each row shows one.

**Applied solution.** `Avatars.kt`: `Avatar(folder, sheet)` keyed "folder/sheet", `Avatars.all` (every sheet of every faction folder, from `SheetSprites.folders`), `leaderOf` (the LEADER model, else the first), `headBox` (the top 60% of the figure's own height, from the first idle frame's alpha) and `AvatarImage` (that crop in a circle ringed in the side colour, sharp pixels; the faction badge when there is no sheet). `Settings.avatar` (saved, cleared by reset). Options > Camera and view: `AvatarRow` (the current figure and "Change") opens the full-screen `AvatarPicker` (a `ChoiceBox` of factions, "Your leader" and a grid of 56 dp figures). `ScoreRow` carries the avatar key and the leader's model id and look; `HudScoreboard` draws `AvatarImage` 24 dp beside the badge (row spacing 5 to 3 dp, `COUNTER_WIDTH` 150 to 160 dp for the extra figure). Texts `ui.options.avatar`, `.note`, `.leader`, `.change` (en, es). Tests: `AvatarsTest` (every sprite folder has figures and each key round-trips, a missing key draws the badge, the leader is the default, `headBox`), `OptionsTest.yourAvatarRowShowsAndSaves` and the reset test.

**Differs from the plan.** The picker is a separate screen shown in place of Options (Back returns), not an overlay. The crop is measured from each figure's pixels (a fixed crop cut the heads of short figures, checked on 14 sheets). Robolectric cannot list asset folders, so the tests that need a list set `Avatars.forTest`.

**Left out.** The portrait scoreboard has no avatar (portrait keeps APP-150's one-line counter, finding APP-159).

**Phone test.** 07 smoke step 4 adds the avatar.
