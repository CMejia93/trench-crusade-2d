#!/usr/bin/env python3
"""Map of Kotlin declarations with line ranges, so you read only the part you need.

  python3 tools/codemap.py engine/src/main/kotlin/tc/engine/sim/GameState.kt
  python3 tools/codemap.py GameState.kt -g charge        # only names/signatures matching 'charge'
  python3 tools/codemap.py engine/src/main --files       # files with line counts only
  python3 tools/codemap.py app/src/main -d 1             # top-level and class-level only
  python3 tools/codemap.py Roster.kt --vars              # include properties (val/var)

Each line: start-end  kind  signature. Then read a range with
  sed -n 'START,ENDp' FILE        (or the Read tool with offset/limit)
A file name without a path is looked up anywhere under engine/ and app/.
"""
import os, re, sys, argparse, signal
if hasattr(signal, "SIGPIPE"):  # not on Windows (BUILD-11)
    signal.signal(signal.SIGPIPE, signal.SIG_DFL)
else:  # Windows: print UTF-8 even when piped (the console default would garble the books' text)
    sys.stdout.reconfigure(encoding="utf-8")

DECL = re.compile(r'^(\s*)(?:@\w+(?:\([^)]*\))?\s+)*(?:(?:private|internal|public|protected|override|inline|data|sealed|enum|abstract|open|suspend|tailrec|operator|infix|const|lateinit|companion|inner|value|annotation|actual|expect)\s+)*(class|object|interface|fun|val|var|typealias)\b(.*)')

def kt_files(paths):
    for p in paths:
        if os.path.isdir(p):
            for root, _, fs in os.walk(p):
                if '/build' in root: continue
                for f in sorted(fs):
                    if f.endswith('.kt'): yield os.path.join(root, f)
        elif os.path.exists(p):
            yield p
        else:
            hits = [os.path.join(r, f) for top in ('engine', 'app') for r, _, fs in os.walk(top) if '/build' not in r for f in fs if f == p]
            if not hits: sys.exit(f'not found: {p}')
            yield from hits

def decls(path):
    lines = open(path, encoding='utf-8').read().split('\n')
    out, in_block = [], False
    for i, l in enumerate(lines, 1):
        s = l.strip()
        if in_block:
            if '*/' in s: in_block = False
            continue
        if s.startswith('/*') and '*/' not in s: in_block = True; continue
        m = DECL.match(l)
        if not m: continue
        indent = len(m.group(1).expandtabs(4)) // 4
        kind = m.group(2)
        if kind in ('val', 'var') and indent > 1: continue   # skip locals
        if kind == 'fun' and indent > 2: continue             # skip local functions
        out.append([i, indent, kind, s[:130]])
    # end line = line before the next declaration at the same or a lower depth
    for n, d in enumerate(out):
        end = len(lines)
        for e in out[n + 1:]:
            if e[1] <= d[1]: end = e[0] - 1; break
        while end > d[0] and not lines[end - 1].strip(): end -= 1
        d.append(end)
    return out, len(lines)

ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
ap.add_argument('paths', nargs='*', default=['engine/src/main', 'app/src/main'])
ap.add_argument('-g', '--grep', help='only declarations whose line matches this (case-insensitive regex)')
ap.add_argument('-d', '--depth', type=int, default=2, help='max nesting depth to show (0 = top level only)')
ap.add_argument('--files', action='store_true', help='list files with line counts only')
ap.add_argument('--vars', action='store_true', help='also list properties (val/var)')
a = ap.parse_args()
rx = re.compile(a.grep, re.I) if a.grep else None
for f in kt_files(a.paths):
    ds, n = decls(f)
    if a.files: print(f'{n:6d}  {f}'); continue
    ds = [d for d in ds if d[1] <= a.depth and (a.vars or d[2] not in ('val', 'var')) and (not rx or rx.search(d[3]))]
    if not ds: continue
    print(f'## {f}  ({n} lines)')
    for start, ind, kind, sig, end in ds:
        print(f'{start:6d}-{end:<6d}{"  " * ind}{sig}')
