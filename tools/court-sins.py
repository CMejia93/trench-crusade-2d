#!/usr/bin/env python3
"""
Court of the Seven-Headed Serpent: the seven Deadly Sin warbands of the October Rules Review (2026).

Patches rules.json, weapons.json, rule-info.json and item-info.json (safe to run again):

  1. Goetic Powers: the per-Sin powers are tied to their warband variant (tag VARIANT-ITEM:<id>, not SIN:<X>),
     powers the review changed are corrected, new ones are added, powers that became special rules or Battlekit are retagged.
  2. Battlekit that belongs to one Sin warband (weapons, equipment, Glory items) with the stats the data can express.
     Effects the simulator does not apply carry the UNMODELED tag, so the builder and the validator say so.
  3. Warband special rules and the abilities the variant gives to models (Superior, Prideful, Maw of Comparison, ...).
  4. The seven 1.0.2 per-Sin aura markers (aura-wrath, ...) are removed.

Texts are paraphrased from the review, not copied.

usage: court-sins.py <data dir>      (engine/src/main/resources/data/v1.1)
"""
import json, sys

DATA = sys.argv[1] if len(sys.argv) > 1 else "engine/src/main/resources/data/v1.1"
def load(n): return json.load(open(f"{DATA}/{n}", encoding="utf-8"))
def save(n, o): json.dump(o, open(f"{DATA}/{n}", "w", encoding="utf-8"), ensure_ascii=False, indent=1)

rules = load("rules.json"); weapons = load("weapons.json"); rinfo = load("rule-info.json"); iinfo = load("item-info.json")
R = {x["id"]: x for x in rules["items"]}
W = {x["id"]: x for x in weapons["items"]}
TXT = rinfo["items"]
ITEM = iinfo["items"]

SINS = ["pride", "greed", "lust", "envy", "gluttony", "wrath", "sloth"]

def rule(id, name, cost=0, tags=(), effects=(), glory=0):
    d = {"id": id, "name": name, "cost": cost, "tags": list(tags)}
    if effects: d["effects"] = list(effects)
    if glory: d["glory"] = glory
    R[id] = d
def weapon(id, name, kind, cost, tags, effects=(), hands=2, range=None, limit=None, glory=0):
    d = {"id": id, "name": name, "kind": kind, "cost": cost, "tags": list(tags), "hands": hands}
    if range: d["range"] = range
    if limit: d["limit"] = limit
    if effects: d["effects"] = list(effects)
    if glory: d["glory"] = glory
    W[id] = d
def text(id, name, t): TXT[id] = {"name": name, "text": t}
def item(id, rules_, keywords=()):
    ITEM[id] = {"keywords": list(keywords), "lore": "", "rules": [{"name": n, "text": t} for n, t in rules_]}
def eff(stat, amount=1, scope="ATTACKING", when=()):
    e = {"stat": stat, "amount": amount, "scope": scope}
    if when: e["when"] = list(when)
    return e

# ---------------------------------------------------------------------------------------------------------------
# 0. clean up: 1.0.2 per-Sin aura markers go; the Sin tag becomes a warband variant
# ---------------------------------------------------------------------------------------------------------------
for s in SINS + ["WRATH", "ENVY", "LUST", "PRIDE", "SLOTH", "GLUTTONY", "GREED"]:
    R.pop(f"aura-{s.lower()}", None)
for r in R.values():
    tags = r.get("tags", [])
    for t in list(tags):
        if t.startswith("SIN:"):
            tags.remove(t)
            tags.append("VARIANT-ITEM:" + t.removeprefix("SIN:").lower())

def retag(id, add=(), drop=(), cost=None, name=None):
    r = R[id]
    kept = [t for t in r["tags"] if not any(t == d or t.startswith(d) for d in drop)]
    r["tags"] = kept + [t for t in add if t not in kept]
    if cost is not None: r["cost"] = cost
    if name: r["name"] = name

# Black Heart is a general power again (the review lists it under "Any Warband")
retag("black-heart", drop=("VARIANT-ITEM:",))
# changed powers
retag("exquisite-pain", add=["LIMIT:3", "COST:1-3"], drop=("COST:", "LIMIT:"))
retag("raining-blood", add=["LIMIT:3"], drop=("LIMIT:",))
retag("coveted-position", drop=("WHO:",), add=["WHO:ELITE", "LIMIT:2"])
retag("what-is-yours-is-mine", drop=("COST:",), add=["COST:1-3"])
retag("greedy-hearts", drop=("ABILITY", "LIMIT:"), add=["SPELL", "COST:1"])
retag("eater-of-the-flesh", drop=("WHO:", "LIMIT:"), add=["WHO:ELITE+PIT-LOCUST", "LIMIT:3"])
# Lesser Mark of Cain is Battlekit now (25 ducats), no longer a Goetic Power
R["lesser-mark-of-cain"]["tags"] = ["EQUIPMENT", "REQ:ELITE", "LIMIT:1", "VARIANT-ITEM:wrath"]; R["lesser-mark-of-cain"]["cost"] = 25
# Envious Eyes and Morphean Mind are warband special rules now
for id in ("envious-eyes", "morphean-mind"):
    R[id]["cost"] = 0
    R[id]["tags"] = ["POWER", "ABILITY", "SPECIAL-RULE", "VARIANT-ITEM:" + ("envy" if id == "envious-eyes" else "sloth")]
    R[id].pop("effects", None)

# ---------------------------------------------------------------------------------------------------------------
# 1. New Goetic Powers
# ---------------------------------------------------------------------------------------------------------------
def power(id, name, cost, sin, who, spell=False, cost_range=None, limit=None, unmodeled=True, extra=()):
    tags = ["POWER", "SPELL" if spell else "ABILITY", f"WHO:{who}", f"VARIANT-ITEM:{sin}"] + list(extra)
    if cost_range: tags.append(f"COST:{cost_range}")
    if limit: tags.append(f"LIMIT:{limit}")
    if unmodeled: tags.append("UNMODELED")
    rule(id, name, cost, tags)
