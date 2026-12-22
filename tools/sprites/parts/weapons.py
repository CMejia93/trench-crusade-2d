"""APP-146: the weapons, drawn once each and shared by every unit. Original designs from the books' text.
A weapon's own coordinates: x runs along it from the near hand (0, 0) to the point or the muzzle, y is its upper side (a blade's back, a gun's
sights). `reach`: from the hand to the tip; `off`: where the far hand holds it; `row`: the pose row that uses it."""
from paint import Mat

STEEL = Mat((146, 152, 164), (84, 88, 106), (196, 202, 208), (240, 243, 240))
IRON = Mat((84, 86, 98), (50, 50, 64), (126, 130, 142))
WOOD = Mat((122, 78, 46), (76, 46, 34), (162, 110, 66))
BRASS = Mat((186, 142, 62), (120, 82, 40), (232, 196, 108), (255, 238, 176))
LEATHER = Mat((92, 60, 42), (58, 36, 30), (128, 88, 60))
GREEN = Mat((86, 94, 62), (54, 58, 44), (122, 130, 84))
FIRE = [(232, 88, 26), (252, 168, 48), (255, 240, 186)]
WEAPONS = {}


def weapon(name, reach, row, off=-7, **kw):
    def add(fn):
        WEAPONS[name] = dict(name=name, reach=reach, off=off, row=row, draw=fn, **kw)
        return fn
    return add


def flash(at, y=0.0, size=1.0):
    """a muzzle flash: three flat tongues"""
    def fn(p):
        for k, c in zip((1.0, 0.72, 0.42), FIRE):
            k *= size
            p.area([(at, y - 1.2, 1), (at + 5 * k, y - 5.5 * k, 1), (at + 6 * k, y - 2 * k, 1), (at + 14 * k, y - 0.4, 1), (at + 6 * k, y + 2 * k, 1), (at + 5 * k, y + 6 * k, 1), (at, y + 1.2, 1)], c, smooth=False)
    return fn


def box(x0, y0, x1, y1):
    return [(x0, y0, 1), (x1, y0, 1), (x1, y1, 1), (x0, y1, 1)]


def shaft(p, x0, x1, r=1.15, m=WOOD):
    return p.fill(box(x0, -r, x1, r), m, shade=0.9, light=0.7)


# ---------- blades and hafts ----------
@weapon("great-sword-axe", 46, "fight2h", off=-8)
def great_sword(p):
    """a two-handed kilij: long curved blade, widening before the point"""
    b = p.fill([(3, -1.8, 1), (16, -3.0), (30, -3.2), (39, -1.2), (46, 4.6, 1), (37, 4.2), (34.5, 4.6, 1), (33.5, 2.6, 1), (20, 0.8), (3, 1.8, 1)], STEEL, shade=0, light=0)
    p.area([(3, -1.8, 1), (16, -3.0), (30, -3.2), (39, -1.2), (46, 4.6, 1), (37.5, 0.6), (30, -1.5), (16, -1.4), (3, -0.4, 1)], STEEL.spec, on=b)
    p.stroke([(5, 0.7), (20, 0.0), (33, 1.4)], STEEL.shade, 1.1, on=b)
    shaft(p, -11, 2, 1.25, LEATHER)
    for x in (-8, -5, -2):
        p.stroke([(x, -1.2), (x + 1, 1.2)], LEATHER.light, 1)
    p.fill([(1.4, -5, 1), (3.2, -5.4, 1), (3.6, 0), (3.2, 5.4, 1), (1.4, 5, 1), (1.2, 0)], BRASS, shade=1, light=0.8)
    p.fill([(-11, 1.6), (-14.4, 1.4), (-15, -1.4), (-13, -3.4), (-11.4, -1.6)], BRASS, shade=1, light=0.9)


@weapon("sword-axe", 32, "fight")
def kilij(p):
    b = p.fill([(2.5, -1.5, 1), (12, -2.6), (22, -2.0), (28, 0.8), (32, 5.4, 1), (25.6, 3.8), (23.6, 4.2, 1), (22.8, 2.2, 1), (12, 0.6), (2.5, 1.5, 1)], STEEL, shade=0, light=0)
    p.area([(2.5, -1.5, 1), (12, -2.6), (22, -2.0), (28, 0.8), (32, 5.4, 1), (26, 1.6), (21, -0.5), (12, -1.1), (2.5, -0.2, 1)], STEEL.spec, on=b)
    shaft(p, -4, 2, 1.2, LEATHER)
    p.fill([(1.2, -3.8, 1), (2.8, -4.2, 1), (3.1, 0), (2.8, 4.2, 1), (1.2, 3.8, 1), (1, 0)], BRASS, shade=1, light=0.8)
    p.fill([(-4, 1.4), (-6.4, 1.0), (-6.8, -1.8), (-5, -3), (-3.8, -1.4)], BRASS, shade=0.8, light=0.8)


