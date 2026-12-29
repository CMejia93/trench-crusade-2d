"""BUILD-23: python3 -m unittest tools/test_pack_web_sprites.py (needs Pillow)."""
import json
import sys
import tempfile
import unittest
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import pack_web_sprites as p

SPRITES = Path(__file__).parent.parent / "app/src/main/assets/sprites"


class PackTest(unittest.TestCase):
    def test_every_idle_row_and_sheet_is_there_pixel_for_pixel(self):
        with tempfile.TemporaryDirectory() as t:
            out = Path(t)
            index = p.pack(SPRITES, out)
            self.assertEqual(len(index), len(list(SPRITES.glob("*/*.json"))))
            for faction in set(index.values()):
                meta = json.loads((out / f"{faction}.json").read_text(encoding="utf-8"))
                bundle = Image.open(out / meta["image"]).convert("RGBA")
                for name, entry in meta["sheets"].items():
                    atlas = entry["atlas"]
                    idle, h = atlas["animations"]["idle"], atlas["frameHeight"]
                    w = idle["frames"] * atlas["frameWidth"]
                    sheet = Image.open(SPRITES / faction / atlas["image"]).convert("RGBA")
                    want = sheet.crop((0, idle["row"] * h, w, (idle["row"] + 1) * h))
                    got = bundle.crop((0, entry["y"], w, entry["y"] + h))
                    self.assertEqual(want.tobytes(), got.tobytes(), name)
                    whole = Image.open(out / "sheets" / f"{name}.webp").convert("RGBA")
                    self.assertEqual(sheet.size, whole.size, name)
                    self.assertEqual(sheet.tobytes(), whole.tobytes(), name)
            self.assertEqual(len(index), len(list((out / "sheets").iterdir())))
            self.assertEqual(set(index), set(json.loads((out / "body-parts.json").read_text(encoding="utf-8"))))


if __name__ == "__main__":
    unittest.main()