power("wounded-pride", "Wounded Pride", 10, "pride", "ELITE")
power("fools-reward", "Fool's Reward", 10, "greed", "SORCERER+GOETIC-WARLOCK", spell=True, cost_range="1", limit=1)
power("meat-shield", "Meat Shield", 15, "envy", "ELITE", limit=1)
power("undo-creation", "Undo Creation", 30, "wrath", "ELITE", spell=True, cost_range="3", limit=1)
power("dispassionate-gaze", "Dispassionate Gaze", 15, "sloth", "HELL-KNIGHT", spell=True, cost_range="1")
power("entropys-arrow", "Entropy's Arrow", 15, "sloth", "ELITE", spell=True, cost_range="2", limit=3)
# powers the data already had keep their unmodeled state; make sure the review's limits are on them
for id in ("light-of-samael", "too-proud-to-fall"): R[id]["tags"] = [t for t in R[id]["tags"] if t != "WHO:PRAETOR+SORCERER"] + ["WHO:PRAETOR+SORCERER"]

text("wounded-pride", "Wounded Pride", "Goetic Ability, ELITE only. After an attack by a model without the ELITE Keyword places BLOOD MARKERS next to this model, place the same number next to the attacker.")
text("fools-reward", "Fool's Reward", "Goetic Spell, Cost 1 SIN MARKER, 10 ducats. Sorcerer and Goetic Warlock only, 1 per warband. Take a Cast Spell ACTION: the caster makes an 8\" Ranged Attack with FLAMETHROWER and SHRAPNEL. If the target survives it may fill its pockets: its controller adds 10 ducats to their Strongbox and the caster attacks the same model again. Each further time the target fills its pockets the sum grows by 5 ducats (15, 20, ...).")
text("meat-shield", "Meat Shield", "Goetic Ability, ELITE only, 1 per warband. When this model, within 1\" of a friendly Wretched of the Court, is hit by a Ranged or Melee Attack, you can say the Wretched takes the hit and make the Injury Roll for it instead. Not against attacks that hit several models at once (BLAST, Flame Cannon).")
text("undo-creation", "Undo Creation", "Goetic Spell, Cost 3 SIN MARKERS, 30 ducats. ELITE only, 1 per warband. Take a Cast Spell ACTION: pick a terrain piece up to 8\" by 8\" within 12\" and in Line of Sight. It has DANGEROUS TERRAIN (FIRE) for the rest of the game.")
text("dispassionate-gaze", "Dispassionate Gaze", "Goetic Spell, Cost 1 SIN MARKER, 15 ducats. Hell Knights only. Take a Cast Spell ACTION: pick an enemy model within 12\" and in Line of Sight and place 1 BLOOD MARKER next to it, or 2 if it has already Activated this Turn.")
text("entropys-arrow", "Entropy's Arrow", "Goetic Spell, Cost 2 SIN MARKERS, 15 ducats. ELITE only, up to 3 per warband. It must be the first ACTION of the caster's Activation. Take a Cast Spell ACTION: the Activation ends at once, and after all other friendly models have Activated this Turn the caster can Activate again as if it had not. With several casters you choose which one goes next, continuing to alternate with the opponent.")
text("black-heart", "Black Heart", "Goetic Spell, Cost 1 SIN MARKER, 5 ducats. ELITE only, up to 2 per warband. Any Court warband can take it. Cast it before a Success Roll or Risky Success Roll for the caster: add +1 DICE to the roll.")
text("light-of-samael", "Light of Samael", "Goetic Spell, Cost 2 SIN MARKERS, 15 ducats. Praetors and Sorcerers only (Pride). Take a Cast Spell ACTION: pick an enemy model within 24\" in Line of Sight and make an Injury Roll for it. If it survives and stands on a base of 40mm or smaller, it is pushed D6\" in a straight line away from the caster, even if Down.")
text("proud-defiance", "Proud Defiance", "Goetic Ability, ELITE only, 15 ducats (Pride). Your warband never takes Morale Checks while at least one model with this ability is on the battlefield.")
text("too-proud-to-fall", "Too Proud to Fall", "Goetic Spell, Cost 2 SIN MARKERS, 10 ducats. Praetors and Sorcerers only (Pride). Cast it right after the caster is taken Down: it ignores the Down result and stays standing, but still suffers the other effects of the roll (BLOOD MARKERS are placed, a used TOUGH stays used).")
text("body-of-gold", "Body of Gold", "Goetic Ability, ELITE only, 15 ducats, 1 per warband (Greed). The model has the GOLEM Keyword and loses TOUGH, and cannot gain it any other way.")
text("greedy-hearts", "Greedy Hearts", "Goetic Spell, Cost 1 SIN MARKER, 15 ducats. ELITE only (Greed). Take a Cast Spell ACTION: remove up to 6 BLOOD, BLESSING, INFECTION or SIN MARKERS (any mix) from models, friend or foe, within 3\" of the caster that are above the Weregild Threshold, and place the same markers next to the caster.")
text("call-of-the-flesh", "Call of the Flesh", "Goetic Spell, Cost 2 SIN MARKERS, 15 ducats. Praetors and Sorcerers only (Lust). Take a Cast Spell ACTION: the caster's Activation ends, and the first ACTION of the next enemy model must be a Move, Charge or Retreat that ends as close to the caster as possible (a Retreat within 1\" of an enemy, a Charge within 12\" in Line of Sight). It must cross Dangerous terrain, Climb, Jump and Jump Down if that is the way. It then acts normally but cannot target the caster with attacks for the rest of the Turn.")
text("exquisite-pain", "Exquisite Pain", "Goetic Spell, Cost 1-3 SIN MARKERS, 15 ducats. ELITE only, up to 3 per warband (Lust). Take a Cast Spell ACTION and pick a model in the caster's Line of Sight, friend or foe: place BLOOD MARKERS next to it equal to the SIN MARKERS paid.")
text("forbidden-pleasures", "Forbidden Pleasures", "Goetic Ability, Praetors and Sorcerers only, 10 ducats (Lust). Before deployment, for each model with this ability pick a model of your warband without the DEMONIC Keyword: it is deployed with 3 BLOOD MARKERS and 3 SIN MARKERS.")
text("coveted-position", "Coveted Position", "Goetic Spell, Cost 2 SIN MARKERS, 10 ducats. ELITE only, up to 2 per warband (Envy). Take a Cast Spell ACTION: pick a model, friend or foe, within 12\", in Line of Sight and more than 1\" from any other model, and swap the two models' positions (centre of base to centre of base). If it is impossible nothing moves. The caster can cast it within 1\" of an enemy without a free strike, and either model may land within 1\" of an enemy.")
text("what-is-yours-is-mine", "What is Yours is Mine", "Goetic Spell, Cost 1-3 SIN MARKERS, 10 ducats. ELITE only (Envy). Take a Cast Spell ACTION: remove an equal number of BLOOD, BLESSING or SIN MARKERS (any mix) from a model in Line of Sight, friend or foe, and place them next to the caster.")
text("belly-of-the-beast", "Belly of the Beast", "Goetic Ability, ELITE only, 5 ducats (Gluttony). After a Melee Attack against this model places BLOOD MARKERS next to it, place 1 BLOOD MARKER next to the attacker.")
text("eater-of-the-flesh", "Eater of the Flesh", "Goetic Ability, ELITE and Pit Locusts, 10 ducats, up to 3 per warband (Gluttony). After this model's Melee Attack places BLOOD MARKERS next to a target without BLACK GRAIL or DEMONIC, remove as many from the attacker. If the target is taken Out of Action, remove up to 3 BLOOD MARKERS from the attacker instead.")
text("uncaring-gluttony", "Uncaring Gluttony", "Goetic Spell, Cost 2 SIN MARKERS, 10 ducats. ELITE only, 1 per warband (Gluttony). Take a Cast Spell ACTION: pick an enemy that has not Activated this Turn and one piece of Equipment it carries (not a Weapon or Special item; a used CONSUMABLE or a DEPLOYABLE more than 1\" away cannot be picked). It chews the item to uselessness for the rest of the game.")
text("blind-rage", "Blind Rage", "Goetic Ability, ELITE only, 10 ducats, up to 3 per warband (Wrath). Add +1 DICE to the Risky Success Roll when this model takes a Dash ACTION.")
text("charge-of-hatred", "Charge of Hatred", "Goetic Ability, ELITE only, 10 ducats, up to 3 per warband (Wrath). A Charge has no Charge Bonus (do not roll) but the model counts as Movement 12\" for the charge move. If it charges an enemy other than the closest one in Line of Sight, first take a Risky Success Roll; on a Success or Critical Success it charges normally.")
text("charm-of-acedia", "Charm of Acedia", "Goetic Spell, Cost 1 SIN MARKER, 15 ducats. ELITE only (Sloth). Take a Cast Spell ACTION: the next Success Roll or Risky Success Roll taken for the caster this Activation is automatically a Success (roll no dice).")
text("daemonium-meridianum", "Daemonium Meridianum", "Goetic Ability, ELITE only, 20 ducats, 1 per warband (Sloth). Enemy models treat Open or Dangerous terrain within 6\" of this model as if it had DIFFICULT TERRAIN.")

