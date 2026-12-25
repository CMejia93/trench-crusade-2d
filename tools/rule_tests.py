#!/usr/bin/env python3
"""The rules no test checks (TEST-22). Read-only; its output is not committed (docs/testing.md).

  python tools/rule_tests.py            # totals, then the rules that are none, not run or only mentioned, by book
  python tools/rule_tests.py --all      # every rule with its state and tests
  python tools/rule_tests.py --no-map   # without the nightly coverage map: no "not run"

The rules come from model-info, faction-rules, rule-info and item-info, one row per name and owner; pages from book-refs.
The general rules of the Rulebook (RULES-24) are not in the data: tools/general-rules.json lists their names and pages. Their names are everyday words
(Move, Cover, FIRE), so a test that says one proves nothing: only tools/rule-tests.json gives them a test ("general/<name>"), and without it they are none.
Left out: what is flagged as not simulated ("sim": false, UNMODELED, a "(not simulated)" name) and campaign rules.
  tested     the name or id is in the name of a @Test, or in the code of one that asserts (not only a warband list or a model key)
  mentioned  in the tests, but only in a list, a key or a comment
  none       nowhere
  not run    tested or mentioned, but the engine names the id and a line inside that branch is run by no quick test
Accents, apostrophes, hyphens and "ACTION" do not count when names are compared.
tools/rule-tests.json holds what the script cannot see: {"rule id": "Class.test name"} or {"rule id": "why it needs no test"}.
"""
import argparse, json, os, re, subprocess, sys, unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = "engine/src/main/resources/data/v1.1/"
TESTS = "engine/src/test/kotlin"
MAIN = "engine/src/main/kotlin"
KNOWN = "tools/rule-tests.json"
GENERAL = "tools/general-rules.json"
CAMPAIGN = re.compile(r"\(campaign\)|campaign only|in a campaign|after (a|each) game|at the end of each game|Quartermaster Step", re.I)
TEST_AT = re.compile(r"@(?:Test|ParameterizedTest|RepeatedTest|TestFactory)\b")
FUN = re.compile(r"fun\s+(?:`([^`]+)`|(\w+))\s*\(")
STATES = ("none", "not run", "mentioned", "tested")


def norm(text):
    """Words only, lower case, without accents, apostrophes, hyphens and the word ACTION; padded so `in` matches whole words."""
    t = unicodedata.normalize("NFKD", text)
    t = "".join(c for c in t if not unicodedata.combining(c)).lower().replace("ı", "i")
    t = re.sub(r"['’]", "", t)
    words = [w for w in re.split(r"[^a-z0-9]+", t) if w and w != "action"]
    return " " + " ".join(words) + " "


