"""APP-146: `python test_parts.py` checks the conversion step by step, the skeletons and the pose table."""
import io, math, os, tempfile, unittest
import numpy as np
from PIL import Image
import assemble as A
import convert as C
import design as D
import paint
import poses as S
import sultanate as U
import weapons as W


def blank(n=160):
    return np.zeros((n, n, 4), np.uint8)


def px(*cells, n=160, c=(90, 60, 40, 255)):
    a = blank(n)
    for x, y in cells:
        a[y, x] = c
    return a


def weapons_of(row):
    """the weapons a row can be played with; the rows that are not attacks carry the melee default"""
    return [w for w in W.WEAPONS.values() if w["row"] == row] or [W.WEAPONS["great-sword-axe"], W.WEAPONS["sword-axe"]]


class Convert(unittest.TestCase):
    def test_step1_nearest_keeps_the_pixel_at_the_middle_of_each_block(self):
        src = np.random.default_rng(1).integers(0, 256, (1280, 1280, 4), np.uint8)
        self.assertTrue((C.resample(src) == src[4::8, 4::8]).all())
        src = np.random.default_rng(2).integers(0, 256, (100, 230, 4), np.uint8)
        out = C.resample(src)
        for x, y in ((0, 0), (77, 31), (159, 159)):
            self.assertTrue((out[y, x] == src[math.floor((y + 0.5) * 100 / 160), math.floor((x + 0.5) * 230 / 160)]).all())

    def test_step1_offsets_and_mirror(self):
        a = px((10, 20))
        self.assertEqual(255, C.resample(a, 3, -2)[18, 13, 3])
        self.assertEqual(1, int((C.resample(a, 3, -2)[..., 3] > 0).sum()))
        self.assertEqual(255, C.resample(a, 0, 0, True)[20, 149, 3])
        self.assertEqual(255, C.resample(a, 4, 0, True)[20, 153, 3])
        self.assertEqual(0, int(C.resample(a, -11, 0)[..., 3].max()))

    def test_step2_keys_at_the_threshold_and_not_past_it(self):
        def left(v, mode):
            return int(C.chroma(px((5, 5), c=(v, v, v, 255)), mode)[5, 5, 3])
        self.assertEqual([0, 255], [left(18, "black"), left(19, "black")])
        self.assertEqual([0, 255], [left(237, "white"), left(236, "white")])
        self.assertEqual([0, 0, 255], [left(18, "both"), left(237, "both"), left(120, "both")])
        self.assertEqual([255, 255, 255], [left(18, "white"), left(237, "black"), left(0, None)])
        self.assertEqual(255, C.chroma(px((5, 5), c=(0, 0, 19, 255)), "black")[5, 5, 3])

    def test_step3_alpha_127_goes_and_128_stays(self):
        a = blank()
        a[0, 0], a[0, 1] = (9, 9, 9, 127), (9, 9, 9, 128)
        self.assertEqual([0, 255], [int(v) for v in C.cutoff(a)[0, :2, 3]])

    def test_step4_the_outline_is_one_pixel_on_four_sides_and_does_not_spread(self):
        a = C.outline(px((50, 50), (0, 0)))
        self.assertEqual({(50, 49), (49, 50), (51, 50), (50, 51), (50, 50), (0, 0), (1, 0), (0, 1)}, {(int(x), int(y)) for y, x in zip(*np.nonzero(a[..., 3]))})
        self.assertEqual((14, 10, 16, 255), tuple(int(v) for v in a[49, 50]))
        self.assertEqual((90, 60, 40, 255), tuple(int(v) for v in a[50, 50]))

    def test_step5_centres_the_box_and_stands_it_on_row_158(self):
        for cells in (((10, 20), (15, 60)), ((100, 90), (104, 100)), ((3, 150), (150, 157))):
            a, (ox, oy) = C.convert(px(*cells), fit=True)
            ys, xs = np.nonzero(a[..., 3])
            self.assertEqual(158, ys.max())
            self.assertLessEqual(abs((int(xs.min()) + int(xs.max())) / 2 - 79.5), 0.5)
        self.assertEqual((0, 0), C.align(blank()))

    def test_rounding_is_javascripts(self):
        self.assertEqual([1, 2, 3, -2, -3], [C.rnd(v) for v in (0.5, 1.5, 2.5, -2.5, -2.51)])

    def test_step6_tints(self):
        c = (100, 200, 3, 255)
        self.assertEqual([216, 241, 192, 255], C.tint(px((1, 1), c=c), "flash")[1, 1].tolist())
        self.assertEqual([178, 50, 1, 255], C.tint(px((1, 1), c=c), "rage")[1, 1].tolist())
        self.assertEqual(0, int(C.tint(blank(), "flash").max()))

    def test_step7_a_gif_keeps_few_colours_exactly_and_cuts_many(self):
        a = blank()
        a[20:30, 20:40] = (200, 30, 40, 255)
        b = np.random.default_rng(3).integers(0, 256, (160, 160, 4), np.uint8)
        b[..., 3] = 255
        f = os.path.join(tempfile.mkdtemp(), "t.gif")
        C.gif([a, b], f, 100)
        with open(f, "rb") as h:
            im = Image.open(io.BytesIO(h.read()))
        self.assertEqual(2, im.n_frames)
        one = np.asarray(im.convert("RGB"))
        self.assertEqual(([200, 30, 40], [28, 27, 34]), (one[25, 25].tolist(), one[0, 0].tolist()))
        im.seek(1)
        two = np.asarray(im.convert("RGB")).astype(int)
        self.assertLessEqual(len(np.unique(two.reshape(-1, 3), axis=0)), 256)
        self.assertLess(np.abs(two - b[..., :3]).mean(), 30)


