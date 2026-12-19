# Warband templates for every faction and subfaction, and full faction names: plan

Backlog ID: BUILDER-16 (open phases: Setup filters, T3 Court, T4 other factions, T5 counters and docs; see 03). Added 2026-12-13; this plan predates fixed IDs.

Repo state: `6a7dee0` (2026-12-12 16:21). Written by the planning lane; no code was changed. Reviewed the same day (second pass): corrections are marked **[review]**. Updated after the user's answers (17:01): 700 has no Glory, elite + horde per category, the 900 category is always flexible, every faction gets its full name.

## Question
(1) Many more test warbands, per faction and per subfaction, usable as templates a player starts their own warband from: categories 700 / 800 / 900, where 900 is flexible: it starts from a neutral 900 ducats and 8 Glory, and each list may swap up to 5 Glory for 30 ducats each, in either direction (750 + 13 Glory up to 1,050 + 3 Glory); one elite and one horde list per category; legal; built to use their faction's rules (a Wrath warband favours FIRE kit; a Court warband that makes Sin Markers carries spells ready to spend them). (2) Show every faction under its full name.

## What exists today
- 6 samples, all 700 ducats, hard-coded in `app/.../Setup.kt` (`SAMPLE_WARBANDS`): Sultanate x2, Court x2, New Antioch x2. No sample uses a variant. `SamplesTest` keeps a copy of the lists "in sync" by hand and checks cost 690-700. `BuilderOptionsTest` ("the sample warbands can be built from the offered kit") round-trips lists through `Rosters.options`.
- The printed sample lists of the books are only in tests (Prussia x2, Procession x2, Naval Raiders x2 at 700; the Trench Pilgrims, Black Grail and Heretic Legions books have none), not in the app.
- `Roster(name, models, budget, variant, glory)`: `glory` is the Glory allowance and is checked in `Rosters.validate` (`gloryAllowed = r.glory + variant.gloryBonus`). A saved warband stores model ids and a variant id, **no faction name**; the faction is read from the first model (`factionOf`).
- `Rosters.BUDGETS = 700, 800, 1000` (no 900). **[review]** The Rulebook disagrees with itself on Field Strength: the table (p.52) gives 800 → 11, p.76 recommends "800, Field Strength 12, 6 Glory" for one-off games. Templates follow the table. The Rulebook's Threshold Table (p.52) has 700 (Field Strength 10), 800 (11), 900 (12), 1000 (13). For one-off games p.76 recommends 700 / FS 10 for beginners and "800, FS 12, 6 Glory" as a very good size. Field Strength is not in the code at all.
- Setup's picker (`WarbandPicker`) lists a faction's warbands and greys out those not legal at the chosen ducats (`legality(...)` = `validate` with `budget = ducats`); the Builder edits only the user's own saved warbands.
- 8 base lists (Sultanate, New Antioch, Court, Trench Pilgrims, Procession, Heretic Legions, Naval Raiders, Black Grail) and 24 variants: Sultanate 3, New Antioch 5 (incl. Prussia), Court 7, Trench Pilgrims 2, Procession 2, Heretic Legions 2, Naval Raiders 2, Black Grail 1. That is **32 subfactions** counting each base list.
- 30 ducats per Glory is the Rulebook's own rate: a Glory Sell result gives "150 ducats or 5 Glory" (p.62). The flex rule fits it.

