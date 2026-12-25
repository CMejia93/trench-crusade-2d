"""Tests for tools/rule_tests.py (TEST-22): `python -m unittest tools/test_rule_tests.py` from the repo root, no Gradle."""
import os, sys, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rule_tests as rt


def rows(**rules):
    """rows(burning_shame="Burning Shame") -> the gathered rows of those rule-info entries."""
    info = {k.replace("_", "-"): {"name": v, "text": "t " + v} for k, v in rules.items()}
    return rt.gather({"rule-info": {"items": info}}, {})


def tests(body, name="a test"):
    return rt.Tests({"XTest.kt": "class XTest {\n    @Test fun `%s`() {\n%s\n    }\n}\n" % (name, body)})


class States(unittest.TestCase):
    def state(self, body, name="a test", rule="Burning Shame", **more):
        return tests(body, name).state(rows(burning_shame=rule, **more)[0])[0]

    def test_tested_by_the_name_or_by_code_that_asserts(self):
        self.assertEqual("tested", self.state("", "Burning Shame blesses"))
        self.assertEqual("tested", self.state('assertTrue("burning-shame" in side.rules)'))
        self.assertEqual("tested", self.state('val g = game("burning-shame")\n assertEquals(1, g.n) { "}" }'))

    def test_mentioned_in_a_list_a_key_or_a_comment(self):
        self.assertEqual("mentioned", self.state('val w = listOf("burning-shame")\n assertTrue(w.isNotEmpty())'))
        self.assertEqual("mentioned", self.state('val m = data.model("knight+burning-shame")\n assertNotNull(m)'))
        self.assertEqual("mentioned", self.state("// Burning Shame\n assertTrue(true)"))
        self.assertEqual("mentioned", self.state('val x = "burning-shame"'))   # asserts nothing

    def test_none(self):
        self.assertEqual("none", self.state("assertTrue(burningX)"))

    def test_accents_apostrophes_hyphens_and_action(self):
        self.assertEqual("tested", self.state("", "Yuzbasi's semi corporeal", rule="Yüzbaşı's Semi-corporeal ACTION"))

    def test_a_shared_name_needs_its_owner(self):
        info = {"items": {m: [{"name": "Artificial Life", "text": "t"}] for m in ("lion", "brazen-bull")}}
        lion, bull = rt.gather({"model-info": info}, {})
        t = tests("", "Brazen Bull, Artificial Life")
        self.assertEqual(("mentioned", "tested"), (t.state(lion)[0], t.state(bull)[0]))

    def test_left_out(self):
        info = {"items": {"a": {"name": "A (not simulated)", "text": "x"}, "b": {"name": "B", "text": "In a campaign, sold."},
                          "c": {"name": "C", "text": "x"}, "d": {"name": "D", "text": "x"}}}
        data = {"rule-info": info, "rules": {"items": [{"id": "c", "tags": ["UNMODELED"]}]}}
        self.assertEqual(["D"], [r["name"] for r in rt.gather(data, {})])


class Known(unittest.TestCase):
    def test_a_renamed_test_fails_and_a_reason_counts(self):
        t = tests("", "other name")
        found = rows(burning_shame="Burning Shame")
        self.assertEqual([], rt.apply_known(found, t, {"burning-shame": "XTest.other name"}))
        self.assertEqual("tested", found[0]["state"])
        self.assertEqual(1, len(rt.apply_known(found, t, {"burning-shame": "XTest.old name"})))
        self.assertEqual([], rt.apply_known(found, t, {"burning-shame": "text only: nothing to run"}))


class NotRun(unittest.TestCase):
    def test_a_line_of_the_branch_no_test_ran(self):
        src = 'fun f() {\n    if ("burning-shame" in s) {\n        a()\n        // c\n    }\n}\n'
        found = rows(burning_shame="Burning Shame")
        rt.apply_known(found, tests("", "Burning Shame"), {})
        rt.not_run(found, {"G.kt": src}, {"G.kt": {1, 2, 3}})
        self.assertEqual("tested", found[0]["state"])
        rt.not_run(found, {"G.kt": src}, {"G.kt": {1, 2}})
        self.assertEqual(("not run", ["G.kt:3"]), (found[0]["state"], found[0]["missed"]))


if __name__ == "__main__":
    unittest.main()
