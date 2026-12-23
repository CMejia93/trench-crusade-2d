# MOVE-21: the sides of stairs and platforms need a Climb (plan)

Written against 0026d0c (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet], about 60 min. One rule function, its tests and a count over the maps. It changes the games the AI items measure: before SIM-52, SIM-51, SIM-46, SIM-44 and SIM-48, never beside them or SIM-53.

## Christian's finding (2026-12-23)
"units are able to climb stacked blocks that form stairs with no risky roll (units climb stairs that measure more than 1" high from the sides). only laders, ramps, ropes, and stairs should be able to be climbed with no risky roll but still respect the rules that Terrain up to 1" high does not require a risky climb".

## Cause
MOVE-16 (2026-12-19): `raisedSide` (`GameMovement.kt` ~128) makes every side of RAISED_GROUND up to 3" Open. Stair cells, mesas, platforms, bastions and gun decks are all RAISED_GROUND, so their 2" and 3" sides are walked up.

## The rules (Rulebook V1.1)
- p.19: "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs, and other devices meant for climbing - are treated as Open terrain."
- p.30, Raised Ground: "Any steep sides of a piece of raised ground must be climbed if they are more than 3” high (...). Agree with your opponent before a game what does or does not count as “steep”."

**The difference.** Christian's rule is stricter than p.30, which leaves sides of raised ground up to 3" Open. He was asked on 2026-12-23 whether to keep it; this plan follows his words until he answers otherwise. Trench walls stay Open up to 3" (p.19).

## Steps
1. **Count first,** as MOVE-16 did: per map, the steps that change, and whether each Deployment Zone, objective and flat top can still be reached with no Risky roll. Every one that could be before and cannot now goes in the Outcome. A Deployment Zone or an objective cut off: stop and report.
2. **Failing tests** (`ClimbCostTest`): the side of a stair 2" and 3" up is a Climb, its front (1" a step) is Open; a 3" platform is a Climb without a ladder and Open with one; a 1" side is Open; both sides of a zone parapet stay Open up to 3"; a 3" drop off a platform is a Fall. MOVE-16's tests for 2" and 3" sides change to this rule, citing it.
3. `raisedSide`: true only when the higher cell is part of a trench's bank: `Maps.isParapet(feature)` or a TRENCH_CORRIDOR piece. Everything else follows from `openStep` (climbs, falls, previews, AI). The KDoc says why it is stricter than p.30.
4. `MovementCostOracleTest` (~46): the same branch in the oracle.
5. The rules text: search the in-app text, English and Spanish, for raised ground up to 3" and correct it.
6. `python tools/quicktest.py --run`, then `HumanMoveStressTest`, `MapPickerTest` and `ScenarioTest`. Golden values that change go in the same commit. 100 AI games of Scenario I before and after: wins, length, time.

Commit: `MOVE: MOVE-21 the sides of stairs and platforms need a Climb`. No phone test.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
