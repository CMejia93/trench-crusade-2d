# APP-248, APP-249: figures that failed to load, and autosaves with the page opening on the menu (plan)

Written against d6e9cc4 (planning conversation). No code changed.

**Lane, model, size:** two items, a pull request each, no gate. APP-248 [CODE] [Sonnet], 30-45 min. APP-249 [THREAD] [Opus], 75-100 min (compare APP-211, 49 min).
**Waits:** none, in either order: they share no file. No `PROTOCOL` change.
**Collisions checked (d6e9cc4):** APP-247: `en.json` and `es.json`, other keys, ordered. APP-246: `GameScreen.kt`, other lines, ordered. Open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, the texts, other lines. PRs 291, 287, 279, 264, every finding of 06 and the unmerged branches: no shared file (`claude/app-240` is merged already). Uncommitted work in other worktrees cannot be seen.

## Christian's finding (2026-12-27)
"made a skirmish match. I installed the app from Brave, closed the window and opened it again and it got me to the same match but the model sprites were not loaded. When exiting the website, next time a player reconnects they should be brought to the main menu. Also this match should have been autosaved, so if I close the window I can continue next time from the autosave file. Keep autosaves per not complete match (up to three matches at a time)."

## What was seen
- **The figures.** In his picture every unit is the stand-in figure (`figurePicture`), so no sheet was known. Seen again on the live page (0.2.1211) by making one request for `sprites/index.json` fail after a reload: every unit is a stand-in in 3D and a number in the unit list, and the page never asks again. `SiteFigures.folders()` (`Platform.web.kt`) keeps an empty list when the request fails, and `WebSheets.opened()` then takes the list as known. Without a failed request the reopened match had its figures. Why his request failed is not known.
- **The match.** `WebRoot` (`Main.kt`) goes on with the match of `WebMatch.saved()` before the menu is shown. The browser keeps only that one: a new match writes over it, and End match forgets it. Android keeps nothing unless Save match is pressed.

## APP-248: the figures are asked for again
1. **Common code, `askAgain`** (`UnitFigure.kt`): runs a load up to 3 times, waiting 0.5 s and then 2 s, and gives null after the third. `fetchBytes` for `sprites/` and `terrain/`, and `fetchPicture`, go through it. A 404 is not asked again. Each failure is one console line: the path, and the status or the error.
2. **`SiteFigures.folders()`** keeps the list only when it came and could be read, behind a `Mutex` so that two callers make one request. Until then `foldersNow()` is null.
3. **`Figures`** (`UnitFigure.kt`) keeps an idle row only when there is one: a failed load is not remembered. `UnitFigure` asks again when the figure is next shown.
4. **`WebSheets`** (`Table3d.web.kt`): a sheet whose idle row or whole picture did not come leaves `asked` after 10 s and `arrived` goes up, so an open table asks again. The same for the list of sheets. Never more than one round at a time for a sheet, and none once the table is closed.
5. **Tests** (host, common code): `askAgain` with a load that fails once, always, and with a 404; `Figures` with a source that fails the first time gives the figure the second. By hand on the built page (`tools/serve_web.mjs`), as above: reload, make the first `sprites/index.json` fail, then a `sprites/sheets/*.webp`: the figures come within a few seconds in the unit list and in 3D.
6. **07:** none.

Commit: `APP: APP-248 figures that did not load are asked for again`.

## APP-249: autosaves, and the page opens on the menu

### Decided
1. **The page always opens on the main menu,** after a reload too. Load match shows the newest match, so going on is two taps. On Android a screen that is only made again (turned, back from another app) stays in its match, as today.
2. **Every match on one device saves itself:** against the AI, pass and play, and campaign games, on the web and on Android. Not online matches, which have Resume.
3. **One autosave for each unfinished match, at most three.** A fourth match drops the one played longest ago, without asking; one marked as refused goes first. The matches saved with Save match (at most 10) are apart and are never dropped.
4. **End match, Back and closing the window keep the autosave.** Game Over and Concede delete it. Restart replaces it, and so does starting the same campaign game again.
5. **Save match stays,** as a point to come back to: going on from it writes the match's autosave, never the save itself.

### Steps
1. **`MatchStore`:** a second set of saved values, "autosaves", with the same two entries for each match (`SavedMatch` and its record) and `MAX_AUTO = 3`. `autosave(d, m, record)`, `autosaves(d)`, and `record`, `delete` and `refuse` that take which set. The limit is applied when a match first saves itself. With no room in the browser: one toast for each match, and the match goes on.
2. **The title** goes in `Holder` with the match (`enter`), in place of `MatchStore.play` and `playing`: two windows of the page share the saved values, and each needs its own.
3. **`MatchSaver.auto()`**, silent, the entry made as `save()` makes it.
   - **Android** (`DeviceKeeper`): at each new choice of a player, when the record also holds what the AI did, and in `MainActivity.onStop`. Written as text off the screen's thread, one at a time, the newest wins.
   - **Web:** at each record the Worker sends. The text is stored as it came; it is read only once for each match and after a Restart, for its id. A window closed during the AI's turn then goes on from the last answer.
