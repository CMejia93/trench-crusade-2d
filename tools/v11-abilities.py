#!/usr/bin/env python3
"""
Brings the per-model abilities (model-info.json) and the ability texts (rule-info.json) up to rules v1.1.

Both files were first extracted from the 1.0.2 Warbands book (modelinfo-extract.py / ruleinfo-extract.py). The v1.1
community changelog then replaced, renamed or removed many abilities, so this script (safe to run again):

  1. cleans extraction debris (page-margin keyword lists, navigation words),
  2. drops the 1.0.2 entries v1.1 removed or reworked from a model's printed profile,
  3. adds the v1.1 entries, in plain paraphrase of the changelog / the book, and
  4. writes the texts of rules that had none (Relentless, Totemic, Aura of Sin, Glory Lost, ...).

usage: v11-abilities.py <data dir>      (engine/src/main/resources/data/v1.1)
"""
import json, re, sys

DATA = sys.argv[1] if len(sys.argv) > 1 else "engine/src/main/resources/data/v1.1"

def load(name): return json.load(open(f"{DATA}/{name}", encoding="utf-8"))
def save(name, obj): json.dump(obj, open(f"{DATA}/{name}", "w", encoding="utf-8"), ensure_ascii=False, indent=1)

def norm(s): return re.sub(r"[^a-z0-9]+", " ", s.split("(")[0].lower().replace("’", "'")).strip()

