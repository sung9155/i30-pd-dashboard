#!/usr/bin/env bash
# The install page's two parts made of the app's own Java, with TeaVM 0.14.1 (Apache-2.0):
#   teavm.sh screens   docs/install/kit/dash.js    the dashboard's renderer (PitRenderer) on a page canvas
#   teavm.sh engine    docs/install/kit/synth.js   the stable app's engine sounds
# JAVA17 and JAVA21: the two JDKs' bin folders. TEAVM: a folder of TeaVM's jars (teavm_get.py gets them into ./lib).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$(cd "$here/../../.." && pwd)"; kit="$root/docs/install/kit"
win(){ command -v cygpath >/dev/null && cygpath -m "$1" || echo "$1"; }
J17="${JAVA17:-/c/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot/bin}"; J21="${JAVA21:-/c/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot/bin}"; L="$(win "${TEAVM:-$here/lib}")"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT; T="$(win "$tmp")"; H="$(win "$here")"; F="$(win "$root")"; mkdir -p "$tmp/cls" "$tmp/gen" "$tmp/out"
case "$1" in
  screens) python "$here/screens/patch.py" "$F" "$T/gen"; main=WebDash; path="$H/screens/src;$T/gen;$F/shared/src"; from=("$H/screens/src/com/veloster/vehicle/WebDash.java" "$H/screens/src/org/teavm/classlib/java/util/TScanner.java" "$H/screens/src/org/teavm/classlib/impl/tz/DateTimeZoneProvider.java"); type=es2015;;
  engine) main=WebSynth; path="$H/engine;$F/shared/src"; from=("$H/engine/WebSynth.java"); type=common-js;;
esac
"$J17/javac" -encoding UTF-8 -proc:none -nowarn -cp "$L/teavm-jso-0.14.1.jar;$L/teavm-jso-apis-0.14.1.jar;$L/teavm-classlib-0.14.1.jar" -sourcepath "$path" -d "$T/cls" "${from[@]}"
jars=(); for j in classlib jso jso-impl jso-apis platform interop core; do jars+=("$L/teavm-$j-0.14.1.jar"); done
"$J21/java" -Xmx3g -cp "$L/*" org.teavm.cli.TeaVMRunner -p "$T/cls" "${jars[@]}" "$L/jzlib-1.1.3.jar" "$L/joda-time-2.12.2.jar" "$L/commons-io-2.20.0.jar" -t js -O 2 -m --js-module-type $type -d "$T/out" -f out.js com.veloster.vehicle.$main | grep -v "^INFO\|complete" || true
if [ "$1" = screens ]; then python "$here/screens/post.py" "$T/out/out.js"; cp "$tmp/out/out.js" "$kit/dash.js"; else cp "$tmp/out/out.js" "$kit/synth.js"; fi
ls -la "$kit"/{dash,synth}.js
