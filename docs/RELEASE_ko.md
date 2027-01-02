# 릴리스 절차 (이 포크)

원작의 옛 배포 기록은 [RELEASE.md](RELEASE.md)입니다. 도구는 [`scripts/release.py`](../scripts/release.py)이고, 자세한 옵션은 그 파일 머리말에 있습니다.

## 라이선스와 소스

- test-1228g · 폰 2.76부터 GPL-3.0 전용입니다. 그 전 버전은 MIT 그대로입니다. `LICENSE`에는 GPL 원문만, 옛 MIT 문구는 `LICENSE-MIT.txt`에 둡니다.
- 파일을 받은 사람이 **정확히 같은 소스**를 찾을 수 있어야 합니다(GPL-3.0 6조). 그래서 올릴 때마다 태그를 그 커밋으로 옮기고, 노트에 커밋 링크를 적습니다. 아래 명령이 자동으로 합니다.
- 모든 APK와 설치기 ZIP에 `LICENSE.txt` · `LICENSE-MIT.txt` · `NOTICE.md`가 들어갑니다.
- 비영리 조건의 벨로스터 3D 모델은 APK에 넣지 않습니다. `i30pd-veloster-3d.zip`(`scripts/modelpack.py`)으로 따로 올립니다. 모델을 바꾸면 `ModelPack.java`의 크기와 SHA-256도 바꿉니다.
- 서킷 · 와인딩 지도 자료(`CircuitData` · `WindingData`)는 GPL이 아니라 ODbL 1.0입니다. 출처 표시를 빼지 않습니다.

## test (차 앱)

beta에 push하고 CI가 초록이 된 뒤, `origin/beta`와 같은 체크아웃에서:

```sh
python -X utf8 scripts/release.py test             # 빌드와 확인만
python -X utf8 scripts/release.py test --publish
```

- 올리는 것: 계기판 APK, USB 묶음, 설치기 ZIP 3개, 바뀐 글꼴 팩과 벨로스터 모델 ZIP.
- 태그 `test`를 그 커밋으로 옮기고, 노트의 `- 소스 커밋:` 줄을 고칩니다. 바뀐 점과 `- 지금 파일:` 줄은 GitHub의 지금 본문을 받아 손으로 고칩니다.
- '내 앱'이나 휴대폰 설치 앱을 새로 만들었으면 `--asset myapps-i30pd-platform.apk=경로`, `--asset i30pd-installer-android.apk=경로`로 같이 올립니다. 그래야 소스 커밋 줄이 맞습니다. `gh release upload`로 따로 올리지 않습니다.

## phone-test (폰 앱)

[PHONE_RELEASE.md](PHONE_RELEASE.md). `release.py phone DIR`가 올리고, 태그 `phone-test`와 노트의 빌드 커밋 줄을 맞춥니다.

## 정식

`release.py stable --notes N.md [--publish]`. 설치기 ZIP 3개와 벨로스터 모델 ZIP은 그 커밋에서 만들어 함께 올립니다. '내 앱', 휴대폰 설치 앱, 폰 앱은 `--asset 이름=경로`로 줍니다.

**차 앱이 그대로인 정식** (v1.40.1부터): 폰 앱이나 설치 앱만 고친 정식은 `--same-car`로 냅니다. 계기판 APK, 내 앱, USB 묶음을 다시 만들지 않고 앞 정식의 파일을 그대로 올립니다. 폰과 설치기는 이름이 아니라 SHA-256으로 견주므로 차에 업데이트가 뜨지 않습니다. `changes.txt`에는 `[car …]` 묶음을 쓰지 않습니다. 릴리스 노트에 그 APK의 버전과 소스 태그(앞 정식)를 적습니다(GPL-3.0 6조). 앱에 들어가는 차 쪽 코드의 동작이 바뀌었으면 쓰지 않습니다.

**v1.40.2에서 한 일** (2027-01-02): 설치기만. 인터넷 없음 안내(beta `fbcdeed2`)와 휴대폰 설치 앱의 Android 8 멈춤 고침(beta `64fd43f0`)을 cherry-pick. 휴대폰 설치 앱 2027-01-02.1, PC 설치기 2027-01-02. 차 앱, 내 앱, USB 묶음, 폰 앱은 v1.40.1 파일 그대로. beta 설치기의 시험 차종 목록과 표준형 내비 안내는 옮기지 않음(정식 차 앱에 그 차들이 없음). 순서: main push → main CI 초록 → `release.py stable --same-car --publish`.

