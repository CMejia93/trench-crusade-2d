"""Tests for tools/quicktest.py (BUILD-18): plain `python -m unittest tools/test_quicktest.py` from the repo root, no Gradle."""
import contextlib, datetime, io, json, os, shutil, subprocess, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import quicktest as q


def stub(case, name, value):
    case.addCleanup(setattr, q, name, getattr(q, name))
    setattr(q, name, value)


class Stubbed(unittest.TestCase):
    """The rules tests below use made-up commits: nothing is newer than their map."""
    def setUp(self):
        stub(self, "newer_tests", lambda m, rev: ([], []))


class TextRule(Stubbed):
    """C1: a change only to the text catalogs runs the text tests, unless an English text was reworded."""

    def with_catalogs(self, old, new):
        files = {("engine/src/main/resources/i18n/en.json", "OLD"): old, ("engine/src/main/resources/i18n/en.json", "NEW"): new}
        saved = q.read
        q.read = lambda path, rev: files.get((path, rev))
        self.addCleanup(setattr, q, "read", saved)

    def test_added_or_removed_keys_run_the_text_tests(self):
        self.with_catalogs('{"a": "A", "b": "B"}', '{"a": "A", "c": "C"}')
        mode, picked, _ = q.pick(["engine/src/main/resources/i18n/en.json", "engine/src/main/resources/i18n/es.json"], "NEW", "OLD")
        self.assertEqual("some", mode)
        self.assertEqual(set(q.I18N_TESTS), set(picked))

    def test_a_reworded_english_text_runs_the_full_suite(self):
        self.with_catalogs('{"a": "A"}', '{"a": "Another A"}')
        mode, _, notes = q.pick(["engine/src/main/resources/i18n/en.json"], "NEW", "OLD")
        self.assertEqual("full", mode)
        self.assertTrue(any("reworded" in n for n in notes))

    def test_a_reworded_screen_text_runs_the_text_tests(self):
        self.with_catalogs('{"ui.a": "A", "b": "B"}', '{"ui.a": "Another A", "b": "B"}')
        mode, picked, _ = q.pick(["engine/src/main/resources/i18n/en.json"], "NEW", "OLD")
        self.assertEqual(("some", set(q.I18N_TESTS)), (mode, set(picked)))

    def test_spanish_only_runs_the_text_tests(self):
        self.with_catalogs('{"a": "A"}', '{"a": "A"}')
        mode, picked, _ = q.pick(["engine/src/main/resources/i18n/es.json"], "NEW", "OLD")
        self.assertEqual(("some", set(q.I18N_TESTS)), (mode, set(picked)))

    def test_a_catalog_with_another_resource_is_still_the_full_suite(self):
        self.with_catalogs('{"a": "A"}', '{"a": "A"}')
        mode, _, _ = q.pick(["engine/src/main/resources/i18n/es.json", "engine/src/main/resources/data/v1.1/models.json"], "NEW", "OLD")
        self.assertEqual("full", mode)

    def test_new_keys_with_a_code_change_add_the_text_tests_to_its_pick(self):
        self.with_catalogs('{"a": "A"}', '{"a": "A", "b": "B"}')
        stub(self, "hunks", lambda old, new, path: [[13, 1, 13, 1, ["x()", "y()"]]] if new is None or new == "NEW" else [])
        mode, picked, _ = q.pick(["engine/src/main/resources/i18n/en.json", MapRule.F], "NEW", "OLD", MapRule.MAP)
        self.assertEqual("some", mode)
        self.assertEqual(set(q.I18N_TESTS) | {"ATest", "BTest"}, set(picked))


