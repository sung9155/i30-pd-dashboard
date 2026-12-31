# 차종별 구성 · 기어비

조사 2026-12-25. **확인** = 서로 다른 출처 둘 이상이 같은 값. 하나뿐이거나 다르면 **미확인**이고 앱에 넣지 않는다.
코드: `CarSpec`(구성 표), `CarSense`(자동 인식 · 직접 고름), `GearRpm`(기어비 표 · 맞추기), `GearRatios`(주행 중 배우기), `CarModel.pdGears`.

## 국내에 팔린 구성 (`CarSpec`)

설정 → 차 · 번호판 → **엔진 · 변속기**의 목록이다. 기어비 `—`는 두 출처가 맞는 값이 없다는 뜻이고, 그 구성에서는 배운 단만 보인다.

| 차 | 구성 | id | 기어비 | 자동 인식 |
|---|---|---|---|---|
| i30 PD (2016.9~2020) | 1.4 터보 · 7단 DCT | `14t_dct` | 배운 값 → PD 표 | 배기량 |
| | 1.6 터보 · 7단 DCT | `16t_dct` | D7GF1 | 됨 |
| | 1.6 터보 · 6단 수동 (N 라인) | `16t_mt` | M6CF3 | 됨 |
| | 1.6 디젤 · 7단 DCT | `16d_dct` | — | 됨 |
| 아반떼 AD (2015.9~2018.9) | 1.6 가솔린 · 6단 자동 | `16g_at` | A6GF1 | LPi와 안 갈림 |
| | 1.6 가솔린 · 6단 수동 | `16g_mt` | — | 가속을 깊게 밟은 뒤 |
| | 2.0 가솔린 · 6단 자동 | `20g_at` | A6GF1 | 됨 |
| | 1.6 터보 · 7단 DCT (스포츠) | `16t_dct` | D7GF1 | 됨 |
| | 1.6 터보 · 6단 수동 (스포츠) | `16t_mt` | M6CF3 | 부스트가 난 뒤 |
| | 1.6 디젤 · 7단 DCT | `16d_dct` | — | 됨 |
| | 1.6 디젤 · 6단 수동 | `16d_mt` | — | 됨 |
| | 1.6 LPi · 6단 자동 | `16l_at` | — | 가솔린과 안 갈림 |
| 아반떼 AD 후기형 (2018.9~2020.3) | 1.6 가솔린 · 무단 | `16g_ivt` | 고정 기어비 없음 | 됨 (CONF_TCU 10) |
| | 1.6 가솔린 · 6단 수동 | `16g_mt` | — | 가속을 깊게 밟은 뒤 |
| | 1.6 터보 · 7단 DCT (스포츠) | `16t_dct` | D7GF1 | 됨 |
| | 1.6 터보 · 6단 수동 (스포츠) | `16t_mt` | M6CF3 | 부스트가 난 뒤 |
| | 1.6 디젤 · 7단 DCT | `16d_dct` | — | 됨 |
| | 1.6 LPi · 6단 자동 | `16l_at` | — | 됨 (자동은 이것뿐, CONF_TCU 0) |
| 벨로스터 JS (2018.2~2020) | 1.4 터보 · 7단 DCT | `14t_dct` | — | 배기량 |
| | 1.6 터보 · 7단 DCT | `16t_dct` | D7GF1 | 됨 |
| | 1.6 터보 · 6단 수동 | `16t_mt` | M6CF3 | 바로 (수동은 이것뿐) |
| LF 뉴 라이즈 (2017.3~2019) | 2.0 가솔린 · 6단 자동 | `20g_at` | — | LPi와 안 갈림 |
| | 1.6 터보 · 7단 DCT | `16t_dct` | D7UF1 | 됨 |
| | 2.0 터보 · 8단 자동 | `20t_at` | A8LF1 | 부스트 · 7단 이상 · 기어비 |
| | 1.7 디젤 · 7단 DCT | `17d_dct` | — | 됨 |
| | 2.0 LPi · 6단 자동 | `20l_at` | — | 가솔린과 안 갈림 |
| | 2.0 LPi · 6단 수동 | `20l_mt` | — | 됨 (수동은 이것뿐) |
| 그랜저 IG 초기형 (2016.11~2019.10) | 2.4 가솔린 · 6단 자동 | `24g_at` | — | 됨 |
| | 3.0 가솔린 · 8단 자동 | `30g_at` | — | 7단 이상 들어간 뒤 (LPi와 갈림) |
| | 3.3 가솔린 · 8단 자동 | `33g_at` | — | 됨 |
| | 2.2 디젤 · 8단 자동 | `22d_at` | — | 됨 |
| | 3.0 LPi · 6단 자동 | `30l_at` | — | 3.0 가솔린과 안 갈림 |
| 그랜저 IG 후기형 (2019.11~2022) | 2.5 가솔린 · 8단 자동 | `25g_at` | — | 됨 |
| | 3.3 가솔린 · 8단 자동 | `33g_at` | — | 됨 |
| | 3.0 LPi · 6단 자동 | `30l_at` | — | 됨 |
| 코나 (`os_kr` · `os19_kr`) | 1.6 터보 · 7단 DCT | `16t_dct` | D7GF1 | 됨 |
| | 1.6 디젤 · 7단 DCT | `16d_dct` | — | 됨 |
| 투싼 TL 후기형 (2018.8~2020.9) | 2.0 디젤 · 8단 자동 | `20d_at` | — | 됨 |
| | 1.6 디젤 · 7단 DCT | `16d_dct` | — | 됨 |
| | 1.6 터보 · 7단 DCT | `16t_dct` | — | 됨 |
| 베뉴 (2019.7~) | 1.6 가솔린 · 무단 | `16g_ivt` | — | 됨 |
| | 1.6 가솔린 · 6단 수동 | `16g_mt` | — | 됨 |
| 싼타페 TM 초기형 (2018.2~2020.6) | 2.0 디젤 · 8단 자동 | `20d_at` | — | 됨 |
| | 2.2 디젤 · 8단 자동 | `22d_at` | — | 됨 |
| | 2.0 터보 · 8단 자동 | `20t_at` | — | 됨 |
| i40 (`vf_kr` · `vfsd_kr`) | 2.0 가솔린 · 6단 자동 | `20g_at` | — | 됨 |
| | 1.7 디젤 · 7단 DCT | `17d_dct` | — | 됨 |
| 맥스크루즈 | 2.2 디젤 · 8단 자동 | `22d_at` | — | 됨 |
| | 3.3 가솔린 · 6단 자동 | `33g_at` | — | 됨 |
| 쏘나타 뉴 라이즈 하이브리드 | 2.0 하이브리드 · 6단 자동 | `20h_at` | — | 하나뿐 |
| 쏘나타 뉴 라이즈 플러그인 | 2.0 플러그인 · 6단 자동 | `20p_at` | — | 하나뿐 |
| 아이오닉 하이브리드 | 1.6 하이브리드 · 6단 DCT | `16h_dct` | — | 하나뿐 |
| 아이오닉 플러그인 | 1.6 플러그인 · 6단 DCT | `16p_dct` | — | 하나뿐 |
| 그랜저 IG 하이브리드 (초기형 · 후기형) | 2.4 하이브리드 · 6단 자동 | `24h_at` | — | 하나뿐 |

