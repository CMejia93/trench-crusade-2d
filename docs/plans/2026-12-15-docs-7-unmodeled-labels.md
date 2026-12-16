# DOCS-7: UNMODELED items whose info panel does not say "not simulated" (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 45-60 min (19 ids, each a quick code check and a label; DOCS-3, the same kind of work, took 34 min).

## State (3ba7847)
`NotSimulatedLabelsTest.unlabelledAllow` now holds **19** ids (the finding listed 22; SIM-12 cleared `mobile-grand-cannon`, `explosive-charges`, `iron-wall-kalkan`): masterwork-jezzail, knighthood, battlefield-title, sniper-scope, field-hospital, ducal-winged-armour, great-banner-of-new-antioch, resurrection-engine, salvage-golem, smokescreen, bestial-skin-cloak, cruel-helmet, lordship-of-this-world, piece-of-silver, regimental-kasik, trench-companion, petals-of-blood-roses, esaus-bargain, hallowed-anchorite.
A quick count of the quoted id in `engine/src/main/kotlin`: only `masterwork-jezzail` occurs (once). Others may still be applied through a tag, an ability name or a stat effect, so each needs its own look.

## Steps, per id
1. `python3 tools/data.py <id>` (tags, effects) and `tools/grep.sh -n -i "<name words>" -- engine/src/main/kotlin`.
2. Decide:
   - **Applied by the engine** (an effect, a tag the engine reads, or code): drop `UNMODELED` from its tags (script, round-trip) and drop it from `unlabelledAllow`.
   - **Campaign-only** (Knighthood, Battlefield Title, Field Hospital, Hallowed Anchorite and the like): keep UNMODELED, add "(not simulated)" to the rule name in `item-info.json` that the engine leaves out, and note "campaign" in its text if the text does not already say so. These also belong to BUILD-1's CAMPAIGN group: list them in BUILD-1's plan as an amendment line, no code.
   - **Battle rule not simulated:** add "(not simulated)" to that rule's name in `item-info.json`.
   Do not open the books for this: the label marks what the engine lacks, not a new rules reading. If an info text looks wrong against the item, write a 06 finding instead of fixing it here.
3. Remove each handled id from `unlabelledAllow`; the set should end empty (delete it and its exemption line in the test if so).
4. Update `docs/not-simulated-flags-v1.1.md` (one table row per id: applied / campaign / not simulated) and regenerate the calculator pages.

## Tests
`NotSimulatedLabelsTest`, `BuilderOptionsTest`, `ModelProfileTest`, then the quick suite (data change).

Commit: `Rules: DOCS-7 not-simulated labels for 19 UNMODELED items`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T15:45:20-05:00 | 2026-12-16T16:03:00-05:00 | 17m | 7ba861f | done; stale check: small drift |

Started 2026-12-16T15:45:20-05:00 · Resolved 2026-12-16T16:03:00-05:00 · Elapsed 17m · Active 17m

## Outcome (2026-12-16)
**Intent.** Every item the simulator does not apply says so in its info panel.

**Applied solution** (7ba861f). Masterwork Jezzail is applied by the engine and lost its UNMODELED tag; seven campaign items and ten battle items are labelled "(not simulated)", and Ducal Winged Armour only its Steadfast rule. `unlabelledAllow` is gone. Table in `docs/not-simulated-flags-v1.1.md`; calculator pages regenerated. Quick suite, app tests, slow classes (1795 engine tests, 0 failed) and the JS check green. As planned. No phone test.
