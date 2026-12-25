# 차종별 기어비

조사 2026-12-25. **확인** = 서로 다른 출처 둘 이상이 같은 값. 하나뿐이거나 다르면 **미확인**이고 앱에 넣지 않는다.
코드: `GearRpm`(표 · 맞추기), `GearRatios`(주행 중 배우기), `CarModel.pdGears`.

## 확인된 변속기

| 변속기 | 차 | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 최종 감속비 | 출처 |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 7DCT D7GF1 | i30 PD 1.6T · 아반떼 AD 스포츠 · 벨로스터 JS 1.6T | 3.643 | 2.174 | 1.826 | 1.024 | 0.809 | 0.854 | 0.717 | | 4.643(1·2·4·5) / 3.611(3·6·7) | A1 A2 A3, PD 실차 |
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
| 수동 단수 추정 | `Telemetry.mtGear` | 표가 다른 6MT(AD 1.6 GDi)는 6단이 비고 다른 단은 근처 값 |
| 폰 화면 | 같은 shared 코드 | 같음 |
| 자동 · DCT · 무단의 단수, 엔진음, 클러치 미끄러짐, 휠 다이노, 변속 알림 | — | 기어비를 쓰지 않음(신호 값) |

폰 데모 주행 · 엔진음 미리듣기의 기어비는 꾸며 낸 주행용이라 그대로다.

## 정하는 방법

1. **i30 PD**: 전과 같다. 배운 단은 배운 값, 나머지는 PD 표.
2. **벨로스터 JS 수동**: 국내에 1.6T만 있어 바로 같은 6MT 표.
3. **그 밖**: 차종이나 엔진을 묻지 않는다. 1.5초 넘게 그 단으로 달리면 RPM ÷ 속도를 배우고, **두 단 이상**이 한 변속기 표의 같은 배수일 때(2.5 % 안) 나머지 단을 그 표와 배수로 채운다. 배수에는 타이어와 최종 감속비가 함께 들어 있다. 맞는 표가 없거나, 둘 이상 맞는데 그 단의 값이 서로 다르면 `—`. 미확인 표는 걸러 내는 데만 쓴다.
4. 자동(토크 컨버터)은 1.5초 동안 비율이 3 % 안으로 고를 때만 배운다. 무단은 늘 `—`. 디젤은 배운 단만.
5. 배운 값은 저장되어 다음 시동에 이어지고, i30 PD가 아닌 차는 폰에도 보낸다(`gear_ratios`).

수동은 클러치를 밟은 동안 배우지 않는다. 변속 직후 1.5초도 배우지 않는다. 타이어를 바꾸면 달리는 동안 새 값으로 옮겨 간다.
수동은 단수 자체를 표로 정하므로 표에 없는 6MT는 스스로 배울 수 없다. LF 수동은 단수도 `—`.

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
