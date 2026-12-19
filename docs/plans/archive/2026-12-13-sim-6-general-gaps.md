# SIM-6 (general gaps) and the other factions' leftovers: Shaken rolls, Troop Flag LEADER, Patrons, and what no item covers yet (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM. INFECTION MARKERS (also in SIM-6) are planned in
`2026-12-13-sim-5a-black-grail-infection-markers.md`.

## 1. Shaken warband: Success Rolls Risky (02, General)
- Today: Shaken is simulated for Morale (`GameState.shaken`, `GameTurns.kt:~556-569`: a failed check makes the side Shaken; the next turn's
  check is compulsory; a second failure flees; the optional flee-instead prompt exists, `GameState.kt:218`).
- Gap: "Shaken warband making Success Rolls Risky". The Markdown Rulebook's Shaken section (p.23) does not say this; it may come from the
  quickstart or a compendium. **Step 0:** find the source (`tools/book.py --dir rules rulebook -g "Shaken"` and the compendiums); if no
  V1.1 book says it, **drop the gap** from 02.
- If confirmed: in the Success Roll helper, `risky = risky || shaken[m.side]` for the rolls the text names; odds and AI follow from the same
  helper. Test `ShakenRiskyTest`. 1-2 hours.

## 2. Troop Flag LEADER for Morale (Rulebook p.41)
- The Troop Flag is Equipment with the LEADER and HELD keywords. Anything that checks LEADER (Morale bonuses, scenario rules, "if your
  Leader…") checks `m.def.keywords` only, so a Flag bearer is not a LEADER in play.
- Fix: `GameState.hasKeyword(m, k)` = model keywords ∪ keywords of its carried gear (HELD items included while held; check what HELD means
  when the bearer is Down/Out, p.41/p.25), used for LEADER everywhere (grep `"LEADER"` in `sim/`). Pride's Proud Standard already handles its
  own Troop Flag: keep it working.
- Tests: a model with a Troop Flag counts as LEADER for the Morale rule that reads LEADER (cite the page); losing the bearer removes it.
  2 hours.

## 3. Patrons (Dragonslayer, Followers of Saint Patrick)
- Patrons are chosen at the start of a **campaign** (Rulebook p.45 "Campaign rules"); Patron Skills are campaign-only. Followers of Saint
  Patrick is flagged on Éire; Dragonslayer is referenced by the Tank-Splitter Sword text.
- No campaign mode exists, so these move to the campaign group (`2026-12-13-build-1-campaign-costs.md`). Keep the flags; no code now.

## 4. Gaps in 02 that no backlog item names yet (propose SIM-12)
From 02 "Known gaps" and `docs/not-simulated-flags-v1.1.md`:
| Faction | Rules | Notes |
|---|---|---|
| New Antioch / Alba | Rampant Charge (IGNORE DEFENDED OBSTACLE: obstacles are never defended today) | Defended Obstacle exists now (cover plan): implement the IGNORE |
| New Antioch | Flanking ignores a Scenario that makes Infiltrators deploy normally; Specialist Force (campaign) | small Deployment fix; campaign group |
| Éire | Berserker (Blood Markers still placed), Loose Formation | read texts; small |
| Prussia | Tank-Splitter Sword Melt Armour | read text |
| Abyssinia | Vanguard Forces (Flanking) | Flanking exists: check what is missing |
| Sultanate | Killing Squad, Enslaved Mind (Fireteams), Secret Paths, Cartography, Chemistry, Takwin secrets, Bow of Alamut slipstream, Grand Cannon battery, Anqa Guard, Explosive Charges, Slashing Attack Dash retreat | a batch of its own (2-3 days); AI Assassin placement is SIM-8 |
| Court / Mercenaries | Torture Instrument, Pain Amplifier, Temporal Fugue, Eye of God re-rolls, Voice of God / Eye of God (Observer) | see `docs/court-audit-v1.1.md`, `docs/mercenaries-audit-v1.1.md` |
| Pride, Greed | campaign items | campaign group |
Plan for SIM-12: one conversation per faction row group, same method as SIM-2 (read the text, pattern, test, remove the flag).

## Tests
`ShakenRiskyTest` (if kept), `TroopFlagLeaderTest`; per-faction tests for SIM-12; quick suite + slow classes; `WarbandRulesTest`.

## Size
Sections 1-2: half a day, `[CODE]`. Section 4: 5-7 days across factions, `[THREAD]`.

## Proposed backlog changes
- **SIM-6** [CODE]: Shaken-Risky (find the source first, drop it if none) and Troop Flag LEADER from gear; Patrons → campaign group;
  INFECTION MARKERS → SIM-13: `docs/plans/archive/2026-12-13-sim-6-general-gaps.md`.
- **SIM-12** [THREAD] (new): the not-simulated rules of New Antioch, Éire, Alba, Prussia, Abyssinia, Sultanate, Court and Mercenaries listed
  in 02 that no item names yet.

## Outcome (2026-12-13)
- **SIM-6.** Intent: a Troop Flag makes its bearer a LEADER for Morale. Applied: LEADER read from Keywords or carried Equipment (Troop Flag) for Morale and AI target value; Shaken-Risky dropped (not in the V1.1 Rulebook). Commits: b406301. Left out: nothing. Phone test: SIM-6.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (SIM-12)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:04:39-05:00 | 2026-12-15T05:04:13-05:00 | 1h 00m | fda5d0e | done; gun battery left as SIM-25 |

Started 2026-12-15T04:04:39-05:00 · Resolved 2026-12-15T05:04:13-05:00 · Elapsed 1h 00m · Active 1h 00m

## Outcome (2026-12-15): SIM-12
- **Intent:** the rules listed in section 4 that no other item names.
- **Applied solution (fda5d0e):** FIRETEAM: both members can be Activated at once (Rulebook p.26), asked in the app, with the switch button of Faithful Followers; Concentrated Attack now needs a hit in the same joint Activation. Observer: Eye of God, Voice of God. Sultanate: Slashing Attack by Dash, Killing Squad, Secret Paths, Temporal Slipstream, Secrets of Takwin, Cartography & Geometry, Chemistry & Alchemy (Elemental Obstacle), Enslaved Mind, Anqa Guard, Explosive Charges, Othismos, Unstoppable Object. Two general questions (pick an option, pick a cell) serve all of them in the app.
- **Already simulated when checked:** Berserker, Loose Formation, Melt Armour, Vanguard Forces, Hallucinogen Disguise, Torture Instrument, Pain Amplifier, Temporal Fugue. No Scenario in the app makes Infiltrators deploy normally, so that Flanking case has nothing to do.
- **Tests:** `Sim12Test`; full run: 1661 engine tests (quick and slow) and the app tests, 0 failed.
- **Choices made while Christian was away:** a player who ends one half of a Fireteam, or runs out of ACTIONS with it, passes to the other half; a failed roll, RELOAD or injury ends both. The AI Activates a Fireteam together only when both have an enemy within 18" and neither carries a RELOAD weapon. Eye of God: the AI always re-rolls a Risky roll, and a plain roll only with +1 DICE or none. An Elemental Obstacle always stands across the table (2" by 6"). Secret Paths is used by default. An Othismos push is no retreat, so nobody strikes at the pushed model. An Anqa Guard takes 2 x 2 cells. Explosive Charges are planted on the piece nearest the middle by default and only their owner sees the mark.
- **Left out:** the Grand Cannon gun battery (SIM-25, finding); Specialist Force and the Pride and Greed items (campaign, BUILD-1). **Phone test:** none.
