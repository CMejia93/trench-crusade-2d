# RULES-34: the match rules the app labels "not simulated" (plan)

Written against 4fb08465 (main, 2026-12-25, the planner). No code changed or run. Checked by the planner against the pages (2026-12-25): the book wins over `item-info.json`, which is wrong in the places named below. The books are not needed again except where it says "read". Never copy book text into the repo.

**Lane, model, size:** [THREAD] [Opus], one thread, a commit per item. Part A (common kit) 4-5 h, part B (☼ items) 3 h. Part C (Trench Companion, Lordship of This World, Piece of Silver) about 10 h more, **approved by Christian on 2026-12-25**; it starts once RULES-36 and DOCS-17 are on main (same files).
**Order:** after MOVE-22 is merged or closed, and after the RULES-30 to 35 thread (same files: `GameAttacks.kt`, `GameTurns.kt`, `GameMovement.kt`).
**Collisions checked (4fb08465):** as `archive/2026-12-25-rules-30-35-general-rules.md`. RULES-27 edits `item-info.json` too (another entry).

**Used today:** Blasphemous Staff in 3 templates (Shoal), Bestial Skin Cloak in 1 (Lust Divan), the Warlock of Heretic Legions in templates of that faction; the rest in none. Only their games change.

**For every item:** drop `UNMODELED` in `rules.json` or `weapons.json` and "(not simulated)" in the texts (EN, ES, `enHash`); `NotSimulatedLabelsTest` and `MercenaryHiresV11Test` ("...are flagged not simulated") follow; the faction's audit doc and 02 "Known gaps"; one test with the item's name and page. A choice of the player gets a method in `BloodChooser` with an automatic answer for the AI, and a card (`ChoiceCard`) for a human. Every bonus is shown in the odds: put it in the context (`attackContext`, `actionRoll`, `dashDiceParts`), never only in the roll.

## Part A: common kit
1. **Silenced Pistol, Silent** (Rulebook p.35): +1 DICE when the attacker is in contact with a terrain piece at least 1/2" tall that lies between it and the target. The game has this test for "the shooter is in cover" (`inCover(t, a)`, used by Sharpshooter): use it with the 1/2" height. In `attackContext`.
2. **Hellbound Soul Contract, Fiery Exodus** (p.40): when its bearer goes Out of Action, before it is removed, 1 Blood Marker on each enemy within 1" without NEGATE FIRE. Out of Action is set at several places (attacks, hazards, specials): one function `onOut(m)` called where `takenVp` scores (RULES-31 gathers those places). DEMONIC models: only NEGATE FIRE is named, so they do get the marker.
3. **Blasphemous Staff, Evil Power** (Heretic Legions p.7): +1 DICE on the bearer's rolls except Dash ACTIONS, Ranged and Melee Attacks. In `fixedTestParts` and `testDice`, not for a roll whose label is a Dash; goetic attacks: decide by the page whether they are Ranged Attacks. Injury Rolls: the page says "rolls for a model"; planner: Success Rolls taken for it, not Injury Rolls. Write the reading in the Heretic Legions audit.
4. **Tartarus Claws, Harrowing Assault** (p.7): once per Turn, when an attack with them takes a model Down or Out of Action, the attacker may move up to 3" at once with no free strikes, also to within 1" of another enemy, and then may take a second Fight ACTION against that one. As the Bow of Alamut's Slipstream (`act.slipTo`) for the offer, `retreatSearch` for the cells; then one Fight allowed although `act.fought`, only against a model it was not engaged with before. AI: go to the best new target in reach, else stay.
5. **Goetic Warlock in Heretic Legions and Naval Raiders** (Mercenaries p.13): it pays its spells with the Blood Markers of enemy models or friendly Wretched, not Sin Markers. `spellUnits`, `takeUnits` and `payBlood` (`GameFactions.kt`) get this caster's case; `paySin` offers those models. Entries `goetic-warlock-legions`, `goetic-warlock-naval` (the page names only Heretic Legions Warbands and is silent on Naval Raiders, so the Warlock could pay nothing there: the same rule for both is a reading; write it in the audit). The AI's worth of a spell (`Ai.kt`) reads `spellBlood`: a marker taken off an enemy is worth something to the enemy, weigh it as `spendOnTest` does. Texts name BLOOD MARKERS. Measure the Heretic Legions lists that hire it before and after.
6. **Gather Knowledge** (Mercenaries p.9): a warband with a Combat Biologist has one more Glorious Deed: 3 or more enemies taken Out of Action within 1" of a friendly Combat Biologist. As the other warband deeds (`ScenarioBrief.warbandDeedVp`, `deed`): a counter per side in `onOut`. The page gives no VP: 1, as Petty Noble has in `warbandDeedVp`.
7. **Petals of Blood Roses, Glorious Advance** (Court p.19; corrected 2026-12-25, the first version wrongly moved the model): when a BLAST Ranged Attack would hit a friendly DEMONIC model within 3" of the bearer, directly or in the blast, its **target point** moves; no model does. Roll 1D6: the bearer's player picks a new point exactly that many inches from the old target, in any direction, with a Line of Sight between the two; it may be on the table, on a terrain piece or on a model's base. Then who is hit is worked out again from the new point, as for any BLAST. No legal point: the attack is a miss. In the BLAST code (`GameAttacks.kt:420` on), after the Success Roll and before any Injury Roll. Planner's readings, for the Court audit: at most once per attack; the new target is a point, so the extra INJURY DICE of a Critical Success goes to nobody; a miss through the Petals does not SCATTER.

