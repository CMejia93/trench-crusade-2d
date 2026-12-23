# APP-223: a saved match loads fast (plan)

Written against 398fbe9b (main) and afdf48bb (`claude/project-thread-g6k89t`, PR 222: APP-211, not merged), 2026-12-23, the planner. No code changed or run.

**Lane, model, size:** [THREAD] [Opus], 2-3 h, in APP-211's thread, on its branch: it changes files only that branch has. Christian, 2026-12-23, on APP-211: "Hold until loading is faster". PR 222 merges when this passes.

## The finding (APP-211 step 3)
Late 800-ducat matches load in 34 to 46 s on the PC's emulator (debug build), 3 to 4 s on the PC. The limit is 10 s. A phone was not measured.

## Where the time goes (read in the code, with the finding's profile)
A load plays the match again (`InteractiveSession.ask` answers from `replay`), and works out what the record could say:
- The AI thinks again: `HeuristicAi.pickAction` is 36% of the samples.
- Every replayed choice of the player still builds its whole prompt (`askAction`): odds, explanations, blocked climbs, `reachView` (14%).
- `legalActions()` runs in `Game.play` before every action and again in `applyAction` as a check.

Undo replays the same way, so it gains the same.

**What must stay true:** the AI's small random tie-breaks (`Ai.kt` 422 and 772) draw from the game's own dice. An AI choice that is not worked out again must still move the dice on by as many draws, or every later roll changes.

## Steps
1. **Measure first.** Extend "a whole match at 800 loads in good time" (`SavedMatchTest`) to print the time in `pickAction`, `pickModel`, `askAction` before `ask`, `legalActions` and the rest, for one match saved late. Same match and numbers after each step below; put the table in the Outcome.
2. **`SeededRng`** counts its draws (`drawn`) and can `skip(n)`: each draw adds one constant to the seed, so a skip is one multiplication. Test: skip(n) then a roll equals n draws then that roll, for bounds that draw again too.
3. **The record keeps the picks.** `InteractiveSession` wraps both seats in a small `Player` that notes, in order, every `pickModel` and `pickAction` that did not ask a person: the AI's, and the player's own that settle themselves (one candidate; only End left). Each `Pick`: how many answers had been given (`steps.size`), the answer (`AnswerDto`, which has models and actions already), the draws it took, and for End whether other ACTIONS were legal (`endChosen`). The AI's answers inside an action (Blood Markers and the like) are worked out again, as today: they draw no dice.
4. **The replay reads them.** At a pick, the next entry with the same count of answers is taken and the dice skip its draws. With no such entry a person was asked, and the next recorded answer follows.
5. **No prompt is built for a recorded answer:** `askAction` takes it before it builds anything.
6. **No `legalActions()` in a replay that has picks:** neither in `Game.play` (step 3 has what it needs) nor in `applyAction`'s check, by one internal flag on `GameState` that only the session sets, off again before the first live choice. Point shots and exact moves lose their check there too.
7. **Safety.** The mark compared at the end (`MatchMark`) also takes the number of draws, so dice out of step are refused. An exception while replaying a saved match counts as "does not agree": the refusal text, not a crash card. A record with no picks replays as today, checks and all.
8. **Where it is written:** a field with a default in `Played`, for a match against the AI and for two people on one device; not sent in an online match. Undo hands on the picks up to its cut (those noted with no more answers than are kept). Note the size of a late save before and after, and what a browser holds for 10 of them.
9. **Measure on the emulator,** the same way as the finding (debug build, Turn 5 of 5 at 800, twice), and an Undo there late in the match. **Gate: at most 10 s; aim for 5.** Passed: finish APP-211 (its log, 03, 07) and merge PR 222. Not passed: stop, write what is left in the Outcome with a new profile, and leave PR 222 open. Do not start on `dijkstra` here: it is shared by all movement and the AI, so it would be an item of its own.

A gain to note in APP-211's Outcome: a save no longer depends on how the AI thinks, so an update that changes only the AI does not make it unreadable. A changed rule still can.

## Tests
- `SavedMatchTest` as it is, all green: saved at each kind of choice, loaded, and played to the same end.
- New: loaded with picks and with the picks taken out, a match gives the same table, log, history and rolls. A pick changed by hand is refused, one with an impossible action too, without a crash.
- Undo late in a match, twice in a row, then on to the end: the same game as without picks. Saving after a load and after an Undo keeps the whole list.
- A 700 match on each of three maps, one with Faithful Followers, one with a point shot, one of two people.
- `SoloHostTest`, `MatchResumeTest`, `LoopbackMatchTest`; the determinism tests of the engine; `python tools/quicktest.py --run`. The simulator without a session plays exactly as before.

07: APP-211's own lines cover it; add the wait to the smoke step ("opens within about 10 seconds").

Commits: `SIM: APP-223 a match keeps the AI's choices`, `SIM: APP-223 a load builds no prompts and checks nothing twice`.

## For the branch
APP-223's finding is planned here and in 03. When main is merged into the branch, drop its line from 06, take main's "Next free" and main's 03 line for APP-211.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
