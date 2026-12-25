# 다른 차종 (초안, 2026-12-22)

같은 현대 D-Audio Plus 내비(5세대 표준형, Android 4.2)는 여러 차에 들어갑니다. 내비가 어느 차인지는 `ro.product.name`(예: `pd_kr`)으로 알고, 앱은 차종 표(`shared/src/com/veloster/vehicle/CarModel.java`)대로 움직입니다.

| 차종 | product | 앱 | 근거 |
|---|---|---|---|
| i30 PD | `pd_kr` | 전부 | 실차 검증 |
| 아반떼 AD (전기) | `ad_kr` | **시험**: hscan 값만, OBD 없음, 부스트 대신 엔진 부하 | PD와 같은 펌웨어(hyundaiA), 같은 CAN 표(Can2BPDMessage) — 기록 없음 |
| 벨로스터 JS (1.6 터보) | `js_kr` | **시험, 테스트 버전만**: hscan 값 전부, OBD·고장코드·루트 작업 없음 | 표 Can2BJSMessage = PD 표에 한 자리만 밀림(아래) — 기록 없음, 실차 확인 전 |
| 그 밖 (벨로스터 N, 아반떼 AD PE, 코나 …) | `jsn_kr`, `adpe_kr` … | **기록만**: 설치 안 함, 진단 기록·주행 기록만 | 표가 다름(벨로스터 N: 전용 표, AD PE: VCRM2 표) |

## 한 번의 기록으로 확인하기 (AD 오너)

1. **진단 기록** — 시동을 켜고 1분 안에 PC 설치기 3번(또는 폰 설치 앱 [진단 기록]).
   파일에서 볼 것:
   - `ro.product.name: ad_kr`
   - `ro.daudio.telematics.features:` 11번째 글자가 `1`
   - `[CAN 표]` 아래 `support Can2BPDMessage` 한 줄 (없으면 시동 직후 다시)
2. **주행 기록** — 폰 설치 앱 [주행 기록]으로 10분. 정차 · 출발 · 후진 한 번씩.
3. 두 파일을 보내 주세요. RPM · 속도 · 기어 · 냉각수를 계기판과 맞춰 보고 `시험`을 뗍니다.

## 벨로스터 JS 오너가 해 볼 것

값이 틀릴 수 있습니다. 실차에서 확인한 값은 아직 하나도 없습니다. 운전에는 순정 계기판을 보세요. 벨로스터 N은 대상이 아닙니다.

1. [test 릴리스](https://github.com/sung9155/i30-pd-dashboard/releases/tag/test)에서 설치기를 받습니다: Windows `i30pd-installer-windows.zip`, macOS `i30pd-installer-mac.zip`, Linux `i30pd-installer-linux.zip`. 정식 버전 설치기는 벨로스터 JS를 받지 않습니다.
2. 버전을 고를 때 **테스트**. "검증된 빌드와 다름"이 나오면 계속을 고릅니다.
3. 정차한 채 설정 → 진단 맨 아래 줄이 `벨로스터 JS · 시험`인지 봅니다.
4. 순정 계기판과 견줄 것: RPM, 속도, 기어, 냉각수, 외기온, 문 열림, 부스트.
5. 보낼 것: 진단 화면 사진, 설치기 [진단 기록] 파일, 주행 기록 10분(폰 설치 앱 [주행 기록], 정차 · 출발 · 후진 한 번씩), 틀린 값 목록. 보내는 곳은 폰 앱 [문제 신고] 또는 설치 안내의 오류 신고 폼.
6. 그만두려면 설치기의 삭제. 앱만 지워지고 순정은 그대로입니다.

## 자주 묻는 것

**설치기가 "설치 안 하는 차종"이라고 해요.** 표에 없는 차입니다. 진단 기록·주행 기록은 됩니다. 두 파일이 차종 추가의 근거가 됩니다.

**값이 전부 '—'예요.** 기록만 차종이거나, 시험 차종에서 CAN 수신이 없습니다. 설정 → 진단 → 맨 아래 상태 줄(`CAN 수신 …`)을 사진으로 보내 주세요.

**부스트 칸이 엔진 부하예요.** 터보가 없는 차(AD 1.6 GDi)는 부스트 값이 없어 그 자리에 엔진 부하 %를 둡니다. 다른 칸은 길게 눌러 바꿀 수 있습니다.

**기어가 이상해요.** 설정 → 차 · 번호판 → 변속기에서 DCT · 자동 · 무단 · 수동을 고르세요. 기본은 차종 표 값(AD: 자동, i30 PD: 신호로 알아냄)입니다.

**유온 · 촉매 · 타이어 같은 값이 없어요.** 시험 차종은 OBD를 묻지 않습니다. PD의 현대 전용 식(1.6 T-GDi)이 다른 엔진에선 틀린 값을 낼 수 있어서입니다.

## 개발 메모

- 이미지 대조(2026-12-22, 업데이트 서버 V141.260114): JS(hyundaiB)·AD PE(hyundaiF)·PD(hyundaiA) 모두 플랫폼 키 `C8:A2:E9:BC…`(AOSP 테스트 키), `/bin/rsd`·`/bin/hscand`·`/bin/amossu`·부트 ramdisk의 USB rc·`adb_hide.xml` 같음 → 설치·USB 디버깅 경로는 같을 것(실차 확인 남음).
- 순정 CAN 표 고르기: `com.hkmc.software.vcrm` 기능(featurexml)이 있으면 VCRM2 → JSN·DH19·ON 외에는 Can2A20(슬롯이 JSN과 같음). JS는 그 기능이 없어 Can2BJSMessage. AD PE는 있어서 Can2A20일 가능성이 큼.
- JS 표(2026-12-25, 순정 파서의 표 클래스 대조): Can2BPDMessage에 CLU15(0x52A, 8바이트)가 0x21로 끼고, EMS20 0x21→0x22, ACU11 0x22→0x23, ACU13 0x27→0x28. 나머지는 자리·CAN id·길이가 같음. 앱이 쓰는 것 중 바뀌는 것은 EMS20뿐 → `CarModel.slot`.
- 벨로스터 N(`jsn_kr`)과 JS(`js_kr`)는 `ro.product.name`으로 갈린다. `ro.product.vcrm.model`은 둘 다 `js`라 쓰지 않는다.
- JS 표가 든 정식 버전이 나오면 열 곳: `UsbBundle.checkDevice`, `install.ps1`, `설치.command`, `Flow.jsOnStable`.
- 새 차종을 넣을 때: 진단 기록의 `[CAN 표]` 줄 + 주행 기록 하나 → `CarModel`에 한 줄, 표가 PD와 다르면 슬롯 번역을 그때 넣는다.