@weapon("trench-knife", 17, "fight")
def knife(p):
    b = p.fill([(2, -1.4, 1), (12, -1.5, 1), (17, 0.4, 1), (11, 1.5, 1), (2, 1.4, 1)], STEEL, shade=0, light=0)
    p.area([(2, -1.4, 1), (12, -1.5, 1), (17, 0.4, 1), (2, 0, 1)], STEEL.spec, on=b)
    shaft(p, -4, 2, 1.2, WOOD)
    p.fill([(1, -2.8, 1), (2.5, -2.8, 1), (2.5, 2.8, 1), (1, 2.8, 1)], IRON, shade=0.8, light=0.6)
    p.fill([(-4, -1.4), (0, -3.8), (2, -2.6, 1), (0.2, -2.4), (-3, -1)], IRON, shade=0.6, light=0)


@weapon("trench-club", 27, "fight")
def club(p):
    shaft(p, -5, 16, 1.25)
    h = p.fill([(14, -2.6), (18, -3.5), (25, -3.3), (27, 0), (25, 3.3), (18, 3.5), (14, 2.6)], IRON, shade=1.7)
    for x, y in ((17, 4), (22, 4.2), (17, -4), (22, -4.2)):
        p.fill([(x - 1.1, y * 0.75, 1), (x + 1.1, y * 0.75, 1), (x, y * 1.55, 1)], STEEL, shade=0.6, light=0, smooth=False)
    for x in (18, 23):
        p.dot((x, 0.3), 0.8, STEEL.spec, on=h)
    p.stroke([(-5, 0), (-7, -2.4), (-5.5, -5)], LEATHER.base, 1.1)


@weapon("great-hammer-maul", 42, "fight2h", off=-9)
def maul(p):
    shaft(p, -13, 36, 1.35)
    for x in (-9, -6, 2, 5):
        p.stroke([(x, -1.3), (x + 1, 1.3)], LEATHER.base, 1.2)
    h = p.fill([(32, -8, 1), (41, -8.6, 1), (42, -6, 1), (42, 6, 1), (41, 8.6, 1), (32, 8, 1), (33.5, 0)], IRON, shade=2.4)
    p.stroke([(33, 4.6), (42, 5)], BRASS.base, 1.3, on=h)
    p.stroke([(33, -4.6), (42, -5)], BRASS.shade, 1.3, on=h)
    p.dot((-13, 0), 1.7, IRON, line=True)


@weapon("polearm", 46, "fight2h", off=-12)
def polearm(p):
    """a halberd: spear point, axe blade and hook"""
    p = p.move((-4, 0))
    shaft(p, -24, 38, 1.15)
    b = p.fill([(33, -1.5, 1), (30.5, -9, 1), (36, -10.4), (41.5, -8.2, 1), (39.5, -1.5, 1)], STEEL, shade=0, light=0)
    p.area([(30.5, -9, 1), (36, -10.4), (41.5, -8.2, 1), (40.6, -6.6, 1), (36, -8.4), (31.4, -7.2, 1)], STEEL.spec, on=b)
    p.fill([(34, 1.2, 1), (33, 6.4, 1), (37, 3.4), (39, 1.2, 1)], STEEL, shade=0.8, light=0.6)
    p.fill([(38, -1.7, 1), (43, -2.2), (50, 0, 1), (43, 2.2), (38, 1.7, 1)], STEEL, shade=1.1, light=0.8)
    p.fill(box(32, -1.9, 39, 1.9), IRON, shade=0.9, light=0.7)
    p.stroke([(31, -1.4), (30, -4.6), (28.4, -6.4)], (176, 48, 40), 1.6)


@weapon("shovel-kit", 36, "fight2h", off=-11)
def shovel(p):
    shaft(p, -15, 23, 1.2)
    b = p.fill([(20, -1.6, 1), (22, -4.8, 1), (30, -5), (36, 0, 1), (30, 5), (22, 4.8, 1), (20, 1.6, 1)], IRON, shade=1.8, light=1.2)
    p.stroke([(21, 0), (32, 0)], IRON.shade, 1.2, on=b)
    p.fill([(-17.4, -3.4, 1), (-15.4, -3.4, 1), (-14.8, 0), (-15.4, 3.4, 1), (-17.4, 3.4, 1)], WOOD, shade=0.8, light=0.7)