class MapRule(Stubbed):
    """C3: the lines a change touches pick the tests that ran them; code on lines no test ran falls back to the names."""
    F = "engine/src/main/kotlin/tc/engine/sim/X.kt"
    MAP = {"commit": "M", "tests": ["ATest", "BTest", "CTest"],
           "lines": {F: [(10, 12, ["ATest"]), (13, 13, ["ATest", "BTest"]), (20, 25, ["CTest"])]}}

    def with_hunks(self, hs):
        stub(self, "hunks", lambda old, new, path: hs if new != "M" else [])

    def test_changed_lines_pick_the_tests_that_ran_them(self):
        self.with_hunks([[13, 1, 13, 2, ["    x()", "    y()"]]])
        got, fallback = q.map_pick(self.F, self.MAP, None, "HEAD")
        self.assertEqual({"ATest", "BTest"}, set(got)); self.assertFalse(fallback)

    def test_a_pure_insertion_takes_the_lines_on_each_side(self):
        self.assertEqual([12, 13], q.old_lines([12, 0, 13, 3, []]))
        self.with_hunks([[12, 0, 13, 3, ["    z()"]]])
        got, _ = q.map_pick(self.F, self.MAP, None, "HEAD")
        self.assertEqual({"ATest", "BTest"}, set(got))

    def test_a_comment_on_uncovered_lines_picks_nothing(self):
        self.with_hunks([[16, 1, 16, 1, ["// old words", "// new words"]]])
        self.assertEqual(({}, False), q.map_pick(self.F, self.MAP, None, "HEAD"))

    def test_code_on_uncovered_lines_falls_back_to_the_names(self):
        self.with_hunks([[3, 1, 3, 1, ["const val LIMIT = 3", "const val LIMIT = 4"]]])
        self.assertEqual(({}, True), q.map_pick(self.F, self.MAP, None, "HEAD"))

    def test_a_file_not_in_the_map_falls_back_to_the_names(self):
        self.assertEqual(({}, True), q.map_pick("engine/src/main/kotlin/tc/engine/New.kt", self.MAP, None, "HEAD"))

    def test_lines_move_through_the_changes_between_two_commits(self):
        # 2 lines inserted after line 5, lines 8-9 replaced by 1 line, line 20 deleted
        stub(self, "hunks", lambda old, new, path: [[5, 0, 6, 2, []], [8, 2, 10, 1, []], [20, 1, 20, 0, []]])
        self.assertEqual([3, 9, 10, 12, 20, 23], q.translate([3, 7, 8, 11, 20, 23], "A", "B", self.F))


