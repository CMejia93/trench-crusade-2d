# Unit sprite generator (APP-36)

**APP-146: frames are 128 px.** `bake.py` bakes 128×128 frames by default; `TC_SPRITE_PX=96` bakes a sheet at the old size (pixel for
pixel the same as before, the check that the switch changed nothing else). Every pixel constant is written in 96 px pixels and scaled
by `bake.PX` where it is used; painters draw in model units. File names keep "96" (`out96/`, `run96.py`, `*96.py`). A unit module may
set `SCALE = {"zoom": z}` to draw its figure bigger in its frame, as far as its attack rows
stay inside it; `TC_ZOOM=z` tries one without editing the module. `python3 compare.py <faction>` writes `build/app-146/<faction>-compare.png`
(the committed idle frame beside the new one) and prints each sheet's figurePx and frame fill. No official art is copied or traced.

What 96 px had no room for (rivets, trim, eyes, seams, folds) is drawn over the painters' parts by the detail layer: `detail.py` (rules and
helpers) and one `detail_<faction>.py` a faction, one function a sheet. It runs only at 128 px, as `zoom` does.

The style is flat HD-2D pixel art (Christian, 2026-12-21): `bake.finish_flat` gives each colour three hard tones and an outline in its own
dark tone. Do not shade a figure as a rounded 3D volume.

`redraw_court.py` and `redraw_court2.py` draw the Court figures whole (curved outlines, their own drawing order), designed from the book. A sheet in `bake.BARE` writes `figurePx`, the
height of the body without its crown, candles or weapons, which the app scales by.

Draws the baked pixel-art sheets in `app/src/main/assets/sprites/<faction>/` (one PNG and one JSON atlas per sheet). Original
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
- Trench Pilgrims (APP-63 P5): `python3 pilgrims96.py` bakes eight looks (Pilgrim, War Prophet, Castigator, Communicant, Stigmatic Nun, Ecclesiastic Prisoner, Anchorite Shrine, Sister of Saint Cosmas) on the New Antioch painter into `out96/` and writes `pilgrims-peek.png`; copy them into `app/src/main/assets/sprites/trench-pilgrims/`. New: six heads, the Anchorite's back shrine and eight weapons. The kit is every `ARMOURY:TP` weapon whose `REQ:`/`REQ-TP:` the model meets; the Sister and the Anchorite carry only their own. The Procession's Sister draws the same sheet.
- Procession (APP-63 P6): `python3 procession96.py` bakes five looks (Lazarist Prophet, Communicant, Castigator, Leper-Pilgrim, Leper-Knight) on the Pilgrims' painter into `out96/` and writes `procession-peek.png`; copy them into `app/src/main/assets/sprites/procession/`. New: three heads (mitre, iron capirote, leper's hood) and loudspeaker horns on the back. The kit is every `ARMOURY:PROCESSION` weapon whose `REQ:`/`REQ-TP:` the model meets. The Nun, Prisoner and Anchorite Shrine map to the Pilgrims' sheets.
- Black Grail (APP-63 P7): `python3 grail96.py` bakes eight looks (Lord of Tumours, Plague Knight, Corpse Guard, Executor, Grail Thrall, Bereaved, Herald of Beelzebub, Amalgam) on the Procession's painter into `out96/` and writes `grail-peek.png`; `python3 grailhound96.py` bakes the Grail Hound on the four-legged rig. Copy them into `app/src/main/assets/sprites/black-grail/`. New: five heads, back growths, wings and seven weapons. The kit is every `ARMOURY:GRAIL` weapon whose `REQ-GRAIL:` the model meets; the Lord, Thrall, Bereaved, Herald and Amalgam carry only natural attacks (bare rows).
- Copy the new `<id>.png` and `<id>.json` into `app/src/main/assets/sprites/court/`, then run `gradlew :engine:test --tests '*SpriteAtlasTest'`:
  it checks every row, frame, event and weapon of every sheet.

The atlas format and which row the 3D table plays for each action are described in `engine/.../play/SpriteRows.kt`.
The death row's `gone` event is set to the row's last frame by `bake.build` (APP-41), and every event is checked against the row's frame count.
- Calm idles (APP-143): `bake.build` rebuilds every `idle` row with `bake.calm_idle`: frame 0 held still, detached specks dropped, the rows above the waist (55% down the figure; per-sheet overrides in `bake.WAIST`) lifted one pixel on frames 3-5, at 5 fps. Figures drawn beside their base are moved onto the anchor by `bake.CENTRE_DX` (the body only, never the in-art shadow; needs a re-bake). `python3 calm_idle.py` rewrites the idle rows of the sheets in the assets without a re-bake (`--check` lists the ones not calm, `--help`). `SpriteAtlasTest` checks every idle row is calm and stands on its anchor.
