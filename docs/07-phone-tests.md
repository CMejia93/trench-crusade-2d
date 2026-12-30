# Phone tests: Christian's checks (smoke check + phone-only tests)

**What this is (rewritten 2026-12-14, Christian asked).** Two parts:
- **A. The smoke check:** about 10 minutes on every new APK you install. It walks the core flow of the app once. Most features are covered here, or by the unit tests and CI, and need no test of their own.
- **B. Phone-only tests:** the few checks that only a real phone can answer: touch gestures, frame rate, layout on a small or portrait screen, and numbers a plan needs from the phone. A few of them hold up backlog work (marked **Gate**).

The 72 per-feature tests this file held until 2026-12-14 are in git history (`git show 8d0dfb1:docs/07-phone-tests.md`). They were folded into A or B, or dropped because unit tests and CI cover them; a feature that breaks will show up in the smoke check or while playing, and becomes a finding then.

**Before a session.**
1. Get the newest APK: on the PC run `tools/get-apk.ps1` (copies the APK of the latest green CI run to `build/apk/trench-crusade-sim-debug.apk`), or download it from GitHub > Actions > the newest green run > Artifacts.
2. If the phone has a copy built in Android Studio, uninstall it first (the CI APK is signed with a different key).
3. Install the APK over the old one and open "Trench Crusade 2D Alpha".

**Reporting.** Tell the coordinator in the project chat:
- "Smoke passed on 0.2.N" (the version in Options > About), or "Smoke failed at step 7: the dice never land" (a screenshot helps). A failure becomes a finding in `06-findings.md`.
- For a B test: "APP-39 passed", "APP-54 failed at step 4: ...", or the numbers it asks for. A passed B test is removed from this file, and in the same commit every "🔒 waits for phone check <ID>" mark in `03-backlog.md` is removed, so the work it held starts, and every `08-solved.md` entry whose "Phone test" names it changes from "done, phone check pending" to "done" (whichever thread you tell does all three). When only some steps passed, note them under the test; the 08 entries that name only those steps change to "done". A failed one stays, with its marks, until the fix is in and it passes.

**For agents (rule since 2026-12-14).** Agents never run these. When your work changes something a player sees:
- If it is part of the core flow (lobby, deployment, moving, attacking, the dice, the AI turn, the Builder basics), add or adjust **one line** in the smoke check, in the place it belongs. Keep A at about 25 steps: replace a line rather than add one where you can.
- Add a **B test** only for touch gestures, frame rate, layout on a small or portrait screen, or numbers your plan needs from the phone: ID, `[PHONE]`, the commit, numbered steps with **Expect**.
- Make a 03 item wait on a B test (**Gate**, written "🔒 waits for phone check X") only when the plan needs information that only the phone can give, or the next step removes a fallback (such as deleting the Classic layout). A code thread tags such a wait `(code, date)` for the planner to review (01, "⛓ Locks and 🔒 waits").
- Otherwise no phone test: unit tests cover the logic. Never put phone checks in 03 or 06.

---

## A. Smoke check (every new APK, about 10 minutes)

Last pass: 0.2.797, Christian, 2026-12-21.

Last check: 2026-12-23, Christian, version not given: not a clean pass. The questions about the injury came before the hit was seen (APP-209), Concede is missing (APP-210), and he asked for changes to the match's orientation (APP-207), the pace of Move and Dash (APP-208) and the Builder's format (BUILDER-27). The other steps were OK.

Hold the phone in landscape unless a step says otherwise. Tactical HUD on (the default).