# ----------------------------------------------------------------------------------------------------------------
# rule texts (rule-info.json): id -> text.  Paraphrased from the v1.1 changelog / 1.0.2 book.
# ----------------------------------------------------------------------------------------------------------------
RULES = {
 # --- The Court: Desecrated Saint
 "relentless": "A Desecrated Saint does not halve its Movement Characteristic when it stands up from Down.",
 "totemic": "Whenever a friendly DEMONIC model Activates within 1\" of a Desecrated Saint, it gains 1 SIN MARKER. (The Saint's own Sin does not matter any more: v1.1 replaced the seven Sin auras with Aura of Sin.)",
 "aura-of-sin": "Enemy models within 6\" of a Desecrated Saint do not count as friendly models for their own side's abilities. This one aura replaces the separate Wrath, Envy, Lust, Pride, Sloth, Gluttony and Greed auras of 1.0.2.",
 "annihilator": "A Desecrated Saint can take 1 Fight ACTION per Activation with each Melee Weapon it is equipped with.",
 # --- The Court: other models
 "glory-lost": "Add +1 DICE to the Success Rolls for Melee Attacks made by a Yoke Fiend while there are 3 or more SIN MARKERS in total across all friendly Yoke Fiends on the battlefield. (Replaces the Hateful and Torturer abilities of 1.0.2.)",
 "goaded-forth": "Add +1 DICE to the Success Roll for a Dash made by a Wretched of the Court if a friendly Yoke Fiend is within 8\" of it and in its Line of Sight.",
 "beacon-of-corruption": "The Praetor gains 1 SIN MARKER every time it Activates.",
 "infernal-challenge": "Hell Knight only. Add +1 INJURY DICE to Injury Rolls for attacks the Hell Knight makes against a model with the TOUGH Keyword.",
 "raining-blood": "Spell, Cost 1-3 SIN MARKERS. ELITE only. Pick as many enemy models within 18\" as the number of Sin Markers spent to cast it, and place 1 BLOOD MARKER next to each of them.",
 "burning-inferno": "Spell, Cost 1-3 SIN MARKERS. Sorcerers only. Take a Cast Spell ACTION: the Sorcerer makes a 36\" Ranged Attack that has FIRE and SCATTER and whose strength depends on the Sin Markers spent. 1 marker: BLAST 1\". 2 markers: BLAST 2\" and ARMOUR PIERCING. 3 markers: BLAST 3\" and ARMOUR PIERCING, and a model that is directly hit (the attack hits it, or scatters onto its base) is injured as if the attack had IGNORE ARMOUR.",
 "blessing-serpent-moon": "Spell, Cost 2/4/6 SIN MARKERS. Sorcerers only (a general Goetic Power in v1.1). Cast it before an Injury Roll is made for the spellcaster: the roll gets a -1 INJURY MODIFIER for every 2 Sin Markers spent.",
 "black-heart": "Spell, Cost 1 SIN MARKER. ELITE only, up to 2 per warband (a general Goetic Power in v1.1, no longer tied to Greed). Cast it before the spellcaster takes a Success Roll or Risky Success Roll: add +1 DICE to that roll.",
 "blood-magic": "Spell. Cast it before the Injury Rolls for an attack made by the spellcaster: add +1 INJURY DICE to every Injury Roll of that attack (for BLAST, to the roll of each model caught in the blast).",
 "slavemaster": "Spell, Cost 1 SIN MARKER. ELITE only. Take a Cast Spell ACTION to give one Command to a Yoke Fiend within 18\"; the Fiend can still Activate normally that Turn. Fight: it takes a Fight ACTION. Move: it takes a Move (no Charge or Retreat). Shoot: it takes a Shoot ACTION. Sacrifice: it is taken Out of Action, but is no longer crossed off the roster automatically.",
 "left-hand-path": "Spell, Cost 2 SIN MARKERS. Hunter of the Left-Hand Path only. Cast it during a Move or Dash ACTION (v1.1: no longer Charge or Retreat) to take the Hunter off the table and redeploy it up to 24\" away, more than 1\" from enemy models. It no longer has to be within 1\" of a terrain piece to do so, but the redeployment is limited to 24\". It can be cast again in the same ACTION if you pay again.",
 "oracle-beast-cloak": "Spell, Cost 3 SIN MARKERS. Hunter of the Left-Hand Path only. Once per Turn, after an Injury Roll is made for the Hunter, the result becomes No Effect (other models hit by the same attack are rolled for normally).",
 "shadow-walker": "Spell, Cost 1 SIN MARKER. Hunter of the Left-Hand Path only. Cast it before the Hunter takes a Retreat ACTION: enemy models cannot make a Melee Attack against it as it retreats.",
 "exquisite-pain": "Spell, Cost 1-2 SIN MARKERS. Lust. Take a Cast Spell ACTION and pick a model in the spellcaster's Line of Sight (friend or foe): place BLOOD MARKERS next to it equal to the Sin Markers spent.",
 # --- The Court: Goetic Warlock / Sin Eater (Mercenaries that join Court or Heretic Legion warbands)
 "barbed-embrace": "Ability of the Flaying Iron Claws. An enemy model within 1\" of a Goetic Warlock cannot take a Retreat ACTION, and an enemy model that Activates within 1\" of a Goetic Warlock gets 1 BLOOD MARKER placed next to it.",
 "disturbing-presence": "Your opponent cannot remove BLOOD MARKERS from their own models that are within 1\" of a Goetic Warlock.",
 "necrotic-gaze": "Spell, Cost 0 (replaces Goetic Gaze). The Warlock makes a 24\" Ranged Attack against a friendly or enemy model, even while within 1\" of enemies. On a Success or Critical Success the BLOOD MARKERS next to the target are doubled, or the target gets 1 if it has none.",
 "goetic-portal": "Spell, Cost 2. No Success Roll is needed any more. The Warlock can redeploy a model in a position where it would fall. Otherwise it works like the 1.0.2 Goetic Portal ACTION: the Warlock (even Down or in melee) is redeployed within 6\" of where it stood and can take an enemy on a 32mm base or smaller with it.",
 "devour-the-guilty": "Sin Eater ACTION. Pick a friend or foe within 1\" on a base of 40mm or less: against an enemy take a Risky Success Roll, against a friend a Success Roll with +1 DICE. On a Success the model is devoured: it is set aside with its markers, can do nothing but Fight the Sin Eater (-3 DICE, none of its abilities), counts as Down for Morale Checks and for Initiative, and gets 1 BLOOD MARKER each time the Sin Eater Activates. At 6 it is Out of Action. Its BLOOD and SIN MARKERS can fuel spells. While it holds a devoured model the Sin Eater has REGENERATE 1. If the Sin Eater is taken Out of Action (even if TOUGH turns that into Down) the model is freed Down within 1\", or taken Out of Action if there is no room.",
 "purge": "Sin Eater ACTION, only while it holds a devoured model. v1.1: it succeeds automatically. The devoured model is deployed Down within 1\" of the Sin Eater and can Activate normally from then on.",
 "hunger-for-sin": "In a Court of the Seven-Headed Serpent warband, place 2 SIN MARKERS next to the Sin Eater at the start of each of its Activations in which it holds a devoured model.",
 # --- Sultanate
 "mehteran": "Add +1 DICE to the Risky Success Roll for a Dash ACTION made by this model while it is within 4\" of a Musical Instrument. (Replaces Counter-Charge of 1.0.2.)",
 "janissary-veteran": "Optional upgrade (+5 ducats) for a Yüzbaşı: it gains the Mehterân ability (+1 DICE to Dash Risky Success Rolls within 4\" of a Musical Instrument). The Yüzbaşı always has the STRONG Keyword in v1.1.",
 "whirling-dervish": "The hypnotic dance of a Dervish makes it hard to hit: Ranged Attacks that target a Dervish get -1 DICE.",
 "living-battering-ram": "Living Battering Ram ACTION. Immediately after a Charge ACTION, the Brazen Bull makes a Success Roll against every model within 1\" (-1 DICE if the model is on a 40mm base or larger). Each model that is hit this way is taken Down.",
 "mastery-of-elements": "When this model is deployed for the first time in a game, give all of the Alchemist's Ranged and Melee Weapons one of the Keywords FIRE, GAS or SHRAPNEL (the same for all of them). A weapon that already has it does not get it twice, and the Keyword is applied after any AMMUNITION effects.",
 "elemental-change": "Elemental Change ACTION. Risky Success Roll: on a Failure nothing happens and the Activation ends. On a Success the Alchemist swaps the Mastery of the Elements Keyword on all of its weapons for one of the other two.",
 "temporal-assassin": "After the Charge Bonus is determined for an Assassin that has not yet Fought this Activation, it can split itself through time: pick a second enemy target for the Charge. The Assassin charges and Fights the first target, is then redeployed within 1\" of the second one and Fights it too. Both attacks must use the same Melee Weapon, and it cannot Fight again that Activation.",
 "time-slip": "When an attack against an Assassin fails its Success Roll, the Assassin can slip into the future: redeploy it within 6\" of where it was, more than 1\" from enemy models. If the attack was against a retreating Assassin, the retreat ends after the redeployment. Against a SCATTER weapon, scatter first, then slip, then work out who the blast hits.",
 "agile": "Add +1 DICE to the Risky Success Roll when a Lion of Jabir Climbs, Jumps, makes a Diving Charge or takes a Dash ACTION.",
 "slow": "A Scripture Guardian counts as having a Movement Characteristic of 3\" when it takes a Dash ACTION.",
 "pin": "Enemy models that are Down and on a base of 40mm or less cannot stand up while a Lion of Jabir is within 1\" of them (even if the Lion is Down too).",
 "law-of-hell": "If an attack by a Wretched takes an ELITE enemy Out of Action, the Wretched wins its freedom: it is removed from the game, no longer counts for Morale Checks and is crossed off the roster.",
 # --- New Antioch
 "coveted-position": "Spell, Cost 2 SIN MARKERS. Praetors and Sorcerers only. Take a Cast Spell ACTION and pick a model (friend or foe) within 12\" and in sight that is more than 1\" from any other model: the two models swap places, each centred where the other stood. If that is impossible (Impassable terrain or another model in the way) nothing moves. The spellcaster can cast it while within 1\" of an enemy (who cannot attack before the swap) and can end the swap within 1\" of an enemy.",
 "eire-cleric-drop": "Strong in Faith (Éire). An Éire Rangers warband can have 0-2 Trench Clerics. They give up Onward Christian Soldiers! in exchange for Arise and be Healed! and Away Serpents!.",
}
# the name a rule gets in the profile when it differs from rules.json
NAMES = {"eire-cleric-drop": "Strong in Faith"}

