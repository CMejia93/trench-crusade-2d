# APP-233: the main menu: Play online beside Skirmish and Quick match, and the map builder (plan)

Written against d974ac02 (main, 2026-12-24, the planner). No code changed or run. Christian, 2026-12-24: "reorder the main menu to show online game at the same level of importance as skirmish and quick play"; the map builder: "Add it to main menu title too".

**Lane, model, size:** [CODE] [Sonnet], 1-1.5 h. Any day: it does not touch the table.
**Collisions checked (d974ac02):** APP-120 (P2a-P2c, built, not on `main`): `AppRoot.kt`, any order, the second to merge rebases. APP-231, SIM-48, APP-234, SCENARIOS-18: no shared file. `Menu.kt` on `claude/app-200` and other old branches: leftovers of squashed PRs.

## Today
- `Menu.kt`: `MenuModel.main` has Skirmish, Load match, Quick match. Play online is a slim bar of its own under them (`online`, `OnlineButton`), only where there is a relay.
- The map builder opens only from Skirmish (`AppRoot`: "maps", which always goes back to "play").

## Steps
1. **Failing tests first** (below).
2. **`MenuModel.of`:** `main` = Skirmish, Play online, Quick match, Load match, all of one size and look. With no relay Play online is left out and the other three stay in that order. The field `online` and `OnlineButton` go. Its note still says "Resume against {name}" when a match waits.
3. **`MenuModel.more`:** a seventh tile after Warband builder: screen "maps", title "Map builder" (ES "Creador de mapas"), note "Build your own tables" (ES "Haz tus propias mesas"): keys `ui.menu.maps`, `ui.menu.maps.note` in both catalogs, sorted.
4. **`MenuScreen`, wide:** one row of four large buttons, one row of the small ones (seven; six on the web, which has no Library).
5. **`MenuScreen`, portrait:** the large buttons in a grid of two by two (three: stacked as today), then the small ones two to a row, a last one alone filling its row. If 360 x 640 does not fit without cut-off text, put three small ones to a row there. No scrolling where there is none today.
6. **`AppRoot`:** `mapsReturn`, as `builderReturn`: from the menu the map builder goes back to the menu, from Skirmish to Skirmish. Either way the map last edited is the one picked in Skirmish (`Holder.setupMapId`).
7. KDoc of `MenuModel` and `MenuScreen`; `docs/07-phone-tests.md`: APP-122 step 1 and smoke step 2 where they name the order.

## Tests
- `MenuModelTest`: the order with and without a relay; seven small tiles; the length budget covers the new texts in both languages.
- `StoresTest.aScreenTheDeviceLacksHasNoTile`: the counts.
- `MenuFitTest`: rows as in steps 4-5 at its sizes, with a match, without, and with the update banner. The relay may be missing in the test build, so `MenuScreen` takes the model's `online` from a parameter with today's value as its default, and the sizes run with it on and off.
- App: the map builder opened from the menu goes back to the menu, from Skirmish to Skirmish.
- App compile, `:app:testAndroidHostTest`, `I18nCatalogTest`, CI.
- **Pictures:** the menu at 891 x 411, 640 x 360, 411 x 891 and 360 x 640, attached to the report. Go on without waiting.

Commit: `APP: APP-233 Play online among the main buttons, the map builder in the main menu`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
