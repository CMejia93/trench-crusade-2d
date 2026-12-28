# APP-265: the menu in a new order, and a Single player screen (plan)

Written against 532bd219 (main, planning conversation, 2026-12-28). No code changed or built. Christian: "reorder menu, display as main items in this order (Campaign, Single Player, Play Online, Warband Builder). If selecting single player display another intermediate screen with this buttons and a back button to return (Skirmish, Quick Match, Warband vs Warband, Odds calculator)".

**Lane, model, size:** [CODE] [Sonnet], about 45 min Active, one commit. No gate.
**Order:** in one thread with APP-264, after it, a commit each: both change `AppRoot.kt`, and APP-264's landscape checks then cover the new screen too.
**Collisions checked (532bd219):** APP-264: `AppRoot.kt`, `en.json`, `es.json`, 07 and the menu tests, ordered above. PR 343 (APP-256, APP-258, TEST-25): `SavesTest.kt`, whose menu taps (`menu.saves`) stay valid; no change needed there. Unmerged branches that touch `Menu.kt`, `AppRoot.kt` or the menu tests are leftovers of merged work (APP-111, APP-148, APP-161, APP-206). Uncommitted work in other worktrees was not all checked.

## The result
- **Main menu, large buttons:** Campaign, Single player, Play online, Warband builder.
- **Main menu, small buttons:** Load match, Map builder, Library, Quickstart rules, Options. Christian's list does not name these five. Load match stays on the main menu, first of the small ones, because a saved match can also be a campaign game or one for two players.
- **Single player:** Skirmish, Quick match, Warband vs warband, Odds calculator, all large, with ← at the top left (and the system Back) to the main menu.

## Steps
1. **`MenuModel.of` (`Menu.kt`).** A third list, `solo`:
   - `main` = `campaign` (only when the `campaign` parameter is true, as now), `solo`, `online` (only with a relay, as now), `builder`;
   - `solo` = `play`, `quick`, `sim`, `calc`, without those in `hidden`;
   - `more` = `saves`, `maps`, `library`, `guide`, `options`, without those in `hidden`.
   `tile()` looks in all three. The screen names and the `menu.<screen>` test tags do not change; `solo` is the new one. Rewrite the KDocs of `MenuModel`, `MenuScreen` and `MainButton`.
2. **Load match as a small button (`MenuTile`).** With a save, its note is the first of the three rows ("700 · Scenario I · Turn 2"); the warbands are in the list it opens. With none, it is greyed and off, and says so, as now. Keep `ui.menu.load.desc` as its click label. In landscape the note shows only from 120 dp of width, as for the others. Take the three-row case out of `MainButton`; `MenuModel.loadOf` stays, `Saves.kt` uses it.
3. **`SoloScreen(onBack, go)` (`Menu.kt`):** `ScreenFrame` with the title Single player, centred, and the four `MainButton`s filling the rest: one row in landscape, two by two in portrait, no scrolling (page scroll below `fitsWithoutScroll`, as the menu).
4. **`AppRoot.kt`:** `shown == "solo"` draws it, ← to `menu`. ← from Skirmish, Quick match and Odds calculator goes to `solo`. Warband vs warband is drawn per platform: `go("solo")` in `MainActivity.kt` and in `wasmJsMain/Main.kt`. Unchanged: after a match the app returns to the main menu (or the campaign), "Quick match again" to Quick match, and the builder to where it was opened.
5. **`MenuScreen` layout:** the rows come from the lists' sizes, so check only that five small buttons (four on the web, with no Library) fill the last row in portrait, Options alone on it when they are odd. `tight` was for seven rows; remove it if no size needs it now.
6. **Texts (EN, ES):** `ui.menu.solo` "Single player" / "Un jugador"; `ui.menu.solo.note` "Skirmish, quick match, simulator, odds" / "Escaramuza, rápida, simulador y azar" (a note has 44 characters at most). Icon for Single player: ⚔, as Skirmish; no new glyph, which the web page's fonts might lack.

## Tests
- `MenuModelTest`: the three lists in order, with and without relay and campaign; the text limits over `solo` too; the Load match rows.
- `MenuFitTest`: the new order at every size already there, with campaign on by default as in the app; Load match small: its one row shown where there is room, greyed with no save; one width and height for the large buttons. New: the Single player screen at the same four sizes, EN and ES.
- New, beside `MapsReturnTest`: menu > Single player > each of Skirmish, Quick match and Odds calculator > ← is Single player > ← is the menu.
- To adapt: `MapsReturnTest` (`menu.play` is now behind `menu.solo`, one more ← on the way out), `StoresTest.aScreenTheDeviceLacksHasNoTile` (counts), `CampaignUiTest.theMenuShowsItWhenItsScenariosAreThere` (`main`, not `more`).

## Checks
`:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. No engine code: no engine suite (the text catalogue test runs in CI). On the built web page once: the menu and Single player in landscape and portrait, ← from Warband vs warband.
**Phone test (07):** rewrite APP-122 steps 1 to 3 for the new order, and in steps 4, 8 and 10 open Skirmish, Quick match and Warband vs warband from Single player; the same path in smoke steps 2 and 20, and wherever 07 opens these from the main menu.

Commit: `APP: APP-265 the menu in Christian's new order, with a Single player screen`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 28 11:56 AM | 12:09 PM Lima | 13m | 792bcb1f | Done; PR in 08 |

## Outcome (2026-12-28)
**Intent:** the menu in Christian's order, with a Single player screen.
**Applied:** as planned. One change found while testing: large buttons allow a title of three lines, or "WARBAND CONTRA WARBAND" was cut off on a small landscape screen. `tight` was not needed. Checked on the emulator (Android) and the built web page, landscape and portrait, ← from Warband vs warband. Phone test: 07 "APP-122" steps 1 to 3.
