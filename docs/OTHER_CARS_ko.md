# 다른 차종 (2026-12-25, 정식 v1.36.2 기준)

같은 현대 D-Audio Plus 내비(5세대 표준형, Android 4.2)는 여러 차에 들어갑니다. 내비가 어느 차인지는 `ro.product.name`(예: `pd_kr`)으로 알고, 앱은 차종 표(`shared/src/com/veloster/vehicle/CarModel.java`)대로 움직입니다.

| 차종 | product | 앱 | 근거 |
|---|---|---|---|
| i30 PD | `pd_kr` | 전부 | 실차 검증 |
| 아반떼 AD (전기) | `ad_kr` | **시험**(v1.35.8부터): hscan 값만, 부스트 대신 엔진 부하 | PD와 같은 펌웨어(hyundaiA), 같은 CAN 표(Can2BPDMessage) — 기록 없음, 실차 확인 전 |
| 벨로스터 JS (1.6 터보) | `js_kr` | **시험**(v1.36.2부터): hscan 값만 | 표 Can2BJSMessage = PD 표에 한 자리만 밀림(아래) — 기록 없음, 실차 확인 전 |
| LF 쏘나타 뉴 라이즈 (2017.3~2019) | `lffl_kr` | **시험**(테스트 버전만, test-1225l부터): hscan 값만, 기본은 엔진 부하 · 자동 6단 | 표 Can2BLFFLMessage = PD 표와 같은 메시지, 자리 여럿 · 길이 넷이 다름(아래) — 기록 없음, 실차 확인 전 |
| 쏘나타 뉴 라이즈 하이브리드 · PHEV | `lfflhev_kr`, `lfflphev_kr` | **기록만** | 하이브리드용 표가 따로 있음 |
| LF 쏘나타 초기형 (2014~2016) | 없음 | **안 됨** | 5세대 업데이트 서버와 펌웨어 차종 목록에 `lf_kr`이 없음(내비가 표준형 3 · 4세대) |
| 그 밖 (벨로스터 N, 아반떼 AD PE, 코나 …) | `jsn_kr`, `adpe_kr` … | **기록만**: 설치 안 함, 진단 기록·주행 기록만 | 표가 다름(벨로스터 N: 전용 표, AD PE: VCRM2 표) |

시험 차종에서 안 되는 것: OBD 값(유온 · 촉매 · 타이어), 고장코드 읽기, 내비 패치, 글꼴 바꾸기, 시동 안내 1초 패치. AD와 쏘나타에는 맞는 3D 모델이 없어 `내 차` 3D 화면도 나오지 않고(차 · 폰 모두), 네온 드라이브는 차 없이 길만 나옵니다. AD에 v1.36.1 이하에서 내비 패치를 이미 깔았으면 설정 → 내비 → [원래대로]는 그대로 됩니다. 업데이트는 설치기 말고 USB 메모리나 폰에서 보내기로도 됩니다. AD는 test-1225o · 내 앱 1.67부터라, 정식 v1.36.2까지 쓰던 차는 설치기로 한 번 올린 뒤부터입니다. 쏘나타 뉴 라이즈는 테스트 버전만 됩니다.

## 아반떼 AD · 벨로스터 JS 오너가 해 볼 것

