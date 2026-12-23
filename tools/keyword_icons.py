#!/usr/bin/env python3
"""APP-198: compile the keyword icons (tools/icons/keywords/*.svg) into app/src/commonMain/kotlin/tc/app/KeywordIcons.kt.

  python3 tools/keyword_icons.py                  write KeywordIcons.kt (run it after changing an SVG; KeywordStyleTest fails when it is behind)
  python3 tools/keyword_icons.py --sheet OUT.html every icon at 14 and 48 px, for a look in a browser

An icon is one or two <path>s on a 24 x 24 grid: a filled one (fill-rule evenodd) and one drawn with a round line 2 wide. The colour is the app's.
"""
import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SVGS = ROOT / "tools/icons/keywords"
OUT = ROOT / "app/src/commonMain/kotlin/tc/app/KeywordIcons.kt"


def read(svg: Path) -> tuple[str, str]:
    """(filled path, line path) of an icon, "" where it has none."""
    text = svg.read_text(encoding="utf-8")
    if 'viewBox="0 0 24 24"' not in text:
        sys.exit(f"{svg.name}: not on a 24 x 24 grid")
    fill = line = ""
    for tag in re.findall(r"<path[^>]*>", text):
        d = re.search(r'\bd="([^"]*)"', tag).group(1)
        if 'fill="none"' in tag:
            line += d
        else:
            fill += d
    if not fill and not line:
        sys.exit(f"{svg.name}: no path")
    return fill, line


def kotlin(icons: dict[str, tuple[str, str]]) -> str:
    rows = "\n".join(f'        "{n}" to KeywordIcon("{f}", "{s}"),' for n, (f, s) in icons.items())
    return f"""package tc.app

/** APP-198: one drawing on a 24 x 24 grid: [fill] is a filled path (even-odd), [line] one drawn with a round line 2 wide; "" where it has none. */
internal class KeywordIcon(val fill: String, val line: String)

/** APP-198: our own drawings for the keywords. Made by tools/keyword_icons.py from tools/icons/keywords/: change the SVG and run it, not this file. */
internal object KeywordIcons {{
    val all: Map<String, KeywordIcon> = mapOf(
{rows}
    )
}}
"""


def sheet(icons: dict[str, tuple[str, str]]) -> str:
    def draw(name: str, size: int, mark: str = "") -> str:
        f, s = icons[name]
        halo = {"slash": '<path d="M2 22L22 2" stroke="#000" stroke-width="6"/>', "arrow": '<path d="M0 12H24" stroke="#000" stroke-width="6"/><path d="M14.5 4V20L25 12Z" fill="#000"/>'}
        over = {"slash": '<path d="M3 21L21 3" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>', "arrow": '<path d="M1.2 12H18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/><path d="M16.5 7L23 12L16.5 17Z" fill="currentColor"/>'}
        mid = f"m-{name}-{mark}-{size}"
        mask = f'<mask id="{mid}" maskUnits="userSpaceOnUse" x="0" y="0" width="24" height="24"><rect width="24" height="24" fill="#fff"/>{halo[mark]}</mask>' if mark else ""
        g = f'<path fill="currentColor" fill-rule="evenodd" d="{f}"/><path fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" d="{s}"/>'
        return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24">{mask}<g{f" mask=url(#{mid})" if mark else ""}>{g}</g>{over.get(mark, "")}</svg>'

    group = {n: g for g, names in re.findall(r'KeywordGroup\.(\w+) to "([^"]*)"', (OUT.parent / "KeywordStyle.kt").read_text(encoding="utf-8")) for n in names.split(",")}
    colour = dict(re.findall(r"(\w+)\(Color\(0xFF(\w{6})\)\)", (OUT.parent / "KeywordStyle.kt").read_text(encoding="utf-8")))
    cells = [(n, n, "", colour[group.get(n, "HANDLING")]) for n in icons]
    cells += [(f"negate {n}", n, "slash", colour["PROTECTION"]) for n in "fire gas shrapnel fear mined difficult-terrain cumbersome".split()]
    cells += [(f"ignore {n}", n, "arrow", colour["DAMAGE"]) for n in "armour cover long-range elevated-position".split()]
    cells += [(f"ignore {n}", n, "arrow", colour["HANDLING"]) for n in "off-hand defended-obstacle".split()]
    body = "".join(f'<div style="color:#{c}">{draw(n, 48, m)}{draw(n, 14, m)}<p>{t.replace("-", " ").upper()}</p></div>' for t, n, m, c in cells)
    return ('<!doctype html><meta charset="utf-8"><style>body{margin:0;padding:16px;width:1000px;background:#262320;font:bold 10px sans-serif;display:grid;'
            'grid-template-columns:repeat(8,1fr);gap:14px 6px}div{text-align:center}svg{margin:0 5px}p{margin:4px 0 0}</style>' + body)


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--sheet", metavar="OUT.html")
    args = ap.parse_args()
    icons = {p.stem: read(p) for p in sorted(SVGS.glob("*.svg"))}
    if args.sheet:
        Path(args.sheet).write_text(sheet(icons), encoding="utf-8")
    else:
        OUT.write_text(kotlin(icons), encoding="utf-8", newline="\n")
        print(f"{len(icons)} icons -> {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