class DataRule(Stubbed):
    """BUILD-19: a data JSON change picks the classes that read the entries it changes, those that read the whole file, and the
    tests that open the data files themselves."""
    F = "engine/src/main/resources/data/v1.1/weapons.json"
    MAP = {"commit": "M", "tests": [], "lines": {},
           "data": {"weapons.json": {"*": ["AllTest"], "rifle": ["RifleTest"], "pistol": ["PistolTest"], "new-gun": ["MissTest"]}}}
    OLD = '{"rulesVersion": "1.1", "items": [{"id": "rifle", "attacks": 1}, {"id": "pistol", "attacks": 1}]}'

    def with_files(self, new, old=OLD):
        files = {(self.F, "M"): old, (self.F, "HEAD"): old, (self.F, None): new}
        saved, saved_open = q.read, q.tests_opening_data
        q.read = lambda path, rev: files.get((path, rev))
        q.tests_opening_data = lambda rev: ["OpensTest"]
        self.addCleanup(setattr, q, "read", saved)
        self.addCleanup(setattr, q, "tests_opening_data", saved_open)

    def test_entries_by_id_in_lists_and_by_key_in_objects(self):
        e = q.entries('{"rulesVersion": "1.1", "items": {"a": {"text": "A"}, "b": [{"name": "B"}]}, "list": [{"id": "c"}]}')
        self.assertEqual({"#rulesVersion", "a", "b", "c"}, set(e))

    def test_a_changed_entry_picks_its_readers_and_the_whole_file_readers(self):
        self.with_files(self.OLD.replace('"pistol", "attacks": 1', '"pistol", "attacks": 2'))
        mode, picked, notes = q.pick([self.F], None, "HEAD", self.MAP)
        self.assertEqual(("some", {"PistolTest", "AllTest", "OpensTest"}), (mode, set(picked)))
        self.assertTrue(any("1 entries changed: pistol" in n for n in notes))

    def test_a_removed_entry_picks_its_readers(self):
        self.with_files('{"rulesVersion": "1.1", "items": [{"id": "rifle", "attacks": 1}]}')
        self.assertEqual({"PistolTest", "AllTest", "OpensTest"}, set(q.pick([self.F], None, "HEAD", self.MAP)[1]))

    def test_an_added_entry_picks_the_lookups_that_missed_it(self):
        self.with_files(self.OLD.replace(']}', ', {"id": "new-gun"}]}'))
        self.assertEqual({"MissTest", "AllTest", "OpensTest"}, set(q.pick([self.F], None, "HEAD", self.MAP)[1]))

    def test_a_value_outside_the_entries_picks_every_reader(self):
        self.with_files(self.OLD.replace('"1.1"', '"1.2"'))
        self.assertEqual({"RifleTest", "PistolTest", "AllTest", "MissTest", "OpensTest"}, set(q.pick([self.F], None, "HEAD", self.MAP)[1]))

    def test_unparseable_json_runs_the_full_suite(self):
        self.with_files(self.OLD[:-3])
        mode, _, notes = q.pick([self.F], None, "HEAD", self.MAP)
        self.assertEqual("full", mode)
        self.assertTrue(any("not valid JSON" in n for n in notes))

    def test_a_file_the_map_has_no_reads_of_runs_the_full_suite(self):
        self.with_files(self.OLD)
        self.assertEqual("full", q.pick(["engine/src/main/resources/data/v1.1/models.json"], None, "HEAD", self.MAP)[0])

    def test_a_map_without_data_reads_keeps_the_full_suite(self):
        self.with_files(self.OLD.replace('"attacks": 1}]', '"attacks": 2}]'))
        self.assertEqual("full", q.pick([self.F], None, "HEAD", {k: v for k, v in self.MAP.items() if k != "data"})[0])

    def test_a_past_commit_compares_with_its_parent(self):
        files = {(self.F, "C^"): self.OLD, (self.F, "C"): self.OLD.replace('"rifle", "attacks": 1', '"rifle", "attacks": 3')}
        saved, saved_open = q.read, q.tests_opening_data
        q.read = lambda path, rev: files.get((path, rev))
        q.tests_opening_data = lambda rev: []
        self.addCleanup(setattr, q, "read", saved)
        self.addCleanup(setattr, q, "tests_opening_data", saved_open)
        self.assertEqual({"RifleTest", "AllTest"}, set(q.pick([self.F], "C", "C^", self.MAP)[1]))


SRC = "engine/src/main/kotlin/tc/engine/sim/X.kt"
TESTS = "engine/src/test/kotlin/tc/engine/sim/"


def a_test(name, slow=False):
    return ('@Tag("slow")\n' if slow else "") + f"class {name} {{\n    @Test fun `it works`() {{}}\n}}\n"


class Repo(unittest.TestCase):
    """A real git repository in a temporary folder."""

    def setUp(self):
        self.root = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, self.root, True)
        stub(self, "ROOT", self.root)
        self.git("init", "-q", "-b", "main")
        self.write(SRC, "".join(f"fun f{i}() = {i}\n" for i in range(1, 21)))
        self.write(TESTS + "ATest.kt", a_test("ATest"))
        self.write(TESTS + "BTest.kt", a_test("BTest"))
        self.start = self.commit("start")

    def git(self, *args):
        return subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t", *args], cwd=self.root,
                              capture_output=True, text=True, check=True).stdout.strip()

    def write(self, path, text):
        full = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "w", encoding="utf-8") as f: f.write(text)

    def commit(self, msg):
        self.git("add", "-A"); self.git("commit", "-q", "-m", msg)
        return self.git("rev-parse", "HEAD")

    def edit_line(self, n, text):
        with open(os.path.join(self.root, SRC), encoding="utf-8") as f: lines = f.read().split("\n")
        lines[n - 1] = text
        self.write(SRC, "\n".join(lines))

    def map(self, commit, **more):
        return {"commit": commit, "tests": ["ATest", "BTest"], "lines": {SRC: [(3, 3, ["ATest"]), (10, 10, ["BTest"])]}, **more}

    def pick(self, m, rev=None, base="HEAD"):
        return q.pick(q.changed_files(base, None) if rev is None else [SRC], rev, base, m)