# ---------- guns ----------
def stock(p, x, drop=4.0, m=WOOD, grip=True):
    """a shoulder stock from its butt at x to the lock"""
    p.fill([(x, 0.8, 1), (x + 5, 1.5), (-3, 1.4), (4, 1.8, 1), (6, -1.4, 1), (0, -2.4), (-4, -1.8), (x + 1, -drop, 1)], m, shade=1.4, light=0.9)


def barrel(p, x0, x1, y=1.2, r=1.0, m=IRON):
    return p.fill(box(x0, y - r, x1, y + r), m, shade=0.8, light=0.7)


@weapon("musket", 42, "shoot_long", off=15, flash=flash(42, 1.2))
def musket(p):
    stock(p, -13)
    p.fill(box(2, -1.2, 33, 0.8), WOOD, shade=0.8, light=0.5)
    barrel(p, 3, 42, 1.4, 0.9)
    for x in (14, 24, 33):
        p.stroke([(x, -1.2), (x, 2.4)], BRASS.base, 1.2)
    p.fill([(0, 1.6, 1), (1, 4.4, 1), (3, 3.4, 1), (4, 1.6, 1)], STEEL, shade=0.7, light=0.6)
    p.stroke([(-1, -2.4), (1, -3.8), (3.6, -2)], BRASS.shade, 1.1)


@weapon("bayonet", 47, "fight2h", off=-9)
def bayonet(p):
    """a fixed bayonet: the musket thrust with both hands"""
    q = p.move((-4, 0), 0)
    stock(q, -17)
    q.fill(box(2, -1.2, 28, 0.8), WOOD, shade=0.8, light=0.5)
    barrel(q, 3, 36, 1.4, 0.9)
    for x in (13, 26):
        q.stroke([(x, -1.2), (x, 2.4)], BRASS.base, 1.2)
    q.fill([(0, 1.6, 1), (1, 4.4, 1), (3, 3.4, 1), (4, 1.6, 1)], STEEL, shade=0.7, light=0.6)
    b = q.fill([(34, -1.6, 1), (47, -1.5, 1), (51, 0.2, 1), (34, 0.8, 1)], STEEL, shade=0, light=0)
    q.area([(34, -0.2, 1), (51, 0.2, 1), (34, 0.8, 1)], STEEL.spec, on=b)
    q.stroke([(34.5, -2), (34.5, 2.4)], IRON.base, 1.5)


@weapon("jezzail", 50, "shoot_long", off=16, flash=flash(50, 1.3))
def jezzail(p):
    """a very long smoothbore, its stock curved down, the barrel in brass bands"""
    p.fill([(-13, -1, 1), (-9, 1.2), (-3, 1.4), (4, 1.8, 1), (6, -1.4, 1), (0, -2.2), (-6, -2.2), (-10, -6), (-14.6, -7, 1), (-15.4, -4)], WOOD, shade=1.3, light=0.9)
    p.fill(box(3, -1.1, 38, 0.8), WOOD, shade=0.8, light=0.5)
    barrel(p, 3, 50, 1.4, 0.95)
    for x in (12, 20, 28, 36):
        p.stroke([(x, -1.1), (x, 2.5)], BRASS.base, 1.3)
    p.fill([(48, 0, 1), (50.4, -0.5, 1), (50.4, 3.3, 1), (48, 2.8, 1)], BRASS, shade=0.8, light=0.7)
    p.fill([(0, 1.6, 1), (1, 4.6, 1), (3.2, 3.6, 1), (4, 1.6, 1)], STEEL, shade=0.7, light=0.6)
    for x in (-8, -4.6):
        p.dot((x, -0.4), 0.75, BRASS.light)


