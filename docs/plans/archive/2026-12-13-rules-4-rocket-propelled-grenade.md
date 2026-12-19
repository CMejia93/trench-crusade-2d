# RULES-4: is the Rocket-Propelled Grenade a Ranged Weapon for "no Ranged Weapons" models? (decided: Equipment everywhere)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: RULES. **Decided by Christian 2026-12-13: Option A, the RPG is Equipment everywhere.**

## The text
- **Rulebook p.73, Rocket-Propelled Grenade, Disposable Rocket:** "A Rocket-Propelled Grenade is **a piece of Equipment** that can be used
  once during a campaign **as a Ranged Weapon**." It sits in the Special Battlekit / Equipment part of the armoury (p.65-66 tables, 2 ☼,
  Limit 1-2 by faction).
- **Rulebook p.39:** "Unless noted otherwise a model can have any number of pieces of Equipment, but cannot have the same piece of Equipment
  more than once." The RPG uses **no hands** (`hands: 0` in our data).

## What the code does today
| Model | Restriction | RPG today |
|---|---|---|
| Court Sorcerer | "cannot have Ranged Weapons" (`Roster.kt:218`: refuses any `kind == RANGED`) | **refused** (the RPG is `kind: RANGED`) |
| Brazen Bull (Sultanate) | none on ranged | allowed |
| Takwin Homunculus | Weapons need Human Hands, Equipment needs the Seal of Solomon | treated as **Equipment** (`Roster.kt:803`: the Seal, not Human Hands) |
| Artillery Witch, Sea Hag (Heretics) | "cannot have Ranged Weapons or Grenades" (`Roster.kt:743`) | refused if offered (check: the Heretic armouries may not sell it at all) |
| Wrath of God (Procession) | no Ranged Weapons | depends on the armoury (check) |
So the code already reads the RPG **as Equipment** for the Takwin and **as a Ranged Weapon** for the Sorcerer. That inconsistency is the issue.

## Options
- **A. Equipment everywhere (chosen 2026-12-13).** It is "a piece of Equipment"; "used as a Ranged Weapon" describes how it is fired, not what it is
  for kit restrictions. A Sorcerer, Artillery Witch or Wrath of God model may carry one (if its armoury sells it); in play it is fired with a
  Shoot ACTION once. Matches p.73's first clause and our Takwin reading.
- **B. Ranged Weapon for "no Ranged Weapons" rules, Equipment for slot rules.** Keeps the Sorcerer refused; the Takwin stays on the Seal.
  Defensible ("used as a Ranged Weapon") but two readings of one item.
- **C. Ranged Weapon everywhere.** Then the Takwin would need Human Hands for it, contradicting "a piece of Equipment".
A FAQ or errata, if one exists, decides it; the Markdown copies of the books have none.

## Plan once decided (Option A)
1. A helper `Rosters.isRangedWeaponForKit(w)`: `w.kind == RANGED && "SPECIAL" !in w.tags` (the RPG is the only `SPECIAL` ranged item; check
   with `tools/data.py --tag SPECIAL`). Use it in the Sorcerer check (`:218`), the Artillery Witch / Sea Hag check (`:743`), Wrath of God
   (`:687`) and any other "no Ranged Weapons" rule (grep `cannot have Ranged`).
2. The simulator needs nothing: the RPG is already a shootable profile with RELOAD/CONSUMABLE.
3. `docs/builder-options-v1.1.md`: record the reading and the page.
Option B: only add a comment at `:218` and `:803` saying why the two differ, and a test that pins both.

## Tests
- `RocketPropelledGrenadeTest`: Option A: a Court Sorcerer with an RPG validates (Court limit 1); a Takwin with an RPG needs the Seal of
  Solomon, not Human Hands; a Sorcerer with a Pistol is still refused. Cite p.39 and p.73.
- `WarbandRulesTest`, quick suite.

## Size
30 min after the decision. `[CODE]`.

## Proposed backlog change
- **RULES-4** [CODE] (decided 2026-12-13: Equipment everywhere): `Rosters.isRangedWeaponForKit` excludes the RPG from every "no Ranged
  Weapons" rule (Sorcerer, Artillery Witch, Sea Hag, Wrath of God); Takwin stays on the Seal of Solomon:
  `docs/plans/archive/2026-12-13-rules-4-rocket-propelled-grenade.md`.

## Outcome (2026-12-13)
- **RULES-4.** Intent: the Rocket-Propelled Grenade counts as Equipment for every kit rule. Applied: tagged and validated as Equipment everywhere (hands, limits, Builder lists). Commits: f43e3be. Left out: nothing. Phone test: RULES-4.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
