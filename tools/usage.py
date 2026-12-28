#!/usr/bin/env python3
"""Where the tokens and the waiting of Claude Code threads went (BUILD-44), from the session files kept on this PC.

  python tools/usage.py [--since 2026-12-28]     # sessions that started on that day or later (UTC)

Reads ~/.claude/projects, the folders of this repo and its worktrees. Prints numbers only, never message text, names or paths
(the repo is public). Work done in the cloud leaves no file here and is not counted. Weights against a fresh input token: cache
read 0.1, cache write 1.25 (5 minutes) or 2 (one hour), output 5; they are assumed to follow the published price ratios, and how
the plan's limits count them is not known. The split of single-action calls and of waits is by simple patterns, so compare runs of
this script with each other rather than with hand counts.
"""
import argparse, collections, datetime, glob, json, os, re, statistics, subprocess, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHELL = ("Bash", "PowerShell")
TALK = ("post_message", "update_progress_checklist", "send_message", "edit_message", "set_thread_resolved", "no_reply_needed", "react")
BUILD = re.compile(r"runtests\.py|gradlew|quicktest\.py --run|gh run watch|gh pr checks")
TESTS = re.compile(r"runtests\.py|gradlew|quicktest\.py --run")
EDIT = re.compile(r"write_text|\.write\(|open\([^)]*['\"][wa]b?['\"]|\bcat\s*>|sed -i|Set-Content")
LOOK = re.compile(r"^\s*(?:(?:tools/grep\.sh|grep|rg|cat|sed -n|ls|head|tail|wc|git (?:log|show|status|diff)|python3? tools/(?:codemap|data)\.py)\b)")
LOOP = re.compile(r"\b(?:while|until)\b|\bfor\b[^\n]*;\s*do\b|\bfor\s*\(")
RESULT = re.compile(r"^[\d,]+ passed, [\d,]+ failed(?:, [\d,]+ skipped)?, (\d+) s(?:, waited (\d+) s)?", re.M)
NOTICE_ID = re.compile(r"<tool-use-id>([^<]+)</tool-use-id>")


