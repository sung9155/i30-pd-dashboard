# 설치 안내 페이지

`docs/install/`에 나가는 네 쪽(설치 안내, 자주 묻는 문의, 상세 보기, 업데이트 내역)의 원본입니다. 한국어와 영어가 한 파일에 나란히 있습니다.

```
python scripts/install_page/build.py            # 원고 → docs/install/*.html, sw.js
python scripts/install_page/build.py --check    # 원고와 다른 쪽이 있으면 알려 줌
python tests/test_install_page.py               # 링크, 옛 주소, 글자, 외부 요청, 두 언어
```

`docs/install/*.html`과 `sw.js`는 직접 고치지 않습니다. 업데이트 내역은 `docs/changes.txt`를 `scripts/changes.py`가 같은 틀에 넣은 것이고, `main`에서만 만듭니다(`beta`의 `changes.txt`에는 test 판도 있어서, `beta`에는 `main`의 것이 그대로 있습니다).

## 원고 (`src/`)

| 파일 | 내용 |
| --- | --- |
| `index.html` `faq.html` `details.html` `foot.html` | 글. 스크립트가 없어도 처음부터 끝까지 읽힘 |
| `base.css` `page.css` `text.css` | 모든 쪽 / 설치 안내 / 읽는 쪽 |
| `details.js` | 상세의 설정 그림 누르기 |
| `sw.js` | 인터넷이 끊겼을 때 쓰는 보관함. 목록은 `build.py`의 `core()`가 채움 |
| `first400·700.woff2` `letters.txt` | 첫 화면 글자만 담은 글꼴, 글꼴에 든 글자 목록 (`tools/fonts.py`가 만듦) |

| 표기 | 뜻 |
| --- | --- |
| `{{한국어\|English}}` | 언어마다 한쪽만 나감 |
| `[[한글/English]]` | 영어 쪽에서 차나 설치기의 한글 단추 이름에 뜻을 붙임 |
| `@SCREENS` `@VIEWS(8 5 …)` | 화면 전체 목록, 고른 화면 (이름과 설명은 `kit/screens.js`) |
| `@SET(이름\|한국어\|English)` | 설정 그림 `kit/set/` |
| `@PIC(폴더/이름\|한국어\|English)` | 스크립트가 없을 때만 나오는 그림 |
| `@LOOKS` `@TURN` | 스크립트가 채울 단추들. 늦게 끼어들어 글을 밀지 않게 처음부터 자리를 둠 |
| `@X` `@there` `@RELEASE/` `@FORM` `@REPO` `@FOOT` `@DOCK` | `.en`, 다른 언어 쪽, 릴리스 파일, 오류 신고 폼, 레포, 맨 아래, 단추 줄 |

설치 단계 하나는 `<section class="act" id="a-…">`입니다. `data-see`는 차 화면에 보일 것, `data-if`는 필요한 사람(`pc phone win mac linux`, 노트북의 구멍 `usba usbc`, 고른 케이블 `aa ac`, 젠더가 필요하면 `adapter`), `.no`는 그 단계에서 막혔을 때의 답입니다.

## 부품 (`docs/install/kit/`)

| 파일 | 내용 | 만드는 법 |
| --- | --- | --- |
| `page.js` `way.js` `save.js` `lang.js` | 화면 고르기와 엔진음, 설치 길, 기억하기(이 기기에만), 언어 | 직접 고침 |
| `unit.js` | 순정 화면 연습. 암호는 `YEARS` | 직접 고침. 본문의 암호 두 곳과 같아야 함 (시험이 봄) |
| `car.js` | 케이블과 단자 3D. 모양은 `scripts/install_guide3d` 그대로 | 직접 고침 |
| `screens.js` | 화면 이름, 설명, 모습 | 직접 고침 |
| `live.js` `tour.js` `drive.js` | 앱의 그리기 코드를 돌리고 꾸민 주행 값을 넣음 | 직접 고침 |
| `engine.js` | 소리판. 누를 때만 소리가 남 | 직접 고침 |
| `dash.js` `synth.js` | 앱의 `PitRenderer`와 정식 엔진음을 브라우저용으로 옮긴 것 | `make/teavm.sh screens`, `make/teavm.sh engine` |
| `en.json` | 앱의 영어 문구 | `make/en.py` |
| `calm.bin` | 차분한 순정+의 소리 조각 | `make/engine/calm.py` |
| `engine.wasm` | test 버전의 새 엔진음 17가지 | 아래 |
| `still/` `big/` `art/` | 화면 그림. 멈춘 그림, 큰 그림, 음악 화면의 앨범 그림 | `tools/stills.mjs` |
| `set/` `first/` | 설정 그림, 처음 쓰는 법 그림 | `make/pictures.py` |
| `way/` `pic/home` `pic/myapps` | 순정 화면 그림 | `tools/units.mjs` |
| `pic/`의 나머지 | 케이블과 단자 그림(`chain_*`는 이름표까지 든 그림이라 언어마다 하나), 가운데 콘솔 | `tools/solid.mjs`, `tools/poster.mjs` + `tools/console.py` |
| `a4·a7.woff2` 외 글꼴 | 본문, 화면 안 글자 | `tools/fonts.py` |

