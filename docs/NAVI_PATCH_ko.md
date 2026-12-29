# 내비 패치 — 실차 설치·복원 체크리스트

설정 → 내비 → **패치 설치**는 차 안에서 이 차의 순정 내비(`com.mnsoft.navi`, `/system/app/HKMC_Navi_ExSL.apk`+`.odex`)를 고쳐 업데이트로 설치합니다. `/system`은 건드리지 않고, 현대 코드는 저장소·APK에 들어 있지 않습니다(차의 파일로 차에서 만듦). 이 문서는 첫 실차 설치 전 확인, 내비 데이터 복원, 설치 시험 순서, 펌웨어 업데이트 전 할 일을 모았습니다.

## 1. 설치 전 확인 (읽기만)

에뮬레이터에서 시험한 순정 내비(V141, 빌드 `eng.vmadmin.20260114.084130`):

| 파일 | 크기 | sha256 |
|---|---|---|
| `HKMC_Navi_ExSL.apk` | 310,965 B | `05fabf25eedbabd203dd6ea82090c68ddcac1af900ae3da2dab5e3a624e7c317` |
| `HKMC_Navi_ExSL.odex` | 917,416 B | `bdf47a84720518696b0c5d4894c2c9378aea3b0ce4b68120d6deb31af067e581` |

우리 차 기록(2026-11-12 `dumpsys package`): 같은 빌드 번호, 내비 `timeStamp=2026-01-14 09:06:50`, versionCode 1, versionName 1505201417 — 에뮬레이터 이미지 속 파일 시각(2026-01-14 09:06)과 같음. **해시는 아직 차에서 재지 않음.**

차 연결 때(시동 켬, USB 디버깅 켬) adb가 되는 PC나 라즈베리파이에서 — 파일을 복사해 해시만 재고 지웁니다(차는 바뀌지 않음). 복사한 파일은 현대 코드이므로 올리거나 나누지 말고 지웁니다:

```
adb pull /system/app/HKMC_Navi_ExSL.apk && adb pull /system/app/HKMC_Navi_ExSL.odex && ls -l HKMC_Navi_ExSL.* && sha256sum HKMC_Navi_ExSL.*; rm -f HKMC_Navi_ExSL.*
adb shell "getprop ro.build.version.incremental; pm path com.mnsoft.navi; dumpsys package com.mnsoft.navi | grep -E 'userId=|versionCode'; ls -l /system/bin/amossu; echo \$EXTERNAL_STORAGE; df /data"
```

(Windows: `sha256sum` 대신 `certutil -hashfile HKMC_Navi_ExSL.odex SHA256`, `rm -f` 대신 `del`.)

- 해시가 위 표와 같으면: 에뮬레이터에서 확인한 것과 같은 패치가 만들어집니다.
- 다르면: 패처는 해시를 고정하지 않고, 감쌀 메서드 8개가 없으면 **설치 전에 멈춥니다**(Refused). 메서드가 있으면 설치는 되지만 에뮬레이터와 다른 코드이므로 결과를 보고 판단합니다.
- `pm path`가 `/system/app/…`이어야 순정 상태입니다(`/data/app/…`이면 이미 다른 업데이트가 있음 → 설정 칸에 '다른 업데이트').
- `/data` 여유: 이 헤드유닛은 `/data`와 내부 저장소가 같은 파티션(440 MB)입니다. 설치는 백업할 내비 데이터(아래 2절, 압축 전 크기) + 20 MB가 남아 있지 않으면 **시작 전에 멈추고** 칸에 필요·남은 MB를 보여 줍니다.

## 2. 설치가 하는 일과 백업 위치