구성 출처(차마다 둘 이상): i30 PD K1 K2 K3 · 아반떼 AD K4 K5 K6 · 아반떼 AD 후기형 K12 K13, 스포츠 K14 · 벨로스터 JS K7 K8 K9 · LF 뉴 라이즈 K10 K11 · 그랜저 IG K15 K16 · 코나 K17 K18 · 투싼 K19 K20 · 베뉴 K21 K22 · 싼타페 K23 K24 · 그랜저 IG 후기형 K25 K26.

i40 · 맥스크루즈와 하이브리드의 구성 출처는 [CAR_SPECS_ko.md](CAR_SPECS_ko.md)의 S11 S12 S25 ~ S35이다. i40과 맥스크루즈는 점화 시기를 받지 못해 배기량(`ENG_VOL`)과 `CONF_TCU`로만 가른다.

"됨"은 i30 PD 기록에서 본 신호 뜻이 다른 차에도 같다고 본 것이다. **i30 PD 말고는 실차 기록이 없어 모두 실차 확인 남음.**

## 자동 인식 (`CarSense`)

차종은 `ro.product.name`, 나머지는 원래 오는 hscan 신호로 좁힌다. 새로 묻는 진단 요청은 없고, 운전자에게 묻거나 알리는 창도 없다. 위에서부터 차례로 보고, 남는 구성이 하나도 없게 되는 증거는 믿지 않는다.