class Skeleton(unittest.TestCase):
    def test_every_limb_of_the_appendages_is_there_and_no_other(self):
        for ap in ({}, dict(arms=4), dict(arms=6, wings=2), dict(wings=4, tails=1), dict(tails=3)):
            want = dict(S.APPENDAGES, **ap)
            for row in S.BIPED.values():
                for pose in row():
                    J = S.skeleton(pose, appendages=ap)
                    kinds = [n.split("_")[1] for n, _ in J["limbs"]]
                    self.assertEqual([want["arms"], want["legs"], want["wings"], want["tails"]], [kinds.count(k) for k in ("arm", "leg", "wing", "tail")])
                    for _, chain in J["limbs"]:
                        for k in chain:
                            self.assertTrue(all(math.isfinite(v) for v in J[k]))
        with self.assertRaises(NotImplementedError):
            S.skeleton(S.P(), appendages=dict(legs=4))

    def test_bones_keep_their_length(self):
        b = S.BUILD
        for name, row in S.BIPED.items():
            for i, pose in enumerate(row()):
                J = S.skeleton(pose)
                for s in "nf":
                    for p, q, n in (("_hip", "_knee", b["thigh"]), ("_knee", "_ank", b["shin"]), ("_sh", "_elb", b["upper"]), ("_elb", "_hand", b["fore"])):
                        self.assertAlmostEqual(n, math.dist(J[s + p], J[s + q]), delta=0.01, msg=f"{name} {i} {s}{q}")

    def test_a_part_lands_on_its_joints(self):
        J = S.skeleton(S.P())
        for a, b in (("n_hip", "n_knee"), ("f_elb", "f_hand"), ("n_sh", "n_elb")):
            pen, n = paint.bone(paint.Painter(), J, a, b)
            self.assertLess(math.dist(pen.world((0, 0)), J[a]), 1)
            self.assertLess(math.dist(pen.world((n, 0)), J[b]), 1)

    def test_standing_feet_stay_on_the_ground_and_nothing_goes_under_it(self):
        for name, row in S.BIPED.items():
            for i, pose in enumerate(row()):
                J = S.skeleton(pose)
                for s, z in (("n", 0), ("f", S.DEPTH)):
                    x, h, a = pose["f" + s]
                    a_, (kx, ky) = math.radians(a), J[s + "_ank"]
                    for u, v in ((9.8, -4), (-3.6, -4)):                       # the toes and the heel
                        self.assertGreaterEqual(ky + u * math.sin(a_) + v * math.cos(a_), -0.6, f"{name} {i}: foot {s} under the ground")
                    self.assertGreaterEqual(h, 0, f"{name} {i}")
                    self.assertGreaterEqual(J[s + "_knee"][1], 1, f"{name} {i}: knee")
                    if a == 0:                       # the leg reaches: the ankle was not pulled off its foot
                        self.assertLess(math.dist(J[s + "_ank"], (x, h + z + S.BUILD["ankle"])), 1, f"{name} {i}: foot {s}")

    def test_both_hands_hold_a_two_handed_weapon(self):
        for name, row in S.BIPED.items():
            for w in weapons_of(name):
                for i, pose in enumerate(row()):
                    if pose["hf"] == "grip":
                        J = S.skeleton(pose, weapon=w)
                        a = math.radians(J["a_weapon"])
                        at = (J["weapon"][0] + math.cos(a) * w["off"], J["weapon"][1] + math.sin(a) * w["off"])
                        self.assertLess(math.dist(J["f_hand"], at), 3.5, f"{name} {i} {w['name']}")

    def test_a_free_far_hand_stays_on_its_side_of_the_chest(self):
        """it is drawn behind the chest in every frame, so a pose that takes it across would make it vanish or pass through"""
        for name, row in S.BIPED.items():
            for i, pose in enumerate(row()):
                if pose["hf"] != "grip":
                    J = S.skeleton(pose)
                    self.assertGreater(J["f_hand"][0] - J["f_sh"][0], -2.5, f"{name} {i}")

    def test_rows(self):
        for name, row in S.BIPED.items():
            n = len(row())
            self.assertLessEqual(n, 8, name)
            self.assertGreater(S.FPS[name], 0)
            for e, f in S.EVENTS.get(name, {}).items():
                self.assertIn(f, range(n), f"{name} {e}")


