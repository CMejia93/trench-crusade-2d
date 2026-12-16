# RULES-6: simulate the Infernal Bomb's three rules (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 1-1.5 h (three hooks in existing attack code plus tests; SIM-13, a larger rules batch, took 38 min).

**Decision (Christian, 2026-12-15):** simulate them (not just tag UNMODELED). The Gluttonous Arsenal half of the finding was already done by SIM-13 (105def6: Putrid Spray applied, its `labelAllow` lines removed).

## The rules (Heretic Legions PDF p.12, checked in the text)
- **Infernal Strike:** a Success or Critical Success with an Infernal Bomb against an enemy model, or a Failure whose point scatters onto a model's base: that model's Injury Roll has DEADLY. Other models in the BLAST roll normally.
- **Mighty Explosion:** a model hit and not taken Out of Action is blown D3" in a straight line, even if Down, rolled per model, no Climb. The target (or the model whose base the point scattered onto) goes directly away from the Artillery Witch; models caught in the BLAST go directly away from the target point.
- **Duck:** -1 INJURY DICE for a model hit by an Infernal Bomb that is in contact with a terrain piece at least 1/2" tall lying between it and the target point.

## What exists (3ba7847)
- `infernal-bomb` (weapons.json:2652): BLAST 3, SCATTER, RELOAD, SHRAPNEL, IGNORE COVER, IGNORE LONG RANGE. The Artillery Witch gets it in the variant at `Variants.kt:248`. SIM-15 uses it for the Infernal Mine (`GameSpecials.kt` ~381-389) and the AI (`Ai.kt:387`).
- DEADLY: `AttackSpec.deadly`, `Injury.base` (3D6). The resolver sets it from `Stat.DEADLY`.
- Straight-line forced moves: `GameState.blowBack(t, from: ModelState, dist, rng)` (`GameMovement.kt:898`), used by Choking Gas, Unstoppable Object and the RPG (`GameAttacks.kt` ~800-810). `infernoDirect` (Burning Inferno) is the model to copy for "the model whose base the point lands on".
- `blastLanding` holds the point while victims resolve.

## Steps
1. **Infernal Strike.** Mark the direct model for an Infernal Bomb as `infernoDirect` does for Burning Inferno: the target on a hit, the model on the scatter point on a miss, the model on the aimed point for a shot at a point. In the injury code, when `w.id == "infernal-bomb"` and the victim is that model, set `deadly = true` on its spec. Previews (`GamePreviews`, the target card odds) must show the DEADLY roll for the target.
2. **Mighty Explosion.** After the Injury Roll (next to Choking Gas, ~800): if `w.id == "infernal-bomb"`, the model is alive, not Out of Action and `!cannotBeMoved(t)`: `d = (d6+1)/2`; the direct model goes away from the attacker (`blowBack(t, a, d, rng)`), others away from `blastLanding`. Add a `blowBack` overload that takes a `Pos` (or `Pt`) to push from; no Climb (check `blowBack` already forbids it, as Choking Gas needs). A model exactly on the point has no direction: treat it as the direct model.
3. **Duck.** For any model hit by an Infernal Bomb, the direct model included: -1 INJURY DICE when a piece of terrain at least 1/2" tall (height >= 1 cell level, or an obstacle cell with height) is in contact with its base and lies between it and the point (a cell of that piece on the line from the model's centre to the point, within the base's reach). Put it in `GameAttacks.injuryMods` beside the other per-target notes, with a roll note "Duck".
4. **Infernal Mine.** Read the Infernal Mine text (Heretic Legions, find it with `book.py heretic-legions -g "Infernal Mine"`): if its explosion is "an attack with the Infernal Bomb", the three rules apply to it too; if not, exclude it with a comment naming the page.
5. **Labels.** Drop "(not simulated)" from the three names in `item-info.json` (script, round-trip), remove the three `infernal-bomb|...` lines from `labelAllow` in `NotSimulatedLabelsTest`, update `docs/heretic-legions-audit-v1.1.md` and `docs/not-simulated-flags-v1.1.md`, regenerate the calculator pages.
6. **AI.** `Ai.kt` already values the bomb as a BLAST; the DEADLY on the direct target should raise its value through the shared injury odds (check `injuryValue` reads the spec's `deadly`). No other AI change.

## Tests
`InfernalBombTest` citing Heretic Legions p.12: DEADLY only on the direct model (hit, and scatter onto a base), not on others in the blast; Mighty Explosion distances and directions (scripted D6), Down models moved, Out of Action not moved, no Climb off a ledge; Duck -1 INJURY DICE with a 1" wall between model and point, none with the wall behind it. Then `NotSimulatedLabelsTest`, the Heretic Legions classes, quick suite and slow classes.

Commit: `Rules: RULES-6 Infernal Bomb: Infernal Strike, Mighty Explosion, Duck (Heretic Legions p.12)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T21:39:42-05:00 | 2026-12-15T22:10:20-05:00 | 31m | 9877a17 | done (stale check: small drift, SIM-23 and SIM-27 moved the scatter lines) |

Started 2026-12-15T21:39:42-05:00 · Resolved 2026-12-15T22:10:20-05:00 · Elapsed 31m · Active 31m (incl. waiting on tests)

## Outcome (2026-12-15)
**Intent.** The Infernal Bomb's Infernal Strike, Mighty Explosion and Duck work in the simulator (Heretic Legions p.12, Naval Raiders p.34).
**Applied solution** (9877a17).
- Infernal Strike: DEADLY in `attackContext` for the model hit directly (the target on a hit, the model a failed shot scatters onto). The target card and the AI read the same odds, and the roll's explanation names the rule.
- Mighty Explosion: D3" after the Injury Roll, even if Down, through `blowBack`, which now also takes a point. The direct model goes away from the attacker, the others away from the point. "Even if Down" follows the model's own rule over Rulebook p.11 (a Down model cannot be moved).
- Duck: `ducks` finds terrain at least 1/2" above the model's feet, in contact with its base and on the line to the point; -1 INJURY DICE.
- `GameState.blastPoint` holds the point while a BLAST resolves.
- Labels, `labelAllow` and both audit docs updated. The calculator pages were regenerated and did not change.
**Differences from the plan.**
- A successful shot at a point gives nobody DEADLY, even where the plan said "the model on the aimed point": the book asks for an enemy target or a scatter onto a base.
- The Sea Hag's own text (Naval Raiders p.34) does not ask for an enemy target, the Witch's does: a shot that strays onto a friend is DEADLY for the Sea Hag only.
- Infernal Mine: "resolve it as an Infernal Bomb", with no target or scatter at that moment, so Duck and Mighty Explosion apply from the marker and Infernal Strike does not (a reading).
- Every BLAST that hits now works out who else it catches before the target's own roll (Rulebook p.24), because the target may be blown away first. This also corrects Gas Bombs and a target taken Out of Action whose neighbours were missed.
**Tests.** `InfernalBombTest` (9, every die scripted and counted), `NotSimulatedLabelsTest`. On the PC: quick suite 1641 tests and the slow classes, 0 failed (the shared folder also held other threads' uncommitted work).
**Left out.** RULES-7 (finding): IGNORE ELEVATED POSITION. SIM-29 (finding): falls and Dangerous terrain on a blow back.
**Phone test:** none.
