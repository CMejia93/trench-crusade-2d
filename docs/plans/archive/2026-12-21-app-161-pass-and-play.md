# APP-161: Pass and play, two people on one phone (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [THREAD] [Opus], 4-6 h. No server and no account: it needs nothing from BUILD-21 or APP-108.

## Today
`InteractiveSession(seats = setOf(0, 1))` already asks each choice of its seat (`promptSeat`, `promptFor(side)`), checks the answer's `seat`, and gives each side its own `viewFor(side)` and `options(side)` (APP-105, `TwoSeatSessionTest`). Undo is off with two seats. No screen starts such a match: `NewMatch.session` (`Device.kt`) always makes one seat, and `GameScreen` reads the human side everywhere.

## Decisions taken (Christian may change any)
- Setup gets one choice, "Opponent: AI / Pass and play". With Pass and play the AI style is hidden, and the second player picks the other warband from the same list.
- The curtain comes up only when the asked seat changes: "Pass the phone to <warband>" with one button. The table is hidden behind it, since hidden setups (mines, explosives) are secret.
- For short answers in the other player's turn (a reaction, spending markers) the curtain is the same. An Options switch, "Skip the curtain", on for people who do not mind.
- The log and rolls show both sides, as today.

## Steps
1. **Setup and `NewMatch`:** a `seats` field; saved and resumed matches keep it (`MatchRecord`), with a test that a resumed two-seat match asks the same seat.
2. **The seated screen:** `GameScreen` takes `seat`: view, prompt, options, answers and "mine/theirs" colours all come from it. Search for every read of `humanSide`, `view`, `prompt` in `app/src/commonMain`. For one seat nothing changes: the existing app tests are the check.
3. **`Fx.byAi`, `Fx.text`, `EndNote.mine`** are relative to `humanSide`: turn them round for seat 1 with the code `HostSeat` uses (APP-106); share it, do not copy it.
4. **The curtain:** shown when `promptSeat` differs from the seat on screen; nothing of the old view is drawn under it; animations finish first.
5. **Ending:** one screen with both results ("<warband> wins"). Undo hidden.
6. **Tests:** a Robolectric test plays a Turn of a two-seat match through the curtain with answers from both seats, and checks that a hidden mine of seat 0 is not in what seat 1's screen draws. The web page's `SoloHost` keeps one seat: hide the choice there unless it works with no extra work.
7. Texts in English and Spanish. `python tools/quicktest.py --run`, app compile, `:app:testDebugUnitTest`.

Commit: `APP: APP-161 pass and play`.

**Order:** before APP-108, which needs the same seated screen (step 2). Not locked. **Phone test:** one line in 07 (`APP-161`): two people play a full Turn each on one phone; the curtain comes at each change of player and shows nothing of the other side.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| APP-161 (cloud thread, tests on the PC) | 2026-12-22T03:51:00-05:00 | 2026-12-22T04:07:34-05:00 | 16m | 742206bc, 32b2e405, c3c89c38 | done; stale check: small drift |

Started 2026-12-22T03:51:00-05:00 · Resolved 2026-12-22T04:07:34-05:00 · Elapsed 16m · Active 16m

## Outcome (2026-12-22)
**Intent:** two people play a match on one phone, with no server, and neither sees the other's secrets.

**Applied solution:** Skirmish has an Opponent drop-down (The AI / Pass and play); with Pass and play the AI style is hidden and player 2 picks a warband from the same lists. `NewMatch.seats` starts the two-seat session.
- `SeatDriver` (engine, `play/`) is one seat of the session as a `GameDriver`, so `GameScreen` draws whichever seat it is given without a `seat` parameter. It is an `InteractiveSession.Watcher`, so animations and notes are turned round by the code `HostSeat` uses.
- `PassAndPlayScreen` (`PassAndPlay.kt`) puts up the curtain when the asked seat changes and what is playing has ended. The match screen is out of the composition while the curtain is up. Options > "Skip the curtain" changes seats at once.
- The end of the match is one text naming the warbands (`sharedSummary`). Undo stays off.
- Tests: `SeatDriverTest` (engine), `PassAndPlayTest` (a Turn through the curtain, hidden charges, the end), `SetupStateTest`, `SetupFitTest`, `OptionsTest`.

**Choices made while building:** a random opponent is not offered in Pass and play; two equal lists are named "(1)" and "(2)"; the choice is hidden on the web page, whose game runs in a Worker for one seat; your side is always your own colour, so the colours swap with the phone; your chosen avatar is not shown in these matches. The 3D table is built again after each curtain.

**Differences from the plan:** nothing in the app saves a match to resume on Android, so step 1's resume is covered by an engine test on `MatchRecord` only.

**Left out:** nothing. **Phone test:** APP-161 in 07.
