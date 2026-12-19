#!/usr/bin/env python3
"""Build the progress dashboard's data files from the project docs.

Reads 03-backlog.md, 06-findings.md, 07-phone-tests.md, 08-solved.md and
02-audit-status.md from the repo's docs/ folder (and .git/logs/HEAD for the
times) and writes two JSON files to the output folder: items.json (every backlog item, finding, phone test and
solved item, one row each) and audits.json (the audit status table).

Usage: python3 -I build_data.py <repo docs/ folder> [output folder]
The repo's docs/ copies are the only source; outputs default to /tmp/dashboard-out.
Then upload both files to the dashboard (see README.md in this folder).
"""
import json
import os
import re
import sys
from datetime import date, datetime, timedelta, timezone

LIMA = timezone(timedelta(hours=-5))  # America/Lima: UTC-5 all year, no daylight saving

HERE = os.path.dirname(os.path.abspath(__file__))
if len(sys.argv) < 2:
    sys.exit("usage: build_data.py <repo docs/ folder> [output folder, default /tmp/dashboard-out]")
ROOT = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else "/tmp/dashboard-out"
os.makedirs(OUT, exist_ok=True)

ITEM = re.compile(r"^- \*\*([A-Z]+-\d+[a-z]?)\*\*\s*(?:\[([A-Z]+)\])?\s*(.*)$")
PLAN = re.compile(r"docs/plans/([\w.\-]+\.md)")
TEST = re.compile(r"^###\s+(.+?):\s*(.+)$")
ID = re.compile(r"\b([A-Z]+-\d+[a-z]?)\b")


def read(name):
    with open(os.path.join(ROOT, name), encoding="utf-8") as f:
        return f.read()


def split_paren(rest):
    """Split '(where/status ...): description' into its two parts."""
    rest = rest.strip()
    if not rest.startswith("("):
        return "", rest.lstrip(": ")
    depth = 0
    for i, ch in enumerate(rest):
        depth += ch == "("
        depth -= ch == ")"
        if depth == 0:
            return rest[1:i], rest[i + 1:].lstrip(": ").strip()
    return rest[1:], ""


def strip_md(s):
    return re.sub(r"[`*]", "", s).strip()


def first_sentence(s, limit=160):
    s = strip_md(s)
    for stop in (" Done:", " Plan:"):
        if stop in s:
            s = s.split(stop)[0]
    m = re.match(r"(.+?[.!?])(\s|$)", s)
    s = m.group(1) if m else s
    s = s.rstrip(".")
    return s if len(s) <= limit else s[: limit - 1].rstrip() + "…"


def grab(label, s):
    m = re.search(label + r":\s*(.+?)(?=\s(?:Done|Left|Plan):|;|$)", strip_md(s), re.I)
    if not m:
        return ""
    v = m.group(1).strip().rstrip(".")
    while v.endswith(")") and v.count(")") > v.count("("):
        v = v[:-1].rstrip(" .")
    return v


def list_items(text, state_fn):
    rows = []
    for line in text.splitlines():
        m = ITEM.match(line)
        if not m:
            continue
        iid, lane, rest = m.groups()
        paren, desc = split_paren(rest)
        while desc.startswith("("):
            more, desc = split_paren(desc)
            paren += "; " + more
        plan = PLAN.search(line)
        if not plan and rows and re.search(r"Plan: (the )?same file", line):
            plan = rows[-1]["plan"] and re.search("(.*)", rows[-1]["plan"])
        rows.append({
            "key": "",
            "id": iid,
            "section": re.match(r"[A-Z]+", iid).group(0),
            "lane": lane or "",
            "state": state_fn(paren, desc),
            "title": first_sentence(desc),
            "done": grab("Done", desc),
            "left": grab("Left", desc) or grab("Left", paren),
            "note": strip_md(paren),
            "plan": plan.group(1) if plan else "",
            "date": item_date(line, plan),
        })
    return rows


DATE = re.compile(r"\b(20\d\d-\d\d-\d\d)\b")


def item_date(line, plan):
    """The date an item was done, planned or found: first YYYY-MM-DD in its line, else its plan's date prefix."""
    m = DATE.search(strip_md(line))
    if m:
        return m.group(1)
    if plan:
        m = re.match(r"(\d{4}-\d\d-\d\d)", plan.group(1))
        if m:
            return m.group(1)
    return ""


def backlog_state(paren, desc):
    text = (paren + " " + desc).lower()
    return "In progress" if re.search(r"\bdone\b|done:", text) else "Planned"


