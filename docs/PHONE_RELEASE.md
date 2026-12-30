# 폰 앱 시험판 올리기 (phone-test)

폰 앱(seconddisplay)은 GitHub `sung9155/i30-pd-dashboard`의 prerelease `phone-test`에서 스스로 업데이트를 확인합니다.
앱은 `phone.json` 하나만 받고(시작 때·하루 한 번), `versionCode`가 자기보다 높을 때만 새 버전으로 봅니다.

## 채널 (정식 / 테스트)

앱의 설정 → 업데이트 → **폰 앱 채널**이 어디를 볼지 정합니다. 정식 = 최신 정식 릴리스(`releases/latest/download/phone.json`), 테스트 = `phone-test`.
사용자가 고르지 않았으면 빌드의 표시를 따릅니다: 정식 릴리스용은 `build.py seconddisplay --stable`(APK에 `assets/channel` = `stable`), phone-test용은 표시 없음(테스트).
비교는 versionCode뿐이라, 정식에 올리는 폰 앱의 versionCode는 그때 phone-test 최신보다 작아야 테스트 사용자가 내려가지 않습니다(정식 0.18.1 = 19, 그때 phone-test 0.31. 정식 0.71 = 71, phone-test 0.71과 같은 versionCode: 같으면 어느 쪽도 업데이트로 보지 않음. 정식 0.74 = 74, 그때 phone-test 0.75. 정식 0.96 = 96, 그때 phone-test 0.96과 같은 versionCode. 정식 1.11 = 111, phone-test 1.11과 같은 versionCode. 정식 1.17 = 117, phone-test 1.17과 같은 versionCode(1.15·1.16·1.17의 모습 · 조망 맞춤은 빠진 판). 정식 1.43 = 143, 그때 phone-test 1.46. 정식 2.03 = 203, 그때 phone-test 2.02라 정식이 더 높았고, 이어 올린 phone-test 2.03은 번호가 같아 정식 사용자에게 업데이트로 안 보임 → phone-test 2.04, 다음은 2.05부터. 정식 2.39 = 239(v1.36.0), 이어 올리는 phone-test는 2.40. 정식 2.39 = 239, 그때 phone-test 2.40. 정식 2.39.1 = 240, 그때 phone-test 2.51 = 251: 2.40 이름은 phone-test가 이미 써서 2.39.1. 정식 2.39.2 = 241, 그때 phone-test 2.52. 정식 2.39.3 = 242, 그때 phone-test 2.59. 정식 2.39.5 = 244. 정식 2.79 = 279(v1.40.0): 그때 phone-test 2.78보다 높여 테스트에서 정식 채널로 바꾼 폰도 받게 하고, 바로 이어 phone-test 2.80 = 280을 올림. 정식 2.79.1 = 280(v1.40.1), 그때 phone-test 2.85 = 285).
정식에 올릴 때는 v-릴리스에 `seconddisplay.apk`와 `phone.json`을 같이 올립니다(휴대폰 설치 앱 [i30 보조화면 설치]도 이 둘을 봅니다).

## 순서

1. `apps/seconddisplay/AndroidManifest.xml`의 `versionCode`를 1 올리고 `versionName`도 바꿈. `docs/changes.txt` 폰 묶음 맨 위에 `[phone <versionName>] 날짜`와 업데이트 내역 1~5줄(`한국어 | English`)을 씀 — 없으면 빌드가 멈춤. 커밋.
2. 일반 빌드(`--test` 아님)를 지금까지와 같은 키(`~/.android/debug.keystore`, 인증서 SHA-256 `8d9968db…fdd2`)로 서명.
   다른 키면 폰이 덮어 설치를 거부합니다.

   ```sh
   BT=D:/Android/sdk/build-tools/34.0.0
   python -X utf8 scripts/build.py seconddisplay --java "$JAVA_HOME/bin/java" --android-jar D:/Android/sdk/platforms/android-34/android.jar \
     --aapt2 $BT/aapt2.exe --r8-jar $BT/lib/d8.jar --out build/phone-test
   cd build/phone-test && $BT/zipalign.exe -f 4 seconddisplay-UNSIGNED.apk aligned.apk
   $BT/apksigner.bat sign --ks ~/.android/debug.keystore --ks-pass pass:android --out seconddisplay.apk aligned.apk
   ```

3. `phone.json`을 만듦(값은 빌드한 APK에서):

   ```sh
   CODE=$($BT/aapt2.exe dump badging seconddisplay.apk | sed -n "s/.*versionCode='\([0-9]*\)' versionName='\([^']*\)'.*/\1/p")
   NAME=$($BT/aapt2.exe dump badging seconddisplay.apk | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)
   SHA=$(sha256sum seconddisplay.apk | cut -c1-64)
   printf '{"versionCode":%s,"versionName":"%s","sha256":"%s","apk":"seconddisplay.apk"}\n' "$CODE" "$NAME" "$SHA" > phone.json
   ```

