#!/usr/bin/env python3
"""Quiet test runner: runs Gradle, keeps the full output in build/test-run.log, prints almost nothing.

  python tools/runtests.py --quick                       # the tests for what changed (quicktest.py picks them)
  python tools/runtests.py :engine:test --tests '*EnvyTest'
  python tools/runtests.py :app:testAndroidHostTest
  python tools/runtests.py --summarize engine/build/test-results   # CI: no Gradle, summarize existing results (all of them, whatever their age)

Prints one line when all pass ("1,787 passed, 0 failed, 3 skipped, 212 s"), or, for each failing test,
its name, file:line and the first lines of the error; a build failure prints its first error lines.
Only results written by this run are counted. Exit code is Gradle's. No window is opened; run it
in the shell you already have. Never paste build/test-run.log into a reply (docs/05-code-conventions.md).
"""
import glob, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOG = os.path.join(ROOT, "build", "test-run.log")
LINES = 4
if hasattr(sys.stdout, "reconfigure"): sys.stdout.reconfigure(encoding="utf-8")


def gradle_args(argv):
    if argv and argv[0] == "--quick":
        out = subprocess.run([sys.executable, os.path.join(ROOT, "tools", "quicktest.py")] + argv[1:],
                             cwd=ROOT, capture_output=True, text=True, encoding="utf-8").stdout
        lines = [l for l in out.splitlines() if l.strip()]
        for l in lines:
            if l.startswith("note:") and ("also run" in l or "focus" in l or "untested?" in l): print(l, flush=True)
        if any("no engine tests needed" in l for l in lines):
            print("no engine tests needed"); return None
        cmd = next((l for l in reversed(lines) if l.startswith("gradlew")), None)
        if not cmd: sys.exit("quicktest.py gave no command:\n" + out[-600:])
        import shlex
        return shlex.split(cmd, posix=True)[1:]
    return argv


def summarize(dirs):
    """The same one line / failing tests as a local run, from results already on disk (used by the CI workflows)."""
    files = [f for d in dirs for f in glob.glob(os.path.join(d, "**", "TEST-*.xml"), recursive=True)]
    if not files:
        print("no test results written"); return 1
    tot = fail = skip = 0
    fails = []
    for f in files:
        r = ET.parse(f).getroot()
        tot += int(r.get("tests", 0)); skip += int(r.get("skipped", 0))
        for tc in r.iter("testcase"):
            for kind in ("failure", "error"):
                x = tc.find(kind)
                if x is None: continue
                fail += 1
                text = (x.get("message") or "") + "\n" + (x.text or "")
                short = tc.get("classname", "").rsplit(".", 1)[-1]
                body = "\n".join("    " + l[:200] for l in text.strip().splitlines()[:LINES])
                fails.append(f"FAIL {short} > {tc.get('name')}\n" + body)
    if fails: print("\n".join(fails))
    print(f"{tot - fail - skip:,} passed, {fail:,} failed" + (f", {skip:,} skipped" if skip else ""))
    return 1 if fail else 0


def main():
    if sys.argv[1:2] == ["--summarize"]:
        return summarize(sys.argv[2:] or [os.path.join(ROOT, "engine", "build", "test-results")])
    args = gradle_args(sys.argv[1:])
    if args is None: return 0
    if not args: sys.exit(__doc__)
    exe = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
    os.makedirs(os.path.dirname(LOG), exist_ok=True)
    start = time.time()
    with open(LOG, "w", encoding="utf-8") as out:
        code = subprocess.run([exe, *args, "--console=plain", "--continue"], cwd=ROOT,
                              stdout=out, stderr=subprocess.STDOUT).returncode
    secs = int(time.time() - start)
    files = [f for f in glob.glob(os.path.join(ROOT, "*", "build", "test-results", "**", "TEST-*.xml"), recursive=True)
             if os.path.getmtime(f) >= start - 2]
    tot = fail = skip = 0
    fails = []
    for f in files:
        r = ET.parse(f).getroot()
        tot += int(r.get("tests", 0)); skip += int(r.get("skipped", 0))
        for tc in r.iter("testcase"):
            for kind in ("failure", "error"):
                x = tc.find(kind)
                if x is None: continue
                fail += 1
                text = (x.get("message") or "") + "\n" + (x.text or "")
                short = tc.get("classname", "").rsplit(".", 1)[-1]
                at = re.search(r"\(%s\.kt:\d+\)" % re.escape(short), text)
                body = "\n".join("    " + l[:200] for l in text.strip().splitlines()[:LINES])
                fails.append(f"FAIL {short} > {tc.get('name')}" + (f" {at.group(0)}" if at else "") + "\n" + body)
    if fails: print("\n".join(fails))
    if not files:
        if code:  # build failed before any test ran
            text = open(LOG, encoding="utf-8", errors="replace").read().splitlines()
            errs = []
            for i, l in enumerate(text):
                if l.startswith("e: ") or "error:" in l: errs.append(l)
                elif "What went wrong" in l: errs += text[i + 1:i + 3]
            errs = errs[:8]
            print("BUILD FAILED, no tests ran" + ("\n" + "\n".join(l[:220] for l in errs) if errs else ""))
        else:
            print("no test results written (tasks up to date or no tests matched)")
    else:
        ok = tot - fail - skip
        print(f"{ok:,} passed, {fail:,} failed" + (f", {skip:,} skipped" if skip else "") + f", {secs} s")
    if code and files and not fail:
        print(f"gradle exit {code} with no failing test; see build/test-run.log")
    return code


if __name__ == "__main__":
    sys.exit(main())