손으로 만든 그림:

- `set/installer.webp`는 `docs/install/img/installer_window.png`에서 (8, 4)–(748, 784)를 자른 것, `pic/window.webp`와 `pic/press.webp`도 같은 창입니다. `press`는 (8, 308)–(448, 572)를 880×528로 키우고 누를 곳 두 군데에 호박색 테두리를 넣었습니다.
- `neon.mp4`는 `docs/install/video/neon.mp4`를 줄인 것입니다. `ffmpeg -i neon.mp4 -an -vf fps=20 -c:v libx264 -crf 33 -preset veryslow -tune animation -pix_fmt yuv420p -movflags +faststart`
- `still/29.webp`와 `big/29.webp`는 그 영상의 첫 장면, `first/float_*.webp`는 `pic/home`에 `first/window`를 얹은 것입니다.

`engine.wasm`은 `shared/native`에서 만듭니다 (zig 0.13 이상, `pip install ziglang`).

```
cp ../../scripts/install_page/make/engine/web.c .
python -m ziglang cc -target wasm32-wasi -mexec-model=reactor -O2 -ffast-math -fno-finite-math-only -flto \
  -DCLOCK_THREAD_CPUTIME_ID=CLOCK_MONOTONIC -Wl,--strip-all -I. -o ../../docs/install/kit/engine.wasm \
  web.c rig.c lap.c synth_a.c synth_b.c fx.c && rm web.c
```

## 새 정식이 나오면

1. 바뀐 화면이 있으면 `make/teavm.sh screens`, 엔진음이 바뀌었으면 `make/teavm.sh engine`, 이어서 `make/en.py`. `patch.py`가 고치던 줄이 없어졌으면 그 자리에서 멈춥니다.
2. 새 화면이나 모습은 `kit/screens.js`에 한 줄, 그림은 `tools/stills.mjs <번호>`. 모습이 여럿인 화면은 앱의 `PitRenderer.LOOK_SCREENS`에 있습니다. 네온 드라이브(영상), 서킷의 와인딩(GPS), 트리플 게이지의 색(설정)은 일부러 뺐습니다.
3. 설정이나 첫 사용 화면이 바뀌었으면 `make/pictures.py`. 눌리는 자리(`details.js`, 원고의 `data-at`)도 맞춥니다.
4. 글에서 버전 이름을 찾아 고칩니다: `grep -rn "v1\.36" scripts/install_page/src docs/install/kit/*.js`.
5. 글이 바뀌었으면 `tools/fonts.py`, 그다음 `build.py`, 시험.
6. test에만 있던 엔진음이 정식에 들어가면 `page.js`의 묶음 이름과 원고의 "test 버전"을 고칩니다.

## 살펴보기 (`tools/`)

크롬을 소리 끈 채 띄워서 봅니다. Node 22 이상. 한 번에 3개까지만 함께 돌립니다. 크롬의 임시 프로필은 `TEMP` 아래에 만들고 끝나면 지웁니다. 시스템 드라이브가 좁으면 `TEMP`, `TMP`, `TMPDIR`를 다른 드라이브로 돌려 놓고 씁니다.

