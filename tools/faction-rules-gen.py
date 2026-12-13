#!/usr/bin/env python3
"""
HISTORICAL, DO NOT RUN (RULES-1, 2026-12-13): faction-rules.json has been edited by hand since; this script no longer reproduces it
and would overwrite those edits.

Writes engine/src/main/resources/data/v1.1/faction-rules.json: the core ("Special") rules of every faction and warband
variant, in paraphrase, from the Warbands book (1.0.2) with the v1.1 changelog applied.

  "sim": false  marks a rule the simulator prices/validates but does not apply (it matches Variant.notSimulated).

usage: faction-rules-gen.py [out.json]
"""
import json, sys

OUT = sys.argv[1] if len(sys.argv) > 1 else "engine/src/main/resources/data/v1.1/faction-rules.json"

def R(name, text, sim=True):
    d = {"name": name, "text": text}
    if not sim: d["sim"] = False
    return d

FACTIONS = {
 "New Antioch": {
  "summary": "700 ducats for a campaign warband. New Antioch warbands are Faithful. These rules apply to every New Antioch warband, variants included.",
  "rules": [
   R("New Antioch Fireteams", "The warband can include up to 2 Fireteams. A Fireteam is any two models of the warband; both get the FIRETEAM Keyword at no cost."),
   R("Concentrated Attack", "Fireteam ability. When a Fireteam member hits a target that the other member already hit earlier in the same joint Activation, you can spend 3 BLOOD MARKERS to turn the Injury Roll of that second attack into a Bloodbath Roll, even if the target is not Down. In v1.1 every attack of the second model gets the cheaper Bloodbath Roll."),
  ],
 },
 "Sultanate": {
  "summary": "700 ducats for a campaign warband. The Sultanate of the Iron Wall are Faithful.",
  "rules": [
   R("Standard warband", "No special rules apply to a standard Iron Sultanate warband. Pick one of the variants (Fida'i of Alamut, House of Wisdom, Defenders of the Iron Wall) for its own rules."),
  ],
 },
 "Court": {
  "summary": "700 ducats for a campaign warband. The Court of the Seven-Headed Serpent are Fallen. These rules apply to every Court warband, variants included.",
  "rules": [
   R("SIN MARKERS", "Court warriors are fuelled by their deeds: SIN MARKERS (tracked with a black D6 next to the model) are spent to cast Goetic Spells and are gained through special rules (Mortal Suffering) or Battlekit (a Chthonic Vessel). No model can have more than 6 SIN MARKERS."),
   R("Seven Deadly Sins", "A Court warband is either the standard warband or one of the seven Sin variants of the October Rules Review: the High Cathedra of Pride, the Golden Seat of Greed, the Flesh Divan of Lust, the Black Klismos of Envy, the Hungering Throne of Gluttony, the Iron Curule of Wrath or the Silk Bed of Sloth. A Sin changes the warband's model limits, gives its models abilities, replaces Mortal Suffering with a special rule of its own, opens its own Goetic Powers and gives it its own armoury. The Sin powers can only be taken by that Sin's warband."),
   R("Goetic Powers", "ELITE models can have Goetic Powers, as many as their Warband Entry allows. Powers are either Goetic Abilities, used like any ability on the model's entry, or Goetic Spells, which have to be cast. In a campaign, learning a new Goetic Power in the Quartermaster Step costs 1 Glory Point per model that gains one."),
   R("Casting Goetic Spells", "v1.1: spells no longer cost BLOOD MARKERS. To cast a spell, remove SIN MARKERS equal to its cost from friendly DEMONIC models anywhere on the battlefield; they need no Line of Sight to the caster, and the cost can be split across several models. No Success Roll is needed to cast. A model cannot cast the same spell twice in one Activation. Where the cost is a range (Cost 1-3) you choose how much to pay before casting. Some spells need a Cast Spell ACTION, which can be taken more than once per Activation as long as it is a different spell each time."),
   R("Mortal Suffering", "When a friendly DEMONIC model would place a BLOOD MARKER next to an enemy model for any reason (attacks, abilities, ...), you can instead place a SIN MARKER next to the friendly model. Every Sin warband replaces this rule with its own."),
   R("Perversion of God's Laws", "When a BLOOD MARKER would be placed next to a friendly DEMONIC model with SIN MARKERS, your opponent can instead choose to remove 1 SIN MARKER from it. (A Yoke Fiend with 3 SIN MARKERS that would take 2 BLOOD MARKERS from SHRAPNEL can lose 1 SIN MARKER and take 1 BLOOD MARKER.)"),
  ],
 },
}

