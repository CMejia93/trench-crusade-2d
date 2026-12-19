# SIM-5 (Black Grail) and SIM-6 (INFECTION MARKERS): simulate the Cult of the Black Grail (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM (large; also touches odds, AI, app markers).
Sources: Rulebook p.26 (INFECTION MARKERS keyword: "causes INFECTION MARKERS instead of BLOOD MARKERS … see Infection Markers in the Black
Grail Warband Compendium"), Rulebook p.45/48/79 (skills and scenario text that mention them), `docs/black-grail-audit-v1.1.md` (summary: placed
like BLOOD MARKERS, spread at Activation, spent like BLOOD MARKERS), rule texts in `rule-info.json` / `item-info.json`.
**Step 0 is mandatory:** the full Infection Markers rules are in the Black Grail compendium (not staged in this planning session). Read that
section and write it out in `docs/black-grail-audit-v1.1.md` before any code.

## Part 1: INFECTION MARKERS core (the backbone; everything else waits on it)
Model on BLOOD MARKERS, which the engine already handles end to end (placement by Injury Rolls, spending for Bloodbath by the opponent, the
Blood Marker prompt, REGENERATE, removal ACTIONs, the 6th-marker rule, odds).
1. **State:** `ModelState.infection: Int` beside `blood`; `ViewState`/`ModelView` carry it; the unit panel shows it (status plan: in the
   status panel only); the 2D marker pips (behind the Options switch) get an infection colour.
2. **Placement:** an Injury Roll from an attack or item with the INFECTION MARKERS keyword places INFECTION instead of BLOOD (Rulebook
   p.26). One switch in the Injury step: `markerKind(attack) = INFECTION | BLOOD`.
3. **Spread at Activation** and **spending** (per the compendium text, step 0): implement exactly as written; the spending side reuses the
   Bloodbath / `SpendOnAttack` machinery with a marker kind.
4. **Total markers:** Rulebook p.79 Bloodletting counts "the sixth BLOOD MARKER or the sixth INFECTION MARKER": check whether 6 of each or
   6 in total make a model Out (compendium decides) and implement in the same place as the 6-BLOOD rule.
5. **Removal:** Gift of the Sacrament (Procession), Arise and Be Healed, Tend to the Flock (p.48), Feast on Disease (p.45), Grail Plague (p.48)
   already mention INFECTION in their texts: extend their removal to either kind ("remove 1 BLOOD or 1 INFECTION": a small prompt or the AI
   picks the kind that hurts most).
6. **Odds:** every preview that counts BLOOD MARKERS (Blood Marker prompt, injury odds, Bloodbath) takes the kind into account.
7. **AI:** values infection like blood plus its spread risk.

