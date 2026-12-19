# RULES-15: Burning Inferno can be aimed at a point (plan)

Written against commit e759dab (2026-12-18, Claude Code project, planning conversation). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2.5 to 3.5 h in two phases (engine and AI; then app and docs). Opus: it reads the books, touches the resolver and the AI, and shares the point-attack code with the Grenade Launcher, the Bombard and the Infernal Bomb.

## The finding (06, from the APP-54 phone check step 8, Christian 2026-12-18)
Burning Inferno (the Sorcerer's innate Goetic Spell, and a Hell Knight Pledged to Moloch's, Court p.11 and p.31) is offered only as a cast on an enemy model: `castOptions` (`GameSpecials.kt` ~818) lists one `Action.Cast("burning-inferno", enemy.id, cost)` per visible enemy within 36", and `pointBlast()` (`GamePreviews.kt:152`) leaves it out with `w.id != INFERNO_ATTACK`. So the app shows no "◎ at a point" entry and no 👁 Eye view for it, and the AI never aims it between enemies. Christian: "burning inferno should be able to point target accordingly to the rules".

## The rules (checked in the V1.1 text, 2026-12-18)
- **Court p.11, Burning Inferno:** "You must take a Cast Spell ACTION with the spellcaster in order for it to cast this spell. If you do so, the spellcaster can make a Ranged Attack with a Range of 36". The attack has the following Keywords depending on the number of SIN MARKERS that were paid": 1: BLAST 1", FIRE, SCATTER; 2: ARMOUR PIERCING, BLAST 2", FIRE, SCATTER; 3: ARMOUR PIERCING, BLAST 3", FIRE, SCATTER, and "if the Success Roll for a Ranged Attack with a Burning Inferno that **targets an enemy model** and had 3 SIN MARKERS paid to cast it is a Success or a Critical Success, or if the attack is a Failure and **the target point scatters** onto a model's base, apply the effect of the IGNORE ARMOUR Keyword to the Injury Roll for that model."
- **Rulebook p.24, BLAST X":** "When you make an attack with the Weapon, you must pick a target for the attack. The target can either be an enemy model or a visible point on the battlefield or on a terrain piece; whichever you choose must be within the attacking model's Line of Sight and the Weapon's range." Blast measured "from the centre of the target model's base, or the centre of the visible point you picked"; on a Critical Success the extra INJURY DICE go only to "a model ... chosen as the target of the attack".
- **Rulebook p.38:** the only exception printed is Grenades ("Unlike other Weapons with the BLAST Keyword ..., Grenades that have the BLAST Keyword cannot target a point on the battlefield").
- **Rulebook p.27, SCATTER:** a Failure moves "the target point" 7 minus the roll in inches, opponent's direction, Line of Sight to the original target.