# ---------------------------------------------------------------------------------------------------------------
# 2. Battlekit
# ---------------------------------------------------------------------------------------------------------------
def gear(id, name, cost, who, sin, tags=(), effects=(), glory=0, unmodeled=False, limit=None, lore=None):
    t = ["EQUIPMENT", f"VARIANT-ITEM:{sin}"] + list(tags)
    if who: t.append(f"REQ:{who}")
    if limit: t.append(f"LIMIT:{limit}")
    if unmodeled: t.append("UNMODELED")
    if glory: t.insert(0, "GLORY")
    rule(id, name, cost, t, effects, glory)
def wpn(id, name, kind, cost, sin, who, tags, effects=(), hands=2, range=None, limit=None, glory=0, unmodeled=False):
    t = [f"VARIANT-ITEM:{sin}"] + list(tags)
    if who: t.append(f"REQ:{who}")
    if unmodeled: t.append("UNMODELED")
    if glory: t.insert(0, "GLORY")
    weapon(id, name, kind, cost, t, effects, hands, range, limit, glory)

# --- Pride
gear("troop-flag-pride", "Troop Flag (Pride, 10 ducats)", 10, "ELITE+desecrated-saint", "pride", ["HELD"], limit=1, unmodeled=True)
wpn("lightbringer-rifle", "Lightbringer Rifle", "RANGED", 40, "pride", "ELITE", ["CRITICAL"], [eff("CRIT_BONUS")], 2, 48, 1, unmodeled=True)
gear("cloak-of-the-morningstar", "Cloak of the Morningstar (3 Glory)", 0, "ELITE+desecrated-saint", "pride", ["ARMOUR", "INNATE", "GLORY"], [eff("ARMOUR", 3, "DEFENDING")], glory=3, limit=1, unmodeled=True)
gear("glorious-light", "Glorious Light", 20, "hell-knight+desecrated-saint", "pride", [], [eff("HIT_DICE", -1, "DEFENDING")], limit=2)
gear("petals-of-blood-roses", "Petals of Blood Roses", 5, "wretched+wretched-arquebus", "pride", [], limit=2, unmodeled=True)
gear("laurels-of-the-supreme", "Laurels of the Supreme (3 Glory)", 0, "praetor+sorcerer", "pride", ["GLORY", "HEADGEAR", "NEGATE SHRAPNEL"], glory=3, limit=1, unmodeled=True)
# --- Greed
wpn("ring-gun-40", "40-Bore Ring Gun", "RANGED", 25, "greed", None, ["AUTOMATIC 2", "SHOTGUN", "SHRAPNEL"], [eff("HIT_DICE"), eff("SHOTGUN")], 2, 12, 2)
wpn("herodic-hammer", "Herodic Hammer", "MELEE", 15, "greed", "ELITE", ["CUMBERSOME", "HEAVY"], [eff("INJ_MOD")], 2, None, 2, unmodeled=True)
gear("queens-bones", "Queen's Bones", 5, "wretched+wretched-arquebus", "greed", [], unmodeled=True)
gear("stolen-sentimentality", "Stolen Sentimentality", 12, None, "greed", ["CONSUMABLE"], limit=4, unmodeled=True)
gear("esaus-bargain", "Esau's Bargain (5 Glory)", 0, "ELITE", "greed", ["SPECIAL"], glory=5, limit=1, unmodeled=True)
# --- Lust
wpn("lance-of-asmoday", "Lance of Asmoday", "RANGED", 30, "lust", "hell-knight+desecrated-saint", ["CUMBERSOME"], [eff("HIT_DICE"), eff("IGNORE_LONG_RANGE")], 2, 18, None, unmodeled=True)
wpn("naamahrite-scourge", "Naamahrite Scourge", "MELEE", 20, "lust", "ELITE", ["SHRAPNEL", "RISKY"], [eff("INJ_MOD")], 1, None, 3, unmodeled=True)
gear("horn-of-luxuria", "Horn of Luxuria", 30, "ELITE", "lust", [], limit=1, unmodeled=True)
gear("spoils-of-lust", "Spoils of Lust", 5, "wretched+wretched-arquebus", "lust", [], unmodeled=True)
gear("astragaloi", "Astragaloi (2 Glory)", 0, "ELITE", "lust", ["SPECIAL"], glory=2, limit=1, unmodeled=True)
gear("altar-of-torment-lust", "Altar of Torment (60 ducats)", 60, None, "lust", ["DEPLOYABLE"], limit=3, unmodeled=True)
# --- Envy
wpn("lying-knife", "Lying Knife", "MELEE", 12, "envy", "ELITE", ["RISKY"], [eff("INJ_MOD")], 1, None, None, unmodeled=True)
gear("pyrite-mirror-pavise", "Pyrite Mirror Pavise", 30, "hell-knight", "envy", ["SHIELD", "SHIELD COMBO"], [eff("ARMOUR", 1, "DEFENDING")], limit=1, unmodeled=True)
gear("brand-of-moloch", "Brand of Moloch", 10, "ELITE", "envy", [], unmodeled=True)
gear("usurpers-saw-wire", "Usurper's Saw-Wire", 10, "hell-knight+desecrated-saint", "envy", [], unmodeled=True)
weapon("iron-maiden-flail-saint", "Iron Maiden Flail (Saint, 40 ducats)", "MELEE", 40,
       ["CUMBERSOME", "HEAVY", "TWO-HANDED", "FIRE", "INNATE", "REQ:desecrated-saint", "VARIANT-ITEM:envy"], [eff("HIT_DICE")], 2, None, 2)
