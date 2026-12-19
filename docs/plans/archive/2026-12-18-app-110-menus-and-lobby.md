# APP-110 to APP-115: menus and lobby screens, UI/UX pass (plan)

Written against commit 5bb2c2b (2026-12-18, Claude Code project, planning conversation). No code changed.

Christian asked (2026-12-18) for UI/UX improvements to the app's menus and the lobby (match setup) screens. The Match screen review (APP-80 to APP-102) covers the in-match screen and is not touched here. The warband editor itself (`WarbandEditor`, kit and roster panes) is out of scope; only the Builder's home list is in.

**Items, lanes, models, sizes** (Active-time estimates, compared with APP-72's 18 m, APP-86 / APP-91's ~30 m and APP-103's 1-1.5 h):
| ID | Lane / model | Size | What |
|---|---|---|---|
| APP-110 | [CODE] [Sonnet] | 45 m-1 h | One screen frame (top bar with ← and title) on every menu screen, and a crossfade between screens |
| APP-111 | [CODE] [Sonnet] | 1.5-2 h | Main menu: fits one landscape phone screen, Quick match as the main tile, a Rematch card |
| APP-112 | [CODE] [Sonnet] | 1-1.5 h | Options: groups that fold, the long "In match" list split, a Developer group |
| APP-113 | [THREAD] [Sonnet] | 2.5-3.5 h, two sessions | Match setup: remembered across restarts, scenario brief, AI style notes, random opponent, tidier portrait |
| APP-114 | [CODE] [Sonnet] | 1.5-2 h | Quick match: opens on a rolled briefing, lineups shown, "keep my warband", Customise |
| APP-115 | [CODE] [Sonnet] | 1.5-2 h | Builder home: tap to open, labelled actions, grouped by faction, format pill, wide grid, full-screen template picker |

All are well-specified Compose work with clear steps, so [Sonnet] (01, "IDs and tags"); APP-113 is [THREAD] only because it is two sessions. Order: APP-110 first (the others use its frame), then APP-111, APP-112, APP-113, APP-114, APP-115.

## Decisions taken (planner, 2026-12-18; Christian may overrule)
1. **No official art.** The menu's header uses our own pixel figures (APP-36 / APP-63 sheets) and, once APP-103 is done, our own faction emblems; never the publisher's logos or book art (the repo is public; same reasoning as APP-103).
2. **Map analysis is a developer tool.** The validator's overlay and report (`AnalysisSwitch`, `AnalysisReport`) leave the match setup and move behind Options > Developer > "Map analysis in the match setup" (off by default). Players do not need cover cells and route families to pick a table.
3. **Quick match opens already rolled** when the remembered format has at least two warbands: one tap from the menu to the briefing, ↻ Reroll as today. The format chips stay above the briefing.
4. **The match setup is remembered across restarts** (scenario, table, format, AI style, deployment, edge, both warbands). A remembered warband that was since deleted or no longer fits is simply not selected.
5. **Random opponent:** "🎲 Random" in the opponent's picker draws a legal warband for the format at Start (from the chosen faction if one is picked, else from any faction), so the player does not know the list in advance; the match shows it as usual once it starts. Your own side has no Random (Quick match covers that).
6. **The landscape main menu fits a phone screen without scrolling** (the app defaults to landscape; today the eight full-width buttons need about 600 dp of height on a 360 dp screen).

## Today (5bb2c2b)
- **Navigation** (`MainActivity.kt` ~93-140): one `screen` string switched in a `when`; no transition. Back: `TextButton("< Menu")` on Simulator, Calculator, Options, Guide, Quick match; `IconBtn("←")` on the Builder home; **no back control at all on the match setup** (`SetupScreen`, `Setup.kt` ~104-180), only the system Back, which is hidden in immersive mode.
- **Main menu** (`MenuScreen`, `MainActivity.kt` ~185-201): a scrolling column: title, update banner, "Rules v1.1", Play group (Quick match, Match setup, Warband builder) and Simulators group (Warband vs warband, Odds calculator) side by side only above 640 dp, then Quickstart rules, Library, Options as full-width buttons. Nothing about the last match or the saved warbands.
- **Match setup** (`Setup.kt`): `SetupState` keeps choices in `Holder` for the process only; `Settings.applyDefaultsToSetup` puts back only style and ducats. Portrait (`SetupPortrait`) is one long scroll: scenario chips, two rows of table chips, preview, table notes, analysis switch and report, ducats, AI style, two switches ("Deploy myself", right edge), your picker (faction chips, template filter chips, cards), the AI's picker. Landscape (`SetupLandscape`): three panes and the `ReadyBar`. Scenarios have only a name: nothing says what each plays like (`Scenario` has turns, morale, objectives, VP per objective, deeds, VP per ducats taken, but no text). AI styles are names only.
- **Quick match** (`QuickMatchUi.kt`): back, about text, format chips, "Roll the match", then the `Briefing` (scenario, table, both warband names and factions, the edge). Single scrolling column even on a wide screen (only the briefing goes side by side). Engine: `QuickMatch.roll(data, pool, format, rng)` (`play/QuickMatch.kt` ~43).
- **Builder home** (`BuilderScreen`, `Builder.kt` ~430-595): full `WarbandCard`s in one column (also in landscape), five bare icon buttons per card (✎ ⧉ ⇧ TC 🗑), "⇩" for import, sorted by name only (`RosterStore.all`), no faction grouping; "Start from a template" is an `AlertDialog` holding faction chips, filter chips and cards (cramped in landscape).
- **Options** (`Options.kt` ~61-193): one scroll; "In match" alone holds 19 rows mixing prompts, camera, animation, debug (Show timings) and the tactical HUD switch (removed by APP-28 H7).
- Shared pieces: `TacticalButton`, `Modifier.panel` (`Theme.kt` ~90, ~125), `Chip`, `LobbyChip`, `ChipRow`, `Label`, `lobbyIsWide` (`Setup.kt` ~44). Text goes through `Tr.t` with keys in `engine/src/main/resources/i18n/en.json` and `es.json`; `NoHardcodedUiTextTest` and `LanguageTest` catch missing or hard-coded text. Spanish wording follows `docs/i18n-glossary-es.md` (APP-64, in progress; ordered, not locked: the catalog tests catch a clash).

## APP-110: one screen frame and transitions
1. `ScreenFrame.kt` (new): `ScreenTopBar(title, onBack, actions: RowScope.() -> Unit = {})`: ← (48 dp target, `contentDescription` "Back"), the title in the menu's serif style, optional actions at the right; `systemBarsPadding` and `displayCutoutPadding` once here.
2. Use it on Match setup (both layouts: the landscape match pane's title row, the portrait header), Quick match, Warband vs warband, Odds calculator, Options, Quickstart rules, Library, Builder home (its ⇩ becomes an action, see APP-115). `SetupScreen` gains an `onBack` (to the menu, saving `SetupState` first as `builder` does).
3. In `MainActivity`, wrap the `when` in `AnimatedContent(screen)` with a 150 ms crossfade (`fadeIn togetherWith fadeOut`); "play" and "reader" excluded (no fade into a match or a PDF: they are heavy).
4. Back on any menu screen goes to where ← goes (one `BackHandler` per screen through the frame).
Tests: app compile and app tests (`NoHardcodedUiTextTest`). 07: none (smoke steps already open these screens).

## APP-111: main menu (⛓ waits for APP-110: built on its frame)
1. **Layout.** `lobbyIsWide` → two columns filling the screen without scrolling: left (about 38%) a header panel: "Trench Crusade 2D Alpha", "Rules v1.1", the version, the update banner, and a strip of three or four of our own figure sprites (idle row, `SheetSprites`) drawn small with `FilterQuality.None`; right a grid of tiles. Narrow (portrait): header on top, tiles in two columns, scrolling allowed.
2. **Tiles** (`MenuTile(icon, title, note, primary)`): Quick match (primary, larger, gold), Match setup, Warband builder (note: "N saved warbands", from `RosterStore.all(ctx).size`), Warband vs warband, Odds calculator, then a row of small tiles: Quickstart rules, Library, Options. Each tile at least 64 dp tall in landscape, 48 dp touch targets throughout. Icons are text glyphs already in use (⚔, ☰, 🎲, 📖 …), no new art.
3. **Rematch card.** When a match setup is remembered (APP-113 step 1; until then the in-process `Holder.setup*`), a card above the tiles: "Rematch: <scenario> · <format> · <your warband> vs <theirs>" with ▶ (starts it at once through `SetupState(...).session()` when both warbands still exist and are legal; otherwise opens the match setup). Hidden when nothing is remembered.
4. Room for one more tile: the hosted network plan (`docs/plans/2026-12-18-app-105-hosted-network-match.md`, APP-108 there) adds "Play online" to the menu; it goes in the Play tiles beside Match setup (ordered, not locked).
5. Measure on the emulator at 800 × 360 dp and 640 × 360 dp landscape: nothing scrolls. If it does at 640, shrink the header's figures first.
Tests: app compile and app tests; an app unit test that the tile list and the rematch summary come from a pure helper (`MenuModel.of(saved, setup)`: tiles in order, rematch shown or not, the warband count). 07: add phone check **APP-111** (small-screen layout, a phone-only kind): the menu, match setup and quick match fit in landscape and portrait on Christian's phone with nothing cut off; smoke step 2 starts "Main menu > Quick match tile".

## APP-112: Options in groups (⛓ waits for APP-110: built on its frame)
1. Folding groups (a header row with ▸ / ▾, remembered open state per process): Language; Prompts during a match (bless, blood, evade, frenzy, charge wrap, Mortal Suffering, confirm leave); Camera and view (follow the shot, see-through, camera follow, cover, effect icons, marker pips, tactical HUD while it exists); Pace and animation (speed, dice animation, end pause); Display (keep awake, immersive, landscape); Defaults (AI style, format, simulator games); Saved data; Developer (Show timings; "Map analysis in the match setup", new, off, `Settings.mapAnalysis`); About. Language and the first group open by default.
2. Every row keeps its key, setting and note; only where it sits changes. Reset still resets every row (add `mapAnalysis`).
3. APP-28 H7 removes the tactical HUD switch; whichever of the two runs second drops or moves that one line (ordered, not locked).
Tests: app compile and app tests; extend the test that `resetAll` resets every setting, if one exists, else a small `SettingsResetTest` on the keys. 07: none.

## APP-113: match setup (⛓ waits for APP-112: the map analysis moves to its Developer group)
Session 1:
1. **Remembered across restarts.** `Settings` stores the setup (`setupScenario` id, `setupMapId`, `setupDucats`, `setupStyle`, `setupManual`, `setupSecond`, `setupMine`, `setupTheirs`) when `SetupState.save()` runs and at Start; `applyDefaultsToSetup` loads them (the Options defaults still win for style and format only when nothing is stored). Unknown ids fall back as `SetupState` already does.
2. **Scenario brief.** Engine `sim/ScenarioBrief.kt`: `lines(s: Scenario): List<String>` built from the scenario's fields through `Tr` (turns; morale on or off; N objectives and VP each per Turn; the deeds and their VP; VP for enemy ducats taken Out of Action; the old tiebreak for the prototype skirmish). No book quotes, only what the engine plays. Shown under the scenario chips in both layouts, at most three lines, the rest behind "More".
3. **AI style notes.** One line under the style chips from `ui.style.<name>.note` (Balanced, Aggressive, Defensive: what `Personality` changes in `Ai.kt`; read its weights to word them truthfully).
4. **Map analysis** (`AnalysisSwitch`, `AnalysisReport`, the overlay in `MapPreview`) shown only when Options > Developer > Map analysis is on (decision 2).
Session 2:
5. **Random opponent.** A "🎲 Random" card first in the opponent's picker (`WarbandPicker` gets `allowRandom`); `SetupState.theirName = RANDOM` (a sentinel) counts as ready when at least one legal warband fits the format (and the faction, if picked); `session()` draws it with `Random(System.nanoTime())` from `QuickMatch.eligible` (the same pool rule as Quick match). The ready bar reads "AI: 🎲 random <faction or any>".
6. **Deployment and edge as chips** instead of two bare switches: "Deployment: By hand / Automatic" and "Your edge: Left / Right / Random" (Random rolls at Start; `second` becomes a three-way value stored as before plus the new choice).
7. **Portrait tidied:** four folding sections, Match (scenario, brief, format, AI style, deployment, edge), Table (chips, preview, notes), Your warband, Opponent; each header shows the current pick in one line ("Scenario I · 700 · Balanced"), only one open at a time, the first incomplete one open on arrival. The ready bar stays.
8. **Swap sides** (⇄ in the warbands pane / between the two portrait sections): swaps `mineName` and `theirName` (not when the opponent is Random).
Tests: engine `ScenarioBriefTest` (each of the four `SCENARIOS` gives its lines in English and Spanish, no missing key); an app unit test for the remembered setup round trip and the Random readiness rule (pure helpers on `SetupState`'s data, no Compose). Quick suite only for the engine part (`quicktest.py`). 07: phone check APP-111 covers the fit; smoke check: none.

## APP-114: Quick match (⛓ waits for APP-113: Customise writes the remembered setup)
1. **Opens rolled** (decision 3): `match` starts as `roll()` when the remembered format has ≥2 eligible warbands, not only when `again`.
2. **Wide layout:** two panes without scrolling: left the format chips, "Keep my warband" and the about text; right the briefing (map preview sized by height, text beside or under it).
3. **Briefing shows more:** each warband's lineup (`lineupOf`, two lines max) and the AI style; the edge line as today.
4. **Keep my warband.** A switch; on, ↻ Reroll keeps your warband and rolls the rest. Engine: `QuickMatch.roll(..., keepMine: Roster? = null)` (the opponent still drawn from the eligible pool with today's rule: a different list, from another faction when there is one).
5. **Customise.** A third button in the briefing writes the roll into the match setup (`Holder.setup*` and the remembered setup: scenario, map, format, both warbands, edge) and opens Match setup.
Tests: `QuickMatchTest` gains `keepMine` cases (the kept roster is yours on every roll; the opponent is eligible and not the same list); app compile and app tests. 07: smoke step 2 rewritten: "Quick match tile: a briefing is already rolled (scenario, table, both warbands with their lineups, your edge); ↻ Reroll changes it; Keep my warband keeps yours; ▶ Start."

## APP-115: Builder home (⛓ waits for APP-110: built on its frame)
1. **Tap a card to open it** (today only ✎ does); a long-press or the ⋮ button opens a menu with labelled actions: Edit, Duplicate, Share, Export to Trench Companion, Delete (red, still confirmed). The five bare icons go.
2. **Top bar actions** (frame from APP-110): "Import" as a labelled button instead of ⇩; New warband and From a template stay as the two buttons under it.
3. **Grouped by faction** with a header per faction (emblem from APP-103 when present, else `factionIcon`), and a sort chip row: Faction (default), Name, Cost. No "recent" sort: `RosterStore` keeps no save time, and adding one changes the stored format for little gain.
4. **Format pill** on each card: `Format.of(r)` ("700", "800 · 6 ☼", "900 flex", or "no format" in amber), so the player sees where the lobby will list it.
5. **Wide screens:** a two-column grid of compact cards (`WarbandCard(compact = true)`, the selected or tapped one opens the editor, so no expanded state is needed).
6. **Template picker full screen** (`Dialog(usePlatformDefaultWidth = false)` with the frame's top bar) instead of the `AlertDialog`: faction chips, filter chips, then a grid of compact cards; on a wide screen the filters on the left, cards on the right.
Tests: app compile and app tests; an app unit test on the grouping and sorting helper (pure). 07: smoke step 19 becomes "Main menu > Warband builder: warbands are grouped by faction with their format; tap one to open it, tick an item in a model's kit (it feels instant, its price updates); ⋮ shows Duplicate, Share, Export, Delete; From a template opens full screen and lists templates for the chosen size."

## Not in this plan
- The warband editor (`WarbandEditor`): its top bar and panes would be a separate review.
- The Library and the PDF reader beyond the frame (APP-55b, APP-66 own them).
- In-match screens (the Match screen review).

## Amendment (2026-12-18, APP-122)
Christian's phone check APP-111 failed on 2026-12-18 (menu text cut off and tiles misaligned, the match setup and Quick match need scrolling with Start below the fold, a small map preview, slow folds, a long sideways faction row) and he asked for no scrolling in any menu, drop-downs instead of chip rows, and the match setup renamed Skirmish. The new plan `docs/plans/2026-12-18-app-122-menus-without-scrolling.md` (APP-122 to APP-125) covers it; this changes the two items of this plan not yet run:
- **APP-114:** step 2 (the wide two-pane layout without scrolling) moves to APP-124 and is dropped here; build steps 1, 3, 4 and 5 into APP-124's layout. Step 3: each warband's lineup opens by a tap on its line in the briefing (a small dialog), not as extra lines, so the briefing still fits. Step 4: "Keep my warband" sits under the Format drop-down in both layouts. Step 5: Customise is a third top-bar action in landscape and a third button in the portrait bottom bar, and opens Skirmish (the match setup's new name). The lock on APP-113 (done) is removed; ⛓ waits for APP-124 (same file and layout). Its fit test (`QuickMatchFitTest`, APP-124) must still pass with the switch and the third button. Size unchanged at 1-1.5 h (step 2 left, the fit test added).
- **APP-115:** the template picker (step 6) uses `ChoiceBox`es (APP-123) for faction, size, style and sublist instead of chip rows; the sort chips (step 3) become one `ChoiceBox` "Sort: Faction / Name / Cost". The list of saved warbands and the grid of templates scroll as content (APP-122 plan, decision 1). The lock on APP-110 (done) is removed; ⛓ waits for APP-123 (`ChoiceBox`, and the picker and `WarbandCard` uses it changes).

## Amendment (2026-12-19, APP-151)
APP-147 (done) moved ↻ Reroll and ▶ Start in landscape out of the top bar and stacked them under the Format drop-down, in the left column (`QuickMatchUi.kt`, `QuickSetup`'s `under` slot; Christian, 2026-12-19). That column is 30% of the width, about 190 dp at 640 × 360 dp. It already holds Format, two buttons, the about text and, when a format lacks lists, the Builder button. The APP-122 amendment put Customise in the landscape top bar, and that no longer holds. Checked against b3a26bb (planner, 2026-12-19; approved by Christian, 2026-12-19):
- **Landscape, the left column top to bottom:** Format; "Keep my warband" as one row (a `FitText` label and a `Switch`); ↻ Reroll and ✎ Customise side by side, each half the column; ▶ Start the full width; then the about text in whatever room is left; and the Builder button when a format lacks lists. If the column still overflows at 640 × 360, the about text gives way first: it shrinks, then drops to two lines, then is hidden in landscape. The buttons, the switch and the Builder button never shrink below their touch size (48 dp).
- **Portrait:** as the APP-122 amendment says. "Keep my warband" sits under Format, and the bottom bar holds ↻ Reroll, ✎ Customise and ▶ Start, a third each.
- **`QuickMatchFitTest`:** the landscape check also asserts that the switch and Customise are under Format and left of the table, and that Customise is beside Reroll and above Start. All four sizes keep the no-scroll and inside-the-screen checks with the switch and the third button. If the test's template pool can be made to lack a format, add a 640 × 360 case with the Builder button shown.
- **Size:** 1.25-1.75 h (was 1-1.5 h), for the tighter column and the extra test case. Model tag unchanged ([Sonnet]).

## Execution log

### APP-110
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T02:13:00-05:00 | 2026-12-18T03:15:00-05:00 | 1h 2m | b364dc6 | done |

Started 2026-12-18T02:13:00-05:00 · Resolved 2026-12-18T03:15:00-05:00 · Elapsed 1h 2m · Active 1h 2m

### APP-111
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T03:24:35-05:00 | 2026-12-18T03:50:00-05:00 | 26m | c7c643e | done (Opus, tagged Sonnet) |

Started 2026-12-18T03:24:35-05:00 · Resolved 2026-12-18T03:50:00-05:00 · Elapsed 26m · Active 26m

### APP-112
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T04:41:17-05:00 | 2026-12-18T04:50:00-05:00 | 9m | 086b49f | done (Opus, tagged Sonnet) |
| 2 | 2026-12-18T04:50:24-05:00 | 2026-12-18T04:53:00-05:00 | 3m | 0550077 | fix: CI 50269781791 |

Started 2026-12-18T04:41:17-05:00 · Resolved 2026-12-18T04:53:00-05:00 · Elapsed 12m · Active 12m

### APP-113
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T05:07:48-05:00 | 2026-12-18T05:19:00-05:00 | 11m | 6a68a16 | done (Opus, tagged Sonnet) |
| 2 | 2026-12-18T05:20:41-05:00 | 2026-12-18T05:33:00-05:00 | 12m | e61ecfe | fix: CI 50274736671 |

Started 2026-12-18T05:07:48-05:00 · Resolved 2026-12-18T05:33:00-05:00 · Elapsed 25m · Active 23m

### APP-114
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T17:46:00-05:00 | 2026-12-19T18:00:00-05:00 | 14m | 6aba7a4 | done |

Started 2026-12-19T17:46:00-05:00 · Resolved 2026-12-19T18:00:00-05:00 · Elapsed 14m · Active 14m

### APP-115
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T12:35:32-05:00 | 2026-12-19T12:43:00-05:00 | 7m | 9383b20 | done (stale check: small drift) |

Started 2026-12-19T12:35:32-05:00 · Resolved 2026-12-19T12:43:00-05:00 · Elapsed 7m · Active 7m

## Outcome (2026-12-18) APP-110
**Intent.** Every menu screen gets one top bar with a back arrow and its title (the match setup had no back control at all), and a short fade between screens.

**Applied solution.** `ScreenFrame.kt` (new): `ScreenFrame(title, onBack, actions) { content }` holds `systemBarsPadding` and `displayCutoutPadding` once, a `BackHandler` that goes where ← goes, and `ScreenTopBar` (← as a 48 dp target described "Back", the title in the serif `titleMedium`, actions at the right). Used by Match setup (new `onBack`, which saves `SetupState` first), Quick match, Warband vs warband, Odds calculator, Options, Quickstart rules, Library (its two import buttons became the bar's actions) and the Builder home (its ⇩ is the bar's action; its own `BackHandler` removed). The in-screen "< Menu" buttons and the screens' own title rows are gone, so the key `ui.menu.back` was removed and `ui.back.desc` ("Back" / "Atrás") added. `MainActivity`: the screen `when` sits in `AnimatedContent` with a 150 ms crossfade, none into or out of "play" and "reader"; the activity's `BackHandler` now covers only the match and the PDF reader. Commit b364dc6. Tests: `:app:compileDebugKotlin`, `:app:testDebugUnitTest` (64 tests, `NoHardcodedUiTextTest` caught the unused key and the sort order of the catalog, both fixed), the engine quick suite once (the catalog sort test caught the key order, fixed), then the nine text classes and the app tests again. The slow classes were not run (no engine code changed, only two catalog lines).

**Differences from the plan.** The PDF reader keeps its own top row (its title is the book, with page and open-in actions; the plan did not list it). Calculator and Guide use the frame with their existing content. The wide-layout test `lobbyIsWide` now measures the area under the 48 dp bar, so a phone at the 600 dp width edge flips layout a little sooner; to check on the phone.

**Left out.** Nothing.

**Phone test.** none in 07 (smoke steps already open these screens); worth a look on the phone: ← and the system Back on every menu screen, the fade, and that the match setup and quick match still pick their wide layout in landscape.

## Outcome (2026-12-18) APP-111
**Intent.** The main menu fits one landscape phone screen without scrolling, with Quick match as the main tile, the number of saved warbands, and a Rematch card.

**Applied solution.** `Menu.kt` (new) holds the menu, moved out of `MainActivity` (the `MenuGroup` / `PlayGroup` / `SimulatorGroup` columns removed). Wide (`lobbyIsWide`): a header panel at 38% (title, Rules v1.1, "Version …" from `appVersion`, the update banner, four of our own idle figures, `lieutenant`, `praetor`, `janissary`, `plague-knight`, each at most 64 dp and shrunk to the panel's width) and the tiles at 62%: Quick match (gold, large) beside Match setup and Warband builder, then Warband vs warband and Odds calculator, then a 48 dp row of Quickstart rules, Library and Options. The rows share the height by weight (2 : 1 plus the fixed small row), so at 360 dp high every tile stays at least about 64 dp and nothing scrolls. Narrow: header on top, Quick match 96 dp, two tiles per row at 72 dp, scrolling. The Rematch card (52 dp, above the tiles) shows when `Holder.setupMine` and `setupTheirs` are both set; tapping it builds `SetupState` from the pool and starts the match at once when it is ready, else opens Match setup. `MenuModel.of(saved, pick)` is the pure helper (tiles in order with their kind, the count via `Tr.n`, the rematch line with the template prefix dropped), tested by `MenuModelTest` (3 tests, English and Spanish). Catalog: `ui.menu.quick.note`, `setup.note`, `builder.saved.one/many`, `versus.note`, `calc.note`, `rematch`, `rematch.summary`, `rematch.desc`, `version` added; `ui.menu.play`, `play.note`, `sims`, `sims.note` removed. Commit c7c643e, PR 2 (branch `claude/project-thread-kf8y4a`: this thread ran in the cloud with GitHub access, not on the PC, so it delivered by pull request instead of a push to `main`).

**Tests.** The nine engine text classes `quicktest.py` picked (44 tests, pass). No Android SDK in the cloud workspace, so the app compile, the app tests (`MenuModelTest`, `SmokeTest.menuComposes`, `UpdateCheckTest`'s banner test, `NoHardcodedUiTextTest`) and the quick suite ran in the PR's CI. No engine code changed, so the slow classes were not run (as APP-110).

**Differences from the plan.** Step 5 (measuring at 800 × 360 and 640 × 360 dp on the emulator) was not possible without an SDK; the layout is built to fit by weights instead of fixed heights, and the 07 test APP-111 checks it on the phone. Icons: 🎲 Quick match, ⚔ Match setup, ✎ builder, ⇄ Warband vs warband, % calculator, 📖 📚 ⚙ for the small row. The Play and Simulators group headings are gone (the tiles carry a note each instead). Step 4 (room for "Play online") is left to APP-108: it would go beside Match setup in the right-hand column.

**Left out.** Nothing.

**Phone test.** APP-111 added to 07 (B); smoke step 2 now starts "Main menu > Quick match tile".

## Outcome (2026-12-18) APP-112
**Intent.** Options was one long scroll whose "In a match" section alone held 19 rows mixing prompts, camera, animation and debug switches; split it into groups that fold, with the developer tools in a group of their own.

**Applied solution.** `Options.kt`: `Section` became `Group(id, title)`, a panel whose whole header row (at least 48 dp, ▸ / ▾, `Role.Button` with an Open / Close label) folds it; `OptionGroups` keeps the open state while the app runs (Language and Prompts open at first). Groups, in order: Language; Prompts during a match (bless, blood, evade, frenzy, charge wrap, Mortal Suffering, confirm leave); Camera and view (follow the shot, see-through, camera follow, cover, effect icons, marker pips, tactical HUD); Pace and animation (speed, dice animation, end pause); Display; Defaults; Saved data (Clear and Reset); Developer (Show timings, and the new "Map analysis in the match setup", `Settings.mapAnalysis`, key `mapAnalysis`, off); About. Every row keeps its key, setting and note; Reset also puts back `mapAnalysis`. Catalog: `ui.options.prompts`, `view`, `pace`, `developer`, `mapAnalysis`, `mapAnalysis.note`, `group.open`, `group.close` added (English and Spanish); `ui.options.inMatch` removed. Commit 086b49f, delivered by pull request from branch `claude/project-thread-vl17px` (a cloud thread with GitHub access, as APP-111).

**Tests.** `OptionsTest` (new, Robolectric): Reset puts every `Settings` value back (the values are read by reflection, so a setting added later that the test does not change fails it), the values survive a reload, and the groups fold (Language and Prompts open, Developer closed until tapped, then Show timings and Map analysis show). The nine engine text classes `quicktest.py` picked passed locally (44 tests). No Android SDK in the cloud workspace (and Google's Maven host is blocked here, so Gradle ran with a local init script that drops that repository, not committed), so the app compile, the app tests and the quick suite ran in the PR's CI. The first CI run failed on `OptionsTest` itself: the Developer header lies below the open groups, off the Robolectric screen, so the tap missed it; the test now scrolls to a header before tapping it (0550077), and the next run (50270103448) passed the app tests, the quick suite and the APK. No engine code changed, so the slow classes were not run (as APP-110 and APP-111).

**Differences from the plan.** The switch does nothing yet: hiding the match setup's analysis while it is off is APP-113 step 4, as the plan splits it. Step 3 (the tactical HUD row): it stays in Camera and view until APP-28 H7 removes it. A new test class rather than extending one, since none tested `resetAll`.

**Left out.** Nothing.

**Phone test.** none in 07 (the plan asks for none).

## Outcome (2026-12-18) APP-113
**Intent.** The match setup forgot everything on a restart, said nothing about what a scenario or an AI style plays like, showed the map validator to every player, had two bare switches for deployment and edge, and was one long scroll in portrait; the plan also adds a random opponent and swapping sides.

**Applied solution.** Both of the plan's sessions in one. `SetupMemory.kt` (new): `SetupPick` (scenario id, table, format, style, deployment, edge, both warbands, the random opponent's faction) with a preference round trip; `Settings.saveSetup` writes it whenever `SetupState.save()` runs (leaving the setup, opening the builder, Start, the menu's Rematch), and `applyDefaultsToSetup` puts it back after the Options defaults, so those count only when nothing is stored; unknown ids keep the default. `Holder.setupSecond` became `setupEdge` (`Edge`: LEFT, RIGHT, RANDOM) and gained `setupTheirFaction`. Engine `sim/ScenarioBrief.kt`: `lines(s)` from the scenario's fields (Turns; Morale or none; the ducats-taken count of the prototype skirmish; N objectives and VP each per Turn; VP per 10 ducats taken; the deeds and their VP, deed names in English as in the log), shown under the scenario chips, three lines then More. AI style notes `ui.style.<name>.note`, worded from `Personality` (aggression scales attack values, caution the cost of exposure and retaliation, plus a cover bonus). The analysis switch, report and overlay show only with Options > Developer > Map analysis. Random opponent: "🎲 Random, any faction" and "🎲 Random <faction shown>" cards first in the opponent's picker (`WarbandPicker` gained `randomFaction` / `onRandom`); `SetupState.theirName = RANDOM` is ready when `QuickMatch.opponents` (new, engine: eligible in the format, of the faction, another list than yours and with no faction another faction when one fits) is not empty; `session()` draws with `QuickMatch.drawOpponent` and rolls a random edge; the ready bar and the menu's Rematch line read "🎲 Random …". Deployment (By hand / Automatic) and Your edge (Left / Right / Random) are chips. Portrait: four `FoldingSection`s (Match, Table, Your warband, AI warband), each header with its current pick, one open at a time, the first incomplete one open on arrival (`firstOpenSection`), a tap on the ready bar's warning opens that side. Swap sides: ⇄ in the landscape warbands pane and a button between the two portrait warband sections, off with a random opponent. Catalog: 18 `ui.` keys and 8 `scenario.brief.` keys added, `ui.setup.deployMyself` and `ui.setup.rightEdge` removed. Commits 6a68a16, e61ecfe, [PR 5](https://github.com/CMejia93/trench-crusade-2d/pull/5) (cloud thread with GitHub access, as APP-111 and APP-112).

**Tests.** `ScenarioBriefTest` (new: every scenario in English and Spanish with no missing text, the lines match the fields), `QuickMatchTest.aRandomOpponentIsEligibleAndNotYourList`, and the nine text classes `quicktest.py` picked: 57 tests, pass locally. App `SetupStateTest` (new, plain JUnit: the preference round trip and fallbacks, random readiness of any faction and of one, the edge, swap, the first open section), the app compile and the quick suite ran in the PR's CI (no Android SDK here; Gradle ran with a local init script dropping Google's Maven and a local, uncommitted removal of the Android plugin line). The first CI run (50274736671) failed the app compile: `Holder.setupEdge` and `Settings.saveSetup` were public while `Edge` and `SetupPick` are internal; both made internal (e61ecfe), and the next run (50275048404) passed the app tests, the quick suite and the APK. The slow classes were not run: the engine change only adds two functions (`QuickMatch.opponents`, `drawOpponent`) and `ScenarioBrief`.

**Differences from the plan.** Both sessions ran as one (23 m with the CI fix, against 2.5-3.5 h). The random opponent is two cards (the faction shown, and any faction) rather than one card plus a faction rule, so "any faction" stays reachable after a faction chip is picked. When only your own list fits, the random opponent may draw it (a mirror) rather than leave the setup unable to start. The remembered setup lives in the options preferences, so Options > Reset also forgets it. Swap and the folding sections were not measured on a phone (no emulator here).

**Left out.** Nothing.

**Phone test.** none new (the plan asks for none; 07 APP-111 already checks the match setup fits in landscape and portrait).

## Outcome (2026-12-19) APP-115
**Intent.** The Builder home only opened a warband through a small ✎ among five bare icons, listed warbands in one flat list with no hint of the match format, and picked a template in a cramped dialog with chip rows.

**Applied solution.** `BuilderHome.kt` (new): a tap on a card opens it; ⋮ on the card (or a long-press) opens a menu with Edit, Duplicate, Share, Export to Trench Companion and Delete (red, still confirmed). Import is a labelled chip in the top bar (the ⇩ is gone). A Sort drop-down (`ChoiceBox`: Faction / Name / Cost) sits under the two buttons; by Faction the warbands are grouped under a header with `factionIcon` (no APP-103 emblem exists in the app yet). Each card has the format pill (`Format.of`: "700", "800 · 6 ☼", "900 · 8 ☼ flex", or "no format" in amber). From 640 dp wide the cards sit in two columns (`WarbandCard(compact = true)`); the list scrolls as content. `TemplatePicker` is a full-screen `Dialog` with the frame's top bar: Faction, Size, Style and (when the faction has more than one list) List are `ChoiceBox`es, on the left on a wide screen and above the cards otherwise; the cards are a `LazyVerticalGrid` of compact cards. `BuilderList.kt` (new): the pure `groupWarbands` / `rowsOf` helpers. `WarbandCard` gained `extra` (header-row content) and `onLongClick`. 13 new `ui.builder.*` texts in English and Spanish; the empty-list text says "Import" instead of ⇩. Commit 9383b20.

**Tests.** App `BuilderListTest` (new: faction groups, name and cost sorts, headers by shown name, rows); `:app:compileDebugKotlin`, `:app:testDebugUnitTest` (149 passed), and the nine text classes `quicktest.py` picked (46 passed). Not run on a device or emulator.

**Differences from the plan.** The Faction sort headers use the faction icon, not an emblem. The template picker's old chip-row helper `TemplateFilterChips` stays, because the lobby's template list still uses it. The saved-warband list scrolls while the buttons and Sort stay above it. No plan step was dropped.

**Left out.** Nothing.

**Phone test.** 07 smoke step 19 reworded (no new phone-only test).

## Outcome (2026-12-19) APP-114
**Intent.** Quick match opens on a rolled briefing, each warband's lineup is a tap away, the player can keep their warband while the rest is rerolled, and a roll can be taken into the Skirmish setup.

**Applied solution.** `QuickMatchUi.kt`: the match is rolled on opening and again at once when the format changes (the `again` parameter and `quickAgain` are gone); the "You" and "AI" lines of the briefing open a dialog with the warband's `lineupOf` (the AI style was already in the edge line); a "Keep my warband" `Switch` under Format makes ↻ Reroll pass the current `mine` as `keepMine`; `✎ Customise` writes scenario, table (null when the scenario's own), format, edge, style and both warband names into `Holder.setup*`, saves them (`Settings.saveSetup`) and opens Skirmish (`onCustomise`). Landscape: Format, Keep row, Reroll and Customise side by side, Start full width (APP-151); portrait: the bottom bar holds the three, a third each, and the about text is dropped on screens under 700 dp high so the map keeps its 35%. Engine: `QuickMatch.roll(..., keepMine: Roster? = null)` draws the scenario, table and opponent ([QuickMatch.drawOpponent]'s rule) and keeps the list; a list not eligible in the format is ignored. Catalog: `ui.quick.customise`, `ui.quick.keep` (English and Spanish). Commit 6aba7a4. Tests: `QuickMatchTest` (keepMine), `QuickMatchFitTest` (the switch and Customise placement in landscape, the lineup dialog), app tests (150), the engine quick picks (58).

**Differences from the plan.** The about text was cut to 3 lines at 12 sp, and hidden in portrait under 700 dp high, to keep the table at 35% with the new row.

**Left out.** Nothing.

**Phone test.** 07 smoke step 2 rewritten.

