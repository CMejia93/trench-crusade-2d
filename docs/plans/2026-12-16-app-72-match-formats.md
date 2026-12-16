# APP-72: the lobby picks a format (700, 800/6, 900/8 flex), not a ducat size (plan)

Written against commit 480762f (2026-12-16, Team account). No code changed.

**Lane / model / size:** [THREAD] [Sonnet], 1h-1h45 (an engine object with a test, then four app screens; BUILDER-21 took 2h 17m mostly in games, APP-59 24m).

**Decided (Christian, 2026-12-16):** three formats: 700, 800 with 6 Glory, 900 with 8 Glory flex (`Templates.CATEGORIES`). The 1000 size is dropped from every match screen; a warband saved at 1000 stays in the Builder but fits no format.

## The problem (480762f)
- The lobby (`Setup.kt` `DucatChips` ~219), Quick Match (`QuickMatchUi.kt` ~32-52), the simulation screen (`MainActivity.kt` ~244) and Options' default (`Options.kt` ~149) offer `Rosters.BUDGETS` = 700, 800, 900, 1000 (`Roster.kt` ~46).
- `legality` (`Builder.kt` ~93) checks a template at its own ducats and Glory only when its category equals the size; every other warband is checked at `r.copy(budget = ducats)`. A saved 900 flex warband built at 930-1050 ducats is refused at 900, and its Glory is never compared with the format.
- `QuickMatch.eligible` asks for `budget == ducats`: only the 2 flex templates with swap 0 count at 900.

## The format rule
From `Template.ducats` / `glory` (Rulebook p.62: 30 ducats per Glory Point; p.76 for 700 and 800): a warband fits
- **700** when budget 700 and Glory 0;
- **800/6** when budget 800 and Glory 6;
- **900/8 flex** when budget = 900 + 30 × s and Glory = 8 − s for some s in −5..5.
It plays in that format at its own budget and Glory (a variant's `budgetAdjust` / `gloryBonus` still apply on top, in `validate`). It must also have no ERROR from `Rosters.validate`. Note: a flex list at 1020 or 1050 ducats passes the `budget >= 1000` checks in `validate` (Artillery Witches ~575, strains ~599); that is the printed threshold and stays.

## Steps
1. **Engine** `roster/Formats.kt`: `enum class Format(val key: Int)` { F700(700), F800(800), F900(900) } with `fits(r: Roster): Boolean`, `of(r: Roster): Format?`, `label` (via `Tr`: "700", "800 · 6 ☼", "900 · 8 ☼ flex") and `fun legal(data, r): Boolean` (fits + no ERROR). `Template` uses the same numbers (`Template.ducats` / `glory` unchanged; add a test that every template `fits` its own category).
2. **Quick Match:** `QuickMatch.eligible(data, pool, format)` and `sizes` → `formats(data, pool)`: a warband counts when `format.legal`. Keep the "one per distinct contents" rule.
3. **Lobby, simulation screen, Options:** chips for the three formats (`Format.label`), not `DUCATS`; `WarbandPicker` lists the faction's warbands that `fit` the format, legal ones tappable as now (`Rosters_ok` → `Format.legal`); the template filter's category follows the format. `legality(data, r, ducats)` becomes `legality(data, r, format)`: validate the roster as saved; add an ERROR line "Built for X, not for this format" when it does not fit. The summary line (`Setup.kt` ~343) shows the format label.
4. **Settings:** `ducats` and `quickDucats` keep their keys and hold 700/800/900; a stored 1000 falls back to 700 (as an unknown value does now). `DUCATS` in `Setup.kt` goes; `Rosters.BUDGETS` stays only if the Builder still needs it (grep first; the Builder's value is its own −/+ in 50s).
5. **Builder:** under the value line, show which format the warband fits ("Fits 900 · 8 ☼ flex") or "Fits no match format" (warning, not an error), so a player sees why a list is missing from the lobby.
6. **Text:** new keys in `i18n/en.json` and `es.json` (APP-64 is in progress: its catalog test fails on a key missing from either; use the approved glossary words).

## Tests
- `FormatsTest` (new, quick): each rule above at its edges (s = −5 and 5, 1000/8, 800/0, 700/1), every template fits its category, a saved 960/6 list fits F900.
- `QuickMatchTest`: `theTemplatesOfferEveryTemplateSize` → every format has at least 2 eligible warbands; flex templates with swap ≠ 0 are eligible at F900 (assert the count is above 2); `aListBuiltForAnotherSizeDoesNotCount` rewritten for formats (a 700 list is not eligible in F800). Its slow test stays.
- `MinimumBudgetTest`, `TemplatesTest` stay green. App compile, the quick suite and the slow classes (`QuickMatchTest` is one) before delivering.
- 07: the smoke check's lobby line names the format chips (adjust that one line, 07 "For agents").

Commit: `APP: APP-72 match formats 700, 800/6, 900/8 flex replace ducat sizes`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T14:50:30-05:00 | 2026-12-16T15:09:13-05:00 | 18m | 333fd36 | done; stale check: small drift |

Started 2026-12-16T14:50:30-05:00 · Resolved 2026-12-16T15:09:13-05:00 · Elapsed 18m · Active 18m

## Outcome (2026-12-16)
**Intent.** A match picks a format (700, 800 with 6 Glory, 900 with 8 Glory flex), so that 900 flex warbands built at 750 to 1050 ducats can be played.

**Applied solution** (333fd36). `roster/Formats.kt` (`Format`); Quick Match, the lobby, the simulation screen and Options offer the three formats; a warband is checked at its own ducats and Glory; the Builder says which format a warband fits. `FormatsTest`, `QuickMatchTest`; quick suite and slow classes green (1791 tests, 0 failed); the app compiles.

**Differences from the plan.** `Rosters.BUDGETS` stays (two tests use it). The lobby's template size chips are gone, since the list already holds only the picked format. A line says so when no warband of the faction fits the format.

**Phone test.** The smoke check's Quick match line now names the formats (07, step 2).
