#!/usr/bin/env python
"""집 헤드유닛: the K88 stands in for the car's head unit (docs/K88_HEAD_UNIT_ko.md). Only on the K88, only while its lock is held.

  python scripts/k88head.py on --plain [--app dash.apk]
                                            without root: no stock app, no stock class for our app to call, so only what comes by
                                            socket, service or broadcast (car signals, OBD, ignition, guidance, music, front app)
  python scripts/k88head.py on [--slow] [--no-stock] [--app dash.apk]
                                            800x480, no sound, the stand-in services, the stock home (--slow: 2 cores, low clock;
                                            --app: this dashboard meanwhile, the K88's own comes back at off;
                                            --no-stock: no stock app, so the check of adb installs stays on)
  python scripts/k88head.py do <name>...    a situation (no name: the list)
  python scripts/k88head.py stock <name>... a stock app more, or hub (내 앱)
  python scripts/k88head.py cmd "<line>"    one line to the stand-in (Head.run)
  python scripts/k88head.py shot <png>
  python scripts/k88head.py status
  python scripts/k88head.py off             everything back as it was before `on`

The stock files (automotive.jar, the stock apps) are the owner's own, made by scripts/k88/stock.py and kept outside this repo."""
import datetime
import json
import os
from pathlib import Path
import re
import socket
import subprocess
import sys
import time

sys.path.insert(0, str(Path(__file__).parent))
import i30t

BUILT = Path("E:/i30-reference/k88_stock/built")
STATE = Path("E:/i30-reference/k88_stock/state")
T = "/data/local/tmp/k88head"
JAR = "/system/framework/automotive.jar"
CAR, HUB = "com.veloster.dashboard", "com.veloster.carplayhub"
OWNER = "k88head"
# The stock apps: APK, package. The home comes with `on`, the others by `stock NAME`; `off` removes them all.
STOCK = {"Launcher2": "com.android.launcher", "HKMC_AllMenuKR": "com.hkmc.system.app.allmenu", "HKMC_MyMenuDP": "com.hkmc.system.app.mymenu", "HKMC_DownloadMenu": "com.hkmc.system.app.downloadmenu",
         "HKMC_DiPO": "com.daudio.app.dipo", "BTAudio": "com.daudio.av.app.btaudio.ui", "HKMC_USBMusic": "com.daudio.av.app.usbmusic",
         "HKMC_IPodMusic2": "com.daudio.av.app.ipodmusic", "HKMC_RadioGE": "com.hkmc.av.app.radioge", "HKMC_RearCamera": "com.hkmc.system.app.rearcamera",
         "HKMC_Navi_ExSL": "com.mnsoft.navi", "Mobis_SystemPopup": "com.mobis.systempopup", "HKMC_BtPhoneContacts": "com.hkmc.bluetooth"}
CHECK = "global verifier_verify_adb_installs"   # 개발자 옵션 "USB를 통해 설치된 앱 확인"
OURS = {"hub": HUB}   # our own, where the K88 has none: built/hub.apk, any test build
FRONTS = {"front_navi": "com.mnsoft.navi", "front_carplay": "com.daudio.app.dipo"}   # our empty screens under their names
CPU = "/sys/devices/system/cpu"

MUSIC = "bcast {} filename=s:Example%20Song artist=s:Example%20Artist album=s:Example%20Album audio_current_time=l:61000 audio_total_time=l:215000 playstate=i:{}"


def mode(n):
    return [f"set mode.getCurrentMode {n}", f"bcast sticky com.hkmc.intent.action.MODE_CHANGED com.hkmc.mode.EXTRA_MODE_TYPE=i:{n}"]


