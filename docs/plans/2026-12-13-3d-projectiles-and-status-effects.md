# 3D projectiles for firearms and spells, and status effects shown on models (plan)

Written against commit 3bcf534 (2026-12-13), asked by Christian in the PLAN-CHAIN thread. No code changed. Two items:
**APP-42** (projectiles) and **APP-43** (status effects). Lane: APP (`TableRenderer.kt`, `HdBoard.kt`, `Board.kt`, `FxDraw.kt`), with a pure
engine part in `play/` for each, so the maths is tested on the PC.

## Today (checked on 3bcf534)
- Each attack reaches the screen as an `Fx` with a `Motion.Strike` (attacker, target, `weaponId` since APP-36, `ranged`, result, `StrikeFx`:
  `AttackFx` kind, heavy, fire, gas, shots, blast) and each spell or ACTION as a `Motion.Special` (actor, optional target, `SpecialFx`:
  15 kinds). `FxPose.impactAt(fx)` says when a blow or shot lands, as a part of the animation.
- **2D** draws shots and spells as flat effects (`FxDraw.drawStrikeFx`, `drawSpecialFx`: tracers, pellets, flame, grenade arc, arrow, spell orb,
  blessing glow, aim reticle, blood drops ...).
- **3D** draws no shot at all: standees lunge and recoil (APP-30 A1) and Court models play their sheet rows (APP-36), but nothing crosses
  the table. APP-30's open phases A2 (2D effects projected over the 3D table through an `FxSpace`, drawn on top of the picture, so not
  hidden by walls) and A3 (a muzzle or blast light, a hit flash) are the only planned 3D effects.
- **Status effects** are model and activation state in the engine: `ModelState.blood`, `infection`, `blessing`, `sin`, `sacrament`,
  `acedia`, `fortified`, `element`, `windActive`, `sandstorm`, `divingBonus`, `bloodFrenzy`, `toughUsed`, `lured` ..., and for the active model
  `ActState.aimed` (the Aim ACTION, +2 DICE on its next ranged attack, `GameAttacks.kt:91`), `doubled`, `freeSpell`. `ModelView` carries only
  blood, infection, blessing, sin, tough and `toughUsed`; the screens show them as pills in the unit panel. Nothing marks a model on the
  map or the table: a Blessing, a Black Heart (cast on the roll, `GameRolls.kt:59`), an Aim or Raining Blood is seen only as a one-off
  `SpecialFx` and in the log.

## APP-42: projectiles in 3D

### Design
Real objects in the Filament scene, so walls and terrain hide them as they hide models, and the camera sees them in depth. They are
**billboards with the existing `sprite.mat`** (unlit, masked, `tint` above 1 glows through the bloom, as the fire embers already do), so no new
material and no `matc` are needed. Textures are small generated bitmaps (a round glow, a streak, a pellet, an arrow, an orb), made once like
`emberBitmap()`.

