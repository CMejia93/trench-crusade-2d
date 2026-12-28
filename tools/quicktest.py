#!/usr/bin/env python3
"""The engine tests for what changed (BUILD-12): use it while working and before delivering
(05-code-conventions.md, Essentials, Tests). A pull request's CI runs these picks too (`ci`, BUILD-29), a push to main the whole quick
suite, and the nightly run the slow classes.

  python tools/quicktest.py                 # changes against HEAD (working tree + untracked): print the Gradle command
  python tools/quicktest.py --run           # ... and run it (output in engine/build/quicktest.log, then testsum.py)
  python tools/quicktest.py --base main     # changes since the merge base with main: a branch after its commits
  python tools/quicktest.py --commit SHA    # what a past commit's main-code change would have picked (checks the rules)
  python tools/quicktest.py --remap         # rebuild the coverage map (gradlew :engine:testMap, BUILD-18), then pick
  python tools/quicktest.py --no-map        # pick by today's rules without the map
  python tools/quicktest.py --focus         # with the map, only the classes aimed at the change; CI runs the rest (BUILD-30)
  python tools/quicktest.py --check-map F   # the quick test classes a map file lacks (test-map.yml publishes only a whole map)

Rules, first match wins:
  1. nothing under engine/, app/, androidApp/ or the build files changed: no engine tests needed.
  1b. the text catalogs (engine/src/main/resources/i18n/) changed and no English text was reworded (keys added or
     removed, Spanish changed): they add the text tests (BUILD-18 C1; I18N_TESTS), alone or to what the other files pick.
     A reworded English value can break any test that reads the English text, so that is rule 2, except a "ui." text:
     only the app asks for those (I18nKeysUsedTest fails if engine code does), so it stays here.
  2. a core or data file changed (the build files, gradle/, engine resources, data/GameData.kt, data/Defs.kt,
     sim/GameState.kt, dice/, rules/Resolver.kt): the full quick suite. With the coverage map, only the build files,
     gradle/ and the resources (no line coverage for them): the Kotlin core files go through the map (rule 3).
  2b. with a map that has the data reads (BUILD-19), a data JSON file (engine/src/main/resources/data/) is compared entry by
     entry (top-level ids) between --base and the working tree, or a commit's parent and the commit:
     the classes that read a changed, removed or added id, the classes that read the whole file, and the tests that open
     the data files themselves. A file the map's data reads lack, a file added or deleted, or a JSON that does not parse
     stays the full suite.
  3. with the coverage map (engine/build/testmap/, BUILD-18): for each changed main Kotlin file, the lines its change
     touches (the hunks of git diff -U0 from --base; a pure insertion: the lines on each side), moved to the map's commit,
     and the test classes that ran them. A file the map does not know, or a hunk of code (not only comments) on lines no test
     ran (a const, a new declaration), falls back to the names rule below for that file.
     Without the map: each changed test class itself; for each changed main (or test helper) file, the test classes
     that name one of its top-level declarations (names from codemap.py, found with git grep -w under
     engine/src/test); for a roster/ change also BuilderOptionsTest, WarbandRulesTest, ModelProfileTest.
     More than 40 classes: the full quick suite (without the map only: the map's picks are what really runs the change,
     and even 150 of them take less than the whole suite; BUILD-18 C4 measured it).
  With a map, also (BUILD-29): the quick test classes added or edited since its commit, and those with a failed test when
  it was built (their coverage is incomplete).
Every run also notes ("untested?") the engine code a change adds that no test names, the functions it edits that no quick test
runs, and a code change that comes with no test at all (BUILD-30). It fails nothing.
--focus (BUILD-30, off by default, never in CI): of the classes picked by the lines they ran or by names, the 60% that run the
fewest main lines in all, counted in the map, so there is no list to keep; every class picked for another reason stays.
The map is built every night (.github/workflows/test-map.yml) and downloaded here at most once every 6 hours; --remap builds
one locally, and the newer of the two is used.
  An app/ or androidApp/ change also prints the app compile command. A class tagged slow as a whole goes to :engine:testAll.
Read-only unless --run.
"""
import argparse, datetime, json, math, os, re, subprocess, sys, tempfile, time, urllib.request
if os.name == "nt":  # Windows: print UTF-8 even when piped
    sys.stdout.reconfigure(encoding="utf-8")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN, TEST = "engine/src/main/kotlin/tc/engine/", "engine/src/test/"
