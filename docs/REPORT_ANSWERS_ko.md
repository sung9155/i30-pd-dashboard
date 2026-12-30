# 신고 번호와 답변

폰 앱(i30 보조화면)과 휴대폰 설치 앱에서 보낸 신고에는 무작위 신고 번호가 붙습니다. 연락처를 받지 않고도, 번호로 답을 보여 주기 위한 것입니다.

## 누구나 볼 수 있는 것

- 답은 `main`의 `docs/install/answers/<번호>.txt`로 올라가고 GitHub Pages로 나갑니다. **번호를 아는 사람은 누구나 답을 볼 수 있습니다.** 레포도 공개라서, 레포의 이 폴더를 열면 번호를 몰라도 올라온 번호와 답이 모두 보입니다. 지워도 git 기록에 남습니다.
- 그래서 파일에는 번호(파일 이름), 날짜, 답만 둡니다. 신고한 사람이 쓴 설명, 기기 이름, 앱 기록, 연락처는 넣지 않습니다. 답만 읽고 누구의 신고인지 짐작할 수 있는 말도 쓰지 않습니다.

## 번호

- `XXXX-XXXX`, 글자는 `23456789ABCDEFGHJKMNPQRSTUVWXYZ`(0 O, 1 I L 없음). 안전한 난수(`SecureRandom`)로만 만들고 기기 정보나 시각은 쓰지 않습니다.
- 구글 폼의 `기록` 칸 첫 줄에 `신고 번호: XXXX-XXXX`로 들어갑니다. 폼의 칸은 그대로 다섯 개입니다.
- 인터넷이 없어 나중에 다시 보낼 때도 같은 번호입니다. [다른 방법](공유)으로 보낸 글에도 첫 줄에 있지만, 정말 보냈는지 알 수 없어 앱의 목록에는 넣지 않습니다.
- PC 설치기의 [진단 기록] 파일도 첫 줄에 번호가 있습니다. 웹 폼에 붙여 넣으면 이어집니다. 웹 폼에 직접 쓴 신고에는 번호가 없습니다.

## 앱이 하는 일

- 보낸 신고 10개까지 번호, 날짜, 상태(전송 대기 · 전송 거부됨 · 전송 안 됨 · 답변 대기 · 답변 없음 · 답변 도착 · 답변 읽음)를 신고 화면에 보여 줍니다. 이 목록은 그 폰에만 있습니다.
- 앱을 열 때 인터넷이 되면 자기 번호의 파일만 확인합니다. 6시간에 한 번 이하, 신고한 지 60일까지입니다. 파일이 없으면(404) 조용히 넘어갑니다.
- 답이 있으면 설정의 [문제 신고 · 앱 정보]와 신고 화면에 `답변 도착`이 나오고, 열면 사라집니다. 답을 고쳐 올리면 다시 나옵니다. 안드로이드 알림과 소리는 쓰지 않습니다.
- 답은 글자로만 보여 줍니다. 형식이 다르거나 20,000바이트가 넘는 파일은 버립니다.

코드: `shared/src/com/veloster/diagnostics/Report.java`, `ReportUi.java`(폰 앱), 설치 앱 `MainActivity.java`, 안내 페이지 `scripts/install_page/src/faq.html` · `faq.js`.

## 차에서 QR로 (QR 신고)

차에는 인터넷이 없어, 계기판이 QR을 그리고 폰 카메라가 읽습니다. 설정 → 진단의 상태 줄 [QR 신고].

