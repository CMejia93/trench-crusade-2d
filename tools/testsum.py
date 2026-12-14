#!/usr/bin/env python3
"""Short summary of Gradle test results, instead of reading the console output.

  python3 tools/testsum.py                 # engine/build/test-results (test and testAll)
  python3 tools/testsum.py --slowest 5     # also the 5 slowest test classes
  python3 tools/testsum.py some/dir        # another results folder

Prints the totals and, for each failure, the test name, the file:line in the test source when the
stack trace has one, and the first lines of the message. Results are the XML files Gradle writes;
they are kept from the last run, so check the time it prints.
"""
import glob, os, re, sys, time, argparse, signal
if hasattr(signal, "SIGPIPE"):  # not on Windows (BUILD-11)
    signal.signal(signal.SIGPIPE, signal.SIG_DFL)
else:  # Windows: print UTF-8 even when piped (the console default would garble the books' text)
    sys.stdout.reconfigure(encoding="utf-8")
import xml.etree.ElementTree as ET

ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
ap.add_argument('dirs', nargs='*', default=['engine/build/test-results'])
ap.add_argument('--slowest', type=int, default=0)
ap.add_argument('--lines', type=int, default=4, help='message lines per failure')
a = ap.parse_args()

files = [f for d in a.dirs for f in glob.glob(os.path.join(d, '**', 'TEST-*.xml'), recursive=True)]
if not files: sys.exit('no test results found (has a test task run?)')
newest = max(os.path.getmtime(f) for f in files)
tot = fail = err = skip = 0
fails, classes = [], []
for f in files:
    r = ET.parse(f).getroot()
    tot += int(r.get('tests', 0)); fail += int(r.get('failures', 0)); err += int(r.get('errors', 0)); skip += int(r.get('skipped', 0))
    classes.append((float(r.get('time', 0)), r.get('name'), os.path.basename(os.path.dirname(f))))
    for tc in r.iter('testcase'):
        for kind in ('failure', 'error'):
            x = tc.find(kind)
            if x is None: continue
            text = (x.get('message') or '') + '\n' + (x.text or '')
            short = tc.get('classname', '').rsplit('.', 1)[-1]
            at = re.search(r'\((%s\.kt:\d+)\)' % re.escape(short), text)
            msg = '\n'.join('      ' + l for l in text.strip().split('\n')[:a.lines])
            fails.append(f'  {kind.upper()}: {short} > {tc.get("name")}' + (f'  [{at.group(1)}]' if at else '') + '\n' + msg)
print(f'results from {time.strftime("%Y-%m-%d %H:%M", time.localtime(newest))}: {tot} tests, {fail} failed, {err} errors, {skip} skipped ({len(files)} classes)')
print('\n'.join(fails) if fails else 'no failures')
if a.slowest:
    print('slowest classes:')
    for t, n, task in sorted(classes, reverse=True)[:a.slowest]: print(f'  {t:7.1f}s  {n}  ({task})')