1. **Install.** The APK installs over the old one as an update. Options > About shows "Version 0.2.N (N)", N higher than last time. The icon and title read "Trench Crusade 2D Alpha". Saved warbands and options are still there, Share in the Library opens a PDF in another app, and Play online opens a room (BUILD-36).
2. **Quick match.** Main menu > Single player > Quick match: a briefing is already rolled (scenario, table, both warbands, your edge; tap a warband line for its lineup); in II Hunt for Heroes and XI The High Ground you make secret picks after deployment, kept from the opponent, shown under Glorious Deeds and scored at the end (SCENARIOS-22); in III Relic Hunt deploy part of a big warband, bring the others on at the start of a Turn and claim a Reliquary, and in VII Supply Raid place the caches and destroy one by shooting with a HEAVY weapon and one in melee (SCENARIOS-23); in IV Trench Warfare as the defender halve your warband, place mines and pick the live ones, and as the attacker walk into a dud and a live one (SCENARIOS-24); in VI Dragon Hunt the Dragon arrives in Turn 2, Activates on a 6, crushes a model and a small piece of terrain: climb on it and strike it (SCENARIOS-26); in V Armoured Train unlock a wagon, carry a crate, hand it to a friend, destroy one and empty one, and fire the gun from the roof of the middle wagon (SCENARIOS-25); in VIII From Below halve your warband, take samples from a red pit, hand some over, steal from a Down enemy and secure them at the edge (SCENARIOS-27); in X Don't Breathe set off a gas mine, explode the cloud it leaves with a BLAST or FIRE weapon and blow up a bunker with an ELITE model (SCENARIOS-28); tap Glorious Deeds under the scenario name: a table of deeds, how to do each, and VP; a format change rolls again; ↻ Reroll changes it, and with Keep my warband on it keeps yours; ✎ Customise opens Skirmish with that roll; its Table list is grouped: Built for the scenario, Other places, Random ground (Burnt Convoy, Angel's Rest, Four Towers, Buried Sap, Redoubt Hollow) and Your maps; open each of the six places (Crossroads, Villa, Town Square, Factory, Train Station, Canal Docks) in 2D and 3D: can you tell what it is without its name? The same for the six battlefields (Gun Line, Command Post, Old Front Line, Broken Fort, Tank Graveyard, Mine Crater; SCENARIOS-29). In I the four places with no objectives are greyed, with the reason (SCENARIOS-21); on the Train Station walk a model under the footbridge, climb onto it and shoot from it, and look at the decks in 3D: planks, posts, the see-through over a model under one (MOVE-17), ▲ and ▼ (APP-246). ▶ Start: start it with the phone in portrait; the match opens in portrait, the way the phone is held (APP-207), and does not close (APP-149); with Options > Lock matches to landscape on (off on a new install) it opens in landscape.
3. **Deploy.** In 3D the view starts from behind your green zone, facing the opponent's side (APP-95). The terrain is textured in the figures' pixel style, in 3D and 2D (APP-171), with lanterns, boxes, ladders and puddles along the trench walls (SCENARIOS-15). The models to place sit in a row over the bottom row in portrait and in the panel at the right in landscape (APP-284), each with its number, and ⚡ Auto stays at the end while they scroll (APP-251); the top row says what to do; hold a token and drag it onto the table: the unit's faded figure stands where you touch (APP-252), over the green zone in a gold ring, elsewhere red while a note says why, and the ghost stays where you lift. The same place then shows the model's name with ✕ and ✔, and the top row what the spot is (cover, trench floor, distance to the zone's front): drag the ghost or tap another cell to move it, ✕ returns the token, and only ✔ places the model, with a ✔ over it (APP-96, APP-188). On a table with a free zone, the whole 6" zone is a trench, broken by two level gaps, between a 2" bank beyond the edge line and a straight parapet 2" to 4" thick before No Man's Land, with a sandbag nest on the thicker sections (SCENARIOS-14); models deploy anywhere in the trench (a crate may stand in it), nobody on the rim or the parapet, and they walk out through the gaps or climb the parapet (SCENARIOS-5, SCENARIOS-11, SCENARIOS-12). Tapping a token, then a green cell, leaves the ghost there for ✔ too. ⚡ Auto places the others (also as the very first tap of a match, with the 3D table on: every model is placed and the game goes on). Undo takes back the last placement. With an Iron Wall template (Sultanate, 800 ducats): the cannon at the end of the row is the gun battery (SIM-25); place it (✔ as well), then fire it from a model within 1" that has not moved: the flash is at the gun, in 2D and 3D, and in 3D it is a cannon on a plinth. With a Smokescreen (New Antioch, template Alba clan chiefs, 800 ducats): once all are placed a card asks which quarter to fill with smoke, or none; the quarter shows a light haze you can see through, with a dashed edge in 2D and knee high in 3D, and a shot across it lists Smokescreen -1 (RULES-22). Terrain shadows are lighter than on an earlier APK, trench walls and step edges still clear, the sunlit ground as bright (APP-227). No strip or coloured blocks at the top or the side of the 3D view, in the Eye view too (APP-218).
4. **Pick and activate.** A model that can still activate has its base filled in its side's colour (yours or the enemy's; pick yours in Options > Camera and view > Your colour: rings, bases and badges follow at once, the enemy is orange, or blue if you pick orange; Options > Camera and view > Your avatar: pick a figure and the score shows it, otherwise each side's leader); one that has activated, or cannot, shows only the thin ring. In both orientations (APP-283) the top row has the score at the left (the scenario's name, your avatar and VP, then the opponent's), the information in the middle and the camera buttons at the right; the bottom row has "Turn 1 / 5", the notifications, and ☰ and ↶. Your turn starts with the nearest model that can activate already selected (APP-187). Tap a model: it previews, its summary comes in at the left in landscape, at full height, and under the top row in portrait (APP-284), with its stats, weapons and equipment (Full status opens the full sheet, Close closes it until the next selection; APP-186, APP-197), and a panel lists your units that can still activate, its number in the corner of each card (at the right in landscape, over the bottom row in portrait), with ▶ Activate at its end and no action bar (APP-236; no orange cells, no arrows). A tap on a token previews that unit and brings it to the middle, once; then a drag, a pinch and a turn are free (APP-279). Tap the model again: nothing is activated, it stays selected. Tap ▶ Activate: it activates. A tap on an enemy, or on one of yours that cannot activate, opens the same small panel for it; a second tap on it, or on empty ground, closes it. During your Activation a tap on a friend, or on an enemy you cannot attack, does the same, and so does a tap on any unit in the opponent's turn while nothing plays. During your Activation the action bar, a column at the right in landscape and a row over the bottom row in portrait, with buttons all the same size, shows 👁, the movement button, Charge or ↩ Retreat, ✦ Act, Attack and ✔ End. The bar hides while anything plays (a move, a shot, dice) and slides back in after. With an enemy in range, Charge and Shoot are there before you move (SIM-36). Panels slide in and out.
5. **Move.** Right after activating, no range shows, a drag pans and a tap says "Press 👣 to move" (APP-260). A tap on any unit, yours or an enemy, shows its summary and opens no targets, and 👁, first on the bar, looks from your unit's eyes and back (APP-282). Press 👣: the active model's Move range shows as one smooth shape (no cells), with a hole round each enemy. Going up a trench wall uses its height (3" of the ruler for a 3" wall) with no roll (MOVE-23). Drag the model: a see-through copy of it, a line and a ruler "x of y" follow, it stops flush with walls and never within 1" of an enemy. A model that starts next to an enemy can Move too, but only beside it: the range is a small ring round that enemy (RULES-32). A tap away from the enemy says to press Retreat; Retreat on the bar, and only that, shows the Retreat range, in red, and Retreats (APP-259). Tap inside the gold ring round the copy: a second one, with its own smaller ring. A tap the range left cannot reach, but the model could from where it stands, moves the last copy there, taking earlier ones away too if it must (MOVE-20). ✔: the model walks exactly along the line (in 3D too, never through a wall; up a wall or a ladder at the same pace, beside it, APP-261) and the camera goes with it. While you lay the move the camera is free: drag, zoom and turn as you like. While the model walks a drag on the map does not move it, a pinch zooms and in 3D a tap on a side edge turns it, the model staying in the middle, also at the table's edge (APP-194, APP-237). A model can be moved onto a crate stack and a wreck top, and its figure stands on it in 3D (MOVE-7). Dragged up a wall of 2" or more, the ruler reads at least the wall's height, wherever on the top the base is put (MOVE-11). On a table with a ruin, drag a model over a broken masonry wall: it climbs over in one move with a Risky roll, only if it can end on the other side, and a tap on a tall wall it cannot climb over says why (MOVE-29); a climb's dice roll when the model reaches the wall, not before it sets off (APP-183); in 3D the walls have broken tops and windows, and a barracks, a statue or a wreck stands among the pieces (SCENARIOS-6). In 2D each level shows its height in inches at all times, and the ruler ends with the height the model would stand at (APP-205). The border of an objective takes your colour when your model would score it, in 2D and 3D; dashed gold means nobody would (APP-242).
6. **Dash.** Press the movement button again: of its 👣 and ⚡ the ⚡ lights (APP-282), and the range gets a dashed border; a third press turns movement off (APP-260). Tap a point in it (the ruler names the Risky chance), then ✔: the Dash dice roll for under a second on the roll strip, with "Tap to show the result" under them, the token moves when they land, at twice the pace of a Move and with the camera on it (APP-194, APP-208, APP-237); the camera arrives, then the dice roll (APP-253); the next choices appear while it walks; a tap on the dice starts it at once. When a rule shortens or binds the Dash, the map names it (a Trench Ghost: "Dash counts as Movement 3"").
7. **Shoot.** Tap Attack: the action bar gives way to a row with an icon per target (figure, name, distance, 🛡 in cover), the camera frames your model and all of them, turning in 3D when a wall hides some, and enemies show only a gold target icon when they can be taken, or a 👁 when they are seen but cannot; a tap on one with a 👁 says why, and the target you pick keeps its icon (APP-182, APP-203). Each ranged weapon has a ring on the ground with its name and inches and a thin dashed one at half range; with nobody in reach Attack shows 0 and still opens to show them (APP-189). Tap a target, in the row or on the table: chips tell the ways to take it when there are several, then the row shows the hit / down / out chances with ✔; ‹ goes back a step and ✕ leaves. The odds show at the left in landscape and under the top row in portrait (APP-284). ✔. The roll strip shows first on the information's side (at the left in landscape, under the top row in portrait); its frame and dice are in the shooter's colour until they land (the injury dice red); it rolls the hit dice, holds the result for a little over half a second, then shows and rolls the injury dice and holds that (APP-93); tap the strip while they roll: the hit and injury dice land at once and the result shows (APP-130). Only then does the attack play: the projectile flies and lands, in 2D and 3D (a miss flies past; a scattered BLAST goes off where it came down), and the target falls. A tap lands the rolling dice, the next one skips the pause. After that, tap the strip: the full roll card opens. "In cover from x of y" is in the middle of the top row (APP-283). With an AUTOMATIC weapon and two enemies close together, the second shot asks for its target: the same row shows both, without ✕; tap one and ✔ (SIM-41). Camera (APP-141): tap a target: in 3D the view turns, if that helps, so the shooter and the target sit side by side, and closes in until both nearly fill the space between the odds bar and the row; in 2D it closes in without turning. After ✔ the camera shows both models, turning in 3D when a wall hides one, stops, then the dice roll; before the injury dice it centres on the model taking the injury, then goes back to both; a tap on the way goes straight to the dice (APP-253, APP-288). With Options > Follow the shot on Always, a shot at a target over 12" away in 3D rolls its dice the same way, then the camera flies with the projectile to where it lands; a tap skips the flight (APP-99). While a target is armed, a dashed line runs from the shooter to it with its distance on a tag (`9.5" / 24"`); it turns amber past half range (Long Range), also in the Eye view (two rings) and when aiming at a point (APP-167). Select a Trench Cleric (or a model with a Musical Instrument): its aura shows as a dashed ring on the ground, in 2D, 3D and the Eye view; Options > Show all auras shows every one (APP-169). At an enemy beside one of your models the card warns, and one die rolls before the hit dice.
8. **Fight or Charge.** Tap Charge: the row shows only the enemies you can charge; tap one, then ✔; then Attack and Fight the same way: the swing plays, the dice land in step with it, and a Down or Out result shows on the model. Move a unit with an enemy near, then tap the dimmed Charge: the top row says the Move used it. Charge an enemy with wire between you and a way round it: its row has two entries, and "Over obstacles" shows the Risky roll and goes straight through the wire. After a Fight, with a gun without ASSAULT and an enemy in reach, the dimmed Attack button says why.
8b. **Spells and Black Heart** (if your warband has them). Tap Act: the same row, with your own model for what needs no target; pick a target, then the spell and its cost, then ✔ (APP-182). A Goetic Spell you cannot cast is greyed after the others; a tap on it says why, and Act is greyed when none can be cast (APP-215). After casting a spell at terrain or a place (Undo Creation, Left-Hand Path) the row closes and the game goes on (APP-152). Picking your own unit brings the camera to it, and after Left-Hand Path or Goetic Portal the camera is where it lands (APP-268). A Heretic with Black Heart shows ♥ on the bar (and in the row, beside ✔); tap it (lit), then Dash: Black Heart is cast on the Dash roll. A model with Blessing Markers shows ✦ +0; each tap adds one, then back to +0 (APP-139). Burning Inferno: nothing flies until its dice have landed, then one fireball (APP-289).
9. **A prompt mid-roll.** When the AI attacks with Blood Markers to spend, or an Injury or evade choice comes up, the question opens (at the left in landscape, under the top row in portrait; ▾ folds it away) with the choice and its chances; picking one carries on. When you attack and are asked about the injury (Blood Magic, the target's Blood Markers), the hit's dice land first and stay on screen beside the question; after your answer the camera centres on the model taking the injury and stops, then only the injury dice roll (APP-209, APP-288).
10. **Status effects.** A model with Blood Markers shows the 🩸 icon with its count over it in 2D and 3D; a "+1 🩸" rises once when it gains one.
11. **Model sheet.** Long-press any model (yours or the enemy's, 2D or 3D): its full status opens over most of the screen (APP-255), one column in portrait, two in landscape, with ✕ at the top right (Back and a tap outside close it too): name and cost, stats and state, then weapons and equipment (tap a line for its card), and effects, keywords and abilities as chips (tap an effect or ability for its text, one at a time). Each keyword has a drawn icon and its word in the colour of its group (APP-198). Under Actions the latest Activation shows, each action followed by the dice it rolled (tap them for the roll's details); All Activations opens the earlier ones.
12. **Dice history.** Tap 🎲 at the top right (APP-283): every roll, newest first, over most of the screen, with Mine / Opponent / All filters; tap a roll for its dice and calculation; ✕, Back or a tap outside closes it.
13. **Undo and Menu.** Make a move, tap ↶ at the bottom right (beside ☰): the model goes back and can act again. Tap ☰ during the AI's turn: a dark see-through pause screen covers the match and the AI stops; Resume and it carries on. Log shows the log with a back arrow, Rules the quickstart guide, Options opens over it, Restart, Concede and End match each ask their own question. On its side the buttons stand in two columns under Resume, all one size (APP-210). Tap Save match, End match, then Load match on the main menu and the save: it opens within about 10 seconds with the same table, models and score (APP-211, APP-223). Then leave a match with End match and without saving, close the app and open it again: the menu, and Load match has it, marked Autosave (APP-249).
14. **End an Activation.** ✔ End: the note "You end X's Activation." shows in a notification in the middle of the bottom row (APP-283), with an icon for the reason (⌛, ✔, ⚡✕, ⬇, ☠, ↻, 📜), and stays until the AI's first action or a tap. When the AI's last Activation ends and it is your turn, a model is selected at once and the units show with the notification, which leaves after 2 seconds (APP-187, APP-283).
15. **The AI turn.** The AI moves, shoots and fights, waiting half a second before each action (a tap skips the wait; APP-212); the same kind of notification (one size, icon and message; APP-185) names what it does, with an icon (🎯 shoot, ⚔ fight, ✨ spell, ✚ heal, ▲ buff, ▼ debuff, ➜ move); your own actions get none; tapping it opens the acting model's sheet. An open panel (a model's full status, the small panel, the roll history, the warbands, an explanation) closes when an action plays; a question and the pause screen stay. The camera shows both models, turning in 3D when a wall hides one, stops, then the dice roll; before the injury dice it centres on the model taking the injury (APP-288). In 3D, a wall between the camera and the action turns see-through.
16. **Camera.** At the top right: 2D/3D switches the view, 🎲 the rolls, 📏 the tape, and ▼ `All` ▲ what terrain shows (APP-283); there is no button to centre or turn. While a unit walks the camera stays on it; while you pick a unit or choose a route it is free (APP-237, APP-279; Options > Camera follows the action off: never held). Otherwise zoom and pan with the fingers; in 3D a tap on the middle of the left or right edge (not on a model) turns the table a little that way; two fingers never turn it (APP-97). A tap on a model puts it in the middle, the zoom unchanged, unless you are picking it as a target (APP-101). When the opponent has finished and it is your turn, the camera goes to your nearest model that can activate, and it is selected (APP-187); when you are asked something about a model, to that model (APP-98). When an Activation ends and the next is yours, also when it is your last unit, which activates by itself, the camera goes to the model that acts, once, at your zoom; then it is free (APP-253, APP-291).
17. **Eye view.** Tap Attack with a model that can shoot, then 👁 in the row (there even with every enemy out of range, APP-221): the view is from the model's eyes and looks where your finger goes, a drag down looks down and a drag left looks left (APP-222), its targets ringed with a gold target icon over them; the crosshair is red on what the model sees and can reach, an amber X with the distances on what is seen but out of range, white on a wall or the sky (APP-203); every target offered can be seen in the Eye view, not behind terrain (APP-250); tap a target, then choose and ✔ in the same row (APP-182). With a point weapon (Grenade Launcher, Bombard, Rend the World), pick "A point" in the row (offered with no enemy in sight), then 👁: 🎯 Fire at the lower right shoots the ground, or the enemy, under the crosshair, and is grey where it cannot (a tap says why); on the table, tap the ground and 🎯 stands beside the point (APP-216). The camera follows the shell at half speed: a drag looks round it, a pinch comes closer, a tap skips it (APP-285). ⤢ or ‹ goes back with the choice kept. From a unit's panel 👁 looks from its eyes, and the plate names what is under the crosshair, its distance and the parts seen (APP-271); only the part under the crosshair is outlined, where it is seen, with no tint and no other part (APP-278), and on a weapon, banner, hand, foot or base the plate says it does not count (APP-272).
18. **End of game.** Play on, or ☰ > Concede (it asks first): Game Over shows the result ("You conceded.") and offers Play again. In an Elimination match the number beside the Turn is the value taken (👑), and the end card names the winner by it (SCENARIOS-19).
19. **Builder.** Main menu > Warband builder: New warband asks the format first and the editor opens with its ducats and Glory (900 Flex: the Glory − / + trades 30 ducats); warbands are grouped by faction, each with its format; tap one to open it, tick an item in a model's kit (it feels instant, its price updates); in a Court warband of Greed, a Goetic Warlock's Customize offers Goetic Powers and no weapons; ⋮ shows Edit, Duplicate, Share, Export, Delete; "Start from a template" opens full screen and lists templates for the chosen size.
20. **Odds Calculator.** Main menu > Single player > Odds calculator. Opens; pick attacker, weapon and target: the chances and "How it was worked out" fill in.
21. **Portrait.** Turn the phone to portrait during a game: the top row, the map, the action bar, the dice and the full status of a model all fit; nothing is hidden behind the notch.

---

## B. Phone-only tests

### BUILD-1 [PHONE]: a campaign, in portrait and landscape
From: BUILD-1's pull request.
1. Main menu > Campaign > Campaign warbands, bring one of 700 ducats from the Builder; then New campaign: pick it, a Patron and 6 games. Expect: the camp, with the standings, the next game and your warband, all readable in portrait.
2. Play the game (Concede is enough), then Continue at Game Over. Expect: the after-battle steps, one after another, each with its dice.
3. In the middle of a step close the app and open it again. Expect: the campaign is where you left it, with the same dice.
4. In the Quartermaster buy a weapon, give it to a model, sell another piece. Expect: the lists scroll and every button can be reached with a thumb.

### APP-246 P3: ▲ ▼ and the cut on the 2D map
From: PR 310 (f3d9850). On a table with buildings (Crossroads), in portrait and landscape.
1. In 2D and 3D pick a unit in the open beside a ruin, one on its roof and one under a catwalk. Expect (APP-280): all of the terrain shows; only the deck right over a unit is a dashed outline.
2. Tap ▲ and ▼ at the top right, in 2D and in 3D, in landscape and in portrait with one hand. Expect: easy to reach and to hit (APP-283); the terrain goes down and up a level, with the ceiling between them (`All`, `5"`, `2"`). Picking another unit puts it back to `All`.
3. With a unit active and Move on, tap the wall of a ruin or a pillbox the unit can get into. Expect: the walls are sliced 2" above its floor, dark with stripes, and nothing is laid; the next tap inside lays the way in, sliced until the Activation ends. A unit that starts or walks inside, yours or the opponent's, slices it too.
4. While placing your models take the ceiling down with ▼. Expect: you can place one under an upper floor, and the ceiling stays where you put it.
5. In 3D with Show timings on, say the fps before and after a ▲ or ▼.

### APP-54: the tactical HUD on the phone (also APP-28 H3-H5). Only step 8 is left.
From: APP-28 (a4a2eef, 91de339), APP-48 to APP-53 (86323a0 ... 3ed09d3), APP-80 to APP-91 (a44d98f ... 45e41ea). Landscape first, then portrait.
1. With many models, pick a unit. Expect: the base of each model that can still activate is filled in its side's colour, the others show only the ring; a tap on one of yours marks it in the panel of units, and ▶ Activate there activates it (APP-236). The top row (score, information, camera) and the bottom row (Turn, notifications, ☰ ↶) never touch a panel, in both orientations (APP-283).
2. Activate a model and arm an attack so the target card shows. Expect: the action bar is at the right in landscape and over the bottom row in portrait, with buttons of one size; the targets take its place, and the odds show at the left or under the top row (APP-284).
3. Open the Menu (☰, bottom right). Expect: the pause screen covers the match, with ✕ at the top right.
4. In portrait, arm an attack so the odds bars show at the top. Expect: they sit under the top row and do not run under it.
5. Shoot when both models are in the upper part of the screen, then in the lower part. Expect: the dice stay on the information's side in both, and the camera keeps both models clear of it.
6. Watch the camera follow a shot in 3D and in 2D, once with the shooter and target on a diagonal. Expect: the two models fill most of the screen between the top row and the bottom edge, never under the top row or the dice. (APP-141) In 3D, do it once with the shooter or the target behind a wall. Expect: the wall opens in a wide round hole and the model in it is sharp and in its own colours, not a blue or red shape. (APP-100)
7. Long-press a model in landscape and in portrait. Expect: its full status covers most of the screen in both, with ✕ at the top right; the dice history (🎲) does the same (APP-255).
8. In 3D, aim a point ACTION and tap 👁. Expect: at the top right 2D/3D becomes ⤢ and ▼ ▲ the zoom, and at the upper left, under the score, a small map shows your model and the way it looks.
9. (Passed 2026-12-21; the Classic layout and its switch are gone since APP-28 H7, 2026-12-28.)
10. Deploy by hand, then get asked a choice in the middle of a roll. Expect: in landscape a sheet slides in from the left, under the Menu row, and in portrait from the bottom (APP-180), with the choices, not the drawer; ▾ folds it to "Your choice ▴", and the map beside or above it can still be tapped.
11. Do step 10 in portrait, then activate a model and arm an attack. Expect: every button can be reached and read; the action bar wraps onto a second line instead of running off the screen.

**Results on 0.2.494 (CI build of 34f490c), Christian, 2026-12-18** (the planner's changes since then reword several steps; re-run those):
- Step 1: pass. Step 2: pass in landscape; in portrait the counter sits above the action bar but Attack opens a tall target list over the map (APP-137, backlog). Step 3: pass as worded (camera buttons under the Menu row in portrait are to move to the corner, APP-138, backlog; the Game panel goes, APP-140, backlog).
- Step 4: fail. The odds bar is too long and not tall enough and runs under the Menu and turn chips (APP-133, backlog).
- Step 5: fail. The roll strip stayed at the bottom both times (it goes to the top centre, APP-131, backlog). Step 6: fail. The camera zooms out during a shot and does not fill the screen with the shooter and target (APP-141, backlog).
- Step 7: the sheet slides in from the right; width, placement and the dice-history half were not checked (APP-142, done, 08, changed the sheet).
- Step 8: not run. The warband (Court infernal elite) had no point action; Burning Inferno does not offer one (RULES-15, finding). Run it with a Grenade Launcher, Bombard or Spear of Apollyon model.
- Steps 9 to 11: not run.
- Step 10, Christian, 2026-12-21: works, but in landscape the sheet should slide in from the left (done, APP-180; re-run step 10 on the next build).

**Results on 0.2.797, Christian, 2026-12-21:** steps 4 to 7 and 9 to 11 pass (1 to 3 passed before). Step 8 (point action in the Eye view) was skipped: **only step 8 is left.** Note on step 9: switching the HUD option in the middle of a match only took effect in a new match; no fix needed, since APP-28 H7 removed the Classic layout.

### APP-38: unit sprites on the 3D table (APP-36 S0-S4). **Gate: APP-36 S5 tuning works from this.**
From: the APP-36 commit.
**Postponed (Christian, 2026-12-18):** run the faction figure lines below only after APP-146 (backlog) has redrawn every figure at 128 px. Each APP-146 part rewrites its faction's line for the new figures. Until then nothing here needs running.
1. Play a Court warband (two Hell Knights, two Yoke Fiends, a Praetor, Wretched) in 3D. Expect: each Court model is a pixel-art figure that stands still on its base and breathes by a pixel (nothing jitters, hops or swings; APP-143), not the hooded placeholder; the two Hell Knights and the two Yoke Fiends look different; other factions keep the placeholder.
2. Move, Dash and Charge. Expect: the figure walks (faster on a Dash), charges with its own row, and faces the way it goes; turn the camera 180° and it faces the other way on screen; turn the camera slowly round a model and it turns round once, without moving off its base (APP-143).
3. Attack in melee and at range. Expect: the attacker plays the swing or shot of its weapon, and the blow lands as the target recoils; a missed target does not move.
4. Knock a model Down and take one Out. Expect: the Down one recoils, then stands still, greyed, with the amber ⬇ badge over it, upright on its base; the Out one burns away.
5. Look at a model behind a wall. Expect: its silhouette shows the same pose.
6. Watch the fps counter with a full Court warband on the table. Expect: within about 10% of a game without Court models. In Logcat (tag TC3D) the "sprite sheet ..." lines give the texture memory: about 5 MB a cut.

- Also (APP-146 P1) the Court at 128 px: every figure has a new design, at the same size on the table. Look at the Hell Knights' banners, the Praetor's wings, the Sorcerer's three heads and the Pit Locust, and check that Builder figures show every head whole.
- Also with a New Antioch warband (APP-37): each of its models shows its own figure, and a shot or swing shows the weapon used. Say which figures are hard to tell apart.
- Also (APP-63 P1) hire each Mercenary in a New Antioch warband (Communicant Anti-Tank Hunter, Combat Biologist, Observer, Witchburner, Ammo Monk, Mamluk Faris with each of its three loadouts) and the same ones in a Sultanate, Trench Pilgrims or Procession warband: each shows its own figure, not the placeholder, and attacks with its weapon.
- Also (APP-63 P2 part 1) in a Sultanate warband of the Defenders of the Iron Wall variant: the Silahdar (red coat, steel kulah helm, halberd-gun), Janissary Officer (tall white felt cap, siege jezzail), Sipahi Automaton Cavalry (brass automaton with a cog on its back; check all three loadouts) and Sultanate Sapper (desert wrap, goggles, alaybozan and shovel) each show their own figure, not the placeholder, and attack with their weapon.
- Also (APP-63 P2 part 2) in Sultanate warbands: Janissary (blue coat, tall white cap), Faris, the four Azeb (skirmisher and flamer, plain and Kavass), Jabirean Alchemist (gas mask, satchel), Sultanate and Master Assassin (check the bow, dagger and khanjar), Dervish (white robe, tall felt hat), Takwin Homunculus, and the Yüzbaşı (same figure as the Silahdar). The Lion of Jabir and Brazen Bull are humanoid homunculi (Christian, 2026-12-18), redrawn in APP-146 P2 (backlog): the Lion hunched, with a brass lion mask and claws; the Bull a giant in a bronze bull helm that holds its weapon. Check they stand on the base and attack, and that the Bull's Flame Cannon throws a jet from its hand. Each shows its own figure, not the placeholder. Say which are hard to tell apart.
- Also (APP-63 P3) in Heretic Legions warbands: Heretic Trooper (grey coat, kettle hat, rifle), Wretched of the Legions (ragged hood), Anointed Heavy Infantry (black plate, red brand, great pauldron), Heretic Priest (black cowl with horns, staff), Death Commando (gas mask, claws, back unit), Chorister (white robe, halo), Barbed Wire Banshee (pale grey, wire-bound face) and Artillery Witch (wide black hat; check the bomb throw). The War Wolf is four-legged: check it stands on its base and that its chainsaw jaw reads in the attack. The Goetic Warlock and Sin Eater should still show the Court's figures. Each shows its own figure, not the placeholder. Say which are hard to tell apart (the Banshee and Chorister are both pale).
- Also (APP-63 P4) in Heretic Naval Raiders warbands: Heretic Raider (oilskin sou'wester, boarding axe), Wretched, Anointed Heretic Raider, Heretic Captain (peaked cap), Abyssal Commando (brass diver's helm, hull drill), Drowned Chorister (pale, kelp crown) and Sea Hag (check the bomb throw). The Goetic Warlock and Sin Eater should still show the Court's figures. Say which are hard to tell apart.
- Also (APP-63 P5) in Trench Pilgrims warbands: Trench Pilgrim (wide hat, sackcloth), War Prophet (thorn crown, grey beard, red cape), Castigator (tall cone hood, flail), Communicant (bandaged head, great flail; check it stands on its 40 mm base), Stigmatic Nun (white wimple), Ecclesiastic Prisoner (sack over the head), Anchorite Shrine (60 mm, stone shrine on its back; check the mace and the Catherine wheel swings are not cut off) and the hired Sister of Saint Cosmas (also in a Procession warband). Say which are hard to tell apart (the Nun and the Sister are both white).
- Also (APP-63 P6) in Procession warbands: Lazarist Prophet (purple mitre, grey beard, loudspeaker horns on the back), Lazarist Communicant (iron cone cap over a gas mask; check it stands on its 40 mm base), Lazarist Castigator (purple-black cone hood, flail), Leper-Pilgrim (grey hood, sores, bell; the smallest figure) and Leper-Knight (steel great helm, purple tabard). The Nun, Prisoner, Anchorite Shrine and Sister should show the Pilgrims' figures. Say which are hard to tell apart (Castigator and Communicant are both purple).
- Also (APP-63 P7) in Black Grail warbands: Lord of Tumours (50 mm, swollen, boils), Plague Knight (steel beak helm), Corpse Guard (skull helm, shroud), Executor (dark hood, great axe), Grail Thrall and Bereaved (both small; Bereaved in a black veil), Herald of Beelzebub (fly head, wings; check it flies/moves on its 40 mm base), Amalgam (60 mm mass; check its melee and ranged shots) and the Grail Hound (four-legged, 60 mm; check it stands on its base). The Sin Eater keeps the Court's figure. Say which are hard to tell apart (the Thrall and Bereaved, both small and ragged).

**Results on 0.2.534, Christian, 2026-12-18 (HUD checks that the merged plans changed):** filled bases instead of chevrons, ▶ Activate in the action bar and the centred equal-size action bar (APP-127 to APP-129): pass. The pause screen from ☰ with Resume, and the camera buttons in the very top right corner (APP-138, APP-140): pass. Targets picked on the board and the two-line odds bar (APP-137, APP-133): pass with changes: the camera should move as close as possible so the acting model and the target both show (APP-141, backlog), the force counter goes to the top centre in portrait and the odds bar is longer in landscape (APP-150, backlog).

**Faction figures (APP-63), 0.2.534, 2026-12-18:** only the Sultanate was looked at: every figure is fine except the Lion of Jabir and the Brazen Bull, which should be humanoid homunculi, not four-legged. Heretic Legions, Heretic Naval Raiders, Trench Pilgrims, Procession and Black Grail are not checked: Christian keeps the figure checks until the sprites are redesigned at 128x128.

### BUILD-3c: the update banner
Needs a GitHub Release newer than the installed build: on GitHub, Actions > Release > Run workflow (BUILD-20, `release.yml`; it publishes publicly, run it only for a build you want out). It also runs every night at 05:00 Lima time and publishes when code changed since the last release and its CI passed. Until one exists the banner cannot show.
1. With a release published whose tag is `v0.2.<N>`, N above the installed Version in Options, open the app (online). Expect: the menu shows "Version 0.2.<N> is out" with Download; Download opens the release page in the browser.
2. Install that release over the app, open it. Expect: no banner. Then switch on airplane mode, clear the app data and open: no banner, no error.

### APP-264: the menus fill the screen in landscape
From: APP-264. `[PHONE]`
1. Hold the phone in landscape on the main menu. Expect: no status or navigation bar, and a swipe in any direction moves nothing.
2. Turn to portrait. Expect: the bars are back.

### APP-122: the menus fit the phone's screen
From: APP-122 (replaces APP-111, which failed 2026-12-18). Check in landscape first, then turn the phone to portrait. Steps 1 to 3 are the main menu (APP-148, APP-233); Steps 4 to 7 are Skirmish (APP-123, rewritten for APP-147 after steps 4 and 5 failed on 0.2.534); Steps 8 and 9 are Quick match (APP-124, APP-147). Step 10 is the other menu screens (APP-125).
1. Open the app in landscape. Expect: a slim title strip at the top (Trench Crusade 2D Alpha, Rules v1.1 · version, small figures), then two rows filling the screen with no scrolling and nothing cut off: Campaign, Single player, Play online and Warband builder ("N saved warbands") as four large buttons of one size, then Load match, Map builder, Library, Quickstart rules and Options. With nothing saved, Load match is greyed and says there are no saved matches. Single player opens four large buttons: Skirmish, Quick match, Warband vs warband and Odds calculator; ← and the system Back return (APP-265).
2. Play a match from Single player > Skirmish, save it in the pause screen, end it, and come back to the menu. Expect: the Load match button shows the newest save's format, scenario and Turn. Tapping it opens the list, newest first, with both warbands; tapping a save plays on from there, and 🗑 asks before it deletes.
3. Turn to portrait. Expect: the compact header on top, then Campaign and Single player, Play online and Warband builder in two rows of two, then Load match and Map builder, Library and Quickstart rules in rows of two, and Options alone on the last row, filling the screen with no scrolling and nothing cut off. In Single player the four buttons are two by two.
4. Open Single player > Skirmish in landscape (APP-147). Expect: the title Skirmish centred at the top; three columns with no scrolling: on the left You and AI (Faction and Warband drop-downs, each with only its cost in ducats and model count under it) and a Warband builder button at the bottom; in the middle Scenario, Table, the map, and ▶ Start at the bottom (an amber note beside it names what is missing; tapping it opens that drop-down); on the right Format, Deployment, Your edge and AI style.
5. Turn to portrait (APP-147). Expect: the title centred; ▶ Start at the top under it, staying there while the rest scrolls (the note beside it names what is missing, or shows "A vs B"); then one column that scrolls: You and AI, the Warband builder button, Scenario, Table, the map as wide as the screen, Format and AI style, Deployment and Your edge.
6. Open every drop-down, including a Warband list with many templates, in landscape and then in portrait. Expect: each list stays on the screen; a long one scrolls inside itself and opens at the current pick; the last entry can be reached and picked.
7. Open and close the Warband drop-downs of both sides several times, switching faction in between. Expect: they open at once, with no pause.
8. Open Single player > Quick match in landscape (APP-124, APP-147). Expect: the title Quick match centred; no scrolling; the Format drop-down on the left with ↻ Reroll and ▶ Start stacked under it, the table large with the match text beside it. Reroll gives a new match each tap.
9. Turn to portrait. Expect: the title centred, Format on top, the table large, the text under it, and Reroll and Start side by side in a bottom bar, with nothing to move or scroll.
10. Open Warband vs warband (from Single player), Quickstart rules, Library and Options, in landscape and then in portrait (APP-125). Expect: no sideways-scrolling row anywhere and no page scroll; each choice is a drop-down (in Warband vs warband pick each side by Faction, then Warband); only the results, the rule text, the books and an Options group's rows scroll inside their own pane. Options in landscape: the group names on the left, the tapped group's rows on the right; in portrait one group open at a time.

**Results on 0.2.534, Christian, 2026-12-18** (the Skirmish, Quick match and main menu layouts were replaced by APP-147 and APP-148, both done, 08; re-run steps 1 to 9):
- Step 1: pass. Step 3: pass. Step 2: pass with changes (Rematch card as three rows: format and scenario, your warband, the AI's warband; done in APP-148).
- Step 4: fail. Everything fits, but an opened drop-down list is cut off at the bottom of the screen; Christian gave a three-column landscape layout (APP-147, backlog). Step 5: fail. Portrait should favour vertical scrolling, ▶ Start at the top, one main column split into sections, and its expanded lists are cut off too (APP-147, backlog).
- Step 6: not run. Step 7: pass, with changes (centred title; Reroll and Start stacked under the Format drop-down in landscape; APP-147, backlog). Step 8: pass.

### APP-13 (phase 6): Eye view and the followed shot on the lowest-end phone
From: APP-13 phases 4-5 (2026-12-13).
1. On the oldest phone you have (about 5 years old, 2 GB), open the Eye view and drag to look around. Expect: it stays smooth (about 60 fps while dragging, never below 45).
2. Fire from the Eye view and watch the followed shot. While it flies, drag and pinch (APP-285). Expect: smooth all the time; a tap skips it at once. The camera reaches the blast as the hit dice stop (when the shot catches a model), and a scattered shot lands where the log says.
3. Look from the eyes of a model in a trench, on a bank and behind a wall. Expect: what you can see matches what the game says is in Line of Sight (aiming at a hidden spot is refused). The small map under ⤢ turns with you, and the picture never freezes while you drag.

### APP-156: Spanish language (APP-64)
From: APP-64 (PR 82). Text that does not fit is what only the phone shows.
1. On a phone set to Spanish, a fresh install starts in Spanish. Otherwise: Menu > Options > Language > Español; the screen changes at once. Read Options to the end. Expect: no row is cut or overlaps.
2. Read a page of the Guide. Builder: open a warband, break a rule on purpose (too many of one model) and read the error, then open the ⓘ of a weapon. Expect: names, rules and lore in Spanish, the English name in small type under the title.
3. Library: search a book by its Spanish title, then by its English one. Expect: both find it.
4. Quick match, landscape. Dash, shoot, charge and, with a Court warband, cast a spell. Expect: no label of the action bar is cut; the roll strip and the roll history say IMPACTO, HERIDA, FUERA DE COMBATE... and names and results can be told apart even when a long title is cut with "…".
5. Open the target card, the calculations ("how") and a model's sheet. Expect: odds as "58 %", Spanish sentences, the English name under the Spanish one, and an ability opened shows its English name first.
6. Turn the phone to portrait and play one Activation. Expect: the same, nothing over anything else.
7. ☰ > Options > Language > English during the match. Expect: the match goes on in English; the log lines already written stay in Spanish.
Note any Spanish word that reads wrong: the translation is a draft for you to correct.

### APP-255: the panels over most of the screen (2fd55404)
1. In a match, portrait and then landscape, tap the score. Expect: both warbands over most of the screen, side by side in landscape and one under the other in portrait, each with its faction and variant, how many models and how much value are left, and each kind of model with its figure and how many are left; Down and out of action can be told apart, and the Glorious Deeds are at the end.
2. Tap a kind of model, then ✕. Expect: its full status opens, everything can be read, and ✕ goes back to the warbands.
3. Tap 🎲 at the top right, then close it with Back and with a tap outside. Expect: the roll history opens over most of the screen and closes both ways; there is no handle at the top centre any more.

### APP-164: the roll strip in portrait
1. Portrait, HUD on. Roll dice several times (a shot, a charge, a Dash, an Injury Roll) and rotate once mid-game. Expect: every roll strip appears under the ☰ row and the camera buttons, as wide as the screen, never at the bottom; tapping it opens the full card at the same place.

### APP-165: Eye view zoom and centring [PHONE] (56284b4)
1. Aim a shot or a point and open the Eye view (👁). Pinch to zoom in and out, then use + and −. Expect: the view zooms up to ×5 with a "×N" label; one finger still turns, and turns slower the more you zoom.
2. Tap a point on the ground, then an enemy while choosing a shot's target. Expect: the view turns smoothly so the tapped point is under the crosshair; a tap on the sky or a wall does nothing.
3. ⤢ back to the table, then 👁 again. Expect: the new Eye view starts unzoomed.
4. Choose Burning Inferno (or Light of Samael) in the spell sheet. Expect: 👁 is offered, its targets are ringed in the Eye view, and tapping one arms the spell at it.
5. (APP-166) While aiming a BLAST weapon (not a Grenade) or Burning Inferno at a point, tap an enemy, on the map and in the Eye view. Expect: it becomes the target.

### APP-168: the blast sphere [PHONE] (b9d976b3)
1. Aim a BLAST at a point next to a building corner in 3D. Expect: a see-through sphere of the blast's size, flat where the corner cuts it; every model it would hit has a burst over it with its chance; turning the camera stays smooth.
2. Cancel the aim, then aim again and shoot. Expect: the sphere and the marks go both times.

### APP-67: "View in book" [PHONE] (APP-66)
Needs the books in the Library (Main menu > Library).
1. In the Builder, open the info of 3 items from 3 factions and tap the 📖 source on each. Expect: the book opens on the page where the rule is printed; back returns to the card.
2. In a game, open the model sheet and do the same for one weapon and one ability. Expect: the same, and the game is unchanged.
3. Open a roll's explanation and tap a weapon's line, then an ability's. Expect: each opens its card; its 📖 opens the page; back, back returns to the explanation.
4. Open the same book from the Library. Expect: it opens at the page you last read there, not at the page of the rule.

### APP-108: Play online, two phones [PHONE]
From: `APP: APP-108`. Two phones with the same version, at least one on mobile data.
1. Main menu > Play online on both. One opens a room; the other scans its QR code (the camera is asked for once), or types the code. Expect: each sees the other's warband, and the match opens on both when the host starts it.
2. Play to Turn 2. Expect: each sees the other's moves and dice as those of the AI. **Note whether the ruler lags on the joiner's phone while dragging a model.**
3. Turn the joiner's connection off for 20 seconds. Expect: a note on both phones, and the match goes on by itself after it is back.
4. Close the host's app from the recent apps, open it, Play online > Resume. Expect: the same table on both. **Note how long "Loading the match..." takes.**
5. Finish or concede. Expect: the joiner reads that the dice were fair, and Rematch on both phones starts another match.

### APP-109: Play online, a browser and a phone [PHONE]
From: `APP: APP-109`. The PC at https://tc-web.trench2d.workers.dev and the phone with the newest APK (both must show the same version).
1. PC: Play online > Host, open a room and press "Share the code". Phone: join by typing the code. Expect: each sees the other's warband, and the match opens on both.
2. Play to Turn 2, and reload the page on the PC once on the way, then Play online > Resume. Expect: the phone says the other player is away, and the match goes on after Resume.
3. The other way round: the phone hosts and the PC joins, to Turn 2.
4. If you have an iPhone or iPad (iOS 18.4 or later) at hand: open the page in Safari, Share > Add to Home Screen, open it from there and join a room. Expect: it fills the screen, the keyboard opens for the name and the code, and the match plays. **Note anything that is slow or cannot be tapped.**
5. (APP-247) PC: Play online > Host, "Anyone", open a room. Phone: Play online > Join, tap the room in the list and "Join the room", without typing a code. Expect: the match opens on both.

### APP-120: the 3D table in the phone's browser [PHONE]
From: `APP: APP-120 P2d`.
1. Open https://tc-web.trench2d.workers.dev in the phone's browser, start a Quick match and press 3D. Expect: the table opens within a few seconds. Turn it, zoom and play one attack. **Note whether it is smooth, and the phone and browser.**

### APP-239: lag on the web page [PHONE]
From: `APP: APP-239 P2`. Both phones passed the 3D timing (60 fps). On each phone, https://tc-web.trench2d.workers.dev, reloaded once:
1. Options > Show timings on. Start a Quick match and stay in 2D: tap a unit, Activate, Move, Dash, End. Expect: no visible stop after a tap, and the map as before.
2. Zoom in and drag the map. Expect: a little softer while it moves, sharp a moment after it rests.
3. The same turn in 3D. Say if anything still feels late, and send a screenshot of the timings. Not a gate.
4. (APP-240) Press 3D. Expect: the map stays and answers until the table is there, and nothing freezes. Go back to 2D and press 3D again.

### APP-244: sound effects [PHONE]
1. With your own music playing, play two Turns of a Quick match in 2D. Expect: shots, blows, steps and dice are heard as the picture shows them, and the music goes on.
2. The same for one Turn in 3D.
3. Leave the app in the middle of an action. Expect: the sound stops.
4. Options > Pace, animation and sound: set both volumes to Off, then back. Expect: silence, then a sample at each volume you pick.
5. If there is an iPhone at hand (iOS 18.4 or later), open the web page in Safari. Expect: sound after the first tap, none with the silent switch on.

### APP-161: Pass and play [PHONE]
1. Skirmish > Opponent > Pass and play, pick both warbands (one with Explosive Charges or mines) and Start; two people play a full Turn each. Expect: "Pass the phone to <warband>" comes at each change of player and shows nothing of the other side; the phone does not turn round when it comes up. **Note how long the 3D table takes to come back** after "I have it".
2. Options > "Skip the curtain" on, play a few Activations. Expect: the table changes to the other player at once.

### APP-184: the right panel by touch [PHONE] (APP-284)
1. In landscape, activate a model that can attack and Charge, and tap each button of the bar five times, without looking closely, as when playing. Expect: the right button answers every time, under your right thumb. **Note any miss, and which button.**
2. Drag a unit out of the panel onto the table, then scroll the panel up and down. Expect: a drag to the left takes the unit, a drag up or down scrolls, and neither does the other's work.

### DOCS-17: no stale "not simulated" (APK and web) [PHONE]
From: 23f86907.
1. In the Builder load any New Antioch template. Expect: its note has no "Not simulated" sentence, and no warning names BLAST, CUMBERSOME or PISTOL.

### RULES-36: the Slavemaster's Commands [PHONE]
From: PR 246, APP-269. APK and web.
1. Skirmish with a Praetor or Sorcerer with Slavemaster and a Yoke Fiend within 18": cast it and choose Move. Expect: the camera goes to the Fiend with its movement on; drag it, ✔ (it can go in steps), then Done, and the caster goes on. Another time choose Fight, with an enemy next to the Fiend, and Shoot, with a gun and an enemy in sight. Expect: the row of its targets opens by itself; pick one, then ✔.
2. End that Activation. Expect: the Fiend can still be activated that Turn.

### RULES-34: the cards of the kit now played [PHONE]
From: PR 244, 247, 248 and 250. In the Builder give one model Tartarus Claws (Heretic Legions) and another warband's model the Bestial Skin Cloak.
1. Tartarus Claws: Fight until an attack takes the target Down or Out. Expect: a choice of where to move, up to 3", or to stay; after moving next to another enemy, Attack is offered again, against that enemy only, and only once per Turn.
2. Bestial Skin Cloak: Fight, or Dash. Expect: before the roll a card asks whether to use the cloak (+1 DICE or +1 INJURY DICE in a Fight, +1 DICE on a Dash); once used it is not asked again that Turn.
3. A Goetic Warlock hired by Heretic Legions: cast a spell with a Blood Marker on an enemy. Expect: the panel counts Blood Markers, not Sin Markers, and asks whose to take when there are several.
4. Piece of Silver (Praetor): before an attack press the silver button, then attack. Expect: the odds rise, one die counts as a 6, two are left, and it is off again for the next roll.
5. Trench Companion: give it to a model, with the Mercy Companion, and start a match. Expect: the animal is placed right after its owner; beside a Down friend away from enemies, a Move can take the friend along at half distance.
6. Lordship of This World (Praetor): start a match. Expect: after both sides are placed you tap a piece, then where it goes, see the table changed in 2D and 3D, and can keep it or try again. Do it once online too: both screens show the same table.

### APP-190: the measuring tape by touch [PHONE]
From: PR 185.
1. Tap 📏 at the top right, in 2D and in 3D, in portrait and landscape, and drag from one of your models to an enemy, then between two spots of open ground. Expect: a line with its distance follows the finger, an end on a model snaps to its base, and two fingers still zoom.
2. Tap a model, then 📏 again or ✕. Expect: the tap does nothing while the tape is on; after it, taps work as before.

### APP-182: the target row and the Eye view by touch [PHONE]
In landscape, then again in portrait, with a model that has three or more targets (Skirmish, a gunner in the open):
1. Tap Attack and pick five targets by their icons, going back with ‹ each time; swipe the row sideways (the panel up and down in landscape) when they do not all fit. Expect: the icon under your finger is picked every time, and a swipe never picks one. **Note any miss.**
2. Tap 👁, turn the view with a finger, zoom with a pinch, and tap a far target. Expect: that target is picked, and its chances show in the row.
3. Look at the table before picking. Expect: your model and every target are on screen, none under the row, and the 👁 marks can be read.

### APP-199: the map builder by touch [PHONE]
Skirmish > ✎ Maps (beside the Table list). Do steps 2 to 5 in portrait, then again in landscape.
1. New map > Empty table. Expect: the table, with the pieces under it (portrait) or beside it (landscape).
2. Drag a piece from the list onto the table: up in portrait, sideways in landscape. Expect: the piece shows a little above your finger, green where it fits and red where it does not, with its mirrored twin on the other half. A drag along the list only scrolls it.
3. Drag the placed piece somewhere else, then onto another piece. Expect: it follows your finger; where it does not fit it goes back and a line says why.
4. Tap Turn, then ↶ and ↷. Expect: the piece turns, turns back and turns again.
5. Pinch and drag with two fingers, starting on the selected piece. Expect: the table zooms and moves; no piece moves.
6. Tap 3D. Expect: the same table in 3D, that you can turn; ← goes back to the editor.
7. Leave with ← and open the map again. Expect: everything is where you left it.
8. Lay sandbags in a line and round a corner from strips and corner pieces. Expect: they look like one line.

### APP-200: play on your maps, and share them [PHONE]
1. Skirmish > ✎ Maps > New map > copy of a built-in table, then ← twice. Expect: Skirmish has that map picked, under Your maps in the Table list.
2. Play it from Skirmish, save it in the pause screen, end it, and load it from the main menu. Expect: the same map.
3. On Your maps, ⋮ > Share, then ⋮ > Copy as text. Expect: the share sheet, then a note that it was copied.
4. Delete the map, tap Import, paste, Import. Expect: the map is back; importing the same text again says it is already there.

### Touch: moving models
From: MOVE-14, MOVE-1, MOVE-2, APP-1, APP-46 step 1. Do it in 2D, then in 3D.
1. Drag the active model slowly, also along a wall. Expect: a see-through copy follows in quarter-inch steps and stops flush; a plain gold circle shows what is left; when you lift, the circle turns into the true shape. **Note how long that takes** (at once, or a wait you can feel) on a full table with a fast model.
2. Tap inside the gold shape, twice. Expect: a second and a third copy, each with its own smaller shape, and each leg's length on the line.
3. Drag the first copy away from where it was. Expect: it moves from where you took it (no jump to the finger); on release any later copy now out of reach is red and ✔ is off; drag or remove it and ✔ is on again.
4. Tap the last copy, then the model. Expect: the copy goes, then the whole path. Lay a path and switch 2D / 3D: it is still there.
5. Tap the active model with no path: a dashed gold ring. Tap outside the range. Expect: a copy at the nearest reachable point. While holding, pinch: the map zooms; a drag from anywhere carries it.
6. In 3D, tap the middle of the right edge, then of the left edge, away from any model; then twist two fingers. Expect: the table turns 22.5° that way and back; the twist only pans and zooms. (APP-97)
7. When two small models stand side by side in one square (play until it happens, for example a move ending right beside a friend), tap each one, then long-press each. Expect: each tap previews, and each long press opens, the model under your finger. (SIM-27)

### APP-206: the phone's heat [PHONE]
From: APP-206 (PR 212).
1. Options > Show timings on. In 3D, touch nothing for 10 seconds on your turn. Expect: the counter at the top left falls to about 5 fps.
2. Pinch to zoom, then open the Eye view with a model beside sandbags and close it. Expect: the picture follows at once; nothing old stays on the screen.
3. Play 15 minutes in 3D, not charging. Expect: warm at most. Note the battery percentage before and after, and the "heat n of 6" beside the counter.
4. If it is still hot, turn on Options > Display > Battery saver, play 10 more minutes and say whether it helps.
5. Say if a black or coloured strip ever covers the top or the side of the 3D view (APP-218, fixed: none expected).

### APP-266: zooming on the web page
[PHONE], PR 399. On both phones, a Quick match on the web page, deployed with Auto. Pinch in and out in 3D, then in 2D. **Expect:** only the table zooms, the buttons stay where they are, and each base stays under its figure. In landscape no button is under the notch.

### Frame rate
From: APP-30 A3/A5, APP-50, APP-5. Watch the fps counter (top left in 3D, with Options > Show timings on; it counts frames really drawn, so about 5 at rest is right, APP-206).
1. Watch an AI turn with several shots in 3D. Expect: smooth; note the fps. A model taken Out fades away after its result shows.
2. Options > "See-through terrain" Off, then On, during an AI turn. Expect: note both fps numbers; say if On drops it badly, or if the dotted see-through shimmers while the camera moves.
3. Arm an area attack and pan and zoom with the area showing, in 2D. Expect: no stutter.
4. Dash as far as you can in 3D, zoomed in, with "See-through terrain" on (APP-194). Expect: the table glides past smoothly under the unit, which stays in the middle without shaking; note the fps.

### BUILD-9: APKs reach Google Drive (PC, once)
From: the BUILD-9 commit. Mostly a PC check; do it once.
1. On the PC run `tools/get-apk.ps1`. Expect: it prints `APK:`, `Info:`, `History:` and up to 5 history file names, and no "Drive for desktop is not running" warning.
2. Open the Drive folder for `apk`. Expect: within a few minutes it holds `trench-crusade-sim-debug.apk`, its `.txt` naming the same commit, and the history files.
3. On the phone, download the APK from Drive and install it. Expect: it installs over the CI build and opens.

### SCENARIOS-33 [PHONE]: the six real places in their own look
From: PR 338. On both phones.
1. Town Square in 3D: Options > Show timings > Time the 3D table. Expect: 45 frames a second or more.
2. Crossroads, Villa, Town Square, Factory, Train Station and Canal Docks, in 2D and in 3D. Say: can you tell what each is without its name, and which ground is Difficult?

### SCENARIOS-34 [PHONE]: the other tables in places of their own
From: PR 353. On both phones.
1. The Armoured Train (Derailed Train) in 3D: Options > Show timings > Time the 3D table. Expect: 45 frames a second or more.
2. Make three random tables in the map builder. Say: do they look like different places?
