# 출처와 권리

## 라이선스

- **이 고지가 들어간 버전부터** 이 프로젝트의 코드와 문서는 [GNU GPL 제3판 전용](LICENSE)(GPL-3.0-only)입니다. 제4판 등 이후 판은 포함하지 않으며, 보증은 없습니다.
- **그 이전 버전은 MIT 그대로**입니다. 이미 MIT로 받은 사본의 권리는 없어지지 않습니다.
- 원작과 기존 기여자의 MIT 저작권 표시와 허가문은 [`LICENSE-MIT.txt`](LICENSE-MIT.txt)(전환 전 `LICENSE` 그대로)에 있습니다. MIT의 조건이므로 GPL로 배포하는 사본에도 이 파일을 함께 두어야 합니다.
- **서킷·와인딩 지도 자료에는 GPL이 아니라 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/)이 적용됩니다.** © [OpenStreetMap](https://www.openstreetmap.org/copyright) 기여자. 해당 파일은 `shared/src/com/veloster/vehicle/CircuitData.java`와 `WindingData.java`이고, 각각 `scripts/circuits.py`와 `scripts/winding.py`가 OpenStreetMap에서 만듭니다(스크립트 자체는 이 레포의 코드와 같은 라이선스). 앱(차·폰)에도 이 자료가 들어 있습니다. 자료를 고쳐 나눠 주려면 ODbL의 조건(출처 표시, 같은 라이선스)을 따라야 합니다.
- 아래에 따로 적은 자료(3D 모델, 지도, 글꼴 등)는 GPL이 아니라 각자의 조건을 따릅니다. 파일별 조건은 같은 폴더의 `LICENSE*.txt`·`OFL-*.txt`에 있습니다.
- 실행 파일(APK·설치기)의 소스는 이 레포에서 그 배포와 같은 커밋(정식은 버전 태그, 시험판은 버전 이름 끝의 커밋 번호)입니다.

Copyright (c) 2026 Veloster N Dashboard contributors
Copyright (c) 2026 sung9155 (i30 PD Dashboard) 와 이 레포의 기여자

기여: EddieHyun(PR #7~#9), icq4ever(PR #5·#6)의 코드와 문서는 당시 레포의 MIT로 들어왔고, 그 허가는 그대로입니다. 인치범 님의 소리는 GPL-3.0으로 기여했습니다(아래 "사용자 기여 엔진 소리").

## 원작

이 프로젝트는 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(`2be141b`, MIT, Copyright (c) 2026 Veloster N Dashboard contributors)의 포크이고, 그 위에 i30 PD 포팅을 커밋으로 쌓았습니다. 원작 코드와 원작의 권리 고지([`NOTICE_veloster.md`](NOTICE_veloster.md))는 그대로 두었습니다. Releases의 APK는 이 레포의 소스를 빌드한 것입니다. 두 MIT 저작권 표시(원작, i30 PD 포팅 sung9155)는 [`LICENSE-MIT.txt`](LICENSE-MIT.txt)에 있습니다.

## 출처 표기 부탁

이 레포를 포크하거나 코드 · 화면 · 문서를 가져다 쓸 때는 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)와 i30 PD 포팅 [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard)를 함께 밝혀 주세요. README, 배포 노트, 앱의 정보 화면처럼 사람들이 보는 곳이면 됩니다. [`LICENSE-MIT.txt`](LICENSE-MIT.txt)의 두 저작권 표시와 허가 문구는 MIT의 조건이라 사본에 그대로 두어야 합니다. 이 부탁은 GPL에 조건을 더하는 것이 아닙니다.

## 신호 정의

CAN 메시지·신호의 배치와 배율은 [commaai/opendbc](https://github.com/commaai/opendbc)(MIT)의 Hyundai DBC(`hyundai_2015_ccan.dbc`, `hyundai_kia_generic.dbc`)를 참고했고, 실차 로그로 확인했습니다. DBC 파일 자체는 이 레포에 넣지 않았습니다. `i30pd_port/tools/`의 도구는 사용자가 받은 DBC 파일 경로를 인자로 받습니다.

PD에서 출력·토크를 계산하는 방법(EMS12 mux 3의 기준 토크 `TQ_STND`와 EMS11 `TQI_ACOR`·`TQFR`, EMS11 상태 비트 거르기)은 [Linuchan5468/i30-pd-dashboard](https://github.com/Linuchan5468/i30-pd-dashboard)(MIT)의 `docs/PD_DATA_MAPPING.md`를 참고했습니다. 코드는 가져오지 않았고, 계산식은 원작에 있던 순정 N 모드 식(`Telemetry.oemTorque`·`oemPower`)을 씁니다.

i40·맥스크루즈·쏘나타 뉴 라이즈 하이브리드·아이오닉 하이브리드의 신호 자리는 REVIA의 `docs/compatibility/signals/`(GPL-3.0-only, 커밋 `78b137f`)와 견줘 확인했습니다. **REVIA © 2026 reikop — https://github.com/reikop/revia**. 2026-12-30에 `CarModel.java`와 `Telemetry.java`에 넣은 번호·길이·비트는 순정 내비가 푸는 방법을 기준으로 다시 적은 것이고, REVIA와 다른 자리는 순정을 따랐습니다. 엑센트·스타렉스·기아를 지원하지 않는 이유(`docs/OTHER_CARS_ko.md`)도 REVIA의 기록에서 가져왔습니다.

## 진단 요청 (모드 22)

`ObdLive`의 시험 요청(엔진·변속기 모드 22 데이터 식별자)은 [OBDb/Hyundai-i30](https://github.com/OBDb/Hyundai-i30)의 신호 정의(CC BY-SA 4.0)를 보고 어떤 식별자를 물어볼지 골랐고, 응답은 원본 그대로 기록합니다. **7DCT 클러치 온도**(변속기 `22 01A4`)는 그 정의의 바이트 위치와 식(16비트, ×2 − 40 °C)을 따라 해석하며, 우리 차의 응답으로 위치와 홀수·짝수 구분을 확인했습니다(`i30pd_port/OBD_PROBE.md`). 타이어 온도 시험 요청(`22 C00B`, `21 06`)은 같은 프로젝트의 형제 차종 정의(OBDb Kia-Ceed 등, CC BY-SA 4.0)를 참고했습니다. 정의 파일 자체는 이 레포에 넣지 않았습니다.

## 택시 요금표와 사업구역 경계

택시 미터기의 시·도별 중형 요금은 전국개인택시운송사업조합연합회의 [시, 도별 개인택시 요금현황](https://gntx.kr/information/information_02_1.php)(2026-11-04에 읽음)의 숫자를 `TaxiTariff`에 옮긴 것입니다. 사업구역 경계(`TaxiZoneData`, `scripts/taxi_zones.py`로 생성)는 통계청 통계지리정보서비스(SGIS, https://sgis.kostat.go.kr)가 공공누리 제1유형으로 개방한 행정구역 경계를 [vuski/admdongkor](https://github.com/vuski/admdongkor)가 가공한 것(CC BY 4.0, `sgg_20261001`)을 시·군 단위로 합치고 200 m로 단순화한 것입니다.

택시 미터기의 말(`TaxiHorse`)은 원작(reikop/veloster-n-dashboard, 커밋 09c83c9c)의 벡터를 옮긴 것입니다. 원작자가 사용자에게 받은 [중앙산전 Pro-1 작동 GIF](https://mblogthumb-phinf.pstatic.net/MjAyMTEyMDVfMTcx/MDAxNjM4NjgxMjcxMzQ0.EXwRQOAokCkHcuZ47A5JyNqVBYbP40VsGmgpnWn0goYg.DizY9FjHPc7jJZA6gMXqSOdP-y0LtNyNxH6nONiE7U4g.GIF.you_are_noob/KFASA.gif?type=w966)(SHA-256 `9c5c271324711989061f087e0afc78a96735e25aafc8efc4895a6e3ead3e4db6`)의 말 다섯 자세를 선으로 따라 그렸습니다. 이 레포에는 GIF나 거기서 잘라 낸 그림(원작의 `pro1.png`·`stride.png`)을 넣지 않았고, 앱이 선으로만 그립니다. 예전의 점 말(갤럽 영상에서 딴 48×28 점)은 지웠습니다.

## 후방 보기

후방 보기(`RearPip`·`RearBox`·`RearStock`)와 카메라 버튼은 원작(reikop/veloster-n-dashboard, 커밋 679fa54c·97329c37·2144cb42, MIT)의 `RearPip`·`RearPipPolicy`·`RearPipInput`을 옮겨 고친 것입니다. 여는 조건(`RearGate`)과 카메라 반납 감시는 이 포크에서 더했습니다.

## 사용자 기여 엔진 소리

엔진 사운드의 **사용자 기여** 다섯 가지 소리와 거기에 쓰인 자료(녹음 조각, 잰 표, `user_v6.bin`)는 인치범 님이 직접 만들어 **GPL-3.0으로 기여**했고, 공개를 허락했습니다(2026-12-28 확인). 소리 코드(`User*.java`)는 받은 것을 이름만 바꿔 그대로 옮겼습니다.

엔진 소리 기여: 인치범

## 플로팅 창 끌어서 크기 조절

플로팅 창 끌어서 크기 조절: 동현 님 제안, v1.36.0 MIT 버전 기반. 손잡이와 배율 계산(`FloatResize`)과 `FloatService`의 편집 부분은 제안 코드를 바탕으로 이 레포에 맞게 다시 썼습니다.

## 서킷 지도

서킷 화면의 국내 서킷 6곳(인제 스피디움, 코리아 인터내셔널 서킷 풀코스·상설, 태백 스피드웨이, AMG 스피드웨이, 포천 레이스웨이) 트랙 선은 © [OpenStreetMap](https://www.openstreetmap.org/copyright) 기여자 자료이며 ODbL 1.0을 따릅니다. 이 자료로 만든 `shared/src/com/veloster/vehicle/CircuitData.java`(`scripts/circuits.py`로 생성)는 이 레포의 다른 파일과 달리 ODbL로 배포합니다. 인제의 출발선은 2025 슈퍼레이스 6라운드 공식 서킷맵에 표시된 컨트롤라인 위치를 OSM 트랙 위에 옮긴 것이고, 태백·AMG 스피드웨이는 사용자가 보내 준 서킷맵(태백 10번과 1번 사이 직선 가운데, AMG 17번과 1번 사이 직선)의 출발선을, KIC 풀코스는 OSM의 결승선 표시, 나머지는 피트 옆 직선 가운데로 추정한 위치입니다.

## 와인딩 도로 지도

와인딩 화면의 도로 6곳(중미산, 한계령, 구룡령, 말티재, 정령치, 지안재·오도재) 선은 © [OpenStreetMap](https://www.openstreetmap.org/copyright) 기여자 자료이며 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/)을 따릅니다. 이 자료로 만든 `shared/src/com/veloster/vehicle/WindingData.java`(`scripts/winding.py`로 생성, 쓴 길(way) 번호는 스크립트의 표)는 이 레포의 다른 파일과 달리 ODbL로 배포합니다. 어느 도로를 어디서 어디까지 볼지와 구간을 나눈 자리는 원작(reikop/veloster-n-dashboard, MIT)을 따랐습니다.

## 아케이드 화면의 차 그림

8비트 아케이드 화면의 i30 N 뒷모습(`ArcadeCarFrames`)은 Sketchfab의 3D 모델 [hyundai i30 n](https://sketchfab.com/3d-models/hyundai-i30-n-90c3bd24390b46299cf01c16d5e8091f)(amogusstrikesback2, CC BY 표시)을 13개 각도로 그린 뒤 앱 팔레트의 도트 표(각도마다 81×41칸)로 줄인 것입니다. 이 화면에는 모델 파일과 텍스처를 넣지 않았습니다(내 차 화면이 쓰는 변환본은 아래 "내 차 화면의 3D 모델"). 모델 설명에 따르면 게임에서 가져온 모델이라 원래 권리자가 따로 있을 수 있습니다. 권리자가 요청하면 이 그림을 빼겠습니다.

## 람다 화면 글꼴

람다 화면(Λ 계기)의 글자는 Chakra Petch(Medium·Bold)로 그립니다. Copyright 2018 The Chakra Petch Project Authors (https://github.com/m4rc1e/Chakra-Petch), SIL Open Font License 1.1. 글꼴 파일은 `apps/dashboard/res/raw/`에, 라이선스 전문은 `i30pd_port/licenses/ChakraPetch-OFL.txt`에 있습니다. 글꼴은 고치지 않고 그대로 앱에 넣었습니다.

## 에코 화면의 차 그림

에코 화면 배기구 보기의 차(뒷범퍼 왼쪽 아래)는 3D 모델 "hyundai i30 n"(amogusstrikesback2, https://sketchfab.com/3d-models/hyundai-i30-n-90c3bd24390b46299cf01c16d5e8091f)을 렌더한 그림이며 CC BY 4.0(https://creativecommons.org/licenses/by/4.0/)을 따릅니다. 바꾼 점: 번호판을 숨기고 차체를 회색으로 칠해 낮은 뒤쪽 시점에서 렌더했고, 차체 부분만 따로 떼어 앱이 차량 색을 곱해 입힙니다(`apps/dashboard/res/raw/eco_car_rear.png`, `eco_car_paint.png`). 아케이드 화면과 같은 모델이라 같은 사정(게임에서 가져온 모델일 수 있음)이 있고, 권리자가 요청하면 이 그림을 빼겠습니다.

## 엔진 사운드: 안내·통화 양보

`SoundYield`(안내·통화 양보, 속도 따라 키우기)는 [jihoon-seo/de22ev-ves](https://github.com/jihoon-seo/de22ev-ves)(`0561cae`, MIT, Copyright (c) 2026 Jihoon Seo)의 `AudioPolicy`·`SharedChannel`·`GainEnvelope.speedBoost`를 옮긴 것입니다. 마이컴 리스너 번호와 스트림 종류는 우리 펌웨어(V141)에 맞게 바꿨고, 출력 필터와 EV 엔진 모델은 뺐습니다. [`LICENSE-MIT.txt`](LICENSE-MIT.txt)에 있는 것과 같은 MIT 허가 문구가 이 저작권 표시와 함께 이 파일들에도 적용됩니다.

## 엔진 사운드: 4기통 터보 · 물리 모델

`LoopEngine`(크랭크 위상 정렬 루프 재생, 로그 rpm 크로스페이드, 부하 층)은 [jihoon-seo/de22ev-ves](https://github.com/jihoon-seo/de22ev-ves)(`3385503`, MIT, Copyright (c) 2026 Jihoon Seo)의 `ves.core.PackVoice` 방식을 11.025 kHz에 맞게 다시 쓴 것입니다. [`LICENSE-MIT.txt`](LICENSE-MIT.txt)에 있는 것과 같은 MIT 허가 문구가 이 저작권 표시와 함께 이 파일에도 적용됩니다.
내장 루프(`apps/dashboard/assets/engineloops`)는 같은 레포의 `tools/render`(DasEtwas/enginesound의 자바 이식, MIT, Copyright (c) 2020 DasEtwas)로 `engines/i4t.txt`를 44.1 kHz로 렌더하고 `scripts/engine_loop_pack.py`로 11.025 kHz로 바꾼 것이며, 렌더한 소리는 CC0 1.0(퍼블릭 도메인)입니다. 녹음이 아닙니다.

## 엔진 사운드: 차분한 순정+

조각(`apps/dashboard/assets/engineexhaust`)은 `scripts/exhaust_loop_pack.py`가 점화 펄스와 배기관 계산으로 만든 것입니다. 녹음이나 다른 곳의 음원은 쓰지 않았습니다. 재생은 위 `LoopEngine`을 씁니다.

## 설정 → 글꼴

글꼴 관리(`FontFile`·`SystemFonts`·`BundledFonts`·`FontManager`, `tests/SystemFontsTest.java`, [`docs/FONTS.md`](docs/FONTS.md))는 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(`3e86fea`·`abccbd4`, MIT)의 것을 옮겼습니다. 화면은 이 레포의 설정 모양으로 다시 그렸고, i30 PD에서만·확인한 amossu와 system_fonts.xml에서만 바꾸도록 막는 검사를 더했습니다.

앱 포함 글꼴(`apps/dashboard/assets/fonts/`: Asta Sans·프리텐다드, 나머지는 글꼴 팩 `fontpack/fonts/` → `i30pd-fonts.zip`; 글꼴 데이터는 고치지 않음, 원작과 같은 파일): SIL Open Font License 1.1(전문은 같은 폴더의 `OFL-*.txt`) — Asta Sans, Copyright 2024 The Asta Sans Project Authors([42dot/Asta-Sans](https://github.com/42dot/Asta-Sans) `fonts/ttf/`, 커밋 `69ecccd`); 프리텐다드, Copyright (c) 2021 Kil Hyung-jin, Reserved Font Name Pretendard([orioncactus/pretendard](https://github.com/orioncactus/pretendard), npm 1.3.9); 나눔스퀘어 네오, Copyright 2022 NAVER Corp.([네이버 글꼴 모음](https://hangeul.naver.com/font) 배포 zip); 나눔손글씨 펜·붓, Copyright (c) 2010 NHN Corporation, Reserved Font Name Nanum 외([google/fonts](https://github.com/google/fonts) `ofl/`); 서툰이야기(Poor Story), Copyright (c) YoonDesign Inc.(google/fonts `ofl/poorstory`). 그 밖의 조건(원문은 `LICENSE-*.txt`) — 부산단디고딕·명조·손글씨, Copyright © Busan Metropolitan City([부산시 누리집](https://www.busan.go.kr/bhbusan), 부산시 전용서체 조건: 무료 사용, 판매·배포 대가 청구 금지); 이서윤체, Copyright (c) 2021 Heungkuk Life Insurance Co., Ltd.([산돌구름](https://www.sandollcloud.com/free-font/17229/LeeSeoyun), 무료·상업 사용 가능, 판매·수정 재배포 금지). 이 두 조건은 앱에 함께 넣는 무료 배포를 명시적으로 다루지 않으며, 파일은 이름만 영문으로 바꿨습니다. 권리자가 요청하면 그 글꼴을 빼겠습니다.

## 레트로 계기판

레트로 9종의 대시보드 바탕(`apps/dashboard/assets/retro/`)은 원작(reikop/veloster-n-dashboard)에서 가져왔으며, 원작 NOTICE에 따라 1980년대 자동차 내장재에서 영감을 받아 OpenAI 이미지 생성 도구로 만든 그림입니다. 계기 테두리·표시창·눈금·수치·경고등은 앱이 그립니다. 아홉째 모습 VFD의 유리판(`teal.jpg`)도 원작의 것(원작 커밋 `278aacd`, MIT, 같은 원작 NOTICE)이고 배치와 글자는 이 레포에서 새로 만들었습니다.

## 기어 음성

기어 음성 낱말 24개(`apps/dashboard/res/raw/gear_ko_*.pcm`의 "주차·후진·중립·전진·수동·일단~칠단", `gear_en_*.pcm`의 "Park·Reverse·Neutral·Drive·Manual·First~Seventh")는 사람의 녹음이 아니라 음성 합성 모델 [Qwen3-TTS-12Hz-0.6B-CustomVoice](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-0.6B-CustomVoice)(리비전 `85e237c1`, Copyright 2026 Alibaba Cloud, [Apache License 2.0](https://github.com/QwenLM/Qwen3-TTS/blob/main/LICENSE))에 들어 있는 한국어 기본 목소리 Sohee로 이 프로젝트가 만든 것입니다. 다른 사람의 목소리를 본뜨지 않았습니다. 모델과 그 코드는 이 레포와 APK에 들어 있지 않습니다. 만든 방법은 `scripts/gear_voice.py`에 있고, 만든 소리 파일은 이 레포의 코드와 같은 GPL-3.0-only로 배포합니다.

## 카세트 덱

카세트 몸체·빈 데크 안쪽(`well.jpg`)·VU 미터 배경·금속 키·재생 표시창(`apps/dashboard/assets/deck/`)은 원작에서 가져왔으며, 원작 NOTICE에 따라 OpenAI 이미지 생성 도구로 만든 그림입니다. 릴·테이프·눈금·바늘·버튼 기호·곡 정보는 앱이 그리고, 앨범 표지는 재생 소스가 주는 그림입니다. 새 데크 5종(`DeckFace`, 12-26)의 앞판·덮개는 이 레포에서 코드로 새로 그렸고 실제 제품의 상표·모델명·사진은 없습니다. 그림을 격자로 휘어 카세트 문을 여는 방법은 원작 커밋 `f8a2a237`(MIT)을 참고했습니다. 테이프 소리(`tape_out.pcm`·`tape_in.pcm`)는 이 레포에서 계산으로 만든 소리이며 녹음이 아닙니다.

## N앰프 장면

N앰프의 움직이는 장면 8종(`AmpScenes`)은 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(`c73e6d3b` `RetroScenes`, MIT)를 옮긴 것이며, 미로의 벽·빛줄기 회로·튕기는 테이프는 새로 그렸습니다. 영상이나 그림 파일 없이 코드로 계산합니다.

## 카오디오

카오디오 화면의 구성과 음량 조절 방식(`VehicleVolume`·`MicomVolume`·`KnobDrag`)은 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(`89d5adef`·`4c1937d4`, MIT)를 참고해 옮겼습니다. 앞판 6종은 이 레포에서 코드로 새로 그렸고 원작의 앞판 그림은 넣지 않았습니다. 실제 제품의 상표·모델명·사진은 없습니다.

## 네온 드라이브 · 내 차

네온 드라이브(`apps/neondrive/src/`: `DriveSignals`·`DriveModel`·`NeonRenderer`·`NeonView`·`RoadRenderer`·`PixelFont`·`SolarClock`·`Theme`, `tests/NeonDriveTest.java`, `tests/neondrive-preview/`)와 내 차(`apps/dashboard/src/com/veloster/car3d/`, `tests/Car3DTest.java`, `scripts/car3d_model.py`·`scripts/car3d_backdrops.py`)는 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(`7de6571`, MIT)의 것을 옮겼습니다. i30 PD에서는 원작의 벨로스터 N hscand 해석 대신 계기판의 `Telemetry` 값을 쓰고(`PdSignals`), 네온 드라이브의 차는 원작의 AI 생성 벨로스터 N 그림 대신 아케이드 화면의 i30 N(`ArcadeCarFrames`, 위 "아케이드 화면의 차 그림")으로 그리며, 차 색은 계기판의 차량 색을 따릅니다. 따로 실행하는 네온 드라이브 앱은 넣지 않았습니다.

### 내 차 화면의 3D 모델 (CC BY 4.0)

계기판 `내 차` 화면의 차 모델 `apps/dashboard/assets/car3d/`(`i30n.bin`·`lamp_base.png`·`lamp_glow.png`)은 아케이드·에코 화면과 같은 3D 모델을 `scripts/car3d_model.py`로 변환한 2차 저작물입니다.

This work is based on "hyundai i30 n" (https://sketchfab.com/3d-models/hyundai-i30-n-90c3bd24390b46299cf01c16d5e8091f) by amogusstrikesback2 (https://sketchfab.com/amogusstrikesback2) licensed under CC-BY-4.0 (http://creativecommons.org/licenses/by/4.0/)

바꾼 점: 전조등 빛줄기·렌즈 플레어 판·테일램프 그림 판 제거, 앞뒤 번호판을 앱이 그리는 판으로(빈 판 또는 사용자가 넣은 글자, 앞 번호판 가장자리는 그릴 검정), 차체·타이어·휠 텍스처를 정점 색으로 굽기, 도장 면 표시(앱이 차량 색으로 칠함), 바퀴·캘리퍼 분리, 램프 분류(테일램프 렌즈를 잘게 나눔), 방향지시등·미등·보조 제동등 빛 색 바꿈. 램프·크롬 부품 텍스처만 그림으로 남겼습니다. 이 파일들은 GPL이나 MIT가 아니라 CC BY 4.0을 따르며 조건은 같은 폴더의 `LICENSE.txt`에 있고, 화면에도 모델 이름·작성자·라이선스를 표시합니다. 변환 스크립트 자체는 이 레포의 코드와 같은 라이선스입니다. 아케이드 화면과 같은 사정(게임에서 가져온 모델일 수 있음)이 있어 권리자가 요청하면 빼겠습니다. 비공식 모델이며 현대자동차가 만들거나 승인한 것이 아닙니다. 같은 폴더의 배경 파노라마 `bg_*.jpg`는 `scripts/car3d_backdrops.py`가 절차적으로 그린 것(사진·외부 그림 없음)으로 이 레포의 코드와 같은 라이선스입니다.

### 내 차 화면의 벨로스터 모델 (CC BY-NC-SA 4.0)

**앱에 들어 있지 않고 따로 받는 파일입니다.** 차종이 벨로스터(JS)일 때 `내 차` 화면이 쓰는 `modelpack/veloster/`(`js.bin`·`lamp_base.png`·`lamp_glow.png`)은 아래 모델을 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)가 변환한 파일을 `scripts/car3d_veloster.mjs`로 다시 줄인 2차 저작물입니다. `scripts/modelpack.py`가 `i30pd-veloster-3d.zip`으로 묶고, 앱은 크기와 SHA-256이 맞는 파일만 씁니다(`ModelPack`). 라이선스 전문: https://creativecommons.org/licenses/by-nc-sa/4.0/legalcode

"2022 Hyundai Veloster N" (https://sketchfab.com/3d-models/2022-hyundai-veloster-n-d85ea2322d814899ad5905210f2c0e5a) by Ddiaz Design (https://sketchfab.com/ddiaz-design), licensed under CC BY-NC-SA 4.0 (http://creativecommons.org/licenses/by-nc-sa/4.0/)

바꾼 점: 원작에서 미터 단위로 변환, 엔진룸과 차체 면 줄임, 텍스처를 정점 색으로 굽기, 바퀴·캘리퍼·문·후드·트렁크·미러 분리, 번호판 더함, 램프 분류. 이 포크에서 삼각형을 121,052개에서 48,360개로 줄이고 움직이는 부위 번호를 바꿈. 이 폴더의 세 파일은 앱 코드의 라이선스(MIT·GPL) 대상이 아니며 CC BY-NC-SA 4.0(저작자 표시, 비영리, 같은 라이선스로 공유)을 따릅니다. 이 조건은 그 폴더의 모델 파일에만 적용되고 이 레포의 코드에는 적용되지 않습니다. 조건은 같은 폴더의 `LICENSE.txt`에 있고, 화면에도 모델 이름·작성자·라이선스·주소·고친 내용을 표시합니다. 변환 스크립트 자체는 이 레포의 코드와 같은 라이선스입니다. 원래 권리자가 따로 있을 수 있어 권리자가 요청하면 빼겠습니다. 비공식 모델이며 현대자동차가 만들거나 승인한 것이 아닙니다.

## 내비 패치 (dexlib2)

내비 패치(`com.veloster.navipatch`, 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) 76f968f·80e1dcc·9d73c74·6c8f2ee, MIT)는 차 안에서 순정 내비를 고칠 때 dexlib2 2.5.2(smali 프로젝트, Copyright (c) 2010 Ben Gruver 외, BSD 3-Clause, `third_party/dexlib2/LICENSE-smali.txt`)와 Guava 27.1-android·failureaccess 1.0.1(Copyright Google, Apache License 2.0, `third_party/dexlib2/LICENSE-apache-2.0.txt`)을 씁니다. jar는 고치지 않고 `third_party/dexlib2/`에 넣었으며, 빌드가 쓰는 부분만 계기판에 들어갑니다. 순정 내비 코드는 저장소·배포물에 들어가지 않고, 차에 있는 파일로 차 안에서 만듭니다. 그렇게 만든 내비 APK에는 현대자동차의 코드가 들어 있으므로 GPL로 배포할 수 없습니다. 다른 사람에게 주지 마세요. 세 jar의 소스: [dexlib2](https://repo1.maven.org/maven2/org/smali/dexlib2/2.5.2/dexlib2-2.5.2-sources.jar), [Guava](https://repo1.maven.org/maven2/com/google/guava/guava/27.1-android/guava-27.1-android-sources.jar), [failureaccess](https://repo1.maven.org/maven2/com/google/guava/failureaccess/1.0.1/failureaccess-1.0.1-sources.jar).

## 내비 알림 (OSD)·안내 카드

설정 → 내비의 알림·회전 카드(`NaviOsd`·`NaviOsdRequest`·`OsdArt`·`OsdSkin`·`NaviTurn`)는 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) 32729a1·67b640f·0e8a0be(MIT)에서 가져와 i30 PD 화면 번호에 맞췄습니다. 안내 카드(`NaviHud`)는 원작 `NaviTurnCard`(7b342f2·42616f3·4246592)와 합쳐, 회전은 패치 값이 있으면 그것을, 없으면 이 포크의 `Tbt`(클러스터 서비스 dump)를 씁니다. 차선·앞길 지도·제한속도·카메라(`NaviLanes`·`NaviSafety`·`RoadAhead`)도 원작에서 가져왔습니다.

네온 드라이브·8비트·아케이드·LED 매트릭스 모양의 글자는 갈무리(Galmuri11 Bold 2.40.3)로 그립니다. Copyright © 2019–2025 Lee Minseo ([quiple/galmuri](https://github.com/quiple/galmuri), npm `galmuri`), SIL Open Font License 1.1. 글꼴 파일은 고치지 않고 `apps/dashboard/assets/pixel/`에 넣었으며 전문은 같은 폴더의 `OFL-Galmuri.txt`입니다.

## 클래식 입체 그림

클래식 화면의 입체 모습(`apps/dashboard/assets/dial3d/`, 폰 앱 `apps/seconddisplay/dial3d/`)은 이 프로젝트가 직접 만든 3D 형상을 Blender로 구운 그림입니다. 형상·재질·조명은 모두 `scripts/classic_dial_render.py`에 있고(남의 모델·사진·상표 없음), `scripts/classic_dial_pack.py`가 앱 그림으로 바꿉니다. 라이선스는 이 레포의 코드와 같습니다.

## 드래그 신호등 그림

드래그 화면의 신호등(`apps/dashboard/assets/drag/`, 폰 앱 `apps/seconddisplay/drag/`)은 이 프로젝트가 직접 만든 3D 형상을 Blender로 구운 그림입니다. 형상·재질·조명은 모두 `scripts/drag_tree_render.py`에 있고(남의 모델·사진·상표 없음), `scripts/drag_tree_pack.py`가 앱 그림으로 바꿉니다. 라이선스는 이 레포의 코드와 같습니다.

## 컴파일용 선언과 순정 프레임워크

`compile-stubs/`와 `apps/dashboard/navi-bridge/stubs/`는 컴파일에만 쓰는 최소한의 클래스·메서드 선언으로 직접 썼고, 제조사 구현은 없으며 APK에 들어가지 않습니다. 앱은 실행할 때 차에 이미 있는 안드로이드와 순정 프레임워크를 부릅니다. 이 라이선스는 그 순정 소프트웨어에 대한 권한을 주지 않습니다.

## 인터넷에서 받는 자료 (배포물에 없음)

- 녹음 엔진음 음원팩(NEMESIS, AGPL-3.0): 사용자가 누르면 [원작 릴리스](https://github.com/reikop/veloster-n-dashboard/releases/tag/v1.19.6)에서 라이선스·출처 파일과 함께 받습니다.
- 폰 앱: 목적지 검색 [Photon](https://photon.komoot.io)(© OpenStreetMap 기여자, ODbL), 날씨 [Open-Meteo](https://open-meteo.com)(CC BY 4.0, 무료 API는 비상업용), 가사 LRCLIB, 앨범 아트 iTunes Search API(권리는 각 권리자).
- 설치기: Google Platform-Tools·USB 드라이버, smali·baksmali 2.5.2(BSD), apksig 8.3.0(Apache 2.0)을 각 배포처에서 받습니다.

## 설치 안내 페이지

`docs/install/`의 3D 그림은 [three.js](https://github.com/mrdoob/three.js) 0.188.0(MIT, Copyright 2010-2026 Three.js Authors)을, 화면 연습은 [TeaVM](https://teavm.org)(Apache 2.0)으로 옮긴 앱 코드를 씁니다. 글꼴은 Pretendard를 줄이고 이름을 뺀 것과 Chakra Petch(OFL 1.1), Roboto·Droid Sans Mono(Apache 2.0)입니다.

## 이 레포에 넣지 않은 것

- 현대자동차 순정 펌웨어, 순정 앱, 그 디컴파일 결과. 문서의 "PD 펌웨어 대조"는 공개된 펌웨어를 받아 확인한 사실(클래스·액티비티 이름 등)만 적은 것입니다.
- 순정 시스템 앱을 수정·재서명하는 i30 PD용 도구, 펌웨어 업데이트 검증값을 다시 만드는 도구. 루트의 `menu-entry/`는 원작이 배포한 벨로스터 N용 메뉴 연결 도구 그대로이며 i30 PD에서는 확인하지 않았습니다.
- 원작 드래그 화면의 바탕 그림(`drag/strip.jpg`)과 신호등 그림. 원작 NOTICE에 출처가 없어 넣지 않았고, 신호등은 이 프로젝트가 직접 만든 그림입니다(위 '드래그 신호등 그림').
- 원작 N 에이펙스 타이어 탭의 차 그림(`tyres/top.png`·`side.png`). 원작 NOTICE상 OpenAI 이미지 생성 도구로 만든 그림이지만 벨로스터 N을 그린 것이라 넣지 않았고, 위에서 본 차 모양은 앱이 직접 그립니다.
- 서명용 개인키. APK는 원작 배포본과 같은 공개 AOSP platform 테스트 인증서로 서명했습니다. 이 인증서는 배포자 신원을 증명하지 않으니, 릴리스의 SHA-256과 받은 파일을 대조하세요.

## 상표

Hyundai, i30, Veloster, N, D-Audio 등은 각 권리자의 상표이며 대상 차량·기기를 설명하려고 썼습니다. 이 프로젝트는 현대자동차의 공식 앱이 아니고 승인받은 제품도 아닙니다. 패키지 이름 `com.veloster.*`는 원작에서 그대로 쓴 것입니다.

## 면책

차량 값은 내비가 받는 데이터를 읽기만 하고 차에 쓰지 않습니다. 그래도 순정 시스템에 앱을 설치하는 일이므로 보증·AS 불이익, 오작동, 그 밖의 결과는 사용자 책임입니다. 표시값은 참고용이며 차량 계기판·경고등을 대신하지 않습니다.
