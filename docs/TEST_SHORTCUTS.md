# 시험용 바로가기 (adb 한 줄)

worker·개발자가 탭·좌표 없이 원하는 화면·상태로 가는 명령. **adb에서만** 받는다: 수신기가 보내는 쪽에 `android.permission.DUMP`를 요구해서 adb 셸·시스템 말고 다른 앱의 방송은 들어오지 않는다. 결과는 한 줄씩 logcat 태그 `I30TEST`.

```sh
adb logcat -c; adb logcat -s I30TEST     # 다른 창에서 결과 보기
```

## 차 앱 (계기판)

`adb shell am broadcast -f 32 -a com.veloster.dashboard.TEST --es c "<명령>"`

`-f 32`(멈춘 앱에도 보냄)는 설치 직후처럼 앱이 한 번도 안 뜬 때 필요하다. 한 번 뜬 뒤에는 없어도 된다. 명령에 빈칸이 있으면 셸 따옴표를 한 겹 더(`--es c "'screen 32 3'"`, adb shell이 한 번 벗김).

| 명령 | 하는 것 |
|---|---|
| `screen 32` · `screen 32 3` · `screen 레트로8종` | 화면 번호(또는 이름, 띄어쓰기 없이)를 연다. 셋째 값 = 모습·탭(`PitRenderer.look`, 레트로 8종·RPM 모습·정비 탭 등, 저장됨). 계기판이 없으면 띄운 뒤 연다. 화면 목록에서 꺼 둔(미사용) 화면은 안 열고 `TEST screen N: off in the screen list`(먼저 설정 → 화면에서 켬, `press screens.N.use`) |
| `settings` · `settings 1` · `settings 화면옵션 9999` · `settings close` | 설정 화면(분류 번호 = `SettingsLayout.CATS` 순서: 0 화면 1 화면 옵션 2 플로팅 3 테마 … 11 진단), 셋째 값 = 아래로 내린 px(끝까지는 9999), 닫기 |
| `get` · `get screen_fx theme` | `pit_vehicle_ui` 값 읽기(키 없으면 전부). 시험 전에 읽어 두고 끝나면 `set`으로 되돌림 |
| `set screen_fx true` | 값 쓰기(지금 형식 그대로: 불·정수·소수·글자). 화면이 다시 읽는 값(`applySynced`)은 바로, 나머지는 `restart` 뒤 |
| `restart` | 앱 다시 시작(언어·소리처럼 시작 때만 읽는 값) |
| `daynight night` · `daynight day` · `daynight auto` | 순정 화면 모드(낮·밤)를 차가 보낸 것처럼 바꿈: B 밤 모습·플로팅 낮/밤 확인. `auto` = 차 값(조명·시계)으로 |
| `bright bench [분]` · `bright off` · `bright` | 시험 밝게: K88처럼 PD가 아닌 시험 기기에서 저녁(시계 = 밤)에도 낮 모습(B 밤 어둡게 끔). `btup bench`와 같은 규칙: 정식 빌드·헤드유닛(pd_kr)은 `TEST refused bright bench: …`, 기본 30분·최대 120분, 메모리에만(앱 재시작·시간 끝에 원래대로). `bright` = 켜짐·남은 분·지금 밤 여부 |
| `launch` | 가짜 정지 출발 한 번(21초: 4초 브레이크 → 12초 풀가속 → 정지, 토크 260 N·m · 부하 95 %, 냉각수 88 °C 고정 — 끝나고 30초 뒤 냉각수 칸이 흐려지고 60초에 '—', 빠른 값은 2.5초 뒤 '—', 설정 → 진단 → 연결 상태에 `hscan 끊김`). 끝나면 `TEST launch done: 0-60 … 0-100 … 201 m …` 한 줄. 드래그·기록·풀가속(`DYNO …` 줄, tag `VehicleDash`)이 실제와 같은 계산으로 돈다. 드래그는 `측정 준비` → 확인 뒤 `launch`: 트리 초록(정차 3.5초) 뒤에 출발해 반응 약 0.5초, 세 화면 0→100이 같은지 본다. 계기판이나 플로팅이 켜져 있어야 함 |
| `music 가수\|제목\|초[\|아트 파일]` | 지금 곡 정보(BT 곡처럼). 넷째 칸 = 앨범 아트 그림 파일(`/sdcard/…`, 순정 앱이 보낸 아트 주소처럼 읽음). 그 곡 아트로 차 캐시에 남음 |
| `nav TURN 270 300 [초]` | 내비 안내 줄(순정 클러스터 덤프와 같은 모양, 기본 30초). 형식 이름의 빈칸은 `_`(`U_TURN`) |
| `dump` | `TEST state app …, screen N look L[, settings K], draw X ms last Y ms, F frames, engine …, … km/h, theme …, screen_fx …, float …` |
| `rows` · `rows 1` | 열린 설정 묶음(또는 `rows N` = `settings N` 뒤)의 줄을 그린 그대로 한 줄씩: `TEST row 자리 키 "화면 글자" = 값`. 키는 `SettingsLayout` 상수 이름(`MODE_FX`, `SOUND_ON`, `FX_VOL` …), 없으면 `#자리`. 고르기 줄은 `값 [가|나|다]`, 켬/끔 줄은 `켬`·`끔`, 누르면 다른 화면이 열리는 줄은 `… ›`. `rows`·`tap`을 연달아 보내면 차례로 하나씩(앞 것의 결과 줄이 나온 뒤, 최대 5초) |
| `tap MODE_FX` · `tap 화면전환효과 끔` · `tap MODE_CLOCK 12시간` · `tap FX_VOL +` · `tap FX_VOL default` · `tap 3` | 줄을 키·화면 글자(띄어쓰기 없이, 한·영)·자리 번호로 찾아 손가락 탭과 같은 경로(`onTouchEvent`)로 누른다: 저장·폰 동기화·다시 그리기가 손으로 누른 것과 같다. 값 없음 = 한 번 탭(켬/끔은 뒤집기, ›는 그 화면 열기). 켬/끔 줄에 `켬`·`끔`(`on`·`off`), 고르기 줄에 칸 이름, − / + 줄에 `-` · `+` · `default`. 이미 그 값이면 안 누름. 화면 밖 줄은 먼저 그 줄로 스크롤. 결과 `TEST tap 키 "이름": 전 -> 후`(다른 화면이 열리면 `opened …`) |
| `hscan cut [초]` · `hscan back` | hscan 블록을 N초(기본 5, 최대 60) 버린다: 들어온 것처럼 세지 않으니 빠른 값(차속·RPM·기어·페달·G…)이 2.5초 뒤 `—`(상단 바엔 안 뜸, 설정 → 진단 → 연결 상태와 폰 설정 → 연결 · 주행 기록에 `hscan 끊김` 줄, 로그 `WHY hscan`), 끝나면 다음 블록부터 돌아온다. 요청 주기는 그대로(받은 뒤 버림). `launch` 가짜 값도 같이 버림(K88에서 보기). `TEST hscan cut over` · 실제 hscan이면 `TEST hscan data again N ms after the cut, M ms after the hold` |
| `hscan play 파일 [배속]` · `hscan stop` | 실차 hscan 기록(hscandump `RAW` 줄, `i30pd_port/logs`)을 실제 디코더(`HscanFrameDecoder`) → 엔진 입구(`hscanPd`)로 기록 간격대로 흘린다(T2). 가짜 출발처럼 화면 전환은 됨, `hscan cut`이 같이 끊음, 실제 hscan이 오면 거절. 끝나면 `TEST hscan play done: N blocks in S s` |
| `play 파일` · `play stop` | 시험 시나리오(T1): 한 줄에 `초 명령`(위 명령 무엇이든, `# 주석`). `shot 이름` 줄은 `TEST shot 이름`만 찍고 PC가 캡처, `cut hscan 3`은 `hscan cut 3`. 줄마다 `TEST play k/n @초: 명령`, 끝 `TEST play done N steps` |
| `prefs save [파일]` · `prefs load [파일]` | 앱 설정 파일 전부를 설정 백업 형식(`SettingsBackup`)으로 저장·되돌림(S2). 기본 `/sdcard/Android/data/<앱>/files/prefs.txt`. 되돌린 뒤 `restart`. 폰 앱도 같음 |
| `lang ko\|en\|auto` | 화면 언어(`ui_language`), `restart` 뒤 보임 |
| `audit` | 잘림·겹침 검사(T5): 지금 화면을 한 장 다시 그리며 글자마다 실제 잉크 상자·클립을 적고(정적 층·머리줄 층도 그때만 다시 그림) `AUDIT off\|cut\|overlap …` 줄, 끝 `AUDIT end`. 파일 `/sdcard/i30pd_audit.txt`(글자 전부 `text "…" [l,t r,b] clip […]`) |
| `bt cut [초]` · `bt back` | 폰으로 가는 블루투스(RFCOMM) 연결을 차 쪽에서 닫고 N초(기본 5, 최대 60) 다시 붙지 않는다. 폰에는 실제 끊김과 똑같이 보인다(블루투스 자체·오디오 연결은 그대로). 그 뒤는 평소 재시도(5초부터)대로. 다시 붙으면 `TEST bt back: linked N ms after the cut, M ms after the hold`. `back`은 기다림도 끝냄 |
| `btup bench [분]` · `btup off` · `btup` | 시험 창구(item 363): K88처럼 PD가 아닌 시험 기기가 폰→차 업데이트 묶음을 받게 한다. 건너뛰는 것은 기기·API 검사(`made for pd_kr / API 17`)뿐, 묶음 서명·APK 크기·sha256·서명자·패키지·버전·빌드 순서 검사는 그대로. 설치: 깔린 차 앱과 서명이 같으면 정차 질문(시험 기기는 차속이 없어 바로)→설치, 다르면 검사·전송·이어받기까지 하고 `시험 창구 · 설치 건너뜀 (서명 다름)`. 기본 30분, 최대 120분, 메모리에만 있어 앱 재시작·시간 끝에 꺼짐. 정식 이름(vX.Y.Z) 빌드와 헤드유닛(pd_kr)은 `TEST refused btup bench: …`. `btup` = 켜짐·남은 분·업데이트 상태 |