## Decisions (answered by the user, 2026-12-12)
1. **Categories and Glory.** 700 = 700 ducats, **0 Glory**. 900 = flexible around 900 ducats + 8 Glory (below). 800 = 800 ducats, **6 Glory** (the Rulebook's one-off size, p.76; decided 17:09). Lists whose subfaction prices core entries in Glory (Cavalcade Communicants, Trench Pilgrims Machine Gun / Sniper / SMG) skip that kit at 700, or use the variant's own `gloryBonus` where it has one.
2. **Elite and horde.** Every template spends at least 98% of its ducats and all but at most 1 Glory. Each subfaction has two lists per category: *elite* (few, expensive models) and *horde* (as many models as the Field Strength allows: 10 at 700, 11 at 800, 12 at 900, from the Threshold Table p.52; templates use it as the size target, the engine does not enforce it).
3. **The 900 category is always flexible.** Both its lists (elite and horde) choose their own split: a swap `s` from -5 to +5, real values `(900 + 30 s) ducats, (8 - s) Glory`, so 3 to 13 Glory. No separate fixed 900-8 list. The card shows "900 flex: 1,020 ducats / 4 Glory".
4. **Full names for every faction** (section G).

So each subfaction gets **6 templates** (700, 800, 900 flex; elite and horde each): 32 subfactions x 6 = **192 templates**.

## Design

### A. Data and engine
- New `engine/src/main/resources/data/v1.1/templates.json`, read by new `roster/Templates.kt` (same loading style as `GameData`). Entry: `id`, `name`, `faction`, `variant` (id or null), `category` (`700`, `800`, `900`), `swap` (always 0 at 700 and 800; -5..5 at 900), `style` (`elite` | `horde`), `models` (the same keys as `Roster.models`), `note` (one line on how it plays and which rule it is built around), `source` (a printed sample list, with page, or `built`).
- `Templates.roster(t)` returns a `Roster(name, models, budget = 900 + 30 swap (or 700/800), variant, glory = 8 - swap at 900, else the category's Glory)`. `Templates.byFaction(f)`, `bySubfaction`, `byCategory`.
- `Rosters.BUDGETS` gets 900: `700, 800, 900, 1000`. The picker, simulator and options read it; check each use (the Builder's budget control, `Options`, `MainActivity`).
- `SAMPLE_WARBANDS` and `SamplesTest`'s copy are replaced by `Templates`; the six existing samples become templates (700, `source: built`), so nothing disappears.
- The printed sample lists (Prussia x2, Procession x2, Naval Raiders x2, all 700) are imported as templates with `source: <book> p.N`; their tests already pin cost and legality.

### B. What a good template is (checklist, enforced by tests where it can be)
1. `Rosters.validate` returns no ERROR. **[review]** "No WARNING" is impossible for some subfactions: `Rosters.validate` warns for every entry of a variant's `notSimulated` list (Roster.kt:904) and for `UNMODELED` kit, so the Cavalcade, Saint Methodius, Black Grail and others always warn. Rule instead: only "not simulated" warnings are allowed, each one listed in the template's `note`; any other warning fails the test.
2. Ducats spent are within 2% below the category value (never above), Glory spent within 1 of the allowance, both counted with `Rosters.cost` / `gloryCost` (variant deltas included). **[review]** The category is the Threshold Value; a variant's own `budgetAdjust` / `gloryBonus` applies on top, as `validate` already does. Papal States is `-200` ducats and `+11` Glory, so its "700-4" template really spends 500 ducats and 15 Glory; the card must show the real values.
3. Size: elite about 60-70% of the Field Strength, horde at the Field Strength (10 / 11 / 12), rounded to what the entries allow.
4. The subfaction's leader entry and every entry it requires are present; the Limits and 0-1 / 0-2 entries are respected only through `validate`.
5. **Synergy** (below): each resource the warband produces has a consumer in the same list, and the kit favours the subfaction's keywords.
6. The Builder can build it item by item from `Rosters.options` (the existing round-trip test, extended).
7. No kit the simulator flags `sim: false` unless the subfaction has nothing else (Black Grail's INFECTION MARKERS); then `note` says so.

### C. The synergy sheet (the part that makes them good)
One row per subfaction in a new `docs/template-synergy-v1.1.md`: *what the subfaction produces* (markers, keywords, Dash / Infiltrate / Fear rules), *what spends it*, *kit and keywords to favour*, *kit to avoid*, *minimum counts* (for example one Sorcerer with at least two ready spells). Filled from `faction-rules.json`, the variant definitions and the audit docs; each row cites the book page. Example, built from `Variants.kt` and the Court audit:

| Subfaction | Produces | Must have to spend it | Favour | Avoid |
|---|---|---|---|---|
| Court, The Iron Curule of Wrath | SIN MARKERS through Exterminans Omnium, which **replaces** Mortal Suffering: 1 Sin Marker when a friendly **DEMONIC** model's FIRE attack causes an Injury Roll on an enemy **[review: the first draft missed both conditions]**; Pit Locust Insectile Stingers become FIRE; Wrathful Yoke Fiends (no Restraining Muzzle); Seething Heat on the Desecrated Saint (+1 DICE to Melee and Dash within 8") | a Sorcerer (Burning Inferno is innate, plus up to 3 Goetic Powers) and the other spell users, so the markers are spent | FIRE kit on DEMONIC models only (Heavy Flamethrowers up to 3 on Hell Knights, Hellblades, FIRE Grenades), 3-5 Pit Locusts (limit 5, FIRE stingers), unmuzzled Yoke Fiends near the Saint | Fiendbound Gatling Gun and Serpent Assault Gun (forbidden); FIRE kit on Wretched (not DEMONIC, makes no Sin); Restraining Muzzles (they switch Wrathful off); a Sorcerer with no spells |

The other 31 rows are filled in as step 1 of each faction batch (below); the Court's seven rows come first.

### D. How to produce 192 lists without hand-tuning each
6 templates per subfaction (700, 800 and 900 flex, each elite + horde) times 32 subfactions.
- A small generator in test scope (`TemplateWorkbench`, run on demand, never part of the suite) takes a **recipe** per subfaction (required entries, ordered preferences for kit by tag or id, counts per style) and fills the budget greedily through `Rosters.options`, `marginalCost` and `validate`, stopping at the target size or value. It prints candidates; a person (or a Claude thread) reviews each one against the synergy row, adjusts the recipe and saves the keepers into `templates.json`.
- The recipes are kept in `tools/template-recipes.json` so a rule change can regenerate and re-review.
- At 900 the workbench tries every swap from -5 to +5 for the recipe and keeps the split that fits the recipe best (most of its preferred kit bought, least left unspent); an elite list will usually lean on Glory kit, a horde list on ducats. The chosen `swap` is saved with the template.

### E. Verification
- `TemplatesTest` (quick): every template loads; `validate` has no ERROR and only the "not simulated" warnings its `note` lists; cost and Glory within the bands; names unique; every subfaction has 700, 800 and 900 in both styles; every 900 list has `swap` in -5..5 and is legal at `(900 + 30 s, 8 - s)`; 700 lists spend no Glory, 800 lists spend 5 or 6; `source` pages exist for imported lists.
- Extend `BuilderOptionsTest`'s round-trip to every template.
- `TemplateSynergyTest` (tagged `slow`): for each template, play a fixed number of seeded games (for example 20) against a reference opponent of the same category and assert the **resource rule of its synergy row**, e.g. for the Court: the average Sin Markers generated per game are spent (at least 70% spent by game end, at least one spell cast in at least 80% of games) and the FIRE kit attacks at least once. **[review]** Confirmed: `GameResult` has only winner, turns, VP, ducats taken, survivors, kills and value taken. Sin Markers live on `ModelState.sin` and spells in `ModelState.spellsCast`, but nothing totals them per game; T3 adds `sinGained`, `sinSpent` and `spellsCast` counters to `GameResult`.
- A one-line report per template (cost, Glory, size, win rate against the reference) in `docs/template-report-v1.1.md`, regenerated by the workbench, so imbalance is visible without being a pass/fail test.

### F. The app
- **Setup picker:** badge "template", a category filter (700 / 800 / 900 flex) and a style chip; keep greying out what is not legal at the chosen ducats. Pass Glory too (today only ducats): a 900 template should say what it needs ("needs 1,020 ducats, 4 Glory") and be legal at the 900 game size whatever its split.
- **Builder:** a "Templates" section with filters (faction, subfaction, category, style) and **"Start from this template"**, which copies it as a normal saved warband named "<name> (mine)" and opens it in the editor. Templates themselves stay read-only.
- The `note` is shown on the card, so a new player sees why the list is built that way.
- The ducats selector gets 900. Field Strength is shown as an information line in the Builder ("10 models at 700, 12 at 900"); it is not enforced.

### G. Full faction names (every faction)
Today each faction is one short string used as the key everywhere: model `faction` fields, `faction-rules.json` keys, `costBy` / `gloryBy` / `limitBy` maps, `Variant(..., "Court")`, and Kotlin literals. Counted at `6a7dee0` (engine, app, tools, web, generated pages excluded): Sultanate 57 hits in 13 files, New Antioch 64 / 16, Court 53 / 20, Trench Pilgrims 53 / 15, Procession 41 / 11, Heretic Legions 43 / 13, Heretic Naval Raiders 36 / 10, Black Grail 26 / 11: **about 370 literals**, plus the tests.

**Recommended: keep the short strings as internal keys and add a display name.** `faction-rules.json` already has a `title` per faction ("Court (all warbands)", "Cult of the Black Grail (all warbands)"); add a `name` field with the full name, read through `WarbandRules.displayName(faction)`, and use it everywhere the app shows a faction: the Builder's faction chips and headers, `WarbandCard`, Setup's `FactionFilter`, the info panels, the sidebar, logs and validation messages (`Rosters.validate` texts such as "A Court warband must include ..."). The keys do not change, so no data migration, no saved-warband risk, no generated-page rebuild, and the tests stay as they are; a new `FactionNameTest` checks that every faction has a `name` and that no player-facing string in the app prints a raw key.

Full names (from the V1.1 book titles; check the exact form on each cover when implementing):
| Key | Full name |
|---|---|
| New Antioch | The Principality of New Antioch |
| Sultanate | The Sultanate of the Iron Wall |
| Court | The Court of the Seven-Headed Serpent |
| Trench Pilgrims | Trench Pilgrims |
| Procession | Procession of the Sacred Affliction |
| Heretic Legions | Heretic Legions |
| Heretic Naval Raiders | Heretic Naval Raiders |
| Black Grail | The Cult of the Black Grail |

Variants already carry their full names ("The Iron Curule of Wrath", "Free State of Prussia" as the `prussia` variant), so they need nothing.

*Alternative, not recommended:* rename the key itself. That touches the ~370 literals, every data file, the test files, and needs `web/calculator.html` and its app copy regenerated with `tools/build_calculator.py` (they embed `models.json`), plus `node tools/test_engine_js.cjs`. Saved warbands would survive (they store model and variant ids, not faction names), but the risk of a missed literal silently breaking a faction rule (`if (faction == "Court")`) is high for no visible gain.

- Long names on a narrow phone: the faction chips scroll sideways; the warband card's "faction, subfaction" line must wrap or use a `short` form (the key) where space is tight. Check on the phone.
- Do this **first** (T0), so the templates' cards show the final names. About half a conversation-day with the recommended approach.

## Phases (rough, in conversation-days)
| Phase | What | Size | Tests that change |
|---|---|---|---|
| T0 | Full faction names as display names (section G) | 0.5 | new `FactionNameTest`; app compile |
| T1 | `Templates.kt`, `templates.json`, BUDGETS 900, the six existing samples moved over, `TemplatesTest`, extended round-trip test | 1.5 | `SamplesTest` replaced, `BuilderOptionsTest` |
| T2 | App: Setup filters and badges, Glory in legality, Builder "Templates" section and "Start from this template" | 2-3 | app compile; no new engine tests |
| T3 | Synergy sheet for the Court's 7 + base list, the workbench, simulator counters, the Court templates (6 each, 48) and `TemplateSynergyTest` for the Court | 3 | new |
| T4 | The other factions, one or two per conversation, each with its synergy rows: Sultanate (4 subfactions), New Antioch (6 incl. Prussia and the printed Prussia lists), Trench Pilgrims (3), Procession (3), Heretic Legions (3), Naval Raiders (3), Black Grail (2) | 6-8 | `TemplatesTest` counts, synergy tests per faction |
| T5 | Full suites, the slow classes, the template report, docs, a `fixed-bugs.md` entry | 1 | none |

Total about 12-15 conversation-days. T0 and T1 can run before the UI work; T4 batches are independent and can run in parallel threads, but each commits its own rows of `templates.json` and the synergy sheet, so expect rebases (keep entries sorted by id).

## Risks and notes
- **Black Grail** cannot be verified for resource use: INFECTION MARKERS are not simulated. Its templates are legal and follow the book, and their notes say so.
- Many abilities are flagged "not simulated" in the audits; a template that leans on one would look good on paper and play poorly. The checklist item 7 and the synergy sheet should prefer simulated rules.
- Glory-priced core kit cannot appear in a 700 list (0 Glory); decision 1 covers it.
- 192 templates need a review pass; the workbench makes generation cheap but a person still judges each one. The report with win rates is a sanity check, not a balance tool.

## Proposed backlog items (for the working lane to move into `03`)
- APP/RULES: full faction names as display names, `faction-rules.json` `name` + `WarbandRules.displayName` (plan section G), then everything below.
- BUILDER/APP: warband templates (`Templates`, `templates.json`, 700 (0 Glory) / 800 (6 Glory) / 900 flex (3-13 Glory), elite and horde per subfaction, 192 lists), Setup filters, Builder "Start from this template", BUDGETS 900, Glory in the picker's legality. Plan: `docs/plans/archive/2026-12-12-warband-templates-and-faction-names.md`.
- SIM: counters for Sin Markers generated/spent and spells cast (needed by `TemplateSynergyTest`).
- DOCS: `docs/template-synergy-v1.1.md` (one row per subfaction), `docs/template-report-v1.1.md`.

## Outcome (2026-12-13)
Done. 195 templates in `templates.json`: the six samples and six printed lists from T1, plus 183 generated, so all 32 subfactions have an elite and a horde list at 700, 800 and 900. How they were made: `TemplateWorkbench` (test sources, runs only with `TC_WORKBENCH`) searches each subfaction's lists by simulated annealing from `tools/template-recipes.json` (favoured and avoided kit, required spell users for Court), scoring legality, the ducat (98-100%) and Glory bands, size and the subfaction's preferences; `tools/merge-templates.cjs` merges the result. Checks: `TemplatesTest` (legal, in band, every slot filled, only "not simulated" warnings, which the note must name), `BuilderOptionsTest` (the round trip for the printed and hand-made lists in the quick suite; every template in a slow test), `TemplateSynergyTest` (slow: every generated Court template gains Sin, casts a spell in at least half its games and spends at least 3% of its Sin; Greed is exempt from the spend check because Greedy Hearts moves markers instead of spending them). SIM counters `sinGained`, `sinLost`, `spellsCast` in `GameResult`. Docs: `docs/template-synergy-v1.1.md`. The template report (`docs/template-report-v1.1.md`) is not written yet: the 2026-12-14 run skipped its test (env var not reaching the test JVM), so it is BUILDER-20 (finding). App: size, style and subfaction filter chips in Setup's warband picker and the Builder's "Start from a template" (by faction). `QuickMatchTest` updated: 800 and 900 now roll. The report runs found two AI crashes with big Injury pools (an overflow in `Frac.plus`, and pools over 14 dice in `HeuristicAi.injuryValue`); both fixed, see fixed-bugs.md.

Decisions taken in the thread: generated, not hand-tuned (the workbench); the six hand-made samples kept as they are and exempt from the synergy test; "No LEADER" tolerated for Envy and House of Wisdom; the Court "kit changed" warning tolerated (BUILDER-17, finding); synergy thresholds 50% cast and 3% spent; the full round trip slow-tagged (6.5 min). Follow-ups (findings): BUILDER-20 (the report), BUILDER-17 (stale Court warning), BUILDER-18 (House of Wisdom LEADER), BUILDER-19 (review pass: stripped melee weapons, weak Wrath 700 horde, Greed Sin). Phone test: 07 "BUILDER-16".

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
