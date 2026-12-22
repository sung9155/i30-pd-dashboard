#!/usr/bin/env bash
# Usage: bars_preview.sh <this repo root> [raw log] [out dir] [position 0..1]   (RPM 바에 토크 농담: each screen at 0 / 50 / 100 % learned, bars_sheet.png)
# Renders every dashboard tab from the real renderers + a real hscan log, through a Java2D android.graphics shim.
# Layout check only: the real compile against android.jar happens in the app build (app/README.md).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
src="$1/shared/src/com/veloster"
log="${2:-$here/../../logs/act_one_drive_10min_20260101_120000.log}"
out="${3:-$here/../screens_power}"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
javac -proc:none -encoding UTF-8 -sourcepath "$1/shared/src" -d "$tmp" "$here"/android/graphics/*.java "$src/i18n/UiText.java" \
  "$src"/vehicle/*Cluster*.java "$src"/vehicle/{CarPaint,FloatSkin,FloatLayouts,EngineSynth,LapTimer,Tiles,RoadJolt,Weather,ArcadeCarFrames,TaxiFare,TaxiTariff,TaxiZones,TaxiZoneData,GpsFix,CircuitLap,Circuits,CircuitData,TrackPath,Telemetry,Theme,ThemeShapes,HeaderTabs,SettingsLayout,MaintItems,MaintLog,MaintJudge,PitRenderer,SparkRetard,DayPhase,GaugeRenderer,GraphRenderer,PerformanceRenderer,RaceRenderer,RevMatch,ShiftCoach,GearRatios,ArcadeGame,SpeedCal,ShowRenderer,VehicleProfile,DriveStats,GaugeLayout,GraphLayout,OverviewLayout,ShiftGuide,MediaState,SpeedChime,FloatPanel,FloatMusic,MilLamp,PowerCurve,PowerBand}.java \
  "$here"/stubs/*.java "$here/BarsPreview.java"   # stubs: ShiftBeep / EngineSound need android.media, the renderers only read their constants
# Android 4.2 Roboto (see TABS.md "다시 그리기"); without it Latin text falls back to the CJK font.
fonts="${PREVIEW_FONTS:-$here/fonts}"
[ -f "$fonts/Roboto-Regular.ttf" ] || echo "note: no Roboto in $fonts, Latin text uses the CJK font" >&2
java -Djava.awt.headless=true -Dpreview.root="$1" -Dpreview.fonts="$fonts" -Dpreview.theme="${PREVIEW_THEME:-n}" -Dpreview.paint="${PREVIEW_PAINT:-blue}" -Dpreview.torque="${PREVIEW_TORQUE:-0}" -cp "$tmp" com.veloster.vehicle.BarsPreview "$log" "$out" "${4:-0.5}"
ls "$out"
