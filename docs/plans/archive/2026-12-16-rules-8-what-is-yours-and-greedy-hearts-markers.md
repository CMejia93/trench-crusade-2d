# RULES-8: What is Yours is Mine and Greedy Hearts take every kind of marker the book lists, chosen by the player (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-3 h (engine choice hooks for two spells, AI values, one prompt in the app with EN/ES text, tests). Runs after RULES-9 (same functions, different branches; ordered, not locked).

## The rules (checked, Court compendium)
- **What is Yours is Mine** (p.29, Envy, Spell Cost 1-3): "you can remove an equal number of BLOOD MARKERS, BLESSING MARKERS OR SIN MARKERS (in any combination) from a model in the spellcaster's Line of Sight (friend or foe) and place it next to the spellcaster." The number is the Cost paid.
- **Greedy Hearts** (p.21, Greed, Spell Cost 1): "you may remove up to 6 BLOOD MARKERS, BLESSING MARKERS, INFECTION MARKERS or SIN MARKERS (in any combination) from models (friend or foe) within 3" of the spellcaster that are **above** the Weregild Threshold, and place an equal number of each marker removed next to the spellcaster." The Threshold table is on p.21 (Turn 1: 100, 2: 80, 3: 60, 4+: 40 ducats). Avaritian Audit on the same page says "worth the Weregild Threshold or more" for its own Sin rule; the spell's own word "above" governs the spell (01: a model's or item's own rule wins).