# ----------------------------------------------------------------------------------------------------------------
# model-info.json: abilities (by normalized name) to drop from a model's printed 1.0.2 profile, and entries to add.
# The rules above fill in whatever the model carries as a rule, so only abilities that have no rule are added here.
# ----------------------------------------------------------------------------------------------------------------
CHARGE = "Counter-Charge"
DROP = {
 "yuzbasi": ["janissary veteran", "counter charge", "mubarizun"],
 "silahdar": ["janissary veteran", "counter charge", "mubarizun"],
 "janissary": ["counter charge"], "janissary-officer": ["counter charge"], "janissary-faris": ["counter charge"], "dervish": ["counter charge"],
 "jabirean-alchemist": ["mastery of the elements"],
 "sultanate-sapper": ["defuse mine"], "combat-engineer": ["defuse mine"],
 "azeb-kavass-skirmisher": ["light skirmishers"], "azeb-kavass-flamer": ["light skirmishers"],
 "brazen-bull": [],
 "desecrated-saint": ["demonic aura", "aura of wrath", "aura of envy", "aura of lust", "aura of pride", "aura of sloth", "aura of gluttony", "aura of greed"],
 "yoke-fiend": ["hateful", "torturer"], "yoke-fiend-muzzled": ["hateful", "torturer"],
 "pit-locust": ["poison stingers"],
 "goetic-warlock": ["barbed embrace", "iron clawed hands", "goetic gaze action"],
 "sin-eater": ["devour the guilty action"],
 "scripture-guardian": ["vengeful scripture action"], "scripture-guardian-sultanate": ["vengeful scripture action"], "scripture-guardian-antioch": ["vengeful scripture action"],
 "sultanate-assassin": ["temporal assassin"], "master-assassin": ["temporal assassin"],
}
ADD = {
 "yuzbasi": [("Mubarizun", "A Yüzbaşı is expected to duel the mightiest enemy. Add +1 INJURY DICE to its attacks against a model with the TOUGH Keyword."),
             ("Janissary Veteran", "Optional upgrade (+5 ducats): the Yüzbaşı gains the Mehterân ability (+1 DICE to Dash Risky Success Rolls within 4\" of a Musical Instrument). The Yüzbaşı always has the STRONG Keyword in v1.1.")],
 "silahdar": [("Silahdar", "Uses the Yüzbaşı entry, but swaps the Mubarizun ability for the STRONG Keyword, and may take an Alaybozan, an Anqā Guard and Explosive Charges.")],
 "sultanate-sapper": [("Defuse Mine", "When this model moves into contact with a Marker or terrain piece that has the MINED Keyword it can try to defuse it before it detonates: take a Risky Success Roll. On a Success the mine loses MINED. On a Failure the mine does not detonate (v1.1) but the move ends. A model that set the mine defuses it automatically.")],
 "combat-engineer": [("Defuse Mine", "When this model moves into contact with a Marker or terrain piece that has the MINED Keyword it can try to defuse it before it detonates: take a Risky Success Roll. On a Success the mine loses MINED. On a Failure the mine does not detonate (v1.1) but the move ends. A model that set the mine defuses it automatically.")],
 "azeb-kavass-skirmisher": [("Kavass", "Sworn guardian of the House of Wisdom: Melee Characteristic +0 DICE instead of -1, and it loses the Light Skirmishers ability.")],
 "azeb-kavass-flamer": [("Kavass", "Sworn guardian of the House of Wisdom: Melee Characteristic +0 DICE instead of -1, and it loses the Light Skirmishers ability.")],
 "pit-locust": [("Insectile Stingers", "A Pit Locust can make a Melee Attack with the CLEAVE 2 and SHRAPNEL Keywords although it has no Melee Weapon. (Called Poison Stingers in 1.0.2.)")],
 "hunter-left-hand-path": [("Fell Arrows", "Before each Injury Roll for an attack with the Bow of Lethe, choose between +2 INJURY DICE and IGNORE ARMOUR. (Called Special Ammunition in 1.0.2.)")],
 "sultanate-assassin": [],
 "wretched": [], "wretched-arquebus": [],
 "scripture-guardian": [], "scripture-guardian-sultanate": [], "scripture-guardian-antioch": [],
}
VENGEFUL = ("Vengeful Scripture", "A Ranged Weapon of the Scripture Guardian (18\", ASSAULT, IGNORE COVER, INNATE) that replaces the old ACTION. Spoken: it may target an enemy within 1\" without randomizing the target. Unmaking: +1 INJURY MODIFIER for each BLOOD MARKER next to the target (before they are spent). On a Critical Success it also has IGNORE ARMOUR, +1 INJURY DICE and another +1 INJURY MODIFIER per BLOOD MARKER next to the target.")