def tbt(kind, angle, metres, cross):
    name = " ".join(["0xf0"] + ["0x%02x" % b for b in cross.encode("utf-16-le")])
    return ("System Cluster:\\n  Locale   = ko_KR\\n\\nNavigation Cluster:\\n  TBT SubInfo:\\n    distance      = 11.4 METER\\n    minutes       = 6\\n    time type     = 1\\n\\n"
            f"  TBT Info:\\n    Display Type  = {kind}\\n    Side Street   = 0 1 2 3 \\n    Direction     = {angle}\\n    Distance      = {metres} METER\\n    BarGraph Level= 0\\n\\n"
            f"  OperationStatus = 1\\n  LineInfo = \\n  TurnList = \\n  CrossName = {name} \\n  SLIF Navi Info:\\n    Speed limit = 0\\n")


def lanes(ways):
    """[(icon, 1 low / 2 advised / 3 open)] from the left: NaviLanes' 81 bytes."""
    d = bytearray(81)
    d[1] = len(ways)
    for i, (icon, how) in enumerate(ways):
        d[3 + i], d[19 + 3 * i] = how, icon
    return d.hex()


ROAD60 = "40 60,0,0,1,410,1,0,7,3,0,0"
PARK, IDLE = "drive once 0:0:P:0:0", "drive once 0:0:X:0:0"
# name: (what it is, steps). A step: a line for Head.run, ("sh", command) or ("sleep", s). Every value is made up.
DO = {
    "park": ("시동 켜고 정차 (P)", [PARK]),
    "city": ("시내 주행, 되풀이", ["drive loop 0:0:D:0:15 4:0:D:0:15 5:0:D:25:0 14:45:D:25:0 26:50:D:12:0 32:18:D:0:12 38:30:D:22:0 48:58:D:15:0 58:0:D:0:22 66:0:D:0:15"]),
    "shift": ("가속·변속·감속, 되풀이", ["drive loop 0:0:D:0:20 3:0:D:90:0 7:55:D:90:0 13:95:D:85:0 18:100:D:15:0 26:35:D:0:28 31:0:D:0:35 36:0:D:0:20"]),
    "reverse": ("후진", ["drive once 0:0:P:0:15 2:0:R:0:15 4:0:R:8:0 7:4:R:8:0"]),
    "cut": ("차 신호 멈춤", ["hscan cut"]),
    "close": ("차 신호 끊김", ["hscan closed"]),
    "back": ("차 신호 다시", ["hscan on"]),
    "eco": ("에코 모드", ["mode 3"]), "sport": ("스포츠 모드", ["mode 1"]), "normal": ("일반 모드", ["mode 0"]),
    "acc-off": ("시동 끔", [IDLE, "set system.getMicomBootMode 0", "acc 6", ("sleep", 2), "acc 255"]),
    "acc-on": ("시동 켬", ["set system.getMicomBootMode 1", "acc 0", ("sleep", 1), "drive once 0:0:X:0:10 2:0:P:0:10 5:0:P:0:0"]),
    "boot": ("부팅 직후 (앱 둘 다 새로)", [("sh", f"am force-stop {CAR}; am force-stop {HUB}"), "acc 0", PARK,
                              ("sh", f"am broadcast -a android.intent.action.BOOT_COMPLETED -p {HUB}; am broadcast -a android.intent.action.BOOT_COMPLETED -p {CAR}")]),
    "carplay": ("카플레이 연결, 음악 재생 중", ["set dipo.getDiPOConnectStatus 4", "set dipo.getCurrentDiPOStat 4", *mode(0x73), MUSIC.format("com.hkmc.dipoaudio.widgetupdate", 1)]),
    "carplay-off": ("카플레이 연결 끊김", ["set dipo.getDiPOConnectStatus 0", "set dipo.getCurrentDiPOStat 0", *mode(0), MUSIC.format("com.hkmc.dipoaudio.widgetupdate", 0)]),
    "aa": ("안드로이드 오토 연결, 재생 중", ["set gpm.getGpmStatus 3", *mode(0x74), MUSIC.format("com.hkmc.gpmaudio.widgetupdate", 1)]),
    "aa-off": ("안드로이드 오토 연결 끊김", ["set gpm.getGpmStatus 0", *mode(0), MUSIC.format("com.hkmc.gpmaudio.widgetupdate", 0)]),
    "bt-music": ("BT 음악 재생 중", [*mode(0x36), MUSIC.format("com.hkmc.audio.btaudio.widgetupdate", 1)]),
    "usb-music": ("USB 음악 재생 중", [*mode(0x31), MUSIC.format("com.hkmc.audio.usb.widgetupdate", 1)]),
    "my-music": ("내 음악 재생 중 (랜덤 켜짐)", [*mode(0x37), MUSIC.format("com.hkmc.audio.mymusic.widgetupdate", 1) + " repeat=i:7"]),
    "radio": ("라디오 FM, 이름 있는 방송", [*mode(2), "bcast com.hkmc.radio.widgetupdate frq_total=f:95.9 broad_name=s:Example%20FM"]),
    "radio-am": ("라디오 AM, 이름 없음", [*mode(4), "bcast com.hkmc.radio.widgetupdate frq_total=i:1134 broad_name=s:"]),
    "music-off": ("음악 끔", [*mode(0), MUSIC.format("com.hkmc.audio.btaudio.widgetupdate", 0), MUSIC.format("com.hkmc.audio.usb.widgetupdate", 0)]),
    "rear": ("후방 카메라 켜짐", ["set mode.isRearViewOn 1", "fire onRVMViewStatusChanged 1"]),
    "rear-off": ("후방 카메라 꺼짐", ["set mode.isRearViewOn 0", "fire onRVMViewStatusChanged 0"]),
    "call": ("통화 중", ["set mode.isCallingStatus 1", "fire onDiPOCallStart"]),
    "call-off": ("통화 끝", ["set mode.isCallingStatus 0", "fire onDiPOCallEnd"]),
    "voice": ("내비 음성 안내 3초 (신호만)", ["fire onNavigationVoiceStart", ("sleep", 3), "fire onNavigationVoiceEnd"]),
    "guide": ("길안내: 300 m 앞 우회전, 3차로, 60 도로", ["tbt " + tbt("TURN", "90.0", "300.0", "예시교차로"), "navi 6127 " + lanes([(1, 1), (1, 1), (3, 2)]) + "\\n" + ROAD60]),
    "guide-off": ("길안내 끝", ["tbt", "navi 6127", ("sleep", 2), "navi"]),
    "night": ("밤 (조명 켜짐)", ["set videosetup.getDim 0", "fire onDimChanged 0", "set videosetup.getIlluminateStatus 1", "fire onIlluminateStatusChanged 1"]),
    "day": ("낮", ["set videosetup.getDim 1", "fire onDimChanged 1", "set videosetup.getIlluminateStatus 0", "fire onIlluminateStatusChanged 0"]),
    "obd-silent": ("OBD 답 없음", ["obd silent"]), "obd": ("OBD 답 (시동 7초 규칙)", ["obd real"]),
    "navi-front": ("내비가 앞에", [("sh", "am start -n com.mnsoft.navi/.NaviApp 2>&1 | grep -q Error && am start -n com.mnsoft.navi/k88.front.Front")]),
    "carplay-front": ("카플레이가 앞에", [("sh", "am start -n com.daudio.app.dipo/.ui.DipoActivity 2>&1 | grep -q Error && am start -n com.daudio.app.dipo/k88.front.Front")]),
    "dash": ("계기판 열기", [("sh", f"am start -n {CAR}/.DashboardActivity")]),
    "home": ("홈", [("sh", "input keyevent HOME")]),
    "mode-key": ("MODE 길게", ["mode-key 1"]), "mode-short": ("MODE 짧게", ["mode-key 2"]),
    "star-key": ("☆ 짧게", ["bcast com.veloster.carplayhub.STAR_KEY"]),
}

