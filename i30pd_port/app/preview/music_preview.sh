#!/usr/bin/env bash
# Usage: music_preview.sh <this repo root> <out dir> <cover image> [tag] [second cover image]   (PREVIEW_THEME=night for the night colours)
# 음악 screen (MusicCluster) captures: art / no art, lyrics / none, a long title, nothing playing.
# Layout check only: the real compile against android.jar happens in the app build (app/README.md).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
src="$1/shared/src/com/veloster"
log="$here/../../logs/act_one_drive_10min_20260101_120000.log"
out="$2"; cover="$3"; tag="${4:-n}"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
javac -proc:none -encoding UTF-8 -sourcepath "$1/shared/src" -d "$tmp" "$here"/android/graphics/*.java "$src/i18n/UiText.java" \
  "$src"/vehicle/*Cluster*.java "$src"/vehicle/{CarPaint,FloatSkin,FloatLayouts,EngineSynth,LapTimer,Tiles,RoadJolt,Weather,ArcadeCarFrames,TaxiFare,TaxiTariff,TaxiZones,TaxiZoneData,GpsFix,CircuitLap,Circuits,CircuitData,TrackPath,Telemetry,Theme,ThemeShapes,HeaderTabs,SettingsLayout,MaintItems,MaintLog,MaintJudge,PitRenderer,SparkRetard,DayPhase,GaugeRenderer,GraphRenderer,PerformanceRenderer,RaceRenderer,RevMatch,ShiftCoach,GearRatios,ArcadeGame,SpeedCal,ShowRenderer,VehicleProfile,DriveStats,GaugeLayout,GraphLayout,OverviewLayout,ShiftGuide,MediaState,SpeedChime,FloatPanel,FloatMusic,MilLamp}.java \
  "$here"/stubs/*.java "$here/TabsPreview.java" "$here/MusicPreview.java"   # stubs: ShiftBeep / EngineSound need android.media, the renderers only read their constants
# Android 4.2 Roboto (see TABS.md "다시 그리기"); without it Latin text falls back to the CJK font.
fonts="${PREVIEW_FONTS:-$here/fonts}"
[ -f "$fonts/Roboto-Regular.ttf" ] || echo "note: no Roboto in $fonts, Latin text uses the CJK font" >&2
java -Djava.awt.headless=true -Dpreview.root="$1" -Dpreview.fonts="$fonts" -Dpreview.theme="${PREVIEW_THEME:-n}" -Dpreview.paint="${PREVIEW_PAINT:-blue}" -Dpreview.torque="${PREVIEW_TORQUE:-0}" -Dpreview.rpmstep="${PREVIEW_RPMSTEP:-10}" -Dpreview.ctemp="${PREVIEW_CTEMP:-}" -Dpreview.lenient="${PREVIEW_LENIENT:+true}" -Dpreview.night="${PREVIEW_NIGHT:-false}" -Dpreview.only="${PREVIEW_ONLY:-}" -cp "$tmp" com.veloster.vehicle.MusicPreview "$log" "$out" "$cover" "$tag" ${5:+"$5"}
