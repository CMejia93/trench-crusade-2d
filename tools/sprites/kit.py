"""Shared set-up for the Court units: scale from base size, legs (beast or upright), kit from the game data, pose sets."""
import json, math, os
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor64 as M
import praetor_grim as G

DATA = os.environ.get("TC_DATA", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "engine", "src", "main", "resources", "data", "v1.1"))
_W = {w["id"]: w for w in json.load(open(os.path.join(DATA, "weapons.json")))["items"]}
_R = {r["id"]: r for r in json.load(open(os.path.join(DATA, "rules.json")))["items"]}
_M = {m["id"]: m for m in json.load(open(os.path.join(DATA, "models.json")))["items"]}


# ---------- scale ----------
def set_scale(base_mm, anchor_x=30.0, ground_y=57.5):
    """Scale the rig so a 50 mm model matches the Praetor; the anchor stays at the same spot in the 64 px frame."""
    # sizes follow the base but compressed, so 25 mm infantry stay readable at 64 px (25 mm 0.66, 32 mm 0.76, 40 mm 0.87, 60 mm 1.12)
    k = (base_mm / 50.0) ** 0.6
    M.WIN = 88.0 / k
    M.SC = M.BIG / M.WIN
    M.X0 = R.BASE["x"] - anchor_x * M.K / M.SC
    M.Y0 = R.GROUND - ground_y * M.K / M.SC
    T.BASE_SCALE = k
    return k


# ---------- solve with either beast (digitigrade) or upright (plantigrade) legs ----------
LEGS = "beast"
LIMB = dict(thigh=12, shin=12, foot=9, upper=10, fore=9.5, torso=16, neck=19, head=6.5)


def solve(p):
    g = T.Rig(p)
    J = g.J
    J["hip"] = (0.0, 0.0, 0.0)
    J["neck"] = g.body(0, LIMB["neck"], 0)
    t = math.radians(p["lean"] + p["head"])
    J["head"] = T.v3add(J["neck"], (math.sin(t) * LIMB["head"], math.cos(t) * LIMB["head"], 0))
    for s, z in (("f", 5.5 * T.BW), ("b", -5.5 * T.BW)):
        sh = g.body(0, LIMB["torso"], z)
        el = T.v3add(sh, T.v3mul(T.sag(p[s + "s"]), LIMB["upper"]), (0, 0, 0.6 if z > 0 else -0.6))
        hd = T.v3add(el, T.v3mul(T.sag(p[s + "s"] + p[s + "e"]), LIMB["fore"]))
        J[s + "sh"], J[s + "el"], J[s + "hand"] = sh, el, hd
    for s, z in (("f", 2.8 * T.BW), ("b", -2.8 * T.BW)):
        hp = g.body(0, 0, z)
        h, k = p[s + "h"], p[s + "k"]
        if LEGS == "beast":
            kn = T.v3add(hp, T.v3mul(T.sag(h + 40), LIMB["thigh"]))
            hk = T.v3add(kn, T.v3mul(T.sag(h + 40 - k - 95), LIMB["shin"]))
            an = T.v3add(hk, T.v3mul(T.sag(h * 0.6 - k * 0.2 + 12), LIMB["foot"]))
        else:
            kn = T.v3add(hp, T.v3mul(T.sag(h), LIMB["thigh"] + 1))
            an = T.v3add(kn, T.v3mul(T.sag(h - k), LIMB["shin"] + 1))
            hk = tuple((kn[i] + an[i]) / 2 for i in range(3))
        J[s + "hp"], J[s + "kn"], J[s + "hk"], J[s + "an"] = hp, kn, hk, an
    lows = [g.s(J["fan"])[1] + 2, g.s(J["ban"])[1] + 2, g.s(J["fkn"])[1] + 2.5, g.s(J["bkn"])[1] + 2.5,
            g.s(J["fhand"])[1] + 2, g.s(J["bhand"])[1] + 2, g.s(J["head"])[1] + 8]
    if LEGS == "beast":
        lows += [g.s(J["fhk"])[1] + 2, g.s(J["bhk"])[1] + 2]
    g.ox, g.oy = p["x"], R.GROUND - max(lows) + p["dy"]
    return g