def phone_tests(text):
    rows, group = [], ""
    lines = text.splitlines()
    for i, line in enumerate(lines):
        if line.startswith("## "):
            group = line[3:].strip()
        m = TEST.match(line)
        if not m:
            continue
        head, title = m.groups()
        ids = ID.findall(head)
        src = ""
        for nxt in lines[i + 1:i + 3]:
            if nxt.startswith("From:"):
                src = strip_md(nxt[5:]).rstrip(".")
        steps = 0
        for nxt in lines[i + 1:]:
            if nxt.startswith("#"):
                break
            steps += bool(re.match(r"^\d+\.", nxt))
        rows.append({
            "key": "",
            "id": head.strip(),
            "section": re.match(r"[A-Z]+", ids[0]).group(0) if ids else "",
            "lane": "PHONE",
            "state": "Phone test",
            "title": strip_md(title),
            "done": "",
            "left": f"{steps} steps",
            "note": (group + (" · from " + src if src else "")).strip(),
            "plan": "",
            "date": (DATE.search(src) or [None, ""])[1] if src else "",
        })
    return rows


REFLOG_LINE = re.compile(r"^\S+ (\S+) .*? (\d{9,11}) ([+-]\d{4})\t(.*)$")
ITEM_REF = re.compile(r"\b([A-Z]+-\d+)(?!\d)")


def commit_times(docs_dir):
    """(item base id, unix time, tz offset, subject) for every commit in the repo's reflog, if it is there."""
    path = os.path.join(os.path.dirname(os.path.abspath(docs_dir)), ".git", "logs", "HEAD")
    if not os.path.exists(path):
        return []
    out = []
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            m = REFLOG_LINE.match(line.rstrip("\n"))
            if not m or not m.group(4).startswith("commit"):
                continue
            subject = m.group(4).split(":", 1)[-1].strip()
            ts, tz = int(m.group(2)), m.group(3)
            for ref in set(ITEM_REF.findall(subject)):
                out.append((ref, ts, tz, subject))
    return out


def local_stamp(ts, tz):
    """Date and time in Lima (Christian's zone), whatever zone the commit recorded (a cloud commit says +0000)."""
    t = datetime.fromtimestamp(ts, tz=LIMA)
    return t.strftime("%Y-%m-%d"), t.strftime("%H:%M")


def add_timing(rows, docs_dir):
    commits = commit_times(docs_dir)
    for r in rows:
        base = re.match(r"[A-Z]+-\d+", r["id"])
        r["startDate"] = r["startTime"] = r["endDate"] = r["endTime"] = r["duration"] = ""
        if not base:
            continue
        mine = [(ts, tz) for ref, ts, tz, _ in commits if ref == base.group(0)]
        if not mine:
            continue
        first, last = min(mine), max(mine)
        r["startDate"], r["startTime"] = local_stamp(*first)
        r["endDate"], r["endTime"] = local_stamp(*last)
        r["commits"] = len(mine)
        if len(mine) == 1:
            r["duration"] = "one commit"
        else:
            mins = (last[0] - first[0]) // 60
            d, h, m = mins // 1440, (mins % 1440) // 60, mins % 60
            r["duration"] = (f"{d} d " if d else "") + (f"{h} h " if h or d else "") + f"{m} min"


HEX = re.compile(r"\b[0-9a-f]{7,40}\b")
EXPLICIT = re.compile(r"started (.+?), resolved (.+?)(?: Lima)?, elapsed ([^,)]+)(?:, active ([^)]+))?")
SHORT = re.compile(r"(?:([A-Z][a-z]{2}) (\d{1,2}))?(?: ?(\d{1,2}):(\d{2}) ([AP]M))?$")


def lima_stamp(stamp, done, start=None):
    """(date, HH:MM) in Lima for an 08 time: the short form (`Dec 19 4:33 AM`, `4:40 AM`,
    `Dec 18`) or an ISO stamp with offset. A short time without a date takes the start's date;
    the year comes from the done date (a December start for a January done is the year before)."""
    m = SHORT.match(stamp.strip())
    if m and (m.group(1) or m.group(3)):
        if m.group(1):
            month = datetime.strptime(m.group(1), "%b").month
            year = done.year - (1 if month > done.month else 0)
            d = date(year, month, int(m.group(2)))
        else:
            d = start or done
        if not m.group(3):
            return d.strftime("%Y-%m-%d"), "", d
        h = int(m.group(3)) % 12 + (12 if m.group(5) == "PM" else 0)
        return d.strftime("%Y-%m-%d"), f"{h:02d}:{m.group(4)}", d
    t = datetime.fromisoformat(stamp)
    if t.tzinfo:
        t = t.astimezone(LIMA)
    return t.strftime("%Y-%m-%d"), t.strftime("%H:%M"), t.date()


