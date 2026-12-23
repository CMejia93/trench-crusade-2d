# APP-196, APP-197, APP-198: a compact status panel, a small panel on tap, keywords with colours and icons (plan)

Written against 760b29a (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** APP-196 and APP-197 in one thread, [THREAD] [Sonnet], 60-75 min and 45-60 min. APP-198 [THREAD] [Opus] (it draws the icons), 2-2.5 h, after them: it changes the same lines of `UnitSheet`.

## Christian's asks (2026-12-22)
- "Reduce and compact model status panel."
- "When tapping a unit, make a secondary status panel that displays only the unit stats and equipment, then add buttons to close the panel, to open the main status panel."
- "Add color coding and icons (SVG drawn) to keywords so they can easily be more discernable."

## Today (760b29a)
- **Main panel:** `ModelSheet` (`HudModelSheet.kt`) = `UnitSheet` (`Sidebar.kt:1190`) + `ModelTimeline`. One long column, a line for each weapon, item, effect and ability, a 56 dp figure, then every action of the game. Up to 55% of a portrait screen, 30% of a landscape one.
- **Small panel:** `HudStatPanel` (APP-186): stats, state, markers and weapons, ⓘ and ✕, but only for a unit you can activate while you pick one. A tap on an enemy or a spent unit opens the main panel (`GameScreen.kt:661`); in the opponent's turn a tap does nothing.
- **Keywords:** grey text joined with dots (`Sidebar.kt:1227`), gold pills on an incoming attack (`Sidebar.kt:783`), plain text in the Builder (`Builder.kt:279`) and on item cards (`ItemRows`, `InfoUi.kt`).

## APP-196: the main panel, compact
1. **Header, one row:** badge, name (one line, ellipsis), cost, ✕. The figure goes down to 32 dp. The English name and the entry name go under it only when they differ.
2. **Stats and state share a row:** Movement, Ranged, Melee, Armour, then the state and this Activation's marks as icons.
3. **Effects, keywords and abilities are chips that wrap.** A tap on an effect or ability opens its text under the chips, one at a time.
4. **Weapons and equipment:** one block, two columns where each gets at least 150 dp, else one. A tap on a line opens its card; the ⓘ at the end of each line goes.
5. **Actions:** only the latest Activation shows; "All" opens the rest. "All rolls" stays.
6. Gaps of 4 dp and padding of 6 dp. `SHEET_PORTRAIT` goes from 0.55 to 0.42; landscape keeps its width. Rows that can be tapped stay at least 32 dp high.
7. The wide PC list and the Classic layout use the same `UnitSheet`, so they get it too.

## APP-197: the small panel on every tap
8. `HudStatPanel` shows the name, the stats, the weapons with ranges and the equipment (`ModelView.gearRefs`), nothing else: state and markers leave it, since the table shows them and the main panel lists them. Two buttons with words at its foot: "Close" and "Full status". "Full status" opens the main panel in its place.
9. **Which tap opens it** (tactical HUD; long press still opens the main panel directly):
   - Picking a unit: any unit, yours or the enemy's. One you can activate is also selected, as today.
   - During your Activation: a unit that the tap does not target. A tap on an enemy you can take still opens the target row, and a tap on the active unit still lifts it.
   - The opponent's turn: any unit.
   - Never while an action plays, a target or a point is being chosen, or a prompt waits for a unit.
10. One state, `statId`, for the shown unit; for a selected unit it is `previewId`. `HudLayout.panelSide` keeps it clear of the unit as today. A tap on empty ground or on the same unit closes it. In your Activation it stands at the side away from the unit and never over the action bar.

## APP-198: keywords in colour with drawn icons
11. `KeywordStyle.kt` (common code): for each keyword a group and an icon. Strip the number first ("CLEAVE 2", "BLAST 3\"", "+1 DICE") and take upper and lower case alike.
12. **Groups and colours**, each at least 4.5:1 on `P.slate`, apart from the two side colours: rank (ELITE, LEADER, MERCENARY, STRONG, TOUGH...) gold; faction tags bone; damage (FIRE, GAS, SHRAPNEL, CRITICAL, DEADLY, BLAST...) orange-red; protection (NEGATE x, COVER, BLOCK, SHIELD, REGENERATE, IMPERVIOUS) green; movement and deployment (FLYING, INFILTRATOR, SKIRMISHER) teal; handling and drawbacks (HEAVY, CUMBERSOME, RELOAD, RISKY, FUMBLE, UNPROMOTABLE, LIMITED POTENTIAL) grey-violet.
13. **Icons:** our own drawings, one SVG path set each on a 24 x 24 grid, in one colour, readable at 14 dp. They are kept as SVG files in `tools/icons/keywords/` and compiled by a small script into path strings in `KeywordIcons.kt`, which `PathParser` turns into an `ImageVector` on Android and the web alike. No icon is copied from the books or an icon set. NEGATE x is x's icon with a slash; IGNORE x is x's icon with an arrow through it.
14. `KeywordChip(keyword)`: icon and word, always both, so colour is never the only sign. A keyword with no entry shows the word alone in grey.
15. Use it in `UnitSheet`, the incoming attack, the Builder and the item cards' keyword row (ranges, hands and types stay text).
16. Attach the contact sheet of all icons, at 14 and 48 dp on the panel's colour, to the report for Christian, and go on without waiting.

## Tests
- APP-196: `ModelSheetTest` for the new rows; at 360 x 640, 411 x 891, 640 x 360 and 800 x 360 a Praetor's stats, weapons and equipment show without scrolling.
- APP-197: `SelectionTest` and `TappedModelTest`: each case of step 9, both buttons, no `s.act` sent by a tap that only opens the panel. `HudLayoutTest`: it never covers the unit or the bar.
- APP-198: every keyword in `models.json` and every keyword in `item-info.json` that is not a range, hand or type has a style and an icon that parses; contrast of each colour. `NoHardcodedUiTextTest`; English and Spanish catalogs.
- App compile and `:app:testDebugUnitTest`. 07: smoke steps 4 and 11 reworded.

Commits: one per ID.

## Execution log (APP-196)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T04:56:12-05:00 | 2026-12-23T05:00:22-05:00 | 4m | PR 231 | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-23T04:56:12-05:00 · Resolved 2026-12-23T05:00:22-05:00 · Elapsed 4m · Active 4m

## Execution log (APP-197)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T05:00:22-05:00 | 2026-12-23T06:17:23-05:00 | 1h 17m | PR 231 | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-23T05:00:22-05:00 · Resolved 2026-12-23T06:17:23-05:00 · Elapsed 1h 17m · Active 1h 17m

## Execution log (APP-198)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T07:41:36-05:00 | 2026-12-23T07:46:45-05:00 | 5m | PR 232 | done, cloud only (the PC was offline): compiled and tested by CI; stale check: small drift |
| 1 | 2026-12-23T07:50:52-05:00 | 2026-12-23T07:51:30-05:00 | 1m | PR 232 | fix: CI 51335808537 (the new test took a straight line for an empty path) |

Started 2026-12-23T07:41:36-05:00 · Resolved 2026-12-23T08:06:58-05:00 · Elapsed 25m · Active 6m

## Outcome (2026-12-23, APP-196 and APP-197)
**Intent:** a smaller main status panel, and a small panel with stats and equipment when a unit is tapped.
**Applied solution (PR 231):**
- APP-196: `UnitSheet` (`Sidebar.kt`): the badge stands at the 32 dp figure's corner, since a landscape sheet has no room for both beside the name; stats and marks in one wrapping row of fixed height (`statLine`); `KitBlock` (`kitLines`, `kitColumns`) for weapons and equipment, with no headings; `SheetChip` for effects and abilities; keywords as plain outlined chips, for APP-198 to style. `ModelTimeline` shows the latest Activation. `SHEET_PORTRAIT` 0.42.
- APP-197: `HudStatPanel`, `statId` in `GameScreen.kt`, `statAfter` and `statFits`. A tap on another unit leaves the selected one selected. In the wide PC window the tap opens the unit's sheet in the list instead, since the small panel does not exist there. With a move laid out a tap opens nothing.
- Tests: `ModelSheetTest` (a Praetor's kit whole at four sizes), `SelectionTest` (taps on the 2D map at the three kinds of prompt), `TappedModelTest`, `HudLayoutTest`.
**Left out:** on a small landscape screen the small panel is clear of the unit it shows, but may stand over other units, the active one included, until it is closed.
**Phone test:** smoke steps 4 and 11.

## Outcome (2026-12-23, APP-198)
**Intent:** keywords easier to tell apart, by a colour for their group and a drawn icon.
**Applied solution (PR 232):**
- `KeywordStyle.kt`: `KeywordStyle.of(keyword)` gives group, icon and mark (NEGATE a slash, IGNORE an arrow); `KeywordChip`, `KeywordChips`. Used in `UnitSheet`, the incoming attack, the Builder and `ItemRows` (`InfoLine.keywords`).
- 60 drawings in `tools/icons/keywords/`. After changing one, run `python3 tools/keyword_icons.py` (it writes `KeywordIcons.kt`; `--sheet OUT.html` draws the contact sheet).
- Different from the plan: the paths are drawn on a `Canvas` instead of an `ImageVector`, since the gap round a slash or arrow needs a clip. The rank gold is lighter than `P.gold`, which is too close to the orange side colour. Weapon keywords the plan did not name (ASSAULT, AUTOMATIC, SCATTER, DEPLOYABLE...) are in the handling group. "-1 Injury Modifier" (armour) is green, "-1 Injury Dice" and "-1 Dice" (drawbacks of a weapon) grey-violet.
- Tests: `KeywordStyleTest`.
**Left out:** nothing.
**Phone test:** smoke step 11.
