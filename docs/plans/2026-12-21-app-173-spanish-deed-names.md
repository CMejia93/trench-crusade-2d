# APP-173: the Glorious Deeds have Spanish names (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [CODE] [Sonnet], 1-1.5 h.

## The names (proposed; Christian reviews them in `docs/i18n-names-es.md`, nothing waits for it)
| English | Spanish |
|---|---|
| Bloodletting | Derramamiento de sangre |
| Hold Your Ground | Mantened la posición |
| Lord of War | Señor de la guerra |
| Resist and Bite | Resistir y morder |
| Suicidal Bravery | Valentía suicida |
| Sharpshooter | Tirador de élite |
| The Other Dragon | El otro dragón |
| Death From Above | Muerte desde el cielo |
| Elite Hunter | Cazador de élites |
| No Escape | Sin escapatoria |
| Personal Revenge | Venganza personal |
| Reaper | Segador |
| Risk It All | Arriesgarlo todo |
| The Real Killer | El verdadero asesino |
| Trench Raider | Asaltante de trincheras |

Petty Noble keeps its name from the `rule` table. If a name is already used for a rule or card in `names.es.json`, change the deed's and say so.

## Steps
1. `NameKind.DEED` and a `deed` table in `names.es.json` keyed by `ScenarioBrief.slug`; the English list in `Names.kt` comes from every scenario's `deedVp` and `unscoredDeeds`.
2. The key inside the game stays English (`deeds`, `deedVp`, the protocol). Only the shown text goes through `Names.shown`: the log line (`GameTurns.kt` ~718), `ScenarioBrief.lines`, the deeds prompt; `Deeds.kt` already does.
3. `es.json` texts that name a deed (`scenario.no_trench_section` says "Trench Raider") use the Spanish name.
4. Tests: `EngineEsSmokeTest` drops its deed exemption; `NamesEsTest` covers the new kind, every deed having a name.
5. `docs/i18n-names-es.md`: a "Deeds" section with the table. `python tools/quicktest.py --run`, app compile, `:app:testDebugUnitTest`.

Commit: `APP: APP-173 Spanish names for the Glorious Deeds`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
