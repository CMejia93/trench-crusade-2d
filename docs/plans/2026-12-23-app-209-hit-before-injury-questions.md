# APP-209: the hit is seen before any question about the injury (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** [THREAD] [Opus], 2-3 h. The dice timeline, the session and the web protocol; no rule changes.

## Christian's finding (2026-12-23, smoke check step 7)
Attacking in melee with a Hell Knight, the app offered to improve the injury roll "even before knowing if I've succeeded the attack roll": such questions "should only be asked if the success roll passes first".

## What happens (read in the code; the Hell Knight's question is very likely Blood Magic)
- The engine is right: `resolveAttackCore` (`GameAttacks.kt` ~653) rolls to hit first, and a miss returns before Blood Magic (~811), `spendOnInjury`, `spendBlessingOnInjury` and `scourgeIgnoreArmour` ask anything. Blood Magic is cast "before making any Injury Rolls" (Court p.12).
- The screen is wrong: the roll reaches the session only with `emit(...)` at the end of the attack, hit and injury together. `ask()` waits for loose dice (`awaitLooseDice`, `InteractiveSession.kt` ~1322), but there are none yet, so the question comes before any die is seen.
- The questions asked after the Injury Roll (Self Sacrifice, Perversion of God's Law, Oracle Beast Cloak and the like) have the same fault: the injury has not been seen.
- Right already, leave them: what is chosen before the roll (Blood Markers on the hit, Black Heart, Blessing Markers, Taedium Operandi), and Mercurial Blade, picked "when a model makes a Melee Attack" (Envy, Lying Knife).

## Steps
1. **Failing tests first** (`DiceTimelineTest`, with a listener that keeps the order of events): a Hell Knight that hits: the hit's dice, then `Prompt.CastBloodMagic`, then the injury dice; one that misses: the dice and no question. The same for `SpendOnInjury` and one question after the injury.
2. **The roll so far.** `GameState` keeps the attack's roll while it is being made: the id it will have, title, actor, target and the steps rolled (HIT once it is known, INJURY after it). `emit` finishes it under the same id. It exists only between the hit and `emit`; an attack inside an attack (a reaction) stacks.
3. **Before a question,** `ask()` plays the steps not shown yet and waits for them to land, as `awaitLooseDice` does, with the view as it was before the attack's effects. Nothing when `unseen`, with no listener, or with the dice animation off (the result then shows at once, still before the question).
4. **After the question** the timeline goes on: `FxTiming.sequence` gets only the steps not yet played, so no die rolls twice. The strike's own animation still starts after the last die.
5. **One entry:** history, roll strip and log hold the roll once, under its id, replaced when it is finished. While the question is open the strip shows the hit and its result.
6. **The web and other devices:** `HostSeat` and `RemoteSession` carry the roll so far (same id, replaced). A new optional field; raise `PROTOCOL` only if an old client would break on it.
7. A BLAST: its hit is shown once, then one question for the attack, as the rule says.

## Tests and docs
`DiceTimelineTest`, `FxSkipTest`, `SoloHostTest`, `LoopbackMatchTest`, `MatchResumeTest`; Undo to before the attack and the same answers give the same game. App compile and `:app:testDebugUnitTest`. 07, smoke step 9: after a hit, the hit shows before the question.

Commit: `APP: APP-209 the hit is shown before a question about the injury`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
