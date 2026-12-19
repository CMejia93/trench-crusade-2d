# RULES-16: a weapon loaded with Incendiary Ammunition has FIRE for every rule (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. Rules work across three checks plus the odds preview. About 20-30 min. Compare RULES-13 (Incendiary Ammunition lasting the whole game: 11 min Active) and RULES-10 (6 min).

## The finding
`GameAttacks.kt` adds Incendiary Ammunition's FIRE in only one place: the extra Blood Marker loop (~892, `val incendiary = ...`). Three other rules look only at the weapon's own tags, so they miss FIRE when it comes from the ammunition:
- **Undead Fortitude** (`attackContext` ~191: `"FIRE" !in w.tags`). A Corpse Guard or Grail Thrall still gets -1 INJURY DICE against an incendiary rifle. This also feeds every odds preview, because previews call `attackContext` with the bare weapon.
- **`elementalGuard`** (call at ~750: `"FIRE" in w.tags || a.element == "FIRE"`). This misses Alchemist Armour, Fire Shield and Elemental Resistance.
- **Exterminans Omnium** (~828). A DEMONIC model of an Iron Curule of Wrath warband firing incendiary rounds gets no Sin Marker. The Court armoury sells the ammunition, and the Wrath variant does not forbid it (`Variants.kt` ~355).

## The rules (checked)
- **Rulebook p.24, AMMUNITION (KEYWORD):** "When the model is deployed, say which Ranged Weapon the Battlekit will be used for. It gains the (KEYWORD) until the end of the game." **Incendiary Ammunition** (p.40) is "AMMUNITION (FIRE), CONSUMABLE". So the weapon itself has FIRE for every rule.
- **Undead Fortitude** (Black Grail p.12 Corpse Guard, p.13 Grail Thrall): "-1 INJURY DICE ... unless the attack has the FIRE Keyword."
- **Exterminans Omnium** (Court p.37): "When an Injury Roll for an enemy model is caused by an attack with the FIRE Keyword and made by a friendly model with the DEMONIC Keyword, place 1 SIN MARKER next to the attacking model."

## Design
The fix is in one place, as Apollyon's Ember's Undying Fire already does (~613). Add `GameState.carried(a, w): WeaponDef`, the weapon as model `a` carries it, in `GameAttacks.kt`:
- a Melee Weapon of a model with Apollyon's Ember gets + FIRE (moved from `resolveAttackCore`);
- a Ranged Weapon that a piece of the model's gear tagged `INCENDIARY` is bound to (`a.def.ammoOn[gear.id] == w.id`) gets + FIRE.

Call it at the start of `attackContext` (so previews, the AI and Undead Fortitude see FIRE) and in `resolveAttackCore` in place of today's Ember line. After that, `w.tags` holds FIRE everywhere downstream, so the `incendiary` special case in the Blood Marker loop (~892) is no longer needed. Remove it. Leave every other `w.tags` check alone. A weapon that already has FIRE is returned unchanged (p.24: the ammunition cannot go on a FIRE weapon anyway).

## Steps
1. **Failing tests first**, in the class that holds RULES-13's test (grep `RULES-13` under `engine/src/test`), or in a new `IncendiaryFireTest`:
   - a Grail Thrall hit by a rifle with Incendiary Ammunition has no "Undead Fortitude (no FIRE)" part in the attack's injury parts, and the same holds in `attackContext` (the preview);
   - a target with a Fire Shield gets "Fire Shield (Flame Repellent)" -1 against that rifle;
   - an Iron Curule of Wrath DEMONIC model with an incendiary ranged weapon whose attack causes an Injury Roll on an enemy gains 1 Sin Marker;
   - RULES-13's own test (the extra Blood Marker after the first Shoot ACTION) stays green.
   Cite each page in the test.
2. Add `carried` and call it in both places. Remove the `incendiary` special case. Update the comments to cite p.24.
3. `python tools/quicktest.py --run`. Of the slow classes, `CourtSinTest` (Sin Markers) and `CourtTest`.

Commit: `RULES: RULES-16 Incendiary Ammunition's FIRE counts for Undead Fortitude, elemental guards and Exterminans Omnium (Rulebook p.24)`.

## Phone test
None.

## Amendment (2026-12-19, RULES-16)
Model tag [Opus] to [Sonnet] before the first session (Christian, 2026-12-19: a rules fix whose plan holds the book reading runs on Sonnet; 01, "IDs and tags"). The 03 entry says so too. If a step turns out harder than written, run it on Opus and note `done (Opus, tagged Sonnet)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T15:05:14-05:00 | 2026-12-19T15:15:58-05:00 | 11m | 2b4a3f2 | done |

Started 2026-12-19T15:05:14-05:00 · Resolved 2026-12-19T15:15:58-05:00 · Elapsed 11m · Active 11m

## Outcome (2026-12-19)
**Intent.** A weapon loaded with Incendiary Ammunition has FIRE for every rule, not only for the extra Blood Marker (Rulebook p.24, p.40).

**Applied solution.** `GameState.carried(a, w)` in `GameAttacks.kt` returns the weapon as the model carries it: a Melee Weapon of a model with Apollyon's Ember, or a Ranged Weapon bound to `INCENDIARY` ammunition by `ammoOn`, gains FIRE. `attackContext` (so previews, the AI and Undead Fortitude) and `resolveAttackCore` call it; the `incendiary` special case in the Blood Marker loop is gone, and Apollyon's Ember's own copy of the rule moved into `carried`. New `IncendiaryFireTest` (3 tests): no Undead Fortitude -1 against an incendiary arquebus (attack and preview), a Fire Shield's Flame Repellent applies, and a DEMONIC shooter of an Iron Curule of Wrath warband gains a Sin Marker (Exterminans Omnium). RULES-13's test stays green. Quick suite 1,805 passed; slow `CourtSinTest` and `CourtTest` passed (57). Commit 2b4a3f2 (PR 95). The `attackContext` weapon parameter is now named `weapon`; no caller used the name.

**Left out.** Nothing. **Phone test.** None.