## What the engine does (3de5fee)
- `GameSpecials.kt` `castOptions` (~811): What is Yours is Mine only targets models with Blood Markers; `doCast` (~974) moves `min(cost, t.blood)` Blood Markers. Blessing and Sin Markers are never taken, so it cannot steal an enemy's Blessings or Sin, its best use.
- `greedyTakes` (~862-873) lists (model, kind) for Blessing from anyone and Sin while the caster is DEMONIC, from models whose value is `>=` the threshold (`v < threshold` skips), Blood and Infection never; `doCast` (~908-918) takes up to 6 in that order with no choice for the player.
- AI values: `Ai.kt` ~343-359 (Greedy Hearts: Blessing changes hands, enemy Sin counts; What is Yours is Mine: only Blood off a dearer friend).
- The player prompt pattern to copy: Raining Blood (`Player.rainingBlood` in `GameState.kt` ~297 with the AI's pick as `suggested`; `InteractiveSession` ~1301 asks `Prompt.RainingBloodTargets` and validates the answer; the app shows it in `Sidebar.kt` `AltarPrompts` ~514 and ~1368).

## Steps
1. **One marker-take type.** `data class MarkerTake(val modelId: Int, val kind: MarkerKind, val n: Int)` (kinds BLOOD, BLESSING, INFECTION, SIN). A pure `legalTakes(...)` check: totals, per-model availability, the caster's cap of 6 per kind where the engine already caps.
2. **What is Yours is Mine.** `castOptions`: any model in Line of Sight (friend or foe) with at least one Blood, Blessing or Sin Marker, for each cost the pool allows. After paying, ask `choosers[m.side]?.markerTakes(this, m, spell, limit = cost, candidates, suggested)`; the default (no chooser, or the AI) is the AI's pick. Take `min(cost, what the target has)` in total, in the chosen mix.
3. **Greedy Hearts.** Candidates: models within 3" whose worth is strictly above the threshold (`thresholdFor` for enemies, `weregildThreshold()` for friends, as now), all four kinds. The same chooser with `limit = 6` across several models. Fix the `>=` to `>`.
4. **AI values** (one function, `markerTakeWorth(kind, from, to)`): taking an enemy's Blessing (it loses one, the caster gains one) and an enemy's Sin (spell fuel for a DEMONIC caster, or denying it) are good; taking Blood or Infection off a friend that is worth more than the caster is good; never put Blood or Infection on the caster from an enemy. `suggested` is the best set up to the limit; the spell's score in `pickAction` is the worth of that set (replace the two branches at ~343-359 with it). Keep `greedyTakes` (or its replacement) as the source for the area preview (`GamePreviews.kt` ~268, ~325).
5. **Session and app.** `InteractiveSession`: a `Prompt.MarkerTakes(caster, spell, limit, candidates with their markers, suggested)` behind the same `blessingPrompts` switch as Raining Blood, validated with `legalTakes`. App: a list of the candidate models, a −/+ per kind they hold, a counter "n of limit", OK pre-filled with the suggestion, in `AltarPrompts` like Raining Blood. Every label through `Tr.t` with EN and ES text (APP-64; `I18nCatalogTest`, `NoHardcodedUiTextTest`). Marker names follow the glossary (`docs/i18n-glossary-es.md` 2b).
6. Log one line per model and kind taken (existing key `log.specials.takes_marker_s_from`, kind name translated).

## Tests
New `MarkerTheftSpellsTest` (Court p.29, p.21): What is Yours is Mine at Cost 3 takes 2 Blessing + 1 Sin from an enemy when chosen; takes only what the target has; the AI takes an enemy's Blessing Markers. Greedy Hearts takes up to 6 in any mix from several models, Blood and Infection included; a model exactly at the Threshold is not a candidate, one above it is; a chooser answer above 6 or above availability is refused. `CourtSpellAiTest`, `CourtTest`, `CourtSinTest` stay green; app compile and app tests (the prompt). Quick suite and slow classes before delivering.

Commit: `RULES: RULES-8 What is Yours is Mine and Greedy Hearts take any listed marker, player's choice (Court p.29, p.21)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code) | 2026-12-18T16:34:04+00:00 | 2026-12-18T17:16:00+00:00 | 42m | 469cf8f, PR 41 | done; stale check: small drift |
| 2 (cloud, Claude Code) | 2026-12-18T17:17:00+00:00 | 2026-12-18T17:20:00+00:00 | 3m | PR 41 | fix: CI 50347006177 (NoHardcodedUiTextTest: rule names now go through ruleName in the helper) |

Started 2026-12-18T16:34:04+00:00 · Resolved 2026-12-18T17:20:00+00:00 · Elapsed 46m · Active 45m

## Outcome (2026-12-18)
- **Intent:** What is Yours is Mine (Court p.29) and Greedy Hearts (p.21) took only some of the markers their text lists and gave the player no say; Greedy Hearts also counted models exactly at the Weregild Threshold. Both now take every listed kind, in the mix the player picks.
- **Applied solution** (469cf8f, PR 41): new `sim/MarkerTheft.kt` with `MarkerKind`, `MarkerTake`, `theftKinds`, `theftLimit`, `theftCandidates` (Greedy Hearts: within 3", value strictly `>` the Threshold, `thresholdFor` for enemies), `legalTakes`, `markerTakeWorth`, `suggestTakes` and `stealMarkers` (called from `doCast` for both spells). What is Yours is Mine is offered against any model in Line of Sight with a Blood, Blessing or Sin Marker it can take. The caster's side answers `BloodChooser.markerTakes` (the AI's pick is the default and replaces an illegal answer); `InteractiveSession` asks `Prompt.MarkerTakes` behind the `blessingPrompts` switch, with the most that can be taken per model and kind; the app shows it in `AltarPrompts` (a -/+ per model and kind, "n of limit", the AI's pick filled in), with EN and ES text. The AI scores both spells with the worth of its own pick (replacing the two branches in `Ai.kt`); What is Yours is Mine is still cast only at a Cost it fills. The Greedy Hearts area preview reads `theftCandidates`; `greedyTakes` is gone. Log lines name the marker kind translated (`card.specials.marker_kind_*`).
- **Differences from the plan:** markers taken past what the caster can hold are removed and not placed (6 per kind; Sin Markers only on a model that can hold them, DEMONIC or Vetiti Voluptas, as `spellUnits` counts them; no Blood on Berserker or Wrath of God) instead of not being taken: the spells say "remove ... and place", and removing an enemy's Blessing or Sin is the point. Blood Markers cannot be taken off a friend under a marker lock (GOLEM, Disturbing Presence: the side cannot remove them). The book quotes were taken from the plan: `rules/` was not reachable from this cloud thread (no PC link), so p.21 and p.29 were not re-read.
- **Tests:** new `MarkerTheftSpellsTest` (8 tests: Cost 3 takes 2 Blessing + 1 Sin when chosen; offered at friend or foe in sight; takes only what the target has and refuses a larger answer; the AI takes an enemy's Blessing Markers; Greedy Hearts takes 6 in a mix of Blood, Infection and Blessing from two models; refuses more than 6 or more than a model has; a model exactly at the Threshold is not a candidate, one above is; the AI never takes an enemy's Blood or Infection). `BlessingAssaultTest` updated for "above". The prompt-answering `when`s of seven session tests got the new prompt. Quick suite (1,698 tests) and the slow classes passed in the cloud workspace; the app compile and app tests ran in CI only (no Android SDK here).
- **Left out:** nothing.
- **Phone test:** none.
