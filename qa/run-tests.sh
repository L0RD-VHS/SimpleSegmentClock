#!/usr/bin/env bash
set -euo pipefail
project_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
test_classes="$(mktemp -d "${TMPDIR:-/tmp}/red-segment-clock-tests.XXXXXX")"
trap 'rm -rf -- "$test_classes"' EXIT
if [[ -n "${JAVA_HOME:-}" ]]; then
  clock_javac="$JAVA_HOME/bin/javac"
  clock_java="$JAVA_HOME/bin/java"
else
  clock_javac=javac
  clock_java=java
fi
"$clock_javac" -d "$test_classes" \
  "$project_dir/app/src/main/java/com/b/redsegmentclock/ClockGeometry.java" \
  "$project_dir/app/src/main/java/com/b/redsegmentclock/ClockPalette.java" \
  "$project_dir/app/src/main/java/com/b/redsegmentclock/SunSchedule.java" \
  "$project_dir/qa/ClockGeometryTest.java" \
  "$project_dir/qa/ClockPaletteTest.java" \
  "$project_dir/qa/SunScheduleTest.java"
"$clock_java" -cp "$test_classes" ClockGeometryTest
"$clock_java" -cp "$test_classes" ClockPaletteTest
"$clock_java" -cp "$test_classes" SunScheduleTest
