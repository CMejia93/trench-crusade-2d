# RULES-34: the match rules the app labels "not simulated" (plan)

Written against 4fb08465 (main, 2026-12-25, the planner). No code changed or run. The texts below are from `item-info.json`; read each page in `rules/` before its code. Never copy book text into the repo.

**Lane, model, size:** [THREAD] [Opus], one thread, a commit per item. Part A (common kit) 4-5 h, part B (☼ items) 3 h. Part C (Lordship of This World, Piece of Silver) about 6 h more, and **only if Christian asks for it** (question sent 2026-12-25).
**Order:** after MOVE-22 is merged or closed, and after the RULES-30 to 35 thread (same files: `GameAttacks.kt`, `GameTurns.kt`, `GameMovement.kt`).
**Collisions checked (4fb08465):** as `2026-12-25-rules-30-35-general-rules.md`. RULES-27 edits `item-info.json` too (another entry).

**Used today:** Blasphemous Staff in 3 templates (Shoal), Bestial Skin Cloak in 1 (Lust Divan), the Warlock of Heretic Legions in templates of that faction; the rest in none. Only their games change.

**For every item:** drop `UNMODELED` in `rules.json` or `weapons.json` and "(not simulated)" in the texts (EN, ES, `enHash`); `NotSimulatedLabelsTest` and `MercenaryHiresV11Test` ("...are flagged not simulated") follow; the faction's audit doc and 02 "Known gaps"; one test with the item's name and page. A choice of the player gets a method in `BloodChooser` with an automatic answer for the AI, and a card (`ChoiceCard`) for a human. Every bonus is shown in the odds: put it in the context (`attackContext`, `actionRoll`, `dashDiceParts`), never only in the roll.

## Part A: common kit
1. **Silenced Pistol, Silent** (Rulebook p.35): +1 DICE when the attacker is in contact with a terrain piece at least 1/2" tall that lies between it and the target. The game has this test for "the shooter is in cover" (`inCover(t, a)`, used by Sharpshooter): use it with the 1/2" height. In `attackContext`.
2. **Hellbound Soul Contract, Fiery Exodus** (p.40): when its bearer goes Out of Action, before it is removed, 1 Blood Marker on each enemy within 1" without NEGATE FIRE. Out of Action is set at several places (attacks, hazards, specials): one function `onOut(m)` called where `takenVp` scores (RULES-31 gathers those places). DEMONIC models: only NEGATE FIRE is named, so they do get the marker.
3. **Blasphemous Staff, Evil Power** (Heretic Legions p.7): +1 DICE on the bearer's rolls except Dash ACTIONS, Ranged and Melee Attacks. In `fixedTestParts` and `testDice`, not for a roll whose label is a Dash; goetic attacks: decide by the page whether they are Ranged Attacks. Read whether Injury Rolls count as "rolls" (planner: no).
4. **Tartarus Claws, Harrowing Assault** (p.7): once per Turn, when an attack with them takes a model Down or Out of Action, the attacker may move up to 3" at once with no free strikes, also to within 1" of another enemy, and then may take a second Fight ACTION against that one. As the Bow of Alamut's Slipstream (`act.slipTo`) for the offer, `retreatSearch` for the cells; then one Fight allowed although `act.fought`, only against a model it was not engaged with before. AI: go to the best new target in reach, else stay.
5. **Goetic Warlock in Heretic Legions and Naval Raiders** (Mercenaries p.13): it pays its spells with the Blood Markers of enemy models or friendly Wretched, not Sin Markers. `spellUnits`, `takeUnits` and `payBlood` (`GameFactions.kt`) get this caster's case; `paySin` offers those models. Entries `goetic-warlock-legions`, `goetic-warlock-naval`. The AI's worth of a spell (`Ai.kt`) reads `spellBlood`: a marker taken off an enemy is worth something to the enemy, weigh it as `spendOnTest` does. Texts name BLOOD MARKERS. Measure the Heretic Legions lists that hire it before and after.
6. **Gather Knowledge** (Mercenaries p.9): a warband with a Combat Biologist has one more Glorious Deed: 3 or more enemies taken Out of Action within 1" of a friendly Combat Biologist. As the other warband deeds (`ScenarioBrief.warbandDeedVp`, `deed`): a counter per side in `onOut`; VP from the page.
7. **Petals of Blood Roses, Glorious Advance** (Court p.19): a friendly DEMONIC model within 3" of the bearer hit by a BLAST attack rolls 1D6 and moves that many inches in a direction of its player's choice, to a point it has Line of Sight to; if it cannot, the attack is a miss and who is hit is worked out again. In the BLAST code (`GameAttacks.kt:420` on), before the Injury Rolls. The hardest of the part: last. If the page leaves the order open, write the reading in the Court audit.

