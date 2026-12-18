# Unit sprite generator (APP-36)

Draws the baked 96×96 pixel-art sheets in `app/src/main/assets/sprites/<faction>/` (one PNG and one JSON atlas per sheet). Original
designs; no official art is copied. Needs Python 3 with Pillow (`pip install pillow`).

- Run from this folder. `python3 praetor96.py` for the Praetor; `python3 run96.py <module>` for the others (`w96`, `sorc96`, `hunter96`,
  `locust96`, `warlock96`, `guard96`, `sin96`); `HK=a|b|c python3 run96.py hk96` for the three Hell Knight looks; `YF=1..5 python3 run96.py yf96`
  for the five Yoke Fiend builds; `python3 saint96.py` for the Desecrated Saint.
- The weapons a model may carry come from the game data. Set `TC_DATA` to `engine/src/main/resources/data/v1.1` when this folder is not
  inside the repo.
- New Antioch (APP-37): `python3 antioch96.py` bakes the ten models into `out96/` (`antioch96.py yeoman` for one) and writes `antioch-peek.png`, a contact
  sheet. One soldier painter draws them all; each model is an entry of `LOOKS`. Copy them into `app/src/main/assets/sprites/new-antioch/`.
- Mercenaries hired by New Antioch (APP-63 P1): `python3 mercna96.py` bakes six sheets into `out96/` and writes `mercenaries-peek.png`; copy them into `app/src/main/assets/sprites/mercenaries/`. The Mamluk Faris sheet carries the weapons of its three loadouts; other factions' entries of the same Mercenary map to these sheets in `SpriteRows.SAME_FIGURE`.
- Sultanate (APP-63 P2): `python3 sultanate96.py` bakes the looks of `LOOKS` into `out96/` and writes `sultanate-peek.png`; copy them into `app/src/main/assets/sprites/sultanate/`. Part 1 has the Iron Wall models (Silahdar, Janissary Officer, Sipahi Automaton, Sultanate Sapper); the Sipahi sheet carries all three loadouts. Part 2 adds Janissary, Faris, the four Azeb entries, Jabirean Alchemist, the two Assassins (bow, dagger and khanjar rows: the Fidai items), Dervish and the Takwin Homunculus (a bare `fight:pummelling-blows` row: a look's `extra`); the Yuzbasi draws the Silahdar's sheet.
- Sultanate beasts (APP-63 P2 part 2): `python3 jabir96.py` bakes the Lion of Jabir and the Brazen Bull (the Pit Locust's four-legged rig, constructs of brass) and writes `jabir-peek.png`. They carry no items: a bare `fight` row stands for teeth and claws, Trample and the Titan Zulfiqar, and the Bull's `shoot_heavy` row throws the Flame Cannon's jet (SpriteRows falls back to these rows for every weapon).
- Heretic Legions (APP-63 P3): `python3 heretic96.py` bakes eight looks (Trooper, Wretched, Anointed, Priest, Death Commando, Chorister, Banshee, Artillery Witch) into `out96/` and writes `heretic-peek.png`; `python3 wolf96.py` bakes the War Wolf (the Pit Locust rig again, with a chainsaw jaw; no items: a bare `fight` row stands for the Chainsaw Mouth and Shredding Claws). Copy them into `app/src/main/assets/sprites/heretic-legions/`. The Legions' kit is every `ARMOURY:HL` weapon whose `REQ-HL:` the model meets; the Witch carries only her Infernal Bomb. The Goetic Warlock and Sin Eater keep the Court's sheets.
- Heretic Naval Raiders (APP-63 P4): `python3 naval96.py` bakes seven looks (Raider, Wretched, Anointed Raider, Captain, Abyssal Commando, Drowned Chorister, Sea Hag) on the Legions' painter into `out96/` and writes `naval-peek.png`; copy them into `app/src/main/assets/sprites/naval-raiders/`. New: five heads (sou'wester, captain's cap, diver's helm, drowned, hag) and the Boarding Axe, Hull Drill and Wrecker's Torch. The kit is every `ARMOURY:NAVAL` weapon whose `REQ-NAVAL:` the model meets; the Sea Hag carries only her Infernal Bomb. The Goetic Warlock and Sin Eater keep the Court's sheets.
- Copy the new `<id>.png` and `<id>.json` into `app/src/main/assets/sprites/court/`, then run `gradlew :engine:test --tests '*SpriteAtlasTest'`:
  it checks every row, frame, event and weapon of every sheet.

The atlas format and which row the 3D table plays for each action are described in `engine/.../play/SpriteRows.kt`.
The death row's `gone` event is set to the row's last frame by `bake.build` (APP-41), and every event is checked against the row's frame count.
