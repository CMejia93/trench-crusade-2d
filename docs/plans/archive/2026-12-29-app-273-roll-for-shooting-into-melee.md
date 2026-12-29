# APP-273: the D6 of Shooting into Melee is shown before the Success Roll (plan)

Written against d1db2974 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], about 45 min Active, one pull request, no gate. No book needed: Rulebook p.20, p.27 and Mercenaries p.11 were read for this plan.
**Order:** any time. APP-271 and SIM-69 may also raise `PROTOCOL`: the later one takes the next number.
**Collisions checked (d1db2974):** APP-271: `GameScreen.kt` (the rangefinder, other lines), the catalogs, ordered by whichever is second. SIM-69: `PROTOCOL` only. MOVE-25 (finding): `InteractiveSession.kt`, `hazardNotes`, another function. APP-263, APP-270 and the other findings: other functions. Open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `InteractiveSession.kt`, the catalogs; they rebase on this work. Other unmerged branches that name an open ID: APP-146 (sprites), BUILD-41, or merged work.

## Christian's finding (2026-12-29)
"when shooting an enemy model that is on melee combat there should be randomizing step before shooting success roll as per the rules. this only apply to shoot actions being performed over 1 inch as there are some capabilities that allow units in melee to shoot, those shots should not be randomized"

## The rules
- **Rulebook p.20:** the target is an enemy within 1" of one or more models friendly to the shooter: roll a D6. On 1-3 the shooter must choose another friendly model within 1" of that enemy, in Line of Sight and in range; if there is none, the attack is a Failure. On 4-6 the enemy is the target. Then modifiers and the Success Roll.
- **No D6:** Vengeful Scripture at an enemy within 1" (Mercenaries p.11), Masterwork Jezzail (Sultanate p.7), the Dragon (Rulebook p.87).
- **PISTOL (p.27):** in a Fight ACTION or free strike, one Ranged Attack at a target within 1". The book does not name the D6 there; Christian's ruling above settles it: none.

## Today
1. The rule is played: `intoMelee` (`GameAttacks.kt` ~301), called by `doShoot` for each shot, before the Success Roll. All the exceptions above hold; a PISTOL in melee goes through `doFight`, which never calls it.
2. **It cannot be seen.** The D6 is a bare `d6(...)`: no dice on the screen, none in the roll history. On 4-6 the log says nothing either. On 1-3 with one possible friend the shot just goes at that friend; with none it just fails. Only a choice between two or more friends asks something, without showing the die.
3. The target card shows the chances against the enemy as if there were no D6.

## Decided
- The D6 is a roll of its own on the roll strip, before the hit dice and before the question about which friend takes the shot. It stays in the history and the log, whoever shoots.
- No D6 for any shot at an enemy within 1" of the shooter, whatever the weapon.
- The target card warns before ✔. The odds bar stays as it is: the chances if the shot goes at the enemy.

## Steps
1. **`meleeRisk(m, w, aimed): List<ModelState>`** (`GameAttacks.kt`, beside `intoMelee`): the friends that make this shot roll; empty for the Dragon, the Masterwork Jezzail and `near(m, aimed)` (this replaces the `vengeful-scripture` test). `strayOptions(m, w, friends)`: those the shot could go at (the filter in `intoMelee` now). `intoMelee` uses both and keeps the Enhanced Bullets note when friends are near. `Ai.kt` ~877: `friendly` becomes `meleeRisk(...).isNotEmpty()`.
2. **Emit the die** in `intoMelee`, right after `d6` and before `strayShot`: `emit("SHOOTING INTO MELEE - ${aimed.def.name}", m, aimed, listOf(step), outcome, tone, success = true)`. The step: label "D6", one die, kept, no modifiers, total = the die. Outcomes: 4-6 "AT THE ENEMY" (GOOD); 1-3 "AT A FRIEND" (WARN); 1-3 with no option "NO TARGET: FAILS" (BAD). The die is rolled once, as now, so the order of the random numbers does not change.
   - `success = true` is what makes the die land alone: `ask` and `onMotion` then wait for it (`awaitLooseDice`), so the question, and the shot with its hit dice, come after. Update the comment on `RollEvent.success`.
3. **Explanation:** `rolledSection` in `rollExplanation` (`GameState.kt` ~1110) adds the 2D6 chance to pass to every step. For this one give no such chance and a pool of one die; the line under it is the rule: "1-3: one of your models within 1\" of the target takes the shot. 4-6: the enemy (Rulebook p.20)".
4. **Words:** `roll.*` keys for the title, the label and the three outcomes in both catalogs (`RollText`).
5. **Warning on the target card:** `Option.intoMelee: String?` and the same on `CastView` (Divine Judgement, Hellfire Spit), filled in `opt` and `castView` from `meleeRisk` and `strayOptions`, for `Action.Shoot` only and never for a Fight. Text: "⚔ Into melee: D6 first, on 1-3 the shot goes at {names}", or "... on 1-3 the shot fails" with no option. A gold `Pill` beside the Cover one (`GameScreen.kt` ~1424), and under the odds of an armed cast.
   - AUTOMATIC: the pill is about the first target; each later shot rolls its own D6, shown when it comes.
6. **`PROTOCOL`** one up (new fields on the wire), its line in `Protocol.kt`, the old number into `MatchRecord.READS`.

## Tests
- `RulebookV11Test`, "Shooting into Melee (p.20)": the three tests there also check the roll heard by `rollListener`: one event with one die before the hit roll, and its outcome, for a 1, a 4 and no friend in range.
- New, same file: no friend near the enemy: no such event. Shooter within 1" of the enemy with a friend beside it too: Vengeful Scripture, and a PISTOL in a Fight ACTION, give none (Mercenaries p.11, Rulebook p.27). The same Scripture at an enemy over 1" away beside a friend gives one.
- `SultanateTest` (Enhanced Bullets) and the Dragon: no event. `AutomaticTargetsTest`: one event for each shot at a model beside a friend.
- `RulebookPromptsTest` or `DiceTimelineTest`: when `Prompt.StrayShot` is asked, the die is already in the view's rolls and its dice have been waited for; the hit roll has a later id.
- `ExplainTest`: the explanation of this roll shows no chance to pass. The option's `intoMelee` names the friend, says "fails" with none in reach, and is null for a Fight with a PISTOL.
- `TwoLanguagesTest`. Then `--quick --focus`, `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI.

**07:** add to smoke step 7 (Shoot): "At an enemy beside one of your models the card warns, and one die rolls before the hit dice."

Commit: `APP: APP-273 the D6 of Shooting into Melee is shown before the Success Roll (Rulebook p.20)`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| APP-273 thread | 2026-12-29T10:16:00-05:00 | 2026-12-29T10:27:26-05:00 | 11m | 1861795a | done |

## Outcome (2026-12-29)

**Intent:** a shot at an enemy in melee rolls its D6 where the player can see it, and not for a target within 1" of the shooter.

**Applied:** as planned (1861795a): the D6 is its own roll with an explanation, before the friend question and the hit dice; the target card and an armed Divine Judgement or Hellfire Spit warn; `meleeRisk` also drives the AI; `PROTOCOL` 35. The warning is `GameState.intoMeleeWarning`, so it is tested without a session. The order (die, question, hit dice) is tested in the engine (`RulebookV11Test`), not through a session prompt.

**Left out:** nothing.

**Phone test:** smoke step 7.
