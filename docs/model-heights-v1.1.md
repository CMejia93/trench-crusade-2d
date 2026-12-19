# Model Heights Reference (V1.1)

Recommended miniature heights for every model unit found in the V1.1 manuals under `\rules`.

## Notes for Agents
- **Source of truth:** Official V1.1 manuals under `\rules` specify **base sizes** (in mm), not fixed miniature heights. The only rulebook height modifier is `Tank Palanquin` (`+3"` / ~76 mm to model height for Elevated Position checks).
- **Scale assumption:** Heroic ~32 mm scale (standard Trench Crusade human proportions: feet on top of base to top of head/helmet; base thickness excluded). For `Flying` models, height includes typical hovering/wing silhouette. For quadrupeds, height is shoulder/head height.
- **Columns:**
  - `unit`: Exact unit name from the V1.1 manual (one row per distinct profile/name).
  - `faction`: Faction / compendium grouping.
  - `source_file`: Filename in `\rules`.
  - `base_mm`: Base diameter (or `W x L mm` for oval/rectangular bases) from the V1.1 profile.
  - `height_min_mm` / `height_max_mm`: Plausible sculpt range.
  - `recommended_mm`: Single default height value for deterministic layout, collision, rendering, or LOS calculations.
  - `movement`: Movement type from profile (`Infantry`, `Flying`).
  - `silhouette`: Short classification tag (`humanoid`, `heavy_humanoid`, `giant`, `quadruped`, `flyer`, `construct`, `monster`, `boss`).
  - `notes`: Relevant keywords or posture details.

## Core Unit Heights

