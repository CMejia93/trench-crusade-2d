#!/usr/bin/env python3
"""APP-66: finds the book page where each item, rule, model and printed ability is defined, and writes book-refs.json ("View in book").

  python3 tools/book_refs.py --text rules            # search again, print what is not certain, write nothing
  python3 tools/book_refs.py --text rules --write    # the same, and write engine/src/main/resources/data/v1.1/book-refs.json

--text is the folder with the V1.1 books as Markdown (git-ignored: rules/ on the PC). Only page numbers are written, never book text. A page is
the PDF page (`=== PDF page N ===`), not the printed folio. An entry is certain when one page of the books it can come from defines its name (a
heading, or the name in front of its rule); the rest are listed for a person to read. FIXED holds the pages settled by reading the book: they win.
Entries with no page of their own are in `none`, each with its reason.
"""
import argparse, collections, glob, json, os, re, sys, unicodedata

if hasattr(sys.stdout, "reconfigure"): sys.stdout.reconfigure(encoding="utf-8")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "engine/src/main/resources/data/v1.1")
OUT = os.path.join(DATA, "book-refs.json")
# catalog id (app/src/main/assets/library/catalog.json) -> a part of the text file's name
FILES = {"rulebook": "Digital-Rulebook", "new-antioch": "New-Antioch", "prussia": "Prussia", "trench-pilgrims": "Trench-Pilgrims", "sacred-affliction": "Sacred-Affliction",
         "sultanate": "Iron-Wall", "heretic-legions": "Heretic-Legions", "naval-raiders": "Naval-Raiders", "black-grail": "Black-Grail", "court": "Seven-Headed", "mercenaries": "Mercenaries"}
FACTION = {"Sultanate": ["sultanate"], "New Antioch": ["new-antioch", "prussia"], "Procession": ["sacred-affliction"], "Court": ["court"], "Trench Pilgrims": ["trench-pilgrims"],
           "Heretic Legions": ["heretic-legions"], "Black Grail": ["black-grail"], "Heretic Naval Raiders": ["naval-raiders"]}
ARMOURY = {"NA": "New Antioch", "COURT": "Court", "SULTANATE": "Sultanate", "TP": "Trench Pilgrims", "PROCESSION": "Procession", "HL": "Heretic Legions", "NAVAL": "Heretic Naval Raiders", "GRAIL": "Black Grail"}
VARIANT = {"fidai": "Sultanate", "wisdom": "Sultanate", "ironwall": "Sultanate", "papal": "New Antioch", "eire": "New Antioch", "alba": "New Antioch", "prussia": "New Antioch", "abyssinia": "New Antioch",
           "cavalcade": "Trench Pilgrims", "methodius": "Trench Pilgrims", "ghosts": "Heretic Legions", "avarice": "Heretic Legions", "choir": "Heretic Naval Raiders", "shoal": "Heretic Naval Raiders",
           "dirge": "Black Grail", "pride": "Court", "greed": "Court", "lust": "Court", "envy": "Court", "gluttony": "Court", "wrath": "Court", "sloth": "Court"}