def read(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as f: return f.read()


# ---------------------------------------------------------------- the rules

def base_model(model, models):
    """mamluk-faris-antioch-pistol -> mamluk-faris-antioch: the weapon variants of one model are one owner."""
    parts = model.split("-")
    for i in range(1, len(parts)):
        if "-".join(parts[:i]) in models: return "-".join(parts[:i])
    return model


def gather(data, book_refs):
    """[{name, owner, ids, page}] from the loaded data files (data: {file stem: json})."""
    unmodeled = {e["id"] for f in ("rules", "weapons") for e in data.get(f, {}).get("items", [])
                 if "UNMODELED" in e.get("tags", [])}
    rows, seen = [], {}

    def add(name, text, rid, owner, ref):
        if "(not simulated)" in name.lower() or text.strip().lower() == "not simulated." or CAMPAIGN.search(name + " " + text): return
        key = (norm(name), owner)
        if key in seen:
            if rid not in seen[key]["ids"]: seen[key]["ids"].append(rid)
            return
        seen[key] = row = {"name": name, "owner": owner, "ids": [rid], "page": ref, "text": text}
        rows.append(row)

    refs = lambda section, key: book_refs.get(section, {}).get(key)
    models = data.get("model-info", {}).get("items", {})
    for model, rules in models.items():
        for r in rules:
            owner = base_model(model, models)
            add(r["name"], r["text"], f"{model}/{r['name']}", owner, refs("abilities", f"{model}/{r['name']}") or refs("models", model))
    for section in ("factions", "variants"):
        for key, group in data.get("faction-rules", {}).get(section, {}).items():
            for r in group["rules"]:
                if r.get("sim") is False: continue
                add(r["name"], r["text"], f"{key}/{r['name']}", key, refs("abilities", f"{key}/{r['name']}"))
    by_name = {}
    for row in rows: by_name.setdefault(norm(row["name"]), []).append(row)   # rule-info repeats a model's or a warband's rule
    for rid, r in data.get("rule-info", {}).get("items", {}).items():
        if rid in unmodeled: continue
        same = by_name.get(norm(r["name"]))
        if same:
            for row in same: row["ids"].append(rid)
        else: add(r["name"], r["text"], rid, "", refs("items", rid) or refs("abilities", rid))
    for item, entry in data.get("item-info", {}).get("items", {}).items():
        if item in unmodeled: continue
        for r in entry.get("rules", []):
            add(r["name"], r["text"], f"{item}/{r['name']}", item, refs("items", item))
    shared = {}
    for row in rows: shared.setdefault(norm(row["name"]), set()).add(row["owner"])
    for row in rows:
        terms = {norm(row["name"])} | {norm(i) for i in row["ids"] if "/" not in i}
        row["terms"] = sorted(t for t in terms if t.strip())
        # a name several owners share: the test must name the owner too
        row["needs"] = norm(row["owner"]) if row["owner"] and len(shared[norm(row["name"])] - {""}) > 1 else None
        row["id"] = row["ids"][0]
    return rows


def general_rows(rules):
    """The rows of tools/general-rules.json ([{name, page}], pages of the Rulebook)."""
    return [{"name": r["name"], "owner": "", "ids": [f"general/{r['name']}"], "page": {"book": "rulebook", "page": r["page"]}, "text": "",
             "terms": [], "needs": None, "id": f"general/{r['name']}"} for r in rules]


def load_data():
    stems = ("model-info", "faction-rules", "rule-info", "item-info", "rules", "weapons")
    data = {}
    for s in stems:
        d = json.loads(read(DATA + s + ".json"))
        data[s] = {"items": d} if isinstance(d, list) else d
    return data, json.loads(read(DATA + "book-refs.json"))


# ---------------------------------------------------------------- the tests

def split_comments(src):
    """(code with comments blanked, comments) keeping every offset; strings are left in the code."""
    code, comments = list(src), []
    i, n = 0, len(src)
    while i < n:
        two = src[i:i + 2]
        if src[i] == '"':
            q = '"""' if src.startswith('"""', i) else '"'
            j = i + len(q)
            while j < n and not src.startswith(q, j):
                j += 2 if src[j] == "\\" and q == '"' else 1
            i = j + len(q)
        elif src[i] == "'":
            m = re.compile(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\\n])'").match(src, i)
            i = m.end() if m else i + 1
        elif src[i] == "`":
            j = src.find("`", i + 1)
            i = n if j < 0 else j + 1
        elif two in ("//", "/*"):
            j = src.find("\n", i) if two == "//" else src.find("*/", i + 2)
            j = n if j < 0 else j + (0 if two == "//" else 2)
            comments.append(src[i:j])
            for k in range(i, j):
                if code[k] != "\n": code[k] = " "
            i = j
        else:
            i += 1
    return "".join(code), comments


def blank_strings(code):
    """The same length, with the inside of strings and backtick names blanked, for counting brackets."""
    return re.sub(r'"""[\s\S]*?"""|"(\\.|[^"\\\n])*"|`[^`\n]*`|\'(\\.|[^\'\\\n])\'',
                  lambda m: m.group(0)[0] + re.sub(r"[^\n]", "_", m.group(0)[1:-1]) + m.group(0)[-1], code)


def closing(bare, at, pair="{}"):
    """The offset after the bracket that closes the one at `at`."""
    depth = 0
    for i in range(at, len(bare)):
        if bare[i] == pair[0]: depth += 1
        elif bare[i] == pair[1]:
            depth -= 1
            if not depth: return i + 1
    return len(bare)