| unit | faction | source_file | base_mm | height_min_mm | height_max_mm | recommended_mm | movement | silhouette | notes |
|---|---|---|---:|---:|---:|---:|---|---|---|
| Lieutenant | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE, LEADER, TOUGH |
| Sniper Priest | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 25 | 34 | 38 | 36 | Infantry | humanoid | ELITE; tall hooded silhouette |
| Trench Cleric | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE; robed/armoured |
| Yeoman | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Standard infantry |
| Shock Trooper | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 25 | 33 | 37 | 35 | Infantry | humanoid | Assault infantry |
| Combat Engineer | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 25 | 34 | 38 | 36 | Infantry | humanoid | Heavy pack/gear |
| Mechanized Heavy Infantry | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 40 | 45 | 50 | 48 | Infantry | heavy_humanoid | STRONG; Machine Armour |
| Combat Medic | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Standard infantry |
| Hauptmann | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE, LEADER; officer |
| Sniper Priest | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 25 | 34 | 38 | 36 | Infantry | humanoid | ELITE |
| Feldkaplan | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE, NEGATE FEAR |
| Prussian Yeoman | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Standard infantry |
| Stosstruppen | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 25 | 33 | 37 | 35 | Infantry | humanoid | Assault infantry |
| Combat Engineer | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 25 | 34 | 38 | 36 | Infantry | humanoid | NEGATE MINED |
| Mechanized Heavy Infantry | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 40 | 45 | 50 | 48 | Infantry | heavy_humanoid | STRONG; Machine Armour |
| Combat Medic | Free State of Prussia | Free-State-of-Prussia-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | NEGATE FEAR |
| War Prophet | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 32 | 36 | 42 | 39 | Infantry | humanoid | ELITE, LEADER |
| Communicant | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 40 | 48 | 55 | 52 | Infantry | giant | Hulking mutated elite |
| Castigator | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE |
| Trench Pilgrim | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Tall capirote may reach ~42 mm |
| Martyr Penitent | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Same chassis as Trench Pilgrim |
| Stigmatic Nun | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | REGENERATE 1; agile posture |
| Ecclesiastic Prisoner | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 25 | 30 | 34 | 32 | Infantry | humanoid | UNPROMOTABLE; hunched/bound |
| Anchorite Shrine | Trench Pilgrims | Trench-Pilgrims-Compendium.md | 60 | 75 | 85 | 80 | Infantry | construct | FEAR, STRONG, TOUGH |
| Lazarist Prophet | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 32 | 36 | 42 | 39 | Infantry | humanoid | ELITE, LEADER |
| Lazarist Communicant | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 40 | 48 | 55 | 52 | Infantry | giant | Hulking mutated elite |
| Lazarist Castigator | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE |
| Leper-Pilgrim | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Base Pilgrim profile |
| Martyr Penitent | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Base Pilgrim profile |
| Stigmatic Nun | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | REGENERATE 1 |
| Ecclesiastic Prisoner | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 25 | 30 | 34 | 32 | Infantry | humanoid | Hunched/bound |
| Anchorite Shrine | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 60 | 75 | 85 | 80 | Infantry | construct | FEAR, STRONG, TOUGH |
| Yüzbaşı | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE, LEADER |
| Jabirean Alchemist | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE |
| Sultanate Assassin | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 35 | 40 | 38 | Infantry | humanoid | ELITE; dynamic pose |
| Azeb | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Standard infantry |
| Sultanate Sapper | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 25 | 33 | 37 | 35 | Infantry | humanoid | Heavy kit |
| Lion of Jabir | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 50 | 35 | 42 | 38 | Infantry | quadruped | ARTIFICIAL; shoulder/head height |
| Janissary | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 38 | 42 | 40 | Infantry | heavy_humanoid | Heavy elite infantry |
| Brazen Bull | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 60 | 65 | 75 | 70 | Infantry | construct | Massive broad golem |
| Takwin Homunculus | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Default before Alchemical Formulas |
| Heretic Priest | Heretic Legions | Heretic-Legions-Compendium.md | 32 | 36 | 42 | 39 | Infantry | humanoid | ELITE, LEADER, TOUGH |
| Death Commando | Heretic Legions | Heretic-Legions-Compendium.md | 32 | 35 | 40 | 38 | Infantry | humanoid | ELITE, INFILTRATOR |
| Chorister | Heretic Legions | Heretic-Legions-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE, FEAR |
| Barbed Wire Banshee | Heretic Legions (Trench Ghosts) | Heretic-Legions-Compendium.md | 32 | 38 | 44 | 41 | Infantry | humanoid | Replaces Chorister; undead/floating |
| Heretic Trooper | Heretic Legions | Heretic-Legions-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Standard infantry |
| Heretic Legionnaire | Heretic Legions | Heretic-Legions-Compendium.md | 25 | 33 | 37 | 35 | Infantry | humanoid | Upgraded Trooper |
| Wretched of the Legions | Heretic Legions | Heretic-Legions-Compendium.md | 25 | 28 | 33 | 31 | Infantry | humanoid | UNPROMOTABLE; hunched/gaunt |
| Anointed Heavy Infantry | Heretic Legions | Heretic-Legions-Compendium.md | 32 | 40 | 45 | 42 | Infantry | heavy_humanoid | STRONG; reinforced armour |
| Artillery Witch | Heretic Legions | Heretic-Legions-Compendium.md | 32 | 40 | 48 | 44 | Infantry | flyer | ARTIFICIAL; Levitate |
| War Wolf | Heretic Legions | Heretic-Legions-Compendium.md | 50 | 36 | 45 | 40 | Infantry | quadruped | ARTIFICIAL, FEAR, TOUGH |
| Heretic Captain | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 32 | 36 | 42 | 39 | Infantry | humanoid | ELITE, LEADER, TOUGH |
| Abyssal Commando | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 32 | 35 | 40 | 38 | Infantry | humanoid | ELITE |
| Drowned Chorister | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | ELITE, FEAR |
| Heretic Raider | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Standard infantry |
| Heretic Raider Legionnaire | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 25 | 33 | 37 | 35 | Infantry | humanoid | Upgraded Raider |
| Wretched | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 25 | 28 | 33 | 31 | Infantry | humanoid | Hunched/gaunt |
| Anointed Heretic Raider | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 32 | 40 | 45 | 42 | Infantry | heavy_humanoid | STRONG |
| Sea Hag | Heretic Naval Raiders | Heretic-Naval-Raiders-Compendium.md | 32 | 40 | 48 | 44 | Infantry | flyer | ARTIFICIAL; levitating |
| Praetor | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 50 | 65 | 80 | 72 | Flying | flyer | Winged apex daemon |
| Sorcerer | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 50 | 60 | 75 | 68 | Flying | flyer | Levitating/winged daemon |
| Hell Knight | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 40 | 46 | 52 | 49 | Infantry | heavy_humanoid | Infernal Iron Armour |
| Hunter of the Left-Hand Path | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 32 | 38 | 44 | 41 | Infantry | humanoid | Tall, lean stalker |
| Wretched of the Court | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 25 | 28 | 33 | 31 | Infantry | humanoid | Hunched captive |
| Pit Locust | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 30 x 60 | 45 | 55 | 50 | Flying | flyer | Insectoid daemon hovered on base |
| Yoke Fiend | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 32 | 34 | 40 | 37 | Infantry | humanoid | DEMONIC, FEAR; slightly hunched |
| Desecrated Saint | The Court of the Seven-Headed Serpent | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 60 | 75 | 90 | 82 | Infantry | monster | DEMONIC, FEAR; towering halo |
| Lord of Tumours | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 50 | 55 | 65 | 60 | Infantry | monster | Massive bloated elite |
| Plague Knight | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 32 | 38 | 43 | 40 | Infantry | heavy_humanoid | Heavy corrupted infantry |
| Corpse Guard | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 32 | 36 | 42 | 39 | Infantry | humanoid | Armoured guard |
| Grail Thrall | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 25 | 28 | 33 | 31 | Infantry | humanoid | FEAR, UNPROMOTABLE; slouched |
| Herald of Beelzebub | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 40 | 45 | 55 | 50 | Flying | flyer | Hovering insectoid |
| Grail Hound | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 30 x 60 | 28 | 34 | 31 | Infantry | quadruped | Elongated hound |
| Amalgam | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 60 | 70 | 85 | 78 | Infantry | monster | Hulking fused mass |
| Sister of Saint Cosmas | Mercenaries | Mercenaries-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | Support medic |
| Witchburner | Mercenaries | Mercenaries-Compendium.md | 32 | 38 | 42 | 40 | Infantry | heavy_humanoid | ELITE, FEAR, TOUGH |
| Mendelist Ammo Monk | Mercenaries | Mercenaries-Compendium.md | 25 | 31 | 35 | 33 | Infantry | humanoid | Stocky/robed support |
| Communicant Anti-Tank Hunter | Mercenaries | Mercenaries-Compendium.md | 40 | 48 | 55 | 52 | Infantry | giant | Mutated hunter with heavy rifle |
| Combat Biologist | Mercenaries | Mercenaries-Compendium.md | 32 | 35 | 39 | 37 | Infantry | humanoid | NEGATE FEAR |
| Observer | Mercenaries | Mercenaries-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | Agile elite |
| Scripture Guardian | Mercenaries | Mercenaries-Compendium.md | 40 | 48 | 55 | 52 | Infantry | construct | Tall armoured construct |
| Mamluk Faris | Mercenaries | Mercenaries-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | Heavy armoured warrior |
| Goetic Warlock | Mercenaries | Mercenaries-Compendium.md | 40 | 45 | 52 | 48 | Infantry | construct | ARTIFICIAL, DEMONIC, FEAR |
| Sin Eater | Mercenaries | Mercenaries-Compendium.md | 50 | 55 | 65 | 60 | Infantry | monster | DEMONIC, FEAR, STRONG, TOUGH |
| Trench Companion | Rulebook (Campaign) | Trench-Crusade-Digital-Rulebook_V1.1.md | 25 | 18 | 22 | 20 | Infantry | quadruped | Companion hound/beast |
| The Dragon | Rulebook (Scenario VI) | Trench-Crusade-Digital-Rulebook_V1.1.md | 120–300 | 130 | 200 | 165 | Infantry | boss | FEAR, REGENERATE 1; fits two 60 mm bases |