예: 화면 10개 캡처

```sh
for s in 0 1 2 3 8 11 18 25 32 34; do adb shell am broadcast -a com.veloster.dashboard.TEST --es c "'screen $s'" >/dev/null; sleep 1.5; adb exec-out screencap -p > s$s.png; done
```

**안전**: `btup bench`는 헤드유닛(pd_kr)·정식 빌드에서 안 켜진다. 실제 차속이 0보다 크면 `screen`·`settings`·`rows`·`tap`(주행 중 화면 전환 금지, ENGINE_UI_RULES 4-2)·`hscan cut`·`bt cut`과 가짜 값(`launch`·`music`·`nav`)을 거절하고 `TEST refused …` 줄만 남긴다. 실제 hscan이 들어오는 중(정차 포함)에도 가짜 값은 거절(실제 값과 섞이지 않게). 가짜 출발은 기록실에 실제 기록처럼 남으니 차에서는 쓰지 않는다. `hscan cut` 중에는 실제 차속을 모르니(값을 버림) 실제 hscan이 들어오는 동안 다른 화면·가짜 명령도 거절한다. 끊김 흉내는 정한 시간이 지나면 저절로 풀린다. 데이터 요청 주기는 바꾸지 않는다(가짜 값은 Telemetry에 직접 넣고 틱만 부름).

