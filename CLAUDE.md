# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Read first, every session

Before starting any work in a code thread (an E block of `docs/04-starter-prompts.md`), read these two files in full:

1. `docs/01-conventions.md`: the conventions both accounts share (summaries; the details are in `docs/agent-reference.md`)
2. `docs/05-code-conventions.md`: code threads' own conventions (session setup, running a 03 item, tests, commits, CI)

Read these two on demand, never whole (they are about 39,000 characters together and most of a thread never needs them):

3. `docs/03-backlog.md`, the work queue: read its header (`sed -n 1,8p`), then only the item you run. With an ID: `tools/grep.sh -n "<ID>" -- docs/03-backlog.md`, then its plan in `docs/plans/`. With no ID: `cut -c1-260 docs/03-backlog.md` lists each item's start (tags, waits, locks) so you can pick the first clear one; read that item whole, and its plan.
4. `docs/02-audit-status.md`, which factions are audited against the V1.1 books and what is still open: read it only when the item touches faction data, rules audited against the books, or the Builder lists, and then only the row and "Known gaps" line for that faction (`tools/grep.sh -n "<faction>" -- docs/02-audit-status.md`).

If 01 or 05 is missing, say so to the user before going on. Read docs from this repo, never from a copy uploaded to a Claude project; never upload or paste docs into one. A planning conversation (a T block) reads `docs/00-team-conventions.md` instead of 05 and follows its reading list (which still reads 02 and 03 whole); it never writes or runs code (01, "Who does what"). Starter prompts are in `docs/04-starter-prompts.md`. Do not read `docs/agent-reference.md` whole: list its sections with `tools/grep.sh -n "^## " -- docs/agent-reference.md` and read only the one you need.

## Working rules (Christian, 2026-12-19; details in `docs/05-code-conventions.md`, Essentials)

- **Fewer status posts:** message only for a need or a result, never step-by-step progress; the final report is the outcome, PR link or commit ids, and build number.
- **Right model per task:** a backlog plan runs on the model its plan recommends; other tasks use the cheapest that fits (Sonnet for docs, rule edits and small fixes; Opus for engine, rules and large work).
- **Quiet tests:** run tests with `python tools/runtests.py`; skip repeat checks after docs-only or empty rebases.
- **Quiet CI:** wait with `gh run watch <id> --exit-status` or `gh pr checks <pr> --watch`, never poll; on red read only `gh run view <id> --log-failed` trimmed to the first error lines; use `gh ... --json` with only the fields you need (details: `docs/05-code-conventions.md`, "Quiet CI watching").
- **Targeted reads:** search first, then read only the function around each hit, not whole long files; the six rules are in `docs/05-code-conventions.md`, Essentials ("Targeted reads").

## What this is

A Trench Crusade (tabletop wargame, rules V1.1) simulator: warband builder and validation, dice odds, and a full game simulation with AI. Two Gradle modules plus a web page:

- `:engine`: plain Kotlin/JVM, all rules and simulation, and nearly all the tests. Builds anywhere.
- `:app`: Android (Compose, Filament for the HD-2D table view). Only included in the build when an Android SDK is found (`local.properties` `sdk.dir`, or `ANDROID_HOME`/`ANDROID_SDK_ROOT`).
- `web/`: a JS port (`engine.js`) and `calculator.html`, which is **generated** from `calculator.template.html` by `tools/build_calculator.py` (one line is ~57k characters, never grep or read it directly).

## Commands

```
gradlew :engine:test                          # quick suite (everything not tagged slow); counts and times: docs/testing.md
gradlew :engine:test --tests '*EnvyTest'      # one class, seconds; use this while working
gradlew :engine:testAll                       # everything incl. @Tag("slow") whole-game tests
gradlew :app:compileDebugKotlin               # app compile (needs SDK)
gradlew buildApk                              # quick tests + debug APK, copied to build/apk/
python tools/runtests.py --quick               # quiet runner: one pass line or only the failures; log in build\test-run.log (use it for every test run)
python3 tools/testsum.py [--slowest 5]        # summarize results from engine/build/test-results
python tools/quicktest.py --run               # the tests for what changed, while working (BUILD-12); add --help for the rules
node tools/test_engine_js.cjs                 # check web/engine.js against the shared Kotlin fixtures
```

