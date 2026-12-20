#!/usr/bin/env python3
"""The engine tests for what changed (BUILD-12): use it while working and before delivering
(05-code-conventions.md, Essentials, Tests); CI runs the full quick suite for engine changes and the nightly run the slow classes.

  python tools/quicktest.py                 # changes against HEAD (working tree + untracked): print the Gradle command
  python tools/quicktest.py --run           # ... and run it (output in engine/build/quicktest.log, then testsum.py)
  python tools/quicktest.py --base main~3   # changes since another commit
  python tools/quicktest.py --commit SHA    # what a past commit's main-code change would have picked (checks the rules)
  python tools/quicktest.py --remap         # rebuild the coverage map (gradlew :engine:testMap, BUILD-18), then pick
  python tools/quicktest.py --no-map        # pick by today's rules without the map

Rules, first match wins:
  1. nothing under engine/, app/ or the build files changed: no engine tests needed.
  1b. the text catalogs (engine/src/main/resources/i18n/) changed and no English text was reworded (keys added or
     removed, Spanish changed): they add the text tests (BUILD-18 C1; I18N_TESTS), alone or to what the other files pick.
     A reworded English value can break any test that reads the English text, so that is rule 2, except a "ui." text:
     only the app asks for those (I18nKeysUsedTest fails if engine code does), so it stays here.
  2. a core or data file changed (the build files, gradle/, engine resources, data/GameData.kt, data/Defs.kt,
     sim/GameState.kt, dice/, rules/Resolver.kt): the full quick suite. With the coverage map, only the build files,
     gradle/ and the resources (no line coverage for them): the Kotlin core files go through the map (rule 3).
  2b. with a map that has the data reads (BUILD-19), a data JSON file (engine/src/main/resources/data/) is compared entry by
     entry (top-level ids) between the map's commit (and --base) and the working tree, or a commit's parent and the commit:
     the classes that read a changed, removed or added id, the classes that read the whole file, and the tests that open
     the data files themselves. A file the map's data reads lack, a file added or deleted, or a JSON that does not parse
     stays the full suite.
  3. with the coverage map (engine/build/testmap/map.json, BUILD-18): for each changed main Kotlin file, the lines its
     change touches at the map's commit (the hunks of git diff -U0; a pure insertion: the lines on each side) and the
     test classes that ran them. A file the map does not know, or a hunk of code (not only comments) on lines no test
     ran (a const, a new declaration), falls back to the names rule below for that file.
     Without the map: each changed test class itself; for each changed main (or test helper) file, the test classes
     that name one of its top-level declarations (names from codemap.py, found with git grep -w under
     engine/src/test); for a roster/ change also BuilderOptionsTest, WarbandRulesTest, ModelProfileTest.
     More than 40 classes: the full quick suite (without the map only: the map's picks are what really runs the change,
     and even 150 of them take less than the whole suite; BUILD-18 C4 measured it).
  An app/ change also prints the app compile command. A class tagged slow as a whole goes to :engine:testAll.
Read-only unless --run.
"""
import argparse, os, re, subprocess, sys, tempfile
if os.name == "nt":  # Windows: print UTF-8 even when piped
    sys.stdout.reconfigure(encoding="utf-8")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN, TEST = "engine/src/main/kotlin/tc/engine/", "engine/src/test/"
CORE = ("engine/build.gradle.kts", "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradle/",
        "engine/src/jvmMain/", "engine/src/wasmJsMain/", "engine/src/main/kotlin/tc/engine/platform/",   # BUILD-22: what every other file stands on
        "engine/src/main/resources/", "engine/src/test/resources/",
        MAIN + "data/GameData.kt", MAIN + "data/Defs.kt", MAIN + "sim/GameState.kt", MAIN + "dice/", MAIN + "rules/Resolver.kt")
MAP = "engine/build/testmap/map.json"
MAP_STALE = 30   # commits on main code since the map was built before --remap is asked for
ROSTER_ALWAYS = ["BuilderOptionsTest", "WarbandRulesTest", "ModelProfileTest"]
I18N = "engine/src/main/resources/i18n/"
DATA = "engine/src/main/resources/data/"
DATA_OPEN = "/data/v1.1/"   # BUILD-19: a test that opens a data file itself (not through GameData or the info objects) names this path
# BUILD-18 C1: the test classes that load the catalogs (git grep for tc.engine.i18n, Tr., Lang. and i18n/ under engine/src/test),
# and ModelProfileTest (every ability needs its info text)
I18N_TESTS = ["CardTextEsTest", "EngineEsSmokeTest", "I18nCatalogTest", "I18nKeysUsedTest", "NamesEsTest", "NamesShownTest",
              "TextFreeLogicTest", "TrTest", "ModelProfileTest"]
