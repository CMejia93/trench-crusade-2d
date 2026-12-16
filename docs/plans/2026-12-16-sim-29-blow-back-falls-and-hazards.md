# SIM-29: a blown-back model falls, takes Dangerous terrain rolls and is drawn moving (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 45-75 min (one shared step loop, five callers, one test class; RULES-6 took 31 min, SIM-27 48 min).

## The rules (checked in the text)
- **Falling** (Rulebook p.20): a model that Falls goes to the first flat surface beneath it; 3" or more is an Injury Roll with +1 INJURY DICE per 3". Falling does not trigger free strikes.
- **Jumping Down** (p.20): a Jump Down of 3" or more counts as Falling.
- **DANGEROUS TERRAIN** (Rulebook, Keywords): moving a model into it during a move takes a Risky Success Roll.
- **Down models** (p.11): until it stands up, a Down model "cannot be moved for any reason unless it falls".
- **Forced moves** (p.17): a move in a set direction without a Move, Charge, Retreat or Dash ACTION.
- The five blow-backs:
  - Mighty Explosion (Infernal Bomb, Heretic Legions p.12, Naval Raiders p.34) and Choking Gas (Gas Bombs, Heretic Legions p.16): D3" straight away, **even if Down**; "cannot Climb".
  - Unstoppable Object (Grand Cannon, Sultanate p.21; Mobile Grand Cannon, Rulebook Glory Items): D6" straight away from the attacker. Nothing about Down or climbing.
  - Disposable Rocket (Rocket-Propelled Grenade, Rulebook p.73): D6" straight away; "stops if it is blown into another model, Impassable terrain or terrain it cannot cross without having to Climb".
  - Inflict Pain (Vivisector, Mercenaries p.9): D3" straight away, "counts as a retreat move, and triggers free strikes"; the model "cannot move within 1" of an enemy, make a Climb, Jump, Jump Down".

## What the engine does (3de5fee)
`GameMovement.kt` `blowBack` (~905-920) steps cell by cell through `forcedStep` (free strikes, `cannotBeMoved`) and stops at the table edge, a model, Impassable terrain, a squeeze or a climb. It never calls `falls`/`fallInjury`, never checks `dangerousTo`, moves Down models for every weapon, and sends no `Motion.Travel`. `forcedLine` (Puppet Master, Terrifying Hallucinations, ~857-885) has the loop it needs: Dangerous terrain roll once on entering, `falls` then `fallInjury` and stop, and `offTurn(OffTurn.FORCED_MOVE) { emitMotion(Motion.Travel(...)) }`. Callers: `GameAttacks.kt` ~858 (Gas Bombs), ~861-865 (Infernal Bomb), ~871-872 (Grand Cannons), ~874 (RPG, no `cannotBeMoved` check), ~905-910 (Vivisector).

## Steps
1. Extract the step loop of `forcedLine` into one function, e.g. `forcedPath(t, cells, rng, rules: ForcedRules): List<Pos>` in `GameMovement.kt`, returning the trail and doing, per step: `forcedStep` (free strikes), the Dangerous terrain Risky roll once on first entering (as `forcedLine` does now), `falls(from, c)` → `fallInjury` and stop. Then the Travel motion inside `offTurn(OffTurn.FORCED_MOVE)` and `t.fortified` reset, as `forcedLine` does. `forcedLine` calls it with its own lines (no behaviour change: its tests must stay green unchanged).
2. `ForcedRules` (a small data class or flags): `downMoves` (the model moves even when Down), `noClimb` (stop before a climb; true for all five, as now), `noJumpDown` (stop before a cell that `falls`; Inflict Pain only), `keepOffEnemies` (stop before a step that brings the model within 1" of an enemy it was not within 1" of at the start; Inflict Pain only), `freeStrikes` (default true; `forcedStep` already makes them).
3. `blowBack` builds its straight-line cells as now and passes them to `forcedPath`. Per caller: Infernal Bomb and Gas Bombs `downMoves = true`; Grand Cannons and RPG `downMoves = false` (a model left Down by the Injury Roll stays where it is, p.11; log one line saying why); Vivisector `downMoves = false, noJumpDown = true, keepOffEnemies = true`. Give the RPG the `cannotBeMoved` check the others have (or move that check into `forcedPath` once).
4. Keep the existing log line (`log.movement.is_blown_back_by_the`) after the move. Any new log text goes through `Tr.t` with EN and ES text (APP-64; `I18nCatalogTest` and `I18nKeysUsedTest` check).
5. If the shared loop reveals that `forcedLine` itself moves Down models (Puppet Master has no "even if Down"), do not change it here: write a 06 finding.