## Part B: ☼ items (Rulebook pp.68-74)
1. **Great Banner of New Antioch, Rally to the Flag:** on a Morale Check the player chooses Success or flee. In `morale` (`GameTurns.kt`), also with the bearer Down. The AI and the default choose Success; a human is asked only for the choice to flee, as `soundRetreat`. "Hold Your Ground": a Success counts as passed.
2. **Ducal Winged Armour, Standfast** (the book's name; ours says Steadfast: correct EN and ES): Down on the Injury Table counts as a Minor Hit. The `STANDFAST` tag of Machine Armour does this for attacks; give it to this item, and check that both rules say the same about falls and Dangerous Terrain (`applyHazardInjury` has no such line today).
3. **Regimental Kaşık:** while its bearer is on the battlefield, friendly Janissaries that are **Down or** Out of Action do not count in the Morale Phase (our text leaves out Down and the bearer: correct it). In `morale`: they leave the count of the lost, not the size of the warband; counts as a Musical Instrument for Mehterân only (`nearInstrument` is used for Fanfare too: only the Mehterân line).
4. **Sniper Scope, Enhanced Accuracy:** one Ranged Weapon with "Rifle" in its name gains IGNORE LONG RANGE. With one such weapon it is that one; with two, the more expensive, and the text says so. No choice in the Builder now. Which weapons: by name in the data, once, in a test.
5. **Bestial Skin Cloak, Spirit of the Beast:** once per Turn +1 DICE or +1 INJURY DICE on a Melee Attack, or +1 DICE on a Dash. As the other once-per-Turn choices: asked before the roll. AI: the Dash if it would then charge, else whichever adds more to the chance of Down. The Hunter who has it cannot cast Oracle Beast Cloak: `oracleTurn`'s condition and its odds.
6. **Cruel Helmet, Gruesome Weight:** the model is deployed Down. **Our text for the rest is wrong:** the book says that when it is the target of a **Torture ACTION** on Turn 1 before it has Activated, the model that tortures gains 1 extra **SIN MARKER**, even if the attack misses. Correct EN and ES. A Torture of a Down model is not offered today (`GameSpecials.kt:361`, `it.status == Status.ACTIVE`), and Court p.9 does not ask for a standing one: allow it at least for this model, and AI and odds with it. Deployed Down is without a Blood Marker: nothing took it Down.

## Part C: approved by Christian (2026-12-25)
0. **Trench Companion** (1-3 ☼, p.74): not a small effect but a **second model**, an animal with its own profile (8", +0 Melee, no armour, 25 mm, Agile, no Battlekit). It deploys after its owner, counts for the Initiative and not for Morale Checks. Options at +1 ☼ each: a Fireteam with its owner; one of Guardian, Hellbeast, Martyrdom Companion, Mercy Companion (the last drags Down friends). Our text ("cannot be disbanded") is not in the book: correct it in any case, in part B. Needs the Builder (a model that hangs on an item), deployment, a figure, the AI. About 4 h.
1. **Lordship of This World** (9 ☼): after deployment, move one terrain piece of up to 8" by 8" exactly 6" (corrected 2026-12-25: the 6" is the move, not a size), with enemies on it carried along and those under it deployed again. The board, its sight and clearance maps, objectives, 2D and 3D pictures and online play must all take a changed table before Turn 1, plus a screen to pick and drag the piece. About 4 h.
2. **Piece of Silver** (12 ☼): three dice set to 6 that may replace a die about to be rolled, one per roll, never an Injury or Bloodbath Roll. Asked before nearly every roll: it needs a control that does not interrupt (a counter to arm before the roll), a rule for the AI, and dice that come from a pool in `SuccessRoll`. About 2 h.
The page of Lordship says nothing of 1" from other terrain, which our text adds: correct it.
As each one is built, take it off 02 "Known gaps", which names these three as the only match kit left. One commit per item, each on main by itself, in the order Piece of Silver, Trench Companion, Lordship of This World (smallest first).

Commits: `RULES: RULES-34 <item>: <what it now does>`.

## Checks
Each item's test; after each part `python tools/quicktest.py --run` and the slow classes of `docs/testing.md` that play whole games. After A3 and A5 play the lists that have them before and after. `python3 tools/rule_tests.py --no-map`: every new rule tested.
**Phone test:** one entry in 07 for the cards of Tartarus Claws and Bestial Skin Cloak.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T03:26:00-05:00 | 2026-12-25T04:29:00-05:00 | 1h 3m | 33591b1e to 463e9046 | parts A and B done, A7 amended; part C waits for Christian |
| secondary account, cloud (Opus) | 2026-12-25T09:59:00-05:00 | 2026-12-25T11:24:00-05:00 | 1h 25m | 9440da86, 382c8bee, 08b90eca | part C done (PR 247, 248, 250) |

## Progress (2026-12-25)
Parts A and B are on main (pull request 244). Part C is in the Outcome below.
- **A1 Silenced Pistol** (33591b1e), **A2 Hellbound Soul Contract** (aecedd5c, `onOut`), **A3 Blasphemous Staff** (b7617d9a), **A4 Tartarus Claws** (17b9182c, `harrowingAssault`, a card for a human), **A5 Goetic Warlock** (72bbde63, `paysInBlood`), **A6 Gather Knowledge** (78b1cf10), **A7 Petals of Blood Roses** (9cb6ec66, `gloriousAdvance`).
- **B1 Great Banner** (fd28362d, `rally`), **B2 Ducal Winged Armour** (7261be14, `standfast`, now for falls and hazards too, so for Machine Armour as well), **B3 Regimental Kaşik** (70477de5, `lostForMorale`), **B4 Sniper Scope** (c732dc54, `scopedRifle`), **B5 Bestial Skin Cloak** (016c9b65, `beastSpirit`, `beastDash`, cards for a human), **B6 Cruel Helmet** (efd15ecf, `gruesome`). The texts of Trench Companion and Lordship of This World say what the book says (463e9046); both stay labelled.
- Tests: `UnplayedKitTest`, one per item or more. Seven lists against the New Antioch line, 120 games each on seed 11, and two of them again on seed 12: 440 wins of 1,080 after, 446 before. No list moved beyond chance.

**Phone test:** 07 "RULES-34".

## Outcome (2026-12-25)
**Intent.** Battlekit and ☼ items that matter in a match were labelled "not simulated"; they should do what the book says.

**Applied solution.** Parts A and B: see Progress above. Part C (approved by Christian), one commit and one pull request each:
- **Piece of Silver** (9440da86, PR 247): three dice a game that count as a 6, at most one per roll, never an Injury or Bloodbath Roll. The player arms one with a button before a roll, so no card interrupts; the odds shown count it; the AI has its own rule. `SilverPromptTest` and the item's rule test.
- **Trench Companion** (382c8bee, PR 248): `Companion.kt`. The item brings a second model, which the warband list does not show as a member: `Warband.withCompanion` adds it when a game is made. Its Fireteam and its one ability are six purchases (`companion-…`) that need the item. It deploys right after its owner, counts for the Initiative, not for Morale Checks or the warband's size. `CompanionTest`.
- **Lordship of This World** (08b90eca, PR 250): `Lordship.kt`, right after the deployment. The player taps the piece, then where its middle goes, sees the table changed and keeps it or tries again. The board of the match is replaced (`Board.moved`), which 2D, 3D and online play already took. The AI tries its four nearest pieces and moves one only when that gives it better shots or hides its models. `LordshipTest`, `LordshipPromptTest`.

**House readings** (the pages are silent or need a table's judgement): `docs/rules-audit-v1.1.md`, "Readings of the ☼ items".

**Left out.** The Trench Companion is drawn with the Grail Hound's figure: its own drawing belongs with the figure work (APP-146). Its Spanish names wait for Christian's word.

**Phone test:** 07 "RULES-34".
