#!/usr/bin/env python3
"""Print chosen pages of a V1.1 book from its Markdown copy (see 01-conventions.md, "Source of truth").

  python3 tools/book.py court 37            # page 37 of the Court compendium
  python3 tools/book.py rulebook 54-56      # pages 54 to 56 of the Digital Rulebook
  python3 tools/book.py antioch -g "Machine Armour"   # page numbers and lines that match, no page text
  python3 tools/book.py --list              # the book files found

The book is chosen by any part of its file name (case-insensitive). The text folder is the
repo's rules/ folder (Markdown copies only, git-ignored): rules/ next to tools/ when it exists (on the PC), else its staged
copy /mnt/user-data/uploads/trench-crusade-sim/rules; pass --dir otherwise.
The text files are git-ignored: never commit them or copy them anywhere else in the repo.
"""
import glob, os, re, sys, argparse, signal
if hasattr(signal, "SIGPIPE"):  # not on Windows (BUILD-11)
    signal.signal(signal.SIGPIPE, signal.SIG_DFL)
else:  # Windows: print UTF-8 even when piped (the console default would garble the books' text)
    sys.stdout.reconfigure(encoding="utf-8")

ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
ap.add_argument('book', nargs='?'); ap.add_argument('pages', nargs='?')
ap.add_argument('-g', '--grep'); ap.add_argument('--list', action='store_true')
_local = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'rules')
ap.add_argument('--dir', default=_local if os.path.isdir(_local) else '/mnt/user-data/uploads/trench-crusade-sim/rules')
a = ap.parse_args()
books = sorted(f for f in glob.glob(os.path.join(a.dir, '*.md')) if not os.path.basename(f) in ('INDEX.md', 'README.md'))
if a.list or not a.book:
    print('\n'.join(books) or f'no book files in {a.dir} (stage the rules/ folder first)'); sys.exit()
hits = [f for f in books if a.book.lower() in os.path.basename(f).lower()]
if len(hits) != 1: sys.exit(f'"{a.book}" matches {len(hits)} books: ' + ', '.join(os.path.basename(h) for h in hits))
parts = re.split(r'\n=== PDF page (\d+) ===\n', open(hits[0], encoding='utf-8').read())
pages = {int(parts[i]): parts[i + 1] for i in range(1, len(parts), 2)}
if a.grep:
    rx = re.compile(a.grep, re.I)
    for n, t in pages.items():
        for l in t.split('\n'):
            if rx.search(l): print(f'p.{n}: {l.strip()[:160]}')
    sys.exit()
if not a.pages: sys.exit(f'{os.path.basename(hits[0])}: pages 1-{max(pages)}; give a page or a range')
lo, _, hi = a.pages.partition('-')
for n in range(int(lo), int(hi or lo) + 1):
    print(f'=== PDF page {n} ===\n{pages.get(n, "(no such page)").strip()}\n')
