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
- For a B test: "APP-39 passed", "APP-54 failed at step 4: ...", or the numbers it asks for. A passed B test is removed from this file, and in the same commit every "🔒 waits for phone check <ID>" mark in `03-backlog.md` is removed, so the work it held starts (whichever thread you tell does both). A failed one stays, with its marks, until the fix is in and it passes.

**For agents (rule since 2026-12-14).** Agents never run these. When your work changes something a player sees:
- If it is part of the core flow (lobby, deployment, moving, attacking, the dice, the AI turn, the Builder basics), add or adjust **one line** in the smoke check, in the place it belongs. Keep A at about 25 steps: replace a line rather than add one where you can.
- Add a **B test** only for touch gestures, frame rate, layout on a small or portrait screen, or numbers your plan needs from the phone: ID, `[PHONE]`, the commit, numbered steps with **Expect**.
- Make a 03 item wait on a B test (**Gate**, written "🔒 waits for phone check X") only when the plan needs information that only the phone can give, or the next step removes a fallback (such as deleting the Classic layout). A code thread tags such a wait `(code, date)` for the planner to review (01, "⛓ Locks and 🔒 waits").
- Otherwise no phone test: unit tests cover the logic. Never put phone checks in 03 or 06.

---

## A. Smoke check (every new APK, about 10 minutes)

Landscape unless a step says otherwise. Tactical HUD on (the default).