| 증거 | 신호 | 조건 |
|---|---|---|
| 연료 | EMS16 점화 시기 (디젤은 0에 멈춤) | 5번 이상 |
| 수동 아님 | LVR12 검사 바이트가 움직임 | 한 번 |
| 수동 | 레버가 멈춰 있음 · 계기판 권장 단 · 레버 없이 2000 rpm 초과 | 약 5초 |
| DCT | EMS12 CONF_TCU 11 (10 · 15는 DCT 아님, 순정 파서 구분) | 같은 값 20번 |
| 무단 · 자동 · 수동 (무단이 팔린 차만) | EMS12 CONF_TCU 10 · 0 · 15 (순정 `getGearType`). 0은 레버가 살아 있을 때만 | 같은 값 20번 |
| 배기량 | EMS12 ENG_VOL (0.1 L, 1.4 · 2.2 · 2.4 · 3.0은 버림한 값도) | 같은 값 20번 |
| 단수 | TCU12 7단 · 8단 | 1초 유지 |
| 터보 | EMS19 부스트 0.2 bar 이상 | 1초 |
| 터보 없음 | 부하 70 % 이상, 2000~5000 rpm에서 부스트 0.1 bar 아래 | 1.5초 |
| 기어비 | 배운 두 단 이상이 그 변속기 표와 5 % 넘게 어긋남 | — |

- 3초 같은 결과면 `spec_seen`에 저장하고, 다음 시동에는 처음부터 쓴다. 저장된 결과와 반대인 증거가 30초 이어질 때만 다시 판단하므로 화면이 왔다 갔다 하지 않는다.
- 남은 구성이 여럿이면 모두에게 같은 값만 쓴다. 다른 것(부스트, 기어비, 탱크 등)은 `—`이고, 변속기 종류는 정해질 때까지 그 차의 흔한 것으로 본다(AD · LF · IG · 싼타페 자동, AD 후기형 · 베뉴 무단, 코나 · 투싼 DCT).
- 직접 고르면(`spec_pick`) 늘 그것을 쓴다. 전의 변속기 설정(`trans_pick`)은 이어진다: 그 변속기를 쓰는 구성이 하나면 그 구성, 여럿이면 그 가운데서 자동, 그 차에 없던 변속기면 자동.
- 폰은 차가 보낸 결과(`car_spec`)만 쓴다. 폰에서는 고르지 않는다.
- i30 PD는 이름만 보이고 화면 값은 전과 같은 판정(`Telemetry.profile`)을 쓴다. 1.4 터보는 기어비 표가 확인되지 않았지만 전처럼 1.6 터보 표가 나오고, 달린 단은 배운 값이 이긴다.
- **끝까지 안 갈리는 것**: AD 1.6 가솔린과 LPi 자동, LF 2.0 가솔린과 LPi 자동. IG 3.0 LPi는 7단이 없다는 것만으로 정하지 않아 가솔린과 함께 남는다. 단수 · RPM · 부하는 같게 나오고, 연료에 따라 다른 값만 `—`이거나 직접 골라야 한다. 엔진 종류 번호(ENG_CHR)의 LPi 값은 추측(1 · 5)이라 쓰지 않고 오류 신고 줄에만 적는다.
- 디젤은 i30 PD 1.6 디젤에서 맞춘 부스트 · DPF 식을 다른 차에 쓰지 않는다(`—`). 표가 확인되지 않은 수동은 단수도 `—`.

## 확인된 변속기

