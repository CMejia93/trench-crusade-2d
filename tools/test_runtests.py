"""Tests for tools/runtests.py and tools/sheet.py (BUILD-44): `python -m unittest tools/test_runtests.py` from the repo root, no Gradle.
The sheet tests need Pillow and are skipped without it (on the PC: `py -3.12 -m unittest tools/test_runtests.py`)."""
import json, os, shutil, subprocess, sys, tempfile, unittest
TOOLS = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, TOOLS)
import runtests as r
try: from PIL import Image
except ImportError: Image = None

# a run of runtests.py whose Gradle is a script that notes when it starts and ends
DRIVER = """import sys
sys.path.insert(0, {tools!r})
import runtests as r
r.ROOT, r.LOG, r.POLL = {tmp!r}, {tmp!r} + "/" + sys.argv[1] + ".log", 0.1
r.lock_dir = lambda: {tmp!r}
r.other_gradle = lambda: False
fake = "import time; f = open({marks!r}, 'a'); f.write('start '); f.flush(); time.sleep(1); f.write('end ')"
r.gradle_exe = lambda: [sys.executable, "-c", fake]
sys.argv = ["runtests.py", ":engine:test"] + sys.argv[2:]
sys.exit(r.main())
"""


class Queue(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)
        self.marks = os.path.join(self.tmp, "marks").replace("\\", "/")
        self.driver = os.path.join(self.tmp, "driver.py")
        with open(self.driver, "w", encoding="utf-8") as f: f.write(DRIVER.format(tools=TOOLS, tmp=self.tmp, marks=self.marks))

    def start(self, *args):
        return subprocess.Popen([sys.executable, self.driver, *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)

    def read_marks(self):
        with open(self.marks) as f: return f.read().split()

    def test_two_runs_do_not_overlap(self):
        runs = [self.start("a"), self.start("b")]
        out = [p.communicate(timeout=60)[0] for p in runs]
        self.assertEqual(["start", "end", "start", "end"], self.read_marks(), out)
        self.assertEqual(1, sum("waiting for the build slot: process" in o for o in out), out)
        self.assertTrue(all("waited " in o for o in out), out)
        self.assertFalse(os.path.exists(os.path.join(self.tmp, "runtests.lock")))
        self.assertEqual([], os.listdir(os.path.join(self.tmp, "runtests-queue")))

    def test_a_dead_lock_is_taken_over(self):
        gone = subprocess.Popen([sys.executable, "-c", ""]); gone.wait()
        os.makedirs(os.path.join(self.tmp, "runtests-queue"))
        for path in ("runtests.lock", os.path.join("runtests-queue", "00000000000000000001-1")):
            with open(os.path.join(self.tmp, path), "w") as f: json.dump({"pid": gone.pid, "born": 1, "folder": "x", "since": "00:00"}, f)
        out = self.start("a").communicate(timeout=60)[0]
        self.assertNotIn("waiting", out)
        self.assertEqual(["start", "end"], self.read_marks(), out)

    def test_no_wait_leaves_with_a_message(self):
        me = {"pid": os.getpid(), "born": r.started(os.getpid()), "folder": "here", "since": "00:00"}
        with open(os.path.join(self.tmp, "runtests.lock"), "w") as f: json.dump(me, f)
        p = self.start("a", "--no-wait")
        out = p.communicate(timeout=60)[0]
        self.assertEqual(1, p.returncode)
        self.assertIn("build slot taken", out)
        self.assertFalse(os.path.exists(self.marks))
        self.assertTrue(os.path.exists(os.path.join(self.tmp, "runtests.lock")))


@unittest.skipUnless(Image, "needs Pillow")
class Sheet(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)

    def shot(self, name, size, colour):
        path = os.path.join(self.tmp, name)
        img = Image.new("RGB", size, colour)
        img.putpixel((1, 2), (1, 2, 3))
        img.save(path)
        return path

    def sheet(self, *shots):
        out = os.path.join(self.tmp, "sheet.png")
        p = subprocess.run([sys.executable, os.path.join(TOOLS, "sheet.py"), out, *shots], capture_output=True, text=True)
        return out, p

    def assert_holds(self, sheet, shots):
        with Image.open(sheet) as img:
            whole = img.convert("RGB")
        for path in shots:
            with Image.open(path) as one:
                colour = one.getpixel((0, 0))
                box = next((x, y) for y in range(whole.height) for x in range(whole.width) if whole.getpixel((x, y)) == colour)
                self.assertEqual(one.tobytes(), whole.crop((*box, box[0] + one.width, box[1] + one.height)).tobytes(), path)

    def test_every_screenshot_keeps_its_pixels(self):
        shots = [self.shot("a.png", (300, 500), (200, 0, 0)), self.shot("b.png", (400, 250), (0, 200, 0))]
        out, p = self.sheet(*shots)
        self.assertEqual(0, p.returncode, p.stderr)
        self.assert_holds(out, shots)

    def test_four_that_do_not_fit_a_row_make_a_grid(self):
        shots = [self.shot(f"{i}.png", (900, 600), (200, i * 40, 0)) for i in range(4)]
        out, p = self.sheet(*shots)
        self.assertEqual(0, p.returncode, p.stderr)
        with Image.open(out) as whole: self.assertLessEqual(max(whole.size), 2576)
        self.assert_holds(out, shots)

    def test_a_fifth_is_refused(self):
        shot = self.shot("a.png", (50, 50), (200, 0, 0))
        out, p = self.sheet(*[shot] * 5)
        self.assertNotEqual(0, p.returncode)
        self.assertIn("four", p.stderr)
        self.assertFalse(os.path.exists(out))

    def test_too_large_says_to_make_two(self):
        shots = [self.shot(f"{i}.png", (1200, 1900), (200, i * 40, 0)) for i in range(2)]
        out, p = self.sheet(*shots)
        self.assertNotEqual(0, p.returncode)
        self.assertIn("two pictures", p.stderr)
        self.assertFalse(os.path.exists(out))


if __name__ == "__main__":
    unittest.main()
