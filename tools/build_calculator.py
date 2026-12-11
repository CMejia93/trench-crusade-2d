"""Builds web/calculator.html: one self-contained page from the engine JS, the bundled JSON data and the template."""
import json, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
d = root / "engine/src/main/resources/data/v1.1"
load = lambda n: json.loads((d / n).read_text(encoding="utf-8"))
data = {"rulesVersion": load("models.json")["rulesVersion"], "models": load("models.json")["items"],
        "weapons": load("weapons.json")["items"], "rules": load("rules.json")["items"]}
html = (root / "web/calculator.template.html").read_text(encoding="utf-8")
html = html.replace("/*__DATA__*/", json.dumps(data, ensure_ascii=False, separators=(",", ":")))
html = html.replace("/*__ENGINE__*/", (root / "web/engine.js").read_text(encoding="utf-8"))
(root / "web/calculator.html").write_text(html, encoding="utf-8")
print("wrote web/calculator.html", len(html), "bytes")
