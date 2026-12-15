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

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T08:27:26-05:00 | 2026-12-15T08:59:33-05:00 | 32m | 218f907 | gate: L0 done; Christian approves `docs/i18n-glossary-es.md` before L1 |

L0 notes: the root provides `LocalLang` (a static composition local) instead of a `key`, so a language change keeps each screen's state; a text kept in `remember` must take the language as a key. Options opens only from the menu, so "change the language mid-match" (Design, L4 step 3) has no way in yet.

Glossary answers (Christian, 2026-12-15) change Decision 2: CAPS keywords and names stay in English, but the capitalised game terms are translated (activación, tirada de éxito, marcador de sangre, the ACTION buttons), the books' results too, except Turn, Warband and Fireteam. `docs/i18n-glossary-es.md` 2b is the list.