CORE = ("engine/build.gradle.kts", "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradle/",
        "engine/src/jvmMain/", "engine/src/wasmJsMain/", "engine/src/main/kotlin/tc/engine/platform/",   # BUILD-22: what every other file stands on
        "engine/src/main/resources/", "engine/src/test/resources/",
        MAIN + "data/GameData.kt", MAIN + "data/Defs.kt", MAIN + "sim/GameState.kt", MAIN + "dice/", MAIN + "rules/Resolver.kt")
MAP = "engine/build/testmap/map.json"
DOWNLOADED = "engine/build/testmap/nightly.json"   # BUILD-29: the map test-map.yml published last
STAMP = "engine/build/testmap/nightly-checked.txt"     # when it was last asked for
MAP_URL = "https://github.com/CMejia93/trench-crusade-2d/releases/download/test-map/map.json"
DOWNLOAD_EVERY = 6 * 3600
CI_MAP_DAYS = 7   # an older map is not trusted to pick a pull request's tests
MAP_STALE = 30   # commits on main code since the map was built before it is called stale
ROSTER_ALWAYS = ["BuilderOptionsTest", "WarbandRulesTest", "ModelProfileTest"]
I18N = "engine/src/main/resources/i18n/"
DATA = "engine/src/main/resources/data/"
DATA_OPEN = "/data/v1.1/"   # BUILD-19: a test that opens a data file itself (not through GameData or the info objects) names this path
# BUILD-18 C1: the test classes that load the catalogs (git grep for tc.engine.i18n, Tr., Lang. and i18n/ under engine/src/test),
# and ModelProfileTest (every ability needs its info text)
I18N_TESTS = ["CardTextEsTest", "EngineEsSmokeTest", "I18nCatalogTest", "I18nKeysUsedTest", "NamesEsTest", "NamesShownTest",
              "TextFreeLogicTest", "TrTest", "ModelProfileTest"]
APP_TEXT_TESTS = "gradlew :app:testAndroidHostTest --tests tc.app.NoHardcodedUiTextTest --tests tc.app.LanguageTest"
MAX_CLASSES = 40
MAX_COMMAND = 7500   # BUILD-38: Windows cuts a command line off at 8,191 characters and then nothing runs
FOCUS = 0.6   # BUILD-30: the share of the mapped classes --focus runs (40 of 41 replayed changes caught in 32% of the class time)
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
    if not os.path.exists(full): return None
    with open(full, encoding="utf-8") as f: return f.read()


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


CLASS = re.compile(r"^(?:(?:internal|public|private|open|abstract|data)\s+)*class\s+(\w+)([^\n]*)", re.M)
ANNOTATED = re.compile(r"@(?:org\.junit\.jupiter\.api\.)?(?:Test|ParameterizedTest|TestFactory|RepeatedTest)\b")