# Craven Vassalage: one of two Goetic Abilities that also makes the Hell Knight a 50mm flyer
for id, name, what in (("craven-vassalage-leviathan", "Craven Vassalage (Leviathan)", "Beacon of Corruption"), ("craven-vassalage-moloch", "Craven Vassalage (Moloch)", "Burning Inferno")):
    rule(id, name, 0, ["POWER", "ABILITY", "GLORY", "INNATE", "REQ:hell-knight", "LIMIT:1", "VARIANT-ITEM:envy", "SET-MM:50", "SET-MOVE:6", "KEYWORD:FLYING"], glory=5)
# --- Gluttony
wpn("meaty-cleaver", "Meaty Cleaver", "MELEE", 25, "gluttony", None, ["CLEAVE 2", "CRITICAL", "CUMBERSOME", "HEAVY"], [eff("INJ_DICE"), eff("CRIT_BONUS")], 2, None, 3)
gear("jawed-bascinet", "Jawed Bascinet", 20, "ELITE", "gluttony", ["HEADGEAR", "NEGATE SHRAPNEL"], limit=2, unmodeled=True)
gear("ostentatious-ornamentation", "Ostentatious Ornamentation", 15, "praetor+sorcerer", "gluttony", ["HEADGEAR"], limit=1, unmodeled=True)
gear("tawdry-finery", "Tawdry Finery", 45, "ELITE", "gluttony", [], limit=1, unmodeled=True)
gear("lanx-ciborum-exquisitorum", "Lanx Ciborum Exquisitorum (8 Glory)", 0, "ELITE", "gluttony", ["HELD", "KEYWORD:REGENERATE 6"], glory=8, limit=1, unmodeled=True)
# --- Wrath
wpn("ruinous-pernach", "Ruinous Pernach", "MELEE", 15, "wrath", None, ["HEAVY"], [eff("INJ_MOD")], 2, None, 3, unmodeled=True)
gear("apollyons-ember", "Apollyon's Ember", 10, "ELITE", "wrath", ["FIRE"], limit=2, unmodeled=True)
gear("locust-gait", "Locust Gait", 10, "hell-knight", "wrath", ["FLYING", "SET-MOVE:6", "KEYWORD:FLYING"])
weapon("spear-of-apollyon", "Spear of Apollyon (6 Glory)", "MELEE", 0,
       ["GLORY", "BLOCK", "CUMBERSOME", "FIRE", "SHIELD COMBO", "REQ:ELITE", "VARIANT-ITEM:wrath", "UNMODELED"], [eff("INJ_DICE", 2)], 2, None, 1, glory=6)
rule("hellfire-spit", "Hellfire Spit", 10, ["POWER", "ABILITY", "REQ:pit-locust", "VARIANT-ITEM:wrath", "UNMODELED"])
# Insectile Stingers are an ability, not a weapon (p.14): in Wrath FIRE replaces SHRAPNEL (p.36). The attack profile is referenced by ATTACK: (2026-12-10).
W.pop("fire-stingers", None)
rule("insectile-stingers-fire", "Insectile Stingers (FIRE)", 0, ["POWER", "ABILITY", "ABILITY-OF-VARIANT", "VARIANT-ITEM:wrath", "DROP:insectile-stingers", "ATTACK:insectile-stingers-fire-attack"])
weapon("insectile-stingers-fire-attack", "Insectile Stingers (FIRE)", "MELEE", 0, ["CLEAVE 2", "FIRE", "INNATE", "ABILITY-ATTACK"], [], 0)
# --- Sloth
wpn("desidian-matchlock", "Desidian Matchlock", "RANGED", 10, "sloth", None, ["PISTOL"], [], 1, 12, None, unmodeled=True)
weapon("flail-scourge", "Flail/Scourge", "MELEE", 5, ["VARIANT-ITEM:sloth"], [], 1) if "flail-scourge" not in W else None
gear("flower-of-lytos", "Flower of Lytos", 15, "ELITE", "sloth", ["CONSUMABLE"], limit=1, unmodeled=True)
gear("shroud-of-balak", "Shroud of Balak", 50, "sorcerer", "sloth", ["KEYWORD:TOUGH"], [{"stat": "TOUGH", "scope": "ALWAYS"}], limit=None)   # TOUGH as an effect: the simulator reads effects (2026-12-10)
gear("iscariots-rope", "Iscariot's Rope (4 Glory)", 0, "ELITE", "sloth", ["CONSUMABLE", "SPECIAL"], glory=4, limit=1, unmodeled=True)

