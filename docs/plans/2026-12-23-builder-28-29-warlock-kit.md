# BUILDER-28, BUILDER-29: a Goetic Warlock carries only its own Battlekit, and Greed's may take its Goetic Power (plan)

Written against f5a33b00f (main, 2026-12-23, the planner). No code changed or run.

**Lane, model, size:** one thread, BUILDER-28 first, a commit each. BUILDER-28 [CODE] [Sonnet], 45 min: the nightly "Slow tests" (04:00 Lima) is red until it is in. BUILDER-29 [CODE] [Sonnet], 45 min.
**Collisions checked (f5a33b00f):** BUILDER-19 (03): its R6 is Christian's review of the same lists, `docs/template-review-v1.1.md`; four of them change here, note it there. No unmerged branch touches `Roster.kt`, `templates.json`, `TemplatesTest`, `TemplateWorkbench` or `BuilderOptionsTest`. No open finding in 06 does.

## The rule
Mercenaries p.5: a Mercenary's Battlekit is INNATE and it cannot have any other. Court p.20 says the same of the first Warlock of the Golden Seat of Greed, which also may have 1 more Goetic Power.

## What is wrong
- **Four lists, not one.** The slow test stops at the first. All come from dcc0397d (BUILDER-25), which moved a gun to the best shot of the list:

| Template | Has | Change |
|---|---|---|
| `court-envy-800-horde-covetous-host` | `goetic-warlock+blunderbuss` | `goetic-warlock`; one `wretched+incendiary-grenade` becomes `wretched+blunderbuss+incendiary-grenade` |
| `court-greed-800-horde-audited-host` | `goetic-warlock+shotgun` | `goetic-warlock`; the bare `wretched` becomes `wretched+shotgun` |
| `court-lust-800-horde-pleasure-host` | `goetic-warlock+shotgun` | the same |
| `court-wrath-900-horde-fire-swarm` | `goetic-warlock+shotgun` | the same |

  The gun stays in the list, so the cost does not change. The Wretched carried these guns before dcc0397d.
- **Nothing refuses it.** `Rosters.validate` skips every model that is `fullyFixed` (`Roster.kt` ~700, ~711, ~797), so an imported or saved list with an armed Warlock is legal too, and `TemplatesTest` (quick) stays green. The Builder itself never offers the gun (`options` returns nothing).
- **The check from BUILDER-25 asks for it:** `misplacedGuns` (`TemplateWorkbench.kt`) relies on `validate` to say who may take a gun.

## BUILDER-28: steps
1. **Failing tests first (quick suite).** In `BuilderOptionsTest`: `validate` gives an error for `goetic-warlock+blunderbuss` (Envy), `goetic-warlock+shotgun` (Greed) and `goetic-warlock-legions+shotgun`, and none for the three bare entries, for a Mamluk Faris of each loadout, nor for a Warlock in a variant that grants abilities to all (`"*"`, Greed).
2. **`Rosters.validate`:** next to the Scripture Guardian's check (~674, outside the variant's block), for each distinct entry that is `fullyFixed`: any weapon or gear not in `data.models.getValue(d.id)` is an error, with the text that exists, `roster.cannot_have_any_other_battlekit_3`. Not for abilities: variants grant them. Pieces taken off with `~` are an error too if the Builder can never make such a key; look at `bareKey` first.
3. Run `TemplatesTest`: it must now name exactly the four lists. A fifth is a list to mend the same way.
4. **`templates.json`:** the table above. `misplacedGuns` needs no change, because its hand-over now brings an error. If it still names one of the four, give the gun to the model it names, never to a Mercenary.
5. Run `BuilderOptionsTest` whole, its slow test included (several minutes), and `TemplatesTest`.

**Docs:** the four lines in `docs/template-review-v1.1.md`, with "not measured again": the same guns on the models that had them before.
Commit: `BUILDER: BUILDER-28 a Mercenary carries only its own Battlekit`. **Phone test:** none. After the push, look at the next "Slow tests" run.

## BUILDER-29: steps
Greed's `extraSlots` gives the Warlock its slot, but `Rosters.options` returns nothing for a `fullyFixed` model, so the Builder can never fill it.
1. **Failing test first,** in `BuilderOptionsTest`: in Greed, a `goetic-warlock` is offered the Goetic Powers an ELITE of THE COURT may buy, and no weapon, gear or other ability; after one, no second. In any other variant, and for the Legions' and Naval Warlocks, `options` stays empty.
2. **`Rosters.options`:** for a `fullyFixed` model whose variant gives it `extraSlots`, go on with only the candidates for which `PowerClass.boughtGoetic` is true. `validate` counts the slots already (~690); check that its `WHO:` test sees the Warlock as ELITE there, which the entry's own Keywords do not say, and lift it for this case alone.
3. Only the **first** Warlock has the slot (Court p.20): `validate` refuses the power on both of two Warlocks. The text is new, in English and Spanish.
4. The Builder's model screen shows the powers and still says the kit is INNATE (`Loadout.summary`). In a match the power works: one test that the ACTION or effect of one bought power is there for the Warlock.

**Docs:** the Greed line of the Court audit, if it lists the slot as missing.
Commit: `BUILDER: BUILDER-29 Greed's Warlock takes its extra Goetic Power`. **Phone test:** one line in 07: Builder, Court, Greed, add a Goetic Warlock: it offers Goetic Powers and no weapons.

## Execution log (BUILDER-28)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (BUILDER-29)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
