# RULES-5: every faction checks that a Bayonet has a weapon with a Bayonet Lug (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: RULES (`roster/Roster.kt`).

## Today
- The Bayonet (`weapons.json`: `NEEDS:BAYONET LUG`, sold by NA, SULTANATE, TP, PROCESSION, HL, NAVAL, GRAIL armouries) needs another weapon
  with the BAYONET LUG keyword (Rulebook armoury rules).
- The check exists twice: in `antioch()` (`Roster.kt:~942`, New Antioch and its variants, Prussia included) and in `pilgrims()`
  (`Roster.kt:~694`, Trench Pilgrims, Procession, Heretic Legions, Naval Raiders, Black Grail; it also accepts `BAYONET LUG-<armoury>`
  tags for the Procession's Flamethrower).
- **`sultanate()` has no such check.** A Sultanate model can be saved with a Bayonet and a Jezzail (no lug). The Builder's `options`
  probably hides the Bayonet without a lugged gun (the `NEEDS:` path at `:782`), but `validate` does not refuse it, so an imported or older
  roster passes, and the engine is meant to be the single source of validation.
- Sultanate guns with BAYONET LUG in our data: Flamethrower, Shotgun, Musket. Without: Jezzail, Siege Jezzail, Masterwork Jezzail,
  Halberd-Gun, Alaybozan, Machine Gun, Sniper Rifle, Pistol, Flame Cannon, M.U.R.A.D. Bombard, Mobile Grand Cannon.

## Plan
1. **PDF check (10 min):** Sultanate armoury pages: does the Jezzail (or any Sultanate gun) print BAYONET LUG? Fix the data first if so.
2. Move the check out of the two faction functions into **one** place run for every faction: the per-model loop in `validate`
   (`Roster.kt:~517`), using the `pilgrims()` form (`"BAYONET LUG" in tags || "BAYONET LUG-$tag" in tags`, with `tag` the faction's armoury
   tag). Delete the two copies. Court has no Bayonet in its armoury, so it is unaffected (a borrowed Bayonet via Envy would now be checked too).
3. Same for the Builder: nothing to change if `options` already hides it; verify with the test below.

## Tests
- `BayonetLugTest`: Sultanate Janissary with Jezzail + Bayonet → error "a Bayonet needs a weapon with a Bayonet Lug"; with a Musket + Bayonet →
  fine; New Antioch and Trench Pilgrims cases still behave as before; Procession Flamethrower + Bayonet still fine; Envy Hell Knight with a
  borrowed Bayonet and no lugged gun → error. Cite the Rulebook armoury page for the Bayonet.
- `WarbandRulesTest`, `SultanateTest`, quick suite.

## Size
About 45 minutes. `[CODE]`.

## Proposed backlog change
- **RULES-5** [CODE]: one Bayonet Lug check for every faction in `validate`, Sultanate included; PDF check of Sultanate guns first:
  `docs/plans/archive/2026-12-13-rules-5-bayonet-lug.md`.

## Outcome (2026-12-13)
- **RULES-5.** Intent: one Bayonet Lug rule for every faction. Applied: a single Bayonet Lug check in validation, the Sultanate included. Commits: 45eab02. Left out: nothing. Phone test: none.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