### P0: flight maths (engine, `play/Projectiles.kt`, pure)
- `Projectiles.plan(motion: Motion, view: ViewState, board: Board, fxMs: Int): List<Shot>`, one `Shot` per thing that flies:
  `kind` (BULLET, TRACER, PELLET, FLAME, GRENADE, SHELL, ARROW, ORB, LASH), `from`/`to` (V3 in inches: the attacker's muzzle at chest height,
  `0.6 × Geometry.bodyHeight(baseMm)` above its standing surface, a little towards the target; the target's chest), `launchMs`, `landMs`,
  `arc` (peak height for thrown and lobbed kinds), `size`, `colour`, and `hit: Boolean`.
- Kinds from `StrikeFx.kind`: PISTOL, RIFLE, SNIPER → one fast BULLET (SNIPER a long TRACER); BURST → `shots` bullets 60 ms apart; SHOTGUN →
  5 pellets in a 6° cone; FLAME → a stream of 12 FLAME puffs that grow and fade; GRENADE → GRENADE on an arc (peak 1.5"); SHELL → SHELL on a
  high arc (peak 4"); ARROW → ARROW on a shallow arc that points along its velocity; SPELL → ORB; LASH → a short LASH streak. A `Motion.Special`
  with a target gets an ORB coloured by its `SpecialFx` (CURSE violet, BLOOD red, LIGHT white-gold, ELEMENT by element, GAZE green).
- Timing: `landMs = impactAt(fx) × fxMs`, so the shot lands when the target recoils (and on the frame the APP-36 sheet's `fire` event points
  at, which is already timed to `impactAt`). Flight time from distance and kind (bullet 25"/s ... shell 8"/s), so `launchMs = landMs - flight`,
  not earlier than 0 (a very long shot then flies faster).
- A miss flies past: `to` is moved off the target by a deterministic offset (from the fx id, so a replay looks the same) and carried on
  until the first wall or the table edge along the line (`Sight` already walks lines through cells); a missed grenade or shell lands on
  the ground nearby; a scattered BLAST lands where the game put it (the scatter point is in the log today; add it to `Motion.Strike` as
  `landedAt: Pos?` for SCATTER, set in `blastResolve`/`pointBlast`).
- `at(shot, ms) → V3?` (null before launch and after landing) and `heading(shot, ms)` for streaks and arrows.
- `ProjectilesTest`: a rifle shot starts at the attacker's muzzle height and reaches the target's chest exactly at `impactAt`; a burst has
  `shots` bullets; a grenade's arc peaks halfway; a miss ends at the wall behind the target, not inside it; a shot is never launched before 0;
  the same fx gives the same plan twice.

### P1: drawing (`TableRenderer`)
- A pool of projectile entities (say 24) sharing one quad and per-kind textures; each frame, for the play now running, `Projectiles.at`
  places, orients and scales the live ones: round kinds face the camera; streaks (TRACER, LASH, a bullet's trail) are quads stretched along
  the velocity and turned about that axis towards the camera; ARROW turns along its velocity.
- Glow: `tint` above 1 (BULLET 3, FLAME 6, ORB 4) so the bloom lifts them; FLAME puffs grow, redden and fade (`tint.a`).
- Impact: a 120 ms flash quad at `to` (sparks on a hit, a puff of dust on a miss into the ground or a wall); a BLAST lands with a short
  expanding ring on the ground (a flat quad with a ring texture) of the blast radius.
- Lights: reuse APP-30 A3's single pooled point light: at the muzzle on launch, at the impact for BLAST, FLAME and fire spells. If A3 is not
  done yet, P1 adds that light here and A3 shrinks to the hit flash.
- Cost: at most ~24 transforms per frame during a shot, nothing at rest.

### P2: 2D parity (optional, small)
- 2D already draws its own tracers; only switch its timing to `Projectiles.plan` (`launchMs`, `landMs`, miss end) so both views agree. No new
  look in 2D.

### How it fits APP-30
- APP-30 A2 (2D effects projected over the 3D picture) keeps only ground marks (footprints, charge dust, auras) and melee swings; the ranged
  and spell parts of A2 are replaced by APP-42 (real 3D, hidden by walls). APP-30's backlog line should say so when APP-42 is planned in.

## APP-43: status effects on models

### Design
One engine list of what is on each model now, and two ways to show it: **a row of small icons above the model** (2D token and 3D standee)
and **a short pop played once** when an effect is gained or lost (Christian, 2026-12-13: play the effect once, no lasting 3D look). The unit panel lists the same effects with their rule text.

### E0: the effect list (engine, `play/StatusEffects.kt`, pure)
- `data class StatusEffect(val id: String, val label: String, val kind: BUFF | DEBUFF | MARKER, val count: Int = 0, val until: GAME | TURN |
  ACTIVATION | NEXT_ROLL | NEXT_SHOT, val source: String, val ruleId: String?)`.
- `StatusEffects.of(g: GameState, m: ModelState, humanSide: Int): List<StatusEffect>`, from the engine's own state, first group:
  - Markers: Blood (`blood`, DEBUFF, count; covers Raining Blood, Rend the World, Dangerous ground), Infection (`infection`), Blessing
    (`blessing`, BUFF, count; the priest's blessings), Sin (`sin`, MARKER).
  - Aim (`act.aimed` on the active model, BUFF, NEXT_SHOT, "+2 DICE on its next ranged attack").
  - Black Heart: armed for the next roll (`InteractiveSession.blackHeartNext` for your side). The AI decides at the roll
    (`wantsBlackHeart`), so for its models arming and casting are one moment: show it there as the same small self-buff pop over the
    model (Christian, 2026-12-13: show the AI arming Black Heart, small, as when buffing itself).
  - Blessings that last: Ammunition Sacrament (`sacrament`, `sacramentLive`), Charm of Acedia (`acedia`), fortified, Blood Frenzy, Diving
    Charge bonus (`divingBonus`), Element and Wind (`element`, `windActive`), Sandstorm, Lured (`lured`), TOUGH spent (`toughUsed`).
  - Auras a model is inside (Aura of Wrath and the other Sin auras, a Trench Cleric's Onward Christian Soldiers): from the same helpers the
    resolver uses (`hitParts` of `attackContext`), listed on the models they affect, BUFF or DEBUFF by side.
- `ModelView.effects: List<StatusEffect>` filled in `snapshot()`.
- `StatusEffectsTest`: after Raining Blood the targets list Blood 1; after an Aim ACTION the active model lists Aim until its shot, then not;
  a Blessing Marker shows and goes when spent; your armed Black Heart shows on your model, and an AI cast gives its model a pop; every effect has rule text in `rule-info.json`
  or `item-info.json` (like `ModelProfileTest` does for abilities).

### E1: icons (2D map and 3D table)
- One small icon per effect id (drawn in Compose: a drop, a halo, a crosshair, a heart, a skull ...), with the count for markers, coloured
  by kind (buff gold-green, debuff red, marker grey). At most 4 icons per model, buffs first; "+n" for the rest.
- 2D: a row just above the token (`Board.kt`; today the ☣ infection pill is only in the unit panel). 3D: the same row projected above the standee's head
  through `TableCamera.project` in the Compose layer that draws the rings (the APP-30 A2 approach for a few points, cheap), hidden while the
  model is hidden behind a wall (its silhouette is showing).
- A setting "Effect icons: all / mine / off" under Options.

### E2: pops, played once (2D and 3D)
- No lasting look on the model in 3D (no glow, aura, drips or pulse): the icons (E1) carry the state between pops.
- When an effect appears or its count goes up, one 600 ms pop over the model: a small icon that rises and fades ("+1 ✚", "+1 🩸", "AIM",
  the Black Heart heart for a self-buff). When it ends or its count goes down, the icon fades once. Each change plays once and is not
  repeated on later frames or snapshots.
- Driven by diffing `effects` between snapshots, so every way of gaining an effect gets one without new engine hooks; an AI Black Heart cast
  (seen only in the `Motion.Special` "Black Heart") gives its pop from that motion.
- Same pops in 2D (Compose) and 3D (projected over the standee, as the icons are).

### E3: the unit panel
- The unit panel's pills become the effect list: icon, label, count, how long it lasts ("until its next shot", "this Turn") and a tap for
  the rule text (`InfoRule`).

## Tests and checks
- Engine: `ProjectilesTest`, `StatusEffectsTest`; quick suite and the slow classes.
- Phone (07, one section each): a rifle shot behind a wall is hidden by it; a burst fires its shots one after another; a grenade arcs and
  lands with a ring; a miss flies past and stops at the wall; spells fly as coloured orbs; after Raining Blood the targets show a drop icon
  with 1; an Aim shows a crosshair until the shot; a Blessing shows its icon and count and pops once; fps during a burst within ~10% of idle on the
  2 GB phone.

## Sizes
| Phase | Days |
|---|---|
| P0 flight maths + `landedAt` for SCATTER + tests | 1 |
| P1 Filament projectiles, impacts, light | 1.5 |
| P2 2D timing parity (optional) | 0.25 |
| E0 effect list + `ModelView.effects` + tests | 1 |
| E1 icons in 2D and 3D, setting | 1 |
| E2 pops played once | 0.5 |
| E3 unit panel list | 0.5 |
About 5.5 days in all: APP-42 about 2.75, APP-43 about 3. Both `[THREAD]`; they share nothing but the pooled light, so they can run in
parallel threads.

## Decided by Christian (2026-12-13)
- Effects play once as a pop; no lasting 3D look on models.
- The AI's Black Heart is shown, small, as a self-buff pop when it arms and casts it.

## Proposed backlog items
- **APP-42** [THREAD] (after APP-36; replaces the ranged and spell parts of APP-30 A2): 3D projectiles for firearms and spells:
  `play/Projectiles.kt` flight plans timed to `impactAt` (+ `ProjectilesTest`), misses that stop at walls, SCATTER landing point in the motion,
  pooled glowing billboards in Filament with impacts and a muzzle/blast light: `docs/plans/2026-12-13-3d-projectiles-and-status-effects.md`.
- **APP-43** [THREAD] (also SIM): status effects on models: `play/StatusEffects.kt` and `ModelView.effects` (+ `StatusEffectsTest`), icons over
  tokens and standees, gain/loss pops played once (no lasting 3D look), the AI's Black Heart as a small self-buff pop, the unit panel list: same plan.
- **APP-44** [PHONE] (for `07-phone-tests.md`): the phone checks above, after APP-42 and APP-43.


## Amendment (2026-12-14, APP-58)
Checked against commit 669d1a9 (Team account). **"Landing on APP-51's dice timeline" is already done; it needs only the phone check.** APP-51 (5c135c2) made `FxPose.impactAt(fx)` return `StrikeFx.hitAt`, the moment the hit dice settle (`FxPose.kt:132`). `Projectiles.plan` times every shot's `landMs` from `impactAt` (`Projectiles.kt:48`), and `TableRenderer` draws from `Projectiles`, so 3D shots already land when the hit dice settle, with no change here. Do not rebuild it.

What is left of APP-42:
1. **A scattered BLAST lands at its scatter point.** `Projectiles` aims at the target; the engine already reports where a point shot or a scattered BLAST came down (`ShotFlight.landing`, used by APP-13's followed shot in `HdBoard.kt`). Use that landing point for the projectile's `to` when the Strike scattered, with a `ProjectilesTest` case (a scattered BLAST's last position is the reported landing cell, not the target).
2. **P2, 2D timing parity (optional, small):** unchanged. 2D tracers already follow `impactAt`, so only the launch and miss end are left.
3. **Phone check (APP-44):** add one line: in 3D, a shot's projectile hits as the hit dice on the roll strip stop, for a rifle, a burst and a grenade.

Size now about 0.5 day (was the rest of 1.5). The model tag stays `[Opus]` (3D rendering).

## Execution log (APP-43)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T19:31:43-05:00 | 2026-12-14T20:15:07-05:00 | 43m | 4b7ce89, fb11ec7, 58510d2 | done (Opus) |

Started 2026-12-14T19:31:43-05:00 · Resolved 2026-12-14T20:15:07-05:00 · Elapsed 43m · Active 43m

## Outcome (2026-12-14): APP-43
- **Intent:** show what is on each model (markers, Aim, lasting blessings, auras) on the map and the table, play each change once as a pop, list the effects with their rules in the unit panel, and put Infection Markers on the tokens (SIM-19 part 2).
- **Applied solution:**
  - E0 (4b7ce89): `play/StatusEffects.kt`: `StatusEffect` (id, label, kind BUFF/DEBUFF/MARKER, count, how long it lasts, source, icon, printed rule name and text) and `StatusEffects.of(g, m, blackHeartArmed)`: Blood, Infection, Blessing and Sin Markers; Aim and Blood Frenzy (active model); your armed Black Heart; Ammunition Sacrament, Charm of Acedia, Fortify / Dug In, Diving Charge, Mastery of the Elements, Wind Amulet; the auras Seething Heat, Onward Christian Soldiers!, Bagpipes, Penetrating Gaze, Soporific Smog, Aura of Sin (the resolver's own helpers); TOUGH spent, Sandstorm, Lured. `ModelView.effects` is filled in `snapshot()`. Rule texts found in rule-info, item-info or model-info; new rule-info entries with their pages: blood-markers, blessing-markers (Rulebook p.14), infection-markers (Black Grail p.6), sin-markers (Court p.6), diving-charge (p.22), tough-keyword (p.27), dug-in (p.41), bagpipes-aura (New Antioch p.18). `EffectPops` diffs views so each change plays once; a model hit by the attack playing pops at `FxPose.impactAt` (APP-51's dice timeline); a Black Heart cast (`Motion.Special`) gives its model a pop. `StatusEffectsTest` (12 tests).
  - E1+E2 (fb11ec7, one commit: same files): `EffectsDraw.kt`: a row of up to 4 icons (buffs first, +n) just above each 2D token and 3D standee, coloured by kind; in 3D hidden with a model behind a wall (`TableCamera.sees`, tested) and while a model walks. Options > Effect icons: All / Mine / Off. Green Infection pips on the 2D token's left rim (with Marker pips on). Pops rise and fade over 600 ms in both views; a frame clock runs only while a pop plays. Your Black Heart toggle shows at once (`StatusEffects.withBlackHeart`).
  - E3 (58510d2): the unit panel's marker pills became an EFFECTS list: icon, name, count, how long, source; a tap shows the printed rule.
  - Differences from the plan: Aim lasts "for the rest of the Activation" (New Antioch p.21, as the engine does), not until the next shot. The plan's `until` set gained NEXT_ACTIVATION, NEXT_MELEE, MOVE, AURA and SPENT.
  - Tests: quick suite 1415 passed, slow classes 1545 passed, app unit tests passed; CI run 49434771860 green (11m 32s).
- **Left out:** auras and effects with no simple "within X" helper (Maw of Comparison, Barbed Wire Banshee, Sinister Whispers, Infanticide's free spell, Weltschmerz doubling), and the icon row of a hit model changes when the view arrives, before the blow (its pop waits for the blow): APP-60 (finding).
- **Phone test:** APP-44 (part, APP-43) in 07.

## Execution log (APP-42)
P0 and P1 were built on 2026-12-13 (6433883), before plans kept a log; this table covers the rest.

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T22:16:19-05:00 | 2026-12-14T22:40:36-05:00 | 24m | 7e5a3f6 | done |

Started 2026-12-14T22:16:19-05:00 · Resolved 2026-12-14T22:40:36-05:00 · Elapsed 24m · Active 24m

## Outcome (2026-12-14): APP-42
- **Intent:** shots and spells fly across the 3D table as real objects that walls hide, land with the dice, and end where the game says they do, with the 2D map agreeing.
- **Applied solution:**
  - P0 and P1 (6433883, 2026-12-13): `play/Projectiles.kt` and the pool of glowing pictures in `TableRenderer`, with a 120 ms flash where a hit lands. The landing on the dice timeline came with APP-51 (5c135c2).
  - Scattered BLAST (7e5a3f6): `Motion.Strike.landedAt` is the landing cell of a BLAST that scattered or was aimed at a point. The projectile, the 2D explosion and the 3D blast light use it, also for the models the blast catches.
  - P2 (7e5a3f6): `StrikeFx.launchAt`, set by the session from `Projectiles.launchAt`, times the 2D shot, the muzzle flash and the shooter's kick (both views) to the launch; `Projectiles.offTarget` ends a 2D miss at the same wall, table edge or ground spot as the 3D one.
  - Differences from the plan: the Amendment pointed at `ShotFlight.landing`, but for a shot at a model that report comes after the miss has played, so the Strike carries the cell itself (the plan's original `landedAt`); `ShotFlightTest` checks both are the same cell. A shot at a point that hits also lands on the point. A missed lash keeps its old short 2D end.
  - Tests: `ProjectilesTest` (3 new), `ShotFlightTest` (2 new), `DiceTimelineTest` (launch before landing). Quick suite with the app unit tests: 1528 tests, 0 failed. Slow classes: 1579 tests, 0 failed. CI on 7e5a3f6 was still running at this close-out.
- **Left out:** P1's streaks turned along the flight, the ring of a BLAST and the dust of a miss: APP-61 (finding). A shot at a point that catches nobody draws no projectile: APP-62 (finding). Found on the way: Time Slip against a SCATTER weapon resolves in the wrong order, and that one case shows an ordinary miss: SIM-23 (finding).
- **Phone test:** none of its own; smoke check step 7 in 07.
