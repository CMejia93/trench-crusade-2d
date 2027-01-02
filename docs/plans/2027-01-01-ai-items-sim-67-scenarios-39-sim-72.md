# SIM-67, SCENARIOS-39, SIM-72: three AI items that play many games

Written against d8d4cf18. **Model:** [Opus]. **Size:** SIM-67 about 1 hour, SCENARIOS-39 about 1.5 hours, SIM-72 about 1 hour, plus the games in the background. One thread, one commit for each item, **in this order, one at a time**: they use the same `Ai.kt`, and two measurements at once slow each other.

**Collisions checked (d8d4cf18):** RULES-42 (being built on the laptop, not merged): `Sidebar.kt`, `InteractiveSession.kt`, `Protocol.kt`, `MatchRecord.kt`, `Ai.kt`, `GameAttacks.kt`, `GamePreviews.kt`, `GameRolls.kt`, `HudLayoutTest.kt`, both catalogs; start after it is merged (`Ai.kt`). RULES-39 (backlog) keeps the AI's games as they are, but touches `Ai.kt`: not side by side. RULES-44 (quick finding): `Ai.kt`, the Torture value, in Gluttony only; not while an item here measures. SCENARIOS-40 measures on its own table: not at the same time on one PC. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

**For all three**
- Games run through `Simulator.runBatch` from a throwaway test class or the engine's command line, in the background, never committed. Same seeds before and after; sides swapped every other game.
- Count first, change second. Each item has a stop rule: at it, write the figures in the log and close the item; "the scenario is like this as printed" is a valid result.
- A change to the AI that reaches beyond its scenario or table also plays 400 games of Elimination before and after: no list may move by more than 5 points.

## SIM-67: in VIII the AI ends its Activation beside an Ichor Pit
Rulebook p.91: a model that ends its Activation touching a pit takes an Injury Roll. The AI does so about five times a game, mostly after moving in and taking a sample: `Ai.pitStay` (~346) counts a Dash still to come as a way out as good as a Move, though a Dash needs a Success Roll. Each side brings home 1.5 to 2 samples a game and hands over almost none.
1. Count over 160 games: Activations ended at a pit, by what came before (Move in, sample, Dash failed; Dash not tried; Dash in), samples taken and secured, models lost to it.
2. `pitStay`: the cost is the Injury Roll times the chance to still be there: nothing for a Move still to come, one minus the Dash's own chance for a Dash only, everything for neither. This alone makes "Dash in, take, Move out" worth more than "Move in, take, try to Dash out".
3. Waiting: a model that cannot reach the pit and leave it in one Activation should stop outside contact, within a Dash of it. If step 2 does not bring it, the goal for a pit in `sampleGoals` (`FromBelow.kt`) gives its full value at a Dash's distance for a model whose Move is spent, not at contact.
4. Once a sample is taken and the Move is left, the Move goes out of contact and homeward: check that `moveScore` (~615) ranks it over a shot.
5. Handing over (TRADE in `SAMPLE_ACTIONS`'s value): only if step 1 shows a carrier that ends beside a friend nearer home more than once a game; otherwise leave it.
**Aim:** pit-end Activations at least halved and more samples secured, in 160 games each with two seeds; the new AI does not lose to the old one over 320 games. **Stop:** if samples secured do not rise after steps 2 and 3, keep what halves the Injury Rolls without losing games, and close.
**Tests** (`FromBelowTest`): a model 5" from a pit with Move and Dash left Dashes in, takes and Moves out; one whose Move is spent does not step into contact for a sample when only a Dash is left, unless the sample is worth the Roll; a carrier in contact with its Move left leaves.

## SCENARIOS-39: in X the AI attacker wins 16.5%
Rulebook pp.94-95: each Turn the defender scores 1 VP for a section it holds (2 with no attacker in it), the attacker 2 (3); 2 for each Bunker destroyed; 4 for each Bunker held at the end. 400 games gave the attacker 22 VP to 39, 0.75 charges detonated and 0.06 clouds exploded a game. Other goal weights gave 15% to 24%, so weights alone are not it.
1. **Where it is lost**, 200 games: VP by source and Turn for each side; the Turn the first attacker, and the third, is in a section; where and when attackers and Demo Charge carriers fall; how many clouds had an enemy in their reach and a shooter with a line.
2. **How much is the scenario:** the same games with the defender's models passing. If the attacker cannot reach 50% of the VP even then, the table and the book decide it: write it down and close.
3. At most two changes, the two largest losses of step 1, for example: the attacker Dashes towards the sections in Turns 1 and 2 instead of shooting at long range (`sectionGoals` counts a section only as far as it can be reached in the Turns left); models go in together, two to a section, so that it changes hands; charge carriers go to the nearest Bunker behind others; `cloudWorth` (`DontBreathe.kt` ~247) is asked for every shooter with a line, not only one with no better target.
**Aim:** the attacker at 30% or more over 400 games. **Stop:** after two changes, whatever they gave; keep those that helped. Report to Christian what is the scenario and what was the AI.
**Tests** (`DontBreatheTest`): one position for each change kept. IV Trench Warfare shares `sectionGoals`: 200 games before and after, within 5 points.

## SIM-72: Tank Graveyard since wrecks block sight as drawn
SIM-69 took New Antioch (six) from 33.3% to 27.8% against five of the Sultanate in 1,200 games, and the left side from 51.0% to 45.5% in 400 others. Within chance for 400 games the sides may be even.
1. **The sides:** four lists each against itself, 300 games a list, sides swapped. Under 5 points apart: the table is even. Over: find it with the lanes of sight from each zone (count pairs of cells that see each other at 12" and 24" for both halves) and turn or move one wreck in `Battlefields.tankGraveyard` (~252) so that the counts meet; the table is nearly a twin of itself but for the church, the house and the platforms.
2. **The shooters:** 200 games of the New Antioch list: for each shooter's Activation, whether it had a target after its Move, whether a cell within its Move had a better one, and in how many it ended seen by more enemies than it saw. Compare with Angels' Rest, which hardly moved.
3. Change the AI only if more than one in five shooter Activations passes over a clearly better cell: then look at `potentialAt`, `perches` and `exposureAt` for what still takes a wreck's whole cell as blocking, since SIM-69 changed only sight itself. Otherwise the matchup is open ground against a melee list, and the item closes with the figures.
**Aim and stop:** sides less than 5 points apart; no target for the matchup.
**Tests:** if the table moves, `MapsTest`/`BattlefieldsTest` as they check it; if the AI changes, one position with a shooter and a wreck it can see past.

**07:** nothing. **Run:** `runtests.py --quick --focus` for each item, plus the slow classes that `docs/testing.md` names for the AI, once at the end.

## Execution log
### SIM-67
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

### SCENARIOS-39
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

### SIM-72
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
