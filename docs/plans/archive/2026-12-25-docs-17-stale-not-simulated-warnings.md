# DOCS-17: the Builder and the templates stop saying "not simulated" of rules that are played (plan)

Written against 336072d0 (main, 2026-12-25, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], cloud or PC, one commit, about 45 min. No book needed.
**Order:** any time.
**Collisions checked (336072d0):** RULES-34 part C and BUILDER-19 (both waiting for Christian) also edit `rules.json` or `templates.json`: not side by side. RULES-36 touches other files.

Found while planning: the stale words come from the Builder itself. `Rosters.validate` (`Roster.kt:866-877`) warns "Weapon rules not simulated" for every BLAST, CUMBERSOME and PISTOL weapon. All three are played: a BLAST weapon can target a point (`pointBlast`), CUMBERSOME keeps both hands (`Loadout.kt:34`), a PISTOL fights in melee (`GameAttacks.kt:41`). `TemplateWorkbench.kt:264-266` copied those warnings into the notes: 140 of the 195 templates have the sentence, most of it out of date.

1. **`Roster.kt`:** delete the `weaponNotes` block, and the key `roster.weapon_rules_not_simulated_carried` from `en.json` and `es.json`.
2. **`rules.json`:** drop `UNMODELED` from `proud-standard`; it is played (`GameAttacks.kt:68`, `PrideTest`). The other 15 flags stay: `faction-rules.json`, the info texts or 02 also call them campaign rules or not played.
3. **`templates.json`:** in every note, cut from " Not simulated:" to the end (it is always the last sentence). Nothing else in the file changes: do it by text, not by writing the JSON again. What is really left out is still said by the Builder's own warnings for the warband.
4. **`TemplateWorkbench.kt`:** stop adding the sentence (`ns`); `allowedWarning` stays.
5. **Tests:** `TemplatesTest` "every template warns only about rules the simulator does not apply": drop its last check (the note must name them); add that no note contains "ot simulated". `NotSimulatedLabelsTest`: a roster with a BLAST, a CUMBERSOME and a PISTOL weapon gets no "not simulated" warning, and one with a Field Hospital still does.
6. `docs/02-audit-status.md`: no change unless it repeats one of the three weapon rules.

**Tests to run:** `TemplatesTest`, `NotSimulatedLabelsTest`, `PrideTest`, the Builder tests in `engine/src/test/kotlin/tc/engine/roster/`, then what the gate picks.

Commit: `BUILDER: DOCS-17 no "not simulated" warning for BLAST, CUMBERSOME and PISTOL, and none in the template notes`

**Phone test (07, APK and web):** in the Builder load any New Antioch template. Expect: its note no longer lists "Not simulated", and no warning names BLAST, CUMBERSOME or PISTOL.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| code thread (cloud) | 2026-12-25T09:15:00-05:00 | 2026-12-25T09:33:00-05:00 | 18m | 23f86907 (PR 245) | done |

## Outcome (2026-12-25)
- **Intent:** the Builder and the template notes stop calling rules that are played "not simulated".
- **Applied solution:** as planned, in 23f86907 (PR 245, CI green): the weapon-rule warning and its text are gone, `proud-standard` lost `UNMODELED`, 140 template notes lost their "Not simulated:" sentence and `TemplateWorkbench` no longer writes it. `TemplatesTest` and `NotSimulatedLabelsTest` check it; one line of `RosterWarningsTest` that expected the CUMBERSOME warning was turned around.
- **Left out:** nothing.
- **Phone test:** DOCS-17 in 07.
