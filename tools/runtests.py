#!/usr/bin/env python3
"""Quiet test runner: runs Gradle, keeps the full output in build/test-run.log, prints almost nothing.

  python tools/runtests.py --quick                       # the tests for what changed (quicktest.py picks them)
  python tools/runtests.py :engine:test --tests '*EnvyTest'
  python tools/runtests.py :app:testAndroidHostTest
  python tools/runtests.py --summarize engine/build/test-results   # CI: no Gradle, summarize existing results (all of them, whatever their age)

It queues by itself (BUILD-44): one Gradle build at a time on the PC, over every worktree, first come first served. When it has to
wait it says for whom, once; it also waits for a Gradle started without it. --no-wait exits with that message instead.

Prints one line when all pass ("1,787 passed, 0 failed, 3 skipped, 212 s, waited 0 s"), or, for each failing test,
its name, file:line and the first lines of the error; a build failure prints its first error lines.
Only results written by this run are counted. Exit code is Gradle's. No window is opened; run it
in the shell you already have. Never paste build/test-run.log into a reply (docs/05-code-conventions.md).
"""
import glob, json, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOG = os.path.join(ROOT, "build", "test-run.log")
LINES = 4
POLL = 5   # seconds between looks at the queue
if hasattr(sys.stdout, "reconfigure"): sys.stdout.reconfigure(encoding="utf-8")