## Part 2: rules built on INFECTION MARKERS
| Rule | Source | Summary | Est. |
|---|---|---|---|
| Plague Blade, Beelzebub's Axe, Putrid Shotgun, Infected Proboscis, Infested Carcasses (+5) | weapons, Grail Hound p.15 | INFECTION MARKERS keyword | in Part 1 (keyword) |
| Semi-Sentient Bullets (Infested Rifle) | item | Critical Success → the Injury Roll has INFECTION MARKERS | 1 h |
| Self Sacrifice (Viscera Cannon) | item | after a hit, up to 3 BLOOD on the shooter and as many INFECTION on the target | 2 h (owner's choice of 0-3: AI by value; human prompt) |
| Beelzebub's Touch | Lord of Tumours p.10 | a Melee Attack placing markers places 1 extra INFECTION | 1 h |
| Parasite Host | Corpse Guard p.12 | a Melee Attack placing markers lets it remove 1 own BLOOD or INFECTION | 1 h |
| Disease Carrier | Grail Hound p.15 | an enemy Activated within 1" gains 1 INFECTION | 1 h |
| Bolgias Gut (Grail Strain) | Thrall p.13 | Burst ACTION or when an enemy ends a move within 3": 3" -1 INJURY DICE GAS INFECTION attack on all in LoS; Thrall Out | 4 h (reactive trigger after enemy moves: a hook in `GameMovement` end-of-move) |
| Hegemon's Will | Dirge p.17 | Executor/Plague Knight removes INFECTION from enemies and gives a Bereaved within 18" one Command per marker | 1 d (Command ACTIONs exist for the Slavemaster: reuse) |
| Plague Almoner | Plague Knight Rank p.11 | its Bloodbath Rolls cost 1 marker less | 1 h |
| Broken Crown | — | **text not in our data**: read it in step 0 | ? |

## Part 3: Black Grail rules not about infection
| Rule | Summary | Pattern | Est. |
|---|---|---|---|
| Terrifying (p.6) | opponent -1 DICE to Morale unless THE COURT / BLACK GRAIL | Morale modifier | 1 h |
| Bodyguard (Corpse Guard p.12) | take a hit for a BLACK GRAIL model within 1" (not BLAST / Flame Cannon) | same as Trench Pilgrims Bodyguard (SIM-2) | 1 h after SIM-2 |
| Power of the Black Grail (shield) | when targeted by a Ranged Attack: Success Roll; Success -2 DICE to the attack, Critical: the attack fails | defensive roll in `GameAttacks` before the hit roll; odds include it | 3 h |
| Terrifying Hallucinations (Parasite Grenades) | after the Injury Roll the target can be moved up to 3" straight | forced move (attacker's choice of direction: AI picks; human prompt to pick a point) | 3 h |
| Maddening Buzzing (Herald p.14) | enemy Success Rolls within 8" become Risky | roll-type modifier (aura) | 2 h |
| Tapeworm Throng (Strain) | -1 DICE to Ranged Attacks against it at Short Range unless NEGATE FEAR | attack modifier | 1 h |
| Leech Grip (Strain) | an enemy that Retreats within 1" gains 1 BLOOD MARKER | retreat hook | 1 h |
| Amalgam: Absorb, Trample ACTION, Unstoppable | Absorb removes BLOOD and may restore TOUGH; Trample: IGNORE ARMOUR attack on a Down enemy; no free strikes from ≤32mm bases | three small rules (read Absorb's exact trigger in step 0) | ½ d |
| Curse on Creation | campaign | campaign group | — |
| Bombardment Horde BLAST option | Gluttonous Arsenal may swap AUTOMATIC 3 for BLAST 3" + SCATTER | alternative profile (pattern P6) | 2 h |

## Order
Step 0 (read and write the rules) → Part 1 (core, with tests and the app showing the markers) → Part 3 (independent of infection; can run in
parallel) → Part 2.

## Tests
`InfectionMarkersTest` (placement instead of blood, spread, spending, the 6-marker rule, removal of either kind, odds = resolver),
`BlackGrailSimTest` per Part 2/3 batch, a slow whole-game test with two Black Grail warbands, quick suite + slow classes, flags removed and
`WarbandRulesTest` passing. Cite Rulebook p.26 and the compendium pages.

## Size
Part 1: 3-4 days. Part 2: 2-3 days. Part 3: 2 days. About 8 days in all, `[THREAD]` over several conversations.

## Proposed backlog change
- **SIM-6 (INFECTION MARKERS part)** and **SIM-5 (Black Grail part)** → one item **SIM-13** [THREAD]: read the compendium's Infection
  Markers rules first; core markers modelled on BLOOD MARKERS; then the rules that use them; Black Grail's other rules in parallel:
  `docs/plans/archive/2026-12-13-sim-5a-black-grail-infection-markers.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (SIM-13)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T03:53:39-05:00 | 2026-12-15T04:31:26-05:00 | 38m | 105def6 | done |

Started 2026-12-15T03:53:39-05:00 · Resolved 2026-12-15T04:31:26-05:00 · Elapsed 38m · Active 38m

## Outcome (2026-12-15): SIM-13
- **Intent:** the Black Grail rules the simulator still left out (batch 2).
- **Applied solution (105def6):** Self Sacrifice, Bolgias Gut, Hegemon's Will, Broken Crown, Bodyguard, Power of the Black Grail, Terrifying Hallucinations, Plague Almoner, Tapeworm Throng, Leech Grip on a Retreat, the Amalgam's Absorb, Trample and Unstoppable, the Bombardment Horde's BLAST, and the Infernal Mine of SIM-15. The player is asked about Self Sacrifice, leaving and setting off the mine, and where a commanded Bereaved moves.
- **Tests:** `BlackGrailRulesTest`; full run: 1640 tests, 0 failed, and the slow classes.
- **Choices made while Christian was away:** an Infernal Mine can be left only after a shot at a point or a scattered shot, one per Sea Hag, and it goes away when the Hag is Out of Action; Hegemon's Will takes its marker from the cheapest infected enemy by itself and commands only Bereaved that are not Down; weapons that hit automatically still face the Grail Shield roll, where only a Critical Success matters; the odds shown before a shot do not include the shield's roll; Trample is an ACTION of its own, for the Brazen Bull too; Absorb is resolved after the ACTION; with the INFECTION MARKERS Keyword the extra marker of GAS, FIRE or SHRAPNEL is an Infection Marker.
- **Left out:** Curse on Creation (campaign). **Phone test:** none.