1. 루트 확인(순정 `/system/bin/amossu`, `LD_LIBRARY_PATH` 붙여 실행).
2. **내비 데이터 백업**: `/data/data/com.mnsoft.navi`를 `busybox tar -czf`로
   `<내부 저장소>/vndashboard/navi-data-YYYYMMDD-HHMMSS.tgz`에 저장. 내부 저장소 = 안드로이드 `Environment.getExternalStorageDirectory()`(위 명령의 `$EXTERNAL_STORAGE`, 보통 `/mnt/sdcard`).
   - **내비가 다시 만드는 폴더는 뺍니다** (실차 63.7 MB 중 약 57 MB):
     | 뺀 폴더 | 실차 크기 | 근거 |
     |---|---|---|
     | `BIN` | 48.1 MB | 내비 엔진(`libExSLNavi.so` 48.8 MB 등). 순정 `NaviFileUtil.libCheckUpdate*`가 내비 시작 때 `BIN/Navi_Version*.txt`가 없거나 지도 SD의 것보다 낮으면 BIN을 비우고 SD(`/storage/sdcard1/BIN`)에서 복호·검증해 다시 풉니다. 파일 날짜도 펌웨어(01-14)가 아닌 지도 업데이트(10-28). |
     | `UserData/KOR/traffic`·`TPEG`·`IPTPEG`·`liveinfo` | 약 8.5 MB | 교통 정보 캐시(주행 중 다시 받음) |
     | `cache` | 56 KB | 안드로이드 캐시 |
     | `HippoLog`, `UserData/faultLog` | — | 로그(순정 펌웨어 업데이트 백업도 `HippoLog`를 뺌, `faultLog`는 순정이 없으면 만듦) |
   - 남기는 것: `databases`, `shared_prefs`, 나머지 `UserData`(즐겨찾기·집/회사·최근 목적지·설정 `EngineProperty.db` 등), 그 밖의 파일.
   - **최근 1개만 남김**(12-11, 원작 2904562와 같게): 새 백업이 성공한 뒤 `navi-data-*.tgz`·`navi-data-before-remove-*.tgz`(설치·[원래대로] 함께) 중 방금 만든 것만 두고 지웁니다(방금 만든 것은 시계가 틀려도 안 지움). 직접 만든 `navi-data-before-restore.tgz`나 다른 이름은 건드리지 않습니다. 오래된 백업을 따로 두고 싶으면 PC로 옮겨 두세요. (11-30 실차 첫 설치 때의 전체 백업 `navi-data-20261130-183304.tgz`도 이 규칙으로 지워짐.)
   - 압축은 gzip 유지: 뺀 뒤 남는 데이터가 실차 약 7 MB라 압축 시간이 몇 초이고, 묶기만(`tar`) 하면 파일이 2배 이상이 되어 같은 파티션을 더 씁니다(에뮬레이터 가짜 데이터: 전체 33.5 MB·17초 → 뺀 뒤 gzip 0.98 MB·2초, tar 2.1 MB·0초).
3. **보관본이 있으면 다시 고치지 않음**: 계기판 앱 안의 이전 패치(`files/navi-osd.apk`, [원래대로] 뒤에는 `files/navi-osd-spare.apk`)가 지금 순정 apk·odex 해시, 패치 버전, 이 계기판 빌드의 bridge 해시와 모두 같으면 4단계를 건너뛰고 그 APK로 바로 설치합니다(실차 약 1분 반 절약). 하나라도 다르면(펌웨어·계기판 업데이트) 새로 고칩니다.
4. 별도 dalvikvm에서 순정 odex를 고침(실차 약 1분 반, 에뮬레이터 약 13분) → **versionCode를 순정 + 1로**(시동 안내 SystemUI·메뉴 패치와 같은 방법) → 플랫폼 시험 키로 서명 → `pm install -r`(내비가 한 번 다시 시작).
5. 서명한 패치를 계기판 앱 안(`files/navi-osd.apk`)에 보관.

이 헤드유닛은 퀵부트가 꺼져 있어(`ro.QB.enable=0`) 시동마다 콜드 부팅이고, V141 패키지 검사는 순정보다 versionCode가 높지 않은 업데이트를 지웁니다. 패치는 순정 + 1이라 **부팅 검사에서 남습니다**(에뮬레이터: `ignored: updated version 2 better than this 1`). 시동마다 다시 설치하지 않습니다.

부팅 3분 뒤 계기판이 한 번만 확인합니다(보관본이 있을 때만, 순정 apk·odex 해시 계산):
- 패치가 깔려 있고 지금 순정 파일로 만든 것 → 아무것도 안 함.
- 패치가 깔려 있는데 **순정 파일이 바뀜(펌웨어 업데이트)** → 옛 패치가 새 순정보다 우선하므로 데이터를 지키며 지움(아래 [원래대로]와 같은 방법), 보관본 삭제.
- 패치가 없는데 순정 파일이 같음(누가 지움) → 보관본 다시 설치(안전망).

