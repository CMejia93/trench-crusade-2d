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