# item texts (paraphrase)
item("lightbringer-rifle", [("Pride Comes Before the Fall", "+3 DICE on the Success Roll if the target stands at least 2\" higher than the shooter. A Success or Critical Success also makes a target within 2\" of a ledge, window, door or other gap fall (the closest such spot).")])
item("cloak-of-the-morningstar", [("Defiant Rebellion", "-3 INJURY MODIFIER armour with INNATE. The model cannot be made to make a forced move (the rest of the effect still applies). It permanently replaces any other armour, even INNATE armour.")], ["Armour", "Innate"])
item("glorious-light", [("Glorious to Behold", "Add -1 DICE to the Success Roll for attacks that target this model.")])
item("petals-of-blood-roses", [("Glorious Advance", "If a friendly DEMONIC model within 3\" of a model with these is hit by a Ranged Attack with BLAST (direct hit or otherwise), roll 1D6 and move the target that many inches in a direction of your choice to a point it has Line of Sight to; if that is impossible treat the attack as a miss and determine again who is hit.")])
item("laurels-of-the-supreme", [("All are Beneath Me", "NEGATE SHRAPNEL. Once during its Activation, if the model sees an enemy at least 2\" below it, place 1 BLESSING MARKER next to it.")], ["Headgear"])
item("troop-flag-pride", [("Troop Flag", "A High Cathedra of Pride warband must buy one when it is recruited, for an ELITE model or a Desecrated Saint, and buy a new one as soon as it can afford it if the flag is lost. See Proud Standard.")], ["Held"])
item("ring-gun-40", [("Coin Song", "When this weapon makes 2 Ranged Attacks in a Shoot ACTION and both are a Success or Critical Success, place 1 BLESSING MARKER next to the shooter. (AUTOMATIC 2, SHOTGUN, SHRAPNEL, +1 DICE.)")], ["Automatic 2", "Shotgun", "Shrapnel"])
item("herodic-hammer", [("Beneath Me", "+1 INJURY DICE against enemies worth fewer ducats than the attacker."), ("Press Down", "An enemy without ELITE on a 32mm or smaller base that is hit and not taken Out of Action is attacked a second time with the hammer (that attack does not generate another).")], ["+1 Injury Modifier", "Cumbersome", "Heavy"])
item("queens-bones", [("Indentured Computation", "Add +1 DICE to attacks against models worth the Weregild Threshold or more, made by friendly models within 1\" of a model carrying these.")])
item("stolen-sentimentality", [("Kill Your Darlings", "-1 INJURY MODIFIER, CONSUMABLE. It does nothing against Injury Rolls from weapons with IGNORE ARMOUR.")], ["Consumable"])
item("esaus-bargain", [("Of the Field", "Double the Experience Points the model gains."), ("Mnemoharvest", "After a Trauma roll for a model with at least 1 Skill you may treat it as Full Recovery; if you do, remove 1 Skill of the model.")])
item("lance-of-asmoday", [("Yours to Take", "A Ranged Attack that is a Success lets you, before the Injury Roll, move the target up to D6\" straight towards the shooter (it must make retreat moves, cross Dangerous terrain, Climb, Jump if that is the way). No Diving Charge."), ("New Sensations", "A Critical Success takes Down every enemy within 2\" of the target, the target included."), ("Melee", "The lance is also a Melee Weapon (2-Handed, +1 DICE, CUMBERSOME). The simulator only uses its Ranged profile.")], ["Cumbersome", "+1 Dice", "Ignore Long Range"])
item("naamahrite-scourge", [("As the Tyrant Made Us", "On a Success or Critical Success the target's controller may add IGNORE ARMOUR to the Injury Roll, in which case a Minor Hit counts as No Effect; if they decline, place 1 SIN MARKER next to the attacker.")], ["+1 Injury Modifier", "Shrapnel", "Risky"])
item("horn-of-luxuria", [("Black Serenade", "When a Flesh Divan model Dashes, it can spend 1 SIN MARKER as if casting a spell to add +1 DICE to the Risky Success Roll."), ("Rapt in Pleasure", "Enemies without ARTIFICIAL that are Down within 4\" must make a Success Roll to stand up.")])
item("spoils-of-lust", [("Distressing Presence", "Place 1 BLOOD MARKER next to an enemy that Activates within 1\" of any number of models with this Battlekit.")])
item("astragaloi", [("Tempt Fate ACTION", "Once per game, target an enemy within 6\": its controller bets less than 7, exactly 7 or more than 7 on 2D6. A correct less/more bet gives the model 1 SIN MARKER; a wrong one also takes the target Down. A correct 7 gives the target 1 BLESSING MARKER; a wrong one gives the model 3 SIN MARKERS and takes the target Down.")])
item("altar-of-torment-lust", [("Altar of Torment", "In a Flesh Divan warband the Altar costs 60 ducats, limit 3, instead of being a Glory item. Mount it on a 60mm+ base. A DEMONIC model (or a Wretched, via Mutual Satisfaction) within 1\" of the Altar with a Wretched on it can use Wrack With Pain: an Injury roll with up to +3 INJURY DICE, 2 SIN MARKERS for each +1 added.")], ["Deployable", "Impassable Terrain"])
item("lying-knife", [("Mercurial Blade", "When it attacks, pick one Melee Weapon the target carries and add one Keyword of that weapon to this attack only.")], ["+1 Injury Modifier", "Risky"])
item("pyrite-mirror-pavise", [("Mocking Reflection ACTION", "Take an ACTION from the Warband Entry of an enemy within 1\" as if it were your own (Goetic Powers and Skill ACTIONS included, Battlekit ACTIONS not), naming the Hell Knight where the enemy's name appears.")], ["Shield Combo"])
item("brand-of-moloch", [("Infanticide ACTION", "Within 1\" of a friendly Wretched, take it Out of Action: the next Goetic Spell this model casts this Activation costs no SIN MARKERS (a variable cost is paid at its maximum).")])
item("usurpers-saw-wire", [("De-Coronate ACTION", "Once per game, make a Melee Attack with a Fight ACTION instead of using a Melee Weapon: +2 INJURY DICE if the target has ELITE or is on a base as large as or larger than the attacker."), ("Bitterly Unsatisfying", "If it takes an enemy Out of Action, place 2 SIN MARKERS next to the attacker.")])
item("iron-maiden-flail-saint", [("Iron Maiden Flail", "In a Black Klismos of Envy warband a Desecrated Saint's Flail costs 40 ducats (no Glory) and has FIRE and INNATE. Hell Knights still buy it for 4 Glory. Up to 2 in the warband.")], ["Cumbersome", "Heavy", "Two-handed", "Fire", "Innate"])
item("craven-vassalage-leviathan", [("Agent of Change", "Pledged to Leviathan: this Hell Knight has Beacon of Corruption (place 1 SIN MARKER next to it when it Activates)."), ("A Simulacrum of Power", "The model has a 50mm base, FLYING and Movement 6\"/Flying. INNATE; 1 per warband.")], ["Innate"])
item("craven-vassalage-moloch", [("Agent of Change", "Pledged to Moloch: this Hell Knight knows the Burning Inferno spell (it does not count against its Goetic Power limit)."), ("A Simulacrum of Power", "The model has a 50mm base, FLYING and Movement 6\"/Flying. INNATE; 1 per warband.")], ["Innate"])
item("meaty-cleaver", [], ["+1 Injury Dice", "Cleave 2", "Critical", "Cumbersome", "Heavy"])
item("jawed-bascinet", [("Ravening Jaws", "NEGATE SHRAPNEL. The model has REGENERATE 3 while within 1\" of any enemy model.")], ["Headgear"])
item("ostentatious-ornamentation", [("Part a Path", "While the model touches a terrain piece up to 8\" by 8\" without IMPASSABLE TERRAIN, enemies treat it as Difficult terrain and friends treat it as Open.")], ["Headgear"])
item("tawdry-finery", [("Most Conspicuous", "Counts as the highest-cost model for Conspicuous Consumption. Add -1 DICE to Ranged Attacks against friendly models within 3\" of the wearer.")])
item("lanx-ciborum-exquisitorum", [("Irresistible Delights", "HELD, REGENERATE 6. Success Rolls for enemies without BLACK GRAIL or DEMONIC within 8\" become Risky Success Rolls, and when the bearer Activates every such model within 8\" makes a forced 3\" move straight towards it.")], ["Held", "Regenerate 6"])
item("ruinous-pernach", [("Crushed Plate", "If the first Melee Attack in the Activation uses the Pernach, every later Melee Attack against the same target that Activation has ARMOUR PIERCING.")], ["+1 Injury Modifier", "Heavy"])
item("apollyons-ember", [("Undying Fire", "All Melee Attacks of the model have FIRE.")], ["Fire"])
item("lesser-mark-of-cain", [("Murderer", "The model has -1 INJURY DICE.")])
item("locust-gait", [("Imitation Flight", "The model's Movement is 6\"/Flying.")], ["Flying"])
item("spear-of-apollyon", [("Rend the World ACTION", "Instead of a Fight ACTION, draw a 12\" line to a point in Line of Sight and remove any number of friendly SIN MARKERS; roll that many D6 and pair each, one at a time, with a model the line touches (the attacker must get one): that many BLOOD MARKERS next to it.")], ["+2 Injury Dice", "Block", "Cumbersome", "Fire", "Shield Combo"])
item("hellfire-spit", [("Hellfire Spit ACTION", "A Pit Locust with 2 or more SIN MARKERS can make a 4\" Ranged Attack with ASSAULT and FIRE.")])
item("desidian-matchlock", [("Half-Cocked", "+1 INJURY MODIFIER on rolls for this weapon if the target has already Activated this Turn.")], ["Pistol"])
item("flower-of-lytos", [("Lotus Eater", "When charging, after the Charge Bonus is rolled the charger does not move: the target makes a forced charge move towards it up to its Movement plus the bonus instead. It still counts as charging for other rules.")], ["Consumable"])
item("shroud-of-balak", [("Weltschmerz Weave", "TOUGH. No Dash ACTIONS. After a single Cast Spell ACTION in an Activation the model can take another to cast the same spell a second time (paying again), then no more Cast Spell ACTIONS that Activation.")], ["Tough"])
item("iscariots-rope", [("Unsummon", "Between ACTIONS, even in another model's Activation, the model can take itself Out of Action; at the Trauma Step it counts as a Full Recovery.")], ["Consumable"])