## 폰 앱 (i30 보조화면)

이미 있던 `am start` 시험 엑스트라(`--ei page`, `--es open settings:N`, `--es sim`, `--es simnav`, `--es simtrack`, `--ez bar_hide` …, 목록은 `MainActivity.onCreate`·`open()` 주석)를 방송으로도 받는다. 방송은 화면이 떠 있을 때만(먼저 `am start`).

```sh
adb shell am start -n com.i30pd.seconddisplay/.MainActivity --es sim normal --es local i30pd_sim   # 시험 빌드(build.py --test): 가짜 차
adb shell am broadcast -p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST --ei page 3
adb shell am broadcast -p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST --es open settings:2
adb shell am broadcast -p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST --es c "'get phone_screen_fx bar_hide'"
adb shell am broadcast -p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST --es c "'set phone_screen_fx true'"
adb shell am broadcast -p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST --es c dump
adb shell am broadcast -p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST --es sim drop   # 연결 끊김(20초마다) · off(차 꺼짐) · normal(다시)
```

`--es c`: `set KEY VALUE` · `get [KEY..]` · `dump`(앱 버전·페이지·방향·설정 열림·연결·주행·`phone_screen_fx`·`bar_hide`·테마)는 폰 설정(`sd`)에.

- `rows [묶음]`(번호 = `SettingsScreen.NAMES` 순서 0 화면 · 밤 … 8 차 화면, 또는 이름): 그 묶음을 열고 줄마다 `TEST row 자리 "글자"`(누를 수 있으면 ` ›`). 연달아 보내도 묶음마다 제 이름·줄로 나온다. 고르기 칩 줄은 `이름: 고른 값 [가|나]`.
- `tap 이름 [값]`: 줄 이름(글자의 `:`·`—` 앞, 한·영)이나 자리 번호로 찾아 그 줄의 탭(onClick이 부르는 것 그대로, 칩 줄은 그 칩)을 실행. 켬/끔 줄에 `켬`·`끔`, 칩 줄에 칩 이름. 이미 그 값이면 안 누름. `TEST tap 이름: 전 -> 후`. 플로팅 묶음은 자기 배치라 없음.
- `btup [bin 조각 묶음 창|json|whole|delta]`: 차 업데이트 보내기 시험값(메모리에만). `bin 16384 2 16` = 바이너리 조각 바이트·답 하나당 조각 수·최대 창, `json` = 예전 base64 줄, `whole` = 바뀐 부분 계산 없이 통째, `delta` = 다시 바뀐 부분만. `TEST btup bin N B xG, win max W, whole|delta`
- `bt cut [초]` · `bt back`: 차와의 연결을 폰 쪽에서 닫고 N초(기본 5, 최대 60) 듣지 않는다(차에는 폰이 사라진 것처럼). 그 뒤 다시 듣고, 붙으면 `TEST bt back: linked N ms after the cut, …`. 가짜 차(`--es local`)에도 같은 경로. 가짜 차 엑스트라(`sim`·`simnav`·`simtrack`·`simscene`·`feed`·`replay` 등)는 시험 빌드에서만, 실제 차가 움직이면 거절(`TEST refused …`). `settings:N`의 N은 폰 설정 묶음 번호.