class Drawing(unittest.TestCase):
    def test_nothing_leaves_the_canvas(self):
        for fig in [A.Mannequin()] + [make() for make in U.UNITS.values()]:
            ox = D.offsets(fig)[0] * paint.U if fig.build else 0
            for name, row in S.BIPED.items():
                for w in weapons_of(name):
                    for i, pose in enumerate(row()):
                        a = A.draw(fig, pose, w, fig.build)[0][..., 3] > 0
                        a = a[:, max(0, -ox):paint.BIG - max(0, ox)]       # what the design's offset pushes out of the frame is cut
                        edge = a[0].any() or a[-1].any() or a[:, 0].any() or a[:, -1].any()
                        self.assertFalse(edge, f"{name} {i} {w['name']}")

    def test_the_same_input_gives_the_same_bytes(self):
        man, pose, w = A.Mannequin(), S.fight2h()[3], W.WEAPONS["great-sword-axe"]
        def png():
            f = io.BytesIO()
            Image.fromarray(A.frame(man, pose, w)).save(f, "PNG")
            return f.getvalue()
        self.assertEqual(png(), png())

    def test_edges_are_hard(self):
        a = A.draw(A.Mannequin(), S.P(), W.WEAPONS["jezzail"])[0]
        self.assertEqual({0, 255}, set(np.unique(a[..., 3]).tolist()))
        self.assertLess(len(np.unique(a.reshape(-1, 4), axis=0)), 40)

    def test_every_unit_stands_on_its_anchor(self):
        for uid, make in U.UNITS.items():
            fig = make()
            a, _ = C.convert(A.draw(fig, S.idle()[0], W.WEAPONS["great-sword-axe"], fig.build)[0], fit=True)
            ys, xs = np.nonzero(a[..., 3])
            self.assertEqual(158, ys.max(), uid)
            self.assertLessEqual(abs(xs.mean() - 80), 5, uid)              # SpriteAtlasTest's limit at 160 px


if __name__ == "__main__":
    unittest.main()
