#!/usr/bin/env python3
"""The engine tests for what changed (BUILD-12): use it while working; the full quick suite and
the slow classes stay the check before delivering (05-code-conventions.md, Essentials).

  python tools/quicktest.py                 # changes against HEAD (working tree + untracked): print the Gradle command
  python tools/quicktest.py --run           # ... and run it (output in engine/build/quicktest.log, then testsum.py)
  python tools/quicktest.py --base main~3   # changes since another commit
  python tools/quicktest.py --commit SHA    # what a past commit's main-code change would have picked (checks the rules)

Rules, first match wins:
  1. nothing under engine/, app/ or the build files changed: no engine tests needed.
  1b. only the text catalogs (engine/src/main/resources/i18n/) changed, and no English text was reworded (keys added or
     removed, Spanish changed): the text tests only (BUILD-18 C1; I18N_TESTS). A reworded English value can break any test
     that reads the English text, so that is rule 2.
  2. a core or data file changed (the build files, gradle/, engine resources, data/GameData.kt, data/Defs.kt,
     sim/GameState.kt, dice/, rules/Resolver.kt): the full quick suite.
  3. otherwise: each changed test class itself; for each changed main (or test helper) file, the test classes
     that name one of its top-level declarations (names from codemap.py, found with git grep -w under
     engine/src/test); for a roster/ change also BuilderOptionsTest, WarbandRulesTest, ModelProfileTest.
     More than 40 classes: the full quick suite.
  An app/ change also prints the app compile command. A class tagged slow as a whole goes to :engine:testAll.
Read-only unless --run.
"""
import argparse, os, re, subprocess, sys, tempfile
if os.name == "nt":  # Windows: print UTF-8 even when piped
    sys.stdout.reconfigure(encoding="utf-8")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN, TEST = "engine/src/main/kotlin/tc/engine/", "engine/src/test/"
CORE = ("engine/build.gradle.kts", "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradle/",
        "engine/src/main/resources/", "engine/src/test/resources/",
        MAIN + "data/GameData.kt", MAIN + "data/Defs.kt", MAIN + "sim/GameState.kt", MAIN + "dice/", MAIN + "rules/Resolver.kt")
ROSTER_ALWAYS = ["BuilderOptionsTest", "WarbandRulesTest", "ModelProfileTest"]
I18N = "engine/src/main/resources/i18n/"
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
    """Whether en.json changed the value of a key it had at `base` (rev: the new side; None = the working tree)."""
    import json
    old, new = read(I18N + "en.json", base), read(I18N + "en.json", rev)
    if old is None or new is None: return old != new
    o, n = json.loads(old), json.loads(new)
    return any(k in n and n[k] != v for k, v in o.items())


def pick(files, rev, base="HEAD"):
    """Returns (mode, {class: reason}, notes): mode is 'none', 'full' or 'some'. `base`: the old side of the change."""
    notes = []
    if any(f.startswith("app/") for f in files):
        notes.append("app/ changed: also run  gradlew :app:compileDebugKotlin")
    eng = [f for f in files if f.startswith(("engine/",) + CORE[:5])]
    if not eng:
        return "none", {}, notes
    if all(f.startswith(I18N) for f in eng):
        if not english_reworded(base, rev):
            notes.append("text catalogs changed: also run  " + APP_TEXT_TESTS)
            return "some", {c: "text catalog changed" for c in I18N_TESTS}, notes
        notes.append("an English text was reworded: tests that read it can be anywhere")
    core = [f for f in eng if f.startswith(CORE)]
    if core:
        return "full", {}, notes + [f"core or data file changed: {', '.join(core[:3])}{' ...' if len(core) > 3 else ''}"]
    picked = {}
    def add(cls, why):
        picked.setdefault(cls, why)
    for f in eng:
        if not f.endswith(".kt"): continue
        base = os.path.basename(f)[:-3]
        if f.startswith(TEST) and base.endswith("Test"):
            if read(f, rev) is not None: add(base, "changed test")
            continue
        if f.startswith(MAIN) and "/roster/" in f:
            for c in ROSTER_ALWAYS: add(c, "roster/ changed")
        names = top_level_names(f, rev)
        for tf, used in sorted(tests_naming(names, rev).items()):
            add(os.path.basename(tf)[:-3], f"names {', '.join(used[:3])} from {base}.kt")
    if len(picked) > MAX_CLASSES:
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
    ap.add_argument("--run", action="store_true", help="run the command (output in engine/build/quicktest.log), then testsum.py")
    a = ap.parse_args()
    rev = a.commit
    files = changed_files(a.base, a.commit)
    if a.commit:
        files = [f for f in files if not f.startswith(TEST)]
    mode, picked, notes = pick(files, rev, f"{rev}^" if rev else a.base)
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
