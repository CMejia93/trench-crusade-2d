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
def scan(p):
    """every class through ART's verifier at once"""
    sh("logcat -c"); print(p, "compile:", sh("cmd package compile -m verify -f tc.sim").strip()); time.sleep(3)
    l = [x for x in sh("logcat -d").splitlines() if re.search("dex2oat|Verif|verif", x)]
    for x in l[:40]: print("SCAN", p, x[:700])
    bad = [x for x in l if re.search("Verification error|Hard verif|ejected class|Failed to verify", x)]
    print("SCAN-RESULT", p, len(bad), "rejected"); return bad
def switch():
    end = time.time() + 60
    while time.time() < end:
        f = [x for x in ui() if x[0] in ("2D", "3D")]
        if f: return f[0]
        time.sleep(2)
def match(p):
    tap("Quick match"); find("▶  Start"); shot(p + "-briefing"); tap("▶  Start")
    need(bool(switch()), p + ": match opened"); tap("Deploy rest", wait=20); time.sleep(10); shot(p + "-match-a")
    for i in "bc":
        f = switch(); need(bool(f), p + ": view switch there")
        if f:
            b = f[1]; sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); print("switch to", f[0]); time.sleep(15); shot(p + "-match-" + i + "-" + f[0])
    need(bool(sh("pidof tc.sim", ok=True).strip()), p + ": app still running")
adb("root"); sh("settings put secure immersive_mode_confirmations confirmed"); adb("wait-for-device"); time.sleep(3)
print(adb("install", "up/old.apk").decode())
start(); time.sleep(10); shot("old-menu"); sh("am force-stop tc.sim")
R = '[{"name":"BUILD41 KEEP","models":{"lieutenant":1,"yeoman":3},"budget":700}]'
xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <string name=\"list\">" + R.replace('"', "&quot;") + "</string>\n</map>\n"
print(adb("shell", "run-as tc.sim sh -c 'mkdir -p shared_prefs && cat > shared_prefs/rosters.xml'", inp=xml.encode()).decode())
start(); need(bool(find("1 saved warband")), "old: the warband is saved"); shot("old-menu-saved")
match("old"); crash("old"); sh("am force-stop tc.sim")
v = lambda: re.findall(r"versionName=\S+|versionCode=\d+|firstInstallTime=.*|flags=\[.*", sh("dumpsys package tc.sim"))[:4]
print(v())
scan("debug"); adb("install", "-r", "bad/new.apk"); need(bool(scan("bad")), "the scan finds the known crash")
o = sp.run(["adb", "install", "-r", "-d", "up/new.apk"], capture_output=True, text=True); print(o.stdout, o.stderr); need("Success" in o.stdout, "new installs over old")
print(v()); need("DEBUGGABLE" not in sh("dumpsys package tc.sim | grep -i flags="), "new: not debuggable")
start(); need(bool(find("1 saved warband")), "new: the warband is still there"); shot("new-menu")
need("BUILD41 KEEP" in sh("cat /data/data/tc.sim/shared_prefs/rosters.xml"), "new: rosters file kept")
need(not scan("new"), "new: every class passes the verifier")
start(); match("new"); crash("new")
for k in (2, 3): sh("am force-stop tc.sim"); start(); match(f"new{k}"); crash(f"new{k}")
print("FAILED:", fail); sys.exit(bool(fail))
