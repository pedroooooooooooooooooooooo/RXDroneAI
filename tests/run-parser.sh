#!/usr/bin/env bash
set -euo pipefail
cap=$(realpath "$1"); raw=$(realpath "$2")
cd "$(dirname "$0")/.."
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
java com.sun.tools.javac.Main -encoding UTF-8 -d "$d" app/src/main/java/br/jp/rxfpv/{CameraStream,PcapVideo}.java tests/StreamTest.java
java -Xmx64m -cp "$d" br.jp.rxfpv.StreamTest "$cap" "$raw"