# Settled by reading the page: "kind:id" -> (book, page)
FIXED = {
    "item:teeth-and-claws": ("sultanate", 15),      # the Lion of Jabir's; the Rulebook p.74 one is the Trench Companion's
    "item:artificial-life": ("sultanate", 15),
    "item:restraining-muzzle": ("court", 9),
    "item:mamluk-jezzail": ("mercenaries", 12),
    "item:gas-bombs-witch": ("heretic-legions", 15),
    "item:infection-markers": ("black-grail", 6),
    "item:sin-markers": ("court", 6),
    "item:fear-innate": ("rulebook", 25),
    "item:light-melee": ("prussia", 27),             # the entry without Assault Drill
    "model:janissary": ("sultanate", 15),
    "model:lion-of-jabir": ("sultanate", 15),
    "model:yeoman": ("new-antioch", 11),
    "model:dervish": ("sultanate", 17),
    "model:holy-warrior": ("new-antioch", 14),
    "model:leper-knight": ("sacred-affliction", 41),
    "model:herald-of-beelzebub": ("black-grail", 14),
    "model:azeb-kavass-skirmisher": ("sultanate", 22),
    "ability:azeb-kavass-skirmisher/Kavass": ("sultanate", 22),
    "model:azeb-kavass-flamer": ("sultanate", 22),
    "ability:azeb-kavass-flamer/Kavass": ("sultanate", 22),
    "model:janissary-faris": ("sultanate", 19),
    "model:sipahi-automaton": ("sultanate", 19),
    "model:sipahi-automaton-polearm": ("sultanate", 19),
    "model:sipahi-automaton-pistol": ("sultanate", 19),
    "item:mamluk-great-sword": ("mercenaries", 12),
    "item:flaying-iron-claws": ("mercenaries", 13),
    "item:vengeful-scripture": ("mercenaries", 11),
    "item:tenderiser-maul": ("mercenaries", 14),
    "item:tenderiser-maul-crushing": ("mercenaries", 14),
    "item:gavel-of-justice": ("mercenaries", 6),
    "item:necrotic-gaze": ("mercenaries", 13),
    "item:goetic-portal": ("mercenaries", 13),
    "item:purge": ("mercenaries", 14),
    "item:feeble-flailing-attack": ("trench-pilgrims", 12),
    "item:negate-fear": ("rulebook", 26),
    "item:oracle-beast-cloak": ("court", 13),
    "item:concentrated-attack": ("new-antioch", 6),
    "item:fireteam-a": ("new-antioch", 6),
    "item:fireteam-b": ("new-antioch", 6),
    "item:fireteam-c": ("prussia", 11),
    "item:whirling-dervish": ("sultanate", 17),
    "item:supreme-pontiffs-crucifix": ("new-antioch", 16),
    "item:arise-and-be-healed": ("new-antioch", 14),
    "item:rapid-assault": ("prussia", 19),
    "item:masters-of-the-grenade": ("prussia", 11),
    "item:prussian-engineer": ("prussia", 29),
    "item:flanking": ("new-antioch", 14),
    "item:anfarro": ("new-antioch", 15),
    "item:sin-eater-glutton": ("court", 33),
    "item:warlock-of-greed": ("court", 21),
    "item:martyrdom-device": ("trench-pilgrims", 12),
    "item:minenhelm": ("trench-pilgrims", 12),
    "item:on-the-wheel": ("trench-pilgrims", 13),
    "item:zealot-strength-castigator": ("trench-pilgrims", 10),
    "item:zealot-strength": ("trench-pilgrims", 11),
    "item:martyr-penitent": ("trench-pilgrims", 11),
    "item:bells-of-warding": ("sacred-affliction", 15),
    "item:naval-legionnaire-ranged": ("naval-raiders", 27),
    "item:naval-legionnaire-melee": ("naval-raiders", 27),
    "item:leviathal-chorus": ("naval-raiders", 36),
    "item:amalgam-rules": ("black-grail", 16),
    "item:knight-rotten-cross": ("black-grail", 11),
    "item:bombardment-horde": ("black-grail", 16),
    "item:blood-markers": ("rulebook", 14),
    "item:blessing-markers": ("rulebook", 14),
    "item:diving-charge": ("rulebook", 22),
    "ability:master-assassin/Time Slip": ("sultanate", 13),
    "ability:holy-warrior/God is With Us! ACTION": ("new-antioch", 10),
    "ability:holy-warrior/Onward Christian Soldiers!": ("new-antioch", 10),
    "ability:trench-pilgrim/Martyr Penitent": ("trench-pilgrims", 11),
    "ability:leper-pilgrim/Martyr Penitent": ("sacred-affliction", 30),
    "ability:leper-knight/Enforced Orthodoxy ACTION": ("sacred-affliction", 27),
    "ability:leper-knight/Zealot Strength": ("sacred-affliction", 28),
    "ability:death-commando/Battlekit": ("heretic-legions", 9),
    "ability:legion-wretched/Battlekit": ("heretic-legions", 11),
    "ability:anointed-heavy-infantry/Battlekit": ("heretic-legions", 11),
    "ability:war-wolf/Battlekit": ("heretic-legions", 13),
    "ability:barbed-wire-banshee/Instead of a Chorister": ("heretic-legions", 14),
    "ability:abyssal-commando/Battlekit (p.22)": ("naval-raiders", 22),
    "ability:naval-wretched/Battlekit (p.29)": ("naval-raiders", 29),
    "ability:anointed-heretic-raider/Battlekit (p.31)": ("naval-raiders", 31),
    "ability:sea-hag/Battlekit (p.33)": ("naval-raiders", 33),
    "ability:herald-of-beelzebub/Herald of Beelzebub (p.14)": ("black-grail", 14),
}
# a printed ability that the search misses because the card has its own heading for it, or because the variant takes it from another entry
for _id in ("scripture-guardian", "scripture-guardian-sultanate", "scripture-guardian-antioch", "scripture-guardian-pilgrims", "scripture-guardian-procession"):
    FIXED[f"ability:{_id}/Vengeful Scripture"] = ("mercenaries", 11)