## 화면 설명 · 이름으로 누르기 (차·폰 같은 명령)

캔버스에 직접 그린 화면도 글로 읽고 이름으로 누른다. 차는 `--es c "..."`를 `com.veloster.dashboard.TEST`로, 폰은 `-p com.i30pd.seconddisplay -a com.i30pd.seconddisplay.TEST`로.

| 명령 | 하는 것 |
|---|---|
| `ui` | 지금 화면: 첫 줄(화면 번호·이름·모습, 목록·설정·창, 플로팅), `values`(지금 들어오는 차 값), 그다음 누를 수 있는 것 한 줄씩 `UI <id> "<화면 글자>" [l,t r,b] <상태> <tap hold swipe>`, 끝 `UI end N elements`. 파일: 차 `/sdcard/i30pd_ui.txt`(저장소 권한이 없으면 `/sdcard/Android/data/com.veloster.dashboard/files/ui.txt`, 줄 `UI file …`), 폰 `/sdcard/Android/data/com.i30pd.seconddisplay/files/ui.txt` |
| `press <id> [tap\|hold\|left\|right\|up\|down]` | 그 요소를 손가락으로 누른 것과 같게(가운데에 터치 이벤트를 보내 앱의 터치 코드를 그대로 탐). id 대신 화면 글자도 됨(띄어쓰기 없이, 하나뿐일 때. 폰 설정 줄은 `:` 앞 이름, 켬/끔 줄은 상태 앞까지 `폰화면전환효과`처럼 앞부분만). 끝나면 `TEST press … : now <첫 줄>` |
| `touch X Y [how]` | 좌표로(차 800×480, 폰 px). `ui`에 없는 화면 안쪽 칸용(`tap`은 설정 줄 누르기) |

