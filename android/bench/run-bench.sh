#!/bin/bash
# Live-typing benchmarks: JVM encode/coalesce/diff + Node engine/WASM.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$PWD/../.tools/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
echo "===== JVM bench ====="
javac -encoding UTF-8 -d "$OUT" \
  src/ir/milad/floatingmic/LiveTyping.java \
  src/ir/milad/floatingmic/InsertLogic.java \
  bench/Bench.java
java -cp "$OUT" ir.milad.floatingmic.Bench
echo
echo "===== Node engine bench (real engine.html + WASM + fa model) ====="
node bench/bench.mjs