# ---------------------------------------------------------------------------------------------------------------
# 3. Warband special rules (markers granted to every model, "NO-MORTAL-SUFFERING" switches the 1.1 core rule off) and model abilities
# ---------------------------------------------------------------------------------------------------------------
def marker(id, name, sin, tags=(), t=""):
    rule(id, name, 0, ["POWER", "ABILITY", "SPECIAL-RULE", f"VARIANT-ITEM:{sin}"] + list(tags))
    if t: text(id, name, t)
NMS = ["NO-MORTAL-SUFFERING"]
marker("non-pavebo", "Non Pavebo", "pride", NMS, "Special rule of the High Cathedra of Pride, replacing Mortal Suffering. Whenever a friendly ELITE model Activates in Open terrain and not touching a terrain piece (at least 1/2\" high and as wide as its base) that would give it COVER, place 2 SIN MARKERS next to it.")
marker("burning-shame", "Burning Shame", "pride", [], "Special rule of the High Cathedra of Pride. When a model in the warband makes a retreat move, the opponent places 1 BLESSING MARKER next to any model of their warband.")
marker("proud-standard", "Proud Standard", "pride", ["UNMODELED"], "Special rule of the High Cathedra of Pride. While a model carrying a Troop Flag is not Down or Out of Action, the roll needed for a Critical Success on friendly Attacks is lowered by 1.")
marker("avaritian-audit", "Avaritian Audit", "greed", NMS, "Special rule of the Golden Seat of Greed, replacing Mortal Suffering. The game has a Weregild Threshold, set at the start of each Turn: 100 ducats in Turn 1, 80 in Turn 2, 60 in Turn 3, 40 from Turn 4. When a friendly DEMONIC model, as part of its Activation, would place a BLOOD MARKER next to an enemy worth the Threshold or more (counting Battlekit, Goetic Powers and so on), it can place 1 SIN MARKER next to itself instead. Models without a ducat cost are neither above nor below the Threshold.")
marker("mammonite-trade-network", "Mammonite Trade Network", "greed", ["UNMODELED"], "Special rule of the Golden Seat of Greed. In each Quartermaster Step you may sell 1 piece of Battlekit that has a ducat cost for its full price.")
marker("prince-of-greed", "The Prince of Greed", "greed", ["UNMODELED"], "Special rule of the Golden Seat of Greed. The warband may choose the Bank of Mammon as its Patron.")
marker("vetiti-voluptas", "Vetiti Voluptas", "lust", NMS, "Special rule of the Flesh Divan of Lust, replacing Mortal Suffering. SIN MARKERS on friendly models can fuel Goetic Spells even if the model is not DEMONIC. When an ACTION of a friendly model would place 2 or more BLOOD MARKERS next to another friendly model, place only 1 there and 1 SIN MARKER next to the model taking the ACTION.")
marker("potestas-negata", "Potestas Negata", "envy", NMS, "Special rule of the Black Klismos of Envy, replacing Mortal Suffering. When a friendly model takes an enemy model Down or Out of Action, place 1 SIN MARKER next to every other friendly DEMONIC model within 6\" of it.")
marker("omnia-devoranda", "Omnia Devoranda", "gluttony", NMS, "Special rule of the Hungering Throne of Gluttony, replacing Mortal Suffering. When a friendly DEMONIC model takes any model, friend or foe, Down, place 1 SIN MARKER next to it. The first time in each Activation that a friendly DEMONIC model makes a Melee Attack at a Down model, place 1 SIN MARKER next to the attacker.")
marker("conspicuous-consumption", "Conspicuous Consumption", "gluttony", ["UNMODELED"], "Special rule of the Hungering Throne of Gluttony. At the start of the first Turn, place 2 SIN MARKERS next to the model with the highest total ducat cost in the warband (Battlekit and Goetic Powers included).")
marker("overindulgence", "Overindulgence", "gluttony", ["UNMODELED"], "Special rule of the Hungering Throne of Gluttony. When you would spend BLOOD MARKERS of enemy models, you must spend the largest number you can.")
marker("starving-masses", "Starving Masses, Indolent Elites", "gluttony", [], "Special rule of the Hungering Throne of Gluttony. Models without ELITE add +1 DICE to the Risky Success Roll of a Dash ACTION. ELITE models have the BLOCK Keyword and a Charge Bonus of D3\" instead of D6\" (the smaller bonus is not simulated).")
marker("exterminans-omnium", "Exterminans Omnium", "wrath", NMS, "Special rule of the Iron Curule of Wrath, replacing Mortal Suffering. When a friendly DEMONIC model makes an attack with FIRE and it causes an Injury Roll for an enemy model, place 1 SIN MARKER next to the attacker.")
marker("taedium-operandi", "Taedium Operandi", "sloth", NMS + ["UNMODELED"], "Special rule of the Silk Bed of Sloth, replacing Mortal Suffering. Once per Activation, when a friendly DEMONIC model would make a Success Roll, you can turn it into a Risky Success Roll and place 2 SIN MARKERS next to it.")
text("morphean-mind", "Morphean Mind", "Special rule of the Silk Bed of Sloth. In the Initiative Phase, when you would have the Initiative you may give it to your opponent; if you do, pick one enemy model on the battlefield: it cannot be the first model the opponent Activates this Turn. (No longer a Goetic Power; not simulated.)")
text("envious-eyes", "Envious Eyes", "Special rule of the Black Klismos of Envy. When the warband is created you may add 2 different pieces of Battlekit that cost ducats from the New Antioch, Trench Pilgrims, Iron Sultanate or Heretic Legions armouries. They keep their own restrictions and are Hell Knights only; they cannot be sold or reallocated and can be bought again if lost. (The builder offers the New Antioch and Sultanate armouries.)")
R["morphean-mind"]["tags"].append("UNMODELED"); R["envious-eyes"]["tags"].append("UNMODELED")

