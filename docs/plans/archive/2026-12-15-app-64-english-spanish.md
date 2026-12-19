# APP-64: English / Spanish language option

Written against commit 75253f3 (2026-12-15) by the Team account.

**Size:** large, about 10 to 14 hours active over several sessions (for comparison: the largest finished plan so far, SIM-17, took 3h 47m active; most items take 20 to 60 minutes). L3 (card text) is about a third of it and can be split across sessions by file.
**Model:** `[Opus]` (multi-phase `[THREAD]` item; L2 and L3 rewrite rules text, where a dropped condition changes the game).
**Lane:** `[THREAD]`.
**Gate:** after L0, Christian approves the glossary (`docs/i18n-glossary-es.md`) before any Spanish text is written in L1 to L3.

## Decisions (Christian, 2026-12-15)
1. **Scope: everything the player reads.** App screens and buttons, engine text (game log, prompts, warband errors, the Quickstart guide, Explain) and the card text in `rule-info.json`, `item-info.json` and `model-info.json`.
2. **Game terms and names stay in English**, as in the V1.1 books: every CAPS keyword (BLAST, INJURY DICE, ACTION, …), and model, weapon, item, rule, faction, warband variant and scenario names. Only the sentences around them are translated. The glossary sets which capitalised game terms (Activation, Turn, Out of Action, Down, Success Roll, Blood Marker, Glory, Ducats, …) stay in English.
3. **Default language: follow the phone.** A phone set to Spanish (any region) starts in Spanish, any other language in English. Options > Language overrides it (Automatic / English / Español).
4. **Claude drafts the Spanish, Christian reviews it** on the phone (a 07 phone test at the end).

## What exists (at 75253f3)
- No `strings.xml` and no `stringResource`: about 430 `Text("…")` literals plus labels, dialogs and content descriptions in the 35 files of `app/src/main/kotlin/tc/app/` (`Sidebar.kt` alone has about 224, `Builder.kt` 70, `Setup.kt` 20).
- The engine builds about 1,000 more lines that the app shows: game log lines (`GameState.note`, `log: MutableList<String>`, stored as plain strings), prompt texts in `play/InteractiveSession.kt`, warband problems (`Roster.kt` `err(...)` / `Problem`), Builder block reasons, `play/StatusEffects.kt`, `rules/Explain.kt` (168 lines) and `rules/Quickstart.kt` (171 lines, the Guide).
- Card text: `item-info.json` (about 15,800 words), `rule-info.json` (10,700), `model-info.json` (6,700), loaded by `data/ItemInfo.kt` (`ItemInfo`, `RuleInfo`). Shape: `{"rulesVersion", "items": {id: {"name", "text"}}}`.
- Options live in `Settings.kt` (`SharedPreferences "options"`); the Options screen is `Options.kt` (`SwitchRow`).
- App logic that reads English text and breaks in Spanish: `Sidebar.kt:593` `p.what.startsWith("Black Serenade")`; the log view styles lines by `---`, `===` and a two-space indent (`Sidebar.kt:1002-1009`) and finds names with `NAME = Regex("([^#\n]+?)#(\d+)\(([AB])\)")` (`Sidebar.kt:971`); `Builder.kt:155` falls back to `"Not available now"`. L0 searches for more (`tools/grep.sh -n 'startsWith("[A-Z]\|contains("[A-Z]\|== "[A-Z]' -- app engine/src/main`).
- 19 engine test files check English text (`contains("…")`), so the engine must default to English.