def classes_in(text):
    """{test class: None, "some" (tests tagged slow) or "class" (all of it)} for the top-level classes of a test file.
    A file can hold several; abstract bases and helper classes are left out."""
    found = list(CLASS.finditer(text))
    starts = []
    for m in found:   # a class starts with the annotations and comments above it
        at = m.start()
        while at:
            prev = text.rfind("\n", 0, at - 1) + 1
            if not text[prev:at].strip().startswith(("@", "//", "*", "/*")) and text[prev:at].strip(): break
            at = prev
        starts.append(at)
    out = {}
    for i, m in enumerate(found):
        head, body = text[starts[i]:m.start()], text[m.start():starts[i + 1] if i + 1 < len(found) else len(text)]
        name, tests = m.group(1), len(ANNOTATED.findall(body))
        if re.match(r"(?:\w+\s+)*abstract\s", m.group(0)): continue
        if not tests and not (name.endswith("Test") and ":" in m.group(2)): continue   # a subclass runs its base's tests
        slow = len(re.findall(r'Tag\("slow"\)', body))
        out[name] = "class" if 'Tag("slow")' in head or (slow and slow >= tests) else "some" if slow else None
    return out


def test_files(rev):
    """Repo paths of the Kotlin files under engine/src/test/kotlin."""
    if rev: return [f for f in git("ls-tree", "-r", "--name-only", rev, "--", TEST + "kotlin").split("\n") if f.endswith(".kt")]
    return sorted(os.path.relpath(os.path.join(d, f), ROOT).replace(os.sep, "/")
                  for d, _, fs in os.walk(os.path.join(ROOT, TEST, "kotlin")) for f in fs if f.endswith(".kt"))


def class_index(rev):
    """{test class: its slow kind} over every test file."""
    out = {}
    for f in test_files(rev): out.update(classes_in(read(f, rev) or ""))
    return out


def newer_tests(m, rev):
    """(quick classes, wholly slow classes) of the test files added or edited since the map's commit: the map does not know them."""
    files = git("diff", "--name-only", "--diff-filter=d", m["commit"], *([rev] if rev else []), "--", TEST + "kotlin").split("\n")
    if not rev: files += git("ls-files", "--others", "--exclude-standard", "--", TEST + "kotlin").split("\n")
    found = {}
    for f in sorted(set(f for f in files if f.endswith(".kt"))):
        found.update(classes_in(read(f, rev) or ""))
    return [c for c, k in found.items() if k != "class"], [c for c, k in found.items() if k == "class"]


def missing_from_map(m):
    """The quick test classes of the working tree a map lacks."""
    return sorted(c for c, k in class_index(None).items() if k != "class" and c not in m["tests"])


def english_reworded(base, rev):
    """Whether en.json changed the value of a key it had at `base`, the app's own "ui." texts aside (rev: the new side; None = the working tree)."""
    import json
    old, new = read(I18N + "en.json", base), read(I18N + "en.json", rev)
    if old is None or new is None: return old != new
    o, n = json.loads(old), json.loads(new)
    return any(k in n and n[k] != v for k, v in o.items() if not k.startswith("ui."))


def built_at(m):
    return datetime.datetime.fromisoformat(m["built"].replace("Z", "+00:00"))


def load_map():
    """(the newer of the local and the downloaded map or None, why there is none or None)."""
    found = []
    for path in (MAP, DOWNLOADED):
        full = os.path.join(ROOT, path)
        if not os.path.exists(full): continue
        with open(full, encoding="utf-8") as f: found.append(json.load(f))
    if not found: return None, "no coverage map"
    missing = []
    for m in sorted(found, key=built_at, reverse=True):
        try: git("cat-file", "-e", m["commit"] + "^{commit}")
        except subprocess.CalledProcessError: missing.append(m["commit"]); continue   # not fetched yet, or a rewritten commit
        break
    else:
        return None, f"the coverage map's commit {', '.join(missing)} is not in the local history (git fetch)"
    m["lines"] = {path: [(a, b, [m["tests"][i] for i in ts]) for a, b, ts in ranges] for path, ranges in m["files"].items()}
    if "data" in m:   # BUILD-19: {data file: {entry id ("*": the whole file): [test classes]}}
        m["data"] = {f: {e: [m["tests"][i] for i in ts] for e, ts in ids.items()} for f, ids in m["data"].items()}
    return m, None


def fetch_url(url):
    with urllib.request.urlopen(url, timeout=30) as r: return r.read()


