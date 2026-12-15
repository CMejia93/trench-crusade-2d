# Phone tests: Christian's backlog (step by step)

**What this is.** Every check that needs a real phone, and only those. Christian runs them; agents never do. Each test is a numbered list of steps: do the step, then compare what you see with **Expect**. A test passes when every step matches.

**Before a session.**
1. Get the newest APK: on the PC run `tools/get-apk.ps1` (copies the APK of the latest green CI run to `build/apk/trench-crusade-sim-debug.apk`), or download it from GitHub > Actions > the newest green run > Artifacts.
2. If the phone has a copy built in Android Studio, uninstall it first (the CI APK is signed with a different key; the same applies the other way round).
3. Install the APK and open "Trench Crusade 2D Alpha".
4. Tests are grouped by screen, so one session can cover a whole group. "A game" means Play against the AI, any scenario, unless a test says otherwise.

**Reporting.** Tell the coordinator in the project chat, by ID:
- "APP-1 passed": the test is removed from this file.
- "APP-1 failed at step 2: the ruler never appears" (a screenshot helps): the failure becomes a finding in `06-findings.md`, and the test stays here until the fix is in and it passes.
- "APP-1 skipped": no change.

**For agents.** When your work needs a phone check, add a test here at the end of the task (with the other project docs): next free ID from the top of `06-findings.md`, the `[PHONE]` tag, the commit, then numbered steps with an **Expect** for each, written for someone holding the phone, not reading the code. Put it in the right group. Remove a test only when Christian says it passed.


**Priority order (Team account audit, 2026-12-14).** 72 tests are open. Do them in this order; groups 1 and 2 decide backlog work, the rest confirm things already shipped.
1. **Unblock backlog items:** APP-39 (L1) (its numbers decide whether APP-39 L3-L5 are needed); APP-28 (H3), APP-28 (H4, H5) and APP-54 (APP-28 H7 deletes the Classic layout only after these pass); APP-38 (APP-36 S5 tuning waits for it); APP-13 step 5, phase 6 on the lowest-end phone.
2. **Things you meet in every game, newest first:** APP-44 (both parts), SIM-18, APP-40, SIM-17, APP-30 (A2, A3), APP-3, APP-24, APP-5, APP-11, MOVE-2.
3. **Faction rules in play:** the SIM-* tests, when you next play that faction.
4. **Warband Builder screens:** the BUILDER-* and RULES-* tests (their logic is covered by unit tests; the phone check is mostly how they look).
5. **Install and app:** BUILD-8, BUILD-3a and APP-10 are likely passing already if you have been installing CI APKs with `tools/get-apk.ps1`: report them passed once you have looked. BUILD-9 and BUILD-11 need a deliberate check.
Steps marked *(audit 2026-12-14)* were corrected because later work changed what you should see.

---

## A. Install and app

### BUILD-8: APK from GitHub installs
From: CI (c72c12f, cfb1fdb, 464b34b).
1. On the PC run `tools/get-apk.ps1`. Expect: it reports a commit and copies `trench-crusade-sim-debug.apk` to `build/apk/`.
2. Uninstall any Android Studio copy of the app from the phone, then install this APK. Expect: it installs and opens with no "app not installed" error.
3. Open GitHub > Actions. Expect: the newest push to `main` has a "Quick tests" run, and a green run has a "Debug APK" artifact.

### BUILD-9: APKs reach Google Drive (PC and phone)
From: BUILD-9 (see `docs/fixed-bugs.md`).
1. On the PC run `tools/get-apk.ps1`. Expect: it prints `APK:`, `Info:`, `History:` and up to 5 history file names, and no "Drive for desktop is not running" warning.
2. Open your Google Drive folder for `apk` (drive.google.com > Computers, or the folder you linked). Expect: within a few minutes it holds `trench-crusade-sim-debug.apk`, `trench-crusade-sim-debug.txt` and a `history` folder with the same 5 files as `build\apk\history` on the PC. Builds removed from history are in Drive's trash.
3. Open the `.txt` in Drive. Expect: it names the same commit as step 1.
4. On the phone, open Google Drive, download `trench-crusade-sim-debug.apk` from that folder and install it. Expect: it installs over the CI build and opens.
5. Quit Drive for desktop (tray icon > settings > Quit), run `tools/get-apk.ps1` again. Expect: the warning "Drive for desktop is not running..." prints and the files are still in `build\apk`. Start Drive for desktop. Expect: no new upload is needed or it uploads within a few minutes.

### BUILD-11: the calculator is current
From: BUILD-11 (74d4792).
1. Open the app's Odds Calculator. Expect: it opens, and the line under the title shows the rules version and a count of pilot models.
2. Pick an Attacker, a Weapon and a Target. Expect: the chances and "How it was worked out" fill in, as before.

### APP-10: App name and icon
From: commit112.
1. Look at the app icon on the home screen. Expect: label "Trench Crusade 2D Alpha"; icon is a crusader cross with barbed wire (not the official logo).
2. Open the app. Expect: the title on the main menu and in the game reads "Trench Crusade 2D Alpha".

### BUILD-3a: Version number in Options
From: BUILD-3a (the commit after cf05955).
1. Install the newest CI APK over the one already on the phone (no uninstall). Expect: it installs as an update.
2. Open Options and scroll to About. Expect: a line "Version 0.2.N (N)", N being a number above 136.
3. Install a later APK the same way. Expect: it installs over this one, and N is higher.

## B. Lobby and quick match

### APP-17: Lobby in landscape and portrait
From: APP-16 (landscape lobby).
1. Hold the phone in landscape. Open Play against the AI. Expect: three panes; the Start button is visible without scrolling; nothing is hidden behind the notch or camera.
2. Pick a table from the dropdown. Expect: the map preview fits the height of the screen; you don't need to scroll past the map to reach the warbands.
3. Switch between the You and AI tabs. Expect: the warband cards are compact and readable at arm's length.
4. Turn the phone to portrait and repeat steps 1-3. Expect: everything is still reachable and Start is always on screen.

### APP-15: Quick match
From: APP-14.
1. Main menu > Play > "Quick match". Expect: a screen with one chip per size (700, 800, 900, 1,000).
2. Look at the chips. Expect: a size with fewer than 2 legal warbands built for that size is greyed, with a line saying how many you have and a "Warband builder" button.
3. Pick 700 and tap "Roll the match". Expect: a briefing card with the scenario, a table picture, "You: <warband> (<faction>)" vs "AI: <warband>", and your edge.
4. Tap ↻ Reroll a few times. Expect: the scenario, table, warbands or edge change; the two warbands are never identical and usually from different factions.
5. Tap ▶ Start. Expect: deployment starts with you placing models; ⚡ Deploy rest places the remaining ones.
6. Finish or concede the game. Expect: Game Over offers "Play again" as another quick match at the same size.
7. Leave and reopen Quick match. Expect: the size you picked last time is selected.

## C. Warband Builder

### BUILDER-1: Kit that hides other kit
From: commit121.
1. Sultanate > add a Brazen Bull > tick Great Hammer/Maul. Expect: Great Sword/Axe and Marid Shovel disappear.
2. Court > Praetor > tick Great Sword/Axe. Expect: Sword/Axe and Trench Shield are still offered.
3. Sultanate > Lion of Jabir. Expect: only Royal Lion x2, Armour and Wind Amulet are offered.
4. Sultanate (House of Wisdom) > Takwin Homunculus. Expect: only Formulas and Secrets. Tick Human Hands: Sultanate Weapons and Trench/Fire Shield appear. Untick, tick Seal of Solomon instead: Equipment appears.
5. Takwin with Human Hands + Additional Arm. Expect: a third 1-Handed Melee Weapon can be picked.
6. Prussia > Yeoman. Expect: Trench Mole is listed among ability upgrades (no checkbox); with 2 Moles in the warband it disappears (3 at 1,000 ducats); no Machine Armour, Knighthood or Ducal Winged Armour.
7. New Antioch (Éire). Expect: no HEAVY weapon and no Reinforced/Machine Armour except on the MHI. Alba: a Lieutenant can take a Great Sword together with a Sword/Axe.
8. MHI > tick Machine Armour. Expect: Reinforced Armour is unticked. Untick Machine Armour: Reinforced Armour comes back.
9. Tick a Shotgun on any model that can take one. Expect: Bayonet appears. Tick a Musical Instrument: Bagpipes/Carnyx appear.
10. Open the editor on a full warband and tick several items. Expect: each tick feels instant.
11. Sultanate > Yüzbaşı with a Halberd-Gun. Expect: the Halberd-Gun is listed once.
12. Start a game with a Takwin that has Additional Arm. Fight with it. Expect: three attacks, the last at -1 DICE. Shoot: a second Shoot with the other gun is offered.