## Part B: ☼ items (Rulebook pp.68-74)
1. **Great Banner of New Antioch, Rally to the Flag:** on a Morale Check the player chooses Success or flee. In `morale` (`GameTurns.kt`), also with the bearer Down. The AI and the default choose Success; a human is asked only for the choice to flee, as `soundRetreat`. "Hold Your Ground": a Success counts as passed.
2. **Ducal Winged Armour, Steadfast:** Down on the Injury Table counts as a Minor Hit. The `STANDFAST` tag of Machine Armour does this for attacks; give it to this item, and check that both rules say the same about falls and Dangerous Terrain (`applyHazardInjury` has no such line today).
3. **Regimental Kaşık:** friendly Janissaries Out of Action do not count in the Morale Phase (both sides of the comparison in `morale`: read the page); counts as a Musical Instrument for Mehterân only (`nearInstrument` is used for Fanfare too: only the Mehterân line).
4. **Sniper Scope, Enhanced Accuracy:** one Ranged Weapon with "Rifle" in its name gains IGNORE LONG RANGE. With one such weapon it is that one; with two, the more expensive, and the text says so. No choice in the Builder now. Which weapons: by name in the data, once, in a test.
5. **Bestial Skin Cloak, Spirit of the Beast:** once per Turn +1 DICE or +1 INJURY DICE on a Melee Attack, or +1 DICE on a Dash. As the other once-per-Turn choices: asked before the roll. AI: the Dash if it would then charge, else whichever adds more to the chance of Down. The Hunter who has it cannot cast Oracle Beast Cloak: `oracleTurn`'s condition and its odds.
6. **Cruel Helmet, Gruesome Weight:** the model is deployed Down; attacked on Turn 1 before it has Activated: 1 more Blood Marker even on a miss. "Placed Down" also places a Blood Marker (`placeDown`)? Read p.69.
7. **Trench Companion:** nothing in the engine disbands a Fireteam in a match. If p.74 agrees, there is nothing to simulate: the text says that instead, and the tag goes.

## Part C: only with Christian's yes
1. **Lordship of This World** (9 ☼): after deployment, move one terrain piece up to 8" by 8" by 6", with enemies on it carried along and those under it deployed again. The board, its sight and clearance maps, objectives, 2D and 3D pictures and online play must all take a changed table before Turn 1, plus a screen to pick and drag the piece. About 4 h.
2. **Piece of Silver** (12 ☼): three dice set to 6 that may replace a die about to be rolled, one per roll, never an Injury or Bloodbath Roll. Asked before nearly every roll: it needs a control that does not interrupt (a counter to arm before the roll), a rule for the AI, and dice that come from a pool in `SuccessRoll`. About 2 h.
Without a yes both stay labelled "not simulated", and 02 "Known gaps" names them as the only two.

Commits: `RULES: RULES-34 <item>: <what it now does>`.

## Checks
Each item's test; after each part `python tools/quicktest.py --run` and the slow classes of `docs/testing.md` that play whole games. After A3 and A5 play the lists that have them before and after. `python3 tools/rule_tests.py --no-map`: every new rule tested.
**Phone test:** one entry in 07 for the cards of Tartarus Claws and Bestial Skin Cloak.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
