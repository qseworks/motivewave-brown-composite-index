#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Build in an isolated new directory so removed classes never leak into the JAR.
MW_HOME=${MW_HOME:-/Applications/MotiveWave.app/Contents}
SDK=${MW_SDK:-"$MW_HOME/Java/mwave_sdk.jar"}
if [[ -z ${JAVA_HOME:-} && -x /opt/homebrew/opt/openjdk/bin/javac ]]; then
  JAVA_HOME=/opt/homebrew/opt/openjdk
fi
BIN=${JAVA_HOME:+"${JAVA_HOME}/bin/"}
if [[ ! -f "$SDK" ]]; then echo "Set MW_SDK to mwave_sdk.jar" >&2; exit 1; fi
mkdir -p build dist
out=$(mktemp -d build/run.XXXXXX)
mkdir -p "$out/classes" "$out/tests" "$out/src"
pkg=local/brown/composite
jarfile="$out/BrownCompositeIndex.jar"
# The installed 7.1.7 SDK omits InnerClasses metadata. In that build javac
# sees SDK nested enums only by binary name. Adapt a private source copy.
sources=src/"$pkg"
if ! "${BIN}javap" -verbose -cp "$SDK" com.motivewave.platform.sdk.common.Enums | grep '^InnerClasses:' >/dev/null; then
  for file in "$sources"/*.java; do
    sed 's/import com.motivewave.platform.sdk.common.Enums;/import com.motivewave.platform.sdk.common.*;/;s/Enums\./Enums$/g' "$file" > "$out/src/${file##*/}"
  done
  sources="$out/src"
fi
"${BIN}javac" --release 25 -encoding UTF-8 -proc:none -cp "$SDK" -d "$out/classes" "$sources"/*.java
"${BIN}jar" --create --file "$jarfile" --date=2026-01-01T00:00:00Z -C "$out/classes" .
if [[ ${1:-test} == jar ]]; then
  cp "$jarfile" dist/
  exit
fi

# Only the test harness needs the application support classes. It never launches
# the console or selects a user workspace. Study classes come from the packaged JAR.
runtime="${MW_RUNTIME:-$MW_HOME/Java/*:$MW_HOME/javafx/*}"
cpTest="$jarfile:$SDK:$runtime"
"${BIN}javac" --release 25 -Xlint:deprecation -encoding UTF-8 -proc:none -cp "$cpTest" -d "$out/tests" test/"$pkg"/*.java \
  test/com/motivewave/platform/sdk/common/Settings.java
"${BIN}java" -Djava.awt.headless=true -Duser.home="$PWD/$out" -ea -cp "$out/tests:$cpTest" \
  local.brown.composite.Checks "$jarfile" "$out"
cp "$jarfile" dist/
echo "Built dist/BrownCompositeIndex.jar and $out/preview.png"
