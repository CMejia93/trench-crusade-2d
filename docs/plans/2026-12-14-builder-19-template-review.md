# BUILDER-19: review pass over the generated templates

Written against commit 5ea5428 (Team account, read in a clone of the PC bundle and the V1.1 Rulebook text). No code changed.

**Finding.** BUILDER-19 [THREAD] (06): a review pass over the 183 generated templates. Seen: about 85 model entries strip their only melee weapon to save ducats; `court-wrath-700-horde-fire-swarm` casts in 11 of 20 games; the Greed 800 lists spend almost no Sin. The template report (BUILDER-20, 10 games each against the New Antioch horde of the same size) adds 21 templates at 0 or 1 wins in 10, and low faction averages (Procession 2.6, Naval Raiders and Trench Pilgrims 3.7, the rest 4.6 to 5.3).

## Corrections and gaps found while reading
- **No melee weapon means no Melee Attack at all**, not a penalty: "In order to make a Melee Attack, a model must have a Melee Weapon" (Rulebook p.21). A Shock Trooper or Hell Knight stripped of its melee weapon cannot Fight (a PISTOL can still strike instead, p.27; the Homunculus has Pummelling Blows). So these lists are worse than the finding says.
- **The report always plays the template as side A** (`Simulator.playOne(data, cache, a, b, 11L, i)` in `TemplateWorkbench.report`), and the New Antioch mirrors win 5 to 7 of 10, so a side or first-placement bias cannot be ruled out. Draws are counted as losses (`winner == 0`).
- **10 games is noise for most rows.** One binomial standard deviation at 50% is 1.6 wins; 0/10 against an even match happens about once in 1,000, so the 0-1/10 rows are real signals, the 3-7 rows are not.

## Phases
**R0. Count what is there** (script, no code change): every template entry with no MELEE weapon whose bare entry carries one, by subfaction; every template's notes on "Not simulated"; the 21 weak ones. Output a table at the top of a new `docs/template-review-v1.1.md`.

**R1. A fair report.** In `TemplateWorkbench.report`: swap sides on odd game indexes (the template is B), count wins, draws and losses separately, and take `-PtemplateReport=N` as before. Column "W-D-L vs reference". Run the 21 weak templates and the six New Antioch mirrors at 40 games (about 1,100 games, about 15 minutes on the PC at the BUILDER-20 rate of about 1 minute per 65 games). If the mirrors move to about 50%, the side bias was real: record it in the review doc as a finding for the simulator (06), not fixed here.

**R2. The workbench keeps a melee weapon.** In `TemplateWorkbench.score`: +300 per model copy that has no Melee Weapon (and no PISTOL or innate melee attack) when its bare entry has one. Entries that start without a melee weapon are not touched. Optional recipe switch `"allowUnarmed": true` for a subfaction that really wants it (none expected).

**R3. Regenerate** the affected subfactions with the workbench (Éire, Prussia, the Court subfactions with Hell Knights, and any others R0 lists), together with BUILDER-18's D1 (Troop Flag in Wisdom and Envy) if approved. Keep the template ids so saved games and tests do not break; `TemplatesTest`, `TemplateSynergyTest`; diff `templates.json` and list what changed per template in the review doc.

**R4. Spells and Sin.** Wrath fire-swarm (11/20 casts): 20 seeded games with the Sin gained and spent per Turn and each spell user's position; cause is one of (a) too few spell users for the Sin made, (b) the AI holding Sin, (c) the users dying before casting. Fix (a) in the recipe (`require buytag:SPELL 3` for Wrath hordes); (b) and (c) become 06 findings for the AI. Greed: check what `Greedy Hearts` does with markers in the engine; if it moves them by design, the synergy test should count moved markers for Greed instead of an exemption (one line in `TemplateSynergyTest`), else note it.

**R5. The weak list.** Rerun the 21 weak templates (after R2 and R3) at 40 games, sides alternating. For each still at 25% or less, one row in the review doc: wins before and after, the cause class (list composition / AI play / rules not simulated in the list / faction-wide), and the action. Faction-wide lows (Procession, Naval Raiders, Trench Pilgrims) are most likely AI or simulation causes (rules flagged not simulated, AI not using a faction mechanic); each such cause becomes a 06 finding with the game seeds that show it, not a template tweak.

**R6. Christian's review** (decided 2026-12-14): Christian reviews the 21 weak templates (the 0-1/10 rows of the BUILDER-20 report), after the R5 rerun, using the review doc (list, note, wins before and after, cause). Not all 183.

## Order, files, size
- Waits for BUILDER-17 and BUILDER-18 (they change the warnings the workbench scores). Runs on the PC (long Gradle runs, `-PtestHeap=4g`).
- Files: `engine/src/test/.../TemplateWorkbench.kt`, `tools/template-recipes.json`, `engine/src/main/resources/data/v1.1/templates.json`, `TemplateSynergyTest.kt`, `docs/template-report-v1.1.md`, new `docs/template-review-v1.1.md`.
- Size: R0-R2 half a day, R3-R5 one to two days with the runs, R6 Christian. `[THREAD]`.

## Proposed backlog item
- **BUILDER-19** [THREAD] (after BUILDER-17 and -18; R6: Christian reviews the 21 weak templates): template review: counts (R0), a side-alternating report with draws (R1), a workbench penalty for stripping a model's only melee weapon (R2), regenerate the affected subfactions (R3), Wrath and Greed Sin checks (R4), weak list rerun with causes as 06 findings (R5), Christian reviews the 21 weak templates (R6). Plan: this file.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Execution log (BUILDER-19)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T23:58:58-05:00 | 2026-12-15T03:46:13-05:00 | 3h 47m | 6528df0 | R0 to R5 done; left: R6 (Christian) |

Started 2026-12-14T23:58:58-05:00 · Resolved 2026-12-15T03:46:13-05:00 · Elapsed 3h 47m · Active 3h 47m

## Outcome (2026-12-15): BUILDER-19
- **Intent:** generated templates that can fight: no model without a weapon it needs, and a cause for each list that still loses.
- **Applied solution (6528df0):** `docs/template-review-v1.1.md` has the counts, the 21 weak lists before and after, the Sin results and what changed in every list. The workbench charges 300 points for a model stripped of its only melee weapon or left with no weapon at all; the report alternates sides and shows W-D-L; 113 lists regenerated, ids kept.
- **Result:** the 21 weak lists won 167 of 840 games before and 237 after. The New Antioch hordes' own mirrors are 61 of 120, so there is no side bias.
- **Engine fix on the way:** Sin spent from an Altar of Torment was not counted in the simulator's totals.
- **Tests:** two in `TemplatesTest` (stripped, weaponless); `TemplateSynergyTest` no longer exempts all of Greed. Full run with APP-28, APP-30 and APP-13: 1601 tests, 0 failed, and TemplateSynergyTest passed.
- **Choices made while Christian was away:** (1) beyond the plan's R2 text, models with no weapon at all are penalised too: 58 lists had them, and R5 showed they did nothing; (2) only lists with such a model, plus the Wisdom, Envy, Wrath and Lust ones the plan or the Sin results called for, were replaced; (3) the hand-made `court-700-horde-rabble` and the printed samples keep their kit; (4) Wrath hordes must buy three spells and Lust hordes a Praetor; (5) one Greed list stays exempt in the synergy test because the AI never casts Raining Blood.
- **Found:** BUILDER-21, BUILDER-22, SIM-24 (06).
- **Left out:** R6, Christian's review of the 21 weak lists. **Phone test:** none.