T.solve = solve
NONE = lambda *a, **k: None


# ---------- kit from the game data (what the Builder offers) ----------
def _req(tags):
    for t in tags:
        if t.startswith("REQ-COURT:"):
            return t[10:].split("+")
    for t in tags:
        if t.startswith("REQ:"):
            return t[4:].split("+")
    return None


def _cost(w):
    return (w.get("costBy") or {}).get("Court", w.get("cost", 0))


def kit_for(mid, extra_ban=None):
    """Drawable Court items a model may carry (plus its own innate ones that have art)."""
    m = _M[mid]
    kws = set(m["keywords"])
    alias = {"tenderiser-maul-crushing": "tenderiser-maul", "bow-of-lethe-poison": "bow-of-lethe", "bow-of-lethe-bolt": "bow-of-lethe"}
    own = list(dict.fromkeys(alias.get(x, x) for x in m["weapons"] + m["gear"] if alias.get(x, x) in I.ITEMS))
    if "MERCENARY" in kws:
        return own
    out = []
    for k, (fn, info) in I.ITEMS.items():
        if info["pose"] == "fx":
            continue
        e = _W.get(k) or _R.get(k)
        if not e or "ARMOURY:COURT" not in e.get("tags", []):
            continue
        tags = e["tags"]
        r = _req(tags)
        if r:
            ok = mid in r or any(x in kws for x in r) or (r == ["DEMONIC-ONLY"] and "DEMONIC" in kws)
            if not ok:
                continue
        if extra_ban and extra_ban(k, e, tags, _cost(e)):
            continue
        out.append(k)
    for x in own:
        if x not in out:
            out.append(x)
    return out


def rows_for(kit, always=("idle", "move", "charge", "hit", "down", "death"), extra=()):
    poses = {I.ITEMS[k][1]["pose"] for k in kit}
    rows = list(always) + list(extra)
    for pose, row in (("melee1", "fight"), ("melee2", "fight2h"), ("pistol", "shoot_pistol"), ("long", "shoot_long"),
                      ("heavy", "shoot_heavy"), ("grenade", "throw"), ("bow", "shoot_bow"), ("tome", "shoot_tome")):
        if pose in poses:
            rows.append(row)
    return rows


ORDER = ["idle", "move", "fly", "charge", "fight", "fight2h", "fight_claws", "sting", "shoot_bow", "shoot_pistol", "shoot_long",
         "shoot_heavy", "shoot_tome", "throw", "cast", "devour", "hit", "down", "death"]


def sort_rows(anims):
    return sorted(anims, key=lambda a: ORDER.index(a[0]))


def clean(seq, drop=("spark",)):
    out = []
    for it in seq:
        p = dict(it[0], w="none")
        p.setdefault("wing", 0.7)
        fx = [e for e in it[1] if e[0] not in drop]
        out.append(tuple([p, fx] + list(it[2:])))
    return out


# ---------- upright (soldier) pose set, plantigrade legs ----------
def UP(**kw):
    p = R.P(**kw)
    p["w"] = "none"
    p.setdefault("wing", 0.0)
    return p


UREST = dict(lean=6, head=-4, fh=8, fk=8, bh=-8, bk=8, fs=20, fe=40, wa=60, bs=10, be=20)


def up_idle(n=8, hunch=0):
    out = []
    for i in range(n):
        s = math.sin(i / n * 2 * math.pi)
        out.append((UP(**dict(UREST, lean=UREST["lean"] + hunch + s, head=UREST["head"] + s, fk=8 + 3 * (1 - s) / 2, bk=8 + 3 * (1 - s) / 2,
                              tail=i / n)), []))
    return out


def up_move(n=8, lean=8, stride=24):
    out = []
    for i in range(n):
        ph = i / n * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        out.append((UP(lean=lean, head=-6, fh=stride * s, bh=-stride * s, fk=6 + 32 * max(0, c), bk=6 + 32 * max(0, -c),
                       bs=18 * s - 5, be=25, fs=10 - 14 * s, fe=40, wa=40, tail=i / n), []))
    return out