## Profiles Added After the Reference (RULES-14, 2026-12-19)

Warband-variant profiles in `models.json` that the tables above do not list. Each height copies the closest unit above (named in `notes`); Christian chose these heights by analogy on 2026-12-19.

| unit | faction | source_file | base_mm | height_min_mm | height_max_mm | recommended_mm | movement | silhouette | notes |
|---|---|---|---:|---:|---:|---:|---|---|---|
| Master Assassin | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 35 | 40 | 38 | Infantry | humanoid | as Sultanate Assassin |
| Dervish | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | as a 32 mm humanoid elite (Castigator) |
| Azeb Kavass | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 25 | 32 | 36 | 34 | Infantry | humanoid | as Azeb |
| Faris (Noble Guardian) | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 38 | 42 | 40 | Infantry | heavy_humanoid | as Janissary |
| Silahdar | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 38 | 42 | 40 | Infantry | heavy_humanoid | as Janissary |
| Janissary Officer | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 38 | 42 | 40 | Infantry | heavy_humanoid | as Janissary |
| Sipahi Automaton Cavalry | Iron Sultanate | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 38 | 42 | 40 | Infantry | construct | as Janissary (all three loadouts) |
| Holy Warrior | New Antioch | The-Principality-of-New-Antioch-Compendium.md | 32 | 36 | 40 | 38 | Infantry | humanoid | as Trench Cleric |
| Leper-Knight | Procession of the Sacred Affliction | Procession-of-the-Sacred-Affliction-Compendium.md | 32 | 38 | 43 | 40 | Infantry | heavy_humanoid | as Plague Knight |
| Bereaved | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 25 | 28 | 33 | 31 | Infantry | humanoid | as Grail Thrall |
| Executor | The Cult of the Black Grail | The-Cult-of-the-Black-Grail-Compendium.md | 32 | 38 | 43 | 40 | Infantry | heavy_humanoid | as Plague Knight |

