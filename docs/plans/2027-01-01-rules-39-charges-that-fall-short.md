# RULES-39: a Charge at a visible enemy within 12" may be declared even when the way is longer

Written against d8d4cf18. **Model:** [Opus]. **Size:** about 1 hour, one commit. **Order:** after RULES-42.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; ordered after it (`Ai.kt`, `GamePreviews.kt`, `InteractiveSession.kt`). APP-270 (backlog): `GameTurns.kt`, another function; ordered. MOVE-25, RULES-38, MOVE-27 (quick findings): `GameMovement.kt`, other functions; not side by side. SIM-67, SCENARIOS-39, SIM-72 measure the AI's games: this item must not change them (step 4). Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

## Why
Rulebook p.18: the target must be visible and within 12"; the model moves its Movement plus D6, up to 12"; "If the charging model does not reach its target, the charge is considered to have failed". Nothing asks for a route of 12" or less. `legalActions` (`GameTurns.kt` ~570-595) offers a Charge only if `chargePlan(m, e)`, or the route over obstacles, is within 12" of movement, where Difficult ground counts twice. The charge left out always falls short, but it brings the model up to Movement + D6 closer.

## Reading
Offered only when there is a whole route to the target, longer than 12". With no route at all nothing says where the model would go: it stays "no way" (`ChargeBlock.NO_WAY`). Interposing enemies count as for any Charge.

## Steps
1. `GameMovement.kt`: `internal fun GameState.shortCharge(m, t): Plan?` = `chargePlan(m, t, maxSteps = EVADE_SEARCH)`, the search that a Charge at a target that evaded already uses. Only for a model that is not within 1" of the target and only when `chargePlan(m, t)` and the rough route are null.
2. `legalActions`: when neither `offer(false, clear)` nor `offer(true, ...)` nor the dive put a Charge at `e` in the list, and nobody interposes, add `Action.Charge(e.id)` if `shortCharge(m, e) != null`. The long search runs for those enemies only. Time `legalActions` on a board full of Difficult ground before and after: if an average call grows more than 10%, keep the result for the Activation's position as the other searches do.
3. `doCharge` (~1542): `chargePlan(...) ?: shortCharge(m, t)`, in place of `!!`. `declaredCharge` (~1290) the same, last. The rest plays as a charge that fell short after an evade does: the move goes along the route as far as the roll allows, and never ends within 1" of an enemy it did not charge. `chargeChance` gives 0 by itself (`chargeReachH` is 12" at most).
4. **AI:** it skips these Charges, so its games stay as they are: where it lists its actions drop a Charge whose `chargePlan` (clear, rough or dive, as declared) is null, before ~893 (`!!`) and ~1001. `GameSpecials.commands` drops them for the AI's Commands too.
5. `chargeBlocks` needs no change: what is offered is no longer blocked. `InteractiveSession` ~1978 (who can be charged), ~2442 and ~2639 (label and odds): `?: shortCharge`. The preview reads 0% and a new line in both catalogs: "The way is N" long: the charge falls short, but the model moves up to Movement + the Charge Bonus." The route drawn is the long one, with the Movement part marked as today (`chargeSplit`).

## Tests
In the class that tests MOVE-28's charges, citing Rulebook p.18: an enemy at 9" behind 8" of Difficult ground is offered with odds 0; played, the model goes Movement + the rolled bonus along the route, ends over 1" from it, and its Activation goes on as after any failed Charge; a target shut in by walls is not offered (`NO_WAY`); an enemy over 12" away is not offered; an interposing enemy is named as before; the AI's action list does not hold it. `SimTest` and one seeded AI game give the same result as before.
Run: `runtests.py --quick --focus`, the app compile, CI.

**07:** nothing; the line shows in the charge step of the smoke test.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