def download_map(fetch=fetch_url, now=None):
    """Fetches the published map if it was not asked for in the last 6 hours. Returns a note when that failed."""
    now = time.time() if now is None else now
    stamp, target = os.path.join(ROOT, STAMP), os.path.join(ROOT, DOWNLOADED)
    try:
        with open(stamp, encoding="utf-8") as f: last = float(f.read())
    except (OSError, ValueError): last = None
    if last is not None and 0 <= now - last < DOWNLOAD_EVERY: return None
    os.makedirs(os.path.dirname(stamp), exist_ok=True)
    with open(stamp, "w", encoding="utf-8") as f: f.write(str(now))
    try:
        data = fetch(MAP_URL)
        built_at(json.loads(data))   # a whole map, not an error page
    except (OSError, ValueError, KeyError, TypeError) as e:
        return f"the nightly map could not be downloaded ({e}): using the local one, if any"
    with open(target, "wb") as f: f.write(data)
    return None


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
    old = read(f, base)
    if old is None or new is None: return None, f"{name}: added or deleted"
    try: ids = changed_entries(old, new)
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
    hs = hunks(base, rev, f)   # the change only; what main did between the map's commit and base is not part of it
    if not hs and read(f, base) is None: return {}, True   # a new file git does not track yet
    moved = [(h, translate(old_lines(h), base, m["commit"], f)) for h in hs]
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
    if any(f.startswith(("app/", "androidApp/")) for f in files):
        notes.append("app/ or androidApp/ changed: also run  gradlew :app:compileDebugKotlin")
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
        stem = os.path.basename(f)[:-3]
        if f.startswith(TEST) and stem.endswith("Test"):
            for c in classes_in(read(f, rev) or ""): add(c, "changed test")
            continue
        if f.startswith(MAIN) and "/roster/" in f:
            for c in ROSTER_ALWAYS: add(c, "roster/ changed")
        if m and f.startswith(MAIN):
            got, fallback = map_pick(f, m, rev, base)
            for c, why in sorted(got.items()): add(c, why)
            if not fallback: continue
            notes.append(f"{stem}.kt: code on lines no test ran (or not in the map): its names too")
        names = top_level_names(f, rev)
        for tf, used in sorted(tests_naming(names, rev).items()):
            for c in classes_in(read(tf, rev) or ""): add(c, f"names {', '.join(used[:3])} from {stem}.kt")
    if m:   # BUILD-29
        quick, slow = newer_tests(m, rev)
        for c in quick: add(c, "newer than the map")
        left = [c for c in slow if c not in picked]
        if left: notes.append(f"slow test classes newer than the map, not run: {', '.join(left)}")
        for c in m.get("failed", []): add(c, "failed when the map was built")
    if not m and len(picked) > MAX_CLASSES:
        return "full", {}, notes + [f"{len(picked)} classes picked (more than {MAX_CLASSES})"]
    return "some", picked, notes


def focus(picked, m):
    """({class: reason} to run, [classes left to CI]): of the classes picked by lines or names, the FOCUS share that runs the fewest
    main lines (a class the map lacks goes last); the others (changed, newer, failed, texts, data) all stay."""
    size = {}
    for ranges in m["lines"].values():
        for a, b, ts in ranges:
            for t in ts: size[t] = size.get(t, 0) + b - a + 1
    ranked = sorted((c for c, why in picked.items() if why.startswith(("runs ", "names "))), key=lambda c: (size.get(c, float("inf")), c))
    left = ranked[math.ceil(FOCUS * len(ranked)):]
    return {c: why for c, why in picked.items() if c not in left}, left


NEW_DECL = re.compile(r"^\s*(?:(?:public|open|abstract|data|sealed|enum|inline|infix|operator|suspend|value|tailrec|internal)\s+)*"
                      r"(?:class|object|interface|fun)\s+(?:<[^>]*>\s*)?(?:[\w<>?, ]+\.)?(\w+)")   # not private or override: reached through others