## Size-Changing Upgrades & Equipment Overrides

| upgrade_or_item | applies_to | source_file | new_base_mm | height_min_mm | height_max_mm | recommended_mm | rule_note |
|---|---|---|---:|---:|---:|---:|---|
| Zealot Strength | Trench Pilgrim / Martyr Penitent | Trench-Pilgrims-Compendium.md | 32 | 36 | 40 | 38 | Grants `STRONG`, changes base to 32 mm |
| Machine Armour | Eligible New Antioch / Prussia models | The-Principality-of-New-Antioch-Compendium.md | 40 | 45 | 50 | 48 | Changes base to 40 mm unless already larger |
| Tank Palanquin | Trench Ghosts Heretic Priest | Heretic-Legions-Compendium.md | 50 | 65 | 85 | 75 | `Death From On High`: add 3" (~76 mm) to model height for Elevated Position |
| Craven Vassalage | The Court (Black Klismos of Envy) | The-Court-of-the-Seven-Headed-Serpent-Compendium.md | 50 | 55 | 70 | 62 | Increases base to 50 mm, changes movement to `6"/Flying` |
| Inhuman Strength (Formula) | Takwin Homunculus | The-Sultanate-of-the-Iron-Wall-Compendium.md | 32 | 38 | 42 | 40 | Grants `STRONG`, increases base to 32 mm |
| Massive Size (Formula) | Takwin Homunculus | The-Sultanate-of-the-Iron-Wall-Compendium.md | 50 | 55 | 65 | 60 | Grants `TOUGH`, increases base to 50 mm |
| Gargantuan Size (Formula) | Takwin Homunculus | The-Sultanate-of-the-Iron-Wall-Compendium.md | 60 | 65 | 75 | 70 | Requires Human Hands + Inhuman Strength + Massive Size; increases base to 60 mm |
| Wings (Formula) | Takwin Homunculus | The-Sultanate-of-the-Iron-Wall-Compendium.md | unchanged | +10 | +15 | +12 | Adds `8"/Flying`; add to current height for flight pose |
| Wrath of God | Procession: Lazarist Castigator, Leper-Pilgrim, Martyr Penitent | Procession-of-the-Sacred-Affliction-Compendium.md | 32 | 35 | 38 | 37 | Christian 2026-12-19: ~35-38 mm |
| Leviathal Chorus | Drowned Choir: Drowned Chorister | Heretic-Naval-Raiders-Compendium.md | 40 | 55 | 65 | 60 | Christian 2026-12-19: ~55-65 mm |

## Excluded Non-Unit Items
- `Salvage Golem` (`Trench-Crusade-Digital-Rulebook_V1.1.md`, p.73): Campaign Glory Item stored in Arsenal, no battlefield unit profile or base size.
- Deployable terrain pieces with explicit bases (`Golden Calf Altar` 25 mm, `Field Shrine` 40 mm, `Anqā Guard` 40 mm, `Altar of Torment` 60 mm, `Grand Cannon Gun Battery`) are terrain markers (`>= 1/2"` high), not model units.