id 규칙: 차 — `tab.<화면 번호>`·`head.list`·`head.gear`·`head.home`·`head.clock`·`head.chip`, 목록 `list.<화면 번호>`, 설정 분류 `cat.<키>`(screens options float theme paint lang font rpm sound fx navi diag done), 줄은 `rows`와 같은 키(`MODE_FX`·`FX_VOL`…, 없으면 `#자리`)와 그 안의 `.minus`·`.plus`·`.default`·`.seg<k>`, 화면 줄 `screens.<번호>.use/.up/.down`, 플로팅 `float.…`, 본문 `body`(left = 다음 화면). 폰 — `bar.list`·`bar.gear`, ☷ 목록 `page.<i>`·`page.add`·`other.<i>`·`page.done`, 본문 `body`(left = 다음 페이지, hold = 메뉴), 설정 화면 `set.<n>`(화면 글자로 찾는 게 편함). 스크롤로 가려진 설정 줄은 `press`가 먼저 내려 준다(차).

위에 뜬 것·화면 안쪽 칸 (12-19 추가, 차·폰 같은 목록):
- 창(앱 대화상자·폰 톱니 메뉴): `dlg.<i>`(줄 순서, 글자로도 됨)·`dlg.close`(뒤로). 첫 줄에 `a window over it (dlg.N)`(폰 `a sheet over it`). 누르면 그 줄의 클릭을 그대로 부른다.
- 차 설정 위 시트: 모양 `sheet.shape.<i>`, 색감 `sheet.look.<i>`, 막대 `sheet.bar.<i>`·`sheet.lyric.<i>`, 칸 고르기 `sheet.auto`·`sheet.group.<g>`·`sheet.value.<i>`·`sheet.graph.<g>`·`sheet.cancel`·`sheet.done`, 닫기 `sheet.close`.
- 화면 안쪽 칸: 모습 반쪽 `look.prev`·`look.next`, 칸 길게 `tile.<i>`(hold), 화면별 `overview.<i>`(조망 편집 중에는 막대 `overview.items`·`overview.default`·`overview.done`, 카드 `overview.<i>`와 칩 `.hide`·`.size`·`.max`, 항목 목록 `overview.item.<k>`)·`gauge.<i>`·`graph.<i>`·`f1.…`·`race.…`·`taxi.<0|1>`·`eco.…`·`apex.tab.<i>`·`apex.view.<i>`·`boost.switch`·`lambda.switch`·`power.…`·`maint.…`·`circuit.…`·`drag.…`·`music.…`·`cassette.key<i>`·`8bit.key<i>`. 폰 계기판 페이지도 폰이 받는 칸(taxi·eco·lambda·boost·power·music)과 `look.prev/next`. 상자는 터치 판정 함수를 격자로 찔러 얻는다(`Taps.probe`, `ui` 때만).
- 소리 나는 칸은 글자에 `(sound: no test)`가 붙는다. 누르지 않는다.

