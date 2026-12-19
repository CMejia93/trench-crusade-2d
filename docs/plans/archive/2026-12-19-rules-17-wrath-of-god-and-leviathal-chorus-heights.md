# RULES-17: heights for Wrath of God and Leviathal Chorus (plan)

Written against 4285b77 (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. Two rows in Christian's height table, two script entries, the generator, the calculator pages and a test. About 15-20 min. Compare RULES-14 (the heights script) and its Outcome.

## The finding
Wrath of God (Procession, `rules.json` `wrath-of-god`, `SET-MM:32`) and Leviathal Chorus (Naval Raiders, `leviathal-chorus`, `SET-MM:40`) make the base bigger. `docs/model-heights-v1.1.md` has no row for them, so the models keep their unit's height: Leper-Pilgrim 34, Martyr Penitent 34, Lazarist Castigator 38, Drowned Chorister 38. Height is not only a looks question: `GameState.heightMm` feeds Line of Sight and cover (`Sight.viewCached`, `Sight.coverCached`) and the eye height (`Geometry.eyeHeight`).

## Christian's heights (2026-12-19)
- "Any model that can have Wrath of God should be about ~35–38 mm tall."
- "Leviathal Chorus ~55–65 mm."

## How the engine applies them (b3a26bb)
`GameData.kt` ~62: a model's height is `max(its own height, the largest SET-HEIGHT-MM: of its upgrades)`, plus any `ADD-HEIGHT-MM:`. A SET never makes a model shorter. So one `SET-HEIGHT-MM:37` on Wrath of God puts every model that can take it inside Christian's range: a Leper-Pilgrim and a Martyr Penitent (34) become 37, and a Lazarist Castigator stays 38. That holds with Martyr Penitent's own `SET-HEIGHT-MM:34` too, because the largest SET wins.

## Steps
1. **Failing test first** in `ModelHeightTest`: a Leper-Pilgrim with Wrath of God is 37 mm, a Leper-Pilgrim with Martyr Penitent and Wrath of God is 37, a Lazarist Castigator with Wrath of God is 38, and a Drowned Chorister with Leviathal Chorus is 60. Use `GameData.model` composite keys, as the RULES-14 cases do. Cite Christian 2026-12-19.
2. **`docs/model-heights-v1.1.md`, "Size-Changing Upgrades & Equipment Overrides":** add two rows (Christian's numbers; the recommended value is the middle of his range, rounded):
   - `| Wrath of God | Procession: Lazarist Castigator, Leper-Pilgrim, Martyr Penitent | Procession-of-the-Sacred-Affliction-Compendium.md | 32 | 35 | 38 | 37 | Christian 2026-12-19: ~35-38 mm |`
   - `| Leviathal Chorus | Drowned Choir: Drowned Chorister | Heretic-Naval-Raiders-Compendium.md | 40 | 55 | 65 | 60 | Christian 2026-12-19: ~55-65 mm |`
3. **`tools/model_heights.py` `SIZE_ROWS`:** `"Wrath of God": ["wrath-of-god"]` and `"Leviathal Chorus": ["leviathal-chorus"]`. Run `python tools/model_heights.py` (it writes `SET-HEIGHT-MM:37` and `SET-HEIGHT-MM:60`), then `--check` (exit 0), then `python tools/build_calculator.py`. `git diff --stat` should show only `rules.json`, the two calculator pages, the doc, the script and the test.
4. `python tools/quicktest.py --run` (a `rules.json` change picks the classes that walk it: BUILD-25's floor, about 4.5 min). Of the slow classes, none: no rule logic changes, only two models' heights.

Commit: `RULES: RULES-17 heights for Wrath of God (37 mm) and Leviathal Chorus (60 mm)`.

## Phone test
None.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T16:46:00-05:00 | 2026-12-19T16:51:00-05:00 | 5m | 0f20bdb | done; stale check: no drift |

Started 2026-12-19T16:46 · Resolved 2026-12-19T16:51 · Elapsed 5m · Active 5m

## Outcome (2026-12-19)
**Intent.** Models that can take Wrath of God or Leviathal Chorus get Christian's heights (Wrath of God 37 mm, Leviathal Chorus 60 mm), because height feeds Line of Sight, cover and eye height.

**Applied solution.** Two rows in `docs/model-heights-v1.1.md`, two `SIZE_ROWS` entries in `tools/model_heights.py`; the script wrote `SET-HEIGHT-MM:37` on `wrath-of-god` and `SET-HEIGHT-MM:60` on `leviathal-chorus` in `rules.json` (`--check` exit 0, 114 of 114 models); both calculator pages regenerated. `ModelHeightTest` has the new case: Leper-Pilgrim with Wrath of God 37 (also with Martyr Penitent), Lazarist Castigator 38 (stays), Drowned Chorister with Leviathal Chorus 60. Failed first (34 against 37), then passed. Full quick suite 1,825 passed. Commit 0f20bdb.

**Left out.** Nothing. **Phone test.** None.
