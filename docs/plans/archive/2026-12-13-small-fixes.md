# Small fixes: TEST-1, RULES-2, BUILD-6, SIM-9 (plan)

Written against commit 9f8298d; checked again 2026-12-13 against 71a9dd9 (after the overnight run): still open, line numbers updated. No code changed.
Four items too small for a plan each. One `[CODE]` session of about 2 hours can do all four; each is its own commit.

## TEST-1: golden map test fails on Windows (CRLF)
- **Cause (confirmed by the backlog note):** `MapGeneratorTest.goldenTableForTheDefaultPreset` (`MapGeneratorTest.kt:87-92`) compares
  `f.readText()` with a generated `String` built with `\n`. On the PC, git checks out `engine/src/test/resources/maps/golden-nml-broken-halls.txt`
  with CRLF (no `.gitattributes` in the repo), so the two differ on every line. Linux CI passes.
- **Fix, both parts:**
  1. Add a root `.gitattributes` with `* text=auto` and `engine/src/test/resources/** text eol=lf` (golden files and map JSON keep LF everywhere).
     After committing, the user runs once on the PC: `git add --renormalize .` is **not** needed for this file if it is stored as LF already
     (check with `git ls-files --eol engine/src/test/resources/maps/`); if the index shows `i/crlf`, renormalize and commit.
  2. Make the test independent of line ends anyway: compare `f.readText().replace("\r\n", "\n")`. Belt and braces: a fresh clone with
     `core.autocrlf=true` but no attributes would fail again otherwise.
- **Check:** the PC watcher's `test` request (quick suite) passes `MapGeneratorTest`; CI stays green.

## RULES-2: dead `fear` rule in `rules.json`
- `rules.json:184` `{"id": "fear", "name": "FEAR", "cost": 5, …}` is referenced by **no** model, faction, variant or Kotlin source (searched
  `data/v1.1/*.json` and `engine/src/main`); only `SultanateTest.kt:24` names it, to assert the Lion does **not** have it.
- **Fix:** delete the entry; keep `fear-innate` and the rest. Update `SultanateTest` to assert only `fear-innate` is absent, or keep the
  `"fear"` check (it stays true). Run `WarbandRulesTest` and `RulesDataTest` (data integrity), plus the quick suite.
- The second half of the note (a Yeoman sees two Bolt-Action Rifles, its own at 5 and the Armoury one at 10) is what the book allows: no change.
  Move that sentence to `docs/builder-options-v1.1.md` as a known behaviour and drop it from the backlog.

## BUILD-6: two compiler warnings
1. `ExperimentalSerializationApi` at `roster/TrenchCompanionExport.kt:~49`: `Json { prettyPrint = true; prettyPrintIndent = "  " }`.
   `prettyPrintIndent` is experimental. Either add `@OptIn(ExperimentalSerializationApi::class)` to the function, or drop the custom indent
   (the default is 4 spaces; Trench Companion reads either). Prefer the opt-in: the file format stays byte-identical to existing exports.
2. Unchecked cast in `InteractiveSession.kt` (line moved several times; at 71a9dd9 around `:944`, `WrackWithPain`): `ask(...) as Pair<Int, Int>`.
   Replace with a typed helper so no cast is unchecked:
   ```kotlin
   private inline fun <reified T> askAs(p: Prompt, crossinline ok: (T) -> Boolean): T =
       ask(p) { it is T && ok(it) } as T
   ```
   and use it for every `ask(...) as X` (about a dozen calls; the `Pair` one is the only unchecked one, but one pattern for all is clearer).
- **Check:** PC app compile shows neither warning; quick suite passes.

## SIM-9: comment headers out of place after the GameState split
- `GameRolls.kt:23` has `// ---------- terrain hazards ----------` above `blackHeartSin` / `wantsBlackHeart` (Black Heart, not terrain).
  Rename it to `// ---------- Black Heart ----------` and move the terrain-hazard header to the first hazard function in the file (find the
  first `risky`/`dangerous terrain` function after the Black Heart block).
- Walk the other split files (`GameAttacks.kt`, `GameMovement.kt`, `GameTurns.kt`, `GamePreviews.kt`, `GameRolls.kt`) for headers whose
  next function is about something else; fix wording only.
- **Do not** regroup `GameState`'s fields in this session: the backlog warns that moving them changes their initialisation order. If done
  later, it needs its own commit and a full slow run.
- **Check:** quick suite (comments only, but run it to be sure nothing else moved).

## Proposed backlog changes
- TEST-1, RULES-2, BUILD-6, SIM-9: one `[CODE]` session per this plan (`docs/plans/archive/2026-12-13-small-fixes.md`), four commits.

## Outcome (2026-12-13)
- **TEST-1.** Intent: the golden map test passes on Windows as on Linux. Applied: golden files stored with LF and line ends normalised before comparing. Commits: 414ee63. Left out: nothing. Phone test: none.
- **RULES-2.** Intent: no dead rule entry left in the data. Applied: the unused 5-ducat fear rule removed from the data. Commits: c8e6c36. Left out: nothing. Phone test: none.
- **BUILD-6.** Intent: a clean build log. Applied: the ExperimentalSerializationApi opt-in and the unchecked casts fixed. Commits: 7c84da9. Left out: nothing. Phone test: none.
- **SIM-9.** Intent: GameRolls.kt reads as it is organised. Applied: section headers moved to match the code under them. Commits: 6827d49. Left out: nothing. Phone test: none.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
