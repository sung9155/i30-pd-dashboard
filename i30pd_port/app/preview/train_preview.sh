#!/usr/bin/env bash
# Usage: train_preview.sh <this repo root> <out dir> [float|clutch]   (float: the 플로팅 파워트레인 칸 sheets only; clutch: the driving clutch's box, 12-11)
# 파워트레인 (36, TrainCluster) captures: themes, English, slip, cold engine, no TCU reply, the 6MT variant; the phone placements with their value cards.
# Layout check only: the real compile against android.jar happens in the app build (app/README.md).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
src="$1/shared/src/com/veloster"
log="$here/../../logs/act_one_drive_10min_20260101_120000.log"
out="$2"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
javac -proc:none -encoding UTF-8 -sourcepath "$1/shared/src" -d "$tmp" "$here"/android/graphics/*.java "$src/i18n/UiText.java" \
  "$src"/vehicle/*Cluster*.java "$src"/vehicle/{GearRpm,CarPaint,FloatSkin,FloatLayouts,EngineSynth,LapTimer,Tiles,RoadJolt,Weather,ArcadeCarFrames,TaxiFare,TaxiTariff,TaxiZones,TaxiZoneData,GpsFix,CircuitLap,Circuits,CircuitData,TrackPath,Telemetry,Theme,ThemeShapes,HeaderTabs,SettingsLayout,MaintItems,MaintLog,MaintJudge,PitRenderer,SparkRetard,DayPhase,GaugeRenderer,GraphRenderer,PerformanceRenderer,RaceRenderer,RevMatch,ShiftCoach,GearRatios,ArcadeGame,SpeedCal,ShowRenderer,VehicleProfile,DriveStats,GaugeLayout,GraphLayout,OverviewLayout,ShiftGuide,MediaState,SpeedChime,FloatPanel,FloatMusic,MilLamp}.java \
  "$here"/stubs/*.java "$here/TabsPreview.java" "$here/TrainPreview.java" "$here/BoostPreview.java" "$1/apps/seconddisplay/src/com/i30pd/seconddisplay/Pages.java" "$1/apps/seconddisplay/src/com/veloster/vehicle/SpareCell.java" "$1/apps/seconddisplay/src/com/veloster/vehicle/TimeStack.java"   # stubs: ShiftBeep / EngineSound need android.media, the renderers only read their constants
fonts="${PREVIEW_FONTS:-$here/fonts}"   # Android 4.2 Roboto if there; else the repo's Pretendard, as the host tests draw
java -Dstdout.encoding=UTF-8 -Djava.awt.headless=true -Dpreview.root="$1" -Dpreview.fonts="$fonts" -Dpreview.base="$1/apps/dashboard/assets/fonts/Pretendard-Regular.ttf" -cp "$tmp" com.veloster.vehicle.TrainPreview "$log" "$out" "${@:3}"