for _c, _what in (("pd", "i30"), ("ad", "아반떼 AD"), ("js", "벨로스터 JS"), ("lffl", "쏘나타 LF"), ("adpe", "아반떼 AD 후기형"), ("ig", "그랜저 IG"), ("os", "코나"), ("tlfl", "투싼 TL 후기형"), ("qx", "베뉴"), ("tm", "싼타페 TM"), ("ig19", "그랜저 IG 후기형")):
    # both sides: the signal table sent, and the car the dashboard reads it as from its next start
    DO["car-" + _c] = (_what + " 신호표 (계기판 새로)", [f"car {_c}_kr", ("sh", f"setprop debug.i30pd.car {_c}_kr; am force-stop {CAR}")])


class Head:
    def __init__(self, d):
        self.d = d
        port = int(d.adb("forward", "tcp:0", "localabstract:k88head").strip())
        self.port = port
        self.s = socket.create_connection(("127.0.0.1", port), 5)
        self.f = self.s.makefile("rw", encoding="utf-8", newline="\n")

    def cmd(self, line):
        self.f.write(line + "\n")
        self.f.flush()
        out = []
        while True:
            l = self.f.readline()
            if not l:
                raise SystemExit("the stand-in is not running (on first)")
            if l == ".\n":
                return "".join(out).rstrip("\n")
            out.append(l)

    def close(self):
        self.s.close()
        self.d.adb("forward", "--remove", f"tcp:{self.port}")


