#!/usr/bin/env python3
"""Look up game data without opening the big JSON files.

  python3 tools/data.py fear tough              # every entry with these ids, in every data file
  python3 tools/data.py yuzbasi --full          # same, without shortening long texts
  python3 tools/data.py --tag ARMOURY:COURT     # ids carrying a tag (prefix match: --tag REQ: lists all REQ tags)
  python3 tools/data.py --find "insectile"      # ids whose id, name or text contains this (case-insensitive)
  python3 tools/data.py --variant pride         # one faction or variant block from faction-rules.json

Each hit shows file:line (the line of its "id" or key) so an edit script or sed can go straight there.
Read-only: edit the JSON with a script as 01-conventions.md says.
"""
import json, os, re, sys, argparse, signal
if hasattr(signal, "SIGPIPE"):  # not on Windows (BUILD-11)
    signal.signal(signal.SIGPIPE, signal.SIG_DFL)
else:  # Windows: print UTF-8 even when piped (the console default would garble the books' text)
    sys.stdout.reconfigure(encoding="utf-8")

D = 'engine/src/main/resources/data/v1.1'
LISTS = ['models.json', 'weapons.json', 'rules.json']
MAPS = ['model-info.json', 'rule-info.json', 'item-info.json']

def load(f):
    path = os.path.join(D, f)
    text = open(path, encoding='utf-8').read()
    return json.loads(text), text.split('\n')

def line_of(lines, pat):
    for i, l in enumerate(lines, 1):
        if pat in l: return i
    return 0

def short(x, full, n=160):
    s = json.dumps(x, ensure_ascii=False)
    return s if full or len(s) <= n else s[:n] + ' …'

ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
ap.add_argument('ids', nargs='*')
ap.add_argument('--tag'); ap.add_argument('--find'); ap.add_argument('--variant')
ap.add_argument('--full', action='store_true')
a = ap.parse_args()
if not (a.ids or a.tag or a.find or a.variant): ap.print_help(); sys.exit()

data = {f: load(f) for f in LISTS + MAPS + ['faction-rules.json']}

for want in a.ids:
    print(f'# {want}')
    found = False
    for f in LISTS:
        d, lines = data[f]
        for e in d['items']:
            if e.get('id') == want:
                found = True
                print(f'{f}:{line_of(lines, f"\"id\": \"{want}\"")}  ' + short(e, a.full, 400))
    for f in MAPS:
        d, lines = data[f]
        if want in d['items']:
            found = True
            print(f'{f}:{line_of(lines, f"\"{want}\":")}  ' + short(d['items'][want], a.full))
    if not found: print('  (no entry with this id)')

if a.tag:
    for f in LISTS:
        d, lines = data[f]
        for e in d['items']:
            tags = [t for t in e.get('tags', []) if t == a.tag or t.startswith(a.tag)]
            if tags:
                cost = e.get('cost', e.get('baseCost', ''))
                print(f'{f}:{line_of(lines, chr(34) + "id" + chr(34) + ": " + chr(34) + e["id"] + chr(34))}  {e["id"]}  ({e.get("name", "")}, {cost})  {" ".join(tags)}')

if a.find:
    rx = re.compile(re.escape(a.find), re.I)
    for f in LISTS:
        d, lines = data[f]
        for e in d['items']:
            s = json.dumps(e, ensure_ascii=False)
            if rx.search(s): print(f'{f}  {e["id"]}  ({e.get("name", "")})')
    for f in MAPS:
        d, _ = data[f]
        for k, v in d['items'].items():
            s = k + ' ' + json.dumps(v, ensure_ascii=False)
            m = rx.search(s)
            if m: print(f'{f}  {k}  …{s[max(0, m.start() - 50):m.end() + 50]}…')
    d, _ = data['faction-rules.json']
    for sect in ('factions', 'variants'):
        for k, v in d[sect].items():
            if rx.search(json.dumps(v, ensure_ascii=False)): print(f'faction-rules.json  {sect}.{k}')

if a.variant:
    d, lines = data['faction-rules.json']
    for sect in ('factions', 'variants'):
        for k, v in d[sect].items():
            if a.variant.lower() in k.lower():
                print(f'faction-rules.json:{line_of(lines, f"\"{k}\":")}  {sect}.{k}')
                print(json.dumps(v, ensure_ascii=False, indent=1) if a.full else short(v, False, 1500))
