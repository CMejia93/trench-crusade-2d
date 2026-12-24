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
| 1 | 2026-12-23T04:56:12-05:00 | 2026-12-23T06:06:00-05:00 | 1h 10m | 577320c, e69148b, 1585bb3, 6ace30a, 04a5add (PR 222) | part: steps 1 to 8 built with their tests, CI green; the PC went away before step 9 |
| 2 | 2026-12-23T17:45:15-05:00 | 2026-12-23T18:04:00-05:00 | 19m | f6dfdae (main merged) | wait: CI green, the PC offline |
| 3 | 2026-12-23T23:12:10-05:00 | 2026-12-24T00:06:00-05:00 | 54m | b720383 (main merged), this docs commit | part: step 9 begun, one load 9.3 s; paused by Christian and handed to the secondary account ("Handoff") |
| 4 | 2026-12-24T00:31:25-05:00 | 2026-12-24T06:01:00-05:00 | about 45m, with a 5 h wait for Christian's answer | 95e85908 | done: step 9 settled by Christian ("Merge now") |

Started 2026-12-23T04:56:12-05:00 · Resolved 2026-12-24T06:01:00-05:00 · Elapsed 25h 9m · Active about 3h 8m

## Handoff (2026-12-24, to the secondary account)
Christian paused all work and moves it to the secondary account. Branch `claude/project-thread-g6k89t`, PR 222 (APP-211 and APP-223 together), open, **not to be merged before the gate of step 9 is passed** (Christian, 2026-12-23: "Hold until loading is faster"). The main account pushes nothing more to it.

**Done.**
- Steps 1 to 8. The game's picks go through `PickMemory` (`Simulator.kt`); `InteractiveSession` keeps them as `Pick`, a file as `PickDto` in `Played.picks`; `SeededRng.drawn` and `skip`; `GameState.apply(checked = false)` for a known action, in place of the flag of step 6; the mark holds the number of draws.
- Differences from the plan: a player's only candidate is not noted (it costs nothing to find again), only a lone End is; `MatchRecord` leaves the picks out of an online match, and a guest's dice check drops any it is sent.
- CI green on b720383 (main up to 96fc9f6b merged: online play, module split, Gradle 9.5.0). On the PC, f6dfdae: 14 engine classes, 85 passed.
- `quicktest.py --run` was not run (CI ran instead). The wasm compile and `webHostTest` passed on the PC only at 7412d34, before APP-223; later commits have only CI's.

**Measured** (800 ducats, debug build on Medium_Phone_API_37.0; before: APP-211's numbers).

| What | Before | Now (f6dfdae) |
|---|---|---|
| `SavedMatchTest`'s load on the PC | 5.2 s (577320c) | 0.4 s |
| Scenario XII, seed 12, Turn 5 of 5, first load | 45.6 s | 9.3 s |
| The same, second load | 42.0 s | not measured |
| Scenario I, seed 11, Turn 4 of 4, both loads | 36.5 s, 33.7 s | not measured |
| Undo in the loaded Turn 5 match, twice | not measured | at most 1.8 s and 1.5 s |
| Size of the save in `SavedMatchTest` | 30 KB | 47 KB with 146 picks |

The 9.3 s was taken while another thread was building, and it is one load close to the limit: it does not settle the gate.

**Left, in this order.**
1. Step 9 on the PC with no build running: both loads of Scenario XII and of Scenario I, and two Undos. Gate: every load at most 10 s. A build of the branch's newest commit is better than the kept one, which is older than the last merge.
2. Not passed: stop, put a new profile and what is left in the Outcome, leave PR 222 open.
3. Passed: merge main again and wait for CI. Then close out both items: Outcome here (with the note on AI updates above) and in `2026-12-23-app-210-211-pause-concede-save-load.md` (its Execution log for APP-211 has session 1; as built: an 11th save is refused with a message, and the Classic layout has no Save); both entries out of 03 and into 08; both plans to `archive/`, with the APP-210 entry's pointer in 08. The 07 lines are already on the branch.
4. Merge PR 222 (05: own PR, CI green). APP-224 in 03 then becomes free.

**Only on Christian's PC** (nothing of it is needed to go on; it only saves time), in the worktree `C:\Users\Crist\OneDrive\Documentos\tcsim-app211`, detached at f6dfdae, clean:
- `app\build\outputs\apk\debug\app-debug.apk`: the debug app, 0.2.991.
- `build\app223\`: `matches.xml` (both saves), the timing scripts, and `make_probe.py`, which writes the temporary test that makes the saves.
- The emulator Medium_Phone_API_37.0 (closed) holds 0.2.991 and the two test saves in place of another thread's 0.2.1013, whose copy is `build\app223\app-1013.apk`. Take the two saves out when the timing is done.
- Remove the worktree after the merge (`git worktree remove`).

## Outcome (2026-12-24)
**Intent.** A late 800-ducat match took 34 to 46 s to load on the PC's emulator; the limit is 10 s, and Christian held APP-211 until loading was faster.

**Applied solution** (95e85908, the squash of PR 222 on main; the branch's own commits are in the log above). As built and where it differs from the plan: "Handoff", "Done".

**The gate.** Not measured in full: this thread could not reach the emulator. Christian chose "Merge now" on 2026-12-24 on the one reading there is: Scenario XII, Turn 5 of 5, 9.3 s (before: 45.6 s), a first load, with another build running. The second loads, Scenario I and a phone were not timed.
Loads in the cloud, 800 ducats, a fresh JVM (first load, then the second), each saved at the last choice:

| Match | First | Second |
|---|---|---|
| Scenario XII, seed 12, Turn 5 of 5 | 1.1 s | 0.4 s |
| Scenario I, seed 11, Turn 4 of 4 | 1.0 s | 0.3 s |
| Scenario IX, seed 13, Turn 4 of 4 | 1.1 s | 0.3 s |

- A record written just after an answer, as `SavedMatchTest`'s, does not hold what the AI did next, and the load thinks that out: 1.5 s for Scenario XII. One written while a choice is open has it all.
- What is left in a load: the searches of the moves themselves, about 40%; the deployment, a third; the prompt the match stops at, a fifth. Taking a recorded placement without working out every model's cells gained 3%, so it was left out.

**A gain.** A save no longer depends on how the AI thinks, so an update that changes only the AI does not make it unreadable. A changed rule still can.

**Tests.** On the merge with e4bf9ec6: the quick engine suite, `wasmJsNodeTest`, `webHostTest` and the web app's compile passed in the cloud; the app tests run in CI on main.

**Phone test:** smoke step 13 ("opens within about 10 seconds").
