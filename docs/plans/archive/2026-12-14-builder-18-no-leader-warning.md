# BUILDER-18: "No LEADER" in the House of Wisdom and Envy

Written against commit 5ea5428 (Team account, read in a clone of the PC bundle and the V1.1 text in `rules/`). No code changed.

**Finding.** BUILDER-18 [TEAM] (06): no entry of the House of Wisdom is a LEADER, so every Wisdom warband warns "No LEADER". Check the book: either the variant has none, or an entry is missing its keyword. `TemplatesTest` tolerates it for Wisdom and Envy.

## Answer from the books (the [TEAM] part of the finding)
- **The House of Wisdom really has no LEADER entry.** Private Venture (Sultanate p.22) bars the Yüzbaşı, the Sultanate's only LEADER entry (p.11: SULTANATE, ELITE, LEADER ...), and the Janissaries and Assassins. Noble Guardians (p.22) gives the Fāris the Janissary entry with ELITE, not LEADER. The Jabirean Alchemist is SULTANATE, ELITE. The Takwin Homunculus (p.24) is SULTANATE, ARTIFICIAL, LIMITED POTENTIAL. Our data matches the book; no keyword is missing.
- **Envy is the same** (Court p.28: no Praetor or Sorcerer), as the template plan already noted.
- **A warband without a LEADER is legal.** The Rulebook gives LEADER one effect (p.26): +1 DICE to Morale Checks while a model with it is on the battlefield and not Down or Out of Action. Nothing requires one. The warning is information, and its text says so.
- **But both warbands can get a LEADER: the Troop Flag** (Rulebook p.41: Equipment, LEADER, HELD), sold for 1 Glory, Limit 1, in the Sultanate Armoury (Sultanate p.7) and in the Court's (data tag `ARMOURY:COURT`). The Pride recipe already favours it.

## Found while reading: the Builder ignores a LEADER from equipment
`Rosters.validate` counts only model keywords (`entries.count { "LEADER" in it.keywords }`, Roster.kt:744), while the simulator's `GameState.isLeader` (GameState.kt:598) also counts gear tagged LEADER: the Troop Flag, the Banner of Desert Wind (Defenders of the Iron Wall), the Regimental Kaşık and the Standard of Mammon. So a warband whose only LEADER is a Troop Flag warns "No LEADER" in the Builder while the game gives it the +1 DICE. This affects every faction, not only Wisdom and Envy.

## Steps
1. **One LEADER test for both.** A helper in `data/` (for example `GameData.isLeader(def)`: the LEADER keyword, or a gear or weapon tagged LEADER) used by `validate` and by `GameState.isLeader`, so they cannot drift again.
2. **The warning's text.** Keep it a WARNING. When the warband has no LEADER entry it may take (no model of the faction with LEADER that the variant allows; the computation `TemplatesTest` does today, moved into `Rosters`, for example `Rosters.leaderEntryAvailable(data, variant)`), add the way to get one: "No LEADER: the warband gets no +1 DICE on Morale Checks (a Troop Flag, 1 Glory, gives one)", the hint only when the Troop Flag is in the faction's armoury.
3. **Templates.** `TemplatesTest` and `TemplateWorkbench.score` use the same helper instead of their own checks (the workbench's `leaders.isEmpty()` and the test's `|| t.variant == "envy"`). D1, decided (Christian, 2026-12-14): yes, the Wisdom and Envy templates with Glory (800 and 900) buy a Troop Flag: a `"buy:troop-flag": 2` favour in their two recipes (as Pride has), then regenerate those 8 templates (BUILDER-19's regeneration can carry it). The 700 templates have no Glory and keep the warning.
4. **Tests** (`LeaderWarningTest`, citing Rulebook p.26 and p.41, Sultanate p.7 and p.22): a Wisdom warband warns with the Troop Flag hint; the same warband with a Troop Flag on an Azeb does not warn; a New Antioch warband whose only LEADER would be a Troop Flag does not warn; `GameState.isLeader` and the Builder agree on every template.
5. `TemplatesTest`, `WarbandRulesTest`, `BuilderOptionsTest`, then the quick suite and slow classes.

**Size:** about 1 h, `[CODE]` (retag from `[TEAM]`: the book question is answered here). Can share a session with BUILDER-17.

## Proposed backlog item
- **BUILDER-18** [CODE] (D1 decided: Troop Flag in the Wisdom and Envy recipes): one LEADER test for the Builder and the simulator (a Troop Flag counts), the warning names the Troop Flag when no LEADER entry exists, the template checks use the same helper; `LeaderWarningTest`. Plan: this file.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (BUILDER-18)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T23:09:07-05:00 | 2026-12-14T23:34:10-05:00 | 25m | 9d1c6c6 | done (Opus, tagged Sonnet) |

Started 2026-12-14T23:09:07-05:00 · Resolved 2026-12-14T23:34:10-05:00 · Elapsed 25m · Active 25m

## Outcome (2026-12-14): BUILDER-18
- **Intent:** the No LEADER warning only speaks when the warband has no LEADER, counts a Troop Flag as one, and says what would fix it.
- **Applied solution (9d1c6c6):** `GameData.isLeader` (keyword or LEADER gear) is the one test, shared by the game and the Builder; `Rosters.leaderEntryAvailable` tells whether the variant has a LEADER entry, and when it has none the warning names the Troop Flag (1 Glory). The Envy and Wisdom recipes favour the flag.
- **Tests:** `LeaderWarningTest` (5), `TemplatesTest`. Quick suite with app tests 1428, slow classes 1585, 0 failed.
- **Choice made while Christian was away (D1):** the recipes favour the Troop Flag now, but the Wisdom and Envy templates are regenerated in BUILDER-19, as this plan allows: a trial run gave the flag to models stripped of their weapon (a Brazen Bull, an Azeb), which BUILDER-19's melee-weapon penalty (R2) prevents.
- **Left out:** the regeneration (BUILDER-19 R3). **Phone test:** none.
