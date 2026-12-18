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

    def test_spanish_only_runs_the_text_tests(self):
        self.with_catalogs('{"a": "A"}', '{"a": "A"}')
        mode, picked, _ = q.pick(["engine/src/main/resources/i18n/es.json"], "NEW", "OLD")
        self.assertEqual(("some", set(q.I18N_TESTS)), (mode, set(picked)))

    def test_a_catalog_with_another_resource_is_still_the_full_suite(self):
        self.with_catalogs('{"a": "A"}', '{"a": "A"}')
        mode, _, _ = q.pick(["engine/src/main/resources/i18n/es.json", "engine/src/main/resources/data/v1.1/models.json"], "NEW", "OLD")
        self.assertEqual("full", mode)


if __name__ == "__main__":
    unittest.main()