| 변속기 | 차 | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 최종 감속비 | 출처 |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 7DCT D7GF1 | i30 PD 1.6T · 아반떼 AD 스포츠 · 벨로스터 JS 1.6T · 코나 1.6T | 3.643 | 2.174 | 1.826 | 1.024 | 0.809 | 0.854 | 0.717 | | 4.643(1·2·4·5) / 3.611(3·6·7) | A1 A2 A3, PD 실차, 코나 C1 C2 |
| 6MT M6CF3 | i30 PD N 라인 · 아반떼 AD 스포츠 · 벨로스터 JS 1.6T | 3.308 | 1.962 | 1.294 | 0.976 | 0.778 | 0.633 | | | 4.467 | A1 A4 A5 A6 |
| 6AT A6GF1 | 아반떼 AD 1.6 · 2.0 | 4.400 | 2.726 | 1.834 | 1.392 | 1.000 | 0.774 | | | **미확인** 3.270 또는 3.065 | A6 A7 (감속비 A1 A7 / A8) |
| 7DCT D7UF1 | LF 쏘나타 1.6T | 3.929 | 2.318 | 2.043 | 1.070 | 0.822 | 0.884 | 0.721 | | 4.294(1·2·4·5) / 3.174(3·6·7) | L1 L2 L3 |
| 8AT A8LF1 | LF 쏘나타 2.0T | 4.808 | 2.901 | 1.864 | 1.424 | 1.219 | 1.000 | 0.799 | 0.648 | **미확인** 3.320 또는 3.510 | L4 L5 A6 (감속비 L4 L5 / A6) |
| 6AT A6MF | LF 쏘나타 2.4(수출형) | 4.212 | 2.637 | 1.800 | 1.386 | 1.000 | 0.772 | | | 2.885 | L5 L6 L7 |

## 미확인 (앱에 넣지 않음)

| 차 | 찾은 것 | 까닭 |
|---|---|---|
| 아반떼 AD 1.6 GDi 6MT | 3.615 1.955 1.370 1.036 0.839 0.727 / 4.267 | 벨로스터 FS 자료 하나, AD 자료 없음 |
| 아반떼 AD 2.0 6MT | 3.615 1.962 1.294 1.024 0.860 0.756 / 4.188 | 호주 제원표 하나 |
| 아반떼 AD 1.6 디젤 7DCT | 없음 | |
| 아반떼 AD 후기형 1.6 무단 | 고정 기어비가 아님 | |
| 벨로스터 JS 1.4T 7DCT | 없음 | 국내에 1.4T도 있어 JS의 DCT는 차종만으로 1.6T라고 볼 수 없다 (J1) |
| LF 쏘나타 2.0 · LPi 6AT | LF 자료 없음 | 4.400 … / 3.383은 다음 세대(DN8) 자료 (L8) |
| LF 쏘나타 1.7 디젤 7DCT, 2.0 6MT | 없음 | |
| 투싼 1.6T · 디젤, 코나 디젤 7DCT, 싼타페 · 투싼 8AT, 베뉴 6MT | 그 차 자료 둘을 찾지 못함 | |
| 그랜저 IG 6AT · 8AT | IG 자료로 맞는 것 없음, 감속비가 서로 다름 | |
| 그랜저 IG 후기형 6AT · 8AT | 그 차 자료 둘을 찾지 못함 | |

벨로스터 JS 6MT의 3단은 호주 제원표 검색 결과에 1.323도 보인다(2 % 차이). 둘 이상이 맞는 1.294를 쓰고, 달리면 배운 값이 이긴다.

## 순정 타이어

| 차 | 크기 | 상태 |
|---|---|---|
| 벨로스터 JS 1.6T, 아반떼 AD 스포츠 | 225/40R18 | 확인 (A4 A5, 미국) |
| LF 2.0T | 235/45R18 | 확인 (L4, 미국) |
| LF 1.6T | 205/65R16 | 미확인 (L3 하나, 미국) |
| 그 밖의 국내 트림 | — | 미확인 |

타이어는 앱이 몰라도 된다: 배운 단의 배율에 들어간다.

## 앱이 쓰는 곳

