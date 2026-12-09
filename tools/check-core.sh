#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
find core/src/main/java core/src/test/java -name '*.java' -print0 | xargs -0 javac --release 17 -d "$tmp"
java -cp "$tmp" fr.arpet.core.CoreContractTest
