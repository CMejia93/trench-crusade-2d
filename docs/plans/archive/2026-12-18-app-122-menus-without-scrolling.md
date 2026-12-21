# APP-122 to APP-125: menus that fit the screen with no scrolling (plan)

Written against commit cec55b4 (2026-12-18, Claude Code project, planning conversation). No code changed.

**Why.** Christian ran phone check APP-111 (07) on 2026-12-18 and it failed on every screen it covers (his screenshots, landscape and portrait, on a 1080 × 2340 phone, about 411 × 891 dp):
- **Main menu:** titles and notes cut off with "…" ("QUICKSTART RUL…", "Choose the scenario, the tabl…", the Quick match note clipped mid-line in portrait); the tiles do not line up (a large Quick match tile beside a column of two, then a row of two, then a row of three, all of different widths); in portrait the tiles stop at mid-screen and the lower third is empty.
- **Match setup** ("Play against the AI"): in landscape the left pane scrolls and its last scenario chip sits under the ready bar, the map preview is a small square in the middle; in portrait the four folding sections scroll, the table chips and faction chips scroll sideways (the faction list needs a long sideways swipe to find a faction), the folds react slowly, and the START bar is reached only after scrolling the open section.
- **Quick match:** in landscape the briefing runs below the screen and its Reroll and Start buttons are only reachable by scrolling; in portrait the same, with the buttons cut at the bottom edge.

**What Christian asked** (2026-12-18): no scrolling in any menu; combo boxes (drop-downs) instead of long chip rows; every screen fits the full screen in landscape and in portrait. On the main menu, "Play against the AI" is renamed **Skirmish**, and Skirmish and Quick match get the same weight as the other options, side by side, Skirmish always first.