4. 자산 두 개를 같이 교체. HEAD가 `origin/beta`와 같아야 하고, 태그 `phone-test`와 노트의 `빌드 커밋:` · `sha256:` 줄도 그 커밋에 맞춤([RELEASE_ko.md](RELEASE_ko.md)):

   ```sh
   python -X utf8 scripts/release.py phone build/phone-test   # 레포 맨 위에서. 최신 정식의 versionCode보다 크지 않으면 멈춤
   ```

5. 받아서 확인: `releases/download/phone-test/seconddisplay.apk`의 sha256이 `phone.json`과 같은지.

## 규칙

- `phone-test`는 prerelease, latest 아님. 정식·test 릴리스는 건드리지 않음.
- APK를 먼저, `phone.json`을 같은 업로드에서 올림(앱은 json의 sha256과 다르면 받은 파일을 지움).
- `apk` 값은 파일 이름만(같은 릴리스 자산). 앱은 다른 주소를 받지 않습니다.

## 새 Android에서 확인 (에뮬레이터)

이 PC는 CPU 가상화가 없어 API 34 이상 에뮬레이터가 돌지 않습니다. GitHub 러너에서 확인합니다.

- GitHub → Actions → **Phone app on new Android** → Run workflow, 또는 `emu/<이름>` 브랜치로 push.
- API 34·35·36·37.0(16 KB 페이지 이미지 포함)에서 0.13·0.15·지금 커밋의 폰 앱과 휴대폰 설치 앱을 설치·실행하고, 권한 창 허용·거절, 죽음 기록 → 다음 실행 안내, 설정의 뒤로 가기를 확인합니다(`scripts/phone_emu_check.sh`).
- 결과는 실행의 Summary(`summary.txt`)와 Artifacts(화면 PNG, 화면 글자, logcat). 아무것도 배포하지 않습니다.
- targetSdk(`scripts/build.py`)를 올릴 때는 이 확인을 먼저 돌립니다. 0.14~0.17은 targetSdk 25에서 매니페스트에 `BLUETOOTH_CONNECT`를 적은 탓에 Android 12 이상에서 시작하자마자 꺼졌습니다(2026-12-09).

## 문제 알리기 · 기록 보내기

i30 보조화면(설정 → 문제 신고 · 앱 정보)과 휴대폰 설치 앱([기록 보내기])은 같은 코드(`shared/src/com/veloster/diagnostics/Report.java`)로 기록을 만들고 가리고 보냅니다.

- 보내는 곳: owner의 구글 폼(`Report.FORM_ID`, 칸 번호 `Report.ENTRY` = 앱, 앱 버전, 기기·Android, 설명, 기록). 값을 비우면 [보내기]가 공유 창으로 동작합니다. 보내는 길을 바꾸려면 이 파일 한 곳만 고칩니다.
- 기록은 UTF-8 28,000바이트 안(`Report.MAX_BYTES`)입니다. 폼은 긴 답을 `HTTP 413`으로 거절합니다(2026-12-30 확인: 29,764바이트는 받고 33,504바이트는 거절. 정확한 상한과 글자 · 바이트 중 어느 기준인지는 모름). 정식 2.79와 테스트 2.84까지는 45,000자라 긴 신고가 들어가지 못했습니다.
- 넘으면 앱 로그의 오래된 줄부터 빼고, 신고 번호 · 기기 정보 · 설명 · 최근 오류 기록을 남깁니다. 뺀 자리에 `… 앞 N자 생략`을 적습니다. 예전 버전이 저장해 둔 긴 신고도 보내기 직전에 같은 방법으로 줄입니다. 저장된 원본은 보내질 때까지 그대로입니다.
- 인터넷이 없으면 폰에 보관했다가(10건까지) 다음에 인터넷이 될 때 보냅니다. 서버에 닿지 못한 것은 횟수에 넣지 않습니다. 거절되거나 보낸 뒤 답이 없으면 횟수를 세고 5번이면 버립니다. 답이 없을 때도 세는 것은 폼이 이미 받았을 수 있어서입니다(끝없이 다시 보내면 같은 신고가 쌓임).
- 거절(3xx · 4xx, 408 · 429 제외)은 화면에 `전송 거부됨`으로 나오고, 그 뒤에 기다리는 신고는 계속 보냅니다. 결과는 폰 로그에 `REPORT HTTP 413, 53541 B`, `REPORT no network …`, `REPORT no answer …`로 남습니다.
- 신고마다 무작위 신고 번호가 붙고(`기록` 칸 첫 줄), 답은 그 번호로 봅니다: [REPORT_ANSWERS_ko.md](REPORT_ANSWERS_ko.md).
- 가리기: MAC 주소, 휴대폰 번호, 메일 주소, 기기 번호(15자리, 16자리 16진수). 보내기 전에 화면에 그대로 보여 줍니다.
- 자동 시험은 가짜 서버로만 합니다(`tests/ReportTest.java`). 에뮬레이터 확인 스크립트도 [보내기]를 누르지 않습니다. 실제 폼에는 손으로 한두 번만, 설명에 시험이라고 적어 보냅니다.
