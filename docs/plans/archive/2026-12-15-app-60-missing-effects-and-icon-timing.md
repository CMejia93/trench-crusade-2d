# APP-60: the missing auras in the effect list, and icons that wait for the blow (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 45-75 min (helpers moved out of the resolver plus one timing change in two views; APP-43 took 43 min).

## Part 1: the missing effects (`play/StatusEffects.kt`, `of` ~87-128)
Each needs a `GameState` helper that says "this model is under it", shared with the resolver so the icon and the dice never disagree. Today the checks are inline:
- **Barbed Wire Banshee** (Trench Ghosts p.14): inline at `GameAttacks.kt` ~146-147 (+1 INJURY DICE for enemies within 8" of the Banshee aura). Extract `fun GameState.bansheeAura(t: ModelState, at: Pos = t.pos): Boolean` and use it in both places. DEBUFF, "Barbed Wire Banshee", until AURA.
- **Sinister Whispers** (Urn of the Bitter Ashes, Dirge p.18): inline at `GameAttacks.kt` ~94-95 (-1 DICE to Ranged Attacks against the bearer or a model within 3"). Extract `urnWhispers(t, at)`. BUFF, until AURA, source "Urn of the Bitter Ashes".
- **Maw of Comparison** (Envy p.29): `envyBlocks(m, t)` in `GameFactions.kt:26` is per attacker/target pair. The part that rests on one model is the attacker's: an enemy of the Saint within 6" of it cannot charge a model that has a friend within 1". Add `mawAura(m) = saintsWith("maw-of-comparison").any { it.side != m.side && within(it, m, 6) }`, use it inside `envyBlocks`, and show it on those enemies. DEBUFF, until AURA, source "Desecrated Saint".
- **Infanticide's free spell** (Brand of Moloch): the caster whose next Goetic Spell is free (`freeSpellGain`, the flag set at `GameSpecials.kt` ~599 and read ~799). BUFF on the caster, until "next spell" (add `Until.NEXT_SPELL` with words).
- **Shroud of Balak doubling** (Weltschmerz Weave): the model that may still cast its one spell a second time this Activation (`GameSpecials.kt` ~865-869). BUFF, until ACTIVATION.
Add each to `SOURCES` with its printed rule text (`ruleText`), so the EFFECTS list in the unit panel shows it.

## Part 2: a hit model's row waits for the blow
Today the target's icon row updates as soon as the new view arrives; its pop (`EffectPops`) already waits for `FxPose.impactAt`. Draw the target's row from the **previous** view's effects until the playing Strike reaches `impactAt`:
- 2D: `Board.kt` ~603 (`drawEffectRow(m.effects, ...)`); 3D: `HdBoard.kt` ~397. Both have the playing `Fx` and its progress. Keep the previous `ViewState` (the screen already holds it for `FxPose`'s `anim.before`) and pick `before.effects` for `anim.target` while `t < impactAt(fx)`.
- Put the choice in one engine helper so both views share it and it is testable: `StatusEffects.rowFor(modelId, view, before, anim, t)`.

## Tests
`StatusEffectsTest`: each of the five effects appears when the rule applies and not otherwise (same helpers as the resolver, so one dice check per aura too); `rowFor` returns the old row before `impactAt` and the new one after. App compile on the PC.

Commit: `UI: APP-60 five more effects in the list; icon rows wait for the blow`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T01:56:00-05:00 | 2026-12-16T02:15:22-05:00 | 19m | abd10f4 | done. Stale check: small drift (APP-64 L2 moved the effect texts to `Tr`/`Names`; the inline checks the plan names were where it said). |

Started 2026-12-16T01:56:00-05:00 · Resolved 2026-12-16T02:15:22-05:00 · Elapsed 19m · Active 19m

## Outcome (2026-12-16)
**Intent.** Show five more things in a model's effect list (Barbed Wire Banshee, Sinister Whispers, Maw of Comparison, Infanticide's free spell, the Shroud of Balak doubling) from the same checks the dice use, and stop a hit model's icons from showing before the blow lands.

**Applied solution** (abd10f4, `UI: APP-60 five more effects in the list; icon rows wait for the blow`):
- Helpers shared with the resolver: `bansheeAura(t, at)` and `urnWhispers(t, at)` (GameFactions.kt, used by the dice code in GameAttacks.kt), `mawAura(m)` (used by `envyBlocks`), `shroudDoubling(m)` (used by `spellAvailable`). The Infanticide effect reads `act.freeSpell`.
- `StatusEffects.of` lists `aura-banshee` and `aura-maw` (DEBUFF), `aura-whispers` (BUFF), `free-spell` (BUFF, new `Until.NEXT_SPELL`) and `double-spell` (BUFF, this Activation); each is in `SOURCES` with its printed rule text. New catalog keys in en.json and es.json (`effect.until_its_next_spell`, `effect.free_spell`, `effect.double_spell`); names go through `Names.rule`.
- Icon timing: `StatusEffects.rowFor(m, held, anim, t)` returns the old row for the target of the playing Strike until `FxPose.impactAt`; `EffectPops` keeps the target's effects from before the view that carries the hit and exposes `row(m, fx, t)`, which `Board.kt` (2D) and `HdBoard.kt` (3D) draw. Difference from the plan: the previous effects are held inside `EffectPops` (which already sees every view) instead of the screen keeping the previous `ViewState`.
- Tests: six new in `StatusEffectsTest` (each effect against the resolver's dice or `envyBlocks`, `rowFor`, `EffectPops.row`). Quick suite 1583 tests green, slow classes green (1740 tests in all), app compile green.

**Left out.** Nothing. **Phone test:** none (the timing is a visual check; no new touch, frame-rate or layout case).
