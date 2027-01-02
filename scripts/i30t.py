#!/usr/bin/env python3
"""시험 도구 (owner 12-19): the apps' adb TEST commands (docs/TEST_SHORTCUTS.md) from the PC, one file, stdlib (+ Pillow for
sheets, optional). No sounds: the night run mutes the device and the app's sound settings first, and gives them back.

  i30t.py -s DEV send "screen 32"              one command, its I30TEST lines (car; --phone for the phone app)
  i30t.py -s DEV snap save|diff|restore NAME   S2: device + app state before a test, the difference after, put back
  i30t.py -s DEV play FILE [--out DIR]         T1: a scenario ("SECONDS COMMAND" lines) played in the app, "shot X" pictures
  i30t.py -s DEV sweep|audit|draw --out DIR    T3 settings rows · T5 clipped / overlapping text · E3 draw ms per screen
  i30t.py night -s DEV [-s DEV2] --out DIR     S1: all of it, a report (index_one_file.html), the state put back
Files go to the device under /sdcard/i30t/ (removed at the end). K88 (its address: $I30_K88, else the first line
of D:/Utility/k88.addr) is shared: D:/Utility/k88.lock.
"""
import argparse, base64, datetime, html, io, json, os, re, subprocess, sys, threading, time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APPS = {"car": ("com.veloster.dashboard", "-f 32 -a com.veloster.dashboard.TEST"),
        "phone": ("com.i30pd.seconddisplay", "-p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST")}
DEV_DIR = "/sdcard/i30t"
LOCK = Path("D:/Utility/k88.lock")
K88_ADDR = LOCK.with_name("k88.addr")   # local, not in the repo
K88 = os.environ.get("I30_K88") or (K88_ADDR.read_text(encoding="utf-8").strip() if K88_ADDR.exists() else None)


def shq(s):
    return "'" + s.replace("'", "'\\''") + "'"


class Dev:
    """One device: adb, the I30TEST log followed (a marker line before each command, so nothing is cleared), pictures."""
    def __init__(self, serial):
        self.s, self.n, self.lines, self.lock, self.tail = serial, 0, [], threading.Lock(), None
        self.sdk = int(self.sh("getprop ro.build.version.sdk") or 0)

    def adb(self, *a, binary=False, timeout=180):
        r = subprocess.run(["adb", "-s", self.s, *map(str, a)], capture_output=True, timeout=timeout)
        return r.stdout if binary else r.stdout.decode("utf-8", "replace")

    def sh(self, cmd, timeout=180):
        return self.adb("shell", cmd, timeout=timeout).replace("\r\n", "\n").strip()

    def _follow(self):
        if self.tail and self.tail.poll() is None:
            return
        self.tail = subprocess.Popen(["adb", "-s", self.s, "logcat", "-v", "brief", "-s", "I30TEST:*"], stdout=subprocess.PIPE)
        def read(p=self.tail):
            for raw in p.stdout:
                m = raw.decode("utf-8", "replace").rstrip("\r\n")
                i = m.find("): ")
                with self.lock:
                    self.lines.append((m[i + 3:] if i >= 0 else m).rstrip())   # 4.2: a space and a CR at the end
        threading.Thread(target=read, daemon=True).start()

    def close(self):
        if self.tail:
            self.tail.kill()

    def mark(self):
        """A marker line in the log; the index just after it (lines from here on are this command's)."""
        self._follow()
        self.n += 1
        tag = f"MARK {os.getpid()}-{self.n}"
        self.sh(f"log -t I30TEST {shq(tag)}")
        end = time.time() + 8
        while time.time() < end:
            with self.lock:
                for i in range(len(self.lines) - 1, -1, -1):
                    if self.lines[i] == tag:
                        return i + 1
            time.sleep(0.05)
        raise RuntimeError(f"{self.s}: logcat does not follow (no {tag})")

    def wait(self, at, until=None, timeout=10.0, settle=0.6):
        """Lines from at on: until a line matches until (regex), else the first line and then settle s of quiet."""
        end, last_n, last_t = time.time() + timeout, -1, time.time()
        while time.time() < end:
            with self.lock:
                got = self.lines[at:]
            if until is not None and any(re.search(until, l) for l in got):
                return got
            if until is None and got:
                if len(got) != last_n:
                    last_n, last_t = len(got), time.time()
                elif time.time() - last_t >= settle:
                    return got
            time.sleep(0.1)
        with self.lock:
            return self.lines[at:]

    def send(self, cmd, app="car", until=None, timeout=10.0, settle=0.6):
        at = self.mark()
        self.sh(f"am broadcast {APPS[app][1]} --es c {shq(cmd)} >/dev/null")
        return self.wait(at, until, timeout, settle)

    def shot(self, path):
        path = Path(path)
        path.parent.mkdir(parents=True, exist_ok=True)
        if self.sdk >= 21:
            data = self.adb("exec-out", "screencap -p", binary=True)
        else:   # 4.2: no exec-out
            self.sh(f"mkdir -p {DEV_DIR}; screencap -p {DEV_DIR}/shot.png")
            self.adb("pull", f"{DEV_DIR}/shot.png", str(path))
            data = path.read_bytes()
        path.write_bytes(data)
        return path

    def push(self, local, name):
        self.sh(f"mkdir -p {DEV_DIR}")
        self.adb("push", str(local), f"{DEV_DIR}/{name}", timeout=600)
        return f"{DEV_DIR}/{name}"


