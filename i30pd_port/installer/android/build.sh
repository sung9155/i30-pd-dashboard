#!/usr/bin/env bash
# Phone installer APK: aapt2 (manifest only) + javac + d8 + apksigner. No Gradle.
# SDK: build-tools 34 + platforms/android-34 (a phone app, minSdk 26: install permission, adaptive icon).
#   sdkmanager "platforms;android-34" if it is missing.
# KS: release keystore, kept OUT of every repo. The same key must sign every version, or phones refuse the update.
# KS_PASS: its password, from the environment only.
# D8_JAVA: the java that runs d8, when it is not the one on PATH. d8 8.2 (build-tools 34) fails on enums compiled by
#   javac 21 (NPE in Flow$Mode), so put JDK 17 first on PATH for javac; if that JDK cannot run d8 ("Could not link
#   verifier"), point D8_JAVA at another JDK's java.
set -euo pipefail
SDK="${ANDROID_HOME:-/d/Android/sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
[ -f "$JAR" ] || { echo "missing $JAR: sdkmanager \"platforms;android-34\"" >&2; exit 1; }
KS="${KS:?set KS to the release keystore path}"
KS_PASS="${KS_PASS:?set KS_PASS to the keystore password}"
# versionName = Flow.VERSION (one place). versionCode comes from it too: YYYY-MM-DD[.N] -> YYYYMMDD*100+N, so the
# [업데이트] band (compares VERSION) and the newer-APK check (compares versionCode) cannot disagree.
VER_NAME="$(grep -o 'VERSION = "[^"]*"' "$(dirname "$0")/src/com/i30/installer/Flow.java" | head -1 | cut -d'"' -f2)"
VER_DAY="${VER_NAME%%.*}"; VER_N="${VER_NAME#"$VER_DAY"}"; VER_N="${VER_N#.}"
VER_CODE="${VER_CODE:-$(( ${VER_DAY//-/} * 100 + ${VER_N:-0} ))}"
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/classes
"$BT/aapt2" compile --dir res -o build/res.zip   # the launcher icon
"$BT/aapt2" link --manifest AndroidManifest.xml -I "$JAR" -R build/res.zip --auto-add-overlay --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$VER_CODE" --version-name "$VER_NAME" -o build/base.apk
# java.* (Base64, nio.file) comes from the JDK's API 8 surface; d8 maps it onto the phone's runtime (API 26+).
# Report: 기록 보내기, shared with the phone app; Win · Look · Theme: the windows and notices in B, as the car app's (shared/src)
V=../../../shared/src/com/veloster/vehicle
javac --release 8 -encoding UTF-8 -cp "$JAR" -d build/classes src/com/i30/installer/*.java ../../../shared/src/com/veloster/diagnostics/Report.java $V/Win.java $V/Look.java $V/Theme.java
"${D8_JAVA:-java}" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$JAR" --output build $(find build/classes -name '*.class')
# [주행 기록] pushes the receive-only hscan dumper to the car; it rides along as an asset.
bash ../../build_dump.sh >/dev/null
python -X utf8 -c "import zipfile; z=zipfile.ZipFile('build/base.apk','a'); z.write('build/classes.dex','classes.dex'); z.write('../../hscandump.jar','assets/hscandump.jar'); [z.write('../../../'+f,'assets/licenses/'+n) for f,n in (('LICENSE','LICENSE.txt'),('LICENSE-MIT.txt','LICENSE-MIT.txt'),('NOTICE.md','NOTICE.md'))]"
"$BT/zipalign" -f -p 4 build/base.apk build/aligned.apk
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storetype PKCS12 -storepass "$KS_PASS" -alias installer \
  -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=i30 PD dashboard installer"
java -jar "$BT/lib/apksigner.jar" sign --ks "$KS" --ks-pass env:KS_PASS --out build/i30pd-installer-android.apk build/aligned.apk
ls -l build/i30pd-installer-android.apk
