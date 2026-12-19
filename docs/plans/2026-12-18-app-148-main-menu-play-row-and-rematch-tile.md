# APP-148: main menu with Skirmish, Rematch and Quick match as three large buttons, and a three-row Rematch

Written against 1035eca (main, 2026-12-18, Claude Code project, planning conversation). No code changed. Size: 45 m-1 h (APP-122, the last rework of the same screen, took 40 m active). Lane and model: [CODE] [Sonnet] (one screen's layout, its model and its tests, every step specified; no rules, engine logic or books).

## Why
Christian ran phone check APP-122 step 2 (the Rematch card) on build 0.2.534 on 2026-12-18 and passed it with changes, in the same message asking for a new main menu order (his words):

> make it have 3 rows: format and scenario / user warband / ai warband
>
> PORTRAIT main menu LAYOUT: 3 large buttons stacked for SKIRMISH, REMATCH AND QUICKPLAY; THEN DISPLAY FIRST WARBAND BUILDER AND WARBAND VS WARBAND; THEN LIBRARY AND QUICKSTART RULES; NEXT ODDS CALCULATOR AND OPTIONS
>
> LANDSCAPE main menu LAYOUT: 2 rows: SKIRMISH, REMATCH AND QUICKPLAY; then all other buttons in the same order as in portrait

This replaces APP-122's even grid of eight equal tiles (APP-122 (done, 08), decision 3) and its Rematch card above the grid, and changes 07's APP-122 steps 1 to 3.

## Readings taken by the planner (Christian may overrule before it runs)
1. **Rematch becomes one of the three large buttons and is always there.** With no remembered match (both warbands never picked) it is shown greyed, with the note "Play a match from Skirmish first"; a tap opens Skirmish, as a Rematch whose warbands are gone does today. The layout then never jumps between a menu with and without Rematch.
2. **The three Rematch rows**, under the button's title "↻ REMATCH": "<format> · <scenario>" (format first, his order), "You: <your warband>", "AI: <their warband>" (template prefix left out, a random opponent read as today by `holderPick`). Each row is one line that shrinks (`FitText`, 13 sp down to 10 sp) and may wrap to two only if it still does not fit. The whole button plays the rematch; the separate ▶ goes, its content description stays on the button.
3. **"Quickplay" is the Quick match button**; its name stays "Quick match" / "Partida rápida".
4. **Portrait:** the compact header stays on top (title, Rules v1.1 · version, figures), then the three large buttons stacked full width, then three rows of two: Warband builder | Warband vs warband, Library | Quickstart rules, Odds calculator | Options.
5. **Landscape, "2 rows":** the whole width goes to the buttons. The header panel on the left (26%) gives way to a slim top strip (about 40 dp: title, Rules v1.1 · version and the update banner on one line, the four figures small at its right end). Under it, row 1: Skirmish, Rematch, Quick match, equal widths; row 2: the six other buttons in the portrait order (Warband builder, Warband vs warband, Library, Quickstart rules, Odds calculator, Options), equal widths. Row 1 is taller (weight 1.4 to row 2's 1). Kept the strip rather than the side panel because six buttons in 74% of a 640 dp screen would be about 72 dp wide, too narrow for "QUICKSTART" at 11 sp.
6. **Small buttons in landscape** (row 2) show the icon above the title, centred; the note is shown (up to three lines) only when the button is at least 120 dp wide (Christian's phone: about 139 dp, so it shows; 640 dp wide: about 97 dp, so it is hidden). The saved-warband count is the Builder's note, so it hides with it at that size.

## Today (1035eca)
- `app/.../Menu.kt` (194 lines): `MenuModel(tiles, rematch: String?, saved)`, `MenuModel.of(saved, pick)` (eight tiles in the order play, quick, builder, sim, calc, guide, library, options), `columns(wide)` 4 / 2, `summary(pick)` (one line, `ui.menu.rematch.summary`), `holderPick()`. `MenuScreen`: wide = `MenuHeader` 26% + (`RematchCard` 52 dp + `TileGrid` 4 × 2); narrow = `MenuHeader` + `RematchCard` 64 dp + `TileGrid` 2 × 4; both fill by weight, page scroll only below `fitsWithoutScroll`. `MenuTile` (icon + title row, note two lines), `RematchCard` (title, summary, ▶), `UpdateBanner`.
- Tests: `MenuModelTest` (order, the 22 / 44 character budget in both languages, the Builder count, the rematch line), `MenuFitTest` (four sizes from APP-122: no scroll, every tile inside the root, grid within 16 dp of the bottom), helpers `assertNoScroll` / `assertAllInside` in `FitAssert.kt`.
- Catalog: `ui.menu.rematch` "Rematch" / "Revancha", `ui.menu.rematch.desc`, `ui.menu.rematch.summary`; `ui.setup.you` "You", `ui.setup.ai` "AI".
- APP-147 (backlog, PR 48 open) changes `Fit.kt`, `ScreenFrame.kt`, `Setup.kt`, `QuickMatchUi.kt`, both catalogs and 07's APP-122 section (it renumbers steps 4 to 9; steps 1 to 3 keep their numbers). It does not touch `Menu.kt` or the menu tests.

## Steps
1. **`MenuModel`.** Split the tiles into `main` (play, rematch, quick) and `more` (builder, sim, library, guide, calc, options), in those orders. Add the Rematch tile (`screen = "rematch"`, icon ↻, title `ui.menu.rematch`) and replace `rematch: String?` with `rematch: Rematch?`, `data class Rematch(val match: String, val mine: String, val theirs: String)` built from the `Pick` (null unless both warbands are picked, as now). New keys, English and Spanish (`docs/i18n-glossary-es.md`): `ui.menu.rematch.match` "{format} · {scenario}", `ui.menu.rematch.you` "You: {name}" / "Tú: {name}", `ui.menu.rematch.ai` "AI: {name}" / "IA: {name}", `ui.menu.rematch.none` "Play a match from Skirmish first" / "Juega antes una partida de Escaramuza". Remove `ui.menu.rematch.summary` and `summary()` once nothing uses them (`tools/grep.sh -n "rematch.summary\|MenuModel.summary"`). Drop `columns(wide)`.
2. **`MenuScreen`, portrait** (`!lobbyIsWide`): `MenuHeader(wide = false)`, then a `Column` filling the rest by weight with 8 dp gaps: the three large buttons (weight 1.2 each), then three `Row`s of two small buttons (weight 1 each). At 360 × 640 dp that gives about 86 dp per large button and 72 dp per small one; check the Rematch button's title plus three rows fit 86 dp (14 + 3 × 15 + 16 padding = 75); if not, cut the header's figures to 48 dp first.
3. **`MenuScreen`, landscape** (`lobbyIsWide`): `MenuHeader(wide = true)` becomes the top strip of reading 5 (`FitText` title, then Rules · version, the banner when there is one, the figures at the end at most 32 dp); then row 1 (weight 1.4) with the three large buttons, and row 2 (weight 1) with the six small ones, 8 dp gutters, filling to the bottom edge. At 640 × 360 dp: about 157 dp and 113 dp tall.
4. **`MainButton`** (new, for the three large ones): icon and title (`FitText`, 18 sp down to 12, one line) on top, then the note (Skirmish, Quick match) or the three Rematch rows; `P.slate` with a gold border (the play buttons lead by size, so one style for all three). Rematch greyed (`alpha 0.5`) and its note `ui.menu.rematch.none` when `rematch == null`; its click runs the existing rematch lambda (which already opens Skirmish when the setup is not ready), so the greyed button needs no separate path.
5. **`MenuTile`** (the six small ones): as today in portrait; in landscape the icon above the title, centred, the note per reading 6 (`BoxWithConstraints` width ≥ 120 dp, `maxLines = 3`).
6. **Fallback:** below `fitsWithoutScroll` the same layouts inside the page scroll, at the heights used today, as now.

## Tests
- `MenuModelTest`: `main` is play, rematch, quick and `more` is builder, sim, library, guide, calc, options; the 22 / 44 budget for every title and note (and each Rematch row template with a 20-character warband name stays under 44 in both languages); the Builder count unchanged; `rematch` null unless both warbands are picked, and its three rows (template prefix left out, "Tú:" / "IA:" in Spanish).
- `MenuFitTest`, the four APP-122 sizes, with and without a remembered match: no scroll action; every button inside the root; landscape: the three large buttons share one top edge, left to right Skirmish, Rematch, Quick match, and the six small ones share the row below in the portrait order; portrait: the three large buttons stacked full width in that order, then the three rows of two in the order of reading 4; the last row within 16 dp of the bottom. With a match: the three Rematch rows are displayed. Without: the Rematch button is displayed, with the `none` note. Give the buttons test tags (`menu.play`, `menu.rematch`, `menu.quick`, `menu.<screen>`).
- `SmokeTest.menuComposes`, `NoHardcodedUiTextTest`, `LanguageTest` (new keys in both catalogs) keep passing.
- App compile and app tests (in CI for a cloud thread); the engine text classes `quicktest.py` picks for the catalogs. No engine logic: no slow classes.

## 07
Rewrite APP-122 steps 1 to 3 (their numbers are the same before and after APP-147):
1. "Open the app in landscape. Expect: a slim title strip at the top (Trench Crusade 2D Alpha, Rules v1.1 · version, small figures), then two rows filling the screen with no scrolling and nothing cut off: Skirmish, Rematch and Quick match as three large buttons, then Warband builder ("N saved warbands"), Warband vs warband, Library, Quickstart rules, Odds calculator and Options. With no match played yet, Rematch is greyed and says to play a Skirmish first; a tap opens Skirmish."
2. "Play a match from Skirmish, leave it, and come back to the menu. Expect: the Rematch button shows three rows: the format and scenario, You: your warband, AI: their warband. Tapping it starts the same match at once. Delete one of the two warbands in the builder and tap Rematch again: Skirmish opens instead."
3. "Turn to portrait. Expect: the compact header on top, then Skirmish, Rematch and Quick match stacked full width, then Warband builder and Warband vs warband, Library and Quickstart rules, Odds calculator and Options in rows of two, filling the screen with no scrolling and nothing cut off."

## Not in this plan
- The Skirmish and Quick match screens (APP-147 (backlog)) and the other menu screens (APP-125 (backlog)).
- What Rematch remembers (`SetupPick`, APP-113 (done, 08)): unchanged; a Quick match still does not set a Rematch.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC thread) | 2026-12-18T20:36:49-05:00 | 2026-12-18T20:53:21-05:00 | 17m | 40f4095 (PR 56) | stale check: small drift; done (Opus, tagged Sonnet) |

Started 2026-12-18T20:36:49-05:00 · Resolved 2026-12-18T20:53:21-05:00 · Elapsed 17m · Active 17m

## Outcome (2026-12-18)
**Intent.** Christian's order for the main menu (Skirmish, Rematch and Quick match as three large buttons, then the other six) and a Rematch that shows the format and scenario, his warband and the AI's warband on three rows.

**Applied solution.** `Menu.kt`: `MenuModel` has `main` (play, rematch, quick), `more` (builder, sim, library, guide, calc, options) and `Rematch(match, mine, theirs)`; `MenuScreen` draws both layouts in one column (weights when it fits, fixed heights inside the page scroll); `MenuStrip` (landscape), `MenuHeader` (portrait), `MainButton`, and `MenuTile(stacked)`. Four new catalog keys in both languages, `ui.menu.rematch.summary` removed. Commit 40f4095 (PR 56). Tests: `MenuModelTest` and `MenuFitTest` (ten cases: four sizes with and without a match, English and Spanish, and the update banner at the two small sizes: order, rows, no scroll, no text cut off, the greyed Rematch opens Skirmish). Engine quick suite (1752) and app tests (130) pass.

**Differences from the plan.**
- `FitText` (`Fit.kt`) gained `shrinkFirst` (one line down to the smallest size, then wrap) for the Rematch rows, and above its smallest size it no longer accepts a line that ends in the middle of a word. This applies to every screen that uses it.
- The small buttons' titles may take three lines in landscape ("Warband contra Warband" lost its last word at 640 dp).
- The header keeps the figures' room while their sheets load, so the menu no longer moves. Figures are 48 dp on a portrait screen under 720 dp tall. While the update banner shows they are left out there and on a landscape screen under 800 dp wide, where the banner would otherwise cut the third Rematch row.
- "Play the rematch" is the button's click label, not its content description, so a screen reader still reads the three rows.

**Left out.** Nothing.

**Phone test.** 07, APP-122 steps 1 to 3 (rewritten).