**Items, lanes, models, sizes** (Active-time estimates, compared with APP-111's 26 m, APP-112's 12 m and APP-113's 23 m, all run on Opus):
| ID | Lane / model | Size | What |
|---|---|---|---|
| APP-122 | [CODE] [Sonnet] | 45 m-1 h | Main menu: one even grid of equal tiles filling the screen in both orientations, Skirmish then Quick match first, titles that shrink instead of cutting off; `FitText`; a fit test |
| APP-123 | [CODE] [Opus] | 1.5-2.5 h | Skirmish (the match setup): no scrolling in either orientation, every choice a drop-down (`ChoiceBox`), warbands picked by faction and list drop-downs, the map filling the free space, Start always on screen; the slow folds gone |
| APP-124 | [CODE] [Sonnet] | 45 m-1 h | Quick match: no scrolling, the map filling the free space, Reroll and Start always on screen |
| APP-125 | [CODE] [Sonnet] | 1-1.5 h | The other menu screens: no sideways chip rows left (Warband vs warband, Quickstart rules, Library, Options), Options as two panes in landscape |

APP-123 is [Opus]: it rebuilds the warband picker that the Builder's template picker also uses, and it has to meet a height budget in two orientations with no emulator in the cloud (01, "IDs and tags": a design choice in the layout, not a panel with clear steps). The other three are well-specified Compose work: [Sonnet].

**Order and locks.** APP-122, then APP-123 (⛓ waits for APP-122: uses its `FitText` and fit-test helper), then APP-124 (⛓ waits for APP-123: uses `ChoiceBox` and the map sizing), then APP-114 (amended below: ⛓ waits for APP-124, same file), then APP-125 (⛓ waits for APP-123: `ChoiceBox`), then APP-115 (amended below: ⛓ waits for APP-123: `ChoiceBox` and the picker it changes).

## Decisions taken (planner, 2026-12-18; Christian may overrule)
1. **"No scrolling" means the page never scrolls**, at 640 × 360 dp landscape and 360 × 640 dp portrait and anything larger (Christian's phone is about 891 × 411 / 411 × 891 dp). The open list of a drop-down may scroll inside itself, as any combo box does. Long content that is the screen's subject (the Builder's saved warbands, the text of the Quickstart rules, a book in the Library, the rows of one Options group taller than the screen) may scroll inside its own pane; the controls around it never do. Below 640 × 360 dp (a split screen, a very small phone) a page scroll comes back as a fallback, so nothing is ever unreachable.
2. **Chips only where every option fits on one line at the narrowest width** (two or three short options, such as Deployment: By hand / Automatic). Everything else is a `ChoiceBox`: a field showing its label and current value with ▾, opening a drop-down list. Never a sideways-scrolling chip row (`ChipRow(wrap = false)` goes away from the menu screens).
3. **Main menu: all eight tiles the same size and style**, in one even grid: Skirmish, Quick match, Warband builder, Warband vs warband, Odds calculator, Quickstart rules, Library, Options. Skirmish and Quick match are the first two, side by side, in every orientation. The gold "primary" tile and the small bottom row go. Reading of "same weight against the other options": the two play tiles no longer stand above the rest; they lead by position. If Christian wanted them larger than the rest but equal to each other, only `MenuModel`'s row weights change.
4. **Text never ends in "…" on a menu tile or a lobby control.** A title shrinks (down to 11 sp) and may take two lines; a note is worded to fit two lines (a catalog length test guards it, English and Spanish).
5. **"Skirmish" / "Escaramuza"** is the new name of the match setup screen and its tile (`ui.setup.title`). The prototype scenario now shown as "Skirmish (ducats taken)" would clash in the Skirmish screen's own scenario list, so its shown name becomes "Prototype (ducats taken)" / "Prototipo (ducados tomados)" (display only: its id `skirmish` and the saved setups that name it stay).
6. **Start is always on screen.** Landscape: ▶ Start sits at the right of the top bar (`ScreenTopBar` actions), with the reason it is off next to it when something is missing; portrait: a bottom bar that is part of the column, never drawn over content.
7. **The lobby's warband picker becomes two drop-downs** (Faction, then Warband) with a two-line summary of the chosen list under them (cost, model count, short lineup), instead of a column of cards. The template filters (size, style, sublist) leave the lobby: the Warband drop-down lists only lists that fit the format, your own first, then the templates grouped Elite / Horde with their sublist in the name. The filters stay in the Builder's template picker (APP-115).

## Today (cec55b4)
- `Menu.kt` (APP-111): `MenuModel.of` (tiles with `Kind.PRIMARY / NORMAL / SMALL`), `MenuScreen` (wide: `MenuHeader` 38% + tiles 62% in rows of 1 large + 2 stacked, 2, then 3 small at 48 dp; narrow: header, Quick match 96 dp, rows at 72 dp and 48 dp inside a `verticalScroll`), `MenuTile` (titles `maxLines = 2` with `TextOverflow.Ellipsis`, notes `maxLines` 2-3 with ellipsis, small tiles one line with ellipsis), `RematchCard` (52 dp, summary one line with ellipsis).
- `Setup.kt` (APP-113): `SetupLandscape` (match pane `verticalScroll`, table pane with `TableDropdown` and a preview `heightIn(max = maxHeight)`, warbands pane with You / AI chips and a scrolling `WarbandPicker`), `SetupPortrait` (four `FoldingSection`s in a `verticalScroll`, `TableChips` and `FactionFilter` as `ChipRow(false)`, i.e. sideways scroll), `ReadyBar`. `WarbandPicker` draws a `WarbandCard` for every list of the faction, and each card calls `Rosters_ok(data, r, format)` (a full `validate`) on every recomposition: with up to 48 templates a faction, opening a fold or switching You / AI validates them all again, which is the likely cause of the slow folds (to confirm with Options > Developer > Show timings before fixing).
- `QuickMatchUi.kt`: `QuickMatchScreen` is one `verticalScroll` column (about text, format chips, the "needs" note, the `Briefing`); `Briefing` puts the map at `heightIn(max = 220.dp)` beside the text in wide, full width above it in narrow, Reroll and Start at the end of the text.
- `ScreenFrame.kt` (APP-110): `ScreenFrame(title, onBack, actions)`, `ScreenTopBar` with an actions slot.
- `TableDropdown` and `FactionDropdown` (`Setup.kt`) are the two drop-downs that exist; both are `Chip` + `DropdownMenu`.
- Compose BOM 2024.12.01 (foundation 1.7): `BasicText`'s `autoSize` is not there yet (1.8), so shrinking text needs a small helper.
- Catalog: `ui.setup.title` "Play against the AI" / "Jugar contra la IA"; `ui.menu.setup.note`; `ui.menu.backToSetup` "the match setup"; names `skirmish` (`names.es.json`), `Scenario.SKIRMISH` name "Skirmish (ducats taken)".

## APP-122: main menu, one even grid that fills the screen
1. **`Fit.kt` (new, shared):** `FitText(text, maxSp, minSp = 11.sp, maxLines, ...)`: draws at `maxSp`, and while `onTextLayout` reports `hasVisualOverflow`, steps down 1 sp (draw withheld with `drawWithContent` until it fits, so there is no flicker) to `minSp`; at `minSp` it may still wrap to `maxLines`, never ellipsized. And `fun fitsWithoutScroll(w: Dp, h: Dp) = w >= 360.dp && h >= 360.dp && (w >= 640.dp || h >= 640.dp)` for decision 1's fallback.
2. **`MenuModel`:** one `Kind` for all tiles (drop `PRIMARY` and `SMALL`), order Skirmish (`play`), Quick match (`quick`), Warband builder, Warband vs warband, Odds calculator, Quickstart rules, Library, Options; each tile gets an icon, a title and a short note (the three that had none: "The core rules, step by step", "The rulebooks to read", "Language, prompts, camera"; Spanish to match, `docs/i18n-glossary-es.md`). `MenuModel.columns(wide: Boolean)` = 4 wide, 2 narrow.
3. **Wide layout** (`lobbyIsWide`): header panel 26% (title as `FitText` on at most two lines, Rules v1.1 and the version on one line, the update banner, the four figures at the bottom), tiles 74%: the Rematch card (when there is one) then a 4 × 2 grid whose rows share the height by weight, so the grid always fills to the bottom edge. Every tile: icon at the top left, title (`FitText`, 14 sp down to 11, two lines), note (11 sp, two lines). Gutters 8 dp everywhere so the edges line up.
4. **Narrow layout:** no `verticalScroll` (unless `!fitsWithoutScroll`): a compact header (title `FitText` on one line, Rules v1.1 · version on one line, the figures in a row, about 140 dp), the Rematch card, then a 2 × 4 grid filling the rest by weight (about 140 dp a tile on Christian's phone).
5. **Rematch card:** title and summary on two lines; the summary may wrap to a second line instead of "…" (the warband names are the long part); in the narrow layout the card takes 64 dp.
6. **Skirmish:** `ui.setup.title` → "Skirmish" / "Escaramuza"; `ui.menu.setup.note` → "Choose the scenario, table and warbands" (es to match); `ui.menu.backToSetup` → "Skirmish" (the Builder's "Back to …"); the prototype scenario's shown name per decision 5 (`Scenario.SKIRMISH` name, `names.es.json` `skirmish`; check `ScenarioBriefTest`, the log and any test naming it with `tools/grep.sh "Skirmish (ducats"`). Update the text that says "Match setup" in 07's smoke check and APP-111 test, and in the app's own Quickstart text if it names it (`tools/grep.sh -n "Match setup\|match setup"`).
7. **Catalog budget test** (in `MenuModelTest`): every menu tile's title is at most 22 characters and every note at most 44, in English and Spanish, so a two-line note fits the narrowest tile at 11 sp.
8. **Fit test** (new `MenuFitTest`, Robolectric, as `OptionsTest`): compose `MenuScreen` at `@Config(qualifiers = "w891dp-h411dp-land")`, `"w640dp-h360dp-land"`, `"w411dp-h891dp"` and `"w360dp-h640dp"`: no node has a scroll action (`hasScrollAction()` count 0), every tile is displayed and lies inside the root's bounds, and the grid's last row reaches within 16 dp of the bottom. Write the bounds check as a helper (`assertAllInside(root)`) in the test sources so APP-123, APP-124 and APP-125 reuse it.
9. **07:** replace the failed test APP-111 with **APP-122: the menus fit the phone's screen** (the planner leaves the old one for this thread to replace, since it failed): landscape and portrait, the menu fills the screen with eight equal tiles, Skirmish then Quick match first, nothing cut off or scrolling; steps for Skirmish and Quick match are added by APP-123 and APP-124. Smoke step 2's "Main menu > Quick match tile" stays.
Tests: app compile, app tests (`MenuModelTest`, `MenuFitTest`, `SmokeTest`, `NoHardcodedUiTextTest`), the engine text classes `quicktest.py` picks (catalog and the scenario name). No slow classes (no engine logic changes; the scenario's shown name only).

## APP-123: Skirmish fits the screen, drop-downs instead of chip rows
1. **Measure first.** With Show timings on, note how long opening the Your warband fold takes on the emulator or by a timing log around `WarbandPicker` (one line in the session's Result). Then cache legality: `SetupState.legalFor(name, format)` memoised per format (cleared when the pool changes), used by the picker; no `validate` during recomposition.
2. **`ChoiceBox` (in `Fit.kt`):** `ChoiceBox(label, value, options: List<Choice<T>>, onPick, enabled, modifier)`: a 48 dp field (`panel`), the label small above or before the value, the value as `FitText`, ▾; opens an `ExposedDropdownMenu`-style `DropdownMenu` of `Choice(value, text, note?, enabled, reason?)`, a disabled option greyed with its reason (as `TableDropdown` does now). `TableDropdown` and `FactionDropdown` become `ChoiceBox` uses.
3. **Landscape** (no scroll at 640 × 360 dp and up):
   - top bar: ← Skirmish … then, as actions, the missing-item note in amber (tapping it opens that drop-down) and ▶ Start (filled gold, off until ready). `ReadyBar` goes in landscape; the picks are visible in the fields themselves.
   - left pane (about 30%, at most 300 dp): Scenario `ChoiceBox` (full width), the scenario brief as one line with ⓘ for the full brief in a dialog; Format and AI style side by side; Deployment and Your edge side by side (`ChoiceBox`, or chips where decision 2 allows); Table `ChoiceBox` (full width, ★ tables first, misfits greyed with the reason). Each row 48 dp, 6 dp gaps: about 230 dp of the 290 dp left under the top bar.
   - middle pane: the map preview filling the pane's height (`matchHeightConstraintsFirst`), with the table's name and ⓘ About under it on one line; the scenario's advice (⚠) in that line's tooltip or the About dialog.
   - right pane (about 32%): You block (Faction | Warband drop-downs, the two-line summary, ✎ Builder), ⇄ swap, AI block (the same, with "🎲 Random, any faction" and "🎲 Random <faction>" at the top of its Warband drop-down). No You / AI tabs: both are visible at once.
4. **Portrait** (no scroll at 360 × 640 dp and up): one column with no folding: Scenario (full), Format | AI style, Deployment | Edge, Table (full), then the map preview with weight 1 (it takes all the height left, about 330 dp on Christian's phone), then You (Faction | Warband) and AI (Faction | Warband) with ⇄ between them and their one-line summaries, then the bottom bar: the missing-item note or the one-line summary, and ▶ Start. The scenario brief is behind ⓘ next to the Scenario field. `FoldingSection`, `SetupSection`, `firstOpenSection` and the portrait `TableChips` go; the "first incomplete side" rule becomes: the missing-item note opens that side's Warband drop-down.
5. **The warband summary** (`WarbandSummary(r, format)`): "<cost> ducats · <n> models" and a lineup line (`lineupOf`, as many names as fit, then "+N"); a tap on it opens the existing warband info (or the Builder for your own list). Nothing ellipsized mid-word: the lineup drops whole names.
6. **Below the minimum size** (`!fitsWithoutScroll`): the same layouts inside a `verticalScroll`, as the fallback.
7. Remembered setup (`SetupPick`), Random opponent, swap, Rematch: unchanged; `SetupStateTest` keeps passing (drop its `firstOpenSection` case with the function).
Tests: app compile; app tests; a new `SetupFitTest` (Robolectric, the four qualifiers of APP-122: no scroll action, Start, every field and the map inside the root, the map at least 40% of the content height in portrait and in landscape); a `ChoiceBox` test (open, pick, a disabled option with its reason cannot be picked); `SetupStateTest` for `legalFor` (cached, refreshed when the format changes). Engine: none changed. 07: add to APP-122 the Skirmish steps (landscape and portrait: everything on one screen, the map large, each field opens a drop-down, the faction drop-down lists every faction with no sideways swiping, Start always visible; open the warband drop-downs repeatedly: they open at once).

## APP-124: Quick match fits the screen
1. **No scroll:** `QuickMatchScreen` drops its `verticalScroll` (fallback as APP-123 step 6).
2. **Landscape:** top bar: ← Quick match … ↻ Reroll and ▶ Start as actions (Start off until a match is rolled). Left pane (about 30%): Format `ChoiceBox` (the formats with fewer than two lists greyed with "needs N, you have M" as the reason), the about text (two lines), the Builder button when a format lacks lists. Right: the briefing panel filling the rest: the map filling its height on the left, the text on the right (scenario, ★ table, You, AI, the edge and AI style line), each line `FitText` on one line; the table's scene text behind ⓘ.
3. **Portrait:** Format `ChoiceBox` and the about text on top, then the briefing: the map with weight 1, the text lines under it, then a bottom bar with ↻ Reroll and ▶ Start side by side.
4. **Not rolled yet** (no format with two lists): the map area shows the "needs" note and the Builder button in its place; no empty panel.
Tests: app tests; `QuickMatchFitTest` (the four qualifiers: no scroll action; Reroll, Start and the map inside the root once rolled). 07: add the Quick match steps to APP-122 (landscape and portrait: no scrolling, the map large, Reroll and Start visible without moving anything).

## APP-125: the other menu screens, no sideways chip rows
1. **Warband vs warband** (`MainActivity.kt` ~239-280): its two style chip rows (`ChipRow(false)`) become `ChoiceBox`es, its warband pickers use APP-123's Faction | Warband drop-downs, and its landscape panes drop their page scroll where the content fits (the results list may scroll inside its pane, decision 1).
2. **Quickstart rules** (`Guide.kt` ~71: the section chips) and **Library** (`Library.kt` ~94: the group filter chips and the find field in one sideways row): the sections become a `ChoiceBox` ("Section: …"); the Library's groups become a `ChoiceBox` ("Group: …") beside the find field, both on one line that fits (decision 2); the text and the book list scroll as content.
3. **Options:** in landscape two panes: the group names on the left (one tap opens a group, the open one highlighted, no folding), the open group's rows on the right; `ChoiceRow` (`Options.kt` ~76-83, a sideways-scrolling row of chips under each setting with several values: speed, language, defaults) becomes a `ChoiceBox` for every setting whose chips do not fit one line at the narrowest pane width (decision 2). A group taller than the pane scrolls inside its pane only. Portrait keeps the folding groups (one open at a time, the others closing), with the open group's rows inside a pane that fills the rest of the screen. Check with Show timings that a fold opens at once; if it does not, find the slow row the same way as APP-123 step 1.
Tests: app tests (`OptionsTest` updated for the landscape panes), a fit test per screen at the four qualifiers (no page scroll action outside the named content panes). 07: add one line to APP-122: Warband vs warband, Quickstart rules, Library and Options show no sideways-scrolling rows.

## Effect on APP-114 and APP-115 (amendments written in `docs/plans/archive/2026-12-18-app-110-menus-and-lobby.md`)
- **APP-114:** step 2 (the wide two-pane layout without scrolling) moves to APP-124 and is dropped from APP-114. Step 3's lineups are shown by a tap on each warband line (a small dialog), not as extra lines, so the briefing still fits. Step 4's "Keep my warband" switch sits under the Format field (both layouts). Step 5's Customise is a third top-bar action in landscape and a third button in the portrait bottom bar, opening Skirmish. Its lock on APP-113 (done) goes; it waits for APP-124 (same file and layout).
- **APP-115:** the template picker (step 6) uses `ChoiceBox`es for faction, size, style and sublist instead of chip rows (decision 2); the sort chip row (step 3) becomes a `ChoiceBox` "Sort: Faction / Name / Cost". The list of saved warbands and the grid of templates scroll as content (decision 1). Its lock on APP-110 (done) goes; it waits for APP-123 (`ChoiceBox`, and the picker and `WarbandCard` uses it changes).

## Not in this plan
- The warband editor (`WarbandEditor`) and the in-match screens.
- A Compose BOM upgrade for `autoSize` (one helper does the job; an upgrade can replace `FitText` later).

## Amendment (2026-12-18, code, Christian's message)
The prototype scenario "Skirmish (ducats taken)" is shown as **Elimination** / **Eliminación** (not "Prototype", decision 5): Christian asked for this name on 2026-12-18. Id `skirmish` unchanged. The Spanish title of the Odds calculator tile is now "Calculadora de azar" (the old one was over the 22-character budget).

## Amendment (2026-12-18, SCENARIOS-4)
Christian asked on 2026-12-18 (after phone checks APP-111 to APP-113) that the prototype scenario be renamed **Elimination**. Decision 5 and step 6 no longer hold for its shown name: it is "Elimination" / "Eliminación", not "Prototype (ducats taken)" / "Prototipo (ducados tomados)" (the id `skirmish` stays). APP-122 shipped that name (amendment above). SCENARIOS-4 (backlog) gives the scenario Victory Points and Glorious Deeds (`docs/plans/2026-12-18-scenarios-4-glorious-deeds-for-every-scenario.md`). Every later mention of "Prototype" in this plan (APP-123 to APP-125) means Elimination. APP-123's scenario brief keeps its "Glorious Deeds" line, which APP-126 (backlog) later turns into a link to a deeds table.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). APP-125 has no session yet.
- **Wait:** APP-123 is done (08), so APP-125's ⛓ on it (its `ChoiceBox`) is gone from 03. `ChoiceBox` is in `Fit.kt`.
- **Execution log:** the "Started … Resolved … (APP-122)" line stood under APP-125's empty table; it is moved under APP-122's table, where it belongs. APP-125 has no session.

## Execution log

### APP-122
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Sonnet) | 2026-12-18T12:00:22+00:00 | 2026-12-18T12:40:00+00:00 | 40m | PR 13 | done (Sonnet); stale check: small drift; the cloud has no Android SDK and cannot fetch the Android plugin, so the app compile and app tests ran only in CI (one compile fix pushed after the first CI run: `4 * 104.dp` to `104.dp * 4`; run 50291228825) |

Started 2026-12-18T12:00:22+00:00 · Resolved 2026-12-18T12:40:00+00:00 (APP-122) · Elapsed 40m · Active 40m

### APP-123
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Opus) | 2026-12-18T12:18:28+00:00 | 2026-12-18T12:43:00+00:00 | 25m | PR 17 (628745a) | done; stale check: small drift (APP-122's own changes only); step 1 measured on the JVM only (no device or emulator in the cloud): `Rosters.validate` takes about 0.5 ms a list warm, so a 48-template faction cost about 25 ms (several times that on a phone) on every recomposition before the cache; app compile and app tests ran in CI only (run 50296079931, green on the first run) |

Started 2026-12-18T12:18:28+00:00 · Resolved 2026-12-18T12:43:00+00:00 (APP-123) · Elapsed 25m · Active 25m

### APP-124
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Sonnet) | 2026-12-18T12:51:00+00:00 | 2026-12-18T13:00:00+00:00 | 9m | PR 19 | done (Sonnet); stale check: small drift; app compile and app tests ran in CI only (run 50299090212, green on the first run) |

Started 2026-12-18T12:51:00+00:00 · Resolved 2026-12-18T13:00:00+00:00 (APP-124) · Elapsed 9m · Active 9m

### APP-125
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Opus, secondary account) | 2026-12-20T22:13:30-05:00 | 2026-12-20T22:21:00-05:00 | 8m | 2dadfc9 (committed) | wait: the main account's merge of RULES-18, APP-163, APP-164, APP-167 and the APP-118 stack; stale check: small drift (Options.kt grew by APP-132/135 rows; built on the APP-118 stack, where Fit.kt is in commonMain) |
| 2 (cloud, Opus, secondary account) | 2026-12-20T22:46:40-05:00 | 2026-12-20T22:52:00-05:00 | 5m | 2dadfc9 | done (Opus, tagged Sonnet); rebased onto the merged main with no conflict; app compile passed on the PC (watcher, JDK 21); app tests run in CI only (no GitHub access from this account to watch it) |

Started 2026-12-20T22:13:30-05:00 · Resolved 2026-12-20T22:52:00-05:00 (APP-125) · Elapsed 39m · Active 13m

## Outcome (2026-12-18) APP-122
**Intent.** Christian's phone check APP-111 failed: the menu tiles were uneven and their text cut off. The main menu becomes one even grid of equal tiles that fills the screen with no scrolling, Skirmish and Quick match first.

**Applied solution.** `Fit.kt` (new): `FitText` (14 sp down to 11 sp, up to two lines, never "…") and `fitsWithoutScroll(w, h)`. `Menu.kt`: one `Tile` type (the `Kind` enum is gone), order Skirmish, Quick match, Warband builder, Warband vs warband, Odds calculator, Quickstart rules, Library, Options, each with a note; `MenuModel.columns(wide)`; wide = header 26% plus Rematch card and a 4 x 2 grid, narrow = compact header, Rematch card (64 dp) and a 2 x 4 grid; both fill the height by weight and fall back to a page scroll below `fitsWithoutScroll`. Catalog: `ui.setup.title` Skirmish / Escaramuza, three new tile notes, shorter notes and a shorter Spanish Odds calculator title ("Calculadora de azar") to meet the 22 / 44 character budget. Tests: `MenuModelTest` (order, text budget in both languages), `MenuFitTest` (four sizes: no scroll, every tile inside the screen, grid within 16 dp of the bottom) and the shared helpers `assertNoScroll` / `assertAllInside` in `FitAssert.kt`. 07: APP-111 replaced by APP-122.

**Differences from the plan.** Decision 5: the old "Skirmish (ducats taken)" scenario is shown as **Elimination / Eliminación** (Christian's request of 2026-12-18), not "Prototype"; `Scenario.SKIRMISH` name and `names.es.json` `skirmish`, id unchanged (the planner's SCENARIOS-4 may touch it further). `ui.menu.backToSetup` is "Skirmish" / "Escaramuza". Nothing could be measured on a device or emulator; CI ran the app tests (green).

**Left out.** A title made of one very long word could break mid-word in a narrow tile without `FitText` noticing (it only shrinks on visual overflow); no tile title is that long today.

**Phone test.** 07 APP-122.

## Outcome (2026-12-18) APP-123
**Intent.** Christian's phone check APP-111 showed the match setup scrolling in both orientations, with sideways chip rows, a small map, Start only reachable by scrolling, and slow folds. Skirmish now fits the screen with no scrolling, every choice a drop-down.

**Applied solution.** `Fit.kt`: `Choice` and `ChoiceBox` (a 48 dp field, small label, value as `FitText` on up to two lines, ▾, a `DropdownMenu` whose options can carry a note, a group heading, or be disabled with a reason; the caller can open it). `Setup.kt`: landscape = match pane (Scenario with ⓘ brief, the brief's first line, Format | AI style, Deployment | Edge, Table), the map filling the middle pane (ⓘ, or ⚠ when the scenario has advice, on its corner opens About this table), and both sides at once (You header with ✎ Builder, AI header with ⇄ Swap, Faction | Warband, a two-line summary whose tap shows the whole warband); ▶ Start and the missing-item note in the top bar. Portrait = Scenario | ⓘ | Table, Format | AI style, Deployment | Edge, the map with weight 1, You and AI rows (Faction labelled You / AI, Warband labelled with its cost and size, ✎ or ⇄ at the end), and a bottom bar with the note or "<yours> vs <theirs>" and ▶ Start. The missing-item note opens that side's Warband drop-down (its Faction drop-down while none is chosen). `SetupState`: `problemOf` / `legalFor` cache legality per warband and format, `summaryOf` caches the cost line, `listsOf` and `warbandChoices` build the Warband drop-down (your lists first, then templates Elite before Horde with their sublist, illegal ones greyed with "✖ <reason>", the AI's starting with the two random draws), `pickFaction`, and `swap` carries the shown factions. Removed: the folds (`FoldingSection`, `SetupSection`, `firstOpenSection`), the chip rows, `ReadyBar`, `TableDropdown`, `RandomCard`, the You / AI tabs. Below `fitsWithoutScroll` the page scrolls at the minimum size as the fallback. Catalog: `ui.setup.brief`, `.faction`, `.format`, `.group.own`, `.random.pool`, `.versus`, `.warband` added; ten keys no longer shown removed. Tests: `SetupFitTest` (four sizes: no scroll action, every node inside the screen, Start and the fields shown, the map at least 40% of the height under the top bar), `ChoiceBoxTest`, `SetupStateTest` (cache, drop-down contents, faction picks and swap, lineup). Commit 628745a, PR 17.

**Differences from the plan.** Decision 2: Deployment and Edge are drop-downs too, as their chips do not fit a half-width column at 360 dp. Portrait puts Scenario and Table on one row (with Format | AI style and Deployment | Edge) so the map keeps over 40% of the height at 360 × 640 dp; the brief is behind ⓘ and the table's notes behind the ⓘ on the map in both layouts (no name line under the map, the Table field names it). Portrait shows the cost and size as the Warband field's label instead of a separate line, so a tap on the summary (the whole warband) is landscape only. `WarbandPicker` stays for Warband vs warband (APP-125 replaces it there), without its random cards. The legality cache is not cleared on a pool change because the pool is fixed for the life of the screen's state. Step 1's measurement was on the JVM, not the phone.

**Left out.** Nothing from the plan; the open speed of the drop-downs on the phone is checked by 07 APP-122 step 6.

**Phone test.** 07 APP-122 (steps 4 to 6 added).

## Outcome (2026-12-18) APP-124
**Intent.** Quick match scrolled, with a sideways chip row, a small map, and Reroll and Start at the end of the text. It now fits the screen with the table large and Reroll and Start always visible.

**Applied solution.** `QuickMatchUi.kt`: landscape = Reroll and Start in the top bar, a left pane (30%) with the Format `ChoiceBox` (formats with fewer than two lists greyed with the "needs N, you have M" reason), the about text and the Builder button when a format lacks lists, and a briefing panel (70%) with the table filling its height and the text beside it; portrait = Format and about text, the table with weight 1, the text lines, and a bottom bar with Reroll and Start side by side. Text lines are `FitText`; the table's scene text is behind an ⓘ on the map. Not rolled: the table's place shows a Roll button, or the "needs" note and Builder button. Below `fitsWithoutScroll` a page scroll is the fallback. Test: `QuickMatchFitTest` (four sizes: no scroll, everything inside the screen, Reroll, Start and Format shown, table at least 35% of the height under the top bar). PR 19.

**Differences from the plan.** Reroll doubles as the first roll (enabled whenever the format has two lists); Start is off until a match is rolled. The edge line and the You / AI lines may take two or three lines at the smallest size instead of one. Nothing measured on a device.

**Left out.** Nothing.

**Phone test.** 07 APP-122 (steps 7 and 8 added).

## Outcome (2026-12-20) APP-125
**Intent.** After APP-122 to APP-124 the other menu screens still had sideways-scrolling chip rows and page scrolls (Christian's phone check APP-111). Warband vs warband, Quickstart rules, Library and Options now fit the screen with drop-downs instead of chip rows, and Options shows two panes in landscape.

**Applied solution.** `Versus.kt` (new; `SimScreen` moved out of `MainActivity.kt`): `VersusState` (per side: Faction then Warband drop-downs as in Skirmish, your lists first then templates Elite before Horde, illegal lists greyed with the reason, legality and costs cached per list and format, the side's AI style); landscape = Scenario, Format, Games and ▶ Run on the left, the results in the middle, both sides on the right; portrait = one column with the results pane taking the height left; only the results pane scrolls; a tap on a side's heading shows its list. `Guide.kt`: a Section `ChoiceBox`. `Library.kt`: a Group `ChoiceBox` beside the find field. `Options.kt`: `OptionGroups` keeps one group open (Language at first); landscape = the nine group names on the left (they share the height, at most 48 dp each) and the open group's rows on the right; portrait = folding headers, one open at a time, its rows in a pane filling the rest; `ChoiceRow` is now the setting's title and note with a 140 dp `ChoiceBox` beside it (every former chip row: language, charge wrap, Mortal Suffering, followed shot, see-through, effect icons, speed, end pause, and the three defaults). Removed as unused: `WarbandPicker`, `FactionFilter`, `FactionDropdown`, `TemplateFilterChips`, `ChipRow`, `Rosters_ok`. Texts: `ui.guide.section`, `ui.library.group` (en, es). Tests: `MenuScreensFitTest` (the four screens at the four sizes of APP-122: no scroll outside the named content panes, every node inside the screen; the Versus pick flow), `OptionsTest` (one group at a time in portrait, two panes in landscape with a drop-down that saves), `assertNoScrollExcept` in `FitAssert.kt`. Commit 2dadfc9.

**Differences from the plan.** Every setting with several values became a drop-down, also the two-value See-through row, so all rows look alike. At 640 × 360 dp the nine Options tabs are about 29 dp tall each (35 dp on Christian's phone), under the 48 dp touch target, to keep the left pane from scrolling. The app tests ran only in CI; nothing was checked on a device.

**Left out.** Nothing from the plan.

**Phone test.** 07 APP-122 (step 10 added).

