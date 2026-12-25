# BUILD-1: Quartermaster costs and the other campaign-only rules (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: BUILDER + RULES. Note: the backlog tags it BUILD-1 but it
is a campaign rule, not a build task. IDs are never renumbered (01), so it keeps BUILD-1; mark the campaign items with "(campaign)" in 06 instead of a new prefix.

## The item
Court p.6: a model that gains a Goetic Power in the Quartermaster Step (campaign) pays **+1 Glory per model**.
`PowerClass.quartermasterGlory` already holds it (GOETIC = 1, the others 0), with a KDoc saying "not charged yet".

## Why it cannot simply be charged today
The app has **no campaign mode**: a warband is built once at a threshold and played as one-off games. "The Quartermaster Step" (between
campaign games) does not exist, so there is nowhere to charge it. Charging it at warband creation would be wrong: Goetic Powers bought at
creation cost their printed price only.

## Other campaign-only rules waiting on the same thing (from 02 and the audits)
Tormentor Chains (Naval Raiders, 3 Glory, Limit 2; RULES-3), Castigator Battle Scar (Cavalcade), Hallowed Anchorite (Saint Methodius),
Specialist Force campaign parts (New Antioch), Pride/Greed campaign items, "can be bought again if lost" (Envious Eyes), RPG "once during a
campaign", Scars/Experience/Promotions in general, Glory bank (`glory-bank` is exported as 0 in `TrenchCompanionExport`).

## Plan: do not build piecemeal; scope a campaign mode first
1. **Now (30 min):** keep `quartermasterGlory` as data; add a test that pins the values per class (Court p.6: Goetic 1; others 0 per their
   books), so the data does not drift. Move the campaign-only notes into one backlog group "CAMPAIGN" (Tormentor Chains included).
2. **Later, a campaign-mode plan** (its own `[TEAM]` decision, probably several weeks): a `Campaign` save holding the warband between games
   (Glory bank, ducats, model experience, injuries/scars, losses), the post-game sequence of the Rulebook campaign chapter (Exploration,
   Quartermaster, Recruitment, Promotions…), and the Builder in "campaign" mode that charges Quartermaster costs. The Trench Companion
   export already has fields for the Glory bank: keep it compatible.
3. When the Quartermaster Step exists: `Rosters.quartermasterCost(data, before, after)` = Σ over new powers of
   `PowerClass.of(id).quartermasterGlory` per model; the Quartermaster screen shows and charges it.

## Size
Step 1: 30 min, `[CODE]`. Step 2: a separate planning conversation (`[TEAM]`). Step 3: part of the campaign work.

## Proposed backlog change
- **BUILD-1** [TEAM] (keeps its ID; campaign items marked "(campaign)" in 06): no campaign mode exists, so the Quartermaster +1 Glory cannot be charged yet; pin
  `quartermasterGlory` with a test now and gather all campaign-only rules under one CAMPAIGN group; decide whether to plan a campaign mode:
  `docs/plans/2026-12-13-build-1-campaign-costs.md`.

## Amendment (2026-12-16, DOCS-7)
DOCS-7 labelled these campaign-only items "(not simulated)"; they belong to the CAMPAIGN group: knighthood, battlefield-title, field-hospital, resurrection-engine, salvage-golem, esaus-bargain, hallowed-anchorite. No code.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Amendment (2026-12-25, BUILD-1)
Step 1 is done (`PowerClassTest` pins the Glory). Step 2 is now `2026-12-25-build-1-campaign-mode.md`, which holds the whole item: work from that file. The items listed here are in its phases C5 and C9.
