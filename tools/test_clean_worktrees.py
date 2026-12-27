"""Tests for tools/clean_worktrees.py: plain `python -m unittest tools/test_clean_worktrees.py` from the repo root, no Gradle."""
import contextlib, io, os, subprocess, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import clean_worktrees as c


def git(cwd, *args):
    return subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t", *args], cwd=cwd, check=True,
                          capture_output=True, text=True).stdout.strip()


class Clean(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.addCleanup(tmp.cleanup)
        base = os.path.realpath(tmp.name)
        origin, self.root = os.path.join(base, "origin.git"), os.path.join(base, "repo")
        git(base, "init", "-q", "--bare", "-b", "main", origin)
        git(base, "init", "-q", "-b", "main", self.root)
        self.write(self.root, ".gitignore", "build/\nrules/\n.worktrees/\n")
        git(self.root, "add", "."); git(self.root, "commit", "-qm", "one")
        git(self.root, "remote", "add", "origin", origin); git(self.root, "push", "-q", "origin", "main")
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(self.root)

    def write(self, folder, name, text="x"):
        path = os.path.join(folder, name)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w") as f: f.write(text)

    def copy(self, name):
        path = os.path.join(self.root, ".worktrees", name)
        git(self.root, "worktree", "add", "-q", "-b", name, path, "origin/main")
        return path

    def commit(self, path):
        self.write(path, "new.txt"); git(path, "add", "new.txt"); git(path, "commit", "-qm", "two")
        return git(path, "rev-parse", "HEAD")

    def run_it(self, *args, merged=(), opened=(), prs=None):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            c.main(list(args), prs=prs or (lambda root: (set(merged), set(opened))))
        return out.getvalue()

    def test_a_finished_copy_goes_with_its_build_output_and_keeps_its_branch(self):
        path = self.copy("done"); self.write(path, "build/a.txt")
        self.assertIn("can go  done", self.run_it("--hours", "0"))
        self.assertTrue(os.path.exists(path))
        self.assertIn("removed done", self.run_it("--apply", "--hours", "0"))
        self.assertFalse(os.path.exists(path))
        self.assertIn("done", git(self.root, "branch", "--list", "done"))

    def test_a_squash_merged_copy_goes_and_an_unmerged_one_stays(self):
        a, b = self.copy("squashed"), self.copy("local")
        head = self.commit(a); self.write(b, "other.txt"); git(b, "add", "."); git(b, "commit", "-qm", "three")
        out = self.run_it("--apply", "--hours", "0", merged=[head])
        self.assertIn("removed squashed", out)
        self.assertIn("keep    local: commits that are not merged", out)
        self.assertTrue(os.path.exists(b))

    def test_what_exists_only_there_stays(self):
        self.write(self.copy("dirty"), "note.txt")
        self.write(self.copy("books"), "rules/book.md")
        out = self.run_it("--apply", "--hours", "0")
        self.assertIn("keep    dirty: 1 uncommitted", out)
        self.assertIn("keep    books: ignored files", out)

    def test_a_copy_in_use_stays(self):
        self.copy("fresh"); self.copy("open")
        out = self.run_it("--apply", opened=["open"])
        self.assertIn("keep    fresh: used", out)
        self.assertIn("keep    open: its pull request is open", out)

    def test_only_skips_the_idle_wait_and_touches_no_other(self):
        self.copy("mine"); other = self.copy("other")
        out = self.run_it("--apply", "--only", "mine")
        self.assertIn("removed mine", out)
        self.assertTrue(os.path.exists(other))

    def test_without_gh_nothing_goes(self):
        self.copy("done")
        self.assertIn("gh cannot list", self.run_it("--apply", "--hours", "0", prs=lambda root: None))

    def test_a_link_is_removed_and_its_target_stays(self):
        path = self.copy("linked"); target = os.path.join(os.path.dirname(self.root), "target")
        self.write(target, "keep.txt"); os.makedirs(os.path.join(path, "build"))
        link = os.path.join(path, "build", "link")
        if os.name == "nt": subprocess.run(["cmd", "/c", "mklink", "/J", link, target], check=True, capture_output=True)
        else: os.symlink(target, link)
        self.assertIn("removed linked", self.run_it("--apply", "--hours", "0"))
        self.assertFalse(os.path.exists(path))
        self.assertTrue(os.path.exists(os.path.join(target, "keep.txt")))

    @unittest.skipUnless(os.name == "nt", "Windows path limit")
    def test_long_paths_go(self):
        path = self.copy("long")
        os.makedirs("\\\\?\\" + os.path.join(path, "build", *["d" * 60] * 5))
        self.assertIn("removed long", self.run_it("--apply", "--hours", "0"))
        self.assertFalse(os.path.exists(path))


if __name__ == "__main__":
    unittest.main()