| 쓰는 곳 | 코드 | 전에 다른 차에서 틀리던 것 |
|---|---|---|
| 내릴 단 목표 RPM · 레브 매칭 · 다운시프트 소리(람다 · RPM) | `RevMatch` | DCT · 6MT에서 i30 값 |
| 파워트레인 단별 RPM · 변속 속도 · 기어비 | `TrainCluster` | 같음, 기어비 숫자는 타이어만큼 |
| 대기 단 추정(TCU 답이 없을 때) | `GearRpm.ready` | 같음. OBD를 묻는 i30 PD에서만 값이 있음 |
| 플로팅 올림 · 내림 · 레브 매칭 | `FloatPanel` | 같음 |
| 출력 화면 견인력 | `PowerCluster` | 같음 |
| 수동 변속 기록 REV | `ShiftCoach` | 6MT에서 i30 값 |
| 수동 단수 추정 | `Telemetry.mtGear` | 표가 다른 6MT(AD 1.6 GDi)는 6단이 비고 다른 단은 근처 값 → 이제 `—` |
| 폰 화면 | 같은 shared 코드 | 같음 |
| 자동 · DCT · 무단의 단수, 엔진음, 클러치 미끄러짐, 휠 다이노, 변속 알림 | — | 기어비를 쓰지 않음(신호 값) |

폰 데모 주행 · 엔진음 미리듣기의 기어비는 꾸며 낸 주행용이라 그대로다.

## 정하는 방법

1. **i30 PD**: 전과 같다. 배운 단은 배운 값, 나머지는 PD 표.
2. **1.6 터보 수동** (벨로스터 JS, 아반떼 AD 스포츠(전기 · 후기)로 정해진 뒤): i30 N 라인과 같은 6MT · 타이어라 바로 같은 표.
3. **그 밖**: 1.5초 넘게 그 단으로 달리면 RPM ÷ 속도를 배운다. 구성이 정해져 변속기 표를 알면 **한 단**, 아직 모르면 **두 단 이상**이 한 표의 같은 배수일 때(2.5 % 안) 나머지 단을 그 표와 배수로 채운다. 배수에는 타이어와 최종 감속비가 함께 들어 있다. 순정 타이어 값이 표에 있으면(`CarSpec.tyreR`) DCT · 수동은 달리기 전부터 나온다. 맞는 표가 없거나, 둘 이상 맞는데 그 단의 값이 서로 다르면 `—`. 미확인 표는 걸러 내는 데만 쓴다.
4. 자동(토크 컨버터)은 1.5초 동안 비율이 3 % 안으로 고를 때만 배운다. 무단은 늘 `—`. 디젤은 배운 단만.
5. 배운 값은 저장되어 다음 시동에 이어지고, i30 PD가 아닌 차는 폰에도 보낸다(`gear_ratios`).

수동은 클러치를 밟은 동안 배우지 않는다. 변속 직후 1.5초도 배우지 않는다. 타이어를 바꾸면 달리는 동안 새 값으로 옮겨 간다.
수동은 단수 자체를 표로 정하므로 표에 없는 6MT(AD 1.6 가솔린 · 디젤, LF LPi)는 스스로 배울 수 없고 단수도 `—`.

## 출처