def lock():
    """The K88's lock, ours: k88head's own may stay from `on` to `off`."""
    if i30t.LOCK.exists() and i30t.LOCK.read_text(encoding="utf-8", errors="replace").startswith(OWNER):
        return
    while i30t.LOCK.exists():   # waits only: an old lock may be a worker still busy (12-26), so never taken away here
        print("K88 locked by", i30t.LOCK.read_text(encoding="utf-8", errors="replace").strip(), "- waiting 1 min")
        time.sleep(60)
    i30t.LOCK.write_text(f"{OWNER} {datetime.datetime.now():%Y-%m-%d %H:%M:%S}\n", encoding="utf-8")


def device(fresh=False):
    if not fresh and not (STATE / "on.json").exists():
        raise SystemExit("not on: `on` first")   # and no lock taken
    lock()
    subprocess.run(["adb", "connect", i30t.K88], capture_output=True)
    d = i30t.Dev(i30t.K88)
    if d.sh("getprop ro.product.name") in ("pd_kr", ""):
        raise SystemExit("not the K88")
    return d


def on(slow, app=None, plain=False, ours=False, stock_home=True):
    if (STATE / "on.json").exists():
        raise SystemExit("already on: `off` first (it puts the K88 back)")
    d = device(fresh=True)
    STATE.mkdir(parents=True, exist_ok=True)
    i30t.snap_take(d, STATE / "snap")
    was = {"root": d.sh("id -u") == "0"}
    if not was["root"] and not plain:
        d.sh("setprop persist.sys.root_access 2")   # 개발자 옵션 루트 권한 "ADB만", from here to off (owner 12-26)
        said = d.adb("root"); time.sleep(4); d.adb("wait-for-device", timeout=30)
        if d.sh("id -u") != "0":   # without it neither the sound block nor the stock classes: nothing changed yet
            d.sh("setprop persist.sys.root_access 0"); d.close(); i30t.LOCK.unlink()
            raise SystemExit("no root: " + said.strip())
    was["size"] = (re.findall(r"Override size: (\S+)", d.sh("wm size")) or ["reset"])[0]
    was["density"] = (re.findall(r"Override density: (\S+)", d.sh("wm density")) or ["reset"])[0]
    was["policy"] = d.sh("settings get global policy_control")
    was["home"] = d.sh("cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN | tail -1")
    was["packages"] = [p for p in {**STOCK, **OURS, **FRONTS}.values() if d.sh(f"pm path {p}")]
    was["pcm"] = d.sh("stat -c '%a %n' /dev/snd/pcm*p /dev/snd/compr*")
    was["cpu"] = d.sh(f"for f in {CPU}/cpu[0-9]*/online {CPU}/cpu[0-9]*/cpufreq/scaling_max_freq; do [ -f $f ] && echo $f $(cat $f); done")
    if app:
        kept = STATE / "dashboard_before.apk"
        kept.unlink(missing_ok=True)
        d.adb("pull", d.sh(f"pm path {CAR}").removeprefix("package:"), str(kept))
        if not kept.exists() or kept.stat().st_size < 1000000:
            raise SystemExit("the K88's own dashboard could not be kept: nothing changed")
        was["app"] = str(kept)
    (STATE / "on.json").write_text(json.dumps(was, indent=1), encoding="utf-8")   # before the first change: off can undo a half-done on
    if not plain:   # first of all, and seen to be so: no app can make a sound now, whatever its volume
        d.sh("chmod 000 /dev/snd/pcm*p /dev/snd/compr*")
        open_ = [l for l in d.sh("stat -c '%a %n' /dev/snd/pcm*p /dev/snd/compr*").splitlines() if not l.startswith("0 ")]
        if open_ or "Standby: no" in d.sh("dumpsys media.audio_flinger"):
            raise SystemExit("sound not blocked: " + str(open_) + " - run `off`")
        print("sound blocked:", was["pcm"].count("/dev/snd/"), "devices")
    if app:
        print("dashboard", d.adb("install", "-r", "-d", app).strip().splitlines()[-1:])
    i30t.quiet(d)
    d.sh(f"mkdir -p {T}")
    d.adb("push", str(BUILT / "head.jar"), f"{T}/head.jar")
    if not plain:
        mount(d)
    else:
        d.adb("push", str(BUILT / "automotive.jar"), f"{T}/automotive.jar")
    start(d)
    for apk, pkg in ({**OURS, **FRONTS} if ours else {}).items():   # ours: Play Protect's word stands, what it stops is left out
        if pkg not in was["packages"] and (BUILT / (apk + ".apk")).exists():
            try:
                print(apk, "installed" if "Success" in d.adb("install", "-r", str(BUILT / (apk + ".apk")), timeout=25) else "not installed")
            except subprocess.TimeoutExpired:
                print(apk, "waits for Play Protect on the K88's screen: 확인 there leaves it out")
    if not plain and stock_home:
        stock(d, ["Launcher2"])
    d.sh("wm size 480x800; wm density 160; settings put global policy_control 'immersive.full=*'; settings put system accelerometer_rotation 0; settings put system user_rotation 1")
    if slow:
        d.sh(f"for c in {CPU}/cpu[2-9]*; do echo 0 > $c/online; done; for c in {CPU}/cpu[01]; do set -- $(cat $c/cpufreq/scaling_available_frequencies | tr ' ' '\\n' | sort -n); "
             "for f in $*; do [ $f -le 1000000 ] && m=$f; done; echo $m > $c/cpufreq/scaling_max_freq; done")
    d.sh("setprop debug.i30pd.car pd_kr")   # UsbBundle.benchCar: a test build here is a PD from its start
    d.sh("am force-stop com.veloster.dashboard; am force-stop com.veloster.carplayhub")   # they take the stock classes at their next start
    status(d)