```sh
adb shell am broadcast -a com.veloster.dashboard.TEST --es c ui; adb logcat -d -s I30TEST | grep ' UI '
adb shell am broadcast -a com.veloster.dashboard.TEST --es c "'press head.gear'"
adb shell am broadcast -a com.veloster.dashboard.TEST --es c "'press cat.options'"
adb shell am broadcast -a com.veloster.dashboard.TEST --es c "'press body left'"     # 다음 화면
```

- 좌표는 그리는 쪽과 터치 판정이 같이 쓰는 함수(`SettingsLayout`·`HeaderTabs`·`ClusterPicker`, 폰 `PhoneBar` 상자·`PageGrid.hits`)에서 온다. 따로 적은 좌표표 없음(`Taps`, 시험 `TapsTest`).
- 설정 줄 글자·값은 `ui`/`press` 때 한 프레임만 기록(`PitRenderer.rows`). 평소 프레임엔 아무것도 모으지 않는다.
- **표준 접근성**: 같은 목록을 가상 노드(`TapsNodes`, Android 4.1+)로도 내보내 `uiautomator dump`·Mobile MCP 요소 목록에 버튼으로 보이고, 클릭·길게·스크롤이 `press`와 같다. 노드 글자 = 화면 글자, 설명 = id(상태). 접근성 서비스가 읽을 때만 만든다. 설정 줄 글자는 첫 dump 뒤 한 프레임 늦게 들어오니 설정 화면은 dump를 두 번.
- 주행 중(차속 > 0) `press`·`touch`는 거절, `ui`는 읽기만이라 됨. 설정 줄 값만 바꿀 땐 `tap 키 값`(위)이 더 짧다.
- 표준 접근성 클릭 확인(K88, 12-19): UiAutomation으로 노드를 찾아 `ACTION_CLICK`(작은 dex를 `/data/local/tmp`에 올려 `app_process`로 실행) `apex.tab.2` → `performAction ACTION_CLICK -> true`, 앱 기록 `A11Y press apex.tab.2 tap: now … look 2`. 창(`dlg.<i>`)·시트도 같은 노드 목록.
- 시간 비교 (K88, Android 8.1, 12-19, 같은 순서: 목록 → 클래식 → 넘기기 → 설정 → 화면 옵션 → 화면 전환 효과 → 완료): 캡처+좌표 탭 29.9초(호출 6번, 1280×800 캡처 5장), `ui`/`press` 처음 33.5초(호출 4번, 글만, 가려진 줄도 `press`가 내려 줌), id를 알면 한 호출에 7개 15.3초. 매번 `: now …` 줄로 결과가 와서 확인용 캡처가 필요 없다. 표준 접근성 `uiautomator dump` 1.9초(K88) · 2.4초(4.2 에뮬) · 9초(7.0 ARM 에뮬).

## PC 도구 (`scripts/i30t.py` · `scripts/i30mcp.py`)

위 명령을 PC에서 묶어 쓴다: 기기 상태 스냅샷·되돌리기(S2), 시나리오 재생과 캡처(T1·T2), 설정 줄 순회(T3), 잘림·겹침 검사(T5), 그리기 비용 표(E3), 밤샘 한 명령(S1), 에이전트용 MCP 도구(T4). 사용법·결과 예는 [TEST_TOOLS.md](TEST_TOOLS.md).

## 못 하는 것

- 차 설정 중 화면 목록(0, `screen`으로)·플로팅(2)·글꼴(6)은 자기 배치라 `rows`·`tap`이 없다. 줄을 누른 뒤 뜨는 확인 창은 `dlg.<i>`로 누른다.
- 소리 줄(알림음·엔진 사운드, 소리 고르기 칸)은 누르면 손으로 누른 것처럼 소리가 난다. 시험에서는 소리 나는 쪽으로 누르지 않는다(owner 12-18).
- 끊김 흉내는 연결·데이터만 끊는다. 블루투스 자체를 끄거나 차 전원이 꺼지는 경우와는 다르다(그건 폰 `--es sim off`).

