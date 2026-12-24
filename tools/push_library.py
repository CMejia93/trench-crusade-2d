#!/usr/bin/env python3
"""APP-65: push the V1.1 book PDFs from a folder to a test phone's Library inbox with adb.

    python tools/push_library.py --dir <folder with the PDFs> [--serial S] [--dry-run]

Pushes each *.pdf directly inside the folder (sub-folders such as text/ are skipped) to
/sdcard/Android/data/<applicationId>/files/library-inbox/ . The app takes them in when the Library
screen opens and deletes them from the inbox. Nothing is copied into the repo.
"""
import argparse, re, subprocess, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def application_id() -> str:
    m = re.search(r'applicationId\s*=\s*"([^"]+)"', (ROOT / "androidApp" / "build.gradle.kts").read_text(encoding="utf-8"))
    if not m:
        sys.exit("applicationId not found in androidApp/build.gradle.kts")
    return m.group(1)


def pdfs_in(folder: Path) -> list[Path]:
    return sorted(p for p in folder.iterdir() if p.is_file() and p.suffix.lower() == ".pdf")


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dir", required=True, type=Path, help="folder holding the PDFs (not searched recursively)")
    ap.add_argument("--serial", help="adb device serial (adb devices); needed when more than one device is connected")
    ap.add_argument("--dry-run", action="store_true", help="list what would be pushed and run no adb command")
    a = ap.parse_args()
    if not a.dir.is_dir():
        sys.exit(f"not a folder: {a.dir}")
    files = pdfs_in(a.dir)
    if not files:
        sys.exit(f"no .pdf files directly in {a.dir}")
    dest = f"/sdcard/Android/data/{application_id()}/files/library-inbox/"
    adb = ["adb"] + (["-s", a.serial] if a.serial else [])
    if not a.dry_run:
        subprocess.run(adb + ["shell", "mkdir", "-p", dest], check=True)
    pushed = []
    for f in files:
        print(f"{'would push' if a.dry_run else 'pushing'} {f.name} ({f.stat().st_size / 1e6:.1f} MB)")
        if not a.dry_run:
            subprocess.run(adb + ["push", str(f), dest + f.name], check=True)
        pushed.append(f.name)
    print(f"\n{len(pushed)} PDF(s) {'listed' if a.dry_run else 'pushed'} to {dest}\nOpen Main menu > Library on the phone: they are taken in there.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