def ability(id, name, sin, t, tags=(), unmodeled=False):
    rule(id, name, 0, ["POWER", "ABILITY", "ABILITY-OF-VARIANT", f"VARIANT-ITEM:{sin}"] + list(tags) + (["UNMODELED"] if unmodeled else []))
    text(id, name, t)
ability("superior", "Superior", "pride", "When this Praetor or Sorcerer Activates within 18\" of any Wretched model (friend or foe) in its Line of Sight, place 1 SIN MARKER next to it.")
ability("prideful", "Prideful", "pride", "Yoke Fiend without a Restraining Muzzle: it has NEGATE FEAR and cannot voluntarily make a retreat move.", ["KEYWORD:NEGATE FEAR"], True)
ability("greedy", "Greedy", "greed", "Yoke Fiend without a Restraining Muzzle: -1 DICE on its attacks while within 3\" of another friendly model; its Melee Attacks have ARMOUR PIERCING against enemies worth its Weregild Value (its own ducat cost) or more, Battlekit included.", [], True)
ability("lustful", "Lustful", "lust", "Yoke Fiend without a Restraining Muzzle: it cannot have Armour or Shields. Enemy models get -1 DICE on all Success Rolls if more friendly Yoke Fiends are within 1\" of them (this one included) than other enemy models.", ["NO-ARMOUR"], True)
ability("mutual-satisfaction", "Mutual Satisfaction", "lust", "Wretched of the Court: can take a Wrack with Pain ACTION within 1\" of an Altar of Torment even though it is not DEMONIC. +2 DICE on its Torture ACTION Success Roll with a Torture Instrument, and BLOOD MARKERS next to it cannot add -DICE to that roll.", [], True)
ability("envious", "Envious", "envy", "Yoke Fiend without a Restraining Muzzle: a Dash must end as close as possible to an enemy that was visible when it began (shortest route, obstacles optional, never within 1\" of an enemy). BLOOD MARKERS cannot be spent for -DICE on its Melee Attacks if another friendly Yoke Fiend is within 1\".", [], True)
ability("gluttonous", "Gluttonous", "gluttony", "Yoke Fiend without a Restraining Muzzle: it cannot Retreat while an enemy within 1\" has any BLOOD MARKERS, and adds +1 INJURY DICE on Melee Attacks against a Down target or one on a smaller base.", [], True)
ability("wrathful", "Wrathful", "wrath", "Yoke Fiend without a Restraining Muzzle: NEGATE DIFFICULT TERRAIN. When it Activates more than 1\" from enemies with an enemy in Line of Sight within 12\", its first ACTION must be a Charge at the closest enemy.", ["KEYWORD:NEGATE DIFFICULT TERRAIN"], True)
ability("slothful", "Slothful", "sloth", "Yoke Fiend without a Restraining Muzzle: it cannot take more than 2 ACTIONS in an Activation, and adds +1 DICE to Melee and Ranged Attacks against a target that has Activated this Turn.", [], True)
ability("witch-knight", "Witch Knight", "sloth", "Hell Knight: can have 1 additional Goetic Power and has a Ranged Characteristic of +1 DICE.", ["SET-RANGED:1"])
ability("petty-noble", "Petty Noble", "envy", "Black Klismos of Envy. At the start of each Turn, before anyone Activates, place 1 SIN MARKER next to the friendly Hell Knight with the fewest (you choose among ties). With 2 or more Hell Knights, the Glorious Deed Petty Noble is added to the scenario's deeds: a 6th SIN MARKER is placed next to a friendly Hell Knight.", [], True)
ability("starving-elite", "Indolent Elite", "gluttony", "ELITE model of a Hungering Throne of Gluttony: BLOCK Keyword, and a Charge Bonus of D3\" instead of D6\" (the smaller bonus is not simulated).", ["KEYWORD:BLOCK"])
ability("sin-eater-glutton", "Hungering Throne Sin Eater", "gluttony", "Sin Eater in a Hungering Throne of Gluttony warband: costs 140 ducats instead of 6 Glory, replaces MERCENARY with THE COURT, ELITE and LIMITED POTENTIAL, can have up to 1 Goetic Power, all its Battlekit is INNATE and it cannot buy more.", ["KEYWORD:ELITE", "KEYWORD:THE COURT", "KEYWORD:LIMITED POTENTIAL"])
ability("warlock-of-greed", "Golden Seat Warlock", "greed", "Goetic Warlock in a Golden Seat of Greed warband: the first costs 100 ducats instead of its Glory price, replaces MERCENARY with THE COURT, ELITE and LIMITED POTENTIAL, can have up to 1 additional Goetic Power, all its Battlekit is INNATE and it cannot buy more. (The simulator gives these Keywords to every Warlock, the price applies to the first.)", ["KEYWORD:ELITE", "KEYWORD:THE COURT", "KEYWORD:LIMITED POTENTIAL"])

