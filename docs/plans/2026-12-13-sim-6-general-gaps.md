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
  INFECTION MARKERS → SIM-13: `docs/plans/2026-12-13-sim-6-general-gaps.md`.
- **SIM-12** [THREAD] (new): the not-simulated rules of New Antioch, Éire, Alba, Prussia, Abyssinia, Sultanate, Court and Mercenaries listed
  in 02 that no item names yet.

## Outcome (2026-12-13)
- **SIM-6.** Intent: a Troop Flag makes its bearer a LEADER for Morale. Applied: LEADER read from Keywords or carried Equipment (Troop Flag) for Morale and AI target value; Shaken-Risky dropped (not in the V1.1 Rulebook). Commits: b406301. Left out: nothing. Phone test: SIM-6.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).
