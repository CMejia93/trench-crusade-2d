"""Praetor on layers: body sheet with every weapon pose its kit allows, sockets, and its item atlas.
Data: models.json `praetor` (Sword-Axe, Pistol; any Court Battlekit: kitBan has no Praetor rule; FLYING; 2 Goetic Power slots)."""
import math
import layers as L
import items as I
import praetor as R
import praetor_grim as G


def P(**kw):
    p = G.P(**kw)
    p["w"] = "none"
    return p


def clean(seq, drop=("spark",)):
    out = []
    for it in seq:
        p = dict(it[0], w="none")
        fx = [e for e in it[1] if e[0] not in drop]
        out.append(tuple([p, fx] + list(it[2:])))
    return out


REST = dict(G.idle_pose(0), w="none")


def anim_idle():
    return clean(G.anim_idle())


def anim_move():
    return clean(G.anim_prowl())


def anim_fly():
    out = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        s = math.sin(ph)
        out.append((P(lean=36, head=-30, dy=-7 + round(1.5 * s), fh=24, fk=44, bh=-8, bk=56,
                      fs=34, fe=34, wa=62, bs=24 + 8 * s, be=40, tail=i / 8 * 2,
                      wing=0.62 + 0.55 * math.cos(ph), eye=1 if i in (3, 4) else 0), []))
    return out


def anim_charge():
    return clean(G.anim_bound())


def anim_fight1h():
    wind = P(wback=1, lean=6, head=-20, fh=6, fk=22, bh=-14, bk=24, fs=200, fe=30, wa=240, bs=40, be=20, wing=0.9, eye=1, snarl=1)
    peak = P(wback=1, lean=2, head=-18, fh=2, fk=24, bh=-18, bk=26, fs=212, fe=26, wa=252, bs=46, be=16, wing=1.0, eye=1, snarl=1, x=39)
    slash = P(lean=26, head=-24, fh=26, fk=22, bh=-20, bk=22, fs=110, fe=-6, wa=100, bs=-10, be=20, wing=0.7, eye=1, snarl=1, x=42)
    follow = P(lean=32, head=-26, fh=30, fk=28, bh=-22, bk=24, fs=40, fe=0, wa=12, bs=-20, be=24, wing=0.6, eye=1, x=43)
    return [(REST, []), (wind, []), (peak, []), (slash, [("smear", 252, 100, 230)]),
            (follow, [("smear", 160, 12, 120), ("blood", 0)]), (follow, [("blood", 1)]),
            (R.lerp(follow, REST, 0.5), []), (REST, [])]


def anim_fight2h():
    out = []
    seq = clean(G.anim_pounce())
    for i, it in enumerate(seq):
        p = dict(it[0])
        if 0 < i < len(seq) - 1:
            p["bs"], p["be"] = p["fs"] - 6, p["fe"] + 6       # both hands on the haft
        out.append(tuple([p] + list(it[1:])))
    return out


def anim_shoot_pistol():
    raise_ = P(lean=18, head=-24, fh=8, fk=20, bh=-12, bk=22, fs=60, fe=30, wa=70, bs=20, be=14)
    aim = P(lean=18, head=-22, fh=10, fk=22, bh=-14, bk=24, fs=86, fe=2, wa=90, bs=16, be=14, eye=1)
    fire = dict(aim, fs=94, fe=-2, wa=100, lean=14, head=-18, snarl=1, muzzle=1, x=39)
    rec = dict(aim, fs=90, wa=95, lean=16, snarl=1)
    return [(REST, []), (raise_, []), (aim, []), (fire, []), (rec, []), (aim, []), (raise_, []), (REST, [])]


def anim_shoot_long():
    out = []
    for i, it in enumerate(clean(G.anim_shoot())):
        p = dict(it[0], grip="far", muzzle=1 if i == 4 else 0)
        fx = [e for e in it[1] if e[0] not in ("flash", "smoke")]
        out.append((p, fx))
    return out