### BUILDER-2: Sipahi and Court Keywords
From: b1ac976, 7fc8c93.
1. Sultanate (Defenders of the Iron Wall). Expect: three Sipahi entries (Great Sword; Polearm and Shield; Pistol and Sword/Axe), each 110 ducats.
2. Add one Sipahi, then try to add another. Expect: the second is refused.
3. Open the Sipahi's editor. Expect: nothing to buy; the Keywords line has no ARTIFICIAL; kit shows "Jezzail (Martial Prowess)" and, on the first entry, "Great Sword (Martial Prowess)" without HEAVY.
4. In a game, Charge or Fight with the Sipahi. Expect: it can still Shoot afterwards.
5. Court: open a Pit Locust and a Desecrated Saint. Expect: LIMITED POTENTIAL. Open a Wretched and a Yoke Fiend: UNPROMOTABLE.

### BUILDER-3: Burning Inferno is printed, not bought
From: 054dd2c.
1. Court > Sorcerer. Expect: Burning Inferno is under "Printed on the profile", not among the Goetic Powers to tick, and 3 other powers can still be ticked.
2. In a game, activate the Sorcerer. Expect: no Shoot with Burning Inferno; a Cast Spell ACTION with 1-3 Sin instead.
3. Arm it with 1, 2 and 3 Sin. Expect: the area preview grows with the Sin paid.

### BUILDER-4: Abilities shown as abilities
From: 254f2c2..456217a.
1. Open Praetor, Sorcerer, Pit Locust, Desecrated Saint and Brazen Bull. Expect: no "FEAR" or "TOUGH" row under Equipment; they are in the Keywords line.
2. Open Lieutenant, Trench Cleric, Yüzbaşı, Janissary, Sniper Priest, Combat Engineer and Sultanate Sapper. Expect: no TOUGH, NEGATE FEAR, Aim, Hold Your Fire, Set Mine or Mehterân rows under Equipment or "Upgrades you can buy"; they are under "Printed on the profile".
3. Sorcerer. Expect: "Auxilia Sorcerer" among the ability upgrades; no "LEADER" under Equipment.
4. Hunter of the Left-Hand Path and Hell Knight. Expect: their spells only under "Printed on the profile".
5. Expect still among the ability upgrades: Hell Knight "Corpse Candles (FEAR)", Lion of Jabir "Royal Lion (FEAR)/(CLEAVE 2)", Azeb "Light Skirmishers", Silahdar "Janissary Veteran (Mehteran)". Pit Locust shows Insectile Stingers with its abilities; Sipahi costs 110.
6. Scripture Guardian. Expect: Reinforced Armour and Combat Helmet shown "always"; price 7 Glory plus its weapons.
7. In a game, open the Warlock, Sin Eater, Guardian, Biologist and Observer. Expect: their Armour is listed under Equipment, with the same Armour value as before.
8. Prussia > add a Yeoman. Expect: no rifle, 30 ducats. Tick "Bolt-Action Rifle" (5): it hides Machine Gun and Pistol. Untick it: they return.

### BUILDER-5: Trench Pilgrims
From: acdb31a.
1. New warband > "Choose a faction". Expect: Trench Pilgrims with a candle icon. Create one: a warning until it has 1 War Prophet.
2. Add each entry. Expect: added bare at its printed price: War Prophet 90, Communicant 100 (Communicant Cross shown always), Castigator 50, Trench Pilgrim 30, Stigmatic Nun 60 (0-4), Ecclesiastic Prisoner 20, Anchorite Shrine 140 with Bonebreaker Mace and Catherine Wheel and nothing to buy.
3. Look at the armoury. Expect: Machine Gun, Sniper Rifle and SMG cost 2 ☼; Martyrdom Pills 20 ducats. In a New Antioch warband the same items show New Antioch's prices.
4. Castigator and Trench Pilgrim. Expect: Zealot Strength (+5) among ability upgrades; the Pilgrim also shows Martyr Penitent (+15, model 45). Give a second Pilgrim Zealot Strength: refused.
5. Stigmatic Nun. Expect: only Pistol, Automatic Pistol and Warcross among Ranged/Grenades. Ecclesiastic Prisoner: only the Martyrdom Device, then the Minenhelm.
6. War Prophet, Castigator and Prisoner. Expect: their abilities are under "Printed on the profile".
7. Mercenaries. Expect: Communicant Anti-Tank Hunter, Observer and Scripture Guardian (Glory).
8. Sultanate (House of Wisdom). Expect: one New Antioch and one Trench Pilgrims item offered to its models. Court (Envy) Hell Knight: can borrow Trench Pilgrims kit, with a ducat cost.

### BUILDER-6: Mercenaries
From: 46f33a0.
1. New Antioch > Mercenaries. Expect: Witchburner 6 ☼, Mendelist Ammo Monk 2 ☼, three Mamluk Faris entries (Great Sword; Polearm and Shield; Pistol and Sword/Axe) at 4 ☼.
2. Add one Mamluk, then a Mamluk of another loadout. Expect: the second is refused.
3. Sultanate. Expect: the three Mamluk Faris entries. Defenders of the Iron Wall: listed next to its Sipahi.
4. Trench Pilgrims. Expect: Sister of Saint Cosmas 2 ☼, Witchburner and Ammo Monk.
5. Add each Mercenary. Expect: added with its kit, nothing to buy, 0 ducats; Witchburner and Ammo Monk show no "not simulated" warning any more (SIM-3 simulates them); the Mamluk Faris may still warn, because its Raiding Party deployment is not simulated. *(audit 2026-12-14)*
6. New Antioch (Éire Rangers) > add a Scripture Guardian or Witchburner. Expect: no Reinforced Armour error.

### BUILDER-11: Cavalcade of the Tenth Plague
From: 93541b5.
1. Trench Pilgrims warband > variant. Expect: "Cavalcade of the Tenth Plague" offered; pick it.
2. Add a Communicant. Expect: 5 ☼ and 0 ducats. Add three Ecclesiastic Prisoners: the third is refused.
3. Trench Pilgrim. Expect: no Martyr Penitent (Zealot Strength still there); Heaven Awaits shown. War Prophet: Day of His Wrath instead of Laying on of Hands, with a "not simulated" warning.
4. Stigmatic Nun. Expect: Blood of the Lamb (STRONG, +5; a second is refused) and Hyssop Weave (10).
5. War Prophet, Communicant, Castigator. Expect: Hyssop Weave offered. Trench Pilgrim: not offered. Buy Weaves until a fourth: refused.
6. Every PILGRIM model, Anchorite Shrine included. Expect: Sacrificial Lamb (5). Prisoners and Mercenaries: not offered.

### BUILDER-12: Factions from audits 4-15
From: c15d4a0..f2183aa.
1. "Choose a faction". Expect: Procession 🔔, Heretic Legions 🔥, Heretic Naval Raiders ⚓, Black Grail ☣. Create each: a warning until its leader is in (Lazarist Prophet, Heretic Priest, Heretic Captain, Lord of Tumours or a Plague Knight).
2. Saint Methodius > Shrine. Expect: 6 Anchorite guns (picking one removes the Catherine Wheel) and Anchorite kit; MG shows 50 ducats, not 2 Glory.
3. Procession. Expect: the Communicant shows Iron Capirote and Gas Mask "always" (100). Wrath of God variant hides ranged weapons and armour. Lazarus variant offers the Leper-Knight. Flock's Communicant has no ELITE.
4. Heretic Legions. Expect: Anointed show Reinforced Armour and Infernal Brand "always" (95); a second Artillery Witch only at 1,000; Ghosts offer the Barbed Wire Banshee and no Mercenaries; Avarice shows one New Antioch and one Sultanate item and refuses a model under 80.
5. Naval Raiders. Expect: Unseen Advance only on non-ELITE models (3 at most); SMG 25 ducats, MG 50. Choir: needs a Leviathal Chorus on one Chorister (40mm, LEADER). Shoal: Sacrificial Blades on the Anointed; HEAVY guns refused.
6. Black Grail. Expect: Thralls list only Grail Strains; Plague Knights one Rank each; the Amalgam shows Gluttonous Arsenal "always" and only Bombardment Horde. Dirge: offers Bereaved and Executor, no Lord or Amalgam.