def up_charge(n=6, lean=24):
    out = []
    for i in range(n):
        ph = i / n * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        fx = [("dust", "b", 0)] if i in (1, 4) else []
        out.append((UP(lean=lean, head=-14, fh=42 * s, bh=-42 * s, fk=12 + 70 * max(0, c), bk=12 + 70 * max(0, -c),
                       bs=55 - 25 * s, be=35, fs=-30 + 10 * s, fe=50, wa=-40, dy=-1 if i in (0, 3) else 0, tail=i / n), fx))
    return out


def up_fight1h():
    rest = UP(**UREST)
    wind = UP(wback=1, lean=-4, head=-2, fh=14, fk=14, bh=-12, bk=10, fs=200, fe=30, wa=240, bs=40, be=20)
    slash = UP(lean=18, head=-10, fh=26, fk=16, bh=-20, bk=10, fs=110, fe=-6, wa=100, bs=-10, be=20, x=42)
    follow = UP(lean=24, head=-12, fh=30, fk=20, bh=-22, bk=12, fs=40, fe=0, wa=12, bs=-20, be=24, x=43)
    return [(rest, []), (wind, []), (wind, []), (slash, [("smear", 240, 100, 220)]), (follow, [("smear", 160, 12, 110)]),
            (follow, []), (R.lerp(follow, rest, 0.5), []), (rest, [])]


def up_fight2h():
    rest = UP(**UREST)
    wind = UP(wback=1, lean=-8, head=4, fh=18, fk=20, bh=-14, bk=8, fs=195, fe=15, wa=236, bs=189, be=21)
    peak = dict(wind, fs=205, wa=246, bs=199, lean=-10)
    chop = UP(lean=20, head=-10, fh=32, fk=12, bh=-24, bk=8, fs=105, fe=-8, wa=110, bs=99, be=-2, x=41)
    imp = UP(lean=28, head=-12, fh=36, fk=24, bh=-26, bk=14, fs=50, fe=-5, wa=28, bs=44, be=1, x=42)
    return [(rest, []), (wind, []), (peak, []), (chop, [("smear", 246, 110, 230)]), (imp, [("smear", 150, 28, 120), ("dust", "f", 0)]),
            (imp, []), (R.lerp(imp, rest, 0.5), []), (rest, [])]


def up_shoot_pistol():
    rest = UP(**UREST)
    raise_ = UP(lean=6, head=-4, fh=10, fk=8, bh=-12, bk=8, fs=60, fe=30, wa=70, bs=10, be=20)
    aim = UP(lean=4, head=-2, fh=12, fk=8, bh=-14, bk=8, fs=86, fe=2, wa=90, bs=10, be=20)
    fire = dict(aim, fs=94, fe=-2, wa=100, lean=0, x=39, muzzle=1)
    return [(rest, []), (raise_, []), (aim, []), (fire, []), (dict(aim, wa=95), []), (aim, []), (raise_, []), (rest, [])]


def up_shoot_long():
    out = []
    for i, it in enumerate(clean(R.anim_shoot())):
        out.append((dict(it[0], grip="far", muzzle=1 if i == 4 else 0, wing=0.0), [e for e in it[1] if e[0] not in ("flash", "smoke")]))
    return out


def up_shoot_heavy():
    rest = UP(**UREST)
    brace = UP(lean=12, head=-6, fh=16, fk=24, bh=-18, bk=24, grip="far", bs=40, be=52, wa=92, fs=40, fe=70)
    out = [(rest, []), (brace, [])]
    for i in range(4):
        out.append((dict(brace, lean=12 - (i % 2) * 2, wa=92 + (i % 2) * 3, x=40 - (i % 2), muzzle=1), []))
    return out + [(brace, []), (R.lerp(brace, rest, 0.5), []), (rest, [])]


def up_throw():
    rest = UP(**UREST)
    back = UP(lean=-2, head=-6, fh=10, fk=12, bh=-16, bk=12, fs=200, fe=50, wa=200, bs=40, be=20)
    cock = UP(lean=-8, head=-4, fh=6, fk=14, bh=-20, bk=14, fs=215, fe=60, wa=210, bs=50, be=16, x=39)
    hurl = UP(lean=18, head=-10, fh=26, fk=14, bh=-20, bk=10, fs=120, fe=-10, wa=110, bs=-10, be=20, x=42)
    rel = dict(hurl, fs=80, fe=-6, wa=80, lean=24, hide_main=1)
    fol = dict(hurl, fs=40, fe=0, wa=30, lean=26, hide_main=1)
    return [(rest, []), (back, []), (cock, []), (hurl, [("smear", 215, 110, 120)]), (rel, []), (fol, []),
            (dict(R.lerp(fol, rest, 0.5), hide_main=1), []), (rest, [])]