4. **`WebMatch`:** it is given where its records go. The app passes the autosave; without one it keeps its two keys as today, which `WebTest` and `tools/test_web_host.mjs` use. `forget()`, `onLeft` and a load given up never delete an autosave.
5. **`WebRoot`:** no `web.resume` before the menu. A match left in the two old keys (`tc.match.record`, `tc.match.ticket`) becomes an autosave once, with the old title, and the keys are deleted. A record that cannot be read is only deleted.
6. **Over, left, started again:** `MatchSaver.over()` deletes the match's autosave and, as today, its save. Its first line reads the record only when there is one of either. `onSwap` after a Restart deletes the autosave of the match it replaces; after an Undo the id is the same. An Undo from Game Over saves again at the next choice.
7. **Menu and list:** the Load match tile and `SavesScreen` show both sets, newest first; an autosave's card has "Autosave" / "Autoguardado" before its date. Deleting one asks as today. A match with both has two cards. The list's keys need the set's name too, since both have the same id.
8. **Texts,** English and Spanish: `ui.leave.text` and `ui.hud.pause.end.text` say that the match can be gone on with from Load match. The online ones stay.
9. **Tests.**
   - `SavesTest`: a fourth autosave drops the oldest, a refused one first; ten saves and three autosaves together; no room; Save match and the autosave of one match apart; the list at 800 x 360 and 360 x 800.
   - `SavesTest`, a match through `AppRoot`: play, End match without saving, load it from the menu: the same table and choice, against the AI and in pass and play. Concede leaves none. Restart leaves one. Undo leaves one.
   - `CampaignUiTest`: a campaign game left and loaded is still that campaign's game.
   - `WebTest`: records go where they were told, and the match goes on from one.
   - By hand on the built page: a match, the window closed in the player's turn and in the AI's, reopened: the menu, then the match from Load match. Three matches, then a fourth. An old key turned into an autosave. Two windows with a match each.
10. **Measure:** the time of one autosave late in a match, on the page and on the emulator. Over 16 ms on the screen's thread: move the work off it or write less often, and note it here.
11. **07,** smoke step 13: after "Save match", add: leave a match with End match and without saving, close the app and open it again: the menu, and Load match has it as an autosave.

Commits: `APP: APP-249 a match saves itself, three at a time`, `APP: APP-249 the page opens on the menu`.

## Execution log (APP-248)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-27T16:38:00-05:00 | 2026-12-27T17:08:00-05:00 | 30m | baa71c0, PR 311 | done; stale check: small drift |

Started 2026-12-27T16:38:00-05:00 · Resolved 2026-12-27T17:08:00-05:00 · Elapsed 30m · Active 30m

## Execution log (APP-249)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-27T06:30:00-05:00 | 2026-12-27T07:36:00-05:00 | 1h 6m | 9a14abdc, PR 300 | done; stale check: small drift |

Started 2026-12-27T06:30:00-05:00 · Resolved 2026-12-27T07:36:00-05:00 · Elapsed 1h 6m · Active 1h 6m

## Outcome, APP-249 (2026-12-27)
**Intent.** A match is never lost by closing the app or the page: each unfinished one can be gone on with from Load match, and the page always opens on the menu.

**Applied solution.**
- `MatchStore` has two sets (`SaveSet`): the saves (10) and the autosaves (3). `autosave` writes the new one and drops what makes way in one step, and puts everything back when there is no room. `Holder.title` and `Holder.saver` go with the match.
- `MatchSaver.auto()` writes when the match has come further. **Android:** from a new engine hook, `InteractiveSession.onAsked`, on the game's thread, just after the choice is on the screen; and in `MainActivity.onStop` and on leaving. **Web:** at each record of the Worker (`WebMatch(keep = ...)`).
- `WebRoot` opens the menu and turns the two old keys into an autosave once.
- Tests: `SavesTest`, `CampaignUiTest`, `SavedMatchTest` (`onAsked`), `?keep` in `WebTest` (`webHostTest`). By hand on the built page: closed in the player's choice and in the AI's deployment, an old key, two windows, a fourth match, End match, Restart, Concede.

**Different from the plan.**
- The autosave replaced by a Restart is deleted when the new match first saves itself, not at the Restart: a window closed in between loses nothing.
- On Android an app closed for good (not only turned) now forgets its stopped match, so the next open is the menu.
- The date has a line of its own on every card, since "Autosave" and the date did not fit beside the score. An old key's card shows no Turn and no score until it is played: its record does not say them.
- `ui.options.confirm.note` no longer says that Back abandons the match.
- One code commit, not two: the parts do not compile apart.

**Measured.** A record is 25,000 to 57,000 characters. Page: storing 27,000 took 0.1 ms, 400,000 under 1 ms. Android: writing the text late in a match (120 answers, 900 ducats) took 2 to 3 ms on the PC's JVM. It was not measured on the emulator: it runs on the game's thread, and on the screen's only once, when the app goes to the back or the match is left.

**Left out.** Nothing.

**Phone test.** 07, smoke step 13.

## Outcome, APP-248 (2026-12-27)
**Intent.** A figure's picture that fails to load once comes a moment later, instead of staying a stand-in until the page is reloaded.

**Applied solution.** As planned: `askAgain` and `NotThere` (`UnitFigure.kt`); `Figures` keeps only a row that came; `SiteFigures.folders()` keeps only a list that came and could be read, behind a `Mutex`; `WebSheets.ask` asks for a sheet again after 10 s while the table is open, and the list of sheets too. `FigureRetryTest`. By hand on the built page in Chromium: with the first `sprites/index.json` and three tries of every `sprites/sheets/*.webp` made to fail, the list came on the second try and every sheet on the fourth.

**Different from the plan.** The console lines start `TC-load` (`NoHardcodedUiTextTest` reads two words in a row as a screen text). Closing the table no longer forgets which sheets a round is still running for, so a sheet never has two rounds.

**Left out.** Nothing. **Phone test.** None.
