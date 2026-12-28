#!/usr/bin/env bash
# Usage: video_preview.sh <this repo root> <hscan log> <start s> <turn s> <out dir> : films of the screens and their first pictures
# (the older 설치 안내's docs/install/video, now only in git's history: classic, race and neon; .en for the two with Korean tabs; 설치 안내 still uses the neon one, kit/neon.mp4). JDK + ffmpeg, no device, no sound.
# The film is SECS of the log from <start>, as a loop: its last FADE seconds go over into its beginning, and it is cut open
# at <turn> (seconds into the film), a lively place, so the poster is one too.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$1"; log="$2"; START="$3" TURN="$4" out="$5"; mkdir -p "$out"
fonts="${PREVIEW_FONTS:-$here/fonts}"
[ -f "$fonts/Roboto-Regular.ttf" ] && [ -f "$fonts/Roboto-Light.ttf" ] || { echo "no Roboto in $fonts (TABS.md): the car's face is needed" >&2; exit 1; }
SECS="${SECS:-12.5}" FADE=0.5
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT; mkdir "$tmp/pit" "$tmp/neon"
sep=:; case "$(uname -s)" in MINGW*|MSYS*) sep=';';; esac
javac -nowarn -proc:none -encoding UTF-8 -sourcepath "$root/shared/src" -d "$tmp/pit" "$here"/android/graphics/*.java "$here"/stubs/*.java \
  "$root/shared/src/com/veloster/vehicle/BundledFonts.java" "$here"/{VideoPreview,VideoPit}.java &
javac -nowarn -proc:none -encoding UTF-8 -sourcepath "$root/shared/src${sep}$root/apps/neondrive/src" -d "$tmp/neon" \
  "$root"/tests/neondrive-preview/android/graphics/*.java "$here"/stubs_neon/*.java "$here"/{VideoPreview,VideoNeon}.java &
wait
film(){ local cls=pit name="$1" k="$3" crf="$4"; [ "$1" = neon ] && cls=neon; [ "$2" = en ] && name="$1.en"
  local len; len="$(awk "BEGIN{print $SECS-$FADE}")"
  java -Djava.awt.headless=true -Dpreview.fonts="$fonts" -cp "$tmp/$cls" com.veloster.vehicle.VideoPreview "$log" "$START" "$SECS" "$1" "$2" "$k" |
  ffmpeg -v error -y -f rawvideo -pix_fmt bgr24 -s "$(awk "BEGIN{print 800*$k\"x\"480*$k}")" -r 30 -i - -filter_complex "[0]split=4[a][b][c][d];
[a]trim=$TURN:$len,setpts=PTS-STARTPTS[mid];[b]trim=$len:$SECS,setpts=PTS-STARTPTS[tail];[c]trim=0:$FADE,setpts=PTS-STARTPTS[head];[d]trim=$FADE:$TURN,setpts=PTS-STARTPTS[rest];
[tail][head]blend=all_expr='A*(1-(N+1)/($FADE*30+1))+B*(N+1)/($FADE*30+1)'[seam];[mid][seam][rest]concat=n=3,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p[v]" \
    -map "[v]" -an -c:v libx264 -preset veryslow -profile:v high -level 4.0 -crf "$crf" -g 150 -x264-params "${X264:-aq-mode=3}" -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv \
    -map_metadata -1 -fflags +bitexact -flags:v +bitexact -movflags +faststart "$out/$name.mp4"
  ffmpeg -v error -y -i "$out/$name.mp4" -frames:v 1 -c:v libwebp -quality 86 -map_metadata -1 "$out/$name.webp"; }
if [ -n "${ONLY:-}" ]; then film $ONLY; else   # language, scale (1 = the car's 800x480), quality
film classic ko 1.5 20 & film classic en 1.5 20 & film race ko 1.5 20 & film race en 1.5 20 & film neon ko 1 25 & wait; fi
ls -l "$out"
