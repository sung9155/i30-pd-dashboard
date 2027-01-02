#!/usr/bin/env bash
# Phone installer without a phone or a car: Flow + Adb on the desktop JDK against fake_adbd.py.
# Covers new-key prompt, known-key signature, signature clash reinstall, uninstall (☆ put back), a non-pd_kr navi,
# skipping an identical install, the masked diagnostics file, installing from the kept APKs when the download fails,
# and an uninstall that stops while the navigation patch is still on.
set -euo pipefail
cd "$(dirname "$0")"
command -v python >/dev/null || python(){ python3 "$@"; }   # CI on Linux: python3 only
T=$(mktemp -d); trap 'kill $FAKE 2>/dev/null; rm -rf "$T"' EXIT
mkdir -p "$T/server" "$T/key" "$T/cls"
apks(){ python -X utf8 -c "
import os,sys
for n,k in (('dashboard-i30pd-platform.apk',170000),('myapps-i30pd-platform.apk',9000)):
    open(os.path.join(sys.argv[1],n),'wb').write(b'PK'+os.urandom(k))" "$T/server"; }
apks
# the release information the installs check the APKs' sha256 against (-Di30pd.api), made again with every new pair
rel(){ mkdir -p "$1/tags"; python -X utf8 - "$1" "$T/server" "${2:-}" <<'PY'
import hashlib, json, os, sys
d, s, bad = sys.argv[1], sys.argv[2], sys.argv[3]
a = [{"name": n, "digest": "sha256:" + ("0" * 64 if bad and n.startswith("dashboard") else hashlib.sha256(open(os.path.join(s, n), "rb").read()).hexdigest())}
     for n in ("dashboard-i30pd-platform.apk", "myapps-i30pd-platform.apk")]
for p in ("latest", "tags/test"): open(os.path.join(d, p), "w", encoding="utf-8").write(json.dumps({"tag_name": "v9", "assets": a}))
PY
}
rel "$T/rel"
! grep -n "\.getLongVersionCode(" ../src/com/i30/installer/*.java || { echo "FAIL: getLongVersionCode is Android 9+, the app runs from 8.0"; exit 1; }
javac -encoding UTF-8 -d "$T/cls" ../src/com/i30/installer/Adb.java ../src/com/i30/installer/Flow.java ../../../../shared/src/com/veloster/diagnostics/Report.java FlowTest.java
java -ea -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest notes || { echo "FAIL: release notes"; exit 1; }
java -ea -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest resume "$T/dl" || { echo "FAIL: download resume"; exit 1; }
java -ea -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest nohost "$T/nohost" || { echo "FAIL: no USB host"; exit 1; }
java -ea -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest offline "$T/offline" || { echo "FAIL: offline"; exit 1; }
PORT=$((20000 + RANDOM % 20000))
python -X utf8 fake_adbd.py $PORT "$T/fake.log" "$T/server" & FAKE=$!
for _ in $(seq 50); do grep -q ready "$T/fake.log" 2>/dev/null && break; sleep 0.1; done
BASE="file:///$(cd "$T/server" && pwd -W 2>/dev/null || pwd)"
RAPI="file:///$(cd "$T/rel" && pwd -W 2>/dev/null || pwd)/"
run(){ java -Di30pd.api="$RAPI" -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest $PORT "$BASE" "$T/key" "$1" > "$T/out$2.txt"; }
fail(){ echo "FAIL: $1"; echo "--- fake log"; cat "$T/fake.log"; for f in "$T"/out*.txt; do echo "--- $f"; cat "$f"; done; exit 1; }

run install 1 || fail "1 new key install"
apks; rel "$T/rel"   # a new release: different bytes, so 2 really installs
run install 2 || fail "2 clash reinstall"
run uninstall 3 || fail "3 uninstall"
set +e; run install 4; rc=$?; set -e
[ $rc -eq 3 ] || fail "4 non-pd_kr should stop (rc=$rc)"
run install 5 || fail "5 install"
run install 6 || fail "6 same install again"
java -ea -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest phone "$T/phone" "$T/key" > "$T/outP.txt" || fail "phone app"
run diag 7 || fail "7 diagnostics"
BASE="file:///nowhere/download" run install 8 || fail "8 kept APKs"
printf 'DEX-JAR' > "$T/key/hscandump.jar"
run record 9 || fail "9-10 drive recording"
set +e; run uninstall 11; rc=$?; set -e
[ $rc -eq 3 ] || fail "11 uninstall with the navi patch on should stop (rc=$rc)"
run launch_dash 12 || fail "12 launch the dashboard"
run uninstall 13 || fail "13 uninstall"
set +e; run launch_hub 14; rc=$?; set -e
[ $rc -eq 3 ] || fail "14 launch of a removed app should stop (rc=$rc)"
# 글꼴 팩 (-Dfonts=y answers its question; default no): a stand-in pack and release JSON in a folder (-Di30pd.api)
mkdir -p "$T/api/tags"
python -X utf8 - "$T" "$BASE" <<'PY'
import hashlib, json, os, sys, zipfile
t, base = sys.argv[1], sys.argv[2]
fs = {"VN-Test.ttf": b"\0\1\0\0" + b"t" * 3000, "OFL-Test.txt": "OFL 글꼴".encode()}
z = os.path.join(t, "server", "i30pd-fonts.zip")
with zipfile.ZipFile(z, "w") as f:
    f.writestr("글꼴팩_설치.txt", "USB 맨 위에 풀기"); f.writestr("../evil.ttf", b"x")
    for n, b in fs.items(): f.writestr("i30dashboard/fonts/" + n, b)
    f.writestr("i30dashboard/fonts/SHA256SUMS", "".join("%s  %s\n" % (hashlib.sha256(b).hexdigest(), n) for n, b in fs.items()))
def rel(p, dig):
    a = {"name": "i30pd-fonts.zip", "size": os.path.getsize(z), "digest": "sha256:" + dig, "browser_download_url": base + "/i30pd-fonts.zip"}
    open(p, "w", encoding="utf-8").write(json.dumps({"tag_name": "v9", "assets": [{"name": "dashboard-i30pd-platform.apk"}, a]}))
rel(os.path.join(t, "api", "latest"), hashlib.sha256(open(z, "rb").read()).hexdigest())
rel(os.path.join(t, "api", "tags", "test"), "0" * 64)   # a tampered pack on the other channel
PY
API="file:///$(cd "$T/api" && pwd -W 2>/dev/null || pwd)/"
runf(){ java -Di30pd.api="$API" -Dfonts=y -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest $PORT "$1" "$T/key" install > "$T/out$2.txt"; }
runf "$BASE" 15 || fail "15 install with the font pack"
runf "$BASE" 16 || fail "16 font pack again"
mkdir -p "$T/server/download/test"; cp "$T/server/"*.apk "$T/server/download/test/"
runf "$BASE/download/test" 17 || fail "17 tampered font pack"
rel "$T/bad" bad   # a dashboard APK that is not the release's: stops before the car is touched
set +e; java -Di30pd.api="file:///$(cd "$T/bad" && pwd -W 2>/dev/null || pwd)/" -Dsun.stdout.encoding=UTF-8 -cp "$T/cls" com.i30.installer.FlowTest $PORT "$BASE" "$T/key" install > "$T/out18.txt"; rc=$?; set -e
[ $rc -eq 3 ] && grep -q 'SHA-256' "$T/out18.txt" || fail "18 a download that is not the release's should stop (rc=$rc)"

L="$T/fake.log"
grep -q 'FAKE ERROR' "$L" && fail "fake adbd rejected something"
c(){ awk -v n="== connection $1" '$0==n{on=1;next} /^== connection/{on=0} on' "$L"; }
c 1 | head -1 | grep -qx 'auth pubkey' || fail "1 should send the public key"
[ "$(c 1 | grep -c '^push ')" = 2 ] && c 1 | grep -q 'push /data/local/tmp/dashboard-i30pd-platform.apk 170002' || fail "1 pushes"
[ "$(c 1 | grep -c 'pm install')" = 2 ] && c 1 | grep -q 'am start' || fail "1 installs + 내 앱"
c 1 | grep -qF 'am broadcast -f 32 -n com.veloster.dashboard/.BootReceiver -a com.veloster.dashboard.WAY_BACK_ASK' || fail "1 asks for the way back after the install"
grep -q "PROGRESS 100 대시보드 전송 (USB)" "$T/out1.txt" && grep -q "PROGRESS -1 '내 앱' 설치 (내비)" "$T/out1.txt" || fail "1 progress bar: push to 100 %, install as a moving bar"
c 2 | head -1 | grep -qx 'auth signature' || fail "2 should sign with the saved key"
c 2 | grep -q 'pm uninstall com.veloster.dashboard' && [ "$(c 2 | grep -c 'pm install')" = 3 ] || fail "2 clash → uninstall → reinstall"
grep -q '다른 서명' "$T/out2.txt" || fail "2 should ask before uninstalling"
[ "$(c 3 | grep -c 'pm uninstall')" = 2 ] && ! c 3 | grep -q 'push' || fail "3 uninstall only"
c 3 | grep -q 'service call com.hkmc.micom.mode 34 s16 com.mobis.intent.action.CUSTOM_SHORTCUT' && grep -q '원래대로' "$T/out3.txt" || fail "3 puts ☆ back"
! c 1 | grep -q 'service call' || fail "1 install must not touch ☆"
! c 4 | grep -qE 'push|pm ' && grep -q 'pd_kr2' "$T/out4.txt" || fail "4 must not touch a non-pd_kr navi"
[ "$(c 5 | grep -c '^push ')" = 2 ] || fail "5 installs both"
! c 6 | grep -qE '^push |pm install' && [ "$(c 6 | grep -c '^pull ')" = 2 ] && [ "$(grep -c '건너뜀' "$T/out6.txt")" = 2 ] || fail "6 skips identical apps"
! c 7 | grep -qE '^push |pm |service call' || fail "7 diagnostics must not change the car"
D=$(sed -n 's/^DIAG //p' "$T/out7.txt"); [ -f "$D" ] || fail "7 no diagnostics file"
grep -q 'persist.sys.key.custom: com.hkmc.intent.action.MYMENU_SHORTCUT' "$D" && grep -q 'versionName=1.9' "$D" && grep -q 'draw avg' "$D" || fail "7 diagnostics content"
grep -q 'support Can2BPDMessage' "$D" && ! grep -q '9999-8888\|Unable to open' "$D" && grep -q '^ro.daudio.telematics.features: ' "$D" || fail "7 CAN table line only"
grep -q 'VN-ERROR 1 1794880000000 rear_view' "$D" && grep -q 'errors.previous.log: 없음' "$D" && grep -q "읽지 못함 (run-as: Package" "$D" || fail "7 error records"
grep -A1 '^\[i30 보조화면 다운로드]' "$D" | grep -q 'i30 보조화면 정보 오류\|phone.json 형식 오류' || fail "7 diagnostics has the phone app line"
! grep -qE '00:1A:7D|1234-5678|kim@example' "$D" && grep -q '<MAC>' "$D" && grep -q '<전화번호>' "$D" && grep -q '<메일>' "$D" || fail "7 diagnostics must be masked"
[ "$(grep -c 'draw avg' "$D")" -le 1000 ] || fail "7 log tail is capped"
grep -q '이전에 다운로드한' "$T/out8.txt" && ! c 8 | grep -q '^push ' || fail "8 falls back to the kept APKs"
for n in 9 10; do
  c $n | grep -q '^push /data/local/tmp/hscandump.jar 7' && c $n | grep -q 'HscanDump [0-9]* raw' || fail "$n pushes the dumper and runs it"
  ! c $n | grep -qE 'pm |service call|rm ' || fail "$n recording must not change the car"
done
Z=$(sed -n 's/^DIAG //p' "$T/out9.txt"); [ -f "$Z" ] && [ "${Z%.zip}" != "$Z" ] || fail "9 no zip"
python -X utf8 -c "
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); [n] = z.namelist(); t = z.read(n).decode()
assert n.startswith('i30pd_drive_') and t.startswith('# DRIVE'), n
assert t.count('RAW ') == 600 and 'conn9 0299' in t and 'conn10 0299' in t, 'both parts'
assert t.index('# DROP') < t.index('conn10 0000'), 'drop marked between the parts'
" "$Z" || fail "9-10 zip content"
grep -q '다시 연결합니다' "$T/out9.txt" && grep -q '주행 기록을 만들었습니다' "$T/out9.txt" || fail "9-10 messages"
[ ! -f "${Z%.zip}.txt" ] || fail "9 text left next to the zip"
c 3 | grep -q 'pm path com.mnsoft.navi' || fail "3 uninstall looks at the navi first (stock: goes on)"
grep -q 'PC 설치기 5번' "$T/out3.txt" && ! grep -q '순정 상태로' "$T/out3.txt" && grep -q '순정 상태로' "$T/out13.txt" || fail "3 시동 안내 1초 left: says to undo it on the PC (13: stock, 순정 상태)"
c 11 | grep -q 'pm path com.mnsoft.navi' && ! c 11 | grep -qE 'pm uninstall|service call' || fail "11 the navi patch is on: nothing may be removed"
grep -q '내비 → 원래대로' "$T/out11.txt" && ! grep -qE '삭제 완료|순정 상태' "$T/out11.txt" || fail "11 says what to do first, never 삭제 완료"
c 12 | grep -qxF 'shell am start -n com.veloster.dashboard/.DashboardActivity' || fail "12 starts the dashboard's activity"
! c 12 | grep -qE '^push |pm install|pm uninstall|service call' && grep -q '계기판 열림' "$T/out12.txt" && grep -q '플로팅' "$T/out12.txt" && grep -q "아이콘 다시: '내 앱'" "$T/out12.txt" || fail "12 launch changes nothing and says how to get the icon back"
grep -qx 'STOP 설치 안 됨 · 먼저 설치' "$T/out14.txt" && ! c 14 | grep -q 'am start' || fail "14 not installed: short stop, nothing started"
for n in 1 2 5 6 8; do ! c $n | grep -q 'sdcard' || fail "$n no font pack unless asked"; done
grep -q 'ASK 글꼴 팩도 넣을까요?' "$T/out1.txt" || fail "1 asks about the font pack"
[ "$(c 15 | grep -c '^push /sdcard/i30dashboard/fonts/')" = 3 ] && c 15 | grep -q '^push /sdcard/i30dashboard/fonts/VN-Test.ttf 3004$' \
  && ! c 15 | grep -q evil && grep -q '새로 3 · 이미 있음 0' "$T/out15.txt" || fail "15 font pack pushed (3 files, nothing outside the folder)"
[ "$(grep '^PROGRESS' "$T/out15.txt" | tail -1)" = "PROGRESS 0 null" ] || fail "15 the progress bar is gone when the run ends"
! c 16 | grep -q '^push /sdcard' && grep -q '새로 0 · 이미 있음 3' "$T/out16.txt" || fail "16 font pack already there: skipped"
! c 17 | grep -q '^push /sdcard' && grep -q '글꼴 팩: 다운로드한 파일이 릴리스 정보와 달라 건너뜁니다' "$T/out17.txt" && grep -q '설치 완료\|건너뜀' "$T/out17.txt" || fail "17 tampered font pack skipped, install goes on"
echo "OK: phone installer flow (16 scenarios + phone app + download resume + offline + no USB host)"
