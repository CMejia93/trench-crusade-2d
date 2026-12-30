# Skirmish simulator prototype (Phase 3 start)

Run from the project folder (needs a JDK 17+):

    gradlew.bat :engine:run --args="yuzbasi,janissary azeb-skirmisher,azeb-skirmisher 5000"

Options: `--seed=N`, `--a=aggressive|balanced|defensive`, `--b=...`, `--turns=N`, `--log` (plays one game and prints every action).
Run with no arguments to list model ids.

## How it is built
- `GameState` owns every rule. Players only call `legalActions()` and `apply(action)`. The AI picks from the same list a human would see.
- `HeuristicAi` scores each legal action by expected ducats of damage (exact odds from the calculator) minus exposure to enemy attacks.
- `Simulator.runBatch` plays many games in parallel. Every game is seeded from (seed, game number), so any result can be replayed and results do not depend on thread timing. Deployment edges swap every game so neither side gets the "left" start.

## Rules modelled
Initiative (fewer active models; ties roll off; the holder may let the opponent activate first), alternating activations, Move, Charge (1d6 bonus, no bonus for HEAVY unless STRONG, max 12; the enemy in the way must be charged instead of a farther one), Retreat and forced moves with v1.1 free strikes, Shoot (range, line of sight, cover, elevated position +1 DICE, shooting into melee: on 1-3 the shooter picks one of its own models in reach or the shot fails), Fight (CLEAVE, Defended Obstacle -1 DICE against a target in cover), Down and standing up at half speed, TOUGH, HEAVY and ASSAULT limits, morale with Shaken (and Sounding the Retreat for a human after a failed check), turn limit, decided in Elimination by the value taken (5 turns).

## Deliberate simplifications (v1)
- Grid: 1 cell = 1", Chebyshev distance (diagonal = 1). 24 x 14 table, symmetric walls and cover. Each model stands on one cell; its base size changes how much room it takes (see Base sizes below).
- Cover: target on a cover cell, or a cover cell between it and the attacker. Walls block movement and sight. Dash is supported (see below).
- An engaged model cannot Move (it can Fight or Retreat). Retreat exists in the engine but the AI never chooses it yet.
- Flame Cannon and other line or blast weapons hit one target. No FIRE/GAS/SHRAPNEL extra markers, no Risky rolls from terrain (climbing, difficult ground), Set Mine, Fortify, Skirmisher evade, Mastery of the Elements, Trample as a separate action, Living Battering Ram.
- Default Elimination mode (`--scenario=skirmish` or `elimination`) has no objectives: a game ends by elimination, a warband fleeing, or the turn limit (winner = more value taken Out of Action, see below; equal = draw). Use `--scenario=` for the rulebook scenarios below.
- Models deploy at random cells in their 3-column strip.

## Reading results
Treat numbers as "relative strength under this baseline tactic". The AI does not retreat, use cover for objectives or coordinate; see the plan's risk section.

## Scenarios (`--scenario=I|IX|XII|skirmish`; `elimination` also names Elimination)
Rules read from the Digital Rulebook with v1.1 changes applied. Each game ends at once on elimination or (where morale exists) a flee; otherwise more VP wins and equal VP is a draw.

