# APP-210, APP-211: Concede and a pause menu that fits, save and load a match (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** two threads in this order (both change the pause screen). APP-210 [CODE] [Sonnet], 45-60 min. APP-211 [THREAD] [Opus], 2-3 h.

## Christian's findings (2026-12-23)
- Smoke step 17: "concede option missing".
- "pause menu, on landscape end match button displays shorter than the othes, use two rows for the buttons if neccesary".
- "remove rematch option from main menu, replace with save and load match."

## APP-210: the pause screen
The cause: `HudPauseScreen` (`HudGameMenu.kt` ~40) is one column of 7 or 8 buttons, taller than a phone on its side. `InteractiveSession.concede(side)` exists (APP-107), but no screen calls it.
1. Under 480 dp of height the buttons go in two columns up to 560 dp wide, all one size, Resume across the top; in portrait one column as today. If they still do not fit (large font), the block scrolls.
2. **Concede** (crimson), between Restart and End match. It asks "Concede this match? Your opponent wins." and then the normal Game Over shows, with its result, deeds and Play again. End match still leaves with no result.
3. `GameDriver.concede()`: `InteractiveSession` and `SeatDriver` for the seat that holds the phone; `RemoteSession` with a new frame that concedes and keeps the line open, so Game Over arrives (`Leave` closes it).
4. The Game Over text for this case: "You conceded." / "<warband> conceded." in place of "a player left the match" (`net.gave_up`, kept for a player who left). English and Spanish.
5. Restart and End match open one dialog with both choices today; each gets its own question.
6. Tests: every pause button has one height and is inside the screen at 800 x 360, 891 x 411 and 360 x 800, with and without a keyboard; Concede from the screen reaches `Prompt.GameOver` with the other side the winner, against the AI, in pass and play (the right seat) and through `SoloHost`.
7. 07, smoke steps 13 and 18: the two columns, Concede.