## 확인 (2026-12-18, K88 차 앱 · 에뮬레이터 7.0 폰 앱)

- 차 `rows`: 화면 옵션 12줄·알림음 13줄·진단 6줄·개발자 항목 5줄·모드 화면 목록 38줄·소리 고르기 27줄, 키·값 그대로. 플로팅·글꼴은 안내 한 줄.
- 차 `tap`: `MODE_FX 끔`(켬 → 끔, 저장 `screen_fx=false`) · 같은 값 다시(already) · `시계 12시간` · `MODE_LOGO N` · `ECO`(모드 화면 목록 열림) · `FX_VOL + / default / -` · `FX_DRAG` 끔 → 켬 · `DIAG_DEV`(개발자 항목 열림). 끝나고 설정 파일을 시험 전 그대로 되돌림.
- 차 `hscan cut 5`(`launch` 중, 레이스 화면): 1초 뒤 값 그대로, 2.5초 뒤 RPM·속도·기어·브레이크·페달·G `—`(`dump`: `no speed`), 5초 뒤 `TEST hscan cut over`·다음 값부터 다시(124 km/h).
- 폰 `bt cut 5`(가짜 차 연결): 끊고 5,006 ms 뒤 다시 연결(멈춤 끝나고 6 ms), `bt cut 3`: 3,005 ms. `tap 폰화면전환효과 켬/off` · `tap 화면방향 가로/자동` · 칩 같은 값(already).
- 실제 블루투스 끊김 → 재연결 시간은 못 쟀다: K88 블루투스가 꺼져 있고, 켜면 짝지은 블루투스 스피커가 붙어 소리가 날 수 있어(소리 시험 금지) 켜지 않음. Mi A1 무선 디버깅도 꺼져 있었다. 잴 때: 차 `bt cut 10` → `TEST bt back: linked …`(차는 끊긴 뒤 5초 쉬고 다시 붙으니 5초 이상 멈추면 멈춤이 끝나자마자, 짧으면 5초에 시도). 폰 쪽 `bt cut`은 그동안 차의 시도가 실패해 쉬는 시간이 5 → 10 → 20초로 늘어나므로 더 늦게 붙을 수 있다.

## 시간 비교 (2026-12-18, K88 · Android 8.1, 차 앱 + 폰 앱)

같은 묶음: 차 화면 10장 캡처 · 화면 전환 효과 끔/켬 확인 · 가짜 정지 출발 숫자 · 폰 설정 2장.

| 방식 | 걸린 시간 | 실패 | 사람이 고칠 일 |
|---|---|---|---|
| 캡처 + 좌표 탭 | 121초 (차 82 + 폰 39), 가짜 출발 불가 | 1 (목록이 열린 채라 첫 탭이 닫음) | 캡처 보고 좌표 찾기 약 10번 |
| 이 명령 | 54초 (스크립트, 출발 18초 포함) | 0 (처음 만들 때 2: 업데이트 내역 창, `-p` 없음) | 없음 |
| Mobile MCP (claude -p) | 250초, 0/4 | 전부 (탭이 안 됨) | — |

- Mobile MCP의 기기 서버(mobilecli.dex)는 Android 9 이상 API(`setHiddenApiExemptions`)를 불러 8.1 K88·7.0 에뮬레이터·4.2 헤드유닛에서 탭·스와이프가 안 된다. 캡처·앱 실행만 됨.
- 요소 목록(`mobile_list_elements_on_screen`)은 두 앱 모두 `FrameLayout` 하나뿐: 직접 그린 화면이라 글자·버튼 좌표가 안 나온다. Android 9+ 폰에서도 좌표는 캡처를 보고 잡아야 한다.