# ---- S2 기기 상태 스냅샷 · 되돌리기 ----------------------------------------------------------------------------------
SETTINGS = [("global", "ble_scan_always_enabled"), ("global", "wifi_scan_always_enabled"), ("global", "package_verifier_enable"),
            ("global", "verifier_verify_adb_installs"), ("global", "stay_on_while_plugged_in"), ("global", "window_animation_scale"),
            ("global", "transition_animation_scale"), ("global", "animator_duration_scale"), ("system", "screen_off_timeout"),
            ("system", "accelerometer_rotation"), ("system", "user_rotation"), ("secure", "enabled_accessibility_services"),
            ("secure", "accessibility_enabled")]
OUTPUTS = ("i30pd_audit.txt", "i30pd_ui.txt", "i30pd_prefs-com.veloster.dashboard.txt", "i30pd_prefs-com.i30pd.seconddisplay.txt")
REPORT_ONLY = ("global bluetooth_on", "version ", "files ")   # shown in the table, not put back (a test here never changes them)
STREAMS = range(0, 6)


def running(d, pkg):
    return pkg in d.sh("ps" if d.sdk < 26 else "ps -A")


def snap_take(d, out, phone=None):
    """{key: value} of the device and the apps (prefs as file/key rows), and the apps' prefs files kept in out."""
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    s = {}
    for ns, k in SETTINGS + [("global", "bluetooth_on")]:
        s[f"{ns} {k}"] = d.sh(f"settings get {ns} {k}")
    s["adb root"] = "root" if d.sh("id -u") == "0" else "shell"
    if d.sdk >= 21:
        m = re.search(r"main: ring buffer is (\d+\s*\w+)", d.sh("logcat -g"))
        s["logcat buffer"] = m.group(1).replace(" ", "") if m else "?"
    if d.sdk >= 23:
        for n in STREAMS:
            m = re.search(r"volume is (\d+)", d.sh(f"media volume --stream {n} --get"))
            s[f"volume {n}"] = m.group(1) if m else "?"
    files = sorted(x for x in d.sh("ls /sdcard").split() if x.startswith("i30pd_"))
    s["files /sdcard/i30pd_*"] = " ".join(files) or "-"
    for app, (pkg, _) in APPS.items():
        v = re.search(r"versionName=(\S+)", d.sh(f"dumpsys package {pkg}"))
        if not v:
            continue
        s[f"version {app}"] = v.group(1)
        if app == "phone" and not (phone if phone is not None else running(d, pkg)):
            continue   # its receiver answers only with its screen up: not started for a snapshot
        got = d.send("prefs save", app, until=r"^TEST prefs save")
        m = next((re.search(r"saved \d+ values to (\S+)", l) for l in got if l.startswith("TEST prefs save")), None)
        if not m:
            s[f"prefs {app}"] = "? " + " ".join(got[-1:])
            continue
        local = out / f"{app}_prefs.txt"
        d.adb("pull", m.group(1), str(local))
        s[f"prefs {app}"] = m.group(1)
        for line in local.read_text(encoding="utf-8").splitlines():
            p = line.split("\t")
            if len(p) == 4:
                s[f"{app} {p[0]}/{p[1]}"] = p[3]
    (out / "snap.json").write_text(json.dumps(s, ensure_ascii=False, indent=1), encoding="utf-8")
    return s


