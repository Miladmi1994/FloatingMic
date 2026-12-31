#!/bin/bash
# JVM unit tests for the pure-Java logic (bilingual emoji commands,
# insert math, fa/en strings, spring curve).
# No Android SDK needed; uses the bundled JDK if present.
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$PWD/../.tools/jdk}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -encoding UTF-8 -d "$OUT" \
  src/ir/milad/floatingmic/EmojiCommands.java \
  src/ir/milad/floatingmic/PunctuationCommands.java \
  src/ir/milad/floatingmic/InsertLogic.java \
  src/ir/milad/floatingmic/Strings.java \
  src/ir/milad/floatingmic/SpringCurve.java \
  src/ir/milad/floatingmic/LiveTyping.java \
  src/ir/milad/floatingmic/SpeechText.java \
  src/ir/milad/floatingmic/EnglishTerms.java \
  src/ir/milad/floatingmic/UpdateLogic.java \
  test/ir/milad/floatingmic/LogicTest.java
java -cp "$OUT" ir.milad.floatingmic.LogicTest
if [[ -n ${ANDROID_JAR:-} && -n ${JSON_JAR:-} ]]; then
  CP="$OUT:$JSON_JAR:$ANDROID_JAR"
  javac -encoding UTF-8 -cp "$CP" -d "$OUT" \
    src/ir/milad/floatingmic/{LanguagePacks,ReleaseCheck,ThemePrefs}.java \
    test/ir/milad/floatingmic/PlatformTest.java
  java -cp "$CP" ir.milad.floatingmic.PlatformTest
fi
