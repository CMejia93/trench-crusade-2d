# APP-289: a spell that is an attack flies only after its dice (plan)

Written against e3607ac5 (planning conversation, 2026-12-30). Read in the code, not run: the test of step 1 must fail first. No code changed.

**Model, size:** [Sonnet], 30-45 min, one commit, no gate, no waits.
**Collisions checked (e3607ac5):** MOVE-28 (being built in `.worktrees/akgv33`, uncommitted): `GameSpecials.kt` (`commands`, one line) and `GameState.kt`, other functions; whichever is second rebases. RULES-40: `GameSpecials.kt`, other lines. APP-288: `onMotion` and `GameSpecials.kt` ~981, other lines, no lock; either order works, but until this one is in, its camera would also stop for the early picture. APP-270 (finding): `commands`, none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"when my sorcerer casts burning inferno before the success roll happens it already has launched a proyectile"

## Cause
`doCast` calls `showCast` (`GameSpecials.kt` ~715), which sends a `Motion.Special` at once unless `actionRoll` gives the cast a Success Roll of its own (APP-73). Burning Inferno has none there: its roll is made inside its attack (`blast`, `blastAtPoint`), which sends its own `Motion.Strike` after the dice. So one cast plays twice: a violet orb to the target (`SpecialFx.CURSE`, `Projectiles.special`), then the dice, then the real fireball.

## The others (every caller of `showCast` and every `Motion.Strike` read)
| Cast | Before its dice today | Here |
|---|---|---|
| Burning Inferno, at a model | the orb | fixed |
| Burning Inferno, at a point | no orb, a ring round the caster | fixed |
| Fool's Reward (hits by itself, then an Injury Roll) | the orb, then its flame after the dice | fixed |
| Hellfire Spit, Divine Judgement, Sucked Dry, Grind to Dust | no orb, but a blue ring and line and the cast sound | fixed |
| Spells and ACTIONS with their own Success Roll (Necrotic Gaze, Lash of Acheron, Torture...) | nothing, APP-73 holds them | none |
| Shoot, Fight, grenades, a shot at a point or a cache | nothing, the Strike comes after the dice | none |
| Light of Samael, Tempt Fate | the orb; they have no Success Roll | none: the light strikes, then the Injury Roll or the bet |
| Slavemaster, Hegemon's Will | the order to the model, no orb | none: its attack follows its own dice |
| Cloud of Gas | a ring, no Success Roll | none |

## Steps
1. **Hold the picture** (`GameSpecials.kt`): `private val CAST_ATTACKS = setOf("burning-inferno", "fools-reward", "hellfire-spit", "divine-judgement", SUCKED_DRY, "grind-to-dust")`, the casts whose attack has a picture of its own. `showCast` sets `testedMotion` for them too.
2. **The attack replaces it** (`GameState.emitMotion`): a `Motion.Strike` whose actor is that of `testedMotion` clears `testedMotion` before it is sent. If no Strike comes, `playTested()` after `doCast` (`GameTurns.kt` ~808) still shows the cast, as today. Other motions (Black Heart) leave it held.
3. **The figure still casts** (`SpriteRows.during`): the Sorcerer and the Goetic Warlock have a `cast` row but no `shoot` or `throw` row, so with the Strike alone they would stand idle. When `attackRow` gives nothing for a ranged Strike with `weaponId` `INFERNO_ATTACK` or `fools-reward-attack`, play `cast`, with its `cast` event at `motion.fx.launchAt` (else at the impact). Other weapons stay as they are.
4. Nothing else changes: same rolls, same rules, no field on the wire, `PROTOCOL` stays. The unit's history shows one entry for the cast, the attack with its result, instead of two.

## Tests
- `AntiochTest`'s APP-73 test is the model. New test, in `CourtTest`: record rolls and motions. Burning Inferno at a model, at a point, on a hit and on a miss that scatters: no motion before the first roll, no `Motion.Special`, the first Strike after the Success Roll. The same for Fool's Reward, Hellfire Spit, Divine Judgement, Sucked Dry and Grind to Dust (the first roll is the attack's).
- A cast in `CAST_ATTACKS` that ends with no Strike shows its Special once; Light of Samael keeps its Special; Necrotic Gaze keeps roll, then Special.
- `SpriteRowsTest`: the Sorcerer plays `cast` for a Burning Inferno Strike; the Praetor with a pistol plays what it plays today.
- Same seed, same rolls and same end state with and without a `motion` listener.
- Run: the classes above, then `python tools/runtests.py --quick --focus` once, and CI. No app compile unless `app/` changes.

**07:** step 8b gets: "Burning Inferno: nothing flies until its dice have landed, then one fireball".

Commit: `APP: APP-289 a spell that is an attack flies only after its dice`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 30 11:47 AM | 12:00 PM | 13m | e38b66b3 | Done. Stale check: small drift (RULES-40, MOVE-28). |

## Outcome (2026-12-30)
- **Intent:** a spell that is an attack must not fly before its dice.
- **Applied:** the six casts are held like a cast with its own Success Roll, and their attack's Strike takes their place; the Sorcerer and the Goetic Warlock play `cast` for that Strike. e38b66b3. The new tests failed without the fix; `CourtTest` and `SpriteRowsTest` 55 passed, focused quick suite 1,469 passed.
- **Difference from the plan:** a Sucked Dry that hits sends no Strike (it has no Injury Roll), so its blue ring still shows, now after the dice. A miss sends its Strike.
- **Left out:** nothing.
- **Phone test:** 07 step 8b.