def functions(text):
    """[(first line, last line, name)] of the functions of a Kotlin text, as codemap.py lists them."""
    with tempfile.NamedTemporaryFile("w", suffix=".kt", delete=False, encoding="utf-8") as t: t.write(text)
    try:
        out = subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "codemap.py"), t.name],
                             capture_output=True, text=True, encoding="utf-8").stdout
    finally: os.unlink(t.name)
    found = []
    for line in out.split("\n")[1:]:
        m, n = re.match(r"\s*(\d+)-(\d+)\s+(.*)", line), NAME.search(line)
        if m and n and re.search(r"\bfun\b", m.group(3)): found.append((int(m.group(1)), int(m.group(2)), n.group(1).split(".")[-1]))
    return found


def untested(files, rev, base, m):
    """Notes about engine code this change adds or edits without a test (BUILD-30). A help, never a failure: a test that runs a
    line may still not check it, and new code reached only through other code shows in the next nightly map."""
    main = [f for f in files if f.startswith(MAIN) and f.endswith(".kt")]
    changed = {f: hs for f in main if (hs := [h for h in hunks(base, rev, f) if code_only(h)]) or read(f, base) is None}
    if not changed: return new_rules(files, rev, base)
    new, unrun = [], []
    for f, hs in changed.items():
        old, now = read(f, base), read(f, rev)
        if now is None: continue
        was = set(re.findall(r"\w+", old or ""))
        for line in now.split("\n"):
            d = NEW_DECL.match(line)
            if d and d.group(1) not in was and d.group(1) not in new: new.append(d.group(1))
        if not m or old is None or f not in m["lines"]: continue
        ran = m["lines"][f]
        known = {x[2] for x in functions(read(f, m["commit"]) or "")}   # a function written after the map: the map cannot tell
        funs = functions(old)
        for h in hs:
            if not h[1]: continue   # a pure insertion: new code, above
            for n in old_lines(h):
                inside = [x for x in funs if x[0] <= n <= x[1]]
                if not inside: continue
                a, b, name = max(inside)   # the innermost
                at = translate(list(range(a, b + 1)), base, m["commit"], f)
                if name in known and name not in unrun and not any(x <= k <= y for k in at for x, y, _ in ran): unrun.append(name)
    named = {n for ns in tests_naming(new, rev).values() for n in ns} if new else set()
    for f in files:   # git grep does not see a test file that is not added yet
        if new and f.startswith(TEST) and f.endswith(".kt"): named |= set(re.findall(r"\w+", read(f, rev) or ""))
    missing = [n for n in new if n not in named]
    def some(ns): return ", ".join(ns[:8]) + (f" and {len(ns) - 8} more" if len(ns) > 8 else "")
    notes = []
    if missing: notes.append(f"untested? no test names this new code: {some(missing)}")
    if unrun: notes.append(f"untested? no quick test runs this edited code: {some(unrun)}")
    if not any(f.startswith(TEST) for f in files): notes.append("untested? engine code changed and no test was added or edited with it")
    return notes + new_rules(files, rev, base)


def new_rules(files, rev, base):
    """TEST-22: the rule ids this change adds to the data that no test names (rule_tests.py)."""
    import rule_tests as rt
    stems = [f[:-len(".json")] for f in (os.path.basename(x) for x in files if x.startswith(rt.DATA))
             if f in ("model-info.json", "faction-rules.json", "rule-info.json", "item-info.json")]
    if not stems: return []
    def rules_at(r):
        data = {}
        for s in ("model-info", "faction-rules", "rule-info", "item-info", "rules", "weapons"):
            d = json.loads(read(rt.DATA + s + ".json", r) or "{}")
            data[s] = {"items": d} if isinstance(d, list) else d
        return rt.gather(data, {})
    had = {i for row in rules_at(base) for i in row["ids"]}
    added = [row for row in rules_at(rev) if not had & set(row["ids"])]
    if not added: return []
    tests = rt.Tests({f: read(f, rev) or "" for f in test_files(rev)})
    bare = [row["id"] for row in added if tests.state(row)[0] == "none"]
    return [f"untested? no test names this new rule: {', '.join(bare[:8])}" + (f" and {len(bare) - 8} more" if len(bare) > 8 else "")] if bare else []


