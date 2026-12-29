# i30 PD Dashboard

> **이 문서는 정식(`main` 브랜치, [Releases](https://github.com/sung9155/i30-pd-dashboard/releases/latest)의 Latest) 기준입니다.** 새 기능을 먼저 넣는 테스트 빌드는 [`beta`](https://github.com/sung9155/i30-pd-dashboard/tree/beta) 브랜치와 태그 `test`에 있습니다.

현대 i30 PD 순정 내비(D-Audio Plus)에 올리는 실시간 계기판 앱입니다. 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(벨로스터 N용, MIT)를 포크해 i30 PD(1.6 T-GDI · 7단 DCT · 6단 수동, 디젤은 일부)에 맞게 옮기고 화면을 더했습니다. 좋은 바탕을 공개해 준 원작자 reikop 님께 감사드립니다. 원작에서 가져온 기능은 아래에 **[원작]** 으로 표시했습니다.

차 값은 내비가 원래 받고 있는 차량 데이터를 읽어서 보여 줍니다. 일부 값(유온·DCT 클러치 온도 등)과 고장코드는 진단 **읽기** 요청으로 받고, 차 설정을 바꾸거나 지우는 명령은 보내지 않습니다.

![레이스 화면](i30pd_port/app/screens/4c_race.png)

> **현대자동차 공식 앱이 아닙니다.** 순정 시스템에 앱을 설치하는 작업이라 보증·AS에서 불이익이 있을 수 있고, 책임은 사용자에게 있습니다. 주행 중에는 화면을 조작하지 마세요. 7단 DCT · 6단 수동, 블루링크 있는/없는 내비에서 확인했지만 차와 내비 빌드에 따라 다를 수 있습니다.

## 설치 (요약)

자세한 순서와 문제 해결은 [`INSTALL.md`](INSTALL.md)에 있습니다.

1. [최신 릴리스](https://github.com/sung9155/i30-pd-dashboard/releases/latest)에서 PC에 맞는 설치기를 받습니다: `i30pd-installer-windows.zip` · `i30pd-installer-mac.zip` · `i30pd-installer-linux.zip`(리눅스·라즈베리파이). 노트북이 없으면 안드로이드 폰용 `i30pd-installer-android.apk`(OTG)도 있습니다.
2. ZIP을 풀고 맨 위의 **`i30 PD 설치`** 를 더블클릭하면 창 설치기가 뜹니다. 번호 메뉴 · 삭제 · 진단 기록 스크립트는 옆 `files` 폴더에 있고, 창에 같은 단추가 있습니다.
   - Windows: ZIP 맨 위에는 예전 설치기가 스스로 업데이트할 때 쓰는 `install.ps1` · `설치.cmd`도 들어 있는데, `i30 PD 설치`를 처음 열면 저절로 지워져 `i30 PD 설치`와 `files`만 남습니다.
   - 맥: 맨 위에는 `i30 PD 설치`만 있고 나머지는 `files` 폴더에 있습니다. 2026-11-29 이전에 받은 맥 설치기는 새 ZIP을 받아 주세요.
3. 차 화면에서 **엔지니어 모드 → Factory Test**로 USB 디버깅을 켭니다(창 설치기에 순서와 세 줄 코드가 나옵니다). USB 디버깅은 **시동마다 직접 켭니다**. 시동을 껐다 켜면 저절로 꺼집니다 (계기판 '시동 때 USB 디버깅 켜기'가 꺼져 있을 때).
4. USB **A–A 데이터** 케이블로 차와 PC를 잇고 [설치]를 누릅니다(C–C 케이블은 인식되지 않았습니다). [설치할 버전]은 처음이면 **정식**을 그대로 둡니다. 테스트는 새 기능이 먼저 들어가고 대부분 실차 확인 전입니다.
5. 차 화면에 '내 앱'이 뜨면 [바로가기 버튼] → [버튼 + 알림] → [저장]. 홈 가장자리의 속도계 그림 버튼으로 엽니다. ☆ 버튼으로 여는 설정도 '내 앱'에 있습니다.

**다음 업데이트는 USB 메모리로** 할 수 있습니다(노트북을 차에 잇지 않음). 창 설치기의 [USB 업데이트 메모리 만들기]가 USB 메모리에 `i30-update` 폴더를 넣어 주고, 차에 꽂으면 '내 앱'이 설치를 묻습니다. 차는 **FAT32 USB 메모리만** 읽습니다. 자세한 내용: [`docs/USB_UPDATE.md`](docs/USB_UPDATE.md).

<table>
<tr>
<td width="50%"><img src="i30pd_port/app/screens/installer_window.png" alt="창 설치기"><br><b>창 설치기</b> (Windows) — 차에서 할 일, 설치할 버전, 설치·삭제·진단 기록·USB 업데이트 메모리</td>
<td width="50%"><img src="i30pd_port/app/screens/myapps_home.png" alt="내 앱"><br><b>'내 앱' 1.38</b> [원작] — 계기판 열기, 바로가기 버튼, ☆ 버튼 · 계기판에서는 ☆ 원래 기능, MODE 버튼, USB 디버깅, USB 업데이트(USB 메모리가 꽂혔을 때만 확인), 부팅 때 순정 방해 줄임. 배터리 통계 자동 정리는 v1.26.4에서 멈춤(정리 뒤 순정이 파일을 더 크게 다시 씀), 대신 손상된 순정 배터리 통계 파일(머리값 이상)만 시동 끌 때 한 번 지움 (에뮬레이터 화면)</td>
</tr>
</table>

## 화면

화면은 40가지입니다. 아래 그림은 PC에서 실제 앱 그리기 코드에 우리 차 주행 기록을 흘려 그린 것입니다(가짜 값 없음, 네온 드라이브는 원작의 미리보기 도구). 화면별 설명은 [`TABS.md`](i30pd_port/app/TABS.md)에 있습니다.

<table>
<tr>
<td width="50%"><img src="i30pd_port/app/screens/1_overview.png" alt="전체 조망"><br><b>전체 조망</b> [원작] — 값 20칸, 칸을 누르면 숫자·막대·원호, 길게 눌러 순서·크기·켜고 끄기</td>
<td width="50%"><img src="i30pd_port/app/screens/2_f1.png" alt="F1"><br><b>F1</b> [원작] — 큰 단수, 변속 LED, 페달·브레이크</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/9a_cluster_classic.png" alt="클래식"><br><b>클래식</b> — 계단 회전 곡선, 길게 눌러 칸 바꾸기, 모습 4종</td>
<td><img src="i30pd_port/app/screens/9t_cluster_analog.png" alt="아날로그"><br><b>아날로그</b> — 원형 바늘, 눌러서 5가지 모습</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/9r_tacho_cruise.png" alt="RPM"><br><b>RPM</b> — 다운시프트 목표 타코미터, 모습 5종(좌우 절반 탭)</td>
<td><img src="i30pd_port/app/screens/9p_manual_e_4th80_match.png" alt="람다"><br><b>람다</b> — Λ RPM·속도계, 6MT 레브매칭, 모습 3종</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/9u_cluster_neon.png" alt="신스웨이브"><br><b>신스웨이브</b> — 사이버펑크 네온, 모습 2종</td>
<td><img src="i30pd_port/app/screens/9v_retro8_style0.png" alt="레트로 9종"><br><b>레트로 9종</b> [원작] — 80년대 디지털 계기판 9가지, 오른쪽·왼쪽 절반을 눌러 다음·이전 스타일</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/neon_drive.png" alt="네온 드라이브"><br><b>네온 드라이브</b> [원작] — 실제 속도·핸들·등화를 따라가는 도트 화면</td>
<td><img src="i30pd_port/app/screens/9v_maint_change.png" alt="정비"><br><b>정비</b> — 소모품 교환 주기, 타이어, 배터리</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/9q_eco_cruise.png" alt="에코"><br><b>에코</b> — 연비·연료비 택시 미터</td>
<td><img src="i30pd_port/app/screens/9d_cluster_taxi.png" alt="택시"><br><b>택시</b> — 지역 요금표 미터기, 모습 2종</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/9g_cluster_8bit_chase.png" alt="아케이드"><br><b>아케이드</b> — 핸들에 따라 휘는 길, 정차 중 미니 게임</td>
<td><img src="i30pd_port/app/screens/4d_records.png" alt="기록"><br><b>기록</b> — 0→100·60→100·80→120·100→0·400 m</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens/9_cluster_list.png" alt="화면 목록"><br><b>화면 목록</b> — 상단 바 ▦ 단추</td>
<td><img src="i30pd_port/app/screens/9_settings_screens.png" alt="설정"><br><b>설정 → 화면</b> — 노란 선 위가 상단 바 즐겨찾기</td>
</tr>
<tr>
<td><img src="i30pd_port/app/screens_power/p_tab4.png" alt="출력·토크"><br><b>출력·토크</b> — 이 차가 낸 출력·토크 곡선과 풀가속 기록 (4탭, 좌우 탭으로 이동)</td>
<td><img src="i30pd_port/app/screens/4c_race_tbt.png" alt="길안내 띠"><br><b>길안내 띠</b> — 순정 내비 안내를 모든 화면 위에 (그림의 거리 · 시간은 예시)</td>
</tr>
</table>

그 밖의 화면: 게이지 · 그래프 [원작], 퍼포먼스 · 레이스 · 쇼, 레트로 · 랠리 · 80년대 · HUD · 8비트 · G 원 · 야간(모습 4종) · 드래그 · 엔진 · 카세트 · 워프 · 서킷(국내 6곳 GPS 랩, 랩 기록 저장 · 와인딩 도로 6곳 지도) · 내 차(i30 N 3D 모델, 램프·핸들 연동, v1.25.0에서 반사를 가볍게 해 더 빨라짐) [원작].

**테마 21가지** (설정 → 테마)

![테마 21가지](i30pd_port/app/screens/themes_all.png)

## 기능

- **숫자 자리 고정**: RPM · 속도 · 부스트 등 화면 숫자는 같은 폭의 자리에 그려 좌우로 들썩이지 않습니다.
- **상단 바**: 시계(길게 누르면 12/24시간), 즐겨찾기 화면 탭, 목록 ▦ · 설정 · 집(계기판을 뒤로).
- **설정**: 화면(순서 · 즐겨찾기 · 미사용), 화면 옵션(모드별 강조색 · 화면 전환 · 길안내 · 상단 바 로고), 플로팅(내비 위 작은 창, 모양 20가지 × 색감), 테마, 차 · 번호판, 언어 · 단위(한국어/English · GPS 속도 보정 · 토크 단위 N·m/kgf·m/lb·ft · 경사 단위 %/°), 글꼴 [원작](내비 시스템 글꼴 바꾸기), RPM(변속 목표 · 레드라인 · 변속 알림음, 음량 300 %까지), 엔진 사운드(합성, 기본 꺼짐), 알림음(과속 차임 50~250 km/h · 차임 소리), 진단(고장코드 읽기 · USB 디버깅 · 시험 기록 지우기).
- **후방 보기** [원작] (v1.40.0, 기본 꺼짐, 실차 확인 전): 설정 → 화면 옵션에서 켜면 상단 바에 카메라 버튼이 생깁니다. 주행 중에는 차에 따라 그림이 검게 나올 수 있고 거울을 대신하지 않습니다. 후진하면 바로 닫히고 순정 화면이 나옵니다.
- **QR 신고** (v1.40.0): 설정 → 진단에서 차가 그린 QR을 폰으로 찍으면 앱 · 차 · 내비 버전과 최근 오류가 신고 폼에 채워집니다. 차대번호 · 위치 · 주행거리는 담지 않습니다.
- **기록실**: 제로백 · 구간 가속 · 100→0 제동 · 400 m · 서킷 랩의 종목별 상위 5개.
- **설정 백업**: 내비 저장공간 `i30dashboard/settings.txt`, 다시 설치하면 되돌릴지 묻습니다.
- **'내 앱'** [원작]: 홈 가장자리 `계기판` 버튼, ☆ 짧게 → 계기판(계기판에서는 ☆ 원래 기능) 또는 후방 카메라, 운전대 MODE 짧게 → 계기판 ↔ 고른 앱 또는 후방 카메라, MODE 길게 → '내 앱' 또는 후방 카메라(후방 카메라는 테스트 버전, 실차 미확인), USB 디버깅 켜기/끄기, USB 업데이트, 차에서 앱 삭제.
- **시동 안내 화면 1초 (선택)**: PC 설치기 4번 단추로 순정 안내 화면이 10초 대신 약 1초 뒤 닫힙니다. 내비 소프트웨어 업데이트 전에는 5번 단추로 되돌려야 합니다. 자세한 내용은 [`INSTALL.md`](INSTALL.md#시동-안내-화면-1초-선택).
- **설정 → 내비** [원작]: 내비 알림(OSD) · 안내 카드 · 내비 패치. **알림과 안내 카드는 둘 다 기본 꺼짐**이고, **내비 패치는 자동으로 깔리지 않습니다** — 설정 → 내비 → `패치 설치`를 눌러야만, 정차 중에, 확인 창을 거쳐 이 차의 순정 내비 파일로 만들어 설치합니다(현대 코드는 배포물에 없음). 내비 소프트웨어 업데이트 전에는 설정 → 내비 → [원래대로]로 되돌리세요. 자세한 내용: [`docs/NAVI_PATCH_ko.md`](docs/NAVI_PATCH_ko.md).
- **출력·토크 화면**(다이노 · 견인력 · 파워밴드 · 풀가속 4탭, 화면 오른쪽·왼쪽 절반 탭으로 다음·이전 탭; 곡선·기록은 저장되고 설정 → 진단에서 지움) · **파워 밴드 줄**(레이스 화면 맨 아래 줄 = 설정 → RPM → `레이스 파워 밴드`, 플로팅 창 = `파워 밴드 띠`, 다른 RPM 바 화면 = 설정 → RPM → `RPM 바 토크 음영`, 모두 기본 끔), **순정 내비 길안내 띠**(설정 → 화면 옵션 → `길안내`, 기본 켬).

## 표시되는 값

| 분류 | 값 |
|---|---|
| 엔진 | RPM, 부스트(bar), 부하율, 스로틀 개도, 가속 페달, 점화 시기, 냉각수 · 흡기 온도, 보정 · 마찰 토크, 출력(PS) · 토크(N·m) |
| 변속 | P/R/N/D, D에서 현재 단수, 수동 모드 M1~M7. 6단 수동은 RPM ÷ 속도로 계산한 단수(클러치를 밟는 동안 유지, 중립 N, 후진 R)와 계기판 변속 권장(`▲4`) |
| 주행 | 속도, 횡G · 종G, 요레이트, 조향각 · 조향 속도 · 조향 토크 |
| 제동 | 브레이크 압력, 브레이크 스위치, 전자식 주차 브레이크 |
| 연비 | 순간 연료소모(L/h), 트립 평균 연비(km/L), 주행가능거리 |
| 차체 | 운전석 · 조수석 문, 트렁크, 후드, 와이퍼, 좌우 방향지시등, 전조등, TCS · ESC · ABS 상태 |
| 기타 | 타이어 공기압 4개, 배터리 전압, 주행 모드(ECO/NORMAL/SPORT), 주행거리, 외기 온도, GPS(서킷 · 택시 지역 요금) |
| 진단 읽기 요청 | 연료 잔량, 촉매 온도, 엔진 절대 부하, 유온(엔진 ECU 값), 7DCT 클러치 온도(홀수단 · 짝수단) · 잔량(참고값), 디젤 DPF(포집량 · 차압 · 배기 온도 · 재생 후 거리), 고장코드 |

- **유온**: 이 엔진에는 오일 온도 센서 신호가 버스에 없어서, 엔진 ECU가 진단으로 주는 오일 온도(`22 E001`)를 씁니다. 받지 못하면 "—"로 두고 다른 값으로 채우지 않습니다.
- **없는 값**: 미션오일 온도, 바퀴별 휠속, 뒷문 2개는 내비로 들어오는 데이터에 없습니다. 값이 없으면 지어내지 않고 "—"로 둡니다.
- **N 모드 화면 값**: i30 PD(N 아님)에는 순정 N 모드 서비스가 없어서, 원작이 N 모드 서비스에서 받던 값 대신 위 차량 데이터에서 직접 계산합니다.
- **출력 · 토크**: 엔진 ECU가 보내는 토크 비율과 기준 토크로 순정 N 모드와 같은 식으로 계산합니다(ECU의 토크 모델 값, 다이노 측정값 아님). 300 rpm 이하에서는 숨깁니다.

## 적용 조건

순정 D-Audio Plus(기기 이름 `pd_kr`). 1.6 T-GDI 7단 DCT와 6단 수동(N Line)에서 확인했고, 1.6 디젤은 화면 눈금 · DPF 표시를 자동으로 맞춥니다(차주 기록으로 일부 확인). 내비 소프트웨어 빌드 `eng.vmadmin.20260114.084130`(블루링크), `eng.vmadmin.20260114.084725`(블루링크 없음), `eng.vmadmin.20240205.105401`(블루링크, 2024-02)에서 확인했습니다. 다른 빌드에서도 동작하지만 데이터 배치가 다르면 값이 틀릴 수 있으니 [Issues](https://github.com/sung9155/i30-pd-dashboard/issues)에 알려 주세요.

## 브랜치와 릴리스

- `main` = 정식, [Releases](https://github.com/sung9155/i30-pd-dashboard/releases)의 Latest. 실차에서 확인된 것을 먼저 넣고, 아직 확인 전인 것은 릴리스 노트에 적습니다.
- `beta` = 테스트 빌드, 태그 `test`의 사전 배포(실차 확인 전). 설치기에서 `테스트`를 고르면 받습니다. 바뀐 것은 [test 릴리스 노트](https://github.com/sung9155/i30-pd-dashboard/releases/tag/test)에 있습니다.

## 직접 빌드

이 레포를 받아 바로 빌드 · 서명합니다. 원작 대비 바뀐 내용은 `git diff 2be141b`로 볼 수 있습니다. 절차는 [`i30pd_port/app/README.md`](i30pd_port/app/README.md)의 "빌드"와 "내 앱" 절, 도구 설치는 [`i30pd_port/SETUP_laptop.md`](i30pd_port/SETUP_laptop.md), 릴리스 만들기는 [`docs/RELEASE_ko.md`](docs/RELEASE_ko.md)에 있습니다.

코드를 고칠 때는 [`docs/ENGINE_UI_RULES.md`](docs/ENGINE_UI_RULES.md)(데이터 엔진 · 화면 원칙)를 먼저 읽고 따르세요.

## 레포 구성

| 경로 | 내용 |
|---|---|
| `apps/` · `shared/` · `tests/` · `scripts/` · `translations/` | 앱 소스와 빌드 · 시험 도구 (원작 구조 그대로, i30 PD 포팅 적용) |
| `INSTALL.md` | 차주용 설치 안내 |
| `docs/USB_UPDATE.md` · `docs/FONTS.md` · `docs/NAVI_PATCH_ko.md` · `docs/DCT_CLUTCH_LIFE_ko.md` | USB 업데이트, 글꼴 관리, 내비 패치, DCT 클러치 잔량 |
| `docs/` 나머지 · `README_veloster*.md` · `NOTICE_veloster.md` · `apks/` · `menu-entry/` | [원작] 벨로스터 N 문서와 배포물 그대로. **`apks/`의 APK는 벨로스터 N용이라 i30 PD에 설치하지 마세요** |
| `i30pd_port/app/` | 포팅 설명, 화면별 설명(`TABS.md`), 화면 이미지, PC 미리보기 도구 |
| `i30pd_port/SIGNALS.md` · `HSCAN_DECODE.md` · `OBD_PROBE.md` | 앱이 읽는 값 목록(icq4ever PR #6), 내비가 받는 차량 데이터(hscan)와 진단 응답 해석 기록 |
| `i30pd_port/installer/` | 설치기(Windows 창 설치기 `win/` + `gui.ps1` · `install.ps1`, 맥 `mac/`, 리눅스 `linux/`, 안드로이드 폰 `android/`) |
| `i30pd_port/consent_fast/` | 시동 안내 화면 1초 패치(설치기가 PC에서 만듦) |
| `i30pd_port/tools/` · `logs/` · `car_session.sh` 등 | 슬롯 해석 도구, 실차 캡처 로그, ADB 덤프 스크립트 |

## 라이선스와 감사

**v1.40.0부터 [GNU GPL 제3판 전용](LICENSE)(GPL-3.0-only)이고, 이전 버전은 MIT 그대로입니다.** 고쳐서 배포하면 소스도 같은 GPL로 공개해야 합니다. 원작과 기존 기여자의 MIT 저작권 표시와 허가문은 [`LICENSE-MIT.txt`](LICENSE-MIT.txt)에 그대로 있습니다. 3D 모델, 글꼴 등은 각자의 조건을 따르고, 서킷 · 와인딩 지도 자료(© OpenStreetMap 기여자)에는 GPL이 아니라 ODbL 1.0이 적용됩니다. 출처, 함께 쓴 자료(opendbc, OBDb, 글꼴, 3D 모델 등), 상표, 이 레포에 넣지 않은 것은 [`NOTICE.md`](NOTICE.md)를 보세요.

- 원작: [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) — 앱의 바탕, '내 앱', 글꼴 관리, 네온 드라이브, 내 차, 레트로 9종, 내비 알림 · 회전 카드 · 내비 패치, USB 마운트 검사.
- 외부 기여: EddieHyun(PR #7~#9, 상단 바 시계 · MODE 버튼 · ☆ 원래 기능), icq4ever(PR #5 A–A 케이블 안내 · #6 신호 목록) — 고맙습니다.

**출처 표기 부탁**: 이 레포를 포크하거나 코드 · 화면을 가져다 쓸 때는 원작 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)와 i30 PD 포팅 [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard)를 함께 밝혀 주세요(README, 배포 노트, 앱 정보 화면처럼 보이는 곳에). [`LICENSE-MIT.txt`](LICENSE-MIT.txt)의 두 저작권 표시는 MIT 조건이라 지우면 안 됩니다.

---

## English

*This README describes the stable release (`main`); the `test` pre-release is on [`beta`](https://github.com/sung9155/i30-pd-dashboard/tree/beta).*

**i30 PD Dashboard** is a live dashboard for the Hyundai i30 PD factory head unit (D-Audio Plus, device `pd_kr`). It is a fork of [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) (Veloster N, MIT) ported to the i30 PD (1.6 T-GDI, 7-speed DCT and 6-speed manual; diesel partly), with many screens added — thanks to reikop for the original. Features taken from the original are marked [원작] above. It reads the vehicle data the head unit already receives; a few values and trouble codes come from read-only diagnostic requests, and it never sends commands that change or clear anything. Not an official Hyundai app; install at your own risk.

- **Install** (details in Korean: [`INSTALL.md`](INSTALL.md)): download `i30pd-installer-windows.zip` / `-mac.zip` / `-linux.zip` from the [latest release](https://github.com/sung9155/i30-pd-dashboard/releases/latest) (or `i30pd-installer-android.apk` for a phone with OTG), unzip and double-click **`i30 PD 설치`** at the top (on Windows the two old self-update files beside it are removed on its first run); the numbered menu, uninstall and diagnostics scripts are in `files`. Turn on USB debugging on the head unit (Engineer mode → Factory Test; it is off again after every ignition cycle, by design), connect a USB A–A data cable, press Install.
- **Updates without a laptop**: the installer's *USB update stick* button writes an `i30-update` folder to a **FAT32** USB stick; plug it into the car and My Apps offers the update ([`docs/USB_UPDATE.md`](docs/USB_UPDATE.md)).
- **Steering-wheel buttons** (My Apps, off by default): ☆ → dashboard (on the dashboard ☆ keeps its stock function), MODE → dashboard ↔ the app you pick (hold MODE → My Apps).
- **Screens**: 40 (overview, 출력·토크 power / torque, music, car audio, gauges, graphs, F1, performance, race, records, show, classic, analog, RPM ×5 looks and retro ×9 (tap right/left half for next/previous look, kept), Λ, synthwave, neon drive, my car 3D (lighter reflections since v1.25.0), service, eco, taxi, arcade, circuit and more), 21 themes, a floating window over the navigation, engine-sound synthesis (off by default). Power (PS) and torque (N·m) computed the stock N-mode way from the engine ECU's torque values. Screen notes (Korean): [`TABS.md`](i30pd_port/app/TABS.md).
- **Branches**: `main` = stable release (its notes say what is not yet checked in a car); `beta` = the `test` pre-release. Optional: navigation OSD / turn card / navigation patch from the original (off by default; the patch installs only when you press its button).
- Signal decoding: [`i30pd_port/HSCAN_DECODE.md`](i30pd_port/HSCAN_DECODE.md). License: **GPL-3.0-only from v1.40.0 on** ([`LICENSE`](LICENSE)); earlier versions stay under MIT, whose notices are kept in [`LICENSE-MIT.txt`](LICENSE-MIT.txt). The 3D models, map data and fonts keep their own terms, see [`NOTICE.md`](NOTICE.md). If you fork or reuse it, please credit both [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) and [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard) where people can see it, and keep both copyright lines in [`LICENSE-MIT.txt`](LICENSE-MIT.txt).