class InARepo(Repo):
    """BUILD-29: tests newer than the map, the change's own lines, maps from other commits."""

    def test_a_class_committed_after_the_map_is_picked(self):
        self.write(TESTS + "NewTest.kt", a_test("NewTest")); self.commit("new test")
        self.edit_line(3, "fun f3() = 33")
        _, picked, _ = self.pick(self.map(self.start))
        self.assertEqual({"ATest", "NewTest"}, set(picked))
        self.assertEqual("newer than the map", picked["NewTest"])

    def test_edited_and_untracked_classes_are_picked_and_deleted_ones_are_not(self):
        self.write(TESTS + "BTest.kt", a_test("BTest") + "// edited\n")
        os.remove(os.path.join(self.root, TESTS + "ATest.kt"))
        self.commit("edit and delete")
        self.write(TESTS + "UntrackedTest.kt", a_test("UntrackedTest"))
        self.assertEqual(["BTest", "UntrackedTest"], sorted(q.newer_tests(self.map(self.start), None)[0]))

    def test_slow_classes_newer_than_the_map_are_named_not_run(self):
        self.write(TESTS + "SlowTest.kt", a_test("SlowTest", slow=True)); self.commit("slow")
        self.edit_line(3, "fun f3() = 33")
        _, picked, notes = self.pick(self.map(self.start))
        self.assertNotIn("SlowTest", picked)
        self.assertTrue(any("SlowTest" in n for n in notes))

    def test_every_class_of_a_file_is_picked(self):
        self.write(TESTS + "BTest.kt", a_test("BTest") + a_test("SecondTest"))
        _, picked, _ = self.pick(self.map(self.start))
        self.assertEqual({"BTest", "SecondTest"}, set(picked))

    def test_classes_whose_tests_failed_when_the_map_was_built_are_always_picked(self):
        self.edit_line(3, "fun f3() = 33")
        _, picked, _ = self.pick(self.map(self.start, failed=["BTest"]))
        self.assertEqual({"ATest", "BTest"}, set(picked))

    def test_a_commit_on_main_after_the_map_is_not_part_of_the_change(self):
        self.edit_line(10, "fun f10() = 100"); self.commit("someone else's change")
        self.edit_line(3, "fun f3() = 33")
        _, picked, _ = self.pick(self.map(self.start))
        self.assertEqual({"ATest"}, set(picked))

    def test_lines_of_the_base_are_moved_to_the_maps_commit(self):
        self.write(SRC, "// a\n// b\n" + q.read(SRC, None)); self.commit("two lines on top")
        self.edit_line(5, "fun f3() = 33")
        _, picked, _ = self.pick(self.map(self.start))
        self.assertEqual({"ATest"}, set(picked))

    def test_a_map_from_a_sibling_commit_is_used(self):
        self.git("checkout", "-q", "-b", "other")
        self.write(SRC, "// a\n" + q.read(SRC, None))
        sibling = self.commit("on a branch")
        self.git("checkout", "-q", "main")
        self.write(q.MAP, '{"commit": "%s", "built": "2026-12-22T10:00:00Z", "tests": [], "files": {}}' % sibling)
        m, note = q.load_map()
        self.assertEqual((sibling, None), (m["commit"], note))
        self.edit_line(3, "fun f3() = 33")
        m = {"commit": sibling, "tests": ["ATest"], "lines": {SRC: [(4, 4, ["ATest"])]}}
        self.assertEqual({"ATest"}, set(self.pick(m)[1]))

    def test_a_missing_commit_picks_by_names(self):
        self.write(q.MAP, '{"commit": "0123abc", "built": "2026-12-22T10:00:00Z", "tests": [], "files": {}}')
        m, note = q.load_map()
        self.assertIsNone(m)
        self.assertIn("0123abc", note)

    def test_base_of_a_branch_is_the_merge_base(self):
        self.git("checkout", "-q", "-b", "work")
        self.edit_line(3, "fun f3() = 33"); self.commit("mine")
        self.git("checkout", "-q", "main")
        self.edit_line(10, "fun f10() = 100"); self.commit("theirs")
        self.git("checkout", "-q", "work")
        self.assertEqual(self.start, q.merge_base("main"))
        _, picked, _ = self.pick(self.map(self.start), base=q.merge_base("main"))
        self.assertEqual({"ATest"}, set(picked))

    def test_the_newer_of_the_built_and_the_downloaded_map_wins(self):
        text = '{"commit": "%s", "built": "%s", "tests": ["%s"], "files": {}}'
        self.write(q.MAP, text % (self.start, "2026-12-21T23:00:00-05:00", "Local"))
        self.write(q.DOWNLOADED, text % (self.start, "2026-12-22T08:00:00Z", "Night"))
        self.assertEqual(["Night"], q.load_map()[0]["tests"])
        self.write(q.MAP, text % (self.start, "2026-12-22T09:00:00Z", "Local"))
        self.assertEqual(["Local"], q.load_map()[0]["tests"])

    def test_download_at_most_every_six_hours_and_offline_keeps_the_local_map(self):
        calls = []
        def fetch(url):
            calls.append(url)
            return b'{"commit": "x", "built": "2026-12-22T08:00:00Z", "tests": [], "files": {}}'
        self.assertIsNone(q.download_map(fetch, now=1000.0))
        self.assertIsNone(q.download_map(fetch, now=1000.0 + 5 * 3600))
        self.assertEqual(1, len(calls))
        def offline(url): raise OSError("no network")
        self.assertIn("no network", q.download_map(offline, now=1000.0 + 7 * 3600))
        self.assertTrue(os.path.exists(os.path.join(self.root, q.DOWNLOADED)))
        def broken(url): return b"<html>"
        self.assertIsNotNone(q.download_map(broken, now=1000.0 + 14 * 3600))
        self.assertIn('"commit": "x"', q.read(q.DOWNLOADED, None))

    def test_the_map_check_names_the_quick_classes_it_lacks(self):
        self.write(TESTS + "SlowTest.kt", a_test("SlowTest", slow=True))
        self.write(TESTS + "BaseTest.kt", "abstract class Base {\n    @Test fun t() {}\n}\n\nclass PartTest : Base()\n")
        self.assertEqual(["BTest", "PartTest"], q.missing_from_map({"tests": ["ATest"]}))