def snap_diff(a, b):
    return [(k, a.get(k, "(none)"), b.get(k, "(none)")) for k in sorted(set(a) | set(b)) if a.get(k) != b.get(k) and not k.startswith("prefs ")]


def snap_restore(d, saved_dir, now=None):
    """Puts back what differs from the snapshot in saved_dir; the app restarts when its prefs went back."""
    saved_dir = Path(saved_dir)
    was = json.loads((saved_dir / "snap.json").read_text(encoding="utf-8"))
    now = now or snap_take(d, saved_dir / "before-restore", phone=("prefs phone" in was) or None)
    done = []
    for k, a, b in snap_diff(was, now):
        if k.startswith(REPORT_ONLY):
            continue
        ns, _, key = k.partition(" ")
        if (ns, key) in SETTINGS:
            d.sh(f"settings delete {ns} {key}" if a in ("null", "(none)") else f"settings put {ns} {key} {shq(a)}")
        elif k == "adb root":
            d.adb("root" if a == "root" else "unroot", timeout=60)
            time.sleep(4)
            d.adb("wait-for-device", timeout=120)
            d.close(); d.tail = None
        elif k == "logcat buffer" and a != "?":
            d.sh(f"logcat -G {a}")
        elif k.startswith("volume ") and a != "?":
            d.sh(f"media volume --stream {k.split()[1]} --set {a}")
        else:
            continue
        done.append(k)
    left = set(now.get("files /sdcard/i30pd_*", "").split()) - set(was.get("files /sdcard/i30pd_*", "").split())
    mine = [f for f in left if f in OUTPUTS]   # only what these commands write; another worker's files stay
    if mine:
        d.sh("rm " + " ".join(f"/sdcard/{f}" for f in mine))
        done.append("files " + " ".join(mine))
    for app in APPS:
        if f"prefs {app}" in was and any(k.startswith(f"{app} ") for k, _, _ in snap_diff(was, now)):
            path = was[f"prefs {app}"]
            d.adb("push", str(saved_dir / f"{app}_prefs.txt"), path)
            d.send(f"prefs load {path}", app, until=r"^TEST (prefs load|refused)")
            d.send("restart", app) if app == "car" else d.sh(f"am force-stop {APPS[app][0]}")
            done.append(f"prefs {app}")
    return done


def snap_cmd(d, how, name, out):
    base = Path(out) / "snap" / f"{d.s.replace(':', '_')}-{name}"
    if how == "save":
        s = snap_take(d, base)
        print(f"{len(s)} values kept in {base}")
    elif how == "diff":
        was = json.loads((base / "snap.json").read_text(encoding="utf-8"))
        for k, a, b in snap_diff(was, snap_take(d, base / "now")):
            print(f"{k}\t{a}\t->\t{b}")
    else:
        print("put back:", ", ".join(snap_restore(d, base)) or "nothing differed")


# ---- 소리 없이 (owner: no sound tests anywhere) -----------------------------------------------------------------------
QUIET = {"shift_beep": "false", "engine_sound": "false", "float_beep": "false", "float_sound": "false", "speed_chime_kmh": "0",
         "drag_sound": "false", "dpf_chime": "false", "cassette_click": "false", "tape_sound": "false", "gear_voice_lang": "0", "eco_coin_sound": "false", "downshift_sound_1": "-1",
         "downshift_sound_2": "-1", "downshift_sound_3": "-1"}