**[원래대로]와 내비 데이터:** 패치가 순정보다 versionCode가 높으므로 `pm uninstall`은 버전을 내리는 것이고, 안드로이드는 이때 내비 데이터를 지웁니다(`-k`를 줘도 지움 — 에뮬레이터 확인). 그래서 계기판의 [원래대로]는 ① 데이터를 `vndashboard/navi-data-before-remove-*.tgz`로 백업(위와 같은 폴더 제외, 최근 1개 규칙) → ② 엔진 `BIN`은 같은 파티션의 `/data/local/tmp/vn-navi-BIN`으로 **옮겨 둠**(복사 없음) → ③ `pm uninstall` → ④ `BIN`을 제자리로, 백업을 다시 풀고 내비 uid로 소유자를 맞춥니다(`lib` 링크는 안드로이드가 새로 만든 것을 유지). 백업이 안 되면 지우지 않습니다. 패치 APK는 `files/navi-osd-spare.apk`로 남아(부팅 뒤 자동 재설치는 안 함) 다음 [패치 설치] 때 3단계로 빠르게 다시 깔립니다. **adb로 직접 `pm uninstall com.mnsoft.navi`를 하면 내비 데이터가 지워지니** 그때는 3절로 복원하세요.

## 3. 내비 데이터 복원 (필요할 때만)

에뮬레이터(V141)에서 2026-11-30 시험: 백업 → `databases` 삭제·`cache` 변경 → 아래 절차 → 파일·소유자(uid 10021)·내용 원래대로, 내비 정상 기동. 백업에는 `BIN`·교통 캐시·`cache`·로그가 없습니다(2절). 스크립트는 지금 있는 `BIN`을 지우지 않고 그대로 두므로 엔진은 그대로 쓰고, `BIN`까지 없어진 경우(예: adb `pm uninstall`·`pm clear`)에는 순정 내비가 시작할 때 지도 SD에서 다시 풉니다(2절 근거). 옛 전체 백업(`BIN` 포함)으로 복원해도 됩니다.

**사전 점검**
- 정차, 시동 켬. 내비 안내 중이 아님.
- 복원할 백업 파일 이름 확인: `adb shell ls -l /mnt/sdcard/vndashboard/`
- 파일이 온전한지: `adb shell busybox tar -tzf /mnt/sdcard/vndashboard/<파일>.tgz` (목록이 나오고 오류가 없어야 함, 첫 줄 `com.mnsoft.navi/`)
- 내비 uid: `adb shell dumpsys package com.mnsoft.navi | grep userId=` (에뮬레이터 10021; 차 값으로 바꿔 씀)

**절차** — amossu는 인자를 `sh`에 그대로 넘기므로(한 덩어리 문자열은 파일 이름으로 받음) 스크립트 파일로 실행합니다. PC에서 `navi-restore.sh`를 이 내용으로 만들고:

```sh
# navi-restore.sh <backup.tgz> <navi uid>   (as root through amossu)
export LD_LIBRARY_PATH=/vendor/lib:/system/lib
P=com.mnsoft.navi; B=$1; U=$2
[ -f "$B" ] && [ -n "$U" ] || { echo "usage: navi-restore.sh backup.tgz uid"; exit 1; }
busybox tar -tzf "$B" >/dev/null || { echo "BAD ARCHIVE, nothing changed"; exit 1; }
am force-stop $P
busybox tar -czf /mnt/sdcard/vndashboard/navi-data-before-restore.tgz -C /data/data --exclude=$P/BIN --exclude=$P/cache $P   # 지금 상태도 남김
L=$(busybox readlink /data/data/$P/lib)                                                   # 지금 lib 링크
for d in /data/data/$P/*; do case "${d##*/}" in lib|BIN) ;; *) rm -r "$d";; esac; done   # 엔진 BIN은 그대로
busybox tar -xzf "$B" -C /data/data || { echo "EXTRACT FAILED"; exit 1; }
if [ -n "$L" ]; then rm /data/data/$P/lib; ln -s "$L" /data/data/$P/lib; fi               # 백업 속 링크는 패치 때 경로일 수 있음
for d in /data/data/$P/*; do [ "${d##*/}" = lib ] || busybox chown -R $U:$U "$d"; done
busybox chown $U:$U /data/data/$P
ls -ln /data/data/$P; echo RESTORED
```

```
adb push navi-restore.sh /data/local/tmp/
adb shell /system/bin/amossu /data/local/tmp/navi-restore.sh /mnt/sdcard/vndashboard/<파일>.tgz <uid>
adb shell rm /data/local/tmp/navi-restore.sh
```

그다음 내비를 열어 즐겨찾기·최근 목적지가 돌아왔는지 봅니다. 시동을 한 번 껐다 켜도 됩니다.