def lock_dir():
    """The git folder every worktree shares."""
    out = subprocess.run(["git", "rev-parse", "--git-common-dir"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
    return os.path.abspath(os.path.join(ROOT, out or ".git"))


def started(pid):
    """When the process started (0 where the system does not say), or None if it is gone."""
    if os.name == "nt":   # not os.kill(pid, 0): on Windows signal 0 is Ctrl+C
        import ctypes
        from ctypes import wintypes
        k = ctypes.WinDLL("kernel32", use_last_error=True)
        k.OpenProcess.restype = wintypes.HANDLE
        k.GetExitCodeProcess.argtypes = [wintypes.HANDLE, ctypes.c_void_p]
        k.GetProcessTimes.argtypes = [wintypes.HANDLE] + [ctypes.c_void_p] * 4
        k.CloseHandle.argtypes = [wintypes.HANDLE]
        h = k.OpenProcess(0x1000, False, pid)   # PROCESS_QUERY_LIMITED_INFORMATION
        if not h: return 0 if ctypes.get_last_error() == 5 else None   # 5: it is there, but not ours to ask
        try:
            code = wintypes.DWORD()
            if not k.GetExitCodeProcess(h, ctypes.byref(code)) or code.value != 259: return None   # 259: still running
            times = [wintypes.FILETIME() for _ in range(4)]
            if not k.GetProcessTimes(h, *[ctypes.byref(t) for t in times]): return 0
            return ((times[0].dwHighDateTime << 32) + times[0].dwLowDateTime) // 10_000_000
        finally: k.CloseHandle(h)
    try: os.kill(pid, 0)
    except ProcessLookupError: return None
    except PermissionError: pass
    return 0


def owner(path):
    """The live run that a lock or ticket file names, or None: no file, or its process is gone."""
    try:
        with open(path, encoding="utf-8") as f: who = json.load(f)
        now = started(who["pid"])
    except FileNotFoundError: return None
    except (OSError, ValueError, KeyError, TypeError):   # being written, or broken: broken for 30 s means dead
        try:
            fresh = time.time() - os.path.getmtime(path) < 30
        except OSError: return None
        return {"pid": 0, "folder": "?", "since": "?"} if fresh else None
    if now is None: return None
    born = who.get("born")
    return who if not now or not born or abs(now - born) <= 2 else None   # another start time: the process id was reused


def other_gradle():
    """Whether a Gradle client runs that did not come through this script (java with gradle-wrapper in its command line)."""
    if os.name != "nt": cmd = ["pgrep", "-f", "java.*gradle-wrapper"]
    else: cmd = ["powershell", "-NoProfile", "-Command", "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | "
                 "Where-Object { $_.CommandLine -like '*gradle-wrapper*' } | ForEach-Object { $_.ProcessId }"]
    try: return bool(subprocess.run(cmd, capture_output=True, text=True, timeout=60).stdout.strip())
    except (OSError, subprocess.TimeoutExpired): return False


def remove(path):
    try: os.remove(path)
    except OSError: pass


class Slot:
    """The PC's one build slot: `with Slot(wait) as s` holds it; s.waited is the seconds spent in the queue."""
    def __init__(self, wait=True):
        self.wait, self.waited = wait, 0

    def __enter__(self):
        base = lock_dir()
        self.lock = os.path.join(base, "runtests.lock")
        queue = os.path.join(base, "runtests-queue")
        os.makedirs(queue, exist_ok=True)
        me = {"pid": os.getpid(), "born": started(os.getpid()), "folder": ROOT, "since": time.strftime("%H:%M")}
        self.ticket = os.path.join(queue, f"{time.time_ns():020d}-{os.getpid()}")
        with open(self.ticket, "w", encoding="utf-8") as f: json.dump(me, f)
        mine, begin, told = os.path.basename(self.ticket), time.time(), False
        try:
            while True:
                ahead = None
                for name in sorted(os.listdir(queue)):
                    if name >= mine or ahead: break
                    ahead = owner(os.path.join(queue, name))
                    if not ahead: remove(os.path.join(queue, name))
                busy = owner(self.lock)
                if not busy: busy = ahead
                if not busy and other_gradle(): busy = {"pid": 0}
                if not busy:
                    remove(self.lock)   # a dead one; only the head of the queue gets here
                    try:
                        with open(self.lock, "x", encoding="utf-8") as f: json.dump(me, f)
                        break
                    except FileExistsError: continue
                who = (f"process {busy['pid']} in {busy['folder']}, since {busy['since']}" if busy["pid"]
                       else "a Gradle started without this script")
                if not self.wait: sys.exit(f"build slot taken: {who} (--no-wait)")
                if not told: print(f"waiting for the build slot: {who}", flush=True)
                told = True
                time.sleep(POLL)
        except BaseException:
            remove(self.ticket); raise
        self.waited = int(time.time() - begin)
        return self

    def __exit__(self, *exc):
        remove(self.lock); remove(self.ticket)


def gradle_exe():
    return [os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")]


def gradle_args(argv):
    if argv and argv[0] == "--quick":
        out = subprocess.run([sys.executable, os.path.join(ROOT, "tools", "quicktest.py")] + argv[1:],
                             cwd=ROOT, capture_output=True, text=True, encoding="utf-8").stdout
        lines = [l for l in out.splitlines() if l.strip()]
        for l in lines:
            if l.startswith("note:") and ("also run" in l or "focus" in l or "untested?" in l or "for Windows" in l): print(l, flush=True)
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
    argv = [a for a in sys.argv[1:] if a != "--no-wait"]
    slot = Slot(wait="--no-wait" not in sys.argv[1:])
    if "--remap" in argv:   # quicktest.py runs Gradle itself then: the slot first
        with slot: return run(gradle_args(argv), slot)
    args = gradle_args(argv)
    if args is None: return 0
    if not args: sys.exit(__doc__)
    with slot: return run(args, slot)


def run(args, slot):
    if args is None: return 0
    os.makedirs(os.path.dirname(LOG), exist_ok=True)
    start = time.time()
    with open(LOG, "w", encoding="utf-8") as out:
        code = subprocess.run([*gradle_exe(), *args, "--console=plain", "--continue"], cwd=ROOT,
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
            print(f"BUILD FAILED, no tests ran, waited {slot.waited} s" + ("\n" + "\n".join(l[:220] for l in errs) if errs else ""))
        else:
            print(f"no test results written (tasks up to date or no tests matched), waited {slot.waited} s")
    else:
        ok = tot - fail - skip
        print(f"{ok:,} passed, {fail:,} failed" + (f", {skip:,} skipped" if skip else "") + f", {secs} s, waited {slot.waited} s")
    if code and files and not fail:
        print(f"gradle exit {code} with no failing test; see build/test-run.log")
    return code


if __name__ == "__main__":
    sys.exit(main())
