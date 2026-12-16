# BUILDER-21: the AI values the nine Court spells it never casts (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-3 h over two sessions (nine AI valuations, each checked in games; the finding was tagged [CODE], but nine spells with measurements is more than an hour). SIM-15, with a similar amount of AI scoring, took 29 min active per batch.

## What is there (3ba7847)
- The spells are legal and cast for a human: `GameSpecials.kt` ~803-843 lists their `Action.Cast` options, ~17-20 their costs, ~42-60 their texts. None of the nine ids occurs in `Ai.kt`, whose `Action.Cast` `when (a.spell)` (~266-300) has no branch for them, so they fall to the default (not taken).
- `TemplateSynergyTest` exempts `court-greed-800-horde-audited-host` from the Sin-spent check because its bought spell is Raining Blood (comment ~41-43). R5 saw 3 of 289 Sin spent over 20 games in that list.

## Values (one branch each in that `when`, in the style of the existing ones; read each spell's rule text with `data.py` first)
| Spell | Sin | What to weigh (start here, tune by games) |
|---|---|---|
| raining-blood | per enemy | `markerWorth` of each enemy given a Blood Marker (the cmd lists them), times `p.aggression`; only enemies within 18" (the option builder's filter) |
| greedy-hearts | | sum of `markerWorth` of the markers taken (`greedyTakes(m)`), as `exquisite-pain` does |
| what-is-yours-is-mine | | the target's Blood Markers moved: their worth on the target lost plus on the receiver gained |
| charm-of-acedia | 1 | the next Success Roll automatic: worth it when the caster or a friend about to act has an attack with a low hit chance (1 - p(hit)) x that attack's value; else skip |
| coveted-position | 2 | swapping places with a model within 12": the gain in the caster's best attack or objective value at the new place minus at the old (reuse the move-scoring of `plans`) |
| uncaring-gluttony | 2 | an unactivated enemy loses a piece of gear (cmd = its rule): the gear's cost (`g.data` price) x 0.1 for weapons it would use this Turn, armour by `injuryValue` change |
| call-of-the-flesh | 2 | read the rule; value the effect the same way as the closest existing branch |
| left-hand-path | 2 | an extra move after a Move or Dash (not a Charge): the best reachable cell's move score minus the current one, as `moveScores` does |
| goetic-portal | var | travel to a portal (and a model taken along): the move-score gain at the destination; skip when under 1.0 |

Each branch: `continue` when it gains nothing, so a useless cast never beats End.

## Steps
1. Session 1: raining-blood, greedy-hearts, what-is-yours-is-mine, charm-of-acedia (the four on Greed and Sloth templates). Run `TemplateSynergyTest` and the Court classes. Remove the `court-greed-800-horde-audited-host` exemption and confirm it passes (Sin spent at least the test's minimum).
2. Session 2: the other five. Add a test per spell that the AI casts it in a staged position where it is clearly good, and not where it is useless (`CourtSpellAiTest`, one small `Board` each, `ScriptedRng`).
3. Measure: 40 games of each affected template against the New Antioch horde (seed 11, games 0-39, the R5 setup in `docs/template-review-v1.1.md`) before and after; put the wins table in the Outcome. A drop of more than 3 wins in any list means a value is too high: lower it and rerun that list.
4. `docs/template-review-v1.1.md`: update the Court rows the change moves.

## Tests
`CourtSpellAiTest` (new), `TemplateSynergyTest` without the exemption, `CourtTest`, `CourtSinTest` (slow), the quick suite and slow classes before delivering.

Commits: `SIM: BUILDER-21 AI casts Raining Blood, Greedy Hearts, What is Yours is Mine, Charm of Acedia`, then `SIM: BUILDER-21 AI casts the other five Court spells`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T06:26:38-05:00 | 2026-12-16T08:44:22-05:00 | 2h 17m | 2d391ef | done; stale check: small drift (texts moved to the catalog) |

Started 2026-12-16T06:26:38-05:00 · Resolved 2026-12-16T08:44:22-05:00 · Elapsed 2h 17m · Active 2h 17m (mostly games and tests)

## Outcome (2026-12-16): BUILDER-21
- **Intent:** the Court's AI casts the nine Goetic Spells it ignored, where they help, so the templates that buy them use them.
- **Applied solution (2d391ef):** one branch per spell in `HeuristicAi.pickAction`.
  - Raining Blood counts the markers it places. Its Blood Markers now stay on the enemies: by default the AI took Sin Markers instead (Mortal Suffering, or Avaritian Audit in Greed), which only gave the cost back. It also leaves enough Sin for the side's dearest other spell, an Oracle Beast Cloak or a Black Heart.
  - Charm of Acedia is cast before the attack that gains most from a certain Success Roll.
  - Coveted Position, Left-Hand Path and Goetic Portal try the new place, value it as a Move is valued, and put everyone back.
  - Call of the Flesh ends the Activation, so it is weighed only when nothing else is worth doing.
  - Uncaring Gluttony counts the Equipment's price (1 Glory as 10 ducats) and the protection lost. Greedy Hearts counts Blessing Markers, and Sin Markers only when an enemy loses them.
- **Rule fix on the way:** Charm of Acedia was lost on any ACTION, even a Move that rolls nothing; it now waits for the next Success Roll of the Activation (Court p.40).
- **Different from the plan:** What is Yours is Mine is never cast on an enemy. The plan counted its Blood Markers as a gain for the caster, but they are a weakness of whoever has them, so the AI only takes them off a dearer friend. One code commit instead of two, as both halves were tuned together.
- **Measured:** 40 games per list, the R5 setup, the 48 templates that have one of the spells or a Goetic Warlock: 1061 wins before, 1103 after, of 1920. Raining Blood first cost some lists wins (six lists fell by more than 3), which is why it now leaves Sin for other spells. After that only `court-gluttony-800-elite-indolent` fell by more than 3 (24 to 17); over 160 games it is level (89 to 87), so no value was lowered for it. Also over 160 games: `court-greed-900-horde-audited-host` 99 to 108, `court-sloth-700-elite-dreaming` 82 to 72 (within chance). Table in `docs/template-review-v1.1.md`.
- **Tests:** `CourtSpellAiTest` (each spell cast where it helps and kept where it does not, and the Charm of Acedia fix); `TemplateSynergyTest` has no exemption left (the Greed 800 horde spends 193 of 293 Sin Markers). Quick suite (again after the rebase) and the slow classes: 0 failed.
- **Left out:** RULES-8, RULES-9, SIM-30, SIM-31 (06). **Phone test:** none.
