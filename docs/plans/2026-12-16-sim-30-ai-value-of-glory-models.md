# SIM-30: the AI values a model paid in Glory (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 1-1.5 h (a value function, its use across `Ai.kt`, games before and after; BUILDER-21 took 2h 17m, mostly games).
**Gate (conditional):** if the re-measure in step 4 shows any list losing more than 3 of 40 games, stop and ask Christian before keeping the change.
**Order:** before SIM-24, whose risk term weighs a model's worth with this value (SIM-24 has a ⛓ on it and an amendment).

## The finding (BUILDER-21 thread)
The AI values a model by its ducats (`GameState.cost`, `GameData.totalCost`). The Goetic Warlock (Mercenaries p.13, 0-1, Cost 4 Glory, `models.json` `goetic-warlock`, `baseCost` 0) is worth 0: its own AI does not protect it and an enemy AI sees no gain in attacking it. The same blind spot makes every Glory item on any model worth nothing to the AI.

## Decision (Team account)
A Glory Point is worth **10 ducats** to the AI. This is the rate `Ai.kt` `gearWorth` (~215) already uses (`rule.cost + rule.glory * 10`), so the AI uses one rate everywhere. It is an AI value only: the game's own counts (the ducat count at the Turn limit, Weregild Threshold, "worth X ducats" rules, `ducatValue`) do not change. Christian may set another rate later; keep it in one named constant.

## Steps
1. Add `const val GLORY_DUCATS = 10` (next to the AI, or in `GameState.kt` if both use it) and `fun GameState.aiWorth(m: ModelState): Int = cost(m) + GLORY_DUCATS * data.gloryCost(m.def)`. Use the constant in `gearWorth` too.
2. In `Ai.kt`, replace `g.cost(...)` with `g.aiWorth(...)` wherever the AI weighs a model's worth (about 25 uses: `value` ~31, `markerWorth` ~119, `hazardCost` ~143-144, `spendOnTest` ~243, the spell and special scores ~403-538, the cover bonus ~606). Do not touch `GameState.cost` itself or any non-AI use of it (scoring, `burning-shame`, deeds).
3. Check other AI-side helpers outside `Ai.kt` that rank models by `totalCost`/`cost` for an AI choice (`tools/grep.sh -n "totalCost\|\.cost(" -- engine/src/main/kotlin/tc/engine/sim`): switch only the ones that are AI choices; list them in the Execution log.
4. **Measure.** The Court templates with a Goetic Warlock (`templates.json`, key `goetic-warlock`) against the New Antioch horde of their category, and three lists of other factions that carry Glory items, 40 games each, seed 11, before and after (the `TemplateWorkbench` / BUILDER-19 R1 report). Keep the change if the Warlock lists do not do worse and no list loses more than 3 of 40; else stop (gate above). Put the table in the Execution log and the Outcome.

## Tests
New `GloryWorthTest`: `aiWorth` of a Goetic Warlock is 40 and of a model with a 1-Glory item is its ducats + 10; on a staged board an AI with one shot and equal odds against a Goetic Warlock and a cheaper model shoots the Warlock; the end-of-game ducat count of a game with a Warlock is unchanged (same as `cost`). `QuickMatchTest`, `SimTest`, `CourtTest` and the slow classes before delivering.

Commit: `SIM: SIM-30 the AI counts 10 ducats per Glory Point`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
