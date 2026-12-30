#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
if command -v javac >/dev/null 2>&1; then
  javac -encoding UTF-8 -source 8 -target 8 -d "$d" app/src/main/java/br/jp/rxfpv/FrameTiming.java tests/FrameTimingTest.java
else
  java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -d "$d" app/src/main/java/br/jp/rxfpv/FrameTiming.java tests/FrameTimingTest.java
fi
java -cp "$d" br.jp.rxfpv.FrameTimingTest
