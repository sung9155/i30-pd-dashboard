#!/bin/bash
# PC installers without a car: install.ps1 / 설치.command against fakeadb.py, in Windows Git Bash (powershell.exe, cygpath).
# Covers install, the same install again (skipped), a new release (installed), diagnostics (masked, read only),
# uninstall (☆ put back), and the self-update against fakerelease.py (same version: quiet, tampered: refused, newer: replaced
# and restarted, the other channel's newer one: ignored, offline: carries on). No network needed.
# The ZIP layout: only "i30 PD 설치" at the top (the rest in files/), the launcher itself (Windows), and an installer of the old
# flat layout (git: OLD below) updating itself from the same ZIP (Windows) or refusing it (mac).
# The window installer: the -Gui/--gui status lines, the window's update, and on Windows (powershell.exe there) the gui.ps1
# window itself, opened and driven by VN_GUI_* (install, ask no/yes, uninstall, update).
# usage: bash run.sh win|mac|linux   (mac and linux both run 설치.command, with I30PD_OS set: this is Git Bash, neither)
# Outside Git Bash (CI on Linux): no cygpath, and python may be only python3.
command -v cygpath >/dev/null || cygpath(){ echo "${@: -1}"; }
command -v python >/dev/null || python(){ python3 "$@"; }
F="$(cd "$(dirname "$0")" && pwd)"; I="$(dirname "$F")"; WHO="$1"; [ "$WHO" = linux ] && OSV=Linux || OSV=Darwin
SRV="$F/server"; FW="$(cygpath -w "$F")"
# fake GitHub releases for every run (never the real one: a newer real installer would replace these files under -Yes).
# Both channels start with ZIPs of this very installer, so no update is offered until a scenario puts a newer one there.
R="$F/rel"; rm -rf "$R" "$F/kit"; mkdir -p "$R"
for c in stable test; do python -X utf8 "$I/../../scripts/release.py" installers $c --out "$(cygpath -m "$R/$c")" > /dev/null || { echo "FAIL[$WHO]: zips"; exit 1; }; done
cp -r "$R/stable" "$R/orig"   # kit orig = a user folder unzipped from the current stable ZIP
python -X utf8 "$I/../../scripts/release.py" installers stable --label 2099-01-01 --out "$(cygpath -m "$R/new")" > /dev/null
python "$F/fakerelease.py" "$(cygpath -m "$R")" & RPID=$!; trap 'kill $RPID 2>/dev/null' EXIT
for _ in $(seq 50); do [ -s "$R/port" ] && break; sleep 0.1; done
export I30PD_API="http://127.0.0.1:$(cat "$R/port")"
case $WHO in win) ZIP=i30pd-installer-windows.zip; MAIN=files/install.ps1; LAUNCH='i30 PD 설치.cmd' ;; mac) ZIP=i30pd-installer-mac.zip; MAIN=files/설치.command; LAUNCH='i30 PD 설치.command' ;;
  *) ZIP=i30pd-installer-linux.zip; MAIN=install.sh ;; esac
