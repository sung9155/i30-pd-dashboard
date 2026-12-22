#!/usr/bin/env bash
# Usage: boost_preview.sh <this repo root> <out dir>   (부스트 screen 38, BoostCluster: 큰 바늘 B1, 부스트·RPM B2)
# A full-throttle pull drawn frame by frame (the owner's mapped car: 1.29 bar @ 4,610 rpm), in four themes, cruising, English;
# the phone's placements (portrait, landscape) cut as the app does.
# Layout check only: the real compile against android.jar happens in the app build (app/README.md).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
src="$1/shared/src/com/veloster"
log="$here/../../logs/act_one_drive_10min_20260101_120000.log"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
javac -proc:none -encoding UTF-8 -sourcepath "$1/shared/src" -d "$tmp" "$here"/android/graphics/*.java "$src/i18n/UiText.java" \
  "$src"/vehicle/*Cluster*.java "$src"/vehicle/{GearRpm,CarPaint,FloatSkin,FloatLayouts,EngineSynth,LapTimer,Tiles,RoadJolt,Weather,ArcadeCarFrames,TaxiFare,TaxiTariff,TaxiZones,TaxiZoneData,GpsFix,CircuitLap,Circuits,CircuitData,TrackPath,Telemetry,Theme,ThemeShapes,HeaderTabs,SettingsLayout,MaintItems,MaintLog,MaintJudge,PitRenderer,SparkRetard,DayPhase,GaugeRenderer,GraphRenderer,PerformanceRenderer,RaceRenderer,RevMatch,ShiftCoach,GearRatios,ArcadeGame,SpeedCal,ShowRenderer,VehicleProfile,DriveStats,GaugeLayout,GraphLayout,OverviewLayout,ShiftGuide,MediaState,SpeedChime,FloatPanel,FloatMusic,MilLamp}.java \
  "$here"/stubs/*.java "$here/TabsPreview.java" "$here/TrainPreview.java" "$here/BoostPreview.java" "$1/apps/seconddisplay/src/com/i30pd/seconddisplay/Pages.java" "$1/apps/seconddisplay/src/com/veloster/vehicle/SpareCell.java" "$1/apps/seconddisplay/src/com/veloster/vehicle/TimeStack.java"
fonts="${PREVIEW_FONTS:-$here/fonts}"   # Android 4.2 Roboto if there; else the repo's Pretendard, as the host tests draw
java -Dstdout.encoding=UTF-8 -Djava.awt.headless=true -Dpreview.root="$1" -Dpreview.fonts="$fonts" -Dpreview.base="$1/apps/dashboard/assets/fonts/Pretendard-Regular.ttf" -cp "$tmp" com.veloster.vehicle.BoostPreview "$log" "$2" "${3:-}"
