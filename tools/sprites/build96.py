import base64, json, os
OUT = "out96"
ORDER = ["praetor", "sorcerer", "hunter-left-hand-path", "hell-knight-a", "hell-knight-b", "hell-knight-c", "wretched", "pit-locust",
         "yoke-fiend-1", "yoke-fiend-2", "yoke-fiend-3", "yoke-fiend-4", "yoke-fiend-5", "desecrated-saint", "goetic-warlock",
         "scripture-guardian", "sin-eater"]
NAMES = {"praetor": "Praetor", "wretched": "Wretched of the Court"}
units = []
for uid in ORDER:
    a = json.load(open(f"{OUT}/{uid}.json"))
    a.setdefault("baseMm", 0)
    src = "data:image/png;base64," + base64.b64encode(open(f"{OUT}/{uid}.png", "rb").read()).decode()
    units.append({"id": uid, "name": a.get("name") if a.get("name") not in (None, uid) else NAMES.get(uid, uid), "atlas": a, "src": src})
html = open("preview96_template.html").read().replace("__UNITS__", json.dumps(units, separators=(",", ":")))
open(f"{OUT}/index.html", "w").write(html)
print(len(units), "units", len(html) // 1024, "KB")