**v1.40.1에서 한 일** (2026-12-30): v1.40.0에 문제 신고 고침(beta `6108afce`)만. 폰 2.79.1, 휴대폰 설치 앱 2026-12-29.1. 차 앱은 v1.40.0 파일 그대로.

**v1.40.0에서 한 일** (2026-12-29): GPL-3.0 전용 첫 정식. 벨로스터 3D 모델 분리. 코나 · 투싼 TL 후기형 · 베뉴 · 싼타페 TM · 그랜저 IG 후기형을 시험 차종으로 넣음(그랜저 IG 후기형도 넣기로 owner가 정함).

**정식에 넣지 않은 기능이 있을 때** (v1.40.0부터 이 방법):

- 정식 브랜치는 beta의 내용 전체에서 시작해(`git merge`가 아니라 부모는 main과 beta, 내용은 beta와 같은 커밋), 넣지 않을 기능의 커밋을 새것부터 `git revert`하고, 스위치가 있는 것은 스위치(`SettingsLayout`, 폰 `CarUpdateUi.SPEED_PROBE`)로 끕니다.
- **크루즈 · 차로 표시(test-1229k)는 실차에서 확인할 때까지 정식에서 `SettingsLayout.CRUISE_LANE=false`.** 값 읽기, 상단 바, 설정 칸, 네온 드라이브 · 내 차 3D의 선, 폰으로 보내는 줄, 차로 보조 해제음(test-1230a), 풀림 표시(양옆 선 · 상단 바의 꺼짐, 2027-01-02)가 함께 꺼진다. 정식 `changes.txt`에서도 뺀다.
- **OBD로 읽기(표준형 내비, test-1231f)는 정식에서 `SettingsLayout.OBD_ONLY=false`.** 설정 줄이 안 보이고 요청도 나가지 않는다. 실차에서 답이 오는 것을 확인하기 전에는 켜지 않는다. 정식 `changes.txt`에서도 뺀다.
- **기어 음성(test-0102a · 0102b · 0102c)은 정식에서 `SettingsLayout.GEAR_VOICE=false`.** i30 PD는 실차 확인(owner 2027-01-02), 8단(싼타페 TM 등)은 실차 미확인. 정식에서 켤지는 owner가 정한다. 설정 칸이 빠지고 저장된 켬도 무시한다. 정식 `changes.txt`에서도 뺀다.
- **i40 · 맥스크루즈 · 쏘나타 하이브리드 · 아이오닉 하이브리드(test-1230d) · 그랜저 IG 하이브리드(test-1231f)는 test에만 있다.** 정식에 넣을지는 owner가 정한다. 넣으면 설치 안내 페이지(`scripts/install_page`)의 차 목록과 `OTHER_CARS_ko.md`의 "테스트 버전" 문구를 함께 바꾼다.
- 다음 정식에서 beta를 그냥 merge하면 되돌린 기능이 **돌아오지 않습니다**(git은 이미 합친 커밋으로 봄). 같은 방법으로 beta의 내용에서 다시 시작합니다.
- 정식을 낸 뒤 beta에는 `git merge -s ours`로 이력만 잇고, 업데이트 내역과 문서만 손으로 옮깁니다. 그냥 merge하면 beta의 기능이 지워집니다.
- `release.py notes`의 "정식에 있음" 표시는 이력을 보므로 되돌린 기능도 정식에 있다고 나올 수 있습니다. test 노트는 손으로 확인합니다.

**아직 정하지 않은 것**: 2.0 직렬 4기통 변속음은 test에서만 처음부터 켬(`SynthSet.SHIFT_B`의 처음 값, 12-29). 정식의 처음 값은 옮기기 전에 owner에게 물어본다.

**정식마다 볼 것**: 만든 APK에 `assets/cars/<차종>`이 차마다 있는지, `js.bin`이 0개인지, 라이선스 문서 셋이 있는지, `i30pd-veloster-3d.zip`이 받아지는지, `gh api repos/sung9155/i30-pd-dashboard/license --jq .license.spdx_id`가 GPL-3.0인지.