| | Turns | Morale / fleeing | Victory points |
|---|---|---|---|
| **Elimination** (the app's own game, not a book scenario; SCENARIOS-4, SCENARIOS-19) | 5 | yes | No Victory Points or deeds: the value of the enemy models Out of Action (ducats with Battlekit, each ☼ as 30; no rounding). Win rates measured in Elimination before SCENARIOS-19 used the old scoring (kill points and deeds) |
| **I - Claim No Man's Land** (25x15 board) | 4 | yes | 2 VP per controlled objective at the end of every turn; 1 VP per completed deed at the end of the game |
| **IX - Fields of Glory** | 4 | yes | End of game only: 1 VP per deed (The Real Killer included), +1 Elite Hunter, +1 Risk It All, +1 Personal Revenge, +2 Trench Raider |
| **XII - Great War** | 5 | none | ceil(cost / 10) VP per enemy model taken Out of Action; no deeds; immediate win only if no enemy models remain |

Interpretations I made (tell me if the rulebook says otherwise):
- **Objective control:** a piece is a 3x3 footprint around its centre cell. A side controls it with strictly more living models standing in the footprint than the other side; ties and empty pieces are uncontrolled. This is how I read the v1.1 "within 1 inch alone does not give control" change on a 1-inch grid.
- Scenario I has 5 objectives: centre plus four symmetric ones. Real tables place them by hand.
- Each Glorious Deed is scored once per warband.
- Scenario XII: a model lost to friendly fire (a shot that strays into melee) scores for the opponent.
- Scenario XII's "1 VP per 10 ducats + 3 VP per Glory Point" counts both parts since RULES-31.

Deeds implemented: Bloodletting, Hold Your Ground, Lord of War, Resist and Bite (Scenario I, Rulebook p.79); Death From Above, Elite Hunter, No Escape, Personal Revenge, Reaper, Risk It All (two successful Risky rolls from climbing, wire or a Diving Charge in one activation), The Real Killer, Trench Raider (Scenario IX, p.93); Sharpshooter (II, p.80: the shooter in cover) and The Other Dragon (VI, p.88) are detected but no scenario the app plays scores them. The rows shown to the player (how to complete each, VP, page) come from `ScenarioBrief.deeds`. Scenario I no longer scores "Sniper", which V1.1 does not have (SCENARIOS-4).
Deeds not implemented: Suicidal Bravery (a charge here engages one model; SIM-37), listed greyed in the deeds table. Victory or Death is campaign only. Scenario IX is now fully scoreable but still draws often (about 30% in a sample run) because deeds are rare. No Escape cannot currently trigger because charges here always require line of sight.
The AI values objectives in Scenario I (moves toward and holds pieces); it does not chase deeds.

## Blood Markers, Bloodbath and Risky rolls
- A model that is Down (or out) at any point ends its activation immediately.
- Markers are placed as before (Minor Hit +1, Down +1, hit on a Down model +2, max 6).
- **Spending on the Injury Roll:** after a hit, the attacker's side may spend any of the target's markers for +1 INJURY DICE each, or spend 6 (3 if the target is Down) to make a Bloodbath Roll (3d6, keep the 3 highest/lowest if dice were added; a DEADLY weapon's Bloodbath Roll is 4d6). Markers beyond the Bloodbath cost can still add dice.
- **Spending on a Success Roll:** before a model attacks, the opposing side may spend that model's markers for -1 DICE each on its to-hit roll. Charge rolls are not Success Rolls here, so they cannot be reduced.
- **Shaken warbands (v1.1):** Shaken no longer makes Success Rolls Risky. It only forces a Morale Check at the end of the next turn, and a failed check makes the warband flee. (The v1.0.2 behaviour was removed.)
- The engine asks a `BloodChooser` per side. No chooser means no spending, which is how a human UI will plug in later. The AI weighs the extra odds against about 7% of the target's cost per marker kept; it does not plan toward a Bloodbath, and its attack choice ignores the possible spending.
- Dice pools up to 14 dice are supported (exact enumeration now walks face multisets instead of all 6^n rolls; fixtures are unchanged).
- Calculator: the web page does not yet have Blood Marker or Bloodbath inputs.

## Terrain: heights, falls, hazards, trenches, obstacles
Twenty-three maps (`Maps.all`, `MapLayout`) are built from reusable pieces (`TerrainPieces`): six real places (`Places`, SCENARIOS-21), six battlefields (`Battlefields`, SCENARIOS-29), III's Pilgrims' Shrine (SCENARIOS-31) and a plain table each for IV, V, VI, VIII and X (`Maps.scenarioTables`), and five from the generator. Every map has a scene (what it shows), a layout logic (why each piece sits where it does) and the game modes it is built for, its home first (`madeFor`, `Maps.madeFor(id)`): the Crossroads (I's own) and the Villa for Scenario I (Claim No Man's Land) with the five generated tables, the Town Square (its own) and the Train Station for Elimination, the Factory for Scenario XII (Great War, which allows every place), the Canal Docks for Scenario IX (Fields of Glory); of the battlefields, the Gun Line for I, the Command Post for II (its own table), the Old Front Line for IX, the Broken Fort for XI (its own table), the Tank Graveyard for XII and Elimination and the Mine Crater for Elimination. A battlefield has a `Setting` (drawing only): its ground, trench facings, ruins and loose things. Each layout is the book's 36" square with a 6" zone along each side edge and 24" between them, the generated tables with the left half placed and mirrored by a 180 degree turn, the places and battlefields with buildings that stand once and sides made even by measuring (the board adds a rim and the zone trenches' parapets: `docs/map-audit-v1.1.md`). Every table has a platform level at 3" and one at 5"-6" (p.29), and each objective piece is protected by a sandbag ring, a redoubt or a ruined building (the tables not built for I, II or XI have none, so I is greyed there). Tests check size, symmetry, zones, reachability, levels, protections and the obstacle and LOS rules below.
- **Difficult ground (craters, rubble):** costs double movement. Terrain can be both Difficult and Dangerous (core rules): the water of a swamp (a Dangerous cell of a SWAMP feature, `Board.isDifficult`) costs double too and still needs the Risky roll; a stream is Difficult only and a river Dangerous only (rulebook p.30); barbed wire is Dangerous only. Trench walls up to 3" are Open terrain (`GameState.trenchWall`: no climb, no Fall, no extra cost). NEGATE DIFFICULT TERRAIN (Desecrated Saint, and the unmuzzled Yoke Fiends of the Wrath variant through Wrathful) pays 1" per cell everywhere.
- **Dangerous ground (wire):** entering it, or being activated in it, needs a Risky Success Roll once per move. A failure is an Injury Roll (armour applies) and the activation ends. The model stops in the wire.
- **Raised ground:** climbing up more than 1" costs movement equal to the height and needs a Risky roll (a failure stops the model at the foot and ends its activation). Steps up of 1" or less are free. **Every way over more than 1" is a Climb** (MOVE-29, Rulebook p.19, p.30): the height counts from the ground, not from a sill or sandbags in front that nobody stands on (`riseOf`); a straight run never cuts the corner of a taller piece (`cutsCorner`), nor a diagonal step the point where two of them touch (`pinched`). A climb ends on top, where the base has room, or past a thin piece on the other side (`climbOversFrom`); else it is not offered, and a tap on the piece says why (`thinBlocks`, `ClimbBlock`). Ground height and obstacle height are stored apart (`groundAt`, `obstacleAt`, `heightAt` = both).
- **Falling:** dropping 3" or more is a Falling Injury Roll with +1 INJURY DICE per 3" (armour and TOUGH apply). A fall that leaves a model Down or Out of Action ends the move.
- **Diving Charge:** a charge whose last step drops 3" or more next to the target. A Risky roll decides it: success gives +1 DICE on the next melee attack (and Death From Above if that attack takes the target Out of Action); failure takes the model Down with a Falling Injury Roll, and its activation ends. The AI weighs both outcomes.
- **Cover obstacles** (barrels, crates, rocks, debris, hedges, sandbags; up to 2" high): give cover and never block line of sight.
- **Line-of-sight blockers** (stone walls, pillars, crate stacks, wrecks; 1" to 3" high): block line of sight when taller than the sight line at that point, and also give cover.
- **Line of sight is height-aware** (eye height 1.5"): walls always block, raised ground above the sight line blocks.
- **Trenches (Scenario IX):** trench sections are open ground that counts only for **Trench Raider** (3 VP): a section of at least 6 cells wholly within 8" of the enemy Deployment Zone is captured while you have a model in it and no enemy is within 1". Checked after every activation and at the end of the game. Maps without trench sections (all but Trench Line) offer no Trench Raider. Trench walls give no cover here.
- Pathing uses movement cost, not step count. Routes with fewer risky steps win ties.
- **Charge over obstacles** (MOVE-28, Rulebook p.18): beside the clear Charge, or alone when there is none, `Action.Charge(rough = true)` goes by the shortest route that may climb, jump, jump down and cross Dangerous ground (`roughPlan`), when that is shorter. It walks as a Move does: Climb, Jump and Dangerous rolls, falls and mines, and a failed roll ends the Activation. Not for FLYING models, Commands, Target of Wrath or the Temporal Assassin's double strike; it does not wrap round its target. The AI weighs the clear Charge's worth by the chance of the rolls, less what a failure costs.
Not modelled: the Cover rule for trench walls.
- Calculator: a **Diving Charge** chip adds the +1 die.

## Play against the AI (terminal)
```
gradlew :engine:run --args="play janissary,azeb-skirmisher yuzbasi,azeb-flamer --scenario=I --seed=5"
```
Options: `--scenario=skirmish|I|IX|XII`, `--side=A|B` (which edge you start on), `--ai=balanced|aggressive|defensive`, `--seed=N` (same seed = same dice and deployment, so you can replay a game).
You play digits (1, 2, ...) and the AI plays letters. A trailing `v` on the table means Down. Each prompt lists only legal options, with the exact hit / wound / down / out-of-action odds from the calculator. Commands: `m X Y`, `r X Y`, `s N`, `f N`, `c N`, `e`, `where` (shows reachable cells), `map`, `odds on|off`, `help`, `quit`. Routes through wire, climbs or falls ask you to confirm. Blood Marker spending is prompted whenever a model has markers (type `B` for a Bloodbath Roll).
**Deployment:** the side with more models places first (a die roll breaks a tie), then you and the AI alternate placing one model at a time inside your three edge columns (the `*` cells; no walls, wire or raised ground). Type `d N X Y` to put model N at column X, row Y, or `auto` to let the AI place the rest of your warband. The AI puts shooters at the back (in cover when it can) and fighters at the front. `--deploy=auto` skips this and places your models too. Simulation batches still use random deployment so earlier results stay comparable.
This is a developer-grade front end: the same `Player` interface is what an Android screen will implement.

## Android app (play against the AI)

`engine/.../play/InteractiveSession.kt` runs a game on a background thread and turns every human decision into a
`Prompt` (deploy, pick model, pick action, spend Blood Markers, game over). `session.view` is an immutable
`ViewState` snapshot taken just before each prompt, so a UI can draw it safely.

`app/` is a Jetpack Compose module on top of it: a setup screen (scenario, AI style, warbands, manual deployment,
side) and a game screen with a tappable board (green = move, orange = retreat, risky routes ask for confirmation),
action buttons with exact odds, Blood Marker prompts, a log and a roster.

Build: open the project folder in Android Studio and let Gradle sync. `:app` is included automatically once
`local.properties` has `sdk.dir` (Android Studio writes it) or `ANDROID_HOME` is set. It targets compileSdk 37 with
AGP 8.13.0; if Android Studio suggests a different AGP version for SDK 37, accept it (plugin versions live in
`settings.gradle.kts`). Run the `app` configuration on a device or emulator.

### Dash

A Dash is a Risky roll followed by a move of up to the model's Movement (it cannot charge or retreat, cannot end within
1" of an enemy, and is not available while engaged). A failed roll ends the activation. Once per activation, before or
after a Move or Charge (so Dash + Move, or Dash + Charge into an enemy that started out of charge range). A HEAVY ranged
weapon cannot shoot in an activation that includes a Dash. In the terminal use `d X Y`.

- **Musical Instrument** (15 ducats, limit 1 per warband, assumed available to every model): a model id may carry extra
  gear as `janissary+musical-instrument` (in `GameData.model`, a Warband entry, the CLI and the app). A model within 4"
  of a friendly instrument carrier (itself included) gets +1 die on its Dash roll (Fanfare); a Janissary gets another +1
  (Mehterân), so 2 dice in total.
- **PILGRIM** (without ELITE): if an enemy is visible when it starts a Dash it must end the Dash as close as possible to
  the nearest visible one; with none visible it moves freely. No pilot model has the keyword, and the Castigator /
  Saint of the Salt exemptions are not modelled. Other Dash modifiers (Mad Dash, Goaded Forth, Leg Wound, ...) belong to
  models outside the pilot.
- **AI:** it values a Dash as the ground gained plus, for an enemy it cannot charge from where it stands, a Charge
  landed this turn from the best nearby landing cells, scaled by the Risky roll's pass chance (a failure scores zero
  because it forfeits the rest of the activation). A Dash makes games about 50% slower to simulate.

### Android play screen (landscape)

Dark "trench field map and brass command" theme (`Theme.kt`). Left ~62%: full-bleed board (`Board.kt`) with a floating
scenario/turn/VP pill, zoom / fit / legend buttons and a transient dice toast. Right: pinned command sidebar
(`Sidebar.kt`): Action / Log / Units tabs, an active-unit banner, and a pinned footer with the instruction strip and the
primary button. Attack options are Target Cards with HIT / WND / DWN+ / OUT odds; tapping an enemy token on the map arms
its card (reticle + range line), and arming a card pans the map to the target. Tapping an armed card fires it.

The engine feeds the toast through `RollEvent`s (`sim/RollEvent.kt`): every hit, injury, risky roll (Dash, climb, wire,
dive, dangerous terrain) and morale roll reports its dice, which dice counted, modifiers, total and outcome. `ViewState`
carries the latest events, objective owners and the active unit's flags.


## The Court of the Seven-Headed Serpent (added)

Faction `Court` (rules from "Warbands of Trench Crusade"): Praetor, Sorcerer, Hunter of the Left-Hand Path, Hell Knight, Wretched (club / arquebus), Pit Locust, Yoke Fiend (club / muzzled shotgun) and Desecrated Saint, each with a default Battlekit, plus the Court armoury (Hellblade, Headtaker, Malebranche Sword, Ophidian Rifle, Serpent Assault Gun, Torture Instrument, Infernal Iron Armour, Crown of Hellfire, Restraining Muzzle, ...) as data for a later builder. Entries have `max` (the 0-1 / 0-3 limits); the picker has a faction filter and per-model add-ons (Musical Instrument, Crown of Hellfire, Combat Helmet, Gas Mask).

Modelled: DEADLY (3D6 injury), IMPERVIOUS armour (Infernal Iron), Headtaker ambush (+2 modifier vs a target that has not activated), Ophidian Rifle Unnatural Inversion, Law of Hell (a Wretched that takes an ELITE out is freed and not a casualty), Searing Flames (Crown of Hellfire), FIRE / SHRAPNEL / GAS extra Blood Marker (DEMONIC negates FIRE, helmet negates SHRAPNEL, mask negates GAS), and the Goetic Spells Blood Magic, Blessing of the Serpent Moon and Oracle Beast Cloak. Spells are cast automatically when the Blood Markers can be paid (own side's markers first; Demonic / Black Grail models are not a source).

Not modelled: Flying movement, Infiltrator deployment, Annihilator, Torturer, Torture Instrument rules, Arquebus Batter, and Wretched's DEMONIC-majority limit.

### Deadly Sins, Goetic Powers and Saint auras

The picker has a Deadly Sin choice for Court warbands; it decides which powers "Customize" offers and which aura each Desecrated Saint gets (the aura is an ability on the Saint, e.g. `desecrated-saint+aura-greed`). Powers are variant ids: `praetor+blind-rage+light-of-samael` (cost included, powers become abilities).

Cast Spell ACTIONs (`Action.Cast`, shown as "Spells" cards in play mode): Light of Samael (Injury Roll plus knock-back), Exquisite Pain, What is Yours is Mine, Burning Inferno (single hit roll then a blast injury roll ignoring armour on everything in the radius, friends included; no scatter), Charm of Acedia (next roll is a Success), Coveted Position (swap). Reactive or passive: Blood Magic, Blessing of the Serpent Moon, Oracle Beast Cloak, Too Proud to Fall, Shadow-walker, Black Heart, Blind Rage, Charge of Hatred, Lesser Mark of Cain, Forbidden Pleasures, Proud Defiance, Morphean Mind, Belly of the Beast, Eater of the Flesh, Body of Gold (GOLEM).
Auras: Wrath (+1 melee and Dash dice), Envy (no charging a model next to the charger's own warband), Lust (armour negated within 4", not IMPERVIOUS), Pride (+1 Blood Marker on enemies within 8" at the end of its activation), Sloth (Minor Hit becomes Down within 8"), Gluttony (-1 DICE within 8"), Greed (must charge the Saint).
Spells cost Blood Markers from non-Demonic models (the caster's side first). The AI casts Light of Samael, Exquisite Pain and Burning Inferno; passive and reaction spells fire automatically for everyone.

Also modelled now: Slavemaster (sacrifice, or a Yoke Fiend within 18" fights, shoots or moves toward the nearest enemy without hazards), Call of the Flesh (caster's activation ends; the opponent's next model must Move/Charge/Retreat toward it and cannot target it that turn), Uncaring Gluttony (removes a piece of Equipment for the rest of the game; `model(key+"+~gear")` is a definition without that gear), Left-Hand Path (after moving next to terrain, step to one of up to 6 other terrain-contact cells; no continuing move), Daemonium Meridianum (enemy Open/Dangerous ground within 6" costs double), Greedy Hearts (Blessing Markers, spent automatically: -1 injury die each, up to 2 per hit, or +1 die with 3 or more), Envious Eyes (a borrowed Sultanate item: variant tokens may now be weapon ids).

Still not simulated: the Left-Hand Path interrupt inside a charge; Blessing Markers are now drawn (pale pips on the right rim of the token, a pill in the sidebar). The calculator ignores auras and spells.

## Warband builder and saved rosters

`tc.engine.roster`: `Roster(name, models, budget)` (JSON via `Rosters.toJson/fromJson`, a list or a single roster) and `Rosters.validate`, which reports errors (over budget, 0-1 / 0-3 entry limits, Court needs a Praetor or Sorcerer, Wretched outnumbered by DEMONIC models, one Sin per warband, power slots and eligibility, power / Battlekit / weapon limits) and warnings (no LEADER, rules not simulated). Weapon limits (`limit` in weapons.json) only apply to Court warbands, since the Sultanate limits are not in the data yet. The budget defaults to 700 ducats and can be changed per roster.

App: the menu has "Warband builder"; every warband editor (builder, Play, Simulate) has Load / Save / Share and a budget control, and shows the checks live. Saved rosters live in private preferences (`RosterStore`); Share sends a readable list plus the JSON, and pasting that text into Load imports it. Validation never blocks a game, so you can still test illegal warbands.

## New Antioch

Eight entries (`models.json`, faction "New Antioch"): Lieutenant (0-1, Leader), Sniper Priest (0-2), Trench Cleric (0-1), Yeoman, Shock Trooper (0-5), Combat Engineer (0-2), Mechanized Heavy Infantry (0-3) and Combat Medic (0-1). The armoury is data (`ARMOURY:NA` tag on weapons and gear; limits in `limitBy`, restrictions in `REQ:` tags).

**Pricing.** Each entry's listed cost is the model's cost, so kit it "always has" is inside it: the Engineer is 35 + Engineer Body Armour 45 (the Shovel is free) = 80, the Medic 25 + Standard Armour, Gas Mask, Medi-kit and Misericordia = 65, Mechanized Heavy Infantry 45 + Reinforced Armour 40 = 85 or + Machine Armour 50 = 95 (variant id `mech-infantry+machine-armour+~reinforced-armour`). Entries with a free choice of kit start with a small default (the picker shows its total): Lieutenant pistol, sword and Standard Armour; Sniper Priest sniper rifle and knife; Cleric pistol and sword; Yeoman the 5-ducat Bolt-Action Rifle and a knife; Shock Trooper shotgun and sword; Engineer a shotgun; Mechanized Infantry a pistol and club. In the builder, "Customize" opens a Battlekit editor: every armoury item as a checkbox over the standard kit (`~id` in a variant id removes a default item), plus a Fireteam letter and the Yeoman's Trench Mole upgrade. The field-shrine, martyrdom-pills and troop-flag costs are Glory Points in the book and are counted as ducats here.

**Simulated:**
- AUTOMATIC (n attacks; later ones pick a new target within 6" of the first unless FOCUSED FIRE), Submachine Gun Quick Bursts (a second Shoot with the same weapon), RELOAD (ends the activation), RISKY weapons (a failed Success Roll ends the activation), Sniper Rifle Bull's Eye and Incendiary Grenade Liquid Fire (a Critical Success ignores armour).
- BLAST: one Success Roll, then an Injury Roll for every model within the radius that sees the target (friends next to a hit enemy too; no extra critical dice for them). SCATTER on a miss moves the blast 7 minus the roll in inches, in the direction that hurts the attacker's side most. Grenades are Ranged weapons with the GRENADE tag; Satchel Charges are used up (`ModelState.usedUp`). The AI will not throw a blast that catches its own side.
- Machine Armour: Standfast (Down becomes a Minor Hit), Bulky (charge bonus d3), no Trench Shield (validator). Engineer Body Armour: -1 injury die against SHRAPNEL, NEGATE SHRAPNEL. Heavy Ballistic Shield: COVER keyword (cover modifiers against ranged attacks). Martyrdom Pills: taken at once (-1 injury die, NEGATE FEAR).
- Shock Charge (two dice, keep the highest), Assault Drill and Battlefield Demolition (one HEAVY melee weapon / the Satchel ignore HEAVY).
- Special ACTIONS (menu entries with cost 0): Aim, God is With Us!, Hold Your Fire!, Treat, Set Mine, Fortify. Hold Your Fire! makes the opponent's next activation that model (`forcedNext`).
- Onward Christian Soldiers (NEGATE FEAR for friendly New Antioch models within 8" of a Cleric, applied to its melee attacks), Absolute Faith (no Blood Markers spent against a Sniper Priest's ranged attacks), Expert Medic, Finish the Fallen (needs `TARGET_LIVING`, also in the calculator), Despatch (Misericordia ignores armour on a Down target).
- Mines: Set Mine marks a terrain piece (up to 8" x 8") MINED; a model that moves into contact sets it off (a SHRAPNEL Injury Roll) unless it has NEGATE MINED; a Combat Engineer defuses it (Risky roll, automatic for the setter). A Shovel on Open ground gives COVER until the model moves, as does Fortify.
- Fireteams: Fireteam A/B abilities add the FIRETEAM keyword (up to two teams of two, validated). Concentrated Attack: when a member hits a target that its partner already hit this Turn, a Bloodbath costs 3 of the target's Blood Markers even if it is not Down.

**Not simulated (the builder warns):** blasts aimed at a point on the ground; mines triggered by a charge move; the AI does not use Hold Your Fire!, Set Mine or Fortify; Trench Mole INFILTRATOR deployment; Binoculars, Field Shrine, Mountaineer Kit and the Papal States Intervention Force variant.

Validation (`Rosters.validate`) adds for a New Antioch warband: a Lieutenant is required, at most two Fireteams of exactly two, Trench Moles 2 (3 once the rest costs 1,000), `REQ:` restrictions (ELITE-only items, Combat Medic's Misericordia, the Engineer's armour, Machine Armour only for ELITE and Mechanized Infantry, one per warband outside them), one armour and one shield per model, one Satchel per model, a Bayonet needs a weapon with a Bayonet Lug, and one HEAVY weapon per model unless STRONG.


## Animations, pacing and previews

`GameState.motion` reports every activation, move (with its path), attack (with its result and the target's earlier status) and special ACTION after it happened (`Motion`). `InteractiveSession` turns each into an `Fx` for the UI (`fxListener`), publishes a `Prompt.Watching` while the AI acts, and makes the game thread wait for the animation (`pace`: 1 normal, 0.5 fast, 0 none; no listener means no waiting, so tests and the simulator are unaffected). The board animates tokens along their path, draws a tracer for ranged attacks, a lunge for melee, and a flash with the result at the target; a caption names the AI's action. The NORMAL / FAST / NO ANIM button in the sidebar header changes the pace.

Choosing a unit to activate is now two steps: the first tap (on the map or its card) previews it, showing its Move and Dash cells and ringing every enemy it could shoot, charge or fight from where it stands (`InteractiveSession.preview`); a second tap or the Activate button activates it. The "Actions" chip opens a list of every attack and special ACTION available, and ends the activation from there too.

## Screen layout and No Man's Land (update)

- Landscape play screen is now three columns: **menu (left)** where units take their actions, the **map (centre)**, and a **permanent log (right)** with the latest two dice results on top and the event log below (newest at the bottom, auto-scrolling). The old floating roll toasts are gone; rolls appear in the log panel.
- The map controls (-, +, FIT, ?) moved from the map overlay into a tool row in the left panel; the scenario/turn/VP pill moved to the top of the log. The map is height-limited, so the narrower side panels give it all the room it can use. Portrait keeps the Action/Log/Units tabs.
- Animations are 10% slower than before (`base * 1.1 * pace`).
- Scenario I now uses `Board.fields(25, 15, dense = true)`: a ruined wall, extra cover, shell holes, wire in front of the centre objective and a second raised platform, all mirror-symmetric. Tests in `NoMansLandTest`.

## Camera, panels and icons (update 2)

- **Camera:** the map is drawn through a free camera (zoom + centre) instead of scroll views, so you can drag in any direction, including diagonally, and pinch to zoom. The panel buttons are −, +, ⤢ (fit).
- **Auto-follow:** when a unit acts the camera animates to it. Moves centre on the destination (zoomed to also show the start), self-targeted skills centre on the unit, attacks and targeted skills centre on the midpoint of both models, zoomed to fit them. The centre is clamped so the view never leaves the map.
- **Panels:** right panel is ~20% thinner and shows dice results only. Left panel is ~20% narrower; tabs are ⚔ action, ≡ log, ☗ units. Pace is ▶ / ▶▶ / ■, quit is ✕.
- **Preview card:** shows the unit's Move, Ranged, Melee and Armour, its state (healthy, down, blood, Tough used, acted), weapons with ranges, gear and abilities, then its reach and targets.
- **Animations:** a further 20% slower (total ×1.375 vs. the original).
- Many labels were replaced by icons (footer hints, mode chips, buttons).

## Warband builder and match setup (update 3)

- **Builder** (menu → Warband builder): opens on the list of saved warbands (cards with faction, subfaction, lineup, cost and legality; edit, duplicate, share, delete, import). A new warband starts by choosing its faction; the editor then shows only that faction's units. Phones get two tabs (Your warband / Add units), wide screens show both side by side. The top bar has the name, ducat budget with a progress bar, a legality chip (tap for the notes) and Save. Court warbands pick their Deadly Sin there.
- **Kit editor** (✎ Kit / ✎ Customize) works for every faction: weapons, armour, shields and equipment as checkboxes with prices, live cost and stats; New Antioch offers its whole armoury plus Fireteam and Trench Mole; Court elites also pick Goetic Powers. Only New Antioch has a full armoury in the data. For Sultanate and Court the options are the unit's base kit plus equipment shared by several units of that faction, and the validator warns that their armoury restrictions are not checked.
- The validator now rejects warbands that mix factions.
- **Match setup** (Play against the AI): scenario, **map** (the scenario's own, or any other map whose objectives fit, with a small preview; the choice is remembered), match ducats (500-1000), AI style, then two lists of warbands (yours and the AI's), saved ones plus four built-in samples. Each card shows name, faction, subfaction, lineup, cost and whether it is legal at the chosen ducats; illegal ones can't be picked. No editing happens here. "Warband builder" opens the builder and returns to the setup (choices kept) once a warband is saved.
- **Play screen:** previewing a unit shows its datasheet in the right panel (instead of rolls); activation is a round ▶ button in the footer.

### Model presets (builder)
A customised model in a warband is flagged **custom** with a Δ line listing what changed from its standard kit. The ☆ button names it and saves it as a **preset** (stored on the device, one name per variant); ★ marks a unit that matches a preset and shows its name. Presets appear as ★ chips under their model in "Add units" (tap to add, ✎ to rename or delete) and can be added to any warband of that faction.

## Gameplay UI changes (update 4)
- Previewing a unit frames the camera on it and every enemy it could target (zoomed so all are visible). The right panel shows the unit's datasheet, its reach, and a sheet for each possible target only (with the weapons that reach it).
- The selected unit's card is the activate button (it reads "Activate"); the round ▶ is gone.
- Once a unit is activated, the left panel's footer hint is gone (only error notes show).
- The Actions menu has icons per action (🏹 shoot, ⚔ fight, 🏃 charge, ✦ spell/special), a blue/red target token for actions aimed at a model, and "End activation" as the last item.
- Aiming at a target centres the camera between attacker and target at a zoom that keeps both on screen (also for attack animations).

## Gameplay UI changes (update 5)
- Aiming an attack shows a compact odds bar (target, weapon, range, HIT/WND/DWN/OUT) along the top of the map; the right panel shows the target's sheet.
- The turn/VP pill is a small overlay at the bottom-left of the map. Camera buttons (−, +, ⤢, ?) are small.
- No End button in the left footer during an activation (use Actions → End activation). A model with no move, attack or special ACTION available ends its activation automatically after a short pause.
- A second tap on a previewed unit no longer activates it; only the card's Activate button does.
- Units tab: tapping a unit shows its sheet (stats, current status, equipment) in the right panel.

## Flying, split moves and charges (update 6)
- **FLYING** (Praetor, Sorcerer, Pit Locust): moves, retreats and charges are measured through the air, in a straight line, over walls, rough ground and heights. The model must end on a free, passable cell. No climbing rolls and no falling injury; a Risky roll only when it ends a move on Dangerous terrain. A flying charge goes straight to the nearest free cell touching the target and cannot pass within 1" of another enemy.
- **Split moves (your side):** a Move can be spent in several steps until its Movement is used; so can a Dash (after its one Risky roll). Any other ACTION (shoot, fight, charge, retreat, spell/special) closes the open Move and Dash. The Move/Dash chips show the inches left. Move and Charge still exclude each other; Dash can come before or after either (tested: dash, then charge works).
- **Confirm moves:** tapping a destination draws the route on the map with its length and any risks; ✔ confirms, ✕ cancels, tapping another cell changes the choice.
- **Charges:** need line of sight, a target within 12" and a direct route (shortest path, not passing within 1" of other enemies). Aiming a charge draws the route (gold = covered by Movement, red = needs the dice) and shows the distance needed, the extra roll required and the chance of making it (Shock Charge, Machine Armour D3, HEAVY and Charge of Hatred are taken into account).
- The right panel shows the active model's sheet during its activation.

## Explanations and info links (commits 56-57)
- Every odds figure can explain itself: `Explain.attack/test/charge` build an `Explanation` (sections of lines with label, source, amount and kind, plus a result) from the same parts the resolver used (`ResolvedAttack.lines`, `AttackContext.hitParts`, `GameState.explainTest/explainCharge`). In the match screen the "ƒ" chips on the charge, test and odds bars open it as a dialog, and each target card has an expandable "How is this calculated?".
- The unit sheet lists the model's printed abilities and gives weapons and equipment an info link that opens the same panel as the warband builder (`InfoUi.kt`, `ItemInfo.rows`, `ModelInfo.abilities`).

## Simulate screen (this commit)
The Simulate screen no longer has its own model counter and kit dialog. Warbands A and B are picked like in the match setup (faction, then a saved or sample warband legal at the chosen ducats), each with its own AI style, scenario and game count. Warbands made in the builder, variants included, can therefore be simulated. The old editor in `MainActivity.kt` was removed.

## Builder variant picker
`WarbandEditor` shows a variant row when the faction has variants (`Variants.forFaction`): Standard or one of the Sultanate variants. `variantAllows` and `variantKitOk` decide which models and kit the catalog and the unit editor offer; `pickVariant` cleans the warband when the variant changes. The chosen variant is saved in `Roster.variant`, so it survives save, export and import, and is shown on the warband card.
For the Court the same row holds the seven Deadly Sins ("Sin of Wrath" to "Sin of Greed"), which is the Court's only warband flavour in the 1.0.2 book (it lists no Court variants). Choosing a sin works as before: it re-keys the warband's powers and gives each Desecrated Saint the matching aura. No rules were added.

## New Antioch variants

The variant machinery (`Variant` fields for budget/Glory shifts, kit limits, price overrides, granted rules) now covers the five New Antioch warbands; see the rules audit for contents. Simulator additions: Celtic Machine Armour charge, Bagpipes aura, Rapid Assault, Chewa and Hit and Run attack adjustments, Brave on Morale Checks, Inspiring Relic after a failed Risky Roll, and the Arise and be Healed, Away Serpents and Blessed Psalm specials. The builder shows the adjusted ducat and Glory budget and offers Fireteam C for Prussia (app code not compiled in the workspace).

## Base sizes

Models are 25, 30, 32, 40, 50 or 60 mm (`baseMm`). The grid stays one cell per inch and a model stays on one cell, but its base is a disc of radius `baseMm / 50.8` inches around the cell centre (`engine/.../sim/Sizes.kt`).

- **Clearance.** Two models need `clearance = max(1, floor(rA + rB + 0.65))` cells between their centres (radii in inches). 25-32 mm vs 25-32 mm is 1, which is the plain grid and unchanged. 50 mm vs a small base is 2, 50 vs 50 is 2, 60 vs 60 is 3.
- **Contact and engagement** (`GameState.near`, `touch`): "adjacent" now means within the clearance. A Praetor (50 mm) is engaged by a Janissary two cells away; a Move may not end in contact with an enemy by the same measure; a charger lands on a cell exactly at the clearance from its target and a Flying charge picks such a cell; Temporal Assassin and the Left-Hand Path use it too.
- **Placement** (`GameState.crowded`): a model cannot end a move, a charge, a deployment or a Time Slip where its base would overlap another model's. A model already overlapping (pushed there) may always step away.
- **AI:** its attack and exposure estimates use the grid distance as if both bases were one cell, so a big model is not mistaken for being out of reach.
- **Display:** tokens are drawn at 25mm = the one-cell token, scaled by base size; a tap on any cell under a large base selects the model.
- **Setup switch** "Base sizes" (`InteractiveSession(baseSizes = ...)`, `GameState.baseSizes`) turns all of it off for the plain one-cell grid.
- **Not modelled:** ranges, Line of Sight and blast radii are still measured from the model's centre cell, and a large base is not blocked by a model standing on a cell under it (only by its centre-based clearance).

## Undo and restart

`InteractiveSession` keeps every answer the player gives (`Step`s). Deploying a model, picking a model and choosing its action are *undo points*.
`undone()` stops the session and returns a new one with the same seed that **replays** every answer before the last undo point instantly (no prompts, no
animation), then waits for the player at that point again — so the opponent's moves since then disappear too, and the dice come out the same if the player
repeats the action. Replays rely on the engine and AI being deterministic for a seed (`UndoTest` checks that a replayed game reaches the same states as the original).
Models are recorded by id because a `ModelState` belongs to one run. `restarted()` starts the same match again with a new seed.
In the app: the ↶ button in the sidebar header undoes; ✕ offers *Restart match* and *Quit*; the game-over footer offers *Restart* and *New game*.

## Animations by kind of action

`Motion.Travel` carries `kind` (move, dash, charge, retreat), `Motion.Strike` a `StrikeFx` and `Motion.Special` a `SpecialFx`; `FxStyle` (engine) picks them from the weapon's
kind, tags and name or from the spell id, and `FxDraw.kt` (app) draws them from the animation progress alone.
- **Travel:** a Move leaves footprints; a Dash leaves afterimages and speed lines and starts fast; a Charge kicks up red dust, shows chevrons and ends in a burst; a Retreat backs off along a
  dotted trail. A tag over the mover names it ("CHARGE 7"").
- **Ranged:** pistol (short flash and tracer), rifle (tracer, smoke, recoil), sniper (scope closes, long tracer), automatic burst (one tracer per shot, more for heavier guns),
  shotgun (a spread of pellets), flamethrower (a growing cone, the target burns), grenade (lobbed arc, blast ring of its radius, gas clouds linger), artillery shell (high arc, big blast,
  flash), arrow (arcing shaft), spell bolt (fireball or holy bolt), lash.
- **Melee:** knife (quick double stab), sword (slash arc), heavy blade (wind-up and cleave), spear/polearm/bayonet (thrust), club (chop), heavy hammer or flail (glowing wind-up, ground-shaking smash
  with cracks), claws (three rakes), scourge (whip). Heavy weapons shove the target harder. Fire adds orange, gas green.
- **Spells and special ACTIONS:** blessing (halo and rising light), healing (green crosses), aim (closing reticle), commands (sound waves), blood (falling drops), gaze (an eye and a beam),
  portals (whirls closing and opening), light (rays and beam), devour (jaws), dig (flying earth), torture (lashes), battering ram (force wedge), elemental change, and a violet curse for any other Court spell.
`FxStyleTest` checks that every weapon in the data gets a look and that the main weapon types are told apart.

## Tournament map generation (v1.1)

The map layer now follows `docs/map-audit-v1.1.md`.

- **Terrain features.** Every piece on a table is a `TerrainFeature` (stable id, kind, explicit cell boundary, objective marker, fixed flag, setup order and player). The cell grid is still what movement and sight read; `Board.featureAt(cell)` says which feature a cell belongs to. Kinds: ruined building / corner / tower, raised ground, trench corridor, crater field, barbed wire, swamp, stream, lava, landmark, linear cover, cover cluster, sight blocker, smoke.
- **Cover** is the v1.1 contact rule, in the shared engine: a piece at least ½" high, touching the target's base, between shooter and target, at least as wide as the base (40mm needs 2 cells of cover, 80mm 4). A barrel across the table is no longer cover.
- **Smoke** blocks sight at any height, never changes movement, gives no cover (`Board.isSmoke`). No table has any (SCENARIOS-17, Christian 2026-12-23).
- **Objectives** are terrain pieces (sandbag rings, redoubts, ruined buildings). The marker is a point on the piece; the whole piece is the objective area; models inside count, models within 1" outside do not. Ties leave an objective uncontrolled (the bundled text does not settle it). Tables with bare objective points (the legacy tables) keep the 3x3 area.
- **Setup.** `Maps.setupPlan` gives an alternating placement order with the five objective pieces first. `MapLayout.fixedTournamentLayout` marks prebuilt layouts. A piece can stand on another (`Placement.onTopOf`); the lower piece is then fixed.
- **Generator.** `MapGenerator.generate(MapProfile, seed)` builds a table and validates it, retrying up to `maxAttempts`; it returns `MapGenSuccess(layout, report)` or a structured `MapGenFailure(reasons)`. Same profile and seed always give the same table. `SQUARE_36` (the book's table, strict checks) has its own build, `buildStrip` (SCENARIOS-7 P4): the protected objectives, a platform at 5"-6" and one at 3", a ruin, wire, broken ground and a landmark, each with its half-turn twin, then extra pieces and cover while there is room. `LEGACY_43x37` and `SQUARE_48` keep the older build (five halls first).
- **Validator.** `MapValidator.validate` runs hard checks (zones clear, symmetry, objectives first and fixed, openings, trench width, unreachable cells, three route families for 32/40/50mm bases) and a soft score: movement 25%, cover/LOS 25%, objective 20%, fairness 20%, visual 10%, each with its reasons. Movement uses the engine's own search (`GameState.probeReach`); sight and cover use `Board.hasLos` / `Board.targetInCover`. Openings: a base needs an opening of at least half its width, so 1" passes up to 50mm and 60mm/80mm bases need 2".
- **Tables.** Five generated No Man's Land tables (Burnt Convoy, Angel's Rest, Four Towers, Buried Sap, Redoubt Hollow) are rebuilt from their seeds on first use. The six places are in `Places.kt`; Scenario I's own table is the Crossroads.
- **JSON.** `MapIo` writes schema 4 (the placements, each with its piece in full; SCENARIOS-16) and reads schemas 2 and 3 (features with ids, kinds, cells, markers; gameplay apart from the drawing hint) and the first unversioned format.
- **App.** Objective pieces are outlined in gold, smoke is drawn as haze, and the map preview has "Show analysis": score by category with reasons, cover cells, ground a 60mm base cannot cross, the three routes and the longest firing lanes.

## Moving through friends

Models move, dash, retreat and charge through friendly models, but cannot stop on one (or overlap one). Enemies still block the way and keep their 1" exclusion. The route search keeps friendly cells as transit-only; a move that stops part way (failed Risky climb or wire, a fall, a mine) ends on the last free cell of its route. A charge that falls short likewise never stops on a friend. Flying models were already unaffected. Tests: `AllyMovementTest`.

## Charging round the target

Comprehensive Rules, Charge Moves: a charging model must stop as soon as it touches its target, *unless carrying on with its move allows it to stay in contact with the target and finish within 1" of any other enemy models*. The engine implements this as an optional last stage of a Charge:

1. The Charge Bonus is rolled and the model walks the shortest route to first contact (`chargePlan`: no climbs, no Dangerous ground, never within 1" of another enemy before contact).
2. If the roll covered the whole route and there is movement to spare (`total - plan.cost`, so standing-up halving, Machine Armour D3 and Shock Charge all apply), `GameState.chargeWraps` lists every cell reachable from the contact cell with that spare movement where the model still touches the target and also touches at least one other enemy. Every step of the path stays in contact with the target. Passing within 1" of other enemies on the way is allowed (the interposing-enemy limit applies only before contact). Difficult ground costs double; climbs, drops of 3" or more and Dangerous ground are left out, as for the rest of a charge; a model or wall in a cell blocks it, and the model never finishes on a friend.
3. The side's chooser decides (`BloodChooser.chargeWrap`): the AI wraps when its best melee prospects there, less the exposure to the extra enemies, beat staying at first contact; a human gets `Prompt.ChargeWrap` (tap a highlighted cell, or "Stay here"). Without a prompt (tests, `blessingPrompts = false`) the model stops at first contact as before.
4. The move is one animated travel (`Motion.Travel`, kind "charge"); the log notes "then circles to x,y". Diving Charges, Charges over obstacles (MOVE-28) and flying models do not wrap.

Tests: `ChargeWrapTest`.

## Main menu and options (app)

The main menu has two groups: **Play** (play against the AI, warband builder) and **Simulators** (warband vs warband, odds calculator), plus **Options**. Options are kept by `Settings` (private preferences "options") and apply to new matches: animation speed, asking before spending Blessing Markers, charging round the target (Ask me / Automatic, which uses the AI's choice / Never; `InteractiveSession.chargeWrapMode`), confirming before leaving a match, keeping the screen on, full screen and landscape lock in matches, defaults for new games (AI style, ducats, base sizes, simulator games per run), clearing saved warbands and presets, and a reset.

## Sin Markers as a shared pool; Black Heart

Sin Markers (1.1) belong to a side, not to the model that holds them: a Goetic Spell is paid by removing Sin Markers from any friendly DEMONIC models (the "spell pool", `GameState.spellPool`), wherever they stand and whether or not they see the caster.

- **Choosing who pays.** `BloodChooser.paySin` names how many markers each holder gives up. The engine asks only when the choice matters (more than one holder and more markers held than the cost) and falls back to the holders with most markers if the answer is invalid. In a live match `Prompt.PaySin` highlights every holder on the map: tap a model to take one marker from it (a further tap clears it), or use the + / - buttons, then "Pay"; "Let the game choose" takes the default. Casting a spell (the Cast Spell ACTION) and Black Heart both ask; the automatic ones (Shadow Walker, Blood Magic, Too Proud to Fall...) take markers by the default rule. The AI always pays by the default rule.
- **Black Heart** (Spell, cost 1, ELITE, limit 2): "before taking a Success Roll or a Risky Success Roll for the spellcaster, add +1 DICE". It now costs 1 Sin Marker from the pool (it still cost a Blood Marker in the earlier build) and can be cast once per Activation before any Success Roll of the caster: a Risky Success Roll (Dash, climbs, Aim, Treat, Diving Charge...), the hit roll of a Shoot or Fight, and the rolls of Purge, Set Mine, Battering Ram, Torture and Necrotic Gaze. A human is asked (`Prompt.CastBlackHeart`, with the chances without and with it, and the Sin Markers the warband holds) and then pays as above. The AI casts it when the extra die raises the chance by at least 10 points. The odds shown for a roll still do not include it; the roll's explanation says it may be cast. **At will:** while choosing an action, the Black Heart card (shown whenever the active model can still cast it and the pool has a Sin Marker) arms it (`InteractiveSession.blackHeartNext`, `PickAction.blackHeartSin`): the next Success Roll of that model gets the die without a prompt, paying as above. It is cleared when cast and when the next model is picked, and is saved in the undo record. Speak a Blessing and Devour the Guilty on a friend now offer it too. While a Move, Dash or Retreat is being planned, the route bar also has a **♥ Black Heart** button (when the model can cast it and the route needs a Success Roll): pressing it arms Black Heart and the odds on the bar include the extra die (`GameState.routeTests(..., heart = true)`, on the first roll of the route only). The Dash odds now include Agile too, as the roll does.

- **Mortal Suffering is a choice.** The rule says a friendly DEMONIC model that would place a Blood Marker next to an enemy *can* place a Sin Marker next to itself instead (Avaritian Audit is worded the same way). The engine used to force the swap, so a Court player who hit a Lieutenant with Burning Inferno saw no Blood Marker from the injury and none from FIRE, with only a log line explaining why. `BloodChooser.mortalSuffering` now decides each placement: the AI and a non-prompting session still take the Sin Marker (as before); a human is asked (`Prompt.MortalSuffering`: Blood Marker on the enemy / Sin Marker for the model, with "Always Blood" and "Always Sin" shortcuts) unless `SufferingMode` says otherwise (Options: "Sin Marker instead of Blood Marker": Ask me, Sin Marker, Blood Marker). Burning Inferno on a model it reaches asks once for the injury's marker and once for FIRE's. Perversion of God's Laws (the *opponent's* option on a friendly Demonic model) is still applied automatically.

Tests: `SinPaymentTest`, `BlackHeartPromptTest`, `MortalSufferingChoiceTest`, `MortalSufferingPromptTest`.

## Explanations on roll results

Every dice result (`RollEvent`) carries `explain`, built only while a UI listens (`rollListener`). Its sections are: one per rolled step (the dice as rolled, with dropped dice in brackets, the dice pool and its chance to pass before rolling; the first step also lists what changed the dice at the table: Black Heart, Blessing Markers spent, Blood Markers spent by the defender, being devoured, Charm of Acedia), followed by the calculation behind the odds: for an attack the same hit and injury breakdown as the odds card, for Risky rolls of Dash, Aim, Treat, Fortify, prayers, climbs, wire, Charge of Hatred and Diving Charge the test explanation. In the right-hand panel each roll card ends with "How is this calculated?", which opens that explanation.

## Spending enemy Blood Markers on any Success Roll

Rule (Comprehensive Rules, Spending Blood Markers): every time a Success Roll is taken for a model with Blood Markers, the opponent may spend any of them for -1 DICE each. Attacks already had this step (`BloodChooser.spendOnAttackRoll`, the hit roll). Success Rolls that do not attack a model (Dash, climbs, wire, Aim, Treat, prayers, Charge of Hatred, Diving Charge, Set Mine, Purge and so on; also Battering Ram, Torture and Necrotic Gaze) now give the opponent the same window through `BloodChooser.spendOnTest`, asked before the roll and before the roller's own Black Heart so that the Black Heart decision sees the real pool. The answer is capped at the markers held (1 for Morphean Mind). A live match shows `Prompt.SpendOnTest` with the chance of success for each number spent; it can be switched off in Options ("Ask before enemy Success Rolls", `InteractiveSession.askBloodOnTests`). The AI spends when the chance lost, weighed against 30% of the model's cost, beats what the markers would be worth later. The spent markers show in the roll's explanation. Tests: `BloodOnTestTest`, `BloodWindowPromptTest`.

## Terrain properties shown only while planning a move (app)
The map draws what is physically on the table (walls, trench boards, barrels, crates, rubble and the other obstacles) all the time, and with it the height of every level (APP-205): a tint, lighter above the table and darker below it, and one number per level, the height a model stands at there (`LevelLabels` in the engine module chooses where, `LevelTags` draws them at one size at any zoom; two levels mirrored across the table are numbered alike, and numbers keep clear of the bases and of a path being laid, APP-231). Table level has no number; the ruler of a move says its height. What the ground does to a model (Difficult and Dangerous ground with their colours and badges, the cover and sight-blocker outlines, the heights of obstacles nobody stands on, sheer-face edges) is drawn only while the player is planning a Move, Dash, Charge or Retreat: when the Move or Dash button has been pressed, a route waits for confirmation, a Charge is locked in, a charge can wrap round its target, a unit's reach is previewed before it is activated, or the `?` key is on. The rule is `TerrainView.propsVisible` in the engine module (tested in `TerrainViewTest`); `BoardPane(props = ...)` and `drawTile(props = ...)` carry the switch; the table builder always draws everything. At small zoom Difficult ground is marked with amber strokes and Dangerous ground with a red cross, so the two stay apart without the badges. The confirmation bar of a route says how many of its cells are difficult.

How the tile rule is tested: `TileLook.marks` (engine module) says which marks a tile shows for its terrain, heights, zoom and `props`; `drawTile` paints exactly those marks. `TileLookTest` checks the rule without a screen. `app/src/test/.../TileDrawTest` (Robolectric, native graphics) draws single tiles into a bitmap and compares pixels: with `props` off Difficult and Dangerous ground and the cover and blocker tints look exactly like open ground, while walls, trench boards, barrels and the height tint stay; with `props` on they differ. Run it with `./gradlew :app:testDebugUnitTest` where the Android SDK is installed (the first run downloads Robolectric's framework jars, about 350 MB). `:app` only joins the build when `ANDROID_HOME` or `local.properties` points at an SDK, so `:engine` still builds anywhere. Checked: the app compiles, `assembleDebug` builds a 10 MB APK, and all 10 pixel tests pass with real native graphics; breaking `drawTile` on purpose fails them.

## Drawing and test speed
- The map is two canvases. The terrain layer is drawn once in map coordinates and does not read the camera: panning and pinching only move and scale the finished layer on the render thread (`graphicsLayer`), so zooming out to see the whole map repaints no tile on the UI thread. It is redrawn only when the table, the highlighted cells, the objectives, the properties switch or the icon level (cells of 22 px or more show icons) change. The unit tokens are a second canvas, so their 60-per-second pulse repaints only that layer. `TileLook.marks` hands out shared, pre-computed sets, so a redraw allocates nothing per tile. (An earlier build culled tiles to the screen and redrew them each frame; that cost grew with the part of the map in view and was the cause of choppy zooming.)
- Engine tests run in parallel JVMs: half the cores, at most 4 (`-PtestForks=N` overrides, `1` runs one at a time). On a 2-core machine two forks took the 525-test suite from 511 s to 412 s.