def quiet(d):
    """Every stream to 0 (8.1+), the car app's sound settings off, the screen kept on (a locked screen spoils the
    shots); snap_restore gives all back (stay_on_while_plugged_in is in SETTINGS)."""
    d.sh("svc power stayon true")
    if d.sdk >= 23:
        for n in STREAMS:
            d.sh(f"media volume --stream {n} --set 0")
    for k, v in QUIET.items():
        d.send(f"set {k} {v}", until=r"^TEST set ")
    d.send("restart", until=None, timeout=4)   # sound values are read at start
    time.sleep(5)


# ---- T1 시나리오 · T2 hscan 재생 ---------------------------------------------------------------------------------------
def play(d, scenario, out, files=None):
    """Pushes the scenario (and the files it names as $NAME, files = {NAME: local path}: pushed, replaced by their device
    path), plays it, takes the "shot NAME" pictures as their lines come. Returns (log lines, [picture paths])."""
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    text = Path(scenario).read_text(encoding="utf-8")
    for k, f in (files or {}).items():
        if "$" + k in text:
            text = text.replace("$" + k, d.push(f, Path(f).name))
    tmp = out / "scenario.txt"
    tmp.write_text(text, encoding="utf-8")
    path = d.push(tmp, "scenario.txt")
    at = d.mark()
    d.sh(f"am broadcast {APPS['car'][1]} --es c {shq('play ' + path)} >/dev/null")
    last = max([float(l.split()[0]) for l in text.splitlines() if re.match(r"\s*\d", l)] or [0])
    shots, seen, end = [], at, time.time() + last + 60
    while time.time() < end:
        with d.lock:
            new = d.lines[seen:]
        seen += len(new)
        for l in new:
            m = re.match(r"TEST shot (\S+)", l)
            if m:
                shots.append(d.shot(out / f"{len(shots) + 1:02d}_{m.group(1)}.png"))
            if l.startswith("TEST play done") or l.startswith("TEST play /"):
                end = 0
        time.sleep(0.1)
    with d.lock:
        lines = d.lines[at:]
    (out / "play.log").write_text("\n".join(lines), encoding="utf-8")
    return lines, shots


# ---- 화면 목록 · T5 잘림/겹침 · E3 그리기 비용 ---------------------------------------------------------------------------
CAR3D = 28   # ClusterPicker.CAR3D


def screens(d):
    """The car app's screen numbers (as "screen N" takes them), the dashboard brought up."""
    got = []
    no_gl = d.sh("getprop ro.kernel.qemu.gles").strip() == "0"   # a GPU-less emulator: 내 차 3D dies (no GLES2 config)
    for n in range(0, 48):
        if no_gl and n == CAR3D:
            continue
        r = d.send(f"screen {n}", until=r"^TEST (screen|refused)", timeout=8)
        if any(l.startswith(f"TEST screen {n} look") for l in r):
            got.append(n)
    return got


def audit(d, nums, out, tag):
    out = Path(out)
    rows = []
    for n in nums:
        d.send(f"screen {n}", until=r"^TEST screen", timeout=8)
        time.sleep(1.2)
        got = d.send("audit", until=r"^AUDIT (end|no |not )", timeout=15)
        head = next((l for l in got if l.startswith("AUDIT ") and "| texts" in l), "")
        probs = [l[6:] for l in got if re.match(r"AUDIT (off|cut|overlap) ", l)]
        pic = d.shot(out / f"audit_{tag}_{n:02d}.png") if probs else None
        if pic:
            v = re.search(r"\| view (\d+)x(\d+)", head)
            mark_boxes(pic, probs, (int(v.group(1)), int(v.group(2))) if v else None)
        rows.append(dict(screen=n, head=head[6:], problems=probs, shot=str(pic) if pic else None))
    return rows


