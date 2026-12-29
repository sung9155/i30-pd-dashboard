#!/usr/bin/env bash
# The phone app (seconddisplay) on a new Android emulator: does it install, start and stay up, what does the system say.
# Runs on a GitHub runner (KVM; .github/workflows/phone-emu.yml): the owner's PC has no CPU virtualization, so API 34+
# emulators do not run there (2026-12-09).
# usage: phone_emu_check.sh <api, e.g. 36 or 37.0> <image, e.g. google_apis (runs ARM apps; default does not)> <out dir> <name=apk>...
# Each APK: uninstall, install, start, 12 s, screenshot + window + logcat; then for the last one (the build under test) the
# permission prompt answered both ways, and with test=<apk> (debuggable) the crash record → next start notice.
# installer=<apk>: the phone installer starts, 설치 without a car stops (3 min) and shows [기록 보내기].
# Nothing here presses 보내기: that would post to the owner's real form.
set -u
API="$1"; IMG="$2"; OUT="$3"; shift 3
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
P=com.i30pd.seconddisplay
SYS="system-images;android-$API;$IMG;x86_64"
SDKM="$ANDROID_HOME/cmdline-tools/latest/bin"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"   # avdmanager and the emulator otherwise look in different places on the runner
yes | "$SDKM/sdkmanager" "$SYS" emulator platform-tools > "$OUT/sdkmanager.log" 2>&1
echo no | "$SDKM/avdmanager" create avd -n t -k "$SYS" -d pixel_5 --force > "$OUT/avd.log" 2>&1 || { cat "$OUT/avd.log"; exit 1; }
"$ANDROID_HOME/emulator/emulator" -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 > "$OUT/emulator.log" 2>&1 &
timeout 180 adb wait-for-device || { echo "no emulator"; cat "$OUT/avd.log"; tail -30 "$OUT/emulator.log"; exit 1; }
for i in $(seq 180); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 5; done
[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] || { echo "no boot"; tail -30 "$OUT/emulator.log"; exit 1; }
adb shell input keyevent 82; adb shell settings put global window_animation_scale 0; adb shell settings put secure immersive_mode_confirmations confirmed
S="$OUT/summary.txt"
{ echo "image $SYS"
  echo "sdk $(adb shell getprop ro.build.version.sdk | tr -d '\r') release $(adb shell getprop ro.build.version.release | tr -d '\r') page $(adb shell getconf PAGE_SIZE | tr -d '\r')"
  echo "min_supported_target_sdk $(adb shell getprop ro.build.version.min_supported_target_sdk | tr -d '\r')"
  echo "bluetooth $(adb shell dumpsys bluetooth_manager 2>/dev/null | grep -m1 -i 'state' | tr -d '\r')"; } | tee "$S"

# What is on the screen: the focused window, every text shown (uiautomator), a PNG.
look(){ adb exec-out screencap -p > "$OUT/$1.png"
    adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d '\r' > "$OUT/$1.focus.txt"
    adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb exec-out cat /sdcard/u.xml > "$OUT/$1.ui.xml" 2>/dev/null
    python3 - "$OUT/$1.ui.xml" > "$OUT/$1.texts.txt" <<'PY'
import re, sys
try: x = open(sys.argv[1], encoding="utf-8", errors="replace").read()
except OSError: x = ""
print(" | ".join(t for t in re.findall(r'text="([^"]+)"', x)))
PY
    echo "  $1: alive=$(adb shell pidof $P | tr -d '\r' | grep -c .) focus=$(sed 's/.*mCurrentFocus=//' "$OUT/$1.focus.txt") texts=$(cut -c1-300 "$OUT/$1.texts.txt")" | tee -a "$S"; }
