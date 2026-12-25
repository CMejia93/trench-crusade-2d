# RULES-36: Press Down after the Fall, and a Slavemaster Move that is a real Move ACTION (plan)

Written against 336072d0 (main, 2026-12-25, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Opus], cloud or PC, two commits, about 1 h 30 min. No book needed: Court p.9 (Slavemaster) and p.23 (Press Down) were read for this plan.
**Order:** any time; A and B are independent.
**Collisions checked (336072d0):** RULES-34 part C (waiting for Christian) also edits `GameAttacks.kt` and `GameSpecials.kt`: not side by side. DOCS-17 touches other files.

## A. Herodic Hammer: the second attack comes last
What the page says: a hit on a non-ELITE enemy on a base of 32 mm or less that is not taken Out of Action earns an immediate second Melee Attack, once.
Wrong now (`GameAttacks.kt:1062-1067`): the second attack is resolved in the middle of the first, before its log line, its Strike and its Fall (`ledgeCheck`, line 1103). Belly of the Beast and Eater of the Flesh, just below, then count the second blow's Blood Markers twice.
1. `resolveAttack`: move the whole block to the end of the function, just before its last `return true` (after the blow-backs). Add `a.onTable && t.onTable && near(a, t)` to its condition: a target that fell out of reach is not struck again. Change nothing else in it.
2. Tests in `GreedTest`: (a) a small target taken Down beside a ledge falls first, and the log has the Fall before "Press Down", or no "Press Down" when it lands out of reach; (b) the first blow's log line comes before "Press Down"; (c) a target with Belly of the Beast gives the attacker 1 Blood Marker for each blow that places some, not 3 for two. The two Press Down tests stay as they are.

Commit: `RULES: RULES-36 Press Down strikes after the first blow and its Fall are done`

## B. Slavemaster: the Move Command is a Move ACTION, and its player picks where
What the page says: the Yoke Fiend carries out a Move ACTION (no Charge, no Retreat); it can still be Activated that Turn.
Wrong now (`GameSpecials.kt:914-925`, `1117-1124`): not offered within 1" of an enemy; the game picks the cell itself; the model jumps there (`t.pos = best`), with no walk shown and no Risky rolls, mines or other effects of the way. Hegemon's Will (`commands`, `command`, lines 513-560) already does all of this right: reuse it.
1. Offer: `"move"` when `asActive(f) { legalActions() }` holds an `Action.Move`, engaged or not. "fight", "shoot" and "sacrifice" stay as they are.
2. Take the "move" branch of `command` out into `private fun GameState.commandedMove(by, f, what, rng)`: the cells of the legal Moves, the chooser's `commandMove`, else `autoCommandMove`, then `applyAction(Action.Move(..))` inside `asActive(f)`. Both spells call it. After it, end the caster's Activation if it is no longer ACTIVE, as `command` does.
3. `BloodChooser.commandMove` gets the rule's name (`what: String`), passed on to `Prompt.PuppetMove`; `HEGEMONS_WILL` stays and a `SLAVEMASTER = "Slavemaster"` stands beside it. `Sidebar.kt:1646`: `command` is true for both, and its title takes `ruleName(p.what)` instead of the fixed "Hegemon's Will".
4. Drop the log line `log.specials.moves_toward_the_enemy` from the code, and from `en.json` and `es.json` if nothing else uses it: the Move writes its own.
5. The AI keeps skipping "move" and "sacrifice" (`Ai.kt:678`); it never cast them.
6. Tests: `CourtSpellAiTest` "Slavemaster moves a Yoke Fiend toward the enemy (p9)" stays green. New there: an engaged Yoke Fiend is offered "move" and ends still within 1" of its enemy unless free to walk away; the caster is active again, the Fiend not `activated`; the route sets off a mine on it. In a session test (`SessionTest` or `SpellMoveTest`): a human seat gets `Prompt.PuppetMove` with the Fiend's cells and the picked cell is where it ends.
7. No new prompt type, so `PROTOCOL` stays 11.

Commit: `RULES: RULES-36 the Slavemaster's Move Command is a Move ACTION to the cell its player picks`

**Tests to run:** `GreedTest`, `CourtTest`, `CourtSpellAiTest`, `SpellMoveTest`, `BlackGrailRulesTest`, `SessionTest`, `TwoLanguagesTest`, then what the gate picks.

**Phone test (07, APK and web):** Skirmish with a Praetor or Sorcerer with Slavemaster and a Yoke Fiend within 18": cast it, choose the Move. Expect: the Fiend's cells light up, you tap one, and it walks there; it can still be activated that Turn.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T09:15:00-05:00 | 2026-12-25T09:41:00-05:00 | 26m | 2c9e1509, 50335cfb | done (PR 246); stale check: no drift |

## Outcome (2026-12-25)
**Intent.** Press Down was worked out in the middle of the first blow, and the Slavemaster's Move Command was a jump to a cell the game picked, never offered beside an enemy.

**Applied solution** (PR 246, as planned).
- **Press Down** (2c9e1509): the second attack is the last step of the first, and needs the target still on the table and within 1". `GreedTest`.
- **Slavemaster** (50335cfb): `commandedMove` in `GameSpecials.kt` carries out the Move ACTION for both Hegemon's Will and Slavemaster; the prompt names the rule. `CourtSpellAiTest`, `SessionTest`.

**Left out:** nothing.

**Phone test:** RULES-36 in 07.
