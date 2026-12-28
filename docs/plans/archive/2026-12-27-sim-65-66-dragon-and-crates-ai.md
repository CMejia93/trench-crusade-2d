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
SIM-66:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T03:31:22-05:00 | 2026-12-28T04:47:04-05:00 | 1h 15m | PR 337 | stale check: small drift; done |

Started 2026-12-28T03:31:22-05:00 · Resolved 2026-12-28T04:47:04-05:00 · Elapsed 1h 15m · Active 1h 15m

SIM-65:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T04:48:14-05:00 | 2026-12-28T05:41:32-05:00 | 0h 53m | PR 341 | stale check: no drift; done, target not reached |

Started 2026-12-28T04:48:14-05:00 · Resolved 2026-12-28T05:41:32-05:00 · Elapsed 0h 53m · Active 0h 53m

## Outcome of SIM-66 (2026-12-28)
- **Intent:** in V the AI passes crates from friend to friend and carries some out.
- **Applied solution** (`sim/ArmouredTrain.kt`, one line in `Ai.kt`):
  - The way out is measured over the ground (`wayField`: heights, rough ground, falls), not in king's moves, which were up to 9" short.
  - The relay: `relayed` follows a crate along the friends who can still walk this Turn; a carrier walks to its way out or to such a friend, `handOver` prices the hand-over by the way it saves, one friend waits a Move ahead, and `crateHaste` has the carrier go before the friends it hands to.
  - Doors: in Turns 1 and 2 the model soonest at a locked door (in Turns, not inches) makes for it.
  - Tests: five in `TrainCratesTest`.
- **Before, 400 games of the old AI with 700-ducat templates of every faction:** 128 crates carried out. The 0 in 40 of the finding came from two pairs of warbands with few fast models.
- **Why carriers fail:** crates are 20" to 25" from the way out and come out in Turn 3 on average, so a 6" model alone has no time.
- **Measured, new AI against old, 400 games a row, sides and lists balanced:**

| New AI has | Wins, draws, losses | Points | Crates out, new and old | Games with one, new and old |
|---|---|---|---|---|
| the relay | 185, 26, 189 | 49.5% | 88, 63 | 70, 52 |
| the doors | 193, 28, 179 | 51.8% | 83, 58 | 67, 48 |
| both (kept) | 187, 32, 181 | 50.8% | 92, 60 | 72, 50 |

  Both sides with the new AI, 400 games: 190 crates out, 926 destroyed, 614 emptied, 270 hand-overs. Each side gets one out in 78 games of 400, so at least one game in five has an escape, the target. The AI's own time a game is the same (2,514 and 2,516 ms).
- **Left out:** nothing. **Phone test:** none.

## Outcome of SIM-65 (2026-12-28)
- **Intent:** in VI the AI hurts the Dragon for good, with an Undying Marker now and then.
- **Step 1, why it never happened: not a rules bug.** In 200 games of the old AI no Bloodbath was ever rolled for the Dragon. The AI spent its BLOOD MARKERS at once on +1 INJURY DICE, and an Injury Roll that is not a Bloodbath can only leave an Undying Dragon Down (p.87). It never held more than 3 markers. What the 43 attacks of SCENARIOS-26 counted was not found out.
- **Step 2, by hand:** with 70% to hit, a Bloodbath takes it Out of Action 17.5% of the time from the ground, 37.5% from its back or with one more INJURY DIE, 61.7% with both. The chance that a fresh Dragon gets a marker in one Turn, all markers saved for the Bloodbath:

| Attacks in the Turn | 4 | 5 | 6 | 8 | 10 |
|---|---|---|---|---|---|
| from the ground | 0.3% | 0.9% | 1.7% | 4.5% | 8.9% |
| from its back, or +1 INJURY DIE | 3.3% | 8.1% | 13.9% | 27.7% | 42.4% |
| both | 13.7% | 27.6% | 41.1% | 63.7% | 79.2% |

  A warband rarely gets more than two or three attacks on it in a Turn, and it loses markers when it is Activated.
- **Applied solution** (`sim/DragonHunt.kt`, two lines in `Ai.kt`): `dragonSpend` keeps the markers until they pay for a Bloodbath, then puts them all into it; on a Defiant Dragon it spends none, for the sixth marker ends that (p.88); after that it takes whatever roll slays it most often. `dragonAttackWorth` prices an attack with the roll it can pay for now. Tests: three in `DragonTest`.
- **Measured, new AI against old, sides and lists balanced:**

| New AI has | Against | Games | Wins, draws, losses | Points | Undying Markers, new and old |
|---|---|---|---|---|---|
| saving the markers (kept) | old | 160 | 74, 13, 73 | 50.3% | 3, 0 |
| saving the markers (kept) | old | 400 | 178, 49, 173 | 50.6% | 1, 1 |
| and attacking together | old | 400 | 178, 46, 176 | 50.3% | 4, 1 |
| and attacking together | saving only | 400 | 182, 44, 174 | 51.0% | 5, 3 |
| and attacking together | saving only | 1,000 | 439, 109, 452 | 49.4% | 10, 11 |

  In all, a side that saves its markers got 18 Undying Markers in 1,960 games, one with the old AI 3 in 1,760. The AI's own time a game is the same (within 2%). The Dragon was never slain.
- **The target, one game in five, is not reached:** about 2 games in 100. Prices up to four times as high for attacks on the Dragon brought no more markers and up to 4 points fewer wins (160 games each). As step 5 says, that is the book's Dragon.
- **Left out:** the gang-up of step 4: 1,000 games showed no gain, so it and its test were dropped. **Phone test:** none.