### BUILDER-13: Entry restrictions
From: a689e1f, 738d302.
1. Court (Pride) > Sorcerer. Expect: no Lightbringer Rifle, no Ranged Weapon or Grenade offered.
2. Court, any Sin > Pit Locust. Expect: only its Crown of Hellfire offered. Wretched: no Sin kit over 10 ducats, no Glory item except the Cruel Helmet.
3. Desecrated Saint. Expect: no Grenade or Rocket-Propelled Grenade; still offered Troop Flag, Glorious Light, Lance of Asmoday, Usurper's Saw-Wire, Desidian Matchlock, Tormentor Chain.
4. Court (Lust) > Yoke Fiend without a Muzzle. Expect: no Shield offered.
5. Sultanate > Brazen Bull. Expect: no Bayonet offered.

### BUILDER-14: Cloak of the Morningstar
From: 6a7b5a5, c8364e0.
1. Court (Pride) > Praetor > tick the Cloak. Expect: its armour is swapped out.
2. Untick it on the Praetor and tick it on the Saint. Expect: allowed. Now tick it on the Praetor as well: refused (only one Cloak).
3. Hell Knight. Expect: Cloak not offered; keeps Infernal Iron Armour.
4. Court (Envy). Expect: the Saint can tick the Iron Maiden Flail; a Hell Knight can tick Craven Vassalage.
5. Sultanate (Defenders of the Iron Wall) > Janissary Officer. Expect: Regimental Kaşık offered.

### BUILDER-15: Power classes
From: d2de5b6.
1. Court (Pride) > Sorcerer. Expect: Proud Defiance and Wounded Pride sit under "Goetic Powers n / 3" with the spells and count towards the 3; Burning Inferno stays under "Printed on the profile".
2. Sultanate (House of Wisdom). Expect: Alchemist shows "Secrets of the House of Wisdom"; Homunculus shows "Alchemical Formulas" (not Equipment).
3. Alamut Assassin. Expect: "Art of Assassination".
4. Black Grail. Expect: Grail Thrall shows "Grail Strains"; Plague Knight shows "Plague Knight Ranks".
5. In a game with a Sorcerer that bought powers. Expect: the side panel lists them under GOETIC POWERS.

### RULES-4 and RULES-5: Rocket-Propelled Grenade and Bayonet Lug
From: f43e3be, 45eab02.
1. Builder, Court warband, add a Sorcerer, open its kit. Expect: the Rocket-Propelled Grenade is offered; Pistols and other Ranged Weapons are not.
2. Builder, Sultanate warband, a Janissary with a Jezzail and no other gun, open its kit. Expect: no Bayonet offered.
3. Give the same Janissary a Musket. Expect: the Bayonet is offered and the warband saves without an error.

### RULES-1: Borrowed kit priced by the armoury it comes from
From: the RULES-1/RULES-3 commit.
1. Builder, Sultanate, House of Wisdom variant, add a Jabirean Alchemist, open its kit. Expect: Martyrdom Pills listed twice, one row "from the New Antioch Armoury" at 1 ☼ and one "from the Trench Pilgrims Armoury" at 20 ducats.
2. Tick the Trench Pilgrims row. Expect: the model's price goes up by 20 ducats, no Glory.
3. Court, Black Klismos of Envy, a Hell Knight, open its kit. Expect: Martyrdom Pills only from the Trench Pilgrims Armoury; a Flail/Scourge from the Trench Pilgrims Armoury at 5; Heretic Legions pieces listed.
4. Open an Envy or House of Wisdom warband saved before this update that has a borrowed piece. Expect: it still loads; a note may ask you to take the piece off and add it again.