**실패 시**
- `BAD ARCHIVE`: 그 백업은 쓰지 말고 다른 날짜 파일로. 아무것도 바뀌지 않았습니다.
- `EXTRACT FAILED`(공간 부족 등): 방금 만든 `navi-data-before-restore.tgz`로 같은 절차를 다시 실행하면 복원 직전 상태로 돌아갑니다.
- 내비가 열리자마자 꺼짐: 소유자 확인 `ls -ln /data/data/com.mnsoft.navi` — `lib` 말고 전부 내비 uid여야 함. 아니면 위 `chown` 두 줄만 다시.
- 그래도 안 되면 `pm clear com.mnsoft.navi`(내비 데이터 초기화, 지도는 SD에 있으므로 남음; 즐겨찾기 등은 사라짐) — 마지막 수단.
- `lib` 링크 소유자가 0으로 바뀌는 것은 정상입니다(링크라 권한을 보지 않음). 링크가 가리키는 곳은 스크립트가 복원 전 값으로 되돌립니다(패치 중 백업에는 `…/com.mnsoft.navi-1` 같은 업데이트 경로가 들어 있음 — 에뮬레이터에서 확인).

## 4. 실차 설치 시험 순서

- [ ] 1절 해시 확인 결과 기록
- [ ] 정차·시동 켬·안내 중 아님, 무선 카플레이 동글은 뺌(포트 공유)
- [ ] 계기판 → 설정 → 내비: '설치 안 됨' 확인 → [패치 설치] → 확인
- [ ] 진행률이 끝까지 가고 '설치됨' (실패면 칸의 이유를 사진으로)
- [ ] `adb shell pm path com.mnsoft.navi`가 `/data/app/com.mnsoft.navi-1.apk`
- [ ] `vndashboard/navi-data-*.tgz`가 생겼는지 (`busybox tar -tzf`로 열리는지)
- [ ] 내비를 열어 지도·즐겨찾기 정상
- [ ] 설정 → 내비 → 알림 (OSD)·안내 카드를 켬(둘 다 기본 꺼짐) → 계기판을 띄운 채 안내 주행 → 과속카메라 알림이 계기판 모양으로(상단 바 칩에 같은 카메라가 있으면 배너 없음), 상단 바 안내 칩에 회전·거리(패치 v2면 차선·제한속도)가 뜨는지, 안내 카드는 내 차 3D 오른쪽 아래·네온 드라이브 위 가운데에만 뜨는지(12-11부터) (알림을 끄면 순정대로 뜨는지도)
- [ ] 계기판을 뒤로 보내면 순정 알림이 뜨는지
- [ ] `adb shell dumpsys package com.mnsoft.navi | grep versionCode` → 업데이트 쪽이 순정 + 1(2)
- [ ] 시동 끄고(완전히) 다시 켬 → 부팅 직후부터 '설치됨'(`pm path`가 `/data/app`), 내비가 부팅 뒤 **다시 시작되지 않는지**(3분 지나도 안내가 끊기지 않음)
- [ ] [원래대로] → '설치 안 됨', `pm path`가 `/system/app`, 내비 즐겨찾기 그대로, `vndashboard/navi-data-before-remove-*.tgz` 생김
- [ ] (원하면) 다시 [패치 설치] → '순정 내비 고치는 중' 없이 바로 설치 단계로(보관본 재사용, 2절 3단계), `vndashboard/`에 백업이 1개만 남는지
- [ ] 설치 진행 중 설정 → 내비 칸이 끝까지 진행률(%)로 보이는지('설치 안 됨'으로 바뀌지 않음)

## 5. 내비·펌웨어 업데이트 전 — 반드시 [원래대로]

- [ ] 펌웨어(내비) 업데이트 전에 계기판 → 설정 → 내비 → **[원래대로]**
- [ ] `adb shell pm path com.mnsoft.navi`가 `/system/app/…`인지 확인
- [ ] (시동 안내 건너뛰기 SystemUI 패치도 쓰고 있다면 그것도 `pm uninstall com.android.systemui`)
- [ ] 업데이트 뒤 계기판 → 설정 → 내비에서 상태 확인. 새 펌웨어에서 다시 쓰려면 [패치 설치]를 새로(보관본은 해시가 달라 자동으로 지워짐)