- A1 https://www.hyundai.com/content/dam/hyundai/au/en/models/elantra/docs/Hyundai_Elantra_Specifications_Sheet.pdf (현대 호주, 검색 결과로 봄)
- A2 https://www.hyundainews.com/assets/documents/original/29334-ElantraSportSpecifications2018.pdf (현대 미국, 검색 결과로 봄)
- A3 https://www.carspecs.us/cars/2019/hyundai/veloster/78501
- A4 https://www.carspecs.us/cars/2019/hyundai/veloster/78500
- A5 https://www.carspecs.us/cars/2018/hyundai/elantra/75980
- A6 https://en.wikipedia.org/wiki/List_of_Hyundai_transmissions
- A7 https://www.helantraad.com/specifications-3110.html (AD 정비 자료)
- A8 https://www.hyundainews.com/assets/documents/original/29685-ElantraFeatures2017.pdf (현대 미국, 검색 결과로 봄)
- J1 https://www.carwiki.co.kr/model/10054_2018/벨로스터_JS
- L1 https://www.hsonatalf.org/specifications-1987.html (LF 정비 자료)
- L2 https://www.hyundainews.com/assets/documents/original/29496-SonataEcoSpecifications2018.pdf (현대 미국, 검색 결과로 봄)
- L3 https://www.carspecs.us/cars/2018/hyundai/sonata/75993
- L4 https://www.carspecs.us/cars/2018/hyundai/sonata/75994
- L5 https://www.hyundai.com/content/dam/hyundai/au/en/models/sonata/docs/Hyundai_Sonata_Specifications_Sheet.pdf (현대 호주, 검색 결과로 봄)
- L6 https://transmissionaudit.com/units/hyundai-kia-transmissions/a6mf2/
- L7 https://www.truecar.com/hyundai/sonata/2018/se-2-4l/specs/ (검색 결과로 봄)
- L8 https://hyundai-vitebsk.by/showroom/cars/sonata/highlights/
- C1 https://www.hyundai.com/content/dam/hyundai/au/en/models/kona/docs/Hyundai_Kona_Specification_Sheet.pdf (현대 호주)
- C2 https://www.hyundai.news/newsroom/dam/eu/press-kits/20200902_new_kona_and_kona_n-line/202009_Technical_Data_new_Kona_and_all-new_Kona_N-Line.pdf (현대 유럽)
- K17 https://www.hyundai.com/kr/ko/vehicles/kona/20my/specifications.html · K18 https://www.autoview.co.kr/ko-kr/articles/61807
- K19 https://www.hyundai.com/kr/ko/vehicles/tucson/20my/specifications.html · K20 https://www.autoview.co.kr/ko-kr/articles/65236
- K21 https://www.autoview.co.kr/ko-kr/articles/68253 · K22 https://www.carwiki.co.kr/model/10345_2019/
- K23 https://www.hyundai.com/kr/ko/vehicles/new-santafe/19my/specifications.html · K24 https://www.heydealer.com/blog/hyundai-santafe-tm
- K25 https://www.hyundai.com/kr/ko/vehicles/grandeur/20fl/specifications.html · K26 https://www.auto-data.net/en/x-45747 · 45748 · 45749, 네 가지 구성(디젤 없음) https://news.tf.co.kr/read/ogmeta/1768768.htm
- K1 https://auto.danawa.com/auto/?Work=model&Model=3398&Lineup=41883&Tab=spec · https://auto.danawa.com/auto/?Lineup=43779&Model=3398&Tab=price&Work=model
- K2 https://www.motorgraph.com/news/articleView.html?idxno=10312 · K3 https://www.autoview.co.kr/content/article.asp?num_code=65903 (N 라인 수동)
- K4 https://auto.danawa.com/auto/?Work=model&Model=3259&Lineup=41541&Tab=spec · https://auto.danawa.com/auto/?Lineup=41368&Model=3259&Tab=price&Work=model · https://auto.danawa.com/auto/?Lineup=42242&Model=3259&Tab=price&Work=model
- K5 http://wikicar.co.kr/avante_cn7/5690 · http://wikicar.co.kr/avante_cn7/5696 · http://wikicar.co.kr/avante_cn7/25587
- K6 https://edaily.co.kr/News/Read?mediaCodeNo=257&newsId=03493206619376200 (스포츠) · https://www.motorgraph.com/news/articleView.html?idxno=9367
- K7 https://auto.danawa.com/auto/?Work=model&Model=3547&Lineup=43143&Tab=item · https://auto.danawa.com/auto/?Lineup=43144&Model=3547&Tab=item&Work=model
- K8 https://ko.wikipedia.org/wiki/현대_벨로스터 · K9 https://www.carwiki.co.kr/model/10054_2018/벨로스터_JS
- K10 https://auto.danawa.com/auto/?Lineup=42975&Model=3458&Tab=price&Work=model · K11 http://wikicar.co.kr/lf_sonata/18519
- K12 https://auto.danawa.com/auto/?Lineup=43678&Model=3600&Tab=spec&Work=model · https://zdnet.co.kr/view/?no=20180906153434
- K13 https://www.autoview.co.kr/ko-kr/articles/65474 (세 엔진 · 변속기) · 나무위키 "현대 아반떼/6세대"
- K14 https://www.dailian.co.kr/news/view/748881/ · https://news.mtn.co.kr/news-detail/2018110115020198808 (더 뉴 아반떼 스포츠, 2018.11.1)
- K15 https://www.auto-data.net/en/hyundai-grandeur-azera-vi-ig-3.3-gdi-v6-290hp-shiftronic-30758 · 30196 · 31947 · 31948 (3.3 · 3.0 · 2.4 · 2.2 디젤) · K16 https://ko.wikipedia.org/wiki/현대_그랜저 (LPi 포함)