## Tests
New `BlowBackTest` (citing the pages above), staged boards with `ScriptedRng`:
- Infernal Bomb blows a model 3" off a 3" ledge: it lands below, takes a Falling Injury Roll with +1 INJURY DICE, and the move stops there.
- Gas Bombs blow a model into Dangerous terrain: one Risky roll; a failure injures it and stops it.
- A Grand Cannon hit that leaves the target Down: it does not move. The same with an Infernal Bomb: it moves.
- Vivisector Inflict Pain stops before a ledge and before coming within 1" of another enemy.
- Every blow-back that moves a model sends one `Motion.Travel` for it.
Existing `InfernalBombTest`, `BlessingAssaultTest` and the Puppet Master tests stay green. `quicktest.py --run`, then the quick suite and the slow classes before delivering.

Commit: `SIM: SIM-29 blow-backs fall, roll for Dangerous terrain and are drawn (Rulebook p.20)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T13:18:42-05:00 | 2026-12-16T13:35:39-05:00 | 17m | 07b693e | stale check: small drift; done |

Started 2026-12-16T13:18:42-05:00 · Resolved 2026-12-16T13:35:39-05:00 · Elapsed 17m · Active 17m (incl. about 13m of test runs)

## Outcome (2026-12-16)
**Intent.** A model blown back by a weapon follows the same rules as any other forced move: it Falls over a ledge, rolls for Dangerous terrain, stays put when Down unless its rule says otherwise, and is seen moving.

**Applied solution** (07b693e).
- `GameMovement.kt`: `forcedPath`, the step loop taken out of `forcedLine`, does the free strikes, one Dangerous terrain roll, the Fall with its Injury Roll (which ends the move), the end of Fortify and the `Motion.Travel`. `forcedLine` and `blowBack` both use it.
- `staysDown` (Rulebook p.11) is asked by the Grand Cannons, the Rocket-Propelled Grenade and Inflict Pain, with a log line in English and Spanish; the Infernal Bomb and the Gas Bombs still move a Down model. The Rocket now also respects `cannotBeMoved`.
- Inflict Pain (Mercenaries p.9) stops before a Jump Down and before coming within 1" of an enemy the model was clear of.
- Tests: `BlowBackTest` (8). Quick suite and slow classes green.

**Differs from the plan.**
- No `ForcedRules` class: the callers decide about Down models (so no distance is rolled for one that stays), and Inflict Pain's two limits are one flag of `blowBack`.
- The five blow-backs now run after the attack's own animation is sent, in `GameAttacks.kt`; before, the model would have been drawn flying before it was hit. The order of the dice is the same.
- Inflict Pain stops before any step down of more than 1", not only a 3" Fall: p.20 calls a lower drop a Jump Down too.
- A base too wide for the cell right under a ledge (a 50mm base) lands a step or two further out, the first surface it can occupy (p.20); otherwise it would have stayed on the ledge.
- A FLYING model does not Fall, and rolls for Dangerous terrain only where the move ends (p.25). This also applies to Puppet Master and Terrifying Hallucinations, which share the loop.
- `MercenaryV11Test`'s Inflict Pain test moved a model the hit had put Down; its dice now leave the target standing.

**Left out.** RULES-10 (finding): Gas Bombs always blow away from the Witch. SIM-32 (finding): forced moves do not set off mines. SIM-33 (finding): other forced moves with the same gaps. APP-78 (finding): a blown-back model plays its walking animation.

**Phone test:** none.
