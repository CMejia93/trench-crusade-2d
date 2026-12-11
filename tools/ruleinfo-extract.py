#!/usr/bin/env python3
"""Build engine/src/main/resources/data/v1.1/rule-info.json: the rules text of every ability, spell and power in rules.json,
taken from the Warbands of Trench Crusade text dump (Goetic Power List entries and '* Name: text' ability bullets).
Usage: ruleinfo-extract.py <warbands.txt> <rules.json> <out.json> [extras.json]"""
import json, re, sys
txt = open(sys.argv[1], encoding='utf-8').read().split('\n')
rules = json.load(open(sys.argv[2]))['items']
rules = rules if isinstance(rules, dict) else {r['id']: r for r in rules}
SIDE = {"Warband","Creation","Special","Rules","Armoury","Tables","Battlekit","Goetic Power","List","Troops Warband","Entries","Starting a",
        "Warband Creation","New Antioch","Trench Pilgrims","Iron Sultanate","Heretic Legions","Black Grail","Mercenaries","Keywords","The Court","Elite Warband","Troops","Entries","MF"}
foot = re.compile(r'^\d+ .*Trench Crusade\s*$|^.*Trench Crusade\s+\d+\s*$')
def norm(s):
    s = re.sub(r'\(.*?\)', '', s).lower().replace('’', "'")
    return re.sub(r'[^a-z0-9]+', ' ', s).strip()
def clean(lines):
    out = []
    for l in lines:
        l = l.strip()
        if not l or l in SIDE or foot.match(l): continue
        out.append(l)
    return re.sub(r'(?<=[.!?”"])\s+[A-Z]{1,3}$', '', ' '.join(out))
found = {}   # normalized name -> text
# 1. Goetic power list entries: "Name | 15 | Spell (Cost 1-3) | ..."
hdr = re.compile(r"^([A-Z][A-Za-z'’\-\. ]+?)\s*\|\s*(?:\d+[^|]*\|\s*)?(Spell|Ability|Power)\b[^|]*(?:\|.*)?$")
sec = re.compile(r'^(\w+ )?(Warbands?|Warband)$|^Any Warband$|^ª.*Goetic')
i = 0
while i < len(txt):
    m = hdr.match(txt[i].strip())
    if m:
        name = m.group(1).strip(); j = i + 1; buf = []
        # a header whose restriction wraps to the next line
        if j < len(txt) and txt[j].strip() and txt[j].strip()[0].islower() or (j < len(txt) and txt[j].strip() in ('& Sorcerers only', 'Sorcerers only')):
            pass
        while j < len(txt) and not hdr.match(txt[j].strip()) and not sec.match(txt[j].strip()) and not re.match(r'^(Wrath|Envy|Lust|Pride|Sloth|Gluttony|Greed) Warbands', txt[j].strip()):
            buf.append(txt[j]); j += 1
        found.setdefault(norm(name), clean(buf)); i = j
    else: i += 1
# 2. "* Name: text" ability bullets
bul = re.compile(r'^\*\s*([A-Z][^:]{2,60}):\s*(.*)$')
i = 0
while i < len(txt):
    m = bul.match(txt[i].strip())
    if m:
        name = m.group(1); buf = [m.group(2)]; j = i + 1
        while j < len(txt) and txt[j].strip() and not txt[j].strip().startswith('*') and not hdr.match(txt[j].strip()) and not foot.match(txt[j].strip()) and txt[j].strip() not in SIDE:
            buf.append(txt[j]); j += 1
        found.setdefault(norm(name), clean(buf)); i = j
    else: i += 1
out = {}; missing = []
for rid, r in rules.items():
    if not ({'ABILITY', 'POWER', 'SPELL'} & set(r.get('tags', []))): continue
    n = norm(r['name'])
    t = found.get(n) or found.get(norm(rid.replace('-', ' ')))
    if t: out[rid] = {'name': re.sub(r'\s*\((?:Spell|Ability|Power)[^)]*\)', '', r['name']).strip(), 'text': t}
    else: missing.append(rid)
if len(sys.argv) > 4:
    for rid, v in json.load(open(sys.argv[4])).items(): out[rid] = v; missing = [m for m in missing if m != rid]
json.dump({'rulesVersion': '1.1', 'items': out}, open(sys.argv[3], 'w'), indent=1, ensure_ascii=False)
print(len(out), 'texts; missing:', missing)
