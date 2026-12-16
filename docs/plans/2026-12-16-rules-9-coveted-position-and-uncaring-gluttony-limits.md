# RULES-9: the missing limits on Coveted Position and Uncaring Gluttony (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 45-60 min (two option filters, one swap check, an audit of where CONSUMABLE Equipment is marked used, one test class).

## The rules (checked, Court compendium)
- **Coveted Position** (p.29, Cost 2): pick a model within 12", in Line of Sight, more than 1" from any other model; swap them, each base centre on the other's old centre. "If this is impossible for any reason (e.g. because Impassable terrain or another model gets in the way), the two models remain in their original locations." The caster may be within 1" of an enemy, and may be redeployed within 1" of an enemy.
- **Uncaring Gluttony** (p.33, Cost 2): pick an enemy not yet Activated this Turn and one of its pieces of Equipment (Type Equipment only). "Equipment that has the CONSUMABLE Keyword cannot be picked if it has been used in this game, and Equipment that has the DEPLOYABLE Keyword cannot be picked if it is more than 1" away from the model."

## What the engine does (3de5fee)
- `GameSpecials.kt` `castOptions` (~851-852) offers Coveted Position for every model within 12", seen, with no other model within 1"; `doCast` (~975) swaps `m.at` and `t.at` without checking that either base fits where it lands.
- `castOptions` (~825) offers every `EQUIPMENT` gear of every enemy not yet Activated. `doCast` (~930) removes it by switching the model to `key+~gear`.
- The AI already skips these cases (`Ai.kt` `gearWorth` ~211-215: a used CONSUMABLE is worth 0, every DEPLOYABLE too; `coveted-position` ~379), so the gap is for the human player and for anything that bypasses the AI's value.
- `usedUp` is set for CONSUMABLE weapons (`GameAttacks.kt` ~229, ~357). CONSUMABLE Equipment (`tools/data.py --tag CONSUMABLE`: Hashashin Leaf, Elixir of Al-Khidr, Explosive Charges, Smokescreen, Armour-Piercing and Dum-Dum Bullets, Holy Smoke, Holy Water of Lalibela, Stolen Sentimentality, Flower of Lytos, Iscariot's Rope, Blessed Icon, Martyrdom Device, Sacrificial Lamb, Shark Tooth Talisman, Chthonic Vessel, Resurrection Engine) may or may not be: check each.
- DEPLOYABLE Equipment: Altar of Torment (both), Golden Calf Altar, Anqa Guard, Trench Companion (`--tag DEPLOYABLE`). Deployed pieces live in `Board.pieces` (Altars, set up in `Deployment.run`); find where each of the others sits once deployed.

## Steps
1. **Coveted Position.** Write `swapFits(m, t): Boolean`: with both models temporarily at each other's centres, both bases stand clear of Impassable terrain and of every other model (use the placement checks the engine already has, e.g. `standsClear` and `overlapsModel`, the same ones `walk` uses to undo an illegal stop; restore positions in a `finally`). Enemies within 1" are allowed (the book says so).
2. `castOptions`: offer Coveted Position only on targets where `swapFits` is true, so the player is never offered a cast that cannot move anyone. `doCast`: check again; when it no longer fits, nothing moves and a log line says so (new `Tr.t` key, EN and ES). The cast is still paid.
3. **Uncaring Gluttony.** `castOptions`: leave out a CONSUMABLE item whose id is in the target's `usedUp`, and a DEPLOYABLE item that has been deployed more than 1" from the model (measure from the base edge to the piece, as the engine measures to Altars). A DEPLOYABLE not deployed yet is with the model and can be picked.
4. **Audit `usedUp`.** For each CONSUMABLE Equipment listed above that the engine simulates, check that its use adds its id to the model's `usedUp`; add it where missing (one line each, next to the use). List what you found in the Execution log.
5. Keep the AI's values as they are (they already avoid these picks); only drop the special cases from `gearWorth` if the option filter now makes them dead code.

## Tests
New `CovetedGluttonyLimitsTest` (Court p.29, p.33): a Coveted Position target whose centre would put the caster's larger base into a wall or onto another model is not offered, and a forced `doCast` on it moves nobody; a legal swap still works and may end within 1" of an enemy. Uncaring Gluttony: a used Hashashin Leaf (or another CONSUMABLE the engine marks) is not offered; an Altar of Torment set up more than 1" away is not offered; one within 1" is. `CourtSpellAiTest` and `CourtTest` stay green. Quick suite and slow classes before delivering.

Commit: `RULES: RULES-9 limits of Coveted Position and Uncaring Gluttony (Court p.29, p.33)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