| 명령 | 보는 것 |
| --- | --- |
| `node walk.mjs 360x640 win ko` | 처음부터 설치 끝까지 실제로 눌러 봄. 창 밖, 가려진 것, 작은 단추. `360x640a`처럼 `a`를 붙이면 A–C 케이블 + 젠더 길 |
| `node links.mjs 390x844 ko` | 이미 퍼진 주소 55개가 제자리로 가는지 |
| `node audit.mjs 390x844d en` | 대비, 누르는 크기, 이름, 키보드, 넘침, 바깥 요청, 누르기 전 소리 |
| `node steady.mjs 390x844,1280x800 ko` | 느린 인터넷에서 읽어 내려가는 동안 보이는 것이 밀리지 않는지 |
| `node offline.mjs ko\|en\|hang\|no3d\|broken` | 인터넷이 끊기거나 멈췄을 때, 3D가 안 될 때, 스크립트가 안 왔을 때 |
| `node unit.mjs` `node settings.mjs 390x844 ko` | 순정 화면 연습, 설정 그림 |
| `node send.mjs ko` | Factory Test 열기부터 세 줄까지 폰 크기에서 터치로 한 번에. "다음 연습"을 눌러도, 안 눌러도. 뒤에 주소를 붙이면 공개된 쪽을 봄 |
| `node looks.mjs 390x844 ko` | 화면마다 모습 단추가 앱의 번호와 맞는지 |
| `node sound.mjs 0\|1` | 소리를 숫자로만 잼. 들어 보는 시험이 아님 |
| `node measure.mjs times\|sizes <다른 버전의 docs>` | 첫 화면 시간과 받는 크기. `times`는 다른 일을 멈추고 |
| `node shoot.mjs index.html 390x844@2 out top=0` | 캡처 |
| `BIG=1600 node solid.mjs <폴더> chain_c chain_phone` | 글에 붙일 큰 그림(PNG): 어느 끝이 어디로 가는지, 노트북용과 폰용 |
| `node og.mjs` | 링크 미리보기 그림 `docs/install/img/og.png` |
| `python tools/onefile.py <폴더>` `node onefile.mjs <폴더>/index_one_file.html` | 인터넷 없이 여는 미리보기(한 파일과 폴더)를 만들고 살펴봄. 공개 전에 보여 줄 때 씀 |

## 지킬 것

- **옛 주소**: 카페와 릴리스 글에 퍼진 주소와 `#자리`는 `anchors.txt`에 있습니다. 줄을 지우지 않습니다. 자리를 옮기면 새 자리가 옛 이름을 받습니다.
- **정확성**: 케이블, 누르는 순서, 암호, 파일 이름은 코드와 실차 기록으로 확인한 것만 씁니다. 실차에서 보지 못한 것(2027년 암호, 시계가 `--:--`일 때의 암호)은 글에도 그렇게 적습니다. 젠더와 A–C 케이블은 우리가 시험하지 않았으므로 "된다는 사용자 보고가 많습니다"라고만 적습니다.
- **소리**: 누르기 전에는 소리 객체도 만들지 않습니다. 다른 곳으로 가거나 화면을 끄면 멈춥니다. 녹음은 쓰지 않습니다.
- **바깥 요청 없음**: 글꼴, 3D, 소리 모두 이 레포에서 나갑니다. 방문 기록을 모으지 않습니다.
- **출처**: `foot.html`의 원작, 모델, 지도, 글꼴, 라이브러리 고지는 빼지 않습니다.
- 그림과 값에 실제 지명, 시각, 주행거리, 기기 주소를 넣지 않습니다. 12:00, 12345 km를 씁니다.

## 공개

`main`의 `docs/`가 GitHub Pages로 나갑니다. `.github/workflows/pages.yml`은 `beta`에 push할 때, 매일 한 번, 직접 실행할 때 돌고, 언제나 `main`의 것을 올립니다. 그래서 `main`에 올리면 곧 공개된 것입니다. `beta`에도 같은 페이지를 둡니다. 거기서 고친 글은 정식 때 `main`과 함께 나갑니다. 바로 나가야 하는 글은 `main`에도 올립니다.

1. 최신 `main` 위로 맞추고 `python scripts/changes.py --page`, `build.py`, `python scripts/test.py`.
2. `main`에 push. 바로 내보내려면 Actions → Pages → Run workflow.
3. 공개 주소에서 `#s1`, `#p-win`, `#h-password`, `faq.html#q-password` 같은 옛 주소와 영어 쪽을 열어 봅니다.
4. `beta`에도 같은 커밋을 올립니다.
5. 며칠 뒤 옛 안내의 파일을 지웁니다(`beta`에는 `video.js video/`만 있습니다. 나머지를 넣으면 다음 정식 때 `main`에 되살아납니다). 열어 둔 옛 페이지가 깨지지 않게 바로 지우지 않습니다: `docs/install/`의 `first.js guide.css guide.js video.js video/ img/first/ img/guide/`와 `img/`의 그림 중 `icon.png icon180.png og.png og.en.png installer_window.png`가 아닌 것(`installer_window.png`는 위 그림의 원본). 그때 `neon.mp4`의 원본 `video/neon.mp4`는 git 기록에서 꺼내 씁니다.