top(){ (cd "$F/kit" && ls -A | tr '\n' '|'); }   # what the user sees after unzipping
kit(){ rm -rf "$F/kit"; python -c "import sys,zipfile; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])" "$(cygpath -m "$R/$1/$ZIP")" "$(cygpath -m "$F/kit")"; SCRIPT="$F/kit/$MAIN"; }
apks(){ mkdir -p "$SRV"; python -c "
import os,sys
for n,k in (('dashboard-i30pd-platform.apk',170000),('myapps-i30pd-platform.apk',9000)):
    open(os.path.join(sys.argv[1],n),'wb').write(b'PK'+os.urandom(k))" "$SRV"; }
reset(){ rm -rf "$F/inst" "$F/tmp" "$F/calls.log" "$F/home"; echo com.veloster.carplayhub.STAR_KEY > "$F/star.txt"; }
run(){ # args after mode
  rm -f "$F/calls.log"
  if [ $WHO = win ]; then powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "${SCRIPT:-$I/install.ps1}")" -AdbPath "$FW\\adb.cmd" -Yes "$@"
  else HOME="$F/home" I30PD_OS=$OSV bash "${SCRIPT:-$I/설치.command}" --adb "$F/adb" --yes "$@"; fi > "$F/out.txt" 2>&1; echo $? > "$F/rc"
}
fail(){ echo "FAIL[$WHO]: $1"; cat "$F/out.txt"; exit 1; }
BASE="file:///$(cygpath -m "$SRV")"
reset; apks
if [ $WHO = win ]; then A=(-ApkBase "$BASE"); else A=(--apk-base "$BASE"); fi
FAKE_PUSH_SECS=3 run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "1 install"
grep -q 'shell am broadcast -f 32 -n com.veloster.dashboard/.BootReceiver -a com.veloster.dashboard.WAY_BACK_ASK' $F/calls.log || fail "1 asks for the way back after the install"
grep -q 'shell ls -l .*data/local/tmp/dashboard-i30pd-platform.apk' $F/calls.log && [ "$(grep -c '#] 100%' $F/out.txt)" -ge 4 ] || fail "1 progress bars (2 downloads, 2 pushes at 100 %)"
run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && ! grep -q 'pm install' $F/calls.log && [ "$(grep -c '건너뜀' $F/out.txt)" = 2 ] || fail "2 same install skipped"
apks; run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "3 new release installs"
# a downloaded APK whose sha256 is not the release's (its digest) stops before the car (owner 12-12); the release's own goes on
cp "$SRV"/*.apk "$R/stable/"; touch "$R/stable/dashboard-i30pd-platform.apk.bad"
run "${A[@]}"; [ "$(cat $F/rc)" != 0 ] && grep -q 'SHA-256' $F/out.txt && ! grep -q 'pm install' $F/calls.log || fail "3b an APK that is not the release's stops"
rm -f "$R/stable/dashboard-i30pd-platform.apk.bad"; run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] || fail "3c the release's own APKs go on"
rm -f "$R/stable/"*.apk
# --- after an install (12-26)
# 끝 안내가 잘리지 않는다: its quotes broke the line (Windows: a red error, the Factory Test keys gone)
off_note(){ tr -d '\r\n ' < $F/out.txt | grep -q "계기판'시동때USB디버깅켜기'가꺼져있을때.*6500" && ! grep -q 'FullyQualifiedErrorId' $F/out.txt; }
apks; run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && off_note || fail "N1 the USB debugging note is whole"
# $1 is nowhere in $LG, any case (Git Bash: grep -iF aborts, which '!' takes for a pass)
clean(){ tr A-Z a-z < "$LG" | grep -aF -- "$(echo "$1" | tr A-Z a-z)" >/dev/null; [ $? = 1 ]; }
# a stopped run's record: no user folder, no PC name, the rest there
PC="$(hostname)"; PC="${PC%%.*}"; FAKE_PRODUCT="$PC" run "${A[@]}"
if [ $WHO = win ]; then LG="$(ls -t "$(cygpath -u "$LOCALAPPDATA")"/i30pd-installer/install_*.log | head -1)"; ME="$USERNAME"; else LG="$(find "$F/home" -name 'install_*.log' | xargs ls -t | head -1)"; ME="$F/home"; fi
[ "$(cat $F/rc)" != 0 ] && grep -q '^ERROR: ' "$LG" && grep -q 'FAKE123' "$LG" && clean "$PC" && clean "$ME" && grep -q '<PC>' "$LG" && grep -q '%USERPROFILE%\|~/' "$LG" || { cp "$LG" "$F/out.txt"; fail "N2 the record of a stopped run is masked"; }
if [ $WHO = win ]; then   # 이전 버전으로 (9번): what is kept is the last build that was replaced, whatever fails
  K="$F/tmp/i30pd-prev.apk"; IN="$F/inst/com.veloster.dashboard.apk"
  cp "$IN" "$F/a.bin"; apks; run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && cmp -s "$K" "$F/a.bin" && [ ! -e "$F/tmp/i30pd-prev.new" ] || fail "N3 the replaced build is kept"
  apks; FAKE_FAIL=INSTALL_FAILED_INVALID_APK run "${A[@]}"; [ "$(cat $F/rc)" != 0 ] && cmp -s "$K" "$F/a.bin" && [ ! -e "$F/tmp/i30pd-prev.new" ] || fail "N4 a failed install leaves the kept one"
  FAKE_FULL=1 run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && cmp -s "$K" "$F/a.bin" && [ ! -e "$F/tmp/i30pd-prev.new" ] || fail "N5 a copy cut short is never the kept one"
  apks; FAKE_ROOM=1 run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && cmp -s "$K" "$F/a.bin" || fail "N6 no room with the new copy: installed without it"
  rm -f "$F/a.bin"
  # 창: every button that starts something is off while one runs
  for b in $(grep -oE '\$[a-z]+Btn = Btn' "$I/gui.ps1" | grep -oE '[a-z]+Btn'); do case $b in cancelBtn|fileBtn) ;; *) grep 'function Idle' "$I/gui.ps1" | grep -q "\$$b\b" || fail "N7 window: $b stays on during a run" ;; esac; done
fi
# 테스트 → 정식: the menu and INSTALL.md say what the refusal and the FAQ say ([삭제] first)
for f in "$I/install.ps1" "$I/설치.command" "$I/../../INSTALL.md"; do ! grep -q '정식으로 다시 설치하면\|다시 실행해 정식을 고르면' "$f" && grep -q '정식으로 돌아갈 때는 .*\[삭제\]한 뒤 정식' "$f" || fail "N8 the way back to 정식 ($f)"; done
echo "OK[$WHO]: end note, masked record, kept build"
# --- end
# 앱 띄우기 (-Launch / --launch): the installed app's start activity only, nothing installed or removed
if [ $WHO = win ]; then run -Launch dash; else run --launch dash; fi
[ "$(cat $F/rc)" = 0 ] && grep -q 'shell am start -n com.veloster.dashboard/.DashboardActivity' $F/calls.log && ! grep -qE 'pm install|uninstall|push|service call' $F/calls.log   && grep -q '계기판 열림' $F/out.txt && grep -q "아이콘 다시: '내 앱'" $F/out.txt || fail "L1 launch the dashboard"
if [ $WHO = win ]; then run -Diag; else run --diag; fi
D="$(python -X utf8 "$F/madepath.py" "$F/out.txt")"; [ $WHO = win ] && D="$(cygpath -u "$D")"   # the line can wrap at a space (long OneDrive desktop path)
[ "$(cat $F/rc)" = 0 ] && [ -f "$D" ] || fail "4 diag file ($D)"
! grep -qE 'pm install|uninstall|service call|push' $F/calls.log || fail "4 diag must not change the car"
grep -q 'persist.sys.key.custom: com.veloster.carplayhub.STAR_KEY' "$D" && grep -q 'versionName=1.9' "$D" && grep -q 'draw avg' "$D" && grep -q '이 PC 설치기 기록' "$D" || fail "4 diag content"
! grep -qE '00:1A:7D|1234-5678|9876-5432|kim@example|FAKE123' "$D" && ! grep -qF "$([ $WHO = win ] && cygpath -w "$USERPROFILE" || echo "$F/home")" "$D" && grep -q '<MAC>' "$D" && grep -q '<전화번호>' "$D" && grep -q '<메일>' "$D" && grep -q '<기기번호>' "$D" || { cp "$D" "$F/diag_$WHO.txt"; fail "4 diag masking"; }
[ "$(grep -c 'draw avg' "$D")" -le 1500 ] || fail "4 log capped"
grep -q '^\[앱 오류 기록\]' "$D" && grep -q 'VN-ERROR 1 1794880000000 rear_view' "$D" && grep -q 'errors.previous.log: 없음' "$D" && grep -q '읽지 못함 (run-as: Package' "$D" || { cp "$D" "$F/diag_$WHO.txt"; fail "4 diag has the apps' error records (run-as, read only)"; }
NO="$(head -1 "$D" | grep -aoE '신고 번호: [2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}')"; [ -n "$NO" ] && grep -qaF "$NO (답은" $F/out.txt || fail "4 diag starts with a report number, said on the screen too"
cp "$D" "$F/diag_$WHO.txt"; rm -f "$D"
grep -q 'support Can2BPDMessage' "$F/diag_$WHO.txt" && ! grep -q '9999-8888\|Unable to open' "$F/diag_$WHO.txt" && grep -q '^ro.daudio.telematics.features: ' "$F/diag_$WHO.txt" || fail "4 diag keeps only the CAN table line, with the features prop"
grep -q '^ro.product.vehicleinfo1: ' "$F/diag_$WHO.txt" && grep -q '^ro.product.vehicleinfo2: ' "$F/diag_$WHO.txt" && grep -q '^ro.product.name2: ' "$F/diag_$WHO.txt" || fail "4 diag has the car's model codes"
# another car (owner 12-22, CarModel): 진단 기록 yes, install no
export FAKE_PRODUCT=jsn_kr   # the Veloster N: not the JS, never installed
if [ $WHO = win ]; then run -Diag; else run --diag; fi
D="$(python -X utf8 "$F/madepath.py" "$F/out.txt")"; [ $WHO = win ] && D="$(cygpath -u "$D")"
[ "$(cat $F/rc)" = 0 ] && grep -q 'ro.product.name: jsn_kr' "$D" && grep -q '다른 차종: jsn_kr (기록만)' $F/out.txt || fail "4b another car's diag"
rm -f "$D"; for FAKE_PRODUCT in jsn_kr adpe_kr2 adpehev_kr adpe ad_kr2 pd_kr2 js_kr2 lfflhev_kr2 lfflphev lffl_kr2 ighev_kr2 ighev19 ig19_kr2 ig_kr2 ig osev_kr os_kr2 nc18_kr2 vf aeev_kr; do   # look-alike names too: only exactly the cars in CarModel; the EVs not
  run "${A[@]}"; [ "$(cat $F/rc)" != 0 ] && ! grep -qE 'pm install|push' $F/calls.log || fail "4c no install on another car ($FAKE_PRODUCT)"; done
export FAKE_PRODUCT=ad_kr; run "${A[@]}"; [ "$(cat $F/rc)" = 0 ] && grep -q '다른 차종: ad_kr (시험 · 실차에서 확인 전)' $F/out.txt || fail "4d the AD (시험) installs"
# the Veloster JS (시험, owner 12-25): only apps with its signal table (assets/cars/js_kr, v1.36.2 on), from either channel or from beside the installer
export FAKE_PRODUCT=js_kr; reset; [ $WHO = win ] && CH=-Channel || CH=--channel
for c in stable test; do run "${A[@]}" $CH $c; [ "$(cat $F/rc)" != 0 ] && grep -q '벨로스터 JS용 신호 표가 없습니다' $F/out.txt && ! grep -qE 'pm install|push' $F/calls.log || fail "4e the JS: no app without its table ($c)"; done
printf 'assets/cars/js_kr' >> "$SRV/dashboard-i30pd-platform.apk"
for c in stable test; do reset; run "${A[@]}" $CH $c; [ "$(cat $F/rc)" = 0 ] && grep -q '다른 차종: js_kr (시험 · 실차에서 확인 전)' $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4f the JS (시험) installs ($c)"; done
if [ $WHO = win ]; then run -Diag; else run --diag; fi
D="$(python -X utf8 "$F/madepath.py" "$F/out.txt")"; [ $WHO = win ] && D="$(cygpath -u "$D")"
[ "$(cat $F/rc)" = 0 ] && grep -q 'ro.product.name: js_kr' "$D" && ! grep -qE 'pm install|uninstall|push' $F/calls.log || fail "4g the JS's diag"; rm -f "$D"
if [ $WHO = win ]; then run -Uninstall; else run --uninstall; fi
[ "$(cat $F/rc)" = 0 ] && [ -z "$(ls $F/inst)" ] || fail "4h the JS: removed"
# the LF Sonata facelift (시험, owner 12-25): only the table counts, 정식 or 테스트
export FAKE_PRODUCT=lffl_kr; reset; run "${A[@]}" $CH stable; [ "$(cat $F/rc)" != 0 ] && grep -q '쏘나타 뉴 라이즈용 신호 표가 없습니다' $F/out.txt && ! grep -qE 'pm install|push' $F/calls.log || fail "4i the LF: no app without its table"
printf 'assets/cars/lffl_kr' >> "$SRV/dashboard-i30pd-platform.apk"; reset; run "${A[@]}" $CH stable
[ "$(cat $F/rc)" = 0 ] && grep -q '다른 차종: lffl_kr (시험 · 실차에서 확인 전)' $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4j the LF (시험) installs any build with its table"
# the AD facelift (시험, owner 12-25): only the table counts, 정식 or 테스트
export FAKE_PRODUCT=adpe_kr; reset; run "${A[@]}" $CH stable; [ "$(cat $F/rc)" != 0 ] && grep -q '아반떼 AD 후기형용 신호 표가 없습니다' $F/out.txt && ! grep -qE 'pm install|push' $F/calls.log || fail "4k the AD facelift: no app without its table"
printf 'assets/cars/adpe_kr' >> "$SRV/dashboard-i30pd-platform.apk"; reset; run "${A[@]}" $CH stable
[ "$(cat $F/rc)" = 0 ] && grep -q '다른 차종: adpe_kr (시험 · 실차에서 확인 전)' $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4l the AD facelift (시험) installs any build with its table"
# the Grandeur IG (시험, owner 12-25): the same
export FAKE_PRODUCT=ig_kr; reset; run "${A[@]}" $CH stable; [ "$(cat $F/rc)" != 0 ] && grep -q '그랜저 IG용 신호 표가 없습니다' $F/out.txt && ! grep -qE 'pm install|push' $F/calls.log || fail "4m the Grandeur IG: no app without its table"
printf 'assets/cars/ig_kr' >> "$SRV/dashboard-i30pd-platform.apk"; reset; run "${A[@]}" $CH test
[ "$(cat $F/rc)" = 0 ] && grep -q '다른 차종: ig_kr (시험 · 실차에서 확인 전)' $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4n the Grandeur IG (시험) installs a test build"
grep -q '표준형 내비는' $F/out.txt && fail "4n2 the Grandeur IG with Blue Link: no word about a unit without values"
export FAKE_DEVICE=daudiopluslow_ig_kr; reset; run "${A[@]}" $CH test; unset FAKE_DEVICE
[ "$(cat $F/rc)" = 0 ] && grep -q '표준형 내비는 RPM' $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4n3 the Grandeur IG without Blue Link: told that no values come, installed all the same"
reset; run "${A[@]}" $CH stable; [ "$(cat $F/rc)" = 0 ] && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4o the Grandeur IG: a 정식 build with its table"
# the Kona, the Venue and the Grandeur IG facelift (시험, owner 12-28; the Tucson and the Santa Fe go the same way, FlowTest and the name list): one text for the cars opened later
for FAKE_PRODUCT in os19_kr qx_kr ig19_kr vf_kr vfsd_kr nc18_kr lfflhev_kr lfflphev_kr aehev_kr aephev_kr ighev_kr ighev19_kr; do reset; run "${A[@]}" $CH test; [ "$(cat $F/rc)" != 0 ] && grep -q "이 차($FAKE_PRODUCT)용 신호 표가 없습니다" $F/out.txt && ! grep -qE 'pm install|push' $F/calls.log || fail "4p $FAKE_PRODUCT: no app without its table"
printf "assets/cars/$FAKE_PRODUCT" >> "$SRV/dashboard-i30pd-platform.apk"; reset; run "${A[@]}" $CH test
[ "$(cat $F/rc)" = 0 ] && grep -q "다른 차종: $FAKE_PRODUCT (시험 · 실차에서 확인 전)" $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "4q $FAKE_PRODUCT (시험) installs a build with its table"; done
export FAKE_PRODUCT=ad_kr; reset; run "${A[@]}"   # the apps are back for what follows
unset FAKE_PRODUCT
if [ $WHO = win ]; then FAKE_NAVI=patched run -Uninstall; else FAKE_NAVI=patched run --uninstall; fi   # 내비 패치 still on: stops before anything is removed
[ "$(cat $F/rc)" != 0 ] && grep -q '내비 → 원래대로' $F/out.txt && ! grep -qE '삭제 완료|순정 상태' $F/out.txt && grep -q 'pm path com.mnsoft.navi' $F/calls.log || fail "5 uninstall with the navi patch on: says what to do first"
! grep -qE 'uninstall|service call' $F/calls.log && [ "$(ls $F/inst | wc -l | tr -d ' ')" = 2 ] && grep -q STAR_KEY $F/star.txt || fail "5 uninstall with the navi patch on: nothing removed, ☆ stays"
if [ $WHO = win ]; then FAKE_GONE=1 run -Uninstall; else FAKE_GONE=1 run --uninstall; fi   # cable out mid-way: not "삭제 완료"
[ "$(cat $F/rc)" != 0 ] && grep -q '연결이 끊긴' $F/out.txt && ! grep -q '삭제 완료' $F/out.txt || fail "5 uninstall with the car gone"
echo com.veloster.carplayhub.STAR_KEY > "$F/star.txt"
if [ $WHO = win ]; then run -Uninstall; else run --uninstall; fi
[ "$(cat $F/rc)" = 0 ] && grep -q '원래대로' $F/out.txt && [ -z "$(ls $F/inst)" ] || fail "5 uninstall + ☆"
if [ $WHO = win ]; then run -Launch hub; else run --launch hub; fi
[ "$(cat $F/rc)" != 0 ] && grep -q '설치 안 됨 · 먼저 설치' $F/out.txt && ! grep -q 'am start' $F/calls.log || fail "L2 launch of an app that is not there"
# window installer: the -Gui/--gui protocol (no number, no Enter, status lines, @@ASK answered on stdin) and, on Windows, the window
rungui(){ # stdin = the answers
  rm -f "$F/calls.log"
  if [ $WHO = win ]; then powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "${SCRIPT:-$I/install.ps1}")" -AdbPath "$FW\adb.cmd" -Gui "$@"
  else HOME="$F/home" I30PD_OS=$OSV bash "${SCRIPT:-$I/설치.command}" --adb "$F/adb" --gui "$@"; fi > "$F/out.txt" 2>&1; echo $? > "$F/rc"
}
last(){ tr -d '\r' < "$F/out.txt" | grep . | tail -1; }
if [ $WHO = win ]; then GD=-Diag; GB=(-ApkBase "$BASE"); else GD=--diag; GB=(--apk-base "$BASE"); fi
reset; FAKE_ABSENT=2 rungui "${GB[@]}" < /dev/null
[ "$(cat $F/rc)" = 0 ] && [ "$(grep -c '^@@WAIT [0-9]* ' $F/out.txt)" -ge 2 ] && last | grep -q "^@@DONE ok 차 화면에 '내 앱'이 열립니다" \
  && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] && grep -q '^@@STEP ' $F/out.txt && ! grep -q 'Enter' $F/out.txt || fail "G1 gui install waits for the car, asks nothing"
grep -q '^@@PROG 100 ① 전송 (USB)' $F/out.txt && grep -q '^@@PROG -1 ② 설치 (내비)' $F/out.txt && grep -q '^@@PROG off' $F/out.txt && ! grep -q '#]' $F/out.txt || fail "G1 gui progress lines (no console bar)"
rungui $GD < /dev/null; GF="$(tr -d '\r' < $F/out.txt | sed -n 's/^@@FILE //p' | tail -1)"; [ $WHO = win ] && GF="$(cygpath -u "$GF")"
[ "$(cat $F/rc)" = 0 ] && [ -f "$GF" ] && last | grep -q '^@@DONE ok 진단 기록' && ! grep -qE 'pm install|uninstall|push' $F/calls.log || fail "G2 gui diag names the file"
rm -f "$GF"
if [ $WHO != win ]; then   # Windows: the window answers only when asked (below), as an adb child could read an answer written up front
  reset; printf 'n\n' | FAKE_BUILD=eng.vmadmin.20990101.000000 rungui "${GB[@]}"
  [ "$(cat $F/rc)" != 0 ] && grep -q '^@@ASK 그래도 계속할까요?' $F/out.txt && last | grep -q '^@@DONE fail 사용자 취소' && ! grep -q 'pm install' $F/calls.log || fail "G3 gui ask no"
  printf 'y\n' | FAKE_BUILD=eng.vmadmin.20990101.000000 rungui "${GB[@]}"
  [ "$(cat $F/rc)" = 0 ] && last | grep -q '^@@DONE ok' && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "G4 gui ask yes"
  echo "OK[$WHO]: gui protocol (wait, diag file, ask no, ask yes)"
elif command -v powershell.exe >/dev/null; then
  # the window itself (gui.ps1): opens, lays out, presses a button by itself, answers @@ASK, shows the result banner
  winrun(){ # mode answer
    rm -f "$F/gui.txt" "$F/calls.log"
    VN_GUI_SMOKE="$(cygpath -w "$F/gui.txt")" VN_GUI_AUTORUN="$1" VN_GUI_ANSWER="$2" VN_GUI_ARGS="-AdbPath \"$FW\adb.cmd\" -ApkBase $BASE" \
      timeout 300 powershell.exe -NoProfile -STA -ExecutionPolicy Bypass -File "$(cygpath -w "${GUIPS:-$I/gui.ps1}")" > "$F/out.txt" 2>&1
    [ -f "$F/gui.txt" ] || fail "window $1: no result file (window did not open or did not finish)"
    ! grep -q FullyQualifiedErrorId "$F/out.txt" || fail "window $1: PowerShell errors"
  }
  # log box floor 100 px: the squeeze bug left a sliver. Measured at the window height Windows allows on a 768 px screen
  # (788, the CI runner's), on any PC: a big screen here passed while CI gave 69 (2026-12-08, the 앱 띄우기 row). Now ~113.
  VN_GUI_MAXH=788 winrun '' ''; grep -q 'i30 PD 대시보드 설치' "$F/gui.txt" && grep -q '설치기 20' "$F/gui.txt" && [ "$(sed -n 's/^LOG //p' "$F/gui.txt" | tr -d '\r')" -ge 100 ] \
    || { cat "$F/gui.txt"; fail "W1 window opens (title, version, log box height)"; }
  reset; FAKE_ABSENT=2 winrun install ''
  grep -q '^BANNER ok' "$F/gui.txt" && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || { cat "$F/gui.txt"; fail "W2 window install"; }
  reset; FAKE_BUILD=eng.vmadmin.20990101.000000 winrun install n
  grep -q '그래도 계속할까요? → 아니오' "$F/gui.txt" && grep -q '^BANNER fail 사용자 취소' "$F/gui.txt" && ! grep -q 'pm install' $F/calls.log || { cat "$F/gui.txt"; fail "W3 window ask no"; }
  FAKE_BUILD=eng.vmadmin.20990101.000000 winrun install y
  grep -q '그래도 계속할까요? → 예' "$F/gui.txt" && grep -q '^BANNER ok' "$F/gui.txt" && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || { cat "$F/gui.txt"; fail "W4 window ask yes"; }
  winrun launchdash ''
  grep -q '^BANNER ok 계기판 열림' "$F/gui.txt" && grep -q 'DashboardActivity' $F/calls.log || { cat "$F/gui.txt"; fail "WL1 window launch"; }
  winrun uninstall n
  grep -q '^BANNER ok 삭제 완료' "$F/gui.txt" && grep -q '원래대로' "$F/gui.txt" && [ -z "$(ls $F/inst)" ] || { cat "$F/gui.txt"; fail "W5 window uninstall + ☆"; }
  winrun launchhub ''
  grep -q '^BANNER fail 설치 안 됨 · 먼저 설치' "$F/gui.txt" && ! grep -q 'am start' $F/calls.log || { cat "$F/gui.txt"; fail "WL2 window launch, not installed"; }
  echo "OK[$WHO]: gui protocol (wait, diag file); window (opens, install, ask no, ask yes, launch, uninstall)"
fi
# USB 업데이트 메모리 (-UsbStick / --usb-stick): stand-in disks (fakedisks.py, never a real disk) and a bundle on the fake 'test'
# release only. Internal, external-HDD and boot disks never listed; FAT32 copied onto (other files kept, old i30-update replaced);
# not FAT32 formatted only after both yeses (Windows: diskpart, a big stick 32000 MB; mac: diskutil eraseDisk); -Yes never formats;
# stable without a bundle, no stick, a tampered bundle refused. Linux: the checked folder in the home folder, no disk touched.
DK="$F/disks"; export I30PD_DISKS="$(cygpath -m "$DK/disks.json")"
python -X utf8 - "$(cygpath -m "$R/test/i30-usb-update.zip")" <<'PY'
import hashlib, os, sys, zipfile
apps = [("com.veloster.dashboard", "dashboard.apk", os.urandom(30000), "test-1129-abc1234"), ("com.veloster.carplayhub", "hub.apk", os.urandom(9000), "1.20")]
m = "I30USB1\nrelease=test-1129-abc1234\nproduct=pd_kr\nsdk=17\nsigner=" + "0" * 64 + "\n" + "".join(
    "app=%s,6,%d,%s,%s,%s\n" % (p, len(b), hashlib.sha256(b).hexdigest(), f, n) for p, f, b, n in apps)
with zipfile.ZipFile(sys.argv[1], "w") as z:
    z.writestr("i30-update/manifest.txt", m); z.writestr("i30-update/manifest.sig", os.urandom(256))
    for p, f, b, n in apps: z.writestr("i30-update/" + f, b)
PY
disks(){ # [only internal] : a fresh stand-in disk list
  rm -rf "$DK"; mkdir -p "$DK/stick3/i30-update"; echo keep > "$DK/stick3/keep.txt"; echo old > "$DK/stick3/i30-update/old.txt"
  python -X utf8 - "$I30PD_DISKS" "$(cygpath -m "$DK")" "$1" <<'PY'
import json, sys
p, d, only = sys.argv[1], sys.argv[2], sys.argv[3] == "internal"
G = 10 ** 9
L = [dict(Number=0, Name="Samsung NVMe", Size=512 * G, Bus="NVMe", Media="Fixed hard disk media", Boot=True, System=True, Id="n0", Vols=[dict(Root="C:\\", Fs="NTFS", Free=G)])]
if not only:
    L += [dict(Number=1, Name="WinToGo Stick", Size=64 * G, Bus="USB", Media="Removable Media", Boot=True, System=True, MacSystem=True, Id="u1", Vols=[]),
          dict(Number=2, Name="WD Passport", Size=1000 * G, Bus="USB", Media="External hard disk media", Boot=False, System=False, Id="u2", Vols=[dict(Root=d + "/hdd2", Fs="NTFS", Free=G)]),
          dict(Number=3, Name="SanDisk Cruzer", Size=16 * G, Bus="USB", Media="Removable Media", Boot=False, System=False, Id="u3", Vols=[dict(Root=d + "/stick3", Fs="FAT32", Free=G)]),
          dict(Number=4, Name="Kingston DT", Size=16 * G, Bus="USB", Media="Removable Media", Boot=False, System=False, Id="u4", Vols=[dict(Root=d + "/ntfs4", Fs="NTFS", Free=G)]),
          dict(Number=5, Name="Samsung BAR", Size=64 * G, Bus="USB", Media="Removable Media", Boot=False, System=False, Id="u5", Vols=[dict(Root=d + "/exfat5", Fs="exFAT", Free=G)])]
json.dump(L, open(p, "w", encoding="utf-8"))
PY
}
usbrun(){ # channel, stdin = the answers
  rm -f "$I30PD_DISKS.calls"
  if [ $WHO = win ]; then I30PD_DISKPART="$FW\\diskpart.cmd" powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "$I/install.ps1")" -Gui -UsbStick -Channel "$1"
  else HOME="$F/home" I30PD_OS=$OSV I30PD_DISKUTIL="$F/diskutil" bash "$I/설치.command" --gui --usb-stick --channel "$1"; fi > "$F/out.txt" 2>&1; echo $? > "$F/rc"
}
calls(){ cat "$I30PD_DISKS.calls" 2>/dev/null; }
formats(){ calls | grep -cE '^diskpart .*format fs=fat32|^diskutil eraseDisk'; }
rm -rf "$F/usbref"; python -c "import sys,zipfile; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])" "$(cygpath -m "$R/test/i30-usb-update.zip")" "$(cygpath -m "$F/usbref")"
same_ref(){ for f in manifest.txt manifest.sig dashboard.apk hub.apk; do cmp -s "$F/usbref/i30-update/$f" "$1/$f" || return 1; done; }
if [ $WHO = linux ]; then
  disks; usbrun test < /dev/null
  [ "$(cat $F/rc)" = 0 ] && same_ref "$F/home/i30-usb-update/i30-update" && [ -z "$(calls)" ] && last | grep -q '^@@DONE ok .*FAT32 USB 메모리 맨 위에' || fail "S1 linux: the checked folder, no disk touched"
else
  disks; printf 'n\nn\nn\n' | usbrun test
  L="$(tr -d '\r' < $F/out.txt | grep '^@@ASK 이 USB 메모리에')"
  [ "$(cat $F/rc)" != 0 ] && [ "$(printf '%s\n' "$L" | grep -c .)" = 3 ] && printf '%s\n' "$L" | sed -n 1p | grep -q 'SanDisk Cruzer · 16.0 GB · .*FAT32' \
    && printf '%s\n' "$L" | sed -n 2p | grep -q 'Kingston DT' && printf '%s\n' "$L" | sed -n 3p | grep -q 'Samsung BAR' \
    && ! grep -qE 'NVMe|WD Passport|WinToGo' $F/out.txt && last | grep -q '^@@DONE fail 사용자 취소' && [ "$(formats)" = 0 ] || fail "S1 only removable USB sticks are listed"
  disks; printf 'y\n' | usbrun test
  [ "$(cat $F/rc)" = 0 ] && same_ref "$DK/stick3/i30-update" && [ -f "$DK/stick3/keep.txt" ] && [ ! -e "$DK/stick3/i30-update/old.txt" ] && [ "$(formats)" = 0 ] \
    && grep -q '포맷하지 않고 복사만' $F/out.txt && grep -q '다시 읽어 SHA-256 확인함' $F/out.txt && grep -q '\[지금 설치\]' $F/out.txt && last | grep -q '^@@DONE ok USB 메모리(' || fail "S2 FAT32: copy only"
  disks; printf 'n\ny\ny\ny\n' | usbrun test
  [ "$(cat $F/rc)" = 0 ] && same_ref "$DK/vol4/i30-update" && [ "$(formats)" = 1 ] && grep -q '이 디스크의 모든 파일이 지워집니다' $F/out.txt \
    && grep -q '^@@ASK 포맷할까요? .*Kingston DT · 16.0 GB · .*NTFS' $F/out.txt && grep -q '^@@ASK 정말 지울까요?' $F/out.txt \
    && if [ $WHO = win ]; then calls | grep -q '^diskpart select disk 4 | clean | convert mbr noerr | create partition primary | format fs=fat32 quick label=I30UPDATE | assign'
       else calls | grep -q '^diskutil eraseDisk FAT32 I30UPDATE MBRFormat /dev/disk4$'; fi || fail "S3 not FAT32: two yeses, then formatted and copied"
  disks; printf 'n\nn\ny\ny\ny\n' | usbrun test
  [ "$(cat $F/rc)" = 0 ] && same_ref "$DK/vol5/i30-update" && [ "$(formats)" = 1 ] \
    && if [ $WHO = win ]; then calls | grep -q '^diskpart select disk 5 | .*create partition primary size=32000 |' && grep -q '앞쪽 32 GB만' $F/out.txt
       else calls | grep -q '^diskutil eraseDisk FAT32 I30UPDATE MBRFormat /dev/disk5$'; fi || fail "S4 a 64 GB stick (Windows: the first 32000 MB)"
  disks; printf 'n\ny\ny\nn\n' | usbrun test
  [ "$(cat $F/rc)" != 0 ] && [ "$(formats)" = 0 ] && [ ! -e "$DK/vol4" ] && last | grep -q '^@@DONE fail 사용자 취소' || fail "S5 no to the second question: not formatted"
  disks; if [ $WHO = win ]; then I30PD_DISKPART="$FW\\diskpart.cmd" run -UsbStick -Channel test; else I30PD_DISKUTIL="$F/diskutil" run --usb-stick --channel test; fi < /dev/null
  [ "$(formats)" = 0 ] && same_ref "$DK/stick3/i30-update" || fail "S6 -Yes copies onto FAT32"
  python -X utf8 -c "import json,sys; p=sys.argv[1]; L=json.load(open(p)); json.dump([d for d in L if d['Number']!=3],open(p,'w'))" "$I30PD_DISKS"
  if [ $WHO = win ]; then I30PD_DISKPART="$FW\\diskpart.cmd" run -UsbStick -Channel test; else I30PD_DISKUTIL="$F/diskutil" run --usb-stick --channel test; fi < /dev/null
  [ "$(cat $F/rc)" != 0 ] && [ "$(formats)" = 0 ] || fail "S6 -Yes never formats"
  disks internal; usbrun test < /dev/null
  [ "$(cat $F/rc)" != 0 ] && last | grep -q '^@@DONE fail USB 메모리를 찾지 못했습니다' && ! grep -q '^@@ASK' $F/out.txt || fail "S7 no USB stick"
fi
disks; usbrun stable < /dev/null
[ "$(cat $F/rc)" != 0 ] && last | grep -q '^@@DONE fail 정식 버전에는 아직 USB 업데이트 파일' && ! grep -q '^@@ASK' $F/out.txt && [ -z "$(calls)" ] || fail "S8 stable without a bundle"
touch "$R/test/i30-usb-update.zip.bad"; disks; usbrun test < /dev/null; rm -f "$R/test/i30-usb-update.zip.bad"
[ "$(cat $F/rc)" != 0 ] && last | grep -q '^@@DONE fail 다운로드한 파일이 릴리스 정보(크기·SHA-256)와 다릅니다' && [ -z "$(calls)" ] || fail "S9 tampered bundle refused"
if [ $WHO = win ] && command -v powershell.exe >/dev/null; then   # the window's [USB 메모리 만들기] (test channel picked, every answer yes)
  disks; I30PD_DISKPART="$FW\\diskpart.cmd" VN_GUI_CHANNEL=test winrun usb y
  grep -q '^BANNER ok USB 메모리(' "$F/gui.txt" && same_ref "$DK/stick3/i30-update" && [ "$(formats)" = 0 ] && ! grep -q 'USB 디버깅 끄기' "$F/gui.txt" || { cat "$F/gui.txt"; fail "W7 window USB stick"; }
fi
# 글꼴 팩 (-Fonts / --fonts or yes to its question; default no): a small stand-in i30pd-fonts.zip on both channels. The car gets
# /sdcard/i30dashboard/fonts (fakeadb keeps it in sd/), same files skipped; a tampered pack skipped without failing the install;
# a stick (Linux: the made folder) gets i30dashboard/fonts at its top.
for c in stable test; do python -X utf8 - "$(cygpath -m "$R/$c/i30pd-fonts.zip")" <<'PY'
import hashlib, sys, zipfile
fs = {"VN-Test.ttf": b"\0\1\0\0" + b"t" * 3000, "OFL-Test.txt": "OFL 글꼴".encode()}
with zipfile.ZipFile(sys.argv[1], "w") as z:
    z.writestr("글꼴팩_설치.txt", "USB 맨 위에 풀기")
    for n, b in fs.items(): z.writestr("i30dashboard/fonts/" + n, b)
    z.writestr("i30dashboard/fonts/SHA256SUMS", "".join("%s  %s\n" % (hashlib.sha256(b).hexdigest(), n) for n, b in fs.items()))
PY
done
rm -rf "$F/fpref"; python -c "import sys,zipfile; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])" "$(cygpath -m "$R/test/i30pd-fonts.zip")" "$(cygpath -m "$F/fpref")"
same_fonts(){ for f in VN-Test.ttf OFL-Test.txt SHA256SUMS; do cmp -s "$F/fpref/i30dashboard/fonts/$f" "$1/$f" || return 1; done; }
if [ $WHO = win ]; then FO=-Fonts; else FO=--fonts; fi
rm -rf "$F/sd"; run "${A[@]}"
[ "$(cat $F/rc)" = 0 ] && ! grep -q sdcard $F/calls.log && [ ! -e "$F/sd" ] || fail "F1 no font pack unless asked"
run "${A[@]}" $FO
[ "$(cat $F/rc)" = 0 ] && same_fonts "$F/sd/i30dashboard/fonts" && grep -q '새로 3 · 이미 있음 0' $F/out.txt || fail "F2 font pack onto the car"
run "${A[@]}" $FO
[ "$(cat $F/rc)" = 0 ] && ! grep -q 'push .*sdcard' $F/calls.log && grep -q '새로 0 · 이미 있음 3' $F/out.txt || fail "F3 font pack already there: skipped"
rm -rf "$F/sd"; touch "$R/stable/i30pd-fonts.zip.bad"; run "${A[@]}" $FO; rm -f "$R/stable/i30pd-fonts.zip.bad"
[ "$(cat $F/rc)" = 0 ] && [ ! -e "$F/sd" ] && grep -q '글꼴 팩: 다운로드한 파일이 릴리스 정보와 달라 건너뜁니다' $F/out.txt || fail "F4 tampered font pack skipped, install still ok"
if [ $WHO = linux ]; then
  disks; printf 'y\n' | usbrun test
  [ "$(cat $F/rc)" = 0 ] && grep -q '^@@ASK 글꼴 팩도 넣을까요?' $F/out.txt && same_fonts "$F/home/i30-usb-update/i30dashboard/fonts" || fail "F5 linux: font pack beside i30-update"
else
  disks; printf 'y\nn\n' | usbrun test
  [ "$(cat $F/rc)" = 0 ] && grep -q '^@@ASK 글꼴 팩도 넣을까요?' $F/out.txt && [ ! -e "$DK/stick3/i30dashboard" ] || fail "F5 stick: no to the font pack"
  disks; mkdir -p "$DK/stick3/i30dashboard/fonts"; cp "$F/fpref/i30dashboard/fonts/OFL-Test.txt" "$DK/stick3/i30dashboard/fonts/"; printf 'y\ny\n' | usbrun test
  [ "$(cat $F/rc)" = 0 ] && same_ref "$DK/stick3/i30-update" && same_fonts "$DK/stick3/i30dashboard/fonts" && grep -q '새로 2 · 이미 있음 1' $F/out.txt || fail "F6 stick: font pack at the top"
fi
rm -rf "$F/sd" "$F/fpref"
echo "OK[$WHO]: font pack (not unless asked, car, skip same, tampered skipped, stick)"
rm -rf "$DK" "$F/usbref" "$F/home/i30-usb-update"; rm -f "$R/test/i30-usb-update.zip"
echo "OK[$WHO]: USB stick ($([ $WHO = linux ] && echo "linux: the checked folder, no disk touched" || echo "only removable sticks, FAT32 copy, two yeses then format, big stick, no to the 2nd, -Yes never formats, no stick"), no bundle, tampered)"
# 시동 안내 1초 (BootFast): needs a real SystemUI capture, tools and a Java 11+ (BOOT_CAP, BOOT_TOOLS with
# i30pd-consent-fast.jar, BOOT_JAVA); skipped without them (the capture is Hyundai code: never in the repo).
if [ -n "$BOOT_CAP" ] && [ -d "$BOOT_CAP" ]; then
  SUI="$F/inst/com.android.systemui.apk"; BW=(); BS=()
  if [ $WHO = win ]; then BW=(-JavaPath "$(cygpath -w "$BOOT_JAVA")" -ToolDir "$(cygpath -w "$BOOT_TOOLS")"); BF=-BootFast; BR=-BootFastRemove; UN=-Uninstall
  else BW=(--java "$BOOT_JAVA" --tool-dir "$BOOT_TOOLS"); BF=--boot-fast; BR=--boot-fast-remove; UN=--uninstall; fi
  CAPDIR="$([ $WHO = win ] && cygpath -u "$LOCALAPPDATA" || echo "$F/home/.i30pd")/i30pd-installer/bootfast/cap"
  rm -f "$SUI"
  FAKE_CAP="$BOOT_CAP" run $BF "${BW[@]}"
  [ "$(cat $F/rc)" = 0 ] && [ -f "$SUI" ] && grep -q '설치 완료' $F/out.txt && python -c "import zipfile,sys;z=zipfile.ZipFile(sys.argv[1]);assert 'classes.dex' in z.namelist() and 'META-INF/CERT.RSA' in z.namelist()" "$SUI" || fail "7 boot fast install"
  [ ! -e "$CAPDIR" ] || fail "7 the car's SystemUI copy must not stay on the PC ($CAPDIR)"
  FAKE_CAP="$BOOT_CAP" run $BF "${BW[@]}"; [ "$(cat $F/rc)" = 0 ] && grep -q '이미 설치돼' $F/out.txt && ! grep -q 'pm install' $F/calls.log || fail "8 boot fast already there"
  run $UN; [ "$(cat $F/rc)" = 0 ] && grep -q '시동 안내 화면: 순정으로 되돌림' $F/out.txt && [ ! -f "$SUI" ] || fail "9 uninstall reverts the boot fast"
  mkdir -p "$F/badcap"; cp -r "$BOOT_CAP"/. "$F/badcap/"; printf x >> "$F/badcap/HKMC_SystemUI.apk"
  FAKE_CAP="$F/badcap" run $BF "${BW[@]}"; rm -rf "$F/badcap"
  [ "$(cat $F/rc)" = 3 ] && [ ! -f "$SUI" ] && ! grep -q 'pm install' $F/calls.log && [ ! -e "$CAPDIR" ] || fail "10 unknown SystemUI stops"
  run $BR; [ "$(cat $F/rc)" = 0 ] && grep -q '이미 순정' $F/out.txt || fail "11 remove when stock"
  FAKE_CAP="$BOOT_CAP" run $BF "${BW[@]}"; run $BR; [ "$(cat $F/rc)" = 0 ] && grep -q '되돌림 완료' $F/out.txt && [ ! -f "$SUI" ] || fail "12 remove"
  echo "OK[$WHO]: boot fast install, already there, uninstall reverts, unknown build stops, remove"
fi
# self-update, on an unzipped release ZIP (a user's installer folder), in uninstall mode (quick, nothing installed)
if [ $WHO = win ]; then U=-Uninstall; else U=--uninstall; fi
ver(){ grep -aE "^.?(InstallerVersion|INSTALLER_VERSION) *= *'" "$SCRIPT" | head -1 | cut -d"'" -f2; }
kit orig; CUR="$(ver)"; echo keep > "$F/kit/platform-tools.txt"
run $U; [ "$(cat $F/rc)" = 0 ] && ! grep -q '새 설치기' $F/out.txt || fail "6 same version: no prompt"
I30PD_API=http://127.0.0.1:9 run $U; [ "$(cat $F/rc)" = 0 ] && ! grep -q '새 설치기' $F/out.txt && grep -q '삭제 완료' $F/out.txt || fail "7 offline carries on"
# --- the network's fault (2027-01-02): short text and [다시 시도], never "send the record"; anything else as before
NO=http://127.0.0.1:9; if [ $WHO = win ]; then NB=-ApkBase; CU1=-CheckUpdate; else NB=--apk-base; CU1=--check-update; fi
PLEA='기록 파일을 함께 보내'; WHY=' 연결 안 됨 · '
run $NB $NO; [ "$(cat $F/rc)" != 0 ] && grep -q "중단: .*$WHY" $F/out.txt && grep -q '다른 곳에서 다운로드한 APK' $F/out.txt && ! grep -q "$PLEA" $F/out.txt || fail "O1 no network: says so, and the APKs beside the installer, asks for no record"
printf 'y\nn\n' | rungui $NB $NO; [ "$(cat $F/rc)" != 0 ] && [ "$(grep -c '^@@ASK 다시 시도할까요?' $F/out.txt)" = 2 ] && last | grep -q "^@@DONE fail .*$WHY" && ! grep -q "$PLEA" $F/out.txt || fail "O2 no network: 다시 시도 asked again, then the short reason"
run $NB "$I30PD_API/none"; [ "$(cat $F/rc)" != 0 ] && grep -q "$PLEA" $F/out.txt && ! grep -q "$WHY" $F/out.txt || fail "O3 a 404 is not the network: as before"
I30PD_API=$NO run $CU1; [ "$(cat $F/rc)" = 0 ] && grep -q "^@@NET .*$WHY" $F/out.txt || fail "O4 the window's check says there is no network"
P2="$(python -c "import socket; s=socket.socket(); s.bind(('127.0.0.1',0)); print(s.getsockname()[1])")"; reset; apks
(sleep 6; cd "$SRV"; exec python -m http.server "$P2" --bind 127.0.0.1 > /dev/null 2>&1) & WEB=$!
yes y 2>/dev/null | head -60 | rungui $NB "http://127.0.0.1:$P2"; { kill $WEB; wait $WEB; } 2>/dev/null
[ "$(cat $F/rc)" = 0 ] && grep -q '^@@ASK 다시 시도할까요?' $F/out.txt && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "O5 the network is back: 다시 시도 goes on to the install"
echo "OK[$WHO]: no network (reason, ask again, 404 as before, back again)"
# --- end
kit test; cp "$R/new/$ZIP" "$R/stable/$ZIP"   # newer stable only: a test-channel installer looks at 'test'
run $U; [ "$(cat $F/rc)" = 0 ] && ! grep -q '새 설치기' $F/out.txt && [ "$(ver)" = "$CUR" ] || fail "8 the other channel's newer installer is not offered"
kit orig; echo keep > "$F/kit/platform-tools.txt"; touch "$R/stable/$ZIP.bad"
run $U; [ "$(cat $F/rc)" = 0 ] && grep -q '확인이 맞지 않아 쓰지 않습니다: SHA-256' $F/out.txt && [ "$(ver)" = "$CUR" ] && grep -q '삭제 완료' $F/out.txt || fail "9 tampered download refused"
if [ $WHO = win ]; then CU=-CheckUpdate; GU=-Update; else CU=--check-update; GU=--update; fi
rungui $GU < /dev/null; [ "$(cat $F/rc)" != 0 ] && last | grep -q '^@@DONE fail 다운로드한 새 설치기(정식)의 확인이 맞지 않아' && [ "$(ver)" = "$CUR" ] || fail "U1 tampered window update refused"
rm -f "$R/stable/$ZIP.bad"
run $CU; [ "$(cat $F/rc)" = 0 ] && grep -q '^@@UPDATE 2099-01-01' $F/out.txt && [ "$(ver)" = "$CUR" ] || fail "U2 check-update names the newer installer, changes nothing"
run $U; [ "$(cat $F/rc)" = 0 ] && grep -q '새 설치기가 나왔습니다: 2099-01-01' $F/out.txt && grep -q '다시 시작합니다' $F/out.txt && [ "$(ver)" = 2099-01-01 ] \
  && grep -q '설치기 2099-01-01)' $F/out.txt && grep -q '삭제 완료' $F/out.txt && [ -f "$F/kit/platform-tools.txt" ] || fail "10 newer installer replaces itself and restarts"
run $U; [ "$(cat $F/rc)" = 0 ] && ! grep -q '새 설치기' $F/out.txt || fail "11 after the update: no prompt"
run $CU; [ "$(cat $F/rc)" = 0 ] && ! grep -q '@@UPDATE' $F/out.txt || fail "U3 check-update quiet when current"
kit orig; rungui $GU < /dev/null; OPEN="$(tr -d '\r' < $F/out.txt | sed -n 's/^@@OPEN //p')"
[ "$(cat $F/rc)" = 0 ] && [ "$(ver)" = 2099-01-01 ] && last | grep -q '^@@DONE ok 새 설치기를 엽니다' || fail "U4 window update replaces the files"
case $WHO in win) [ "$(basename "$(cygpath -u "$OPEN")")" = 'i30 PD 설치.cmd' ] ;; mac) [ "$OPEN" = "$F/kit/i30 PD 설치.command" ] ;; *) [ -z "$OPEN" ] ;; esac || fail "U4 window update opens the new window installer ($OPEN)"
rungui $GU < /dev/null; [ "$(cat $F/rc)" = 0 ] && last | grep -q '^@@DONE ok 이미 최신' && ! grep -q '^@@OPEN' $F/out.txt || fail "U5 window update when current"
if [ $WHO = win ] && command -v powershell.exe >/dev/null; then   # the window's own [업데이트] run on an unzipped older kit
  kit orig; GUIPS="$F/kit/files/gui.ps1" winrun update ''
  grep -q '^BANNER ok 새 설치기를 엽니다' "$F/gui.txt" && grep -q '새 설치기: .*i30 PD 설치.cmd' "$F/gui.txt" && [ "$(ver)" = 2099-01-01 ] || { cat "$F/gui.txt"; fail "W6 window update"; }
fi
echo "OK[$WHO]: window update (tampered refused, check, quiet when current, replace + open, already current)"
# the ZIP layout and the APKs a user put beside "i30 PD 설치". Windows also has install.ps1 · 설치.cmd at the top (only for old
# installers updating themselves, below): the first run of the new installer deletes them.
if [ $WHO = win ]; then TOP0="files|$LAUNCH|install.ps1|설치.cmd|"; else TOP0="files|$LAUNCH|"; fi
if [ $WHO != linux ]; then
  kit orig; [ "$(top)" = "$TOP0" ] || fail "L1 the ZIP top ($(top))"
  reset; cp "$SRV"/*.apk "$F/kit/"
  if [ $WHO = win ]; then I30PD_API=http://127.0.0.1:9 run -ApkBase file:///nowhere; else I30PD_API=http://127.0.0.1:9 run --apk-base file:///nowhere; fi
  [ "$(cat $F/rc)" = 0 ] && [ "$(grep -c '설치기 폴더에 있는 파일을 씁니다' $F/out.txt)" = 2 ] && [ "$(grep -c 'pm install' $F/calls.log)" = 2 ] || fail "L2 APKs beside $LAUNCH are used"
  rm -f "$F/kit"/*.apk; [ "$(top)" = "files|$LAUNCH|" ] || fail "L2 the first run leaves only $LAUNCH on top ($(top))"
fi
# Windows: the launcher itself (one cmd line, hidden), here with the window's smoke mode: it opens files\gui.ps1 and closes
launch(){ rm -f "$F/gui.txt"; VN_GUI_SMOKE="$(cygpath -w "$F/gui.txt")" timeout 120 powershell.exe -NoProfile -Command \
  "Start-Process -FilePath '$(cygpath -w "$F/kit/$1")' -Wait -WindowStyle Hidden" > "$F/out.txt" 2>&1; }
if [ $WHO = win ] && command -v powershell.exe >/dev/null; then
  kit orig; launch "$LAUNCH"; grep -q '설치기 20' "$F/gui.txt" || { cat "$F/out.txt"; fail "L3 the launcher opens files\\gui.ps1"; }
  SCRIPT="$F/kit/$MAIN"; run $CU   # what the window runs as it opens (its smoke mode above does not)
  [ "$(cat $F/rc)" = 0 ] && [ "$(top)" = "files|$LAUNCH|" ] || fail "L3 the window's first run leaves only $LAUNCH on top ($(top))"
fi
# an installer of the old flat layout (git: the last commit before the new layout) updating itself from this ZIP ($R/stable has
# the newer one since test 8). Windows: console (it restarts the top install.ps1: files\ from its unzipped update, the top tidied,
# goes on), through cmd (설치.cmd ends normally, exit code kept), window (the old window reopens and calls the top install.ps1:
# that opens the new window and closes the old one). mac: the old one cannot take a folder: it says no and carries on.
OLD=565c0ad021e4d1b42207088652f8583685c19be4   # full hash: a shallow clone (CI) can fetch only that
git -C "$I" cat-file -e "$OLD^{commit}" 2>/dev/null || git -C "$I" fetch -q --depth 1 origin "$OLD" 2>/dev/null
oldkit(){ # the folder a user unzipped from the old ZIP (flat), with a platform-tools the old installer downloaded there
  rm -rf "$F/kit"; mkdir -p "$F/kit/platform-tools"; echo keep > "$F/kit/platform-tools/adb.txt"
  if [ $WHO = win ]; then L='설치.cmd 설치.cmd 삭제.cmd 삭제.cmd 진단기록.cmd 진단기록.cmd install.ps1 install.ps1 창_설치기.cmd 창_설치기.cmd gui.ps1 gui.ps1'; SCRIPT="$F/kit/install.ps1"
  else L='설치.command 설치.command 삭제.command 삭제.command 진단기록.command 진단기록.command 창_설치기.command mac/창_설치기.command gui.js mac/gui.js'; SCRIPT="$F/kit/설치.command"; fi
  set -- $L; while [ $# -gt 1 ]; do git -C "$I" cat-file --filters "$OLD:i30pd_port/installer/${2//_/ }" > "$F/kit/${1//_/ }" || return 1; chmod +x "$F/kit/${1//_/ }"; shift 2; done
}
newtop(){ [ "$(top)" = "files|$LAUNCH|" ] && [ -f "$F/kit/files/platform-tools/adb.txt" ]; }
nobatch(){ python -c "import sys; t=open(sys.argv[1],'rb').read(); sys.exit('배치 파일'.encode('cp949') in t or b'batch file' in t.lower())" "$(cygpath -m "$F/out.txt")"; }   # cmd writes the console code page
if [ $WHO = linux ]; then :   # the linux ZIP keeps its flat layout: tests 6-11 above are the old-to-new case too
elif ! oldkit; then echo "SKIP[$WHO]: old layout update (no git object $OLD)"
elif [ $WHO = mac ]; then
  OLDTOP="$(top)"; run $U
  [ "$(cat $F/rc)" = 0 ] && grep -q '확인이 맞지 않아 쓰지 않습니다: ZIP에 설치.command 이 없음' $F/out.txt && grep -q '삭제 완료' $F/out.txt && [ "$(top)" = "$OLDTOP" ] \
    || fail "M1 an old mac installer refuses the new ZIP, changes nothing and carries on"
  run $CU; [ "$(cat $F/rc)" = 0 ] && ! grep -q '@@UPDATE' $F/out.txt || fail "M1 the old mac window offers no update"
  echo "OK[$WHO]: layout (only $LAUNCH on top), APKs beside it, an old flat installer refuses the new ZIP and carries on (new download)"
else
  run $U; [ "$(cat $F/rc)" = 0 ] && grep -q '새 설치기가 나왔습니다: 2099-01-01' $F/out.txt && grep -q '설치기 파일을 files 폴더로 정리했습니다' $F/out.txt \
    && grep -q '설치기 2099-01-01)' $F/out.txt && grep -q '삭제 완료' $F/out.txt && newtop && SCRIPT="$F/kit/$MAIN" && [ "$(ver)" = 2099-01-01 ] || { echo "top: $(top)"; fail "M1 old console installer: files from its update, top tidied, restarted"; }
  run $U; [ "$(cat $F/rc)" = 0 ] && ! grep -q '새 설치기\|files 폴더로' $F/out.txt && newtop || fail "M2 after the move: no prompt, layout kept"
  oldkit; rungui $GU < /dev/null; OPEN="$(tr -d '\r' < $F/out.txt | sed -n 's/^@@OPEN //p')"
  [ "$(cat $F/rc)" = 0 ] && last | grep -q '^@@DONE ok 새 설치기를 엽니다' && [ -f "$F/kit/$LAUNCH" ] && [ "$(basename "$(cygpath -u "$OPEN")")" = '창 설치기.cmd' ] || fail "M3 old window update takes the ZIP ($OPEN)"
  if command -v powershell.exe >/dev/null; then   # the old window reopened (no smoke mode: it calls -CheckUpdate): closed, the new one opened
    newgui(){ powershell.exe -NoProfile -Command "@(Get-CimInstance Win32_Process | Where-Object { [string]\$_.CommandLine -like '*$(cygpath -w "$F/kit/files/gui.ps1")*' }).Count"; }
    timeout 120 cmd.exe //c "$(cygpath -w "$F/kit/창 설치기.cmd")" > "$F/out.txt" 2>&1; echo $? > "$F/rc"   # as the old window opens it: cmd waits for the old window only
    n=0; for _ in $(seq 40); do n="$(newgui | tr -d '\r')"; [ "$n" -ge 1 ] 2>/dev/null && break; sleep 0.5; done
    powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { [string]\$_.CommandLine -like '*$(cygpath -w "$F/kit/files/gui.ps1")*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }" > /dev/null 2>&1
    [ "$(cat $F/rc)" != 124 ] && [ "$n" -ge 1 ] 2>/dev/null && newtop || { echo "top: $(top) rc $(cat $F/rc) new windows $n"; fail "M4 the reopened old window opens the new one and closes"; }
  fi
  SCRIPT="$F/kit/$MAIN"; run $U; [ "$(cat $F/rc)" = 0 ] && ! grep -q '새 설치기\|files 폴더로' $F/out.txt && grep -q '삭제 완료' $F/out.txt || fail "M5 after the window move"
  # double-clicked: cmd runs the old 설치.cmd, which must end normally (pause, no 'batch file cannot be found', the exit code)
  oldkit; cmd.exe //c "$(cygpath -w "$F/kit/설치.cmd")" -AdbPath "$FW\\adb.cmd" -Yes $U < /dev/null > "$F/out.txt" 2>&1; echo $? > "$F/rc"
  [ "$(cat $F/rc)" = 0 ] && grep -q '설치기 파일을 files 폴더로 정리했습니다' $F/out.txt && grep -q '삭제 완료' $F/out.txt \
    && nobatch && newtop || { echo "top: $(top)"; fail "M6 old 설치.cmd through cmd ends normally and removes itself"; }
  oldkit; FAKE_GONE=1 cmd.exe //c "$(cygpath -w "$F/kit/삭제.cmd")" -AdbPath "$FW\\adb.cmd" -Yes < /dev/null > "$F/out.txt" 2>&1; echo $? > "$F/rc"
  [ "$(cat $F/rc)" = 1 ] && nobatch && newtop || { echo "top: $(top)"; fail "M6 the installer's exit code comes back through cmd"; }
  echo "OK[$WHO]: layout (only $LAUNCH on top after the first run), APKs beside it, old flat installer -> files (console, cmd, window)"
fi
SCRIPT=; rm -rf "$F/kit" "$R" "$F/gui.txt"
echo "OK[$WHO]: install, skip identical, new release, diag (masked, read only), uninstall + ☆, self-update (same, offline, other channel, tampered, newer)"
