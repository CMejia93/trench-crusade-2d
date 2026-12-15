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