- QR의 글: 안내 페이지 주소 `docs/install/qr.html` 뒤의 `#1~신고 번호~앱 버전~내비 빌드~차(PRODUCT)~P|D 변속기~CAN·OBD·폰(0/1)~오류...`. 화면 오른쪽에 같은 내용이 나옵니다. 차대번호, 위치, 기기 주소, 이메일, 주행거리, 속도는 받는 칸이 없습니다.
- 오류는 `CarCrash` 기록의 최근 두 건까지, 종류 · 시각 · 버전 · 오류 이름 · 코드 자리 세 곳뿐입니다(로그와 오류 메시지는 뺌). QR 한 칸이 5 px보다 작아지면 오래된 것부터 뺍니다.
- `#` 뒤는 브라우저가 서버로 보내지 않습니다. 페이지도 폰 밖으로 보내지 않고(CSP `default-src 'none'`), 글자로만 보여 준 뒤 [신고 폼 열기]를 눌러야 구글 폼 칸이 채워집니다. 제출은 사용자가 합니다. 폼 `앱` 칸은 `계기판 QR`입니다.
- 정차 때만 열리고 출발하면 닫힙니다. 차속을 받지 못하면(시동 꺼짐, CAN 끊김) 열립니다. 열 때마다 새 번호이고 바로 전 번호를 함께 보여 줍니다.
- `qr.html`은 손으로 쓰는 파일이고(`build.py`가 만들지 않음) `main`과 `beta`가 같아야 합니다. 안내 페이지 어디에서도 연결하지 않습니다. 주소를 바꾸면 이미 깔린 앱의 QR이 끊깁니다.

코드: `Qr.java`(QR 만들기), `QrReport.java`(글), `QrReportPage.java` · `QrReportWin.java`(화면). 시험: `QrTest`, `QrReportTest`, `QrReportPageTest`, `test_qr_page.py`, PC 판독기로 읽기 `tests/qr_read.py`.

## 답 올리기

**owner가 승인한 답만 올립니다.**

```sh
python scripts/answer.py ABCD-2345 --file 답.txt                          # 검사하고 보여 주기만
python scripts/answer.py ABCD-2345 --file 답.txt --en answer.txt --publish   # 올리기 (영어는 선택)
```

- 번호 형식이 틀리거나, 메일 주소, 전화번호, 기기 주소(MAC), IP 주소, 기기 번호, 차대 번호, 차량 번호처럼 보이는 글이 있으면 멈춥니다. 사람 이름이나 지명은 걸러 내지 못하니 읽어 보고 올립니다.
- `--publish`는 GitHub API로 `main`에 커밋 하나를 만들고 Pages를 실행합니다. 1~2분 뒤 보입니다. 이미 답이 있으면 멈추고, 바꾸려면 `--replace`를 붙입니다.

## 정식으로 내보낼 때 (v1.38.0에서 함)

owner 결정(2026-12-25): 안내 페이지의 답 찾기 칸은 신고 번호가 나오는 앱이 정식으로 나갈 때 **함께** 공개합니다. 그 전에는 아래 파일을 `main`으로 옮기지 않습니다(`main`의 `docs/`는 곧 공개된 페이지입니다).

- 함께 나가야 하는 것: 보조화면 앱 2.59 이상(정식은 2.39.3), 휴대폰 설치 앱과 PC 설치기(Windows · macOS · Linux) 2026-12-25.6 이상
- 안내 페이지 원고(한국어와 영어가 한 파일): `scripts/install_page/src/faq.html` · `faq.js` · `text.css`에서 답 찾기 칸 부분
- 만들어지는 페이지: 원고를 옮긴 뒤 `main`에서 `python scripts/install_page/build.py`를 돌립니다. `docs/install/faq.html`(한국어) · `faq.en.html`(영어) · `details.html` · `details.en.html` · `sw.js`가 바뀝니다. `beta`에서 만든 파일을 그대로 복사하지 않습니다.
- 답 폴더 `docs/install/answers/`는 첫 답을 올릴 때 `scripts/answer.py`가 만듭니다. 답은 정식 전에도 올릴 수 있고, test · phone-test 사용자의 앱에는 보입니다.

## 시험

진짜 폼과 진짜 답 폴더는 쓰지 않습니다. `tests/ReportTest.java`는 가짜 서버로, `tests/test_answer.py`는 가짜 `gh`로 확인합니다. 폰 앱 시험 빌드(`build.py --test`)는 받을 곳을 바꿉니다.

```sh
adb shell am start -n com.i30pd.seconddisplay/.MainActivity --es sim normal --es local i30pd_sim \
  --es formurl http://127.0.0.1:PORT/form --es answerurl http://127.0.0.1:PORT/answers/
```

`answerurl`이 있으면 6시간을 기다리지 않고 앱을 열 때마다 확인합니다.
