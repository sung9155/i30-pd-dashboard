#!/usr/bin/env python3
"""Build an unsigned API17 APK from public sources. Never connects to a vehicle."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import changes   # 업데이트 내역: docs/changes.txt, checked here and put into the dashboard's and the phone app's APK


def executable(value):
    found = shutil.which(str(value))
    if not found:
        raise SystemExit("Executable not found: " + str(value))
    return Path(found).resolve()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("app", choices=("dashboard", "hub", "seconddisplay"))
    parser.add_argument("--android-jar", required=True, type=Path)
    parser.add_argument("--r8-jar", required=True, type=Path)
    parser.add_argument("--aapt2", required=True)
    parser.add_argument("--java", default="java")
    parser.add_argument("--out", type=Path)
    parser.add_argument("--version-name")
    parser.add_argument("--stable", action="store_true", help="seconddisplay: a stable release build (its 폰 앱 채널 starts on 정식: assets/channel)")
    parser.add_argument("--test", action="store_true", help="seconddisplay: debuggable, so its test extras (local, replay, shot..) are read")
    # dashboard: 내비 패치 signs the head unit's own patched navigation with the platform *test* key the factory
    # navigation carries (public AOSP key, scripts/ci_keys.sh). Without it the build works and the patch refuses to run.
    parser.add_argument("--platform-key", type=Path, help="AOSP platform.pk8 (dashboard, optional)")
    parser.add_argument("--platform-cert", type=Path, help="AOSP platform.x509.pem (dashboard, optional)")
    args = parser.parse_args()
    subprocess.run([sys.executable, str(ROOT / "scripts/generate_translations.py"), "--check"], check=True)
    java = executable(args.java)
    javac = executable(java.with_name("javac.exe" if os.name == "nt" else "javac"))
    aapt2 = executable(args.aapt2)
    sdk, r8 = args.android_jar.resolve(), args.r8_jar.resolve()
    for path in (sdk, r8):
        if not path.is_file():
            raise SystemExit("Required external tool file not found: " + str(path))
    out = (args.out or ROOT / "build" / args.app).resolve()
    out.mkdir(parents=True, exist_ok=False)

    def run(label, command):
        result = subprocess.run([str(part) for part in command], capture_output=True)
        log = out / (label + ".log")
        log.write_bytes(result.stdout + result.stderr)
        if result.returncode:
            raise SystemExit(label + " failed; see " + str(log))

    classes = out / "classes"
    classes.mkdir()
    app = ROOT / "apps" / args.app
    shared = ROOT / "shared" / "src"
    sources = sorted((app / "src").rglob("*.java"))
    classpath = str(sdk)
    # 내비 패치 (com.veloster.navipatch, from upstream 76f968f): dexlib2 deodexes and rewrites the head unit's own
    # navigation on the car; only the parts it reaches enter the dex (scripts/navipatch-shrink.pro)
    libs = [ROOT / "third_party/dexlib2" / n for n in ("dexlib2-2.5.2.jar", "guava-27.1-android.jar", "failureaccess-1.0.1.jar")]         if args.app == "dashboard" else []
    assets = {}
    if args.app in ("dashboard", "seconddisplay"):
        # 업데이트 내역 (Changes.java): the summaries the app shows once after an update and in its settings. The phone app's
        # version is its manifest's, so a new versionName without its entry stops here; the dashboard's name comes from the
        # release (release.py checks that one).
        summaries = ROOT / "docs/changes.txt"
        changes.load(summaries)
        if args.app == "seconddisplay":
            import re
            changes.need(summaries, "phone", re.search(r'android:versionName="([^"]+)"', (ROOT / "apps/seconddisplay/AndroidManifest.xml").read_text(encoding="utf-8"))[1])
        assets[changes.ASSET] = changes.asset(summaries.read_text(encoding="utf-8"))   # LF, each app's newest changes.KEEP builds
    # every APK carries the licence texts it is given under (GPL-3.0 section 4; the MIT notices stay with the copies)
    for name, file in (("LICENSE.txt", "LICENSE"), ("LICENSE-MIT.txt", "LICENSE-MIT.txt"), ("NOTICE.md", "NOTICE.md")):
        assets["assets/licenses/" + name] = (ROOT / file).read_bytes()
    # 정식 without the sounds on trial (SettingsLayout.TRIAL_SOUNDS false): their files stay out too
    switches = (shared / "com/veloster/vehicle/SettingsLayout.java").read_text(encoding="utf-8")
    trial, synths = "boolean TRIAL_SOUNDS=true;" in switches, "boolean SYNTHS=true;" in switches
    if args.app in ("dashboard", "seconddisplay", "hub"):   # hub: 화면 밝기 (VideoSetupManager)
        abi = out / "compile-only-abi"
        abi.mkdir()
        stubs = sorted((ROOT / "compile-stubs" / "src").rglob("*.java"))
        run("compile-abi", [javac, "-encoding", "UTF-8", "-source", "7", "-target", "7",
                            "-classpath", sdk, "-d", abi, *stubs])
        classpath = os.pathsep.join([str(sdk), str(abi)] + [str(l) for l in libs])
    if args.app == "dashboard":
        sources += sorted(shared.rglob("*.java"))   # with UsbDebugControl: 설정 → 진단 → USB 디버깅 (upstream 665642b did the same)
        # Neon Drive runs as a dashboard page (NeonDrivePage, fed from the dashboard's data); no standalone app here.
        sources += sorted((ROOT / "apps/neondrive/src").rglob("*.java"))
        # 폰으로 차 앱 업데이트 (BtInstall): My Apps' signed-manifest checks and silent install, the same code as the USB update
        sources += sorted((app.parent / "hub/src/com/veloster/carplayhub/usb").glob("*.java"))
    elif args.app == "hub":
        sources.append(shared / "com/veloster/vehicle/UsbDebugControl.java")
        sources.append(shared / "com/veloster/vehicle/SettingsBackup.java")   # USB_ROOTS: My Apps' USB update
        sources += [shared / "com/veloster/vehicle" / n for n in ("Win.java", "Look.java", "Theme.java", "DayPhase.java")]   # the app's windows in B (Win, owner 12-19)
        sources += sorted((shared / "com/veloster/i18n").rglob("*.java"))
        sources += sorted((shared / "com/veloster/diagnostics").rglob("*.java"))
    elif args.app == "seconddisplay":   # 차 업데이트 checks the bundle's signed manifest before sending, as the car will (plain Java)
        sources += [app.parent / "hub/src/com/veloster/carplayhub/usb" / n for n in ("UsbBundle.java", "UsbUpdateKey.java")]
    # The file lists go through an argument file and a jar: on Windows the command line has a 32 KB limit, which the
    # dashboard's sources and classes passed once the shared tree grew.
    listing = out / "sources.txt"
    listing.write_text("".join('"' + p.as_posix() + '"\n' for p in sources), encoding="utf-8")
    # seconddisplay (a phone app) draws with the dashboard's own renderers: javac takes from shared/ only the classes its
    # sources reach (PitRenderer, FloatPanel and what they use), so the head unit's services never enter the phone's dex.
    # 네온 드라이브 too (apps/neondrive: its renderer and model, PhoneNeon), not its view.
    # 내 차's 3D view too (apps/dashboard/src/com/veloster/car3d, PhoneCar reaches CarView and its renderer only).
    found = ["-sourcepath", os.pathsep.join((str(shared), str(ROOT / "apps/neondrive/src"), str(ROOT / "apps/dashboard/src")))] if args.app == "seconddisplay" else []
    run("javac", [javac, "-encoding", "UTF-8", "-source", "7", "-target", "7",
                  "-classpath", classpath, *found, "-d", classes, "@" + str(listing)])
    # Only app classes enter D8; compile-only OEM declarations never enter the APK.
    jar = out / "classes.jar"
    with zipfile.ZipFile(jar, "w") as packed:
        for cls in sorted(classes.rglob("*.class")):
            packed.write(cls, cls.relative_to(classes).as_posix())
    lib_inputs = []
    if libs:
        shrink = out / "navipatch-libs.jar"
        run("navipatch-shrink", [java, "-cp", r8, "com.android.tools.r8.R8", "--classfile", "--lib", sdk,
                                 "--output", shrink, "--pg-conf", ROOT / "scripts/navipatch-shrink.pro",
                                 *sorted((classes / "com/veloster/navipatch").glob("*.class")), *libs])
        kept = out / "navipatch-libs-only.jar"   # the app's own classes come from classes.jar, once
        with zipfile.ZipFile(shrink) as src, zipfile.ZipFile(kept, "w") as dst:
            for e in src.infolist():
                if e.filename.endswith(".class") and not e.filename.startswith("com/veloster/"):
                    dst.writestr(e, src.read(e))
        lib_inputs = [kept]
    run("d8", [java, "-cp", r8, "com.android.tools.r8.D8", "--min-api", "17",
               "--lib", sdk, "--output", out, jar, *lib_inputs])
    if args.app == "dashboard":
        # VnOsdBridge: the code that goes into the patched navigation, compiled against declarations of the
        # navigation's classes (never in any dex), shipped as an asset for NaviPatcher. No Hyundai code here.
        bridge_root, bridge = app / "navi-bridge", out / "navi-bridge"
        for d in ("stubs", "classes", "dex"):
            (bridge / d).mkdir(parents=True)
        run("bridge-stubs", [javac, "-encoding", "UTF-8", "-source", "7", "-target", "7", "-classpath", sdk,
                             "-d", bridge / "stubs", *sorted((bridge_root / "stubs").rglob("*.java"))])
        run("bridge-javac", [javac, "-encoding", "UTF-8", "-source", "7", "-target", "7",
                             "-classpath", os.pathsep.join((str(sdk), str(bridge / "stubs"))), "-d", bridge / "classes",
                             *sorted((bridge_root / "src").rglob("*.java"))])
        run("bridge-d8", [java, "-cp", r8, "com.android.tools.r8.D8", "--min-api", "17", "--lib", sdk,
                          "--classpath", bridge / "stubs", "--output", bridge / "dex", *sorted((bridge / "classes").rglob("*.class"))])
        assets["assets/navipatch/bridge.dex"] = (bridge / "dex" / "classes.dex").read_bytes()
        # VnMapPace (지도 자주 그리기) apart from the bridge: bridge.dex stays the same file, so a patch made without it is still
        # reused and stays as it was. Only a patch asked for with it takes this one in.
        for d in ("pace", "pace-dex"):
            (bridge / d).mkdir()
        run("pace-javac", [javac, "-encoding", "UTF-8", "-source", "7", "-target", "7",
                           "-classpath", os.pathsep.join((str(sdk), str(bridge / "stubs"))), "-d", bridge / "pace",
                           *sorted((bridge_root / "pace").rglob("*.java"))])
        run("pace-d8", [java, "-cp", r8, "com.android.tools.r8.D8", "--min-api", "17", "--lib", sdk,
                        "--classpath", bridge / "stubs", "--output", bridge / "pace-dex", *sorted((bridge / "pace").rglob("*.class"))])
        assets["assets/navipatch/pace.dex"] = (bridge / "pace-dex" / "classes.dex").read_bytes()
        # The commit's time (BuildOrder.built): versionCode stays the same between builds, so 폰으로 차 앱 업데이트 tells an older
        # build from a newer one by this. Left out when this is not a git checkout (such a build then counts as before 12-09).
        built = subprocess.run(["git", "log", "-1", "--format=%ct"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
        if built.isdigit():
            assets["assets/built"] = built.encode("ascii")
        if args.platform_key and args.platform_cert:
            assets["assets/navipatch/platform.pk8"] = args.platform_key.read_bytes()
            assets["assets/navipatch/platform.x509.pem"] = args.platform_cert.read_bytes()
    dex = out / "classes.dex"
    if dex.read_bytes()[:8] != b"dex\n035\0":
        raise SystemExit("Unexpected DEX version; API17 requires DEX035")
    if list(out.glob("classes[2-9]*.dex")):
        raise SystemExit("Multidex output is not supported by this build")
    resources = []
    if (app / "res").is_dir():
        run("resources", [aapt2, "compile", "--dir", app / "res", "-o", out / "resources.zip"])
        resources = ["--auto-add-overlay", "-R", out / "resources.zip"]
    if args.stable and args.app == "seconddisplay":
        assets["assets/channel"] = b"stable"
    if (app / "assets").is_dir():   # dashboard: the fonts offered in 설정 → 글꼴 (BundledFonts), 내 차's 3D car (car3d)
        resources += ["-A", app / "assets"]
    if args.app == "seconddisplay":   # 내 차 (PhoneCar): the dashboard's mesh, lamp atlas, backdrops and the mesh's licence
        phone_assets = out / "assets" / "car3d"
        phone_assets.mkdir(parents=True)
        for name in ("i30n.bin", "LICENSE.txt", "lamp_base.png", "lamp_glow.png", "bg_studio.jpg", "bg_sunset.jpg", "bg_garage.jpg", "bg_night.jpg",
                     "bg_day_road.jpg", "bg_day_circuit.jpg", "bg_day_overcast.jpg"):   # 내 차 (PhoneCar)
            shutil.copyfile(ROOT / "apps/dashboard/assets/car3d" / name, phone_assets / name)
        for name in ("i30", "ad", "js", "lf", "ig", "os", "tl", "qx", "tm"):   # 업데이트's car card (UpdateCard): CarModel.ICONS
            shutil.copyfile(ROOT / "apps/dashboard/res/drawable-nodpi" / ("ic_launcher.png" if name == "i30" else f"ic_launcher_{name}.png"), out / "assets" / f"car_icon_{name}.png")
        shutil.copyfile(ROOT / "apps/hub/res/drawable-nodpi/ic_launcher.png", out / "assets" / "hub_icon.png")   # 내 앱's card there
        (out / "assets" / "eco").mkdir()
        for name in ("eco_car_rear.png", "eco_car_paint.png"):   # 에코's car in the coin view (Board.ecoLoad)
            shutil.copyfile(ROOT / "apps/dashboard/res/raw" / name, out / "assets" / "eco" / name)
        shutil.copytree(app / "neoncar", out / "assets" / "neoncar")   # 네온 드라이브's car (FineCar, scripts/neon_car_pack.py)
        shutil.copytree(app / "drag", out / "assets" / "drag")   # 드래그's start tree at 2x (DragCluster, scripts/drag_tree_pack.py)
        shutil.copytree(app / "dial3d", out / "assets" / "dial3d")   # 클래식 입체 at 2x (Dial3d, scripts/classic_dial_pack.py)
        shutil.copytree(ROOT / "apps/dashboard/assets/sounds", out / "assets" / "sounds")   # 사용자 기여 V6 (UserV6Load)
        resources += ["-A", out / "assets"]
    # --version-name: the release's own name (v1.16.1, test-1120-abc1234) in place of the manifest's, so the installers and
    # the diagnostics can tell which build is on the car. versionCode stays: the head unit refuses a lower one on reinstall.
    named = ["--version-name", args.version_name, "--replace-version"] if args.version_name else []
    named += ["--debug-mode"] if args.test else []   # a release build leaves them out: the activity is exported
    manifest = app / "AndroidManifest.xml"
    if not trial and args.app == "seconddisplay":   # the microphone is 폰 엔진음's 지연 재기 alone
        text = manifest.read_text(encoding="utf-8")
        cut = '<uses-permission android:name="android.permission.RECORD_AUDIO" />'
        if text.count(cut) != 1:
            raise SystemExit("RECORD_AUDIO: not one line in " + str(manifest))
        manifest = out / "AndroidManifest.xml"
        manifest.write_text(text.replace(cut, ""), encoding="utf-8")
    run("manifest", [aapt2, "link", "-I", sdk, "--manifest", manifest, *resources, *named,
                     "--min-sdk-version", "17",
                     # seconddisplay runs on a phone: new Android warns about ("built for an older version") or refuses a low
                     # targetSdk (14: under 23, 15: under 24), so it follows the current one; what that asks of the app is in
                     # its manifest and MainActivity (근처 기기 · 알림 asked at run time, notification channel, back key)
                     "--target-sdk-version", "36" if args.app == "seconddisplay" else "17", "-o", out / "base.apk"])
    target = out / (args.app + "-UNSIGNED.apk")
    with zipfile.ZipFile(out / "base.apk") as source, zipfile.ZipFile(target, "w") as archive:
        for entry in source.infolist():
            if trial or not entry.filename.startswith(("assets/engineloops/", "assets/sounds/")):   # 물리 모델, 사용자 기여 V6
                archive.writestr(entry, source.read(entry))
        archive.write(dex, "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
        for name, data in assets.items():
            archive.writestr(name, data, compress_type=zipfile.ZIP_DEFLATED)
        # 엔진 사운드's synthesizers (shared/native): built beforehand by scripts/build_native.py and committed (tests/test_native.py
        # checks that they belong to the sources); Android unpacks the one for its CPU at install
        # (폰 엔진음: the phone app carries the dashboard's)
        jni = (ROOT / "apps/dashboard" if args.app == "seconddisplay" else app) / "jniLibs"
        for so in sorted(jni.glob("*/*.so")) if trial or synths else []:
            archive.write(so, "lib/" + so.relative_to(jni).as_posix(), compress_type=zipfile.ZIP_DEFLATED)
    print("Created unsigned APK: " + str(target))
    print("Not installable as-is. See docs/BUILD.md for API17 signing and vehicle compatibility limits.")


if __name__ == "__main__":
    main()
