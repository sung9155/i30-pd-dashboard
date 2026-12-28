# 집 헤드유닛 (K88)

K88 태블릿을 차의 헤드유닛처럼 만드는 시험 환경. 순정 서비스가 하던 답을 대역(`scripts/k88/Head.java`) 하나가 대신하고, 우리 앱은 차에서와 같은 길로 묻고 듣는다.

## 쓰는 법

```sh
python scripts/k88head.py on            # 800x480, 소리 막음, 대역, 순정 홈
python scripts/k88head.py on --slow     # + 코어 2개, 낮은 클럭
python scripts/k88head.py do            # 상황 목록
python scripts/k88head.py do acc-on city guide
python scripts/k88head.py do car-js dash city   # 차종: car-pd car-ad car-js car-lffl car-adpe car-ig (신호표와 앱 차종 함께)
python scripts/k88head.py stock HKMC_AllMenuKR HKMC_Navi_ExSL   # 순정 앱 더
python scripts/k88head.py shot a.png
python scripts/k88head.py off           # 켜기 전 그대로
```

- `on`은 개발자 옵션 루트 권한을 "ADB만"으로 켜고 `off`가 끈다. 켠 뒤 맨 먼저 소리 장치를 막고, 막힌 것을 확인해야 순정 앱을 설치한다.
- 순정 앱을 설치하는 동안만 "USB를 통해 설치된 앱 확인"을 끈다(시각은 `state/verify.log`). **`on`과 `stock`을 도중에 강제로 끊지 않는다**: 설치 검사는 K88이 2분 안에 스스로 켜지만 나머지는 되돌아오지 않는다. 끊겼으면 바로 `off`.
- 내 앱은 `stock hub`로 같은 방법으로 설치한다. 빈 내비·카플레이 화면은 Play 프로텍트가 막으면 그대로 둔다(`on --ours`).
- `on`이 K88 잠금을 잡고 `off`가 푼다. 쓰고 나면 반드시 `off`.
- 앱의 `car` 시험 명령(docs/TEST_SHORTCUTS.md)과 `debug.i30pd.car`는 test 빌드이고 차가 아닌 기기일 때만 듣는다.

## 순정 앱이 뜨는 만큼

| 순정 앱 | K88에서 |
|---|---|
| 홈 `Launcher2` | 뜸. 음악 칸은 카플레이 연결까지 표시, 시계는 `--:--` |
| 전체 메뉴, 마이 메뉴, Apps/정보 | 뜸 |
| 내비 `HKMC_Navi_ExSL` | 앱은 앞에 뜨고 로딩에서 멈춤. 내비 본체와 지도 데이터가 없음 → 안내는 대역 |
| 카플레이 `HKMC_DiPO` | 켜지지만 아이폰이 없어 스스로 닫힘 → 연결·재생 상태는 대역 |
| BT 음악, USB 음악, iPod, 라디오, 팝업, BT 전화 | 시작하다 멈춤: 순정 framework의 화면 자원·전화 클래스가 8.1에 없음 → 상태는 대역 |
| 설정, SystemUI | 안 함: K88 것과 패키지 이름이 같음 |

순정 홈은 순정 창 관리 서비스가 "홈이 보임"을 알려야 칸을 그린다. 대역이 맨 앞 앱을 보고 알려 준다.

## 집에서 되는 확인

시동 때 계기판 열기(홈 위에서만, 내비·후방 카메라·통화 때는 안 열림), 시동 뒤 첫 OBD 물음, 여섯 차종 신호표, 신호 끊김과 복귀, MODE 버튼, 순정 내비 위 플로팅(후방 카메라 때 숨음), 길안내·차로·제한속도 띠, 느린 CPU에서 화면 비교. 4.2 그리기 성능, 소리, 실제 버튼·USB·배터리는 차에서만.

## 순정 파일

레포에 넣지 않는다. owner의 펌웨어 사본에서 `scripts/k88/stock.py`가 `E:/i30-reference/k88_stock/`에 만든다.

| 무엇 | 어디서 |
|---|---|
| `built/automotive.jar` | `/system/framework`의 automotive, framework(추가된 것만), com.hkmc.ext.hcan, com.broadcom.bt, com.telechips.android.tcciap, com.tcc.iap2, com.infobank |
| `built/<앱>.apk` | `/app`의 앱과 `.odex` |

`/system`은 고치지 않는다. automotive.jar는 bind mount라 재부팅하면 사라진다.

## 주고받는 것

| 무엇 | 우리 앱이 쓰는 길 | 대역 |
|---|---|---|
| 차 신호 | `hscan_mux` 소켓, 264 B 블록, 81 ms | `drive`, `hscan on·cut·closed`, `car` |
| OBD 답 | `com.hkmc.micom.hscanmicomservice` | 엔진 · 변속기 · BCM, 시동 7초 규칙까지 (`obd real·silent`) |
| 시동 | `ACTION_ACC_STATUS_CHANGED` 스티키 방송, `micom.system` | `acc 0·6·255` |
| 부팅 | `BOOT_COMPLETED` | `do boot` |
| 순정 상태 | `micom.mode` (모드, 후방, 통화, ☆) | `set mode.…` |
| 카플레이 길 안내 | `dipo.getCurrentDiPOMode` (정수를 담긴 차례로, 넷째가 길 안내) | `cmd "set dipo.getCurrentDiPOMode 0,0,0,1,0,0,0,0"` |
| MODE 버튼 | `MODE_SHORTCUT_LONG` 방송 | `do mode-key` (길게), `do mode-short` |
| ☆ 버튼 | '내 앱'의 `STAR_KEY` 방송 | `do star-key` |
| 후방 카메라 | `micom.pgs` 듣개 | `do rear` |
| 통화 · 안내 음성 | `micom.audiosetup` 듣개 | `do call`, `do voice` (신호만) |
| 카플레이 | `dipo` 시스템 서비스 | `do carplay` |
| 안드로이드 오토 | `gpm` 서비스 | `do aa` |
| 음악 곡 정보 | `com.hkmc.audio.*.widgetupdate` 방송 | `do bt-music`, `do usb-music`, `do my-music` |
| 라디오 방송 | `com.hkmc.radio.widgetupdate` 방송 | `do radio`, `do radio-am` |
| 길안내 | `micom.cluster` dump | `tbt` |
| 차로 · 제한속도 · 카메라 | `com.veloster.navi.CLUSTER` 방송, `Navi` 로그 | `navi` |
| 낮 · 밤 | `micom.videosetup` | `do day`, `do night` |
| 시동 (BCM) · 공조 | `micom.bcm`, `micom.datc` (V141은 늘 등록함) | `acc`에 맞춰 답 |
