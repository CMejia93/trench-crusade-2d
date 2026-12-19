# BUILDER-7: show kit that is blocked for now (greyed, with the reason), and an engine "repair to this variant" (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: BUILDER (engine `roster/`, app `Builder.kt`).
Backlog marked it `[TEAM]` (design). **Design approved by Christian 2026-12-13.**

## Today
- `Rosters.options(data, r, key)` (`Roster.kt:325`) returns a `KitOption(id, has, allowed, reason)` for every candidate: `allowed = false`
  with `reason = "not in the <faction> lists"` for items the entry can never take, and `allowed = false` with the **first new validation
  error** as `reason` for items blocked by what the model or warband already has (a Bayonet without a lugged gun, a second HEAVY weapon, a
  Limit reached, the Great Sword hidden by a Great Hammer).
- The Builder hides every `allowed = false` option, so an item blocked "for now" vanishes and reappears as kit changes ("where did the
  Bayonet go?").
- When the warband's variant changes, the Builder repairs each model with its own rules: `variantKitOk` / `variantKitOkAll`
  (`Builder.kt:95-111`) and the token filter at `Builder.kt:~567` (another variant's items, the new variant's `forbiddenKit`, `~x` removals).
  That is the last rule logic left in the app.

## Design
### 1. Two kinds of "no" in `KitOption`
Add `val kind: Block` with `NEVER` (not in the lists, another variant's item, forbidden by the variant) and `NOW` (a validation error
caused by the current kit or the rest of the warband). `options` already knows which branch it is in; set the field there. No change to
`allowed`/`reason`.

### 2. Builder shows `NOW` items greyed
- Each kit section lists `NOW` items after the allowed ones, greyed, with a lock icon and the reason on one line under the name (12 sp,
  `P.ash`): "Needs a weapon with a Bayonet Lug", "Limit 2 reached in the warband", "Only one HEAVY weapon".
- Tapping a greyed item shows the full reason in a snackbar; it never ticks it.
- `NEVER` items stay hidden, as today.
- A switch at the top of the editor, "Show unavailable kit" (on by default; remembered), for players who prefer today's short list.
  Default on.

### 3. `Rosters.repairForVariant(data, r, newVariant): Repair`
```kotlin
data class Repair(val roster: Roster, val removed: List<Pair<String /*model key*/, String /*item id*/>>, val dropped: List<String> /*whole models*/)
```
- Moves the logic of `variantKitOk` + the `Builder.kt:567` filter into the engine: drop another variant's items and the new variant's
  `forbiddenKit`, drop `aura-*` tokens of the old variant, keep `~x` removals unless the new variant's `forbiddenKit` contains `x`, drop
  models the new variant forbids (`forbidden`) and those over a new `max`.
- Also: `Rosters.presetFits(data, variant, key)` for the preset filter (`Builder.kt:686`), replacing `variantKitOkAll`.
- The Builder calls them and shows the list of removals in a dialog ("Changing to Free State of Prussia removes: Trench Cleric; Martyrdom
  Pills from 2 Yeomen") with Cancel / Change. Today the repair is silent.
- Delete `variantKitOk`, `variantKitOkAll` and `variantAllows` from the app afterwards (check `variantAllows` callers first).

## Tests
- `KitOptionKindTest`: a Bayonet without a lugged gun is `NOW` with the Bayonet Lug reason; an item of another faction is `NEVER`; a Limit
  reached in the warband is `NOW`; a Sloth item on an Envy warband is `NEVER`.
- `VariantRepairTest`: New Antioch → Prussia drops the Trench Cleric and Martyrdom Pills and keeps Shock Troopers; Prussia → Éire removes the
  Incendiary price change effects (price only) and keeps legal kit; an `~x` removal survives; a preset with another variant's item is refused by
  `presetFits`. The repaired roster always validates with no `NEVER` items left.
- PC app compile; phone check of the greyed list and the change-variant dialog.

## Size
Engine 0.5 day; Builder 0.5 day. `[CODE]` (two sessions) once the design is agreed.

## Proposed backlog change
- **BUILDER-7** [CODE] (design approved 2026-12-13): `KitOption.kind` (NEVER / NOW), greyed blocked-for-now kit with its reason in the editor, "Show
  unavailable kit" switch; `Rosters.repairForVariant` + `presetFits` replace the app's `variantKitOk*` with a removals dialog:
  `docs/plans/archive/2026-12-13-builder-7-greyed-kit-and-variant-repair.md`.

## Outcome (2026-12-13)
- **BUILDER-7.** Intent: you see why kit is blocked instead of it vanishing. Applied: blocked-for-now kit is listed greyed with its reason; the variant repair moved into the engine. Commits: 4622b20. Left out: nothing. Phone test: BUILDER-7.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
