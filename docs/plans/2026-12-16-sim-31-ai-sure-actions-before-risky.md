# SIM-31: the AI takes sure ACTIONS before a Risky one (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-3 h (one scoring change in `pickAction`, a unit test, games across factions).
**Gate (conditional):** keep the change only if no list loses more than 3 of 40 games in step 4; otherwise stop and ask Christian (it changes how every faction plays), as SIM-24 does.
**Order:** before SIM-24 and BUILDER-22, so their measurements are taken with the corrected AI.

## The finding (BUILDER-21 thread)
`Ai.kt` `pickAction` (~309-631) scores every legal action and takes the highest. A Risky Dash is scored `pOk * (ground + charge set-up) * 0.85` (~609-615); a failure scores 0 for itself, but the score does not count what the failure throws away: a failed Risky roll ends the Activation, so a spell that cannot fail and was still to be cast is lost. Seen in `CourtSpellAiTest` set-ups with Uncaring Gluttony and Goetic Portal: the AI Dashes first, fails, and never casts.

## Design
Every Risky option pays an **opportunity cost**: `(1 - pOk) * forfeit`, where `forfeit` is the best score among the other legal actions that (a) cannot fail or end the Activation themselves, (b) are worth more than 0, and (c) would still be legal after the Risky one succeeds (so they are only lost on a failure). A sure action then wins whenever doing it first loses nothing, and the Risky one follows on the next pick. Apply it to the Risky options `pickAction` already prices with a pass chance: Dash (`dashNet`), Risky spells and specials (`chance(g, m, a)` < 1), climbs and jumps priced by `hazardCost`, RISKY weapons. Keep it in one helper (`forfeit(...)`) with one weight so it can be tuned. `pickAction` already has a narrower cousin: `sureBest` (~324-329, the attack that gains most from a sure roll, used to time Charm of Acedia); reuse its lazy, computed-once style.

## Steps
1. Read `pickAction` with `codemap`; list which branches score a Risky option and how each gets its pass chance. Note where `act.taken` / actions left limit what follows (an action that uses the last ACTION of the Activation forfeits nothing).
2. Compute the candidate scores once (the loop already does); then, for each Risky option, subtract `(1 - pOk) * forfeit` as above. Avoid a second full scoring pass where the scores are already in hand (watch the quick suite's run time).
3. Unit test on the `CourtSpellAiTest` set-ups: with Uncaring Gluttony (or Goetic Portal) castable and a Risky Dash that scores higher on its own, the AI casts first, then Dashes. A case where the sure action is worth nothing still Dashes.
4. **Measure.** 40 games each, seed 11, before and after: two templates of every faction (one elite, one horde) against the New Antioch horde of their category (BUILDER-19 R1 report). Keep it if no list loses more than 3 of 40 (gate above). Table in the Execution log and Outcome.

## Tests
The unit test above (`AiSureFirstTest` or a new case in `CourtSpellAiTest`); `QuickMatchTest`, `SimTest`, `FullGameStressTest` and the slow classes before delivering.

Commits: `SIM: SIM-31 the AI weighs what a failed Risky roll throws away` (and `Docs: SIM-31 measurements` if the gate stops it).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
