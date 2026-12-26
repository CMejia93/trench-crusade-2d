# BUILDER-33: Cold Steel takes nothing off a Mercenary's own weapon (plan)

Written against fbeaf927 (main, 2026-12-26, planning conversation). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], 30-40 min.
**Collisions checked (fbeaf927):** BUILDER-19 (gate R6): `templates.json`, another template line; its review names this template, no clash. RULES-37: `rules.json`, none. PRs and branches: none.

**The rule.** New Antioch p.18: "Halve the cost of a Melee Weapon the first time that is purchased". A Mercenary's Battlekit is INNATE (Rulebook p.26, MERCENARY) and is not purchased. A Mamluk Faris's Great Sword has no ducat cost, but `Roster.kt` takes 6 ducats off for it, since `mamluk-great-sword` lists 12 and no INNATE tag. The Scripture Guardian buys its Melee Weapons, so for it Cold Steel holds.

## Steps
1. **Failing tests first**, `LineCostsTest`, Kingdom of Alba: (a) a Lieutenant and a Mamluk Faris, each of its three loadouts: Cold Steel takes nothing for the Faris, `modelCosts` gives it 0; (b) a Faris with the Polearm and a Yeoman that buys one: the Yeoman's is the half-price one, in `cost` and in `modelCosts`; (c) a Scripture Guardian's first Sword/Axe is still half price.
2. `Roster.kt`: one private function, `coldSteelWeapons(data, d)`: the Melee Weapons [d] paid for: none for `fullyFixed(d)`, none of `d.fixed`, none tagged INNATE. `modelCosts` (~255) and `variantDelta` (~310) both use it, for the list of weapons and for who carries the first.
3. `CampaignRoster.kt` ~154: `maxOf(0, ...)` and its comment go. `Quartermaster.cold` looks only at kit that was bought and stays. `CampaignRosterTest`: the `cold` exception goes, so every template is compared.
4. **One template goes over its limit:** `na-alba-900-horde-highland-charge` costs 810 of 810 now and 816 after. Take the Trench Club from its Yeoman (keeps the Trench Knife) and from the Combat Engineer that has one (keeps the Shovel): 810 again. Worked out by script; check it with `TemplatesTest` and that its key stays valid. Edit `templates.json` by script, round-trip format.
5. Correct the sentence on Cold Steel in `docs/02-audit-status.md` (New Antioch, Known gaps) and `Variants.kt` (`notSimulated` of `alba`): since BUILDER-9 the discount is in the model's price. If the `"sim": false` flag of Cold Steel in `faction-rules.json` says only that, it goes too, with `NotSimulatedLabelsTest`.

**Tests:** `LineCostsTest`, `NaVariantTest`, `CampaignRosterTest`, `TemplatesTest`, `NotSimulatedLabelsTest`, `BuilderOptionsTest` (slow), `python tools/quicktest.py --run`.
Commit: `BUILDER: BUILDER-33 Cold Steel halves only what the warband buys (New Antioch p.18)`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-26T06:15:00-05:00 | 2026-12-26T06:42:00-05:00 | 27m | fb0e1f82 | done (Sonnet, tagged Sonnet) |

Started 2026-12-26T06:15:00-05:00 · Resolved 2026-12-26T06:42:00-05:00 · Elapsed 27m · Active 27m

## Outcome (2026-12-26)
- **Intent:** Cold Steel (Alba) halves only a Melee Weapon the warband buys (New Antioch p.18), not a Mercenary's own INNATE kit (Rulebook p.26).
- **Applied solution:** `Rosters.coldSteelWeapons` (`Roster.kt`), used by `modelCosts` and `variantDelta`; the campaign's "never below 0" is gone; Cold Steel is no longer flagged not simulated (`faction-rules.json`, the variant's `notSimulated`, 02). Tests: `LineCostsTest`, `CampaignRosterTest` (every template compared). Commit fb0e1f82.
- **Differs from the plan:** leaving out `d.fixed` also takes the discount off the Combat Medic's Misericordia (7 ducats, never bought), which the plan's sum missed: `na-alba-900-horde-highland-charge` came to 817 of 810. Besides the two Trench Clubs, the Sniper Priest and one Shock Trooper lost their Dum-Dum Bullets: 807 of 810.
- **Left out:** nothing. **Phone test:** none.
