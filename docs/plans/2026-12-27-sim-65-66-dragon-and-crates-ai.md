# SIM-65 and SIM-66: the AI and the Dragon (VI), the AI and the crates (V) (plan)

Written against b453c348 (main, 2026-12-27, the planner). No code changed or run. Rules read in the Rulebook: V p.84-85, VI p.86-88, Bloodbath Rolls in the core rules.

**Lane, model, size:** both [THREAD] [Opus], about 1.5-2 h Active each. Two items, two commits, one after the other in one thread or two; never side by side (both change `Ai.kt` and are measured with AI games).
**Order:** SIM-66 first (its cause is known). No waits.
**Collisions checked (b453c348):** Every open 03 plan and 06 finding, PRs 146 and 147, and APP-249's thread. SCENARIOS-27 and 28 add AI goals to `Ai.kt`: not at the same time. The rest: none.

## Common to both
- The books' profiles, prices and VP do not change, and no side gets a bonus.
- Each AI change sits behind an internal switch, so the old and the new AI can play each other. Remove the switch in the last commit.
- **Measure:** 400 games, new against old, each playing both sides, same seeds. Keep a change only if the thing it is for happens clearly more often and the new AI wins no less than the old beyond chance (400 games: about 5 points either way). Otherwise drop it and write the numbers in the plan.
- An AI Turn may not take more than 10% longer.

## SIM-66: crates get carried out (V)
**Why none escapes, from the code:**
- `trainActions` (`sim/ArmouredTrain.kt`) offers handing a crate to a friend within 1" (`DROP_CRATE` with `targetId >= 0`), as p.85 allows. `trainWorth` (~296) prices that at 0, so the AI never does it.
- `turnsOut` counts one carrier alone. A crate that changes hands can move several times in a Turn, because the friend who takes it may still have its Activation.
- When `turnsOut` is more than the Turns left, `CARRY_CRATE` is worth 0. Destroying is a sure 2 VP against 3 for an escape, so the AI destroys. That is often right: the gain is 1 VP and two Glorious Deeds (Supply Run, Over the Enemy Line).

Before (40 games): 97 of 120 wagons opened, 191 crates, 98 destroyed, 73 emptied, 0 escaped; first crates out in Turn 3.

1. **Measure** on 40 games: the Turn each wagon opens, the way out of each crate in inches, and how many friends stood within one Move of the carrier and had not Activated.
2. **Failing tests** in `TrainCratesTest`: a carrier beside a friend nearer the way out that has not Activated hands the crate over; with no such friend it keeps it; it does not hand over in the last Turn when nobody can get out; it never hands back to a model that has Activated.
3. **The relay.** `turnsOut` also counts friends along `wayOut` who can still Activate this Turn. A hand-over is worth what the shorter way out adds, less the Activation it ends. `trainGoals` gives a free friend a small goal one Move ahead of the carrier.
4. **Doors in Turn 2.** In Turns 1 and 2 the model that can reach a wagon soonest gets the goal of its door, and Dashes for it if that saves a Turn.
5. Measure steps 3 and 4 each on its own, then both. Target: crates escape in at least one game in five. If step 4 loses games, keep step 3 only.

Tests to run: `TrainCratesTest`, `ArmouredTrainTest`, the slow `ScenarioTest`, `python tools/quicktest.py --run` once.
Commit: `SIM: SIM-66 the AI passes crates on and carries them out (Rulebook p.84-85)`.

## SIM-65: the Dragon can be hurt for good (VI)
**First, a number that does not fit.** SCENARIOS-26 counted 43 attacks that reached a Bloodbath Roll in 400 games, and no Undying Marker. With armour 3 and Inexorable (4D6, keep the lowest 3, -3) one roll goes Out of Action 17.5% of the time; from the Dragon's back, with no penalty die, 37.5%. If all 43 were rolled, none succeeding is about 3 in 10,000. Reading the code finds no fault (`resolveAttackCore` passes `bloodbath` to `dragonOut`), so either the count is of something else, such as attacks where a Bloodbath was only affordable, or there is a bug.

1. **Settle that.** Replay the 400 games and log each Bloodbath Roll on the Dragon: dice, modifier, total, what `dragonOut` returned. Also count every time it was affordable and not used, and why (`spendOnInjury` in `Ai.kt` ~475, `dragonWorth` in `DragonHunt.kt` ~132). A bug found: failing test first, fix it, then measure again before going on.
2. **Work out by hand** what people could do: the chance that four or five models attacking in one Turn bring it to 3 BLOOD MARKERS while Down, and then the marker. Write it in the plan. It says how much the AI can hope for.
3. **Failing tests** in `DragonTest`, for the AI's choice: with 3 markers on a Down Dragon it pays for the Bloodbath and does not spend them on +1 INJURY DICE; with one attacker still to come it keeps markers that the next attack can turn into a Bloodbath; of two equal attacks it takes the one from the Dragon's back.
4. **The gang-up.** `dragonWorth` counts the friends who can still attack it this Turn, so a first attack is worth more when others can follow, and nothing extra when none can. The best moments: right after the Dragon was Activated (REGENERATE comes at its Activation), and when it is Down. A lone attacker gets no more than now, because it becomes the prey.
5. Measure. Target: at least one Undying Marker in one game in five, with no fall in wins. **If step 1 finds no bug and the AI cannot reach it, that is the book's Dragon:** keep only what helped, write the numbers in `docs/rules-audit-v1.1.md`, and close.

Tests to run: `DragonTest`, `DeedsTest`, `EliminationValueTest`, the slow `ScenarioTest`, `python tools/quicktest.py --run` once.
Commit: `SIM: SIM-65 the AI attacks the Dragon together (Rulebook p.86-88)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