APP_TEXT_TESTS = "gradlew :app:testDebugUnitTest --tests tc.app.NoHardcodedUiTextTest --tests tc.app.LanguageTest"
MAX_CLASSES = 40
NAME = re.compile(r"\b(?:class|object|interface|fun|val|var|typealias)\s+(?:<[^>]*>\s*)?([\w.]+)")


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, encoding="utf-8", check=True).stdout


def changed_files(base, commit):
    if commit:
        return [f for f in git("diff-tree", "--no-commit-id", "--name-only", "-r", commit).split("\n") if f]
    files = [f for f in git("diff", "--name-only", base).split("\n") if f]
    files += [f for f in git("ls-files", "--others", "--exclude-standard", "--", "engine", "app").split("\n") if f]
    return sorted(set(files))


def read(path, rev):
    if rev:
        try: return git("show", f"{rev}:{path}")
        except subprocess.CalledProcessError: return None
    full = os.path.join(ROOT, path)
    return open(full, encoding="utf-8").read() if os.path.exists(full) else None


def top_level_names(path, rev):
    """Top-level declaration names of a Kotlin file, as codemap.py lists them (-d 0 --vars)."""
    text = read(path, rev)
    if text is None: return []
    with tempfile.NamedTemporaryFile("w", suffix=".kt", delete=False, encoding="utf-8") as t:
        t.write(text)
    try:
        out = subprocess.run([sys.executable, os.path.join(ROOT, "tools/codemap.py"), t.name, "-d", "0", "--vars"],
                             capture_output=True, text=True, encoding="utf-8").stdout
    finally:
        os.unlink(t.name)
    names = []
    for line in out.split("\n")[1:]:
        m = NAME.search(line)
        if m:
            n = m.group(1).split(".")[-1]   # fun GameState.endAct -> endAct
            if len(n) > 2 and n not in names: names.append(n)
    return names


def tests_naming(names, rev):
    """{test class: [names it mentions]} for test files under engine/src/test that name any of them."""
    hits = {}
    for i in range(0, len(names), 50):
        chunk = names[i:i + 50]
        args = ["grep", "-l", "-w"] + [x for n in chunk for x in ("-e", n)] + ([rev] if rev else []) + ["--", TEST + "kotlin"]
        r = subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
        for f in r.stdout.split("\n"):
            f = f.split(":", 1)[1] if rev and ":" in f else f
            if f.endswith("Test.kt"):
                text = read(f, rev) or ""
                hits.setdefault(f, [n for n in chunk if re.search(r"\b" + re.escape(n) + r"\b", text)])
    return hits


def test_file(cls, rev):
    if rev:
        hits = [f for f in git("ls-tree", "-r", "--name-only", rev, "--", TEST + "kotlin").split("\n") if f.endswith(f"/{cls}.kt")]
    else:
        hits = [os.path.relpath(os.path.join(d, f), ROOT).replace(os.sep, "/")
                for d, _, fs in os.walk(os.path.join(ROOT, TEST, "kotlin")) for f in fs if f == f"{cls}.kt"]
    return hits[0] if hits else None


def slow_kind(path, rev):
    text = read(path, rev) or ""
    slow = len(re.findall(r'Tag\("slow"\)', text))
    if not slow: return None
    head = re.split(r"\n(?:internal )?class ", text, maxsplit=1)[0]
    tests = len(re.findall(r"@(?:org\.junit\.jupiter\.api\.)?(?:Test|ParameterizedTest)\b", text))
    return "class" if re.search(r'Tag\("slow"\)', head) or slow >= tests else "some"


def english_reworded(base, rev):
    """Whether en.json changed the value of a key it had at `base`, the app's own "ui." texts aside (rev: the new side; None = the working tree)."""
    import json
    old, new = read(I18N + "en.json", base), read(I18N + "en.json", rev)
    if old is None or new is None: return old != new
    o, n = json.loads(old), json.loads(new)
    return any(k in n and n[k] != v for k, v in o.items() if not k.startswith("ui."))


