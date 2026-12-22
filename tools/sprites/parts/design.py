"""APP-146: the approval picture of a unit's design: the large image, its 160 px version at 4x and 1x, the parts apart and the description."""
import json, os, textwrap
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import assemble as A
import convert as C
import poses as S
import weapons as W
from paint import Painter, Pen

HERE = os.path.dirname(os.path.abspath(__file__))
BG, INK, SOFT = (112, 108, 98), (248, 242, 228), (222, 212, 192)
WEAPON = "great-sword-axe"


def font(n, bold=False):
    for f in ("segoeuib.ttf" if bold else "segoeui.ttf", "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(f, n)
        except OSError:
            pass
    return ImageFont.load_default(n)


def offsets(figure, weapon=WEAPON):
    """Step 5 on the design: the offsets every frame of the unit is drawn with"""
    return C.convert(A.draw(figure, S.idle()[0], W.WEAPONS[weapon], figure.build)[0], fit=True)[1]


def cut(px):
    ys, xs = np.nonzero(px[..., 3])
    return Image.fromarray(px[ys.min():ys.max() + 1, xs.min():xs.max() + 1])


def parts(figure, pose, weapon):
    J = S.skeleton(pose, figure.build, None, weapon)
    out = []
    for name, draw in (("head", lambda p: figure.head(p, J, pose)), ("body and coat", lambda p: figure.torso(p, J, pose)), ("near arm", lambda p: figure.near_arm(p, J, pose)),
                       ("near hand", lambda p: figure.hand(p, J, pose, "n")), ("far arm", lambda p: figure.far_arm(p, J, pose)), ("near leg", lambda p: figure.near_leg(p, J, pose)),
                       ("far leg", lambda p: figure.far_leg(p, J, pose)), ("cloak", lambda p: figure.back(p, J, pose)), ("weapon", lambda p: weapon["draw"](Pen(p, (-20, 60))))):
        p = Painter()
        draw(p)
        out.append((name, cut(p.px)))
    return out


def sheet(faction, uid, figure, folder=None):
    folder = folder or os.path.join(HERE, "..", "..", "..", "build", "app-146", "design")
    os.makedirs(folder, exist_ok=True)
    info = json.load(open(os.path.join(HERE, "units", faction + ".json"), encoding="utf8"))[uid]
    pose, weapon = S.idle()[0], W.WEAPONS[WEAPON]
    big = A.draw(figure, pose, weapon, figure.build)[0]
    small = Image.fromarray(C.convert(big, fit=True)[0])
    im = Image.new("RGB", (2560, 1480), BG)
    d = ImageDraw.Draw(im)
    d.text((60, 36), info["name"], font=font(56, True), fill=INK)
    b = cut(big)
    im.paste(b, (70, 160), b)
    d.text((70, 160 + b.height + 24), "Drawn at 1280 px", font=font(28), fill=SOFT)
    x = 690
    four = small.resize((640, 640), Image.NEAREST)
    im.paste(four, (x, 130), four)
    d.text((x, 790), "160 px, shown 4 times larger", font=font(28), fill=SOFT)
    im.paste(small, (x, 860), small)
    d.text((x, 1040), "160 px, real size", font=font(28), fill=SOFT)
    d.text((1400, 60), "From the book", font=font(36, True), fill=INK)
    y = 120
    rows = [("Build", info["build"])] + [(k.capitalize(), v) for k, v in info["has"].items()] + [("Sources", "; ".join(info["sources"]))]
    for k, v in rows:
        d.text((1400, y), k, font=font(28, True), fill=INK)
        for line in textwrap.wrap(v, 66):
            d.text((1590, y), line, font=font(28), fill=SOFT)
            y += 37
        y += 12
    d.text((900, 880), "The parts, each drawn on its own", font=font(36, True), fill=INK)
    x, y, tall = 940, 960, 0
    for name, q in parts(figure, pose, weapon):
        q = q.resize((max(1, q.width * 3 // 4), max(1, q.height * 3 // 4)), Image.NEAREST)
        if x + max(q.width, 130) > 2500:
            x, y, tall = 940, y + tall + 70, 0
        im.paste(q, (x, y), q)
        d.text((x, y + q.height + 6), name, font=font(24), fill=SOFT)
        x, tall = x + max(q.width, 130) + 50, max(tall, q.height)
    out = os.path.abspath(os.path.join(folder, uid + ".png"))
    im.save(out)
    return out
