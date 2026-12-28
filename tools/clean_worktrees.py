#!/usr/bin/env python3
"""Remove the finished copies of the repo that code threads leave behind (git worktrees).

  python tools/clean_worktrees.py                      # only lists what can go and why the rest stays
  python tools/clean_worktrees.py --apply              # removes what can go
  python tools/clean_worktrees.py --apply --only NAME  # a thread's own copy right after its merge (no idle wait)

Looks at the worktrees in .worktrees/ and at the ../tcsim-* ones, never at the main folder. A copy goes only if
all of this holds; anything else is kept and listed with the reason:
  - nothing uncommitted or untracked, and no ignored files other than build output and local settings;
  - its last commit is in origin/main or in a merged pull request, and its branch has no open pull request;
  - it is not locked, and git has not touched it for --hours (24).
The branch itself is kept. `git worktree remove` alone is not enough on Windows: it stops at long paths and leaves
the links in build/wasm/node_modules, so this finishes the job without following a link. Run it from the main folder.
"""
import argparse, json, os, stat, subprocess, sys, time

# Ignored files that a build makes again, or that are copied from the main folder
DISPOSABLE = {"build", ".gradle", ".kotlin", ".idea", "node_modules", "local.properties", "__pycache__"}


def git(*args, cwd=None, check=True):
    env = dict(os.environ, GIT_OPTIONAL_LOCKS="0")  # looking must not count as activity
    r = subprocess.run(["git", "-c", "core.longpaths=true", *args], cwd=cwd, env=env,
                       capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and r.returncode: raise RuntimeError(f"git {' '.join(args)}: {r.stderr.strip()}")
    return r


def worktrees(root):
    """The linked worktrees as dicts: path, head, branch (None when detached), locked."""
    out = []
    for block in git("worktree", "list", "--porcelain", cwd=root).stdout.strip().split("\n\n"):
        w = {"branch": None, "locked": False}
        for line in block.splitlines():
            key, _, value = line.partition(" ")
            if key == "worktree": w["path"] = os.path.normpath(value)
            elif key == "HEAD": w["head"] = value
            elif key == "branch": w["branch"] = value.removeprefix("refs/heads/")
            elif key == "locked": w["locked"] = True
        out.append(w)
    return out[1:]  # the first is the main folder


def ours(path, root):
    parent, name = os.path.split(path)
    same = lambda a, b: os.path.normcase(os.path.realpath(a)) == os.path.normcase(os.path.realpath(b))
    return same(parent, os.path.join(root, ".worktrees")) or \
        (same(parent, os.path.dirname(root)) and name.startswith("tcsim-"))


def pull_requests(root):
    """(heads of merged pull requests, branches with an open one), or None when gh cannot tell."""
    try:
        r = subprocess.run(["gh", "pr", "list", "--state", "all", "--limit", "1000", "--json", "state,headRefName,headRefOid"],
                           cwd=root, capture_output=True, text=True, encoding="utf-8")
        prs = json.loads(r.stdout) if r.returncode == 0 else None
    except (OSError, ValueError):
        prs = None
    if prs is None: return None
    return ({p["headRefOid"] for p in prs if p["state"] == "MERGED"}, {p["headRefName"] for p in prs if p["state"] == "OPEN"})


def idle_hours(path):
    d = git("rev-parse", "--absolute-git-dir", cwd=path).stdout.strip()
    files = [os.path.join(d, f) for f in ("HEAD", "index", os.path.join("logs", "HEAD"))]
    return (time.time() - max(os.path.getmtime(f) for f in files if os.path.exists(f))) / 3600


def why_keep(w, root, prs, hours):
    """The reason to keep a worktree, or None when it can go."""
    path = w["path"]
    if not os.path.exists(os.path.join(path, ".git")): return "its folder is not a working copy"
    if w["locked"]: return "locked"
    if os.path.normcase(os.path.realpath(os.getcwd()) + os.sep).startswith(os.path.normcase(os.path.realpath(path) + os.sep)):
        return "you are in it; run this from the main folder"
    changed, strange = 0, []
    for line in git("status", "--porcelain", "--ignored", cwd=path).stdout.splitlines():
        if not line.startswith("!! "): changed += 1
        elif os.path.basename(line[3:].strip('"').rstrip("/")) not in DISPOSABLE: strange.append(line[3:])
    if changed: return f"{changed} uncommitted"
    if strange: return "ignored files that are not build output: " + ", ".join(strange[:3])
    if prs is None: return "gh cannot list the pull requests"
    merged, open_branches = prs
    names = {w["branch"]}
    if w["branch"]:  # the branch on GitHub can have another name
        names.add(git("config", f"branch.{w['branch']}.merge", cwd=root, check=False).stdout.strip().removeprefix("refs/heads/"))
    if names & open_branches: return "its pull request is open"
    if w["head"] not in merged and git("merge-base", "--is-ancestor", w["head"], "origin/main", cwd=root, check=False).returncode:
        return "commits that are not merged"
    idle = idle_hours(path)
    if idle < hours: return f"used {idle:.0f} h ago"
    return None


def is_link(path):
    """A symbolic link or a Windows junction. Not any reparse point: OneDrive's own folders are reparse points too."""
    if os.path.islink(path): return True
    junction = getattr(stat, "IO_REPARSE_TAG_MOUNT_POINT", None)  # os.path.isjunction needs Python 3.12
    return junction is not None and getattr(os.lstat(path), "st_reparse_tag", None) == junction


def delete_tree(path):
    """Deletes what git left, long paths included; a link is removed, never followed."""
    full = os.path.abspath(path)
    if os.name == "nt": full = "\\\\?\\" + full
    def walk(d):
        for e in list(os.scandir(d)):
            if is_link(e.path):
                try: os.unlink(e.path)
                except OSError: os.rmdir(e.path)
            elif e.is_dir(follow_symlinks=False): walk(e.path)
            else:
                try: os.unlink(e.path)
                except PermissionError:  # read-only file
                    os.chmod(e.path, 0o666); os.unlink(e.path)
        os.rmdir(d)
    if os.path.exists(full): walk(full)


def remove(w, root):
    r = git("worktree", "remove", w["path"], cwd=root, check=False)
    # git drops its record even when it fails halfway; while the record stands it refused, so nothing may be deleted
    if any(os.path.normcase(x["path"]) == os.path.normcase(w["path"]) for x in worktrees(root)):
        raise RuntimeError(r.stderr.strip() or "git refused")
    delete_tree(w["path"])


def main(argv=None, prs=pull_requests):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--apply", action="store_true", help="remove them; without it nothing changes")
    ap.add_argument("--only", metavar="NAME", help="just the copy with this folder name, without the idle wait")
    ap.add_argument("--hours", type=float, default=24, help="idle time before a copy can go (24)")
    a = ap.parse_args(argv)
    top = git("worktree", "list", "--porcelain").stdout.splitlines()[0].removeprefix("worktree ")
    root = os.path.normpath(top)
    git("fetch", "-q", "origin", "main", cwd=root)
    found = [w for w in worktrees(root) if ours(w["path"], root) and a.only in (None, os.path.basename(w["path"]))]
    if a.only and not found: sys.exit(f"no worktree named {a.only}")
    known, gone, failed = prs(root), 0, 0
    for w in found:
        name = os.path.basename(w["path"])
        try:
            reason = why_keep(w, root, known, 0 if a.only else a.hours)
            if reason: print(f"keep    {name}: {reason}"); continue
            if a.apply: remove(w, root)
            print(("removed " if a.apply else "can go  ") + name); gone += 1
        except (OSError, RuntimeError) as e:
            print(f"FAILED  {name}: {e}"); failed += 1
    here, listed = os.path.join(root, ".worktrees"), {os.path.normcase(w["path"]) for w in worktrees(root)}
    for name in sorted(os.listdir(here)) if os.path.isdir(here) and not a.only else []:
        path = os.path.join(here, name)
        if os.path.isdir(path) and os.path.normcase(path) not in listed: print(f"check   {name}: a leftover folder git does not know")
    print(f"{gone} {'removed' if a.apply else 'can go'}, {len(found) - gone - failed} kept" + (f", {failed} failed" if failed else ""))
    return 1 if failed else 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"): sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
