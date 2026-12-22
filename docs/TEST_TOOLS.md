# 시험 도구 (PC · adb)

[TEST_SHORTCUTS.md](TEST_SHORTCUTS.md)의 adb 명령을 PC에서 묶어 쓰는 도구. 파이썬 표준 라이브러리만(시트·표시 그림은 Pillow가 있으면). 기기에 올리는 파일은 `/sdcard/i30t/` 한 곳, 끝나면 지운다. K88(주소는 환경 변수 `I30_K88` 또는 `D:/Utility/k88.addr` 첫 줄, `192.168.x.x:5555`)은 `D:/Utility/k88.lock` 잠금을 따른다(있으면 1분마다 기다림, 30분 넘은 것은 지움).

**소리 없음**: 밤샘(S1)은 시작할 때 기기 볼륨(8.1+, 스트림 0~5)을 0으로, 차 앱 소리 설정(변속음·엔진 사운드·과속 차임·드래그·카세트 클릭·다운시프트·동전)을 끄고 시작하고, 끝나면 S2로 시험 전 값으로 되돌린다. 설정 줄 순회(T3)는 소리·효과음·내비(패치)·진단(지우기·USB) 묶음과 이름에 소리·알림·클릭이 들어간 줄을 누르지 않는다.

| 명령 | 하는 것 |
|---|---|
| `python scripts/i30t.py -s DEV send "screen 32"` | 명령 하나, 결과 줄(`--phone`이면 폰 앱). 결과는 명령 앞에 찍은 표시 줄 뒤만 읽어 logcat을 지우지 않는다 |
| `… snap save NAME` · `snap diff NAME` · `snap restore NAME` | S2: 설정값(BLE·Wi-Fi 검색, verifier, 화면 꺼짐·회전·애니메이션, 접근성), adb root, logcat 버퍼, 볼륨, `/sdcard/i30pd_*` 파일, 앱 버전, 앱 설정 전부(`prefs save`, 파일·키 한 줄씩). diff = 바뀐 항목, restore = 바뀐 것만 되돌림(앱 설정은 `prefs load` + 다시 시작). 블루투스·버전·파일은 보여 주기만 |
| `… play 시나리오.txt HSCAN=기록.log` | T1·T2: 시나리오를 올려 `TEST play`로 재생, `shot 이름` 줄마다 캡처. `$HSCAN`은 올린 기록 경로로 바뀜. 예 [`scripts/scenarios/night.txt`](../scripts/scenarios/night.txt) |
| `… audit` · `draw` · `sweep` | T5 화면 전부 잘림·겹침, E3 화면마다 그리기 ms, T3 설정 줄 순회(지금 언어·테마) |
| `python scripts/i30t.py night -s K88 -s emulator-5760 --out DIR` | S1: 잠금 → S2 저장 → 소리 끔 → 시나리오(실차 기록 재생·끊김·가짜 출발) → E3(실차 기록 재생 중) → 한/영 × 테마(n · emerald)마다 T5·T3 → 보고서 `DIR/index_one_file.html`·`report.json` → S2 되돌림 → 남은 차이 표 → 잠금 해제. 그리기 비용은 `DIR/../history/`의 지난번과 비교(30 %·2 ms 넘게 늘면 빨강) |

## 시나리오 파일 (T1)

```
# 초  명령          (# 뒤는 주석)
0   screen 5
2   shot race
10  hscan play $HSCAN
23  cut hscan 5     # = hscan cut 5
27  shot race_cut
```

명령은 앱 안에서 그 시각에 보낸 것과 같다(주행 중·실제 hscan이면 거절 규칙 그대로). `shot`은 앱이 `TEST shot 이름` 한 줄만 찍고 PC가 그 줄을 보자마자 캡처한다.

## 실차 기록 재생 (T2)

`hscan play`는 파이 hscandump 기록(`i30pd_port/logs/*.log`의 `RAW` 줄)을 차 앱의 실제 디코더로 엔진 입구(`VehicleDash.hscanPd`)에 넣는다. 덩어리 간격 = 기록 시작·끝 시각 ÷ 덩어리 수(10분 주행 기록: 7,172덩어리 292초). 요청 주기는 건드리지 않는다(받은 값을 넣기만). 입력 기록(`InputLog` bin) 재생은 호스트 시험(`InputLog.replay`)에 이미 있어 앱 명령으로는 넣지 않았다.

## 잘림·겹침 (T5)

`audit`은 지금 화면을 기록 캔버스에 한 번 더 그린다. 글자마다 `getTextBounds`(잉크)·정렬·행렬로 화면 상자, `getClipBounds`로 클립을 적고 `TestShortcut.audit`가 판정: 화면 밖(off), 클립 밖으로 잘림(cut), 두 글자 잉크가 작은 쪽의 15 % 넘게 겹침(overlap, 같은 글자를 같은 자리에 두 번 그린 그림자는 뺌). 2 px 여유. `NumText`가 숫자 하나를 조각으로 그리면(좁은 1, 부호 칸) 한 글자로 합치고, 클립 밖으로 잘린 글자라도 같은 자리에 같은 글자가 온전히 또 그려졌으면(채움 위 두 번째 색, 람다 램프) 잘림이 아니다(12-19 밤샘 오탐). 화면보다 좁은 클립 안 글자(흐르는 제목 marquee)는 클립 안 보이는 부분으로 화면 밖·겹침을 판단하고, 클립 밖으로만 나간 사본은 건너뛴다(12-19 택시 음악 칸 오탐). 정적 층(`stillOn`)과 머리줄 층은 그 한 장만 직접 그린다. 다른 캐시 비트맵(음악 화면 배경 등) 안 글자와 GL(내 차 3D)은 안 보인다.

## MCP 도구 (T4)

`scripts/i30mcp.py`: stdio MCP 서버, 도구 4개 — `screen`(화면 번호·이름·`settings N`), `dump`(`ui` 결과 글), `tap`(`press` id·글자, tap/hold/스와이프), `shot`(PNG, 800 px 폭). 기기는 도구 인자 `device`, 없으면 `$I30_DEVICE`, 없으면 연결된 하나. Mobile MCP와 달리 기기 쪽 서버가 없어 4.2·7.0·8.1에서 그대로 된다.

```sh
claude mcp add i30 -e I30_DEVICE=192.168.x.x:5555 -- python D:/Utility/i30-pd-dashboard/scripts/i30mcp.py
```
