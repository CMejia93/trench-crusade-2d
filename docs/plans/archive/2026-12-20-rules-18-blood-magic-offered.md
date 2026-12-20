# RULES-18: Blood Magic is offered before the Injury Rolls, and covers every roll of the attack (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. 30-45 min. The book reading is settled below and the pattern to copy (Black Heart) is named, so no design choice is left. Compare SIM-37 (13 min) and APP-70 (11 min).

## The finding (Christian, 2026-12-20)
"Hell Knight's blood magic is not being offered before an injury roll."

## The rule (Court compendium p.12, checked in `rules/`)
"You can cast this spell before making any Injury Rolls for an attack made by the spellcaster. If you do so, add +1 INJURY DICE to all of the Injury Rolls you make for the attack. For example, if the attack has the BLAST Keyword, you would add +1 INJURY DICE to the rolls for each model that was caught in the blast radius of the attack." Spell, Cost 1, Hell Knight only.
Court p.6: "A model cannot cast the same spell more than once per Activation unless otherwise specified", and the Sin Markers can come from any friendly DEMONIC models, from more than one model if you wish.

## Today (16edcb7)
`GameAttacks.kt` ~787, inside `resolveAttackCore`, before the Injury Roll:
`if ("blood-magic" in a.def.abilities && "blood-magic" !in a.spellsCast && payBlood(1, a.side)) { a.spellsCast += "blood-magic"; dice += 1 }`
1. **Never asked.** It is cast automatically whenever the side can pay. A human never chooses, and the cost is taken from the models holding the most (`payBlood` with no `caster`, so `BloodChooser.paySin` is never asked either).
2. **Only the first roll of a BLAST gets it.** After the first model caught, `"blood-magic" in a.spellsCast` is true, so the other rolls of the same attack get no die, while the book gives +1 INJURY DICE to all of them.
3. **"Before making any Injury Rolls":** the check sits per target, after the target's own Blood Marker spend. That order is fine for one target, but for a blast the choice has to be made once, before the first roll.

## Steps
1. **Failing tests first** (`CourtTest`, next to `blood magic adds an injury die and spends a blood marker` ~113; cite Court p.12):
   - A human-side Hell Knight that hits: the session shows a Blood Magic prompt before the Injury Roll; answering no rolls the base dice and keeps the Sin Markers; answering yes adds 1 die and removes 1 Sin Marker.
   - A BLAST attack by a model with Blood Magic (give a test Hell Knight a blast weapon through the test helpers, as other Court tests build loadouts) that catches 3 models: one cast, 1 Sin Marker paid, +1 INJURY DICE on all 3 rolls.
   - A second attack in the same Activation cannot cast it again (Court p.6).
   - The AI still casts it when it can pay (today's behaviour, so the existing test stays green).
2. **Chooser.** Add `fun castBloodMagic(g: GameState, caster: ModelState, target: ModelState, dice: Int): Boolean = true` to `BloodChooser` (`GameState.kt` ~205), next to `castBlackHeart` (~220). `Ai` keeps today's choice (always cast when it can pay). `InteractiveSession.Human` asks a new `Prompt.CastBloodMagic(model, target, dice, sin, chances)`, copied from `Prompt.CastBlackHeart` (~626, ~1677): `chances` are the target's Down-or-worse and Out of Action chances with `dice` and `dice + 1` (from `Injury`'s exact odds with the attack's injury modifier), so the card can show what the die buys. `TerminalPlayer` answers yes. Add `fun castBloodMagic(yes: Boolean, seat: Int = humanSide)` next to `castBlackHeart` (~897).
3. **Once per attack, before the first roll.** In `resolveAttackCore`, keep the per-attack decision on the attack, not on `spellsCast` alone: when the Injury step is reached for the first model of this attack and `"blood-magic" !in a.spellsCast`, ask once and pay with `payBlood(1, a.side, a, "Blood Magic")` (so `paySin` asks who pays when it matters). Remember the answer for the rest of this attack (a field on `GameState.act` reset where an attack starts, or a parameter threaded from `blast` / `blastAtPoint` / `blastResolve` into `resolveAttack`; pick whichever needs fewer signature changes and name it in the Outcome). Every Injury Roll of the same attack then adds +1 INJURY DICE. Keep the log line `log.attacks.casts_injury_dice` once per attack.
4. **App.** Show the prompt where Black Heart's is shown (`Sidebar.kt` ~860, and the HUD prompt sheet if Black Heart has one there): "Cast Blood Magic? (1 Sin Marker): +1 INJURY DICE on this attack's Injury Rolls", the two chance lines, Yes / No. New strings in `en.json` and `es.json` (the catalog test checks both); Spanish name "Magia de sangre" (`names.es.json:470`).
5. Run `python tools/quicktest.py --run`, the app compile and `:app:testDebugUnitTest`. Commit: `RULES: RULES-18 Blood Magic offered before the Injury Rolls, once for the whole attack (Court p.12)`.

## Tests
As in step 1, in `CourtTest` (engine) plus a prompt test like `BlackHeartPromptTest` (`engine/src/test/kotlin/tc/engine/play/`), which also checks that `ActivationEndSessionTest`-style auto answers still end the game (add `is Prompt.CastBloodMagic -> s.castBloodMagic(false)` wherever tests answer every prompt).

## Phone test
None new. 07's smoke check covers prompts; if a Court line exists there, add "a Hell Knight that hits asks for Blood Magic first".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-20T16:26:00-05:00 | 2026-12-20T16:50:00-05:00 | 24m | 1f349a7 | stale check: small drift (APP-118 moved the app files to `commonMain`); done (Sonnet, tagged Sonnet) |

Started 2026-12-20T16:26:00-05:00 · Resolved 2026-12-20T16:50:00-05:00 · Elapsed 24m · Active 24m

## Outcome (2026-12-20)
**Intent.** A human Hell Knight is asked before the Injury Rolls whether to cast Blood Magic; one cast covers every Injury Roll of the attack, each model of a BLAST included (Court p.12).

**Applied solution.** PR 144, commit 1f349a7. `BloodChooser.castBloodMagic(g, caster, target, dice, injMod)` (default true: the AI and a side with no chooser cast when they can pay, as before); `Prompt.CastBloodMagic` with `[downOrWorse, outOfAction]` odds without and with the die, `GameDriver.castBloodMagic`; card in `Sidebar.kt` and the HUD sheet route. The per-attack decision is `GameState.bloodMagicScope` / `bloodMagicCast`, opened by `oneAttack` around `resolveAttack`, `blast` and `blastAtPoint` (fewest signature changes): decided at the attack's first Injury Roll, so with no Sin Marker then it cannot be cast later in the same attack (before: it could, after Mortal Suffering gave a Sin Marker). The cost goes through `payBlood(1, side, caster, "Blood Magic")`, so `paySin` is asked when it matters. Tests: `BloodMagicTest` (yes, no, no chooser, 3-model blast with one cast, once per Activation, no Sin Marker), `BloodMagicPromptTest`; the answerers of every prompt test got the new prompt. Differences from the plan: none beyond the above.

**Left out.** Friendly models caught in a BLAST before the decision get no die (the decision is made at the first non-friendly roll); not worth a rule.

**Phone test.** None; 07's smoke check has no Court line.
