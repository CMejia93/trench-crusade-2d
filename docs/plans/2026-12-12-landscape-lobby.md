# Landscape lobby: a layout made for a wide, short screen (plan)

> Status (2026-12-14, DOCS-6): done (APP-16, 4a91921 (APP-17 phone check in 07)) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP (UI only, no engine change).

## The problem (from the code)
`SetupScreen` (`app/.../Setup.kt:49-136`) is one `Column(verticalScroll)` for every screen shape. On a landscape phone (about 800 × 360 dp):
1. **The table preview fills the full width** (`Canvas(fillMaxWidth().aspectRatio(board.width / board.height))`), so it is about 600 dp tall on
   a 360 dp screen: the player scrolls past a map bigger than the screen to reach the rest.
2. **Chip rows scroll sideways** (`horizontalScroll`) across 800 dp, so scenarios and tables are a long thin strip, with the end out of sight.
3. **Small text:** map notes and the greyed-out note are 10-11 sp (`P.muted`/`P.ash` on a dark ground), hard to read at arm's length.
4. **Warband cards are full width**, so a lineup line runs about 100 characters long; each of the two pickers lists every warband of a faction.
5. **"Start game" is at the very bottom** of a long scroll, so the player cannot see whether the match is ready.
6. **No `displayCutoutPadding()`** (the game screen has it): in landscape the notch side can cover the first characters of each line.
The menu already switches to two columns above 640 dp (`MainActivity.MenuScreen`) and the game screen is landscape-first; the lobby is the gap.
`SimScreen` (`MainActivity.kt:190`) has the same shape and the same problems, and the new Quick match screen (plan
`2026-12-12-quick-match.md`) will too.

## Design

### Which layout
Decide with `BoxWithConstraints`, as `GameScreen` does: **landscape layout when `maxWidth > maxHeight` and `maxWidth >= 600.dp`**, else the
current column (portrait phones keep what they have, with the fixes marked "both" below). A tablet in portrait (≥ 840 dp wide) also gets the
landscape layout.

### Landscape layout: three panes and a fixed bar
```
┌───────────── MATCH ──────────┬────────── TABLE ───────────┬──────── WARBANDS ────────┐
│ Scenario   [Skirmish][I]     │  [★ No Man's Land ▾]        │  [ You ][ AI ]  (tabs)   │
│            [IX][XII]         │  ┌──────────────────────┐  │  Faction ▾               │
│ Ducats     [700][800][1000]  │  │   map preview,       │  │  ┌ card (compact) ────┐ │
│ AI style   [Bal][Agg][Def]   │  │   height-limited     │  │  │ name   ✔ legal 700 │ │
│ ○ Deploy my models myself    │  └──────────────────────┘  │  └────────────────────┘ │
│ ○ Play from the right edge   │  Name · ⓘ about this table  │  ┌ card ...            │
├──────────────────────────────┴─────────────────────────────┴──────────────────────────┤
│ I · No Man's Land · 700 ◈ · You: Elite guard  vs  AI: Rabble         [▶ Start game] │
└─────────────────────────────────────────────────────────────────────────────────────────┘
```
- **Match pane** (left, `0.28f` of the width, 220-300 dp, own vertical scroll): scenario, ducats, AI style as **wrapping chips** (`FlowRow`,
  not `horizontalScroll`); the two switches.
- **Table pane** (middle, the rest): the table picker becomes **one dropdown** (an exposed-dropdown menu: ★ tables built for the scenario first,
  then the others, greyed with the reason when `misfit != null`). The preview is **sized by the height left**, not the width:
  `Modifier.heightIn(max = paneHeight - 96.dp).aspectRatio(w / h, matchHeightConstraintsFirst = true)`. The scene, layout and analysis text move
  into an "ⓘ About this table" sheet (bottom sheet in landscape), with the "Show analysis" switch inside it.
- **Warbands pane** (right, `0.32f`, 280-380 dp): a **You / AI** segmented control over one `WarbandPicker`, instead of two pickers stacked; the
  faction filter as a dropdown. Cards use a **compact form**: name, legal pill, cost on one line; lineup clipped to 2 lines, the full card on tap
  (expand in place). The "✎ Warband builder" button sits at the top of this pane.
- **Ready bar** (bottom, fixed, both orientations): one line summing up the match and the Start button, always on screen. When not ready it names
  what is missing ("Pick the AI's warband") and tapping it switches the warband tab to that side.
- Padding: `systemBarsPadding().displayCutoutPadding()` (both).

### Readability (both orientations)
- Minimum text 12 sp; labels 12 sp bold; notes stay `P.ash` (not `P.muted`) on the dark panel. Check contrast of `P.muted` on `P.bg`
  (aim for 4.5:1, WCAG AA); raise `P.muted` if it fails rather than using it for text.
- Touch targets at least 48 dp tall (chips are 32-36 dp today; give them `minimumInteractiveComponentSize()`).

### Code shape
Split `SetupScreen` without changing behaviour:
- `SetupState` (a small class, `remember`ed, holding scenario, mapId, ducats, style, manual, second, mine, theirs, and `ready`/`play`) with
  `saveChoices` as a method. Today these are eight `var by remember` locals.
- Section composables, each layout-agnostic: `ScenarioChips`, `DucatChips`, `StyleChips`, `SetupSwitches`, `TableChooser`, `TablePreview`,
  `WarbandTabs`, `ReadyBar`.
- `SetupPortrait(state)` arranges them as today (plus the ready bar); `SetupLandscape(state)` as above. `SetupScreen` picks one.
- Reuse the same shell for `SimScreen` (Match pane gets games and two AI styles; Warband tabs A / B) and the Quick match screen.
- Add `@Preview` functions at 800 × 360, 915 × 412 and 1280 × 800 dp so the layout can be checked in Android Studio without a phone.

## Steps
1. Extract `SetupState` and the sections; portrait unchanged. App compile; phone check that nothing moved. (2 h)
2. `ReadyBar` + cutout padding + text sizes (both). (1 h)
3. `SetupLandscape`: panes, dropdown table picker, height-limited preview, about-this-table sheet, You/AI tabs, compact cards. (3-4 h)
4. Same shell for `SimScreen` (and Quick match if it is in by then). (1-2 h)
5. Previews; PC app compile; phone check.

## What cannot be verified without a device
Real text size at arm's length, notch side, and how the preview reads at 360 dp tall. The phone check below covers them.

## Size
About one day. `[CODE]`, in one or two sessions.

## Proposed backlog items
- **APP-16** [CODE]: landscape lobby per `docs/plans/2026-12-12-landscape-lobby.md`: `SetupState` + section composables, three-pane landscape
  layout, fixed ready bar, table dropdown, height-limited preview, You/AI warband tabs with compact cards, text ≥ 12 sp, cutout padding; same shell
  for the simulator screen.
- **APP-17** [PHONE]: check the lobby on the phone in landscape and portrait: everything readable without scrolling past the map, Start always on
  screen, notch side clear.
