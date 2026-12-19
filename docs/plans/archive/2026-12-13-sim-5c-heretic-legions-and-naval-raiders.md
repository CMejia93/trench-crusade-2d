# SIM-5 (Heretic Legions and Heretic Naval Raiders): simulate their remaining rules (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM. Sources: `docs/heretic-legions-audit-v1.1.md`,
`docs/naval-raiders-audit-v1.1.md`, 02 Known gaps, texts in the data. Both factions share the Heretic Priest's Puppet Master and the
Levitate / Leviathan Bell pattern; one plan, two batches.

## Shared
| Rule | Summary | Pattern | Est. |
|---|---|---|---|
| Puppet Master ACTION | Heretic Priest: Risky roll; on a Success pick 1 model (friend or foe) within 12" in LoS and move it up to D6" in a straight line (may end within 1" of an enemy, Retreat, Climb, Jump, Jump Down; rest of the text in the data) | P1 ACTION + forced straight-line move (`forcedStep`) with a chosen direction | human: pick the model and a direction/point (tap on the map) — tell Christian first | 1 d |
| Levitate (Artillery Witch) / Leviathan Bell (Drowned Chorister +10) | no Risky roll to Climb or Jump; no Injury Roll for a Fall | flags read by the climb/jump/fall code | 1 h |

## Heretic Legions
| Rule | Summary | Pattern | Est. |
|---|---|---|---|
| Hide | **text not found**: read step 0 | ? | ? |
| Dark Blessing | a Wretched taken Out: 1 BLESSING MARKER next to the nearest friendly ELITE HERETIC | post-Out hook | 30 min |
| Abiotic Life | -1 INJURY DICE to GAS Injury Rolls for an Artillery Witch | injury modifier | 30 min |
| Chattel | campaign (sold in the Quartermaster Step) | campaign group | — |
| Ghosts: Sarcophagus Mine trigger | **text not found**: read step 0 (mine trigger; reuse the Sapper's MINED pieces) | mine pattern (`set-mine`) | ? |
| Ghosts: 3" Dash, Death From On High | 3" Dash: read the text; Death From On High (Tank Palanquin): +3" height for Elevated Position | Dash distance flag; Elevated height offset | 2 h |
| Avarice: Choking Gas (Gas Bombs) | hit but not Out: staggers D3" straight away from the Witch / the blast point, even if Down; no Climb | forced move | 2 h |
| Avarice: Price of Greed ACTION | replaces Puppet Master: Risky roll; Success: Injury Roll on an enemy within 12" in LoS, +1 INJURY DICE on a Critical and per -1 INJURY MODIFIER on the target | P1 + direct Injury Roll | 3 h |
| Avarice: Rune of Mammon (Coin Hammer) | an Injury Roll placing BLOOD gives the wielder 1 BLESSING MARKER | post-injury hook | 30 min |
| Avarice: Golden Calf Altar, Standard of Mammon, Worship Mammon | **texts not found**: read step 0 (an Altar: reuse Court's Altar code, `AltarTest`) | ? | ½-1 d |
| Avarice: Target of Wrath (Tarnished Armour) | enemies that Activate within 12", in LoS and reachable without Dangerous/Climb/Jump/Diving Charge, must Charge the wearer as their first ACTION | `legalActions` restriction at Activation start (AI and human) | 3 h |

## Heretic Naval Raiders
| Rule | Summary | Pattern | Est. |
|---|---|---|---|
| Fade ACTION, Abyssal Armour | Abyssal Armour (+5): water is Open terrain, and Fade counts as Cover in it; **Fade text not found**: read step 0 | terrain-type override + a Cover flag | 3 h |
| Infernal Mine (Sea Hag +10) | an Infernal Bomb may stay as a mine after scatter; detonates when an enemy ends a move within 3" or with a Detonate ACTION; 1 at a time | mine pattern + end-of-move trigger (shared with Bolgias Gut, SIM-13) | 4 h |
| Boarding (Boarding Axe) | +1 DICE to Risky rolls to Climb a sheer surface | climb roll modifier | 30 min |
| Blood Frenzy (Shark Tooth Talisman) | once per game: if any model within 1" has BLOOD MARKERS, +1 DICE to its Melee Attacks for the rest of the Activation | owner's once-per-game choice (AI: first time it applies; human: small prompt) | 2 h |
| Choir: Dread Harmony | **text not found**: read step 0 | ? | ? |
| Shoal: Chosen Sons | first enemy taken Out in melee by an Anointed Heretic Raider: it gains TOUGH for the rest of the game | post-kill hook + keyword gain | 1 h |
| Campaign Tormentor Chains | campaign | campaign group (RULES-3) | — |

## Order
Step 0 (read the missing texts: Hide, Sarcophagus Mine, Ghosts' Dash, Golden Calf Altar, Standard of Mammon, Worship Mammon, Fade, Dread
Harmony) → small modifiers (both factions) → Puppet Master (needs a point-picking prompt; ties in with SIM-10's point targeting) → mines →
Avarice Altar / Standard / Worship → Target of Wrath.

## Tests
`HereticLegionsSimTest`, `NavalRaidersSimTest`, per batch, rules cited; slow whole-game tests for each faction; flags removed;
`WarbandRulesTest`; quick suite + slow classes.

## Size
About 5-6 days, `[THREAD]` over several conversations.

## Proposed backlog change
- **SIM-5 (Heretic Legions + Naval Raiders part)** → **SIM-15** [THREAD]: step 0 reading, then shared Puppet Master / Levitate, small
  modifiers, mines, Avarice's Altar and Target of Wrath:
  `docs/plans/archive/2026-12-13-sim-5c-heretic-legions-and-naval-raiders.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (SIM-15)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T03:47:55-05:00 | 2026-12-15T04:17:09-05:00 | 29m | ad6f80e | done; the Infernal Mine is in the SIM-13 commit |

Started 2026-12-15T03:47:55-05:00 · Resolved 2026-12-15T04:17:09-05:00 · Elapsed 29m · Active 29m

## Outcome (2026-12-15): SIM-15
- **Intent:** the rest of the Heretic Legions and Naval Raiders rules.
- **Applied solution (ad6f80e):** Puppet Master, Hide and Fade, Sarcophagus Mine, Price of Greed, Golden Calf Altar, Standard of Mammon, Target of Wrath, Dread Harmony, Abyssal Armour, Death From On High and the 3" Dash. Most of it came from the unreviewed branch `wip/sim-15-found` (ac0684f), read against the books and corrected. The Infernal Mine shares its code with Bolgias Gut, so it is in the SIM-13 commit.
- **Corrected from the branch:** Hide ends for any model that is moved, checked at the end of the move; the Kneel Before Me dice are shown; Target of Wrath only forces a Charge whose route has no hazard; the player is asked before a Sarcophagus Mine goes off.
- **Tests:** `Sim15Test`; full run with SIM-3: 1621 tests, 0 failed.
- **Choices made while Christian was away:** Puppet Master does not Climb on the way; the Altar's Illusions follow its bearer and double the movement cost; water counts as larger than 32mm from two cells up.
- **Left out:** the Place Altar ACTION of the Golden Calf Altar; the campaign rules (Worship Mammon, Chattel, Tormentor Chains), which belong to BUILD-1; the release-signing snippet of the branch, which belongs to BUILD-3b. The branch can be deleted. **Phone test:** none.