# Taps the first view whose resource-id or text matches the regex; 1 when none.
tap(){ adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb exec-out cat /sdcard/u.xml > "$OUT/tap.xml"
    local xy; xy=$(python3 - "$OUT/tap.xml" "$1" <<'PY'
import re, sys
x = open(sys.argv[1], encoding="utf-8", errors="replace").read()
for n in re.findall(r"<node [^>]*>", x):
    if any(re.search(sys.argv[2], v) for v in re.findall(r'(?:resource-id|text)="([^"]*)"', n)):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        print((int(b[1]) + int(b[3])) // 2, (int(b[2]) + int(b[4])) // 2); break
PY
    ); [ -n "$xy" ] || return 1; adb shell input tap $xy; sleep 2; }
fatal(){ adb logcat -d -v time > "$OUT/$1.logcat.txt" 2>&1
    grep -A14 "FATAL EXCEPTION" "$OUT/$1.logcat.txt" | grep -m1 -B2 -A12 "$P" > "$OUT/$1.fatal.txt" || true
    if [ -s "$OUT/$1.fatal.txt" ]; then echo "  $1: FATAL $(grep -m1 -E 'Exception|Error' "$OUT/$1.fatal.txt" | sed 's/^.*AndroidRuntime: //' | cut -c1-200)" | tee -a "$S"; else echo "  $1: no FATAL" | tee -a "$S"; fi; }
# An install that fails makes the run red at the end (12-27: without the app every later step "passed").
FAILED=0
inst(){ local r; r="$(adb install "$@" 2>&1 | tr '\n' ' ' | tr -d '\r')"; echo "  install: $r" | tee -a "$S"
    case "$r" in *Success*) ;; *) FAILED=1; echo "::error::install failed: ${*: -1} on $SYS: $r";; esac; }
# A slow emulator: the launcher's own "isn't responding" box covers everything until [Wait].
calm(){ tap "aerr_wait" || true; }
start(){ calm; adb logcat -c; adb shell am start -n $P/.MainActivity "${@:2}" > "$OUT/$1.start.txt" 2>&1; sleep 12; look "$1"; fatal "$1"; }
perms(){ adb shell dumpsys package $P | grep -E "targetSdk|android.permission.(BLUETOOTH|POST_NOTIF|ACCESS_FINE)[A-Z_]*: granted" | tr -d '\r' | sed 's/^ */    /' | tee -a "$S"; }

LAST=""; TEST=""; INST=""
for A in "$@"; do
    N="${A%%=*}"; F="${A#*=}"
    if [ "$N" = test ]; then TEST="$F"; continue; fi
    if [ "$N" = installer ]; then INST="$F"; continue; fi
    echo "== $N ($(basename "$F"))" | tee -a "$S"
    adb uninstall $P > /dev/null 2>&1
    inst "$F"
    perms
    start "$N.1start"
    # What the phone's Settings → Apps → 권한 → 근처 기기 does: the way around for a version that stops at the start
    if ! adb shell pidof $P > /dev/null; then
        adb shell pm grant $P android.permission.BLUETOOTH_CONNECT; adb shell pm grant $P android.permission.BLUETOOTH_SCAN
        start "$N.2granted"
    fi
    LAST="$N"; LASTF="$F"
done

if [ -n "$LAST" ]; then N="$LAST"
    echo "== $N: the prompts answered" | tee -a "$S"
    # allow: every prompt in turn (근처 기기, 알림). pm clear removes the task a moment later,
    # and a start right behind it dies with it: hence the wait.
    adb shell pm clear $P > /dev/null; sleep 4; calm; adb logcat -c; adb shell am start -n $P/.MainActivity > /dev/null; sleep 8
    for i in 1 2 3; do tap "permission_allow_button" || break; done
    sleep 4; look "$N.2allowed"; fatal "$N.2allowed"; perms
    # deny
    adb shell pm clear $P > /dev/null; sleep 4; calm; adb logcat -c; adb shell am start -n $P/.MainActivity > /dev/null; sleep 8
    for i in 1 2 3; do tap "permission_deny_button" || break; done
    sleep 4; look "$N.3denied"; fatal "$N.3denied"; perms
    # started again after a denial: no prompt loop, still up
    adb shell am force-stop $P; start "$N.4again"
    # back to the launcher and in again
    adb shell input keyevent 3; sleep 2; start "$N.5resume"
    # 차 켜지면 자동 실행: a release build ignores the test builds' fake car link
    adb logcat -c; adb shell am broadcast -n $P/.StartReceiver -a com.i30pd.seconddisplay.FAKE_CAR > /dev/null; sleep 3
    echo "  fake car link: $(adb logcat -d -s SecondDisplay:I | grep -m1 AUTOSTART | sed 's/^.*AUTOSTART/AUTOSTART/' | tr -d '
