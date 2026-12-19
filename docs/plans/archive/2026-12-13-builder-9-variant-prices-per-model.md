# BUILDER-9: variant price changes in each model's own price, not just the total (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: BUILDER (engine `roster/`, app `Builder.kt`, session).

## Today
- Variant prices: `Variant.kitCost` (Prussia Incendiary Grenade 15; Claymore Smiths Great Sword/Axe 7; others), `modelPrice` (per entry,
  `firstOnly` possible) and `coldSteel` (the first copy of each Melee Weapon at half price once for the whole warband).
  `Rosters.variantDelta` (`Roster.kt:~159`) adds them to the plain total; `Rosters.cost(data, r)` = plain + delta.
- `Rosters.marginalCost(data, variant, others, key)` (`Roster.kt:152`) already prices "one more of this model" with the variant, and the
  Builder uses it for the add buttons, presets and the editor header (`Builder.kt:150, 649, 680, 693`). **So the Builder may already be
  right in most places**; the backlog item predates those calls or refers to places that still use the plain price.
- Places that still use the **plain** price (`ModelDef` cost via `GameData.totalCost`):
  - In a game: `GameState.cost(m)` (`GameState.kt:514`) feeds `ModelView.cost` (the side panel and units list) **and the AI's valuations**
    (`Ai.kt:31, 113, 136, 180, …`).
  - Any scenario scoring or Morale rule that counts ducats (check `Scenario.kt` and the Morale code for `cost`).
  - The Builder's warband list rows, if they show `n × price` with `totalCost` rather than a share of the total (check `Builder.kt` around
    the rows: the add button uses marginal, the row label may not).

## Design
1. **Step 0 (30 min): list every price shown or used**, with screen/function and which price it uses; the PR description carries the table.
   Close the backlog item if all Builder places already use variant prices and only the game remains.
2. `Rosters.lineCosts(data, r): Map<String /*key*/, Int>`: each row's ducats, **summing exactly to `cost(r)`**: the plain cost × n, plus
   that row's share of `variantDelta` (kitCost and modelPrice per carried item and model; the Cold Steel discount given to the rows in list
   order, the same order the warband list shows). The Builder's rows show it; the add button keeps `marginalCost`.
3. **In a game:** a model's cost is what it cost in its warband: `Warband` gets `costs: List<Int>?` (from `lineCosts` / count, per model),
   and `GameState.cost(m)` uses it when present, else the plain cost. The AI's valuations then see a Prussia Incendiary at its real price.
   Cold Steel's per-warband discount is split per model by `lineCosts`, so a model's cost may be a half-ducat… round down and give the
   remainder to the first model (keep the sum exact).
4. If a scenario or Morale rule counts ducats (step 0), it uses the same `GameState.cost` and so follows automatically.

## Tests
- `LineCostsTest`: Prussia with 3 Incendiary Grenades → each carrying row costs 15 per grenade, rows sum to `cost(r)`; Claymore Smiths Great
  Sword/Axe at 7; Cold Steel: two models with the same Melee Weapon, only the first row discounted; `modelPrice.firstOnly`.
- `GameCostTest`: a Prussia model's `ModelView.cost` equals its row share; the AI's target value uses it.
- Quick suite; PC app compile.

## Size
Step 0: 30 min. Engine 0.5 day. App rows 1 hour. `[CODE]`.

## Proposed backlog change
- **BUILDER-9** [CODE]: audit every price shown/used first (the Builder may already use `marginalCost`); `Rosters.lineCosts` for rows that
  sum to the total; games carry each model's real cost (`Warband.costs`) for the side panel and the AI:
  `docs/plans/archive/2026-12-13-builder-9-variant-prices-per-model.md`.

## Outcome (2026-12-13)
- **BUILDER-9.** Intent: each model shows the price its variant really charges. Applied: variant prices folded into each model's own price in the Builder and the game. Commits: 966abfe. Left out: nothing. Phone test: BUILDER-9.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