[원래대로]를 잊고 업데이트하면: 새 순정의 versionCode가 그대로 1이면 **옛 패치(2)가 새 순정보다 우선해 남습니다**(옛 내비 코드가 새 펌웨어 위에서 돎). 계기판이 부팅 3분 뒤 순정 해시가 바뀐 것을 보고 데이터를 지키며 패치를 지우지만, 그 전까지는 옛 내비가 돌고 새 프레임워크와 맞지 않으면 내비가 멈출 수 있습니다. 계기판을 지웠거나 열지 않는 설정이면 이 정리도 없습니다. 그래서 **업데이트 전 [원래대로]는 필수**입니다. (새 순정의 versionCode가 2 이상이면 순정이 이기고 패치는 자동으로 빠집니다.)

## 6. 지도 자주 그리기 (test 전용, 기본 꺼짐)

설정 → 내비 → **지도 자주 그리기** [원작 6f33d69d]. 순정 내비가 전체 화면 지도를 그린 뒤 쉬는 시간만 줄입니다. 화질과 지도 데이터는 바꾸지 않습니다. 정식 빌드에는 항목이 없습니다(`SettingsLayout.MAP_PACE`).

- **바뀌는 곳**: 전체 지도에서만. 홈 화면의 지도 칸, 후진 화면, 긴급 통화, 지도 불러오는 중에는 순정 간격 그대로입니다. 한 장 그리는 데 100 ms가 넘는 일이 이어지면 스스로 순정 간격으로 물러납니다.
- **대가**: CPU를 더 씁니다. 플로팅 창이나 카플레이와 함께 쓰면 화면이 끊길 수 있습니다.
- **켜기**: 항목을 켠 뒤 [패치 설치] 또는 [다시 설치]. 설정만 바꿔서는 내비가 달라지지 않습니다.
- **이것만 끄기**: 항목을 끈 뒤 [다시 설치]. 길안내 연동은 그대로 남습니다.
- **[원래대로]**: 지도 조절과 길안내 연동이 함께 풀립니다.
- **꺼 두면** 패치 결과가 이 기능이 생기기 전과 같고, 이미 설치한 패치도 그대로 씁니다([다시 설치] 안내 없음).
- **구조가 다른 내비**: 지도 조절만 빠지고 길안내 연동은 설치됩니다. 항목에 '이 내비에는 쓸 수 없음'이 보입니다. 설치 기록에는 `map pacing in`(들어감) 또는 `map pacing does not fit this navigation: factory timing kept`(빠짐)이 남습니다.

### 차에서 켜기 전과 후 비교

아래 명령은 모두 읽기만 합니다. 설정 켜기와 [다시 설치]는 차 주인이 화면에서 직접 누릅니다. 기록은 동승자가 하거나 정차해서 봅니다.

1. 조건을 정합니다. 같은 길, 같은 지도 축척, 같은 시간대, 안내 중으로 맞춥니다.
   - A: 순정 전체 지도만
   - B: 순정 전체 지도 + 플로팅 창
   - C: 카플레이(지도가 뒤에 있을 때 CPU가 늘지 않는지)
2. 항목이 **꺼진** 상태에서 A, B, C를 1분씩 잽니다.
   ```
   adb shell top -m 12 -d 5 -n 12
   adb shell cat /proc/loadavg
   ```
   `top`에서 `com.mnsoft.navi`, `system_server`, `surfaceflinger`, 계기판의 CPU %와 전체 idle을 적습니다.
3. 초당 횟수는 `SurfaceFlinger`가 이미 갖고 있는 최근 127장의 시각으로 셉니다. 창 이름은 첫 줄로 찾습니다.
   ```
   adb shell dumpsys SurfaceFlinger --list
   adb shell "dumpsys SurfaceFlinger --latency '<내비 지도 창 이름>'"
   ```
   둘째 열의 첫 값과 마지막 값 차이(ns)로 `초당 횟수 = (줄 수 − 1) ÷ 차이(초)`. 10초 간격으로 5번 재어 가운데 값을 씁니다.
4. 항목을 켜고 [다시 설치] → '전체 지도에 적용 중'을 확인한 뒤, 시동을 껐다 켜고 10분 지나 2~3을 똑같이 되풀이합니다.
5. 판단: 초당 횟수가 늘었는지, B에서 플로팅 숫자가 끊기지 않는지, C에서 CPU가 그대로인지, 후진 화면이 전보다 늦지 않은지 봅니다. 하나라도 나빠지면 항목을 끄고 [다시 설치]합니다.

순정 엔지니어 모드의 내비 기록을 켜면 `Render Cycle Cnt per 2sec` 줄로도 횟수가 나오지만, 기록 설정을 바꾸는 일이라 이 비교에는 쓰지 않습니다.