- **Where builds run (Christian, 2026-12-19):** Gradle and Android builds run on Christian's PC (device msi; Android Studio and the SDK are installed), never in the cloud: the cloud blocks `dl.google.com` and cannot build. Details in `docs/05-code-conventions.md`.
- Gradle 8.14.3 / Kotlin 2.2.20 need JDK 17-24 (JDK 25 fails immediately). Never run two Gradle builds at once; on the PC run tests in the shell you already have, with the output in `build\test-run.log` and no new window opened (rule in `docs/05-code-conventions.md`) and read results with `testsum.py`, not the console.
- Never read or paste the full test output into context. Read only the summary and the failing tests with their stack traces from `build/test-run.log` (`testsum.py` does this).
- **UI-only changes** (screens, layout, Compose code; no engine or rules change): do not run the engine quick suite or the slow classes. Run only the app compile, the app tests (`gradlew :app:testDebugUnitTest`) and CI (Christian, 2026-12-18). Adding, removing or translating UI texts (`engine/src/main/resources/i18n/`) is still UI-only: also run the text tests `quicktest.py` picks. So is rewording an English text whose key starts with `ui.` (only the app uses those); rewording any other English text counts as an engine change.
- **Test only what the change touches (Christian, 2026-12-18).** Before a commit that changes `engine/`, run `python tools/quicktest.py --run` (it goes to the full quick suite by itself when it cannot tell) and, of the slow classes below, only those that test the changed feature. Do not run the full quick suite or the whole slow list locally: CI runs the quick suite on the pull request, and the nightly run every slow test.
- Run the app compile only when `app/` changed or an engine API it calls changed; for data/engine-only work the engine tests are the check.
- `check.bat` / `check-watch.bat` are a fixed-command watcher used by remote agents (request file `check-request.txt`). Never edit them to run other commands.
- The slow classes to choose from (`:engine:testAll --tests '*CourtSinTest' --tests '*.SimTest' --tests '*CourtTest' --tests '*AntiochTest' --tests '*FullGameStressTest' --tests '*ScenarioTest' --tests '*HumanMoveStressTest' --tests '*BareTest' --tests '*SkirmisherTest' --tests '*MapPickerTest' --tests '*BloodTest' --tests '*SkirmisherPromptTest' --tests '*QuickMatchTest' --tests '*EngineEsSmokeTest'`; the last eight classes mix a quick sample and a slow full set, TEST-4).

## Helper tools (use instead of raw search/reading big files)

- `tools/grep.sh PATTERN [-- paths]`: git grep that skips generated files and caps line width and hit count.
- `python3 tools/codemap.py <file.kt> [-g name]`: declarations with line ranges, so you read only the range you need.
- `python3 tools/data.py <id> | --tag X | --find text | --variant v`: look up game data JSON entries with file:line.

## Architecture

**Data-driven rules.** Where possible rules live in JSON under `engine/src/main/resources/data/v1.1/` (`models.json`, `weapons.json`, `rules.json`, `faction-rules.json`, and `*-info.json` for in-app text), driven by tags (`ARMOURY:`, `REQ:`, `LIMIT:`, `VARIANT-ITEM:`, `INNATE`, `POWER`, `CLASS:` ...). Edit JSON with a script and keep the exact round-trip format (`json.dumps(indent=1, ensure_ascii=False)` + trailing newline); check `git diff --stat` shows only intended changes.

- `data/GameData.kt` loads the data; `GameData.model(key)` understands composite keys like `shock-trooper+rapid-assault+~shotgun`.
- `roster/`: warband variants are `Variant(...)` objects in `Variants.kt`; validation is `Rosters.validate` in `Roster.kt` (+ `Loadout.kt` for hands/shields/headgear). **The Builder lists only what `Rosters.options` returns**, and `options` is `validate` itself: never add a rule check in `app/.../Builder.kt`; fix `validate` or the data.
- `rules/Resolver.kt`: `AttackContext -> ResolvedAttack`; `dice/`: exact odds (fractions) and rolls.
- `sim/`: `GameState` is one class split across topic files (`GameMovement`, `GameAttacks`, `GameTurns`, `GameSpecials`, `GameFactions`, `GameRolls`, `GamePreviews`) as top-level `fun GameState.x()` extensions. New state fields must go in `GameState.kt` (extensions can't hold state). Ending an Activation goes through `endAct(reason, detail)`. Geometry/LoS/cover in `Geometry.kt`, `Sight.kt`; AI in `Ai.kt`.
- `play/InteractiveSession.kt` is the engine-side API the app drives (imports the sim extensions explicitly).

**Source of truth** is the V1.1 PDFs (and their Markdown text) kept outside the repo; never commit them and never rely on memory of 1.0.2 rules or the wiki. `rules/` in the repo holds Markdown compendia. Per-faction audit results are in `docs/<faction>-audit-v1.1.md`; rules not simulated are flagged `"sim": false` in `faction-rules.json`.

## Test conventions

- Each rule fix gets a test citing the compendium rule (book and page). Shared helpers: `TestShared` (one `GameData`/`OddsCache` per JVM), `ScriptedRng`, `SeededRng`, `Board(w,h,cells)`, `Simulator.newGameUndeployed(...)`.
- Test names must not contain `.`. Tag a test `@Tag("slow")` if it plays more than a handful of whole games.
- Invariant tests to keep green: `BuilderOptionsTest`, `ModelProfileTest` (every `ABILITY`/`POWER`/`SPELL` needs `rule-info.json` text), `WarbandRulesTest`.
- Kotlin gotcha: `/*` inside a KDoc opens a nested comment (don't write `docs/*-x.md` in a comment).