## Design
**One catalog for app and engine, in the engine.** `:engine` is plain JVM and cannot see Android resources, and most of the text is built there, so Android `strings.xml` would mean two systems. Instead:
- `engine/src/main/kotlin/tc/engine/i18n/Tr.kt`: `enum class Lang { EN, ES }`; `object Tr { var lang = Lang.EN; fun t(key: String, vararg args: Pair<String, Any?>): String; fun <T> with(l: Lang, block: () -> T): T }`. Templates use named placeholders (`"{model} charges {target}"`) so Spanish can reorder words. A key missing in ES falls back to EN; a key missing in EN returns the key (and a test fails).
- Catalogs: `engine/src/main/resources/i18n/en.json` and `es.json`, flat `{key: template}`, keys grouped by prefix (`ui.options.*`, `ui.builder.*`, `log.*`, `prompt.*`, `roster.*`, `guide.*`, `explain.*`, `effect.*`). Same JSON round-trip format as the game data (`json.dumps(indent=1, ensure_ascii=False)` plus trailing newline), keys sorted.
- Names put into templates (`{model}`, `{weapon}`) are always the English data names.
- Numbers: `Tr.num(x, decimals)` and `Tr.pct(f)` give `58.3%` in EN and `58,3 %` in ES. Inches stay `"` in both.
- Card text: overlay files `rule-info.es.json`, `item-info.es.json`, `model-info.es.json` next to the English ones, same ids, `text` only (names stay English). `ItemInfo` / `RuleInfo` read the overlay for `Tr.lang == ES` and fall back per id to English.
- **The app:** `Settings.language` (`"auto"`, `"en"`, `"es"`, default `"auto"`); `auto` resolves with `Locale.getDefault().language == "es"`. `MainActivity` sets `Tr.lang` before the first composition. A `mutableStateOf(Tr.lang)` at the root is the key for the whole tree, so changing the language in Options recomposes every screen at once, with no Activity restart.
- **During a match:** the language can be changed. Prompts, cards and buttons switch at once; log lines already written stay in the language they were written in (they are stored strings). Do not store log keys instead: that is a larger change for little gain.
- **Logic must not read text.** Every place found in L0 switches to an id, enum or marker that does not depend on the language.
- **Out of scope:** `web/calculator.html` and `engine.js`, the Library's PDFs, the Trench Companion export (an outside format, stays English), `Cli.kt` / `PlayCli.kt` / `TerminalPlayer.kt` (PC only, stay English) and saved rosters (they store ids already).

## Steps