')" | tee -a "$S"
fi

if [ -n "$TEST" ]; then
    echo "== test build: crash record → next start" | tee -a "$S"
    adb uninstall $P > /dev/null 2>&1
    inst "$TEST"
    adb shell pm grant $P android.permission.BLUETOOTH_CONNECT 2>/dev/null; adb shell pm grant $P android.permission.BLUETOOTH_SCAN 2>/dev/null; adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null
    start "test.1crash" --ei crashtest 0
    echo "  records: $(adb shell run-as $P ls files/report 2>&1 | tr '\n' ' ' | tr -d '\r')" | tee -a "$S"
    start "test.2next"
    adb shell input keyevent 4; sleep 2; look "test.3after"   # the dialog closed: on to the display
    adb shell run-as $P sh -c 'cat files/report/crash-*' > "$OUT/test.crash-record.txt" 2>&1
    # the settings screen and its 연결 group (the car search asks 근처 기기 there)
    adb shell am force-stop $P; start "test.4settings" --es open settings:3
    adb shell input keyevent 4; sleep 2; look "test.5back"   # the back key closes the group, the app stays in front
    adb shell am force-stop $P; start "test.6report" --es open report
    adb shell am force-stop $P; start "test.7late" --ei crashtest 20; sleep 14   # a crash 20 s in: not a start crash
    adb shell input keyevent 4; adb shell am force-stop $P; start "test.8notice"

    # 연결 알림 (LinkService, owner 12-12): the fake car linked → a connectedDevice foreground service (types=0x00000010),
    # kept behind the launcher (procState 4 = foreground service), 재연결 중 after the car went, down a minute later
    echo "== test build: 연결 알림" | tee -a "$S"
    fgs(){ echo "  $1: $(adb shell dumpsys activity services $P | grep -m1 -o 'isForeground=[a-z]* foregroundId=[0-9]* types=0x[0-9a-f]*' | tr -d '') $(adb shell dumpsys notification --noredact | grep -A40 "pkg=$P user" | grep -m1 -o 'android.title=String ([^)]*)' | tr -d '') $(adb shell dumpsys activity processes $P | grep -m1 -o 'curProcState=[0-9]*' | tr -d '')" | tee -a "$S"; }
    adb shell input keyevent 4; adb shell am force-stop $P; start "fgs.1linked" --es sim normal; fgs "linked"
    adb shell input keyevent 3; sleep 10; fgs "behind"; look "fgs.2behind"
    adb shell am start -n $P/.MainActivity --es sim off > /dev/null; sleep 10; adb shell input keyevent 3; sleep 2; fgs "car gone"
    sleep 65; fgs "a minute on"; fatal "fgs.3down"
    adb shell am force-stop $P

    # 차 켜지면 자동 실행 (StartReceiver): the car's Bluetooth link faked (FAKE_CAR, test builds only; the emulator has no
    # car), once a drive: on show, behind, or killed (am kill),
    # then the screen on, off, and locked
    echo "== test build: 차 켜지면 자동 실행" | tee -a "$S"
    adb shell input keyevent 4; adb shell am force-stop $P; start "auto.0on" --ez autostart true
    car(){   # <name> [--ez drive true: a new drive]: the fake link, what the receiver said, what is on the screen, the notification
        local n="$1"; shift; set -- "$n" "$*"
        echo "  $1 before: $(adb shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*' | tr -d '
')" | tee -a "$S"
        adb logcat -c; adb shell am broadcast -n $P/.StartReceiver -a com.i30pd.seconddisplay.FAKE_CAR $2 > /dev/null; sleep 8
        echo "  $1 receiver: $(adb logcat -d -s SecondDisplay:I | grep -m1 AUTOSTART | sed 's/^.*AUTOSTART/AUTOSTART/' | tr -d '
')" | tee -a "$S"
        echo "  $1 power: $(adb shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*' | tr -d '
') keyguard: $(adb shell dumpsys window | grep -m1 -o -E 'mDreamingLockscreen=[a-z]*|isKeyguardShowing=[a-z]*|mShowingLockscreen=[a-z]*' | tr -d '
')" | tee -a "$S"
        echo "  $1 note: $(adb shell dumpsys notification --noredact | grep -c "pkg=$P") line(s) of ours" | tee -a "$S"
        look "$1"; fatal "$1"; }
    gone(){ adb shell input keyevent 3; sleep 2; adb shell am kill $P; sleep 2; echo "  (killed: alive=$(adb shell pidof $P | tr -d '
' | grep -c .))" >> "$S"; }
    car "auto.1up"                                   # the display is up: left alone
    adb shell svc power stayon false; adb shell settings put global stay_on_while_plugged_in 0
    adb shell input keyevent 3; sleep 2; car "auto.1home"   # left by the home key in this drive: not again
    D="--ez drive true"
    car "auto.1behind" $D                            # alive behind the launcher, a new drive, screen on: the notification
    adb shell am start -n $P/.MainActivity > /dev/null; sleep 4; adb shell input keyevent 223; sleep 4; car "auto.1behind-off" $D   # alive, screen off on it: opens
    car "auto.1again"                                # the same drive again: left alone
    gone; adb shell input keyevent 223; sleep 4; car "auto.2screen-off" $D   # screen off: the full-screen intent opens it
    gone; adb shell locksettings set-pin 1111 > /dev/null; adb shell input keyevent 223; sleep 2; adb shell input keyevent 224; sleep 3
    car "auto.3locked" $D                               # PIN lock showing: over the lock screen
    adb shell input keyevent 224; adb shell locksettings clear --old 1111 > /dev/null; adb shell wm dismiss-keyguard; sleep 2
    gone; car "auto.4screen-on" $D                      # unlocked, screen on: a heads-up (the display at once only for a companion app)
    adb shell am force-stop $P; start "auto.5opened" --ez autostart true; adb shell input keyevent 4; sleep 3   # closed by the user (back)
    car "auto.6closed"                               # closed in this drive: not again
    adb shell svc power stayon true; adb shell input keyevent 224; adb shell wm dismiss-keyguard; adb shell input keyevent 3; sleep 2   # the installer's steps next: awake, unlocked
fi

if [ -n "$INST" ] && [ -f "$INST" ]; then
    I=com.i30.installer
    echo "== phone installer" | tee -a "$S"
    inst -r "$INST"
    P=$I; adb logcat -c; adb shell am start -n $I/.MainActivity > /dev/null; sleep 12; look "installer.1start"; fatal "installer.1start"
    tap '^설치$'; for i in $(seq 20); do tap '^아니오$' && break; sleep 2; done   # 글꼴 팩도 넣을까요? → 아니오 (asked after the APKs are in)
    sleep 195   # no car: the wait for USB ends after 3 minutes
    look "installer.2failed"; fatal "installer.2failed"
    tap '^기록 보내기$' && { sleep 2; look "installer.3report"; }
    # again in Korean (the app's language only, API 33+), this time with the font pack: the real 13 MB download from the release
    adb shell input keyevent 4; adb shell cmd locale set-app-locales $I --locales ko-KR > /dev/null 2>&1; adb shell am force-stop $I
    adb logcat -c; adb shell am start -n $I/.MainActivity > /dev/null; sleep 12
    tap '^설치$'; for i in $(seq 20); do tap '^예$' && break; sleep 2; done
    sleep 240   # the font pack, then the 3-minute USB wait
    look "installer.4failed_ko"; fatal "installer.4failed_ko"
    grep -o '글꼴 팩: [^"|]*' "$OUT/installer.4failed_ko.texts.txt" | head -3 | sed 's/^/    /' | tee -a "$S"
fi
adb emu kill > /dev/null 2>&1
[ "$FAILED" = 0 ] || { echo "INSTALL FAILED" | tee -a "$S"; exit 1; }
echo done | tee -a "$S"