VARIANTS = {
 # ---------------------------------------------------------------- The Court: the seven Deadly Sins (October Rules Review 2026)
 "pride": {
  "title": "The High Cathedra of Pride",
  "summary": "Ranks of ranked demons that cannot give ground. Superior leaders, Troop Flags and blinding light.",
  "rules": [
   R("Recruitment", "A Praetor or a Sorcerer (or both) with the Superior ability; 0-3 Hell Knights; 0-1 Hunter of the Left-Hand Path; Wretched outnumbered by DEMONIC models; 0-3 Pit Locusts; Yoke Fiends; 0-1 Desecrated Saint. The warband must buy one Troop Flag (10 ducats) for an ELITE model or the Saint when recruited, and replace it when lost."),
   R("Superior", "Praetors and Sorcerers: when the model Activates within 18\" of any Wretched model (friend or foe) in its Line of Sight, place 1 SIN MARKER next to it."),
   R("Prideful", "Yoke Fiends without a Restraining Muzzle have NEGATE FEAR and cannot voluntarily make a retreat move.", False),
   R("Oppressive Brilliance", "The Desecrated Saint replaces Aura of Sin: when its Activation ends, place 1 BLOOD MARKER next to every enemy model within 8\". It may also have a Troop Flag, Glorious Light and the Cloak of the Morningstar."),
   R("Non Pavebo", "Replaces Mortal Suffering. Whenever a friendly ELITE model Activates in Open terrain and not touching a terrain piece that would give it COVER (at least 1/2\" high and as wide as its base), place 2 SIN MARKERS next to it."),
   R("Burning Shame", "When a model of the warband makes a retreat move, your opponent places 1 BLESSING MARKER next to any model of their warband."),
   R("Proud Standard", "While a model with a Troop Flag is not Down or Out of Action, the roll needed for a Critical Success on friendly Attacks is lowered by 1.", False),
   R("Goetic Powers", "Light of Samael, Proud Defiance, Too Proud to Fall and Wounded Pride, besides the general powers."),
   R("Armoury (Superior Arms)", "Adds the Lightbringer Rifle, Cloak of the Morningstar, Glorious Light and Petals of Blood Roses; Troop Flag costs 10 ducats; the campaign Glory item is the Laurels of the Supreme."),
  ],
 },
 "greed": {
  "title": "The Golden Seat of Greed",
  "summary": "Warriors weighed by their price: the Weregild Threshold sets who earns the Sin Markers.",
  "rules": [
   R("Recruitment", "A Praetor or a Sorcerer (or both), 0-3 Hell Knights, Wretched outnumbered by DEMONIC models, 0-3 Pit Locusts, Yoke Fiends, 0-1 Desecrated Saint. The Battlekit carried by each Praetor, Sorcerer, Hell Knight and Yoke Fiend must cost at least 50 ducats. 0-2 Goetic Warlocks; the first one costs 100 ducats instead of Glory, becomes ELITE and THE COURT, can have 1 extra Goetic Power, its Battlekit is INNATE and it cannot buy more."),
   R("Avaritian Audit", "Replaces Mortal Suffering. The game has a Weregild Threshold set at the start of each Turn: 100 ducats in Turn 1, 80 in Turn 2, 60 in Turn 3, 40 from Turn 4. When a friendly DEMONIC model, as part of its Activation, would place a BLOOD MARKER next to an enemy worth the Threshold or more (Battlekit and Goetic Powers included), you can place 1 SIN MARKER next to it instead. Models without a ducat cost are neither above nor below."),
   R("Greedy", "Yoke Fiends without a Restraining Muzzle: -1 DICE on their attacks while within 3\" of another friendly model; their Melee Attacks have ARMOUR PIERCING against enemies worth their own Weregild Value or more.", False),
   R("Amass Wealth", "The Desecrated Saint replaces Aura of Sin: enemies within 8\" treat the Weregild Threshold as half, and a friendly model with 3+ markers (BLOOD, BLESSING, INFECTION, SIN) that Activates within 8\" gets 1 BLESSING MARKER."),
   R("Mammonite Trade Network", "In each Quartermaster Step you may sell 1 piece of Battlekit that has a ducat cost for full price.", False),
   R("The Prince of Greed", "The warband may choose the Bank of Mammon as its Patron.", False),
   R("Goetic Powers", "Body of Gold, Fool's Reward and Greedy Hearts, besides the general powers."),
   R("Armoury (Gilded and Opulent)", "Reinforced Armour is not ELITE only; adds the 40-Bore Ring Gun, Herodic Hammer, Queen's Bones and Stolen Sentimentality; the campaign Glory item is Esau's Bargain."),
  ],
 },
 "lust": {
  "title": "The Flesh Divan of Lust",
  "summary": "Pain as pleasure: the Wretched are not outnumbered, SIN MARKERS fuel spells on anyone.",
  "rules": [
   R("Recruitment", "A Praetor or a Sorcerer (or both), 0-3 Hell Knights, 0-1 Hunter, Wretched (they need not be outnumbered by DEMONIC models), 0-3 Pit Locusts, Yoke Fiends, 0-1 Desecrated Saint, Mercenaries."),
   R("Vetiti Voluptas", "Replaces Mortal Suffering. SIN MARKERS on friendly models can fuel Goetic Spells even if the model is not DEMONIC. When an ACTION of a friendly model would place 2 or more BLOOD MARKERS next to another friendly model, place only 1 there and 1 SIN MARKER next to the model taking the ACTION.", False),
   R("Mutual Satisfaction", "Wretched can take Wrack with Pain within 1\" of an Altar of Torment even if not DEMONIC, get +2 DICE on a Torture ACTION with a Torture Instrument, and cannot use BLOOD MARKERS for -DICE on it.", False),
   R("Lustful", "Yoke Fiends without a Restraining Muzzle cannot have Armour or Shields, and enemies get -1 DICE on all Success Rolls if more friendly Yoke Fiends are within 1\" of them than other enemies.", False),
   R("Penetrating Gaze", "The Desecrated Saint replaces Aura of Sin and gets FLYING, Armour 2 and Movement 8\"/Flying. Enemies within 4\" cannot add -INJURY MODIFIERS unless they come from IMPERVIOUS Battlekit or the model is IMPERVIOUS."),
   R("Goetic Powers", "Call of the Flesh, Exquisite Pain (Cost 1-3, up to 3) and Forbidden Pleasures, besides the general powers."),
   R("Armoury (Luxurian Armoury)", "No Flamethrowers; Iron Maiden Flails and Torture Instruments are open to every model; Reinforced Armour limit 1; the Altar of Torment costs 60 ducats (limit 3); adds the Lance of Asmoday, Naamahrite Scourge, Horn of Luxuria and Spoils of Lust; the Glory item is the Astragaloi."),
  ],
 },
 "envy": {
  "title": "The Black Klismos of Envy",
  "summary": "A warband of 2-5 Hell Knights who feed on each other's success.",
  "rules": [
   R("Recruitment", "2-5 Hell Knights; no Praetor or Sorcerer; 0-1 Hunter; Wretched outnumbered by DEMONIC models; 0-3 Pit Locusts; Yoke Fiends; 0-2 Desecrated Saints (their Iron Maiden Flail costs 40 ducats, has FIRE and INNATE, and they can carry a Usurper's Saw-Wire); Mercenaries."),
   R("Petty Noble", "At the start of each Turn, before anyone Activates, place 1 SIN MARKER next to the friendly Hell Knight with the fewest (you choose among ties). With 2 or more Hell Knights the Glorious Deed Petty Noble is added to the scenario's: a 6th SIN MARKER is placed next to a friendly Hell Knight.", False),
   R("Envious Eyes", "When the warband is created add 2 different Battlekit pieces with a ducat cost from the New Antioch, Trench Pilgrims, Iron Sultanate or Heretic Legions armouries. They keep their restrictions and are Hell Knights only; they cannot be sold or reallocated. (The builder offers the New Antioch and Sultanate armouries.)"),
   R("Potestas Negata", "Replaces Mortal Suffering. When a friendly model takes an enemy model Down or Out of Action, place 1 SIN MARKER next to every other friendly DEMONIC model within 6\" of it."),
   R("Envious", "Yoke Fiends without a Restraining Muzzle must end a Dash as close as possible to a visible enemy, and cannot spend BLOOD MARKERS for -DICE on Melee Attacks if another friendly Yoke Fiend is within 1\".", False),
   R("Maw of Comparison", "The Desecrated Saint replaces Aura of Sin: enemies within 6\" cannot charge a model that has another friendly model within 1\" of it, do not count such models as interposing, and draw no free strikes from them. (Only the charge-target restriction is simulated.)"),
   R("Goetic Powers", "Coveted Position (up to 2), Meat Shield and What is Yours is Mine (Cost 1-3), besides the general powers."),
   R("Armoury (Invidian Armoury)", "Adds the Brand of Moloch, Lying Knife, Pyrite Mirror Pavise and Usurper's Saw-Wire; the Iron Maiden Flail is open to Hell Knights and Saints; the Glory item is Craven Vassalage (a Hell Knight takes Beacon of Corruption or Burning Inferno, a 50mm base and Movement 6\"/Flying)."),
  ],
 },
 "gluttony": {
  "title": "The Hungering Throne of Gluttony",
  "summary": "Starving masses and indolent elites; Sin Markers come from knocking models down.",
  "rules": [
   R("Recruitment", "A Praetor or a Sorcerer (or both), 0-3 Hell Knights or Sin Eaters together, 0-1 Hunter, Wretched outnumbered by DEMONIC models, 0-4 Pit Locusts (may take Eater of the Flesh), Yoke Fiends, 0-1 Desecrated Saint with the Seek Exploration Skill. A Sin Eater costs 140 ducats instead of Glory, becomes ELITE and THE COURT, can have 1 Goetic Power, and its Battlekit is INNATE. No model can have CONSUMABLE Battlekit."),
   R("Omnia Devoranda", "Replaces Mortal Suffering. When a friendly DEMONIC model takes any model (friend or foe) Down, place 1 SIN MARKER next to it. The first time each Activation that a friendly DEMONIC model makes a Melee Attack at a Down model, place 1 SIN MARKER next to the attacker."),
   R("Conspicuous Consumption", "At the start of the first Turn, place 2 SIN MARKERS next to the model with the highest total ducat cost.", False),
   R("Overindulgence", "When you would spend BLOOD MARKERS of enemy models, you must spend the maximum possible.", False),
   R("Starving Masses, Indolent Elites", "Models without ELITE add +1 DICE to the Risky Success Roll of a Dash. ELITE models have BLOCK and a Charge Bonus of D3\" instead of D6\" (the smaller bonus is not simulated)."),
   R("Gluttonous", "Yoke Fiends without a Restraining Muzzle cannot Retreat while an enemy within 1\" has BLOOD MARKERS, and get +1 INJURY DICE on Melee Attacks against a Down or smaller target.", False),
   R("Leeching Presence", "The Desecrated Saint replaces Aura of Sin: while it touches a terrain piece up to 8\" by 8\", enemies touching the same piece get -1 DICE on Success Rolls.", False),
   R("Goetic Powers", "Belly of the Beast, Eater of the Flesh (ELITE and Pit Locusts, up to 3) and Uncaring Gluttony, besides the general powers."),
   R("Armoury (Hell's Cutlery)", "No Chthonic Vessel, Incendiary Ammunition or Unholy Trinket; adds the Meaty Cleaver, Jawed Bascinet, Ostentatious Ornamentation and Tawdry Finery; the Glory item is the Lanx Ciborum Exquisitorum."),
  ],
 },
 "wrath": {
  "title": "The Iron Curule of Wrath",
  "summary": "Fire and fury: Pit Locusts with burning stingers and fire that feeds the Sin Markers.",
  "rules": [
   R("Recruitment", "A Praetor or a Sorcerer (or both), 0-3 Hell Knights, 0-1 Hunter, Wretched outnumbered by DEMONIC models, 0-5 Pit Locusts (their Insectile Stingers have FIRE instead of SHRAPNEL and they can learn Hellfire Spit for 10 ducats), Yoke Fiends with NEGATE DIFFICULT TERRAIN, 0-1 Desecrated Saint, Mercenaries."),
   R("Exterminans Omnium", "Replaces Mortal Suffering. When an Injury Roll for an enemy is caused by an attack with FIRE made by a friendly DEMONIC model, place 1 SIN MARKER next to the attacker."),
   R("Wrathful", "Yoke Fiends without a Restraining Muzzle that Activate more than 1\" from an enemy with one in Line of Sight within 12\" must Charge the closest enemy as their first ACTION.", False),
   R("Seething Heat", "The Desecrated Saint replaces Aura of Sin: friendly models within 8\" (the Saint included) add +1 DICE to Melee Attacks and to the Risky Success Roll of a Dash."),
   R("Goetic Powers", "Blind Rage and Charge of Hatred (up to 3 each) and Undo Creation, besides the general powers."),
   R("Armoury (Armoury of Ira)", "No Fiendbound Gatling Gun or Serpent Assault Gun; Heavy Flamethrower limit 3; no Hellblade limit; adds the Ruinous Pernach, Apollyon's Ember, Lesser Mark of Cain and Locust Gait; the Glory item is the Spear of Apollyon."),
  ],
 },
 "sloth": {
  "title": "The Silk Bed of Sloth",
  "summary": "Exactly one Sorcerer; Witch Knights; the warband controls the tempo of the game.",
  "rules": [
   R("Recruitment", "0-1 Praetor and exactly 1 Sorcerer; 0-3 Hell Knights (Witch Knights); 0-1 Hunter for 5 Glory instead of ducats; Wretched outnumbered by DEMONIC models; 0-3 Pit Locusts; Yoke Fiends; 0-1 Desecrated Saint, which may swap a 1-Handed Melee Weapon for a Desidian Matchlock; Mercenaries."),
   R("Witch Knight", "Hell Knights can have 1 additional Goetic Power and a Ranged Characteristic of +1 DICE."),
   R("Taedium Operandi", "Replaces Mortal Suffering. Once per Activation, when a friendly DEMONIC model would make a Success Roll, you can change it into a Risky Success Roll and place 2 SIN MARKERS next to it.", False),
   R("Morphean Mind", "In the Initiative Phase, when you would have the Initiative you may give it to your opponent; if you do, pick one enemy model that cannot be the first one Activated this Turn.", False),
   R("Slothful", "Yoke Fiends without a Restraining Muzzle cannot take more than 2 ACTIONS in an Activation and add +1 DICE to attacks against a target that has Activated this Turn.", False),
   R("Soporific Smog", "The Desecrated Saint replaces Aura of Sin: enemies within 8\" treat Minor Hit results as Down results, even Machine Armour's."),
   R("Goetic Powers", "Charm of Acedia, Daemonium Meridianum, Dispassionate Gaze and Entropy's Arrow (up to 3), besides the general powers."),
   R("Armoury (Acedian Armoury)", "Every HEAVY item is also CUMBERSOME; Ophidian Rifles are open to every model; adds the Desidian Matchlock, Flail/Scourge, Flower of Lytos and Shroud of Balak (Sorcerer only); the Glory item is Iscariot's Rope."),
  ],
 },
 # ---------------------------------------------------------------- New Antioch
 "papal": {
  "title": "Papal States Intervention Force",
  "summary": "A specialist force: 200 fewer ducats and 11 more Glory Points than the game size.",
  "rules": [
   R("Far from Home", "The warband cannot include Trench Moles."),
   R("Lector", "The warband must include 1 Trench Cleric but does not need a Lieutenant. The Trench Cleric has the LEADER Keyword and the Arise and be Healed! ACTION: Risky Success Roll; on a Success it, or a friendly model within 3\", can stand up at no movement cost and remove up to D3 BLOOD and/or INFECTION MARKERS."),
   R("Specialist Force", "Campaign: 500 ducats and 11 Glory to recruit, +4 Glory for each call for Reinforcements, Threshold Value reduced by 200. In a one-off game the warband has 200 fewer ducats and 11 more Glory than the game size (this is how the builder applies it)."),
   R("Supreme Blessing", "One model must carry the Supreme Pontiff's Crucifix. The one taken when the warband is created is free."),
   R("Swiss Guard", "The Lieutenant and up to 4 models can have the NEGATE FEAR Keyword at no cost."),
  ],
 },
 "eire": {
  "title": "Éire Rangers",
  "summary": "Light infantry skirmishers with warrior-priests.",
  "rules": [
   R("Anointed Ammunition", "Models can take Armour-Piercing Bullets for 5 ducats each, up to 2 in the warband."),
   R("Berserker", "The Lieutenant or one of the Fianna can become a Berserker for +15 ducats: no Armour (Shields are fine), NEGATE FEAR, and BLOOD MARKERS are never placed on it.", False),
   R("Carnyx", "One Musical Instrument can have the FEAR Keyword at no cost."),
   R("Fianna", "Shock Troopers can have the INFILTRATOR and SKIRMISHER Keywords for +10 ducats per model."),
   R("Followers of Saint Patrick", "The Patron of an Éire Rangers warband is always a Learned Saint.", False),
   R("Hit & Run Tactics", "Melee Attacks against an Éire Rangers model that is making a Retreat get -1 DICE."),
   R("Light Infantry", "Only 1 Mechanized Heavy Infantry, but up to 4 Combat Engineers (Satchel Charges limit 4). No more than 3 models with a Great Sword/Axe, and none on Mechanized Heavy Infantry. Apart from Great Swords/Axes, only the Mechanized Heavy Infantry can carry Ranged Weapons and HEAVY Melee Weapons (Combat Engineers can have Satchel Charges). Only Mechanized Heavy Infantry can have Reinforced or Machine Armour."),
   R("Loose Formation", "The Lieutenant swaps Hold Your Fire! for the SKIRMISHER Keyword at no change in cost.", False),
   R("Strong in Faith", "The warband can include 0-2 Trench Clerics. They replace Onward Christian Soldiers! with two abilities: Arise and be Healed! ACTION (as the Lector's) and Away Serpents! ACTION (Risky Success Roll, -1 DICE against a 40mm+ base; on a Success an enemy within 12\" is taken Down)."),
  ],
 },
 "alba": {
  "title": "Kingdom of Alba Assault Detachment",
  "summary": "Charging highlanders: cheap blades, short supplies.",
  "rules": [
   R("Bagpipes", "One Musical Instrument can be Bagpipes at no cost: friendly models within 8\" have NEGATE FEAR."),
   R("Brave", "+1 DICE to the Success Rolls of the warband's Morale Checks."),
   R("Celtic Machine Armour", "Models in Machine Armour keep a D6\" Charge Bonus instead of D3\"."),
   R("Claymore Smiths", "Great Swords/Axes cost 7 ducats instead of 12."),
   R("Cold Steel", "The first copy of each Melee Weapon the warband buys costs half (the first Sword/Axe costs 2, later ones 4)."),
   R("Dum-Dum Ammunition", "Models can take Dum-Dum Bullets for 5 ducats each, up to 3 in the warband."),
   R("Highland Strength", "The Lieutenant and the Shock Troopers have the STRONG Keyword at no cost."),
   R("Lightly-armoured", "Only the Lieutenant and Mechanized Heavy Infantry can have Reinforced Armour or Machine Armour."),
   R("Melee-focused", "Mechanized Heavy Infantry have Melee +1 DICE and Ranged +0 DICE."),
   R("Rampant Charge", "Every model has the IGNORE DEFENDED OBSTACLE Keyword.", False),
   R("Strained Supply", "Automatic Shotguns, Grenade Launchers, Machine Guns, Sniper Rifles and Submachine Guns are limited to 1 each."),
  ],
 },
 "prussia": {
  "title": "Stosstruppen of the Free State of Prussia",
  "summary": "Storm troops: up to three Fireteams, light armour, grenade specialists.",
  "rules": [
   R("Athleticism", "The Lieutenant and Shock Troopers can have Rapid Assault for +5 ducats: +1 DICE to the Risky Success Roll of their Dash ACTION."),
   R("Expert Fireteams", "The warband can include up to 3 Fireteams instead of 2."),
   R("Feldkaplane", "Trench Clerics can carry 1 dose of Holy Smoke."),
   R("Forward Positions", "Up to 2 Shock Troopers can have the INFILTRATOR Keyword for +10 ducats each."),
   R("Lightly-armoured", "Only the Lieutenant and the Mechanized Heavy Infantry can have Reinforced or Machine Armour."),
   R("Light Melee", "Shock Troopers lose the Assault Drill ability but still cost 45."),
   R("Masters of the Grenade", "Add 4\" to the Range of every Grenade the warband throws."),
   R("Specialised Equipment", "Submachine Guns are limited to 4 and Automatic Pistols lose the ELITE-only stipulation, but Machine Guns are limited to 1 and nobody can have Grenade Launchers or Martyrdom Pills."),
   R("Tank-Splitter Sword", "Prussian Battlekit (15 ducats, Limit 2): +1 INJURY DICE, CRITICAL, CUMBERSOME. Melt Armour (against an armoured target one Injury die counts as a 6) is priced but not simulated.", False),
   R("Troop Selection", "2-8 Shock Troopers are mandatory. No Trench Moles, at most 1 Sniper Priest and at most 1 Mechanized Heavy Infantry."),
  ],
 },
 "abyssinia": {
  "title": "Expeditionary Forces of Abyssinia",
  "summary": "Healers, holy warriors and flanking yeomen from the Solomonic Dynasty.",
  "rules": [
   R("Abyssinian Healers", "0-2 Combat Medics, and Misericordia are limited to 2 instead of 1."),
   R("Chieftain Panoply", "Mechanized Heavy Infantry cannot have Machine Armour."),
   R("Faith of Ethiopia", "No Sniper Priests."),
   R("Holy Warriors", "0-1 Trench Cleric and 0-2 Holy Warriors (the Trench Cleric entry). A Holy Warrior also has Blessed Psalm ACTION (move 1 BLESSED MARKER from itself to a friendly model, no roll) and Arise and be Healed! ACTION (Risky Success Roll; stands up itself or a friend within 3\" and removes up to D3 BLOOD/INFECTION MARKERS)."),
   R("Short-Range Marksmanship", "+1 DICE to Ranged Attacks made at Short Range by the Lieutenant and any Yeomen, unless the weapon is a Grenade or has HEAVY."),
   R("Vanguard Forces", "No Trench Moles. Instead up to 4 Yeomen can have Flanking for +5 ducats each: deployed anywhere along a battlefield edge at least 8\" from enemies, after the other models but before INFILTRATORS.", False),
   R("Warrior Nobles", "Shock Troopers and ELITE models can have Chewa for +5 ducats: +1 DICE to Melee Attacks per other friendly model within 1\" of the target, up to +2."),
   R("Weapons of Mobile Warfare", "At most 3 HEAVY Ranged Weapons in the warband, not counting Satchel Charges."),
  ],
 },
 # ---------------------------------------------------------------- Iron Sultanate
 "fidai": {
  "title": "Fida'i of Alamut - The Cabal of Assassins",
  "summary": "A cabal of assassins led by a Master Assassin.",
  "rules": [
   R("Alamut Alone", "No Yüzbaşı, Jabirean Alchemist, Janissaries, Lions of Jabir or Brazen Bulls."),
   R("Art of Assassination", "Each Sultanate Assassin and Master Assassin can have one Art (never the same Art twice in the warband). Hallucinogen Disguise (20): an INFILTRATING Assassin must still deploy 8\" from enemies but ignores every other deployment restriction. Mirage of Time (15): attacks against it get -1 DICE. Secret Paths (10): starts off the table, and from Turn 2 enters at any edge more than 8\" from enemies. Thunderbolt of Alamut (20): +2\" Movement and +1 DICE to its Dash Risky Success Roll.", False),
   R("Assassin Acolytes", "Up to 3 Azebs can have the INFILTRATOR Keyword for +10 ducats each."),
   R("Dervishes", "0-4 Dervishes (the Janissary entry): no Reinforced Armour, IGNORE OFF-HAND WEAPON instead of STRONG, and Whirling Dervish: Ranged Attacks against them get -1 DICE."),
   R("Flock of Assassins", "0-2 Sultanate Assassins and 1 Master Assassin."),
   R("Killing Squad", "The warband can include 1 Fireteam of any 2 models, both with the FIRETEAM Keyword at no cost.", False),
   R("Master Assassin", "One Master Assassin is mandatory: the Assassin entry with LEADER and TOUGH at 95 ducats."),
  ],
 },
 "wisdom": {
  "title": "The House of Wisdom",
  "summary": "Alchemists with their Lions and Homunculi.",
  "rules": [
   R("Alchemists", "1-2 Jabirean Alchemists are mandatory, and Alchemist Armour is limited to 2 instead of 1."),
   R("Kavasses", "Up to 3 Azebs can have Melee +0 DICE instead of -1 for +5 ducats each, but lose Light Skirmishers."),
   R("Noble Guardians", "0-2 Fāris (the Janissary entry with the ELITE Keyword at no extra cost)."),
   R("Pride of Jabir", "0-3 Lions of Jabir."),
   R("Private Venture", "No Yüzbaşı, Janissaries or Sultanate Assassins."),
   R("Secrets of the House of Wisdom", "Each Alchemist can have one Secret (never the same Secret twice). Medicine (15): no Medi-kit, but a School of Medicine ACTION that removes 2 BLOOD or 1 INFECTION MARKER, or stands up a friend within 1\". Cartography & Geometry (20): 2 models on 32mm bases or smaller become INFILTRATORS for the game. Secrets of Takwin (20): hits on the Alchemist within 1\" of its Homunculus can be applied to the Homunculus. Chemistry & Alchemy (25): sets up an Elemental Obstacle (2\"x6\", FIRE, GAS or SHRAPNEL dangerous ground) before the first Turn. Philosophy, Poetry and Theology (20): +1 DICE to the warband's Morale Checks while the Alchemist stands, ignores the Shaken Risky Success Roll rule, and the Alchemist has NEGATE FEAR (only NEGATE FEAR is simulated).", False),
   R("Takwin Homunculus", "One Takwin Homunculus per Jabirean Alchemist, each tied to one Alchemist; without its Alchemist it cannot deploy and cannot change kit or take Formulas."),
   R("Weapon Collections", "At creation you can buy 1 item from the New Antioch Armoury and 1 from the Trench Pilgrims Armoury (their stipulations still apply).", False),
  ],
 },
 "ironwall": {
  "title": "Defenders of the Iron Wall",
  "summary": "Sappers, Silahdars and siege guns holding the Wall.",
  "rules": [
   R("Far from the Sublime Gate", "No Lions of Jabir, Yüzbaşı or Assassins, and nobody can have a Cloak of Alamut or Wind Amulet."),
   R("Grand Cannons", "0-2 Grand Cannons at 60 ducats each, either given to a Brazen Bull (one per Bull) or kept as a gun battery in the Armoury.", False),
   R("Janissary Officers", "0-2 Janissaries with the ELITE Keyword at no extra cost."),
   R("Marksmanship of the Iron Wall", "Ranged Attacks with the Elevated Position modifier get +2 DICE instead of +1.", False),
   R("Sappers Corps", "0-4 Sultanate Sappers."),
   R("Siege Jezzail Teams", "+1 DICE to a Siege Jezzail attack if a friendly model is within 1\" of the shooter.", False),
   R("Silahdar", "One Silahdar is mandatory: the Yüzbaşı entry with STRONG instead of Mubarizun, and it may take an Alaybozan, an Anqā Guard and Explosive Charges."),
   R("Sipahi", "Up to 1 Sipahi Automaton Cavalry for 110 ducats, using the Mercenary Mamluk Faris entry (SULTANATE instead of MERCENARY): Reinforced Armour, Combat Helmet, a Jezzail with Alchemical Ammunition and one of three loadouts (Great Sword; Polearm and Trench Shield; Pistol and Sword/Axe), and no other Battlekit. Martial Prowess: the Great Sword is not HEAVY, the Jezzail has ASSAULT and Shield Combo."),
  ],
 },
}

out = {"rulesVersion": "1.1", "factions": {}, "variants": {}}
for f, v in FACTIONS.items(): out["factions"][f] = {"title": f + " (all warbands)", **v}
for k, v in VARIANTS.items(): out["variants"][k] = v
json.dump(out, open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("wrote", OUT, sum(len(x["rules"]) for x in out["factions"].values()), "faction rules,", sum(len(x["rules"]) for x in out["variants"].values()), "variant rules")
