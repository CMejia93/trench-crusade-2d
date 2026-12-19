"""RULES-14: writes each model's height from docs/model-heights-v1.1.md into the game data.

- `heightMm` (the row's `recommended_mm`) on every models.json entry whose unit the file lists;
- `SET-HEIGHT-MM:<mm>` / `ADD-HEIGHT-MM:<mm>` tags on the upgrades and formulas that change a model's size (the file's
  "Size-Changing Upgrades" table, and the core rows that are upgrades: Martyr Penitent, the Legionnaires).

It reports every row it cannot map and every model without a row, and exits 1 when a model is left without one (stop for
Christian: the file is his reference). Then regenerate the calculator pages: python tools/build_calculator.py.

    python tools/model_heights.py          # write the data
    python tools/model_heights.py --check  # only report; exit 1 when the data differs from the file
"""
import json, pathlib, re, sys

root = pathlib.Path(__file__).resolve().parent.parent
data = root / "engine/src/main/resources/data/v1.1"
ref = root / "docs/model-heights-v1.1.md"

# Core rows that are upgrades bought on another profile, not a models.json entry: unit -> rule ids.
UPGRADE_ROWS = {
    "Martyr Penitent": ["martyr-penitent"],
    "Heretic Legionnaire": ["legionnaire-ranged", "legionnaire-melee"],
    "Heretic Raider Legionnaire": ["naval-legionnaire-ranged", "naval-legionnaire-melee"],
}
# The "Size-Changing Upgrades" table: upgrade_or_item -> rule ids.
SIZE_ROWS = {
    "Zealot Strength": ["zealot-strength"],
    "Machine Armour": ["machine-armour"],
    "Tank Palanquin": ["tank-palanquin"],
    "Craven Vassalage": ["craven-vassalage-leviathan", "craven-vassalage-moloch"],
    "Inhuman Strength (Formula)": ["formula-inhuman-strength"],
    "Massive Size (Formula)": ["formula-massive-size"],
    "Gargantuan Size (Formula)": ["formula-gargantuan-size"],
    "Wings (Formula)": ["formula-wings"],
    "Wrath of God": ["wrath-of-god"],
    "Leviathal Chorus": ["leviathal-chorus"],
}
# Rows naming a profile by another warband's name (the Free State of Prussia's names for New Antioch entries): unit -> model id.
# They must give the same height as that model's own row.
SAME_AS = {"Hauptmann": "lieutenant", "Prussian Yeoman": "yeoman", "Stosstruppen": "shock-trooper"}
# Rows with no model in the simulator (no profile to give a height to).
NO_MODEL = {"Trench Companion", "The Dragon"}
# Model names that differ from the file's unit name.
ALIAS = {"Wretched of the Court (Arquebus)": "Wretched of the Court", "Yoke Fiend (Muzzled, Shotgun)": "Yoke Fiend"}


def tables(text):
    """Every Markdown table as (header, rows), rows as dicts."""
    out, lines = [], text.splitlines()
    i = 0
    while i < len(lines):
        if lines[i].startswith("|") and i + 1 < len(lines) and re.match(r"^\|[-: |]+\|$", lines[i + 1]):
            head = [c.strip() for c in lines[i].strip("|").split("|")]
            rows, i = [], i + 2
            while i < len(lines) and lines[i].startswith("|"):
                rows.append(dict(zip(head, (c.strip() for c in lines[i].strip("|").split("|")))))
                i += 1
            out.append((head, rows))
        else:
            i += 1
    return out


def unit_name(model_name):
    """The file's unit name for a models.json name: aliases, then without "(N Glory)", a loadout after a comma or a bracket."""
    n = ALIAS.get(model_name, model_name)
    n = re.sub(r"\s*\(\d+ Glory\)$", "", n)
    return n


def main():
    check = "--check" in sys.argv
    units, upgrades = {}, {}
    for head, rows in tables(ref.read_text(encoding="utf-8")):
        if head and head[0] == "unit":
            for r in rows:
                mm = int(r["recommended_mm"])
                if units.get(r["unit"], mm) != mm:
                    sys.exit(f"{r['unit']}: two different heights in the file ({units[r['unit']]} and {mm})")
                units[r["unit"]] = mm
        elif head and head[0] == "upgrade_or_item":
            for r in rows:
                upgrades[r["upgrade_or_item"]] = r["recommended_mm"]

    models = json.loads((data / "models.json").read_text(encoding="utf-8"))
    rules = json.loads((data / "rules.json").read_text(encoding="utf-8"))
    rule_by_id = {r["id"]: r for r in rules["items"]}

    used, missing, changed = set(), [], 0
    for m in models["items"]:
        n = unit_name(m["name"])
        cands = [n, n.split(",")[0].strip(), re.sub(r"\s*\(.*\)$", "", n)]
        hit = next((c for c in cands if c in units), None)
        if hit is None:
            missing.append(f"{m['id']} ({m['name']})")
            continue
        used.add(hit)
        if m.get("heightMm") != units[hit]:
            changed += 1
            m["heightMm"] = units[hit]

    by_id = {m["id"]: m for m in models["items"]}
    for unit, mid in SAME_AS.items():
        if unit in units:
            if by_id[mid].get("heightMm") != units[unit]:
                sys.exit(f"{unit} ({units[unit]} mm) differs from {mid}'s row ({by_id[mid].get('heightMm')} mm): one height per profile")
            used.add(unit)

    tags = {}   # rule id -> the tag it gets
    for unit, ids in UPGRADE_ROWS.items():
        if unit in units:
            used.add(unit)
            for i in ids: tags[i] = f"SET-HEIGHT-MM:{units[unit]}"
    unmapped_up = []
    for name, mm in upgrades.items():
        ids = SIZE_ROWS.get(name)
        if ids is None: unmapped_up.append(name); continue
        for i in ids: tags[i] = f"ADD-HEIGHT-MM:{int(mm.lstrip('+'))}" if mm.startswith("+") else f"SET-HEIGHT-MM:{int(mm)}"
    for i, tag in tags.items():
        r = rule_by_id.get(i)
        if r is None: sys.exit(f"rule {i} not in rules.json")
        old = [t for t in r["tags"] if t.startswith(("SET-HEIGHT-MM:", "ADD-HEIGHT-MM:"))]
        if old != [tag]:
            changed += 1
            r["tags"] = [t for t in r["tags"] if t not in old] + [tag]

    unmapped = sorted(set(units) - used - NO_MODEL)
    for u in sorted(NO_MODEL & set(units)): print(f"row without a model in the simulator (skipped): {u}")
    for u in unmapped: print(f"ROW NOT MAPPED: {u}")
    for u in unmapped_up: print(f"UPGRADE ROW NOT MAPPED: {u}")
    for m in missing: print(f"MODEL WITHOUT A ROW: {m}")
    print(f"{len(models['items']) - len(missing)} of {len(models['items'])} models have a height; {len(tags)} upgrades; {changed} changes")
    if check:
        sys.exit(1 if changed or missing or unmapped or unmapped_up else 0)
    if changed:
        for name, obj in (("models.json", models), ("rules.json", rules)):
            (data / name).write_text(json.dumps(obj, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        print("wrote models.json and rules.json; now run: python tools/build_calculator.py")
    sys.exit(1 if missing or unmapped or unmapped_up else 0)


if __name__ == "__main__":
    main()