### BUILDER-9: Variant prices in each model's own price
From: the BUILDER-9 commit.
1. Builder, New Antioch, Free State of Prussia, add two Lieutenants and give one an Incendiary Grenade. Expect: that line's price is 15 ducats more than the other's, and the lines add up to the total at the top.
2. Kingdom of Alba, two models with a Great Sword/Axe on one line. Expect: the line shows "for 2" and is 3 ducats less than twice 7 more than the plain model (Cold Steel's half price on the first copy).
3. Start a game with the Prussia warband and open the units list. Expect: the grenadier's cost shows the 15-ducat grenade.

### BUILDER-8: Prussian names
From: the BUILDER-8 commit.
1. Builder, New Antioch, Free State of Prussia. Expect: the list shows Hauptmann, Stosstruppen and Prussian Yeoman instead of Lieutenant, Shock Trooper and Yeoman.
2. Open the Hauptmann's kit. Expect: the title reads "Hauptmann (Lieutenant)".
3. Play a game with the Prussian warband. Expect: the unit list, the unit sheet ("(Lieutenant)" under the name) and the log say Hauptmann.

### BUILDER-7: Greyed kit and the variant change dialog
From: the BUILDER-7 commit.
1. Builder, Iron Sultanate, a Janissary: take off its Siege Jezzail and give it a Jezzail, then open its kit. Expect: the Bayonet is listed greyed with a 🔒 and a reason about the Bayonet Lug; tapping it shows the reason and ticks nothing.
2. Untick "Show unavailable kit" at the top of the kit editor. Expect: greyed rows disappear; close and reopen the editor, the switch stays off. Turn it back on.
3. New Antioch warband with a Trench Cleric and a Yeoman with Martyrdom Pills, change the variant to Free State of Prussia. Expect: a dialog "Change to Free State of Prussia?" listing the Trench Cleric and the Martyrdom Pills; Cancel keeps everything; Change removes them.
4. Change a warband's variant when nothing needs removing. Expect: no dialog, the variant just changes.

## D. Deployment and movement

### APP-4: Deployment cells
From: f2751ed.
1. A game with Court (Pride), deploying yourself, Praetor placed first. Select a Yoke Fiend. Expect: green cells are the Fiend's own.
2. Place the Fiend. Select a Wretched. Expect: cells next to the Fiend are green; tapping one places the Wretched.
3. Select the Praetor. Expect: its cells keep 2 cells away from both.
4. Tap Undo. Expect: the last placement is taken back.
5. A game with Sultanate and a Sapper. Select the Sapper. Expect: Forward Positions cells outside the zone are green. Select the Yüzbaşı: they are not.

### APP-1: Bases against walls, drag ghost, move areas
From: tabletop movement P5 (232ce69, 0e2819b, 22e819d).
1. In a game, switch to 3D and move a big-base model (60mm) up to a wall. Expect: it stands flush, no clipping into the wall.
2. Press on the active model and drag. Expect: a ghost base follows the finger, a ruler reads "x of y", and the move waits for ✔.
3. Tap Move, then Dash, and look at deployment areas in a new game. Expect: each area is one shape with a border.

### APP-11: Lift-to-move
From: MOVE-1.
Do every step in the 2D map, then again in the 3D view.
1. Tap the active model. Expect: a dashed gold ring round its base; "Picked up" in the side panel.
2. Tap a spot inside the highlighted area, then one outside it. Expect: the ghost base and ruler appear on the nearest reachable spot; the move waits for ✔.
3. Tap the same cell again. Expect: the model moves there.
4. Pick up a model and drag from anywhere on the map. Expect: the ghost follows; lifting the finger puts it down.
5. Pick up a model and tap the model itself. Expect: it is put back; no move waiting.
6. While holding a model, pinch. Expect: the map zooms. Press-and-drag on the base still works.

### SCENARIOS-2: No standing on sandbags, no squeezing
From: MOVE-3.
1. Deploy, then try to place a model on a sandbag cell (tap and drag). Expect: refused.
2. Move and Dash a model towards sandbags. Expect: it can cross a 1-cell sandbag line and stand in contact on the far side, but never on the bags.
3. Try to move a 60mm model through a 1" gap between walls. Expect: refused. A 25mm or 40mm model gets through, but cannot stop inside the gap.
4. Try a diagonal step between two walls meeting at a corner. Expect: refused for every base size.

### SCENARIOS-1: Map cover and line pieces
From: 2f8824c.
1. Open every map. Expect: no green shields anywhere; hedges look like a band of bushes.
2. Plan a move. Expect: no cover cells are tinted (only the height label on obstacles).
3. Look at sandbags, hedges and wall fragments on fixed maps and generated ones. Expect: they run north-south, and the pictures are drawn upright (bags stacked along the line, not across it).
4. Artillery Park. Expect: the gun pits open towards their own side's edge.
5. Open the map legend. Expect: the new sandbag line is shown.
6. Farmstead. Expect: L-shaped hedged field corners are still there.

### APP-9: Undo, and tapping a cell while previewing
From: commit113.
1. In a game, make a move and tap Undo. Expect: the model goes back and can act again.
2. Preview one of your units (tap it before activating), then tap one of its highlighted cells. Expect: the unit activates and moves there.

### MOVE-2: Exact spots when dragging
From: the MOVE-2 commit.
1. In a game, press on the active model and drag slowly inside one highlighted cell, near a wall. Expect: the ghost base moves in small steps (a quarter inch), not cell to cell, and stops flush with the wall.
2. Let go and tap ✔. Expect: the model stands exactly where the ghost was, and the ruler's "x of y" matched the movement left afterwards.
3. Do the same with Dash. Expect: the same, and the Dash roll still happens first.
4. Drag next to an enemy. Expect: the ghost never ends within 1" of it.

## E. Attacks and previews

### APP-35 (part 1): Aim at a point
From: APP-6, overnight run 2026-12-13.
Do these steps in 2D, then again in 3D.
1. In a game, activate a model with a Grenade Launcher or Bombard, or a Sorcerer with Rend the World. Tap "◎ ... at a point". Expect: aiming mode starts.
2. Tap a spot on the table. Expect: the area and the hit chance appear, or the reason it can't be done.
3. With Rend the World, use Sin − / +. Expect: the area and chance change.
4. Tap ✕. Expect: cancelled, nothing fired. Aim again and tap ✔: it fires.

### APP-5: Area attacks and Success Rolls
From: commit120.
1. Court Sorcerer > Burning Inferno on a target with another enemy and one of your models nearby. Try 1, 2 and 3 Sin. Expect: the tinted square grows (1", 2", 3"); the area bar lists the target, the enemies, and your model in red; ARMOUR PIERCING appears in the calculation from 2 Sin.
2. Tap "How is this calculated?". Expect: the hit roll, the injury and "Who is affected".
3. A Yeoman with a Frag Grenade or Grenade Launcher, target near your own models. Expect: friends within 1" of an enemy that is hit are ringed red.
4. Brazen Bull. Expect: area lines for the Flame Cannon and M.U.R.A.D. Bombard (other weapons show "DWN" only). After a Charge, Living Battering Ram lists each model within 1".
5. Sin Eater with the Tenderiser Maul next to two enemies. Expect: both are listed.
6. Try the Success Roll ACTIONs (Alchemist Elemental Change and School of Medicine, Sapper Set Mine, Sin Eater Devour, Goetic Warlock Necrotic Gaze, Trench Cleric God is With Us). Expect: the side panel shows "Success Roll" and its link; the top of the map shows the chance.
7. Mercenary Observer. Expect: Voice of God and Eye of God show "Not simulated".
8. Arm an area attack, then tap Undo. Expect: the tint disappears.
9. With an area showing, pan and zoom. Expect: smooth; no stutter.

### SIM-1: Battering Ram, stray shots, AI blasts
From: 64dc5a7..9f11313.
1. Charge a Brazen Bull into contact with an enemy and one of your own models. Expect: Living Battering Ram lists only the enemy; its chance uses no Melee stat.
2. Shoot a Masterwork Jezzail at an enemy in melee with your model. Expect: the shot never strays to your model; the preview lists a second enemy near the target ("hit if the roll is high enough").
3. Play a few games against an AI with a Grenade Launcher or Bombard. Expect: it sometimes fires at an empty cell between two of your models.

### APP-2: Blood Marker prompt
From: 5ad5173.
1. Play against a warband that gains Blood Markers (Court). Wait until an enemy with Blood Markers attacks your model. Expect: a prompt with the attack (Shoot, Fight or spell; weapon; Keyword chips) and the to-hit dice.
2. Look at the buttons. Expect: one button per number of markers, each with hit, critical, down and out chances, and notes on what isn't counted.
3. Tap "How is this calculated?". Expect: a Blood Markers section.
4. Scroll the prompt in portrait. Expect: everything fits and scrolls on the narrow screen.

### APP-24: Cover markers
From: APP-23. Do these steps in 2D, then again in 3D.
1. Plan a move to a spot behind a wall, with enemies around. Expect: the ghost shows a shield badge and "In cover from n of m enemies that can see it"; each enemy that sees the spot shows 🛡 (gold, in cover from it) or 👁 (red, open to it); enemies that can't see it show nothing.
2. Aim an attack at an enemy behind cover. Expect: 🛡 on the target and a "Cover -1 DICE" chip on the odds bar (or "Cover ignored" with IGNORE COVER).
3. During your Activation and during an AI Activation. Expect: the enemies of the active model show 🛡 or 👁 relative to it; nothing when no one is active.
4. A model with Fortify or Dug In. Expect: its card shows "COVER (Fortify)" or "COVER (Dug In)".

## F. Activation flow and HUD

### APP-3: Activation end toast and pause
From: ed98137.
1. End an Activation with ACTIONS left. Expect: a toast at the top of the map with a brass stripe, "You end X's Activation.", a bar running down for 1 s, then the opponent starts; with the Classic layout, the side panel says "ACTIVATION ENDS" meanwhile (the tactical HUD has no side panel). *(audit 2026-12-14)*
2. Watch the AI end one. Expect: crimson stripe; the AI caption at the bottom doesn't overlap it.
3. Fail a Dash, and fire a RELOAD weapon. Expect: the toast shows the roll or the weapon in brackets.
4. During the wait, tap the map or the toast. Expect: the wait is skipped.
5. During the wait, tap Undo. Expect: back to before you ended.
6. Options > In a match > "Pause after an Activation" = Off. Expect: the toast still shows for about 1.5 s with no wait. Set it to 2 s: the wait is 2 s.
7. Play to the end of a turn and to the end of the game. Expect: Morale and the next Go First prompt follow the toast; the last Activation shows the toast, then Game Over.
8. Open the Log tab and the unit's ACTIONS history. Expect: the "Activation ends: ..." line is there.

### APP-29: Unit status panel and tactical HUD
From: APP-27, APP-28 (H1 so far). Do in landscape, then portrait.
1. In a game, look at the active unit banner, the pick-a-unit cards and the units list. Expect: no marker or state pills there; status shows only in the unit status panel.
2. Open the unit status panel. Expect: collapsed and expanded views both show the unit's state and markers.
3. (Dropped: the HUD phases have their own tests now, APP-28 H3, APP-28 H4/H5 and APP-54.) *(audit 2026-12-14)*

### SIM-6: Troop Flag as a LEADER
From: the SIM-6 commit.
1. A warband whose only LEADER is lost, or with no LEADER-Keyword model, and a Troop Flag bearer: reach a Morale Check. Expect: the check shows +1 DICE while the bearer is not Down.
2. Knock the bearer Down and reach the next check. Expect: no +1 DICE from it.

### SIM-2 (batches 1-5): Trench Pilgrims rules
From: the SIM-2 commit.
1. A Trench Pilgrims game: let the War Prophet be taken Out of Action. Expect: the first time the log says Memento Mori and it stays in play; the second time it goes.
2. A Stigmatic Nun with Blood Markers activates. Expect: one Blood Marker comes off and one Blessing Marker is placed.
3. Dash with an Ecclesiastic Prisoner. Expect: the Dash roll shows +1 DICE for Mad Dash.
4. Dash a Trench Pilgrim within 6" of the Castigator while an enemy is in sight. Expect: it may end the Dash anywhere it can reach, not only toward the enemy.
5. Fight with an Anti-Tank Hammer and hit. Expect: the wielder gets a Blood Marker.
6. Activate the War Prophet near a friend with Blood Markers. Expect: Laying on of Hands is offered with its chance; a Success removes 1 marker (3 on a Critical).
7. With friends Down within 8" of the Castigator, take Enforced Orthodoxy. Expect: a Risky roll with +1 DICE; on a Success they all stand up.
8. Move a Prisoner with a Martyrdom Device next to enemies and take Detonate. Expect: everyone within 3" in its sight takes an Injury Roll, the Prisoner makes its own 4D6 roll (with a Minenhelm it dies), and Detonate is not offered again.
9. Let an enemy hit a Trench Pilgrim standing next to your Communicant. Expect: a "Bodyguard" prompt; choosing the Communicant makes the Injury Roll for it.
10. Give a model a Blessed Icon and fail a Risky roll (a Dash). Expect: a "Blessed Icon" prompt; using it keeps the Activation going; the next failure ends it.
11. Put the Castigator next to a friend. Expect: the friend is in the Fight list; taking it Out of Action adds +1 DICE to your next Morale Check.
12. Take Loudspeakers with friends within 8" that see enemies. Expect: a Risky roll with +2 DICE; on a Success each surges up to 3" toward its nearest enemy; one that reaches 1" counts as charging.
13. Shoot a Punt Gun with a friend in base contact. Expect: an extra "Overcharge" option with a blast preview; after it the shooter has a Blood Marker and its Activation ends.

### SIM-4: Cavalcade of the Tenth Plague
From: the SIM-4 commit.
1. Play a Cavalcade warband. Expect: at the start of each Turn a "Favour of the Lord" card lists your models; the one you tap gains a Blessing Marker; "Place none" skips it.
2. Bring the War Prophet within 3" of an enemy. Expect: Day of His Wrath is offered (not Laying on of Hands); on a Success the enemy takes an Injury Roll that ignores armour.
3. A Stigmatic Nun with a Hyssop Weave and Blessing Markers. Expect: Purifying Rite moves one marker to a Pilgrim within 6" it sees.
4. A model with a Sacrificial Lamb takes its first Blood Marker. Expect: the log says Warded by Blood and no marker is placed.

### SIM-14: Procession of the Sacred Affliction
From: the SIM-14 commit.
1. A Lazarist Prophet near a friend with Blood Markers. Expect: a Gift of the Sacrament ACTION; a Success removes 1 marker.
2. A Leper-Pilgrim with Wrath of God is hit. Expect: the log says Wrath of God and no Blood Marker is placed.
3. A Leper-Pilgrim with a Blessed Millstone. Expect: Movement 5"; after it takes an enemy Out of Action in melee the log says it casts off the millstone and its Move is 7".
4. Hit a HERETIC model in melee with a Penitent's Phylactery. Expect: one extra Blood Marker, even when the Injury Roll has no effect.
5. A Knights of Saint Lazarus model in melee. Expect: no Retreat option. After a Leper-Knight's melee kill, a Blood Marker comes off it or a friend within 3" (a Blessing Marker for an ELITE kill).
6. A Blessed Flock Communicant far from every Castigator. Expect: the log says Guidance; a failed attack roll ends its Activation.

### SIM-3 (batch 1): the Witchburner
From: the SIM-3 batch 1 commit.
1. Hire a Witchburner and activate it. Expect: no Dash option; a Divine Judgement ACTION lists every enemy within 18", also ones behind walls.
2. Use Divine Judgement on a Heretic model. Expect: a FIRE attack; the target never goes Out of Action (Down instead) and gets one extra Blood Marker (Found Guilty).
3. Put the Witchburner in base contact with a non-ELITE enemy only. Expect: Move is offered; next to an ELITE enemy it is not.
### SIM-3 (batch 3): Ammunition Sacrament
From: the SIM-3 batch 3 commit.
1. Put a Mendelist Ammo Monk in base contact with a friendly shooter that has not activated. Expect: three Ammunition Sacrament options for that friend (Guided Path, Wrath, Echo).
2. Pick Echo of his Word and pass the roll, then activate the friend and shoot. Expect: the attack shows +1 INJURY DICE; after that Activation the log says the Sacrament ends.
3. Fail the Sacrament roll. Expect: the Monk's Activation ends.

### SIM-8: Infiltrators and Rapid Redeployment
From: the SIM-8 commit.
1. Play against an AI Sultanate warband with an Assassin. Expect: the Assassin appears out of sight of your models, within reach of one of them, ideally behind cover.
2. Deploy a Defenders of the Iron Wall warband (with the Silahdar) by hand. Expect: after both warbands are down a "Rapid Redeployment" card asks; "Redeploy my models" reopens the Deploy screen headed RAPID REDEPLOYMENT with a "Keep the rest" button; "Keep them where they are" goes on to the game.

### SIM-7: Skirmisher evades
From: the SIM-7 commit.
1. Play a Sultanate warband with Light Skirmishers (Azebs) against an AI that charges them. Expect: a SKIRMISHER card with the charger's chance if you stay and if you evade, the suggested button highlighted.
2. Tap Evade. Expect: the reachable cells are tinted and the suggested one marked; tapping one moves the Azeb there, then the charge goes on (or goes to a model left in the way).
3. Turn off Options > Ask me about Skirmisher evades and play again. Expect: no card; evades happen on their own.

### SIM-17: Rapid Redeployment keeps your own spot; AI Infiltrators near objectives
From: 38771c6.
1. Deploy a Defenders of the Iron Wall warband (with the Silahdar) by hand, then tap "Redeploy my models". Expect: for each model, the green cells include the cell it stands on now; tapping that cell leaves it where it is.
2. Play Scenario I (Claim No Man's Land) against an AI Sultanate warband with an Assassin. Expect: the Assassin appears out of sight of your models and usually nearer an objective than before (most often by the middle of the table).

### SIM-18: Blood Frenzy card
From: 886d67c.
1. Play a Naval Raiders warband with a Shark Tooth Talisman on an Anointed Heretic Raider. Fight with it next to a model (friend or foe) that has a Blood Marker. Expect: a BLOOD FRENZY card names the bloodied model and shows the chance to hit and to put the target Down or worse with and without it, and two buttons: Use and Keep it.
2. Tap Keep it. Expect: the fight goes on without the +1 DICE; log "keeps its Blood Frenzy for later"; no card again in this Activation.
3. In a later Activation, fight next to a bloodied model again. Expect: the card asks again; Use gives +1 DICE (log "invokes a Blood Frenzy") and the card never appears again this game.
4. Tap Undo right after a fight where you tapped Use, then redo the next action. Expect: the game returns to where it was and the Blood Frenzy stays used (no card).
5. Turn off Options > Ask me about Blood Frenzy and play again. Expect: no card; the Blood Frenzy is used at the first chance.

### APP-40: the charger's route on the evade card
From: 98d8e0a.
1. Play a Sultanate warband with Light Skirmishers (Azebs) against an AI that charges them (as in SIM-7), on the 2D map. Expect: while the SKIRMISHER card is up, a dashed line with an arrowhead runs from the charger to your Azeb (gold within its Move, red where it needs the charge roll), with the inches it needs at the end.
2. Tap Evade. Expect: the line stays, faded, while you pick the cell to evade to.
3. Repeat in the 3D view. Expect: the same route along the ground, with an arrowhead at your Azeb.

### SIM-15 (batch 1): Heretic small rules
From: the SIM-15 batch 1 commit.
1. Play a Heretic Legions warband with an Artillery Witch and climb a wall with her. Expect: no Risky Climb roll; the log says Levitate on a fall.
2. Let a Legions Wretched be taken Out of Action. Expect: the nearest ELITE HERETIC gains a Blessing Marker (log: Dark Blessing).
3. Naval Raiders: give an Anointed Heretic Raider a Shark Tooth Talisman and fight next to a bloodied model. Expect: a Blood Frenzy card asks first (SIM-18; with Options > Ask me about Blood Frenzy off, none); after Use, log "invokes a Blood Frenzy", +1 DICE in the preview; only once per game.
4. Leviathan Shoal: an Anointed kills an enemy in melee. Expect: log "Chosen Sons", the model is TOUGH afterwards.

### SIM-13 (batch 1): Infection Markers
From: the SIM-13 batch 1 commit.
1. Play a Black Grail warband with a Plague Blade or Putrid Shotgun and wound an enemy. Expect: a green ☣ pill on the enemy instead of 🩸; the log says Infection Marker.
2. Let that enemy Activate. Expect: one more ☣ (log: the infection spreads).
3. Activate an enemy next to a Grail Hound. Expect: it gains ☣ first.
4. When your models are within 8" of a Herald with Maddening Buzzing, the roll preview marks their Success Rolls Risky.

### SIM-19: healing removes Infection Markers
From: 7484016.
1. Play a Procession warband against a Black Grail warband (or any warband with a Plague Blade). Let one of your models gain ☣ and no 🩸, then Activate your Lazarist Prophet within 6" of it. Expect: Gift of the Sacrament is offered for that model, and on a Success the log says "-1 Infection Marker" and one ☣ is gone.
2. Do it again on a model with both 🩸 and ☣. Expect: the ☣ goes first; 🩸 stays.
3. With a War Prophet (Trench Pilgrims), look at a model that has only ☣. Expect: Laying on of Hands is not offered for it (Blood Markers only).

### SIM-12 (batch 1) and SIM-3 (batch 2): Rampant Charge, Automaton Destrier
From: the SIM-12 / SIM-3 batch commit.
1. Alba warband: charge an enemy standing behind sandbags. Expect: the attack preview shows no Cover for the target.
2. Hire a Mamluk Faris and deploy. Expect: it is placed last (after any Infiltrators), and its cells include the table edges more than 8" from enemies.

### APP-7 (G3, G4): New Sensations and Slavemaster areas
From: the APP-7 G3/G4 commit.
1. Court (Lust): aim a Lance of Asmoday at an enemy with another enemy within 2". Expect: the area card lists that enemy as "taken Down on a Critical" with the Critical chance.
2. Court: Slavemaster command a Yoke Fiend carrying a grenade to Shoot. Expect: the blast circle around the target and the models in it, with chances.

### SIM-16 (S2): reactions during your Activation
From: the SIM-16 S2 commit.
1. Charge an AI Azeb with Light Skirmishers that is clear of your models. Expect: the caption reads "Reaction (SKIRMISHER evade): ... evades N"", the token is labelled EVADE, your buttons stay (no AI turn screen), then your charge goes on.
2. Retreat from an AI model in melee. Expect: "Reaction (free strike): ..." and the turn stays yours.

### APP-39 (L1): measure the lag
From: the APP-39 L1 commit.
1. Options > Show timings on. Play a game in 2D and Dash 6" with one of your models. Expect: a line at the bottom left of the map such as "Dash: moves after N ms · animation waits N ms · N snapshots N ms · next choice after N ms (built in N ms)". Send Christian's numbers for a Dash, a Move and a Shoot to the thread (they decide whether L3-L5 are needed).
2. Repeat in 3D.
3. (L2) In 2D, Dash 6". Expect: the token starts within about a quarter second of the tap and walks about a second; the shoot and charge targets appear while it walks; no Dash area is left behind. The AI's moves still play at their slower pace.

### APP-38: unit sprites on the 3D table (APP-36 S0-S4)
From: the APP-36 commit.
1. Play a Court warband (two Hell Knights, two Yoke Fiends, a Praetor, Wretched) in 3D. Expect: each Court model is a pixel-art figure that breathes, not the hooded placeholder; the two Hell Knights and the two Yoke Fiends look different; enemy models of other factions keep the placeholder.
2. Move, Dash and Charge. Expect: the figure walks (faster on a Dash), charges with its own row, and faces the way it goes; turn the camera 180° and it faces the other way on screen.
3. Attack in melee and at range. Expect: the attacker plays the swing or shot of the weapon it uses, and the blow lands as the target recoils; a missed target does not move.
4. Knock a Court model Down and take one Out. Expect: the Down one lies down in the art (no tilt) and stays lying; the Out one burns away.
5. Look at a model behind a wall. Expect: its silhouette shows the same pose.
6. Watch the fps counter with a full Court warband on the table. Expect: within about 10% of a game without Court models. In Logcat (tag TC3D) the lines "sprite sheet ..." give the texture memory: about 5 MB a cut.

### APP-7 (G6, G2): table choices and AUTOMATIC shots in the attack preview
From: the APP-7 G6/G2 commit.
1. Give a model Blessing Markers (Sultanate Coin Song, or a Procession blessing) and arm a shot. Expect: under the attack bar, "With 1 Blessing Marker: hit N%, Down or worse N%" (up to 3 lines), each higher than the bar.
2. Arm a shot with a model that holds Blood Markers. Expect: "If the opponent spends 1 Blood Marker: ..." lines, lower than the bar.
3. Arm a Machine Gun or Heavy Flamethrower shot at an enemy with another enemy within 6" of it. Expect: "Shot 2: ... (N%) hit ..., else <that enemy> (N%) hit ..." and a Shot 3 line for AUTOMATIC 3. An Automatic Rifle (FOCUSED FIRE) shows no "else".
4. (G1) Arm a M.U.R.A.D. Bombard (Brazen Bull) or Burning Inferno shot at an enemy with one of your models a few inches behind it. Expect: the area bar ends with "If it misses (N%), the opponent drops it on: your <model> N%, ...".
5. (G5) Cast Raining Blood (cost 1) with three enemies within 18". Expect: a "RAINING BLOOD" screen with the nearest ticked; tap another instead and confirm: the Blood Marker goes on the one you chose.
6. (G5) Rend the World with 3 Sin Markers through two enemies. Expect: after the roll a "REND THE WORLD" screen with one row per D6 and the automatic pairing selected; tapping a model on another die swaps the two; the button needs one die on the caster; the markers land as you paired them.

### APP-47 step 1, APP-45 steps 1-2, APP-46 (2026-12-13)
1. Start a match: the map fills the screen at once (no side panels); ☰ opens the game panel, and it opens by itself on your choices. Options > "Full-screen map (tactical HUD)" off brings the classic panels back.
2. (Replaced: the roll card became the roll strip, APP-49; check it with APP-54 steps 10-13.) *(audit 2026-12-14)*
3. In 3D, Move a model round a wall corner: the standee walks the whole path, never through the wall, and the next choice still comes back after a short beat.
4. A long straight Move and a short zig-zag Move: the walking pace looks the same (time goes by distance now); a 6" move takes about 1 s.
5. Undo right after a Move in 3D: the standee goes back at once instead of finishing the walk.
6. In 3D, put two fingers (thumbs) on the table and twist: the table turns with them; let go and it settles on the nearest 45° view (a twist under about 12° springs back). Check the turn goes the way your fingers do; if it is reversed, say so (one sign to flip). Pinch-zoom and pan still work, and a pinch does not turn it.

### APP-45 (steps 3-4) and MOVE-4: heights along moves, flight arcs, standing in corners (2026-12-13)
1. In 3D, Move a model up a ramp or stair: the standee walks up the slope instead of popping a step at a time.
2. Climb a wall (a Risky climb): the standee walks to the face, goes straight up at it, and walks on.
3. Move a FLYING model (the Sorcerer) over a ruin or a wall: it arcs over it and lands, never sinks into it or pops onto it.
4. Have an enemy Skirmisher evade round a wall corner: it runs round the corner, not through the wall.
5. Put the Sorcerer (50 mm) on the Corner ruin's 3" floor (the L-shaped floor in the corner of the two walls): it is now allowed, and it stands at 3" with its base hanging over the open corner.

### MOVE-5: ladders (2026-12-13)
1. Play a table with a Mesa, a Ziggurat or a Ridge. In 2D, look for brown rungs across a bright sheer edge; in 3D, a wooden ladder against the face.
2. Move a non-flying model up the ladder: the route shows no Risky roll, it climbs straight up, and it costs the height in movement (3" for a 3" face).
3. Move it back down the same face: no Falling roll. Elsewhere on the same face (no ladder) the climb still asks for the Risky roll.

### APP-28 (H3): the action bar (2026-12-13)
1. Activate one of your models: the drawer stays shut and a bar at the bottom left shows 👣 Move, ⚡ Dash, a button per attack kind with its count (🏹 Shoot 2, ⚔ Fight 1 ...), ☰ and ✔ End.
2. Tap ⚡: the Dash area shows and the camera frames the model; tap 👣 to go back to Move. Drag or tap to move as before; the bar comes back after the move.
3. Tap 🏹 Shoot: the drawer opens on the Shoot list; pick and Fire. After the shot the drawer shuts and the bar is back.
4. Tap an enemy on the map while active: the drawer opens with that attack armed, ready to confirm.
5. ☰ opens the full panel (Black Heart, Blessing set-aside, log, units); ✔ End ends the Activation.

### APP-28 (H4, H5): target card and roster rail (2026-12-13)
1. When it is your turn to pick a unit, the drawer stays shut: your models show as tokens down the right edge, the ones you can activate ringed green. Tap one: it rings gold and an "▶ Activate <name>" button shows at the bottom left; tap it to activate (a second tap on the token does nothing more).
2. While active, tap an enemy on the map (or pick an attack from the 🏹 list): a card at the bottom right shows the target, 🛡 if in cover, hit / down / out chances and Fire (Strike, Charge). Fire makes the attack; ✕ drops it; ☰ opens the full panel.
3. Spells still open the panel. Mid-roll prompts (Blood Markers, Injury dice, evade) still open the panel as before.

### APP-54: HUD batch (APP-48 to APP-53, APP-50; complete)
From: APP-48 (86323a0), APP-49 (b271cb2), APP-51 (5c135c2), APP-53 (b147ca4), APP-52 (6fe8000), APP-50 (3ed09d3). Tactical HUD on (Options > "Full-screen map (tactical HUD)"). Do on a phone in landscape, then portrait.
1. (APP-48) Start a match in 3D. Expect: every camera control sits at the upper left, right under the ☰ / turn row: first row 2D/3D, ⟲, the compass, ⟳; second row −, +, ⤢, ?. Nothing is left at the top right or bottom right.
2. (APP-48) Tap 2D. Expect: the first row shows only the 3D button (no ⟲ ⟳ compass); the second row stays. Tap 3D to go back.
3. (APP-48) Tap ⟲, ⟳, the compass, −, + and ⤢ in 3D. Expect: the view turns left and right, the compass returns to north, zoom in and out work, ⤢ frames the whole table. ? shows the ground legend and turns brass; tap again to hide it.
4. (APP-48) When you pick a unit (your tokens down the right edge). Expect: the roster rail starts just below the top of the screen on the right and never touches the camera buttons; with many models it scrolls instead of running off the bottom.
5. (APP-48) Activate a model and tap an enemy so the target card shows at the bottom right. Expect: the roster rail ends above the card with a small gap; neither covers the other.
6. (APP-48) Open the drawer (☰). Expect: in landscape the camera buttons move to the right edge of the drawer; in portrait they sit just under the drawer. The view can still be turned and zoomed while the drawer is open.
7. (APP-48) In portrait, arm an attack so the odds bars show at the top. Expect: the bars start right of the camera buttons and do not run under them or the ☰ row.
8. (APP-48) In 3D, aim a point ACTION and tap 👁 (Eye view). Expect: the upper left shows only ⤢; tapping it goes back to the table camera with the point kept.
9. (APP-48) Options > "Full-screen map (tactical HUD)" off. Expect: the classic layout keeps its own buttons (2D/3D column at the top right of the map, − + ⤢ ? in the side panel) as before.
10. (APP-49) Shoot at an enemy (or let the AI shoot). Expect: the roll shows as a small strip (one title line with ✔/✕ result and a short line per roll, about a third of the screen height at most), not the big card, and it vanishes after about 2.5 s.
11. (APP-49) Shoot when both models are in the lower part of the screen, then when they are in the upper part. Expect: the strip goes to the top in the first case and stays at the bottom in the second; it never covers the shooter or the target, the camera buttons, the roster rail or the action bar.
12. (APP-49) Tap the strip. Expect: it stays and opens to the full roll card (with the calculation toggle); tap it again or ✕ to close it.
13. (APP-49) Watch the camera follow a shot in 3D and in 2D. Expect: the shooter and target end up in the clear middle of the map, below the camera buttons and the odds bars, above the action bar and left of the rail, not under any of them.
14. (APP-53) Long-press (hold about half a second) one of your models on the 3D map. Expect: a sheet opens on the right (left of the roster rail in landscape, at the bottom in portrait) with its stats, state, weapons, equipment and abilities, then ACTIONS and ROLLS; ✕ closes it. A normal tap still previews or selects as before, and dragging or pinching the map does not open it.
15. (APP-53) Do the same on an enemy model, and in 2D. Expect: the same sheet for that model.
16. (APP-53) Long-press a token on the roster rail. Expect: its sheet opens; a plain tap still previews it as before.
17. (APP-53) Tap ☠ at the top of the roster rail. Expect: the rail shows the opponent's models; tapping one opens its sheet; ⚑ goes back to yours.
18. (APP-53) Activate a model and tap ⓘ on the action bar. Expect: the active model's sheet; its ACTIONS list shows this Turn's moves highlighted "now" with the earlier Turns below.
19. (APP-53) Arm an attack so the target card shows and tap ⓘ on it. Expect: the target's sheet opens without losing the card.
20. (APP-53) While the AI acts, tap its caption at the bottom of the map. Expect: the acting model's sheet; the ROLLS section lists its latest rolls (at most 5).
21. (APP-52) Tap the 🎲 turn chip at the top left (T3/8 …). Expect: a dice history opens over the right half of the map (the whole screen in portrait): newest roll first under a "Turn N" header that stays at the top while you scroll, one line per roll with who rolled at whom, the title and its result; the chip turns brass. Tap the chip again or ✕ to close it.
22. (APP-52) Tap a line. Expect: it opens to the full roll card with its dice and the calculation toggle; tap it again to fold it.
23. (APP-52) Tap Mine, then Opponent, then All. Expect: Mine lists only rolls your models made, Opponent only the AI's, All everything.
24. (APP-52) Long-press a model, then tap "All…" next to ROLLS in its sheet. Expect: the history opens with a chip named after that model selected, listing only the rolls it made or took part in.
25. (APP-52) Leave the history open while the AI shoots, and open ☰: the "Dice" row sits under the header. Expect: the new roll appears at the top without closing the sheet; the "Dice" row opens the same history. With the Classic layout (tactical HUD off) the right panel has an "All rolls…" link that opens it. On a narrow portrait phone the calculation bars start right of the 🎲 chip and never run under it.
26. (APP-49) A roll with more than three steps (for example a shot that hits, wounds and rolls injuries, or a Blessing re-roll). Expect: at most three lines, then "+N more"; tapping shows all of them.
27. (APP-51) Shoot or fight an enemy at normal speed. Expect: the strip's dice tumble ("= ?", no verdict, 🎲 instead of the result); the hit line lands at about 1 s as the shot or blow lands, the injury line at about 2 s, then the result pill pops; your attack takes about 2.6 s in all. The strip hides about 2.5 s after the dice land.
28. (APP-51) Watch an attack that knocks a model Down or takes it Out of Action, in 3D and in 2D. Expect: the target is hit when the hit dice land but only falls (or plays its death) when the injury dice land; the "DOWN" / "OUT OF ACTION" label rises then too.
29. (APP-51) Tap the strip while its dice are still rolling. Expect: the dice land at once with the real result; the model's animation carries on. A second tap opens the full roll card as before.
30. (APP-51) Options > Animation speed Fast, then None. Expect: Fast rolls the dice for about 1 s; None shows the result at once. Options > "Dice animation" off: results show at once and your attacks are as short as before.
31. (APP-51) A roll with no attack (a Dash or climb test, a Blood Marker roll) and an Undo. Expect: the loose roll tumbles for under a second; after Undo the rolls already made show settled, nothing rolls again. With the Classic layout (tactical HUD off) the newest roll rolls on top of the right panel, then becomes its card. Note how long your turn feels now (APP-39 lag numbers).
32. (APP-50) In 3D, turn the view so one of your models stands just behind a wall or building, then tap it on the roster rail to preview it. Expect: within a moment the part of the wall between the camera and the model turns see-through (a fine dotted screen, about a third of the wall left), and the model shows in full colour through it; the ground under and round the model stays solid. Tap elsewhere to stop previewing: the wall closes again over about a third of a second.
33. (APP-50) With a model whose target stands behind a wall, arm an attack on it (the target card shows), then fire; also watch the AI shoot or charge at one of your models behind cover. Expect: the wall in front of the attacker and of the target opens while you aim and while the attack plays, and closes after it. A wall that hides nothing, or one behind the models, never opens.
34. (APP-50) Turn and zoom the camera while a wall is open. Expect: the opening follows the camera and stays between it and the model; note whether the dotted screen shimmers badly while the view moves, and whether shadows near the models look wrong (both accepted for v1, judged here).
35. (APP-50) Watch a move behind a wall and a BLAST (a grenade or shell) landing behind one. Expect: the opening follows the moving model along its path; for the BLAST it is as wide as the blast round where it lands. Embers or fire inside the opening fade with it.
36. (APP-50) Switch to 2D, arm an attack, then watch an attack play, zoomed in far enough to see crate and barrel pictures. Expect: the terrain pictures, heights and ground tints fade to about a third while you aim and while the attack plays, then come back; the 🛡 / 👁 cover marks of models the attack is not about are hidden meanwhile; walls, trenches and objectives do not change.
37. (APP-50) Options > "See-through terrain" > Off, then repeat steps 26 and 30. Expect: no wall opens in 3D and nothing fades in 2D. Note the 3D frame rate (bottom right) with the option on and off during an AI turn; say if it drops by more than a few fps.

### APP-30 (A3): muzzle light and hit flash (2026-12-13)
1. In 3D, let a model shoot: a short warm light flares at the shooter just before the shot lands (orange for flame weapons, green for gas; at the target for grenades and shells).
2. A hit flashes the target red for a moment; a miss does not. The target returns to its normal shade (dimmed if Down).
3. Watch an AI turn with several shots: the frame rate stays smooth (APP-30 A5).

### APP-13 (phase 4): Eye view (2026-12-13)
1. In 3D, activate a model with a point ACTION (a Grenade Launcher, a Bombard, or Rend the World) and tap "◎ ... at a point". The aim bar shows a 👁 button.
2. Tap 👁: the view jumps to the model’s eyes, looking at the nearest enemy (or the point already aimed). The model’s own picture is not in the way, and the picture is sharp (no miniature blur).
3. Drag to look around (up and down stops at about 60° down and 30° up). Tap a spot on the ground: a gold ring marks it and the aim bar shows the hit chance or why it is refused. A tap on a wall or the sky does nothing.
4. ✔ fires at the ringed point; ⤢ goes back to the table with the point kept; ✕ drops the aim.

### APP-13 (phase 4 rest, phase 5): range ring, Eye view from 2D, follow the shot (2026-12-13)
1. In the 2D map, aim a point ACTION and tap 👁: the screen switches to 3D and the Eye view. An amber dashed ring on the ground shows the weapon’s range.
2. Fire (✔) from the Eye view: the camera follows the shell from the model to where it lands (a lob for a Grenade Launcher or Bombard), slowing near the end, holds a moment, then returns. A tap skips it at once. For now check the path and the skip only: the camera does not yet arrive with the hit dice (APP-13 Amendment 2026-12-14 fixes that). *(audit 2026-12-14)*
3. A miss that scatters bends towards where it really came down. A plain miss flies to the aimed point.
4. Options > Follow the shot: "Always" follows your point shots aimed from the map too; "Off" never follows. AI shots are never followed.
5. Phase 6: on the lowest-end phone, the Eye view and the followed shot stay smooth; the view agrees with what the engine says is visible in trenches, on banks and behind walls.

### MOVE-2 (rest): exact spots for Retreat (2026-12-13)
1. With a model in combat, drag its ghost to Retreat: the base settles on the ¼" point nearest the finger (not only the cell’s middle), never within 1" of an enemy. Confirm: it stands exactly there.

### APP-30 (A2): move and melee effects on the 3D table (2026-12-13)
1. In 3D, move a model: the footprints, dust and distance label of the 2D map show on the ground along its path, in perspective.
2. Fight in melee: the slash, sparks and cracks show at the fighters’ chest height, between them.
3. Shots and spells show no 2D effect in 3D: they show as projectiles (APP-44) and status pops (APP-44, APP-43) instead. *(audit 2026-12-14)*

### APP-44 (part, APP-42 P0-P1): projectiles in 3D (2026-12-13)
1. In 3D, shoot with a rifle or pistol: a bright bullet crosses from the shooter to the target and lands as the hit dice on the roll strip stop and the target recoils (APP-51 timing); a hit flashes where it lands. *(audit 2026-12-14)*
2. A miss flies past the target and stops at the wall or table edge behind it. A model behind a wall hides the bullet as it passes.
3. A burst fires several bullets one after another; a shotgun five pellets in a fan; a flamer a stream of growing orange puffs; a grenade or Bombard lobs a dark shell.
4. A spell on an enemy (a curse, Raining Blood) sends a coloured orb.

### APP-44 (part, APP-43 E0-E3): status effects on models (2026-12-14)
From: APP-43 (4b7ce89, fb11ec7, 58510d2).
1. Options > Effect icons: All. Start a game with a model that can gain Blood Markers. Expect: models with markers show a small row of icons just above them in 3D and in 2D (🩸 with the count in red).
2. Get one of your models hit so it takes a Blood Marker. Expect: a "+1 🩸" rises over it once, when the blow lands (not before), and fades; it does not play again on later screens.
3. In 3D, turn the camera so a model with icons stands behind a wall. Expect: its icons hide with it; turning back shows them.
4. Play the Black Grail (or face it) and Activate a model with Infection Markers; turn Options > Marker pips on. Expect: ☣ icon with its count over the model, and green pips on the left rim of its 2D token; the count goes up by 1 with a pop when it Activates.
5. With a Sniper Priest, take the Aim ACTION and pass. Expect: a ⌖ icon pops over it and stays until its Activation ends.
6. With a Court model with Black Heart, arm it in the action list. Expect: a ♥ icon appears over the model at once; when it is cast a "♥ Black Heart" pops. An AI cast also pops over its model.
7. Tap a model with effects to open its sheet. Expect: an EFFECTS list (icon, name, count, how long it lasts, who gives it); tapping a line shows the rule text.
8. Options > Effect icons: Mine, then Off. Expect: only your models' icons, then none (pops still play).

### SIM-3: Faithful Followers and Sworn Brethren (2026-12-13)
1. With an Ammo Monk in your warband, Activate a model standing within 1" of it: the Monk is Activated too and acts first; the action list has "Faithful Followers: switch to ..." to swap between the two at any time.
2. End one of the two (or fail a Risky roll with it): the other carries on; the Turn counts both as Activated.
3. In the Builder, a Mamluk Faris shows "Sworn Brethren" Yes/No; so does an ELITE model of a warband that holds a Faris. Yes on both: no warning; Yes on a non-ELITE model: an error.



### BUILDER-16: template filters (2026-12-13)
1. Setup, pick a faction, open the warband list: templates of that faction show, filtered to the game size you chose (700, 800 or 900); the size, style (elite, horde) and subfaction chips narrow the list, and your saved warbands always show.
2. Builder, "Start from a template": faction chips show one faction at a time; the same size, style and subfaction chips filter it. Pick an 800 or 900 template: the Builder shows its ducats and Glory at that size with no error.
3. Play a quick match at 800 or 900: it now rolls (there are templates at those sizes).
