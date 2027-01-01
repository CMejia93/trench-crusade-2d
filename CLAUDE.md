# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Read first, every session

This file is loaded by itself in a session started in the repo folder: do not Read it again there (a clone or a claude.ai project reads it once). In a code thread (an E block of `docs/04-starter-prompts.md`), read before any work: the core of `docs/01-conventions.md` (down to "## On demand"; its other sections when their trigger comes up) and `docs/05-code-conventions.md` in full (code threads' own: session setup, running a 03 item, tests, commits). If either is missing, say so to the user before going on. Read docs from this repo, never from a copy uploaded to a Claude project; never upload or paste docs into one.

Read these on demand, never whole (about 39,000 characters together; most of a thread never needs them):

- `docs/03-backlog.md`, the work queue: its header (`sed -n 1,8p`), then only the item you run. With an ID: `tools/grep.sh -n "<ID>" -- docs/03-backlog.md`, then its plan in `docs/plans/`. With no ID: `cut -c1-260 docs/03-backlog.md` lists each item's start (tags, waits, locks) so you can pick the first clear one; read that item whole, and its plan. Finished plans are in `docs/plans/archive/`; do not read them unless an item or finding names one.
- `docs/02-audit-status.md`: only when the item touches faction data, rules audited against the books, or the Builder lists, and then only that faction's row and "Known gaps" line (`tools/grep.sh -n "<faction>" -- docs/02-audit-status.md`).
- `docs/known-pitfalls.md`: when a Gradle run, a permission prompt or a branch switch behaves oddly.
- `docs/agent-reference.md`: never whole; list its sections with `tools/grep.sh -n "^## " -- docs/agent-reference.md` and read the one you need.

A planning conversation (a T block) reads `docs/00-team-conventions.md` instead of 05 and follows its reading list (03 whole, 02 by the rows it needs); it never writes or runs code (01, "Who does what"). Starter prompts: `docs/04-starter-prompts.md`.

**GitHub's `main` is the main copy** (Christian, 2027-01-01); this folder is one PC's working clone of it. Christian works on two PCs: pull before reading, and claim an item on GitHub before coding it (05, "Claim it").

## Working rules (Christian, 2026-12-19; details in `docs/05-code-conventions.md`, Essentials)

- **Fewer status posts:** message only for something Christian must answer or for a result, never step-by-step progress; the final report is the outcome, PR link or commit ids, and build number; the write-up goes in the repo docs.
- **Right model per task:** a backlog plan runs on the model its plan recommends (01, model tags); other tasks use the cheapest that fits (Sonnet for docs, rule edits and small fixes; Opus for engine, rules and large work). Whoever starts the thread sets the model, and first checks that no more than one other code thread is building on that PC (at most two at a time per PC, both accounts together; Christian, 2026-12-27 and 2027-01-01).
- **Quiet tests:** run tests with `python tools/runtests.py`. Skip repeat checks: no suite re-run after a docs-only change or a rebase that brought in nothing under `engine/` or `app/`; a rebase that did re-runs only the tests it touches.
- **Quiet CI:** wait with `gh run watch <id> --exit-status` or `gh pr checks <pr> --watch`, never poll; on red read only `gh run view <id> --log-failed` trimmed to the first error lines; use `gh ... --json` with only the fields you need (details: `docs/agent-reference.md`, "CI: checking, watching and failures").
- **Targeted reads:** search first, then read only the function around each hit, not whole long files; the six rules are in `docs/05-code-conventions.md`, Essentials ("Targeted reads").

## What this is

A Trench Crusade (tabletop wargame, rules V1.1) simulator: warband builder and validation, dice odds, and a full game simulation with AI. Three Gradle modules:

- `:engine`: plain Kotlin/JVM, all rules and simulation, and nearly all the tests. Builds anywhere.
- `:app`: a library with all the app's code: Android (Compose, Filament for the HD-2D table view) and the web page (Kotlin/Wasm, `src/wasmJsMain`); the screens both share are in `src/commonMain`. It and `:androidApp` are only included in the build when an Android SDK is found (`local.properties` `sdk.dir`, or `ANDROID_HOME`/`ANDROID_SDK_ROOT`).
- `:androidApp`: the APK: manifest, icon, version and signing; no code.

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
```

- **Where builds run (Christian, 2026-12-19):** Gradle and Android builds run on either of Christian's PCs (Android Studio and the SDK are installed), never in the cloud: the cloud blocks `dl.google.com` and cannot build.
- Gradle 9.5.0 / Kotlin 2.4.21 need JDK 17-24 (JDK 25 fails immediately). Never run two Gradle builds at once; run tests in the shell you already have, no new window, output in `build\test-run.log`, read through `runtests.py` or `testsum.py`, never the console or the full log.
- **Which tests (Christian, 2026-12-18):** UI-only changes run only the app compile, `:app:testAndroidHostTest` and CI; a change to `engine/` runs `python tools/runtests.py --quick --focus` once (since 2026-12-27; CI runs the full pick) plus only the slow classes that test the changed feature (list: `docs/testing.md`), never the full suite locally. Full rules: `docs/05-code-conventions.md`, Essentials ("Tests").
- Run the app compile only when `app/` changed or an engine API it calls changed.
- `check.bat` / `check-watch.bat` are a fixed-command watcher used by remote agents (request file `check-request.txt`). Never edit them to run other commands.

## Helper tools (use instead of raw search/reading big files)

- `tools/grep.sh PATTERN [-- paths]`: git grep that skips generated files and caps line width and hit count.
- `python3 tools/codemap.py <file.kt> [-g name]`: declarations with line ranges, so you read only the range you need.
- `python3 tools/data.py <id> | --tag X | --find text | --variant v`: look up game data JSON entries with file:line.

## Token savers (details: `docs/05-code-conventions.md`, Essentials)

One call per step of work, one background job per delivery, a gate ends the thread, screens checked once at the end ("Fewer calls, less waiting"). A small follow-up fix to a recent feature goes back to the thread that built it; group tiny backlog fixes in one thread; send big log or doc digging to a script that prints a short summary (a subagent only when allowed and no script will do); do not regenerate unchanged screenshots or renders. Pitfalls: `docs/known-pitfalls.md`.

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