def merge_base(base):
    return git("merge-base", base, "HEAD").strip()


def ci_full_path(f):
    """Whether a changed file makes a pull request run the whole quick suite whatever the map says."""
    return (f in ("tools/quicktest.py", "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat")
            or f.startswith((".github/", "gradle/", "app/src/main/assets/"))   # the assets: sprite and terrain tests read them
            or f.startswith("engine/") and not f.endswith((".kt", ".md")) and not f.startswith((DATA, I18N)))


def ci_pick(base, rev, m, now=None):
    """What a pull request runs (BUILD-29): (test classes, why) for the change base..rev with the map `m`, or (None, why) for
    the whole quick suite: no map, a map over 7 days old, a file that needs it, the rules say "full", or any error here."""
    try:
        if not m: return None, "no coverage map"
        now = now or datetime.datetime.now(datetime.timezone.utc)
        if now - built_at(m) > datetime.timedelta(days=CI_MAP_DAYS): return None, f"the coverage map is over {CI_MAP_DAYS} days old"
        files = [f for f in git("diff", "--name-only", "--no-renames", base, rev).split("\n") if f]
        whole = [f for f in files if ci_full_path(f)]
        if whole: return None, f"changed: {', '.join(whole[:3])}"
        mode, picked, notes = pick(files, rev, base, m)
        for n in notes: print("note:", n)
        if mode == "full": return None, notes[-1]
        for c in I18N_TESTS: picked.setdefault(c, "always run")   # they read the app's sources too, and an empty filter would run everything
        kinds = class_index(rev)
        classes = sorted(c for c in picked if kinds.get(c) != "class")
        for c in classes: print(f"  {c:32s} {picked.get(c)}")
        return classes, f"{len(classes)} of {sum(k != 'class' for k in kinds.values())} quick test classes picked"
    except Exception as e:   # a pick that cannot be trusted
        return None, f"the pick failed ({type(e).__name__}: {e})"


def ci(base, rev):
    """ci.yml's "Pick the engine tests": writes the Gradle filter (none: the whole suite) and a line for the run's summary."""
    m = None
    try:
        note = download_map()
        if note: print("note:", note)
        m, why = load_map()
        if why: print("note:", why)
    except Exception as e:
        print(f"note: the coverage map could not be read ({type(e).__name__}: {e})")
    classes, why = ci_pick(base, rev, m)
    line = ("full quick suite: " if classes is None else "") + why + (f" (map of {m['commit'][:8]}, built {m['built'][:10]})" if m else "")
    print(line)
    try: gaps = untested([f for f in git("diff", "--name-only", "--no-renames", base, rev).split("\n") if f], rev, base, m)
    except Exception as e: gaps = [f"the check for untested code failed ({type(e).__name__}: {e})"]
    for n in gaps: print("note:", n)
    if classes is not None and os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
            out.write("filter=" + " ".join(f"--tests *.{c}" for c in classes) + "\n")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as out: out.write(f"### Engine tests\n{line}\n" + "".join(f"\n- {n}" for n in gaps) + "\n")