def stock(d, names):
    """The owner's own stock apps and 내 앱 (hub), which Play Protect stops: its check of adb installs is off for these installs
    only (owner 12-26, for these two kinds and nothing else), back on right after whatever happens, both times kept in STATE/verify.log."""
    muted = d.sh("stat -c '%a' /dev/snd/pcm*p /dev/snd/compr* | sort -u")
    if muted != "0":
        raise SystemExit("sound not blocked (" + muted + "): no stock app")
    # from the snapshot of `on`, not from the device: a run killed half way (12-26) had left it off, and that read as its own value
    was, log = json.loads((STATE / "snap/snap.json").read_text(encoding="utf-8")).get(CHECK, "null"), STATE / "verify.log"
    def note(what):
        line = f"{datetime.datetime.now():%Y-%m-%d %H:%M:%S} {what}"
        print(line)
        with log.open("a", encoding="utf-8") as f:
            f.write(line + "\n")
    back = f"settings delete {CHECK}" if was in ("null", "") else f"settings put {CHECK} {was}"
    try:
        note("설치 검사 끔")
        # and the K88 puts it back by itself, should this run be killed in between
        d.sh(f"nohup sh -c 'sleep 120; {back}' >/dev/null 2>&1 &")
        d.sh(f"settings put {CHECK} 0")
        for n in names:
            p = subprocess.run(["adb", "-s", d.s, "install", "-r", str(BUILT / (n + ".apk"))], capture_output=True, timeout=60)
            note(n + ": " + (p.stdout + p.stderr).decode("utf-8", "replace").strip().splitlines()[-1][:200])
    finally:
        d.sh(back)
        note(f"설치 검사 켬, 지금 값 {d.sh('settings get ' + CHECK)} (원래 {was}), 전체 검사 {d.sh('settings get global package_verifier_enable')}")