for _id in ("ammo-monk-antioch", "ammo-monk-pilgrims", "ammo-monk-procession"): FIXED[f"ability:{_id}/No weapons"] = ("mercenaries", 7)
for _id in ("goetic-warlock-legions", "goetic-warlock-naval"): FIXED[f"ability:{_id}/Goetic Magick in a Heretic Legions warband (not simulated)"] = ("mercenaries", 13)
for _id in ("lazarist-prophet", "lazarist-communicant", "lazarist-castigator", "leper-pilgrim", "procession-stigmatic-nun", "procession-ecclesiastic-prisoner", "procession-anchorite-shrine", "leper-knight"):
    FIXED[f"ability:{_id}/Punishing Millstones"] = ("sacred-affliction", 11)
# No page of its own: "kind:id" -> why
NONE = {f"ability:{m}/{a}": "not in the Court book's entry (p.14); RULES-19" for m in ("wretched", "wretched-arquebus") for a in ("Chattel", "Dark Blessing")}


def norm(s):
    s = unicodedata.normalize("NFKD", s.replace("\u2019", "'").replace("ı", "i"))
    s = "".join(c for c in s if not unicodedata.combining(c)).lower().replace("'", "")
    return re.sub(r"[^a-z0-9]+", " ", s).strip()


def load(name): return json.load(open(os.path.join(DATA, name), encoding="utf-8"))


def loose(text):
    """The page's words with the colons kept, to find a name in front of its rule wherever the line starts."""
    return " " + re.sub(r" +", " ", ": ".join(norm(re.sub(r"\([^)]*\)", " ", re.sub(r"<[^>]+>", " ", x))) for x in text.split(":"))) + " "


class Page:
    def __init__(self, defs, words): self.defs, self.words = defs, words
    def weight(self, names):
        w = max((w for w, d in self.defs if d in names), default=0)
        return w or (1 if any(f" {n}: " in self.words or f" {n} action: " in self.words for n in names) else 0)


def read_books(folder):
    """book -> {page: [(weight, normalized name)]}: headings weigh 3 with a price, 2 without; "Name:" in front of a rule 2."""
    books = {}
    for bid, part in FILES.items():
        hit = [f for f in glob.glob(os.path.join(folder, "*.md")) if part in os.path.basename(f)]
        if len(hit) != 1: sys.exit(f"{part}: {len(hit)} files in {folder}")
        parts = re.split(r"\n=== PDF page (\d+) ===\n", open(hit[0], encoding="utf-8").read())
        pages = {}
        for i in range(1, len(parts), 2):
            defs = []
            for line in re.sub(r"\n#+ +\*{0,2}(?=Cost\b)", " ", re.sub(r"\n{2,}(?=#+ +\*{0,2}Cost\b)", "\n", parts[i + 1])).split("\n"):
                plain = re.sub(r"<[^>]+>|[*_\\]", " ", line).strip()
                if line.startswith("#"):
                    head = plain.lstrip("# ")
                    priced = "|" in head or "Cost" in head or "👑" in head or "☼" in head
                    head = re.split(r"\||\bCost\b|👑|☼|[-–] *Cost", head)[0]
                    head = re.sub(r"^\s*\d+(\s*[-–]\s*\d+)?\s+", "", head)
                    defs.append((3 if priced else 2, norm(head)))
                for m in re.finditer(r"(?:^|[-•.)]\s+|\s{2,}|\|)\s*([A-Z0-9ÉÜ“\"'][^:|.]{2,60}?)\s*:", plain): defs.append((2, norm(m.group(1))))
                if line.startswith("|"):   # a spell table: | Name (Cost: 2) | text |
                    cell = plain.strip("| ").split("|")[0]
                    defs.append((1, norm(re.split(r"\(|\bCost\b|:", cell)[0])))
            # a Cost heading on its own line prices the heading before it (the illustrated books)
            pages[int(parts[i])] = Page(defs, loose(parts[i + 1]))
        books[bid] = pages
    return books


def variants_of(name):
    """The spellings a data name can have in print."""
    base = re.sub(r"\([^)]*\)", " ", name).split(":")[-1] if "Strain:" in name else re.sub(r"\([^)]*\)", " ", name)
    n = norm(base)
    out = {n, re.sub(r" (action|ability|attack)$", "", n), n + " action", n + "s", n.rstrip("s"), re.sub(r"^the ", "", n), "the " + n}
    return {x for x in out if x}