실차에서 확인한 값이 하나도 없어 틀릴 수 있습니다. 운전에는 순정 계기판을 보세요. 벨로스터 N은 대상이 아니니 [원작 앱](https://github.com/reikop/veloster-n-dashboard)을 보세요.

1. [설치 안내](https://sung9155.github.io/i30-pd-dashboard/install/)대로 설치기를 받아 **정식**을 고릅니다. "검증된 빌드와 다름"이 나오면 계속을 고릅니다.
2. 정차한 채 설정 → 진단 아래쪽 줄이 `아반떼 AD · 시험` 또는 `벨로스터 JS · 시험`인지 봅니다.
3. 순정 계기판과 견줍니다: RPM, 속도, 기어, 냉각수, 외기온, 문 열림, JS는 부스트도.
4. [오류 신고 폼](https://docs.google.com/forms/d/e/1FAIpQLSfh_wdzi5BnJwM95fYZ31K7xyMc_dbSt_hJFApyhgoX74KfBQ/viewform)이나 폰 앱 [문제 신고]로 보냅니다: 틀린 값(화면 값과 순정 값), 진단 화면 사진, 설치기 [진단 기록] 파일(시동 켜고 1분 안에), 되면 폰 설치 앱 [주행 기록] 10분(정차 · 출발 · 후진 한 번씩).
5. 그만두려면 설치기의 삭제를 고릅니다. AD에 내비 패치를 깔았으면 [원래대로]를 먼저 합니다.

## LF 쏘나타 뉴 라이즈 오너가 해 볼 것

1. [test 릴리스](https://github.com/sung9155/i30-pd-dashboard/releases/tag/test)의 설치기(2026-12-25.3 이상)를 받아 **테스트**를 고릅니다. 정식 릴리스의 설치기는 쏘나타를 모르고, 정식 앱은 표가 없어 설치되지 않습니다.
2. 설정 → 진단 아래쪽 줄이 `쏘나타 뉴 라이즈 · 시험`인지 봅니다. 상단 로고는 `LF`입니다.
3. 정차한 채 순정 계기판과 견줍니다: RPM, 속도, 기어(P · R · N · D), 냉각수, 외기온, 문 열림. 달리면서는 단수를 봅니다.
4. 보낼 것은 위 4번과 같습니다. **주행 기록 10분**이 가장 도움이 됩니다. 엔진(2.0 · 1.6 터보 · 2.0 터보 · 1.7 디젤 · LPi 자동 · LPi 수동)을 함께 적어 주세요.

`—`로 나오는 것: 타이어 공기압(신호에 경고등만 있음), 유온 · 촉매 · 클러치 등 OBD 값, 부스트(엔진을 가려낸 뒤에만, 그 자리에는 엔진 부하), 디젤 DPF 포집량.

## 기록이 오면 맞추는 순서

1. **차종과 표** — 진단 기록에서 셋을 봅니다.

   | 볼 것 | 아반떼 AD | 벨로스터 JS |
   |---|---|---|
   | `ro.product.name` | `ad_kr` | `js_kr` |
   | `[CAN 표]` 아래 한 줄 | `support Can2BPDMessage` | `support Can2BJSMessage` |
   | `ro.daudio.telematics.features` | 11번째 글자 `1` | 참고만 |

   표 이름이 다르면 값은 볼 것도 없이 `CarModel.slot`부터 고칩니다. 줄이 없으면 시동 직후 다시 받습니다.
2. **자리와 길이** — 폰 설치 앱의 주행 기록(zip 안의 `.txt`, `RAW` 줄)을 PC에서 봅니다.
   - `python i30pd_port/tools/hscan_stats.py <기록>`: 자리마다 몇 바이트가 오는지. JS는 0x21이 8바이트(CLU15), 0x22가 6바이트(EMS20)여야 합니다.
   - `python i30pd_port/tools/hscan_match.py <hyundai_2015_ccan.dbc> <기록> 0e=EMS19`: 한 자리를 그 메시지로 풀어 봅니다. PD의 자리 표는 [HSCAN_DECODE.md](../i30pd_port/HSCAN_DECODE.md).
   - 화면으로 보기: test 빌드를 K88에 깔고 `car js_kr`(또는 `car ad_kr`) → `hscan play <기록>`([TEST_TOOLS.md](TEST_TOOLS.md)의 T2). 그 차의 표로 기록이 재생됩니다.
3. **쉬운 값부터** — RPM · 속도(정차 0, 출발) → 기어(P · R · N · D) → 냉각수 · 외기온 → 브레이크 · 조향 · 문 → 부스트. 앞의 것이 틀리면 자리 문제, 뒤의 것만 틀리면 식이나 단위 문제입니다.
4. **고치기** — 자리는 `CarModel.slot`, 식은 `Telemetry`에서 차종으로 갈라 고치고, 그 기록의 한 덩어리를 `CarModelTest` · `HscanFrameDecoderTest`에 넣습니다. test에 먼저 올려 그 차주에게 확인받습니다.

## 자주 묻는 것

**설치기가 "설치 안 하는 차종"이라고 해요.** 표에 없는 차입니다. 진단 기록·주행 기록은 됩니다. 두 파일이 차종 추가의 근거가 됩니다.

**값이 전부 '—'예요.** 기록만 차종이거나, 시험 차종에서 CAN 수신이 없습니다. 설정 → 진단 → 맨 아래 상태 줄(`CAN 수신 …`)을 사진으로 보내 주세요.

**부스트 칸이 엔진 부하예요.** 터보가 없는 차(AD 1.6 GDi)와 아직 터보인지 모르는 차, i30이 아닌 디젤은 부스트 값이 없어 그 자리에 엔진 부하 %를 둡니다. 다른 칸은 길게 눌러 바꿀 수 있습니다.

**기어나 부스트가 이상해요.** 엔진과 변속기는 앱이 신호로 스스로 알아냅니다(새 차는 조금 달린 뒤). 설정 → 차 · 번호판 → **엔진 · 변속기**에 지금 알아낸 구성이 보이고, 틀리면 눌러서 고를 수 있습니다. 구성 목록과 알아내는 방법: [GEAR_RATIOS_ko.md](GEAR_RATIOS_ko.md).

**유온 · 촉매 · 타이어 같은 값이 없어요.** 시험 차종은 OBD를 묻지 않습니다. PD의 현대 전용 식(1.6 T-GDi)이 다른 엔진에선 틀린 값을 낼 수 있어서입니다.

## 개발 메모

- 이미지 대조(2026-12-22, 업데이트 서버 V141.260114): JS(hyundaiB)·AD PE(hyundaiF)·PD(hyundaiA) 모두 플랫폼 키 `C8:A2:E9:BC…`(AOSP 테스트 키), `/bin/rsd`·`/bin/hscand`·`/bin/amossu`·부트 ramdisk의 USB rc·`adb_hide.xml` 같음 → 설치·USB 디버깅 경로는 같을 것(실차 확인 남음).
- 순정 CAN 표 고르기: `com.hkmc.software.vcrm` 기능(featurexml)이 있으면 VCRM2 → JSN·DH19·ON 외에는 Can2A20(슬롯이 JSN과 같음). JS는 그 기능이 없어 Can2BJSMessage. AD PE는 있어서 Can2A20일 가능성이 큼.
- JS 표(2026-12-25, 순정 파서의 표 클래스 대조): Can2BPDMessage에 CLU15(0x52A, 8바이트)가 0x21로 끼고, EMS20 0x21→0x22, ACU11 0x22→0x23, ACU13 0x27→0x28. 나머지는 자리·CAN id·길이가 같음. 앱이 쓰는 것 중 바뀌는 것은 EMS20뿐 → `CarModel.slot`.
- LF 표(2026-12-25, hyundaiB V141.260114의 순정 파서): 제품 이름이 `lf`로 시작하고 `fl`이 들어 있으면 Can2BLFFLMessage를 고른다(VCRM2 기능은 hyundaiF에만 있음). 메시지 39개의 CAN id는 PD와 같고, PD 자리로 0e→10, 0f→11, 10→12, 11→13, 12→14, 13→15, 14→17, 15→18, 16→19, 17→1a, 18→1b, 19→1c, 1a→1d, 1b→1e, 1c→1f, 1d→20, 1e→0e, 1f→0f, 20→16. 26은 WHL_SPD11로 PD에 없어 버린다. 길이는 ESP12 7(PD 8), EMS20 3(6), TPMS11 2(6), LKAS11 7(8) → `CarModel.slot` · `size`. 비트 자리는 순정이 2B 차 전부를 한 클래스(Can2BCsm)로 풀어 같다고 본다.
- LF는 PD에서 잰 기어비 표 · 6MT 식 · 1.6 디젤 식을 쓰지 않는다(`CarModel.pdParts`). 엔진은 신호로 가른다: EMS12 b7 배기량(16 · 17 · 20), b4 `ENG_CHR` 연료, TCU11 b2 상위 4비트. PD 가솔린 · 디젤 기록에서 배기량은 둘 다 16, `ENG_CHR`는 4와 2, TCU11은 둘 다 7(DCT 7단). LF 기록은 아직 없다.
- 업데이트 서버(2026-12-25): `LFFL` · `LFFLHEV` · `LFFLPHEV`는 있고 `LF` · `LFHEV` · `LFPHEV`는 404.
- 벨로스터 N(`jsn_kr`)과 JS(`js_kr`)는 `ro.product.name`으로 갈린다. `ro.product.vcrm.model`은 둘 다 `js`라 쓰지 않는다.
- JS 표가 없는 옛 앱(v1.36.1 이하)은 JS에 넣지 않는다: 설치기는 APK 안의 `assets/cars/js_kr`을, USB · 폰 업데이트는 `UsbBundle.JS_FIRST`를 본다. AD는 `AD_FIRST`(v1.35.8). 이름으로 알 수 없는 테스트 빌드는 AD · JS · LF 모두 APK 안의 `assets/cars/<차종>`을 본다.
- 막는 곳은 `CarModel.asks`(고장코드 · 내비 패치 설치, PD만)와 `roots`(루트 명령, AD는 [원래대로] 때문에 열림).
- `내 차` 3D는 자기 모델이 있는 차만(`CarModel.model3d`: i30 PD, 벨로스터 JS · N). 없으면 그 화면이 목록 · 넘기기 · 미리보기에서 빠지고(`ClusterPicker.missing`, 폰 `Pages.fit`) 저장된 순서와 폰 페이지는 남는다. 다른 차의 모델로 대신하지 않는다(owner 12-25).
- 새 차종을 넣을 때: 진단 기록의 `[CAN 표]` 줄 + 주행 기록 하나 → `CarModel`에 한 줄, 표가 PD와 다르면 슬롯 번역을 그때 넣는다.
