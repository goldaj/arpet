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
  app/src/lite/java/fr/arpet/app/lite/MotionEvidence.java \
  app/src/lite/java/fr/arpet/app/lite/HardwareStepGate.java \
  tools/tests/fr/arpet/app/lite/LiteWalkingTest.java
java -cp "$tmp" fr.arpet.app.lite.LiteWalkingTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/ObstacleInference.java \
  app/src/lite/java/fr/arpet/app/lite/GroundFlow.java \
  app/src/lite/java/fr/arpet/app/lite/VisualOdometry.java \
  app/src/lite/java/fr/arpet/app/lite/VisualMotionGate.java \
  tools/tests/fr/arpet/app/lite/VisualOdometryTest.java
java -cp "$tmp" fr.arpet.app.lite.VisualOdometryTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/ObstacleMemory.java \
  tools/tests/fr/arpet/app/lite/ObstacleTest.java
java -cp "$tmp" fr.arpet.app.lite.ObstacleTest
javac --release 17 -cp "$tmp" -d "$tmp" tools/tests/fr/arpet/app/lite/StationaryTest.java
java -cp "$tmp" fr.arpet.app.lite.StationaryTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/PlanarPatchMatcher.java \
  app/src/lite/java/fr/arpet/app/lite/LocalGroundAnchor.java \
  app/src/lite/java/fr/arpet/app/lite/AnchorTrack.java \
  app/src/lite/java/fr/arpet/app/lite/AnchoredPose.java \
  tools/tests/fr/arpet/app/lite/LocalAnchorTest.java
java -cp "$tmp" fr.arpet.app.lite.LocalAnchorTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/FixedPlacement.java \
  tools/tests/fr/arpet/app/lite/WorldAnchorTest.java
java -cp "$tmp" fr.arpet.app.lite.WorldAnchorTest
javac --release 17 -cp "$tmp" -d "$tmp" \
  app/src/lite/java/fr/arpet/app/lite/LivePoseFusion.java \
  app/src/lite/java/fr/arpet/app/lite/CameraRecovery.java \
  tools/tests/fr/arpet/app/lite/LiveFallbackTest.java
java -cp "$tmp" fr.arpet.app.lite.LiveFallbackTest