class LongCommand(unittest.TestCase):
    """BUILD-38: a command Windows would cut off keeps to something that runs."""
    def test_a_short_list_keeps_its_filters(self):
        notes = []
        cmd = q.command("some", {"ATest": "", "SlowTest": ""}, {"SlowTest": "class"}, notes)
        self.assertEqual(["gradlew", ":engine:test", "--tests", "*.ATest", ":engine:testAll", "--tests", "*.SlowTest"], cmd)
        self.assertEqual([], notes)

    def test_400_quick_classes_run_the_whole_quick_suite(self):
        notes = []
        picked = {f"Some{i:03d}Test": "" for i in range(400)}
        self.assertEqual(["gradlew", ":engine:test"], q.command("some", picked, {}, notes))
        self.assertIn("whole quick suite", notes[0])
        picked["SlowTest"] = ""
        self.assertEqual(["gradlew", ":engine:test", ":engine:testAll", "--tests", "*.SlowTest"], q.command("some", picked, {"SlowTest": "class"}, []))

    def test_a_slow_list_that_does_not_fit_is_named_and_never_all_of_test_all(self):
        slow = {f"Slow{i:03d}Test": "" for i in range(400)}
        for picked in (slow, {"ATest": "", **slow}):
            notes = []
            cmd = q.command("some", picked, {c: "class" for c in slow}, notes)
            self.assertNotIn(":engine:testAll", cmd)
            self.assertIn(":engine:test", cmd)
            self.assertIn("also run", notes[0]); self.assertIn("Slow399Test", notes[0])