def anim_shoot_heavy():
    brace = P(lean=26, head=-22, fh=14, fk=32, bh=-18, bk=34, grip="far", bs=40, be=52, wa=92, fs=40, fe=70, wing=0.8)
    out = [(REST, []), (brace, [])]
    for i in range(4):
        out.append((dict(brace, lean=26 - (i % 2) * 2, wa=92 + (i % 2) * 3, x=40 - (i % 2), muzzle=1, eye=1, snarl=1), []))
    out += [(brace, []), (R.lerp(brace, REST, 0.5), []), (REST, [])]
    return out


def anim_throw():
    back = P(lean=4, head=-26, fh=6, fk=22, bh=-16, bk=24, fs=200, fe=50, wa=200, bs=40, be=20, wing=0.85)
    cock = P(lean=-4, head=-22, fh=2, fk=24, bh=-20, bk=26, fs=215, fe=60, wa=210, bs=50, be=16, wing=0.95, x=39, eye=1)
    hurl = P(lean=24, head=-26, fh=24, fk=22, bh=-20, bk=22, fs=120, fe=-10, wa=110, bs=-10, be=20, wing=0.7, x=42, snarl=1)
    rel = dict(hurl, fs=80, fe=-6, wa=80, lean=30, hide_main=1)
    fol = dict(hurl, fs=40, fe=0, wa=30, lean=32, hide_main=1)
    return [(REST, []), (back, []), (cock, []), (hurl, [("smear", 215, 110, 140)]), (rel, []), (fol, []),
            (dict(R.lerp(fol, REST, 0.5), hide_main=1), []), (REST, [])]


def anim_cast():
    return clean(G.anim_cast())


def anim_hit():
    return clean(G.anim_hiss())


def anim_down():
    return clean(G.anim_down())


def anim_death():
    return clean(G.anim_death())


ANIMS = [
    ("idle", anim_idle, 8, True, {}),
    ("move", anim_move, 9, True, {}),
    ("fly", anim_fly, 10, True, {}),
    ("charge", anim_charge, 13, True, {}),
    ("fight", anim_fight1h, 12, False, {"hit": 3}),
    ("fight2h", anim_fight2h, 11, False, {"hit": 5}),
    ("shoot_pistol", anim_shoot_pistol, 10, False, {"fire": 3}),
    ("shoot_long", anim_shoot_long, 10, False, {"fire": 4}),
    ("shoot_heavy", anim_shoot_heavy, 12, False, {"fire": 2}),
    ("throw", anim_throw, 11, False, {"throw": 4}),
    ("cast", anim_cast, 10, False, {"cast": 7}),
    ("hit", anim_hit, 10, False, {}),
    ("down", anim_down, 10, False, {}),
    ("death", anim_death, 10, False, {"gone": 12}),
]

# what the Builder lets a Praetor carry (Court Armoury, no Praetor kitBan; ELITE so the Ophidian Rifle; Sword-Axe and Pistol by default)
KIT = ["sword-axe", "trench-club", "trench-knife", "headtaker", "great-sword-axe", "great-hammer-maul", "polearm", "hellblade",
       "malebranche-sword", "torture-instrument", "pistol", "arquebus", "blunderbuss", "shotgun", "ophidian-rifle",
       "rocket-propelled-grenade", "flamethrower", "heavy-flamethrower", "serpent-assault-gun", "fiendbound-gatling-gun",
       "incendiary-grenade", "gas-grenade", "trench-shield", "musical-instrument", "combat-helmet", "gas-mask", "troop-flag",
       "muzzle-flash", "flame-jet"]
DEFAULT = {"melee": "sword-axe", "ranged": "pistol"}

if __name__ == "__main__":
    import time
    t0 = time.time()
    sheet, atlas = L.build_body("praetor", ANIMS, {"default": DEFAULT, "kit": [k for k in KIT if I.ITEMS[k][1]["pose"] != "fx"]})
    print("body", sheet.size, round(time.time() - t0, 1), "s")
    t0 = time.time()
    s2, a2 = L.build_items("praetor", {k: I.ITEMS[k] for k in KIT}, 1.0)
    print("items", s2.size, round(time.time() - t0, 1), "s")