def project_dirs():
    """This repo's session folders: the main copy's, its worktrees' and the tcsim-* copies beside it."""
    out = subprocess.run(["git", "rev-parse", "--git-common-dir"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
    main = os.path.dirname(os.path.abspath(os.path.join(ROOT, out or ".git")))
    enc = lambda p: re.sub(r"[^A-Za-z0-9]", "-", p)
    starts = (enc(main), enc(os.path.join(os.path.dirname(main), "tcsim")))
    base = os.path.expanduser("~/.claude/projects")
    return [d for d in glob.glob(os.path.join(base, "*")) if os.path.basename(d).startswith(starts)]


def when(o):
    t = o.get("timestamp")
    return datetime.datetime.fromisoformat(t.replace("Z", "+00:00")) if t else None


def text_of(content):
    if isinstance(content, str): return content
    return "\n".join(b.get("text", "") for b in content or [] if isinstance(b, dict))


def rows(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            try: yield json.loads(line)
            except ValueError: pass


class Totals:
    def __init__(self):
        self.tokens = collections.Counter()     # kind -> weighted tokens
        self.single = collections.Counter()     # kind of one-thing call -> weighted
        self.hours = collections.Counter()      # what was waited for -> seconds
        self.seen, self.prs, self.starts, self.sessions = set(), set(), [], []
        self.calls = self.pictures = self.loops = self.runs = 0
        self.picture_cost = self.carried = self.loop_s = self.test_job_s = self.run_s = self.queued_s = 0


def cost(u):
    made = u.get("cache_creation") or {}
    short = made.get("ephemeral_5m_input_tokens", 0)
    return {"fresh input": u.get("input_tokens", 0), "cache reads": 0.1 * u.get("cache_read_input_tokens", 0),
            "cache writes": 1.25 * short + 2 * (u.get("cache_creation_input_tokens", 0) - short), "output": 5 * u.get("output_tokens", 0)}


def one_thing(tools, stop):
    """Which kind of single action a call was, or None."""
    if not tools: return "a turn's closing words" if stop == "end_turn" else None
    if len(tools) > 1: return None
    name, args = tools[0]
    if any(name.endswith(t) for t in TALK): return "a message or checklist by itself"
    if name in ("Read", "Grep", "Glob"): return "a single read or search"
    if name in ("Edit", "Write"): return "a single edit"
    if name not in SHELL: return None
    cmd = args.get("command", "")
    if BUILD.search(cmd): return None if EDIT.search(cmd) else "a single build, test or CI wait"
    if EDIT.search(cmd): return "a single edit"
    steps = [s for s in re.split(r"&&|;|\n", cmd) if s.strip() and not s.strip().startswith("cd ")]
    return "a single read or search" if steps and all(LOOK.match(s) or s.strip().startswith("echo ") for s in steps) else None


def wait_loop(cmd):
    return bool(LOOP.search(cmd) and re.search(r"sleep", cmd, re.I) and re.search(r"gradle|java", cmd, re.I))


def read_session(path, t, main):
    calls, ran, results = {}, {}, []   # message id -> [usage, tool uses, stop reason]; tool use id -> (time, call id, command, background)
    pictured, compacted, last, last_kind, last_call = set(), 0, None, None, None
    for o in rows(path):
        kind, at = o.get("type"), when(o)
        if kind == "pr-link": t.prs.add(o.get("prUrl"))
        if kind == "system" and o.get("subtype") == "compact_boundary": compacted += 1
        if kind == "assistant":
            m = o.get("message") or {}
            key, u = m.get("id") or o.get("requestId"), m.get("usage")
            if not u or key in t.seen: continue   # a resumed or forked session repeats the old calls
            call = calls.setdefault(key, [u, {}, None])
            call[0], call[2] = u, m.get("stop_reason") or call[2]
            for b in m.get("content") or []:
                if b.get("type") != "tool_use": continue
                args = b.get("input") or {}
                call[1][b["id"]] = (b["name"], args)
                ran[b["id"]] = (at, key, args.get("command", ""), bool(args.get("run_in_background")))
            if last and at and (last_kind == "user" or key == last_call): t.hours["Claude thinking and writing"] += (at - last).total_seconds()
            if at: last, last_kind, last_call = at, "assistant", key
        elif kind == "user":
            content = (o.get("message") or {}).get("content")
            done = [b for b in content if isinstance(b, dict) and b.get("type") == "tool_result"] if isinstance(content, list) else []
            if done:
                for b in done:
                    use = b.get("tool_use_id")
                    start, key, cmd, background = ran.get(use, (None, None, "", False))
                    inner = b.get("content")
                    images = sum(x.get("type") == "image" for x in inner if isinstance(x, dict)) if isinstance(inner, list) else 0
                    if images and key: t.pictures += images; pictured.add(key)
                    results.append(text_of(inner))
                    if start and at and not background:
                        secs = (at - start).total_seconds()
                        t.hours["a command or tool running in the turn"] += secs
                        if wait_loop(cmd): t.loops += 1; t.loop_s += secs
                if at: last, last_kind = at, "user"
                continue
            text = text_of(content)
            origin = o.get("origin") or {}
            job = text.startswith("<task-notification")
            message = job or origin.get("kind") == "human" or text.startswith(("<relay", "<wake", "<project_claude"))
            if not message: continue
            if job:
                results.append(text)
                for use in NOTICE_ID.findall(text):
                    start, _, cmd, background = ran.get(use, (None, None, "", False))
                    if not (start and at and background): continue
                    if wait_loop(cmd): t.loops += 1; t.loop_s += (at - start).total_seconds()
                    elif TESTS.search(cmd): t.test_job_s += (at - start).total_seconds()
            if last and at and last_kind == "assistant":
                t.hours["a background job (tests, builds, CI, games)" if job else "Christian or the coordinator"] += (at - last).total_seconds()
            if at: last, last_kind = at, "user"
    for line, secs, queued in {m.group(0, 1, 2) for text in results for m in RESULT.finditer(text)}:   # read twice, counted once
        t.runs += 1; t.run_s += int(secs); t.queued_s += int(queued or 0)
    spent, start_size = 0, None
    for key, (u, tools, stop) in calls.items():
        t.seen.add(key)
        parts = cost(u)
        all_of_it = sum(parts.values())
        t.tokens.update(parts)
        spent += all_of_it
        size = sum(u.get(k, 0) for k in ("input_tokens", "cache_read_input_tokens", "cache_creation_input_tokens"))
        if start_size is None: start_size = size
        t.carried += 0.1 * min(start_size, u.get("cache_read_input_tokens", 0))
        thing = one_thing(list(tools.values()), stop)
        if thing: t.single[thing] += all_of_it
        if key in pictured: t.picture_cost += all_of_it
    t.calls += len(calls)
    if main and calls:
        t.starts.append(start_size)
        t.sessions.append((spent, compacted))


def first_day(path):
    for o in rows(path):
        at = when(o)
        if at: return at.date()
    return None


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--since", type=datetime.date.fromisoformat, help="only sessions that started on this day or later (YYYY-MM-DD)")
    a = ap.parse_args()
    t = Totals()
    for d in project_dirs():
        for path in sorted(glob.glob(os.path.join(d, "*.jsonl")), key=os.path.getmtime):
            day = first_day(path)
            if not day or a.since and day < a.since: continue
            read_session(path, t, True)
            for sub in glob.glob(os.path.join(path[:-6], "subagents", "*.jsonl")): read_session(sub, t, False)
    total = sum(t.tokens.values())
    if not total: print("no sessions found"); return 1
    share = lambda x: f"{100 * x / total:4.1f}%"
    print(f"{len(t.sessions)} sessions, {t.calls:,} model calls, {total / 1e6:,.1f} M weighted tokens")
    print("\nWhere the usage goes")
    for k, v in t.tokens.most_common(): print(f"  {share(v)}  {k}")
    print(f"  {share(t.carried)}  carrying each thread's starting context (median {statistics.median(t.starts):,.0f} tokens)")
    heavy = [s for s, c in t.sessions if c >= 4]
    print(f"  {share(sum(heavy))}  in the {len(heavy)} sessions compacted 4 times or more"
          f" ({sum(c > 0 for _, c in t.sessions)} were compacted at all, {sum(c for _, c in t.sessions)} times in all)")
    print("\nCalls that did one thing")
    for k, v in t.single.most_common(): print(f"  {share(v)}  {k}")
    print(f"  {share(t.picture_cost)}  calls that read pictures ({t.pictures:,} read)")
    print("\nHours, added up over threads that ran side by side")
    for k, v in t.hours.most_common(): print(f"  {v / 3600:7.1f}  waiting for {k}" if k.startswith(("a background", "Christian")) else f"  {v / 3600:7.1f}  {k}")
    print(f"  {t.test_job_s / 3600:7.1f}  background test and build jobs, start to notice")
    print(f"  {t.run_s / 3600:7.1f}  in {t.runs} test runs that printed a time, and {t.queued_s / 3600:.1f} queued by runtests.py")
    print(f"  {t.loop_s / 3600:7.1f}  in {t.loops} hand-written wait loops for Gradle")
    print(f"\n{len(t.prs)} pull requests linked" + (f", {total / len(t.prs) / 1e6:,.1f} M weighted tokens each" if t.prs else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