def load_map():
    full = os.path.join(ROOT, MAP)
    if not os.path.exists(full): return None
    import json
    m = json.load(open(full, encoding="utf-8"))
    try: git("merge-base", "--is-ancestor", m["commit"], "HEAD")
    except subprocess.CalledProcessError: return None   # built on another branch or a rewritten commit
    m["lines"] = {path: [(a, b, [m["tests"][i] for i in ts]) for a, b, ts in ranges] for path, ranges in m["files"].items()}
    if "data" in m:   # BUILD-19: {data file: {entry id ("*": the whole file): [test classes]}}
        m["data"] = {f: {e: [m["tests"][i] for i in ts] for e, ts in ids.items()} for f, ids in m["data"].items()}
    return m


def entries(text):
    """{entry id: canonical JSON} of a data file: the keys of a top-level object of entries (rule-info's "items", faction-rules'
    "factions"), the "id" of each entry of a top-level list (models, weapons, rules, templates); any other top-level value
    under "#" + its key. Raises ValueError when the text is not JSON."""
    import json
    def canon(v): return json.dumps(v, sort_keys=True, ensure_ascii=False)
    out = {}
    for k, v in json.loads(text).items():
        if isinstance(v, dict) and v and all(isinstance(x, (dict, list)) for x in v.values()):
            for i, x in v.items(): out[i] = out.get(i, "") + canon(x)
        elif isinstance(v, list) and v and all(isinstance(x, dict) and isinstance(x.get("id"), str) for x in v):
            for x in v: out[x["id"]] = out.get(x["id"], "") + canon(x)
        else:
            out["#" + k] = canon(v)
    return out


def changed_entries(old, new):
    """The entry ids that differ between two data file texts (changed, removed or added); ids starting with "#" are not entries."""
    o, n = entries(old), entries(new)
    return {i for i in o.keys() | n.keys() if o.get(i) != n.get(i)}