## APP-211: save and load in place of Rematch
`MatchRecord` (APP-107) already writes a whole match (lists, table, every answer) and plays it again up to there; Undo does the same. Its seed comes from `MatchPapers` (two devices); a match on one device has a plain `seed`.
1. **Engine, `SavedMatch`** (`play/net/`, beside `MatchRecord`, sharing its fields): seed, sides, people, warbands, scenario, board, `Played`, plus the app version, the date, the Turn, the score, and a short digest of the state (Turn, side to act, every model's place, status and markers, Victory Points). `session(data)` replays it.
2. **It must come back the same.** After the replay the digest is compared. If it differs (a newer app changed a rule or the AI), the match is not opened: "This match was saved by another version of the game and cannot go on." It stays in the list, marked, until deleted. No migration.
3. **Measure the load:** a finished 5-Turn match at 800 on the PC, and on the emulator. Over 1 s it shows "Loading…" off the UI thread, with ✕. Over 10 s on the emulator: stop and note it as a finding.
4. **Store:** `MatchStore`, like `TableStore`, in the device's saved values "matches", at most 10. On the web, first see that `SoloHost`'s `save` text reaches the page and how much a browser keeps; `save` false shows "no room".
5. **Save:** in the pause screen, "Save match", in both kinds of match on one device, whenever the player has a choice to make; at any other moment it saves up to the last answer. A toast says so and the match goes on. Saving the same match again replaces its entry. Not in an online match.
6. **Load:** the main menu's middle tile becomes "Load match" with the newest save's three lines (format and scenario, you, opponent) and its Turn; greyed with "No saved matches" when there are none. It opens a list, newest first: names, scenario, Turn, score, date; tap loads, 🗑 asks and deletes. Loading keeps the entry; a match that reaches Game Over deletes its own.
7. **Rematch goes:** its tile, `MenuModel.Rematch`, `ui.menu.rematch*` and what only it used. "Play again" at Game Over stays.
8. Tests: save in the middle of an Activation, a Dash and a prompt, load, and both sessions play on alike to the end with the same answers; your own map and pass and play; a changed digest is refused; `MenuFitTest` and `MenuModelTest` for the tile; the list at 800 x 360 and 360 x 800.
9. 07: one smoke line in step 13: save, End match, Load match, the same table.

Commits: `APP: APP-210 Concede, and the pause menu fits`, `SIM: APP-211 saved matches`, `APP: APP-211 save and load in place of Rematch`.

## Execution log (APP-210)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T01:26:03-05:00 | not recorded | not recorded | none | stopped by an error while reading the code |
| 2 | 2026-12-23T02:41:45-05:00 | 2026-12-23T02:55:56-05:00 | 14m | 81cb399 (PR 217) | done (Opus, tagged Sonnet) |
| 3 | 2026-12-23T03:37:18-05:00 | 2026-12-23T03:37:58-05:00 | 1m | test only | fix: CI 51285447498 (`PassAndPlayTest` read the planted charges before the view had followed) |

Started 2026-12-23T01:26:03-05:00 · Resolved 2026-12-23T03:37:58-05:00 · Elapsed 2h 12m · Active 15m (sessions 2 and 3)

## Execution log (APP-211)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T03:41:17-05:00 | 2026-12-23T04:30:00-05:00 | 49m | 6921ae9, 90fc581, 5ff0a32, 3b0d1d7 (PR 222, not merged) | paused at step 3: a load takes 34 to 46 s on the emulator (APP-223). Steps 1, 2 and 4 to 9 are built and tested. As built: an 11th save is refused with a message, the oldest is not dropped; the Classic layout has no pause screen, so no Save there |
| 2 | 2026-12-24T00:31:25-05:00 | 2026-12-24T06:01:00-05:00 | with APP-223's session 4 | 95e85908 | done: merged after APP-223 |

Started 2026-12-23T03:41:17-05:00 · Resolved 2026-12-24T06:01:00-05:00 · Elapsed 26h 24m · Active 49m (session 1; the rest is under APP-223)

## Outcome (APP-210, 2026-12-23)
**Intent.** The pause screen had no way to concede, its last button was squeezed on a phone held sideways, and one question served both Restart and End match.

**Applied solution** (81cb399, PR 217).
- `HudPauseScreen`: under 480 dp of height two columns up to 560 dp wide under Resume, else one; all buttons one size; the block scrolls if it still does not fit. Restart, Concede and End match have a question each (`PauseAsk`). Concede is greyed once the match is over.
- `GameDriver.concede()`: `InteractiveSession` for its own side, `SeatDriver` for the seat that holds the phone, `RemoteSession` with `ClientFrame.Concede`, which leaves the line open. `Concession.left` marks a player who left, who keeps `net.gave_up`. `PROTOCOL` is 6, so a `MatchRecord` of an older app is refused.
- Game Over: "The AI wins. You conceded.", "You win! <warband> conceded.", and in pass and play "<warband> wins. <warband> conceded."

**Tests.** `HudLayoutTest` (buttons at 800 x 360, 891 x 411 and 360 x 800, with and without a keyboard; Concede against the AI to Game Over), `PassAndPlayTest`, `SeatDriverTest`, `SoloHostTest`, `LoopbackMatchTest`.

**Left out.** The Classic layout has no pause screen; its ✕ keeps the old question, without Concede. **Phone test:** smoke steps 13 and 18.

## Outcome (APP-211, 2026-12-24)
**Intent.** Save and load a match, in place of the main menu's Rematch.

**Applied solution** (95e85908, PR 222).
- Engine: `MatchRecord` holds the match (`MatchPapers.ownSeed` for one device), `MatchMark` the digest of the table at the last choice, `SavedMatch` the entry of the list. `InteractiveSession.agrees` is false when a replay does not come to that table: the match is refused in words and marked in the list.
- App: `MatchStore`, at most 10; `Saves.kt`, the list; Save match in the pause screen, against the AI and in pass and play; Load match is the menu's middle tile. On the web the record comes from the Worker, which does the same check, also when a page is reloaded.
- Rematch, its tile and its texts are gone; Play again at Game Over stays.

**Differs from the plan.** An 11th save is refused with a message, the oldest is not dropped. The load time was its own item, APP-223.

**Tests.** `SavedMatchTest`, `SavesTest`, `MenuFitTest`, `MenuModelTest`, `HudLayoutTest`.

**Left out.** The Classic layout has no pause screen, so no Save there. **Phone test:** smoke step 13; APP-122 steps 1 to 3 and APP-200 step 2 name Load match.
