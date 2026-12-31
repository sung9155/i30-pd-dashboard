# USB 업데이트 / USB update

## 한국어

컴퓨터나 폰 없이 USB 메모리로 i30 계기판과 '내 앱'을 업데이트합니다. **이 기능이 들어간 '내 앱'(1.19 이상)을 처음 한 번은 설치기로 설치해야** 하고, 그다음 버전부터 USB로 됩니다.

1. **USB 메모리 만들기 (쉬운 방법)**: PC 설치기의 창에서 [설치할 버전]을 고르고 **[USB 업데이트 메모리 만들기]** 를 누릅니다(번호 설치기는 **6번**). 설치기가 그 버전의 `i30-usb-update.zip`을 받아 확인하고, 고른 USB 메모리 맨 위에 `i30-update` 폴더를 넣은 뒤 다시 읽어 확인합니다. 순서는 [INSTALL.md](../INSTALL.md#usb-메모리로-업데이트하기-차에-노트북을-잇지-않고)에 있습니다.
   - 목록에는 이동식 USB 메모리만 나옵니다(내장 디스크, 외장 하드·SSD는 안 나옴).
   - 이미 FAT32면 복사만 합니다(다른 파일은 그대로). 아니면 "모든 파일이 지워집니다"를 두 번 묻고 FAT32로 포맷합니다. Windows는 32 GB보다 큰 USB 메모리를 앞쪽 32 GB만 FAT32로 만듭니다.
   - 그 버전의 릴리스에 `i30-usb-update.zip`이 없으면(v1.21.0 이하 정식) 설치기가 알려 줍니다. 정식은 v1.22.0부터 들어 있습니다.
2. **직접 하려면**: 릴리스의 `i30-usb-update.zip`을 받아 압축을 풀고, 나온 **`i30-update` 폴더를 USB 메모리 맨 위**에 넣습니다. USB 메모리는 **FAT32만** 됩니다. 같은 세대 i30 N 매뉴얼에 USB는 FAT12/16/32만 인식하고 NTFS·exFAT는 인식하지 않는다고 나와 있고, 이 헤드유닛의 안드로이드 4.2도 FAT(vfat)만 읽습니다. 폴더 안에는 `manifest.txt`, `manifest.sig`, `dashboard.apk`, `hub.apk`가 있어야 합니다. 다 넣으면 **안전하게 꺼내기**를 한 뒤 뽑습니다.
3. 시동을 켠 차에 USB 메모리를 꽂습니다. 설치된 것보다 새 버전이면 **USB 업데이트** 창이 뜹니다(같은 업데이트는 한 번만 저절로 뜹니다). 뜨지 않으면 **'내 앱' → USB 업데이트**를 누릅니다.
4. **[설치]** → **[지금 설치]**. 계기판이 먼저, '내 앱'이 나중에 바뀌고 앱마다 진행 상태(확인 중 → 설치 중 → 완료)가 보입니다. 그동안 두 앱이 잠시 닫히고, 끝나면 "업데이트 완료" 화면이 뜹니다. 거기서 **[계기판 열기]**를 누르면 됩니다.
5. 창이 "USB에 i30-update 폴더 없음", "이미 최신", "쓸 수 없는 USB 업데이트"라고 하면 그 아래 줄에 할 일이 적혀 있습니다.

안전장치
- 두 앱은 누구나 구할 수 있는 AOSP 플랫폼 시험 키로 서명되어 있어, APK 서명만으로는 우리 파일인지 알 수 없습니다. 그래서 `manifest.txt`는 별도의 **업데이트 키**(RSA 2048)로 서명하고, '내 앱'은 이 서명과 각 APK의 크기·SHA-256·서명자·패키지·버전을 모두 확인한 뒤에만 설치합니다. 하나라도 다르면 설치하지 않습니다.
- i30 PD 헤드유닛(`pd_kr`, API 17)용 번들만 받습니다. 벨로스터 JS(`js_kr`)는 v1.36.2 이상만, 쏘나타 뉴 라이즈(`lffl_kr`), 아반떼 AD 후기형(`adpe_kr`), 그랜저 IG(`ig_kr`), 코나(`os_kr` · `os19_kr`), 투싼 TL 후기형(`tlfl_kr`), 베뉴(`qx_kr`), 싼타페 TM(`tm_kr`), 그랜저 IG 후기형(`ig19_kr`), i40(`vf_kr` · `vfsd_kr`), 맥스크루즈(`nc18_kr`), 쏘나타 하이브리드(`lfflhev_kr` · `lfflphev_kr`), 아이오닉 하이브리드(`aehev_kr` · `aephev_kr`), 그랜저 IG 하이브리드(`ighev_kr` · `ighev19_kr`)는 버전 번호를 보지 않고, 정식이든 테스트든 계기판 APK 안에 `assets/cars/<차종>`이 있어야 받습니다(쏘나타 · AD 후기형 · 그랜저는 내 앱 1.70부터, IG 후기형은 1.77부터, i40 뒤의 넷은 1.83부터, 나머지는 1.75부터). 아반떼 AD(`ad_kr`)는 v1.35.8 이상만 받습니다(내 앱 1.67부터). AD와 JS는 테스트 버전이면 계기판 APK 안에 `assets/cars/<차종>`이 있어야 받습니다. 원작(벨로스터 N)용 번들은 키와 형식이 달라 받지 않습니다. 다른 앱은 설치할 수 없습니다.
- 새 버전 판정: 이 빌드는 릴리스마다 versionCode가 같고 빌드 이름(`v1.20.3`)만 바뀝니다. 그래서 이름이 둘 다 정식 버전이면 **더 높은 버전일 때만**, 한쪽이 테스트 빌드면 이름이 다르면 보여 줍니다(화면에 현재 → 새 이름이 나옵니다). versionCode가 낮은 것은 받지 않습니다.
- 화면에서 [설치]를 누르기 전에는 아무것도 설치하지 않습니다. USB를 꽂기만 해서 설치되는 일은 없습니다.
- '내 앱'이 설치 권한(`INSTALL_PACKAGES`, 플랫폼 서명 앱에 주어짐)을 받지 못하는 헤드유닛에서는 순정 설치 화면이 앱마다 한 번씩 열립니다. 거기서 [설치]를 누르세요.

확인 범위: 호스트 시험(번들 생성·서명·거부 경우·버전 판정), 안드로이드 4.2(API 17) 에뮬레이터에서 USB 장착 신호 → 창 → 설치 화면 없이 두 앱 교체(계기판은 versionCode가 같고 이름만 다른 경우) → 완료 알림 → 같은 USB를 다시 꽂으면 창 안 뜸. 2026-11-29: Windows 설치기의 [USB 업데이트 메모리 만들기]가 받아 확인하고 FAT32 메모리에 복사한 폴더(실제 업데이트 키 서명)를 에뮬레이터 FAT SD 카드에 넣어 장착 신호 → 설치 → 완료까지 같은 결과. 실제 USB 메모리의 포맷(Windows diskpart·맥 diskutil)은 가짜 명령으로만 시험했습니다. 2026-11-29 i30 PD 실차에서 USB 메모리로 업데이트가 잘 되는 것을 차주가 확인했습니다. 막 설치한 '내 앱'은 한 번 열기 전에는 USB 장착 신호를 받지 못합니다(안드로이드 규칙).

### 개발자용

```
python scripts/usb_update.py --dashboard dashboard-i30pd-platform.apk --hub myapps-i30pd-platform.apk --out i30-usb-update.zip
```

- 서명된 릴리스 APK 두 개에서 번들을 만듭니다. 버전은 APK에서 읽습니다(aapt2).
- 업데이트 키(비밀키)는 저장소에 없습니다. `--key`로 주거나 `KEY_DIR`(release.py가 플랫폼 키를 찾는 폴더)의 `usb-update-key.pem`을 씁니다. 공개키는 `apps/hub/src/com/veloster/carplayhub/usb/UsbUpdateKey.java`에 있습니다. **비밀키를 잃으면 USB 업데이트를 더 만들 수 없으니**(설치기로 새 키가 든 '내 앱'을 다시 설치해야 함) 따로 백업해 두세요.
- `scripts/release.py stable`·`test`가 릴리스할 때 그 릴리스의 계기판 APK와 '내 앱' APK(정식: 지난 릴리스 것이나 `--asset`, 테스트: `test`에 올라 있는 것)로 `i30-usb-update.zip`을 만들어 함께 올립니다(키는 `KEY_DIR/usb-update-key.pem`). '내 앱'에 USB 업데이트가 없거나(1.19 전) 키가 없으면 번들만 건너뛰고 그렇게 찍습니다. 그때 `test`에 예전 번들이 있으면 지웁니다(옛 계기판을 새 업데이트처럼 내밀지 않게). '내 앱'을 `test`에 손으로 올렸으면 `release.py test --publish`를 다시 돌려 번들에 넣습니다.
- PC 설치기는 번들의 크기·SHA-256(릴리스 정보)과 manifest의 APK 크기·SHA-256만 확인합니다. 서명은 차의 '내 앱'이 확인합니다.
- 형식: `apps/hub/src/com/veloster/carplayhub/usb/UsbBundle.java`. 원작 벨로스터 N 계기판의 USB 업데이트(upstream bcc6141)를 옮긴 것입니다.

## English

Update the i30 Dashboard and My Apps from a USB stick, without a computer or phone. **My Apps with this feature (1.19 or later) goes in with an installer once**; later versions can come by USB.

1. Get `i30-usb-update.zip` (only when a release carries it: My Apps 1.19+; stable from v1.22.0, and the test release).
2. Unzip it and put the **`i30-update` folder at the top of a USB stick**, **FAT32 only** (the i30 N of the same generation reads FAT12/16/32, not NTFS or exFAT; Android 4.2 vold mounts vfat): `manifest.txt`, `manifest.sig`, `dashboard.apk`, `hub.apk`. Easier: the PC installer's **Make USB update stick** (window button, or 6 in the numbered installer) downloads and checks the bundle, lists only removable USB sticks, copies onto a FAT32 stick as it is, or formats another one to FAT32 (MBR) after asking twice (Windows: the first 32000 MB of a stick over 32 GB), then reads the files back.
3. Plug the stick into the car with the ignition on. When it holds newer versions than installed, **USB update** opens (once per update); otherwise use **My Apps → USB update**.
4. **Install** → **Install now**. The dashboard is replaced first, My Apps last, each with its step shown; both close for a moment and the screen ends on "Update complete". When there is nothing to install the screen says why and what to do.

Safeguards: `manifest.txt` is signed with a separate **update key** (the APKs carry the public AOSP platform test key, which proves nothing); My Apps checks that signature and every APK's size, SHA-256, signer, package and version, only for this head unit (`pd_kr`, API 17; a Veloster N bundle has another key and format), only the two apps, and only after the tap. This build keeps versionCode between releases and names each build (`v1.20.3`): two release names install only upwards, a test build on either side is offered when the names differ, a lower versionCode never. Without `INSTALL_PACKAGES` it falls back to the system installer screen, one per app.

Checked: host tests and an Android 4.2 (API 17) emulator (mount broadcast → screen → both apps replaced with no installer screen, the dashboard under the same versionCode and another name → done toast → the same stick again opens nothing); 2026-11-29 also a stick written by the Windows installer's stick maker (really signed) on the emulator's FAT sd card, installed through to the end. Formatting real sticks (diskpart, diskutil) is tested with stand-in commands only. 2026-11-29 the owner updated an i30 PD in the car from a stick. A freshly installed My Apps gets no mount broadcast until it has been opened once (Android's rule).

For developers: `scripts/usb_update.py` makes the bundle from the two signed release APKs; the update key's private half is outside the repository (`--key`, or `usb-update-key.pem` in `KEY_DIR`) and must be backed up. `scripts/release.py stable|test` makes and uploads the bundle from the release's two APKs (skipped, saying so, when My Apps has no USB update or the key is missing; a stale one on `test` is then deleted). Format: `apps/hub/src/com/veloster/carplayhub/usb/UsbBundle.java`. Ported from the Veloster N dashboard's USB update (upstream bcc6141).
