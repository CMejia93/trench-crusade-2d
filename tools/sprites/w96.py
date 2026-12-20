"""Wretched of the Court at 96 px (design in wretched.py)."""
import kit as K
import wretched as W
UID, NAME, BASE = "wretched", "Wretched of the Court", 25
LIB = dict(K.UPRIGHT, idle=lambda: K.up_idle(hunch=10), move=lambda: K.up_move(lean=14, stride=18), charge=lambda: K.up_charge(lean=20))
BASE_ROWS = ["idle", "move", "charge", "hit", "down", "death"]
WEAPONS = W.KIT
DEFAULT = {"melee": "trench-club", "ranged": None}
SCALE = {"zoom": 1.4}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it (tools/sprites/README.md)
