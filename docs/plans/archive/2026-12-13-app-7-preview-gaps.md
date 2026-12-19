# APP-7: what the attack preview still leaves out (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lanes: SIM (`sim/Areas.kt`, odds) then APP (draw it).
Inventory: `docs/odds-and-area-preview-v1.1.md` (commit120 result, "Still missing"). Checked again 2026-12-13 against 71a9dd9 (after the overnight run): SIM-10 and APP-6 are done (ee11a96, 1af346b): a human can now aim Rend the World, a Grenade Launcher or a Bombard at a point, with a preview of what it catches; G5 below is now only about choosing Raining Blood's targets and Rend the World's dice pairing.

## The gaps, one by one
| # | Gap | Why it matters | Approach | Size |
|---|---|---|---|---|
| G1 | **Scattered blast**: only the direct hit is previewed (Burning Inferno, Grenade Launcher, Satchel Charge, M.U.R.A.D. Bombard; SCATTER p.27: a miss moves 7-roll inches, the opponent picks the direction) | The real risk of a miss (friends caught, enemies still hit) is invisible | `scatterOdds(attack)`: for each model, P(hit) = P(direct hit) × in-blast + Σ over miss distances d (2D6-based "7-roll" distribution) × **worst case over directions the opponent can pick**: the opponent chooses, so show the opponent's best direction for them (catch the most of your models). Draw the miss ring (the band of possible landing points) dashed; list "If it misses, the opponent can drop it on: …" | 1 day |
| G2 | **AUTOMATIC later targets** (later attacks may switch to a model within 6") | Only the first target's odds show | The engine already picks; expose the pick order: `automaticPlan(attack) → List<(target, odds)>` and show each shot's target and chance as rows. Optional later: let the player choose (needs a prompt, like Raining Blood below) | 0.5 day |
| G3 | **Lance of Asmoday, New Sensations** (on a Critical, enemies within 2" of the target go Down) | Area not drawn | Add an `Area` with role `ON_CRITICAL` (2" from the target, enemies only) and P(Critical) as its chance; draw it with a lighter tint and "on a Critical" in the legend | 2 hours |
| G4 | **Slavemaster command with a BLAST weapon** | Attack shown, area not | `castArea` for the Slavemaster command calls `weaponArea` of the Yoke Fiend's weapon from the Fiend's spot | 2 hours |
| G5 | **Raining Blood / Rend the World**: the engine picks (nearest N enemies; the pairing of dice) and the player cannot choose | A human loses a real choice | Two choice screens, **both approved by Christian 2026-12-13**: Raining Blood: tap N enemies within 18" (the default selection is today's pick, so one tap confirms); Rend the World (the line is now aimed by the player, APP-6): assign the dice to the touched models, default as today. Engine hooks in the chooser like `evadeTo` | 1 day |
| G6 | **Table choices not in the headline chance** (Blessing Markers, Black Heart, Taedium Operandi; Blood Markers the opponent may spend) | The chance shown assumes none spent | Under the headline, one line per choice: "With 1 Blessing Marker: 71%", "If the opponent spends 2 Blood Markers: 48%". Uses the same resolver contexts the prompts already use (`SpendBlessingOnRoll` already computes `chances`). Headline stays "as is" | 0.5 day |

## Order
G3, G4 (quick, same pattern as existing areas) → G6 (helps every attack) → G2 → G1 (largest, needs the scatter distribution and the
opponent's choice) → G5 (both screens approved 2026-12-13).

## Tests (`AreaPreviewTest`, `OddsTest`)
- G1: a Grenade Launcher at a target with your model 3" behind: the miss band includes your model; P(your model hit) equals a hand-computed
  sum over the 7-roll distribution (opponent's best direction). Cite p.24, p.27.
- G2: Heavy Flamethrower with three enemies within 6": rows in the engine's pick order, chances equal the resolver's.
- G3/G4: the area contains exactly the models the resolver would affect (compare with a seeded resolve).
- G5: the prompt's default equals today's automatic pick; a different selection is honoured; the AI path unchanged.
- G6: "With 1 Blessing Marker" equals the chance the Blessing prompt shows for 1.

## Size
About 3.5-4 days in total, `[THREAD]`, can be split by gap.

## Proposed backlog change
- **APP-7** [THREAD]: six gaps with an order and approach (on-Critical area for New Sensations, Slavemaster BLAST area, alternative chances
  for table choices, AUTOMATIC shot rows, scatter odds with the opponent's best direction, and choice screens for Raining Blood / Rend the
  World, both approved 2026-12-13): `docs/plans/archive/2026-12-13-app-7-preview-gaps.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (APP-7)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:36:31-05:00 | 2026-12-15T05:04:13-05:00 | 28m | 63e01fe | done |

Started 2026-12-15T04:36:31-05:00 · Resolved 2026-12-15T05:04:13-05:00 · Elapsed 28m · Active 28m

## Outcome (2026-12-15): APP-7
- **Intent:** the two parts of the preview gaps that were left: the miss ring on the map (G1) and chance lines for Black Heart and Taedium Operandi (G6).
- **Applied solution (63e01fe):** while a BLAST shot is armed, the map shows with dashed rings where a miss could land, beside the ground a hit covers. The target card lists the chance with Black Heart (when the model holds a Sin Marker) and with Taedium Operandi, with the note that a miss then ends the Activation.
- **Tests:** `AreaPreviewGapsTest` (G6 rows); full run: 1661 engine tests (quick and slow) and the app tests, 0 failed.
- **Choices made while Christian was away:** the ring is drawn on the 2D map only; the 3D view keeps the text line. **Phone test:** none.