# page-margin debris at the end of an extracted text
JUNK = re.compile(r"\s*(Keywords\s+[A-Z][A-Z ,\-]*|Warband\s+(New Antioch|Trench Pilgrims|Iron Sultanate).*|Mercenary\s+Special Rules.*)$")
def clean(t):
    t = re.sub(r"^&\s*Sorcerers only\s*", "", t.strip())
    t = JUNK.sub("", t)
    t = t.replace("CounterCharge", "Counter-Charge").replace("OffHand", "Off-Hand")
    return t.strip()

def main():
    ri = load("rule-info.json"); mi = load("model-info.json")
    rules = {x["id"]: x for x in load("rules.json")["items"]}
    # ---- rule-info
    for k, v in ri["items"].items(): v["text"] = clean(v["text"])
    for rid, text in RULES.items():
        name = NAMES.get(rid) or (ri["items"].get(rid) or {}).get("name") or rules.get(rid, {}).get("name") or rid
        ri["items"][rid] = {"name": name, "text": text}
    # the per-Sin auras are only markers of the warband's Sin in 1.1 (the Saint has Aura of Sin instead): no text, not listed
    for rid in [r for r in ri["items"] if r.startswith("aura-") and r != "aura-of-sin"]: del ri["items"][rid]
    # ---- model-info
    for mid, entries in mi["items"].items():
        for e in entries: e["text"] = clean(e["text"])
    for mid, names in DROP.items():
        if mid in mi["items"]:
            mi["items"][mid] = [e for e in mi["items"][mid] if norm(e["name"]) not in names]
    for mid in ("scripture-guardian", "scripture-guardian-sultanate", "scripture-guardian-antioch"):
        ADD[mid] = [VENGEFUL]
    for mid, entries in ADD.items():
        cur = mi["items"].setdefault(mid, [])
        for name, text in entries:
            cur[:] = [e for e in cur if norm(e["name"]) != norm(name)]
            cur.append({"name": name, "text": text})
    # the Holy Warrior uses the Trench Cleric entry, plus the two actions it has as rules
    mi["items"]["holy-warrior"] = [dict(e) for e in mi["items"].get("trench-cleric", [])]
    # Mehterân: Janissaries, Janissary Officers, Faris and Dervishes carry it as a rule (it has none of the ability tags)
    save("rule-info.json", ri); save("model-info.json", mi)
    print("rule texts:", len(ri["items"]), " models:", len(mi["items"]))

main()