class Focus(Repo):
    """BUILD-30: --focus keeps the 60% of the mapped classes that run the fewest main lines; CI never uses it."""
    MAP = {"commit": "M", "tests": [], "lines": {SRC: [(1, 9, ["BigTest"]), (3, 3, ["SmallTest", "MidTest", "WideTest", "BigTest"]),
                                                        (4, 5, ["MidTest"]), (4, 7, ["WideTest"])]}}

    def test_the_classes_that_run_the_fewest_lines_stay(self):
        picked = {c: "runs X.kt:3" for c in ["BigTest", "MidTest", "SmallTest", "WideTest"]}
        kept, left = q.focus(picked, self.MAP)
        self.assertEqual((["MidTest", "SmallTest", "WideTest"], ["BigTest"]), (sorted(kept), left))
        self.assertEqual(4, len(picked))   # the full pick is not touched

    def test_changed_newer_failed_text_and_data_classes_always_stay(self):
        always = {"ChangedTest": "changed test", "NewTest": "newer than the map", "FailedTest": "failed when the map was built",
                  "TrTest": "text catalog changed", "GunTest": "reads weapons.json:rifle"}
        kept, left = q.focus({"SmallTest": "runs X.kt:3", "BigTest": "runs X.kt:3", "MidTest": "runs X.kt:3", **always}, self.MAP)
        self.assertEqual(set(always) | {"SmallTest", "MidTest"}, set(kept)); self.assertEqual(["BigTest"], left)

    def test_a_class_picked_by_name_that_the_map_lacks_goes_last(self):
        kept, left = q.focus({"NamedTest": "names f3 from X.kt", "BigTest": "runs X.kt:3"}, {**self.MAP, "tests": []})
        self.assertEqual((2, []), (len(kept), left))   # 60% of 2, rounded up
        kept, left = q.focus({"NamedTest": "names f3 from X.kt", "BigTest": "runs X.kt:3", "MidTest": "runs X.kt:3"}, self.MAP)
        self.assertEqual(["NamedTest"], left)

    def run_main(self, *args):
        stub(self, "download_map", lambda *a: None)
        out = io.StringIO()
        saved = sys.argv; sys.argv = ["quicktest.py", *args]
        try:
            with contextlib.redirect_stdout(out): self.assertEqual(0, q.main())
        finally: sys.argv = saved
        return out.getvalue()

    def with_a_map(self):
        tests = [f"T{i}Test" for i in range(5)]
        for t in tests: self.write(TESTS + t + ".kt", a_test(t))
        at = self.commit("tests")
        ranges = [[3, 3, [0, 1, 2, 3, 4]]] + [[10, 10 + i, [i]] for i in range(5)]
        self.write(q.MAP, json.dumps({"commit": at, "built": "2026-12-22T10:00:00Z", "tests": tests, "files": {SRC: ranges}}))
        self.edit_line(3, "fun f3() = 33")

    def test_the_option_says_what_it_leaves_to_ci_and_the_default_runs_all(self):
        self.with_a_map()
        out = self.run_main("--focus")
        self.assertIn("focus: 2 of 5 mapped classes left to CI", out)
        self.assertNotIn("*.T4Test", out); self.assertIn("*.T0Test", out)
        out = self.run_main()
        self.assertNotIn("focus", out); self.assertIn("*.T4Test", out)

    def test_without_a_map_nothing_is_left_out(self):
        self.edit_line(3, "fun f3() = 33")
        self.write(TESTS + "ATest.kt", a_test("ATest").replace("{}", "{ f3() }"))
        out = self.run_main("--focus", "--no-map")
        self.assertIn("--focus needs the coverage map", out); self.assertIn("*.ATest", out)


class Untested(Repo):
    """BUILD-30 (Christian, 2026-12-23): a change to engine code that has no test says so."""

    def notes(self, m=None):
        return q.untested(q.changed_files("HEAD", None), None, "HEAD", m or self.map(self.start))

    def test_new_code_that_no_test_names_is_listed(self):
        self.write(SRC, q.read(SRC, None) + "fun brandNew() = 1\nprivate fun helper() = 2\n")
        notes = self.notes()
        self.assertTrue(any("no test names" in n and "brandNew" in n for n in notes), notes)
        self.assertFalse(any("helper" in n for n in notes))   # private: only reached through others
        self.assertTrue(any("no test was added or edited" in n for n in notes))

    def test_new_code_with_its_test_says_nothing(self):
        self.write(SRC, q.read(SRC, None) + "fun brandNew() = 1\n")
        self.write(TESTS + "NewTest.kt", a_test("NewTest").replace("{}", "{ brandNew() }"))
        self.assertEqual([], self.notes())

    def test_an_edited_function_that_no_test_runs_is_listed(self):
        self.edit_line(5, "fun f5() = 55")
        self.assertTrue(any("no quick test runs" in n and "f5" in n for n in self.notes()))

    def test_an_edited_function_that_a_test_runs_only_asks_for_a_test(self):
        self.edit_line(3, "fun f3() = 33")
        notes = self.notes()
        self.assertEqual(1, len(notes)); self.assertIn("no test was added or edited", notes[0])

    def test_a_function_written_after_the_map_is_not_called_untested(self):
        self.write(SRC, q.read(SRC, None) + "fun later() = 1\n"); self.commit("after the map")
        self.edit_line(21, "fun later() = 2")
        self.assertFalse(any("no quick test runs" in n for n in self.notes()))

    def test_comments_and_other_files_say_nothing(self):
        self.write(SRC, "// words\n" + q.read(SRC, None)); self.write("docs/a.md", "x")
        self.assertEqual([], self.notes())