### L0: plumbing, glossary, text-free logic (about 1 to 1.5 h)
1. Add `Tr`, `Lang`, the two catalogs (empty ES) and `Tr.num` / `Tr.pct`. Test `TrTest`: placeholders filled, ES falls back to EN, `Tr.with` restores the language even when the block throws.
2. `Settings.language` and an Options row "Language" with Automatic / English / Español (that row's labels are written in their own language, always: "English", "Español"). Root recomposition on change. App test: `auto` resolves to ES for `es-MX` and `es-ES`, to EN for `en-US` and `fr-FR`.
3. Fix every text-reading branch found by the search above (first `Sidebar.kt:593`, the log line markers, the `NAME` regex, `Builder.kt:155`), with a test each where the code allows.
4. Write `docs/i18n-glossary-es.md`: the terms that stay in English (the CAPS keywords, the capitalised game terms from the Rulebook's index, all names), the Spanish wording for frequent ordinary words (hit / impacto, cover / cobertura, range / alcance, inches, roll, …), the tone (informal `tú`, short labels), and 20 sample lines (5 buttons, 5 log lines, 5 prompts, 5 card texts) in EN and ES.
5. Add `I18nCatalogTest`: every EN key has an ES value unless listed in `esPending` (a list in the test that L1 to L3 shrink to empty), and the placeholders of each EN/ES pair are the same set.
6. Commit, push. **Stop: gate.** Ask Christian to read the glossary and the samples. Apply his changes to the glossary before L1.

### L1: app screens (about 2 to 3 h)
1. File by file, largest first (`Sidebar.kt`, `Builder.kt`, `Setup.kt`, `MainActivity.kt`, `Library.kt`, `HudModelSheet.kt`, `InfoUi.kt`, `Options.kt`, `GameScreen.kt`, `Board.kt`, the rest): move every user-facing literal (`Text`, button labels, dialog titles, toasts, `contentDescription`, `placeholder`) into `ui.*` keys with EN and ES text. Symbols and pure numbers (`"•"`, `"✕"`, `"${idx + 1} / ${n}"`) stay.
2. Add `NoHardcodedUiTextTest` (app): scans `app/src/main/kotlin` for `Text("` / `text = "` / `contentDescription = "` followed by a letter; any hit fails unless it is in the test's short allowlist.
3. Commit per few files; run `:app:compileDebugKotlin` and the app tests before each push.

### L2: engine text (about 3 to 4 h)
1. Game log (`note(...)` and the strings built for `log` across `sim/Game*.kt`, `ActivationEnd.kt`, `Deployment.kt`, `Scenario.kt`), prompt texts (`InteractiveSession.kt`), `StatusEffects.kt`, warband problems (`Roster.kt`, `Loadout.kt`, `WarbandRules.kt`) and Builder block reasons, scenario names stay but descriptions move, `Explain.kt`, `Quickstart.kt` (the Guide). Move them to `log.*`, `prompt.*`, `effect.*`, `roster.*`, `explain.*`, `guide.*` keys with Spanish text.
2. The engine stays English by default, so the 19 test files that check English text are unchanged. Add `EngineEsSmokeTest`: one seeded AI game, one invalid roster, the Guide and Explain run under `Tr.with(Lang.ES)` with no missing key (fail on any EN fallback, `Tr` counts them) and no `{placeholder}` left in the output.
3. Run `:engine:test` and the slow classes from `CLAUDE.md` before the push (log text feeds `SimTest` and the stress tests).

### L3: card text (about 3 to 5 h; may span sessions, one file per session)
1. For each of `rule-info.json`, `model-info.json`, `item-info.json` (smallest first, to fix the method before the big one), write the `.es.json` overlay with a script that keeps ids and order, translating `text` only, following the glossary.
2. Add `CardTextEsTest`: every id has ES text (or is in `cardEsPending`, emptied by the end); every CAPS keyword in an English text appears unchanged in its Spanish text; every number in the English text (dice, inches, costs, `+1`, `2/4/6`) appears in the Spanish text; the "(not simulated)" label has its Spanish form wherever the English has it (keeps `NotSimulatedLabelsTest`'s rule true in Spanish).
3. Rules meaning must not change: a condition, limit or exception in the English must be in the Spanish. Where the English is unclear, keep its ambiguity and write the case in the session's Result; never resolve it from memory of the rules.

### L4: fit, numbers, phone test, close (about 1 h)
1. Spanish runs about 20 to 30% longer. Check under ES the narrow places: HUD action bar, top bar, target card, roster rail, roll card, Options rows, Builder rows. Shorten the Spanish (glossary rule: short labels) before shrinking type; use `maxLines = 1` with ellipsis only on names. Extend `HudLayoutTest` with an ES case for the action bar buttons.
2. Use `Tr.pct` / `Tr.num` everywhere odds and averages are shown.
3. Add a 07 phone test (next free APP ID from 06), "Spanish language": fresh install on a Spanish phone starts in Spanish; Options > Language switches both ways mid-match; walk the main screens, a Builder warband with an error, a match with a charge, a shot and a spell, the Guide, five cards; note any English left, any cut-off label, any odd Spanish.
4. Close: the Outcome section, 08 entry, remove the item from 03.

## Risks
- **A global `Tr.lang` in tests:** a test that sets ES and fails could leave it set for others in the same JVM. Always use `Tr.with`, never assign `Tr.lang` in tests.
- **Mid-match language switch:** old log lines stay in the old language (accepted above).
- **Translating rules text:** a dropped number or keyword changes the game; `CardTextEsTest`'s keyword and number checks catch most of it, Christian's review the rest.
- **Card text changes later:** an English text edited after L3 leaves its Spanish stale. Add to `CardTextEsTest` a stored hash of each English text the Spanish was made from (`"enHash"` in the overlay); a mismatch fails and names the id to re-translate.

## Progress (moved from the 03 entry on 2026-12-18, verbatim)
- **APP-64** [THREAD] [Opus] (plan 2026-12-15; both gates passed: glossary approved 2026-12-15, names approved 2026-12-16): English / Spanish language option for the whole app (screens, engine text, card text); CAPS keywords stay English, names translated for display only (amended 2026-12-15: Spanish names, the English name under it on info cards, search in both); default follows the phone; Options > Language. Phases L0 plumbing and glossary, L1 app screens, L2 engine text, LN Spanish names (gate: Christian approves `docs/i18n-names-es.md`, kind by kind, before they are wired in), L3 card text, L4 fit and phone test. Done: L0 218f907 (glossary approved 2026-12-15), L1 4205848, L2 5f2f808, LN 077811d (names approved 2026-12-16), L3 file 1 of 3 c67c17f. Left: L3 files 2-3 (`rule-info`, `item-info`), L2b (amended 2026-12-16 for APP-68, APP-69, APP-71: roll cards, the spell log line, `whenText` and area roles, English name under the title on the model sheet and rule cards; after L3, before L4), L4. Plan: `docs/plans/archive/2026-12-15-app-64-english-spanish.md`, "Amendment (2026-12-16, APP-68, APP-69, APP-71)".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T08:27:26-05:00 | 2026-12-15T08:59:33-05:00 | 32m | 218f907 | gate: L0 done; Christian approves `docs/i18n-glossary-es.md` before L1 |
| 2 | about 2026-12-15T09:23-05:00 | 2026-12-15T10:09:13-05:00 | about 50m | 4205848 | L1 done; stopped at Christian's request before L2 (PC handed to the Team account) |
| 3 | about 2026-12-15T21:17-05:00 | 2026-12-15T22:31:00-05:00 | about 1h 14m | 5f2f808 | L2 done; no gate in L2; stopped before LN (Christian approves the names table before any name is wired) |
| 4 | 2026-12-16T06:00:00-05:00 | 2026-12-16T06:08:00-05:00 | 8m | 78155c3 | gate: LN names table drafted (`docs/i18n-names-es.md`, not wired); Christian approves the names and says whether model names are translated |
| 5 | 2026-12-16T06:20:00-05:00 | 2026-12-16T06:25:00-05:00 | 5m | e1d4d2a | gate: model names drafted, three corrections applied; the whole names table still waits for Christian's approval |
| 6 | 2026-12-16T06:39:00-05:00 | 2026-12-16T07:40:00-05:00 | about 1h | 8d865fe, 077811d | Christian approved the names; LN done; stopped before L3 |
| 7 | 2026-12-16T07:42:00-05:00 | 2026-12-16T08:01:00-05:00 | 19m | c67c17f | L3 file 1 of 3 done (`model-info.es.json`, 117 texts); `rule-info` and `item-info` left |
| 8 | 2026-12-19T09:06:30-05:00 | 2026-12-19T09:44:21-05:00 | 37m | c8f353b (PR 82) | L3 files 2 and 3, L2b and L4 done; stale check: small drift |

Resolved: 2026-12-19T09:44:21-05:00

L0 notes: the root provides `LocalLang` (a static composition local) instead of a `key`, so a language change keeps each screen's state; a text kept in `remember` must take the language as a key. Options opens only from the menu, so "change the language mid-match" (Design, L4 step 3) has no way in yet.

L1 notes: names go in through `Names.show(kind, id, english)` (`engine/.../i18n/Names.kt`), today English in both languages; LN changes that one function. Names the app mentions by itself use `ruleName` / `weaponName` / `modelName` in `UiText.kt`, whose id is made from the English name (`Names.idOf`): LN must check that these ids exist in its table. Most placeholders that show a name held by the game (`model.name`, faction, scenario, map) are still filled with the English name directly, so LN also has to route those through `Names.show`. Left for L2: the percentages from `Explain.pct`, engine sentences shown on the screens (roster problems, log, previews, notes), and the side names "You" / "AI" given to `Rosters.warband`. `ActionBody` in `Sidebar.kt` hit the method size limit: the marker prompts are now in `MarkerPrompts`. The Spanish screens have not been looked at on a phone yet (L4).

L2 notes: the engine's texts are in the catalog (`en.json` / `es.json` went from 718 to 1,970 keys: `log.*` 352, `preview.*` 193, `roster.*` 164, `card.*` 148 (choice-card and button labels from `GameSpecials` and friends), `guide.*` 93, `prompt.*` 68, `explain.*` 56, `map.*` 42, `deploy.*`, `effect.*`, `info.*`, `end.*`, `kit.*`, `power.*`, `scenario.*`, `game.*`, `word.*`). Done with `tools/i18n_extract.py` (reads a Kotlin file, moves its literals to the catalog, keeps `${expr}` as named placeholders, writes the call `Tr.t("key", "name" to expr)`; `--merge` adds the Spanish and checks the placeholders), then the Spanish written by hand file by file. The Spanish follows the glossary; plurals use `Tr.n` (`.one` / `.many`); leading marker spaces of a log line are `LogText.DETAIL`, never in a template. The engine stays English by default, so the 19 test files that read English text are unchanged. New tests: `EngineEsSmokeTest` (quick sample of 2 factions; the 8-faction set is tagged slow and listed in `engine/slow-shards.txt` and in the CLAUDE.md slow list), which plays seeded games in Spanish and fails on a missing key (`Tr.misses`), a `{placeholder}` left over, or an English sentence in the log, and checks that the same seeded game ends the same in English and Spanish; `I18nKeysUsedTest` (every `Tr.t` / `Tr.n` key in both modules exists; `engine/build.gradle.kts` declares `app/src/main/kotlin` as a test input). `Tr.t` no longer uses a regex (the roster check builds a text per problem).

Changes to code that were not text moves: `Quickstart.sections`, `StatusEffects.Until.words`, `PowerClass.heading` and `MapLayout.blurb/scene/logic` are read at use (getters over a key), so a language change shows at once; `StatusEffects` caches rule text per language; `GameState.inch` and the map texts use `Tr.num` (`5,1"` in Spanish); `Explain.pct` uses `Tr.pct` (`58 %`).

For LN (names): names reach a template through `Names.rule / weaponNamed / modelNamed / variantNamed(english)`, whose id is `Names.idOf(english)`, so LN must check those ids exist in its table (`grep -rn "Names\.\(rule\|weaponNamed\|modelNamed\|variantNamed\)(" engine/src/main/kotlin`). A name read from the game (`d.name`, `v.name`, `w.name`, `def.name`) is still passed raw, as a placeholder named `dName`, `vName`, `v`, `weapon`, `name`... (`grep -rn '"dName" to\|"vName" to'`): LN routes those too. A few strings the extraction first wrapped in `Names.rule` were ids and went back to plain text (`deed(...)`, `Motion.Special` titles, `payBlood` source, the `mortalSuffering` rule, the roll title `Set Mine ACTION`); the roll titles and `endAct` details that stay English CAPS are ids too. `NamesLogicTest` should compare more than the winner: the deeds map keys and the `Motion.Special` titles must not change with the language.

Left English on purpose or by gap: roll card texts (the `emit(title, ...)` title, outcome and verdict strings in `Game*.kt`, the dice step labels and their `🎲` mirror in the log) are CAPS English and the Spanish log shows them as they are (finding APP-68); the log shows a spell by its id when `a.spell` is the name (`casts burning inferno`, finding APP-69); `Cli.kt`, `PlayCli.kt`, `TerminalPlayer.kt`, the Trench Companion export and `GameData` error texts stay English as planned; names of maps, terrain pieces, scenarios, factions and variants are LN. The Spanish was not looked at on a phone yet (L4); the Spanish of the 1,250 new texts is drafted by Claude for Christian's review there.

LN notes: `names.es.json` holds weapon, rule, faction, variant, scenario, map and piece names; model names included since 2026-12-16 (Christian: translate them, as the amendment says). Keys are ids: weapon and rule ids, variant ids (`avarice`, not `Names.idOf` of the name, so `variantNamed` and the variant placeholders must map name to id), scenario ids, map and generator-profile ids, `Names.idOf` for factions and pieces. There is no `NameKind.PIECE` and no screen shows piece names.

LN done notes: `Names.shown(english)` / `Names.show(kind, id, english)` return the table's name under Spanish (found by English name, else id; the bracket-less form too), and `Tr` passes every string value of a Spanish text through `Names.known`, so a name handed over as the data has it reads in Spanish. `name(m)` in the engine and the view's model, weapon and gear names are the shown ones; the app's direct uses go through `shownName` (`UiText.kt`). The English name under the title is on the item card (`ItemInfoDialog`) only. There is no name search in the Builder or the cards, only the Library's, which now matches both languages. Also done here: the calculation lines of `rules/Resolver.kt`, which L2 missed. Still English (finding APP-71): the ` when ...` clause of those lines, `AreaRole.text`, and the roll cards (APP-68). Not seen on a phone yet (L4).

L3 notes (file 1): the overlay is `data/v1.1/<file>.es.json` with the same ids and names, `text` translated and `enHash` (first 16 hex characters of the SHA-256 of the English text). `ModelInfo` reads it under Spanish and keeps the English per entry it lacks. `CardTextEsTest` checks ids, hashes, CAPS keywords, numbers, the not-simulated wording and that no name with a Spanish form is written in English (book references `Name p.N` excepted); `rule-info` and `item-info` are in `cardEsPending` and need the same loader change in `RuleInfo` / `ItemInfo`.

Glossary answers (Christian, 2026-12-15) change Decision 2: CAPS keywords and names stay in English, but the capitalised game terms are translated (activación, tirada de éxito, marcador de sangre, the ACTION buttons), the books' results too, except Turn, Warband and Fireteam. `docs/i18n-glossary-es.md` 2b is the list.

## Amendment (2026-12-15, names in Spanish)
Written against commit 16a9c8b by the Team account, from the code thread's report during L1 and Christian's answers the same day.

**What changes.** Decision 2 changes again: **names are translated too.** Models, weapons, items, rules and abilities, spells, factions, warband variants, scenarios and maps get Spanish names when the app is in Spanish. This settles glossary point 7 ("our reading, to be confirmed"). CAPS keywords still stay in English. How names show (Christian): **the Spanish name everywhere; info cards also show the English name in small type under it (so the player can find it in the English books and the Library's PDFs); search in the Builder, the Library and the cards matches both languages.**

**Still English, by design:** the data's `name` fields and every id. The game compares some English names: rosters and templates are looked up by their name (`Setup.kt` 68-69, `MainActivity.kt` 220-221, `Templates.named`), and factions are matched as English strings (`factionOf`). So the Spanish names are a **display-only table**; nothing in the engine or the app logic reads it. Warband and template names (the player's own and the 195 sample warbands) are not translated: they are names the player gives or picks, and they key the saved files. The Trench Companion export stays English. Saved warbands store ids and their own names, so they are safe either way.

**Size:** about 700 to 900 names (models.json 114, weapons.json 140, rules.json 411 and rule-info.json 260 with overlap, plus factions, variants, scenarios and maps). This adds a phase of about 3 to 4 h, so the item becomes about 13 to 18 h. The model stays `[Opus]`.

### Until LN: L1 and L2 (applies now)
Every name in a Spanish sentence goes in through a placeholder (`{model}`, `{weapon}`, `{rule}`, `{faction}`, `{scenario}`) and is never written into a template's text. L1 and L2 fill those placeholders with the English name for now. LN replaces that one fill function, so no template changes again. A name glued into a template is a bug for LN to find: `I18nCatalogTest` gets a check that no ES template contains an English name from the data (with a short allowlist for words that are the same in both languages).

### New phase LN: Spanish names (between L2 and L3, about 3 to 4 h)
1. **Draft the table.** `engine/src/main/resources/i18n/names.es.json`, `{kind: {id: "nombre"}}` with the kinds `model`, `weapon`, `rule`, `faction`, `variant`, `scenario`, `map`, keys sorted, the same round-trip format as the catalogs. Write it with a script that lists every id and English name per kind, then fill in the Spanish by hand following the glossary. Rules for names (add them to the glossary as section 8):
   - Short, like the English. Sentence case unless the English is a proper noun.
   - Persons' names stay as they are (Jabir, Lazarus, Moloch). Places take their usual Spanish form (New Antioch → Nueva Antioquía, the Iron Wall → el Muro de Hierro).
   - A CAPS keyword inside a name stays in English and in caps.
   - Two ids with the same English name get the same Spanish name, and no two different English names in one kind get the same Spanish one.
   - Do not invent "official" Spanish names from memory. Where Christian knows a published Spanish name, his name wins.
2. **Review file for Christian.** Generate `docs/i18n-names-es.md` from the JSON: one table per kind (English | Español | id), the small kinds first (factions, variants, scenarios, maps, then models, weapons, rules). Commit and push both.
3. **Stop: gate.** Christian approves the names. He may approve kind by kind: wire up (step 4) only the approved kinds and keep the rest English (they fall back per id).
4. **Wire it in, display only.** In `engine/.../i18n/`, add `Names.show(kind, id, englishName)`: the Spanish name under `Tr.lang == ES` when the table has the id, else the English name. The single fill function from "Until LN" calls it. App screens call it wherever a name is shown: Builder rows and pickers, roster rail, HUD and target card, model sheet, roll cards, Library index, scenario and map pickers, Setup and results. Info cards (`InfoUi.kt`, `ItemInfoDialog`): the Spanish name as the title, the English name under it in small type when the two differ. Search in the Builder, the Library and the cards matches the query against both names (accents and case ignored).
5. **Logic stays English.** Search the code for every place that compares, sorts by or parses a name (`tools/grep.sh -n '\.name ==\|\.name in \|firstOrNull { it.name\|sortedBy { it.name\|faction ==' -- app engine/src/main`). Each must use the id or the English data name, never a shown name. Sorting a list shown to the player uses the shown name, with `Collator` for Spanish.

**Tests (LN):**
- `NamesEsTest`: every id of every kind has a Spanish name or is in `namesEsPending` (emptied by the end of LN); there are no duplicates inside a kind; CAPS keywords are kept; no `{` or `}`.
- `NamesLogicTest`: the same seeded AI game and the same three rosters (one with an error) run under `Tr.with(Lang.EN)` and `Tr.with(Lang.ES)` give the same winner, VP, ducats and roster problems (codes, not text), so the names change only what is shown.
- App: one search test (a Spanish query and an English query find the same model).

### Changes to L3 and L4
- **L3:** a card text that names a model, weapon, rule or spell uses its approved Spanish name. `CardTextEsTest` adds a check: an English name from the table does not appear in a Spanish text, unless its Spanish name is the same word.
- **L4:** the narrow places are checked with Spanish names (longer than the English in places; shorten in the table, not the type). The 07 phone test adds: names shown in Spanish, the English name on the info cards, search works in both languages.

**06:** the code thread need not log this as a finding at L1's close-out: this amendment covers it, and a finding is never in both 06 and 03.

## Amendment (2026-12-16, APP-68, APP-69, APP-71)
Written against commit 3de5fee by the Team account, clearing three `Affects: APP-64` findings from the L2 and LN sessions. They are part of Decision 1 ("everything the player reads"), so they become a phase of this item, not items of their own; their IDs retire with APP-64.

**New phase L2b: what L2 and LN left English (about 1.5 to 2 h; after L3, before L4; it may run before L3's last file).**
1. **Roll cards (APP-68).** The roll card and its log mirror (`GameState.emit` ~826-838: `RollEvent.title`, `outcome`, each `DiceStep.label` and `verdict`, and the `🎲 title: detail -> outcome` log line) show the CAPS English strings the engine builds: titles (`RISKY DASH - Name`, `KNEEL BEFORE ME - Name`, `DANGEROUS TERRAIN - Name`), outcomes (`MISS`, `FUMBLE`, `SCATTER`, `FAILED - ACTIVATION ENDS`, `STAYS ON ITS FEET`, `HIT - MINOR`, ...), step labels (`HIT`, `INJURY`, `BLOODBATH`, `RISKY`, `KNEEL`, ...) and verdicts (`SUCCESS`, `CRITICAL`, `FAIL`, `NO EFFECT`, `MINOR`, `DOWN`, `OUT OF ACTION`). About 27 `emit` calls in `sim/Game*.kt` plus `successStep` / `injuryStep`.
   - Keep the English strings as **ids** in `RollEvent` and `DiceStep` (tests and any code that compares them, e.g. `outcome == "MISS"`, stay as they are; grep for comparisons first). Add the shown text next to them (`titleText`, `outcomeText`, `labelText`, `verdictText`), filled through `Tr.t` keys `roll.title.*`, `roll.outcome.*`, `roll.step.*`, `roll.verdict.*`, with the model's name as a placeholder. The app's roll card (`Sidebar.kt` `RollCard`, `HudRollHistory.kt`) and the `🎲` log line use the shown texts.
   - Spanish follows the glossary: results are translated (2b and 7: "éxito", "éxito crítico", "fracaso", "sin efecto", "impacto menor", "derribado", "fuera de combate"), CAPS keywords stay English (a weapon's `RISKY` keyword, `BLAST`), the card keeps its upper-case style (`CARRERA ARRIESGADA - Nombre`). Short: the card is narrow (check in L4).
2. **Spell log line (APP-69).** `GameSpecials.kt` `doCast` (~894) logs the spell id with dashes made spaces (`casts burning inferno`, and the same in Spanish), and passes the same id-made text to `payBlood` as the source. Use the rule's shown name (`Names.show(NameKind.RULE, a.spell, data.rule(a.spell).name)` or `Names.rule(...)`). This changes the English log text: update the tests that read it (`tools/grep.sh -n "casts " -- engine/src/test`).
3. **Calculation lines and area roles (APP-71).** `rules/Resolver.kt` `whenText` (~127, used ~135 and ~186) builds ` when <condition name>` from the enum name: make it a `Tr.t` template per condition (`resolver.when.<condition>`) joined with a translated "and". `sim/Areas.kt` `AreaRole(text)` (`target`, `in the blast`, `friend within 1" of an enemy hit`, `on the line`, `its own roll`, ...): read the text through a getter over `area.role.*` keys, as L2 did for `StatusEffects` and `MapLayout`, so a language change shows at once.
4. **English name under the Spanish title (APP-71).** The amendment of 2026-12-15 puts the English name under the Spanish one on info cards; LN did it on the item card (`ItemInfoDialog`) only. Add it to the model sheet (`HudModelSheet.kt`) and the rule and ability cards in `InfoUi.kt`, in the same small type, only when the two differ. Builder rows are not info cards: leave them (room is short; L4 checks fit).
5. **Tests.** Extend `EngineEsSmokeTest`: no English verdict, outcome or step label in a Spanish `🎲` log line, and every Spanish `RollEvent` has shown texts with no `{placeholder}`; a `whenText` and an area-preview case in Spanish. `I18nCatalogTest` and `I18nKeysUsedTest` cover the new keys. The English game (texts and seeded outcomes) does not change except the APP-69 log line.

**Size:** the item grows by about 1.5 to 2 h. Model stays `[Opus]`.

## Outcome (2026-12-19)
**Intent.** Let the player use the whole app in English or in Spanish, with the books' Keywords in English and every name still findable in the English books.

**Applied solution.** Phases L0 to L3 file 1 are in the Execution log. The last session (c8f353b, PR 82):
- L3: `rule-info.es.json` (260 texts) and `item-info.es.json` (242 items, rules and lore), read by `RuleInfo` and `ItemInfo` under Spanish; `RuleInfo.bookText` always reads the English. `CardTextEsTest` covers all three files; nothing is pending.
- L2b (APP-68, APP-69, APP-71): `sim/RollText.kt` gives a roll's words and names in the player's language; the ids in `RollEvent` and `DiceStep` stay English, with `titleText`, `outcomeText`, `labelText` and `verdictText` read beside them. The spell log line and the Sin Marker payment name the spell; conditions (`resolver.cond.*`), area roles (`area.role.*`) and the English name on the model sheet are done.
- L4: `Tr.pct` / `Tr.num` in the last places that lacked them, the Simulate report included; `HudLayoutTest` has Spanish action bar cases.
- Fixed on the way: under Spanish `notSimulatedRolls` searched the English text for translated words and found nothing; the app recognised marker-only area rows by an English sentence.

**Differs from the plan.** The roll keys are one flat list, `roll.<id>`, not four groups: the same word serves as a step, a verdict and an outcome. The English name of a rule shows when it is opened on the model sheet (the cards in `InfoUi.kt` are the item card, done in LN). Of the narrow places, only the action bar has a Spanish test; the others are for the phone test.

**Left out.** Names of 179 item-card rules (APP-154, finding) and faults in the English item texts (APP-155, finding).

**Phone test:** APP-156.