def parse_tests(src, cls):
    """[(Class, test name, code of the body without comments)] of one test file."""
    code, _ = split_comments(src)
    bare = blank_strings(code)
    classes = [(m.start(), m.group(1)) for m in re.finditer(r"^(?:(?:internal|public|open|abstract)\s+)*class\s+(\w+)", bare, re.M)]
    out = []
    for at in TEST_AT.finditer(bare):
        fun = FUN.search(code, at.end())
        if not fun: continue
        name = fun.group(1) or fun.group(2)
        args = closing(bare, fun.end() - 1, "()")
        brace, eq = bare.find("{", args), bare.find("=", args)
        if eq >= 0 and (brace < 0 or eq < brace): brace = bare.find("{", eq)
        if brace < 0: continue
        owner = next((c for s, c in reversed(classes) if s < at.start()), cls)
        out.append((owner, name, code[brace:closing(bare, brace)]))
    return out


def set_up_only(body):
    """The body without what only builds a warband: list literals and model keys ("a+b", "a+~c")."""
    bare = blank_strings(body)
    out, lines = list(body), body.split("\n")
    asserting, pos = [], 0
    for line in lines:
        if re.search(r"\b(assert\w*|check|require|expect\w*|fail)\s*[(<{]", line): asserting.append((pos, pos + len(line)))
        pos += len(line) + 1
    spans = [(m.start(), closing(bare, m.end() - 1, "()"))
             for m in re.finditer(r"\b(?:listOf|mutableListOf|setOf|arrayOf)\s*(?:<[^>(]*>)?\(", bare)]
    spans += [(m.start(), m.end()) for m in re.finditer(r'"[\w~-]*\+[\w~+-]*"', body)]
    for a, b in spans:
        if any(s < b and a < e for s, e in asserting): continue
        for k in range(a, b):
            if out[k] != "\n": out[k] = " "
    return "".join(out)


class Tests:
    def __init__(self, files):
        """files: {path: source}."""
        self.tests, everything = [], []
        for path, src in sorted(files.items()):
            everything.append(src)
            for cls, name, body in parse_tests(src, os.path.basename(path)[:-3]):
                asserts = re.search(r"\b(assert\w*|expect\w*|fail)\s*[(<{]|\bcheck\w*\s*\(", body)
                self.tests.append((cls, name, norm(name), norm(set_up_only(body)) if asserts else " ",
                                   norm(cls + " " + name + " " + body)))
        self.all = norm("\n".join(everything))
        self.names = {f"{c}.{n}" for c, n, *_ in self.tests}

    def state(self, row):
        """(state, [Class.name])"""
        hits = []
        for cls, name, in_name, in_body, whole in self.tests:
            if row["needs"] and row["needs"] not in whole: continue
            if any(t in in_name or t in in_body for t in row["terms"]): hits.append(f"{cls}.{name}")
        if hits: return "tested", hits
        return ("mentioned" if any(t in self.all for t in row["terms"]) else "none"), []


def apply_known(rows, tests, known):
    """Sets state and tests on every row; returns the complaints about the JSON."""
    wrong, ids = [], {i for r in rows for i in r["ids"]}
    for rid, value in known.items():
        if rid not in ids: wrong.append(f"{KNOWN}: no rule has the id '{rid}'")
        if re.match(r"\w+Test\.", value) and value not in tests.names: wrong.append(f"{KNOWN}: {rid} names a test that is gone: {value}")
    for row in rows:
        row["state"], row["tests"] = tests.state(row)
        told = next((known[i] for i in row["ids"] if i in known), None)
        if told: row["state"], row["tests"] = "tested", [told]
        row["told"] = bool(told)
    return wrong


# ---------------------------------------------------------------- not run

def branch_lines(src, rid):
    """[[line numbers]] for each place the source branches on "rid": the line and, when it opens a block, the block."""
    if f'"{rid}"' not in src: return []
    code, _ = split_comments(src)
    bare = blank_strings(code)
    lines, blines = code.split("\n"), bare.split("\n")
    out, pos = [], 0
    starts = []
    for line in blines:
        starts.append(pos)
        pos += len(line) + 1
    for n, line in enumerate(lines):
        if f'"{rid}"' not in line or not re.search(r"\b(if|when|takeIf|filter)\b|->|&&", blines[n]): continue
        opened = blines[n].rstrip().endswith("{")
        last = n
        if opened:
            end = closing(bare, starts[n] + blines[n].rstrip().rfind("{"))
            last = bare.count("\n", 0, end)
        out.append([i + 1 for i in range(n, last + 1) if re.search(r"[A-Za-z0-9]", blines[i].replace("else", ""))])
    return out


