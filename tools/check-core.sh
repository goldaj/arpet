#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
shopt -s globstar nullglob
sources=(
  core/src/{main,test}/java/**/*.java
  app/src/simulation/java/fr/arpet/app/simulation/SimulationWorld.java
  app/src/ar/java/fr/arpet/app/ar/{ArContinuity,FloorPatch}.java
  app/src/main/java/fr/arpet/app/ClipCopy.java
  app/src/main/java/fr/arpet/app/render/{FurQuality,FurGeometry,PetArt}.java
  tools/tests/**/*.java
)
for file in app/src/lite/java/fr/arpet/app/lite/*.java; do
  if ! grep -Eq '^import (android\.|fr\.arpet\.app\.BuildConfig;)' "$file"; then sources+=("$file"); fi
done
if [[ ${1:-} == --audit ]]; then sources+=(docs/audit/{Presence,Suivi,Parallaxe}.java); fi
javac --release 17 -encoding UTF-8 -d "$tmp" "${sources[@]}"
if [[ ${1:-} == --horizon ]]; then
  java -cp "$tmp" fr.arpet.app.lite.HorizonTest --full
  exit
fi
if [[ ${1:-} == --inertial ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.InertialReplay "$@"
  exit
fi
if [[ ${1:-} == --support ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.SupportPlaneReplay "$@"
  exit
fi
if [[ ${1:-} == --band-trip ]]; then
  java -cp "$tmp" fr.arpet.app.lite.FloorBandJourneyTest --report
  exit
fi
if [[ ${1:-} == --band ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.FloorBandReplay "$@"
  exit
fi
if [[ ${1:-} == --framing ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.FramingReplay "$@"
  exit
fi
if [[ ${1:-} == --relief ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.ReliefReplay "$@"
  exit
fi
if [[ ${1:-} == --matte ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.MatteReplay "$@"
  exit
fi
if [[ ${1:-} == --rgbd ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.RgbdReplay "$@"
  exit
fi
if [[ ${1:-} == --walk ]]; then
  java -cp "$tmp" fr.arpet.app.lite.WalkReplay
  exit
fi
if [[ ${1:-} == --trail ]]; then
  java -cp "$tmp" fr.arpet.app.lite.WalkReplay --segments
  exit
fi
if [[ ${1:-} == --rise ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.RiseReplay "$@"
  exit
fi
if [[ ${1:-} == --relay ]]; then
  java -cp "$tmp" fr.arpet.app.lite.DelayedAssistTest --sweep
  exit
fi
if [[ ${1:-} == --scan ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.ScanReplay "$@"
  exit
fi
if [[ ${1:-} == --cost ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.DirectCost "$@"
  exit
fi
if [[ ${1:-} == --furniture ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.RoomOcclusion "$@"
  exit
fi
if [[ ${1:-} == --paper ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.PaperReplay "$@"
  exit
fi
if [[ ${1:-} == --density ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.DensityReplay "$@"
  exit
fi
if [[ ${1:-} == --atlas ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.RoomAtlasReplay "$@"
  exit
fi
if [[ ${1:-} == --room ]]; then
  shift
  java -cp "$tmp" fr.arpet.app.lite.RoomReplay "$@"
  exit
fi
for file in core/src/test/java/**/*Test.java tools/tests/**/*Test.java; do
  class="fr/${file#*/fr/}"
  class="${class%.java}"
  java -cp "$tmp" "${class//\//.}"
done
if [[ ${1:-} == --audit ]]; then
  java -Darpet.handheld=true -cp "$tmp" fr.arpet.app.lite.HandheldReplay
  java -Darpet.handheld=true -Darpet.replay.half=true -cp "$tmp" fr.arpet.app.lite.HandheldReplay
  java -cp "$tmp" fr.arpet.app.lite.Suivi
  java -cp "$tmp" fr.arpet.app.lite.Parallaxe
  java -cp "$tmp" fr.arpet.app.render.Presence
fi