@weapon("siege-jezzail", 54, "shoot_heavy", off=16, single=True, flash=flash(54, 1.8, 1.35))
def siege_jezzail(p):
    """the heavy one: a four-pound ball, a thick reinforced barrel with a flared mouth"""
    p.fill([(-14, 0, 1), (-9, 2), (-3, 2.2), (6, 2.6, 1), (8, -2, 1), (0, -3.2), (-6, -3), (-10, -7), (-15, -8.4, 1), (-16.4, -4.6)], WOOD, shade=1.6, light=1)
    p.fill([(-14, 0, 1), (-16.4, -4.6), (-15, -8.4, 1), (-13, -7.6, 1), (-14, -4), (-12, 0.8, 1)], BRASS, shade=0.8, light=0.8)
    p.fill(box(5, -1.7, 38, 1), WOOD, shade=1, light=0.6)
    b = barrel(p, 4, 52, 2, 1.7)
    p.stroke([(5, 2.9), (51, 2.9)], IRON.light, 1, on=b)
    for x in (12, 21, 30, 39, 46):
        p.stroke([(x, -1.7 if x < 38 else 0), (x, 4.1)], BRASS.base, 1.7)
        p.stroke([(x - 0.4, 3.2), (x - 0.4, 4.2)], BRASS.light, 1.1)
    p.fill([(50, 0.2, 1), (54, -1.4, 1), (54, 5.4, 1), (50, 3.8, 1)], BRASS, shade=1.2, light=1)
    p.fill([(-0.5, 2.6, 1), (0.6, 6.6, 1), (3.6, 5, 1), (5, 2.6, 1)], STEEL, shade=0.8, light=0.8)
    p.stroke([(-2, -3), (1, -5), (4, -2.6)], BRASS.shade, 1.2)


@weapon("sniper-rifle", 48, "shoot_long", off=15, flash=flash(48, 1.2))
def sniper(p):
    stock(p, -13)
    p.fill(box(3, -1.3, 22, 0.8), WOOD, shade=0.8, light=0.5)
    barrel(p, 3, 48, 1.3, 0.85)
    p.fill(box(-1, 0.4, 7, 2.4), IRON, shade=0.8, light=0.7)
    p.fill([(-3, 3.8, 1), (10, 3.8, 1), (12, 3.2, 1), (12, 6.8, 1), (10, 6.2, 1), (-3, 6.2, 1)], IRON, shade=1, light=0.8)
    p.stroke([(0, 2.4), (0, 4)], IRON.shade, 1.3)
    p.stroke([(7, 2.4), (7, 4)], IRON.shade, 1.3)
    p.stroke([(12, 4), (12, 6)], (150, 206, 206), 1.1)
    p.stroke([(1, 0.8), (-1.4, -1.6)], STEEL.light, 1.2)


@weapon("shotgun", 34, "shoot_long", off=15, flash=flash(34, 1.2, 1.25))
def shotgun(p):
    stock(p, -13)
    barrel(p, 3, 34, 1.7, 0.95)
    barrel(p, 3, 32, -0.4, 0.85)
    p.fill(box(11, -1.8, 20, 0.2), WOOD, shade=0.9, light=0.6)
    for x in (13.2, 15.6, 18):
        p.stroke([(x, -1.6), (x, 0)], WOOD.shade, 1)
    p.fill(box(-1, -1.4, 6, 2.6), IRON, shade=1, light=0.8)
    p.dot((33, 3), 0.7, BRASS.light)


@weapon("pistol", 15, "shoot_pistol", flash=flash(15, 2.4, 0.9))
def pistol(p):
    p.fill([(-1.8, 1.6, 1), (2, 1.6, 1), (1.4, -2), (0, -5), (-3.4, -4.6)], WOOD, shade=1, light=0.7)
    p.fill([(-2.6, 1.4, 1), (-2.2, 4, 1), (8, 4, 1), (8, 1, 1)], IRON, shade=1.1, light=0.8)
    barrel(p, 7, 15, 2.6, 0.95)
    p.stroke([(1.6, 0.8), (3.6, -1.2), (5.4, 0.9)], IRON.shade, 1.1)
    p.stroke([(-2.6, 3.6), (-4, 5)], STEEL.base, 1.3)