def solved_sources(docs_dir):
    """Per solved item: its explicit times (if its line has them) and the commit hashes its line lists."""
    path = os.path.join(docs_dir, "08-solved.md")
    out = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"^- \*\*([A-Z]+-\d+[a-z]?)\*\*", line)
            if not m:
                continue
            paren = line.split("(", 1)[1] if "(" in line else ""
            head = paren.split("):", 1)[0]
            ex = EXPLICIT.search(head)
            dm = re.search(r"done (\d{4}-\d{2}-\d{2})", head)
            hashes = [h for h in HEX.findall(head) if not h.isdigit()]
            out[m.group(1)] = {
                "explicit": ex.groups() if ex else None,
                "done": date.fromisoformat(dm.group(1)) if dm else None,
                "hashes": hashes,
            }
    return out


def hash_commits(docs_dir):
    """(short-hash-prefix, unix time, tz) for every commit in the reflog, keyed by the new commit's hash."""
    path = os.path.join(os.path.dirname(os.path.abspath(docs_dir)), ".git", "logs", "HEAD")
    res = []
    if not os.path.exists(path):
        return res
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            m = REFLOG_LINE.match(line.rstrip("\n"))
            if m and m.group(4).startswith("commit"):
                res.append((m.group(1), int(m.group(2)), m.group(3)))
    return res


def set_span(r, stamps, elapsed=None):
    """stamps: list of (unix, tz). Fills start, end and duration from the earliest and latest."""
    first, last = min(stamps), max(stamps)
    r["startDate"], r["startTime"] = local_stamp(*first)
    r["endDate"], r["endTime"] = local_stamp(*last)
    if elapsed:
        r["duration"] = elapsed
    elif first == last:
        r["duration"] = "one commit"
    else:
        mins = (last[0] - first[0]) // 60
        d, h, m = mins // 1440, (mins % 1440) // 60, mins % 60
        r["duration"] = (f"{d} d " if d else "") + (f"{h} h " if h or d else "") + f"{m} min"


def add_solved_timing(rows, docs_dir):
    """Solved items: explicit times from their 08 line when written, else the commits their line lists."""
    sources = solved_sources(docs_dir)
    reflog = hash_commits(docs_dir)
    for r in rows:
        if r["state"] != "Solved":
            continue
        src = sources.get(r["id"])
        if not src:
            continue
        if src["explicit"]:
            started, resolved, elapsed, active = src["explicit"]
            done = src["done"] or date.today()
            r["startDate"], r["startTime"], first = lima_stamp(started, done)
            r["endDate"], r["endTime"], _ = lima_stamp(resolved, done, first)
            r["duration"] = f"elapsed {elapsed.strip()}" + (f" (active {active.strip()})" if active else "")
            continue
        stamps = [(ts, tz) for h, ts, tz in reflog if any(h.startswith(x) or x.startswith(h[:7]) and h.startswith(x[:len(h)]) for x in src["hashes"])]
        if stamps:
            set_span(r, stamps)


def audits(text):
    rows = []
    for line in text.splitlines():
        if not line.startswith("| ") or line.startswith("| Area") or line.startswith("|---"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 4:
            continue
        status = strip_md(cells[1])
        rows.append({
            "area": strip_md(cells[0]),
            "status": status,
            "kind": status.split(" (")[0],
            "doc": strip_md(cells[2]),
        })
    return rows


def main():
    solved = list_items(read("08-solved.md").split("## Solved", 1)[-1], lambda p, d: "Solved")
    planned = list_items(read("03-backlog.md"), backlog_state)
    findings = list_items(read("06-findings.md").split("## Findings", 1)[-1], lambda p, d: "Finding")
    tests = phone_tests(read("07-phone-tests.md"))
    items = solved + planned + findings + tests
    add_timing(items, ROOT)
    add_solved_timing(items, ROOT)
    for r in items:
        r["key"] = r["state"] + ": " + r["id"]
    with open(__file__, encoding="utf-8") as f:
        code = f.read()
    now = datetime.now(LIMA).replace(microsecond=0).isoformat()
    meta = [
        {"label": "build_data.py", "value": code, "type": "code", "lang": "python"},
        {"label": "Input", "value": "03-backlog.md, 06-findings.md, 07-phone-tests.md, 08-solved.md"},
        {"label": "Built", "value": now},
    ]
    with open(os.path.join(OUT, "items.json"), "w", encoding="utf-8") as f:
        json.dump({"rows": items, "meta": meta}, f, ensure_ascii=False, indent=1)
    ameta = [meta[0], {"label": "Input", "value": "02-audit-status.md"}, meta[2]]
    with open(os.path.join(OUT, "audits.json"), "w", encoding="utf-8") as f:
        json.dump({"rows": audits(read("02-audit-status.md")), "meta": ameta}, f, ensure_ascii=False, indent=1)
    counts = {}
    for r in items:
        counts[r["state"]] = counts.get(r["state"], 0) + 1
    print(now, counts)


if __name__ == "__main__":
    main()