**Reading:** the spell makes a Ranged Attack with BLAST, so the BLAST rule's choice of target applies: an enemy model or a visible point within 36" and Line of Sight. Nothing in Court p.11 forbids a point, and its own IGNORE ARMOUR clause ("that targets an enemy model") assumes the attack can target something else. No design choice and no contradiction: no gate. What follows for a point target:
- No model is the target: no Cover, no target's rules, no Critical extra dice for anyone (as `doShootPoint` already does for the Grenade Launcher).
- At 3 Sin a Success at a point gives IGNORE ARMOUR to **no one** (the clause needs an enemy model as the target); a Failure that scatters onto a model's base gives it to that model (unchanged: `infernoDirect` is set to the model under the scattered point).
- ARMOUR PIERCING at 2 or 3 Sin and FIRE still apply to every model caught.
- The point must be free (a model's base there is targeted as that model, as for point shots) and not a wall.
- **No enemy needs to be in sight**: the cast is legal at any visible point in range whenever the spell can be cast (Sin payable, `spellAvailable`, Cast Spell ACTION allowed now). This differs from point shots, which today still need some legal Shoot (`canShootPoint`); leave the shots as they are.

## Where the code is
- `GameSpecials.kt` `castOptions` (~803-840): the Burning Inferno line (~818), with the Hell Knight's Craven Vassalage (~810), `act.freeSpell` (Infanticide: paid at the maximum) and `m.def.ranged != null`. `doCast` "burning-inferno" (~1022): `infernoCost = a.cost; blast(m, INFERNO_ATTACK, t, a.cost, rng)`.
- Rend the World is the precedent for a Cast at a point: `rendReason`, `canRendAt`, `rendAction` (`GameSpecials.kt` ~160-185, cmd `"x,y:n"`), `isRendAtPoint` (`GameTurns.kt` ~508), checked in `applyAction` (~520).
- `GameAttacks.kt` `doShootPoint` (~355-420): Shoot bookkeeping (`act.shot`, `shots`, HEAVY, CONSUMABLE, RELOAD) around the point attack (one Success Roll from `pointContext`, Blood Markers the opponent may spend, Black Heart, blessings, Charm of Acedia, Taedium, FUMBLE, SCATTER with `scatterPoint`, `leftAsMine`, `flight`, the one `Motion.Strike` POINT, `infernoDirect` for the model under a scattered point, then `resolveAttack(..., skipHit = true, reactOnly = true)` for each victim). It reads the radius from `blastRadius(w)`.
- `GamePreviews.kt`: `pointBlast` (152), `pointContext`, `pointArea` (radius from `blastRadius(w)`), `castArea` and `castAttack` (model target only), `areaOdds` (point branch gated on `pointBlast(w)`).
- `Ai.kt` ~450: Burning Inferno casts valued from `castArea` + `areaOdds`; ~345 `pointShots()` for weapons.
- `InteractiveSession.kt` ~1027-1073: `pointWeapons`, `previewPoint`, `shootPoint` (`PointAction(id, name, rend, range, maxSin)`).
- App: `GameScreen.kt` ~213-235 (`pointAim`, `aimPoint`, the Rend cmd parse) and ~650-690 (the aim row: the ☠ − / + picker shown only `if (aim.rend && aim.maxSin > 1)`, 👁 Eye view, ✔ calls `s.shootPoint(a.id, t, pointSin)`). The Eye view already follows any `PointAction`.

## Steps
Phase A (engine and AI):
1. **Failing tests first**, new quick class `InfernoPointTest` (cite Court p.11 and Rulebook p.24 in each):
   - a Sorcerer with Sin to pay can cast at a free visible point within 36" with **no enemy in sight**; not at a wall, beyond 36", out of Line of Sight, on a model's base, or with a cost the warband cannot pay; a Hell Knight Pledged to Moloch can too; a model that cannot cast now (Activation ended, forced move pending) cannot.
   - 3 Sin, `ScriptedRng` Success at a point: every model within 3" with Line of Sight to the point takes an Injury Roll with ARMOUR PIERCING and FIRE, none with IGNORE ARMOUR and none with the Critical dice (also on a Critical Success).
   - 3 Sin, a Failure that scatters onto a model's base: that model alone gets IGNORE ARMOUR.
   - the cast is not a Shoot: `act.shot` stays false and a Shoot ACTION is still legal after it when it was before; the Sin Markers are paid once.
2. **Legality.** Pull the Burning Inferno cost list out of `castOptions` into `infernoCosts(m): List<Int>` (Craven Vassalage, `spellAvailable`, `freeSpell`, `pool`, `m.def.ranged != null`) and use it in `castOptions` too. Add `infernoReason(m, at): String?` (off the table, wall, a base there, beyond 36", no Line of Sight; reuse the `prompt.*` strings `previewPoint` uses), `canInfernoAt(m, at, cost)` (active model, reason null, `cost in infernoCosts(m)`, and casting allowed now: whatever lets `legalActions` reach `out += castOptions(m)`, so a forced move or an ended Activation still blocks it) and `infernoAction(at, cost) = Action.Cast("burning-inferno", -1, cost, "x,y")`. `applyAction`: accept it like `isRendAtPoint` (an `isInfernoAtPoint` beside it, or one `isCastAtPoint` for both). Point casts are not listed in `legalActions`, as point shots are not.
3. **One point-attack body.** Split `doShootPoint` into its Shoot bookkeeping and a shared `blastAtPoint(m, at, w, radius, rng)` (everything from the log line to the victims). `doShootPoint` calls it with `blastRadius(w)`; `doCast` "burning-inferno" with a point cmd calls it with `a.cost` inside the same `infernoCost = a.cost ... finally infernoCost = 0` as the model cast. Keep the log line per kind (a new `log.attacks.casts_at_a_point` style key for the spell; English and Spanish, as APP-64's catalogue test requires). Check FIRE, AP and `infernoDirect` all come through `attackContext` for each victim as they do for the model cast.
4. **Previews.** `pointArea(a, w, at, radius = blastRadius(w))`; `castArea` and `areaOdds` handle a point cast (radius = cost, hit chance from `pointContext`, which must carry no IGNORE ARMOUR). Rename `pointBlast` to say what it is if helpful, but keep `w.id != INFERNO_ATTACK` there: Burning Inferno is never a Shoot weapon (`CourtTest` checks it is not one).
5. **AI.** Beside `pointShots()`, `infernoPointCasts(m)`: for each payable cost, free cells around enemies in 36" whose blast catches at least one enemy and **no friend**, one per distinct set caught, the best 3 by enemies caught; valued in `Ai.kt` like the model cast (`castArea` + `areaOdds`). The AI keeps its model casts.

Phase B (app, docs):
6. **Session.** `pointWeapons()` lists `PointAction("burning-inferno", <spell name>, rend = false, range = 36, maxSin = infernoCosts(m).max())` whenever `infernoCosts(m)` is not empty and casting is allowed now (no enemy needed). `previewPoint("burning-inferno", at, sin)`: reason from `infernoReason`, the nearest payable cost to `sin`, hit chance and area from step 4, action from `infernoAction`. `shootPoint` needs no change.
7. **App.** `GameScreen.kt`: show the ☠ − / + picker when `aim.maxSin > 1` (not only for Rend), labelled as Sin Markers paid (1 to 3) for the Inferno, starting at 1; keep the Rend cmd parse to Rend only (`aim.rend`). The 👁 Eye view and the follow-the-shot camera need nothing new: check them on the emulator or in a screenshot test, and check the FX (`FxStyle` maps `INFERNO_ATTACK`) plays at the landing point. `:app:compileDebugKotlin`.
8. **Docs.** Court audit "Later findings" entry (Court p.11 and Rulebook p.24 quoted, as above); `docs/sim-prototype.md` ~148 drops "ground-point targeting" from "Still not simulated"; `docs/odds-and-area-preview-v1.1.md` F3's note that Burning Inferno "keeps its model target" gets a line saying RULES-15 lets it target a point.

## Tests
`InfernoPointTest` (new), `CourtTest`, `BlastPointTest`, `PointTargetSessionTest` (add a Burning Inferno case: preview area equals `pointArea` with radius = Sin paid), `OddsPreviewTest`, `InfernalBombTest` (the shared point body), `FxStyleTest`, the translation catalogue test. `quicktest.py --run` while working; before the commit the quick suite and the slow classes (engine changed), and the app compile (app changed).

## Phone check
None new: APP-54 step 8 (aim a point ACTION in the Eye view) now has a Court Sorcerer to use; Christian runs it on the next APK. No smoke-check line changes.

Commits: `RULES: RULES-15 Burning Inferno at a point (Court p.11, Rulebook p.24)` (phase A), `APP: RULES-15 aim Burning Inferno at a point, Sin picker and Eye view` (phase B).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T13:22:01+00:00 | 2026-12-18T14:06:00+00:00 | 44m | 9e1718e, 3e7b6ab | done; stale check: small drift |

Started 2026-12-18T13:22:01+00:00 · Resolved 2026-12-18T14:06:00+00:00 · Elapsed 44m · Active 44m

## Outcome (2026-12-18)
**Intent.** Burning Inferno could only be cast at a visible enemy, so the app had no "◎ at a point" entry or Eye view for it and the AI never aimed it between enemies. Court p.11 makes it a Ranged Attack with BLAST, so Rulebook p.24's choice of target (an enemy model or a visible point) applies, as for every BLAST that is not a Grenade (p.38).

**Applied solution.** Cloud thread (Claude Code, GitHub clone, engine built in the container; the books were not opened again: the plan's quotes were checked on 2026-12-18 by the planner).
- Engine (9e1718e): `infernoCosts` (the cost list pulled out of `castOptions`, which uses it), `infernoPointCosts` (whether a Cast Spell ACTION is open now, asked through a probe cast that `castOptions` adds while `GameState.infernoProbe` is set, so every rule that limits `legalActions` applies), `infernoReason`, `canInfernoAt`, `infernoAction` (`Action.Cast("burning-inferno", -1, cost, "x,y")`), `infernoPoint`; `applyAction` and the session's `pointLegal` accept it through `isCastAtPoint` (Rend or Inferno). `doShootPoint` keeps the Shoot bookkeeping and calls the new `blastAtPoint` (Success Roll to Injury Rolls), which `doCast` uses for a point with the radius the Sin paid, inside the same `infernoCost` bracket; its log line is the new `log.attacks.aims_at_a_point_on` (English and Spanish). `pointContext` no longer enforces the loadout for the spell's attack. Previews: `pointArea(..., r)`, `castArea` for a point, `areaOdds` takes the point's hit chance for the Inferno; `castLabel` names the point. AI: `infernoPointCasts()` (per payable cost, free cells around enemies that catch no friend, the best 3), weighed in the existing Burning Inferno branch. Session: `pointWeapons` lists it with `maxSin` = the most payable, `previewPoint` takes the nearest payable cost to the picked Sin, `castView` gives a point cast's area the spell's weapon.
- App (3e7b6ab): `GameScreen.kt` shows the ☠ − / + picker for any point ACTION with `maxSin > 1` and reads the Sin back from the preview's cost for the Inferno; the Rend cmd parse stays Rend-only. The Eye view and the follow-the-shot camera needed nothing new.
- Docs: Court audit "Later findings", `docs/sim-prototype.md` (dropped the Burning Inferno clause from "Still not simulated": its scatter was already simulated too), `docs/odds-and-area-preview-v1.1.md` F3.
- Tests: `InfernoPointTest` (new, 8 tests: legality with no enemy in sight, wall, Line of Sight, range, a base, cost, Hell Knight Pledged to Moloch, an ended Activation, Call of the Flesh, already cast; 3 Sin at a point on a Success and a Critical: AP, no IGNORE ARMOUR; a Failure scattering onto a base gives that model IGNORE ARMOUR; not a Shoot and Sin paid once; the preview; the AI's casts), a Burning Inferno case in `PointTargetSessionTest`. Quick suite (1,675) and the slow classes (179) green in the container.

**Differences from the plan.** Casting allowed now is asked through the probe cast instead of a copy of `legalActions`' conditions. `CourtSpellAiTest`'s Call of the Flesh case now gives the Sorcerer 6 Sin Markers: the AI's extra candidates draw more noise from the shared seeded stream, so the Inferno it casts first rolls other dice and no longer refills the 2 Sin the lure needs through Mortal Suffering; the AI's choices are unchanged. The app compile and the emulator check of the Eye view and FX were left to CI and the phone check (no Android SDK or Google Maven in the container).

**Left out.** Nothing.

**Phone test.** None new: APP-54 step 8 in 07 can now use a Court Sorcerer.

