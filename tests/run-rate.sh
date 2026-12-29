#!/usr/bin/env bash
set -euo pipefail
raw=$(realpath "$1")
cd "$(dirname "$0")/.."
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
java com.sun.tools.javac.Main -encoding UTF-8 -d "$d" app/src/main/java/br/jp/rxfpv/CameraStream.java tests/StreamRateTest.java
java -cp "$d" br.jp.rxfpv.StreamRateTest "$raw"
