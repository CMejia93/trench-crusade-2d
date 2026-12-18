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
- Sultanate (APP-63 P2): `python3 sultanate96.py` bakes the looks of `LOOKS` into `out96/` and writes `sultanate-peek.png`; copy them into `app/src/main/assets/sprites/sultanate/`. Part 1 has the Iron Wall models (Silahdar, Janissary Officer, Sipahi Automaton, Sultanate Sapper); the Sipahi sheet carries all three loadouts.
- Copy the new `<id>.png` and `<id>.json` into `app/src/main/assets/sprites/court/`, then run `gradlew :engine:test --tests '*SpriteAtlasTest'`:
  it checks every row, frame, event and weapon of every sheet.

The atlas format and which row the 3D table plays for each action are described in `engine/.../play/SpriteRows.kt`.
The death row's `gone` event is set to the row's last frame by `bake.build` (APP-41), and every event is checked against the row's frame count.