def tests_opening_data(rev):
    """Test classes that open a data file themselves (their source names DATA_OPEN)."""
    r = subprocess.run(["git", "grep", "-l", "-F", DATA_OPEN, *([rev] if rev else []), "--", TEST + "kotlin"],
                       cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
    files = [f.split(":", 1)[1] if rev and ":" in f else f for f in r.stdout.split("\n") if f]
    return sorted({os.path.basename(f)[:-3] for f in files if f.endswith("Test.kt")})


def data_pick(f, m, rev, base):
    """({class: reason}, note) for one changed data JSON file, or (None, reason) when it must run the full suite (rule 2b)."""
    name = os.path.basename(f)
    reads = m.get("data", {}).get(name)
    if not reads: return None, f"{name}: the test map has no reads of it"
    new = read(f, rev)
    olds = [f"{rev}^"] if rev else list(dict.fromkeys([m["commit"], base]))
    ids = set()
    for o in olds:
        old = read(f, o)
        if old is None or new is None: return None, f"{name}: added or deleted"
        try: ids |= changed_entries(old, new)
        except ValueError: return None, f"{name}: not valid JSON"
    picked = {}
    if any(i.startswith("#") for i in ids):   # rulesVersion or another value outside the entries: whoever read the file
        for i, ts in sorted(reads.items()):
            for t in ts: picked.setdefault(t, f"reads {name} (a value outside its entries changed)")
    for i in sorted(ids):
        for t in reads.get(i, []): picked.setdefault(t, f"reads {name}:{i}")
    if ids:
        for t in reads.get("*", []): picked.setdefault(t, f"reads all of {name}")
        for t in tests_opening_data(rev): picked.setdefault(t, f"opens {name} itself")
    shown = sorted(i for i in ids if not i.startswith("#"))
    return picked, f"{name}: {len(shown)} entries changed{': ' + ', '.join(shown[:5]) if shown else ''}{' ...' if len(shown) > 5 else ''}"


HUNK = re.compile(r"^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")


def hunks(old, new, path):
    """[(old start, old count, new start, new count, changed text lines)] of git diff -U0 old [new] -- path (new None: the working tree)."""
    out = git("diff", "-U0", "--no-color", old, *([new] if new else []), "--", path)
    hs = []
    for line in out.split("\n"):
        m = HUNK.match(line)
        if m:
            hs.append([int(m.group(1)), int(m.group(2) or 1), int(m.group(3)), int(m.group(4) or 1), []])
        elif hs and line[:1] in "+-" and not line.startswith(("+++", "---")):
            hs[-1][4].append(line[1:])
    return hs


def old_lines(h):
    """The lines a hunk touches on its old side; a pure insertion touches the lines on each side of it."""
    a, c = h[0], h[1]
    return list(range(a, a + c)) if c else [a, a + 1]


def translate(lines, frm, to, path):
    """Line numbers of `path` at commit `frm` -> the same lines at commit `to` (a changed line: every line of its hunk at `to`)."""
    if frm == to or not lines: return lines
    hs = hunks(frm, to, path)
    res = set()
    for n in lines:
        delta, hit = 0, None
        for h in hs:
            a, c, b, d = h[0], h[1], h[2], h[3]
            end = a + c - 1 if c else a          # a pure insertion sits after line a
            if c and a <= n <= end: hit = range(b, b + max(d, 1)); break
            if n > end:   # git gives a pure deletion's new start as the line before it
                delta = (b + d - 1) - a if not c else (b + d) - (a + c) if d else (b + 1) - (a + c)
        res.update(hit if hit is not None else [n + delta])
    return sorted(res)


def code_only(h):
    return any(t.strip() and not t.strip().startswith(("//", "*", "/*")) for t in h[4])


def map_pick(f, m, rev, base):
    """({class: reason}, fallback) for one main Kotlin file: fallback True when the names rule must also run."""
    ranges = m["lines"].get(f)
    if ranges is None: return {}, True
    if rev:   # a past commit: its own hunks, moved to the map's commit
        hs = hunks(f"{rev}^", rev, f)
        moved = [(h, translate(old_lines(h), f"{rev}^", m["commit"], f)) for h in hs]
    else:
        moved = [(h, old_lines(h)) for h in hunks(m["commit"], None, f)]
    picked, fallback = {}, False
    base_name = os.path.basename(f)
    for h, ls in moved:
        hit = set()
        for n in ls:
            for a, b, ts in ranges:
                if a <= n <= b: hit.update(ts)
        if hit:
            for t in hit: picked.setdefault(t, f"runs {base_name}:{ls[0]}")
        elif code_only(h):
            fallback = True
    return picked, fallback


def pick(files, rev, base="HEAD", m=None):
    """Returns (mode, {class: reason}, notes): mode is 'none', 'full' or 'some'. `base`: the old side of the change;
    `m`: the coverage map (load_map) or None."""
    notes = []
    if any(f.startswith("app/") for f in files):
        notes.append("app/ changed: also run  gradlew :app:compileDebugKotlin")
    eng = [f for f in files if f.startswith(("engine/",) + CORE[:5])]
    if not eng:
        return "none", {}, notes
    text = [f for f in eng if f.startswith(I18N)]
    if text:
        if english_reworded(base, rev):
            notes.append("an English text was reworded: tests that read it can be anywhere")
        else:
            notes.append("text catalogs changed: also run  " + APP_TEXT_TESTS)
            eng = [f for f in eng if f not in text]
    by_data = {}
    if m and "data" in m:   # rule 2b (BUILD-19)
        for f in [f for f in eng if f.startswith(DATA) and f.endswith(".json")]:
            got, note = data_pick(f, m, rev, base)
            notes.append(note)
            if got is None: break   # it stays in eng: the full suite below
            for c, why in got.items(): by_data.setdefault(c, why)
            eng = [x for x in eng if x != f]
    core = [f for f in eng if f.startswith(CORE[:10] if m else CORE)]
    if core:
        return "full", {}, notes + [f"core or data file changed: {', '.join(core[:3])}{' ...' if len(core) > 3 else ''}"]
    picked = dict(by_data)
    def add(cls, why):
        picked.setdefault(cls, why)
    if text and not [f for f in text if f in eng]:
        for c in I18N_TESTS: add(c, "text catalog changed")
    for f in eng:
        if not f.endswith(".kt"): continue
        base = os.path.basename(f)[:-3]
        if f.startswith(TEST) and base.endswith("Test"):
            if read(f, rev) is not None: add(base, "changed test")
            continue
        if f.startswith(MAIN) and "/roster/" in f:
            for c in ROSTER_ALWAYS: add(c, "roster/ changed")
        if m and f.startswith(MAIN):
            got, fallback = map_pick(f, m, rev, base)
            for c, why in sorted(got.items()): add(c, why)
            if not fallback: continue
            notes.append(f"{base}.kt: code on lines no test ran (or not in the map): its names too")
        names = top_level_names(f, rev)
        for tf, used in sorted(tests_naming(names, rev).items()):
            add(os.path.basename(tf)[:-3], f"names {', '.join(used[:3])} from {base}.kt")
    if not m and len(picked) > MAX_CLASSES:
        return "full", {}, notes + [f"{len(picked)} classes picked (more than {MAX_CLASSES})"]
    return "some", picked, notes


def command(mode, picked, rev):
    if mode == "full": return ["gradlew", ":engine:test"]
    quick, slow = [], []
    for cls in sorted(picked):
        f = test_file(cls, rev)
        (slow if f and slow_kind(f, rev) == "class" else quick).append(cls)
    cmd = ["gradlew"]
    if quick: cmd += [":engine:test"] + [x for c in quick for x in ("--tests", f"*.{c}")]
    if slow: cmd += [":engine:testAll"] + [x for c in slow for x in ("--tests", f"*.{c}")]
    return cmd


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base", default="HEAD", help="compare the working tree with this commit (default HEAD)")
    ap.add_argument("--commit", help="pick for the main-code files of this past commit (its own test changes left out)")
    ap.add_argument("--remap", action="store_true", help="rebuild the coverage map first (gradlew :engine:testMap, about the time of a quick run)")
    ap.add_argument("--no-map", action="store_true", help="ignore the coverage map")
    ap.add_argument("--run", action="store_true", help="run the command (output in engine/build/quicktest.log), then testsum.py")
    a = ap.parse_args()
    rev = a.commit
    files = changed_files(a.base, a.commit)
    if a.commit:
        files = [f for f in files if not f.startswith(TEST)]
    if a.remap:
        exe = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
        print("building the coverage map: gradlew :engine:testMap", flush=True)
        if subprocess.run([exe, ":engine:testMap", "--console=plain", "-q"], cwd=ROOT).returncode: return 1
    m = None if a.no_map else load_map()
    if m:
        age = int(git("rev-list", "--count", f"{m['commit']}..HEAD", "--", "engine/src/main/kotlin").strip() or 0)
        print(f"coverage map of {m['commit']} ({m['built'][:10]}, {len(m['tests'])} test classes), {age} commits on main code since"
              + (f": over {MAP_STALE}, rebuild it with --remap" if age > MAP_STALE else ""))
    elif not a.no_map:
        print("no coverage map (build it with --remap): picking by names")
    mode, picked, notes = pick(files, rev, f"{rev}^" if rev else a.base, m)
    for n in notes: print("note:", n)
    if mode == "none":
        print("no engine tests needed (" + (f"{len(files)} files changed, none under engine/" if files else "nothing changed") + ")")
        return 0
    cmd = command(mode, picked, rev)
    if mode == "full": print("full quick suite")
    for cls in sorted(picked):
        f = test_file(cls, rev)
        sk = slow_kind(f, rev) if f else None
        tail = "  [tagged slow: runs in :engine:testAll]" if sk == "class" else "  [some tests tagged slow: :engine:test skips them]" if sk == "some" else ""
        print(f"  {cls:32s} {picked[cls]}{tail}")
    print(" ".join(x if not x.startswith("*") else f"'{x}'" for x in cmd), flush=True)
    if not a.run: return 0
    exe = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
    log = os.path.join(ROOT, "engine/build/quicktest.log")
    os.makedirs(os.path.dirname(log), exist_ok=True)
    with open(log, "w", encoding="utf-8") as out:
        code = subprocess.run([exe, *cmd[1:], "--continue"], cwd=ROOT, stdout=out, stderr=subprocess.STDOUT).returncode
    print(f"gradle exit {code}; output in engine/build/quicktest.log", flush=True)
    dirs = ["engine/build/test-results/" + t for t in ("test", "testAll") if f":engine:{t}" in cmd]
    subprocess.run([sys.executable, os.path.join(ROOT, "tools/testsum.py"), *dirs], cwd=ROOT)
    return code


if __name__ == "__main__":
    sys.exit(main())
