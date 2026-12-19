# APP-154: Spanish names for the item cards' rule headings and the terms left in English (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. N1 drafts a names list for Christian (gate), then N2 applies it with a test. About 45 min each, 1.5 h in all. Compare APP-64's names phase (LN), whose list Christian approved on 2026-12-16 (`docs/i18n-names-es.md`).

## The finding
`item-info.json` has 179 distinct rule headings on the item cards ("Greek Fire", "Batter", "Agonising Injuries", …). A check at b3a26bb finds 171 of them with no entry in `names.es.json` (matched by slug, without "(not simulated)"). So under Spanish they show in English over a Spanish text: `ItemInfo.spanish` (`ItemInfo.kt` ~28) replaces a rule's text and keeps its `name`. A few terms inside the Spanish texts stay English for the same reason: Hateful, Dread Harmony, Pain Engine, Wrack with Pain, Detonate.

## Decision (Christian, 2026-12-19)
Draft a list for his approval first (this conversation's question card), as `docs/i18n-names-es.md` was done.

## N1: the draft list (gate at its end)
1. A script (outside the repo, or under `tools/` if it is worth keeping) lists every rule heading in `item-info.json` with the item ids that use it. It strips " (not simulated)" and marks which headings are already in `names.es.json` (any kind). It also lists the English game terms that occur inside `item-info.es.json` texts and are names of rules, spells or ACTIONs (start from the five above; search for every `names.es.json` English name and every heading in the Spanish texts).
2. Draft a Spanish name for each missing heading and term. Follow the approved choices at the top of `docs/i18n-names-es.md`: proper names stay (Moloch, Beelzebub, Alamut), foreign words stay (Jezzail, Khanjar…), Latin names stay, CAPS keywords stay English, ACTION names are "Verbo (ACTION)", and no Glory cost in a name. A heading that is already an approved name (a rule, spell or weapon) reuses it, so the same rule reads the same everywhere.
3. Write `docs/i18n-card-rules-es.md`: status **proposed**, a table `English | Español | items`, and a short "Terms inside the texts" table. Give the counts.
4. **Gate:** the thread stops (Result `gate: Christian approves the card rule names`) and asks Christian to approve or correct the list. His corrections are written at the top of the file, as in `i18n-names-es.md`, and the status becomes "approved by Christian <date>".

## N2: apply the approved list
1. **Failing test first:** `CardRuleNamesTest` (engine, quick). Under Spanish, every rule heading of every `ItemInfo.text(id)` is shown in Spanish: it has an entry in the names table, or it is on a short allow-list of names that stay as they are (proper and foreign names). The " (not simulated)" mark reads " (no simulado)".
2. Add the approved names to `names.es.json` under a new kind `card` (`{card: {slug: name}}`). Use a new kind rather than `rule`, so a heading that shares a slug with a different rule does not clash. Add a `NameKind.CARD` in `Names.kt`. Then `ItemInfo.spanish` maps each rule's `name` through it: `Names.show(NameKind.CARD, slug, name)`, with the "(not simulated)" suffix kept apart and translated.
3. Replace the approved terms inside the Spanish texts (`item-info.es.json`) with a script. The English file is untouched, so the `enHash` values stay right (`CardTextEsTest`).
4. Add the new section to `docs/i18n-names-es.md`'s table of kinds ("Item card rules", the count, "approved") and point to `docs/i18n-card-rules-es.md`. In 07, APP-156 step 2, drop "(Some rule headings are still English: APP-154, finding.)".
5. `python tools/quicktest.py --run` (it picks the text tests).

Commit messages: `APP: APP-154 N1 draft Spanish names for the item card rules` (docs only) and `APP: APP-154 N2 item card rule names in Spanish`.

## Phone test
None (APP-156 in 07 already checks the Spanish cards).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T16:59:00-05:00 | 2026-12-19T17:12:00-05:00 | 13m | (N1 docs commit) | gate: Christian approves the card rule names |
| 2 | 2026-12-19T17:26:00-05:00 | 2026-12-19T17:40:00-05:00 | 14m | c236d32 | done |

Started 2026-12-19T16:59 · Resolved 2026-12-19T17:40 · Elapsed 41m · Active 27m

## Outcome (2026-12-19)
**Intent.** Item card rule headings and the English terms left in the Spanish card texts read in Spanish.

**Applied solution.** Christian approved the N1 list as written (2026-12-19, "Approved"). `names.es.json` has a new kind `card` (168 names; Othismos, NEGATE GAS and Trench Companion (1.1) stay), `NameKind.CARD`, and `Names.heading` looks a heading up in `card`, then the data's own names, then a rule or weapon of the same id (needed for Infection Markers and Bombardment Horde, approved under other ids); "(not simulated)" reads "(no simulado)". 25 terms replaced in `item-info.es.json` by script (the English file is untouched, so every `enHash` still holds). New `CardRuleNamesTest`; it failed first on every heading. Quick suite 1,828 passed. Commit c236d32.

**Left out.** Dread Harmony (in `rule-info.es.json`, a rule card, not an item card). **Phone test.** None (APP-156 in 07 covers the Spanish cards).
