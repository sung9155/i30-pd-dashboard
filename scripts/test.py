#!/usr/bin/env python3
"""Run synthetic host tests without Android, private logs, network or ADB."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def on_still_clock(roots, folder):
    """The drawing code of roots copied into folder with its wall clock sim.Clock (tests/render/sim), which stands still:
    a minute turning between two pictures a test compares is no change of the app's. The rest keeps the real clock (its waits)."""
    for root in roots:
        for path in root.rglob("*.java"):
            text = path.read_text(encoding="utf-8")
            still = text.replace("System.currentTimeMillis()", "sim.Clock.now()").replace("java.util.Calendar.getInstance()", "Calendar.getInstance()").replace("Calendar.getInstance()", "sim.Clock.calendar()")
            if still != text and ("android.graphics." in text or path.name == "MaintItems.java"):   # 정비's today: no Canvas there
                copy = folder / path.relative_to(root)
                copy.parent.mkdir(parents=True, exist_ok=True)
                copy.write_text(still, encoding="utf-8")


# One test program longer than this hangs (a thread left behind kept java, and a release with it, for an hour on 2026-12-25).
TEST_LIMIT_S = 600


def run_test(command):
    try:
        subprocess.run(command, check=True, cwd=ROOT, timeout=TEST_LIMIT_S)   # past it: java is killed
    except subprocess.TimeoutExpired:
        raise SystemExit(f"FAILED: {command[-1]} still running after {TEST_LIMIT_S} s, killed")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--shard", default="0/1", help="K/N: every Nth test program from the Kth (CI runs N jobs side by side)")
    args = parser.parse_args()
    k, n = map(int, args.shard.split("/"))
    found = shutil.which(args.java)
    if not found:
        raise SystemExit("JDK 17 java is required")
    java = Path(found).resolve()
    # The same JVM on every PC as on CI (ubuntu): English locale, UTF-8, the repo's Pretendard for the renderers' text
    # (else Malgun Gothic on Windows, DejaVu on Linux: a dp of width moved HeaderArrowTest's logo into the ◀ zone on CI only).
    pinned = ["-Duser.language=en", "-Duser.country=US", "-Dfile.encoding=UTF-8",
              "-Dpreview.base=" + str(ROOT / "apps/dashboard/assets/fonts/Pretendard-Regular.ttf")]
    # CI's first step: a phrase added without regenerating the catalog failed CI only (2026-12-10 4a70ed80).
    subprocess.run([sys.executable, str(ROOT / "scripts/generate_translations.py"), "--check"], check=True, cwd=ROOT)
    javac = java.with_name("javac.exe" if os.name == "nt" else "javac")
    hub = ROOT / "apps/hub/src/com/veloster/carplayhub"
    sources = [ROOT / "shared/src/com/veloster/vehicle/Telemetry.java", ROOT / "shared/src/com/veloster/vehicle/Fmt.java",
               ROOT / "shared/src/com/veloster/vehicle/VehicleProfile.java", ROOT / "shared/src/com/veloster/vehicle/CarModel.java", ROOT / "shared/src/com/veloster/vehicle/CruiseLane.java", ROOT / "shared/src/com/veloster/vehicle/LaneOff.java", ROOT / "shared/src/com/veloster/vehicle/GearVoice.java", ROOT / "shared/src/com/veloster/vehicle/Chimes.java", ROOT / "shared/src/com/veloster/vehicle/CarSpec.java", ROOT / "shared/src/com/veloster/vehicle/CarSense.java",
               ROOT / "shared/src/com/veloster/vehicle/ShiftGuide.java",
               ROOT / "shared/src/com/veloster/vehicle/Dtc.java",
               ROOT / "shared/src/com/veloster/vehicle/EcuId.java",
               ROOT / "shared/src/com/veloster/vehicle/DriveStats.java",
               ROOT / "shared/src/com/veloster/vehicle/Records.java", ROOT / "shared/src/com/veloster/vehicle/Example.java",
               ROOT / "shared/src/com/veloster/vehicle/Theme.java", ROOT / "shared/src/com/veloster/vehicle/Look.java",
               ROOT / "shared/src/com/veloster/vehicle/HeaderTabs.java",
               ROOT / "shared/src/com/veloster/vehicle/HeaderClock.java",
               ROOT / "shared/src/com/veloster/vehicle/NumText.java", ROOT / "shared/src/com/veloster/vehicle/RpmText.java",
               ROOT / "shared/src/com/veloster/vehicle/GraphSpan.java", ROOT / "shared/src/com/veloster/vehicle/DragTrace.java", ROOT / "shared/src/com/veloster/vehicle/TestShortcut.java", ROOT / "shared/src/com/veloster/vehicle/Taps.java",
               ROOT / "shared/src/com/veloster/vehicle/ClusterPicker.java",
               ROOT / "shared/src/com/veloster/vehicle/SettingsLayout.java", ROOT / "shared/src/com/veloster/vehicle/ObdOnly.java", ROOT / "shared/src/com/veloster/vehicle/WhyLog.java",
               ROOT / "shared/src/com/veloster/vehicle/SparkRetard.java",
               ROOT / "shared/src/com/veloster/vehicle/VirtualDyno.java", ROOT / "shared/src/com/veloster/vehicle/Grade.java", ROOT / "shared/src/com/veloster/vehicle/FuelCheck.java",
               ROOT / "shared/src/com/veloster/vehicle/DayPhase.java",
               ROOT / "shared/src/com/veloster/vehicle/DayNight.java",
               ROOT / "shared/src/com/veloster/vehicle/Crossfade.java",
               ROOT / "shared/src/com/veloster/vehicle/TaxiFare.java",
               ROOT / "shared/src/com/veloster/vehicle/TaxiTariff.java",
               ROOT / "shared/src/com/veloster/vehicle/TaxiZones.java",
               ROOT / "shared/src/com/veloster/vehicle/TaxiZoneData.java",
               ROOT / "shared/src/com/veloster/vehicle/AmpQueue.java", ROOT / "shared/src/com/veloster/vehicle/AmpSpectrum.java",
               ROOT / "shared/src/com/veloster/vehicle/LapTimer.java",
               ROOT / "shared/src/com/veloster/vehicle/CircuitLap.java",
               ROOT / "shared/src/com/veloster/vehicle/Circuits.java",
               ROOT / "shared/src/com/veloster/vehicle/TrackPath.java",
               ROOT / "shared/src/com/veloster/vehicle/CircuitData.java",
               ROOT / "shared/src/com/veloster/vehicle/CornerPeaks.java",
               ROOT / "shared/src/com/veloster/vehicle/CircuitTrack.java",
               ROOT / "shared/src/com/veloster/vehicle/LapLog.java",
               ROOT / "shared/src/com/veloster/vehicle/WindingTrack.java",
               ROOT / "shared/src/com/veloster/vehicle/WindingData.java",
               ROOT / "shared/src/com/veloster/vehicle/GpsFix.java",
               ROOT / "shared/src/com/veloster/vehicle/CarPaint.java",
               ROOT / "shared/src/com/veloster/vehicle/RoadJolt.java",
               ROOT / "shared/src/com/veloster/vehicle/Weather.java",
               ROOT / "shared/src/com/veloster/vehicle/Wx.java",
               ROOT / "shared/src/com/veloster/vehicle/ArcadeCarFrames.java",
               ROOT / "shared/src/com/veloster/vehicle/PlatePixels.java",
               ROOT / "shared/src/com/veloster/vehicle/EngineSynth.java", ROOT / "shared/src/com/veloster/vehicle/RpmProjection.java", ROOT / "shared/src/com/veloster/vehicle/UserSynth.java", ROOT / "shared/src/com/veloster/vehicle/UserCam.java", ROOT / "shared/src/com/veloster/vehicle/UserCamPcm.java", ROOT / "shared/src/com/veloster/vehicle/UserCamLow.java", ROOT / "shared/src/com/veloster/vehicle/UserV8.java", ROOT / "shared/src/com/veloster/vehicle/UserWhine.java", ROOT / "shared/src/com/veloster/vehicle/UserRally.java", ROOT / "shared/src/com/veloster/vehicle/UserRallyFx.java", ROOT / "shared/src/com/veloster/vehicle/UserLaunch.java", ROOT / "shared/src/com/veloster/vehicle/UserV6.java", ROOT / "shared/src/com/veloster/vehicle/UserV6Cut.java", ROOT / "shared/src/com/veloster/vehicle/UserStart.java", ROOT / "shared/src/com/veloster/vehicle/UserShift.java", ROOT / "shared/src/com/veloster/vehicle/LaunchWatch.java", ROOT / "shared/src/com/veloster/vehicle/SourceTone.java", ROOT / "shared/src/com/veloster/vehicle/RingTail.java",
               ROOT / "shared/src/com/veloster/vehicle/RevPreview.java",
               ROOT / "shared/src/com/veloster/vehicle/SpeedChime.java", ROOT / "shared/src/com/veloster/vehicle/DpfChime.java",
               ROOT / "shared/src/com/veloster/vehicle/ObdSchedule.java",
               ROOT / "shared/src/com/veloster/vehicle/Tiles.java",
               ROOT / "shared/src/com/veloster/vehicle/OverviewLayout.java", ROOT / "shared/src/com/veloster/vehicle/Peaks.java",
               ROOT / "shared/src/com/veloster/vehicle/RevMatch.java",
               ROOT / "shared/src/com/veloster/vehicle/ShiftCoach.java",
               ROOT / "shared/src/com/veloster/vehicle/GearRatios.java",
               ROOT / "shared/src/com/veloster/vehicle/GearRpm.java",
               ROOT / "shared/src/com/veloster/vehicle/ArcadeGame.java",
               ROOT / "shared/src/com/veloster/vehicle/SpeedCal.java",
               ROOT / "shared/src/com/veloster/vehicle/CarEngine.java", ROOT / "shared/src/com/veloster/vehicle/ColdRpm.java",
               ROOT / "shared/src/com/veloster/vehicle/InputLog.java",
               ROOT / "shared/src/com/veloster/vehicle/CarOutlet.java", ROOT / "shared/src/com/veloster/vehicle/LinkRetry.java", ROOT / "shared/src/com/veloster/vehicle/StateBin.java", ROOT / "shared/src/com/veloster/vehicle/NaviDest.java", ROOT / "shared/src/com/veloster/vehicle/NaviSearch.java", ROOT / "shared/src/com/veloster/vehicle/RecordedEngine.java", ROOT / "shared/src/com/veloster/vehicle/EngineSamplePack.java", ROOT / "shared/src/com/veloster/vehicle/LoopEngine.java", ROOT / "shared/src/com/veloster/vehicle/ExhaustEngine.java", ROOT / "shared/src/com/veloster/vehicle/EnginePackZip.java", ROOT / "shared/src/com/veloster/vehicle/EnginePackIn.java", ROOT / "shared/src/com/veloster/vehicle/PackIn.java", ROOT / "shared/src/com/veloster/vehicle/ModelPack.java", ROOT / "shared/src/com/veloster/vehicle/BtUpdate.java", ROOT / "shared/src/com/veloster/vehicle/BuildOrder.java", ROOT / "shared/src/com/veloster/vehicle/Changes.java", ROOT / "shared/src/com/veloster/vehicle/AppInfo.java",
               ROOT / "shared/src/com/veloster/vehicle/SettingsBackup.java", ROOT / "shared/src/com/veloster/vehicle/BackupRecords.java", ROOT / "shared/src/com/veloster/vehicle/ArtCache.java", ROOT / "shared/src/com/veloster/vehicle/MediaLine.java", ROOT / "shared/src/com/veloster/vehicle/MediaLog.java", ROOT / "shared/src/com/veloster/vehicle/MediaState.java", ROOT / "shared/src/com/veloster/vehicle/LyricSync.java", ROOT / "shared/src/com/veloster/vehicle/Lrc.java",
               ROOT / "shared/src/com/veloster/vehicle/RemoteEdits.java",
               ROOT / "shared/src/com/veloster/vehicle/TripSummary.java",
               ROOT / "shared/src/com/veloster/vehicle/SoundSettings.java", ROOT / "shared/src/com/veloster/vehicle/SynthSet.java", ROOT / "shared/src/com/veloster/vehicle/SoundPane.java", ROOT / "shared/src/com/veloster/vehicle/CpuWatch.java",
               ROOT / "shared/src/com/veloster/vehicle/FloatSettings.java",
               ROOT / "shared/src/com/veloster/vehicle/TestFiles.java", ROOT / "shared/src/com/veloster/vehicle/PedalTone.java",
               ROOT / "shared/src/com/veloster/vehicle/MaintItems.java",
               ROOT / "shared/src/com/veloster/vehicle/ClutchLife.java",
               ROOT / "shared/src/com/veloster/vehicle/MaintLog.java",
               ROOT / "shared/src/com/veloster/vehicle/MaintJudge.java",
               ROOT / "shared/src/com/veloster/vehicle/MaintLayout.java",
               ROOT / "shared/src/com/veloster/vehicle/Glide.java", ROOT / "shared/src/com/veloster/vehicle/VsyncPace.java",
               ROOT / "shared/src/com/veloster/vehicle/SoundYield.java",
               ROOT / "shared/src/com/veloster/vehicle/Tbt.java",
               ROOT / "shared/src/com/veloster/vehicle/SpeedCam.java",
               ROOT / "shared/src/com/veloster/vehicle/PowerCurve.java",
               ROOT / "shared/src/com/veloster/vehicle/FontFile.java",
               ROOT / "shared/src/com/veloster/vehicle/SystemFonts.java",
               ROOT / "shared/src/com/veloster/vehicle/BundledFonts.java",
               ROOT / "shared/src/com/veloster/i18n/UiText.java",
               ROOT / "shared/src/com/veloster/diagnostics/StallWatch.java", ROOT / "shared/src/com/veloster/diagnostics/ProcLoad.java", ROOT / "shared/src/com/veloster/diagnostics/ErrorLog.java", ROOT / "shared/src/com/veloster/diagnostics/Report.java", ROOT / "shared/src/com/veloster/diagnostics/CarCrash.java", ROOT / "shared/src/com/veloster/diagnostics/Qr.java", ROOT / "shared/src/com/veloster/diagnostics/QrReport.java",
               ROOT / "apps/dashboard/src/com/veloster/dashboard/HscanFrameDecoder.java",
               ROOT / "apps/dashboard/src/com/veloster/dashboard/BootQuiet.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/OpenAtStart.java",
               ROOT / "apps/dashboard/src/com/veloster/dashboard/FloatResize.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearGate.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearWait.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearMark.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearBack.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearKey.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearSignal.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/CarPlayDest.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/RearBox.java"]   # 후방 보기
    sources += [hub / (name + ".java") for name in ("RadioTrial", "BluetoothSession", "UsbWatch", "RebootRequest", "QuickEntryPolicy", "BrightnessProfiles", "StatsResetPolicy", "StatsHeader", "SupportLog")]
    # USB 업데이트 (from upstream bcc6141): the signed bundle manifest and the APK checks My Apps runs before installing.
    sources += [hub / "usb/UsbBundle.java"]
    # 세컨드 디스플레이: the outlet line parser, the pages, the drive recordings and the adapter to the dashboard's renderers
    sd = ROOT / "apps/seconddisplay/src"
    sources += [sd / "com/i30pd/seconddisplay" / (name + ".java") for name in ("Frame", "Pages", "Pile", "Shapes", "Recorder", "Trace", "Edits", "SmoothCombo", "Update", "DriveLog", "LastCar", "DemoDrive", "SoundPreview", "BackupStore", "CarPick", "CarUpdate", "ArtFind", "Polite", "AutoStart", "Transport", "Draft", "ApplyState", "CarScreen", "ThumbCache", "TextDrag", "WxFetch", "ReplaySeek", "DynoScan", "Places", "TileAlarm", "PhoneSoundRule", "PhoneVoice", "LagProbe", "ScreenRule", "AiText")] + [sd / "com/veloster/vehicle" / n for n in ("RemoteState.java", "PhoneText.java")]
    # 네온 드라이브 and 내 차 (ported from upstream): the signals, the model, the i30 sprite; the mesh reader and lamp state.
    neon = ROOT / "apps/neondrive/src/com/veloster/neondrive"
    sources += [neon / (name + ".java") for name in ("PdSignals", "DriveModel", "CarSprite", "Theme", "SolarClock", "PixelFont", "ModeLook")]
    sources += [ROOT / "apps/dashboard/src/com/veloster/car3d" / (name + ".java") for name in ("CarKind", "CarScene", "CarPlate", "CarMenu", "CarHud", "CarCamera", "CarFrameGate")]
    # in shared/ since the phone's 주차 game (removed 2026-12-09) read the same mesh and lamp state; the dashboard compiles all of shared/
    sources += [ROOT / "shared/src/com/veloster" / n for n in ("car3d/CarModel.java", "car3d/CarState.java", "neondrive/DriveSignals.java")]
    sources += sorted((ROOT / "i30pd_port/app/preview/android/graphics").glob("*.java"))   # CarPlate draws with the preview's Java2D stand-ins
    # 내비 알림·회전 (from upstream 32729a1 0e8a0be): the OSD look per screen, the turn from the cluster dump, the OSD request
    sources += [ROOT / "shared/src/com/veloster/vehicle" / (name + ".java") for name in ("OsdSkin", "NaviTurn")]
    sources += [ROOT / "apps/dashboard/src/com/veloster/dashboard/NaviOsdRequest.java", ROOT / "apps/dashboard/src/com/veloster/dashboard/OsdSlots.java",
                ROOT / "shared/src/com/veloster/vehicle/NaviLanes.java", ROOT / "shared/src/com/veloster/vehicle/NaviSafety.java", ROOT / "shared/src/com/veloster/vehicle/RoadAhead.java",
               ROOT / "shared/src/com/veloster/vehicle/TunnelAlert.java"]
    # 내비 패치 (from upstream 76f968f): the patch maker and the V1 signer, with dexlib2 (third_party/dexlib2)
    sources += [ROOT / "apps/dashboard/src/com/veloster/navipatch" / (name + ".java") for name in ("NaviPatcher", "NaviMapPatch", "ApkV1Signer")]
    sources += [ROOT / "apps/dashboard/navi-bridge/pace/com/mnsoft/navi/VnMapPace.java", ROOT / "tests/map-pace/NaviConfig.java"]   # 지도 자주 그리기 (upstream 6f33d69d)
    libs = os.pathsep.join(str(ROOT / "third_party/dexlib2" / n) for n in ("dexlib2-2.5.2.jar", "guava-27.1-android.jar", "failureaccess-1.0.1.jar"))
    sources += [ROOT / "scripts/k88/HeadSignals.java"]   # 집 헤드유닛 대역
    tests = sorted((ROOT / "tests").glob("*Test.java"))
    sources += tests
    with tempfile.TemporaryDirectory(prefix="vn-public-tests-") as temporary:
        argfile = Path(temporary) / "sources.txt"   # @file: a long checkout path (a worktree) passed Windows' 32 K command line (12-19)
        argfile.write_text("\n".join('"' + str(x).replace("\\", "/") + '"' for x in sources), encoding="utf-8")
        subprocess.run([str(javac), "-encoding", "UTF-8", "-nowarn", "-cp", libs, "-d", temporary, "@" + str(argfile)], check=True)
        for test in tests[k::n]:
            cls = {"StallWatchTest": "com.veloster.diagnostics.", "CruiseLaneTest": "com.veloster.vehicle.", "LaneOffTest": "com.veloster.vehicle.", "GearVoiceTest": "com.veloster.vehicle.", "MediaLogTest": "com.veloster.vehicle.", "LaneOffSoundTest": "com.veloster.vehicle.", "PedalToneTest": "com.veloster.vehicle.", "HscanFrameDecoderTest": "com.veloster.dashboard.", "HeadSignalsTest": "com.veloster.dashboard.", "RearGateTest": "com.veloster.dashboard.", "RearKeyTest": "com.veloster.dashboard.", "RearBackTest": "com.veloster.dashboard.", "RearWaitTest": "com.veloster.dashboard.", "RearSignalTest": "com.veloster.dashboard.", "FloatResizeTest": "com.veloster.dashboard.", "CarPlayDestTest": "com.veloster.dashboard.", "RearLeverTest": "com.veloster.vehicle.", "ArcadeGameTest": "com.veloster.vehicle.", "CarSpecTest": "com.veloster.vehicle.", "EcuIdTest": "com.veloster.vehicle.", "LearnedKeepTest": "com.veloster.vehicle.", "SoundYieldTest": "com.veloster.vehicle.", "SourceToneTest": "com.veloster.vehicle.", "SynthSetTest": "com.veloster.vehicle.", "UserSynthTest": "com.veloster.vehicle.", "SoundPaneTest": "com.veloster.vehicle.", "TrialSoundsTest": "com.veloster.vehicle.", "CpuWatchTest": "com.veloster.vehicle.", "RingTailTest": "com.veloster.vehicle.", "ExhaustEngineTest": "com.veloster.vehicle.", "RpmProjectionTest": "com.veloster.vehicle.", "ShiftBeepRpmTest": "com.veloster.vehicle.", "NaviPatchTest": "com.veloster.navipatch.", "NaviMapPatchTest": "com.veloster.navipatch.", "MapPaceTest": "com.mnsoft.navi.", "OsdSkinTest": "com.veloster.vehicle.", "NaviTurnTest": "com.veloster.vehicle.", "NaviOsdRequestTest": "com.veloster.dashboard.", "OsdSlotsTest": "com.veloster.dashboard.", "PowerPeakTest": "com.veloster.vehicle.", "GraphSpanTest": "com.veloster.vehicle.", "CircuitTrackTest": "com.veloster.vehicle.", "LapLogTest": "com.veloster.vehicle.", "WindingTrackTest": "com.veloster.vehicle.", "CarEngineThreadTest": "com.veloster.vehicle.", "CarValuesTest": "com.veloster.vehicle.", "SupportLogTest": "com.veloster.carplayhub.", "BrightnessProfilesTest": "com.veloster.carplayhub.", "PhoneSoundTest": "com.i30pd.seconddisplay.", "PhoneUpdateTest": "com.i30pd.seconddisplay.", "CarPickTest": "com.i30pd.seconddisplay.", "AutoStartTest": "com.i30pd.seconddisplay.", "BtUpdateTest": "com.i30pd.seconddisplay.", "AlbumArtTest": "com.i30pd.seconddisplay.", "TextDragTest": "com.i30pd.seconddisplay.", "OutletLineTest": "com.veloster.vehicle.", "OutletAnswerTest": "com.veloster.vehicle.", "StateBinTest": "com.veloster.vehicle.", "WxTest": "com.veloster.vehicle.", "DragTraceTest": "com.veloster.vehicle.", "WxFetchTest": "com.i30pd.seconddisplay.", "PlacesTest": "com.i30pd.seconddisplay.", "TileAlarmTest": "com.i30pd.seconddisplay.", "RecordedEngineTest": "com.veloster.vehicle.", "EnginePackZipTest": "com.veloster.vehicle.", "TaxiZoneIndexTest": "com.veloster.vehicle.", "AmpTest": "com.veloster.vehicle.", "ArtFallbackTest": "com.veloster.vehicle.", "VsyncPaceTest": "com.veloster.vehicle."}.get(test.stem, "") + test.stem   # tests of package-private classes
            run_test([str(java), *pinned, "-ea", "-Dvn.root=" + str(ROOT), "-cp", temporary + os.pathsep + libs, cls])   # tests read repo files by relative path
    # Renderer tests (tests/render): PitRenderer and every screen it draws, against the preview's Java2D stand-ins and stubs,
    # the way i30pd_port/app/preview/preview.sh builds them (-sourcepath finds the renderers).
    preview = ROOT / "i30pd_port/app/preview"
    render = sorted((ROOT / "tests/render").glob("*Test.java"))
    with tempfile.TemporaryDirectory(prefix="vn-render-tests-") as temporary:
        roots, still = [ROOT / "shared/src", ROOT / "apps/seconddisplay/src", ROOT / "apps/neondrive/src"], Path(temporary) / "still"
        on_still_clock(roots, still)
        subprocess.run([str(javac), "-encoding", "UTF-8", "-proc:none", "-nowarn", "-sourcepath", os.pathsep.join(map(str, [still, *roots, ROOT / "tests/render"])), "-d", temporary,
                        *map(str, sorted((preview / "android/graphics").glob("*.java")) + sorted((preview / "stubs").glob("*.java"))
                             + [still / "com/veloster/vehicle/PitRenderer.java"] + render)], check=True)
        for test in render[k::n]:
            run_test([str(java), *pinned, "-ea", "-Djava.awt.headless=true", "-cp", temporary, "com.veloster.vehicle." + test.stem])
        # The header's logo is as wide as its text in the font in use (설정 → 글꼴): its ◀ checked in the wide ones too (12-10).
        # DejaVu where the system has it (CI's Linux default), NanumSquare Neo Bold: the widest "i30 PD" of the font pack, drawn bold.
        for font in [] if k != n - 1 else [ROOT / "fontpack/fonts/NanumSquareNeo-cBd.ttf",
                     *[f for f in (Path("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"), Path("C:/Windows/Fonts/DejaVuSans.ttf")) if f.exists()][:1]]:
            run_test([str(java), *pinned[:-1], "-Dpreview.base=" + str(font), "-ea", "-Djava.awt.headless=true", "-cp", temporary,
                            "com.veloster.vehicle.HeaderArrowTest"])
    ran = len(tests[k::n]) + len(render[k::n])
    print("PASS: " + str(ran) + " synthetic host test programs" + (f" (shard {k}/{n} of {len(tests) + len(render)})" if n > 1 else "")
          + ". Vehicle operation is outside this scope.")


if __name__ == "__main__":
    main()