class CiPick(Repo):
    """BUILD-29: what a pull request runs (ci.yml): the mapped classes, or the whole suite."""
    NOW = datetime.datetime(2026, 12, 23, 8, 0, tzinfo=datetime.timezone.utc)

    def change(self, path, text):
        self.write(path, text); self.commit("change")
        return q.git("rev-parse", "HEAD^").strip()

    def ci(self, base, built="2026-12-22T08:00:00Z", m=True):
        got = self.map(self.start, built=built) if m else None
        return q.ci_pick(base, "HEAD", got, self.NOW)

    def test_a_code_change_runs_its_classes_and_the_text_tests(self):
        base = self.change(SRC, q.read(SRC, None).replace("fun f3() = 3\n", "fun f3() = 33\n"))
        classes, why = self.ci(base)
        self.assertEqual(set(q.I18N_TESTS) | {"ATest"}, set(classes))
        self.assertIn("ATest", classes)

    def test_slow_classes_are_left_to_the_nightly_run(self):
        base = self.change(TESTS + "SlowTest.kt", a_test("SlowTest", slow=True))
        self.assertNotIn("SlowTest", self.ci(base)[0])

    def test_no_map_and_an_old_map_run_everything(self):
        base = self.change(SRC, q.read(SRC, None).replace("fun f3() = 3\n", "fun f3() = 33\n"))
        self.assertEqual((None, "no coverage map"), self.ci(base, m=False))
        classes, why = self.ci(base, built="2026-12-15T07:00:00Z")
        self.assertIsNone(classes); self.assertIn("7 days", why)

    def test_the_picker_the_workflows_and_build_files_run_everything(self):
        for path in ("tools/quicktest.py", ".github/workflows/ci.yml", "settings.gradle.kts", "engine/build.gradle.kts",
                     "gradle/wrapper/gradle-wrapper.properties", "gradlew", "engine/slow-shards.txt",
                     "engine/src/testmap/java/tc/testmap/MapReport.java", "app/src/main/assets/sprites/a.png"):
            base = self.change(path, f"changed {path}\n")
            classes, why = self.ci(base)
            self.assertIsNone(classes, path); self.assertIn(path, why)

    def test_a_core_file_without_line_coverage_runs_everything(self):
        base = self.change("engine/src/main/resources/other.txt", "x\n")
        self.assertIsNone(self.ci(base)[0])

    def test_app_and_docs_changes_still_run_the_text_tests(self):
        base = self.change("app/src/commonMain/kotlin/A.kt", "fun a() = 1\n")
        self.assertEqual(set(q.I18N_TESTS), set(self.ci(base)[0]))

    def test_the_android_app_module_needs_the_app_compile_and_no_engine_test(self):   # BUILD-36
        for path in ("androidApp/build.gradle.kts", "androidApp/src/main/AndroidManifest.xml"):
            mode, picked, notes = q.pick([path], None)
            self.assertEqual(("none", {}), (mode, picked), path)
            self.assertTrue(any(":app:compileDebugKotlin" in n for n in notes), path)

    def test_an_error_in_the_pick_runs_everything(self):
        classes, why = q.ci_pick("no-such-commit", "HEAD", self.map(self.start, built="2026-12-22T08:00:00Z"), self.NOW)
        self.assertIsNone(classes); self.assertIn("failed", why)


if __name__ == "__main__":
    unittest.main()
