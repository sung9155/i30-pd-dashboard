# 데이터 엔진 · 화면 원칙 (이 레포를 고칠 때 지킬 것)

사람이든 에이전트든 **코드를 고치기 전에 이 문서를 읽고 따른다.** 원칙을 바꾸려면 owner 승인을 먼저 받고 **이 문서부터** 고친 뒤 코드를 고친다.
설계 상세와 단계별 이력은 [ARCH_SPLIT.md](ARCH_SPLIT.md)에 있다. 기준: `beta` 2026-12-05, OBD 요청 규칙(2-2)은 2026-12-23.

각 원칙: **규칙** · 왜(근거) · 어기면 · 확인.

## 목차
1. [데이터 흐름](#1-데이터-흐름)
2. [데이터 속도](#2-데이터-속도)
3. [그리기](#3-그리기)
4. [순정 우선](#4-순정-우선)
5. [정식 · test](#5-정식--test)
6. [검증](#6-검증)
7. [로그 계약](#7-로그-계약)

---

## 1. 데이터 흐름

```
수집(VehicleDataClient.hold 한 곳) → Telemetry
  → CarEngine.tick (car-engine 스레드: 스냅샷·판정만, 불변 CarState 발행)
  → VehicleDash.engineMain (메인: 기록·소리·누적·정비·출력 학습)
  → 화면(PitRenderer·FloatPanel·게이지): CarEngine.state만 읽고 그림
```

**1-1. 수집 시작·중지는 `VehicleDataClient.hold(who, on)` 한 곳.** 화면 수명(View attach 등)에 묶지 않는다.
- 왜: TBT·GPS가 View attach에 묶여 플로팅에선 안 돌았다(ARCH_SPLIT E7). 계기판↔플로팅이 client를 서로 넘기던 구조가 끊김을 만들었다.
- 어기면: 플로팅만 켠 상태·내 차 3D에서 값이 안 들어옴.
- 확인: 로그 `ENGINE start/stop`이 hold 주인 변화와 같이 나오는지.

**1-2. 판정은 `CarEngine.tick`(car-engine 스레드), 불변 `CarState`로만 내놓는다.** tick 안에서는 Telemetry 스냅샷과 판정 말고 아무것도 만지지 않는다.
- 왜: 12-03까지 `Telemetry.snapshot`(Sample 83개 할당)을 그리기·플로팅·정비가 따로 불러 초당 수천 개 할당 + hscan 해석 스레드와 잠금 다툼(E8).
- 어기면: GC 멈춤, 잠금 다툼, 스레드 경합 버그.
- 확인: `CarEngineTest`·`CarEngineThreadTest` PASS, `ENGINE tick_ms` 평균 1~2 ms대 유지.

**1-3. 기록·소리·누적은 메인 소유(`engineMain`, 상태 하나에 한 번).** 엔진 스레드에서 DriveStats·소리·prefs를 만지지 않는다. 스레드를 섞지 않는다.
- 왜: 4단계(12-03)에서 정한 경계. 화면도 같은 객체를 메인에서 읽는다.
- 어기면: 경합(기록 깨짐, 소리 두 번).
- 확인: 새 상태 필드는 `CarEngine.CarState`(final) 또는 메인 전용 필드에만.

**1-4. 화면 그리기(`draw`/`onDraw`/`FloatPanel`) 안에서 `Telemetry` 직접 읽기·판정·기록·소리 금지.** `CarEngine.state`만 읽는다. 바꿔야 하면 배열을 복사해서(Glide처럼).
- 왜: 제로백·택시 미터·변속음이 그리기 안에 있어서 계기판이 안 그려지면(플로팅만, 내 차 3D) 멈췄다(E1·E2·E5). 11-30 "대시보드를 한 번 켜야 소리가 난다"(E3).
- 어기면: 화면을 안 보면 기능이 멈추는 버그가 다시 생김.
- 확인: 리뷰 때 diff에서 렌더러 쪽 `DATA.`/`snapshot(`/`sample(`/`Records`/`ShiftBeep` 호출 검색.

**1-5. 새 기능의 계산은 엔진(tick) 또는 메인(engineMain) 쪽에. 화면이 안 보여도 돌아야 하는 것은 반드시 엔진 경로.** 화면은 결과만 그린다.
- 왜: 서킷 랩(12-03 `CircuitTrack`으로 이동)·택시 미터가 같은 버그였다.
- 확인: 호스트 시험에서 화면 없이 tick → 결과가 남는지(`CarEngineTest` 방식).

**1-6. 틱은 값 도착(hscan 덩어리) 때 + 대체 타이머. 화면은 `STALE_MS`(1 s)까지 마지막 상태를 그린다.** `CarEngine.Pace`: 도착 틱 사이 최소 30 ms(`MIN_GAP_MS`), 값이 없으면 0.9 s(`FALLBACK_MS`) 대체 틱.
- 왜: 50 ms 타이머는 81 ms 데이터에 대해 틱 20/s 중 12번만 새 값이고, 값→화면 평균 ~25 ms 지연(12-05 검토).
- 어기면: 대체 틱이 STALE_MS를 넘으면 화면이 직접 읽기 경로로 떨어짐.
- 확인: `ENGINE ... ticks=` 분당 ≈ 1000~1190(시동 중, 12-09 실측), 엔진 꺼짐 때 ≈ 67. hscan 덩어리(≈ 740/분)보다 많은 건 한 덩어리가 소켓 두 번에 나뉘어 와 늦은 조각도 틱하기 때문(추정). 간격이 좁아 부드러운 쪽을 택해 그대로 둠(owner 12-10, `MIN_GAP_MS` 30 유지).

## 2. 데이터 속도

**2-1. hscan은 초당 12.3회(81 ms)가 상한. 틱·그리기 주기를 줄여 "빠르게" 만들려 하지 말 것.**
- 왜: 마이컴이 CAN을 모아 한 덩어리로 넘긴다. 12-05 실측 신호 0 수신 741회/분. 앱이 바꿀 수 없음.
- 어기면: 새 값 없이 CPU만 씀.
- 부드러움이 필요하면 바늘·막대만 보간(3-6).
- 확인: 1분 진단 줄 `0:N` 증가 ≈ 740/분.

**2-2. OBD는 응답 대기가 상한. 간격(`ObdSchedule.GAP_MS`) 단축·요청 수 증가 금지. 빠르게 할 건 우선순위로.**
- 왜: 한 번에 하나씩 묻고 답을 기다려 실제 2~3 req/s(예산 10 req/s). 마이컴 채널은 블루링크·진단과 공유. HUD·다그 등 진단기와 충돌(12-03 7F 오인).
- 하는 법: 게이지 값(0x43 부하, 01A4 클러치)은 `FIRST_MS` 우선, 휘발유에서 불필요한 것은 `petrolEvery`로 늦춤(12-05).
- **시동(ACC) 뒤 12초는 아무것도 묻지 않는다**(owner 12-23, `ObdSchedule.AccHold.WAIT_MS` 한 곳). ACC가 꺼져 있을 때도.
  - 왜: 시동을 켠 직후에 물으면 마이컴이 그 요청을 외부 진단기로 보고, 헤드유닛이 다시 켜질 때까지 우리 요청에 답을 하나도 넘겨주지 않는다. 기록의 시동 117번에서 ACC 켬 +6.6초까지 물은 것은 모두 막혔고 +7.4초부터는 모두 정상. 요청 길이와는 상관없고, 막힌 뒤에는 다시 등록해도 앱을 다시 켜도 풀리지 않는다.
  - 문은 하나(`ObdLive.held`): 요청을 보내는 두 곳(`ObdLive.askRaw`·`DtcReader.ask`)이 보내기 바로 앞에서 본다. 새로 묻는 길을 만들면 이 둘 중 하나를 지나게 한다. 시동 상황(껐다 켬·먼저 깬 시동·진단기·원격 시동)을 가짜 마이컴으로 재생하는 `tests/test_obd_start.py`가 지킨다.
  - 켠 시각은 순정 ACC 방송으로 안다. 수신기는 앱이 뜨자마자(`BootReceiver`) 붙이고, 방송을 못 본 채 이미 켜져 있으면: 시동으로 켜진 부팅(순정 `getMicomBootMode` 1)은 늦어도 부팅 35초에 켜진 것으로 본다(`BOOT_ON_MS`, 기록의 방송은 부팅 18~34초). 90초에 시작하는 플로팅은 안 기다리고, 화면이 뜨자마자 계기판을 열면 부팅 47초까지 기다린다. 문 열림·원격으로 먼저 깬 부팅이나 모를 때는 처음 본 때부터 12초.
  - 숨은 값 `obd_acc_wait`(초, 기본 12)로 차에서 바꿔 본다([TEST_SHORTCUTS](TEST_SHORTCUTS.md)).
- 보이는 칸 먼저(12-20, 플로팅·재시동 12-23): 화면이 바뀌거나(앱 첫 화면 포함) 묻기를 시작하거나(부팅 뒤 플로팅) 시동을 다시 켜면 그 순간 '—'인 느린 표시 값(유온 E001·촉매 3C·외기 46·연료 2F·MIL 01·타이어 C00B, 디젤은 DPF 값)을 한 번만 `FIRST_MS` 값 바로 뒤로(`ObdSchedule.show`·`missing`). 주기·요청 수는 그대로, 쉬는 중·지원 안 함은 안 당김. 호스트 흉내(휘발유 시동): 유온 13.1 → 2.0초, 외기 13.3 → 2.2초, 연료 14.0 → 2.9초(`ObdScheduleTest`).
- 한 번도 답이 없던 값은 3회 실패 뒤 60초, 그다음 2분마다(`ObdSchedule.restMs`, 상한 `RETRY_MAX_MS`) 다시 묻고, 첫 응답에 원래 주기로 돌아온다. 아예 끄지 않는다(HUD·다그를 뽑으면 다시 보여야 함, owner 12-06). 답하던 값은 3초~1분 재시도 그대로.
- ECU가 "지원 안 함"으로 거절한 값(NRC 11·12·31, 한 번도 답 없음, 다른 진단기 안 들림, 연속 4회 = 3회+1분 뒤 1회)은 그 시동(앱 실행) 동안 더 묻지 않는다. 파일에 저장하지 않고 다음 시동에 다시 확인. 무응답·21·78은 위 재시도 그대로. status에 `unsupported 31`(owner 12-06). 예외(owner 12-23): 유온 `E001`·클러치 `01A4`·타이어 온도 `C00B`는 거절돼도 끄지 않고 2분마다 다시 묻는다(원격 시동 직후처럼 한동안 거절하는 때가 있음).
- 남의 진단기(HUD·다그·스캐너)가 엔진에 묻는 것이 들려도 우리도 그대로 묻는다. **3번 연속 답이 없을 때만 10초 쉬고**, 그 뒤 `01 00` 하나로 다시 확인한다(`ObdSchedule.shared`, owner 12-23). 엔진을 독점하는 진단기 옆에서는 10초에 한 번만 묻는 셈이고 진단기가 받는 답을 같이 쓴다. 급가속 때 몰아 묻기(burst)는 진단기가 들리는 동안 하지 않는다.
  - 우리 요청이 진단기의 여러 조각 답을 끊을 수 있나(12-23 확인): 모두 같은 주소(7E0·7E8)를 써서 엔진은 누가 물었는지 모르지만, 규격(ISO 15765-2)에서 보내는 중인 답은 새 한 프레임 요청으로 끊기지 않는다. 우리가 엔진에 계속 묻던 때의 기록에서도 진단기의 80바이트 답이 온전히 들어왔다. 남의 답은 다 온 뒤에야 보이므로 때를 골라 피할 수는 없다. 그래서 독점하는 진단기 옆에서는 한 프레임짜리 하나만 드물게 보낸다.
- **ECU 번호**(정비 → 상태, owner 12-28)는 i30 PD와 시험 차종에서(`CarModel.ids`, owner 12-29: PD 실차에서 읽힌 뒤 이 기능만 엶. 고장코드 등은 그대로 `asks`), 사용자가 [지금 조회]를 눌렀을 때만, 정차 중에, 고장코드와 같은 길(`DtcReader.session`·`ask`)로 항목마다 한 번. 묻는 것은 `EcuId.ITEMS` 표(OBD `09 00/04/06/0A`, UDS `22 F1xx`)뿐: 새 항목은 출처를 적고 넣고, 번호를 훑지 않는다. 차대번호(`09 02`·`F190`)와 일련번호(`F18C`)는 넣지 않는다. 거부·무응답은 다시 묻지 않고, 3번 이어 답이 없으면 그 ECU는 그만, `7F xx 78`은 요청 하나에 합쳐 15초까지. 순정·맵핑 판정은 하지 않는다. 시험 차종은 `시험`을 붙이고, 속도 신호가 없으면 묻지 않고(`EcuId.refuse`), 수동일 수 있으면 변속기를 묻지 않는다(`CarSense.tcu`).
- **OBD로 읽기**(설정 → 진단, owner 12-31, `ObdOnly`)는 차 값이 안 오는 표준형 내비(`CarModel.silent`)에서만 보이고 처음 값은 끔. 끈 상태면 요청도 수신 등록도 없다. 묻는 것은 엔진(`7E0`)의 OBD-II 서비스 01뿐: 지원 목록 `01 00/20/40` 다음에 목록에 있는 `ObdOnly.PIDS`만. 같은 길(`askRaw`), 같은 간격, 같은 12초 문. 답이 없으면 10초 · 30초 · 1분 · 2분 · 5분 뒤 `01 00` 하나로 다시 묻고 그 시동에는 멈춘다. ACC가 꺼지거나 화면이 꺼지면 묻지 않는다. 한 번 온 속도가 끊기면 정차로 보지 않는다(`ObdOnly.unsure`). 다른 차에서는 아무것도 바뀌지 않는다. `tests/test_obd_start.py`(ObdOnlyTests).
- 안 쓰는 번호를 훑는 탐색 요청(19개)은 평소에 보내지 않는다. `TEST obd probe`로 한 번만(owner 12-23).
- 새 OBD 항목은 **예산 안에서**: 느린 주기(≥5 s)로 넣고, 넣은 만큼 다른 것을 늦춘다. `ObdScheduleTest` 예산 시험 통과.
- 예외(owner 12-11 승인): `22 01A5`(축마다 물린 단 = 대기 단 실제 값)는 차의 파워트레인 화면·플로팅 대기 단/클러치 슬립 칸이 보이거나(`ObdSchedule.wantGears`, 그리면 3초 유지) 폰이 앞에서 파워트레인 화면을 보는 동안(폰 명령 `{"cmd":"gears","on":..}`, 바뀔 때만, 연결이 끊기면 자동 해제) `01A4` 응답 바로 뒤에 1초마다, 아니면 60초 그대로. 물린 단 값은 2.5초 지나면 버리고(폰에는 null) 축 회전수 추정으로. 보일 때만 TCU 요청 초당 +1(총 예산 10 req/s 안, `ObdScheduleTest`).
- 확인: `| obd` 항목별 `ok/sent` 5분 차이로 실제 주기, `OBD 15 requests unanswered: listener ...` 줄 0.

**2-3. 값이 끊기면 '—'. hscan 빠른 신호는 2.5초(`Telemetry.FAST_STALE_MS`), 나머지는 60초(`Telemetry.STALE_MS`)(owner 12-12).**
- 빠른 신호(`Telemetry.FAST`): 회전수·차속·기어·페달·브레이크(압력·스위치)·G·조향(각·속도·토크)·요레이트·변속 레버·출력·토크·부스트·엔진 부하·스로틀·연료 소모·점화 시기. hscan으로 81 ms마다 오는 주행 값만. 냉각수·외기온·문·등·OBD 값은 느리게 바뀌거나 느리게 와서 60초 그대로.
- 왜: 시동 켠 채 마이컴 hscan만 멈추면 마지막 속도·RPM이 1분 동안 '정상 값'으로 보였다(12-12 밤샘 점검). 2.5초 = 덩어리 30개, 엔진 스레드가 굶는 막힘(3-9)보다 길다.
- 판단도 같은 `Sample.valid`를 본다: 과속 차임·변속음·다운시프트·주행 통계는 '—'면 멈춘다(변속음·통계는 원래 0.5~1초 나이 검사도 함). 그래프·기록(`History`)은 받은 값만 쌓으니 끊긴 동안 빈칸.
- 어기면: 신호가 끊겼는데 화면·소리가 옛 값으로 계속 판단.
- 확인: `CarEngineTest` "hscan 끊김" 시험(3초 뒤 차속·RPM 무효, 차임·변속음 안 울림), 실차는 `| hscan` 끊김 때 화면 '—'.

**2-4. '—'의 이유와 값 나이는 같은 기준(`Sample.valid`·`Sample.age(스냅샷 시각)`)으로만 보인다(owner 12-19).** 요청 주기는 그대로.
- '—' 이유(`CarEngine.why`, 틱에서 판단 → `CarState.why`): 이번 시동에 받은 차속이 2.5초 끊김 = `hscan 끊김`, OBD 요청이 `SILENT_MAX` 연속 무응답(`ObdSchedule.deadAt`) = `OBD 응답 없음`. **상단 바·폰 연결 칩에는 띄우지 않는다**(owner 12-19 "생각보다 자주 남"). 차는 메인(`engineMain`)이 바뀔 때마다 `WhyLog`에 한 줄(시각·이유·길이, 최근 5개, 메모리만) → 설정 → 진단 → `연결 상태`(지금 · 최근 끊김). 폰은 상태 줄 `"why"`와 자기 연결 끊김을 `WhyLog`에 → 설정 → 연결 · 주행 기록(`차 값:` 줄과 끊김 줄).
- 느린 값 나이(`Telemetry.old`): 느린 값(60초, OBD·냉각수 등)은 30초(`OLD_MS`)부터 숫자 칸(클래식·레이스·F1·레트로)의 글자를 한 단계 흐리게(MUTED, 레트로는 어두운 호박색), 60초에 '—'. 빠른 값은 흐림 없이 2.5초에 '—'.
- 확인: `CarEngineTest`(이유·나이)·`WhyLogTest`·`NaviChipTest`(칩에 없음), K88 `launch` 뒤 `hscan cut` → `WHY hscan` 줄 · `settings 11` · `tap DIAG_LINK` · `rows`(기록 줄), 출발 끝나고 30초(냉각수 흐림).

## 3. 그리기

**3-1. 프레임 주기 = `pace(most) = max(33, min(most, drawCost / FRAME_SHARE))`, `FRAME_SHARE = 0.25`. 올리지 않는다.**
- 왜: 메인 스레드 CPU는 순정 CarPlay·내비와 나눠 쓴다. system_server GC 막힘 + 계기판 CPU 49 %에서 eglSwapBuffers ANR(실차 로그 2026-12-04).
- 어기면: CarPlay·내비 렉, ANR.
- 확인: `status draw avg X max Y ms over N frames` — N/5가 fps.
- 위 간격이 화면 주기(기기가 알려 주는 값, 차 60.35 Hz)의 정수배(2배 이상, −0.6~+1 ms, 100 ms까지)면 그 vsync에 맞춰 그린다(`VsyncPace`, 12-22). 간격 공식은 그대로이고 33·50·100 ms 화면에서 타이머가 1~3 ms 늦어 한 주기씩 밀리던 것만 없앤다. 배수가 아닌 간격(비용으로 정해진 34~49 ms, 에코 40 ms)은 타이머 그대로: 올리면 덜 그리고 내리면 25 %를 넘는다. 실차 A/B `/sdcard/i30pd_novsync`(줄 끝 `steps`).
- `drawCost`는 화면 자체 비용만: 새 화면 첫 프레임·진입 연출 프레임·정적 층 굽기(`PitRenderer.baked`)는 넣지 않는다(12-18, 넣으면 화면 바꾼 뒤 한동안 주기가 느려짐). 진입 연출(`PageCeremony`)·처음 열 때 쓸기(`drawIntro`)는 설정 → 화면 옵션 → 화면 전환 효과(`screen_fx`, 기본 끔)로 켠다. 폰 앱도 같은 코드(`PitRenderer.enter`·`drawIntro`)를 쓰고 폰 설정 → 화면 · 밤 → 폰 화면 전환 효과(`phone_screen_fx`, 차 값과 따로)로 끈다. 폰은 진입 연출 동안만 차 화면을 매 프레임 다시 녹화하고(평소 새 값·100 ms), 연출·첫 프레임은 `sdframes` 평균에서 뺀다(12-18).

**3-2. fps는 그리기 비용을 줄여서 올린다.** 레이스 26 ms → 15 fps, 클래식 28 ms → 14 fps(12-05 실측 중앙값). 그리기가 반이 되면 같은 규칙에서 fps가 두 배.

**3-3. 안 움직이는 부분은 비트맵 한 장(정적 캐시).** 예: `PitRenderer.drawStill`(레이스·클래식·전체 조망·게이지·퍼포먼스·기록·쇼·엔진·워프), `PowerBand`, FloatPanel STAT/DYN 층.
- 키(테마·색·프로필·칸·크기·글꼴)가 바뀌면 다시 굽고, `trim()`에서 버린다.
- 왜: 레이스는 프레임당 ~250 호출 중 반이 안 바뀜.
- 어기면: 키 빠짐 → 테마 바꿔도 옛 그림, trim 빠짐 → 메모리 누수.
- 플로팅 `실제 크기로 보기`(12-29)도 지도 한 장 + 창 한 장: 끌 때는 창 그림만 옮긴다. 자리의 저장 키와 화면 밖 막기는 `FloatPlace` 한 곳(진짜 창 FloatService와 같이 씀), 따로 만들지 않는다.
- 확인: 미리보기 전후 PNG 동일(6-2), `/sdcard/i30pd_nostill`로 실차 A/B.
- 구운 층은 저장해 두고 다음에 열 때 읽는다(차만, `ThumbDisk.load·save`, `ClusterKit.stored·store`, 12-26): 앱 캐시 `faces/설치-모습/`에 화면마다 파일 하나(압축, 13화면 약 0.5 MB), 6모습까지, 앱을 새로 깔면 지운다. 화면을 여는 그 프레임에 자기 것만 읽고, 앱 시작·부팅 때 미리 읽거나 굽지 않는다(4-1). 저장본이 없으면 전처럼 그 프레임에 다 굽는다: 덜 그린 화면은 나오지 않는다.
- 저장본 열쇠 = `lookKey`(폴더) + 화면 자기 열쇠. **열쇠에 `identityHashCode`처럼 실행마다 다른 값을 넣지 않는다.** 최고값·다이노 곡선처럼 이번 실행의 것이 든 층, 굽는 함수가 움직이는 부분의 자리까지 셈하는 화면(아날로그)은 저장하지 않는다. 확인: `FaceDiskTest`(모든 설정을 바꿔 가며 저장본 = 새로 그린 것).

**3-4. 그리기 중 할당 금지, 비트맵은 재사용(`canvasBitmap`·`Crossfade`처럼 크기 바뀔 때만 새로).**
- 왜: 4.2 Dalvik GC가 프레임을 멈춤. 12-04 할당 3.7 MB/분.
- 확인: logcat `GC_FOR_ALLOC` 계기판 pid 빈도, `dalvikvm` freed/분 전후.

**3-5. 화면 목록 미리보기는 프레임당 하나(`thumbBudget = 1`).** 미리보기 하나가 화면 하나를 통째로 그린다. 만드는 동안은 33 ms 뒤 다음 프레임(12-26, 전엔 100 ms), 300 ms 넘은 프레임 뒤에는 그만큼 쉰다(`afterFrame`). 목록에 손가락이 닿아 있으면 만들지 않는다(owner 12-27. `ListTimer.held`: 마지막 움직임 뒤 2초, 떼면 0.3초까지. 줄을 끄는 동안도. 목록은 관성 스크롤이 없음). 저장본 읽기는 계속한다.
- 그린 미리보기는 저장해 두고 다시 쓴다(`ThumbDisk`, 차·폰 공용, owner 12-24): 앱 캐시 `thumbs/설치-모습/`에 화면마다 RGB 565 파일 하나(약 6 KB, 한 모습 약 230 KB). 차는 6모습(ECO·NORMAL·SPORT × 낮·밤), 폰은 3모습까지, 먼저 만든 것부터 지우고 앱을 새로 깔면 전부 지운다. 한 번 쓴 파일은 열쇠가 바뀔 때만 다시 쓴다.
- 열쇠 = 그림을 바꾸는 모든 것. 모든 화면이 따르는 것은 `PitRenderer.lookKey`(테마·모드 색·차 색·번호판·언어·글꼴·낮밤·단위·RPM 표시 단위·차종·레드라인·변속 목표·토크 농담), 화면 하나만 따르는 것은 `screenKey`(고른 모습·탭·칸·에코·람다·음악·다이노·하늘·전체 조망 배치). **정지 화면의 모습을 바꾸는 설정을 새로 만들면 둘 중 하나와 `ThumbKeyTest`에 넣는다**(동기화되는 설정은 안 넣으면 시험이 멈춘다).
- 미리보기에는 차 값을 쓰지 않는다: `Example`의 정해진 값·시각으로 `PitRenderer.picture`가 따로 그린다. 새 화면이 공용 저장소(기록·주행 합계·GPS…)를 직접 읽으면 `Example.on()`일 때 예시로 답하게 한다. NEW 표시는 넣지 않는다.
- 파일은 `thumb-disk` 스레드에서만, 목록이 열릴 때부터 읽는다(부팅·앱 시작 때 읽거나 미리 그리지 않음, 4-1). 임시 파일에 쓴 뒤 이름을 바꾸고, 크기·합이 안 맞으면 버리고 새로 그린다. 저장본을 읽는 일은 프레임당 하나에 들지 않는다(첫 프레임에 모두 맡김). 미리보기를 처음 만들 때는 얼굴도 1/4 크기로 굽는다(`ClusterKit.q`, 12-26). 12-24 K88 앱 새로 켠 뒤 첫 목록: 중앙 3956 → 189 ms, 가장 느림 4213 → 239 ms. 확인: `LIST previews shown N ms … made M … files read R`.
- 테마 칸 미리보기 셋은 저장하지 않는다(앱 켜고 한 번, 셋뿐). 플로팅 설정의 그림은 고른 모양 하나를 예시 값으로 바로 그려 저장할 것이 없다.
- 에코의 길·차 그림(픽셀 계산, 4.2에서 몇 초)은 차에서 그리기가 굽지 않는다: `EcoCluster.ready()`가 `eco-road` 스레드에 맡기고, 그동안 목록의 에코 칸은 비워 두고 다음 미리보기로 넘어가며 에코 화면은 민무늬 길. 설정 동기화(`restyle`)로는 버리지 않고 안 보일 때(`trim`)만 버린다(12-21 앱 8초 멈춤). 만든 그림은 앱 캐시 `eco/`에 두고(3.7 MB, 차만) 다음부터는 읽기만 한다: 설치·글꼴·차 색이 같고 합이 맞을 때만, 아니면 지우고 새로 만든다. 확인: `EcoPreviewTest`.
- 카오디오(41)의 앞판도 같은 방식이다: `CarAudioCluster.ready()`가 데크·표시·조명·낮밤·언어가 바뀔 때만 `car-audio-panel` 스레드에 한 장 맡기고, 끝날 때까지 전 앞판을 그린다. 처음이라 앞판이 없으면 아무것도 그리지 않고 `VehicleDash.hold`가 바로 전 화면을 덮어 둔다(상단 바는 바로 바뀜, 8초까지): 손잡이·버튼 없는 판은 보이지 않는다(12-26). 화면을 떠나면 `release()`로 놓는다. 음량(`VehicleVolume`, `car-audio-volume` 스레드)은 이 화면이 보일 때만 읽고, 손가락이 노브·−/+를 움직일 때만 한 단계씩 보낸다. `SettingsLayout.VOLUME_KNOB`을 끄면 노브 없는 배치로 나오고 서비스를 부르지 않는다(실차 확인 전에는 정식에서 false). N앰프(12-29)도 같은 `VehicleVolume`과 같은 조건이다: 클래식 모양은 옛 감도 막대 자리, 나머지 다섯 모양은 `− VOL n +` 칸(`AmpFaces.VOL`), 10 px에 한 단계(`KnobDrag.slide`). 음량이 없으면(꺼짐 · 서비스 없음 · 폰) 전 배치 그대로다. 막대 높이(감도)는 막대 · 파형을 위아래로 끈다. 소리 읽기는 세 음악 화면 모두 25 ms마다(`AmpCapture.DECK_MS`)이고, 화면은 `pace(50)`이라 33~50 ms마다 그려 늘 25 ms 안쪽의 새 값을 쓴다.
- 카세트(20)의 새 데크(`DeckFace`)도 같다: `CassetteCluster.ready()`가 데크·바늘·낮밤·건반·부스트 눈금이 바뀔 때만 `cassette-deck` 스레드에 맡기고(앞판·덮개·꺼진 칸·눌린 건반), 끝날 때까지 전 데크를 그린다. 덮개가 움직이는 동안만 `drawBitmapMesh` 한 번(6×10칸)이고 테이프 그림은 교체마다 한 장. 기본 데크가 아니면 기본 데크의 그림은 놓는다. 안 보이면 `trim()`. 폰은 늘 기본 데크.
- 카세트의 블루투스 곡은 한 곡에 한 번만 움직인다(`CassetteCluster.decide`): 순정 AVRCP 앨범명(`MediaControl.bluetoothAlbum`, 카세트가 보일 때 곡마다 한 번, `MediaReceiver`의 자기 스레드) → 폰 앱 앨범명 → 표지, 5.5초까지 아무것도 없으면 뒤집기. 앨범명은 같은 출처끼리만 비교하고, AVRCP 앨범명은 화면 · 폰에 쓰는 `album`에 넣지 않는다. 다른 소스는 그대로. 확인: `CassetteBtTest` · `test_bt_album.py`.
- 카세트의 테이프 소리(`TapeSound`)는 모든 소리 가운데 맨 뒤다: 자기 길은 버튼 소리와 함께 쓰는 카세트 전용 섞기 통로(`EngineAudioRoute.prepareCassette`, 음악이 작아지지 않음)이고 알림(변속·과속·DPF)이 오면 소리를 끊고 통로를 닫은 뒤 알림이 나며, 통로를 못 열면 알림 통로로 돌아가지 않고 그 소리만 건너뛴다. 엔진음에 섞는 길(`EngineSound`·`SoundLink`)에서는 빈 자리에만 들어가고 뒤에 온 알림이 갈아 낀다. 순정 음성(안내·통화)은 카세트가 보이고 설정이 켜진 동안만 듣고(`SoundYield`), 듣지 못하면 내지 않는다. 확인은 소리 없이: `test_tape_sound.py`·`test_engine_mix.py`.
- 폰 ☷ 페이지 목록 미리보기도 같다(`Board.makeThumb`, owner 12-10): 보이는 칸만, 프레임당 하나, 손가락이 닿아 있거나 관성 스크롤 중이면 안 만듦, 미리보기 px로 바로 녹화(`thumbK`, 큰 화면을 그려 줄이지 않음), 네온 드라이브는 자기 스레드(`neonThumb`), `ThumbCache`(페이지 키·화면 크기, `lookKey`가 바뀌면 비움, 3 MB) + 위의 `ThumbDisk`. 목록이 열려 있으면 차 값이 와도 다시 그리지 않는다(목록 변화·1초 틱만).

**3-6. 플로팅은 바뀔 때만 다시 그린다.** 예외는 글라이드·색 전환 중(`GLIDE_FRAME_MS` 30 ms). 틱 50 ms(vsync 맞춤).
- 왜: 매 vsync 그리기는 초당 ~50장, 틱 간격이 130 ms로 늘어남(FloatService 주석). 12-05 평균 17 fps는 의도된 값, 값이 안 바뀌면 0 fps가 정상.
- 확인: `FLOAT fps= redraw= gap_ms=` — gap_ms 100 넘는 줄 비율이 늘면 안 됨.

**3-7. 보간(`Glide`)은 바늘·막대에만, 숫자는 원값.** `Glide.rpm`, `Glide.bars`/`Glide.bar`(속도·페달·부스트).
- 왜: 보간값을 숫자로 쓰면 실제로 없던 값이 보인다. fps가 12 근처인 무거운 화면은 이득 없음.
- 확인: `GlideTest`.

**3-8. 색 전환(테마·주야간)은 `Crossfade` 한 곳.** 화면마다 따로 페이드를 만들지 않는다. `/sdcard/i30pd_nofade`로 끔.
- 주행 모드 따라가기(모드 테마, owner 12-11)는 `Theme.show`(고른 테마 `Theme.chosen` 위에 보이는 테마)로만 바꾼다. 매 프레임 `modeLook`이 정하고 `Crossfade.look`이 알아채 페이드. 고른 테마를 저장하거나 설정 표시할 때는 `chosen()`.
- 음악 화면 색(앨범 아트, owner 12-10)은 `AlbumColor` 한 곳: 아트마다 한 번 32×32로 색을 뽑아 기억하고, 곡이 바뀌면 0.7초 동안 두 색만 보간(비트맵 없음). 음악 화면·플로팅 가사·폰이 같이 쓴다. 재생 바·키·패널(옅게)에만 쓰고 가사 글씨는 흰색 계열(지금 줄 = 크기·굵기, 앞뒤 = MUTED·DIM, 플로팅은 색감의 잉크)으로 둔다(owner 12-10).
- 음악 화면 배경(owner 12-12)은 곡마다 한 번: 흐린 앨범 아트(96×52에서 블러 → 800×428)·색 덩어리 2개(제자리)·정사각 아트(둥근 모서리)·칸 7개(반투명 둥근 면, 테두리 없음 = 디자인 B)를 불투명 한 장(`MusicCluster.Still`, 비트맵 두 칸 = 지금 곡·지난 곡)에 구워 두고, 프레임은 그 한 장을 1:1로 붙인 뒤 글자·재생 바·RPM 막대만 그림. 같은 그림이 새 Bitmap으로 다시 오면(URI 소스) 다시 굽지 않음. 테마·음악 화면 색·언어·B 낮밤(`Look.key`)이 바뀌어도 다시 구움(키).
- 음악 화면 모양(owner 12-19): 디자인 B 토큰(`Look`) 그대로 — 면은 따뜻한 회색(`MusicCluster.fill` = `Look.S2`) 위에 앨범 색 물들임, 숫자는 가는 글꼴, 이름은 보통 굵기, 재생 키·설정 창 고르기는 알약(재생/일시정지 = 강조색). 배치·기능은 그대로.
- 음악 화면 아래 칸(owner 12-12 3차): 속도·기어(크게) · RPM 막대 · 부스트·유온·냉각수·흡기. 값은 가사처럼 흰색, 라벨·단위·구분선·막대는 앨범 색. 라벨·구분선·막대 바탕은 위 한 장에, 프레임은 값과 막대 채움만. 값은 엔진이 이미 받는 것(hscan, 유온은 5초 22 E001)이라 요청을 늘리지 않음.
- 음악 화면은 값이 올 때만 바뀌게(owner 12-12 2차 "너무 끊기네"): 가사 노래방 채우기·떠다니는 색 덩어리 없음, 가사는 줄 단위로만. 차는 평소 5장/s, 곡 바뀜 크로스페이드·제목 밀려 들어옴 동안만 `pace(50)`(`PitRenderer.musicMoving`), 폰도 그때만 매 프레임(`Board` 2048). 차 연동 효과(RPM·페달 따라 아트 테두리 빛, 변속 빨간 깜빡임)는 실차에서 끊겨 뺌(owner 12-12 3차), 설정·폰 동기화 항목도 없음.
- 음악 화면 설정(owner 12-12 3차): 가사 칸 오른쪽 위 톱니(한 장에 구움) → 가사 칸 위에 창. 가사 싱크는 곡마다(`LyricSync`, 키 = 가수·제목·길이 초, 0.5초 단위·길게 누르면 0.15초마다, 시간 가사만, 최근 100곡), 가사 글씨(1·1.25·1.5·1.8배, 설정 화면에서 옮김). 저장은 pit_vehicle_ui `lyric_sync`(문자열 하나)·`lyric_size`, 폰과는 설정 동기화 경로(`CarOutlet.SYNC`·`RemoteEdits`). 창이 닫혀 있으면 더 그리는 것 없음, 플로팅 가사도 같은 싱크(`Snapshot.lyricMs`).
- 가사 싱크는 두 가지(owner 12-30): `모든 곡`(`lyric_sync_all`, ms 정수, ±30초, 기본 0) + `이 곡`(`lyric_sync`). 더하는 곳은 `LyricSync.get(Snapshot)` 한 곳(→ `Snapshot.lyricMs`)이라 모든 가사 화면이 같다. 서로의 저장 값은 건드리지 않고, 폰은 바꾼 키만 보낸다(`MusicCluster.takeEdited`). 차 설정 줄에 `lyric_sync_all`이 없으면 예전 차 앱: 폰의 `모든 곡`은 흐리게, 값은 0. 창 제목 자리에는 지금 가사 한 줄(세로 폰은 창 위에 가사가 보여 제목 그대로).
- 가사 전체 화면(owner 12-24, "곡 한 줄"): 톱니 왼쪽 ⛶ ↔ 같은 자리 줄이기 버튼. 위 한 줄(작은 표지·제목·가수, 진행 줄) 아래(y 118부터)는 전부 가사 — 지난 줄 하나(한 줄로 줄임)·지금 줄·앞으로 나올 줄. 길안내 띠·알림 띠는 곡 줄만 덮고 가사는 안 가린다(`MusicFullTest`). 싱크·글씨·색은 음악 화면 설정 그대로, 켜짐은 기기마다 따로(`music_full`, `CarOutlet.SYNC`에 넣지 않음), 기본 꺼짐. 배경은 같은 `Still` 한 장(차), 폰은 자기 화면비(`Pages.full`·`PitRenderer.musicShape`)로 흐린 배경만 1/4 크기로 굽고 표지·버튼은 선명하게 매번 그림.
- 폰 세로 음악(owner 12-24, "가사 먼저"): 조각 없이 한 장(`MusicCluster.page`, `Board.dash`의 `mf`). 위 작은 표지·곡, 가운데 가사, 차 값 한 칸, 재생 줄, 맨 아래 ⛶ ◀◀ ▶ ▶▶ 톱니(누르는 곳 48 dp 이상, 페이지 점 위). 가사 없으면 표지 → 곡 이름 순으로 키움(카드 추가 없음). 전체 화면도 ⛶·톱니가 같은 자리, 사이는 재생 줄. 늦게 온 가사는 0.35초 한 번에 바뀌고, 다음 곡 가사를 찾는 2.5초는 가사 배치 유지. 연결 끊김은 재생 줄 위. 차·폰 가로는 그대로.
- 폰 계기판 화면의 빈 곳(owner 12-24)은 이 순서로 채운다: ① 그 화면을 키운다(원은 정원, 비율 그대로, 글자도 함께) ② 남으면 같은 요소를 폰 모양에 맞게 다시 놓는다 ③ 둘 다 안 될 때만 뜻이 맞는 카드. 배치는 `Pages.placed` 한 곳(보드와 시험이 같이 씀). `SecondDisplayFillTest`가 모든 화면·모습을 16:9~21:9·태블릿 가로·세로에 놓아 빈 띠·채우기 카드·잘린 글자·작은 글자·늘린 그림을 본다. 폰 글자는 팔 뻗은 거리에서 읽히게 10 dp(대문자 약 1.2 mm), 숫자 옆 단위는 8 dp보다 작지 않다(`NumText.LEAST_DP`·`UNIT_DP`, owner 12-26). 예외와 이유는 시험의 `SMALL` 목록에만.
- 확인: `CrossfadeTest`, `AlbumColorTest`, `MusicLookTest`, `MusicFullTest`, `MusicPortraitTest`.

**3-9. 무거운 그리기 뒤엔 다음 프레임을 미룬다(`CarEngine.afterFrame`, 300 ms 초과 시).** 막힘 때 eglSwapBuffers에 프레임이 쌓이지 않게.

**3-10. 계기판도 새 값이 올 때 그린다(owner 12-20 speed_draw).** 값만 보이는 화면(`VehicleDash.VALUES_ONLY`)은 `CarState.seq`가 그대로면 다음 틱을 건너뛰고, 엔진이 새 값을 내면(`engineMain` → `dataWake`) 바로 그린다. 바늘 보간(`Glide.anyMoving`)·색 전환·변속 신호·진입 연출·끌기·알림 띠 동안과 화면이 스스로 시간을 셀 때(`clockRuns`: 랩 타이머, 기록 측정 중, 출력·토크 기록 중)는 매 틱, 그 밖에도 500 ms마다 한 장(시계·깜빡임).
- 왜: 정차·엔진 꺼짐에 같은 그림을 초당 십여 장 다시 그림. 주기(3-1)·요청 주기는 그대로.
- 어기면: 애니메이션 화면이 멈춘 듯 보임 → 그런 화면은 목록에 넣지 않는다.
- 확인: `/sdcard/i30pd_alwaysdraw`로 실차 A/B, `status draw ... over N frames` N과 끊김.

**3-11. 메모리를 쓰는(할당하는) 배경 스레드는 배경 그룹(nice 10 이상)에 두지 않고 nice 5로 둔다(owner 2026-12-30).** `Process.setThreadPriority(5)`를 쓴다. `THREAD_PRIORITY_BACKGROUND`와 `Thread.MIN_PRIORITY`는 배경 그룹이다. 미리 만들기·저장(`screen-warm`·`eco-road`·`last-shot`)은 부팅 90초(`BootQuiet`) 안에는 시작을 미룬다.
- 왜: 배경 그룹은 바쁠 때 CPU를 약 5 %만 받는다. 4.2에서는 메모리 정리가 그 스레드를 기다리느라 앱 전체가 몇 초 선다.
- 예외: `synth-bake`(`SynthRig`, 네이티브 계산만 해서 메모리 정리가 기다리지 않음) · 부팅 양보(4-1: `BootReceiver`·`HscanDataClient`·`FloatService`, 러시가 끝나면 되돌림). 부팅 양보는 이번에 바꾸지 않았고, 새 멈춤 기록을 본 뒤 owner가 정한다. 멈춤 감시(`vn-stall-watch`)는 예외가 아니라 nice 5다.
- 확인: `StallWatchTest`가 `shared/src`·`apps/dashboard/src`에서 예외 파일 말고 배경 그룹으로 보내는 줄을 찾으면 실패(부팅 90초와 내 앱은 보지 않음). 멈춤 기록의 `threads:` 줄 끝 `bg group: …`.

## 4. 순정 우선

**4-1. 부팅 때 순정 CarPlay(Dipo)보다 앞서지 않는다.** 부팅 수신기 우선순위 올리기 금지, 무거운 시작은 `BootQuiet`·FloatService 부팅 러시 뒤로. 엔진 스레드도 첫 hold 때(러시 뒤) 만든다.
- 러시가 끝나면 메인 스레드뿐 아니라 그래픽 드라이버 스레드도 보통 우선순위로 되돌린다(`FloatService.rushOver`, 플로팅 `settle`·계기판 `onResume`). 드라이버가 만든 스레드는 만든 쪽의 우선순위를 물려받아, 러시 때 첫 창을 그리면 주행 내내 배경(CPU 5 %)에 남았다(12-24).
- 예외는 hscan 받기 하나(owner 12-23, `VehicleDataClient.early`): 플로팅이 뜨면(우리 차 부팅 약 38초) 회전수·속도·냉각수는 90초를 기다리지 않고 바로 연결한다. 해석 스레드는 배경 우선순위, 창은 그대로 1초에 한 번, OBD·엔진 틱·GPS·소리는 90초 뒤 그대로. 순정 CarPlay·블루투스 시작이 늦어지면 되돌린다. 숨은 값 `boot_hscan`(기본 `true`)으로 켬/끔을 차에서 비교한다.
- 계기판을 열 때(부팅 아님)만: 설정 파일·번역표 미리 읽기(`VehicleDash.startWarm`), 엔진 시작 중 첫 화면에 필요 없는 것(폰 업데이트 결과·폰 설정·곡 줄·내비 목적지·음원팩·단속 카메라·터널 수신기)은 첫 프레임 뒤(`afterFirstFrame`, 최대 3초). 값 받기(hold)·GPS·ACC·출구는 그대로 바로(speed_start 12-20).
- 왜: owner 결정(11-30). 12-04·12-05 부팅 로그에서 Dipo가 계기판보다 먼저 = 정상.
- 확인: `BootOrderTest`, 실차 부팅 로그 수신기 pid 순서.

**4-2. 주행 중 금지: 화면 전환·설정 조작·재부팅·큰 dumpsys(batteryinfo 등).** 차속은 계기판 OBD 차속으로만 판단(내비 logcat `speed(0)`은 믿지 않음). 설치(adb install)는 주행 중 허용, 설치 뒤 계기판 화면은 띄우지 않고 플로팅만 다시 켬.
- 왜: 11-30 큰 dumpsys로 system_server 14초 멈춤 → 순정 BT 튕김. 11-30 내비 speed(0) 믿고 주행 중 화면 전환 사고.
- 앱 코드도 같다: 주기 작업에서 `dumpsys`·system_server 무거운 호출을 하지 않는다.
- 시험용 바로가기([TEST_SHORTCUTS.md](TEST_SHORTCUTS.md), adb만)의 화면 전환·설정·탭(`screen`·`settings`·`press`·`touch`·`rows`·`tap`·`prefs load`·`lang`)은 차속과 상관없이 받는다(owner 12-21 승인: 시험 중 조작은 owner가 정함). 차속 > 0이면 가짜 값과 끊김 흉내만 거절하고 로그를 남긴다. 가짜 값은 실제 hscan이 오는 동안에도 거절. 끊김 흉내(`hscan cut`·`bt cut`)는 받은 뒤 버리거나 연결만 닫고 요청 주기는 그대로, 최대 60초 뒤 저절로 풀림. 설정 줄 누르기(`tap`)는 좌표 계산 대신 줄의 자리를 받아 `onTouchEvent`를 그대로 탄다.

**4-3. 순정 시스템 앱 수정은 일반 사용자 배포에 넣지 않는다. 예외는 순정 내비 패치 하나: 정식에서도 허용(owner 12-10 결정).** 다른 것(SystemUI·메뉴 APK 등)은 그대로 owner 차 직접 적용·test 전용 도구로만.
- 내비 패치 조건(하나라도 빠지면 정식에 넣지 않음): ① [패치 설치]는 경고 창(목적·되는 것 → 바꾸는 것·주의·되돌리기) + 빨간 버튼 3초 누르기로만 ② 설치 전 내비 데이터 백업, 실패하면 설치 안 함 ③ `/system`은 그대로, `/data/app` 업데이트로만 설치 ④ [원래대로]로 되돌림(내비 데이터 유지) ⑤ 내비·펌웨어 업데이트 전 [원래대로] 안내(설정 → 내비 줄·경고 창). ⑥ [패치 설치]는 i30 PD에서만(owner 12-25, `CarModel.asks`): 시험 차종(AD·JS)은 막고, AD는 이미 깔린 것의 [원래대로]만 된다.
- 왜: 정식 v1.30.0부터 내비 칸이 보이고, 패치는 차의 파일로 차에서 만들어 현대 코드를 배포하지 않는다. 조건은 실수로 깔거나 되돌릴 수 없게 되는 것을 막는 최소한.
- 확인: `VehicleDash.naviInstallAsk`(3초), `NaviPatchService.install`(백업 실패 → 예외), 미리보기 `9_settings_navi*`.

**4-4. 차 값을 브로드캐스트로 돌리지 않는다.** system_server 힙에 남는다(system_server 힙 비대 사례). 외부 출구는 `CarOutlet`(로컬 소켓, 기본 꺼짐).

**4-5. 카메라는 순정 후방 화면이 먼저다(후방 보기).** 카메라를 여는 조건은 `RearGate` 한 곳에서만 정하고(`MOVING` = 주행 중에도, 12-28 owner 켬), 모르는 신호는 막는다(속도 · 레버가 끊기면 닫힘). 수동의 클러치로는 닫지 않는다(12-29 owner). R로 닫힌 창만 P·N에서 다시 연다(`RearBack`: 순정의 `REVERSE_OFF` 뒤, P·N 0.5초, D면 끝). 이때도 여는 조건은 `RearGate`다. 전체 화면(`RearBox.full`)은 순정처럼 화면을 다 채우고, 버튼 `작게`·`×`만 눌린다. 닫힐 때까지의 모든 길은 `RearPip.free`로 끝난다. 닫은 뒤 1초 안에 카메라가 돌아오지 않으면 `RearWait`가 정한다: 후진·순정 카메라 신호가 있거나 그것을 읽지 못하면 바로 앱을 끝내고(카메라 서비스가 카메라를 거둬 감), 아니면 40 ms마다 물으며 10초까지 기다린다(owner 12-31). 순정 서비스에 묻는 것은 따로 난 스레드라 답이 없어도 이 판단은 멈추지 않는다. 카메라가 돌아오기 전에는 다시 열지 않는다(`RearPip.busy`). 끝내기 전에 까닭을, 창이 뜬 채 앱이 사라졌으면 다음 시작 때 그 사실을 오류 기록에 남긴다(`RearMark`). 닫혀 있을 때는 스레드·타이머·서비스 물음이 없다. ☆·MODE 버튼도 같은 문으로만 연다: `RearKey`는 누름의 뜻(열기·닫기·보던 화면으로)과 짧은 기다림만 정하고 여는 조건은 갖지 않는다. 영상이 끊긴 그림이면(`RearSignal`, 기준값은 거기 한 곳) 정차 중에는 작은 글, 주행 중에는 창을 숨긴다(alpha .01: 그려야 그림이 계속 들어옴, 터치는 뒤로). 카메라는 그대로 열려 있고 그림이 돌아오면 다시 보인다. 48×32 사본을 초당 2.5번까지(그림이 멀쩡하고 20 km/h 미만이면 1번), 읽는 데 걸린 시간의 50배를 쉬고 읽는다. 확인: `RearGateTest`·`RearWaitTest`·`RearBackTest`·`RearLeverTest`·`RearKeyTest`·`RearSignalTest`, K88에서 `pgs.isReverseStatus`·`onGearStatus`·`onRVMViewStatusChanged`.

**4-6. 차량 신호 통로를 열었으면 계속 읽고, 읽지 않을 거면 닫는다.**
- 왜: 순정 `hscand`는 받는 프로그램마다 차례로 보내고 끝날 때까지 기다린다. 한 프로그램이 읽기를 멈추면 다른 프로그램의 신호까지 끊긴다([HSCAN_DECODE.md](../i30pd_port/HSCAN_DECODE.md)).

## 5. 정식 · test

**5-1. 새 것은 `beta` → test 배포가 먼저.** 정식(`main`)엔 실차에서 검증된 것만. 예외는 owner가 명시적으로 허락할 때만(예: 12-04 서킷).
**5-2. 기능 끄기는 상수 스위치(`SettingsLayout.POWER_ON`·`NAVI_ON`·`ENGINE_SOUND`·`TRIAL_SOUNDS`·`SYNTHS`·`TRACK`·`VOLUME_KNOB`·`TAPE_SOUND`·`GEAR_VOICE`·`MAP_PACE`·`REAR_VIEW`·`CRUISE_LANE`·`OBD_ONLY`, 폰 `CarUpdateUi.SPEED_PROBE` 등)로.** 코드를 지우지 않고, 화면 번호·설정 저장 키를 유지한다(main은 끄고 beta는 켬, v1.27.0·v1.27.1). `SYNTHS`(로드·트랙 합성기, 정식은 v1.40.0부터 켬. 트랙만 끄기는 `TRACK`)와 `TRIAL_SOUNDS`(녹음·물리 모델·내 차 녹음·폰 엔진음, owner 12-24, 정식은 끔)는 build.py도 읽어 꺼져 있으면 음원과 .so를 APK에서 뺀다. 저장 값은 그대로 두고 정식에 있는 소리로 낸다(`TrialSoundsTest`). 예외: 카플레이 목적지 시험(`SettingsLayout.carplayTest`)은 버전 이름에 `test-`가 있을 때만 켜져, 정식에서 끌 것이 없다.
**5-3. 실차 A/B 스위치는 `/sdcard/i30pd_*` 파일 플래그로**(nostill·alwaysdraw·novsync·nofade·float_noglide·engine_rec·engine_out·nocam·noshot). 새 빌드 없이 비교하기 위해. 기본은 새 동작. 부팅·시동 직후에 읽는 것은 그때 `/sdcard`가 아직 안 붙어 있을 수 있어 앱 설정의 숨은 값으로(`obd_acc_wait`·`boot_hscan`, `TEST set …`).
**5-4. 버전을 올릴 때 [`docs/changes.txt`](changes.txt)에 그 버전의 업데이트 내역을 같이 쓴다**(owner 12-09). 차 test·정식은 `[car …]`, 폰 앱은 `[phone …]` 묶음을 맨 위에, 1~5줄 `한국어 | English` 짧은 명사구, 사용자가 보는 것만. 형식은 그 파일 머리말.
- 왜: 앱이 업데이트 뒤 한 번(차는 정차 때 계기판을 열 때, 폰은 첫 실행), 설정에서 최근 5개 버전을 이 파일로 보여 준다(APK 안 `assets/changes.txt`, 인터넷 없음).
- 어기면: `release.py stable`(맨 위가 그 버전이 아님) · `release.py test`(맨 위가 지금 `test`의 APK와 같음, 사용자에게 바뀐 게 없는 재빌드는 `--same-changes`) · `build.py seconddisplay`(맨 위가 매니페스트 versionName이 아님)가 빌드 전에 멈춘다.
- main에는 정식에 실제로 들어간 것만 `[car vX.Y.Z]` 한 묶음으로.
- 확인: `python scripts/changes.py`, `ChangesTest`.
**5-5. 새 화면·모습·설정 줄을 넣으면 [`NewMarks.TABLE`](../shared/src/com/veloster/vehicle/NewMarks.java) 맨 위에 한 줄을 더한다**(owner 12-24). 종류, 번호 둘, 처음 들어간 차 버전(`1224j`)과 폰 버전(`2.34`, 없으면 `null`).
- 왜: 업데이트한 사람에게만 그 자리(탭·☷·⚙·모습 점·설정 분류와 줄)에 NEW 표시가 한 번 붙는다. 처음 설치한 사람과 이미 그 버전을 쓰던 사람에게는 안 붙는다.
- 줄의 번호는 저장되므로 바꾸지 않는다. 20줄이 넘으면 맨 아래(가장 오래된 것)부터 뺀다. 사라지는 규칙은 `NewMarks` 머리말.
- 어기면: `NewMarksTest`가 빠진 화면·모습·줄 이름을 적고 실패한다. 시험 속 기준 숫자(`LOOKS`·`ROWS`)를 올려서 넘기지 않는다.
**5-6. 새 소스 파일의 첫 줄(스크립트는 `#!` 다음 줄)에 `SPDX-License-Identifier: GPL-3.0-only`를 주석으로 넣는다**(owner 2026-12-28).
- 이미 있는 파일에 한꺼번에 넣지 않는다. 다른 곳에서 가져온 파일은 그 파일의 저작권 표시와 라이선스를 그대로 두고 `NOTICE.md`에 적는다.
- 만들어지는 자료 파일은 예외다: `CircuitData` · `WindingData`는 ODbL 1.0, `modelpack/veloster/`는 CC BY-NC-SA 4.0.
**5-7. 올리는 순서와 소스 맞추기는 [RELEASE_ko.md](RELEASE_ko.md)를 따른다.** 올린 파일마다 같은 커밋의 태그와 링크가 있어야 한다.

## 6. 검증

| 바꾼 것 | 반드시 할 것 |
|---|---|
| 모든 코드 | `python scripts/test.py` 전부 PASS (CI도 beta·main push마다 돎) |
| 엔진 계산(틱·DriveStats·ShiftCoach·TripSummary·Telemetry 해석) | `DriveReplayTest`: 실차 hscan 구간(`tests/drive/*.hscb.gz`, `scripts/drive_cut.py`로 자름)을 화면 없이 재생한 결과가 `tests/drive/expected.txt`와 같아야 함. 일부러 바꾼 것이면 `DRIVE_UPDATE=1`로 다시 쓰고 커밋에 전후 줄을 남김 |
| 그리기 | `i30pd_port/app/preview/preview.sh`(·`power_preview.sh`·`bars_preview.sh`)로 **전후 PNG 비교**, 의도한 화면 외 차이 없음 |
| 성능 | 에뮬레이터에서 `status draw`·`FLOAT`·`ENGINE` 줄 수치 **전후**를 표로 |
| 실차 확인용 | 커밋·보고에 "실차에서 볼 로그 줄" 표를 남김(아래 7) |

## 7. 로그 계약

아래 줄은 실차 진단(파이 bglog·`carpi`·로그 요약 스크립트)의 근거다. **형식(키 이름·순서·단위)을 바꾸면 이 문서와 읽는 도구를 같은 커밋에서 고친다.** 새 키는 끝에 붙인다.

| 줄 (tag `VehicleDash`) | 어디서 | 보는 것 | 지금 기준(2026-12-05) |
|---|---|---|---|
| `status` 또는 1분 전체 진단 줄 `... draw avg X max Y ms over N frames (page P[, tab]) steps a/b/c/d/e/f[ audio D/M]` | VehicleDash 5 s | 화면별 그리기 ms, fps = N/5, `steps`(12-22) = 프레임 사이가 화면 주기 1·2·3·4·5·6 이상인 횟수, `audio`(12-26) = 카오디오 데크 0~5 / 표시 번호(`CarAudioFace`: 3 그물망, 9 파도, 12 시간 무늬), 줄을 쓴 순간의 것 | 가벼운 화면 28~29 fps, 레이스·클래식 14~16 |
| `FLOAT fps= ticks= redraw= draw_ms= tick_ms= gap_ms= ... scale=` | FloatService 1 s | 플로팅 fps·다시 그림 비율, `scale` = 실제로 그린 배율 가로/세로 % (12-09, 크기와 별개, 100이 예전과 같음, 12-28부터 1 % 단위·두 값) | 평균 17 fps, draw 8~12 ms |
| `ENGINE tick_ms=avg/max ticks= main_ms=avg/max runs= errors=a/b sounds=x/y/z` | VehicleDash 1분 | 엔진 비용·오류·소리 횟수 | tick 평균 0.7~2.4 ms, 최대 ≤460 ms, errors 0/0 |
| `ENGINE start/stop`, `ENGINE outlet ...`, `ENGINE input log ...` | engine() | hold·출구·입력 기록 | — |
| `SOUND <what>: gear G, V km/h, ...` | 소리 울릴 때 | 변속음·다운시프트·차임·`dpf start`/`dpf end`·`gear voice P`(`R`·`N`·`D`·`M` 수동·`1`~`8` 수동 단수, 기어 음성) | — |
| `... \| dpf HH:mm:ss 0>1 soot G, HH:mm:ss rang start ...` (`\| obd` 앞, 디젤만, item 419) | 5 s status·1분 진단 줄 | DPF 재생 비트가 바뀐 때와 포집량, 알림을 울렸는지(`rang start`/`rang end`, 끔이면 `chime off`, 못 본 끝 `end unwatched`). 최근 8개, 앱 실행 동안 | 재생이 끝날 때 `1>0` 줄의 포집량 |
| `... \| obd <항목별 ok/sent [마지막 나쁜 답] [retry Ns]>` | 5 s status·1분 진단 줄 | OBD 실제 주기·무응답, `retry Ns` = 쉬는 중인 값과 다음 재시도까지 남은 초 | 0x43·01A4 ≈ 1 s |
| `... \| pair mil O/H fuel O/H` (obd 요약 맨 끝, 12-20) | 5 s status·1분 진단 줄 | OBD 값과 같은 신호일 수 있는 hscan 바이트 나란히: MIL = 01 01 A bit7 / EMS14(0x0a) b0 bit1(opendbc L_MIL), 연료 = 01 2F A / 슬롯 0x0f b5(정체 미확정). 기록으로 같다고 확인되기 전엔 화면은 OBD 그대로(`Telemetry.pair*`). -1 = 아직 없음 | 주행 기록에서 두 값이 늘 같은지(MIL 켜짐 포함) |
| `LINK state bin on` (폰, tag `SecondDisplay`, 12-20) | 폰 MainActivity.linkLoop | 차가 주행값을 바뀐 값만 바이너리로 보내기 시작(연결 때 폰 `{"cmd":"sbin","on":1}`, `StateBin`). 연결마다 첫 프레임은 전체, 폰은 차의 JSON 줄로 되살려 기록·재생 그대로. 옛 차는 명령을 무시하고 JSON | 연결마다 1번 |
| `TABLE <차종>: match\|differs\|unknown, N of M as expected, differs <자리:온/원래> , silent <자리>, unread <자리:길이>` | HscanDataClient 해독 스레드 (첫 데이터 10초 뒤, 그 뒤 1분, 타이머 없음, 12-28) | 고른 차종 표가 실제로 온 자리 · 길이와 맞는지. 값은 없음, 진단 기록에만 쓰고 화면 · 차종 선택에는 안 씀 | 표가 맞으면 `match`, `differs -` |
| `HSCAN <차종>: <상태>, connected\|<연결 오류>\|closed, N reads B B, blocks N bad N dropped N, values N, ign on\|off\|unknown, stock speed Nx max M, <ro.product.device>` | HscanDataClient 읽기 스레드(타이머 없음, 12-31) | 값이 어디까지 왔는지. 상태: `not connected` 연결 안 됨 · `nothing came` 마이컴이 안 보냄 · `came, no whole block` 짧은 메시지만 · `blocks, all dropped` 모양이 달라 통째로 버림 · `blocks, no slot of the table` 표가 안 맞음 · `values, not let in` 시동 꺼짐으로 봄 · `values` 정상. 개수만 있고 차의 값은 없음(순정 차속 이벤트의 횟수와 최댓값만) | 값이 오기 시작할 때 1줄. 값이 안 오는 동안만 20초마다 |
| `OBD 15 requests unanswered: listener ...` | ObdLive | 마이컴 무응답 | 0이어야 함 |
| `OBD acc <상태>: paused` / `OBD acc 0: ask in N s[ (on since boot)]`, obd 요약 끝 ` \| acc hold A` | ObdLive (`ObdSchedule.AccHold`) | ACC 꺼진 동안과 켠 뒤 12초(2-2, 12-23) 묻지 않음. `on since boot` = 시동으로 켜진 부팅(보통 `ask in 0 s`) | ACC가 바뀔 때마다 1번 |
| `OBD first ask N.N s after acc on\|boot: <번호> answered\|none` | ObdLive | 시동 뒤 첫 요청이 몇 초에 나갔고 답이 왔는지 | 시동마다 1번, N ≥ 12(boot는 90 안팎), `answered` |
| `OBD micom status 2F: <hex>, acc A[, asking]` / `OBD replies back after N s` | ObdLive | 마이컴이 외부 진단기로 봤다는 상태 패킷(시동 직후에 물었을 때만 나옴, 뒤로 답이 끊김) · 무응답이 풀리면 몇 초 만인지 | 0이어야 함 |
| `... \| obd ... \| listen[ A/S]` | 5 s status·1분 진단 줄 | 남의 진단기가 엔진에 묻는 중. S = 그동안 우리가 엔진에 보낸 요청, A = 답 | 진단기를 꽂았을 때만 |
| `Float: first value N.N s after boot (window M.M s, boot_hscan on\|off)` | FloatService | 플로팅 창이 뜬 때와 첫 회전수가 보인 때(부팅 뒤 초). 줄이 찍힌 시각 − N = 부팅 시각 | 부팅마다 1번 |
| `FLOAT hidden: My Apps in front` / `FLOAT: My Apps gone without a word` | FloatService | 내 앱이 앞에 있어 플로팅을 내림(소리는 그대로) / 내 앱이 꺼졌는데 알림이 없어 1초 확인으로 다시 띄움 | 내 앱을 열 때 1번 / 정상이면 0 |
| `OPEN at start: in N s (boot\|acc on)` → `OPEN at start: opened\|left alone, <이유>, N.N s after boot` | BootReceiver | `시동 때 계기판 열기`(기본 꺼짐)의 알람과 결과. 판정은 `OpenAtStart`, 못 읽은 순정 값은 `<질문> not read` | 켰을 때만 시동마다 한 쌍. 계기판을 먼저 열면 둘째 줄 없음 |
| `graphics threads back from the boot rush: N` | FloatService.rushOver | 부팅 양보 때 만들어진 그래픽 드라이버 스레드 N개를 보통 우선순위로 되돌림(4-1, 12-24) | 부팅 뒤 1번까지, 이미 보통이면 없음 |
| `FLOAT long press: My Apps` | FloatService | 플로팅을 0.7초 이상 누르고 뗌 → 내 앱 화면 열림(계기판이 내 앱을 여는 유일한 길). 정차 중 2초를 채우면 크기 편집이 되고 이 줄은 없음(12-28) | 누를 때만 |
| `FLOAT edit on` / `FLOAT edit off` | FloatService | 정차 중 2초 눌러 크기 편집 시작 / 끝(5초 조작 없음 · 출발 · 차속 모름 · 후방 카메라 · 두 손가락 · 터치 취소). 손잡이 8개: 모서리 = 비율 그대로, 변 = 가로나 세로만(`FloatResize`). 가로·세로가 다르면 이 창만 늘려 그림(`FloatPanel.outX/outY`, layer는 실제 픽셀 크기) | 편집할 때만, `on`마다 `off` 1번(창이 내려가면 `off` 없음) |
| `REAR opened, camera +N ms` / `REAR first frame +N ms` → `REAR released +N ms: <이유>[ (stock T, now T)]` · `REAR not opened: <이유>` · `REAR size: picture WxH, shown WxH of WxH` | RearPip | 후방 보기(기본 꺼짐). N = 닫으라는 신호부터 카메라가 풀릴 때까지, 놓은 뒤에 적음. `stock` = 순정 서비스가 적은 후진 시각 | `opened`마다 `released` 1번, N < 1000 |
| `REAR camera not back after N ms, waiting: <이유>, N km/h D` → `REAR released …` 또는 `REAR camera not back, ending the app: <이유> N ms, by <까닭>` | RearPip.guard | 카메라가 1초 넘게 안 돌아옴. 까닭 = 후진 · 순정 카메라 · 신호 못 읽음, `limit`(10초), `guard`(감시 스레드가 멈춤), `crash`. 끝낼 때는 오류 기록에도 `RearEnd:<이유>:<ms>:<까닭>`과 `vn-rear`가 멈춘 자리 | 안 나오는 것이 정상 |
| `REAR the app was gone with the window up, opened <ms>` | RearPip.lookBack | 다음 시작 때 한 번: 같은 부팅 · 같은 설치에서 창을 닫지 못하고 앱이 사라짐. 오류 기록 `RearGone:…` | 안 나오는 것이 정상 |
| `REAR hidden, …, began A-B km/h` / `REAR shown again, …` | RearPip.look | 주행 중 영상이 끊겨 창을 숨김 / 다시 보임, 그때 속도와 단. A-B = 그림이 바뀐 것을 처음 본 때와 그 바로 앞 확인의 속도 | 바뀔 때만 |
| `REAR again: opens, … +N ms` / `REAR again: no, <이유>, …` | RearPip | R로 닫힌 뒤의 기다림이 끝남. N = 닫은 때부터 | R로 닫힐 때마다 1줄(앱이 끝나거나 직접 열면 없음), `opens` 뒤 `REAR opened` |
| `REAR key: open·dashboard first·close·close and back·ignored` → `REAR first frame +N ms, key +M ms` 또는 `REAR key refused +M ms: <이유>` | DashboardActivity.rearKey · RearPip · VehicleDash | ☆·MODE → 후방 카메라. M = '내 앱'이 누름을 받은 때부터 | 누름마다 `REAR key` 1줄, `open`·`dashboard first` 뒤 10초 안에 결과 한 줄 |
| `REAR picture ok\|none\|not read, luma L sd S spread P even E% rgb RRGGBB, N km/h D, look M ms` | RearPip.look | 후방 보기가 열려 있는 동안 5초마다, `ok`↔`none`이 바뀔 때 바로. L·S = 밝기 평균·편차, P = 색 채널의 가장 큰 차이(`SPREAD` 이하면 한 색), E = 가운데 밝기에 가까운 점의 비율, 색 = 평균, M = 그사이 가장 오래 걸린 확인. `not read` = 사본을 못 읽음(판정 안 함). `REAR opened·size·first frame·released·not opened·picture`는 시각과 함께 내비 저장공간 `i30dashboard/rear_view.log`(256 KB, 넘으면 `rear_view.1.log`)에도 남는다(시험 기록 지우기로 지움) | 열려 있을 때만, M < 8 |
| `REAR camera not back, ending the app: <이유> N ms` | RearPip.guard | 카메라가 1초 안에 안 풀리거나 여는 데 3초를 넘어 앱을 스스로 끝냄(카메라 서비스가 거두어 감) | 0이어야 함 |
| `... \| tcu 01A5: <hex> \| tcu 01A6: <hex> \| tcu 01A7: <hex> \| tcu 01A9: <hex>` (obd 요약 맨 끝) | 5 s status·1분 진단 줄 | 변속기 `22 01A5`·`01A6`·`01A7`·`01A9` 마지막 응답 전체(우리 요청이든 진단기 것이든). 01A9 = DCT 클러치 잔량 원시값 2바이트(12-22 확정, `100 − 바이트 × 100 ÷ 108`) | 01A7 30 s, 01A5 60 s, 01A6·01A9 300 s마다 갱신 |
| `BTOUT connected <주소> in N ms, carplay on\|off\|unknown` / `BTOUT <이유> (after N ms), retry in S s, carplay ...` / `BTOUT carplay on\|off: next try within 5 s` · 폰(tag `SecondDisplay`) `CAR LINK <시각> [xN] <결과>, carplay ...` | CarBtOut (`LinkRetry`) | 폰 연결 시도와 그때 카플레이가 켜져 있었는지(12-24). 순정 `DiPOManager.getDiPOConnectStatus()`(4 = 켜짐)를 연결 스레드에서 시도할 때와 쉬는 동안 5초마다만 읽음, 연결 중에는 안 읽음, 못 읽으면 `unknown`. 카플레이가 켜지거나 끝나면 다음 시도를 5초 안으로 한 번(1분에 한 번까지), 그다음 다시 10·20·30초. 최근 결과 8개(주소·이름 없음)는 연결 때 폰으로 가서(`{"btlog":1,..}`) 문제 신고의 `차 연결 시도`에, 차 오류 기록의 `-- phone link --`에 들어감 | 시도마다 1번, 실차 확인 남음 |
| `NAVI out on: {"navi":1,..}` / `NAVI out off` | VehicleDash.naviOut (폰이 출구를 읽을 때) | 폰 HUD로 내비 안내 줄을 보내기 시작·끝(첫 줄 전체: 회전 `t`·거리 `m`·남은 `dk`/`min`·카메라 `lim`/`cam`) | 안내 시작·끝, 카메라 구간 들고 날 때 |
| `CAM first <제한> km/h camera\|section`, `CAM logcat: ...` | SpeedCamReader | 단속 카메라 첫 줄 수신·logcat 오류 | 단속 구간 지날 때 1번 |
| `Cassette BT: new tape\|side by album\|phone app album\|cover\|first cover\|nothing came after N ms, album not asked\|reading\|read\|none\|song changed\|no answer` | CassetteCluster.decide | 블루투스 곡이 바뀐 뒤 테이프 교체 · 뒤집기를 정한 근거와 걸린 시간, 순정 AVRCP 앨범명 읽기 결과(곡명 · 앨범명은 안 씀) | 카세트가 보일 때 블루투스 곡마다 1번 |
| `Media asked the stock apps for the track and its art` | MediaReceiver 등록·소스 바뀜·카세트 화면 진입 | 순정 앱에 곡·아트 다시 보내기 요청(방송은 sticky 아님) | 시작 때 1번 + 소스 바뀔 때마다 + 카세트 화면에 들어갈 때(곡 이름이 비면 1.5초 뒤 1번 더) |
| `NEWS seen <본 버전>, newest <맨 위 버전>, updated\|first install: N shown` | 업데이트 내역 판정(차: 정차 때 계기판 처음 열 때, 폰 앱 tag `SecondDisplay`: 시작) | 업데이트 뒤 한 번만 뜨는지 | 프로세스당 1번, 같은 버전 재설치·첫 설치는 0 shown |
| `GUIDE shown` / `GUIDE pictures N ms` / `GUIDE closed` / `GUIDE down: moving` | VehicleDash (`FirstGuide`) | 처음 쓰는 법: 뜸 · 그림 두 장 만든 시간(뜰 때와 낮/밤·테마가 바뀔 때 한 번) · 사용자가 닫음 · 출발해서 닫힘(다음에 세우고 열 때 다시) | 새 설치에 한 번, 설정에서 열 때 |
| `QR report shown, made in N ms` | VehicleDash.qrShow | QR 신고 창(설정 → 진단)이 뜸 · QR 만든 시간 | 누를 때만 |
| `Media mode 0x..` | MediaReceiver | 소스 모드 값(내 음악 0x37, 라디오 FM 0x2 · AM 0x4). 내 음악이 다른 값인 펌웨어는 이름 붙은 첫 내 음악 방송 바로 앞의 모르는 값으로 학습 | 내 음악 켰을 때 값 기록 |
| `Media art from the phone: N B, shown/kept` | VehicleDash engineMain | 폰이 찾아 보낸 앨범 아트(차 아트 캐시 artist+title, 300장·30 MB) | — |
| `Stock album art: <출처>, file\|content\|bytes, ok\|missing\|denied\|too big\|empty\|broken\|no memory, N B, phone asked\|kept one shown` | ArtworkLoader(디코드 스레드, 화면이 꺼졌으면 car-outlet-art) | 순정이 준 앨범 아트를 읽은 첫 결과(USB = USB 음악 앱이 저장한 `files/image`). `ok`가 아니면 그 곡은 "그림 없음"으로 폰에 요청(`MediaState.artRead`). 곡 제목·경로는 안 남김. USB인데 이 줄이 없으면 순정이 그림을 안 준 곡 | 곡마다 최대 1번 |
| `Media art for the phone: N B from kept/track/none in X ms` | car-outlet-art 스레드(CarOutlet.artSource → ArtworkLoader.forPhone) | 폰 artreq에 차 아트를 300 px JPEG로, 엔진 사운드 중엔 요청 2.5초 뒤(`ART_LATER_MS`, 12-26)(캐시 → 지금 곡 바이트·URI), 조각 2 KB·150 ms 간격·조각마다 artack, 상태 줄 사이에만 | 폰 `ART from the car N B` |
| `phone settings applied: [키들] [(no dashboard view)\|(app starts again)]` | RemoteEdits.Car.apply (engineMain) | 폰이 보낸 설정이 0 km/h에서 저장되고 플로팅·소리 값이 다시 읽힘. 플로팅 설정이면 다음 `FLOAT ... shape= n= size= ... scale=` 줄이 바뀜 | 폰에서 보낼 때마다 1번 |
| `Media lyrics from the phone: N lines\|N plain lines\|none, shown/kept` | VehicleDash engineMain | 폰이 LRCLIB에서 찾아 보낸 시간 맞춘 가사(차는 곡 40개를 메모리에만). `none` = 폰이 찾아봤는데 없음(`{"cmd":"nolyr"}`) → 가사 칸에 흐린 "가사 없음 · LRCLIB"(12-11), 찾는 중·인터넷 없음은 아무것도 안 옴. `plain lines` = 길이 맞는 시간 가사가 없어 시간 없는 일반 가사(곡 길이에 고르게 펼침, 가사 칸 위·아래 탭으로 한 줄씩, 12-11 owner) | 가사 없는 곡마다 연결당 1번 |
| `Media info from the phone: album true/false, year true/false, genre true/false, shown/kept` | VehicleDash engineMain | 폰이 iTunes 검색에서 받아 보낸 곡 정보(앨범·발매 연도·장르, 차는 곡 100개를 메모리에만). 순정 BT 앨범 이름이 있으면 그것이 먼저 | 곡 정보 없는 곡마다 연결당 1번 |
| `TRIP acc <상태>[ (driving)]` | VehicleDash.accWatch (순정 `ACTION_ACC_STATUS_CHANGED`, sticky 첫 값은 안 찍음) | ACC 상태 바뀜: 0 켬, 6 ACC 꺼짐(지연), 7 꺼지기 직전, 255 꺼짐. 6 뒤 3분 0초에 7, 6초 뒤 255(8~11월 기록 9회) | 시동 켜고 끌 때마다 1번 |
| `PEAKS went on, last read N s before` | VehicleDash engineMain (`PeakStore`, 12-25) | 앱이 주행 중 다시 시작돼 저장해 둔 최고값(출력·토크, 기록 화면의 이번 주행 최고 포함)을 이어 감. N = 마지막 값 뒤 지난 초(600까지). 새로 시작하면 줄 없음 | 다시 시작될 때만 |
| `TAXI resumed, off N s` / `TAXI new trip: off N min\|clock set back\|clock not set when kept` | VehicleDash engineMain (`TaxiKeep`, 12-27) | 내비가 다시 켜졌을 때 저장해 둔 택시 운행(파일 `taxi`: 운행 중 10초마다·상태가 바뀔 때·ACC 끌 때)을 이어 감(1시간 미만) 또는 버림. 시계가 저장 시각보다 이르면 2분까지 기다린 뒤 판단하고 그동안 달린 것은 뒤에 더함. 저장된 운행이 없으면 줄 없음 | 저장된 운행이 있던 시작마다 1번 |
| `TRIP end (acc off\|engine away): X km, N min, max V km/h, launches A, brakes B` | VehicleDash.tripEnd (engineMain·ACC) | 주행 요약이 만들어져 보관(최근 5개, prefs `trip_sum`)되고 폰으로 나감. 급가속 ≥ 10 km/h/s, 급제동 ≥ 11 km/h/s(1초 변화율, TripSummary) | 주행마다 1번(0.2 km 미만은 없음) |
| `DYNO ok gear G rpm A-B peak P PS @ R grade X iat T` / `DYNO miss <구간 짧음\|휠 스핀\|경사> gear G rpm A-B grade X` | VehicleDash.dynoTick (engineMain, powerTick 25 ms) | 휠 다이노 풀가속(페달 90 %↑ · 2초 · 1,500 rpm↑) 하나가 끝남: 결과 저장·폰 전송, 또는 측정 안 됨 이유 | 풀가속마다 1번 |
| `GRADE stop raw P % zero Z %` / `GRADE zero Z %` | VehicleDash.engineTick / 설정 단추 | 3.8초 넘게 멈췄을 때 종가속 센서만의 경사(영점 전)와 쓰는 영점 / 영점을 맞추거나 지움(0.00) | 정차마다, 1분에 1번까지 / 누를 때 |
| `FUEL refuel A%->B% L L odo KM` | VehicleDash.fuelTick (maintTick 250 ms) | 연료 잔량(01 2F, 30 s)이 15 %↑ 두 번 연속 올라 주유 기록 생김. 이 뒤 몇 주행의 점화 시기(0x0c)를 주유 전 탱크와 칸별 비교 | 주유마다 1번 |
| `WHY hscan\|obd\|none[ (was hscan\|obd, N s)]` | VehicleDash.engineMain | '—' 이유가 바뀜(`CarEngine.why`): 시작, 또는 끝과 그 길이. 설정 → 진단 → 연결 상태와 같은 기록(12-19) | 끊길 때마다 2줄 |
| 파일 `i30dashboard/scc_lane.log`(전 것 `scc_lane.1.log`, 하나 512 KB까지): `MM-dd HH:mm:ss.SSS scc=-\|off\|on lane=-\|wait\|lost?\|both\|assist \| mode fail stop take warn dec aeb \| sys toi flt warn dep fcw \| act req over still equip \| btn main lim \| brake \| turn` | CruiseLane → VehicleDash.cruiseLog (i30 PD만, logcat에는 없음) | 스마트 크루즈·차로의 원래 값(12-29). 바뀔 때만 한 줄, 2초마다 모아 씀. 속도·위치 없음. 줄 끝 ` \| off `은 해제 판단, ` \| snd `는 해제음, ` \| mark `(01-02)는 풀림 표시가 나오고 사라진 때: `lines`(양옆 선) · `off`(상단 바의 꺼짐) · `none`, 꺼짐이 사라진 까닭(`assist` 다시 작동, `stopped` 정차, `novalue` 신호 끊김, `switch?` 버튼, `option off`), 보던 화면. `sys` 5·6 = 한쪽만(미확인), `mode` 2 = 운전자 우선(미확인). 줄 끝 `\| off …` = 해제음 판정(LaneOff), `\| snd …` = 실제로 한 일(VehicleDash.laneLog): `set 소리 vol 음량, 버전[, N s without the engine]`(엔진 시작·설정 바뀜), `rung own track\|in the engine sound, yield M, dashboard\|behind\|no view`, `not rung: another chime\|view hidden\|shift sound\|track busy`, `option off`, `cut by a shift sound`, `own track: <실패>` | 주행 20분에 200~300줄 |
| 파일 `i30dashboard/media_pos.log`(전 것 `media_pos.1.log`, 하나 512 KB까지): `시각,t_ms,source,song,event,pos_ms,clock_ms,diff_ms,play,length_ms,lyric_ms,key` | MediaLog → VehicleDash.mediaLog (버전 이름에 `test-`가 있을 때만, logcat에는 없음) | 재생 위치가 얼마나 묵어서 오는지(12-31). 순정 방송마다 한 줄, 30초마다 모아 씀. 곡은 번호만(이름 · 가사 없음). `t_ms` = 받은 때의 `elapsedRealtime`, `clock` = 받기 바로 전까지 앱이 이어 돌리던 위치, `diff` = pos − clock. `event`: `pos` · `new`(새 곡) · `end`(새 곡이 왔을 때 앞 곡의 clock과 길이) · `state`(위치 없이 재생/멈춤만). `play` 1 재생 · 0 멈춤 · -1 모름, `lyric` = 모든 곡 + 이 곡, `key` = 카플레이 방송의 `update_key`(8 = 위치) | 끝까지 들은 곡의 `end`에서 length − clock ≈ 그 음원이 묵은 시간(곡 바뀜 알림의 지연 포함) |
| `DOWNS drive N, matched M, avg E rpm[, kept]` | VehicleDash.tripEnd (`TRIP end` 바로 뒤) | 이번 주행 다운시프트(LAST SHIFT의 REV) 횟수·±100 rpm 안·평균 오차. DCT의 REV는 기어 값이 바뀐 순간이 아니라 1.5초 안에 새 단 회전에 가장 가까이 간 값(기어 값이 먼저 바뀜, 12-19 0 % 원인). `kept` = 3회 이상이라 기록실 `다운시프트 맞춤`에 들어감(12-19 C3) | 주행마다 1번(다운시프트 있을 때) |
| `FIRST screen N X ms (cpu C), header H, still S` | VehicleDash.onDraw | 화면을 바꾼 첫 프레임의 그리기 시간, 그 CPU, 상단 바, 안 움직이는 층(굽거나 저장본 읽기, 3-3) | 화면을 바꿀 때마다 1번 |
| `LIST previews shown\|left N ms (main cpu C, finger H), made M in A ms (cpu B), K frames D ms (cpu E), longest F, files read R` | VehicleDash.listEnd | 설정 → 화면 목록을 연 첫 프레임부터 미리보기가 모두 보일 때(shown) 또는 그 전에 목록을 나갈 때(left)까지(3-5). A = 미리보기를 만든 프레임의 그리기 시간, B = 그 가운데 메인 스레드가 계산한 시간. A와 B가 비슷하면 계산, B가 훨씬 작으면 기다림(다른 프로세스·GC·디스크). N − D = 프레임 사이. H = 손가락 때문에 멈춘 시간, R = 이번 목록에서 읽은 파일(같은 모습이면 M 0) | 목록에 그릴 것이 있을 때마다 1번 |
| `SHOT read (day\|night)\|skipped (other settings or size)\|off (i30pd_noshot)\|none kept in N ms` / `SHOT shown\|skipped (now day\|night)\|late: <예외>` / `SHOT saved WxH screen S in D ms` / `SHOT none: settings\|screen S` / `SHOT no frame in 1.5 s: built anyway` / `LATER failed: <예외>` | VehicleDash.shotLoad (시작, 별도 스레드) · shotSave (onStop) | 마지막 화면(`LastShot`, 12-20): 멈출 때 그 화면을 값 없이('—'·시계 없음) RGB 565로 `files/last_shot`에 두고, 다음 시작 때 키(화면·동기화 설정·언어·빌드·낮밤)와 크기가 같으면(낮밤은 순정 화면 모드를 읽은 뒤 메인에서 첫 프레임과 같은 규칙으로 고름, `FloatPanel.nightAtStart`; 읽기를 400 ms까지 기다림) 창 배경으로 먼저 보인 뒤 계기판을 만든다. `D` = 멈출 때 메인에서 그린 시간. 첫 onResume은 창이 붙기 전이라 그림의 첫 프레임 리스너는 창이 붙을 때 단다(4.2는 붙기 전 OnDrawListener를 버림: 이슈 #14 그림만 남고 계기판 안 생김). 1.5초 안에 프레임이 없거나 그 전에 다시 resume되면 바로 만든다(`built anyway`, 0이 정상). 첫 프레임 뒤 늦은 시작 하나가 실패해도 나머지는 돈다(`LATER failed`, 0이 정상) | 시작·멈춤마다 1번, K88 D ≈ 50 ms, 실차 확인 남음 |
| `STALL main <ms> ms, kept` (tag `VNDiag`) | DiagnosticApplication 감시 스레드(2 s마다 메인에 묻기) | 메인 스레드가 6 s 넘게 응답 없음 → 멈춤 기록 1개(`files/diagnostics/car-<ms>.txt`, 메인 스택+자기 로그 15줄). 크래시도 같은 곳에 `앱 꺼짐` 기록. 최근 5개·30일, 폰 연결 때 `{"crash":1,..}` 한 줄로 넘김(오류 자동 첨부, 12-11) | 0이어야 함 |
| `Media PLAY\|RANDOM\|REPEAT N sent for mode=M` | MediaControl.av | 내 음악 버튼, USB · 내 음악의 랜덤 · 반복을 순정 앱에 방송함(PLAY 0 토글 1 재생 2 다음 3 이전, 나머지 1 켬 0 끔). 통화 중에는 안 보냄 | 결과는 순정 앱의 `repeat` 값으로 돌아옴 |
| `Radio tune sent: kHz` · `Radio presets not read: …` | MediaControl.tune · RadioPresets | 즐겨 듣는 방송 버튼으로 주파수 보냄(라디오가 켜져 있고 통화가 아닐 때만) · 순정 저장 방송을 못 읽음(버튼 숨김). 저장 방송은 라디오가 켜질 때와 라디오 방송이 올 때(10초에 한 번까지) 화면 밖에서 읽기만 함 | — |
| `NAVI dest route\|way\|search sent` | VehicleDash (NaviDest.sink, 폰 연결 읽기 스레드) | 폰 내비 목적지(`{"cmd":"dest",..}`, 원작 7c68a868)를 순정 내비 수신기 `com.mnsoft.navi/.message.NaviOpenAPIRecevier`에 방송함. 정차 중·수신기 있음·2.5초 간격·같은 id 한 번일 때만. 길 안내 시작 여부는 모름 | 폰에서 보낼 때마다 1번 |
| `TUNNEL seen S m ahead, length L m\|?` / `TUNNEL ahead S m, length L, V km/h: alert\|skip short\|skip defrost\|wait (slow)` / `TUNNEL enter src seg\|stock, V km/h[, alert\|skip ...][ (not alerted)]` / `TUNNEL exit after M m / T s, V km/h: alert\|skip (not alerted)\|skip defrost` / `TUNNEL exit, next tunnel S m: kept` / `TUNNEL lost ...` / `TUNNEL stock state true\|false` (한 줄에 `; `로 여럿) | VehicleDash.tunnelTick (engineMain) · tunnelWatch | **보류(꺼짐)**: `TunnelAlert.ENABLED=false`(owner 12-16, 헤드유닛이 공조를 못 바꿈)라 지금은 안 나옴. 터널 내기 알림(item 291): 앞 터널 거리·길이(내비 패치 v2 ADAS SEG), 진입·나옴, 알림을 띄웠는지·건너뛴 이유(200 m 미만·앞유리 성에·20 km/h 미만), 순정 내비 `tunnel.enter_state` 방송. 실제 터널과 맞는지 주행 뒤 대조 | 터널마다 2~4줄, 실차 미확인(12-16) |
| `BTUP begin N B[ (hub)]`(hub = 내 앱, 12-30) / `BTUP sums K blocks in T ms` / `BTUP got N B[ from F] in T ms = X KB/s, sent D B, copied C B` / `BTUP refused: <이유>` / 폰(tag `SecondDisplay`) `BTUP delta: base <sha 12자>, K blocks, send D B, copy C B, R runs, T ms` · `BTUP part done N B in T ms = X KB/s, ..., sent D B, copied C B` · `BTUP delta refused (<이유>): whole` | BtUpdate(차) · CarUpdate(폰) | 폰→차 업데이트: 바뀐 부분만(12-17, rsync 방식) 보낼 때 실제로 보낸 바이트(D)·차가 자기 APK에서 복사한 바이트(C)·걸린 시간. 통째로면 copied 0. 끊겼다 이어 보내면(from F) N·D·C·시간과 폰 `sent K KB from F`는 이번 연결 것만(12-18). `기준 파일 다름`·`sha256 다름`이면 폰이 바로 통째로 다시 보냄. 미리 보내기는 폰 줄 끝 ` (bg)`, 5초 줄 끝 ` bg`(누른 보내기와 같은 속도) · ` bg soft`(주행 중 실시간 화면: 창 4, 상태 줄 250 ms 늦으면 멈춤, 12-19). 차 재시작 직후 sums는 자기 APK 해시를 최대 20초 기다림. 차 상태 줄에 `"bin":1`이 있으면 조각은 바이너리(헤더 줄 `{"cmd":"up","a":"bin","o","n"[,"k":0]}` 뒤 n바이트, base64 없음, 12-20): 폰 done 줄 끝 ` (bin 16 KB x2)`(조각 크기 × 답 하나당 조각 수), 5초 줄 끝 ` bin`. 보내는 중 링크가 바뀌면 `연결 끊김`으로 바로 끝나고 `BTUP send: the link is back, on`(새 링크로 이어 보냄, 3번까지). 속도 측정 받기(12-21 실차 끊김): 폰 echo 4 KB·창 1에서 8개마다 +1(최대 4)·늦은 상태 줄에 반, 차는 폰 명령의 답을 명령 스레드에서 쓰지 않고 쓰기 스레드 큐로(2 KB 넘는 줄은 20 ms 간격, 주행값 줄 사이), 끊기면 폰 `BTUP probe cut at N, <단계>: <이유>` · 화면 `끊김 · ↑X ↓Y KB/s` | v1.34.2 → test-1217g 쌍: 보냄 2.4 MB · 복사 6.5 MB(통째 8.9 MB) |
| `USBAB now <값=…>` / `USBAB press <A/B> <on/off>` / `USBAB +N ms sent 0A 01` (65 0x · 0A 02) / `USBAB +N ms setSystem(5/6) = true/false` / `USBAB +N ms after <누른 것>: <값 이름> <전> -> <후>` (tag `VNCarPlayHub`) | 내 앱 USB 시험 화면(UsbAbPanel·UsbWatch, USB 디버깅 칸 길게) | USB 디버깅 A(Factory Test 줄)·B(setSystem) 실차 비교: 누른 뒤 `sys.usb.*`·`persist.sys.dipo.state`·android0·dwc 모듈이 몇 ms에 바뀌는지. 같은 줄이 `/sdcard/i30pd_usbab/usbab-*.txt`에도, 파이 쪽은 `carpi usbwatch`의 `USBWATCH +N ms <시각> usb[vid:pid] adb <상태>`. 순서·위험은 [USB_DEBUG_AB_ko.md](USB_DEBUG_AB_ko.md) | 시험 화면에서 누를 때만 |
| `Car audio volume: stream 0xS <이름> channel C type G/T volume group V, music\|not music: VOL —` / `Car audio volume: +1\|-1` / `Car audio volume: no service: <예외>` / `car audio panel: no memory` | MicomVolume·VehicleVolume(`car-audio-volume` 스레드)·CarAudioCluster | 카오디오 · N앰프 화면이 보일 때 지금 소리와 노브로 바꿔도 되는지, 손가락이 보낸 한 단계, 음량 서비스 없음(노브 없는 배치) | 소리가 바뀔 때 1번, 보낸 단계마다 1번, 서비스가 없어질 때 1번 |
| `Engine sound source: mode M (<이름>) session S -> route 5 (source's session)\|route 0 (front)` · `Engine sound on: route R stream S micom 0x.. ... [session S (source's)\|position 3 (firmware) 0x207 mode 3]` | EngineSound.run (소리 위치 자동, 1초마다 소스 확인) | 엔진 사운드가 어느 길로 나가는지(12-21, item 385): 소스가 안드로이드 메인 출력을 지나면(USB 9→11, USB 동영상 25→12, 내 음악 18→10, DMB 10→22, 안드로이드 오토 23→21) 그 세션으로 음악 스트림, 마이컴 명령 없음. 나머지(블루투스 14·라디오·카플레이·없음 -1)는 route 0(앞, 0x41). 소스가 바뀌면 두 줄이 다시 찍히고 새 트랙을 먼저 연 뒤 옛 트랙을 끊음 | 시작·소스 바뀔 때마다, 실차 확인 남음 |
| `Engine sound: open true\|false` · `Engine sound: closed, no rpm\|voices …` | EngineSound.run (route 0 · 전용 채널) | 마이컴 통로를 열고 놓음. 통로가 열려 있으면 음악이 작아지므로 양보 끔에서도 회전수(0 포함)·알림음·미리듣기가 있을 때만 연다. 회전수가 10초(`RPM_GONE_MS` + `SILENCE_CLOSE_MS`) 안 오면 놓고, 다시 오면 다음 블록에 연다(2027-01-02). `no rpm` = 양보 끔 | 여닫을 때마다, 실차 확인 남음 |
| `Engine sound: N ms of CPU per s of sound, rpm R, ..., ring write W ms[ old], ring late L ...` | EngineSound.run (소리 30초마다) | 소리 1초당 합성 CPU(N)와, 따로 잰 링에 쓰는 시간(W: 늦을 때 이어질 소리까지 같이 씀, 12-22). ` old` = 숨은 `engine_sound_late_old 1`(예전: 2초 전 소리). L = 링이 늦은 횟수 | 30초마다 1줄, 실차 W 확인 남음 |
| `ring late N …, since the last block A ms: ran R, waited for a CPU W, slept S; making it M ms (synth a, ring b, track c): ran, waited, slept` | EngineSound.run (링이 늦을 때) | 늦은 까닭(12-23), 뒤는 그 블록을 만든 시간(12-26): W가 크면 다른 일에 밀림, S가 크면 GC·잠금, R이 크면 합성 계산 | 늦을 때만, 실차 확인 남음 |
| `Engine synth: the head unit is out of CPU, 22.05 kHz` · `… has room again, N Hz` | EngineSound.run (합성기만) | 쉬는 CPU 4 % 밑 10초 = 절반 표본율, 1분 동안 15 % 위 = 되돌림(`CpuWatch`) | 바뀔 때만, 실차 확인 남음 |
| `Engine synth: a\|b at HZ Hz[ neon]` · `Engine synth: N % of a core at 44.1 kHz, down to 22.05` · `Engine synth: loops\|grains baked in N ms, <엔진>` · `Engine synth: no library, the old sounds play: …` | EngineSound.run · SynthRig | 소리 종류가 합성기일 때(12-23, [ENGINE_SYNTH_ko](ENGINE_SYNTH_ko.md)): 켤 때 표본율, 느려서 내려간 때, 루프 · 그레인을 다시 만든 시간, 라이브러리를 못 읽은 때 | 켤 때 · 바뀔 때만, 실차 확인 남음 |
| `Engine sound: played on N times in S s[ (old sound)], M ms in all, longest X ms, past the tail K, since on T, lead L[ auto], in the app\|:sound` | EngineSound.Clicks (기록 스레드) | 링이 늦어 이어지는 소리로 메운 횟수와 길이. K = 이어지는 소리(400 ms)보다 길어 무음이 섞인 횟수, T = 켠 뒤 합계 | 있을 때만 1분에 1줄 이하, 소리를 끌 때 남은 것 1줄. 비교 순서는 [ENGINE_SOUND_AB_ko.md](ENGINE_SOUND_AB_ko.md) |
| `TEST <명령 결과>` / `TEST refused <명령>: driving (V km/h)\|real car data coming` / `TEST screen N: off in the screen list` / `TEST state ...` / `TEST launch done: 0-60 X s, 0-100 Y s, 201 m Z s @ V km/h, 0-100 best B s` / `TEST row P KEY "name" = value` / `TEST tap KEY "name": before -> after` / `TEST bt back: linked N ms after the cut, M ms after the hold` / `TEST btup bench on N min (제품 / API, app 이름)` · `TEST refused btup bench: <이유>` / `TEST bright bench N min` · `TEST refused bright bench: <이유>` / `TEST hscan cut over` / `TEST hscan play done: N blocks in S s` / `TEST play k/n @S s: <명령>` · `TEST shot <이름>` · `TEST play done N steps` / `TEST prefs saved N values to <파일>` / `AUDIT <첫 줄> \| view WxH \| texts N, problems M` · `AUDIT off\|cut\|overlap "<글자>" [l,t r,b] …` · `AUDIT end` (tag `I30TEST`, 차·폰 같은 태그) | VehicleDash.test · 폰 MainActivity.test (adb 방송, DUMP 권한) | 시험용 바로가기 결과 한 줄씩. 실차에서 보이면 누가 adb로 보낸 것. `ui`는 `UI <id> "<글자>" [l,t r,b] <상태> <동작>` 줄 묶음(화면 설명, `Taps`). `TEST shot`·`AUDIT` 줄은 PC 도구 `scripts/i30t.py`가 읽음(형식 바꾸면 같이) | 시험 때만 |
