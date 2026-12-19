"""Tests for tools/quicktest.py (BUILD-18): plain `python -m unittest tools/test_quicktest.py` from the repo root, no Gradle."""
import os, sys, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import quicktest as q


class TextRule(unittest.TestCase):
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
        saved = q.hunks
        q.hunks = lambda old, new, path: [[13, 1, 13, 1, ["x()", "y()"]]]
        self.addCleanup(setattr, q, "hunks", saved)
        mode, picked, _ = q.pick(["engine/src/main/resources/i18n/en.json", MapRule.F], "NEW", "OLD", MapRule.MAP)
        self.assertEqual("some", mode)
        self.assertEqual(set(q.I18N_TESTS) | {"ATest", "BTest"}, set(picked))


class MapRule(unittest.TestCase):
    """C3: the lines a change touches pick the tests that ran them; code on lines no test ran falls back to the names."""
    F = "engine/src/main/kotlin/tc/engine/sim/X.kt"
    MAP = {"commit": "M", "tests": ["ATest", "BTest", "CTest"],
           "lines": {F: [(10, 12, ["ATest"]), (13, 13, ["ATest", "BTest"]), (20, 25, ["CTest"])]}}

    def with_hunks(self, hs):
        saved = q.hunks
        q.hunks = lambda old, new, path: hs
        self.addCleanup(setattr, q, "hunks", saved)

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
        self.with_hunks([[5, 0, 6, 2, []], [8, 2, 10, 1, []], [20, 1, 20, 0, []]])
        self.assertEqual([3, 9, 10, 12, 20, 23], q.translate([3, 7, 8, 11, 20, 23], "A", "B", self.F))


class DataRule(unittest.TestCase):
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


if __name__ == "__main__":
    unittest.main()
