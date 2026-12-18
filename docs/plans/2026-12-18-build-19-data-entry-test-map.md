# BUILD-19: pick the quick tests for a data JSON change by the entries it changes (plan)

Written against commit 48b0027 (2026-12-18, Claude Code project, planning conversation). No code changed.

**Lane / model / size:** [CODE] [Opus], 45 min to 1h30 (BUILD-18, the coverage map this builds on, took 33 min active against a 2-3.5 h estimate). Opus: it adds a hook to `GameData`, which every test and the app use, and it must cost nothing outside the map run.

## The finding (BUILD-18 C4, 2026-12-17)
With the coverage map, `tools/quicktest.py` still runs the whole quick suite for any change to the data JSON (rule 2: resources have no line coverage), and simulator changes still run 90 to 190 of the 224 quick classes. Measured on the last 25 commits on main code: 162 min of class time against 190 for the rules before the map. The finding gave two ways on: (A) map which tests read which data entries, so a JSON change picks by entry; (B) split the game-playing quick tests so fewer of them play whole turns.

## Decision taken (planner, 2026-12-18; Christian may overrule)
**Do A; drop B.** A is contained (a recorder, the map, the picker) and turns the commits that change one weapon or one rule text from the full suite into a handful of classes; data and text edits are common in the backlog (RULES items, APP-64's card text, APP-66's book references). B would rewrite many tests that guard rules and the AI, for a suite that takes about 4 minutes of wall time on the PC; the map already shows those classes do run the changed simulator lines, so a smaller pick would test less, not the same for less. If Christian wants B later, it becomes its own finding.

## Today (48b0027)
`GameData` (`engine/src/main/kotlin/tc/engine/data/GameData.kt`) holds `models`, `weapons` and `rules` as public maps, read through `model(id)` (composite keys, cached in `variants`), `weapon(id)`, `rule(id)` and by tests iterating the maps (`GameDataTest`, `ModelProfileTest`, `NotSimulatedLabelsTest`, `CardTextEsTest`, `EngineEsSmokeTest`). Other JSON is read by `ItemInfo.kt`, `i18n/Names.kt`, `i18n/Tr.kt`, `roster/Templates.kt`, `roster/WarbandRules.kt`, `sim/MapValidator.kt`. `gradlew :engine:testMap` runs one JVM per class with the JaCoCo agent; `tc.testmap.DumpPerClass` dumps per class and `tc.testmap.MapReport` writes `engine/build/testmap/map.json` (`engine/src/testmap/java/tc/testmap/`).

## Steps
1. **Recorder (main code, off by default).** A small `tc.engine.data.DataReads` object: `enabled` read once from the system property `tc.testmap.data`; `read(file, id)` and `readAll(file)` add to a set when enabled, and do nothing otherwise. In `GameData.fromJson`, when enabled, wrap the three maps in a read-only `Map` that records `get`/`containsKey` by key and any `entries`/`keys`/`values`/`size` iteration as `readAll(file)`. Start recording after loading and validation (`fromJson`'s own checks read every entry). For the other JSON files, record only that the file was loaded (`readAll(file)` at their load points): a change there picks the classes that load it, which is still less than everything. A composite model key records its base id and each added piece.
2. **Map.** `testMap` sets `-Dtc.testmap.data=true`; `DumpPerClass` writes each class's set next to its `.exec`; `MapReport` adds a `data` section to `map.json`: per file, per entry id, the classes that read it, and per file the classes that read all of it.
3. **Picker.** In `quicktest.py` rule 2, a changed data JSON file (`engine/src/main/resources/data/`) with a map that has the `data` section: load the file at the map's commit and in the working tree (or the commit, for `--commit`), compare entry by entry (top-level id, the same parse the repo's JSON round trip uses), and pick the classes that read a changed or removed entry plus the classes that read the whole file. An added entry picks the whole-file readers only. A file the map lacks, or a JSON that does not parse, stays the full suite. Print how many entries changed and the classes picked, as for code.
4. **Measure** with `--commit` on the last 25 commits that touched data JSON (or as many as exist): classes and class time against the full suite; check misses by running the full quick suite on two of them and comparing failures with a deliberately broken entry (change one weapon's Attacks, see that the picked classes fail the same way the full suite does). Put the table in the Outcome.
5. `tools/test_quicktest.py`: tests for the entry diff (changed, removed, added, unparseable) and the pick. `docs/testing.md`: the map section gains the data part.

## Tests
`tools/test_quicktest.py` (python -m unittest). `GameDataTest` gains a test that with the property off the maps are the plain maps (no wrapper, nothing recorded). The quick suite and slow classes before delivering (the recorder is main code). `gradlew :engine:testMap` once to build the new map (about 16 min).

Commits: `BUILD: BUILD-19 data reads recorded in the test map`, `BUILD: BUILD-19 quicktest picks by changed data entries`.

BUILD-12 (named by the finding's Affects) is done (08); this item amends nothing.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
