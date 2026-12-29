#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
java com.sun.tools.javac.Main -encoding UTF-8 -d "$d" app/src/main/java/br/jp/rxfpv/VideoOptions.java tests/VideoOptionsTest.java
java -cp "$d" br.jp.rxfpv.VideoOptionsTest