def mount(d):
    """A bind mount over the empty automotive.jar: nothing on /system is written, a reboot takes it away."""
    d.sh(f"while grep -q ' {JAR} ' /proc/mounts; do umount -l {JAR} || break; done; rm -f {T}/automotive.jar")
    d.adb("push", str(BUILT / "automotive.jar"), f"{T}/automotive.jar")
    d.sh(f"mkdir -p {T}/features")
    d.adb("push", str(BUILT / "features.xml"), f"{T}/features/com.hkmc.all.xml")
    d.adb("push", str(BUILT / "props"), f"{T}/props")
    d.sh(f"chmod 755 {T} {T}/features; chmod 644 {T}/*.jar {T}/props {T}/features/*; chcon u:object_r:system_file:s0 {T}/automotive.jar; mount -o bind {T}/automotive.jar {JAR}")


def start(d):
    d.sh("pkill -f [k]88.Head; sleep 0.3")   # [k]: not the shell this runs in; on its own, as the next line names it
    d.sh(f"app=$(pm path {CAR} | sed s/package://); CLASSPATH={T}/head.jar:{T}/automotive.jar:$app nohup app_process /system/bin k88.Head > {T}/head.log 2>&1 &")
    for _ in range(20):
        time.sleep(0.5)
        if "up " in d.sh(f"cat {T}/head.log"):
            break
    print(d.sh(f"cat {T}/head.log"))


def status(d):
    h = Head(d)
    print(h.cmd("state"))
    h.close()
    print(d.sh("wm size; wm density; cat /sys/devices/system/cpu/online; dumpsys window | grep -m1 mCurrentFocus; ls -l /dev/snd/pcm*p /dev/snd/compr* | head -2"))


def do(d, names):
    h = Head(d)
    try:
        for n in names:
            for step in DO[n][1]:
                if isinstance(step, tuple):
                    d.sh(step[1]) if step[0] == "sh" else time.sleep(step[1])
                    continue
                if step.startswith("mode-key"):   # 1 held, 2 short: the stock service's ordered broadcast
                    step = f"bcast com.hkmc.intent.action.MODE_SHORTCUT_LONG com.hkmc.mode.TIMESTAMP=l:{int(float(d.sh('cat /proc/uptime').split()[0]) * 1000)} com.hkmc.mode.EXTRA_RUNNING_STATE=i:{step[-1]}"
                r = h.cmd(step)
                if not r.startswith("ok"):
                    raise SystemExit(f"{n}: {step[:80]}: {r}")
            print(n, "-", DO[n][0])
    finally:
        h.close()


