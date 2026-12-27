import functools; print = functools.partial(print, flush=True)
import subprocess as sp, time, re, os, sys, html
os.makedirs("shots", exist_ok=True)
def adb(*a, inp=None, ok=False):
    r = sp.run(["adb", *a], input=inp, capture_output=True)
    if r.returncode and not ok: print("adb", a[:6], r.stdout[-300:], r.stderr[-300:])
    return r.stdout
sh = lambda c, **k: adb("shell", c, **k).decode(errors="replace")
def shot(n):
    import base64, io
    from PIL import Image
    d = adb("exec-out", "screencap", "-p"); open(f"shots/{n}.png", "wb").write(d)
    im = Image.open(io.BytesIO(d)).convert("RGB"); im.thumbnail((700, 700)); b = io.BytesIO(); im.save(b, "JPEG", quality=55)
    print(f"IMG {n} {base64.b64encode(b.getvalue()).decode()}")
def crash(p):
    c = sh("logcat -d -b crash"); c = "\n".join(l for l in c.splitlines() if "beginning of" not in l)
    need("tc.sim" not in c, p + ": no crash")
    if "tc.sim" not in c: c = ""
    for l in c.splitlines()[:45]: print("CR", l[:400])
    sh("logcat -b crash -c")
def ui():
    sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml", ok=True)
    x = sh("cat /sdcard/u.xml", ok=True)
    return [(html.unescape(a), tuple(map(int, b))) for t in re.findall(r"<node [^>]*>", x)
            for a in [(re.search(r' text="([^"]*)"', t) or [0,""])[1] or (re.search(r'content-desc="([^"]*)"', t) or [0,""])[1]] if a
            for b in [re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t).groups()]]
def find(*texts, wait=60):
    end = time.time() + wait; n = []
    while time.time() < end:
        n = ui()
        for t in texts:
            for a, b in n:
                if t.lower() in a.lower(): return a, b
        time.sleep(2)
    print("NOT FOUND", texts, "on screen:", [a for a, _ in n][:40]); return None
def tap(*texts, wait=60):
    f = find(*texts, wait=wait)
    if f: a, b = f; sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); print("tapped", a); return a
def start(): sh("am start -W -n tc.sim/tc.app.MainActivity")
fail = []
def need(c, w):
    print("OK  " if c else "FAIL", w)
    if not c: fail.append(w)
adb("root"); adb("wait-for-device"); time.sleep(3); sh("logcat -G 16M"); res = {}
for p, f in (("bad", "bad/new.apk"), ("new", "up/new.apk")):
    adb("uninstall", "tc.sim", ok=True); sh("logcat -c"); print(p, adb("install", f).decode())
    print(sh("cmd package compile -m verify -f tc.sim")); time.sleep(5)
    l = [x for x in sh("logcat -d").splitlines() if re.search("dex2oat64", x) and not re.search("dex2oat64: /apex|CPU variant|Known variants|Mismatch", x)]
    for x in l[:60]: print("SCAN", p, x[:600])
    res[p] = [x for x in l if re.search("GameScreenKt|[Vv]erif(ication|ier) (error|fail|reject)|Hard verif|ejected", x)]
    print("SCAN-RESULT", p, len(res[p]))
need(bool(res["bad"]), "the scan finds the known crash"); need(not res["new"], "new: every class passes")