1. **Install.** The APK installs over the old one as an update. Options > About shows "Version 0.2.N (N)", N higher than last time. The icon and title read "Trench Crusade 2D Alpha".
2. **Quick match.** Main menu > Quick match tile: a briefing is already rolled (scenario, table, both warbands, your edge; tap a warband line for its lineup); tap Glorious Deeds under the scenario name: a table of deeds, how to do each, and VP; a format change rolls again; ↻ Reroll changes it, and with Keep my warband on it keeps yours; ✎ Customise opens Skirmish with that roll. ▶ Start: start it with the phone in portrait (Options: landscape and full screen on); the match opens in landscape and does not close (APP-149).
3. **Deploy.** The models to place sit in a row along the bottom, each with ⓘ (opens its panel); hold a token and drag it onto the table: over the green zone a ghost base follows the finger, elsewhere a note says why, and the model lands where you lift, with a ✔ over it (APP-96). Tapping a token, then a green cell, still places it. ⚡ Deploy rest places the others (also as the very first tap of a match, with the 3D table on: every model is placed and the game goes on). Undo takes back the last placement.
4. **Pick and activate.** A model that can still activate has its base filled in its side's colour (yours or the enemy's; pick yours in Options > Camera and view > Your colour: rings, bases and badges follow at once, the enemy is orange, or blue if you pick orange); one that has activated, or cannot, shows only the thin ring. In landscape the bottom right shows a scoreboard, one row per side in its colour (badge, models left, VP, a mark on the side that is acting) and the bottom left shows "Turn 1 / 5"; in portrait the force counter (both badges and how many models each has left, "5 vs 4") is at the top centre, between the Menu row and the camera buttons. Tap a model: it previews and the action bar shows ⓘ and ▶ Activate; tap ▶ (or the model again): it activates. A tap on an enemy opens its sheet. The action bar, centred on the screen with buttons all the same size, shows ⓘ, ⚡ Dash, Charge or ↩ Retreat, ✦ Act, Attack and ✔ End; there is no Move button: the move cells show at once and ⚡ switches to the Dash cells and back. The bar hides while anything plays (a move, a shot, dice) and slides back in after. With an enemy in range, Charge and Shoot are there before you move (SIM-36). Panels slide in and out.
5. **Move.** The active model's Move range shows as one smooth shape (no cells), with a hole round each enemy. Drag the model: a see-through copy of it, a line and a ruler "x of y" follow, it stops flush with walls and never within 1" of an enemy. Tap inside the gold ring round the copy: a second one, with its own smaller ring. ✔: the model walks exactly along the line (in 3D too, never through a wall). A model can be moved onto a crate stack and a wreck top, and its figure stands on it in 3D (MOVE-7). Dragged up a wall of 2" or more, the ruler reads at least the wall's height, wherever on the top the base is put (MOVE-11).
6. **Dash.** ⚡: the range gets a dashed border. Tap a point in it (the ruler names the Risky chance), then ✔: the Dash dice roll for under a second on the roll strip, with "Tap to show the result" under them, the token moves when they land, and the next choices appear while it walks; a tap on the dice starts it at once. When a rule shortens or binds the Dash, the map names it (a Trench Ghost: "Dash counts as Movement 3"").
7. **Shoot.** Tap Attacks: the enemies you can shoot or fight are marked on the board and "Tap a target" shows at the top centre (no list opens; APP-137). Tap one: the target card at the bottom shows chips when it can be hit several ways, and 🛡 if in cover and the hit / down / out chances. In landscape the odds bar at the top is one wide row (weapon on the left, chances on the right; two lines on a small phone), clear of the Menu row and the camera buttons; in portrait it is two short lines. Fire. The roll strip (a fifth larger, APP-94) shows at the top centre; its frame and dice are in the shooter's colour until they land (the injury dice red); it rolls the hit dice, holds the result for a little over half a second, then shows and rolls the injury dice and holds that (APP-93); tap the strip while they roll: the hit and injury dice land at once and the result shows (APP-130). Only then does the attack play: the projectile flies and lands, in 2D and 3D (a miss flies past; a scattered BLAST goes off where it came down), and the target falls. A tap lands the rolling dice, the next one skips the pause. After that, tap the strip: the full roll card opens. The odds bar at the top centre is two short lines (weapon, then the chances) and never runs under the ☰ row or the camera buttons; "In cover from x of y" is centred on the screen (APP-133). With an AUTOMATIC weapon and two enemies close together, the second shot asks for its target: both are marked, and a tap on the map or the list fires at that one (SIM-41). Camera (APP-141): tap a target: in 3D the view turns, if that helps, so the shooter and the target sit side by side, and closes in until both nearly fill the space between the odds bar and the target card; in 2D it closes in without turning. It also closes in on the two while the dice roll.
8. **Fight or Charge.** Tap Charge: only the enemies you can charge are marked; tap one and Charge from its card, then Fight: the swing plays, the dice land in step with it, and a Down or Out result shows on the model.
8b. **Spells and Black Heart** (if your warband has them). Tap Act: the spells open in a sheet at the bottom; pick one and a target (or tap the target on the map), then the cost; ▾ folds the sheet and cancels the cast. After casting a spell at terrain or a place (Undo Creation, Left-Hand Path) the sheet closes and the game goes on (APP-152). A Heretic with Black Heart shows ♥ on the bar; tap it (lit), then Dash: Black Heart is cast on the Dash roll. A model with Blessing Markers shows ✦ +0; each tap adds one, then back to +0 (APP-139).
9. **A prompt mid-roll.** When the AI attacks with Blood Markers to spend, or an Injury or evade choice comes up, the prompt sheet at the bottom opens with the choice and its chances; picking one carries on.
10. **Status effects.** A model with Blood Markers shows the 🩸 icon with its count over it in 2D and 3D; a "+1 🩸" rises once when it gains one.
11. **Model sheet.** Long-press any model (yours or the enemy's, 2D or 3D): a sheet with stats, state, kit and effects opens, with no title row; its ✕ is in the stats panel and closes it. Under Actions each action is followed by the dice it rolled; tap them for the roll's details.
12. **Dice history.** Tap the 🎲 turn chip at the top left: every roll, newest first, with Mine / Opponent / All filters.
13. **Undo and Menu.** Make a move, tap ↶ at the top left (beside ☰): the model goes back and can act again. Tap ☰ during the AI's turn: a dark see-through pause screen covers the match and the AI stops; Resume and it carries on. Log shows the log with a back arrow, Rules the quickstart guide, Options opens over it, Restart and End match ask first.
14. **End an Activation.** ✔ End: the note "You end X's Activation." shows at the bottom centre with an icon for the reason (⌛, ✔, ⚡✕, ⬇, ☠), with no timer bar, and stays until the AI's first action or a tap.
15. **The AI turn.** The AI moves, shoots and fights; its caption at the bottom names what it does, with an icon (🎯 shoot, ⚔ fight, ✨ spell, ✚ heal, ▲ buff, ▼ debuff, ➜ move); your own actions get no caption; tapping the caption opens the acting model's sheet. In 3D, a wall between the camera and the action turns see-through.
16. **Camera.** Three larger buttons in one row at the top right (under the ☰ row in portrait): ⟲ goes back to the starting view, ⤢ shows the whole field, 2D/3D switches the view. Zoom and pan with the fingers; in 3D a tap on the middle of the left or right edge (not on a model) turns the table a little that way; two fingers never turn it (APP-97). A tap on a model puts it in the middle, the zoom unchanged, unless you are picking it as a target (APP-101).
17. **Eye view.** With a point weapon (Grenade Launcher, Bombard, Rend the World), "◎ ... at a point", tap 👁: the view is from the model's eyes; tap the ground to aim; ✔ fires and the camera follows the shell; ⤢ goes back.
18. **End of game.** Play on or concede: Game Over shows the result and offers Play again.
19. **Builder.** Main menu > Warband builder: warbands are grouped by faction, each with its format; tap one to open it, tick an item in a model's kit (it feels instant, its price updates); ⋮ shows Edit, Duplicate, Share, Export, Delete; "Start from a template" opens full screen and lists templates for the chosen size.
20. **Odds Calculator.** Opens; pick attacker, weapon and target: the chances and "How it was worked out" fill in.
21. **Portrait.** Turn the phone to portrait during a game: the map, the action bar, the roll strip and the model sheet (now a bottom sheet) all fit; nothing is hidden behind the notch.

---

## B. Phone-only tests

### APP-39 (L1): measure the lag. **Gate: decides whether APP-39 L3-L5 are needed.**
From: the APP-39 L1 commit.
1. Options > Show timings on. Play a game in 2D and Dash 6" with one of your models. Expect: a line at the bottom left of the map such as "Dash: moves after N ms · animation waits N ms · N snapshots N ms · next choice after N ms (built in N ms)". Send the numbers for a Dash, a Move and a Shoot. A Dash waits about 3 seconds for its dice on purpose (APP-73): count its numbers from the moment the dice land.
2. Repeat in 3D and send those numbers too.

### APP-54: the tactical HUD on the phone (also APP-28 H3-H5). **Gate: APP-28 H7 deletes the Classic layout only after this passes.**
From: APP-28 (a4a2eef, 91de339), APP-48 to APP-53 (86323a0 ... 3ed09d3), APP-80 to APP-91 (a44d98f ... 45e41ea). Landscape first, then portrait.
1. With many models, pick a unit. Expect: the base of each model that can still activate is filled in its side's colour, the others show only the ring; a tap on one of yours shows ⓘ and ▶ Activate in the action bar, centred on the screen, and a tap on ▶ activates it. The scoreboard (bottom right in landscape; "5 vs 4" at the top centre in portrait) and the Turn panel (bottom left in landscape) never touch the camera buttons at the top right. In portrait too, the camera buttons sit in the top right corner, level with ☰, and the ☰ row ends before them.
2. Activate a model and arm an attack so the target card shows. Expect: the action bar is centred on the screen with buttons of one size; in landscape it ends before the scoreboard, or the scoreboard and the Turn panel sit above it when the bar is wide; in portrait the counter is at the top centre. The target card meets neither.
3. Open the Menu (☰, top left). Expect: the pause screen slides in from the left; the camera buttons stay in the top right corner, in portrait too (APP-139 removed the Game panel).
4. In portrait, arm an attack so the odds bars show at the top. Expect: they sit under the Menu row, the camera buttons and the force counter, and do not run under any of them.
5. Shoot when both models are in the upper part of the screen, then in the lower part. Expect: the roll strip stays at the top centre in both, and the camera keeps both models clear of it.
6. Watch the camera follow a shot in 3D and in 2D, once with the shooter and target on a diagonal. Expect: the two models fill most of the screen between the top row and the bottom edge, never under the camera buttons or the roll strip. (APP-141)
7. Long-press a model in landscape and in portrait. Expect: in landscape the sheet slides in from the right, about a third of the screen wide, under the camera buttons and above the action bar and the force counter, never reaching the top or bottom edge; in portrait it is a bottom sheet. The dice history (🎲) covers the right half in landscape and the whole screen in portrait.
8. In 3D, aim a point ACTION and tap 👁. Expect: the camera buttons at the top right shrink to ⤢ alone, and at the upper left, under the Menu row (which stays), a small map shows your model and the way it looks.
9. Options > "Full-screen map (tactical HUD)" off. Expect: the Classic layout still works with its own buttons (this is the fallback H7 removes).
10. Deploy by hand, then get asked a choice in the middle of a roll. Expect: a sheet along the bottom with the choices, not the drawer; ▾ folds it to "Your choice ▴", and the map above it can still be tapped.
11. Do step 10 in portrait, then activate a model and arm an attack. Expect: every button can be reached and read; the action bar wraps onto a second line instead of running off the screen.

**Results on 0.2.494 (CI build of 34f490c), Christian, 2026-12-18** (the planner's changes since then reword several steps; re-run those):
- Step 1: pass. Step 2: pass in landscape; in portrait the counter sits above the action bar but Attack opens a tall target list over the map (APP-137, backlog). Step 3: pass as worded (camera buttons under the Menu row in portrait are to move to the corner, APP-138, backlog; the Game panel goes, APP-140, backlog).
- Step 4: fail. The odds bar is too long and not tall enough and runs under the Menu and turn chips (APP-133, backlog).
- Step 5: fail. The roll strip stayed at the bottom both times (it goes to the top centre, APP-131, backlog). Step 6: fail. The camera zooms out during a shot and does not fill the screen with the shooter and target (APP-141, backlog).
- Step 7: the sheet slides in from the right; width, placement and the dice-history half were not checked (APP-142, done, 08, changed the sheet).
- Step 8: not run. The warband (Court infernal elite) had no point action; Burning Inferno does not offer one (RULES-15, finding). Run it with a Grenade Launcher, Bombard or Spear of Apollyon model.
- Steps 9 to 11: not run.

### APP-38: unit sprites on the 3D table (APP-36 S0-S4). **Gate: APP-36 S5 tuning works from this.**
From: the APP-36 commit.
**Postponed (Christian, 2026-12-18):** run the faction figure lines below only after APP-146 (backlog) has redrawn every figure at 128 px. Each APP-146 part rewrites its faction's line for the new figures. Until then nothing here needs running.
1. Play a Court warband (two Hell Knights, two Yoke Fiends, a Praetor, Wretched) in 3D. Expect: each Court model is a pixel-art figure that stands still on its base and breathes by a pixel (nothing jitters, hops or swings; APP-143), not the hooded placeholder; the two Hell Knights and the two Yoke Fiends look different; other factions keep the placeholder.
2. Move, Dash and Charge. Expect: the figure walks (faster on a Dash), charges with its own row, and faces the way it goes; turn the camera 180° and it faces the other way on screen; turn the camera slowly round a model and it turns round once, without moving off its base (APP-143).
3. Attack in melee and at range. Expect: the attacker plays the swing or shot of its weapon, and the blow lands as the target recoils; a missed target does not move.
4. Knock a model Down and take one Out. Expect: the Down one recoils, then stands still, greyed, with the amber ⬇ badge over it, upright on its base; the Out one burns away.
5. Look at a model behind a wall. Expect: its silhouette shows the same pose.
6. Watch the fps counter with a full Court warband on the table. Expect: within about 10% of a game without Court models. In Logcat (tag TC3D) the "sprite sheet ..." lines give the texture memory: about 5 MB a cut.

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

### APP-56: the Library (APP-55)
1. Main menu > Library > Import folder (or Import PDFs): pick the folder with your rulebook PDFs (or all of them at once). Expect: each lands on its own book with its cover, a message "12 books, 0 extra, 0 unreadable."; other PDFs go under Extra. Import the same folder again: the page you last read stays.
2. Open the Rulebook and scroll fast for a minute. Expect: pages fill in quickly and the app does not close. Pinch to zoom and drag around: the text gets sharper.
3. Tap the page number and jump to 50. Go back, open the book again. Expect: it opens on that page.
4. Long-press a book: Save a copy, Share, Open in another app, then Remove. Expect: each works; Remove leaves your original file.

### BUILD-3c: the update banner
Needs a GitHub Release newer than the installed build: on GitHub, Actions > Release > Run workflow (BUILD-20, `release.yml`; it publishes publicly, run it only for a build you want out). It also runs every night at 05:00 Lima time and publishes when code changed since the last release and its CI passed. Until one exists the banner cannot show.
1. With a release published whose tag is `v0.2.<N>`, N above the installed Version in Options, open the app (online). Expect: the menu shows "Version 0.2.<N> is out" with Download; Download opens the release page in the browser.
2. Install that release over the app, open it. Expect: no banner. Then switch on airplane mode, clear the app data and open: no banner, no error.

### APP-122: the menus fit the phone's screen
From: APP-122 (replaces APP-111, which failed 2026-12-18). Check in landscape first, then turn the phone to portrait. Steps 1 to 3 are the main menu (APP-148); Steps 4 to 7 are Skirmish (APP-123, rewritten for APP-147 after steps 4 and 5 failed on 0.2.534); Steps 8 and 9 are Quick match (APP-124, APP-147).
1. Open the app in landscape. Expect: a slim title strip at the top (Trench Crusade 2D Alpha, Rules v1.1 · version, small figures), then two rows filling the screen with no scrolling and nothing cut off: Skirmish, Rematch and Quick match as three large buttons, then Warband builder ("N saved warbands"), Warband vs warband, Library, Quickstart rules, Odds calculator and Options. With no match played yet, Rematch is greyed and says to play a Skirmish first; a tap opens Skirmish.
2. Play a match from Skirmish, leave it, and come back to the menu. Expect: the Rematch button shows three rows: the format and scenario, You: your warband, AI: their warband. Tapping it starts the same match at once. Delete one of the two warbands in the builder and tap Rematch again: Skirmish opens instead.
3. Turn to portrait. Expect: the compact header on top, then Skirmish, Rematch and Quick match stacked full width, then Warband builder and Warband vs warband, Library and Quickstart rules, Odds calculator and Options in rows of two, filling the screen with no scrolling and nothing cut off.
4. Open Skirmish in landscape (APP-147). Expect: the title Skirmish centred at the top; three columns with no scrolling: on the left You and AI (Faction and Warband drop-downs, each with only its cost in ducats and model count under it) and a Warband builder button at the bottom; in the middle Scenario, Table, the map, and ▶ Start at the bottom (an amber note beside it names what is missing; tapping it opens that drop-down); on the right Format, Deployment, Your edge and AI style.
5. Turn to portrait (APP-147). Expect: the title centred; ▶ Start at the top under it, staying there while the rest scrolls (the note beside it names what is missing, or shows "A vs B"); then one column that scrolls: You and AI, the Warband builder button, Scenario, Table, the map as wide as the screen, Format and AI style, Deployment and Your edge.
6. Open every drop-down, including a Warband list with many templates, in landscape and then in portrait. Expect: each list stays on the screen; a long one scrolls inside itself and opens at the current pick; the last entry can be reached and picked.
7. Open and close the Warband drop-downs of both sides several times, switching faction in between. Expect: they open at once, with no pause.
8. Open Quick match in landscape (APP-124, APP-147). Expect: the title Quick match centred; no scrolling; the Format drop-down on the left with ↻ Reroll and ▶ Start stacked under it, the table large with the match text beside it. Reroll gives a new match each tap.
9. Turn to portrait. Expect: the title centred, Format on top, the table large, the text under it, and Reroll and Start side by side in a bottom bar, with nothing to move or scroll.

**Results on 0.2.534, Christian, 2026-12-18** (the Skirmish, Quick match and main menu layouts were replaced by APP-147 and APP-148, both done, 08; re-run steps 1 to 9):
- Step 1: pass. Step 3: pass. Step 2: pass with changes (Rematch card as three rows: format and scenario, your warband, the AI's warband; done in APP-148).
- Step 4: fail. Everything fits, but an opened drop-down list is cut off at the bottom of the screen; Christian gave a three-column landscape layout (APP-147, backlog). Step 5: fail. Portrait should favour vertical scrolling, ▶ Start at the top, one main column split into sections, and its expanded lists are cut off too (APP-147, backlog).
- Step 6: not run. Step 7: pass, with changes (centred title; Reroll and Start stacked under the Format drop-down in landscape; APP-147, backlog). Step 8: pass.

### APP-13 (phase 6): Eye view and the followed shot on the lowest-end phone
From: APP-13 phases 4-5 (2026-12-13).
1. On the oldest phone you have (about 5 years old, 2 GB), open the Eye view and drag to look around. Expect: it stays smooth (about 60 fps while dragging, never below 45).
2. Fire from the Eye view and watch the followed shot. Expect: smooth; a tap skips it at once. The camera reaches the blast as the hit dice stop (when the shot catches a model), and a scattered shot lands where the log says.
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

### Touch: moving models
From: MOVE-14, MOVE-1, MOVE-2, APP-1, APP-46 step 1. Do it in 2D, then in 3D.
1. Drag the active model slowly, also along a wall. Expect: a see-through copy follows in quarter-inch steps and stops flush; a plain gold circle shows what is left; when you lift, the circle turns into the true shape. **Note how long that takes** (at once, or a wait you can feel) on a full table with a fast model.
2. Tap inside the gold shape, twice. Expect: a second and a third copy, each with its own smaller shape, and each leg's length on the line.
3. Drag the first copy away from where it was. Expect: it moves from where you took it (no jump to the finger); on release any later copy now out of reach is red and ✔ is off; drag or remove it and ✔ is on again.
4. Tap the last copy, then the model. Expect: the copy goes, then the whole path. Lay a path and switch 2D / 3D: it is still there.
5. Tap the active model with no path: a dashed gold ring. Tap outside the range. Expect: a copy at the nearest reachable point. While holding, pinch: the map zooms; a drag from anywhere carries it.
6. In 3D, tap the middle of the right edge, then of the left edge, away from any model; then twist two fingers. Expect: the table turns 22.5° that way and back; the twist only pans and zooms. (APP-97)
7. When two small models stand side by side in one square (play until it happens, for example a move ending right beside a friend), tap each one, then long-press each. Expect: each tap previews, and each long press opens, the model under your finger. (SIM-27)

### Frame rate
From: APP-30 A3/A5, APP-50, APP-5. Watch the fps counter (bottom right in 3D).
1. Watch an AI turn with several shots in 3D. Expect: smooth; note the fps. A model taken Out fades away after its result shows.
2. Options > "See-through terrain" Off, then On, during an AI turn. Expect: note both fps numbers; say if On drops it badly, or if the dotted see-through shimmers while the camera moves.
3. Arm an area attack and pan and zoom with the area showing, in 2D. Expect: no stutter.

### BUILD-9: APKs reach Google Drive (PC, once)
From: the BUILD-9 commit. Mostly a PC check; do it once.
1. On the PC run `tools/get-apk.ps1`. Expect: it prints `APK:`, `Info:`, `History:` and up to 5 history file names, and no "Drive for desktop is not running" warning.
2. Open the Drive folder for `apk`. Expect: within a few minutes it holds `trench-crusade-sim-debug.apk`, its `.txt` naming the same commit, and the history files.
3. On the phone, download the APK from Drive and install it. Expect: it installs over the CI build and opens.