@weapon("machine-gun", 38, "shoot_heavy", off=15, flash=flash(38, 1.4, 1.1))
def machine_gun(p):
    """a water-cooled gun with a drum, carried at the hip"""
    p.fill([(-14, 2, 1), (-4, 2.6, 1), (-3, -1.4, 1), (-13, -4, 1)], WOOD, shade=1.3, light=0.9)
    p.fill([(-4, 3.8, 1), (11, 3.8, 1), (11, -1.8, 1), (-4, -1.8, 1)], IRON, shade=1.6, light=1)
    j = p.fill([(11, 4, 1), (31, 4, 1), (32, 1.4), (31, -1.2, 1), (11, -1.2, 1)], GREEN, shade=1.6, light=1)
    for x in (15, 19, 23, 27):
        p.stroke([(x, -1), (x, 3.8)], GREEN.shade, 1.1, on=j)
    barrel(p, 31, 38, 1.4, 1)
    d = p.dot((4, -4.4), 4.3, IRON, line=True)
    p.dot((4, -4.4), 1.5, BRASS.base, on=d)
    p.stroke([(0, 3.8), (2, 6.4), (8, 6.4), (10, 3.8)], IRON.shade, 1.3)
    p.stroke([(-1, -2), (-2.2, -5)], WOOD.shade, 2)


def jet(p):
    """the flamethrower's fire"""
    for k, c in zip((1.0, 0.74, 0.45), FIRE):
        p.area([(26, 0.2, 1), (33, 3.6 * k), (40, 4.2 * k), (46, 9 * k), (52 * k + 4, 7 * k, 1), (50 * k + 4, 2 * k), (55 * k + 4, -1 * k, 1), (47 * k + 3, -4 * k), (41, -6 * k), (33, -2.4 * k)], c)


@weapon("flamethrower", 27, "shoot_heavy", off=15, flash=jet)
def flamethrower(p):
    p.stroke([(-6, -1), (-12, -5), (-17, -2)], LEATHER.shade, 2)
    p.fill([(-7, 1.6, 1), (4, 1.6, 1), (4, -1.2, 1), (-7, -1.2, 1)], IRON, shade=1, light=0.8)
    p.stroke([(0, -1), (-1, -4.6)], WOOD.base, 2)
    p.stroke([(14, -1), (14, -4)], WOOD.base, 1.8)
    t = barrel(p, 4, 24, 0.4, 1.1, BRASS)
    for x in (8, 12, 18):
        p.stroke([(x, -0.7), (x, 1.6)], BRASS.shade, 1.1, on=t)
    p.fill([(22, -1.6, 1), (27, -2.6, 1), (27, 3.2, 1), (22, 2.2, 1)], IRON, shade=1, light=0.8)
    p.stroke([(25.5, -3), (28.6, -2.6)], FIRE[1], 1.3)


def tube(p):
    """the launcher once its rocket has flown"""
    barrel(p, -17, 25, 1, 1.9, GREEN)
    p.fill([(-21, 4.4, 1), (-16, 3, 1), (-16, -1, 1), (-21, -2.4, 1)], IRON, shade=1.3, light=0.9)
    p.fill(box(-9, -1.4, -1, 3.4), WOOD, shade=1.1, light=0.8)
    p.stroke([(0, -1), (-1, -4.4)], WOOD.base, 2)
    p.stroke([(13, -1), (12.4, -4)], WOOD.base, 1.8)
    p.fill(box(5, 2.8, 8, 6), IRON, shade=0.8, light=0.6)


@weapon("rocket-propelled-grenade", 36, "shoot_long", off=13, empty=tube, flash=flash(26, 1, 1.4))
def rocket(p):
    tube(p)
    p.fill([(24, 2, 1), (27, 4.8), (31, 4.4), (36.5, 1, 1), (31, -2.4), (27, -2.8), (24, 0, 1)], Mat((150, 62, 44)), shade=1.5, light=1)
    p.stroke([(27.4, -2.4), (27.4, 4.4)], BRASS.base, 1.2)


# ---------- grenades (held in the fist) ----------
@weapon("frag-grenade", 5, "throw")
def frag(p):
    q = p.move((4.6, 1.2))
    b = q.fill([(-3, 0), (0, 3.6), (4, 2.8), (5, 0), (4, -2.8), (0, -3.6)], GREEN, shade=1.4, light=1)
    q.stroke([(0.8, -4), (0.8, 4)], GREEN.shade, 1, on=b)
    q.stroke([(-4, 0), (6, 0)], GREEN.shade, 1, on=b)
    q.stroke([(5, 0), (7, 0.6)], BRASS.light, 1.6)


@weapon("gas-grenade", 7, "throw")
def gas(p):
    q = p.move((3.4, 0.8))
    b = q.fill(box(-3.4, -2.6, 6, 2.6), BRASS, shade=1.3, light=0.9)
    q.stroke([(1.4, -3), (1.4, 3)], (74, 122, 60), 2.4, on=b)
    q.fill(box(6, -1.4, 8.4, 1.4), IRON, shade=0.7, light=0.5)