# Desecrated Saint auras: each replaces Aura of Sin
def aura(id, name, sin, t, tags=(), unmodeled=False):
    ability(id, name, sin, t, ["DROP:aura-of-sin"] + list(tags), unmodeled)
aura("oppressive-brilliance", "Oppressive Brilliance", "pride", "Replaces Aura of Sin. When this Desecrated Saint's Activation ends, place 1 BLOOD MARKER next to each enemy model within 8\" of it.")
aura("amass-wealth", "Amass Wealth", "greed", "Replaces Aura of Sin. Enemy models within 8\" of the Desecrated Saint treat the Weregild Threshold as half its value. In addition, place 1 BLESSING MARKER next to a friendly model with at least 3 BLOOD, BLESSING, INFECTION or SIN MARKERS (any mix) that Activates within 8\" of the Saint. A friendly model that Activates within 1\" of the Saint resolves this before the Saint's Totemic.")
aura("penetrating-gaze", "Penetrating Gaze", "lust", "Replaces Aura of Sin. The Desecrated Saint has the FLYING Keyword, Armour 2 and Movement 8\"/Flying. Enemy models within 4\" of it cannot add -INJURY MODIFIERS to their Injury Rolls, unless the modifier comes from IMPERVIOUS Battlekit or the model itself is IMPERVIOUS.", ["KEYWORD:FLYING", "SET-MOVE:8", "SET-ARMOUR:2"])
aura("maw-of-comparison", "Maw of Comparison", "envy", "Replaces Aura of Sin. For enemy models within 6\" of the Desecrated Saint: they cannot pick as a charge target an enemy that is within 1\" of another friendly model of that target, they do not treat such enemies as interposing models when charging, and their charge moves do not draw free strikes from such enemies. (Only the charge-target restriction is simulated.)", [], True)
aura("leeching-presence", "Leeching Presence", "gluttony", "Replaces Aura of Sin. While the Desecrated Saint touches a terrain piece up to 8\" by 8\", enemy models touching the same piece get -1 DICE on Success Rolls. The Saint also has the Seek Exploration Skill, even though it is not ELITE.", [], True)
aura("seething-heat", "Seething Heat", "wrath", "Replaces Aura of Sin. Add +1 DICE to Melee Attacks and to the Risky Success Roll of a Dash for friendly models within 8\" of the Desecrated Saint (the Saint included).")
aura("soporific-smog", "Soporific Smog", "sloth", "Replaces Aura of Sin. Enemy models within 8\" of the Desecrated Saint treat Minor Hit results as Down results, including models that normally treat Down as a Minor Hit (Machine Armour).")

text("hellfire-spit", "Hellfire Spit", "Iron Curule of Wrath Pit Locust option, 10 ducats. Hellfire Spit ACTION: a Pit Locust with 2 or more SIN MARKERS can make a Ranged Attack with Range 4\" and the ASSAULT and FIRE Keywords. In a Wrath warband the Locusts' Insectile Stingers have FIRE instead of SHRAPNEL.")
for id, t in (("craven-vassalage-leviathan", "Hell Knight, 5 Glory, 1 per warband, INNATE. Pledged to Leviathan: the model has Beacon of Corruption (1 SIN MARKER whenever it Activates). It also gets a 50mm base, FLYING and Movement 6\"/Flying."),
              ("craven-vassalage-moloch", "Hell Knight, 5 Glory, 1 per warband, INNATE. Pledged to Moloch: the model knows Burning Inferno (not counted against its Goetic Powers). It also gets a 50mm base, FLYING and Movement 6\"/Flying.")):
    text(id, R[id]["name"], t)


# October Rules Review corrections to the general Court rules (not Sin-specific)
text("left-hand-path", "Left-Hand Path (Spell, cost 2)", "Spell, Cost 2 SIN MARKERS. Hunter of the Left-Hand Path only. Cast it when the Hunter takes a Move or Dash ACTION: interrupt its move, remove it from the battlefield and redeploy it in contact with a terrain piece within 24\" and more than 1\" from any enemy model, then carry on with the move as normal. It can be cast more than once in a single ACTION (pay the cost each time).")
text("shadow-walker", "Shadow-walker (Spell, cost 2)", "Spell, Cost 2 SIN MARKERS. Hunter of the Left-Hand Path only. Cast it before the Hunter takes a Retreat ACTION: enemy models cannot make free strikes against it.")
text("glory-lost", "Glory Lost", "Add +1 DICE to Melee Attacks made by a Yoke Fiend if there are 3 or more SIN MARKERS next to any number of friendly Yoke Fiends on the battlefield.")
text("goaded-forth", "Goaded Forth", "Add +1 DICE to the Risky Success Rolls for a Wretched of the Court that is taking a Dash ACTION if there is a friendly Yoke Fiend within 8\" and in Line of Sight.")
if "raining-blood" in TXT: TXT["raining-blood"]["text"] = TXT["raining-blood"]["text"].replace("ELITE only.", "ELITE only, Limit 3 per warband.")

rules["items"] = list(R.values()); weapons["items"] = list(W.values())
save("rules.json", rules); save("weapons.json", weapons); save("rule-info.json", rinfo); save("item-info.json", iinfo)
print("court-sins: rules", len(R), "weapons", len(W), "texts", len(TXT), "items", len(ITEM))
