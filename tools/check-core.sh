#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
find core/src/main/java core/src/test/java -name '*.java' -print0 | xargs -0 javac --release 17 -d "$tmp"
java -cp "$tmp" fr.arpet.core.CoreContractTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/simulation/java/fr/arpet/app/simulation/SimulationWorld.java \
  tools/tests/fr/arpet/app/simulation/SimulationWorldTest.java
java -cp "$tmp" fr.arpet.app.simulation.SimulationWorldTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/main/java/fr/arpet/app/render/FurQuality.java \
  app/src/main/java/fr/arpet/app/render/FurGeometry.java \
  tools/tests/fr/arpet/app/render/FurGeometryTest.java
java -cp "$tmp" fr.arpet.app.render.FurGeometryTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/LiteGeometry.java \
  app/src/lite/java/fr/arpet/app/lite/LiteWorld.java \
  tools/tests/fr/arpet/app/lite/LiteGeometryTest.java
java -cp "$tmp" fr.arpet.app.lite.LiteGeometryTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/StepOdometer.java \
  app/src/lite/java/fr/arpet/app/lite/StepPulseDetector.java \
  tools/tests/fr/arpet/app/lite/LiteWalkingTest.java
java -cp "$tmp" fr.arpet.app.lite.LiteWalkingTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/ObstacleInference.java \
  app/src/lite/java/fr/arpet/app/lite/GroundFlow.java \
  app/src/lite/java/fr/arpet/app/lite/VisualOdometry.java \
  tools/tests/fr/arpet/app/lite/VisualOdometryTest.java
java -cp "$tmp" fr.arpet.app.lite.VisualOdometryTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/ObstacleMemory.java \
  tools/tests/fr/arpet/app/lite/ObstacleTest.java
java -cp "$tmp" fr.arpet.app.lite.ObstacleTest
