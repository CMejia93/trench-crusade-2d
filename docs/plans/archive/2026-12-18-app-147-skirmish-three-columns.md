# APP-147: Skirmish in three columns (landscape), and drop-down lists that stay on the screen

Written against 3941909 (main, 2026-12-18). Size: 1-1.5 h. Lane and model: [CODE] [Sonnet] (one screen's layout and one helper, every step specified; no rules, engine or books).

## Why
Christian's phone check APP-122 step 4 (Skirmish in landscape, APP-123 (done, 08)) failed on build 0.2.534 (2026-12-18): everything fits, but an opened drop-down list is cut off at the bottom of the screen. In the same message he asked for a new landscape layout:

> SKIRMISH TITLE CENTERED AT CENTER TOP EDGE
> 3 columns
> left 40%: player warbands (only show warband value and model count); BUTTON LINK TO WARBAND BUILDER
> center 40%: SCENARIO CHOICE; TABLE; MAP PREVIEW; START GAME BUTTON
> RIGHT 20%: FORMAT; DEPLOYMENT; YOUR EDGE; AI STYLE

His portrait check (APP-122 step 5) had not been reported when this plan was written.

## Readings taken by the planner (Christian may overrule before it runs)
1. **"Player warbands" means both sides**, You and AI: the AI's warband is chosen nowhere else in his list. Each side keeps its Faction | Warband drop-downs; under them only "<cost> ducats · <n> models" (`summaryOf`), no lineup line.
2. **The order inside each column is his, top to bottom.** Scenario and Table are stacked (not side by side); the budget below shows the map still gets over 40% of the height.
3. **The scenario brief** (the first brief line under Scenario today) leaves the landscape screen; it stays behind the ⓘ next to the Scenario field, as portrait already has it.
4. **The missing-item note** ("Choose your warband", amber, a tap opens that drop-down) sits to the left of ▶ Start, in the Start row at the bottom of the centre column. The top bar keeps only ← and the centred title.
5. **Swap (⇄)** stays in the AI header. The ✎ Builder link in the You header goes (`ui.setup.builderShort` stays for portrait's ✎): the full-width Warband builder button at the bottom of the left column replaces it.

## Why the lists are cut off (cause, from the code)
`ChoiceBox` (`app/.../Fit.kt` ~86-134) opens a Material 3 `DropdownMenu` with no height limit. Material 3 (BOM 2024.12.01) places a menu so it keeps a 48 dp margin from the top and bottom of the window; when the list is taller than the window less those margins, no position fits and it falls back to one that runs past the bottom edge. The list scrolls inside itself only up to the height it was given, so the last options are off the screen and cannot be reached. In landscape (about 411 dp tall, less the status bar) that is any list over about six rows: the Faction list (11 factions), the Warband list (your lists plus up to about 48 templates), Table, and AI style (each option has a note line).

**Portrait is affected too, less often:** the screen is about twice as tall, so short lists fit, but a Warband list with many templates is taller than the screen there as well. The fix below is in `ChoiceBox` itself, so it covers both orientations and every other user of it (Quick match's Format, and APP-115 and APP-125 (backlog) later). The portrait layout itself does not change in this item.

## Steps
1. **Drop-down height (`Fit.kt`, `ChoiceBox`).** Give the `DropdownMenu` `Modifier.heightIn(max = …)`: the window height (`LocalConfiguration.current.screenHeightDp`, or `LocalWindowInfo.current.containerSize` if that is what the BOM offers without an opt-in) less the system bar insets (`WindowInsets.systemBars`, top + bottom) less 2 × 48 dp (Material's menu margin) less 8 dp, and at least 144 dp. A list taller than that scrolls inside the menu, which then always fits above or below its field. Pass the menu a `rememberScrollState()` and, when it opens, scroll so the selected option is in view (a long Warband list opens at the current pick, not at the top). Update the KDoc ("the open list may scroll inside itself, the screen never does" becomes true). `FactionDropdown` (`Setup.kt` ~671, used by `WarbandPicker` for Warband vs warband) and Library's menu (`Library.kt` ~105, four rows) are left as they are: APP-125 (backlog) replaces the first with `ChoiceBox`, the second is short.
2. **Centred title (`ScreenFrame.kt`).** `ScreenTopBar` (and `ScreenFrame`) get `centerTitle: Boolean = false`. When true the title is centred on the whole bar width (a `Box` with ← at the start, the actions at the end, and the title `Alignment.Center` with horizontal padding of 56 dp so it never runs under ← or the actions), still one line, `FitText`-free as today. Every other screen keeps its left title.
3. **Landscape layout (`Setup.kt`, `SetupLandscape`).** `SetupScreen` passes `centerTitle = wide` and no top-bar actions in landscape (`TopBarStart` goes). The body is one `Row` with 8 dp padding and 8 dp gaps, columns by weight 0.4 / 0.4 / 0.2, each `fillMaxHeight` with 6 dp gaps:
   - **Left (0.4): warbands.** `SideBlock` for You, then for AI: the header row (Label You, or Label AI with ⇄ Swap at the end; no ✎ in the You header), Faction | Warband `ChoiceBox`es side by side, then one line "<cost> ducats · <n> models" (`summaryOf`, gold, crimson when illegal; the AI's random pool line when Random is on). A tap on that line still shows the whole warband (the existing dialog). Then a `Spacer(weight 1)` and the Warband builder button (`TacticalButton("✎ " + Tr.t("ui.menu.builder"), filled = false)`, "✎ Warband builder", full width, 48 dp), which saves the choices and opens the Builder as ✎ does today. The lineup line (`lineupNames` / `lineupShort` in the landscape summary) is no longer shown; keep the functions while `SetupStateTest` uses them, otherwise remove them and their test case.
   - **Centre (0.4): the match.** Scenario `ChoiceBox` with ⓘ (`ScenarioInfo`) on its right; Table `ChoiceBox` full width; `MapPane` with weight 1 (as large as what is left, the ⓘ / ⚠ About-this-table button on its corner unchanged); the Start row: the missing-item note (amber `FitText`, two lines at most, weight 1, a tap opens that side's drop-down as `open.side` does) and ▶ Start (`TacticalButton`, off until ready). With nothing missing the row shows ▶ Start alone at the right (or centred: whichever reads better at 640 dp; note which in the Outcome).
   - **Right (0.2): the options.** Format, Deployment, Your edge, AI style, each a full-width `ChoiceBox`, in that order, top-aligned.
4. **Height and width budget** (check it holds; the numbers use the APP-122 test sizes, a 48 dp top bar and 8 dp padding):
   - 891 × 411 dp: 347 dp of body. Centre: 48 + 48 + 48 (Start row) + 3 × 6 = 162, so the map gets about 185 dp, 51% of the height under the top bar. Left: 2 × (40 + 4 + 48 + 4 + 15) + 6 + 48 = 276. Right: 4 × 48 + 3 × 6 = 210.
   - 640 × 360 dp: 296 dp of body; the map about 134 dp (43%); left 276; right 210. The right column is about 120 dp wide inside its padding: `ChoiceBox` labels and values already shrink (`FitText`, down to 8 sp / 10 sp, two lines); check that "Despliegue", "Tu borde" and the longest AI style name in Spanish read in full there. If one does not, shorten that catalog string (both languages keep the 22-character budget of APP-122) rather than widen the column.
   - If the left column does not fit at 640 × 360 (its summary lines growing), drop the header row's height from 40 to 32 dp before anything else.
5. **Below the minimum size** (`!fitsWithoutScroll`): the same layout inside the page scroll at the minimum height, as now (`SetupScreen` body, `312.dp` in landscape); keep it.
6. **Portrait:** no layout change (decision of this plan: Christian asked only for landscape, and his portrait check is still out). It gets step 1's drop-down fix. If his portrait check comes back with layout problems, that is a new finding.

## Tests
- `ChoiceBoxTest`: a new case at `@Config(qualifiers = "w891dp-h411dp-land")`: a `ChoiceBox` with 40 options near the bottom of the screen; open it; the popup (`isPopup()`) lies wholly inside the window (top ≥ 0, bottom ≤ the root's height), and the last option can be scrolled to and picked (`performScrollToNode`, then click, then `onPick` got it). A second case with the 40th option selected: on opening, it is shown without scrolling.
- `SetupFitTest`: the two landscape sizes now also check the columns: the Warband builder button and both sides' Warband fields left of the Scenario field; Format, Deployment, Your edge and AI style right of the map; ▶ Start inside the centre column, below the map; the title's centre within 8 dp of the screen's horizontal centre; the map still at least 40% of the height under the top bar. Portrait cases unchanged. Give the new nodes test tags where a text match is ambiguous (`setup.builder`, `setup.start`).
- A Setup drop-down check in `SetupFitTest` (landscape phone): open the You Faction drop-down and the AI Warband drop-down; each popup inside the window.
- `NoHardcodedUiTextTest` and `LanguageTest` keep passing (any new string goes in both catalogs).
- App compile and app tests (in CI for a cloud thread, as APP-123 did). Engine: nothing changed, so no slow classes.

## 07
Rewrite APP-122 step 4 for the new layout: "Open Skirmish in landscape. Expect: the title Skirmish centred at the top; three columns with no scrolling: on the left You and AI (Faction and Warband drop-downs, each with only its cost in ducats and model count under it) and a Warband builder button at the bottom; in the middle Scenario, Table, the map, and ▶ Start at the bottom (an amber note beside it names what is missing; tapping it opens that drop-down); on the right Format, Deployment, Your edge and AI style." Add a step after it: "Open every drop-down, including a Warband list with many templates, in landscape and then in portrait. Expect: each list stays on the screen; a long one scrolls inside itself and opens at the current pick; the last entry can be reached and picked." Step 5 (portrait) unchanged.

## Not in this plan
- The portrait layout (step 6).
- Warband vs warband's `FactionDropdown` and its chip rows (APP-125 (backlog)).
- A Compose BOM upgrade (newer Material 3 menus size themselves differently; the explicit cap keeps working either way).

## Amendment (2026-12-19, code)
Two changes Christian asked for on 2026-12-19 after his phone checks of 0.2.534, folded into this item by the coordinator's request:
- **Portrait (APP-122 step 5 failed):** "favor vertical scrolling, put start match button at top and use only one main column that can be subdivided". This replaces step 6 ("Portrait: no layout change"): ▶ Start (with the missing-item note, or "A vs B" once nothing is missing) is pinned under the title, then one column scrolls: You and AI (the same `SideBlock` as landscape), the Warband builder button, Scenario with ⓘ, Table, the map as wide as the screen (at most 560 dp tall), Format | AI style, Deployment | Your edge. The warbands come first so the missing-item note always opens a drop-down that is on the screen. Portrait no longer has a no-scroll fallback; `SetupFitTest`'s portrait cases check Start pinned and every field reachable by scrolling instead of the 40% map.
- **Quick match (APP-122 steps 7 and 8 passed):** "make quick match title centered and in landscape move buttons for reroll and start under the match format, stacked". `QuickMatchScreen` uses `centerTitle = true`; in landscape ↻ Reroll and ▶ Start leave the top bar and sit full width under the Format drop-down.
- With both screens centred, Skirmish centres its title in portrait too (step 2 said landscape only).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T00:51:33+00:00 | 2026-12-19T01:12:58+00:00 | 22m | 3bf7970, ea2b54e, 1b3d2e7 (PR 48) | done (Opus, tagged Sonnet); amended |

Started 2026-12-19T00:51:33+00:00 · Resolved 2026-12-19T01:12:58+00:00 · Elapsed 22m · Active 22m

## Outcome (2026-12-19)
**Intent.** Christian's phone checks of 0.2.534 found the Skirmish drop-downs cut off at the bottom of the screen; he asked for a three-column landscape Skirmish under a centred title, then (amendment) a portrait Skirmish in one scrolling column with Start at the top, and a centred Quick match title with Reroll and Start stacked under Format in landscape.

**Applied solution** (PR 48; 3bf7970, ea2b54e, 1b3d2e7):
- `Fit.kt`: `ChoiceBox` caps its `DropdownMenu` with `heightIn(max = menuMaxHeight())`: the window's visible frame (`View.getWindowVisibleDisplayFrame`, the frame Material places menus in, so no separate inset sum) less 48 + 48 + 8 dp, at least 144 dp. It passes its own `ScrollState` and scrolls to the selected option (one row of context above it) once it is laid out.
- `ScreenFrame.kt`: `centerTitle` on `ScreenFrame` and `ScreenTopBar` (title centred on the bar, 56 dp clear of each edge, tag `screen.title`).
- `Setup.kt`: landscape is three weighted columns 0.4 / 0.4 / 0.2 as planned; `TopBarStart` became `StartRow` at the bottom of the centre column (▶ Start at the right; with nothing missing it stands alone at the right). Portrait as the amendment says; `SideRow` and `BottomBar` are gone. The lineup line and `lineupShort` / `lineupNames` (and their `SetupStateTest` case) were removed; `ui.setup.builderShort` left both catalogs.
- `QuickMatchUi.kt`: centred title, Reroll and Start stacked under Format in landscape (portrait keeps its bottom bar).
- Tests: `ChoiceBoxTest` (two landscape cases: a 40-option list's popup is no taller than the window less 96 dp, its last option scrolls into view and is picked; with the 40th selected it opens showing it), `SetupFitTest` (landscape columns, centred title, map ≥ 40%; portrait Start pinned and every field reachable; the You Faction and AI Warband lists fit), `QuickMatchFitTest` (centred title; landscape buttons stacked under Format, left of the table). Run in CI (no Android SDK in the cloud session): app tests 121 passed, quick engine suite green, run 50422375935.
- Differences: the popup check measures its height against the window rather than its position (Robolectric does not place popup windows); the 640 dp Spanish labels of the right column were not checked on a device (they shrink with `FitText`; phone step 4 covers it).

**Left out.** Nothing.

**Phone test.** 07 "APP-122: the menus fit the phone's screen": steps 4, 5 and 8 rewritten, new step 6 (every drop-down in both orientations), the rest renumbered.