def off():
    d = device()
    p = STATE / "on.json"
    was = json.loads(p.read_text(encoding="utf-8"))
    if d.sh("pgrep -f [k]88.Head"):
        h = Head(d); h.cmd("clear"); h.close()
    d.sh("pkill -f [k]88.Head")
    d.sh("setprop debug.i30pd.car ''")
    for f in was["cpu"].splitlines():
        path, v = f.split()
        d.sh(f"echo {v} > {path}")
    for pkg in {**STOCK, **OURS, **FRONTS}.values():
        if pkg not in was["packages"]:
            d.sh(f"pm uninstall {pkg}")
    d.sh(f"wm size {was['size']}; wm density {was['density']}")
    d.sh("settings delete global policy_control" if was["policy"] == "null" else f"settings put global policy_control {i30t.shq(was['policy'])}")
    d.sh(f"while grep -q ' {JAR} ' /proc/mounts; do umount -l {JAR} || break; done; rm -rf {T}")
    if "/" in was["home"]:
        d.sh(f"cmd package set-home-activity {was['home']}")
    d.sh(f"am force-stop {CAR}; am force-stop {HUB}")
    for l in was["pcm"].splitlines():
        m, f = l.split()
        d.sh(f"chmod {m} {f}")
    if was.get("app"):
        print("dashboard back", d.adb("install", "-r", "-d", was["app"]).strip().splitlines()[-1:])
    if d.sh("id -u") == "0":   # the developer option 루트 권한, on for this only (owner 12-26)
        d.sh("setprop persist.sys.root_access 0")
    print("settings put back:", ", ".join(i30t.snap_restore(d, STATE / "snap")) or "nothing differed")
    left = [x for x in (d.sh(f"grep {JAR} /proc/mounts"), d.sh("pgrep -f [k]88.Head"), d.sh(f"ls -d {T} 2>/dev/null")) if x]
    diff = [x for x in i30t.snap_diff(json.loads((STATE / "snap/snap.json").read_text(encoding="utf-8")), i30t.snap_take(d, STATE / "after")) if not x[0].startswith(i30t.REPORT_ONLY)]
    print("left behind:", left or "nothing", "| still different:", diff or "nothing")
    d.adb("root")   # last: asking drops the connection for a moment
    d.adb("wait-for-device")
    print("root:", "persist.sys.root_access", d.sh("getprop persist.sys.root_access"), "| uid", d.sh("id -u"))
    d.close()   # its logcat
    p.replace(STATE / "last_on.json")
    i30t.LOCK.unlink()


def main(a):
    if a[:1] == ["on"]:
        on("--slow" in a, a[a.index("--app") + 1] if "--app" in a else None, "--plain" in a, "--ours" in a, "--no-stock" not in a)
    elif a == ["off"]:
        off()
    elif a == ["do"]:
        print("\n".join(f"{k:12} {v[0]}" for k, v in DO.items()))
    elif a[:1] == ["do"]:
        if [n for n in a[1:] if n not in DO]:
            raise SystemExit("no such situation; `do` lists them")
        do(device(), a[1:])
    elif a[:1] == ["stock"] and a[1:] and all(n in STOCK or n in OURS for n in a[1:]):
        stock(device(), a[1:])
    elif a[:1] == ["cmd"] and len(a) == 2:
        h = Head(device()); print(h.cmd(a[1])); h.close()
    elif a[:1] == ["shot"] and len(a) == 2:
        device().shot(a[1])
    elif a == ["refs"]:   # after stock.py refs: what this Android lacks of what the stock apps call
        d = device()
        d.adb("push", str(BUILT / "refs.txt"), f"{T}/refs.txt")
        gone = d.sh(f"CLASSPATH={T}/head.jar app_process /system/bin k88.Refs {T}/refs.txt")
        (BUILT / "missing.txt").write_text(gone + "\n", encoding="utf-8", newline="\n")
        print(len(gone.splitlines()), "missing")
    elif a == ["restart"]:   # Head.java changed: stock.py lib, then this
        d = device()
        d.adb("push", str(BUILT / "head.jar"), f"{T}/head.jar")
        mount(d)
        start(d)
    elif a == ["status"]:
        status(device())
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