def command(mode, picked, kinds, notes=None):
    """The Gradle command of a pick. One too long for Windows runs the whole quick suite and drops the slow classes that do not
    fit, never all of testAll (BUILD-38); it says so in `notes`."""
    if mode == "full": return ["gradlew", ":engine:test"]
    quick, slow = [], []
    for cls in sorted(picked):
        (slow if kinds.get(cls) == "class" else quick).append(cls)
    filters = lambda task, classes: [task] + [x for c in classes for x in ("--tests", f"*.{c}")] if classes else []
    long = lambda parts: len(" ".join(parts)) > MAX_COMMAND
    notes = [] if notes is None else notes
    first = filters(":engine:test", quick)
    if long(first):
        first = [":engine:test"]
        notes.append(f"{len(quick)} quick classes are too long a command for Windows: the whole quick suite runs")
    second = filters(":engine:testAll", slow)
    if long(first + second):
        second = []
        notes.append(f"too long a command for Windows, also run these slow classes by themselves: {', '.join(slow)}")
    return ["gradlew"] + (first + second or [":engine:test"])


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base", default="HEAD", help="compare the working tree with the merge base of this commit and HEAD (default HEAD)")
    ap.add_argument("--commit", help="pick for the main-code files of this past commit (its own test changes left out)")
    ap.add_argument("--remap", action="store_true", help="rebuild the coverage map first (gradlew :engine:testMap, about the time of a quick run)")
    ap.add_argument("--no-map", action="store_true", help="ignore the coverage map")
    ap.add_argument("--focus", action="store_true", help="with the map, run only the classes aimed at the change and leave the rest to CI")
    ap.add_argument("--check-map", metavar="FILE", help="print the quick test classes a map file lacks; exit 1 if any")
    ap.add_argument("--run", action="store_true", help="run the command (output in engine/build/quicktest.log), then testsum.py")
    a = ap.parse_args()
    if a.check_map:
        with open(a.check_map, encoding="utf-8") as f: m = json.load(f)
        missing = missing_from_map(m)
        print(f"{len(m['tests'])} test classes in the map" + (f"; missing: {', '.join(missing)}" if missing else ", none missing"))
        return 1 if missing else 0
    rev = a.commit
    base = f"{rev}^" if rev else merge_base(a.base)
    files = changed_files(base, a.commit)
    if a.commit:
        files = [f for f in files if not f.startswith(TEST)]
    if a.remap:
        exe = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
        print("building the coverage map: gradlew :engine:testMap", flush=True)
        if subprocess.run([exe, ":engine:testMap", "--console=plain", "-q"], cwd=ROOT).returncode: return 1
    m = None
    if not a.no_map:
        note = download_map()
        if note: print("note:", note)
        m, why = load_map()
    if m:
        age = int(git("rev-list", "--count", f"{m['commit']}..HEAD", "--", "engine/src/main/kotlin").strip() or 0)
        print(f"coverage map of {m['commit']} ({m['built'][:10]}, {len(m['tests'])} test classes), {age} commits on main code since"
              + (f": over {MAP_STALE}; check the \"Test map\" workflow, or build one with --remap" if age > MAP_STALE else ""))
    elif not a.no_map:
        print(f"{why}: picking by names (the \"Test map\" workflow publishes one, --remap builds one)")
    mode, picked, notes = pick(files, rev, base, m)
    if a.focus and mode == "some" and m:
        ranked = sum(why.startswith(("runs ", "names ")) for why in picked.values())
        picked, left = focus(picked, m)
        notes.append(f"focus: {len(left)} of {ranked} mapped classes left to CI")
    elif a.focus and mode != "none":
        notes.append("--focus needs the coverage map: nothing left out" if not m else "--focus does not narrow the full quick suite")
    if mode != "none": notes += untested(changed_files(base, a.commit), rev, base, m)
    kinds = class_index(rev) if picked else {}
    cmd = command(mode, picked, kinds, notes) if mode != "none" else None
    for n in notes: print("note:", n)
    if mode == "none":
        print("no engine tests needed (" + (f"{len(files)} files changed, none under engine/" if files else "nothing changed") + ")")
        return 0
    if mode == "full": print("full quick suite")
    for cls in sorted(picked):
        sk = kinds.get(cls)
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