def up_cast():
    rest = UP(**UREST)
    plant = dict(fs=30, fe=40, wa=60)
    r1 = UP(**plant, lean=0, head=-14, fh=8, fk=10, bh=-12, bk=10, bs=146, be=24)
    hold = UP(**plant, lean=-2, head=-18, fh=8, fk=12, bh=-12, bk=12, bs=150, be=20, eye=1)
    thrust = UP(**plant, lean=20, head=-12, fh=24, fk=16, bh=-22, bk=12, bs=92, be=-4, x=42, eye=1)
    seq = [(rest, [], 0.0), (R.lerp(rest, r1, 0.6), [], 0.15), (r1, [("orb", 1.2)], 0.35), (hold, [("orb", 2.0), ("runes",)], 0.6),
           (hold, [("orb", 2.8), ("runes",)], 0.85), (dict(hold, lean=-3), [("orb", 3.4), ("runes",)], 1.0),
           (dict(hold, lean=-1), [("orb", 3.0), ("runes",)], 1.0), (thrust, [("bolt", 22), ("runes",)], 1.0),
           (thrust, [("bolt", 34)], 0.8), (R.lerp(thrust, rest, 0.4), [], 0.5), (R.lerp(thrust, rest, 0.75), [], 0.25), (rest, [], 0.0)]
    return [(dict(p, sigil=s), fx) for p, fx, s in seq]


def up_hit():
    out = []
    for it in clean(R.anim_hit()):
        out.append(tuple([dict(it[0], wing=0.0)] + list(it[1:])))
    return out


def up_down():
    return [(dict(p, wing=0.0), fx) for p, fx in clean(R.anim_down())]


def up_death():
    return [tuple([dict(it[0], wing=0.0)] + list(it[1:])) for it in clean(R.anim_death())]


UPRIGHT = {"idle": up_idle, "move": up_move, "charge": up_charge, "fight": up_fight1h, "fight2h": up_fight2h,
           "shoot_pistol": up_shoot_pistol, "shoot_long": up_shoot_long, "shoot_heavy": up_shoot_heavy, "throw": up_throw,
           "cast": up_cast, "hit": up_hit, "down": up_down, "death": up_death}
EVENTS = {"fight": {"hit": 3}, "fight2h": {"hit": 3}, "shoot_pistol": {"fire": 3}, "shoot_long": {"fire": 4},
          "shoot_heavy": {"fire": 2}, "shoot_bow": {"fire": 4}, "shoot_tome": {"fire": 4}, "throw": {"throw": 4}, "cast": {"cast": 7}, "death": {"gone": 12}}
FPS = {"idle": 7, "move": 9, "fly": 10, "charge": 12, "fight": 12, "fight2h": 11, "shoot_pistol": 10, "shoot_long": 10,
       "shoot_heavy": 12, "shoot_bow": 10, "shoot_tome": 10, "throw": 11, "cast": 10, "hit": 10, "down": 10, "death": 10}
LOOP = {"idle", "move", "fly", "charge"}


def anim_list(rows, library, events=None):
    ev = dict(EVENTS, **(events or {}))
    return sort_rows([(r, library[r], FPS.get(r, 10), r in LOOP, ev.get(r, {})) for r in rows])


def build(uid, rows, library, kit, default, base, events=None):
    k = set_scale(base)
    anims = anim_list(rows, library, events)
    body, atlas = L.build_body(uid, anims, {"default": default, "kit": kit, "baseMm": base})
    items = {x: I.ITEMS[x] for x in kit}
    for fx in ("muzzle-flash", "flame-jet", "scripture-light"):
        items[fx] = I.ITEMS[fx]
    L.build_items(uid, items, k)
    return body, atlas