def search(books, wanted, names):
    hits = []
    for b in wanted:
        for p, page in books[b].items():
            w = page.weight(names)
            if w: hits.append((w, b, p))
    return hits


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--text", required=True); ap.add_argument("--write", action="store_true")
    a = ap.parse_args()
    books = read_books(a.text)
    weapons, rules, models = load("weapons.json")["items"], load("rules.json")["items"], load("models.json")["items"]
    rule_info, model_info = load("rule-info.json")["items"], load("model-info.json")["items"]
    users = collections.defaultdict(set)
    for m in models:
        for x in m.get("abilities", []) + m.get("weapons", []) + m.get("gear", []): users[x].add(m["faction"])
    out = {"items": {}, "models": {}, "abilities": {}}
    review = []

    def settle(kind, id, names, wanted, first=()):
        key = f"{kind}:{id}"
        if key in NONE: return None
        if key in FIXED: return FIXED[key]
        for group in [list(first), wanted, [b for b in books if b not in wanted and b not in first]]:
            hits = search(books, group, names)
            if not hits: continue
            top = max(w for w, _, _ in hits); best = [(b, p) for w, b, p in hits if w == top]
            here = next(b for b in group if b in {x for x, _ in best})     # the first book in order that has it
            pages = [p for b, p in best if b == here]
            if len(pages) == 1 and (here in list(first) + wanted or len(best) == 1): return here, pages[0]
            review.append((key, sorted(names)[0], best)); return None
        review.append((key, sorted(names)[0], [])); return None

    for m in models:
        merc = m["id"].split("-")[0] in ("goetic", "scripture", "sin", "observer", "witchburner", "ammo", "sister", "mamluk", "communicant") or "combat-biologist" in m["id"]
        name = re.sub(r"\(.*?\)", "", m["name"]).split(",")[0]
        r = settle("model", m["id"], variants_of(name), (["mercenaries"] if merc else []) + FACTION[m["faction"]])
        if r: out["models"][m["id"]] = r
    for it in weapons + rules:
        tags = it.get("tags", [])
        fac = [ARMOURY[t[8:]] for t in tags if t.startswith("ARMOURY:")] + [VARIANT[t[13:]] for t in tags if t.startswith("VARIANT-ITEM:")] + sorted(users[it["id"]])
        wanted = list(dict.fromkeys(b for f in fac for b in FACTION[f]))
        names = variants_of(it["name"]) | (variants_of(rule_info[it["id"]]["name"]) if it["id"] in rule_info else set())
        ability = it["id"] in rule_info or not (set(tags) & {"EQUIPMENT", "ARMOUR", "SHIELD", "AMMUNITION"} or it in weapons)
        used_models = [out["models"].get(m["id"]) for m in models if it["id"] in m.get("abilities", [])]
        on_profile = {p for p in used_models if p and books[p[0]][p[1]].weight(names)}
        if ability and on_profile and f"item:{it['id']}" not in FIXED:
            r = sorted(on_profile, key=lambda x: list(FILES).index(x[0]))[0]
        else: r = settle("item", it["id"], names, wanted + ["mercenaries"], () if ability else ("rulebook",))
        if r: out["items"][it["id"]] = r
    for id in rule_info:
        if id not in out["items"] and not any(k == f"item:{id}" for k, _, _ in review) and f"item:{id}" not in NONE:
            r = settle("item", id, variants_of(rule_info[id]["name"]), ["rulebook"])
            if r: out["items"][id] = r
    for m in models:
        at = out["models"].get(m["id"])
        for ab in model_info.get(m["id"], []):
            id = f"{m['id']}/{ab['name']}"; names = variants_of(ab["name"])
            if f"ability:{id}" in FIXED or f"ability:{id}" in NONE: r = settle("ability", id, names, [])
            elif at is None: review.append((f"ability:{id}", "no model page", [])); continue
            else:   # on the profile's page or the next one
                r = next(((at[0], p) for p in (at[1], at[1] + 1) if p in books[at[0]] and books[at[0]][p].weight(names)), None)
                if r is None: review.append((f"ability:{id}", sorted(names)[0], [(at[0], at[1])])); continue
            if r: out["abilities"][id] = r
    for k, n, h in review: print(f"{k}  [{n}]  " + (", ".join(f"{b} p.{p}" for b, p in h) or "not found"))
    print({k: len(v) for k, v in out.items()}, f"{len(review)} to review, {len(NONE)} without a page")
    if a.write:
        doc = {"rulesVersion": "1.1", **{k: {i: {"book": b, "page": p} for i, (b, p) in v.items()} for k, v in out.items()}, "none": {k: NONE[k] for k in NONE}}
        with open(OUT, "w", encoding="utf-8", newline="\n") as f: f.write(json.dumps(doc, indent=1, ensure_ascii=False) + "\n")


if __name__ == "__main__": main()
