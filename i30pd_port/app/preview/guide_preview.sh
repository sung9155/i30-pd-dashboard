#!/usr/bin/env bash
# Usage: guide_preview.sh <this repo root> <out dir> : the pictures of 설치 안내 "처음 쓰는 법" as PNG (GuidePreview.java).
# docs/install/kit/first/*.webp are made with it by scripts/install_page/make/pictures.py.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
javac -nowarn -proc:none -encoding UTF-8 -sourcepath "$1/shared/src" -d "$tmp" "$here"/android/graphics/*.java "$here"/stubs/*.java \
  "$1/shared/src/com/veloster/vehicle/BundledFonts.java" "$here/TabsPreview.java" "$here/GuidePreview.java"
java -Dstdout.encoding=UTF-8 -Djava.awt.headless=true -Dpreview.root="$1" -Dpreview.fonts="${PREVIEW_FONTS:-$here/fonts}" -cp "$tmp" \
  com.veloster.vehicle.GuidePreview "$here/../../logs/act_one_drive_10min_20260101_120000.log" "$2"