def not_run(rows, sources, covered):
    """Marks the rows whose engine branch has a line no quick test ran. sources and covered: {path: text}, {path: set of lines}."""
    for row in rows:
        if row["state"] == "none" or row["told"]: continue
        ids = [i for i in row["ids"] if "/" not in i] or [re.sub(r"[^a-z0-9]+", "-", norm(row["name"]).strip())]
        missed = []
        for path, src in sources.items():
            if path not in covered: continue
            for rid in ids:
                for branch in branch_lines(src, rid):
                    gone = [n for n in branch if n not in covered[path]]
                    if gone: missed.append(f"{os.path.basename(path)}:{gone[0]}")
        if missed: row["state"], row["missed"] = "not run", missed


def map_coverage():
    """(sources at the map's commit, covered lines, note) from the nightly map (quicktest.py)."""
    sys.path.insert(0, os.path.join(ROOT, "tools"))
    import quicktest
    note = quicktest.download_map()
    m, why = quicktest.load_map()
    if not m: return None, None, why
    sources, covered = {}, {}
    for path, ranges in m["files"].items():
        full = path if path.startswith("engine/") else f"{MAIN}/{path}"
        got = subprocess.run(["git", "show", f"{m['commit']}:{full}"], cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
        if got.returncode or not full.endswith(".kt"): continue
        sources[full] = got.stdout
        covered[full] = {n for a, b, _ in ranges for n in range(a, b + 1)}
    return sources, covered, note or f"coverage map of {m['commit']}"


# ---------------------------------------------------------------- output

def where(row):
    p = row["page"]
    return (p["book"], p["page"]) if p else ("no page", 0)


def report(rows, every=False):
    out = [f"{len(rows)} rules: " + ", ".join(f"{sum(r['state'] == s for r in rows)} {s}" for s in STATES)]
    for state in STATES if every else STATES[:3]:
        chosen = sorted((r for r in rows if r["state"] == state), key=lambda r: (where(r), r["name"]))
        if not chosen: continue
        out.append(f"\n== {state} ({len(chosen)})")
        book = None
        for r in chosen:
            b, page = where(r)
            if b != book:
                book = b
                out.append(f"-- {b}")
            line = f"p{page:<4}{r['name']}  [{r['id']}]"
            if state == "not run": line += "  " + ", ".join(sorted(set(r["missed"]))[:3])
            if every and r["tests"]: line += "  <- " + "; ".join(r["tests"][:3]) + (f" (+{len(r['tests']) - 3})" if len(r["tests"]) > 3 else "")
            out.append(line)
    return "\n".join(out)


def test_sources():
    out = {}
    for d, _, fs in os.walk(os.path.join(ROOT, TESTS)):
        for f in fs:
            if f.endswith(".kt"):
                path = os.path.relpath(os.path.join(d, f), ROOT).replace(os.sep, "/")
                out[path] = read(path)
    return out


def main(argv=None):
    ap = argparse.ArgumentParser(description="The rules no test checks (TEST-22).")
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--no-map", action="store_true")
    a = ap.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"): sys.stdout.reconfigure(encoding="utf-8")
    data, refs = load_data()
    rows = gather(data, refs) + general_rows(json.loads(read(GENERAL)))
    known = json.loads(read(KNOWN)) if os.path.exists(os.path.join(ROOT, KNOWN)) else {}
    wrong = apply_known(rows, Tests(test_sources()), known)
    if not a.no_map:
        sources, covered, note = map_coverage()
        if sources: not_run(rows, sources, covered)
        print(note if sources else f"no 'not run' rows: {note}")
    print(report(rows, a.all))
    if wrong:
        print("\n".join(wrong))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