def mark_boxes(pic, probs, view=None):
    try:
        from PIL import Image, ImageDraw
    except ImportError:
        return
    im = Image.open(pic).convert("RGB")
    vw, vh = view or (im.width, im.width * 480 // 800)   # the dashboard's view at the top left (a nav bar may sit under it)
    sx, sy = vw / 800, vh / 480
    dr = ImageDraw.Draw(im)
    for p in probs:
        for b in re.findall(r"\[(-?\d+),(-?\d+) (-?\d+),(-?\d+)\]", p)[:2]:
            l, t, r, bt = map(int, b)
            dr.rectangle([l * sx, t * sy, r * sx, bt * sy], outline=(255, 40, 40), width=3)
    im.save(pic)


def draw_costs(d, nums, wait=5.0):
    """{screen: draw ms} from "dump" after wait s on each (the smoothed page cost, VehicleDash.drawCost)."""
    res = {}
    for n in nums:
        d.send(f"screen {n}", until=r"^TEST screen", timeout=8)
        time.sleep(wait)
        got = d.send("dump", until=r"^TEST state", timeout=8)
        m = next((re.search(r"draw ([\d.]+) ms", l) for l in got if l.startswith("TEST state")), None)
        if m:
            res[n] = float(m.group(1))
    return res


def draw_compare(now, before):
    """Rows (screen, ms, before ms, red): red when 30 % and 2 ms over the last run."""
    rows = []
    for n, ms in sorted(now.items()):
        b = before.get(str(n), before.get(n))
        rows.append((n, ms, b, b is not None and ms > b * 1.3 and ms - b > 2))
    return rows


# ---- T3 설정 줄 순회 ------------------------------------------------------------------------------------------------
SWEEP_PAGES = (1, 3, 4, 5, 7)   # 화면 옵션 테마 차 색 언어·단위 RPM; not 소리·효과음 (sound), 내비 (patch), 진단 (deletes, USB)
LOUD = re.compile(r"SOUND|BEEP|CHIME|소리|음$|음 |알림|사운드|효과음|클릭|sound|beep|chime|click", re.I)
ROW = re.compile(r'^TEST row (\d+) (\S+) "(.*)" = (.*)$')


def sweep(d, out, tag, pages=SWEEP_PAGES):
    """Each switch / choice row: tapped to another value, pictured, tapped back. [(page, row name, picture, result)]."""
    out = Path(out)
    done = []
    for pg in pages:
        got = d.send(f"rows {pg}", timeout=12, settle=1.2)
        rows = [r for r in map(ROW.match, got) if r]
        seen = {}
        for r in rows:
            seen[r.group(1)] = r
        for place, key, name, val in [r.groups() for r in seen.values()]:
            if LOUD.search(key) or LOUD.search(name) or "(grey)" in val:
                continue
            seg = re.match(r"(.*?) \[(.*)\]", val)
            if val.startswith(("켬", "끔")) and not seg:
                to, back = ("끔", "켬") if val.startswith("켬") else ("켬", "끔")
            elif seg:
                ch = seg.group(2).split("|")
                if seg.group(1) not in ch or len(ch) < 2:
                    continue
                to, back = ch[(ch.index(seg.group(1)) + 1) % len(ch)], seg.group(1)
            else:
                continue
            who = key if not key.startswith("#") else place
            res = d.send(f"tap {who} {to}", until=r"^TEST (tap|refused)", timeout=8)
            time.sleep(0.8)
            pic = d.shot(out / f"sweep_{tag}_{pg}_{place}.png")
            r2 = d.send(f"tap {who} {back}", until=r"^TEST (tap|refused)", timeout=8)
            line = next((l for l in res if l.startswith("TEST tap") or l.startswith("TEST refused")), "?")
            if "opened" in line or "settings closed" in line or "opened" in " ".join(r2):
                d.send(f"settings {pg}", until=r"^TEST settings", timeout=8)
            done.append((pg, f"{name} → {to}", str(pic), line))
    d.send("settings close", until=r"^TEST settings", timeout=5)
    return done


def sheet(items, path, title):
    """One picture of many: (caption, png) in a grid, 4 across. None without Pillow."""
    try:
        from PIL import Image, ImageDraw, ImageFont
    except ImportError:
        return None
    W, cols = 400, 4
    thumbs = []
    for cap, p in items:
        im = Image.open(p).convert("RGB")
        thumbs.append((cap, im.resize((W, int(im.height * W / im.width)))))
    if not thumbs:
        return None
    h = max(t.height for _, t in thumbs) + 34
    rows = (len(thumbs) + cols - 1) // cols
    out = Image.new("RGB", (W * cols, 50 + h * rows), (16, 16, 20))
    dr = ImageDraw.Draw(out)
    try:
        f = ImageFont.truetype("C:/Windows/Fonts/malgun.ttf", 16)
        ft = ImageFont.truetype("C:/Windows/Fonts/malgunbd.ttf", 22)
    except OSError:
        f = ft = ImageFont.load_default()
    dr.text((10, 12), title, fill=(240, 240, 240), font=ft)
    for i, (cap, t) in enumerate(thumbs):
        x, y = (i % cols) * W, 50 + (i // cols) * h
        out.paste(t, (x, y))
        dr.text((x + 6, y + t.height + 6), cap[:44], fill=(200, 200, 200), font=f)
    out.save(path)
    return path


# ---- S1 밤샘 ----------------------------------------------------------------------------------------------------------
def take_lock(serial):
    if serial != K88:
        return False
    owner = os.environ.get("I30T_LOCK_OWNER")   # a lock its caller already holds (that text at its start)
    while LOCK.exists():
        if owner and LOCK.read_text(encoding="utf-8", errors="replace").startswith(owner):
            break
        age = time.time() - LOCK.stat().st_mtime
        if age > 1800:
            print("stale lock removed:", LOCK.read_text(encoding="utf-8", errors="replace").strip())
            LOCK.unlink()
            break
        print("K88 locked by", LOCK.read_text(encoding="utf-8", errors="replace").strip(), "- waiting 1 min")
        time.sleep(60)
    LOCK.write_text(f"i30t.py night {datetime.datetime.now():%Y-%m-%d %H:%M:%S}\n", encoding="utf-8")
    return True


def night(serials, out, hscan_log, scenario, langs=("ko", "en"), themes=("n", "emerald"), parts=("play", "draw", "audit", "sweep")):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    hist = out.parent / "history"
    hist.mkdir(exist_ok=True)
    report = dict(started=f"{datetime.datetime.now():%Y-%m-%d %H:%M}", devices=[])
    for serial in serials:
        locked = take_lock(serial)
        d = Dev(serial)
        dout = out / serial.replace(":", "_")
        r = dict(serial=serial, sdk=d.sdk, model=d.sh("getprop ro.product.model"), t0=time.time())
        report["devices"].append(r)
        try:
            d.send("screen 0", until=r"^TEST screen", timeout=12)
            was = snap_take(d, dout / "snap")
            r["version"] = was.get("version car")
            quiet(d)
            d.send("screen 0", until=r"^TEST screen", timeout=12)
            if "play" in parts:
                r["play_lines"], shots = play(d, scenario, dout / "play", files={"HSCAN": hscan_log})
                r["play_shots"] = [str(p) for p in shots]
            nums = screens(d)
            r["screens"] = nums
            if "draw" in parts:   # E3 under a real drive (T2): the screens redraw as in the car
                hs = d.push(hscan_log, Path(hscan_log).name)
                d.send(f"hscan play {hs}", until=r"^TEST (hscan play|refused)", timeout=20)
                costs = draw_costs(d, nums)
                d.send("hscan stop", until=r"^TEST hscan stop")
                hf = hist / f"draw-{serial.replace(':', '_').replace('.', '_')}.json"
                before = json.loads(hf.read_text(encoding="utf-8")) if hf.exists() else {}
                r["draw"] = draw_compare(costs, before)
                hf.write_text(json.dumps({str(k): v for k, v in costs.items()}), encoding="utf-8")
            for lang in langs:
                d.send(f"lang {lang}", until=r"^TEST (lang|refused)")
                d.send("restart", timeout=3)
                time.sleep(7)
                for th in themes:
                    d.send(f"set theme {th}", until=r"^TEST set")
                    tag = f"{lang}_{th}"
                    if "audit" in parts:   # under the car's values (T2), as the screens look while driving
                        hs = d.push(hscan_log, Path(hscan_log).name)
                        d.send(f"hscan play {hs}", until=r"^TEST (hscan play|refused)", timeout=20)
                        r.setdefault("audit", {})[tag] = audit(d, nums, dout / "audit", tag)
                        d.send("hscan stop", until=r"^TEST hscan stop")
                        time.sleep(3)   # its values go stale (2.5 s) before the settings rows: no "driving" refusals
                    if "sweep" in parts:
                        sw = sweep(d, dout / "sweep", tag)
                        r.setdefault("sweep", {})[tag] = sw
                        sheet([(f"{p} {n}", pic) for p, n, pic, _ in sw], dout / f"sheet_{tag}.png", f"설정 줄 · {lang} · {th}")
        except Exception as e:   # the state still goes back
            r["error"] = repr(e)
        finally:
            try:
                d.sh(f"rm -r {DEV_DIR}")
                d.send("screen 0", until=r"^TEST screen", timeout=10)
                after = snap_take(d, dout / "snap-after-test")
                r["restored"] = snap_restore(d, dout / "snap", now=after)
                time.sleep(6)
                final = snap_take(d, dout / "snap-final")
                r["state"] = [(k, a, after.get(k, "(none)"), final.get(k, "(none)")) for k, a, _ in snap_diff(was, after)]
                r["left"] = snap_diff(was, final)
            except Exception as e:
                r["restore_error"] = repr(e)
            d.close()
            r["minutes"] = round((time.time() - r.pop("t0")) / 60, 1)
            if locked and LOCK.exists():
                LOCK.unlink()
    (out / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    page = report_html(report)
    (out / "index_one_file.html").write_text(page, encoding="utf-8")
    return out / "index_one_file.html"


def img64(p, w=480):
    try:
        from PIL import Image
        im = Image.open(p).convert("RGB")
        if im.width > w:
            im = im.resize((w, int(im.height * w / im.width)))
        b = io.BytesIO()
        im.save(b, "JPEG", quality=80)
        return "data:image/jpeg;base64," + base64.b64encode(b.getvalue()).decode()
    except ImportError:
        return "data:image/png;base64," + base64.b64encode(Path(p).read_bytes()).decode()


def report_html(rep):
    e = html.escape
    o = [f"<!doctype html><meta charset=utf-8><title>밤샘 시험 {e(rep['started'])}</title><style>body{{background:#111;color:#ddd;font:14px "
         f"'Malgun Gothic',sans-serif;margin:24px}}h1,h2,h3{{color:#fff}}table{{border-collapse:collapse;margin:8px 0}}td,th{{border:1px solid #333;"
         f"padding:3px 8px;text-align:left}}.red{{color:#ff5a5a;font-weight:bold}}.ok{{color:#6c6}}img{{margin:4px;border:1px solid #333}}"
         f"pre{{background:#1b1b1b;padding:8px;white-space:pre-wrap;font-size:12px}}</style><h1>밤샘 시험 · {e(rep['started'])}</h1>"]
    for r in rep["devices"]:
        o.append(f"<h2>{e(r['model'])} · {e(r['serial'])} · Android SDK {r['sdk']} · 차 앱 {e(str(r.get('version')))} · {r.get('minutes')}분</h2>")
        for k in ("error", "restore_error"):
            if r.get(k):
                o.append(f"<p class=red>{k}: {e(r[k])}</p>")
        if r.get("play_lines") is not None:
            o.append("<h3>시나리오 (T1 · T2)</h3><div>" + "".join(f"<img src='{img64(p, 360)}' title='{e(Path(p).name)}'>" for p in r.get("play_shots", [])) + "</div>")
            o.append("<pre>" + e("\n".join(l for l in r["play_lines"] if not l.startswith("MARK"))) + "</pre>")
        if r.get("draw"):
            red = sum(1 for x in r["draw"] if x[3])
            o.append(f"<h3>그리기 비용 (E3) · 화면 {len(r['draw'])}개 · 늘어남 {red}</h3><table><tr><th>화면</th><th>지금 ms</th><th>지난번 ms</th></tr>")
            for n, ms, b, bad in r["draw"]:
                o.append(f"<tr{' class=red' if bad else ''}><td>{n}</td><td>{ms:.1f}</td><td>{'—' if b is None else f'{b:.1f}'}</td></tr>")
            o.append("</table>")
        for tag, rows in r.get("audit", {}).items():
            bad = [x for x in rows if x["problems"]]
            o.append(f"<h3>잘림 · 겹침 (T5) · {e(tag)} · 화면 {len(rows)}개 중 {len(bad)}개</h3>")
            for x in bad:
                o.append(f"<p><b>{x['screen']}</b> {e(x['head'])}</p><img src='{img64(x['shot'], 480)}'><pre>" + e("\n".join(x["problems"])) + "</pre>")
        for tag, rows in r.get("sweep", {}).items():
            o.append(f"<h3>설정 줄 순회 (T3) · {e(tag)} · {len(rows)}줄</h3><div>")
            o.extend(f"<img src='{img64(pic, 300)}' title='{e(f'{p} {n}: {res}')}'>" for p, n, pic, res in rows)
            o.append("</div>")
        o.append("<h3>기기 상태 (S2)</h3><table><tr><th>항목</th><th>시험 전</th><th>시험 뒤</th><th>되돌린 뒤</th></tr>")
        for k, a, b, c in r.get("state", []):
            o.append(f"<tr><td>{e(k)}</td><td>{e(a)}</td><td>{e(b)}</td><td class={'ok' if c == a else 'red'}>{e(c)}</td></tr>")
        o.append("</table>" + (f"<p class=red>남은 차이: {e(str(r['left']))}</p>" if r.get("left") else "<p class=ok>시험 전 상태로 돌아옴</p>"))
    return "\n".join(o)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("-s", dest="serial", action="append", help="adb serial (night: several)")
    p.add_argument("--phone", action="store_true", help="send: to the phone app")
    p.add_argument("--out", default=str(ROOT / "build/i30t"))
    p.add_argument("cmd")
    p.add_argument("args", nargs="*")
    a = p.parse_args()
    serials = a.serial or [l.split()[0] for l in subprocess.run(["adb", "devices"], capture_output=True, text=True).stdout.splitlines()[1:] if l.endswith("device")][:1]
    if a.cmd == "night":
        logs = ROOT / "i30pd_port/logs"
        print(night(serials, Path(a.out), logs / "act_one_drive_10min_20260101_120000.log", ROOT / "scripts/scenarios/night.txt"))
        return
    d = Dev(serials[0])
    try:
        if a.cmd == "send":
            print("\n".join(d.send(" ".join(a.args), "phone" if a.phone else "car", timeout=15)))
        elif a.cmd == "snap":
            snap_cmd(d, a.args[0], a.args[1] if len(a.args) > 1 else "last", a.out)
        elif a.cmd == "play":
            lines, shots = play(d, a.args[0], a.out, files=dict(x.split("=", 1) for x in a.args[1:]))
            print("\n".join(lines), "\n", len(shots), "pictures in", a.out)
        elif a.cmd == "audit":
            for x in audit(d, screens(d), a.out, "now"):
                print(x["screen"], x["head"], *x["problems"], sep="\n  ")
        elif a.cmd == "draw":
            for n, ms, b, bad in draw_compare(draw_costs(d, screens(d)), {}):
                print(n, ms)
        elif a.cmd == "sweep":
            for x in sweep(d, a.out, "now"):
                print(*x)
        elif a.cmd == "shot":
            print(d.shot(a.args[0] if a.args else Path(a.out) / "shot.png"))
        else:
            p.error("unknown command " + a.cmd)
    finally:
        d.close()


if __name__ == "__main__":
    main()
