#!/usr/bin/env python3
"""Extract each model's Abilities text from the Warbands of Trench Crusade text dump into engine/src/main/resources/data/v1.1/model-info.json.
Usage: modelinfo-extract.py <warbands.txt> <models.json> <out.json>"""
import json, re, sys
txt = open(sys.argv[1], encoding='utf-8').read().split('\n')
models = json.load(open(sys.argv[2]))['items']
def norm(s):
    s = re.sub(r'\(.*?\)', '', s).lower()
    s = re.sub(r'[^a-z ]', ' ', s)
    s = re.sub(r'ies\b', 'y', s); s = re.sub(r'men\b', 'man', s)
    return ' '.join(w[:-1] if w.endswith('s') and len(w) > 3 else w for w in s.split())
sections = []  # (header, abilities-lines)
hdr = re.compile(r'^(?:\d-\d\s+|\d\s+)?(.+?)\s*-\s*Cost:')
i = 0
while i < len(txt):
    m = hdr.match(txt[i])
    if m:
        j = i + 1; ab = None; buf = []
        while j < len(txt) and not hdr.match(txt[j]) and j < i + 80:
            l = txt[j]
            if l.startswith('Abilities'):
                ab = []; l = l[len('Abilities'):].strip()
            if ab is not None:
                if l.startswith('Keywords'): break
                ab.append(l)
            j += 1
        sections.append((m.group(1).strip(), ab))
        i = j
    else: i += 1
def parse(ab):
    if not ab: return []
    s = '\n'.join(ab).strip()
    if s.lower().startswith('none'): return []
    parts = re.split(r'(?m)^\s*\*\s*', '\n' + s)
    out = []
    for p in parts:
        p = ' '.join(p.split())
        if not p: continue
        if ':' in p[:60]: name, text = p.split(':', 1)
        elif ' ACTION' in p[:60]: k = p.index(' ACTION') + 7; name, text = p[:k], p[k:]
        else: name, text = p, ''
        name = name.strip(); text = text.strip()
        if out and (len(name.split()) > 6 or ':' not in p[:60] and ' ACTION' not in p[:60]):
            out[-1]['text'] += ' ' + p; continue
        out.append({'name': name, 'text': text})
    return out
ALIASES = {'dervish': 'janissary', 'janissary-faris': 'janissary', 'janissary-officer': 'janissary', 'silahdar': 'yuzbasi', 'master-assassin': 'sultanate-assassin'}
res = {}; miss = []
for m in models:
    n = norm(m['name'])
    if m['id'] in ALIASES: n = norm(next(x['name'] for x in models if x['id'] == ALIASES[m['id']]))
    best = None
    for h, ab in sections:
        hn = norm(h)
        if hn == n or hn.startswith(n) or n.startswith(hn): best = (h, ab); break
    if best is None: miss.append(m['id']); continue
    res[m['id']] = parse(best[1])
json.dump({'rulesVersion': '1.1', 'items': res}, open(sys.argv[3], 'w'), indent=1, ensure_ascii=False)
print('matched', len(res), 'missing', miss)
