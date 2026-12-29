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

**다음 정식에서 할 일: 새 시험 차종** (owner 2026-12-28)

코나(`os_kr` · `os19_kr`) · 투싼 TL 후기형(`tlfl_kr`) · 베뉴(`qx_kr`) · 싼타페 TM(`tm_kr`)은 다음 정식에 **시험 차종으로 넣기로 했다**. 정식을 낼 때:

- [ ] **그랜저 IG 후기형(`ig19_kr`)을 정식에도 넣을지 owner에게 묻는다.** 아직 정하지 않았다. 넣지 않으면 main에서 `CarModel.CARS`, `apps/dashboard/assets/cars/ig19_kr`, `UsbBundle.TABLED`, 설치기 셋의 차 목록에서 빼고 아래의 이름도 뺀다. `assets/cars/ig19_kr`이 APK에 남으면 설치기가 정식을 이 차에 설치한다.
- [ ] main에 차종 표(`CarModel` · `CarSpec` · `CarSense` · `HscanFrameDecoder`)와 `apps/dashboard/assets/cars/<차종>`을 넣는다. 만든 APK 안에 그 파일이 차마다 있는지 본다. 없으면 설치기와 USB 업데이트가 그 차를 거절한다.
- [ ] 설치기: PC용 ZIP 3개와 휴대폰 설치 앱을 2026-12-28 이상(IG 후기형은 2026-12-28.2 이상)으로 새로 만들어 올린다. 설치기 글의 "test-1228f부터"를 그 정식 버전으로 바꾸고 설치기 버전을 올린다. '내 앱'은 1.75 이상(IG 후기형은 1.77 이상).
- [ ] 설치 안내의 차 목록(`scripts/install_page/src/index.html`의 되는 차 표와 `car:more` · `car:ig` 안내, `faq.html`)에서 "테스트 버전만"과 "테스트를 고르세요"를 빼고 "vX.Y.Z부터"로 바꾼다. `docs/install/kit/way.js`의 차 이름도 본다. `scripts/install_page/build.py`로 다시 만들고, 빠진 글자가 있으면 `scripts/install_page/tools/fonts.py`. 페이지는 main의 `docs/`만 배포되므로 main에 넣어야 바뀐다.
- [ ] QR 신고 페이지 `docs/install/qr.html`의 `CARS`에 새 차 이름을 main에도 넣는다. main에는 `tlfl_kr` · `qx_kr` · `tm_kr` · `ig19_kr` 등이 아직 없다. 바꾼 뒤 배포된 페이지에서 새 차 코드 하나로 이름이 나오는지 본다.
- [ ] 문서: `docs/OTHER_CARS_ko.md`의 "정식 아님"과 "**테스트**를 고릅니다", `INSTALL.md`와 `docs/USB_UPDATE.md`의 버전, `docs/changes.txt`의 `[car vX.Y.Z]` 묶음, 릴리스 노트(실차 확인 전, 운전에는 순정 계기판).

**GPL-3.0을 처음 적용하는 정식에서 할 일** (main은 아직 MIT):

- [ ] main에 `LICENSE`(GPL 원문) · `LICENSE-MIT.txt` · `NOTICE.md` · README 3개의 라이선스 문구 · 앱 정보(`AppInfo`)를 넣는다.
- [ ] main에 벨로스터 모델 분리와 `scripts/modelpack.py`를 넣는다. APK에 `js.bin`이 0개인지 본다.
- [ ] 정식 릴리스에 `i30pd-veloster-3d.zip`이 올라갔는지 본다. 폰 앱은 최신 정식에서 먼저 찾고 없으면 `test`에서 찾는다. 실제로 한 번 받아 본다.
- [ ] 설치 안내 페이지의 맨 아래(`scripts/install_page/src/foot.html`)에 GPL-3.0과 소스 링크를 적고 다시 만든다. 설치 문서(`INSTALL.md`)도 확인한다.
- [ ] '내 앱' · 휴대폰 설치 앱 · 폰 앱을 그 커밋에서 다시 만들어 `--asset`으로 준다. 이전 릴리스 파일을 그대로 쓰면 라이선스 문서가 없다.
- [ ] `docs/changes.txt`의 `[car vX.Y.Z]` 묶음과 릴리스 노트에 "이 버전부터 GPL-3.0 전용, 이전 버전은 MIT"와 소스 커밋(태그) 링크를 적는다.
- [ ] push 뒤 GitHub가 GPL-3.0으로 알아보는지 확인한다: `gh api repos/sung9155/i30-pd-dashboard/license --jq .license.spdx_id`
