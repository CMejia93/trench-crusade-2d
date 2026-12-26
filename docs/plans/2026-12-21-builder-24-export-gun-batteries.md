# BUILDER-24: a Trench Companion export says what it leaves out, then writes the gun batteries (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. P1 45 min; P2 1 h, **gate: Christian supplies a real Trench Companion export of a warband with a Grand Cannon in its stash.**

**For later (Christian, 2026-12-21):** the whole item waits in the optional section until he asks for it.

`TrenchCompanionExport.export` (`engine/.../roster/`) leaves out `Roster.armoury`, though the exported rating counts 60 ducats for each battery. The import never reads one.

## P1: say it (now)
1. `TrenchCompanionExport.leftOut(roster): List<String>`: what the export does not carry, by shown name and count. Today that is the gun batteries; check the function for anything else it skips.
2. `BuilderHome.kt` (~114): when the list is not empty, the export's message adds "Not in the file: 2 x Grand Cannon (their 120 ducats are in the total)", in English and Spanish.
3. Test in `TrenchCompanionExportTest`: a warband with a battery names it; one without says nothing.

## P2: write and read it (gated)
From the real file: copy the shape into `export`, read it in `TrenchCompanion.import`, and a round-trip test with a small made-up file of the same shape. His file is not committed. `leftOut` then returns nothing for batteries.

Commits: `BUILDER: BUILDER-24 the export names what it leaves out`, `BUILDER: BUILDER-24 gun batteries in the Trench Companion file`. Tests: `python tools/quicktest.py --run`, app compile. **Phone test:** none.

## Amendment (2026-12-26, BUILDER-32)
New **P3: a weapon carried twice** (30 min, same gate as P2: Christian's real export, which must also have a model with two copies of one weapon). `TrenchCompanionExport.model` writes such a weapon once (`distinctBy` name) and `TrenchCompanion.import` reads equipment into a set, so the second copy is lost both ways. From the real file: write each copy as it does, read a second one as the `dup:` token of the model key (`Rosters.withKit`), and `leftOut` no longer names it. Test: a round trip of a model with two of the same Pistol, and of two models with one each.
Commit: `BUILDER: BUILDER-32 a weapon carried twice in the Trench Companion file`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 2026-12-25 code thread | 2026-12-25 | 2026-12-25 | under 1 h | f5cad96c | P1 done (stale check: no drift). `leftOut` also names a weapon's second copy (BUILDER-32, finding). P2 still waits for the real export. |
